package com.gitdive.app.ui.screens.repo

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.gitdive.app.data.local.AppLanguage
import com.gitdive.app.data.model.ApkSecurityReport
import com.gitdive.app.data.model.ExodusReport
import com.gitdive.app.data.model.PermissionRiskLevel
import com.gitdive.app.ui.AppStrings
import com.gitdive.app.ui.LocalAppLanguage
import com.gitdive.app.ui.components.AppCard
import com.gitdive.app.ui.components.SectionHeader
import com.gitdive.app.ui.theme.Green
import com.gitdive.app.ui.theme.GreenDarkBg
import com.gitdive.app.ui.theme.GreenDarkFg
import com.gitdive.app.ui.theme.GreenSoft
import com.gitdive.app.ui.theme.JetBrainsMonoFontFamily
import com.gitdive.app.ui.theme.LocalIsDarkTheme

@Composable
internal fun ScreenshotsGallerySection(
    urls: List<String>,
    title: String,
    onSelect: (String) -> Unit
) {
    if (urls.isEmpty()) return
    Column(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(
            title = title,
            leadingIcon = Icons.Rounded.PhotoLibrary,
            iconTint = MaterialTheme.colorScheme.primary
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.testTag("screenshots_gallery")
        ) {
            items(urls, key = { it }) { url ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    ),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .width(156.dp)
                        .height(260.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelect(url) }
                ) {
                    AsyncImage(
                        model = url,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}

@Composable
internal fun ScreenshotLightboxDialog(
    url: String,
    closeLabel: String,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.92f))
                .clickable(onClick = onDismiss)
        ) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.Center)
                    .padding(16.dp)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .background(Color.Black.copy(alpha = 0.55f), CircleShape)
            ) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = closeLabel,
                    tint = Color.White
                )
            }
        }
    }
}

@Composable
internal fun OfflineTranslateButton(
    targetArabic: Boolean,
    showingTranslated: Boolean,
    translating: Boolean,
    strings: AppStrings,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = when {
        translating -> strings.translating
        showingTranslated -> strings.showOriginal
        targetArabic -> strings.translateToArabic
        else -> strings.translateToEnglish
    }
    TextButton(
        onClick = onClick,
        enabled = !translating,
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag("offline_translate_button")
    ) {
        if (translating) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp
            )
        } else {
            Icon(
                Icons.Rounded.Translate,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
internal fun SecurityPrivacyCard(
    packageName: String?,
    exodusReport: ExodusReport?,
    exodusLoading: Boolean,
    localReport: ApkSecurityReport?,
    strings: AppStrings
) {
    if (packageName.isNullOrBlank() && localReport == null && exodusReport == null) return
    val language = LocalAppLanguage.current
    val dark = LocalIsDarkTheme.current
    val context = LocalContext.current
    val safeFg = if (dark) GreenDarkFg else Green
    val safeBg = if (dark) GreenDarkBg.copy(alpha = 0.5f) else GreenSoft.copy(alpha = 0.5f)

    AppCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("security_privacy_card"),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.securityCardTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (!packageName.isNullOrBlank()) {
                        Text(
                            text = packageName,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Exodus Privacy tracker report
            if (!packageName.isNullOrBlank()) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = strings.exodusTrackersTitle,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(6.dp))
                when {
                    exodusLoading -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Text(
                                text = strings.checkingUpdates,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    exodusReport != null && exodusReport.found -> {
                        val isClean = exodusReport.trackerCount == 0
                        val badgeBg = if (isClean) safeBg else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                        val badgeFg = if (isClean) safeFg else MaterialTheme.colorScheme.error
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = badgeBg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (isClean) Icons.Rounded.VerifiedUser else Icons.Rounded.Warning,
                                    contentDescription = null,
                                    tint = badgeFg,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (isClean) {
                                        strings.exodusNoTrackers
                                    } else {
                                        "${exodusReport.trackerCount}: ${exodusReport.trackers.take(4).joinToString(", ")}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = badgeFg,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        if (exodusReport.reportUrl.startsWith("https://")) {
                            TextButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(exodusReport.reportUrl))
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Exodus Privacy", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    else -> {
                        Text(
                            text = strings.exodusNotFound,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Local APK dangerous permissions report
            if (localReport != null) {
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                Spacer(Modifier.height(10.dp))
                val (riskBg, riskFg, riskLabel) = when (localReport.riskLevel) {
                    PermissionRiskLevel.LOW -> Triple(safeBg, safeFg, strings.riskLow)
                    PermissionRiskLevel.MEDIUM -> Triple(
                        MaterialTheme.colorScheme.tertiaryContainer,
                        MaterialTheme.colorScheme.onTertiaryContainer,
                        strings.riskMedium
                    )
                    PermissionRiskLevel.HIGH -> Triple(
                        MaterialTheme.colorScheme.errorContainer,
                        MaterialTheme.colorScheme.error,
                        strings.riskHigh
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = strings.permissionsTitle,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(shape = RoundedCornerShape(8.dp), color = riskBg) {
                        Text(
                            text = riskLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = riskFg,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                if (localReport.dangerousPermissions.isEmpty()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = safeFg,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = strings.noDangerousPermissions,
                            style = MaterialTheme.typography.bodySmall,
                            color = safeFg
                        )
                    }
                } else {
                    localReport.dangerousPermissions.take(8).forEach { finding ->
                        val label = if (language == AppLanguage.ENGLISH) finding.labelEn else finding.labelAr
                        val dotColor = when (finding.risk) {
                            PermissionRiskLevel.HIGH -> MaterialTheme.colorScheme.error
                            PermissionRiskLevel.MEDIUM -> MaterialTheme.colorScheme.tertiary
                            PermissionRiskLevel.LOW -> safeFg
                        }
                        Row(
                            modifier = Modifier.padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}
