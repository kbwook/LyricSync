package com.lyricsync.player.data

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import com.google.gson.GsonBuilder
import java.io.File

data class SettingsSnapshot(
    val schemaVersion: Int = 1,
    val updatedAtEpochMs: Long = System.currentTimeMillis(),
    val appThemeMode: String = "OBSIDIAN_PRO",
    val playerDisplayMode: String = "MIXED",
    val keepScreenOnWhilePlaying: Boolean = true,
    val hideSystemNavBar: Boolean = true,
    val flatFolderView: Boolean = false,
    val autoExcludeRecordings: Boolean = true,
    val excludedFolders: List<String> = emptyList(),
    val autoEmbedLyrics: Boolean = true,
    val autoFetchMetadataAndArt: Boolean = true,
    val autoSwitchOutputProfile: Boolean = true,
    val androidAutoLyricsEnabled: Boolean = true,
    val customGeminiApiKey: String = "",
    val lyricsAutoDisabledIds: List<String> = emptyList(),
    val metadataAutoDisabledIds: List<String> = emptyList()
)

/**
 * 앱 설정을 공용 외부 저장소(Documents/LyricSync/lyricsync_settings.json)에 자동 동기화하여
 * 앱 업데이트나 재설치 시에도 이전 설정을 그대로 복원할 수 있게 해주는 매니저.
 */
object SettingsBackupManager {

    const val DISPLAY_PATH = "Documents/LyricSync/lyricsync_settings.json"
    private const val DIR_NAME = "LyricSync"
    private const val FILE_NAME = "lyricsync_settings.json"

    private val gson = GsonBuilder().setPrettyPrinting().create()

    fun getExternalSettingsFile(): File {
        val docs = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
        return File(File(docs, DIR_NAME), FILE_NAME)
    }

    fun hasExternalSettingsFile(): Boolean {
        return runCatching {
            val f = getExternalSettingsFile()
            f.exists() && f.length() > 0L
        }.getOrDefault(false)
    }

    private fun canDirectWriteExternal(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true
        }
    }

    fun saveExternalSnapshot(snapshot: SettingsSnapshot): Boolean {
        if (!canDirectWriteExternal()) return false
        return runCatching {
            val file = getExternalSettingsFile()
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, "$FILE_NAME.tmp")
            tmp.writeText(gson.toJson(snapshot), Charsets.UTF_8)
            if (file.exists()) file.delete()
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
            true
        }.getOrDefault(false)
    }

    fun loadExternalSnapshot(): SettingsSnapshot? {
        return runCatching {
            val file = getExternalSettingsFile()
            if (!file.exists() || !file.canRead()) return null
            val raw = file.readText(Charsets.UTF_8)
            if (raw.isBlank()) return null
            gson.fromJson(raw, SettingsSnapshot::class.java)
        }.getOrNull()
    }

    fun deleteExternalSettingsFile(): Boolean {
        return runCatching {
            val file = getExternalSettingsFile()
            if (file.exists()) file.delete() else true
        }.getOrDefault(false)
    }

    fun exportToUri(context: Context, uri: Uri, snapshot: SettingsSnapshot): Boolean {
        return runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(gson.toJson(snapshot).toByteArray(Charsets.UTF_8))
            } ?: return false
            true
        }.getOrDefault(false)
    }

    fun importFromUri(context: Context, uri: Uri): SettingsSnapshot? {
        return runCatching {
            val text = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                it.readText()
            } ?: return null
            if (text.isBlank()) return null
            gson.fromJson(text, SettingsSnapshot::class.java)
        }.getOrNull()
    }
}
