import type { AccountStatus, AuditOutcome, UserStatus } from '../api/types';

type Tone = 'neutral' | 'positive' | 'warning' | 'negative';

export function Badge({ tone = 'neutral', children }: { tone?: Tone; children: React.ReactNode }) {
  return <span className={`badge ${tone === 'neutral' ? '' : `badge-${tone}`}`}>{children}</span>;
}

const ACCOUNT_STATUS: Record<AccountStatus, { tone: Tone; label: string }> = {
  ACTIVE: { tone: 'positive', label: 'Active' },
  FROZEN: { tone: 'warning', label: 'Frozen' },
  CLOSED: { tone: 'neutral', label: 'Closed' },
};
export function AccountStatusBadge({ status }: { status: AccountStatus }) {
  const { tone, label } = ACCOUNT_STATUS[status];
  return <Badge tone={tone}>{label}</Badge>;
}

export function UserStatusBadge({ status }: { status: UserStatus }) {
  return status === 'ACTIVE' ? <Badge tone="positive">Active</Badge> : <Badge tone="negative">Disabled</Badge>;
}

export function OutcomeBadge({ outcome }: { outcome: AuditOutcome }) {
  return outcome === 'SUCCESS' ? <Badge tone="positive">Success</Badge> : <Badge tone="negative">Failed</Badge>;
}
