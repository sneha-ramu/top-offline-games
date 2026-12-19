package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Shuffle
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
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.scale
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
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochDay
import com.topgames.core.games.LetterWheel
import com.topgames.core.games.LetterWheelState
import com.topgames.core.games.WheelHint
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// Letter Wheel: a wooden letter wheel under a calm painted landscape. Swipe the letters to fill the little crossword.

@Composable
internal fun LetterWheelGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) = WordFiles("common", "wheel", "dictionary") {
    val daily = state.dailyModeActive; val endless = !daily && game.id in state.config.endlessGames
    key(endless, daily) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<LetterWheelState>(store, game.id, session) { it.endless == endless && it.daily == daily && (endless || daily || it.level == level) && it.slots.isNotEmpty() }
        val first = remember(session) {
            saved ?: when { daily -> LetterWheel.daily(currentEpochDay()); endless -> LetterWheel.endless(prefs.number("grade", 1), Random.nextInt(1, Int.MAX_VALUE)); else -> LetterWheel.new(level) }
        }
        WheelTable(game, state, store, prefs, endless, first)
    }
}

/** Five calm places; the level picks one, ten levels each. */
private class WheelScene(val skyTop: Color, val skyLow: Color, val sun: Color, val far: Color, val mid: Color, val near: Color, val water: Boolean)
private val WheelScenes = listOf(
    WheelScene(Color(0xFFFFD9B8), Color(0xFFFFF2DC), Color(0xFFFFB86B), Color(0xFFB9C9A8), Color(0xFF8DB07A), Color(0xFF6C9A5E), false), // dawn meadow
    WheelScene(Color(0xFF9CC8F0), Color(0xFFE3F1FB), Color(0xFFFFF3C4), Color(0xFFA7B8D6), Color(0xFF7E9CC4), Color(0xFF5C7FA8), true), // mountain lake
    WheelScene(Color(0xFFF7A88A), Color(0xFFFFE0B0), Color(0xFFFFE9A0), Color(0xFFE5A77A), Color(0xFFD38B5C), Color(0xFFB06B45), false), // desert evening
    WheelScene(Color(0xFFB7E3E6), Color(0xFFEFFAF6), Color(0xFFFFF7D6), Color(0xFF9FD0C0), Color(0xFF6FB7A4), Color(0xFF3F9A8C), true), // sea coast
    WheelScene(Color(0xFFD7C6F2), Color(0xFFF6EEFF), Color(0xFFFFE6F0), Color(0xFFBFB2DA), Color(0xFF9C8DC4), Color(0xFF7A6CA6), false), // lavender hills
)
private fun wheelScene(s: LetterWheelState) = WheelScenes[(if (s.endless) s.done else if (s.daily) 3 else (s.level - 1) / 10) % WheelScenes.size]

@Composable
private fun WheelTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: LetterWheelState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    var now by remember(session) { mutableStateOf(first) }
    var finished by remember(session) { mutableStateOf(false) }
    var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    var hint by remember(session) { mutableStateOf<WheelHint?>(null) }
    var options by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var note by remember(session) { mutableStateOf<String?>(null) }; var noteJob by remember(session) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var path by remember(session) { mutableStateOf<List<Int>>(emptyList()) }; var finger by remember(session) { mutableStateOf<Offset?>(null) }
    val deal = remember(session) { Animatable(0f) }; val spin = remember(session) { Animatable(0f) }; val shake = remember(session) { Animatable(0f) }
    var landing by remember(session) { mutableStateOf("") }; val land = remember(session) { Animatable(1f) }; val glow = remember(session) { Animatable(0f) }
    var boardPx by remember { mutableStateOf(Size(1f, 1f)) }
    val ink = rememberPuzzleInk()
    LaunchedEffect(session) { deal.animateTo(1f, tween(800, easing = LinearEasing)) }
    LaunchedEffect(hint) { if (hint != null) while (true) { glow.animateTo(1f, tween(600)); glow.animateTo(.3f, tween(600)) } else glow.snapTo(0f) }

    fun say(words: String) { note = words; noteJob?.cancel(); noteJob = scope.launch { delay(1500); note = null } }
    fun cellCentre(key: Int): Offset { val g = wheelGeometry(boardPx, now); return Offset(g.left + (key % 100 + .5f) * g.step, g.top + (key / 100 + .5f) * g.step) }

    suspend fun next() {
        val old = now; deal.animateTo(0f, tween(300))
        now = LetterWheel.endless(prefs.number("grade", 1), Random.nextInt(1, Int.MAX_VALUE)).copy(streak = old.streak, done = old.done, points = old.points, spare = old.spare)
        hint = null; cheer = null; finished = false; landing = ""; store.playClip("paper_swipe_brush.wav", gain = .5f)
        deal.animateTo(1f, tween(800, easing = LinearEasing))
    }
    fun finish() {
        if (finished) return
        finished = true; hint = null
        if (!now.settled) now = if (endless) now.copy(settled = true, done = now.done + 1, streak = now.streak + 1, points = now.points + LetterWheel.score(now)) else now.copy(settled = true)
        scope.launch {
            delay(700); haptic.performHapticFeedback(HapticFeedbackType.LongPress); cheer = LetterWheel.praise(now)
            for (k in 0..4) { store.playClip("wheel_note_${k + 4}.wav", gain = .7f); delay(110) }
            delay(700)
            when {
                endless -> { store.updateVaultBestScore(game, now.done * 100 + now.points / 20); delay(1300); next() }
                now.daily -> store.recordVaultWin(game, LetterWheel.score(now), "Today's wheel solved!", LetterWheel.stars(now))
                else -> { kept = false; store.recordVaultWin(game, LetterWheel.score(now), LetterWheel.praise(now), LetterWheel.stars(now)) }
            }
        }
    }
    LaunchedEffect(session) { if (LetterWheel.won(now) && !(now.daily && now.settled)) { delay(700); finish() } }

    fun submit(word: String) {
        if (finished || word.isEmpty()) return
        when (val t = LetterWheel.send(now, word)) {
            is LetterWheel.Try.Answer -> {
                now = t.state; landing = t.word; if (hint != null && now.slots.first { it.word == t.word }.cells().any { (r, c) -> r * 100 + c == hint!!.cell }) hint = null
                store.playClip("wheel_land.wav", gain = .7f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                scope.launch { land.snapTo(0f); land.animateTo(1f, tween(520, easing = LinearEasing)) }
                val g = wheelGeometry(boardPx, now); val slot = now.slots.first { it.word == t.word }
                for ((r, c) in slot.cells()) sparks.burst(cellCentre(r * 100 + c), Color(0xFFFFE08A), g.step, 4, .6f)
                if (LetterWheel.won(now)) finish()
            }
            is LetterWheel.Try.Bonus -> { now = t.state; say(if (t.earned) "Bonus word! A free hint is yours" else "Bonus word: ${t.word.uppercase()}"); store.playClip("word_found_2.wav", 3, .6f) }
            is LetterWheel.Try.Again -> { say("Already found"); store.playClip("word_back.wav", gain = .5f) }
            is LetterWheel.Try.No -> { if (t.word.length >= 3) { store.playClip("word_no.wav", gain = .45f); scope.launch { shake.snapTo(1f); shake.animateTo(0f, tween(420, easing = LinearEasing)) } } }
        }
    }
    fun shuffle() { if (finished) return; now = LetterWheel.shuffle(now, Random.nextInt()); store.playClip("wheel_shuffle.wav", gain = .6f); scope.launch { spin.snapTo(-1f); spin.animateTo(0f, spring(dampingRatio = .6f, stiffness = 180f)) } }
    fun askHint() { if (finished) return; hint = LetterWheel.hint(now) ?: return; store.playClip("marimba_win_note.wav", -5, .5f) }
    fun follow() { val h = hint ?: return; hint = null; val before = now.found.size; now = LetterWheel.take(now, h); store.playClip("word_tile_set.wav", gain = .6f); if (now.found.size > before && LetterWheel.won(now)) finish() }

    PuzzleRoom({ k, _ ->
        val c = wordLetterOf(k)
        when {
            options -> false
            c != null -> { val i = now.letters.indices.firstOrNull { it !in path && now.letters[it] == c }; if (i != null) { path = path + i; store.playClip("wheel_note_${(path.size - 1) % 8 + 1}.wav", gain = .55f) }; true }
            k == Key.Backspace -> { path = path.dropLast(1); true }
            k == Key.Enter || k == Key.NumPadEnter -> { val w = path.map { now.letters[it] }.joinToString(""); path = emptyList(); submit(w); true }
            k == Key.Spacebar -> { shuffle(); true }
            k == Key.Escape -> { if (hint != null) hint = null else path = emptyList(); true }
            else -> false
        }
    }) { low -> BoxWithConstraints(Modifier.fillMaxSize()) { val short = !low && maxHeight < 700.dp
        GameTable(
            ratio = { _ -> WHEEL_RATIO }, side = if (low) 330.dp else 380.dp,
            top = { m, _ ->
                val title = (if (endless) "Endless  ·  ${LetterWheel.Grades[now.grade]}" else if (now.daily) "Today's wheel" else "Level ${now.level}") + (if (now.bonus.isNotEmpty()) "  ·  ${now.bonus.size} bonus" else "")
                PuzzleTop(m, title, if (LetterWheel.won(now)) "All words found!" else "${now.found.count { f -> now.slots.any { it.word == f } }} of ${now.slots.size} words", now.found.size / now.slots.size.toFloat(), { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.words, "Show me", ::follow, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(if (low) 4.dp else 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        val word = path.map { now.letters[it] }.joinToString("")
                        Box(Modifier.fillMaxWidth().height(if (low) 150.dp else if (short) 172.dp else if (wide) 290.dp else 228.dp)) {
                            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Letter wheel: ${now.letters.uppercase().toList().joinToString(" ")}. ${if (word.isNotEmpty()) "Spelling $word" else ""}" }
                                .pointerInput(session, now.letters) {
                                    awaitEachGesture {
                                        val area = Size(size.width.toFloat(), size.height.toFloat())
                                        val down = awaitFirstDown(); if (finished) return@awaitEachGesture
                                        val hitAt = { p: Offset -> wheelLetterAt(area, now.letters.length, p) }
                                        val start = hitAt(down.position) ?: run { if (wheelShuffleHit(area, down.position)) shuffle(); return@awaitEachGesture }
                                        var chain = listOf(start); path = chain; finger = down.position; store.playClip("wheel_note_1.wav", gain = .55f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        while (true) {
                                            val e = awaitPointerEvent(); val p = e.changes.firstOrNull { it.id == down.id } ?: break
                                            finger = p.position; val at = hitAt(p.position)
                                            if (at != null && at !in chain) { chain = chain + at; path = chain; store.playClip("wheel_note_${(chain.size - 1) % 8 + 1}.wav", gain = .55f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                                            else if (at != null && chain.size >= 2 && at == chain[chain.size - 2]) { chain = chain.dropLast(1); path = chain }
                                            p.consume()
                                            if (!p.pressed) break
                                        }
                                        finger = null; val w = chain.map { now.letters[it] }.joinToString(""); path = emptyList(); submit(w)
                                    }
                                }) { drawWheel(ink, now.letters, path, finger, spin.value, shake.value, deal.value, word) }
                        }
                        val list = listOf(
                            PuzzleTool(Icons.Rounded.Lightbulb, if (now.spare > 0) "Free hint" else "Hint", active = now.spare > 0, ready = !finished, left = if (now.spare > 0) now.spare else null) { askHint() },
                            PuzzleTool(Icons.Rounded.Shuffle, "Shuffle", ready = !finished) { shuffle() },
                            PuzzleTool(if (now.daily) Icons.Rounded.Flag else Icons.Rounded.CalendarToday, if (now.daily) "Levels" else "Today") { store.playTap(); store.openVaultGame(game, !now.daily) },
                        ) + (if (!now.daily) listOf(endlessTool(store, game.id, endless, true)) else emptyList())
                        if (low || short) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) { list.forEach { RoundTool(it) } }
                        else ToolGrid(Modifier.fillMaxWidth(), false, *list.map { t -> @Composable { md: Modifier -> ToolTile(md, t.icon, t.label, left = t.left, active = t.active, ready = t.ready, onClick = t.onClick) } }.toTypedArray())
                    }
                }
            }
        ) { _ ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize().onSizeChanged { boardPx = Size(it.width.toFloat(), it.height.toFloat()) }.semantics { contentDescription = wheelWords(now) }) {
                    drawWheelBoard(ink, wheelGeometry(size, now), now, wheelScene(now), landing, land.value, hint?.cell ?: -1, glow.value, deal.value)
                }
                SparkLayer(sparks, Modifier.fillMaxSize())
                Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp)) { WordNote(note) }
                Cheer(cheer)
            }
        }
        OptionsSheet(options, "Options", { options = false }) {
            if (endless) ChoiceRow("Wheel size", "Starts a new wheel", LetterWheel.Grades, prefs.number("grade", 1)) { prefs.set("grade", it); options = false; if (!finished) { finished = true; scope.launch { next() } } }
            androidx.compose.material3.Text("Every ${LetterWheel.BONUS_FOR_HINT} bonus words earn a free hint. Bonus words so far: ${if (now.bonus.isEmpty()) "none yet" else now.bonus.joinToString(", ") { it.uppercase() }}.", color = Look.InkSoft, fontSize = androidx.compose.ui.unit.TextUnit(14f, androidx.compose.ui.unit.TextUnitType.Sp), modifier = Modifier.padding(4.dp))
        }
    } }
}

private fun wheelWords(s: LetterWheelState) = "Letter Wheel crossword. " + s.slots.joinToString(". ") { sl -> "${sl.word.length} letters ${if (sl.across) "across" else "down"}: ${if (sl.word in s.found) sl.word else "not found yet"}" }

// ==================== THE CROSSWORD ====================

private const val WHEEL_RATIO = 1.05f

private class WheelGeometry(val left: Float, val top: Float, val step: Float, val area: Size)
private fun wheelGeometry(area: Size, s: LetterWheelState): WheelGeometry {
    val pad = minOf(area.width, area.height) * .08f
    val step = minOf((area.width - pad * 2) / s.cols, (area.height - pad * 2) / s.rows, minOf(area.width, area.height) * .16f)
    return WheelGeometry((area.width - step * s.cols) / 2, (area.height - step * s.rows) / 2, step, area)
}

/** A painted landscape on a rounded card, with the crossword tiles floating on top. */
private fun DrawScope.drawWheelBoard(ink: PuzzleInk, g: WheelGeometry, s: LetterWheelState, sc: WheelScene, landing: String, land: Float, hintCell: Int, glow: Float, deal: Float) {
    drawWheelScene(sc, Offset.Zero, size)
    val shown = LetterWheel.board(s); val dark = Look.dark
    val landingCells = s.slots.firstOrNull { it.word == landing }?.cells()?.map { (r, c) -> r * 100 + c } ?: emptyList()
    val cells = s.slots.flatMap { it.cells() }.map { (r, c) -> r * 100 + c }.distinct()
    for (key in cells) {
        val r = key / 100; val c = key % 100; val k = ((deal - (r + c) * .03f) / .5f).coerceIn(0f, 1f); if (k <= 0f) continue
        val o = Offset(g.left + c * g.step, g.top + r * g.step); val ctr = o + Offset(g.step / 2, g.step / 2); val t = g.step * .9f
        val idx = landingCells.indexOf(key); val pop = if (idx >= 0) ((land * 1.4f - idx * .12f)).coerceIn(0f, 1f) else 1f
        val ch = shown[key]; val showLetter = ch != null && (idx < 0 || pop > .3f)
        scale(k * (if (idx >= 0 && pop < 1f) 1f + .18f * sin(pop * PI.toFloat()) else 1f), ctr) {
            drawRoundRect(Color.Black.copy(alpha = .16f), ctr - Offset(t / 2, t / 2 - t * .06f), Size(t, t), CornerRadius(t * .2f))
            val face = if (showLetter) (if (key in s.shown && s.slots.none { it.word in s.found && key in it.cells().map { (a, b) -> a * 100 + b } }) Color(0xFFFFE7A6) else Color(0xFFFFF8EC)) else Color.White.copy(alpha = if (dark) .32f else .55f)
            drawRoundRect(face, ctr - Offset(t / 2, t / 2), Size(t, t), CornerRadius(t * .2f))
            if (!showLetter) drawRoundRect(Color.White.copy(alpha = .6f), ctr - Offset(t / 2, t / 2), Size(t, t), CornerRadius(t * .2f), style = Stroke(t * .04f))
            if (showLetter) with(ink) { word(ch!!.uppercase(), ctr + Offset(0f, t * .04f), t * .58f, Color(0xFF3A2A44), FontWeight.Black) }
            if (key == hintCell) drawRoundRect(Look.Honey.copy(alpha = .4f + .55f * glow), ctr - Offset(t / 2, t / 2), Size(t, t), CornerRadius(t * .2f), style = Stroke(t * .1f))
        }
    }
}

private fun DrawScope.drawWheelScene(sc: WheelScene, at: Offset, sz: Size) {
    val dark = Look.dark; val night = { c: Color -> if (dark) lerp(c, Color(0xFF1C1838), .55f) else c }; val r = CornerRadius(sz.minDimension * .07f)
    translate(at.x, at.y) {
        drawRoundRect(Brush.verticalGradient(listOf(night(sc.skyTop), night(sc.skyLow))), Offset.Zero, sz, r)
        val w = sz.width; val h = sz.height
        if (dark) { val rnd = Random(5); repeat(30) { drawCircle(Color.White.copy(alpha = .5f + rnd.nextFloat() * .4f), w * .004f, Offset(rnd.nextFloat() * w, rnd.nextFloat() * h * .5f)) } }
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf((if (dark) Color(0xFFF4EBC8) else sc.sun).copy(alpha = .9f), Color.Transparent), Offset(w * .72f, h * .3f), w * .2f), w * .2f, Offset(w * .72f, h * .3f))
        drawCircle(if (dark) Color(0xFFF4EBC8) else sc.sun, w * .065f, Offset(w * .72f, h * .3f))
        fun hills(base: Float, amp: Float, col: Color, ph: Float) { val p = Path(); p.moveTo(0f, h); p.lineTo(0f, h * base); var x = 0f; while (x <= w) { p.lineTo(x, h * base - amp * h * (.5f + .5f * sin(x / w * 6.3f * 1.3f + ph)) ); x += w / 40 }; p.lineTo(w, h); p.close(); drawPath(p, col) }
        hills(.58f, .12f, night(sc.far), 1f); hills(.70f, .09f, night(sc.mid), 2.6f)
        if (sc.water) { drawRect(night(lerp(sc.skyTop, sc.mid, .4f)), Offset(0f, h * .80f), Size(w, h * .2f)); for (k in 0 until 5) drawLine(Color.White.copy(alpha = .25f), Offset(w * (.1f + k * .18f), h * (.86f + k % 2 * .05f)), Offset(w * (.18f + k * .18f), h * (.86f + k % 2 * .05f)), h * .006f, StrokeCap.Round) }
        else hills(.84f, .06f, night(sc.near), 4.1f)
        drawRoundRect(Color.White.copy(alpha = if (dark) .08f else .5f), Offset(2f, 2f), Size(w - 4f, h - 4f), r, style = Stroke(sz.minDimension * .012f))
    }
}

// ==================== THE WHEEL ====================

private fun wheelLetterSpot(area: Size, n: Int, i: Int): Pair<Offset, Float> {
    val c = Offset(area.width / 2, area.height * .6f); val rad = minOf(area.width, area.height * .86f) * .34f
    val a = -PI / 2 + i * 2 * PI / n
    return Offset(c.x + (cos(a) * rad).toFloat(), c.y + (sin(a) * rad).toFloat()) to rad * (if (n >= 7) .28f else .33f)
}
private fun wheelLetterAt(area: Size, n: Int, p: Offset): Int? = (0 until n).firstOrNull { val (o, r) = wheelLetterSpot(area, n, it); (o - p).getDistance() < r * 1.05f }
private fun wheelShuffleHit(area: Size, p: Offset): Boolean { val c = Offset(area.width / 2, area.height * .6f); return (c - p).getDistance() < minOf(area.width, area.height * .86f) * .1f }

/** The wooden wheel with its letters, the trail of the swipe, and the word so far on a ribbon above. */
private fun DrawScope.drawWheel(ink: PuzzleInk, letters: String, path: List<Int>, finger: Offset?, spin: Float, shake: Float, deal: Float, word: String) {
    val n = letters.length; val c = Offset(size.width / 2, size.height * .6f); val rad = minOf(size.width, size.height * .86f) * .34f
    val dark = Look.dark
    drawCircle(Color.Black.copy(alpha = .18f), rad * 1.38f, c + Offset(0f, rad * .06f))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(if (dark) Color(0xFF7A5A40) else Color(0xFFE9C79A), if (dark) Color(0xFF4E3626) else Color(0xFFB98552)), c, rad * 1.4f), rad * 1.36f, c)
    drawCircle(Color.White.copy(alpha = .25f), rad * 1.30f, c, style = Stroke(rad * .025f))
    // The trail.
    if (path.isNotEmpty()) {
        val pts = path.map { wheelLetterSpot(size, n, it).first } + listOfNotNull(finger)
        val p = Path(); p.moveTo(pts[0].x, pts[0].y); for (q in pts.drop(1)) p.lineTo(q.x, q.y)
        drawPath(p, Look.Plum.copy(alpha = .75f), style = Stroke(rad * .1f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    for (i in 0 until n) {
        val (o0, r) = wheelLetterSpot(size, n, i); val ang = spin * PI.toFloat() * .6f
        val o = Offset(c.x + (o0.x - c.x) * cos(ang) - (o0.y - c.y) * sin(ang), c.y + (o0.x - c.x) * sin(ang) + (o0.y - c.y) * cos(ang))
        val on = i in path; val k = ((deal - i * .06f) / .4f).coerceIn(0f, 1f)
        scale(k * (if (on) 1.08f else 1f), o) {
            drawCircle(Color.Black.copy(alpha = .18f), r, o + Offset(0f, r * .1f))
            drawCircle(if (on) Look.Plum else Color(0xFFFFF8EC), r, o)
            with(ink) { word(letters[i].uppercase(), o + Offset(0f, r * .06f), r * 1.15f, if (on) Color.White else Color(0xFF3A2A44), FontWeight.Black) }
        }
    }
    // The shuffle knob in the middle.
    drawCircle(if (dark) Color(0xFF3B2A1E) else Color(0xFF8E5B39), rad * .2f, c); drawCircle(Color.White.copy(alpha = .3f), rad * .2f, c, style = Stroke(rad * .02f))
    for (k in 0..1) { val a0 = k * 180f + 20f; drawArc(Color.White.copy(alpha = .85f), a0, 120f, false, c - Offset(rad * .1f, rad * .1f), Size(rad * .2f, rad * .2f), style = Stroke(rad * .03f, cap = StrokeCap.Round)) }
    // The word so far.
    if (word.isNotEmpty()) {
        val jig = sin(shake * 30f) * shake * rad * .12f; val w = rad * (.36f * word.length + .5f); val y = size.height * .015f
        drawRoundRect(Look.Plum, Offset(c.x - w / 2 + jig, y), Size(w, rad * .42f), CornerRadius(rad * .21f))
        with(ink) { word(word.uppercase(), Offset(c.x + jig, y + rad * .22f), rad * .3f, Color.White, FontWeight.Black) }
    }
}

// ==================== COVER AND GUIDE ====================

private val WheelSampleState = LetterWheelState("tsae", listOf(com.topgames.core.games.WheelSlot("east", 0, 0, true), com.topgames.core.games.WheelSlot("eat", 0, 0, false), com.topgames.core.games.WheelSlot("sat", 0, 2, false)), 3, 4, found = listOf("east", "eat"))

internal val LetterWheelCover: DrawScope.(TextMeasurer) -> Unit = { m ->
    val ink = PuzzleInk(m); val w = size.width * .44f; val h = size.height * .86f; val at = Offset(size.width * .06f, (size.height - h) / 2)
    translate(at.x, at.y) { val area = Size(w, h); drawWheelBoard(ink, wheelGeometry(area, WheelSampleState), WheelSampleState, WheelScenes[1], "", 1f, -1, 0f, 1f) }
    translate(size.width * .52f, 0f) { val area = Size(size.width * .44f, size.height); withAreaWheel(area) { drawWheel(ink, "tsae", listOf(1, 2, 3), null, 0f, 0f, 1f, "") } }
}
private fun DrawScope.withAreaWheel(area: Size, block: DrawScope.() -> Unit) { val r = size.width - area.width; val btm = size.height - area.height; inset(0f, 0f, r, btm) { block() } }

internal val LetterWheelGuide = listOf(
    GuidePage("Swipe to spell", "Slide your finger from letter to letter on the wheel. Let go to try the word.", 4.4f) { t, m ->
        val ink = PuzzleInk(m); val area = Size(size.width, size.height)
        val n = ((t - .5f) / .5f).toInt().coerceIn(0, 3); val path = listOf(1, 2, 0).take(n)
        drawWheel(ink, "tsae", path, null, 0f, 0f, 1f, path.map { "tsae"[it] }.joinToString(""))
        if (n > 0) { val (o, _) = wheelLetterSpot(area, 4, path.last()); drawFinger(o + Offset(size.width * .02f, size.height * .03f), size.width * .1f, 1f - smooth(t, 2.4f, 2.8f), true) }
    },
    GuidePage("Fill the crossword", "Every word you find drops into its place in the little crossword above the wheel.", 3.8f) { t, m ->
        val ink = PuzzleInk(m); val s = if (t > 1.2f) WheelSampleState.copy(found = listOf("east", "eat", "sat")) else WheelSampleState
        drawWheelBoard(ink, wheelGeometry(size, s), s, WheelScenes[0], "sat", ((t - 1.2f) / .5f).coerceIn(0f, 1f), -1, 0f, 1f)
    },
    GuidePage("Bonus words", "Real words that are not in the crossword count as bonus words. Five bonus words earn a free hint.", 3.8f) { t, m ->
        val ink = PuzzleInk(m); val k = smooth(t, .8f, 1.3f); drawWheel(ink, "tsae", listOf(2, 0, 3), null, 0f, 0f, 1f, if (k < .5f) "ate" else "")
        drawRoundRect(Look.Ink, Offset(size.width * .22f, size.height * .015f), Size(size.width * .56f, size.height * .12f), CornerRadius(size.height * .06f), alpha = k)
        with(ink) { word("Bonus word: ATE", Offset(size.width / 2, size.height * .075f), size.height * .055f, Look.Cream, FontWeight.Black, k) }
    },
    GuidePage("Shuffle and hint", "Tap the middle of the wheel to mix the letters. Hint fills in one square and says which word it belongs to.", 3.8f) { t, m ->
        val ink = PuzzleInk(m); val spin = if (t in .6f..1.4f) -(1f - (t - .6f) / .8f) else 0f
        drawWheel(ink, if (t < 1f) "tsae" else "aets", emptyList(), null, spin, 0f, 1f, "")
        drawFinger(Offset(size.width / 2 + size.width * .02f, size.height * .6f + size.height * .03f), size.width * .1f, smooth(t, .1f, .4f) * (1f - smooth(t, 1.2f, 1.6f)), t in .45f..0.7f)
    }
)
