import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Api, Movement } from '../../core/api';
import { Draft, Drafts } from '../../core/drafts';
import { formatAmount, normalizeAmount } from '../../core/money';
import { outcomeUnknown, problemMessage, toProblem, toProblemFromBlob } from '../../core/problem';
import { SessionStore } from '../../core/session';
import { AmountPipe } from '../../shared/amount';
import { MovementList } from '../../shared/movement-list';

interface Refund {
  transfer: string;
  counterparty: string;
  received: string;
  amount: string;
}

const REFUND_DRAFT = 'refund-draft';

/** The whole history, page by page; refunds of received transfers; monthly CSV statements. */
@Component({
  selector: 'app-history',
  imports: [AmountPipe, FormsModule, MovementList],
  template: `
    <h1>History</h1>

    <section class="card">
      <h2>Monthly statement</h2>
      <form class="inline" (ngSubmit)="download()">
        <label class="grow">
          <span class="sr-only">Month</span>
          <input type="month" name="month" [(ngModel)]="month" [max]="thisMonth" required />
        </label>
        <button type="submit" class="secondary" [disabled]="downloading()">
          {{ downloading() ? 'Preparing…' : 'Download CSV' }}
        </button>
      </form>
      @if (statementError()) {
        <p class="error" role="alert">{{ statementError() }}</p>
      }
    </section>

    @if (refund(); as refund) {
      <section class="card" aria-label="Refund">
        <h2>Refund to {{ refund.counterparty }}</h2>
        <p class="muted small">You received {{ refund.received | amount }}.</p>
        @if (refund.attempted) {
          <p class="notice">
            You already tried this refund. Trying again is safe: it will not go out twice.
          </p>
        }
        <form class="inline" (ngSubmit)="sendRefund()">
          <label class="grow">
            <span class="sr-only">Amount to refund</span>
            <input
              name="refundAmount"
              inputmode="decimal"
              [(ngModel)]="refundAmount"
              [disabled]="busy() || refund.attempted"
            />
          </label>
          <button type="submit" [disabled]="busy()">{{ busy() ? 'Refunding…' : 'Refund' }}</button>
          <button type="button" class="link" (click)="closeRefund()" [disabled]="busy()">
            Cancel
          </button>
        </form>
        @if (refundError()) {
          <p class="error" role="alert">{{ refundError() }}</p>
        }
      </section>
    }
    @if (notice()) {
      <p class="success" role="status">{{ notice() }}</p>
    }

    <section class="card">
      <app-movement-list [movements]="items()" [refundable]="true" (refund)="openRefund($event)" />
      @if (error()) {
        <p class="error" role="alert">{{ error() }}</p>
      }
      @if (cursor()) {
        <button type="button" class="secondary" (click)="more()" [disabled]="loading()">
          {{ loading() ? 'Loading…' : 'Load more' }}
        </button>
      }
    </section>
  `,
})
export class History {
  private readonly api = inject(Api);
  private readonly drafts = inject(Drafts);
  private readonly wallet = inject(SessionStore).walletId();

  readonly items = signal<Movement[]>([]);
  readonly cursor = signal<string | null>(null);
  readonly loading = signal(false);
  readonly error = signal('');
  readonly notice = signal('');

  /** Statement months are Buenos Aires months (ADR-0008); this is a good-enough default. */
  readonly thisMonth = new Date().toISOString().slice(0, 7);
  month = this.thisMonth;
  readonly downloading = signal(false);
  readonly statementError = signal('');

  readonly refund = signal<Draft<Refund> | null>(this.drafts.find<Refund>(REFUND_DRAFT));
  refundAmount = this.refund()?.amount ?? '';
  readonly busy = signal(false);
  readonly refundError = signal('');

  constructor() {
    this.more();
  }

  more(): void {
    this.loading.set(true);
    this.api.movements(this.wallet, { before: this.cursor() ?? undefined }).subscribe({
      next: (page) => {
        this.items.update((items) => [...items, ...page.items]);
        this.cursor.set(page.nextCursor);
        this.loading.set(false);
      },
      error: (error: unknown) => {
        this.error.set(problemMessage(toProblem(error)));
        this.loading.set(false);
      },
    });
  }

  openRefund(movement: Movement): void {
    if (this.refund()?.attempted) {
      return;
    }
    this.notice.set('');
    this.refundError.set('');
    this.refundAmount = movement.amount;
    // Not a stored draft yet: the key is created when the person presses Refund.
    this.refund.set({
      transfer: movement.transactionId,
      counterparty: movement.counterparty ?? '',
      received: movement.amount,
      amount: movement.amount,
      key: '',
      attempted: false,
    });
  }

  closeRefund(): void {
    this.drafts.forget(REFUND_DRAFT);
    this.refund.set(null);
    this.refundError.set('');
  }

  /** The key is fixed when the person first presses Refund, and kept until the API answers. */
  sendRefund(): void {
    const current = this.refund();
    if (!current || this.busy()) {
      return;
    }
    let draft = current;
    if (!draft.attempted) {
      const amount = normalizeAmount(this.refundAmount);
      if (amount === null) {
        this.refundError.set('Enter an amount like 100 or 20.50.');
        return;
      }
      draft = this.drafts.start<Refund>(REFUND_DRAFT, {
        transfer: draft.transfer,
        counterparty: draft.counterparty,
        received: draft.received,
        amount,
      });
    }
    const attempted = this.drafts.markAttempted(REFUND_DRAFT, draft);
    this.refund.set(attempted);
    this.busy.set(true);
    this.refundError.set('');
    this.api
      .refund(
        this.wallet,
        { transfer: attempted.transfer, amount: attempted.amount, description: '' },
        attempted.key,
      )
      .subscribe({
        next: () => {
          this.drafts.forget(REFUND_DRAFT);
          this.refund.set(null);
          this.busy.set(false);
          this.notice.set(
            `Refunded ${formatAmount(attempted.amount)} to ${attempted.counterparty}.`,
          );
          this.items.set([]);
          this.cursor.set(null);
          this.more();
        },
        error: (error: unknown) => {
          const problem = toProblem(error);
          if (!outcomeUnknown(problem)) {
            // Refused: nothing moved, so the person may change the amount and try again.
            this.drafts.forget(REFUND_DRAFT);
            this.refund.set({ ...attempted, attempted: false });
          }
          this.refundError.set(problemMessage(problem));
          this.busy.set(false);
        },
      });
  }

  download(): void {
    if (!/^\d{4}-\d{2}$/.test(this.month) || this.downloading()) {
      this.statementError.set('Choose a month.');
      return;
    }
    const month = this.month;
    this.downloading.set(true);
    this.statementError.set('');
    this.api.statement(this.wallet, month).subscribe({
      next: (csv) => {
        const url = URL.createObjectURL(csv);
        const link = document.createElement('a');
        link.href = url;
        link.download = `abacus-statement-${month}.csv`;
        link.click();
        URL.revokeObjectURL(url);
        this.downloading.set(false);
      },
      error: (error: unknown) => {
        void toProblemFromBlob(error).then((problem) => {
          this.statementError.set(problemMessage(problem));
          this.downloading.set(false);
        });
      },
    });
  }
}
