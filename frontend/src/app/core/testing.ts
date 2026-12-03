import { SessionData } from './session';

/** A signed-in session as `sessionStorage` would hold it, for tests. */
export function signInForTest(overrides: Partial<SessionData> = {}): SessionData {
  const session: SessionData = {
    token: 'test-token',
    expiresAt: new Date(Date.now() + 60 * 60 * 1000).toISOString(),
    user: { id: 'u1', name: 'Ana Gómez', email: 'ana@example.com' },
    walletId: 'w1',
    ...overrides,
  };
  sessionStorage.setItem('abacus.session', JSON.stringify(session));
  return session;
}
