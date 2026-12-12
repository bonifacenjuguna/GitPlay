import type { Metadata } from "next";
import { readFileSync } from "node:fs";
import { join } from "node:path";
import SiteHeader from "@/components/SiteHeader";
import { parseReleases } from "@/lib/releases";

export const metadata: Metadata = { title: "Versions", description: "Every GitPlay app and website release." };
// Built once per deploy from web/releases/*.md (update those files to change this page).
export const dynamic = "force-static";

const streams = [
  { id: "app", title: "Android app", color: "#3b82f6" },
  { id: "web", title: "Website", color: "#14b8a6" },
];

function Note({ text }: { text: string }) {
  const i = text.indexOf(": ");
  return i > 0 && i < 40 ? <li><b>{text.slice(0, i)}</b>{text.slice(i)}</li> : <li>{text}</li>;
}

export default function Versions() {
  const data = streams.map((s) => ({
    ...s,
    releases: parseReleases(readFileSync(join(process.cwd(), "releases", `${s.id}.md`), "utf8")),
  }));
  return (
    <div className="wrap">
      <SiteHeader current="versions" />
      <main className="fb">
        <section className="fb-head">
          <h1>Versions</h1>
          <p>Everything that changed, since the start. The app and website are versioned separately.</p>
        </section>
        <nav className="vs-jump" aria-label="Jump to">
          {data.map((s) => (
            <a key={s.id} href={`#${s.id}`} className="glass">
              <small>{s.title}</small>
              <strong>{s.releases[0].version}</strong>
            </a>
          ))}
        </nav>
        {data.map((s) => (
          <section key={s.id} id={s.id} className="vs" aria-label={s.title}>
            <h2>{s.title}</h2>
            <div className="fb-list">
              {s.releases.map((r, i) => (
                <details key={r.version} open={i === 0} className="fb-item" style={{ "--s": s.color } as React.CSSProperties}>
                  <summary>
                    <strong>{r.version}</strong>
                    {i === 0 && <span className="fb-status">Latest</span>}
                    <small>{r.date ? `${r.date} · ` : ""}{r.notes.length} {r.notes.length === 1 ? "change" : "changes"}</small>
                  </summary>
                  <ul>{r.notes.map((n) => <Note key={n} text={n} />)}</ul>
                </details>
              ))}
            </div>
          </section>
        ))}
      </main>
    </div>
  );
}
