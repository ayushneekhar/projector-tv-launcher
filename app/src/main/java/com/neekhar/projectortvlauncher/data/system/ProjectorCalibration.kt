package com.neekhar.projectortvlauncher.data.system

import android.content.ComponentName
import android.content.Intent

data class ActivityTarget(
    val packageName: String,
    val className: String,
)

/**
 * Verified Lumio Arc 7 projector calibration targets (`com.sdmc.kt`).
 * Both activities are publicly exported with ACTION_MAIN / CATEGORY_DEFAULT and no permission gate.
 */
object ProjectorCalibration {
    const val SDMC_PACKAGE = "com.sdmc.kt"
    const val AUTO_FOCUS_ACTIVITY = "com.sdmc.kt.activity.AutoFocusActivity"
    const val AUTO_KEYSTONE_ACTIVITY = "com.sdmc.kt.activity.AutoKeystoneActivity"

    val autoFocusTarget = ActivityTarget(
        packageName = SDMC_PACKAGE,
        className = AUTO_FOCUS_ACTIVITY,
    )

    val autoKeystoneTarget = ActivityTarget(
        packageName = SDMC_PACKAGE,
        className = AUTO_KEYSTONE_ACTIVITY,
    )

    fun buildLaunchIntent(target: ActivityTarget): Intent =
        Intent(Intent.ACTION_MAIN).apply {
            component = ComponentName(target.packageName, target.className)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
}
