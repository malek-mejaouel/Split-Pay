import { DatePipe, DecimalPipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  inject,
  input,
  model,
  signal,
} from '@angular/core';

import type { AdminGroupRecord, AdminUserRecord } from '@app/core/api/admin-api.service';
import { AdminRecordsApiService } from '@app/core/api/admin-records-api.service';
import type { DebtDto, RepaymentDto, UpdateDebtInput } from '@app/models';
import { AppButtonComponent } from '@app/shared/components/button/button';
import { AppCardComponent } from '@app/shared/components/card/card';
import { householdLabel, personLabel, todayIso } from './admin-labels';

/** Admin workspace tab: every debt between users, with edit and cancel. */
@Component({
  selector: 'app-admin-debts',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DatePipe, DecimalPipe, AppButtonComponent, AppCardComponent],
  template: `
    @if (error() && editing() === null) {
      <p class="admin-action-error" role="alert">{{ error() }}</p>
    }
    <div class="admin-table-wrap">
      <table class="admin-table">
        <thead>
          <tr><th>Debt</th><th>Between</th><th>Remaining</th><th>Status</th><th>Due</th><th>Actions</th></tr>
        </thead>
        <tbody>
          @for (debt of filtered(); track debt.id) {
            <tr>
              <td>
                <strong>{{ debt.description || 'Debt' }}</strong>
                <small>#{{ debt.id }} · {{ household(debt) }} · {{ debt.expenseId ? 'From an expense' : 'Manual' }}</small>
              </td>
              <td>
                <small>Owed by {{ person(debt.debtorId) }}</small>
                <small>Owed to {{ person(debt.creditorId) }}</small>
              </td>
              <td>
                <strong>{{ debt.remainingAmount | number: '1.2-3' }} {{ debt.currency }}</strong>
                <small>of {{ debt.originalAmount | number: '1.2-3' }}</small>
              </td>
              <td><span class="admin-status" [class]="statusClass(debt.status)">{{ debt.status }}</span></td>
              <td>{{ debt.dueDate | date: 'mediumDate' }}</td>
              <td>
                <div class="admin-row-actions">
                  <button type="button" class="admin-action" [attr.aria-expanded]="expandedId() === debt.id"
                          (click)="toggleRepayments(debt.id)">
                    {{ expandedId() === debt.id ? 'Hide repayments' : 'Repayments' }}
                  </button>
                  @if (isOpen(debt)) {
                    <button type="button" class="admin-action" [disabled]="busy()" (click)="openEditor(debt)">Edit</button>
                    <button type="button" class="admin-action danger" [disabled]="busy()" (click)="cancel(debt)">
                      Cancel debt
                    </button>
                  }
                </div>
              </td>
            </tr>
            @if (expandedId() === debt.id) {
              <tr class="admin-expanded-row">
                <td colspan="6">
                  @if (repayments(); as items) {
                    <div class="admin-member-list">
                      @for (item of items; track item.id) {
                        <div class="admin-member-row">
                          <span>
                            <strong>{{ item.amount | number: '1.2-3' }} {{ debt.currency }} · {{ item.paymentMethod }}</strong>
                            <small>{{ item.paymentDate | date: 'medium' }}{{ item.failureReason ? ' · ' + item.failureReason : '' }}</small>
                          </span>
                          <span class="admin-status" [class]="statusClass(item.status)">{{ item.status }}</span>
                        </div>
                      } @empty {
                        <p class="admin-muted">No repayment has been made on this debt.</p>
                      }
                    </div>
                  } @else {
                    <span class="admin-muted">Loading repayments…</span>
                  }
                </td>
              </tr>
            }
          } @empty {
            <tr>
              <td colspan="6" class="admin-empty">
                {{ debts().length === 0 ? 'There are no debts yet.' : 'No debts match this search.' }}
              </td>
            </tr>
          }
        </tbody>
      </table>
    </div>

    @if (editing(); as debt) {
      <div class="admin-modal-backdrop" (click)="closeEditor()">
        <section appCard class="admin-user-modal" role="dialog" aria-modal="true"
                 aria-labelledby="admin-debt-modal-title" (click)="$event.stopPropagation()">
          <div class="admin-user-modal-head">
            <div>
              <span class="eyebrow">DEBT #{{ debt.id }}</span>
              <h2 id="admin-debt-modal-title">Update debt</h2>
            </div>
            <button type="button" class="admin-action" aria-label="Close dialog" (click)="closeEditor()">Close</button>
          </div>
          <form class="admin-user-form"
                (submit)="save(debt, description.value, amount.value, dueDate.value, $event)">
            <label>Description
              <input #description [value]="debt.description ?? ''" maxlength="255" />
            </label>
            <label>Amount ({{ debt.currency }})
              <input #amount type="number" min="0.001" step="0.001" required
                     [value]="debt.originalAmount" [readonly]="!!debt.expenseId" />
            </label>
            <label>Due date
              <input #dueDate type="date" required [value]="debt.dueDate" />
            </label>
            <p class="admin-user-note">
              @if (debt.expenseId) {
                The amount comes from the shared expense and can’t be changed here.
              } @else {
                The amount can’t change once a repayment has been completed.
              }
            </p>
            @if (error()) {
              <p class="admin-action-error" role="alert">{{ error() }}</p>
            }
            <div class="admin-modal-actions">
              <button type="button" class="admin-action" (click)="closeEditor()">Cancel</button>
              <button appButton type="submit" [disabled]="busy()">{{ busy() ? 'Saving…' : 'Save changes' }}</button>
            </div>
          </form>
        </section>
      </div>
    }
  `,
})
export class AdminDebtsComponent {
  private readonly api = inject(AdminRecordsApiService);

  readonly debts = model.required<DebtDto[]>();
  readonly users = input.required<AdminUserRecord[]>();
  readonly groups = input.required<AdminGroupRecord[]>();
  readonly query = input('');

  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly editing = signal<DebtDto | null>(null);
  protected readonly expandedId = signal<number | null>(null);
  /** `null` while loading. */
  protected readonly repayments = signal<RepaymentDto[] | null>(null);

  protected readonly filtered = computed(() => {
    const query = this.query().trim().toLowerCase();
    return this.debts().filter((debt) =>
      [
        debt.description ?? '',
        `#${debt.id}`,
        debt.status,
        debt.creditorId,
        debt.debtorId,
        this.person(debt.creditorId),
        this.person(debt.debtorId),
        this.household(debt),
      ]
        .join(' ')
        .toLowerCase()
        .includes(query),
    );
  });

  protected person(id: string): string {
    return personLabel(this.users(), id);
  }

  protected household(debt: DebtDto): string {
    return householdLabel(this.groups(), debt.groupId);
  }

  protected isOpen(debt: DebtDto): boolean {
    return debt.status !== 'SETTLED' && debt.status !== 'CANCELLED';
  }

  protected toggleRepayments(id: number): void {
    if (this.expandedId() === id) {
      this.expandedId.set(null);
      return;
    }
    this.expandedId.set(id);
    this.repayments.set(null);
    this.error.set('');
    this.api.getDebt(id).subscribe({
      next: (debt) => {
        // Ignore the answer if another debt was opened meanwhile.
        if (this.expandedId() === id) {
          this.repayments.set(debt.repayments ?? []);
        }
      },
      error: () => {
        if (this.expandedId() === id) {
          this.expandedId.set(null);
          this.error.set('The repayments could not be loaded. Try again.');
        }
      },
    });
  }

  protected openEditor(debt: DebtDto): void {
    this.error.set('');
    this.editing.set(debt);
  }

  protected closeEditor(): void {
    if (!this.busy()) {
      this.error.set('');
      this.editing.set(null);
    }
  }

  protected save(debt: DebtDto, description: string, amount: string, dueDate: string, event: Event): void {
    event.preventDefault();
    // Only what changed: an overdue debt keeps its past date unless the admin picks a new one.
    const changes: UpdateDebtInput = {};
    if (description.trim() !== (debt.description ?? '')) {
      changes.description = description.trim();
    }
    if (Number(amount) !== debt.originalAmount) {
      changes.originalAmount = Number(amount);
    }
    if (dueDate !== debt.dueDate) {
      if (dueDate < todayIso()) {
        this.error.set('The new due date can’t be in the past.');
        return;
      }
      changes.dueDate = dueDate;
    }
    if (Object.keys(changes).length === 0) {
      this.closeEditor();
      return;
    }

    this.busy.set(true);
    this.error.set('');
    this.api.updateDebt(debt.id, changes).subscribe({
      next: (updated) => {
        this.replace(updated);
        this.busy.set(false);
        this.editing.set(null);
      },
      error: (error: unknown) => this.fail(error, 'The debt could not be updated. Refresh and try again.'),
    });
  }

  protected cancel(debt: DebtDto): void {
    if (!globalThis.confirm(
      `Cancel "${debt.description || 'Debt #' + debt.id}"? ${this.person(debt.debtorId)} will no longer owe it. This can’t be undone.`,
    )) {
      return;
    }
    this.busy.set(true);
    this.error.set('');
    this.api.cancelDebt(debt.id).subscribe({
      next: (updated) => {
        this.replace(updated);
        this.busy.set(false);
      },
      error: (error: unknown) => this.fail(error, 'The debt could not be cancelled. Refresh and try again.'),
    });
  }

  protected statusClass(status: string): string {
    switch (status) {
      case 'SETTLED':
      case 'COMPLETED':
        return 'status-good';
      case 'PENDING':
      case 'PARTIALLY_PAID':
        return 'status-pending';
      case 'OVERDUE':
      case 'FAILED':
        return 'status-bad';
      default:
        return 'status-neutral';
    }
  }

  private replace(updated: DebtDto): void {
    this.debts.update((items) => items.map((item) => (item.id === updated.id ? updated : item)));
  }

  /** settlement-service explains a refused change (400 / 409) in its `message`. */
  private fail(error: unknown, fallback: string): void {
    const explained = error instanceof HttpErrorResponse && (error.status === 400 || error.status === 409);
    this.error.set((explained && error.error?.message) || fallback);
    this.busy.set(false);
  }
}
