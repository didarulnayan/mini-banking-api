/*
 * Client-side checks that mirror the backend's rules, so people get instant feedback.
 * The server still validates everything: these only save a round trip.
 */

/** Same rule as the backend: 13 digits, not starting with 0, with a Luhn check digit at the end. */
export function isValidAccountNumber(value: string): boolean {
  if (!/^[1-9]\d{12}$/.test(value)) return false;
  let sum = 0;
  for (let i = 0; i < value.length; i++) {
    let digit = Number(value[value.length - 1 - i]);
    if (i % 2 === 1) {
      digit *= 2;
      if (digit > 9) digit -= 9;
    }
    sum += digit;
  }
  return sum % 10 === 0;
}

/** Removes spaces people type or paste when copying a grouped account number. */
export const normalizeAccountNumber = (value: string) => value.replace(/\s+/g, '');

export const MIN_AMOUNT = 0.01;
export const MAX_AMOUNT = 1_000_000_000;

/** Returns an error message, or null when the amount text is valid. */
export function validateAmount(text: string, options: { max?: number; maxLabel?: string } = {}): string | null {
  const value = text.trim();
  if (!value) return 'Enter an amount';
  if (!/^\d{1,10}(\.\d{0,2})?$/.test(value)) {
    return /\.\d{3,}$/.test(value) ? 'Use at most 2 decimal places' : 'Enter a valid amount, e.g. 1500.00';
  }
  const amount = Number(value);
  if (amount < MIN_AMOUNT) return 'Amount must be at least 0.01';
  if (amount > MAX_AMOUNT) return 'Amount is too large';
  if (options.max !== undefined && amount > options.max) return options.maxLabel ?? 'Amount is too large';
  return null;
}

export function validateEmail(value: string): string | null {
  if (!value.trim()) return 'Enter your email address';
  return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value.trim()) ? null : 'Enter a valid email address';
}

/** Mirrors RegisterRequest: 8-72 characters with upper case, lower case and a digit. */
export function passwordChecks(password: string) {
  return [
    { label: 'At least 8 characters', ok: password.length >= 8 && password.length <= 72 },
    { label: 'An upper-case letter', ok: /[A-Z]/.test(password) },
    { label: 'A lower-case letter', ok: /[a-z]/.test(password) },
    { label: 'A number', ok: /\d/.test(password) },
  ];
}
