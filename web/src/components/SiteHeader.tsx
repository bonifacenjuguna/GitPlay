import Link from "next/link";
import Logo from "@/components/Logo";
import ThemeToggle from "@/components/ThemeToggle";

/** Top bar shared by every page: brand on the left, a short nav and the theme switch on the right. */
export default function SiteHeader({ current }: { current?: "feedback" | "versions" }) {
  return (
    <header className="bar">
      <Link href="/" className="brand" aria-label="GitPlay home">
        <Logo className="size-9" />
        GitPlay
      </Link>
      <div className="bar-end">
        <nav aria-label="Site">
          <Link href="/feedback" className="navlink" aria-current={current === "feedback" ? "page" : undefined}>
            Feedback
          </Link>
          <Link href="/versions" className="navlink" aria-current={current === "versions" ? "page" : undefined}>
            Versions
          </Link>
        </nav>
        <ThemeToggle />
      </div>
    </header>
  );
}
