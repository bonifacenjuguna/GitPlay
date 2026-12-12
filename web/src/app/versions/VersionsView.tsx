"use client";

import { useEffect, useState } from "react";
import type { Release } from "@/lib/releases";

export type Stream = { id: string; title: string; color: string; releases: Release[] };

function Note({ text }: { text: string }) {
  const i = text.indexOf(": ");
  return i > 0 && i < 40 ? <li><b>{text.slice(0, i)}</b>{text.slice(i)}</li> : <li>{text}</li>;
}

/** "2026-12-13" -> "13 Dec 2026" (fixed UTC so server and browser always agree). */
function nice(date: string) {
  return new Date(`${date}T00:00:00Z`).toLocaleDateString("en-GB", { day: "numeric", month: "short", year: "numeric", timeZone: "UTC" });
}

/** Pick Android app or Website; only that one's versions and changes are shown below. */
export default function VersionsView({ streams }: { streams: Stream[] }) {
  const [id, setId] = useState(streams[0].id);

  // Open on the stream in the link (/versions#web) and keep the link in step with the choice.
  useEffect(() => {
    const fromHash = () => {
      const h = window.location.hash.slice(1);
      if (streams.some((s) => s.id === h)) setId(h);
    };
    fromHash();
    window.addEventListener("hashchange", fromHash);
    return () => window.removeEventListener("hashchange", fromHash);
  }, [streams]);

  const pick = (next: string) => {
    setId(next);
    window.history.replaceState(null, "", `#${next}`);
  };

  const s = streams.find((x) => x.id === id) ?? streams[0];

  return (
    <>
      <div className="vs-jump" role="tablist" aria-label="Show versions for">
        {streams.map((t) => (
          <button
            key={t.id}
            type="button"
            role="tab"
            id={`tab-${t.id}`}
            aria-selected={t.id === s.id}
            aria-controls={`panel-${t.id}`}
            className="glass"
            style={{ "--s": t.color } as React.CSSProperties}
            onClick={() => pick(t.id)}
          >
            <small>{t.title}</small>
            <strong>{t.releases[0].version}</strong>
          </button>
        ))}
      </div>
      <section key={s.id} id={`panel-${s.id}`} role="tabpanel" aria-labelledby={`tab-${s.id}`} className="vs">
        <h2>{s.title}</h2>
        <div className="fb-list">
          {s.releases.map((r, i) => (
            <details key={r.version} open={i === 0} className="fb-item" style={{ "--s": s.color } as React.CSSProperties}>
              <summary>
                <strong>{r.version}</strong>
                {i === 0 && <span className="fb-status">Latest</span>}
                <small>
                  {r.date ? `${nice(r.date)} · ` : ""}
                  {r.notes.length} {r.notes.length === 1 ? "change" : "changes"}
                </small>
              </summary>
              <ul>{r.notes.map((n) => <Note key={n} text={n} />)}</ul>
            </details>
          ))}
        </div>
      </section>
    </>
  );
}
