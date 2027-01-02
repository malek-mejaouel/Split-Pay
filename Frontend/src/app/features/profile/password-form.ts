import { ChangeDetectionStrategy, Component, inject, output, signal } from '@angular/core';
import {
  FormBuilder,
  ReactiveFormsModule,
  Validators,
  type AbstractControl,
  type ValidationErrors,
} from '@angular/forms';

import { AuthService } from '@app/core/services/auth.service';
import { ToastService } from '@app/core/services/toast.service';
import { AppButtonComponent } from '@app/shared/components/button/button';

function passwordsMatch(form: AbstractControl): ValidationErrors | null {
  return form.get('newPassword')?.value === form.get('confirmation')?.value ? null : { mismatch: true };
}

function passwordChanged(form: AbstractControl): ValidationErrors | null {
  const next = form.get('newPassword')?.value;
  return next && next === form.get('currentPassword')?.value ? { unchanged: true } : null;
}

/** "Change password" form of the settings page. Same password policy as sign-up. */
@Component({
  selector: 'app-password-form',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ReactiveFormsModule, AppButtonComponent],
  template: `
    <form class="password-form" [formGroup]="form" (ngSubmit)="submit()">
      <label>
        Current password
        <input type="password" formControlName="currentPassword" autocomplete="current-password" />
        @if (shows('currentPassword') && form.controls.currentPassword.invalid) {
          <small class="field-error">Enter your current password</small>
        }
      </label>
      <div class="profile-form-grid">
        <label>
          New password
          <input type="password" formControlName="newPassword" autocomplete="new-password" />
          @if (shows('newPassword') && form.controls.newPassword.invalid) {
            <small class="field-error">Use {{ min }} to {{ max }} characters</small>
          } @else if (shows('newPassword') && form.hasError('unchanged')) {
            <small class="field-error">Choose a password different from the current one</small>
          } @else {
            <small>At least {{ min }} characters</small>
          }
        </label>
        <label>
          Confirm new password
          <input type="password" formControlName="confirmation" autocomplete="new-password" />
          @if (shows('confirmation') && form.hasError('mismatch')) {
            <small class="field-error">The passwords do not match</small>
          }
        </label>
      </div>
      <div class="profile-form-actions">
        <button appButton variant="ghost" type="button" (click)="closed.emit()">Cancel</button>
        <button appButton type="submit" [disabled]="saving()">
          {{ saving() ? 'Updating…' : 'Update password' }}
        </button>
      </div>
    </form>
  `,
})
export class PasswordFormComponent {
  private readonly auth = inject(AuthService);
  private readonly toast = inject(ToastService);

  readonly closed = output<void>();

  protected readonly min = AuthService.minPasswordLength;
  protected readonly max = AuthService.maxPasswordLength;
  protected readonly saving = signal(false);
  private readonly submitted = signal(false);

  protected readonly form = inject(FormBuilder).nonNullable.group(
    {
      currentPassword: ['', Validators.required],
      newPassword: [
        '',
        [
          Validators.required,
          Validators.minLength(AuthService.minPasswordLength),
          Validators.maxLength(AuthService.maxPasswordLength),
          Validators.pattern(/\S/),
        ],
      ],
      confirmation: [''],
    },
    { validators: [passwordsMatch, passwordChanged] },
  );

  protected shows(name: 'currentPassword' | 'newPassword' | 'confirmation'): boolean {
    return this.submitted() || this.form.controls[name].touched;
  }

  protected submit(): void {
    this.submitted.set(true);
    if (this.form.invalid || this.saving()) {
      return;
    }
    const { currentPassword, newPassword } = this.form.getRawValue();
    this.saving.set(true);
    this.auth.changePassword({ currentPassword, newPassword }).subscribe({
      next: () => {
        this.toast.success('Password updated');
        this.closed.emit();
      },
      // The error interceptor already shows the reason (wrong current password…).
      error: () => this.saving.set(false),
    });
  }
}
