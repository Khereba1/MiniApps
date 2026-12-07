# MiniApps (ميني ابس) — AI handoff

This file is the whole brief. It is self-contained: you do not need any other document, and you
should not ask the owner for one.

You are changing **MiniApps**, an Android app owned by Ahmed Khereba (GitHub `Khereba1`). He works
only from an Android phone in Termux: no computer, no Android Studio, no coding background. He
cannot compile, run or debug anything locally. He pushes to GitHub and GitHub Actions builds the
APK. Every change you send ships blind, so be conservative, re-read the invariants below before
writing code, and say honestly what you did not verify.

## 1. The app

- **Name:** MiniApps (ميني ابس) · **version 1.0** (`versionCode 1`)
- **applicationId / namespace:** `com.miniapps.app` (this app is the one exception to the family
  package rule; do not rename it, the installed app would become a second app)
- **SDK:** minSdk 24, targetSdk 34, compileSdk 35
- **Language:** Arabic only, RTL. Font: Cairo, bundled.
- **Permissions:** INTERNET only. That is deliberate and is the only one.
- **allowBackup:** false · **usesCleartextTraffic:** true (some local HTML pages and sites are
  plain http)

A small container app: the owner adds HTML files from his phone or websites, and each one opens in
its own isolated WebView with its own storage and cookies. The list keeps them forever.

Why it exists: he had a standalone "متابعة الطلاب" (student tracking) HTML page that stores its data
in `localStorage`. Opened from a file manager that storage disappears; inside this app it stays.

What it does:

- Add an item: a site by URL, or an HTML file from the phone (file picker, share sheet, or "open
  with" from another app).
- Each item opens in its own WebView with its own profile, so two items of the same site can hold
  two different logins.
- Per-item three-dot menu: فتح / إعادة تسمية / التفاصيل / حذف.
- Incoming-file choice sheet when a file is shared in: "إضافة للتطبيق" or "فتح فقط", with duplicate
  detection.
- Downloads from a page go to `Downloads/MiniApps` through `DownloadManager` (including `blob:` and
  `data:` links).
- Links: only WhatsApp, Telegram, `tel:` and `mailto:` leave the app; everything else stays inside.
- Full backup and restore of the whole data directory as a zip.
- A crash log written to `Downloads/MiniApps/crash.txt`.

It is not a browser: no tabs, no bookmarks, no history, no sync.

## 2. Stack and versions

**Java + Android Views.** No Kotlin sources, no Jetpack Compose, no architecture library.

| Piece | Version |
| --- | --- |
| Gradle | 8.10.2 (installed by the workflow, there is no wrapper in the repo) |
| AGP | 8.7.3 |
| Kotlin plugin | 2.0.21 (present in the build, unused by the Java code — leave it alone) |
| JDK | 17 |
| androidx.webkit | 1.9.0 |

**You may change the stack, the libraries, the minSdk and the targetSdk** when the app needs it —
a smaller or faster APK, a better library, a newer API level, even moving to Kotlin. The table above
is a starting point, not a requirement. Two rules:

1. Every version you pick must actually exist in the repository it comes from. Check it; never
   guess a version number. A wrong version is a failed build the owner cannot debug.
2. If you change a version or a library, say so in your answer, with the reason.

What "professional" means to this owner: a real designed interface (not the default template look),
a small APK, fast start, Arabic and RTL done properly, and no permission the app does not need.
Concretely for this app: Cairo everywhere, vector icons (he does not want emoji anywhere), actions
behind a three-dot menu instead of rows on the card, dialogs and sheets in the app's own dark/gold
style.

## 3. Files (`app/src/main/java/com/miniapps/app`)

- `MainActivity.java` — home screen: two-tone wordmark header, the item list (cards with icon, name
  and one subtitle line), the per-item menu, the "+" add sheet with two tabs (موقع برابط / ملف HTML
  من الموبايل), the incoming-file choice sheet, the backup/restore launchers, and the crash log.
- `ViewerActivity.java` — the viewer: one WebView per item, per-item profile, local file serving,
  status/nav bar colouring, link handling, downloads, and the "الملف مش موجود" and "الصفحة مش راجعة"
  screens.
- `ItemStore.java` — `items.json` in `filesDir` plus one folder per item at `filesDir/items/<id>/`.
- `Item.java` — the model: id, type (file|site), name, label, url, sizeBytes, addedAt, lastOpenedAt.
- `BackupManager.java` — full backup and restore as a zip of the whole data directory (caches skipped).

Resources: `res/drawable/ic_*.xml` (all vector icons), `values/colors.xml` (dark palette, gold
accent), `values/strings.xml`, `values/styles.xml`. Assets: `assets/fonts/cairo-regular.ttf` and
`cairo-bold.ttf` — **these are the app's font; never drop them from a shared zip.**

## 4. Invariants — do not break these

1. A file item's page is **always** `filesDir/items/<id>/index.html`. Nothing else is served.
2. Import order: write to a temp file inside the item folder → rename to `index.html` → verify the
   length is > 0 → only then `store.add(item)`. If a step fails, delete the item folder and tell the
   user. Never add an item to the list before its page exists.
3. The bottom sheet closes on a row tap, but closing it must **not** delete the staged temp file
   (`cache/incoming.html`): the row action runs about 190 ms later and still needs it. Use
   `hideSheet(false)` from a row; `hideSheet()` (deletes) only for a dim/back dismissal.
4. Local files are served by `ViewerActivity.serveLocal()` through `WebViewAssetLoader` with a custom
   `PathHandler` that always returns a real status code. Do **not** go back to
   `InternalStoragePathHandler`: for a missing file it returns `WebResourceResponse(null, null, null)`
   whose status is 0, and Chromium turns that into `net::ERR_INVALID_RESPONSE`. That was a real
   reported bug.
5. A missing or empty page must show `showFileMissing()` (Arabic screen with "إعادة استيراد الملف"),
   never the WebView's own error page. Main-frame load errors go to "الصفحة مش راجعة"; cancelled
   loads (`-3`) are ignored.
6. Each item keeps its own WebView profile (`WebViewCompat.setProfile`, MULTI_PROFILE). Do not merge
   profiles — separate logins per item is the feature.
7. Backup and restore must keep covering the whole data directory: items, their files, and their
   per-item web storage.
8. Never name a method `setX` when a field `X` exists with a getter clash; and keep every new string
   in `values/strings.xml` (Arabic is the default locale here, so it is the only strings file).
9. Bump `versionCode` (+1) and `versionName` in `app/build.gradle.kts` with every functional change.

## 5. Build and release (how the APK is made)

- Workflow: `.github/workflows/build.yml`, runs on every push to `main` and on manual dispatch.
- It installs JDK 17, Android SDK 35 + build-tools 35.0.0, and Gradle 8.10.2 (there is **no**
  `gradlew` in this repo — do not add one).
- Signing: the keystore and passwords come from GitHub Actions secrets (`KEYSTORE_BASE64`,
  `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`), set up by `setup_signing.sh`. Without them the
  workflow signs with a temporary debug key so the build never fails, but that APK cannot update the
  installed app. **Never ask the owner for the keystore, its password, or the secrets, and never
  commit them.** The backup lives on his phone at `Download/miniapps-KEY-BACKUP`.
- Output: artifact `app-release`, and the **`latest`** release:
  `github.com/Khereba1/MiniApps/releases/tag/latest` (file `MiniApps.apk`), replaced on every
  successful build.
- `bash share_zip.sh` builds a clean `<folder>-for-AI.zip` without keys, env files, build output or
  APKs, for sending the project to an AI.

## 6. What to send back (exact format)

1. A short answer in plain language: what you changed and why. The owner writes Egyptian Arabic
   mixed with English technical terms; reply the same way.
2. **One zip named `miniapps-fix1.zip`, `miniapps-fix2.zip`, …** (app name + `fix` + number, never a
   bare `fix1.zip`). It contains **only the changed and new files, complete** — never snippets,
   never diffs — with paths relative to the project root, e.g.
   `app/src/main/java/com/miniapps/app/ViewerActivity.java`.
   If you cannot produce a zip, give each file in full in its own code block with its path and say so.
3. `app/build.gradle.kts` included, with `versionCode` +1 and `versionName` raised (current baseline
   1 / "1.0").
4. The install command, ready to copy:
   `cd ~/miniapps && unzip -o "$(ls -t ~/storage/downloads/miniapps-fix*.zip | head -1)" -d . && git add . && git commit -m "short message" && git push`
5. One honest line that nothing was compiled or tested, and what to check first on the phone.
6. If the build fails, the owner sends the lines containing `e: ` from the Actions log. Fix only
   those lines.

## 7. How to test it (the owner has no computer)

After the push, wait for the Actions run, then install `MiniApps.apk` from the `latest` release over
the old one. Check in this order: the app opens and the existing items are still listed; open the
student-tracking item and confirm the data is still there; add a site by URL; add an HTML file from
the phone and confirm it opens; share a file into the app and try both choices; rename and delete an
item; run a backup and restore it. If it crashes, `Downloads/MiniApps/crash.txt` has the log.

## 8. Current state

- Version 1.0 is the first release, built the same day it was created. It works for its purpose: one
  HTML page that keeps its `localStorage` inside an app.
- It is the smallest app in the family and the easiest to extend. If you add a feature, keep it that
  way — this app's value is that it has no server, no account and no dependency.
