/**
 * Development environment.
 *
 * The front-end talks to a single entry point: the Spring Cloud API Gateway.
 * It never calls a microservice directly (Account / Wallet / Expense /
 * Settlement / Recurring / Savings / Notification are all reached through the
 * gateway using the prefixes declared in `core/constants/api-endpoints.ts`).
 */
export const environment = {
  production: false,

  /** Base URL of the API Gateway (Eureka-registered `api-gateway`). */
  apiUrl: 'http://localhost:8080',

  /**
   * When `true`, every `*ApiService` returns data from the local mock layer
   * (`src/app/mock`) instead of performing HTTP calls. Flip it to `false` once
   * the backend services are up — no component code has to change.
   */
  useMockData: true,

  /**
   * When `true`, sign-in / sign-up / profile call the real **user-service**
   * through the gateway, even while `useMockData` keeps the other modules on
   * the mock layer. The `dev` profile identifies the caller with the
   * `X-Dev-User` header, so the email typed in the forms becomes the identity.
   */
  liveUserService: true,

  /**
   * When `true`, sign-in / sign-up use SplitPay's **own** login pages: the
   * credentials are posted to the backend (`/api/auth/*`), which exchanges them
   * with the Keycloak realm and returns the realm's signed tokens. The browser
   * never visits a Keycloak-hosted page and never holds the client secret.
   *
   * With `keycloakAuth: false` and `liveUserService: true` the app falls back to
   * the backend `dev` profile, where the typed email is sent as `X-Dev-User`.
   */
  keycloakAuth: true,

  /**
   * When `true`, the savings CRUD (goals + contributions) calls the real
   * **savings-service** through the gateway, while the round-ups card — which
   * the service does not expose yet — stays on the mock layer.
   */
  liveSavingsService: true,

  /**
   * When `true`, the notifications inbox (list + badge + read state) calls the
   * real **notification-service** through the gateway, while the rest of the
   * app may stay on the mock layer.
   */
  liveNotifications: true,

  /** Artificial latency (ms) applied to mocked responses, to exercise skeletons. */
  mockLatencyMs: 350,

  /** Polling interval for notifications while no WebSocket/SSE is available. */
  notificationPollMs: 10000,

  /** Public daily rates (no key) used to display amounts in another currency. */
  exchangeRatesUrl: 'https://open.er-api.com/v6/latest/TND',
} as const;
