package com.neekhar.projectortvlauncher.service

import android.view.KeyEvent
import com.neekhar.projectortvlauncher.data.system.ProjectorCalibration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteKeyAndCalibrationTest {

    @Test
    fun settingsKeyDownInitialPressOpensSettingsAndConsumes() {
        val decision = RemoteKeyHookPolicy.evaluateKeyEvent(
            keyCode = KeyEvent.KEYCODE_SETTINGS,
            action = KeyEvent.ACTION_DOWN,
            repeatCount = 0,
        )
        assertEquals(RemoteKeyDecision.CONSUME_AND_OPEN_SETTINGS, decision)
    }

    @Test
    fun settingsKeyRepeatAndUpConsumeWithoutRelaunching() {
        assertEquals(
            RemoteKeyDecision.CONSUME_ONLY,
            RemoteKeyHookPolicy.evaluateKeyEvent(
                keyCode = KeyEvent.KEYCODE_SETTINGS,
                action = KeyEvent.ACTION_DOWN,
                repeatCount = 1,
            ),
        )
        assertEquals(
            RemoteKeyDecision.CONSUME_ONLY,
            RemoteKeyHookPolicy.evaluateKeyEvent(
                keyCode = KeyEvent.KEYCODE_SETTINGS,
                action = KeyEvent.ACTION_UP,
                repeatCount = 0,
            ),
        )
    }

    @Test
    fun lumioRemoteKeyF19ScanCode189TriggersSettingsHook() {
        assertEquals(
            RemoteKeyDecision.CONSUME_AND_OPEN_SETTINGS,
            RemoteKeyHookPolicy.evaluateKeyEvent(
                keyCode = KeyEvent.KEYCODE_UNKNOWN,
                action = KeyEvent.ACTION_DOWN,
                repeatCount = 0,
                scanCode = RemoteKeyHookPolicy.SCAN_CODE_LUMIO_SETTINGS,
            ),
        )
        assertEquals(
            RemoteKeyDecision.CONSUME_ONLY,
            RemoteKeyHookPolicy.evaluateKeyEvent(
                keyCode = KeyEvent.KEYCODE_UNKNOWN,
                action = KeyEvent.ACTION_DOWN,
                repeatCount = 1,
                scanCode = 189,
            ),
        )
        assertEquals(
            RemoteKeyDecision.CONSUME_ONLY,
            RemoteKeyHookPolicy.evaluateKeyEvent(
                keyCode = KeyEvent.KEYCODE_UNKNOWN,
                action = KeyEvent.ACTION_UP,
                repeatCount = 0,
                scanCode = 189,
            ),
        )
        assertEquals(
            RemoteKeyDecision.PASS_THROUGH,
            RemoteKeyHookPolicy.evaluateKeyEvent(
                keyCode = KeyEvent.KEYCODE_UNKNOWN,
                action = KeyEvent.ACTION_DOWN,
                repeatCount = 0,
                scanCode = 188,
            ),
        )
    }

    @Test
    fun nonSettingsKeysAlwaysPassThrough() {
        val otherKeys = listOf(
            KeyEvent.KEYCODE_HOME,
            KeyEvent.KEYCODE_BACK,
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_MENU,
        )
        for (code in otherKeys) {
            assertEquals(
                RemoteKeyDecision.PASS_THROUGH,
                RemoteKeyHookPolicy.evaluateKeyEvent(code, KeyEvent.ACTION_DOWN, 0),
            )
            assertEquals(
                RemoteKeyDecision.PASS_THROUGH,
                RemoteKeyHookPolicy.evaluateKeyEvent(code, KeyEvent.ACTION_UP, 0),
            )
        }
    }

    @Test
    fun launchWithFallbackShortCircuitsOnPrimarySuccessAndFallsBackOnFailure() {
        var fallbackCalled = false
        assertTrue(
            RemoteKeyHookPolicy.launchWithFallback(
                tryPrimary = { true },
                tryFallback = {
                    fallbackCalled = true
                    true
                },
            ),
        )
        assertFalse(fallbackCalled)

        assertTrue(
            RemoteKeyHookPolicy.launchWithFallback(
                tryPrimary = { false },
                tryFallback = {
                    fallbackCalled = true
                    true
                },
            ),
        )
        assertTrue(fallbackCalled)

        assertFalse(
            RemoteKeyHookPolicy.launchWithFallback(
                tryPrimary = { false },
                tryFallback = { false },
            ),
        )
    }

    @Test
    fun calibrationTargetsMatchLumioArc7SdmcComponents() {
        assertEquals("com.sdmc.kt", ProjectorCalibration.autoFocusTarget.packageName)
        assertEquals(
            "com.sdmc.kt.activity.AutoFocusActivity",
            ProjectorCalibration.autoFocusTarget.className,
        )
        assertEquals("com.sdmc.kt", ProjectorCalibration.autoKeystoneTarget.packageName)
        assertEquals(
            "com.sdmc.kt.activity.AutoKeystoneActivity",
            ProjectorCalibration.autoKeystoneTarget.className,
        )
        assertEquals("com.android.tv.settings", RemoteKeyHookPolicy.TV_SETTINGS_PACKAGE)
        assertEquals(
            "com.android.tv.settings.MainSettings",
            RemoteKeyHookPolicy.TV_SETTINGS_MAIN_ACTIVITY,
        )
    }
}
