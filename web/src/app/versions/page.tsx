import type { Metadata } from "next";
import { readFileSync } from "node:fs";
import { join } from "node:path";
import SiteHeader from "@/components/SiteHeader";
import { parseReleases } from "@/lib/releases";
import VersionsView from "./VersionsView";

export const metadata: Metadata = { title: "Versions", description: "Every GitPlay app and website release." };
// Built once per deploy from web/releases/*.md (update those files to change this page).
export const dynamic = "force-static";

const streams = [
  { id: "app", title: "Android app", color: "#3b82f6" },
  { id: "web", title: "Website", color: "#14b8a6" },
];

export default function Versions() {
  const data = streams.map((s) => ({
    ...s,
    releases: parseReleases(readFileSync(join(process.cwd(), "releases", `${s.id}.md`), "utf8")),
  }));
  return (
    <div className="wrap">
      <SiteHeader current="versions" />
      <main className="fb">
        <section className="fb-head">
          <h1>Versions</h1>
          <p>Everything that changed, since the start. The app and website are versioned separately: pick one to see its history.</p>
        </section>
        <VersionsView streams={data} />
      </main>
    </div>
  );
}
