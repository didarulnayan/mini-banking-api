import { LogOut } from 'lucide-react';
import { NavLink, Outlet, useLocation } from 'react-router';
import { useEffect, useRef } from 'react';
import { useAuth } from '../auth/AuthContext';
import { Wordmark } from '../components/Wordmark';
import styles from './AppShell.module.css';
import { adminNav, customerNav } from './navigation';

/**
 * The frame around every signed-in page.
 * Desktop: fixed sidebar. Phones: compact top bar and a bottom tab bar within thumb reach.
 */
export function AppShell({ variant }: { variant: 'customer' | 'admin' }) {
  const { user, logout } = useAuth();
  const items = variant === 'admin' ? adminNav : customerNav;
  const mainRef = useRef<HTMLElement>(null);
  const location = useLocation();

  // On navigation, move focus to the page so screen readers announce the new content.
  useEffect(() => {
    mainRef.current?.focus({ preventScroll: true });
    window.scrollTo(0, 0);
  }, [location.pathname]);

  return (
    <div className={`${styles.shell} ${variant === 'admin' ? styles.admin : ''}`}>
      <a href="#main" className={styles.skip}>
        Skip to content
      </a>

      <aside className={styles.sidebar}>
        <div className={styles.brand}>
          <Wordmark inverted />
          {variant === 'admin' && <span className={styles.consoleLabel}>Operations</span>}
        </div>
        <nav aria-label="Main" className={styles.nav}>
          {items.map(({ to, label, icon: Icon, end }) => (
            <NavLink key={to} to={to} end={end} className={({ isActive }) => `${styles.navItem} ${isActive ? styles.active : ''}`}>
              <Icon aria-hidden />
              {label}
            </NavLink>
          ))}
        </nav>
        <div className={styles.user}>
          <div className={styles.avatar} aria-hidden>
            {initials(user?.fullName ?? '')}
          </div>
          <div className={styles.userText}>
            <span className={styles.userName}>{user?.fullName}</span>
            <span className={styles.userEmail}>{user?.email}</span>
          </div>
          <button type="button" className={styles.signOut} onClick={() => logout('manual')} aria-label="Sign out" title="Sign out">
            <LogOut aria-hidden />
          </button>
        </div>
      </aside>

      <header className={styles.topbar}>
        <Wordmark />
        {variant === 'admin' && <span className={styles.consoleLabelLight}>Operations</span>}
        <button type="button" className="btn btn-ghost btn-sm" onClick={() => logout('manual')} style={{ marginLeft: 'auto' }}>
          Sign out
        </button>
      </header>

      <main id="main" ref={mainRef} tabIndex={-1} className={styles.main}>
        <div className={styles.content}>
          <Outlet />
        </div>
      </main>

      <nav aria-label="Main" className={styles.tabbar}>
        {items.map(({ to, label, icon: Icon, end }) => (
          <NavLink key={to} to={to} end={end} className={({ isActive }) => `${styles.tab} ${isActive ? styles.tabActive : ''}`}>
            <Icon aria-hidden />
            <span>{label === 'Move money' ? 'Move' : label === 'Transactions' ? 'Activity' : label === 'Audit log' ? 'Audit' : label}</span>
          </NavLink>
        ))}
      </nav>
    </div>
  );
}

function initials(name: string): string {
  return name
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((part) => part[0]!.toUpperCase())
    .join('');
}
