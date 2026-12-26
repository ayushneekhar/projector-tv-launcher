package com.neekhar.projectortvlauncher.data.apps

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.neekhar.projectortvlauncher.data.system.ActivityTarget
import com.neekhar.projectortvlauncher.data.system.ProjectorCalibration
import com.neekhar.projectortvlauncher.service.RemoteKeyHookPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext

/**
 * Discovers all Android TV (`LEANBACK_LAUNCHER`) and sideloaded (`LAUNCHER`) apps off the UI thread,
 * watches package install/uninstall broadcasts reactively, and provides clean launch & management intents.
 */
class AppRepository(
    context: Context,
    private val artworkStore: AppArtworkStore,
) {
    private val appContext = context.applicationContext
    private val pm: PackageManager = appContext.packageManager
    private val selfPackage = appContext.packageName

    suspend fun loadInstalledApps(): List<InstalledApp> = withContext(Dispatchers.IO) {
        val leanbackIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
        }
        val standardIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }

        val leanbackActivities = queryActivitiesSafe(leanbackIntent)
        val standardActivities = queryActivitiesSafe(standardIntent)
        val installedPackages = getInstalledPackagesSafe()

        val discovered = LinkedHashMap<String, InstalledApp>()

        for (ri in leanbackActivities) {
            val app = resolveInfoToInstalledApp(ri, isLeanback = true, installedPackages = installedPackages) ?: continue
            discovered[app.packageName] = app
        }
        for (ri in standardActivities) {
            val pkg = ri.activityInfo?.packageName ?: continue
            if (pkg in discovered) continue
            val app = resolveInfoToInstalledApp(ri, isLeanback = false, installedPackages = installedPackages) ?: continue
            discovered[pkg] = app
        }

        discovered.values.sortedWith(
            compareBy<InstalledApp>(
                { if (it.isLeanback) 0 else 1 },
                { it.label.lowercase() },
            ),
        )
    }

    /**
     * Emits whenever an app is installed, updated, removed, or enabled/disabled on the projector.
     */
    fun observePackageChanges(): Flow<Unit> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                trySend(Unit)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(
            appContext,
            receiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED,
        )
        awaitClose {
            runCatching { appContext.unregisterReceiver(receiver) }
        }
    }

    suspend fun launchApp(app: InstalledApp, extras: Map<String, Any>? = null): Boolean {
        // Discovery already resolved the exported launcher component. Avoid Binder lookups
        // on the OK key path, retaining a fallback if the app changed since discovery.
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(if (app.isLeanback) Intent.CATEGORY_LEANBACK_LAUNCHER else Intent.CATEGORY_LAUNCHER)
            component = ComponentName(app.packageName, app.activityName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        }
        return start(intent, extras) || launchPackage(app.packageName, extras)
    }

    suspend fun launchPackage(
        packageName: String,
        extras: Map<String, Any>? = null,
    ): Boolean {
        val intent = withContext(Dispatchers.IO) {
            buildLaunchIntent(packageName)
        } ?: return false
        return start(intent, extras)
    }

    private fun start(intent: Intent, extras: Map<String, Any>?): Boolean {
        extras?.forEach { (k, v) ->
            when (v) {
                is String -> intent.putExtra(k, v)
                is Long -> intent.putExtra(k, v)
                is Int -> intent.putExtra(k, v)
                is Boolean -> intent.putExtra(k, v)
            }
        }
        return runCatching {
            appContext.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openAppInfo(packageName: String): Boolean {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            appContext.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun requestUninstall(packageName: String): Boolean {
        val intent = Intent(Intent.ACTION_DELETE).apply {
            data = Uri.fromParts("package", packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            appContext.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun launchProjectorCalibration(
        target: ActivityTarget,
        fallback: ActivityTarget? = null,
    ): Boolean = RemoteKeyHookPolicy.launchWithFallback(
        tryPrimary = {
            runCatching {
                appContext.startActivity(ProjectorCalibration.buildLaunchIntent(target))
                true
            }.getOrDefault(false)
        },
        tryFallback = {
            if (fallback == null) {
                false
            } else {
                runCatching {
                    appContext.startActivity(ProjectorCalibration.buildLaunchIntent(fallback))
                    true
                }.getOrDefault(false)
            }
        },
    )

    fun openSystemSettings(action: String): Boolean {
        val intent = Intent(action).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            appContext.startActivity(intent)
            true
        }.getOrElse {
            runCatching {
                appContext.startActivity(
                    Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
                true
            }.getOrElse {
                runCatching {
                    appContext.startActivity(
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
            }
        }
    }

    suspend fun clearTileCache() {
        artworkStore.clearCache()
    }

    private fun buildLaunchIntent(packageName: String): Intent? {
        pm.getLeanbackLaunchIntentForPackage(packageName)?.let { leanback ->
            return leanback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        }
        pm.getLaunchIntentForPackage(packageName)?.let { standard ->
            return standard.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun queryActivitiesSafe(intent: Intent): List<ResolveInfo> = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            pm.queryIntentActivities(intent, 0)
        }
    }.getOrDefault(emptyList())

    @Suppress("DEPRECATION")
    private fun getInstalledPackagesSafe(): Map<String, PackageInfo> = runCatching {
        val packages = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(0L))
        } else {
            pm.getInstalledPackages(0)
        }
        packages.associateBy { it.packageName }
    }.getOrDefault(emptyMap())

    @Suppress("DEPRECATION")
    private fun resolveInfoToInstalledApp(
        ri: ResolveInfo,
        isLeanback: Boolean,
        installedPackages: Map<String, PackageInfo>,
    ): InstalledApp? {
        val ai = ri.activityInfo ?: return null
        val pkg = ai.packageName?.takeIf { it.isNotBlank() } ?: return null
        if (pkg == selfPackage) return null
        if (!ai.exported && ai.applicationInfo?.uid != android.os.Process.myUid()) return null

        val appInfo = ai.applicationInfo
        val label = runCatching { ri.loadLabel(pm)?.toString()?.trim() }.getOrNull()
            ?.takeIf { it.isNotEmpty() }
            ?: runCatching { appInfo?.let { pm.getApplicationLabel(it).toString().trim() } }.getOrNull()
            ?.takeIf { it.isNotEmpty() }
            ?: pkg.substringAfterLast('.')

        val pkgInfo = installedPackages[pkg]

        val versionCode = pkgInfo?.let {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) it.longVersionCode else it.versionCode.toLong()
        } ?: 0L
        val lastUpdateTime = pkgInfo?.lastUpdateTime ?: 0L

        val hasBanner = ai.banner != 0 || (appInfo?.banner ?: 0) != 0
        val isSystem = appInfo != null &&
            ((appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0) &&
            ((appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0)

        return InstalledApp(
            packageName = pkg,
            activityName = ai.name.orEmpty(),
            label = label,
            isLeanback = isLeanback,
            hasBanner = hasBanner,
            isSystemApp = isSystem,
            versionCode = versionCode,
            lastUpdateTime = lastUpdateTime,
            categoryLabel = inferCategoryLabel(pkg, appInfo),
        )
    }

    private fun inferCategoryLabel(pkg: String, appInfo: ApplicationInfo?): String {
        val lower = pkg.lowercase()
        return when {
            lower.contains("jellyfin") || lower.contains("plex") || lower.contains("kodi") ||
                lower.contains("vlc") || lower.contains("nuvio") -> "Cinema"
            lower.contains("youtube") || lower.contains("smarttube") || lower.contains("twitch") ||
                lower.contains("netflix") || lower.contains("hotstar") || lower.contains("prime") ||
                lower.contains("amazonvideo") || lower.contains("crunchyroll") ||
                lower.contains("formulaone") || lower.contains("appletv") -> "Streaming"
            lower.contains("spotify") || lower.contains("music") || lower.contains("tidal") -> "Audio"
            lower.contains("sparkle") || lower.contains("tivimate") || lower.contains("iptv") -> "Live TV"
            appInfo != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> when (appInfo.category) {
                ApplicationInfo.CATEGORY_VIDEO -> "Video"
                ApplicationInfo.CATEGORY_AUDIO -> "Audio"
                ApplicationInfo.CATEGORY_GAME -> "Games"
                ApplicationInfo.CATEGORY_NEWS -> "News"
                ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Utility"
                else -> "App"
            }
            else -> "App"
        }
    }
}
