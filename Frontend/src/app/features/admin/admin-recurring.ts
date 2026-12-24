import { DatePipe, DecimalPipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  inject,
  input,
  model,
  signal,
} from '@angular/core';

import type { AdminGroupRecord, AdminUserRecord } from '@app/core/api/admin-api.service';
import { AdminRecordsApiService } from '@app/core/api/admin-records-api.service';
import type {
  OccurrenceStatus,
  RecurringOccurrenceDto,
  RecurringRuleDto,
  RecurringRuleFrequency,
} from '@app/models';
import { AppButtonComponent } from '@app/shared/components/button/button';
import { AppCardComponent } from '@app/shared/components/card/card';
import { householdLabel, personLabel, todayIso } from './admin-labels';

/** Admin workspace tab: every recurring bill, with edit, pause, delete and its due dates. */
@Component({
  selector: 'app-admin-recurring',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DatePipe, DecimalPipe, AppButtonComponent, AppCardComponent],
  template: `
    @if (error() && editing() === null) {
      <p class="admin-action-error" role="alert">{{ error() }}</p>
    }
    <div class="admin-table-wrap">
      <table class="admin-table">
        <thead>
          <tr><th>Recurring bill</th><th>Payer</th><th>Amount</th><th>Status</th><th>Next due</th><th>Actions</th></tr>
        </thead>
        <tbody>
          @for (rule of filtered(); track rule.id) {
            <tr>
              <td>
                <strong>{{ rule.title }}</strong>
                <small>{{ household(rule) }}{{ rule.description ? ' · ' + rule.description : '' }}</small>
              </td>
              <td><small>{{ person(rule.payerId) }}</small></td>
              <td>
                <strong>{{ rule.amount | number: '1.2-2' }} {{ rule.currency }}</strong>
                <small>{{ rule.frequency === 'WEEKLY' ? 'Every week' : 'Every month' }}</small>
              </td>
              <td>
                <span class="admin-status" [class]="rule.active ? 'status-good' : 'status-neutral'">
                  {{ rule.active ? 'ACTIVE' : 'PAUSED' }}
                </span>
              </td>
              <td>{{ rule.nextDueDate | date: 'mediumDate' }}</td>
              <td>
                <div class="admin-row-actions">
                  <button type="button" class="admin-action" [attr.aria-expanded]="expandedId() === rule.id"
                          (click)="toggleOccurrences(rule.id)">
                    {{ expandedId() === rule.id ? 'Hide due dates' : 'Due dates' }}
                  </button>
                  <button type="button" class="admin-action" [disabled]="busy()" (click)="openEditor(rule)">Edit</button>
                  <button type="button" class="admin-action" [disabled]="busy()" (click)="toggleActive(rule)">
                    {{ rule.active ? 'Pause' : 'Resume' }}
                  </button>
                  <button type="button" class="admin-action danger" [disabled]="busy()" (click)="remove(rule)">Delete</button>
                </div>
              </td>
            </tr>
            @if (expandedId() === rule.id) {
              <tr class="admin-expanded-row">
                <td colspan="6">
                  @if (occurrences(); as items) {
                    <div class="admin-member-list">
                      @for (item of items; track item.id) {
                        <div class="admin-member-row">
                          <span>
                            <strong>{{ item.scheduledDate | date: 'mediumDate' }} · {{ item.amount | number: '1.2-2' }} {{ rule.currency }}</strong>
                            @if (item.observations) { <small>{{ item.observations }}</small> }
                          </span>
                          <span class="admin-status" [class]="statusClass(item.status)">{{ item.status }}</span>
                          @if (item.status !== 'CREATED' && item.status !== 'CANCELLED') {
                            <button type="button" class="admin-action danger" [disabled]="busy()"
                                    (click)="cancelOccurrence(item)">Cancel</button>
                          }
                        </div>
                      } @empty {
                        <p class="admin-muted">No due date has been scheduled for this bill.</p>
                      }
                    </div>
                  } @else {
                    <span class="admin-muted">Loading due dates…</span>
                  }
                </td>
              </tr>
            }
          } @empty {
            <tr>
              <td colspan="6" class="admin-empty">
                {{ rules().length === 0 ? 'There are no recurring bills yet.' : 'No recurring bills match this search.' }}
              </td>
            </tr>
          }
        </tbody>
      </table>
    </div>

    @if (editing(); as rule) {
      <div class="admin-modal-backdrop" (click)="closeEditor()">
        <section appCard class="admin-user-modal" role="dialog" aria-modal="true"
                 aria-labelledby="admin-rule-modal-title" (click)="$event.stopPropagation()">
          <div class="admin-user-modal-head">
            <div>
              <span class="eyebrow">RECURRING BILL</span>
              <h2 id="admin-rule-modal-title">Update recurring bill</h2>
            </div>
            <button type="button" class="admin-action" aria-label="Close dialog" (click)="closeEditor()">Close</button>
          </div>
          <form class="admin-user-form"
                (submit)="save(rule, title.value, description.value, amount.value, frequency.value, nextDueDate.value, $event)">
            <label>Title
              <input #title [value]="rule.title" minlength="3" maxlength="100" required />
            </label>
            <label>Description <span class="optional-label">Optional</span>
              <input #description [value]="rule.description ?? ''" maxlength="255" />
            </label>
            <label>Amount ({{ rule.currency }})
              <input #amount type="number" min="0.01" step="0.01" required [value]="rule.amount" />
            </label>
            <label>Repeats
              <select #frequency>
                <option value="WEEKLY" [selected]="rule.frequency === 'WEEKLY'">Every week</option>
                <option value="MONTHLY" [selected]="rule.frequency === 'MONTHLY'">Every month</option>
              </select>
            </label>
            <label>Next due date
              <input #nextDueDate type="date" required [min]="today" [value]="rule.nextDueDate" />
            </label>
            <p class="admin-user-note">The payer, household and split stay the same.</p>
            @if (error()) {
              <p class="admin-action-error" role="alert">{{ error() }}</p>
            }
            <div class="admin-modal-actions">
              <button type="button" class="admin-action" (click)="closeEditor()">Cancel</button>
              <button appButton type="submit" [disabled]="busy()">{{ busy() ? 'Saving…' : 'Save changes' }}</button>
            </div>
          </form>
        </section>
      </div>
    }
  `,
})
export class AdminRecurringComponent {
  private readonly api = inject(AdminRecordsApiService);

  readonly rules = model.required<RecurringRuleDto[]>();
  readonly users = input.required<AdminUserRecord[]>();
  readonly groups = input.required<AdminGroupRecord[]>();
  readonly query = input('');

  protected readonly today = todayIso();
  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly editing = signal<RecurringRuleDto | null>(null);
  protected readonly expandedId = signal<string | null>(null);
  /** `null` while loading. */
  protected readonly occurrences = signal<RecurringOccurrenceDto[] | null>(null);

  protected readonly filtered = computed(() => {
    const query = this.query().trim().toLowerCase();
    return this.rules().filter((rule) =>
      [
        rule.title,
        rule.description ?? '',
        rule.id,
        rule.active ? 'active' : 'paused',
        rule.frequency,
        rule.payerId,
        this.person(rule.payerId),
        this.household(rule),
      ]
        .join(' ')
        .toLowerCase()
        .includes(query),
    );
  });

  protected person(id: string): string {
    return personLabel(this.users(), id);
  }

  protected household(rule: RecurringRuleDto): string {
    return householdLabel(this.groups(), rule.groupId);
  }

  protected toggleOccurrences(id: string): void {
    if (this.expandedId() === id) {
      this.expandedId.set(null);
      return;
    }
    this.expandedId.set(id);
    this.occurrences.set(null);
    this.error.set('');
    this.api.listOccurrences(id).subscribe({
      next: (items) => {
        // Ignore the answer if another bill was opened meanwhile.
        if (this.expandedId() === id) {
          this.occurrences.set(items);
        }
      },
      error: () => {
        if (this.expandedId() === id) {
          this.expandedId.set(null);
          this.error.set('The due dates could not be loaded. Try again.');
        }
      },
    });
  }

  protected cancelOccurrence(occurrence: RecurringOccurrenceDto): void {
    if (!globalThis.confirm('Cancel this due date? This can’t be undone.')) {
      return;
    }
    this.start();
    this.api.cancelOccurrence(occurrence.id).subscribe({
      next: (updated) => {
        this.occurrences.update((items) =>
          items?.map((item) => (item.id === updated.id ? updated : item)) ?? null,
        );
        this.busy.set(false);
      },
      error: (error: unknown) => this.fail(error, 'The due date could not be cancelled. Refresh and try again.'),
    });
  }

  protected openEditor(rule: RecurringRuleDto): void {
    this.error.set('');
    this.editing.set(rule);
  }

  protected closeEditor(): void {
    if (!this.busy()) {
      this.error.set('');
      this.editing.set(null);
    }
  }

  protected save(
    rule: RecurringRuleDto,
    title: string,
    description: string,
    amount: string,
    frequency: string,
    nextDueDate: string,
    event: Event,
  ): void {
    event.preventDefault();
    this.start();
    this.api
      .updateRule(rule.id, {
        title: title.trim(),
        description: description.trim() || null,
        amount: Number(amount),
        currency: rule.currency,
        splitType: rule.splitType,
        frequency: frequency as RecurringRuleFrequency,
        nextDueDate,
        groupId: rule.groupId,
      })
      .subscribe({
        next: (updated) => {
          this.replace(updated);
          this.busy.set(false);
          this.editing.set(null);
        },
        error: (error: unknown) => this.fail(error, 'The bill could not be updated. Refresh and try again.'),
      });
  }

  protected toggleActive(rule: RecurringRuleDto): void {
    this.start();
    this.api.setRuleActive(rule.id, !rule.active).subscribe({
      next: (updated) => {
        this.replace(updated);
        this.busy.set(false);
      },
      error: (error: unknown) => this.fail(error, 'The bill could not be changed. Refresh and try again.'),
    });
  }

  protected remove(rule: RecurringRuleDto): void {
    if (!globalThis.confirm(
      `Delete "${rule.title}" and all its due dates? Expenses already created are kept. This can’t be undone.`,
    )) {
      return;
    }
    this.start();
    this.api.deleteRule(rule.id).subscribe({
      next: () => {
        this.rules.update((items) => items.filter((item) => item.id !== rule.id));
        this.busy.set(false);
      },
      error: (error: unknown) => this.fail(error, 'The bill could not be deleted. Refresh and try again.'),
    });
  }

  protected statusClass(status: OccurrenceStatus): string {
    switch (status) {
      case 'CREATED':
        return 'status-good';
      case 'PLANNED':
      case 'CONFIRMED':
        return 'status-pending';
      case 'FAILED':
        return 'status-bad';
      default:
        return 'status-neutral';
    }
  }

  private start(): void {
    this.busy.set(true);
    this.error.set('');
  }

  private replace(updated: RecurringRuleDto): void {
    this.rules.update((items) => items.map((item) => (item.id === updated.id ? updated : item)));
  }

  /** recurring-service answers in French, so its error codes are translated here. */
  private fail(error: unknown, fallback: string): void {
    const code = error instanceof HttpErrorResponse ? error.error?.code : null;
    this.error.set(
      code === 'DUPLICATE_RECURRING'
        ? 'This household already has an active bill with the same title and frequency.'
        : code === 'VALIDATION_ERROR' || code === 'INVALID_INPUT'
          ? 'Check the title, the amount and the date: the next due date can’t be in the past.'
          : code === 'CONFLICT'
            ? 'This due date already created an expense, so it can’t be cancelled.'
            : fallback,
    );
    this.busy.set(false);
  }
}
