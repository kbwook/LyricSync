package com.lyricsync.player

import android.app.Application
import com.lyricsync.player.audio.SfxProfileManager
import com.lyricsync.player.audio.ShakeDetector
import com.lyricsync.player.data.LibraryPreferences
import com.lyricsync.player.data.MediaLibraryRepository
import com.lyricsync.player.data.db.LyricSyncDatabase
import com.lyricsync.player.data.remote.AppUpdateChecker
import com.lyricsync.player.data.remote.GeminiMetadataClassifier
import com.lyricsync.player.data.remote.LrcLibApiClient
import com.lyricsync.player.data.remote.OnlineMetadataRepository
import com.lyricsync.player.data.tag.AudioTagManager
import com.lyricsync.player.lyrics.LyricsRepository

class LyricSyncApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

class AppContainer(app: Application) {
    val database: LyricSyncDatabase = LyricSyncDatabase.getInstance(app)
    val libraryPreferences: LibraryPreferences = LibraryPreferences(app)
    val mediaLibraryRepository: MediaLibraryRepository = MediaLibraryRepository(app)
    val audioTagManager: AudioTagManager = AudioTagManager(app)
    val lrcLibApiClient: LrcLibApiClient = LrcLibApiClient()
    val geminiClassifier: GeminiMetadataClassifier = GeminiMetadataClassifier()
    val onlineMetadataRepository: OnlineMetadataRepository = OnlineMetadataRepository(
        lrcLibClient = lrcLibApiClient,
        geminiClassifier = geminiClassifier
    )
    val appUpdateChecker: AppUpdateChecker = AppUpdateChecker()
    val lyricsRepository: LyricsRepository = LyricsRepository(
        context = app,
        tagManager = audioTagManager,
        lrcLibClient = lrcLibApiClient,
        cachedLyricsDao = database.cachedLyricsDao(),
        geminiClassifier = geminiClassifier
    )
    val sfxProfileManager: SfxProfileManager = SfxProfileManager(
        context = app,
        sfxProfileDao = database.sfxProfileDao()
    )
    val shakeDetector: ShakeDetector = ShakeDetector(app)
}
