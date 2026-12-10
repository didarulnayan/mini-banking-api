import type { ReactNode } from 'react';
import { Wordmark } from '../components/Wordmark';
import styles from './AuthLayout.module.css';

/**
 * Sign-in and registration. The left panel states real properties of this system,
 * not marketing claims.
 */
export function AuthLayout({ title, subtitle, children, footer }: { title: string; subtitle?: string; children: ReactNode; footer?: ReactNode }) {
  return (
    <div className={styles.page}>
      <aside className={styles.brandPanel}>
        <Wordmark inverted />
        <div className={styles.statement}>
          <p className={styles.lead}>Everyday banking with a ledger you can trust.</p>
          <ul className={styles.facts}>
            <li>Every payment is recorded twice, as a debit and a credit, and the books must balance.</li>
            <li>Payments are protected against double-submission.</li>
            <li>Every sign-in and money movement is written to an audit log.</li>
          </ul>
        </div>
        <p className={styles.small}>Portfolio project. Not a real bank: no real money moves.</p>
      </aside>
      <main className={styles.formSide}>
        <div className={styles.mobileBrand}>
          <Wordmark />
        </div>
        <div className={styles.formBox}>
          <h1 className={styles.title}>{title}</h1>
          {subtitle && <p className={styles.subtitle}>{subtitle}</p>}
          <div className={styles.form}>{children}</div>
          {footer && <div className={styles.footer}>{footer}</div>}
        </div>
      </main>
    </div>
  );
}
