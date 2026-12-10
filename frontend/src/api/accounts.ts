import { request } from './client';
import type { Account, AccountType, MiniStatement, Page, StatementLine } from './types';

export interface StatementQuery {
  from?: string; // yyyy-mm-dd, inclusive, in the bank's time zone
  to?: string;
  page?: number;
  size?: number;
}

const path = (accountNumber: string) => `/accounts/${encodeURIComponent(accountNumber)}`;

export const accountsApi = {
  list: () => request<Account[]>('/accounts'),
  get: (accountNumber: string) => request<Account>(path(accountNumber)),
  open: (type: AccountType) => request<Account>('/accounts', { method: 'POST', body: { type } }),
  close: (accountNumber: string) => request<Account>(`${path(accountNumber)}/close`, { method: 'POST' }),
  statement: (accountNumber: string, query: StatementQuery = {}) =>
    request<Page<StatementLine>>(`${path(accountNumber)}/transactions`, { query: { ...query } }),
  miniStatement: (accountNumber: string) => request<MiniStatement>(`${path(accountNumber)}/mini-statement`),
};
