package com.gitdive.app.data.download

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.gitdive.app.data.LibraryRepository
import com.gitdive.app.data.download.InstallMethod
import com.gitdive.app.data.download.SilentInstallResult
import com.gitdive.app.data.download.SilentInstaller
import com.gitdive.app.data.local.SettingsStore
import com.gitdive.app.data.local.db.DownloadRecordEntity
import com.gitdive.app.data.local.db.DownloadStatusCode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.util.UUID

/**
 * WorkManager-based high-speed verified download engine:
 * - Expedited dataSync foreground execution so transfers continue with screen locked or app closed
 * - Multi-segment parallel HTTP/2 byte-range transfers (up to 4 concurrent connections)
 * - Strict HTTPS-only allowlist & hop-by-hop redirect validation
 * - Resumable .part + .part.meta checkpoints (including automatic resume after reboot)
 * - SHA-256 + APK signing certificate verification before offering install via FileProvider
 */
class DownloadEngine(
    private val context: Context,
    private val library: LibraryRepository,
    private val settings: SettingsStore
) {
    private val workManager: WorkManager by lazy { WorkManager.getInstance(context) }

    val records: Flow<List<DownloadRecordEntity>> = library.downloads

    private val _liveStats = MutableStateFlow<Map<String, DownloadLiveStats>>(emptyMap())
    val liveStats: StateFlow<Map<String, DownloadLiveStats>> = _liveStats.asStateFlow()

    fun updateLiveStats(id: String, stats: DownloadLiveStats) {
        _liveStats.update { current -> current + (id to stats) }
    }

    fun clearLiveStats(id: String) {
        _liveStats.update { current ->
            if (id in current) current - id else current
        }
    }

    private fun buildRequest(
        id: String,
        wifiOnly: Boolean,
        storageName: String,
        verifyChecksums: Boolean
    ) = OneTimeWorkRequestBuilder<VerifiedDownloadWorker>()
        .setConstraints(
            Constraints.Builder()
                .setRequiredNetworkType(
                    if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
                )
                .build()
        )
        .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
        .setInputData(
            workDataOf(
                VerifiedDownloadWorker.KEY_RECORD_ID to id,
                VerifiedDownloadWorker.KEY_STORAGE to storageName,
                VerifiedDownloadWorker.KEY_VERIFY_CHECKSUMS to verifyChecksums
            )
        )
        .build()

    suspend fun enqueue(
        owner: String,
        repo: String,
        assetName: String,
        size: Long,
        contentType: String,
        url: String,
        source: String = "github",
        expectedSha256: String? = null,
        expectedPackageId: String? = null
    ): String {
        val currentSettings = settings.current()
        DownloadNotificationHelper.ensureChannels(context, currentSettings.language)

        val id = UUID.randomUUID().toString()
        val request = buildRequest(
            id = id,
            wifiOnly = currentSettings.wifiOnlyDownloads,
            storageName = currentSettings.storageLocation.name,
            verifyChecksums = currentSettings.verifyChecksums
        )

        val initialLog = if (!DownloadVerifier.isAllowedDownloadUrl(url)) {
            "Queued (will be blocked by HTTPS host allowlist)"
        } else {
            "Queued turbo parallel download (Wi-Fi only=${currentSettings.wifiOnlyDownloads}, verify=${currentSettings.verifyChecksums}, max ${ParallelDownloader.MAX_SEGMENTS}x segments)"
        }

        val record = DownloadRecordEntity(
            id = id,
            owner = owner,
            repo = repo,
            assetName = assetName,
            size = size,
            contentType = contentType,
            url = url,
            source = source,
            expectedSha256 = expectedSha256?.lowercase(),
            expectedPackageId = expectedPackageId,
            status = DownloadStatusCode.QUEUED,
            totalBytes = size,
            verificationLog = initialLog,
            workId = request.id.toString()
        )
        library.upsertDownload(record)
        workManager.enqueueUniqueWork("gitdive_dl_$id", ExistingWorkPolicy.REPLACE, request)
        return id
    }

    suspend fun pause(id: String) {
        val record = library.getDownload(id) ?: return
        workManager.cancelUniqueWork("gitdive_dl_$id")
        clearLiveStats(id)
        library.upsertDownload(
            record.copy(
                status = DownloadStatusCode.PAUSED,
                updatedAt = System.currentTimeMillis()
            )
        )
        val lang = settings.current().language
        DownloadNotificationHelper.notifyPaused(
            context = context,
            recordId = id,
            title = record.assetName,
            bytesDownloaded = record.bytesDownloaded,
            totalBytes = record.totalBytes.coerceAtLeast(record.size),
            language = lang
        )
    }

    suspend fun resume(id: String) {
        val record = library.getDownload(id) ?: return
        val currentSettings = settings.current()
        DownloadNotificationHelper.ensureChannels(context, currentSettings.language)

        val request = buildRequest(
            id = id,
            wifiOnly = currentSettings.wifiOnlyDownloads,
            storageName = currentSettings.storageLocation.name,
            verifyChecksums = currentSettings.verifyChecksums
        )

        library.upsertDownload(
            record.copy(
                status = DownloadStatusCode.QUEUED,
                errorMessage = null,
                workId = request.id.toString(),
                updatedAt = System.currentTimeMillis()
            )
        )
        workManager.enqueueUniqueWork("gitdive_dl_$id", ExistingWorkPolicy.REPLACE, request)
    }

    /** Re-enqueues any downloads interrupted by device shutdown/reboot or app update. */
    suspend fun resumeInterrupted() {
        val all = library.getAllDownloads()
        val interrupted = all.filter {
            it.status == DownloadStatusCode.QUEUED ||
                it.status == DownloadStatusCode.RUNNING ||
                it.status == DownloadStatusCode.VERIFYING
        }
        if (interrupted.isEmpty()) return
        val currentSettings = settings.current()
        DownloadNotificationHelper.ensureChannels(context, currentSettings.language)

        interrupted.forEach { record ->
            val request = buildRequest(
                id = record.id,
                wifiOnly = currentSettings.wifiOnlyDownloads,
                storageName = currentSettings.storageLocation.name,
                verifyChecksums = currentSettings.verifyChecksums
            )
            library.upsertDownload(
                record.copy(
                    status = DownloadStatusCode.QUEUED,
                    workId = request.id.toString(),
                    updatedAt = System.currentTimeMillis()
                )
            )
            workManager.enqueueUniqueWork("gitdive_dl_${record.id}", ExistingWorkPolicy.REPLACE, request)
        }
    }

    suspend fun remove(id: String) {
        workManager.cancelUniqueWork("gitdive_dl_$id")
        clearLiveStats(id)
        DownloadNotificationHelper.cancel(context, id)
        val record = library.getDownload(id)
        record?.localFilePath?.let { path ->
            runCatching { File(path).delete() }
            runCatching { File("$path.part").delete() }
            runCatching { File("$path.part.meta").delete() }
        }
        library.deleteDownload(id)
    }

    /** Only verified files may be handed to the system installer via FileProvider. */
    fun openVerified(record: DownloadRecordEntity): Boolean {
        if (record.status != DownloadStatusCode.VERIFIED) return false
        val path = record.localFilePath ?: return false
        val file = File(path)
        if (!file.exists()) return false

        return try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val mime = if (file.name.endsWith(".apk", ignoreCase = true)) {
                "application/vnd.android.package-archive"
            } else {
                record.contentType.ifBlank { "*/*" }
            }
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Installs a verified APK using the user's preferred method (Shizuku / Root / System),
     * falling back automatically to the system installer if privileged installation is unavailable.
     */
    suspend fun installWithPreferredMethod(record: DownloadRecordEntity): SilentInstallResult {
        val method = settings.current().installMethod
        if (method == InstallMethod.SYSTEM) {
            return if (openVerified(record)) {
                SilentInstallResult.Success(InstallMethod.SYSTEM, "Opened system installer")
            } else {
                SilentInstallResult.Failed("Could not open system installer")
            }
        }
        return when (val result = SilentInstaller.installVerified(context, record, method)) {
            is SilentInstallResult.Success -> result
            is SilentInstallResult.FallbackToSystem -> {
                val opened = openVerified(record)
                if (opened) {
                    SilentInstallResult.FallbackToSystem(result.reason)
                } else {
                    SilentInstallResult.Failed(result.reason)
                }
            }
            is SilentInstallResult.Failed -> result
        }
    }
}
