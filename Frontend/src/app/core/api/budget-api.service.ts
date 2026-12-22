import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '@env/environment';
import type {
  BudgetCategoryDto,
  BudgetCategoryInput,
  BudgetDto,
  BudgetStatus,
  CreateBudgetInput,
  UpdateBudgetInput,
} from '../../models';
import { API_PREFIX } from '../constants/api-endpoints';

/**
 * Budgets — budget-service (`/api/budgets` through the gateway).
 *
 * Every call needs the caller to be a member of the budget's group; the service
 * checks it against the user-service and answers `403` otherwise.
 */
@Injectable({ providedIn: 'root' })
export class BudgetApiService {
  private readonly http = inject(HttpClient);

  private get base(): string {
    return `${environment.apiUrl}${API_PREFIX.budgets}`;
  }

  /** `GET /api/budgets?groupId=` — budgets of one household, newest period first. */
  list(groupId: string, status?: BudgetStatus | null): Observable<BudgetDto[]> {
    let params = new HttpParams().set('groupId', groupId);
    if (status) {
      params = params.set('status', status);
    }
    return this.http.get<BudgetDto[]>(this.base, { params });
  }

  /** `GET /api/budgets/{id}` — budget with its categories, spent amounts and gaps. */
  get(id: string): Observable<BudgetDto> {
    return this.http.get<BudgetDto>(`${this.base}/${id}`);
  }

  /** `POST /api/budgets` — 201 with the created budget. */
  create(input: CreateBudgetInput): Observable<BudgetDto> {
    return this.http.post<BudgetDto>(this.base, input);
  }

  /** `PUT /api/budgets/{id}` — only while the budget is ACTIVE. */
  update(id: string, input: UpdateBudgetInput): Observable<BudgetDto> {
    return this.http.put<BudgetDto>(`${this.base}/${id}`, input);
  }

  /** `PATCH /api/budgets/{id}/status`. */
  setStatus(id: string, status: BudgetStatus): Observable<BudgetDto> {
    return this.http.patch<BudgetDto>(`${this.base}/${id}/status`, { status });
  }

  /** `DELETE /api/budgets/{id}` — removes the budget and its categories. */
  delete(id: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/${id}`);
  }

  /** `GET /api/budgets/{id}/categories` — spent vs ceiling, most used first. */
  categories(budgetId: string): Observable<BudgetCategoryDto[]> {
    return this.http.get<BudgetCategoryDto[]>(`${this.base}/${budgetId}/categories`);
  }

  /** `POST /api/budgets/{id}/categories`. */
  addCategory(budgetId: string, input: BudgetCategoryInput): Observable<BudgetCategoryDto> {
    return this.http.post<BudgetCategoryDto>(`${this.base}/${budgetId}/categories`, input);
  }

  /** `PUT /api/budgets/{id}/categories/{categoryId}` — change the name or the ceiling. */
  updateCategory(
    budgetId: string,
    categoryId: string,
    input: BudgetCategoryInput,
  ): Observable<BudgetCategoryDto> {
    return this.http.put<BudgetCategoryDto>(
      `${this.base}/${budgetId}/categories/${categoryId}`,
      input,
    );
  }

  /** `DELETE /api/budgets/{id}/categories/{categoryId}`. */
  deleteCategory(budgetId: string, categoryId: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/${budgetId}/categories/${categoryId}`);
  }
}
