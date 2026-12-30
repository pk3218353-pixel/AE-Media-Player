package com.ae.mediaplayer.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Piano
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import coil.compose.AsyncImage
import com.ae.mediaplayer.LibraryViewModel
import com.ae.mediaplayer.core.engine.model.DeckId
import com.ae.mediaplayer.core.library.db.PlaybackHistoryEntity
import com.ae.mediaplayer.core.library.db.PlaylistEntity
import com.ae.mediaplayer.core.library.model.AeMediaItem
import com.ae.mediaplayer.core.library.model.AeMediaType
import com.ae.mediaplayer.core.library.model.AePlayerPreferences
import com.ae.mediaplayer.core.library.model.HomeBackgroundBehavior
import com.ae.mediaplayer.core.library.model.MediaFolder
import com.ae.mediaplayer.core.ui.components.AeGlassCard
import com.ae.mediaplayer.core.ui.components.aeTvFocusable
import com.ae.mediaplayer.core.ui.theme.AeColors
import com.ae.mediaplayer.core.ui.util.formatDuration
import com.ae.mediaplayer.core.ui.util.formatFileSize
import com.ae.mediaplayer.feature.player.AeMiniPlayerBar
import com.ae.mediaplayer.feature.player.mixer.AeDjMixerScreen
import com.ae.mediaplayer.feature.player.mixer.DjMixerViewModel

enum class AeTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    VIDEO("Videos", Icons.Rounded.Videocam),
    AUDIO("Audio", Icons.Rounded.MusicNote),
    MIXER("Mixer", Icons.Rounded.Tune),
    SETTINGS("Settings", Icons.Rounded.Settings)
}

@UnstableApi
@Composable
fun AeHomeShell(
    windowSizeClass: WindowSizeClass,
    viewModel: LibraryViewModel,
    djMixerViewModel: DjMixerViewModel,
    onOpenPlayer: () -> Unit,
    onOpenPermissionRequest: () -> Unit,
    onRequestToggleMic: (Boolean) -> Unit,
    onRequestStartRecording: () -> Unit,
    onShareExportedTrack: () -> Unit,
    onOpenGenerator: () -> Unit,
    onOpenInstruments: () -> Unit,
    onOpenExtractor: () -> Unit
) {
    val isExpandedLayout = windowSizeClass.widthSizeClass != WindowWidthSizeClass.Compact
    var currentTab by remember { mutableStateOf(AeTab.HOME) }
    var showFoldersView by remember { mutableStateOf(false) }
    var selectedFolderPath by remember { mutableStateOf<String?>(null) }
    var showStreamDialog by remember { mutableStateOf(false) }
    var showNewPlaylistDialog by remember { mutableStateOf(false) }
    var pendingDeckForPicker by remember { mutableStateOf<DeckId?>(null) }

    val videos by viewModel.videos.collectAsState()
    val audio by viewModel.audio.collectAsState()
    val folders by viewModel.folders.collectAsState()
    val recent by viewModel.recentHistory.collectAsState()
    val favorites by viewModel.favorites.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val prefs by viewModel.preferences.collectAsState()
    val deckState by viewModel.deckState.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.playExternalUri(uri, null)
            onOpenPlayer()
        }
    }

    val deckFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val deck = pendingDeckForPicker
        pendingDeckForPicker = null
        if (uri != null && deck != null) {
            viewModel.loadExternalUriIntoDeck(deck, uri)
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(AeColors.BackgroundGradient)
    ) {
        if (isExpandedLayout) {
            // Tablet / Foldable / Android TV layout with NavigationRail
            Row(Modifier.fillMaxSize().statusBarsPadding()) {
                NavigationRail(
                    containerColor = Color(0xCC0A111F),
                    header = {
                        Box(
                            Modifier
                                .padding(top = 12.dp, bottom = 18.dp)
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(AeColors.AccentGradient),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color(0xFF06131F))
                        }
                    },
                    modifier = Modifier.fillMaxHeight()
                ) {
                    AeTab.entries.forEach { tab ->
                        NavigationRailItem(
                            selected = currentTab == tab,
                            onClick = {
                                currentTab = tab
                                showFoldersView = false
                                selectedFolderPath = null
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label, fontSize = 11.sp) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = AeColors.AccentCyan,
                                selectedTextColor = AeColors.AccentCyan,
                                unselectedIconColor = AeColors.TextSecondary,
                                unselectedTextColor = AeColors.TextSecondary,
                                indicatorColor = AeColors.AccentCyan.copy(alpha = 0.16f)
                            )
                        )
                    }
                }

                Column(Modifier.weight(1f).fillMaxHeight()) {
                    if (currentTab != AeTab.MIXER) {
                        AeTopHeader(
                            title = selectedFolderPath?.let { p -> folders.firstOrNull { it.path == p }?.name }
                                ?: if (showFoldersView) "Folders" else "AE Media Player",
                            subtitle = if (isScanning) "Scanning library..." else "${videos.size} videos • ${audio.size} tracks",
                            isScanning = isScanning,
                            onBackFolder = when {
                                selectedFolderPath != null -> ({ selectedFolderPath = null })
                                showFoldersView -> ({ showFoldersView = false })
                                else -> null
                            },
                            onRefresh = { onOpenPermissionRequest() },
                            onOpenStream = { showStreamDialog = true }
                        )
                    }
                    Box(Modifier.weight(1f)) {
                        AeTabContent(
                            currentTab = currentTab,
                            showFoldersView = showFoldersView,
                            selectedFolderPath = selectedFolderPath,
                            isExpanded = true,
                            videos = videos,
                            audio = audio,
                            folders = folders,
                            recent = recent,
                            favorites = favorites,
                            playlists = playlists,
                            prefs = prefs,
                            viewModel = viewModel,
                            djMixerViewModel = djMixerViewModel,
                            onSelectFolder = { selectedFolderPath = it },
                            onOpenFolders = { showFoldersView = true },
                            onOpenMixer = { currentTab = AeTab.MIXER; showFoldersView = false },
                            onOpenNewPlaylist = { showNewPlaylistDialog = true },
                            onPickDeckFile = { deckId ->
                                pendingDeckForPicker = deckId
                                deckFilePicker.launch(arrayOf("audio/*", "video/*"))
                            },
                            onRequestToggleMic = onRequestToggleMic,
                            onRequestStartRecording = onRequestStartRecording,
                            onShareExportedTrack = onShareExportedTrack,
                            onOpenGenerator = onOpenGenerator,
                            onOpenInstruments = onOpenInstruments,
                            onOpenExtractor = onOpenExtractor,
                            onOpenFilePicker = { filePicker.launch(arrayOf("audio/*", "video/*")) },
                            onOpenStreamDialog = { showStreamDialog = true },
                            onOpenPlayer = onOpenPlayer
                        )
                    }
                    if (deckState.currentItem != null && currentTab != AeTab.MIXER) {
                        AeMiniPlayerBar(
                            state = deckState,
                            onOpenPlayer = onOpenPlayer,
                            onTogglePlayPause = viewModel::togglePlayPause,
                            onNext = viewModel::skipNext,
                            onStop = viewModel::stopPlayback,
                            modifier = Modifier
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                                .navigationBarsPadding()
                        )
                    }
                }
            }
        } else {
            // Phone layout with Bottom NavigationBar
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                if (currentTab != AeTab.MIXER) {
                    AeTopHeader(
                        title = selectedFolderPath?.let { p -> folders.firstOrNull { it.path == p }?.name }
                            ?: if (showFoldersView) "Folders" else "AE Media Player",
                        subtitle = if (isScanning) "Scanning library..." else "${videos.size} videos • ${audio.size} tracks",
                        isScanning = isScanning,
                        onBackFolder = when {
                            selectedFolderPath != null -> ({ selectedFolderPath = null })
                            showFoldersView -> ({ showFoldersView = false })
                            else -> null
                        },
                        onRefresh = { onOpenPermissionRequest() },
                        onOpenStream = { showStreamDialog = true }
                    )
                }
                Box(Modifier.weight(1f)) {
                    AeTabContent(
                        currentTab = currentTab,
                        showFoldersView = showFoldersView,
                        selectedFolderPath = selectedFolderPath,
                        isExpanded = false,
                        videos = videos,
                        audio = audio,
                        folders = folders,
                        recent = recent,
                        favorites = favorites,
                        playlists = playlists,
                        prefs = prefs,
                        viewModel = viewModel,
                        djMixerViewModel = djMixerViewModel,
                        onSelectFolder = { selectedFolderPath = it },
                        onOpenFolders = { showFoldersView = true },
                        onOpenMixer = { currentTab = AeTab.MIXER; showFoldersView = false },
                        onOpenNewPlaylist = { showNewPlaylistDialog = true },
                        onPickDeckFile = { deckId ->
                            pendingDeckForPicker = deckId
                            deckFilePicker.launch(arrayOf("audio/*", "video/*"))
                        },
                        onRequestToggleMic = onRequestToggleMic,
                        onRequestStartRecording = onRequestStartRecording,
                        onShareExportedTrack = onShareExportedTrack,
                        onOpenGenerator = onOpenGenerator,
                        onOpenInstruments = onOpenInstruments,
                        onOpenExtractor = onOpenExtractor,
                        onOpenFilePicker = { filePicker.launch(arrayOf("audio/*", "video/*")) },
                        onOpenStreamDialog = { showStreamDialog = true },
                        onOpenPlayer = onOpenPlayer
                    )
                }
                if (deckState.currentItem != null && currentTab != AeTab.MIXER) {
                    AeMiniPlayerBar(
                        state = deckState,
                        onOpenPlayer = onOpenPlayer,
                        onTogglePlayPause = viewModel::togglePlayPause,
                        onNext = viewModel::skipNext,
                        onStop = viewModel::stopPlayback,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
                NavigationBar(containerColor = Color(0xE6090F1C)) {
                    AeTab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = currentTab == tab,
                            onClick = {
                                currentTab = tab
                                showFoldersView = false
                                selectedFolderPath = null
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label, fontSize = 11.sp, maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = AeColors.AccentCyan,
                                selectedTextColor = AeColors.AccentCyan,
                                unselectedIconColor = AeColors.TextSecondary,
                                unselectedTextColor = AeColors.TextSecondary,
                                indicatorColor = AeColors.AccentCyan.copy(alpha = 0.16f)
                            )
                        )
                    }
                }
            }
        }
    }

    if (showStreamDialog) {
        StreamUrlDialog(
            onDismiss = { showStreamDialog = false },
            onPlay = { url, title ->
                viewModel.playStreamUrl(url, title)
                showStreamDialog = false
                onOpenPlayer()
            }
        )
    }

    if (showNewPlaylistDialog) {
        NewPlaylistDialog(
            onDismiss = { showNewPlaylistDialog = false },
            onCreate = { name ->
                viewModel.createPlaylist(name)
                showNewPlaylistDialog = false
            }
        )
    }
}

@Composable
private fun AeTopHeader(
    title: String,
    subtitle: String,
    isScanning: Boolean,
    onBackFolder: (() -> Unit)?,
    onRefresh: () -> Unit,
    onOpenStream: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBackFolder != null) {
            IconButton(onClick = onBackFolder, modifier = Modifier.aeTvFocusable(CircleShape)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = AeColors.TextPrimary)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = AeColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 20.sp)
            Text(subtitle, color = AeColors.TextSecondary, fontSize = 12.sp)
        }
        IconButton(onClick = onOpenStream, modifier = Modifier.aeTvFocusable(CircleShape)) {
            Icon(Icons.Rounded.Link, contentDescription = "Open Stream URL", tint = AeColors.AccentCyan)
        }
        if (isScanning) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = AeColors.AccentCyan, strokeWidth = 2.dp)
        } else {
            IconButton(onClick = onRefresh, modifier = Modifier.aeTvFocusable(CircleShape)) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = AeColors.TextSecondary)
            }
        }
    }
}

@UnstableApi
@Composable
private fun AeTabContent(
    currentTab: AeTab,
    showFoldersView: Boolean,
    selectedFolderPath: String?,
    isExpanded: Boolean,
    videos: List<AeMediaItem>,
    audio: List<AeMediaItem>,
    folders: List<MediaFolder>,
    recent: List<PlaybackHistoryEntity>,
    favorites: List<PlaybackHistoryEntity>,
    playlists: List<PlaylistEntity>,
    prefs: AePlayerPreferences,
    viewModel: LibraryViewModel,
    djMixerViewModel: DjMixerViewModel,
    onSelectFolder: (String) -> Unit,
    onOpenFolders: () -> Unit,
    onOpenMixer: () -> Unit,
    onOpenNewPlaylist: () -> Unit,
    onPickDeckFile: (DeckId) -> Unit,
    onRequestToggleMic: (Boolean) -> Unit,
    onRequestStartRecording: () -> Unit,
    onShareExportedTrack: () -> Unit,
    onOpenGenerator: () -> Unit,
    onOpenInstruments: () -> Unit,
    onOpenExtractor: () -> Unit,
    onOpenFilePicker: () -> Unit,
    onOpenStreamDialog: () -> Unit,
    onOpenPlayer: () -> Unit
) {
    if (showFoldersView && selectedFolderPath != null) {
        val folderItems = remember(selectedFolderPath, videos, audio) {
            viewModel.itemsInFolder(selectedFolderPath)
        }
        MediaListScreen(
            items = folderItems,
            emptyMessage = "No media in this folder",
            onItemClick = { idx ->
                viewModel.playFromQueue(folderItems, idx, audioOnly = folderItems[idx].type == AeMediaType.AUDIO)
                onOpenPlayer()
            }
        )
        return
    }
    if (showFoldersView) {
        FolderListScreen(folders = folders, onSelectFolder = onSelectFolder)
        return
    }

    when (currentTab) {
        AeTab.HOME -> HomeTabScreen(
            recent = recent,
            favorites = favorites,
            playlists = playlists,
            folderCount = folders.size,
            onOpenFilePicker = onOpenFilePicker,
            onOpenStreamDialog = onOpenStreamDialog,
            onOpenFolders = onOpenFolders,
            onOpenMixer = onOpenMixer,
            onOpenGenerator = onOpenGenerator,
            onOpenInstruments = onOpenInstruments,
            onOpenExtractor = onOpenExtractor,
            onOpenNewPlaylist = onOpenNewPlaylist,
            onClearRecent = viewModel::clearRecentHistory,
            onPlayHistory = {
                viewModel.playHistoryItem(it)
                onOpenPlayer()
            }
        )
        AeTab.VIDEO -> VideoGridScreen(
            videos = videos,
            columns = if (isExpanded) 3 else 2,
            onPlayVideo = { idx ->
                viewModel.playFromQueue(videos, idx, audioOnly = false)
                onOpenPlayer()
            }
        )
        AeTab.AUDIO -> MediaListScreen(
            items = audio,
            emptyMessage = "No audio tracks found on device.\nTap Refresh or open a file.",
            onItemClick = { idx ->
                viewModel.playFromQueue(audio, idx, audioOnly = true)
                onOpenPlayer()
            }
        )
        AeTab.MIXER -> AeDjMixerScreen(
            viewModel = djMixerViewModel,
            availableMedia = videos + audio,
            isExpanded = isExpanded,
            onPickExternalFileForDeck = onPickDeckFile,
            onRequestToggleMic = onRequestToggleMic,
            onRequestStartRecording = onRequestStartRecording,
            onShareExportedTrack = onShareExportedTrack,
            onOpenGenerator = onOpenGenerator
        )
        AeTab.SETTINGS -> SettingsTabScreen(
            prefs = prefs,
            onHomeBehavior = viewModel::setHomeBehavior,
            onResume = viewModel::setResumeLastPosition,
            onKeepScreenOn = viewModel::setKeepScreenOn,
            onDefaultSpeed = viewModel::setDefaultSpeed
        )
    }
}

@Composable
private fun HomeTabScreen(
    recent: List<PlaybackHistoryEntity>,
    favorites: List<PlaybackHistoryEntity>,
    playlists: List<PlaylistEntity>,
    folderCount: Int,
    onOpenFilePicker: () -> Unit,
    onOpenStreamDialog: () -> Unit,
    onOpenFolders: () -> Unit,
    onOpenMixer: () -> Unit,
    onOpenGenerator: () -> Unit,
    onOpenInstruments: () -> Unit,
    onOpenExtractor: () -> Unit,
    onOpenNewPlaylist: () -> Unit,
    onClearRecent: () -> Unit,
    onPlayHistory: (PlaybackHistoryEntity) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AeGlassCard(
                    modifier = Modifier.weight(1f),
                    onClick = onOpenFilePicker
                ) {
                    Column {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = AeColors.AccentCyan, modifier = Modifier.size(26.dp))
                        Spacer(Modifier.height(8.dp))
                        Text("Open File", color = AeColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Text("Audio or Video", color = AeColors.TextSecondary, fontSize = 11.sp)
                    }
                }
                AeGlassCard(
                    modifier = Modifier.weight(1f),
                    onClick = onOpenStreamDialog
                ) {
                    Column {
                        Icon(Icons.Rounded.Link, contentDescription = null, tint = AeColors.AccentIndigo, modifier = Modifier.size(26.dp))
                        Spacer(Modifier.height(8.dp))
                        Text("Stream URL", color = AeColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Text("HTTP / HLS / DASH", color = AeColors.TextSecondary, fontSize = 11.sp)
                    }
                }
            }
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AeGlassCard(
                    modifier = Modifier.weight(1f),
                    backgroundColor = Color(0x66162A3E),
                    onClick = onOpenMixer
                ) {
                    Column {
                        Icon(Icons.Rounded.Tune, contentDescription = null, tint = AeColors.AccentEmerald, modifier = Modifier.size(26.dp))
                        Spacer(Modifier.height(8.dp))
                        Text("4-Deck DJ Studio", color = AeColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Text("2/4 audio • FX • Mic • Rec", color = AeColors.TextSecondary, fontSize = 11.sp)
                    }
                }
                AeGlassCard(
                    modifier = Modifier.weight(1f),
                    onClick = onOpenFolders
                ) {
                    Column {
                        Icon(Icons.Rounded.Folder, contentDescription = null, tint = AeColors.AccentAmber, modifier = Modifier.size(26.dp))
                        Spacer(Modifier.height(8.dp))
                        Text("Folders", color = AeColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Text("$folderCount media folders", color = AeColors.TextSecondary, fontSize = 11.sp)
                    }
                }
            }
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AeGlassCard(
                    modifier = Modifier.weight(1f),
                    backgroundColor = Color(0x662B1A12),
                    borderColor = Color(0x99EA580C),
                    onClick = onOpenGenerator
                ) {
                    Column {
                        Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = Color(0xFFEA580C), modifier = Modifier.size(26.dp))
                        Spacer(Modifier.height(6.dp))
                        Text("Dubstep Gen", color = AeColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("13 engines • beats & bass", color = AeColors.TextSecondary, fontSize = 11.sp)
                    }
                }
                AeGlassCard(
                    modifier = Modifier.weight(1f),
                    backgroundColor = Color(0x6613262C),
                    borderColor = Color(0x9914B8A6),
                    onClick = onOpenInstruments
                ) {
                    Column {
                        Icon(Icons.Rounded.Piano, contentDescription = null, tint = Color(0xFF14B8A6), modifier = Modifier.size(26.dp))
                        Spacer(Modifier.height(6.dp))
                        Text("Piano", color = AeColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("Grand, Bright, String & Felt", color = AeColors.TextSecondary, fontSize = 11.sp)
                    }
                }
            }
        }

        item {
            AeGlassCard(
                modifier = Modifier.fillMaxWidth(),
                backgroundColor = Color(0x6616223B),
                borderColor = Color(0x8838BDF8),
                onClick = onOpenExtractor
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.ContentCut, contentDescription = null, tint = AeColors.AccentCyan, modifier = Modifier.size(26.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Audio Extractor", color = AeColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("Video → M4A (lossless) or WAV • Trim Start → End • Export & DJ", color = AeColors.TextSecondary, fontSize = 11.sp)
                    }
                }
            }
        }

        item {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Playlists", color = AeColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                TextButton(onClick = onOpenNewPlaylist) {
                    Text("+ New", color = AeColors.AccentCyan)
                }
            }
            if (playlists.isEmpty()) {
                Text("Create custom playlists for audio or video queues.", color = AeColors.TextSecondary, fontSize = 12.sp)
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(playlists) { pl ->
                        AeGlassCard(modifier = Modifier.width(148.dp), contentPadding = 12.dp) {
                            Column {
                                Icon(Icons.Rounded.Album, contentDescription = null, tint = AeColors.AccentIndigo, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.height(6.dp))
                                Text(pl.name, color = AeColors.TextPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }

        if (favorites.isNotEmpty()) {
            item {
                Text("Favorites", color = AeColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(favorites) { fav ->
                        AeGlassCard(
                            modifier = Modifier.width(160.dp),
                            onClick = { onPlayHistory(fav) },
                            contentPadding = 10.dp
                        ) {
                            Column {
                                Icon(Icons.Rounded.Favorite, contentDescription = null, tint = AeColors.AccentRose, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.height(6.dp))
                                Text(fav.title, color = AeColors.TextPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
                                Text(fav.artist, color = AeColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Recent Playback", color = AeColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                if (recent.isNotEmpty()) {
                    TextButton(onClick = onClearRecent) {
                        Text("Clear", color = AeColors.AccentRose, fontSize = 12.sp)
                    }
                }
            }
        }
        if (recent.isEmpty()) {
            item {
                Text(
                    "Nothing played yet. Pick a video, audio track, local file, or stream URL.",
                    color = AeColors.TextSecondary,
                    fontSize = 13.sp
                )
            }
        } else {
            items(recent) { item ->
                AeGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onPlayHistory(item) },
                    contentPadding = 12.dp
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (item.mediaType == AeMediaType.VIDEO.name) Icons.Rounded.Videocam else Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = AeColors.AccentCyan
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(item.title, color = AeColors.TextPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                            Text(
                                "${item.artist} • ${formatDuration(item.lastPositionMs)} / ${formatDuration(item.durationMs)}",
                                color = AeColors.TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoGridScreen(
    videos: List<AeMediaItem>,
    columns: Int,
    onPlayVideo: (Int) -> Unit
) {
    if (videos.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No videos found on device.\nTap Refresh or open a file.", color = AeColors.TextSecondary)
        }
        return
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        contentPadding = PaddingValues(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(videos) { idx, item ->
            AeGlassCard(
                onClick = { onPlayVideo(idx) },
                contentPadding = 0.dp
            ) {
                Column {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 10f)
                            .background(AeColors.BackgroundMid)
                    ) {
                        AsyncImage(
                            model = item.artworkUri,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            Modifier
                                .align(Alignment.BottomEnd)
                                .padding(6.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xBB000000))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(formatDuration(item.durationMs), color = Color.White, fontSize = 10.sp)
                        }
                    }
                    Column(Modifier.padding(10.dp)) {
                        Text(
                            item.title,
                            color = AeColors.TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 13.sp
                        )
                        Text(
                            buildString {
                                append(item.folderName)
                                val sz = formatFileSize(item.sizeBytes)
                                if (sz.isNotBlank()) append(" • $sz")
                            },
                            color = AeColors.TextSecondary,
                            maxLines = 1,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaListScreen(
    items: List<AeMediaItem>,
    emptyMessage: String,
    onItemClick: (Int) -> Unit
) {
    if (items.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(emptyMessage, color = AeColors.TextSecondary)
        }
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        itemsIndexed(items) { idx, item ->
            AeGlassCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = { onItemClick(idx) },
                contentPadding = 12.dp
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Brush.linearGradient(listOf(Color(0xFF1A2844), Color(0xFF0E172A)))),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!item.artworkUri.isNullOrBlank()) {
                            AsyncImage(
                                model = item.artworkUri,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                if (item.type == AeMediaType.VIDEO) Icons.Rounded.Videocam else Icons.Rounded.Album,
                                contentDescription = null,
                                tint = AeColors.AccentCyan
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.title, color = AeColors.TextPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                        Text(
                            "${item.artist} • ${item.folderName}",
                            color = AeColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 12.sp
                        )
                    }
                    Text(formatDuration(item.durationMs), color = AeColors.TextMuted, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun FolderListScreen(
    folders: List<MediaFolder>,
    onSelectFolder: (String) -> Unit
) {
    if (folders.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No media folders found.", color = AeColors.TextSecondary)
        }
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(folders) { folder ->
            AeGlassCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = { onSelectFolder(folder.path) },
                contentPadding = 14.dp
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Folder, contentDescription = null, tint = AeColors.AccentCyan, modifier = Modifier.size(30.dp))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(folder.name, color = AeColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Text(
                            "${folder.videoCount} videos • ${folder.audioCount} audio",
                            color = AeColors.TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                    Text("${folder.itemCount}", color = AeColors.AccentCyan, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SettingsTabScreen(
    prefs: AePlayerPreferences,
    onHomeBehavior: (HomeBackgroundBehavior) -> Unit,
    onResume: (Boolean) -> Unit,
    onKeepScreenOn: (Boolean) -> Unit,
    onDefaultSpeed: (Float) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            AeGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    Text("When Pressing Home During Video", color = AeColors.AccentCyan, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onHomeBehavior(HomeBackgroundBehavior.BACKGROUND_AUDIO) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = prefs.homeBehavior == HomeBackgroundBehavior.BACKGROUND_AUDIO,
                            onClick = { onHomeBehavior(HomeBackgroundBehavior.BACKGROUND_AUDIO) }
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.Rounded.Headphones, contentDescription = null, tint = AeColors.TextPrimary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Continue in Background Audio", color = AeColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("Keeps audio playing when Home or screen is locked", color = AeColors.TextSecondary, fontSize = 12.sp)
                        }
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onHomeBehavior(HomeBackgroundBehavior.AUTO_PIP) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = prefs.homeBehavior == HomeBackgroundBehavior.AUTO_PIP,
                            onClick = { onHomeBehavior(HomeBackgroundBehavior.AUTO_PIP) }
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.Rounded.PictureInPictureAlt, contentDescription = null, tint = AeColors.TextPrimary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Auto Picture-in-Picture (PiP)", color = AeColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("Shrinks video into a floating window on Home", color = AeColors.TextSecondary, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        item {
            AeGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Resume Last Position", color = AeColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("Automatically continue videos where you left off", color = AeColors.TextSecondary, fontSize = 12.sp)
                        }
                        Switch(checked = prefs.resumeLastPosition, onCheckedChange = onResume)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Keep Screen On for Video", color = AeColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("Screen locks normally when in Audio Mode", color = AeColors.TextSecondary, fontSize = 12.sp)
                        }
                        Switch(checked = prefs.keepScreenOnDuringVideo, onCheckedChange = onKeepScreenOn)
                    }
                    Column {
                        Text("Default Playback Speed", color = AeColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { sp ->
                                FilterChip(
                                    selected = kotlin.math.abs(prefs.defaultPlaybackSpeed - sp) < 0.01f,
                                    onClick = { onDefaultSpeed(sp) },
                                    label = { Text("${if (sp % 1f == 0f) sp.toInt() else sp}x") }
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            AeGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    Text("AE Media Player v3.8.1", color = AeColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "100% open-source stack: AndroidX Media3 (ExoPlayer, HLS, DASH, MediaSession), Jetpack Compose, Material 3, Room, DataStore, Hilt, Coil.",
                        color = AeColors.TextSecondary,
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Package: com.ae.mediaplayer • Compatible with AELauncherClean Dynamic Island & AEFiles streams.",
                        color = AeColors.TextMuted,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun NewPlaylistDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AeColors.BackgroundMid,
        title = { Text("New Playlist", color = AeColors.TextPrimary) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Playlist name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(onClick = { onCreate(name) }, enabled = name.isNotBlank()) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun StreamUrlDialog(
    onDismiss: () -> Unit,
    onPlay: (String, String) -> Unit
) {
    var url by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AeColors.BackgroundMid,
        title = { Text("Open Network Stream", color = AeColors.TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Stream URL (http/https/m3u8/mpd)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onPlay(url, title) },
                enabled = url.trim().startsWith("http://") || url.trim().startsWith("https://")
            ) {
                Text("Play")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
