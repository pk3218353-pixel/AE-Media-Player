package com.ae.mediaplayer.feature.player.instruments

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ae.mediaplayer.core.engine.audio.PianoSoundType
import com.ae.mediaplayer.core.ui.theme.AeColors

private data class PianoKeySpec(
    val midiOffset: Int,
    val label: String,
    val isBlack: Boolean,
    val whiteSlot: Int
)

private val TWO_OCTAVE_KEYS: List<PianoKeySpec> = buildList {
    val whiteNames = listOf("C", "D", "E", "F", "G", "A", "B")
    val whiteOffsets = listOf(0, 2, 4, 5, 7, 9, 11)
    for (oct in 0..1) {
        whiteNames.forEachIndexed { idx, name ->
            add(PianoKeySpec(oct * 12 + whiteOffsets[idx], name, isBlack = false, whiteSlot = oct * 7 + idx))
        }
    }
    add(PianoKeySpec(24, "C+", isBlack = false, whiteSlot = 14))

    val blackSpecs = listOf(1 to 0, 3 to 1, 6 to 3, 8 to 4, 10 to 5)
    for (oct in 0..1) {
        blackSpecs.forEach { (semi, slot) ->
            add(PianoKeySpec(oct * 12 + semi, "", isBlack = true, whiteSlot = oct * 7 + slot))
        }
    }
}

private const val TOTAL_WHITE_KEYS = 15

/**
 * Full-height 25-key 2-octave multi-touch Piano + spring-back Pitch Bend Wheel.
 * Controls live in the slim top title bar so the keys get maximum playable screen height.
 */
@Composable
fun RealPianoKeyboard(
    soundType: PianoSoundType,
    octave: Int,
    wheelBendSemitones: Float,
    onWheelBendChange: (Float) -> Unit,
    onNoteOn: (pointerId: Int, midiNote: Int) -> Unit,
    onPitchBend: (pointerId: Int, semitones: Float) -> Unit,
    onNoteOff: (pointerId: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val baseMidi = (octave + 1) * 12
    val accent = Color(soundType.accentHex)
    val activePointerNotes = remember { mutableStateMapOf<Int, Int>() }
    val pointerStartY = remember { mutableStateMapOf<Int, Float>() }
    val labelPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#334155")
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
    }

    Row(
        modifier = modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Left spring-back Pitch Bend Wheel (±3.0 semitones globally)
        PitchBendWheel(
            valueSemitones = wheelBendSemitones,
            accent = accent,
            onBendChange = onWheelBendChange,
            modifier = Modifier.width(44.dp).fillMaxHeight()
        )

        // Full 25-key multi-touch keyboard (Horizontal GLIDE + Vertical per-key BEND simultaneously!)
        val pressedNotes = activePointerNotes.values.toSet()

        Canvas(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(10.dp))
                .pointerInput(baseMidi) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)

                            event.changes.forEach { change ->
                                val pid = change.id.value.toInt()
                                val pos = change.position
                                if (change.pressed) {
                                    val hitMidi = hitTestTwoOctaveKey(pos, w, h, baseMidi)
                                    val prevMidi = activePointerNotes[pid]
                                    if (prevMidi == null) {
                                        if (hitMidi != null) {
                                            activePointerNotes[pid] = hitMidi
                                            pointerStartY[pid] = pos.y
                                            onNoteOn(pid, hitMidi)
                                        }
                                    } else {
                                        if (hitMidi != null && hitMidi != prevMidi) {
                                            onNoteOff(pid)
                                            activePointerNotes[pid] = hitMidi
                                            pointerStartY[pid] = pos.y
                                            onNoteOn(pid, hitMidi)
                                        } else {
                                            val startY = pointerStartY[pid] ?: pos.y
                                            val bendSemi = ((startY - pos.y) / (h * 0.45f) * 2.0f).coerceIn(-2.0f, 2.0f)
                                            onPitchBend(pid, bendSemi)
                                        }
                                    }
                                    change.consume()
                                } else {
                                    if (activePointerNotes.remove(pid) != null) {
                                        pointerStartY.remove(pid)
                                        onNoteOff(pid)
                                    }
                                    change.consume()
                                }
                            }
                        }
                    }
                }
        ) {
            val w = size.width
            val h = size.height
            val whiteW = w / TOTAL_WHITE_KEYS.toFloat()
            val blackW = whiteW * 0.64f
            val blackH = h * 0.57f
            labelPaint.textSize = (whiteW * 0.34f).coerceIn(18f, 36f)

            // 15 White Ivory Keys + Note Labels
            TWO_OCTAVE_KEYS.filter { !it.isBlack }.forEach { key ->
                val x = key.whiteSlot * whiteW
                val isDown = pressedNotes.contains(baseMidi + key.midiOffset)
                val brush = if (isDown) {
                    Brush.verticalGradient(listOf(accent.copy(alpha = 0.55f), accent))
                } else {
                    Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFE2E8F0)))
                }
                drawRoundRect(
                    brush = brush,
                    topLeft = Offset(x + 1f, 0f),
                    size = Size(whiteW - 2f, h),
                    cornerRadius = CornerRadius(8f, 8f)
                )
                drawRoundRect(
                    color = if (isDown) accent else Color(0xFF475569),
                    topLeft = Offset(x + 1f, 0f),
                    size = Size(whiteW - 2f, h),
                    cornerRadius = CornerRadius(8f, 8f),
                    style = Stroke(width = if (isDown) 3f else 1.2f)
                )
                labelPaint.color = if (isDown) android.graphics.Color.WHITE else android.graphics.Color.parseColor("#334155")
                drawContext.canvas.nativeCanvas.drawText(
                    key.label,
                    x + whiteW / 2f,
                    h - 14f,
                    labelPaint
                )
            }

            // 10 Raised Black Ebony Keys
            TWO_OCTAVE_KEYS.filter { it.isBlack }.forEach { key ->
                val x = (key.whiteSlot + 1) * whiteW - (blackW / 2f)
                val isDown = pressedNotes.contains(baseMidi + key.midiOffset)
                val brush = if (isDown) {
                    Brush.verticalGradient(listOf(accent, Color(0xFFEA580C)))
                } else {
                    Brush.verticalGradient(listOf(Color(0xFF334155), Color(0xFF090D16)))
                }
                drawRoundRect(
                    brush = brush,
                    topLeft = Offset(x, 0f),
                    size = Size(blackW, blackH),
                    cornerRadius = CornerRadius(7f, 7f)
                )
                drawRoundRect(
                    color = if (isDown) Color.White else Color(0xFF64748B),
                    topLeft = Offset(x, 0f),
                    size = Size(blackW, blackH),
                    cornerRadius = CornerRadius(7f, 7f),
                    style = Stroke(width = 1.6f)
                )
            }
        }
    }
}

@Composable
private fun PitchBendWheel(
    valueSemitones: Float,
    accent: Color,
    onBendChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF131B2C))
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .padding(vertical = 6.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text("BEND", color = accent, fontSize = 8.sp, fontWeight = FontWeight.Black)
        Canvas(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 4.dp, horizontal = 6.dp)
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragEnd = { onBendChange(0f) },
                        onDragCancel = { onBendChange(0f) },
                        onVerticalDrag = { change, _ ->
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val normalized = (1f - (change.position.y / h) * 2f).coerceIn(-1f, 1f)
                            onBendChange(normalized * 3.0f)
                            change.consume()
                        }
                    )
                }
        ) {
            val w = size.width
            val h = size.height
            drawRoundRect(
                color = Color(0xFF070B14),
                topLeft = Offset(0f, 0f),
                size = Size(w, h),
                cornerRadius = CornerRadius(10f, 10f)
            )
            drawLine(
                color = Color.White.copy(alpha = 0.35f),
                start = Offset(0f, h / 2f),
                end = Offset(w, h / 2f),
                strokeWidth = 2f
            )
            val norm = (valueSemitones / 3.0f).coerceIn(-1f, 1f)
            val thumbY = (h / 2f) - (norm * (h / 2f - 14f))
            drawRoundRect(
                color = accent,
                topLeft = Offset(2f, thumbY - 11f),
                size = Size(w - 4f, 22f),
                cornerRadius = CornerRadius(6f, 6f)
            )
            drawLine(
                color = Color.White,
                start = Offset(5f, thumbY),
                end = Offset(w - 5f, thumbY),
                strokeWidth = 2.5f
            )
        }
        Text("±3", color = AeColors.TextMuted, fontSize = 8.sp, fontWeight = FontWeight.Bold)
    }
}

private fun hitTestTwoOctaveKey(pos: Offset, width: Float, height: Float, baseMidi: Int): Int? {
    if (pos.x < 0f || pos.x > width || pos.y < 0f || pos.y > height) return null
    val whiteW = width / TOTAL_WHITE_KEYS.toFloat()
    val blackW = whiteW * 0.64f
    val blackH = height * 0.57f

    if (pos.y <= blackH) {
        TWO_OCTAVE_KEYS.filter { it.isBlack }.forEach { key ->
            val x = (key.whiteSlot + 1) * whiteW - (blackW / 2f)
            if (pos.x >= x && pos.x <= x + blackW) {
                return baseMidi + key.midiOffset
            }
        }
    }
    val whiteIdx = (pos.x / whiteW).toInt().coerceIn(0, TOTAL_WHITE_KEYS - 1)
    val whiteKey = TWO_OCTAVE_KEYS.firstOrNull { !it.isBlack && it.whiteSlot == whiteIdx }
    return whiteKey?.let { baseMidi + it.midiOffset }
}
