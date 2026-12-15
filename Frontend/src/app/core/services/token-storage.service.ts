import { Injectable, signal } from '@angular/core';

import type { User } from '../../models';
import { STORAGE_KEYS } from '../constants/api-endpoints';

/**
 * Owns the JWT + current user in memory (signals) and in `localStorage`.
 *
 * This service deliberately has **no** dependency on `HttpClient`, so it can be
 * injected from interceptors without creating a DI cycle.
 */
@Injectable({ providedIn: 'root' })
export class TokenStorageService {
  private readonly accessToken = signal<string | null>(this.readToken());
  private readonly storedRefreshToken = signal<string | null>(this.safeRead(STORAGE_KEYS.refreshToken));
  private readonly storedIdToken = signal<string | null>(this.safeRead(STORAGE_KEYS.idToken));
  private readonly storedTokenExpiry = signal<number | null>(this.readTokenExpiry());
  private readonly devIdentity = signal<string | null>(this.readIdentity());
  private readonly currentUser = signal<User | null>(this.readUser());

  /** Read-only view of the bearer token. */
  readonly token = this.accessToken.asReadonly();
  readonly refreshToken = this.storedRefreshToken.asReadonly();
  readonly idToken = this.storedIdToken.asReadonly();
  readonly tokenExpiresAt = this.storedTokenExpiry.asReadonly();

  /**
   * Read-only view of the dev identity (the `X-Dev-User` value). Non-null means
   * the session is authenticated against the `dev` profile of the backend.
   */
  readonly identity = this.devIdentity.asReadonly();

  /** Read-only view of the signed-in user. */
  readonly user = this.currentUser.asReadonly();

  setSession(token: string, user: User, rememberMe: boolean): void {
    this.clear();
    this.accessToken.set(token);
    this.currentUser.set(user);
    this.write(STORAGE_KEYS.token, token, rememberMe);
    this.write(STORAGE_KEYS.user, JSON.stringify(user), rememberMe);
  }

  setOAuthSession(
    accessToken: string,
    refreshToken: string,
    idToken: string,
    expiresInSeconds: number,
    rememberMe: boolean,
  ): void {
    this.clear();
    const expiresAt = Date.now() + expiresInSeconds * 1000;
    this.accessToken.set(accessToken);
    this.storedRefreshToken.set(refreshToken);
    this.storedIdToken.set(idToken);
    this.storedTokenExpiry.set(expiresAt);
    this.write(STORAGE_KEYS.token, accessToken, rememberMe);
    this.write(STORAGE_KEYS.refreshToken, refreshToken, rememberMe);
    this.write(STORAGE_KEYS.idToken, idToken, rememberMe);
    this.write(STORAGE_KEYS.tokenExpiresAt, String(expiresAt), rememberMe);
  }

  updateOAuthTokens(
    accessToken: string,
    refreshToken: string,
    expiresInSeconds: number,
    idToken?: string,
  ): void {
    const expiresAt = Date.now() + expiresInSeconds * 1000;
    this.accessToken.set(accessToken);
    this.storedRefreshToken.set(refreshToken);
    this.storedTokenExpiry.set(expiresAt);
    this.write(STORAGE_KEYS.token, accessToken, this.isPersistentSession());
    this.write(STORAGE_KEYS.refreshToken, refreshToken, this.isPersistentSession());
    this.write(STORAGE_KEYS.tokenExpiresAt, String(expiresAt), this.isPersistentSession());
    if (idToken) {
      this.storedIdToken.set(idToken);
      this.write(STORAGE_KEYS.idToken, idToken, this.isPersistentSession());
    }
  }

  /**
   * Stores the dev identity instead of a JWT. `user` is `null` while the
   * profile is still being fetched (right after login / register).
   *
   * When `rememberMe` is `false` the session stays in memory only, so closing
   * the tab signs the user out.
   */
  setIdentity(identity: string, user: User | null, rememberMe: boolean): void {
    this.accessToken.set(null);
    this.storedRefreshToken.set(null);
    this.storedIdToken.set(null);
    this.storedTokenExpiry.set(null);
    this.safeRemove(STORAGE_KEYS.token);
    this.safeRemove(STORAGE_KEYS.refreshToken);
    this.safeRemove(STORAGE_KEYS.idToken);
    this.safeRemove(STORAGE_KEYS.tokenExpiresAt);
    this.devIdentity.set(identity);
    this.currentUser.set(user);
    this.write(STORAGE_KEYS.identity, identity, rememberMe);
    if (user === null) {
      this.safeRemove(STORAGE_KEYS.user);
    } else {
      this.write(STORAGE_KEYS.user, JSON.stringify(user), rememberMe);
    }
  }

  setUser(user: User): void {
    this.currentUser.set(user);
    this.write(STORAGE_KEYS.user, JSON.stringify(user), this.isPersistentSession());
    if (user.avatarUrl) {
      this.write(`${STORAGE_KEYS.avatarPrefix}${user.id}`, user.avatarUrl, true);
    }
  }

  avatarFor(userId: string): string | null {
    return this.safeRead(`${STORAGE_KEYS.avatarPrefix}${userId}`);
  }

  clear(): void {
    this.accessToken.set(null);
    this.storedRefreshToken.set(null);
    this.storedIdToken.set(null);
    this.storedTokenExpiry.set(null);
    this.devIdentity.set(null);
    this.currentUser.set(null);
    this.safeRemove(STORAGE_KEYS.token);
    this.safeRemove(STORAGE_KEYS.refreshToken);
    this.safeRemove(STORAGE_KEYS.user);
    this.safeRemove(STORAGE_KEYS.identity);
  }

  private readToken(): string | null {
    return this.safeRead(STORAGE_KEYS.token);
  }

  private readIdentity(): string | null {
    return this.safeRead(STORAGE_KEYS.identity);
  }

  private readTokenExpiry(): number | null {
    const raw = this.safeRead(STORAGE_KEYS.tokenExpiresAt);
    const expiry = raw === null ? Number.NaN : Number(raw);
    return Number.isFinite(expiry) ? expiry : null;
  }

  private readUser(): User | null {
    const raw = this.safeRead(STORAGE_KEYS.user);
    if (raw === null) {
      return null;
    }
    try {
      return JSON.parse(raw) as User;
    } catch {
      return null;
    }
  }

  private safeRead(key: string): string | null {
    try {
      return globalThis.localStorage?.getItem(key) ?? globalThis.sessionStorage?.getItem(key) ?? null;
    } catch {
      return null;
    }
  }

  private write(key: string, value: string, persistent: boolean): void {
    try {
      const target = persistent ? globalThis.localStorage : globalThis.sessionStorage;
      const other = persistent ? globalThis.sessionStorage : globalThis.localStorage;
      target?.setItem(key, value);
      other?.removeItem(key);
    } catch {
      /* storage unavailable (private mode) — keep the in-memory session */
    }
  }

  private safeRemove(key: string): void {
    try {
      globalThis.localStorage?.removeItem(key);
      globalThis.sessionStorage?.removeItem(key);
    } catch {
      /* ignore */
    }
  }

  private isPersistentSession(): boolean {
    try {
      const localToken = globalThis.localStorage?.getItem(STORAGE_KEYS.token);
      const localIdentity = globalThis.localStorage?.getItem(STORAGE_KEYS.identity);
      return localToken != null || localIdentity != null;
    } catch {
      return false;
    }
  }
}
