import { CATEGORIES } from "@/lib/feedback";

export const PLACES = [
  { id: "home", label: "Home page" }, { id: "feedback", label: "Whole feedback board" }, { id: "app", label: "Android app" },
  ...CATEGORIES.map((c) => ({ id: `cat:${c.id}`, label: `${c.label} category` })),
];
export type Notice = { id: string; message: string; link: string; places: string[]; pinned: boolean; active: boolean };

export const toNotice = (r: Record<string, unknown>): Notice => ({
  id: String(r.id), message: String(r.message), link: String(r.link ?? ""),
  places: String(r.places).split(","), pinned: r.pinned === true, active: r.active === true,
});
