"use client";

import { useRouter } from "next/navigation";
import {
  createContext,
  useCallback,
  useContext,
  useMemo,
  useSyncExternalStore,
  type ReactNode,
} from "react";
import { api } from "./api";
import { authStore } from "./auth-store";
import type { AuthUser } from "./types";

interface AuthContextValue {
  user: AuthUser | null;
  /** True until the stored session has been read on the client. */
  loading: boolean;
  login: (email: string, password: string) => Promise<void>;
  register: (email: string, password: string, displayName: string) => Promise<void>;
  logout: () => void;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const router = useRouter();

  /*
   * The session lives in localStorage, which is an external store rather than
   * React state - so it is read through useSyncExternalStore instead of being
   * copied into state by an effect. That keeps the server and hydration renders
   * consistent, avoids a cascading re-render on mount, and makes a sign-out in
   * another tab propagate here for free.
   */
  const snapshot = useSyncExternalStore(
    authStore.subscribe,
    authStore.getSnapshot,
    authStore.getServerSnapshot,
  );

  const login = useCallback(async (email: string, password: string) => {
    const response = await api.login(email, password);
    authStore.set(response.token, response.user);
  }, []);

  const register = useCallback(
    async (email: string, password: string, displayName: string) => {
      const response = await api.register(email, password, displayName);
      authStore.set(response.token, response.user);
    },
    [],
  );

  const logout = useCallback(() => {
    authStore.clear();
    router.push("/login");
  }, [router]);

  const value = useMemo(
    () => ({
      user: snapshot ?? null,
      loading: snapshot === undefined,
      login,
      register,
      logout,
    }),
    [snapshot, login, register, logout],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error("useAuth must be used inside an AuthProvider");
  }
  return context;
}
