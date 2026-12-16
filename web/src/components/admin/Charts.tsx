import type { DayPoint } from "@/lib/accounts";

/** 30 days as bars: new accounts (solid) over the day each account was last seen (soft). Plain SVG, no library. */
export function DailyChart({ points }: { points: DayPoint[] }) {
  const W = 600, H = 140, PAD = 18;
  const max = Math.max(1, ...points.flatMap((p) => [p.created, p.seen]));
  const step = W / points.length;
  const h = (n: number) => (n / max) * (H - PAD);
  const sum = (k: "created" | "seen") => points.reduce((a, p) => a + p[k], 0);
  return (
    <figure className="chart">
      <svg viewBox={`0 0 ${W} ${H + 16}`} role="img" aria-label={`Last ${points.length} days: ${sum("created")} new accounts, ${sum("seen")} accounts last seen`} preserveAspectRatio="none">
        <line x1="0" x2={W} y1={H} y2={H} stroke="var(--rim)" />
        <text x="0" y="10" className="chart-t">{max}</text>
        {points.map((p, i) => (
          <g key={p.day}>
            <title>{`${p.day}: ${p.created} new, ${p.seen} last seen`}</title>
            <rect x={i * step + 2} y={H - h(p.seen)} width={Math.max(1, step - 4)} height={h(p.seen)} fill="var(--ink)" opacity=".16" />
            <rect x={i * step + step * 0.25} y={H - h(p.created)} width={Math.max(1, step * 0.5)} height={h(p.created)} fill="var(--blue)" />
          </g>
        ))}
        <text x="0" y={H + 13} className="chart-t">{points[0]?.day.slice(5)}</text>
        <text x={W} y={H + 13} className="chart-t" textAnchor="end">{points.at(-1)?.day.slice(5)}</text>
      </svg>
      <figcaption>
        <span><i style={{ background: "var(--blue)" }} /> New accounts</span>
        <span><i style={{ background: "var(--ink)", opacity: 0.25 }} /> Last seen</span>
      </figcaption>
    </figure>
  );
}

/** A thin horizontal meter with a label and a value on one line. */
export function Meter({ label, value, of, note }: { label: string; value: number; of: number; note?: string }) {
  const width = of ? Math.round((value / of) * 100) : 0;
  return (
    <div className="meter-row">
      <div className="adm-row"><span>{label}</span><small style={{ marginLeft: "auto" }}>{note ?? `${value} of ${of}`}</small></div>
      <div className="meter" role="img" aria-label={`${label}: ${width}%`}><i style={{ width: `${width}%` }} /></div>
    </div>
  );
}
