import { useState, type FormEvent } from 'react';
import { useSearchParams } from 'react-router';

/**
 * Filters kept in the URL (?status=FROZEN&page=2), so a filtered view can be bookmarked or shared
 * and the browser's back button works. The form edits a draft; "Apply" writes it to the URL.
 */
export function useUrlFilters<K extends string>(keys: readonly K[]) {
  const [params, setParams] = useSearchParams();
  const applied = Object.fromEntries(keys.map((k) => [k, params.get(k) ?? ''])) as Record<K, string>;
  const page = Number(params.get('page') ?? 0) || 0;
  const [draft, setDraft] = useState(applied);

  const write = (values: Record<K, string>, nextPage = 0) => {
    const next = new URLSearchParams();
    for (const k of keys) if (values[k]) next.set(k, values[k]);
    if (nextPage > 0) next.set('page', String(nextPage));
    setParams(next);
  };

  return {
    applied,
    draft,
    page,
    set: (key: K, value: string) => setDraft((d) => ({ ...d, [key]: value })),
    apply: (event?: FormEvent) => {
      event?.preventDefault();
      write(draft);
    },
    reset: () => {
      const empty = Object.fromEntries(keys.map((k) => [k, ''])) as Record<K, string>;
      setDraft(empty);
      write(empty);
    },
    setPage: (p: number) => write(applied, p),
    active: keys.some((k) => applied[k]),
  };
}

/** Undefined for empty strings, so they are left out of the API query. */
export const opt = (value: string) => (value === '' ? undefined : value);
export const optNumber = (value: string) => (value === '' || Number.isNaN(Number(value)) ? undefined : Number(value));
