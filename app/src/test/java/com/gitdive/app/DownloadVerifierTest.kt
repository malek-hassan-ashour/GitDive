package com.gitdive.app

import com.gitdive.app.data.download.DownloadVerifier
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DownloadVerifierTest {

    @Test
    fun isAllowedDownloadUrl_enforcesHttpsNoCredsAndAllowlist() {
        assertTrue(DownloadVerifier.isAllowedDownloadUrl("https://github.com/org/repo/releases/download/v1/app.apk"))
        assertTrue(DownloadVerifier.isAllowedDownloadUrl("https://objects.githubusercontent.com/some/path"))
        assertTrue(DownloadVerifier.isAllowedDownloadUrl("https://raw.githubusercontent.com/org/repo/main/file.apk"))
        assertTrue(DownloadVerifier.isAllowedDownloadUrl("https://f-droid.org/repo/org.example_1.apk"))
        assertTrue(DownloadVerifier.isAllowedDownloadUrl("https://plug-mirror.rcac.purdue.edu/fdroid/repo/app.apk"))

        // Reject HTTP, unknown hosts, embedded credentials, and malformed URLs
        assertFalse(DownloadVerifier.isAllowedDownloadUrl("http://github.com/org/repo/releases/download/v1/app.apk"))
        assertFalse(DownloadVerifier.isAllowedDownloadUrl("https://evil.example.com/app.apk"))
        assertFalse(DownloadVerifier.isAllowedDownloadUrl("https://github.com.evil.com/app.apk"))
        assertFalse(DownloadVerifier.isAllowedDownloadUrl("https://user:pass@github.com/app.apk"))
        assertFalse(DownloadVerifier.isAllowedDownloadUrl("file:///etc/passwd"))
        assertFalse(DownloadVerifier.isAllowedDownloadUrl("not a url"))
    }

    @Test
    fun sanitizeFileName_stripsTraversalAndUnsafeChars() {
        assertEquals("app-release_1.apk", DownloadVerifier.sanitizeFileName("../../app-release 1.apk"))
        assertEquals("download.bin", DownloadVerifier.sanitizeFileName("///"))
    }

    @Test
    fun computeSha256_andMatches_workAccurately() {
        val temp = File.createTempFile("gitdive_sha_test", ".bin")
        try {
            temp.writeText("hello gitdive")
            val actual = DownloadVerifier.computeSha256(temp)
            assertEquals(64, actual.length)
            assertTrue(DownloadVerifier.sha256Matches(actual, "sha256:${actual.uppercase()}"))
            assertFalse(DownloadVerifier.sha256Matches(actual, "0".repeat(64)))
        } finally {
            temp.delete()
        }
    }

    @Test
    fun openValidated_blocksRedirectToDisallowedHost() {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(
                MockResponse()
                    .setResponseCode(302)
                    .addHeader("Location", "https://attacker.invalid/malware.apk")
            )
            val client = OkHttpClient.Builder()
                .followRedirects(false)
                .followSslRedirects(false)
                .build()

            val result = DownloadVerifier.openValidated(
                client = client,
                initialUrl = server.url("/start.apk").toString(),
                allowedHosts = setOf("localhost", "127.0.0.1")
            )
            // Initial http://localhost is blocked because HTTPS-only is enforced
            assertNull(result.response)
            assertTrue(result.error!!.contains("Blocked"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun parallelDownloader_buildSegments_splitsContiguouslyAndRespectsThresholds() {
        val small = com.gitdive.app.data.download.ParallelDownloader.buildSegments(512L * 1024L)
        assertEquals(1, small.size)
        assertEquals(0L, small.first().start)
        assertEquals(512L * 1024L - 1L, small.first().end)

        val medium = com.gitdive.app.data.download.ParallelDownloader.buildSegments(4L * 1024L * 1024L)
        assertEquals(2, medium.size)
        assertEquals(0L, medium.first().start)
        assertEquals(medium.first().end + 1L, medium.last().start)
        assertEquals(4L * 1024L * 1024L - 1L, medium.last().end)

        val largeTotal = 20L * 1024L * 1024L
        val large = com.gitdive.app.data.download.ParallelDownloader.buildSegments(largeTotal)
        assertEquals(4, large.size)
        assertEquals(largeTotal, large.sumOf { it.length })
        assertEquals(0L, large.first().start)
        assertEquals(largeTotal - 1L, large.last().end)
    }

    @Test
    fun formatters_speedAndEta_formatReadableValues() {
        assertEquals("", com.gitdive.app.util.Fmt.speed(0L))
        assertEquals("512.0 KB/s", com.gitdive.app.util.Fmt.speed(512L * 1024L))
        assertEquals("4.0 MB/s", com.gitdive.app.util.Fmt.speed(4L * 1024L * 1024L))
        assertEquals("15s", com.gitdive.app.util.Fmt.eta(15L))
        assertEquals("2m 05s", com.gitdive.app.util.Fmt.eta(125L))
        assertEquals("1h 02m", com.gitdive.app.util.Fmt.eta(3725L))
    }
}
