import { formatAmount, formatSigned, isNegative, normalizeAmount } from './money';

describe('normalizeAmount', () => {
  it.each([
    ['250', '250.00'],
    ['250.5', '250.50'],
    ['250.55', '250.55'],
    [' 1,250.50 ', '1250.50'],
    ['007', '7.00'],
    ['0.01', '0.01'],
  ])('reads %j as %s', (typed, expected) => {
    expect(normalizeAmount(typed)).toBe(expected);
  });

  it.each(['', '0', '0.00', '-5', '1.005', 'abc', '1e3', '12.', '.5', '1234567890'])(
    'refuses %j',
    (typed) => {
      expect(normalizeAmount(typed)).toBeNull();
    },
  );
});

describe('formatAmount', () => {
  it.each([
    ['0.00', '$0.00'],
    ['5.00', '$5.00'],
    ['1234.5', '$1,234.50'],
    ['-1234567.89', '-$1,234,567.89'],
    ['1000000.00', '$1,000,000.00'],
  ])('shows %s as %s', (amount, shown) => {
    expect(formatAmount(amount)).toBe(shown);
  });

  it('keeps every digit of amounts too large for a JavaScript number', () => {
    expect(formatAmount('123456789012345678.91')).toBe('$123,456,789,012,345,678.91');
  });

  it('marks money that came in with a plus', () => {
    expect(formatSigned('20.00')).toBe('+$20.00');
    expect(formatSigned('-20.00')).toBe('-$20.00');
    expect(formatSigned('0.00')).toBe('$0.00');
    expect(isNegative('-0.01')).toBe(true);
    expect(isNegative('-0.00')).toBe(false);
  });
});
