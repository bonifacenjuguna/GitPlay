# Google Play checklist (what the app does, and what you still do in Play Console)

## Done in the app
- **User-generated content.** GitPlay shows content written by other people (READMEs, issues, comments, gists, profiles).
  Play expects an in-app way to report it. Every one of those has a **Report** entry (⋮ menu; the thread, comment, gist,
  repository and profile screens) and About → **Report & safety**. It opens GitHub's report form with the link filled in,
  because GitHub is the party that can review and remove the content.
- **Unofficial notice.** About → *Unofficial GitHub app* says GitPlay isn't made, endorsed or sponsored by GitHub, Inc. or Microsoft.
- **Own artwork.** The launcher icon and logo are GitPlay's own (a play shape with a branch cut-out), not GitHub's Octocat or logo.
- **No ads, no analytics**, tokens in the Android Keystore, optional biometric app lock.

## You still do in Play Console
1. **Store listing:** begin the full description with a line such as *"GitPlay is an unofficial GitHub client. Not affiliated with or endorsed by GitHub, Inc."*
   Don't use "GitHub" as the first word of the app title (e.g. use *GitPlay*, not *GitHub Play*), and don't use the GitHub logo or Octocat in screenshots or icon.
2. **Content rating questionnaire:** answer *yes* to "users can interact / share content" and describe that content comes from GitHub with in-app reporting.
3. **Data safety form:** the GitHub sign-in token is stored on the device, encrypted, and sent only to GitHub. When someone signs in with GitHub,
   the website also keeps an account record (see the list below), so declare **Email address** and **User IDs** as collected.
   If you keep the public Feedback board: posts (and optional device details) are sent to your website.
4. **Privacy policy URL:** required. The `web/` site can host it; link it in the listing and keep it in sync with About → Privacy.
5. **Support email** in the listing, and use njugunaboniface211@gmail.com (already set as `FEEDBACK_EMAIL` in `FeedbackEmail.kt`).
6. **Permissions declarations:** `USE_BIOMETRIC` and `POST_NOTIFICATIONS` need no special form.

## Data safety form (check against the current form before submitting)
- **Account record kept by the website on every GitHub sign-in** (table `github_users`): GitHub numeric ID, username, primary verified email, permissions granted, avatar URL, first and last sign-in date. Never kept: tokens, codes, the client secret, repositories, activity.
  - Personal info → **Email address**: collected, not shared, required for GitHub sign-in (blank when GitHub gives none). Purposes: App functionality, Account management, Communications about the service.
  - Personal info → **User IDs** (GitHub ID and username): collected, not shared. Purposes: App functionality, Account management.
  - Hosting on Vercel and Neon is processing on our behalf, not sharing. Encrypted in transit: yes.
  - Deletion: users can delete it themselves, at once, at the data deletion URL (they sign in with GitHub first). A scheduled deletion is also carried out automatically after 30 days.
- App activity / user-generated content: feedback text and screenshots. Optional.
- Personal info: GitHub username (optional on posts).
- Device info: model and Android version, optional. Review whether the form counts these as a declared type.
- Purpose: app functionality. Encrypted in transit: yes. Deletion can be requested: yes.
- Privacy policy URL: https://gitplay-mobile.vercel.app/privacy
- Data deletion URL: https://gitplay-mobile.vercel.app/delete-data
- Blocking is local to GitPlay (no change on GitHub): it hides a user's items from comments and paged lists. Profiles stay reachable so they can be unblocked. The web board has its own Hide button.
