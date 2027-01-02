import { signal } from '@angular/core';

import type { CurrencyCode, CurrencyOption } from '@app/models';

/** Currency every service stores and charges. The others are display conversions. */
export const BASE_CURRENCY = 'TND';

export const CURRENCIES: readonly CurrencyOption[] = [
  { code: 'TND', label: 'TND · Tunisian Dinar' },
  { code: 'EUR', label: 'EUR · Euro' },
  { code: 'USD', label: 'USD · US Dollar' },
  { code: 'GBP', label: 'GBP · British Pound' },
];

export type ExchangeRates = Readonly<Record<CurrencyCode, number>>;

/** Units of each currency for 1 TND (2 January 2027), used until fresh rates are loaded. */
export const FALLBACK_RATES: ExchangeRates = { TND: 1, EUR: 0.300678, USD: 0.318289, GBP: 0.250396 };

/*
 * Plain signals rather than a service, so the formatting helpers below stay simple functions:
 * templates and computed values that call them refresh when the user picks another currency.
 * `PreferencesService` is the only writer.
 */
export const displayCurrency = signal<CurrencyCode>(BASE_CURRENCY);
export const exchangeRates = signal<ExchangeRates>(FALLBACK_RATES);

export function isCurrencyCode(value: unknown): value is CurrencyCode {
  return CURRENCIES.some(({ code }) => code === value);
}

/** Converts to the display currency; an unknown currency is left as it is. */
function toDisplay(value: number, from: string): { value: number; currency: string } {
  const target = displayCurrency();
  if (from === target || !isCurrencyCode(from)) {
    return { value, currency: from };
  }
  const rates = exchangeRates();
  return { value: (value / rates[from]) * rates[target], currency: target };
}

function format(value: number, decimals: number, maxDecimals: number): string {
  return value.toLocaleString('en-US', {
    minimumFractionDigits: decimals,
    maximumFractionDigits: maxDecimals,
  });
}

/** Amount as it is really stored and charged, never converted: `1,200.00 TND`. */
export function exactMoney(value: number, currency: string = BASE_CURRENCY, maxDecimals = 2): string {
  return `${format(value, 2, maxDecimals)} ${currency}`;
}

/** Amount in the user's display currency. `maxDecimals` only applies when nothing is converted. */
export function displayMoney(
  value: number,
  from: string = BASE_CURRENCY,
  maxDecimals = 2,
  decimals = 2,
): string {
  const shown = toDisplay(value, from);
  const max = shown.currency === from ? Math.max(decimals, maxDecimals) : decimals;
  return `${format(shown.value, decimals, max)} ${shown.currency}`;
}

/** For money about to move: the exact amount, then its approximate value when it differs. */
export function chargeMoney(value: number, currency: string = BASE_CURRENCY, maxDecimals = 2): string {
  const exact = exactMoney(value, currency, maxDecimals);
  return toDisplay(value, currency).currency === currency
    ? exact
    : `${exact} (≈ ${displayMoney(value, currency)})`;
}

/** Display amount split for the large balance figures (`1,200` / `00` / `TND`). */
export function moneyParts(value: number, from: string = BASE_CURRENCY): {
  whole: string;
  cents: string;
  currency: string;
} {
  const shown = toDisplay(value, from);
  const [whole, cents] = format(shown.value, 2, shown.currency === from ? 3 : 2).split('.');
  return { whole, cents, currency: shown.currency };
}

/** Value in TND, to add up amounts of several currencies. */
export function toBase(value: number, from: string): number {
  return isCurrencyCode(from) ? value / exchangeRates()[from] : value;
}
