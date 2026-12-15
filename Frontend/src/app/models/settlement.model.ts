import type { CurrencyCode } from './user.model';

export type SettlementStatus = 'PENDING' | 'COMPLETED' | 'FAILED';

export type SettlementMethod = 'wallet' | 'card';

/** One payment suggested by the settlement optimiser ("smart settle"). */
export interface SettlementSuggestion {
  id: string;
  groupId: string;
  fromUserId: string;
  fromName: string;
  fromInitials: string;
  toUserId: string;
  toName: string;
  toInitials: string;
  amount: number;
  currency: CurrencyCode;
  /** Short explanation of what the payment covers. */
  reason: string;
  /** `true` when the signed-in user is the payer. */
  paidByYou: boolean;
}

/** Settlement-service `Settlement` DTO. */
export interface Settlement {
  id: string;
  groupId: string;
  groupName: string;
  fromUserId: string;
  fromName: string;
  toUserId: string;
  toName: string;
  amount: number;
  currency: CurrencyCode;
  method: SettlementMethod;
  status: SettlementStatus;
  createdAt: string;
  note: string | null;
}

/** Payload for `POST /api/settlements`. */
export interface CreateSettlementRequest {
  groupId: string;
  toUserId: string;
  amount: number;
  method: SettlementMethod;
}

/** Result returned after a settlement was executed. */
export interface SettlementResult {
  settlement: Settlement;
  /** Balance left on the payer's wallet after the transfer. */
  walletBalanceAfter: number;
}

/* -------------------------------------------------------------------------- */
/* settlement-service DTOs (`/api/settlements` through the gateway)            */
/* -------------------------------------------------------------------------- */

export type DebtStatus = 'PENDING' | 'PARTIALLY_PAID' | 'SETTLED' | 'OVERDUE' | 'CANCELLED';

export type RepaymentStatus = 'PENDING' | 'COMPLETED' | 'FAILED' | 'CANCELLED';

export type PaymentMethod = 'WALLET' | 'CASH' | 'COMPENSATION';

/** `GET /api/settlements/debts?role=` — which side of the debt the caller is on. */
export type DebtRole = 'DEBTOR' | 'CREDITOR';

/** settlement-service `RepaymentResponse`. */
export interface RepaymentDto {
  id: number;
  debtId: number;
  payerId: string;
  amount: number;
  paymentDate: string;
  paymentMethod: PaymentMethod;
  transactionId: string | null;
  status: RepaymentStatus;
  failureReason: string | null;
  idempotencyKey: string;
  createdAt: string;
}

/** settlement-service `DebtResponse`. `repayments` is only filled by `GET /debts/{id}`. */
export interface DebtDto {
  id: number;
  groupId: string;
  expenseId?: string | null;
  creditorId: string;
  debtorId: string;
  originalAmount: number;
  remainingAmount: number;
  /** Remaining minus repayments still pending (absent in list responses). */
  payableAmount?: number | null;
  currency: string;
  description: string | null;
  dueDate: string;
  status: DebtStatus;
  createdAt: string;
  settledAt?: string | null;
  repayments?: RepaymentDto[];
}

/** Payload for `POST /api/settlements/debts` (the caller is the creditor). */
export interface CreateDebtInput {
  groupId: string;
  debtorId: string;
  originalAmount: number;
  dueDate?: string | null;
  description?: string | null;
}

/** Payload for `PATCH /api/settlements/debts/{id}` (creditor). */
export interface UpdateDebtInput {
  dueDate?: string | null;
  description?: string | null;
  originalAmount?: number | null;
}

/** Payload for `POST /api/settlements/debts/{id}/repayments` (debtor). */
export interface RepayInput {
  amount: number;
  paymentMethod: Exclude<PaymentMethod, 'COMPENSATION'>;
  idempotencyKey: string;
}

/** `GET /api/settlements/groups/{groupId}/balance`. */
export interface GroupBalanceDto {
  groupId: string;
  userId: string;
  totalIOwe: number;
  totalOwedToMe: number;
  net: number;
}

/** `GET /api/settlements/groups/{groupId}/simplification` (read-only suggestions). */
export interface SimplificationDto {
  groupId: string;
  openDebtCount: number;
  suggestedTransferCount: number;
  balances: { memberId: string; currency: string; net: number }[];
  transfers: { fromUserId: string; toUserId: string; amount: number; currency: string }[];
}
