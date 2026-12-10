import type { ReactNode } from 'react';
import { Navigate, useLocation } from 'react-router';
import type { Role } from '../api/types';
import { FullPageLoader } from '../components/FullPageLoader';
import { homeFor, useAuth } from './AuthContext';

/**
 * Protects a group of routes. Signed-out visitors go to the login page (and come back
 * afterwards); a signed-in user with the wrong role goes to their own home page.
 * This is for user experience only: the API enforces the same rules on every request.
 */
export function RequireAuth({ role, children }: { role: Role; children: ReactNode }) {
  const { status, user } = useAuth();
  const location = useLocation();

  if (status === 'loading') return <FullPageLoader />;
  if (status === 'signedOut' || !user) {
    return <Navigate to="/login" replace state={{ from: location.pathname + location.search }} />;
  }
  if (user.role !== role) return <Navigate to={homeFor(user)} replace />;
  return <>{children}</>;
}
