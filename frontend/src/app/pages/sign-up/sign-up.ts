import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Api } from '../../core/api';
import { problemMessage, toProblem } from '../../core/problem';
import { SessionStore } from '../../core/session';

@Component({
  selector: 'app-sign-up',
  imports: [ReactiveFormsModule, RouterLink],
  template: `
    <main class="auth">
      <h1 class="brand">Abacus</h1>
      <form class="card" [formGroup]="form" (ngSubmit)="submit()">
        <h2>Create your wallet</h2>
        <label>
          Your name
          <input type="text" formControlName="name" autocomplete="name" required />
        </label>
        <label>
          Email
          <input type="email" formControlName="email" autocomplete="email" required />
        </label>
        <label>
          Password
          <input type="password" formControlName="password" autocomplete="new-password" required />
          <span class="muted small">At least 10 characters. A few words in a row work well.</span>
        </label>
        @if (error()) {
          <p class="error" role="alert">{{ error() }}</p>
        }
        <button type="submit" [disabled]="busy()">
          {{ busy() ? 'Creating…' : 'Create wallet' }}
        </button>
        <p class="muted small">Already have one? <a routerLink="/sign-in">Sign in</a></p>
      </form>
    </main>
  `,
})
export class SignUp {
  private readonly api = inject(Api);
  private readonly session = inject(SessionStore);
  private readonly router = inject(Router);

  readonly form = inject(FormBuilder).nonNullable.group({
    name: ['', [Validators.required, Validators.minLength(2), Validators.maxLength(60)]],
    email: ['', [Validators.required, Validators.email]],
    password: ['', [Validators.required, Validators.minLength(10), Validators.maxLength(128)]],
  });
  readonly busy = signal(false);
  readonly error = signal('');

  submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.error.set(this.firstProblem());
      return;
    }
    if (this.busy()) {
      return;
    }
    this.busy.set(true);
    this.error.set('');
    const { name, email, password } = this.form.getRawValue();
    this.api.signUp(name, email, password).subscribe({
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

  private firstProblem(): string {
    const { name, email, password } = this.form.controls;
    if (name.invalid) {
      return 'Your name needs 2 to 60 characters.';
    }
    if (email.invalid) {
      return 'That email does not look right.';
    }
    if (password.invalid) {
      return 'The password needs at least 10 characters.';
    }
    return '';
  }
}
