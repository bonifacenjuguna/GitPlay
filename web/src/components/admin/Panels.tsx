"use client";
import { useState } from "react";
import { PURGE_DAYS, ago, daysUntilPurge, pct, purgeDate, type Account, type Cohort } from "@/lib/accounts";
import { adminPost, useAdminView } from "@/components/admin/api";
import { Row } from "@/components/admin/Users";
import UserSheet from "@/components/admin/UserSheet";

const weekLabel = (iso: string) => new Date(`${iso}T00:00:00Z`).toLocaleDateString(undefined, { month: "short", day: "numeric", timeZone: "UTC" });

/** Weekly sign-up cohorts: how many came back, and how many are still around. */
export function Retention() {
  const { data, error, loading } = useAdminView<{ cohorts: Cohort[] }>("view=retention");
  if (error) return <p role="alert">{error}</p>;
  if (loading || !data) return <p>Loading…</p>;
  if (!data.cohorts.length) return <p className="empty">No cohorts yet. They fill in as people sign in.</p>;
  const cell = (n: number, size: number) => (
    <td><b>{pct(n, size)}%</b><div className="meter"><i style={{ width: `${pct(n, size)}%` }} /></div></td>
  );
  return (
    <>
      <table className="tbl">
        <thead><tr><th>Joined week of</th><th>New</th><th>Came back</th><th>Active 7 d</th><th>Active 30 d</th></tr></thead>
        <tbody>
          {data.cohorts.map((c) => (
            <tr key={c.week}><td>{weekLabel(c.week)}</td><td>{c.size}</td>{cell(c.returned, c.size)}{cell(c.active7d, c.size)}{cell(c.active30d, c.size)}</tr>
          ))}
        </tbody>
      </table>
      <small>“Came back” means signed in again at least a day after the first time. A sign-in lasts until the person signs out, so staying signed in on the phone does not count: read these as sign-in activity, not app usage.</small>
    </>
  );
}

/** Scheduled deletions, with when each one happens, plus the daily purge. */
export function Deletions({ note, onChanged }: { note: string; onChanged: (m: string) => void }) {
  const { data, error, loading, reload } = useAdminView<{ queue: Account[]; purge: { at: string; removed: number } | null }>("view=deletions");
  const [open, setOpen] = useState<Account | null>(null);
  const [busy, setBusy] = useState(false);
  if (error) return <p role="alert">{error}</p>;
  if (loading || !data) return <p>Loading…</p>;
  const due = data.queue.filter((a) => a.deletionRequestedAt && daysUntilPurge(a.deletionRequestedAt) === 0).length;
  const purge = async () => {
    if (!confirm(`Delete the ${due} account(s) that are ${PURGE_DAYS} days past their schedule now?`)) return;
    setBusy(true);
    const r = await adminPost({ action: "purge" });
    setBusy(false);
    if (r.ok) { reload(); onChanged(`Purge done: ${r.data?.removed ?? 0} removed`); }
  };
  return (
    <>
      {note && <p role="status">{note}</p>}
      <section className="adm-sec">
        <h2>Daily purge</h2>
        <p>Runs every day at 03:00 UTC and deletes accounts whose deletion was scheduled {PURGE_DAYS} or more days ago.
          {" "}{data.purge ? `Last run ${ago(data.purge.at)}, ${data.purge.removed} removed.` : "It has not run yet."}</p>
        <div className="adm-row"><button disabled={busy || due === 0} onClick={purge}>Run purge now{due ? ` (${due} due)` : ""}</button></div>
      </section>
      <section className="adm-sec">
        <h2>Scheduled</h2>
        {!data.queue.length && <p className="empty">No deletions are scheduled. People can also delete their own data at /delete-data.</p>}
        {data.queue.map((a) => (
          <div key={a.githubId}>
            <Row a={a} onOpen={setOpen} />
            <small>Removed {purgeDate(a.deletionRequestedAt!).toISOString().slice(0, 10)}, in {daysUntilPurge(a.deletionRequestedAt!)} day(s)</small>
          </div>
        ))}
      </section>
      <UserSheet account={open} onClose={() => setOpen(null)} onChanged={(m) => { setOpen(null); reload(); onChanged(m); }} />
    </>
  );
}

export function Activity() {
  const { data, error, loading } = useAdminView<{ log: { who: string; what: string; at: string; source: string }[] }>("view=activity");
  if (error) return <p role="alert">{error}</p>;
  if (loading || !data) return <p>Loading…</p>;
  if (!data.log.length) return <p className="empty">Admin and moderator actions show up here. Admin entries are kept for 90 days.</p>;
  return (
    <div>
      {data.log.map((l, i) => (
        <div key={`${l.at}${i}`} className="urow static">
          <span className="urow-main"><span><b>{l.who}</b> {l.what}</span><small>{new Date(l.at).toLocaleString()}</small></span>
          <span className="tag">{l.source}</span>
        </div>
      ))}
    </div>
  );
}

type Sys = {
  checks: { label: string; ok: boolean; fix: string }[]; dbMs: number;
  counts: { accounts: number; posts: number; waiting: number; notices: number };
  purge: { at: string; removed: number } | null; deploy: { env: string; commit: string | null };
};

/** Is everything switched on? Names of missing settings only; values never reach the browser. */
export function System() {
  const { data, error, loading } = useAdminView<Sys>("view=system");
  if (error) return <p role="alert">{error}</p>;
  if (loading || !data) return <p>Loading…</p>;
  const stale = !data.purge || Date.now() - new Date(data.purge.at).getTime() > 36 * 3600_000;
  return (
    <>
      <section className="adm-sec">
        <h2>Setup</h2>
        {data.checks.map((c) => (
          <div key={c.label} className="check">
            <i data-ok={c.ok} aria-hidden="true" />
            <span><b>{c.label}</b>{!c.ok && <small>Set {c.fix} on Vercel, then redeploy.</small>}</span>
            <small>{c.ok ? "Ready" : "Missing"}</small>
          </div>
        ))}
      </section>
      <section className="adm-sec">
        <h2>Right now</h2>
        <div className="kpis">
          <div className="kpi"><strong>{data.dbMs} ms</strong><small>Database reply</small></div>
          <div className="kpi"><strong>{data.counts.accounts}</strong><small>Accounts stored</small></div>
          <div className="kpi"><strong>{data.counts.waiting}</strong><small>Posts waiting for approval</small></div>
          <div className="kpi"><strong>{data.counts.posts}</strong><small>Feedback posts</small></div>
        </div>
        <small>Purge job: {data.purge ? `last ran ${ago(data.purge.at)}` : "never ran"}{stale ? ". It should run daily; check CRON_SECRET and the Vercel cron tab." : "."}
          {" "}Deployment: {data.deploy.env}{data.deploy.commit ? `, ${data.deploy.commit}` : ""}.</small>
      </section>
    </>
  );
}
