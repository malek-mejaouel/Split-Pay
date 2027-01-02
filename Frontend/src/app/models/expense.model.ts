/** Expense-service `SplitType`. */
export type SplitType = 'EQUAL' | 'PERCENTAGE' | 'EXACT';

/**
 * Expense-service `ExpenseStatus`.
 * - `DRAFT`: no shares yet, or shares edited by hand;
 * - `SPLIT_GENERATED`: shares calculated, waiting for the user's confirmation;
 * - `CONFIRMED`: locked — the service refuses any further change (409).
 */
export type ExpenseStatus = 'DRAFT' | 'SPLIT_GENERATED' | 'CONFIRMED';

/** Expense-service `ShareResponse` DTO. */
export interface ExpenseShare {
  id: number;
  memberId: string;
  amountDue: number;
  /** Only set for a `PERCENTAGE` split. */
  percentage: number | null;
  description: string | null;
}

/** Expense-service `ExpenseResponse` DTO. */
export interface Expense {
  id: number;
  groupId: string;
  payerId: string;
  title: string;
  description: string | null;
  amount: number;
  /** Free text in the service; this app writes the values of `EXPENSE_CATEGORIES`. */
  category: string;
  /** `yyyy-MM-dd`. */
  expenseDate: string;
  splitType: SplitType;
  status: ExpenseStatus;
  /** Recurring rule and due date this expense comes from, when created by recurring-service. */
  recurringId: string | null;
  occurrenceId: string | null;
  /** The payer's SplitPay wallet is charged for it. */
  paidFromWallet: boolean;
  createdAt: string;
  confirmedAt: string | null;
  allocatedAmount: number;
  remainingAmount: number;
  shares: ExpenseShare[];
  /** Only set on creation, when a household budget covers the expense. */
  budgetCheck?: ExpenseBudgetCheck | null;
}

/** Budget of the category just before the expense was recorded. */
export interface ExpenseBudgetCheck {
  allocatedAmount: number;
  availableAmount: number;
  withinCeiling: boolean;
}

/** Payload for `POST /api/expenses` and `PUT /api/expenses/{id}`. */
export interface ExpenseInput {
  groupId: string;
  payerId: string;
  title: string;
  description: string | null;
  amount: number;
  category: string;
  expenseDate: string;
  splitType: SplitType;
  /** Only the payer can ask for it, and only for their own wallet. */
  paidFromWallet: boolean;
}

/** One participant of `POST /api/expenses/{id}/split`. */
export interface SplitParticipant {
  memberId: string;
  /** Required when the expense is split by `PERCENTAGE`. */
  percentage?: number;
  /** Required when the expense is split by `EXACT` amounts. */
  amount?: number;
}

/** Payload for `POST|PUT /api/expenses/{id}/shares`. */
export interface ShareInput {
  memberId: string;
  amountDue: number;
  percentage: number | null;
}

/** Optional filters of `GET /api/expenses?groupId=`. */
export interface ExpenseFilters {
  category?: string;
  status?: ExpenseStatus | '';
  from?: string;
  to?: string;
}

/** `GET /api/expenses/stats/summary`. */
export interface ExpenseSummary {
  groupId: string;
  expenseCount: number;
  totalAmount: number;
  averageAmount: number;
}

/** `GET /api/expenses/stats/by-category`. */
export interface ExpenseCategoryStat {
  category: string;
  total: number;
  count: number;
}

/** `GET /api/expenses/stats/monthly` (`month` is `yyyy-MM`, oldest first). */
export interface ExpenseMonthlyStat {
  month: string;
  total: number;
  count: number;
}

/** A row of the unified group timeline (an expense or a settlement). */
export interface TimelineEntry {
  id: string;
  kind: 'expense' | 'settlement';
  title: string;
  emoji: string;
  /** e.g. "Leo paid · split equally" */
  note: string;
  /** e.g. "Your share $13.50" */
  detail: string | null;
  occurredAt: string;
  amount: number | null;
  tone: 'positive' | 'negative' | 'neutral';
}

/** Group of timeline entries sharing the same day. */
export interface TimelineDay {
  label: string;
  entries: TimelineEntry[];
}
