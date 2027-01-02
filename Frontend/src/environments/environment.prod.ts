/**
 * Production environment.
 *
 * `useMockData` is `false`: every call goes to the API Gateway.
 */
export const environment = {
  production: true,

  /** Base URL of the API Gateway behind the load balancer / ingress. */
  apiUrl: 'https://api.splitpay.local',

  /** Mock layer disabled in production. */
  useMockData: false,

  /**
   * Auth / profile calls also target the real user-service (a real deployment
   * would swap the `X-Dev-User` header for a Keycloak JWT in the interceptor).
   */
  liveUserService: true,

  /**
   * Backend-mediated Keycloak sign-in: the browser posts to `/api/auth/*` and
   * never visits a Keycloak-hosted page. The confidential client secret stays
   * on the backend.
   */
  keycloakAuth: true,

  /** Savings CRUD also targets the real savings-service. */
  liveSavingsService: true,

  /** The notifications inbox also targets the real notification-service. */
  liveNotifications: true,

  mockLatencyMs: 0,

  notificationPollMs: 10000,

  /** Public daily rates (no key) used to display amounts in another currency. */
  exchangeRatesUrl: 'https://open.er-api.com/v6/latest/TND',
} as const;
