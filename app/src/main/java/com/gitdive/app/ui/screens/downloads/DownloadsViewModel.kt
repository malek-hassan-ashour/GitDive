package com.gitdive.app.ui.screens.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gitdive.app.data.download.DownloadEngine
import com.gitdive.app.data.download.DownloadLiveStats
import com.gitdive.app.data.local.db.DownloadRecordEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class DownloadsViewModel(private val engine: DownloadEngine) : ViewModel() {

    val records = MutableStateFlow<List<DownloadRecordEntity>>(emptyList())
    val liveStats: StateFlow<Map<String, DownloadLiveStats>> = engine.liveStats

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
}
