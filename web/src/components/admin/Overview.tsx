"use client";
import { EXPECTED_SCOPES, pct, type DayPoint, type Overview as Stats, type ScopeRow, type SegmentId } from "@/lib/accounts";
import { DailyChart, Meter } from "@/components/admin/Charts";
import { useAdminView } from "@/components/admin/api";

type Data = { overview: Stats; series: DayPoint[]; scopes: ScopeRow[] };

export default function Overview({ open, note }: { open: (segment: SegmentId) => void; note: string }) {
  const { data, error, loading } = useAdminView<Data>("view=overview");
  if (error) return <p role="alert">{error}</p>;
  if (loading || !data) return <p>Loading…</p>;
  const { overview: o, series, scopes } = data;
  const withList = o.total - o.noScopeList;
  const granted = Object.fromEntries(scopes.map((s) => [s.scope, s.granted]));

  const attention: [SegmentId, string, number][] = [
    ["limited", "signed in without every permission GitPlay asks for", o.limited],
    ["noemail", "have no email on file", o.noEmail],
    ["dormant", "have not signed in for 90 days or more", o.dormant],
    ["pending", "have a deletion scheduled", o.pending],
  ];

  return (
    <>
      {note && <p role="status">{note}</p>}
      <div className="kpis">
        <div className="kpi"><strong>{o.total}</strong><small>Accounts</small></div>
        <div className="kpi"><strong>{o.new7d}</strong><small>New in 7 days{o.new1d ? `, ${o.new1d} today` : ""}</small></div>
        <div className="kpi"><strong>{o.active7d}</strong><small>Signed in, 7 days ({pct(o.active7d, o.total)}%)</small></div>
        <div className="kpi"><strong>{o.active30d}</strong><small>Signed in, 30 days ({pct(o.active30d, o.total)}%)</small></div>
      </div>

      <section className="adm-sec">
        <h2>Last 30 days</h2>
        <DailyChart points={series} />
        <small>A sign-in is recorded when someone signs in to the app, not each time they open it, so this is sign-in activity rather than app usage. “Last seen” is the day of each account’s latest sign-in.</small>
      </section>

      <section className="adm-sec">
        <h2>Needs a look</h2>
        {attention.every(([, , n]) => !n) && <p className="empty">Nothing needs attention.</p>}
        {attention.filter(([, , n]) => n > 0).map(([seg, text, n]) => (
          <button key={seg} className="urow" onClick={() => open(seg)}>
            <b>{n}</b><span>{text}</span><small style={{ marginLeft: "auto" }}>View</small>
          </button>
        ))}
      </section>

      <section className="adm-sec">
        <h2>Permissions granted</h2>
        {withList === 0 ? <p className="empty">No permission lists yet.</p> : EXPECTED_SCOPES.map((s) => <Meter key={s} label={s} value={granted[s] ?? 0} of={withList} />)}
        {o.noScopeList > 0 && <small>{o.noScopeList} account(s) signed in with a GitHub App token, which has no permission list, so they are not counted above.</small>}
      </section>
    </>
  );
}
