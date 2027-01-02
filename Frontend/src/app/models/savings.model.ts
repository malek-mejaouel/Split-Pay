import type { CurrencyCode } from './user.model';

export type GoalStatus = 'ACTIVE' | 'ACHIEVED' | 'PAUSED';

/** Savings-service `SavingsGoal` DTO. */
export interface SavingsGoal {
  id: string;
  name: string;
  description: string;
  emoji: string;
  targetAmount: number;
  savedAmount: number;
  currency: CurrencyCode;
  /** ISO date by which the goal should be reached. */
  targetDate: string;
  status: GoalStatus;
  roundUpsEnabled: boolean;
  /** `true` for the goal highlighted on the savings page. */
  primary: boolean;
}

/** Payload for `POST /api/savings/{goalId}/contribute`. */
export interface ContributionRequest {
  amount: number;
}

/* -------------------------------------------------------------------------- */
/*  Backend-aligned types (savings-service)                                    */
/* -------------------------------------------------------------------------- */

/** Status of a savings goal as returned by the service (`GoalStatus`). */
export type GoalStatusBackend = 'IN_PROGRESS' | 'REACHED' | 'CANCELLED';

/** Status of a contribution (`ContributionStatus`). */
export type SavingsContributionStatus = 'PENDING' | 'COMPLETED' | 'FAILED' | 'CANCELLED';

/** Sort direction accepted by every paginated endpoint. */
export type SortDirection = 'asc' | 'desc';

/** Fields the goals endpoint accepts in `sort`. */
export type GoalSortField = 'createdAt' | 'deadline' | 'name' | 'targetAmount' | 'status';

/** Fields the contributions endpoint accepts in `sort`. */
export type ContributionSortField = 'amount' | 'contributionDate' | 'status';

/** Common envelope of every paginated list (`PageResponse`). */
export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  last: boolean;
}

/** Savings-service `GoalResponse`. */
export interface SavingsGoalDto {
  id: string;
  userId: string;
  name: string;
  description: string | null;
  targetAmount: number;
  currentAmount: number;
  deadline: string | null;
  status: GoalStatusBackend;
  createdAt: string;
}

/** Savings-service `ContributionResponse`. */
export interface SavingsContributionDto {
  id: string;
  goalId: string;
  amount: number;
  contributionDate: string;
  transactionId: string | null;
  description: string | null;
  status: SavingsContributionStatus;
}

/** Payload for `POST|PUT /api/savings/goals`. */
export interface GoalInput {
  name: string;
  description: string | null;
  targetAmount: number;
  deadline: string | null;
}

/** Payload for `POST|PUT /api/savings/goals/{goalId}/contributions`. */
export interface ContributionInput {
  amount: number;
  contributionDate: string;
  description: string | null;
}
