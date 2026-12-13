"use client";

import { useEffect } from "react";

/** Shown when a page fails while rendering. The rest of the site keeps working; the person can retry in place. */
export default function ErrorPage({ error, reset }: { error: Error & { digest?: string }; reset: () => void }) {
  useEffect(() => {
    console.error("[page] render failed", error.digest ?? error.name);
  }, [error]);

  return (
    <main className="grid min-h-dvh place-items-center p-8 text-center">
      <div className="max-w-md">
        <h1 className="text-2xl font-semibold">Something went wrong</h1>
        <p className="mt-2 text-[color:var(--muted)]">This page couldn’t load. It’s usually brief, so trying again often works.</p>
        {error.digest ? <p className="mt-2 font-mono text-xs text-[color:var(--muted)]">Reference: {error.digest}</p> : null}
        <div className="mt-6 flex justify-center gap-3">
          <button type="button" onClick={reset} className="rounded-full bg-[color:var(--blue)] px-5 py-2.5 font-semibold text-white">
            Try again
          </button>
          <a href="/" className="rounded-full border border-[color:var(--rim)] px-5 py-2.5 font-semibold">
            Home
          </a>
        </div>
      </div>
    </main>
  );
}
