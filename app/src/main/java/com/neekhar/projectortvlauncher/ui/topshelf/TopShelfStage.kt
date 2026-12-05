package com.neekhar.projectortvlauncher.ui.topshelf

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import com.neekhar.projectortvlauncher.core.storage.JellyfinConnection
import com.neekhar.projectortvlauncher.core.theme.ArcColors
import com.neekhar.projectortvlauncher.core.theme.ArcMetrics
import com.neekhar.projectortvlauncher.core.theme.TabularNumStyle
import com.neekhar.projectortvlauncher.core.ui.GlassActionButton
import com.neekhar.projectortvlauncher.core.ui.GlassButtonTone
import com.neekhar.projectortvlauncher.core.ui.specularBorderBrush
import com.neekhar.projectortvlauncher.data.apps.InstalledApp
import com.neekhar.projectortvlauncher.data.jellyfin.TopShelfBadgeKind
import com.neekhar.projectortvlauncher.data.jellyfin.TopShelfMediaItem

/**
 * Full-bleed ambient backdrop layer positioned behind the Top Shelf and melting
 * smoothly behind the Floating Top Row Dock — exactly like tvOS's full-screen Top Shelf.
 */
@Composable
fun TopShelfBackdropLayer(
    focusedDockApp: InstalledApp?,
    jellyfinConnection: JellyfinConnection,
    jellyfinItems: List<TopShelfMediaItem>,
    activeTopShelfIndex: Int,
    cacheEpoch: Int,
    scrollDimFraction: Float,
    modifier: Modifier = Modifier,
) {
    val isJellyfin = focusedDockApp?.isJellyfin == true
    val activeMedia = if (isJellyfin && jellyfinConnection.isConnected && jellyfinItems.isNotEmpty()) {
        jellyfinItems[activeTopShelfIndex.coerceIn(0, jellyfinItems.lastIndex)]
    } else {
        null
    }

    val backdropKey: Any = when {
        activeMedia != null -> "media:${activeMedia.id}:${activeMedia.backdropUrl}"
        focusedDockApp != null -> "app:${focusedDockApp.packageName}:$cacheEpoch"
        else -> "default"
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(410.dp)
            .graphicsLayer {
                alpha = (1f - scrollDimFraction * 0.85f).coerceIn(0.12f, 1f)
            },
    ) {
        Crossfade(
            targetState = backdropKey,
            animationSpec = tween(durationMillis = 360),
            label = "topShelfBackdropCrossfade",
        ) { _ ->
            when {
                activeMedia != null && !activeMedia.backdropUrl.isNullOrBlank() -> {
                    AsyncImage(
                        model = activeMedia.backdropUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                focusedDockApp != null -> {
                    val heroReq = remember(
                        focusedDockApp.packageName,
                        focusedDockApp.lastUpdateTime,
                        focusedDockApp.versionCode,
                        focusedDockApp.hasBanner,
                        cacheEpoch,
                    ) {
                        focusedDockApp.toHeroRequest(cacheEpoch)
                    }
                    AsyncImage(
                        model = heroReq,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                else -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(ArcColors.canvas),
                    )
                }
            }
        }

        // Left editorial legibility scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0.0f to Color(0xE0000000),
                        0.45f to Color(0x96000000),
                        0.78f to Color(0x2E000000),
                        1.0f to Color(0x40000000),
                    ),
                ),
        )

        // Seamless bottom fade melting into pure #000000 behind the Floating Dock
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color(0x45000000),
                        0.32f to Color(0x14000000),
                        0.68f to Color(0xB8000000),
                        0.90f to Color(0xF2000000),
                        1.0f to ArcColors.canvas,
                    ),
                ),
        )
    }
}

/**
 * Interactive Top Shelf Stage occupying the upper ~52% of the 1080p viewport:
 * - When Jellyfin is focused & connected: displays active Continue Watching / Up Next hero
 *   details + focusable 16:9 resume cards for 1-click playback.
 * - When Jellyfin is focused & not yet linked: clean quick-link invitation.
 * - When any other app is focused: refined cinematic app hero showcase.
 */
@Composable
fun TopShelfForegroundStage(
    focusedDockApp: InstalledApp?,
    jellyfinConnection: JellyfinConnection,
    jellyfinItems: List<TopShelfMediaItem>,
    isLoadingJellyfin: Boolean,
    activeTopShelfIndex: Int,
    topShelfFirstRequester: FocusRequester,
    linkButtonRequester: FocusRequester,
    statusPillRequester: FocusRequester,
    dockReturnRequester: FocusRequester?,
    onTopShelfItemFocused: (Int) -> Unit,
    onTopShelfItemClick: (TopShelfMediaItem) -> Unit,
    onOpenJellyfinSetup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isJellyfin = focusedDockApp?.isJellyfin == true

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(292.dp)
            .padding(top = ArcMetrics.SafeVertical),
    ) {
        when {
            isJellyfin && jellyfinConnection.isConnected && jellyfinItems.isNotEmpty() -> {
                JellyfinTopShelfContent(
                    items = jellyfinItems,
                    activeIndex = activeTopShelfIndex.coerceIn(0, jellyfinItems.lastIndex),
                    firstCardRequester = topShelfFirstRequester,
                    statusPillRequester = statusPillRequester,
                    dockReturnRequester = dockReturnRequester,
                    onItemFocused = onTopShelfItemFocused,
                    onItemClick = onTopShelfItemClick,
                )
            }
            isJellyfin && !jellyfinConnection.isConnected -> {
                JellyfinUnlinkedTopShelf(
                    linkButtonRequester = linkButtonRequester,
                    statusPillRequester = statusPillRequester,
                    dockReturnRequester = dockReturnRequester,
                    onOpenJellyfinSetup = onOpenJellyfinSetup,
                )
            }
            isJellyfin -> {
                JellyfinEmptyConnectedTopShelf(
                    serverName = jellyfinConnection.serverName.ifBlank { "Jellyfin" },
                    isLoading = isLoadingJellyfin,
                )
            }
            focusedDockApp != null -> {
                AmbientAppTopShelfHero(app = focusedDockApp)
            }
        }
    }
}

@Composable
private fun JellyfinTopShelfContent(
    items: List<TopShelfMediaItem>,
    activeIndex: Int,
    firstCardRequester: FocusRequester,
    statusPillRequester: FocusRequester,
    dockReturnRequester: FocusRequester?,
    onItemFocused: (Int) -> Unit,
    onItemClick: (TopShelfMediaItem) -> Unit,
) {
    val activeItem = items[activeIndex]

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Editorial hero metadata (top-left)
        Column(
            modifier = Modifier
                .fillMaxWidth(0.64f)
                .padding(start = ArcMetrics.SafeHorizontal, top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(
                            if (activeItem.badge == TopShelfBadgeKind.CONTINUE_WATCHING) {
                                ArcColors.accent
                            } else {
                                ArcColors.textSecondary
                            },
                        ),
                )
                Text(
                    text = activeItem.badge.label.uppercase(),
                    color = if (activeItem.badge == TopShelfBadgeKind.CONTINUE_WATCHING) {
                        ArcColors.accent
                    } else {
                        ArcColors.textSecondary
                    },
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.1.sp,
                )
                if (activeItem.remainingLabel.isNotBlank()) {
                    Text(
                        text = "·  ${activeItem.remainingLabel}",
                        color = ArcColors.textSecondary,
                        style = TabularNumStyle.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                }
            }

            Text(
                text = activeItem.title,
                color = ArcColors.textPrimary,
                fontSize = 27.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.5).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (activeItem.subtitle.isNotBlank()) {
                Text(
                    text = activeItem.subtitle,
                    color = ArcColors.textSecondary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Interactive Continue Watching / Up Next card strip directly above the Floating Dock
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 14.dp),
            contentPadding = PaddingValues(horizontal = ArcMetrics.SafeHorizontal),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            itemsIndexed(
                items = items,
                key = { _, item -> item.id },
            ) { index, item ->
                TopShelfMediaCard(
                    item = item,
                    modifier = Modifier
                        .then(
                            if (index == 0) {
                                Modifier.focusRequester(firstCardRequester)
                            } else {
                                Modifier
                            },
                        )
                        .focusProperties {
                            up = statusPillRequester
                            if (dockReturnRequester != null) {
                                down = dockReturnRequester
                            }
                        },
                    onFocused = { onItemFocused(index) },
                    onClick = { onItemClick(item) },
                )
            }
        }
    }
}

@Composable
private fun TopShelfMediaCard(
    item: TopShelfMediaItem,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.07f else 1.0f,
        animationSpec = spring(
            dampingRatio = 0.74f,
            stiffness = 460f,
        ),
        label = "topShelfCardScale",
    )
    val cardShape = remember { RoundedCornerShape(13.dp) }

    Box(
        modifier = modifier
            .width(172.dp)
            .aspectRatio(ArcMetrics.CardAspectRatio)
            .zIndex(if (focused) 10f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                shadowElevation = if (focused) 16f else 0f
                shape = cardShape
                clip = false
            }
            .clip(cardShape)
            .background(ArcColors.surface)
            .onFocusChanged { if (it.isFocused) onFocused() }
            .focusable(interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
    ) {
        if (!item.thumbUrl.isNullOrBlank()) {
            AsyncImage(
                model = item.thumbUrl,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Bottom readability scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.52f to Color(0x28000000),
                        1.0f to Color(0xDC000000),
                    ),
                ),
        )

        // Play pill indicator on focus
        if (focused) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(ArcColors.textPrimary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Resume",
                    tint = ArcColors.canvas,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = item.title,
                color = ArcColors.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.progressFraction > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.22f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(item.progressFraction.coerceIn(0.03f, 1f))
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(ArcColors.accent),
                    )
                }
            }
        }

        // Specular edge rim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .border(
                    width = if (focused) 1.35.dp else 0.75.dp,
                    brush = specularBorderBrush(focused = focused),
                    shape = cardShape,
                ),
        )
    }
}

@Composable
private fun JellyfinUnlinkedTopShelf(
    linkButtonRequester: FocusRequester,
    statusPillRequester: FocusRequester,
    dockReturnRequester: FocusRequester?,
    onOpenJellyfinSetup: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = ArcMetrics.SafeHorizontal)
            .padding(bottom = 26.dp),
        verticalArrangement = Arrangement.Bottom,
        horizontalAlignment = Alignment.Start,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(ArcColors.accent),
            )
            Text(
                text = "JELLYFIN TOP SHELF",
                color = ArcColors.accent,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.2.sp,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Continue Watching on Home",
            color = ArcColors.textPrimary,
            fontSize = 28.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.5).sp,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Link your Jellyfin server (192.168.0.7:8096) with Quick Connect to resume movies & episodes in 1 click.",
            color = ArcColors.textSecondary,
            fontSize = 14.sp,
            maxLines = 2,
            modifier = Modifier.fillMaxWidth(0.62f),
        )
        Spacer(Modifier.height(14.dp))
        GlassActionButton(
            label = "Link Jellyfin Server",
            icon = Icons.Rounded.Link,
            tone = GlassButtonTone.PRIMARY,
            onClick = onOpenJellyfinSetup,
            modifier = Modifier
                .width(236.dp)
                .focusRequester(linkButtonRequester)
                .focusProperties {
                    up = statusPillRequester
                    if (dockReturnRequester != null) {
                        down = dockReturnRequester
                    }
                },
        )
    }
}

@Composable
private fun JellyfinEmptyConnectedTopShelf(
    serverName: String,
    isLoading: Boolean,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = ArcMetrics.SafeHorizontal)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.Bottom,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(ArcColors.accent),
            )
            Text(
                text = serverName.uppercase(),
                color = ArcColors.accent,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.2.sp,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Jellyfin",
            color = ArcColors.textPrimary,
            fontSize = 30.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.6).sp,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (isLoading) {
                "Syncing Continue Watching & Up Next…"
            } else {
                "You're all caught up · Press OK to browse your cinema library"
            },
            color = ArcColors.textSecondary,
            fontSize = 14.sp,
        )
    }
}

@Composable
private fun AmbientAppTopShelfHero(app: InstalledApp) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = ArcMetrics.SafeHorizontal)
            .padding(bottom = 30.dp),
        verticalArrangement = Arrangement.Bottom,
    ) {
        Text(
            text = app.categoryLabel.uppercase(),
            color = ArcColors.textSecondary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.4.sp,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = app.label,
            color = ArcColors.textPrimary,
            fontSize = 32.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.6).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(0.58f),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Press OK to open  ·  Hold OK for options",
            color = ArcColors.textFaint,
            fontSize = 13.sp,
            fontWeight = FontWeight.Normal,
        )
    }
}
