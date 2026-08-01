"use client";

import { useEffect, useState } from "react";
import { AppShell } from "@/components/AppShell";
import {
  Button,
  EmptyState,
  ErrorState,
  SkeletonCardGrid,
  Spinner,
} from "@/components/ui";
import { ApiError, api } from "@/lib/api";
import { useDebounced } from "@/lib/use-debounced";
import type { CatalogItem } from "@/lib/types";

const PAGE_SIZE = 24;

export default function SearchPage() {
  return (
    <AppShell>
      <SearchView />
    </AppShell>
  );
}

const MIN_QUERY_LENGTH = 2;

/**
 * Results are tagged with the term they belong to. That one field replaces a
 * separate `loading` flag: whenever the debounced term differs from the term the
 * current results were fetched for, a search is in flight. Deriving it this way
 * keeps the fetch effect free of synchronous state writes and makes a stale
 * response impossible to display.
 */
type SearchState =
  | { status: "idle" }
  | { status: "ready"; term: string; items: CatalogItem[]; offset: number }
  | { status: "error"; term: string; message: string };

function SearchView() {
  const [query, setQuery] = useState("");
  const [state, setState] = useState<SearchState>({ status: "idle" });
  const [loadingMore, setLoadingMore] = useState(false);
  const [savingIds, setSavingIds] = useState<Set<number>>(new Set());
  const [retryKey, setRetryKey] = useState(0);

  const debouncedQuery = useDebounced(query, 450);
  const debouncedTerm = debouncedQuery.trim();

  useEffect(() => {
    if (debouncedTerm.length < MIN_QUERY_LENGTH) return;

    // Cancels the request when the term changes again mid-flight.
    const controller = new AbortController();
    let cancelled = false;

    api.search(debouncedTerm, "album", PAGE_SIZE, 0, controller.signal).then(
      (response) => {
        if (!cancelled) {
          setState({
            status: "ready",
            term: debouncedTerm,
            items: response.results,
            offset: 0,
          });
        }
      },
      (err) => {
        // A cancelled request is expected, not a failure to report.
        if (err instanceof DOMException && err.name === "AbortError") return;
        if (!cancelled) {
          setState({
            status: "error",
            term: debouncedTerm,
            message:
              err instanceof ApiError ? err.detail : "Search failed. Please try again.",
          });
        }
      },
    );

    return () => {
      cancelled = true;
      controller.abort();
    };
  }, [debouncedTerm, retryKey]);

  const settledTerm = state.status === "idle" ? null : state.term;
  const searching =
    debouncedTerm.length >= MIN_QUERY_LENGTH && settledTerm !== debouncedTerm;

  // Only ever render results that belong to the term currently being asked for.
  const current =
    state.status === "ready" && state.term === debouncedTerm ? state : null;
  const results = current?.items ?? [];
  const errorMessage =
    state.status === "error" && state.term === debouncedTerm ? state.message : null;

  async function loadMore() {
    if (!current) return;
    const nextOffset = current.offset + PAGE_SIZE;
    setLoadingMore(true);

    try {
      const response = await api.search(current.term, "album", PAGE_SIZE, nextOffset);
      setState((prev) =>
        prev.status === "ready" && prev.term === current.term
          ? { ...prev, items: [...prev.items, ...response.results], offset: nextOffset }
          : prev,
      );
    } catch (err) {
      setState({
        status: "error",
        term: current.term,
        message: err instanceof ApiError ? err.detail : "Could not load more results.",
      });
    } finally {
      setLoadingMore(false);
    }
  }

  function updateSaved(appleCatalogId: number) {
    setState((prev) =>
      prev.status === "ready"
        ? {
            ...prev,
            items: prev.items.map((r) =>
              r.appleCatalogId === appleCatalogId ? { ...r, savedInLibrary: true } : r,
            ),
          }
        : prev,
    );
  }

  async function handleSave(item: CatalogItem) {
    setSavingIds((prev) => new Set(prev).add(item.appleCatalogId));

    try {
      await api.saveAlbum({
        appleCatalogId: item.appleCatalogId,
        title: item.title,
        artistName: item.artistName,
        genre: item.genre,
        releaseDate: item.releaseDate,
        trackCount: item.trackCount,
        collectionPrice: item.price,
        artworkUrl: item.artworkUrl,
      });

      updateSaved(item.appleCatalogId);
    } catch (err) {
      // 409 means it is already saved - reflect that rather than showing an error.
      if (err instanceof ApiError && err.status === 409) {
        updateSaved(item.appleCatalogId);
      } else {
        setState({
          status: "error",
          term: debouncedTerm,
          message: err instanceof ApiError ? err.detail : "Could not save that album.",
        });
      }
    } finally {
      setSavingIds((prev) => {
        const next = new Set(prev);
        next.delete(item.appleCatalogId);
        return next;
      });
    }
  }

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-xl font-bold tracking-tight sm:text-2xl">Search the catalog</h1>
        <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">
          Find albums on the public iTunes catalog and save them to your library.
        </p>
      </div>

      <div className="relative">
        <input
          type="search"
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          placeholder="Search albums by artist or title, e.g. Radiohead"
          aria-label="Search albums"
          className="w-full rounded-lg border border-slate-300 bg-white py-3 pl-11 pr-11 text-sm outline-none transition focus:border-indigo-500 focus:ring-2 focus:ring-indigo-500/20 dark:border-slate-700 dark:bg-slate-900"
        />
        <span
          className="pointer-events-none absolute left-4 top-1/2 -translate-y-1/2 text-slate-400"
          aria-hidden="true"
        >
          ⌕
        </span>
        {searching ? (
          <span className="absolute right-4 top-1/2 -translate-y-1/2 text-slate-400">
            <Spinner />
          </span>
        ) : null}
      </div>

      {errorMessage ? (
        <ErrorState
          message={errorMessage}
          onRetry={() => setRetryKey((key) => key + 1)}
        />
      ) : null}

      {searching ? <SkeletonCardGrid count={8} /> : null}

      {!searching && query.trim().length < MIN_QUERY_LENGTH ? (
        <EmptyState
          icon="⌕"
          title="Start typing to search"
          description="Enter at least two characters. Results come live from the iTunes Search API."
        />
      ) : null}

      {!searching && !errorMessage && current && results.length === 0 ? (
        <EmptyState
          icon="∅"
          title={`No albums found for "${debouncedTerm}"`}
          description="Try a different spelling, or search for the artist name instead of the album title."
        />
      ) : null}

      {!searching && results.length > 0 ? (
        <>
          <p className="text-sm text-slate-500 dark:text-slate-400">
            Showing {results.length} album{results.length === 1 ? "" : "s"}
          </p>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
            {results.map((item) => (
              <AlbumCard
                key={item.appleCatalogId}
                item={item}
                saving={savingIds.has(item.appleCatalogId)}
                onSave={() => handleSave(item)}
              />
            ))}
          </div>

          {/* Apple returns at most `limit` per call, so a full page implies more exist. */}
          {current && results.length >= current.offset + PAGE_SIZE ? (
            <div className="flex justify-center pt-2">
              <Button variant="secondary" disabled={loadingMore} onClick={loadMore}>
                {loadingMore ? <Spinner /> : null}
                Load more
              </Button>
            </div>
          ) : null}
        </>
      ) : null}
    </div>
  );
}

function AlbumCard({
  item,
  saving,
  onSave,
}: {
  item: CatalogItem;
  saving: boolean;
  onSave: () => void;
}) {
  return (
    <div className="flex flex-col overflow-hidden rounded-xl border border-slate-200 bg-white transition hover:shadow-md dark:border-slate-800 dark:bg-slate-900">
      <div className="relative aspect-square w-full bg-slate-100 dark:bg-slate-800">
        {item.artworkUrl ? (
          /* eslint-disable-next-line @next/next/no-img-element --
             Apple's CDN already serves this at exactly the size we render, so routing it
             through the Next image optimizer would add a hop and a cost for no gain. */
          <img
            src={item.artworkUrl}
            alt={`${item.title} cover art`}
            loading="lazy"
            className="h-full w-full object-cover"
          />
        ) : (
          <div className="flex h-full w-full items-center justify-center text-3xl text-slate-300">
            ♪
          </div>
        )}
      </div>

      <div className="flex flex-1 flex-col p-4">
        <h3 className="line-clamp-2 text-sm font-semibold" title={item.title}>
          {item.title}
        </h3>
        <p className="mt-0.5 line-clamp-1 text-sm text-slate-500 dark:text-slate-400">
          {item.artistName}
        </p>

        <div className="mt-2 flex flex-wrap gap-1.5 text-xs text-slate-500 dark:text-slate-400">
          {item.genre ? (
            <span className="rounded-full bg-slate-100 px-2 py-0.5 dark:bg-slate-800">
              {item.genre}
            </span>
          ) : null}
          {item.releaseDate ? (
            <span className="rounded-full bg-slate-100 px-2 py-0.5 dark:bg-slate-800">
              {item.releaseDate.slice(0, 4)}
            </span>
          ) : null}
          {item.trackCount ? (
            <span className="rounded-full bg-slate-100 px-2 py-0.5 dark:bg-slate-800">
              {item.trackCount} tracks
            </span>
          ) : null}
        </div>

        <div className="mt-auto pt-4">
          {item.savedInLibrary ? (
            <span className="inline-flex w-full items-center justify-center gap-1.5 rounded-md bg-emerald-50 px-3 py-2 text-sm font-medium text-emerald-700 dark:bg-emerald-950/40 dark:text-emerald-400">
              ✓ In your library
            </span>
          ) : (
            <Button onClick={onSave} disabled={saving} className="w-full">
              {saving ? <Spinner /> : null}
              Save to library
            </Button>
          )}
        </div>
      </div>
    </div>
  );
}
