package com.neekhar.projectortvlauncher.core.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import coil3.request.ImageRequest
import coil3.size.Scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.neekhar.projectortvlauncher.core.theme.ArcColors
import com.neekhar.projectortvlauncher.core.theme.TabularNumStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class IdleStage {
    ACTIVE,
    AMBIENT,
}

/**
 * Tracks D-pad / remote inactivity for Arc's projector-safe Ambient Screensaver.
 * Can also be entered immediately via Control Center's "Ambient / Sleep" tile.
 */
class IdleTracker(
    private val monoClockMs: () -> Long = { System.nanoTime() / 1_000_000L },
) {
    @Volatile private var lastActivityMonoMs = monoClockMs()
    private val _stage = MutableStateFlow(IdleStage.ACTIVE)
    val stage: StateFlow<IdleStage> = _stage.asStateFlow()

    @Volatile
    var autoAmbientEnabled: Boolean = true

    fun recordUserActivity() {
        lastActivityMonoMs = monoClockMs()
        if (_stage.value != IdleStage.ACTIVE) {
            _stage.value = IdleStage.ACTIVE
        }
    }

    fun enterAmbientNow() {
        _stage.value = IdleStage.AMBIENT
    }

    fun remainingMs(): Long = (AMBIENT_THRESHOLD_MS - (monoClockMs() - lastActivityMonoMs)).coerceAtLeast(0L)

    fun evaluateNow(nowMonoMs: Long = monoClockMs()): IdleStage {
        if (!autoAmbientEnabled) {
            return _stage.value
        }
        val elapsed = (nowMonoMs - lastActivityMonoMs).coerceAtLeast(0L)
        if (elapsed >= AMBIENT_THRESHOLD_MS && _stage.value != IdleStage.AMBIENT) {
            _stage.value = IdleStage.AMBIENT
        }
        return _stage.value
    }

    companion object {
        const val AMBIENT_THRESHOLD_MS = 5L * 60_000L
    }
}

/**
 * Minimal true-black Ambient Screensaver with gently drifting tabular clock
 * and heavily dimmed cinema backdrop rotation for projector lamp/panel protection.
 */
@Composable
fun AmbientScreensaverOverlay(
    stage: IdleStage,
    backdropUrls: List<String>,
    modifier: Modifier = Modifier,
) {
    val visible = stage == IdleStage.AMBIENT
    var nowEpochMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var backdropIdx by remember { mutableIntStateOf(0) }
    var driftStep by remember { mutableIntStateOf(0) }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(visible, backdropUrls.size, lifecycle) {
        if (!visible) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                nowEpochMs = System.currentTimeMillis()
                delay(60_000L - nowEpochMs % 60_000L)
                driftStep = (driftStep + 1) % 6
            }
        }
    }
    LaunchedEffect(visible, backdropUrls.size, lifecycle) {
        if (!visible || backdropUrls.size < 2) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(45_000L)
                backdropIdx = (backdropIdx + 1) % backdropUrls.size
            }
        }
    }

    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.US) }
    val dateFormat = remember { SimpleDateFormat("EEEE, MMM d", Locale.ENGLISH) }
    val offsetXY = remember(driftStep) {
        when (driftStep) {
            0 -> IntOffset(0, 0)
            1 -> IntOffset(16, -10)
            2 -> IntOffset(-14, -14)
            3 -> IntOffset(-16, 12)
            4 -> IntOffset(14, 14)
            else -> IntOffset(6, -6)
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier.fillMaxSize(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ArcColors.canvas),
        ) {
            val bgUrl = backdropUrls.takeIf { it.isNotEmpty() }?.let { it[backdropIdx % it.size] }
            if (!bgUrl.isNullOrBlank()) {
                val context = LocalContext.current
                AsyncImage(
                    model = remember(context, bgUrl) {
                        ImageRequest.Builder(context).data(bgUrl).size(960, 540).scale(Scale.FIT).build()
                    },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alpha = 0.16f,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ArcColors.canvas.copy(alpha = 0.74f)),
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 56.dp, vertical = 48.dp)
                    .offset { offsetXY },
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val now = Date(nowEpochMs)
                Text(
                    text = timeFormat.format(now),
                    color = ArcColors.textPrimary,
                    style = TabularNumStyle.copy(
                        fontSize = 68.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = (-1.8).sp,
                    ),
                )
                Text(
                    text = dateFormat.format(now),
                    color = ArcColors.textSecondary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Normal,
                )
                Spacer(Modifier.height(4.dp))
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
                        text = "Arc Ambient · Press any button to wake",
                        color = ArcColors.textFaint,
                        fontSize = 13.5.sp,
                    )
                }
            }
        }
    }
}
