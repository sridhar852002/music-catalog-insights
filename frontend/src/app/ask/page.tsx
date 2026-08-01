"use client";

import { useEffect, useState, type FormEvent } from "react";
import { AppShell } from "@/components/AppShell";
import {
  Button,
  Card,
  EmptyState,
  ErrorState,
  Notice,
  Skeleton,
  Spinner,
  StarRating,
} from "@/components/ui";
import { ApiError, api } from "@/lib/api";
import { renderEmphasis } from "@/lib/emphasis";
import type { AiStatusResponse, InsightsResponse, NlQueryResponse } from "@/lib/types";

const EXAMPLES = [
  "jazz albums from the 50s and 60s",
  "my best rated rock albums",
  "long albums with at least 15 tracks",
  "which albums have I not rated yet",
  "albums by Radiohead",
];

export default function AskPage() {
  return (
    <AppShell>
      <AskView />
    </AppShell>
  );
}

function AskView() {
  const [question, setQuestion] = useState("");
  const [result, setResult] = useState<NlQueryResponse | null>(null);
  const [asking, setAsking] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [status, setStatus] = useState<AiStatusResponse | null>(null);

  useEffect(() => {
    // Best-effort: if the status probe fails the page still works.
    api.getAiStatus().then(setStatus).catch(() => setStatus(null));
  }, []);

  async function ask(text: string) {
    const trimmed = text.trim();
    if (trimmed.length < 3) return;

    setAsking(true);
    setError(null);
    try {
      setResult(await api.askAi(trimmed));
    } catch (err) {
      setError(err instanceof ApiError ? err.detail : "Could not answer that question.");
    } finally {
      setAsking(false);
    }
  }

  function handleSubmit(event: FormEvent) {
    event.preventDefault();
    ask(question);
  }

  return (
    <div className="space-y-6">
      <div>
        <h1 className="font-display text-3xl text-ink sm:text-4xl">Ask your library</h1>
        <p className="mt-1 text-sm text-muted">
          Ask in plain English. The question is translated into a structured filter that
          runs against your saved albums.
        </p>
      </div>

      {status ? (
        <p className="text-xs text-muted">
          {status.enabled ? (
            <>
              Model:{" "}
              <span className="font-medium text-ink">
                {status.model}
              </span>{" "}
              via {status.provider}
            </>
          ) : (
            <>
              No LLM key configured — answers come from the built-in rule-based parser.
            </>
          )}
        </p>
      ) : null}

      <form onSubmit={handleSubmit} className="flex flex-col gap-2 sm:flex-row">
        <input
          type="text"
          value={question}
          onChange={(e) => setQuestion(e.target.value)}
          placeholder="e.g. my best rated jazz albums from the 60s"
          aria-label="Your question"
          maxLength={500}
          className="flex-1 rounded-md border border-line-strong bg-card px-4 py-3 text-sm text-ink outline-none transition placeholder:text-faint focus:border-accent focus:ring-2 focus:ring-accent/20"
        />
        <Button type="submit" disabled={asking || question.trim().length < 3}>
          {asking ? <Spinner /> : null}
          Ask
        </Button>
      </form>

      <div className="flex flex-wrap gap-2">
        {EXAMPLES.map((example) => (
          <button
            key={example}
            type="button"
            onClick={() => {
              setQuestion(example);
              ask(example);
            }}
            disabled={asking}
            className="rounded-full border border-line-strong px-3 py-1 text-xs text-muted transition hover:border-accent hover:text-accent disabled:opacity-50"
          >
            {example}
          </button>
        ))}
      </div>

      {error ? <ErrorState message={error} onRetry={() => ask(question)} /> : null}

      {asking ? (
        <div className="space-y-3">
          <Skeleton className="h-24" />
          <Skeleton className="h-16" />
        </div>
      ) : null}

      {!asking && result ? <QueryResult result={result} /> : null}

      {!asking && !result && !error ? <InsightsPanel /> : null}
    </div>
  );
}

function QueryResult({ result }: { result: NlQueryResponse }) {
  return (
    <div className="space-y-4">
      {result.notice ? <Notice>{result.notice}</Notice> : null}

      <Card>
        <p className="text-base leading-relaxed text-ink">
          {renderEmphasis(result.answer)}
        </p>

        <div className="mt-4 border-t border-line pt-3">
          {/*
            Showing the filter that actually ran keeps the feature honest: the user
            can see exactly how their question was interpreted, and spot it when the
            interpretation is wrong.
          */}
          <p className="text-xs text-muted">
            <span className="font-medium">How this was interpreted:</span>{" "}
            {result.interpretation}
          </p>
          <p className="mt-1 text-xs text-faint">
            Planned by {result.plannedBy} · {result.matchCount} match
            {result.matchCount === 1 ? "" : "es"}
          </p>
        </div>
      </Card>

      {result.results.length === 0 ? (
        <EmptyState
          icon="∅"
          title="No albums matched"
          description="Try relaxing the genre, year range or rating in your question."
        />
      ) : (
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3">
          {result.results.map((album) => (
            <div
              key={album.id}
              className="flex gap-3 rounded-lg border border-line bg-card p-3"
            >
              <div className="h-16 w-16 shrink-0 overflow-hidden rounded-sm bg-card-sunken">
                {album.artworkUrl ? (
                  /* eslint-disable-next-line @next/next/no-img-element -- see search page */
                  <img
                    src={album.artworkUrl}
                    alt=""
                    loading="lazy"
                    className="h-full w-full object-cover"
                  />
                ) : (
                  <div className="flex h-full w-full items-center justify-center text-faint">
                    ♪
                  </div>
                )}
              </div>

              <div className="min-w-0 flex-1">
                <p className="line-clamp-1 font-display text-sm text-ink" title={album.title}>
                  {album.title}
                </p>
                <p className="line-clamp-1 text-xs text-muted">
                  {album.artistName}
                </p>
                <p className="mt-0.5 text-xs text-faint">
                  {[
                    album.genre,
                    album.releaseDate?.slice(0, 4),
                    album.trackCount ? `${album.trackCount} tracks` : null,
                  ]
                    .filter(Boolean)
                    .join(" · ")}
                </p>
                <div className="mt-1">
                  <StarRating value={album.userRating} />
                </div>
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}

/** Shown before the first question so the page is never a bare input box. */
function InsightsPanel() {
  const [insights, setInsights] = useState<InsightsResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;

    api
      .getInsights()
      .then((data) => {
        if (!cancelled) setInsights(data);
      })
      .catch((err) => {
        if (!cancelled) {
          setError(err instanceof ApiError ? err.detail : "Could not load insights.");
        }
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });

    return () => {
      cancelled = true;
    };
  }, []);

  if (loading) return <Skeleton className="h-40" />;
  if (error) return <ErrorState message={error} />;
  if (!insights) return null;

  return (
    <div className="space-y-4">
      {insights.notice ? <Notice>{insights.notice}</Notice> : null}

      <Card>
        <h2 className="mb-2 font-display text-lg text-ink">Your library at a glance</h2>
        <p className="text-sm leading-relaxed text-ink">
          {renderEmphasis(insights.summary)}
        </p>

        {insights.highlights.length > 0 ? (
          <ul className="mt-4 space-y-1.5">
            {insights.highlights.map((highlight) => (
              <li
                key={highlight}
                className="flex gap-2 text-sm text-muted"
              >
                <span className="text-accent" aria-hidden="true">
                  •
                </span>
                {highlight}
              </li>
            ))}
          </ul>
        ) : null}

        {insights.recommendations.length > 0 ? (
          <div className="mt-4 border-t border-line pt-3">
            <p className="mb-1.5 text-[11px] font-medium uppercase tracking-[0.14em] text-faint">
              Suggestions
            </p>
            <ul className="space-y-1.5">
              {insights.recommendations.map((rec) => (
                <li key={rec} className="text-sm text-muted">
                  {rec}
                </li>
              ))}
            </ul>
          </div>
        ) : null}

        <p className="mt-4 text-xs text-faint">Generated by {insights.generatedBy}</p>
      </Card>
    </div>
  );
}
