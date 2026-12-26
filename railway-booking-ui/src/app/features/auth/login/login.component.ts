import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { switchMap } from 'rxjs';
import { ThemeService } from '../../../core/services/theme.service';
import { ToastService } from '../../../core/services/toast.service';
import { extractApiError } from '../../../core/utils/error-message.util';
import {
  PHONE_PATTERN,
  USERNAME_PATTERN,
  adultDobValidator,
  formatLocalDate,
  optionalPlaceValidator,
  passwordsMatchValidator,
  personNameValidator,
} from '../../../core/utils/validators.util';
import { UserRole } from '../../../models/auth.model';
import { AuthApiService } from '../../../services/auth-api.service';
import { UserApiService } from '../../../services/user-api.service';

type AuthMode = 'login' | 'register';

@Component({
  selector: 'app-login',
  imports: [ReactiveFormsModule],
  templateUrl: './login.component.html',
  styleUrl: './login.component.css',
})
export class LoginComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly authApi = inject(AuthApiService);
  private readonly userApi = inject(UserApiService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly toast = inject(ToastService);
  readonly theme = inject(ThemeService);

  readonly mode = signal<AuthMode>('login');
  readonly submitting = signal(false);
  readonly errorMessage = signal('');
  readonly successMessage = signal('');
  readonly showLoginPassword = signal(false);
  readonly showRegisterPassword = signal(false);

  readonly maxAdultDob = this.computeOffsetDate(-18);
  readonly minAdultDob = this.computeOffsetDate(-120);

  readonly loginForm = this.fb.nonNullable.group({
    userNameEmail: ['', [Validators.required]],
    password: ['', [Validators.required]],
  });

  readonly registerForm = this.fb.nonNullable.group(
    {
      firstName: ['', [Validators.required, personNameValidator(2, 40)]],
      lastName: ['', [Validators.required, personNameValidator(1, 40)]],
      userName: ['', [Validators.required, Validators.pattern(USERNAME_PATTERN)]],
      dob: ['', [Validators.required, adultDobValidator(18, 120)]],
      gender: ['M', [Validators.required]],
      email: ['', [Validators.required, Validators.email]],
      phoneNumber: ['', [Validators.required, Validators.pattern(PHONE_PATTERN)]],
      city: ['', [optionalPlaceValidator(2, 50)]],
      state: ['', [optionalPlaceValidator(2, 50)]],
      password: ['', [Validators.required, Validators.minLength(6), Validators.maxLength(64)]],
      confirmPassword: ['', [Validators.required]],
      role: ['USER' as UserRole, [Validators.required]],
      autoSignIn: [true],
    },
    { validators: passwordsMatchValidator('password', 'confirmPassword') },
  );

  ngOnInit(): void {
    const initialMode = this.route.snapshot.data['initialMode'] as AuthMode | undefined;
    if (initialMode === 'register') {
      this.mode.set('register');
    }
  }

  switchMode(nextMode: AuthMode): void {
    if (this.mode() === nextMode || this.submitting()) {
      return;
    }
    this.mode.set(nextMode);
    this.errorMessage.set('');
    this.successMessage.set('');
  }

  selectRole(role: UserRole): void {
    this.registerForm.patchValue({ role });
  }

  toggleLoginPassword(): void {
    this.showLoginPassword.update((v) => !v);
  }

  toggleRegisterPassword(): void {
    this.showRegisterPassword.update((v) => !v);
  }

  toggleTheme(): void {
    this.theme.toggleTheme();
  }

  onLoginSubmit(): void {
    if (this.loginForm.invalid || this.submitting()) {
      this.loginForm.markAllAsTouched();
      return;
    }

    this.submitting.set(true);
    this.errorMessage.set('');
    this.successMessage.set('');

    const { userNameEmail, password } = this.loginForm.getRawValue();
    this.authApi
      .login({
        userNameEmail: userNameEmail.trim(),
        password,
      })
      .subscribe({
        next: (session) => {
          this.submitting.set(false);
          this.toast.success('Welcome Back', `Signed in as ${session.username}`);
          this.navigateAfterLogin(session.role);
        },
        error: (err) => {
          this.submitting.set(false);
          this.errorMessage.set(extractApiError(err).message);
        },
      });
  }

  onRegisterSubmit(): void {
    if (this.registerForm.invalid || this.submitting()) {
      this.registerForm.markAllAsTouched();
      return;
    }

    this.submitting.set(true);
    this.errorMessage.set('');
    this.successMessage.set('');

    const raw = this.registerForm.getRawValue();
    const userName = raw.userName.trim();
    const payload = {
      firstName: raw.firstName.trim().replace(/\s+/g, ' '),
      lastName: raw.lastName.trim().replace(/\s+/g, ' '),
      userName,
      dob: raw.dob,
      gender: raw.gender,
      email: raw.email.trim(),
      phoneNumber: raw.phoneNumber.trim(),
      city: raw.city.trim().replace(/\s+/g, ' ') || undefined,
      state: raw.state.trim().replace(/\s+/g, ' ') || undefined,
      password: raw.password,
      role: raw.role,
    };

    if (!raw.autoSignIn) {
      this.userApi.register(payload).subscribe({
        next: (createdUser) => {
          this.submitting.set(false);
          this.toast.success('Account Created', `Registered ${createdUser.userName}.`);
          this.mode.set('login');
          this.loginForm.patchValue({ userNameEmail: createdUser.userName, password: '' });
          this.successMessage.set(
            `Account "${createdUser.userName}" is ready. Enter your password to sign in.`,
          );
        },
        error: (err) => {
          this.submitting.set(false);
          this.errorMessage.set(extractApiError(err).message);
        },
      });
      return;
    }

    this.userApi
      .register(payload)
      .pipe(
        switchMap(() =>
          this.authApi.login({
            userNameEmail: userName,
            password: raw.password,
          }),
        ),
      )
      .subscribe({
        next: (session) => {
          this.submitting.set(false);
          this.toast.success('Welcome to SNIRE', `Account created for ${session.username}.`);
          this.navigateAfterLogin(session.role);
        },
        error: (err) => {
          this.submitting.set(false);
          this.errorMessage.set(extractApiError(err).message);
        },
      });
  }

  private computeOffsetDate(yearsDelta: number): string {
    const d = new Date();
    d.setFullYear(d.getFullYear() + yearsDelta);
    return formatLocalDate(d);
  }

  private navigateAfterLogin(role: UserRole): void {
    const returnUrl = this.route.snapshot.queryParamMap.get('returnUrl');
    if (returnUrl && returnUrl.startsWith('/') && !returnUrl.startsWith('/login')) {
      if (returnUrl.startsWith('/admin') && role !== 'ADMIN') {
        void this.router.navigate(['/trains']);
        return;
      }
      void this.router.navigateByUrl(returnUrl);
      return;
    }

    void this.router.navigate([role === 'ADMIN' ? '/admin' : '/trains']);
  }
}
