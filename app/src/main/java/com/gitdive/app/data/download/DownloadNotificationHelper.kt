package com.gitdive.app.data.download

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.work.ForegroundInfo
import com.gitdive.app.MainActivity
import com.gitdive.app.data.local.AppLanguage
import com.gitdive.app.ui.stringsFor
import com.gitdive.app.util.Fmt
import java.io.File

/**
 * Manages download notification channels, Android 14+ dataSync ForegroundInfo,
 * live speed/ETA progress notifications, and Verified/Failed/Paused alerts.
 */
object DownloadNotificationHelper {

    const val CHANNEL_PROGRESS = "gitdive_downloads_progress"
    const val CHANNEL_STATUS = "gitdive_downloads_status"
    const val EXTRA_OPEN_DOWNLOADS = "extra_open_downloads"

    fun notificationId(recordId: String): Int =
        (recordId.hashCode() and 0x7FFFFFFF).coerceAtLeast(1001)

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun ensureChannels(context: Context, language: AppLanguage = AppLanguage.ARABIC) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val strings = stringsFor(language)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val progressChannel = NotificationChannel(
            CHANNEL_PROGRESS,
            strings.notifChannelProgress,
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = strings.notifChannelProgressDesc
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }

        val statusChannel = NotificationChannel(
            CHANNEL_STATUS,
            strings.notifChannelStatus,
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = strings.notifChannelStatusDesc
            setShowBadge(true)
        }

        manager.createNotificationChannel(progressChannel)
        manager.createNotificationChannel(statusChannel)
    }

    private fun openDownloadsIntent(context: Context, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_DOWNLOADS, true)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun actionIntent(
        context: Context,
        action: String,
        recordId: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, DownloadActionReceiver::class.java).apply {
            this.action = action
            putExtra(DownloadActionReceiver.EXTRA_RECORD_ID, recordId)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun buildProgressNotification(
        context: Context,
        recordId: String,
        title: String,
        language: AppLanguage,
        bytesDownloaded: Long,
        totalBytes: Long,
        bytesPerSecond: Long = 0L,
        etaSeconds: Long? = null,
        segments: Int = 1,
        verifying: Boolean = false
    ): Notification {
        ensureChannels(context, language)
        val strings = stringsFor(language)
        val baseReq = notificationId(recordId)
        val percent = if (totalBytes > 0L) {
            ((bytesDownloaded.toDouble() / totalBytes.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        } else {
            -1
        }

        val subtext = buildString {
            if (verifying) {
                append(strings.downloadVerifying)
            } else {
                if (totalBytes > 0L) {
                    append(Fmt.size(bytesDownloaded)).append(" / ").append(Fmt.size(totalBytes))
                } else if (bytesDownloaded > 0L) {
                    append(Fmt.size(bytesDownloaded))
                } else {
                    append(strings.downloadRunning)
                }
                if (bytesPerSecond > 0L) {
                    append(" • ").append(Fmt.speed(bytesPerSecond))
                }
                if (etaSeconds != null && etaSeconds > 0L) {
                    append(" • ").append(Fmt.eta(etaSeconds))
                }
                if (segments > 1) {
                    append(" • ").append(segments).append("×")
                }
            }
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_PROGRESS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(subtext)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openDownloadsIntent(context, baseReq))

        if (verifying || percent < 0) {
            builder.setProgress(0, 0, true)
        } else {
            builder.setProgress(100, percent, false)
            builder.setSubText("$percent%")
        }

        if (!verifying) {
            builder.addAction(
                android.R.drawable.ic_media_pause,
                strings.pause,
                actionIntent(context, DownloadActionReceiver.ACTION_PAUSE, recordId, baseReq + 1)
            )
            builder.addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                strings.cancel,
                actionIntent(context, DownloadActionReceiver.ACTION_CANCEL, recordId, baseReq + 2)
            )
        }

        return builder.build()
    }

    fun toForegroundInfo(recordId: String, notification: Notification): ForegroundInfo {
        val id = notificationId(recordId)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(id, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(id, notification)
        }
    }

    fun notifyProgress(
        context: Context,
        recordId: String,
        title: String,
        language: AppLanguage,
        bytesDownloaded: Long,
        totalBytes: Long,
        bytesPerSecond: Long,
        etaSeconds: Long?,
        segments: Int,
        verifying: Boolean = false
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return
        val notif = buildProgressNotification(
            context = context,
            recordId = recordId,
            title = title,
            language = language,
            bytesDownloaded = bytesDownloaded,
            totalBytes = totalBytes,
            bytesPerSecond = bytesPerSecond,
            etaSeconds = etaSeconds,
            segments = segments,
            verifying = verifying
        )
        try {
            NotificationManagerCompat.from(context).notify(notificationId(recordId), notif)
        } catch (_: SecurityException) {
            // Permission may have been revoked between check and dispatch.
        } catch (_: RuntimeException) {
        }
    }

    fun notifyVerified(
        context: Context,
        recordId: String,
        title: String,
        filePath: String,
        contentType: String,
        language: AppLanguage
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return
        ensureChannels(context, language)
        val strings = stringsFor(language)
        val baseReq = notificationId(recordId)

        // Only attach direct install intent when the verified file exists on disk.
        val installPendingIntent = runCatching {
            val file = File(filePath)
            if (!file.exists()) return@runCatching null
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val mime = if (file.name.endsWith(".apk", ignoreCase = true)) {
                "application/vnd.android.package-archive"
            } else {
                contentType.ifBlank { "*/*" }
            }
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            PendingIntent.getActivity(
                context,
                baseReq + 3,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }.getOrNull()

        val notif = NotificationCompat.Builder(context, CHANNEL_STATUS)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(strings.notifVerifiedBody)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(installPendingIntent ?: openDownloadsIntent(context, baseReq))
            .apply {
                if (installPendingIntent != null) {
                    addAction(
                        android.R.drawable.stat_sys_download_done,
                        strings.installVerified,
                        installPendingIntent
                    )
                }
            }
            .build()

        try {
            NotificationManagerCompat.from(context).notify(baseReq, notif)
        } catch (_: SecurityException) {
            // Permission may have been revoked between check and dispatch.
        } catch (_: RuntimeException) {
        }
    }

    fun notifyPaused(
        context: Context,
        recordId: String,
        title: String,
        bytesDownloaded: Long,
        totalBytes: Long,
        language: AppLanguage
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return
        ensureChannels(context, language)
        val strings = stringsFor(language)
        val baseReq = notificationId(recordId)
        val detail = if (totalBytes > 0L) {
            "${strings.downloadPaused} • ${Fmt.size(bytesDownloaded)} / ${Fmt.size(totalBytes)}"
        } else {
            strings.downloadPaused
        }

        val notif = NotificationCompat.Builder(context, CHANNEL_STATUS)
            .setSmallIcon(android.R.drawable.ic_media_pause)
            .setContentTitle(title)
            .setContentText(detail)
            .setAutoCancel(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openDownloadsIntent(context, baseReq))
            .addAction(
                android.R.drawable.ic_media_play,
                strings.resume,
                actionIntent(context, DownloadActionReceiver.ACTION_RESUME, recordId, baseReq + 4)
            )
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                strings.cancel,
                actionIntent(context, DownloadActionReceiver.ACTION_CANCEL, recordId, baseReq + 5)
            )
            .build()

        try {
            NotificationManagerCompat.from(context).notify(baseReq, notif)
        } catch (_: SecurityException) {
            // Permission may have been revoked between check and dispatch.
        } catch (_: RuntimeException) {
        }
    }

    fun notifyFailed(
        context: Context,
        recordId: String,
        title: String,
        error: String,
        language: AppLanguage
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return
        ensureChannels(context, language)
        val strings = stringsFor(language)
        val baseReq = notificationId(recordId)

        val notif = NotificationCompat.Builder(context, CHANNEL_STATUS)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(title)
            .setContentText("${strings.downloadFailed}: $error")
            .setStyle(NotificationCompat.BigTextStyle().bigText("${strings.downloadFailed}: $error"))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_ERROR)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(openDownloadsIntent(context, baseReq))
            .addAction(
                android.R.drawable.ic_media_play,
                strings.actionRetry,
                actionIntent(context, DownloadActionReceiver.ACTION_RESUME, recordId, baseReq + 6)
            )
            .build()

        try {
            NotificationManagerCompat.from(context).notify(baseReq, notif)
        } catch (_: SecurityException) {
            // Permission may have been revoked between check and dispatch.
        } catch (_: RuntimeException) {
        }
    }

    fun cancel(context: Context, recordId: String) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(notificationId(recordId))
        }
    }
}
