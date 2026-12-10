/*
 * TypeScript copies of the backend's request and response records (Java DTOs).
 * Keep these in step with the dto packages under src/main/java/com/minibank when the API changes.
 * Money arrives as a JSON number with at most 2 decimals; dates are ISO-8601 strings.
 */

export type Role = 'CUSTOMER' | 'ADMIN';
export type UserStatus = 'ACTIVE' | 'DISABLED';
export type AccountType = 'SAVINGS' | 'CURRENT';
export type AccountStatus = 'ACTIVE' | 'FROZEN' | 'CLOSED';
export type TransactionType = 'DEPOSIT' | 'WITHDRAWAL' | 'TRANSFER';
export type EntryDirection = 'CREDIT' | 'DEBIT';
export type AuditOutcome = 'SUCCESS' | 'FAILURE';
export type AuditTargetType = 'USER' | 'ACCOUNT' | 'TRANSACTION';
export type AuditAction =
  | 'USER_REGISTERED'
  | 'LOGIN_SUCCEEDED'
  | 'LOGIN_FAILED'
  | 'ACCOUNT_OPENED'
  | 'ACCOUNT_CLOSED'
  | 'DEPOSIT'
  | 'WITHDRAWAL'
  | 'TRANSFER'
  | 'ACCOUNT_FROZEN'
  | 'ACCOUNT_UNFROZEN'
  | 'USER_DISABLED'
  | 'USER_ENABLED';

/** Spring's paged response, as returned by every list endpoint. */
export interface Page<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

// ---- Auth and users ----
export interface LoginRequest {
  email: string;
  password: string;
}
export interface RegisterRequest extends LoginRequest {
  fullName: string;
}
export interface AuthResponse {
  accessToken: string;
  tokenType: 'Bearer';
  expiresIn: number;
  expiresAt: string;
}
export interface User {
  id: number;
  fullName: string;
  email: string;
  role: Role;
  status: UserStatus;
  createdAt: string;
}

// ---- Accounts ----
export interface Account {
  accountNumber: string;
  type: AccountType;
  currency: string;
  balance: number;
  dailyTransferLimit: number;
  status: AccountStatus;
  createdAt: string;
  closedAt: string | null;
}
export interface AdminAccount extends Account {
  ownerId: number;
  ownerEmail: string;
}

// ---- Money movement ----
export interface AmountRequest {
  amount: number;
  description?: string;
}
export interface TransferRequest extends AmountRequest {
  fromAccount: string;
  toAccount: string;
}
export interface Transaction {
  reference: string;
  type: TransactionType;
  amount: number;
  currency: string;
  fromAccount: string | null;
  toAccount: string | null;
  description: string | null;
  /** Balance of the caller's account after this transaction (null for admins viewing a transfer). */
  balanceAfter: number | null;
  createdAt: string;
}
/** A transaction plus whether the server replayed an earlier request with the same idempotency key. */
export interface TransactionResult {
  transaction: Transaction;
  replayed: boolean;
}

// ---- Statements ----
export interface StatementLine {
  reference: string;
  type: TransactionType;
  direction: EntryDirection;
  amount: number;
  balanceAfter: number;
  counterpartyAccount: string | null;
  description: string | null;
  createdAt: string;
}
export interface MiniStatement {
  accountNumber: string;
  type: AccountType;
  status: AccountStatus;
  currency: string;
  currentBalance: number;
  generatedAt: string;
  lastTransactions: StatementLine[];
}

// ---- Admin ----
export interface AdminTransaction {
  reference: string;
  type: TransactionType;
  amount: number;
  currency: string;
  fromAccount: string | null;
  toAccount: string | null;
  description: string | null;
  initiatedByUserId: number;
  createdAt: string;
}
export interface AuditLog {
  id: number;
  occurredAt: string;
  actorUserId: number | null;
  actorRole: Role | null;
  action: AuditAction;
  outcome: AuditOutcome;
  targetType: AuditTargetType | null;
  targetId: string | null;
  clientIp: string | null;
  details: Record<string, unknown> | null;
}
