package com.neekhar.projectortvlauncher.service

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Intent
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

enum class RemoteKeyDecision {
    /** Do not consume; let Android and the active window handle the key normally. */
    PASS_THROUGH,

    /** Consume the event without launching anything (e.g., KEYCODE_SETTINGS key-up or key repeat). */
    CONSUME_ONLY,

    /** Consume the event and launch Android TV Settings. */
    CONSUME_AND_OPEN_SETTINGS,
}

sealed interface VolumeKeyRepeatAction {
    /** Event is unrelated to volume hold-to-repeat. */
    data object NoOp : VolumeKeyRepeatAction

    /** Start synthetic hold-to-repeat after initial delay (while letting initial ACTION_DOWN pass through). */
    data class StartRepeat(val keyCode: Int, val direction: Int) : VolumeKeyRepeatAction

    /** Stop any active synthetic repeat (key up, canceled, or OS native repeat detected). */
    data object StopRepeat : VolumeKeyRepeatAction
}

/**
 * Pure policy for restoring smooth volume hold-to-repeat when `flagRequestFilterKeyEvents`
 * routes hardware keys through Android's `AccessibilityInputFilter` (which breaks native
 * key-repeat for VOLUME_UP / VOLUME_DOWN on Android TV 14 / MediaTek).
 *
 * Initial `ACTION_DOWN` (`repeatCount == 0`) always passes through to Android so single taps
 * behave 100% natively. If the button stays held and the OS does not emit `repeatCount > 0`,
 * a lightweight synthetic repeat ticks `AudioManager.adjustVolume` until `ACTION_UP` or cancel.
 * If the OS does emit `repeatCount > 0`, synthetic repeat is canceled immediately to avoid
 * double-stepping.
 */
object VolumeKeyRepeatPolicy {
    const val INITIAL_REPEAT_DELAY_MS: Long = 400L
    const val REPEAT_INTERVAL_MS: Long = 90L
    /** Safety ceiling (~11s) in case a Bluetooth remote drops ACTION_UP mid-hold. */
    const val MAX_SYNTHETIC_TICKS: Int = 120

    fun volumeDirectionFor(keyCode: Int): Int? = when (keyCode) {
        KeyEvent.KEYCODE_VOLUME_UP -> AudioManager.ADJUST_RAISE
        KeyEvent.KEYCODE_VOLUME_DOWN -> AudioManager.ADJUST_LOWER
        else -> null
    }

    fun evaluate(
        keyCode: Int,
        action: Int,
        repeatCount: Int,
        flags: Int = 0,
    ): VolumeKeyRepeatAction {
        val direction = volumeDirectionFor(keyCode) ?: return VolumeKeyRepeatAction.NoOp
        val isCanceled = (flags and KeyEvent.FLAG_CANCELED) != 0
        if (isCanceled) return VolumeKeyRepeatAction.StopRepeat

        return when (action) {
            KeyEvent.ACTION_DOWN -> {
                if (repeatCount == 0) {
                    VolumeKeyRepeatAction.StartRepeat(keyCode = keyCode, direction = direction)
                } else {
                    // OS is already delivering native repeats — stop synthetic timer to avoid double-stepping.
                    VolumeKeyRepeatAction.StopRepeat
                }
            }
            KeyEvent.ACTION_UP -> VolumeKeyRepeatAction.StopRepeat
            else -> VolumeKeyRepeatAction.StopRepeat
        }
    }
}

/**
 * Pure policy for filtering hardware remote key events inside [RemoteKeyAccessibilityService].
 */
object RemoteKeyHookPolicy {
    const val KEYCODE_SETTINGS: Int = KeyEvent.KEYCODE_SETTINGS
    /** Linux KEY_F19 (0x00bd) — hardware scanCode emitted by the Lumio Arc 7 RC B080 Settings button. */
    const val SCAN_CODE_LUMIO_SETTINGS: Int = 189
    const val ACTION_DOWN: Int = KeyEvent.ACTION_DOWN
    const val ACTION_UP: Int = KeyEvent.ACTION_UP

    const val TV_SETTINGS_PACKAGE: String = "com.android.tv.settings"
    const val TV_SETTINGS_MAIN_ACTIVITY: String = "com.android.tv.settings.MainSettings"

    fun isSettingsKey(keyCode: Int, scanCode: Int = 0): Boolean =
        keyCode == KEYCODE_SETTINGS || scanCode == SCAN_CODE_LUMIO_SETTINGS

    fun evaluateKeyEvent(
        keyCode: Int,
        action: Int,
        repeatCount: Int,
        scanCode: Int = 0,
    ): RemoteKeyDecision {
        if (!isSettingsKey(keyCode, scanCode)) return RemoteKeyDecision.PASS_THROUGH
        return when (action) {
            ACTION_DOWN -> {
                if (repeatCount == 0) {
                    RemoteKeyDecision.CONSUME_AND_OPEN_SETTINGS
                } else {
                    RemoteKeyDecision.CONSUME_ONLY
                }
            }
            ACTION_UP -> RemoteKeyDecision.CONSUME_ONLY
            else -> RemoteKeyDecision.CONSUME_ONLY
        }
    }

    /**
     * Tries the primary Android Settings launch first, then falls back to the explicit
     * Android TV MainSettings component. Returns true if either launch succeeded.
     */
    fun launchWithFallback(
        tryPrimary: () -> Boolean,
        tryFallback: () -> Boolean,
    ): Boolean = tryPrimary() || tryFallback()
}

/**
 * Lightweight global key hook for the Lumio Arc 7 hardware remote Settings button,
 * plus synthetic volume hold-to-repeat compensation for Android's AccessibilityInputFilter.
 *
 * PhoneWindowManager's GlobalKeyManager intercepts KEYCODE_SETTINGS (176) before any
 * Activity receives it and forwards it to MediaTek's GlobalKeyReceiver, which fails silently
 * when Google TV's stock launcher is disabled. Intercepting only KEYCODE_SETTINGS here opens
 * Android TV Settings reliably from any screen with zero window-inspection overhead.
 */
class RemoteKeyAccessibilityService : AccessibilityService() {

    private val repeatHandler = Handler(Looper.getMainLooper())
    private var activeVolumeKeyCode: Int? = null
    private var activeVolumeDirection: Int = 0
    private var syntheticTickCount: Int = 0

    private val volumeRepeatRunnable = object : Runnable {
        override fun run() {
            val keyCode = activeVolumeKeyCode ?: return
            if (syntheticTickCount >= VolumeKeyRepeatPolicy.MAX_SYNTHETIC_TICKS) {
                stopVolumeRepeat()
                return
            }
            syntheticTickCount++
            runCatching {
                val audioManager = getSystemService(AudioManager::class.java)
                audioManager?.adjustVolume(activeVolumeDirection, AudioManager.FLAG_SHOW_UI)
            }
            if (activeVolumeKeyCode == keyCode) {
                repeatHandler.postDelayed(this, VolumeKeyRepeatPolicy.REPEAT_INTERVAL_MS)
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() {
        stopVolumeRepeat()
    }

    override fun onDestroy() {
        stopVolumeRepeat()
        super.onDestroy()
    }

    override fun onKeyEvent(event: KeyEvent?): Boolean {
        val keyEvent = event ?: return false

        when (
            val volumeAction = VolumeKeyRepeatPolicy.evaluate(
                keyCode = keyEvent.keyCode,
                action = keyEvent.action,
                repeatCount = keyEvent.repeatCount,
                flags = keyEvent.flags,
            )
        ) {
            is VolumeKeyRepeatAction.StartRepeat -> {
                startVolumeRepeat(volumeAction.keyCode, volumeAction.direction)
            }
            VolumeKeyRepeatAction.StopRepeat -> {
                stopVolumeRepeat()
            }
            VolumeKeyRepeatAction.NoOp -> Unit
        }

        return when (
            RemoteKeyHookPolicy.evaluateKeyEvent(
                keyCode = keyEvent.keyCode,
                action = keyEvent.action,
                repeatCount = keyEvent.repeatCount,
                scanCode = keyEvent.scanCode,
            )
        ) {
            RemoteKeyDecision.PASS_THROUGH -> false
            RemoteKeyDecision.CONSUME_ONLY -> true
            RemoteKeyDecision.CONSUME_AND_OPEN_SETTINGS -> {
                openTvSettings()
                true
            }
        }
    }

    private fun startVolumeRepeat(keyCode: Int, direction: Int) {
        stopVolumeRepeat()
        activeVolumeKeyCode = keyCode
        activeVolumeDirection = direction
        syntheticTickCount = 0
        repeatHandler.postDelayed(
            volumeRepeatRunnable,
            VolumeKeyRepeatPolicy.INITIAL_REPEAT_DELAY_MS,
        )
    }

    private fun stopVolumeRepeat() {
        activeVolumeKeyCode = null
        syntheticTickCount = 0
        repeatHandler.removeCallbacks(volumeRepeatRunnable)
    }

    private fun openTvSettings(): Boolean = RemoteKeyHookPolicy.launchWithFallback(
        tryPrimary = {
            runCatching {
                startActivity(
                    Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
                true
            }.getOrDefault(false)
        },
        tryFallback = {
            runCatching {
                startActivity(
                    Intent(Intent.ACTION_MAIN).apply {
                        component = ComponentName(
                            RemoteKeyHookPolicy.TV_SETTINGS_PACKAGE,
                            RemoteKeyHookPolicy.TV_SETTINGS_MAIN_ACTIVITY,
                        )
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    },
                )
                true
            }.getOrDefault(false)
        },
    )
}
