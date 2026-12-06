import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';

import { environment } from '@env/environment';
import { API_PREFIX, RETURN_URL_PARAM } from '../constants/api-endpoints';
import { TokenStorageService } from '../services/token-storage.service';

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
 * - user-service identifies a caller by its Keycloak id, so `/api/users/**`
 *   receives the sign-in identity (an email, or a seeded `dev-*` name);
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
    ).pipe(catchError((error: unknown) => handleUnauthorized(error, router, storage)));
  }

  const token = storage.token();
  if (token === null) {
    return next(request);
  }

  const authorized = request.clone({ setHeaders: { Authorization: `Bearer ${token}` } });
  return next(authorized).pipe(
    catchError((error: unknown) => handleUnauthorized(error, router, storage)),
  );
};

/**
 * Picks the `X-Dev-User` value for a request.
 *
 * user-service keys on the Keycloak id (the sign-in identity), while services
 * such as savings resolve the header to a SplitPay id — so they get the UUID
 * stored with the profile, falling back to the identity when it is unknown.
 */
function devHeaderValue(url: string, identity: string, storage: TokenStorageService): string {
  const userPrefix = `${environment.apiUrl}${API_PREFIX.accounts}`;
  if (url.startsWith(userPrefix)) {
    return identity;
  }
  return storage.user()?.id ?? identity;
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
