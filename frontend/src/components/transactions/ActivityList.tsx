import { Link } from 'react-router';
import type { ActivityItem } from '../../lib/activity';
import { businessDate, dayLabel, formatTime, shortAccountNumber } from '../../lib/format';
import { Money } from '../Money';
import { transactionTitle } from './describe';
import { TransactionGlyph } from './TransactionGlyph';
import styles from './ActivityList.module.css';

/** A compact, day-grouped feed of the latest money movements across all accounts. */
export function ActivityList({ items, currency }: { items: ActivityItem[]; currency: string }) {
  const groups = new Map<string, ActivityItem[]>();
  for (const item of items) {
    const day = businessDate(item.createdAt);
    groups.set(day, [...(groups.get(day) ?? []), item]);
  }

  return (
    <div>
      {[...groups.entries()].map(([day, dayItems]) => (
        <section key={day} aria-label={dayLabel(day)}>
          <h3 className={styles.day}>{dayLabel(day)}</h3>
          <ul className={styles.list}>
            {dayItems.map((item) => {
              const direction = item.internal ? 'internal' : item.signedAmount > 0 ? 'in' : 'out';
              return (
                <li key={item.key}>
                  <Link to={`/transactions/${item.reference}`} className={styles.row}>
                    <TransactionGlyph direction={direction} />
                    <span className={styles.text}>
                      <span className={styles.title}>
                        {transactionTitle({ ...item, direction: item.signedAmount > 0 ? 'CREDIT' : 'DEBIT' })}
                      </span>
                      <span className={styles.meta}>
                        {formatTime(item.createdAt)} · {item.internal ? 'Own accounts' : shortAccountNumber(item.accountNumber)}
                      </span>
                    </span>
                    {item.internal ? (
                      <Money amount={item.amount} currency={currency} className={styles.amountMuted} />
                    ) : (
                      <Money amount={item.signedAmount} currency={currency} sign className={styles.amount} />
                    )}
                  </Link>
                </li>
              );
            })}
          </ul>
        </section>
      ))}
    </div>
  );
}
