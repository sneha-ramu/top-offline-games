package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.pointerInput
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
import com.topgames.core.games.SpellingHive
import com.topgames.core.games.SpellingHiveState
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// Spelling Hive: seven wax cells of a honeycomb on a driftwood board. The golden centre letter is in every word.

@Composable
internal fun SpellingHiveGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) = WordFiles("common", "dictionary") {
    val daily = state.dailyModeActive; val endless = !daily && game.id in state.config.endlessGames
    key(endless, daily) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<SpellingHiveState>(store, game.id, session) { it.endless == endless && it.daily == daily && (endless || daily || it.level == level) && it.outer.length == 6 && it.answers.isNotEmpty() }
        val first = remember(session) { saved ?: when { daily -> SpellingHive.daily(currentEpochDay()); endless -> SpellingHive.endless(Random.nextInt(1, Int.MAX_VALUE)); else -> SpellingHive.new(level) } }
        HiveTable(game, state, store, prefs, endless, first)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HiveTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: SpellingHiveState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    var now by remember(session) { mutableStateOf(first) }
    var kept by remember(session) { mutableStateOf(true) }; var moving by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    var hint by remember(session) { mutableStateOf<Pair<String, String>?>(null) }
    var options by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var note by remember(session) { mutableStateOf<String?>(null) }; var noteJob by remember(session) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val press = remember(session) { Animatable(0f) }; var pressed by remember(session) { mutableStateOf(-1) }
    val spin = remember(session) { Animatable(0f) }; val shake = remember(session) { Animatable(0f) }; val shine = remember(session) { Animatable(0f) }; val deal = remember(session) { Animatable(0f) }
    var boardPx by remember { mutableStateOf(Size(1f, 1f)) }
    val ink = rememberPuzzleInk()
    LaunchedEffect(session) { deal.animateTo(1f, tween(700, easing = LinearEasing)) }

    fun say(words: String) { note = words; noteJob?.cancel(); noteJob = scope.launch { delay(1500); note = null } }

    suspend fun next() {
        val old = now; moving = true; deal.animateTo(0f, tween(300))
        now = SpellingHive.endless(Random.nextInt(1, Int.MAX_VALUE), SpellingHive.key(old)).copy(streak = old.streak, done = old.done, points = old.points)
        hint = null; cheer = null; store.playClip("paper_swipe_brush.wav", gain = .5f); deal.animateTo(1f, tween(700, easing = LinearEasing)); moving = false
    }
    /** The goal rank is reached: a level is won, today's hive is noted, Endless moves on. The player may keep finding words. */
    fun reachGoal() {
        if (now.settled) return
        now = if (endless) now.copy(settled = true, done = now.done + 1, streak = now.streak + 1, points = now.points + SpellingHive.score(now)) else now.copy(settled = true)
        scope.launch {
            delay(600); haptic.performHapticFeedback(HapticFeedbackType.LongPress); cheer = SpellingHive.praise(now)
            for (k in 0..4) { store.playClip("hive_word_${k % 3 + 1}.wav", k * 2, .7f); delay(110) }
            delay(800)
            when {
                endless -> { store.updateVaultBestScore(game, now.done * 100 + now.points / 10); delay(1400); next() }
                now.daily -> store.recordVaultWin(game, SpellingHive.score(now) * 10, "Today's hive: ${SpellingHive.Ranks[SpellingHive.rank(now)].first}!", SpellingHive.stars(now))
                else -> { kept = false; store.recordVaultWin(game, SpellingHive.score(now) * 10, SpellingHive.praise(now), SpellingHive.stars(now)) }
            }
        }
    }

    fun letter(c: Char) { if (moving) return; now = SpellingHive.type(now, c); store.playClip("hive_tap_${(now.typed.length - 1) % 3 + 1}.wav", gain = .55f) }
    fun tapCell(i: Int) { val c = if (i == 0) now.centre else now.outer[i - 1]; pressed = i; scope.launch { press.snapTo(1f); press.animateTo(0f, tween(260)) }; letter(c); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    fun back() { if (now.typed.isEmpty()) return; now = SpellingHive.back(now); store.playClip("word_back.wav", gain = .45f) }
    fun shuffle() { now = SpellingHive.shuffle(now, Random.nextInt()); store.playClip("wheel_shuffle.wav", gain = .5f); scope.launch { spin.snapTo(1f); spin.animateTo(0f, spring(dampingRatio = .6f, stiffness = 160f)) } }
    fun enter() {
        if (moving || now.typed.isEmpty()) return
        when (val t = SpellingHive.send(now)) {
            is SpellingHive.Try.Refused -> { say(t.why); store.playClip("word_no.wav", gain = .45f); scope.launch { shake.snapTo(1f); shake.animateTo(0f, tween(420, easing = LinearEasing)); now = now.copy(typed = "") } }
            is SpellingHive.Try.Found -> {
                val before = SpellingHive.rank(now); now = t.state; if (hint != null && hint!!.second == t.word.take(2)) hint = null
                val c = Offset(boardPx.width / 2, boardPx.height * .58f)
                if (t.pangram) { say("Pangram! +${t.points}"); store.playClip("hive_pangram.wav", gain = .75f); scope.launch { shine.snapTo(0f); shine.animateTo(1f, tween(1100)) }; repeat(3) { sparks.burst(c, listOf(Color(0xFFFFD24A), Color.White, Color(0xFFFFA62B))[it], boardPx.minDimension * .2f, 10, 1.2f) } }
                else { say((if (t.bonus) "Bonus word! " else listOf("Good!", "Nice!", "Lovely!", "Super!")[minOf(3, (t.word.length - 4).coerceAtLeast(0))] + " ") + "+${t.points}"); store.playClip("hive_word_${minOf(3, t.word.length - 3)}.wav", gain = .65f); sparks.burst(c, Color(0xFFFFD24A), boardPx.minDimension * .12f, 6, .8f) }
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                val after = SpellingHive.rank(now)
                if (after > before && !SpellingHive.reached(now)) scope.launch { delay(900); say("New rank: ${SpellingHive.Ranks[after].first}") }
                if (SpellingHive.reached(now)) reachGoal()
            }
        }
    }
    fun askHint() { if (moving) return; hint = SpellingHive.hint(now) ?: return; store.playClip("marimba_win_note.wav", -5, .5f) }
    fun follow() { val h = hint ?: return; hint = null; now = SpellingHive.take(now, h.second); store.playClip("hive_tap_2.wav", gain = .6f) }

    PuzzleRoom({ k, _ ->
        val c = wordLetterOf(k)
        when {
            options -> false
            c != null -> { if (c == now.centre || c in now.outer) letter(c) else { say("Only the hive's letters"); store.playClip("word_no.wav", gain = .3f) }; true }
            k == Key.Backspace || k == Key.Delete -> { back(); true }
            k == Key.Enter || k == Key.NumPadEnter -> { enter(); true }
            k == Key.Spacebar -> { shuffle(); true }
            k == Key.Escape -> { if (hint != null) hint = null else now = now.copy(typed = ""); true }
            else -> false
        }
    }) { low ->
        GameTable(
            ratio = { _ -> HIVE_RATIO }, side = if (low) 330.dp else 370.dp,
            top = { m, _ ->
                val goal = SpellingHive.Ranks[SpellingHive.goal(now)].first
                val title = (if (endless) "Endless" + (if (now.done > 0) "  ·  ${now.done} ${if (now.done == 1) "hive" else "hives"}" else "") else if (now.daily) "Today's hive" else "Level ${now.level}") + "  ·  Goal: $goal"
                val r = SpellingHive.rank(now)
                PuzzleTop(m, title, "${SpellingHive.Ranks[r].first}  ·  ${SpellingHive.score(now)} points", r / (SpellingHive.Ranks.size - 1f), { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.first, "Start it", ::follow, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(if (low) 6.dp else 9.dp)) {
                        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 6.dp) {
                            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text("${now.found.size} of ${now.answers.size} everyday words" + (if (now.bonus.isNotEmpty()) "  ·  ${now.bonus.size} bonus" else ""), fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, color = Look.InkSoft)
                                FlowRow(Modifier.heightIn(min = 22.dp, max = if (low) 52.dp else if (wide) 200.dp else 84.dp).verticalScroll(rememberScrollState()).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    for (w in (now.found + now.bonus).sorted()) { val pan = SpellingHive.isPangram(now, w)
                                        Text(w.replaceFirstChar { it.uppercase() }, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = if (pan) FontWeight.Black else FontWeight.Bold, color = if (pan) Color(0xFFC8860B) else if (w in now.bonus) Look.InkSoft else Look.Ink) }
                                    if (now.found.isEmpty() && now.bonus.isEmpty()) Text("Your words appear here", fontSize = 14.sp, color = Look.InkSoft)
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LookButton("Delete", Modifier.weight(1f), Icons.AutoMirrored.Rounded.Backspace, quiet = true, height = if (low) 44.dp else 52.dp) { back() }
                            LookButton("Enter", Modifier.weight(1.3f), height = if (low) 44.dp else 52.dp) { enter() }
                        }
                        val list = listOf(
                            PuzzleTool(Icons.Rounded.Shuffle, "Shuffle") { shuffle() },
                            PuzzleTool(Icons.Rounded.Lightbulb, "Hint") { askHint() },
                            PuzzleTool(if (now.daily) Icons.Rounded.Flag else Icons.Rounded.CalendarToday, if (now.daily) "Levels" else "Today") { store.playTap(); store.openVaultGame(game, !now.daily) },
                        ) + (if (!now.daily) listOf(endlessTool(store, game.id, endless, true)) else emptyList())
                        if (low) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) { list.forEach { RoundTool(it) } }
                        else ToolGrid(Modifier.fillMaxWidth(), false, *list.map { t -> @Composable { md: Modifier -> ToolTile(md, t.icon, t.label, ready = t.ready, onClick = t.onClick) } }.toTypedArray())
                    }
                }
            }
        ) { _ ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()
                    .semantics { contentDescription = "Spelling Hive. Centre letter ${now.centre.uppercaseChar()}, outer letters ${now.outer.uppercase().toList().joinToString(" ")}. Typed: ${now.typed.ifEmpty { "nothing" }}" }
                    .pointerInput(session) { detectTapGestures { p -> hiveCellAt(Size(size.width.toFloat(), size.height.toFloat()), p)?.let { tapCell(it) } } }) {
                    boardPx = size
                    drawHive(ink, now, pressed, press.value, spin.value, shake.value, shine.value, deal.value, hint?.second ?: "")
                }
                SparkLayer(sparks, Modifier.fillMaxSize())
                Box(Modifier.align(Alignment.TopCenter)) { WordNote(note) }
                Cheer(cheer)
            }
        }
        OptionsSheet(options, "Ranks", { options = false }) {
            Text("Four-letter words score 1. Longer words score a point a letter. A pangram uses all seven letters and scores 7 more.", color = Look.InkSoft, fontSize = 14.sp, modifier = Modifier.padding(4.dp))
            for ((i, r) in SpellingHive.Ranks.withIndex()) Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp)) {
                Text(r.first, Modifier.weight(1f), fontSize = 15.sp, fontWeight = if (i == SpellingHive.rank(now)) FontWeight.Black else FontWeight.Bold, color = if (i <= SpellingHive.rank(now)) Look.Ink else Look.InkSoft)
                Text("${SpellingHive.need(now, i)} points", fontSize = 15.sp, color = Look.InkSoft)
            }
        }
    }
}

// ==================== THE HIVE ====================

private const val HIVE_RATIO = .95f

/** Centre and radius of each cell: 0 is the middle, 1..6 go round from the top. */
private fun hiveCells(area: Size): List<Pair<Offset, Float>> {
    val c = Offset(area.width / 2, area.height * .6f); val r = minOf(area.width / 6.4f, area.height / 8.1f); val d = r * 1.78f
    return listOf(c to r) + (0 until 6).map { k -> val a = -PI / 2 + k * PI / 3; Offset(c.x + (cos(a) * d).toFloat(), c.y + (sin(a) * d).toFloat()) to r }
}
private fun hiveCellAt(area: Size, p: Offset): Int? = hiveCells(area).indexOfFirst { (o, r) -> (o - p).getDistance() < r * .95f }.takeIf { it >= 0 }

private fun hexPath(c: Offset, r: Float): Path { val p = Path(); for (k in 0 until 6) { val a = k * PI / 3; val x = c.x + (cos(a) * r).toFloat(); val y = c.y + (sin(a) * r).toFloat(); if (k == 0) p.moveTo(x, y) else p.lineTo(x, y) }; p.close(); return p }

/** The typed word above, then the seven cells on a round driftwood board. */
private fun DrawScope.drawHive(ink: PuzzleInk, s: SpellingHiveState, pressed: Int, press: Float, spin: Float, shake: Float, shine: Float, deal: Float, clue: String) {
    val cells = hiveCells(size); val (c, r) = cells[0]; val dark = Look.dark
    // The board.
    drawCircle(Color.Black.copy(alpha = .18f), r * 3.05f, c + Offset(0f, r * .1f))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(if (dark) Color(0xFF6E5A48) else Color(0xFFEAD7B8), if (dark) Color(0xFF4A3B2F) else Color(0xFFC9A77C)), c, r * 3.1f), r * 3.0f, c)
    for (k in 1..4) drawCircle(Color.Black.copy(alpha = .04f), r * (0.8f * k), c, style = Stroke(r * .03f))
    if (shine > 0f && shine < 1f) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFE07A).copy(alpha = .7f * (1f - shine)), Color.Transparent), c, r * 3.6f * (.5f + shine)), r * 3.6f * (.5f + shine), c)
    for ((i, cell) in cells.withIndex()) {
        val (o0, rr) = cell; val ang = spin * PI.toFloat() * .5f
        val o = if (i == 0) o0 else Offset(c.x + (o0.x - c.x) * cos(ang) - (o0.y - c.y) * sin(ang), c.y + (o0.x - c.x) * sin(ang) + (o0.y - c.y) * cos(ang))
        val k = ((deal - i * .07f) / .45f).coerceIn(0f, 1f); val ch = if (i == 0) s.centre else s.outer[i - 1]
        val sc = k * (1f - (if (i == pressed) press * .12f else 0f))
        scale(sc, o) {
            val hex = hexPath(o, rr * .96f)
            translate(0f, rr * .08f) { drawPath(hex, Color.Black.copy(alpha = .18f)) }
            drawPath(hex, if (i == 0) Brush.verticalGradient(listOf(Color(0xFFFFD45E), Color(0xFFF2A922)), o.y - rr, o.y + rr) else Brush.verticalGradient(listOf(if (dark) Color(0xFFF3E6CC) else Color(0xFFFFF7E4), if (dark) Color(0xFFD9C6A2) else Color(0xFFF0DFBE)), o.y - rr, o.y + rr))
            drawPath(hexPath(o, rr * .84f), Color.White.copy(alpha = if (i == 0) .25f else .5f), style = Stroke(rr * .05f))
            val lit = clue.isNotEmpty() && ch in clue.take(1)
            if (lit) drawPath(hex, Look.Honey, style = Stroke(rr * .12f))
            with(ink) { word(ch.uppercase(), o + Offset(0f, rr * .05f), rr * .82f, if (i == 0) Color(0xFF5A3300) else Color(0xFF3A2A44), FontWeight.Black) }
        }
    }
    // The word being typed: the centre letter in gold, a letter not in the hive in grey.
    val word = s.typed; val y = size.height * .125f; val jig = sin(shake * 30f) * shake * r * .3f
    if (word.isEmpty()) { drawLine(Look.Ink.copy(alpha = .35f), Offset(c.x - r * .5f, y + r * .42f), Offset(c.x + r * .5f, y + r * .42f), r * .06f) }
    else {
        val px = minOf(r * .78f, size.width * .9f / (word.length * .72f)); val step = px * .70f; val x0 = c.x - step * (word.length - 1) / 2 + jig
        for ((i, ch) in word.withIndex()) { val col = when { ch == s.centre -> Color(0xFFE09A12); ch in s.outer -> Look.Ink; else -> Look.InkSoft.copy(alpha = .6f) }; with(ink) { word(ch.uppercase(), Offset(x0 + i * step, y + r * .05f), px, if (Look.dark && col == Look.Ink) Color.White else col, FontWeight.Black) } }
    }
}

// ==================== COVER AND GUIDE ====================

private val HiveSample = SpellingHiveState('a', "lpnetr", listOf("plant", "planet", "parental"))

internal val SpellingHiveCover: DrawScope.(TextMeasurer) -> Unit = { m ->
    val ink = PuzzleInk(m); val w = minOf(size.width * .6f, size.height * .9f * HIVE_RATIO); val h = w / HIVE_RATIO
    translate((size.width - w) / 2, (size.height - h) / 2 - h * .1f) { val area = Size(w, h); hiveArea(area) { drawHive(ink, HiveSample, -1, 0f, 0f, 0f, 0f, 1f, "") } }
}
private fun DrawScope.hiveArea(area: Size, block: DrawScope.() -> Unit) { val r = size.width - area.width; val b = size.height - area.height; inset(0f, 0f, r, b) { block() } }

internal val SpellingHiveGuide = listOf(
    GuidePage("Make words from the hive", "Tap letters to spell words of four letters or more, then press Enter. Letters may be used again.", 4.6f) { t, m ->
        val ink = PuzzleInk(m); val n = ((t - .4f) / .45f).toInt().coerceIn(0, 5)
        drawHive(ink, HiveSample.copy(typed = "plant".take(n)), -1, 0f, 0f, 0f, 0f, 1f, "")
    },
    GuidePage("Always use the centre", "Every word needs the golden centre letter. A word without it is not counted.", 4.0f) { t, m ->
        val ink = PuzzleInk(m); val bad = t < 2f
        drawHive(ink, HiveSample.copy(typed = if (bad) "pelt" else "petal"), -1, 0f, 0f, if (bad && t > 1.2f) ((2f - t) / .8f) else 0f, 0f, 1f, "")
    },
    GuidePage("Pangrams glow", "A word with all seven letters is a pangram. It scores seven extra points and lights up the hive.", 3.8f) { t, m ->
        val ink = PuzzleInk(m); drawHive(ink, HiveSample.copy(typed = if (t < 1.2f) "parental" else ""), -1, 0f, 0f, 0f, ((t - 1.2f) / 1.4f).coerceIn(0f, .99f), 1f, "")
    },
    GuidePage("Climb the ranks", "Points lift you from Beginner to Genius. Reach a level's goal to move on, or play today's hive and Endless.", 3.8f) { t, m ->
        val ink = PuzzleInk(m); val names = listOf("Good", "Solid", "Nice", "Great", "Genius"); val k = (t / .7f).toInt().coerceIn(0, 4)
        for ((i, nme) in names.withIndex()) { val y = size.height * (.12f + i * .16f); val on = i <= k
            drawCircle(if (on) Color(0xFFF2A922) else Look.CreamDeep, size.height * .045f, Offset(size.width * .3f, y))
            with(ink) { word(nme, Offset(size.width * .55f, y), size.height * .07f, if (on) Look.Ink else Look.InkSoft, FontWeight.Black) } }
    }
)
