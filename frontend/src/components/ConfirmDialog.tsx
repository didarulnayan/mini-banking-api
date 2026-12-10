import { useState, type ReactNode } from 'react';
import { errorMessage } from '../lib/errors';
import { Alert } from './Alert';
import { Dialog } from './Dialog';

interface ConfirmDialogProps {
  open: boolean;
  title: string;
  description?: ReactNode;
  children?: ReactNode;
  confirmLabel: string;
  busyLabel?: string;
  danger?: boolean;
  /** Disables the confirm button, e.g. when the action is not possible yet. */
  confirmDisabled?: boolean;
  onClose: () => void;
  /** Resolves when the server confirms. The dialog stays open (and locked) until then. */
  onConfirm: () => Promise<unknown>;
}

export function ConfirmDialog(props: ConfirmDialogProps) {
  const { open, title, description, children, confirmLabel, busyLabel = 'Processing…', danger, confirmDisabled = false, onClose, onConfirm } = props;
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const close = () => {
    setError(null);
    onClose();
  };

  const confirm = async () => {
    setBusy(true);
    setError(null);
    try {
      await onConfirm();
      close();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  };

  return (
    <Dialog
      open={open}
      onClose={close}
      title={title}
      description={description}
      busy={busy}
      footer={
        <>
          <button type="button" className="btn btn-secondary" onClick={close} disabled={busy}>
            Cancel
          </button>
          <button type="button" className={`btn ${danger ? 'btn-danger' : 'btn-primary'}`} onClick={confirm} disabled={busy || confirmDisabled}>
            {busy && <span className="spinner" aria-hidden />}
            {busy ? busyLabel : confirmLabel}
          </button>
        </>
      }
    >
      {children}
      {error && (
        <Alert tone="error" className={children ? 'spaced' : ''}>
          {error}
        </Alert>
      )}
    </Dialog>
  );
}
