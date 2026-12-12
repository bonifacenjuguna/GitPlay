import type { Metadata } from "next";
import { cookies } from "next/headers";
import ModeratorPanel from "@/components/ModeratorPanel";
import SiteHeader from "@/components/SiteHeader";
import { SESSION_COOKIE, readSession } from "@/lib/moderators";

export const metadata: Metadata = { title: "Moderators", robots: { index: false, follow: false } };
export const dynamic = "force-dynamic";

export default async function ModeratorsPage() {
  const session = readSession((await cookies()).get(SESSION_COOKIE)?.value);
  return (
    <div className="wrap">
      <SiteHeader />
      {session ? <ModeratorPanel login={session.login} /> : (
        <main className="adm-gate">
          <section className="glass gate">
            <span className="gate-mark">
              <svg width="38" height="38" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M12,1C5.923,1 1,5.923 1,12c0,4.867 3.149,8.979 7.521,10.436 0.55,0.096 0.756,-0.233 0.756,-0.522 0,-0.262 -0.013,-1.128 -0.013,-2.049 -2.764,0.509 -3.479,-0.674 -3.699,-1.292 -0.124,-0.317 -0.66,-1.293 -1.127,-1.554 -0.385,-0.207 -0.936,-0.715 -0.014,-0.729 0.866,-0.014 1.485,0.797 1.691,1.128 0.99,1.663 2.571,1.196 3.204,0.907 0.096,-0.715 0.385,-1.196 0.701,-1.471 -2.448,-0.275 -5.005,-1.224 -5.005,-5.432 0,-1.196 0.426,-2.186 1.128,-2.956 -0.111,-0.275 -0.496,-1.402 0.11,-2.915 0,0 0.921,-0.288 3.024,1.128a10.193,10.193 0 0,1 2.75,-0.371c0.936,0 1.871,0.123 2.75,0.371 2.104,-1.43 3.025,-1.128 3.025,-1.128 0.605,1.513 0.221,2.64 0.111,2.915 0.701,0.77 1.127,1.747 1.127,2.956 0,4.222 -2.571,5.157 -5.019,5.432 0.399,0.344 0.743,1.004 0.743,2.035 0,1.471 -0.014,2.654 -0.014,3.025 0,0.289 0.206,0.632 0.756,0.522C19.851,20.979 23,16.854 23,12c0,-6.077 -4.922,-11 -11,-11z" /></svg>
            </span>
            <h1>Moderator sign-in</h1>
            <p>Help look after the GitPlay feedback board.</p>
            <ul>
              <li style={{ "--c": "#3b82f6" } as React.CSSProperties}>Triage, pin and reply to feedback</li>
              <li style={{ "--c": "#f59e0b" } as React.CSSProperties}>Mark what’s being worked on or fixed</li>
              <li style={{ "--c": "#22c55e" } as React.CSSProperties}>Post announcements on the board</li>
            </ul>
            <a className="cta gate-btn" href="/api/auth/moderators">
              <svg width="20" height="20" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M12,1C5.923,1 1,5.923 1,12c0,4.867 3.149,8.979 7.521,10.436 0.55,0.096 0.756,-0.233 0.756,-0.522 0,-0.262 -0.013,-1.128 -0.013,-2.049 -2.764,0.509 -3.479,-0.674 -3.699,-1.292 -0.124,-0.317 -0.66,-1.293 -1.127,-1.554 -0.385,-0.207 -0.936,-0.715 -0.014,-0.729 0.866,-0.014 1.485,0.797 1.691,1.128 0.99,1.663 2.571,1.196 3.204,0.907 0.096,-0.715 0.385,-1.196 0.701,-1.471 -2.448,-0.275 -5.005,-1.224 -5.005,-5.432 0,-1.196 0.426,-2.186 1.128,-2.956 -0.111,-0.275 -0.496,-1.402 0.11,-2.915 0,0 0.921,-0.288 3.024,1.128a10.193,10.193 0 0,1 2.75,-0.371c0.936,0 1.871,0.123 2.75,0.371 2.104,-1.43 3.025,-1.128 3.025,-1.128 0.605,1.513 0.221,2.64 0.111,2.915 0.701,0.77 1.127,1.747 1.127,2.956 0,4.222 -2.571,5.157 -5.019,5.432 0.399,0.344 0.743,1.004 0.743,2.035 0,1.471 -0.014,2.654 -0.014,3.025 0,0.289 0.206,0.632 0.756,0.522C19.851,20.979 23,16.854 23,12c0,-6.077 -4.922,-11 -11,-11z" /></svg>
              Continue with GitHub
            </a>
            <small>Approved accounts only. The GitHub token is revoked right after sign-in.</small>
          </section>
          <a className="gate-back" href="/feedback">View the public board</a>
        </main>
      )}
    </div>
  );
}
