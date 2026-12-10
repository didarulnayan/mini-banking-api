import { Link, useParams } from 'react-router';
import { useAuth } from '../../auth/AuthContext';
import { useAccounts, useTransaction } from '../../hooks/queries';
import { LoadError } from '../../components/Alert';
import { Badge } from '../../components/Badge';
import { CopyButton } from '../../components/CopyButton';
import { Money } from '../../components/Money';
import { PageHeader } from '../../components/PageHeader';
import { Skeleton } from '../../components/Skeleton';
import { TransactionGlyph } from '../../components/transactions/TransactionGlyph';
import { formatAccountNumber, formatDateTime, TRANSACTION_TYPE_LABEL } from '../../lib/format';
import styles from './TransactionDetailPage.module.css';

/** One transaction as the backend recorded it. Used by customers and (read-only) admins. */
export function TransactionDetailPage({ admin = false }: { admin?: boolean }) {
  const { reference = '' } = useParams();
  const transaction = useTransaction(reference);
  const { user } = useAuth();
  const accounts = useAccounts();
  const back = admin ? { to: '/admin/transactions', label: 'Transactions' } : { to: '/transactions', label: 'Transactions' };

  if (transaction.error) {
    return (
      <>
        <PageHeader title="Transaction" back={back} />
        <LoadError error={transaction.error} onRetry={() => void transaction.refetch()} />
      </>
    );
  }

  const tx = transaction.data;
  if (!tx) {
    return (
      <>
        <PageHeader title="Transaction" back={back} />
        <Skeleton height={360} />
      </>
    );
  }

  // Work out direction from the customer's point of view.
  const own = new Set((user?.role === 'CUSTOMER' ? accounts.data ?? [] : []).map((a) => a.accountNumber));
  const fromOwn = tx.fromAccount !== null && own.has(tx.fromAccount);
  const toOwn = tx.toAccount !== null && own.has(tx.toAccount);
  const direction = admin ? 'internal' : fromOwn && toOwn ? 'internal' : toOwn ? 'in' : 'out';
  const signed = direction === 'in' ? tx.amount : direction === 'out' ? -tx.amount : tx.amount;
  const accountLink = (n: string) => (admin ? `/admin/accounts/${n}` : own.has(n) ? `/accounts/${n}` : null);

  return (
    <>
      <PageHeader title="Transaction" back={back} />
      <article className={`panel ${styles.card}`}>
        <header className={styles.head}>
          <TransactionGlyph direction={direction} />
          <div>
            <p className="muted">{tx.description ?? TRANSACTION_TYPE_LABEL[tx.type]}</p>
            <p className={`${styles.amount} num`}>
              <Money amount={signed} currency={tx.currency} sign={direction !== 'internal'} />
            </p>
          </div>
          <Badge tone="positive">Completed</Badge>
        </header>

        <dl className="kv">
          <dt>Type</dt>
          <dd>{TRANSACTION_TYPE_LABEL[tx.type]}</dd>
          <dt>Date and time</dt>
          <dd className="num">{formatDateTime(tx.createdAt)} (Dhaka)</dd>
          {tx.fromAccount && (
            <>
              <dt>From</dt>
              <dd>
                <AccountRef number={tx.fromAccount} href={accountLink(tx.fromAccount)} />
              </dd>
            </>
          )}
          {tx.toAccount && (
            <>
              <dt>To</dt>
              <dd>
                <AccountRef number={tx.toAccount} href={accountLink(tx.toAccount)} />
              </dd>
            </>
          )}
          {tx.description && (
            <>
              <dt>Reference</dt>
              <dd>{tx.description}</dd>
            </>
          )}
          {tx.balanceAfter !== null && (
            <>
              <dt>Balance after</dt>
              <dd>
                <Money amount={tx.balanceAfter} currency={tx.currency} />
              </dd>
            </>
          )}
          <dt>Transaction ID</dt>
          <dd className={styles.reference}>
            <span className="mono">{tx.reference}</span>
            <CopyButton value={tx.reference} label="Copy transaction ID" />
          </dd>
        </dl>
        <p className={styles.note}>
          Recorded in the bank's double-entry ledger. Completed transactions can't be edited or deleted.
        </p>
      </article>
    </>
  );
}

function AccountRef({ number, href }: { number: string; href: string | null }) {
  const text = <span className="num">{formatAccountNumber(number)}</span>;
  return href ? (
    <Link to={href} className="link">
      {text}
    </Link>
  ) : (
    text
  );
}
