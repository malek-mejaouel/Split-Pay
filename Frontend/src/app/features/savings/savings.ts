import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';

import { SavingsApiService } from '@app/core/api/savings-api.service';
import { WalletApiService } from '@app/core/api/wallet-api.service';
import { ClockService } from '@app/core/services/clock.service';
import { ToastService } from '@app/core/services/toast.service';
import type {
  ContributionSortField,
  GoalSortField,
  GoalStatusBackend,
  RoundUpEntry,
  RoundUpSummary,
  SavingsContributionDto,
  SavingsContributionStatus,
  SavingsGoalDto,
  SortDirection,
} from '@app/models';
import { AppActivityItemComponent } from '@app/shared/components/activity-item/activity-item';
import { AppButtonComponent } from '@app/shared/components/button/button';
import { AppCardComponent } from '@app/shared/components/card/card';
import { AppEmptyStateComponent } from '@app/shared/components/empty-state/empty-state';
import { AppErrorStateComponent } from '@app/shared/components/error-state/error-state';
import { IconComponent } from '@app/shared/components/icon/icon';
import { AppInputComponent } from '@app/shared/components/input/input';
import { AppModalComponent } from '@app/shared/components/modal/modal';
import { AppPageHeaderComponent } from '@app/shared/components/page-header/page-header';
import { AppSkeletonComponent } from '@app/shared/components/skeleton/skeleton';
import { AppSwitchComponent } from '@app/shared/components/switch/switch';
import { AppTagComponent, type TagTone } from '@app/shared/components/tag/tag';
import { dayMonth, monthYear, relativeTime, shortDate } from '@app/shared/utils/date-format';

/** Status filter value: a backend status, or "everything". */
type StatusFilter = GoalStatusBackend | 'ALL';

/** Copy of each goal status. */
const GOAL_STATUS_LABELS: Record<GoalStatusBackend, string> = {
  IN_PROGRESS: 'In progress',
  REACHED: 'Reached',
  CANCELLED: 'Cancelled',
};

const GOAL_STATUS_TONES: Record<GoalStatusBackend, TagTone> = {
  IN_PROGRESS: 'violet',
  REACHED: 'green',
  CANCELLED: 'coral',
};

const CONTRIBUTION_TONES: Record<SavingsContributionStatus, TagTone> = {
  PENDING: 'amber',
  COMPLETED: 'green',
  FAILED: 'coral',
  CANCELLED: 'neutral',
};

const PAGE_SIZE = 10;

/**
 * Savings goals — a full CRUD on the **savings-service**.
 *
 * Data display (table with funding progress), search / status filter / sort /
 * pagination, and two modals: one for the goal form, one for its contributions.
 * The round-up card has no backend endpoint yet, so it stays on the mock layer.
 */
@Component({
  selector: 'app-savings-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    ReactiveFormsModule,
    AppPageHeaderComponent,
    AppCardComponent,
    AppButtonComponent,
    AppTagComponent,
    IconComponent,
    AppInputComponent,
    AppModalComponent,
    AppEmptyStateComponent,
    AppActivityItemComponent,
    AppSkeletonComponent,
    AppSwitchComponent,
    AppErrorStateComponent,
  ],
  templateUrl: './savings.html',
})
export class SavingsPage {
  private readonly savings = inject(SavingsApiService);
  private readonly walletApi = inject(WalletApiService);
  private readonly clock = inject(ClockService);
  private readonly toast = inject(ToastService);
  private readonly fb = inject(FormBuilder);

  // ------------------------------------------------------------- goals list

  protected readonly goals = signal<SavingsGoalDto[]>([]);
  protected readonly loading = signal(true);
  protected readonly error = signal(false);

  protected readonly page = signal(0);
  protected readonly totalElements = signal(0);
  protected readonly totalPages = signal(0);
  protected readonly lastPage = signal(true);

  protected readonly search = signal('');
  protected readonly statusFilter = signal<StatusFilter>('ALL');
  protected readonly sort = signal<GoalSortField>('createdAt');
  protected readonly direction = signal<SortDirection>('desc');

  /**
   * Client-side search over the loaded page.
   *
   * The service only filters by `status`; the name search refines the current
   * page in the browser.
   */
  protected readonly visibleGoals = computed(() => {
    const term = this.search().trim().toLowerCase();
    if (term.length === 0) {
      return this.goals();
    }
    return this.goals().filter((goal) => goal.name.toLowerCase().includes(term));
  });

  protected readonly pageCount = computed(() => Math.max(this.totalPages(), 1));

  // ------------------------------------------------------------- goal form

  protected readonly formOpen = signal(false);
  protected readonly editing = signal<SavingsGoalDto | null>(null);
  protected readonly savingForm = signal(false);
  protected readonly formError = signal<string | null>(null);

  protected readonly form = this.fb.nonNullable.group({
    name: ['', [Validators.required, Validators.minLength(3), Validators.maxLength(100)]],
    description: ['', [Validators.maxLength(1000)]],
    targetAmount: [100, [Validators.required, Validators.min(1)]],
    deadline: [''],
  });

  // ------------------------------------------------------------- delete flow

  protected readonly confirmDelete = signal<SavingsGoalDto | null>(null);
  protected readonly deleting = signal(false);

  // ---------------------------------------------------------- contributions

  protected readonly activeGoal = signal<SavingsGoalDto | null>(null);
  protected readonly contributions = signal<SavingsContributionDto[]>([]);
  protected readonly contribLoading = signal(false);
  protected readonly contribSaving = signal(false);
  protected readonly contribStatus = signal<SavingsContributionStatus | 'ALL'>('ALL');
  protected readonly editingContribution = signal<SavingsContributionDto | null>(null);

  protected readonly contribForm = this.fb.nonNullable.group({
    amount: [10, [Validators.required, Validators.min(0.01)]],
    contributionDate: [todayIso(), [Validators.required]],
    description: ['', [Validators.maxLength(1000)]],
  });

  protected readonly filteredContributions = computed(() => {
    const status = this.contribStatus();
    const list = this.contributions();
    return status === 'ALL' ? list : list.filter((item) => item.status === status);
  });

  // ----------------------------------------------------------- round-ups

  protected readonly roundUp = signal<RoundUpSummary | null>(null);
  protected readonly history = signal<RoundUpEntry[]>([]);
  protected readonly roundUpsEnabled = signal(true);

  /** Heading of the round-up card (`July 2026`). */
  protected readonly monthLabel = computed(() => monthYear(this.clock.now().toISOString()));

  /** Tallest daily total — used to scale the mini chart bars. */
  protected readonly chartMax = computed(() =>
    Math.max(1, ...(this.roundUp()?.dailySeries ?? [])),
  );

  constructor() {
    this.loadGoals();
    this.loadRoundUps();
  }

  // --------------------------------------------------------------- loading

  protected reload(): void {
    this.loadGoals();
    this.loadRoundUps();
  }

  private loadGoals(): void {
    this.loading.set(true);
    this.error.set(false);

    const filter = this.statusFilter();

    this.savings
      .listGoals({
        status: filter === 'ALL' ? null : filter,
        page: this.page(),
        size: PAGE_SIZE,
        sort: this.sort(),
        direction: this.direction(),
      })
      .subscribe({
        next: (response) => {
          this.goals.set(response.content);
          this.totalElements.set(response.totalElements);
          this.totalPages.set(response.totalPages);
          this.lastPage.set(response.last);
          this.loading.set(false);
        },
        error: () => {
          this.error.set(true);
          this.loading.set(false);
        },
      });
  }

  private loadRoundUps(): void {
    this.savings.roundUpSummary().subscribe({
      next: (value) => this.roundUp.set(value),
      error: () => this.roundUp.set(null),
    });
    this.savings.roundUpHistory().subscribe({
      next: (value) => this.history.set(value),
      error: () => this.history.set([]),
    });
  }

  // -------------------------------------------------------------- filters

  protected onSearch(event: Event): void {
    this.search.set((event.target as HTMLInputElement).value);
  }

  protected onStatusChange(event: Event): void {
    this.statusFilter.set((event.target as HTMLSelectElement).value as StatusFilter);
    this.page.set(0);
    this.loadGoals();
  }

  protected onSortChange(event: Event): void {
    this.sort.set((event.target as HTMLSelectElement).value as GoalSortField);
    this.page.set(0);
    this.loadGoals();
  }

  protected toggleDirection(): void {
    this.direction.update((value) => (value === 'asc' ? 'desc' : 'asc'));
    this.page.set(0);
    this.loadGoals();
  }

  protected prevPage(): void {
    if (this.page() === 0) {
      return;
    }
    this.page.update((value) => value - 1);
    this.loadGoals();
  }

  protected nextPage(): void {
    if (this.lastPage()) {
      return;
    }
    this.page.update((value) => value + 1);
    this.loadGoals();
  }

  // ----------------------------------------------------------- goal form

  protected openCreate(): void {
    this.editing.set(null);
    this.formError.set(null);
    this.form.reset({ name: '', description: '', targetAmount: 100, deadline: '' });
    this.formOpen.set(true);
  }

  protected openEdit(goal: SavingsGoalDto): void {
    this.editing.set(goal);
    this.formError.set(null);
    this.form.reset({
      name: goal.name,
      description: goal.description ?? '',
      targetAmount: goal.targetAmount,
      deadline: goal.deadline ?? '',
    });
    this.formOpen.set(true);
  }

  protected closeForm(): void {
    this.formOpen.set(false);
    this.formError.set(null);
  }

  protected invalid(control: 'name' | 'description' | 'targetAmount' | 'deadline'): boolean {
    const field = this.form.controls[control];
    return field.invalid && (field.dirty || field.touched);
  }

  protected submitForm(): void {
    if (this.savingForm()) {
      return;
    }
    this.form.markAllAsTouched();
    if (this.form.invalid) {
      this.formError.set('Please fix the highlighted fields.');
      return;
    }

    const value = this.form.getRawValue();
    const input = {
      name: value.name.trim(),
      description: value.description.trim().length > 0 ? value.description.trim() : null,
      targetAmount: Number(value.targetAmount),
      deadline: value.deadline.trim().length > 0 ? value.deadline : null,
    };

    const editing = this.editing();
    this.savingForm.set(true);
    this.formError.set(null);

    const request$ = editing
      ? this.savings.updateGoal(editing.id, input)
      : this.savings.createGoal(input);

    request$.subscribe({
      next: (goal) => {
        this.savingForm.set(false);
        this.formOpen.set(false);
        this.toast.success(editing ? `“${goal.name}” updated.` : `Goal “${goal.name}” created.`);
        this.loadGoals();
      },
      error: (error: unknown) => {
        this.savingForm.set(false);
        const message = this.describeError(error);
        this.formError.set(message);
        this.toast.error(message);
      },
    });
  }

  // ------------------------------------------------------------- deletion

  protected askDelete(goal: SavingsGoalDto): void {
    this.confirmDelete.set(goal);
  }

  protected cancelDelete(): void {
    this.confirmDelete.set(null);
  }

  protected confirmDeleteNow(): void {
    const goal = this.confirmDelete();
    if (goal === null || this.deleting()) {
      return;
    }
    this.deleting.set(true);

    this.savings.deleteGoal(goal.id).subscribe({
      next: () => {
        this.deleting.set(false);
        this.confirmDelete.set(null);
        this.toast.success(`“${goal.name}” cancelled.`);
        this.loadGoals();
      },
      error: (error: unknown) => {
        this.deleting.set(false);
        this.toast.error(this.describeError(error));
      },
    });
  }

  // -------------------------------------------------------- contributions

  protected openContributions(goal: SavingsGoalDto): void {
    this.activeGoal.set(goal);
    this.contribStatus.set('ALL');
    this.cancelContributionEdit();
    this.contribForm.reset({ amount: 10, contributionDate: todayIso(), description: '' });
    this.loadContributions();
    this.loadWallet();
  }

  protected closeContributions(): void {
    this.activeGoal.set(null);
    this.contributions.set([]);
  }

  protected onContribStatusChange(event: Event): void {
    this.contribStatus.set((event.target as HTMLSelectElement).value as SavingsContributionStatus | 'ALL');
  }

  protected submitContribution(): void {
    const goal = this.activeGoal();
    if (goal === null || this.contribSaving()) {
      return;
    }
    this.contribForm.markAllAsTouched();
    if (this.contribForm.invalid) {
      return;
    }

    const value = this.contribForm.getRawValue();
    const input = {
      amount: Number(value.amount),
      contributionDate: value.contributionDate,
      description: value.description.trim().length > 0 ? value.description.trim() : null,
    };
    const editing = this.editingContribution();

    this.contribSaving.set(true);
    const request$ = editing
      ? this.savings.updateContribution(editing.id, input)
      : this.savings.createContribution(goal.id, input);

    request$.subscribe({
      next: () => {
        this.contribSaving.set(false);
        this.toast.success(editing ? 'Contribution updated.' : 'Contribution added.');
        this.cancelContributionEdit();
        this.contribForm.reset({ amount: 10, contributionDate: todayIso(), description: '' });
        this.loadContributions();
        this.loadGoals();
      },
      error: (error: unknown) => {
        this.contribSaving.set(false);
        this.toast.error(this.describeError(error));
      },
    });
  }

  protected editContribution(contribution: SavingsContributionDto): void {
    this.editingContribution.set(contribution);
    this.contribForm.reset({
      amount: contribution.amount,
      contributionDate: contribution.contributionDate,
      description: contribution.description ?? '',
    });
  }

  protected cancelContributionEdit(): void {
    this.editingContribution.set(null);
  }

  protected completeContribution(contribution: SavingsContributionDto): void {
    if (this.paying()) {
      return;
    }
    this.paying.set(true);
    this.savings.setContributionStatus(contribution.id, 'COMPLETED').subscribe({
      next: () => {
        this.paying.set(false);
        this.toast.success('Paid from your wallet: the goal was funded.');
        this.loadWallet();
        this.loadContributions();
        this.loadGoals();
      },
      error: (error: unknown) => {
        this.paying.set(false);
        this.toast.error(this.describeError(error));
      },
    });
  }

  protected failContribution(contribution: SavingsContributionDto): void {
    this.savings.setContributionStatus(contribution.id, 'FAILED').subscribe({
      next: () => {
        this.toast.info('Contribution marked as failed.');
        this.loadContributions();
      },
      error: (error: unknown) => this.toast.error(this.describeError(error)),
    });
  }

  protected cancelContribution(contribution: SavingsContributionDto): void {
    this.savings.deleteContribution(contribution.id).subscribe({
      next: () => {
        this.toast.success('Contribution cancelled.');
        this.loadContributions();
      },
      error: (error: unknown) => this.toast.error(this.describeError(error)),
    });
  }

  /** `null` while unknown. */
  protected readonly walletBalance = signal<{ value: number } | null>(null);
  protected readonly paying = signal(false);

  private loadWallet(): void {
    this.walletApi.summary().subscribe({
      next: ({ balance }) => this.walletBalance.set({ value: balance }),
      error: () => this.walletBalance.set(null),
    });
  }

  private loadContributions(): void {
    const goal = this.activeGoal();
    if (goal === null) {
      return;
    }
    this.contribLoading.set(true);
    this.savings
      .listContributions(goal.id, { page: 0, size: 50, sort: 'contributionDate', direction: 'desc' })
      .subscribe({
        next: (response) => {
          this.contributions.set(response.content);
          this.contribLoading.set(false);
        },
        error: () => {
          this.contributions.set([]);
          this.contribLoading.set(false);
        },
      });
  }

  // -------------------------------------------------------------- helpers

  protected percent(goal: SavingsGoalDto): number {
    if (goal.targetAmount <= 0) {
      return 0;
    }
    return Math.min(100, Math.round((goal.currentAmount / goal.targetAmount) * 100));
  }

  protected statusLabel(status: GoalStatusBackend): string {
    return GOAL_STATUS_LABELS[status];
  }

  protected statusTone(status: GoalStatusBackend): TagTone {
    return GOAL_STATUS_TONES[status];
  }

  protected contributionTone(status: SavingsContributionStatus): TagTone {
    return CONTRIBUTION_TONES[status];
  }

  /** Exposed to the template (`Mar 24`). */
  protected readonly shortDate = shortDate;

  protected deadlineLabel(deadline: string | null): string {
    return deadline === null || deadline.length === 0 ? '—' : shortDate(deadline);
  }

  protected money(value: number, decimals = 2): string {
    const amount = value.toLocaleString('en-US', {
      minimumFractionDigits: decimals,
      maximumFractionDigits: decimals,
    });
    return `${amount} TND`;
  }

  protected entryText(entry: RoundUpEntry): string {
    return `${this.money(entry.paid)} rounded to ${this.money(entry.roundedTo, 0)}`;
  }

  protected entryAmount(entry: RoundUpEntry): string {
    return `+${this.money(entry.savedAmount)}`;
  }

  protected entryTime(entry: RoundUpEntry): string {
    return relativeTime(entry.occurredAt, this.clock.now());
  }

  protected readonly chartStart = computed(() => {
    const now = this.clock.now();
    return dayMonth(new Date(now.getFullYear(), now.getMonth(), 1).toISOString());
  });

  /** Height of one mini-chart bar, as a CSS percentage. */
  protected barHeight(value: number): string {
    return `${Math.round((value / this.chartMax()) * 100)}%`;
  }

  /** Turns a `HttpErrorResponse` into a readable message. */
  private describeError(error: unknown): string {
    const body = (error as { error?: { message?: string } }).error;
    if (body?.message !== undefined && body.message.length > 0) {
      return body.message;
    }
    return 'Something went wrong. Please try again.';
  }
}

/** Local `Date` → `YYYY-MM-DD`, the format of the date inputs. */
function todayIso(): string {
  const now = new Date();
  const month = `${now.getMonth() + 1}`.padStart(2, '0');
  const day = `${now.getDate()}`.padStart(2, '0');
  return `${now.getFullYear()}-${month}-${day}`;
}
