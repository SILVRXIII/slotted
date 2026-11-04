package com.slotted.app

import android.app.Application
import android.content.Context
import com.slotted.app.data.LibraryScanner
import com.slotted.app.data.SettingsStore
import com.slotted.app.data.db.AppDatabase
import com.slotted.app.launch.GameLauncher
import com.slotted.app.scrape.ScrapeManager
import com.slotted.app.ui.common.Music
import com.slotted.app.ui.common.Sounds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class SlottedApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

/** Manual dependency wiring - small enough that a DI framework isn't worth it. */
class AppContainer(context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val db = AppDatabase.create(context)
    val settings = SettingsStore(context)
    val scanner = LibraryScanner(db.games())
    val scraper = ScrapeManager(context, db.games(), settings, scope)
    val launcher = GameLauncher(context)
    val sounds = Sounds(context)
    val music = Music(context)
}

val Context.container: AppContainer get() = (applicationContext as SlottedApp).container
