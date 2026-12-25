package com.neekhar.projectortvlauncher.ui.modals

import android.view.KeyEvent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppContextMenuKeyGateTest {

    @Test
    fun swallowsHeldRepeatAndTrailingKeyUpFromOpeningLongPress() {
        val gate = ContextMenuConfirmKeyGate()

        // Repeats from the still-held OK button after modal mount must be swallowed
        assertTrue(
            gate.shouldConsume(
                keyCode = KeyEvent.KEYCODE_DPAD_CENTER,
                isKeyDown = true,
                isKeyUp = false,
                repeatCount = 1,
            ),
        )
        assertTrue(
            gate.shouldConsume(
                keyCode = KeyEvent.KEYCODE_DPAD_CENTER,
                isKeyDown = true,
                isKeyUp = false,
                repeatCount = 4,
            ),
        )
        // Releasing the OK button after the long-press must also be swallowed
        assertTrue(
            gate.shouldConsume(
                keyCode = KeyEvent.KEYCODE_DPAD_CENTER,
                isKeyDown = false,
                isKeyUp = true,
                repeatCount = 0,
            ),
        )
    }

    @Test
    fun allowsFreshConfirmKeyPressAfterModalMount() {
        val gate = ContextMenuConfirmKeyGate()

        // Swallow trailing KeyUp from the opening long-press
        assertTrue(
            gate.shouldConsume(
                keyCode = KeyEvent.KEYCODE_ENTER,
                isKeyDown = false,
                isKeyUp = true,
                repeatCount = 0,
            ),
        )

        // Fresh KeyDown (repeatCount == 0) passes through and arms KeyUp
        assertFalse(
            gate.shouldConsume(
                keyCode = KeyEvent.KEYCODE_DPAD_CENTER,
                isKeyDown = true,
                isKeyUp = false,
                repeatCount = 0,
            ),
        )
        // Any repeat during the fresh press is still swallowed
        assertTrue(
            gate.shouldConsume(
                keyCode = KeyEvent.KEYCODE_DPAD_CENTER,
                isKeyDown = true,
                isKeyUp = false,
                repeatCount = 1,
            ),
        )
        // Matching KeyUp passes through so clickable activates the button once
        assertFalse(
            gate.shouldConsume(
                keyCode = KeyEvent.KEYCODE_DPAD_CENTER,
                isKeyDown = false,
                isKeyUp = true,
                repeatCount = 0,
            ),
        )
        // A stray duplicate KeyUp afterwards is swallowed
        assertTrue(
            gate.shouldConsume(
                keyCode = KeyEvent.KEYCODE_DPAD_CENTER,
                isKeyDown = false,
                isKeyUp = true,
                repeatCount = 0,
            ),
        )
    }

    @Test
    fun gatesAllConfirmKeyCodesAndAllowsNavigationKeys() {
        val confirmKeys = listOf(
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER,
        )
        for (code in confirmKeys) {
            val gate = ContextMenuConfirmKeyGate()
            assertTrue(gate.shouldConsume(code, isKeyDown = true, isKeyUp = false, repeatCount = 2))
            assertTrue(gate.shouldConsume(code, isKeyDown = false, isKeyUp = true, repeatCount = 0))
            assertFalse(gate.shouldConsume(code, isKeyDown = true, isKeyUp = false, repeatCount = 0))
            assertFalse(gate.shouldConsume(code, isKeyDown = false, isKeyUp = true, repeatCount = 0))
        }

        val gate = ContextMenuConfirmKeyGate()
        val nonConfirmKeys = listOf(
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_BACK,
            KeyEvent.KEYCODE_MENU,
        )
        for (code in nonConfirmKeys) {
            assertFalse(gate.shouldConsume(code, isKeyDown = true, isKeyUp = false, repeatCount = 0))
            assertFalse(gate.shouldConsume(code, isKeyDown = true, isKeyUp = false, repeatCount = 3))
            assertFalse(gate.shouldConsume(code, isKeyDown = false, isKeyUp = true, repeatCount = 0))
        }
    }

    @Test
    fun resetClearsArmedState() {
        val gate = ContextMenuConfirmKeyGate()
        assertFalse(
            gate.shouldConsume(
                keyCode = KeyEvent.KEYCODE_DPAD_CENTER,
                isKeyDown = true,
                isKeyUp = false,
                repeatCount = 0,
            ),
        )
        gate.reset()
        assertTrue(
            gate.shouldConsume(
                keyCode = KeyEvent.KEYCODE_DPAD_CENTER,
                isKeyDown = false,
                isKeyUp = true,
                repeatCount = 0,
            ),
        )
    }
}
