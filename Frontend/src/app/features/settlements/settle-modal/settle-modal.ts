import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { forkJoin, of, switchMap } from 'rxjs';

import { SettlementApiService } from '@app/core/api/settlement-api.service';
import { WalletApiService } from '@app/core/api/wallet-api.service';
import { AuthService } from '@app/core/services/auth.service';
import { UiModalService } from '@app/core/services/ui-modal.service';
import type { DebtDto, GroupMember } from '@app/models';
import { AppAvatarComponent } from '@app/shared/components/avatar/avatar';
import { AppButtonComponent } from '@app/shared/components/button/button';
import { AppEmptyStateComponent } from '@app/shared/components/empty-state/empty-state';
import { IconComponent } from '@app/shared/components/icon/icon';
import { AppModalComponent } from '@app/shared/components/modal/modal';
import { AppSkeletonComponent } from '@app/shared/components/skeleton/skeleton';
import { AppTagComponent } from '@app/shared/components/tag/tag';
import { chargeMoney } from '@app/shared/utils/currency';
import { type DebtPerson, SettlementPeopleService } from '../settlement-people.service';

/**
 * "Settle up" overlay: lists the signed-in user's open debts (settlement-service) and pays the selected
 * one from the SplitPay wallet, then swaps for the confetti success screen. The wallet confirms the
 * transfer asynchronously; the debt updates as soon as it does.
 */
@Component({
  selector: 'app-settle-modal',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    AppModalComponent,
    AppButtonComponent,
    AppAvatarComponent,
    AppEmptyStateComponent,
    AppSkeletonComponent,
    IconComponent,
    AppTagComponent,
  ],
  template: `
    @if (paid(); as receipt) {
      <app-modal modalClass="success-modal" [dismissible]="false">
        <div class="confetti">
          <i></i>
          <i></i>
          <i></i>
          <i></i>
          <i></i>
          <i></i>
        </div>
        <div class="success-icon">
          <app-icon name="check" [size]="34" />
        </div>
        <span appTag tone="green">PAYMENT SENT</span>
        <h2>You're all set!</h2>
        <p>
          You sent <strong>{{ money(receipt.amount, receipt.currency) }}</strong> to {{ receipt.payee.name }}.
          The debt updates as soon as your wallet confirms the transfer.
        </p>
        <div class="success-avatars">
          <app-avatar [initials]="me().initials" [color]="me().avatarColor" />
          <span>
            <i></i>
            <app-icon name="send" [size]="16" />
            <i></i>
          </span>
          <app-avatar [initials]="receipt.payee.initials" [color]="receipt.payee.avatarColor" />
        </div>
        <button appButton class="full" type="button" (click)="viewDebts()">See my debts</button>
      </app-modal>
    } @else {
      <app-modal modalClass="settle-modal" [dismissible]="true" (closed)="close()">
        <div class="modal-head">
          <div>
            <span>SETTLE UP</span>
            <h2>Settle up</h2>
          </div>
          <button type="button" (click)="close()">
            <app-icon name="close" />
          </button>
        </div>

        @if (loading()) {
          <app-skeleton />
        } @else if (debts().length === 0) {
          <app-empty-state emoji="🎉" title="You're all settled" message="You don't owe anyone right now." />
        } @else {
          <p class="modal-intro">Choose the debt to pay. It is paid from your SplitPay wallet.</p>

          @for (debt of debts(); track debt.id) {
            <div
              class="settle-choice"
              [class.selected]="debt.id === selectedId()"
              (click)="selectedId.set(debt.id)"
            >
              <i class="check-circle">
                <app-icon name="check" [size]="14" />
              </i>
              <app-avatar [initials]="payee(debt).initials" [color]="payee(debt).avatarColor" />
              <div>
                <span>You pay <strong>{{ payee(debt).name }}</strong></span>
                <small>{{ debt.description || 'Shared costs' }}</small>
              </div>
              <b>{{ money(payable(debt), debt.currency) }}</b>
            </div>
          }

          <div class="pay-method">
            <span class="stat-icon violet">
              <app-icon name="wallet" />
            </span>
            <div>
              <strong>SplitPay wallet</strong>
              <small>
                {{ walletBalance() === null ? 'The transfer is confirmed by your wallet' : 'Available: ' + walletBalance() }}
              </small>
            </div>
            <span appTag tone="green">INSTANT</span>
            <app-icon name="chevron" />
          </div>

          <div class="settle-note">
            <app-icon name="lock" [size]="16" /> Protected by SplitPay secure payments
          </div>
        }

        <div class="modal-footer">
          <button appButton variant="ghost" type="button" (click)="close()">Not now</button>
          @if (selected(); as debt) {
            <button appButton icon="send" type="button" [disabled]="saving()" (click)="confirm(debt)">
              {{ saving() ? 'Paying…' : 'Pay ' + money(payable(debt), debt.currency) }}
            </button>
          }
        </div>
      </app-modal>
    }
  `,
})
export class SettleModalComponent {
  private readonly settlements = inject(SettlementApiService);
  private readonly people = inject(SettlementPeopleService);
  private readonly auth = inject(AuthService);
  private readonly modals = inject(UiModalService);
  private readonly router = inject(Router);
  private readonly walletApi = inject(WalletApiService);

  private readonly wallet = signal<{ balance: number; currency: string } | null>(null);
  protected readonly walletBalance = computed(() => {
    const wallet = this.wallet();
    return wallet && this.money(wallet.balance, wallet.currency);
  });

  protected readonly loading = signal(true);
  protected readonly saving = signal(false);
  protected readonly debts = signal<DebtDto[]>([]);
  protected readonly selectedId = signal<number | null>(null);
  protected readonly paid = signal<{ amount: number; currency: string; payee: DebtPerson } | null>(null);
  private readonly directory = signal(new Map<string, GroupMember>());

  protected readonly selected = computed(() =>
    this.debts().find((debt) => debt.id === this.selectedId()) ?? null);

  protected readonly me = computed(() => ({
    initials: this.auth.user()?.initials ?? '?',
    avatarColor: this.auth.user()?.avatarColor ?? ('lavender' as const),
  }));

  constructor() {
    this.walletApi.summary().subscribe({
      next: (wallet) => this.wallet.set(wallet),
      error: () => undefined,
    });
    this.settlements.listDebts({ role: 'DEBTOR' }).pipe(
      switchMap((debts) => {
        const open = debts.filter((debt) =>
          ['PENDING', 'PARTIALLY_PAID', 'OVERDUE'].includes(debt.status) && debt.remainingAmount > 0);
        return forkJoin({ debts: of(open), directory: this.people.directory(open.map((debt) => debt.groupId)) });
      }),
    ).subscribe({
      next: ({ debts, directory }) => {
        this.directory.set(directory);
        this.debts.set(debts);
        this.selectedId.set(debts[0]?.id ?? null);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }

  protected payee(debt: DebtDto): DebtPerson {
    return this.people.person(this.directory(), debt.creditorId, this.auth.user()?.id);
  }

  /** List responses carry no payable amount: the remaining amount is the best estimate. */
  protected payable(debt: DebtDto): number {
    return debt.payableAmount ?? debt.remainingAmount;
  }

  protected close(): void {
    this.modals.closeSettle();
  }

  protected viewDebts(): void {
    this.modals.closeSettle();
    void this.router.navigate(['/debts']);
  }

  protected confirm(debt: DebtDto): void {
    if (this.saving()) {
      return;
    }
    this.saving.set(true);
    this.settlements.getDebt(debt.id).pipe(
      switchMap((fresh) => this.settlements.repay(debt.id, {
        amount: fresh.payableAmount ?? fresh.remainingAmount,
        paymentMethod: 'WALLET',
        idempotencyKey: crypto.randomUUID(),
      })),
    ).subscribe({
      next: (repayment) => {
        this.saving.set(false);
        this.paid.set({ amount: repayment.amount, currency: debt.currency, payee: this.payee(debt) });
      },
      error: () => this.saving.set(false),   // the error interceptor already shows a toast
    });
  }

  /** This overlay moves money: always show the exact amount charged. */
  protected money(value: number, currency: string): string {
    return chargeMoney(value, currency, 3);
  }
}
