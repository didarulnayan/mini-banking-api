import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router';
import { adminApi } from '../../api/admin';
import { LoadError } from '../../components/Alert';
import { OutcomeBadge } from '../../components/Badge';
import { EmptyState } from '../../components/EmptyState';
import { Money } from '../../components/Money';
import { PageHeader } from '../../components/PageHeader';
import { Skeleton, TableSkeleton } from '../../components/Skeleton';
import { useAdminAccounts, useAuditLogs } from '../../hooks/queries';
import { formatAccountNumber, formatTime, humanize, todayBusinessDate, formatDate } from '../../lib/format';
import styles from './admin.module.css';

/** Counts come from each list endpoint's totalElements (a one-row page), so they are always real. */
function useCount(key: string, load: () => Promise<{ totalElements: number }>) {
  return useQuery({ queryKey: ['admin', 'count', key], queryFn: async () => (await load()).totalElements });
}

export function AdminOverviewPage() {
  const today = todayBusinessDate();
  const users = useCount('users', () => adminApi.users({ size: 1 }));
  const active = useCount('active', () => adminApi.accounts({ status: 'ACTIVE', size: 1 }));
  const frozenCount = useCount('frozen', () => adminApi.accounts({ status: 'FROZEN', size: 1 }));
  const txToday = useCount(`tx-${today}`, () => adminApi.transactions({ from: today, to: today, size: 1 }));
  const failedLogins = useCount(`failed-${today}`, () => adminApi.auditLogs({ action: 'LOGIN_FAILED', from: today, to: today, size: 1 }));
  const recent = useAuditLogs({ size: 8 });
  const frozen = useAdminAccounts({ status: 'FROZEN', size: 6 });

  const stats = [
    { label: 'Customers and staff', query: users, to: '/admin/users' },
    { label: 'Active accounts', query: active, to: '/admin/accounts?status=ACTIVE' },
    { label: 'Frozen accounts', query: frozenCount, to: '/admin/accounts?status=FROZEN' },
    { label: 'Transactions today', query: txToday, to: `/admin/transactions?from=${today}&to=${today}` },
    { label: 'Failed sign-ins today', query: failedLogins, to: `/admin/audit?action=LOGIN_FAILED&from=${today}&to=${today}` },
  ];

  return (
    <>
      <PageHeader title="Operations overview" description={`Live figures from the ledger and audit log · ${formatDate(new Date().toISOString())}`} />

      <dl className={styles.stats}>
        {stats.map((s) => (
          <Link key={s.label} to={s.to} className={styles.stat}>
            <dt>{s.label}</dt>
            <dd className="num">{s.query.data !== undefined ? s.query.data.toLocaleString('en') : s.query.error ? '—' : <Skeleton width={48} height={26} />}</dd>
          </Link>
        ))}
      </dl>

      <div className={styles.columns}>
        <section className="panel" aria-labelledby="audit-title">
          <div className="panel-header">
            <h2 id="audit-title" className="section-title">
              Latest audit events
            </h2>
            <Link to="/admin/audit" className="link">
              Audit log
            </Link>
          </div>
          {recent.error ? (
            <div style={{ padding: 16 }}>
              <LoadError error={recent.error} onRetry={() => void recent.refetch()} />
            </div>
          ) : !recent.data ? (
            <TableSkeleton rows={5} />
          ) : (
            <div className="table-wrap">
              <table className="table">
                <thead>
                  <tr>
                    <th scope="col">Time</th>
                    <th scope="col">Event</th>
                    <th scope="col">Actor</th>
                    <th scope="col">Outcome</th>
                  </tr>
                </thead>
                <tbody>
                  {recent.data.content.map((log) => (
                    <tr key={log.id}>
                      <td className="nowrap num">
                        <span className="cell-primary">{formatTime(log.occurredAt)}</span>
                        <span className="cell-secondary" style={{ display: 'block' }}>
                          {formatDate(log.occurredAt)}
                        </span>
                      </td>
                      <td>
                        <span className="cell-primary">{humanize(log.action)}</span>
                        {log.targetId && (
                          <span className="cell-secondary num" style={{ display: 'block' }}>
                            {log.targetType ? humanize(log.targetType) : ''} {log.targetType === 'ACCOUNT' ? formatAccountNumber(log.targetId) : log.targetId.slice(0, 13)}
                          </span>
                        )}
                      </td>
                      <td className="num">{log.actorUserId ? `#${log.actorUserId}` : <span className="subtle">Anonymous</span>}</td>
                      <td>
                        <OutcomeBadge outcome={log.outcome} />
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>

        <section aria-labelledby="frozen-title">
          <div className={styles.listHeader}>
            <h2 id="frozen-title" className="section-title">
              Frozen accounts
            </h2>
            <Link to="/admin/accounts?status=FROZEN" className="link">
              View all
            </Link>
          </div>
          {frozen.error ? (
            <LoadError error={frozen.error} onRetry={() => void frozen.refetch()} />
          ) : !frozen.data ? (
            <Skeleton height={120} />
          ) : frozen.data.content.length === 0 ? (
            <EmptyState title="No frozen accounts">Accounts frozen for review will be listed here.</EmptyState>
          ) : (
            <ul className={styles.plainList}>
              {frozen.data.content.map((a) => (
                <li key={a.accountNumber}>
                  <Link to={`/admin/accounts/${a.accountNumber}`} className={styles.plainRow}>
                    <span>
                      <span className="cell-primary num">{formatAccountNumber(a.accountNumber)}</span>
                      <span className="cell-secondary" style={{ display: 'block' }}>
                        {a.ownerEmail}
                      </span>
                    </span>
                    <Money amount={a.balance} currency={a.currency} />
                  </Link>
                </li>
              ))}
            </ul>
          )}
        </section>
      </div>
    </>
  );
}
