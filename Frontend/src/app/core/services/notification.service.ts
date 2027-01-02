import { DestroyRef, Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';

import { environment } from '@env/environment';
import type { AppNotification } from '../../models';
import { NotificationApiService } from '../api/notification-api.service';
import { PreferencesService } from './preferences.service';
import { ToastService } from './toast.service';
import { TokenStorageService } from './token-storage.service';

const INBOX_URL = '/notifications';
/** Most pop-ups shown for one refresh; the rest is summed up in a last one. */
const MAX_POPUPS = 3;

/**
 * Unread-counter store, and the place where "how we learn about new
 * notifications" is decided.
 *
 * Today it polls the gateway on an interval. When the notification service
 * gains a WebSocket or SSE endpoint, only `start()` has to change: components
 * read the signals and never touch the transport.
 *
 * New notifications pop up on every page but the inbox, unless the user turned
 * "Push notifications" off in the settings.
 */
@Injectable({ providedIn: 'root' })
export class NotificationService {
  private readonly api = inject(NotificationApiService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly preferences = inject(PreferencesService);
  private readonly router = inject(Router);
  private readonly storage = inject(TokenStorageService);
  private readonly toasts = inject(ToastService);

  private readonly unreadCount = signal(0);
  private readonly arrivals = signal(0);
  private timer: number | null = null;
  private started = false;

  /** Whose notifications are in `known`, which holds the ones already seen by this page. */
  private ownerId: string | null = null;
  private known: Set<string> | null = null;

  readonly unread = this.unreadCount.asReadonly();
  readonly hasUnread = computed(() => this.unreadCount() > 0);
  /** Unread marker of the sidebar and top bar: hidden when push notifications are off. */
  readonly showMarker = computed(() => this.hasUnread() && this.preferences.liveNotifications());
  /** Bumped when something new arrived, so an open inbox can reload. */
  readonly version = this.arrivals.asReadonly();

  /** Starts the refresh loop (idempotent). Called once by the app shell. */
  start(): void {
    if (this.started) {
      return;
    }
    this.started = true;
    this.refresh();
    this.timer = globalThis.setInterval(() => this.refresh(), environment.notificationPollMs);
    this.destroyRef.onDestroy(() => this.stop());
  }

  stop(): void {
    if (this.timer !== null) {
      globalThis.clearInterval(this.timer);
      this.timer = null;
    }
  }

  /** Pulls the current unread count, then the inbox itself when the count went up. */
  refresh(): void {
    const userId = this.storage.user()?.id ?? null;
    if (userId !== this.ownerId) {
      this.ownerId = userId;
      this.known = null;
      this.unreadCount.set(0);
    }
    if (userId === null) {
      return;
    }
    this.api.badge().subscribe({
      next: ({ unread }) => {
        if (userId !== this.ownerId) {
          return;
        }
        const increased = unread > this.unreadCount();
        this.unreadCount.set(unread);
        if (this.known === null || increased) {
          this.loadArrivals(userId);
        }
      },
      // Background poll: the next one tries again.
      error: () => undefined,
    });
  }

  /** Optimistic update after the user opened / cleared the inbox. */
  setUnread(count: number): void {
    this.unreadCount.set(Math.max(0, count));
  }

  private loadArrivals(userId: string): void {
    this.api.list().subscribe({
      next: (items) => {
        if (userId !== this.ownerId) {
          return;
        }
        const known = this.known;
        this.known = new Set(items.map((item) => item.id));
        // The first load only records what was already there.
        const fresh = known === null ? [] : items.filter((item) => !item.read && !known.has(item.id));
        if (fresh.length > 0) {
          this.arrivals.update((version) => version + 1);
          this.announce(fresh);
        }
      },
      error: () => undefined,
    });
  }

  private announce(fresh: readonly AppNotification[]): void {
    if (!this.preferences.liveNotifications() || this.router.url.startsWith(INBOX_URL)) {
      return;
    }
    for (const item of fresh.slice(0, MAX_POPUPS)) {
      this.toasts.notify({ title: item.title, message: item.body, emoji: item.emoji, link: INBOX_URL });
    }
    const more = fresh.length - MAX_POPUPS;
    if (more > 0) {
      this.toasts.notify({ title: `${more} more`, message: 'Open your inbox to read them all.', emoji: '🔔', link: INBOX_URL });
    }
  }
}
