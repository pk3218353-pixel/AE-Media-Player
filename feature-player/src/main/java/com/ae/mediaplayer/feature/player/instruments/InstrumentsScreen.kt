package com.ae.mediaplayer.feature.player.instruments

import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import com.ae.mediaplayer.core.engine.audio.PianoSoundType
import com.ae.mediaplayer.core.engine.model.DeckId
import com.ae.mediaplayer.core.ui.components.aeTvFocusable
import com.ae.mediaplayer.core.ui.theme.AeColors

private fun pianoDeckColor(deckId: DeckId): Color = when (deckId) {
    DeckId.DECK_1 -> Color(0xFFEA580C)
    DeckId.DECK_2 -> Color(0xFF2563EB)
    DeckId.DECK_3 -> Color(0xFF0D9488)
    DeckId.DECK_4 -> Color(0xFFD97706)
}

/**
 * Full-landscape Acoustic Piano Workstation.
 * All controls sit on a single ultra-slim 34dp title bar with dropdown menus
 * so ~92% of the viewport belongs directly to the 25-key Piano & Pitch Wheel.
 */
@UnstableApi
@Composable
fun InstrumentsScreen(
    viewModel: InstrumentsViewModel,
    onBack: () -> Unit,
    onSentToDeck: () -> Unit,
    onShareSavedWav: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val activity = context as? Activity
    val accent = Color(state.pianoSound.accentHex)

    var pianoSoundMenuOpen by remember { mutableStateOf(false) }
    var octaveMenuOpen by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    val pulse = rememberInfiniteTransition(label = "pianoRecPulse")
    val recAlpha by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(600), RepeatMode.Reverse),
        label = "pianoRecAlpha"
    )

    BackHandler(onBack = onBack)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF090D16))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        // Single ultra-slim top title bar (Dropdowns -> maximum key height!)
        Row(
            Modifier
                .fillMaxWidth()
                .height(34.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(28.dp).aeTvFocusable(CircleShape)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(18.dp))
            }

            Text("PIANO", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp, letterSpacing = 0.8.sp)

            // Piano Voice Dropdown (6 acoustic-focused realistic piano types)
            Box {
                DropdownPill(
                    label = state.pianoSound.label,
                    accent = accent,
                    onClick = { pianoSoundMenuOpen = true }
                )
                DropdownMenu(
                    expanded = pianoSoundMenuOpen,
                    onDismissRequest = { pianoSoundMenuOpen = false },
                    containerColor = AeColors.BackgroundMid
                ) {
                    PianoSoundType.entries.forEach { sound ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    sound.label,
                                    color = if (sound == state.pianoSound) Color(sound.accentHex) else Color.White,
                                    fontWeight = if (sound == state.pianoSound) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            onClick = {
                                viewModel.setPianoSound(sound)
                                pianoSoundMenuOpen = false
                            }
                        )
                    }
                }
            }

            // Octave Range Dropdown
            Box {
                val octLabel = when (state.octave) {
                    2 -> "C2-4"
                    4 -> "C4-6"
                    else -> "C3-5"
                }
                DropdownPill(
                    label = octLabel,
                    accent = Color(0xFF94A3B8),
                    onClick = { octaveMenuOpen = true }
                )
                DropdownMenu(
                    expanded = octaveMenuOpen,
                    onDismissRequest = { octaveMenuOpen = false },
                    containerColor = AeColors.BackgroundMid
                ) {
                    listOf(2 to "C2 – C4 (Low)", 3 to "C3 – C5 (Mid)", 4 to "C4 – C6 (High)").forEach { (oct, lbl) ->
                        DropdownMenuItem(
                            text = { Text(lbl, color = Color.White) },
                            onClick = {
                                viewModel.setOctave(oct)
                                octaveMenuOpen = false
                            }
                        )
                    }
                }
            }

            // Sustain Pedal Toggle
            Box(
                Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (state.sustainPedal) Color(0xFF0D9488) else Color.White.copy(alpha = 0.08f))
                    .border(1.dp, if (state.sustainPedal) Color(0xFF14B8A6) else Color.Transparent, RoundedCornerShape(7.dp))
                    .clickable { viewModel.toggleSustainPedal() }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text("SUS", color = Color.White, fontWeight = FontWeight.Black, fontSize = 10.sp)
            }

            Spacer(Modifier.weight(1f))

            // REC
            Row(
                Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (state.isRecording) Color(0x44EF4444) else Color.White.copy(alpha = 0.08f))
                    .border(1.dp, if (state.isRecording) Color(0xFFEF4444) else Color.Transparent, RoundedCornerShape(7.dp))
                    .clickable { viewModel.toggleRecordPhrase() }
                    .padding(horizontal = 7.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    if (state.isRecording) Icons.Rounded.Stop else Icons.Rounded.FiberManualRecord,
                    contentDescription = "Record",
                    tint = Color(0xFFEF4444),
                    modifier = Modifier.size(12.dp).alpha(if (state.isRecording) recAlpha else 1f)
                )
                Spacer(Modifier.width(3.dp))
                Text(
                    if (state.isRecording) "${state.recordedCount}" else "REC",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp
                )
            }

            // SAVE WAV
            Box(
                Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(Color(0xFF0F766E))
                    .clickable(enabled = !state.isRendering) { viewModel.savePhraseWav() }
                    .padding(horizontal = 7.dp, vertical = 4.dp)
            ) {
                Text("SAVE", color = Color.White, fontWeight = FontWeight.Black, fontSize = 10.sp)
            }

            if (state.lastSavedUri != null) {
                Icon(
                    Icons.Rounded.Share,
                    contentDescription = "Share WAV",
                    tint = AeColors.AccentCyan,
                    modifier = Modifier.size(17.dp).clickable(onClick = onShareSavedWav)
                )
            }

            // Send directly to DJ Deck A / B / C / D
            DeckId.entries.forEach { d ->
                val dCol = pianoDeckColor(d)
                Box(
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(dCol.copy(alpha = 0.35f))
                        .border(1.dp, dCol, RoundedCornerShape(6.dp))
                        .clickable { viewModel.sendPhraseToDeck(d, onSentToDeck) }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Text(d.shortLabel, color = Color.White, fontWeight = FontWeight.Black, fontSize = 10.sp)
                }
            }

            if (state.recordedCount > 0) {
                Icon(
                    Icons.Rounded.DeleteOutline,
                    contentDescription = "Clear",
                    tint = AeColors.TextMuted,
                    modifier = Modifier.size(17.dp).clickable { viewModel.clearPhrase() }
                )
            }
        }

        // Transient status strip (only shows when active)
        state.statusMessage?.let { msg ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF14243A))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(msg, color = AeColors.AccentEmerald, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (state.lastSavedUri != null) {
                    Text("SHARE", color = AeColors.AccentCyan, fontWeight = FontWeight.Bold, fontSize = 10.sp, modifier = Modifier.clickable(onClick = onShareSavedWav).padding(horizontal = 6.dp))
                }
                Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = AeColors.TextMuted, modifier = Modifier.size(13.dp).clickable { viewModel.clearStatus() })
            }
        }

        // Full-height 25-key Piano + Pitch Bend Wheel
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF101624))
                .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                .padding(3.dp)
        ) {
            RealPianoKeyboard(
                soundType = state.pianoSound,
                octave = state.octave,
                wheelBendSemitones = state.wheelBendSemitones,
                onWheelBendChange = viewModel::setWheelBend,
                onNoteOn = viewModel::onPianoNoteOn,
                onPitchBend = viewModel::onPianoPitchBend,
                onNoteOff = viewModel::onPianoNoteOff
            )
        }
    }
}

@Composable
private fun DropdownPill(
    label: String,
    accent: Color,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(accent.copy(alpha = 0.22f))
            .border(1.dp, accent.copy(alpha = 0.8f), RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
            .padding(start = 8.dp, end = 3.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 10.sp, maxLines = 1)
        Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
    }
}
