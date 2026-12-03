import { TestBed } from '@angular/core/testing';
import { Movement } from '../core/api';
import { MovementList } from './movement-list';

function movement(overrides: Partial<Movement>): Movement {
  return {
    transactionId: crypto.randomUUID(),
    kind: 'TRANSFER',
    amount: '20.00',
    balanceAfter: '20.00',
    currency: 'ARS',
    counterparty: 'bruno.diaz',
    description: '',
    postedAt: new Date().toISOString(),
    refundOf: null,
    ...overrides,
  };
}

describe('MovementList', () => {
  async function render(movements: Movement[]): Promise<HTMLElement> {
    const fixture = TestBed.createComponent(MovementList);
    fixture.componentRef.setInput('movements', movements);
    fixture.componentRef.setInput('refundable', true);
    await fixture.whenStable();
    return fixture.nativeElement as HTMLElement;
  }

  it('describes each movement from the wallet point of view', async () => {
    const page = await render([
      movement({ amount: '-250.50', description: 'Pizza' }),
      movement({ amount: '20.00' }),
      movement({ kind: 'REFUND', amount: '10.00' }),
      movement({ kind: 'TOP_UP', amount: '1000.00', counterparty: null, description: 'Top-up' }),
    ]);

    const titles = Array.from(page.querySelectorAll('.title')).map((t) => t.textContent?.trim());
    expect(titles).toEqual([
      'Sent to bruno.diaz',
      'Received from bruno.diaz',
      'Refund from bruno.diaz',
      'Top-up',
    ]);
    expect(page.textContent).toContain('-$250.50');
    expect(page.textContent).toContain('+$1,000.00');
  });

  it('offers a refund only on transfers received in the last 30 days', async () => {
    const old = new Date(Date.now() - 31 * 24 * 60 * 60 * 1000).toISOString();
    const page = await render([
      movement({ amount: '20.00' }),
      movement({ amount: '-20.00' }),
      movement({ amount: '20.00', postedAt: old }),
      movement({ kind: 'REFUND', amount: '5.00' }),
    ]);

    const rows = Array.from(page.querySelectorAll('li'));
    expect(rows.map((row) => row.querySelector('button') !== null)).toEqual([
      true,
      false,
      false,
      false,
    ]);
  });

  it('says so when there is nothing yet', async () => {
    const page = await render([]);

    expect(page.textContent).toContain('No movements yet');
  });
});
