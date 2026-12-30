package com.ae.mediaplayer.feature.player.mixer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import com.ae.mediaplayer.core.engine.audio.DubstepSound
import com.ae.mediaplayer.core.engine.audio.StudioRecorderState
import com.ae.mediaplayer.core.engine.model.DeckId
import com.ae.mediaplayer.core.engine.model.DeckState
import com.ae.mediaplayer.core.engine.model.MasterMixerState
import com.ae.mediaplayer.core.library.model.AeMediaItem
import com.ae.mediaplayer.core.library.model.AeMediaType
import com.ae.mediaplayer.core.ui.components.aeTvFocusable
import com.ae.mediaplayer.core.ui.theme.AeColors
import com.ae.mediaplayer.core.ui.util.formatDuration
import java.util.Locale
import kotlin.math.abs

/**
 * CueCraft-inspired deck identity colors for unmistakable visual separation.
 */
private fun deckAccent(deckId: DeckId): Color = when (deckId) {
    DeckId.DECK_1 -> Color(0xFFEA580C) // Terracotta Orange (Deck A)
    DeckId.DECK_2 -> Color(0xFF2563EB) // Cobalt Blue (Deck B)
    DeckId.DECK_3 -> Color(0xFF0D9488) // Deep Teal (Deck C)
    DeckId.DECK_4 -> Color(0xFFD97706) // Warm Amber (Deck D)
}

/**
 * Zero-scroll DJ Deck UI (Audio-Only, inspired by CueCraft's phase/beatgrid bars, vinyl discs,
 * color-coded deck pills, and instant per-deck transitions).
 * - Tap ANY deck transition button (`TO A`, `TO B`, `TO C`, `TO D`) or its phase bar to smoothly
 *   transition from wherever the mix currently is over NOW / 10s / 20s / 30s.
 * - Tap `CUE` on any deck to play that deck while muted (silent preview).
 * - Always-visible bottom Dubstep FX buttons fire instantly across ALL playing decks.
 */
@UnstableApi
@Composable
fun AeDjMixerScreen(
    viewModel: DjMixerViewModel,
    availableMedia: List<AeMediaItem>,
    isExpanded: Boolean,
    onPickExternalFileForDeck: (DeckId) -> Unit,
    onRequestToggleMic: (Boolean) -> Unit,
    onRequestStartRecording: () -> Unit,
    onShareExportedTrack: () -> Unit,
    onOpenGenerator: () -> Unit,
    modifier: Modifier = Modifier
) {
    val masterState by viewModel.masterState.collectAsState()
    val studioState by viewModel.studioState.collectAsState()
    val deckCount by viewModel.deckCount.collectAsState()
    val dubstepSounds by viewModel.dubstepSounds.collectAsState()

    val deckA by viewModel.deckState(DeckId.DECK_1).collectAsState()
    val deckB by viewModel.deckState(DeckId.DECK_2).collectAsState()
    val deckC by viewModel.deckState(DeckId.DECK_3).collectAsState()
    val deckD by viewModel.deckState(DeckId.DECK_4).collectAsState()

    val activeDecks = if (deckCount >= 4) {
        listOf(deckA, deckB, deckC, deckD)
    } else {
        listOf(deckA, deckB)
    }

    var pickerDeck by remember { mutableStateOf<DeckId?>(null) }
    var showFxLoadSheet by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A0E17))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // 1. Studio Top Bar (2D/4D, Mic, Rec, Share, Global Sync/All/Stop)
        CueCraftTopBar(
            deckCount = deckCount,
            studioState = studioState,
            onSetDeckCount = viewModel::setDeckCount,
            onSync = viewModel::syncAllToDeckA,
            onPlayAll = viewModel::playAll,
            onStopAll = viewModel::pauseAll,
            onToggleMic = { onRequestToggleMic(!studioState.isMicEnabled) },
            onToggleRecord = {
                if (studioState.isRecording) viewModel.stopRecording() else onRequestStartRecording()
            },
            onShareExport = onShareExportedTrack
        )

        // Optional status notification strip
        studioState.statusMessage?.let { msg ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(7.dp))
                    .background(Color(0xFF14243A))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    msg,
                    color = AeColors.AccentEmerald,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (studioState.lastExportUri != null) {
                    Text(
                        "SHARE",
                        color = AeColors.AccentCyan,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        modifier = Modifier.clickable(onClick = onShareExportedTrack).padding(horizontal = 6.dp)
                    )
                }
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "Dismiss",
                    tint = AeColors.TextMuted,
                    modifier = Modifier.size(13.dp).clickable { viewModel.clearStudioStatus() }
                )
            }
        }

        // Optional Live Mic Studio strip
        AnimatedVisibility(visible = studioState.isMicEnabled) {
            MicStudioStrip(
                studioState = studioState,
                onGainChange = viewModel::setMicGain,
                onToggleTalkover = { viewModel.setTalkoverEnabled(!studioState.isTalkoverEnabled) },
                onToggleMonitor = { viewModel.setMicMonitorEnabled(!studioState.isMicMonitorEnabled) }
            )
        }

        // 2. Stacked Phase & Beatgrid Sync Bars (CueCraft-inspired; tap any bar to transition to that deck!)
        StackedPhaseBeatgrid(
            decks = activeDecks,
            activeFocusDeck = masterState.activeFocusDeck,
            transitionTargetDeck = masterState.transition.targetDeckId,
            onTapDeckTransition = { deckId -> viewModel.transitionToDeck(deckId) }
        )

        // 3. Individual Deck Transition Time & Target Strip (NOW / 10s / 20s / 30s + GO A/B/C/D)
        TransitionControlStrip(
            activeDecks = activeDecks,
            masterState = masterState,
            onSelectDuration = viewModel::setTransitionDurationSec,
            onTransitionToDeck = viewModel::transitionToDeck,
            onCancelTransition = viewModel::cancelTransition
        )

        // 4. ZERO-SCROLL Deck Area (adapts to Phone Portrait vs Tablet/Landscape/TV)
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val isWide = isExpanded || maxWidth > maxHeight
            if (isWide) {
                if (deckCount == 2) {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TabletDeckCard(deckA, viewModel, { pickerDeck = DeckId.DECK_1 }, Modifier.weight(1f).fillMaxHeight())
                        TabletDeckCard(deckB, viewModel, { pickerDeck = DeckId.DECK_2 }, Modifier.weight(1f).fillMaxHeight())
                    }
                } else {
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TabletDeckCard(deckA, viewModel, { pickerDeck = DeckId.DECK_1 }, Modifier.weight(1f).fillMaxHeight())
                            TabletDeckCard(deckB, viewModel, { pickerDeck = DeckId.DECK_2 }, Modifier.weight(1f).fillMaxHeight())
                        }
                        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TabletDeckCard(deckC, viewModel, { pickerDeck = DeckId.DECK_3 }, Modifier.weight(1f).fillMaxHeight())
                            TabletDeckCard(deckD, viewModel, { pickerDeck = DeckId.DECK_4 }, Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                }
            } else {
                // Portrait phone: CueCraft-style compact horizontal deck strips stacked with zero scroll
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    activeDecks.forEach { dState ->
                        PhoneDeckStrip(
                            state = dState,
                            isCompact4 = deckCount >= 4,
                            viewModel = viewModel,
                            onLoadClick = { pickerDeck = dState.deckId },
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        )
                    }
                }
            }
        }

        // 5. Master Volume Mini Strip
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(9.dp))
                .background(Color(0xFF121826))
                .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(9.dp))
                .padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                if (masterState.masterMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = "Master Mute",
                tint = if (masterState.masterMuted) AeColors.AccentRose else AeColors.AccentCyan,
                modifier = Modifier.size(16.dp).clickable { viewModel.toggleMasterMute() }
            )
            Spacer(Modifier.width(4.dp))
            Text("MST", color = AeColors.TextSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Slider(
                value = if (masterState.masterMuted) 0f else masterState.masterVolume,
                onValueChange = viewModel::setMasterVolume,
                modifier = Modifier.weight(1f).height(20.dp),
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = AeColors.AccentCyan,
                    inactiveTrackColor = Color.White.copy(alpha = 0.14f)
                )
            )
            Text(
                "${(masterState.masterVolume * 100).toInt()}%",
                color = AeColors.TextSecondary,
                fontSize = 9.sp,
                modifier = Modifier.width(30.dp)
            )
        }

        // 6. ALWAYS-VISIBLE Bottom Dubstep One-Shot Pad Bar (plays live over ALL decks!)
        BottomDubstepFxBar(
            sounds = dubstepSounds,
            isWide = isExpanded,
            onTriggerPad = viewModel::triggerDubstepPad,
            onOpenLoadSheet = { showFxLoadSheet = true },
            onOpenGenerator = onOpenGenerator
        )
    }

    pickerDeck?.let { targetDeck ->
        DeckAudioPickerSheet(
            deckId = targetDeck,
            mediaItems = availableMedia,
            dubstepSounds = dubstepSounds,
            onSelectMedia = { item ->
                viewModel.loadMedia(targetDeck, item)
                pickerDeck = null
            },
            onSelectDubstep = { sound ->
                viewModel.loadDubstepIntoDeck(targetDeck, sound)
                pickerDeck = null
            },
            onPickExternal = {
                pickerDeck = null
                onPickExternalFileForDeck(targetDeck)
            },
            onDismiss = { pickerDeck = null }
        )
    }

    if (showFxLoadSheet) {
        DubstepFxLoadSheet(
            sounds = dubstepSounds,
            deckCount = deckCount,
            onTriggerPad = viewModel::triggerDubstepPad,
            onLoadToDeck = { deckId, sound ->
                viewModel.loadDubstepIntoDeck(deckId, sound)
                showFxLoadSheet = false
            },
            onDismiss = { showFxLoadSheet = false }
        )
    }
}

@Composable
private fun CueCraftTopBar(
    deckCount: Int,
    studioState: StudioRecorderState,
    onSetDeckCount: (Int) -> Unit,
    onSync: () -> Unit,
    onPlayAll: () -> Unit,
    onStopAll: () -> Unit,
    onToggleMic: () -> Unit,
    onToggleRecord: () -> Unit,
    onShareExport: () -> Unit
) {
    val pulse = rememberInfiniteTransition(label = "recPulse")
    val recAlpha by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
        label = "recAlpha"
    )

    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(11.dp))
            .background(Color(0xFF131A29))
            .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(11.dp))
            .padding(horizontal = 7.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 2D / 4D Switcher
        Row(
            Modifier
                .clip(RoundedCornerShape(7.dp))
                .background(Color.White.copy(alpha = 0.07f))
                .padding(2.dp)
        ) {
            listOf(2, 4).forEach { count ->
                val active = deckCount == count
                Box(
                    Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (active) Color(0xFFEA580C) else Color.Transparent)
                        .aeTvFocusable(RoundedCornerShape(5.dp))
                        .clickable { onSetDeckCount(count) }
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        "${count}D",
                        color = if (active) Color.White else AeColors.TextSecondary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp
                    )
                }
            }
        }

        // Compact global actions
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            TinyPill(Icons.Rounded.PlayArrow, "ALL", Color(0xFF10B981), false, onPlayAll)
            TinyPill(Icons.Rounded.Pause, "STOP", Color(0xFFEF4444), false, onStopAll)
            TinyPill(Icons.Rounded.Sync, "SYNC", Color(0xFF38BDF8), false, onSync)
            TinyPill(
                if (studioState.isMicEnabled) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                "MIC",
                if (studioState.isMicEnabled) Color(0xFF34D399) else AeColors.TextSecondary,
                studioState.isMicEnabled,
                onToggleMic
            )
            Row(
                Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (studioState.isRecording) Color(0x44EF4444) else Color.White.copy(alpha = 0.08f))
                    .border(1.dp, if (studioState.isRecording) Color(0xFFEF4444) else Color.Transparent, RoundedCornerShape(7.dp))
                    .aeTvFocusable(RoundedCornerShape(7.dp))
                    .clickable(onClick = onToggleRecord)
                    .padding(horizontal = 7.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    if (studioState.isRecording) Icons.Rounded.Stop else Icons.Rounded.FiberManualRecord,
                    contentDescription = "Record",
                    tint = Color(0xFFEF4444),
                    modifier = Modifier.size(12.dp).alpha(if (studioState.isRecording) recAlpha else 1f)
                )
                Spacer(Modifier.width(3.dp))
                Text(
                    if (studioState.isRecording) formatDuration(studioState.elapsedMs) else "REC",
                    color = if (studioState.isRecording) Color(0xFFFCA5A5) else AeColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp
                )
            }
            if (studioState.lastExportUri != null && !studioState.isRecording) {
                Icon(
                    Icons.Rounded.Share,
                    contentDescription = "Share WAV",
                    tint = AeColors.AccentCyan,
                    modifier = Modifier.size(16.dp).clickable(onClick = onShareExport)
                )
            }
        }
    }
}

@Composable
private fun StackedPhaseBeatgrid(
    decks: List<DeckState>,
    activeFocusDeck: DeckId,
    transitionTargetDeck: DeckId?,
    onTapDeckTransition: (DeckId) -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF101622))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
            .padding(horizontal = 7.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        decks.forEach { d ->
            val accent = deckAccent(d.deckId)
            val isTarget = transitionTargetDeck == d.deckId
            val isFocus = activeFocusDeck == d.deckId
            val progress = if (d.durationMs > 0L) (d.positionMs.toFloat() / d.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
            val remain = if (d.durationMs > 0L) "-${formatDuration((d.durationMs - d.positionMs).coerceAtLeast(0L))}" else "--:--"

            Row(
                Modifier
                    .fillMaxWidth()
                    .height(if (decks.size <= 2) 22.dp else 16.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(if (isTarget || isFocus) accent.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.03f))
                    .clickable { onTapDeckTransition(d.deckId) }
                    .padding(horizontal = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    d.deckId.shortLabel,
                    color = accent,
                    fontWeight = FontWeight.Black,
                    fontSize = 10.sp,
                    modifier = Modifier.width(14.dp)
                )
                // Deterministic pseudo-waveform beatgrid canvas with live playhead
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(vertical = 2.dp, horizontal = 4.dp)
                ) {
                    val bars = 42
                    val step = size.width / bars
                    val seed = d.currentItem?.id?.hashCode() ?: (d.deckId.index + 1) * 17
                    for (i in 0 until bars) {
                        val frac = i.toFloat() / bars
                        val hNorm = if (d.currentItem == null) {
                            0.18f
                        } else {
                            0.25f + 0.72f * abs(kotlin.math.sin((i * 1.13 + seed * 0.19)))
                        }.toFloat()
                        val barH = size.height * hNorm
                        val y = (size.height - barH) / 2f
                        val color = when {
                            d.currentItem == null -> Color.White.copy(alpha = 0.12f)
                            frac <= progress -> accent
                            else -> accent.copy(alpha = 0.35f)
                        }
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(i * step + 0.8f, y),
                            size = Size((step - 1.8f).coerceAtLeast(1.2f), barH),
                            cornerRadius = CornerRadius(1.5f, 1.5f)
                        )
                    }
                    // Playhead line
                    val headX = size.width * progress
                    drawLine(
                        color = Color.White,
                        start = Offset(headX, 0f),
                        end = Offset(headX, size.height),
                        strokeWidth = 2.4f
                    )
                }
                Text(
                    remain,
                    color = if (d.isPlaying && !d.isMuted) Color.White else AeColors.TextMuted,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.width(34.dp)
                )
            }
        }
    }
}

@Composable
private fun TransitionControlStrip(
    activeDecks: List<DeckState>,
    masterState: MasterMixerState,
    onSelectDuration: (Int) -> Unit,
    onTransitionToDeck: (DeckId) -> Unit,
    onCancelTransition: () -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF131A29))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
            .padding(horizontal = 7.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (masterState.transition.isActive) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val targetColor = masterState.transition.targetDeckId?.let(::deckAccent) ?: AeColors.AccentCyan
                Text(
                    "FADING ${masterState.transition.directionLabel} (${masterState.transition.durationSec}s)",
                    color = targetColor,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp
                )
                Spacer(Modifier.width(6.dp))
                LinearProgressIndicator(
                    progress = { masterState.transition.progress },
                    modifier = Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp)),
                    color = targetColor,
                    trackColor = Color.White.copy(alpha = 0.14f)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "CANCEL",
                    color = Color(0xFFEF4444),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable(onClick = onCancelTransition)
                )
            }
        }

        // Row 1: Duration chips (NOW / 10s / 20s / 30s) + Target Deck buttons (TO A / TO B / TO C / TO D)
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                listOf(0 to "NOW", 3 to "3s", 5 to "5s", 8 to "8s").forEach { (sec, label) ->
                    val selected = masterState.transitionDurationSec == sec
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (selected) Color.White else Color.White.copy(alpha = 0.08f))
                            .aeTvFocusable(RoundedCornerShape(6.dp))
                            .clickable { onSelectDuration(sec) }
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    ) {
                        Text(
                            label,
                            color = if (selected) Color(0xFF0A0E17) else AeColors.TextSecondary,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                activeDecks.forEach { d ->
                    val accent = deckAccent(d.deckId)
                    val isActiveTarget = masterState.activeFocusDeck == d.deckId
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isActiveTarget) accent else accent.copy(alpha = 0.24f))
                            .border(1.dp, accent.copy(alpha = 0.85f), RoundedCornerShape(6.dp))
                            .aeTvFocusable(RoundedCornerShape(6.dp))
                            .clickable { onTransitionToDeck(d.deckId) }
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text(
                            "→${d.deckId.shortLabel}",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            }
        }
    }
}

@UnstableApi
@Composable
private fun TabletDeckCard(
    state: DeckState,
    viewModel: DjMixerViewModel,
    onLoadClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = deckAccent(state.deckId)
    val item = state.currentItem

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF131926))
            .border(
                width = if (state.isPlaying && !state.isMuted) 2.dp else 1.dp,
                color = if (state.isPlaying && !state.isMuted) accent else Color.White.copy(alpha = 0.09f),
                shape = RoundedCornerShape(14.dp)
            )
            .padding(10.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Header
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(accent)
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(state.deckId.label, color = Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp)
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    item?.title ?: "No track loaded",
                    color = if (item != null) Color.White else AeColors.TextMuted,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${(state.effectiveVolume * 100).toInt()}%",
                    color = accent,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(end = 6.dp)
                )
                Icon(Icons.Rounded.Add, contentDescription = "Load", tint = Color.White, modifier = Modifier.size(20.dp).clickable(onClick = onLoadClick))
                if (item != null) {
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Rounded.Close, contentDescription = "Unload", tint = AeColors.TextMuted, modifier = Modifier.size(18.dp).clickable { viewModel.unloadDeck(state.deckId) })
                }
            }
        }

        // Center: Vinyl Jog Wheel + Dual Sliders
        Row(
            Modifier.weight(1f).fillMaxWidth().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            VinylJogDisc(
                label = state.deckId.shortLabel,
                accent = accent,
                isSpinning = state.isPlaying,
                size = 76.dp,
                onClick = { if (item == null) onLoadClick() else viewModel.togglePlayPause(state.deckId) }
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                val safeDur = state.durationMs.coerceAtLeast(1L)
                Slider(
                    value = state.positionMs.coerceIn(0L, safeDur).toFloat(),
                    onValueChange = { viewModel.seekTo(state.deckId, it.toLong()) },
                    valueRange = 0f..safeDur.toFloat(),
                    enabled = item != null,
                    modifier = Modifier.fillMaxWidth().height(18.dp),
                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatDuration(state.positionMs), color = accent, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    Text(
                        if (state.isPlaying && state.isMuted) "CUE (MUTED)"
                        else if (state.isPlaying) "PLAYING"
                        else "READY",
                        color = if (state.isMuted && state.isPlaying) Color(0xFFFBBF24) else AeColors.TextMuted,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(formatDuration(state.durationMs), color = AeColors.TextMuted, fontSize = 9.sp)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("VOL ${(state.volume * 100).toInt()}%", color = AeColors.TextMuted, fontSize = 8.sp)
                        Slider(value = state.volume, onValueChange = { viewModel.setVolume(state.deckId, it) }, modifier = Modifier.height(16.dp), colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(String.format(Locale.US, "SPD %.2fx", state.playbackSpeed), color = AeColors.TextMuted, fontSize = 8.sp)
                        Slider(value = state.playbackSpeed, onValueChange = { viewModel.setSpeed(state.deckId, it) }, valueRange = 0.5f..2.0f, modifier = Modifier.height(16.dp), colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent))
                    }
                }
            }
        }

        // Bottom CueCraft Solid Action Row: [Play/Pause] [CUE (Play+Mute)] [GO <Deck>] [LOOP] [MUTE]
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .weight(1.3f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(accent)
                    .aeTvFocusable(RoundedCornerShape(9.dp))
                    .clickable { if (item == null) onLoadClick() else viewModel.togglePlayPause(state.deckId) },
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        when {
                            item == null -> "Load"
                            state.isPlaying -> "Playing"
                            else -> "Play ${state.deckId.shortLabel}"
                        },
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                }
            }
            Box(
                Modifier
                    .weight(0.95f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (state.isPlaying && state.isMuted) Color(0xFFD97706) else Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.6f), RoundedCornerShape(9.dp))
                    .aeTvFocusable(RoundedCornerShape(9.dp))
                    .clickable { viewModel.playCueMuted(state.deckId) },
                contentAlignment = Alignment.Center
            ) {
                Text("CUE", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 10.sp)
            }
            Box(
                Modifier
                    .weight(0.95f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(accent.copy(alpha = 0.28f))
                    .border(1.dp, accent, RoundedCornerShape(9.dp))
                    .aeTvFocusable(RoundedCornerShape(9.dp))
                    .clickable { viewModel.transitionToDeck(state.deckId) },
                contentAlignment = Alignment.Center
            ) {
                Text("TO ${state.deckId.shortLabel}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 10.sp)
            }
            IconButton(onClick = { viewModel.toggleLoop(state.deckId) }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.RepeatOne, contentDescription = "Loop", tint = if (state.isLooping) accent else AeColors.TextMuted, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = { viewModel.toggleMute(state.deckId) }, modifier = Modifier.size(32.dp)) {
                Icon(if (state.isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Mute", tint = if (state.isMuted) AeColors.AccentRose else Color.White, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@UnstableApi
@Composable
private fun PhoneDeckStrip(
    state: DeckState,
    isCompact4: Boolean,
    viewModel: DjMixerViewModel,
    onLoadClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = deckAccent(state.deckId)
    val item = state.currentItem

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF131926))
            .border(
                width = if (state.isPlaying && !state.isMuted) 1.6.dp else 1.dp,
                color = if (state.isPlaying && !state.isMuted) accent else Color.White.copy(alpha = 0.09f),
                shape = RoundedCornerShape(12.dp)
            )
            .padding(horizontal = 8.dp, vertical = if (isCompact4) 4.dp else 7.dp),
        verticalArrangement = Arrangement.SpaceEvenly
    ) {
        // Row 1: Spinning disc + Track Title + Mute / Loop / Load / Unload
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            VinylJogDisc(
                label = state.deckId.shortLabel,
                accent = accent,
                isSpinning = state.isPlaying,
                size = if (isCompact4) 34.dp else 48.dp,
                onClick = { if (item == null) onLoadClick() else viewModel.togglePlayPause(state.deckId) }
            )
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        item?.title ?: "Tap + to load audio",
                        color = if (item != null) Color.White else AeColors.TextMuted,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = if (isCompact4) 11.sp else 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        if (item != null) "${(state.effectiveVolume * 100).toInt()}%" else "",
                        color = accent,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                }
                if (item != null) {
                    val safeDur = state.durationMs.coerceAtLeast(1L)
                    Slider(
                        value = state.positionMs.coerceIn(0L, safeDur).toFloat(),
                        onValueChange = { viewModel.seekTo(state.deckId, it.toLong()) },
                        valueRange = 0f..safeDur.toFloat(),
                        modifier = Modifier.fillMaxWidth().height(if (isCompact4) 14.dp else 18.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = accent,
                            activeTrackColor = accent,
                            inactiveTrackColor = Color.White.copy(alpha = 0.14f)
                        )
                    )
                }
            }
            Spacer(Modifier.width(6.dp))
            // Big CueCraft Play/Pause circular button
            Box(
                Modifier
                    .size(if (isCompact4) 32.dp else 40.dp)
                    .clip(CircleShape)
                    .background(accent)
                    .aeTvFocusable(CircleShape)
                    .clickable { if (item == null) onLoadClick() else viewModel.togglePlayPause(state.deckId) },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (item == null) Icons.Rounded.Add else if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "Play/Pause",
                    tint = Color.White,
                    modifier = Modifier.size(if (isCompact4) 18.dp else 22.dp)
                )
            }
        }

        // Row 2: [TO <Deck>] [CUE (Play+Mute)] [LOOP] [MUTE] [+] [×] + Vol slider
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(accent.copy(alpha = 0.28f))
                    .border(1.dp, accent, RoundedCornerShape(6.dp))
                    .clickable { viewModel.transitionToDeck(state.deckId) }
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text("TO ${state.deckId.shortLabel}", color = Color.White, fontWeight = FontWeight.Black, fontSize = 9.sp)
            }
            Box(
                Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (state.isPlaying && state.isMuted) Color(0xFFD97706) else Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                    .clickable { viewModel.playCueMuted(state.deckId) }
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text("CUE", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 9.sp)
            }
            Icon(
                Icons.Rounded.RepeatOne,
                contentDescription = "Loop",
                tint = if (state.isLooping) accent else AeColors.TextMuted,
                modifier = Modifier.size(16.dp).clickable { viewModel.toggleLoop(state.deckId) }
            )
            Icon(
                if (state.isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = "Mute",
                tint = if (state.isMuted) AeColors.AccentRose else Color.White,
                modifier = Modifier.size(16.dp).clickable { viewModel.toggleMute(state.deckId) }
            )
            Slider(
                value = state.volume,
                onValueChange = { viewModel.setVolume(state.deckId, it) },
                modifier = Modifier.weight(1f).height(14.dp),
                colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
            )
            Icon(
                Icons.Rounded.Add,
                contentDescription = "Load",
                tint = AeColors.TextSecondary,
                modifier = Modifier.size(16.dp).clickable(onClick = onLoadClick)
            )
            if (item != null) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "Unload",
                    tint = AeColors.TextMuted,
                    modifier = Modifier.size(14.dp).clickable { viewModel.unloadDeck(state.deckId) }
                )
            }
        }

        // Extra Speed row only in spacious 2-Deck portrait mode
        if (!isCompact4 && item != null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(formatDuration(state.positionMs), color = accent, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(8.dp))
                Text(String.format(Locale.US, "SPD %.2fx", state.playbackSpeed), color = AeColors.TextMuted, fontSize = 9.sp)
                Slider(
                    value = state.playbackSpeed,
                    onValueChange = { viewModel.setSpeed(state.deckId, it) },
                    valueRange = 0.5f..2.0f,
                    modifier = Modifier.weight(1f).height(14.dp),
                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                )
                Text(formatDuration(state.durationMs), color = AeColors.TextMuted, fontSize = 9.sp)
            }
        }
    }
}

@Composable
private fun VinylJogDisc(
    label: String,
    accent: Color,
    isSpinning: Boolean,
    size: Dp,
    onClick: () -> Unit
) {
    val spinTransition = rememberInfiniteTransition(label = "vinylSpin")
    val angle by spinTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2800, easing = LinearEasing), RepeatMode.Restart),
        label = "vinylAngle"
    )
    Box(
        modifier = Modifier
            .size(size)
            .rotate(if (isSpinning) angle else 0f)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    listOf(Color(0xFF0A0A0C), Color(0xFF23252A), Color(0xFF0D0F14))
                )
            )
            .border(2.dp, if (isSpinning) accent else Color.White.copy(alpha = 0.2f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .size(size * 0.42f)
                .clip(CircleShape)
                .background(accent),
            contentAlignment = Alignment.Center
        ) {
            Text(label, color = Color.White, fontWeight = FontWeight.Black, fontSize = (size.value * 0.22f).sp)
        }
    }
}

/**
 * Always-visible Dubstep FX pad buttons pinned at the bottom of the DJ Studio.
 * Single tap plays instantly over ALL active decks; long-press (or LOAD) assigns to a deck.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BottomDubstepFxBar(
    sounds: List<DubstepSound>,
    isWide: Boolean,
    onTriggerPad: (String) -> Unit,
    onOpenLoadSheet: () -> Unit,
    onOpenGenerator: () -> Unit
) {
    val itemsToShow = sounds.take(8)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF101622))
            .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(10.dp))
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(4.dp))
                Text("DUBSTEP FX — TAP TO PLAY ALL", color = AeColors.TextSecondary, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.7.sp)
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xFFEA580C))
                        .aeTvFocusable(RoundedCornerShape(5.dp))
                        .clickable(onClick = onOpenGenerator)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text("GEN", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Black)
                }
            }
            Text(
                "LOAD TO DECK",
                color = Color(0xFF38BDF8),
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable(onClick = onOpenLoadSheet)
            )
        }
        if (itemsToShow.isEmpty()) {
            Text("Preparing synth pads...", color = AeColors.TextMuted, fontSize = 9.sp)
        } else if (isWide) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                itemsToShow.forEach { sound ->
                    FxPadButton(sound, onTriggerPad, onOpenLoadSheet, Modifier.weight(1f))
                }
            }
        } else {
            // 2 compact rows of 4 pads — huge touch targets, zero scroll!
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                itemsToShow.take(4).forEach { sound ->
                    FxPadButton(sound, onTriggerPad, onOpenLoadSheet, Modifier.weight(1f))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                itemsToShow.drop(4).take(4).forEach { sound ->
                    FxPadButton(sound, onTriggerPad, onOpenLoadSheet, Modifier.weight(1f))
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FxPadButton(
    sound: DubstepSound,
    onTriggerPad: (String) -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier
) {
    val color = Color(sound.accentHex)
    val shortName = when (sound.id) {
        "wobble_140" -> "WOBBLE"
        "sub_drop" -> "SUB DROP"
        "riser" -> "RISER"
        "airhorn" -> "HORN"
        "drums_140" -> "DRUMS"
        "growl_stab" -> "GROWL"
        "reese_drone" -> "REESE"
        "vinyl_brake" -> "BRAKE"
        else -> sound.name.uppercase(Locale.US)
    }
    Box(
        modifier = modifier
            .height(26.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(color.copy(alpha = 0.22f))
            .border(1.dp, color.copy(alpha = 0.72f), RoundedCornerShape(7.dp))
            .aeTvFocusable(RoundedCornerShape(7.dp))
            .combinedClickable(
                onClick = { onTriggerPad(sound.id) },
                onLongClick = onLongPress
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            shortName,
            color = Color.White,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1
        )
    }
}

@Composable
private fun MicStudioStrip(
    studioState: StudioRecorderState,
    onGainChange: (Float) -> Unit,
    onToggleTalkover: () -> Unit,
    onToggleMonitor: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(Color(0xFF0E212B))
            .border(1.dp, AeColors.AccentEmerald.copy(alpha = 0.45f), RoundedCornerShape(9.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(Icons.Rounded.Mic, contentDescription = null, tint = AeColors.AccentEmerald, modifier = Modifier.size(13.dp))
        LinearProgressIndicator(
            progress = { studioState.micLevel },
            modifier = Modifier.width(46.dp).height(6.dp).clip(RoundedCornerShape(3.dp)),
            color = if (studioState.micLevel > 0.8f) Color(0xFFEF4444) else AeColors.AccentEmerald,
            trackColor = Color.White.copy(alpha = 0.14f)
        )
        Slider(
            value = studioState.micGain,
            onValueChange = onGainChange,
            valueRange = 0f..2.2f,
            modifier = Modifier.weight(1f).height(18.dp),
            colors = SliderDefaults.colors(thumbColor = AeColors.AccentEmerald, activeTrackColor = AeColors.AccentEmerald)
        )
        TinyPill(
            Icons.Rounded.Headphones,
            "MON",
            if (studioState.isMicMonitorEnabled) AeColors.AccentCyan else AeColors.TextMuted,
            studioState.isMicMonitorEnabled,
            onToggleMonitor
        )
        TinyPill(
            Icons.AutoMirrored.Rounded.VolumeUp,
            "DUCK",
            if (studioState.isTalkoverEnabled) AeColors.AccentAmber else AeColors.TextMuted,
            studioState.isTalkoverEnabled,
            onToggleTalkover
        )
    }
}

@Composable
private fun DubstepFxLoadSheet(
    sounds: List<DubstepSound>,
    deckCount: Int,
    onTriggerPad: (String) -> Unit,
    onLoadToDeck: (DeckId, DubstepSound) -> Unit,
    onDismiss: () -> Unit
) {
    val activeDecks = if (deckCount >= 4) DeckId.entries else listOf(DeckId.DECK_1, DeckId.DECK_2)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AeColors.BackgroundMid
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Text("Load Dubstep Loop into Deck", color = AeColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Spacer(Modifier.height(10.dp))
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.heightIn(max = 380.dp)
            ) {
                items(sounds, key = { it.id }) { sound ->
                    val color = Color(sound.accentHex)
                    Column(
                        Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(color.copy(alpha = 0.14f))
                            .border(1.dp, color.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                            .clickable { onTriggerPad(sound.id) }
                            .padding(10.dp)
                    ) {
                        Text(sound.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                        Text(sound.tag, color = color, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            activeDecks.forEach { d ->
                                val dCol = deckAccent(d)
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(dCol)
                                        .clickable { onLoadToDeck(d, sound) }
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    Text(d.shortLabel, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun DeckAudioPickerSheet(
    deckId: DeckId,
    mediaItems: List<AeMediaItem>,
    dubstepSounds: List<DubstepSound>,
    onSelectMedia: (AeMediaItem) -> Unit,
    onSelectDubstep: (DubstepSound) -> Unit,
    onPickExternal: () -> Unit,
    onDismiss: () -> Unit
) {
    var filter by remember { mutableStateOf("AUDIO") }
    val filtered = remember(mediaItems, filter) {
        when (filter) {
            "AUDIO" -> mediaItems.filter { it.type == AeMediaType.AUDIO }
            "VIDEO→AUD" -> mediaItems.filter { it.type == AeMediaType.VIDEO }
            else -> emptyList()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AeColors.BackgroundMid
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Load Audio → ${deckId.label}", color = AeColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                OutlinedButton(onClick = onPickExternal, shape = RoundedCornerShape(10.dp)) {
                    Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("File", fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("AUDIO", "VIDEO→AUD", "DUBSTEP").forEach { mode ->
                    FilterChip(selected = filter == mode, onClick = { filter = mode }, label = { Text(mode, fontSize = 11.sp) })
                }
            }
            Spacer(Modifier.height(8.dp))
            LazyColumn(Modifier.heightIn(max = 320.dp)) {
                if (filter == "DUBSTEP") {
                    items(dubstepSounds) { sound ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectDubstep(sound) }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = Color(sound.accentHex), modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(sound.name, color = AeColors.TextPrimary, fontSize = 14.sp)
                                Text("Built-in Dubstep Synth • ${sound.tag}", color = AeColors.TextMuted, fontSize = 11.sp)
                            }
                            Text(formatDuration(sound.durationMs), color = AeColors.TextSecondary, fontSize = 11.sp)
                        }
                    }
                } else if (filtered.isEmpty()) {
                    item {
                        Text("No files here yet. Try File or DUBSTEP tab.", color = AeColors.TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(vertical = 18.dp))
                    }
                } else {
                    items(filtered) { item ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectMedia(item) }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (item.type == AeMediaType.VIDEO) Icons.Rounded.Videocam else Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = deckAccent(deckId),
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(item.title, color = AeColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                                Text(
                                    if (item.type == AeMediaType.VIDEO) "Loads as audio only • ${item.artist}" else item.artist,
                                    color = AeColors.TextMuted,
                                    maxLines = 1,
                                    fontSize = 11.sp
                                )
                            }
                            Text(formatDuration(item.durationMs), color = AeColors.TextSecondary, fontSize = 11.sp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun TinyPill(
    icon: ImageVector,
    label: String,
    tint: Color,
    active: Boolean,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (active) tint.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.06f))
            .aeTvFocusable(RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(12.dp))
        Spacer(Modifier.width(2.dp))
        Text(label, color = tint, fontWeight = FontWeight.Bold, fontSize = 9.sp)
    }
}
