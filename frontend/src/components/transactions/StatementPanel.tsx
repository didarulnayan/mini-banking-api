import { Search } from 'lucide-react';
import { useState } from 'react';
import type { StatementLine } from '../../api/types';
import { useStatement } from '../../hooks/queries';
import { addDays, todayBusinessDate } from '../../lib/format';
import { LoadError } from '../Alert';
import { EmptyState } from '../EmptyState';
import { Pagination } from '../Pagination';
import { TableSkeleton } from '../Skeleton';
import { StatementTable } from './StatementTable';
import { transactionTitle } from './describe';

type Period = '7' | '30' | '90' | 'all' | 'custom';
type Direction = 'all' | 'in' | 'out';

const PERIODS: { value: Period; label: string }[] = [
  { value: '7', label: '7 days' },
  { value: '30', label: '30 days' },
  { value: '90', label: '90 days' },
  { value: 'all', label: 'All' },
  { value: 'custom', label: 'Custom' },
];
const PAGE_SIZE = 25;

interface StatementPanelProps {
  accountNumber: string;
  currency: string;
  detailPath?: (reference: string) => string;
  title?: string;
}

/**
 * Statement with filters. The date range and paging run on the server; the search box and
 * in/out filter narrow the page already loaded (the API has no text search).
 */
export function StatementPanel({ accountNumber, currency, detailPath, title = 'Statement' }: StatementPanelProps) {
  const today = todayBusinessDate();
  const [period, setPeriod] = useState<Period>('30');
  const [customFrom, setCustomFrom] = useState(addDays(today, -30));
  const [customTo, setCustomTo] = useState(today);
  const [page, setPage] = useState(0);
  const [search, setSearch] = useState('');
  const [direction, setDirection] = useState<Direction>('all');

  const range =
    period === 'custom'
      ? { from: customFrom || undefined, to: customTo || undefined }
      : period === 'all'
        ? {}
        : { from: addDays(today, -(Number(period) - 1)), to: today };
  const invalidRange = Boolean(range.from && range.to && range.from > range.to);

  const statement = useStatement(invalidRange ? undefined : accountNumber, { ...range, page, size: PAGE_SIZE });
  const lines = (statement.data?.content ?? []).filter((line) => matches(line, search, direction));
  const filtering = search.trim() !== '' || direction !== 'all';

  const changePeriod = (value: Period) => {
    setPeriod(value);
    setPage(0);
  };

  return (
    <section className="panel" aria-labelledby="statement-title">
      <div className="panel-header">
        <h2 id="statement-title" className="section-title">
          {title}
        </h2>
        <div className="segmented" role="group" aria-label="Period">
          {PERIODS.map((p) => (
            <button key={p.value} type="button" aria-pressed={period === p.value} onClick={() => changePeriod(p.value)}>
              {p.label}
            </button>
          ))}
        </div>
      </div>

      <div className="filter-bar">
        {period === 'custom' && (
          <>
            <div className="field">
              <label className="label" htmlFor="from">
                From
              </label>
              <input id="from" type="date" className="input input-sm" value={customFrom} max={today} onChange={(e) => { setCustomFrom(e.target.value); setPage(0); }} />
            </div>
            <div className="field">
              <label className="label" htmlFor="to">
                To
              </label>
              <input id="to" type="date" className="input input-sm" value={customTo} max={today} onChange={(e) => { setCustomTo(e.target.value); setPage(0); }} />
            </div>
          </>
        )}
        <div className="field grow">
          <label className="label" htmlFor="statement-search">
            Search this page
          </label>
          <div style={{ position: 'relative' }}>
            <Search aria-hidden style={{ position: 'absolute', left: 10, top: 9, width: 14, height: 14, color: 'var(--text-subtle)' }} />
            <input
              id="statement-search"
              type="search"
              className="input input-sm"
              style={{ paddingLeft: 30 }}
              placeholder="Description, account or reference"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
            />
          </div>
        </div>
        <div className="field">
          <span className="label" id="direction-label">
            Direction
          </span>
          <div className="segmented" role="group" aria-labelledby="direction-label">
            {(['all', 'in', 'out'] as const).map((d) => (
              <button key={d} type="button" aria-pressed={direction === d} onClick={() => setDirection(d)}>
                {d === 'all' ? 'All' : d === 'in' ? 'Money in' : 'Money out'}
              </button>
            ))}
          </div>
        </div>
      </div>

      {invalidRange ? (
        <EmptyState title="Check the dates">The start date must be on or before the end date.</EmptyState>
      ) : statement.error ? (
        <div style={{ padding: 16 }}>
          <LoadError error={statement.error} onRetry={() => void statement.refetch()} />
        </div>
      ) : statement.isLoading ? (
        <TableSkeleton />
      ) : lines.length === 0 ? (
        <EmptyState title={filtering ? 'Nothing matches on this page' : 'No transactions in this period'}>
          {filtering ? 'Try another search or clear the filters.' : 'Try a longer period.'}
        </EmptyState>
      ) : (
        <div style={{ opacity: statement.isPlaceholderData ? 0.6 : 1, transition: 'opacity 120ms' }}>
          <StatementTable lines={lines} currency={currency} detailPath={detailPath} />
        </div>
      )}

      {statement.data && !invalidRange && <Pagination page={statement.data} onPageChange={setPage} label="entries" />}
    </section>
  );
}

function matches(line: StatementLine, search: string, direction: Direction): boolean {
  if (direction === 'in' && line.direction !== 'CREDIT') return false;
  if (direction === 'out' && line.direction !== 'DEBIT') return false;
  const q = search.trim().toLowerCase().replace(/\s+/g, '');
  if (!q) return true;
  return [transactionTitle(line), line.counterpartyAccount ?? '', line.reference, line.description ?? '']
    .some((text) => text.toLowerCase().replace(/\s+/g, '').includes(q));
}
