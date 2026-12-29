package com.ae.mediaplayer.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ae.mediaplayer.core.engine.model.AbLoopState
import com.ae.mediaplayer.core.engine.model.EqualizerState
import com.ae.mediaplayer.core.engine.model.TrackOption
import com.ae.mediaplayer.core.library.model.AeMediaItem
import com.ae.mediaplayer.core.library.model.AeMediaType
import com.ae.mediaplayer.core.ui.theme.AeColors
import com.ae.mediaplayer.core.ui.util.formatDuration
import java.util.Locale

enum class PlayerSheetType {
    SPEED,
    TRACKS,
    SLEEP_TIMER,
    AB_LOOP,
    EQUALIZER,
    QUEUE
}

@Composable
fun SpeedSheet(
    currentSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val presets = listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f, 4.0f)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AeColors.BackgroundMid
    ) {
        Column(Modifier.padding(20.dp)) {
            SheetHeader("Playback Speed", String.format(Locale.US, "%.2fx", currentSpeed), onDismiss)
            Spacer(Modifier.height(14.dp))
            Slider(
                value = currentSpeed,
                onValueChange = onSelectSpeed,
                valueRange = 0.25f..4.0f,
                colors = SliderDefaults.colors(
                    thumbColor = AeColors.AccentCyan,
                    activeTrackColor = AeColors.AccentCyan
                )
            )
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presets.forEach { speed ->
                    FilterChip(
                        selected = kotlin.math.abs(currentSpeed - speed) < 0.01f,
                        onClick = { onSelectSpeed(speed) },
                        label = { Text("${if (speed % 1f == 0f) speed.toInt() else speed}x") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AeColors.AccentCyan.copy(alpha = 0.22f),
                            selectedLabelColor = AeColors.AccentCyan
                        )
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
fun TracksAndSubtitlesSheet(
    audioTracks: List<TrackOption>,
    subtitleTracks: List<TrackOption>,
    subtitlesEnabled: Boolean,
    onSelectTrack: (TrackOption) -> Unit,
    onToggleSubtitlesDisabled: (Boolean) -> Unit,
    onPickExternalSubtitle: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AeColors.BackgroundMid
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            SheetHeader("Audio & Subtitles", null, onDismiss)
            Spacer(Modifier.height(12.dp))

            Text("Audio Tracks", color = AeColors.AccentCyan, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Spacer(Modifier.height(6.dp))
            if (audioTracks.isEmpty()) {
                Text("Default audio track", color = AeColors.TextSecondary, fontSize = 13.sp)
            } else {
                audioTracks.forEach { track ->
                    TrackRow(
                        label = track.label,
                        subtitle = track.language,
                        selected = track.isSelected,
                        onClick = { onSelectTrack(track) }
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Subtitles", color = AeColors.AccentCyan, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Enabled", color = AeColors.TextSecondary, fontSize = 12.sp)
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = subtitlesEnabled,
                        onCheckedChange = { onToggleSubtitlesDisabled(!it) },
                        colors = SwitchDefaults.colors(checkedThumbColor = AeColors.AccentCyan)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            if (subtitleTracks.isEmpty()) {
                Text("No embedded subtitles found", color = AeColors.TextSecondary, fontSize = 13.sp)
            } else {
                subtitleTracks.forEach { sub ->
                    TrackRow(
                        label = sub.label,
                        subtitle = sub.language,
                        selected = sub.isSelected && subtitlesEnabled,
                        onClick = { onSelectTrack(sub) }
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            OutlinedButton(
                onClick = {
                    onPickExternalSubtitle()
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Load External Subtitle (.srt / .vtt / .ass)")
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun TrackRow(
    label: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) AeColors.AccentCyan.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, color = if (selected) AeColors.AccentCyan else AeColors.TextPrimary, fontSize = 14.sp)
            if (subtitle.isNotBlank()) {
                Text(subtitle, color = AeColors.TextMuted, fontSize = 11.sp)
            }
        }
        if (selected) {
            Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = AeColors.AccentCyan)
        }
    }
}

@Composable
fun SleepTimerSheet(
    remainingMs: Long?,
    onStartTimer: (Int) -> Unit,
    onCancelTimer: () -> Unit,
    onDismiss: () -> Unit
) {
    val options = listOf(5, 10, 15, 30, 45, 60, 90, 120)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = AeColors.BackgroundMid
    ) {
        Column(Modifier.padding(20.dp)) {
            SheetHeader(
                title = "Sleep Timer",
                badge = remainingMs?.let { formatDuration(it) },
                onDismiss = onDismiss
            )
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                options.forEach { mins ->
                    FilterChip(
                        selected = false,
                        onClick = {
                            onStartTimer(mins)
                            onDismiss()
                        },
                        label = { Text("${mins}m") }
                    )
                }
            }
            if (remainingMs != null) {
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = {
                        onCancelTimer()
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AeColors.AccentRose),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Turn Off Timer", color = Color.White)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun AbLoopSheet(
    abLoop: AbLoopState,
    currentPosMs: Long,
    onSetA: () -> Unit,
    onSetB: () -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = AeColors.BackgroundMid
    ) {
        Column(Modifier.padding(20.dp)) {
            SheetHeader("A-B Loop", if (abLoop.isActive) "Active" else "Off", onDismiss)
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Point A", color = AeColors.TextSecondary, fontSize = 12.sp)
                    Text(
                        abLoop.startMs?.let(::formatDuration) ?: "--:--",
                        color = AeColors.AccentCyan,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    Button(onClick = onSetA, shape = RoundedCornerShape(12.dp)) {
                        Text("Set A (${formatDuration(currentPosMs)})", fontSize = 12.sp)
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Point B", color = AeColors.TextSecondary, fontSize = 12.sp)
                    Text(
                        abLoop.endMs?.let(::formatDuration) ?: "--:--",
                        color = AeColors.AccentIndigo,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    val loopStart = abLoop.startMs
                    Button(
                        onClick = onSetB,
                        enabled = loopStart != null && currentPosMs > (loopStart + 500L),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Set B (${formatDuration(currentPosMs)})", fontSize = 12.sp)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            OutlinedButton(
                onClick = {
                    onClear()
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.Repeat, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Clear A-B Loop")
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun EqualizerSheet(
    eqState: EqualizerState,
    onSetEnabled: (Boolean) -> Unit,
    onSelectPreset: (Int) -> Unit,
    onSetBandLevel: (Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AeColors.BackgroundMid
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = AeColors.AccentCyan)
                    Spacer(Modifier.width(8.dp))
                    Text("Equalizer", color = AeColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
                Switch(
                    checked = eqState.isEnabled,
                    onCheckedChange = onSetEnabled,
                    enabled = eqState.isSupported,
                    colors = SwitchDefaults.colors(checkedThumbColor = AeColors.AccentCyan)
                )
            }
            Spacer(Modifier.height(10.dp))

            if (!eqState.isSupported) {
                Text(
                    "Hardware AudioEffect Equalizer will attach automatically when playback starts on a supported audio session.",
                    color = AeColors.TextSecondary,
                    fontSize = 13.sp
                )
            } else {
                if (eqState.presetNames.isNotEmpty()) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        eqState.presetNames.forEachIndexed { idx, name ->
                            FilterChip(
                                selected = idx == eqState.currentPresetIndex,
                                onClick = { onSelectPreset(idx) },
                                label = { Text(name, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AeColors.AccentCyan.copy(alpha = 0.22f),
                                    selectedLabelColor = AeColors.AccentCyan
                                )
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                eqState.bands.forEach { band ->
                    val freqLabel = if (band.centerFreqHz >= 1000) {
                        "${band.centerFreqHz / 1000} kHz"
                    } else "${band.centerFreqHz} Hz"
                    val db = band.levelMb / 100f
                    Column(Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(freqLabel, color = AeColors.TextSecondary, fontSize = 12.sp)
                            Text(
                                String.format(Locale.US, "%+.1f dB", db),
                                color = AeColors.AccentCyan,
                                fontSize = 12.sp
                            )
                        }
                        Slider(
                            value = band.levelMb.toFloat(),
                            onValueChange = { onSetBandLevel(band.index, it.toInt()) },
                            valueRange = band.minLevelMb.toFloat()..band.maxLevelMb.toFloat(),
                            enabled = eqState.isEnabled,
                            colors = SliderDefaults.colors(
                                thumbColor = AeColors.AccentCyan,
                                activeTrackColor = AeColors.AccentIndigo
                            )
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun QueueSheet(
    queue: List<AeMediaItem>,
    currentIndex: Int,
    onJumpTo: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AeColors.BackgroundMid
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            SheetHeader("Up Next Queue", "${queue.size} items", onDismiss)
            Spacer(Modifier.height(10.dp))
            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                itemsIndexed(queue) { idx, item ->
                    val isCurrent = idx == currentIndex
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isCurrent) AeColors.AccentCyan.copy(alpha = 0.16f) else Color.Transparent)
                            .clickable {
                                onJumpTo(idx)
                                onDismiss()
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (item.type == AeMediaType.VIDEO) Icons.Rounded.Videocam else Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = if (isCurrent) AeColors.AccentCyan else AeColors.TextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                item.title,
                                color = if (isCurrent) AeColors.AccentCyan else AeColors.TextPrimary,
                                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontSize = 14.sp
                            )
                            Text(
                                item.artist,
                                color = AeColors.TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontSize = 12.sp
                            )
                        }
                        if (item.durationMs > 0L) {
                            Text(
                                formatDuration(item.durationMs),
                                color = AeColors.TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SheetHeader(title: String, badge: String?, onDismiss: () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = AeColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            if (badge != null) {
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(AeColors.AccentCyan.copy(alpha = 0.18f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(badge, color = AeColors.AccentCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        IconButton(onClick = onDismiss) {
            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = AeColors.TextSecondary)
        }
    }
}
