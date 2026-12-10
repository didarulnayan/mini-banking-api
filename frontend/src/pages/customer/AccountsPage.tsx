import { ChevronRight, Plus } from 'lucide-react';
import { useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { accountsApi } from '../../api/accounts';
import type { AccountType } from '../../api/types';
import { LoadError } from '../../components/Alert';
import { AccountStatusBadge } from '../../components/Badge';
import { ConfirmDialog } from '../../components/ConfirmDialog';
import { EmptyState } from '../../components/EmptyState';
import { Money } from '../../components/Money';
import { PageHeader } from '../../components/PageHeader';
import { TableSkeleton } from '../../components/Skeleton';
import { useToast } from '../../components/Toast';
import { queryKeys, useAccounts } from '../../hooks/queries';
import { ACCOUNT_TYPE_LABEL, formatAccountNumber, formatDate } from '../../lib/format';
import styles from './AccountsPage.module.css';

const TYPE_INFO: Record<AccountType, string> = {
  SAVINGS: 'For money you keep. Lower daily transfer limit.',
  CURRENT: 'For everyday spending. Higher daily transfer limit.',
};

export function AccountsPage() {
  const accounts = useAccounts();
  const [params, setParams] = useSearchParams();
  const [showClosed, setShowClosed] = useState(false);
  const opening = params.get('open') === '1';

  const list = (accounts.data ?? []).filter((a) => showClosed || a.status !== 'CLOSED');
  const closedCount = (accounts.data ?? []).filter((a) => a.status === 'CLOSED').length;

  return (
    <>
      <PageHeader
        title="Accounts"
        description="Your savings and current accounts."
        actions={
          <button type="button" className="btn btn-primary" onClick={() => setParams({ open: '1' })}>
            <Plus aria-hidden /> Open account
          </button>
        }
      />

      {accounts.error ? (
        <LoadError error={accounts.error} onRetry={() => void accounts.refetch()} />
      ) : (
        <section className="panel">
          {accounts.isLoading ? (
            <TableSkeleton rows={3} />
          ) : list.length === 0 ? (
            <EmptyState
              title="No open accounts"
              action={
                <button type="button" className="btn btn-primary" onClick={() => setParams({ open: '1' })}>
                  Open an account
                </button>
              }
            >
              Open a savings or current account to start depositing and sending money.
            </EmptyState>
          ) : (
            <ul className={styles.list}>
              {list.map((account) => (
                <li key={account.accountNumber}>
                  <Link to={`/accounts/${account.accountNumber}`} className={styles.row}>
                    <span className={styles.identity}>
                      <span className={styles.name}>{ACCOUNT_TYPE_LABEL[account.type]} account</span>
                      <span className={`${styles.number} num`}>{formatAccountNumber(account.accountNumber)}</span>
                    </span>
                    <span className={styles.status}>
                      <AccountStatusBadge status={account.status} />
                    </span>
                    <span className={styles.meta}>
                      <span className="cell-secondary">Daily transfer limit</span>
                      <Money amount={account.dailyTransferLimit} currency={account.currency} />
                    </span>
                    <span className={styles.meta}>
                      <span className="cell-secondary">Opened</span>
                      <span className="num">{formatDate(account.createdAt)}</span>
                    </span>
                    <span className={styles.balance}>
                      <span className="cell-secondary">Balance</span>
                      <Money amount={account.balance} currency={account.currency} />
                    </span>
                    <ChevronRight className={styles.chevron} aria-hidden />
                  </Link>
                </li>
              ))}
            </ul>
          )}
        </section>
      )}

      {closedCount > 0 && (
        <button type="button" className="btn btn-ghost btn-sm" style={{ marginTop: 12 }} onClick={() => setShowClosed((v) => !v)}>
          {showClosed ? 'Hide closed accounts' : `Show ${closedCount} closed ${closedCount === 1 ? 'account' : 'accounts'}`}
        </button>
      )}

      <OpenAccountDialog open={opening} onClose={() => setParams({})} />
    </>
  );
}

function OpenAccountDialog({ open, onClose }: { open: boolean; onClose: () => void }) {
  const [type, setType] = useState<AccountType>('SAVINGS');
  const queryClient = useQueryClient();
  const toast = useToast();
  const mutation = useMutation({
    mutationFn: () => accountsApi.open(type),
    onSuccess: (account) => {
      void queryClient.invalidateQueries({ queryKey: queryKeys.accounts });
      toast(`${ACCOUNT_TYPE_LABEL[account.type]} account ${formatAccountNumber(account.accountNumber)} is open`);
    },
  });

  return (
    <ConfirmDialog
      open={open}
      onClose={onClose}
      title="Open an account"
      description="Accounts are in Bangladeshi taka (BDT) and ready to use immediately."
      confirmLabel="Open account"
      busyLabel="Opening…"
      onConfirm={() => mutation.mutateAsync()}
    >
      <fieldset className={styles.choices}>
        <legend className="visually-hidden">Account type</legend>
        {(['SAVINGS', 'CURRENT'] as const).map((option) => (
          <label key={option} className={`${styles.choice} ${type === option ? styles.choiceSelected : ''}`}>
            <input type="radio" name="account-type" value={option} checked={type === option} onChange={() => setType(option)} />
            <span>
              <span className={styles.choiceTitle}>{ACCOUNT_TYPE_LABEL[option]}</span>
              <span className={styles.choiceText}>{TYPE_INFO[option]}</span>
            </span>
          </label>
        ))}
      </fieldset>
    </ConfirmDialog>
  );
}
