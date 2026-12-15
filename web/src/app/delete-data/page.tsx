import type { Metadata } from "next";
import Legal from "@/components/Legal";

export const metadata: Metadata = { title: "Data deletion" };

export default function DeleteData() {
  return <Legal title="Data deletion" sections={[
  ['Feedback posts and screenshots', 'Email us with the subject "Delete my data" and the post title or link. If you posted under your username, include it. We may ask you to confirm the post is yours.'],
  ['What happens', 'The post, its screenshots and likes are deleted as soon as we reasonably can. Copies in provider backups expire on their schedule.'],
  ['Data on your phone', 'Use Settings, then Reset, then Erase everything, or uninstall the app. Files you downloaded stay until you delete them.'],
  ['Your connected accounts', 'GitPlay does not create accounts. Logging out removes that sign-in from your device. To revoke access, use GitHub (Applications), GitLab (Applications or Access tokens), Bitbucket or your Atlassian account (API tokens and app access), or Microsoft (My Apps, or Azure DevOps tokens). To delete an account itself, use that platform.'],
  ]} />;
}
