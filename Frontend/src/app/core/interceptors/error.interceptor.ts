import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, throwError } from 'rxjs';

import { ToastService } from '../services/toast.service';
import { toUserMessage } from '../utils/http-error';

/**
 * Turns every failed gateway call into a human toast message.
 *
 * The original error is re-thrown so pages can still show their own empty /
 * error state (and so `isRetryable` logic keeps working).
 */
export const errorInterceptor: HttpInterceptorFn = (request, next) => {
  const toasts = inject(ToastService);

  return next(request).pipe(
    catchError((error: unknown) => {
      if (error instanceof HttpErrorResponse) {
        // 401 is already handled by `authInterceptor` (session cleared + redirect).
        const profileBootstrapMiss = error.status === 404
          && request.url.endsWith('/api/users/me')
          && request.method === 'GET';
        // Suggested payments are refused (403) while you have no debt in that household: expected.
        const noDebtsInHousehold = error.status === 403
          && request.url.endsWith('/simplification')
          && request.method === 'GET';
        // Polled in the background every few seconds: a toast each time would flood the screen.
        const backgroundPoll = request.url.endsWith('/api/notifications/badge');
        if (error.status !== 401 && !backgroundPoll && !profileBootstrapMiss && !noDebtsInHousehold) {
          toasts.error(toUserMessage(error));
        }
      } else {
        toasts.error(toUserMessage(error));
      }
      return throwError(() => error);
    }),
  );
};
