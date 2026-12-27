package com.gitdive.app.ui.components

import com.gitdive.app.ui.LocalAppLanguage

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Assignment
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Message
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import coil.compose.AsyncImage
import com.gitdive.app.data.model.AppException
import com.gitdive.app.data.model.ContentState
import com.gitdive.app.data.model.RepoCard
import com.gitdive.app.ui.AppStrings
import com.gitdive.app.ui.LocalAppStrings
import com.gitdive.app.ui.theme.AmberSoft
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
import com.gitdive.app.ui.theme.GreenSoft
import com.gitdive.app.util.Fmt

/* -------------------- UiState -------------------- */

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Error(val error: AppException) : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
}

/** Minimal ViewModel factory for constructor injection. */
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
    "android" -> Icons.Rounded.Smartphone
    "media" -> Icons.Rounded.PlayArrow
    "privacy" -> Icons.Rounded.Shield
    "communication" -> Icons.Rounded.Message
    "productivity" -> Icons.Rounded.Assignment
    "development" -> Icons.Rounded.Code
    "utilities" -> Icons.Rounded.Build
    "web" -> Icons.Rounded.Public
    "games" -> Icons.Rounded.SportsEsports
    "libraries" -> Icons.Rounded.Extension
    else -> Icons.Rounded.Tune
}

fun categoryColor(slug: String): Color = when (slug) {
    "android" -> CatAndroid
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

/** Localized category label driven by the in-app language setting. */
@Composable
fun categoryLabel(slug: String): String {
    val language = LocalAppLanguage.current
    val category = com.gitdive.app.data.findCategory(slug) ?: return slug
    return if (language == com.gitdive.app.data.local.AppLanguage.ENGLISH) category.en else category.ar
}

/* -------------------- small pieces -------------------- */

@Composable
fun GitDiveLogo(modifier: Modifier = Modifier) {
    androidx.compose.foundation.Image(
        painter = androidx.compose.ui.res.painterResource(com.gitdive.app.R.drawable.logo),
        contentDescription = "GitDive",
        modifier = modifier.clip(RoundedCornerShape(10.dp))
    )
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        if (actionLabel != null && onAction != null) {
            Text(
                text = actionLabel,
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.clickable(onClick = onAction)
            )
        }
    }
}

/** Honest state badge — READY only when a real APK asset was verified. */
@Composable
fun StateBadge(state: ContentState) {
    val strings = LocalAppStrings.current
    val (bg, fg, label) = when (state) {
        ContentState.READY -> Triple(GreenSoft, Green, strings.stateReady)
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
        Text(
            text = label,
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun Avatar(url: String, size: Int, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size.dp)
            .clip(RoundedCornerShape((size / 5).dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        AsyncImage(
            model = url,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(size.dp)
        )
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
        CircularProgressIndicator()
    }
}

@Composable
fun ErrorBox(
    error: AppException,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null
) {
    val strings = LocalAppStrings.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Rounded.CloudOff,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(40.dp)
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = error.toMessage(strings),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (onRetry != null) {
            Spacer(Modifier.height(12.dp))
            Surface(
                color = MaterialTheme.colorScheme.primary,
                shape = RoundedCornerShape(12.dp),
                onClick = onRetry
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.actionRetry, color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.labelLarge)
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
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(32.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (ctaLabel != null && onCta != null) {
            Spacer(Modifier.height(16.dp))
            Surface(
                color = MaterialTheme.colorScheme.primary,
                shape = RoundedCornerShape(14.dp),
                onClick = onCta
            ) {
                Text(
                    ctaLabel,
                    color = MaterialTheme.colorScheme.onPrimary,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                )
            }
        }
    }
}

/* -------------------- cards -------------------- */

/** Standard list item for a repo/app. */
@Composable
fun RepoCardItem(
    card: RepoCard,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Avatar(url = card.avatar, size = 48)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = card.display,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (card.contentState == ContentState.READY) {
                        Spacer(Modifier.width(6.dp))
                        StateBadge(state = card.contentState)
                    }
                }
                Text(
                    text = card.description.ifBlank { card.fullName },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Star, contentDescription = null,
                        tint = AmberSoftStar, modifier = Modifier.size(13.dp))
                    Text(" ${Fmt.count(card.stars.toLong())}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    card.language?.let {
                        Spacer(Modifier.width(8.dp))
                        Text("• $it", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text("• ${strings.relative(card.pushedAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private val AmberSoftStar = Color(0xFFF59E0B)

/** Compact card for horizontal "trending" carousels. */
@Composable
fun TrendingCard(
    card: RepoCard,
    rank: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .width(132.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Avatar(url = card.avatar, size = 52)
            Spacer(Modifier.height(8.dp))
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
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Star, contentDescription = null,
                    tint = AmberSoftStar, modifier = Modifier.size(13.dp))
                Text(" ${Fmt.count(card.stars.toLong())}",
                    style = MaterialTheme.typography.labelSmall)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "#$rank",
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/** Home category tile. */
@Composable
fun CategoryTile(
    title: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Back button shared by detail screens. */
@Composable
fun BackButton(onBack: () -> Unit) {
    Icon(
        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onBack)
            .padding(8.dp)
            .size(22.dp)
    )
}
