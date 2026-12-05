import { Injectable, computed, signal } from '@angular/core';
import { SessionResponse, User } from './api';

/** What the app remembers about the signed-in person. */
export interface SessionData {
  token: string;
  expiresAt: string;
  user: User;
  walletId: string;
}

const KEY = 'abacus.session';

/** Matches TryDemo.EMAIL_DOMAIN in the API. */
const DEMO_EMAIL_DOMAIN = '@demo.abacus.invalid';

/** Every key this app writes, so signing out can forget all of them. */
export const STORAGE_PREFIX = 'abacus.';

/**
 * The access token and who it belongs to, kept in `sessionStorage` (ADR-0009): it survives a
 * refresh, not closing the tab, and is not shared between tabs.
 */
@Injectable({ providedIn: 'root' })
export class SessionStore {
  private readonly data = signal<SessionData | null>(load());

  readonly current = this.data.asReadonly();
  readonly signedIn = computed(() => this.data() !== null);
  /** A demo wallet (US-12): its owner is a made-up visitor whose email ends in this domain. */
  readonly demo = computed(() => this.data()?.user.email.endsWith(DEMO_EMAIL_DOMAIN) ?? false);

  start(response: SessionResponse): void {
    const data: SessionData = {
      token: response.accessToken,
      expiresAt: response.expiresAt,
      user: response.user,
      walletId: response.wallet.id,
    };
    sessionStorage.setItem(KEY, JSON.stringify(data));
    this.data.set(data);
  }

  /** The token, or `null` when signed out or expired (which also signs out). */
  token(now: number = Date.now()): string | null {
    const data = this.data();
    if (data === null) {
      return null;
    }
    if (Date.parse(data.expiresAt) <= now) {
      this.end();
      return null;
    }
    return data.token;
  }

  /** The signed-in wallet's id. Only call it behind the signed-in guard. */
  walletId(): string {
    const data = this.data();
    if (data === null) {
      throw new Error('Not signed in');
    }
    return data.walletId;
  }

  /** Signs out: forgets the token and every draft this tab kept. */
  end(): void {
    for (let i = sessionStorage.length - 1; i >= 0; i--) {
      const key = sessionStorage.key(i);
      if (key?.startsWith(STORAGE_PREFIX)) {
        sessionStorage.removeItem(key);
      }
    }
    this.data.set(null);
  }
}

function load(): SessionData | null {
  const stored = sessionStorage.getItem(KEY);
  if (stored === null) {
    return null;
  }
  try {
    return JSON.parse(stored) as SessionData;
  } catch {
    sessionStorage.removeItem(KEY);
    return null;
  }
}
