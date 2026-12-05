import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';

/** Response shapes of the Abacus API. Amounts are strings with two decimals (ADR-0002). */

export interface User {
  id: string;
  name: string;
  email: string;
}

export interface Wallet {
  id: string;
  alias: string;
  balance: string;
  currency: string;
}

export interface SessionResponse {
  accessToken: string;
  tokenType: string;
  expiresAt: string;
  user: User;
  wallet: Wallet;
}

export interface Profile {
  user: User;
  wallet: Wallet;
}

export type MovementKind = 'TOP_UP' | 'TRANSFER' | 'REFUND';

export interface Movement {
  transactionId: string;
  kind: MovementKind;
  amount: string;
  balanceAfter: string;
  currency: string;
  counterparty: string | null;
  description: string;
  postedAt: string;
  refundOf: string | null;
}

export interface MovementPage {
  items: Movement[];
  nextCursor: string | null;
}

export interface Recipient {
  alias: string;
  name: string;
}

/** A movement the API created now, or replayed for a retry with the same key. */
export interface MovementResult {
  movement: Movement;
  replayed: boolean;
}

/** Typed calls to the API. Authentication is added by the interceptor. */
@Injectable({ providedIn: 'root' })
export class Api {
  private readonly http = inject(HttpClient);

  signUp(name: string, email: string, password: string): Observable<SessionResponse> {
    return this.http.post<SessionResponse>('/api/auth/sign-up', { name, email, password });
  }

  signIn(email: string, password: string): Observable<SessionResponse> {
    return this.http.post<SessionResponse>('/api/auth/sign-in', { email, password });
  }

  /** US-12: a demo wallet of one's own, without an account. */
  demo(): Observable<SessionResponse> {
    return this.http.post<SessionResponse>('/api/demo', {});
  }

  me(): Observable<Profile> {
    return this.http.get<Profile>('/api/me');
  }

  movements(
    wallet: string,
    options: { before?: string; limit?: number } = {},
  ): Observable<MovementPage> {
    const params: Record<string, string> = {};
    if (options.before) {
      params['before'] = options.before;
    }
    if (options.limit) {
      params['limit'] = String(options.limit);
    }
    return this.http.get<MovementPage>(`/api/wallets/${wallet}/movements`, { params });
  }

  recipient(alias: string): Observable<Recipient> {
    return this.http.get<Recipient>(`/api/recipients/${encodeURIComponent(alias)}`);
  }

  changeAlias(wallet: string, alias: string): Observable<Wallet> {
    return this.http.patch<Wallet>(`/api/wallets/${wallet}/alias`, { alias });
  }

  topUp(wallet: string, amount: string, key: string): Observable<MovementResult> {
    return this.move(`/api/wallets/${wallet}/top-ups`, { amount }, key);
  }

  transfer(
    wallet: string,
    body: { to: string; amount: string; description: string },
    key: string,
  ): Observable<MovementResult> {
    return this.move(`/api/wallets/${wallet}/transfers`, body, key);
  }

  refund(
    wallet: string,
    body: { transfer: string; amount: string; description: string },
    key: string,
  ): Observable<MovementResult> {
    return this.move(`/api/wallets/${wallet}/refunds`, body, key);
  }

  /** The CSV statement for a month (`YYYY-MM`), as a file to save. */
  statement(wallet: string, month: string): Observable<Blob> {
    return this.http.get(`/api/wallets/${wallet}/statements/${month}`, { responseType: 'blob' });
  }

  private move(url: string, body: object, key: string): Observable<MovementResult> {
    const headers = new HttpHeaders({ 'Idempotency-Key': key });
    return this.http.post<Movement>(url, body, { headers, observe: 'response' }).pipe(
      map((response) => ({
        movement: response.body as Movement,
        replayed: response.headers.get('Idempotent-Replayed') === 'true',
      })),
    );
  }
}
