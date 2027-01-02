import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';

import { GroupApiService } from '@app/core/api/group-api.service';
import { SavingsApiService } from '@app/core/api/savings-api.service';
import { AuthService } from '@app/core/services/auth.service';
import { PreferencesService } from '@app/core/services/preferences.service';
import { ThemeService } from '@app/core/services/theme.service';
import { ToastService } from '@app/core/services/toast.service';
import { AppAvatarComponent } from '@app/shared/components/avatar/avatar';
import { AppButtonComponent } from '@app/shared/components/button/button';
import { AppCardComponent } from '@app/shared/components/card/card';
import { IconComponent } from '@app/shared/components/icon/icon';
import { AppPageHeaderComponent } from '@app/shared/components/page-header/page-header';
import { AppSwitchComponent } from '@app/shared/components/switch/switch';
import { AppTagComponent } from '@app/shared/components/tag/tag';
import { BASE_CURRENCY, CURRENCIES, exchangeRates } from '@app/shared/utils/currency';
import { squareImage } from '@app/shared/utils/square-image';
import type { CurrencyCode } from '@app/models';
import { PasswordFormComponent } from './password-form';

const MAX_PHOTO_BYTES = 10 * 1024 * 1024;

/** Profile & settings: identity, real counters, preferences and password. */
@Component({
  selector: 'app-profile-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    ReactiveFormsModule,
    RouterLink,
    AppPageHeaderComponent,
    AppCardComponent,
    AppButtonComponent,
    AppAvatarComponent,
    AppSwitchComponent,
    AppTagComponent,
    IconComponent,
    PasswordFormComponent,
  ],
  template: `
    <app-page-header
      title="Profile & settings"
      subtitle="Make SplitPay feel like yours."
    />

    <div class="settings-grid">
      <section appCard class="profile-card">
        <div class="avatar-edit">
          <app-avatar
            [initials]="user()?.initials ?? '?'"
            [color]="user()?.avatarColor ?? 'lavender'"
            [imageUrl]="user()?.avatarUrl ?? null"
            size="lg"
          />
          <input
            #photoInput
            class="photo-input"
            type="file"
            accept="image/png,image/jpeg,image/webp"
            (change)="onPhotoSelected($event)"
          />
          <button type="button" aria-label="Change profile photo" (click)="photoInput.click()">
            <app-icon name="camera" [size]="16" />
          </button>
        </div>
        <h2>{{ user()?.fullName ?? 'Your profile' }}</h2>
        <p>{{ user()?.email ?? '' }}</p>
        @if (user()?.studentVerified) {
          <span appTag tone="violet">VERIFIED STUDENT</span>
        }
        <div class="profile-stats">
          <a routerLink="/households">
            <strong>{{ households() ?? '—' }}</strong>
            <span>{{ households() === 1 ? 'Household' : 'Households' }}</span>
          </a>
          <a routerLink="/savings">
            <strong>{{ activeGoals() ?? '—' }}</strong>
            <span>Active goals</span>
          </a>
          <a routerLink="/savings">
            <strong>{{ reachedGoals() ?? '—' }}</strong>
            <span>Goals reached</span>
          </a>
        </div>
        <button appButton variant="secondary" icon="edit" type="button" (click)="toggleEditing()">
          {{ editing() ? 'Close editor' : 'Edit profile' }}
        </button>
      </section>

      <div class="settings-stack">
        @if (editing()) {
          <section appCard class="settings-card account-details">
            <div class="settings-title">
              <div>
                <h2>Personal details</h2>
                <p>This is how friends recognize you in SplitPay.</p>
              </div>
            </div>
            <form [formGroup]="form" (ngSubmit)="save()">
              <div class="profile-form-grid">
                <label>
                  Full name
                  <input formControlName="fullName" autocomplete="name" />
                  @if (form.controls.fullName.touched && form.controls.fullName.invalid) {
                    <small class="field-error">Please enter your full name</small>
                  }
                </label>
                <label>
                  Email address
                  <input type="email" [value]="user()?.email ?? ''" readonly />
                  <small>Used to sign in, it cannot be changed here</small>
                </label>
              </div>
              <div class="profile-form-actions">
                <button appButton variant="ghost" type="button" (click)="toggleEditing()">Cancel</button>
                <button appButton icon="check" type="submit" [disabled]="saving()">
                  {{ saving() ? 'Saving…' : 'Save changes' }}
                </button>
              </div>
            </form>
          </section>
        }

        <section appCard class="settings-card">
          <h2>Preferences</h2>
          <div class="setting-row">
            <span class="setting-icon">
              <app-icon [name]="theme.isDark() ? 'moon' : 'sun'" />
            </span>
            <div>
              <strong>Dark mode</strong>
              <small>Easy on the eyes at night</small>
            </div>
            <button
              appSwitch
              aria-label="Dark mode"
              [checked]="theme.isDark()"
              (checkedChange)="onDarkChange($event)"
            ></button>
          </div>
          <div class="setting-row">
            <span class="setting-icon">
              <app-icon name="bell" />
            </span>
            <div>
              <strong>Push notifications</strong>
              <small>
                {{
                  preferences.liveNotifications()
                    ? 'New notifications pop up on every page'
                    : 'Only shown on the Notifications page'
                }}
              </small>
            </div>
            <button
              appSwitch
              aria-label="Push notifications"
              [checked]="preferences.liveNotifications()"
              (checkedChange)="preferences.setLiveNotifications($event)"
            ></button>
          </div>
          <div class="setting-row">
            <span class="setting-icon">
              <app-icon name="wallet" />
            </span>
            <div>
              <strong>Display currency</strong>
              @if (rateLabel(); as rate) {
                <small>
                  Approximate: {{ rate }}. Payments stay in {{ base }}.
                  <a href="https://www.exchangerate-api.com" target="_blank" rel="noopener">
                    Rates By Exchange Rate API
                  </a>
                </small>
              } @else {
                <small>Used for the amounts shown across the site</small>
              }
            </div>
            <select
              class="setting-select"
              aria-label="Display currency"
              (change)="onCurrencyChange($event)"
            >
              @for (option of currencies; track option.code) {
                <option [value]="option.code" [selected]="option.code === preferences.currency()">
                  {{ option.label }}
                </option>
              }
            </select>
          </div>
        </section>

        <section appCard class="settings-card">
          <h2>Security & privacy</h2>
          <button
            class="setting-row setting-button"
            type="button"
            [attr.aria-expanded]="changingPassword()"
            (click)="changingPassword.set(!changingPassword())"
          >
            <span class="setting-icon">
              <app-icon name="lock" />
            </span>
            <div>
              <strong>Password</strong>
              <small>Change the password you sign in with</small>
            </div>
            <app-icon name="chevron" [class.open]="changingPassword()" />
          </button>
          @if (changingPassword()) {
            <app-password-form (closed)="changingPassword.set(false)" />
          }
          <div class="setting-row">
            <span class="setting-icon">
              <app-icon name="users" />
            </span>
            <div>
              <strong>Invite friends</strong>
              <small>Give $5, get $5</small>
            </div>
            <app-icon name="chevron" />
          </div>
        </section>

        <button class="logout-row" type="button" (click)="logout()">
          <app-icon name="logout" /> Log out
        </button>
      </div>
    </div>
  `,
})
export class ProfilePage {
  protected readonly theme = inject(ThemeService);
  protected readonly preferences = inject(PreferencesService);

  private readonly auth = inject(AuthService);
  private readonly toast = inject(ToastService);

  protected readonly user = this.auth.user;
  protected readonly editing = signal(false);
  protected readonly saving = signal(false);
  protected readonly changingPassword = signal(false);

  /** `null` while loading, or when the service could not answer. */
  protected readonly households = signal<number | null>(null);
  protected readonly activeGoals = signal<number | null>(null);
  protected readonly reachedGoals = signal<number | null>(null);

  protected readonly base = BASE_CURRENCY;
  protected readonly currencies = CURRENCIES;
  protected readonly rateLabel = computed(() => {
    const currency = this.preferences.currency();
    return currency === BASE_CURRENCY
      ? null
      : `1 ${BASE_CURRENCY} ≈ ${exchangeRates()[currency].toFixed(3)} ${currency}`;
  });

  protected readonly form = inject(FormBuilder).nonNullable.group({
    fullName: ['', [Validators.required, Validators.pattern(/\S/)]],
  });

  constructor() {
    const savings = inject(SavingsApiService);
    // Errors are already toasted by the error interceptor: the counter just stays on "—".
    const ignore = () => undefined;
    inject(GroupApiService)
      .list()
      .subscribe({ next: (groups) => this.households.set(groups.length), error: ignore });
    savings
      .listGoals({ status: 'IN_PROGRESS', size: 1 })
      .subscribe({ next: (page) => this.activeGoals.set(page.totalElements), error: ignore });
    savings
      .listGoals({ status: 'REACHED', size: 1 })
      .subscribe({ next: (page) => this.reachedGoals.set(page.totalElements), error: ignore });
  }

  protected toggleEditing(): void {
    this.form.reset({ fullName: this.user()?.fullName ?? '' });
    this.editing.update((value) => !value);
  }

  protected async onPhotoSelected(event: Event): Promise<void> {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    input.value = '';
    if (!file) {
      return;
    }
    if (!file.type.startsWith('image/')) {
      this.toast.error('Choose an image file');
      return;
    }
    if (file.size > MAX_PHOTO_BYTES) {
      this.toast.error('Profile images must be 10 MB or smaller');
      return;
    }
    try {
      this.auth.setAvatar(await squareImage(file));
      this.toast.success('Profile photo updated on this device');
    } catch {
      this.toast.error('Could not read this image');
    }
  }

  protected save(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    if (this.saving()) {
      return;
    }
    this.saving.set(true);
    this.auth.updateProfile(this.form.getRawValue()).subscribe({
      next: () => {
        this.saving.set(false);
        this.toast.success('Profile updated');
        this.editing.set(false);
      },
      // The error interceptor already surfaced a toast.
      error: () => this.saving.set(false),
    });
  }

  protected onDarkChange(value: boolean): void {
    this.theme.set(value ? 'dark' : 'light');
  }

  protected onCurrencyChange(event: Event): void {
    this.preferences.setCurrency((event.target as HTMLSelectElement).value as CurrencyCode);
  }

  protected logout(): void {
    this.auth.logout();
  }
}
