import { CheckCircle2 } from 'lucide-react';
import { useEffect, useMemo, useRef, useState, type FormEvent } from 'react';
import { Link, NavLink, useNavigate, useParams, useSearchParams } from 'react-router';
import { useQueryClient } from '@tanstack/react-query';
import { ApiError } from '../../api/client';
import { transactionsApi } from '../../api/transactions';
import type { Account, TransactionResult } from '../../api/types';
import { Alert, LoadError } from '../../components/Alert';
import { AmountInput } from '../../components/AmountInput';
import { ConfirmDialog } from '../../components/ConfirmDialog';
import { CopyButton } from '../../components/CopyButton';
import { EmptyState } from '../../components/EmptyState';
import { Field } from '../../components/Field';
import { Money } from '../../components/Money';
import { PageHeader } from '../../components/PageHeader';
import { Skeleton } from '../../components/Skeleton';
import { useAccounts, useStatement } from '../../hooks/queries';
import { transferredToday } from '../../lib/activity';
import { ACCOUNT_TYPE_LABEL, formatAccountNumber, formatDateTime, formatMoney, todayBusinessDate } from '../../lib/format';
import { isValidAccountNumber, normalizeAccountNumber, validateAmount } from '../../lib/validation';
import styles from './MoveMoneyPage.module.css';

type Kind = 'transfer' | 'deposit' | 'withdraw';

const COPY: Record<Kind, { title: string; verb: string; done: string; description: string }> = {
  transfer: { title: 'Transfer', verb: 'Send', done: 'Transfer complete', description: 'Send money to one of your accounts or to someone else.' },
  deposit: { title: 'Deposit', verb: 'Deposit', done: 'Deposit complete', description: 'Add money to one of your accounts.' },
  withdraw: { title: 'Withdraw', verb: 'Withdraw', done: 'Withdrawal complete', description: 'Take money out of one of your accounts.' },
};

export function MoveMoneyPage() {
  const { kind: rawKind } = useParams();
  const kind: Kind = rawKind === 'deposit' || rawKind === 'withdraw' ? rawKind : 'transfer';
  const accounts = useAccounts();
  const [result, setResult] = useState<TransactionResult | null>(null);

  // Switching between transfer / deposit / withdraw starts a fresh form.
  useEffect(() => setResult(null), [kind]);

  const active = (accounts.data ?? []).filter((a) => a.status === 'ACTIVE');

  return (
    <>
      <PageHeader title="Move money" description={COPY[kind].description} />
      <nav className={`segmented ${styles.kindNav}`} aria-label="Type of payment">
        {(['transfer', 'deposit', 'withdraw'] as const).map((k) => (
          <NavLink key={k} to={`/move/${k}`} className={({ isActive }) => (isActive ? styles.kindActive : '')} aria-current={kind === k ? 'page' : undefined}>
            {COPY[k].title}
          </NavLink>
        ))}
      </nav>

      <div className={styles.layout}>
        {accounts.error ? (
          <LoadError error={accounts.error} onRetry={() => void accounts.refetch()} />
        ) : accounts.isLoading ? (
          <section className={`panel ${styles.card}`}>
            <Skeleton height={300} />
          </section>
        ) : active.length === 0 ? (
          <section className="panel">
            <EmptyState title="No active account" action={<Link to="/accounts?open=1" className="btn btn-primary">Open an account</Link>}>
              You need an active account to move money.
            </EmptyState>
          </section>
        ) : result ? (
          <Receipt kind={kind} result={result} onAgain={() => setResult(null)} />
        ) : (
          <MoveForm key={kind} kind={kind} accounts={active} onDone={setResult} />
        )}
        <aside className={styles.aside}>
          <h2 className="eyebrow">How it works</h2>
          <ul>
            <li>You review every payment before it is sent.</li>
            <li>A payment is only shown as complete once the bank has recorded it.</li>
            <li>If the connection drops, retrying is safe: the same payment is never made twice.</li>
            {kind === 'transfer' && <li>Each account has a daily transfer limit that resets at midnight, Dhaka time.</li>}
          </ul>
        </aside>
      </div>
    </>
  );
}

interface MoveFormProps {
  kind: Kind;
  accounts: Account[];
  onDone: (result: TransactionResult) => void;
}

function MoveForm({ kind, accounts, onDone }: MoveFormProps) {
  const [params] = useSearchParams();
  const queryClient = useQueryClient();
  const preselected = accounts.find((a) => a.accountNumber === params.get('account'))?.accountNumber;
  const [from, setFrom] = useState(preselected ?? accounts[0]!.accountNumber);
  const [recipientMode, setRecipientMode] = useState<'own' | 'other'>(accounts.length > 1 ? 'own' : 'other');
  const [ownTo, setOwnTo] = useState(accounts.find((a) => a.accountNumber !== from)?.accountNumber ?? '');
  const [otherTo, setOtherTo] = useState('');
  const [amount, setAmount] = useState('');
  const [description, setDescription] = useState('');
  const [errors, setErrors] = useState<Record<string, string | null>>({});
  const [reviewing, setReviewing] = useState(false);

  const source = accounts.find((a) => a.accountNumber === from)!;
  const ownTargets = accounts.filter((a) => a.accountNumber !== from);
  const to = recipientMode === 'own' ? ownTo : normalizeAccountNumber(otherTo);

  // Today's outgoing transfers, so we can warn before the server rejects a payment over the limit.
  const today = todayBusinessDate();
  const todayLines = useStatement(kind === 'transfer' ? from : undefined, { from: today, to: today, size: 100 });
  const remainingToday = todayLines.data
    ? Math.max(0, source.dailyTransferLimit - transferredToday(todayLines.data.content, today))
    : undefined;

  // One idempotency key per reviewed payment. Any change to the payment makes a new key.
  const keyRef = useRef<string | null>(null);
  const paymentSignature = useMemo(() => JSON.stringify([kind, from, to, amount, description]), [kind, from, to, amount, description]);
  useEffect(() => {
    keyRef.current = null;
  }, [paymentSignature]);

  useEffect(() => {
    if (recipientMode === 'own' && !ownTargets.some((a) => a.accountNumber === ownTo)) setOwnTo(ownTargets[0]?.accountNumber ?? '');
  }, [from, recipientMode, ownTargets, ownTo]);

  const validate = () => {
    const next: Record<string, string | null> = {};
    let max: number | undefined;
    let maxLabel: string | undefined;
    if (kind !== 'deposit') {
      max = source.balance;
      maxLabel = `This is more than the available balance of ${formatMoney(source.balance, source.currency)}`;
    }
    if (kind === 'transfer' && remainingToday !== undefined && remainingToday < source.balance) {
      max = remainingToday;
      maxLabel = `You can transfer up to ${formatMoney(remainingToday, source.currency)} more today from this account`;
    }
    next.amount = validateAmount(amount, { max, maxLabel });
    if (kind === 'transfer') {
      if (recipientMode === 'own') next.to = to ? null : 'Choose an account';
      else if (!to) next.to = 'Enter the 13-digit account number';
      else if (!/^\d{13}$/.test(to)) next.to = 'Account numbers have 13 digits';
      else if (!isValidAccountNumber(to)) next.to = "This account number isn't valid. Check each digit";
      else if (to === from) next.to = 'Choose a different account from the one you are sending from';
      else next.to = null;
    }
    return next;
  };

  const review = (event: FormEvent) => {
    event.preventDefault();
    const next = validate();
    setErrors(next);
    if (Object.values(next).some(Boolean)) return;
    keyRef.current ??= crypto.randomUUID();
    setReviewing(true);
  };

  const submit = async () => {
    const key = keyRef.current ?? (keyRef.current = crypto.randomUUID());
    const body = { amount: Number(amount), description: description.trim() || undefined };
    try {
      const result =
        kind === 'transfer'
          ? await transactionsApi.transfer({ ...body, fromAccount: from, toAccount: to }, key)
          : kind === 'deposit'
            ? await transactionsApi.deposit(from, body, key)
            : await transactionsApi.withdraw(from, body, key);
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: ['accounts'] }),
        queryClient.invalidateQueries({ queryKey: ['transactions'] }),
      ]);
      onDone(result);
    } catch (error) {
      if (error instanceof ApiError && error.code === 'NETWORK_ERROR') {
        // The server may or may not have received it. Same key => retrying cannot pay twice.
        throw new ApiError(0, 'NETWORK_ERROR', "We couldn't confirm this payment because the connection dropped. It's safe to try again: it will not be made twice.");
      }
      if (error instanceof ApiError && error.status < 500) keyRef.current = null; // rejected: a new attempt is a new payment
      throw error;
    }
  };

  const amountNumber = Number(amount);
  const target = recipientMode === 'own' ? accounts.find((a) => a.accountNumber === to) : undefined;
  const fromLabel = kind === 'deposit' ? 'Into' : 'From';

  return (
    <section className={`panel ${styles.card}`}>
      <form onSubmit={review} noValidate>
        <Field label={fromLabel} aside={kind !== 'deposit' && <>Available <Money amount={source.balance} currency={source.currency} /></>}>
          <select className="select" value={from} onChange={(e) => setFrom(e.target.value)}>
            {accounts.map((a) => (
              <option key={a.accountNumber} value={a.accountNumber}>
                {ACCOUNT_TYPE_LABEL[a.type]} · {formatAccountNumber(a.accountNumber)} · {formatMoney(a.balance, a.currency)}
              </option>
            ))}
          </select>
        </Field>

        {kind === 'transfer' && (
          <div className="field">
            <div className="label-row">
              <span className="label" id="to-label">
                To
              </span>
              <div className="segmented" role="group" aria-labelledby="to-label">
                <button type="button" aria-pressed={recipientMode === 'own'} onClick={() => setRecipientMode('own')} disabled={ownTargets.length === 0}>
                  My account
                </button>
                <button type="button" aria-pressed={recipientMode === 'other'} onClick={() => setRecipientMode('other')}>
                  Someone else
                </button>
              </div>
            </div>
            {recipientMode === 'own' ? (
              <Field label={<span className="visually-hidden">Your receiving account</span>} error={errors.to}>
                <select className="select" value={ownTo} onChange={(e) => setOwnTo(e.target.value)}>
                  {ownTargets.map((a) => (
                    <option key={a.accountNumber} value={a.accountNumber}>
                      {ACCOUNT_TYPE_LABEL[a.type]} · {formatAccountNumber(a.accountNumber)}
                    </option>
                  ))}
                </select>
              </Field>
            ) : (
              <Field
                label={<span className="visually-hidden">Recipient account number</span>}
                error={errors.to}
                hint="13 digits. Check it carefully: transfers can't be reversed."
              >
                <input
                  className="input num"
                  inputMode="numeric"
                  autoComplete="off"
                  placeholder="1234 5678 9012 3"
                  value={otherTo}
                  onChange={(e) => setOtherTo(e.target.value.replace(/[^\d\s]/g, '').slice(0, 17))}
                />
              </Field>
            )}
          </div>
        )}

        <Field
          label="Amount"
          error={errors.amount}
          hint={
            kind === 'transfer' && remainingToday !== undefined
              ? `You can transfer up to ${formatMoney(remainingToday, source.currency)} more today from this account.`
              : undefined
          }
        >
          <AmountInput value={amount} onChange={(e) => setAmount(e.target.value.replace(/[^\d.]/g, ''))} />
        </Field>

        <Field label="Reference" hint="Optional. Shown on your statement.">
          <input className="input" maxLength={140} value={description} onChange={(e) => setDescription(e.target.value)} placeholder={kind === 'transfer' ? 'e.g. Rent for December' : 'e.g. Salary'} />
        </Field>

        <button type="submit" className="btn btn-primary btn-block btn-lg">
          Review {COPY[kind].title.toLowerCase()}
        </button>
      </form>

      <ConfirmDialog
        open={reviewing}
        onClose={() => setReviewing(false)}
        title={`Confirm ${COPY[kind].title.toLowerCase()}`}
        description="Please check the details. This can't be undone once confirmed."
        confirmLabel={`${COPY[kind].verb} ${Number.isFinite(amountNumber) ? formatMoney(amountNumber, source.currency) : ''}`}
        busyLabel="Processing…"
        onConfirm={submit}
      >
        <p className={`${styles.reviewAmount} num`}>{Number.isFinite(amountNumber) && formatMoney(amountNumber, source.currency)}</p>
        <dl className="kv">
          <dt>{fromLabel}</dt>
          <dd>
            {ACCOUNT_TYPE_LABEL[source.type]} · <span className="num">{formatAccountNumber(source.accountNumber)}</span>
          </dd>
          {kind === 'transfer' && (
            <>
              <dt>To</dt>
              <dd>
                {target ? `${ACCOUNT_TYPE_LABEL[target.type]} · ` : ''}
                <span className="num">{formatAccountNumber(to)}</span>
              </dd>
            </>
          )}
          {description.trim() && (
            <>
              <dt>Reference</dt>
              <dd>{description.trim()}</dd>
            </>
          )}
        </dl>
      </ConfirmDialog>
    </section>
  );
}

function Receipt({ kind, result, onAgain }: { kind: Kind; result: TransactionResult; onAgain: () => void }) {
  const navigate = useNavigate();
  const tx = result.transaction;
  const headingRef = useRef<HTMLHeadingElement>(null);
  useEffect(() => headingRef.current?.focus(), []);

  return (
    <section className={`panel ${styles.card} ${styles.receipt}`} aria-labelledby="receipt-title">
      <CheckCircle2 className={styles.receiptIcon} aria-hidden />
      <h2 id="receipt-title" ref={headingRef} tabIndex={-1} className={styles.receiptTitle}>
        {COPY[kind].done}
      </h2>
      <p className={`${styles.receiptAmount} num`}>{formatMoney(tx.amount, tx.currency)}</p>
      {result.replayed && (
        <Alert tone="info" className="stack-gap">
          This payment had already been processed, so it was not made again. These are the original details.
        </Alert>
      )}
      <dl className="kv">
        {tx.fromAccount && (
          <>
            <dt>From</dt>
            <dd className="num">{formatAccountNumber(tx.fromAccount)}</dd>
          </>
        )}
        {tx.toAccount && (
          <>
            <dt>To</dt>
            <dd className="num">{formatAccountNumber(tx.toAccount)}</dd>
          </>
        )}
        {tx.description && (
          <>
            <dt>Reference</dt>
            <dd>{tx.description}</dd>
          </>
        )}
        <dt>Date</dt>
        <dd className="num">{formatDateTime(tx.createdAt)}</dd>
        {tx.balanceAfter !== null && (
          <>
            <dt>New balance</dt>
            <dd>
              <Money amount={tx.balanceAfter} currency={tx.currency} />
            </dd>
          </>
        )}
        <dt>Transaction ID</dt>
        <dd className={styles.reference}>
          <span className="mono">{tx.reference.slice(0, 8)}…</span>
          <CopyButton value={tx.reference} label="Copy transaction ID" />
        </dd>
      </dl>
      <div className={styles.receiptActions}>
        <button type="button" className="btn btn-secondary" onClick={() => navigate(`/transactions/${tx.reference}`)}>
          View details
        </button>
        <button type="button" className="btn btn-primary" onClick={onAgain}>
          New {COPY[kind].title.toLowerCase()}
        </button>
      </div>
    </section>
  );
}
