"use client";
import { useState } from "react";
import type { SegmentId } from "@/lib/accounts";
import Menu from "@/components/moderators/Menu";
import Overview from "@/components/admin/Overview";
import Users from "@/components/admin/Users";
import { Activity, Deletions, Retention, System } from "@/components/admin/Panels";

const SECTIONS = ["Overview", "Users", "Retention", "Deletions", "Activity", "System"] as const;
type Section = (typeof SECTIONS)[number];

export default function AdminDashboard({ login }: { login: string }) {
  const [section, setSection] = useState<Section>("Overview");
  const [segment, setSegment] = useState<SegmentId>("all");
  const [note, setNote] = useState("");
  const [epoch, setEpoch] = useState(0); // remounts the open section for "Refresh"

  const go = (s: Section) => { setSection(s); setNote(""); };
  const changed = (m: string) => setNote(m);

  return (
    <main className="shell wide">
      <nav className="side" data-n={SECTIONS.length} aria-label="Admin sections">
        {SECTIONS.map((x) => <button key={x} aria-current={section === x ? "page" : undefined} onClick={() => go(x)}>{x}</button>)}
      </nav>
      <div className="adm" key={`${section}${epoch}`}>
        <div className="adm-row">
          <h1>{section}</h1>
          <Menu login={login} endpoint="/api/admin" refresh={() => setEpoch((n) => n + 1)}
            extra={<a href="/api/admin/export" download>Export accounts (CSV)</a>} />
        </div>
        {section === "Overview" && <Overview note={note} open={(seg) => { setSegment(seg); go("Users"); }} />}
        {section === "Users" && <Users segment={segment} setSegment={setSegment} note={note} onChanged={changed} />}
        {section === "Retention" && <Retention />}
        {section === "Deletions" && <Deletions note={note} onChanged={changed} />}
        {section === "Activity" && <Activity />}
        {section === "System" && <System />}
      </div>
    </main>
  );
}
