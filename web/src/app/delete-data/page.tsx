import type { Metadata } from "next";
import { cookies } from "next/headers";
import DeleteFlow from "@/components/DeleteFlow";
import Legal from "@/components/Legal";
import { DELETE_COOKIE, readSession, sessionConfigured } from "@/lib/session";
import { storeConfigured } from "@/lib/store";
import { getAccount } from "@/lib/users-db";
import type { Account } from "@/lib/accounts";

export const metadata: Metadata = { title: "Data deletion" };
export const dynamic = "force-dynamic";

export default async function DeleteData() {
  const who = readSession("delete", (await cookies()).get(DELETE_COOKIE)?.value);
  let flow: React.ComponentProps<typeof DeleteFlow>;
  if (!who) {
    flow = { state: "signed-out", configured: sessionConfigured() && storeConfigured() };
  } else {
    let account: Account | null = null;
    try {
      account = await getAccount(who.id);
      flow = { state: "signed-in", login: who.login, account };
    } catch {
      flow = { state: "error" };
    }
  }
  return (
    <Legal title="Data deletion" sections={[
      ['What we store when you sign in', 'When you sign in to the app with GitHub we keep one record: your GitHub numeric ID, username, primary verified email, the permissions you granted, your avatar address, and the dates of your first and latest sign-in. We do not store your access token, your repositories or your activity.'],
      ['Deleting it', 'Sign in with GitHub above, check what is stored and confirm. The record is deleted immediately. You can sign in to the app again later, which creates a new record.'],
      ['Scheduled deletion', 'If deletion of your account was scheduled (for example because you asked by email), a daily job removes the record once the schedule is 30 days old.'],
      ['Feedback posts and screenshots', 'Tick the option above to delete the posts that name your GitHub username, with their screenshots and likes. Posts made anonymously cannot be matched to you; email us with the post title or link and we may ask you to confirm it is yours.'],
      ['Backups', 'Copies in provider backups expire on their schedule.'],
      ['Data on your phone', 'Use Settings, then Reset, then Erase everything, or uninstall the app. Files you downloaded stay until you delete them.'],
      ['Your connected accounts', 'GitPlay does not create accounts for you on GitHub, GitLab, Bitbucket or Azure DevOps. Logging out removes that sign-in from your device. To revoke access, use GitHub (Applications), GitLab (Applications or Access tokens), Bitbucket or your Atlassian account (API tokens and app access), or Microsoft (My Apps, or Azure DevOps tokens). To delete an account itself, use that platform.'],
    ]}>
      <DeleteFlow {...flow} />
    </Legal>
  );
}
