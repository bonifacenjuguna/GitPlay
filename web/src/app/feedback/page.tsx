import type { Metadata } from "next";
import Link from "next/link";
import SiteHeader from "@/components/SiteHeader";
import FeedbackBoard, { type BoardData } from "@/components/FeedbackBoard";
import FeedbackIcon from "@/components/FeedbackIcons";
import { liveNotices } from "@/lib/notices-db";
import { isCategory, type CategoryId } from "@/lib/feedback";
import { listFeedback, type Counts } from "@/lib/feedback-db";
import { storeConfigured } from "@/lib/store";

export const metadata: Metadata = {
  title: "Feedback",
  description: "Bugs, ideas and rough edges reported by GitPlay beta testers. Read them, and like the ones that matter to you.",
};

// Always fresh: posts and likes change all day.
export const dynamic = "force-dynamic";

const empty: BoardData = {
  items: [],
  total: 0,
  counts: { all: 0, bug: 0, crash: 0, error: 0, idea: 0, design: 0, speed: 0, praise: 0, other: 0 } satisfies Counts,
};

export default async function FeedbackPage({ searchParams }: { searchParams: Promise<Record<string, string | string[] | undefined>> }) {
  const q = await searchParams;
  const c = Array.isArray(q.c) ? q.c[0] : q.c;
  const s = Array.isArray(q.s) ? q.s[0] : q.s;
  const filter: CategoryId | "all" = isCategory(c) ? c : "all";
  const sort = s === "top" ? "top" : "new";

  const available = storeConfigured();
  let data = empty;
  let failed = false;
  if (available) {
    try {
      data = await listFeedback({ category: filter, sort, offset: 0, limit: 20 });
    } catch {
      failed = true;
    }
  }

  return (
    <div className="wrap">
      <SiteHeader current="feedback" />
      <main className="fb">
        <section className="fb-head">
          <div>
            <p className="fb-eyebrow"><FeedbackIcon name="chat" size={14} /> Public beta feedback</p>
            <h1>What testers are telling us</h1>
            <p className="fb-lede">
              Every report from the GitPlay app lands here, in the open. Like the ones that matter to you; they decide what gets looked at first.
            </p>
          </div>
          <ol className="fb-how" aria-label="How to send feedback">
            <li><b>1</b> Open GitPlay</li>
            <li><b>2</b> Menu → Feedback</li>
            <li><b>3</b> Post it, or choose anonymous</li>
          </ol>
        </section>

        {failed && <p className="fb-error" role="alert">The board couldn’t be loaded just now. Please refresh in a moment.</p>}

        <FeedbackBoard
          initial={data}
          notices={await liveNotices()}
          initialFilter={filter}
          initialSort={sort}
          available={available && !failed}
        />
      </main>

      <footer className="foot">
        <div className="foot-row">
          <Link href="/" className="brand">GitPlay<em className="beta">Beta</em></Link>
        </div>
        <p className="foot-legal">
          Posts are public. People can choose to post anonymously, and we never show email addresses or account details.
          Independent project, not affiliated with or endorsed by GitHub, Inc.
        </p>
      </footer>
    </div>
  );
}
