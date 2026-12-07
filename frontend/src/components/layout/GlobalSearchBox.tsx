import { useEffect, useMemo, useRef, useState } from 'react';
import { AlertCircle, Clock, FileCheck2, GitBranch, Loader2, Search, User, X } from 'lucide-react';
import { useNavigate } from 'react-router-dom';
import {
  globalSearch,
  type ApprovalSearchItem,
  type GlobalSearchResponse,
  type PersonSearchItem,
  type PolicySearchItem,
  type TaskSearchItem,
} from '@/api/features';
import { cn } from '@/lib/cn';

const RECENT_SEARCHES_KEY = 'ulo_recent_searches';
const MAX_RECENT = 5;

type SearchEntry =
  | { kind: 'person'; id: string; label: string; sublabel: string; meta: string; to: string }
  | { kind: 'approval'; id: string; label: string; sublabel: string; meta: string; to: string }
  | { kind: 'policy'; id: string; label: string; sublabel: string; meta: string; to: string }
  | { kind: 'task'; id: string; label: string; sublabel: string; meta: string; to: string };

function readRecentSearches(): string[] {
  try {
    const raw = window.localStorage.getItem(RECENT_SEARCHES_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed)
      ? parsed.filter((item): item is string => typeof item === 'string' && item.trim().length > 0)
      : [];
  } catch {
    return [];
  }
}

function saveRecentSearch(term: string): string[] {
  const trimmed = term.trim();
  if (!trimmed) return readRecentSearches();
  const next = [trimmed, ...readRecentSearches().filter((item) => item !== trimmed)].slice(
    0,
    MAX_RECENT,
  );
  try {
    window.localStorage.setItem(RECENT_SEARCHES_KEY, JSON.stringify(next));
  } catch {
    // Ignore storage quota / privacy mode errors.
  }
  return next;
}

function clearRecentSearches(): void {
  try {
    window.localStorage.removeItem(RECENT_SEARCHES_KEY);
  } catch {
    // Ignore storage errors.
  }
}

function HighlightMatch({ text, query }: { text: string; query: string }) {
  const needle = query.trim();
  if (!needle) return <>{text}</>;
  const lowerText = text.toLowerCase();
  const lowerNeedle = needle.toLowerCase();
  const idx = lowerText.indexOf(lowerNeedle);
  if (idx === -1) return <>{text}</>;

  const before = text.slice(0, idx);
  const match = text.slice(idx, idx + needle.length);
  const after = text.slice(idx + needle.length);

  return (
    <>
      {before}
      <mark className="rounded-[2px] bg-teal-soft px-0.5 font-semibold text-primary-text">
        {match}
      </mark>
      {after}
    </>
  );
}

function toEntries(data: GlobalSearchResponse): SearchEntry[] {
  const people: SearchEntry[] = data.people.map((p: PersonSearchItem) => ({
    kind: 'person',
    id: `person-${p.id}`,
    label: p.name,
    sublabel: `${p.jobRole} · ${p.department}`,
    meta: p.status,
    to: `/people?employeeId=${p.id}`,
  }));
  const policies: SearchEntry[] = data.policies.map((pol: PolicySearchItem) => ({
    kind: 'policy',
    id: `policy-${pol.id}`,
    label: pol.name,
    sublabel: `${pol.trigger} · ${pol.targetSystem}`,
    meta: pol.enabled ? 'Enabled' : 'Disabled',
    to: '/policies',
  }));
  const tasks: SearchEntry[] = data.tasks.map((t: TaskSearchItem) => ({
    kind: 'task',
    id: `task-${t.id}`,
    label: `${t.employeeName} — ${t.targetSystem}`,
    sublabel: `${t.operation} · ${t.entitlementKey}`,
    meta: t.status,
    to: '/workflows',
  }));
  const approvals: SearchEntry[] = (data.approvals ?? []).map((a: ApprovalSearchItem) => ({
    kind: 'approval',
    id: `approval-${a.id}`,
    label: `${a.employeeName} — ${a.lifecycleAction}`,
    sublabel: `Approval #${a.id}`,
    meta: a.status,
    to: '/approvals',
  }));
  return [...people, ...approvals, ...policies, ...tasks];
}

/**
 * Header global search bar with Ctrl/Cmd+K shortcut, debounced RBAC-filtered backend search,
 * recent search history, and full keyboard navigation.
 */
export function GlobalSearchBox() {
  const navigate = useNavigate();
  const containerRef = useRef<HTMLDivElement>(null);
  const inputRef = useRef<HTMLInputElement>(null);

  const [open, setOpen] = useState(false);
  const [query, setQuery] = useState('');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [results, setResults] = useState<GlobalSearchResponse | null>(null);
  const [recent, setRecent] = useState<string[]>(() => readRecentSearches());
  const [activeIndex, setActiveIndex] = useState(0);

  const flatEntries = useMemo(() => (results ? toEntries(results) : []), [results]);

  useEffect(() => {
    const handleGlobalKeyDown = (event: KeyboardEvent) => {
      if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === 'k') {
        event.preventDefault();
        setOpen(true);
        window.requestAnimationFrame(() => {
          inputRef.current?.focus();
          inputRef.current?.select();
        });
      }
    };
    window.addEventListener('keydown', handleGlobalKeyDown);
    return () => window.removeEventListener('keydown', handleGlobalKeyDown);
  }, []);

  useEffect(() => {
    if (!open) return;
    const handleOutside = (event: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(event.target as Node)) {
        setOpen(false);
      }
    };
    document.addEventListener('mousedown', handleOutside);
    return () => document.removeEventListener('mousedown', handleOutside);
  }, [open]);

  useEffect(() => {
    const trimmed = query.trim();
    if (!trimmed) {
      setResults(null);
      setError(null);
      setLoading(false);
      setActiveIndex(0);
      return;
    }

    const controller = new AbortController();
    setLoading(true);
    setError(null);

    const timer = window.setTimeout(async () => {
      try {
        const data = await globalSearch(trimmed, controller.signal);
        setResults(data);
        setActiveIndex(0);
      } catch (err) {
        if (err instanceof DOMException && err.name === 'AbortError') return;
        setError('Unable to complete search right now.');
        setResults(null);
      } finally {
        if (!controller.signal.aborted) {
          setLoading(false);
        }
      }
    }, 300);

    return () => {
      window.clearTimeout(timer);
      controller.abort();
    };
  }, [query]);

  const handleSelectEntry = (entry: SearchEntry) => {
    if (query.trim()) {
      setRecent(saveRecentSearch(query));
    }
    setOpen(false);
    navigate(entry.to);
  };

  const handleInputKeyDown = (event: React.KeyboardEvent<HTMLInputElement>) => {
    if (event.key === 'Escape') {
      event.preventDefault();
      setOpen(false);
      inputRef.current?.blur();
      return;
    }

    if (!open) {
      if (event.key === 'ArrowDown') {
        setOpen(true);
      }
      return;
    }

    if (flatEntries.length === 0) return;

    if (event.key === 'ArrowDown') {
      event.preventDefault();
      setActiveIndex((prev) => (prev + 1) % flatEntries.length);
    } else if (event.key === 'ArrowUp') {
      event.preventDefault();
      setActiveIndex((prev) => (prev - 1 + flatEntries.length) % flatEntries.length);
    } else if (event.key === 'Enter') {
      event.preventDefault();
      const target = flatEntries[activeIndex] ?? flatEntries[0];
      if (target) {
        handleSelectEntry(target);
      }
    }
  };

  const showDropdown = open;
  const trimmed = query.trim();

  const renderGroup = (
    title: string,
    kind: SearchEntry['kind'],
    items: SearchEntry[],
    startOffset: number,
  ) => {
    if (items.length === 0) return null;
    const Icon = kind === 'person' ? User : kind === 'policy' ? FileCheck2 : GitBranch;

    return (
      <div className="py-1.5" role="group" aria-label={title}>
        <p className="px-3 py-1 text-[0.6875rem] font-semibold uppercase tracking-[0.06em] text-secondary-text">
          {title}
        </p>
        {items.map((item, idx) => {
          const flatIdx = startOffset + idx;
          const isActive = flatIdx === activeIndex;
          return (
            <button
              key={item.id}
              type="button"
              role="option"
              aria-selected={isActive}
              onMouseEnter={() => setActiveIndex(flatIdx)}
              onClick={() => handleSelectEntry(item)}
              className={cn(
                'flex w-full items-center justify-between gap-3 px-3 py-2 text-left transition-colors',
                isActive ? 'bg-teal-soft/50 text-primary-text' : 'hover:bg-canvas',
              )}
            >
              <span className="flex min-w-0 items-center gap-2.5">
                <Icon className="h-4 w-4 shrink-0 text-accent-teal" aria-hidden="true" />
                <span className="min-w-0">
                  <span className="block truncate text-[0.875rem] font-medium text-primary-text">
                    <HighlightMatch text={item.label} query={trimmed} />
                  </span>
                  <span className="block truncate text-[0.75rem] text-secondary-text">
                    <HighlightMatch text={item.sublabel} query={trimmed} />
                  </span>
                </span>
              </span>
              <span className="shrink-0 rounded-full border border-border-light bg-canvas px-2 py-0.5 text-[0.6875rem] font-medium text-text-soft">
                {item.meta}
              </span>
            </button>
          );
        })}
      </div>
    );
  };

  const peopleEntries = flatEntries.filter((e) => e.kind === 'person');
  const approvalEntries = flatEntries.filter((e) => e.kind === 'approval');
  const policyEntries = flatEntries.filter((e) => e.kind === 'policy');
  const taskEntries = flatEntries.filter((e) => e.kind === 'task');

  return (
    <div ref={containerRef} className="relative w-full max-w-[24rem]">
      <div className="relative flex items-center">
        <Search
          className="pointer-events-none absolute left-3 h-[1rem] w-[1rem] text-secondary-text"
          aria-hidden="true"
        />
        <input
          ref={inputRef}
          type="text"
          role="combobox"
          aria-expanded={showDropdown}
          aria-controls="global-search-results"
          aria-label="Search people, policies, tasks"
          placeholder="Search people, policies, tasks"
          value={query}
          onFocus={() => setOpen(true)}
          onChange={(e) => {
            setQuery(e.target.value);
            setOpen(true);
          }}
          onKeyDown={handleInputKeyDown}
          className={cn(
            'h-[2.5rem] w-full rounded-[0.5rem] border border-border-light bg-canvas pl-9 pr-14 text-[0.875rem] text-primary-text placeholder:text-secondary-text',
            'transition-[border-color,background-color] duration-fast ease-standard',
            'hover:border-border-medium focus-visible:border-accent-teal focus-visible:bg-surface focus-visible:outline-none focus-visible:ring-[3px] focus-visible:ring-teal-soft',
          )}
        />
        {query ? (
          <button
            type="button"
            aria-label="Clear search"
            onClick={() => {
              setQuery('');
              setResults(null);
              inputRef.current?.focus();
            }}
            className="absolute right-2.5 inline-flex h-6 w-6 items-center justify-center rounded text-secondary-text hover:bg-surface hover:text-primary-text"
          >
            <X className="h-3.5 w-3.5" aria-hidden="true" />
          </button>
        ) : (
          <kbd className="pointer-events-none absolute right-2.5 hidden rounded border border-border-light bg-surface px-[0.375rem] py-[0.125rem] font-mono text-[0.8125rem] text-secondary-text sm:inline-block">
            ⌘K
          </kbd>
        )}
      </div>

      {showDropdown && (
        <div
          id="global-search-results"
          role="listbox"
          aria-label="Global search results"
          className="absolute left-0 right-0 top-[calc(100%+0.375rem)] z-50 max-h-[26rem] overflow-y-auto rounded-[0.625rem] border border-border-light bg-surface shadow-lg"
        >
          {!trimmed ? (
            <div className="p-3">
              {recent.length > 0 ? (
                <div>
                  <div className="mb-1.5 flex items-center justify-between">
                    <span className="text-[0.6875rem] font-semibold uppercase tracking-[0.06em] text-secondary-text">
                      Recent searches
                    </span>
                    <button
                      type="button"
                      onClick={() => {
                        clearRecentSearches();
                        setRecent([]);
                      }}
                      className="text-[0.75rem] font-medium text-secondary-text hover:text-primary-text"
                    >
                      Clear
                    </button>
                  </div>
                  <div className="space-y-1">
                    {recent.map((term) => (
                      <button
                        key={term}
                        type="button"
                        onClick={() => {
                          setQuery(term);
                          inputRef.current?.focus();
                        }}
                        className="flex w-full items-center gap-2 rounded-[0.375rem] px-2.5 py-1.5 text-left text-[0.8125rem] text-primary-text hover:bg-canvas"
                      >
                        <Clock className="h-3.5 w-3.5 text-secondary-text" aria-hidden="true" />
                        <span className="truncate">{term}</span>
                      </button>
                    ))}
                  </div>
                </div>
              ) : (
                <p className="py-2 text-center text-[0.8125rem] text-secondary-text">
                  Type to search employees, access policies, or provisioning tasks.
                </p>
              )}
            </div>
          ) : loading ? (
            <div className="flex items-center justify-center gap-2 px-4 py-6 text-[0.875rem] text-secondary-text">
              <Loader2 className="h-4 w-4 animate-spin text-accent-teal" aria-hidden="true" />
              <span>Searching workspace...</span>
            </div>
          ) : error ? (
            <div className="flex items-center gap-2 px-4 py-4 text-[0.8125rem] text-status-failed-text">
              <AlertCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
              <span>{error}</span>
            </div>
          ) : flatEntries.length === 0 ? (
            <div className="px-4 py-6 text-center">
              <p className="text-[0.875rem] font-medium text-primary-text">No matches found</p>
              <p className="mt-0.5 text-[0.75rem] text-secondary-text">
                Try another name, email, department, or target system.
              </p>
            </div>
          ) : (
            <div className="divide-y divide-border-light">
              {renderGroup('People', 'person', peopleEntries, 0)}
              {renderGroup('Approvals', 'approval', approvalEntries, peopleEntries.length)}
              {renderGroup(
                'Policies',
                'policy',
                policyEntries,
                peopleEntries.length + approvalEntries.length,
              )}
              {renderGroup(
                'Provisioning Tasks',
                'task',
                taskEntries,
                peopleEntries.length + approvalEntries.length + policyEntries.length,
              )}
            </div>
          )}
        </div>
      )}
    </div>
  );
}
