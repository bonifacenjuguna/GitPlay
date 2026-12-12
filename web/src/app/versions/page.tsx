import type { Metadata } from "next";
import { readFileSync } from "node:fs";
import { join } from "node:path";
import SiteHeader from "@/components/SiteHeader";
import VersionsView, { type Stream } from "@/components/VersionsView";
import { parseReleases } from "@/lib/releases";

export const metadata: Metadata = { title: "Versions", description: "Every GitPlay app and website release, with dates." };
// Built once per deploy from web/releases/*.md (update those files to change this page).
export const dynamic = "force-static";

const streams = [
  { id: "app", title: "Android app", tagline: "What changed on your phone.", color: "#3b82f6" },
  { id: "web", title: "Website", tagline: "What changed here: the feedback board, moderators and this site.", color: "#14b8a6" },
];

export default function Versions() {
  const data: Stream[] = streams.map((s) => ({
    ...s,
    releases: parseReleases(readFileSync(join(process.cwd(), "releases", `${s.id}.md`), "utf8")),
  }));
  return (
    <div className="wrap">
      <SiteHeader current="versions" />
      <main className="fb">
        <section className="fb-head">
          <h1>Versions</h1>
          <p>Every change, with the day it shipped. Pick the app or the website: they are versioned separately.</p>
        </section>
        <VersionsView streams={data} />
      </main>
    </div>
  );
}
