package com.neekhar.projectortvlauncher

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.neekhar.projectortvlauncher.core.theme.ArcLauncherTheme
import com.neekhar.projectortvlauncher.core.ui.IdleStage
import com.neekhar.projectortvlauncher.ui.LauncherRoot

class MainActivity : ComponentActivity() {
    private var swallowedWakeKeyCode: Int? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        applyImmersiveWindow()

        val container = (application as ArcLauncherApp).container
        setContent {
            ArcLauncherTheme {
                LauncherRoot(container = container)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val container = (application as ArcLauncherApp).container
        container.notifyHomeIntentReceived()
    }

    override fun onResume() {
        super.onResume()
        applyImmersiveWindow()
        val container = (application as ArcLauncherApp).container
        container.idleTracker.recordUserActivity()
        container.systemStatus.refreshNow()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val tracker = (application as ArcLauncherApp).container.idleTracker
        val isVolumeKey = event.keyCode == KeyEvent.KEYCODE_VOLUME_UP ||
            event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN ||
            event.keyCode == KeyEvent.KEYCODE_VOLUME_MUTE
        if (isVolumeKey) {
            tracker.recordUserActivity()
            return super.dispatchKeyEvent(event)
        }
        if (event.action == KeyEvent.ACTION_DOWN && tracker.stage.value != IdleStage.ACTIVE) {
            swallowedWakeKeyCode = event.keyCode
            tracker.recordUserActivity()
            return true
        }
        if (swallowedWakeKeyCode == event.keyCode && event.repeatCount > 0 &&
            event.action == KeyEvent.ACTION_DOWN
        ) return true
        if (event.action == KeyEvent.ACTION_UP && swallowedWakeKeyCode == event.keyCode) {
            swallowedWakeKeyCode = null
            return true
        }
        if (event.action == KeyEvent.ACTION_DOWN) {
            swallowedWakeKeyCode = null
        }
        tracker.recordUserActivity()
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val tracker = (application as ArcLauncherApp).container.idleTracker
        if (ev.action == MotionEvent.ACTION_DOWN && tracker.stage.value != IdleStage.ACTIVE) {
            tracker.recordUserActivity()
            return true
        }
        tracker.recordUserActivity()
        return super.dispatchTouchEvent(ev)
    }

    private fun applyImmersiveWindow() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}
