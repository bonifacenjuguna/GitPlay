import type { Metadata } from "next";
import { cookies } from "next/headers";
import AdminPanel from "@/components/AdminPanel";
import SiteHeader from "@/components/SiteHeader";
import { SESSION_COOKIE, readSession } from "@/lib/admin";

export const metadata: Metadata = { title: "Admin", robots: { index: false, follow: false } };
export const dynamic = "force-dynamic";

export default async function AdminPage() {
  const session = readSession((await cookies()).get(SESSION_COOKIE)?.value);
  return (
    <div className="wrap">
      <SiteHeader />
      {session ? <AdminPanel login={session.login} /> : (
        <main className="adm-gate">
          <h1>GitPlay admin</h1>
          <p>Only approved GitHub accounts can sign in.</p>
          <a className="cta" href="/api/auth/admin">Sign in with GitHub</a>
        </main>
      )}
    </div>
  );
}
