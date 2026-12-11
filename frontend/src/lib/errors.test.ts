import { ApiError } from '../api/client';
import { errorMessage } from './errors';

it('tells the user how long to wait after too many sign-in attempts', () => {
  const error = new ApiError(429, 'TOO_MANY_LOGIN_ATTEMPTS', 'Too many', {}, { retryAfterSeconds: 61 });
  expect(errorMessage(error)).toBe('Too many unsuccessful sign-in attempts. For your security, please wait 2 minutes and try again.');
});

it('shows the remaining daily limit', () => {
  const error = new ApiError(422, 'DAILY_LIMIT_EXCEEDED', 'Limit', {}, { remainingToday: 1500 });
  expect(errorMessage(error)).toContain('৳1,500.00');
});

it("falls back to the server's message for codes without custom copy", () => {
  expect(errorMessage(new ApiError(404, 'ACCOUNT_NOT_FOUND', 'Account not found'))).toBe('Account not found');
});
