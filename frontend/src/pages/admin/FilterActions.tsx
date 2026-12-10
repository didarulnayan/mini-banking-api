/** Apply / Clear buttons at the end of a filter bar. */
export function FilterActions({ active, onReset }: { active: boolean; onReset: () => void }) {
  return (
    <div style={{ display: 'flex', gap: 8 }}>
      <button type="submit" className="btn btn-secondary btn-sm">
        Apply
      </button>
      {active && (
        <button type="button" className="btn btn-ghost btn-sm" onClick={onReset}>
          Clear
        </button>
      )}
    </div>
  );
}
