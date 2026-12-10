export function Skeleton({ width = '100%', height = 14, style }: { width?: number | string; height?: number; style?: React.CSSProperties }) {
  return <span className="skeleton" style={{ width, height, ...style }} aria-hidden />;
}

/** Placeholder rows shaped like the real table, so the layout doesn't jump when data arrives. */
export function TableSkeleton({ rows = 5 }: { rows?: number }) {
  return (
    <div role="status" aria-label="Loading" style={{ padding: '8px 16px' }}>
      {Array.from({ length: rows }, (_, i) => (
        <div key={i} style={{ display: 'flex', gap: 16, alignItems: 'center', padding: '12px 0', borderBottom: '1px solid var(--border)' }}>
          <Skeleton width={28} height={28} />
          <div style={{ flex: 1, display: 'grid', gap: 6 }}>
            <Skeleton width="40%" />
            <Skeleton width="24%" height={10} />
          </div>
          <Skeleton width={80} />
        </div>
      ))}
    </div>
  );
}
