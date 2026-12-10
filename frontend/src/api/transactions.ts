import { request, requestWithHeaders } from './client';
import type { AmountRequest, Transaction, TransactionResult, TransferRequest } from './types';

/*
 * Every money-moving call needs an Idempotency-Key header. The caller creates one key per
 * confirmed action and re-sends the same key if it retries, so a retry can never charge twice.
 */
async function move(path: string, body: unknown, idempotencyKey: string): Promise<TransactionResult> {
  const { data, headers } = await requestWithHeaders<Transaction>(path, {
    method: 'POST',
    body,
    headers: { 'Idempotency-Key': idempotencyKey },
  });
  return { transaction: data, replayed: headers.get('Idempotent-Replayed') === 'true' };
}

const accountPath = (n: string) => `/accounts/${encodeURIComponent(n)}`;

export const transactionsApi = {
  deposit: (accountNumber: string, body: AmountRequest, key: string) =>
    move(`${accountPath(accountNumber)}/deposit`, body, key),
  withdraw: (accountNumber: string, body: AmountRequest, key: string) =>
    move(`${accountPath(accountNumber)}/withdraw`, body, key),
  transfer: (body: TransferRequest, key: string) => move('/transfers', body, key),
  get: (reference: string) => request<Transaction>(`/transactions/${encodeURIComponent(reference)}`),
};
