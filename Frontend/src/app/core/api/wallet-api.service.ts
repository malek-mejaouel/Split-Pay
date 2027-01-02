import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '@env/environment';
import type {
  PageResponse,
  WalletSummary,
  WalletTransaction,
  WalletTransactionQuery,
  WalletTransferInput,
} from '../../models';
import { API_PREFIX } from '../constants/api-endpoints';

/**
 * Wallet of the signed-in user (`/api/wallets/me` through the gateway, served by budget-service).
 * Always live: this module has no mock layer.
 */
@Injectable({ providedIn: 'root' })
export class WalletApiService {
  private readonly http = inject(HttpClient);

  private get base(): string {
    return `${environment.apiUrl}${API_PREFIX.wallet}/me`;
  }

  summary(): Observable<WalletSummary> {
    return this.http.get<WalletSummary>(this.base);
  }

  /** Most recent first. */
  transactions(query: WalletTransactionQuery = {}): Observable<PageResponse<WalletTransaction>> {
    return this.http.get<PageResponse<WalletTransaction>>(`${this.base}/transactions`, {
      params: { ...query },
    });
  }

  /** Simulated payment. Sending the same key again never adds the money twice. */
  topUp(amount: number, idempotencyKey: string): Observable<WalletSummary> {
    return this.http.post<WalletSummary>(
      `${this.base}/topups`,
      { amount },
      { headers: { 'Idempotency-Key': idempotencyKey } },
    );
  }

  transfer(input: WalletTransferInput, idempotencyKey: string): Observable<WalletSummary> {
    return this.http.post<WalletSummary>(`${this.base}/transfers`, input, {
      headers: { 'Idempotency-Key': idempotencyKey },
    });
  }
}
