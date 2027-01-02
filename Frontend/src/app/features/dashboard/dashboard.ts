import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  inject,
  signal,
  untracked,
} from '@angular/core';
import { RouterLink } from '@angular/router';
import { forkJoin, of, switchMap } from 'rxjs';

import { DashboardApiService } from '@app/core/api/dashboard-api.service';
import { ExpenseApiService } from '@app/core/api/expense-api.service';
import { GroupApiService } from '@app/core/api/group-api.service';
import { WalletApiService } from '@app/core/api/wallet-api.service';
import { ClockService } from '@app/core/services/clock.service';
import { AuthService } from '@app/core/services/auth.service';
import { UiModalService } from '@app/core/services/ui-modal.service';
import type { DashboardData, Expense, GroupMember, WalletSummary } from '@app/models';
import { AppActivityItemComponent } from '@app/shared/components/activity-item/activity-item';
import { AppAvatarStackComponent } from '@app/shared/components/avatar-stack/avatar-stack';
import { AppButtonComponent } from '@app/shared/components/button/button';
import { AppCardComponent } from '@app/shared/components/card/card';
import { AppErrorStateComponent } from '@app/shared/components/error-state/error-state';
import { IconComponent } from '@app/shared/components/icon/icon';
import { AppPageHeaderComponent } from '@app/shared/components/page-header/page-header';
import { AppProgressRingComponent } from '@app/shared/components/progress-ring/progress-ring';
import { AppSkeletonComponent } from '@app/shared/components/skeleton/skeleton';
import { AppTagComponent } from '@app/shared/components/tag/tag';
import {
  dueLabel,
  longDayLabelUpper,
  monthYear,
  relativeTime,
} from '@app/shared/utils/date-format';
import { categoryOption, money as expenseMoney } from '@app/shared/utils/expense-format';

interface ActivityView {
  id: string;
  emoji: string;
  title: string;
  text: string;
  amount: string;
  tone: 'positive' | 'negative' | 'neutral';
  time: string;
}

interface RecurringView {
  id: string;
  emoji: string;
  title: string;
  due: string;
  amount: string;
}

interface GoalView {
  name: string;
  percent: number;
  saved: string;
  target: string;
  remaining: string;
  date: string;
}

/**
 * Signed-in home page ("Dashboard" of the Figma export).
 *
 * "Recent activity" shows the real expenses of the user's households
 * (expense-service). The other cards come from the aggregated `DashboardData`
 * payload, still mocked while `useMockData` is on,
 * except the wallet balance, which is always real.
 */
@Component({
  selector: 'app-dashboard-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    RouterLink,
    IconComponent,
    AppButtonComponent,
    AppCardComponent,
    AppTagComponent,
    AppProgressRingComponent,
    AppAvatarStackComponent,
    AppPageHeaderComponent,
    AppActivityItemComponent,
    AppSkeletonComponent,
    AppErrorStateComponent,
  ],
  template: `
    @if (loading()) {
      <app-skeleton />
    } @else if (error()) {
      <app-error-state
        title="Couldn’t load your overview"
        message="Your balance is safe. Try again."
        (retried)="load()"
      />
    } @else {
      @if (dashboard(); as d) {
        <app-page-header
          [eyebrow]="eyebrow()"
          [title]="'Hey ' + greetingName(d.user.firstName) + ', good morning'"
          subtitle="Your money and your people, all caught up."
        >
          <button appButton variant="secondary" icon="send" (click)="modals.openSettle()">
            Settle up
          </button>
          <button appButton icon="plus" (click)="modals.openExpense()">Add expense</button>
        </app-page-header>

        <div class="dashboard-grid">
          <section appCard class="balance-card">
            <div class="balance-top">
              <span>Wallet balance</span>
              <button type="button"><app-icon name="more" /></button>
            </div>
            <div class="balance-number">
              @if (wallet(); as w) {
                {{ balance().whole }}<span>.{{ balance().cents }} {{ w.currency }}</span>
              } @else {
                —
              }
            </div>
            <div class="balance-change">
              @if (wallet(); as w) {
                <app-icon [name]="w.monthlyDelta < 0 ? 'arrowDown' : 'arrowUp'" [size]="14" />
                {{ walletMoney(w.monthlyDelta) }}
                <span>this month</span>
              } @else {
                <span>{{ walletFailed() ? 'Wallet unavailable' : 'Loading…' }}</span>
              }
            </div>
            <div class="balance-actions">
              <button type="button" (click)="modals.openExpense()">
                <span><app-icon name="plus" /></span>
                Add
              </button>
              <button type="button" (click)="modals.openSettle()">
                <span><app-icon name="send" /></span>
                Send
              </button>
              <button type="button" routerLink="/wallet">
                <span><app-icon name="arrowDown" /></span>
                Top up
              </button>
            </div>
            <div class="orb orb-one"></div>
            <div class="orb orb-two"></div>
          </section>

          <section appCard class="split-summary">
            <div class="card-heading">
              <div>
                <span>Split summary</span>
                <h2>All households</h2>
              </div>
              <button type="button" routerLink="/households">View all</button>
            </div>
            <div class="summary-block owed">
              <span class="summary-icon"><app-icon name="arrowDown" /></span>
              <div>
                <small>YOU ARE OWED</small>
                <strong>{{ money(d.split.owedAmount) }}</strong>
                <span>from {{ d.split.owedFromCount }} friends</span>
              </div>
              <app-avatar-stack [count]="d.split.owedFromCount" />
            </div>
            <div class="summary-divider"></div>
            <div class="summary-block owe">
              <span class="summary-icon"><app-icon name="arrowUp" /></span>
              <div>
                <small>YOU OWE</small>
                <strong>{{ money(d.split.oweAmount) }}</strong>
                <span>to {{ d.split.oweToNames.join(' & ') }}</span>
              </div>
              <app-avatar-stack [count]="d.split.oweToNames.length" />
            </div>
            <div class="net-pill">
              You’re up <strong>{{ money(netBalance()) }}</strong> overall <span>Nice!</span>
            </div>
          </section>

          <section appCard class="activity-card">
            <div class="card-heading">
              <div>
                <span>WHAT’S HAPPENING</span>
                <h2>Recent activity</h2>
              </div>
              <button type="button" routerLink="/expenses">See all</button>
            </div>
            <div class="activity-list">
              @for (item of activity(); track item.id) {
                <app-activity-item
                  [emoji]="item.emoji"
                  [title]="item.title"
                  [text]="item.text"
                  [amount]="item.amount"
                  [tone]="item.tone"
                  [time]="item.time"
                />
              } @empty {
                <p class="group-members-empty">
                  @switch (activityState()) {
                    @case ('loading') { Loading your expenses… }
                    @case ('failed') { Couldn’t load your expenses. }
                    @default { No expenses yet. Add the first one. }
                  }
                </p>
              }
            </div>
          </section>

          <section
            appCard
            class="house-card"
            [routerLink]="['/households', d.primaryGroup.id]"
          >
            <div class="house-art">
              <span>{{ d.primaryGroup.emoji }}</span>
              <div class="window one"></div>
              <div class="window two"></div>
            </div>
            <span appTag tone="violet">PRIMARY HOME</span>
            <h2>{{ d.primaryGroup.name }}</h2>
            <p>{{ d.primaryGroup.memberCount }} roommates</p>
            <div class="house-footer">
              <app-avatar-stack [count]="d.primaryGroup.memberCount" />
              <span>
                {{ netLabel(d.primaryGroup.yourNetBalance) }}
                <strong>{{ absMoney(d.primaryGroup.yourNetBalance) }}</strong>
              </span>
              <app-icon name="chevron" />
            </div>
          </section>

          <section appCard class="savings-card">
            @if (goal(); as g) {
              <div class="card-heading">
                <div>
                  <span>AUTOSAVE</span>
                  <h2>{{ g.name }}</h2>
                </div>
                <button type="button"><app-icon name="more" /></button>
              </div>
              <div class="saving-content">
                <app-progress-ring [value]="g.percent" label="funded" />
                <div>
                  <small>YOU’VE SAVED</small>
                  <strong>{{ g.saved }}<span> / {{ g.target }}</span></strong>
                  <p>{{ g.remaining }} to go · {{ g.date }}</p>
                  <button appButton variant="secondary" icon="plus" routerLink="/savings">
                    Boost goal
                  </button>
                </div>
              </div>
            }
          </section>

          <section appCard class="upcoming-card">
            <div class="card-heading">
              <div>
                <span>COMING UP</span>
                <h2>Recurring</h2>
              </div>
              <button type="button" routerLink="/recurring">Manage</button>
            </div>
            @for (item of upcoming(); track item.id) {
              <div class="due-row">
                <span class="category-icon">{{ item.emoji }}</span>
                <div>
                  <strong>{{ item.title }}</strong>
                  <span>{{ item.due }}</span>
                </div>
                <b>{{ item.amount }}</b>
              </div>
            }
          </section>
        </div>
      }
    }
  `,
})
export class DashboardPage {
  private readonly dashboardApi = inject(DashboardApiService);
  private readonly expenseApi = inject(ExpenseApiService);
  private readonly groupApi = inject(GroupApiService);
  private readonly walletApi = inject(WalletApiService);
  private readonly clock = inject(ClockService);
  private readonly auth = inject(AuthService);
  protected readonly modals = inject(UiModalService);

  /** Frozen demo "now" (or the real clock when the mock layer is off). */
  protected readonly now = this.clock.now();

  protected readonly loading = signal(true);
  protected readonly error = signal(false);
  protected readonly dashboard = signal<DashboardData | null>(null);
  /** Real balance, even while the other cards are mocked. */
  protected readonly wallet = signal<WalletSummary | null>(null);
  protected readonly walletFailed = signal(false);
  protected readonly walletMoney = expenseMoney;

  /** Header date is always the real system date, even while mock data is enabled. */
  protected readonly eyebrow = computed(() => longDayLabelUpper(new Date()));

  protected readonly balance = computed(() => {
    const [whole, cents] = (this.wallet()?.balance ?? 0)
      .toLocaleString('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 3 })
      .split('.');
    return { whole, cents };
  });

  protected readonly netBalance = computed(() => {
    const d = this.dashboard();
    return d ? d.split.owedAmount - d.split.oweAmount : 0;
  });

  protected readonly activity = signal<ActivityView[]>([]);
  protected readonly activityState = signal<'loading' | 'failed' | 'ready'>('loading');

  protected readonly goal = computed<GoalView | null>(() => {
    const goal = this.dashboard()?.primaryGoal;
    if (!goal) {
      return null;
    }
    const saved = Math.round(goal.savedAmount);
    const remaining = Math.max(0, Math.round(goal.targetAmount - goal.savedAmount));
    return {
      name: goal.name,
      percent: goal.targetAmount > 0 ? Math.round((goal.savedAmount / goal.targetAmount) * 100) : 0,
      saved: this.money(saved, 0),
      target: this.money(Math.round(goal.targetAmount), 0),
      remaining: this.money(remaining, 0),
      date: monthYear(goal.targetDate),
    };
  });

  protected readonly upcoming = computed<RecurringView[]>(() => {
    const d = this.dashboard();
    if (!d) {
      return [];
    }
    const now = this.now;
    return d.upcomingRecurring.map((item) => ({
      id: item.id,
      emoji: item.emoji,
      title: item.title,
      due: item.nextDueDate ? dueLabel(item.nextDueDate, now) : 'Paused',
      amount: this.money(Math.round(item.amount), 0),
    }));
  });

  constructor() {
    this.load();

    // Reloads after every save in the expense overlay.
    effect((onCleanup) => {
      this.modals.expensesVersion();
      // untracked: the HTTP interceptors read the session signals.
      const request = untracked(() => this.loadActivity());
      // An expense paid from the wallet is charged a moment after it is saved.
      const timer = setTimeout(() => this.loadWallet(), 1500);
      onCleanup(() => {
        request.unsubscribe();
        clearTimeout(timer);
      });
    });
  }

  /** Latest expenses across the user's households. */
  private loadActivity() {
    return this.groupApi
      .list()
      .pipe(
        switchMap((groups) =>
          groups.length === 0
            ? of([])
            : forkJoin(
                groups.map((group) =>
                  forkJoin({
                    group: of(group.name),
                    expenses: this.expenseApi.listByGroup(group.id),
                    members: this.groupApi.members(group.id),
                  }),
                ),
              ),
        ),
      )
      .subscribe({
        next: (households) => {
          this.activity.set(
            households
              .flatMap(({ group, expenses, members }) =>
                expenses.map((expense) => ({ expense, group, members })),
              )
              .sort((a, b) => b.expense.createdAt.localeCompare(a.expense.createdAt))
              .slice(0, 5)
              .map(({ expense, group, members }) => this.toActivity(expense, group, members)),
          );
          this.activityState.set('ready');
        },
        error: () => {
          this.activity.set([]);
          this.activityState.set('failed');
        },
      });
  }

  /** Amount shown: what the others owe you when you paid, else your own share. */
  private toActivity(expense: Expense, group: string, members: GroupMember[]): ActivityView {
    const payer = members.find((member) => member.userId === expense.payerId);
    const myShare =
      expense.shares.find((share) => members.some((m) => m.you && m.userId === share.memberId))
        ?.amountDue ?? 0;
    const net = payer?.you ? expense.amount - myShare : -myShare;
    const split = expense.shares.length > 0;
    const sign = net < 0 ? '\u2212' : '+';
    return {
      id: `${expense.id}`,
      emoji: categoryOption(expense.category).emoji,
      title: expense.title,
      text: `${payer?.you ? 'You' : (payer?.fullName ?? 'Former member')} paid · ${group}`,
      amount: split && net !== 0 ? `${sign}${expenseMoney(Math.abs(net))}` : expenseMoney(expense.amount),
      tone: !split || net === 0 ? 'neutral' : net > 0 ? 'positive' : 'negative',
      time: relativeTime(expense.createdAt, new Date()),
    };
  }

  private loadWallet(): void {
    this.walletApi.summary().subscribe({
      next: (value) => {
        this.wallet.set(value);
        this.walletFailed.set(false);
      },
      error: () => this.walletFailed.set(true),
    });
  }

  protected load(): void {
    this.loadWallet();
    this.loading.set(true);
    this.error.set(false);
    this.dashboardApi.get().subscribe({
      next: (data) => {
        this.dashboard.set(data);
        this.loading.set(false);
      },
      error: () => {
        this.error.set(true);
        this.loading.set(false);
      },
    });
  }

  protected greetingName(fallback: string): string {
    return this.auth.user()?.firstName || fallback;
  }

  protected money(value: number, decimals = 2): string {
    return `$${value.toLocaleString('en-US', {
      minimumFractionDigits: decimals,
      maximumFractionDigits: decimals,
    })}`;
  }

  protected absMoney(value: number): string {
    return this.money(Math.abs(value));
  }

  protected netLabel(net: number): string {
    if (net > 0) {
      return 'You’re owed';
    }
    if (net < 0) {
      return 'You owe';
    }
    return 'All settled';
  }
}
