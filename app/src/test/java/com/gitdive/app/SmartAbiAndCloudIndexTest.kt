package com.gitdive.app

import com.gitdive.app.data.AppRepository
import com.gitdive.app.data.model.CloudIndexApk
import com.gitdive.app.data.model.CloudIndexApp
import com.gitdive.app.data.model.CloudIndexSnapshot
import com.gitdive.app.data.model.ContentState
import com.gitdive.app.data.model.GhAsset
import com.gitdive.app.data.model.GhRelease
import com.gitdive.app.data.model.RepoSource
import com.gitdive.app.data.remote.CloudIndexClient
import com.gitdive.app.util.ApkAbi
import com.gitdive.app.util.SmartAbiSelector
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

class SmartAbiAndCloudIndexTest {

    @Test
    fun smartAbi_detectsArchitecturesAndAvoidsFalsePositives() {
        assertEquals(ApkAbi.ARM64_V8A, SmartAbiSelector.detectAbi("app-arm64-v8a-release.apk"))
        assertEquals(ApkAbi.ARM64_V8A, SmartAbiSelector.detectAbi("myapp_aarch64.apk"))
        assertEquals(ApkAbi.ARMEABI_V7A, SmartAbiSelector.detectAbi("app-armeabi-v7a-release.apk"))
        assertEquals(ApkAbi.ARMEABI_V7A, SmartAbiSelector.detectAbi("app-armv7a.apk"))
        assertEquals(ApkAbi.X86_64, SmartAbiSelector.detectAbi("app-x86_64-release.apk"))
        assertEquals(ApkAbi.X86, SmartAbiSelector.detectAbi("app-x86-release.apk"))
        assertEquals(ApkAbi.UNIVERSAL, SmartAbiSelector.detectAbi("app-universal-release.apk"))
        // Words containing "arm" or "all" must not trigger false positives
        assertEquals(ApkAbi.UNKNOWN, SmartAbiSelector.detectAbi("alarm-clock.apk"))
        assertEquals(ApkAbi.UNKNOWN, SmartAbiSelector.detectAbi("wallpaper.apk"))
    }

    @Test
    fun smartAbi_ignoresChecksumsAndSignatureFiles() {
        assertTrue(SmartAbiSelector.isChecksumOrSignatureFile("app-arm64-v8a.apk.sha256"))
        assertTrue(SmartAbiSelector.isChecksumOrSignatureFile("app-release.apk.asc"))
        assertTrue(SmartAbiSelector.isChecksumOrSignatureFile("app-release.apk.idsig"))
        assertTrue(SmartAbiSelector.isChecksumOrSignatureFile("checksums.txt"))
        assertFalse(SmartAbiSelector.isInstallableApk("app-arm64-v8a.apk.sha256", 128L))
        assertFalse(SmartAbiSelector.isInstallableApk("app-release.apk.asc", 512L))
        assertFalse(SmartAbiSelector.isInstallableApk("app-broken.apk", 50_000_000L, "failure"))
        assertTrue(SmartAbiSelector.isInstallableApk("app-arm64-v8a.apk", 12_000_000L, "uploaded"))
    }

    @Test
    fun smartAbi_picksArm64OverV7aAndUniversalOnArm64Device() {
        val assets = listOf(
            GhAsset(id = 1, name = "app-release.apk.sha256", size = 128, downloadUrl = "https://github.com/a/b/1"),
            GhAsset(id = 2, name = "app-x86_64-release.apk", size = 18_000_000, downloadUrl = "https://github.com/a/b/2"),
            GhAsset(id = 3, name = "app-universal-release.apk", size = 40_000_000, downloadUrl = "https://github.com/a/b/3"),
            GhAsset(id = 4, name = "app-armeabi-v7a-release.apk", size = 14_000_000, downloadUrl = "https://github.com/a/b/4"),
            GhAsset(id = 5, name = "app-arm64-v8a-debug.apk", size = 25_000_000, downloadUrl = "https://github.com/a/b/5"),
            GhAsset(id = 6, name = "app-arm64-v8a-release.apk", size = 16_000_000, downloadUrl = "https://github.com/a/b/6")
        )
        val release = GhRelease(id = 10, tag = "v2.0.0", assets = assets)

        val (lite, state) = AppRepository.analyzeReleases(
            releases = listOf(release),
            supportedAbis = listOf("arm64-v8a", "armeabi-v7a")
        )
        assertEquals(ContentState.READY, state)
        assertNotNull(lite?.apk)
        assertEquals("app-arm64-v8a-release.apk", lite?.apk?.name)
        assertEquals(5, lite?.assetsCount) // checksum file excluded from installable count
    }

    @Test
    fun smartAbi_fallsBackToUniversalAndFlagsIncompatible() {
        val assets = listOf(
            GhAsset(id = 1, name = "app-x86_64-release.apk", size = 18_000_000, downloadUrl = "https://github.com/a/b/1"),
            GhAsset(id = 2, name = "app-universal-release.apk", size = 32_000_000, downloadUrl = "https://github.com/a/b/2")
        )
        val ranked = SmartAbiSelector.rankAssets(
            assets = assets,
            supportedAbis = listOf("arm64-v8a"),
            nameOf = { it.name },
            sizeOf = { it.size }
        )
        assertEquals(2, ranked.size)
        assertEquals("app-universal-release.apk", ranked[0].name)
        assertTrue(ranked[0].isRecommended)
        assertTrue(ranked[0].isCompatible)
        assertEquals("app-x86_64-release.apk", ranked[1].name)
        assertFalse(ranked[1].isCompatible)
        assertFalse(ranked[1].isRecommended)
    }

    @Test
    fun cloudIndex_decodesGzipAndPlainJsonAndMapsRepoCard() {
        val sample = CloudIndexSnapshot(
            schemaVersion = 1,
            generatedAt = "2026-12-29T12:00:00Z",
            sources = mapOf("github" to 1, "fdroid" to 0, "izzyondroid" to 0, "codeberg" to 0),
            totalApps = 1,
            apps = listOf(
                CloudIndexApp(
                    id = "octocat/demo-app",
                    owner = "octocat",
                    repo = "demo-app",
                    name = "Demo App",
                    fullName = "octocat/demo-app",
                    description = "Fast open-source app",
                    htmlUrl = "https://github.com/octocat/demo-app",
                    source = "both",
                    packageName = "org.example.demo",
                    category = "utilities",
                    topics = listOf("android", "utilities"),
                    stars = 1234,
                    versionName = "v1.4.0",
                    apks = listOf(
                        CloudIndexApk(
                            name = "demo-x86_64.apk",
                            url = "https://github.com/octocat/demo-app/releases/download/v1.4.0/demo-x86_64.apk",
                            size = 15_000_000,
                            abi = "x86_64"
                        ),
                        CloudIndexApk(
                            name = "demo-arm64-v8a.apk",
                            url = "https://github.com/octocat/demo-app/releases/download/v1.4.0/demo-arm64-v8a.apk",
                            size = 14_000_000,
                            abi = "arm64-v8a"
                        )
                    )
                )
            )
        )
        val rawJson = Json.encodeToString(sample).toByteArray(Charsets.UTF_8)
        val gzOut = ByteArrayOutputStream()
        GZIPOutputStream(gzOut).use { it.write(rawJson) }

        val fromGzip = CloudIndexClient.decodeSnapshotBytes(gzOut.toByteArray())
        val fromPlain = CloudIndexClient.decodeSnapshotBytes(rawJson)
        assertEquals(1, fromGzip.totalApps)
        assertEquals(1, fromPlain.totalApps)

        val card = fromGzip.apps.first().toRepoCard(deviceAbis = listOf("arm64-v8a"))
        assertEquals(RepoSource.BOTH, card.source)
        assertEquals(ContentState.READY, card.contentState)
        assertEquals("demo-arm64-v8a.apk", card.release?.apk?.name)
    }

    @Test
    fun cloudIndex_rejectsNonHttpsUrls() {
        assertFalse(CloudIndexClient.isValidIndexUrl(""))
        assertFalse(CloudIndexClient.isValidIndexUrl("http://example.com/index.json.gz"))
        assertTrue(CloudIndexClient.isValidIndexUrl("https://username.github.io/gitdive/index.json.gz"))
        assertNull(SmartAbiSelector.pickBestCloudApk(emptyList()))
    }
}
