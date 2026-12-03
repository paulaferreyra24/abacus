import { DatePipe } from '@angular/common';
import { Component, input, output } from '@angular/core';
import { Movement } from '../core/api';
import { isNegative } from '../core/money';
import { AmountPipe } from './amount';

/** Movements newest first, as the API returns them. */
@Component({
  selector: 'app-movement-list',
  imports: [AmountPipe, DatePipe],
  template: `
    @if (movements().length === 0) {
      <p class="muted">No movements yet. Top up your wallet to get started.</p>
    } @else {
      <ul class="movements">
        @for (movement of movements(); track movement.transactionId) {
          <li>
            <div class="what">
              <span class="title">{{ title(movement) }}</span>
              <span class="muted small">
                {{ movement.postedAt | date: 'MMM d, y, HH:mm' }}
                @if (movement.description && movement.kind !== 'TOP_UP') {
                  · {{ movement.description }}
                }
              </span>
            </div>
            <div class="numbers">
              <span class="amount" [class.out]="out(movement)" [class.in]="!out(movement)">
                {{ movement.amount | amount: 'signed' }}
              </span>
              <span class="muted small">Balance {{ movement.balanceAfter | amount }}</span>
              @if (refundable() && canRefund(movement)) {
                <button type="button" class="link small" (click)="refund.emit(movement)">
                  Refund
                </button>
              }
            </div>
          </li>
        }
      </ul>
    }
  `,
})
export class MovementList {
  readonly movements = input.required<Movement[]>();
  /** Whether to offer refunds on transfers received in the last 30 days. */
  readonly refundable = input(false);
  readonly refund = output<Movement>();

  out(movement: Movement): boolean {
    return isNegative(movement.amount);
  }

  title(movement: Movement): string {
    switch (movement.kind) {
      case 'TOP_UP':
        return 'Top-up';
      case 'TRANSFER':
        return this.out(movement)
          ? `Sent to ${movement.counterparty}`
          : `Received from ${movement.counterparty}`;
      case 'REFUND':
        return this.out(movement)
          ? `Refund to ${movement.counterparty}`
          : `Refund from ${movement.counterparty}`;
    }
  }

  /** The API decides; this only hides the button where it would surely say no. */
  canRefund(movement: Movement, now: number = Date.now()): boolean {
    const thirtyDays = 30 * 24 * 60 * 60 * 1000;
    return (
      movement.kind === 'TRANSFER' &&
      !this.out(movement) &&
      now - Date.parse(movement.postedAt) < thirtyDays
    );
  }
}
