import type { CurrencyCode } from './user.model';

export type RecurrenceFrequency = 'MONTHLY' | 'WEEKLY' | 'YEARLY';

export type RecurringStatus = 'ACTIVE' | 'PAUSED';

/** Dashboard card item (mock layer only — see {@link RecurringRuleDto} for the real service). */
export interface RecurringExpense {
  id: string;
  title: string;
  emoji: string;
  groupId: string;
  groupName: string;
  frequency: RecurrenceFrequency;
  /** Day of the month / week the charge happens. */
  dayOfMonth: number;
  amount: number;
  /** The signed-in user's share of the recurring charge. */
  yourShare: number;
  currency: CurrencyCode;
  status: RecurringStatus;
  /** ISO date of the next charge (`null` when paused). */
  nextDueDate: string | null;
}

/** Cadences supported by recurring-service. */
export type RecurringRuleFrequency = 'WEEKLY' | 'MONTHLY';

export type RecurringSplitType = 'EQUAL' | 'PERCENT' | 'EXACT';

/** Recurring-service `RecurringResponse`. */
export interface RecurringRuleDto {
  id: string;
  groupId: string;
  payerId: string;
  title: string;
  description: string | null;
  amount: number;
  currency: string;
  splitType: RecurringSplitType;
  frequency: RecurringRuleFrequency;
  /** `yyyy-MM-dd`. */
  nextDueDate: string;
  active: boolean;
  createdAt: string;
}

/** Body of `POST /api/recurring` and `PUT /api/recurring/{id}`. */
export interface RecurringRuleInput {
  title: string;
  description: string | null;
  amount: number;
  currency: string;
  splitType: RecurringSplitType;
  frequency: RecurringRuleFrequency;
  nextDueDate: string;
  groupId: string;
}

export type OccurrenceStatus = 'PLANNED' | 'CONFIRMED' | 'CANCELLED' | 'CREATED' | 'FAILED';

/** Recurring-service `RecurringOccurrenceResponse`. */
export interface RecurringOccurrenceDto {
  id: string;
  recurringExpenseId: string;
  scheduledDate: string;
  amount: number;
  status: OccurrenceStatus;
  expenseId: string | null;
  observations: string | null;
}

/** Body of `POST /{id}/occurrences` and `PUT /occurrences/{occId}`. */
export interface RecurringOccurrenceInput {
  scheduledDate: string;
  amount: number;
  observations: string | null;
}
