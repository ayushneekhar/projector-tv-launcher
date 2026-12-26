package com.neekhar.projectortvlauncher

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.neekhar.projectortvlauncher.core.storage.LauncherPreferences
import com.neekhar.projectortvlauncher.core.ui.IdleTracker
import com.neekhar.projectortvlauncher.core.update.ApkUpdater
import com.neekhar.projectortvlauncher.data.apps.AppArtworkStore
import com.neekhar.projectortvlauncher.data.apps.AppHeroBackdropFetcher
import com.neekhar.projectortvlauncher.data.apps.AppHeroBackdropKeyer
import com.neekhar.projectortvlauncher.data.apps.AppIconFetcherFactory
import com.neekhar.projectortvlauncher.data.apps.AppIconKeyer
import com.neekhar.projectortvlauncher.data.apps.AppRepository
import com.neekhar.projectortvlauncher.data.apps.AppTileFetcher
import com.neekhar.projectortvlauncher.data.apps.AppTileKeyer
import com.neekhar.projectortvlauncher.data.jellyfin.JellyfinTopShelfClient
import com.neekhar.projectortvlauncher.data.system.SystemStatusMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import java.util.concurrent.TimeUnit

class LauncherContainer(application: Application) {
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    val mediaHeroes by lazy { com.neekhar.projectortvlauncher.data.hero.MediaSessionHeroRepository(application, appScope) }
    val artworkClient by lazy {
        okHttpClient.newBuilder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .callTimeout(10, TimeUnit.SECONDS)
            .build()
    }
    val f1 by lazy { com.neekhar.projectortvlauncher.data.hero.F1ScheduleRepository(application, okHttpClient) }
    val preferences: LauncherPreferences = LauncherPreferences(application)
    val artworkStore: AppArtworkStore = AppArtworkStore(application)
    val appRepository: AppRepository = AppRepository(application, artworkStore)
    val jellyfinClient: JellyfinTopShelfClient by lazy { JellyfinTopShelfClient(okHttpClient) }
    val systemStatus: SystemStatusMonitor = SystemStatusMonitor(application, appScope)
    val apkUpdater: ApkUpdater by lazy { ApkUpdater(application, okHttpClient) }
    val idleTracker: IdleTracker = IdleTracker()

    private val _homeResetSignals = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val homeResetSignals: SharedFlow<Unit> = _homeResetSignals.asSharedFlow()

    fun notifyHomeIntentReceived() {
        idleTracker.recordUserActivity()
        _homeResetSignals.tryEmit(Unit)
    }
}

class ArcLauncherApp : Application(), SingletonImageLoader.Factory {
    lateinit var container: LauncherContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = LauncherContainer(this)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return ImageLoader.Builder(context)
            .components {
                add(AppIconKeyer())
                add(AppIconFetcherFactory(container.artworkStore))
                add(AppTileKeyer())
                add(AppTileFetcher.Factory(container.artworkStore))
                add(AppHeroBackdropKeyer())
                add(AppHeroBackdropFetcher.Factory(container.artworkStore))
                add(OkHttpNetworkFetcherFactory(callFactory = { container.artworkClient }))
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.12)
                    .strongReferencesEnabled(true)
                    .weakReferencesEnabled(true)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("coil_cache").toOkioPath())
                    .maxSizeBytes(48L * 1024L * 1024L)
                    .build()
            }
            .build()
    }
}
