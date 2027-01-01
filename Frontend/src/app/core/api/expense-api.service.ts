import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '@env/environment';
import type {
  Expense,
  ExpenseCategoryStat,
  ExpenseFilters,
  ExpenseInput,
  ExpenseMonthlyStat,
  ExpenseShare,
  ExpenseSummary,
  ShareInput,
  SplitParticipant,
  SplitType,
} from '../../models';
import { API_PREFIX } from '../constants/api-endpoints';

/**
 * Expenses — expense-service (`/api/expenses` through the gateway).
 *
 * Always live, like households: every amount, rounding and validation comes
 * from the service, the front-end never recalculates a share.
 *
 * Life cycle: `create` (DRAFT) → `split` (SPLIT_GENERATED) → `confirm` (CONFIRMED).
 */
@Injectable({ providedIn: 'root' })
export class ExpenseApiService {
  private readonly http = inject(HttpClient);

  private get base(): string {
    return `${environment.apiUrl}${API_PREFIX.expenses}`;
  }

  // ---------------------------------------------------------------- expenses

  /** Newest first. */
  listByGroup(groupId: string, filters: ExpenseFilters = {}): Observable<Expense[]> {
    let params = new HttpParams().set('groupId', groupId);
    for (const [key, value] of Object.entries(filters)) {
      if (value) {
        params = params.set(key, value);
      }
    }
    return this.http.get<Expense[]>(this.base, { params });
  }

  get(id: number): Observable<Expense> {
    return this.http.get<Expense>(`${this.base}/${id}`);
  }

  create(input: ExpenseInput): Observable<Expense> {
    return this.http.post<Expense>(this.base, input);
  }

  /** Changing the amount or the split type drops the existing shares. */
  update(id: number, input: ExpenseInput): Observable<Expense> {
    return this.http.put<Expense>(`${this.base}/${id}`, input);
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(`${this.base}/${id}`);
  }

  // ------------------------------------------------------------------- split

  changeSplitType(id: number, splitType: SplitType): Observable<Expense> {
    return this.http.put<Expense>(`${this.base}/${id}/split-type`, { splitType });
  }

  /** Calculates the shares with the split type of the expense (replaces the previous ones). */
  split(id: number, participants: SplitParticipant[]): Observable<Expense> {
    return this.http.post<Expense>(`${this.base}/${id}/split`, { participants });
  }

  /** Locks the expense and announces it to the settlement service. */
  confirm(id: number): Observable<Expense> {
    return this.http.post<Expense>(`${this.base}/${id}/confirm`, null);
  }

  // ------------------------------------------------------- individual shares

  addShare(expenseId: number, input: ShareInput): Observable<ExpenseShare> {
    return this.http.post<ExpenseShare>(`${this.base}/${expenseId}/shares`, input);
  }

  updateShare(expenseId: number, shareId: number, input: ShareInput): Observable<ExpenseShare> {
    return this.http.put<ExpenseShare>(`${this.base}/${expenseId}/shares/${shareId}`, input);
  }

  deleteShare(expenseId: number, shareId: number): Observable<void> {
    return this.http.delete<void>(`${this.base}/${expenseId}/shares/${shareId}`);
  }

  // -------------------------------------------------------------- statistics

  summary(groupId: string): Observable<ExpenseSummary> {
    return this.http.get<ExpenseSummary>(`${this.base}/stats/summary`, { params: { groupId } });
  }

  byCategory(groupId: string): Observable<ExpenseCategoryStat[]> {
    return this.http.get<ExpenseCategoryStat[]>(`${this.base}/stats/by-category`, {
      params: { groupId },
    });
  }

  monthly(groupId: string): Observable<ExpenseMonthlyStat[]> {
    return this.http.get<ExpenseMonthlyStat[]>(`${this.base}/stats/monthly`, {
      params: { groupId },
    });
  }
}
