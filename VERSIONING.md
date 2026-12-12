# Versioning and release notes

Format ([SemVer](https://semver.org)): `v1.2.0-beta.1`. MAJOR = breaking, MINOR = features, PATCH = fixes.
Stages: `alpha.N` → `beta.N` → `rc.N` → no suffix (stable). N is 1–29. MINOR and PATCH stay below 100.

The app and website are versioned **separately**.

| Change | Edit |
|---|---|
| Android app | `web/releases/app.md` |
| Website / backend | `web/releases/web.md` |
| Both | one note in each |

**Releasing:** add a new `## vX.Y.Z — YYYY-MM-DD` heading at the top (the date it shipped, required) with its notes. Nothing else to edit:

- the app's `versionName`, `versionCode` and "What's new" come from `app.md` at build time;
- `/versions` shows the full history after the next web deploy;
- `npm test` (in `web/`) rejects a bad heading or wrong order.

The app shows only the latest release of each. Its website version is the one current when the APK was built.
