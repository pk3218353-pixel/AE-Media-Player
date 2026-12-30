package com.ae.mediaplayer.core.library.db

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "playback_history")
data class PlaybackHistoryEntity(
    @PrimaryKey val uriString: String,
    val title: String,
    val artist: String,
    val mimeType: String,
    val mediaType: String,
    val durationMs: Long,
    val lastPositionMs: Long,
    val artworkUri: String?,
    val isFavorite: Boolean = false,
    val lastPlayedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "playlist_items",
    primaryKeys = ["playlistId", "uriString"]
)
data class PlaylistItemEntity(
    val playlistId: Long,
    val uriString: String,
    val title: String,
    val artist: String,
    val mimeType: String,
    val mediaType: String,
    val durationMs: Long,
    val artworkUri: String?,
    val orderIndex: Int = 0
)

@Dao
interface PlaybackHistoryDao {
    @Query("SELECT * FROM playback_history WHERE lastPlayedAt > 0 ORDER BY lastPlayedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 30): Flow<List<PlaybackHistoryEntity>>

    @Query("SELECT * FROM playback_history WHERE isFavorite = 1 ORDER BY lastPlayedAt DESC")
    fun observeFavorites(): Flow<List<PlaybackHistoryEntity>>

    @Query("SELECT * FROM playback_history WHERE uriString = :uri LIMIT 1")
    suspend fun getByUri(uri: String): PlaybackHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PlaybackHistoryEntity)

    @Query("UPDATE playback_history SET lastPositionMs = :positionMs, durationMs = :durationMs, lastPlayedAt = :timestamp WHERE uriString = :uri")
    suspend fun updatePosition(uri: String, positionMs: Long, durationMs: Long, timestamp: Long = System.currentTimeMillis())

    @Query("UPDATE playback_history SET isFavorite = :favorite WHERE uriString = :uri")
    suspend fun setFavorite(uri: String, favorite: Boolean)

    @Query("DELETE FROM playback_history WHERE uriString = :uri")
    suspend fun delete(uri: String)

    @Query("UPDATE playback_history SET lastPlayedAt = 0 WHERE isFavorite = 1")
    suspend fun hideFavoritesFromRecent()

    @Query("DELETE FROM playback_history WHERE isFavorite = 0")
    suspend fun clearNonFavorites()

    @Query("DELETE FROM playback_history")
    suspend fun clearAll()
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun createPlaylist(playlist: PlaylistEntity): Long

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deletePlaylist(id: Long)

    @Query("SELECT * FROM playlist_items WHERE playlistId = :playlistId ORDER BY orderIndex ASC")
    fun observeItems(playlistId: Long): Flow<List<PlaylistItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addItem(item: PlaylistItemEntity)

    @Query("DELETE FROM playlist_items WHERE playlistId = :playlistId AND uriString = :uriString")
    suspend fun removeItem(playlistId: Long, uriString: String)
}

@Database(
    entities = [PlaybackHistoryEntity::class, PlaylistEntity::class, PlaylistItemEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AeLibraryDatabase : RoomDatabase() {
    abstract fun playbackHistoryDao(): PlaybackHistoryDao
    abstract fun playlistDao(): PlaylistDao
}
