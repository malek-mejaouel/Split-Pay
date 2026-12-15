import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '@env/environment';
import { MOCK_ROUND_UP_HISTORY, MOCK_ROUND_UP_SUMMARY, mockOf } from '../../mock';
import type {
  ContributionInput,
  ContributionSortField,
  GoalInput,
  GoalSortField,
  GoalStatusBackend,
  PageResponse,
  RoundUpEntry,
  RoundUpSummary,
  SavingsContributionDto,
  SavingsContributionStatus,
  SavingsGoalDto,
  SortDirection,
} from '../../models';
import { API_PREFIX } from '../constants/api-endpoints';

/** Query string accepted by `GET /api/savings/goals`. */
export interface GoalListQuery {
  status?: GoalStatusBackend | null;
  page?: number;
  size?: number;
  sort?: GoalSortField | null;
  direction?: SortDirection | null;
}

/** Query string accepted by `GET /api/savings/goals/{goalId}/contributions`. */
export interface ContributionListQuery {
  status?: SavingsContributionStatus | null;
  page?: number;
  size?: number;
  sort?: ContributionSortField | null;
  direction?: SortDirection | null;
}

/**
 * Savings — savings-service (`/api/savings` through the gateway).
 *
 * Goals and contributions are a full CRUD backed by the real service
 * (`environment.liveSavingsService`). The round-up figures have no backend
 * endpoint yet, so they keep returning the mock layer.
 */
@Injectable({ providedIn: 'root' })
export class SavingsApiService {
  private readonly http = inject(HttpClient);

  private get base(): string {
    return `${environment.apiUrl}${API_PREFIX.savings}`;
  }

  // ------------------------------------------------------------- goals (CRUD)

  /** `GET /api/savings/goals` — paginated, filterable, sorted. */
  listGoals(query: GoalListQuery = {}): Observable<PageResponse<SavingsGoalDto>> {
    return this.http.get<PageResponse<SavingsGoalDto>>(`${this.base}/goals`, {
      params: this.params({
        status: query.status,
        page: query.page,
        size: query.size,
        sort: query.sort,
        direction: query.direction,
      }),
    });
  }

  /** `GET /api/savings/goals/admin/all` — admin-wide goal list. */
  listAllGoals(query: GoalListQuery = {}): Observable<PageResponse<SavingsGoalDto>> {
    return this.http.get<PageResponse<SavingsGoalDto>>(`${this.base}/goals/admin/all`, {
      params: this.params({
        status: query.status,
        page: query.page,
        size: query.size,
        sort: query.sort,
        direction: query.direction,
      }),
    });
  }

  /** `GET /api/savings/goals/{id}`. */
  getGoal(id: string): Observable<SavingsGoalDto> {
    return this.http.get<SavingsGoalDto>(`${this.base}/goals/${id}`);
  }

  /** `POST /api/savings/goals` — 201 with the created goal. */
  createGoal(input: GoalInput): Observable<SavingsGoalDto> {
    return this.http.post<SavingsGoalDto>(`${this.base}/goals`, input);
  }

  /** `PUT /api/savings/goals/{id}`. */
  updateGoal(id: string, input: GoalInput): Observable<SavingsGoalDto> {
    return this.http.put<SavingsGoalDto>(`${this.base}/goals/${id}`, input);
  }

  /** `DELETE /api/savings/goals/{id}` — logical delete (status → CANCELLED). */
  deleteGoal(id: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/goals/${id}`);
  }

  /** `DELETE /api/savings/goals/admin/{id}` — admin-only logical cancellation. */
  cancelGoalAsAdmin(id: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/goals/admin/${id}`);
  }

  // ----------------------------------------------------- contributions (CRUD)

  /** `GET /api/savings/goals/{goalId}/contributions`. */
  listContributions(
    goalId: string,
    query: ContributionListQuery = {},
  ): Observable<PageResponse<SavingsContributionDto>> {
    return this.http.get<PageResponse<SavingsContributionDto>>(
      `${this.base}/goals/${goalId}/contributions`,
      {
        params: this.params({
          status: query.status,
          page: query.page,
          size: query.size,
          sort: query.sort,
          direction: query.direction,
        }),
      },
    );
  }

  /** `GET /api/savings/admin/contributions` — admin-wide contribution list. */
  listAllContributions(
    query: ContributionListQuery = {},
  ): Observable<PageResponse<SavingsContributionDto>> {
    return this.http.get<PageResponse<SavingsContributionDto>>(
      `${this.base}/admin/contributions`,
      {
        params: this.params({
          status: query.status,
          page: query.page,
          size: query.size,
          sort: query.sort,
          direction: query.direction,
        }),
      },
    );
  }

  /** `POST /api/savings/goals/{goalId}/contributions` (created as PENDING). */
  createContribution(goalId: string, input: ContributionInput): Observable<SavingsContributionDto> {
    return this.http.post<SavingsContributionDto>(
      `${this.base}/goals/${goalId}/contributions`,
      input,
    );
  }

  /** `PUT /api/savings/contributions/{id}` — only while PENDING. */
  updateContribution(id: string, input: ContributionInput): Observable<SavingsContributionDto> {
    return this.http.put<SavingsContributionDto>(`${this.base}/contributions/${id}`, input);
  }

  /** `PATCH /api/savings/contributions/{id}/status` — COMPLETED funds the goal. */
  setContributionStatus(
    id: string,
    status: SavingsContributionStatus,
  ): Observable<SavingsContributionDto> {
    return this.http.patch<SavingsContributionDto>(`${this.base}/contributions/${id}/status`, {
      status,
    });
  }

  /** `DELETE /api/savings/contributions/{id}` — logical delete (→ CANCELLED). */
  deleteContribution(id: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/contributions/${id}`);
  }

  // ---------------------------------------------------------------- round-ups

  /**
   * Round-up summary.
   *
   * The savings-service does not expose round-ups yet, so this stays on the
   * mock layer even while the rest of the module is live.
   */
  roundUpSummary(): Observable<RoundUpSummary> {
    return mockOf({
      ...MOCK_ROUND_UP_SUMMARY,
      dailySeries: [...MOCK_ROUND_UP_SUMMARY.dailySeries],
    });
  }

  /** Round-up history (mock — see {@link roundUpSummary}). */
  roundUpHistory(): Observable<RoundUpEntry[]> {
    return mockOf([...MOCK_ROUND_UP_HISTORY]);
  }

  /** Drops `undefined`/`null`/empty values so the URL only carries real filters. */
  private params(source: Record<string, string | number | null | undefined>): HttpParams {
    let params = new HttpParams();
    for (const [key, value] of Object.entries(source)) {
      if (value !== undefined && value !== null && value !== '') {
        params = params.set(key, String(value));
      }
    }
    return params;
  }
}
