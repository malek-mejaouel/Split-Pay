import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  inject,
  input,
  signal,
  untracked,
} from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { type Observable, finalize, forkJoin } from 'rxjs';

import { ExpenseApiService } from '@app/core/api/expense-api.service';
import { ToastService } from '@app/core/services/toast.service';
import { UiModalService } from '@app/core/services/ui-modal.service';
import type {
  Expense,
  ExpenseCategoryStat,
  ExpenseFilters,
  ExpenseMonthlyStat,
  ExpenseShare,
  ExpenseSummary,
  GroupMember,
  ShareInput,
} from '@app/models';
import { AppAvatarComponent } from '@app/shared/components/avatar/avatar';
import { AppButtonComponent } from '@app/shared/components/button/button';
import { AppCardComponent } from '@app/shared/components/card/card';
import { AppEmptyStateComponent } from '@app/shared/components/empty-state/empty-state';
import { AppErrorStateComponent } from '@app/shared/components/error-state/error-state';
import { AppSkeletonComponent } from '@app/shared/components/skeleton/skeleton';
import { AppTagComponent } from '@app/shared/components/tag/tag';
import {
  EXPENSE_CATEGORIES,
  EXPENSE_CURRENCY,
  SPLIT_LABELS,
  STATUS_VIEWS,
  categoryOption,
  money,
  parseHundredths,
} from '@app/shared/utils/expense-format';
import { exactMoney } from '@app/shared/utils/currency';

interface Stats {
  summary: ExpenseSummary;
  categories: ExpenseCategoryStat[];
  months: ExpenseMonthlyStat[];
}

/**
 * Expenses of one household: statistics, filterable history, and the shares of
 * each expense. Creating and editing go through the global expense overlay.
 */
@Component({
  selector: 'app-group-expenses',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    ReactiveFormsModule,
    RouterLink,
    DatePipe,
    AppAvatarComponent,
    AppButtonComponent,
    AppCardComponent,
    AppEmptyStateComponent,
    AppErrorStateComponent,
    AppSkeletonComponent,
    AppTagComponent,
  ],
  template: `
    <section appCard class="expenses-card">
      <div class="expenses-head">
        <div>
          <span class="eyebrow">SHARED SPENDING</span>
          <h2>Expenses</h2>
        </div>
        <button appButton icon="plus" (click)="add()">Add expense</button>
      </div>

      @if (stats(); as s) {
        @if (s.summary.expenseCount > 0) {
          <div class="expense-stats">
            <div>
              <small>Total spent</small>
              <strong>{{ money(s.summary.totalAmount) }}</strong>
              <small>{{ s.summary.expenseCount }} {{ s.summary.expenseCount === 1 ? 'expense' : 'expenses' }},
                {{ money(s.summary.averageAmount) }} on average. Drafts included.</small>
            </div>
            <div>
              <small>By category</small>
              @for (stat of s.categories; track stat.category) {
                <div class="stat-bar">
                  <span>{{ category(stat.category).emoji }} {{ category(stat.category).label }}</span>
                  <div><i [style.width.%]="(stat.total / s.categories[0].total) * 100"></i></div>
                  <b>{{ money(stat.total) }}</b>
                </div>
              }
            </div>
            <div>
              <small>By month</small>
              @for (stat of recentMonths(); track stat.month) {
                <div class="stat-bar">
                  <span>{{ stat.month + '-01' | date: 'MMM y' }}</span>
                  <div><i [style.width.%]="(stat.total / topMonth()) * 100"></i></div>
                  <b>{{ money(stat.total) }}</b>
                </div>
              }
            </div>
          </div>
        }
      }

      <form class="expense-filters" [formGroup]="filterForm">
        <label>
          Category
          <select formControlName="category">
            <option value="">All</option>
            @for (option of categories(); track option.value) {
              <option [value]="option.value">{{ option.label }}</option>
            }
          </select>
        </label>
        <label>
          Status
          <select formControlName="status">
            <option value="">All</option>
            <option value="DRAFT">Draft</option>
            <option value="SPLIT_GENERATED">To confirm</option>
            <option value="CONFIRMED">Confirmed</option>
          </select>
        </label>
        <label>From <input type="date" formControlName="from" /></label>
        <label>To <input type="date" formControlName="to" /></label>
        @if (filtered()) {
          <button appButton variant="ghost" (click)="filterForm.reset()">Clear</button>
        }
      </form>

      @if (failed()) {
        <app-error-state
          title="Couldn’t load the expenses"
          message="The expense service did not answer. Try again in a moment."
          (retried)="reload()"
        />
      } @else if (loading()) {
        <app-skeleton />
      } @else {
        <div class="expense-list">
          @for (expense of expenses(); track expense.id) {
            <article class="expense-item">
              <div class="expense-row">
                <button
                  type="button"
                  class="expense-summary"
                  [attr.aria-expanded]="openId() === expense.id"
                  (click)="toggle(expense)"
                >
                  <span class="category-icon">{{ category(expense.category).emoji }}</span>
                  <span class="expense-main">
                    <strong>{{ expense.title }}</strong>
                    <small>
                      {{ payer(expense) }} paid · {{ expense.expenseDate | date: 'mediumDate' }} ·
                      {{ splitLabels[expense.splitType] }} split
                    </small>
                  </span>
                  <span class="expense-amount">
                    <strong>{{ money(expense.amount) }}</strong>
                    <small>{{ yourShare(expense) }}</small>
                  </span>
                  <span appTag [tone]="statuses[expense.status].tone">
                    {{ statuses[expense.status].label }}
                  </span>
                </button>
              </div>

              @if (openId() === expense.id) {
                <div class="expense-detail">
                  @if (expense.description) {
                    <p>{{ expense.description }}</p>
                  }

                  @for (share of expense.shares; track share.id) {
                    <div class="share-row">
                      <app-avatar
                        [initials]="member(share.memberId)?.initials ?? '?'"
                        [color]="member(share.memberId)?.avatarColor ?? 'lavender'"
                        size="sm"
                      />
                      <span>{{ memberName(share.memberId) }}</span>
                      @if (editingShare() === share.id) {
                        <form [formGroup]="shareForm" (ngSubmit)="saveShare(expense)">
                          @if (expense.splitType === 'PERCENTAGE') {
                            <label><input formControlName="percentage" inputmode="decimal" aria-label="Percentage" /> %</label>
                          }
                          <label>{{ currency }} <input formControlName="amountDue" inputmode="decimal" aria-label="Amount" /></label>
                          <button appButton type="submit" [disabled]="busy() || !shareInput(expense)">Save</button>
                          <button appButton variant="ghost" (click)="editingShare.set(null)">Cancel</button>
                        </form>
                      } @else {
                        @if (share.percentage !== null) {
                          <small>{{ share.percentage }}%</small>
                        }
                        <b>{{ money(share.amountDue) }}</b>
                        @if (expense.status !== 'CONFIRMED') {
                          <button
                            appButton
                            variant="ghost"
                            icon="edit"
                            [attr.aria-label]="'Edit the share of ' + memberName(share.memberId)"
                            (click)="editShare(share)"
                          ></button>
                          <button
                            appButton
                            variant="ghost"
                            icon="close"
                            [attr.aria-label]="'Remove ' + memberName(share.memberId) + ' from this expense'"
                            [disabled]="busy()"
                            (click)="removeShare(expense, share)"
                          ></button>
                        }
                      }
                    </div>
                  } @empty {
                    <p>Nobody has a share yet. Choose how to split this expense.</p>
                  }

                  @if (editingShare() === 'new') {
                    <div class="share-row">
                      <form [formGroup]="shareForm" (ngSubmit)="saveShare(expense)">
                        <select formControlName="memberId" aria-label="Member">
                          @for (person of outsiders(expense); track person.userId) {
                            <option [value]="person.userId">{{ person.fullName }}</option>
                          }
                        </select>
                        @if (expense.splitType === 'PERCENTAGE') {
                          <label><input formControlName="percentage" inputmode="decimal" aria-label="Percentage" /> %</label>
                        }
                        <label>{{ currency }} <input formControlName="amountDue" inputmode="decimal" aria-label="Amount" /></label>
                        <button appButton type="submit" [disabled]="busy() || !shareInput(expense)">Add</button>
                        <button appButton variant="ghost" (click)="editingShare.set(null)">Cancel</button>
                      </form>
                    </div>
                  }

                  @if (expense.shares.length > 0 && expense.remainingAmount !== 0) {
                    <p class="share-gap">
                      Shares add up to {{ exactMoney(expense.allocatedAmount) }} of {{ exactMoney(expense.amount) }}.
                      Fix them, or split again, before confirming.
                    </p>
                  }

                  @if (expense.status !== 'CONFIRMED') {
                    <div class="expense-actions">
                      <button appButton variant="ghost" [disabled]="busy()" (click)="remove(expense)">Delete</button>
                      <button appButton variant="secondary" icon="edit" (click)="edit(expense)">Edit</button>
                      @if (expense.shares.length > 0 && outsiders(expense).length > 0) {
                        <button appButton variant="secondary" icon="plus" (click)="newShare(expense)">Add share</button>
                      }
                      <button
                        appButton
                        [variant]="expense.shares.length > 0 ? 'secondary' : 'primary'"
                        icon="users"
                        (click)="split(expense)"
                      >
                        {{ expense.shares.length > 0 ? 'Split again' : 'Split' }}
                      </button>
                      @if (expense.shares.length > 0) {
                        <button
                          appButton
                          icon="check"
                          [disabled]="busy() || expense.remainingAmount !== 0"
                          (click)="confirm(expense)"
                        >
                          Confirm split
                        </button>
                      }
                    </div>
                  } @else {
                    <div class="expense-actions">
                      <a class="button button-secondary" routerLink="/debts">See debts</a>
                    </div>
                  }
                </div>
              }
            </article>
          } @empty {
            @if (filtered()) {
              <app-empty-state emoji="🔎" title="No match" message="No expense matches these filters." />
            } @else {
              <app-empty-state
                emoji="🧾"
                title="No expenses yet"
                message="Add the first one and split it with your household."
              />
            }
          }
        </div>
      }
    </section>
  `,
})
export class GroupExpensesComponent {
  readonly groupId = input.required<string>();
  readonly members = input.required<readonly GroupMember[]>();

  private readonly api = inject(ExpenseApiService);
  private readonly modals = inject(UiModalService);
  private readonly toast = inject(ToastService);
  private readonly builder = inject(FormBuilder).nonNullable;

  protected readonly money = money;
  /** Used next to the share inputs, which are in TND. */
  protected readonly exactMoney = exactMoney;
  protected readonly currency = EXPENSE_CURRENCY;
  protected readonly category = categoryOption;
  protected readonly splitLabels = SPLIT_LABELS;
  protected readonly statuses = STATUS_VIEWS;

  protected readonly loading = signal(true);
  protected readonly failed = signal(false);
  protected readonly busy = signal(false);
  protected readonly expenses = signal<Expense[]>([]);
  protected readonly stats = signal<Stats | null>(null);
  protected readonly openId = signal<number | null>(null);
  protected readonly editingShare = signal<number | 'new' | null>(null);

  protected readonly filterForm = this.builder.group({
    category: '',
    status: '' as NonNullable<ExpenseFilters['status']>,
    from: '',
    to: '',
  });
  private readonly filters = signal<ExpenseFilters>({});
  protected readonly filtered = computed(() => Object.values(this.filters()).some(Boolean));

  protected readonly shareForm = this.builder.group({
    memberId: '',
    amountDue: '',
    percentage: '',
  });

  /** Known categories, plus the ones other services may have written. */
  protected readonly categories = computed(() => [
    ...EXPENSE_CATEGORIES,
    ...(this.stats()?.categories ?? [])
      .map((stat) => categoryOption(stat.category))
      .filter((option) => !EXPENSE_CATEGORIES.includes(option)),
  ]);
  protected readonly recentMonths = computed(() => (this.stats()?.months ?? []).slice(-6));
  protected readonly topMonth = computed(() =>
    Math.max(...this.recentMonths().map((stat) => stat.total)),
  );

  private readonly retries = signal(0);

  constructor() {
    this.filterForm.valueChanges.subscribe(() => this.filters.set(this.filterForm.getRawValue()));

    // Reloads on: another household, new filters, a save in the overlay, a retry.
    effect((onCleanup) => {
      this.modals.expensesVersion();
      this.retries();
      const source = this.api.listByGroup(this.groupId(), this.filters());
      // untracked: the HTTP interceptors read the session signals.
      const request = untracked(() =>
        source.subscribe({
          next: (expenses) => {
            this.expenses.set(expenses);
            this.failed.set(false);
            this.loading.set(false);
          },
          error: () => {
            this.failed.set(true);
            this.loading.set(false);
          },
        }),
      );
      onCleanup(() => request.unsubscribe());
    });

    effect((onCleanup) => {
      this.modals.expensesVersion();
      this.retries();
      const id = this.groupId();
      const source = forkJoin({
        summary: this.api.summary(id),
        categories: this.api.byCategory(id),
        months: this.api.monthly(id),
      });
      const request = untracked(() =>
        source.subscribe({
          next: (stats) => this.stats.set(stats),
          error: () => this.stats.set(null),
        }),
      );
      onCleanup(() => request.unsubscribe());
    });
  }

  protected reload(): void {
    this.retries.update((count) => count + 1);
  }

  protected member(id: string): GroupMember | undefined {
    return this.members().find((member) => member.userId === id);
  }

  protected memberName(id: string): string {
    const member = this.member(id);
    if (!member) {
      return 'Former member';
    }
    return member.you ? `${member.fullName} (you)` : member.fullName;
  }

  protected payer(expense: Expense): string {
    return this.member(expense.payerId)?.you ? 'You' : this.memberName(expense.payerId);
  }

  protected yourShare(expense: Expense): string {
    if (expense.shares.length === 0) {
      return 'Not split yet';
    }
    const mine = expense.shares.find((share) => this.member(share.memberId)?.you);
    return mine ? `Your share ${money(mine.amountDue)}` : 'Not involved';
  }

  /** Members without a share in this expense. */
  protected outsiders(expense: Expense): GroupMember[] {
    return this.members().filter(
      (member) => !expense.shares.some((share) => share.memberId === member.userId),
    );
  }

  protected toggle(expense: Expense): void {
    this.editingShare.set(null);
    this.openId.update((id) => (id === expense.id ? null : expense.id));
  }

  protected add(): void {
    this.modals.openExpense({ groupId: this.groupId() });
  }

  protected edit(expense: Expense): void {
    this.modals.openExpense({ expense });
  }

  protected split(expense: Expense): void {
    this.modals.openExpense({ expense, step: 'split' });
  }

  protected confirm(expense: Expense): void {
    this.run(this.api.confirm(expense.id), 'Expense confirmed. Its debts will appear in Debts.');
  }

  protected remove(expense: Expense): void {
    if (globalThis.confirm(`Delete “${expense.title}”?`)) {
      this.run(this.api.delete(expense.id), 'Expense deleted');
    }
  }

  // ------------------------------------------------------- individual shares

  protected editShare(share: ExpenseShare): void {
    this.shareForm.setValue({
      memberId: share.memberId,
      amountDue: share.amountDue.toFixed(2),
      percentage: share.percentage === null ? '' : String(share.percentage),
    });
    this.editingShare.set(share.id);
  }

  protected newShare(expense: Expense): void {
    this.shareForm.setValue({
      memberId: this.outsiders(expense)[0].userId,
      amountDue: '',
      percentage: '',
    });
    this.editingShare.set('new');
  }

  /** The typed share, or `null` while it is incomplete. */
  protected shareInput(expense: Expense): ShareInput | null {
    const { memberId, amountDue, percentage } = this.shareForm.getRawValue();
    const amount = parseHundredths(amountDue);
    const percent = expense.splitType === 'PERCENTAGE' ? parseHundredths(percentage) : null;
    if (amount === null || (expense.splitType === 'PERCENTAGE' && percent === null)) {
      return null;
    }
    return { memberId, amountDue: amount / 100, percentage: percent === null ? null : percent / 100 };
  }

  protected saveShare(expense: Expense): void {
    const share = this.shareInput(expense);
    const target = this.editingShare();
    if (!share || target === null || this.busy()) {
      return;
    }
    this.run(
      target === 'new'
        ? this.api.addShare(expense.id, share)
        : this.api.updateShare(expense.id, target, share),
      target === 'new' ? 'Share added' : 'Share updated',
    );
  }

  protected removeShare(expense: Expense, share: ExpenseShare): void {
    this.run(this.api.deleteShare(expense.id, share.id), 'Share removed');
  }

  /** Failures are already shown as a toast by `errorInterceptor`. */
  private run(request: Observable<unknown>, success: string): void {
    this.busy.set(true);
    request.pipe(finalize(() => this.busy.set(false))).subscribe({
      next: () => {
        this.editingShare.set(null);
        this.toast.success(success);
        this.modals.expensesChanged();
      },
      error: () => undefined,
    });
  }
}
