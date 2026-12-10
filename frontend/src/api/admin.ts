import { request } from './client';
import type {
  AccountStatus,
  AdminAccount,
  AdminTransaction,
  AuditAction,
  AuditLog,
  AuditOutcome,
  Page,
  TransactionType,
  User,
} from './types';

interface Paging {
  page?: number;
  size?: number;
}
export interface AdminAccountQuery extends Paging {
  status?: AccountStatus;
  ownerId?: number;
}
export interface AdminTransactionQuery extends Paging {
  accountNumber?: string;
  type?: TransactionType;
  from?: string;
  to?: string;
}
export interface AuditQuery extends Paging {
  actorUserId?: number;
  action?: AuditAction;
  outcome?: AuditOutcome;
  targetId?: string;
  from?: string;
  to?: string;
}

const post = <T>(path: string, reason: string) => request<T>(path, { method: 'POST', body: { reason } });

export const adminApi = {
  users: (query: Paging = {}) => request<Page<User>>('/admin/users', { query: { ...query } }),
  disableUser: (userId: number, reason: string) => post<User>(`/admin/users/${userId}/disable`, reason),
  enableUser: (userId: number, reason: string) => post<User>(`/admin/users/${userId}/enable`, reason),

  accounts: (query: AdminAccountQuery = {}) => request<Page<AdminAccount>>('/admin/accounts', { query: { ...query } }),
  freeze: (accountNumber: string, reason: string) =>
    post<AdminAccount>(`/admin/accounts/${accountNumber}/freeze`, reason),
  unfreeze: (accountNumber: string, reason: string) =>
    post<AdminAccount>(`/admin/accounts/${accountNumber}/unfreeze`, reason),

  transactions: (query: AdminTransactionQuery = {}) =>
    request<Page<AdminTransaction>>('/admin/transactions', { query: { ...query } }),
  auditLogs: (query: AuditQuery = {}) => request<Page<AuditLog>>('/admin/audit-logs', { query: { ...query } }),
};
