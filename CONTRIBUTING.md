# Contributing to GitDive

Thanks for taking the time. This file covers how to build the app and what a good change looks like.

## Before you start

- Open an issue first for anything larger than a bug fix, so we can agree on the shape of the change before you write it.
- For a bug report, include your Android version, the app version shown in Settings, the language you use in the app, and the repository you were looking at when it broke.

## Build

You need JDK 17 or newer and the Android SDK with platform 35.

```bash
git clone https://github.com/malek-hassan-ashour/GitDive.git
cd GitDive

./gradlew :app:assembleDebug
```

The debug APK lands in `app/build/outputs/apk/debug/app-debug.apk`. `./gradlew :app:compileDebugKotlin` is the quickest way to check that a change compiles.

Release builds are signed only inside GitHub Actions. The Gradle file has no signing configuration, so do not add a keystore to the repository.

## Where things live

- All UI text is in `app/src/main/java/com/gitdive/app/ui/AppStrings.kt`. Every string exists in Arabic and English, so add both.
- Screens are in `ui/screens`, shared components in `ui/components`, and routes in `ui/nav/AppNavHost.kt`.
- Network access goes through `data/AppRepository.kt`, which owns the cache, the API call budget and the error mapping. Add new GitHub calls there instead of calling Retrofit from a screen.
- Settings, favourites and download records are stored with DataStore in `data/local`.
- The curated catalog and the category queries are plain Kotlin data in `data/Catalog.kt` and `data/Categories.kt`.

## Style

- Kotlin official code style, four-space indent, no wildcard imports.
- New UI in Compose and Material 3, using the colors in `ui/theme`.
- New copy has to work in RTL. Do not hard-code English strings inside a composable.

## Pull requests

- One topic per pull request, with a short description of what changed and why.
- Say which screens you touched and include a screenshot for anything visible.
- Do not commit keystores, `local.properties`, build output or API tokens.

## Tests

There are no unit tests in the repository yet. If your change is testable, add a test under `app/src/test/java/` and the CI job will run it with `./gradlew :app:testDebugUnitTest`.
