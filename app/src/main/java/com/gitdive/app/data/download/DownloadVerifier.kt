package com.gitdive.app.data.download

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

/** Result of inspecting a downloaded APK with Android PackageManager. */
data class ApkVerificationResult(
    val valid: Boolean,
    val packageName: String? = null,
    val versionName: String? = null,
    val signingCertSha256: String? = null,
    val error: String? = null
)

/** Result of hop-by-hop HTTPS redirect validation. */
data class HopResult(
    val response: Response?,
    val finalUrl: String,
    val hops: List<String>,
    val error: String? = null
)

object DownloadVerifier {

    const val MAX_REDIRECTS = 8

    /** Strict HTTPS allowlist for GitHub releases, raw content, F-Droid, and F-Droid mirrors. */
    val ALLOWED_HOSTS: Set<String> = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "raw.githubusercontent.com",
        "f-droid.org",
        "apt.izzysoft.de",
        "codeberg.org",
        "www.codeberg.org",
        "plug-mirror.rcac.purdue.edu",
        "ftp.fau.de",
        "mirror.cyberbits.eu",
        "mirror.ossplanet.net",
        "mirrors.dotsrc.org",
        "mirror.fcix.net",
        "ftp.gwdg.de",
        "mirror.kumi.systems",
        "mirrors.tuna.tsinghua.edu.cn"
    )

    private val SAFE_NAME = Regex("[^A-Za-z0-9._-]")

    fun sanitizeFileName(raw: String): String {
        val base = raw.substringAfterLast('/').substringAfterLast('\\')
        val cleaned = SAFE_NAME.replace(base, "_").trim('.')
        return cleaned.ifBlank { "download.bin" }
    }

    /** Returns true ONLY if the URL is HTTPS, has no embedded credentials, and its host is allowlisted. */
    fun isAllowedDownloadUrl(rawUrl: String, allowedHosts: Set<String> = ALLOWED_HOSTS): Boolean {
        val parsed = rawUrl.toHttpUrlOrNull() ?: return false
        if (!parsed.isHttps) return false
        if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) return false
        val host = parsed.host.lowercase().trimEnd('.')
        return host in allowedHosts
    }

    /**
     * Opens an HTTPS request validating every redirect hop individually against [allowedHosts].
     * OkHttp automatic redirects MUST be disabled on [client].
     */
    fun openValidated(
        client: OkHttpClient,
        initialUrl: String,
        rangeStartBytes: Long = 0L,
        rangeEndBytes: Long? = null,
        allowedHosts: Set<String> = ALLOWED_HOSTS
    ): HopResult {
        val hops = mutableListOf<String>()
        var currentUrl = initialUrl

        for (hopIndex in 0..MAX_REDIRECTS) {
            if (!isAllowedDownloadUrl(currentUrl, allowedHosts)) {
                return HopResult(
                    response = null,
                    finalUrl = currentUrl,
                    hops = hops,
                    error = "Blocked disallowed URL or non-HTTPS hop: $currentUrl"
                )
            }
            hops.add(currentUrl)

            val reqBuilder = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", "GitDive-Android/1.0 (+verified downloader)")
            when {
                rangeEndBytes != null -> reqBuilder.header("Range", "bytes=$rangeStartBytes-$rangeEndBytes")
                rangeStartBytes > 0L -> reqBuilder.header("Range", "bytes=$rangeStartBytes-")
            }

            val response = client.newCall(reqBuilder.build()).execute()
            val code = response.code
            if (code in setOf(301, 302, 303, 307, 308)) {
                val location = response.header("Location")
                response.close()
                if (location.isNullOrBlank()) {
                    return HopResult(
                        response = null,
                        finalUrl = currentUrl,
                        hops = hops,
                        error = "Redirect HTTP $code missing Location header"
                    )
                }
                val resolved = currentUrl.toHttpUrlOrNull()?.resolve(location)?.toString()
                    ?: return HopResult(
                        response = null,
                        finalUrl = location,
                        hops = hops,
                        error = "Invalid redirect URL: $location"
                    )
                currentUrl = resolved
                continue
            }

            return HopResult(response = response, finalUrl = currentUrl, hops = hops)
        }

        return HopResult(
            response = null,
            finalUrl = currentUrl,
            hops = hops,
            error = "Too many redirects (>$MAX_REDIRECTS)"
        )
    }

    /** Computes lowercase hex SHA-256 of a local file. */
    fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun sha256Matches(actualHex: String, expectedHex: String): Boolean {
        val a = actualHex.trim().removePrefix("sha256:").lowercase()
        val e = expectedHex.trim().removePrefix("sha256:").lowercase()
        return a.length == 64 && a == e
    }

    /** Verifies an APK's package ID and signing certificate SHA-256 using PackageManager. */
    @Suppress("DEPRECATION")
    fun verifyApkArchive(
        context: Context,
        apkFile: File,
        expectedPackageId: String? = null
    ): ApkVerificationResult {
        if (!apkFile.exists() || apkFile.length() == 0L) {
            return ApkVerificationResult(valid = false, error = "APK file is missing or empty")
        }
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val info = pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
            ?: return ApkVerificationResult(valid = false, error = "PackageManager could not parse APK archive")

        val pkgName = info.packageName
        if (!expectedPackageId.isNullOrBlank() && pkgName != expectedPackageId) {
            return ApkVerificationResult(
                valid = false,
                packageName = pkgName,
                versionName = info.versionName,
                error = "Package ID mismatch: expected $expectedPackageId, got $pkgName"
            )
        }

        val sigBytes: ByteArray? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo
            val sigs = when {
                signingInfo == null -> null
                signingInfo.hasMultipleSigners() -> signingInfo.apkContentsSigners
                else -> signingInfo.signingCertificateHistory
            }
            sigs?.firstOrNull()?.toByteArray()
        } else {
            info.signatures?.firstOrNull()?.toByteArray()
        }

        if (sigBytes == null || sigBytes.isEmpty()) {
            return ApkVerificationResult(
                valid = false,
                packageName = pkgName,
                versionName = info.versionName,
                error = "APK has no readable signing certificate"
            )
        }

        val certSha = MessageDigest.getInstance("SHA-256")
            .digest(sigBytes)
            .joinToString("") { "%02x".format(it) }

        return ApkVerificationResult(
            valid = true,
            packageName = pkgName,
            versionName = info.versionName,
            signingCertSha256 = certSha
        )
    }
}
