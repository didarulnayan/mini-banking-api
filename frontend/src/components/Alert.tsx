import { AlertTriangle, CheckCircle2, Info, XCircle } from 'lucide-react';
import type { ReactNode } from 'react';
import { errorMessage } from '../lib/errors';

const ICONS = { info: Info, success: CheckCircle2, warning: AlertTriangle, error: XCircle };

interface AlertProps {
  tone?: keyof typeof ICONS;
  title?: string;
  children?: ReactNode;
  action?: ReactNode;
  className?: string;
}

export function Alert({ tone = 'info', title, children, action, className = '' }: AlertProps) {
  const Icon = ICONS[tone];
  return (
    <div className={`alert ${tone === 'info' ? '' : `alert-${tone}`} ${className}`} role={tone === 'error' ? 'alert' : 'status'}>
      <Icon aria-hidden />
      <div style={{ flex: 1 }}>
        {title && <div className="alert-title">{title}</div>}
        {children}
      </div>
      {action}
    </div>
  );
}

/** A failed load, with a retry button. */
export function LoadError({ error, onRetry }: { error: unknown; onRetry?: () => void }) {
  return (
    <Alert
      tone="error"
      title="This could not be loaded"
      action={
        onRetry && (
          <button type="button" className="btn btn-secondary btn-sm" onClick={onRetry}>
            Try again
          </button>
        )
      }
    >
      {errorMessage(error)}
    </Alert>
  );
}
