package com.ae.mediaplayer

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import com.ae.mediaplayer.core.engine.DeckEngine
import com.ae.mediaplayer.core.engine.model.DeckId
import com.ae.mediaplayer.core.engine.model.DeckState
import com.ae.mediaplayer.core.library.data.MediaLibraryScanner
import com.ae.mediaplayer.core.library.db.PlaybackHistoryDao
import com.ae.mediaplayer.core.library.db.PlaybackHistoryEntity
import com.ae.mediaplayer.core.library.db.PlaylistDao
import com.ae.mediaplayer.core.library.db.PlaylistEntity
import com.ae.mediaplayer.core.library.db.PlaylistItemEntity
import com.ae.mediaplayer.core.library.model.AeMediaItem
import com.ae.mediaplayer.core.library.model.AeMediaType
import com.ae.mediaplayer.core.library.model.AePlayerPreferences
import com.ae.mediaplayer.core.library.model.HomeBackgroundBehavior
import com.ae.mediaplayer.core.library.model.MediaFolder
import com.ae.mediaplayer.core.library.preferences.AePreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@UnstableApi
@HiltViewModel
class LibraryViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val scanner: MediaLibraryScanner,
    private val deckEngine: DeckEngine,
    private val historyDao: PlaybackHistoryDao,
    private val playlistDao: PlaylistDao,
    private val preferencesRepo: AePreferencesRepository
) : ViewModel() {

    private val _videos = MutableStateFlow<List<AeMediaItem>>(emptyList())
    val videos: StateFlow<List<AeMediaItem>> = _videos.asStateFlow()

    private val _audio = MutableStateFlow<List<AeMediaItem>>(emptyList())
    val audio: StateFlow<List<AeMediaItem>> = _audio.asStateFlow()

    private val _folders = MutableStateFlow<List<MediaFolder>>(emptyList())
    val folders: StateFlow<List<MediaFolder>> = _folders.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    val recentHistory: StateFlow<List<PlaybackHistoryEntity>> = historyDao.observeRecent(25)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val favorites: StateFlow<List<PlaybackHistoryEntity>> = historyDao.observeFavorites()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val playlists: StateFlow<List<PlaylistEntity>> = playlistDao.observePlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val preferences: StateFlow<AePlayerPreferences> = preferencesRepo.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AePlayerPreferences())

    val deckState: StateFlow<DeckState> = deckEngine.primaryDeckState

    fun refreshLibrary() {
        viewModelScope.launch {
            _isScanning.value = true
            val vList = scanner.scanVideos()
            val aList = scanner.scanAudio()
            _videos.value = vList
            _audio.value = aList
            _folders.value = scanner.buildFolders(vList + aList)
            _isScanning.value = false
        }
    }

    fun playFromQueue(items: List<AeMediaItem>, index: Int, audioOnly: Boolean = false) {
        deckEngine.playQueue(items, index, audioOnly)
    }

    fun playHistoryItem(entity: PlaybackHistoryEntity) {
        val item = AeMediaItem(
            id = entity.uriString,
            title = entity.title,
            artist = entity.artist,
            uriString = entity.uriString,
            mimeType = entity.mimeType,
            type = if (entity.mediaType == AeMediaType.VIDEO.name) AeMediaType.VIDEO else AeMediaType.AUDIO,
            durationMs = entity.durationMs,
            artworkUri = entity.artworkUri,
            isNetworkStream = entity.uriString.startsWith("http://") || entity.uriString.startsWith("https://")
        )
        deckEngine.playSingle(item, audioOnly = item.type == AeMediaType.AUDIO)
    }

    fun playExternalUri(uri: Uri, mimeType: String?) {
        val item = buildExternalMediaItem(uri, mimeType)
        deckEngine.playSingle(item, audioOnly = item.type == AeMediaType.AUDIO)
    }

    fun loadExternalUriIntoDeck(deckId: DeckId, uri: Uri, mimeType: String? = null) {
        val item = buildExternalMediaItem(uri, mimeType)
        deckEngine.playSingle(item, audioOnly = true, deckId = deckId)
    }

    fun createPlaylist(name: String) {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch {
            playlistDao.createPlaylist(PlaylistEntity(name = trimmed))
        }
    }

    fun deletePlaylist(id: Long) {
        viewModelScope.launch {
            playlistDao.deletePlaylist(id)
        }
    }

    fun clearRecentHistory() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            historyDao.hideFavoritesFromRecent()
            historyDao.clearNonFavorites()
        }
    }

    private fun buildExternalMediaItem(uri: Uri, mimeType: String?): AeMediaItem {
        val displayName = queryName(uri) ?: uri.lastPathSegment ?: "Media"
        val lower = "$mimeType $displayName $uri".lowercase()
        val isVideo = lower.contains("video") ||
            lower.endsWith(".mp4") || lower.endsWith(".mkv") ||
            lower.endsWith(".webm") || lower.endsWith(".mov") ||
            lower.endsWith(".avi") || lower.endsWith(".m3u8") ||
            lower.endsWith(".mpd")
        val isNetwork = uri.scheme.equals("http", true) || uri.scheme.equals("https", true)

        return AeMediaItem(
            id = "ext_${uri.hashCode()}",
            title = displayName.substringBeforeLast('.').ifBlank { displayName },
            artist = if (isNetwork) (uri.host ?: "Network Stream") else "External File",
            uriString = uri.toString(),
            mimeType = mimeType ?: if (isVideo) "video/*" else "audio/*",
            type = if (isVideo) AeMediaType.VIDEO else AeMediaType.AUDIO,
            isNetworkStream = isNetwork
        )
    }

    fun playStreamUrl(rawUrl: String, titleOverride: String? = null) {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return
        val uri = Uri.parse(trimmed)
        val lower = trimmed.lowercase()
        val isAudio = lower.endsWith(".mp3") || lower.endsWith(".flac") ||
            lower.endsWith(".aac") || lower.endsWith(".m4a") ||
            lower.endsWith(".wav") || lower.endsWith(".ogg") || lower.endsWith(".opus")
        val title = titleOverride?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringBeforeLast('.')?.ifBlank { null }
            ?: uri.host ?: "Stream"
        val item = AeMediaItem(
            id = "stream_${trimmed.hashCode()}",
            title = title,
            artist = uri.host ?: "Network Stream",
            uriString = trimmed,
            mimeType = if (isAudio) "audio/*" else "video/*",
            type = if (isAudio) AeMediaType.AUDIO else AeMediaType.VIDEO,
            isNetworkStream = true
        )
        deckEngine.playSingle(item, audioOnly = isAudio)
    }

    fun itemsInFolder(folderPath: String): List<AeMediaItem> =
        (_videos.value + _audio.value).filter { it.folderPath == folderPath }

    fun togglePlayPause() = deckEngine.togglePlayPause()
    fun skipNext() = deckEngine.skipNext()
    fun stopPlayback() = deckEngine.stopAndClear(DeckId.DECK_1)

    fun setHomeBehavior(behavior: HomeBackgroundBehavior) {
        viewModelScope.launch { preferencesRepo.setHomeBehavior(behavior) }
    }

    fun setResumeLastPosition(enabled: Boolean) {
        viewModelScope.launch { preferencesRepo.setResumeLastPosition(enabled) }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch { preferencesRepo.setKeepScreenOn(enabled) }
    }

    fun setDefaultSpeed(speed: Float) {
        viewModelScope.launch {
            preferencesRepo.setDefaultSpeed(speed)
            deckEngine.setPlaybackSpeed(speed)
        }
    }

    private fun queryName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()
}
