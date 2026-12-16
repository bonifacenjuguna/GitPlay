"use client";
import { useEffect, useState } from "react";

export async function adminGet<T>(qs: string): Promise<T> {
  const res = await fetch(`/api/admin?${qs}`, { cache: "no-store" });
  if (res.status === 401) {
    location.reload(); // the session ended: show the sign-in again
    throw new Error("unauthorized");
  }
  if (!res.ok) throw new Error("unavailable");
  return res.json();
}

const MESSAGES: Record<string, string> = {
  confirm_username: "Type the username exactly to confirm.",
  not_found: "That account no longer exists.",
  unavailable: "The database did not answer. Try again.",
};

export async function adminPost(body: object): Promise<{ ok: boolean; error?: string; data?: Record<string, unknown> }> {
  const res = await fetch("/api/admin", { method: "POST", body: JSON.stringify(body) });
  if (res.status === 401) {
    location.reload();
    return { ok: false, error: "Signed out." };
  }
  const data = await res.json().catch(() => ({}));
  return res.ok ? { ok: true, data } : { ok: false, error: MESSAGES[data.error] ?? "Something went wrong." };
}

/** Loads one dashboard view and reloads it when `qs` changes or `reload()` is called. Old data stays on screen while the new arrives. */
export function useAdminView<T>(qs: string) {
  const [data, setData] = useState<T | null>(null);
  const [error, setError] = useState("");
  const [tick, setTick] = useState(0);
  useEffect(() => {
    let live = true;
    setError("");
    adminGet<T>(qs)
      .then((d) => live && setData(d))
      .catch((e: Error) => live && e.message !== "unauthorized" && setError("Couldn’t load. Check the database connection and try again."));
    return () => { live = false; };
  }, [qs, tick]);
  return { data, error, loading: data === null && !error, reload: () => setTick((n) => n + 1) };
}
