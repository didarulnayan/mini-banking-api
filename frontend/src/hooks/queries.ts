import { useQueries, useQuery } from '@tanstack/react-query';
import { accountsApi, type StatementQuery } from '../api/accounts';
import { adminApi, type AdminAccountQuery, type AdminTransactionQuery, type AuditQuery } from '../api/admin';
import { transactionsApi } from '../api/transactions';
import type { AccountLines } from '../lib/activity';
import { addDays, todayBusinessDate } from '../lib/format';

/*
 * Server data lives in TanStack Query's cache, not in component state. Each hook names its
 * data with a query key; after a payment we "invalidate" the keys that changed and every
 * screen showing them refetches.
 */

export const queryKeys = {
  accounts: ['accounts'] as const,
  account: (n: string) => ['accounts', n] as const,
  statement: (n: string, q: StatementQuery) => ['accounts', n, 'statement', q] as const,
  transaction: (ref: string) => ['transactions', ref] as const,
  admin: ['admin'] as const,
};

export function useAccounts() {
  return useQuery({ queryKey: queryKeys.accounts, queryFn: accountsApi.list });
}

export function useAccount(accountNumber: string) {
  return useQuery({ queryKey: queryKeys.account(accountNumber), queryFn: () => accountsApi.get(accountNumber) });
}

export function useStatement(accountNumber: string | undefined, query: StatementQuery) {
  return useQuery({
    queryKey: queryKeys.statement(accountNumber ?? '', query),
    queryFn: () => accountsApi.statement(accountNumber!, query),
    enabled: Boolean(accountNumber),
    placeholderData: (previous) => previous, // keep the old page on screen while the next one loads
  });
}

export function useTransaction(reference: string) {
  return useQuery({ queryKey: queryKeys.transaction(reference), queryFn: () => transactionsApi.get(reference) });
}

/** The API allows at most 100 rows per page; the dashboard reads one page per account. */
const ACTIVITY_PAGE_SIZE = 100;

/**
 * Statement lines for every open account over the last `days` days, for the dashboard.
 * `truncated` is true when an account had more lines than one page, so totals may be partial.
 */
export function useRecentActivity(days: number) {
  const accounts = useAccounts();
  const to = todayBusinessDate();
  const from = addDays(to, -(days - 1));
  const open = (accounts.data ?? []).filter((a) => a.status !== 'CLOSED');

  const statements = useQueries({
    queries: open.map((account) => ({
      queryKey: queryKeys.statement(account.accountNumber, { from, to, size: ACTIVITY_PAGE_SIZE }),
      queryFn: () => accountsApi.statement(account.accountNumber, { from, to, size: ACTIVITY_PAGE_SIZE }),
    })),
  });

  const loaded = statements.every((s) => s.data);
  const data: AccountLines[] | undefined = loaded
    ? open.map((account, i) => ({ account, lines: statements[i]!.data!.content }))
    : undefined;

  return {
    accounts,
    data: accounts.data ? data : undefined,
    from,
    to,
    isLoading: accounts.isLoading || statements.some((s) => s.isLoading),
    error: accounts.error ?? statements.find((s) => s.error)?.error ?? null,
    truncated: statements.some((s) => s.data && s.data.totalElements > s.data.content.length),
    refetch: () => {
      void accounts.refetch();
      statements.forEach((s) => void s.refetch());
    },
  };
}

// ---- Admin ----
export function useAdminUsers(page: number, size = 20) {
  return useQuery({
    queryKey: [...queryKeys.admin, 'users', page, size],
    queryFn: () => adminApi.users({ page, size }),
    placeholderData: (previous) => previous,
  });
}
export function useAdminAccounts(query: AdminAccountQuery) {
  return useQuery({
    queryKey: [...queryKeys.admin, 'accounts', query],
    queryFn: () => adminApi.accounts(query),
    placeholderData: (previous) => previous,
  });
}
export function useAdminTransactions(query: AdminTransactionQuery) {
  return useQuery({
    queryKey: [...queryKeys.admin, 'transactions', query],
    queryFn: () => adminApi.transactions(query),
    placeholderData: (previous) => previous,
  });
}
export function useAuditLogs(query: AuditQuery) {
  return useQuery({
    queryKey: [...queryKeys.admin, 'audit', query],
    queryFn: () => adminApi.auditLogs(query),
    placeholderData: (previous) => previous,
  });
}
