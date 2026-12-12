package com.lyricsync.player.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase

@Entity(tableName = "cached_lyrics")
data class CachedLyricsEntity(
    @PrimaryKey val trackId: Long,
    val rawLyrics: String,
    val isSynced: Boolean,
    val offsetMs: Long = 0L,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "resume_positions")
data class ResumePositionEntity(
    @PrimaryKey val trackId: Long,
    val positionMs: Long,
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * 출력 기기별(스피커 / 유선 / USB / 블루투스 기기별) 음장 프로파일 저장 엔티티.
 */
@Entity(tableName = "sfx_profiles")
data class SfxProfileEntity(
    @PrimaryKey val profileKey: String,
    val displayName: String,
    val settingsJson: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["playlistId", "trackId"]
)
data class PlaylistTrackEntity(
    val playlistId: Long,
    val trackId: Long,
    val position: Int = 0
)

@Entity(tableName = "network_servers")
data class NetworkServerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val baseUrl: String,
    val username: String = "",
    val password: String = ""
)

@Dao
interface CachedLyricsDao {
    @Query("SELECT * FROM cached_lyrics WHERE trackId = :trackId LIMIT 1")
    suspend fun getByTrackId(trackId: Long): CachedLyricsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CachedLyricsEntity)

    @Query("UPDATE cached_lyrics SET offsetMs = :offsetMs WHERE trackId = :trackId")
    suspend fun updateOffset(trackId: Long, offsetMs: Long)

    @Query("DELETE FROM cached_lyrics WHERE trackId = :trackId")
    suspend fun deleteByTrackId(trackId: Long)
}

@Dao
interface ResumePositionDao {
    @Query("SELECT * FROM resume_positions WHERE trackId = :trackId LIMIT 1")
    suspend fun getByTrackId(trackId: Long): ResumePositionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ResumePositionEntity)

    @Query("DELETE FROM resume_positions WHERE trackId = :trackId")
    suspend fun deleteByTrackId(trackId: Long)
}

@Dao
interface SfxProfileDao {
    @Query("SELECT * FROM sfx_profiles WHERE profileKey = :profileKey LIMIT 1")
    suspend fun getByKey(profileKey: String): SfxProfileEntity?

    @Query("SELECT * FROM sfx_profiles ORDER BY updatedAt DESC")
    suspend fun getAll(): List<SfxProfileEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SfxProfileEntity)

    @Query("DELETE FROM sfx_profiles WHERE profileKey = :profileKey")
    suspend fun deleteByKey(profileKey: String)
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
    suspend fun getAllPlaylists(): List<PlaylistEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Query("SELECT trackId FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY position ASC")
    suspend fun getTrackIdsForPlaylist(playlistId: Long): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylistTrack(crossRef: PlaylistTrackEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylistTracks(crossRefs: List<PlaylistTrackEntity>)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun clearPlaylistTracks(playlistId: Long)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: Long)
}

@Dao
interface NetworkServerDao {
    @Query("SELECT * FROM network_servers ORDER BY id DESC")
    suspend fun getAll(): List<NetworkServerEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(server: NetworkServerEntity): Long

    @Query("DELETE FROM network_servers WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Database(
    entities = [
        CachedLyricsEntity::class,
        ResumePositionEntity::class,
        SfxProfileEntity::class,
        PlaylistEntity::class,
        PlaylistTrackEntity::class,
        NetworkServerEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class LyricSyncDatabase : RoomDatabase() {
    abstract fun cachedLyricsDao(): CachedLyricsDao
    abstract fun resumePositionDao(): ResumePositionDao
    abstract fun sfxProfileDao(): SfxProfileDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun networkServerDao(): NetworkServerDao

    companion object {
        @Volatile
        private var INSTANCE: LyricSyncDatabase? = null

        fun getInstance(context: Context): LyricSyncDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LyricSyncDatabase::class.java,
                    "lyricsync.db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
