import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '@env/environment';
import { MOCK_NOTIFICATIONS, mockOf } from '../../mock';
import type { AppNotification, NotificationBadge } from '../../models';
import { API_PREFIX } from '../constants/api-endpoints';

/**
 * Inbox — Notification service (`/api/notifications` through the gateway).
 */
@Injectable({ providedIn: 'root' })
export class NotificationApiService {
  private readonly http = inject(HttpClient);

  private get base(): string {
    return `${environment.apiUrl}${API_PREFIX.notifications}`;
  }

  /** The whole inbox, most recent first. */
  list(): Observable<AppNotification[]> {
    if (!environment.liveNotifications) {
      return mockOf([...MOCK_NOTIFICATIONS]);
    }
    return this.http.get<AppNotification[]>(this.base);
  }

  markAllRead(): Observable<AppNotification[]> {
    if (!environment.liveNotifications) {
      return mockOf(MOCK_NOTIFICATIONS.map((item) => ({ ...item, read: true })));
    }
    return this.http.post<AppNotification[]>(`${this.base}/read-all`, {});
  }

  markRead(id: string): Observable<AppNotification> {
    if (!environment.liveNotifications) {
      const found = MOCK_NOTIFICATIONS.find((item) => item.id === id) ?? MOCK_NOTIFICATIONS[0];
      return mockOf({ ...found, read: true });
    }
    return this.http.patch<AppNotification>(`${this.base}/${id}/read`, {});
  }

  /** Lightweight endpoint used by the polling loop for the unread badge. */
  badge(): Observable<NotificationBadge> {
    if (!environment.liveNotifications) {
      return mockOf<NotificationBadge>({
        unread: MOCK_NOTIFICATIONS.filter((item) => !item.read).length,
      });
    }
    return this.http.get<NotificationBadge>(`${this.base}/badge`);
  }
}
