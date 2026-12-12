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
3. **Data safety form:** data collected is the GitHub sign-in token (stored on device, encrypted), sent only to GitHub.
   If you keep the public Feedback board: posts (and optional device details) are sent to your website.
4. **Privacy policy URL:** required. The `web/` site can host it; link it in the listing and keep it in sync with About → Privacy.
5. **Support email** in the listing, and keep `FEEDBACK_EMAIL` in `FeedbackEmail.kt` set so the developer-notify button reaches you.
6. **Permissions declarations:** `USE_BIOMETRIC` and `POST_NOTIFICATIONS` need no special form.
