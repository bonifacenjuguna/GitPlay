import type { Metadata } from "next";
import Legal from "@/components/Legal";

export const metadata: Metadata = { title: "Data deletion" };

export default function DeleteData() {
  return <Legal title="Data deletion" sections={[
  ['Feedback posts and screenshots', 'Email us with the subject "Delete my data" and the post title or link. If you posted under your username, include it. We may ask you to confirm the post is yours.'],
  ['What happens', 'The post, its screenshots and likes are deleted as soon as we reasonably can. Copies in provider backups expire on their schedule.'],
  ['Data on your phone', 'Use Settings, then Reset, then Erase everything, or uninstall the app. Files you downloaded stay until you delete them.'],
  ['Your GitHub account', 'GitPlay does not create accounts. Revoke its access in your GitHub settings under Applications. To delete the account itself, use GitHub.'],
  ]} />;
}
