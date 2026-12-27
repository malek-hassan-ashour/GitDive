package com.gitdive.app.data.local

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.core.content.FileProvider
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

private val Context.downloadsDataStore: DataStore<Preferences> by preferencesDataStore(name = "gitdive_downloads")

@Serializable
data class DownloadRecord(
    val downloadId: Long,
    val owner: String,
    val repo: String,
    val assetName: String,
    val size: Long,
    val contentType: String,
    val url: String,
    val startedAt: Long
)

data class DownloadStatus(
    val state: Int,      // DownloadManager.STATUS_*
    val soFar: Long,
    val total: Long,
    val reason: Int
)

class DownloadsTracker(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }
    private val dm: DownloadManager =
        context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager

    companion object {
        private val RECORDS = stringPreferencesKey("records_json")
        private val SAFE_NAME = Regex("[^A-Za-z0-9._-]")
    }

    val records: Flow<List<DownloadRecord>> = context.downloadsDataStore.data.map { p ->
        p[RECORDS]?.let {
            runCatching { json.decodeFromString<List<DownloadRecord>>(it) }.getOrNull()
        } ?: emptyList()
    }

    /** Enqueue a real system download and track it. Returns the DownloadManager id. */
    suspend fun start(
        owner: String,
        repo: String,
        assetName: String,
        size: Long,
        contentType: String,
        url: String
    ): Long {
        val safeName = SAFE_NAME.replace(assetName, "_")

        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle(assetName)
            .setDescription("$owner/$repo")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "GitDive/$safeName")
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(true)

        val id = dm.enqueue(request)

        context.downloadsDataStore.edit { p ->
            val current = p[RECORDS]?.let {
                runCatching { json.decodeFromString<List<DownloadRecord>>(it) }.getOrNull()
            } ?: emptyList()
            // de-duplicate: drop any older record pointing to the same file name
            val next = current.filterNot { SAFE_NAME.replace(it.assetName, "_") == safeName } +
                DownloadRecord(
                    downloadId = id, owner = owner, repo = repo, assetName = assetName,
                    size = size, contentType = contentType, url = url,
                    startedAt = System.currentTimeMillis()
                )
            p[RECORDS] = json.encodeToString(next.takeLast(50))
        }
        return id
    }

    suspend fun remove(downloadId: Long) {
        context.downloadsDataStore.edit { p ->
            val current = p[RECORDS]?.let {
                runCatching { json.decodeFromString<List<DownloadRecord>>(it) }.getOrNull()
            } ?: emptyList()
            p[RECORDS] = json.encodeToString(current.filterNot { it.downloadId == downloadId })
        }
    }

    suspend fun clearAll() {
        context.downloadsDataStore.edit { it.remove(RECORDS) }
    }

    fun statusOf(downloadId: Long): DownloadStatus? {
        val cursor = dm.query(DownloadManager.Query().setFilterById(downloadId))
        cursor.use { c ->
            if (c.moveToFirst()) {
                return DownloadStatus(
                    state = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)),
                    soFar = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)),
                    total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)),
                    reason = try {
                        c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                    } catch (e: Exception) {
                        0
                    }
                )
            }
        }
        return null
    }

    /** Open a completed download (APK -> install prompt, others -> viewer). */
    fun open(record: DownloadRecord): Boolean {
        val safeName = SAFE_NAME.replace(record.assetName, "_")
        val file = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "GitDive/$safeName"
        )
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
        } catch (e: Exception) {
            try {
                context.startActivity(
                    Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                true
            } catch (e2: Exception) {
                false
            }
        }
    }
}
