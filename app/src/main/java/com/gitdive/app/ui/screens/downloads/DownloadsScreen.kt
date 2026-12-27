package com.gitdive.app.ui.screens.downloads

import android.app.DownloadManager

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gitdive.app.AppContainer
import com.gitdive.app.data.local.DownloadRecord
import com.gitdive.app.ui.LocalAppStrings
import com.gitdive.app.ui.components.EmptyState
import com.gitdive.app.ui.components.vmFactory
import com.gitdive.app.util.Fmt

@Composable
fun DownloadsScreen(container: AppContainer) {
    val vm: DownloadsViewModel = viewModel(factory = vmFactory {
        DownloadsViewModel(container.downloads)
    })
    val records by vm.records.collectAsState()
    val statuses by vm.statuses.collectAsState()
    val strings = LocalAppStrings.current

    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = strings.downloadsScreenTitle,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        )

        if (records.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.Inbox,
                title = strings.emptyDownloads,
                body = strings.emptyDownloadsBody
            )
        } else {
            LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                items(records, key = { it.downloadId }) { record ->
                    DownloadRow(
                        record = record,
                        status = statuses[record.downloadId],
                        strings = strings,
                        onOpen = { vm.open(record) },
                        onRemove = { vm.remove(record) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadRow(
    record: DownloadRecord,
    status: com.gitdive.app.data.local.DownloadStatus?,
    strings: com.gitdive.app.ui.AppStrings,
    onOpen: () -> Unit,
    onRemove: () -> Unit
) {
    val stateLabel = when (status?.state) {
        DownloadManager.STATUS_SUCCESSFUL -> strings.downloadSuccess
        DownloadManager.STATUS_RUNNING -> strings.downloadRunning
        DownloadManager.STATUS_PENDING -> strings.downloadPending
        DownloadManager.STATUS_PAUSED -> strings.downloadPaused
        DownloadManager.STATUS_FAILED -> strings.downloadFailed
        else -> strings.downloadUnknown
    }
    val done = status?.state == DownloadManager.STATUS_SUCCESSFUL

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Rounded.Download,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = record.assetName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${record.owner}/${record.repo} • ${Fmt.size(record.size)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    Icons.Rounded.Delete,
                    contentDescription = strings.remove,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clickable(onClick = onRemove)
                        .padding(6.dp)
                        .size(18.dp)
                )
            }

            Spacer(Modifier.height(8.dp))

            // Real progress from the system DownloadManager.
            val soFar = status?.soFar ?: 0L
            val total = status?.total ?: record.size
            if (status?.state == DownloadManager.STATUS_RUNNING && total > 0) {
                LinearProgressIndicator(
                    progress = { (soFar.toFloat() / total.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "$stateLabel • ${Fmt.size(soFar)} / ${Fmt.size(total)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = stateLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (done) MaterialTheme.colorScheme.tertiary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (done) FontWeight.Bold else FontWeight.Normal
                )
            }

            if (done) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    modifier = Modifier.clickable(onClick = onOpen),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = strings.open,
                            color = MaterialTheme.colorScheme.onPrimary,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
