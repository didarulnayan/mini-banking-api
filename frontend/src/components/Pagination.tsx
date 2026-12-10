import type { Page } from '../api/types';

interface PaginationProps {
  page: Page<unknown>;
  onPageChange: (page: number) => void;
  label?: string;
}

export function Pagination({ page, onPageChange, label = 'results' }: PaginationProps) {
  if (page.totalElements === 0) return null;
  const first = page.page * page.size + 1;
  const last = page.page * page.size + page.content.length;
  return (
    <nav className="pagination" aria-label="Pagination">
      <span className="num">
        {first}–{last} of {page.totalElements.toLocaleString('en')} {label}
      </span>
      <div className="pagination-buttons">
        <button type="button" className="btn btn-secondary btn-sm" disabled={page.page === 0} onClick={() => onPageChange(page.page - 1)}>
          Previous
        </button>
        <button
          type="button"
          className="btn btn-secondary btn-sm"
          disabled={page.page + 1 >= page.totalPages}
          onClick={() => onPageChange(page.page + 1)}
        >
          Next
        </button>
      </div>
    </nav>
  );
}
