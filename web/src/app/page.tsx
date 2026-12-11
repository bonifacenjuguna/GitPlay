import Logo from "@/components/Logo";
import ThemeToggle from "@/components/ThemeToggle";
import { ANDROID_APP_URL } from "@/lib/config";

const features = [
  ["READMEs as GitHub draws them", "Badges, tables, coloured notes and code blocks you can copy in one tap."],
  ["Take a repository with you", "Download any branch as a ZIP that stays on your phone, or fork it from the top of the page."],
  ["Edit what matters", "Rename a repository and change its description, topics and website."],
  ["A profile that is yours", "Update your details and social links, and view or save profile pictures full screen."],
  ["Review from anywhere", "Follow issues and pull requests, read diffs and reply."],
  ["Know when a build ends", "Watch a workflow run and get told whether it passed or failed."],
];

const tiles = [["0", "Issues"], ["2", "Open PRs"], ["1", "Reviews"]];

export default function Home() {
  return (
    <div className="wrap">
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

          <div className="phone" role="img" aria-label="GitPlay home screen with a greeting and items waiting for you">
            <div className="glass greet">
              <div><small>Good morning</small><strong>Alex</strong></div>
              <span className="face" />
            </div>
            <div className="tiles">
              {tiles.map(([n, label]) => <div key={label} className="glass"><strong>{n}</strong><small>{label}</small></div>)}
            </div>
            <div className="glass repo"><b>alex/weather</b><small>Kotlin, updated 5 minutes ago</small></div>
            <div className="glass repo"><b>alex/portfolio</b><small>TypeScript, updated yesterday</small></div>
          </div>
        </section>

        <section className="features" aria-label="What you can do">
          {features.map(([title, text]) => (
            <article key={title}>
              <h2>{title}</h2>
              <p>{text}</p>
            </article>
          ))}
        </section>
      </main>

      <footer className="foot">
        <span>© {new Date().getFullYear()} GitPlay. Independent project, not affiliated with or endorsed by GitHub.</span>
      </footer>
    </div>
  );
}
