package com.couchretro.hub

import android.app.Application
import android.content.Context
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.couchretro.hub.data.apps.InstalledAppCatalog
import com.couchretro.hub.data.backup.LibraryBackupStore
import com.couchretro.hub.data.local.LibraryDatabase
import com.couchretro.hub.data.diagnostics.DiagnosticsExporter
import com.couchretro.hub.data.preferences.AppearancePreferences
import com.couchretro.hub.data.repository.LibraryRepository
import com.couchretro.hub.emulator.EmulatorLauncher
import com.couchretro.hub.emulator.EmulatorPreferences

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: LibraryDatabase by lazy { LibraryDatabase.create(appContext) }

    val libraryRepository: LibraryRepository by lazy {
        LibraryRepository(
            context = appContext,
            database = database,
        )
    }

    val emulatorPreferences: EmulatorPreferences by lazy { EmulatorPreferences(appContext) }

    val emulatorLauncher: EmulatorLauncher by lazy {
        EmulatorLauncher(appContext, preferences = emulatorPreferences)
    }

    val diagnosticsExporter: DiagnosticsExporter by lazy {
        DiagnosticsExporter(appContext)
    }

    val installedAppCatalog: InstalledAppCatalog by lazy {
        InstalledAppCatalog(appContext)
    }

    val backupStore: LibraryBackupStore by lazy {
        LibraryBackupStore(appContext)
    }

    val appearancePreferences: AppearancePreferences by lazy {
        AppearancePreferences(appContext)
    }
}

class CouchRetroApplication : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    /** Disk-backed artwork cache so shelves stay fast after the first scan. */
    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .crossfade(true)
        .memoryCache {
            MemoryCache.Builder(this)
                .maxSizePercent(0.15)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(cacheDir.resolve("artwork-cache"))
                .maxSizeBytes(64L * 1024 * 1024)
                .build()
        }
        .build()
}
