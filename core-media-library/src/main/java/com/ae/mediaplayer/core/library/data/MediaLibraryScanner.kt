package com.ae.mediaplayer.core.library.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import com.ae.mediaplayer.core.library.model.AeMediaItem
import com.ae.mediaplayer.core.library.model.AeMediaType
import com.ae.mediaplayer.core.library.model.MediaFolder
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MediaLibraryScanner @Inject constructor(
    @ApplicationContext private val context: Context
) {
    suspend fun scanVideos(): List<AeMediaItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<AeMediaItem>()
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.DATA,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT
        )
        runCatching {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Video.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
                val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                val wCol = cursor.getColumnIndex(MediaStore.Video.Media.WIDTH)
                val hCol = cursor.getColumnIndex(MediaStore.Video.Media.HEIGHT)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                    val name = cursor.getString(nameCol) ?: "Video $id"
                    val path = if (dataCol >= 0) cursor.getString(dataCol) ?: "" else ""
                    val parent = path.takeIf { it.isNotBlank() }?.let { File(it).parentFile }
                    items += AeMediaItem(
                        id = "video_$id",
                        title = name.substringBeforeLast('.'),
                        artist = parent?.name ?: "Video",
                        uriString = uri.toString(),
                        mimeType = cursor.getString(mimeCol) ?: "video/*",
                        type = AeMediaType.VIDEO,
                        durationMs = cursor.getLong(durCol).coerceAtLeast(0L),
                        sizeBytes = cursor.getLong(sizeCol).coerceAtLeast(0L),
                        folderName = parent?.name ?: "Videos",
                        folderPath = parent?.absolutePath ?: "Videos",
                        artworkUri = uri.toString(),
                        dateAddedSec = cursor.getLong(dateCol),
                        width = if (wCol >= 0) cursor.getInt(wCol) else 0,
                        height = if (hCol >= 0) cursor.getInt(hCol) else 0
                    )
                }
            }
        }
        items
    }

    suspend fun scanAudio(): List<AeMediaItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<AeMediaItem>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.DATE_ADDED
        )
        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                "${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.DURATION} > 5000",
                null,
                "${MediaStore.Audio.Media.TITLE} ASC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val nameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                val artistCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                    val rawTitle = cursor.getString(titleCol)
                    val fileName = if (nameCol >= 0) cursor.getString(nameCol) else null
                    val title = rawTitle?.takeIf { it.isNotBlank() }
                        ?: fileName?.substringBeforeLast('.')
                        ?: "Track $id"
                    val albumId = if (albumIdCol >= 0) cursor.getLong(albumIdCol) else -1L
                    val artUri = if (albumId > 0) {
                        ContentUris.withAppendedId(
                            Uri.parse("content://media/external/audio/albumart"),
                            albumId
                        ).toString()
                    } else null
                    val path = if (dataCol >= 0) cursor.getString(dataCol) ?: "" else ""
                    val parent = path.takeIf { it.isNotBlank() }?.let { File(it).parentFile }
                    items += AeMediaItem(
                        id = "audio_$id",
                        title = title,
                        artist = (if (artistCol >= 0) cursor.getString(artistCol) else null)
                            ?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Unknown Artist",
                        album = (if (albumCol >= 0) cursor.getString(albumCol) else null) ?: "",
                        uriString = uri.toString(),
                        mimeType = cursor.getString(mimeCol) ?: "audio/*",
                        type = AeMediaType.AUDIO,
                        durationMs = cursor.getLong(durCol).coerceAtLeast(0L),
                        sizeBytes = cursor.getLong(sizeCol).coerceAtLeast(0L),
                        folderName = parent?.name ?: "Music",
                        folderPath = parent?.absolutePath ?: "Music",
                        artworkUri = artUri,
                        dateAddedSec = cursor.getLong(dateCol)
                    )
                }
            }
        }
        items
    }

    fun buildFolders(items: List<AeMediaItem>): List<MediaFolder> =
        items.groupBy { it.folderPath.ifBlank { it.folderName.ifBlank { "Internal" } } }
            .map { (path, group) ->
                MediaFolder(
                    path = path,
                    name = group.first().folderName.ifBlank { File(path).name.ifBlank { "Media" } },
                    itemCount = group.size,
                    videoCount = group.count { it.type == AeMediaType.VIDEO },
                    audioCount = group.count { it.type == AeMediaType.AUDIO }
                )
            }
            .sortedByDescending { it.itemCount }
}
