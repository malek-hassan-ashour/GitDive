package com.gitdive.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.LaptopMac
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.gitdive.app.R
import com.gitdive.app.data.findCategory
import com.gitdive.app.data.local.AppLanguage
import com.gitdive.app.data.model.AppException
import com.gitdive.app.data.model.ContentState
import com.gitdive.app.data.model.RepoCard
import com.gitdive.app.data.model.RepoSource
import com.gitdive.app.ui.AppStrings
import com.gitdive.app.ui.LocalAppLanguage
import com.gitdive.app.ui.LocalAppStrings
import com.gitdive.app.ui.theme.AmberStar
import com.gitdive.app.ui.theme.CatAndroid
import com.gitdive.app.ui.theme.CatCommunication
import com.gitdive.app.ui.theme.CatDevelopment
import com.gitdive.app.ui.theme.CatGames
import com.gitdive.app.ui.theme.CatLibraries
import com.gitdive.app.ui.theme.CatMedia
import com.gitdive.app.ui.theme.CatPrivacy
import com.gitdive.app.ui.theme.CatProductivity
import com.gitdive.app.ui.theme.CatUtilities
import com.gitdive.app.ui.theme.CatWeb
import com.gitdive.app.ui.theme.Green
import com.gitdive.app.ui.theme.GreenDarkBg
import com.gitdive.app.ui.theme.GreenDarkFg
import com.gitdive.app.ui.theme.GreenSoft
import com.gitdive.app.ui.theme.LocalIsDarkTheme
import com.gitdive.app.util.Fmt

/* -------------------- UiState -------------------- */

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Error(val error: AppException) : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
}

class VMFactory(private val creator: () -> ViewModel) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = creator() as T
}

inline fun <reified T : ViewModel> vmFactory(crossinline create: () -> T): VMFactory =
    VMFactory { create() }

/* -------------------- error message mapping -------------------- */

fun AppException.toMessage(strings: AppStrings): String = when (this) {
    is AppException.RateLimit -> strings.errorRateLimit
    is AppException.NotFound -> strings.errorNotFound
    is AppException.Network -> strings.errorNetwork
    is AppException.Generic -> strings.errorGeneric
}

/* -------------------- category visuals -------------------- */

fun categoryIcon(slug: String): ImageVector = when (slug) {
    "all" -> Icons.Rounded.Apps
    "android" -> Icons.Rounded.Smartphone
    "crossplatform" -> Icons.Rounded.Devices
    "desktop" -> Icons.Rounded.LaptopMac
    "media" -> Icons.Rounded.PlayArrow
    "privacy" -> Icons.Rounded.Shield
    "communication" -> Icons.AutoMirrored.Rounded.Message
    "productivity" -> Icons.AutoMirrored.Rounded.Assignment
    "development" -> Icons.Rounded.Code
    "utilities" -> Icons.Rounded.Build
    "web" -> Icons.Rounded.Public
    "games" -> Icons.Rounded.SportsEsports
    "libraries" -> Icons.Rounded.Extension
    else -> Icons.Rounded.Tune
}

fun categoryColor(slug: String): Color = when (slug) {
    "all" -> CatCommunication
    "android" -> CatAndroid
    "crossplatform" -> CatWeb
    "desktop" -> CatDevelopment
    "media" -> CatMedia
    "privacy" -> CatPrivacy
    "communication" -> CatCommunication
    "productivity" -> CatProductivity
    "development" -> CatDevelopment
    "utilities" -> CatUtilities
    "web" -> CatWeb
    "games" -> CatGames
    "libraries" -> CatLibraries
    else -> CatUtilities
}

@Composable
fun categoryLabel(slug: String): String {
    val language = LocalAppLanguage.current
    val category = findCategory(slug) ?: return slug
    return if (language == AppLanguage.ENGLISH) category.en else category.ar
}

/* -------------------- reusable hairline card -------------------- */

@Composable
fun appCardBorder(alpha: Float = 0.72f): BorderStroke =
    BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = alpha))

@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(18.dp),
    color: Color = MaterialTheme.colorScheme.surface,
    border: BorderStroke = appCardBorder(),
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    if (onClick != null) {
        Surface(
            modifier = modifier,
            shape = shape,
            color = color,
            border = border,
            onClick = onClick,
            content = content
        )
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = color,
            border = border,
            content = content
        )
    }
}

/* -------------------- small pieces -------------------- */

@Composable
fun GitDiveLogo(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(R.drawable.logo),
        contentDescription = "GitDive",
        contentScale = ContentScale.Crop,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                shape = RoundedCornerShape(12.dp)
            )
    )
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            if (leadingIcon != null) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(iconTint.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (actionLabel != null && onAction != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onAction)
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 8.dp)
            ) {
                Text(
                    text = actionLabel,
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/** Source badge clearly identifying GitHub, F-Droid, or Both with dark-mode-safe contrast. */
@Composable
fun SourceBadge(source: RepoSource, modifier: Modifier = Modifier) {
    val strings = LocalAppStrings.current
    val dark = LocalIsDarkTheme.current
    val (bg, fg, label, icon) = when (source) {
        RepoSource.GITHUB -> Quad(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
            strings.sourceGitHub,
            Icons.Rounded.Code
        )
        RepoSource.FDROID -> Quad(
            if (dark) GreenDarkBg else GreenSoft,
            if (dark) GreenDarkFg else Green,
            strings.sourceFDroid,
            Icons.Rounded.Verified
        )
        RepoSource.BOTH -> Quad(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            strings.sourceBoth,
            Icons.Rounded.Verified
        )
        RepoSource.IZZYONDROID -> Quad(
            if (dark) Color(0xFF1A3442) else Color(0xFFE0F2FE),
            if (dark) Color(0xFF7DD3FC) else Color(0xFF0369A1),
            strings.sourceIzzyOnDroid,
            Icons.Rounded.Verified
        )
        RepoSource.CODEBERG -> Quad(
            if (dark) Color(0xFF1E2A4A) else Color(0xFFE0E7FF),
            if (dark) Color(0xFFA5B4FC) else Color(0xFF3730A3),
            strings.sourceCodeberg,
            Icons.Rounded.Code
        )
        RepoSource.FORGEJO -> Quad(
            if (dark) Color(0xFF3B2418) else Color(0xFFFFEDD5),
            if (dark) Color(0xFFFDBA74) else Color(0xFFC2410C),
            strings.sourceForgejo,
            Icons.Rounded.Code
        )
        RepoSource.GITEA -> Quad(
            if (dark) Color(0xFF213626) else Color(0xFFDCFCE7),
            if (dark) Color(0xFF86EFAC) else Color(0xFF15803D),
            strings.sourceGitea,
            Icons.Rounded.Code
        )
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(7.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(11.dp)
            )
            Text(
                text = label,
                color = fg,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

/** Honest state badge — READY only when a real APK asset was verified. */
@Composable
fun StateBadge(state: ContentState) {
    val strings = LocalAppStrings.current
    val dark = LocalIsDarkTheme.current
    val (bg, fg, label) = when (state) {
        ContentState.READY -> Triple(
            if (dark) GreenDarkBg else GreenSoft,
            if (dark) GreenDarkFg else Green,
            strings.stateReady
        )
        ContentState.RELEASE -> Triple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            strings.stateRelease
        )
        ContentState.SOURCE -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            strings.stateSource
        )
        ContentState.UNKNOWN -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            strings.stateUnknown
        )
    }
    Surface(color = bg, shape = RoundedCornerShape(8.dp)) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (state == ContentState.READY) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(11.dp)
                )
            }
            Text(
                text = label,
                color = fg,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
fun Avatar(url: String, size: Int, modifier: Modifier = Modifier) {
    val shape = remember(size) { RoundedCornerShape((size / 4.2f).dp) }
    val context = LocalContext.current
    val sizePx = with(LocalDensity.current) { size.dp.roundToPx() }.coerceAtLeast(32)
    val request = remember(url, sizePx) {
        if (url.isBlank()) null
        else ImageRequest.Builder(context)
            .data(url)
            .size(sizePx)
            .precision(Precision.INEXACT)
            .crossfade(100)
            .build()
    }
    Box(
        modifier = modifier
            .size(size.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f), shape)
    ) {
        if (request != null) {
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size.dp)
            )
        }
    }
}

/* -------------------- states -------------------- */

@Composable
fun LoadingBox(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(180.dp),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(
            strokeWidth = 3.dp,
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )
    }
}

@Composable
fun ErrorBox(
    error: AppException,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null
) {
    val strings = LocalAppStrings.current
    AppCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.CloudOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = error.toMessage(strings),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (onRetry != null) {
                Spacer(Modifier.height(14.dp))
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(12.dp),
                    onClick = onRetry,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("retry_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            strings.actionRetry,
                            color = MaterialTheme.colorScheme.onPrimary,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    ctaLabel: String? = null,
    onCta: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    RoundedCornerShape(24.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(34.dp)
            )
        }
        Spacer(Modifier.height(18.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (ctaLabel != null && onCta != null) {
            Spacer(Modifier.height(18.dp))
            Surface(
                color = MaterialTheme.colorScheme.primary,
                shape = RoundedCornerShape(14.dp),
                onClick = onCta,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp)
                ) {
                    Text(
                        ctaLabel,
                        color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

/* -------------------- cards -------------------- */

/** Standard list item for a repo/app, showing source badge and real timestamp. */
@Composable
fun RepoCardItem(
    card: RepoCard,
    modifier: Modifier = Modifier,
    showAbsoluteTimestamp: Boolean = false,
    onClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    val timestampIso = card.pushedAt.ifBlank { card.updatedAt.ifBlank { card.createdAt } }
    AppCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Avatar(url = card.avatar, size = 50)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = card.display,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    SourceBadge(source = card.source)
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = card.description.ifBlank { card.fullName },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (card.contentState == ContentState.READY) {
                        StateBadge(state = card.contentState)
                    }
                    if (card.source != RepoSource.FDROID && card.source != RepoSource.IZZYONDROID) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.Star,
                                contentDescription = null,
                                tint = AmberStar,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                " ${Fmt.count(card.stars.toLong())}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        card.language?.let { lang ->
                            Text(
                                text = lang,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    } else {
                        card.fdroidInfo?.let { info ->
                            Text(
                                "v${info.versionName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    if (timestampIso.isNotBlank()) {
                        val label = if (showAbsoluteTimestamp) {
                            "${strings.relative(timestampIso)} (${Fmt.dateTime(timestampIso)})"
                        } else {
                            strings.relative(timestampIso)
                        }
                        if (label.isNotBlank()) {
                            Text(
                                text = "• $label",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Compact card for horizontal "trending" carousels with rank pill. */
@Composable
fun TrendingCard(
    card: RepoCard,
    rank: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val rankColor = when (rank) {
        1 -> AmberStar
        2 -> Color(0xFF94A3B8)
        3 -> Color(0xFFD97706)
        else -> MaterialTheme.colorScheme.primary
    }
    AppCard(
        modifier = modifier.width(142.dp),
        shape = RoundedCornerShape(18.dp),
        onClick = onClick
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Surface(
                color = rankColor.copy(alpha = 0.14f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
            ) {
                Text(
                    text = "#$rank",
                    color = rankColor,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Avatar(url = card.avatar, size = 54)
                Spacer(Modifier.height(10.dp))
                Text(
                    text = card.display,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = card.owner,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(8.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.Star,
                            contentDescription = null,
                            tint = AmberStar,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            " ${Fmt.count(card.stars.toLong())}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

/** Home category tile with soft tinted icon well and crisp hairline border. */
@Composable
fun CategoryTile(
    title: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    AppCard(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        onClick = onClick
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(accent.copy(alpha = 0.13f))
                    .border(1.dp, accent.copy(alpha = 0.22f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

/** Back button with full 48dp accessibility touch target. */
@Composable
fun BackButton(onBack: () -> Unit) {
    IconButton(
        onClick = onBack,
        modifier = Modifier.testTag("back_button")
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "Back",
            tint = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.size(22.dp)
        )
    }
}
