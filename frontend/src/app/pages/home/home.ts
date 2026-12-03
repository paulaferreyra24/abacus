import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Api, Movement, Profile } from '../../core/api';
import { Draft, Drafts } from '../../core/drafts';
import { normalizeAmount } from '../../core/money';
import { outcomeUnknown, problemMessage, toProblem } from '../../core/problem';
import { AmountPipe } from '../../shared/amount';
import { MovementList } from '../../shared/movement-list';

interface TopUp {
  amount: string;
}

const TOP_UP = 'top-up-draft';

/** US-11 AC2: balance, alias and the latest movements; plus simulated top-ups to try it out. */
@Component({
  selector: 'app-home',
  imports: [AmountPipe, FormsModule, MovementList, RouterLink],
  template: `
    @if (profile(); as profile) {
      <section class="card hero">
        <p class="muted">Hi, {{ profile.user.name }}</p>
        <p class="balance" aria-label="Balance">{{ profile.wallet.balance | amount }}</p>
        <p class="muted small">{{ profile.wallet.currency }} available</p>
        <p class="alias">
          Your alias <strong>{{ profile.wallet.alias }}</strong>&ngsp;
          <button type="button" class="link small" (click)="copy(profile.wallet.alias)">
            {{ copied() ? 'Copied' : 'Copy' }}
          </button>
        </p>
        <div class="actions">
          <a class="button" routerLink="/send">Send money</a>
          <a class="button secondary" routerLink="/history">History</a>
        </div>
      </section>

      <section class="card">
        <h2>Add money</h2>
        <p class="muted small">Top-ups are simulated: no real money moves.</p>
        @if (pending(); as pending) {
          <p class="notice">
            A top-up of {{ pending.amount | amount }} may not have finished.
            <button type="button" class="link" (click)="retryTopUp()" [disabled]="busy()">
              Try again
            </button>
            <button type="button" class="link" (click)="discardTopUp()" [disabled]="busy()">
              Discard
            </button>
          </p>
        } @else {
          <form class="inline" (ngSubmit)="topUp()">
            <label class="grow">
              <span class="sr-only">Amount</span>
              <input
                name="amount"
                inputmode="decimal"
                placeholder="1000.00"
                [(ngModel)]="topUpAmount"
                [disabled]="busy()"
              />
            </label>
            <button type="submit" [disabled]="busy()">{{ busy() ? 'Adding…' : 'Add' }}</button>
          </form>
        }
        @if (topUpError()) {
          <p class="error" role="alert">{{ topUpError() }}</p>
        }
      </section>

      <section class="card">
        <h2>Latest movements</h2>
        <app-movement-list [movements]="latest()" />
        <a routerLink="/history" class="small">See all</a>
      </section>
    } @else if (error()) {
      <p class="error" role="alert">{{ error() }}</p>
    } @else {
      <p class="muted">Loading…</p>
    }
  `,
})
export class Home {
  private readonly api = inject(Api);
  private readonly drafts = inject(Drafts);

  readonly profile = signal<Profile | null>(null);
  readonly latest = signal<Movement[]>([]);
  readonly error = signal('');
  readonly copied = signal(false);

  topUpAmount = '';
  readonly busy = signal(false);
  readonly topUpError = signal('');
  /** A top-up whose answer never arrived, from before a refresh. */
  readonly pending = signal<Draft<TopUp> | null>(this.drafts.find<TopUp>(TOP_UP));

  constructor() {
    this.load();
  }

  load(): void {
    this.api.me().subscribe({
      next: (profile) => {
        this.profile.set(profile);
        this.api.movements(profile.wallet.id, { limit: 5 }).subscribe({
          next: (page) => this.latest.set(page.items),
          error: (error: unknown) => this.error.set(problemMessage(toProblem(error))),
        });
      },
      error: (error: unknown) => this.error.set(problemMessage(toProblem(error))),
    });
  }

  copy(alias: string): void {
    void navigator.clipboard?.writeText(alias).then(() => this.copied.set(true));
  }

  topUp(): void {
    const amount = normalizeAmount(this.topUpAmount);
    if (amount === null) {
      this.topUpError.set('Enter an amount like 1000 or 250.50.');
      return;
    }
    this.send(this.drafts.start<TopUp>(TOP_UP, { amount }));
  }

  retryTopUp(): void {
    const draft = this.pending();
    if (draft) {
      this.send(draft);
    }
  }

  discardTopUp(): void {
    this.drafts.forget(TOP_UP);
    this.pending.set(null);
  }

  private send(draft: Draft<TopUp>): void {
    const profile = this.profile();
    if (!profile || this.busy()) {
      return;
    }
    this.busy.set(true);
    this.topUpError.set('');
    const attempted = this.drafts.markAttempted(TOP_UP, draft);
    this.api.topUp(profile.wallet.id, attempted.amount, attempted.key).subscribe({
      next: () => {
        this.drafts.forget(TOP_UP);
        this.pending.set(null);
        this.topUpAmount = '';
        this.busy.set(false);
        this.load();
      },
      error: (error: unknown) => {
        const problem = toProblem(error);
        if (outcomeUnknown(problem)) {
          this.pending.set(attempted);
        } else {
          this.drafts.forget(TOP_UP);
        }
        this.topUpError.set(problemMessage(problem));
        this.busy.set(false);
      },
    });
  }
}
