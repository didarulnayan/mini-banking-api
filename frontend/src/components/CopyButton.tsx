import { Check, Copy } from 'lucide-react';
import { useState } from 'react';

/** Copies text (an account number, a reference) and confirms it for 1.5 seconds. */
export function CopyButton({ value, label }: { value: string; label: string }) {
  const [copied, setCopied] = useState(false);
  const copy = async () => {
    try {
      await navigator.clipboard.writeText(value);
      setCopied(true);
      window.setTimeout(() => setCopied(false), 1500);
    } catch {
      /* clipboard blocked: nothing to do, the text is still selectable */
    }
  };
  return (
    <button type="button" className="btn btn-ghost btn-icon" onClick={copy} aria-label={copied ? 'Copied' : label} title={label}>
      {copied ? <Check aria-hidden /> : <Copy aria-hidden />}
    </button>
  );
}
