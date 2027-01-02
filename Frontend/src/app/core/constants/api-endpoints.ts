/**
 * Gateway route prefixes.
 *
 * The front-end only ever talks to the API Gateway. Each microservice is
 * reachable through one dedicated prefix, so if a service is renamed or moved
 * behind a different gateway route, only this file has to change.
 */
export const API_PREFIX = {
  /** Account service — backend-mediated auth (login / register / refresh / logout). */
  auth: '/api/auth',
  /** Account service — profile, KYC, households (backend base path /api/users). */
  accounts: '/api/users',
  /** Account/Expense service — shared households. */
  groups: '/api/groups',
  /** Account service — admin identity verification queue. */
  kyc: '/api/kyc',
  /** Wallet (budget-service) — balance, top-ups, transfers, transactions. */
  wallet: '/api/wallets',
  /** Budget service — household budgets, categories and ceilings. */
  budgets: '/api/budgets',
  /** Expense service — expenses and split shares. */
  expenses: '/api/expenses',
  /** Settlement service — smart settle, one-click payments (backend base path /api/debts). */
  settlements: '/api/debts',
  /** settlement-service public API (gateway route /api/settlements/**): debts and repayments. */
  settlementService: '/api/settlements',
  /** Recurring service — rent, Wi-Fi, utilities. */
  recurring: '/api/recurring',
  /** Savings service — goals and round-ups. */
  savings: '/api/savings',
  /** Notification service — inbox and badges. */
  notifications: '/api/notifications',
} as const;

/** localStorage keys (single place so they can be namespaced/rotated). */
export const STORAGE_KEYS = {
  token: 'splitpay.access-token',
  refreshToken: 'splitpay.refresh-token',
  idToken: 'splitpay.id-token',
  tokenExpiresAt: 'splitpay.token-expires-at',
  user: 'splitpay.user',
  theme: 'splitpay.theme',
  avatarPrefix: 'splitpay.avatar.',
  preferencesPrefix: 'splitpay.preferences.',
  exchangeRates: 'splitpay.exchange-rates',
  /** Dev identity sent as the `X-Dev-User` header (replaces the JWT while offline). */
  identity: 'splitpay.identity',
} as const;

/** Query-parameter name used to remember where the user wanted to go. */
export const RETURN_URL_PARAM = 'returnUrl';
