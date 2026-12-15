package com.topgames.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import kotlin.math.abs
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
