import type { Metadata } from "next";
import Legal from "@/components/Legal";

export const metadata: Metadata = { title: "Privacy Policy" };

export default function Privacy() {
  return <Legal title="Privacy Policy" sections={[
  ['Sign-in', 'You can connect GitHub, GitLab, Bitbucket and Azure DevOps accounts. Sign-ins and access tokens are stored encrypted on your device; with a Bitbucket API token we also keep your Atlassian email there, for Azure DevOps your organization name, and for a self-hosted GitLab the address of your server. The app talks to that server directly, never through ours. During browser sign-in our server receives the tokens, encrypts them for your app and does not store them. When a GitLab, Bitbucket or Azure DevOps sign-in expires, the app sends its refresh token to our server, which passes it to that platform and does not store it. Access tokens you paste into the app go only to their own platform.'],
  ['Your account record', 'When you sign in to the app with GitHub, our server keeps one record about you: your GitHub numeric ID, username, primary verified email address (read from your GitHub account with the "user" permission), the permissions you granted, your avatar address, and the dates of your first and latest sign-in. We use it to identify your account, to count how many people use GitPlay, to contact you about your data or the service, and to prevent abuse. We do not store your access token, your repositories or your activity, and we do not sell this information.'],
  ['What stays on your device', 'Bookmarks, history, settings, usage statistics and your blocked list. The app has no ads or third-party analytics.'],
  ['Feedback board', 'If you post, we store and publish the category, title, text, any steps and screenshots, the app version, your GitHub username unless you post anonymously, and device model and Android version if you attach them. Do not include private information.'],
  ['Likes, abuse limits and moderators', 'Likes use a random browser identifier, stored by us as a salted hash. Rate limits use a hash of your network address. Moderators and administrators sign in with GitHub, and we keep their account details and a session cookie. What administrators do to account records is logged and kept for 90 days.'],
  ['Who processes data', 'GitHub, GitLab, Atlassian (Bitbucket) and Microsoft (Azure DevOps and Entra ID) handle the accounts you connect under their own privacy statements. A self-hosted GitLab server is run by you or your organization and handles your data under its own rules. Our website is hosted on Vercel and its database on Neon; they may keep technical logs. Diagrams load a library from jsDelivr, and images inside READMEs load from their own hosts, so those services see your network address. We do not sell your data.'],
  ['Security', 'Data is sent over HTTPS.'],
  ['Retention and deletion', 'Your account record is kept until you delete it. You can do that yourself, at once, by signing in with GitHub on the data deletion page at /delete-data. A deletion that was scheduled for your account is carried out automatically when it is 30 days old. Posts and screenshots are kept until removed by you asking, by you on that page, or by a moderator.'],
  ['Children', 'GitPlay is not directed at children under 13.'],
  ['Changes', 'Changes are posted on this page with a new date.'],
  ]} />;
}
