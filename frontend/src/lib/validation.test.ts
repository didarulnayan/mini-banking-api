import { isValidAccountNumber, normalizeAccountNumber, passwordChecks, validateAmount } from './validation';

describe('isValidAccountNumber', () => {
  it('accepts 13-digit numbers with a correct Luhn check digit', () => {
    expect(isValidAccountNumber('1234567890128')).toBe(true);
    expect(isValidAccountNumber('9876543210987')).toBe(true);
  });
  it('rejects a wrong check digit, a leading zero and wrong lengths', () => {
    expect(isValidAccountNumber('1234567890123')).toBe(false);
    expect(isValidAccountNumber('0234567890128')).toBe(false);
    expect(isValidAccountNumber('123456789012')).toBe(false);
  });
  it('detects two swapped neighbouring digits', () => {
    expect(isValidAccountNumber('1234567890218')).toBe(false);
  });
  it('normalizes pasted, grouped numbers', () => {
    expect(normalizeAccountNumber('1234 5678 9012 8')).toBe('1234567890128');
  });
});

describe('validateAmount', () => {
  it('accepts up to two decimal places', () => {
    expect(validateAmount('1500')).toBeNull();
    expect(validateAmount('0.01')).toBeNull();
    expect(validateAmount('19.9')).toBeNull();
  });
  it('explains what is wrong', () => {
    expect(validateAmount('')).toBe('Enter an amount');
    expect(validateAmount('1.234')).toBe('Use at most 2 decimal places');
    expect(validateAmount('0')).toBe('Amount must be at least 0.01');
    expect(validateAmount('abc')).toMatch(/valid amount/);
  });
  it('applies a maximum such as the available balance', () => {
    expect(validateAmount('500', { max: 400, maxLabel: 'Too much' })).toBe('Too much');
    expect(validateAmount('400', { max: 400 })).toBeNull();
  });
});

describe('passwordChecks', () => {
  it('mirrors the backend password rule', () => {
    expect(passwordChecks('Str0ngPassw0rd').every((c) => c.ok)).toBe(true);
    expect(passwordChecks('weakpass').filter((c) => !c.ok).map((c) => c.label)).toEqual(['An upper-case letter', 'A number']);
  });
});
