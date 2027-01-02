import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  inject,
  signal,
  untracked,
} from '@angular/core';

import { environment } from '@env/environment';
import { NotificationApiService } from '@app/core/api/notification-api.service';
import { ClockService } from '@app/core/services/clock.service';
import { NotificationService } from '@app/core/services/notification.service';
import { AppButtonComponent } from '@app/shared/components/button/button';
import { AppCardComponent } from '@app/shared/components/card/card';
import { AppEmptyStateComponent } from '@app/shared/components/empty-state/empty-state';
import { AppErrorStateComponent } from '@app/shared/components/error-state/error-state';
import { IconComponent } from '@app/shared/components/icon/icon';
import { AppPageHeaderComponent } from '@app/shared/components/page-header/page-header';
import { AppSkeletonComponent } from '@app/shared/components/skeleton/skeleton';
import { AppTabsComponent, type TabItem } from '@app/shared/components/tabs/tabs';
import { relativeTime } from '@app/shared/utils/date-format';
import type {
  AppNotification,
  NotificationCategory,
  NotificationFilter,
  NotificationTone,
} from '@app/models';

const CATEGORIES: readonly { id: NotificationCategory; label: string; emoji: string }[] = [
  { id: 'wallet', label: 'Wallet', emoji: '💸' },
  { id: 'expenses', label: 'Expenses', emoji: '🧾' },
  { id: 'debts', label: 'Debts', emoji: '🤝' },
  { id: 'budgets', label: 'Budgets', emoji: '📊' },
  { id: 'recurring', label: 'Recurring', emoji: '🔁' },
  { id: 'savings', label: 'Savings', emoji: '🎯' },
  { id: 'households', label: 'Households', emoji: '🏡' },
  { id: 'account', label: 'Account', emoji: '👤' },
];

/** Row view-model with the relative timestamp already resolved. */
interface NotificationRow {
  id: string;
  emoji: string;
  tone: NotificationTone;
  title: string;
  body: string;
  read: boolean;
  time: string;
}

/**
 * Inbox page — replaces the React `Notifications` screen.
 *
 * The React `read` flag (badge `3 → 0`) is now real: the shell unread dot is
 * cleared on arrival. The whole inbox is loaded once, so every category tab can
 * show its own unread count.
 */
@Component({
  selector: 'app-notifications-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    AppPageHeaderComponent,
    AppCardComponent,
    AppTabsComponent,
    AppSkeletonComponent,
    AppEmptyStateComponent,
    AppErrorStateComponent,
    AppButtonComponent,
    IconComponent,
  ],
  template: `
    <app-page-header
      title="Notifications"
      subtitle="The useful stuff. No spam, promise."
    >
      <button appButton variant="ghost" type="button" (click)="markAllRead()">
        Mark all as read
      </button>
    </app-page-header>

    <section appCard class="notification-list">
      <app-tabs [items]="tabs()" [(active)]="filter" />

      @if (loading()) {
        <app-skeleton />
      } @else if (error()) {
        <app-error-state
          title="That didn’t go through"
          message="Your notifications are safe. Try again."
          [retryable]="true"
          (retried)="reload()"
        />
      } @else if (rows().length === 0) {
        @if (category(); as c) {
          <app-empty-state
            [emoji]="c.emoji"
            [title]="'Nothing in ' + c.label + ' yet'"
            message="New notifications of this category will land here."
          />
        } @else {
          <app-empty-state
            emoji="🔔"
            title="You’re all caught up"
            message="Payments, budgets, recurring bills and more will land here."
          />
        }
      } @else {
        @for (item of rows(); track item.id) {
          <div [class]="item.read ? 'notification-row' : 'notification-row new'">
            <span class="category-icon large {{ item.tone }}">{{ item.emoji }}</span>
            <div>
              <strong>{{ item.title }}</strong>
              <p>{{ item.body }}</p>
              <small>{{ item.time }}</small>
            </div>
            <button type="button" (click)="markRead(item.id)">
              <app-icon name="more" />
            </button>
          </div>
        }
      }
    </section>
  `,
})
export class NotificationsPage {
  private readonly api = inject(NotificationApiService);
  private readonly notifications = inject(NotificationService);
  private readonly clock = inject(ClockService);

  protected readonly filter = signal<NotificationFilter>('all');
  protected readonly items = signal<readonly AppNotification[]>([]);
  protected readonly loading = signal(true);
  protected readonly error = signal(false);

  protected readonly category = computed(() => CATEGORIES.find(({ id }) => id === this.filter()));

  /** Rows of the selected tab. Real notifications need the real clock, not the frozen demo one. */
  protected readonly rows = computed<readonly NotificationRow[]>(() => {
    const now = environment.liveNotifications ? new Date() : this.clock.now();
    const filter = this.filter();
    const shown = this.items().filter((item) => filter === 'all' || item.category === filter);
    return shown.map((item) => ({
      id: item.id,
      emoji: item.emoji,
      tone: item.tone,
      title: item.title,
      body: item.body,
      read: item.read,
      time: relativeTime(item.occurredAt, now, 'long'),
    }));
  });


  protected readonly tabs = computed<readonly TabItem<NotificationFilter>[]>(() => {
    const unread = this.items().filter((item) => !item.read);
    return [
      { id: 'all', label: 'All', badge: unread.length },
      ...CATEGORIES.map(({ id, label }) => ({
        id,
        label,
        badge: unread.filter((item) => item.category === id).length,
      })),
    ];
  });

  constructor() {
    // The React shell cleared the unread dot when you opened the inbox.
    this.notifications.setUnread(0);
    this.reload();

    // Something new arrived while the inbox is open: refresh it in place.
    const opened = this.notifications.version();
    effect(() => {
      if (this.notifications.version() !== opened) {
        untracked(() => this.fetch());
      }
    });
  }

  protected markAllRead(): void {
    this.api.markAllRead().subscribe({
      next: () => {
        this.items.update((list) => list.map((item) => ({ ...item, read: true })));
        this.notifications.setUnread(0);
      },
      error: () => {
        /* the error interceptor already surfaced a toast */
      },
    });
  }

  protected markRead(id: string): void {
    this.api.markRead(id).subscribe({
      next: (updated) => {
        this.items.update((list) =>
          list.map((item) => (item.id === updated.id ? updated : item)),
        );
        this.notifications.setUnread(this.items().filter((item) => !item.read).length);
      },
      error: () => {
        /* the error interceptor already surfaced a toast */
      },
    });
  }

  protected reload(): void {
    this.loading.set(true);
    this.error.set(false);
    this.fetch();
  }

  private fetch(): void {
    this.api.list().subscribe({
      next: (items) => {
        this.items.set(items);
        this.loading.set(false);
      },
      error: () => {
        this.error.set(true);
        this.loading.set(false);
      },
    });
  }
}
