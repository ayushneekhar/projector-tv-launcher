package com.neekhar.projectortvlauncher.data.system

import android.content.ComponentName
import android.content.Intent

data class ActivityTarget(
    val packageName: String,
    val className: String,
)

/**
 * Verified Lumio Arc 7 projector calibration entry points inside `com.android.tv.settings`.
 *
 * `com.sdmc.kt.activity.AutoKeystoneActivity` is a dead OEM stub; Lumio's working Auto Keystone
 * (`com.sdmc.projector.keystone.KeystoneSettingsFragment`) is hosted by the exported
 * `com.android.tv.settings/com.sdmc.projector.MainActivity` (`ACTION_MAIN`, `CATEGORY_DEFAULT`,
 * no permission gate). Falls back safely to `com.android.tv.settings/.MainSettings`.
 */
object ProjectorCalibration {
    const val TV_SETTINGS_PACKAGE = "com.android.tv.settings"
    const val PROJECTOR_SETTINGS_ACTIVITY = "com.sdmc.projector.MainActivity"
    const val TV_SETTINGS_FALLBACK_ACTIVITY = "com.android.tv.settings.MainSettings"

    val autoKeystoneTarget = ActivityTarget(
        packageName = TV_SETTINGS_PACKAGE,
        className = PROJECTOR_SETTINGS_ACTIVITY,
    )

    val autoKeystoneFallbackTarget = ActivityTarget(
        packageName = TV_SETTINGS_PACKAGE,
        className = TV_SETTINGS_FALLBACK_ACTIVITY,
    )

    fun buildLaunchIntent(target: ActivityTarget): Intent =
        Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            component = ComponentName(target.packageName, target.className)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
}
