# WatchWhatWhere apps: additions of December 2026

Shared specification for the WatchWhatWhere Android app (`karthic/watchwhatwhereandroid`) and iPhone app (`karthic/watchwhatwhereiphone`).

| | |
| --- | --- |
| Written | 2026-12-06, from the website source in `/var/www/html/watchwhatwhere.com` (git HEAD `0d1ce3a5` plus the served working tree), `ws_server.py` (running), and the gap audit `AUDIT-2026-12-06.json` (run `wf_61172332-705`) |
| Checked | 2026-12-06, a second, adversarial read against the same website source (`rooms.php`, `ws_server.py` as running since 2026-11-30, `getdata.php`, `csrf.php`, the public-list/profile PHP, `js/pages/*`, `js/app-login.js`, `js/auth.js`, `dumpeddata`) with corrections made in place |
| This round | **Android only** (owner's decision, 2026-12-06). Android copies this file to `docs/APP_SPEC.md`. |
| Next round | iPhone implements the same behaviour from this file. Nothing in the iPhone repo changes in this round. |
| Source of truth | The website's code. Where this spec quotes a server text, field or limit, it is copied from the PHP/Python/JS named next to it. If the site changes, the site wins and this file is updated. |

Words: **must** is required for both apps; **Android** / **iPhone** notes say where a platform already has something or does it its own way. UI texts in `“…”` quotes or code font are exact (straight quotes in code, curly quotes `“ ”` around names inside messages, as both apps already do). Placeholders are in angle brackets: `<name>`.

## Contents

- 0. Scope and audit map
- 1. Rules shared by every feature
- 2. Features
  - F1 Session and config re-check; empty replies (c14, c0 hardening)
  - F2 “A new version is available” banner (p2)
  - F3 About & Legal with TMDB attribution (c12)
  - F4 Title page actions for signed-out users (c20)
  - F5 Episodes: open an episode, link back to its series (c13)
  - F6 “Watch episodes” section (c9)
  - F7 Trending without genre filters (c22)
  - F8 Search in Provider Preferences (p3)
  - F9 Provider and production company info header (c17)
  - F10 My custom lists: remove, privacy, share link, empty, copy in, reorder (c11, c7)
  - F11 Community Lists, list pages, public profiles, public watch/seen lists (c3)
  - F12 Edit profile and the welcome step (c8)
  - F13 Unmatched titles (c10)
  - F14 Watch Rooms (c2), with the feasibility verdict
  - F15 Documentation (p0)
- 3. Target behaviour from the iPhone-only items (background for the next round)
- 4. Owner items (not app work)
- 5. Decisions
- 6. Dropped or not wanted
- Appendix A. Endpoint reference
- Appendix B. Rooms WebSocket reference
- Appendix C. Rooms player page (shared HTML)
- Appendix D. Android test checklist

---

## 0. Scope and audit map

| Audit id | Status | Section | Android this round | iPhone today (next round) |
| --- | --- | --- | --- | --- |
| c14 | confirmed | F1 | build | has it (foreground re-check, session-expired confirm) |
| c0 | confirmed, owner | F1 (app hardening), §4 | build the hardening | owner fix only |
| p2 | plausible, verified real | F2 | build | has it (`app.ios.latestVersion`) |
| c12 | confirmed | F3 | build | has it (AboutView); text update in F3 |
| c20 | confirmed | F4 | build | has it |
| c13 | confirmed | F5 | build | has it |
| c9 | confirmed | F6 | build | to build |
| c22 | confirmed | F7 | build | has it (`supportsGenres`) |
| p3 | plausible, verified real | F8 | build | has it |
| c17 | confirmed | F9 | build | to build |
| c11 | confirmed | F10 | build | has removal (swipe); align with F10 |
| c7 | confirmed | F10 | build | to build |
| c3 | confirmed | F11 | build | to build |
| c8 | confirmed | F12 | build | to build |
| c10 | confirmed | F13 | build | to build |
| c2 | confirmed | F14 | build | to build |
| p0 | plausible, verified real | F15 | build (docs) | n/a |
| c1, c15, c16, c19, c21, c23, p1, p4, p5 | iPhone-only | §3 | nothing (Android already behaves this way; keep it) | next round |
| c4, c5, c6, c18 (and c0) | owner | §4 | nothing | nothing |

Verification of the plausible items (each checked in the source on 2026-12-06):
- **p0** real: `android/README.md` Features (lines 42-70) leave out ratings, reviews, report/hide, share list, the profile tabs, Providers and company pages; the architecture tree leaves out `data/net/`, `data/DataModule.kt`, `ui/Links.kt`, `ui/TestTags.kt`; `res/xml/data_extraction_rules.xml` says the session cookie is “in the WebView cookie store” while `PersistentCookieJar` keeps it in `noBackupFilesDir/cookies.json`.
- **p2** real: Android reads only `app.minVersion` (`AppNavigation.kt` `checkMinVersion`); nothing reads `app.version`. The iPhone has `UpdateAvailableBanner`. Kept for parity between the apps (the website has no equivalent, the banner is a phone function).
- **p3** real: `ProviderPrefsScreen.kt` filters only by cost chip; the iPhone has `.searchable(prompt: "Search providers")`. There are 281 providers in `dumpeddata/providers.json` (283 in the config list). Kept for parity between the apps.

---

## 1. Rules shared by every feature

### 1.1 Hosts and the session cookie

- All site traffic goes to `https://watchwhatwhere.com` (Android `SITE_BASE_URL`). Never `www.` (the site redirects it) and never another host for site data.
- The session cookies (`loginname`, HttpOnly; `wwlogged`) and `csrf_token` live only in the app's own cookie store (Android: `PersistentCookieJar`, `noBackupFilesDir/cookies.json`, never backed up; iPhone: its account cookie storage) and go only to `watchwhatwhere.com` (cookie domain matching). No feature in this round copies a site cookie anywhere else.
- Hosts other than the site that this round adds, and what they may get:
  - provider image hosts (posters of unmatched titles, `imageurl`, F13) and avatar/picture URLs (already the case today): loaded by the image loader, whose cookie jar matches only `watchwhatwhere.com`, so no site cookie is sent;
  - YouTube, from the Rooms player WebView only (F14, Appendix C). The WebView has its own cookie store; the app never puts a site cookie into it (and once clears what app versions before 1.1.0 left there, Appendix C), never loads a site page in it, and blocks every navigation away from the player page.
- The Rooms WebSocket goes to `wss://watchwhatwhere.com/websocket` only, and is opened **without cookies** (the server authenticates the socket with a one-time token, not cookies).

### 1.2 CSRF

- Every POST to the site carries the header `X-CSRF-Token` equal to the `csrf_token` cookie (64 lowercase hex). The app creates the cookie when it has none (Android: the existing `CsrfInterceptor`; it already covers every POST to the site host). `inputs/csrf.php` `csrfRequireValid()` compares header and cookie (`hash_equals`); there is no form-field fallback.
- This applies to every endpoint in this round, read-only ones included:
  - `inputs/getdata.php`, every `func` (also the public `viewlist` and `viewuserlist`): `csrfRequireValid()` runs before the session is read and before any func runs (only a request without `func`/`do` is answered earlier, with `{"error":"Missing required parameters"}`);
  - `inputs/rooms.php`, every `dowhat` (also `listrooms` and `getguestauth`): `csrfRequireValid()` is at the top of the file;
  - `inputs/getpubliclists.php` and `inputs/getpublicprofile.php` do not check it; the app sends it anyway (one rule for every POST).
- GET requests never carry it (`/jsonc/...`, `inputs/room_counts.php`, `inputs/youtube.php`).
- A failed check is HTTP 403 `{"error":"CSRF validation failed"}`: shown with the existing HTTP 403 text “The site refused the request. Please try again.”

### 1.3 Signed-in rules and how to read replies

| Reply | Meaning | App behaviour |
| --- | --- | --- |
| Empty body from a **signed-in-only** `getdata.php` func (`profile`, `userlist`, `tag`, `review`, `report`, `provpref`) | No session for this request, or the func is not listed in `js/funcs.json` (see c0) | Run the **confirming session check** (F1.3). Signed out → the account-ended flow and “You're signed out. Please sign in again.” Still signed in → “The site couldn't do that right now. Please try again later.” |
| Empty body from a **public** `getdata.php` func (`viewlist`, `viewuserlist`) | The func is not available | Error “The site couldn't load this right now. Please try again later.” Never a session check. |
| `{"success":false,"error":"Not logged in"}` from `rooms.php` | No session | Confirming session check (F1.3), then as F14 says |
| HTTP 200 `{"success":false,"error":"<text>"}` or `{"success":false,"errors":["<text>",...]}` or `{"error":"<text>"}` | Refused, with the site's reason | Show the site's text (first of `errors`; for `updateprofile` all of them joined with `, `) |
| `[]` where an object is expected | PHP `json_encode` of an empty map | Treat as an empty object |
| `{}` from a list/info endpoint | File missing | Empty list / no info (not an error) |
| HTTP 200 `{"error":true,"a":1}` from `/jsonc/title` or `/jsonc/artist` | Hidden or removed | Existing “not available” screen |

Numbers: ids and counts arrive as JSON numbers or numeric strings (PHP PDO returns strings); every decoder accepts both. Unknown fields are ignored. A field of the wrong type is treated as missing (Android: the existing lenient `Json` with `coerceInputValues`; objects that fail to decode are skipped, not fatal, as `SiteJson.parseTitleList` already does).

### 1.4 Standard states

Reuse each app's existing components and texts (Android: `ErrorScreen`, `EmptyState`, `LoadMoreFooter`, `SavedCopyBanner`, `Throwable.userMessage()`, the app-wide offline banner “You're offline. Showing pages saved on this phone.”; iPhone: `ErrorView`, `ContentUnavailableView` and its error texts).

- **Loading**: a centred progress indicator for a whole screen; a footer spinner for the next page.
- **Network error with nothing to show**: `ErrorScreen` with `userMessage()` (“No connection. Check your network and try again.”, “The site took too long to answer. Please try again.”, HTTP texts) and “Try Again”.
- **Network error with content showing**: keep the content; Snackbar with the error; for cached public pages the existing `SavedCopyBanner` (“Offline. Showing a copy saved <age>.” / “Couldn't refresh. Showing a copy saved <age>.”) with “Retry”.
- **Paging error**: `LoadMoreFooter` (“Couldn't load more. Check your connection.” / “Couldn't load more. <message>” + “Retry”).
- **Empty**: per screen, texts given in each feature.
- **Signed out**: per feature, either hidden or a visible control that opens sign-in (Android: `Screen.LoginAndReturn`, back to the same screen after sign-in; iPhone: the login sheet).
- **Offline actions**: buttons that change data are disabled while the existing connectivity observer says offline (Android `ConnectivityObserver.isOnline`), the same as the title actions today.
- **Action results**: Snackbar (Android) / the iPhone's existing toast/alert pattern, with the texts given. Each message shows once: leaving the screen while it shows (another screen or tab opened) uses it up, so coming back doesn't show it, or its Undo, again; only a rotation shows it again.

### 1.5 Accessibility (every new screen and control)

- Touch targets at least 48 × 48 dp (iPhone: 44 × 44 pt).
- Every icon-only control has a content description naming the action and its object (“Remove “<title>” from the queue”), every decorative image is hidden from TalkBack/VoiceOver, every toggle announces its state (Android: `toggleable`/`Role.Switch` or `stateDescription`; iPhone: `accessibilityValue`).
- Screen and section titles are headings (Android `semantics { heading() }`; iPhone `.isHeader`).
- Text uses the theme's type scale (sp / Dynamic Type) and layouts survive 200 % font size: no fixed-height text containers, rows grow, long names wrap or ellipsize with the full text in the content description.
- Status changes that the user did not trigger and must know (Rooms connection status, a save that failed) are polite live regions (Android `liveRegion = LiveRegionMode.Polite`; iPhone `UIAccessibility.post(.announcement)`).
- Lists and grids keep the existing patterns: each card is one merged node with the title and its state (“<title>, <year>, Free”).
- Custom actions replace gestures that TalkBack cannot do (long-press menus, drag to reorder): each such gesture also exists as an accessibility custom action and, where this spec says so, a visible menu.

### 1.6 Theme

Both apps are dark only on purpose (Android `Theme.kt` “The app is always dark”; iPhone `.preferredColorScheme(.dark)`). New screens use theme roles only (Android `MaterialTheme.colorScheme.*`, the fixed accents in `Color.kt` where a role does not fit; no new hard-coded colours), so they look right whatever the system light/dark setting is. The Rooms player page (Appendix C) declares `color-scheme: dark` and a black background so it never flashes white. A light theme is not part of this round (decision D1).

### 1.7 Rotation and process death

- Rotation must not lose input, scroll position, an open dialog/sheet, a selection, or a running request (Android: state in ViewModels; text fields, dialog flags and sheet targets in `rememberSaveable`; requests in `viewModelScope`).
- After process death the screen comes back with its navigation arguments and reloads its data; saved form drafts that this spec names (Edit profile, room create/settings, reorder order, copy-in source) come back from `SavedStateHandle` / `rememberSaveable`. Passwords are never saved (they are cleared on process death).
- Long-lived connections (the Rooms socket) live in a ViewModel and survive rotation; the WebView player is re-created with the activity and restored from the room state (F14.10).

### 1.8 Adult content

Adult content is never shown (Google Play policy; Android `AdultFilter`, iPhone `ContentFilter`). Every new list of titles goes through the filter by title id: Community list pages, public watch/seen lists, episode links, own list items. Unmatched titles have no title id and get the keyword rule of F13.4.

### 1.9 Navigation map and entry points (Android; iPhone mirrors it with its tab bar and stacks)

Bottom bar:
- Signed out: **Home, Providers, Rooms, Sign in** (Rooms is new).
- Signed in: **Home, Providers, Rooms, Lists, Account** (Rooms is new; five destinations, the Material maximum).
- While Rooms is hidden (F14 status): **Home, Providers, Sign in** and **Home, Providers, Lists, Account**, as before this round.
- Rooms tab: label “Rooms”, icon `Icons.Outlined.Groups` / selected `Icons.Filled.Groups`, route `rooms`. It is not a signed-in-only tab (guests can watch public rooms), so `forgetAccountScreens` keeps it, except that a Room screen joined with the old account is closed (F14.13).
- The bottom bar is hidden on the Room screen (`room/{hash}`) only.

New routes (Android `Screen` entries):

| Route | Screen | Opened from |
| --- | --- | --- |
| `rooms` | Rooms list (F14.4) | Rooms tab |
| `room/{hash}` | Room (F14.6) | Rooms list card, “Join with link”, after Create |
| `about` | About & Legal (F3) | Account row, Sign-in screen footer |
| `edit_profile` | Edit profile (F12) | Account row “Edit profile”, the “Edit profile” button on your own public profile, the private-list share dialogs (F11.6) |
| `community_lists` | Community Lists (F11.2) | Home chip “Community Lists”, Lists tab top-bar action |
| `list/{hash}` | List page (F11.3) | Community Lists card, public profile, own list menu “Open public page” |
| `user/{hash}` | Public profile (F11.4) | List owner names, Community Lists owner, Account row “Your public profile” |
| `user/{hash}/{listType}` | Public watch list / seen list (F11.5) | Public profile; `listType` is `watchlist` or `seenlist` |
| `unmatched` | Unmatched titles (F13) | Home chip “Unmatched Titles” |

Home: the existing browse chip row (Trending, Free to Watch, Movies, TV Series, Mini Series) gets two more chips at its end: **“Community Lists”** (test tag `home_explore_lists`) and **“Unmatched Titles”** (test tag `home_explore_unmatched`). They are AssistChips with a leading icon (`Icons.Outlined.Public`, `Icons.Outlined.TravelExplore`), so they read as links, not filters.

No App Links / deep links in this round (the site has no `/.well-known/assetlinks.json`; decision D2). Shared links open the website in the browser.

### 1.10 Canonical links

| What | URL |
| --- | --- |
| Title | `https://watchwhatwhere.com/title/<id>` (existing) |
| Custom list | `https://watchwhatwhere.com/list/<list hash>` (`profile.js` share button) |
| A member's watch list / seen list | `https://watchwhatwhere.com/user/<user hash>/watchlist` and `/seenlist` (`profile.js`, `myinfo.hash`) |
| Public profile | `https://watchwhatwhere.com/user/<user hash>` |
| Room | `https://watchwhatwhere.com/rooms/<room hash>` |
| Watch link of an episode | `https://watchwhatwhere.com/watch/<base64(JSON {"id":<episodeid>,"wid":<watch id>})>` (F6) |

Shares use the system share sheet (Android `Intent.ACTION_SEND` with `EXTRA_TEXT`, chooser title “Share link”; iPhone `ShareLink`).

### 1.11 Tests and CI (Android)

- Unit tests (app/src/test) for every parser, builder and decision this spec defines; the list is Appendix D. Existing tests stay green.
- Instrumented smoke test (`SmokeTest`, runs against the live site): keep all six tests green (the Rooms check is skipped while Rooms is hidden; the Sign in check then also makes sure the bottom bar has no Rooms tab). It may open the Rooms tab and wait for the list or its empty/error state; it must **not** open a room, request a guest token or open a WebSocket (that would put a guest into a live room). It must not sign in or change data.
- Keep the 16 KB page-size check, the signing checks and lint clean; no new compiler warnings.

### 1.12 Libraries

No new third-party library. Everything in this round uses what the app already has:
- OkHttp's WebSocket client (`OkHttpClient.newWebSocket`) for Rooms;
- `android.webkit.WebView` (platform) for the YouTube player;
- `ActivityResultContracts.PickVisualMedia` from `androidx.activity` (already a dependency through activity-compose) for the profile photo, no storage permission;
- `LifecycleEventEffect` / `LifecycleEventObserver` from `lifecycle-runtime-compose` (already a dependency) for foreground checks; no `lifecycle-process`;
- `android.graphics.BitmapFactory`/`Bitmap.compress` and the platform `android.media.ExifInterface` for resizing and rotating the photo (no `androidx.exifinterface`);
- no `androidx.webkit` (the player bridge uses `evaluateJavascript` only, Appendix C).

---

## 2. Features

### F1 Session and config re-check; empty replies (c14, c0 hardening)

**Website reference**: sessions are 7-day cookies (`inputs/app_auth_lib.php`); `func=login do=get` answers `{"myinfo":{...},"servertime":<unix>}` or an empty body (`getdata.php` `getData::login`).
**iPhone**: already re-checks on `sceneDidBecomeActive` (session at most every 5 minutes or at once after a failed check; config at most every 15 minutes) and confirms `.wwSessionExpired` with a session check. The rules below are the same.

#### F1.1 When the app re-checks

1. **Coming to the foreground**: on the single activity's `ON_START` (Android: `LifecycleEventEffect(Lifecycle.Event.ON_START)` in `AppNavigation`, or `MainActivity.onStart`), after startup has finished:
   - session check (`AuthRepository.checkSession()`) when the last *successful* check is 5 minutes old or more, or the last check failed (state `Authenticated(offline = true)` or the request threw);
   - config refresh (`MobileConfigRepository.refresh()`) when the last refresh is 15 minutes old or more; after it, the minimum-version check (force update) and the update banner check (F2) run again.
   - Rotation also fires `ON_START`; the 5/15-minute rules make it free.
2. **Network back**: when the connectivity observer goes from offline to online while the state is `Authenticated(offline = true)` (or the last check failed), check the session at once (one check per change; ignore changes within 2 s of the last one).
3. **An empty signed-in reply** (§1.3) or `rooms.php` “Not logged in” while the app thinks someone is signed in: the confirming check (F1.3).

The throttle is a small pure class (clock in, decision out) so it is unit-tested: `SessionCheckPolicy(now, lastSuccessAt, lastFailed, lastConfigAt) -> {checkSession, refreshConfig}`.

#### F1.2 Results

- Server says signed in → `Authenticated(user)` (clears `offline`); the Account screen's “Offline: account details may be out of date.” goes away.
- Server says nobody is signed in (empty body for the session that was sent) → the existing account-ended path (`cookieJar.clear(SESSION_COOKIES)`, `runSignOutHooks()`, `Unauthenticated`); `AppNavigation` already drops the account's screens and replaces a signed-in-only tab by Sign in.
- Network/server error → state kept, marked offline (existing `keptState()`), and the next `ON_START` or network-back event tries again.

#### F1.3 The confirming session check

When a signed-in-only request gets the “no session” reply:
1. The repository throws `NotSignedInException` as today, and also tells `AuthRepository` (Android: a `SessionProbe`/callback injected into every repository whose signed-in-only calls can end in that exception: today `ProfileRepository` and `TitleRepository`, which both throw it through `SiteJson.actionReply` for tags, reviews, reports and provider preferences, plus the new Rooms repository; no new library). Calls within 30 s of the previous confirming check reuse its result (no storm of checks).
2. `AuthRepository.checkSession()` runs.
3. The screen that made the request shows, depending on the result:
   - now `Unauthenticated`: “You're signed out. Please sign in again.” (existing text, `NotSignedInException.message`);
   - still `Authenticated`: “The site couldn't do that right now. Please try again later.” and the user stays signed in. This is what users see for review reports until the owner restores `report` in `js/funcs.json` (c0, §4) instead of the wrong “signed out”.
   - check failed (offline): the network message.

Implementation hint (Android): `Throwable.userMessage()` cannot know the session result, so the ViewModels that catch `NotSignedInException` await `authRepository.confirmSession()` (returns `true` when still signed in) before choosing the text. Unit test: a fake API returning an empty body for `func=report` and a valid `myinfo` for `func=login` → message “The site couldn't do that right now. Please try again later.” and state stays `Authenticated`.

#### F1.4 Accessibility and states

No new UI apart from the texts above. The force-update screen still wins over everything (it is shown as soon as a refresh finds the version below `app.minVersion`).

---

### F2 “A new version is available” banner (p2)

**iPhone**: has `UpdateAvailableBanner` driven by `app.ios.latestVersion`. **Android**: build it, driven by `app.version` (the config's `app.ios.description` says “Android reads version/minVersion/playStoreUrl above”).

- Shown when all are true: the config is loaded; `Versions.isUpdateRequired(BuildConfig.VERSION_NAME, config.app.version)` (the installed version is lower than `app.version`); the force-update screen is not showing; the user has not dismissed this `app.version` before.
- Place: at the top of the content area, under the offline banner (inside the `Column` in `AppNavigation` that holds the offline banner), on every tab except the Room screen.
- Content (exact, same as iPhone): icon (`Icons.Filled.SystemUpdate`, decorative), text “A new version of WatchWhatWhere is available.”, text button “Update”, icon button ✕ with content description “Dismiss”.
- “Update” opens `MobileConfigRepository.getUpdateUrl()` (the Play listing, `app.playStoreUrl`) with `openExternal` (the Play Store app handles it).
- “Dismiss” stores the dismissed version (`app.version` string) in app preferences (key `update_banner_dismissed_version`, not backed up as nothing is); the banner returns only when `app.version` changes to another value that is still newer than the installed one.
- Re-evaluated after every config refresh (F1.1).
- Accessibility: the banner is one container; “Update” and “Dismiss” are 48 dp targets; text wraps at large font sizes.
- Unit test: `UpdateBanner.shouldShow(installed, latest, minVersion, dismissed)` truth table (equal versions, `-debug` suffix, lower, higher, dismissed same/different).
- Owner note: `app.version` is `1.0.8` today, below the Android build `1.2.0`, so the banner stays hidden until the owner raises it at each release (§4 O6).

---

### F3 About & Legal with TMDB attribution (c12)

**Website reference**: footer of every page “This website uses TMDB and the TMDB APIs but is not endorsed, certified, or otherwise approved by TMDB.” (`index.php`); `/about` (`js/pages/about.js`); privacy page “YouTube API Services” paragraph (`js/pages/privacy.js`).
**iPhone**: has `AboutView` (Account and sign-in footer). Next round it changes only the YouTube section text to the one below.
**Android**: build the screen; route `about`; entry points: Account screen row “About & Legal” (icon `Icons.Outlined.Info`, after “Terms of service”), Sign-in screen footer text button “About” (after Terms, Privacy, Help).

Screen (top app bar title “About & Legal”, back arrow “Back”), one scrolling column, max width `Dimens.MaxContentWidth`:

1. Header (one merged accessibility node): the app icon (72 dp, decorative), “WatchWhatWhere” (headlineSmall), “Version <versionName> (<versionCode>)” (Android `BuildConfig`, e.g. “Version 1.2.0 (11)”; iPhone “Version 1.1.0 (42)”).
2. Section heading “Data”:
   - a tappable block: the TMDB logo (content description “The Movie Database (TMDB)”, 16 dp high, aspect kept) above the notice, word for word: **“This product uses the TMDB API but is not endorsed or certified by TMDB.”** Tap opens `https://www.themoviedb.org` (Custom Tab); click label “Open themoviedb.org”.
   - text: “Movie and TV details and images include data from TMDB. Watch links lead to each streaming service's own site or app.”
3. Section heading “YouTube” (only while Watch Rooms is switched on, F14 status):
   - text: “Watch Rooms play videos with YouTube API Services. By using YouTube features in this app you agree to the YouTube Terms of Service.”
   - link row “YouTube Terms of Service” → `https://www.youtube.com/t/terms`
   - link row “Google Privacy Policy” → `https://policies.google.com/privacy`
4. Section heading “Legal & Support”: link rows “Privacy Policy” (`app.privacyPolicyUrl`, default `https://watchwhatwhere.com/privacy`), “Terms of Service” (`app.termsOfServiceUrl`, default `/tos`), “About WatchWhatWhere” (`https://watchwhatwhere.com/about`), “Request Deletion” (signed in: the existing signed-in web handoff to `/delete`, the same as Account's “Delete account”; signed out: plain `https://watchwhatwhere.com/delete`), “Contact Us” (`https://watchwhatwhere.com/contact`).
5. Trademark notice (labelSmall, secondary colour): “All product names, logos and brands are property of their respective owners. Use does not imply endorsement.”

Link rows: leading icon (decorative), title, trailing `Icons.AutoMirrored.Filled.OpenInNew` with content description “Opens in browser” (the Account rows' existing pattern); open with `openWebPage` (Custom Tab), never in a WebView.

Asset: the TMDB logo PNGs come from the iPhone repo `WatchWhatWhere/Assets.xcassets/TMDBLogo.imageset` (154×20, 308×40, 462×60): Android `res/drawable-mdpi/tmdb_logo.png`, `drawable-xhdpi/tmdb_logo.png`, `drawable-xxhdpi/tmdb_logo.png` (copy the files; read-only use of the iPhone repo).

States: none (static). Offline: links still open (the browser shows its own offline page).

---

### F4 Title page actions for signed-out users (c20)

**Website reference**: `render/title.php` `ssrtActionButtons` renders, logged out, the buttons Upvote, Downvote, Add to Watchlist, Mark as Seen, Add to Share List (`title-actions logged-out`); `js/pages/title.js` opens the login modal on a tap without `wwlogged`; the Reviews section always shows “Write a Review” and, with no reviews, “No reviews yet. Be the first to share your thoughts!”.
**iPhone**: already shows Like/Dislike/Watchlist/Seen and “Write a Review” to everyone and sends a signed-out tap to sign-in.
**Android** (`TitleDetailScreen.kt`):

- The action bar shows when the title is loaded and the phone is online, signed in or not (today: `signedIn && isOnline`). Offline it stays hidden as today.
- Signed out it shows the five toggles Like, Dislike, Seen, Watchlist, Share list, all off, enabled, without the rating row (the rating row needs a vote). No tag request is made while signed out (no `tag get`).
- While the first session check runs (startup, or a restore after process death) and an account is remembered on the phone (the bottom bar then shows the signed-in tabs, §1.9), the user is not treated as signed out: the bar shows its progress, the Reviews header has no button and nothing offers sign-in; when the check answers, signed in loads the tags, signed out shows the signed-out buttons. With no account remembered the page is signed out at once.
- An action whose answer comes after the app signed out (F1.3, also when that action's own empty reply signed it out) leaves the signed-out bar all off; its failure Snackbar still shows.
- A tap on any of them while signed out opens `Screen.LoginAndReturn` (the existing `onSignInClick`). After sign-in the app returns to the title, loads the tags, and does **not** perform the tapped action by itself (decision D3).
- TalkBack: signed out, each toggle's state description is “Sign in to use” instead of On/Off, and its click label is “Sign in”.
- Reviews section: always shown (today: only signed in or with reviews). The header button reads “Write a review” and shows signed out too; signed out it opens `LoginAndReturn`. The empty text becomes “No reviews yet. Be the first to write one.” for everyone (today the signed-out variant is “No reviews yet.”).
- The offline rule for signed-in users stays: “You're offline: reviews can be written once you're back online.”

Unit/UI test: a ViewModel test that the signed-out state exposes the action bar model with `requiresSignIn = true` and makes no tag request.

---

### F5 Episodes: open an episode, link back to its series (c13)

**Website reference**: `js/components/mediaCard.js` links an episode card to `/title/<episodeid || id || ...>`; `js/pages/title.js` shows on an episode page the `title-parent-series` link “From: **<series>** — S<season> E<episode>” built from `maintitle` and `episodeinfo`.
**iPhone**: has both (`Episode.titleId`, `seriesLink`). Next round: no change except the title-id order below (equivalent in practice: `id` and `episodeid` are equal in the data).

Data (title JSON, `/jsonc/title/<id>`):
- Series pages: `episodes[]` items `{episodeid, seasonnum, episodenum, name, id, episodeinfo:{id, nama, typa, rating, startYear, poster_path_small?, still_path_small?, wu:[]}}`. The series' own `maintitle` and `episodeinfo` are `{}`.
- Episode pages (`typa` `tvEpisode`): `maintitle: {id, nama, typa, rating, poster_path_small, startYear, wu}` and `episodeinfo: {id, titleid, episodeid, seasonnum, episodenum}`. Example: title 1443950 → `maintitle.id` 8627357 (“True Justice”), S2 E4.
- `maintitle` / `episodeinfo` that are `{}`, missing, or lack a numeric `id` / `seasonnum`+`episodenum` count as absent (decoders must not fail on `{}`: every field optional).

Behaviour:
- **Episode title id** = `episodeid`, else `id`, else `episodeinfo.id` (the website's order). An episode without any id is shown but not clickable.
- **Episode card** (Episodes section): clickable (`Role.Button`, click label “Open episode”), opens that title page. Content description: “Season <s>, episode <e>: <name>” (“Season 2, episode 4: All In”); when the episode has a free watch link (F6.6) “, free” is added.
- **“Part of” row** on a `tvEpisode` page with a usable `maintitle`: right under the title header (above the action bar), full width, min height 56 dp:
  - leading: the series poster (32 × 48 dp, rounded 4 dp; decorative) or `Icons.Outlined.VideoLibrary` when there is no poster;
  - line 1 (primary colour, titleSmall): the series name, or “View series” when the name is blank;
  - line 2 (secondary, bodySmall), only when both numbers exist: “Season <s>, Episode <e>”;
  - trailing chevron (decorative).
  - Tap opens `maintitle.id`. One accessibility node: “Part of <series>, Season <s>, Episode <e>” (without the season part when absent), click label “Open series”.

Unit tests: title-id order; `{}` `maintitle`/`episodeinfo` decode to null; the fixture of title 1443950 decodes `maintitle.id = 8627357`, season 2, episode 4.

---

### F6 “Watch episodes” section (c9)

**Website reference**: live since 2026-12-03 (episode-links-25): `js/pages/title.js` `episodeWatchModel`, `renderEpisodeWatch`, `episodeWatchWu`; server twin `render/title.php` `ssrtEpisodeWatchModel` (lines 542-700). Section order on the site: Where to Watch → **Watch episodes** → Credits → … → Episodes.
**iPhone**: to build. **Android**: build in `TitleDetailScreen` directly after the “Where to Watch” item (before “Episodes”); it also shows when the series has no series-level watch links.

#### F6.1 Data

`episodewatch[]` on series title JSON (missing or `[]` on most titles), each `{episodeid, id, source, viewcost, logo, provider}`; `id` is the episode's watch-link id (`wid`). Example (title 8627357): `{"episodeid":1668068,"id":5223278,"source":"plexfree","viewcost":"free","logo":"https://watchwhatwhere.com/cachedimages/...jpg","provider":"Plex"}`.

#### F6.2 Model (port of `episodeWatchModel`, both apps identical; unit-tested)

1. Valid id (`ewId`): a JSON integer 1 ≤ n < 10^15, or a string of 1-18 digits that is not all zeros; anything else is invalid.
2. Number (`ewNum`): a JSON integer 1 ≤ n < 10^9, or a string of 1-9 digits; else 0.
3. Episodes by id: from `episodes[]`, key `ewId(episodeid)`, first one wins.
4. For each `episodewatch` entry: skip it unless `ewId(episodeid)` and `ewId(id)` are valid, `source` is a non-empty string, and the episode exists in step 3. `viewcost` is lower-cased (`""` when not a string).
5. Group into tiles by `source + "\n" + viewcost`. A tile keeps `source`, `viewcost`, `provider` (first non-empty `provider`, else `source`), `logo` (first non-empty), `rank` = index of `viewcost` in `["free","ads","sub","subscription","plus","rent","buy"]` (999 when absent), and its rows. An episode appears at most once per tile.
6. Row: `episodeid`, `wid` (= entry `id`), `label`, `name` (the episode's `name`, `""` when absent). With `s = ewNum(seasonnum)`, `e = ewNum(episodenum)`: `s > 0` → `S<s>E<e>` (or `S<s>` when `e = 0`); `s = 0` → `Specials E<e>` (or `Specials` when `e = 0`).
7. Rows sort by the key `[s>0?0:1, s, e>0?0:1, e, y>0?0:1, y, episodeid as number]` where `y = ewNum(episode.episodeinfo.startYear)`.
8. Tiles sort by `rank` ascending, then more rows first, then `source`, then `viewcost` (plain string order).
9. `single` = exactly one distinct episode across all tiles.
10. Provider preferences (signed in, `providerPrefs` not empty): stable sort of the tiles by `prio` 0, `show` or no preference 1, `hide` 2 (`renderEpisodeWatch`). Hidden tiles stay, dimmed.
11. No valid entry → no section.

#### F6.3 Link

`https://watchwhatwhere.com/watch/` + standard Base64 (with padding) of the UTF-8 bytes of exactly `{"id":<episodeid>,"wid":<wid>}` (numbers, no quotes, no spaces); the same encoding as `WatchUrl.clickUrl`. `inputs/watch.php` loads the episode's own title JSON, finds `watchurls[].id == wid`, counts the click and redirects to the provider. Open with `openWatchUrl` (external app or browser).

#### F6.4 UI

- Section heading “Watch episodes”.
- **Single episode** (`single`): one line “<label> “<name>”” (without the quoted name when blank), then a wrapping row of provider chips, one per tile: logo (32 dp on the white logo tile, decorative), provider name, cost badge. Chip content description “Watch <label> on <provider>, <cost words>” (+ “, hidden in your preferences”). Tap opens that tile's row link.
- **Several episodes**: a horizontal row of tiles in the style of the existing `StreamingLogo` (72 dp wide, logo 64 dp on the white tile, cost badge at the top), with “<n> episode” / “<n> episodes” under the logo. Tile content description “<provider>, <cost words>, <n> episodes” (+ hidden), click label “Show episodes”. Tap opens a modal bottom sheet:
  - title “<provider>”, subtitle “<Cost words capitalised> · <n> episodes”;
  - (in the tile description and the subtitle, as under the logo, a tile with one episode says “1 episode”);
  - one row per episode (min 48 dp): “<label> · <name>” (label alone when the name is blank), trailing `OpenInNew` icon (decorative); row content description “<label>, <name>, opens <provider>”; tap opens the link (the sheet stays open).
  - the open sheet (its tile's key) is kept by the page, not by the section in the page's list, so a rotation or process death keeps it open even when the section is off screen, and it never opens by itself; a tile that is gone after a refresh closes it.
- Cost badge text (the website's `getViewcostBadgeText`): `free` and `ads` → “FREE”, `sub` and `subscription` → “SUB”, `plus` → “PLUS”, `rent` → “RENT”, `buy` → “BUY”, anything else → “WATCH”. Colours: `CostBadgeColors.forCost`, with `ads` using the free colours.
- Cost words (accessibility and sheet subtitle): free → “free”, ads → “free with ads”, sub/subscription → “subscription”, plus → “add-on”, rent → “rent”, buy → “buy”, other → “watch”.
- Hidden tiles: alpha 0.35 (the existing hidden-provider look) and “, hidden in your preferences” in the description.

#### F6.5 States

Part of the title page: loading, saved copy and errors are the page's. Signed out: default order. Offline: shown from the saved page; tapping a link opens the browser, which shows its own offline page.

#### F6.6 Free badge on episode cards

The website gives each episode card the “Free” poster badge when that episode has an `episodewatch` entry with `viewcost` exactly `free` (`episodeWatchWu`, `mediaCard.js` `wu.includes("free")`; `ads` does not count). Episode cards in the Episodes section show the existing “FREE” poster badge in that case, and the card's content description gains “, free”.

- An episode's entries are found by its key `ewId(episodeid)`, else `ewId(id)` (`renderEpisodesCarousel`); the entries' key is `ewId(episodeid)`.
- When the title JSON has an `episodewatch` array (also `[]`), only it counts: an episode without entries has no badge.
- When it has none (missing or not an array: a file from before 2026-12-03), the card keeps the episode's own list (`mediaCard.js` `normalize`: the episode's `wu`, else `episodeinfo.wu`) and shows the badge when that list contains the string `free` (`render/title.php` `ssrtEpisodes`, lines 910-920).

---

### F7 Trending without genre filters (c22)

**Facts**: `inputs/gettypejson.php` reads `dumpeddata/type_genre/type_<type>_<genre>_<n>.json`; on 2026-12-06 there are genre files for every browse type except `trend` (0 files; e.g. `movie` 10,861, `free` 1,889, `istoprated` 56). Every genre on Trending therefore answers `{}`.
**iPhone**: hides genres for `trend` (`BrowseSource.supportsGenres`).
**Android**: `BrowseScreen` shows no genre chip row when the type is `trend`; the ViewModel offers no genres for it, and a saved/restored genre selection for `trend` is dropped (the first block of `/jsonc/type/trend` loads). Rule (unit-tested): `supportsGenres(type) = type != "trend"`. Provider title lists keep their genre chips.

---

### F8 Search in Provider Preferences (p3)

**iPhone**: has `.searchable(prompt: "Search providers")` and “No providers match your search.”. **Android** (`ProviderPrefsScreen`):

- A search field under the explanation text: leading search icon (decorative), placeholder and accessibility label “Search providers”, single line, IME action Search (hides the keyboard), trailing icon button “Clear search” while it has text.
- Blank query (after trimming): the screen works as today (cost chips and cost filter).
- Non-blank query: the cost chips are hidden and the list shows matching providers of **all** cost groups, in the screen's existing order. A provider matches when its display name or its `source` contains the query, ignoring case (`Locale.ROOT`) and accents (NFD, combining marks removed).
- No match: the text “No providers match your search.” in place of the list.
- The query survives rotation and process death (`rememberSaveable`).
- Unit test: the filter function (case, accents, source match, blank query).

---

### F9 Provider and production company info header (c17)

**Website reference**: `.htaccess` routes `jsonc/prov/<source>/info` → `inputs/getprovjson.php?num=info` (`dumpeddata/prov/prov_<source>_info.json`, 281 files) and `jsonc/prod/<id>/info` → `inputs/getprodjson.php?num=info` (`prod_<id>_info.json`, about 172k files); a missing file answers `{}`. `js/router.js` loads them together with the title list; `js/pages/provDetail.js` and `js/pages/prodCompany.js` render logo, name, country (companies), a “Website” link and the description.
**iPhone**: to build (ProviderTitleBrowserView, ProductionCompanyView). **Android**: the provider title browse in `ProvidersScreen` and `ProductionCompanyScreen`.

#### F9.1 Data

- Provider info: `GET /jsonc/prov/<source>/info` → `{source, nama, logo, homepage, description}`. Usable only when `source` is a non-empty string (the website's check).
- Company info: `GET /jsonc/prod/<id>/info` → `{id, nama, logo_path, logo_path_small, origin_country, homepage, description}`. Usable only when `id` is present.
- `{}`, an error, or an unusable object → no info (not an error state).
- Same cache policy as the title list next to it (Android: `CachedLoader`/`ResponseCache` keyed by the URL; shown from the saved copy offline). Loaded in parallel with the first title block; the titles never wait for it.

#### F9.2 UI

A header above the genre chips / grid, scrolling with the content:
- Row: logo tile 64 dp (white `LogoTile`, corner 10 dp; provider: `info.logo`, else the config logo; company: `ImageUrls.small(logo_path_small, logo_path)`; no logo → no tile); then a column with:
  - the name (titleLarge, heading): provider `info.nama`, else the config label; company `info.nama`, else the name from navigation. When the company screen had no name from navigation, the top app bar title also becomes `info.nama` (instead of “Production Company”);
  - meta row: company country as the flag emoji of the ISO code plus the upper-case code (“🇺🇸 US”), content description “Country: <country name in the device language>” (`Locale("", code).displayCountry`; no flag for codes that are not two letters A-Z); a “Website” text button with the `OpenInNew` icon when `homepage` is an `http(s)` URL, click label “Open <name>'s website”, opened with `openWebPage`.
- Description (bodyMedium) under the row: collapsed to 4 lines with an ellipsis; a “Show more” / “Show less” text button (48 dp) appears only when the text is longer; the expanded state survives rotation. Blank-line paragraph breaks are kept. `*words*` (single asterisks around text without a line break) is shown in italics without the asterisks; nothing else is interpreted (no links).
- Every missing field is left out; with no info at all the screen looks as today.
- The header is the first item of the scrolling content in every state: above the genre chips (provider) and the grid, and above the loading indicator, the empty state or the first-page error, which then fill the rest of the screen under it. Pull to refresh and Retry of the first page also load the info again (a failed reload keeps the header shown).

Unit tests: info parsing (`{}`, missing `source`/`id`), the italics renderer, flag from code.

---

### F10 My custom lists: remove, privacy, share link, empty, copy in, reorder (c11, c7)

**Website reference**: `js/pages/profile.js` Share Lists tab (default share list select, privacy select, Share button, Rename, Empty, Delete, Copy From, drag reorder, remove ×); server `inputs/getdata.php` `putData::userlist`, `delData::userlist`, `getData::userlist`.
**iPhone**: removes items by swipe/context menu; the rest is to build. **Android**: `ListsScreen` (Lists tab > Lists) and its list detail.

#### F10.1 Endpoints (all `POST inputs/getdata.php`, signed in, CSRF; empty reply → F1.3)

| Action | Fields | Reply |
| --- | --- | --- |
| Lists | `func=userlist do=get dowhat=getlists` | `{"lists":[{id,nama,privacy,hash,updated_at}]}` (by name) or `[]` |
| Items | `func=userlist do=get dowhat=getitems listid` | `{"items":[{id,nama,startYear,poster_path_small,poster_path,wu?}]}` in list order; hidden titles already left out |
| Remove | `func=userlist do=del dowhat=delitem listid titleid` | `{"success":true}` |
| Add (Undo only) | `func=userlist do=put dowhat=additem listid titleid` | `{"success":true}` or `{"success":false,"error":"List not found"}` |
| Privacy | `func=userlist do=put dowhat=updateprivacy listid privacy` (`private`, `link` or `public`; anything else becomes `public` on the server, so always send one of the three) | `{"success":true}` |
| Empty | `func=userlist do=del dowhat=emptylist listid` | `{"success":true}` |
| Copy in | `func=userlist do=put dowhat=copyitems listid source` (`watchlist`, `seen`, or a list URL/hash) | `{"success":true,"count":<added>}`; errors “List not found”, “Invalid list URL”, “List not found or is private” |
| Reorder | `func=userlist do=put dowhat=reorderlist listid order` (`order` = JSON array of title ids; position = index) | `{"success":true}`; errors “Invalid order”, “List not found” |

Create, rename, delete and the default share list are unchanged. Every accepted change counts as `ProfileChange.LISTS` (Android `ProfileRepository.changes`) so the other screens reload.

#### F10.2 Remove a title (c11)

- List detail grid: a long press on a poster opens a menu anchored to it with “Open” and “Remove from “<list>””; TalkBack custom action “Remove from list” on each card (iPhone: swipe and context menu “Remove from List”, as today).
- Remove is immediate: the card leaves the grid, `delitem` is sent, and a Snackbar says “Removed “<title>” from “<list>”.” with the action “Undo” (long duration).
  - Undo → `additem`, then `reorderlist` with the full order from before the removal (F10.7), and the card is back in its place. Undo failure → Snackbar “Couldn't put it back. <message>”, and the list reloads.
  - `delitem` failure → the card comes back; Snackbar “Couldn't remove it. <message>”.
  - A reload of the list on its way when a removal, its Undo or a new order (F10.7) is sent (pull to refresh, a change made on another screen) is dropped and asked again once the site has answered; one asked for while such a change is on its way waits for its answer (the progress shows meanwhile). A reply the site built before the change never replaces the grid.
- Empty list text (both apps; replaces “Add titles to it from a title's page.”): title ““<list>” is empty”, message “Star it as your share list, then tap Share list on a title's page. You can also copy in titles from your watchlist, seen list or another list.”, buttons “Copy titles in” (F10.6) and, when it is not the share list, “Make it my share list” (`setdefaultshare`, existing).

#### F10.3 Where the actions are

- List row (Lists tab > Lists): keep the star toggle (share list) and replace the rename and delete icons with one overflow button (⋮, content description “More options for “<list>””). Menu: “Share link…”, “Who can see it…”, “Rename…”, “Copy titles in…”, “Empty list…”, “Delete list…”. Row text unchanged (“<privacy label>” or “<privacy label> · Share list”).
- List detail top bar: action “Share link” (`Icons.Filled.Share`) and overflow “More options” with: “Who can see it…”, “Rename…”, “Copy titles in…”, “Reorder” (2 or more titles), “Empty list…” (1 or more), “Open public page” (privacy `link` or `public`; opens F11.3), “Delete list…”, and the checkable “Use as share list”.
- Lists tab root top bar: action “Community Lists” (`Icons.Outlined.Public`) opening F11.2; on the Watchlist and Seen sub-tabs also the share action of F11.6.

#### F10.4 Who can see it (privacy)

- Dialog title “Who can see “<list>”?”; radio options (label, then supporting text):
  - “Private (only you)” — “Only you can see it.”
  - “Anyone with the link” — “Not listed in Community Lists. Anyone you send the link to can open it.”
  - “Public” — “Listed in Community Lists and on your public profile.”
- “Save” / “Cancel”. Save sends `updateprivacy`. Success Snackbar: private “Only you can see “<list>” now.”, link “Anyone with the link can see “<list>” now.”, public ““<list>” is public now.”. Failure “Couldn't change who can see it. <message>”.
- Facts behind the texts: Community Lists and public profiles show only `public` lists with at least one title (`getpubliclists.php`, `getpublicprofile.php`); a list page opens `link` and `public` lists and refuses `private` (“This list is private”).
- New lists keep the default “Private (only you)” (decision D5).

#### F10.5 Share link and empty list

- **Share link**, privacy `link` or `public`: system share sheet, `EXTRA_TEXT` = `https://watchwhatwhere.com/list/<hash>`, `EXTRA_SUBJECT` = “<list> - WatchWhatWhere”, chooser title “Share link”.
- Privacy `private`: dialog title ““<list>” is private”, text “Only you can see it. Change who can see it to share the link.”, buttons “Who can see it…” (opens F10.4) and “Cancel”.
- No `hash` (not expected): Snackbar “This list has no link yet. Pull to refresh and try again.”
- **Empty list**: dialog “Empty “<list>”?”, text “All titles are removed from the list. The list itself stays.”, buttons “Empty” (error colour) and “Cancel”. Success Snackbar ““<list>” is now empty.”; failure “Couldn't empty the list. <message>”.

#### F10.6 Copy titles in

- Dialog title “Copy titles into “<list>””, radio options: “From your watchlist” (`source=watchlist`), “From your seen list” (`source=seen`), “From another list's link” (shows a text field “List link”, placeholder “watchwhatwhere.com/list/…”).
- The link field accepts a full URL or a bare hash. The server does `preg_replace('/[^a-f0-9]/', '', basename($source))`, which would turn a query string into hex junk (`…/list/abc?x=1` → `abc1`), drop upper-case hex, and treat the bare words `watchlist` / `seen` as *your own* lists. So the app extracts the hash itself and sends only that as `source`: trim; cut everything from the first `?` or `#`; remove trailing `/`; take the text after the last `/`; lower-case it. Client checks: empty field → “Paste a list link.”; the extracted segment is not `^[a-f0-9]+$` → “That isn't a list link.” (this also refuses `…/user/<hash>/watchlist` and `/seenlist` links: someone's watch or seen list cannot be copied, the endpoint only reads `/list/<hash>` lists).
- “Copy” (progress in its place while running, accessibility “Copying”) / “Cancel”. Result Snackbar: count 1 → “Copied 1 title into “<list>”.”; count n > 1 → “Copied <n> titles into “<list>”.”; count 0 → “No new titles to copy.”; refusal → the site's text (“List not found or is private”, “Invalid list URL”).
- The chosen option and the link text survive rotation and process death.
- From a public list page (F11.3), signed in: overflow “Copy to one of my lists…” → a picker dialog “Copy into which list?” listing the user's lists (`getlists`) → `copyitems(listid, source = <that page's hash>)`, same result texts; while it runs, the chosen list shows progress (accessibility “Copying”) and nothing can be picked. No lists → text “Create a list first in the Lists tab.” and “OK”.

#### F10.7 Reorder

- “Reorder” switches the list detail to a full-screen mode: top bar title “Reorder”, navigation icon ✕ “Cancel”, action “Done”.
- Rows (min 64 dp): drag handle (`Icons.Filled.DragHandle`, content description “Drag to move “<title>””), poster 40 × 60 dp (decorative), title and year, overflow ⋮ “Move options for “<title>”” with “Move to top”, “Move up”, “Move down”, “Move to bottom” (disabled where they do nothing). Each row also has these four as TalkBack custom actions.
- Dragging: press and drag on the handle; rows swap as the dragged row passes their middle; the list scrolls when the finger nears its top or bottom edge (Android: `detectDragGestures` on the handle in a `LazyColumn`; iPhone: `List` `.onMove` in edit mode).
- “Done” with a changed order: one `reorderlist`; progress replaces Done; success → back to the grid, Snackbar “Order saved.”; failure → stay, Snackbar “Couldn't save the new order. <message>” with “Retry”. Unchanged order: just leave the mode.
- ✕ or Back with changes: dialog “Discard the new order?”, “Discard” / “Keep editing”.
- Restored after process death, the list's titles load again with the edited order kept: “Done” is disabled until they are loaded; if they fail, `ErrorScreen` with “Try Again” replaces the rows (the order stays); ✕ or Back before the titles are shown ask “Discard the new order?”.
- **Order sent**: the shown titles in their new order, followed by the ids the server returned that the app does not show (adult filter), in their original relative order. (The server's `getitems` already leaves out hidden titles; their stored position stays.) The edited order and the list id are kept in `SavedStateHandle`.

#### F10.8 Tests

Field maps of every action; the reorder order with hidden ids; the order restored by Undo; copy-in result texts and link checks; privacy labels and Snackbar texts.

---

### F11 Community Lists, list pages, public profiles, public watch/seen lists (c3)

**Website reference**: nav item “Lists” (`index.php`); routes `/lists`, `/list/<hash>`, `/user/<hash>`, `/user/<hash>/(watchlist|seenlist)` (`js/router.js`, `.htaccess`); pages `js/pages/lists.js`, `list.js`, `userProfile.js`, `router.js handleUserList`; server `inputs/getpubliclists.php`, `inputs/getpublicprofile.php`, `getdata.php getData::viewlist` (line 1102) and `viewuserlist` (line 1207). The site links profiles from list owners and from your own profile, not from review authors (so the apps don't either).
**iPhone**: to build. **Android**: build the four screens (routes in §1.9).

#### F11.1 Endpoints (no sign-in needed for any of them)

| Endpoint | Request | Reply |
| --- | --- | --- |
| Community lists | `POST inputs/getpubliclists.php` `page=<n>` (from 1) | `{"success":true,"lists":[{nama,hash,updated_at,item_count,owner:{name,picture,hash}}],"total","page","pages"}`; 30 a page; only `public` lists with at least one title, most recently updated first. Failure `{"success":false,"error":"Server error"}` |
| Public profile | `POST inputs/getpublicprofile.php` `hash=<user hash>` | `{"success":true,"name","picture","hash","watchlistPublic","seenlistPublic","watchCount","seenCount","lists":[{nama,hash,updated_at,item_count}]}`; errors `{"error":"Missing user hash"}`, `{"error":"User not found"}`, `{"success":false,"error":"Server error"}` |
| List page | `POST inputs/getdata.php` `func=viewlist do=get hash=<list hash>` | `{"success":true,"list":{nama,owner,ownerHash,privacy},"items":[item]}`; errors `{"success":false,"error":"Missing hash" / "List not found" / "This list is private"}` |
| Public watch/seen list | `POST inputs/getdata.php` `func=viewuserlist do=get hash=<user hash> listtype=<watchlist or seenlist>` | `{"name","items":[item],"updated":<unix or null>}`; errors `{"error":"Invalid request" / "User not found" / "This list is private"}` |

`item` = `{id, nama, startYear, poster_path_small, poster_path, wu?:[viewcost...], owner_vote?:"up"|"down", owner_list?:true, owner_seen?:true, owner_review?:true}`; `owner_list`/`owner_seen` are sent only when the owner's watch/seen list is public.
`picture` is a site-relative path (`/uploads/profiles/<id>.jpg?v=<mtime>`, made absolute with `https://watchwhatwhere.com`), an absolute provider URL, or `""` (show the initial letter on an accent circle).
An empty reply from `viewlist`/`viewuserlist` is “unavailable”, never “signed out” (§1.3).
Not stored on the phone (memory only); offline → the error state with Try Again. All title items go through the adult filter (§1.8).

#### F11.2 Community Lists (route `community_lists`)

- Top app bar “Community Lists”; first item the text “Discover curated lists shared by the WatchWhatWhere community”.
- One card per list: list icon (decorative); list name (titleSmall, 2 lines, “Untitled List” when blank); meta “<n> title” / “<n> titles” and “· <age>” (left out when `updated_at` is 0, as `lists.js` does; the accessibility text then has no “updated” part) where age is “just now” (under 60 s), “<m>m ago”, “<h>h ago”, “<d>d ago” (under 7 days), else “MMM d, yyyy” (the website's `formatDate`); an owner chip (avatar 24 dp + name; “User” when blank) that opens the public profile when `owner.hash` is not empty.
- Card tap opens the list page. Accessibility: one node “<name>, <n> titles, updated <spoken age>, by <owner>”, default action opens the list, custom action “View <owner>'s profile”. The spoken age is the age in whole words, so TalkBack/VoiceOver don't read the “m” of “5m ago” as metres: “just now”, “1 minute ago” / “<m> minutes ago”, “1 hour ago” / “<h> hours ago”, “1 day ago” / “<d> days ago” (same thresholds), else the date.
- Paging: page 1, then the next page when the last 5 cards come into view, until `page >= pages`; `LoadMoreFooter` for a failed next page. Pull to refresh reloads page 1; when it fails, the lists shown stay (and still page on) and a Snackbar says “Couldn't refresh the lists. <message>” (§1.4; for the site's `success:false` “Couldn't refresh the lists. Please try again later.”).
- Empty: title “No public lists yet”, message signed in “Be the first to share one: make a list public in the Lists tab.”, signed out “Be the first to share one: sign in and make a list public.”
- First-page failure: `ErrorScreen` with the message (`success:false` → “Couldn't load the lists. Please try again later.”) and Try Again.

#### F11.3 List page (route `list/{hash}`)

- Top app bar: the list name once loaded (“List” before); actions “Share link” (`https://watchwhatwhere.com/list/<hash>`, subject “<list> - WatchWhatWhere”) and, signed in, overflow “Copy to one of my lists…” (F10.6).
- Header: name (headlineSmall, heading) and “by <owner> · <n> title(s)” where the owner is a link to the public profile when `ownerHash` is not empty; `n` counts the items shown.
- Poster grid (existing `PosterCard` style), tap opens the title. Badges on each card: “FREE” when `wu` contains `free`; owner badges in a row at the bottom-left of the poster (small round icons): `owner_vote` up (thumb up, `ThumbUpGreen`), down (thumb down, `ThumbDownRed`), `owner_list` (bookmark), `owner_seen` (eye), `owner_review` (rate review). Card content description: “<title> (<year>)” + “, free” + one phrase per badge: “<owner> liked this”, “<owner> disliked this”, “<owner> wants to watch this”, “<owner> has seen this”, “<owner> reviewed this”.
- Empty: “This list is empty.”
- Refusal (`success:false`): title “List not available”, message = the site's text (fallback “This list could not be found or is private.”).

#### F11.4 Public profile (route `user/{hash}`)

- Top app bar: the name once loaded (“Profile” before); action “Share link” (`https://watchwhatwhere.com/user/<hash>`, subject “<name> - WatchWhatWhere”).
- Header: avatar 96 dp (photo or initial), name (headlineSmall, heading). When `hash` is the signed-in user's own `myinfo.hash`: an “Edit profile” button under the name (F12).
- Section “Lists” (only if `watchlistPublic` or `seenlistPublic`): rows “Watch List” / “Seen List”, each with “<n> title(s)” (`watchCount`, `seenCount`), opening F11.5.
- Section “Shared Lists” (only if `lists` is not empty): one row per list: name (“Untitled” when blank), “<n> title(s) · MMM d, yyyy” (date left out when `updated_at` is 0), opening F11.3.
- Nothing public: lock icon, title “No public content”, message “This user hasn't shared any public lists yet.”
- `{"error":...}`: title = the site's text (“User not found”); network → `ErrorScreen`.

#### F11.5 Public watch list / seen list (route `user/{hash}/{listType}`)

- Top app bar “Watch List” or “Seen List”.
- Header: “by <name> · <n> title(s)” (name links to the profile; “User” when blank) and, when `updated` is set, “Last updated MMM d, yyyy”.
- Grid and badges as F11.3 (owner = `name`).
- Empty: “This list is empty”. Refusal: title = the site's text (“This list is private”, “User not found”, “Invalid request”).

#### F11.6 Share your own watch list / seen list

- Needs `myinfo.hash`, `watchprivacy`, `seenprivacy` from the session check (Android: add `hash`, `watchPrivate`, `seenPrivate` to `UserInfo`; `"0"` means private, absent or anything else public).
- Lists tab, Watchlist or Seen sub-tab, `hash` known: top bar action Share (“Share your watch list” / “Share your seen list”).
  - Public: share sheet, `EXTRA_TEXT` `https://watchwhatwhere.com/user/<hash>/watchlist` (or `/seenlist`), subject “<user name>'s Watch List - WatchWhatWhere” / “<user name>'s Seen List - WatchWhatWhere”.
  - Private: dialog “Your watch list is private” (“Your seen list is private”), text “People who open the link see “This list is private”. Make it public in Edit profile to share it.”, buttons “Edit profile” and “Cancel”.
- Account screen row “Your public profile” opens `user/<own hash>` (F12.4).

#### F11.7 Tests

Parsers for the four replies (success, each error shape, `[]`/missing fields), the age formatter, owner badge phrases, the adult filter on items, the empty-reply rule for public funcs.

---

### F12 Edit profile and the welcome step (c8)

**Website reference**: `js/pages/profile.js` Profile tab (`saveProfile`), `js/pages/welcome.js` (`WelcomeModal`), `js/auth.js` (`is_new` → welcome); server `getdata.php getData::profile` `getprofile` (line 1818) and `updateprofile` (line 1846), `getData::login` (`is_new`, consumed on the first fetch, lines 1403-1405).
**iPhone**: to build (it matters most there: Sign in with Apple accounts have no website login, so the app is the only place they can change their name or list privacy). **Android**: build.

#### F12.1 Endpoints (signed in; empty reply → F1.3)

- `POST getdata.php func=profile do=get dowhat=getprofile` → `{"success":true,"profile":{"email","userid", every users_data row such as "name","profilename","fixedname","watchprivacy","seenprivacy","emailoptin","defaultshare","provider","avatar_image", and "custom_picture"?, "provider_picture"?}}`.
- `POST getdata.php func=profile do=get dowhat=updateprofile` (note `do=get`: the site handles it in `getData`) with:
  - `profilename` (always sent): trimmed, tags stripped, cut to 100 characters by the server; empty → error “Name cannot be empty”;
  - `watchprivacy`, `seenprivacy`, `emailoptin`: `"1"` or `"0"` (anything but `"1"` is stored as `"0"`);
  - `profileimage` (only when a new photo was chosen): Base64 of the image bytes, no `data:` prefix needed; decoded size at most 512,000 bytes; JPEG, PNG, GIF or WebP.
  - Success: the same reply as `getprofile`. Refusal: `{"success":false,"errors":[...]}` with “Name cannot be empty”, “Invalid image data”, “Image must be under 500KB”, “File is not a valid image”, “Image must be JPEG, PNG, GIF, or WebP”, “Failed to save image”. A refusal can still have saved other fields (the server saves field by field); the next successful Save sends every field again, so nothing is lost.
- Absent values mean: `watchprivacy` and `seenprivacy` public (`"1"`), `emailoptin` subscribed (`"1"`) — what `profile.js` shows.
- Public watch/seen lists are visible at `/user/<hash>/…` unless the value is `"0"` (`viewuserlist`).

#### F12.2 Edit profile screen (route `edit_profile`)

Top app bar “Edit profile” (a heading), back arrow; action “Save” (text button; enabled when something changed, the name is not blank, no photo is being prepared and the phone is online (§1.4); progress indicator in its place while saving, accessibility “Saving”). The fields can't be changed while a Save runs. Back (the arrow and the system Back) with unsaved changes → dialog “Discard changes?”, “Discard” / “Keep editing”. While a Save runs, Back does nothing (the arrow is disabled) until the site answers: leaving would cancel the request half sent, while the site may keep part of it, and lose “Saved.” and the session check.

Content (max width `Dimens.MaxContentWidth`):
1. Photo: avatar 96 dp (the newly picked photo, else `custom_picture`, else `provider_picture`, else the initial); button “Change photo” (photo picker, images only; a progress indicator over the avatar while the photo is prepared, F12.3); text “Your photo is shown with your reviews and lists.”; errors appear under it (F12.3's error, a polite live region). The new photo is sent with the next Save.
2. “Display name”: single-line field, at most 100 characters as the site counts them (code points; line breaks and tabs become spaces), counter “<n>/100” from 80 (accessibility “<n> of 100 characters”), placeholder “Enter your display name”; while the name is blank the field shows the error “Name cannot be empty.” and Save is disabled. The keyboard's Done action only closes the keyboard.
3. “Email”: read-only field with the account email; supporting text “Signed in with <Provider>” (capitalised) when `provider` is known (the profile's `provider`, else the session's `myinfo.provider`). An address ending in `@apple.user`, `@ms.user` or `@discord.user` (the placeholders `getuser.php` stores for a Sign in with Apple, Microsoft or Discord account that shared no email; compared without case) is not shown; the field is left out and only the supporting text remains.
4. Heading “List privacy”; text “Control who can see your lists. Public lists are visible to anyone with the link.”; switch rows “Watch List” and “Seen List”, each with the state text “Public” or “Private” (switch on = public); accessibility “Watch List, public” / “Watch List, private”.
5. Heading “Email preferences”; switch row “🍿 Keep me in the loop! Latest picks, new features, and exclusive offers” with the state text “Subscribed” / “Not subscribed”; accessibility without the emoji (“Keep me in the loop! Latest picks, new features, and exclusive offers, subscribed”). Each switch row is one accessibility item and the whole row toggles it (at least 48 dp high).
6. Link row “See your public profile” → `user/<hash>` (when the hash is known).

Behaviour:
- Opening loads `getprofile` (whole-screen progress; failure → `ErrorScreen` + Try Again). The name starts as `profilename`, else `name`, else the signed-in user's name.
- Save sends one `updateprofile` with every field (and `profileimage` when a photo was picked). Success → Snackbar “Saved.”, the form takes the reply's values, and the session is checked again (`checkSession`) so the Account header shows the new name and photo (photo URLs carry `?v=<mtime>`, so no stale cache).
- Refusal → Snackbar with the server's errors joined by “, ”; the form keeps the user's edits (and the picked photo) so the user can fix and save again. Network failure → the network message; edits kept.
- Form fields survive rotation and process death (`SavedStateHandle`); a picked photo survives rotation but not process death (decision D8). A photo picked while the profile is still loading is kept: when the system closed the app while the photo picker was open, the picker answers as the screen comes back, before the profile has loaded again; the loaded form (also after a failed load and Try Again) shows that photo, or F12.3's error, and Save sends it.
- The screen belongs to the account that opened it: when that account signs out (or its session ends) or another account signs in, its data and draft are dropped and the screen closes. While the first session check is out (a restore after process death) it shows a progress indicator. Offline when it opens → the network error with Try Again, retried by itself when the connection comes back.
- Coming back to your own public profile (F11.4) after a Save that changed the name, photo or list privacy reloads it in place.

#### F12.3 Photo processing (both apps the same; unit-tested with a fake encoder)

1. Read the picked image (Android: `ActivityResultContracts.PickVisualMedia(ImageOnly)`, content URI; no permission).
2. Apply the EXIF orientation (Android: platform `android.media.ExifInterface(InputStream)`, API 24+; no new library).
3. Scale so the longer side is 512 px (never upscale).
4. Encode JPEG at quality 85, then 75, 65, 55, 45 until the result is at most 500,000 bytes; if still too big, scale to 384 px and repeat once; if still too big or the image can't be decoded → error “This photo can't be used. Please choose another.”
5. `profileimage` = Base64 (no line breaks) of the JPEG bytes. Done off the main thread.

#### F12.4 Account screen additions

- First rows: “Edit profile” (subtitle “Name, photo, list privacy and emails”, icon `Icons.Outlined.Edit`) and “Your public profile” (subtitle “What others see”, icon `Icons.Outlined.Person`; hidden when `myinfo.hash` is unknown).
- “About & Legal” after “Terms of service” (F3).

#### F12.5 Welcome step

- When the session check reply has `myinfo.is_new == true` (the server returns it only on the first fetch after the account was created, then deletes the flag), `AuthRepository` marks a welcome as pending for that account (memory only; if the process dies before it shows, it is not shown — decision D9).
- Which sign-ups reach the app with the flag (site behaviour, not a bug to fix in the app): the flag is per account (`users_data.is_new_user`) and the first `func=login` of *any* client consumes it (`getData::login`, lines 1402-1405).
  - Only the native sign-ins, whose `func=login` the app sends itself, get it: Google through Credential Manager on Android (the sign-in reply itself carries `is_new`) and Sign in with Apple on the iPhone.
  - Every sign-up through the website sign-in page `/app-login` loses it before the app's session check after the ticket redeem. Facebook and Microsoft finish with the website's own `func=login` call in the browser (`js/app-login.js` for Facebook, `js/auth.js` on the MSAL redirect for Microsoft). Google and Discord (Google on the iPhone, and on Android the website fallback when the phone has no Google sheet) finish in server callbacks: `index.php` 1184-1192 runs `inputs/google_callback.php` or `discord_callback.php`, which answers 302 to `/app-login`. That navigation started on accounts.google.com or discord.com, so the browser leaves out the SameSite=Strict `loginname` cookie and the page is rendered signed out with its buttons. Its session re-check (`js/app-login.js` 104-116, the site's commit f7532574) then POSTs `func=login do=get`, which consumes the flag.
  - So new accounts made through `/app-login` (Google on the web, Microsoft, Facebook, Discord) never show the app's welcome step. The apps still read `is_new` from every session reply and sign-in reply, so the step appears whenever the site does send it. Changing this needs a server change (owner option O13).
- Shown once, as a modal bottom sheet over the current screen, after the sign-in navigation has finished:
  - decorative “🎬”, title “Welcome to WatchWhatWhere!”, text “Let's set up your profile — you can change this anytime”;
  - avatar preview and “Add photo” (F12.3);
  - “Display name” field, prefilled with the account name, placeholder “What should we call you?”;
  - checkbox, checked by default as on the website: “🍿 Keep me in the loop! Send me the latest picks, new features, and exclusive offers”;
  - buttons “Get started” (filled) and “Skip for now” (text).
- “Get started” sends `updateprofile` with `profilename` (blank → “User”, the website's behaviour), `emailoptin`, and `profileimage` when picked (no privacy fields, like the website). Button text “Saving…” while it runs. It is disabled while offline and while a picked photo is being prepared (§1.4). “Skip for now” always works, also while Get started runs, as on the website (`welcome.js` `save()` disables only its own button); so do swipe down and Back. Closing the sheet during the save doesn't cancel the request: it finishes in the background and its result is handled the same. When it ends, the sheet closes (if it is still open) whatever the result; on failure the app-wide Snackbar “Couldn't save your profile. You can change it any time in Account > Edit profile.”; on success the session is checked again. If the account signs out, or another one signs in, before the request ends, the result is dropped: no Snackbar, no session check.
- “Skip for now”, swipe down or Back close it without a request (during a save, without stopping the one under way). It never comes back for that account on this phone.
- Fields survive rotation.

#### F12.6 Not in this round

The avatar builder (`avatar_settings`, `/img/templateavatars/avatars.json`) stays website-only (decision D10). Rooms show the avatar image set on the website, else the default avatar (`rooms.php getauth`).

---

### F13 Unmatched titles (c10)

**Website reference**: `/unmatched` (`js/pages/unmatched.js`), linked from the intro page (“Unmatched – Titles not yet in our catalog”); `.htaccess` `jsonc/unmatched/<n>` → `dumpeddata/unmatched/unmatched_<n>.json`; `mobileconfig.json` `unmatchedTitles` (offset size 100). The website has no provider filter.
**iPhone**: to build. **Android**: route `unmatched`, entry “Unmatched Titles” chip on Home.

#### F13.1 Data

- `GET https://watchwhatwhere.com/jsonc/unmatched/<offset>` → JSON array of up to 100 `{title, releasedate, source, pageurl, actors:[...], description, imageurl, viewcost}` (static files at offsets 0, 100, 200, …; about 72,000 entries on 2026-12-06). Past the end: HTTP 404.
- Paging: offset 0; after a page of `n` items the next offset is `offset + n`; stop when `n < 100`, on HTTP 404, or on `[]`.
- Provider name and logo come from the config's `content.providers` (`source` → `label`, `logo`); every unmatched source (31 on 2026-12-06) is in it. The apps do not download `/jsonc/unmatched/providers` (the website's 1 MB `providers.json`; decision D11). Unknown source → the source id as name, no logo.
- Same caching as Browse (each page by URL in the response cache; saved-copy banner when shown offline).

#### F13.2 Screen

- Top app bar “Unmatched Titles”; first item the text “Watch links that haven't been matched to a title in our database yet.”
- Poster grid (`PosterGridColumns`): the poster (`imageurl`, from the provider's own host; placeholder when missing or failing; an `http://` URL is loaded as `https://`, because the app allows HTTPS only (`network_security_config.xml`, `cleartextTrafficPermitted="false"`): on 2026-12-06 5,386 entries, all on `images2.vudu.com`, have `http://` poster URLs and that host serves the same images over HTTPS; 7,019 entries have no `imageurl`), the cost badge at the top-left (F6.4 badge texts), the provider logo (20 dp on a white circle, decorative) at the bottom-right, title (2 lines; “Untitled” when blank), year (the first 4-digit group of `releasedate`).
- Card content description “<title>, <year>, <cost words> on <provider>”.
- Infinite scroll with `LoadMoreFooter` for a failed next block; pull to refresh reloads from offset 0. When it fails, the titles shown stay (and still page on) and a Snackbar says “Couldn't refresh the titles. <message>” (§1.4).
- Empty first page: “No unmatched titles right now.” First-page failure: `ErrorScreen`.

#### F13.3 Detail sheet

Tap a card → modal bottom sheet: poster (120 dp wide), title (titleLarge), year and cost badge, provider logo and name, description, “Cast: <a>, <b>, …” (non-blank names), and a filled button “Watch on <provider>” (`OpenInNew` icon) that opens `pageurl` with `openExternal`. The button is shown only for `https` URLs. (Unmatched links go straight to the provider, as on the website; there is no `/watch` redirect for them.)

The open sheet survives rotation and process death: the screen keeps the entry itself (Android: `rememberSaveable` with a saver of its fields), not only its key, so after process death the sheet comes back with the screen at once although the list starts again from offset 0, and it never opens by itself when the user later scrolls to that block.

#### F13.4 Content rule

Unmatched entries have no title id, so the adult filter cannot apply. An entry is left out when its title or description contains, as a whole word and ignoring case, one of: `porn`, `porno`, `pornographic`, `erotic`, `erotica`, `softcore`, `hentai`, `xxx` (decision D12). Unit-tested (including that “Super Bowl XXX” is left out and “Nude on the Moon” is not — the list is deliberately short).

---

### F14 Watch Rooms (c2)

**Website reference**: nav “Rooms” (`index.php`), routes `/rooms` and `/rooms/<hash>` (`.htaccess`, `js/router.js`), pages `js/pages/rooms.js` (list, create) and `js/pages/room.js` (room client), REST `inputs/rooms.php`, live counts `inputs/room_counts.php`, YouTube helper `inputs/youtube.php`, WebSocket server `ws_server.py` (run by the server's process manager with `/usr/bin/python3`, websockets 15.0.1) behind Apache `RewriteRule ^websocket$ ws://127.0.0.1:8766/ [P,L]`. The `rooms` block of `mobileconfig.json` describes the protocol but differs from the server in places (Appendix B notes); **this spec follows `ws_server.py`**.
**iPhone**: to build. **Android**: build (Rooms tab, routes `rooms` and `room/{hash}`).

**Status (owner, 2026-12-07): hidden.** Android has the code, but switches it off with `Features.watchRooms = false`: no Rooms tab, no `rooms` or `room/{hash}` route, no “YouTube” section in About & Legal, and the smoke test's Rooms check is skipped. Its build package was stopped before its final checks; the state it reached is also on the branch `wip/android-rooms`. Reason: Rooms is the only place the app would play YouTube inside the app (trailers open in YouTube), and it has never been tried on a real phone. Switch it on only after the device checks below (F14.0) pass on a phone. The iPhone round does not build Rooms unless the owner asks for it.

#### F14.0 Feasibility verdict: yes, without any server change

A native app with the site's session cookie can list, create, join and use rooms exactly like the website:

1. **Token flow works with the app's session.** `rooms.php` resolves the user from the session cookie (`new UserInfo(null)`, the same code path `getdata.php` uses for the app today) and requires only the double-submit CSRF header, which the app's `CsrfInterceptor` already sends on every POST. `getauth` (signed in) and `getguestauth` (anyone) write a one-time token file (`/var/www/html/secure/watchwhatwhere.com/wstokens/<32 hex>.json`) and return the token in the JSON reply.
2. **No Origin, Host or cookie check on the socket.** `websockets.serve(handler, '127.0.0.1', 8766, max_size=2**20, process_request=...)` passes no `origins=` list (websockets 15 then accepts any or no `Origin`), checks no host, and never reads cookies; `process_request` only answers `/room_counts`. Apache proxies `wss://watchwhatwhere.com/websocket` with `RewriteCond %{HTTP:Upgrade} websocket` + `Connection: upgrade`, which OkHttp sends. Authentication is the first message `{"type":"auth","token":...}`; `verify_token` accepts a 32-hex token whose file exists and is at most 60 s old, and deletes it (one use).
3. **The protocol is plain JSON text frames** with documented types and server-side permission checks (Appendix B); nothing in it depends on a browser.
4. **Playback uses the YouTube IFrame Player** on the website; the apps use the same player in a WebView/WKWebView page whose origin is `https://watchwhatwhere.com` (Appendix C), so the embed sees the same origin and referrer as on the website.

Things to confirm on a device in the implementation stage (not server changes): the WebSocket upgrade through Cloudflare from OkHttp (the app's HTTP requests already pass Cloudflare), and that YouTube accepts the embed from the WebView page (if YouTube refused it the player shows its own error and the guard of F14.10.6 keeps the room's queue safe).

What the server does **not** have, and how the apps cope (no server change needed to ship; owner options in §4): there is no endpoint to report a chat message, so reports go through the contact page with copied details plus local hiding (F14.14); `/inputs/room_counts.php` and `rooms.php` are enough for the list.

#### F14.1 Concepts

- **Room**: `hash` (12 lowercase hex from `createroom`; the server accepts 1-64 lowercase hex), name (`nama`), description, privacy `public` | `private` (private rooms need a password to join), host mode, owner.
- **Roles** (per room, stored in `users_rooms_members`): owner (the creator), moderator (`ismod`), approved host (`ishost`), member, plus guests (not stored; ids `guest_<16 hex>`). Ranks used by moderation: owner 3, mod 2, host 1, member 0. A member row can also be muted (`ismuted`) or banned (`isbanned`).
- **Host modes**: `anyone` (“Anyone can control playback”: every signed-in member can queue and the person who starts a video becomes the active host), `hostonly` (“Anyone can host, host controls”: everyone can queue; the current active host stays until they leave), `approved` (“Only approved hosts”: only the owner, approved hosts and mods can queue and play a queue item, and they are preferred as active host; see the temporary-host rule below).
- **Active host**: the one member whose player drives everyone (`active_host_id`). Never a guest. The server picks it (`resolve_host_now`): in `anyone` the member who started the current video; in `hostonly`/`approved` the current active host while online; otherwise the owner, then an approved host, then a mod, and when none of them is online **any online signed-in member** (a temporary host, in every mode, `approved` included). With only guests online there is none (`null`). `make_host` (owner or mod) sets it directly.
- **Queue**: up to 500 YouTube videos `{video_id, title, added_by}` with a current index; when a video ends the next one plays, looping to the start.
- **Guests** (signed out): can join public rooms, watch and sync; cannot chat, whisper, queue, host or favorite.

#### F14.2 REST: `POST https://watchwhatwhere.com/inputs/rooms.php` (form-encoded, CSRF on every call)

| `dowhat` | Fields | Sign-in | Reply | Errors (`{"success":false,"error":...}`) |
| --- | --- | --- | --- | --- |
| `listrooms` | — | optional | `{"success":true,"favorite_rooms":[...],"my_rooms":[...],"other_rooms":[...]}`; each room `{id,hash,nama,description,privacy,host_mode,ownerid,owner_name,member_count}` plus, in favorites/my rooms, `ishost,ismod,ismember,is_owner`. Signed out: only public rooms in `other_rooms`. | — |
| `getguestauth` | — | none | `{"success":true,"token","userid":"guest_<16 hex>","name":"Guest","is_guest":true}` | — |
| `getauth` | — | yes | `{"success":true,"token","userid","name","picture"}` | “Not logged in” |
| `createroom` | `nama` (required, at most 100 **bytes**), `description`, `privacy` (`public`/`private`; else public), `host_mode` (`anyone`/`approved`/`hostonly`; else anyone), `password` (required for private) | yes | `{"success":true,"room":{id,hash,nama,description,privacy,host_mode,ownerid,owner_name}}` | “Room name is required”, “Room name too long”, “A private room needs a password”, “Not logged in” |
| `joinroom` | `hash`, `password` | yes | `{"success":true,"room":{...}}` (every `users_rooms` column but `password`; makes the user a member; the password is asked only of non-members of a private room that has one, never of the owner; bans are not checked here, the WebSocket `join_room` refuses banned users) | “Room not found”, “Password required”, “Incorrect password”, “Not logged in” |
| `updateroom` | `hash`, `nama`, `description`, `privacy`, `host_mode`, `password` (blank keeps the current one; public clears it) | owner | `{"success":true,"room":{hash,nama,description,privacy,host_mode}}` | “Not authorized”, “Room name is required”, “Room name too long”, “A private room needs a password” |
| `deleteroom` | `hash` | owner | `{"success":true}` | “Not authorized” |
| `togglefavorite` | `hash` | yes | `{"success":true,"isfavorite":"yes"/"no"}` (with no member row yet, a public room gets one as member and favorite; a private room answers “Join the room first”; with a row, only `isfavorite` flips) | “Room not found”, “Join the room first”, “Not logged in” |

Not used by the apps (the website does not use them either): `leaveroom`, `getroom`, `updatemember`. Any other `dowhat` from a signed-in user answers `{"success":false,"error":"Invalid action"}`.

The server trims `nama`, `description`, `password` and `hash` (`trim()`), so the apps validate the trimmed values (an all-space password counts as blank). PHP `empty()` also treats the name `0` as missing (“Room name is required”); the apps show that site text as for any refusal.

Other HTTP:
- `GET https://watchwhatwhere.com/inputs/room_counts.php` → `{"<hash>": <online count>, ...}` or `{}`; only rooms the requester may see (public, or private ones they own/belong to); no CSRF; `Cache-Control: private, no-store`.
- `GET https://watchwhatwhere.com/inputs/youtube.php?dowhat=video_title&id=<11 chars>` → `{"success":true,"video_id","title"}` (title “YouTube Video” when unknown) or `{"error":"Invalid video ID"}`.
- `GET https://watchwhatwhere.com/inputs/youtube.php?dowhat=playlist&id=<playlist id>` → `{"success":true,"playlist_id","count","videos":[{video_id,title}]}` (at most 500; deleted/private videos skipped) or `{"error":"<text>"}` (e.g. “Invalid playlist ID”, a YouTube API message).

#### F14.3 WebSocket

`wss://watchwhatwhere.com/websocket`, JSON text frames, opened with the app's OkHttp client minus cookies (`newBuilder().cookieJar(CookieJar.NO_COOKIES).pingInterval(25, SECONDS)`; the server pings every 20 s and OkHttp answers by itself). No `Origin` header is needed. The complete message reference is Appendix B. Order: `auth` first; `join_room` only after `auth_ok`; any other message only after `room_state`. Unknown message types and fields from the server are ignored.

#### F14.4 Rooms list (Rooms tab, route `rooms`)

- Top app bar “Watch Rooms”; action “Join with link” (`Icons.Filled.Link`, F14.5). Extended FAB “Create room” (`Icons.Filled.Add`): signed in → F14.5; signed out → `LoginAndReturn`.
- First item, the website's intro: “Create or join a room to watch YouTube videos together — synced playback, shared queues, and live chat with friends.”
- Sections (headings, only when not empty): “Favorites” (`favorite_rooms`), “My Rooms” (`my_rooms`), “Browse Rooms” (`other_rooms`). Server rules behind them (`listrooms`): Favorites = rooms you are a member of and starred (not banned); My Rooms = rooms you own, moderate or host, minus favorites; Browse Rooms = public rooms not in the other two, minus rooms you are banned from. A private room you merely belong to is in none of them, so it is reopened with its link (“Join with link”).
- Room card (full width, min 72 dp): name (titleMedium, 2 lines); badges: role for favorites and my rooms — “Owner” (`is_owner` 1 or `"1"`), else “Host” (`ishost` `yes`), else “Mod” (`ismod` `yes`), else “Member”; privacy icon (lock “Private” / globe “Public”); description (2 lines; “No description” when blank); footer: person icon + `owner_name`; “<n> online” with a green dot when the live count is above 0.
- Card accessibility: one node “<name>, <role>, <Public|Private>, <n> online, by <owner>. <description>” (role and count parts only when present); click label “Open room”.
- Live counts: `room_counts.php` after the list loads, on pull to refresh, and when the screen starts again (`ON_START`); failures just hide the counts.
- Coming back from a room, the list reloads in the background (the cards stay while it loads), so a new favorite, a new room or a deleted room shows at once.
- Pull to refresh reloads the list and the counts. The list reloads when the account changes.
- Empty: “No rooms yet! Be the first to create one.” (+ “Create room” button when signed in).
- Failure: `ErrorScreen` “Couldn't load rooms. <message>” + Try Again. Offline: the same (rooms are never cached).

#### F14.5 Create a room, join with a link

**Create** (modal bottom sheet or full-screen dialog, title “Create a room”):
- “Room name” (placeholder “Movie Night…”; required; at most 100 characters and 100 UTF-8 bytes — else “Room name is too long.”; blank → “Enter a room name.”)
- “Description” (placeholder “What are we watching?”; at most 500 characters; 3 lines)
- “Who can join”: radio “Public — Anyone can join” / “Private — Password required”
- “Password” (only for private; placeholder “Enter room password”; at most 50 characters; password field with a show/hide toggle; blank → “Enter a password for the private room.”)
- “Host mode”: radio “Anyone can control playback” / “Anyone can host, host controls” / “Only approved hosts”
- Buttons “Create room” (progress while running) and “Cancel”. Success → open `room/<hash>`. Refusal → the site's text under the button. Fields (not the password) survive rotation/process death.

**Join with link** (dialog “Join a room”): field “Room link or code”, supporting text “Paste a link like watchwhatwhere.com/rooms/1a2b3c4d5e6f”; buttons “Join” / “Cancel”. Accepted: `https://watchwhatwhere.com/rooms/<hash>` (also without scheme, with `www.`, a trailing slash or query) or a bare code; the hash is lower-cased and must match `[a-f0-9]{1,64}`; anything else → “That isn't a room link or code.”. Join opens `room/<hash>`.

#### F14.6 Opening a room (state machine)

States: **Preparing** → (**PasswordRequired**) → **Connecting** → **Authenticating** → **Joining** → **Joined**; plus **Reconnecting(n)**, **Disconnected**, **Suspended** (F14.13) and **Ended(reason)**.

1. **Preparing**
   - Signed in: `joinroom(hash, password="")`.
     - success → Connecting (registered);
     - “Password required” → PasswordRequired; “Incorrect password” → PasswordRequired with that error;
     - “Room not found” → Ended(NotFound);
     - “Not logged in” → confirming session check (F1.3), then continue as a guest (Connecting, guest);
     - network error → error screen “Connection error” / “Could not connect to room.” with “Try again” and “Back to Rooms”.
   - Signed out: Connecting (guest).
2. **PasswordRequired**: screen with lock icon, title “Private room”, text “Enter the password to join this room.”, password field “Room password” (show/hide toggle), buttons “Join room” and “Back”. “Join room” is disabled while the field is blank after trimming (the website only refocuses the field; the server trims too). Join → `joinroom(hash, password)` with the trimmed password; button text “Joining…” while it runs; success → Connecting; refusal → the site's text under the field (“Incorrect password”), field cleared and focused; network → “Connection error. Try again.” The password is never stored.
3. **Connecting**: status text “Connecting to room…”. Request a **fresh** token right before opening the socket: `getauth` (registered) or `getguestauth` (guest). Note the reply's HTTP `Date` header for the room clock (F14.10.1). `getauth` refused (“Not logged in”) → confirming session check, then `getguestauth`. Then open the socket; on open send `{"type":"auth","token":"<token>"}` → Authenticating.
4. **Authenticating**: `auth_ok` → remember `userid` and `is_guest`, send `{"type":"join_room","room_hash":"<hash>"}` → Joining. Error “Invalid or expired auth token” → fetch a new token and send `auth` again on the same socket, once; a second failure → close and go to Reconnecting.
5. **Joining**: `room_state` → Joined (reset the reconnect counter). An `error` before `room_state`:
   - “Room not found” → Ended(NotFound): title “Room not found”, text “This room doesn't exist or has been closed.”, button “Back to Rooms”;
   - “Guests can only join public rooms” → Ended(SignInRequired): title “Sign in to join this room”, text “This is a private room. Sign in to join it.”, buttons “Sign in” (`LoginAndReturn`; after sign-in the room opens again from Preparing) and “Back to Rooms”;
   - a message containing “banned” → Ended(Banned): dialog with the message, “OK” → back to the Rooms list;
   - “Could not join the room right now. Please reload the page to try again.” → title “Cannot join room”, text “Could not join the room right now. Please try again.”, buttons “Try again” (from Connecting) and “Back to Rooms”;
   - anything else → title “Cannot join room”, text = the message, button “Back to Rooms”.
6. **Joined**: the room UI (F14.7). Errors after this point are system messages “⚠️ <message>” in the chat, except: a message containing “banned” → Ended(Banned); “Room not found” → Ended(NotFound).
7. **Ended(Kicked)**: on `kicked` → dialog with its message (“You have been kicked from this room” / “You have been banned from this room”), “OK” → back to the Rooms list; never reconnect.

Every one of these screens has the top bar's back arrow “Back to Rooms”; its title is the room's name once it is known (`joinroom`'s `nama`, then `room_state`), and empty before.

The flow differs from the website on purpose in two places: the app knows whether it is signed in, so it calls `joinroom` before `getauth`, and it always takes a fresh token right before connecting (the website can reuse a token fetched before the password prompt, which fails after 60 s; decision D16).

#### F14.7 Room screen layout

The bottom bar is hidden on this screen. Both orientations are supported (decision D13).

- **Top app bar**: back arrow “Back to Rooms”; title = room name (1 line, ellipsis); subtitle = host mode text: `anyone` “Anyone can control”, `hostonly` “Anyone can host, host controls”, `approved` “Approved hosts only”. Actions: favorite star (signed in only; “Add to favorites” / “Remove from favorites”), “Share room link”, overflow ⋮ “More options” with “Members” (owner and mods), “Room settings” (owner), and in landscape “Hide chat” / “Show chat”.
- **Player** (Appendix C): 16:9, full width in portrait. When nothing plays: placeholder text “Add a YouTube URL to the queue to start watching!” on black. Content description of the player view: “YouTube player”.
- **Under the player**: “Now playing: <title>” (1 line; hidden when nothing plays) and the sync chip (F14.10.4).
- **Connection banner** (only while Reconnecting/Disconnected/Suspended→rejoining): “Disconnected — reconnecting…”, “Disconnected. Tap Rejoin to try again.” with “Rejoin”, or “Rejoining…”; polite live region.
- **Tabs**: “Chat”, “Queue (<n>)”, “People (<n>)” (n = videos, distinct people online). The Chat tab shows an unread count when another tab is selected (“Chat, <n> new messages” for TalkBack).
- **Portrait**: player on top, then the line under it, the banner, the tabs and the selected tab's content filling the rest; the chat input sits above the keyboard (`windowSoftInputMode="adjustResize"` is already set).
- **Landscape**: player on the left (60 % of the width, height-limited to 16:9 and centred), the tab panel on the right (40 %). “Hide chat” gives the player the full width; the choice survives rotation. YouTube's own full-screen button is turned off (`fs=0`); landscape with the panel hidden is the large view.
- **Minimum player size** (YouTube API Services policy: the embedded player's viewport is at least 200 × 200 px, which is dp in a WebView): the player view is never smaller than 200 × 200 dp. Portrait: full width, height = max(width × 9 / 16, 200 dp) (YouTube letterboxes the video inside). Landscape: player width = max(60 % of the width, 356 dp) so its 16:9 height is at least 200 dp, and the panel gets the rest; if that leaves the panel under 240 dp, the panel starts hidden as with “Hide chat”, and “Show chat” then opens it as a bottom sheet over the lower part of the screen instead of shrinking the player.

#### F14.8 Chat

- The chat starts with system lines “Welcome to <room name>!”, the room description when there is one, and a notice row: “Chat is public to everyone in this room. By chatting you agree to the Terms of Service.” with a text button “Read the Terms of Service” (`https://watchwhatwhere.com/tos`, Custom Tab). Then `chat_history` (up to 50) and live messages.
- Every `room_state` (also the one after each reconnect) carries `chat_history` again. Rows already shown are not added twice: a history message is a duplicate when a shown chat row has the same `userid` and the same `time` (float seconds from the server). Whispers and system lines received earlier stay (the server keeps no whispers). The welcome lines are not repeated after a reconnect. The history is empty after the room emptied or the server restarted (B.3).
- **Message rows**:
  - chat: avatar 32 dp (`picture`; a site-relative path is made absolute with `https://watchwhatwhere.com`; default `/img/useravatars/defaultavatar.png`), name (bold), time (local, device 12/24-hour format, from the float seconds `time`), text (plain text, line breaks kept, links not clickable). One accessibility node “<name>, <time>: <text>”.
  - whisper: “Whisper to <to_name>: <text>” when I sent it (`from_userid` = me), else “Whisper from <name>: <text>”, styled apart (tinted background); tap starts a whisper reply to the other person. Accessibility “Whisper from <name>, <time>: <text>”.
  - system: centred small text.
- The list sticks to the bottom while the user is at the bottom; when they scrolled up, new messages show a “New messages” pill that scrolls down.
- Messages kept in memory: the last 300 rows.
- **Long press** on a chat or whisper row (not system): menu “Whisper to <name>” (not me; I'm not a guest), “Copy text”, “Hide messages from <name>” (not me), “Report message…” (not me). The same as TalkBack custom actions.
- **Input** (registered, not muted): text field placeholder “Type a message…”, at most 500 characters (counter from 450), IME action Send; icon button “Send” (disabled when blank). Sends `{"type":"chat","message":"<trimmed text>"}`; the message appears when the server's broadcast comes back (no local echo).
- **Whisper mode**: a chip above the input “Whisper to <name>” with ✕ “Cancel whisper”; sending sends `{"type":"whisper","target_userid":"<id>","message":"<text>"}` and leaves whisper mode. Server reply “User is not online” → system message “⚠️ User is not online”.
- **Client rate guard**: at most 10 chat+whisper messages in any 10 s (the server's limit, `CHAT_MAX`/`CHAT_WINDOW`); at the limit the Send button is disabled and the text “Slow down! Too many messages.” shows under the input until the window allows one more.
- **Muted** (my member flag `ismuted`): input disabled, text “You are muted in this room.”
- **Guest**: in place of the input a button “Sign in to chat” → `LoginAndReturn`; after sign-in the room re-opens as the account (F14.13).
- System messages (exact): “<name> joined”, “<name> left” (not for `silent` updates), “Now playing: <title>”, “👑 <name> is now the active host” (only when the name is not null), “Video ended. Load another!”, “Synced with host”, “⭐ Added to favorites”, “☆ Removed from favorites”, “Room settings updated”, “⚠️ <server error>”, the player texts of F14.10.6 and the queue texts of F14.9.

#### F14.9 Queue

- Header row: “<n> video” / “<n> videos”; “Clear queue” text button when the user can queue and the queue is not empty → dialog “Clear all videos from the queue?” / “Clear” / “Cancel” → `clear_queue`.
- Rows (min 56 dp): marker — the playing index “▶” (accessibility “Now playing”), earlier indexes “✓” (“Played”), others the number (index + 1); title (2 lines); “Added by <added_by>”. Remove icon button ✕ “Remove “<title>” from the queue” when the user can queue and the row is not the playing one → `{"type":"remove_queue","index":<i>}`. Tap a row (not the playing one) when allowed → `{"type":"play_at_index","index":<i>}`.
- Empty: “No videos queued”.
- **Add** (only when the user can queue): field placeholder “YouTube video or playlist URL…”, button “Add”.
  1. Video id first: the text is an 11-character id `^[A-Za-z0-9_-]{11}$`, or matches (case-insensitive) `^(?:https?://)?(?:www\.|m\.)?(?:youtube(?:-nocookie)?\.com|youtu\.be)/(?:(?:.*?(?:\bv=|\bvi=|v%3D|vi%3D))|(?:embed|v|e|shorts|vi)(?:/|%2F)|watch/)?([A-Za-z0-9_-]{11})(?:[^\w-].*)?$` (`room.js extractYouTubeId`, verbatim).
     One exception to the verbatim regex: an `embed/videoseries` link would give the “video id” `videoseries` (11 letters), which is not a video; that result counts as no video id, so the link goes on to step 2 as a playlist (the website queues a broken `videoseries` item there).
  2. Else a playlist id, also case-insensitive: `^(?:https?://)?(?:www\.|m\.|music\.)?(?:youtube(?:-nocookie)?\.com|youtu\.be)/(?:(?:.*?(?:\blist=|list%3D))|embed/videoseries(?:/|\?list=)?)([A-Za-z0-9_-]+)(?:[^\w-].*)?$` (`extractPlaylistId`, verbatim, `/i`). Both run on the trimmed text, as `room.js` does; `\w` means `[A-Za-z0-9_]` (Kotlin/Java and ICU regexes without Unicode character classes).
  3. Neither → field error “Paste a YouTube video or playlist link.”
  - **Video**: already in the queue → field error “This video is already in the queue” (no request). Else `youtube.php?dowhat=video_title` (failure → title “YouTube Video”, decision D18), then `{"type":"queue_video","video_id":"<id>","title":"<title>"}`; the field clears.
  - **Playlist**: button shows progress and “Loading…”; `youtube.php?dowhat=playlist`; skip videos already in the queue (and a video the playlist lists twice, after its first time: the server would refuse it), counting both as duplicates; add at most `500 − queue size` (decision D19); send one `queue_video` per video, in playlist order. System message: “📋 Added <n> video(s) from playlist” + “ (<m> duplicate(s) skipped)” when m > 0 + “ (<k> left out: the queue holds 500 videos)” when k > 0; all duplicates → “📋 All <n> videos from this playlist are already in the queue”; `{"error":...}` → “❌ <error>” (or “❌ No videos found in playlist”); network → “❌ Failed to load playlist”.
  - Server notices about dropped `queue_video` frames arrive as `error` and show as system messages.
- Permissions: F14.11.

#### F14.10 Player and synced playback

##### F14.10.1 Room clock

`serverNow()` = device time in seconds + `offset`, where `offset` = (the token reply's HTTP `Date`, whole seconds) − (device time when that reply arrived), used only when its absolute value is at least 2 s (else 0). It corrects phones whose clock is off, since `started_at` is the server's `time.time()`.

##### F14.10.2 Playback model

`{videoId, title, queueIndex, state: PLAYING | PAUSED | IDLE, anchorPos, anchorAt}`; expected position = `anchorPos + (serverNow() − anchorAt)` when PLAYING, else `anchorPos`.

| Event | Model |
| --- | --- |
| `room_state.current_video` null, or its `state` is `idle` | IDLE (placeholder; decision D20) |
| `room_state.current_video.state` `playing` | PLAYING, `anchorPos = max(0, serverNow() − started_at)`, `anchorAt = serverNow()` |
| `room_state.current_video.state` `paused` | PAUSED, `anchorPos = time` |
| `video_loaded` | PLAYING the new video, `anchorPos = max(0, serverNow() − started_at)`; system message “Now playing: <title>” |
| `playback_control` `pause` / `resume` / `seek` (sent to everyone except the active host) | `pause`: PAUSED at `time`; `resume`: PLAYING from `time` now; `seek`: position `time` now, state unchanged |
| `sync_response` | position `time` now, PLAYING if `playing` else PAUSED |
| `video_ended` (sent by the server only when the active host reported the end and the queue was empty) | IDLE (placeholder); the local `active_host_id` is cleared (the server set it to none without an `active_host_changed`); system message “Video ended. Load another!” |
| `queue_update` | no change to playback (removing the playing item does not stop it on the server), except when `video_queue` is empty: the server has just gone idle with no active host (`clear_queue`, or `video_unavailable` removed the last video) and sends neither `video_ended` nor `active_host_changed`, so the model goes IDLE (placeholder) and the local `active_host_id` is cleared. (The website keeps playing the old video locally; the apps show what a new joiner sees, decision D20.) |

##### F14.10.3 Applying the model to the player

`apply()`: if the player's video differs (the video the app last asked it to load counts as its video until it reports another) → `ww.load(videoId, expectedPosition, autoplay = state == PLAYING)`; same video and PLAYING → seek when more than 2 s off, then play if not playing; PAUSED → pause, then seek to `anchorPos` when more than 2 s off, except while the player is cued or unstarted (YouTube's `seekTo` would start a cued video; the cue already starts at `anchorPos`); IDLE → `ww.stop()` and the placeholder.
Every `apply()` opens a 2-second **echo window**: player state changes inside it are treated as caused by the app. After a `ww.load`, the window also stays open until the player first reports playing, paused, cued or ended (at most 15 s), so a video that is slow to start is not taken for the user's own action.
`apply()` runs on `room_state`, `video_loaded`, `playback_control` (only while synced), `sync_response`, when the player page reports `ready` (after rotation or a WebView restart), and when the screen starts again (F14.13).

##### F14.10.4 Sync chip and drifting away

- Shown to everyone except the active host. “Synced” (check icon) or “Sync” (sync icon); while reconnecting “Reconnecting…”, after giving up “Disconnected”. Every `room_state` (joining, and again after a reconnect) makes it “Synced”, as the website's room page does when it renders.
- Not the active host, outside the echo window, the player goes PLAYING or PAUSED by the user's own action → not synced: the chip shows “Sync” and `playback_control` messages are no longer applied.
- Tap the chip → synced again, send `{"type":"request_sync"}`. `sync_response` → apply, system message “Synced with host”. Error “No host connected to sync from” (shown as “⚠️ No host connected to sync from”) or no reply within 5 s → `apply()` from the model.

##### F14.10.5 Active host duties

- Outside the echo window: player PLAYING → `{"type":"playback_control","action":"resume","time":<player seconds>}`; PAUSED → `{"type":"playback_control","action":"pause","time":<player seconds>}`. Buffering and cued states send nothing. (Seeking shows as buffering then playing, which sends `resume` with the new time, as on the website.) The server sends these to everyone except the active host, so the active host's own model takes the same change (`pause`: PAUSED at that time; `resume`: PLAYING from that time now); a later `apply()` then keeps what the host chose.
- ENDED (also inside the echo window) → `{"type":"video_ended"}`, once per video.
- After a video loads with a start position of 1 s or more: when the duration is known and the start is at least `duration − 1`, send `video_ended` once (the website's 2-second check: the video was already over).
- `sync_request` (to any client the server picks) → when the player has a video and the screen is started: `{"type":"sync_response","requester":"<requester>","time":<player seconds>,"playing":<state == PLAYING>}`; otherwise no reply.

##### F14.10.6 Player errors

- Texts (system messages, from `room.js`): 101 and 150 “⚠️ This video cannot be played here — embed disabled by the video owner.”; 100 “⚠️ Video not found (removed or private).”; 2 “⚠️ Invalid video ID.”; 5 “⚠️ Video cannot be played in this player.”; other codes “⚠️ Video playback error (code <n>).”
- Active host only: after 1.25 s, codes 100, 101, 150 → “🗑️ Removing from queue and skipping…” and `{"type":"video_unavailable"}`; other codes → “⏭️ Skipping to next video…” and `{"type":"video_ended"}`. Other clients only show the message (the server ignores them anyway).
- **Guard** (decision D21): after 3 errors in a row on 3 different videos with no PLAYING in between, this phone stops sending error reports and shows “⚠️ Videos can't play on this phone right now, so it no longer skips them for the room.”; the next successful PLAYING clears it. This keeps a phone whose player is broken from emptying a room's queue. Exactly: errors on the first two different videos are reported as above; the error on the third different video is not reported (no “Removing…”/“Skipping…” line, no message to the room), and the notice shows once instead; later errors stay unreported until a video plays. More errors on a video already counted do not count again.
- The YouTube script fails to load (`apierror`) or the page can't load → the player area shows “Couldn't load the YouTube player. Check your connection.” and “Retry” (reloads the page).

#### F14.11 People, roles and moderation

Derived on every relevant message (unit-tested as pure functions):

| Name | Rule |
| --- | --- |
| `isOwner` | `myUserId == room.owner.userid` |
| `me` | my entry in the online `members` (by `userid`) |
| `canQueue` | not a guest, and: host mode `anyone`/`hostonly` → true; `approved` → `isOwner` or `me.ishost` or `me.ismod` |
| `canPlayAt(i)` | `canQueue`, `i` is not the playing index, and (host mode `anyone`, or `active_host_id` is null, or `active_host_id == myUserId`) |
| `canRemove(i)` | `canQueue` and `i` is not the playing index |
| `isActiveHost` | not a guest and `active_host_id == myUserId` |
| `canModerate` | not a guest and (`isOwner` or `me.ismod`) |
| `rank(u)` | owner 3, `ismod` 2, `ishost` 1, else 0 |
| `canActOn(t)` | `canModerate`, `t` is registered and not me, `t` is not the owner, and (`isOwner` or `rank(t) < rank(me)`) |

People tab: one row per distinct user (the server lists every connection; the same user on two devices is shown once; decision D14), ordered owner, mods, hosts, members, guests, then by name. Row: avatar 40 dp, name (+ “ (you)”), tags “Owner”, “Mod”, “Host”, “Muted”, crown icon with the text “Active host” for the active host, “Messages hidden” when hidden locally. Row accessibility: “<name>, <tags>, active host”.

Tap a row → bottom sheet titled with the name, holding only the actions that apply (a row with none is not clickable; on my own row only “Make active host” can apply):
- “Whisper” (not me; I'm not a guest).
- With `canModerate`: “Make active host” (target registered, me included, not already the active host; sends `{"type":"make_host","userid":"<id>"}`).
- With `canActOn(t)`: switches “Approved host” (`ishost`), “Moderator” (`ismod`), “Muted” (`ismuted`), “Banned” (`isbanned`), each sending `{"type":"set_user_role","userid":"<id>","role":"<role>","value":<new bool>}`; turning “Banned” on asks first: “Ban <name>? They're removed from the room and can't join again until unbanned.” / “Ban” / “Cancel”. “Kick” (asks “Kick <name> out of the room? They can join again.” / “Kick” / “Cancel”) sends `{"type":"kick_user","userid":"<id>"}`.
- Everyone (target registered and not me): “Hide messages from <name>” / “Show messages from <name>”, “Report <name>…” (F14.14). Guests cannot chat or whisper (the server refuses with “Guests cannot chat. Sign in to participate.”), so a guest row offers neither.

Updates: `members_update` replaces the online list; `user_role_updated` updates that user's flags (`roles` values `"yes"`/`"no"`; `{}` means unknown, keep the old flags); when it is me, permissions are recomputed (lost mod → the Members panel closes; muted → the input is disabled; unmuted → enabled); `active_host_changed` moves the crown; `room_refreshed` replaces name, description, privacy and host mode; `hosts_update` replaces the host mode.

**Members panel** (owner and mods; overflow “Members”): full-screen dialog “Members”; filter chips “All”, “Mods”, “Hosts”, “Banned”, “Muted”; sends `{"type":"get_members_list","filter":"<all|mods|hosts|banned|muted>","page":<n from 0>}`; reply `members_list` (20 a page; names of offline members come from the server as given). Rows: name, tags (“Owner”, “Mod”, “Host”, “Muted”, “Banned”), and four icon toggles “Approved host”, “Moderator”, “Muted”, “Banned” (states announced on/off), each sending `set_user_role` and asking for the same page again 300 ms later. The toggles are shown only on rows where `canActOn` holds, using the row's own flags for its rank (`isowner` true → 3, `ismod` "yes" → 2, `ishost` "yes" → 1, else 0): never on the owner's row or my own row (the server ignores changes to yourself), and for a mod never on rows of other mods (the server would answer “Cannot modify someone at or above your rank”). The website shows them on every row but the owner's and lets the server refuse (D34). Turning “Banned” on asks first, as in the People sheet. Paging: “Previous” / “Page <x> of <y>” / “Next”. Empty: “No members found”. Loading: progress. Opening it with no reply in 5 s → “Couldn't load the members. Try again.” with “Try again”.

#### F14.12 Favorites, share, owner settings

- **Favorite** (signed in): initial state `room_state.my_membership.isfavorite == "yes"`; tap → `togglefavorite`; success → star updates and system message “⭐ Added to favorites” / “☆ Removed from favorites”; refusal → “⚠️ <error>” (fallback “⚠️ Could not update favorites”).
- **Share room link**: share sheet, `EXTRA_TEXT` “Join me in “<room name>” on WatchWhatWhere: https://watchwhatwhere.com/rooms/<hash>”.
- **Room settings** (owner): sheet “Room settings” with the create fields filled in (password placeholder “Leave blank to keep the current password” when the room is private, “Room password” otherwise); buttons “Save” and, separated, “Delete room” (error colour).
  - Save → `updateroom` → success: send `{"type":"refresh_room"}` (the server then broadcasts `room_refreshed` to everyone), close, system message “Room settings updated”; refusal → the site's text in the sheet.
  - Delete → dialog “Delete “<room name>”? This can't be undone.” / “Delete” / “Cancel” → `deleteroom` → success: leave the room (F14.13), back to the Rooms list, Snackbar “Room deleted.”; refusal → the site's text. `rooms.php` does not tell the WebSocket server: the room stays alive in the server's memory while anyone is connected (chat and queue keep working, reconnects still succeed); once it has emptied, `joinroom` and `join_room` answer “Room not found”. The apps need nothing extra for this.

#### F14.13 Connection lifecycle

- **Leaving on purpose** (back, “Back to Rooms”, deleting the room): send `{"type":"leave_room"}` when joined, then close the socket with code 1000.
- **Reconnect** after an unexpected close or failure while Joining/Joined: attempt `n` = 1…8 after `min(30, 2^(n−1))` seconds (1, 2, 4, 8, 16, 30, 30, 30), each with a fresh token (registered or guest as before) and `join_room`; banner “Disconnected — reconnecting…”. Network coming back skips the rest of the current wait. `room_state` resets the counter. After the 8th failure: Disconnected (“Disconnected. Tap Rejoin to try again.” + “Rejoin”, which starts again at attempt 1, at once: a tap does not wait). Never reconnect after Ended or when the screen is gone.
- **Errors during a reconnect attempt** (after `auth`/`join_room` on the new socket, before its `room_state`): the room screen, chat and queue stay as they were. “Could not join the room right now. Please reload the page to try again.”, a second “Invalid or expired auth token”, a failed token request or a network failure close that socket and count as a failed attempt (the next one follows the schedule). “Room not found”, a message containing “banned”, “Guests can only join public rooms” (the owner made the room private) and any other `error` end the room as F14.6 step 5 says. (The website instead shows such errors as chat lines and stays on a socket that never rejoined.)
- **Background or covered**: the Room screen's own `ON_STOP` (its navigation entry's lifecycle, which also stops when the app goes to the background, a Custom Tab opens, or the sign-in screen is pushed on top), unless it is a configuration change (`activity.isChangingConfigurations`) → pause the player inside an echo window (no `pause` goes to the room), stop polling, `WebView.onPause()`, and start a 30-second grace timer. `ON_START` within the grace → `WebView.onResume()`, polling on, `apply()`, and `request_sync` when not the active host and the room is playing. Grace over → send `leave_room`, close (1000), state Suspended; while stopped, no reconnects. `ON_START` while Suspended → back to Connecting (banner “Rejoining…”). No playback in the background (YouTube terms; decision D15).
- **ViewModel cleared** (the screen is popped): send `leave_room` and close (1000) at once.
- **Rotation**: the socket and model live in the ViewModel; the WebView is re-created and, on its `ready`, `apply()` restores the video and position. Configuration-change stops are ignored by the grace logic.
- **Process death**: the route keeps the hash; the screen opens from Preparing (membership already exists, so no password is asked again for a private room the user joined). Chat comes back from `chat_history` (whispers are not kept by the server).
- **Account changes**: signing in from this screen's own sign-in buttons (“Sign in to chat”, “Sign in to join this room”) → leave and open the room again as the account (Preparing). Any other account change (sign-out, session ended, another account) → leave and go back to the Rooms list.
- **Offline**: the open flow fails with the network screen; a joined room goes to Reconnecting.

#### F14.14 Safety for room chat (user-generated content)

- Terms notice at the top of every chat (F14.8).
- **Hide** (block, local): “Hide messages from <name>” stores the user id in the app's preferences (`hidden_room_users`, per device, all rooms); their chat messages and whispers are not shown (also ones already received), and their People row says “Messages hidden”. Snackbar “Messages from <name> are hidden.” with “Undo”. “Show messages from <name>” undoes it. Only registered users can be hidden or reported: guests cannot send chat or whispers.
- **Report** (message or person): dialog “Report <name>?”, text “Reports go to the WatchWhatWhere team through the contact page. The details are copied, so you can paste them into your message and tell us what's wrong. Room moderators can also mute or ban people.”, buttons “Copy details and open” and “Cancel”. It copies exactly:

  ```
  Report from the WatchWhatWhere Android app
  Room: <room name> (https://watchwhatwhere.com/rooms/<hash>)
  User: <name> (user id <userid>)
  Message: <message text, or "(no message selected)">
  Time: <yyyy-MM-dd HH:mm:ss> UTC
  ```
  (the iPhone writes “iPhone app”), then opens `https://watchwhatwhere.com/contact` in a Custom Tab. Below Android 13 a Snackbar says “Details copied. Paste them into your message.” (Android 13+ shows its own clipboard notice).
- Moderators have mute, kick and ban (F14.11).
- There is no server endpoint for chat reports; an endpoint would be an owner improvement (§4 O7), not needed for this round (decision D23).

#### F14.15 Accessibility (Rooms)

- All controls 48 dp, labelled as given above; the player WebView is one element “YouTube player” (YouTube's own controls inside it stay reachable).
- New chat messages are not announced one by one (too noisy); the Chat tab's unread count is announced on the tab; connection changes are a polite live region; errors are Snackbars or system messages.
- Long-press menus (chat rows, posters) exist as custom actions.
- The layout works at 200 % font size: the chat input grows to 4 lines then scrolls; tabs scroll horizontally if they don't fit.

#### F14.16 Tests (Android unit tests)

Message parsing for every server type (fixtures copied from `ws_server.py` shapes), the state reducer, the permission functions, both YouTube id regexes (cases from `room.js`: watch, youtu.be, shorts, embed, `v%3D`, music playlist, bare id), the room link/code parser, the reconnect schedule, the chat rate guard, the clock offset from a `Date` header, the expected-position math, the echo window and unsynced detection, the error-code actions and the guard, the playlist add cap and messages, hidden-user filtering, report text. The smoke test must not open a room (§1.11).

---

### F15 Documentation (p0)

Android, in the same round:
- `README.md` **Features**: add what the app does today and this round adds — like/dislike, watchlist, seen and star ratings; writing, editing and deleting reviews; reporting reviews and hiding reviewers; the share list and the system share sheet; the Watchlist, Seen, Rated, Reviews and Lists tabs with list management (privacy, share link, empty, copy in, reorder, remove); Community Lists, list pages and public profiles; Edit profile; Providers, provider and company pages with their info header; Watch episodes and episode pages; Unmatched titles; Watch Rooms; About & Legal with the TMDB notice; the update banner.
- `README.md` **Security & Privacy** table, new rows:
  - “Watch Rooms”: the socket goes only to `wss://watchwhatwhere.com/websocket`, opened without cookies and authenticated with a one-time token from the signed-in session (or a guest token).
  - “Rooms player”: a WebView that loads only the YouTube IFrame player page bundled with the app; it never gets the site's session, cannot navigate elsewhere, and has no JavaScript bridge into the app.
  - “Profile photo”: picked with the system photo picker (no storage permission), resized on the phone and uploaded only when you tap Save in Edit profile or Get started in the welcome step (F12.5).
- `README.md` **Architecture** tree: add `data/net/` (ConnectivityObserver), `data/DataModule.kt`, `ui/Links.kt`, `ui/TestTags.kt`, and the new packages/files of this round (for example `data/rooms/`, `ui/screens/rooms/`, `assets/rooms_player.html`).
- `README.md` **Getting Started**: the emulator smoke test does not open Watch Rooms (it would put a guest into a live room).
- `app/src/main/res/xml/data_extraction_rules.xml` comment: “Android 12+: nothing is backed up to the cloud or copied to a new device. The app keeps only caches, its preferences and its session cookie (PersistentCookieJar, noBackupFilesDir/cookies.json), and a session must not move to another device.”
- `docs/APP_SPEC.md`: a copy of this file.

---

## 3. Target behaviour from the iPhone-only items (background for the next round)

Android already behaves this way; Android changes nothing for these items in this round (keep the behaviour when touching the code). The iPhone implements them next round.

| Id | Target behaviour (both apps) | Android today |
| --- | --- | --- |
| c1 | Title page “Share list” toggle: `func=tag tag=share` put/del, state from `tag get` field `share`; when the account has no default share list, first the dialog “Create a share list?” / “Shared titles go into a list called "My Shares". WatchWhatWhere creates it as a public list: anyone with its link can see it. You can manage it in the Lists tab.” / “Create and add” / “Cancel”; results “Added to your share list.” / “Removed from your share list.” and the server's 10-list text (“Maximum of 10 share lists allowed”). The default share list is the server's per-account `defaultshare` (`getprofile`), set with `userlist setdefaultshare` (a star per list in My Lists); no device-wide copy (the iPhone's `default_share_list_id` UserDefaults key is removed). Empty-list text as F10.2. | Has it (`TitleDetailScreen.kt` 593-649, `ListsScreen.kt` star) |
| c15 | List creation asks “Who can see it” with “Private (only you)”, “Anyone with the link”, “Public”; default Private (D5). Android dialog texts: title “Create new list”, field “List name”, buttons “Create” / “Cancel”. | Has it |
| c16 | My Lists > Reviews cards have “Edit” and “Delete”: edit dialog “Edit review” (field “Your review”, counter “<n> / 5000”, “Save” / “Cancel”), delete confirmation “Delete review” / “Delete your review of “<title>”?” / “Delete” / “Cancel”; results “Review saved.” / “Review deleted.”; the tab reloads keeping its place. | Has it |
| c19 | (Docs) Before `WWHttpsAuthCallback` and `app.ios.httpsAuthCallback` are switched on, the server needs `'ios-https' => 'https://watchwhatwhere.com/app-auth/callback'` in `APP_AUTH_CALLBACKS` (`inputs/app_auth_lib.php`); iPhone `docs/BUILDING.md` section 7 lists it. Owner part in §4 O12. | n/a |
| c21 | Providers whose preference is `hide` stay in the Providers tab and in Where to Watch, sorted last, dimmed (alpha 0.35, like the website's `.prov-card-hidden`), announced “Hidden in your preferences”; providers whose first title block is empty are listed too and open to the empty state; the preferences hint no longer says hidden services are left out. | Has it (`ProvidersScreen.kt` 213-222, 509-560) |
| c23 | My Lists reloads the tabs and lists a change affects (tags, reviews, lists) after changes made on other screens, keeping each tab's scroll position (Android `ProfileRepository.changes`). | Has it |
| p1 | Offline indication: the app-wide banner “You're offline. Showing pages saved on this phone.”; screens showing a saved copy say “Offline. Showing a copy saved <age>.” or “Couldn't refresh. Showing a copy saved <age>.” with “Retry”; actions that change data are disabled offline. | Has it |
| p4 | Sign-in shows one button per web provider that `auth.providers[].enabled` allows (“Continue with Google/Microsoft/Facebook/Discord”), each opening `/app-login?…&provider=<id>`; Sign in with Apple stays native on the iPhone. With every web provider off, none is shown. | Has it (`LoginScreen.kt` 117-119, 242-253) |
| p5 | The session is never backed up or copied to another device (Android: `PersistentCookieJar` in `noBackupFilesDir`, `allowBackup=false`, data extraction rules). iPhone: keep a device-only Keychain marker (`kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly`) written at sign-in; at launch, account cookies without the marker are cleared and the user is signed out (or keep the cookie out of backed-up storage). | Has it |

---

## 4. Owner items (not app work)

The apps do not change the website, the database or the WebSocket server. These are for the owner:

| # | Item | What to do |
| --- | --- | --- |
| O1 (c0) | Review reporting fails on the live site | The served `js/funcs.json` lost the entry `{"name": "Report Review", "id": "report", "class": "Internal", "privacy": ["user"]}` in an uncommitted change (mtime 2026-12-01 17:04; HEAD still has it). `getdata.php` runs only listed funcs, so `func=report` answers an empty body. Restore the entry, then check that a report from each app returns `{"success":true}`. Reporting is required by Google Play's user-generated-content policy and App Store Guideline 1.2. Until then Android (with F1.3) shows “The site couldn't do that right now. Please try again later.” instead of “signed out”. |
| O2 (c5) | Android release signing and Play | Set `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`; upload the signed AAB; make sure the Play App Signing SHA-1 is an Android OAuth client in Google Cloud. Update the Play **Data safety** form: name, email, user ID, reviews and lists, plus this round's profile photo (Photos, optional, app functionality) and room chat messages (other in-app messages, shared with other room members). Optional: the private debug key secrets. |
| O3 (c4) | iPhone Apple Developer setup | Apple Developer Program, App ID with Sign In with Apple, distribution certificate and profiles, App Store Connect record and API key, the 9 GitHub secrets, a first “Run workflow” with upload. |
| O4 (c6) | Sign in with Apple server side | Run the `users.provider` ALTER that allows `apple`; add `apple_team_id`, `apple_siwa_key_id`, `apple_siwa_key_path`, `apple_token_enc_key` to `db/config.php`; install the staged `apple-delete-2026-11-30` fix (token revocation, `@apple.user` placeholders); register the sending address for Apple's private relay. |
| O5 (c18) | iPhone store listing | App Privacy answers (add the profile photo and room chat next round), optional final icon, and `app.ios.appStoreUrl` after the first release (raise `app.ios.minVersion` only after that). |
| O6 (p2) | Keep the latest versions in `mobileconfig.json` | `app.version` = the latest Android `versionName` on Play (it is `1.0.8` today while the build is `1.2.0`, so the Android banner of F2 stays hidden until it is raised); `app.ios.latestVersion` likewise for the iPhone. |
| O7 (optional) | A server endpoint to report a room chat message or user | Today reports go through the contact page with copied details (F14.14). An endpoint (for example a `func=report` variant for rooms, or `rooms.php dowhat=report`) would let the apps send them directly. Not needed for this round. |
| O8 (optional) | Correct the `rooms` block of `mobileconfig.json` | It differs from `ws_server.py`: `update_host_mode` takes `host_mode` (not `mode`); server `chat` has `time` (not `timestamp`) plus `client_id` and `picture`; `whisper` has `name`, `to_name`, `to_userid`, `time` (no `from_name`); `playback_control` has no `userid`; `hosts_update` sends `host_mode` and `message` (no `designated_hosts`); `room_state` has no `designated_hosts`; `video_loaded` also has `queue_index`; `members_list` also has `filter`; `updatemember` accepts only `ishost`, `ismod`, `ismember`; `createroom`/`updateroom` limit `nama` to 100 bytes, not characters; the `playback_control` note “Guests who are active host can also control” is wrong (a guest is never the active host). |
| O9 (optional) | App Links | A `/.well-known/assetlinks.json` (and the iPhone's apple-app-site-association) would let shared `/list/…`, `/user/…` and `/rooms/…` links open in the apps. Not part of this round. |
| O10 (consider) | Email opt-in default | The website's welcome checkbox and profile treat a missing `emailoptin` as subscribed; the apps copy the website (D30). Privacy rules in some regions expect an unticked box; if the owner changes the website, the apps follow. |
| O11 (consider) | Member names in the moderators' panel | `ws_server.py handle_get_members_list` names offline members by the local part of their email address. A server change could use the display name instead. |
| O12 (c19) | iPhone https sign-in callback | Only if the owner turns it on: add `'ios-https' => 'https://watchwhatwhere.com/app-auth/callback'` to `APP_AUTH_CALLBACKS` first. |
| O13 (optional) | Welcome step after sign-ups through the website sign-in page in the apps | The website's sign-in page `/app-login` consumes `is_new` with a `func=login` of its own for every web provider (F12.5): Facebook and Microsoft in their logins, Google and Discord in the page's session re-check after the callback comes back signed out (`js/app-login.js` 104-116). So the apps' welcome step shows only after the native sign-ins: Google through Credential Manager on Android, Sign in with Apple on the iPhone. A server change (for example keeping the flag until a request from the app session, or returning it from `app_auth.php` when the app's session is minted) would let the apps show it for every new account. Not needed for this round. |

---

## 5. Decisions

| # | Decision | Why |
| --- | --- | --- |
| D1 | Both apps stay dark only; new screens use theme roles. | Existing design on both platforms (`Theme.kt`, `.preferredColorScheme(.dark)`). |
| D2 | No App Links/universal links this round. | Needs files on the server (O9). |
| D3 | A signed-out tap on a title action opens sign-in and returns to the title; the action is not done automatically afterwards. | Predictable; the tags load after sign-in and the user sees the state before acting. |
| D4 | Rooms is a bottom-bar tab (5 tabs signed in, 4 signed out; hidden for now, F14 status); Community Lists and Unmatched Titles are chips at the end of Home's browse row; Community Lists is also a Lists-tab action. | Rooms is in the website's main nav and `navigation.mainNav`; the other two are secondary on the website too (Lists in the header, Unmatched from the intro page). |
| D5 | New lists default to “Private (only you)”. | Privacy by default; Android and the iPhone repository already default to private (the website form defaults to Public). |
| D6 | Removing a title from a list is immediate with Undo (additem + reorderlist), not a confirmation. | Matches the website (immediate ×) and the iPhone's swipe, and keeps the order on Undo. |
| D7 | Reorder saves once, on “Done”. | One request; clear cancel; the website saves after each drop. |
| D8 | A picked profile photo survives rotation but not process death; the other fields survive both. | Keeping image bytes in saved state is too large. |
| D9 | A pending welcome step is memory only. | The server sends `is_new` once; losing it on a rare process death is acceptable. |
| D10 | The avatar builder stays website-only. | Optional in the audit; Rooms already show the website's avatar image. |
| D11 | Unmatched provider names and logos come from the config's provider list, not `/jsonc/unmatched/providers`. | Same sources and logos; avoids a 1 MB download. |
| D12 | Unmatched entries are filtered by a short keyword list. | They have no title id for the adult filter; Play policy. |
| D13 | Rooms support both orientations: portrait player on top with tabs below; landscape player left 60 % and panel right 40 % with “Hide chat” for a full-width player; YouTube's full-screen button off (`fs=0`); the bottom bar is hidden on the Room screen. | Phones need the space; `targetSdk 36` ignores orientation locks on large screens anyway; one layout path for full screen. |
| D14 | Rooms on phones leave out the theatre seats (`change_seat`), speech bubbles and the custom emoji picker; a People list replaces the audience grid and shows each user once. | Cosmetic desktop features; the system keyboard has emoji. |
| D15 | In the background the player pauses at once and the app leaves the room after 30 s; no background playback. | YouTube terms; host hand-over happens on leave; quick app switches don't drop the user. |
| D16 | The app takes a fresh token right before each socket (signed in: `joinroom` → `getauth`). | Tokens expire after 60 s; the website can reuse an expired one after the password prompt. |
| D17 | The player bridge is `evaluateJavascript` polling every 250 ms; no `addJavascriptInterface`, no `androidx.webkit`. | Nothing in the page (including YouTube's iframe) can call into the app; no new library. |
| D18 | A queued video whose title can't be fetched is called “YouTube Video”. | The website uses the pasted URL, which reads badly. |
| D19 | Playlist imports never push the queue over 500; the rest are reported as left out. | The server would drop the oldest items, possibly the playing one. |
| D20 | A room whose video state is `idle` shows nothing playing; the same when the server goes idle while the app is in the room (`video_ended`, or a `queue_update` with an empty queue), and the local active host is then cleared. | The website would autoplay the old video from the start on join, and keeps playing it locally after the queue is cleared; the apps show the server's state. |
| D21 | After 3 player errors in a row on different videos, the phone stops sending room-affecting error reports until a video plays. | A phone that cannot play YouTube must not empty a room's queue. |
| D22 | Chat text is plain; links are not clickable. | Same as the website; avoids phishing links. |
| D23 | Room chat reports go through the contact page with copied details; hiding is local. | No server endpoint (O7). |
| D24 | Watch episodes: tiles open a bottom sheet (the website expands inline); one-episode case is a line plus provider chips; episode rows read “<label> · <name>”; queue rows read “Added by <name>”. | Phone idiom; same content as the website. |
| D25 | Provider/company descriptions are collapsed to 4 lines with “Show more”; `*words*` shown in italics. | Descriptions are several paragraphs; the data uses asterisks for titles. |
| D26 | The update banner uses `app.version` on Android and `app.ios.latestVersion` on iPhone. | What each block of `mobileconfig.json` is for. |
| D27 | Re-check thresholds: session 5 min (or at once after a failure), config 15 min; confirming checks within 30 s share one result. | The iPhone's values; avoids request storms. |
| D28 | While searching provider preferences, the cost chips are hidden and all cost groups are searched. | The iPhone's behaviour. |
| D29 | Community Lists, list pages and public profiles are not stored on the phone. | They change often and are other people's data. |
| D30 | The welcome email opt-in is checked by default, as on the website. | Parity; owner informed (O10). |
| D31 | Rooms headings and host-mode labels have no emoji; chat system messages keep the website's emoji. | Screen-reader clarity for controls; the system lines match the website. |
| D32 | The list privacy picker offers all three server values (Private, Anyone with the link, Public). | The server supports `link`; Android already offers it; the website UI only shows Public/Private. |
| D33 | Public list pages have “Copy to one of my lists…”. | Phone version of the website's paste-a-URL “Copy From”, same endpoint. |
| D34 | Rooms controls the user may not use are hidden (queue add, remove, play, moderation by rank). | The website shows some and lets the server refuse. |
| D35 | Not used by the apps: REST `leaveroom`, `getroom`, `updatemember`; WS `change_seat`, `play_next`, `promote_host`, `demote_host`, `update_host_mode`. | The website uses none of them except `change_seat` (its theatre seats, left out by D14); `set_user_role` and `updateroom` + `refresh_room` cover the rest. The apps still handle the `hosts_update` and `members_update` (`silent`) messages these cause when a website user sends them. |

---

## 6. Dropped or not wanted

| Item | Why |
| --- | --- |
| c11 “Add to list…” picker (`additem` from the title page) | Not a website function: the site's JS never calls `additem`. The share list toggle, the fixed empty-list text and “Copy titles in” cover adding. (`additem` is used only for Undo.) |
| c3 “reachable from review authors” | The website does not link review authors to profiles (`title.js` has no `/user/` link); only list owners and your own profile link there. |
| c10 provider filter for Unmatched | The website has none; `/jsonc/unmatched/providers` is used only for logos. |
| c8 avatar builder | Optional in the audit; website-only this round (D10). |
| c2 theatre seats, speech bubbles, emoji picker | Cosmetic desktop features (D14). |
| `/jsonc/unmatched/providers` download | Replaced by the config provider list (D11). |
| REST `leaveroom`/`getroom`/`updatemember`, WS `play_next`/`promote_host`/`demote_host`/`update_host_mode` | Not used by the website (D35). WS `change_seat` is used by the website's theatre seats, left out on phones (D14). |
| Refuted audit items: Sign in with Apple accounts on Android/web; launching the R8 release build in CI | Refuted by both skeptics: a deliberate site design, and CI hardening rather than a gap. |
| No audit item was judged not real | c-items are confirmed; p0, p2, p3 verified real in the source (§0); p1, p4, p5 are real iPhone gaps kept as next-round targets (§3). |

---

## Appendix A. Endpoint reference (this round)

| Endpoint | Method | CSRF | Sign-in | Used by |
| --- | --- | --- | --- | --- |
| `inputs/getdata.php` `func=login do=get` | POST | yes | — (empty = none) | F1, F11.6, F12.5 |
| `inputs/getdata.php` `func=profile do=get dowhat=getprofile` / `updateprofile` | POST | yes | yes | F12 |
| `inputs/getdata.php` `func=userlist …` (getlists, getitems, delitem, additem, updateprivacy, emptylist, copyitems, reorderlist, setdefaultshare) | POST | yes | yes | F10 |
| `inputs/getdata.php` `func=viewlist do=get hash` | POST | yes | no | F11.3 |
| `inputs/getdata.php` `func=viewuserlist do=get hash listtype` | POST | yes | no | F11.5 |
| `inputs/getpubliclists.php` `page` | POST | sent (not checked) | no | F11.2 |
| `inputs/getpublicprofile.php` `hash` | POST | sent (not checked) | no | F11.4 |
| `/jsonc/title/<id>` (`maintitle`, `episodeinfo`, `episodes`, `episodewatch`) | GET | no | no | F5, F6 |
| `/jsonc/type/<type>[/<genre>][/<offset>]` | GET | no | no | F7 |
| `/jsonc/prov/<source>/info`, `/jsonc/prod/<id>/info` | GET | no | no | F9 |
| `/jsonc/unmatched/<offset>` | GET | no | no | F13 |
| `/watch/<base64 json>` | GET (opened outside the app) | no | no | F6 |
| `/mobileconfig.json` (`app.version`, `app.minVersion`, `app.playStoreUrl`) | GET | no | no | F1, F2 |
| `inputs/rooms.php` (listrooms, getguestauth, getauth, createroom, joinroom, updateroom, deleteroom, togglefavorite) | POST | yes | per F14.2 | F14 |
| `inputs/room_counts.php` | GET | no | optional | F14.4 |
| `inputs/youtube.php?dowhat=<video_title or playlist>&id=` | GET | no | no | F14.9 |
| `wss://watchwhatwhere.com/websocket` | WebSocket | no (token) | token | F14 |

---

## Appendix B. Rooms WebSocket reference (from `ws_server.py`)

### B.1 Client → server

| `type` | Fields | Who may send (server check) | Notes |
| --- | --- | --- | --- |
| `auth` | `token` (32 lowercase hex, ≤ 60 s old, single use) | first message | A second `auth` on an authenticated socket is ignored. |
| `join_room` | `room_hash` (lowercase hex, 1-64) | after `auth_ok` | Guests: public rooms only. Registered: banned → refused; private non-member → refused; public → auto-member. Joining another room leaves the current one. |
| `leave_room` | — | in a room | |
| `chat` | `message` (trimmed; cut to 500) | registered, not muted | 10 per 10 s with whispers. |
| `whisper` | `target_userid`, `message` (cut to 500) | registered, not muted | Target must be online in the room; echoed to the sender. |
| `queue_video` | `video_id` (`[A-Za-z0-9_-]{11}`), `title` (cleaned, ≤ 200) | `is_host` (see `canQueue`) | Duplicate ids refused; queue max 500 (oldest trimmed); auto-plays when idle. |
| `remove_queue` | `index` | `is_host` | Removing the playing index sets the index to −1 but playback continues. |
| `clear_queue` | — | `is_host` | State becomes idle; active host cleared (no `active_host_changed` is sent). |
| `play_at_index` | `index` | `is_host`; in `hostonly`/`approved` only the active host when there is one | |
| `playback_control` | `action` `pause`/`resume`/`seek`, `time` (seconds, clamped 0…604800) | the active host (any active host qualifies) | Broadcast to everyone except the sender. |
| `video_ended` | — | the active host | Plays the next item, looping to 0; empty queue → idle and `video_ended` broadcast. |
| `video_unavailable` | — | the active host | Removes the playing item and plays the next. |
| `request_sync` | — | anyone in the room | The server forwards `sync_request` to one other client that `is_host`, or answers the error “No host connected to sync from”. |
| `sync_response` | `requester`, `time`, `playing` | anyone in the room | Forwarded to the requester. |
| `refresh_room` | — | owner | Reloads settings from the DB and broadcasts `room_refreshed`. |
| `set_user_role` | `userid`, `role` (`ismod`/`ishost`/`ismuted`/`isbanned`), `value` (bool) | owner or mod; not self; not guests; a mod only on lower ranks | Broadcasts `user_role_updated`; a ban also removes every socket of that user with `kicked`. |
| `kick_user` | `userid` | owner or mod; target online and registered (a guest target is ignored); a mod only on lower ranks | Every socket of the target gets `kicked` and leaves; no `error` is sent when refused. |
| `make_host` | `userid` | owner or mod; target online and registered | Broadcasts `active_host_changed`. |
| `get_members_list` | `filter` (`all`/`mods`/`hosts`/`banned`/`muted`), `page` (from 0) | owner or mod | 20 a page. |
| *(not used)* `change_seat`, `play_next`, `promote_host`, `demote_host`, `update_host_mode` | | | D35 |

### B.2 Server → client

| `type` | Fields |
| --- | --- |
| *(all ids)* | User ids are strings everywhere in this protocol (registered: digits, from `getauth`'s `(string) $myuser->userid`; guests: `guest_<16 hex>`); compare them as strings. |
| `auth_ok` | `userid`, `is_guest` |
| `error` | `message` (B.4) |
| `room_state` | `room` `{hash, name, description, privacy, host_mode, owner:{userid, name}}`, `active_host_id` (string or null), `members` [member], `current_video` (`{video_id, title, state:"playing"/"paused"/"idle", time, started_at, queue_index}` or null), `video_queue` [`{video_id, title, added_by}`], `current_queue_index` (−1 = none), `chat_history` (up to 50 `chat` objects), `my_membership` `{isfavorite:"yes"/"no"}` (registered only) |
| member | `{client_id, userid, seat_index, name, picture, role:"owner"/"host"/"mod"/"", ishost, ismod, ismuted, isbanned (bools), is_active_host}` — one per connection |
| `members_update` | `members`, and `joined` `{userid, name}` or `left` `{userid, name}`, or `silent: true` |
| `chat` | `client_id`, `userid`, `name`, `picture`, `message`, `time` (float seconds) |
| `whisper` | `from_userid`, `to_userid`, `name` (sender), `to_name`, `message`, `time` |
| `queue_update` | `video_queue`, `current_queue_index` |
| `video_loaded` | `video_id`, `title`, `started_at` (server seconds), `queue_index` |
| `playback_control` | `action`, `time` |
| `video_ended` | — |
| `active_host_changed` | `active_host_id` (or null), `active_host_name` (or null) |
| `sync_request` | `requester` |
| `sync_response` | `time`, `playing` |
| `hosts_update` | `host_mode`, `message` |
| `user_role_updated` | `userid`, `roles` `{ishost, ismod, ismuted, isbanned: "yes"/"no"}` or `{}` |
| `room_refreshed` | `room` (same shape as in `room_state`) |
| `members_list` | `members` [`{userid, name, ismod, ishost, ismuted, isbanned ("yes"/"no"), isowner (bool)}`], `total`, `page`, `filter` |
| `kicked` | `message` |

### B.3 Limits

- Per connection, checked before dispatch; messages over budget are **dropped** (never a disconnect): every frame 40/s, burst 1200 (a frame costs 1 + its size / 16 KiB); every type except `queue_video` 20/s, burst 60, costs `join_room` 10, `refresh_room` 5, `change_seat` 5, `play_at_index`/`play_next`/`remove_queue`/`clear_queue`/`video_ended`/`video_unavailable` 4, `get_members_list`/`set_user_role`/`kick_user`/`make_host`/`promote_host`/`demote_host`/`update_host_mode` 3, others 1; `queue_video` 10/s, burst 1040. Notices: “Too many messages, slow down.” (at most every 2 s) and, for `queue_video`, “<n> video(s) could not be added to the queue: too many at once. Wait a minute, then add them (it) again.”
- Chat and whispers: 10 per 10 s per connection.
- Frames at most 1 MiB (`max_size=2**20`; a bigger frame closes the connection). The server pings every 20 s (websockets default `ping_interval`/`ping_timeout`).
- Chat history: 100 kept in memory per room, 50 sent on join (`room_state.chat_history`); normally lost when the room empties (the server drops an empty room from memory unless it is still saving queue changes) and always when the server restarts.

### B.4 Error messages and what the apps do

| Message | Before `room_state` | After |
| --- | --- | --- |
| “Invalid or expired auth token” | new token, `auth` once more; then reconnect | — |
| “Not authenticated” | (never sent by a correct client) reconnect | — |
| “Missing room hash”, “Room not found” | Room not found screen | Room not found screen |
| “Guests can only join public rooms” | Sign in to join screen | — |
| “You are banned from this room” | Banned dialog → Rooms list | Banned dialog → Rooms list |
| “Not a member of this room” | Cannot join room + message | system message |
| “Could not join the room right now. Please reload the page to try again.” | Cannot join room, “Could not join the room right now. Please try again.” + Try again | system message |
| “Guests cannot chat. Sign in to participate.”, “Slow down! Too many messages.”, “You are muted in this room”, “User is not online”, “Not a host”, “Invalid YouTube video id”, “This video is already in the queue”, “No more videos in queue”, “No host connected to sync from”, “Only the owner can promote hosts”, “Only the owner can demote hosts”, “Cannot modify guest users”, “Cannot modify someone at or above your rank”, “Too many messages, slow down.”, the `queue_video` drop notice, “Unknown message type: …” | Cannot join room + message | system message “⚠️ <message>” |

---

## Appendix C. Rooms player page (shared HTML)

Both apps bundle this page unchanged (Android `app/src/main/assets/rooms_player.html`; iPhone a bundle resource) and load it with the site origin so the YouTube embed sees `https://watchwhatwhere.com`, like the website:
- Android: `webView.loadDataWithBaseURL("https://watchwhatwhere.com/rooms-player", html, "text/html", "utf-8", null)`. Nothing is fetched from that URL; it only sets the page origin.
- iPhone: `webView.loadHTMLString(html, baseURL: URL(string: "https://watchwhatwhere.com/rooms-player"))`.

WebView settings (Android; iPhone equivalents in brackets): JavaScript on; DOM storage on; `mediaPlaybackRequiresUserGesture = false` [`mediaTypesRequiringUserActionForPlayback = []`, `allowsInlineMediaPlayback = true`]; file and content access off; `setSupportMultipleWindows(false)`, `javaScriptCanOpenWindowsAutomatically = false`; no `addJavascriptInterface` [no script message handlers]; background black. `WebViewClient.shouldOverrideUrlLoading(view, request)` returns true for every main-frame navigation (`request.isForMainFrame`): when the URL is `https` and its host is `youtube.com`, `www.youtube.com`, `m.youtube.com` or `youtu.be` it is opened outside with `openExternal` (YouTube's own logo/title links, which reach the main frame because multiple windows are off), anything else is ignored. For subframe navigations it returns false for `https` URLs (the player `<iframe>` and whatever YouTube loads inside it, such as its consent page) and true for every other scheme (`intent:`, `market:`, `http:` and the like are never followed); the page's own `loadDataWithBaseURL` is not passed to it [`decidePolicyFor` cancels main-frame navigations other than the initial load (opening YouTube hosts outside, as above) and allows `https` subframe navigations (`navigationAction.targetFrame?.isMainFrame == false`), cancelling other schemes]. `onRenderProcessGone` returns true and the player is re-created (then `apply()`). The WebView is paused/resumed with the screen (F14.13) and destroyed with it.

Legacy cookies: app versions before 1.1.0 (1.0.6 is the last in the repository history) kept the site session in the WebView cookie store (`CookieManager`, which their WebView sign-in dialog also filled); 1.1.0 moved it to `PersistentCookieJar` but never cleared the old store, so an updated install can still hold old site cookies there. Before the first player WebView is created on an install, the app calls `CookieManager.getInstance().removeAllCookies(null)` once (preference flag `webview_cookies_cleared`), so the player page (whose origin is the site) never sees a site cookie. [iPhone: the player WKWebView uses `WKWebsiteDataStore.nonPersistent()`, so no site cookie can be in it.]

Bridge: the app calls the functions below with `evaluateJavascript` (arguments JSON-encoded) and polls `ww.poll()` every 250 ms while the screen is started. The poll result is a JSON string, so the value `evaluateJavascript` hands back is a JSON string literal that must be decoded twice. Player states are YouTube's: −1 unstarted, 0 ended, 1 playing, 2 paused, 3 buffering, 5 cued. If `ready` is not true within 15 s, or an `apierror` event arrives, the app shows F14.10.6's “Couldn't load the YouTube player…” with Retry (reload the page).

```html
<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no">
<meta name="color-scheme" content="dark">
<meta name="referrer" content="strict-origin-when-cross-origin">
<style>
  html, body { margin: 0; height: 100%; background: #000; overflow: hidden; }
  #player { position: absolute; top: 0; left: 0; width: 100%; height: 100%; }
</style>
</head>
<body>
<div id="player"></div>
<script>
(function () {
  'use strict';
  var player = null, ready = false, pending = null, events = [];
  function push(e) { e.at = Date.now(); events.push(e); if (events.length > 100) events.shift(); }
  function safe(f) { try { return f(); } catch (err) { return null; } }
  function applyPending() {
    if (!ready || !pending) return;
    var p = pending; pending = null;
    var args = { videoId: p.id, startSeconds: p.start };
    if (p.play) { player.loadVideoById(args); } else { player.cueVideoById(args); }
  }
  window.ww = {
    load: function (id, start, play) {
      if (typeof id !== 'string' || !/^[A-Za-z0-9_-]{11}$/.test(id)) { return false; }
      pending = { id: id, start: Math.max(0, Math.floor(Number(start) || 0)), play: !!play };
      applyPending();
      return true;
    },
    play: function () { if (ready) { safe(function () { player.playVideo(); }); } },
    pause: function () { if (ready) { safe(function () { player.pauseVideo(); }); } },
    seek: function (t) { if (ready) { safe(function () { player.seekTo(Math.max(0, Number(t) || 0), true); }); } },
    stop: function () { pending = null; if (ready) { safe(function () { player.stopVideo(); }); } },
    poll: function () {
      var out = { ready: ready, events: events.splice(0, events.length) };
      if (ready) {
        out.state = safe(function () { return player.getPlayerState(); });
        out.time = safe(function () { return player.getCurrentTime(); }) || 0;
        out.duration = safe(function () { return player.getDuration(); }) || 0;
        var d = safe(function () { return player.getVideoData(); });
        out.videoId = d && d.video_id ? d.video_id : null;
        out.title = d && d.title ? d.title : null;
      }
      return JSON.stringify(out);
    }
  };
  window.onYouTubeIframeAPIReady = function () {
    player = new YT.Player('player', {
      width: '100%',
      height: '100%',
      host: 'https://www.youtube.com',
      playerVars: { autoplay: 0, controls: 1, rel: 0, iv_load_policy: 3, fs: 0, playsinline: 1, origin: 'https://watchwhatwhere.com' },
      events: {
        onReady: function () { ready = true; push({ type: 'ready' }); applyPending(); },
        onStateChange: function (e) {
          push({ type: 'state', state: e.data, time: safe(function () { return player.getCurrentTime(); }) || 0 });
        },
        onError: function (e) { push({ type: 'error', code: e.data }); }
      }
    });
  };
  var s = document.createElement('script');
  s.src = 'https://www.youtube.com/iframe_api';
  s.async = true;
  s.onerror = function () { push({ type: 'apierror' }); };
  document.head.appendChild(s);
})();
</script>
</body>
</html>
```

The page shows YouTube's own controls (`controls: 1`) and is never covered by app UI (YouTube API terms: the player stays visible, at least 200 × 200 px; on a 360 dp phone the 16:9 player is 360 × 202 dp).

---

## Appendix D. Android test checklist (app/src/test)

Each line is at least one unit test; fixtures are JSON copied from the shapes in this spec.

- **F1** `SessionCheckPolicy` (5-minute and 15-minute rules, failed check, rotation); the confirming check: empty `func=report` reply + valid session → “The site couldn't do that right now. Please try again later.”, state stays signed in; empty reply + no session → signed out; reuse within 30 s.
- **F2** `UpdateBanner.shouldShow` truth table.
- **F4** signed-out title state: action bar model present, no tag request; during the first session check with a remembered account no sign-in buttons and no tag request, then the tags once it answers signed in (a guest is signed out at once); an action answered after the app signed out leaves the bar signed out.
- **F5** episode title id order; `{}` `maintitle`/`episodeinfo`; the title 1443950 fixture.
- **F6** `ewId`/`ewNum`; grouping, dedupe, labels (`S2E4`, `S2`, `Specials E3`, `Specials`), row order, tile order, `single`, preference order with hidden tiles; the open sheet's tile found by its key, none when it is gone; watch URL bytes (`{"id":1668068,"wid":5223278}` → its Base64); the free badge rule (`free` yes, `ads` no; without an `episodewatch` array the episode's `wu` list decides).
- **F7** `supportsGenres`.
- **F8** provider search filter (case, accents, source id, blank).
- **F9** info parsing; italics renderer; flag from country code.
- **F10** field maps for delitem, additem, updateprivacy, emptylist, copyitems, reorderlist; reorder order with hidden ids appended; Undo order; copy-in link extraction (full URL, `www.`, trailing slash, `?query`, `#fragment`, upper-case hex → the lower-case hash; `watchlist`, `…/user/<hash>/seenlist` and empty input refused) and result texts; privacy result texts; a reload on its way (or asked for) during a removal, its Undo or a new order doesn't bring the old titles back; a restored Reorder whose titles fail to load keeps its order; Snackbar messages show once (leaving uses them up, a rotation shows them again).
- **F11** parsers for getpubliclists, getpublicprofile, viewlist, viewuserlist (success and each error shape); age formatter; owner badge phrases; adult filter applied; empty public-func reply is “unavailable”, not a sign-out.
- **F12** getprofile parsing with defaults; updateprofile fields (with and without photo); error join; Back waits while a Save runs; photo pipeline with a fake encoder (quality steps, 384 px fallback, failure); welcome pending once; a welcome closed during its save lets the save finish (session check on success, the Snackbar on failure) and a sign-out drops its result.
- **F13** paging (offset growth, stop on short page, 404, `[]`); keyword rule; year extraction; provider lookup with unknown source; `http://` poster URLs upgraded to `https://`.
- **F14** server message parsing (every type in B.2); reducer (room_state, members_update, queue_update incl. an empty queue → IDLE with the active host cleared, video_loaded, video_ended, playback_control, active_host_changed, user_role_updated incl. `{}`, room_refreshed, hosts_update, kicked); chat history de-duplication on a second `room_state`; reconnect-attempt error handling (retry vs end); Members-panel toggle visibility by rank; permission functions (`canQueue`, `canPlayAt`, `canRemove`, `isActiveHost`, `canModerate`, `canActOn` across ranks and modes); YouTube video and playlist id regexes; room link/code parser; reconnect schedule; chat rate guard; clock offset from a `Date` header; expected position; echo window and unsynced detection; error-code actions and the 3-error guard; playlist add cap and its messages; hidden users; report text template; open-flow decisions for each `joinroom` and join `error`.
