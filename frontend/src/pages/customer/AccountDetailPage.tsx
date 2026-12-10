import { ArrowDownToLine, ArrowUpFromLine, Send } from 'lucide-react';
import { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { accountsApi } from '../../api/accounts';
import type { Account } from '../../api/types';
import { Alert, LoadError } from '../../components/Alert';
import { AccountStatusBadge } from '../../components/Badge';
import { ConfirmDialog } from '../../components/ConfirmDialog';
import { CopyButton } from '../../components/CopyButton';
import { Money } from '../../components/Money';
import { PageHeader } from '../../components/PageHeader';
import { Skeleton } from '../../components/Skeleton';
import { useToast } from '../../components/Toast';
import { StatementPanel } from '../../components/transactions/StatementPanel';
import { queryKeys, useAccount, useStatement } from '../../hooks/queries';
import { transferredToday } from '../../lib/activity';
import { ACCOUNT_TYPE_LABEL, formatAccountNumber, formatDate, splitMoney, todayBusinessDate } from '../../lib/format';
import styles from './AccountDetailPage.module.css';

/**
 * One account: balance, limits, actions and its statement.
 * Admins see the same page (read-only) from the admin console.
 */
export function AccountDetailPage({ admin = false }: { admin?: boolean }) {
  const { accountNumber = '' } = useParams();
  const account = useAccount(accountNumber);
  const backLink = admin ? { to: '/admin/accounts', label: 'Accounts' } : { to: '/accounts', label: 'Accounts' };

  if (account.error) {
    return (
      <>
        <PageHeader title="Account" back={backLink} />
        <LoadError error={account.error} onRetry={() => void account.refetch()} />
      </>
    );
  }

  const data = account.data;
  return (
    <>
      <PageHeader
        back={backLink}
        title={data ? `${ACCOUNT_TYPE_LABEL[data.type]} account` : <Skeleton width={180} height={24} />}
        description={
          <span className={styles.numberLine}>
            <span className="num">{formatAccountNumber(accountNumber)}</span>
            <CopyButton value={accountNumber} label="Copy account number" />
          </span>
        }
        actions={data && !admin && data.status === 'ACTIVE' && <AccountActions accountNumber={accountNumber} />}
      />

      {data?.status === 'FROZEN' && (
        <Alert tone="warning" title="This account is frozen" className="stack-gap">
          {admin
            ? 'Deposits, withdrawals and transfers are blocked until it is unfrozen.'
            : 'Money cannot move in or out while the bank reviews it. Your balance and history are still available.'}
        </Alert>
      )}
      {data?.status === 'CLOSED' && (
        <Alert tone="info" title="This account is closed" className="stack-gap">
          Closed on {formatDate(data.closedAt!)}. Its history is kept for your records.
        </Alert>
      )}

      {data ? <Summary account={data} admin={admin} /> : <Skeleton height={96} style={{ marginBottom: 24 }} />}

      <StatementPanel
        accountNumber={accountNumber}
        currency={data?.currency ?? 'BDT'}
        detailPath={admin ? (ref) => `/admin/transactions/${ref}` : undefined}
      />
    </>
  );
}

function AccountActions({ accountNumber }: { accountNumber: string }) {
  const q = `?account=${accountNumber}`;
  return (
    <>
      <Link to={`/move/transfer${q}`} className="btn btn-primary">
        <Send aria-hidden /> Transfer
      </Link>
      <Link to={`/move/deposit${q}`} className="btn btn-secondary">
        <ArrowDownToLine aria-hidden /> Deposit
      </Link>
      <Link to={`/move/withdraw${q}`} className="btn btn-secondary">
        <ArrowUpFromLine aria-hidden /> Withdraw
      </Link>
    </>
  );
}

function Summary({ account, admin }: { account: Account; admin: boolean }) {
  const today = todayBusinessDate();
  const todayLines = useStatement(account.accountNumber, { from: today, to: today, size: 100 });
  const used = todayLines.data ? transferredToday(todayLines.data.content, today) : null;
  const usedPct = used === null ? 0 : Math.min(100, (used / account.dailyTransferLimit) * 100);
  const { whole, fraction } = splitMoney(account.balance, account.currency);
  const [closing, setClosing] = useState(false);

  return (
    <section className={styles.summary} aria-label="Account summary">
      <div className={styles.balanceBlock}>
        <span className="eyebrow">Balance</span>
        <p className={`${styles.balance} num`}>
          {whole}
          <span className={styles.fraction}>{fraction}</span>
        </p>
        <AccountStatusBadge status={account.status} />
      </div>

      <div className={styles.limit}>
        <div className={styles.limitHead}>
          <span className="muted">Transferred today</span>
          <span className="num">
            {used === null ? '—' : <Money amount={used} currency={account.currency} />}
            <span className="subtle"> of </span>
            <Money amount={account.dailyTransferLimit} currency={account.currency} />
          </span>
        </div>
        <div
          className={styles.meter}
          role="meter"
          aria-label="Daily transfer limit used"
          aria-valuemin={0}
          aria-valuemax={account.dailyTransferLimit}
          aria-valuenow={used ?? 0}
        >
          <span style={{ width: `${usedPct}%` }} />
        </div>
        <span className="hint">Resets at midnight, Dhaka time. Deposits and withdrawals don't count.</span>
      </div>

      <dl className={styles.facts}>
        <div>
          <dt>Currency</dt>
          <dd>{account.currency}</dd>
        </div>
        <div>
          <dt>Opened</dt>
          <dd className="num">{formatDate(account.createdAt)}</dd>
        </div>
        {!admin && account.status === 'ACTIVE' && (
          <div>
            <dt>Close account</dt>
            <dd>
              <button type="button" className={styles.closeLink} onClick={() => setClosing(true)}>
                Close…
              </button>
            </dd>
          </div>
        )}
      </dl>

      {!admin && <CloseAccountDialog account={account} open={closing} onClose={() => setClosing(false)} />}
    </section>
  );
}

function CloseAccountDialog({ account, open, onClose }: { account: Account; open: boolean; onClose: () => void }) {
  const queryClient = useQueryClient();
  const navigate = useNavigate();
  const toast = useToast();
  const hasBalance = account.balance !== 0;
  const mutation = useMutation({
    mutationFn: () => accountsApi.close(account.accountNumber),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: queryKeys.accounts });
      toast('Account closed');
      navigate('/accounts');
    },
  });

  return (
    <ConfirmDialog
      open={open}
      onClose={onClose}
      danger
      confirmDisabled={hasBalance}
      title="Close this account?"
      description={`${ACCOUNT_TYPE_LABEL[account.type]} account ${formatAccountNumber(account.accountNumber)}`}
      confirmLabel="Close account"
      busyLabel="Closing…"
      onConfirm={() => mutation.mutateAsync()}
    >
      {hasBalance ? (
        <Alert tone="warning">
          This account still holds <Money amount={account.balance} currency={account.currency} />. Transfer or withdraw it first: only
          an empty account can be closed.
        </Alert>
      ) : (
        <p className="muted">Closing is permanent. You will keep access to its history, but no money can move in or out again.</p>
      )}
    </ConfirmDialog>
  );
}
