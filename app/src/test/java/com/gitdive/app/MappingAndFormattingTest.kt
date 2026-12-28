package com.gitdive.app

import com.gitdive.app.data.AppRepository
import com.gitdive.app.data.CategoryType
import com.gitdive.app.data.model.ContentState
import com.gitdive.app.data.model.DiscoverWindow
import com.gitdive.app.data.model.FDroidPackageInfo
import com.gitdive.app.data.model.GhAsset
import com.gitdive.app.data.model.GhOwner
import com.gitdive.app.data.model.GhRelease
import com.gitdive.app.data.model.GhRepo
import com.gitdive.app.data.model.RepoSource
import com.gitdive.app.data.model.parseSha256Digest
import com.gitdive.app.util.Fmt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class MappingAndFormattingTest {

    @Test
    fun parseSha256Digest_handlesPrefixedAndRawHex() {
        val hex = "a".repeat(64)
        assertEquals(hex, parseSha256Digest("sha256:$hex"))
        assertEquals(hex, parseSha256Digest("SHA256:${hex.uppercase()}"))
        assertEquals(hex, parseSha256Digest(hex))
        assertNull(parseSha256Digest("sha256:short"))
        assertNull(parseSha256Digest("md5:$hex"))
        assertNull(parseSha256Digest(null))
    }

    @Test
    fun analyzeReleases_marksReadyOnlyWithValidApkAndExtractsDigest() {
        val digestHex = "b".repeat(64)
        val releases = listOf(
            GhRelease(
                id = 1,
                tag = "v2.0-beta",
                prerelease = true,
                assets = listOf(
                    GhAsset(id = 10, name = "app-beta.apk", size = 5_000_000, downloadUrl = "https://github.com/o/r/releases/download/v2/app-beta.apk")
                )
            ),
            GhRelease(
                id = 2,
                tag = "v1.5",
                prerelease = false,
                assets = listOf(
                    GhAsset(
                        id = 20,
                        name = "app-release.apk",
                        size = 4_200_000,
                        downloadUrl = "https://github.com/o/r/releases/download/v1.5/app-release.apk",
                        digest = "sha256:$digestHex"
                    )
                )
            )
        )

        val (lite, state) = AppRepository.analyzeReleases(releases)
        assertEquals(ContentState.READY, state)
        assertNotNull(lite)
        assertEquals("v1.5", lite!!.tag)
        assertEquals(digestHex, lite.apk!!.sha256)
    }

    @Test
    fun analyzeReleases_marksSourceWhenEmptyAndReleaseWhenNoApk() {
        val (_, emptyState) = AppRepository.analyzeReleases(emptyList())
        assertEquals(ContentState.SOURCE, emptyState)

        val noApk = listOf(
            GhRelease(
                id = 1,
                tag = "v1.0",
                assets = listOf(GhAsset(id = 1, name = "checksums.txt", size = 1024))
            )
        )
        val (_, relState) = AppRepository.analyzeReleases(noApk)
        assertEquals(ContentState.RELEASE, relState)
    }

    @Test
    fun extractors_parseGitHubSlugAndFDroidPackage() {
        assertEquals(
            "TeamNewPipe" to "NewPipe",
            AppRepository.extractGitHubSlug("https://github.com/TeamNewPipe/NewPipe.git")
        )
        assertEquals(
            "beemdevelopment" to "Aegis",
            AppRepository.extractGitHubSlug("https://github.com/beemdevelopment/Aegis/")
        )
        assertNull(AppRepository.extractGitHubSlug("https://example.com/not-github"))

        assertEquals(
            "org.schabi.newpipe",
            AppRepository.extractFDroidPackage("See https://f-droid.org/en/packages/org.schabi.newpipe/ for details")
        )
        assertEquals(
            "com.termux",
            AppRepository.extractFDroidPackage("https://f-droid.org/packages/com.termux")
        )
    }

    @Test
    fun mergeSources_deduplicatesMatchingReposAsBothAndKeepsUniqueFDroid() {
        val gh = AppRepository.normalize(
            GhRepo(
                id = 1,
                name = "NewPipe",
                fullName = "TeamNewPipe/NewPipe",
                owner = GhOwner("TeamNewPipe", "https://avatars.githubusercontent.com/u/1"),
                stars = 30000,
                htmlUrl = "https://github.com/TeamNewPipe/NewPipe"
            )
        )
        val fdMatch = AppRepository.fdroidToRepoCard(
            FDroidPackageInfo(
                packageName = "org.schabi.newpipe",
                name = "NewPipe",
                summary = "Libre streaming frontend",
                versionName = "0.27.4",
                versionCode = 999,
                sizeBytes = 12_000_000,
                sha256 = "c".repeat(64),
                downloadUrl = "https://f-droid.org/repo/org.schabi.newpipe_999.apk",
                apkName = "org.schabi.newpipe_999.apk",
                license = "GPL-3.0",
                sourceCodeUrl = "https://github.com/TeamNewPipe/NewPipe",
                iconUrl = null,
                lastUpdatedIso = "2026-12-27T10:00:00Z"
            )
        )
        val fdUnique = AppRepository.fdroidToRepoCard(
            FDroidPackageInfo(
                packageName = "org.example.onlyfdroid",
                name = "OnlyFDroid",
                summary = "Only on F-Droid",
                versionName = "1.0",
                versionCode = 1,
                sizeBytes = 2_000_000,
                sha256 = null,
                downloadUrl = "https://f-droid.org/repo/org.example.onlyfdroid_1.apk",
                apkName = "org.example.onlyfdroid_1.apk",
                license = "MIT",
                sourceCodeUrl = null,
                iconUrl = null,
                lastUpdatedIso = "2026-12-27T11:00:00Z"
            )
        )

        val merged = AppRepository.mergeSources(listOf(gh), listOf(fdMatch, fdUnique))
        assertEquals(2, merged.size)
        val first = merged.first { it.fullName == "TeamNewPipe/NewPipe" }
        assertEquals(RepoSource.BOTH, first.source)
        assertEquals("org.schabi.newpipe", first.fdroidPackage)
        assertEquals(30000, first.stars)

        val second = merged.first { it.fdroidPackage == "org.example.onlyfdroid" }
        assertEquals(RepoSource.FDROID, second.source)
    }

    @Test
    fun buildFreshQuery_usesExpectedQualifiersAndUpdatedSort() {
        val now = Instant.parse("2026-12-27T12:00:00Z")

        val (qHour, sHour) = AppRepository.buildFreshQuery(DiscoverWindow.LAST_HOUR, "android", CategoryType.APPS, now)
        assertTrue(qHour.contains("pushed:>2026-12-27T11:00:00Z"))
        assertEquals("updated", sHour)

        val (qToday, _) = AppRepository.buildFreshQuery(DiscoverWindow.TODAY, "android", CategoryType.APPS, now)
        assertTrue(qToday.contains("pushed:>2026-12-26T12:00:00Z"))

        val (qWeek, _) = AppRepository.buildFreshQuery(DiscoverWindow.THIS_WEEK, "privacy", CategoryType.APPS, now)
        assertTrue(qWeek.contains("pushed:>2026-12-20"))
        assertTrue(qWeek.contains("topic:privacy"))

        val (qJustNow, sJustNow) = AppRepository.buildFreshQuery(DiscoverWindow.JUST_NOW, "all", CategoryType.ALL, now)
        assertTrue(qJustNow.contains("pushed:>2026-12-27T11:45:00Z"))
        assertEquals("updated", sJustNow)

        val (qNew, sNew) = AppRepository.buildFreshQuery(DiscoverWindow.NEW_RELEASES, "android", CategoryType.APPS, now)
        assertTrue(qNew.contains("created:>2026-12-20T12:00:00Z"))
        assertTrue(!qNew.contains("stars:>"))
        assertEquals("updated", sNew)

        val (qRecent, _) = AppRepository.buildFreshQuery(DiscoverWindow.RECENTLY_UPDATED, "android", CategoryType.ALL, now)
        assertTrue(qRecent.contains("pushed:>2026-12-13"))
    }

    @Test
    fun formatters_formatCountsSizesAndDates() {
        assertEquals("42", Fmt.count(42))
        assertEquals("1.2K", Fmt.count(1234))
        assertEquals("2.5M", Fmt.count(2_500_000))
        assertEquals("512 B", Fmt.size(512))
        assertEquals("2.0 KB", Fmt.size(2048))
        assertEquals("2026-12-27", Fmt.date("2026-12-27T15:30:00Z"))
        assertTrue(Fmt.dateTime("2026-12-27T15:30:00Z").startsWith("2026-12"))
    }
}
