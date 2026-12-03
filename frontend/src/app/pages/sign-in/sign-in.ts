import { Component, inject, input, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Api } from '../../core/api';
import { problemMessage, toProblem } from '../../core/problem';
import { SessionStore } from '../../core/session';

@Component({
  selector: 'app-sign-in',
  imports: [ReactiveFormsModule, RouterLink],
  template: `
    <main class="auth">
      <h1 class="brand">Abacus</h1>
      <form class="card" [formGroup]="form" (ngSubmit)="submit()">
        <h2>Sign in</h2>
        @if (expired()) {
          <p class="notice">Your session ended. Please sign in again.</p>
        }
        <label>
          Email
          <input type="email" formControlName="email" autocomplete="email" required />
        </label>
        <label>
          Password
          <input
            type="password"
            formControlName="password"
            autocomplete="current-password"
            required
          />
        </label>
        @if (error()) {
          <p class="error" role="alert">{{ error() }}</p>
        }
        <button type="submit" [disabled]="busy()">{{ busy() ? 'Signing in…' : 'Sign in' }}</button>
        <p class="muted small">New here? <a routerLink="/sign-up">Create your wallet</a></p>
      </form>
    </main>
  `,
})
export class SignIn {
  private readonly api = inject(Api);
  private readonly session = inject(SessionStore);
  private readonly router = inject(Router);

  /** Set by the interceptor when a token stopped working. */
  readonly expired = input<string>();

  readonly form = inject(FormBuilder).nonNullable.group({
    email: ['', [Validators.required, Validators.email]],
    password: ['', Validators.required],
  });
  readonly busy = signal(false);
  readonly error = signal('');

  submit(): void {
    if (this.form.invalid || this.busy()) {
      this.form.markAllAsTouched();
      return;
    }
    this.busy.set(true);
    this.error.set('');
    const { email, password } = this.form.getRawValue();
    this.api.signIn(email, password).subscribe({
      next: (response) => {
        this.session.start(response);
        void this.router.navigate(['/']);
      },
      error: (error: unknown) => {
        this.error.set(problemMessage(toProblem(error)));
        this.busy.set(false);
      },
    });
  }
}
