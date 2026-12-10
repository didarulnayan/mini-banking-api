import { useState } from 'react';
import { Link } from 'react-router';
import { useQueryClient } from '@tanstack/react-query';
import { adminApi } from '../../api/admin';
import type { AccountStatus, AdminAccount } from '../../api/types';
import { LoadError } from '../../components/Alert';
import { AccountStatusBadge } from '../../components/Badge';
import { EmptyState } from '../../components/EmptyState';
import { Money } from '../../components/Money';
import { PageHeader } from '../../components/PageHeader';
import { Pagination } from '../../components/Pagination';
import { ReasonDialog } from '../../components/ReasonDialog';
import { TableSkeleton } from '../../components/Skeleton';
import { useToast } from '../../components/Toast';
import { useAdminAccounts } from '../../hooks/queries';
import { ACCOUNT_TYPE_LABEL, formatAccountNumber, formatDate } from '../../lib/format';
import { FilterActions } from './FilterActions';
import { opt, optNumber, useUrlFilters } from './useUrlFilters';

export function AdminAccountsPage() {
  const filters = useUrlFilters(['status', 'ownerId'] as const);
  const accounts = useAdminAccounts({
    status: opt(filters.applied.status) as AccountStatus | undefined,
    ownerId: optNumber(filters.applied.ownerId),
    page: filters.page,
    size: 25,
  });
  const [target, setTarget] = useState<AdminAccount | null>(null);
  const queryClient = useQueryClient();
  const toast = useToast();
  const freezing = target?.status === 'ACTIVE';

  return (
    <>
      <PageHeader title="Accounts" description="Every customer account. Freezing stops all money movement in and out." />
      <section className="panel">
        <form className="filter-bar" onSubmit={filters.apply}>
          <div className="field">
            <label className="label" htmlFor="status">
              Status
            </label>
            <select id="status" className="select input-sm" value={filters.draft.status} onChange={(e) => filters.set('status', e.target.value)}>
              <option value="">Any status</option>
              <option value="ACTIVE">Active</option>
              <option value="FROZEN">Frozen</option>
              <option value="CLOSED">Closed</option>
            </select>
          </div>
          <div className="field">
            <label className="label" htmlFor="owner">
              Owner user ID
            </label>
            <input id="owner" className="input input-sm" inputMode="numeric" style={{ width: 140 }} value={filters.draft.ownerId} onChange={(e) => filters.set('ownerId', e.target.value.replace(/\D/g, ''))} placeholder="e.g. 12" />
          </div>
          <FilterActions active={filters.active} onReset={filters.reset} />
        </form>

        {accounts.error ? (
          <div style={{ padding: 16 }}>
            <LoadError error={accounts.error} onRetry={() => void accounts.refetch()} />
          </div>
        ) : !accounts.data ? (
          <TableSkeleton />
        ) : accounts.data.content.length === 0 ? (
          <EmptyState title="No accounts match these filters" />
        ) : (
          <div className="table-wrap" style={{ opacity: accounts.isPlaceholderData ? 0.6 : 1 }}>
            <table className="table">
              <thead>
                <tr>
                  <th scope="col">Account</th>
                  <th scope="col">Owner</th>
                  <th scope="col">Status</th>
                  <th scope="col" className="right">
                    Balance
                  </th>
                  <th scope="col">Opened</th>
                  <th scope="col" className="right">
                    <span className="visually-hidden">Actions</span>
                  </th>
                </tr>
              </thead>
              <tbody>
                {accounts.data.content.map((a) => (
                  <tr key={a.accountNumber}>
                    <td className="nowrap">
                      <Link to={`/admin/accounts/${a.accountNumber}`} className="link num">
                        {formatAccountNumber(a.accountNumber)}
                      </Link>
                      <span className="cell-secondary" style={{ display: 'block' }}>
                        {ACCOUNT_TYPE_LABEL[a.type]}
                      </span>
                    </td>
                    <td>
                      <span className="cell-primary">{a.ownerEmail}</span>
                      <span className="cell-secondary num" style={{ display: 'block' }}>
                        User #{a.ownerId}
                      </span>
                    </td>
                    <td>
                      <AccountStatusBadge status={a.status} />
                    </td>
                    <td className="right nowrap">
                      <Money amount={a.balance} currency={a.currency} />
                    </td>
                    <td className="num nowrap">{formatDate(a.createdAt)}</td>
                    <td className="right">
                      {a.status !== 'CLOSED' && (
                        <button type="button" className="btn btn-secondary btn-sm" onClick={() => setTarget(a)}>
                          {a.status === 'ACTIVE' ? 'Freeze' : 'Unfreeze'}
                        </button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        {accounts.data && <Pagination page={accounts.data} onPageChange={filters.setPage} label="accounts" />}
      </section>

      <ReasonDialog
        open={target !== null}
        onClose={() => setTarget(null)}
        danger={freezing}
        title={`${freezing ? 'Freeze' : 'Unfreeze'} account ${target ? formatAccountNumber(target.accountNumber) : ''}?`}
        description={
          freezing
            ? `${target?.ownerEmail} will not be able to send or receive money with this account until it is unfrozen.`
            : 'Deposits, withdrawals and transfers will work again.'
        }
        confirmLabel={freezing ? 'Freeze account' : 'Unfreeze account'}
        onConfirm={async (reason) => {
          const n = target!.accountNumber;
          const updated = freezing ? await adminApi.freeze(n, reason) : await adminApi.unfreeze(n, reason);
          await queryClient.invalidateQueries({ queryKey: ['admin'] });
          await queryClient.invalidateQueries({ queryKey: ['accounts', n] });
          toast(`Account ${formatAccountNumber(n)} is now ${updated.status.toLowerCase()}`);
        }}
      />
    </>
  );
}
