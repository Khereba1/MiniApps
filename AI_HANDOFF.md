# MiniApps: handoff notes for an AI assistant

Paste this file together with the project zip when asking an AI to change the app.
The family-wide rules are in STANDARD.md (ask the owner to attach it if missing).

## What this is
MiniApps (ميني ابس) is a small Android container: the owner adds HTML files from his phone and websites,
each one opens inside its own isolated WebView (own storage/cookies), and the list keeps them forever.
It was built so a standalone "متابعة الطلاب" HTML page keeps its localStorage inside an app.
Owner: Ahmed Khereba (Egyptian, phone only, writes Egyptian Arabic mixed with English technical terms).
Reply to him in Egyptian Arabic, technical terms in English.

- Java + Android Views (NO Jetpack Compose, no Kotlin sources yet). Source package / namespace / applicationId:
  `com.miniapps.app`. minSdk 24, compileSdk 35, targetSdk 34. Developer name: Khereba1.
- INTERNET permission IS required: site items and HTML pages that pull remote assets (fonts, CDNs) need it.
  It is the only permission.
- UI language: Arabic only, RTL. Font: Cairo, bundled in `app/src/main/assets/fonts` (regular + bold).
- Current version: 1.0 (versionCode 1). Treat that as the baseline for every future change.

## How it is built (IMPORTANT)
The owner has only a phone. There is NO local build. Code is pushed from Termux to GitHub and GitHub Actions
(`.github/workflows/build.yml`) builds the APK with Gradle 8.10.2, AGP 8.7.3, Kotlin plugin 2.0.21 (installed but
unused by the Java code), JDK 17, compileSdk 35 / build-tools 35.0.0. There is no gradle wrapper: the workflow
installs Gradle itself, so do not add `gradlew`.
- The release is signed from the GitHub Secrets `KEYSTORE_*` (see `setup_signing.sh`); without them it falls back
  to the debug key so the build never fails. Never commit a keystore, never ask for one.
- You cannot compile: be conservative. A mistake shows up only as a failed Actions run.
- Do not bump AGP/Gradle/library versions without a real reason, and check that the exact version exists.

## Files
`app/src/main/java/com/miniapps/app/`
- `MainActivity.java` — home screen: two-tone wordmark header, item list (cards: icon + name + one subtitle line),
  three-dot per-item menu (فتح / إعادة تسمية / التفاصيل / حذف), + button opening the add sheet (two tabs:
  موقع برابط / ملف HTML من الموبايل), incoming-file choice sheet ("إضافة للتطبيق" / "فتح فقط") with duplicate
  detection, backup/restore launchers, crash log to `Downloads/MiniApps/crash.txt`.
- `ViewerActivity.java` — the viewer: WebView per item, per-item WebView profile, local file serving, Chrome-like
  status/nav bar colouring, in-app link handling (only WhatsApp/Telegram/tel/mail leave the app), downloads
  (DownloadManager, blob:, data:) to `Downloads/MiniApps`, the "الملف مش موجود" / "الصفحة مش راجعة" screens.
- `ItemStore.java` — `items.json` in `filesDir` + one folder per item: `filesDir/items/<id>/`.
- `Item.java` — the model (id, type file|site, name, label, url, sizeBytes, addedAt, lastOpenedAt).
- `BackupManager.java` — full backup/restore as a zip of the whole data dir (caches skipped).
`app/src/main/res/`
- `drawable/ic_*.xml` — all icons are SVG-style vector drawables (the owner does not want emoji anywhere).
- `values/colors.xml`, `values/strings.xml`, `values/styles.xml` — dark palette, gold accent, Cairo applied in code.
`app/src/main/assets/fonts/` — `cairo-regular.ttf`, `cairo-bold.ttf`. These ARE the app's font: never drop them
from a shared zip.

## Invariants: do not break these
1. A file item's page is ALWAYS `filesDir/items/<id>/index.html`. Nothing else is served.
2. Import order: write to a temp file inside the item folder -> rename to `index.html` -> verify length > 0 ->
   only then `store.add(item)`. If any step fails, delete the item folder and tell the user. Never add the item
   to the list before its page exists.
3. The bottom sheet closes on a row tap, but closing it must NOT delete the staged temp file
   (`cache/incoming.html`): the row action runs ~190 ms later and still needs it. `hideSheet(false)` from a row,
   `hideSheet()` (deletes) only for dim/back dismissal.
4. Local files are served by `ViewerActivity.serveLocal()` through `WebViewAssetLoader` with a custom PathHandler
   that always returns a real status code. Do NOT go back to `InternalStoragePathHandler`: for a missing file it
   returns `WebResourceResponse(null, null, null)` whose status code is 0, and Chromium turns that into
   `net::ERR_INVALID_RESPONSE` (this was the reported bug).
5. A missing or empty page must show `showFileMissing()` (Arabic screen + "إعادة استيراد الملف"), never the
   WebView's own error page. Main-frame load errors go to the "الصفحة مش راجعة" screen; cancelled loads
   (`-3`) are ignored.
6. Each item keeps its own WebView profile (`WebViewCompat.setProfile`, MULTI_PROFILE) so two items of the same
   site can hold two different logins. Do not merge profiles.
7. UI rules from the owner: Cairo everywhere, vector icons (no emoji), actions behind a three-dot menu instead of
   rows on the card, dialogs/sheets in the app's own style, RTL Arabic.
8. Backup/restore must keep covering the whole data dir (items + files + per-item web storage).

## REQUIRED answer format (the owner has only a phone + Termux)
1. Briefly say what you changed and why (Egyptian Arabic, technical terms in English).
2. Deliver ONE zip containing only the changed/new files, complete (never snippets or diffs), paths relative to
   the project root. Name it `miniapps-fix1.zip`, `miniapps-fix2.zip`, ... (app-name prefix + fixN).
   If you cannot create a zip, give each file in full in its own code block with its path, and say so.
3. Raise `versionCode` (+1) and `versionName` in `app/build.gradle.kts` for every functional change, and include
   that file. Current baseline: versionCode 1 / versionName "1.0".
4. Give the install command, ready to copy:
   `cd ~/miniapps && unzip -o "$(ls -t ~/storage/downloads/miniapps-fix*.zip | head -1)" -d . && git add . && git commit -m "short message" && git push`
   (GitHub repo: Khereba1/MiniApps, APK: github.com/Khereba1/MiniApps/releases/tag/latest)
5. Say honestly that nothing was compiled or tested, and what to check first on the phone.
6. If the build fails, the owner sends lines containing `e: ` from the Actions log; fix only those.

## Signing and sharing
The stable signing key lives in GitHub Secrets (KEYSTORE_BASE64, KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD).
Never print, commit or ask for them, and never ask for the backup folder `Download/miniapps-KEY-BACKUP`.
`bash share_zip.sh` builds a clean `<folder>-for-AI.zip` (no keys, env files, build output or APKs) for sharing.
