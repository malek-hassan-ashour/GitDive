# GitDive

**A native Android app for discovering open-source Android apps from GitHub and F-Droid with verified downloads.**

GitDive searches GitHub repositories and F-Droid packages, checks whether a project actually publishes an installable APK, and downloads it through a WorkManager-based pipeline that validates HTTPS redirect hops, SHA-256 digests (when published), and APK signing certificates via `PackageManager` before offering installation.

---

## What it does

### Home
Search entry point, hero banner, category grid (Android, Web, Media, Libraries, Games), a **Suggested for you** card verified against the catalog, a trending carousel (`topic:android-app stars:>100`), and a short privacy summary.

### Discover (Fresh Discover + Categories)
- Real-timestamp Fresh Discover windows: **Last hour**, **Today**, **This week**, **New releases**, and **Recently updated**, backed by GitHub search qualifiers (`pushed:>`, `created:>`) sorted by recency.
- Category browsing across 10 categories with **Apps / Projects / All** scope filters.
- Merges F-Droid entries where relevant, with explicit source badges (**GitHub**, **F-Droid**, **GitHub + F-Droid**).
- Displays real timestamps; when a query is rate limited, shows an honest empty state with no fake items or invented counters.

### Search
Free-text search (500 ms debounce, 2-character minimum) merging GitHub results with F-Droid results (streaming `index-v2.json` parser, `/api/v1/packages/{packageName}` lookup, and catalog package mapping). Each result is labelled by source. Search history is stored in Room.

### Repository detail
Header with avatar, name, source badge, honest state badge, license, language, description, stats, and follow / collection / favorite actions. When an F-Droid package is known (from the curated catalog, homepage, or README link), shows an **F-Droid** card with version, size, SHA-256 (when available), and a direct verified download button. Lists GitHub releases (including asset `digest` SHA-256 when provided) and renders the README with Markwon + Coil.

### Verified Downloads (WorkManager)
Replaces `DownloadManager` with a WorkManager-backed download engine (`DownloadEngine` + `VerifiedDownloadWorker`):
- **HTTPS only** with hop-by-hop redirect validation against an allowlist (`github.com`, `objects.githubusercontent.com`, `release-assets.githubusercontent.com`, `raw.githubusercontent.com`, `f-droid.org`, and F-Droid mirrors).
- Streams to a `.part` file with HTTP `Range` resume support.
- After download, verifies **SHA-256** against the upstream digest (when available and enabled in Settings), then verifies APK package ID and signing certificate via `PackageManager`.
- Atomically promotes `.part` to the final file and enables installation via `FileProvider` **only** once verification succeeds.
- Exposes progress, pause/resume, removal, and an expandable per-download **verification log**.

### Library (Room 2.7.0)
Backed by Room with entities for **favorites**, **collections** (with a `collection_favorites` join table), **follows**, **search history**, and **download records**. Existing v1 DataStore favorites and search history are migrated automatically on first run. Also displays four curated editorial collections.

### Settings
- **Appearance**: System / Light / Dark theme, 5 accent palettes (Ocean, Emerald, Indigo, Amber, Rose), and text scaling (`90%`–`120%`).
- **Language**: Arabic (default) and English with full RTL layout.
- **Network**: Optional GitHub personal access token, cache entry count, hourly API call count, and cache clearing.
- **Downloads**: Wi-Fi only constraint, checksum verification toggle, and storage location (`Download/GitDive/` or app-private folder).
- **Data**: Clear Room search history, export and import favorites & collections as JSON.
- **About**: Version, data sources, and privacy commitment.

### Honest content states

| State | Meaning |
| :-- | :-- |
| Ready to install | A real `.apk` asset exists in the latest stable release or on F-Droid |
| Has releases | Releases exist on GitHub, with no matching `.apk` asset |
| Source only | No releases were found |
| Unverified | Release lookup failed (e.g., rate limit or network error) |

## Requirements

| | |
| :-- | :-- |
| Android | 8.0 Oreo (API 26) and newer |
| Package | `com.gitdive.app` |
| Permissions | `INTERNET`, `REQUEST_INSTALL_PACKAGES` |
| Privacy | No analytics, no tracking, no ads, no login |

## Build & test

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

Release signing in `app/build.gradle.kts` reads `GITDIVE_KEYSTORE_PATH`, `GITDIVE_STORE_PASSWORD`, `GITDIVE_KEY_ALIAS`, and `GITDIVE_KEY_PASSWORD` from Gradle properties or environment variables (matching `.github/workflows/release.yml`). No secrets are committed; if those variables are absent, release builds stay unsigned rather than falling back to a debug keystore.

## Tech stack

- Kotlin 2.0.21, coroutines 1.9.0, Java 17 target
- Jetpack Compose (BOM 2024.10.01), Material 3, Navigation Compose 2.8.4
- Room 2.7.0 (via KSP 2.0.21-1.0.28) for favorites, collections, follows, search history, and download records
- DataStore Preferences 1.1.1 for app settings only
- WorkManager 2.10.0 for verified background downloads
- Retrofit 2.11.0, OkHttp 4.12.0, kotlinx.serialization 1.7.3
- Coil 2.7.0, Markwon 4.6.2
- JUnit 4, Robolectric 4.14.1, Compose UI Test, MockWebServer

## Data sources

- [GitHub REST API](https://docs.github.com/rest)
- [F-Droid API & index v2](https://f-droid.org/)

Built by Malek Hassan Ashour · Kotlin and Jetpack Compose
