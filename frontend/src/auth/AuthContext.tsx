import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { authApi } from '../api/auth';
import { setAccessToken, setUnauthorizedHandler } from '../api/client';
import type { User } from '../api/types';

/*
 * Holds the signed-in session.
 *
 * The JWT lives in sessionStorage: it survives a page refresh but not closing the tab.
 * Trade-off: any script running on the page could read it (XSS). An httpOnly cookie would
 * avoid that but needs backend changes; for this project we keep the API stateless and
 * keep the token short-lived (30 minutes) instead.
 */

const STORAGE_KEY = 'minibank.session';
const SIGN_OUT_REASON_KEY = 'minibank.signOutReason';

interface Session {
  token: string;
  expiresAt: string;
}

export type SignOutReason = 'expired' | 'manual';

interface AuthContextValue {
  user: User | null;
  /** loading = we have a token and are fetching the profile. */
  status: 'loading' | 'signedIn' | 'signedOut';
  expiresAt: string | null;
  login: (email: string, password: string) => Promise<User>;
  logout: (reason?: SignOutReason) => void;
}

const AuthContext = createContext<AuthContextValue | null>(null);

function readSession(): Session | null {
  try {
    const raw = sessionStorage.getItem(STORAGE_KEY);
    if (!raw) return null;
    const session = JSON.parse(raw) as Session;
    return new Date(session.expiresAt).getTime() > Date.now() ? session : null;
  } catch {
    return null;
  }
}

/** Read once by the login page to explain why the user was signed out. */
export function consumeSignOutReason(): SignOutReason | null {
  const reason = sessionStorage.getItem(SIGN_OUT_REASON_KEY) as SignOutReason | null;
  sessionStorage.removeItem(SIGN_OUT_REASON_KEY);
  return reason;
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient();
  const [session, setSession] = useState<Session | null>(() => {
    const restored = readSession();
    setAccessToken(restored?.token ?? null);
    return restored;
  });

  const me = useQuery({
    queryKey: ['me', session?.token],
    queryFn: authApi.me,
    enabled: session !== null,
    staleTime: 5 * 60_000,
    retry: false,
  });

  const logout = useCallback(
    (reason: SignOutReason = 'manual') => {
      sessionStorage.removeItem(STORAGE_KEY);
      sessionStorage.setItem(SIGN_OUT_REASON_KEY, reason);
      setAccessToken(null);
      setSession(null);
      queryClient.clear();
    },
    [queryClient],
  );

  const login = useCallback(
    async (email: string, password: string) => {
      const auth = await authApi.login({ email, password });
      const next: Session = { token: auth.accessToken, expiresAt: auth.expiresAt };
      setAccessToken(next.token);
      const user = await authApi.me();
      sessionStorage.setItem(STORAGE_KEY, JSON.stringify(next));
      sessionStorage.removeItem(SIGN_OUT_REASON_KEY);
      queryClient.setQueryData(['me', next.token], user);
      setSession(next);
      return user;
    },
    [queryClient],
  );

  // A 401 from any request means the token is no longer accepted: sign out.
  useEffect(() => {
    setUnauthorizedHandler(() => logout('expired'));
    return () => setUnauthorizedHandler(null);
  }, [logout]);

  // Sign out exactly when the token expires, instead of waiting for a failed request.
  useEffect(() => {
    if (!session) return;
    const ms = new Date(session.expiresAt).getTime() - Date.now();
    const timer = window.setTimeout(() => logout('expired'), Math.max(ms, 0));
    return () => window.clearTimeout(timer);
  }, [session, logout]);

  const status: AuthContextValue['status'] = !session
    ? 'signedOut'
    : me.data
      ? 'signedIn'
      : me.isError
        ? 'signedOut'
        : 'loading';

  const value = useMemo<AuthContextValue>(
    () => ({ user: me.data ?? null, status, expiresAt: session?.expiresAt ?? null, login, logout }),
    [me.data, status, session, login, logout],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext);
  if (!context) throw new Error('useAuth must be used inside <AuthProvider>');
  return context;
}

/** Where each role lands after signing in. */
export const homeFor = (user: User) => (user.role === 'ADMIN' ? '/admin' : '/');
