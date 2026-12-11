import { ApiError } from '../api/client';
import { formatMoney } from './format';

/*
 * Turns API errors into sentences a customer understands. The backend already sends a readable
 * "detail"; we only override codes where we can say something more helpful.
 */
const MESSAGES: Record<string, string> = {
  INVALID_CREDENTIALS: 'That email and password combination is not right.',
  USER_DISABLED: 'This profile has been disabled. Please contact the bank.',
  EMAIL_ALREADY_REGISTERED: 'An account with this email already exists. Try signing in instead.',
  INSUFFICIENT_FUNDS: 'There is not enough money in this account for that amount.',
  ACCOUNT_FROZEN: 'This account is frozen, so money cannot move in or out of it.',
  ACCOUNT_CLOSED: 'This account is closed.',
  DESTINATION_ACCOUNT_NOT_FOUND: 'We could not find an account with that number. Check it and try again.',
  DESTINATION_ACCOUNT_UNAVAILABLE: 'The receiving account cannot accept money right now.',
  SAME_ACCOUNT_TRANSFER: 'Choose a different account to send money to.',
  ACCOUNT_LIMIT_REACHED: 'You already have the maximum number of open accounts.',
  ACCOUNT_BALANCE_NOT_ZERO: 'Move the remaining balance out before closing this account.',
  IDEMPOTENCY_KEY_REUSED: 'This request was already used for a different payment. Start again.',
  UNAUTHORIZED: 'Your session has ended. Please sign in again.',
  FORBIDDEN: 'You do not have permission to do that.',
  INTERNAL_ERROR: 'Something went wrong on our side. Nothing was charged. Please try again.',
};

export function errorMessage(error: unknown): string {
  if (error instanceof ApiError) {
    if (error.code === 'DAILY_LIMIT_EXCEEDED' && typeof error.details.remainingToday === 'number') {
      return `This would go over the daily transfer limit. You can still send ${formatMoney(error.details.remainingToday)} today.`;
    }
    if (error.code === 'TOO_MANY_LOGIN_ATTEMPTS') {
      const seconds = typeof error.details.retryAfterSeconds === 'number' ? error.details.retryAfterSeconds : 900;
      const minutes = Math.max(1, Math.ceil(seconds / 60));
      return `Too many unsuccessful sign-in attempts. For your security, please wait ${minutes} ${minutes === 1 ? 'minute' : 'minutes'} and try again.`;
    }
    return MESSAGES[error.code] ?? error.message;
  }
  return 'Something went wrong. Please try again.';
}

/** Field errors from a 400 VALIDATION_ERROR, so forms can show them under the right input. */
export function fieldErrors(error: unknown): Record<string, string> {
  return error instanceof ApiError ? error.fieldErrors : {};
}
