"use client";
import { useMemo, useState } from "react";

type Tab = "home" | "repos" | "work" | "explore";
const LANG: Record<string, string> = { Kotlin: "#a97bff", TypeScript: "#3178c6", JavaScript: "#e8c547", Python: "#3572a5", Rust: "#dea584" };

const REPOS = [
  { n: "weather-kit", d: "Kotlin weather client with offline forecasts and animated radar.", l: "Kotlin", s: 12, t: "2 minutes ago", priv: true },
  { n: "tidepool", d: "Habit tracker that syncs quietly when the network returns.", l: "TypeScript", s: 8, t: "3 days ago" },
  { n: "ledger-lite", d: "Tiny budgeting CLI. Plain text in, clear summaries out.", l: "Rust", s: 31, t: "3 days ago" },
  { n: "glow-ui", d: "Compose components with frosted glass and soft motion.", l: "Kotlin", s: 54, t: "Nov 26, 2026", fork: true },
  { n: "pixel-forge", d: "Sprite editor in the browser.", l: "JavaScript", s: 19, t: "Nov 20, 2026" },
  { n: "notebook-sync", d: "Markdown notes mirrored to Git.", l: "Python", s: 6, t: "Nov 12, 2026", priv: true },
];
const WORK = {
  Issues: [
    { t: "Radar tiles flicker on rotate", m: "weather-kit #42 · 2 days ago", f: "Assigned", c: "#14b8a6" },
    { t: "Sync conflicts drop the newest edit", m: "tidepool #17 · 5 days ago", f: "Assigned", c: "#14b8a6" },
    { t: "Add --json output", m: "ledger-lite #9 · mentioned you", f: "Mentioned", c: "#3b82f6" },
  ],
  "Pull requests": [
    { t: "Add dark glass theme", m: "glow-ui #61 · ready to merge", f: "Created", c: "#8b5cf6" },
    { t: "Cache forecasts for 6 hours", m: "weather-kit #44 · checks passing", f: "Created", c: "#8b5cf6" },
    { t: "Migrate to Room 2.7", m: "tidepool #20 · review requested", f: "Review requested", c: "#3b82f6" },
  ],
};
const TREND = [
  { o: "larpcity", n: "larp", d: "Read-only mirror of the LarpCity main repository.", l: "HLSL", c: "#8b8d98", s: "15k", f: "2.5k", t: "4 minutes ago" },
  { o: "northwind", n: "Game-Anything", d: "Play games. Learn anything.", l: "JavaScript", c: "#e8c547", s: "5.9k", f: "554", t: "2 minutes ago" },
  { o: "kiri", n: "iDroid", d: "Open an app. You're in iOS.", l: "C++", c: "#f34b7d", s: "5.7k", f: "660", t: "1 minute ago" },
  { o: "marlow", n: "tinyvm", d: "A 2 KB virtual machine written in Rust.", l: "Rust", c: "#dea584", s: "3.1k", f: "240", t: "1 hour ago" },
];
const MIX: [string, number][] = [["Kotlin", 46], ["TypeScript", 26], ["JavaScript", 16], ["Python", 8], ["Other", 4]];
const MIXC: Record<string, string> = { ...LANG, Other: "#8b8d98" };

const icons: Record<Tab, string> = {
  home: "M3 11 12 3l9 8v10h-6v-6H9v6H3z",
  repos: "M6 3h12v18l-6-4-6 4z",
  work: "M3 8h18v12H3zM9 8V5h6v3",
  explore: "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zm3.5 5.5-2 5-5 2 2-5z",
};
const labels: Record<Tab, string> = { home: "Home", repos: "Repos", work: "Work", explore: "Explore" };

/** Interactive preview of the Android app: Home, Repos, Work and Explore, with demo data. */
export default function Phone() {
  const [tab, setTab] = useState<Tab>("home");
  const [filter, setFilter] = useState("All");
  const [q, setQ] = useState("");
  const [kind, setKind] = useState<"Issues" | "Pull requests">("Issues");
  const [chip, setChip] = useState("Assigned");
  const [lang, setLang] = useState<string | null>(null);

  const repos = useMemo(() => REPOS.filter((r) =>
    (filter === "All" || (filter === "Public" && !r.priv) || (filter === "Private" && r.priv) ||
      (filter === "Sources" && !r.fork) || (filter === "Forks" && r.fork)) &&
    (r.n + r.d).toLowerCase().includes(q.toLowerCase())), [filter, q]);
  const work = WORK[kind].filter((w) => w.f === chip);
  const trend = TREND.filter((t) => !lang || t.l === lang);

  let off = 25;
  const arcs = MIX.map(([n, v]) => { const a = { n, v, o: off }; off -= v; return a; });

  const Chips = ({ items, on, set }: { items: string[]; on: string | null; set: (v: string) => void }) => (
    <div className="gp-chips">{items.map((c) => (
      <button key={c} className={c === on ? "on" : ""} onClick={() => set(c)}>{c}</button>))}</div>
  );
  const Seg = ({ a, b, on, set }: { a: string; b: string; on: string; set: (v: string) => void }) => (
    <div className="gp-seg">{[a, b].map((x) => (
      <button key={x} className={x === on ? "on" : ""} onClick={() => set(x)}>{x === on ? "✓ " : ""}{x}</button>))}</div>
  );

  return (
    <div className="stage">
      <div className="device">
        <div className="screen">
          <span className="island" />
          <div className="gp-scroll" key={tab}>
            {tab === "home" && (<>
              <div className="gp-top"><b>GitPlay</b></div>
              <div className="glass gp-line">
                <div><small>Good morning</small><strong className="big">Alex</strong><small>Friday, 11 December</small></div>
                <span className="ava">A</span>
              </div>
              <b>Needs your attention</b>
              <div className="gp-three">
                {([["3", "Issues", "#14b8a6", "work", "Issues"], ["2", "Open PRs", "#8b5cf6", "work", "Pull requests"], ["1", "Reviews", "#3b82f6", "work", "Pull requests"]] as const).map(([n, l, c, , k]) => (
                  <button key={l} className="glass gp-stat" onClick={() => { setKind(k); setChip(l === "Reviews" ? "Review requested" : l === "Open PRs" ? "Created" : "Assigned"); setTab("work"); }}>
                    <span className="dot" style={{ background: c }} /><strong>{n}</strong><small>{l}</small>
                  </button>))}
              </div>
              <b>Continue where you left off</b>
              <div className="gp-hrow">{["weather-kit|Kotlin weather client", "tidepool|Habit tracker", "ledger-lite|Budgeting CLI"].map((s) => {
                const [n, d] = s.split("|"); return <div key={n} className="glass gp-cont"><small>alex</small><b>{n}</b><small>{d}</small></div>; })}</div>
              <b>Your code at a glance</b>
              <div className="glass gp-line">
                <svg viewBox="0 0 42 42" width="84" height="84" aria-label="Language mix">
                  {arcs.map((a) => <circle key={a.n} cx="21" cy="21" r="15.9" fill="none" stroke={MIXC[a.n]} strokeWidth="4" strokeDasharray={`${a.v - 0.8} ${100 - a.v + 0.8}`} strokeDashoffset={a.o} strokeLinecap="round" />)}
                </svg>
                <div className="gp-leg">{MIX.map(([n, v]) => <div key={n}><span className="dot" style={{ background: MIXC[n] }} />{n}<em>{v}%</em></div>)}</div>
              </div>
            </>)}

            {tab === "repos" && (<>
              <div className="gp-top"><b>Repositories</b></div>
              <input className="glass gp-search" placeholder="Search name, topic or description" value={q} onChange={(e) => setQ(e.target.value)} aria-label="Search repositories" />
              <Chips items={["All", "Public", "Private", "Sources", "Forks"]} on={filter} set={setFilter} />
              <small>{repos.length} repos</small>
              {repos.map((r) => (
                <div key={r.n} className="gp-repo">
                  <b>{r.n}</b>{r.fork && <span className="gp-tag">FORK</span>}{r.priv && <span className="gp-tag">Private</span>}
                  <p>{r.d}</p>
                  <small><span className="dot" style={{ background: LANG[r.l] }} />{r.l} · ★ {r.s} · {r.t}</small>
                </div>))}
              {!repos.length && <p className="gp-empty"><b>No matches</b>Try another filter.</p>}
            </>)}

            {tab === "work" && (<>
              <div className="gp-top"><b>Work</b></div>
              <Seg a="Issues" b="Pull requests" on={kind} set={(v) => setKind(v as typeof kind)} />
              <Chips items={["Assigned", "Created", "Mentioned", "Review requested"]} on={chip} set={setChip} />
              {work.map((w) => (
                <div key={w.t} className="glass gp-item"><span className="dot" style={{ background: w.c }} /><div><b>{w.t}</b><br /><small>{w.m}</small></div></div>))}
              {!work.length && <p className="gp-empty"><b>All clear</b>No open {kind.toLowerCase()} match “{chip}”.</p>}
            </>)}

            {tab === "explore" && (<>
              <div className="gp-top"><b>Explore</b></div>
              <input className="glass gp-search" placeholder="Search GitHub" aria-label="Search GitHub" />
              <Seg a="Repositories" b="People" on="Repositories" set={() => {}} />
              <Chips items={["Kotlin", "JavaScript", "Python", "Rust"]} on={lang} set={(v) => setLang(lang === v ? null : v)} />
              <b>Trending this week</b>
              {trend.map((t) => (
                <div key={t.n} className="gp-repo">
                  <span>{t.o} / <b>{t.n}</b></span>
                  <p>{t.d}</p>
                  <small><span className="dot" style={{ background: t.c }} />{t.l} · ★ {t.s} · ⑂ {t.f} · {t.t}</small>
                </div>))}
              {!trend.length && <p className="gp-empty"><b>Nothing trending</b>Try another language.</p>}
            </>)}
          </div>

          <nav className="gp-nav" aria-label="Preview tabs">
            {(Object.keys(labels) as Tab[]).map((t) => (
              <button key={t} className={t === tab ? "on" : ""} onClick={() => setTab(t)} aria-current={t === tab}>
                <svg width="18" height="18" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d={icons[t]} /></svg>{labels[t]}
              </button>))}
          </nav>
        </div>
      </div>
    </div>
  );
}
