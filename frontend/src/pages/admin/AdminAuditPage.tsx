import { Fragment, useState } from 'react';
import type { AuditAction, AuditOutcome } from '../../api/types';
import { LoadError } from '../../components/Alert';
import { OutcomeBadge } from '../../components/Badge';
import { EmptyState } from '../../components/EmptyState';
import { PageHeader } from '../../components/PageHeader';
import { Pagination } from '../../components/Pagination';
import { TableSkeleton } from '../../components/Skeleton';
import { useAuditLogs } from '../../hooks/queries';
import { formatAccountNumber, formatDate, formatMoney, formatTime, humanize } from '../../lib/format';
import { FilterActions } from './FilterActions';
import styles from './admin.module.css';
import { opt, optNumber, useUrlFilters } from './useUrlFilters';

const ACTIONS: AuditAction[] = [
  'LOGIN_SUCCEEDED',
  'LOGIN_FAILED',
  'USER_REGISTERED',
  'ACCOUNT_OPENED',
  'ACCOUNT_CLOSED',
  'DEPOSIT',
  'WITHDRAWAL',
  'TRANSFER',
  'ACCOUNT_FROZEN',
  'ACCOUNT_UNFROZEN',
  'USER_DISABLED',
  'USER_ENABLED',
];

export function AdminAuditPage() {
  const filters = useUrlFilters(['action', 'outcome', 'actorUserId', 'targetId', 'from', 'to'] as const);
  const logs = useAuditLogs({
    action: opt(filters.applied.action) as AuditAction | undefined,
    outcome: opt(filters.applied.outcome) as AuditOutcome | undefined,
    actorUserId: optNumber(filters.applied.actorUserId),
    targetId: opt(filters.applied.targetId.replace(/\s+/g, '')),
    from: opt(filters.applied.from),
    to: opt(filters.applied.to),
    page: filters.page,
    size: 25,
  });
  const [open, setOpen] = useState<number | null>(null);

  return (
    <>
      <PageHeader title="Audit log" description="An append-only record of sign-ins, money movement and admin actions. Entries can't be edited or deleted." />
      <section className="panel">
        <form className="filter-bar" onSubmit={filters.apply}>
          <div className="field">
            <label className="label" htmlFor="action">
              Event
            </label>
            <select id="action" className="select input-sm" value={filters.draft.action} onChange={(e) => filters.set('action', e.target.value)}>
              <option value="">All events</option>
              {ACTIONS.map((a) => (
                <option key={a} value={a}>
                  {humanize(a)}
                </option>
              ))}
            </select>
          </div>
          <div className="field">
            <label className="label" htmlFor="outcome">
              Outcome
            </label>
            <select id="outcome" className="select input-sm" value={filters.draft.outcome} onChange={(e) => filters.set('outcome', e.target.value)}>
              <option value="">Any</option>
              <option value="SUCCESS">Success</option>
              <option value="FAILURE">Failed</option>
            </select>
          </div>
          <div className="field">
            <label className="label" htmlFor="actor">
              Actor user ID
            </label>
            <input id="actor" className="input input-sm" inputMode="numeric" style={{ width: 110 }} value={filters.draft.actorUserId} onChange={(e) => filters.set('actorUserId', e.target.value.replace(/\D/g, ''))} />
          </div>
          <div className="field grow">
            <label className="label" htmlFor="target">
              Target
            </label>
            <input id="target" className="input input-sm" value={filters.draft.targetId} onChange={(e) => filters.set('targetId', e.target.value)} placeholder="Account number, transaction ID or user ID" />
          </div>
          <div className="field">
            <label className="label" htmlFor="audit-from">
              From
            </label>
            <input id="audit-from" type="date" className="input input-sm" value={filters.draft.from} onChange={(e) => filters.set('from', e.target.value)} />
          </div>
          <div className="field">
            <label className="label" htmlFor="audit-to">
              To
            </label>
            <input id="audit-to" type="date" className="input input-sm" value={filters.draft.to} onChange={(e) => filters.set('to', e.target.value)} />
          </div>
          <FilterActions active={filters.active} onReset={filters.reset} />
        </form>

        {logs.error ? (
          <div style={{ padding: 16 }}>
            <LoadError error={logs.error} onRetry={() => void logs.refetch()} />
          </div>
        ) : !logs.data ? (
          <TableSkeleton />
        ) : logs.data.content.length === 0 ? (
          <EmptyState title="No audit entries match these filters" />
        ) : (
          <div className="table-wrap" style={{ opacity: logs.isPlaceholderData ? 0.6 : 1 }}>
            <table className="table">
              <thead>
                <tr>
                  <th scope="col">Time</th>
                  <th scope="col">Event</th>
                  <th scope="col">Outcome</th>
                  <th scope="col">Actor</th>
                  <th scope="col">Target</th>
                  <th scope="col">IP address</th>
                  <th scope="col">
                    <span className="visually-hidden">Details</span>
                  </th>
                </tr>
              </thead>
              <tbody>
                {logs.data.content.map((log) => {
                  const entries = Object.entries(log.details ?? {});
                  const expanded = open === log.id;
                  return (
                    <Fragment key={log.id}>
                      <tr>
                        <td className="nowrap num">
                          <span className="cell-primary">{formatTime(log.occurredAt)}</span>
                          <span className="cell-secondary" style={{ display: 'block' }}>
                            {formatDate(log.occurredAt)}
                          </span>
                        </td>
                        <td className="cell-primary">{humanize(log.action)}</td>
                        <td>
                          <OutcomeBadge outcome={log.outcome} />
                        </td>
                        <td className="num nowrap">
                          {log.actorUserId ? `#${log.actorUserId}` : <span className="subtle">Anonymous</span>}
                          {log.actorRole && (
                            <span className="cell-secondary" style={{ display: 'block' }}>
                              {humanize(log.actorRole)}
                            </span>
                          )}
                        </td>
                        <td className="num">
                          {log.targetId ? (
                            <>
                              <span className="cell-secondary" style={{ display: 'block' }}>
                                {log.targetType && humanize(log.targetType)}
                              </span>
                              {log.targetType === 'ACCOUNT' ? formatAccountNumber(log.targetId) : log.targetType === 'TRANSACTION' ? `${log.targetId.slice(0, 8)}…` : `#${log.targetId}`}
                            </>
                          ) : (
                            <span className="subtle">—</span>
                          )}
                        </td>
                        <td className="mono subtle">{log.clientIp ?? '—'}</td>
                        <td className="right">
                          {entries.length > 0 && (
                            <button type="button" className={styles.expand} aria-expanded={expanded} onClick={() => setOpen(expanded ? null : log.id)}>
                              {expanded ? 'Hide' : 'Details'}
                            </button>
                          )}
                        </td>
                      </tr>
                      {expanded && (
                        <tr>
                          <td colSpan={7} style={{ paddingTop: 0 }}>
                            <dl className={styles.details}>
                              {entries.map(([key, value]) => (
                                <Fragment key={key}>
                                  <dt>{humanize(key.replace(/([a-z])([A-Z])/g, '$1_$2'))}</dt>
                                  <dd className="num">{renderValue(key, value)}</dd>
                                </Fragment>
                              ))}
                            </dl>
                          </td>
                        </tr>
                      )}
                    </Fragment>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
        {logs.data && <Pagination page={logs.data} onPageChange={filters.setPage} label="entries" />}
      </section>
    </>
  );
}

function renderValue(key: string, value: unknown): string {
  if (typeof value === 'number' && /amount|limit|balance|today/i.test(key)) return formatMoney(value);
  if (typeof value === 'string' && /^[1-9]\d{12}$/.test(value)) return formatAccountNumber(value);
  return typeof value === 'object' ? JSON.stringify(value) : String(value);
}
