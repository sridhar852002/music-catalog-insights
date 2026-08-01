import type { NextConfig } from "next";

/*
 * `standalone` emits a self-contained server bundle, which is what the Dockerfile
 * copies into its runtime stage. It is opt-in via an env var rather than always on
 * so that Vercel builds stay completely stock - Vercel produces its own output and
 * has no use for the standalone folder, and leaving the flag set there is just an
 * unnecessary difference between what we test and what Vercel builds.
 */
const nextConfig: NextConfig = {
  ...(process.env.BUILD_STANDALONE === "true"
    ? { output: "standalone" as const }
    : {}),
};

export default nextConfig;
