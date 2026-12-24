import { ChangeDetectionStrategy, Component, effect, inject, input, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { forkJoin } from 'rxjs';

import { GroupApiService } from '@app/core/api/group-api.service';
import { AuthService } from '@app/core/services/auth.service';
import { ToastService } from '@app/core/services/toast.service';
import { GroupExpensesComponent } from '@app/features/expenses/group-expenses/group-expenses';
import type { Group, GroupMember } from '@app/models';
import { AppAvatarComponent } from '@app/shared/components/avatar/avatar';
import { AppButtonComponent } from '@app/shared/components/button/button';
import { AppCardComponent } from '@app/shared/components/card/card';
import { AppErrorStateComponent } from '@app/shared/components/error-state/error-state';
import { AppPageHeaderComponent } from '@app/shared/components/page-header/page-header';
import { AppSkeletonComponent } from '@app/shared/components/skeleton/skeleton';

@Component({
  selector: 'app-group-management-detail',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    ReactiveFormsModule,
    RouterLink,
    DatePipe,
    AppButtonComponent,
    AppCardComponent,
    AppAvatarComponent,
    AppPageHeaderComponent,
    AppSkeletonComponent,
    AppErrorStateComponent,
    GroupExpensesComponent,
  ],
  template: `
    @if (loading()) {
      <app-skeleton />
    } @else if (error()) {
      <app-error-state
        title="Couldn’t load this household"
        message="Check your membership and try again."
        (retried)="load(id())"
      />
    } @else if (group(); as household) {
      <app-page-header
        eyebrow="HOUSEHOLD"
        [title]="household.name"
        [subtitle]="household.address || 'Manage this shared space and its members.'"
      >
        <a class="button button-secondary" routerLink="/households">All households</a>
      </app-page-header>

      <div class="group-management-grid">
        <section appCard class="group-overview-card">
          <span class="group-overview-icon">🏠</span>
          <div>
            <span class="eyebrow">SHARED SPACE</span>
            <h2>{{ household.name }}</h2>
            <p>{{ members().length }} active {{ members().length === 1 ? 'member' : 'members' }}</p>
          </div>
          <div class="group-created">
            <small>CREATED</small>
            <strong>{{ household.since ? (household.since | date: 'mediumDate') : 'Recently' }}</strong>
          </div>
        </section>

        <section appCard class="group-members-card">
          <div class="group-members-heading">
            <div>
              <span class="eyebrow">YOUR HOUSEHOLD</span>
              <h2>Members</h2>
            </div>
            <span class="member-count">{{ members().length }}</span>
          </div>

          @if (owner()) {
            <form class="add-member-form" [formGroup]="memberForm" (ngSubmit)="addMember()">
              <label for="member-email">Invite a registered SplitPay user</label>
              <div class="add-member-controls">
                <input
                  id="member-email"
                  type="email"
                  formControlName="email"
                  placeholder="friend@example.com"
                  autocomplete="email"
                />
                <button appButton icon="plus" type="submit" [disabled]="adding() || memberForm.invalid">
                  {{ adding() ? 'Adding…' : 'Add member' }}
                </button>
              </div>
              <small>They must already have a SplitPay account.</small>
            </form>
          }

          <div class="group-member-list">
            @for (member of members(); track member.userId) {
              <div class="group-member-row">
                <app-avatar [initials]="member.initials" [color]="member.avatarColor" />
                <div class="group-member-info">
                  <strong>{{ member.fullName }}{{ member.you ? ' (you)' : '' }}</strong>
                  <span>{{ member.role === 'OWNER' ? 'Owner' : 'Member' }}</span>
                </div>
                @if (canRemove(member)) {
                  <button
                    class="member-remove"
                    type="button"
                    [attr.aria-label]="member.you ? 'Leave household' : 'Remove ' + member.fullName"
                    (click)="removeMember(member)"
                  >
                    {{ member.you ? 'Leave' : 'Remove' }}
                  </button>
                }
              </div>
            } @empty {
              <p class="group-members-empty">No active members were returned.</p>
            }
          </div>
        </section>
      </div>

      <app-group-expenses [groupId]="household.id" [members]="members()" />
    }
  `,
})
export class GroupManagementDetailPage {
  readonly id = input.required<string>();

  private readonly groupApi = inject(GroupApiService);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly toast = inject(ToastService);
  protected readonly loading = signal(true);
  protected readonly error = signal(false);
  protected readonly adding = signal(false);
  protected readonly group = signal<Group | null>(null);
  protected readonly members = signal<GroupMember[]>([]);
  protected readonly memberForm = inject(FormBuilder).nonNullable.group({
    email: ['', [Validators.required, Validators.email]],
  });

  protected readonly owner = () => this.group()?.ownerId === this.auth.user()?.id;

  constructor() {
    effect(() => this.load(this.id()));
  }

  protected load(id: string): void {
    this.loading.set(true);
    this.error.set(false);
    forkJoin({
      group: this.groupApi.get(id),
      members: this.groupApi.members(id),
    }).subscribe({
      next: ({ group, members }) => {
        this.group.set(group);
        this.members.set(members);
        this.loading.set(false);
      },
      error: () => {
        this.error.set(true);
        this.loading.set(false);
      },
    });
  }

  protected canRemove(member: GroupMember): boolean {
    if (member.role === 'OWNER') {
      return false;
    }
    return this.owner() || member.you;
  }

  protected addMember(): void {
    if (this.memberForm.invalid || this.adding()) {
      this.memberForm.markAllAsTouched();
      return;
    }
    this.adding.set(true);
    this.groupApi.addMember(this.id(), this.memberForm.controls.email.value.trim()).subscribe({
      next: () => {
        this.memberForm.reset({ email: '' });
        this.adding.set(false);
        this.toast.success('Member added to household');
        this.load(this.id());
      },
      error: () => this.adding.set(false),
    });
  }

  protected removeMember(member: GroupMember): void {
    const action = member.you ? 'leave this household' : `remove ${member.fullName}`;
    if (!globalThis.confirm(`Are you sure you want to ${action}?`)) {
      return;
    }
    this.groupApi.removeMember(this.id(), member.userId).subscribe({
      next: () => {
        this.toast.success(member.you ? 'You left the household' : 'Member removed');
        if (member.you) {
          void this.router.navigate(['/households']);
        } else {
          this.load(this.id());
        }
      },
    });
  }
}
