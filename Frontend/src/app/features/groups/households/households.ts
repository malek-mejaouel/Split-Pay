import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';

import { GroupApiService } from '@app/core/api/group-api.service';
import { ToastService } from '@app/core/services/toast.service';
import type { GroupAccent, GroupSummary } from '@app/models';
import { AppButtonComponent } from '@app/shared/components/button/button';
import { AppCardComponent } from '@app/shared/components/card/card';
import { AppEmptyStateComponent } from '@app/shared/components/empty-state/empty-state';
import { AppErrorStateComponent } from '@app/shared/components/error-state/error-state';
import { IconComponent } from '@app/shared/components/icon/icon';
import { AppPageHeaderComponent } from '@app/shared/components/page-header/page-header';
import { AppSkeletonComponent } from '@app/shared/components/skeleton/skeleton';
import { HouseholdJoinRequestsComponent } from './household-join-requests';

interface HouseholdTileView {
  id: string;
  emoji: string;
  name: string;
  members: string;
  accent: GroupAccent;
}

/**
 * Households list ("Households" of the Figma export).
 *
 * The three hardcoded tiles of the React reference are now driven by
 * `GroupApiService.list()`, so each card links to its real `GroupSummary.id`.
 */
@Component({
  selector: 'app-households-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    ReactiveFormsModule,
    RouterLink,
    IconComponent,
    AppButtonComponent,
    AppCardComponent,
    AppPageHeaderComponent,
    AppSkeletonComponent,
    AppEmptyStateComponent,
    AppErrorStateComponent,
    HouseholdJoinRequestsComponent,
  ],
  template: `
    <app-page-header
      eyebrow="SHARED SPACES"
      title="Your households"
      subtitle="Every home, trip, and friend group in one place."
    >
      <button appButton icon="plus" (click)="openCreate()">New household</button>
    </app-page-header>

    @if (loading()) {
      <app-skeleton />
    } @else if (error()) {
      <app-error-state
        title="Couldn’t load your households"
        message="Your balance is safe. Try again."
        (retried)="load()"
      />
    } @else if (tiles().length === 0) {
      <app-empty-state
        emoji="🏡"
        title="No households yet"
        message="Create your first shared space to start splitting."
      />
    } @else {
      <div class="household-grid">
        @for (tile of tiles(); track tile.id) {
          <section
            appCard
            [class]="'household-tile accent-' + tile.accent"
            [routerLink]="['/households', tile.id]"
          >
            <div class="tile-art">
              <span>{{ tile.emoji }}</span>
              <button type="button"><app-icon name="more" /></button>
            </div>
            <h2>{{ tile.name }}</h2>
            <p>{{ tile.members }}</p>
            <div class="tile-balance"><span>Open household</span><app-icon name="chevron" /></div>
          </section>
        }

        <button appCard class="create-house" type="button" (click)="openCreate()">
          <span class="create-icon"><app-icon name="plus" /></span>
          <h2>Create a new household</h2>
          <p>Split rent, trips, or Tuesday tacos.</p>
          <span class="button button-secondary">Get started</span>
        </button>
      </div>
    }

    <app-household-join-requests (approved)="load()" />

    @if (createOpen()) {
      <div class="modal-backdrop" (click)="closeCreate()">
        <section class="modal" role="dialog" aria-modal="true" aria-labelledby="create-household-title"
                 (click)="$event.stopPropagation()">
          <div class="modal-head">
            <div>
              <span>SHARED SPACE</span>
              <h2 id="create-household-title">Create a household</h2>
            </div>
            <button type="button" aria-label="Close" (click)="closeCreate()">
              <app-icon name="close" />
            </button>
          </div>
          <form class="expense-form household-form" [formGroup]="createForm" (ngSubmit)="create()">
            <label>
              Household name
              <div class="input-wrap"><input formControlName="name" placeholder="Maple House" /></div>
            </label>
            <label>
              Description <span class="optional-label">(optional)</span>
              <div class="input-wrap"><input formControlName="description" placeholder="Shared apartment" /></div>
            </label>
            <button appButton type="submit" [disabled]="creating() || createForm.invalid">
              {{ creating() ? 'Creating…' : 'Create household' }}
            </button>
          </form>
        </section>
      </div>
    }
  `,
})
export class HouseholdsPage {
  private readonly groupApi = inject(GroupApiService);
  private readonly router = inject(Router);
  private readonly toast = inject(ToastService);

  protected readonly loading = signal(true);
  protected readonly error = signal(false);
  protected readonly createOpen = signal(false);
  protected readonly creating = signal(false);
  private readonly groups = signal<GroupSummary[]>([]);
  protected readonly createForm = inject(FormBuilder).nonNullable.group({
    name: ['', [Validators.required, Validators.maxLength(150)]],
    description: ['', Validators.maxLength(500)],
  });

  protected readonly tiles = computed<HouseholdTileView[]>(() =>
    this.groups().map((group) => ({
      id: group.id,
      emoji: group.emoji,
      name: group.name,
      members: `${group.memberCount} members`,
      accent: group.accent,
    })),
  );

  constructor() {
    this.load();
  }

  protected openCreate(): void {
    this.createForm.reset({ name: '', description: '' });
    this.createOpen.set(true);
  }

  protected closeCreate(): void {
    if (!this.creating()) {
      this.createOpen.set(false);
    }
  }

  protected create(): void {
    if (this.createForm.invalid || this.creating()) {
      this.createForm.markAllAsTouched();
      return;
    }
    this.creating.set(true);
    const value = this.createForm.getRawValue();
    this.groupApi.create({
      name: value.name.trim(),
      description: value.description.trim() || null,
    }).subscribe({
      next: (group) => {
        this.creating.set(false);
        this.createOpen.set(false);
        this.toast.success('Household created');
        void this.router.navigate(['/households', group.id]);
      },
      error: () => this.creating.set(false),
    });
  }

  protected load(): void {
    this.loading.set(true);
    this.error.set(false);
    this.groupApi.list().subscribe({
      next: (groups) => {
        this.groups.set(groups);
        this.loading.set(false);
      },
      error: () => {
        this.error.set(true);
        this.loading.set(false);
      },
    });
  }

}
