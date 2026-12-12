package com.lyricsync.player.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.lyricsync.player.data.model.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Android MediaStore 기반 로컬 음악 라이브러리 및 폴더 계층 스캐너.
 */
class MediaLibraryRepository(private val context: Context) {

    companion object {
        private val VOICE_RECORDING_PATH_KEYWORDS = listOf(
            "/recordings/",
            "/voice recorder/",
            "/voicerecorder/",
            "/soundrecorder/",
            "/sound_recorder/",
            "/call/",
            "/callrecord/",
            "/call recordings/",
            "/voice notes/",
            "/whatsapp voice notes/",
            "/recorder/",
            "/음성녹음/",
            "/통화녹음/",
            "/녹음/"
        )

        fun isVoiceRecordingPath(path: String): Boolean {
            if (path.isBlank()) return false
            val normalized = path.replace('\\', '/').lowercase() + "/"
            return VOICE_RECORDING_PATH_KEYWORDS.any { normalized.contains(it) }
        }
    }

    suspend fun loadAllTracks(): List<AudioTrack> = withContext(Dispatchers.IO) {
        val tracks = mutableListOf<AudioTrack>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.DATA
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(MediaStore.Audio.Media.BITRATE)
                add(MediaStore.Audio.Media.ALBUM_ARTIST)
                add(MediaStore.Audio.Media.GENRE)
            }
        }.toTypedArray()

        val selection = buildString {
            append("${MediaStore.Audio.Media.IS_MUSIC} != 0")
            append(" AND ${MediaStore.Audio.Media.DURATION} > 10000")
            append(" AND ${MediaStore.Audio.Media.IS_RINGTONE} == 0")
            append(" AND ${MediaStore.Audio.Media.IS_ALARM} == 0")
            append(" AND ${MediaStore.Audio.Media.IS_NOTIFICATION} == 0")
        }
        val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        context.contentResolver.query(collection, projection, selection, null, sortOrder)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
            val trackCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
            val yearCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
            val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
            val bitrateCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                cursor.getColumnIndex(MediaStore.Audio.Media.BITRATE)
            } else -1
            val albumArtistCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ARTIST)
            } else -1
            val genreCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                cursor.getColumnIndex(MediaStore.Audio.Media.GENRE)
            } else -1

            val artworkBaseUri = Uri.parse("content://media/external/audio/albumart")

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                val albumId = cursor.getLong(albumIdCol)
                val albumArtUri = if (albumId > 0) ContentUris.withAppendedId(artworkBaseUri, albumId) else null
                val filePath = if (dataCol >= 0) cursor.getString(dataCol).orEmpty() else ""
                val parentFile = if (filePath.isNotBlank()) File(filePath).parentFile else null

                tracks.add(
                    AudioTrack(
                        id = id,
                        contentUri = contentUri,
                        filePath = filePath,
                        displayName = cursor.getString(nameCol).orEmpty(),
                        title = cursor.getString(titleCol).orEmpty(),
                        artist = cursor.getString(artistCol).orEmpty(),
                        album = cursor.getString(albumCol).orEmpty(),
                        albumArtist = if (albumArtistCol >= 0) cursor.getString(albumArtistCol).orEmpty() else "",
                        genre = if (genreCol >= 0) cursor.getString(genreCol).orEmpty() else "",
                        year = cursor.getInt(yearCol).takeIf { it > 0 }?.toString().orEmpty(),
                        trackNumber = cursor.getInt(trackCol) % 1000,
                        durationMs = cursor.getLong(durationCol),
                        bitrate = if (bitrateCol >= 0) cursor.getInt(bitrateCol) else 0,
                        mimeType = cursor.getString(mimeCol).orEmpty(),
                        albumArtUri = albumArtUri,
                        folderPath = parentFile?.absolutePath.orEmpty(),
                        folderName = parentFile?.name.orEmpty().ifBlank { "Root" }
                    )
                )
            }
        }
        tracks
    }
}
