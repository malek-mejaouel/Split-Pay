import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';

import { environment } from '@env/environment';
import type {
  CreateGroupRequest,
  Group,
  GroupMember,
  GroupMemberRecord,
  GroupSummary,
  TimelineEntry,
} from '../../models';
import { API_PREFIX } from '../constants/api-endpoints';
import { TokenStorageService } from '../services/token-storage.service';

interface GroupRecord {
  id: string;
  name: string;
  description: string | null;
  ownerId: string;
  memberCount: number;
  createdAt: string;
}

const COLORS = ['lavender', 'mint', 'coral', 'blue'] as const;

function initials(firstName: string, lastName: string): string {
  return `${firstName.trim().charAt(0)}${lastName.trim().charAt(0)}`.toUpperCase() || '?';
}

function colorFor(id: string): GroupMember['avatarColor'] {
  const hash = [...id].reduce((sum, char) => sum + char.charCodeAt(0), 0);
  return COLORS[hash % COLORS.length];
}

function toMember(record: GroupMemberRecord, currentUserId: string | undefined): GroupMember {
  return {
    userId: record.userId,
    fullName: `${record.firstName} ${record.lastName}`.trim(),
    initials: initials(record.firstName, record.lastName),
    avatarColor: colorFor(record.userId),
    you: record.userId === currentUserId,
    role: record.role,
  };
}

function toGroup(record: GroupRecord): Group {
  return {
    id: record.id,
    name: record.name,
    ownerId: record.ownerId,
    emoji: '🏠',
    accent: 'violet',
    address: record.description,
    since: record.createdAt,
    isPrimary: false,
    inviteCode: null,
    members: [],
    yourNetBalance: 0,
    expenseCountThisMonth: 0,
    balances: [],
  };
}

function toSummary(record: GroupRecord): GroupSummary {
  return {
    id: record.id,
    name: record.name,
    emoji: '🏠',
    accent: 'violet',
    memberCount: record.memberCount,
    members: [],
    yourNetBalance: 0,
    inviteCode: null,
  };
}

/**
 * Households — Account service (`/api/groups` through the gateway).
 */
@Injectable({ providedIn: 'root' })
export class GroupApiService {
  private readonly http = inject(HttpClient);
  private readonly storage = inject(TokenStorageService);

  private get base(): string {
    return `${environment.apiUrl}${API_PREFIX.groups}`;
  }

  /** Tiles of the households page. */
  list(): Observable<GroupSummary[]> {
    return this.http.get<GroupRecord[]>(this.base).pipe(
      map((groups) => groups.map(toSummary)),
    );
  }

  /** Full group payload (members + balances). */
  get(id: string): Observable<Group> {
    return this.http.get<GroupRecord>(`${this.base}/${id}`).pipe(map(toGroup));
  }

  /** Active member list, enriched with local avatar initials and colors. */
  members(id: string): Observable<GroupMember[]> {
    return this.http.get<GroupMemberRecord[]>(`${this.base}/${id}/members`).pipe(
      map((members) => members.map((member) => toMember(member, this.storage.user()?.id))),
    );
  }

  create(request: CreateGroupRequest): Observable<Group> {
    return this.http.post<GroupRecord>(this.base, request).pipe(map(toGroup));
  }

  addMember(groupId: string, email: string): Observable<GroupMember> {
    return this.http
      .post<GroupMemberRecord>(`${this.base}/${groupId}/members`, { email })
      .pipe(map((member) => toMember(member, this.storage.user()?.id)));
  }

  /** Expense timeline is supplied by the expense service for older dashboard views. */
  timeline(id: string): Observable<TimelineEntry[]> {
    return this.http.get<TimelineEntry[]>(`${this.base}/${id}/timeline`);
  }

  removeMember(groupId: string, userId: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/${groupId}/members/${userId}`);
  }
}
