package com.puretone.music

import android.app.Application
import com.puretone.music.audio.AudioRouteMonitor
import com.puretone.music.audio.PureToneUsbDacPreferences
import com.puretone.music.data.db.PureToneDatabase
import com.puretone.music.data.prefs.SettingsRepository
import com.puretone.music.data.repository.LibraryRepository
import com.puretone.music.lyrics.LyricsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.ostrichbat2k.usbdac.UsbAudioManager
import org.ostrichbat2k.usbdac.UsbAudioManagerImpl

class PureToneApp : Application() {
    lateinit var database: PureToneDatabase
        private set
    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var libraryRepository: LibraryRepository
        private set
    lateinit var lyricsRepository: LyricsRepository
        private set
    lateinit var audioRouteMonitor: AudioRouteMonitor
        private set
    lateinit var usbDacPreferences: PureToneUsbDacPreferences
        private set
    lateinit var usbAudioManager: UsbAudioManager
        private set

    override fun onCreate() {
        super.onCreate()
        database = PureToneDatabase.getInstance(this)
        settingsRepository = SettingsRepository(this)
        libraryRepository = LibraryRepository(this, database.playlistDao(), database.trackCacheDao())
        lyricsRepository = LyricsRepository(this, database.lyricsCacheDao())
        audioRouteMonitor = AudioRouteMonitor(this).also { it.start() }

        val initialVolDb = runCatching {
            runBlocking { settingsRepository.settings.first().usbHardwareVolumeDb }
        }.getOrNull()

        usbDacPreferences = PureToneUsbDacPreferences(
            initialVolumeDb = initialVolDb,
            onPersistVolumeDb = { settingsRepository.setUsbVolumeDb(it) },
        )
        usbAudioManager = UsbAudioManagerImpl(this, usbDacPreferences).also { it.start() }
    }
}
