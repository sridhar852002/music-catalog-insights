"use client";

import { useRouter } from "next/navigation";
import { useEffect } from "react";
import { useAuth } from "@/lib/auth-context";
import { Spinner } from "@/components/ui";

/** Entry point: send the visitor to the app or to the login screen. */
export default function Home() {
  const { user, loading } = useAuth();
  const router = useRouter();

  useEffect(() => {
    if (loading) return;
    router.replace(user ? "/search" : "/login");
  }, [user, loading, router]);

  return (
    <div className="flex min-h-screen flex-1 items-center justify-center">
      <Spinner className="h-6 w-6 text-slate-400" />
      <span className="sr-only">Loading</span>
    </div>
  );
}
