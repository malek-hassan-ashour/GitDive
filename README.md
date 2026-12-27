<div align="center">

<img src="app/src/main/res/drawable/ic_gitdive_logo.png" width="112" alt="GitDive" />

# GitDive

**An open-source store for open-source Android apps.**

Search GitHub Releases and F-Droid from one native app, check every APK before it touches your phone,
and give a repository with zero stars the same chance as a famous one.

[![Latest release](https://img.shields.io/github/v/release/malek-hassan-ashour/GitDive?style=for-the-badge&label=latest%20release&color=2ea043&logo=github&logoColor=white)](https://github.com/malek-hassan-ashour/GitDive/releases/latest)
[![Release date](https://img.shields.io/github/release-date/malek-hassan-ashour/GitDive?style=for-the-badge&label=released&color=0b7285)](https://github.com/malek-hassan-ashour/GitDive/releases)
[![Downloads](https://img.shields.io/github/downloads/malek-hassan-ashour/GitDive/total?style=for-the-badge&color=0b7285&logo=github&logoColor=white)](https://github.com/malek-hassan-ashour/GitDive/releases)
[![Stars](https://img.shields.io/github/stars/malek-hassan-ashour/GitDive?style=for-the-badge&color=e3b341&logo=github&logoColor=white)](https://github.com/malek-hassan-ashour/GitDive/stargazers)
[![Forks](https://img.shields.io/github/forks/malek-hassan-ashour/GitDive?style=for-the-badge&color=6c5ce7&logo=github&logoColor=white)](https://github.com/malek-hassan-ashour/GitDive/forks)
[![Last commit](https://img.shields.io/github/last-commit/malek-hassan-ashour/GitDive?style=for-the-badge&color=6c5ce7&logo=git&logoColor=white)](https://github.com/malek-hassan-ashour/GitDive/commits/main)
[![Android](https://img.shields.io/badge/android-7.0%2B-3ddc84?style=for-the-badge&logo=android&logoColor=white)](#requirements)
[![Kotlin](https://img.shields.io/badge/kotlin-2.4.21-7f52ff?style=for-the-badge&logo=kotlin&logoColor=white)](#tech-stack)
[![Jetpack Compose](https://img.shields.io/badge/jetpack%20compose-material%203-4285f4?style=for-the-badge&logo=jetpackcompose&logoColor=white)](#tech-stack)

<a href="https://github.com/malek-hassan-ashour/GitDive/releases/latest">
  <img src="https://img.shields.io/badge/Download%20the%20latest%20APK-2ea043?style=for-the-badge&logo=android&logoColor=white" alt="Download the latest APK" height="42" />
</a>

<sub>Every badge above is live. The release badge and the download counter update on their own the moment a new version is published.</sub>

</div>

---

## Why GitDive

F-Droid only shows what F-Droid builds, and GitHub only shows what people already starred. GitDive reads both and ranks by what is real: release dates, update activity and freshness, not just stars. New apps and small repositories stay visible.

- **Apps and Projects are separated.** An installable release and a source-only repository are different things, and the app treats them that way. Search across both with the `Global` scope when you want everything.
- **Fresh Discover.** A feed built on real publication timestamps: last hour, today, new releases, new Android apps, recently updated.
- **A download engine that checks its work.** HTTPS only, redirects validated per hop against a trusted host list, staged in a temporary `.part` file, SHA-256 verified, package ID and signing certificate inspected before you install.
- **No account, no tracking.** Favorites, follows, collections and search history live on the device in Room. No analytics SDK, no login, no cloud sync.

## Features

| | |
| :-- | :-- |
| **Discover** | Featured carousel, Apps and Projects entry cards, Recommended, Trending Projects, New on GitDive, Categories, endless pagination |
| **Search** | Free-text search with `Apps` / `Projects` / `Global` scope and sort by Relevant, Newest, Recently Updated, Recently Released or Stars |
| **Fresh Discover** | Time-window explorer for repositories and releases published in the last hour, today, this week |
| **Details** | Full repository metadata, release history, assets with size and architecture, license, changelog, direct download |
| **Downloads** | Queue, resume, checksum verification, storage accounting, and a clear failure message when a host or checksum does not match |
| **Library** | Favorites, followed repositories, custom collections, manual `owner/repo` entries, JSON export |
| **Settings** | Eight category cards: General, Appearance, Downloads, Security and Privacy, Notifications, Storage, Language, About |
| **Appearance** | System / light / dark, four accent palettes, 90 to 120 percent text scaling, compact cards |
| **Language** | Full English and Arabic, with proper RTL layout |

## Requirements

| | |
| :-- | :-- |
| Android | 7.0 Nougat (API 24) and newer |
| Package | `com.gitdive.app` |
| Architecture | Universal APK, no ABI split |
| Network | HTTPS to `api.github.com`, `search.f-droid.org` and `f-droid.org`; browsing falls back to the local cache offline |

## Install

1. Open the [latest release](https://github.com/malek-hassan-ashour/GitDive/releases/latest) and download the `.apk` asset.
2. Allow your browser or file manager to install unknown apps when Android asks.
3. Open the downloaded file and confirm the install.

GitDive does not request `REQUEST_INSTALL_PACKAGES`. APKs it downloads are handed to the system package installer, never installed silently.

## Build from source

You need JDK 17 and the Android SDK with platform 37.

```bash
git clone https://github.com/malek-hassan-ashour/GitDive.git
cd GitDive

# debug build
./gradlew :app:assembleDebug

# signed release build
export STORE_PASSWORD=...
export KEY_PASSWORD=...
./gradlew :app:assembleRelease
```

Release signing reads `KEYSTORE_PATH`, or `my-upload-key.jks` at the repository root, with key alias `upload`. The keystore is not in the repository.

Tests:

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
```

## Tech stack

| Layer | Libraries |
| :-- | :-- |
| Language | Kotlin 2.4.21, Coroutines and StateFlow 1.10.2 |
| UI | Jetpack Compose, Material 3, Compose BOM 2026.06.01 |
| Architecture | MVVM, repository pattern, manual `AppContainer` dependency injection |
| Storage | Room 2.7.0 (schema v3), DataStore Preferences 1.1.7 |
| Network | Retrofit 2.12.0, OkHttp 4.10.0, Moshi 1.15.2 |
| Images | Coil 2.7.0 |
| Build | Android Gradle Plugin 9.1.1, KSP 2.3.14, Gradle 9.3.1 |
| Tests | JUnit 4.13.2, Robolectric 4.16.1, Compose UI Test |

## Project layout

```text
app/src/main/java/com/example/
├── data/        Retrofit APIs, Room DAOs and entities, SettingsStore, GitDiveRepository
├── di/          AppContainer
├── domain/      Models, RankingEngine, FreshnessEngine, CategoryTaxonomy, FeaturedCatalog
├── platform/    DownloadEngine (SHA-256, host allowlist, APK inspection), PlatformHelper
└── ui/          Theme, components, screens, eight settings subpages, GitDiveViewModel
docs/            Feature matrix, security baseline, privacy policy, release notes
```

## Privacy and security

- All library state stays on the device. There is no account system and no telemetry.
- Cleartext traffic is disabled, and `network_security_config.xml` pins the allowed hosts.
- Downloads are validated hop by hop against official GitHub and F-Droid hosts, then verified by SHA-256 and by APK package ID and signing certificate.
- Downloaded APKs are excluded from cloud backup.

Read [SECURITY.md](SECURITY.md) and [docs/PRIVACY_POLICY.md](docs/PRIVACY_POLICY.md) for the details.

## Roadmap

- [x] Package migration to `com.gitdive.app` and the 1.0.0 release
- [x] Featured catalog, Fresh Discover, eight category settings, accent palettes
- [x] Contextual three-dot actions on every card
- [ ] Optional personal GitHub token for higher API rate limits
- [ ] Exportable verification logs and opt-in release notifications

## Contributing

Issues and pull requests are welcome. Read [CONTRIBUTING.md](CONTRIBUTING.md) and [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md) first. For a bug report, include your Android version, the app version from Settings, and whether the device is in English or Arabic.

Security issues: follow [SECURITY.md](SECURITY.md) instead of opening a public issue.

## Data sources

- [GitHub REST API](https://docs.github.com/rest)
- [F-Droid](https://f-droid.org) search and package APIs
- Featured app: [DROP](https://github.com/malek-hassan-ashour/Drop)

## License

No `LICENSE` file has been committed yet, so all rights remain with the author, Malek Hassan Ashour. Third-party libraries and the repositories GitDive lists keep their own licenses.

## Star it, fork it, share it

If GitDive is useful to you, a star helps other people find it. Fork it if you want to change something: the build steps above are everything you need, and pull requests are welcome. And if you know someone who installs apps from GitHub or F-Droid, send it their way. That is how a small open-source project gets found.

<div align="center">
<sub>Built by <a href="https://github.com/malek-hassan-ashour">Malek Hassan Ashour</a> · Kotlin and Jetpack Compose</sub>
</div>


[exit code: 0]