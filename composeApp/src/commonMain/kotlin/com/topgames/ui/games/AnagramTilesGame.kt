package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.AnagramTiles
import com.topgames.core.games.AnagramTilesState
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.sin
import kotlin.random.Random

// Anagram Tiles: ivory tiles on a walnut rack, found words pinned to a green baize board above.

@Composable
internal fun AnagramTilesGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) = WordFiles("common", "dictionary") {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<AnagramTilesState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.rack.length in 5..9 && it.rack.toList().sorted() == it.base.toList().sorted() }
        PreparePuzzle(session, saved, { if (endless) AnagramTiles.endless(prefs.number("grade", 1), Random.nextInt(1, Int.MAX_VALUE)) else AnagramTiles.new(level) }) { first -> AnagramTilesTable(game, state, store, prefs, endless, first) }
    }
}

/** Where the parts of the board sit. */
private class AnagramGeometry(val area: Size, val n: Int) {
    val tile = minOf(area.width / (n + 1.1f), area.height * .13f)
    val rackY = area.height - tile * .95f
    val trayY = rackY - tile * 1.45f
    val wallBottom = trayY - tile * .8f
    fun slot(i: Int, y: Float) = Offset(area.width / 2 + (i - (n - 1) / 2f) * tile * 1.04f, y)
    fun rack(i: Int) = slot(i, rackY - tile * .12f)
    fun tray(i: Int) = slot(i, trayY)
    fun hit(p: Offset, at: Offset) = Rect(at - Offset(tile * .5f, tile * .5f), Size(tile, tile)).contains(p)
}

@Composable
private fun AnagramTilesTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: AnagramTilesState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    var now by remember(session) { mutableStateOf(first) }
    var finished by remember(session) { mutableStateOf(false) }; var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    var picked by remember(session) { mutableStateOf<List<Int>>(emptyList()) }
    var order by remember(session, now.seed) { mutableStateOf(now.rack.indices.toList()) }
    var hint by remember(session) { mutableStateOf<AnagramTiles.Hint?>(null) }; var options by remember(session) { mutableStateOf(false) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var note by remember(session) { mutableStateOf<String?>(null) }; var noteJob by remember(session) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var fresh by remember(session) { mutableStateOf("") }; val pin = remember(session) { Animatable(0f) }
    val glow = remember(session) { Animatable(0f) }; val shake = remember(session) { Animatable(0f) }
    var boardPx by remember { mutableStateOf(Size(1f, 1f)) }
    val ink = rememberPuzzleInk(); val n = now.rack.length
    val spots = remember(session, now.seed) { List(n) { Animatable(Offset(boardPx.width / 2, boardPx.height + 200f), Offset.VectorConverter) } }
    LaunchedEffect(session) { while (true) { glow.animateTo(1f, tween(650)); glow.animateTo(0f, tween(650)) } }
    // Every tile glides to its place on the rack or in the tray.
    LaunchedEffect(picked, order, boardPx, now.seed) {
        val g = AnagramGeometry(boardPx, n)
        for (t in 0 until n) { val k = picked.indexOf(t); val to = if (k >= 0) g.tray(k) else g.rack(order.indexOf(t)); launch { spots[t].animateTo(to, spring(dampingRatio = .72f, stiffness = 520f)) } }
    }

    fun say(words: String) { note = words; noteJob?.cancel(); noteJob = scope.launch { delay(1900); note = null } }
    fun finish() {
        if (finished) return
        finished = true; hint = null; if (!now.settled) now = now.copy(settled = true)
        scope.launch {
            delay(450); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            for (k in 0..4) { store.playClip("wheel_note_${k + 3}.wav", gain = .65f); delay(100) }
            if (endless) {
                cheer = "Rack ${now.racks + 1} done!"; delay(1200); cheer = null; store.updateVaultBestScore(game, now.score)
                now = AnagramTiles.endless(now.grade, Random.nextInt(1, Int.MAX_VALUE), now.racks + 1, now.score, listOf(now.base)); picked = emptyList(); finished = false
            } else { cheer = AnagramTiles.praise(now); delay(1000); kept = false; store.recordVaultWin(game, now.score, AnagramTiles.praise(now), AnagramTiles.stars(now)) }
        }
    }
    fun pick(t: Int) { if (finished || t in picked) return; picked = picked + t; store.playClip("anagram_tile.wav", picked.size, .55f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    fun unpick(t: Int) { if (finished) return; picked = picked - t; store.playClip("word_back.wav", gain = .4f) }
    fun clear() { if (picked.isNotEmpty()) { picked = emptyList(); store.playClip("word_back.wav", gain = .4f) } }
    fun mix() { if (finished) return; picked = emptyList(); order = order.shuffled(); store.playClip("wheel_shuffle.wav", gain = .55f) }
    fun play() {
        if (finished || picked.isEmpty()) return
        val wasWon = AnagramTiles.won(now)
        when (val t = AnagramTiles.send(now, picked)) {
            is AnagramTiles.Try.Refused -> { say(t.why); if (picked.size >= 3) now = now.copy(slips = now.slips + 1); store.playClip("word_no.wav", gain = .4f); scope.launch { shake.snapTo(1f); shake.animateTo(0f, tween(400, easing = LinearEasing)) } }
            is AnagramTiles.Try.Found -> {
                val g = AnagramGeometry(boardPx, n)
                for ((k, tl) in picked.withIndex()) sparks.burst(g.tray(k), if (t.all) Color(0xFFFFD45E) else Color(0xFF8BD3A8), g.tile, 4, .6f)
                now = t.state; fresh = t.word; picked = emptyList(); if (hint?.word == t.word) hint = null
                scope.launch { pin.snapTo(1f); pin.animateTo(0f, spring(dampingRatio = .5f, stiffness = 260f)) }
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (t.all) { store.playClip("hive_pangram.wav", gain = .6f); sparks.say("Every tile! +${t.points}", Offset(boardPx.width / 2, g.trayY - g.tile), Color(0xFFFFD45E), true) }
                else { store.playClip("word_found_${(t.word.length - 2).coerceIn(1, 3)}.wav", gain = .6f); sparks.say("+${t.points}", g.tray(0) + Offset(-g.tile * .2f, -g.tile * .8f), Color(0xFFFFF2C4), false) }
                if (!wasWon && AnagramTiles.won(now)) { if (AnagramTiles.gotAll(now)) finish() else say(if (endless) "Goal reached! Find the long word or tap Next rack" else "Goal reached! Find the long word or tap Finish") }
                else if (AnagramTiles.won(now) && t.all) finish()
                else if (AnagramTiles.answers(now.rack).all { it in now.found }) finish()
            }
        }
    }
    fun askHint() { if (finished) return; val h = AnagramTiles.hint(now, hint) ?: return; hint = h; now = now.copy(hints = now.hints + 1); picked = emptyList(); store.playClip("marimba_win_note.wav", -5, .5f) }

    PuzzleRoom({ k, _ ->
        val c = wordLetterOf(k)
        when {
            options -> false
            c != null -> { now.rack.indices.firstOrNull { now.rack[it] == c && it !in picked }?.let { pick(it) } ?: store.playClip("word_no.wav", gain = .25f); true }
            k == Key.Backspace -> { picked.lastOrNull()?.let { unpick(it) }; true }
            k == Key.Enter || k == Key.NumPadEnter -> { play(); true }
            k == Key.Spacebar -> { mix(); true }
            k == Key.Escape -> { clear(); hint = null; true }
            else -> false
        }
    }) { low ->
        GameTable(
            ratio = { wide -> if (wide) 1.05f else .82f }, side = if (low) 330.dp else 370.dp,
            top = { m, _ ->
                val s = now
                val title = if (endless) "Endless  ·  ${AnagramTiles.Grades[s.grade]}  ·  ${s.racks} racks" else "Level ${s.level}  ·  ${s.rack.length} tiles"
                val value = if (AnagramTiles.won(s)) "Goal reached  ·  ${s.score} points" else "${s.found.size} of ${s.goal} words"
                PuzzleTop(m, title, value, (s.found.size / s.goal.toFloat()).coerceAtMost(1f), { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.words, "Show me", { hint?.let { h -> picked = AnagramTiles.placesFor(now.rack, h.word.take(h.show)); hint = null } }, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(if (low) 6.dp else 9.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            LookButton(if (picked.isEmpty()) "Tap the tiles" else "Play ${picked.joinToString("") { now.rack[it].uppercase() }}", Modifier.weight(1f), height = if (low) 48.dp else 58.dp) { play() }
                            if (AnagramTiles.won(now) && !finished) LookButton(if (endless) "Next rack" else "Finish", quiet = true, height = if (low) 48.dp else 58.dp) { finish() }
                        }
                        val list = listOf(
                            PuzzleTool(Icons.Rounded.Shuffle, "Shuffle", ready = !finished) { mix() },
                            PuzzleTool(Icons.AutoMirrored.Rounded.Backspace, "Clear", ready = picked.isNotEmpty()) { clear() },
                            PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !finished) { askHint() },
                            endlessTool(store, game.id, endless, true),
                        )
                        if (low) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) { list.forEach { RoundTool(it) } }
                        else Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { list.forEach { t -> ToolTile(Modifier.weight(1f).height(64.dp), t.icon, t.label, left = t.left, ready = t.ready, onClick = t.onClick) } }
                    }
                }
            }
        ) { _ ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize().onSizeChanged { boardPx = Size(it.width.toFloat(), it.height.toFloat()) }
                    .semantics { contentDescription = "Tiles: ${now.rack.uppercase().toList().joinToString(" ")}. Found: ${now.found.joinToString(", ")}." }
                    .pointerInput(session, now.seed) {
                        detectTapGestures { p ->
                            val g = AnagramGeometry(Size(size.width.toFloat(), size.height.toFloat()), now.rack.length)
                            picked.withIndex().firstOrNull { (k, _) -> g.hit(p, g.tray(k)) }?.let { unpick(it.value); return@detectTapGestures }
                            order.withIndex().firstOrNull { (k, t) -> t !in picked && g.hit(p, g.rack(k)) }?.let { pick(it.value) }
                        }
                    }) {
                    val s = now; val g = AnagramGeometry(size, n)
                    drawAnagramBoard(ink, g, s, fresh, pin.value, Look.dark)
                    drawAnagramRack(g)
                    val jig = sin(shake.value * 28f) * shake.value * g.tile * .12f
                    val glowing = hint?.let { AnagramTiles.placesFor(s.rack, it.word.take(it.show)) } ?: emptyList()
                    for (t in 0 until n) {
                        val inTray = t in picked; val at = spots[t].value + Offset(if (inTray) jig else 0f, 0f)
                        drawAnagramTile(ink, at, g.tile, s.rack[t], if (t in glowing && !inTray) (if (t == glowing.first()) .55f + .45f * glow.value else .4f) else 0f)
                    }
                }
                SparkLayer(sparks, Modifier.fillMaxSize())
                Box(Modifier.align(Alignment.TopCenter).padding(top = 2.dp)) { WordNote(note) }
                Cheer(cheer)
            }
        }
        OptionsSheet(options, "Options", { options = false }) {
            if (endless) ChoiceRow("Rack size", "Starts a new rack", AnagramTiles.Grades, now.grade) { prefs.set("grade", it); options = false; now = AnagramTiles.endless(it, Random.nextInt(1, Int.MAX_VALUE)); picked = emptyList(); finished = false; hint = null }
            Text("Tap tiles to spell a word of three letters or more, then play it. Longer words and rarer letters score more. A word that uses every tile is worth 50 extra points. Reach the goal to finish the level; there is no clock.", color = Look.InkSoft, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(4.dp))
        }
    }
}

// ==================== DRAWING ====================

/** The green baize board with the found words pinned on it, longest first, and how many are still hidden of each length. */
private fun DrawScope.drawAnagramBoard(ink: PuzzleInk, g: AnagramGeometry, s: AnagramTilesState, fresh: String, pin: Float, dark: Boolean) {
    val o = Offset(g.area.width * .02f, 0f); val sz = Size(g.area.width * .96f, g.wallBottom); val r = CornerRadius(g.tile * .35f)
    drawRoundRect(Color.Black.copy(alpha = .25f), o + Offset(0f, g.tile * .08f), sz, r)
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFF8A5A33), Color(0xFF5E3A1E)), o, o + Offset(sz.width, sz.height)), o, sz, r)
    val inset = g.tile * .16f; val io = o + Offset(inset, inset); val isz = Size(sz.width - inset * 2, sz.height - inset * 2)
    drawRoundRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF1E4D3A), Color(0xFF163C2D)) else listOf(Color(0xFF2F7A57), Color(0xFF245F45)), io.y, io.y + isz.height), io, isz, CornerRadius(r.x * .7f))
    // A faint felt weave.
    for (k in 0 until 18) drawLine(Color.White.copy(alpha = .025f), Offset(io.x, io.y + isz.height * k / 18f), Offset(io.x + isz.width, io.y + isz.height * k / 18f), 1f)
    val all = AnagramTiles.answers(s.rack); val lengths = (s.rack.length downTo 3).filter { len -> all.any { it.length == len } || s.found.any { it.length == len } }
    // Each length gets a heading and rows of found words; the size shrinks only when the words would not fit.
    val groups = lengths.map { len -> len to s.found.filter { it.length == len } }
    val left = io.x + isz.width * .04f; val right = io.x + isz.width * .96f
    fun rowsOf(got: List<String>, small: Float): Int { var rows = 1; var x = left; for (w in got) { val wide = w.length * small * .98f; if (x + wide > right && x > left) { rows++; x = left }; x += wide + small * .5f }; return rows }
    fun need(small: Float) = groups.sumOf { (_, got) -> (small * .8f + rowsOf(got, small) * small * 1.12f + small * .3f).toDouble() }.toFloat() + small * .3f
    var small = minOf(g.tile * .72f, isz.width / 12f); while (small > 6f && need(small) > isz.height) small *= .92f
    var y = io.y + small * .3f
    for ((len, got) in groups) {
        val total = maxOf(all.count { it.length == len }, got.size)
        with(ink) { word("$len letters  ·  ${got.size} of $total", Offset(io.x + isz.width / 2, y + small * .38f), maxOf(small * .5f, 11f), Color(0xFFCFE8D9), FontWeight.Bold) }
        y += small * .8f
        var x = left
        for (w in got) {
            val wide = w.length * small * .98f
            if (x + wide > right && x > left) { x = left; y += small * 1.12f }
            val lift = if (w == fresh) pin else 0f
            for ((k, ch) in w.withIndex()) drawAnagramMini(ink, Offset(x + k * small * .98f + small / 2, y + small / 2 - lift * small * .6f), small * (1f + lift * .25f), ch, w.length == s.rack.length)
            x += wide + small * .5f
        }
        // A faint empty row until a word of this length is found.
        if (got.isEmpty()) drawRoundRect(Color.White.copy(alpha = .06f), Offset(left, y + small * .06f), Size(right - left, small * .88f), CornerRadius(small * .2f))
        y += small * 1.12f + small * .3f
    }
}

private fun DrawScope.drawAnagramMini(ink: PuzzleInk, c: Offset, s: Float, ch: Char, gold: Boolean) {
    val o = c - Offset(s * .46f, s * .46f); val face = if (gold) Color(0xFFFFD86B) else Color(0xFFFFF4DD)
    drawRoundRect(Color.Black.copy(alpha = .3f), o + Offset(0f, s * .06f), Size(s * .92f, s * .92f), CornerRadius(s * .16f))
    drawRoundRect(face, o, Size(s * .92f, s * .92f), CornerRadius(s * .16f))
    with(ink) { word(ch.uppercase(), c, s * .58f, Color(0xFF3B2A1A), FontWeight.Black) }
}

private fun DrawScope.drawAnagramRack(g: AnagramGeometry) {
    val w = g.tile * (g.n * 1.04f + .5f); val x = g.area.width / 2 - w / 2; val y = g.rackY + g.tile * .2f
    // The tray slots, faint, where a word is built.
    for (i in 0 until g.n) { val p = g.tray(i); drawRoundRect(Color.Black.copy(alpha = .14f), p - Offset(g.tile * .46f, g.tile * .46f), Size(g.tile * .92f, g.tile * .92f), CornerRadius(g.tile * .18f)) }
    drawRoundRect(Color.Black.copy(alpha = .3f), Offset(x, y + g.tile * .12f), Size(w, g.tile * .5f), CornerRadius(g.tile * .14f))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF9C6A3F), Color(0xFF6A4222), Color(0xFF4E2F17)), y, y + g.tile * .5f), Offset(x, y), Size(w, g.tile * .5f), CornerRadius(g.tile * .14f))
    drawLine(Color.White.copy(alpha = .25f), Offset(x + g.tile * .1f, y + g.tile * .04f), Offset(x + w - g.tile * .1f, y + g.tile * .04f), g.tile * .03f)
}

private fun DrawScope.drawAnagramTile(ink: PuzzleInk, c: Offset, s: Float, ch: Char, hint: Float) {
    val size = s * .92f; val o = c - Offset(size / 2, size / 2); val rr = CornerRadius(size * .14f)
    drawRoundRect(Color.Black.copy(alpha = .3f), o + Offset(size * .03f, size * .08f), Size(size, size), rr)
    drawRoundRect(Color(0xFFC9AE84), o, Size(size, size), rr)
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFFFFF8E8), Color(0xFFF3E2C0)), o, o + Offset(size, size)), o, Size(size, size * .93f), rr)
    drawRoundRect(Color.White.copy(alpha = .6f), o + Offset(size * .1f, size * .06f), Size(size * .5f, size * .06f), CornerRadius(size * .03f))
    if (hint > 0f) drawRoundRect(Color(0xFFFFB300).copy(alpha = hint), o - Offset(size * .06f, size * .06f), Size(size * 1.12f, size * 1.06f), CornerRadius(size * .2f), style = Stroke(size * .08f))
    with(ink) {
        word(ch.uppercase(), c + Offset(-size * .03f, -size * .04f), size * .6f, Color(0xFF2E2118), FontWeight.Black)
        word("${AnagramTiles.value(ch)}", c + Offset(size * .3f, size * .27f), size * .2f, Color(0xFF6B5440), FontWeight.Bold)
    }
}

// ==================== COVER AND GUIDE ====================

private val AnagramSample = AnagramTilesState("dnaegr", "garden", found = listOf("garden", "range", "anger", "grade", "dear", "end", "red", "age"), goal = 6)

private fun DrawScope.anagramMini(ink: PuzzleInk, s: AnagramTilesState, area: Size, at: Offset, picked: List<Int> = emptyList(), glowing: List<Int> = emptyList(), glow: Float = 0f, fresh: String = "", pin: Float = 0f) {
    val g = AnagramGeometry(area, s.rack.length)
    translate(at.x, at.y) {
        drawAnagramBoard(ink, g, s, fresh, pin, false); drawAnagramRack(g)
        for (t in s.rack.indices) { val k = picked.indexOf(t); drawAnagramTile(ink, if (k >= 0) g.tray(k) else g.rack(t), g.tile, s.rack[t], if (t in glowing) .5f + .5f * glow else 0f) }
    }
}

internal val AnagramTilesCover: DrawScope.(TextMeasurer) -> Unit = { m ->
    val ink = PuzzleInk(m); val h = size.height * .96f; val w = minOf(size.width * .62f, h * .82f)
    anagramMini(ink, AnagramSample, Size(w, w / .82f).let { if (it.height > h) Size(h * .82f, h) else it }, Offset((size.width - w) / 2, size.height * .02f), picked = listOf(5, 3, 0))
}

internal val AnagramTilesGuide = listOf(
    GuidePage("Tap tiles to spell", "Tap tiles to build a word of three letters or more, then play it. Tap a tile again to send it back.", 4.0f) { t, m ->
        val ink = PuzzleInk(m); val h = size.height * .98f; val w = minOf(size.width * .7f, h * .82f); val s = AnagramSample.copy(found = listOf("dear", "end"))
        val word = listOf(5, 3, 0); val k = ((t - .4f) / 1.5f).coerceIn(0f, 1f); val n = (k * 3.99f).toInt()
        anagramMini(ink, s, Size(w, w / .82f), Offset((size.width - w) / 2, 0f), picked = word.take(n))
        val g = AnagramGeometry(Size(w, w / .82f), 6); val tip = word[minOf(n, 2)]
        drawFinger(Offset((size.width - w) / 2, 0f) + g.rack(tip) + Offset(g.tile * .2f, g.tile * .3f), size.width * .1f, smooth(t, .1f, .4f) * (1f - smooth(t, 2.2f, 2.6f)), (t * 2f) % 1f < .4f && t < 2.2f)
    },
    GuidePage("Pin up your words", "Each word you find goes on the board. Longer words and rarer letters score more.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val h = size.height * .98f; val w = minOf(size.width * .7f, h * .82f)
        anagramMini(ink, AnagramSample.copy(found = listOf("dear", "end", "red")), Size(w, w / .82f), Offset((size.width - w) / 2, 0f), fresh = "red", pin = 1f - smooth(t, .3f, 1.2f))
    },
    GuidePage("Use every tile", "One word uses all the tiles. Finding it is worth 50 extra points and a gold row.", 3.6f) { _, m ->
        val ink = PuzzleInk(m); val h = size.height * .98f; val w = minOf(size.width * .7f, h * .82f)
        anagramMini(ink, AnagramSample, Size(w, w / .82f), Offset((size.width - w) / 2, 0f))
    },
    GuidePage("No clock, no stress", "Reach the goal to finish. Shuffle mixes the tiles and Hint lights the first letters. Endless keeps going.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val h = size.height * .98f; val w = minOf(size.width * .7f, h * .82f)
        anagramMini(ink, AnagramSample.copy(found = listOf("dear")), Size(w, w / .82f), Offset((size.width - w) / 2, 0f), glowing = listOf(5), glow = (sin(t * 4f) + 1f) / 2f)
    }
)
