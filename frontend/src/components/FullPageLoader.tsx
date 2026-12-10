export function FullPageLoader() {
  return (
    <div style={{ display: 'grid', placeItems: 'center', minHeight: '100vh', color: 'var(--text-subtle)' }} role="status">
      <span className="spinner" aria-hidden />
      <span className="visually-hidden">Loading</span>
    </div>
  );
}
