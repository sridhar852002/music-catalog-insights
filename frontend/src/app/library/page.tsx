"use client";

import Link from "next/link";
import { useCallback, useEffect, useState } from "react";
import { AppShell } from "@/components/AppShell";
import {
  Button,
  EmptyState,
  ErrorState,
  SkeletonCardGrid,
  Spinner,
  StarRating,
} from "@/components/ui";
import { ApiError, api } from "@/lib/api";
import type { LibraryAlbum, PagedResponse } from "@/lib/types";

const PAGE_SIZE = 12;

const SORT_OPTIONS = [
  { value: "createdAt", label: "Recently added" },
  { value: "title", label: "Title" },
  { value: "artistName", label: "Artist" },
  { value: "releaseDate", label: "Release date" },
  { value: "trackCount", label: "Track count" },
  { value: "userRating", label: "Your rating" },
];

export default function LibraryPage() {
  return (
    <AppShell>
      <LibraryView />
    </AppShell>
  );
}

/**
 * One state machine rather than separate loading/error/data flags: they can never
 * disagree, and every transition happens inside a promise callback, so the fetch
 * effect never calls setState synchronously in its own body.
 */
type LoadState =
  | { status: "loading" }
  | { status: "ready"; data: PagedResponse<LibraryAlbum> }
  | { status: "error"; message: string };

function LibraryView() {
  const [state, setState] = useState<LoadState>({ status: "loading" });
  const [page, setPage] = useState(0);
  const [sort, setSort] = useState("createdAt");
  const [direction, setDirection] = useState("desc");
  const [editing, setEditing] = useState<LibraryAlbum | null>(null);
  // Bumped by mutations to re-run the fetch effect without duplicating the call.
  const [reloadKey, setReloadKey] = useState(0);

  const reload = useCallback(() => setReloadKey((key) => key + 1), []);

  useEffect(() => {
    let cancelled = false;

    api.getLibrary(page, PAGE_SIZE, sort, direction).then(
      (data) => {
        if (!cancelled) setState({ status: "ready", data });
      },
      (err) => {
        if (!cancelled) {
          setState({
            status: "error",
            message:
              err instanceof ApiError ? err.detail : "Could not load your library.",
          });
        }
      },
    );

    return () => {
      cancelled = true;
    };
  }, [page, sort, direction, reloadKey]);

  const data = state.status === "ready" ? state.data : null;

  async function handleDelete(album: LibraryAlbum) {
    if (!window.confirm(`Remove "${album.title}" from your library?`)) return;

    try {
      await api.deleteAlbum(album.id);
      /*
       * Removing the last row of a non-first page would otherwise leave the user
       * staring at an empty page, so step back one instead of reloading in place.
       */
      if (data && data.content.length === 1 && page > 0) {
        setPage(page - 1);
      } else {
        reload();
      }
    } catch (err) {
      setState({
        status: "error",
        message: err instanceof ApiError ? err.detail : "Could not remove that album.",
      });
    }
  }

  function handleSaved(updated: LibraryAlbum) {
    // Patch the row in place rather than refetching: the server already returned
    // the new state, and a refetch would scroll the user back to the top.
    setState((prev) =>
      prev.status === "ready"
        ? {
            status: "ready",
            data: {
              ...prev.data,
              content: prev.data.content.map((a) => (a.id === updated.id ? updated : a)),
            },
          }
        : prev,
    );
    setEditing(null);
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-4 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <h1 className="text-xl font-bold tracking-tight sm:text-2xl">Your library</h1>
          <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">
            {data
              ? `${data.totalElements} album${data.totalElements === 1 ? "" : "s"} saved`
              : "Loading your saved albums…"}
          </p>
        </div>

        <div className="flex items-center gap-2">
          <label htmlFor="sort" className="sr-only">
            Sort by
          </label>
          <select
            id="sort"
            value={sort}
            onChange={(e) => {
              setSort(e.target.value);
              setPage(0);
            }}
            className="rounded-md border border-slate-300 bg-white px-3 py-2 text-sm outline-none focus:border-indigo-500 dark:border-slate-700 dark:bg-slate-900"
          >
            {SORT_OPTIONS.map((option) => (
              <option key={option.value} value={option.value}>
                {option.label}
              </option>
            ))}
          </select>

          <Button
            variant="secondary"
            onClick={() => {
              setDirection((d) => (d === "desc" ? "asc" : "desc"));
              setPage(0);
            }}
          >
            {direction === "desc" ? "↓ Desc" : "↑ Asc"}
          </Button>
        </div>
      </div>

      {state.status === "error" ? (
        <ErrorState message={state.message} onRetry={reload} />
      ) : null}

      {state.status === "loading" ? <SkeletonCardGrid count={PAGE_SIZE} /> : null}

      {data && data.content.length === 0 ? (
        <EmptyState
          icon="♪"
          title="Your library is empty"
          description="Search the iTunes catalog and save a few albums. Analytics and AI answers unlock as soon as you do."
          action={
            <Link
              href="/search"
              className="inline-flex items-center rounded-md bg-indigo-600 px-4 py-2 text-sm font-medium text-white transition hover:bg-indigo-500"
            >
              Go to search
            </Link>
          }
        />
      ) : null}

      {data && data.content.length > 0 ? (
        <>
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
            {data.content.map((album) => (
              <LibraryCard
                key={album.id}
                album={album}
                onEdit={() => setEditing(album)}
                onDelete={() => handleDelete(album)}
              />
            ))}
          </div>

          {data.totalPages > 1 ? (
            <div className="flex items-center justify-center gap-3 pt-2">
              <Button
                variant="secondary"
                disabled={data.first}
                onClick={() => setPage((p) => Math.max(0, p - 1))}
              >
                ← Previous
              </Button>
              <span className="text-sm text-slate-500 dark:text-slate-400">
                Page {data.page + 1} of {data.totalPages}
              </span>
              <Button
                variant="secondary"
                disabled={data.last}
                onClick={() => setPage((p) => p + 1)}
              >
                Next →
              </Button>
            </div>
          ) : null}
        </>
      ) : null}

      {editing ? (
        <EditDialog
          album={editing}
          onClose={() => setEditing(null)}
          onSaved={handleSaved}
        />
      ) : null}
    </div>
  );
}

function LibraryCard({
  album,
  onEdit,
  onDelete,
}: {
  album: LibraryAlbum;
  onEdit: () => void;
  onDelete: () => void;
}) {
  return (
    <div className="flex flex-col overflow-hidden rounded-xl border border-slate-200 bg-white dark:border-slate-800 dark:bg-slate-900">
      <div className="aspect-square w-full bg-slate-100 dark:bg-slate-800">
        {album.artworkUrl ? (
          /* eslint-disable-next-line @next/next/no-img-element -- see search page */
          <img
            src={album.artworkUrl}
            alt={`${album.title} cover art`}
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
        <h3 className="line-clamp-2 text-sm font-semibold" title={album.title}>
          {album.title}
        </h3>
        <p className="mt-0.5 line-clamp-1 text-sm text-slate-500 dark:text-slate-400">
          {album.artistName}
        </p>

        <div className="mt-2 flex flex-wrap gap-1.5 text-xs text-slate-500 dark:text-slate-400">
          {album.genre ? (
            <span className="rounded-full bg-slate-100 px-2 py-0.5 dark:bg-slate-800">
              {album.genre}
            </span>
          ) : null}
          {album.releaseDate ? (
            <span className="rounded-full bg-slate-100 px-2 py-0.5 dark:bg-slate-800">
              {album.releaseDate.slice(0, 4)}
            </span>
          ) : null}
          {album.trackCount ? (
            <span className="rounded-full bg-slate-100 px-2 py-0.5 dark:bg-slate-800">
              {album.trackCount} tracks
            </span>
          ) : null}
        </div>

        <div className="mt-3">
          <StarRating value={album.userRating} />
        </div>

        {album.userNotes ? (
          <p className="mt-2 line-clamp-2 text-xs italic text-slate-500 dark:text-slate-400">
            “{album.userNotes}”
          </p>
        ) : null}

        <div className="mt-auto flex gap-2 pt-4">
          <Button variant="secondary" onClick={onEdit} className="flex-1">
            Edit
          </Button>
          <Button variant="danger" onClick={onDelete}>
            Remove
          </Button>
        </div>
      </div>
    </div>
  );
}

function EditDialog({
  album,
  onClose,
  onSaved,
}: {
  album: LibraryAlbum;
  onClose: () => void;
  onSaved: (updated: LibraryAlbum) => void;
}) {
  const [rating, setRating] = useState<number | null>(album.userRating);
  const [notes, setNotes] = useState(album.userNotes ?? "");
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  // Escape closes the dialog, as any modal should.
  useEffect(() => {
    function onKey(event: KeyboardEvent) {
      if (event.key === "Escape") onClose();
    }
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [onClose]);

  async function handleSave() {
    setSaving(true);
    setError(null);
    try {
      onSaved(await api.updateAlbum(album.id, rating, notes.trim() || null));
    } catch (err) {
      setError(err instanceof ApiError ? err.detail : "Could not save your changes.");
    } finally {
      setSaving(false);
    }
  }

  return (
    <div
      className="fixed inset-0 z-40 flex items-center justify-center bg-slate-900/50 p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="edit-title"
      onClick={onClose}
    >
      <div
        className="w-full max-w-md rounded-xl border border-slate-200 bg-white p-6 shadow-xl dark:border-slate-800 dark:bg-slate-900"
        onClick={(e) => e.stopPropagation()}
      >
        <h2 id="edit-title" className="text-base font-semibold">
          {album.title}
        </h2>
        <p className="mt-0.5 text-sm text-slate-500 dark:text-slate-400">
          {album.artistName}
        </p>

        <div className="mt-5">
          <span className="mb-2 block text-sm font-medium text-slate-700 dark:text-slate-300">
            Your rating
          </span>
          <div className="flex items-center gap-3">
            <StarRating value={rating} onChange={setRating} size="md" />
            <span className="text-xs text-slate-500 dark:text-slate-400">
              {rating ? `${rating}/5 — click again to clear` : "Not rated"}
            </span>
          </div>
        </div>

        <div className="mt-5">
          <label
            htmlFor="notes"
            className="mb-2 block text-sm font-medium text-slate-700 dark:text-slate-300"
          >
            Your notes
          </label>
          <textarea
            id="notes"
            rows={4}
            value={notes}
            maxLength={2000}
            onChange={(e) => setNotes(e.target.value)}
            placeholder="Why you saved it, when you listen to it…"
            className="w-full resize-none rounded-md border border-slate-300 bg-white px-3 py-2 text-sm outline-none transition focus:border-indigo-500 focus:ring-2 focus:ring-indigo-500/20 dark:border-slate-700 dark:bg-slate-950"
          />
          <p className="mt-1 text-right text-xs text-slate-400">{notes.length}/2000</p>
        </div>

        {error ? (
          <p role="alert" className="mt-3 text-sm text-red-600 dark:text-red-400">
            {error}
          </p>
        ) : null}

        <div className="mt-6 flex justify-end gap-2">
          <Button variant="secondary" onClick={onClose}>
            Cancel
          </Button>
          <Button onClick={handleSave} disabled={saving}>
            {saving ? <Spinner /> : null}
            Save changes
          </Button>
        </div>
      </div>
    </div>
  );
}
