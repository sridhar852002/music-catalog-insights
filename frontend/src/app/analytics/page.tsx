"use client";

import Link from "next/link";
import { useCallback, useEffect, useState } from "react";
import { AppShell } from "@/components/AppShell";
import {
  ChartCard,
  GenreDonut,
  GrowthLine,
  RatingBar,
  ReleasesByYearBar,
  TopArtistsBar,
  TrackHistogram,
} from "@/components/charts";
import { EmptyState, ErrorState, Skeleton } from "@/components/ui";
import { ApiError, api } from "@/lib/api";
import type { AnalyticsResponse } from "@/lib/types";

export default function AnalyticsPage() {
  return (
    <AppShell>
      <AnalyticsView />
    </AppShell>
  );
}

/** Same single-state-machine shape as the library page, for the same reasons. */
type LoadState =
  | { status: "loading" }
  | { status: "ready"; data: AnalyticsResponse }
  | { status: "error"; message: string };

function AnalyticsView() {
  const [state, setState] = useState<LoadState>({ status: "loading" });
  const [reloadKey, setReloadKey] = useState(0);

  const reload = useCallback(() => setReloadKey((key) => key + 1), []);

  useEffect(() => {
    let cancelled = false;

    api.getAnalytics().then(
      (data) => {
        if (!cancelled) setState({ status: "ready", data });
      },
      (err) => {
        if (!cancelled) {
          setState({
            status: "error",
            message: err instanceof ApiError ? err.detail : "Could not load analytics.",
          });
        }
      },
    );

    return () => {
      cancelled = true;
    };
  }, [reloadKey]);

  if (state.status === "loading") return <AnalyticsSkeleton />;
  if (state.status === "error") {
    return <ErrorState message={state.message} onRetry={reload} />;
  }

  const data = state.data;
  const { summary } = data;

  if (summary.totalAlbums === 0) {
    return (
      <EmptyState
        icon="◔"
        title="No analytics yet"
        description="Save a few albums to your library and the charts will fill in automatically."
        action={
          <Link
            href="/search"
            className="inline-flex items-center rounded-md bg-indigo-600 px-4 py-2 text-sm font-medium text-white transition hover:bg-indigo-500"
          >
            Go to search
          </Link>
        }
      />
    );
  }

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-xl font-bold tracking-tight sm:text-2xl">Analytics</h1>
        <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">
          Everything below is computed from the {summary.totalAlbums} album
          {summary.totalAlbums === 1 ? "" : "s"} in your library.
        </p>
      </div>

      {/* Stat tiles: single numbers belong as figures, not as one-bar charts. */}
      <div className="grid grid-cols-2 gap-3 sm:gap-4 lg:grid-cols-4">
        <StatTile label="Albums" value={summary.totalAlbums} />
        <StatTile label="Artists" value={summary.distinctArtists} />
        <StatTile label="Genres" value={summary.distinctGenres} />
        <StatTile
          label="Avg. rating"
          value={summary.averageRating ?? "—"}
          hint={
            summary.averageRating === null
              ? "Nothing rated yet"
              : `${summary.ratedAlbums} of ${summary.totalAlbums} rated`
          }
        />
      </div>

      <div className="grid grid-cols-1 gap-4 xl:grid-cols-2">
        <ChartCard
          title="Albums by genre"
          subtitle="Share of your library, top five plus the rest"
          table={{
            columns: ["Genre", "Albums"],
            rows: data.albumsByGenre.map((g) => [g.label, g.count]),
          }}
        >
          <GenreDonut data={data.albumsByGenre} />
        </ChartCard>

        <ChartCard
          title="Top artists"
          subtitle="Artists you have saved most often"
          table={{
            columns: ["Artist", "Albums"],
            rows: data.topArtists.map((a) => [a.label, a.count]),
          }}
        >
          <TopArtistsBar data={data.topArtists} />
        </ChartCard>

        <ChartCard
          title="Releases by year"
          subtitle={
            summary.earliestReleaseYear && summary.latestReleaseYear
              ? `Spanning ${summary.earliestReleaseYear} to ${summary.latestReleaseYear}`
              : "Release years across your library"
          }
          table={{
            columns: ["Year", "Albums"],
            rows: data.releasesByYear.map((y) => [String(y.year), y.count]),
          }}
        >
          <ReleasesByYearBar data={data.releasesByYear} />
        </ChartCard>

        <ChartCard
          title="Album length"
          subtitle="How many tracks your albums have"
          table={{
            columns: ["Tracks", "Albums"],
            rows: data.trackCountHistogram.map((b) => [b.label, b.count]),
          }}
        >
          <TrackHistogram data={data.trackCountHistogram} />
        </ChartCard>

        <ChartCard
          title="Library growth"
          subtitle="Cumulative albums saved over time"
          table={{
            columns: ["Month", "Total albums"],
            rows: data.libraryGrowth.map((g) => [g.month, g.cumulative]),
          }}
        >
          <GrowthLine data={data.libraryGrowth} />
        </ChartCard>

        <ChartCard
          title="Your ratings"
          subtitle="How you have scored what you saved"
          table={{
            columns: ["Rating", "Albums"],
            rows: data.ratingDistribution.map((r) => [r.label, r.count]),
          }}
        >
          <RatingBar data={data.ratingDistribution} />
        </ChartCard>
      </div>
    </div>
  );
}

function StatTile({
  label,
  value,
  hint,
}: {
  label: string;
  value: number | string;
  hint?: string;
}) {
  return (
    <div className="rounded-xl border border-slate-200 bg-white p-4 dark:border-slate-800 dark:bg-slate-900">
      <p className="text-xs font-medium uppercase tracking-wide text-slate-500 dark:text-slate-400">
        {label}
      </p>
      <p className="mt-1 text-2xl font-bold tabular-nums sm:text-3xl">{value}</p>
      {hint ? <p className="mt-1 text-xs text-slate-400">{hint}</p> : null}
    </div>
  );
}

function AnalyticsSkeleton() {
  return (
    <div className="space-y-6">
      <Skeleton className="h-8 w-40" />
      <div className="grid grid-cols-2 gap-4 lg:grid-cols-4">
        {Array.from({ length: 4 }).map((_, i) => (
          <Skeleton key={i} className="h-24" />
        ))}
      </div>
      <div className="grid grid-cols-1 gap-4 xl:grid-cols-2">
        {Array.from({ length: 6 }).map((_, i) => (
          <Skeleton key={i} className="h-72" />
        ))}
      </div>
    </div>
  );
}
