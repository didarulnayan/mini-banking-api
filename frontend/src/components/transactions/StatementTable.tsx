import { useNavigate } from 'react-router';
import type { StatementLine } from '../../api/types';
import { formatDate, formatTime } from '../../lib/format';
import { Money } from '../Money';
import { transactionSubtitle, transactionTitle } from './describe';
import { TransactionGlyph } from './TransactionGlyph';
import styles from './transactions.module.css';

interface StatementTableProps {
  lines: StatementLine[];
  currency: string;
  /** Where a row links to; defaults to the customer transaction page. */
  detailPath?: (reference: string) => string;
}

/**
 * A bank statement: one row per ledger entry with the running balance.
 * On narrow screens the same rows reflow into a two-line list (see the CSS).
 */
export function StatementTable({ lines, currency, detailPath = (ref) => `/transactions/${ref}` }: StatementTableProps) {
  const navigate = useNavigate();
  return (
    <div className="table-wrap">
      <table className={`table ${styles.statement}`}>
        <thead>
          <tr>
            <th scope="col">Date</th>
            <th scope="col">Description</th>
            <th scope="col" className="right">
              Amount
            </th>
            <th scope="col" className="right">
              Balance
            </th>
          </tr>
        </thead>
        <tbody>
          {lines.map((line) => {
            const signed = line.direction === 'CREDIT' ? line.amount : -line.amount;
            const href = detailPath(line.reference);
            return (
              <tr key={`${line.reference}-${line.direction}`} className="clickable" onClick={() => navigate(href)}>
                <td className={`nowrap ${styles.date}`}>
                  <span className="cell-primary num">{formatDate(line.createdAt)}</span>
                  <span className="cell-secondary num">{formatTime(line.createdAt)}</span>
                </td>
                <td className={styles.description}>
                  <div className={styles.descriptionInner}>
                    <TransactionGlyph direction={line.direction === 'CREDIT' ? 'in' : 'out'} />
                    <div>
                      {/* A real link, so keyboard users can open the transaction too */}
                      <a
                        href={href}
                        className={styles.rowLink}
                        onClick={(e) => {
                          e.preventDefault();
                          e.stopPropagation();
                          navigate(href);
                        }}
                      >
                        {transactionTitle(line)}
                      </a>
                      <span className="cell-secondary">{transactionSubtitle(line)}</span>
                    </div>
                  </div>
                </td>
                <td className={`right nowrap ${styles.amount}`}>
                  <Money amount={signed} currency={currency} sign />
                </td>
                <td className={`right nowrap subtle ${styles.balance}`}>
                  <Money amount={line.balanceAfter} currency={currency} />
                </td>
              </tr>
            );
          })}
        </tbody>
      </table>
    </div>
  );
}
