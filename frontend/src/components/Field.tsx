import { cloneElement, isValidElement, useId, type ReactElement, type ReactNode } from 'react';

interface FieldProps {
  label: ReactNode;
  /** Shown on the right of the label, e.g. "Available ৳1,200.00". */
  aside?: ReactNode;
  hint?: ReactNode;
  error?: string | null;
  children: ReactElement<Record<string, unknown>>;
}

/**
 * Label + input + hint/error, wired together for screen readers: the input gets an id,
 * aria-invalid when there is an error, and aria-describedby pointing at the message.
 */
export function Field({ label, aside, hint, error, children }: FieldProps) {
  const id = useId();
  const messageId = `${id}-message`;
  const message = error ?? hint;
  const control = isValidElement(children)
    ? cloneElement(children, {
        id,
        'aria-invalid': error ? true : undefined,
        'aria-describedby': message ? messageId : undefined,
      })
    : children;

  return (
    <div className="field">
      <div className="label-row">
        <label className="label" htmlFor={id}>
          {label}
        </label>
        {aside && <span className="hint">{aside}</span>}
      </div>
      {control}
      {message && (
        <span id={messageId} className={error ? 'field-error' : 'hint'}>
          {message}
        </span>
      )}
    </div>
  );
}
