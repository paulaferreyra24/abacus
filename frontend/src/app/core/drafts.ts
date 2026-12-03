import { Injectable } from '@angular/core';
import { STORAGE_PREFIX } from './session';

/** A movement the person decided on, with the one idempotency key every attempt will use. */
export type Draft<T> = T & {
  key: string;
  /** Whether a request was already sent; then its outcome may be unknown. */
  attempted: boolean;
};

/**
 * Remembers each intended movement and its idempotency key in `sessionStorage` until the API
 * confirms it (ADR-0009, US-11 AC4). A second click, a retry after a network error or the same
 * screen after a refresh all reuse the key, so the API replays instead of moving money twice.
 */
@Injectable({ providedIn: 'root' })
export class Drafts {
  /** Starts a new intention with a fresh key, replacing any earlier draft with that name. */
  start<T extends object>(name: string, value: T): Draft<T> {
    const draft: Draft<T> = { ...value, key: crypto.randomUUID(), attempted: false };
    this.save(name, draft);
    return draft;
  }

  find<T extends object>(name: string): Draft<T> | null {
    const stored = sessionStorage.getItem(STORAGE_PREFIX + name);
    if (stored === null) {
      return null;
    }
    try {
      return JSON.parse(stored) as Draft<T>;
    } catch {
      this.forget(name);
      return null;
    }
  }

  /** Records that a request for this draft left the browser. */
  markAttempted<T extends object>(name: string, draft: Draft<T>): Draft<T> {
    const attempted = { ...draft, attempted: true };
    this.save(name, attempted);
    return attempted;
  }

  forget(name: string): void {
    sessionStorage.removeItem(STORAGE_PREFIX + name);
  }

  private save(name: string, draft: object): void {
    sessionStorage.setItem(STORAGE_PREFIX + name, JSON.stringify(draft));
  }
}
