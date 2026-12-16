import SiteHeader from "@/components/SiteHeader";
import { DEVELOPER_EMAIL, DEVELOPER_NAME } from "@/lib/config";

export default function Legal({ title, sections, children }: { title: string; sections: [string, string][]; children?: React.ReactNode }) {
  return (
    <div className="wrap">
      <SiteHeader />
      <main className="fb">
        <section className="fb-head">
          <h1>{title}</h1>
          <p>GitPlay, by {DEVELOPER_NAME}. Last updated 16 December 2026.</p>
        </section>
        <div className="vs">
          {children}
          {sections.map(([h, t]) => (
            <section key={h} style={{ marginBottom: "1.5rem" }}>
              <h2 style={{ fontWeight: 700 }}>{h}</h2>
              <p>{t}</p>
            </section>
          ))}
          <p>Contact: <a href={`mailto:${DEVELOPER_EMAIL}`}>{DEVELOPER_EMAIL}</a></p>
        </div>
      </main>
    </div>
  );
}
