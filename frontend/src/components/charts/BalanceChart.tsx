import { useId, useMemo, useState, type KeyboardEvent, type PointerEvent } from 'react';
import type { BalancePoint } from '../../lib/activity';
import { formatMoney, shortDayLabel } from '../../lib/format';
import styles from './BalanceChart.module.css';

interface BalanceChartProps {
  points: BalancePoint[];
  currency: string;
  height?: number;
}

const WIDTH = 720; // drawing units; the SVG scales to its container
const PAD = { top: 12, right: 8, bottom: 24, left: 8 };

/**
 * End-of-day balance as a single line with a soft area underneath.
 * Hover or use the arrow keys to read any day; a table version is available for screen readers.
 */
export function BalanceChart({ points, currency, height = 200 }: BalanceChartProps) {
  const [active, setActive] = useState<number | null>(null);
  const gradientId = useId();
  const innerW = WIDTH - PAD.left - PAD.right;
  const innerH = height - PAD.top - PAD.bottom;

  const { path, area, xs, ys, gridValues, yFor } = useMemo(() => {
    const values = points.map((p) => p.balance);
    const max = Math.max(...values, 0);
    const min = Math.min(...values, 0);
    const niceMax = max === min ? max + 1 : max + (max - min) * 0.08;
    const niceMin = min < 0 ? min - (max - min) * 0.08 : 0; // money charts start at zero
    const yFor = (v: number) => PAD.top + innerH - ((v - niceMin) / (niceMax - niceMin)) * innerH;
    const step = points.length > 1 ? innerW / (points.length - 1) : 0;
    const xs = points.map((_, i) => PAD.left + i * step);
    const ys = points.map((p) => yFor(p.balance));
    const path = xs.map((x, i) => `${i === 0 ? 'M' : 'L'}${x.toFixed(1)},${ys[i]!.toFixed(1)}`).join(' ');
    const area = `${path} L${xs.at(-1)!.toFixed(1)},${yFor(niceMin)} L${xs[0]!.toFixed(1)},${yFor(niceMin)} Z`;
    const gridValues = [niceMin, niceMin + (niceMax - niceMin) / 2, niceMax];
    return { path, area, xs, ys, gridValues, yFor };
  }, [points, innerH, innerW]);

  if (points.length === 0) return null;

  const onPointerMove = (event: PointerEvent<SVGSVGElement>) => {
    const rect = event.currentTarget.getBoundingClientRect();
    const x = ((event.clientX - rect.left) / rect.width) * WIDTH;
    let nearest = 0;
    xs.forEach((px, i) => {
      if (Math.abs(px - x) < Math.abs(xs[nearest]! - x)) nearest = i;
    });
    setActive(nearest);
  };

  const onKeyDown = (event: KeyboardEvent<SVGSVGElement>) => {
    if (event.key !== 'ArrowLeft' && event.key !== 'ArrowRight') return;
    event.preventDefault();
    const current = active ?? points.length - 1;
    setActive(Math.min(points.length - 1, Math.max(0, current + (event.key === 'ArrowRight' ? 1 : -1))));
  };

  const shown = active ?? points.length - 1;
  const point = points[shown]!;
  const tickIndexes = [0, Math.floor((points.length - 1) / 2), points.length - 1];
  const tooltipLeft = (xs[shown]! / WIDTH) * 100;

  return (
    <figure className={styles.figure}>
      <div className={styles.readout} aria-live="polite">
        <span className="num">{formatMoney(point.balance, currency)}</span>
        <span className={styles.readoutDate}>{active === null ? 'Today' : shortDayLabel(point.date)}</span>
      </div>
      <div className={styles.plot}>
        <svg
          viewBox={`0 0 ${WIDTH} ${height}`}
          preserveAspectRatio="none"
          className={styles.svg}
          style={{ height }}
          role="img"
          aria-label={`Total balance by day from ${shortDayLabel(points[0]!.date)} to ${shortDayLabel(point.date)}. Use the left and right arrow keys to read each day.`}
          tabIndex={0}
          onPointerMove={onPointerMove}
          onPointerLeave={() => setActive(null)}
          onKeyDown={onKeyDown}
          onBlur={() => setActive(null)}
        >
          <defs>
            <linearGradient id={gradientId} x1="0" x2="0" y1="0" y2="1">
              <stop offset="0%" stopColor="var(--accent)" stopOpacity="0.14" />
              <stop offset="100%" stopColor="var(--accent)" stopOpacity="0" />
            </linearGradient>
          </defs>
          {gridValues.map((v) => (
            <line key={v} x1={PAD.left} x2={WIDTH - PAD.right} y1={yFor(v)} y2={yFor(v)} className={styles.grid} />
          ))}
          <path d={area} fill={`url(#${gradientId})`} />
          <path d={path} className={styles.line} vectorEffect="non-scaling-stroke" />
          {active !== null && (
            <line x1={xs[shown]} x2={xs[shown]} y1={PAD.top} y2={PAD.top + innerH} className={styles.crosshair} vectorEffect="non-scaling-stroke" />
          )}
        </svg>
        {/* The marker is HTML so it stays round when the SVG stretches */}
        <span className={styles.marker} style={{ left: `${tooltipLeft}%`, top: ys[shown] }} aria-hidden />
        <div className={styles.ticks} aria-hidden>
          {tickIndexes.map((i, n) => (
            <span key={i} style={{ textAlign: n === 0 ? 'left' : n === 2 ? 'right' : 'center' }}>
              {shortDayLabel(points[i]!.date)}
            </span>
          ))}
        </div>
      </div>
      <details className={styles.tableToggle}>
        <summary>Show as table</summary>
        <table className="table">
          <thead>
            <tr>
              <th scope="col">Day</th>
              <th scope="col" className="right">
                End-of-day balance
              </th>
            </tr>
          </thead>
          <tbody>
            {[...points].reverse().map((p) => (
              <tr key={p.date}>
                <td>{shortDayLabel(p.date)}</td>
                <td className="right num">{formatMoney(p.balance, currency)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </details>
    </figure>
  );
}
