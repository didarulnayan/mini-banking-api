import { useAuth } from '../../auth/AuthContext';
import { Alert } from '../../components/Alert';
import { UserStatusBadge } from '../../components/Badge';
import { PageHeader } from '../../components/PageHeader';
import { formatDate, formatDateTime } from '../../lib/format';
import styles from './ProfilePage.module.css';

/**
 * Profile and settings. The API currently exposes the profile read-only (GET /users/me):
 * there are no endpoints to change name, email or password, so we say so instead of
 * showing controls that do nothing.
 */
export function ProfilePage() {
  const { user, expiresAt, logout } = useAuth();
  if (!user) return null;

  return (
    <>
      <PageHeader title="Profile and settings" />
      <div className={styles.grid}>
        <section aria-labelledby="personal-title">
          <h2 id="personal-title" className={styles.sectionTitle}>
            Personal details
          </h2>
          <p className={styles.sectionText}>The details the bank holds for you.</p>
        </section>
        <div className="panel">
          <dl className={`kv ${styles.kv}`}>
            <dt>Full name</dt>
            <dd>{user.fullName}</dd>
            <dt>Email</dt>
            <dd>{user.email}</dd>
            <dt>Customer number</dt>
            <dd className="num">{String(user.id).padStart(6, '0')}</dd>
            <dt>Member since</dt>
            <dd className="num">{formatDate(user.createdAt)}</dd>
            <dt>Status</dt>
            <dd>
              <UserStatusBadge status={user.status} />
            </dd>
          </dl>
        </div>

        <section aria-labelledby="security-title">
          <h2 id="security-title" className={styles.sectionTitle}>
            Security
          </h2>
          <p className={styles.sectionText}>How your sign-in is protected.</p>
        </section>
        <div className="panel">
          <dl className={`kv ${styles.kv}`}>
            <dt>Password</dt>
            <dd>Stored as a BCrypt hash, never in plain text</dd>
            <dt>This session ends</dt>
            <dd className="num">{expiresAt ? formatDateTime(expiresAt) : '—'}</dd>
          </dl>
          <div className={styles.actions}>
            <button type="button" className="btn btn-secondary" onClick={() => logout('manual')}>
              Sign out
            </button>
          </div>
        </div>

        <section aria-labelledby="changes-title">
          <h2 id="changes-title" className={styles.sectionTitle}>
            Changes
          </h2>
        </section>
        <Alert tone="info" title="Changing your details isn't available yet">
          This version of the banking API doesn't support updating your name, email or password. When it does, the controls will
          appear here.
        </Alert>
      </div>
    </>
  );
}
