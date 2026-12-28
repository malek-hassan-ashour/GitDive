package com.gitdive.app.data.download

import android.content.Context
import android.os.Environment
import android.os.PowerManager
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.gitdive.app.GitDiveApplication
import com.gitdive.app.data.local.AppLanguage
import com.gitdive.app.data.local.StorageLocation
import com.gitdive.app.data.local.db.DownloadStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.time.Instant

class VerifiedDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    companion object {
        const val KEY_RECORD_ID = "record_id"
        const val KEY_STORAGE = "storage_location"
        const val KEY_VERIFY_CHECKSUMS = "verify_checksums"
        private const val WAKELOCK_TIMEOUT_MS = 30L * 60L * 1000L // 30 min max safety bound
        private val sharedClient: OkHttpClient by lazy { ParallelDownloader.createFastClient() }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val recordId = inputData.getString(KEY_RECORD_ID) ?: "pending"
        val app = applicationContext as? GitDiveApplication
        val lang = runCatching { app?.container?.settings?.current()?.language }.getOrNull()
            ?: AppLanguage.ARABIC
        val record = runCatching { app?.container?.database?.downloadRecordDao()?.getById(recordId) }.getOrNull()
        val notif = DownloadNotificationHelper.buildProgressNotification(
            context = applicationContext,
            recordId = recordId,
            title = record?.assetName ?: "GitDive",
            language = lang,
            bytesDownloaded = record?.bytesDownloaded ?: 0L,
            totalBytes = record?.totalBytes ?: 0L
        )
        return DownloadNotificationHelper.toForegroundInfo(recordId, notif)
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val recordId = inputData.getString(KEY_RECORD_ID) ?: return@withContext Result.failure()
        val app = applicationContext as GitDiveApplication
        val dao = app.container.database.downloadRecordDao()
        val engine = app.container.downloads
        val record = dao.getById(recordId) ?: return@withContext Result.failure()
        val language = runCatching { app.container.settings.current().language }.getOrNull()
            ?: AppLanguage.ARABIC

        val log = StringBuilder(record.verificationLog)
        fun appendLog(line: String) {
            synchronized(log) {
                if (log.isNotEmpty()) log.append('\n')
                log.append("[${Instant.now().toString().substringAfter('T').take(8)}] $line")
            }
        }
        fun currentLog(): String = synchronized(log) { log.toString() }

        // Promote to a dataSync foreground service so downloads survive screen lock & app close
        val initialNotif = DownloadNotificationHelper.buildProgressNotification(
            context = applicationContext,
            recordId = recordId,
            title = record.assetName,
            language = language,
            bytesDownloaded = record.bytesDownloaded,
            totalBytes = record.totalBytes.coerceAtLeast(record.size)
        )
        runCatching {
            setForeground(DownloadNotificationHelper.toForegroundInfo(recordId, initialNotif))
        }

        // Hold a bounded partial WakeLock while actively transferring bytes with the screen off
        val powerManager = applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = powerManager?.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "GitDive::VerifiedDownload:$recordId"
        )?.apply {
            setReferenceCounted(false)
            runCatching { acquire(WAKELOCK_TIMEOUT_MS) }
        }

        val storage = when (inputData.getString(KEY_STORAGE)) {
            StorageLocation.APP_PRIVATE.name -> StorageLocation.APP_PRIVATE
            else -> StorageLocation.PUBLIC_DOWNLOADS
        }
        val verifyChecksums = inputData.getBoolean(KEY_VERIFY_CHECKSUMS, true)

        val dir = resolveTargetDir(applicationContext, storage)
        if (!dir.exists() && !dir.mkdirs()) {
            val err = "Storage directory unavailable"
            appendLog("FAIL: Could not create target directory ${dir.absolutePath}")
            dao.updateState(
                id = recordId,
                status = DownloadStatusCode.FAILED,
                bytesDownloaded = record.bytesDownloaded,
                totalBytes = record.totalBytes,
                verificationLog = currentLog(),
                errorMessage = err
            )
            engine.clearLiveStats(recordId)
            DownloadNotificationHelper.notifyFailed(applicationContext, recordId, record.assetName, err, language)
            runCatching { wakeLock?.takeIf { it.isHeld }?.release() }
            return@withContext Result.failure()
        }

        val safeName = DownloadVerifier.sanitizeFileName(record.assetName)
        val finalFile = File(dir, safeName)
        val partFile = File(dir, "$safeName.part")
        val metaFile = File(dir, "$safeName.part.meta")

        appendLog("Start turbo download: ${record.url}")

        try {
            dao.updateState(
                id = recordId,
                status = DownloadStatusCode.RUNNING,
                bytesDownloaded = record.bytesDownloaded,
                totalBytes = record.totalBytes.coerceAtLeast(record.size),
                verificationLog = currentLog()
            )

            val transfer = ParallelDownloader.download(
                client = sharedClient,
                initialUrl = record.url,
                partFile = partFile,
                metaFile = metaFile,
                fallbackSize = record.size,
                isStopped = { isStopped },
                onLog = { line -> appendLog(line) },
                onProgress = { bytes, total, bps, eta, segments ->
                    engine.updateLiveStats(
                        recordId,
                        DownloadLiveStats(bytesPerSecond = bps, etaSeconds = eta, segments = segments)
                    )
                    setProgress(workDataOf("bytes" to bytes, "total" to total, "bps" to bps, "segments" to segments))
                    dao.updateState(
                        id = recordId,
                        status = DownloadStatusCode.RUNNING,
                        bytesDownloaded = bytes,
                        totalBytes = total,
                        verificationLog = currentLog()
                    )
                    DownloadNotificationHelper.notifyProgress(
                        context = applicationContext,
                        recordId = recordId,
                        title = record.assetName,
                        language = language,
                        bytesDownloaded = bytes,
                        totalBytes = total,
                        bytesPerSecond = bps,
                        etaSeconds = eta,
                        segments = segments,
                        verifying = false
                    )
                }
            )

            if (transfer.paused || isStopped) {
                engine.clearLiveStats(recordId)
                dao.updateState(
                    id = recordId,
                    status = DownloadStatusCode.PAUSED,
                    bytesDownloaded = transfer.bytesDownloaded,
                    totalBytes = transfer.totalBytes,
                    finalUrl = transfer.finalUrl,
                    verificationLog = currentLog()
                )
                DownloadNotificationHelper.notifyPaused(
                    context = applicationContext,
                    recordId = recordId,
                    title = record.assetName,
                    bytesDownloaded = transfer.bytesDownloaded,
                    totalBytes = transfer.totalBytes,
                    language = language
                )
                return@withContext Result.failure()
            }

            if (transfer.error != null) {
                val err = transfer.error
                appendLog("FAIL: $err")
                engine.clearLiveStats(recordId)
                dao.updateState(
                    id = recordId,
                    status = DownloadStatusCode.FAILED,
                    bytesDownloaded = transfer.bytesDownloaded,
                    totalBytes = transfer.totalBytes,
                    finalUrl = transfer.finalUrl,
                    verificationLog = currentLog(),
                    errorMessage = err
                )
                DownloadNotificationHelper.notifyFailed(applicationContext, recordId, record.assetName, err, language)
                return@withContext Result.failure()
            }

            // Verification phase
            appendLog("Transfer complete (${transfer.bytesDownloaded} bytes via ${transfer.segmentCount}x). Verifying integrity…")
            engine.clearLiveStats(recordId)
            dao.updateState(
                id = recordId,
                status = DownloadStatusCode.VERIFYING,
                bytesDownloaded = transfer.bytesDownloaded,
                totalBytes = transfer.totalBytes,
                finalUrl = transfer.finalUrl,
                verificationLog = currentLog()
            )
            DownloadNotificationHelper.notifyProgress(
                context = applicationContext,
                recordId = recordId,
                title = record.assetName,
                language = language,
                bytesDownloaded = transfer.bytesDownloaded,
                totalBytes = transfer.totalBytes,
                bytesPerSecond = 0L,
                etaSeconds = null,
                segments = transfer.segmentCount,
                verifying = true
            )

            val actualSha = DownloadVerifier.computeSha256(partFile)
            appendLog("Computed SHA-256: $actualSha")

            val expectedSha = record.expectedSha256
            if (verifyChecksums && !expectedSha.isNullOrBlank()) {
                if (!DownloadVerifier.sha256Matches(actualSha, expectedSha)) {
                    val err = "SHA-256 mismatch! Expected $expectedSha"
                    appendLog("FAIL: $err")
                    partFile.delete()
                    metaFile.delete()
                    dao.updateState(
                        id = recordId,
                        status = DownloadStatusCode.FAILED,
                        bytesDownloaded = transfer.bytesDownloaded,
                        totalBytes = transfer.totalBytes,
                        finalUrl = transfer.finalUrl,
                        actualSha256 = actualSha,
                        verificationLog = currentLog(),
                        errorMessage = err
                    )
                    DownloadNotificationHelper.notifyFailed(applicationContext, recordId, record.assetName, err, language)
                    return@withContext Result.failure()
                }
                appendLog("PASS: SHA-256 matches upstream digest")
            } else if (!verifyChecksums) {
                appendLog("SKIP: Checksum verification disabled in Settings")
            } else {
                appendLog("INFO: No upstream SHA-256 digest published")
            }

            var actualPkgId: String? = null
            var signingCertSha: String? = null
            if (safeName.endsWith(".apk", ignoreCase = true)) {
                val apkCheck = DownloadVerifier.verifyApkArchive(
                    context = applicationContext,
                    apkFile = partFile,
                    expectedPackageId = record.expectedPackageId
                )
                if (!apkCheck.valid) {
                    val err = apkCheck.error ?: "APK verification failed"
                    appendLog("FAIL: $err")
                    partFile.delete()
                    metaFile.delete()
                    dao.updateState(
                        id = recordId,
                        status = DownloadStatusCode.FAILED,
                        bytesDownloaded = transfer.bytesDownloaded,
                        totalBytes = transfer.totalBytes,
                        finalUrl = transfer.finalUrl,
                        actualSha256 = actualSha,
                        actualPackageId = apkCheck.packageName,
                        verificationLog = currentLog(),
                        errorMessage = err
                    )
                    DownloadNotificationHelper.notifyFailed(applicationContext, recordId, record.assetName, err, language)
                    return@withContext Result.failure()
                }
                actualPkgId = apkCheck.packageName
                signingCertSha = apkCheck.signingCertSha256
                appendLog("PASS: APK package verified ($actualPkgId v${apkCheck.versionName ?: "?"})")
                appendLog("PASS: Signing cert SHA-256: $signingCertSha")
            }

            // Atomically promote .part -> final file
            if (finalFile.exists()) finalFile.delete()
            val renamed = partFile.renameTo(finalFile)
            if (!renamed) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }
            metaFile.delete()
            appendLog("VERIFIED: Saved to ${finalFile.name}")

            dao.updateState(
                id = recordId,
                status = DownloadStatusCode.VERIFIED,
                bytesDownloaded = transfer.bytesDownloaded,
                totalBytes = transfer.totalBytes.coerceAtLeast(transfer.bytesDownloaded),
                finalUrl = transfer.finalUrl,
                actualSha256 = actualSha,
                actualPackageId = actualPkgId,
                signingCertSha256 = signingCertSha,
                localFilePath = finalFile.absolutePath,
                verificationLog = currentLog(),
                errorMessage = null
            )
            DownloadNotificationHelper.notifyVerified(
                context = applicationContext,
                recordId = recordId,
                title = record.assetName,
                filePath = finalFile.absolutePath,
                contentType = record.contentType,
                language = language
            )
            return@withContext Result.success()
        } catch (ce: CancellationException) {
            engine.clearLiveStats(recordId)
            appendLog("Paused by user (.part retained)")
            val savedBytes = if (partFile.exists()) partFile.length() else record.bytesDownloaded
            dao.updateState(
                id = recordId,
                status = DownloadStatusCode.PAUSED,
                bytesDownloaded = savedBytes,
                totalBytes = record.totalBytes,
                verificationLog = currentLog()
            )
            DownloadNotificationHelper.notifyPaused(
                context = applicationContext,
                recordId = recordId,
                title = record.assetName,
                bytesDownloaded = savedBytes,
                totalBytes = record.totalBytes,
                language = language
            )
            throw ce
        } catch (e: Exception) {
            engine.clearLiveStats(recordId)
            val err = e.message ?: e.javaClass.simpleName
            appendLog("FAIL: $err")
            dao.updateState(
                id = recordId,
                status = DownloadStatusCode.FAILED,
                bytesDownloaded = if (partFile.exists()) partFile.length() else record.bytesDownloaded,
                totalBytes = record.totalBytes,
                verificationLog = currentLog(),
                errorMessage = err
            )
            DownloadNotificationHelper.notifyFailed(applicationContext, recordId, record.assetName, err, language)
            return@withContext Result.failure()
        } finally {
            runCatching { wakeLock?.takeIf { it.isHeld }?.release() }
        }
    }

    private fun resolveTargetDir(context: Context, storage: StorageLocation): File {
        return when (storage) {
            StorageLocation.APP_PRIVATE -> {
                File(context.getExternalFilesDir(null) ?: context.filesDir, "downloads")
            }
            StorageLocation.PUBLIC_DOWNLOADS -> {
                File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "GitDive"
                )
            }
        }
    }
}
