package com.ae.mediaplayer.core.library.model

enum class AeMediaType {
    AUDIO,
    VIDEO
}

data class AeMediaItem(
    val id: String,
    val title: String,
    val artist: String = "Unknown Artist",
    val album: String = "",
    val uriString: String,
    val mimeType: String = "",
    val type: AeMediaType,
    val durationMs: Long = 0L,
    val sizeBytes: Long = 0L,
    val folderName: String = "",
    val folderPath: String = "",
    val artworkUri: String? = null,
    val dateAddedSec: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val isNetworkStream: Boolean = false
) {
    val aspectRatio: Float
        get() = if (width > 0 && height > 0) width.toFloat() / height.toFloat() else 16f / 9f
}

data class MediaFolder(
    val path: String,
    val name: String,
    val itemCount: Int,
    val videoCount: Int,
    val audioCount: Int
)

enum class HomeBackgroundBehavior {
    BACKGROUND_AUDIO,
    AUTO_PIP
}

data class AePlayerPreferences(
    val homeBehavior: HomeBackgroundBehavior = HomeBackgroundBehavior.BACKGROUND_AUDIO,
    val resumeLastPosition: Boolean = true,
    val defaultPlaybackSpeed: Float = 1.0f,
    val equalizerEnabled: Boolean = false,
    val equalizerPresetIndex: Int = 0,
    val equalizerBandLevels: List<Int> = emptyList(),
    val keepScreenOnDuringVideo: Boolean = true
)
