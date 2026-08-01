"use client";

import type { ReactNode } from "react";

/*
 * Shared primitives.
 *
 * Every colour here is a semantic token (paper / card / ink / muted / line /
 * accent) defined once in globals.css for each mode, so nothing below carries a
 * `dark:` colour variant. Changing the theme is a one-file edit.
 */

/** Card shell used by every panel so spacing and borders stay consistent. */
export function Card({
  children,
  className = "",
}: {
  children: ReactNode;
  className?: string;
}) {
  return (
    <div className={`rounded-lg border border-line bg-card p-5 ${className}`}>
      {children}
    </div>
  );
}

export function SectionHeading({
  title,
  subtitle,
}: {
  title: string;
  subtitle?: string;
}) {
  return (
    <div className="mb-4">
      <h2 className="font-display text-lg text-ink">{title}</h2>
      {subtitle ? <p className="mt-0.5 text-sm text-muted">{subtitle}</p> : null}
    </div>
  );
}

/**
 * Page title. Kept as its own component so the display face and the rule beneath
 * it stay identical across pages instead of being re-typed each time.
 */
export function PageHeading({
  title,
  subtitle,
}: {
  title: string;
  subtitle?: string;
}) {
  return (
    <div className="border-b border-line pb-5">
      <h1 className="font-display text-3xl text-ink sm:text-4xl">{title}</h1>
      {subtitle ? (
        <p className="mt-2 max-w-2xl text-sm text-muted">{subtitle}</p>
      ) : null}
    </div>
  );
}

/**
 * Skeleton placeholder. Sized to match the content it replaces so the layout does
 * not jump when real data arrives.
 */
export function Skeleton({ className = "" }: { className?: string }) {
  return (
    <div
      className={`animate-pulse rounded bg-card-sunken ${className}`}
      aria-hidden="true"
    />
  );
}

export function SkeletonCardGrid({ count = 8 }: { count?: number }) {
  return (
    <div className="grid grid-cols-1 gap-5 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
      {Array.from({ length: count }).map((_, i) => (
        <div key={i} className="rounded-lg border border-line bg-card p-4">
          <Skeleton className="mb-3 aspect-square w-full" />
          <Skeleton className="mb-2 h-4 w-3/4" />
          <Skeleton className="h-3 w-1/2" />
        </div>
      ))}
    </div>
  );
}

/** Shown when a request succeeded but there is nothing to display. */
export function EmptyState({
  icon = "◎",
  title,
  description,
  action,
}: {
  icon?: string;
  title: string;
  description: string;
  action?: ReactNode;
}) {
  return (
    <div className="flex flex-col items-center justify-center rounded-lg border border-dashed border-line-strong px-6 py-16 text-center">
      <div className="mb-3 text-3xl text-faint" aria-hidden="true">
        {icon}
      </div>
      <h3 className="font-display text-xl text-ink">{title}</h3>
      <p className="mt-1.5 max-w-sm text-sm text-muted">{description}</p>
      {action ? <div className="mt-6">{action}</div> : null}
    </div>
  );
}

/** Shown when a request failed. Always offers a retry rather than a dead end. */
export function ErrorState({
  message,
  onRetry,
}: {
  message: string;
  onRetry?: () => void;
}) {
  return (
    <div
      role="alert"
      className="rounded-lg border border-danger/30 bg-danger-soft px-5 py-4"
    >
      <p className="text-sm font-semibold text-danger">Something went wrong</p>
      <p className="mt-1 text-sm text-ink/80">{message}</p>
      {onRetry ? (
        <button
          type="button"
          onClick={onRetry}
          className="mt-3 rounded-md border border-danger/40 px-3 py-1.5 text-sm font-medium text-danger transition hover:bg-danger/10"
        >
          Try again
        </button>
      ) : null}
    </div>
  );
}

/** Non-blocking advisory, used for the AI fallback notice. */
export function Notice({ children }: { children: ReactNode }) {
  return (
    <div className="rounded-lg border-l-2 border-accent bg-accent-soft px-4 py-3 text-sm text-ink">
      {children}
    </div>
  );
}

export function Button({
  children,
  onClick,
  type = "button",
  variant = "primary",
  disabled = false,
  className = "",
}: {
  children: ReactNode;
  onClick?: () => void;
  type?: "button" | "submit";
  variant?: "primary" | "secondary" | "danger" | "ghost";
  disabled?: boolean;
  className?: string;
}) {
  const variants: Record<string, string> = {
    // The accent earns its loudness by being rare: primary actions only.
    primary: "bg-accent text-on-accent hover:bg-accent-hover",
    secondary: "border border-line-strong bg-card text-ink hover:bg-card-sunken",
    danger: "border border-danger/40 text-danger hover:bg-danger/10",
    ghost: "text-muted hover:bg-card-sunken hover:text-ink",
  };

  return (
    <button
      type={type}
      onClick={onClick}
      disabled={disabled}
      className={`inline-flex items-center justify-center gap-1.5 rounded-md px-4 py-2 text-sm font-medium transition disabled:cursor-not-allowed disabled:opacity-50 ${variants[variant]} ${className}`}
    >
      {children}
    </button>
  );
}

export function Spinner({ className = "h-4 w-4" }: { className?: string }) {
  return (
    <svg
      className={`animate-spin ${className}`}
      viewBox="0 0 24 24"
      fill="none"
      aria-hidden="true"
    >
      <circle
        className="opacity-25"
        cx="12"
        cy="12"
        r="10"
        stroke="currentColor"
        strokeWidth="4"
      />
      <path
        className="opacity-75"
        fill="currentColor"
        d="M4 12a8 8 0 018-8V0C5.373 0 0 5.373 0 12h4z"
      />
    </svg>
  );
}

/** Small caps metadata chip used for genre / year / track count. */
export function Chip({ children }: { children: ReactNode }) {
  return (
    <span className="rounded-sm bg-card-sunken px-1.5 py-0.5 text-[11px] tracking-wide text-muted">
      {children}
    </span>
  );
}

/** Read-only star display plus an optional click handler for editing. */
export function StarRating({
  value,
  onChange,
  size = "sm",
}: {
  value: number | null;
  onChange?: (rating: number | null) => void;
  size?: "sm" | "md";
}) {
  const dimension = size === "sm" ? "text-sm" : "text-xl";

  return (
    <div className={`flex items-center gap-0.5 ${dimension}`}>
      {[1, 2, 3, 4, 5].map((star) => (
        <button
          key={star}
          type="button"
          disabled={!onChange}
          aria-label={`${star} star${star === 1 ? "" : "s"}`}
          // Clicking the current rating clears it, so a mis-click is undoable.
          onClick={() => onChange?.(value === star ? null : star)}
          className={`leading-none transition ${
            onChange ? "cursor-pointer hover:scale-110" : "cursor-default"
          } ${value !== null && star <= value ? "text-accent" : "text-line-strong"}`}
        >
          ★
        </button>
      ))}
    </div>
  );
}
