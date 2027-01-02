import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { type Observable, finalize, of, switchMap, tap } from 'rxjs';

import { ExpenseApiService } from '@app/core/api/expense-api.service';
import { GroupApiService } from '@app/core/api/group-api.service';
import { WalletApiService } from '@app/core/api/wallet-api.service';
import { ToastService } from '@app/core/services/toast.service';
import { UiModalService } from '@app/core/services/ui-modal.service';
import type {
  Expense,
  ExpenseInput,
  GroupMember,
  GroupSummary,
  SplitParticipant,
  SplitType,
} from '@app/models';
import { AppAvatarComponent } from '@app/shared/components/avatar/avatar';
import { AppButtonComponent } from '@app/shared/components/button/button';
import { IconComponent } from '@app/shared/components/icon/icon';
import { AppModalComponent } from '@app/shared/components/modal/modal';
import { AppTabsComponent, type TabItem } from '@app/shared/components/tabs/tabs';
import {
  EXPENSE_CATEGORIES,
  SPLIT_LABELS,
  EXPENSE_CURRENCY,
  categoryOption,
  localIsoDate,
  parseHundredths,
} from '@app/shared/utils/expense-format';
import { exactMoney as money } from '@app/shared/utils/currency';

type Step = 'details' | 'split' | 'review';

const TITLES: Record<Step, string> = {
  details: 'What did you spend?',
  split: 'How should we split it?',
  review: 'Does this look right?',
};

/**
 * Expense overlay: details → participants → review.
 *
 * The shares are never calculated here. "Calculate shares" saves the expense
 * and asks expense-service to split it; the review step shows its answer, and
 * the user either confirms it (which locks the expense) or keeps it for later.
 *
 * Also used to edit an expense, or only its split (see `ExpenseModalContext`).
 */
@Component({
  selector: 'app-expense-modal',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    ReactiveFormsModule,
    RouterLink,
    AppModalComponent,
    AppButtonComponent,
    AppAvatarComponent,
    AppTabsComponent,
    IconComponent,
  ],
  template: `
    <app-modal (closed)="close()">
      <form [formGroup]="form" (ngSubmit)="onPrimary()">
        <div class="modal-head">
          <div>
            <span>{{ editing ? 'EDIT EXPENSE' : 'NEW EXPENSE' }}</span>
            <h2>{{ titles[step()] }}</h2>
          </div>
          <button type="button" aria-label="Close" (click)="close()">
            <app-icon name="close" />
          </button>
        </div>

        <div class="step-dots">
          <i class="active"></i>
          <i [class.active]="step() !== 'details'"></i>
          <i [class.active]="step() === 'review'"></i>
        </div>

        @switch (step()) {
          @case ('details') {
            <div class="expense-form">
              <label class="amount-input">
                <span>{{ currency }}</span>
                <input
                  type="text"
                  inputmode="decimal"
                  formControlName="amount"
                  placeholder="0.00"
                  aria-label="Amount"
                />
              </label>
              @if (amountCents() === null) {
                <small class="validation">
                  {{ value().amount ? 'Use a positive amount with at most 2 decimals' : 'Enter an amount to continue' }}
                </small>
              }
              <label>
                What was it for?
                <div class="input-wrap">
                  <span>{{ categoryEmoji() }}</span>
                  <input type="text" formControlName="title" maxlength="150" placeholder="Late night noodles" />
                </div>
              </label>
              <div>
                <label>Category</label>
                <div class="category-pills">
                  @for (option of categories; track option.value) {
                    <button
                      type="button"
                      [class.active]="value().category === option.value"
                      (click)="form.controls.category.setValue(option.value)"
                    >
                      {{ option.emoji }} {{ option.label }}
                    </button>
                  }
                </div>
              </div>
              <div class="form-grid">
                <label>
                  Household
                  <select formControlName="groupId" (change)="loadMembers()">
                    @for (group of groups(); track group.id) {
                      <option [value]="group.id">{{ group.name }}</option>
                    }
                  </select>
                </label>
                <label>
                  Paid by
                  <select formControlName="payerId">
                    @for (member of members(); track member.userId) {
                      <option [value]="member.userId">{{ name(member) }}</option>
                    }
                  </select>
                </label>
                <label>
                  Date
                  <input type="date" formControlName="expenseDate" />
                </label>
                <label>
                  Note (optional)
                  <input type="text" formControlName="description" maxlength="500" />
                </label>
              </div>
              @if (payerIsYou()) {
                <label class="wallet-pay">
                  <input type="checkbox" formControlName="paidFromWallet" />
                  <span>
                    Pay from my wallet
                    @if (walletBalance(); as balance) {
                      <small>Available: {{ money(balance.value) }}</small>
                    }
                  </span>
                </label>
                @if (walletTooLow()) {
                  <small class="form-error">Your balance is too low. Top up your wallet or untick the box.</small>
                }
              }
              @if (noGroup()) {
                <p class="form-error">
                  Expenses live in a household.
                  <a routerLink="/households" (click)="close()">Create or join one first</a>
                </p>
              }
            </div>
          }

          @case ('split') {
            <div class="split-form">
              <div class="split-total">
                <span>Expense total</span>
                <strong>{{ money(totalCents() / 100) }}</strong>
              </div>
              <app-tabs [items]="splitTabs" [(active)]="splitType" />
              @for (member of members(); track member.userId) {
                <div class="split-person" [class.excluded]="!included().has(member.userId)">
                  <input
                    type="checkbox"
                    [id]="'share-' + member.userId"
                    [checked]="included().has(member.userId)"
                    (change)="toggle(member.userId)"
                  />
                  <app-avatar [initials]="member.initials" [color]="member.avatarColor" size="sm" />
                  <label [attr.for]="'share-' + member.userId">{{ name(member) }}</label>
                  @if (included().has(member.userId)) {
                    @switch (splitType()) {
                      @case ('PERCENTAGE') {
                        <span class="split-entry">
                          <input
                            type="text"
                            inputmode="decimal"
                            placeholder="0"
                            [attr.aria-label]="'Percentage for ' + name(member)"
                            [value]="percentages()[member.userId] ?? ''"
                            (input)="setEntry(percentages, member.userId, $event)"
                          />
                          %
                        </span>
                      }
                      @case ('EXACT') {
                        <span class="split-entry">
                          {{ currency }}
                          <input
                            type="text"
                            inputmode="decimal"
                            placeholder="0.00"
                            [attr.aria-label]="'Amount for ' + name(member)"
                            [value]="amounts()[member.userId] ?? ''"
                            (input)="setEntry(amounts, member.userId, $event)"
                          />
                        </span>
                      }
                      @default {
                        <small>Equal share</small>
                      }
                    }
                  }
                </div>
              } @empty {
                <p class="form-error">No active members in this household.</p>
              }
              <p class="split-hint" [class.ready]="splitProblem() === null" aria-live="polite">
                {{ splitProblem() ?? 'Ready to calculate.' }}
              </p>
            </div>
          }

          @case ('review') {
            @if (saved(); as expense) {
              <div class="split-form">
                <div class="split-total">
                  <span>{{ expense.title }} · {{ splitLabels[expense.splitType] }}</span>
                  <strong>{{ money(expense.amount) }}</strong>
                </div>
                @for (share of expense.shares; track share.id) {
                  @if (memberById(share.memberId); as member) {
                    <div class="split-person">
                      <app-avatar [initials]="member.initials" [color]="member.avatarColor" size="sm" />
                      <span>
                        <strong>{{ name(member) }}</strong>
                        @if (share.percentage !== null) {
                          <small>{{ share.percentage }}%</small>
                        }
                      </span>
                      <b>{{ money(share.amountDue) }}</b>
                    </div>
                  }
                }
                <p class="split-hint">Once confirmed, the expense can no longer be changed or deleted.</p>
              </div>
            }
          }
        }

        <div class="modal-footer">
          @switch (step()) {
            @case ('details') {
              <button appButton variant="ghost" (click)="close()">Cancel</button>
              @if (editing) {
                <button
                  appButton
                  variant="secondary"
                  [disabled]="!detailsReady() || saving()"
                  (click)="saveDetails()"
                >
                  Save details
                </button>
              }
              <button appButton type="submit" [disabled]="!detailsReady()">Continue</button>
            }
            @case ('split') {
              <button appButton variant="ghost" (click)="step.set('details')">Back</button>
              <button appButton type="submit" [disabled]="splitProblem() !== null || saving()">
                {{ saving() ? 'Calculating…' : 'Calculate shares' }}
              </button>
            }
            @case ('review') {
              <button appButton variant="ghost" (click)="step.set('split')">Back</button>
              <button appButton variant="secondary" (click)="close()">Confirm later</button>
              <button appButton type="submit" icon="check" [disabled]="saving()">
                {{ saving() ? 'Confirming…' : 'Confirm split' }}
              </button>
            }
          }
        </div>
      </form>
    </app-modal>
  `,
})
export class ExpenseModalComponent {
  private readonly expenses = inject(ExpenseApiService);
  private readonly groupApi = inject(GroupApiService);
  private readonly modals = inject(UiModalService);
  private readonly toast = inject(ToastService);
  private readonly walletApi = inject(WalletApiService);

  private readonly context = this.modals.expenseContext();
  private readonly initial = this.context.expense ?? null;

  protected readonly editing = this.initial !== null;
  protected readonly titles = TITLES;
  protected readonly splitLabels = SPLIT_LABELS;
  protected readonly money = money;
  protected readonly currency = EXPENSE_CURRENCY;
  protected readonly splitTabs: readonly TabItem<SplitType>[] = [
    { id: 'EQUAL', label: SPLIT_LABELS.EQUAL },
    { id: 'PERCENTAGE', label: SPLIT_LABELS.PERCENTAGE },
    { id: 'EXACT', label: SPLIT_LABELS.EXACT },
  ];
  protected readonly categories =
    this.initial && !EXPENSE_CATEGORIES.includes(categoryOption(this.initial.category))
      ? [...EXPENSE_CATEGORIES, categoryOption(this.initial.category)]
      : EXPENSE_CATEGORIES;

  protected readonly step = signal<Step>(this.context.step ?? 'details');
  protected readonly saving = signal(false);
  /** Last version returned by the service; `null` until a new expense is created. */
  protected readonly saved = signal<Expense | null>(this.initial);

  protected readonly groups = signal<GroupSummary[]>([]);
  protected readonly noGroup = signal(false);
  protected readonly members = signal<GroupMember[]>([]);

  protected readonly splitType = signal<SplitType>(this.initial?.splitType ?? 'EQUAL');
  protected readonly included = signal<ReadonlySet<string>>(new Set());
  protected readonly percentages = signal<Record<string, string | undefined>>({});
  protected readonly amounts = signal<Record<string, string | undefined>>({});

  protected readonly form = inject(FormBuilder).nonNullable.group({
    amount: [this.initial?.amount.toFixed(2) ?? ''],
    title: [this.initial?.title ?? '', [Validators.required, Validators.pattern(/\S/)]],
    description: [this.initial?.description ?? ''],
    category: [this.initial ? categoryOption(this.initial.category).value : 'food'],
    expenseDate: [this.initial?.expenseDate ?? localIsoDate(new Date()), Validators.required],
    groupId: [this.initial?.groupId ?? this.context.groupId ?? '', Validators.required],
    payerId: [this.initial?.payerId ?? '', Validators.required],
    paidFromWallet: [this.initial?.paidFromWallet ?? false],
  });
  private readonly formChanges = toSignal(this.form.valueChanges);

  protected readonly value = computed(() => {
    this.formChanges();
    return this.form.getRawValue();
  });
  protected readonly amountCents = computed(() => parseHundredths(this.value().amount));
  protected readonly totalCents = computed(() => this.amountCents() ?? 0);
  protected readonly categoryEmoji = computed(() => categoryOption(this.value().category).emoji);

  /** `null` while unknown: the page then lets the wallet decide. */
  protected readonly walletBalance = signal<{ value: number } | null>(null);
  protected readonly payerIsYou = computed(() =>
    this.members().some((member) => member.you && member.userId === this.value().payerId),
  );
  /** Somebody else's wallet is never switched on here, only kept as it was. */
  private readonly paidFromWallet = computed(() => {
    if (this.payerIsYou()) {
      return this.value().paidFromWallet;
    }
    const current = this.saved();
    return current !== null && current.paidFromWallet && current.payerId === this.value().payerId;
  });
  protected readonly walletTooLow = computed(() => {
    const balance = this.walletBalance();
    if (balance === null || !this.payerIsYou() || !this.value().paidFromWallet) {
      return false;
    }
    const current = this.saved();
    const alreadyPaid =
      current !== null && current.paidFromWallet && current.payerId === this.value().payerId ? current.amount : 0;
    return this.totalCents() - Math.round(alreadyPaid * 100) > Math.round(balance.value * 100);
  });

  protected readonly detailsReady = computed(() => {
    const value = this.value();
    return (
      this.amountCents() !== null &&
      !this.walletTooLow() &&
      value.title.trim().length > 0 &&
      value.expenseDate !== '' &&
      this.members().some((member) => member.userId === value.payerId)
    );
  });

  /** Why the split cannot be calculated yet, or `null` when it can. */
  protected readonly splitProblem = computed<string | null>(() => {
    const people = this.participants();
    if (people.length === 0) {
      return 'Select at least one member.';
    }
    const type = this.splitType();
    if (type === 'EQUAL') {
      return null;
    }
    const source = type === 'PERCENTAGE' ? this.percentages() : this.amounts();
    const entries = people.map((member) => parseHundredths(source[member.userId] ?? ''));
    const sum = entries.reduce<number>((total, entry) => total + (entry ?? 0), 0);
    const target = type === 'PERCENTAGE' ? 10_000 : this.totalCents();
    const format = (hundredths: number) =>
      type === 'PERCENTAGE' ? `${hundredths / 100}%` : money(hundredths / 100);

    if (sum > target) {
      return `${format(sum - target)} too much.`;
    }
    if (sum < target) {
      return `${format(target - sum)} left to assign.`;
    }
    return entries.includes(null)
      ? 'Give every selected member a share, or untick them.'
      : null;
  });

  private readonly participants = computed(() =>
    this.members().filter((member) => this.included().has(member.userId)),
  );

  constructor() {
    if (this.initial) {
      // The service refuses to move an expense to another household.
      this.form.controls.groupId.disable();
    }
    this.walletApi.summary().subscribe({
      next: ({ balance }) => this.walletBalance.set({ value: balance }),
      error: () => undefined,
    });
    this.groupApi.list().subscribe({
      next: (groups) => {
        this.groups.set(groups);
        this.noGroup.set(groups.length === 0);
        const selected = this.form.controls.groupId;
        if (!groups.some((group) => group.id === selected.value)) {
          selected.setValue(groups[0]?.id ?? '');
        }
        this.loadMembers();
      },
      error: () => undefined,
    });
  }

  protected loadMembers(): void {
    const groupId = this.form.controls.groupId.value;
    this.members.set([]);
    if (!groupId) {
      return;
    }
    this.groupApi.members(groupId).subscribe({
      next: (members) => {
        if (groupId !== this.form.controls.groupId.value) {
          return; // another household was picked in the meantime
        }
        this.members.set(members);
        this.prefill(members);
      },
      error: () => undefined,
    });
  }

  protected name(member: GroupMember): string {
    return member.you ? `${member.fullName} (you)` : member.fullName;
  }

  protected memberById(id: string): GroupMember | undefined {
    return this.members().find((member) => member.userId === id);
  }

  protected toggle(userId: string): void {
    const next = new Set(this.included());
    if (!next.delete(userId)) {
      next.add(userId);
    }
    this.included.set(next);
  }

  protected setEntry(target: typeof this.amounts, userId: string, event: Event): void {
    const text = (event.target as HTMLInputElement).value;
    target.update((entries) => ({ ...entries, [userId]: text }));
  }

  protected close(): void {
    this.modals.closeExpense();
  }

  protected onPrimary(): void {
    if (this.saving()) {
      return;
    }
    switch (this.step()) {
      case 'details':
        if (this.detailsReady()) {
          this.step.set('split');
        }
        break;
      case 'split':
        if (this.splitProblem() === null) {
          this.calculate();
        }
        break;
      case 'review':
        this.confirm();
        break;
    }
  }

  protected saveDetails(): void {
    this.run(this.persist(true), () => {
      this.toast.success('Expense updated');
      this.close();
    });
  }

  private calculate(): void {
    const type = this.splitType();
    const participants: SplitParticipant[] = this.participants().map(({ userId }) => {
      if (type === 'PERCENTAGE') {
        return { memberId: userId, percentage: hundredths(this.percentages()[userId]) };
      }
      return type === 'EXACT'
        ? { memberId: userId, amount: hundredths(this.amounts()[userId]) }
        : { memberId: userId };
    });
    this.run(
      this.persist().pipe(switchMap((expense) => this.expenses.split(expense.id, participants))),
      () => this.step.set('review'),
    );
  }

  private confirm(): void {
    const expense = this.saved();
    if (!expense) {
      return;
    }
    this.run(this.expenses.confirm(expense.id), () => {
      this.toast.success('Expense confirmed. Its debts will appear in Debts.');
      this.close();
    });
  }

  /**
   * Creates the expense, or sends only what changed since the last save
   * (`resend` also repeats a wallet payment that was refused for lack of money). A
   * retry after a refused split therefore never creates a second expense.
   */
  private persist(resend = false): Observable<Expense> {
    const value = this.value();
    const input: ExpenseInput = {
      groupId: value.groupId,
      payerId: value.payerId,
      title: value.title.trim(),
      description: value.description.trim() || null,
      amount: this.totalCents() / 100,
      category: value.category,
      expenseDate: value.expenseDate,
      splitType: this.splitType(),
      paidFromWallet: this.paidFromWallet(),
    };
    const current = this.saved();
    if (!current) {
      return this.expenses.create(input).pipe(
        tap((expense) => {
          this.saved.set(expense);
          this.form.controls.groupId.disable();
          const budget = expense.budgetCheck;
          if (budget && !budget.withinCeiling) {
            const category = categoryOption(expense.category).label;
            this.toast.info(
              `Over budget: ${category} had ${money(budget.availableAmount)} left of ${money(budget.allocatedAmount)}.`,
            );
          }
        }),
      );
    }
    const detailsChanged =
      (resend && input.paidFromWallet) ||
      input.paidFromWallet !== current.paidFromWallet ||
      input.payerId !== current.payerId ||
      input.title !== current.title ||
      input.description !== (current.description || null) ||
      input.amount !== current.amount ||
      input.category !== current.category ||
      input.expenseDate !== current.expenseDate;
    const request = detailsChanged
      ? this.expenses.update(current.id, input)
      : input.splitType !== current.splitType
        ? this.expenses.changeSplitType(current.id, input.splitType)
        : of(current);
    return request.pipe(tap((expense) => this.saved.set(expense)));
  }

  /** Failures are already shown as a toast by `errorInterceptor`. */
  private run(request: Observable<Expense>, done: () => void): void {
    this.saving.set(true);
    request
      .pipe(
        finalize(() => {
          this.saving.set(false);
          // Even a refused split may have created or updated the expense.
          this.modals.expensesChanged();
        }),
      )
      .subscribe({
        next: (expense) => {
          this.saved.set(expense);
          done();
        },
        error: () => undefined,
      });
  }

  /** Everybody takes part by default; an existing split is shown as it was saved. */
  private prefill(members: GroupMember[]): void {
    const payer = this.form.controls.payerId;
    const keepPayer = members.some((member) => member.userId === payer.value);
    const you = members.find((member) => member.you) ?? members[0];
    payer.setValue(keepPayer ? payer.value : (you?.userId ?? ''));

    const shares = this.saved()?.shares ?? [];
    const ids = shares.length > 0 ? shares.map((share) => share.memberId) : members.map((m) => m.userId);
    this.included.set(new Set(ids));
    this.amounts.set(
      Object.fromEntries(shares.map((share) => [share.memberId, share.amountDue.toFixed(2)])),
    );
    this.percentages.set(
      Object.fromEntries(
        shares
          .filter((share) => share.percentage !== null)
          .map((share) => [share.memberId, String(share.percentage)]),
      ),
    );
  }
}

function hundredths(text: string | undefined): number {
  return (parseHundredths(text ?? '') ?? 0) / 100;
}
