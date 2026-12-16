"use client";
import { useRef, useState } from "react";
import { daysUntilPurge, type Account } from "@/lib/accounts";

type Props =
  | { state: "signed-out"; configured: boolean }
  | { state: "error" }
  | { state: "signed-in"; login: string; account: Account | null };

const fmt = (iso: string) => new Date(iso).toISOString().slice(0, 10);

/** Sign in with GitHub, see what is stored, confirm, and it is gone. Only the real owner of the account gets past the sign-in. */
export default function DeleteFlow(props: Props) {
  const ask = useRef<HTMLDialogElement>(null);
  const [posts, setPosts] = useState(props.state === "signed-in" && !props.account);
  const [busy, setBusy] = useState(false);
  const [done, setDone] = useState<{ account: boolean; posts: number } | null>(null);
  const [problem, setProblem] = useState("");

  if (props.state === "error") return <section className="del"><h2>Data deletion is unavailable</h2><p>We could not reach our database. Please try again in a few minutes, or email us.</p></section>;

  if (props.state === "signed-out") {
    return (
      <section className="del">
        <h2>Delete your data</h2>
        <p>Sign in with GitHub so we know the account is yours. We read your numeric ID and nothing else, then the sign-in is revoked. You then see exactly what is stored and can delete it with one tap.</p>
        {props.configured
          ? <a className="cta" href="/api/auth/delete">Sign in with GitHub</a>
          : <p><b>This sign-in is not set up yet.</b> Email us instead and we will delete your data by hand.</p>}
      </section>
    );
  }

  const { login, account } = props;

  if (done) {
    return (
      <section className="del" role="status">
        <h2>Your data is deleted</h2>
        <p>{done.account ? "Your GitPlay account record is gone." : "There was no account record to remove."}
          {posts ? ` ${done.posts} feedback post${done.posts === 1 ? "" : "s"} removed.` : ""}</p>
        <p>You can sign in to the app again any time. That creates a new, empty record.</p>
      </section>
    );
  }

  const nothing = !account && !posts;
  const remove = async () => {
    setBusy(true); setProblem("");
    try {
      const res = await fetch("/api/delete-data", { method: "POST", body: JSON.stringify({ feedback: posts }) });
      if (res.status === 401) return location.reload(); // the 10 minutes ran out
      if (!res.ok) throw new Error();
      setDone(await res.json());
    } catch {
      setProblem("Something went wrong and nothing was deleted. Please try again.");
    } finally {
      setBusy(false);
      ask.current?.close();
    }
  };
  const notMe = () => fetch("/api/delete-data", { method: "DELETE" }).then(() => location.reload());

  return (
    <section className="del">
      <div className="del-who">
        {account?.avatarUrl && /* eslint-disable-next-line @next/next/no-img-element */ <img src={account.avatarUrl} alt="" width={44} height={44} />}
        <div><h2>Signed in as {login}</h2><button className="fb-link" onClick={notMe}>Not you? Cancel</button></div>
      </div>

      {account ? (
        <>
          <p>This is everything GitPlay stores about this account:</p>
          <dl className="del-list">
            <dt>GitHub ID</dt><dd>{account.githubId}</dd>
            <dt>Username</dt><dd>{account.username}</dd>
            <dt>Email</dt><dd>{account.email ?? "none stored"}</dd>
            <dt>Permissions granted</dt><dd>{account.scopes.length ? account.scopes.join(", ") : "none listed"}</dd>
            <dt>First sign-in</dt><dd>{fmt(account.firstSignIn)}</dd>
            <dt>Last sign-in</dt><dd>{fmt(account.lastSignIn)}</dd>
          </dl>
          {account.deletionRequestedAt && (
            <p>Deletion was already scheduled for this account and would happen in {daysUntilPurge(account.deletionRequestedAt)} day(s). Deleting now removes it immediately.</p>
          )}
        </>
      ) : (
        <p>We have no account record for this GitHub account, so there is nothing stored besides any feedback posts below.</p>
      )}

      <label className="del-check">
        <input type="checkbox" checked={posts} onChange={(e) => setPosts(e.target.checked)} />
        <span>Also delete my feedback posts <small>(posts that name {login} as the author, with their screenshots and likes)</small></span>
      </label>

      {problem && <p role="alert" className="del-bad">{problem}</p>}
      <button className="del-go" disabled={nothing || busy} onClick={() => ask.current?.showModal()}>
        {account ? "Delete my data" : "Delete my feedback posts"}
      </button>

      <dialog ref={ask} className="sheet small" aria-label="Confirm deletion">
        <div className="adm">
          <h2>Delete for good?</h2>
          <p>{account ? "Your account record" : "Your feedback posts"}{account && posts ? " and feedback posts" : ""} will be removed right away. This cannot be undone.</p>
          <div className="sheet-actions">
            <button onClick={() => ask.current?.close()}>Keep</button>
            <button className="danger" disabled={busy} onClick={remove}>{busy ? "Deleting…" : "Delete"}</button>
          </div>
        </div>
      </dialog>
    </section>
  );
}
