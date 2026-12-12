"use client";
import { useState } from "react";
import { PLACES, type Notice } from "@/lib/notices";

const BLANK: Notice = { id: "", message: "", link: "", places: ["home"], pinned: false, active: true };

export default function Announcements({ items, send }: { items: Notice[]; send: (body: object, done?: string) => Promise<unknown> }) {
  const [draft, setDraft] = useState(BLANK);
  const save = (notice: Notice, done: string) => send({ action: "notice", notice }, done);
  const flip = (p: string) =>
    setDraft({ ...draft, places: draft.places.includes(p) ? draft.places.filter((x) => x !== p) : [...draft.places, p] });
  return (
    <div className="adm-split">
      <section className="glass adm-card">
        <h2>{draft.id ? "Edit announcement" : "New announcement"}</h2>
        <label>Message<textarea rows={4} maxLength={500} value={draft.message} onChange={(e) => setDraft({ ...draft, message: e.target.value })} /></label>
        <label>Link (optional)<input value={draft.link} placeholder="https://" onChange={(e) => setDraft({ ...draft, link: e.target.value })} /></label>
        <span>Show in</span>
        <div className="adm-row">
          {PLACES.map((p) => <button key={p.id} aria-pressed={draft.places.includes(p.id)} onClick={() => flip(p.id)}>{p.label}</button>)}
        </div>
        <label className="adm-row"><input type="checkbox" checked={draft.pinned} onChange={(e) => setDraft({ ...draft, pinned: e.target.checked })} />Pin to the top</label>
        <div className="adm-row">
          <button onClick={() => save(draft, draft.id ? "Updated" : "Published").then((ok) => ok && setDraft(BLANK))}>{draft.id ? "Update" : "Publish"}</button>
          {draft.id && <button onClick={() => setDraft(BLANK)}>Cancel</button>}
        </div>
      </section>
      <div className="adm">
        {!items.length && <p>No announcements yet. Publish your first one.</p>}
        {items.map((n) => (
          <article key={n.id} className="glass adm-card">
            <p>{n.message}</p>
            <small>{n.active ? "Live" : "Paused"}{n.pinned && ", pinned"}, in {PLACES.filter((p) => n.places.includes(p.id)).map((p) => p.label).join(", ")}</small>
            <div className="adm-row">
              <button onClick={() => setDraft(n)}>Edit</button>
              <button onClick={() => save({ ...n, pinned: !n.pinned }, "Saved")}>{n.pinned ? "Unpin" : "Pin"}</button>
              <button onClick={() => save({ ...n, active: !n.active }, "Saved")}>{n.active ? "Pause" : "Resume"}</button>
              <button className="danger" onClick={() => confirm("Delete this announcement?") && send({ action: "notice", notice: n, remove: true }, "Deleted")}>Delete</button>
            </div>
          </article>
        ))}
      </div>
    </div>
  );
}
