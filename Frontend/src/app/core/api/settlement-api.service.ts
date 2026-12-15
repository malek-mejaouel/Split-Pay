import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '@env/environment';
import { MOCK_SETTLEMENT_SUGGESTIONS, mockOf } from '../../mock';
import type {
  CreateDebtInput,
  CreateSettlementRequest,
  DebtDto,
  DebtRole,
  DebtStatus,
  GroupBalanceDto,
  RepayInput,
  RepaymentDto,
  SimplificationDto,
  UpdateDebtInput,
  Settlement,
  SettlementResult,
  SettlementSuggestion,
} from '../../models';
import { API_PREFIX } from '../constants/api-endpoints';

/** Query string accepted by `GET /api/settlements/debts`. */
export interface DebtListQuery {
  groupId?: string | null;
  status?: DebtStatus | null;
  role?: DebtRole | null;
}

/**
 * Settlements — Settlement service (`/api/settlements` through the gateway).
 */
@Injectable({ providedIn: 'root' })
export class SettlementApiService {
  private readonly http = inject(HttpClient);

  private get base(): string {
    return `${environment.apiUrl}${API_PREFIX.settlements}`;
  }

  /** "Smart settle" suggestions that clear the group in the fewest payments. */
  suggestions(groupId: string): Observable<SettlementSuggestion[]> {
    if (environment.useMockData) {
      return mockOf(MOCK_SETTLEMENT_SUGGESTIONS.filter((item) => item.groupId === groupId));
    }
    return this.http.get<SettlementSuggestion[]>(`${this.base}/group/${groupId}/suggestions`);
  }

  settle(request: CreateSettlementRequest): Observable<SettlementResult> {
    if (environment.useMockData) {
      const settlement: Settlement = {
        id: `st-${Date.now()}`,
        groupId: request.groupId,
        groupName: 'Maple House',
        fromUserId: 'u-maya',
        fromName: 'Maya',
        toUserId: request.toUserId,
        toName: 'Leo',
        amount: request.amount,
        currency: 'USD',
        method: request.method,
        status: 'COMPLETED',
        createdAt: new Date().toISOString(),
        note: null,
      };
      return mockOf({ settlement, walletBalanceAfter: 284.2 - request.amount });
    }
    return this.http.post<SettlementResult>(this.base, request);
  }

  history(groupId: string): Observable<Settlement[]> {
    if (environment.useMockData) {
      return mockOf<Settlement[]>([]);
    }
    return this.http.get<Settlement[]>(`${this.base}/group/${groupId}`);
  }

  // -------------------------------------------------------------------------
  // settlement-service API (`/api/settlements` through the gateway): debts,
  // repayments and group views.
  // -------------------------------------------------------------------------

  private get serviceBase(): string {
    return `${environment.apiUrl}${API_PREFIX.settlementService}`;
  }

  /** `GET /api/settlements/debts` — the caller's debts and credits, filtered. */
  listDebts(query: DebtListQuery = {}): Observable<DebtDto[]> {
    return this.http.get<DebtDto[]>(`${this.serviceBase}/debts`, {
      params: this.params({ groupId: query.groupId, status: query.status, role: query.role }),
    });
  }

  /** `GET /api/settlements/debts/{id}` — with its repayments and payable amount. */
  getDebt(id: number): Observable<DebtDto> {
    return this.http.get<DebtDto>(`${this.serviceBase}/debts/${id}`);
  }

  /** `POST /api/settlements/debts` — manual debt, the caller is the creditor. */
  createDebt(input: CreateDebtInput): Observable<DebtDto> {
    return this.http.post<DebtDto>(`${this.serviceBase}/debts`, input);
  }

  /** `PATCH /api/settlements/debts/{id}` — due date, description, amount (manual debt only). */
  updateDebt(id: number, input: UpdateDebtInput): Observable<DebtDto> {
    return this.http.patch<DebtDto>(`${this.serviceBase}/debts/${id}`, input);
  }

  /** `POST /api/settlements/debts/{id}/cancel` — the creditor forgives the debt. */
  cancelDebt(id: number): Observable<DebtDto> {
    return this.http.post<DebtDto>(`${this.serviceBase}/debts/${id}/cancel`, {});
  }

  /** `POST /api/settlements/debts/{id}/repayments` — WALLET answers 202, CASH 201. */
  repay(debtId: number, input: RepayInput): Observable<RepaymentDto> {
    return this.http.post<RepaymentDto>(`${this.serviceBase}/debts/${debtId}/repayments`, input);
  }

  getRepayment(id: number): Observable<RepaymentDto> {
    return this.http.get<RepaymentDto>(`${this.serviceBase}/repayments/${id}`);
  }

  /** Debtor: change the amount of a pending cash repayment. */
  updateRepayment(id: number, amount: number): Observable<RepaymentDto> {
    return this.http.patch<RepaymentDto>(`${this.serviceBase}/repayments/${id}`, { amount });
  }

  /** Debtor: withdraw a pending cash repayment. */
  cancelRepayment(id: number): Observable<RepaymentDto> {
    return this.http.post<RepaymentDto>(`${this.serviceBase}/repayments/${id}/cancel`, {});
  }

  /** Creditor: the cash was received. */
  confirmRepayment(id: number): Observable<RepaymentDto> {
    return this.http.post<RepaymentDto>(`${this.serviceBase}/repayments/${id}/confirm`, {});
  }

  /** Creditor: the cash was not received. */
  rejectRepayment(id: number): Observable<RepaymentDto> {
    return this.http.post<RepaymentDto>(`${this.serviceBase}/repayments/${id}/reject`, {});
  }

  /** `GET /api/settlements/groups/{groupId}/balance` — what I owe / am owed in the household. */
  balance(groupId: string): Observable<GroupBalanceDto> {
    return this.http.get<GroupBalanceDto>(`${this.serviceBase}/groups/${groupId}/balance`);
  }

  /** `GET /api/settlements/groups/{groupId}/simplification` — fewest payments, read-only. */
  simplification(groupId: string): Observable<SimplificationDto> {
    return this.http.get<SimplificationDto>(`${this.serviceBase}/groups/${groupId}/simplification`);
  }

  /** Drops `undefined`/`null`/empty values so the URL only carries real filters. */
  private params(source: Record<string, string | null | undefined>): HttpParams {
    let params = new HttpParams();
    for (const [key, value] of Object.entries(source)) {
      if (value !== undefined && value !== null && value !== '') {
        params = params.set(key, value);
      }
    }
    return params;
  }
}
