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

  /** Savings CRUD also targets the real savings-service. */
  liveSavingsService: true,

  mockLatencyMs: 0,

  notificationPollMs: 30000,
} as const;
