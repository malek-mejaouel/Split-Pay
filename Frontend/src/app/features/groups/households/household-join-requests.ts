import { ChangeDetectionStrategy, Component, inject, output, signal } from '@angular/core';
import type { Observable } from 'rxjs';

import { JoinRequestApiService } from '@app/core/api/join-request-api.service';
import { ToastService } from '@app/core/services/toast.service';
import { TokenStorageService } from '@app/core/services/token-storage.service';
import type { DiscoverableGroup, JoinRequest } from '@app/models/join-request.model';
import { AppButtonComponent } from '@app/shared/components/button/button';
import { AppCardComponent } from '@app/shared/components/card/card';
import { AppTagComponent } from '@app/shared/components/tag/tag';

/**
 * Join requests of the households page: the ones the owner must answer, and the
 * households the user can ask to join. Loads its own data, so a failure here never
 * hides the user's own households. Errors are shown by the error interceptor.
 */
@Component({
  selector: 'app-household-join-requests',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AppButtonComponent, AppCardComponent, AppTagComponent],
  template: `
    @if (toReview().length > 0) {
      <section appCard class="panel">
        <h2>Join requests</h2>
        <p>These people want to join a household you own.</p>
        @for (request of toReview(); track request.groupId + request.userId) {
          <div class="row">
            <div>
              <strong>{{ request.firstName }} {{ request.lastName }}</strong>
              <small>{{ request.email }} · wants to join {{ request.groupName }}</small>
            </div>
            <button appButton variant="ghost" type="button" [disabled]="busy()" (click)="decline(request)">
              Decline
            </button>
            <button appButton type="button" [disabled]="busy()" (click)="approve(request)">Approve</button>
          </div>
        }
      </section>
    }

    @if (others().length > 0) {
      <section appCard class="panel">
        <h2>Other households</h2>
        <p>Ask to join one. You’ll see what’s inside once its owner approves.</p>
        @for (household of others(); track household.id) {
          <div class="row">
            <div><strong>{{ household.name }}</strong></div>
            @if (household.requested) {
              <span appTag tone="amber">Waiting for approval</span>
              <button appButton variant="ghost" type="button" [disabled]="busy()" (click)="withdraw(household)">
                Cancel request
              </button>
            } @else {
              <button appButton variant="secondary" type="button" [disabled]="busy()" (click)="ask(household)">
                Ask to join
              </button>
            }
          </div>
        }
      </section>
    }
  `,
  styles: `
    .panel {
      margin-top: 18px;
      padding: 20px;
    }
    h2 {
      margin: 0;
      font-size: 16px;
    }
    p {
      margin: 4px 0 10px;
      color: var(--muted);
      font-size: 10px;
    }
    .row {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 10px;
      padding: 10px 0;
      border-top: 1px solid var(--line);
    }
    .row > div {
      flex: 1 1 160px;
      min-width: 0;
    }
    strong {
      display: block;
      font-size: 12px;
    }
    small {
      color: var(--muted);
      font-size: 9px;
    }
  `,
})
export class HouseholdJoinRequestsComponent {
  /** Somebody was approved: the member counts of the page changed. */
  readonly approved = output<void>();

  private readonly api = inject(JoinRequestApiService);
  private readonly storage = inject(TokenStorageService);
  private readonly toast = inject(ToastService);

  protected readonly busy = signal(false);
  protected readonly toReview = signal<JoinRequest[]>([]);
  protected readonly others = signal<DiscoverableGroup[]>([]);

  constructor() {
    this.load();
  }

  protected ask(household: DiscoverableGroup): void {
    this.run(this.api.request(household.id), `Request sent to ${household.name}.`);
  }

  protected withdraw(household: DiscoverableGroup): void {
    const userId = this.storage.user()?.id;
    if (userId) {
      this.run(this.api.remove(household.id, userId), 'Request cancelled.');
    }
  }

  protected approve(request: JoinRequest): void {
    this.run(
      this.api.approve(request.groupId, request.userId),
      `${request.firstName} joined ${request.groupName}.`,
      () => this.approved.emit(),
    );
  }

  protected decline(request: JoinRequest): void {
    this.run(this.api.remove(request.groupId, request.userId), 'Request declined.');
  }

  /** Reloads after an error too: the request may have been answered meanwhile. */
  private run(action: Observable<unknown>, message: string, done?: () => void): void {
    this.busy.set(true);
    action.subscribe({
      next: () => {
        this.busy.set(false);
        this.toast.success(message);
        this.load();
        done?.();
      },
      error: () => {
        this.busy.set(false);
        this.load();
      },
    });
  }

  private load(): void {
    this.api.toReview().subscribe({
      next: (requests) => this.toReview.set(requests),
      error: () => this.toReview.set([]),
    });
    this.api.discover().subscribe({
      next: (households) => this.others.set(households),
      error: () => this.others.set([]),
    });
  }
}
