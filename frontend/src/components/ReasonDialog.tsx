import { useState, type FormEvent } from 'react';
import { errorMessage } from '../lib/errors';
import { Alert } from './Alert';
import { Dialog } from './Dialog';

interface ReasonDialogProps {
  open: boolean;
  title: string;
  description: React.ReactNode;
  confirmLabel: string;
  danger?: boolean;
  onClose: () => void;
  /** Must resolve when the server confirms; a rejection is shown inside the dialog. */
  onConfirm: (reason: string) => Promise<unknown>;
}

/** Admin actions (freeze, disable...) require a written reason, which is stored in the audit log. */
export function ReasonDialog({ open, title, description, confirmLabel, danger, onClose, onConfirm }: ReasonDialogProps) {
  const [reason, setReason] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [touched, setTouched] = useState(false);
  const [busy, setBusy] = useState(false);
  const invalid = reason.trim().length === 0;

  const close = () => {
    setReason('');
    setError(null);
    setTouched(false);
    onClose();
  };

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    setTouched(true);
    if (invalid) return;
    setBusy(true);
    setError(null);
    try {
      await onConfirm(reason.trim());
      close();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <Dialog open={open} onClose={close} title={title} description={description} busy={busy}>
      <form onSubmit={submit} noValidate>
        <div className="field">
          <label className="label" htmlFor="reason">
            Reason
          </label>
          <textarea
            id="reason"
            className="textarea"
            maxLength={200}
            value={reason}
            onChange={(e) => setReason(e.target.value)}
            aria-invalid={touched && invalid}
            aria-describedby="reason-hint"
            autoFocus
          />
          <span id="reason-hint" className={touched && invalid ? 'field-error' : 'hint'}>
            {touched && invalid ? 'A reason is required' : 'Recorded in the audit log. Up to 200 characters.'}
          </span>
        </div>
        {error && <Alert tone="error" className="spaced">{error}</Alert>}
        <div className="dialog-footer" style={{ margin: '20px -24px -20px' }}>
          <button type="button" className="btn btn-secondary" onClick={close} disabled={busy}>
            Cancel
          </button>
          <button type="submit" className={`btn ${danger ? 'btn-danger' : 'btn-primary'}`} disabled={busy}>
            {busy && <span className="spinner" aria-hidden />}
            {busy ? 'Saving…' : confirmLabel}
          </button>
        </div>
      </form>
    </Dialog>
  );
}
