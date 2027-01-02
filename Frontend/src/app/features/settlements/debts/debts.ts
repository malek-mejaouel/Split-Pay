import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { forkJoin, of, switchMap } from 'rxjs';

import { GroupApiService } from '@app/core/api/group-api.service';
import { SettlementApiService } from '@app/core/api/settlement-api.service';
import { AuthService } from '@app/core/services/auth.service';
import { ToastService } from '@app/core/services/toast.service';
import { toUserMessage } from '@app/core/utils/http-error';
import type {
  DebtDto,
  DebtRole,
  DebtStatus,
  GroupBalanceDto,
  GroupMember,
  GroupSummary,
  RepaymentDto,
  RepaymentStatus,
  SimplificationDto,
} from '@app/models';
import { AppAvatarComponent } from '@app/shared/components/avatar/avatar';
import { AppButtonComponent } from '@app/shared/components/button/button';
import { AppCardComponent } from '@app/shared/components/card/card';
import { AppEmptyStateComponent } from '@app/shared/components/empty-state/empty-state';
import { AppErrorStateComponent } from '@app/shared/components/error-state/error-state';
import { IconComponent } from '@app/shared/components/icon/icon';
import { AppInputComponent } from '@app/shared/components/input/input';
import { AppModalComponent } from '@app/shared/components/modal/modal';
import { AppPageHeaderComponent } from '@app/shared/components/page-header/page-header';
import { AppSkeletonComponent } from '@app/shared/components/skeleton/skeleton';
import { AppTagComponent, type TagTone } from '@app/shared/components/tag/tag';
import { type DebtPerson, SettlementPeopleService } from '../settlement-people.service';
import { chargeMoney, displayMoney } from '@app/shared/utils/currency';

const STATUS_LABELS: Record<DebtStatus, string> = {
  PENDING: 'Pending',
  PARTIALLY_PAID: 'Partly paid',
  SETTLED: 'Settled',
  OVERDUE: 'Overdue',
  CANCELLED: 'Cancelled',
};

const STATUS_TONES: Record<DebtStatus, TagTone> = {
  PENDING: 'amber',
  PARTIALLY_PAID: 'violet',
  SETTLED: 'green',
  OVERDUE: 'coral',
  CANCELLED: 'neutral',
};

const REPAYMENT_TONES: Record<RepaymentStatus, TagTone> = {
  PENDING: 'amber',
  COMPLETED: 'green',
  FAILED: 'coral',
  CANCELLED: 'neutral',
};

/** Debts and credits of the signed-in user — settlement-service. */
@Component({
  selector: 'app-debts-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    ReactiveFormsModule,
    AppPageHeaderComponent,
    AppCardComponent,
    AppButtonComponent,
    AppTagComponent,
    AppAvatarComponent,
    IconComponent,
    AppInputComponent,
    AppModalComponent,
    AppEmptyStateComponent,
    AppErrorStateComponent,
    AppSkeletonComponent,
  ],
  templateUrl: './debts.html',
})
export class DebtsPage {
  private readonly api = inject(SettlementApiService);
  private readonly groupsApi = inject(GroupApiService);
  private readonly people = inject(SettlementPeopleService);
  private readonly auth = inject(AuthService);
  private readonly toast = inject(ToastService);
  private readonly fb = inject(FormBuilder);

  protected readonly loading = signal(true);
  protected readonly error = signal(false);
  protected readonly debts = signal<DebtDto[]>([]);
  protected readonly groups = signal<GroupSummary[]>([]);
  private readonly directory = signal(new Map<string, GroupMember>());

  // filters
  protected readonly role = signal<DebtRole | 'ALL'>('ALL');
  protected readonly status = signal<DebtStatus | 'OPEN' | 'ALL'>('OPEN');
  protected readonly groupId = signal<string>('ALL');

  // household panel
  protected readonly balance = signal<GroupBalanceDto | null>(null);
  protected readonly simplification = signal<SimplificationDto | null>(null);

  // detail modal
  protected readonly active = signal<DebtDto | null>(null);
  protected readonly busy = signal(false);

  // create modal
  protected readonly createOpen = signal(false);
  protected readonly createMembers = signal<GroupMember[]>([]);
  protected readonly createError = signal<string | null>(null);

  private readonly me = computed(() => this.auth.user()?.id);

  protected readonly visible = computed(() => {
    const filter = this.status();
    return this.debts().filter((debt) =>
      filter === 'ALL' ? true
        : filter === 'OPEN' ? ['PENDING', 'PARTIALLY_PAID', 'OVERDUE'].includes(debt.status)
          : debt.status === filter);
  });

  protected readonly repayForm = this.fb.nonNullable.group({
    amount: [0, [Validators.required, Validators.min(0.001)]],
    method: ['WALLET' as 'WALLET' | 'CASH', Validators.required],
  });

  protected readonly editForm = this.fb.nonNullable.group({
    dueDate: [''],
    description: [''],
  });

  protected readonly createForm = this.fb.nonNullable.group({
    groupId: ['', Validators.required],
    debtorId: ['', Validators.required],
    amount: [0, [Validators.required, Validators.min(0.001)]],
    dueDate: [''],
    description: [''],
  });

  constructor() {
    this.groupsApi.list().subscribe({
      next: (groups) => this.groups.set(groups),
      error: () => this.groups.set([]),
    });
    this.reload();
  }

  // ------------------------------------------------------------------ loading

  protected reload(): void {
    this.loading.set(true);
    this.error.set(false);
    const groupId = this.groupId() === 'ALL' ? null : this.groupId();
    const role = this.role() === 'ALL' ? null : (this.role() as DebtRole);

    this.api.listDebts({ groupId, role }).pipe(
      switchMap((debts) => forkJoin({
        debts: of(debts),
        directory: this.people.directory(debts.map((debt) => debt.groupId)),
      })),
    ).subscribe({
      next: ({ debts, directory }) => {
        this.debts.set(debts);
        this.directory.set(directory);
        this.loading.set(false);
      },
      error: () => {
        this.loading.set(false);
        this.error.set(true);
      },
    });

    if (groupId) {
      // Loaded separately: simplification answers 403 while you have no debt in the household,
      // which must not hide your balance.
      this.api.balance(groupId).subscribe({
        next: (balance) => this.balance.set(balance),
        error: () => this.balance.set(null),
      });
      this.api.simplification(groupId).subscribe({
        next: (plan) => this.simplification.set(plan),
        error: () => this.simplification.set(null),
      });
    } else {
      this.balance.set(null);
      this.simplification.set(null);
    }
  }

  protected onRole(event: Event): void {
    this.role.set((event.target as HTMLSelectElement).value as DebtRole | 'ALL');
    this.reload();
  }

  protected onStatus(event: Event): void {
    this.status.set((event.target as HTMLSelectElement).value as DebtStatus | 'OPEN' | 'ALL');
  }

  protected onGroup(event: Event): void {
    this.groupId.set((event.target as HTMLSelectElement).value);
    this.reload();
  }

  // ------------------------------------------------------------------ detail

  protected open(debt: DebtDto): void {
    this.api.getDebt(debt.id).subscribe({
      next: (full) => this.showDetail(full),
      error: () => undefined,   // the error interceptor already shows a toast
    });
  }

  private showDetail(debt: DebtDto): void {
    this.active.set(debt);
    this.repayForm.reset({ amount: debt.payableAmount ?? debt.remainingAmount, method: 'WALLET' });
    this.editForm.reset({ dueDate: debt.dueDate, description: debt.description ?? '' });
  }

  protected close(): void {
    this.active.set(null);
  }

  private refreshActive(debtId: number): void {
    this.api.getDebt(debtId).subscribe((debt) => this.showDetail(debt));
    this.reload();
  }

  protected repay(debt: DebtDto): void {
    if (this.repayForm.invalid || this.busy()) {
      this.repayForm.markAllAsTouched();
      return;
    }
    const { amount, method } = this.repayForm.getRawValue();
    this.busy.set(true);
    this.api.repay(debt.id, { amount, paymentMethod: method, idempotencyKey: crypto.randomUUID() }).subscribe({
      next: (repayment) => {
        this.busy.set(false);
        this.toast.success(method === 'WALLET'
          ? 'Wallet transfer requested — the debt updates once the wallet confirms.'
          : `Cash payment of ${this.charge(repayment.amount, debt.currency)} recorded, waiting for confirmation.`);
        this.refreshActive(debt.id);
        if (method === 'WALLET') {
          setTimeout(() => this.refreshActive(debt.id), 2500);
        }
      },
      error: () => {
        this.busy.set(false);
        this.refreshActive(debt.id);
      },
    });
  }

  protected saveEdit(debt: DebtDto): void {
    const { dueDate, description } = this.editForm.getRawValue();
    this.api.updateDebt(debt.id, { dueDate: dueDate || null, description }).subscribe({
      next: () => {
        this.toast.success('Debt updated');
        this.refreshActive(debt.id);
      },
      error: () => undefined,   // the error interceptor already shows a toast
    });
  }

  protected forgive(debt: DebtDto): void {
    this.api.cancelDebt(debt.id).subscribe({
      next: () => {
        this.toast.success('Debt cancelled');
        this.refreshActive(debt.id);
      },
      error: () => undefined,   // the error interceptor already shows a toast
    });
  }

  protected repaymentAction(debt: DebtDto, repayment: RepaymentDto,
                            action: 'confirm' | 'reject' | 'cancel'): void {
    const call = action === 'confirm' ? this.api.confirmRepayment(repayment.id)
      : action === 'reject' ? this.api.rejectRepayment(repayment.id)
        : this.api.cancelRepayment(repayment.id);
    call.subscribe({
      next: (result) => {
        this.toast.success(`Payment ${result.status.toLowerCase()}`);
        this.refreshActive(debt.id);
      },
      error: () => undefined,   // the error interceptor already shows a toast
    });
  }

  // ------------------------------------------------------------------ create

  protected openCreate(): void {
    const preset = this.groupId() !== 'ALL' ? this.groupId() : (this.groups()[0]?.id ?? '');
    this.createForm.reset({ groupId: preset, debtorId: '', amount: 0, dueDate: '', description: '' });
    this.createError.set(null);
    this.loadCreateMembers(preset);
    this.createOpen.set(true);
  }

  protected onCreateGroup(event: Event): void {
    this.loadCreateMembers((event.target as HTMLSelectElement).value);
  }

  private loadCreateMembers(groupId: string): void {
    this.createMembers.set([]);
    this.createForm.controls.debtorId.setValue('');
    if (groupId) {
      this.people.members(groupId).subscribe((members) =>
        this.createMembers.set(members.filter((member) => member.userId !== this.me())));
    }
  }

  protected submitCreate(): void {
    if (this.createForm.invalid) {
      this.createForm.markAllAsTouched();
      this.createError.set('Choose a household, a member and an amount.');
      return;
    }
    const value = this.createForm.getRawValue();
    this.api.createDebt({
      groupId: value.groupId,
      debtorId: value.debtorId,
      originalAmount: value.amount,
      dueDate: value.dueDate || null,
      description: value.description || null,
    }).subscribe({
      next: () => {
        this.createOpen.set(false);
        this.toast.success('Debt created');
        this.reload();
      },
      error: (err) => this.createError.set(toUserMessage(err)),
    });
  }

  // ------------------------------------------------------------------ view helpers

  protected person(userId: string): DebtPerson {
    return this.people.person(this.directory(), userId, this.me());
  }

  protected iAmDebtor(debt: DebtDto): boolean {
    return debt.debtorId === this.me();
  }

  protected iAmCreditor(debt: DebtDto): boolean {
    return debt.creditorId === this.me();
  }

  protected isOpen(debt: DebtDto): boolean {
    return debt.status !== 'SETTLED' && debt.status !== 'CANCELLED';
  }

  protected headline(debt: DebtDto): string {
    return this.iAmDebtor(debt)
      ? `You owe ${this.person(debt.creditorId).name}`
      : `${this.person(debt.debtorId).name} owes you`;
  }

  protected groupName(groupId: string): string {
    return this.groups().find((group) => group.id === groupId)?.name ?? 'Household';
  }

  protected paidPercent(debt: DebtDto): number {
    if (!debt.originalAmount) {
      return 0;
    }
    return Math.round(((debt.originalAmount - debt.remainingAmount) / debt.originalAmount) * 100);
  }

  protected statusLabel(status: DebtStatus): string {
    return STATUS_LABELS[status];
  }

  protected statusTone(status: DebtStatus): TagTone {
    return STATUS_TONES[status];
  }

  protected repaymentTone(status: RepaymentStatus): TagTone {
    return REPAYMENT_TONES[status];
  }

  protected money(value: number | null | undefined, currency = 'TND'): string {
    return displayMoney(value ?? 0, currency, 3);
  }

  /** Amount that is or was really paid, with its display equivalent. */
  protected charge(value: number | null | undefined, currency = 'TND'): string {
    return chargeMoney(value ?? 0, currency, 3);
  }

  protected shortDate(value: string | null | undefined): string {
    return value ? new Date(value).toLocaleDateString('en-GB', { day: 'numeric', month: 'short', year: 'numeric' }) : '—';
  }
}
