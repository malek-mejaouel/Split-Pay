import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, catchError, map, of, tap, throwError } from 'rxjs';

import { environment } from '@env/environment';
import { API_PREFIX } from '../constants/api-endpoints';
import {
  MOCK_CURRENT_USER,
  MOCK_USER_STATS,
  mockOf,
} from '../../mock';
import type {
  AuthResponse,
  AuthTokens,
  AvatarColor,
  CompleteProfileRequest,
  LoginRequest,
  RegisterRequest,
  UpdateProfileRequest,
  User,
  UserStats,
} from '../../models';
import { TokenStorageService } from './token-storage.service';

/**
 * Profile payload returned by user-service:
 * `POST /api/users` (`UserResponse`) and `GET|PUT /api/users/me`
 * (`CurrentUserResponse`).
 */
interface BackendProfile {
  id: string;
  email: string;
  firstName: string;
  lastName: string;
  phone: string | null;
  status?: string;
  kycStatus?: string;
  createdAt?: string;
  updatedAt?: string;
  walletBalance?: number | null;
}

/** Palette used to tint the avatar deterministically from the user id. */
const AVATAR_COLORS: readonly AvatarColor[] = ['lavender', 'mint', 'coral', 'blue'];

/**
 * Seeded identities of the user-service `dev` profile (see `DevUserFilter`).
 * Signing in with one of these emails authenticates as the matching seed, so
 * the demo accounts keep working; any other email is used as-is (and a
 * `POST /api/users` then creates a fresh profile for it).
 */
const DEV_IDENTITIES: Readonly<Record<string, string>> = {
  'alice@splitpay.tn': 'dev-alice',
  'bob@splitpay.tn': 'dev-bob',
  'chloe@splitpay.tn': 'dev-chloe',
  'admin@splitpay.tn': 'dev-admin',
};

/** Maps a typed email to the identity sent as `X-Dev-User`. */
function identityFor(email: string): string {
  const normalized = email.trim().toLowerCase();
  return DEV_IDENTITIES[normalized] ?? normalized;
}

/** Splits a display name into first / last name — never returns a blank part. */
function splitName(fullName: string): { firstName: string; lastName: string } {
  const parts = fullName.trim().split(/\s+/).filter((part) => part.length > 0);
  const firstName = parts.length > 0 ? parts[0] : 'SplitPay';
  const rest = parts.slice(1).join(' ');
  return { firstName, lastName: rest.length > 0 ? rest : firstName };
}

function initialsOf(fullName: string): string {
  const parts = fullName.trim().split(/\s+/).filter((part) => part.length > 0);
  if (parts.length === 0) {
    return 'SP';
  }
  if (parts.length === 1) {
    return parts[0].slice(0, 2).toUpperCase();
  }
  return (parts[0].charAt(0) + parts[parts.length - 1].charAt(0)).toUpperCase();
}

function colorOf(seed: string): AvatarColor {
  let hash = 0;
  for (let index = 0; index < seed.length; index += 1) {
    hash = (hash + seed.charCodeAt(index)) % AVATAR_COLORS.length;
  }
  return AVATAR_COLORS[hash];
}

/** Adapts the user-service profile to the front-end `User` view model. */
function toUser(profile: BackendProfile): User {
  const firstName = profile.firstName ?? '';
  const lastName = profile.lastName ?? '';
  const fullName = `${firstName} ${lastName}`.trim() || profile.email;
  const localPart = profile.email.includes('@') ? profile.email.split('@')[0] : profile.email;

  return {
    id: profile.id,
    fullName,
    firstName,
    email: profile.email,
    handle: `@${localPart}`,
    initials: initialsOf(fullName),
    avatarColor: colorOf(profile.id),
    phone: profile.phone ?? null,
    defaultCurrency: 'USD',
    // The KYC status lives in user-service; "verified student" mirrors VALIDATED.
    studentVerified: profile.kycStatus === 'VALIDATED',
    createdAt: profile.createdAt ?? new Date().toISOString(),
  };
}

/**
 * Authentication against the **user-service** (through the gateway).
 *
 * While `environment.liveUserService` is on, the identity is the email typed in
 * the form; it is sent to the backend as the `X-Dev-User` header (the `dev`
 * profile replaces the Keycloak JWT with that header). Sign-up creates the
 * profile (`POST /api/users`), sign-in loads it (`GET /api/users/me`) and the
 * profile page updates it (`PUT /api/users/me`).
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly storage = inject(TokenStorageService);

  /** Current user, or `null` when signed out. */
  readonly user = this.storage.user;
  /** Raw JWT (only used when the mock auth layer is active). */
  readonly token = this.storage.token;
  /** Dev identity sent as `X-Dev-User`, or `null` when signed out. */
  readonly identity = this.storage.identity;
  /** `true` when the session is authenticated (identity or token present). */
  readonly isAuthenticated = computed(
    () => this.storage.identity() !== null || this.storage.token() !== null,
  );
  /** First name used in greetings ("Hey Maya"). */
  readonly firstName = computed(() => this.storage.user()?.firstName ?? 'there');

  /** Sign-in: resolves the identity, then loads the profile from user-service. */
  login(request: LoginRequest): Observable<AuthResponse> {
    if (!environment.liveUserService) {
      const response = this.buildMockAuthResponse();
      this.storage.setSession(response.tokens.accessToken, response.user, request.rememberMe);
      return mockOf(response);
    }

    const identity = identityFor(request.email);
    this.storage.setIdentity(identity, null, request.rememberMe);

    return this.http.get<BackendProfile>(`${environment.apiUrl}${API_PREFIX.accounts}/me`).pipe(
      map((profile) => toUser(profile)),
      tap((user) => this.storage.setIdentity(identity, user, request.rememberMe)),
      map((user) => this.buildAuthResponse(user, identity)),
      catchError((error: unknown) => {
        // No profile for this identity (or the gateway is down): stay signed out.
        this.storage.clear();
        return throwError(() => error);
      }),
    );
  }

  /** Sign-up: creates the profile in user-service and opens the session. */
  register(request: RegisterRequest): Observable<AuthResponse> {
    if (!environment.liveUserService) {
      const response = this.buildMockAuthResponse();
      this.storage.setSession(response.tokens.accessToken, response.user, true);
      return mockOf(response);
    }

    const identity = identityFor(request.email);
    const { firstName, lastName } = splitName(request.fullName);
    this.storage.setIdentity(identity, null, true);

    return this.http
      .post<BackendProfile>(`${environment.apiUrl}${API_PREFIX.accounts}`, {
        email: request.email.trim(),
        firstName,
        lastName,
        phone: null,
      })
      .pipe(
        map((profile) => toUser(profile)),
        tap((user) => this.storage.setIdentity(identity, user, true)),
        map((user) => this.buildAuthResponse(user, identity)),
        catchError((error: unknown) => {
          this.storage.clear();
          return throwError(() => error);
        }),
      );
  }

  /** Onboarding step 2 — display name + default currency. */
  completeProfile(request: CompleteProfileRequest): Observable<User> {
    if (!environment.liveUserService) {
      const updated: User = {
        ...MOCK_CURRENT_USER,
        fullName: `${request.displayName} ${MOCK_CURRENT_USER.fullName.split(' ').slice(1).join(' ')}`.trim(),
        firstName: request.displayName,
        defaultCurrency: request.currency,
      };
      this.storage.setUser(updated);
      return mockOf(updated);
    }

    const current = this.storage.user();
    return this.http
      .put<BackendProfile>(`${environment.apiUrl}${API_PREFIX.accounts}/me`, {
        firstName: request.displayName.trim(),
        lastName: splitName(current?.fullName ?? request.displayName).lastName,
        phone: current?.phone ?? null,
      })
      .pipe(
        map((profile) => ({ ...toUser(profile), defaultCurrency: request.currency })),
        tap((user) => this.storage.setUser(user)),
      );
  }

  updateProfile(request: UpdateProfileRequest): Observable<User> {
    if (!environment.liveUserService) {
      const current = this.storage.user() ?? MOCK_CURRENT_USER;
      const updated: User = {
        ...current,
        fullName: request.fullName ?? current.fullName,
        handle: request.handle ?? current.handle,
        email: request.email ?? current.email,
        phone: request.phone ?? current.phone,
      };
      this.storage.setUser(updated);
      return mockOf(updated);
    }

    const current = this.storage.user();
    const { firstName, lastName } = splitName(request.fullName ?? current?.fullName ?? '');

    return this.http
      .put<BackendProfile>(`${environment.apiUrl}${API_PREFIX.accounts}/me`, {
        firstName,
        lastName,
        phone: request.phone ?? current?.phone ?? null,
      })
      .pipe(
        map((profile) => {
          const base = toUser(profile);
          return {
            ...base,
            // Handle is a front-end concept: user-service owns neither it nor the email.
            handle: request.handle ?? current?.handle ?? base.handle,
            defaultCurrency: current?.defaultCurrency ?? base.defaultCurrency,
          };
        }),
        tap((user) => this.storage.setUser(user)),
      );
  }

  /**
   * Profile counters (households / splits / friends).
   *
   * user-service exposes no statistics endpoint, so the counters stay on the
   * mock layer even while the rest of the profile is live.
   */
  getStats(): Observable<UserStats> {
    return mockOf(MOCK_USER_STATS);
  }

  /**
   * Clears the session.
   *
   * @param redirect navigate to the sign-in page (default `true`). The 401
   * interception path handles its own redirect.
   */
  logout(redirect = true): void {
    this.storage.clear();
    if (redirect) {
      void this.router.navigate(['/auth/sign-in']);
    }
  }

  /** `true` when an email looks usable — mirrors the original form validation. */
  static isValidEmail(email: string): boolean {
    return email.includes('@');
  }

  /** Minimum password length enforced in the design. */
  static readonly minPasswordLength = 8;

  private buildMockAuthResponse(): AuthResponse {
    const tokens: AuthTokens = {
      accessToken: `mock.jwt.${Date.now()}`,
      refreshToken: 'mock.refresh.jwt',
      tokenType: 'Bearer',
      expiresIn: 3600,
    };
    return { user: MOCK_CURRENT_USER, tokens };
  }

  private buildAuthResponse(user: User, identity: string): AuthResponse {
    const tokens: AuthTokens = {
      // No JWT in dev mode: the identity travels in the X-Dev-User header.
      accessToken: identity,
      refreshToken: null,
      tokenType: 'Bearer',
      expiresIn: 0,
    };
    return { user, tokens };
  }

  /** Convenience for the profile page (mock-friendly). */
  refreshStats(): Observable<UserStats> {
    return this.getStats() ?? of(MOCK_USER_STATS);
  }
}
