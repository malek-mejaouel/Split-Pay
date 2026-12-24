import { DatePipe, DecimalPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { forkJoin } from 'rxjs';

import {
  AdminApiService,
  type AdminUserStatus,
  type AdminGroupRecord,
  type AdminKycDecision,
  type AdminKycRequestRecord,
  type AdminUserRecord,
} from '@app/core/api/admin-api.service';
import { AdminRecordsApiService } from '@app/core/api/admin-records-api.service';
import type {
  DebtDto,
  GroupMemberRecord,
  RecurringRuleDto,
  SavingsContributionDto,
  SavingsGoalDto,
} from '@app/models';
import { SavingsApiService } from '@app/core/api/savings-api.service';
import { AuthService } from '@app/core/services/auth.service';
import { AppButtonComponent } from '@app/shared/components/button/button';
import { AppCardComponent } from '@app/shared/components/card/card';
import { AppErrorStateComponent } from '@app/shared/components/error-state/error-state';
import { AppPageHeaderComponent } from '@app/shared/components/page-header/page-header';
import { AppSkeletonComponent } from '@app/shared/components/skeleton/skeleton';
import { AdminDebtsComponent } from './admin-debts';
import { personLabel } from './admin-labels';
import { AdminRecurringComponent } from './admin-recurring';

type AdminTab = 'users' | 'groups' | 'goals' | 'contributions' | 'debts' | 'recurring';

@Component({
  selector: 'app-admin-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    DatePipe,
    DecimalPipe,
    AdminDebtsComponent,
    AdminRecurringComponent,
    AppButtonComponent,
    AppCardComponent,
    AppErrorStateComponent,
    AppPageHeaderComponent,
    AppSkeletonComponent,
  ],
  template: `
    <app-page-header
      eyebrow="ADMINISTRATION"
      title="Admin workspace"
      subtitle="Manage users, households, savings goals, contributions, debts, and recurring bills across SplitPay."
    >
      <button appButton variant="secondary" type="button" (click)="load()">Refresh data</button>
    </app-page-header>

    @if (loading()) {
      <app-skeleton />
    } @else if (error()) {
      <app-error-state
        title="Couldn’t load admin data"
        message="One or more admin services could not be reached. Try again."
        (retried)="load()"
      />
    } @else {
      <div class="admin-summary-grid">
        <section appCard class="admin-summary">
          <span>Registered users</span>
          <strong>{{ users().length }}</strong>
          <small>{{ activeUsers() }} active accounts</small>
        </section>
        <section appCard class="admin-summary">
          <span>Savings goals</span>
          <strong>{{ goals().length }}</strong>
          <small>{{ openGoals() }} in progress</small>
        </section>
        <section appCard class="admin-summary">
          <span>Households</span>
          <strong>{{ groups().length }}</strong>
          <small>{{ activeHouseholdMembers() }} active memberships</small>
        </section>
        <section appCard class="admin-summary">
          <span>Pending KYC reviews</span>
          <strong>{{ kycQueue().length }}</strong>
          <small>Identity checks waiting for a decision</small>
        </section>
        <section appCard class="admin-summary">
          <span>Contributions</span>
          <strong>{{ contributions().length }}</strong>
          <small>{{ pendingContributions() }} awaiting completion</small>
        </section>
        <section appCard class="admin-summary">
          <span>Open debts</span>
          <strong>{{ debtsError() ? '—' : openDebts() }}</strong>
          <small>{{ debtsError() ? 'Unavailable' : overdueDebts() + ' overdue' }}</small>
        </section>
        <section appCard class="admin-summary">
          <span>Recurring bills</span>
          <strong>{{ rulesError() ? '—' : rules().length }}</strong>
          <small>{{ rulesError() ? 'Unavailable' : activeRules() + ' active' }}</small>
        </section>
      </div>

      <section appCard class="admin-directory">
        <div class="admin-directory-head">
          <div>
            <span class="eyebrow">OPERATIONS</span>
            <h2>Manage SplitPay records</h2>
          </div>
          @if (activeTab() === 'users') {
            <button appButton type="button" (click)="openCreateUser()">Add user</button>
          }
          <label class="admin-search">
            <span class="sr-only">Search records</span>
            <input
              type="search"
              placeholder="Search by name, email, status, or ID"
              [value]="query()"
              (input)="setQuery($event)"
            />
          </label>
        </div>

        <div class="admin-tabs" role="tablist" aria-label="Admin records">
          <button type="button" role="tab" [attr.aria-selected]="activeTab() === 'users'"
                  [class.active]="activeTab() === 'users'" (click)="selectTab('users')">
            Users <span>{{ users().length }}</span>
          </button>
          <button type="button" role="tab" [attr.aria-selected]="activeTab() === 'groups'"
                  [class.active]="activeTab() === 'groups'" (click)="selectTab('groups')">
            Households <span>{{ groups().length }}</span>
          </button>
          <button type="button" role="tab" [attr.aria-selected]="activeTab() === 'goals'"
                  [class.active]="activeTab() === 'goals'" (click)="selectTab('goals')">
            Goals <span>{{ goals().length }}</span>
          </button>
          <button type="button" role="tab" [attr.aria-selected]="activeTab() === 'contributions'"
                  [class.active]="activeTab() === 'contributions'" (click)="selectTab('contributions')">
            Contributions <span>{{ contributions().length }}</span>
          </button>
          <button type="button" role="tab" [attr.aria-selected]="activeTab() === 'debts'"
                  [class.active]="activeTab() === 'debts'" (click)="selectTab('debts')">
            Debts <span>{{ debtsError() ? '—' : debts().length }}</span>
          </button>
          <button type="button" role="tab" [attr.aria-selected]="activeTab() === 'recurring'"
                  [class.active]="activeTab() === 'recurring'" (click)="selectTab('recurring')">
            Recurring <span>{{ rulesError() ? '—' : rules().length }}</span>
          </button>
        </div>

        @if (activeTab() === 'users') {
          <div class="admin-table-wrap">
            <table class="admin-table">
              <thead><tr><th>User</th><th>Account</th><th>KYC</th><th>Joined</th><th>Actions</th></tr></thead>
              <tbody>
                @for (user of filteredUsers(); track user.id) {
                  <tr>
                    <td><strong>{{ fullName(user) }}</strong><small>{{ user.email }}</small></td>
                    <td><span class="admin-status" [class]="statusClass(user.status)">{{ user.status }}</span></td>
                    <td>
                      <span class="admin-status" [class]="statusClass(user.kycStatus)">{{ user.kycStatus }}</span>
                      @if (kycRequestForUser(user.id); as request) {
                        <small>{{ request.documentType }} review</small>
                      }
                    </td>
                    <td>{{ user.createdAt | date: 'mediumDate' }}</td>
                    <td>
                      <div class="admin-row-actions">
                        @if (kycRequestForUser(user.id); as request) {
                          <button type="button" class="admin-action" [disabled]="actionBusy() === request.id"
                                  (click)="reviewKyc(request, 'VALIDATED')">Approve</button>
                          <button type="button" class="admin-action danger" [disabled]="actionBusy() === request.id"
                                  (click)="reviewKyc(request, 'REJECTED')">Reject</button>
                        }
                        <button type="button" class="admin-action" [disabled]="actionBusy() === user.id"
                                (click)="openEditUser(user)">Edit</button>
                        @if (user.status === 'ACTIVE') {
                          <button type="button" class="admin-action danger"
                                  [disabled]="actionBusy() === user.id || isCurrentAdmin(user)"
                                  [title]="isCurrentAdmin(user) ? 'You cannot close your own account' : 'Close account'"
                                  (click)="setUserStatus(user, 'CLOSED')">Close account</button>
                        } @else {
                          <button type="button" class="admin-action"
                                  [disabled]="actionBusy() === user.id"
                                  (click)="setUserStatus(user, 'ACTIVE')">Reactivate</button>
                        }
                      </div>
                    </td>
                  </tr>
                } @empty {
                  <tr><td colspan="5" class="admin-empty">No users match this search.</td></tr>
                }
              </tbody>
            </table>
          </div>
        } @else if (activeTab() === 'groups') {
          <div class="admin-table-wrap">
            <table class="admin-table">
              <thead><tr><th>Household</th><th>Owner</th><th>Members</th><th>Created</th><th>Actions</th></tr></thead>
              <tbody>
                @for (group of filteredGroups(); track group.id) {
                  <tr>
                    <td><strong>{{ group.name }}</strong><small>{{ group.description || group.id }}</small></td>
                    <td><small>{{ ownerLabel(group.ownerId) }}</small></td>
                    <td><span class="member-count">{{ group.memberCount }}</span></td>
                    <td>{{ group.createdAt | date: 'mediumDate' }}</td>
                    <td>
                      <div class="admin-row-actions">
                        <button type="button" class="admin-action" (click)="editGroup(group)">Rename</button>
                        <button type="button" class="admin-action" (click)="toggleGroupMembers(group.id)">
                          {{ expandedGroupId() === group.id ? 'Hide members' : 'Manage members' }}
                        </button>
                      </div>
                    </td>
                  </tr>
                  @if (expandedGroupId() === group.id) {
                    <tr class="admin-expanded-row">
                      <td colspan="5">
                        @if (groupMembersLoading()) {
                          <span class="admin-muted">Loading members…</span>
                        } @else {
                          <div class="admin-member-list">
                            @for (member of groupMembers(); track member.userId) {
                              <div class="admin-member-row">
                                <span><strong>{{ member.firstName }} {{ member.lastName }}</strong><small>{{ member.email }}</small></span>
                                <span class="admin-status" [class]="statusClass(member.role)">{{ member.role }}</span>
                                @if (member.role !== 'OWNER') {
                                  <button type="button" class="admin-action danger"
                                          [disabled]="actionBusy() === member.userId"
                                          (click)="removeGroupMember(group.id, member)">Remove</button>
                                }
                              </div>
                            } @empty {
                              <p class="admin-muted">This household has no active members.</p>
                            }
                          </div>
                          <form class="admin-add-member" (submit)="addGroupMember(group.id, memberEmail, $event)">
                            <input #memberEmail type="email" placeholder="Registered user email" required />
                            <button appButton type="submit" [disabled]="actionBusy() === group.id">Add member</button>
                          </form>
                        }
                      </td>
                    </tr>
                  }
                } @empty {
                  <tr><td colspan="5" class="admin-empty">No households match this search.</td></tr>
                }
              </tbody>
            </table>
          </div>
        } @else if (activeTab() === 'goals') {
          <div class="admin-table-wrap">
            <table class="admin-table">
              <thead><tr><th>Goal</th><th>Owner</th><th>Progress</th><th>Status</th><th>Deadline</th><th>Actions</th></tr></thead>
              <tbody>
                @for (goal of filteredGoals(); track goal.id) {
                  <tr>
                    <td><strong>{{ goal.name }}</strong><small>{{ goal.description || goal.id }}</small></td>
                    <td><small>{{ ownerLabel(goal.userId) }}</small></td>
                    <td><strong>{{ goal.currentAmount | number: '1.2-2' }} / {{ goal.targetAmount | number: '1.2-2' }}</strong></td>
                    <td><span class="admin-status" [class]="statusClass(goal.status)">{{ goal.status }}</span></td>
                    <td>{{ goal.deadline ? (goal.deadline | date: 'mediumDate') : 'Not set' }}</td>
                    <td>
                      @if (goal.status === 'IN_PROGRESS') {
                        <button type="button" class="admin-action danger"
                                [disabled]="actionBusy() === goal.id" (click)="cancelGoal(goal)">
                          Cancel goal
                        </button>
                      } @else {
                        <span class="admin-muted">—</span>
                      }
                    </td>
                  </tr>
                } @empty {
                  <tr><td colspan="6" class="admin-empty">No goals match this search.</td></tr>
                }
              </tbody>
            </table>
          </div>
        } @else if (activeTab() === 'debts') {
          @if (debtsError()) {
            <app-error-state title="Couldn’t load debts"
                             message="The settlement service could not be reached. Try again."
                             (retried)="loadDebts()" />
          } @else {
            <app-admin-debts [(debts)]="debts" [users]="users()" [groups]="groups()" [query]="query()" />
          }
        } @else if (activeTab() === 'recurring') {
          @if (rulesError()) {
            <app-error-state title="Couldn’t load recurring bills"
                             message="The recurring service could not be reached. Try again."
                             (retried)="loadRules()" />
          } @else {
            <app-admin-recurring [(rules)]="rules" [users]="users()" [groups]="groups()" [query]="query()" />
          }
        } @else {
          <div class="admin-table-wrap">
            <table class="admin-table">
              <thead><tr><th>Contribution</th><th>Goal</th><th>Amount</th><th>Status</th><th>Date</th></tr></thead>
              <tbody>
                @for (item of filteredContributions(); track item.id) {
                  <tr>
                    <td><strong>{{ item.description || 'Contribution' }}</strong><small>{{ item.id }}</small></td>
                    <td><strong>{{ goalName(item.goalId) }}</strong><small>{{ item.goalId }}</small></td>
                    <td><strong>{{ item.amount | number: '1.2-2' }}</strong></td>
                    <td><span class="admin-status" [class]="statusClass(item.status)">{{ item.status }}</span></td>
                    <td>{{ item.contributionDate | date: 'mediumDate' }}</td>
                  </tr>
                } @empty {
                  <tr><td colspan="5" class="admin-empty">No contributions match this search.</td></tr>
                }
              </tbody>
            </table>
          </div>
        }
      </section>
      @if (actionError()) {
        <p class="admin-action-error" role="alert">{{ actionError() }}</p>
      }
      <p class="admin-footnote">Goal cancellation keeps contribution history. Household changes are limited to names and membership. Debts with a completed or pending repayment can’t be cancelled.</p>

      @if (userEditorOpen()) {
        <div class="admin-modal-backdrop" (click)="closeUserEditor()">
          <section appCard class="admin-user-modal" role="dialog" aria-modal="true"
                   aria-labelledby="admin-user-modal-title" (click)="$event.stopPropagation()">
            <div class="admin-user-modal-head">
              <div>
                <span class="eyebrow">{{ editingUser() ? 'EDIT PROFILE' : 'NEW PROFILE' }}</span>
                <h2 id="admin-user-modal-title">{{ editingUser() ? 'Update user' : 'Add user' }}</h2>
              </div>
              <button type="button" class="admin-action" aria-label="Close dialog"
                      (click)="closeUserEditor()">Close</button>
            </div>
            <form class="admin-user-form"
                  (submit)="saveUser(firstName.value, lastName.value, email.value, phone.value, $event)">
              <label>First name
                <input #firstName [value]="editingUser()?.firstName ?? ''" maxlength="100" required />
              </label>
              <label>Last name
                <input #lastName [value]="editingUser()?.lastName ?? ''" maxlength="100" required />
              </label>
              <label>Email
                <input #email type="email" [value]="editingUser()?.email ?? ''"
                       [readonly]="editingUser() !== null" maxlength="255" required />
              </label>
              <label>Phone <span class="optional-label">Optional</span>
                <input #phone type="tel" [value]="editingUser()?.phone ?? ''" maxlength="30" />
              </label>
              <p class="admin-user-note">
                @if (editingUser()) {
                  Email and login identity are managed by the identity provider.
                } @else {
                  Creates a profile for this email-based development identity. Login credentials are managed by the identity provider.
                }
              </p>
              @if (actionError()) {
                <p class="admin-action-error" role="alert">{{ actionError() }}</p>
              }
              <div class="admin-modal-actions">
                <button type="button" class="admin-action" (click)="closeUserEditor()">Cancel</button>
                <button appButton type="submit" [disabled]="actionBusy() === 'user-form'">
                  {{ actionBusy() === 'user-form' ? 'Saving…' : (editingUser() ? 'Save changes' : 'Create profile') }}
                </button>
              </div>
            </form>
          </section>
        </div>
      }
    }
  `,
})
export class AdminPage {
  private readonly api = inject(AdminApiService);
  private readonly records = inject(AdminRecordsApiService);
  private readonly savings = inject(SavingsApiService);
  private readonly auth = inject(AuthService);

  protected readonly loading = signal(true);
  protected readonly error = signal(false);
  protected readonly actionError = signal('');
  protected readonly actionBusy = signal<string | null>(null);
  protected readonly activeTab = signal<AdminTab>('users');
  protected readonly query = signal('');
  protected readonly users = signal<AdminUserRecord[]>([]);
  protected readonly groups = signal<AdminGroupRecord[]>([]);
  protected readonly goals = signal<SavingsGoalDto[]>([]);
  protected readonly contributions = signal<SavingsContributionDto[]>([]);
  protected readonly debts = signal<DebtDto[]>([]);
  protected readonly debtsError = signal(false);
  protected readonly rules = signal<RecurringRuleDto[]>([]);
  protected readonly rulesError = signal(false);
  protected readonly kycQueue = signal<AdminKycRequestRecord[]>([]);
  protected readonly expandedGroupId = signal<string | null>(null);
  protected readonly groupMembers = signal<GroupMemberRecord[]>([]);
  protected readonly groupMembersLoading = signal(false);
  protected readonly userEditorOpen = signal(false);
  protected readonly editingUser = signal<AdminUserRecord | null>(null);

  protected readonly activeUsers = computed(
    () => this.users().filter((user) => user.status === 'ACTIVE').length,
  );
  protected readonly activeHouseholdMembers = computed(
    () => this.groups().reduce((total, group) => total + group.memberCount, 0),
  );
  protected readonly openGoals = computed(
    () => this.goals().filter((goal) => goal.status === 'IN_PROGRESS').length,
  );
  protected readonly pendingContributions = computed(
    () => this.contributions().filter((item) => item.status === 'PENDING').length,
  );
  protected readonly openDebts = computed(
    () => this.debts().filter((debt) => debt.status !== 'SETTLED' && debt.status !== 'CANCELLED').length,
  );
  protected readonly overdueDebts = computed(
    () => this.debts().filter((debt) => debt.status === 'OVERDUE').length,
  );
  protected readonly activeRules = computed(() => this.rules().filter((rule) => rule.active).length);
  protected readonly filteredUsers = computed(() => {
    const query = this.query().trim().toLowerCase();
    return this.users().filter((user) =>
      `${this.fullName(user)} ${user.email} ${user.id} ${user.status} ${user.kycStatus}`
        .toLowerCase()
        .includes(query),
    );
  });
  protected readonly filteredGoals = computed(() => {
    const query = this.query().trim().toLowerCase();
    return this.goals().filter((goal) =>
      `${goal.name} ${goal.description ?? ''} ${goal.userId} ${goal.id} ${goal.status}`
        .toLowerCase()
        .includes(query),
    );
  });
  protected readonly filteredGroups = computed(() => {
    const query = this.query().trim().toLowerCase();
    return this.groups().filter((group) =>
      `${group.name} ${group.description ?? ''} ${group.id} ${this.ownerLabel(group.ownerId)}`
        .toLowerCase()
        .includes(query),
    );
  });
  protected readonly filteredContributions = computed(() => {
    const query = this.query().trim().toLowerCase();
    return this.contributions().filter((item) =>
      `${item.description ?? ''} ${item.id} ${item.goalId} ${item.status} ${this.goalName(item.goalId)}`
        .toLowerCase()
        .includes(query),
    );
  });

  constructor() {
    this.load();
  }

  protected load(): void {
    this.loading.set(true);
    this.error.set(false);
    this.loadDebts();
    this.loadRules();
    forkJoin({
      users: this.api.listUsers(),
      groups: this.api.listGroups(),
      goals: this.api.listGoals(),
      contributions: this.api.listContributions(),
      kyc: this.api.listPendingKyc(),
    }).subscribe({
      next: ({ users, groups, goals, contributions, kyc }) => {
        this.users.set(users);
        this.groups.set(groups);
        this.goals.set(goals.content);
        this.contributions.set(contributions.content);
        this.kycQueue.set(kyc);
        this.loading.set(false);
      },
      error: () => {
        this.error.set(true);
        this.loading.set(false);
      },
    });
  }

  /** Loaded apart from the rest, so a stopped service only affects its own tab. */
  protected loadDebts(): void {
    this.records.listDebts().subscribe({
      next: (debts) => {
        this.debts.set(debts);
        this.debtsError.set(false);
      },
      error: () => this.debtsError.set(true),
    });
  }

  protected loadRules(): void {
    this.records.listRules().subscribe({
      next: (rules) => {
        this.rules.set(rules);
        this.rulesError.set(false);
      },
      error: () => this.rulesError.set(true),
    });
  }

  protected selectTab(tab: AdminTab): void {
    this.activeTab.set(tab);
  }

  protected openCreateUser(): void {
    this.actionError.set('');
    this.editingUser.set(null);
    this.userEditorOpen.set(true);
  }

  protected openEditUser(user: AdminUserRecord): void {
    this.actionError.set('');
    this.editingUser.set(user);
    this.userEditorOpen.set(true);
  }

  protected closeUserEditor(): void {
    if (this.actionBusy() !== 'user-form') {
      this.userEditorOpen.set(false);
      this.editingUser.set(null);
    }
  }

  protected saveUser(
    firstName: string,
    lastName: string,
    email: string,
    phone: string,
    event: Event,
  ): void {
    event.preventDefault();
    const request = {
      firstName: firstName.trim(),
      lastName: lastName.trim(),
      phone: phone.trim() || null,
    };
    const existing = this.editingUser();

    this.actionBusy.set('user-form');
    this.actionError.set('');
    const request$ = existing
      ? this.api.updateUser(existing.id, request)
      : this.api.createUser({ ...request, email: email.trim() });
    request$.subscribe({
      next: (saved) => {
        this.users.update((items) =>
          existing
            ? items.map((user) => user.id === saved.id ? saved : user)
            : [...items, saved],
        );
        this.actionBusy.set(null);
        this.userEditorOpen.set(false);
        this.editingUser.set(null);
      },
      error: () => this.failAction(
        existing
          ? 'The profile could not be updated. Check the fields and try again.'
          : 'The profile could not be created. Check that this email is not already registered.',
      ),
    });
  }

  protected setUserStatus(user: AdminUserRecord, status: AdminUserStatus): void {
    if (status === 'CLOSED') {
      if (this.isCurrentAdmin(user)
        || !globalThis.confirm(`Close ${this.fullName(user)}'s account? Their profile and transaction history will be retained.`)) {
        return;
      }
    }

    this.actionBusy.set(user.id);
    this.actionError.set('');
    this.api.setUserStatus(user.id, status).subscribe({
      next: (updated) => {
        this.users.update((items) => items.map((item) => item.id === updated.id ? updated : item));
        this.actionBusy.set(null);
      },
      error: () => this.failAction(
        status === 'CLOSED'
          ? 'The account could not be closed. It may have a remaining wallet balance.'
          : 'The account could not be reactivated. Refresh and try again.',
      ),
    });
  }

  protected isCurrentAdmin(user: AdminUserRecord): boolean {
    return this.auth.user()?.id === user.id;
  }

  protected kycRequestForUser(userId: string): AdminKycRequestRecord | undefined {
    return this.kycQueue().find((request) => request.userId === userId);
  }

  protected reviewKyc(request: AdminKycRequestRecord, decision: AdminKycDecision): void {
    let reason: string | null = null;
    if (decision === 'REJECTED') {
      reason = globalThis.prompt('Add a reason for rejecting this verification:', '')?.trim() ?? null;
      if (!reason) {
        return;
      }
    }

    this.actionBusy.set(request.id);
    this.actionError.set('');
    this.api.reviewKyc(request.id, decision, reason).subscribe({
      next: () => {
        this.kycQueue.update((items) => items.filter((item) => item.id !== request.id));
        this.users.update((items) =>
          items.map((user) =>
            user.id === request.userId
              ? { ...user, kycStatus: decision === 'VALIDATED' ? 'VALIDATED' : 'REJECTED' }
              : user,
          ),
        );
        this.actionBusy.set(null);
      },
      error: () => this.failAction('The KYC decision could not be saved. Refresh and try again.'),
    });
  }

  protected editGroup(group: AdminGroupRecord): void {
    const name = globalThis.prompt('Household name:', group.name)?.trim();
    if (!name || name === group.name) {
      return;
    }

    this.actionBusy.set(group.id);
    this.actionError.set('');
    this.api.updateGroup(group, name).subscribe({
      next: (updated) => {
        this.groups.update((items) => items.map((item) => item.id === updated.id ? updated : item));
        this.actionBusy.set(null);
      },
      error: () => this.failAction('The household could not be renamed. Refresh and try again.'),
    });
  }

  protected toggleGroupMembers(groupId: string): void {
    if (this.expandedGroupId() === groupId) {
      this.expandedGroupId.set(null);
      this.groupMembers.set([]);
      return;
    }

    this.expandedGroupId.set(groupId);
    this.groupMembers.set([]);
    this.groupMembersLoading.set(true);
    this.api.listGroupMembers(groupId).subscribe({
      next: (members) => {
        this.groupMembers.set(members);
        this.groupMembersLoading.set(false);
      },
      error: () => {
        this.groupMembersLoading.set(false);
        this.actionError.set('Household members could not be loaded.');
      },
    });
  }

  protected addGroupMember(groupId: string, emailInput: HTMLInputElement, event: Event): void {
    event.preventDefault();
    const email = emailInput.value.trim();
    if (!email) {
      return;
    }

    this.actionBusy.set(groupId);
    this.actionError.set('');
    this.api.addGroupMember(groupId, email).subscribe({
      next: (member) => {
        this.groupMembers.update((members) => [...members, member]);
        this.groups.update((items) =>
          items.map((group) =>
            group.id === groupId ? { ...group, memberCount: group.memberCount + 1 } : group,
          ),
        );
        emailInput.value = '';
        this.actionBusy.set(null);
      },
      error: () => this.failAction('Member could not be added. Check that the email belongs to a registered user.'),
    });
  }

  protected removeGroupMember(groupId: string, member: GroupMemberRecord): void {
    if (member.role === 'OWNER'
      || !globalThis.confirm(`Remove ${member.firstName} ${member.lastName} from this household?`)) {
      return;
    }

    this.actionBusy.set(member.userId);
    this.actionError.set('');
    this.api.removeGroupMember(groupId, member.userId).subscribe({
      next: () => {
        this.groupMembers.update((members) => members.filter((item) => item.userId !== member.userId));
        this.groups.update((items) =>
          items.map((group) =>
            group.id === groupId ? { ...group, memberCount: Math.max(0, group.memberCount - 1) } : group,
          ),
        );
        this.actionBusy.set(null);
      },
      error: () => this.failAction('Member could not be removed. Refresh and try again.'),
    });
  }

  protected cancelGoal(goal: SavingsGoalDto): void {
    if (!globalThis.confirm(`Cancel "${goal.name}"? Completed contributions and history will be kept.`)) {
      return;
    }

    this.actionBusy.set(goal.id);
    this.actionError.set('');
    this.savings.cancelGoalAsAdmin(goal.id).subscribe({
      next: () => {
        this.goals.update((items) =>
          items.map((item) => item.id === goal.id ? { ...item, status: 'CANCELLED' } : item),
        );
        this.contributions.update((items) =>
          items.map((item) =>
            item.goalId === goal.id && item.status === 'PENDING'
              ? { ...item, status: 'CANCELLED' }
              : item,
          ),
        );
        this.actionBusy.set(null);
      },
      error: () => this.failAction('The goal could not be cancelled. Refresh and try again.'),
    });
  }

  private failAction(message: string): void {
    this.actionError.set(message);
    this.actionBusy.set(null);
  }

  protected setQuery(event: Event): void {
    this.query.set((event.target as HTMLInputElement).value);
  }

  protected fullName(user: AdminUserRecord): string {
    return `${user.firstName} ${user.lastName}`.trim();
  }

  protected ownerLabel(userId: string): string {
    return personLabel(this.users(), userId);
  }

  protected goalName(goalId: string): string {
    return this.goals().find((goal) => goal.id === goalId)?.name ?? 'Savings goal';
  }

  protected statusClass(status: string): string {
    switch (status.toUpperCase()) {
      case 'ACTIVE':
      case 'VALIDATED':
      case 'IN_PROGRESS':
      case 'COMPLETED':
      case 'REACHED':
        return 'status-good';
      case 'PENDING':
        return 'status-pending';
      case 'CLOSED':
      case 'REJECTED':
      case 'CANCELLED':
      case 'FAILED':
        return 'status-bad';
      default:
        return 'status-neutral';
    }
  }
}
