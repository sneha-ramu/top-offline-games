package com.topgames.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.VaultGame
import kotlinx.coroutines.delay
import kotlin.random.Random

// ==================== WAVE 9 ENGINE 24: COGNITIVE BRAIN GYM (STROOP / SCHULTE / ODD / CHIMP / MATRIX / SIMON) ====================
@Composable
fun CognitiveGymEngine(game: VaultGame, store: TopGamesStore) {
    val mode = game.variantTag
    val accent = Color(game.accentHex)
    var level by remember(game.id) { mutableStateOf(store.statsFor(game).currentLevel) }

    when (mode) {
        "STROOP" -> {
            val palette = listOf("RED" to Color(0xFFEF4444), "BLUE" to Color(0xFF3B82F6), "GREEN" to Color(0xFF10B981), "GOLD" to Color(0xFFF59E0B))
            var round by remember(game.id, level) { mutableStateOf(0) }
            var score by remember(game.id, level) { mutableStateOf(0) }
            val rng = remember(game.id, level, round) { Random(game.variantIndex * 53 + level * 29 + round * 17) }
            val wordIdx = remember(game.id, level, round) { rng.nextInt(palette.size) }
            val inkIdx = remember(game.id, level, round) { (wordIdx + 1 + rng.nextInt(palette.size - 1)) % palette.size }

            Column(Modifier.widthIn(max = 520.dp).fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                VaultStatBar(listOf("Focus" to "Lv.$level", "Round" to "${round + 1} / 8", "Score" to "$score"))
                Text("Tap the INK COLOR — ignore what the word says!", fontSize = 12.sp, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                Surface(shape = RoundedCornerShape(26.dp), color = Color(0xFF111827), border = BorderStroke(2.dp, VaultPalette.Gold.copy(alpha = 0.65f)), shadowElevation = 12.dp, modifier = Modifier.fillMaxWidth().weight(1f)) {
                    Box(Modifier.fillMaxSize().background(com.topgames.ui.SafeBrush.radialGradient(listOf(palette[inkIdx].second.copy(alpha = 0.16f), Color(0xFF0B0E14)))), contentAlignment = Alignment.Center) {
                        Text(palette[wordIdx].first, fontSize = 54.sp, fontWeight = FontWeight.Black, color = palette[inkIdx].second)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    palette.forEachIndexed { idx, (lbl, col) ->
                        Button(
                            onClick = {
                                if (idx == inkIdx) {
                                    score += 35; store.playGood()
                                    if (round >= 7) { store.recordVaultWin(game, score, "Stroop Lv.$level Sharp!"); level += 1 }
                                    else round += 1
                                } else { store.playError(); score = (score - 15).coerceAtLeast(0) }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = col, contentColor = Color.White),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(52.dp),
                            contentPadding = PaddingValues(0.dp)
                        ) { Text(lbl, fontSize = 12.5.sp, fontWeight = FontWeight.Black) }
                    }
                }
            }
        }
        "ODD" -> {
            val dim = (3 + (level / 2)).coerceIn(3, 5)
            val total = dim * dim
            val rng = remember(game.id, level) { Random(game.variantIndex * 41 + level * 73) }
            val oddIdx = remember(game.id, level) { rng.nextInt(total) }
            val baseCol = remember(game.id, level) { listOf(Color(0xFF0EA5E9), Color(0xFF10B981), Color(0xFF8B5CF6), Color(0xFFF59E0B), Color(0xFFEC4899))[(level + game.variantIndex) % 5] }
            val delta = (0.30f - level * 0.015f).coerceAtLeast(0.11f)
            val oddCol = baseCol.copy(alpha = (1f - delta).coerceIn(0.65f, 0.92f))

            Column(Modifier.widthIn(max = 520.dp).fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                VaultStatBar(listOf("Vision" to "Lv.$level", "Grid" to "${dim}×${dim}", "Target" to "1 Odd Shade"))
                Text("Spot and tap the single subtly different hue tile!", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    val side = minOf(maxWidth, maxHeight, 370.dp)
                    Surface(Modifier.size(side), shape = RoundedCornerShape(22.dp), color = Color(0xFF111827), border = BorderStroke(2.dp, VaultPalette.Gold.copy(alpha = 0.5f)), shadowElevation = 12.dp) {
                        Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (r in 0 until dim) {
                                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    for (c in 0 until dim) {
                                        val idx = r * dim + c
                                        Surface(
                                            onClick = {
                                                if (idx == oddIdx) {
                                                    store.recordVaultWin(game, 140 + level * 15, "Eagle Eye Lv.$level!")
                                                    level += 1
                                                } else store.playError()
                                            },
                                            shape = RoundedCornerShape(14.dp),
                                            color = if (idx == oddIdx) oddCol else baseCol,
                                            border = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.28f)),
                                            shadowElevation = 4.dp,
                                            modifier = Modifier.weight(1f).fillMaxHeight()
                                        ) {}
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        "MATRIX" -> {
            val dim = 4
            val count = (4 + (level % 4)).coerceAtMost(7)
            val targets = remember(game.id, level) {
                (0 until dim * dim).shuffled(Random(game.variantIndex * 61 + level * 29)).take(count).toSet()
            }
            var showing by remember(game.id, level) { mutableStateOf(true) }
            var found by remember(game.id, level) { mutableStateOf<Set<Int>>(emptySet()) }
            LaunchedEffect(game.id, level, showing) {
                if (showing) { delay(1700L); showing = false }
            }

            Column(Modifier.widthIn(max = 520.dp).fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                VaultStatBar(listOf("Recall" to "Lv.$level", "Phase" to if (showing) "Memorize!" else "Tap Tiles", "Found" to "${found.size} / $count"))
                BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    val side = minOf(maxWidth, maxHeight, 366.dp)
                    Surface(Modifier.size(side), shape = RoundedCornerShape(22.dp), color = Color(0xFF111827), border = BorderStroke(2.dp, VaultPalette.Gold.copy(alpha = 0.55f)), shadowElevation = 12.dp) {
                        Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (r in 0 until dim) {
                                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    for (c in 0 until dim) {
                                        val idx = r * dim + c
                                        val lit = (showing && idx in targets) || idx in found
                                        Surface(
                                            onClick = {
                                                if (showing || idx in found) return@Surface
                                                if (idx in targets) {
                                                    val next = found + idx; found = next; store.playGood()
                                                    if (next.size == targets.size) { store.recordVaultWin(game, 180, "Memory Lv.$level Perfect!"); level += 1 }
                                                } else { store.playError(); showing = true; found = emptySet() }
                                            },
                                            shape = RoundedCornerShape(14.dp),
                                            color = if (lit) VaultPalette.Gold else Color(0xFF1E293B),
                                            border = BorderStroke(2.dp, if (lit) Color.White else Color(0xFF334155)),
                                            shadowElevation = if (lit) 8.dp else 2.dp,
                                            modifier = Modifier.weight(1f).fillMaxHeight()
                                        ) {}
                                    }
                                }
                            }
                        }
                    }
                }
                QuietButton(onClick = { showing = true }, modifier = Modifier.fillMaxWidth().height(44.dp), shape = RoundedCornerShape(14.dp)) {
                    Text("Peek Pattern Again", fontWeight = FontWeight.Bold)
                }
            }
        }
        else -> {
            // SCHULTE / CHIMP / SIMON / NBACK -> Fast 1..N sequential visual scanning & memory grid!
            val dim = 4
            val nums = remember(game.id, level) { (1..16).shuffled(Random(game.variantIndex * 47 + level * 83)) }
            var nextExpected by remember(game.id, level) { mutableStateOf(1) }

            Column(Modifier.widthIn(max = 520.dp).fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                VaultStatBar(listOf("Stage" to "Lv.$level", "Next Tap" to "#$nextExpected", "Done" to "${nextExpected - 1} / 16"))
                Text("Scan and tap numbers 1 → 16 in strict ascending order as fast as possible!", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    val side = minOf(maxWidth, maxHeight, 376.dp)
                    Surface(Modifier.size(side), shape = RoundedCornerShape(24.dp), color = Color(0xFF111827), border = BorderStroke(2.dp, VaultPalette.Gold.copy(alpha = 0.6f)), shadowElevation = 14.dp) {
                        Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (r in 0 until dim) {
                                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    for (c in 0 until dim) {
                                        val n = nums[r * dim + c]
                                        val cleared = n < nextExpected
                                        Surface(
                                            onClick = {
                                                if (n == nextExpected) {
                                                    store.playChime(440.0 + n * 28.0)
                                                    if (n == 16) { store.recordVaultWin(game, 200, "${game.title} Lv.$level Cleared!"); level += 1 }
                                                    else nextExpected += 1
                                                } else if (!cleared) store.playError()
                                            },
                                            shape = RoundedCornerShape(14.dp),
                                            color = if (cleared) VaultPalette.Emerald.copy(alpha = 0.25f) else Color(0xFF1B253A),
                                            border = BorderStroke(if (cleared) 2.dp else 1.5.dp, if (cleared) VaultPalette.Emerald else accent.copy(alpha = 0.65f)),
                                            shadowElevation = if (cleared) 1.dp else 6.dp,
                                            modifier = Modifier.weight(1f).fillMaxHeight()
                                        ) {
                                            Box(
                                                Modifier.fillMaxSize().background(
                                                    if (cleared) Brush.verticalGradient(listOf(VaultPalette.Emerald.copy(alpha = 0.25f), VaultPalette.Emerald.copy(alpha = 0.12f)))
                                                    else Brush.verticalGradient(listOf(Color(0xFF24324D), Color(0xFF151E30)))
                                                ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text("$n", fontSize = 24.sp, fontWeight = FontWeight.Black, color = if (cleared) VaultPalette.Emerald else Color.White)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ==================== WAVE 9 ENGINE 25: MENTAL MATH BLITZ (15 ADAPTIVE MODES) ====================
@Composable
fun MathBlitzEngine(game: VaultGame, store: TopGamesStore) {
    val kind = game.variantTag
    val accent = Color(game.accentHex)
    var level by remember(game.id) { mutableStateOf(store.statsFor(game).currentLevel) }
    var round by remember(game.id, level) { mutableStateOf(0) }
    var score by remember(game.id, level) { mutableStateOf(0) }

    val qData = remember(game.id, level, round) {
        val rng = Random(game.variantIndex * 97 + level * 53 + round * 19 + 3)
        val scale = (level * 3).coerceAtMost(24)
        val (prompt, ans) = when (kind) {
            "MUL" -> { val a = rng.nextInt(3, 12 + level.coerceAtMost(4)); val b = rng.nextInt(2, 12); "$a × $b = ?" to (a * b) }
            "ADD", "KIDS" -> { val max = if (kind == "KIDS") 9 else 18 + scale; val a = rng.nextInt(2, max); val b = rng.nextInt(2, max); "$a + $b = ?" to (a + b) }
            "SUB" -> { val a = rng.nextInt(15, 35 + scale); val b = rng.nextInt(3, a); "$a − $b = ?" to (a - b) }
            "DIV" -> { val b = rng.nextInt(2, 11); val ansV = rng.nextInt(2, 12); "${b * ansV} ÷ $b = ?" to ansV }
            "SEQ" -> { val start = rng.nextInt(2, 12); val step = rng.nextInt(2, 8); "$start, ${start + step}, ${start + step * 2}, ${start + step * 3}, ?" to (start + step * 4) }
            "ALG" -> { val x = rng.nextInt(2, 12); val m = rng.nextInt(2, 6); val c = rng.nextInt(1, 10); "${m}x + $c = ${m * x + c}  →  x = ?" to x }
            "SQ" -> { val n = rng.nextInt(3, 16); "$n² = ?" to (n * n) }
            "PCT" -> { val p = listOf(10, 20, 25, 50)[rng.nextInt(4)]; val base = rng.nextInt(2, 12) * 20; "$p% of $base = ?" to (base * p / 100) }
            "BIN" -> { val v = rng.nextInt(3, 16); "Binary ${v.toString(2).padStart(4, '0')} = ?" to v }
            "ROMAN" -> {
                val pairs = listOf("XIV" to 14, "XIX" to 19, "XXIV" to 24, "XLII" to 42, "LV" to 55, "LXVIII" to 68, "XC" to 90)
                val p = pairs[(round + level) % pairs.size]; "Roman ${p.first} = ?" to p.second
            }
            else -> { val a = rng.nextInt(5, 22 + scale); val b = rng.nextInt(3, 18 + scale); "$a + $b = ?" to (a + b) }
        }
        val opts = buildSet {
            add(ans)
            while (size < 4) {
                val cand = (ans + rng.nextInt(-8, 9)).coerceAtLeast(1)
                add(cand)
            }
        }.shuffled(rng)
        Triple(prompt, ans, opts)
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Stage" to "Lv.$level", "Round" to "${round + 1} / 5", "Score" to "$score"))
        // Glowing Brain-Lab Console Display
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = Color(0xFF111827),
            border = BorderStroke(2.5.dp, VaultPalette.Gold.copy(alpha = 0.65f)),
            shadowElevation = 14.dp,
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .background(com.topgames.ui.SafeBrush.radialGradient(listOf(accent.copy(alpha = 0.24f), Color(0xFF0D1322), Color(0xFF080B13))))
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceEvenly
            ) {
                // Round Progress Dots
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (r in 0 until 5) {
                        Surface(
                            shape = CircleShape,
                            color = if (r < round) VaultPalette.Emerald else if (r == round) VaultPalette.Gold else Color(0xFF334155),
                            modifier = Modifier.size(if (r == round) 12.dp else 9.dp)
                        ) {}
                    }
                }
                Text(qData.first, fontSize = 36.sp, fontWeight = FontWeight.Black, color = Color.White, textAlign = TextAlign.Center)
                Text("Select the exact answer to advance!", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF94A3B8))
            }
        }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            qData.third.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { choice ->
                        Surface(
                            onClick = {
                                if (choice == qData.second) {
                                    score += 40; store.playGood()
                                    if (round >= 4) { store.recordVaultWin(game, score, "${game.title} Lv.$level Solved!"); level += 1 }
                                    else round += 1
                                } else store.playError()
                            },
                            shape = RoundedCornerShape(18.dp),
                            color = Color(0xFF182235),
                            border = BorderStroke(2.dp, VaultPalette.Gold.copy(alpha = 0.55f)),
                            shadowElevation = 6.dp,
                            modifier = Modifier.weight(1f).height(62.dp)
                        ) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("$choice", fontSize = 24.sp, fontWeight = FontWeight.Black, color = VaultPalette.Gold)
                            }
                        }
                    }
                }
            }
        }
    }
}
