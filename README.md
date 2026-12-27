# GitDive

**A native Android app for finding open-source Android apps on GitHub.**

GitDive searches GitHub repositories, checks whether a project actually publishes an installable APK, and downloads it through Android's own download manager. Every repository is labelled with what it really is: an app you can install, a repository with releases but no APK, source only, or a state it could not check.

[![Stars](https://img.shields.io/github/stars/malek-hassan-ashour/GitDive?style=for-the-badge&color=e3b341&logo=github&logoColor=white)](https://github.com/malek-hassan-ashour/GitDive)
[![Forks](https://img.shields.io/github/forks/malek-hassan-ashour/GitDive?style=for-the-badge&color=6c5ce7&logo=github&logoColor=white)](https://github.com/malek-hassan-ashour/GitDive/forks)
[![Last commit](https://img.shields.io/github/last-commit/malek-hassan-ashour/GitDive?style=for-the-badge&color=6c5ce7&logo=git&logoColor=white)](https://github.com/malek-hassan-ashour/GitDive/commits/main)
[![Android](https://img.shields.io/badge/android-8.0%2B-3ddc84?style=for-the-badge&logo=android&logoColor=white)](#requirements)
[![Kotlin](https://img.shields.io/badge/kotlin-2.0.21-7f52ff?style=for-the-badge&logo=kotlin&logoColor=white)](#tech-stack)
[![Jetpack Compose](https://img.shields.io/badge/jetpack%20compose-material%203-4285f4?style=for-the-badge&logo=jetpackcompose&logoColor=white)](#tech-stack)

---

## Why GitDive

GitHub is where open-source Android apps actually ship, but GitHub was never built for browsing them. It shows what people already starred, and it does not tell you whether a repository publishes something you can install.

GitDive reads the GitHub API and answers that question directly. A repository is marked **ready to install** only when its latest release really contains an APK asset. Otherwise it says release, source only, or unknown. Nothing is guessed and no counter is invented.

## What it does

### Home

A search entry point, a hero banner, a category grid (Android, Web, Media, Libraries, Games), one **Suggested for you** card, a trending carousel, and a short note on where the apps come from.

- Suggested walks the built-in catalog in order and shows the first entry whose latest release contains a real APK. If none can be verified, for example when the API is rate limited, it falls back to three catalog entries with no stats attached.
- Trending is a live GitHub search for `topic:android-app stars:>100`, sorted by stars, first 12 results.

### Discover

Ten categories (Android, Media, Privacy, Communication, Productivity, Developer Tools, Utilities, Web, Games, Libraries), each backed by its own GitHub topic queries, with an **Apps / Projects / All** filter. Results from all of a category's queries are merged, de-duplicated and sorted by stars, up to 30 per category.

### Search

Free-text GitHub search with a 500 ms debounce and a two-character minimum. Scope is **All** or **Apps** (Apps adds `topic:android` to the query). Results page in with Load more. The last eight searches are kept on the device and can be cleared.

### Repository detail

Header with avatar, name, state badge, license, language and description, then stars, forks, open issues and last push. Below that: topics, the full release list with each asset's size and download count, a download button per asset, the README rendered as Markdown with images, and a favourite toggle.

### Downloads

Downloads are real system downloads. Each one is enqueued through Android's `DownloadManager` into `Download/GitDive/`, with live progress read back from the system. A finished APK opens the system installer; any other file opens with whatever app handles it. The screen keeps the last 50 records and lets you remove them.

### Library

Saved favourites, stored on the device, plus four editorial collections built from a curated catalog of 21 real open-source Android apps.

### Settings

Arabic (the default) or English with proper RTL layout, system / light / dark theme, an optional GitHub personal access token, cache controls that show how many API calls the app has made this hour, and the app version.

### Honest content states

| State | Meaning | Rule in the code |
| :-- | :-- | :-- |
| Ready to install | The latest release ships an APK | An `.apk` asset between 300 KB and 400 MB whose upload state is not `failure` |
| Release | Releases exist, but no APK | The latest release has no matching APK asset |
| Source only | No releases at all | The release list came back empty |
| Unknown | Not checked | The release lookup failed, for example on a rate limit |

Stable releases are sorted ahead of prereleases before this check, so a stable release wins when both exist.

## Requirements

| | |
| :-- | :-- |
| Android | 8.0 Oreo (API 26) and newer |
| Package | `com.gitdive.app` |
| Permissions | `INTERNET`, `REQUEST_INSTALL_PACKAGES` |
| Network | HTTPS to `api.github.com` only |
| Account | None |

No release has been published yet, so there is no APK to download from this page at the moment. Build it from source below.

## Build from source

You need JDK 17 or newer and the Android SDK with platform 35. The Gradle wrapper fetches Gradle 8.9 on first run.

```bash
git clone https://github.com/malek-hassan-ashour/GitDive.git
cd GitDive

./gradlew :app:assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

`assembleRelease` minifies and shrinks resources, but the Gradle file declares no `signingConfig`, so it produces an unsigned APK. Signed builds come from the GitHub Actions workflow in `.github/workflows/release.yml`, which decodes a keystore from repository secrets, builds, verifies the signing certificate, and publishes the APK and its SHA-256 with a GitHub Release on a `v*` tag.

## Tech stack

Versions as declared in `gradle/libs.versions.toml`, `app/build.gradle.kts` and the Gradle wrapper.

| Layer | What is used |
| :-- | :-- |
| Language | Kotlin 2.0.21, coroutines 1.9.0, Java 17 target |
| UI | Jetpack Compose (BOM 2024.10.01), Material 3, material-icons-extended, Navigation Compose 2.8.4 |
| Architecture | Single activity, MVVM with `ViewModel` and `StateFlow`, a repository layer, and a manual service locator (`AppContainer`) |
| Network | Retrofit 2.11.0 with the kotlinx.serialization converter, OkHttp 4.12.0, kotlinx.serialization 1.7.3 |
| Storage | DataStore Preferences 1.1.1 for settings, favourites and download records. No database. |
| Images | Coil 2.7.0 |
| Markdown | Markwon 4.6.2 with the Coil image plugin |
| Build | Android Gradle Plugin 8.7.3, Gradle 8.9, compileSdk 35, minSdk 26, targetSdk 35 |

## Project layout

```text
app/src/main/java/com/gitdive/app/
├── GitDiveApplication.kt        Application and AppContainer (service locator)
├── MainActivity.kt              Single activity, theme, language and RTL wiring
├── data/
│   ├── AppRepository.kt         Cache, API call budget, error mapping, content states
│   ├── Catalog.kt               Curated catalog and editorial collections
│   ├── Categories.kt            Category taxonomy and its GitHub queries
│   ├── local/                   SettingsStore, DownloadsTracker (DataStore)
│   ├── model/Models.kt          Domain models and GitHub API DTOs
│   └── remote/                  Retrofit service and OkHttp client
├── ui/
│   ├── AppStrings.kt            All UI copy in Arabic and English
│   ├── components/              Shared cards, badges, empty and error states
│   ├── nav/AppNavHost.kt        Routes and bottom navigation
│   ├── screens/                 home, discover, search, downloads, library, repo, settings
│   └── theme/                   Colors, typography, theme
└── util/Formatters.kt           Star counts, file sizes, relative dates
```

## How the GitHub API is used

- Endpoints: `search/repositories`, `repos/{owner}/{repo}`, `repos/{owner}/{repo}/releases`, `repos/{owner}/{repo}/readme`.
- Anonymous requests are limited to 60 per hour. Settings accepts a personal access token, which raises the limit to 5,000 per hour.
- Every response is cached in memory for 10 minutes, and the app counts the API calls it makes in the current hour. Settings shows that count and can clear the cache.
- Failures are mapped to four cases the UI can explain: rate limit, not found, network, generic.

## Privacy

- No account, no analytics, no crash reporting, no third-party network calls. The only host the app contacts is `api.github.com`.
- Favourites, recent searches, download records and the optional token are stored in the app's DataStore on the device.
- Downloads go to the public `Download/GitDive/` folder, so other apps can read them. Android's download manager performs the transfer and posts a completion notification.
- `REQUEST_INSTALL_PACKAGES` exists only so a downloaded APK can be handed to the system installer. Nothing installs silently: Android shows its own confirmation.
- The app does not exclude its data from Android's system backup.

## Roadmap

- [x] GitHub search, categories, and repository detail with releases and README
- [x] Honest content states and a real download pipeline
- [x] Arabic and English UI with RTL
- [ ] Release signing configuration in the Gradle build
- [ ] Unit tests
- [ ] Export and import for the library

## Contributing

Read [CONTRIBUTING.md](CONTRIBUTING.md) for build steps, the project layout and what a pull request should include. All UI text lives in one Kotlin file, so add both Arabic and English when you add a string.

## Security

Found a vulnerability? Follow [SECURITY.md](SECURITY.md) instead of opening a public issue.

## Data sources

- [GitHub REST API](https://docs.github.com/rest)

## License

No `LICENSE` file has been committed, so all rights remain with the author, Malek Hassan Ashour. Third-party libraries and the repositories GitDive lists keep their own licenses.

## Star it, fork it, share it

If GitDive is useful to you, a star helps other people find it. Fork it if you want to change something: the build steps above are everything you need, and pull requests are welcome. And if you know someone who installs apps from GitHub, send it their way. That is how a small open-source project gets found.

Built by Malek Hassan Ashour · Kotlin and Jetpack Compose
