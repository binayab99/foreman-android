# Foreman - admin for Silo

An Android app for administering a [Silo](https://github.com/Silo-Server) media server. It is independent: not made or endorsed by the Silo project.

**[Get it on Google Play](https://play.google.com/store/apps/details?id=lan.home.foreman)**

It is drawn in Material 3 Expressive with the colours and settings components of the official Silo Android app, and talks to the server's `/api/v2`.

- **Now**: server health and restart, live sessions, playback history
- **Library**: libraries, scans, metadata providers, match queue, unmatched titles, plugins
- **People**: users and limits, invitations, requests, issues, devices
- **Upkeep**: scheduled tasks, jobs, server and audit logs, backups, stream nodes, API keys
- **Settings**: every server setting
- **Search**: pages, what is on them, every setting, and your libraries, users, plugins and tasks by name

Give it a private and a public address under **Connection** and it uses whichever answers, or the one you pick.

Add as many servers as you like. Tap the server's name at the top of the overview to switch; **Servers** renames and removes them, and sets which one the app opens with.

Tap **Try the demo** on the first screen, or sign in as `demo` with the password `demo`, to look around without a server. It opens a server simulated inside the app, with made-up data and no network use.

Sign in with an administrator account or an API key. The sign-in is stored encrypted with a key from Android's keystore.

## Build

JDK 17 and the Android SDK with platform 37.1:

    ./gradlew :app:testDebugUnitTest :app:assembleRelease

Release builds are signed if `signing/foreman.properties` exists (`storeFile`, relative to `signing/`, and `password`; key alias `foreman`). Keep that folder: updates must be signed with the same key.

## Licence

GNU Affero General Public License v3, see [LICENSE](LICENSE) and [NOTICE.md](NOTICE.md).

Silo is a trademark of Silo Media L.L.C. The [privacy policy](https://binayab99.github.io/foreman-android/privacy.html) is in `docs/`.
