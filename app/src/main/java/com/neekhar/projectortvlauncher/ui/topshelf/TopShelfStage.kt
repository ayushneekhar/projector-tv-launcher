package com.neekhar.projectortvlauncher.ui.topshelf

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import com.neekhar.projectortvlauncher.data.hero.*
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Scale
import com.neekhar.projectortvlauncher.data.apps.AppIconRequest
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
    scrollDimFraction: () -> Float,
    heroArt: String?,
    modifier: Modifier = Modifier,
) {
    val isJellyfin = focusedDockApp?.isJellyfin == true
    val activeMedia = if (isJellyfin && jellyfinConnection.isConnected && jellyfinItems.isNotEmpty()) {
        jellyfinItems[activeTopShelfIndex.coerceIn(0, jellyfinItems.lastIndex)]
    } else {
        null
    }

    val jellyfinBackdropUrl = activeMedia?.backdropUrl?.takeIf { it.isNotBlank() }
    val hasJellyfinBackdrop = jellyfinBackdropUrl != null

    val heroRequest = remember(
        focusedDockApp?.packageName,
        focusedDockApp?.lastUpdateTime,
        focusedDockApp?.versionCode,
        focusedDockApp?.hasBanner,
        cacheEpoch,
    ) {
        focusedDockApp?.toHeroRequest(cacheEpoch)
    }

    val backdropData: Any? = jellyfinBackdropUrl ?: heroArt ?: heroRequest
    val context = LocalContext.current
    val backdropImageRequest = remember(context, backdropData) {
        backdropData?.let { data ->
            ImageRequest.Builder(context)
                .data(data)
                .apply {
                    when {
                        hasJellyfinBackdrop -> size(960, 540)
                        heroArt != null -> size(96, 96)
                        else -> size(640, 360)
                    }
                }
                .scale(Scale.FIT)
                .crossfade(150)
                .build()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = (1f - scrollDimFraction() * 0.85f).coerceIn(0.12f, 1f)
            },
    ) {
        if (backdropImageRequest != null) {
            // Synthesized AppHeroBackdrop bitmaps already bake in horizontal + vertical scrims,
            // skipping two full-width GPU alpha passes for non-Jellyfin Dock apps.
            // Jellyfin network backdrops apply cached legibility scrim Brushes via drawWithCache.
            val imageModifier = if (hasJellyfinBackdrop || heroArt != null) {
                Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val horizontalScrim = Brush.horizontalGradient(
                            0.0f to Color(0xE0000000),
                            0.45f to Color(0x96000000),
                            0.78f to Color(0x2E000000),
                            1.0f to Color(0x40000000),
                        )
                        val verticalScrim = Brush.verticalGradient(
                            0.0f to Color(0x45000000),
                            0.32f to Color(0x14000000),
                            0.68f to Color(0xB8000000),
                            0.90f to Color(0xF2000000),
                            1.0f to ArcColors.canvas,
                        )
                        onDrawWithContent {
                            drawContent()
                            drawRect(horizontalScrim)
                            drawRect(verticalScrim)
                        }
                    }
            } else {
                Modifier.fillMaxSize()
            }

            AsyncImage(
                model = backdropImageRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = imageModifier,
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ArcColors.canvas),
            )
        }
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
    heroes: HeroState,
    cacheEpoch: Int,
    onLaunch: (InstalledApp) -> Unit,
    onToggle: (String) -> Unit,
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
                AppHero(focusedDockApp, heroes, cacheEpoch, topShelfFirstRequester, statusPillRequester,
                    dockReturnRequester, onLaunch, onToggle)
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
            state = rememberLazyListState(initialFirstVisibleItemIndex = activeIndex),
            contentPadding = PaddingValues(horizontal = ArcMetrics.SafeHorizontal, vertical = 6.dp),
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
                            if (index == activeIndex) {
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
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.07f else 1.0f,
        animationSpec = spring(
            dampingRatio = 0.88f,
            stiffness = 780f,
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
            }
            .clip(cardShape)
            .background(ArcColors.surface)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
    ) {
        if (!item.thumbUrl.isNullOrBlank()) {
            val context = LocalContext.current
            AsyncImage(
                model = remember(context, item.thumbUrl) {
                    ImageRequest.Builder(context).data(item.thumbUrl).size(384, 216).scale(Scale.FIT).build()
                },
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Bottom readability scrim (cached Brush via drawWithCache)
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val bottomScrim = Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.52f to Color(0x28000000),
                        1.0f to Color(0xDC000000),
                    )
                    onDrawBehind {
                        drawRect(bottomScrim)
                    }
                },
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
                    width = if (focused) 1.75.dp else 0.75.dp,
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
internal fun AppHero(
    app: InstalledApp,
    heroes: HeroState,
    cacheEpoch: Int,
    first: FocusRequester,
    above: FocusRequester,
    below: FocusRequester?,
    launch: (InstalledApp) -> Unit,
    toggle: (String) -> Unit,
    compact: Boolean = false,
) {
    val pkg = app.packageName
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val history = heroes.history[pkg]
    val now by produceState(System.currentTimeMillis(), lifecycle, pkg, history, heroes.schedule) {
        if (history == null && pkg != F1_PACKAGE) return@produceState
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                value = System.currentTimeMillis()
                kotlinx.coroutines.delay(if (history?.isPlaying == true && history.durationMs > 0) 1_000L else 60_000L)
            }
        }
    }
    val kind = heroes.select(pkg, now)
    val media = heroes.history[pkg]?.takeIf { kind == HeroKind.MEDIA }
    val race = if (kind == HeroKind.GRAND_PRIX) heroes.schedule.firstOrNull { it.end > now } else null
    val badge = when {
        media?.isPlaying == true -> "NOW PLAYING"
        media != null -> "LAST PLAYED · ${interval(now - media.updatedAtMs)} ago"
        race != null -> if (now >= race.start) "LIVE NOW · ${race.name}" else
            "${race.name} · in ${interval(race.start - now)}"
        kind == HeroKind.OFF_SEASON -> "SEASON COMPLETE"
        else -> app.categoryLabel.uppercase()
    }
    val subtitle = if (race != null) {
        val local = Instant.ofEpochMilli(race.start).atZone(ZoneId.systemDefault())
        race.venue + "   ·   " + local.format(DateTimeFormatter.ofPattern("EEE d MMM, HH:mm"))
    } else if (kind == HeroKind.OFF_SEASON) {
        "Season finale  ·  " + heroes.schedule.last().race
    } else media?.subtitle.orEmpty()
    val navigation = Modifier.focusProperties {
        up = above
        if (below != null) down = below
    }
    Row(
        Modifier.fillMaxSize().padding(horizontal = ArcMetrics.SafeHorizontal)
            .padding(bottom = if (compact) 0.dp else 28.dp),
        verticalAlignment = if (compact) Alignment.CenterVertically else Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        if (media == null && race == null) {
            val icon = remember(app, cacheEpoch) { AppIconRequest(app.toTileRequest(cacheEpoch)) }
            AsyncImage(
                model = icon, contentDescription = null,
                modifier = Modifier.size(if (compact) 80.dp else 108.dp)
                    .clip(RoundedCornerShape(20.dp)),
                contentScale = ContentScale.Fit,
            )
        }
        Column(Modifier.fillMaxWidth(0.72f), verticalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(Modifier.size(7.dp).background(ArcColors.accent, CircleShape))
                Text(badge, color = ArcColors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp, maxLines = 1)
            }
            Text(media?.title ?: race?.race ?: app.label, color = ArcColors.textPrimary,
                fontSize = if (compact) 20.sp else 31.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) Text(subtitle, color = ArcColors.textSecondary,
                fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (media != null && media.durationMs > 0) {
                Box(Modifier.width(300.dp).height(3.dp).background(Color.White.copy(alpha = .22f))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(media.position(now).toFloat() / media.durationMs)
                        .background(ArcColors.accent))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassActionButton(
                    label = when {
                        pkg == F1_PACKAGE -> "Open F1 TV"
                        media != null -> "Open ${app.label}"
                        else -> "Launch"
                    },
                    onClick = { launch(app) },
                    modifier = navigation.focusRequester(first).width(if (media == null) 148.dp else 200.dp),
                    icon = Icons.Rounded.PlayArrow, tone = GlassButtonTone.PRIMARY,
                )
                if (media != null && pkg in heroes.active) {
                    GlassActionButton(if (media.isPlaying) "Pause" else "Play",
                        { toggle(pkg) }, navigation.width(110.dp))
                }
            }
        }
    }
}

private fun interval(ms: Long): String {
    val minutes = (ms / 60_000).coerceAtLeast(0)
    return when {
        minutes >= 1440 -> "${minutes / 1440}d ${minutes / 60 % 24}h"
        minutes >= 60 -> "${minutes / 60}h ${minutes % 60}m"
        minutes == 0L -> "<1m"
        else -> "${minutes}m"
    }
}
