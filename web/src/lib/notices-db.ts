import { toNotice, type Notice } from "@/lib/notices";
import { query } from "@/lib/store";

export async function allNotices(): Promise<Notice[]> {
  return (await query(`SELECT * FROM announcements ORDER BY pinned DESC, id DESC LIMIT 100`)).map(toNotice).filter((n) => n.places.some((p) => p === "feedback" || p.startsWith("cat:")));
}
/** Live announcements only. Never breaks a public page. */
export const liveNotices = () => allNotices().then((l) => l.filter((n) => n.active)).catch(() => [] as Notice[]);
