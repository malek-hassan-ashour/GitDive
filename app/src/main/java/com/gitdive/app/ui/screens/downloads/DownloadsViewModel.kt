package com.gitdive.app.ui.screens.downloads

import android.app.DownloadManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gitdive.app.data.local.DownloadRecord
import com.gitdive.app.data.local.DownloadStatus
import com.gitdive.app.data.local.DownloadsTracker
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class DownloadsViewModel(private val tracker: DownloadsTracker) : ViewModel() {

    val records = MutableStateFlow<List<DownloadRecord>>(emptyList())
    val statuses = MutableStateFlow<Map<Long, DownloadStatus?>>(emptyMap())

    init {
        viewModelScope.launch {
            tracker.records.collect { records.value = it }
        }
        // Poll active downloads while the screen exists.
        viewModelScope.launch {
            while (true) {
                val current = records.value
                if (current.isNotEmpty()) {
                    statuses.value = current.associate { it.downloadId to tracker.statusOf(it.downloadId) }
                }
                delay(2000)
            }
        }
    }

    fun remove(record: DownloadRecord) {
        viewModelScope.launch { tracker.remove(record.downloadId) }
    }

    fun open(record: DownloadRecord): Boolean = tracker.open(record)
}
