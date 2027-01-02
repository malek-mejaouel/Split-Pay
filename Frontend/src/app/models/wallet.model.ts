export type TransactionDirection = 'IN' | 'OUT';

/** What a movement is about. `RECURRING` is an expense created from a recurring bill. */
export type TransactionType =
  | 'TOP_UP'
  | 'TRANSFER'
  | 'REPAYMENT'
  | 'SAVINGS'
  | 'EXPENSE'
  | 'RECURRING'
  | 'REFUND';

/** One line of the wallet activity (budget-service `TransactionResponse`). */
export interface WalletTransaction {
  id: string;
  direction: TransactionDirection;
  type: TransactionType;
  /** Always positive; `direction` carries the sign. */
  amount: number;
  balanceAfter: number;
  currency: string;
  title: string;
  note: string | null;
  counterpartyId: string | null;
  /** `EXPENSE-7`, `REPAYMENT-3`, `GOAL-<id>`. */
  reference: string | null;
  occurredAt: string;
}

/** Balance and totals of the current month (`GET /api/wallets/me`). */
export interface WalletSummary {
  walletId: string;
  balance: number;
  currency: string;
  moneyIn: number;
  moneyOut: number;
  monthlyDelta: number;
  transactionCount: number;
}

export interface WalletTransactionQuery {
  direction?: TransactionDirection;
  type?: TransactionType;
  page?: number;
  size?: number;
}

/** Payload for `POST /api/wallets/me/transfers`. */
export interface WalletTransferInput {
  toUserId: string;
  amount: number;
  note: string | null;
}
