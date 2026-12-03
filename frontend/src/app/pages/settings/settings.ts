import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Api, Profile } from '../../core/api';
import { problemMessage, toProblem } from '../../core/problem';

/** Who you are, and the alias people use to pay you (US-01 AC3). */
@Component({
  selector: 'app-settings',
  imports: [FormsModule],
  template: `
    <h1>Settings</h1>
    @if (profile(); as profile) {
      <section class="card">
        <h2>Account</h2>
        <dl>
          <dt>Name</dt>
          <dd>{{ profile.user.name }}</dd>
          <dt>Email</dt>
          <dd>{{ profile.user.email }}</dd>
        </dl>
      </section>
      <section class="card">
        <h2>Alias</h2>
        <p class="muted small">6–30 characters: lowercase letters, digits and dots.</p>
        <form class="inline" (ngSubmit)="save(profile)">
          <label class="grow">
            <span class="sr-only">New alias</span>
            <input name="alias" [(ngModel)]="alias" autocapitalize="none" spellcheck="false" />
          </label>
          <button type="submit" [disabled]="busy() || alias === profile.wallet.alias">
            {{ busy() ? 'Saving…' : 'Save' }}
          </button>
        </form>
        @if (saved()) {
          <p class="success" role="status">
            Saved. People can now pay you at {{ profile.wallet.alias }}.
          </p>
        }
        @if (error()) {
          <p class="error" role="alert">{{ error() }}</p>
        }
      </section>
    } @else {
      <p class="muted">Loading…</p>
    }
  `,
})
export class Settings {
  private readonly api = inject(Api);

  readonly profile = signal<Profile | null>(null);
  alias = '';
  readonly busy = signal(false);
  readonly saved = signal(false);
  readonly error = signal('');

  constructor() {
    this.api.me().subscribe({
      next: (profile) => {
        this.profile.set(profile);
        this.alias = profile.wallet.alias;
      },
      error: (error: unknown) => this.error.set(problemMessage(toProblem(error))),
    });
  }

  save(profile: Profile): void {
    if (this.busy()) {
      return;
    }
    this.busy.set(true);
    this.saved.set(false);
    this.error.set('');
    this.api.changeAlias(profile.wallet.id, this.alias.trim().toLowerCase()).subscribe({
      next: (wallet) => {
        this.profile.set({ ...profile, wallet });
        this.alias = wallet.alias;
        this.saved.set(true);
        this.busy.set(false);
      },
      error: (error: unknown) => {
        this.error.set(problemMessage(toProblem(error)));
        this.busy.set(false);
      },
    });
  }
}
