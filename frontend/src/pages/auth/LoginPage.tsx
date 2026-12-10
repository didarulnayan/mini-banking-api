import { useState, type FormEvent } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router';
import { Alert } from '../../components/Alert';
import { Field } from '../../components/Field';
import { consumeSignOutReason, homeFor, useAuth } from '../../auth/AuthContext';
import { AuthLayout } from '../../layouts/AuthLayout';
import { errorMessage } from '../../lib/errors';
import { validateEmail } from '../../lib/validation';

interface LocationState {
  from?: string;
  registeredEmail?: string;
}

export function LoginPage() {
  const { login, status, user } = useAuth();
  const navigate = useNavigate();
  const state = (useLocation().state ?? {}) as LocationState;
  const [signOutReason] = useState(consumeSignOutReason);
  const [email, setEmail] = useState(state.registeredEmail ?? '');
  const [password, setPassword] = useState('');
  const [errors, setErrors] = useState<{ email?: string | null; password?: string | null }>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  if (status === 'signedIn' && user) return <Navigate to={homeFor(user)} replace />;

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    const next = { email: validateEmail(email), password: password ? null : 'Enter your password' };
    setErrors(next);
    if (next.email || next.password) return;

    setSubmitting(true);
    setFormError(null);
    try {
      const signedIn = await login(email.trim(), password);
      // Customers return to the page they were trying to open; admins go to the console.
      const target = signedIn.role === 'CUSTOMER' && state.from && !state.from.startsWith('/admin') ? state.from : homeFor(signedIn);
      navigate(target, { replace: true });
    } catch (error) {
      setFormError(errorMessage(error));
      setSubmitting(false);
    }
  };

  return (
    <AuthLayout
      title="Sign in"
      subtitle="Welcome back. Sign in to manage your accounts."
      footer={
        <>
          New to Minibank?{' '}
          <Link to="/register" className="link">
            Open a profile
          </Link>
        </>
      }
    >
      {state.registeredEmail && !formError && (
        <Alert tone="success" className="stack-gap">
          Your profile is ready. Sign in to open your first account.
        </Alert>
      )}
      {signOutReason === 'expired' && !formError && !state.registeredEmail && (
        <Alert tone="info" className="stack-gap">
          Your session ended for your security. Please sign in again.
        </Alert>
      )}
      {formError && (
        <Alert tone="error" className="stack-gap">
          {formError}
        </Alert>
      )}
      <form onSubmit={submit} noValidate>
        <Field label="Email" error={errors.email}>
          <input className="input" type="email" autoComplete="username" value={email} onChange={(e) => setEmail(e.target.value)} autoFocus />
        </Field>
        <Field label="Password" error={errors.password}>
          <input className="input" type="password" autoComplete="current-password" value={password} onChange={(e) => setPassword(e.target.value)} />
        </Field>
        <button type="submit" className="btn btn-primary btn-block btn-lg" disabled={submitting}>
          {submitting && <span className="spinner" aria-hidden />}
          {submitting ? 'Signing in…' : 'Sign in'}
        </button>
      </form>
    </AuthLayout>
  );
}
