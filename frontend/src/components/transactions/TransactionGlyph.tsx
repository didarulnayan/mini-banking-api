import { ArrowDownLeft, ArrowLeftRight, ArrowUpRight } from 'lucide-react';
import styles from './transactions.module.css';

/** A small mark showing the direction of money: in, out, or between own accounts. */
export function TransactionGlyph({ direction }: { direction: 'in' | 'out' | 'internal' }) {
  const Icon = direction === 'in' ? ArrowDownLeft : direction === 'out' ? ArrowUpRight : ArrowLeftRight;
  return (
    <span className={`${styles.glyph} ${direction === 'in' ? styles.glyphIn : ''}`} aria-hidden>
      <Icon />
    </span>
  );
}
