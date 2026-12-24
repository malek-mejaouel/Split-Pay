import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { EMPTY, Observable, expand, map, reduce } from 'rxjs';

import { environment } from '@env/environment';
import type {
  DebtDto,
  RecurringOccurrenceDto,
  RecurringRuleDto,
  RecurringRuleInput,
  UpdateDebtInput,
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

/** Every debt and recurring bill of the application. The services answer 403 without ROLE_ADMIN. */
@Injectable({ providedIn: 'root' })
export class AdminRecordsApiService {
  private readonly http = inject(HttpClient);
  private readonly debts = `${environment.apiUrl}${API_PREFIX.settlementService}/admin/debts`;
  private readonly recurring = `${environment.apiUrl}${API_PREFIX.recurring}/admin`;

  // ------------------------------------------------------------------- debts

  listDebts(): Observable<DebtDto[]> {
    return this.http.get<DebtDto[]>(this.debts);
  }

  /** With its repayments. */
  getDebt(id: number): Observable<DebtDto> {
    return this.http.get<DebtDto>(`${this.debts}/${id}`);
  }

  updateDebt(id: number, input: UpdateDebtInput): Observable<DebtDto> {
    return this.http.patch<DebtDto>(`${this.debts}/${id}`, input);
  }

  cancelDebt(id: number): Observable<DebtDto> {
    return this.http.post<DebtDto>(`${this.debts}/${id}/cancel`, {});
  }

  // --------------------------------------------------------- recurring bills

  listRules(): Observable<RecurringRuleDto[]> {
    return this.all<RecurringRuleDto>(this.recurring);
  }

  updateRule(id: string, input: RecurringRuleInput): Observable<RecurringRuleDto> {
    return this.http.put<RecurringRuleDto>(`${this.recurring}/${id}`, input);
  }

  setRuleActive(id: string, active: boolean): Observable<RecurringRuleDto> {
    return this.http.patch<RecurringRuleDto>(`${this.recurring}/${id}/active`, { active });
  }

  /** Also removes its due dates. Expenses already created are kept. */
  deleteRule(id: string): Observable<void> {
    return this.http.delete<void>(`${this.recurring}/${id}`);
  }

  listOccurrences(ruleId: string): Observable<RecurringOccurrenceDto[]> {
    return this.all<RecurringOccurrenceDto>(`${this.recurring}/${ruleId}/occurrences`);
  }

  cancelOccurrence(id: string): Observable<RecurringOccurrenceDto> {
    return this.http.post<RecurringOccurrenceDto>(`${this.recurring}/occurrences/${id}/cancel`, {});
  }

  /** Follows the pagination until the last page. */
  private all<T>(url: string): Observable<T[]> {
    const page = (index: number) =>
      this.http.get<SpringPage<T>>(url, { params: { page: index, size: PAGE_SIZE } });

    return page(0).pipe(
      expand((result) => (result.last ? EMPTY : page(result.number + 1))),
      map((result) => result.content),
      reduce((items, content) => [...items, ...content], [] as T[]),
    );
  }
}
