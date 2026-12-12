import type { Metadata } from "next";
import Legal from "@/components/Legal";

export const metadata: Metadata = { title: "Privacy Policy" };

export default function Privacy() {
  return <Legal title="Privacy Policy" sections={[
  ['Sign-in', 'You sign in with GitHub. Your access token is stored encrypted on your device. During browser sign-in our server handles it briefly to pass it to the app and does not store it.'],
  ['What stays on your device', 'Bookmarks, history, settings, usage statistics and your blocked list. The app has no ads or third-party analytics.'],
  ['Feedback board', 'If you post, we store and publish the category, title, text, any steps and screenshots, the app version, your GitHub username unless you post anonymously, and device model and Android version if you attach them. Do not include private information.'],
  ['Likes, abuse limits and moderators', 'Likes use a random browser identifier, stored by us as a salted hash. Rate limits use a hash of your network address. Moderators sign in with GitHub, and we keep their account details and a session cookie.'],
  ['Who processes data', 'GitHub serves your GitHub content under its own privacy statement. Our website is hosted on Vercel and its database on Neon; they may keep technical logs. Diagrams load a library from jsDelivr, and images inside READMEs load from their own hosts, so those services see your network address. We do not sell your data.'],
  ['Security', 'Data is sent over HTTPS.'],
  ['Retention and deletion', 'Posts and screenshots are kept until removed by you asking, or by a moderator. See the data deletion page at /delete-data.'],
  ['Children', 'GitPlay is not directed at children under 13.'],
  ['Changes', 'Changes are posted on this page with a new date.'],
  ]} />;
}
