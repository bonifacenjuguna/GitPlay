"use client";
import { useRef, useState } from "react";
import { PLACES, type Notice } from "@/lib/notices";

const BLANK: Notice = { id: "", message: "", link: "", places: ["feedback"], pinned: false, active: true };
const names = (n: Notice) => PLACES.filter((p) => n.places.includes(p.id)).map((p) => p.label).join(", ");

export default function Announcements({ items, send }: { items: Notice[]; send: (body: object, done?: string) => Promise<unknown> }) {
  const [draft, setDraft] = useState(BLANK);
  const [error, setError] = useState(false);
  const sheet = useRef<HTMLDialogElement>(null);
  const open = (n: Notice) => { setDraft(n); setError(false); sheet.current?.showModal(); };
  const save = (notice: Notice, done: string) => send({ action: "notice", notice }, done);
  const flip = (p: string) =>
    setDraft({ ...draft, places: draft.places.includes(p) ? draft.places.filter((x) => x !== p) : [...draft.places, p] });
  const publish = async () => {
    if (await save(draft, draft.id ? "Updated" : "Published")) sheet.current?.close();
    else setError(true);
  };

  return (
    <>
      <button className="primary" onClick={() => open(BLANK)}>New announcement</button>
      {!items.length && <p className="empty">Nothing announced yet. Tell testers what’s new or what you’re fixing.</p>}
      {items.map((n) => (
        <article key={n.id} className="glass adm-card" data-off={!n.active}>
          <small>{n.active ? "Live" : "Paused"}{n.pinned && ", pinned"} in {names(n)}</small>
          <p>{n.message}</p>
          <div className="adm-row">
            <button onClick={() => open(n)}>Edit</button>
            <button onClick={() => save({ ...n, pinned: !n.pinned }, "Saved")}>{n.pinned ? "Unpin" : "Pin"}</button>
            <button onClick={() => save({ ...n, active: !n.active }, "Saved")}>{n.active ? "Pause" : "Resume"}</button>
            <button className="danger" onClick={() => confirm("Delete this announcement?") && send({ action: "notice", notice: n, remove: true }, "Deleted")}>Delete</button>
          </div>
        </article>
      ))}

      <dialog ref={sheet} className="sheet" aria-label="Announcement">
        <div className="adm">
          <h2>{draft.id ? "Edit announcement" : "New announcement"}</h2>
          <label>Message
            <textarea rows={7} maxLength={500} value={draft.message} placeholder="What should testers know?"
              onChange={(e) => setDraft({ ...draft, message: e.target.value })} />
            <small>{draft.message.length}/500</small>
          </label>
          <label>Link (optional)<input value={draft.link} placeholder="https://" onChange={(e) => setDraft({ ...draft, link: e.target.value })} /></label>
          <span>Where on the board</span>
          <div className="adm-row">
            {PLACES.map((p) => <button key={p.id} aria-pressed={draft.places.includes(p.id)} onClick={() => flip(p.id)}>{p.label}</button>)}
          </div>
          <label className="adm-row"><input type="checkbox" checked={draft.pinned} onChange={(e) => setDraft({ ...draft, pinned: e.target.checked })} />Pin to the top</label>
          {draft.message && <aside className="glass notice" data-pinned={draft.pinned}>{draft.pinned && <b>Pinned</b>}<p>{draft.message}</p></aside>}
          {error && <p role="alert" className="danger">Not published. Add a message, pick a place, and start any link with https://</p>}
          <div className="sheet-actions">
            <button onClick={() => sheet.current?.close()}>Cancel</button>
            <button className="primary" onClick={publish}>{draft.id ? "Update" : "Publish"}</button>
          </div>
        </div>
      </dialog>
    </>
  );
}
