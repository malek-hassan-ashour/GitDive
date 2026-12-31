package com.gitdive.app.data.update

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.gitdive.app.GitDiveApplication
import com.gitdive.app.MainActivity
import com.gitdive.app.data.AppRepository
import com.gitdive.app.data.LibraryRepository
import com.gitdive.app.data.download.DownloadEngine
import com.gitdive.app.data.download.DownloadNotificationHelper
import com.gitdive.app.data.download.SilentInstaller
import com.gitdive.app.data.local.AppLanguage
import com.gitdive.app.data.model.AppUpdateItem
import com.gitdive.app.data.model.RepoSource
import com.gitdive.app.ui.stringsFor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Compares installed Android apps against followed repositories via PackageManager
 * and exposes real available updates + batch "Update All" enqueueing.
 */
class UpdateTracker(
    private val context: Context,
    private val repository: AppRepository,
    private val library: LibraryRepository,
    private val downloads: DownloadEngine
) {
    companion object {
        private const val WORK_NAME = "gitdive_periodic_update_check"
        private const val NOTIF_ID = 4201

        /** Compares version strings cleanly (strips leading `v`, compares numeric segments). */
        fun isNewerVersion(installed: String?, latest: String?): Boolean {
            if (installed.isNullOrBlank() || latest.isNullOrBlank()) return false
            val a = normalizeVersionParts(installed)
            val b = normalizeVersionParts(latest)
            if (a.isEmpty() || b.isEmpty()) {
                return !installed.trim().removePrefix("v").removePrefix("V")
                    .equals(latest.trim().removePrefix("v").removePrefix("V"), ignoreCase = true)
            }
            val maxLen = maxOf(a.size, b.size)
            for (i in 0 until maxLen) {
                val ai = a.getOrElse(i) { 0 }
                val bi = b.getOrElse(i) { 0 }
                if (bi > ai) return true
                if (bi < ai) return false
            }
            return false
        }

        private fun normalizeVersionParts(raw: String): List<Int> {
            val cleaned = raw.trim().removePrefix("v").removePrefix("V")
                .substringBefore('-')
                .substringBefore('+')
            return Regex("""\d+""").findAll(cleaned).mapNotNull { it.value.toIntOrNull() }.toList()
        }

        fun schedulePeriodic(context: Context, enabled: Boolean) {
            val wm = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return
            if (!enabled) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val req = PeriodicWorkRequestBuilder<UpdateCheckWorker>(12, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()
            wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }

    private val _updates = MutableStateFlow<List<AppUpdateItem>>(emptyList())
    val updates: StateFlow<List<AppUpdateItem>> = _updates.asStateFlow()

    private val _checking = MutableStateFlow(false)
    val checking: StateFlow<Boolean> = _checking.asStateFlow()

    suspend fun checkForUpdates(): List<AppUpdateItem> = withContext(Dispatchers.IO) {
        _checking.value = true
        try {
            val follows = library.getAllFollows()
            val found = mutableListOf<AppUpdateItem>()
            for (follow in follows) {
                val pkg = follow.packageName?.takeIf { it.isNotBlank() } ?: continue
                val installedVer = SilentInstaller.installedVersionName(context, pkg) ?: continue
                val detail = try {
                    repository.getRepoDetail(follow.owner, follow.repo)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                } ?: continue

                val fdroidInfo = detail.fdroidInfo
                val release = detail.card.release
                val latestVer = fdroidInfo?.versionName ?: release?.tag ?: continue
                val apkUrl = fdroidInfo?.downloadUrl ?: release?.apk?.url ?: continue
                val apkName = fdroidInfo?.apkName?.substringAfterLast('/') ?: release?.apk?.name ?: continue
                val size = fdroidInfo?.sizeBytes ?: release?.apk?.size ?: 0L
                val sha = fdroidInfo?.sha256 ?: release?.apk?.sha256

                if (isNewerVersion(installedVer, latestVer)) {
                    found.add(
                        AppUpdateItem(
                            id = follow.id,
                            owner = follow.owner,
                            repo = follow.repo,
                            display = follow.display,
                            packageName = pkg,
                            installedVersion = installedVer,
                            latestVersion = latestVer,
                            source = if (fdroidInfo != null) RepoSource.FDROID else detail.card.source,
                            downloadUrl = apkUrl,
                            assetName = apkName,
                            sizeBytes = size,
                            expectedSha256 = sha
                        )
                    )
                }
            }
            _updates.value = found
            found
        } finally {
            _checking.value = false
        }
    }

    /** Batch-enqueues verified downloads for every available update ("Update All"). */
    suspend fun updateAll(): Int {
        val current = _updates.value
        if (current.isEmpty()) return 0
        current.forEach { item ->
            downloads.enqueue(
                owner = item.owner,
                repo = item.repo,
                assetName = item.assetName,
                size = item.sizeBytes,
                contentType = "application/vnd.android.package-archive",
                url = item.downloadUrl,
                source = item.source.name.lowercase(),
                expectedSha256 = item.expectedSha256,
                expectedPackageId = item.packageName
            )
        }
        return current.size
    }

    fun notifyUpdatesAvailable(count: Int, language: AppLanguage) {
        if (count <= 0) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return

        DownloadNotificationHelper.ensureChannels(context, language)
        val strings = stringsFor(language)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(DownloadNotificationHelper.EXTRA_OPEN_DOWNLOADS, true)
        }
        val pi = PendingIntent.getActivity(
            context,
            NOTIF_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(context, DownloadNotificationHelper.CHANNEL_STATUS)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(strings.updatesAvailableTitle)
            .setContentText(strings.updatesAvailableCount.format(count))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIF_ID, notif)
        } catch (_: SecurityException) {
        } catch (_: RuntimeException) {
        }
    }
}

class UpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? GitDiveApplication ?: return Result.failure()
        val tracker = app.container.updateTracker
        val lang = runCatching { app.container.settings.current().language }.getOrDefault(AppLanguage.ARABIC)
        val found = runCatching { tracker.checkForUpdates() }.getOrElse { return Result.retry() }
        if (found.isNotEmpty()) {
            tracker.notifyUpdatesAvailable(found.size, lang)
        }
        return Result.success()
    }
}
