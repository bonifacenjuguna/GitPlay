import type { CSSProperties } from "react";
import Phone from "@/components/Phone";
import Logo from "@/components/Logo";
import ThemeToggle from "@/components/ThemeToggle";
import { ANDROID_APP_URL } from "@/lib/config";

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
      <header className="bar">
        <span className="brand"><Logo className="size-8" />GitPlay</span>
        <ThemeToggle />
      </header>

      <main>
        <section className="hero">
          <div>
            <h1>GitHub that fits in your hand.</h1>
            <p>A native Android app for reading, editing and keeping up with your repositories. Now in beta.</p>
            {ANDROID_APP_URL ? (
              <a href={ANDROID_APP_URL} className="cta">Get the Android app</a>
            ) : (
              <span className="cta">Android app coming soon</span>
            )}
          </div>

          <Phone />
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
      </main>

      <footer className="foot">
        <div className="foot-card">
          <div className="foot-cta">
            <div>
              <h2>Take GitHub with you.</h2>
              <p>Read, edit and keep up with your repositories from your phone.</p>
            </div>
            {ANDROID_APP_URL ? (
              <a href={ANDROID_APP_URL} className="cta">Get the Android app</a>
            ) : (
              <span className="cta cta-soon">Android app coming soon</span>
            )}
          </div>

          <div className="foot-grid">
            <div className="foot-brand">
              <span className="brand"><Logo className="size-8" />GitPlay</span>
              <p>A native Android client for GitHub. Independent and in beta.</p>
            </div>
            <nav aria-label="Footer">
              <h3>Explore</h3>
              <a href="#top">Overview</a>
              <a href="#features">Features</a>
            </nav>
            <nav aria-label="Legal">
              <h3>Legal</h3>
              <a href="#disclaimer">Not affiliated with GitHub</a>
            </nav>
          </div>

          <div className="foot-base">
            <span>© {new Date().getFullYear()} GitPlay</span>
            <span id="disclaimer">Independent project. GitHub is a trademark of GitHub, Inc.; GitPlay is not affiliated with or endorsed by it.</span>
          </div>
        </div>
      </footer>
    </div>
  );
}
