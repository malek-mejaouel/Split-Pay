import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '@env/environment';
import type {
  GroupMemberRecord,
  PageResponse,
  SavingsContributionDto,
  SavingsGoalDto,
} from '../../models';
import { API_PREFIX } from '../constants/api-endpoints';
import { SavingsApiService } from './savings-api.service';

export interface AdminUserRecord {
  id: string;
  email: string;
  firstName: string;
  lastName: string;
  phone: string | null;
  status: string;
  kycStatus: string;
  createdAt: string;
  updatedAt: string;
}

export interface AdminCreateUserRequest {
  email: string;
  firstName: string;
  lastName: string;
  phone: string | null;
}

export interface AdminUpdateUserRequest {
  firstName: string;
  lastName: string;
  phone: string | null;
}

export type AdminUserStatus = 'ACTIVE' | 'CLOSED';

export interface AdminGroupRecord {
  id: string;
  name: string;
  description: string | null;
  ownerId: string;
  memberCount: number;
  createdAt: string;
}

export interface AdminKycRequestRecord {
  id: string;
  userId: string;
  documentType: string;
  status: 'PENDING' | 'VALIDATED' | 'REJECTED';
  rejectionReason: string | null;
  createdAt: string;
}

export type AdminKycDecision = 'VALIDATED' | 'REJECTED';

@Injectable({ providedIn: 'root' })
export class AdminApiService {
  private readonly http = inject(HttpClient);
  private readonly savings = inject(SavingsApiService);

  listUsers(): Observable<AdminUserRecord[]> {
    return this.http.get<AdminUserRecord[]>(`${environment.apiUrl}${API_PREFIX.accounts}`);
  }

  createUser(request: AdminCreateUserRequest): Observable<AdminUserRecord> {
    return this.http.post<AdminUserRecord>(
      `${environment.apiUrl}${API_PREFIX.accounts}/admin`,
      request,
    );
  }

  updateUser(id: string, request: AdminUpdateUserRequest): Observable<AdminUserRecord> {
    return this.http.put<AdminUserRecord>(
      `${environment.apiUrl}${API_PREFIX.accounts}/admin/${id}`,
      request,
    );
  }

  setUserStatus(id: string, status: AdminUserStatus): Observable<AdminUserRecord> {
    return this.http.patch<AdminUserRecord>(
      `${environment.apiUrl}${API_PREFIX.accounts}/admin/${id}/status`,
      { status },
    );
  }

  listGoals(): Observable<PageResponse<SavingsGoalDto>> {
    return this.savings.listAllGoals({ page: 0, size: 100, sort: 'createdAt', direction: 'desc' });
  }

  listContributions(): Observable<PageResponse<SavingsContributionDto>> {
    return this.savings.listAllContributions({
      page: 0,
      size: 100,
      sort: 'contributionDate',
      direction: 'desc',
    });
  }

  listGroups(): Observable<AdminGroupRecord[]> {
    return this.http.get<AdminGroupRecord[]>(`${environment.apiUrl}${API_PREFIX.groups}/admin`);
  }

  listGroupMembers(groupId: string): Observable<GroupMemberRecord[]> {
    return this.http.get<GroupMemberRecord[]>(
      `${environment.apiUrl}${API_PREFIX.groups}/admin/${groupId}/members`,
    );
  }

  updateGroup(group: AdminGroupRecord, name: string): Observable<AdminGroupRecord> {
    return this.http.put<AdminGroupRecord>(
      `${environment.apiUrl}${API_PREFIX.groups}/admin/${group.id}`,
      { name, description: group.description },
    );
  }

  addGroupMember(groupId: string, email: string): Observable<GroupMemberRecord> {
    return this.http.post<GroupMemberRecord>(
      `${environment.apiUrl}${API_PREFIX.groups}/admin/${groupId}/members`,
      { email },
    );
  }

  removeGroupMember(groupId: string, userId: string): Observable<void> {
    return this.http.delete<void>(
      `${environment.apiUrl}${API_PREFIX.groups}/admin/${groupId}/members/${userId}`,
    );
  }

  listPendingKyc(): Observable<AdminKycRequestRecord[]> {
    return this.http.get<AdminKycRequestRecord[]>(`${environment.apiUrl}${API_PREFIX.kyc}`, {
      params: { status: 'PENDING' },
    });
  }

  reviewKyc(
    requestId: string,
    status: AdminKycDecision,
    rejectionReason: string | null = null,
  ): Observable<AdminKycRequestRecord> {
    return this.http.patch<AdminKycRequestRecord>(
      `${environment.apiUrl}${API_PREFIX.kyc}/${requestId}`,
      { status, rejectionReason },
    );
  }
}
