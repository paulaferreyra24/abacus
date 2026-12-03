/**
 * Money stays a string from the API to the screen (ADR-0002, ADR-0009): these helpers only
 * check and rearrange characters, they never turn an amount into a JavaScript number.
 */

/** What a person may type: whole units and up to two decimals, e.g. `250`, `250.5`, `1250.50`. */
const TYPED_AMOUNT = /^\d{1,9}(\.\d{1,2})?$/;

/**
 * Turns typed text into the API's format with exactly two decimals, or `null` if it is not a
 * positive amount. Commas used as thousands separators are accepted and dropped.
 */
export function normalizeAmount(input: string): string | null {
  const text = input.trim().replaceAll(',', '');
  if (!TYPED_AMOUNT.test(text)) {
    return null;
  }
  const [units, cents = ''] = text.split('.');
  const amount = `${units.replace(/^0+(?=\d)/, '')}.${cents.padEnd(2, '0')}`;
  return amount === '0.00' ? null : amount;
}

/** `-1234.5` → `-$1,234.50`. */
export function formatAmount(amount: string): string {
  const negative = amount.startsWith('-');
  const [units, cents = ''] = amount.replace(/^[-+]/, '').split('.');
  const grouped = units.replace(/\B(?=(\d{3})+(?!\d))/g, ',');
  return `${negative ? '-' : ''}$${grouped}.${cents.padEnd(2, '0')}`;
}

/** Like {@link formatAmount}, with a `+` on money that came in. */
export function formatSigned(amount: string): string {
  return amount.startsWith('-') || isZero(amount)
    ? formatAmount(amount)
    : `+${formatAmount(amount)}`;
}

export function isNegative(amount: string): boolean {
  return amount.startsWith('-') && !isZero(amount);
}

function isZero(amount: string): boolean {
  return /^[-+]?0+(\.0+)?$/.test(amount);
}
