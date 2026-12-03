import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Api, MovementResult } from '../../core/api';
import { Draft, Drafts } from '../../core/drafts';
import { normalizeAmount } from '../../core/money';
import { Problem, outcomeUnknown, problemMessage, toProblem } from '../../core/problem';
import { SessionStore } from '../../core/session';
import { AmountPipe } from '../../shared/amount';

/** What the person decided to send, after seeing who receives it. */
export interface Transfer {
  to: string;
  recipientName: string;
  amount: string;
  description: string;
}

export const TRANSFER_DRAFT = 'transfer-draft';

type Step = 'form' | 'confirm' | 'done';

/**
 * US-11 AC3 and AC4. The confirmation step shows the recipient's name before anything moves.
 * From then on the transfer is a draft with one idempotency key (ADR-0009): clicking twice,
 * retrying after an error or coming back after a refresh never sends it twice.
 */
@Component({
  selector: 'app-send',
  imports: [AmountPipe, ReactiveFormsModule, RouterLink],
  template: `
    <h1>Send money</h1>

    @switch (step()) {
      @case ('form') {
        <form class="card" [formGroup]="form" (ngSubmit)="review()">
          <label>
            To (alias)
            <input
              formControlName="to"
              placeholder="river.lamp.seven"
              autocomplete="off"
              autocapitalize="none"
              spellcheck="false"
            />
          </label>
          <label>
            Amount
            <input formControlName="amount" inputmode="decimal" placeholder="250.00" />
          </label>
          <label>
            Description <span class="muted small">(optional)</span>
            <input formControlName="description" maxlength="140" placeholder="Pizza" />
          </label>
          @if (error()) {
            <p class="error" role="alert">{{ error() }}</p>
          }
          <button type="submit" [disabled]="busy()">{{ busy() ? 'Checking…' : 'Continue' }}</button>
        </form>
      }
      @case ('confirm') {
        @if (draft(); as draft) {
          <section class="card confirm">
            <p class="muted">You are sending</p>
            <p class="balance">{{ draft.amount | amount }}</p>
            <p>
              to <strong data-testid="recipient-name">{{ draft.recipientName }}</strong>&ngsp;
              <span class="muted">({{ draft.to }})</span>
            </p>
            @if (draft.description) {
              <p class="muted">“{{ draft.description }}”</p>
            }
            @if (draft.attempted && !problem()) {
              <p class="notice">
                You already tried to send this. Sending again is safe: it will not go out twice.
              </p>
            }
            @if (problem(); as problem) {
              <p class="error" role="alert">{{ message(problem) }}</p>
              @if (unknown(problem)) {
                <p class="muted small">
                  We could not confirm whether it went through. Sending again is safe: it will not
                  go out twice.
                </p>
              }
            }
            <div class="actions">
              <button type="button" (click)="send()" [disabled]="busy()">
                {{ busy() ? 'Sending…' : 'Send ' + (draft.amount | amount) }}
              </button>
              <button type="button" class="secondary" (click)="edit()" [disabled]="busy()">
                Edit
              </button>
              <button type="button" class="link" (click)="cancel()" [disabled]="busy()">
                Cancel
              </button>
            </div>
            @if (draft.attempted) {
              <p class="muted small">
                Editing or cancelling now forgets this attempt. If it already went through, it will
                show in your <a routerLink="/history">history</a>.
              </p>
            }
          </section>
        }
      }
      @case ('done') {
        @if (result(); as result) {
          <section class="card confirm">
            <p class="success" role="status">Sent {{ sentAmount() | amount }} to {{ sentTo() }}.</p>
            @if (result.replayed) {
              <p class="muted small">It had already gone through, so it was not sent again.</p>
            }
            <p class="muted">Your balance is now {{ result.movement.balanceAfter | amount }}.</p>
            <div class="actions">
              <button type="button" (click)="another()">Send another</button>
              <a class="button secondary" routerLink="/">Home</a>
            </div>
          </section>
        }
      }
    }
  `,
})
export class Send {
  private readonly api = inject(Api);
  private readonly drafts = inject(Drafts);
  private readonly session = inject(SessionStore);

  readonly form = inject(FormBuilder).nonNullable.group({
    to: ['', Validators.required],
    amount: ['', Validators.required],
    description: ['', Validators.maxLength(140)],
  });

  /** A draft left from before a refresh takes the person straight back to confirming it. */
  readonly draft = signal<Draft<Transfer> | null>(this.drafts.find<Transfer>(TRANSFER_DRAFT));
  readonly step = signal<Step>(this.draft() ? 'confirm' : 'form');
  readonly busy = signal(false);
  readonly error = signal('');
  readonly problem = signal<Problem | null>(null);
  readonly result = signal<MovementResult | null>(null);
  readonly sentTo = signal('');
  readonly sentAmount = signal('');

  readonly message = problemMessage;
  readonly unknown = outcomeUnknown;

  /** Step 1 → 2: checks the amount and looks up who owns the alias. */
  review(): void {
    if (this.busy()) {
      return;
    }
    const { to, amount, description } = this.form.getRawValue();
    const alias = to.trim().toLowerCase();
    const normalized = normalizeAmount(amount);
    if (!alias) {
      this.error.set('Enter the alias of the person you are paying.');
      return;
    }
    if (normalized === null) {
      this.error.set('Enter an amount like 250 or 250.50.');
      return;
    }
    this.busy.set(true);
    this.error.set('');
    this.api.recipient(alias).subscribe({
      next: (recipient) => {
        const draft = this.drafts.start<Transfer>(TRANSFER_DRAFT, {
          to: recipient.alias,
          recipientName: recipient.name,
          amount: normalized,
          description: description.trim(),
        });
        this.draft.set(draft);
        this.problem.set(null);
        this.step.set('confirm');
        this.busy.set(false);
      },
      error: (error: unknown) => {
        const problem = toProblem(error);
        this.error.set(
          problem.code === 'not-found'
            ? `No wallet uses the alias ${alias}.`
            : problemMessage(problem),
        );
        this.busy.set(false);
      },
    });
  }

  /** Step 2 → 3. Every call for this draft carries the same idempotency key. */
  send(): void {
    const draft = this.draft();
    if (!draft || this.busy()) {
      return;
    }
    this.busy.set(true);
    this.problem.set(null);
    const attempted = this.drafts.markAttempted(TRANSFER_DRAFT, draft);
    this.draft.set(attempted);
    this.api
      .transfer(
        this.session.walletId(),
        { to: attempted.to, amount: attempted.amount, description: attempted.description },
        attempted.key,
      )
      .subscribe({
        next: (result) => {
          this.drafts.forget(TRANSFER_DRAFT);
          this.result.set(result);
          this.sentTo.set(attempted.recipientName);
          this.sentAmount.set(attempted.amount);
          this.step.set('done');
          this.busy.set(false);
        },
        error: (error: unknown) => {
          this.problem.set(toProblem(error));
          this.busy.set(false);
        },
      });
  }

  /** Back to the form with the same values; the next confirmation gets a new key. */
  edit(): void {
    const draft = this.draft();
    if (draft) {
      this.form.setValue({ to: draft.to, amount: draft.amount, description: draft.description });
    }
    this.forgetDraft();
    this.step.set('form');
  }

  cancel(): void {
    this.forgetDraft();
    this.form.reset();
    this.step.set('form');
  }

  another(): void {
    this.result.set(null);
    this.form.reset();
    this.step.set('form');
  }

  private forgetDraft(): void {
    this.drafts.forget(TRANSFER_DRAFT);
    this.draft.set(null);
    this.problem.set(null);
    this.error.set('');
  }
}
