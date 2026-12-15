import type { CSSProperties } from "react";
import Link from "next/link";
import Logo from "@/components/Logo";
import SiteHeader from "@/components/SiteHeader";
import { ANDROID_APP_URL, DEVELOPER_EMAIL, DEVELOPER_NAME } from "@/lib/config";

const features = [
  { title: "READMEs as GitHub draws them", text: "Badges, tables, coloured notes and code blocks you can copy in one tap.", color: "#3b82f6", icon: "M7 3h7l5 5v13H7zM14 3v5h5M10 13h6M10 17h6" },
  { title: "Take a repository with you", text: "Download any branch as a ZIP that stays on your phone, or fork it from the top of the page.", color: "#14b8a6", icon: "M12 4v11m0 0-4-4m4 4 4-4M5 20h14" },
  { title: "Edit what matters", text: "Rename a repository and change its description, topics and website.", color: "#f59e0b", icon: "m4 20 4-1L19 8l-3-3L5 16zM14 7l3 3" },
  { title: "A profile that is yours", text: "Update your details and social links, and view or save profile pictures full screen.", color: "#ec4899", icon: "M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM4 21c0-4 3.6-6 8-6s8 2 8 6" },
  { title: "Review from anywhere", text: "Follow issues and pull requests, read diffs and reply.", color: "#8b5cf6", icon: "M6 3v12m0 0a3 3 0 1 0 0 6 3 3 0 0 0 0-6zm12 3V9a3 3 0 0 0-3-3h-3m0 0 2-2m-2 2 2 2" },
  { title: "Know when a build ends", text: "Watch a workflow run and get told whether it passed or failed.", color: "#22c55e", icon: "M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18zM8.5 12.5l2.5 2.5 4.5-5" },
] as const;

export default function Home() {
  return (
    <div className="wrap" id="top">
      <SiteHeader />

      <main>
        <section className="hero">
          <div>
            <h1>Your code, in your hand.</h1>
            <p>A native Android app for reading, editing and keeping up with your repositories. Full GitHub features, plus repositories and reviews for GitLab, Bitbucket and Azure DevOps in the 3.0 alpha.</p>
            {ANDROID_APP_URL ? (
              <a href={ANDROID_APP_URL} className="cta">Get the Android app</a>
            ) : (
              <span className="cta">Android app coming soon</span>
            )}
          </div>
        </section>

        <section className="features" id="features" aria-label="What you can do">
          {features.map((f) => (
            <article key={f.title} style={{ "--c": f.color } as CSSProperties}>
              <span className="fi" aria-hidden="true">
                <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round"><path d={f.icon} /></svg>
              </span>
              <h2>{f.title}</h2>
              <p>{f.text}</p>
            </article>
          ))}
        </section>

        <section className="shape" aria-labelledby="shape-title">
          <div>
            <h2 id="shape-title">Help shape the beta</h2>
            <p>Found a bug or have an idea? Testers post feedback from the app, in the open, and the most-liked posts get looked at first.</p>
          </div>
          <Link href="/feedback" className="cta">Read the feedback</Link>
        </section>
      </main>

      <footer className="foot">
        <div className="foot-row">
          <span className="brand"><Logo className="size-7" />GitPlay<em className="beta">Beta</em></span>
          <Link href="/versions" className="navlink">Versions</Link>
          <Link href="/privacy" className="navlink">Privacy</Link>
          <Link href="/terms" className="navlink">Terms</Link>
          <Link href="/delete-data" className="navlink">Data deletion</Link>
        </div>
        <p className="foot-legal">
          © {new Date().getFullYear()} GitPlay, by {DEVELOPER_NAME} (<a href={`mailto:${DEVELOPER_EMAIL}`}>{DEVELOPER_EMAIL}</a>). Independent project, not affiliated with or endorsed by GitHub, GitLab, Atlassian or Microsoft. Product names are trademarks of their owners.
        </p>
      </footer>
    </div>
  );
}
