import Logo from "@/components/Logo";
import PhoneDemo from "@/components/PhoneDemo";
import ThemeToggle from "@/components/ThemeToggle";
import { ANDROID_APP_URL } from "@/lib/config";

type Tok = [cls: string, text: string];
const file: Tok[][] = [
  [["c", "/** Set to the Play Store / APK URL once GitPlay is released. */"]],
  [["k", "export const "], ["f", "ANDROID_APP_URL"], ["", " = "], ["s", '""'], ["", ";"]],
  [],
  [["k", "export const "], ["f", "SITE_URL"], ["", " = process.env."], ["f", "NEXT_PUBLIC_SITE_URL"], ["", " || "], ["s", '"http://localhost:3000"'], ["", ";"]],
];
const diff: [kind: "" | "add" | "del", Tok[]][] = [
  ["", [["k", "val "], ["", "code = state.userCode"]]],
  ["del", [["", "- "], ["k", "val "], ["", "saved = remember { mutableStateOf(code) }"]]],
  ["add", [["", "+ "], ["k", "val "], ["", "saved = rememberSaveable { mutableStateOf(code) }"]]],
];

function Line({ n, toks, cls = "" }: { n: number; toks: Tok[]; cls?: string }) {
  return (
    <div className={cls}>
      <i>{n}</i>
      <span>{toks.map(([c, t], i) => <span key={i} className={c}>{t}</span>)}</span>
    </div>
  );
}

export default function Home() {
  return (
    <div className="wrap">
      <header className="glass bar">
        <span className="brand"><Logo className="size-8" />GitPlay</span>
        <ThemeToggle />
      </header>

      <main>
        <section className="hero">
          <div>
            <h1>Your GitHub, made for your phone.</h1>
            <p>Read code and READMEs, follow issues and pull requests, and hear about workflow runs. A native Android app, now in beta.</p>
            {ANDROID_APP_URL ? (
              <a href={ANDROID_APP_URL} className="cta">Get the Android app</a>
            ) : (
              <span className="cta glass"><i className="dot" />Android app coming soon</span>
            )}
          </div>
          <PhoneDemo />
        </section>

        <section className="features" aria-labelledby="why">
          <h2 id="why">For the quick look, the review and the failed build.</h2>

          <article className="panel glass f-code">
            <h3>Read code like a page</h3>
            <p>Files, branches and rendered READMEs, with syntax colour and line numbers that fit a small screen.</p>
            <div className="code mono" role="img" aria-label="Example of a highlighted TypeScript file">
              {file.map((toks, i) => <Line key={i} n={i + 1} toks={toks} />)}
            </div>
          </article>

          <article className="panel glass f-run">
            <h3>Hear about runs</h3>
            <p>A notification when a workflow finishes, passes or fails.</p>
            <div className="runs">
              <div className="row"><b>CI failed on main</b><small><span className="pill" style={{ background: "var(--fail)" }}>Failed</span>gitplay/web · 2m 14s</small></div>
              <div className="row"><b>Release build</b><small><span className="pill" style={{ background: "var(--open)" }}>Passed</span>gitplay/app · 6m 02s</small></div>
            </div>
          </article>

          <article className="panel glass f-diff">
            <h3>Review without the laptop</h3>
            <p>Read the diff, comment, and follow up from wherever you are.</p>
            <div className="code mono" role="img" aria-label="Example of a code diff">
              {diff.map(([kind, toks], i) => <Line key={i} n={41 + i} toks={toks} cls={kind} />)}
            </div>
          </article>

          <article className="panel glass f-more">
            <h3>Find anything on GitHub</h3>
            <p>Search repositories, people and code, then jump straight into the files. Sign in with your GitHub account and you’re in.</p>
            <div className="runs">
              <div className="row"><b>gitplay/app</b><small>Kotlin · 128 stars</small></div>
              <div className="row"><b>gitplay/web</b><small>TypeScript · 41 stars</small></div>
            </div>
          </article>
        </section>
      </main>

      <footer className="foot">
        <Logo className="size-6" />
        <span>© {new Date().getFullYear()} GitPlay. Independent project, not affiliated with or endorsed by GitHub.</span>
      </footer>
    </div>
  );
}
