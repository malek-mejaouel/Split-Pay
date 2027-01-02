/** Inbox category, decided by notification-service. */
export type NotificationCategory =
  | 'wallet'
  | 'expenses'
  | 'debts'
  | 'budgets'
  | 'recurring'
  | 'savings'
  | 'households'
  | 'account';

export type NotificationTone = 'green' | 'coral' | 'violet' | 'amber' | 'neutral';

/** Tab ids of the notifications page. */
export type NotificationFilter = 'all' | NotificationCategory;

/**
 * Notification-service `Notification` DTO.
 *
 * Named `AppNotification` to avoid clashing with the DOM `Notification` type.
 */
export interface AppNotification {
  id: string;
  /** Event behind the notification, e.g. `PAYMENT` or `RECURRING_DUE`. */
  type: string;
  category: NotificationCategory;
  /** Emoji shown inside the tile. */
  emoji: string;
  tone: NotificationTone;
  title: string;
  body: string;
  occurredAt: string;
  read: boolean;
}

/** Unread counter pushed by the notification service. */
export interface NotificationBadge {
  unread: number;
}
