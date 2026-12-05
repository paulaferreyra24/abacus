import { HttpErrorResponse } from '@angular/common/http';

/** An RFC 9457 problem as the API sends it, or a stand-in when the API could not be reached. */
export interface Problem {
  status: number;
  code: string;
  detail: string;
}

/** Codes whose API detail is less helpful to a person than a sentence of our own. */
const MESSAGES: Readonly<Record<string, string>> = {
  network: 'Could not reach Abacus. Check your connection and try again.',
  unauthenticated: 'Your session ended. Please sign in again.',
  'invalid-credentials': 'Email or password is incorrect.',
  'email-taken': 'There is already an account with this email. Try signing in.',
  'alias-taken': 'Someone already uses that alias. Try another one.',
  'insufficient-funds': "You don't have enough money for this.",
  'same-account': "That alias is yours. You can't send money to yourself.",
  'not-found': 'Nothing found with that alias or id.',
  'not-refundable': 'Only transfers you received can be refunded.',
  'demo-busy': 'Many people tried the demo in the last hour. Try again later, or create a wallet.',
  'refund-window-closed':
    'Transfers can be refunded for 30 days. Send the money back as a new transfer.',
};

/** Reads whatever an HTTP call failed with as a {@link Problem}. */
export function toProblem(error: unknown): Problem {
  if (error instanceof HttpErrorResponse) {
    if (error.status === 0) {
      return { status: 0, code: 'network', detail: MESSAGES['network'] };
    }
    const body: unknown = error.error;
    if (isProblemBody(body)) {
      return { status: error.status, code: body.code, detail: body.detail ?? '' };
    }
    return { status: error.status, code: `http-${error.status}`, detail: error.message };
  }
  return { status: 0, code: 'unexpected', detail: String(error) };
}

/** Like {@link toProblem}, for calls that asked for a Blob: the problem body arrives as one too. */
export async function toProblemFromBlob(error: unknown): Promise<Problem> {
  if (error instanceof HttpErrorResponse && error.error instanceof Blob) {
    try {
      const body: unknown = JSON.parse(await error.error.text());
      if (isProblemBody(body)) {
        return { status: error.status, code: body.code, detail: body.detail ?? '' };
      }
    } catch {
      // Not JSON: fall through to the generic reading.
    }
  }
  return toProblem(error);
}

/** A sentence for the person in front of the screen. */
export function problemMessage(problem: Problem): string {
  return MESSAGES[problem.code] ?? (problem.detail || 'Something went wrong. Please try again.');
}

/**
 * Whether the request may have reached the API without us seeing the answer. Then the same
 * request must be retried with the same idempotency key, never edited into a new one.
 */
export function outcomeUnknown(problem: Problem): boolean {
  return problem.status === 0 || problem.status >= 500;
}

function isProblemBody(body: unknown): body is { code: string; detail?: string } {
  return (
    typeof body === 'object' &&
    body !== null &&
    typeof (body as { code?: unknown }).code === 'string'
  );
}
