import { Injectable, signal } from '@angular/core';

import type { Expense } from '../../models';

/** What the expense overlay should open on. Empty = new expense, any household. */
export interface ExpenseModalContext {
  /** Household preselected for a new expense. */
  groupId?: string;
  /** Existing (non confirmed) expense to edit. */
  expense?: Expense;
  /** `split` skips the details and opens directly on the participants. */
  step?: 'details' | 'split';
}

/**
 * Owns the two global overlays of the app (add expense / settle up).
 *
 * Any page can call `openExpense()`; the shell renders the modal once, exactly
 * like the single `AppShell` of the Figma export did.
 */
@Injectable({ providedIn: 'root' })
export class UiModalService {
  private readonly expenseVisible = signal(false);
  private readonly settleVisible = signal(false);

  private readonly expenseTarget = signal<ExpenseModalContext>({});
  private readonly expenseRevision = signal(0);

  readonly expenseContext = this.expenseTarget.asReadonly();
  /** Bumped every time the overlay saved something, so lists know when to reload. */
  readonly expensesVersion = this.expenseRevision.asReadonly();
  readonly expenseOpen = this.expenseVisible.asReadonly();
  readonly settleOpen = this.settleVisible.asReadonly();

  openExpense(context: ExpenseModalContext = {}): void {
    this.expenseTarget.set(context);
    this.expenseVisible.set(true);
  }

  closeExpense(): void {
    this.expenseVisible.set(false);
  }

  expensesChanged(): void {
    this.expenseRevision.update((version) => version + 1);
  }

  openSettle(): void {
    this.settleVisible.set(true);
  }

  closeSettle(): void {
    this.settleVisible.set(false);
  }
}
