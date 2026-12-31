package com.gitdive.app.data.download

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.gitdive.app.data.local.db.DownloadRecordEntity
import com.gitdive.app.data.local.db.DownloadStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.io.File
import java.io.FileInputStream
import java.io.OutputStream

enum class InstallMethod {
    SYSTEM,
    SHIZUKU,
    ROOT
}

sealed interface SilentInstallResult {
    data class Success(val method: InstallMethod, val message: String) : SilentInstallResult
    data class FallbackToSystem(val reason: String) : SilentInstallResult
    data class Failed(val error: String) : SilentInstallResult
}

/**
 * Silent APK installer supporting Shizuku (`rikka.shizuku`) and Root (`su`).
 *
 * Security invariants:
 * - Refuses any download record whose status is not [DownloadStatusCode.VERIFIED].
 * - Re-verifies the APK archive and signing certificate via [DownloadVerifier] before invoking pm install.
 * - Falls back automatically to the standard Android system installer whenever Shizuku/Root is unavailable or fails.
 */
object SilentInstaller {

    const val SHIZUKU_REQUEST_CODE = 7401

    fun isShizukuAvailable(): Boolean = runCatching {
        Shizuku.pingBinder()
    }.getOrDefault(false)

    fun hasShizukuPermission(): Boolean = runCatching {
        if (!Shizuku.pingBinder()) return@runCatching false
        if (Shizuku.isPreV11()) return@runCatching false
        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun requestShizukuPermission(): Boolean = runCatching {
        if (!Shizuku.pingBinder() || Shizuku.isPreV11()) return@runCatching false
        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) return@runCatching true
        if (Shizuku.shouldShowRequestPermissionRationale()) return@runCatching false
        Shizuku.requestPermission(SHIZUKU_REQUEST_CODE)
        true
    }.getOrDefault(false)

    /** Best-effort probe for a working `su` binary without blocking indefinitely. */
    suspend fun isRootAvailable(): Boolean = withContext(Dispatchers.IO) {
        val knownPaths = listOf("/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su")
        val hasBinary = knownPaths.any { File(it).exists() }
        if (!hasBinary) return@withContext false
        runCatching {
            val proc = ProcessBuilder("su", "-c", "id").redirectErrorStream(true).start()
            val out = proc.inputStream.bufferedReader().use { it.readText() }
            val code = proc.waitFor()
            code == 0 && out.contains("uid=0")
        }.getOrDefault(false)
    }

    /**
     * Attempts silent installation using the preferred method (Shizuku -> Root),
     * strictly verifying file integrity & certificate first.
     */
    suspend fun installVerified(
        context: Context,
        record: DownloadRecordEntity,
        preferredMethod: InstallMethod
    ): SilentInstallResult = withContext(Dispatchers.IO) {
        if (record.status != DownloadStatusCode.VERIFIED) {
            return@withContext SilentInstallResult.Failed("Download has not passed verification")
        }
        val path = record.localFilePath ?: return@withContext SilentInstallResult.Failed("Missing local file path")
        val apkFile = File(path)
        if (!apkFile.exists() || !apkFile.name.endsWith(".apk", ignoreCase = true)) {
            return@withContext SilentInstallResult.Failed("Verified APK file missing")
        }

        // Re-verify SHA-256 & APK signing certificate right before privileged install.
        if (!record.actualSha256.isNullOrBlank()) {
            val currentSha = DownloadVerifier.computeSha256(apkFile)
            if (!DownloadVerifier.sha256Matches(currentSha, record.actualSha256)) {
                return@withContext SilentInstallResult.Failed("SHA-256 changed since verification — blocked")
            }
        }
        val apkCheck = DownloadVerifier.verifyApkArchive(context, apkFile, record.expectedPackageId)
        if (!apkCheck.valid) {
            return@withContext SilentInstallResult.Failed(apkCheck.error ?: "APK verification failed")
        }
        if (!record.signingCertSha256.isNullOrBlank() &&
            !apkCheck.signingCertSha256.equals(record.signingCertSha256, ignoreCase = true)
        ) {
            return@withContext SilentInstallResult.Failed("Signing certificate changed — blocked")
        }

        when (preferredMethod) {
            InstallMethod.SYSTEM -> SilentInstallResult.FallbackToSystem("System installer selected")
            InstallMethod.SHIZUKU -> {
                if (!hasShizukuPermission()) {
                    return@withContext SilentInstallResult.FallbackToSystem("Shizuku unavailable or permission not granted")
                }
                installViaShizuku(apkFile)
            }
            InstallMethod.ROOT -> {
                installViaRoot(apkFile)
            }
        }
    }

    private fun installViaShizuku(apkFile: File): SilentInstallResult = runCatching {
        val size = apkFile.length()
        if (size <= 0L) return SilentInstallResult.Failed("Empty APK")

        // Use Shizuku.newProcess via reflection (Shizuku API 13.x keeps it as a protected static method).
        val newProcessMethod = Shizuku::class.java.getDeclaredMethod(
            "newProcess",
            Array<String>::class.java,
            Array<String>::class.java,
            String::class.java
        ).apply { isAccessible = true }

        fun execShizuku(cmd: Array<String>): Process =
            newProcessMethod.invoke(null, cmd, null, null) as Process

        // 1. Create install session
        val createProc = execShizuku(arrayOf("pm", "install-create", "-r", "-S", size.toString()))
        val createOut = createProc.inputStream.bufferedReader().use { it.readText() }
        createProc.waitFor()
        val sessionId = Regex("""\[(\d+)\]""").find(createOut)?.groupValues?.getOrNull(1)
            ?: return SilentInstallResult.FallbackToSystem("Could not create Shizuku install session")

        // 2. Stream APK bytes into session
        val writeProc = execShizuku(arrayOf("pm", "install-write", "-S", size.toString(), sessionId, "base.apk", "-"))
        FileInputStream(apkFile).use { input ->
            val out: OutputStream = writeProc.outputStream
            input.copyTo(out, bufferSize = 64 * 1024)
            out.flush()
            out.close()
        }
        val writeOut = writeProc.inputStream.bufferedReader().use { it.readText() }
        val writeCode = writeProc.waitFor()
        if (writeCode != 0 && !writeOut.contains("Success", ignoreCase = true)) {
            execShizuku(arrayOf("pm", "install-abandon", sessionId)).waitFor()
            return SilentInstallResult.FallbackToSystem("Shizuku install-write failed: $writeOut")
        }

        // 3. Commit install session
        val commitProc = execShizuku(arrayOf("pm", "install-commit", sessionId))
        val commitOut = commitProc.inputStream.bufferedReader().use { it.readText() }
        val commitCode = commitProc.waitFor()
        if (commitCode == 0 && commitOut.contains("Success", ignoreCase = true)) {
            SilentInstallResult.Success(InstallMethod.SHIZUKU, "Installed silently via Shizuku")
        } else {
            SilentInstallResult.FallbackToSystem("Shizuku commit failed: ${commitOut.trim()}")
        }
    }.getOrElse { e ->
        SilentInstallResult.FallbackToSystem("Shizuku error: ${e.message ?: "unknown"}")
    }

    private fun installViaRoot(apkFile: File): SilentInstallResult = runCatching {
        val size = apkFile.length()
        if (size <= 0L) return SilentInstallResult.Failed("Empty APK")

        // Stream bytes over stdin so file paths with spaces or special characters cannot inject shell commands.
        val script = "cat | pm install -r -S $size"
        val proc = ProcessBuilder("su", "-c", script)
            .redirectErrorStream(true)
            .start()
        FileInputStream(apkFile).use { input ->
            val out: OutputStream = proc.outputStream
            input.copyTo(out, bufferSize = 64 * 1024)
            out.flush()
            out.close()
        }
        val output = proc.inputStream.bufferedReader().use { it.readText() }
        val code = proc.waitFor()
        if (code == 0 && output.contains("Success", ignoreCase = true)) {
            SilentInstallResult.Success(InstallMethod.ROOT, "Installed silently via Root")
        } else {
            SilentInstallResult.FallbackToSystem("Root install failed: ${output.trim()}")
        }
    }.getOrElse { e ->
        SilentInstallResult.FallbackToSystem("Root unavailable: ${e.message ?: "unknown"}")
    }

    /** Utility to inspect installed versionName for a package using modern API 33+ overloads. */
    @Suppress("DEPRECATION")
    fun installedVersionName(context: Context, packageName: String): String? = runCatching {
        val pm = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            pm.getPackageInfo(packageName, 0)
        }
        info.versionName
    }.getOrNull()
}
