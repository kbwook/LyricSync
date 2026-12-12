package com.lyricsync.player.data

import android.content.Context

/**
 * 제외된 폴더 목록 및 음성녹음 자동 제외 옵션을 영속 저장하는 설정 저장소.
 */
class LibraryPreferences(context: Context) {

    private val prefs = context.getSharedPreferences("lyricsync_library_prefs", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_EXCLUDED_FOLDERS = "excluded_folders"
        private const val KEY_AUTO_EXCLUDE_RECORDINGS = "auto_exclude_recordings"
    }

    fun getExcludedFolders(): Set<String> {
        return prefs.getStringSet(KEY_EXCLUDED_FOLDERS, emptySet())?.toSet() ?: emptySet()
    }

    fun addExcludedFolder(folderPath: String) {
        val updated = getExcludedFolders().toMutableSet().apply { add(folderPath) }
        prefs.edit().putStringSet(KEY_EXCLUDED_FOLDERS, updated).apply()
    }

    fun removeExcludedFolder(folderPath: String) {
        val updated = getExcludedFolders().toMutableSet().apply { remove(folderPath) }
        prefs.edit().putStringSet(KEY_EXCLUDED_FOLDERS, updated).apply()
    }

    fun isAutoExcludeRecordings(): Boolean {
        return prefs.getBoolean(KEY_AUTO_EXCLUDE_RECORDINGS, true)
    }

    fun setAutoExcludeRecordings(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_EXCLUDE_RECORDINGS, enabled).apply()
    }
}
