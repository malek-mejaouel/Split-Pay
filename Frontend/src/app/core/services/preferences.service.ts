import { Injectable, computed, effect, inject, signal } from '@angular/core';

import { environment } from '@env/environment';
import type { CurrencyCode } from '@app/models';
import {
  BASE_CURRENCY,
  CURRENCIES,
  type ExchangeRates,
  displayCurrency,
  exchangeRates,
  isCurrencyCode,
} from '@app/shared/utils/currency';
import { STORAGE_KEYS } from '../constants/api-endpoints';
import { TokenStorageService } from './token-storage.service';

interface StoredPreferences {
  currency: CurrencyCode;
  liveNotifications: boolean;
}

interface StoredRates {
  rates: ExchangeRates;
  fetchedAt: number;
}

const DEFAULTS: StoredPreferences = { currency: BASE_CURRENCY, liveNotifications: true };
const RATES_TTL_MS = 24 * 60 * 60 * 1000;

/**
 * Display currency and live-notification choice of the signed-in user.
 *
 * Account-service has no field for them, so they are kept per user in this browser.
 */
@Injectable({ providedIn: 'root' })
export class PreferencesService {
  private readonly storage = inject(TokenStorageService);
  private readonly userId = computed(() => this.storage.user()?.id ?? null);
  private readonly live = signal(DEFAULTS.liveNotifications);

  readonly currency = displayCurrency.asReadonly();
  /** `true` when new notifications may show up outside the inbox page. */
  readonly liveNotifications = this.live.asReadonly();

  constructor() {
    effect(() => {
      const stored = this.read(this.userId());
      displayCurrency.set(stored.currency);
      this.live.set(stored.liveNotifications);
    });
    void this.loadRates();
  }

  setCurrency(currency: CurrencyCode): void {
    displayCurrency.set(currency);
    this.save();
  }

  setLiveNotifications(enabled: boolean): void {
    this.live.set(enabled);
    this.save();
  }

  private read(userId: string | null): StoredPreferences {
    const raw = userId === null ? null : readJson(`${STORAGE_KEYS.preferencesPrefix}${userId}`);
    const stored = (raw ?? {}) as Partial<StoredPreferences>;
    return {
      currency: isCurrencyCode(stored.currency) ? stored.currency : DEFAULTS.currency,
      liveNotifications: stored.liveNotifications ?? DEFAULTS.liveNotifications,
    };
  }

  private save(): void {
    const userId = this.userId();
    if (userId !== null) {
      writeJson(`${STORAGE_KEYS.preferencesPrefix}${userId}`, {
        currency: displayCurrency(),
        liveNotifications: this.live(),
      } satisfies StoredPreferences);
    }
  }

  /** Refreshes the rates once a day. Offline, the last known (or built-in) ones are kept. */
  private async loadRates(): Promise<void> {
    const cached = readJson(STORAGE_KEYS.exchangeRates) as StoredRates | null;
    const cachedRates = toRates(cached?.rates);
    if (cachedRates) {
      exchangeRates.set(cachedRates);
      if (Date.now() - (cached?.fetchedAt ?? 0) < RATES_TTL_MS) {
        return;
      }
    }
    try {
      // `fetch`, not HttpClient: no interceptor, so no session header leaves the gateway.
      const response = await fetch(environment.exchangeRatesUrl);
      const body = (await response.json()) as { rates?: unknown };
      const rates = response.ok ? toRates(body.rates) : null;
      if (rates) {
        exchangeRates.set(rates);
        writeJson(STORAGE_KEYS.exchangeRates, { rates, fetchedAt: Date.now() } satisfies StoredRates);
      }
    } catch {
      /* offline: keep the rates already in place */
    }
  }
}

/** Keeps the supported currencies, or `null` when one of them is missing or unusable. */
function toRates(source: unknown): ExchangeRates | null {
  if (typeof source !== 'object' || source === null) {
    return null;
  }
  const values = source as Record<string, unknown>;
  const entries = CURRENCIES.map(({ code }) => [code, Number(values[code])] as const);
  return entries.every(([, rate]) => Number.isFinite(rate) && rate > 0)
    ? (Object.fromEntries(entries) as Record<CurrencyCode, number>)
    : null;
}

function readJson(key: string): unknown {
  try {
    return JSON.parse(globalThis.localStorage?.getItem(key) ?? 'null');
  } catch {
    return null;
  }
}

function writeJson(key: string, value: unknown): void {
  try {
    globalThis.localStorage?.setItem(key, JSON.stringify(value));
  } catch {
    /* storage unavailable: the choice lasts until the page is closed */
  }
}
