package com.gitdive.app.ui.screens.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gitdive.app.data.download.DownloadEngine
import com.gitdive.app.data.download.DownloadLiveStats
import com.gitdive.app.data.download.SilentInstallResult
import com.gitdive.app.data.local.db.DownloadRecordEntity
import com.gitdive.app.data.model.AppUpdateItem
import com.gitdive.app.data.update.UpdateTracker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class DownloadsViewModel(
    private val engine: DownloadEngine,
    private val updateTracker: UpdateTracker
) : ViewModel() {

    val records = MutableStateFlow<List<DownloadRecordEntity>>(emptyList())
    val liveStats: StateFlow<Map<String, DownloadLiveStats>> = engine.liveStats
    val updates: StateFlow<List<AppUpdateItem>> = updateTracker.updates
    val checkingUpdates: StateFlow<Boolean> = updateTracker.checking

    init {
        viewModelScope.launch {
            engine.records.collect { records.value = it }
        }
    }

    fun pause(record: DownloadRecordEntity) {
        viewModelScope.launch { engine.pause(record.id) }
    }

    fun resume(record: DownloadRecordEntity) {
        viewModelScope.launch { engine.resume(record.id) }
    }

    fun remove(record: DownloadRecordEntity) {
        viewModelScope.launch { engine.remove(record.id) }
    }

    fun openVerified(record: DownloadRecordEntity): Boolean = engine.openVerified(record)

    fun installWithPreferredMethod(
        record: DownloadRecordEntity,
        onResult: (SilentInstallResult) -> Unit
    ) {
        viewModelScope.launch {
            val result = engine.installWithPreferredMethod(record)
            onResult(result)
        }
    }

    fun checkForUpdates(onDone: (Int) -> Unit = {}) {
        viewModelScope.launch {
            val found = updateTracker.checkForUpdates()
            onDone(found.size)
        }
    }

    fun updateAll(onQueued: (Int) -> Unit = {}) {
        viewModelScope.launch {
            val queued = updateTracker.updateAll()
            onQueued(queued)
        }
    }
}
