package com.slotted.app.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore("settings")

data class AppSettings(
    val romRoots: Set<String> = emptySet(),
    val ssUser: String = "",
    val ssPassword: String = "",
    val ssDevId: String = "",
    val ssDevPassword: String = "",
    val tgdbKey: String = "",
    val sgdbKey: String = "",
    val region: String = "us",       // preferred art/title region: us, eu, jp, wor
    val language: String = "en",
    val swapAB: Boolean = false,     // Nintendo-style layout (confirm on the right button)
    val sounds: Boolean = true,
    val music: Boolean = true,
    val musicVolume: Float = 0.25f, // background music stays well under the UI sounds
    val homeLayout: String = "carousel", // carousel | grid
    val showEmptyPlatforms: Boolean = false,
) {
    val hasScreenScraper get() = ssDevId.isNotBlank() && ssDevPassword.isNotBlank()
}

class SettingsStore(private val context: Context) {
    private object K {
        val roots = stringSetPreferencesKey("rom_roots")
        val ssUser = stringPreferencesKey("ss_user")
        val ssPass = stringPreferencesKey("ss_pass")
        val ssDevId = stringPreferencesKey("ss_devid")
        val ssDevPass = stringPreferencesKey("ss_devpass")
        val tgdb = stringPreferencesKey("tgdb_key")
        val sgdb = stringPreferencesKey("sgdb_key")
        val region = stringPreferencesKey("region")
        val language = stringPreferencesKey("language")
        val swapAB = booleanPreferencesKey("swap_ab")
        val sounds = booleanPreferencesKey("sounds")
        val music = booleanPreferencesKey("music")
        val musicVolume = floatPreferencesKey("music_volume")
        val homeLayout = stringPreferencesKey("home_layout")
        val showEmpty = booleanPreferencesKey("show_empty")
    }

    val flow: Flow<AppSettings> = context.dataStore.data.map { p -> p.toSettings() }

    suspend fun current(): AppSettings = flow.first()

    private fun Preferences.toSettings() = AppSettings(
        romRoots = this[K.roots] ?: emptySet(),
        ssUser = this[K.ssUser] ?: "",
        ssPassword = this[K.ssPass] ?: "",
        ssDevId = this[K.ssDevId] ?: "",
        ssDevPassword = this[K.ssDevPass] ?: "",
        tgdbKey = this[K.tgdb] ?: "",
        sgdbKey = this[K.sgdb] ?: "",
        region = this[K.region] ?: "us",
        language = this[K.language] ?: "en",
        swapAB = this[K.swapAB] ?: false,
        sounds = this[K.sounds] ?: true,
        music = this[K.music] ?: true,
        musicVolume = this[K.musicVolume] ?: 0.25f,
        homeLayout = this[K.homeLayout] ?: "carousel",
        showEmptyPlatforms = this[K.showEmpty] ?: false,
    )

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.dataStore.edit { p ->
            val s = transform(p.toSettings())
            p[K.roots] = s.romRoots
            p[K.ssUser] = s.ssUser
            p[K.ssPass] = s.ssPassword
            p[K.ssDevId] = s.ssDevId
            p[K.ssDevPass] = s.ssDevPassword
            p[K.tgdb] = s.tgdbKey
            p[K.sgdb] = s.sgdbKey
            p[K.region] = s.region
            p[K.language] = s.language
            p[K.swapAB] = s.swapAB
            p[K.sounds] = s.sounds
            p[K.music] = s.music
            p[K.musicVolume] = s.musicVolume
            p[K.homeLayout] = s.homeLayout
            p[K.showEmpty] = s.showEmptyPlatforms
        }
    }
}
