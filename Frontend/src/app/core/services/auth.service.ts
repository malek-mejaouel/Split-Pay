import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, computed, inject } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, catchError, map, of, switchMap, tap, throwError } from 'rxjs';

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
  /** `true` when the identity carries ROLE_ADMIN (set by CurrentUserResponse). */
  admin?: boolean;
}

/**
 * Response of the backend `/api/auth/*` endpoints (account-service `TokenResponse`):
 * the Keycloak-signed tokens, camel-cased by Jackson.
 */
interface BackendTokenResponse {
  accessToken: string;
  refreshToken: string;
  idToken: string | null;
  expiresIn: number;
  tokenType: string;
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
function toUser(profile: BackendProfile, avatarUrl: string | null = null): User {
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
    admin: profile.admin ?? false,
    avatarUrl: avatarUrl ?? undefined,
  };
}

/**
 * Authentication against the **user-service** (through the gateway).
 *
 * SplitPay keeps its own email/password screens. On submit they post to the
 * backend (`/api/auth/login`, `/api/auth/register`) which exchanges the
 * credentials with the `splitpay` Keycloak realm and returns the realm's signed
 * tokens — the browser is never redirected to Keycloak and never holds the
 * confidential client secret.
 *
 * Two backend profiles are supported:
 * - the Keycloak profile (`environment.keycloakAuth`): tokens are stored via
 *   {@link TokenStorageService.setOAuthSession} and sent as `Authorization: Bearer …`;
 * - the `dev` profile: the typed email is sent as the `X-Dev-User` header.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly storage = inject(TokenStorageService);

  /** Current user, or `null` when signed out. */
  readonly user = this.storage.user;
  /** Access token (Keycloak JWT in the live profile; mock token otherwise). */
  readonly token = this.storage.token;
  /** Dev identity sent as `X-Dev-User`, or `null` when signed out. */
  readonly identity = this.storage.identity;
  /** `true` when the session is authenticated (identity or token present). */
  readonly isAuthenticated = computed(
    () => this.storage.identity() !== null || this.storage.token() !== null,
  );
  /** First name used in greetings ("Hey Maya"). */
  readonly firstName = computed(() => this.storage.user()?.firstName ?? 'there');
  /** `true` when the signed-in identity carries ROLE_ADMIN. */
  readonly isAdmin = computed(() => this.storage.user()?.admin ?? false);

  /** Sign-in: validates the credentials, then loads the SplitPay profile. */
  login(request: LoginRequest): Observable<AuthResponse> {
    if (!environment.liveUserService) {
      const response = this.buildMockAuthResponse();
      this.storage.setSession(response.tokens.accessToken, response.user, request.rememberMe);
      return mockOf(response);
    }

    if (environment.keycloakAuth) {
      // The password is sent once, over the gateway, to the backend; it is never
      // stored or logged. The backend talks to Keycloak on our behalf.
      return this.http
        .post<BackendTokenResponse>(`${this.authUrl('login')}`, {
          email: request.email.trim(),
          password: request.password,
        })
        .pipe(
          tap((tokens) => this.storeTokens(tokens, request.rememberMe)),
          switchMap((tokens) => this.loadOrCreateProfile(this.decodeJwt(tokens.accessToken)).pipe(
            map(({ profile }) => this.finishLogin(profile, tokens)),
          )),
          catchError((error: unknown) => {
            this.storage.clear();
            return throwError(() => error);
          }),
        );
    }

    // `dev` profile: the typed email becomes the X-Dev-User identity.
    const identity = identityFor(request.email);
    this.storage.setIdentity(identity, null, request.rememberMe);

    return this.http.get<BackendProfile>(`${environment.apiUrl}${API_PREFIX.accounts}/me`).pipe(
      map((profile) => toUser(profile, this.storage.avatarFor(profile.id))),
      tap((user) => this.storage.setIdentity(identity, user, request.rememberMe)),
      map((user) => this.buildDevAuthResponse(user, identity)),
      catchError((error: unknown) => {
        // No profile for this identity (or the gateway is down): stay signed out.
        this.storage.clear();
        return throwError(() => error);
      }),
    );
  }

  /** Sign-up: creates the account in Keycloak (via the backend) and opens the session. */
  register(request: RegisterRequest): Observable<AuthResponse> {
    if (!environment.liveUserService) {
      const response = this.buildMockAuthResponse();
      this.storage.setSession(response.tokens.accessToken, response.user, true);
      return mockOf(response);
    }

    const { firstName, lastName } = splitName(request.fullName);

    if (environment.keycloakAuth) {
      return this.http
        .post<BackendTokenResponse>(`${this.authUrl('register')}`, {
          email: request.email.trim(),
          password: request.password,
          firstName,
          lastName,
        })
        .pipe(
          tap((tokens) => this.storeTokens(tokens, true)),
          switchMap((tokens) => this.loadOrCreateProfile(this.decodeJwt(tokens.accessToken)).pipe(
            map(({ profile }) => this.finishLogin(profile, tokens)),
          )),
          catchError((error: unknown) => {
            this.storage.clear();
            return throwError(() => error);
          }),
        );
    }

    // `dev` profile: create the profile directly, the identity is the email.
    const identity = identityFor(request.email);
    this.storage.setIdentity(identity, null, true);

    return this.http
      .post<BackendProfile>(`${environment.apiUrl}${API_PREFIX.accounts}`, {
        email: request.email.trim(),
        firstName,
        lastName,
        phone: null,
      })
      .pipe(
        map((profile) => toUser(profile, this.storage.avatarFor(profile.id))),
        tap((user) => this.storage.setIdentity(identity, user, true)),
        map((user) => this.buildDevAuthResponse(user, identity)),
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
        map((profile) => ({
          ...toUser(profile, this.storage.avatarFor(profile.id)),
          defaultCurrency: request.currency,
        })),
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
            avatarUrl: current?.avatarUrl,
            // Handle is a front-end concept: user-service owns neither it nor the email.
            handle: request.handle ?? current?.handle ?? base.handle,
            defaultCurrency: current?.defaultCurrency ?? base.defaultCurrency,
          };
        }),
        tap((user) => this.storage.setUser(user)),
      );
  }

  /** Stores an optional local-only profile image until the API supports uploads. */
  setAvatar(avatarUrl: string): void {
    const current = this.storage.user();
    if (current) {
      this.storage.setUser({ ...current, avatarUrl });
    }
  }

  // ---------------------------------------------------------------- internals

  /** Stores the tokens returned by the backend `/api/auth/*` endpoints. */
  private storeTokens(tokens: BackendTokenResponse, rememberMe: boolean): void {
    this.storage.setOAuthSession(
      tokens.accessToken,
      tokens.refreshToken,
      tokens.idToken ?? '',
      tokens.expiresIn,
      rememberMe,
    );
  }

  /** Persists the profile, then returns the caller-facing auth response. */
  private finishLogin(profile: BackendProfile, tokens: BackendTokenResponse): AuthResponse {
    const user = toUser(profile, this.storage.avatarFor(profile.id));
    this.storage.setUser(user);
    const authTokens: AuthTokens = {
      accessToken: tokens.accessToken,
      refreshToken: tokens.refreshToken,
      tokenType: 'Bearer',
      expiresIn: tokens.expiresIn,
    };
    return { user, tokens: authTokens };
  }

  private authUrl(endpoint: 'login' | 'register'): string {
    return `${environment.apiUrl}${API_PREFIX.auth}/${endpoint}`;
  }

  /**
   * Loads `GET /api/users/me`; on a 404 it creates the profile from the token
   * claims (verified email + name) so a freshly provisioned account links to a
   * SplitPay profile.
   */
  private loadOrCreateProfile(
    claims: Record<string, unknown>,
  ): Observable<{ profile: BackendProfile; created: boolean }> {
    const profileUrl = `${environment.apiUrl}${API_PREFIX.accounts}/me`;
    return this.http.get<BackendProfile>(profileUrl).pipe(
      map((profile) => ({ profile, created: false })),
      catchError((error: unknown) => {
        if (!(error instanceof HttpErrorResponse) || error.status !== 404) {
          return throwError(() => error);
        }

        const email = typeof claims['email'] === 'string' ? claims['email'].trim() : '';
        const firstName = typeof claims['given_name'] === 'string' ? claims['given_name'].trim() : '';
        const lastName = typeof claims['family_name'] === 'string' ? claims['family_name'].trim() : '';
        if (!email || claims['email_verified'] !== true || !firstName || !lastName) {
          return throwError(() => new Error(
            'Verify your email and complete your name before creating a SplitPay profile.',
          ));
        }

        return this.http.post<BackendProfile>(`${environment.apiUrl}${API_PREFIX.accounts}`, {
          email,
          firstName,
          lastName,
          phone: null,
        }).pipe(
          map((profile) => ({ profile, created: true })),
          catchError((createError: unknown) => {
            if (!(createError instanceof HttpErrorResponse) || createError.status !== 409) {
              return throwError(() => createError);
            }
            return this.http.get<BackendProfile>(profileUrl)
              .pipe(map((profile) => ({ profile, created: false })));
          }),
        );
      }),
    );
  }

  private decodeJwt(token: string): Record<string, unknown> {
    const payload = token.split('.')[1];
    if (!payload) {
      throw new Error('The identity provider returned an invalid token.');
    }
    return this.decodeJwtPart(payload);
  }

  private decodeJwtPart(part: string): Record<string, unknown> {
    try {
      const bytes = this.decodeBase64Url(part);
      return JSON.parse(new TextDecoder().decode(bytes)) as Record<string, unknown>;
    } catch {
      throw new Error('The identity provider returned an invalid token.');
    }
  }

  private decodeBase64Url(value: string): Uint8Array<ArrayBuffer> {
    const base64 = value.replace(/-/g, '+').replace(/_/g, '/');
    const binary = atob(base64.padEnd(Math.ceil(base64.length / 4) * 4, '='));
    const bytes = new Uint8Array(new ArrayBuffer(binary.length));
    for (let index = 0; index < binary.length; index += 1) {
      bytes[index] = binary.charCodeAt(index);
    }
    return bytes;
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
   * Clears the session and revokes the refresh token at Keycloak (best effort).
   *
   * @param redirect navigate to the sign-in page (default `true`). The 401
   * interception path handles its own redirect.
   */
  logout(redirect = true): void {
    const refreshToken = this.storage.refreshToken();
    if (environment.keycloakAuth && refreshToken !== null) {
      // Revoke before clearing: the request needs no access token (public route).
      this.http
        .post(`${environment.apiUrl}${API_PREFIX.auth}/logout`, { refreshToken })
        .subscribe({ error: () => undefined });
    }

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

  private buildDevAuthResponse(user: User, identity: string): AuthResponse {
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
