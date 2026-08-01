import type { AuthUser } from "./types";

const TOKEN_KEY = "mci.token";
const USER_KEY = "mci.user";

/**
 * `undefined` means "not known yet" — the value the server and the hydration pass
 * both see, because localStorage does not exist there. Once the client takes over,
 * the snapshot is always `AuthUser | null`. That distinction is what lets guarded
 * pages tell "still loading" apart from "definitely signed out" without keeping a
 * separate loading flag in React state.
 */
export type AuthSnapshot = AuthUser | null | undefined;

const listeners = new Set<() => void>();

/*
 * useSyncExternalStore compares snapshots by identity, so a fresh object on every
 * read would loop forever. The parsed user is cached against the raw string and
 * only re-parsed when the underlying value actually changes.
 */
let cachedRaw: string | null = null;
let cachedUser: AuthUser | null = null;

function emit() {
  for (const listener of listeners) listener();
}

function safeParse(raw: string): AuthUser | null {
  try {
    return JSON.parse(raw) as AuthUser;
  } catch {
    return null;
  }
}

export const authStore = {
  subscribe(listener: () => void): () => void {
    listeners.add(listener);
    // Keeps tabs in sync: signing out in one tab signs out the others.
    window.addEventListener("storage", listener);
    return () => {
      listeners.delete(listener);
      window.removeEventListener("storage", listener);
    };
  },

  getSnapshot(): AuthSnapshot {
    const raw = window.localStorage.getItem(USER_KEY);
    if (raw !== cachedRaw) {
      cachedRaw = raw;
      cachedUser = raw ? safeParse(raw) : null;
    }
    return cachedUser;
  },

  getServerSnapshot(): AuthSnapshot {
    return undefined;
  },

  getToken(): string | null {
    if (typeof window === "undefined") return null;
    return window.localStorage.getItem(TOKEN_KEY);
  },

  set(token: string, user: AuthUser) {
    window.localStorage.setItem(TOKEN_KEY, token);
    window.localStorage.setItem(USER_KEY, JSON.stringify(user));
    emit();
  },

  clear() {
    if (typeof window === "undefined") return;
    window.localStorage.removeItem(TOKEN_KEY);
    window.localStorage.removeItem(USER_KEY);
    emit();
  },
};
