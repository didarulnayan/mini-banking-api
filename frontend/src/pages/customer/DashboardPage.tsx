import { ArrowDownToLine, ArrowUpFromLine, Plus, Send } from 'lucide-react';
import { useMemo } from 'react';
import { Link } from 'react-router';
import { useAuth } from '../../auth/AuthContext';
import { Alert, LoadError } from '../../components/Alert';
import { AccountStatusBadge } from '../../components/Badge';
import { BalanceChart } from '../../components/charts/BalanceChart';
import { EmptyState } from '../../components/EmptyState';
import { Money } from '../../components/Money';
import { Skeleton, TableSkeleton } from '../../components/Skeleton';
import { ActivityList } from '../../components/transactions/ActivityList';
import { useRecentActivity } from '../../hooks/queries';
import { cashFlow, dailyBalances, mergeActivity } from '../../lib/activity';
import { ACCOUNT_TYPE_LABEL, formatAccountNumber, formatLongDate, greeting, splitMoney } from '../../lib/format';
import styles from './DashboardPage.module.css';

const WINDOW_DAYS = 30;

export function DashboardPage() {
  const { user } = useAuth();
  const activity = useRecentActivity(WINDOW_DAYS);
  const accounts = activity.accounts.data ?? [];
  const open = accounts.filter((a) => a.status !== 'CLOSED');
  const frozen = open.filter((a) => a.status === 'FROZEN');
  const currency = open[0]?.currency ?? 'BDT';
  const total = open.reduce((sum, a) => sum + a.balance, 0);
  const firstName = user?.fullName.split(' ')[0] ?? '';

  const derived = useMemo(() => {
    if (!activity.data) return null;
    return {
      flow: cashFlow(activity.data),
      points: dailyBalances(activity.data, activity.from, activity.to),
      recent: mergeActivity(activity.data, 7),
    };
  }, [activity.data, activity.from, activity.to]);

  if (activity.accounts.error) return <LoadError error={activity.accounts.error} onRetry={activity.refetch} />;

  const { whole, fraction } = splitMoney(total, currency);
  const hasActivity = (derived?.recent.length ?? 0) > 0;

  return (
    <div className={styles.page}>
      <section className={styles.hero} aria-labelledby="total-label">
        <div className={styles.heroMain}>
          <p className={styles.greeting}>
            {greeting()}, {firstName}
            <span className={styles.date}>{formatLongDate(new Date())}</span>
          </p>
          <p id="total-label" className="eyebrow">
            Total balance
          </p>
          {activity.accounts.isLoading ? (
            <Skeleton width={260} height={44} style={{ marginTop: 6 }} />
          ) : (
            <p className={`${styles.total} num`}>
              {whole}
              <span className={styles.fraction}>{fraction}</span>
            </p>
          )}
          <p className={styles.totalNote}>
            {open.length === 0 ? 'No open accounts yet' : `Across ${open.length} open ${open.length === 1 ? 'account' : 'accounts'}`}
          </p>
          <div className={styles.actions}>
            <Link to="/move/transfer" className="btn btn-primary">
              <Send aria-hidden /> Transfer
            </Link>
            <Link to="/move/deposit" className="btn btn-secondary">
              <ArrowDownToLine aria-hidden /> Deposit
            </Link>
            <Link to="/move/withdraw" className="btn btn-secondary">
              <ArrowUpFromLine aria-hidden /> Withdraw
            </Link>
          </div>
        </div>

        <dl className={styles.flow} aria-label={`Money in and out, last ${WINDOW_DAYS} days`}>
          <div>
            <dt>Money in</dt>
            <dd>{derived ? <Money amount={derived.flow.moneyIn} currency={currency} /> : <Skeleton width={110} height={22} />}</dd>
          </div>
          <div>
            <dt>Money out</dt>
            <dd>{derived ? <Money amount={derived.flow.moneyOut} currency={currency} /> : <Skeleton width={110} height={22} />}</dd>
          </div>
          <p className={styles.flowNote}>
            Last {WINDOW_DAYS} days. Moves between your own accounts are not counted.
            {activity.truncated && ' Based on the latest 100 entries per account.'}
          </p>
        </dl>
      </section>

      {frozen.length > 0 && (
        <Alert tone="warning" title={frozen.length === 1 ? 'One of your accounts is frozen' : `${frozen.length} of your accounts are frozen`}>
          Money can't move in or out of a frozen account. You can still see its balance and history. Contact the bank to have it
          reviewed.
        </Alert>
      )}

      {open.length === 0 && !activity.accounts.isLoading ? (
        <section className="panel">
          <EmptyState
            title="Open your first account"
            action={
              <Link to="/accounts?open=1" className="btn btn-primary">
                <Plus aria-hidden /> Open an account
              </Link>
            }
          >
            Choose a savings or current account. It's ready to use straight away.
          </EmptyState>
        </section>
      ) : (
        <>
          <section className={`panel ${styles.chartPanel}`} aria-labelledby="chart-title">
            <div className={styles.chartHeader}>
              <h2 id="chart-title" className="section-title">
                Balance
              </h2>
              <span className="hint">End of day, last {WINDOW_DAYS} days</span>
            </div>
            {derived ? (
              <BalanceChart points={derived.points} currency={currency} />
            ) : activity.error ? (
              <LoadError error={activity.error} onRetry={activity.refetch} />
            ) : (
              <Skeleton height={220} />
            )}
          </section>

          <div className={styles.columns}>
            <section className="panel" aria-labelledby="recent-title">
              <div className="panel-header">
                <h2 id="recent-title" className="section-title">
                  Recent activity
                </h2>
                <Link to="/transactions" className="link">
                  View all
                </Link>
              </div>
              {!derived ? (
                <TableSkeleton rows={4} />
              ) : hasActivity ? (
                <div className={styles.activity}>
                  <ActivityList items={derived.recent} currency={currency} />
                </div>
              ) : (
                <EmptyState title="No activity in the last 30 days" action={<Link to="/move/deposit" className="btn btn-secondary">Make a deposit</Link>}>
                  Deposits, withdrawals and transfers will appear here.
                </EmptyState>
              )}
            </section>

            <section aria-labelledby="accounts-title" className={styles.accounts}>
              <div className={styles.accountsHeader}>
                <h2 id="accounts-title" className="section-title">
                  Accounts
                </h2>
                <Link to="/accounts" className="link">
                  Manage
                </Link>
              </div>
              <ul className={styles.accountList}>
                {open.map((account) => (
                  <li key={account.accountNumber}>
                    <Link to={`/accounts/${account.accountNumber}`} className={styles.accountRow}>
                      <span>
                        <span className={styles.accountName}>{ACCOUNT_TYPE_LABEL[account.type]}</span>
                        <span className={`${styles.accountNumber} num`}>{formatAccountNumber(account.accountNumber)}</span>
                      </span>
                      <span className={styles.accountRight}>
                        <Money amount={account.balance} currency={account.currency} className={styles.accountBalance} />
                        {account.status !== 'ACTIVE' && <AccountStatusBadge status={account.status} />}
                      </span>
                    </Link>
                  </li>
                ))}
              </ul>
            </section>
          </div>
        </>
      )}
    </div>
  );
}
