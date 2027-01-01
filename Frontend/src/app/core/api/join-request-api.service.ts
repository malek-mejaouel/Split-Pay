import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import type { Observable } from 'rxjs';

import { environment } from '@env/environment';
import type { DiscoverableGroup, JoinRequest } from '../../models/join-request.model';
import { API_PREFIX } from '../constants/api-endpoints';

/** Asking to join a household — Account service (`/api/groups` through the gateway). */
@Injectable({ providedIn: 'root' })
export class JoinRequestApiService {
  private readonly http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}${API_PREFIX.groups}`;

  /** Households the caller is not a member of. */
  discover(): Observable<DiscoverableGroup[]> {
    return this.http.get<DiscoverableGroup[]>(`${this.base}/discover`);
  }

  /** Pending requests of the households the caller owns. */
  toReview(): Observable<JoinRequest[]> {
    return this.http.get<JoinRequest[]>(`${this.base}/join-requests`);
  }

  request(groupId: string): Observable<void> {
    return this.http.post<void>(`${this.base}/${groupId}/join-requests`, {});
  }

  /** Owner only. */
  approve(groupId: string, userId: string): Observable<unknown> {
    return this.http.post(`${this.base}/${groupId}/join-requests/${userId}/approve`, {});
  }

  /** The owner declines a request, or the requester withdraws their own. */
  remove(groupId: string, userId: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/${groupId}/join-requests/${userId}`);
  }
}
