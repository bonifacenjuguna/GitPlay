"use client";
import { useEffect, useRef, useState } from "react";
import { PURGE_DAYS, ago, daysUntilPurge, missingScopes, purgeDate, type Account } from "@/lib/accounts";
import { adminPost } from "@/components/admin/api";

const day = (iso: string) => new Date(iso).toISOString().slice(0, 10);

/** One account: everything stored about it, and the few things an admin can do. Deleting asks for the username. */
export default function UserSheet({ account, onClose, onChanged }: { account: Account | null; onClose: () => void; onChanged: (message: string) => void }) {
  const ref = useRef<HTMLDialogElement>(null);
  const [confirm, setConfirm] = useState("");
  const [arming, setArming] = useState(false);
  const [error, setError] = useState("");
  const [copied, setCopied] = useState("");

  useEffect(() => {
    setConfirm(""); setArming(false); setError(""); setCopied("");
    if (account) ref.current?.showModal();
    else ref.current?.close();
  }, [account]);

  const run = async (body: object, done: string) => {
    const r = await adminPost(body);
    if (!r.ok) return setError(r.error ?? "Something went wrong.");
    onChanged(done);
  };
  const copy = async (label: string, text: string) => {
    try { await navigator.clipboard.writeText(text); setCopied(label); } catch { setCopied(""); }
  };

  const a = account;
  const missing = a ? missingScopes(a.scopes) : [];
  return (
    <dialog ref={ref} className="sheet" aria-label="Account" onClose={onClose}>
      {a && (
        <div className="adm">
          <div className="adm-row">
            {a.avatarUrl && /* eslint-disable-next-line @next/next/no-img-element */ <img className="ava-s" src={a.avatarUrl} alt="" width={48} height={48} referrerPolicy="no-referrer" />}
            <div><h2>{a.username}</h2><small>GitHub ID {a.githubId}</small></div>
          </div>

          <dl className="del-list">
            <dt>Email</dt><dd>{a.email ?? "none stored"}</dd>
            <dt>First sign-in</dt><dd>{day(a.firstSignIn)}</dd>
            <dt>Last sign-in</dt><dd>{day(a.lastSignIn)} ({ago(a.lastSignIn)})</dd>
            {a.deletionRequestedAt && <><dt>Deletion</dt><dd>scheduled {day(a.deletionRequestedAt)}, purged {day(purgeDate(a.deletionRequestedAt).toISOString())} (in {daysUntilPurge(a.deletionRequestedAt)} d)</dd></>}
          </dl>

          <div>
            <small>Permissions</small>
            <div className="chips">
              {a.scopes.length === 0 && <span className="tag">none listed (GitHub App)</span>}
              {a.scopes.map((s) => <span key={s} className="tag">{s}</span>)}
              {missing.map((s) => <span key={s} className="tag warn">missing {s}</span>)}
            </div>
          </div>

          <div className="adm-row">
            <a className="tag" href={`https://github.com/${a.username}`} target="_blank" rel="noreferrer">Open on GitHub</a>
            <button onClick={() => copy("id", a.githubId)}>{copied === "id" ? "Copied" : "Copy ID"}</button>
            {a.email && <button onClick={() => copy("email", a.email!)}>{copied === "email" ? "Copied" : "Copy email"}</button>}
            {a.email && <a className="tag" href={`mailto:${a.email}`}>Email</a>}
          </div>

          {error && <p role="alert" className="danger">{error}</p>}

          {!arming ? (
            <div className="sheet-actions">
              <button onClick={onClose}>Close</button>
              {a.deletionRequestedAt
                ? <button onClick={() => run({ action: "cancel", id: a.githubId }, "Deletion cancelled")}>Cancel deletion</button>
                : <button onClick={() => run({ action: "schedule", id: a.githubId }, `Deletion scheduled for ${a.username}`)}>Schedule deletion</button>}
              <button className="danger" style={{ gridColumn: "1 / -1" }} onClick={() => setArming(true)}>Delete now</button>
            </div>
          ) : (
            <div className="adm">
              <p>Deletes the record immediately. Scheduling instead removes it in {PURGE_DAYS} days. Type <b>{a.username}</b> to confirm.</p>
              <input value={confirm} onChange={(e) => setConfirm(e.target.value)} autoCapitalize="none" autoCorrect="off" spellCheck={false} aria-label="Type the username" />
              <div className="sheet-actions">
                <button onClick={() => setArming(false)}>Back</button>
                <button className="danger" disabled={confirm.trim().toLowerCase() !== a.username.toLowerCase()} onClick={() => run({ action: "delete", id: a.githubId, confirm }, `Deleted ${a.username}`)}>Delete now</button>
              </div>
            </div>
          )}
        </div>
      )}
    </dialog>
  );
}
