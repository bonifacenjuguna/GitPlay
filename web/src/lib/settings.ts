import { query } from "@/lib/store";

export const DEFAULTS = {
  feedback_open: "1",
  require_approval: "0",
  hold_shots: "1",
  blocked_words: "",
};
export type Settings = typeof DEFAULTS;

/** Falls back to the defaults so the public site still renders without a database. */
export async function getSettings(): Promise<Settings> {
  const out = { ...DEFAULTS };
  try {
    for (const r of await query(`SELECT key, value FROM settings`)) {
      if (String(r.key) in out) out[r.key as keyof Settings] = String(r.value);
    }
  } catch {}
  return out;
}

export function maskWords(text: string, list: string): string {
  const words = list.split(/[,\n]/).map((w) => w.trim().replace(/[.*+?^${}()|[\]\\]/g, "\\$&")).filter(Boolean);
  if (!words.length) return text;
  return text.replace(new RegExp(`(?<![\\p{L}\\p{N}])(${words.join("|")})(?![\\p{L}\\p{N}])`, "giu"), "•••");
}
