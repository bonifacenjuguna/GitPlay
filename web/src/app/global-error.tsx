"use client";

/** Last resort: the layout itself failed, so this page brings its own html, body and colours. */
export default function GlobalError({ reset }: { error: Error & { digest?: string }; reset: () => void }) {
  return (
    <html lang="en">
      <body
        style={{ margin: 0, minHeight: "100dvh", display: "grid", placeItems: "center", font: "16px/1.5 system-ui,sans-serif", background: "#0b0b0d", color: "#f3f3f5", textAlign: "center" }}
      >
        <main style={{ maxWidth: "28rem", padding: "2rem" }}>
          <h1 style={{ fontSize: "1.4rem", margin: "0 0 .5rem" }}>GitPlay hit a problem</h1>
          <p style={{ margin: "0 0 1.5rem", color: "#a3a5ad" }}>The site couldn’t load. Please try again in a moment.</p>
          <button
            type="button"
            onClick={reset}
            style={{ border: 0, borderRadius: 999, padding: ".7rem 1.4rem", background: "#7aa7ff", color: "#0b1b4d", fontWeight: 600, fontSize: "1rem" }}
          >
            Try again
          </button>
        </main>
      </body>
    </html>
  );
}
