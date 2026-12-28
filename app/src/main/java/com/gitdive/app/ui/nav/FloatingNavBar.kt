package com.gitdive.app.ui.nav

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gitdive.app.ui.LocalAppStrings
import com.gitdive.app.ui.theme.BrandCyan
import com.gitdive.app.ui.theme.LocalIsDarkTheme

data class NavDockItem(
    val key: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val badgeCount: Int = 0,
    val showDotBadge: Boolean = false,
    val testTag: String,
    val onClick: () -> Unit
)

/**
 * Flagship floating frosted-glass navigation dock featuring:
 * - Animated spring-physics sliding active pill (RTL & LTR automatic via offset)
 * - Luminous top-rim gradient border and ambient elevation shadow
 * - Smooth icon crossfade/scale pop + active micro-indicator bar + haptic feedback
 * - Live active download count & verified-ready dot badges
 * - Adaptive width cap for foldables/tablets
 */
@Composable
fun GitDiveFloatingNavBar(
    selectedIndex: Int,
    activeDownloadCount: Int,
    hasVerifiedDownloads: Boolean,
    onSelectHome: () -> Unit,
    onSelectDiscover: () -> Unit,
    onSelectDownloads: () -> Unit,
    onSelectLibrary: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val dark = LocalIsDarkTheme.current
    val haptics = LocalHapticFeedback.current

    val currentOnSelectHome by rememberUpdatedState(onSelectHome)
    val currentOnSelectDiscover by rememberUpdatedState(onSelectDiscover)
    val currentOnSelectDownloads by rememberUpdatedState(onSelectDownloads)
    val currentOnSelectLibrary by rememberUpdatedState(onSelectLibrary)

    val items = remember(
        strings,
        activeDownloadCount,
        hasVerifiedDownloads,
        selectedIndex
    ) {
        listOf(
            NavDockItem(
                key = "home",
                label = strings.navHome,
                selectedIcon = Icons.Rounded.Home,
                unselectedIcon = Icons.Outlined.Home,
                testTag = "nav_home",
                onClick = { currentOnSelectHome() }
            ),
            NavDockItem(
                key = "discover",
                label = strings.navDiscover,
                selectedIcon = Icons.Rounded.Explore,
                unselectedIcon = Icons.Outlined.Explore,
                testTag = "nav_discover",
                onClick = { currentOnSelectDiscover() }
            ),
            NavDockItem(
                key = "downloads",
                label = strings.navDownloads,
                selectedIcon = Icons.Rounded.Download,
                unselectedIcon = Icons.Outlined.Download,
                badgeCount = activeDownloadCount,
                showDotBadge = activeDownloadCount == 0 && hasVerifiedDownloads && selectedIndex != 2,
                testTag = "nav_downloads",
                onClick = { currentOnSelectDownloads() }
            ),
            NavDockItem(
                key = "library",
                label = strings.navLibrary,
                selectedIcon = Icons.Rounded.Bookmarks,
                unselectedIcon = Icons.Outlined.Bookmarks,
                testTag = "nav_library",
                onClick = { currentOnSelectLibrary() }
            )
        )
    }

    val safeIndex = selectedIndex.coerceIn(0, items.lastIndex)

    val dockShape = RoundedCornerShape(30.dp)
    val dockFill = if (dark) {
        Color(0xFF0E172B).copy(alpha = 0.94f)
    } else {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
    }
    val rimBrush = if (dark) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.16f),
                MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                Color.White.copy(alpha = 0.04f)
            )
        )
    } else {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.9f),
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f),
                MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color.Transparent,
                        MaterialTheme.colorScheme.background.copy(alpha = 0.82f),
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .height(68.dp)
                .border(width = 1.dp, brush = rimBrush, shape = dockShape),
            shape = dockShape,
            color = dockFill,
            shadowElevation = if (dark) 18.dp else 12.dp,
            tonalElevation = 0.dp
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .padding(horizontal = 6.dp, vertical = 6.dp)
            ) {
                val tabCount = items.size
                val slotWidth = maxWidth / tabCount
                val pillOffset by animateDpAsState(
                    targetValue = slotWidth * safeIndex,
                    animationSpec = spring(
                        dampingRatio = 0.78f,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "nav_pill_offset"
                )

                // Sliding active indicator capsule (automatically respects LTR & RTL layout!)
                val pillBrush = Brush.linearGradient(
                    if (dark) {
                        listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
                            BrandCyan.copy(alpha = 0.14f)
                        )
                    } else {
                        listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
                        )
                    }
                )
                Box(
                    modifier = Modifier
                        .offset(x = pillOffset)
                        .width(slotWidth)
                        .fillMaxHeight()
                        .padding(horizontal = 2.dp)
                        .clip(RoundedCornerShape(23.dp))
                        .background(pillBrush)
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = if (dark) 0.30f else 0.18f),
                            shape = RoundedCornerShape(23.dp)
                        )
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items.forEachIndexed { index, item ->
                        val isSelected = index == safeIndex
                        DockTabButton(
                            item = item,
                            isSelected = isSelected,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            onClick = {
                                if (!isSelected) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                item.onClick()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DockTabButton(
    item: NavDockItem,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val contentColor by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(220),
        label = "nav_color_${item.key}"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (isSelected) 1.08f else 0.96f,
        animationSpec = spring(
            dampingRatio = 0.65f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "nav_scale_${item.key}"
    )
    val indicatorWidth by animateDpAsState(
        targetValue = if (isSelected) 16.dp else 0.dp,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "nav_dot_${item.key}"
    )

    val interactionSource = remember { MutableInteractionSource() }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(23.dp))
            .semantics {
                role = Role.Tab
                selected = isSelected
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .testTag(item.testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        BadgedBox(
            badge = {
                when {
                    item.badgeCount > 0 -> Badge(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ) {
                        Text(
                            text = item.badgeCount.coerceAtMost(9).toString(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    item.showDotBadge -> Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.tertiary)
                            .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape)
                    )
                }
            },
            modifier = Modifier.graphicsLayer {
                scaleX = iconScale
                scaleY = iconScale
            }
        ) {
            AnimatedContent(
                targetState = isSelected,
                transitionSpec = {
                    (fadeIn(tween(180)) + scaleIn(initialScale = 0.85f))
                        .togetherWith(fadeOut(tween(140)) + scaleOut(targetScale = 0.85f))
                },
                label = "nav_icon_${item.key}"
            ) { active ->
                Icon(
                    imageVector = if (active) item.selectedIcon else item.unselectedIcon,
                    contentDescription = item.label,
                    tint = contentColor,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Spacer(Modifier.height(2.dp))

        Text(
            text = item.label,
            color = contentColor,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(Modifier.height(2.dp))

        Box(
            modifier = Modifier
                .width(indicatorWidth)
                .height(2.5.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
        )
    }
}
