import { Search } from 'lucide-react';
import { useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { adminApi } from '../../api/admin';
import type { User } from '../../api/types';
import { useAuth } from '../../auth/AuthContext';
import { LoadError } from '../../components/Alert';
import { Badge, UserStatusBadge } from '../../components/Badge';
import { EmptyState } from '../../components/EmptyState';
import { PageHeader } from '../../components/PageHeader';
import { Pagination } from '../../components/Pagination';
import { ReasonDialog } from '../../components/ReasonDialog';
import { TableSkeleton } from '../../components/Skeleton';
import { useToast } from '../../components/Toast';
import { useAdminUsers } from '../../hooks/queries';
import { formatDate } from '../../lib/format';
import { useUrlFilters } from './useUrlFilters';

export function AdminUsersPage() {
  const { user: me } = useAuth();
  const filters = useUrlFilters([] as const);
  const users = useAdminUsers(filters.page, 25);
  const [search, setSearch] = useState('');
  const [target, setTarget] = useState<User | null>(null);
  const queryClient = useQueryClient();
  const toast = useToast();

  const q = search.trim().toLowerCase();
  const rows = (users.data?.content ?? []).filter(
    (u) => !q || u.fullName.toLowerCase().includes(q) || u.email.toLowerCase().includes(q) || String(u.id) === q,
  );
  const disabling = target?.status === 'ACTIVE';

  return (
    <>
      <PageHeader title="Users" description="Everyone with a profile. Disabling a user blocks sign-in and money movement." />
      <section className="panel">
        <div className="filter-bar">
          <div className="field grow">
            <label className="label" htmlFor="user-search">
              Search this page
            </label>
            <div style={{ position: 'relative' }}>
              <Search aria-hidden style={{ position: 'absolute', left: 10, top: 9, width: 14, height: 14, color: 'var(--text-subtle)' }} />
              <input id="user-search" type="search" className="input input-sm" style={{ paddingLeft: 30 }} placeholder="Name, email or user ID" value={search} onChange={(e) => setSearch(e.target.value)} />
            </div>
          </div>
        </div>
        {users.error ? (
          <div style={{ padding: 16 }}>
            <LoadError error={users.error} onRetry={() => void users.refetch()} />
          </div>
        ) : !users.data ? (
          <TableSkeleton />
        ) : rows.length === 0 ? (
          <EmptyState title="No users match">Try a different search.</EmptyState>
        ) : (
          <div className="table-wrap" style={{ opacity: users.isPlaceholderData ? 0.6 : 1 }}>
            <table className="table">
              <thead>
                <tr>
                  <th scope="col">User</th>
                  <th scope="col">ID</th>
                  <th scope="col">Role</th>
                  <th scope="col">Status</th>
                  <th scope="col">Joined</th>
                  <th scope="col" className="right">
                    <span className="visually-hidden">Actions</span>
                  </th>
                </tr>
              </thead>
              <tbody>
                {rows.map((u) => (
                  <tr key={u.id}>
                    <td>
                      <span className="cell-primary">{u.fullName}</span>
                      <span className="cell-secondary" style={{ display: 'block' }}>
                        {u.email}
                      </span>
                    </td>
                    <td className="num">#{u.id}</td>
                    <td>{u.role === 'ADMIN' ? <Badge>Admin</Badge> : <span className="muted">Customer</span>}</td>
                    <td>
                      <UserStatusBadge status={u.status} />
                    </td>
                    <td className="num nowrap">{formatDate(u.createdAt)}</td>
                    <td className="right">
                      {u.id !== me?.id && (
                        <button type="button" className="btn btn-secondary btn-sm" onClick={() => setTarget(u)}>
                          {u.status === 'ACTIVE' ? 'Disable' : 'Enable'}
                        </button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        {users.data && <Pagination page={users.data} onPageChange={filters.setPage} label="users" />}
      </section>

      <ReasonDialog
        open={target !== null}
        onClose={() => setTarget(null)}
        danger={disabling}
        title={disabling ? `Disable ${target?.fullName}?` : `Enable ${target?.fullName}?`}
        description={
          disabling
            ? 'They will not be able to sign in or move money. Their accounts and history are kept.'
            : 'They will be able to sign in and move money again.'
        }
        confirmLabel={disabling ? 'Disable user' : 'Enable user'}
        onConfirm={async (reason) => {
          const updated = disabling ? await adminApi.disableUser(target!.id, reason) : await adminApi.enableUser(target!.id, reason);
          await queryClient.invalidateQueries({ queryKey: ['admin'] });
          toast(`${updated.fullName} is now ${updated.status === 'ACTIVE' ? 'active' : 'disabled'}`);
        }}
      />
    </>
  );
}
