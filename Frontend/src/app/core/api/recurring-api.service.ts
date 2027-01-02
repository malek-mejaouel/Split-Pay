import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { EMPTY, Observable, expand, map, reduce } from 'rxjs';

import { environment } from '@env/environment';
import type {
  RecurringOccurrenceDto,
  RecurringOccurrenceInput,
  RecurringRuleDto,
  RecurringRuleInput,
} from '../../models';
import { API_PREFIX } from '../constants/api-endpoints';

/** The fields used from the Spring `Page` returned by recurring-service. */
interface SpringPage<T> {
  content: T[];
  number: number;
  last: boolean;
}

/** Largest page accepted by recurring-service. */
const PAGE_SIZE = 100;

/**
 * Recurring expenses — recurring-service (`/api/recurring` through the gateway).
 * Always live: this module has no mock layer.
 */
@Injectable({ providedIn: 'root' })
export class RecurringApiService {
  private readonly http = inject(HttpClient);

  private get base(): string {
    return `${environment.apiUrl}${API_PREFIX.recurring}`;
  }

  // ------------------------------------------------------------- rules (CRUD)

  /** `GET /api/recurring?groupId=` — every rule of a household. */
  listByGroup(groupId: string): Observable<RecurringRuleDto[]> {
    return this.all<RecurringRuleDto>(this.base, { groupId });
  }

  /** `POST /api/recurring` — the signed-in user becomes the payer. */
  create(input: RecurringRuleInput): Observable<RecurringRuleDto> {
    return this.http.post<RecurringRuleDto>(this.base, input);
  }

  /** `PUT /api/recurring/{id}` — payer only. */
  update(id: string, input: RecurringRuleInput): Observable<RecurringRuleDto> {
    return this.http.put<RecurringRuleDto>(`${this.base}/${id}`, input);
  }

  /** `PATCH /api/recurring/{id}/active` — pause / resume, payer only. */
  setActive(id: string, active: boolean): Observable<RecurringRuleDto> {
    return this.http.patch<RecurringRuleDto>(`${this.base}/${id}/active`, { active });
  }

  /** `DELETE /api/recurring/{id}` — also removes its occurrences, payer only. */
  delete(id: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/${id}`);
  }

  // ------------------------------------------------------- occurrences (CRUD)

  /** `GET /api/recurring/{id}/occurrences` — payer only. */
  listOccurrences(ruleId: string): Observable<RecurringOccurrenceDto[]> {
    return this.all<RecurringOccurrenceDto>(`${this.base}/${ruleId}/occurrences`);
  }

  /** `POST /api/recurring/{id}/occurrences` — created as PLANNED. */
  createOccurrence(ruleId: string, input: RecurringOccurrenceInput): Observable<RecurringOccurrenceDto> {
    return this.http.post<RecurringOccurrenceDto>(`${this.base}/${ruleId}/occurrences`, input);
  }

  /** `PUT /api/recurring/occurrences/{id}` — only while PLANNED. */
  updateOccurrence(id: string, input: RecurringOccurrenceInput): Observable<RecurringOccurrenceDto> {
    return this.http.put<RecurringOccurrenceDto>(`${this.base}/occurrences/${id}`, input);
  }

  /** `POST /api/recurring/occurrences/{id}/cancel`. */
  cancelOccurrence(id: string): Observable<RecurringOccurrenceDto> {
    return this.http.post<RecurringOccurrenceDto>(`${this.base}/occurrences/${id}/cancel`, {});
  }

  /**
   * `POST /api/recurring/occurrences/{id}/trigger` — creates the expense of this
   * due date. `CREATED` follows once recurring-service hears `expense.created`.
   * `paidFromWallet` charges the signed-in payer's wallet.
   */
  triggerOccurrence(id: string, paidFromWallet: boolean): Observable<RecurringOccurrenceDto> {
    return this.http.post<RecurringOccurrenceDto>(`${this.base}/occurrences/${id}/trigger`, {}, {
      params: { paidFromWallet },
    });
  }

  /** Follows the pagination until the last page. */
  private all<T>(url: string, filters: Record<string, string> = {}): Observable<T[]> {
    const page = (index: number) =>
      this.http.get<SpringPage<T>>(url, { params: { ...filters, page: index, size: PAGE_SIZE } });

    return page(0).pipe(
      expand((result) => (result.last ? EMPTY : page(result.number + 1))),
      map((result) => result.content),
      reduce((items, content) => [...items, ...content], [] as T[]),
    );
  }
}
