import {
  ChangeDetectionStrategy,
  Component,
  type OnInit,
  computed,
  inject,
  input,
  output,
  signal,
} from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { finalize, forkJoin, of, switchMap } from 'rxjs';

import { GroupApiService } from '@app/core/api/group-api.service';
import { WalletApiService } from '@app/core/api/wallet-api.service';
import type { GroupMember, WalletSummary } from '@app/models';
import { AppButtonComponent } from '@app/shared/components/button/button';
import { IconComponent } from '@app/shared/components/icon/icon';
import { AppInputComponent } from '@app/shared/components/input/input';
import { AppModalComponent } from '@app/shared/components/modal/modal';
import { chargeMoney } from '@app/shared/utils/currency';
import { parseHundredths } from '@app/shared/utils/expense-format';

export type WalletMove = 'topUp' | 'transfer';

const QUICK_AMOUNTS = [20, 50, 100, 200] as const;

/** Adds money to the wallet, or sends some to a member of one of the user's households. */
@Component({
  selector: 'app-wallet-move-modal',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    ReactiveFormsModule,
    AppModalComponent,
    AppButtonComponent,
    AppInputComponent,
    IconComponent,
  ],
  template: `
    <app-modal (closed)="closed.emit()">
      <form [formGroup]="form" (ngSubmit)="submit()">
        <div class="modal-head">
          <div>
            <span>{{ isTransfer() ? 'TRANSFER' : 'TOP UP' }}</span>
            <h2>{{ isTransfer() ? 'Send money' : 'Add money to your wallet' }}</h2>
          </div>
          <button type="button" aria-label="Close" (click)="closed.emit()">
            <app-icon name="close" />
          </button>
        </div>

        <div class="expense-form">
          <label class="amount-input">
            <span>{{ wallet().currency }}</span>
            <input
              type="text"
              inputmode="decimal"
              formControlName="amount"
              placeholder="0.00"
              aria-label="Amount"
            />
          </label>
          @if (amountProblem(); as problem) {
            <small class="validation">{{ problem }}</small>
          }

          @if (isTransfer()) {
            <div class="form-grid">
            <label>
              To
              <select formControlName="toUserId">
                <option value="" disabled>{{ peopleHint() }}</option>
                @for (person of people(); track person.userId) {
                  <option [value]="person.userId">{{ person.fullName }}</option>
                }
              </select>
            </label>
            <label>
              Note (optional)
              <input appInput type="text" formControlName="note" maxlength="255" placeholder="Thanks for dinner" />
            </label>
            </div>
          } @else {
            <div class="category-pills">
              @for (amount of quickAmounts; track amount) {
                <button type="button" (click)="form.controls.amount.setValue('' + amount)">
                  {{ amount }} {{ wallet().currency }}
                </button>
              }
            </div>
            <p class="split-hint">Demo payment: no bank card is charged.</p>
          }
          <p class="split-hint">Available: {{ money(wallet().balance) }}</p>
        </div>

        <div class="modal-footer">
          <button appButton variant="ghost" type="button" (click)="closed.emit()">Cancel</button>
          <button appButton type="submit" [disabled]="!ready() || saving()">
            {{ saving() ? 'One moment…' : isTransfer() ? 'Send' : 'Top up' }}
          </button>
        </div>
      </form>
    </app-modal>
  `,
})
export class WalletMoveModalComponent implements OnInit {
  private readonly walletApi = inject(WalletApiService);
  private readonly groups = inject(GroupApiService);

  readonly mode = input.required<WalletMove>();
  readonly wallet = input.required<WalletSummary>();
  readonly closed = output<void>();
  readonly done = output<WalletSummary>();

  protected readonly quickAmounts = QUICK_AMOUNTS;
  protected readonly money = chargeMoney;
  protected readonly isTransfer = computed(() => this.mode() === 'transfer');
  protected readonly saving = signal(false);

  protected readonly people = signal<GroupMember[]>([]);
  private readonly peopleState = signal<'loading' | 'ready' | 'failed'>('loading');
  protected readonly peopleHint = computed(() => {
    if (this.peopleState() === 'loading') {
      return 'Loading your household members…';
    }
    if (this.peopleState() === 'failed') {
      return 'We couldn’t load your household members';
    }
    return this.people().length === 0 ? 'Nobody else in your households yet' : 'Choose a person';
  });

  protected readonly form = inject(FormBuilder).nonNullable.group({
    amount: [''],
    toUserId: [''],
    note: [''],
  });
  private readonly value = toSignal(this.form.valueChanges, { initialValue: this.form.getRawValue() });
  private readonly cents = computed(() => parseHundredths(this.value().amount ?? ''));

  protected readonly amountProblem = computed<string | null>(() => {
    const cents = this.cents();
    if (cents === null) {
      return this.value().amount ? 'Use a positive amount with at most 2 decimals' : null;
    }
    if (this.isTransfer() && cents > Math.round(this.wallet().balance * 100)) {
      return 'That is more than your balance';
    }
    return !this.isTransfer() && cents < 100 ? 'The smallest top-up is 1.00' : null;
  });
  protected readonly ready = computed(
    () =>
      this.cents() !== null &&
      this.amountProblem() === null &&
      (!this.isTransfer() || !!this.value().toUserId),
  );

  /** One key per distinct request: retrying after a lost answer cannot move the money twice. */
  private attempt = { request: '', key: '' };

  ngOnInit(): void {
    if (this.isTransfer()) {
      this.loadPeople();
    }
  }

  protected submit(): void {
    const cents = this.cents();
    if (!this.ready() || cents === null || this.saving()) {
      return;
    }
    const { toUserId, note } = this.form.getRawValue();
    const amount = cents / 100;
    const input = { toUserId, amount, note: note.trim() || null };
    const request = JSON.stringify(input);
    if (this.attempt.request !== request) {
      this.attempt = { request, key: crypto.randomUUID() };
    }

    this.saving.set(true);
    (this.isTransfer()
      ? this.walletApi.transfer(input, this.attempt.key)
      : this.walletApi.topUp(amount, this.attempt.key)
    )
      .pipe(finalize(() => this.saving.set(false)))
      .subscribe({
        next: (summary) => this.done.emit(summary),
        // The error interceptor already shows the reason.
        error: () => undefined,
      });
  }

  private loadPeople(): void {
    this.groups
      .list()
      .pipe(
        switchMap((groups) =>
          groups.length === 0
            ? of<GroupMember[][]>([])
            : forkJoin(groups.map((group) => this.groups.members(group.id))),
        ),
      )
      .subscribe({
        next: (lists) => {
          const others = lists.flat().filter((member) => !member.you);
          this.people.set([...new Map(others.map((member) => [member.userId, member])).values()]);
          this.peopleState.set('ready');
        },
        error: () => this.peopleState.set('failed'),
      });
  }
}
