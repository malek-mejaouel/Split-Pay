import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';

import { environment } from '@env/environment';
import { MOCK_SETTLEMENT_SUGGESTIONS, mockOf } from '../../mock';
import type {
  CreateDebtInput,
  DebtDto,
  DebtRole,
  DebtStatus,
  GroupBalanceDto,
  RepayInput,
  RepaymentDto,
  SettlementSuggestion,
  SimplificationDto,
  UpdateDebtInput,
} from '../../models';
import { API_PREFIX } from '../constants/api-endpoints';

/** Query string accepted by `GET /api/settlements/debts`. */
export interface DebtListQuery {
  groupId?: string | null;
  status?: DebtStatus | null;
  role?: DebtRole | null;
}

/**
 * Debts and repayments — settlement-service (`/api/settlements` through the gateway).
 */
@Injectable({ providedIn: 'root' })
export class SettlementApiService {
  private readonly http = inject(HttpClient);

  private get base(): string {
    return `${environment.apiUrl}${API_PREFIX.settlements}`;
  }

  // ------------------------------------------------------------------ debts

  /** `GET /api/settlements/debts` — the caller's debts and credits, filtered. */
  listDebts(query: DebtListQuery = {}): Observable<DebtDto[]> {
    return this.http.get<DebtDto[]>(`${this.base}/debts`, {
      params: this.params({ groupId: query.groupId, status: query.status, role: query.role }),
    });
  }

  /** `GET /api/settlements/debts/{id}` — with its repayments and payable amount. */
  getDebt(id: number): Observable<DebtDto> {
    return this.http.get<DebtDto>(`${this.base}/debts/${id}`);
  }

  /** `POST /api/settlements/debts` — manual debt, the caller is the creditor. */
  createDebt(input: CreateDebtInput): Observable<DebtDto> {
    return this.http.post<DebtDto>(`${this.base}/debts`, input);
  }

  /** `PATCH /api/settlements/debts/{id}` — due date, description, amount (manual debt only). */
  updateDebt(id: number, input: UpdateDebtInput): Observable<DebtDto> {
    return this.http.patch<DebtDto>(`${this.base}/debts/${id}`, input);
  }

  /** `POST /api/settlements/debts/{id}/cancel` — the creditor forgives the debt. */
  cancelDebt(id: number): Observable<DebtDto> {
    return this.http.post<DebtDto>(`${this.base}/debts/${id}/cancel`, {});
  }

  // ------------------------------------------------------------- repayments

  /** `POST /api/settlements/debts/{id}/repayments` — WALLET answers 202, CASH 201. */
  repay(debtId: number, input: RepayInput): Observable<RepaymentDto> {
    return this.http.post<RepaymentDto>(`${this.base}/debts/${debtId}/repayments`, input);
  }

  getRepayment(id: number): Observable<RepaymentDto> {
    return this.http.get<RepaymentDto>(`${this.base}/repayments/${id}`);
  }

  /** Debtor: change the amount of a pending cash repayment. */
  updateRepayment(id: number, amount: number): Observable<RepaymentDto> {
    return this.http.patch<RepaymentDto>(`${this.base}/repayments/${id}`, { amount });
  }

  /** Debtor: withdraw a pending cash repayment. */
  cancelRepayment(id: number): Observable<RepaymentDto> {
    return this.http.post<RepaymentDto>(`${this.base}/repayments/${id}/cancel`, {});
  }

  /** Creditor: the cash was received. */
  confirmRepayment(id: number): Observable<RepaymentDto> {
    return this.http.post<RepaymentDto>(`${this.base}/repayments/${id}/confirm`, {});
  }

  /** Creditor: the cash was not received. */
  rejectRepayment(id: number): Observable<RepaymentDto> {
    return this.http.post<RepaymentDto>(`${this.base}/repayments/${id}/reject`, {});
  }

  // ---------------------------------------------------------------- groups

  /** `GET /api/settlements/groups/{groupId}/balance` — what I owe / am owed in the household. */
  balance(groupId: string): Observable<GroupBalanceDto> {
    return this.http.get<GroupBalanceDto>(`${this.base}/groups/${groupId}/balance`);
  }

  /** `GET /api/settlements/groups/{groupId}/simplification` — fewest payments, read-only. */
  simplification(groupId: string): Observable<SimplificationDto> {
    return this.http.get<SimplificationDto>(`${this.base}/groups/${groupId}/simplification`);
  }

  /** "Smart settle" suggestions, in the shape used by the household timeline. */
  suggestions(groupId: string): Observable<SettlementSuggestion[]> {
    if (environment.useMockData) {
      return mockOf(MOCK_SETTLEMENT_SUGGESTIONS.filter((item) => item.groupId === groupId));
    }
    return this.simplification(groupId).pipe(
      map((result) =>
        result.transfers.map((transfer, index) => ({
          id: `${groupId}-${index}`,
          groupId,
          fromUserId: transfer.fromUserId,
          fromName: transfer.fromUserId.slice(0, 8),
          fromInitials: '?',
          toUserId: transfer.toUserId,
          toName: transfer.toUserId.slice(0, 8),
          toInitials: '?',
          amount: transfer.amount,
          currency: 'TND' as const,
          reason: 'Suggested to clear the household',
          paidByYou: false,
        })),
      ),
    );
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
