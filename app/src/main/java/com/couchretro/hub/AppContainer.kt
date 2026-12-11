package com.couchretro.hub

import android.app.Application
import android.content.Context
import com.couchretro.hub.data.local.LibraryDatabase
import com.couchretro.hub.data.diagnostics.DiagnosticsExporter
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
}

class CouchRetroApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
