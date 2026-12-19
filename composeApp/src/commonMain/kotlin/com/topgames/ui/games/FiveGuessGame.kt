package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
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
import com.topgames.core.currentEpochDay
import com.topgames.core.games.FiveGuess
import com.topgames.core.games.FiveGuessState
import com.topgames.core.games.FiveHint
import com.topgames.core.games.wordPlace
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// Five-Letter Guess: ivory letter tiles in a walnut tray. A try turns its tiles over one by one to show their colours.

@Composable
internal fun FiveGuessGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) = WordFiles("dictionary", "answers5") {
    val daily = state.dailyModeActive; val endless = !daily && game.id in state.config.endlessGames
    key(endless, daily) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<FiveGuessState>(store, game.id, session) { it.endless == endless && it.daily == daily && (endless || daily || it.level == level) && it.answer.length == FiveGuess.LONG }
        val first = remember(session) {
            val hard = prefs.on("hard", false)
            saved ?: when {
                daily -> FiveGuess.daily(currentEpochDay(), hard)
                endless -> FiveGuess.endless(prefs.number("grade", 1), Random.nextInt(1, Int.MAX_VALUE), hard)
                else -> FiveGuess.new(level, if (prefs.number("tryLevel", 0) == level) prefs.number("try", 0) else 0, hard)
            }
        }
        FiveTable(game, state, store, prefs, endless, first)
    }
}

/** The colours of the tray and the tiles, by day and by night. [bright] swaps green and gold for orange and blue. */
private class FiveColours(val bright: Boolean) {
    val dark = Look.dark
    val right = if (bright) Color(0xFFF07A2E) else if (dark) Color(0xFF3FA866) else Color(0xFF3A9A5B)
    val elsewhere = if (bright) Color(0xFF3F8BE0) else if (dark) Color(0xFFD9A22E) else Color(0xFFE3A82B)
    val absent = if (dark) Color(0xFF4C4F5C) else Color(0xFF858A94)
    val ivory = if (dark) Color(0xFFE6D9C2) else Color(0xFFFFF8EA)
    val ivoryEdge = if (dark) Color(0xFFB59E7E) else Color(0xFFD8C3A0)
    val letter = Color(0xFF3A2418)
    fun of(m: Int) = when (m) { FiveGuess.RIGHT -> right; FiveGuess.ELSEWHERE -> elsewhere; else -> absent }
}

@Composable
private fun FiveTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: FiveGuessState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    var now by remember(session) { mutableStateOf(first) }
    var finished by remember(session) { mutableStateOf(false) }
    var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    val colours = FiveColours(prefs.on("bright", false))
    var hint by remember(session) { mutableStateOf<FiveHint?>(null) }
    var options by remember(session) { mutableStateOf(false) }; var numbers by remember(session) { mutableStateOf(false) }
    var note by remember(session) { mutableStateOf<String?>(null) }; var noteJob by remember(session) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    val flip = remember(session) { Animatable(1f) }; var flipRow by remember(session) { mutableStateOf(-1) }
    val shake = remember(session) { Animatable(0f) }; val pop = remember(session) { Animatable(1f) }; var popAt by remember(session) { mutableStateOf(-1) }
    val deal = remember(session) { Animatable(0f) }; val glow = remember(session) { Animatable(0f) }; val wave = remember(session) { BoardWave() }
    var boardPx by remember { mutableStateOf(Size(1f, 1f)) }
    LaunchedEffect(session) { deal.animateTo(1f, tween(650, easing = LinearEasing)) }
    LaunchedEffect(hint) { if (hint != null) while (true) { glow.animateTo(1f, tween(600)); glow.animateTo(.3f, tween(600)) } else glow.snapTo(0f) }

    fun say(words: String) { note = words; noteJob?.cancel(); noteJob = scope.launch { delay(1600); note = null } }
    fun cellCentre(row: Int, col: Int): Offset { val g = fiveGeometry(boardPx); return Offset(g.left + (col + .5f) * g.step, g.top + (row + .5f) * g.step) }

    /** Endless: the next word, with the tally carried on. */
    suspend fun next() {
        val old = now; deal.animateTo(0f, tween(260))
        now = FiveGuess.endless(prefs.number("grade", 1), Random.nextInt(1, Int.MAX_VALUE), prefs.on("hard", false), old.answer).copy(streak = old.streak, done = old.done, points = old.points)
        flipRow = -1; hint = null; cheer = null; finished = false; store.playClip("paper_swipe_brush.wav", gain = .5f)
        deal.animateTo(1f, tween(650, easing = LinearEasing))
    }

    /** Writes the result down, then shows it. Stats and the Endless tally are kept in the state first, so leaving now loses nothing. */
    fun finish(fresh: Boolean) {
        if (finished) return
        finished = true; hint = null; val win = FiveGuess.won(now); val tries = now.guesses.size; val row = tries - 1
        if (!now.settled) {
            prefs.set("played", prefs.number("played", 0) + 1)
            if (win) { prefs.set("won", prefs.number("won", 0) + 1); prefs.set("g$tries", prefs.number("g$tries", 0) + 1); val st = prefs.number("streak", 0) + 1; prefs.set("streak", st); prefs.set("best", maxOf(st, prefs.number("best", 0))) } else prefs.set("streak", 0)
            if (!win && !endless && !now.daily) { prefs.set("tryLevel", now.level); prefs.set("try", if (prefs.number("tryLevel", 0) == now.level) prefs.number("try", 0) + 1 else 1) }
            now = if (endless) now.copy(settled = true, done = now.done + 1, streak = if (win) now.streak + 1 else 0, points = now.points + FiveGuess.score(now)) else now.copy(settled = true)
        }
        scope.launch {
            if (fresh) delay(1750)
            if (win) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress); cheer = FiveGuess.praise(tries)
                launch { wave.run(row * 5, 5, (row * 5 until row * 5 + 5).toSet(), .09f) }
                for (k in 0..4) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 12, 16)[k], .75f); sparks.burst(cellCentre(row, k), listOf(colours.right, Color(0xFFFFE08A), Color.White)[k % 3], fiveGeometry(boardPx).step, 8, .9f); delay(110) }
                delay(500)
            } else { cheer = null; delay(400) }
            when {
                endless -> { store.updateVaultBestScore(game, now.streak.coerceAtLeast(1) * 100 + now.points / 10); delay(if (win) 1300 else 2600); next() }
                now.daily -> { now = now.copy(settled = true); if (win) store.recordVaultWin(game, FiveGuess.score(now), "Today's word in $tries!", FiveGuess.stars(now)) else store.recordVaultLoss(game, "The word was ${now.answer.uppercase()}", "Good tries. A new word comes tomorrow.") }
                else -> { kept = false; if (win) store.recordVaultWin(game, FiveGuess.score(now), FiveGuess.praise(tries), FiveGuess.stars(now)) else store.recordVaultLoss(game, "The word was ${now.answer.uppercase()}", "Good tries. A new word is waiting for you.") }
            }
        }
    }
    LaunchedEffect(session) { if (FiveGuess.over(now) && !(now.daily && now.settled)) { delay(700); finish(false) } }

    fun letter(c: Char) {
        if (finished || FiveGuess.over(now)) return
        val before = now.typed.length; now = FiveGuess.type(now, c)
        if (now.typed.length > before) { popAt = before; scope.launch { pop.snapTo(.55f); pop.animateTo(1f, spring(dampingRatio = .45f, stiffness = 700f)) }; store.playClip("word_key.wav", gain = .6f); if (hint?.wrong == true) hint = null }
    }
    fun back() { if (finished || now.typed.isEmpty()) return; now = FiveGuess.back(now); store.playClip("word_back.wav", gain = .5f); hint = hint?.takeIf { !it.wrong || it.place < now.typed.length } }
    fun send() {
        if (finished || FiveGuess.over(now) || flip.isRunning) return
        when (val t = FiveGuess.send(now)) {
            is FiveGuess.Try.Refused -> { if (t.why.isNotEmpty()) say(t.why); store.playClip("word_no.wav", gain = .55f); scope.launch { shake.snapTo(1f); shake.animateTo(0f, tween(480, easing = LinearEasing)) } }
            is FiveGuess.Try.Taken -> {
                now = t.state; hint = null; flipRow = now.guesses.size - 1; val m = FiveGuess.marks(now.guesses.last(), now.answer)
                scope.launch { flip.snapTo(0f); flip.animateTo(1f, tween(FIVE_FLIP_MS, easing = LinearEasing)) }
                scope.launch { for (i in 0 until 5) { delay(if (i == 0) 150L else 280L); store.playClip("word_flip_${(m[i]).coerceIn(0, 2) + 1}.wav", i, .7f) }; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                if (FiveGuess.over(now)) finish(true)
            }
        }
    }
    fun askHint() { if (finished || FiveGuess.over(now)) return; val h = FiveGuess.hint(now) ?: return; hint = h; now = FiveGuess.asked(now); store.playClip("marimba_win_note.wav", -5, .5f) }
    fun follow() { val h = hint ?: return; hint = null; now = FiveGuess.follow(now, h); store.playClip(if (h.wrong) "word_back.wav" else "word_tile_set.wav", gain = .6f); if (!h.wrong && h.place < now.typed.length) { popAt = h.place; scope.launch { pop.snapTo(.55f); pop.animateTo(1f, spring(dampingRatio = .45f, stiffness = 700f)) } } }

    val flipping = flip.isRunning || flip.value < 1f
    val keys = remember(now.guesses, flipping) { FiveGuess.keys(if (flipping && now.guesses.isNotEmpty()) now.copy(guesses = now.guesses.dropLast(1)) else now) }
    val keyLook = WordKeyLook(colours.ivory, colours.ivoryEdge, colours.letter, if (Look.dark) Color(0xFF8A6A4E) else Color(0xFFE9D5B5), colours.letter) { c ->
        when (keys[c]) { FiveGuess.RIGHT -> colours.right to Color.White; FiveGuess.ELSEWHERE -> colours.elsewhere to Color.White; FiveGuess.ABSENT -> lerp(colours.absent, if (Look.dark) Color.Black else Color.White, .18f) to Color.White.copy(alpha = .9f); else -> null }
    }

    PuzzleRoom({ k, _ ->
        val c = wordLetterOf(k)
        when {
            options || numbers -> false
            c != null -> { letter(c); true }
            k == Key.Enter || k == Key.NumPadEnter -> { send(); true }
            k == Key.Backspace || k == Key.Delete -> { back(); true }
            k == Key.Escape && hint != null -> { hint = null; true }
            else -> false
        }
    }) { low -> BoxWithConstraints(Modifier.fillMaxSize()) { val short = !low && maxHeight < 700.dp
        GameTable(
            ratio = { _ -> FIVE_RATIO }, side = if (low) 330.dp else 380.dp,
            top = { m, _ ->
                val title = (if (endless) "Endless  ·  ${FiveGuess.Grades[now.grade]}" else if (now.daily) "Today's word" else "Level ${now.level}") + (if (now.hard) "  ·  Hard" else "") + (if (endless && now.streak > 0) "  ·  ${now.streak} in a row" else "")
                val value = when { FiveGuess.won(now) && !flipping -> "Found in ${now.guesses.size}!"; FiveGuess.lost(now) && !flipping -> "It was ${now.answer.uppercase()}"; now.typed.length == 5 && !flipping -> "Press Enter"
                    now.guesses.isEmpty() && now.typed.isEmpty() -> "Type 5 letters"
                    else -> "Try ${(now.guesses.size + 1).coerceAtMost(6)} of 6" }
                PuzzleTop(m, title, value, null, { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.words, if (hint?.wrong == true) "Take it out" else "Show me", ::follow, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(if (low) 6.dp else 9.dp)) {
                        Box(Modifier.fillMaxWidth().drawWithCache { onDrawBehind { drawFiveBed() } }.padding(6.dp)) {
                            WordKeyboard(Modifier.fillMaxWidth().height(if (low) 116.dp else if (short) 128.dp else if (wide) 150.dp else 160.dp), keyLook, "Enter", !finished, ::letter, ::send, ::back)
                        }
                        val tiles = buildList<@Composable (Modifier) -> Unit> {
                            add { md -> ToolTile(md, Icons.Rounded.Lightbulb, "Hint", ready = !finished && !FiveGuess.over(now)) { askHint() } }
                            add { md -> ToolTile(md, if (now.daily) Icons.Rounded.Flag else Icons.Rounded.CalendarToday, if (now.daily) "Levels" else "Today", ready = !flip.isRunning) { store.playTap(); store.openVaultGame(game, !now.daily) } }
                            if (!now.daily) add { md -> EndlessTool(md, store, game.id, endless, !flip.isRunning) }
                            add { md -> ToolTile(md, Icons.Rounded.BarChart, "Stats") { numbers = true; store.playTap() } }
                        }
                        if (low || short) Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            RoundTool(PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !finished && !FiveGuess.over(now)) { askHint() })
                            RoundTool(PuzzleTool(if (now.daily) Icons.Rounded.Flag else Icons.Rounded.CalendarToday, if (now.daily) "Levels" else "Today") { store.playTap(); store.openVaultGame(game, !now.daily) })
                            if (!now.daily) RoundTool(endlessTool(store, game.id, endless, !flip.isRunning))
                            RoundTool(PuzzleTool(Icons.Rounded.BarChart, "Stats") { numbers = true; store.playTap() })
                        } else ToolGrid(Modifier.fillMaxWidth(), wide, *tiles.toTypedArray())
                    }
                }
            }
        ) { _ ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                FiveBoard(now, colours, flipRow, { flip.value }, { shake.value }, popAt, { pop.value }, { deal.value }, hint, { glow.value }, wave,
                    Modifier.fillMaxSize().semantics { contentDescription = fiveWords(now) }.onSizeChanged { boardPx = Size(it.width.toFloat(), it.height.toFloat()) })
                SparkLayer(sparks, Modifier.fillMaxSize())
                Box(Modifier.align(Alignment.TopCenter).padding(top = 6.dp)) { WordNote(note) }
                Cheer(cheer)
                if (FiveGuess.lost(now) && !flipping) Surface(Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp), shape = CircleShape, color = Look.Cream, contentColor = Look.Ink, shadowElevation = 8.dp) {
                    Text("The word was ${now.answer.uppercase()}", Modifier.padding(horizontal = 20.dp, vertical = 10.dp), fontSize = 17.sp, fontWeight = FontWeight.Black)
                }
            }
        }
        OptionsSheet(options, "Options", { options = false }) {
            SwitchRow("Hard mode", "Letters you have found must be used in every later try. Starts with your next word.", prefs.on("hard", false)) { prefs.set("hard", it); if (now.guesses.isEmpty() && !finished) now = now.copy(hard = it) }
            SwitchRow("Bright colours", "Orange and blue instead of green and gold", prefs.on("bright", false)) { prefs.set("bright", it) }
            if (endless) ChoiceRow("Which words?", "Starts a new word", FiveGuess.Grades, prefs.number("grade", 1)) { prefs.set("grade", it); options = false; if (!finished) { finished = true; now = now.copy(streak = if (now.guesses.isEmpty()) now.streak else 0); scope.launch { next() } } }
        }
        OptionsSheet(numbers, "Your numbers", { numbers = false }) { FiveNumbers(prefs, colours) }
    } }
}

/** The walnut bed the keys sit in, a strip of the same wood as the tray. */
private fun DrawScope.drawFiveBed() {
    val dark = Look.dark; val r = CornerRadius(14.dp.toPx())
    drawRoundRect(Color.Black.copy(alpha = .14f), Offset(0f, 3.dp.toPx()), size, r)
    drawRoundRect(Brush.verticalGradient(listOf(if (dark) Color(0xFF5A3B27) else Color(0xFF8E5B39), if (dark) Color(0xFF3A2416) else Color(0xFF6A3F23))), Offset.Zero, size, r)
    drawRoundRect(Color.White.copy(alpha = if (dark) .10f else .22f), Offset(1.dp.toPx(), 1.dp.toPx()), Size(size.width - 2.dp.toPx(), size.height - 2.dp.toPx()), r, style = Stroke(1.5.dp.toPx()))
}

private const val FIVE_RATIO = .80f
private const val FIVE_FLIP_MS = 1700

/** Where the wells lie on a board of [area]: the left and top of the first well and the distance from one to the next. */
private class FiveGeometry(val left: Float, val top: Float, val step: Float, val tile: Float, val frame: Float)
private fun fiveGeometry(area: Size): FiveGeometry {
    val frame = minOf(area.width, area.height * FIVE_RATIO) * .055f; val step = minOf((area.width - frame * 2) / 5f, (area.height - frame * 2) / 6f)
    val left = (area.width - step * 5) / 2; val top = (area.height - step * 6) / 2
    return FiveGeometry(left, top, step, step * .87f, frame)
}


private fun fiveWords(s: FiveGuessState): String {
    val names = mapOf(FiveGuess.RIGHT to "right place", FiveGuess.ELSEWHERE to "in the word, other place", FiveGuess.ABSENT to "not in the word")
    val tries = s.guesses.joinToString(". ") { g -> val m = FiveGuess.marks(g, s.answer); g.uppercase() + ": " + g.indices.joinToString(", ") { "${g[it].uppercaseChar()} ${names[m[it]]}" } }
    return "Five-Letter Guess. ${s.guesses.size} of 6 tries used. $tries${if (s.typed.isNotEmpty()) ". Typed ${s.typed.uppercase()}" else ""}"
}

@Composable
private fun FiveNumbers(prefs: PuzzlePrefs, colours: FiveColours) {
    val played = prefs.number("played", 0); val won = prefs.number("won", 0)
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        for ((v, label) in listOf("$played" to "Played", "${if (played == 0) 0 else won * 100 / played}%" to "Won", "${prefs.number("streak", 0)}" to "In a row", "${prefs.number("best", 0)}" to "Best run")) Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(v, fontSize = 26.sp, lineHeight = 30.sp, fontWeight = FontWeight.Black); Text(label, fontSize = 13.sp, lineHeight = 16.sp, color = Look.InkSoft, fontWeight = FontWeight.Bold)
        }
    }
    Text("Tries needed", Modifier.padding(start = 4.dp, top = 8.dp), fontSize = 16.sp, fontWeight = FontWeight.Bold)
    val counts = (1..6).map { prefs.number("g$it", 0) }; val most = counts.maxOrNull()?.coerceAtLeast(1) ?: 1
    for (t in 1..6) Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("$t", Modifier.width(16.dp), fontSize = 15.sp, fontWeight = FontWeight.Black)
        BoxWithConstraints(Modifier.weight(1f).height(26.dp)) {
            val w = maxWidth * (.12f + .88f * counts[t - 1] / most.toFloat())
            Box(Modifier.width(w).fillMaxHeight().graphicsLayer { shape = RoundedCornerShape(8.dp); clip = true }.drawWithCache { onDrawBehind { drawRect(if (counts[t - 1] > 0) colours.right else colours.absent) } }, contentAlignment = Alignment.CenterEnd) {
                Text("${counts[t - 1]}", Modifier.padding(end = 8.dp), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black)
            }
        }
    }
}

// ==================== THE TRAY ====================

/** A walnut tray with six rows of wells, brass studs at the corners and a soft shine along the top. */
private fun DrawScope.drawFiveTray(g: FiveGeometry, area: Size, rows: Int = 6) {
    val dark = Look.dark; val r = CornerRadius(g.frame * 1.3f)
    val o = Offset(g.left - g.frame, g.top - g.frame); val s = Size(g.step * 5 + g.frame * 2, g.step * rows + g.frame * 2)
    val light = if (dark) Color(0xFF6E4A33) else Color(0xFF9A6440); val mid = if (dark) Color(0xFF4E321F) else Color(0xFF7A4A2C); val low = if (dark) Color(0xFF2E1C11) else Color(0xFF4F2E19)
    for (i in 3 downTo 1) drawRoundRect(Color.Black.copy(alpha = .08f), o + Offset(0f, g.frame * .22f * i), s, r)
    drawRoundRect(low, o + Offset(0f, g.frame * .16f), s, r)
    drawRoundRect(Brush.linearGradient(listOf(light, mid, lerp(mid, low, .4f)), o, o + Offset(s.width, s.height)), o, s, r)
    clipPath(Path().apply { addRoundRect(RoundRect(o.x, o.y, o.x + s.width, o.y + s.height, r)) }) {
        for ((p, bend, w) in FiveGrain) { val y = o.y + s.height * p; val line = Path().apply { moveTo(o.x, y); cubicTo(o.x + s.width * .35f, y + s.height * bend, o.x + s.width * .65f, y - s.height * bend, o.x + s.width, y + s.height * bend * .4f) }; drawPath(line, low.copy(alpha = .12f + .16f * w), style = Stroke(g.frame * (.05f + .12f * w))) }
        drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = if (dark) .10f else .20f), Color.Transparent), o.y, o.y + s.height * .3f), o, Size(s.width, s.height * .3f))
    }
    drawRoundRect(Color.White.copy(alpha = if (dark) .14f else .30f), o + Offset(g.frame * .1f, g.frame * .1f), Size(s.width - g.frame * .2f, s.height - g.frame * .2f), r, style = Stroke(g.frame * .09f))
    for ((x, y) in listOf(0f to 0f, 1f to 0f, 0f to 1f, 1f to 1f)) { val c = o + Offset(g.frame * .52f + (s.width - g.frame * 1.04f) * x, g.frame * .52f + (s.height - g.frame * 1.04f) * y); drawFiveStud(c, g.frame * .26f) }
    for (row in 0 until rows) for (col in 0 until 5) {
        val c = Offset(g.left + (col + .5f) * g.step, g.top + (row + .5f) * g.step); val w = g.tile * 1.04f; val wo = c - Offset(w / 2, w / 2); val wr = CornerRadius(w * .18f)
        drawRoundRect(if (dark) Color(0xFF1C110A) else Color(0xFF3A2112), wo, Size(w, w), wr)
        drawRoundRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .45f), Color.Transparent), wo.y, wo.y + w * .35f), wo, Size(w, w), wr)
        drawRoundRect(Color.White.copy(alpha = if (dark) .07f else .14f), wo + Offset(0f, w * .02f), Size(w, w), wr, style = Stroke(w * .03f))
    }
}
private val FiveGrain = Random(8).let { r -> List(22) { Triple(r.nextFloat(), r.nextFloat() * .05f - .025f, r.nextFloat()) } }

private fun DrawScope.drawFiveStud(c: Offset, r: Float) {
    drawCircle(Color.Black.copy(alpha = .30f), r, c + Offset(r * .12f, r * .2f))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF1B8), Color(0xFFE0A93A), Color(0xFF8C5A14)), c - Offset(r * .35f, r * .35f), r * 1.5f), r, c)
}

/** One letter tile. [face] is ivory until it turns; [mark] adds a small sign so the colours never stand alone. */
private fun DrawScope.drawFiveTile(ink: PuzzleInk, c: Offset, w: Float, face: Color, edge: Color, letter: Char?, letterColour: Color, mark: Int = -1, alpha: Float = 1f) {
    if (w < 1f) return
    val o = c - Offset(w / 2, w / 2); val r = CornerRadius(w * .17f); val foot = w * .07f
    drawRoundRect(Color.Black.copy(alpha = .28f * alpha), o + Offset(w * .02f, foot * 1.1f), Size(w, w), r)
    drawRoundRect(edge, o, Size(w, w), r, alpha = alpha)
    drawRoundRect(Brush.verticalGradient(listOf(lerp(face, Color.White, .22f), face, lerp(face, Color.Black, .04f)), o.y, o.y + w), o, Size(w, w - foot), r, alpha = alpha)
    drawRoundRect(Color.White.copy(alpha = .38f * alpha), o + Offset(w * .14f, w * .08f), Size(w * .72f, w * .09f), CornerRadius(w * .045f))
    if (letter != null) with(ink) { word(letter.uppercase(), Offset(c.x, c.y - foot * .5f), w * .56f, letterColour, FontWeight.Black, alpha) }
    val m = Offset(o.x + w * .82f, o.y + w * .78f); val q = w * .075f
    when (mark) {
        FiveGuess.RIGHT -> drawTick(m, q, Color.White.copy(alpha = .9f * alpha))
        FiveGuess.ELSEWHERE -> drawCircle(Color.White.copy(alpha = .9f * alpha), q * .8f, m, style = Stroke(q * .45f))
    }
}

@Composable
private fun FiveBoard(
    s: FiveGuessState, colours: FiveColours, flipRow: Int, flip: () -> Float, shake: () -> Float, popAt: Int, pop: () -> Float, deal: () -> Float,
    hint: FiveHint?, glow: () -> Float, wave: BoardWave, modifier: Modifier
) {
    val ink = rememberPuzzleInk(); val dark = Look.dark
    key(dark) { Canvas(Modifier.fillMaxSize().drawWithCache { val g = fiveGeometry(size); onDrawBehind { drawFiveTray(g, size) } }) { } }
    Canvas(modifier) {
        val g = fiveGeometry(size); val come = deal(); val row = s.guesses.size; val typing = !FiveGuess.over(s)
        for (r in 0 until 6) {
            val k = ((come * 1.6f - r * .1f)).coerceIn(0f, 1f).let { it * (2 - it) }; if (k <= 0f) continue
            val sway = if (r == row && typing) shake().let { if (it > 0f) sin(it * 26f) * it * g.step * .16f else 0f } else 0f
            for (col in 0 until 5) {
                val c = Offset(g.left + (col + .5f) * g.step + sway, g.top + (r + .5f) * g.step - (1f - k) * g.step * .3f - wave.lift(r * 5 + col) * g.step * .32f)
                if (r < row) {
                    val guess = s.guesses[r]; val m = FiveGuess.marks(guess, s.answer)
                    val p = if (r == flipRow) ((flip() * FIVE_FLIP_MS - col * 280f) / 420f).coerceIn(0f, 1f) else 1f
                    val sy = abs(cos(p * PI.toFloat())).coerceAtLeast(.02f); val turned = p >= .5f
                    scale(1f, sy, c) {
                        if (turned) drawFiveTile(ink, c, g.tile, colours.of(m[col]), lerp(colours.of(m[col]), Color.Black, .32f), guess[col], Color.White, m[col], k)
                        else drawFiveTile(ink, c, g.tile, colours.ivory, colours.ivoryEdge, guess[col], colours.letter, alpha = k)
                    }
                } else if (r == row && typing) {
                    val ch = s.typed.getOrNull(col)
                    if (ch != null) { val q = if (col == popAt) pop() else 1f; drawFiveTile(ink, c, g.tile * q.coerceAtMost(1.12f), colours.ivory, colours.ivoryEdge, ch, colours.letter, alpha = k) }
                    else s.shown[col]?.let { sc -> with(ink) { word(sc.uppercase(), c, g.tile * .5f, if (dark) Color(0xFFFFE6A8) else Color(0xFFFFE2A0), FontWeight.Black, .75f * k) } }
                    if (hint != null && hint.place == col) { val a = glow(); drawRoundRect(if (hint.wrong) Color(0xFFFF6B7D) else Look.Honey, c - Offset(g.tile * .56f, g.tile * .56f), Size(g.tile * 1.12f, g.tile * 1.12f), CornerRadius(g.tile * .22f), style = Stroke(g.tile * .08f), alpha = a)
                        if (!hint.wrong && ch == null) with(ink) { word(hint.letter.uppercase(), c, g.tile * .56f, Look.Honey, FontWeight.Black, a) } }
                    if (col == s.typed.length && hint == null) drawRoundRect(Color.White.copy(alpha = if (dark) .20f else .28f), c - Offset(g.tile * .52f, g.tile * .52f), Size(g.tile * 1.04f, g.tile * 1.04f), CornerRadius(g.tile * .2f), style = Stroke(g.tile * .045f))
                }
            }
        }
    }
}

// ==================== COVER AND GUIDE ====================

private val FiveCoverRows = listOf("plant" to "smart", "stair" to "smart", "smart" to "smart")

/** A small tray with [rows] tries, centred in [box]. [turn] says how far each row has turned, 0..1, per tile. */
private fun DrawScope.fiveMiniTray(ink: PuzzleInk, rows: List<Pair<String, String>>, total: Int, w: Float, at: Offset, turn: (Int, Int) -> Float = { _, _ -> 1f }, typed: String = "", bright: Boolean = false) {
    val colours = FiveColours(bright); val step = w / 5f; val h = step * total; val g = FiveGeometry(at.x, at.y, step, step * .87f, step * .3f)
    drawFiveTray(g, Size(w, h), total)
    for ((r, pair) in rows.withIndex()) { val (guess, answer) = pair; val m = FiveGuess.marks(guess, answer)
        for (c in 0 until 5) { val p = turn(r, c); val ctr = Offset(at.x + (c + .5f) * step, at.y + (r + .5f) * step); val sy = abs(cos(p * PI.toFloat())).coerceAtLeast(.02f)
            scale(1f, sy, ctr) { if (p >= .5f) drawFiveTile(ink, ctr, g.tile, colours.of(m[c]), lerp(colours.of(m[c]), Color.Black, .32f), guess[c], Color.White, m[c]) else drawFiveTile(ink, ctr, g.tile, colours.ivory, colours.ivoryEdge, guess[c], colours.letter) } } }
    for ((c, ch) in typed.withIndex()) drawFiveTile(ink, Offset(at.x + (c + .5f) * step, at.y + (rows.size + .5f) * step), g.tile, colours.ivory, colours.ivoryEdge, ch, colours.letter)
}

internal val FiveGuessCover: DrawScope.(TextMeasurer) -> Unit = { m ->
    val ink = PuzzleInk(m); val w = minOf(size.width * .74f, size.height * .80f * 5f / 3f * .86f); val h = w / 5f * 3f
    fiveMiniTray(ink, FiveCoverRows, 3, w, Offset((size.width - w) / 2, (size.height - h) / 2))
}

internal val FiveGuessGuide = listOf(
    GuidePage("Guess the hidden word", "Type any five-letter word and press Enter. You have six tries to find the word.", 4.6f) { t, m ->
        val ink = PuzzleInk(m); val w = minOf(size.width * .78f, size.height * .62f * 5f / 3f); val at = Offset((size.width - w) / 2, size.height * .14f)
        val typed = "plant".take((t / .32f).toInt().coerceIn(0, 5)); val turning = t > 2.0f
        if (!turning) fiveMiniTray(ink, emptyList(), 3, w, at, typed = typed)
        else fiveMiniTray(ink, listOf("plant" to "smart"), 3, w, at, { _, c -> ((t - 2.0f - c * .22f) / .35f).coerceIn(0f, 1f) })
        val key = Offset(size.width / 2, size.height * .82f); drawRoundRect(Look.Cream, key - Offset(size.width * .17f, size.height * .065f), Size(size.width * .34f, size.height * .13f), CornerRadius(size.height * .05f))
        with(ink) { word("Enter", key, size.height * .07f, Look.Ink, FontWeight.Black) }
        drawFinger(key + Offset(size.width * .03f, size.height * .03f), size.width * .12f, smooth(t, 1.4f, 1.7f) * (1f - smooth(t, 2.4f, 2.8f)), t in 1.75f..2.05f)
    },
    GuidePage("Colours point the way", "Green is in the right place. Gold is in the word, but somewhere else. Grey is not in the word.", 4.4f) { t, m ->
        val ink = PuzzleInk(m); val c = FiveColours(false); val s = minOf(size.width * .19f, size.height * .22f)
        for ((i, pair) in listOf(Triple('s', FiveGuess.RIGHT, "Right place"), Triple('t', FiveGuess.ELSEWHERE, "Somewhere else"), Triple('i', FiveGuess.ABSENT, "Not in it")).withIndex()) {
            val (ch, mk, label) = pair; val y = size.height * (.16f + i * .29f); val p = smooth(t, .3f + i * .5f, .7f + i * .5f); val ctr = Offset(size.width * .22f, y + s * .5f); val sy = abs(cos(p * PI.toFloat())).coerceAtLeast(.02f)
            scale(1f, sy, ctr) { if (p >= .5f) drawFiveTile(ink, ctr, s, c.of(mk), lerp(c.of(mk), Color.Black, .32f), ch, Color.White, mk) else drawFiveTile(ink, ctr, s, c.ivory, c.ivoryEdge, ch, c.letter) }
            val box = Offset(size.width * .38f, y + s * .12f); drawRoundRect(Look.Cream, box, Size(size.width * .56f, s * .76f), CornerRadius(s * .3f), alpha = p)
            with(ink) { word(label, box + Offset(size.width * .28f, s * .38f), s * .30f, Look.Ink, FontWeight.Black, p) }
        }
    },
    GuidePage("Use what you learn", "The keys take the colours too. Try words that fit what you know, and the word appears.", 4.8f) { t, m ->
        val ink = PuzzleInk(m); val w = minOf(size.width * .78f, size.height * .62f * 5f / 3f); val at = Offset((size.width - w) / 2, size.height * .10f)
        fiveMiniTray(ink, FiveCoverRows, 3, w, at, { r, c -> if (r < 2) 1f else ((t - 1.0f - c * .22f) / .35f).coerceIn(0f, 1f) })
        if (t > 2.4f) { val k = smooth(t, 2.4f, 3.0f); for (i in 0 until 3) { val ang = i * 2.1f + t * 3f; drawCircle(Color(0xFFFFE08A), w * .012f * k, Offset(size.width / 2 + cos(ang) * w * .4f * k, at.y + w * .5f + sin(ang) * w * .25f * k), alpha = 1f - smooth(t, 3.6f, 4.4f)) } }
    },
    GuidePage("Help, every day", "Hint shows one more letter and tells you why. Play today's word, or keep going in Endless.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val w = minOf(size.width * .78f, size.height * .62f * 5f / 3f); val at = Offset((size.width - w) / 2, size.height * .14f)
        fiveMiniTray(ink, listOf("plant" to "smart"), 3, w, at); val step = w / 5f; val ctr = Offset(at.x + 4.5f * step, at.y + 1.5f * step); val a = .5f + .5f * abs(sin(t * 2.8f))
        drawRoundRect(Look.Honey, ctr - Offset(step * .5f, step * .5f), Size(step, step), CornerRadius(step * .2f), style = Stroke(step * .07f), alpha = a); with(ink) { word("T", ctr, step * .5f, Look.Honey, FontWeight.Black, a) }
        val c = Offset(size.width / 2, size.height * .82f); val r = size.height * .085f; drawCircle(Look.Cream, r, c); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFE08A).copy(alpha = a * .8f), Color.Transparent), c, r * 2f), r * 2f, c)
        drawCircle(Color(0xFFF2A41F), r * .42f, c - Offset(0f, r * .14f)); drawRoundRect(Color(0xFFB87A1C), c + Offset(-r * .20f, r * .28f), Size(r * .40f, r * .26f), CornerRadius(r * .08f))
    }
)
