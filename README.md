<p align="center">
  <img src="app/src/main/res/drawable-nodpi/ic_launcher_foreground.png" width="120" alt="WatchWhatWhere Logo" />
</p>

<h1 align="center">WatchWhatWhere</h1>

<p align="center">
  <strong>Find what to watch — and exactly where to stream it.</strong>
</p>

<p align="center">
  <a href="https://play.google.com/store/apps/details?id=com.watchwhatwhere.app" target="_blank">
    <img src="https://img.shields.io/badge/Google_Play-Download-green?style=for-the-badge&logo=google-play" alt="Get it on Google Play" />
  </a>
  <a href="https://watchwhatwhere.com" target="_blank">
    <img src="https://img.shields.io/badge/Website-watchwhatwhere.com-blue?style=for-the-badge&logo=google-chrome" alt="Visit Website" />
  </a>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Platform-Android-brightgreen?logo=android" alt="Android" />
  <img src="https://img.shields.io/badge/Kotlin-2.4.21-purple?logo=kotlin" alt="Kotlin" />
  <img src="https://img.shields.io/badge/Jetpack_Compose-BOM_2026.11.01-4285F4?logo=jetpack-compose" alt="Jetpack Compose" />
  <a href="https://github.com/karthic/watchwhatwhereandroid/actions/workflows/android.yml"><img src="https://github.com/karthic/watchwhatwhereandroid/actions/workflows/android.yml/badge.svg" alt="Android build" /></a>
  <img src="https://img.shields.io/badge/License-Apache_2.0-blue" alt="License" />
</p>

---

## 📖 What Is WatchWhatWhere?

**WatchWhatWhere** is a free entertainment discovery app that answers the two questions every viewer asks: *"What should I watch?"* and *"Where can I stream it?"*

Browse thousands of movies, TV shows, and mini-series — then instantly see which streaming services carry each title, organized by cost (free, subscription, rent, or buy). No more switching between apps to compare availability.

> **🎬 See it in action:**
> - **<a href="https://play.google.com/store/apps/details?id=com.watchwhatwhere.app" target="_blank">Download on Google Play</a>** — Install the app and start discovering.
> - **<a href="https://watchwhatwhere.com" target="_blank">Visit watchwhatwhere.com</a>** — Explore the full platform on the web.

---

## ✨ Features

### 🔍 Discover & Search
- **Curated Home Feed** — Browse trending and categorized content carousels updated regularly.
- **Global Search** — Find any movie, show, or mini-series instantly with results grouped by type.
- **Browsable Categories** — Filter by genre with infinite scroll through tens of thousands of titles (Trending has no genre lists on the site, so it offers no genre filter).
- **Providers** — Browse every streaming service and the titles it carries; services you hid in your preferences stay listed, dimmed, at the end. A service's page starts with its logo, website and description, as on the website.
- **Production Companies** — Open a company from a title page to see its other titles, under the company's logo, country, website and description.
- **Unmatched Titles** — Watch links the site hasn't matched to a title yet (from Home), with the provider's poster, cost and description, and a button that opens the title on the provider's site or app.

### 📺 Streaming Availability
- **Where-to-Watch Links** — See every streaming provider carrying a title, complete with provider logos and direct links.
- **Smart Sorting** — Watch options are grouped and prioritized: **Free → Subscription → Rent → Buy**, so you always see the best deal first.
- **Watch Episodes** — On a series page, the services that have single episodes, in the same cost order and your provider preferences; tap a service to see its episodes and open one.

### 🎥 Rich Detail Pages
- **Full Metadata** — Ratings (visual 5-star display), runtime, genres, budget, revenue, release dates, and status.
- **Trailers** — Open trailers in the YouTube app (or browser) from any title page.
- **Cast & Crew** — Browse artist profiles with bios, filmography, and cross-navigation.
- **TV Series** — Season selectors and episode lists with thumbnails (marked FREE when the episode is free to watch); tap an episode to open its own page (cast, where to watch, reviews). An episode page links back to its series (“Part of True Justice, Season 2, Episode 4”).
- **Recommendations** — Discover similar and recommended titles from every detail page.
- **Share** — Send a title's link with the system share sheet.

### ⭐ Ratings, Reviews & Lists
- **Your Tags** — Like or dislike a title, rate it with stars, add it to your watchlist, mark it as seen, or put it in your share list. Signed out, the buttons are there too and open sign-in (you come back to the same title).
- **Reviews** — Write, edit and delete your own review of a title; report someone else's review, or hide a reviewer's reviews on this phone.
- **My Lists** — Your Watchlist, Seen, Rated and Reviews tabs, plus your custom lists: create them, choose who can see each one (private, anyone with the link, or public), share a list's link with the system share sheet, rename, copy titles in (from your watchlist, your seen list or another list's link), reorder them (drag, or Move to top/up/down/bottom, also as TalkBack actions), empty and delete them, star one as your share list, and remove a title with a long press (or TalkBack's “Remove from list” action), with Undo (if Undo can't reach the site, it says so and the list shows what the site has). Your watchlist and seen list can be shared as links too, when they are public. Changes need a connection: offline, those buttons are greyed out.
- **Community Lists & Public Profiles** — Browse the lists members made public (from Home or the Lists tab), open any list page with what its owner liked, watches, has seen or reviewed, see a member's public profile with their public watch list, seen list and shared lists, and copy a list's titles into one of your own. Your own public profile is a tap away in Account. Nothing of other people's is stored on the phone, and adult titles are never shown.
- **Stays in Sync** — Changes made on one screen show on the others, and the lists keep their place when they reload.

### 🎬 Watch Rooms (built, hidden for now)
> Switched off in [`Features.kt`](app/src/main/java/com/watchwhatwhere/app/Features.kt) until it has been tried on a
> real phone: it is the only part of the app that plays YouTube inside the app (trailers open in YouTube). Switched
> off, the app has no Rooms tab and About & Legal has no YouTube section. What follows is what it does when switched on.

- **Rooms Tab** — Watch YouTube videos together with synced playback, a shared queue and live chat, like the website's Watch Rooms. The list shows your favorite rooms, the rooms you own, moderate or host, and the public rooms, with how many people are in each right now. Join a room from its card or from a pasted room link or code.
- **Guests Welcome** — Signed out, you can watch any public room; signing in from the room (to chat or for a private room) brings you back into it.
- **Create & Run a Room** — Create public or password-protected private rooms and choose who controls playback (anyone, anyone can host, or approved hosts only). Owners change the settings or delete the room; owners and moderators make someone the active host, approve hosts, add moderators, mute, kick and ban, with a Members panel that pages through everyone who ever joined.
- **Synced Player** — YouTube's own player follows the room's host; pause or seek yourself and a “Sync” chip brings you back. The queue takes video and playlist links (up to 500 videos). The player stays at least 200 × 200 dp (YouTube's rule), works in portrait and landscape (with “Hide chat” for a bigger player), pauses in the background and leaves the room after 30 seconds there. Connection drops reconnect by themselves.
- **Chat Safety** — Chat and whispers with a terms notice; hide someone's messages on this phone, or report a message or a person through the contact page with the details copied. Moderators can mute, kick and ban.

### 👤 Account & Personalization
- **Multi-Provider Sign-In** — Sign in with **Google**, **Microsoft**, **Facebook**, or **Discord**.
- **Edit Profile** — Change your display name and photo (picked with the system photo picker, resized on the phone), make your watch list and seen list public or private, and choose whether to get WatchWhatWhere emails. Reachable from Account, from your public profile, and from the Lists tab when you share a private watch or seen list. Unsaved changes are kept through rotation and ask before they are discarded. A new account gets a short welcome step after signing in, to set its name, photo and email choice.
- **Session Follows the Site** — The app checks your session again when it comes back to the front (at most every 5 minutes) and when the network returns; a session that ended on the website (expired, signed out or deleted elsewhere) signs the app out instead of leaving every action failing.
- **Account Deletion** — Request deletion of your account and its data from the Account screen (or at [watchwhatwhere.com/delete](https://watchwhatwhere.com/delete)).
- **Provider Preferences** — Mark streaming services as priority or hidden to personalize where-to-watch, with a search across all services.
- **About & Legal** — App version, the TMDB attribution and notice, and the legal and support pages (with Watch Rooms switched on, also the YouTube terms); reachable signed in (Account) and signed out (the sign-in screen).
- **Update Notice** — A dismissible “A new version of WatchWhatWhere is available.” banner when the Play Store has a newer version; versions below the site's minimum must update first.

### 📡 Offline Ready
- **Smart Caching** — Pages you've viewed open instantly from the phone and refresh in the background; offline, you still see them.
- **Image Caching** — Posters, backdrops, and thumbnails are kept on the phone (up to 250 MB) for offline viewing.
- **Graceful Error Handling** — Friendly error screens with one-tap retry when connectivity is restored.

---

## 🔒 Security & Privacy

| Area | Details |
| --- | --- |
| **No Ads, No Trackers** | No advertising, no analytics or tracking SDKs, no advertising ID. |
| **HTTPS Only** | Cleartext traffic is disabled by the network security config; only system certificate authorities are trusted. |
| **Sign-In Without SDKs** | Google uses Android's Credential Manager. Microsoft, Facebook and Discord sign in on watchwhatwhere.com in a secure browser tab (Auth Tab / Custom Tab), never in an embedded WebView, so the app never sees your password. The site hands the session to the app with a one-time ticket that only works together with a secret verifier the app keeps (the PKCE idea, RFC 7636). |
| **Session** | The app holds the same session cookie as the website, in app-private, no-backup storage. It is never backed up or copied to another device, and signing out ends it on the server too. |
| **CSRF Protection** | Every POST to the site carries the site's double-submit CSRF token. |
| **Watch Rooms** (hidden) | The room socket goes only to `wss://watchwhatwhere.com/websocket`. It is opened without cookies and authenticated with a one-time token from the signed-in session (or a guest token). Room chat is plain text; links in it are not clickable. |
| **Rooms player** (hidden) | A WebView that loads only the YouTube IFrame player page bundled with the app (`assets/rooms_player.html`). It never gets the site's session (its cookie store is cleared once, before the first player), cannot navigate elsewhere (YouTube's own links open outside the app), and has no JavaScript bridge into the app: the app only runs scripts in it. |
| **Profile photo** | Picked with the system photo picker (no storage permission), resized on the phone and uploaded only when you tap Save in Edit profile or Get started in the welcome step. |
| **No Logging of Secrets** | HTTP logging exists only in debug builds; release builds strip debug logging with R8. |
| **R8** | Release builds are minified and shrunk. |
| **Minimal Permissions** | The app asks for `INTERNET` and `ACCESS_NETWORK_STATE`. The merged manifest also lists `USE_BIOMETRIC` and `USE_FINGERPRINT`: normal permissions (granted at install, no prompt) declared by AndroidX Credential Manager, the library behind Google sign-in. The app's own code never uses biometrics. The profile photo comes from the system photo picker, which needs no storage permission. It also lists `com.watchwhatwhere.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` (`com.watchwhatwhere.app.debug.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` in debug builds): androidx.core's own permission (protection level signature, so no other app can hold it), which keeps broadcast receivers registered at runtime private to the app on older Android versions. No prompt either. |

---

## 🏗️ Tech Stack

| Layer | Technology |
| --- | --- |
| **Language** | Kotlin 2.4.21 (native; no cross-platform frameworks) |
| **UI** | Jetpack Compose BOM 2026.11.01, Material 3, edge-to-edge, predictive back |
| **Networking** | Retrofit 3 + OkHttp 5 (also the WebSocket of the hidden Watch Rooms), kotlinx-serialization |
| **Video** | Watch Rooms (hidden): the YouTube IFrame Player in a platform WebView, driven with `evaluateJavascript` (no extra library) |
| **Dependency Injection** | Hilt 2.60 (KSP) |
| **Images** | Coil 2.7 (250 MB disk cache) |
| **Offline** | Response cache for public pages + OkHttp HTTP cache |
| **Sign-In** | AndroidX Browser (Auth Tab / Custom Tabs), AndroidX Credential Manager |
| **Build** | Gradle 9.9 (Kotlin DSL, version catalog), AGP 9.5, compileSdk 37.1, targetSdk 36, minSdk 24 |
| **CI** | GitHub Actions (GitHub's own actions only) |

---

## 🏛️ Architecture

```
com.watchwhatwhere.app/
├── data/
│   ├── api/              # Retrofit API interfaces
│   ├── cache/            # Custom ResponseCache for offline support
│   ├── model/            # Kotlinx Serialization data models
│   ├── net/              # ConnectivityObserver: is the phone online (validated network)
│   ├── repository/       # Repositories: cached pages first, then fresh from the network
│   ├── rooms/            # Watch Rooms: REST, WebSocket, message parsing, the room's state and rules
│   └── DataModule.kt     # Hilt bindings of the data layer (cache, adult filter, sign-out hooks)
├── di/                   # Hilt modules: network (OkHttp, cookie jar, CSRF), app scope
└── ui/
    ├── components/       # Reusable composables (TitleCard, ErrorScreen, etc.)
    ├── navigation/       # NavHost, route definitions, the bottom bar and app-wide banners
    ├── screens/          # Full-page screen composables
    │   └── rooms/        # The Rooms tab and a room: player, chat, queue, people, moderation
    │                     # (the player page itself is assets/rooms_player.html)
    ├── theme/            # Material 3 theming (colors, typography)
    ├── Links.kt          # Website pages the app links to; Custom Tab and external opening
    └── TestTags.kt       # Test tags used by the emulator smoke test
```

The app follows **MVVM**: ViewModels expose UI state as flows to Compose. Public pages are cached on the phone for instant and offline browsing; personal data (lists, ratings, profile) is never written to disk.

---

## 🚀 Getting Started

### Builds from GitHub Actions
Every push to `main` runs [`.github/workflows/android.yml`](.github/workflows/android.yml), which builds, runs the unit
tests, lint, a 16 KB page-size check and an emulator smoke test against the live site (its Rooms check, which opens the Rooms tab
but never a room, is skipped while Rooms is hidden, and the Sign in check then makes sure there is no Rooms tab), and produces:

- **Debug APK** (`watchwhatwhere-<version>-debug.apk`): installs next to the Play Store app as *WatchWhatWhere Debug*.
  The newest one is always on the [`debug-latest`](https://github.com/karthic/watchwhatwhereandroid/releases/tag/debug-latest)
  pre-release, so you can open that page on the phone and install it.
- **Release AAB** (`watchwhatwhere-<version>-release.aab`): for the Play Console, in the run's artifacts, signed with the
  upload key when these repository secrets are set: `ANDROID_KEYSTORE_BASE64` (base64 of the keystore file),
  `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`. Tags `v*` also create a GitHub release.

> [!WARNING]
> The debug APK is for the owner's own testing. It signs in to real accounts on the live site, so install it only from
> this repository's releases, never from a copy someone sends you.

**Signing checks.** Set all four release secrets or none: a partial set fails the build and names the missing ones
(never a value). After the build, CI verifies the AAB with `jarsigner -verify`, and publishes it (the `release-aab`
artifact and tag releases) only when it is really signed. If the secrets are set but the AAB comes out unsigned, the job
fails. Without any release secret the AAB is built unsigned and is not published.

**Private debug key (optional).** Without it, CI signs the debug APK with `app/debug.keystore`, which is in this public
repository, so anyone could sign an APK that installs over the debug app (the run log notes this). To use a private key instead,
set these repository secrets:

| Secret | Value |
| --- | --- |
| `ANDROID_DEBUG_KEYSTORE_BASE64` | base64 of the debug keystore (PKCS12 or JKS) |
| `ANDROID_DEBUG_KEYSTORE_PASSWORD` | keystore password |
| `ANDROID_DEBUG_KEY_ALIAS` | optional; default: the keystore's first key |
| `ANDROID_DEBUG_KEY_PASSWORD` | optional; default: the keystore password |

CI writes the keystore to the runner's temp folder for the build only, deletes it afterwards, and checks that the debug
APK is not signed with the public key. The run log prints the debug certificate's SHA-256 and SHA-1. After switching
keys:
- uninstall the old *WatchWhatWhere Debug* once (Android does not update an app signed with a different key);
- register the new SHA-1 for `com.watchwhatwhere.app.debug` as an Android OAuth client in the Google Cloud project, or
  Google sign-in fails in the debug build.

### Local build
Requirements: JDK 17+ and the Android SDK (platform 37.1). Release signing reads a git-ignored `keystore.properties`
(`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) or the environment variables `ANDROID_KEYSTORE_FILE`,
`ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD` (all four or none). Debug builds use
`app/debug.keystore` unless `ANDROID_DEBUG_KEYSTORE_FILE` and `ANDROID_DEBUG_KEYSTORE_PASSWORD` (optionally
`ANDROID_DEBUG_KEY_ALIAS`, `ANDROID_DEBUG_KEY_PASSWORD`) are set, as CI does with the private debug key. Never commit
keystores or passwords.

```bash
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew bundleRelease        # app/build/outputs/bundle/release/app-release.aab
```

---

## 🔗 Links

| Resource | URL |
| --- | --- |
| **Google Play Store** | <a href="https://play.google.com/store/apps/details?id=com.watchwhatwhere.app" target="_blank">Download WatchWhatWhere</a> |
| **Official Website** | <a href="https://watchwhatwhere.com" target="_blank">watchwhatwhere.com</a> |

---

## 📄 License

```
Copyright 2026 IZONEWE LLC

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
```

---

<p align="center">
  Made with ❤️ by <a href="https://izonewe.com" target="_blank">IZONEWE LLC</a>
</p>
