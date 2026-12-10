import { Navigate, Route, Routes } from 'react-router';
import { RequireAuth } from './auth/RequireAuth';
import { EmptyState } from './components/EmptyState';
import { AppShell } from './layouts/AppShell';
import { AdminAccountsPage } from './pages/admin/AdminAccountsPage';
import { AdminAuditPage } from './pages/admin/AdminAuditPage';
import { AdminOverviewPage } from './pages/admin/AdminOverviewPage';
import { AdminTransactionsPage } from './pages/admin/AdminTransactionsPage';
import { AdminUsersPage } from './pages/admin/AdminUsersPage';
import { LoginPage } from './pages/auth/LoginPage';
import { RegisterPage } from './pages/auth/RegisterPage';
import { AccountDetailPage } from './pages/customer/AccountDetailPage';
import { AccountsPage } from './pages/customer/AccountsPage';
import { DashboardPage } from './pages/customer/DashboardPage';
import { MoveMoneyPage } from './pages/customer/MoveMoneyPage';
import { ProfilePage } from './pages/customer/ProfilePage';
import { TransactionDetailPage } from './pages/customer/TransactionDetailPage';
import { TransactionsPage } from './pages/customer/TransactionsPage';

/**
 * Every screen in the app. Customer and admin areas each sit behind a role guard and
 * inside their own shell; the API checks the same roles again on every request.
 */
export function App() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route path="/register" element={<RegisterPage />} />

      <Route
        element={
          <RequireAuth role="CUSTOMER">
            <AppShell variant="customer" />
          </RequireAuth>
        }
      >
        <Route index element={<DashboardPage />} />
        <Route path="accounts" element={<AccountsPage />} />
        <Route path="accounts/:accountNumber" element={<AccountDetailPage />} />
        <Route path="move" element={<Navigate to="/move/transfer" replace />} />
        <Route path="move/:kind" element={<MoveMoneyPage />} />
        <Route path="transactions" element={<TransactionsPage />} />
        <Route path="transactions/:reference" element={<TransactionDetailPage />} />
        <Route path="profile" element={<ProfilePage />} />
      </Route>

      <Route
        path="admin"
        element={
          <RequireAuth role="ADMIN">
            <AppShell variant="admin" />
          </RequireAuth>
        }
      >
        <Route index element={<AdminOverviewPage />} />
        <Route path="users" element={<AdminUsersPage />} />
        <Route path="accounts" element={<AdminAccountsPage />} />
        <Route path="accounts/:accountNumber" element={<AccountDetailPage admin />} />
        <Route path="transactions" element={<AdminTransactionsPage />} />
        <Route path="transactions/:reference" element={<TransactionDetailPage admin />} />
        <Route path="audit" element={<AdminAuditPage />} />
      </Route>

      <Route path="*" element={<NotFound />} />
    </Routes>
  );
}

function NotFound() {
  return (
    <div style={{ display: 'grid', placeItems: 'center', minHeight: '100vh' }}>
      <EmptyState title="Page not found" action={<a href="/" className="btn btn-secondary">Go to overview</a>}>
        The page you were looking for doesn't exist.
      </EmptyState>
    </div>
  );
}
