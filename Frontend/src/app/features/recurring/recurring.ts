import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { AbstractControl, FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { finalize, forkJoin, map, of, switchMap } from 'rxjs';

import { ExpenseApiService } from '@app/core/api/expense-api.service';
import { GroupApiService } from '@app/core/api/group-api.service';
import { RecurringApiService } from '@app/core/api/recurring-api.service';
import { ToastService } from '@app/core/services/toast.service';
import { TokenStorageService } from '@app/core/services/token-storage.service';
import { UiModalService } from '@app/core/services/ui-modal.service';
import { toUserMessage } from '@app/core/utils/http-error';
import type {
  GroupSummary,
  OccurrenceStatus,
  RecurringOccurrenceDto,
  RecurringRuleDto,
  RecurringRuleFrequency,
  RecurringRuleInput,
  RecurringSplitType,
} from '@app/models';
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
import { calendarDayDiff, dueLabel, shortDate } from '@app/shared/utils/date-format';

type StatusFilter = 'ALL' | 'ACTIVE' | 'PAUSED';

const SPLIT_LABELS: Record<RecurringSplitType, string> = {
  EQUAL: 'Equal split',
  PERCENT: 'Split by percent',
  EXACT: 'Exact amounts',
};

const OCCURRENCE_LABELS: Record<OccurrenceStatus, string> = {
  PLANNED: 'Planned',
  CONFIRMED: 'Confirmed',
  CREATED: 'Created',
  CANCELLED: 'Cancelled',
  FAILED: 'Failed',
};

const OCCURRENCE_TONES: Record<OccurrenceStatus, TagTone> = {
  PLANNED: 'violet',
  CONFIRMED: 'amber',
  CREATED: 'green',
  CANCELLED: 'neutral',
  FAILED: 'coral',
};

const WEEKDAYS = ['Sunday', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday'];

/**
 * Recurring expenses — a full CRUD on the **recurring-service**.
 *
 * The service lists rules per household, so the page loads the caller's
 * households (account-service) and merges their rules. Only the payer of a rule
 * may change it or see its due dates. Dates use the real clock: `ClockService`
 * is frozen on the demo date while other modules are still mocked.
 */
@Component({
  selector: 'app-recurring-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    ReactiveFormsModule,
    RouterLink,
    AppPageHeaderComponent,
    AppCardComponent,
    AppButtonComponent,
    AppTagComponent,
    AppSwitchComponent,
    AppInputComponent,
    AppModalComponent,
    AppEmptyStateComponent,
    AppSkeletonComponent,
    AppErrorStateComponent,
    IconComponent,
  ],
  templateUrl: './recurring.html',
})
export class RecurringPage {
  private readonly recurring = inject(RecurringApiService);
  private readonly expenses = inject(ExpenseApiService);
  private readonly modals = inject(UiModalService);
  private readonly groupApi = inject(GroupApiService);
  private readonly storage = inject(TokenStorageService);
  private readonly toast = inject(ToastService);
  private readonly fb = inject(FormBuilder);

  protected readonly today = todayIso();

  // ---------------------------------------------------------------- list

  protected readonly groups = signal<GroupSummary[]>([]);
  protected readonly rules = signal<RecurringRuleDto[]>([]);
  protected readonly loading = signal(true);
  protected readonly error = signal(false);

  protected readonly search = signal('');
  protected readonly groupFilter = signal('ALL');
  protected readonly statusFilter = signal<StatusFilter>('ALL');

  protected readonly visibleRules = computed(() => {
    const term = this.search().trim().toLowerCase();
    const group = this.groupFilter();
    const status = this.statusFilter();
    return this.rules().filter(
      (rule) =>
        (term === '' || rule.title.toLowerCase().includes(term))
        && (group === 'ALL' || rule.groupId === group)
        && (status === 'ALL' || rule.active === (status === 'ACTIVE')),
    );
  });

  // ------------------------------------------------------------- summary

  protected readonly activeCount = computed(() => this.rules().filter((rule) => rule.active).length);

  /** Total charged over the next 30 days, one entry per currency. */
  protected readonly next30Days = computed(() => {
    const limit = addDays(this.today, 30);
    const totals = new Map<string, number>();
    for (const rule of this.rules()) {
      const charges = dueDates(rule, this.today, limit).length;
      if (charges > 0) {
        totals.set(rule.currency, (totals.get(rule.currency) ?? 0) + charges * rule.amount);
      }
    }
    return totals.size === 0
      ? this.money(0, 'TND')
      : [...totals].map(([currency, total]) => this.money(total, currency)).join(' + ');
  });

  protected readonly calendar = computed(() => {
    const last = addDays(this.today, 6);
    const due = new Set(this.rules().flatMap((rule) => dueDates(rule, this.today, last)));
    return Array.from({ length: 7 }, (_, offset) => {
      const iso = addDays(this.today, offset);
      const date = localDate(iso);
      return {
        iso,
        weekday: WEEKDAYS[date.getDay()].charAt(0),
        day: date.getDate(),
        due: due.has(iso),
      };
    });
  });

  // ---------------------------------------------------------------- form

  protected readonly formOpen = signal(false);
  protected readonly editing = signal<RecurringRuleDto | null>(null);
  protected readonly saving = signal(false);
  protected readonly formError = signal<string | null>(null);

  protected readonly form = this.fb.nonNullable.group({
    title: ['', [Validators.required, Validators.minLength(3), Validators.maxLength(100)]],
    description: ['', [Validators.maxLength(255)]],
    groupId: ['', [Validators.required]],
    amount: [0, [Validators.required, Validators.min(0.01)]],
    currency: ['TND', [Validators.required, Validators.pattern(/^[A-Z]{3}$/)]],
    frequency: ['MONTHLY' as RecurringRuleFrequency, [Validators.required]],
    splitType: ['EQUAL' as RecurringSplitType, [Validators.required]],
    nextDueDate: [this.today, [Validators.required, notInThePast]],
  });

  // -------------------------------------------------------------- delete

  protected readonly confirmDelete = signal<RecurringRuleDto | null>(null);
  protected readonly deleting = signal(false);

  // ---------------------------------------------------------- occurrences

  protected readonly activeRule = signal<RecurringRuleDto | null>(null);
  protected readonly occurrences = signal<RecurringOccurrenceDto[]>([]);
  protected readonly occurrencesLoading = signal(false);
  protected readonly occurrenceSaving = signal(false);
  protected readonly editingOccurrence = signal<RecurringOccurrenceDto | null>(null);
  protected readonly occurrenceError = signal<string | null>(null);

  protected readonly occurrenceForm = this.fb.nonNullable.group({
    scheduledDate: [this.today, [Validators.required]],
    amount: [0, [Validators.required, Validators.min(0.01)]],
    observations: ['', [Validators.maxLength(500)]],
  });

  constructor() {
    this.load();
  }

  protected load(): void {
    this.loading.set(true);
    this.error.set(false);

    this.groupApi
      .list()
      .pipe(
        switchMap((groups) =>
          (groups.length === 0
            ? of([] as RecurringRuleDto[][])
            : forkJoin(groups.map((group) => this.recurring.listByGroup(group.id)))
          ).pipe(map((lists) => ({ groups, rules: lists.flat() }))),
        ),
      )
      .subscribe({
        next: ({ groups, rules }) => {
          this.groups.set(groups);
          this.setRules(rules);
          this.loading.set(false);
        },
        error: () => {
          this.error.set(true);
          this.loading.set(false);
        },
      });
  }

  protected value(event: Event): string {
    return (event.target as HTMLInputElement | HTMLSelectElement).value;
  }

  protected onStatusFilter(event: Event): void {
    this.statusFilter.set(this.value(event) as StatusFilter);
  }

  // ------------------------------------------------------- create / edit

  protected openCreate(): void {
    const filter = this.groupFilter();
    this.editing.set(null);
    this.formError.set(null);
    this.form.reset({ groupId: filter === 'ALL' ? (this.groups()[0]?.id ?? '') : filter });
    this.formOpen.set(true);
  }

  protected openEdit(rule: RecurringRuleDto): void {
    this.editing.set(rule);
    this.formError.set(null);
    this.form.reset({ ...rule, description: rule.description ?? '' });
    this.formOpen.set(true);
  }

  protected closeForm(): void {
    this.formOpen.set(false);
  }

  protected invalid(name: keyof typeof this.form.controls): boolean {
    const control = this.form.controls[name];
    return control.invalid && (control.dirty || control.touched);
  }

  protected submitForm(): void {
    if (this.saving()) {
      return;
    }
    this.form.markAllAsTouched();
    if (this.form.invalid) {
      this.formError.set('Please fix the highlighted fields.');
      return;
    }

    const value = this.form.getRawValue();
    const input: RecurringRuleInput = {
      title: value.title.trim(),
      description: value.description.trim() || null,
      amount: Number(value.amount),
      currency: value.currency,
      splitType: value.splitType,
      frequency: value.frequency,
      nextDueDate: value.nextDueDate,
      groupId: value.groupId,
    };
    const editing = this.editing();

    this.saving.set(true);
    this.formError.set(null);
    (editing ? this.recurring.update(editing.id, input) : this.recurring.create(input)).subscribe({
      next: (rule) => {
        this.saving.set(false);
        this.formOpen.set(false);
        this.setRules([...this.rules().filter((entry) => entry.id !== rule.id), rule]);
        this.toast.success(editing ? `“${rule.title}” updated.` : `“${rule.title}” created.`);
      },
      error: (error: unknown) => {
        this.saving.set(false);
        this.formError.set(toUserMessage(error));
      },
    });
  }

  // ------------------------------------------------------ pause / delete

  protected toggle(rule: RecurringRuleDto, active: boolean): void {
    this.recurring.setActive(rule.id, active).subscribe({
      next: (updated) => {
        this.setRules(this.rules().map((entry) => (entry.id === updated.id ? updated : entry)));
        this.toast.success(`“${updated.title}” ${updated.active ? 'resumed' : 'paused'}.`);
      },
      // The switch already moved: reload to show the real state again.
      error: () => this.load(),
    });
  }

  protected deleteNow(): void {
    const rule = this.confirmDelete();
    if (rule === null || this.deleting()) {
      return;
    }
    this.deleting.set(true);
    this.recurring.delete(rule.id).subscribe({
      next: () => {
        this.deleting.set(false);
        this.confirmDelete.set(null);
        this.setRules(this.rules().filter((entry) => entry.id !== rule.id));
        this.toast.success(`“${rule.title}” deleted.`);
      },
      error: () => this.deleting.set(false),
    });
  }

  // ---------------------------------------------------------- occurrences

  protected openOccurrences(rule: RecurringRuleDto): void {
    this.activeRule.set(rule);
    this.occurrences.set([]);
    this.resetOccurrenceForm();
    this.loadOccurrences(rule.id);
  }

  protected closeOccurrences(): void {
    this.activeRule.set(null);
  }

  protected editOccurrence(item: RecurringOccurrenceDto): void {
    this.editingOccurrence.set(item);
    this.occurrenceError.set(null);
    this.occurrenceForm.reset({
      scheduledDate: item.scheduledDate,
      amount: item.amount,
      observations: item.observations ?? '',
    });
  }

  protected resetOccurrenceForm(): void {
    const rule = this.activeRule();
    this.editingOccurrence.set(null);
    this.occurrenceError.set(null);
    this.occurrenceForm.reset({ scheduledDate: rule?.nextDueDate, amount: rule?.amount });
  }

  protected submitOccurrence(): void {
    const rule = this.activeRule();
    if (rule === null || this.occurrenceSaving()) {
      return;
    }
    if (this.occurrenceForm.invalid) {
      this.occurrenceError.set('Enter a date and an amount above zero.');
      return;
    }

    const value = this.occurrenceForm.getRawValue();
    const input = {
      scheduledDate: value.scheduledDate,
      amount: Number(value.amount),
      observations: value.observations.trim() || null,
    };
    const editing = this.editingOccurrence();

    this.occurrenceSaving.set(true);
    this.occurrenceError.set(null);
    (editing
      ? this.recurring.updateOccurrence(editing.id, input)
      : this.recurring.createOccurrence(rule.id, input)
    ).subscribe({
      next: () => {
        this.occurrenceSaving.set(false);
        this.toast.success(editing ? 'Due date updated.' : 'Due date added.');
        this.resetOccurrenceForm();
        this.loadOccurrences(rule.id);
      },
      error: (error: unknown) => {
        this.occurrenceSaving.set(false);
        this.occurrenceError.set(toUserMessage(error));
      },
    });
  }

  protected cancelOccurrence(item: RecurringOccurrenceDto): void {
    this.recurring.cancelOccurrence(item.id).subscribe({
      next: () => {
        this.toast.success('Due date cancelled.');
        if (this.editingOccurrence()?.id === item.id) {
          this.resetOccurrenceForm();
        }
        this.loadOccurrences(item.recurringExpenseId);
      },
      // The error interceptor already shows the reason.
      error: () => undefined,
    });
  }

  protected readonly triggering = signal(false);
  /** Applies to the next expense created from a due date. */
  protected readonly payFromWallet = signal(false);

  protected onPayFromWallet(event: Event): void {
    this.payFromWallet.set((event.target as HTMLInputElement).checked);
  }

  /** Creates the expense of a due date, then opens it so the payer can split it. */
  protected createExpense(item: RecurringOccurrenceDto): void {
    if (this.triggering()) {
      return;
    }
    this.triggering.set(true);
    this.recurring
      .triggerOccurrence(item.id, this.payFromWallet())
      .pipe(
        switchMap((occurrence) => this.expenses.get(Number(occurrence.expenseId))),
        finalize(() => this.triggering.set(false)),
      )
      .subscribe({
        next: (expense) => {
          this.toast.success('Expense created. Now split it.');
          this.closeOccurrences();
          this.modals.expensesChanged();
          this.modals.openExpense({ expense, step: 'split' });
          // The next due date moves once recurring-service hears about the expense.
          setTimeout(() => this.load(), 1500);
        },
        // The error interceptor already shows the reason.
        error: () => this.loadOccurrences(item.recurringExpenseId),
      });
  }

  private loadOccurrences(ruleId: string): void {
    this.occurrencesLoading.set(true);
    this.recurring.listOccurrences(ruleId).subscribe({
      next: (items) => {
        // Ignore a late answer for a panel that was closed or switched.
        if (this.activeRule()?.id === ruleId) {
          this.occurrences.set(items);
          this.occurrencesLoading.set(false);
        }
      },
      error: () => {
        this.occurrencesLoading.set(false);
        this.occurrenceError.set('We couldn’t load the due dates.');
      },
    });
  }

  // -------------------------------------------------------------- labels

  protected isPayer(rule: RecurringRuleDto): boolean {
    return rule.payerId === this.storage.user()?.id;
  }

  protected groupName(rule: RecurringRuleDto): string {
    return this.groups().find((group) => group.id === rule.groupId)?.name ?? 'Household';
  }

  protected frequencyLabel(rule: RecurringRuleDto): string {
    const date = localDate(rule.nextDueDate);
    return rule.frequency === 'WEEKLY'
      ? `Every ${WEEKDAYS[date.getDay()]}`
      : `Monthly · ${ordinal(date.getDate())}`;
  }

  protected splitLabel(rule: RecurringRuleDto): string {
    const members = this.groups().find((group) => group.id === rule.groupId)?.memberCount ?? 0;
    return rule.splitType === 'EQUAL' && members > 1
      ? `${this.money(rule.amount / members, rule.currency)} each`
      : SPLIT_LABELS[rule.splitType];
  }

  protected tagLabel(rule: RecurringRuleDto): string {
    return rule.active ? dueLabel(`${rule.nextDueDate}T00:00:00`, new Date()) : 'Paused';
  }

  protected tagTone(rule: RecurringRuleDto): TagTone {
    if (!rule.active) {
      return 'amber';
    }
    return calendarDayDiff(`${rule.nextDueDate}T00:00:00`, new Date()) >= -7 ? 'coral' : 'violet';
  }

  protected occurrenceLabel(status: OccurrenceStatus): string {
    return OCCURRENCE_LABELS[status];
  }

  protected occurrenceTone(status: OccurrenceStatus): TagTone {
    return OCCURRENCE_TONES[status];
  }

  protected dateLabel(iso: string): string {
    return `${shortDate(`${iso}T00:00:00`)}, ${iso.slice(0, 4)}`;
  }

  protected money(value: number, currency: string): string {
    const amount = value.toLocaleString('en-US', {
      minimumFractionDigits: 2,
      maximumFractionDigits: 2,
    });
    return `${amount} ${currency}`;
  }

  private setRules(rules: RecurringRuleDto[]): void {
    this.rules.set(
      [...rules].sort(
        (a, b) => Number(b.active) - Number(a.active) || a.nextDueDate.localeCompare(b.nextDueDate),
      ),
    );
  }
}

function notInThePast(control: AbstractControl<string>): { past: true } | null {
  return control.value && control.value < todayIso() ? { past: true } : null;
}

/** `yyyy-MM-dd` as local midnight (`new Date(iso)` alone would be UTC). */
function localDate(iso: string): Date {
  return new Date(`${iso}T00:00:00`);
}

function toIso(date: Date): string {
  const month = `${date.getMonth() + 1}`.padStart(2, '0');
  const day = `${date.getDate()}`.padStart(2, '0');
  return `${date.getFullYear()}-${month}-${day}`;
}

function todayIso(): string {
  return toIso(new Date());
}

function addDays(iso: string, days: number): string {
  const date = localDate(iso);
  date.setDate(date.getDate() + days);
  return toIso(date);
}

/** Adds one month, clamped to the last day of a shorter month (like the service). */
function addMonth(iso: string): string {
  const date = localDate(iso);
  const day = date.getDate();
  date.setDate(1);
  date.setMonth(date.getMonth() + 1);
  const lastDay = new Date(date.getFullYear(), date.getMonth() + 1, 0).getDate();
  date.setDate(Math.min(day, lastDay));
  return toIso(date);
}

/** Charge dates of an active rule within `[from, to]`. */
function dueDates(rule: RecurringRuleDto, from: string, to: string): string[] {
  const dates: string[] = [];
  if (!rule.active) {
    return dates;
  }
  let date = rule.nextDueDate;
  while (date <= to) {
    if (date >= from) {
      dates.push(date);
    }
    date = rule.frequency === 'WEEKLY' ? addDays(date, 7) : addMonth(date);
  }
  return dates;
}

function ordinal(day: number): string {
  const suffix = day >= 11 && day <= 13 ? 'th' : (['th', 'st', 'nd', 'rd'][day % 10] ?? 'th');
  return `${day}${suffix}`;
}
