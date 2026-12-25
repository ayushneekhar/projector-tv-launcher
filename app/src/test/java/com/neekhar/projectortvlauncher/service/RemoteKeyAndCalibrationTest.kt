package com.neekhar.projectortvlauncher.service

import android.media.AudioManager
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
            KeyEvent.KEYCODE_VOLUME_DOWN,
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
    fun volumeHoldRepeatStartsOnInitialDownAndStopsOnUpOrCancel() {
        assertEquals(
            VolumeKeyRepeatAction.StartRepeat(
                keyCode = KeyEvent.KEYCODE_VOLUME_DOWN,
                direction = AudioManager.ADJUST_LOWER,
            ),
            VolumeKeyRepeatPolicy.evaluate(
                keyCode = KeyEvent.KEYCODE_VOLUME_DOWN,
                action = KeyEvent.ACTION_DOWN,
                repeatCount = 0,
            ),
        )
        assertEquals(
            VolumeKeyRepeatAction.StartRepeat(
                keyCode = KeyEvent.KEYCODE_VOLUME_UP,
                direction = AudioManager.ADJUST_RAISE,
            ),
            VolumeKeyRepeatPolicy.evaluate(
                keyCode = KeyEvent.KEYCODE_VOLUME_UP,
                action = KeyEvent.ACTION_DOWN,
                repeatCount = 0,
            ),
        )
        assertEquals(
            VolumeKeyRepeatAction.StopRepeat,
            VolumeKeyRepeatPolicy.evaluate(
                keyCode = KeyEvent.KEYCODE_VOLUME_DOWN,
                action = KeyEvent.ACTION_UP,
                repeatCount = 0,
            ),
        )
        assertEquals(
            VolumeKeyRepeatAction.StopRepeat,
            VolumeKeyRepeatPolicy.evaluate(
                keyCode = KeyEvent.KEYCODE_VOLUME_UP,
                action = KeyEvent.ACTION_DOWN,
                repeatCount = 0,
                flags = KeyEvent.FLAG_CANCELED,
            ),
        )
    }

    @Test
    fun volumeRepeatsAdjustOnceAndConsume() {
        assertEquals(
            VolumeKeyRepeatAction.StopRepeat,
            VolumeKeyRepeatPolicy.evaluate(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.ACTION_DOWN, 3, KeyEvent.FLAG_CANCELED),
        )
        assertEquals(
            VolumeKeyRepeatAction.AdjustAndConsume(AudioManager.ADJUST_LOWER),
            VolumeKeyRepeatPolicy.evaluate(
                keyCode = KeyEvent.KEYCODE_VOLUME_DOWN,
                action = KeyEvent.ACTION_DOWN,
                repeatCount = 1,
            ),
        )
        assertEquals(
            VolumeKeyRepeatAction.AdjustAndConsume(AudioManager.ADJUST_RAISE),
            VolumeKeyRepeatPolicy.evaluate(
                keyCode = KeyEvent.KEYCODE_VOLUME_UP,
                action = KeyEvent.ACTION_DOWN,
                repeatCount = 2,
            ),
        )
    }

    @Test
    fun nonVolumeKeysAndMuteAreNoOpForVolumeRepeatPolicy() {
        val ignored = listOf(
            KeyEvent.KEYCODE_VOLUME_MUTE,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_SETTINGS,
            KeyEvent.KEYCODE_BACK,
        )
        for (code in ignored) {
            assertEquals(
                VolumeKeyRepeatAction.NoOp,
                VolumeKeyRepeatPolicy.evaluate(code, KeyEvent.ACTION_DOWN, 0),
            )
            assertEquals(
                VolumeKeyRepeatAction.NoOp,
                VolumeKeyRepeatPolicy.evaluate(code, KeyEvent.ACTION_UP, 0),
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
    fun autoKeystoneTargetMatchesLumioProjectorSettingsWithTvSettingsFallback() {
        assertEquals("com.android.tv.settings", ProjectorCalibration.autoKeystoneTarget.packageName)
        assertEquals(
            "com.sdmc.projector.MainActivity",
            ProjectorCalibration.autoKeystoneTarget.className,
        )
        assertEquals(
            "com.android.tv.settings",
            ProjectorCalibration.autoKeystoneFallbackTarget.packageName,
        )
        assertEquals(
            "com.android.tv.settings.MainSettings",
            ProjectorCalibration.autoKeystoneFallbackTarget.className,
        )
        assertEquals("com.android.tv.settings", RemoteKeyHookPolicy.TV_SETTINGS_PACKAGE)
        assertEquals(
            "com.android.tv.settings.MainSettings",
            RemoteKeyHookPolicy.TV_SETTINGS_MAIN_ACTIVITY,
        )
    }
}
