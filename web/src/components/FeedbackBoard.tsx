"use client";
import Shots from "@/components/Shots";
import Notices from "@/components/Notices";
import type { Notice } from "@/lib/notices";

import { useCallback, useEffect, useRef, useState } from "react";
import FeedbackIcon from "@/components/FeedbackIcons";
import {
  CATEGORIES, IMPACTS, STATUSES,
  type CategoryId, type PublicItem,
} from "@/lib/feedback";

type Filter = CategoryId | "all";
type Sort = "new" | "top";
type Counts = Record<Filter, number>;
export type BoardData = { items: PublicItem[]; total: number; counts: Counts; stages: Record<string, number> };

const catById = (id: CategoryId) => CATEGORIES.find((c) => c.id === id)!;

/** Deterministic on server and client (fixed locale and zone), so the page hydrates without a mismatch. */
const dateFmt = new Intl.DateTimeFormat("en-GB", { day: "numeric", month: "short", year: "numeric", timeZone: "UTC" });
const when = (ms: number) => dateFmt.format(new Date(ms));

function voterId(): string {
  const make = () => (crypto.randomUUID ? crypto.randomUUID() : `${Date.now()}-${Math.random().toString(36).slice(2)}-padding`).replace(/[^A-Za-z0-9_-]/g, "");
  try {
    const saved = localStorage.getItem("gp_voter");
    if (saved && /^[A-Za-z0-9_-]{16,64}$/.test(saved)) return saved;
    const fresh = make();
    localStorage.setItem("gp_voter", fresh);
    return fresh;
  } catch {
    return make(); // storage blocked: likes still work for this visit
  }
}

export default function FeedbackBoard({
  initial, initialFilter, initialSort, available, notices,
}: { notices: Notice[]; initial: BoardData; initialFilter: Filter; initialSort: Sort; available: boolean }) {
  const [filter, setFilter] = useState<Filter>(initialFilter);
  const [sort, setSort] = useState<Sort>(initialSort);
  const [items, setItems] = useState<PublicItem[]>(initial.items);
  const [hidden, setHidden] = useState<string[]>([]);
  useEffect(() => {
    try { setHidden(JSON.parse(localStorage.getItem("gp-hidden") ?? "[]")); } catch {}
  }, []);
  const saveHidden = (next: string[]) => {
    setHidden(next);
    try { localStorage.setItem("gp-hidden", JSON.stringify(next)); } catch {}
  };
  const [total, setTotal] = useState(initial.total);
  const [counts, setCounts] = useState<Counts>(initial.counts);
  const [stages, setStages] = useState(initial.stages);
  const [stage, setStage] = useState("");
  const [search, setSearch] = useState("");
  const extra = useRef({ st: "", q: "" });
  const timer = useRef<ReturnType<typeof setTimeout>>(undefined);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const voter = useRef<string>("");
  const request = useRef(0);

  const load = useCallback(async (f: Filter, s: Sort, offset: number, append: boolean) => {
    const ticket = ++request.current;
    setBusy(true);
    setError(null);
    try {
      const res = await fetch(`/api/feedback?category=${f}&sort=${s}&offset=${offset}&st=${extra.current.st}&q=${encodeURIComponent(extra.current.q)}`, {
        headers: voter.current ? { "x-gp-voter": voter.current } : {},
      });
      if (!res.ok) throw new Error(String(res.status));
      const data = (await res.json()) as BoardData;
      if (ticket !== request.current) return; // a newer request replaced this one
      setItems((prev) => (append ? [...prev, ...data.items.filter((n) => !prev.some((p) => p.id === n.id))] : data.items));
      setTotal(data.total);
      setCounts(data.counts);
      setStages(data.stages);
    } catch {
      if (ticket === request.current) setError("Couldn’t load feedback. Check your connection and try again.");
    } finally {
      if (ticket === request.current) setBusy(false);
    }
  }, []);

  // Once we know who is looking, fetch again so the posts they already liked show as liked.
  useEffect(() => {
    voter.current = voterId();
    if (available) void load(initialFilter, initialSort, 0, false);
  }, [available, initialFilter, initialSort, load]);

  const choose = (f: Filter, s: Sort) => {
    setFilter(f);
    setSort(s);
    const q = new URLSearchParams();
    if (f !== "all") q.set("c", f);
    if (s !== "new") q.set("s", s);
    const qs = q.toString();
    history.replaceState(null, "", qs ? `/feedback?${qs}` : "/feedback");
    void load(f, s, 0, false);
  };

  const like = async (item: PublicItem) => {
    const flip = (liked: boolean, likes: number) =>
      setItems((prev) => prev.map((p) => (p.id === item.id ? { ...p, liked, likes } : p)));
    flip(!item.liked, Math.max(0, item.likes + (item.liked ? -1 : 1))); // optimistic
    try {
      const res = await fetch(`/api/feedback/${item.id}/like`, { method: "POST", headers: { "x-gp-voter": voter.current } });
      if (!res.ok) throw new Error(String(res.status));
      const data = (await res.json()) as { liked: boolean; likes: number };
      flip(data.liked, data.likes);
    } catch {
      flip(item.liked, item.likes);
      setError("Couldn’t save your like. Please try again.");
    }
  };

  const pickStage = (id: string) => {
    setStage(id);
    extra.current.st = id;
    void load(filter, sort, 0, false);
  };
  const type = (value: string) => {
    setSearch(value);
    extra.current.q = value.trim();
    clearTimeout(timer.current);
    timer.current = setTimeout(() => void load(filter, sort, 0, false), 300);
  };

  const shown = total;
  const narrowed = filter !== "all" || stage !== "" || search.trim() !== "";
  const more = items.length < total;

  return (
    <>
    <nav className="track" aria-label="Filter by progress">
      {[{ id: "", label: "All reports", color: "var(--ink)", n: counts.all },
        ...STATUSES.filter((s) => s.id !== "declined").map((s) => ({ ...s, n: stages[s.id] ?? 0 }))].map((s) => (
        <button key={s.id} type="button" aria-pressed={stage === s.id} style={{ "--s": s.color } as React.CSSProperties} onClick={() => pickStage(s.id)}>
          <strong>{s.n}</strong>
          <span>{s.label}</span>
        </button>
      ))}
    </nav>
    <div className="fb-layout">
      <aside className="fb-tools" aria-label="Filter feedback">
        <div className="fb-chips" role="group" aria-label="Filter by category">
          <button
            type="button"
            className="fb-chip"
            aria-pressed={filter === "all"}
            onClick={(e) => { choose("all", sort); keepInView(e.currentTarget); }}
          >
            <FeedbackIcon name="all" size={15} />
            <em>All</em>
            <span>{counts.all}</span>
          </button>
          {CATEGORIES.map((c) => (
            <button
              key={c.id}
              type="button"
              className="fb-chip"
              style={{ "--c": c.color } as React.CSSProperties}
              aria-pressed={filter === c.id}
              onClick={(e) => { choose(c.id, sort); keepInView(e.currentTarget); }}
            >
              <FeedbackIcon name={c.id} size={15} />
              <em>{c.label}</em>
              <span>{counts[c.id]}</span>
            </button>
          ))}
        </div>
      </aside>

      <section className="fb-feed" aria-label="Feedback posts">
        <Notices items={notices.filter((n) => n.places.includes("feedback") || n.places.includes(`cat:${filter}`))} />
        <div className="fb-feedhead">
          <input type="search" value={search} maxLength={60} placeholder="Search reports" aria-label="Search reports" onChange={(e) => type(e.target.value)} />
          <div className="fb-seg" role="group" aria-label="Sort">
            <button type="button" aria-pressed={sort === "new"} onClick={() => choose(filter, "new")}>Newest</button>
            <button type="button" aria-pressed={sort === "top"} onClick={() => choose(filter, "top")}>Top</button>
          </div>
        </div>
        <p className="fb-count" aria-live="polite">
          {available ? `${shown} ${shown === 1 ? "report" : "reports"}` : "Feedback"}
          {filter !== "all" && ` in ${catById(filter).label}`}
        </p>

        {error && <p className="fb-error" role="alert">{error}</p>}

        {!available ? (
          <div className="fb-empty"><b>The board is being set up</b>Feedback will appear here very soon.</div>
        ) : items.length === 0 && !busy ? (
          <div className="fb-empty">
            <b>{narrowed ? "No reports match" : "No reports yet"}</b>
            {narrowed ? "Clear the search or pick another category or stage." : "Be the first. Open GitPlay, then Menu, then Feedback."}
          </div>
        ) : (
          <ol className="fb-list" aria-busy={busy}>
            {hidden.length > 0 && <li><button type="button" className="fb-chip" onClick={() => saveHidden([])}>Show hidden posts</button></li>}
            {items.filter((item) => !hidden.includes(item.author ?? `#${item.id}`)).map((item) => (
              <Post key={item.id} item={item} onLike={() => like(item)} onHide={() => saveHidden([...hidden, item.author ?? `#${item.id}`])} />
            ))}
          </ol>
        )}

        {available && more && (
          <button type="button" className="fb-more" disabled={busy} onClick={() => load(filter, sort, items.length, true)}>
            {busy ? "Loading…" : "Show more"}
          </button>
        )}
      </section>
    </div>
    </>
  );
}

/** On a phone the chips scroll sideways; keep the one just tapped in view. */
function keepInView(el: HTMLElement) {
  el.scrollIntoView({ inline: "center", block: "nearest", behavior: "smooth" });
}

function Post({ item, onLike, onHide }: { item: PublicItem; onLike: () => void; onHide: () => void }) {
  const cat = catById(item.category);
  const status = STATUSES.find((s) => s.id === item.status);
  const impact = IMPACTS.find((i) => i.id === item.impact);
  const long = item.body.length > 280 || item.body.split("\n").length > 5;
  const [open, setOpen] = useState(false);
  const meta = [item.area, item.version && `v${item.version}`, item.android, item.device].filter(Boolean) as string[];

  return (
    <li id={`f-${item.id}`} className="fb-item" style={{ "--c": cat.color, "--s": status?.color ?? "var(--rim)" } as React.CSSProperties}>

      <div className="fb-main">
        <div className="fb-tags">
          <span className="fb-tag"><FeedbackIcon name={item.category} size={13} />{cat.label}</span>
          {impact && <span className="fb-tag fb-quiet">{impact.label}</span>}
          {item.pinned && <span className="fb-status" style={{ "--s": "var(--blue)" } as React.CSSProperties}>Pinned</span>}
          {status && (
            <span className="fb-status" style={{ "--s": status.color } as React.CSSProperties}>{status.label}</span>
          )}
        </div>

        <h2>{item.title}</h2>
        <p className={`fb-body${long && !open ? " clamp" : ""}`}>{item.body}</p>
        <Shots id={item.id} shots={item.shots} />
        {item.steps && open && (
          <div className="fb-steps"><b>Steps to reproduce</b><p>{item.steps}</p></div>
        )}
        {(long || item.steps) && (
          <button type="button" className="fb-link" onClick={() => setOpen(!open)} aria-expanded={open}>
            {open ? "Show less" : long ? "Read more" : "Show steps"}
          </button>
        )}

        {item.reply && (
          <div className="fb-reply">
            <b><FeedbackIcon name="reply" size={13} />From the team</b>
            <p>{item.reply}</p>
          </div>
        )}

        <footer className="fb-foot">
          <span className="fb-by">
            {item.author ? (
              // eslint-disable-next-line @next/next/no-img-element
              <img src={`https://github.com/${item.author}.png?size=48`} alt="" width={20} height={20} loading="lazy" />
            ) : (
              <i className="fb-anon"><FeedbackIcon name="ghost" size={12} /></i>
            )}
            {item.author ? `@${item.author}` : "Anonymous"}
          </span>
          <time dateTime={new Date(item.createdAt).toISOString()}>{when(item.createdAt)}</time>
          {meta.length > 0 && <span className="fb-meta">{meta.join(" · ")}</span>}
          <button type="button" className="fb-chip" onClick={onHide}>{item.author ? "Hide this user" : "Hide"}</button>
          <button
            type="button"
            className="fb-like"
            aria-pressed={item.liked}
            aria-label={`${item.liked ? "Remove your like from" : "Like"} “${item.title}”. ${item.likes} ${item.likes === 1 ? "like" : "likes"}`}
            onClick={onLike}
          >
            <FeedbackIcon name="like" size={18} filled={item.liked} />
            <span>{item.likes}</span>
          </button>
        </footer>
      </div>
    </li>
  );
}

