package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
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
import com.topgames.core.games.Rescue
import com.topgames.core.games.RescueState
import com.topgames.core.games.wordGridTouching
import com.topgames.core.games.wordGridTrace
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// Word Rescue: a glass well floating in space, full of moonstone letter blocks. Little round friends are stuck in it.
// Trace words to clear blocks; a friend that reaches the glowing floor floats home in a bubble.

@Composable
internal fun RescueGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) = WordFiles("common", "dictionary") {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<RescueState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.columns.size == Rescue.COLS && it.ids.size == Rescue.COLS && !it.over }
        PreparePuzzle(session, saved, { if (endless) Rescue.endless(prefs.number("grade", 1), Random.nextInt(1, Int.MAX_VALUE)) else Rescue.new(level) }) { first -> RescueTable(game, state, store, prefs, endless, first) }
    }
}

/** Where a block is drawn while it falls: column and row as fractions. */
private class RescueFall(val from: Map<Int, Offset>)

@Composable
private fun RescueTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: RescueState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    var now by remember(session) { mutableStateOf(first) }
    /** What the well shows while blocks are still falling; the saved game is already [now]. */
    var view by remember(session) { mutableStateOf<RescueState?>(null) }
    var finished by remember(session) { mutableStateOf(first.over) }
    var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    var hint by remember(session) { mutableStateOf<Rescue.Hint?>(null) }
    var options by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var note by remember(session) { mutableStateOf<String?>(null) }; var noteJob by remember(session) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var path by remember(session) { mutableStateOf<List<Int>>(emptyList()) }; var typed by remember(session) { mutableStateOf("") }
    var last by remember(session) { mutableStateOf("") }; var busy by remember(session) { mutableStateOf(false) }
    val fall = remember(session) { Animatable(1f) }; var falls by remember(session) { mutableStateOf(RescueFall(emptyMap())) }
    val vanish = remember(session) { Animatable(0f) }; var gone by remember(session) { mutableStateOf<List<Pair<Offset, Char>>>(emptyList()) }
    val glow = remember(session) { Animatable(0f) }; val shake = remember(session) { Animatable(0f) }; val deal = remember(session) { Animatable(0f) }
    var boardPx by remember { mutableStateOf(Size(1f, 1f)) }
    val ink = rememberPuzzleInk()
    LaunchedEffect(session) { deal.animateTo(1f, tween(900, easing = LinearEasing)) }
    LaunchedEffect(session) { while (true) { glow.animateTo(1f, tween(700)); glow.animateTo(0f, tween(700)) } }

    fun say(words: String) { note = words; noteJob?.cancel(); noteJob = scope.launch { delay(1800); note = null } }
    fun shown() = view ?: now
    /** Where every block is now, as (column, row), for the falls that follow. */
    fun places(s: RescueState): Map<Int, Offset> = buildMap { for (c in 0 until Rescue.COLS) for ((r, id) in s.ids[c].withIndex()) put(id, Offset(c.toFloat(), r.toFloat())) }
    fun visual(): Map<Int, Offset> { val s = shown(); val to = places(s); val k = fall.value; return to.mapValues { (id, p) -> val f = falls.from[id] ?: return@mapValues p; f + (p - f) * rescueBounce(k) } }

    fun finish(win: Boolean) {
        if (finished) return
        finished = true; hint = null
        if (!now.settled) now = now.copy(settled = true)
        scope.launch {
            delay(700)
            if (win) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress); cheer = Rescue.praise(now)
                for (k in 0..4) { store.playClip("wheel_note_${k + 4}.wav", gain = .7f); delay(110) }
                delay(900); kept = false; store.recordVaultWin(game, now.score, Rescue.praise(now), Rescue.stars(now))
            } else {
                store.playClip("word_no.wav", gain = .4f); delay(500); kept = false
                if (endless) { store.updateVaultBestScore(game, now.score); store.recordVaultLoss(game, "Well full! ${now.score} points", "You rescued ${now.rescued} ${if (now.rescued == 1) "friend" else "friends"} and made ${now.words} words.") }
                else store.recordVaultLoss(game, "The well filled up", "Long words clear more blocks than fall in. Try again!")
            }
        }
    }
    LaunchedEffect(session) { if (now.over) { delay(400); finished = false; finish(false) } }

    fun submit(p: List<Int>) {
        if (finished || busy || p.isEmpty()) return
        when (val t = Rescue.send(now, p)) {
            is Rescue.Try.Refused -> { if (p.size >= 2) { say(t.why); store.playClip("word_no.wav", gain = .4f); scope.launch { shake.snapTo(1f); shake.animateTo(0f, tween(420, easing = LinearEasing)) } } }
            is Rescue.Try.Cleared -> {
                val before = now; val g = rescueGeometry(boardPx); val was = visual()
                now = t.after; view = t.state; hint = null; busy = true; last = "${t.word.uppercase()}  +${t.points}"
                gone = p.map { cell -> g.centre(cell % Rescue.COLS, cell / Rescue.COLS.toFloat()) to (Rescue.at(before, cell) ?: ' ') }
                val col = rescueColour(t.word[0]).first
                for (cell in p) sparks.burst(g.centre(cell % Rescue.COLS, cell / Rescue.COLS.toFloat()), col, g.cell, 5, .7f)
                store.playClip("word_found_${minOf(3, (t.word.length - 2).coerceAtLeast(1))}.wav", (t.word.length - 3) * 2, .65f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (t.word.length >= 6) sparks.say(if (t.word.length >= 7) "Superb!" else "Great word!", g.centre(3, 5f), Color(0xFFFFE08A), true)
                // Friends that reached the floor float up and away.
                val savedIds = before.ids.flatMapIndexed { c, col2 -> col2.filterIndexed { r, _ -> before.columns[c][r] == Rescue.FRIEND }.map { it to c } }.filter { (id, _) -> t.state.ids.none { id in it } }
                scope.launch {
                    falls = RescueFall(was); fall.snapTo(0f); launch { vanish.snapTo(1f); vanish.animateTo(0f, tween(260)) }
                    fall.animateTo(1f, tween(340, easing = LinearEasing)); store.playClip("word_tile_set.wav", gain = .35f)
                    for ((k, pair) in savedIds.withIndex()) {
                        val (id, c) = pair; val start = was[id] ?: Offset(c.toFloat(), 0f); val floor = g.centre(c, 0f); val from = g.centre(c, start.y)
                        store.playClip("rescue_friend.wav", gain = .6f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        sparks.burst(floor, Color(0xFF8CF5C8), g.cell, 12, 1.1f)
                        sparks.fly(from, Offset(floor.x, -g.cell * 2), 1.4f, k * .15f, .12f) { at, kk -> drawRescueFriend(at, g.cell * .42f * (1f + kk * .3f), id, 1f, 0f, bubble = kk) }
                    }
                    if (savedIds.isNotEmpty()) sparks.say(if (savedIds.size == 1) "Rescued!" else "${savedIds.size} rescued!", g.centre(3, 4f), Color(0xFF9BFFD3), true)
                    // The shown blocks fall in from above the well.
                    val drop = HashMap<Int, Offset>(); val after = places(t.after); val mid = places(t.state)
                    for ((id, p2) in after) drop[id] = mid[id] ?: Offset(p2.x, Rescue.ROWS + 1.4f + (p2.y - Rescue.ROWS).coerceAtLeast(0f) * .4f)
                    view = null; falls = RescueFall(drop); fall.snapTo(0f); fall.animateTo(1f, tween(420, easing = LinearEasing))
                    store.playClip("rescue_land.wav", gain = .45f); busy = false
                    if (now.mixedAlone) say("No words were left, so the letters were stirred")
                    else if (!now.over && Rescue.room(now) <= 2) say("Nearly full! Long words clear more")
                    if (Rescue.won(now)) finish(true) else if (now.over) finish(false)
                }
            }
        }
    }
    fun mix() {
        if (finished || busy) return
        if (now.mixes <= 0) { say("Make a word of six letters to earn a mix"); return }
        val was = visual(); now = Rescue.useMix(now, Random.nextInt()); hint = null; store.playClip("wheel_shuffle.wav", gain = .6f)
        scope.launch { falls = RescueFall(was.mapValues { (_, p) -> p + Offset(0f, .6f) }); fall.snapTo(0f); fall.animateTo(1f, tween(380, easing = LinearEasing)) }
    }
    fun askHint() { if (finished || busy) return; hint = Rescue.hint(now) ?: return; now = now.copy(hints = now.hints + 1); store.playClip("marimba_win_note.wav", -5, .5f) }
    fun follow() { val h = hint ?: return; hint = null; submit(h.path) }
    fun typeKey(c: Char) { if (finished || busy) return; typed += c; path = wordGridTrace(typed, Rescue.COLS, Rescue.ROWS + 2) { Rescue.at(now, it) } ?: emptyList(); store.playClip("word_key.wav", gain = .4f) }

    PuzzleRoom({ k, _ ->
        val c = wordLetterOf(k)
        when {
            options -> false
            c != null -> { typeKey(c); true }
            k == Key.Backspace -> { typed = typed.dropLast(1); path = wordGridTrace(typed, Rescue.COLS, Rescue.ROWS + 2) { Rescue.at(now, it) } ?: emptyList(); true }
            k == Key.Enter || k == Key.NumPadEnter -> { val p = path; val w = typed; typed = ""; path = emptyList(); if (p.isNotEmpty()) submit(p) else if (w.isNotEmpty()) say("${w.uppercase()} is not in the well"); true }
            k == Key.Spacebar -> { mix(); true }
            k == Key.Escape -> { hint = null; typed = ""; path = emptyList(); true }
            else -> false
        }
    }) { low ->
        GameTable(
            ratio = { _ -> RESCUE_RATIO }, side = if (low) 330.dp else 360.dp,
            top = { m, _ ->
                val s = now
                val title = if (endless) "Endless  ·  ${Rescue.Grades[s.grade]}" else "Level ${s.level}  ·  Rescue ${s.goal} ${if (s.goal == 1) "friend" else "friends"}"
                val value = if (endless) "${s.score} points  ·  ${s.rescued} rescued" else if (Rescue.won(s)) "Everyone is safe!" else "${s.rescued} of ${s.goal} rescued"
                PuzzleTop(m, title, value, if (endless) null else s.rescued / s.goal.coerceAtLeast(1).toFloat(), { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.words, "Clear it", ::follow, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(if (low) 6.dp else 9.dp)) {
                        val word = Rescue.spell(shown(), path).takeIf { path.isNotEmpty() } ?: typed
                        Surface(Modifier.fillMaxWidth().height(if (low) 46.dp else 56.dp), shape = RoundedCornerShape(20.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 6.dp) {
                            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(if (word.isNotEmpty()) word.uppercase() else if (last.isNotEmpty()) last else "Trace a word", Modifier.weight(1f), fontSize = if (word.isNotEmpty()) 22.sp else 16.sp, fontWeight = FontWeight.Black, color = if (word.isNotEmpty()) Look.Ink else Look.InkSoft, maxLines = 1)
                                Text("${now.words} ${if (now.words == 1) "word" else "words"}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Look.InkSoft, maxLines = 1)
                            }
                        }
                        val list = listOf(
                            PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !finished) { askHint() },
                            PuzzleTool(Icons.Rounded.Shuffle, "Mix", ready = !finished, left = now.mixes) { mix() },
                            endlessTool(store, game.id, endless, true),
                        )
                        if (low) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) { list.forEach { RoundTool(it) } }
                        else ToolGrid(Modifier.fillMaxWidth(), false, *list.map { t -> @Composable { md: Modifier -> ToolTile(md, t.icon, t.label, left = t.left, ready = t.ready, onClick = t.onClick) } }.toTypedArray())
                    }
                }
            }
        ) { _ ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize().onSizeChanged { boardPx = Size(it.width.toFloat(), it.height.toFloat()) }
                    .semantics { contentDescription = rescueReading(now) }
                    .pointerInput(session) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); if (finished || busy) return@awaitEachGesture
                            val g = rescueGeometry(Size(size.width.toFloat(), size.height.toFloat()))
                            val start = g.cellAt(down.position, .62f)?.takeIf { Rescue.at(now, it) != null } ?: return@awaitEachGesture
                            down.consume(); typed = ""; var chain = listOf(start); path = chain; store.playClip("word_key.wav", gain = .4f)
                            while (true) {
                                val e = awaitPointerEvent(); val p = e.changes.firstOrNull() ?: break
                                if (!p.pressed) break
                                val at = g.cellAt(p.position, .42f)
                                if (at != null && at !in chain && Rescue.at(now, at) != null && wordGridTouching(at, chain.last(), Rescue.COLS)) { chain = chain + at; path = chain; store.playClip("word_key.wav", chain.size.coerceAtMost(12), .3f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                                else if (at != null && chain.size >= 2 && at == chain[chain.size - 2]) { chain = chain.dropLast(1); path = chain }
                                p.consume()
                            }
                            path = emptyList(); submit(chain)
                        }
                    }) {
                    val g = rescueGeometry(size); val s = shown(); val pos = visual()
                    drawRescueWell(g, Rescue.room(now) <= 2 && !now.over, glow.value)
                    val lit = path.toSet(); val hinted = hint?.path ?: emptyList(); val jig = sin(shake.value * 30f) * shake.value * g.cell * .12f
                    clipRect(g.left - g.cell * .1f, -g.cell * 4, g.left + g.cell * (Rescue.COLS + .1f), g.floor) {
                        for (c in 0 until Rescue.COLS) for ((r, id) in s.ids[c].withIndex()) {
                            val p = pos[id] ?: Offset(c.toFloat(), r.toFloat()); val cell = r * Rescue.COLS + c; val ch = s.columns[c][r]
                            val k = ((deal.value - (c * .04f + r * .05f)) / .4f).coerceIn(0f, 1f); if (k <= 0f) continue
                            val at = g.centre(p.x, p.y + (1f - k) * 6f) + Offset(if (cell in lit) jig else 0f, 0f)
                            if (ch == Rescue.FRIEND) drawRescueFriend(at, g.cell * .42f, id, 0f, glow.value)
                            else drawRescueBlock(ink, at, g.cell, ch, if (cell in lit) 1f else 0f, if (cell in hinted) (if (cell == hinted.first()) .5f + .5f * glow.value else .45f) else 0f)
                        }
                    }
                    if (vanish.value > 0f) for ((at, ch) in gone) drawRescueBlock(ink, at, g.cell * (.6f + .4f * vanish.value), ch, 1f, 0f, vanish.value)
                    if (path.size >= 2) drawRescuePath(g, path)
                    if (view == null) for ((k, d) in now.coming.withIndex()) {
                        val n = now.coming.take(k).count { it.col == d.col }
                        val at = Offset(g.left + (d.col + .5f) * g.cell, g.wellTop - g.cell * (.62f + n * .42f))
                        if (d.letter == Rescue.FRIEND) drawRescueFriend(at, g.cell * .30f, 999 + k, 0f, 0f, ghost = true) else drawRescueBlock(ink, at, g.cell * .62f, d.letter, 0f, 0f, .75f, ghost = true)
                    }
                }
                SparkLayer(sparks, Modifier.fillMaxSize())
                Box(Modifier.align(Alignment.TopCenter).padding(top = 2.dp)) { WordNote(note) }
                Cheer(cheer)
            }
        }
        OptionsSheet(options, "Options", { options = false }) {
            if (endless) ChoiceRow("How busy", "Starts a new well", Rescue.Grades, prefs.number("grade", 1)) { prefs.set("grade", it); options = false; if (!finished) { kept = true; finished = false; now = Rescue.endless(it, Random.nextInt(1, Int.MAX_VALUE)); view = null; hint = null } }
            Text("Trace words through touching letters, across or on a slant. Their blocks clear and the rest fall. The blocks shown above the well drop in after each word, so longer words win ground. A word of six letters or more earns a mix.", color = Look.InkSoft, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(4.dp))
        }
    }
}

private fun rescueReading(s: RescueState) = "Word Rescue well. " + (0 until Rescue.COLS).joinToString(". ") { c -> "Column ${c + 1}: " + s.columns[c].map { if (it == Rescue.FRIEND) "friend" else it.uppercase() }.joinToString(" ").ifEmpty { "empty" } } +
    ". ${s.rescued} rescued. Next to fall: ${s.coming.joinToString(" ") { if (it.letter == Rescue.FRIEND) "friend" else it.letter.uppercase() }}"

/** Out quickly, then a small bounce on landing. */
private fun rescueBounce(t: Float): Float { val x = t.coerceIn(0f, 1f); return if (x < .72f) { val k = x / .72f; k * k } else { val k = (x - .72f) / .28f; 1f - sin(k * PI.toFloat()) * .07f * (1f - k) } }

// ==================== THE WELL ====================

private const val RESCUE_RATIO = .64f

private class RescueGeometry(val left: Float, val floor: Float, val cell: Float, val wellTop: Float, val area: Size) {
    fun centre(col: Float, row: Float) = Offset(left + (col + .5f) * cell, floor - (row + .5f) * cell)
    fun centre(col: Int, row: Float) = centre(col.toFloat(), row)
    /** The cell under [p] when it is within [reach] of a cell's middle, as a share of a cell. */
    fun cellAt(p: Offset, reach: Float): Int? {
        val c = kotlin.math.floor((p.x - left) / cell).toInt(); val r = kotlin.math.floor((floor - p.y) / cell).toInt()
        if (c !in 0 until Rescue.COLS || r !in 0..Rescue.ROWS + 1) return null
        val m = centre(c, r.toFloat()); return if ((m - p).getDistance() <= cell * reach) r * Rescue.COLS + c else null
    }
}
private fun rescueGeometry(area: Size): RescueGeometry {
    val cell = minOf(area.width / (Rescue.COLS + .9f), area.height / (Rescue.ROWS + 2.4f))
    val left = (area.width - cell * Rescue.COLS) / 2; val floor = area.height - cell * .6f
    return RescueGeometry(left, floor, cell, floor - cell * Rescue.ROWS, area)
}

private val RescueStars = Random(17).let { r -> List(40) { Triple(r.nextFloat(), r.nextFloat(), r.nextFloat()) } }

private fun DrawScope.drawRescueWell(g: RescueGeometry, danger: Boolean, glow: Float) {
    val w = g.cell * Rescue.COLS; val wall = g.cell * .22f; val top = g.wellTop - g.cell * 1.55f
    val glass = Offset(g.left, top); val glassSize = Size(w, g.floor - top); val r = CornerRadius(g.cell * .45f)
    // Soft shadow and the glass with the night sky inside.
    drawRoundRect(Color.Black.copy(alpha = .28f), glass + Offset(-wall, wall * 1.4f), Size(w + wall * 2, glassSize.height + wall * 1.6f), r)
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF1B1F4A), Color(0xFF2A2463), Color(0xFF3B2C6E)), top, g.floor), glass, glassSize, r)
    for ((a, b, c) in RescueStars) drawCircle(Color.White.copy(alpha = .25f + .5f * c), g.cell * (.02f + .03f * c), Offset(g.left + w * a, top + glassSize.height * b))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF7FA2FF).copy(alpha = .25f), Color.Transparent), Offset(g.left + w * .75f, top + glassSize.height * .25f), w * .45f), w * .45f, Offset(g.left + w * .75f, top + glassSize.height * .25f))
    // The top of the well where the next blocks wait: a darker chute.
    drawRoundRect(Color.Black.copy(alpha = .22f), glass, Size(w, g.wellTop - top), r)
    drawLine(Color.White.copy(alpha = .18f), Offset(g.left + g.cell * .2f, g.wellTop), Offset(g.left + w - g.cell * .2f, g.wellTop), g.cell * .03f)
    for (k in 0 until 6) { val x = g.left + w * (k + .5f) / 6; drawLine(Color.White.copy(alpha = .10f), Offset(x, g.wellTop - g.cell * .1f), Offset(x, g.wellTop + g.cell * .1f), g.cell * .03f) }
    // The rescue floor: a glowing landing strip.
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF8CF5C8).copy(alpha = .55f + .25f * glow), Color(0xFF2FB98A).copy(alpha = .2f)), g.floor - g.cell * .18f, g.floor), Offset(g.left + g.cell * .1f, g.floor - g.cell * .18f), Size(w - g.cell * .2f, g.cell * .18f), CornerRadius(g.cell * .09f))
    // Silver walls and floor plate with rivets, lit from the upper left.
    val metal = Brush.horizontalGradient(listOf(Color(0xFFF2F5FA), Color(0xFFAEB7C6), Color(0xFF6E7787)))
    val rim = if (danger) Color(0xFFFF6A6A).copy(alpha = .45f + .45f * glow) else null
    for (x in listOf(g.left - wall, g.left + w)) {
        drawRoundRect(metal, Offset(x, top - wall * .3f), Size(wall, g.floor - top + wall * .3f), CornerRadius(wall * .5f))
        if (rim != null) drawRoundRect(rim, Offset(x, top - wall * .3f), Size(wall, g.floor - top + wall * .3f), CornerRadius(wall * .5f), style = Stroke(wall * .35f))
    }
    val plate = Offset(g.left - wall * 1.6f, g.floor); val plateSize = Size(w + wall * 3.2f, g.cell * .36f)
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFE6EAF1), Color(0xFF8B94A4), Color(0xFF5B6372)), plate.y, plate.y + plateSize.height), plate, plateSize, CornerRadius(plateSize.height * .45f))
    for (k in 0..7) drawCircle(Color(0xFF4A5160).copy(alpha = .55f), g.cell * .045f, Offset(plate.x + plateSize.width * (k + .5f) / 8, plate.y + plateSize.height * .5f))
    drawRoundRect(Color.White.copy(alpha = .16f), glass + Offset(g.cell * .15f, g.cell * .2f), Size(g.cell * .22f, glassSize.height * .55f), CornerRadius(g.cell * .11f))
}

/** Face and ink of a block: warm for vowels, cool for most letters, mint for the rarer ones. */
private fun rescueColour(ch: Char): Pair<Color, Color> = when (ch) {
    'a', 'e', 'i', 'o', 'u' -> Color(0xFFFFC27A) to Color(0xFF5A2A0C)
    'j', 'k', 'v', 'x', 'z', 'w', 'y' -> Color(0xFF8EE3C2) to Color(0xFF0E3B2E)
    else -> Color(0xFFA9BEFF) to Color(0xFF1A2257)
}

private fun DrawScope.drawRescueBlock(ink: PuzzleInk, c: Offset, cell: Float, ch: Char, lit: Float, hint: Float, alpha: Float = 1f, ghost: Boolean = false) {
    val (face0, words) = rescueColour(ch); val face = lerp(face0, Color.White, lit * .35f)
    val s = cell * .9f; val o = c - Offset(s / 2, s / 2 + lit * cell * .06f); val rr = CornerRadius(s * .24f)
    if (!ghost) drawRoundRect(Color.Black.copy(alpha = .28f * alpha), o + Offset(0f, s * .08f), Size(s, s), rr)
    drawRoundRect(lerp(face, Color.Black, .32f), o, Size(s, s), rr, alpha = alpha)
    drawRoundRect(Brush.verticalGradient(listOf(lerp(face, Color.White, .45f), face, lerp(face, Color.Black, .05f)), o.y, o.y + s * .9f), o, Size(s, s * .9f), rr, alpha = alpha)
    drawRoundRect(Color.White.copy(alpha = .45f * alpha), o + Offset(s * .16f, s * .1f), Size(s * .42f, s * .1f), CornerRadius(s * .05f))
    if (ch in "jkvxzwy" && !ghost) drawCircle(Color.White.copy(alpha = .7f * alpha), s * .05f, o + Offset(s * .82f, s * .2f))
    if (lit > 0f) drawRoundRect(Color.White.copy(alpha = .9f * lit * alpha), o, Size(s, s * .9f), rr, style = Stroke(s * .07f))
    if (hint > 0f) drawRoundRect(Color(0xFFFFD45E).copy(alpha = hint * alpha), o - Offset(s * .04f, s * .04f), Size(s * 1.08f, s * .98f), CornerRadius(s * .28f), style = Stroke(s * .1f))
    with(ink) { word(ch.uppercase(), c + Offset(0f, -s * .04f - lit * cell * .06f), s * .58f, words, FontWeight.Black, alpha) }
}

private fun DrawScope.drawRescuePath(g: RescueGeometry, path: List<Int>) {
    val line = Path(); for ((k, cell) in path.withIndex()) { val p = g.centre(cell % Rescue.COLS, (cell / Rescue.COLS).toFloat()); if (k == 0) line.moveTo(p.x, p.y) else line.lineTo(p.x, p.y) }
    drawPath(line, Color.White.copy(alpha = .55f), style = Stroke(g.cell * .16f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** A friend colour by number, so each one keeps its own. */
private val RescueFriendColours = listOf(Color(0xFF5ED6C8), Color(0xFFFF9C8A), Color(0xFFC59BFF), Color(0xFFFFD36B), Color(0xFF8FD7FF), Color(0xFFA7E36F))

/** A small round friend with a glowing antenna. [happy] 0 is worried, looking up; 1 is cheering. [bubble] > 0 puts it in a bubble. */
internal fun DrawScope.drawRescueFriend(c: Offset, r: Float, id: Int, happy: Float, wobble: Float, ghost: Boolean = false, bubble: Float = 0f) {
    val body = RescueFriendColours[((id % RescueFriendColours.size) + RescueFriendColours.size) % RescueFriendColours.size]; val a = if (ghost) .7f else 1f
    val bob = if (happy > .5f) 0f else sin(wobble * PI.toFloat()) * r * .06f; val o = c + Offset(0f, bob)
    if (!ghost && bubble <= 0f) drawOval(Color.Black.copy(alpha = .25f), Offset(c.x - r * .8f, c.y + r * .78f), Size(r * 1.6f, r * .32f))
    // Antenna with a little light.
    drawLine(lerp(body, Color.Black, .35f), o + Offset(r * .1f, -r * .9f), o + Offset(r * .32f, -r * 1.35f), r * .1f, StrokeCap.Round, alpha = a)
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, Color(0xFFFFE07A)), o + Offset(r * .3f, -r * 1.42f), r * .2f), r * .17f, o + Offset(r * .32f, -r * 1.38f), alpha = a)
    // Arms: raised in worry, or one waving.
    val wave = if (happy > .5f) sin(wobble * 8f + bubble * 20f) * .5f else 0f
    rotate(if (happy > .5f) -60f + wave * 40f else -35f, o + Offset(-r * .85f, -r * .1f)) { drawOval(lerp(body, Color.Black, .15f), o + Offset(-r * 1.15f, -r * .25f), Size(r * .6f, r * .34f), alpha = a) }
    rotate(if (happy > .5f) 20f else 35f, o + Offset(r * .85f, -r * .1f)) { drawOval(lerp(body, Color.Black, .15f), o + Offset(r * .55f, -r * .25f), Size(r * .6f, r * .34f), alpha = a) }
    drawCircle(lerp(body, Color.Black, .3f), r, o + Offset(0f, r * .06f), alpha = a)
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(body, Color.White, .55f), body, lerp(body, Color.Black, .12f)), o - Offset(r * .35f, r * .4f), r * 1.5f), r * .96f, o, alpha = a)
    drawCircle(Color(0xFFFF7E9B).copy(alpha = .45f * a), r * .16f, o + Offset(-r * .55f, r * .22f)); drawCircle(Color(0xFFFF7E9B).copy(alpha = .45f * a), r * .16f, o + Offset(r * .55f, r * .22f))
    val ink = Color(0xFF241A3A)
    if (happy > .5f) {
        for (s in listOf(-1f, 1f)) drawArc(ink, 200f, 140f, false, o + Offset(s * r * .32f - r * .17f, -r * .25f), Size(r * .34f, r * .3f), style = Stroke(r * .09f, cap = StrokeCap.Round), alpha = a)
        drawArc(ink, 10f, 160f, true, o + Offset(-r * .26f, r * .05f), Size(r * .52f, r * .42f), alpha = a)
        drawArc(Color(0xFFFF6F8E), 30f, 120f, true, o + Offset(-r * .16f, r * .2f), Size(r * .32f, r * .22f), alpha = a)
    } else {
        for (s in listOf(-1f, 1f)) {
            drawOval(Color.White, o + Offset(s * r * .33f - r * .17f, -r * .42f), Size(r * .34f, r * .42f), alpha = a)
            drawCircle(ink, r * .1f, o + Offset(s * r * .33f + r * .02f, -r * .3f), alpha = a); drawCircle(Color.White, r * .035f, o + Offset(s * r * .33f + r * .05f, -r * .34f), alpha = a)
            drawLine(ink, o + Offset(s * r * .18f, -r * .55f), o + Offset(s * r * .48f, -r * .62f), r * .06f, StrokeCap.Round, alpha = a)
        }
        drawOval(ink, o + Offset(-r * .1f, r * .12f), Size(r * .2f, r * .22f), alpha = a)
    }
    if (bubble > 0f) {
        drawCircle(Color(0xFFBFF6FF).copy(alpha = .22f), r * 1.75f, c)
        drawCircle(Color.White.copy(alpha = .7f), r * 1.75f, c, style = Stroke(r * .08f))
        drawArc(Color.White.copy(alpha = .8f), 200f, 50f, false, c - Offset(r * 1.35f, r * 1.35f), Size(r * 2.7f, r * 2.7f), style = Stroke(r * .14f, cap = StrokeCap.Round))
    }
}

// ==================== COVER AND GUIDE ====================

private fun rescueSample(): RescueState {
    val cols = listOf("pler", "o*an", "msta", "ienr", "d*rt", "eal", "nsk")
    var id = 0; return RescueState(cols, cols.map { c -> c.map { id++ } }, id, listOf(), 1, goal = 2)
}

private fun DrawScope.rescueMini(ink: PuzzleInk, s: RescueState, area: Size, at: Offset, lit: List<Int> = emptyList(), hinted: List<Int> = emptyList(), glow: Float = 0f, coming: Boolean = false, fallOf: (Int) -> Float = { 0f }) {
    translate(at.x, at.y) {
        val g = rescueGeometry(area)
        drawRescueWell(g, false, glow)
        for (c in 0 until Rescue.COLS) for ((r, id) in s.ids[c].withIndex()) {
            val cell = r * Rescue.COLS + c; val ch = s.columns[c][r]; val p = g.centre(c, r + fallOf(id))
            if (ch == Rescue.FRIEND) drawRescueFriend(p, g.cell * .42f, id, 0f, glow) else drawRescueBlock(ink, p, g.cell, ch, if (cell in lit) 1f else 0f, if (cell in hinted) .5f + .5f * glow else 0f)
        }
        if (lit.size >= 2) drawRescuePath(g, lit)
        if (coming) for (d in listOf(5 to 'e', 6 to 'r', 3 to 'a')) drawRescueBlock(ink, Offset(g.left + (d.first + .5f) * g.cell, g.wellTop - g.cell * .62f), g.cell * .62f, d.second, 0f, 0f, .75f, ghost = true)
    }
}

internal val RescueCover: DrawScope.(TextMeasurer) -> Unit = { m ->
    val ink = PuzzleInk(m); val h = size.height * .9f; val w = minOf(size.width * .5f, h * RESCUE_RATIO); val hh = w / RESCUE_RATIO
    rescueMini(ink, rescueSample(), Size(w, hh), Offset((size.width - w) / 2 - size.width * .08f, (size.height - hh) / 2))
    drawRescueFriend(Offset(size.width / 2 + w * .62f, size.height * .36f), w * .16f, 4, 1f, .3f, bubble = .5f)
}

private fun guideArea(size: Size): Pair<Size, Offset> { val h = size.height * .96f; val w = minOf(size.width * .62f, h * RESCUE_RATIO); return Size(w, w / RESCUE_RATIO) to Offset((size.width - w) / 2, size.height * .02f) }

internal val RescueGuide = listOf(
    GuidePage("Trace a word", "Slide through touching letters, across or on a slant, then let go. The word's blocks clear.", 4.2f) { t, m ->
        val ink = PuzzleInk(m); val (area, at) = guideArea(size); val word = listOf(1 * 7 + 2, 2 * 7 + 2, 3 * 7 + 2, 3 * 7 + 3)
        val k = ((t - .5f) / 1.6f).coerceIn(0f, 1f); val lit = word.take((k * word.size).toInt().coerceIn(if (t > .5f) 1 else 0, word.size))
        rescueMini(ink, rescueSample(), area, at, if (t < 2.4f) lit else emptyList())
        val g = rescueGeometry(area); val cell = word[(k * (word.size - 1)).toInt()]
        drawFinger(at + g.centre(cell % 7, (cell / 7).toFloat()) + Offset(g.cell * .2f, g.cell * .3f), size.width * .1f, smooth(t, .2f, .5f) * (1f - smooth(t, 2.3f, 2.7f)), t in .5f..2.4f)
    },
    GuidePage("Bring friends down", "Clear the blocks under a friend. When it reaches the glowing floor, it is rescued.", 4.0f) { t, m ->
        val ink = PuzzleInk(m); val (area, at) = guideArea(size); val s = rescueSample(); val drop = smooth(t, .7f, 1.3f)
        fun without(x: RescueState) = x.copy(columns = x.columns.toMutableList().also { it[1] = it[1].drop(1) }, ids = x.ids.toMutableList().also { it[1] = it[1].drop(1) })
        val cleared = without(s); val home = without(cleared)
        when {
            t < .7f -> rescueMini(ink, s, area, at, hinted = listOf(1), glow = (sin(t * 6f) + 1f) / 2f)
            t < 1.6f -> rescueMini(ink, cleared, area, at, fallOf = { id -> if (id in cleared.ids[1]) 1f - drop else 0f })
            else -> { rescueMini(ink, home, area, at); val g = rescueGeometry(area); val up = smooth(t, 1.6f, 3.6f); drawRescueFriend(at + g.centre(1, 0f) - Offset(0f, up * area.height * .7f), g.cell * .42f * (1f + up * .3f), s.ids[1][1], 1f, t, bubble = up.coerceAtLeast(.05f)) }
        }
    },
    GuidePage("Blocks fall in", "After each word the blocks shown at the top drop in. Long words clear more than they bring.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val (area, at) = guideArea(size); rescueMini(ink, rescueSample(), area, at, coming = true, glow = (sin(t * 4f) + 1f) / 2f)
    },
    GuidePage("Never stuck", "Hint shows a good word and Mix stirs the letters. Levels bring more friends; Endless goes on and on.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val (area, at) = guideArea(size); rescueMini(ink, rescueSample(), area, at, hinted = listOf(0, 7, 14), glow = (sin(t * 4f) + 1f) / 2f)
    }
)
