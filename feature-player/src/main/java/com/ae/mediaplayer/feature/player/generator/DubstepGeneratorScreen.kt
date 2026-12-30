package com.ae.mediaplayer.feature.player.generator

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import com.ae.mediaplayer.core.engine.audio.DubstepEngineType
import com.ae.mediaplayer.core.engine.audio.DubstepLfoRate
import com.ae.mediaplayer.core.engine.audio.DubstepRootNote
import com.ae.mediaplayer.core.engine.model.DeckId
import com.ae.mediaplayer.core.ui.components.aeTvFocusable
import com.ae.mediaplayer.core.ui.theme.AeColors
import com.ae.mediaplayer.core.ui.util.formatDuration
import java.util.Locale

private fun genDeckColor(deckId: DeckId): Color = when (deckId) {
    DeckId.DECK_1 -> Color(0xFFEA580C)
    DeckId.DECK_2 -> Color(0xFF2563EB)
    DeckId.DECK_3 -> Color(0xFF0D9488)
    DeckId.DECK_4 -> Color(0xFFD97706)
}

@UnstableApi
@Composable
fun DubstepGeneratorScreen(
    viewModel: DubstepGeneratorViewModel,
    onBack: () -> Unit,
    onSentToDeck: () -> Unit,
    onShareSavedWav: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val patch = state.patch
    val accent = Color(patch.engine.accentHex)

    BackHandler(onBack = onBack)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF090D16))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.size(36.dp).aeTvFocusable(CircleShape)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Spacer(Modifier.width(6.dp))
                Column {
                    Text("DUBSTEP GENERATOR", color = Color.White, fontWeight = FontWeight.Black, fontSize = 16.sp, letterSpacing = 0.8.sp)
                    Text("100% original royalty-free DSP synth", color = AeColors.TextSecondary, fontSize = 10.sp)
                }
            }
            Row(
                Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.2f))
                    .border(1.dp, accent.copy(alpha = 0.8f), RoundedCornerShape(10.dp))
                    .aeTvFocusable(RoundedCornerShape(10.dp))
                    .clickable { viewModel.randomize() }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Casino, contentDescription = "Randomize", tint = accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("RANDOM", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            }
        }

        // Live PCM Waveform Preview Canvas
        Box(
            Modifier
                .fillMaxWidth()
                .height(106.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(accent.copy(alpha = 0.16f), Color(0xFF0E1525))
                    )
                )
                .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(patch.displayTitle(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${patch.bars} bars • ${formatDuration(patch.durationMs)}",
                        color = accent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                }
                Canvas(Modifier.fillMaxWidth().height(58.dp)) {
                    val peaks = state.waveformPeaks
                    if (peaks.isEmpty()) return@Canvas
                    val step = size.width / peaks.size
                    val midY = size.height / 2f
                    peaks.forEachIndexed { idx, peak ->
                        val h = (peak * size.height).coerceAtLeast(3f)
                        drawRoundRect(
                            color = if (idx % 2 == 0) accent else accent.copy(alpha = 0.72f),
                            topLeft = Offset(idx * step + 1f, midY - h / 2f),
                            size = Size((step - 2f).coerceAtLeast(1.4f), h),
                            cornerRadius = CornerRadius(2f, 2f)
                        )
                    }
                    drawLine(
                        color = Color.White.copy(alpha = 0.18f),
                        start = Offset(0f, midY),
                        end = Offset(size.width, midY),
                        strokeWidth = 1f
                    )
                }
            }
            if (state.isSynthesizing) {
                CircularProgressIndicator(
                    color = accent,
                    modifier = Modifier.size(28.dp).align(Alignment.Center),
                    strokeWidth = 3.dp
                )
            }
        }

        // Scrollable controls section (action bar remains pinned at bottom!)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. 8 Synth Engines
            Text("SYNTH ENGINE", color = AeColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DubstepEngineType.entries.forEach { engine ->
                    val selected = patch.engine == engine
                    val col = Color(engine.accentHex)
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) col else Color.White.copy(alpha = 0.07f))
                            .border(1.dp, if (selected) col else Color.White.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
                            .aeTvFocusable(RoundedCornerShape(10.dp))
                            .clickable { viewModel.setEngine(engine) }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            engine.label,
                            color = Color.White,
                            fontWeight = if (selected) FontWeight.Black else FontWeight.Medium,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            // 2. BPM + Bars Card
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF121928))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("BPM: ${patch.bpm}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        listOf(1, 2, 4, 8).forEach { bars ->
                            val sel = patch.bars == bars
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (sel) accent else Color.White.copy(alpha = 0.08f))
                                    .clickable { viewModel.setBars(bars) }
                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                            ) {
                                Text("${bars}B", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }
                        }
                    }
                }
                Slider(
                    value = patch.bpm.toFloat(),
                    onValueChange = { viewModel.setBpm(it.toInt()) },
                    valueRange = 80f..180f,
                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                )
            }

            // 3. Key / Root Note + LFO Wobble Rate
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF121928))
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("ROOT KEY", color = AeColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        DubstepRootNote.entries.forEach { note ->
                            val sel = patch.rootNote == note
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (sel) accent else Color.White.copy(alpha = 0.08f))
                                    .clickable { viewModel.setRootNote(note) }
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Text(note.label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }
                        }
                    }
                }

                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF121928))
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("LFO RATE", color = AeColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        DubstepLfoRate.entries.forEach { rate ->
                            val sel = patch.lfoRate == rate
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (sel) accent else Color.White.copy(alpha = 0.08f))
                                    .clickable { viewModel.setLfoRate(rate) }
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Text(rate.label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            // 4. Filter, Grit, Sub Bass, Echo sliders
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF121928))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SynthSlider("FILTER CUTOFF", patch.filterCutoff, accent, viewModel::setCutoff)
                SynthSlider("GRIT / DRIVE", patch.gritDrive, accent, viewModel::setGrit)
                SynthSlider("SUB BASS", patch.subLevel, accent, viewModel::setSubLevel)
                SynthSlider("DELAY / ECHO", patch.echoAmount / 0.75f, accent) { viewModel.setEcho(it * 0.75f) }
            }
        }

        // Status strip
        state.statusMessage?.let { msg ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF14243A))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(msg, color = AeColors.AccentEmerald, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (state.lastSavedUri != null) {
                    Text(
                        "SHARE",
                        color = AeColors.AccentCyan,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        modifier = Modifier.clickable(onClick = onShareSavedWav).padding(horizontal = 6.dp)
                    )
                }
                Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = AeColors.TextMuted, modifier = Modifier.size(14.dp).clickable { viewModel.clearStatus() })
            }
        }

        // Pinned Bottom Action Bar: PREVIEW | → A/B/C/D | SAVE WAV | SHARE
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF111724))
                .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(14.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = { viewModel.togglePreview() },
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).height(42.dp)
                ) {
                    Icon(if (state.isPreviewing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White)
                    Spacer(Modifier.width(4.dp))
                    Text(if (state.isPreviewing) "STOP" else "PREVIEW", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp)
                }
                Button(
                    onClick = { viewModel.saveWav() },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F766E)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).height(42.dp)
                ) {
                    Icon(Icons.Rounded.SaveAlt, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("SAVE WAV", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp)
                }
                if (state.lastSavedUri != null) {
                    IconButton(
                        onClick = onShareSavedWav,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(AeColors.AccentCyan.copy(alpha = 0.2f))
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share WAV", tint = AeColors.AccentCyan)
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("LOAD:", color = AeColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                DeckId.entries.forEach { d ->
                    val dCol = genDeckColor(d)
                    Box(
                        Modifier
                            .weight(1f)
                            .height(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(dCol.copy(alpha = 0.25f))
                            .border(1.dp, dCol, RoundedCornerShape(8.dp))
                            .aeTvFocusable(RoundedCornerShape(8.dp))
                            .clickable { viewModel.sendToDeck(d, onSentToDeck) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("→ ${d.shortLabel}", color = Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun SynthSlider(
    label: String,
    value: Float,
    accent: Color,
    onChange: (Float) -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = AeColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text(String.format(Locale.US, "%d%%", (value * 100).toInt()), color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = value.coerceIn(0f, 1f),
            onValueChange = onChange,
            modifier = Modifier.fillMaxWidth().height(20.dp),
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = accent,
                inactiveTrackColor = Color.White.copy(alpha = 0.14f)
            )
        )
    }
}
