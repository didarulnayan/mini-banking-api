import { useSearchParams } from 'react-router';
import { LoadError } from '../../components/Alert';
import { EmptyState } from '../../components/EmptyState';
import { PageHeader } from '../../components/PageHeader';
import { TableSkeleton } from '../../components/Skeleton';
import { StatementPanel } from '../../components/transactions/StatementPanel';
import { useAccounts } from '../../hooks/queries';
import { ACCOUNT_TYPE_LABEL, formatAccountNumber } from '../../lib/format';
import { Link } from 'react-router';

/** History for one account at a time (the API's statements are per account). */
export function TransactionsPage() {
  const accounts = useAccounts();
  const [params, setParams] = useSearchParams();
  const all = accounts.data ?? [];
  const selectedNumber = params.get('account') ?? all.find((a) => a.status !== 'CLOSED')?.accountNumber ?? all[0]?.accountNumber;
  const selected = all.find((a) => a.accountNumber === selectedNumber);

  return (
    <>
      <PageHeader
        title="Transactions"
        description="Statements for each of your accounts. Times are shown in Dhaka time."
        actions={
          all.length > 1 && (
            <div className="field" style={{ minWidth: 260 }}>
              <label className="visually-hidden" htmlFor="account-select">
                Account
              </label>
              <select
                id="account-select"
                className="select"
                value={selectedNumber}
                onChange={(e) => setParams({ account: e.target.value }, { replace: true })}
              >
                {all.map((a) => (
                  <option key={a.accountNumber} value={a.accountNumber}>
                    {ACCOUNT_TYPE_LABEL[a.type]} · {formatAccountNumber(a.accountNumber)}
                    {a.status !== 'ACTIVE' ? ` (${a.status.toLowerCase()})` : ''}
                  </option>
                ))}
              </select>
            </div>
          )
        }
      />
      {accounts.error ? (
        <LoadError error={accounts.error} onRetry={() => void accounts.refetch()} />
      ) : accounts.isLoading ? (
        <section className="panel">
          <TableSkeleton />
        </section>
      ) : !selected ? (
        <section className="panel">
          <EmptyState title="No accounts yet" action={<Link to="/accounts?open=1" className="btn btn-primary">Open an account</Link>}>
            Once you open an account, its transactions appear here.
          </EmptyState>
        </section>
      ) : (
        <StatementPanel
          key={selected.accountNumber}
          accountNumber={selected.accountNumber}
          currency={selected.currency}
          title={`${ACCOUNT_TYPE_LABEL[selected.type]} · ${formatAccountNumber(selected.accountNumber)}`}
        />
      )}
    </>
  );
}
