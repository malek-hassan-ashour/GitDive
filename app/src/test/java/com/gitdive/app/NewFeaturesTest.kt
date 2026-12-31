package com.gitdive.app

import com.gitdive.app.data.model.ContentKind
import com.gitdive.app.data.model.ContentState
import com.gitdive.app.data.model.PermissionRiskLevel
import com.gitdive.app.data.model.RepoCard
import com.gitdive.app.data.model.RepoSource
import com.gitdive.app.data.remote.ExodusPrivacyClient
import com.gitdive.app.data.search.SearchScorer
import com.gitdive.app.data.update.UpdateTracker
import com.gitdive.app.util.ApkSecurityScanner
import com.gitdive.app.util.DeepLinkParser
import com.gitdive.app.util.DeepLinkTarget
import com.gitdive.app.util.ObtainiumExporter
import com.gitdive.app.util.ScreenshotExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewFeaturesTest {

    @Test
    fun deepLinkParser_parsesGitHubAndCodebergAndRejectsReservedPaths() {
        val gh = DeepLinkParser.parse("https://github.com/ImranR98/Obtainium")
        assertEquals(DeepLinkTarget.GitHubRepo("ImranR98", "Obtainium"), gh)

        val ghGit = DeepLinkParser.parse("https://www.github.com/AntennaPod/AntennaPod.git")
        assertEquals(DeepLinkTarget.GitHubRepo("AntennaPod", "AntennaPod"), ghGit)

        val cb = DeepLinkParser.parse("https://codeberg.org/freeyourgadget/Gadgetbridge")
        assertEquals(DeepLinkTarget.CodebergRepo("freeyourgadget", "Gadgetbridge"), cb)

        assertNull(DeepLinkParser.parse("https://github.com/topics/android"))
        assertNull(DeepLinkParser.parse("https://github.com/settings/tokens"))
        assertNull(DeepLinkParser.parse("https://example.com/foo/bar"))
        assertNull(DeepLinkParser.parse("ftp://github.com/a/b"))
        assertNull(DeepLinkParser.parse("https://github.com/onlyowner"))
    }

    @Test
    fun apkSecurityScanner_classifiesRiskLevelsAndDeduplicates() {
        val high = ApkSecurityScanner.analyzePermissionList(
            packageName = "com.example.high",
            versionName = "1.0",
            permissions = listOf(
                "android.permission.CAMERA",
                "android.permission.READ_SMS",
                "android.permission.READ_SMS",
                "android.permission.INTERNET"
            )
        )
        assertEquals(PermissionRiskLevel.HIGH, high.riskLevel)
        assertEquals(2, high.dangerousPermissions.size)
        assertEquals(3, high.totalPermissions)

        val medium = ApkSecurityScanner.analyzePermissionList(
            packageName = "com.example.med",
            versionName = "1.0",
            permissions = listOf("android.permission.CAMERA")
        )
        assertEquals(PermissionRiskLevel.MEDIUM, medium.riskLevel)

        val low = ApkSecurityScanner.analyzePermissionList(
            packageName = "com.example.safe",
            versionName = "1.0",
            permissions = listOf("android.permission.INTERNET")
        )
        assertEquals(PermissionRiskLevel.LOW, low.riskLevel)
        assertTrue(low.dangerousPermissions.isEmpty())
    }

    @Test
    fun exodusParser_handlesFoundZeroAndMissingReports() {
        val withTrackers = """
            {
              "org.example.app": {
                "reports": [
                  { "version": "2.1.0", "trackers": [ {"name": "Google Firebase Analytics"}, 42 ] }
                ]
              }
            }
        """.trimIndent()
        val parsed = ExodusPrivacyClient.parseSearchResponse("org.example.app", withTrackers)
        assertTrue(parsed.found)
        assertEquals(2, parsed.trackerCount)
        assertEquals("2.1.0", parsed.versionName)
        assertEquals("Google Firebase Analytics", parsed.trackers[0])

        val clean = """
            { "org.clean.app": { "reports": [ { "version": "1.0", "trackers": [] } ] } }
        """.trimIndent()
        val cleanParsed = ExodusPrivacyClient.parseSearchResponse("org.clean.app", clean)
        assertTrue(cleanParsed.found)
        assertEquals(0, cleanParsed.trackerCount)

        val missing = ExodusPrivacyClient.parseSearchResponse("org.missing.app", "{}")
        assertFalse(missing.found)
    }

    @Test
    fun obtainiumExporter_roundTripsGitHubCodebergAndFDroid() {
        val entries = listOf(
            ObtainiumExporter.fromRepoEntry("1", "ImranR98", "Obtainium", "Obtainium", "github"),
            ObtainiumExporter.fromRepoEntry("2", "codeberg", "freeyourgadget/Gadgetbridge", "Gadgetbridge", "codeberg"),
            ObtainiumExporter.fromRepoEntry("3", "f-droid", "org.schabi.newpipe", "NewPipe", "fdroid", "org.schabi.newpipe")
        )
        val json = ObtainiumExporter.exportToJson(entries)
        val imported = ObtainiumExporter.parseImportedJson(json)
        assertEquals(3, imported.size)
        assertEquals("github", imported[0].source)
        assertEquals("ImranR98", imported[0].owner)
        assertEquals("codeberg", imported[1].source)
        assertEquals("freeyourgadget/Gadgetbridge", imported[1].repo)
        assertEquals("fdroid", imported[2].source)
        assertEquals("org.schabi.newpipe", imported[2].repo)
    }

    @Test
    fun screenshotExtractor_normalizesUrlsAndFiltersBadges() {
        val md = """
            ![build](https://img.shields.io/github/stars/foo/bar.svg)
            ![shot1](./screenshots/home.png)
            ![shot2](https://github.com/foo/bar/blob/main/docs/player.jpg)
            <img src="http://insecure.example.com/bad.png" />
            <img src="https://raw.githubusercontent.com/foo/bar/main/logo.png" />
            ![shot3](https://cdn.example.org/app/screen.webp)
        """.trimIndent()
        val urls = ScreenshotExtractor.extractFromReadme(md, "foo", "bar", "main")
        assertEquals(3, urls.size)
        assertTrue(urls.contains("https://raw.githubusercontent.com/foo/bar/main/screenshots/home.png"))
        assertTrue(urls.contains("https://raw.githubusercontent.com/foo/bar/main/docs/player.jpg"))
        assertTrue(urls.contains("https://cdn.example.org/app/screen.webp"))
    }

    @Test
    fun updateTracker_comparesVersionsCorrectly() {
        assertTrue(UpdateTracker.isNewerVersion("1.2.3", "1.2.4"))
        assertTrue(UpdateTracker.isNewerVersion("v1.2.3", "v1.3.0"))
        assertTrue(UpdateTracker.isNewerVersion("1.2", "1.2.1"))
        assertFalse(UpdateTracker.isNewerVersion("v2.0.0", "2.0.0"))
        assertFalse(UpdateTracker.isNewerVersion("2.1.0", "1.9.9"))
        assertFalse(UpdateTracker.isNewerVersion("", "1.0.0"))
    }

    @Test
    fun searchScorer_deduplicatesNewSourcesProperly() {
        val gh = RepoCard(
            id = "gh1",
            owner = "foo",
            repo = "MyApp",
            display = "MyApp",
            fullName = "foo/MyApp",
            description = "desc",
            homepage = null,
            htmlUrl = "https://github.com/foo/MyApp",
            stars = 10,
            forks = 2,
            openIssues = 1,
            language = "Kotlin",
            license = "GPL-3.0",
            topics = listOf("android"),
            createdAt = "2026-01-01T00:00:00Z",
            updatedAt = "2026-01-02T00:00:00Z",
            pushedAt = "2026-01-02T00:00:00Z",
            avatar = "",
            defaultBranch = "main",
            archived = false,
            isFork = false,
            kind = ContentKind.APP,
            contentState = ContentState.READY,
            release = null,
            source = RepoSource.GITHUB
        )
        val cb = gh.copy(
            id = "cb1",
            owner = "codeberg",
            htmlUrl = "https://codeberg.org/foo/MyApp",
            source = RepoSource.CODEBERG
        )
        val deduped = SearchScorer.deduplicate(listOf(gh), listOf(cb))
        assertEquals(2, deduped.size)
        assertNotNull(deduped.firstOrNull { it.source == RepoSource.GITHUB })
        assertNotNull(deduped.firstOrNull { it.source == RepoSource.CODEBERG })

        val izzy = gh.copy(
            id = "izzy1",
            owner = "izzyondroid",
            fullName = "org.example.myapp",
            fdroidPackage = "org.example.myapp",
            source = RepoSource.IZZYONDROID
        )
        assertEquals("fdroid:org.example.myapp", SearchScorer.canonicalKey(izzy))
    }
}
