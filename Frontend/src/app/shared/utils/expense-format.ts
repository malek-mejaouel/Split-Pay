import { BASE_CURRENCY, displayMoney } from '@app/shared/utils/currency';
import type { ExpenseStatus, SplitType } from '@app/models';
import type { TagTone } from '@app/shared/components/tag/tag';

export interface ExpenseCategoryOption {
  value: string;
  emoji: string;
  label: string;
}

/** Categories offered by the app (`value` is what expense-service stores). */
export const EXPENSE_CATEGORIES: readonly ExpenseCategoryOption[] = [
  { value: 'food', emoji: '🍜', label: 'Food' },
  { value: 'groceries', emoji: '🛒', label: 'Groceries' },
  { value: 'home', emoji: '🏡', label: 'Home' },
  { value: 'utilities', emoji: '⚡', label: 'Utilities' },
  { value: 'transport', emoji: '🚌', label: 'Transport' },
  { value: 'recurring', emoji: '🔁', label: 'Recurring' },
  { value: 'other', emoji: '🧾', label: 'Other' },
];

/** Falls back to the raw text: other services may create expenses with their own categories. */
export function categoryOption(value: string): ExpenseCategoryOption {
  return (
    EXPENSE_CATEGORIES.find((option) => option.value === value.toLowerCase()) ?? {
      value,
      emoji: '🧾',
      label: value,
    }
  );
}

export const SPLIT_LABELS: Record<SplitType, string> = {
  EQUAL: 'Equal',
  PERCENTAGE: 'Percentage',
  EXACT: 'Custom',
};

export const STATUS_VIEWS: Record<ExpenseStatus, { label: string; tone: TagTone }> = {
  DRAFT: { label: 'DRAFT', tone: 'neutral' },
  SPLIT_GENERATED: { label: 'TO CONFIRM', tone: 'amber' },
  CONFIRMED: { label: 'CONFIRMED', tone: 'green' },
};

/** Expense-service has no currency field; settlement-service records its debts in TND. */
export const EXPENSE_CURRENCY = BASE_CURRENCY;

/** TND amount shown in the user's display currency. */
export function money(value: number): string {
  return displayMoney(value, EXPENSE_CURRENCY);
}

/**
 * Reads a typed amount or percentage (`12`, `12.5`, `12,50`) as an integer
 * number of hundredths, so totals are compared without floating-point drift.
 * Returns `null` when it is not a positive number with at most 2 decimals.
 */
export function parseHundredths(text: string): number | null {
  const match = /^(\d{1,10})(?:[.,](\d{1,2}))?$/.exec(text.trim());
  if (!match) {
    return null;
  }
  const value = Number(match[1]) * 100 + Number((match[2] ?? '').padEnd(2, '0'));
  return value > 0 ? value : null;
}

/** `yyyy-MM-dd` in the local time zone. */
export function localIsoDate(date: Date): string {
  const month = `${date.getMonth() + 1}`.padStart(2, '0');
  const day = `${date.getDate()}`.padStart(2, '0');
  return `${date.getFullYear()}-${month}-${day}`;
}
