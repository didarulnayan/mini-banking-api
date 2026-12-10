import { formatMoney } from '../lib/format';

interface MoneyProps {
  amount: number;
  currency?: string;
  /** Show "+" for money in and "−" for money out. */
  sign?: boolean;
  className?: string;
}

/** Every amount on screen goes through here: tabular figures, real minus sign, green only with a "+". */
export function Money({ amount, currency = 'BDT', sign = false, className = '' }: MoneyProps) {
  const tone = sign && amount > 0 ? 'amount-in' : '';
  return <span className={`num ${tone} ${className}`.trim()}>{formatMoney(amount, currency, { sign })}</span>;
}
