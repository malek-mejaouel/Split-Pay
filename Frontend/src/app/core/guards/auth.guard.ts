import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';

import { RETURN_URL_PARAM } from '../constants/api-endpoints';
import { AuthService } from '../services/auth.service';
import { TokenStorageService } from '../services/token-storage.service';

/**
 * Blocks every shell page until the user is authenticated — a JWT, or the
 * `dev` profile identity — remembering where the user wanted to go so
 * `AuthService` can bounce them back after sign-in.
 */
export const authGuard: CanActivateFn = (_route, state) => {
  const storage = inject(TokenStorageService);
  const router = inject(Router);

  if (storage.identity() !== null || storage.token() !== null) {
    return true;
  }

  return router.createUrlTree(['/auth/sign-in'], {
    queryParams: { [RETURN_URL_PARAM]: state.url },
  });
};

/** Keeps signed-in users away from the sign-in / sign-up screens. */
export const guestGuard: CanActivateFn = () => {
  const storage = inject(TokenStorageService);
  const router = inject(Router);

  return storage.identity() === null && storage.token() === null
    ? true
    : router.createUrlTree(['/dashboard']);
};

/** Keeps the admin workspace hidden from profiles without the ADMIN role. */
export const adminGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  return auth.isAdmin() ? true : router.createUrlTree(['/dashboard']);
};
