import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal, untracked } from '@angular/core';
import { Router, RouterLink } from '@angular/router';

import { GroupApiService } from '@app/core/api/group-api.service';
import type { GroupMember, GroupSummary } from '@app/models';
import { AppCardComponent } from '@app/shared/components/card/card';
import { AppEmptyStateComponent } from '@app/shared/components/empty-state/empty-state';
import { AppErrorStateComponent } from '@app/shared/components/error-state/error-state';
import { AppPageHeaderComponent } from '@app/shared/components/page-header/page-header';
import { AppSkeletonComponent } from '@app/shared/components/skeleton/skeleton';

import { GroupExpensesComponent } from './group-expenses/group-expenses';

/**
 * Expenses of the signed-in user's households, one household at a time (the
 * service lists expenses per household). The choice is kept in the URL
 * (`/expenses?group=<id>`) so other pages can link to it.
 */
@Component({
  selector: 'app-expenses-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    RouterLink,
    AppCardComponent,
    AppEmptyStateComponent,
    AppErrorStateComponent,
    AppPageHeaderComponent,
    AppSkeletonComponent,
    GroupExpensesComponent,
  ],
  template: `
    <app-page-header
      eyebrow="SHARED SPENDING"
      title="Expenses"
      subtitle="Add what was spent, split it, and confirm it to create the debts."
    >
      <a class="button button-secondary" routerLink="/debts">See debts</a>
    </app-page-header>

    @if (failed()) {
      <app-error-state
        title="Couldn’t load your households"
        message="Expenses belong to a household. Try again in a moment."
        (retried)="load()"
      />
    } @else if (loading()) {
      <app-skeleton />
    } @else if (groups().length === 0) {
      <app-empty-state
        emoji="🏠"
        title="No household yet"
        message="Create or join a household to start sharing expenses."
      />
    } @else {
      <section appCard class="debts-toolbar">
        <label class="debts-field">
          <span>Household</span>
          <select (change)="select($event)">
            @for (group of groups(); track group.id) {
              <option [value]="group.id" [selected]="group.id === groupId()">{{ group.name }}</option>
            }
          </select>
        </label>
      </section>

      @if (members(); as people) {
        <app-group-expenses [groupId]="groupId()" [members]="people" />
      } @else {
        <app-skeleton />
      }
    }
  `,
})
export class ExpensesPage {
  /** `?group=` query parameter. */
  readonly group = input<string>();

  private readonly groupApi = inject(GroupApiService);
  private readonly router = inject(Router);

  protected readonly loading = signal(true);
  protected readonly failed = signal(false);
  protected readonly groups = signal<GroupSummary[]>([]);
  protected readonly members = signal<GroupMember[] | null>(null);

  /** The household of the URL when it is one of yours, else the first one. */
  protected readonly groupId = computed(() => {
    const groups = this.groups();
    return (groups.find((group) => group.id === this.group()) ?? groups[0])?.id ?? '';
  });

  constructor() {
    this.load();

    effect((onCleanup) => {
      const id = this.groupId();
      this.members.set(null);
      if (!id) {
        return;
      }
      // untracked: the HTTP interceptors read the session signals.
      const request = untracked(() =>
        this.groupApi.members(id).subscribe({
          next: (members) => this.members.set(members),
          error: () => this.failed.set(true),
        }),
      );
      onCleanup(() => request.unsubscribe());
    });
  }

  protected load(): void {
    this.loading.set(true);
    this.failed.set(false);
    this.groups.set([]);
    this.groupApi.list().subscribe({
      next: (groups) => {
        this.groups.set(groups);
        this.loading.set(false);
      },
      error: () => {
        this.failed.set(true);
        this.loading.set(false);
      },
    });
  }

  protected select(event: Event): void {
    const group = (event.target as HTMLSelectElement).value;
    void this.router.navigate([], { queryParams: { group }, replaceUrl: true });
  }
}
