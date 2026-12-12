import { json } from "@/lib/http";
import { liveNotices } from "@/lib/notices-db";

export const dynamic = "force-dynamic";

export async function GET(req: Request) {
  const place = new URL(req.url).searchParams.get("place") ?? "app";
  return json({ items: (await liveNotices()).filter((n) => n.places.includes(place)) });
}
