import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, from, switchMap, throwError } from 'rxjs';

import { environment } from '@env/environment';
import { API_PREFIX, RETURN_URL_PARAM } from '../constants/api-endpoints';
import { TokenStorageService } from '../services/token-storage.service';

let refreshInFlight: Promise<void> | null = null;

/**
 * Authenticates every call addressed to the API Gateway, and signs the user out
 * when the gateway answers `401`.
 *
 * Two modes, matching the backend:
 * - `liveUserService` (dev profile): the session identity is sent as the
 *   `X-Dev-User` header, which replaces the Keycloak JWT;
 * - otherwise: the stored JWT is sent as `Authorization: Bearer …`.
 *
 * The dev header value depends on the target service:
 * - account-service identifies a caller by its Keycloak id, so `/api/users/**`
 *   and `/api/groups/**` receive the sign-in identity (an email, or a seeded
 *   `dev-*` name). `/api/expenses/**` too: expense-service relays the header
 *   to account-service when it checks the household members;
 * - every other service (savings, …) resolves `X-Dev-User` to a SplitPay UUID,
 *   so it receives the user id returned by `GET /api/users/me`.
 *
 * It only injects `TokenStorageService` (no `HttpClient`, no `AuthService`) so
 * there is no dependency cycle between the interceptor and the HTTP client.
 */
export const authInterceptor: HttpInterceptorFn = (request, next) => {
  const storage = inject(TokenStorageService);
  const router = inject(Router);

  const targetsGateway = request.url.startsWith(environment.apiUrl);
  if (!targetsGateway) {
    return next(request);
  }

  const identity = storage.identity();
  if (environment.liveUserService && identity !== null) {
    return next(
      request.clone({ setHeaders: { 'X-Dev-User': devHeaderValue(request.url, identity, storage) } }),
    ).pipe(
      catchError((error: unknown) => {
        // The dev header has no expiry, so a 401 from another service means that service is not
        // running with its "dev" profile, not that the session ended. Signing out there would loop:
        // sign-in -> returnUrl -> 401 -> sign-in. Only account-service decides the session is gone.
        if (!targetsAccountService(request.url)) {
          if (error instanceof HttpErrorResponse && error.status === 401) {
            console.warn(
              `[auth] ${request.url} refused the X-Dev-User header (401). `
                + 'Start that service with SPRING_PROFILES_ACTIVE=dev.',
            );
          }
          return throwError(() => error);
        }
        return handleUnauthorized(error, router, storage);
      }),
    );
  }

  const token = storage.token();
  if (token === null) {
    return next(request);
  }

  const sendWithCurrentToken = () => {
    const currentToken = storage.token();
    if (currentToken === null) {
      return next(request);
    }
    return next(request.clone({ setHeaders: { Authorization: `Bearer ${currentToken}` } })).pipe(
      catchError((error: unknown) => {
        // A token that has not expired yet but is refused by one service (savings, settlement…)
        // points at that service, not at the session. Signing out there would loop:
        // sign-in -> returnUrl -> 401 -> sign-in. Account-service still ends the session.
        const expiry = storage.tokenExpiresAt();
        const tokenStillValid = expiry !== null && expiry > Date.now();
        if (tokenStillValid && !targetsAccountService(request.url)) {
          if (error instanceof HttpErrorResponse && error.status === 401) {
            console.warn(`[auth] ${request.url} refused a valid session token (401).`);
          }
          return throwError(() => error);
        }
        return handleUnauthorized(error, router, storage);
      }),
    );
  };

  const expiresAt = storage.tokenExpiresAt();
  if (
    environment.keycloakAuth
    && storage.refreshToken() !== null
    && expiresAt !== null
    && expiresAt <= Date.now() + 30_000
  ) {
    return from(refreshBackendSession(storage)).pipe(
      catchError((error: unknown) => {
        storage.clear();
        const returnUrl = router.url;
        void router.navigate(['/auth/sign-in'], {
          queryParams: returnUrl === '/' ? {} : { [RETURN_URL_PARAM]: returnUrl },
        });
        return throwError(() => error);
      }),
      switchMap(sendWithCurrentToken),
    );
  }

  return sendWithCurrentToken();
};

/**
 * Rotates the session through the backend (`POST /api/auth/refresh`).
 *
 * The browser never talks to Keycloak directly and holds no client secret: the
 * gateway/account-service performs the refresh grant on our behalf.
 */
function refreshBackendSession(storage: TokenStorageService): Promise<void> {
  if (refreshInFlight) {
    return refreshInFlight;
  }

  const refreshToken = storage.refreshToken();
  if (!refreshToken) {
    return Promise.reject(new Error('The session expired.'));
  }

  refreshInFlight = fetch(`${environment.apiUrl}${API_PREFIX.auth}/refresh`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ refreshToken }),
  })
    .then(async (response) => {
      if (!response.ok) {
        throw new Error('The session expired.');
      }
      const tokens = await response.json() as {
        accessToken: string;
        refreshToken: string;
        idToken?: string | null;
        expiresIn: number;
      };
      storage.updateOAuthTokens(
        tokens.accessToken,
        tokens.refreshToken ?? refreshToken,
        tokens.expiresIn,
        tokens.idToken ?? undefined,
      );
    })
    .finally(() => {
      refreshInFlight = null;
    });
  return refreshInFlight;
}

/**
 * Picks the `X-Dev-User` value for a request.
 *
 * user-service keys on the Keycloak id (the sign-in identity), while services
 * such as savings resolve the header to a SplitPay id — so they get the UUID
 * stored with the profile, falling back to the identity when it is unknown.
 */
function devHeaderValue(url: string, identity: string, storage: TokenStorageService): string {
  if (targetsAccountService(url)) {
    return identity;
  }
  // These services resolve admin identities to both their UUID and ROLE_ADMIN.
  // Sending only the UUID would silently downgrade the role.
  const adminPrefixes = [
    API_PREFIX.savings,
    `${API_PREFIX.settlementService}/admin`,
    `${API_PREFIX.recurring}/admin`,
  ];
  if (
    storage.user()?.admin
    && adminPrefixes.some((prefix) => url.startsWith(`${environment.apiUrl}${prefix}`))
  ) {
    return identity;
  }
  // These services relay the header to account-service to check the household members.
  if ([API_PREFIX.expenses, API_PREFIX.budgets]
    .some((prefix) => url.startsWith(`${environment.apiUrl}${prefix}`))) {
    return identity;
  }
  return storage.user()?.id ?? identity;
}

/** `true` for calls served by account-service (users, groups, KYC, auth). */
function targetsAccountService(url: string): boolean {
  return [API_PREFIX.accounts, API_PREFIX.groups, API_PREFIX.kyc, API_PREFIX.auth]
    .some((prefix) => url.startsWith(`${environment.apiUrl}${prefix}`));
}

/** Clears the session and bounces to sign-in on a 401. */
function handleUnauthorized(
  error: unknown,
  router: Router,
  storage: TokenStorageService,
): ReturnType<typeof throwError> {
  if (error instanceof HttpErrorResponse && error.status === 401) {
    const returnUrl = router.url;
    storage.clear();
    void router.navigate(['/auth/sign-in'], {
      queryParams: returnUrl === '/' ? {} : { [RETURN_URL_PARAM]: returnUrl },
    });
  }
  return throwError(() => error);
}
