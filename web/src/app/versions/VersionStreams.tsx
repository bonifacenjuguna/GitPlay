"use client";

import { useEffect, useState } from "react";
import type { Release } from "@/lib/releases";

type Stream = { id: string; title: string; color: string; releases: Release[] };

const day = new Intl.DateTimeFormat("en-GB", { day: "numeric", month: "short", year: "numeric", timeZone: "UTC" });

function Note({ text }: { text: string }) {
  const i = text.indexOf(": ");
  return i > 0 && i < 40 ? <li><b>{text.slice(0, i)}</b>{text.slice(i)}</li> : <li>{text}</li>;
}

/** One history at a time. The choice is kept in the URL (/versions#web) so it can be linked. */
export default function VersionStreams({ streams }: { streams: Stream[] }) {
  const [selected, setSelected] = useState(streams[0].id);

  useEffect(() => {
    const read = () => {
      const id = window.location.hash.slice(1);
      if (streams.some((s) => s.id === id)) setSelected(id);
    };
    read();
    window.addEventListener("hashchange", read);
    return () => window.removeEventListener("hashchange", read);
  }, [streams]);

  const current = streams.find((s) => s.id === selected) ?? streams[0];

  function choose(id: string) {
    setSelected(id);
    window.history.replaceState(null, "", `#${id}`);
  }

  return (
    <>
      <div className="vs-jump" role="group" aria-label="Choose a release history">
        {streams.map((s) => (
          <button
            key={s.id}
            type="button"
            aria-pressed={s.id === current.id}
            onClick={() => choose(s.id)}
            style={{ "--s": s.color } as React.CSSProperties}
          >
            <i aria-hidden="true" />
            <span>
              <small>{s.title}</small>
              <strong>{s.releases[0].version}</strong>
            </span>
          </button>
        ))}
      </div>
      <section key={current.id} className="vs" aria-label={current.title}>
        <h2>{current.title}</h2>
        <div className="fb-list">
          {current.releases.map((r, i) => (
            <details key={r.version} open={i === 0} className="fb-item" style={{ "--s": current.color } as React.CSSProperties}>
              <summary>
                <strong>{r.version}</strong>
                {i === 0 && <span className="fb-status">Latest</span>}
                <small>
                  {r.date && <><time dateTime={r.date}>{day.format(new Date(r.date))}</time> · </>}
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
