import type { CurrencyCode } from './user.model';

export type TransactionDirection = 'in' | 'out';

export type WalletFilter = 'all' | 'in' | 'out';
/** Status of a budget (budget-service `BudgetStatus`). */
export type BudgetStatus = 'ACTIVE' | 'CLOSED' | 'CANCELLED';

/** One category of a budget, with its ceiling and the amount spent so far. */
export interface BudgetCategoryDto {
  id: string;
  budgetId: string;
  categoryName: string;
  description: string | null;
  allocatedAmount: number;
  spentAmount: number;
  remainingAmount: number;
  /** Share of the ceiling already consumed, in percent (can exceed 100). */
  usagePercent: number;
  overBudget: boolean;
}

/** budget-service `BudgetResponse`. */
export interface BudgetDto {
  id: string;
  groupId: string;
  createdBy: string;
  name: string;
  totalAmount: number;
  /** Sum of the category ceilings. */
  allocatedAmount: number;
  /** `totalAmount - allocatedAmount`. */
  unallocatedAmount: number;
  spentAmount: number;
  startDate: string;
  endDate: string;
  status: BudgetStatus;
  alertThresholdPercent: number;
  createdAt: string;
  categories: BudgetCategoryDto[];
}

/** Payload of `POST /api/budgets/{id}/categories` and its `PUT` counterpart. */
export interface BudgetCategoryInput {
  categoryName: string;
  allocatedAmount: number;
  description?: string | null;
}

/** Payload of `POST /api/budgets`. */
export interface CreateBudgetInput {
  groupId: string;
  name: string;
  totalAmount: number;
  startDate: string;
  endDate: string;
  alertThresholdPercent?: number | null;
  categories?: BudgetCategoryInput[];
}

/** Payload of `PUT /api/budgets/{id}`. */
export interface UpdateBudgetInput {
  name: string;
  totalAmount: number;
  startDate: string;
  endDate: string;
  alertThresholdPercent?: number | null;
}