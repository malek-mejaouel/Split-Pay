import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  computed,
  effect,
  inject,
  signal,
  untracked,
} from '@angular/core';
import { type Subscription } from 'rxjs';

import { WalletApiService } from '@app/core/api/wallet-api.service';
import { NotificationService } from '@app/core/services/notification.service';
import { ToastService } from '@app/core/services/toast.service';
import { UiModalService } from '@app/core/services/ui-modal.service';
import type {
  TransactionDirection,
  TransactionType,
  WalletSummary,
  WalletTransaction,
} from '@app/models';
import {
  AppActivityItemComponent,
  type ActivityTone,
} from '@app/shared/components/activity-item/activity-item';
import { AppButtonComponent } from '@app/shared/components/button/button';
import { AppCardComponent } from '@app/shared/components/card/card';
import { AppEmptyStateComponent } from '@app/shared/components/empty-state/empty-state';
import { AppErrorStateComponent } from '@app/shared/components/error-state/error-state';
import { IconComponent } from '@app/shared/components/icon/icon';
import { AppPageHeaderComponent } from '@app/shared/components/page-header/page-header';
import { AppSkeletonComponent } from '@app/shared/components/skeleton/skeleton';
import { AppTabsComponent, type TabItem } from '@app/shared/components/tabs/tabs';
import { relativeTime } from '@app/shared/utils/date-format';
import { money } from '@app/shared/utils/expense-format';
import { type WalletMove, WalletMoveModalComponent } from './wallet-move-modal';

type DirectionTab = 'all' | TransactionDirection;
type SourceFilter = 'all' | TransactionType;

const SOURCES: Record<TransactionType, { emoji: string; label: string }> = {
  TOP_UP: { emoji: '🏦', label: 'Top up' },
  TRANSFER: { emoji: '💸', label: 'Transfer' },
  REPAYMENT: { emoji: '🤝', label: 'Debt' },
  SAVINGS: { emoji: '🎯', label: 'Savings goal' },
  EXPENSE: { emoji: '🧾', label: 'Expense' },
  RECURRING: { emoji: '🔁', label: 'Recurring bill' },
  REFUND: { emoji: '↩️', label: 'Refund' },
};

const PAGE_SIZE = 20;
/** Expenses and debts reach the wallet through an event, a moment after they are saved. */
const EVENT_DELAY_MS = 1500;

/**
 * Wallet: balance, totals of the month and the activity fed by top-ups, transfers,
 * debt repayments, savings contributions, expenses and recurring bills.
 */
@Component({
  selector: 'app-wallet-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    AppPageHeaderComponent,
    AppCardComponent,
    AppButtonComponent,
    IconComponent,
    AppTabsComponent,
    AppActivityItemComponent,
    AppSkeletonComponent,
    AppErrorStateComponent,
    AppEmptyStateComponent,
    WalletMoveModalComponent,
  ],
  template: `
    <app-page-header
      eyebrow="MONEY, READY WHEN YOU ARE"
      title="Your wallet"
      subtitle="Top up, transfer, and settle in seconds."
    >
      <button appButton icon="plus" [disabled]="summary() === null" (click)="move.set('topUp')">
        Top up wallet
      </button>
    </app-page-header>

    @if (summary(); as s) {
      <div class="wallet-grid">
        <section appCard class="wallet-hero">
          <span>AVAILABLE BALANCE</span>
          <div class="balance-number">{{ balance().whole }}<span>.{{ balance().cents }} {{ s.currency }}</span></div>
          <p>SplitPay wallet</p>
          <div>
            <button appButton variant="secondary" icon="arrowDown" (click)="move.set('topUp')">
              Top up
            </button>
            <button appButton variant="secondary" icon="send" (click)="move.set('transfer')">
              Transfer
            </button>
            <button appButton variant="secondary" icon="check" (click)="modals.openSettle()">
              Pay a debt
            </button>
          </div>
          <div class="wallet-wave"></div>
        </section>

        <section appCard class="wallet-stat">
          <span class="stat-icon green">
            <app-icon name="arrowDown" />
          </span>
          <div>
            <span>Money in this month</span>
            <strong>{{ money(s.moneyIn) }}</strong>
            <small>{{ monthNote(s.monthlyDelta) }}</small>
          </div>
        </section>

        <section appCard class="wallet-stat">
          <span class="stat-icon coral">
            <app-icon name="arrowUp" />
          </span>
          <div>
            <span>Money out this month</span>
            <strong>{{ money(s.moneyOut) }}</strong>
            <small>{{ s.transactionCount }} {{ s.transactionCount === 1 ? 'transaction' : 'transactions' }} in total</small>
          </div>
        </section>

        <section appCard class="transactions">
          <div class="card-heading">
            <div>
              <span>WALLET ACTIVITY</span>
              <h2>Transactions</h2>
            </div>
            <label class="wallet-filter">
              <app-icon name="filter" />
              <select aria-label="Filter by source" [value]="source()" (change)="onSource($event)">
                <option value="all">Everything</option>
                @for (option of sources; track option.type) {
                  <option [value]="option.type">{{ option.label }}</option>
                }
              </select>
            </label>
          </div>

          <app-tabs [items]="tabs" [(active)]="direction" />

          @if (listLoading() && transactions().length === 0) {
            <app-skeleton />
          } @else if (listError()) {
            <app-error-state
              title="We couldn’t load your transactions"
              message="Your balance is safe. Try again."
              [retryable]="true"
              (retried)="reload()"
            />
          } @else if (transactions().length === 0) {
            <app-empty-state
              emoji="🧾"
              title="No transactions here yet"
              message="Top-ups, transfers, debts, savings, expenses and recurring bills show up here."
            />
          } @else {
            @for (tx of transactions(); track tx.id) {
              <app-activity-item
                [emoji]="sourceOf(tx).emoji"
                [title]="tx.title"
                [text]="txText(tx)"
                [amount]="txAmount(tx)"
                [tone]="txTone(tx)"
                [time]="txTime(tx)"
              />
            }
            @if (!lastPage()) {
              <button appButton variant="ghost" type="button" [disabled]="listLoading()" (click)="loadMore()">
                {{ listLoading() ? 'Loading…' : 'Show more' }}
              </button>
            }
          }
        </section>
      </div>

      @if (move(); as mode) {
        <app-wallet-move-modal [mode]="mode" [wallet]="s" (closed)="move.set(null)" (done)="onMoved(mode, $event)" />
      }
    } @else if (loading()) {
      <app-skeleton />
    } @else if (error()) {
      <app-error-state
        title="We couldn’t load your wallet"
        message="Your balance is safe. Try again."
        [retryable]="true"
        (retried)="reload()"
      />
    }
  `,
})
export class WalletPage {
  private readonly wallet = inject(WalletApiService);
  private readonly notifications = inject(NotificationService);
  private readonly toast = inject(ToastService);
  protected readonly modals = inject(UiModalService);

  protected readonly tabs: readonly TabItem<DirectionTab>[] = [
    { id: 'all', label: 'All' },
    { id: 'IN', label: 'Money in' },
    { id: 'OUT', label: 'Money out' },
  ];
  protected readonly sources = (Object.keys(SOURCES) as TransactionType[]).map((type) => ({
    type,
    label: SOURCES[type].label,
  }));

  protected readonly direction = signal<DirectionTab>('all');
  protected readonly source = signal<SourceFilter>('all');
  protected readonly move = signal<WalletMove | null>(null);

  protected readonly summary = signal<WalletSummary | null>(null);
  protected readonly transactions = signal<WalletTransaction[]>([]);
  protected readonly lastPage = signal(true);
  private page = 0;

  protected readonly loading = signal(true);
  protected readonly error = signal(false);
  protected readonly listLoading = signal(true);
  protected readonly listError = signal(false);

  protected readonly money = money;
  protected readonly balance = computed(() => {
    const [whole, cents] = (this.summary()?.balance ?? 0)
      .toLocaleString('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 3 })
      .split('.');
    return { whole, cents };
  });

  private listRequest: Subscription | null = null;
  private refreshTimer: ReturnType<typeof setTimeout> | undefined;

  constructor() {
    this.loadSummary();

    effect(() => {
      this.direction();
      this.source();
      untracked(() => {
        this.transactions.set([]);
        this.loadPage(0);
      });
    });

    // The expense and "settle up" overlays can be used on top of this page.
    let first = true;
    effect(() => {
      this.modals.expensesVersion();
      const settling = this.modals.settleOpen();
      if (!first && !settling) {
        this.reloadSoon();
      }
      first = false;
    });
    inject(DestroyRef).onDestroy(() => {
      clearTimeout(this.refreshTimer);
      this.listRequest?.unsubscribe();
    });
  }

  protected reload(): void {
    this.loadSummary();
    this.loadPage(0);
  }

  protected loadMore(): void {
    this.loadPage(this.page + 1);
  }

  protected onSource(event: Event): void {
    this.source.set((event.target as HTMLSelectElement).value as SourceFilter);
  }

  protected onMoved(mode: WalletMove, summary: WalletSummary): void {
    this.move.set(null);
    this.summary.set(summary);
    this.toast.success(mode === 'topUp' ? 'Money added to your wallet.' : 'Money sent.');
    this.loadPage(0);
    this.reloadSoon();
  }

  protected monthNote(delta: number): string {
    return `${delta >= 0 ? '+' : '−'}${money(Math.abs(delta))} overall`;
  }

  protected sourceOf(tx: WalletTransaction): { emoji: string; label: string } {
    return SOURCES[tx.type];
  }

  protected txText(tx: WalletTransaction): string {
    const label = this.sourceOf(tx).label;
    return tx.note ? `${label} · ${tx.note}` : label;
  }

  protected txAmount(tx: WalletTransaction): string {
    return `${tx.direction === 'IN' ? '+' : '−'}${money(tx.amount)}`;
  }

  protected txTone(tx: WalletTransaction): ActivityTone {
    return tx.direction === 'IN' ? 'positive' : 'negative';
  }

  /** Real dates, so the real clock: `ClockService` is frozen while other pages use mock data. */
  protected txTime(tx: WalletTransaction): string {
    return relativeTime(tx.occurredAt, new Date());
  }

  private reloadSoon(): void {
    clearTimeout(this.refreshTimer);
    this.refreshTimer = setTimeout(() => {
      this.reload();
      this.notifications.refresh();
    }, EVENT_DELAY_MS);
  }

  private loadSummary(): void {
    this.loading.set(true);
    this.error.set(false);
    this.wallet.summary().subscribe({
      next: (value) => {
        this.summary.set(value);
        this.loading.set(false);
      },
      error: () => {
        this.error.set(true);
        this.loading.set(false);
      },
    });
  }

  private loadPage(page: number): void {
    const direction = this.direction();
    const source = this.source();
    this.listRequest?.unsubscribe(); // a late answer must not replace a newer filter
    this.listLoading.set(true);
    this.listError.set(false);
    this.listRequest = this.wallet
      .transactions({
        ...(direction === 'all' ? {} : { direction }),
        ...(source === 'all' ? {} : { type: source }),
        page,
        size: PAGE_SIZE,
      })
      .subscribe({
        next: (result) => {
          this.page = page;
          this.transactions.update((items) => (page === 0 ? result.content : [...items, ...result.content]));
          this.lastPage.set(result.last);
          this.listLoading.set(false);
        },
        error: () => {
          this.listError.set(true);
          this.listLoading.set(false);
        },
      });
  }
}
