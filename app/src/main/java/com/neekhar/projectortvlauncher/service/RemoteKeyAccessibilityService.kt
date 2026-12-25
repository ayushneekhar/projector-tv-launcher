package com.neekhar.projectortvlauncher.service

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Intent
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
 * Lightweight global key hook for the Lumio Arc 7 hardware remote Settings button.
 *
 * PhoneWindowManager's GlobalKeyManager intercepts KEYCODE_SETTINGS (176) before any
 * Activity receives it and forwards it to MediaTek's GlobalKeyReceiver, which fails silently
 * when Google TV's stock launcher is disabled. Intercepting only KEYCODE_SETTINGS here opens
 * Android TV Settings reliably from any screen with zero window-inspection overhead.
 */
class RemoteKeyAccessibilityService : AccessibilityService() {

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onKeyEvent(event: KeyEvent?): Boolean {
        val keyEvent = event ?: return false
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
