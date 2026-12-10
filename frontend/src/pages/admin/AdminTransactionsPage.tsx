import { useNavigate } from 'react-router';
import type { TransactionType } from '../../api/types';
import { LoadError } from '../../components/Alert';
import { EmptyState } from '../../components/EmptyState';
import { Money } from '../../components/Money';
import { PageHeader } from '../../components/PageHeader';
import { Pagination } from '../../components/Pagination';
import { TableSkeleton } from '../../components/Skeleton';
import { useAdminTransactions } from '../../hooks/queries';
import { formatAccountNumber, formatDate, formatTime, TRANSACTION_TYPE_LABEL } from '../../lib/format';
import { normalizeAccountNumber } from '../../lib/validation';
import { FilterActions } from './FilterActions';
import { opt, useUrlFilters } from './useUrlFilters';

export function AdminTransactionsPage() {
  const navigate = useNavigate();
  const filters = useUrlFilters(['accountNumber', 'type', 'from', 'to'] as const);
  const accountFilter = normalizeAccountNumber(filters.applied.accountNumber);
  const badAccount = accountFilter !== '' && !/^[1-9]\d{12}$/.test(accountFilter);
  const badRange = Boolean(filters.applied.from && filters.applied.to && filters.applied.from > filters.applied.to);
  const transactions = useAdminTransactions({
    accountNumber: badAccount ? undefined : opt(accountFilter),
    type: opt(filters.applied.type) as TransactionType | undefined,
    from: opt(filters.applied.from),
    to: opt(filters.applied.to),
    page: filters.page,
    size: 25,
  });

  return (
    <>
      <PageHeader title="Transactions" description="Every deposit, withdrawal and transfer across the bank, newest first." />
      <section className="panel">
        <form className="filter-bar" onSubmit={filters.apply}>
          <div className="field grow">
            <label className="label" htmlFor="account">
              Account number
            </label>
            <input id="account" className="input input-sm num" inputMode="numeric" value={filters.draft.accountNumber} onChange={(e) => filters.set('accountNumber', e.target.value)} placeholder="13 digits, either side of a transfer" />
          </div>
          <div className="field">
            <label className="label" htmlFor="type">
              Type
            </label>
            <select id="type" className="select input-sm" value={filters.draft.type} onChange={(e) => filters.set('type', e.target.value)}>
              <option value="">All types</option>
              <option value="DEPOSIT">Deposit</option>
              <option value="WITHDRAWAL">Withdrawal</option>
              <option value="TRANSFER">Transfer</option>
            </select>
          </div>
          <div className="field">
            <label className="label" htmlFor="from">
              From
            </label>
            <input id="from" type="date" className="input input-sm" value={filters.draft.from} onChange={(e) => filters.set('from', e.target.value)} />
          </div>
          <div className="field">
            <label className="label" htmlFor="to">
              To
            </label>
            <input id="to" type="date" className="input input-sm" value={filters.draft.to} onChange={(e) => filters.set('to', e.target.value)} />
          </div>
          <FilterActions active={filters.active} onReset={filters.reset} />
        </form>

        {badAccount || badRange ? (
          <EmptyState title="Check the filters">
            {badAccount ? 'Account numbers have 13 digits and do not start with 0.' : 'The start date must be on or before the end date.'}
          </EmptyState>
        ) : transactions.error ? (
          <div style={{ padding: 16 }}>
            <LoadError error={transactions.error} onRetry={() => void transactions.refetch()} />
          </div>
        ) : !transactions.data ? (
          <TableSkeleton />
        ) : transactions.data.content.length === 0 ? (
          <EmptyState title="No transactions match these filters" />
        ) : (
          <div className="table-wrap" style={{ opacity: transactions.isPlaceholderData ? 0.6 : 1 }}>
            <table className="table">
              <thead>
                <tr>
                  <th scope="col">Date</th>
                  <th scope="col">Type</th>
                  <th scope="col">From</th>
                  <th scope="col">To</th>
                  <th scope="col">Initiated by</th>
                  <th scope="col" className="right">
                    Amount
                  </th>
                </tr>
              </thead>
              <tbody>
                {transactions.data.content.map((tx) => (
                  <tr
                    key={tx.reference}
                    className="clickable"
                    tabIndex={0}
                    onClick={() => navigate(`/admin/transactions/${tx.reference}`)}
                    onKeyDown={(e) => e.key === 'Enter' && navigate(`/admin/transactions/${tx.reference}`)}
                  >
                    <td className="nowrap num">
                      <span className="cell-primary">{formatDate(tx.createdAt)}</span>
                      <span className="cell-secondary" style={{ display: 'block' }}>
                        {formatTime(tx.createdAt)}
                      </span>
                    </td>
                    <td>
                      <span className="cell-primary">{TRANSACTION_TYPE_LABEL[tx.type]}</span>
                      {tx.description && (
                        <span className="cell-secondary" style={{ display: 'block' }}>
                          {tx.description}
                        </span>
                      )}
                    </td>
                    <td className="num nowrap">{tx.fromAccount ? formatAccountNumber(tx.fromAccount) : <span className="subtle">Cash</span>}</td>
                    <td className="num nowrap">{tx.toAccount ? formatAccountNumber(tx.toAccount) : <span className="subtle">Cash</span>}</td>
                    <td className="num">#{tx.initiatedByUserId}</td>
                    <td className="right nowrap cell-primary">
                      <Money amount={tx.amount} currency={tx.currency} />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        {transactions.data && !badAccount && !badRange && <Pagination page={transactions.data} onPageChange={filters.setPage} label="transactions" />}
      </section>
    </>
  );
}
