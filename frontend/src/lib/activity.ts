import type { Account, StatementLine } from '../api/types';
import { addDays, businessDate } from './format';

/*
 * Pure functions that turn real statement lines into the dashboard's numbers.
 * Nothing here is invented: every figure is derived from the API's ledger entries.
 */

export interface AccountLines {
  account: Account;
  lines: StatementLine[]; // newest first, as the API returns them
}

/** A transfer between two of the customer's own accounts is not income or spending. */
function isInternal(line: StatementLine, ownNumbers: Set<string>): boolean {
  return line.type === 'TRANSFER' && line.counterpartyAccount !== null && ownNumbers.has(line.counterpartyAccount);
}

/** Money that came in from outside and went out to outside the customer's accounts. */
export function cashFlow(data: AccountLines[]): { moneyIn: number; moneyOut: number } {
  const own = new Set(data.map((d) => d.account.accountNumber));
  let moneyIn = 0;
  let moneyOut = 0;
  for (const { lines } of data) {
    for (const line of lines) {
      if (isInternal(line, own)) continue;
      if (line.direction === 'CREDIT') moneyIn += line.amount;
      else moneyOut += line.amount;
    }
  }
  return { moneyIn: round2(moneyIn), moneyOut: round2(moneyOut) };
}

export interface BalancePoint {
  date: string; // yyyy-mm-dd
  balance: number;
}

/**
 * End-of-day total balance across accounts for each day from `from` to `to`.
 * Each account's closing balance on a day is the balanceAfter of its last entry that day,
 * carried forward on quiet days. Before an account's first entry in the window we use the
 * balance just before that entry.
 */
export function dailyBalances(data: AccountLines[], from: string, to: string): BalancePoint[] {
  const days: string[] = [];
  for (let day = from; day <= to; day = addDays(day, 1)) days.push(day);

  const totals = new Map<string, number>(days.map((d) => [d, 0]));
  for (const { account, lines } of data) {
    const oldestFirst = [...lines].sort((a, b) => a.createdAt.localeCompare(b.createdAt));
    const closing = new Map<string, number>();
    for (const line of oldestFirst) closing.set(businessDate(line.createdAt), line.balanceAfter);

    const first = oldestFirst[0];
    let running = first
      ? first.balanceAfter - (first.direction === 'CREDIT' ? first.amount : -first.amount)
      : account.balance;
    for (const day of days) {
      running = closing.get(day) ?? running;
      totals.set(day, (totals.get(day) ?? 0) + running);
    }
  }
  return days.map((date) => ({ date, balance: round2(totals.get(date) ?? 0) }));
}

export interface ActivityItem {
  key: string;
  reference: string;
  type: StatementLine['type'];
  /** Positive for money in, negative for money out, 0 for moves between own accounts. */
  signedAmount: number;
  amount: number;
  internal: boolean;
  accountNumber: string;
  counterpartyAccount: string | null;
  description: string | null;
  createdAt: string;
}

/**
 * Merges every account's lines into one newest-first feed. A transfer between two own accounts
 * appears once (not as a debit and a credit).
 */
export function mergeActivity(data: AccountLines[], limit: number): ActivityItem[] {
  const own = new Set(data.map((d) => d.account.accountNumber));
  const items: ActivityItem[] = [];
  const seenInternal = new Set<string>();
  for (const { account, lines } of data) {
    for (const line of lines) {
      const internal = isInternal(line, own);
      if (internal) {
        if (seenInternal.has(line.reference)) continue;
        seenInternal.add(line.reference);
      }
      items.push({
        key: `${line.reference}-${line.direction}`,
        reference: line.reference,
        type: line.type,
        signedAmount: internal ? 0 : line.direction === 'CREDIT' ? line.amount : -line.amount,
        amount: line.amount,
        internal,
        accountNumber: account.accountNumber,
        counterpartyAccount: line.counterpartyAccount,
        description: line.description,
        createdAt: line.createdAt,
      });
    }
  }
  return items.sort((a, b) => b.createdAt.localeCompare(a.createdAt)).slice(0, limit);
}

/** Sum of today's outgoing transfers, the same number the backend checks the daily limit against. */
export function transferredToday(lines: StatementLine[], today: string): number {
  return round2(
    lines
      .filter((l) => l.type === 'TRANSFER' && l.direction === 'DEBIT' && businessDate(l.createdAt) === today)
      .reduce((sum, l) => sum + l.amount, 0),
  );
}

function round2(value: number): number {
  return Math.round(value * 100) / 100;
}
