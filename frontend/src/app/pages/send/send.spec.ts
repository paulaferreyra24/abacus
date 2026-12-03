import { provideHttpClient, withInterceptors } from '@angular/common/http';
import {
  HttpTestingController,
  TestRequest,
  provideHttpClientTesting,
} from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Movement } from '../../core/api';
import { authInterceptor } from '../../core/auth';
import { signInForTest } from '../../core/testing';
import { Send } from './send';

const TRANSFERS = '/api/wallets/w1/transfers';

const SENT: Movement = {
  transactionId: 't1',
  kind: 'TRANSFER',
  amount: '-250.50',
  balanceAfter: '749.50',
  currency: 'ARS',
  counterparty: 'bruno.diaz',
  description: 'Pizza',
  postedAt: '2026-12-03T15:00:00Z',
  refundOf: null,
};

/** US-11 AC3 and AC4, with the HTTP layer replaced by a controllable fake. */
describe('Send', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    sessionStorage.clear();
    signInForTest();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  async function open(): Promise<ComponentFixture<Send>> {
    const fixture = TestBed.createComponent(Send);
    await fixture.whenStable();
    return fixture;
  }

  async function review(fixture: ComponentFixture<Send>, amount = '250.5'): Promise<void> {
    fixture.componentInstance.form.setValue({ to: ' Bruno.Diaz ', amount, description: 'Pizza' });
    fixture.componentInstance.review();
    http.expectOne('/api/recipients/bruno.diaz').flush({ alias: 'bruno.diaz', name: 'Bruno Díaz' });
    await fixture.whenStable();
  }

  function button(fixture: ComponentFixture<Send>, label: string): HTMLButtonElement {
    const buttons = Array.from(
      (fixture.nativeElement as HTMLElement).querySelectorAll<HTMLButtonElement>('button'),
    );
    const found = buttons.find((b) => b.textContent?.trim().startsWith(label));
    if (!found) {
      throw new Error(
        `No button "${label}" in: ${buttons.map((b) => b.textContent?.trim()).join(', ')}`,
      );
    }
    return found;
  }

  function text(fixture: ComponentFixture<Send>): string {
    return (fixture.nativeElement as HTMLElement).textContent ?? '';
  }

  function created(request: TestRequest, replayed = false): void {
    request.flush(SENT, {
      status: replayed ? 200 : 201,
      statusText: replayed ? 'OK' : 'Created',
      headers: { 'Idempotent-Replayed': String(replayed) },
    });
  }

  it('shows the recipient name and the amount before anything is sent', async () => {
    const fixture = await open();

    await review(fixture);

    expect(text(fixture)).toContain('Bruno Díaz');
    expect(text(fixture)).toContain('$250.50');
    http.expectNone(TRANSFERS);
  });

  it('a double click sends one request', async () => {
    const fixture = await open();
    await review(fixture);
    const send = button(fixture, 'Send');

    send.click();
    send.click();

    const request = http.expectOne(TRANSFERS);
    expect(request.request.body).toEqual({
      to: 'bruno.diaz',
      amount: '250.50',
      description: 'Pizza',
    });
    expect(request.request.headers.get('Authorization')).toBe('Bearer test-token');
    created(request);
    await fixture.whenStable();
    expect(text(fixture)).toContain('Sent $250.50 to Bruno Díaz.');
  });

  it('a retry after a lost answer uses the same idempotency key', async () => {
    const fixture = await open();
    await review(fixture);

    button(fixture, 'Send').click();
    const first = http.expectOne(TRANSFERS);
    first.error(new ProgressEvent('error'));
    await fixture.whenStable();
    expect(text(fixture)).toContain('Sending again is safe');

    button(fixture, 'Send').click();
    const retry = http.expectOne(TRANSFERS);

    expect(retry.request.headers.get('Idempotency-Key')).toBe(
      first.request.headers.get('Idempotency-Key'),
    );
    created(retry, true);
    await fixture.whenStable();
    expect(text(fixture)).toContain('It had already gone through, so it was not sent again.');
  });

  it('after a refresh the same transfer comes back with the same key', async () => {
    const before = await open();
    await review(before);
    button(before, 'Send').click();
    const lost = http.expectOne(TRANSFERS);
    const key = lost.request.headers.get('Idempotency-Key');
    before.destroy();
    lost.error(new ProgressEvent('error'));

    const after = await open();

    expect(text(after)).toContain('Bruno Díaz');
    expect(text(after)).toContain('You already tried to send this');
    button(after, 'Send').click();
    const retry = http.expectOne(TRANSFERS);
    expect(retry.request.headers.get('Idempotency-Key')).toBe(key);
    created(retry, true);
  });

  it('a new transfer after it went through gets a new key', async () => {
    const fixture = await open();
    await review(fixture);
    button(fixture, 'Send').click();
    const first = http.expectOne(TRANSFERS);
    created(first);
    await fixture.whenStable();

    button(fixture, 'Send another').click();
    await fixture.whenStable();
    await review(fixture);
    button(fixture, 'Send').click();
    const second = http.expectOne(TRANSFERS);

    expect(second.request.headers.get('Idempotency-Key')).not.toBe(
      first.request.headers.get('Idempotency-Key'),
    );
    created(second);
  });

  it('editing makes it a new intention with a new key', async () => {
    const fixture = await open();
    await review(fixture);
    const firstKey = fixture.componentInstance.draft()?.key;

    button(fixture, 'Edit').click();
    await fixture.whenStable();
    expect(fixture.componentInstance.form.getRawValue().amount).toBe('250.50');
    await review(fixture, '300');

    expect(fixture.componentInstance.draft()?.key).not.toBe(firstKey);
    expect(text(fixture)).toContain('$300.00');
  });

  it('a refusal stays on the confirmation with the reason', async () => {
    const fixture = await open();
    await review(fixture);

    button(fixture, 'Send').click();
    http
      .expectOne(TRANSFERS)
      .flush(
        { code: 'insufficient-funds', detail: 'Insufficient funds' },
        { status: 422, statusText: 'Unprocessable' },
      );
    await fixture.whenStable();

    expect(text(fixture)).toContain("You don't have enough money for this.");
    expect(text(fixture)).not.toContain('Sending again is safe');
  });

  it('refuses amounts it cannot send and unknown aliases', async () => {
    const fixture = await open();
    const send = fixture.componentInstance;

    send.form.setValue({ to: 'bruno.diaz', amount: '1.005', description: '' });
    send.review();
    expect(send.error()).toBe('Enter an amount like 250 or 250.50.');

    send.form.setValue({ to: 'nobody.here', amount: '1', description: '' });
    send.review();
    http
      .expectOne('/api/recipients/nobody.here')
      .flush({ code: 'not-found', detail: 'No wallet' }, { status: 404, statusText: 'Not Found' });
    expect(send.error()).toBe('No wallet uses the alias nobody.here.');
    expect(send.step()).toBe('form');
  });
});
