package com.neekhar.projectortvlauncher.ui.grid

import android.os.SystemClock
import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import com.neekhar.projectortvlauncher.core.theme.ArcColors
import com.neekhar.projectortvlauncher.core.theme.ArcMetrics
import com.neekhar.projectortvlauncher.core.ui.GridDirection
import com.neekhar.projectortvlauncher.core.ui.specularBorderBrush
import com.neekhar.projectortvlauncher.data.apps.InstalledApp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Iconic tvOS 16:9 App Card:
 * - Zero-jank spring scale elevation (1.0f -> 1.09f) executed purely inside `graphicsLayer`
 * - Top-lit subtle specular rim + ambient drop shadow (zero neon glow)
 * - Classic tvOS focus-only label reveal directly beneath the focused tile
 * - Hardware-agnostic Long-Press OK (450ms timer + repeat fallback) & MENU key support
 * - Seamless live D-pad Reorder ("jiggle") interception when [isReordering] is active
 */
@Composable
fun AppCardTile(
    app: InstalledApp,
    cacheEpoch: Int,
    focusRequester: FocusRequester,
    isReordering: Boolean,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onReorderMove: (GridDirection) -> Unit,
    onFinishReorder: () -> Unit,
    modifier: Modifier = Modifier,
    showLabel: Boolean = true,
) {
    val scope = rememberCoroutineScope()
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val density = LocalDensity.current

    var holdJob by remember { mutableStateOf<Job?>(null) }
    var isCenterDown by remember { mutableStateOf(false) }
    var longPressFired by remember { mutableStateOf(false) }
    var centerDownAtMs by remember { mutableStateOf(0L) }

    DisposableEffect(Unit) {
        onDispose {
            holdJob?.cancel()
        }
    }

    LaunchedEffect(focused) {
        if (!focused) {
            holdJob?.cancel()
            isCenterDown = false
            longPressFired = false
        }
    }

    val isElevated = focused || isReordering
    val scale by animateFloatAsState(
        targetValue = when {
            isReordering -> 1.11f
            focused -> ArcMetrics.FocusScale
            else -> 1.0f
        },
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = 460f,
        ),
        label = "tileScale",
    )
    val shadowDp by animateDpAsState(
        targetValue = if (isElevated) 18.dp else 0.dp,
        animationSpec = tween(durationMillis = 160),
        label = "tileShadow",
    )

    val cardShape = remember { RoundedCornerShape(ArcMetrics.CardCornerRadius) }
    val tileRequest = remember(app.packageName, app.lastUpdateTime, app.versionCode, app.hasBanner, cacheEpoch) {
        app.toTileRequest(cacheEpoch)
    }

    Column(
        modifier = modifier
            .zIndex(if (isElevated) 12f else 0f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(ArcMetrics.CardAspectRatio)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    shadowElevation = with(density) { shadowDp.toPx() }
                    shape = cardShape
                    clip = false
                }
                .clip(cardShape)
                .background(ArcColors.surface)
                .focusRequester(focusRequester)
                .onFocusChanged { state ->
                    if (state.isFocused) {
                        onFocused()
                    }
                }
                .onPreviewKeyEvent { keyEvent ->
                    val code = keyEvent.nativeKeyEvent.keyCode

                    if (isReordering) {
                        if (keyEvent.type == KeyEventType.KeyDown) {
                            return@onPreviewKeyEvent when (code) {
                                AndroidKeyEvent.KEYCODE_DPAD_LEFT -> {
                                    onReorderMove(GridDirection.LEFT)
                                    true
                                }
                                AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> {
                                    onReorderMove(GridDirection.RIGHT)
                                    true
                                }
                                AndroidKeyEvent.KEYCODE_DPAD_UP -> {
                                    onReorderMove(GridDirection.UP)
                                    true
                                }
                                AndroidKeyEvent.KEYCODE_DPAD_DOWN -> {
                                    onReorderMove(GridDirection.DOWN)
                                    true
                                }
                                AndroidKeyEvent.KEYCODE_DPAD_CENTER,
                                AndroidKeyEvent.KEYCODE_ENTER,
                                AndroidKeyEvent.KEYCODE_NUMPAD_ENTER,
                                AndroidKeyEvent.KEYCODE_BACK,
                                AndroidKeyEvent.KEYCODE_ESCAPE,
                                -> {
                                    onFinishReorder()
                                    true
                                }
                                else -> false
                            }
                        }
                        return@onPreviewKeyEvent code == AndroidKeyEvent.KEYCODE_DPAD_CENTER ||
                            code == AndroidKeyEvent.KEYCODE_ENTER ||
                            code == AndroidKeyEvent.KEYCODE_BACK
                    }

                    // Instant App Options shortcut via hardware MENU key
                    if (code == AndroidKeyEvent.KEYCODE_MENU) {
                        if (keyEvent.type == KeyEventType.KeyDown && keyEvent.nativeKeyEvent.repeatCount == 0) {
                            onLongClick()
                        }
                        return@onPreviewKeyEvent true
                    }

                    // Reliable Long-Press OK detection (works on remotes with OR without key repeats)
                    if (code == AndroidKeyEvent.KEYCODE_DPAD_CENTER ||
                        code == AndroidKeyEvent.KEYCODE_ENTER ||
                        code == AndroidKeyEvent.KEYCODE_NUMPAD_ENTER
                    ) {
                        when (keyEvent.type) {
                            KeyEventType.KeyDown -> {
                                if (keyEvent.nativeKeyEvent.repeatCount == 0 && !isCenterDown) {
                                    isCenterDown = true
                                    longPressFired = false
                                    centerDownAtMs = SystemClock.uptimeMillis()
                                    holdJob?.cancel()
                                    holdJob = scope.launch {
                                        delay(440L)
                                        if (isCenterDown && !longPressFired) {
                                            longPressFired = true
                                            onLongClick()
                                        }
                                    }
                                } else if (!longPressFired &&
                                    (keyEvent.nativeKeyEvent.repeatCount >= 4 ||
                                        (SystemClock.uptimeMillis() - centerDownAtMs) >= 440L)
                                ) {
                                    longPressFired = true
                                    holdJob?.cancel()
                                    onLongClick()
                                }
                                return@onPreviewKeyEvent true
                            }
                            KeyEventType.KeyUp -> {
                                holdJob?.cancel()
                                val wasLongPress = longPressFired
                                val wasDown = isCenterDown
                                isCenterDown = false
                                longPressFired = false
                                if (wasDown && !wasLongPress) {
                                    onClick()
                                }
                                return@onPreviewKeyEvent true
                            }
                            else -> return@onPreviewKeyEvent false
                        }
                    }

                    false
                }
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                ),
        ) {
            // Pre-scaled 320x180 official Leanback banner or tvOS adaptive palette tile
            AsyncImage(
                model = tileRequest,
                contentDescription = app.label,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )

            // Subtle upper glass sheen on focus (tvOS specular depth without glow)
            if (isElevated) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.12f),
                                    Color.Transparent,
                                ),
                            ),
                        ),
                )
            }

            // Crisp top-lit specular border rim (mint when reordering, subtle white when focused)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(
                        width = when {
                            isReordering -> 2.dp
                            focused -> 1.35.dp
                            else -> 0.75.dp
                        },
                        brush = specularBorderBrush(
                            focused = isElevated,
                            accentTint = if (isReordering) ArcColors.accent else null,
                        ),
                        shape = cardShape,
                    ),
            )

            // Live Reorder Mode pill badge
            if (isReordering) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(ArcColors.accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenWith,
                        contentDescription = "Moving",
                        tint = ArcColors.onAccent,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        }

        if (showLabel) {
            Spacer(Modifier.height(7.dp))
            AppCardLabel(
                app = app,
                visible = isElevated,
                isReordering = isReordering,
            )
        }
    }
}

/**
 * Minimalist tvOS focus-only title reveal. Rendered inside [AppCardTile] for the App Grid,
 * or hoisted beneath the Floating Dock glass capsule so the capsule hugs the 16:9 tiles.
 */
@Composable
fun AppCardLabel(
    app: InstalledApp,
    visible: Boolean,
    isReordering: Boolean,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val titleAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 150),
        label = "tileLabelAlpha",
    )
    val titleOffsetDp by animateDpAsState(
        targetValue = if (visible) 0.dp else 4.dp,
        animationSpec = tween(durationMillis = 150),
        label = "tileLabelOffset",
    )
    Text(
        text = if (isReordering) "Move · ${app.label}" else app.label,
        color = if (isReordering) ArcColors.accent else ArcColors.textPrimary,
        fontSize = 12.5.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp)
            .graphicsLayer {
                alpha = titleAlpha
                translationY = with(density) { titleOffsetDp.toPx() }
            },
    )
}
