import type { StatementLine, TransactionType } from '../../api/types';
import { formatAccountNumber, shortAccountNumber } from '../../lib/format';

/** The main line of a transaction row: the description if given, otherwise what happened. */
export function transactionTitle(line: {
  type: TransactionType;
  direction?: StatementLine['direction'];
  internal?: boolean;
  description: string | null;
  counterpartyAccount: string | null;
}): string {
  if (line.description) return line.description;
  if (line.type === 'DEPOSIT') return 'Cash deposit';
  if (line.type === 'WITHDRAWAL') return 'Cash withdrawal';
  if (line.internal) return 'Between your accounts';
  const other = line.counterpartyAccount ? formatAccountNumber(line.counterpartyAccount) : 'another account';
  return line.direction === 'CREDIT' ? `Transfer from ${other}` : `Transfer to ${other}`;
}

/** The secondary line: type and, for transfers, the other account. */
export function transactionSubtitle(line: {
  type: TransactionType;
  direction?: StatementLine['direction'];
  counterpartyAccount: string | null;
}): string {
  if (line.type !== 'TRANSFER' || !line.counterpartyAccount) {
    return line.type === 'DEPOSIT' ? 'Deposit' : 'Withdrawal';
  }
  return `${line.direction === 'CREDIT' ? 'From' : 'To'} ${shortAccountNumber(line.counterpartyAccount)}`;
}
