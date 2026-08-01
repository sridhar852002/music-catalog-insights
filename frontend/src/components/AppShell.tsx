"use client";

import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useEffect, useState, type ReactNode } from "react";
import { useAuth } from "@/lib/auth-context";
import { Spinner } from "./ui";

const NAV = [
  { href: "/search", label: "Search" },
  { href: "/library", label: "Library" },
  { href: "/analytics", label: "Analytics" },
  { href: "/ask", label: "Ask AI" },
];

/**
 * Chrome plus the client-side route guard for every authenticated page.
 *
 * <p>The guard runs in an effect rather than middleware because the JWT lives in
 * localStorage, which the server cannot read. `loading` gates the redirect so a
 * logged-in user reloading the page never gets bounced to /login before rehydration.
 */
export function AppShell({ children }: { children: ReactNode }) {
  const { user, loading, logout } = useAuth();
  const router = useRouter();
  const pathname = usePathname();
  const [menuOpen, setMenuOpen] = useState(false);

  useEffect(() => {
    if (!loading && !user) {
      router.replace("/login");
    }
  }, [loading, user, router]);

  if (loading || !user) {
    return (
      <div className="flex min-h-screen items-center justify-center">
        <Spinner className="h-6 w-6 text-faint" />
        <span className="sr-only">Loading</span>
      </div>
    );
  }

  return (
    <div className="min-h-screen">
      <header className="sticky top-0 z-20 border-b border-line bg-paper/90 backdrop-blur">
        <div className="mx-auto flex max-w-6xl items-center justify-between gap-4 px-5 py-4 sm:px-8">
          <Link href="/search" className="flex items-baseline gap-2">
            <span className="font-display text-lg tracking-tight text-ink">
              Music Catalog
            </span>
            <span className="hidden text-[11px] uppercase tracking-[0.18em] text-faint sm:inline">
              Insights
            </span>
          </Link>

          <nav className="hidden items-center gap-1 md:flex">
            {NAV.map((item) => {
              const active = pathname === item.href;
              return (
                <Link
                  key={item.href}
                  href={item.href}
                  className={`rounded-md px-3 py-1.5 text-sm transition ${
                    active
                      ? "bg-accent-soft font-medium text-accent"
                      : "text-muted hover:bg-card-sunken hover:text-ink"
                  }`}
                >
                  {item.label}
                </Link>
              );
            })}
          </nav>

          <div className="flex items-center gap-3">
            <span className="hidden text-sm text-muted sm:inline">
              {user.displayName}
            </span>
            <button
              type="button"
              onClick={logout}
              className="rounded-md border border-line-strong px-3 py-1.5 text-sm text-ink transition hover:bg-card-sunken"
            >
              Sign out
            </button>
            <button
              type="button"
              aria-label="Toggle navigation"
              aria-expanded={menuOpen}
              onClick={() => setMenuOpen((open) => !open)}
              className="rounded-md p-2 text-muted transition hover:bg-card-sunken md:hidden"
            >
              <span aria-hidden="true">☰</span>
            </button>
          </div>
        </div>

        {menuOpen ? (
          <nav className="border-t border-line px-5 py-2 md:hidden">
            {NAV.map((item) => (
              <Link
                key={item.href}
                href={item.href}
                onClick={() => setMenuOpen(false)}
                className={`block rounded-md px-3 py-2 text-sm ${
                  pathname === item.href
                    ? "bg-accent-soft font-medium text-accent"
                    : "text-muted"
                }`}
              >
                {item.label}
              </Link>
            ))}
          </nav>
        ) : null}
      </header>

      <main className="mx-auto max-w-6xl px-5 py-8 sm:px-8 sm:py-10">{children}</main>
    </div>
  );
}
