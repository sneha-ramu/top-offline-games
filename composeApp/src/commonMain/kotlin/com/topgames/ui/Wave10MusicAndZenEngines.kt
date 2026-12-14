package com.topgames.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.VaultGame
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// ==================== WAVE 10 ENGINE 26: PLAYABLE MUSIC INSTRUMENTS & 8-STEP BEAT SEQUENCER ====================
@Composable
fun MusicInstrumentEngine(game: VaultGame, store: TopGamesStore) {
    val mode = game.variantTag
    val accent = Color(game.accentHex)

    if (mode == "SEQ") {
        // 4-Track × 8-Step Live Loop Beat Sequencer!
        val trackNotes = remember { listOf(523.25, 392.00, 329.63, 196.00) }
        val trackNames = remember { listOf("Sparkle", "Chord", "Pulse", "Bass") }
        val trackColors = remember { listOf(VaultPalette.Pink, VaultPalette.Sky, VaultPalette.Gold, VaultPalette.Emerald) }
        var grid by remember(game.id) {
            mutableStateOf(
                listOf(
                    listOf(true, false, false, false, true, false, false, false),
                    listOf(false, false, true, false, false, false, true, false),
                    listOf(true, false, true, false, true, false, true, false),
                    listOf(true, false, false, true, false, false, true, false)
                )
            )
        }
        var playing by remember(game.id) { mutableStateOf(false) }
        var curStep by remember(game.id) { mutableStateOf(0) }

        LaunchedEffect(playing, game.id) {
            while (playing) {
                for (tr in 0..3) {
                    if (grid[tr][curStep]) store.playChime(trackNotes[tr])
                }
                delay(240L)
                curStep = (curStep + 1) % 8
            }
        }

        Column(Modifier.widthIn(max = 540.dp).fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            VaultStatBar(listOf("Studio" to "8-Step Loop", "Step" to "${curStep + 1} / 8", "State" to if (playing) "Playing" else "Ready"))
            Text("Tap grid pads to compose your own offline loop, then hit Play!", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (r in 0..3) {
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(trackNames[r], fontSize = 10.sp, fontWeight = FontWeight.Black, color = trackColors[r], modifier = Modifier.width(46.dp))
                        for (c in 0..7) {
                            val active = grid[r][c]
                            val now = playing && c == curStep
                            Surface(
                                onClick = {
                                    grid = grid.mapIndexed { ri, row -> if (ri == r) row.mapIndexed { ci, v -> if (ci == c) !v else v } else row }
                                    if (!active) store.playChime(trackNotes[r])
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = if (active) trackColors[r] else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(if (now) 2.5.dp else 1.dp, if (now) Color.White else MaterialTheme.colorScheme.outline),
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            ) {}
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { playing = !playing }, modifier = Modifier.weight(1.4f).height(44.dp), shape = RoundedCornerShape(12.dp)) {
                    Text(if (playing) "⏸ Stop Loop" else "▶ Play Beat Loop", fontWeight = FontWeight.Black)
                }
                OutlinedButton(onClick = { grid = List(4) { List(8) { false } }; playing = false }, modifier = Modifier.weight(0.8f).height(44.dp), shape = RoundedCornerShape(12.dp)) {
                    Text("Clear", fontWeight = FontWeight.Bold)
                }
            }
        }
    } else {
        // Playable 8-Key / 8-Bar / Singing Bowl / Handpan Instrument!
        val notes = remember(mode) {
            when (mode) {
                "BOWLS" -> listOf("C3" to 130.81, "G3" to 196.00, "C4" to 261.63, "D4" to 293.66, "E4" to 329.63, "G4" to 392.00, "A4" to 440.00, "C5" to 523.25)
                "HANDPAN" -> listOf("D4" to 293.66, "A4" to 440.00, "Bb4" to 466.16, "C5" to 523.25, "D5" to 587.33, "E5" to 659.25, "F5" to 698.46, "A5" to 880.00)
                else -> listOf("C4" to 261.63, "D4" to 293.66, "E4" to 329.63, "F4" to 349.23, "G4" to 392.00, "A4" to 440.00, "B4" to 493.88, "C5" to 523.25)
            }
        }
        val barColors = listOf(VaultPalette.Coral, VaultPalette.Gold, Color(0xFFEAB308), VaultPalette.Emerald, VaultPalette.Sky, VaultPalette.Indigo, VaultPalette.Violet, VaultPalette.Pink)
        var notesPlayed by remember(game.id) { mutableStateOf(0) }
        var lastNote by remember(game.id) { mutableStateOf("Tap Keys") }

        Column(Modifier.widthIn(max = 540.dp).fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            VaultStatBar(listOf("Instrument" to game.title.substringBefore(" "), "Last Note" to lastNote, "Notes" to "$notesPlayed"))
            Text("Tap bars or keys to play harmonic melodies offline — zero ads, zero timers!", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                notes.forEachIndexed { idx, (name, freq) ->
                    val frac = if (mode == "PIANO") 1f else (1f - idx * 0.055f)
                    val bg = if (mode == "PIANO") Color(0xFFFFFDF7) else barColors[idx % barColors.size]
                    val fg = if (mode == "PIANO") Color(0xFF0F172A) else Color.White
                    Surface(
                        onClick = { store.playChime(freq); notesPlayed++; lastNote = name },
                        shape = RoundedCornerShape(14.dp),
                        color = bg,
                        border = BorderStroke(1.5.dp, if (mode == "PIANO") accent else Color.White.copy(alpha = 0.4f)),
                        shadowElevation = 5.dp,
                        modifier = Modifier.weight(1f).fillMaxHeight(frac)
                    ) {
                        Box(Modifier.fillMaxSize().padding(bottom = 14.dp), contentAlignment = Alignment.BottomCenter) {
                            Text(name, fontSize = 12.sp, fontWeight = FontWeight.Black, color = fg)
                        }
                    }
                }
            }
        }
    }
}

// ==================== WAVE 10 ENGINE 27: CREATIVE & ZEN CANVAS (PIXEL ART / FIREWORKS / SPIROGRAPH / SLIME) ====================
private data class SparkBurst(val x: Float, val y: Float, val progress: Float, val color: Color)

@Composable
fun CreativeZenCanvasEngine(game: VaultGame, store: TopGamesStore) {
    val mode = game.variantTag
    val accent = Color(game.accentHex)

    when (mode) {
        "PIXEL" -> {
            val dim = 10
            val swatches = listOf(accent, VaultPalette.Pink, VaultPalette.Gold, VaultPalette.Emerald, VaultPalette.Sky, VaultPalette.Violet, Color.White, Color(0xFF0F172A))
            var curColor by remember(game.id) { mutableStateOf(swatches.first()) }
            var pixels by remember(game.id) {
                // Friendly starter pixel heart / star pattern so the canvas looks inviting immediately!
                val init = MutableList(dim) { MutableList(dim) { Color.Transparent } }
                listOf(2 to 3, 2 to 6, 3 to 2, 3 to 4, 3 to 5, 3 to 7, 4 to 2, 4 to 7, 5 to 3, 5 to 6, 6 to 4, 6 to 5)
                    .forEach { (r, c) -> init[r][c] = accent }
                mutableStateOf(init.map { it.toList() })
            }
            Column(Modifier.widthIn(max = 520.dp).fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    swatches.forEach { col ->
                        Surface(
                            onClick = { curColor = col; store.playTap() },
                            shape = CircleShape, color = col,
                            border = BorderStroke(if (curColor == col) 3.dp else 1.dp, if (curColor == col) Color.White else MaterialTheme.colorScheme.outline),
                            modifier = Modifier.size(30.dp)
                        ) {}
                    }
                }
                BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    val side = minOf(maxWidth, maxHeight, 370.dp)
                    Surface(Modifier.size(side), shape = RoundedCornerShape(18.dp), color = Color(0xFF0B1020), border = BorderStroke(2.dp, accent)) {
                        Column(Modifier.fillMaxSize().padding(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            for (r in 0 until dim) {
                                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    for (c in 0 until dim) {
                                        val p = pixels[r][c]
                                        Box(
                                            Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(4.dp))
                                                .background(if (p == Color.Transparent) Color(0xFF162038) else p)
                                                .clickable {
                                                    pixels = pixels.mapIndexed { ri, row -> if (ri == r) row.mapIndexed { ci, old -> if (ci == c) curColor else old } else row }
                                                    store.playTap()
                                                }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                OutlinedButton(onClick = { pixels = List(dim) { List(dim) { Color.Transparent } }; store.playTap() }, modifier = Modifier.fillMaxWidth().height(40.dp), shape = RoundedCornerShape(12.dp)) {
                    Text("Clear Canvas", fontWeight = FontWeight.Bold)
                }
            }
        }
        "SPIRO" -> {
            var rRatio by remember(game.id) { mutableStateOf(0.38f + (game.variantIndex % 3) * 0.08f) }
            var penOffset by remember(game.id) { mutableStateOf(0.62f) }
            var hueIdx by remember(game.id) { mutableStateOf(0) }
            val cols = listOf(accent, VaultPalette.Pink, VaultPalette.Sky, VaultPalette.Gold, VaultPalette.Emerald)
            Column(Modifier.widthIn(max = 520.dp).fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                VaultStatBar(listOf("Gear Ratio" to "${(rRatio * 100).toInt()}%", "Pen" to "${(penOffset * 100).toInt()}%", "Mode" to "Harmonic"))
                Surface(modifier = Modifier.fillMaxWidth().weight(1f), shape = RoundedCornerShape(22.dp), color = Color(0xFF060A16), border = BorderStroke(2.dp, cols[hueIdx])) {
                    Canvas(Modifier.fillMaxSize().padding(16.dp)) {
                        val cx = size.width / 2f; val cy = size.height / 2f; val bigR = size.minDimension * 0.45f
                        val smallR = bigR * rRatio; val d = smallR * penOffset
                        val path = Path()
                        val steps = 420
                        for (i in 0..steps) {
                            val t = i * 0.12
                            val x = cx + ((bigR - smallR) * cos(t) + d * cos(((bigR - smallR) / smallR) * t)).toFloat()
                            val y = cy + ((bigR - smallR) * sin(t) - d * sin(((bigR - smallR) / smallR) * t)).toFloat()
                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(path, cols[hueIdx].copy(alpha = 0.25f), style = Stroke(8f, cap = StrokeCap.Round))
                        drawPath(path, cols[hueIdx], style = Stroke(2.5f, cap = StrokeCap.Round))
                    }
                }
                Slider(value = rRatio, onValueChange = { rRatio = it }, valueRange = 0.18f..0.72f)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { hueIdx = (hueIdx + 1) % cols.size; store.playChime(523.25 + hueIdx * 65.0) }, modifier = Modifier.weight(1f).height(40.dp)) { Text("Next Color", fontWeight = FontWeight.Black) }
                    OutlinedButton(onClick = { rRatio = Random.nextFloat() * 0.5f + 0.2f; penOffset = Random.nextFloat() * 0.6f + 0.3f; store.playTap() }, modifier = Modifier.weight(1f).height(40.dp)) { Text("Random Gear", fontWeight = FontWeight.Bold) }
                }
            }
        }
        else -> {
            // FIREWORKS / RAIN / SLIME / STARS: Interactive luminous particle burst sky!
            var bursts by remember(game.id) {
                mutableStateOf(listOf(SparkBurst(0.5f, 0.42f, 0.35f, accent), SparkBurst(0.28f, 0.30f, 0.55f, VaultPalette.Gold)))
            }
            var taps by remember(game.id) { mutableStateOf(0) }
            val palette = listOf(accent, VaultPalette.Gold, VaultPalette.Pink, VaultPalette.Sky, VaultPalette.Emerald, VaultPalette.Violet)

            LaunchedEffect(game.id) {
                while (true) {
                    delay(24L)
                    bursts = bursts.map { it.copy(progress = it.progress + 0.022f) }.filter { it.progress < 1f }
                }
            }

            Column(Modifier.widthIn(max = 520.dp).fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                VaultStatBar(listOf("Studio" to "Zero Timers", "Bursts" to "$taps", "Audio" to "Soft Chimes"))
                Text("Tap or drag anywhere across the night canvas to launch glowing bursts & chimes!", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                Surface(modifier = Modifier.fillMaxWidth().weight(1f), shape = RoundedCornerShape(22.dp), color = Color(0xFF060B18), border = BorderStroke(2.dp, accent.copy(alpha = 0.65f))) {
                    Canvas(
                        modifier = Modifier.fillMaxSize()
                            .pointerInput(game.id) {
                                detectTapGestures { off ->
                                    val c = palette[taps % palette.size]
                                    bursts = (bursts + SparkBurst(off.x / size.width, off.y / size.height, 0.02f, c)).takeLast(14)
                                    taps++; store.playChime(440.0 + (taps % 7) * 65.0)
                                }
                            }
                            .pointerInput(game.id) {
                                detectDragGestures { ch, _ ->
                                    ch.consume()
                                    if (bursts.size < 12) {
                                        val c = palette[(taps + bursts.size) % palette.size]
                                        bursts = bursts + SparkBurst(ch.position.x / size.width, ch.position.y / size.height, 0.05f, c)
                                    }
                                }
                            }
                    ) {
                        val w = size.width; val h = size.height
                        bursts.forEach { b ->
                            val cx = b.x * w; val cy = b.y * h
                            val alpha = (1f - b.progress).coerceIn(0f, 1f)
                            val rad = b.progress * size.minDimension * 0.28f
                            drawCircle(b.color.copy(alpha = alpha * 0.45f), radius = rad, center = Offset(cx, cy), style = Stroke(3f))
                            for (k in 0 until 12) {
                                val ang = (2.0 * PI * k) / 12.0
                                val px = cx + cos(ang).toFloat() * rad
                                val py = cy + sin(ang).toFloat() * rad
                                drawCircle(b.color.copy(alpha = alpha), radius = 5.5f * alpha + 1.5f, center = Offset(px, py))
                            }
                        }
                    }
                }
            }
        }
    }
}
