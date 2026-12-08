import Link from "next/link";
import Logo from "@/components/Logo";
import ThemeToggle from "@/components/ThemeToggle";
import { ANDROID_APP_URL } from "@/lib/config";

const points = [
  {
    title: "Native Android",
    body: "Built with Kotlin and Jetpack Compose, so it feels at home on your phone.",
  },
  {
    title: "Your GitHub account",
    body: "Sign in with GitHub and see your own repositories, public and private.",
  },
  {
    title: "Read, don’t fight the screen",
    body: "Browse files and folders, and read READMEs in a layout made for small displays.",
  },
];

export default function Home() {
  return (
    <div className="flex min-h-dvh flex-col">
      <header className="mx-auto flex w-full max-w-5xl items-center justify-between px-5 py-5 sm:px-8">
        <Link href="/" className="flex items-center gap-2.5 text-lg font-semibold tracking-tight">
          <Logo />
          GitPlay
        </Link>
        <ThemeToggle />
      </header>

      <main className="flex-1">
        <section className="mx-auto w-full max-w-5xl px-5 pb-20 pt-14 sm:px-8 sm:pb-28 sm:pt-24">
          <h1 className="max-w-2xl text-4xl font-semibold tracking-tight text-balance sm:text-6xl">
            Git, made easier on mobile.
          </h1>
          <p className="mt-6 max-w-xl text-lg leading-relaxed text-zinc-600 dark:text-zinc-400">
            GitPlay is a native Android GitHub client. Sign in with your GitHub account and browse your
            repositories, files and READMEs from your phone.
          </p>
          <div className="mt-9">
            {ANDROID_APP_URL ? (
              <a
                href={ANDROID_APP_URL}
                className="inline-flex h-12 items-center rounded-full bg-indigo-600 px-6 font-medium text-white transition-colors hover:bg-indigo-500 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-indigo-500"
              >
                Get the Android app
              </a>
            ) : (
              <span
                aria-disabled="true"
                className="inline-flex h-12 cursor-not-allowed items-center rounded-full border border-zinc-300 px-6 font-medium text-zinc-500 dark:border-zinc-700 dark:text-zinc-400"
              >
                Android app · coming soon
              </span>
            )}
          </div>
        </section>

        <section id="purpose" className="border-t border-zinc-200 dark:border-zinc-800">
          <div className="mx-auto w-full max-w-5xl px-5 py-16 sm:px-8 sm:py-20">
            <h2 className="max-w-xl text-2xl font-semibold tracking-tight text-balance sm:text-3xl">
              Built for reading code on a phone.
            </h2>
            <p className="mt-4 max-w-2xl leading-relaxed text-zinc-600 dark:text-zinc-400">
              Checking a repository shouldn’t mean pinching and zooming a desktop page. GitPlay gives you a
              focused, fast way to look through your GitHub projects wherever you are.
            </p>
            <ul className="mt-10 grid gap-8 sm:grid-cols-3">
              {points.map((p) => (
                <li key={p.title}>
                  <h3 className="font-medium">{p.title}</h3>
                  <p className="mt-2 text-sm leading-relaxed text-zinc-600 dark:text-zinc-400">{p.body}</p>
                </li>
              ))}
            </ul>
          </div>
        </section>
      </main>

      <footer className="border-t border-zinc-200 dark:border-zinc-800">
        <div className="mx-auto flex w-full max-w-5xl flex-col gap-3 px-5 py-8 text-sm text-zinc-500 sm:flex-row sm:items-center sm:justify-between sm:px-8">
          <div className="flex items-center gap-2.5 font-medium text-zinc-700 dark:text-zinc-300">
            <Logo className="size-6" />
            GitPlay
          </div>
          <p>
            © {new Date().getFullYear()} GitPlay. Independent project, not affiliated with or endorsed by GitHub.
          </p>
        </div>
      </footer>
    </div>
  );
}
