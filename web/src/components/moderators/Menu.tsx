"use client";
import { useRef, useState } from "react";

/** Account actions live behind three dots, and signing out always asks first. */
export default function Menu({ login, refresh, endpoint = "/api/moderators", extra }: { login: string; refresh: () => void; endpoint?: string; extra?: React.ReactNode }) {
  const [open, setOpen] = useState(false);
  const ask = useRef<HTMLDialogElement>(null);
  const signOut = () => fetch(endpoint, { method: "DELETE" }).then(() => location.reload());
  return (
    <div className="menu" onKeyDown={(e) => e.key === "Escape" && setOpen(false)}
      onBlur={(e) => !e.currentTarget.contains(e.relatedTarget) && setOpen(false)}>
      <button className="dots" aria-label="More options" aria-expanded={open} onClick={(e) => { e.currentTarget.focus(); setOpen(!open); }}>⋯</button>
      {open && (
        <div className="menu-list">
          <small>Signed in as {login}</small>
          <button onClick={() => { setOpen(false); refresh(); }}>Refresh</button>
          {extra ?? <a href="/feedback" target="_blank" rel="noreferrer">Open the public board</a>}
          <button className="danger" onClick={() => { setOpen(false); ask.current?.showModal(); }}>Sign out</button>
        </div>
      )}
      <dialog ref={ask} className="sheet small" aria-label="Sign out">
        <div className="adm">
          <h2>Sign out?</h2>
          <p>You’ll need GitHub to get back in.</p>
          <div className="sheet-actions">
            <button onClick={() => ask.current?.close()}>Stay</button>
            <button className="primary" onClick={signOut}>Sign out</button>
          </div>
        </div>
      </dialog>
    </div>
  );
}
