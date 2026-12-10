import type { InputHTMLAttributes } from 'react';

/** A large amount field with the currency symbol inside. Extra props (id, aria-*) go to the <input>. */
export function AmountInput({ symbol = '৳', ...props }: InputHTMLAttributes<HTMLInputElement> & { symbol?: string }) {
  return (
    <div className="amount-input">
      <span className="currency" aria-hidden>
        {symbol}
      </span>
      <input className="input" inputMode="decimal" autoComplete="off" placeholder="0.00" {...props} />
    </div>
  );
}
