import type { Notice } from "@/lib/notices";

export default function Notices({ items }: { items: Notice[] }) {
  return items.map((n) => (
    <aside key={n.id} className="glass notice" data-pinned={n.pinned}>
      {n.pinned && <b>Pinned</b>}
      <p>{n.message}</p>
      {n.link && <a href={n.link}>Read more</a>}
    </aside>
  ));
}
