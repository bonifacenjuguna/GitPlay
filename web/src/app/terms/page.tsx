import type { Metadata } from "next";
import Legal from "@/components/Legal";

export const metadata: Metadata = { title: "Terms of Use" };

export default function Terms() {
  return <Legal title="Terms of Use" sections={[
  ['Using GitPlay', "By using GitPlay or posting on its feedback board you accept these terms. You must be at least 13 and follow the terms of each platform you connect. GitPlay is unofficial and not affiliated with or endorsed by GitHub, GitLab, Atlassian or Microsoft."],
  ['Not allowed', "Harassment, hate, threats, sexual content, anything exploiting children, illegal content, spam, malware, impersonation, other people's private information, or content you have no right to share."],
  ['Your posts', 'Posts are public. You keep ownership and allow us to store and display them in order to run GitPlay.'],
  ['Moderation', 'We may hold, hide or remove any post or screenshot, and refuse further posts. To report one, email us its title or link. You can block people in the app and hide posts on the board; this affects only what you see.'],
  ['Our code and brand', "All rights reserved. You may not copy, modify, redistribute or reuse GitPlay's code or artwork without written permission, except where law or a platform's terms allow. Third-party components keep their own licences."],
  ['No warranty', 'GitPlay is beta software, provided as is. To the extent the law allows, we are not liable for loss arising from its use. Check important changes on the platform itself.'],
  ]} />;
}
