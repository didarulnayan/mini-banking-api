import type { Account, StatementLine } from '../api/types';
import { cashFlow, dailyBalances, mergeActivity, transferredToday, type AccountLines } from './activity';

const account = (accountNumber: string, balance: number): Account => ({
  accountNumber,
  type: 'SAVINGS',
  currency: 'BDT',
  balance,
  dailyTransferLimit: 50000,
  status: 'ACTIVE',
  createdAt: '2026-11-01T00:00:00Z',
  closedAt: null,
});

const line = (partial: Partial<StatementLine> & Pick<StatementLine, 'reference' | 'direction' | 'amount' | 'balanceAfter' | 'createdAt'>): StatementLine => ({
  type: 'DEPOSIT',
  counterpartyAccount: null,
  description: null,
  ...partial,
});

const A = '1234567890128';
const B = '9876543210982';

// A: deposit 1000 on Dec 1, then moves 300 to own account B on Dec 3, then sends 100 to a stranger on Dec 3.
const data: AccountLines[] = [
  {
    account: account(A, 600),
    lines: [
      line({ reference: 't3', type: 'TRANSFER', direction: 'DEBIT', amount: 100, balanceAfter: 600, counterpartyAccount: '1111111111116', createdAt: '2026-12-03T10:00:00Z' }),
      line({ reference: 't2', type: 'TRANSFER', direction: 'DEBIT', amount: 300, balanceAfter: 700, counterpartyAccount: B, createdAt: '2026-12-03T09:00:00Z' }),
      line({ reference: 't1', direction: 'CREDIT', amount: 1000, balanceAfter: 1000, createdAt: '2026-12-01T09:00:00Z' }),
    ],
  },
  {
    account: account(B, 300),
    lines: [line({ reference: 't2', type: 'TRANSFER', direction: 'CREDIT', amount: 300, balanceAfter: 300, counterpartyAccount: A, createdAt: '2026-12-03T09:00:00Z' })],
  },
];

it('ignores moves between own accounts in money in and out', () => {
  expect(cashFlow(data)).toEqual({ moneyIn: 1000, moneyOut: 100 });
});

it('builds end-of-day total balances, carrying forward quiet days', () => {
  expect(dailyBalances(data, '2026-11-30', '2026-12-04')).toEqual([
    { date: '2026-11-30', balance: 0 },
    { date: '2026-12-01', balance: 1000 },
    { date: '2026-12-02', balance: 1000 },
    { date: '2026-12-03', balance: 900 },
    { date: '2026-12-04', balance: 900 },
  ]);
});

it('shows an internal transfer once in the activity feed', () => {
  const feed = mergeActivity(data, 10);
  expect(feed.map((i) => i.reference)).toEqual(['t3', 't2', 't1']);
  expect(feed[1]).toMatchObject({ internal: true, signedAmount: 0 });
  expect(feed[0]).toMatchObject({ signedAmount: -100 });
});

it("sums today's outgoing transfers for the daily limit", () => {
  expect(transferredToday(data[0]!.lines, '2026-12-03')).toBe(400);
  expect(transferredToday(data[0]!.lines, '2026-12-01')).toBe(0);
});
