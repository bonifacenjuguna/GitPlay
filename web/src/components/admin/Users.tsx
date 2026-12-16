"use client";
import { useEffect, useState } from "react";
import { SEGMENTS, SORTS, ago, missingScopes, type Account, type SegmentId, type SortId } from "@/lib/accounts";
import { useAdminView } from "@/components/admin/api";
import UserSheet from "@/components/admin/UserSheet";

type Data = { rows: Account[]; total: number; page: number; pageSize: number };

export function Row({ a, onOpen }: { a: Account; onOpen: (a: Account) => void }) {
  const short = missingScopes(a.scopes).length > 0;
  return (
    <button className="urow" onClick={() => onOpen(a)}>
      {a.avatarUrl
        ? /* eslint-disable-next-line @next/next/no-img-element */ <img className="ava-s" src={a.avatarUrl} alt="" width={36} height={36} loading="lazy" referrerPolicy="no-referrer" />
        : <span className="ava-s" aria-hidden="true" />}
      <span className="urow-main"><b>{a.username}</b><small>{a.email ?? "no email"}</small></span>
      <span className="urow-end">
        {a.deletionRequestedAt && <span className="tag warn">deleting</span>}
        {short && <span className="tag">needs approval</span>}
        <small>{ago(a.lastSignIn)}</small>
      </span>
    </button>
  );
}

export default function Users({ segment, setSegment, note, onChanged }: { segment: SegmentId; setSegment: (s: SegmentId) => void; note: string; onChanged: (m: string) => void }) {
  const [q, setQ] = useState("");
  const [typed, setTyped] = useState("");
  const [sort, setSort] = useState<SortId>("seen");
  const [page, setPage] = useState(0);
  const [open, setOpen] = useState<Account | null>(null);

  useEffect(() => { // search as you type, without a request per key
    const t = setTimeout(() => { setQ(typed); setPage(0); }, 300);
    return () => clearTimeout(t);
  }, [typed]);

  const { data, error, loading, reload } = useAdminView<Data>(`view=users&q=${encodeURIComponent(q)}&segment=${segment}&sort=${sort}&page=${page}`);
  const first = data ? data.page * data.pageSize + 1 : 0;
  const last = data ? Math.min(first + data.rows.length - 1, data.total) : 0;

  return (
    <>
      {note && <p role="status">{note}</p>}
      <input type="search" placeholder="Search username, email or GitHub ID" value={typed} onChange={(e) => setTyped(e.target.value)} aria-label="Search accounts" />
      <div className="chips">
        {SEGMENTS.map((s) => <button key={s.id} aria-pressed={segment === s.id} onClick={() => { setSegment(s.id); setPage(0); }}>{s.label}</button>)}
      </div>
      <div className="adm-row">
        <small>{data ? (data.total ? `${first}–${last} of ${data.total}` : "No accounts") : ""}</small>
        <label className="adm-row" style={{ marginLeft: "auto" }}><small>Sort</small>
          <select value={sort} onChange={(e) => { setSort(e.target.value as SortId); setPage(0); }}>
            {SORTS.map((s) => <option key={s.id} value={s.id}>{s.label}</option>)}
          </select>
        </label>
      </div>

      {error && <p role="alert">{error}</p>}
      {loading && <p>Loading…</p>}
      <div aria-busy={loading}>
        {data?.rows.map((a) => <Row key={a.githubId} a={a} onOpen={setOpen} />)}
        {data && !data.rows.length && <p className="empty">{q || segment !== "all" ? "Nothing matches." : "Nobody has signed in yet. Accounts appear here the first time someone signs in to the app."}</p>}
      </div>

      {data && data.total > data.pageSize && (
        <div className="sheet-actions">
          <button disabled={page === 0} onClick={() => setPage(page - 1)}>Previous</button>
          <button disabled={last >= data.total} onClick={() => setPage(page + 1)}>Next</button>
        </div>
      )}

      <UserSheet account={open} onClose={() => setOpen(null)} onChanged={(m) => { setOpen(null); reload(); onChanged(m); }} />
    </>
  );
}
