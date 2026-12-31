package com.gitdive.app.ui.screens.downloads

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gitdive.app.AppContainer
import com.gitdive.app.data.download.DownloadLiveStats
import com.gitdive.app.data.download.DownloadNotificationHelper
import com.gitdive.app.data.local.db.DownloadRecordEntity
import com.gitdive.app.data.local.db.DownloadStatusCode
import com.gitdive.app.ui.AppStrings
import com.gitdive.app.ui.LocalAppStrings
import com.gitdive.app.ui.components.AppCard
import com.gitdive.app.ui.components.EmptyState
import com.gitdive.app.ui.components.vmFactory
import com.gitdive.app.ui.theme.Green
import com.gitdive.app.ui.theme.GreenDarkBg
import com.gitdive.app.ui.theme.GreenDarkFg
import com.gitdive.app.ui.theme.GreenSoft
import com.gitdive.app.ui.theme.JetBrainsMonoFontFamily
import com.gitdive.app.ui.theme.LocalIsDarkTheme
import com.gitdive.app.ui.theme.TerminalBg
import com.gitdive.app.ui.theme.TerminalBorder
import com.gitdive.app.ui.theme.TerminalText
import com.gitdive.app.util.Fmt

import android.widget.Toast
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.runtime.rememberCoroutineScope
import com.gitdive.app.data.download.SilentInstallResult
import com.gitdive.app.data.local.AppLanguage
import com.gitdive.app.data.model.ApkSecurityReport
import com.gitdive.app.data.model.AppUpdateItem
import com.gitdive.app.data.model.PermissionRiskLevel
import com.gitdive.app.ui.LocalAppLanguage
import com.gitdive.app.util.ApkSecurityScanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun DownloadsScreen(container: AppContainer) {
    val vm: DownloadsViewModel = viewModel(factory = vmFactory {
        DownloadsViewModel(container.downloads, container.updateTracker)
    })
    val records by vm.records.collectAsState()
    val liveStats by vm.liveStats.collectAsState()
    val updates by vm.updates.collectAsState()
    val checkingUpdates by vm.checkingUpdates.collectAsState()
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    val scope = rememberCoroutineScope()

    var inspectedReport by remember { mutableStateOf<ApkSecurityReport?>(null) }

    var notifGranted by remember {
        mutableStateOf(DownloadNotificationHelper.hasNotificationPermission(context))
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifGranted = granted
    }

    inspectedReport?.let { report ->
        AlertDialog(
            onDismissRequest = { inspectedReport = null },
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = strings.permissionsTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "${report.packageName} (${report.versionName})",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (report.dangerousPermissions.isEmpty()) {
                        Text(
                            text = strings.noDangerousPermissions,
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        report.dangerousPermissions.take(12).forEach { finding ->
                            val riskColor = when (finding.risk) {
                                PermissionRiskLevel.HIGH -> MaterialTheme.colorScheme.error
                                PermissionRiskLevel.MEDIUM -> MaterialTheme.colorScheme.tertiary
                                PermissionRiskLevel.LOW -> MaterialTheme.colorScheme.primary
                            }
                            Text(
                                text = "• ${if (language == AppLanguage.ENGLISH) finding.labelEn else finding.labelAr}",
                                style = MaterialTheme.typography.bodySmall,
                                color = riskColor
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectedReport = null }) {
                    Text(strings.closeLabel)
                }
            }
        )
    }

    DownloadsScreenContent(
        records = records,
        liveStats = liveStats,
        updates = updates,
        checkingUpdates = checkingUpdates,
        showNotificationBanner = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notifGranted,
        onRequestNotifications = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        },
        onCheckUpdates = {
            vm.checkForUpdates { count ->
                val msg = if (count == 0) strings.noUpdates else strings.updatesAvailableCount.format(count)
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        },
        onUpdateAll = {
            vm.updateAll { count ->
                if (count > 0) {
                    Toast.makeText(context, strings.updateAllQueued.format(count), Toast.LENGTH_SHORT).show()
                }
            }
        },
        onPause = { vm.pause(it) },
        onResume = { vm.resume(it) },
        onInstall = { record ->
            vm.installWithPreferredMethod(record) { res ->
                when (res) {
                    is SilentInstallResult.Success -> Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                    is SilentInstallResult.FallbackToSystem -> {
                        if (res.reason != "System installer selected") {
                            Toast.makeText(context, strings.silentFallbackNotice, Toast.LENGTH_SHORT).show()
                        }
                    }
                    is SilentInstallResult.Failed -> Toast.makeText(context, res.error, Toast.LENGTH_SHORT).show()
                }
            }
        },
        onInspectPermissions = { record ->
            val path = record.localFilePath ?: return@DownloadsScreenContent
            scope.launch {
                val report = withContext(Dispatchers.IO) {
                    runCatching { ApkSecurityScanner.scanApkFile(context, File(path)) }.getOrNull()
                }
                if (report != null) {
                    inspectedReport = report
                } else {
                    Toast.makeText(context, strings.errorGeneric, Toast.LENGTH_SHORT).show()
                }
            }
        },
        onRemove = { vm.remove(it) }
    )
}

@Composable
fun DownloadsScreenContent(
    records: List<DownloadRecordEntity>,
    liveStats: Map<String, DownloadLiveStats> = emptyMap(),
    updates: List<AppUpdateItem> = emptyList(),
    checkingUpdates: Boolean = false,
    showNotificationBanner: Boolean = false,
    onRequestNotifications: () -> Unit = {},
    onCheckUpdates: () -> Unit = {},
    onUpdateAll: () -> Unit = {},
    onPause: (DownloadRecordEntity) -> Unit,
    onResume: (DownloadRecordEntity) -> Unit,
    onInstall: (DownloadRecordEntity) -> Unit,
    onInspectPermissions: (DownloadRecordEntity) -> Unit = {},
    onRemove: (DownloadRecordEntity) -> Unit
) {
    val strings = LocalAppStrings.current
    val verifiedCount = records.count { it.status == DownloadStatusCode.VERIFIED }
    val activeCount = records.count {
        it.status == DownloadStatusCode.QUEUED ||
            it.status == DownloadStatusCode.RUNNING ||
            it.status == DownloadStatusCode.VERIFYING
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("downloads_screen")
    ) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        text = strings.downloadsScreenTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                if (records.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SummaryChip(
                            label = strings.downloadVerified,
                            count = verifiedCount,
                            color = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.weight(1f)
                        )
                        SummaryChip(
                            label = strings.downloadRunning,
                            count = activeCount,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        SummaryChip(
                            label = strings.searchScopeAll,
                            count = records.size,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f))

        if (showNotificationBanner) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.notifPermissionTitle,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = strings.notifPermissionBody,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(10.dp),
                        onClick = onRequestNotifications,
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .testTag("enable_notifications_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = strings.notifPermissionAction,
                                color = MaterialTheme.colorScheme.onPrimary,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // Updates & "Update All" card
        AppCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .testTag("updates_panel"),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (updates.isEmpty()) {
                            strings.updatesSection
                        } else {
                            "${strings.updatesSection} (${updates.size})"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    if (checkingUpdates) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        TextButton(
                            onClick = onCheckUpdates,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("check_updates_button")
                        ) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(strings.checkUpdates, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                if (updates.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = updates.take(3).joinToString(" • ") {
                            "${it.display} (${it.installedVersion} → ${it.latestVersion})"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = onUpdateAll,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("update_all_button")
                    ) {
                        Icon(
                            Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "${strings.updateAll} (${updates.size})",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        if (records.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.Inbox,
                title = strings.emptyDownloads,
                body = strings.emptyDownloadsBody
            )
        } else {
            LazyColumn(contentPadding = PaddingValues(top = 6.dp, bottom = 20.dp)) {
                items(records, key = { it.id }) { record ->
                    DownloadRow(
                        record = record,
                        stats = liveStats[record.id],
                        strings = strings,
                        onPause = { onPause(record) },
                        onResume = { onResume(record) },
                        onInstall = { onInstall(record) },
                        onInspectPermissions = { onInspectPermissions(record) },
                        onRemove = { onRemove(record) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryChip(
    label: String,
    count: Int,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = color.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.2f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = color
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DownloadRow(
    record: DownloadRecordEntity,
    stats: DownloadLiveStats?,
    strings: AppStrings,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onInstall: () -> Unit,
    onInspectPermissions: () -> Unit,
    onRemove: () -> Unit
) {
    var showLog by remember { mutableStateOf(false) }
    val dark = LocalIsDarkTheme.current

    val stateLabel = when (record.status) {
        DownloadStatusCode.QUEUED -> strings.downloadQueued
        DownloadStatusCode.RUNNING -> strings.downloadRunning
        DownloadStatusCode.PAUSED -> strings.downloadPaused
        DownloadStatusCode.VERIFYING -> strings.downloadVerifying
        DownloadStatusCode.VERIFIED -> strings.downloadVerified
        DownloadStatusCode.FAILED -> strings.downloadFailed
        DownloadStatusCode.CANCELLED -> strings.downloadCancelled
        else -> strings.downloadUnknown
    }

    val isVerified = record.status == DownloadStatusCode.VERIFIED
    val isFailed = record.status == DownloadStatusCode.FAILED
    val isRunning = record.status == DownloadStatusCode.RUNNING
    val isActive = isRunning ||
        record.status == DownloadStatusCode.QUEUED ||
        record.status == DownloadStatusCode.VERIFYING
    val canResume = record.status == DownloadStatusCode.PAUSED || isFailed

    val accentColor = when {
        isVerified -> if (dark) GreenDarkFg else Green
        isFailed -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.primary
    }
    val badgeBg = when {
        isVerified -> if (dark) GreenDarkBg else GreenSoft
        isFailed -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
    }

    AppCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("download_item_${record.id}"),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            1.dp,
            if (isVerified) accentColor.copy(alpha = 0.35f)
            else if (isFailed) MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(badgeBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when {
                            isVerified -> Icons.Rounded.VerifiedUser
                            isFailed -> Icons.Rounded.ErrorOutline
                            else -> Icons.Rounded.Download
                        },
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = record.assetName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${record.owner}/${record.repo} • ${record.source.uppercase()} • ${Fmt.size(record.totalBytes.coerceAtLeast(record.size))}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onRemove) {
                    Icon(
                        Icons.Rounded.Delete,
                        contentDescription = strings.remove,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            val total = record.totalBytes.coerceAtLeast(record.size)
            if ((isRunning || record.status == DownloadStatusCode.PAUSED) && total > 0) {
                val fraction = (record.bytesDownloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(6.dp)),
                    color = accentColor,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    strokeCap = StrokeCap.Round
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$stateLabel • ${Fmt.size(record.bytesDownloaded)} / ${Fmt.size(total)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${(fraction * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        fontWeight = FontWeight.Bold,
                        color = accentColor
                    )
                }

                // Live speed, ETA, and parallel thread badge while actively transferring
                if (isRunning && stats != null && (stats.bytesPerSecond > 0L || stats.segments > 1)) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (stats.bytesPerSecond > 0L) {
                            Surface(
                                shape = RoundedCornerShape(7.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Bolt,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = Fmt.speed(stats.bytesPerSecond),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                        if (stats.segments > 1) {
                            Surface(
                                shape = RoundedCornerShape(7.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = "${stats.segments}× ${strings.turboParallelLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                        stats.etaSeconds?.takeIf { it > 0L }?.let { eta ->
                            Text(
                                text = Fmt.eta(eta),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else if (record.status == DownloadStatusCode.VERIFYING) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(6.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    strokeCap = StrokeCap.Round
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stateLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = badgeBg
                ) {
                    Text(
                        text = record.errorMessage?.let { "$stateLabel: $it" } ?: stateLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor,
                        fontWeight = if (isVerified || isFailed) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            if (!record.actualSha256.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                ) {
                    Text(
                        text = "${strings.sha256Label}: ${record.actualSha256.take(20)}…",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
            Spacer(Modifier.height(8.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isActive && record.status != DownloadStatusCode.VERIFYING) {
                    ActionPill(
                        icon = Icons.Rounded.Pause,
                        label = strings.pause,
                        primary = false,
                        onClick = onPause
                    )
                }
                if (canResume) {
                    ActionPill(
                        icon = Icons.Rounded.PlayArrow,
                        label = strings.resume,
                        primary = true,
                        onClick = onResume
                    )
                }
                if (isVerified) {
                    ActionPill(
                        icon = Icons.AutoMirrored.Rounded.OpenInNew,
                        label = strings.installVerified,
                        primary = true,
                        onClick = onInstall,
                        modifier = Modifier.testTag("install_verified_button")
                    )
                    if (record.assetName.endsWith(".apk", ignoreCase = true) && !record.localFilePath.isNullOrBlank()) {
                        ActionPill(
                            icon = Icons.Rounded.Security,
                            label = strings.inspectPermissions,
                            primary = false,
                            onClick = onInspectPermissions,
                            modifier = Modifier.testTag("inspect_permissions_button")
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                if (record.verificationLog.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showLog = !showLog }
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 8.dp)
                            .testTag("toggle_verification_log"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Terminal,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = strings.verificationLog,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Icon(
                            if (showLog) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(visible = showLog) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(TerminalBg)
                        .border(1.dp, TerminalBorder, RoundedCornerShape(12.dp))
                        .padding(12.dp)
                ) {
                    Text(
                        text = record.verificationLog,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = TerminalText,
                        modifier = Modifier.testTag("verification_log_text")
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionPill(
    icon: ImageVector,
    label: String,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.heightIn(min = 44.dp),
        shape = RoundedCornerShape(12.dp),
        color = if (primary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (primary) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                color = if (primary) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}
