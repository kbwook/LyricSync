package com.lyricsync.player.data

import android.content.Context
import com.lyricsync.player.BuildConfig

/**
 * 앱 전역 라이브러리 및 가사 동작 옵션을 영속 저장하는 설정 저장소.
 */
class LibraryPreferences(context: Context) {

    private val prefs = context.getSharedPreferences("lyricsync_library_prefs", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_EXCLUDED_FOLDERS = "excluded_folders"
        private const val KEY_AUTO_EXCLUDE_RECORDINGS = "auto_exclude_recordings"
        private const val KEY_AUTO_EMBED_LYRICS = "auto_embed_lyrics"
        private const val KEY_FLAT_FOLDER_VIEW = "flat_folder_view"
        private const val KEY_APP_THEME = "app_theme_mode"
        private const val KEY_PLAYER_DISPLAY_MODE = "player_display_mode"
        private const val KEY_AUTO_SWITCH_PROFILE = "auto_switch_output_profile"
        private const val KEY_AUTO_FETCH_METADATA_ART = "auto_fetch_metadata_art"
        private const val KEY_KEEP_SCREEN_ON = "keep_screen_on_while_playing"
        private const val KEY_ANDROID_AUTO_LYRICS = "android_auto_lyrics"
        private const val KEY_HIDE_SYSTEM_NAV_BAR = "hide_system_nav_bar"
        private const val KEY_HAS_INITIALIZED_LOCAL = "has_initialized_local_prefs"
        private const val KEY_CUSTOM_GEMINI_API_KEY = "custom_gemini_api_key"
        private const val KEY_LYRICS_AUTO_DISABLED_IDS = "lyrics_auto_fetch_disabled_ids"
        private const val KEY_METADATA_AUTO_DISABLED_IDS = "metadata_auto_enrich_disabled_ids"
    }

    init {
        // 신규 설치 또는 재설치 후 첫 실행 시 외부 설정 파일(Documents/LyricSync/lyricsync_settings.json)이 있으면 자동 복원
        if (!prefs.getBoolean(KEY_HAS_INITIALIZED_LOCAL, false)) {
            val external = SettingsBackupManager.loadExternalSnapshot()
            if (external != null) {
                applySnapshot(external, syncBackToExternal = false)
            }
        }
    }

    /**
     * '모든 파일 접근 권한'을 새로 허용한 직후 외부 설정 파일이 존재하고 아직 로컬 수정이 없으면 복원하고,
     * 그렇지 않으면 현재 설정을 외부 파일에 기록합니다.
     */
    fun syncOrRestoreOnStorageAccessGranted(): Boolean {
        val initialized = prefs.getBoolean(KEY_HAS_INITIALIZED_LOCAL, false)
        if (!initialized) {
            val external = SettingsBackupManager.loadExternalSnapshot()
            if (external != null) {
                applySnapshot(external, syncBackToExternal = false)
                return true
            }
        }
        syncToExternalFile()
        return false
    }

    fun toSnapshot(): SettingsSnapshot {
        return SettingsSnapshot(
            updatedAtEpochMs = System.currentTimeMillis(),
            appThemeMode = getAppThemeName(),
            playerDisplayMode = getPlayerDisplayModeName(),
            keepScreenOnWhilePlaying = isKeepScreenOnWhilePlaying(),
            hideSystemNavBar = isHideSystemNavBar(),
            flatFolderView = isFlatFolderView(),
            autoExcludeRecordings = isAutoExcludeRecordings(),
            excludedFolders = getExcludedFolders().sorted(),
            autoEmbedLyrics = isAutoEmbedLyrics(),
            autoFetchMetadataAndArt = isAutoFetchMetadataAndArt(),
            autoSwitchOutputProfile = isAutoSwitchOutputProfile(),
            androidAutoLyricsEnabled = isAndroidAutoLyricsEnabled(),
            customGeminiApiKey = getCustomGeminiApiKey(),
            lyricsAutoDisabledIds = (prefs.getStringSet(KEY_LYRICS_AUTO_DISABLED_IDS, emptySet()) ?: emptySet()).sorted(),
            metadataAutoDisabledIds = (prefs.getStringSet(KEY_METADATA_AUTO_DISABLED_IDS, emptySet()) ?: emptySet()).sorted()
        )
    }

    fun applySnapshot(snapshot: SettingsSnapshot, syncBackToExternal: Boolean = true) {
        prefs.edit()
            .putString(KEY_APP_THEME, snapshot.appThemeMode)
            .putString(KEY_PLAYER_DISPLAY_MODE, snapshot.playerDisplayMode)
            .putBoolean(KEY_KEEP_SCREEN_ON, snapshot.keepScreenOnWhilePlaying)
            .putBoolean(KEY_HIDE_SYSTEM_NAV_BAR, snapshot.hideSystemNavBar)
            .putBoolean(KEY_FLAT_FOLDER_VIEW, snapshot.flatFolderView)
            .putBoolean(KEY_AUTO_EXCLUDE_RECORDINGS, snapshot.autoExcludeRecordings)
            .putStringSet(KEY_EXCLUDED_FOLDERS, snapshot.excludedFolders.toSet())
            .putBoolean(KEY_AUTO_EMBED_LYRICS, snapshot.autoEmbedLyrics)
            .putBoolean(KEY_AUTO_FETCH_METADATA_ART, snapshot.autoFetchMetadataAndArt)
            .putBoolean(KEY_AUTO_SWITCH_PROFILE, snapshot.autoSwitchOutputProfile)
            .putBoolean(KEY_ANDROID_AUTO_LYRICS, snapshot.androidAutoLyricsEnabled)
            .putString(KEY_CUSTOM_GEMINI_API_KEY, snapshot.customGeminiApiKey)
            .putStringSet(KEY_LYRICS_AUTO_DISABLED_IDS, snapshot.lyricsAutoDisabledIds.toSet())
            .putStringSet(KEY_METADATA_AUTO_DISABLED_IDS, snapshot.metadataAutoDisabledIds.toSet())
            .putBoolean(KEY_HAS_INITIALIZED_LOCAL, true)
            .apply()
        if (syncBackToExternal) {
            syncToExternalFile()
        }
    }

    fun syncToExternalFile(): Boolean {
        return SettingsBackupManager.saveExternalSnapshot(toSnapshot())
    }

    private fun markModifiedAndSync() {
        prefs.edit().putBoolean(KEY_HAS_INITIALIZED_LOCAL, true).apply()
        syncToExternalFile()
    }

    fun getExcludedFolders(): Set<String> {
        return prefs.getStringSet(KEY_EXCLUDED_FOLDERS, emptySet())?.toSet() ?: emptySet()
    }

    fun addExcludedFolder(folderPath: String) {
        val updated = getExcludedFolders().toMutableSet().apply { add(folderPath) }
        prefs.edit().putStringSet(KEY_EXCLUDED_FOLDERS, updated).apply()
        markModifiedAndSync()
    }

    fun removeExcludedFolder(folderPath: String) {
        val updated = getExcludedFolders().toMutableSet().apply { remove(folderPath) }
        prefs.edit().putStringSet(KEY_EXCLUDED_FOLDERS, updated).apply()
        markModifiedAndSync()
    }

    fun isAutoExcludeRecordings(): Boolean {
        return prefs.getBoolean(KEY_AUTO_EXCLUDE_RECORDINGS, true)
    }

    fun setAutoExcludeRecordings(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_EXCLUDE_RECORDINGS, enabled).apply()
        markModifiedAndSync()
    }

    /** 가사를 찾았을 때 오디오 파일 태그로 자동 임베딩할지 여부 (기본값: true) */
    fun isAutoEmbedLyrics(): Boolean {
        return prefs.getBoolean(KEY_AUTO_EMBED_LYRICS, true)
    }

    fun setAutoEmbedLyrics(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_EMBED_LYRICS, enabled).apply()
        markModifiedAndSync()
    }

    /** 폴더 탭을 전체 폴더 풀어서 보기(평면)로 표시할지 여부 (기본값: false = 계층형 트리) */
    fun isFlatFolderView(): Boolean {
        return prefs.getBoolean(KEY_FLAT_FOLDER_VIEW, false)
    }

    fun setFlatFolderView(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_FLAT_FOLDER_VIEW, enabled).apply()
        markModifiedAndSync()
    }

    fun getAppThemeName(): String {
        return prefs.getString(KEY_APP_THEME, "OBSIDIAN_PRO") ?: "OBSIDIAN_PRO"
    }

    fun setAppThemeName(name: String) {
        prefs.edit().putString(KEY_APP_THEME, name).apply()
        markModifiedAndSync()
    }

    fun getPlayerDisplayModeName(): String {
        return prefs.getString(KEY_PLAYER_DISPLAY_MODE, "MIXED") ?: "MIXED"
    }

    fun setPlayerDisplayModeName(name: String) {
        prefs.edit().putString(KEY_PLAYER_DISPLAY_MODE, name).apply()
        markModifiedAndSync()
    }

    fun isAutoSwitchOutputProfile(): Boolean {
        return prefs.getBoolean(KEY_AUTO_SWITCH_PROFILE, true)
    }

    fun setAutoSwitchOutputProfile(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SWITCH_PROFILE, enabled).apply()
        markModifiedAndSync()
    }

    /** 곡 재생 시 누락된 태그 및 앨범 자켓을 자동으로 검색해 채울지 여부 (기본값: true) */
    fun isAutoFetchMetadataAndArt(): Boolean {
        return prefs.getBoolean(KEY_AUTO_FETCH_METADATA_ART, true)
    }

    fun setAutoFetchMetadataAndArt(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_FETCH_METADATA_ART, enabled).apply()
        markModifiedAndSync()
    }

    /** 음악 재생 중 화면 계속 켜기 (기본값: true; false면 시스템 화면 꺼짐 설정 따름) */
    fun isKeepScreenOnWhilePlaying(): Boolean {
        return prefs.getBoolean(KEY_KEEP_SCREEN_ON, true)
    }

    fun setKeepScreenOnWhilePlaying(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_KEEP_SCREEN_ON, enabled).apply()
        markModifiedAndSync()
    }

    /** Android Auto 차량 화면에 현재 싱크 가사 1줄 표시 여부 (기본값: true) */
    fun isAndroidAutoLyricsEnabled(): Boolean {
        return prefs.getBoolean(KEY_ANDROID_AUTO_LYRICS, true)
    }

    fun setAndroidAutoLyricsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ANDROID_AUTO_LYRICS, enabled).apply()
        markModifiedAndSync()
    }

    /** 앱 실행 시 하단 시스템 내비게이션 바 숨김 여부 (기본값: true) */
    fun isHideSystemNavBar(): Boolean {
        return prefs.getBoolean(KEY_HIDE_SYSTEM_NAV_BAR, true)
    }

    fun setHideSystemNavBar(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HIDE_SYSTEM_NAV_BAR, enabled).apply()
        markModifiedAndSync()
    }

    /** 사용자가 직접 지정한 Gemini API 키 (비어 있으면 빌드 시 주입된 기본 키 사용) */
    fun getCustomGeminiApiKey(): String {
        return prefs.getString(KEY_CUSTOM_GEMINI_API_KEY, "")?.trim().orEmpty()
    }

    fun setCustomGeminiApiKey(apiKey: String) {
        prefs.edit().putString(KEY_CUSTOM_GEMINI_API_KEY, apiKey.trim()).apply()
        markModifiedAndSync()
    }

    fun hasCustomGeminiApiKey(): Boolean = getCustomGeminiApiKey().isNotBlank()

    fun getDefaultGeminiApiKey(): String = BuildConfig.DEFAULT_GEMINI_API_KEY.trim()

    fun getEffectiveGeminiApiKey(): String {
        return getCustomGeminiApiKey().ifBlank { getDefaultGeminiApiKey() }
    }

    /** 가사를 삭제/초기화한 곡은 재재생 시 자동으로 다시 검색·임베딩하지 않도록 영구 제외 */
    fun isLyricsAutoFetchDisabled(trackId: Long): Boolean {
        val set = prefs.getStringSet(KEY_LYRICS_AUTO_DISABLED_IDS, emptySet()) ?: emptySet()
        return trackId.toString() in set
    }

    fun disableLyricsAutoFetch(trackId: Long) {
        val updated = (prefs.getStringSet(KEY_LYRICS_AUTO_DISABLED_IDS, emptySet()) ?: emptySet()).toMutableSet()
        updated.add(trackId.toString())
        prefs.edit().putStringSet(KEY_LYRICS_AUTO_DISABLED_IDS, updated).apply()
        markModifiedAndSync()
    }

    fun enableLyricsAutoFetch(trackId: Long) {
        val updated = (prefs.getStringSet(KEY_LYRICS_AUTO_DISABLED_IDS, emptySet()) ?: emptySet()).toMutableSet()
        if (updated.remove(trackId.toString())) {
            prefs.edit().putStringSet(KEY_LYRICS_AUTO_DISABLED_IDS, updated).apply()
            markModifiedAndSync()
        }
    }

    /** 태그를 수동 수정/초기화한 곡은 재재생 시 자동으로 덮어쓰지 않도록 영구 보호 */
    fun isMetadataAutoEnrichDisabled(trackId: Long): Boolean {
        val set = prefs.getStringSet(KEY_METADATA_AUTO_DISABLED_IDS, emptySet()) ?: emptySet()
        return trackId.toString() in set
    }

    fun disableMetadataAutoEnrich(trackId: Long) {
        val updated = (prefs.getStringSet(KEY_METADATA_AUTO_DISABLED_IDS, emptySet()) ?: emptySet()).toMutableSet()
        updated.add(trackId.toString())
        prefs.edit().putStringSet(KEY_METADATA_AUTO_DISABLED_IDS, updated).apply()
        markModifiedAndSync()
    }

    fun enableMetadataAutoEnrich(trackId: Long) {
        val updated = (prefs.getStringSet(KEY_METADATA_AUTO_DISABLED_IDS, emptySet()) ?: emptySet()).toMutableSet()
        if (updated.remove(trackId.toString())) {
            prefs.edit().putStringSet(KEY_METADATA_AUTO_DISABLED_IDS, updated).apply()
            markModifiedAndSync()
        }
    }
}
