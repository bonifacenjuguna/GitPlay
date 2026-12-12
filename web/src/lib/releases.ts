// Release history comes from web/releases/app.md and web.md. Update those files, never this one.
export type Release = { version: string; date?: string; notes: string[] };

const HEADING = /^## (v\d+\.\d+\.\d+(?:-(?:alpha|beta|rc)\.\d+)?)(?: — (\d{4}-\d{2}-\d{2}))?$/;

export function parseReleases(markdown: string): Release[] {
  const out: Release[] = [];
  for (const line of markdown.split(/\r?\n/)) {
    if (line.startsWith("## ")) {
      const m = HEADING.exec(line);
      if (!m) throw new Error(`Bad release heading: ${line}`);
      out.push({ version: m[1], date: m[2], notes: [] });
    } else if (line.startsWith("- ")) out.at(-1)?.notes.push(line.slice(2));
  }
  return out;
}

/** Sortable number: alpha < beta < rc < stable. */
export function rank(version: string): number {
  const [core, pre] = version.slice(1).split("-");
  const [major, minor, patch] = core.split(".").map(Number);
  const [stage, n] = pre?.split(".") ?? [];
  const s = pre ? { alpha: 0, beta: 30, rc: 60 }[stage as "alpha" | "beta" | "rc"] + Number(n) : 99;
  return major * 1_000_000 + minor * 10_000 + patch * 100 + s;
}

const MONTHS = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"];

/** "2026-12-13" → "13 Dec 2026". Pure string maths, so server and browser always agree. */
export function formatDate(iso: string): string {
  const [y, m, d] = iso.split("-").map(Number);
  return `${d} ${MONTHS[m - 1]} ${y}`;
}

export type Stage = "Stable" | "Release candidate" | "Beta" | "Alpha";

export function stage(version: string): Stage {
  if (version.includes("-rc.")) return "Release candidate";
  if (version.includes("-beta.")) return "Beta";
  if (version.includes("-alpha.")) return "Alpha";
  return "Stable";
}
