/**
 * Reads required environment variables. Returns null when any is missing so callers
 * can respond with a generic 500 without leaking configuration details.
 */
export function readEnv<K extends string>(names: readonly K[]): Record<K, string> | null {
  const out = {} as Record<K, string>;
  const missing: string[] = [];
  for (const name of names) {
    const value = process.env[name]?.trim();
    if (!value) missing.push(name);
    else out[name] = value;
  }
  if (missing.length > 0) {
    // Variable names only; never values.
    console.error(`[config] missing environment variables: ${missing.join(", ")}`);
    return null;
  }
  return out;
}
