package com.topgames.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// ═══════════════════════════════════════════════════════════════════════════════
// GRAND RELEASE AAA WAVE 10A
// #003 Three Tiles Zen Match ("THREE_TILES_ZEN") — Triple Tile / Tile Master AAA
// ═══════════════════════════════════════════════════════════════════════════════

private data class ZenTileItem(
    val id: Int,
    val symbolIdx: Int,
    val layer: Int,
    val gridX: Float, // 0f..5f (allows half-step 0.5f layered offsets!)
    val gridY: Float, // 0f..5f
    val removed: Boolean = false
)

private val ZEN_TILE_SYMBOLS = listOf(
    "🍒" to Color(0xFFEF4444),
    "🍋" to Color(0xFFEAB308),
    "🍉" to Color(0xFF10B981),
    "🍇" to Color(0xFFA855F7),
    "🌸" to Color(0xFFEC4899),
    "💎" to Color(0xFF38BDF8),
    "🍀" to Color(0xFF22C55E),
    "⭐" to Color(0xFFF59E0B),
    "🦋" to Color(0xFF6366F1),
    "🔔" to Color(0xFFD97706),
    "🦊" to Color(0xFFF97316),
    "🌙" to Color(0xFF8B5CF6)
)

@Composable
fun ThreeTilesZenMatchEngine(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val haptic = LocalHapticFeedback.current
    val sessionKey = state.gameSessionKey
    val level = remember(sessionKey) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val diff = remember(level) { InfiniteLevelDifficulty.forLevel(level, gameNumber = game.number) }

    val totalTriples = (6 + (level - 1) * 2).coerceAtMost(14) // 18 to 42 tiles (always multiple of 3!)
    val symbolVariety = (5 + (level / 2)).coerceIn(5, ZEN_TILE_SYMBOLS.size)

    fun buildLayeredBoard(seedVal: Int): List<ZenTileItem> {
        val rng = Random(seedVal * 271 + 13)
        // Generate exact triples so every board is 100% mathematically clearable!
        val pool = mutableListOf<Int>()
        for (t in 0 until totalTriples) {
            val sym = (t + rng.nextInt(symbolVariety)) % symbolVariety
            pool += sym; pool += sym; pool += sym
        }
        pool.shuffle(rng)

        val positions = mutableListOf<Triple<Int, Float, Float>>()
        if (pool.size <= 18) {
            // Lv.1: 12 base tiles (4x3) + 6 elevated Layer-1 tiles (3x2) for immediate 3D stack depth!
            for (r in 0..2) for (c in 0..3) positions += Triple(0, c + 0.5f, r + 0.5f)
            for (r in 0..1) for (c in 0..2) positions += Triple(1, c + 1.0f, r + 1.0f)
        } else {
            // Higher levels: 5x4 Layer 0 -> 4x3 Layer 1 -> 3x2 Layer 2
            for (r in 0..3) for (c in 0..4) positions += Triple(0, c.toFloat(), r.toFloat())
            for (r in 0..2) for (c in 0..3) positions += Triple(1, c + 0.5f, r + 0.5f)
            for (r in 0..1) for (c in 0..2) positions += Triple(2, c + 1.0f, r + 1.0f)
        }

        val chosen = positions.take(pool.size)
        return chosen.mapIndexed { idx, (layer, gx, gy) ->
            ZenTileItem(id = idx + 1, symbolIdx = pool[idx], layer = layer, gridX = gx, gridY = gy)
        }
    }

    var tiles by remember(sessionKey) { mutableStateOf(buildLayeredBoard(level)) }
    var tray by remember(sessionKey) { mutableStateOf<List<ZenTileItem>>(emptyList()) }
    var undoStack by remember(sessionKey) { mutableStateOf<List<Pair<List<ZenTileItem>, List<ZenTileItem>>>>(emptyList()) }
    var score by remember(sessionKey) { mutableStateOf(0) }
    var streak by remember(sessionKey) { mutableStateOf(0) }
    var magnetsLeft by remember(sessionKey) { mutableStateOf(2) }
    var shufflesLeft by remember(sessionKey) { mutableStateOf(2) }
    var status by remember(sessionKey) { mutableStateOf("Tap glowing top tiles — match 3 in the tray to clear!") }
    var finished by remember(sessionKey) { mutableStateOf(false) }

    fun isCovered(tile: ZenTileItem, all: List<ZenTileItem>): Boolean {
        if (tile.removed) return true
        return all.any { other ->
            !other.removed && other.layer > tile.layer &&
                abs(other.gridX - tile.gridX) < 0.85f && abs(other.gridY - tile.gridY) < 0.85f
        }
    }

    fun pickTile(tile: ZenTileItem) {
        if (finished || tile.removed || isCovered(tile, tiles) || tray.size >= 7) return
        undoStack = (undoStack + (tiles to tray)).takeLast(12)
        val nextTiles = tiles.map { if (it.id == tile.id) it.copy(removed = true) else it }
        // Insert next to matching symbol in tray just like real Triple Tile!
        val insertIdx = tray.indexOfLast { it.symbolIdx == tile.symbolIdx }.let { if (it >= 0) it + 1 else tray.size }
        val nextTray = tray.toMutableList().apply { add(insertIdx, tile.copy(removed = true)) }

        // Check for Triple Match!
        val grouped = nextTray.groupingBy { it.symbolIdx }.eachCount()
        val matchedSym = grouped.entries.firstOrNull { it.value >= 3 }?.key
        if (matchedSym != null) {
            var removedCount = 0
            val clearedTray = nextTray.filterNot { item ->
                if (item.symbolIdx == matchedSym && removedCount < 3) {
                    removedCount++
                    true
                } else false
            }
            streak++
            val pts = 90 + streak * 30
            score += pts
            tray = clearedTray
            tiles = nextTiles
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            store.playCandyCascade(streak.coerceAtMost(5))
            val praise = when {
                streak >= 4 -> "ZEN MASTER!"
                streak == 3 -> "AMAZING!"
                streak == 2 -> "GREAT!"
                else -> "TRIPLE MATCH!"
            }
            status = "$praise ${streak}× Streak! +$pts pts"
            if (streak >= 2) store.speakPraise(praise)
            if (nextTiles.all { it.removed } && clearedTray.isEmpty()) {
                finished = true
                store.recordVaultWin(game, score + 150, "Zen Board Cleared! Lv.$level Complete!")
            }
        } else {
            streak = 0
            tray = nextTray
            tiles = nextTiles
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            store.playTap()
            if (nextTray.size >= 7) {
                finished = true
                store.playError()
                store.recordVaultLoss(game, "Tray Full!", "All 7 slots filled on Lv.$level. Use Undo or Magnet!")
            }
        }
    }

    fun useMagnet() {
        if (finished || magnetsLeft <= 0) return
        val remaining = tiles.filterNot { it.removed }
        if (remaining.isEmpty()) return
        // Prefer completing a symbol already in the tray!
        val targetSym = tray.firstOrNull()?.symbolIdx ?: remaining.first().symbolIdx
        val inTray = tray.filter { it.symbolIdx == targetSym }
        val needed = (3 - inTray.size).coerceAtLeast(0)
        val fromBoard = remaining.filter { it.symbolIdx == targetSym }.take(needed)
        if (fromBoard.size < needed) return
        magnetsLeft--
        val removeIds = fromBoard.map { it.id }.toSet()
        tiles = tiles.map { if (it.id in removeIds) it.copy(removed = true) else it }
        tray = tray.filterNot { it.symbolIdx == targetSym }
        score += 120
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        store.playCandyCascade(3)
        status = "MAGNET MERGE! Auto-cleared a triple! +120 pts"
        if (tiles.all { it.removed } && tray.isEmpty()) {
            finished = true
            store.recordVaultWin(game, score + 150, "Zen Board Cleared! Lv.$level Complete!")
        }
    }

    fun useShuffle() {
        if (finished || shufflesLeft <= 0) return
        val active = tiles.filterNot { it.removed }
        if (active.size < 2) return
        shufflesLeft--
        val shuffledSyms = active.map { it.symbolIdx }.shuffled(Random(level * 97 + score))
        var k = 0
        tiles = tiles.map { if (it.removed) it else it.copy(symbolIdx = shuffledSyms[k++]) }
        store.playTap()
        status = "Tiles shuffled! Fresh top matches ready."
    }

    val remainingCount = tiles.count { !it.removed }
    val clearedFrac = ((tiles.size - remainingCount).toFloat() / tiles.size.coerceAtLeast(1)).coerceIn(0.04f, 1f)

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        VaultStatBar(
            listOf(
                "SCORE" to "$score",
                "TILES LEFT" to "$remainingCount",
                "STREAK" to "${streak}×"
            )
        )
        B5TierProgress(
            left = "Lv.$level • ${diff.tier.label} Zen",
            right = "${tiles.size - remainingCount} / ${tiles.size} Cleared",
            progress = clearedFrac
        )
        B5TurnPill(text = status, accent = VaultPalette.Gold)

        // Layered 3D Ceramic Tile Board
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF0E2920),
            border = BorderStroke(2.dp, VaultPalette.Gold.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color(0xFF123529), Color(0xFF0A2018))))
                    .padding(12.dp)
            ) {
                val tileW = (maxWidth / 5.3f).coerceAtMost(64.dp)
                val tileH = tileW * 1.12f
                val startX = (maxWidth - tileW * 5f) / 2f
                val startY = (maxHeight - tileH * 4f) / 2f

                // Render bottom layer first -> top layer last for authentic 3D stack depth
                tiles.sortedBy { it.layer }.forEach { tile ->
                    if (!tile.removed) {
                        val covered = isCovered(tile, tiles)
                        val (emoji, accent) = ZEN_TILE_SYMBOLS[tile.symbolIdx]
                        val offX = startX + tileW * tile.gridX
                        val offY = startY + tileH * tile.gridY - (tile.layer * 4).dp
                        Box(
                            modifier = Modifier
                                .offset(x = offX, y = offY)
                                .size(tileW - 4.dp, tileH - 4.dp)
                                .shadow(if (covered) 2.dp else 8.dp, RoundedCornerShape(11.dp))
                                .clip(RoundedCornerShape(11.dp))
                                .background(
                                    if (covered) Color(0xFF5A6577)
                                    else Color(0xFFFAF6EC)
                                )
                                .border(
                                    width = if (covered) 1.dp else 1.8.dp,
                                    color = if (covered) Color(0xFF334155) else accent.copy(alpha = 0.85f),
                                    shape = RoundedCornerShape(11.dp)
                                )
                                .clickable(enabled = !covered && !finished) { pickTile(tile) }
                                .alpha(if (covered) 0.52f else 1f),
                            contentAlignment = Alignment.Center
                        ) {
                            // 3D Bottom Ceramic Bevel Ledge
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .background(if (covered) Color(0xFF334155) else Color(0xFFD6C7A9))
                            )
                            Text(emoji, fontSize = 24.sp)
                        }
                    }
                }
            }
        }

        // 7-Slot Wooden Collector Tray
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF2B1B12),
            border = BorderStroke(2.dp, Color(0xFF92400E)),
            modifier = Modifier.fillMaxWidth().height(64.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (slot in 0 until 7) {
                    val item = tray.getOrNull(slot)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (item != null) Color(0xFFFAF6EC) else Color(0xFF1A100A))
                            .border(
                                1.2.dp,
                                if (item != null) ZEN_TILE_SYMBOLS[item.symbolIdx].second else Color(0xFF5C3A21),
                                RoundedCornerShape(9.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (item != null) {
                            Text(ZEN_TILE_SYMBOLS[item.symbolIdx].first, fontSize = 21.sp)
                        }
                    }
                }
            }
        }

        // 3 Authentic Triple-Tile Boosters
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5ToolButton("UNDO", Icons.AutoMirrored.Rounded.Undo, Modifier.weight(0.9f), enabled = undoStack.isNotEmpty() && !finished) {
                val (prevTiles, prevTray) = undoStack.last()
                undoStack = undoStack.dropLast(1)
                tiles = prevTiles
                tray = prevTray
                store.playTap()
            }
            B5PrimaryButton("MAGNET ($magnetsLeft)", Icons.Rounded.AutoAwesome, Modifier.weight(1.25f), enabled = magnetsLeft > 0 && !finished) {
                useMagnet()
            }
            B5ToolButton("MIX ($shufflesLeft)", Icons.Rounded.Shuffle, Modifier.weight(0.95f), enabled = shufflesLeft > 0 && !finished) {
                useShuffle()
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// #004 ROYAL KINGDOM CASTLE MATCH ("ROYAL_KINGDOM") — Match-3 + Crates + Castle
// ═══════════════════════════════════════════════════════════════════════════════

private data class RoyalCell(val colorIdx: Int, val crateHp: Int = 0, val booster: Int = 0) // booster: 1=Rocket, 2=TNT, 3=Propeller

private val ROYAL_GEMS = listOf(
    "👑" to Color(0xFFFACC15),
    "🛡️" to Color(0xFF38BDF8),
    "💎" to Color(0xFFA855F7),
    "🍀" to Color(0xFF22C55E),
    "❤️" to Color(0xFFEF4444)
)

@Composable
fun RoyalKingdomCastleEngine(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val haptic = LocalHapticFeedback.current
    val sessionKey = state.gameSessionKey
    val level = remember(sessionKey) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val diff = remember(level) { InfiniteLevelDifficulty.forLevel(level, gameNumber = game.number) }
    val rooms = listOf("Royal Courtyard", "Grand Throne Hall", "Emerald Fountain", "Starlight Observatory", "Golden Treasury")
    val currentRoom = rooms[(level - 1) % rooms.size]
    val maxMoves = (22 - (level / 5)).coerceIn(15, 22)

    fun makeRoyalBoard(seed: Int): List<List<RoyalCell>> {
        val rng = Random(seed * 521 + 11)
        val crateCount = (6 + level * 2).coerceAtMost(14)
        val crateCoords = mutableSetOf<Pair<Int, Int>>()
        while (crateCoords.size < crateCount) {
            crateCoords += (1 + rng.nextInt(4)) to (1 + rng.nextInt(4))
        }
        return List(6) { r ->
            List(6) { c ->
                if ((r to c) in crateCoords) RoyalCell(colorIdx = -1, crateHp = if (level >= 4 && (r + c) % 2 == 0) 2 else 1)
                else RoyalCell(colorIdx = rng.nextInt(ROYAL_GEMS.size))
            }
        }
    }

    var grid by remember(sessionKey) { mutableStateOf(makeRoyalBoard(level)) }
    var selected by remember(sessionKey) { mutableStateOf<Pair<Int, Int>?>(null) }
    var movesLeft by remember(sessionKey) { mutableStateOf(maxMoves) }
    var score by remember(sessionKey) { mutableStateOf(0) }
    var rocketsLeft by remember(sessionKey) { mutableStateOf(2) }
    var tntLeft by remember(sessionKey) { mutableStateOf(1) }
    var status by remember(sessionKey) { mutableStateOf("Match gems beside wooden crates to restore $currentRoom!") }
    var finished by remember(sessionKey) { mutableStateOf(false) }

    fun cratesRemaining(g: List<List<RoyalCell>>): Int = g.sumOf { row -> row.count { it.crateHp > 0 } }

    fun resolveBoard(cur: MutableList<MutableList<RoyalCell>>, seedBoost: Int): Int {
        val rng = Random(level * 997 + seedBoost)
        var totalCleared = 0
        var passes = 0
        while (passes < 6) {
            passes++
            val hits = mutableSetOf<Pair<Int, Int>>()
            for (r in 0..5) {
                var c = 0
                while (c < 6) {
                    val col = cur[r][c].colorIdx
                    if (col < 0) { c++; continue }
                    var end = c + 1
                    while (end < 6 && cur[r][end].colorIdx == col) end++
                    if (end - c >= 3) for (k in c until end) hits += (r to k)
                    c = end
                }
            }
            for (c in 0..5) {
                var r = 0
                while (r < 6) {
                    val col = cur[r][c].colorIdx
                    if (col < 0) { r++; continue }
                    var end = r + 1
                    while (end < 6 && cur[end][c].colorIdx == col) end++
                    if (end - r >= 3) for (k in r until end) hits += (k to c)
                    r = end
                }
            }
            if (hits.isEmpty()) break
            totalCleared += hits.size
            // Damage adjacent crates!
            val adjCrates = mutableSetOf<Pair<Int, Int>>()
            hits.forEach { (r, c) ->
                for ((dr, dc) in listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)) {
                    val nr = r + dr; val nc = c + dc
                    if (nr in 0..5 && nc in 0..5 && cur[nr][nc].crateHp > 0) adjCrates += (nr to nc)
                }
                cur[r][c] = RoyalCell(-2)
            }
            adjCrates.forEach { (r, c) ->
                val hp = cur[r][c].crateHp - 1
                cur[r][c] = if (hp <= 0) RoyalCell(rng.nextInt(ROYAL_GEMS.size)) else RoyalCell(-1, crateHp = hp)
                totalCleared += 2
            }
            // Gravity drop
            for (c in 0..5) {
                for (r in 5 downTo 0) {
                    if (cur[r][c].colorIdx == -2) {
                        var above = r - 1
                        while (above >= 0 && cur[above][c].colorIdx == -2) above--
                        if (above >= 0 && cur[above][c].crateHp == 0) {
                            cur[r][c] = cur[above][c]
                            cur[above][c] = RoyalCell(-2)
                        } else {
                            cur[r][c] = RoyalCell(rng.nextInt(ROYAL_GEMS.size))
                        }
                    }
                }
            }
        }
        return totalCleared
    }

    fun checkOutcome(next: List<List<RoyalCell>>) {
        val rem = cratesRemaining(next)
        if (rem == 0 && !finished) {
            finished = true
            val bonus = movesLeft * 40
            store.recordVaultWin(game, score + bonus + 200, "$currentRoom Restored! King's Castle Lv.$level Cleared!")
        } else if (movesLeft <= 0 && !finished) {
            finished = true
            store.playError()
            store.recordVaultLoss(game, "Out of Moves!", "$rem crates left in $currentRoom. Try TNT or Rocket!")
        }
    }

    fun swapCells(a: Pair<Int, Int>, b: Pair<Int, Int>) {
        if (finished || movesLeft <= 0) return
        if (grid[a.first][a.second].crateHp > 0 || grid[b.first][b.second].crateHp > 0) return
        val cur = grid.map { it.toMutableList() }.toMutableList()
        val tmp = cur[a.first][a.second]; cur[a.first][a.second] = cur[b.first][b.second]; cur[b.first][b.second] = tmp
        val cleared = resolveBoard(cur, score + movesLeft)
        if (cleared == 0) {
            store.playError()
            status = "Swap adjacent gems to make a 3-in-a-row!"
            return
        }
        movesLeft--
        score += cleared * 35
        grid = cur.map { it.toList() }
        haptic.performHapticFeedback(if (cleared >= 5) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
        store.playCandyCascade((cleared / 3).coerceAtMost(5))
        status = if (cleared >= 6) "ROYAL BLAST! +${cleared * 35} pts!" else "Crates smashed! +${cleared * 35} pts"
        checkOutcome(grid)
    }

    fun fireRoyalRocket() {
        if (finished || rocketsLeft <= 0) return
        rocketsLeft--
        val cur = grid.map { it.toMutableList() }.toMutableList()
        // Target the row with the most crates!
        val bestRow = (0..5).maxByOrNull { r -> cur[r].count { it.crateHp > 0 } } ?: 2
        val rng = Random(level * 19 + score)
        for (c in 0..5) {
            cur[bestRow][c] = RoyalCell(rng.nextInt(ROYAL_GEMS.size))
        }
        score += 180
        grid = cur.map { it.toList() }
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        store.playCandyCascade(4)
        status = "ROYAL ROCKET cleared Row ${bestRow + 1}! +180 pts"
        checkOutcome(grid)
    }

    fun fireRoyalTnt() {
        if (finished || tntLeft <= 0) return
        tntLeft--
        val cur = grid.map { it.toMutableList() }.toMutableList()
        val rng = Random(level * 43 + score)
        val centerR = (1..4).maxByOrNull { r -> (1..4).count { c -> cur[r][c].crateHp > 0 } } ?: 2
        val centerC = (1..4).maxByOrNull { c -> if (cur[centerR][c].crateHp > 0) 1 else 0 } ?: 2
        for (dr in -1..1) for (dc in -1..1) {
            val nr = centerR + dr; val nc = centerC + dc
            if (nr in 0..5 && nc in 0..5) cur[nr][nc] = RoyalCell(rng.nextInt(ROYAL_GEMS.size))
        }
        score += 240
        grid = cur.map { it.toList() }
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        store.playCandyCascade(5)
        status = "KING'S TNT 3×3 BLAST! +240 pts!"
        checkOutcome(grid)
    }

    val remCrates = cratesRemaining(grid)
    val startCrates = (6 + level * 2).coerceAtMost(14)

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        VaultStatBar(
            listOf(
                "CRATES" to "$remCrates left",
                "MOVES" to "$movesLeft",
                "SCORE" to "$score"
            )
        )
        B5TierProgress(
            left = "🏰 $currentRoom (Lv.$level)",
            right = "${((startCrates - remCrates).coerceAtLeast(0) * 100 / startCrates.coerceAtLeast(1))}% Restored",
            progress = ((startCrates - remCrates).toFloat() / startCrates.coerceAtLeast(1)).coerceIn(0.05f, 1f)
        )
        B5TurnPill(text = status, accent = VaultPalette.Gold)

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF151934),
            border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.7f)),
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
            ) {
                for (r in 0..5) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (c in 0..5) {
                            val cell = grid[r][c]
                            val isSel = selected == (r to c)
                            val isCrate = cell.crateHp > 0
                            Surface(
                                onClick = {
                                    if (finished || isCrate) return@Surface
                                    val prev = selected
                                    if (prev == null) {
                                        selected = r to c; store.playTap()
                                    } else if (prev == (r to c)) {
                                        selected = null
                                    } else if (abs(prev.first - r) + abs(prev.second - c) == 1) {
                                        selected = null
                                        swapCells(prev, r to c)
                                    } else {
                                        selected = r to c; store.playTap()
                                    }
                                },
                                shape = RoundedCornerShape(11.dp),
                                color = when {
                                    isCrate -> if (cell.crateHp == 2) Color(0xFF78350F) else Color(0xFF92400E)
                                    isSel -> VaultPalette.Gold.copy(alpha = 0.35f)
                                    else -> Color(0xFF1E294B)
                                },
                                border = BorderStroke(
                                    width = if (isSel) 2.2.dp else 1.2.dp,
                                    color = when {
                                        isSel -> VaultPalette.Gold
                                        isCrate -> Color(0xFFF59E0B)
                                        else -> ROYAL_GEMS[cell.colorIdx.coerceIn(0, 4)].second.copy(alpha = 0.45f)
                                    }
                                ),
                                modifier = Modifier.weight(1f).aspectRatio(1f)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (isCrate) {
                                        Text(if (cell.crateHp == 2) "🧱" else "📦", fontSize = 22.sp)
                                    } else {
                                        Text(ROYAL_GEMS[cell.colorIdx.coerceIn(0, 4)].first, fontSize = 22.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5ToolButton("ROCKET ($rocketsLeft)", Icons.Rounded.RocketLaunch, Modifier.weight(1f), enabled = rocketsLeft > 0 && !finished) {
                fireRoyalRocket()
            }
            B5PrimaryButton("KING TNT ($tntLeft)", Icons.Rounded.LocalFireDepartment, Modifier.weight(1.1f), enabled = tntLeft > 0 && !finished) {
                fireRoyalTnt()
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════════
// #005 TOWNSHIP FARM & CITY ("TOWNSHIP_FARM") — Zero-Wait Isometric Farm & Train
// ═══════════════════════════════════════════════════════════════════════════════

private data class FarmPlot(val cropType: Int = 0, val growthPct: Float = 0f) // 0=Empty, 1=Wheat, 2=Corn, 3=Carrot

@Composable
fun TownshipFarmCityEngine(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val haptic = LocalHapticFeedback.current
    val sessionKey = state.gameSessionKey
    val level = remember(sessionKey) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val diff = remember(level) { InfiniteLevelDifficulty.forLevel(level, gameNumber = game.number) }
    val coinGoal = 320 + (level - 1) * 140

    var plots by remember(sessionKey) {
        mutableStateOf(
            List(6) { idx -> if (idx < 2) FarmPlot(cropType = 1, growthPct = 1f) else FarmPlot() }
        )
    }
    var selectedSeed by remember(sessionKey) { mutableStateOf(1) } // 1=Wheat, 2=Corn, 3=Carrot
    var wheat by remember(sessionKey) { mutableStateOf(2) }
    var corn by remember(sessionKey) { mutableStateOf(1) }
    var carrots by remember(sessionKey) { mutableStateOf(0) }
    var bread by remember(sessionKey) { mutableStateOf(1) }
    var coins by remember(sessionKey) { mutableStateOf(60) }
    var ordersDone by remember(sessionKey) { mutableStateOf(0) }
    var status by remember(sessionKey) { mutableStateOf("Tap plots to plant & harvest in 3s — zero real-time waits!") }
    var won by remember(sessionKey) { mutableStateOf(false) }

    var animTick by remember(sessionKey) { mutableStateOf(0f) }

    // Fast offline growth loop (3–4 seconds per crop — zero multi-hour Play Store wait timers!)
    LaunchedEffect(sessionKey, won) {
        while (!won) {
            kotlinx.coroutines.delay(90L)
            animTick += 0.14f
            plots = plots.map { p ->
                if (p.cropType > 0 && p.growthPct < 1f) {
                    val rate = when (p.cropType) {
                        1 -> 0.04f // Wheat: ~2.2s
                        2 -> 0.03f // Corn: ~3.0s
                        else -> 0.025f // Carrot: ~3.6s
                    }
                    p.copy(growthPct = (p.growthPct + rate).coerceAtMost(1f))
                } else p
            }
        }
    }

    fun checkGoal(newCoins: Int) {
        if (newCoins >= coinGoal && !won) {
            won = true
            store.recordVaultWin(game, newCoins + ordersDone * 50, "Township Lv.$level Thriving! Earned £$newCoins!")
        }
    }

    fun tapPlot(idx: Int) {
        if (won) return
        val p = plots[idx]
        if (p.cropType == 0) {
            plots = plots.toMutableList().apply { this[idx] = FarmPlot(cropType = selectedSeed, growthPct = 0.08f) }
            store.playTap()
            status = "Planted ${listOf("", "Wheat", "Corn", "Carrots")[selectedSeed]}! Ready in ~3s."
        } else if (p.growthPct >= 1f) {
            when (p.cropType) {
                1 -> wheat += 2
                2 -> corn += 2
                3 -> carrots += 2
            }
            plots = plots.toMutableList().apply { this[idx] = FarmPlot() }
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            store.playGood(2)
            status = "Harvested +2 ${listOf("", "Wheat", "Corn", "Carrots")[p.cropType]}!"
        }
    }

    fun bakeBread() {
        if (won || wheat < 2) {
            store.playError()
            status = "Need 2 Wheat to bake Golden Bread!"
            return
        }
        wheat -= 2
        bread += 1
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        store.playGood(3)
        status = "Bakery fresh! +1 Golden Bread baked."
    }

    fun dispatchTrainOrder() {
        if (won) return
        if (bread >= 1 && corn >= 1) {
            bread -= 1
            corn -= 1
            coins += 110
            ordersDone++
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            store.playChipClink()
            status = "🚂 Express Train Dispatched! +£110 Coins!"
            checkGoal(coins)
        } else if (wheat >= 2 || carrots >= 2) {
            if (carrots >= 2) carrots -= 2 else wheat -= 2
            coins += 75
            ordersDone++
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            store.playChipClink()
            status = "🚁 Helicopter Delivery Complete! +£75 Coins!"
            checkGoal(coins)
        } else {
            store.playError()
            status = "Harvest crops or bake Bread to fill Train/Heli orders!"
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        VaultStatBar(
            listOf(
                "COINS" to "£$coins/£$coinGoal",
                "BARN" to "🌾$wheat 🌽$corn 🥕$carrots",
                "BAKERY" to "🍞$bread"
            )
        )
        B5TierProgress(
            left = "🏡 Little Farm Town Lv.$level (${diff.tier.label})",
            right = "$ordersDone Orders Shipped",
            progress = (coins.toFloat() / coinGoal).coerceIn(0.05f, 1f)
        )
        B5TurnPill(text = status, accent = Color(0xFF22C55E))

        // 2.5D Illustrated Valley Farm Panorama + Interactive Plowed Soil Plots
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF14532D),
            border = BorderStroke(2.dp, Color(0xFF4ADE80).copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color(0xFF166534), Color(0xFF14532D))))
            ) {
                // Illustrated 2.5D Farm Horizon (Sunlit Sky, Rolling Hills, Red Barn, Silo, Spinning Windmill & Cow)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp)
                ) {
                    val w = size.width
                    val h = size.height

                    // Sunlit sky gradient
                    drawRect(Brush.verticalGradient(listOf(Color(0xFF38BDF8), Color(0xFF93C5FD), Color(0xFFFEF08A).copy(alpha = 0.75f))))

                    // Warm sun + glow
                    val sunCenter = Offset(w * 0.84f, h * 0.24f)
                    drawCircle(Color(0xFFFDE047).copy(alpha = 0.28f), 26f, sunCenter)
                    drawCircle(Color(0xFFFEF08A), 14f, sunCenter)

                    // Soft drifting clouds
                    val cloudShift = (animTick * 6f) % (w + 90f)
                    val cx = cloudShift - 45f
                    drawOval(Color.White.copy(alpha = 0.85f), Offset(cx, h * 0.14f), Size(46f, 16f))
                    drawOval(Color.White.copy(alpha = 0.85f), Offset(cx + 12f, h * 0.08f), Size(28f, 14f))

                    // Distant emerald rolling hills
                    val backHill = Path().apply {
                        moveTo(0f, h * 0.72f)
                        quadraticTo(w * 0.28f, h * 0.42f, w * 0.56f, h * 0.66f)
                        quadraticTo(w * 0.80f, h * 0.48f, w, h * 0.64f)
                        lineTo(w, h)
                        lineTo(0f, h)
                        close()
                    }
                    drawPath(backHill, Color(0xFF22C55E))

                    // Foreground meadow
                    drawRect(Color(0xFF16A34A), Offset(0f, h * 0.68f), Size(w, h * 0.32f))

                    // Grain Silo (left of barn)
                    val barnX = w * 0.14f
                    val barnY = h * 0.36f
                    drawRoundRect(Color(0xFFE2E8F0), Offset(barnX - 24f, barnY + 2f), Size(20f, 38f), CornerRadius(8f, 8f))
                    drawOval(Color(0xFF94A3B8), Offset(barnX - 24f, barnY - 5f), Size(20f, 14f))

                    // Iconic Red Wooden Barn + Gambrel Roof + White X-Doors
                    drawRect(Color(0xFFB91C1C), Offset(barnX, barnY + 12f), Size(48f, 30f))
                    val roof = Path().apply {
                        moveTo(barnX - 6f, barnY + 14f)
                        lineTo(barnX + 24f, barnY - 6f)
                        lineTo(barnX + 54f, barnY + 14f)
                        close()
                    }
                    drawPath(roof, Color(0xFF7F1D1D))
                    drawPath(roof, Color.White.copy(alpha = 0.85f), style = Stroke(2f))
                    // Barn X-Door
                    drawRect(Color(0xFF991B1B), Offset(barnX + 14f, barnY + 22f), Size(20f, 20f))
                    drawRect(Color.White, Offset(barnX + 14f, barnY + 22f), Size(20f, 20f), style = Stroke(1.8f))
                    drawLine(Color.White, Offset(barnX + 14f, barnY + 22f), Offset(barnX + 34f, barnY + 42f), 1.6f)
                    drawLine(Color.White, Offset(barnX + 34f, barnY + 22f), Offset(barnX + 14f, barnY + 42f), 1.6f)

                    // Spinning Wooden Windmill (right-center hill)
                    val wmX = w * 0.66f
                    val wmBaseY = h * 0.72f
                    val wmTower = Path().apply {
                        moveTo(wmX - 11f, wmBaseY)
                        lineTo(wmX - 5f, wmBaseY - 40f)
                        lineTo(wmX + 5f, wmBaseY - 40f)
                        lineTo(wmX + 11f, wmBaseY)
                        close()
                    }
                    drawPath(wmTower, Color(0xFFD97706))
                    val hub = Offset(wmX, wmBaseY - 37f)
                    for (b in 0..3) {
                        val ang = animTick * 1.1f + b * (PI.toFloat() / 2f)
                        val tip = Offset(hub.x + cos(ang) * 22f, hub.y + sin(ang) * 22f)
                        drawLine(Color(0xFFFEF3C7), hub, tip, 3.2f, StrokeCap.Round)
                    }
                    drawCircle(Color(0xFF78350F), 4f, hub)

                    // Grazing Spotted Dairy Cow on meadow (center)
                    val cowX = w * 0.44f + sin(animTick * 0.5f) * 8f
                    val cowY = h * 0.77f
                    drawOval(Color.White, Offset(cowX - 12f, cowY - 7f), Size(24f, 13f))
                    drawCircle(Color(0xFF1E293B), 3.5f, Offset(cowX - 3f, cowY - 1f))
                    drawCircle(Color(0xFF1E293B), 2.8f, Offset(cowX + 5f, cowY - 3f))
                    drawCircle(Color.White, 5.5f, Offset(cowX + 13f, cowY - 4f))
                    drawLine(Color(0xFF334155), Offset(cowX - 8f, cowY + 5f), Offset(cowX - 8f, cowY + 11f), 2.2f)
                    drawLine(Color(0xFF334155), Offset(cowX + 6f, cowY + 5f), Offset(cowX + 6f, cowY + 11f), 2.2f)

                    // Wooden White Picket Fence along bottom edge of panorama
                    drawLine(Color(0xFFFEF3C7), Offset(0f, h - 7f), Offset(w, h - 7f), 2.5f)
                    for (fx in 10..w.toInt() step 22) {
                        drawLine(Color(0xFFFEF3C7), Offset(fx.toFloat(), h - 14f), Offset(fx.toFloat(), h), 2.5f)
                    }
                }

                // 6 Interactive Plowed Soil Plots
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)
                ) {
                    for (r in 0..1) {
                        Row(modifier = Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            for (c in 0..2) {
                                val idx = r * 3 + c
                                val p = plots[idx]
                                val ready = p.cropType > 0 && p.growthPct >= 1f
                                Surface(
                                    onClick = { tapPlot(idx) },
                                    shape = RoundedCornerShape(16.dp),
                                    color = when {
                                        ready -> Color(0xFF713F12)
                                        p.cropType > 0 -> Color(0xFF451A03)
                                        else -> Color(0xFF5C3A21)
                                    },
                                    border = BorderStroke(
                                        width = if (ready) 2.4.dp else 1.4.dp,
                                        color = if (ready) Color(0xFFFACC15) else Color(0xFFA16207)
                                    ),
                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                ) {
                                    Box(modifier = Modifier.fillMaxSize()) {
                                        // Plowed soil furrow lines & growing crop stalks
                                        Canvas(modifier = Modifier.fillMaxSize()) {
                                            val pw = size.width
                                            val ph = size.height
                                            for (row in 1..4) {
                                                val ry = ph * (row * 0.21f)
                                                drawLine(
                                                    color = Color(0xFF291407).copy(alpha = 0.55f),
                                                    start = Offset(8f, ry),
                                                    end = Offset(pw - 8f, ry),
                                                    strokeWidth = 3f,
                                                    cap = StrokeCap.Round
                                                )
                                            }
                                            if (p.cropType > 0) {
                                                val stalkH = (ph * 0.34f) * p.growthPct.coerceIn(0.2f, 1f)
                                                val stalkColor = when {
                                                    ready && p.cropType == 1 -> Color(0xFFFACC15)
                                                    ready && p.cropType == 2 -> Color(0xFFFDE047)
                                                    ready && p.cropType == 3 -> Color(0xFFF97316)
                                                    else -> Color(0xFF4ADE80)
                                                }
                                                for (sx in listOf(0.24f, 0.50f, 0.76f)) {
                                                    drawLine(
                                                        color = Color(0xFF22C55E),
                                                        start = Offset(pw * sx, ph * 0.72f),
                                                        end = Offset(pw * sx, ph * 0.72f - stalkH),
                                                        strokeWidth = 4f,
                                                        cap = StrokeCap.Round
                                                    )
                                                    drawCircle(
                                                        color = stalkColor,
                                                        radius = 5.5f * p.growthPct.coerceIn(0.4f, 1f),
                                                        center = Offset(pw * sx, ph * 0.72f - stalkH)
                                                    )
                                                }
                                            }
                                        }
                                        Column(
                                            modifier = Modifier.fillMaxSize().padding(6.dp),
                                            verticalArrangement = Arrangement.Center,
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text(
                                                when {
                                                    p.cropType == 0 -> "🌱"
                                                    ready -> listOf("", "🌾", "🌽", "🥕")[p.cropType]
                                                    else -> "🌿"
                                                },
                                                fontSize = 24.sp
                                            )
                                            Spacer(Modifier.height(2.dp))
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = Color(0xAA0F172A)
                                            ) {
                                                Text(
                                                    when {
                                                        p.cropType == 0 -> "PLANT"
                                                        ready -> "HARVEST!"
                                                        else -> "${(p.growthPct * 100).toInt()}%"
                                                    },
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Black,
                                                    color = if (ready) Color(0xFFFDE047) else Color(0xFFE2E8F0),
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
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

        // Seed Selector Pills
        B5ModePills(
            options = listOf("🌾 WHEAT", "🌽 CORN", "🥕 CARROT"),
            selected = selectedSeed - 1,
            onSelect = { selectedSeed = it + 1; store.playTap() }
        )

        // Bakery & Train Dispatch Controls
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5ToolButton("BAKE BREAD", Icons.Rounded.BakeryDining, Modifier.weight(1f)) { bakeBread() }
            B5PrimaryButton("SHIP ORDER", Icons.Rounded.Train, Modifier.weight(1.2f)) { dispatchTrainOrder() }
        }
    }
}
