import { Check } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router';
import { authApi } from '../../api/auth';
import { Alert } from '../../components/Alert';
import { Field } from '../../components/Field';
import { AuthLayout } from '../../layouts/AuthLayout';
import { errorMessage, fieldErrors } from '../../lib/errors';
import { passwordChecks, validateEmail } from '../../lib/validation';
import styles from './auth.module.css';

type Errors = Partial<Record<'fullName' | 'email' | 'password', string | null>>;

export function RegisterPage() {
  const navigate = useNavigate();
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [errors, setErrors] = useState<Errors>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const checks = passwordChecks(password);

  const validate = (): Errors => ({
    fullName: !fullName.trim() ? 'Enter your full name' : fullName.length > 100 ? 'Use at most 100 characters' : null,
    email: validateEmail(email),
    password: checks.every((c) => c.ok) ? null : 'Choose a password that meets every rule below',
  });

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    const next = validate();
    setErrors(next);
    if (Object.values(next).some(Boolean)) return;

    setSubmitting(true);
    setFormError(null);
    try {
      await authApi.register({ fullName: fullName.trim(), email: email.trim(), password });
      navigate('/login', { state: { registeredEmail: email.trim() } });
    } catch (error) {
      setErrors(fieldErrors(error));
      setFormError(errorMessage(error));
      setSubmitting(false);
    }
  };

  return (
    <AuthLayout
      title="Open a profile"
      subtitle="It takes a minute. You can open accounts once you're in."
      footer={
        <>
          Already have a profile?{' '}
          <Link to="/login" className="link">
            Sign in
          </Link>
        </>
      }
    >
      {formError && (
        <Alert tone="error" className="stack-gap">
          {formError}
        </Alert>
      )}
      <form onSubmit={submit} noValidate>
        <Field label="Full name" error={errors.fullName}>
          <input className="input" autoComplete="name" value={fullName} onChange={(e) => setFullName(e.target.value)} maxLength={100} autoFocus />
        </Field>
        <Field label="Email" error={errors.email}>
          <input className="input" type="email" autoComplete="email" value={email} onChange={(e) => setEmail(e.target.value)} />
        </Field>
        <Field label="Password" error={errors.password}>
          <input
            className="input"
            type="password"
            autoComplete="new-password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            maxLength={72}
          />
        </Field>
        <ul className={styles.rules} aria-label="Password rules">
          {checks.map((check) => (
            <li key={check.label} className={check.ok ? styles.ruleOk : ''}>
              <Check aria-hidden />
              {check.label}
              <span className="visually-hidden">{check.ok ? ' (done)' : ' (not yet)'}</span>
            </li>
          ))}
        </ul>
        <button type="submit" className="btn btn-primary btn-block btn-lg" disabled={submitting}>
          {submitting && <span className="spinner" aria-hidden />}
          {submitting ? 'Creating profile…' : 'Create profile'}
        </button>
      </form>
    </AuthLayout>
  );
}
