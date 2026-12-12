"use client";

import { useEffect, useState } from "react";
import type { CSSProperties } from "react";
import { formatDate, stage, type Release } from "@/lib/releases";

export type Stream = { id: string; title: string; tagline: string; color: string; releases: Release[] };

/** "Title: what changed" → bold title + text. */
function Note({ text }: { text: string }) {
  const i = text.indexOf(": ");
  return i > 0 && i < 40 ? <li><b>{text.slice(0, i)}</b>{text.slice(i)}</li> : <li>{text}</li>;
}

/** Tabbed history: pick the Android app or the website and only that history shows. The choice lives in the URL hash (#app, #web). */
export default function VersionsView({ streams }: { streams: Stream[] }) {
  const [id, setId] = useState(streams[0].id);
  const [all, setAll] = useState(false);

  useEffect(() => {
    const read = () => {
      const h = location.hash.slice(1);
      if (streams.some((s) => s.id === h)) setId(h);
    };
    read();
    addEventListener("hashchange", read);
    return () => removeEventListener("hashchange", read);
  }, [streams]);

  const pick = (next: string) => {
    setId(next);
    setAll(false);
    history.replaceState(null, "", `#${next}`);
  };

  const s = streams.find((x) => x.id === id) ?? streams[0];
  const first = s.releases[0];
  const last = s.releases.at(-1)!;
  const total = s.releases.reduce((n, r) => n + r.notes.length, 0);

  return (
    <>
      <div className="vs-tabs" role="tablist" aria-label="Choose what to see">
        {streams.map((x) => {
          const on = x.id === s.id;
          return (
            <button
              key={x.id}
              role="tab"
              id={`tab-${x.id}`}
              aria-selected={on}
              aria-controls="vs-panel"
              tabIndex={on ? 0 : -1}
              className="vs-tab glass"
              style={{ "--s": x.color } as CSSProperties}
              onClick={() => pick(x.id)}
              onKeyDown={(e) => {
                if (e.key !== "ArrowRight" && e.key !== "ArrowLeft") return;
                const n = streams[(streams.indexOf(x) + (e.key === "ArrowRight" ? 1 : streams.length - 1)) % streams.length];
                pick(n.id);
                document.getElementById(`tab-${n.id}`)?.focus();
              }}
            >
              <small>{x.title}</small>
              <strong>{x.releases[0].version}</strong>
              <span>{x.releases[0].date ? `Updated ${formatDate(x.releases[0].date)}` : "Latest release"}</span>
            </button>
          );
        })}
      </div>

      <section id="vs-panel" role="tabpanel" aria-labelledby={`tab-${s.id}`} className="vs" style={{ "--s": s.color } as CSSProperties} key={s.id}>
        <header className="vs-sum">
          <div>
            <h2>{s.title}</h2>
            <p>{s.tagline}</p>
          </div>
          <dl>
            <div><dt>Releases</dt><dd>{s.releases.length}</dd></div>
            <div><dt>Changes</dt><dd>{total}</dd></div>
            <div><dt>Since</dt><dd>{last.date ? formatDate(last.date) : "the start"}</dd></div>
          </dl>
        </header>

        {s.releases.length > 1 && (
          <button type="button" className="vs-all" onClick={() => setAll((v) => !v)} aria-pressed={all}>
            {all ? "Collapse all" : "Expand all"}
          </button>
        )}

        <ol className="vs-line">
          {s.releases.map((r, i) => (
            <li key={`${s.id}-${r.version}-${all}`}>
              <details open={all || r.version === first.version} className="fb-item vs-rel">
                <summary>
                  <strong>{r.version}</strong>
                  {i === 0 && <span className="fb-status">Latest</span>}
                  <span className="vs-stage">{stage(r.version)}</span>
                  <small>
                    {r.date && <time dateTime={r.date}>{formatDate(r.date)}</time>}
                    {r.date && " · "}
                    {r.notes.length} {r.notes.length === 1 ? "change" : "changes"}
                  </small>
                </summary>
                <ul>{r.notes.map((n) => <Note key={n} text={n} />)}</ul>
              </details>
            </li>
          ))}
        </ol>
      </section>
    </>
  );
}
