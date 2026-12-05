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
  private readonly devIdentity = signal<string | null>(this.readIdentity());
  private readonly currentUser = signal<User | null>(this.readUser());

  /** Read-only view of the bearer token. */
  readonly token = this.accessToken.asReadonly();

  /**
   * Read-only view of the dev identity (the `X-Dev-User` value). Non-null means
   * the session is authenticated against the `dev` profile of the backend.
   */
  readonly identity = this.devIdentity.asReadonly();

  /** Read-only view of the signed-in user. */
  readonly user = this.currentUser.asReadonly();

  setSession(token: string, user: User, rememberMe: boolean): void {
    this.accessToken.set(token);
    this.currentUser.set(user);
    this.safeWrite(STORAGE_KEYS.token, token);
    this.safeWrite(STORAGE_KEYS.user, JSON.stringify(user));
    if (!rememberMe) {
      // Kept in memory only: the session dies with the tab.
      this.safeRemove(STORAGE_KEYS.refreshToken);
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
    this.devIdentity.set(identity);
    this.currentUser.set(user);

    if (!rememberMe) {
      this.safeRemove(STORAGE_KEYS.identity);
      this.safeRemove(STORAGE_KEYS.user);
      return;
    }

    this.safeWrite(STORAGE_KEYS.identity, identity);
    if (user === null) {
      this.safeRemove(STORAGE_KEYS.user);
    } else {
      this.safeWrite(STORAGE_KEYS.user, JSON.stringify(user));
    }
  }

  setUser(user: User): void {
    this.currentUser.set(user);
    this.safeWrite(STORAGE_KEYS.user, JSON.stringify(user));
  }

  clear(): void {
    this.accessToken.set(null);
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
      return globalThis.localStorage?.getItem(key) ?? null;
    } catch {
      return null;
    }
  }

  private safeWrite(key: string, value: string): void {
    try {
      globalThis.localStorage?.setItem(key, value);
    } catch {
      /* storage unavailable (private mode) — keep the in-memory session */
    }
  }

  private safeRemove(key: string): void {
    try {
      globalThis.localStorage?.removeItem(key);
    } catch {
      /* ignore */
    }
  }
}
