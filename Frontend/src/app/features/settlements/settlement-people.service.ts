import { Injectable, inject } from '@angular/core';
import { Observable, catchError, forkJoin, map, of, shareReplay } from 'rxjs';

import { GroupApiService } from '@app/core/api/group-api.service';
import { TokenStorageService } from '@app/core/services/token-storage.service';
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
 * (account-service `GET /api/groups/{id}/members`). Members are cached per household
 * and per signed-in user, so one account never sees names loaded by another.
 */
@Injectable({ providedIn: 'root' })
export class SettlementPeopleService {
  private readonly groups = inject(GroupApiService);
  private readonly storage = inject(TokenStorageService);
  private readonly cache = new Map<string, Observable<GroupMember[]>>();

  members(groupId: string): Observable<GroupMember[]> {
    const key = `${this.storage.user()?.id ?? ''}:${groupId}`;
    let members = this.cache.get(key);
    if (!members) {
      members = this.groups.members(groupId).pipe(
        catchError(() => {
          this.cache.delete(key); // retry next time instead of remembering the failure
          return of<GroupMember[]>([]);
        }),
        shareReplay(1),
      );
      this.cache.set(key, members);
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
