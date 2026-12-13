import Link from "next/link";

export default function NotFound() {
  return (
    <main className="grid min-h-dvh place-items-center p-8 text-center">
      <div className="max-w-md">
        <h1 className="text-2xl font-semibold">Page not found</h1>
        <p className="mt-2 text-[color:var(--muted)]">That page doesn’t exist, or it moved.</p>
        <Link href="/" className="mt-6 inline-block rounded-full bg-[color:var(--blue)] px-5 py-2.5 font-semibold text-white">
          Back to GitPlay
        </Link>
      </div>
    </main>
  );
}
