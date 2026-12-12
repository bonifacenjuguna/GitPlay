"use client";
import { useCallback, useEffect, useState } from "react";
import { STATUSES, type FeedbackRecord } from "@/lib/feedback";
import type { Settings } from "@/lib/settings";

const VIEWS = ["Inbox", "Open", "Pinned", "Hidden", "All"] as const;
const FIELDS: [keyof Settings, string][] = [
  ["banner", "Announcement banner (empty hides it)"], ["hero_title", "Home headline"], ["hero_text", "Home intro"],
  ["app_url", "Android app download link (https)"], ["blocked_words", "Words to mask in new posts (comma separated)"],
];

export default function AdminPanel({ login }: { login: string }) {
  const [items, setItems] = useState<FeedbackRecord[]>([]);
  const [settings, setSettings] = useState<Settings | null>(null);
  const [view, setView] = useState<(typeof VIEWS)[number] | "Site">("Inbox");
  const [q, setQ] = useState("");
  const [picked, setPicked] = useState<string[]>([]);
  const [note, setNote] = useState("Loading…");

  const load = useCallback(async () => {
    const res = await fetch("/api/admin");
    if (res.status === 401) return location.reload();
    if (!res.ok) return setNote("Couldn’t load. Check the database connection and refresh.");
    const data = await res.json();
    setItems(data.items); setSettings(data.settings); setNote("");
  }, []);
  useEffect(() => { void load(); }, [load]);

  const send = async (body: object, done = "Saved") => {
    const res = await fetch("/api/admin", { method: "POST", body: JSON.stringify(body) });
    if (!res.ok) return setNote((await res.json()).error);
    await load(); setNote(done);
  };
  const patch = (ids: string[], p: object) => send({ action: "update", ids, patch: p });
  const remove = (ids: string[]) => {
    if (confirm(`Delete ${ids.length} post(s) for good? Hide keeps a copy.`)) {
      void send({ action: "delete", ids }, "Deleted"); setPicked([]);
    }
  };
  const inView = (i: FeedbackRecord, v: string) =>
    v === "Inbox" ? !i.status && !i.hidden
    : v === "Open" ? i.status === "planned" || i.status === "progress"
    : v === "Pinned" ? !!i.pinned : v === "Hidden" ? !!i.hidden : true;
  const shown = items.filter((i) => inView(i, view) && `${i.title} ${i.body} ${i.author ?? ""}`.toLowerCase().includes(q.toLowerCase()));
  const ids = picked.filter((id) => shown.some((i) => i.id === id));

  return (
    <main className="adm">
      <div className="adm-row">
        <h1>Admin</h1>
        <span>{login}</span>
        <button onClick={() => fetch("/api/admin", { method: "DELETE" }).then(() => location.reload())}>Sign out</button>
      </div>
      <nav className="adm-row">
        {[...VIEWS, "Site" as const].map((v) => (
          <button key={v} aria-pressed={view === v} onClick={() => { setView(v); setPicked([]); }}>
            {v}{v !== "Site" && ` ${items.filter((i) => inView(i, v)).length}`}
          </button>
        ))}
      </nav>
      <p role="status">{note}</p>

      {view === "Site" ? settings && (
        <section className="glass adm-card">
          {FIELDS.map(([key, label]) => (
            <label key={key}>{label}
              <textarea rows={2} value={settings[key]} onChange={(e) => setSettings({ ...settings, [key]: e.target.value })} />
            </label>
          ))}
          <label className="adm-row">
            <input type="checkbox" checked={settings.feedback_open === "1"}
              onChange={(e) => setSettings({ ...settings, feedback_open: e.target.checked ? "1" : "0" })} />
            Accept new feedback
          </label>
          <button onClick={() => send({ action: "settings", settings }, "Site updated")}>Save changes</button>
        </section>
      ) : (
        <>
          <input type="search" placeholder="Search title, details or author" value={q} onChange={(e) => setQ(e.target.value)} />
          {ids.length > 0 && (
            <div className="adm-row">
              <b>{ids.length} selected</b>
              <StatusSelect onPick={(status) => patch(ids, { status })} />
              <button onClick={() => patch(ids, { hidden: view !== "Hidden" })}>{view === "Hidden" ? "Unhide" : "Hide"}</button>
              <button className="danger" onClick={() => remove(ids)}>Delete</button>
            </div>
          )}
          {!note && !shown.length && <p>Nothing here.</p>}
          {shown.map((i) => (
            <article key={i.id} className="glass adm-card">
              <label className="adm-row">
                <input type="checkbox" checked={picked.includes(i.id)}
                  onChange={(e) => setPicked(e.target.checked ? [...picked, i.id] : picked.filter((x) => x !== i.id))} />
                <b>{i.title}</b>
              </label>
              <small>{i.category}, {i.author ?? "anonymous"}, {new Date(i.createdAt).toLocaleDateString()}, {i.likes} likes
                {i.device && `, ${i.device}`}{i.hidden && " (hidden)"}</small>
              <p>{i.body}</p>
              <div className="adm-row">
                <StatusSelect value={i.status} onPick={(status) => patch([i.id], { status })} />
                <button onClick={() => patch([i.id], { pinned: !i.pinned })}>{i.pinned ? "Unpin" : "Pin"}</button>
                <button onClick={() => patch([i.id], { hidden: !i.hidden })}>{i.hidden ? "Unhide" : "Hide"}</button>
                <button className="danger" onClick={() => remove([i.id])}>Delete</button>
              </div>
              <details>
                <summary>Reply or censor text</summary>
                <form onSubmit={(e) => { e.preventDefault(); void patch([i.id], Object.fromEntries(new FormData(e.currentTarget))); }}>
                  <label>Public reply<textarea name="reply" maxLength={600} defaultValue={i.reply} /></label>
                  <label>Title<input name="title" maxLength={80} defaultValue={i.title} /></label>
                  <label>Details<textarea name="body" rows={4} maxLength={2000} defaultValue={i.body} /></label>
                  <button>Save changes</button>
                </form>
              </details>
            </article>
          ))}
        </>
      )}
    </main>
  );
}

function StatusSelect({ value, onPick }: { value?: string; onPick: (s: string | null) => void }) {
  return (
    <select aria-label="Status" value={value ?? ""} onChange={(e) => onPick(e.target.value === "none" ? null : e.target.value || null)}>
      <option value="" disabled={!value}>Set status</option>
      {value && <option value="none">No status</option>}
      {STATUSES.map((s) => <option key={s.id} value={s.id}>{s.label}</option>)}
    </select>
  );
}
