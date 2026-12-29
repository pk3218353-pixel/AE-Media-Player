package com.ae.mediaplayer.feature.player.mixer

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.ae.mediaplayer.core.engine.model.CrossfaderSide
import com.ae.mediaplayer.core.engine.model.DeckId
import com.ae.mediaplayer.core.engine.model.DeckState
import com.ae.mediaplayer.core.engine.model.MasterMixerState
import com.ae.mediaplayer.core.library.model.AeMediaItem
import com.ae.mediaplayer.core.library.model.AeMediaType
import com.ae.mediaplayer.core.ui.components.AeGlassCard
import com.ae.mediaplayer.core.ui.components.aeTvFocusable
import com.ae.mediaplayer.core.ui.theme.AeColors
import com.ae.mediaplayer.core.ui.util.formatDuration
import java.util.Locale

@UnstableApi
@Composable
fun AeDjMixerScreen(
    viewModel: DjMixerViewModel,
    availableMedia: List<AeMediaItem>,
    isExpanded: Boolean,
    onPickExternalFileForDeck: (DeckId) -> Unit,
    modifier: Modifier = Modifier
) {
    val masterState by viewModel.masterState.collectAsState()
    var pickerDeck by remember { mutableStateOf<DeckId?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        MasterMixerBar(
            masterState = masterState,
            onCrossfaderChange = viewModel::setCrossfader,
            onMasterVolumeChange = viewModel::setMasterVolume,
            onToggleMasterMute = viewModel::toggleMasterMute,
            onPlayAll = viewModel::playAll,
            onPauseAll = viewModel::pauseAll,
            onSyncSpeed = viewModel::syncAllToDeckA
        )

        LazyVerticalGrid(
            columns = GridCells.Fixed(if (isExpanded) 2 else 1),
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(DeckId.entries, key = { it.name }) { deckId ->
                val state by viewModel.deckState(deckId).collectAsState()
                DeckCard(
                    deckId = deckId,
                    state = state,
                    viewModel = viewModel,
                    onLoadClick = { pickerDeck = deckId }
                )
            }
        }
    }

    pickerDeck?.let { targetDeck ->
        DeckMediaPickerSheet(
            deckId = targetDeck,
            mediaItems = availableMedia,
            onSelect = { item ->
                viewModel.loadMedia(targetDeck, item, audioOnly = item.type == AeMediaType.AUDIO)
                pickerDeck = null
            },
            onPickExternal = {
                pickerDeck = null
                onPickExternalFileForDeck(targetDeck)
            },
            onDismiss = { pickerDeck = null }
        )
    }
}

@Composable
private fun MasterMixerBar(
    masterState: MasterMixerState,
    onCrossfaderChange: (Float) -> Unit,
    onMasterVolumeChange: (Float) -> Unit,
    onToggleMasterMute: () -> Unit,
    onPlayAll: () -> Unit,
    onPauseAll: () -> Unit,
    onSyncSpeed: () -> Unit
) {
    AeGlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        backgroundColor = AeColors.SurfaceGlassStrong,
        contentPadding = 12.dp
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("4-DECK MIXER", color = AeColors.AccentCyan, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 1.2.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    SmallActionPill(icon = Icons.Rounded.PlayArrow, label = "All", onClick = onPlayAll)
                    SmallActionPill(icon = Icons.Rounded.Pause, label = "Stop", onClick = onPauseAll)
                    SmallActionPill(icon = Icons.Rounded.Sync, label = "Sync A", onClick = onSyncSpeed)
                }
            }

            // Master Volume
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onToggleMasterMute, modifier = Modifier.size(32.dp).aeTvFocusable(CircleShape)) {
                    Icon(
                        if (masterState.masterMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = "Master Mute",
                        tint = if (masterState.masterMuted) AeColors.AccentRose else AeColors.AccentCyan,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text("MST", color = AeColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Slider(
                    value = if (masterState.masterMuted) 0f else masterState.masterVolume,
                    onValueChange = onMasterVolumeChange,
                    modifier = Modifier.weight(1f).height(26.dp),
                    colors = SliderDefaults.colors(
                        thumbColor = AeColors.AccentCyan,
                        activeTrackColor = AeColors.AccentCyan
                    )
                )
                Text("${(masterState.masterVolume * 100).toInt()}%", color = AeColors.TextSecondary, fontSize = 11.sp, modifier = Modifier.width(34.dp))
            }

            // Equal-power Crossfader
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("A/C", color = AeColors.AccentCyan, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                Slider(
                    value = masterState.crossfader,
                    onValueChange = onCrossfaderChange,
                    valueRange = -1f..1f,
                    modifier = Modifier.weight(1f).height(26.dp),
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = AeColors.AccentIndigo,
                        inactiveTrackColor = AeColors.AccentCyan.copy(alpha = 0.5f)
                    )
                )
                Text("B/D", color = AeColors.AccentIndigo, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            }
        }
    }
}

@UnstableApi
@Composable
private fun DeckCard(
    deckId: DeckId,
    state: DeckState,
    viewModel: DjMixerViewModel,
    onLoadClick: () -> Unit
) {
    val accent = when (deckId) {
        DeckId.DECK_1 -> AeColors.AccentCyan
        DeckId.DECK_2 -> AeColors.AccentIndigo
        DeckId.DECK_3 -> AeColors.AccentEmerald
        DeckId.DECK_4 -> AeColors.AccentAmber
    }
    val item = state.currentItem
    val isVideo = item?.type == AeMediaType.VIDEO
    val showingVideo = isVideo && !state.isAudioOnlyMode

    AeGlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        borderColor = if (state.isPlaying) accent.copy(alpha = 0.8f) else AeColors.BorderGlass,
        contentPadding = 12.dp
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Header row: Deck badge + bus selector + Load / Unload
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(accent.copy(alpha = 0.2f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(deckId.label, color = accent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    Spacer(Modifier.width(8.dp))
                    // Crossfader side assignment chips
                    CrossfaderSide.entries.forEach { side ->
                        val selected = state.crossfaderSide == side
                        Box(
                            Modifier
                                .padding(end = 4.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (selected) accent.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.06f))
                                .aeTvFocusable(RoundedCornerShape(6.dp))
                                .clickable { viewModel.setCrossfaderSide(deckId, side) }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(side.shortLabel, color = if (selected) accent else AeColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isVideo) {
                        IconButton(onClick = { viewModel.toggleAudioOnly(deckId) }, modifier = Modifier.size(30.dp).aeTvFocusable(CircleShape)) {
                            Icon(
                                if (state.isAudioOnlyMode) Icons.Rounded.Headphones else Icons.Rounded.Videocam,
                                contentDescription = "Toggle Video/Audio",
                                tint = accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    IconButton(onClick = onLoadClick, modifier = Modifier.size(30.dp).aeTvFocusable(CircleShape)) {
                        Icon(Icons.Rounded.Add, contentDescription = "Load Media", tint = AeColors.TextPrimary, modifier = Modifier.size(20.dp))
                    }
                    if (item != null) {
                        IconButton(onClick = { viewModel.unloadDeck(deckId) }, modifier = Modifier.size(28.dp).aeTvFocusable(CircleShape)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Unload", tint = AeColors.TextMuted, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            if (item == null) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(82.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.04f))
                        .clickable(onClick = onLoadClick),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Load Audio or Video into ${deckId.label}", color = AeColors.TextSecondary, fontSize = 13.sp)
                    }
                }
            } else {
                // Live Video Preview (when video track enabled)
                if (showingVideo) {
                    val player = remember(deckId) { viewModel.playerFor(deckId) }
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                useController = false
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                layoutParams = FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                this.player = player
                            }
                        },
                        update = { view ->
                            if (view.player !== player) view.player = player
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.Black)
                    )
                }

                // Track info + effective output gain badge
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (isVideo && !state.isAudioOnlyMode) Icons.Rounded.Videocam else Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        item.title,
                        color = AeColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = 13.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "out ${(state.effectiveVolume * 100).toInt()}%",
                        color = accent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // Seek bar
                val safeDur = state.durationMs.coerceAtLeast(1L)
                Slider(
                    value = state.positionMs.coerceIn(0L, safeDur).toFloat(),
                    onValueChange = { viewModel.seekTo(deckId, it.toLong()) },
                    valueRange = 0f..safeDur.toFloat(),
                    modifier = Modifier.fillMaxWidth().height(20.dp),
                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatDuration(state.positionMs), color = AeColors.TextMuted, fontSize = 10.sp)
                    Text(formatDuration(state.durationMs), color = AeColors.TextMuted, fontSize = 10.sp)
                }

                // Deck transport controls
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { viewModel.nudge(deckId, -150L) }, modifier = Modifier.size(34.dp).aeTvFocusable(CircleShape)) {
                        Icon(Icons.Rounded.FastRewind, contentDescription = "Nudge Back", tint = AeColors.TextPrimary, modifier = Modifier.size(18.dp))
                    }
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(accent)
                            .aeTvFocusable(CircleShape)
                            .clickable { viewModel.togglePlayPause(deckId) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = Color(0xFF06131F),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    IconButton(onClick = { viewModel.nudge(deckId, 150L) }, modifier = Modifier.size(34.dp).aeTvFocusable(CircleShape)) {
                        Icon(Icons.Rounded.FastForward, contentDescription = "Nudge Forward", tint = AeColors.TextPrimary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { viewModel.toggleLoop(deckId) }, modifier = Modifier.size(34.dp).aeTvFocusable(CircleShape)) {
                        Icon(
                            Icons.Rounded.RepeatOne,
                            contentDescription = "Loop Deck",
                            tint = if (state.isLooping) accent else AeColors.TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = { viewModel.toggleMute(deckId) }, modifier = Modifier.size(34.dp).aeTvFocusable(CircleShape)) {
                        Icon(
                            if (state.isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "Mute Deck",
                            tint = if (state.isMuted) AeColors.AccentRose else AeColors.TextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Independent Volume & Pitch/Speed faders
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("VOL", color = AeColors.TextMuted, fontSize = 10.sp, modifier = Modifier.width(30.dp))
                    Slider(
                        value = state.volume,
                        onValueChange = { viewModel.setVolume(deckId, it) },
                        modifier = Modifier.weight(1f).height(20.dp),
                        colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                    )
                    Text("${(state.volume * 100).toInt()}%", color = AeColors.TextSecondary, fontSize = 10.sp, modifier = Modifier.width(32.dp))
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("SPD", color = AeColors.TextMuted, fontSize = 10.sp, modifier = Modifier.width(30.dp))
                    Slider(
                        value = state.playbackSpeed,
                        onValueChange = { viewModel.setSpeed(deckId, it) },
                        valueRange = 0.5f..2.0f,
                        modifier = Modifier.weight(1f).height(20.dp),
                        colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                    )
                    Text(
                        String.format(Locale.US, "%.2fx", state.playbackSpeed),
                        color = AeColors.TextSecondary,
                        fontSize = 10.sp,
                        modifier = Modifier.width(34.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DeckMediaPickerSheet(
    deckId: DeckId,
    mediaItems: List<AeMediaItem>,
    onSelect: (AeMediaItem) -> Unit,
    onPickExternal: () -> Unit,
    onDismiss: () -> Unit
) {
    var filter by remember { mutableStateOf("ALL") }
    val filtered = remember(mediaItems, filter) {
        when (filter) {
            "AUDIO" -> mediaItems.filter { it.type == AeMediaType.AUDIO }
            "VIDEO" -> mediaItems.filter { it.type == AeMediaType.VIDEO }
            else -> mediaItems
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AeColors.BackgroundMid
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Load into ${deckId.label}", color = AeColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                OutlinedButton(onClick = onPickExternal, shape = RoundedCornerShape(10.dp)) {
                    Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Pick File", fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("ALL", "AUDIO", "VIDEO").forEach { mode ->
                    FilterChip(selected = filter == mode, onClick = { filter = mode }, label = { Text(mode, fontSize = 11.sp) })
                }
            }
            Spacer(Modifier.height(8.dp))
            if (filtered.isEmpty()) {
                Text("No local media found. Tap Pick File to load any audio or video.", color = AeColors.TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(vertical = 18.dp))
            } else {
                LazyColumn(Modifier.heightIn(max = 340.dp)) {
                    items(filtered) { item ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelect(item) }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (item.type == AeMediaType.VIDEO) Icons.Rounded.Videocam else Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = AeColors.AccentCyan,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(item.title, color = AeColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                                Text(item.artist, color = AeColors.TextMuted, maxLines = 1, fontSize = 11.sp)
                            }
                            Text(formatDuration(item.durationMs), color = AeColors.TextSecondary, fontSize = 11.sp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SmallActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(AeColors.AccentCyan.copy(alpha = 0.16f))
            .aeTvFocusable(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = AeColors.AccentCyan, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, color = AeColors.AccentCyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}
