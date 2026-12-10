import Logo from "@/components/Logo";
import Preview from "@/components/Preview";
import ThemeToggle from "@/components/ThemeToggle";
import { ANDROID_APP_URL } from "@/lib/config";

export default function Home() {
  const button = "glass inline-flex h-12 items-center rounded-full px-7 font-medium";

  return (
    <div className="mx-auto flex min-h-dvh w-full max-w-5xl flex-col px-5 sm:px-8">
      <header className="glass mt-4 flex items-center justify-between rounded-full py-2 pl-4 pr-2">
        <span className="flex items-center gap-2.5 font-semibold">
          <Logo className="size-7" />
          GitPlay
        </span>
        <ThemeToggle />
      </header>

      <main className="grid flex-1 items-center gap-14 py-14 lg:grid-cols-2">
        <section id="purpose">
          <h1 className="text-4xl font-semibold tracking-tight text-balance sm:text-5xl">
            Your GitHub, made for your phone.
          </h1>
          <p className="mt-5 max-w-md text-lg leading-relaxed text-(--muted)">
            Read code and READMEs, follow issues and pull requests, and hear about workflow runs. A native
            Android app, now in beta.
          </p>
          <div className="mt-8">
            {ANDROID_APP_URL ? (
              <a href={ANDROID_APP_URL} className={`${button} transition-transform hover:scale-[1.03] active:scale-95`}>
                Get the Android app
              </a>
            ) : (
              <span className={`${button} text-(--muted)`}>Android app coming soon</span>
            )}
          </div>
        </section>
        <Preview />
      </main>

      <footer className="pb-6 text-sm text-(--muted)">
        © {new Date().getFullYear()} GitPlay. Independent project, not affiliated with or endorsed by GitHub.
      </footer>
    </div>
  );
}
