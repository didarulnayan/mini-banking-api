/** The product name: a small square mark and a lower-case wordmark. */
export function Wordmark({ inverted = false }: { inverted?: boolean }) {
  const fg = inverted ? 'var(--sidebar-text-active)' : 'var(--primary)';
  return (
    <span style={{ display: 'inline-flex', alignItems: 'center', gap: 8, color: fg }} aria-label="Minibank">
      <svg width="22" height="22" viewBox="0 0 32 32" aria-hidden>
        <rect width="32" height="32" rx="7" fill={inverted ? '#f6f5f1' : 'var(--primary)'} />
        <path d="M9 22V10h3.2l3.8 6 3.8-6H23v12h-3v-7l-4 6-4-6v7z" fill={inverted ? 'var(--sidebar-bg)' : '#f6f5f1'} />
      </svg>
      <span style={{ fontWeight: 650, fontSize: 16, letterSpacing: '-0.02em' }}>minibank</span>
    </span>
  );
}
