<div align="center">

<img src="docs/app-icon.png" width="128" height="128" alt="GitDive app icon" />

</div>

# GitDive

**GitDive is a free, open-source Android app store for FOSS apps and a native F-Droid client, for anyone who installs APKs from GitHub or F-Droid.** It is also a GitHub Releases browser, so you can search both sources from one native app, check every APK before it touches your phone, and give a repository with zero stars the same chance as a famous one.

[![Latest release](https://img.shields.io/github/v/release/malek-hassan-ashour/GitDive?style=for-the-badge&label=latest%20release&color=2ea043&logo=github&logoColor=white)](https://github.com/malek-hassan-ashour/GitDive/releases/latest)
[![Release date](https://img.shields.io/github/release-date/malek-hassan-ashour/GitDive?style=for-the-badge&label=released&color=0b7285)](https://github.com/malek-hassan-ashour/GitDive/releases)
[![Downloads](https://img.shields.io/github/downloads/malek-hassan-ashour/GitDive/total?style=for-the-badge&color=0b7285&logo=github&logoColor=white)](https://github.com/malek-hassan-ashour/GitDive/releases)
[![Stars](https://img.shields.io/github/stars/malek-hassan-ashour/GitDive?style=for-the-badge&color=e3b341&logo=github&logoColor=white)](https://github.com/malek-hassan-ashour/GitDive/stargazers)
[![Forks](https://img.shields.io/github/forks/malek-hassan-ashour/GitDive?style=for-the-badge&color=6c5ce7&logo=github&logoColor=white)](https://github.com/malek-hassan-ashour/GitDive/forks)
[![Last commit](https://img.shields.io/github/last-commit/malek-hassan-ashour/GitDive?style=for-the-badge&color=6c5ce7&logo=git&logoColor=white)](https://github.com/malek-hassan-ashour/GitDive/commits/main)
[![Android](https://img.shields.io/badge/android-8.0%2B-3ddc84?style=for-the-badge&logo=android&logoColor=white)](#requirements)
[![Kotlin](https://img.shields.io/badge/kotlin-2.0.21-7f52ff?style=for-the-badge&logo=kotlin&logoColor=white)](#tech-stack)
[![Jetpack Compose](https://img.shields.io/badge/jetpack%20compose-material%203-4285f4?style=for-the-badge&logo=jetpackcompose&logoColor=white)](#tech-stack)

Every badge above is live. The release badge and the download counter update on their own the moment a new version is published.

---

## Why GitDive: GitHub Releases and F-Droid in one app

F-Droid only shows what F-Droid builds, and GitHub only shows what people already starred. GitDive reads both and ranks by what is real: release dates, update activity and freshness, not just stars. New apps and small repositories stay visible.

- **Apps and Projects are separated.** An installable release and a source-only repository are different things, and the app treats them that way. Search across both with the `All` scope when you want everything.
- **Fresh Discover.** A feed built on real publication timestamps: last hour, today, this week, new releases, recently updated.
- **A download engine that checks its work.** HTTPS only, redirects validated hop by hop against a trusted host list, staged in a temporary `.part` file with range resume, SHA-256 verified, package ID and signing certificate inspected before you install.
- **No account, no tracking.** Favorites, collections, follows, search history and download records live on the device in Room. No analytics SDK, no login, no cloud sync.

## Features

| | |
| :-- | :-- |
| **Discover** | Hero and search entry, category grid, Suggested and Trending this week, a refresh button that reloads both, an honest privacy card, and a fresh-window feed |
| **Fresh Discover** | Time-window explorer backed by GitHub qualifiers: last hour, today, this week, new releases, recently updated, with an honest empty state when a query is rate limited |
| **Search** | Free-text search with `Apps` / `Projects` / `All` scope, sorted by newest or best match, merging GitHub and F-Droid results with a source badge on every card |
| **Details** | Full repository metadata, release history with assets and sizes, README rendering, license, and an F-Droid card with version, size, SHA-256 and a direct download |
| **Downloads** | WorkManager queue, parallel segments, pause, resume, checksum verification, an expandable per-download verification log, and an install button that only appears after verification |
| **Library** | Favorites, custom collections, followed repositories, search history, and JSON export / import |
| **Settings** | Six sections: Appearance, Language, Network, Downloads, Data, About |
| **Appearance** | System / light / dark, five accent palettes, 90 to 120 percent text scaling |
| **Language** | Full English and Arabic, with proper RTL layout |

## Honest content states

| State | Meaning |
| :-- | :-- |
| Ready to install | A real `.apk` asset exists in the latest stable release or on F-Droid |
| Has releases | Releases exist on GitHub, with no matching `.apk` asset |
| Source only | No releases were found |
| Unverified | Release lookup failed (e.g. rate limit or network error) |

## Requirements

| | |
| :-- | :-- |
| Android | 8.0 Oreo (API 26) and newer |
| Package | `com.gitdive.app` |
| Architecture | Universal APK, no ABI split |
| Permissions | `INTERNET`, `REQUEST_INSTALL_PACKAGES`, `POST_NOTIFICATIONS`, `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`, foreground data-sync service |
| Network | HTTPS to `api.github.com`, `f-droid.org`, F-Droid mirrors and GitHub release hosts; the UI falls back to cached results when the network is gone |

## Install an APK from GitHub safely

1. Open the [latest release](https://github.com/malek-hassan-ashour/GitDive/releases/latest) and download the `.apk` asset.
2. Allow your browser or file manager to install unknown apps when Android asks.
3. Open the downloaded file and confirm the install.

GitDive asks for `REQUEST_INSTALL_PACKAGES` so it can hand a verified APK to the system package installer. It never installs anything silently: every install is a tap you make, confirmed by Android.

## FAQ

**What is GitDive?**
A free, open-source Android app for finding and installing open-source Android apps. It searches GitHub Releases and F-Droid in one place, so an app that ships its APKs through GitHub Releases is as findable as one that lives on F-Droid.

**How is GitDive different from F-Droid?**
F-Droid shows the apps F-Droid builds and signs itself. GitDive shows F-Droid's catalogue next to repositories that publish their own APKs on GitHub Releases, and merges the two into one result list with a source badge on every card. It is a client, not a store: GitDive does not build, sign or host apps.

**Does GitDive install apps?**
Yes. It downloads the APK, verifies it, then hands it to Android's package installer. SHA-256 is compared against the published digest when one exists, and the APK's package ID and signing certificate are read through `PackageManager` before the install button appears. Android still asks you to confirm, and nothing installs silently.

**Is GitDive free?**
Yes. No account, no ads, no in-app purchases, no paid tier. The source is under the GPL-3.0.

**Does GitDive track me?**
No. There is no analytics SDK, no telemetry and no account system. Favorites, collections, follows, search history and download records stay on the device in Room, settings in DataStore. The only network traffic is HTTPS to `api.github.com`, `f-droid.org`, F-Droid mirrors and GitHub release hosts, and the optional GitHub token in Settings is only ever sent to `api.github.com`.

**Where do the APKs come from?**
From the projects themselves. GitHub apps come from the release assets the repository publishes, and F-Droid apps from `f-droid.org/repo` and its mirrors. GitDive hosts no APKs of its own, and every download URL and redirect hop is checked against that host list over HTTPS.

**Do I need a GitHub account or a token?**
No. Anonymous requests are enough; the optional token in Settings raises GitHub's API rate limit.

## Build GitDive from source

You need JDK 17 and the Android SDK with platform 35.

```bash
git clone https://github.com/malek-hassan-ashour/GitDive.git
cd GitDive

# debug build
./gradlew :app:assembleDebug

# unit tests
./gradlew :app:testDebugUnitTest

# signed release build
export GITDIVE_KEYSTORE_PATH=/path/to/keystore.jks
export GITDIVE_STORE_PASSWORD=...
export GITDIVE_KEY_ALIAS=upload
export GITDIVE_KEY_PASSWORD=...
./gradlew :app:assembleRelease
```

Release signing reads `GITDIVE_KEYSTORE_PATH`, `GITDIVE_STORE_PASSWORD`, `GITDIVE_KEY_ALIAS` and `GITDIVE_KEY_PASSWORD` from Gradle properties or environment variables. No keystore or secret is committed, and a release build stays unsigned rather than falling back to a debug key.

GitHub Actions runs the unit tests and a debug build on every push and pull request, and builds a signed release APK for `v*` tags using the `GITDIVE_KEYSTORE_BASE64`, `GITDIVE_STORE_PASSWORD`, `GITDIVE_KEY_ALIAS` and `GITDIVE_KEY_PASSWORD` repository secrets.

## Tech stack

| Layer | Libraries |
| :-- | :-- |
| Language | Kotlin 2.0.21, Coroutines 1.9.0, Java 17 target |
| UI | Jetpack Compose (BOM 2024.10.01), Material 3, Navigation Compose 2.8.4, Lifecycle 2.8.7 |
| Architecture | MVVM, repository pattern, a manual `AppContainer` built in the application class |
| Storage | Room 2.7.0 (KSP 2.0.21-1.0.28) for library and downloads, DataStore Preferences 1.1.1 for settings |
| Background work | WorkManager 2.10.0 for verified downloads, with foreground notifications and boot resume |
| Network | Retrofit 2.11.0, OkHttp 4.12.0, kotlinx.serialization 1.7.3 |
| Images and markdown | Coil 2.7.0, Markwon 4.6.2 |
| Build | Android Gradle Plugin 8.7.3, Gradle 8.9, compileSdk 35, minSdk 26 |
| Tests | JUnit 4.13.2, Robolectric 4.14.1, Compose UI Test, MockWebServer, Room and WorkManager test artifacts |

## Project layout

```text
app/src/main/java/com/gitdive/app/
├── data/
│   ├── download/   DownloadEngine, VerifiedDownloadWorker, ParallelDownloader,
│   │               DownloadVerifier (host allowlist, SHA-256, APK inspection),
│   │               notification helper, pause/resume/cancel and boot receivers
│   ├── local/      SettingsStore (DataStore), Room database, entities and DAOs
│   ├── model/      Shared models for GitHub and F-Droid
│   ├── remote/     GitHub and F-Droid clients, F-Droid index-v2 streaming parser
│   ├── AppRepository        search, discover, categories, repository detail, source merging
│   └── LibraryRepository    favorites, collections, follows, history, downloads
├── ui/
│   ├── screens/    home, discover, search, repo detail, downloads, library, settings
│   ├── components/ shared cards, badges, headers, empty and error states
│   ├── nav/        nav host and floating nav bar
│   └── theme/      colours, accents, typography
└── util/           formatting helpers

app/src/test/java/com/gitdive/app/   repository, verifier, database, startup, Home loading and Compose screen tests
```

## Privacy and security: no tracking, verified APKs

- All library state stays on the device. There is no account system and no telemetry.
- Downloads are HTTPS only. Every redirect hop is checked against an allowlist of GitHub release hosts, `f-droid.org` and its mirrors, and a request that leaves it is refused.
- Files stream to a `.part` file with range resume, then SHA-256 is compared against the published digest when one exists, and the APK's package ID and signing certificate are read through `PackageManager` before the install button unlocks.
- The optional GitHub token in Settings is stored in DataStore on the device and is only sent to `api.github.com`.

Read [SECURITY.md](SECURITY.md) for the details.

## Roadmap

- [x] Package `com.gitdive.app` and the 1.0.0 release
- [x] Room-backed library with favorites, collections, follows, search history and download records
- [x] F-Droid search, package cards and merged source results
- [x] Verified downloads on WorkManager with pause, resume and install
- [x] Six-section settings in Arabic and English
- [ ] Opt-in notifications when a followed repository publishes a release
- [ ] Exportable verification logs

## Contributing

Issues and pull requests are welcome. Read [CONTRIBUTING.md](CONTRIBUTING.md) first. For a bug report, include your Android version, the app version from Settings, and whether the device is in English or Arabic.

Security issues: follow [SECURITY.md](SECURITY.md) instead of opening a public issue.

## Data sources: GitHub API and F-Droid

- [GitHub REST API](https://docs.github.com/rest)
- [F-Droid](https://f-droid.org) index v2 and package APIs
- Featured app: [DROP](https://github.com/malek-hassan-ashour/Drop)

## License

GitDive is released under the [GNU General Public License v3.0](LICENSE). Third-party libraries and the repositories GitDive lists keep their own licenses.

## Star it, fork it, share it

If GitDive is useful to you, a star helps other people find it. Fork it if you want to change something: the build steps above are everything you need, and pull requests are welcome. And if you know someone who installs apps from GitHub or F-Droid, send it their way. That is how a small open-source project gets found.

Built by Malek Hassan Ashour · Kotlin and Jetpack Compose

