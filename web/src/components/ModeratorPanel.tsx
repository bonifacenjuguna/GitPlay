"use client";
import { useCallback, useEffect, useState } from "react";
import { STATUSES, type FeedbackRecord } from "@/lib/feedback";
import type { Settings } from "@/lib/settings";
import Shots from "@/components/Shots";
import Menu from "@/components/moderators/Menu";
import Announcements from "@/components/moderators/Announcements";
import type { Notice } from "@/lib/notices";

// Add a future tool here and give it a panel below.
const SECTIONS = ["Overview", "Feedback", "Announce", "Rules"] as const;

const VIEWS = ["Pending", "Inbox", "Open", "Pinned", "Hidden", "All"] as const;
export default function ModeratorPanel({ login }: { login: string }) {
  const [items, setItems] = useState<FeedbackRecord[]>([]);
  const [settings, setSettings] = useState<Settings | null>(null);
  const [view, setView] = useState<(typeof VIEWS)[number]>("Inbox");
  const [section, setSection] = useState<(typeof SECTIONS)[number]>("Overview");
  const [notices, setNotices] = useState<Notice[]>([]);
  const [log, setLog] = useState<{ who: string; what: string; at: string }[]>([]);
  const [q, setQ] = useState("");
  const [picked, setPicked] = useState<string[]>([]);
  const [note, setNote] = useState("Loading…");

  const load = useCallback(async () => {
    const res = await fetch("/api/moderators");
    if (res.status === 401) return location.reload();
    if (!res.ok) return setNote("Couldn’t load. Check the database connection and refresh.");
    const data = await res.json();
    setItems(data.items); setSettings(data.settings); setNotices(data.notices); setLog(data.log); setNote("");
  }, []);
  useEffect(() => { void load(); }, [load]);

  const send = async (body: object, done = "Saved") => {
    const res = await fetch("/api/moderators", { method: "POST", body: JSON.stringify(body) });
    if (!res.ok) { setNote((await res.json()).error); return false; }
    await load(); setNote(done); return true;
  };
  const patch = (ids: string[], p: object) => send({ action: "update", ids, patch: p });
  const remove = (ids: string[]) => {
    if (confirm(`Delete ${ids.length} post(s) for good? Hide keeps a copy.`)) {
      void send({ action: "delete", ids }, "Deleted"); setPicked([]);
    }
  };
  const inView = (i: FeedbackRecord, v: string) =>
    v === "Pending" ? !!i.pending && !i.hidden
    : v === "Inbox" ? !i.status && !i.hidden && !i.pending
    : v === "Open" ? i.status === "planned" || i.status === "progress"
    : v === "Pinned" ? !!i.pinned : v === "Hidden" ? !!i.hidden : true;
  const shown = items.filter((i) => inView(i, view) && `${i.title} ${i.body} ${i.author ?? ""}`.toLowerCase().includes(q.toLowerCase()));
  const ids = picked.filter((id) => shown.some((i) => i.id === id));

  return (
    <main className="shell">
      <nav className="side" aria-label="Moderator sections">
        {SECTIONS.map((x) => (
          <button key={x} aria-current={section === x ? "page" : undefined} onClick={() => { setSection(x); setPicked([]); }}>{x}{x === "Feedback" && items.some((i) => inView(i, "Pending")) && <em>{items.filter((i) => inView(i, "Pending")).length}</em>}</button>
        ))}
      </nav>
      <div className="adm">
      <div className="adm-row">
        <h1>{section === "Announce" ? "Announcements" : section === "Rules" ? "Board rules" : section}</h1>
        <Menu login={login} refresh={() => void load()} />
      </div>
      <p role="status">{note}</p>

      {section === "Overview" && (
        <>
          <div className="stats">
            {([["Waiting for approval", items.filter((i) => inView(i, "Pending")).length, "Pending"],
              ["Needs triage", items.filter((i) => inView(i, "Inbox")).length, "Inbox"],
              ["Planned or in work", items.filter((i) => inView(i, "Open")).length, "Open"],
              ["Fixed", items.filter((i) => i.status === "done").length, "All"],
              ["Hidden", items.filter((i) => i.hidden).length, "Hidden"]] as const).map(([label, n, v]) => (
              <button key={label} className="glass" onClick={() => { setSection("Feedback"); setView(v); }}><strong>{n}</strong>{label}</button>
            ))}
          </div>
          <section className="glass adm-card">
            <h2>Most liked, still open</h2>
            {items.filter((i) => !i.hidden && i.status !== "done" && i.status !== "declined").sort((x, y) => y.likes - x.likes).slice(0, 5)
              .map((i) => <div key={i.id} className="adm-row"><span>{i.title}</span><small>{i.likes} likes</small></div>)}
          </section>
          <section className="glass adm-card">
            <h2>Recent activity</h2>
            {!log.length && <small>Changes by moderators show up here.</small>}
            {log.map((l) => <small key={l.at}><b>{l.who}</b> {l.what}, {new Date(l.at).toLocaleString()}</small>)}
          </section>
        </>
      )}

      {section === "Announce" && <Announcements items={notices} send={send} />}

      {section === "Rules" && settings && (
        <section className="glass adm-card">
          <label className="adm-row">
            <input type="checkbox" checked={settings.feedback_open === "1"}
              onChange={(e) => setSettings({ ...settings, feedback_open: e.target.checked ? "1" : "0" })} />
            Accept new feedback
          </label>
          {([["require_approval", "Approve every new post before it shows"], ["hold_shots", "Always review posts that have screenshots"]] as const).map(([key, label]) => (
            <label key={key} className="adm-row">
              <input type="checkbox" checked={settings[key] === "1"} onChange={(e) => setSettings({ ...settings, [key]: e.target.checked ? "1" : "0" })} />
              {label}
            </label>
          ))}
          <label>Words to mask in new posts
            <textarea rows={5} placeholder="Separate words with commas" value={settings.blocked_words}
              onChange={(e) => setSettings({ ...settings, blocked_words: e.target.value })} />
          </label>
          <button className="primary" onClick={() => send({ action: "settings", settings }, "Rules saved")}>Save rules</button>
        </section>
      )}

      {section === "Feedback" && (
        <>
          <div className="adm-row">
            {VIEWS.map((v) => (
              <button key={v} aria-pressed={view === v} onClick={() => { setView(v); setPicked([]); }}>{v} {items.filter((i) => inView(i, v)).length}</button>
            ))}
          </div>
          <input type="search" placeholder="Search title, details or author" value={q} onChange={(e) => setQ(e.target.value)} />
          {view === "Pending" && shown.length > 0 && (
            <button className="primary" onClick={() => confirm(`Publish ${shown.length} post(s)? Check their screenshots first.`) && patch(shown.map((i) => i.id), { approved: true })}>
              Approve all {shown.length}
            </button>
          )}
          {ids.length > 0 && (
            <div className="adm-row">
              <b>{ids.length} selected</b>
              <StatusSelect onPick={(status) => patch(ids, { status })} />
              {view === "Pending" && <button onClick={() => patch(ids, { approved: true })}>Approve</button>}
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
              <Shots id={i.id} shots={i.shots} onRemove={(n) => confirm("Remove this screenshot for good?") && send({ action: "unshot", ids: [i.id], n }, "Screenshot removed")} />
              <div className="adm-row">
                {i.pending && <button className="primary" onClick={() => patch([i.id], { approved: true })}>Approve</button>}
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
      </div>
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
