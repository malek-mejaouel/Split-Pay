import { Injectable, inject } from '@angular/core';
import { Observable, catchError, forkJoin, map, of, shareReplay } from 'rxjs';

import { GroupApiService } from '@app/core/api/group-api.service';
import type { GroupMember } from '@app/models';

/** A person shown next to a debt: from the household members, or a short id fallback. */
export interface DebtPerson {
  userId: string;
  name: string;
  initials: string;
  avatarColor: GroupMember['avatarColor'];
  you: boolean;
}

/**
 * The settlement-service only stores user ids; names come from the household members
 * (account-service `GET /api/groups/{id}/members`). Members are cached per household.
 */
@Injectable({ providedIn: 'root' })
export class SettlementPeopleService {
  private readonly groups = inject(GroupApiService);
  private readonly cache = new Map<string, Observable<GroupMember[]>>();

  members(groupId: string): Observable<GroupMember[]> {
    let members = this.cache.get(groupId);
    if (!members) {
      members = this.groups.members(groupId).pipe(
        catchError(() => of<GroupMember[]>([])),
        shareReplay(1),
      );
      this.cache.set(groupId, members);
    }
    return members;
  }

  /** userId -> member, for every household in `groupIds`. */
  directory(groupIds: string[]): Observable<Map<string, GroupMember>> {
    const unique = [...new Set(groupIds)];
    if (unique.length === 0) {
      return of(new Map());
    }
    return forkJoin(unique.map((id) => this.members(id))).pipe(
      map((lists) => new Map(lists.flat().map((member) => [member.userId, member]))),
    );
  }

  person(directory: Map<string, GroupMember>, userId: string, currentUserId?: string): DebtPerson {
    const member = directory.get(userId);
    const you = userId === currentUserId;
    if (member) {
      return { userId, name: you ? 'You' : member.fullName, initials: member.initials,
        avatarColor: member.avatarColor, you };
    }
    return { userId, name: you ? 'You' : `Member ${userId.slice(0, 4)}`, initials: '?',
      avatarColor: 'lavender', you };
  }
}
