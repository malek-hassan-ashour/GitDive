package com.gitdive.app.data.download

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.gitdive.app.GitDiveApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Handles Pause, Resume, and Cancel actions tapped inside download notifications. */
class DownloadActionReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_PAUSE = "com.gitdive.app.action.DOWNLOAD_PAUSE"
        const val ACTION_RESUME = "com.gitdive.app.action.DOWNLOAD_RESUME"
        const val ACTION_CANCEL = "com.gitdive.app.action.DOWNLOAD_CANCEL"
        const val EXTRA_RECORD_ID = "record_id"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val recordId = intent.getStringExtra(EXTRA_RECORD_ID) ?: return
        val app = context.applicationContext as? GitDiveApplication ?: return
        val pending = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    ACTION_PAUSE -> app.container.downloads.pause(recordId)
                    ACTION_RESUME -> app.container.downloads.resume(recordId)
                    ACTION_CANCEL -> app.container.downloads.remove(recordId)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
