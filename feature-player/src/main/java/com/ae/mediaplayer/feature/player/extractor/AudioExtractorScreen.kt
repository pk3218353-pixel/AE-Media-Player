package com.ae.mediaplayer.feature.player.extractor

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.media3.common.util.UnstableApi
import com.ae.mediaplayer.core.engine.audio.ExtractFormat
import com.ae.mediaplayer.core.engine.model.DeckId
import com.ae.mediaplayer.core.library.model.AeMediaItem
import com.ae.mediaplayer.core.ui.components.AeGlassCard
import com.ae.mediaplayer.core.ui.components.aeTvFocusable
import com.ae.mediaplayer.core.ui.theme.AeColors
import com.ae.mediaplayer.core.ui.util.formatDuration
import com.ae.mediaplayer.core.ui.util.formatFileSize

private fun extDeckColor(deckId: DeckId): Color = when (deckId) {
    DeckId.DECK_1 -> Color(0xFFEA580C)
    DeckId.DECK_2 -> Color(0xFF2563EB)
    DeckId.DECK_3 -> Color(0xFF0D9488)
    DeckId.DECK_4 -> Color(0xFFD97706)
}

@UnstableApi
@Composable
fun AudioExtractorScreen(
    viewModel: AudioExtractorViewModel,
    deviceVideos: List<AeMediaItem>,
    onBack: () -> Unit,
    onPlayExtracted: () -> Unit,
    onShareExtracted: (Uri, String) -> Unit,
    onSentToDeck: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    var showVideoPickerSheet by remember { mutableStateOf(false) }

    val systemPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.loadVideo(uri)
        }
    }

    BackHandler {
        if (state.isExtracting) viewModel.cancelExtraction() else onBack()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(AeColors.BackgroundGradient)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.aeTvFocusable(CircleShape)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Column(Modifier.weight(1f)) {
                Text("AUDIO EXTRACTOR", color = Color.White, fontWeight = FontWeight.Black, fontSize = 17.sp, letterSpacing = 0.8.sp)
                Text("Video → M4A (lossless) or WAV • Trim & Export", color = AeColors.TextSecondary, fontSize = 11.sp)
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Source Video Card
            AeGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Videocam, contentDescription = null, tint = AeColors.AccentCyan, modifier = Modifier.size(26.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (state.sourceUri != null) state.sourceTitle else "No video selected",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                if (state.durationMs > 0L) "Duration: ${formatDuration(state.durationMs)}" else "Pick a video from library or files",
                                color = AeColors.TextSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { showVideoPickerSheet = true },
                            colors = ButtonDefaults.buttonColors(containerColor = AeColors.AccentCyan),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Library Videos", color = Color(0xFF06131F), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { systemPicker.launch(arrayOf("video/*")) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Browse File", fontSize = 12.sp)
                        }
                    }
                }
            }

            if (state.isInspecting) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(color = AeColors.AccentCyan, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Scanning audio tracks...", color = AeColors.TextSecondary, fontSize = 13.sp)
                }
            }

            // 2. Audio Track Picker (multi-track video support)
            if (state.tracks.isNotEmpty()) {
                AeGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("AUDIO TRACK (${state.tracks.size})", color = AeColors.AccentCyan, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 1.sp)
                        state.tracks.forEachIndexed { idx, track ->
                            val selected = idx == state.selectedTrackIndex
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) AeColors.AccentCyan.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.04f))
                                    .border(1.dp, if (selected) AeColors.AccentCyan else Color.Transparent, RoundedCornerShape(10.dp))
                                    .clickable { viewModel.selectTrack(idx) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = if (selected) AeColors.AccentCyan else AeColors.TextMuted, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "Track ${idx + 1} • ${track.codecLabel}${if (track.language.isNotBlank()) " (${track.language})" else ""}",
                                        color = Color.White,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 13.sp
                                    )
                                    Text(
                                        "${track.sampleRate} Hz • ${track.channelCount}ch • ${formatDuration(track.durationMs)}",
                                        color = AeColors.TextSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Output Format Selector (M4A / WAV)
            AeGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("OUTPUT FORMAT", color = AeColors.AccentCyan, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 1.sp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ExtractFormat.entries.forEach { fmt ->
                            val selected = state.selectedFormat == fmt
                            Column(
                                Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) AeColors.AccentCyan.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.07f))
                                    .border(1.dp, if (selected) AeColors.AccentCyan else Color.Transparent, RoundedCornerShape(12.dp))
                                    .clickable { viewModel.selectFormat(fmt) }
                                    .padding(vertical = 12.dp, horizontal = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(fmt.label, color = Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp)
                                Text(
                                    fmt.description,
                                    color = if (selected) AeColors.AccentCyan else AeColors.TextMuted,
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }
                }
            }

            // 4. Trim Range Sliders (Start → End)
            if (state.durationMs > 0L) {
                val durF = state.durationMs.toFloat().coerceAtLeast(1f)
                AeGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "TRIM CLIP • ${formatDuration(state.trimLengthMs)}",
                                color = AeColors.AccentCyan,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                letterSpacing = 0.8.sp
                            )
                            TextButton(onClick = viewModel::resetTrimToFull) {
                                Text("Full Video", color = AeColors.AccentIndigo, fontSize = 11.sp)
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Start", color = AeColors.TextSecondary, fontSize = 11.sp)
                            Text(formatDuration(state.trimStartMs), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        Slider(
                            value = state.trimStartMs.toFloat().coerceIn(0f, durF),
                            onValueChange = { viewModel.setTrimStart(it.toLong()) },
                            valueRange = 0f..durF,
                            enabled = !state.isExtracting,
                            colors = SliderDefaults.colors(thumbColor = AeColors.AccentCyan, activeTrackColor = AeColors.AccentCyan)
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("End", color = AeColors.TextSecondary, fontSize = 11.sp)
                            Text(formatDuration(state.trimEndMs), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        Slider(
                            value = state.trimEndMs.toFloat().coerceIn(0f, durF),
                            onValueChange = { viewModel.setTrimEnd(it.toLong()) },
                            valueRange = 0f..durF,
                            enabled = !state.isExtracting,
                            colors = SliderDefaults.colors(thumbColor = AeColors.AccentIndigo, activeTrackColor = AeColors.AccentIndigo)
                        )
                    }
                }
            }

            // Status / Error message
            state.errorMessage?.let { err ->
                Text(err, color = AeColors.AccentRose, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
            state.statusMessage?.let { msg ->
                Text(msg, color = AeColors.AccentEmerald, fontSize = 12.sp)
            }

            // 5. Post-Export Result Card
            state.result?.let { res ->
                AeGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = AeColors.AccentEmerald
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = AeColors.AccentEmerald, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(res.fileName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${res.actualFormat.label} • ${formatFileSize(res.sizeBytes)} • Music/AE Media Player/Extracted",
                                    color = AeColors.TextSecondary,
                                    fontSize = 10.sp
                                )
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { viewModel.playExtracted(onPlayExtracted) },
                                colors = ButtonDefaults.buttonColors(containerColor = AeColors.AccentEmerald),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color(0xFF06131F), modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("PLAY", color = Color(0xFF06131F), fontWeight = FontWeight.Black, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = {
                                    val mime = if (res.actualFormat == ExtractFormat.M4A) "audio/mp4" else "audio/wav"
                                    onShareExtracted(res.uri, mime)
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("SHARE", fontSize = 12.sp)
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("DECK:", color = AeColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            DeckId.entries.forEach { d ->
                                val dCol = extDeckColor(d)
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .height(30.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(dCol.copy(alpha = 0.25f))
                                        .border(1.dp, dCol, RoundedCornerShape(7.dp))
                                        .clickable { viewModel.sendExtractedToDeck(d, onSentToDeck) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("→ ${d.shortLabel}", color = Color.White, fontWeight = FontWeight.Black, fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom Extract / Progress Action Bar
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (state.isExtracting) {
                LinearProgressIndicator(
                    progress = { state.progress },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                    color = AeColors.AccentCyan,
                    trackColor = Color.White.copy(alpha = 0.14f)
                )
            }
            Button(
                onClick = {
                    if (state.isExtracting) viewModel.cancelExtraction() else viewModel.startExtraction()
                },
                enabled = state.selectedTrack != null && !state.isInspecting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (state.isExtracting) AeColors.AccentRose else AeColors.AccentCyan
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Rounded.ContentCut, contentDescription = null, tint = if (state.isExtracting) Color.White else Color(0xFF06131F))
                Spacer(Modifier.width(8.dp))
                Text(
                    if (state.isExtracting) "CANCEL (${(state.progress * 100).toInt()}%)"
                    else "EXTRACT ${state.selectedFormat.label} AUDIO",
                    color = if (state.isExtracting) Color.White else Color(0xFF06131F),
                    fontWeight = FontWeight.Black,
                    fontSize = 14.sp
                )
            }
        }
    }

    if (showVideoPickerSheet) {
        ModalBottomSheet(
            onDismissRequest = { showVideoPickerSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = AeColors.BackgroundMid
        ) {
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Text("Select Video", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Spacer(Modifier.height(10.dp))
                if (deviceVideos.isEmpty()) {
                    Text("No videos found on device. Use Browse File instead.", color = AeColors.TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(vertical = 18.dp))
                } else {
                    LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(deviceVideos) { video ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        viewModel.loadVideo(Uri.parse(video.uriString), video.title)
                                        showVideoPickerSheet = false
                                    }
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Videocam, contentDescription = null, tint = AeColors.AccentCyan, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(video.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                                    Text(video.folderName, color = AeColors.TextMuted, fontSize = 11.sp)
                                }
                                Text(formatDuration(video.durationMs), color = AeColors.TextSecondary, fontSize = 11.sp)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}
