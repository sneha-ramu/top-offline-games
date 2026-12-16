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
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochDay
import com.topgames.core.games.Crate
import com.topgames.core.games.CrateState
import com.topgames.core.games.LogicHint
import com.topgames.core.games.levelSeed
import com.topgames.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

// Crate Pusher: a warm little warehouse of terracotta tiles and sandstone walls. The keeper pushes wooden crates onto glowing brass spots.

@Composable
internal fun CrateGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<CrateState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.map.size == it.w * it.h && it.cells.size == it.goals.size + 1 }
        PreparePuzzle(session, saved, {
            if (endless) Crate.new(level, Random.nextInt(1, Int.MAX_VALUE), true, crateGrade(prefs)) else if (state.dailyModeActive) Crate.new(level, currentEpochDay().toInt() * 41 + 67, grade = 1) else Crate.new(level, levelSeed(level, 67))
        }) { CrateTable(game, state, store, prefs, endless, it) }
    }
}
private fun crateGrade(prefs: PuzzlePrefs) = prefs.number("grade", 1)

@Composable
private fun CrateTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: CrateState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val ahead = remember(session) { PuzzleAhead<CrateState>(scope) }
    var now by remember(session) { mutableStateOf(first) }
    var finished by remember(session) { mutableStateOf(false) }; var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    var hint by remember(session) { mutableStateOf<LogicHint?>(null) }; var thinking by remember(session) { mutableStateOf(false) }; var stuck by remember(session) { mutableStateOf(false) }
    var options by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var boardW by remember(session) { mutableStateOf(0f) }
    // Where the keeper (0) and each crate are drawn, in squares; they follow the rules with a short glide.
    val shownX = remember(session, now.map, now.start) { List(now.cells.size) { Animatable((now.cells[it] % now.w).toFloat()) } }
    val shownY = remember(session, now.map, now.start) { List(now.cells.size) { Animatable((now.cells[it] / now.w).toFloat()) } }
    val glow = remember(session) { Animatable(0f) }; val rise = remember(session) { Animatable(0f) }; val hop = remember(session) { Animatable(0f) }; val push = remember(session) { Animatable(0f) }
    val pulse = remember(session) { Animatable(0f) }; var stepNo by remember(session) { mutableStateOf(0) }; val bump = remember(session) { Animatable(0f) }
    var walking by remember(session) { mutableStateOf<Job?>(null) }
    LaunchedEffect(session) { rise.animateTo(1f, tween(700, easing = LinearEasing)) }
    // Spots breathe a few times when a warehouse opens, and while a hint or a stuck crate is shown; otherwise nothing redraws.
    LaunchedEffect(session, now.start, hint != null || stuck) { repeat(if (hint != null || stuck) Int.MAX_VALUE else 3) { pulse.snapTo(0f); pulse.animateTo(1f, tween(1400, easing = LinearEasing)) }; pulse.snapTo(0f) }
    LaunchedEffect(hint) { if (hint != null) while (true) { glow.animateTo(1f, tween(520)); glow.animateTo(.25f, tween(520)) } else glow.snapTo(0f) }
    LaunchedEffect(now.cells, shownX) {
        for (k in now.cells.indices) {
            val x = (now.cells[k] % now.w).toFloat(); val y = (now.cells[k] / now.w).toFloat(); val far = abs(shownX[k].value - x) + abs(shownY[k].value - y) > 1.2f
            if (shownX[k].targetValue != x) launch { shownX[k].animateTo(x, if (far) spring(dampingRatio = .8f, stiffness = 380f) else tween(115, easing = LinearEasing)) }
            if (shownY[k].targetValue != y) launch { shownY[k].animateTo(y, if (far) spring(dampingRatio = .8f, stiffness = 380f) else tween(115, easing = LinearEasing)) }
        }
    }
    fun prepareNext() { if (endless) { val g = crateGrade(prefs); ahead.prepare(g) { Crate.new(1, Random.nextInt(1, Int.MAX_VALUE), true, g) } } }
    LaunchedEffect(session) { prepareNext() }
    // After each push, look in the background whether the crates can still all reach a spot.
    LaunchedEffect(now.pushes, now.cells.drop(1)) {
        stuck = false; if (finished || Crate.solved(now)) return@LaunchedEffect
        val s = now; delay(250); val dead = Crate.plainlyStuck(s) || withContext(Dispatchers.Default) { Crate.solve(s, 250_000).let { it.pushes == null && !it.gaveUp } }
        if (dead && s == now) { stuck = true; store.playClip("sugar_no.wav", gain = .3f) }
    }

    suspend fun next(done: Int, points: Int) {
        val g = crateGrade(prefs); val f = ahead.take(g) { Crate.new(1, Random.nextInt(1, Int.MAX_VALUE), true, g) }
        rise.animateTo(0f, tween(260)); now = f.copy(done = done, points = points); hop.snapTo(0f); hint = null; stuck = false; finished = false
        store.playClip("board_slide.wav", gain = .5f); prepareNext(); rise.animateTo(1f, tween(700, easing = LinearEasing))
    }
    fun mid(i: Int): Offset { val g = CrateGeo(boardW, now.w, now.h); return g.centre(i) }
    fun finish() {
        if (finished) return
        finished = true; hint = null; stuck = false
        scope.launch {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress); delay(150)
            launch { for (k in 0..5) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 12, 16, 19)[k], .7f); delay(150) } }
            launch { for (c in now.cells.drop(1)) { sparks.burst(mid(c), CrateSparks.random(), CrateGeo(boardW, now.w, now.h).u, 9, .9f); delay(120) } }
            hop.animateTo(1f, tween(1100, easing = LinearEasing))
            val stars = Crate.stars(now)
            if (endless) { val points = now.points + Crate.score(now); store.updateVaultBestScore(game, points); cheer = if (stars == 3) "Spot on, in par!" else listOf("All stacked!", "Tidy!", "Well done!").random(); delay(1200); cheer = null; next(now.done + 1, points) }
            else { delay(200); kept = false; store.recordVaultWin(game, Crate.score(now), if (stars == 3) "In par!" else "Level ${now.level} done!", stars) }
        }
    }
    LaunchedEffect(session) { if (Crate.solved(now)) { delay(600); finish() } }

    /** One step towards [d]; true when the keeper moved. */
    fun stepTo(d: Int): Boolean {
        if (finished) return false
        val before = now; val after = Crate.walk(now, d); now = after
        if (after.cells[0] == before.cells[0]) { if (after.facing != before.facing || true) { scope.launch { bump.snapTo(1f); bump.animateTo(0f, tween(260)) }; store.playClip("wood_capture_thock.wav", -4, .2f) }; return false }
        hint = null; stepNo++
        if (after.pushes > before.pushes) {
            scope.launch { push.snapTo(1f); push.animateTo(0f, tween(420)) }
            val k = (1 until after.cells.size).first { after.cells[it] != before.cells[it] }; val onSpot = after.cells[k] in after.goals
            store.playClip("board_slide.wav", if (onSpot) 2 else 0, .5f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            if (onSpot) { store.playClip("glass_clink_chime.wav", 5 + Crate.onSpots(after) * 2, .5f); sparks.burst(mid(after.cells[k]), CrateSparks[0], CrateGeo(boardW, now.w, now.h).u * .8f, 6, .6f) }
            if (Crate.solved(after)) finish()
        } else if (stepNo % 2 == 0) store.playClip("go_stone_slate.wav", 0, .10f)
        return true
    }
    fun stopWalking() { walking?.cancel(); walking = null }
    fun walkTo(i: Int) {
        stopWalking(); if (finished) return
        val path = Crate.path(now, i)
        if (path == null) { val k = Crate.crateAt(now, i); val p = now.cells[0]; if (k > 0) { val d = (0..3).firstOrNull { Crate.next(now, p, it) == i }; if (d != null) stepTo(d) else { scope.launch { bump.snapTo(1f); bump.animateTo(0f, tween(260)) } } }; return }
        walking = scope.launch { var at = now.cells[0]; for (c in path) { if (!stepTo(Crate.dirTo(now, at, c))) break; at = c; delay(105) }; walking = null }
    }
    fun change(to: CrateState) { stopWalking(); if (finished || to == now) return; now = to; hint = null; store.playClip("sand_brush_soft.wav", gain = .45f); if (Crate.solved(now)) finish() }
    fun askHint() {
        if (finished || thinking) return
        stopWalking(); thinking = true
        scope.launch {
            val at = now; val h = withContext(Dispatchers.Default) { Crate.hint(at) }; thinking = false
            if (now != at) return@launch
            if (h != null && !finished) { hint = h; if (!h.wrong) now = now.copy(hints = now.hints + 1); store.playClip("marimba_win_note.wav", -5, .5f) }
            else if (h == null && !finished) store.showToast("This one needs a moment of thought. Try a push and ask again.")
        }
    }
    fun follow() {
        val h = hint ?: return; hint = null
        if (h.wrong) { change(Crate.undo(now)); return }
        stopWalking(); val spot = h.because.first(); val run = h.strike[0] ?: 1; val path = Crate.path(now, spot) ?: (if (now.cells[0] == spot) emptyList() else null) ?: return
        walking = scope.launch { var at = now.cells[0]; for (c in path) { if (!stepTo(Crate.dirTo(now, at, c))) break; at = c; delay(95) }; repeat(run) { delay(140); stepTo(h.put) }; walking = null }
    }

    PuzzleRoom({ k, e ->
        val go = arrowOf(k); val cmd = e.isCtrlPressed || e.isMetaPressed
        when {
            options -> false
            go != null -> { stopWalking(); stepTo(when (go) { 0 to -1 -> 0; 1 to 0 -> 1; 0 to 1 -> 2; else -> 3 }); true }
            k == Key.Z && cmd && e.isShiftPressed || k == Key.Y && cmd -> { change(Crate.redo(now)); true }
            k == Key.Z && cmd || k == Key.U || k == Key.Backspace -> { change(Crate.undo(now)); true }
            k == Key.R -> { change(Crate.restart(now)); true }
            k == Key.H -> { askHint(); true }
            k == Key.Escape && hint != null -> { hint = null; true }
            else -> false
        }
    }) { low ->
        val total = now.goals.size; val on = Crate.onSpots(now)
        GameTable(
            ratio = { _ -> (now.w + CrateGeo.RIM * 2) / (now.h + CrateGeo.RIM * 2) }, side = if (low) 290.dp else 300.dp,
            top = { m, _ ->
                PuzzleTop(m, (if (endless) "Endless" + (if (now.done > 0) "  ·  ${now.done} done" else "") + "  ·  ${Crate.Grades[now.grade]}" else if (state.dailyModeActive) "Today's warehouse" else "Level ${now.level}  ·  ${Crate.Grades[now.grade]}"),
                    if (finished) "All on their spots!" else "$on of $total crates on spots", on / total.toFloat(), { options = true; store.playTap() })
            },
            tools = { m, wide ->
                val shownHint = hint ?: if (stuck) LogicHint("A crate is stuck where it can never reach a spot. Undo to take the push back.", emptySet(), wrong = true) else null
                HintOver(shownHint?.words, if (shownHint?.wrong == true) "Undo" else "Show me", { if (hint == null && stuck) { stuck = false; change(Crate.undo(now)) } else follow() }, { hint = null; stuck = false }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        CrateStrip(now.pushes, now.par, now.steps, if (low) 46.dp else 54.dp)
                        PuzzleTools(Modifier.fillMaxWidth(), wide, low, if (now.log.canUndo && !finished) ({ change(Crate.undo(now)) }) else null, if (now.log.canRedo && !finished) ({ change(Crate.redo(now)) }) else null, buildList {
                            add(PuzzleTool(Icons.Rounded.RestartAlt, "Restart", ready = !finished && now.cells != now.start) { change(Crate.restart(now)) })
                            add(PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !finished && !thinking) { askHint() }); if (!state.dailyModeActive) add(endlessTool(store, game.id, endless, !finished))
                        })
                    }
                }
            }
        ) { _ ->
            val walkNow by rememberUpdatedState(::walkTo); val stepNow by rememberUpdatedState(::stepTo); val stopNow by rememberUpdatedState(::stopWalking); val nowState by rememberUpdatedState(now)
            val view = CrateView(now, shownX, shownY, hint, stuck, { glow.value }, { rise.value }, { hop.value }, { push.value }, { pulse.value }, stepNo, { bump.value })
            CrateBoard(view, Modifier.fillMaxSize().onSizeChanged { boardW = it.width.toFloat() }.semantics { contentDescription = crateSay(now) }
                .pointerInput(session, now.map, now.start) {
                    awaitEachGesture {
                        val down = awaitFirstDown(); down.consume(); val s = nowState; val g = CrateGeo(size.width.toFloat(), s.w, s.h)
                        var from = down.position; var swiped = false
                        while (true) {
                            val e = awaitPointerEvent(); val c = e.changes.firstOrNull() ?: break; if (!c.pressed) break; c.consume()
                            val dd = c.position - from; val far = maxOf(abs(dd.x), abs(dd.y))
                            if (far > g.u * (if (swiped) .9f else .45f)) {
                                if (!swiped) stopNow(); swiped = true
                                val d = if (abs(dd.x) > abs(dd.y)) (if (dd.x > 0) 1 else 3) else (if (dd.y > 0) 2 else 0)
                                stepNow(d); from = c.position
                            }
                        }
                        if (!swiped) g.cellAt(down.position)?.let { walkNow(it) }
                    }
                })
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
        }
        OptionsSheet(options, "Options", { options = false }) {
            if (endless) ChoiceRow("How hard?", "Starts a new warehouse", Crate.Grades, crateGrade(prefs)) { prefs.set("grade", it); options = false; if (!finished) scope.launch { finished = true; next(now.done, now.points) } }
            else Text("Tap a square to walk there, or swipe to take steps. Walk into a crate to push it. Crates can't be pulled.", color = Look.InkSoft)
        }
    }
}

private fun crateSay(s: CrateState): String = "Crate Pusher warehouse, ${Crate.onSpots(s)} of ${s.goals.size} crates on spots. Pushes ${s.pushes}, par ${s.par}."

/** Pushes against par, with the stars they keep, and the steps walked. */
@Composable
private fun CrateStrip(pushes: Int, par: Int, steps: Int, height: Dp) {
    val ink = rememberPuzzleInk(); val two = par + maxOf(3, par / 3); val stars = when { pushes <= par -> 3; pushes <= two -> 2; else -> 1 }
    Surface(Modifier.fillMaxWidth().height(height).semantics { contentDescription = "$pushes pushes, par $par, $steps steps. $stars stars if you finish now." }, shape = RoundedCornerShape(22.dp), color = Look.Cream, shadowElevation = 6.dp) {
        Canvas(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
            val y = size.height / 2; val r = size.height * .2f
            crateBox(Offset(r * 1.2f, y), r * 2.3f, false, 0f)
            with(ink) {
                word("$pushes", Offset(r * 3.6f, y), size.height * .38f, Look.Ink, FontWeight.Black)
                val x = r * 3.6f + size.height * 1.75f
                word("pushes · par $par", Offset(x, y - size.height * .13f), size.height * .22f, Look.InkSoft, FontWeight.Bold)
                word("$steps steps", Offset(x, y + size.height * .17f), size.height * .19f, Look.InkSoft.copy(alpha = .8f), FontWeight.Bold)
            }
            for (i in 0..2) crateStar(Offset(size.width - r * (1.1f + 2.3f * (2 - i)), y), r, i < stars)
        }
    }
}
private fun DrawScope.crateStar(c: Offset, r: Float, on: Boolean) {
    val p = Path(); for (i in 0 until 10) { val a = -PI / 2 + i * PI / 5; val q = if (i % 2 == 0) r else r * .46f; val x = c.x + (q * kotlin.math.cos(a)).toFloat(); val y = c.y + (q * kotlin.math.sin(a)).toFloat(); if (i == 0) p.moveTo(x, y) else p.lineTo(x, y) }; p.close()
    if (on) { drawPath(p, Color(0xFFB9781F)); translate(0f, -r * .08f) { drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFFE58A), Color(0xFFFFB531)), c.y - r, c.y + r)) } } else drawPath(p, Look.InkSoft.copy(alpha = .28f))
}

// ==================== THE WAREHOUSE ====================

/** A warehouse of [w] by [h] squares drawn [width] wide, with a rim of [RIM] squares around it. */
private class CrateGeo(width: Float, val w: Int, val h: Int) {
    val u = width / (w + 2 * RIM); val o = Offset(u * RIM, u * RIM)
    fun centre(i: Int) = o + Offset((i % w + .5f) * u, (i / w + .5f) * u)
    fun at(x: Float, y: Float) = o + Offset((x + .5f) * u, (y + .5f) * u)
    fun cellAt(p: Offset): Int? { val x = kotlin.math.floor((p.x - o.x) / u).toInt(); val y = kotlin.math.floor((p.y - o.y) / u).toInt(); return if (x in 0 until w && y in 0 until h) y * w + x else null }
    companion object { const val RIM = .3f }
}

private val CrateSparks = listOf(Color(0xFFFFD27A), Color(0xFFFFA65A), Color(0xFFFFF1C9), Color(0xFF9EE6B8))

private object CrateTone {
    val tile get() = if (Look.dark) Color(0xFF6B4B4E) else Color(0xFFEFCFA6)
    val tile2 get() = if (Look.dark) Color(0xFF634448) else Color(0xFFE8C496)
    val grout get() = if (Look.dark) Color(0xFF4A3237) else Color(0xFFCFA57A)
    val wallTop get() = if (Look.dark) Color(0xFF8A6450) else Color(0xFFD9A06A)
    val wallFace get() = if (Look.dark) Color(0xFF55372B) else Color(0xFF9E6038)
    val wallLine get() = if (Look.dark) Color(0xFF6E4A3A) else Color(0xFFB97B4B)
    val slab get() = if (Look.dark) Color(0xFF2E1F26) else Color(0xFF5C3B2C)
    val brass = listOf(Color(0xFFFFE6A0), Color(0xFFE2B457), Color(0xFF9C6F22))
    val wood = listOf(Color(0xFFE7B877), Color(0xFFC98B4C), Color(0xFF8C5528))
    val woodLit = listOf(Color(0xFFFFD98E), Color(0xFFE9A85A), Color(0xFFA2652B))
}

/** Floor tiles, sandstone walls with a lit top and a shaded face, and the brass spots. Drawn once and kept. */
private fun DrawScope.crateRoom(s: CrateState) {
    val g = CrateGeo(size.width, s.w, s.h); val u = g.u
    val rows = (0 until s.h); val cols = (0 until s.w)
    // The slab under the room, only as big as the room itself.
    for (i in s.map.indices) if (s.map[i] != 0) { val p = g.o + Offset(i % s.w * u, i / s.w * u); drawRoundRect(Color.Black.copy(alpha = .22f), p + Offset(u * .06f, u * .14f), Size(u, u), CornerRadius(u * .2f)) }
    for (i in s.map.indices) if (s.map[i] != 0) { val p = g.o + Offset(i % s.w * u - u * .12f, i / s.w * u - u * .12f); drawRoundRect(CrateTone.slab, p, Size(u * 1.24f, u * 1.24f), CornerRadius(u * .3f)) }
    for (y in rows) for (x in cols) {
        val i = y * s.w + x; if (s.map[i] != Crate.FLOOR) continue
        val p = g.o + Offset(x * u, y * u); val rnd = Random(i * 7 + 3)
        drawRect(CrateTone.grout, p, Size(u, u))
        drawRoundRect(if ((x + y) % 2 == 0) CrateTone.tile else CrateTone.tile2, p + Offset(u * .04f, u * .04f), Size(u * .92f, u * .92f), CornerRadius(u * .08f))
        drawRoundRect(Color.White.copy(alpha = if (Look.dark) .04f else .18f), p + Offset(u * .07f, u * .06f), Size(u * .86f, u * .3f), CornerRadius(u * .06f))
        repeat(2) { drawCircle(CrateTone.grout.copy(alpha = .35f), u * (.015f + rnd.nextFloat() * .02f), p + Offset(u * (.2f + rnd.nextFloat() * .6f), u * (.2f + rnd.nextFloat() * .6f))) }
    }
    // Shade the floor along walls above and to the left, as if light comes from the upper left.
    for (y in rows) for (x in cols) {
        val i = y * s.w + x; if (s.map[i] != Crate.FLOOR) continue; val p = g.o + Offset(x * u, y * u)
        if (y > 0 && s.map[i - s.w] == Crate.WALL) drawRect(Brush.verticalGradient(listOf(Color(0x55301810), Color.Transparent), p.y, p.y + u * .35f), p, Size(u, u * .35f))
        if (x > 0 && s.map[i - 1] == Crate.WALL) drawRect(Brush.horizontalGradient(listOf(Color(0x40301810), Color.Transparent), p.x, p.x + u * .25f), p, Size(u * .25f, u))
    }
    for (c in s.goals) crateSpot(g.centre(c), u)
    for (y in rows) for (x in cols) {
        val i = y * s.w + x; if (s.map[i] != Crate.WALL) continue
        val p = g.o + Offset(x * u, y * u); val open = y + 1 < s.h && s.map[i + s.w] == Crate.FLOOR; val face = if (open) u * .26f else u * .08f; val r = CornerRadius(u * .12f)
        drawRoundRect(CrateTone.wallFace, p + Offset(u * .01f, u * .01f), Size(u * .98f, u * .98f), r)
        drawRoundRect(Brush.verticalGradient(listOf(lerp(CrateTone.wallTop, Color.White, .12f), CrateTone.wallTop), p.y, p.y + u - face), p + Offset(u * .01f, u * .01f), Size(u * .98f, u * .98f - face), r)
        // Stones on the top.
        val rnd = Random(i * 13 + 1); val mid = u * (.35f + rnd.nextFloat() * .3f)
        drawLine(CrateTone.wallLine, p + Offset(u * .08f, (u - face) * .5f), p + Offset(u * .92f, (u - face) * .5f), u * .03f)
        drawLine(CrateTone.wallLine, p + Offset(mid, u * .08f), p + Offset(mid, (u - face) * .5f), u * .03f); drawLine(CrateTone.wallLine, p + Offset(u - mid * .8f, (u - face) * .5f), p + Offset(u - mid * .8f, u - face - u * .06f), u * .03f)
        drawRoundRect(Color.White.copy(alpha = if (Look.dark) .10f else .25f), p + Offset(u * .05f, u * .04f), Size(u * .9f, u * .07f), CornerRadius(u * .04f))
        if (open) for (k in 1..2) drawLine(Color.Black.copy(alpha = .12f), p + Offset(u * (.1f + .4f * (k - 1)), u - face * .5f), p + Offset(u * (.45f + .4f * (k - 1)), u - face * .5f), u * .02f)
    }
}
private fun DrawScope.crateSpot(c: Offset, u: Float) {
    drawCircle(Color.Black.copy(alpha = .18f), u * .30f, c + Offset(0f, u * .02f))
    drawCircle(Brush.linearGradient(listOf(CrateTone.brass[0], CrateTone.brass[1], CrateTone.brass[2]), c - Offset(u * .3f, u * .3f), c + Offset(u * .3f, u * .3f)), u * .28f, c)
    drawCircle(lerp(CrateTone.brass[2], Color(0xFF5A3A12), .3f), u * .2f, c); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF0B8), Color(0xFFFFB84A)), c - Offset(u * .05f, u * .05f), u * .2f), u * .16f, c)
    drawCircle(Color.White.copy(alpha = .6f), u * .045f, c - Offset(u * .07f, u * .07f))
}

/** A wooden crate of side [s] around [c]: frame, planks, a brace and nails. [lit] warms it when it sits on a spot. */
private fun DrawScope.crateBox(c: Offset, s: Float, lit: Boolean, lift: Float, alpha: Float = 1f) {
    val t = if (lit) CrateTone.woodLit else CrateTone.wood; val o = c - Offset(s / 2, s / 2 + lift); val r = CornerRadius(s * .1f); val face = s * .14f
    drawRoundRect(Color.Black.copy(alpha = .26f * alpha), o + Offset(s * .05f, s * .12f + lift), Size(s, s), r)
    drawRoundRect(t[2], o, Size(s, s), r, alpha = alpha)
    val top = Size(s, s - face)
    drawRoundRect(Brush.linearGradient(listOf(t[0], t[1]), o, o + Offset(s, s)), o, top, r, alpha = alpha)
    val b = s * .15f
    for (k in 1..2) drawLine(t[2].copy(alpha = .45f * alpha), o + Offset(b, b + (top.height - 2 * b) * k / 3f), o + Offset(s - b, b + (top.height - 2 * b) * k / 3f), s * .025f)
    drawLine(t[2].copy(alpha = .7f * alpha), o + Offset(b, b), o + Offset(s - b, top.height - b), s * .08f, StrokeCap.Round)
    drawLine(lerp(t[0], Color.White, .2f).copy(alpha = .7f * alpha), o + Offset(b, b) - Offset(0f, s * .025f), o + Offset(s - b, top.height - b) - Offset(0f, s * .025f), s * .03f, StrokeCap.Round)
    drawRoundRect(t[2].copy(alpha = .8f * alpha), o + Offset(b * .45f, b * .45f), Size(s - b * .9f, top.height - b * .9f), CornerRadius(s * .07f), style = Stroke(s * .05f))
    drawRoundRect(Color.White.copy(alpha = .35f * alpha), o + Offset(s * .03f, s * .03f), Size(s - s * .06f, top.height - s * .06f), r, style = Stroke(s * .03f))
    for ((nx, ny) in listOf(.13f to .13f, .87f to .13f, .13f to .85f, .87f to .85f)) drawCircle(Color(0xFF5B3A22).copy(alpha = .8f * alpha), s * .028f, o + Offset(s * nx, top.height * ny))
}

/** The keeper: round, friendly, cap and boots. He looks where he goes; [push] leans him in with his hands out. */
private fun DrawScope.crateKeeper(c: Offset, u: Float, facing: Int, step: Int, push: Float, bob: Float) {
    val dir = when (facing) { 0 -> Offset(0f, -1f); 1 -> Offset(1f, 0f); 2 -> Offset(0f, 1f); else -> Offset(-1f, 0f) }
    val lean = dir * (u * .06f * push); val body = c + lean + Offset(0f, u * .08f - bob * u * .02f)
    drawOval(Color.Black.copy(alpha = .25f), Offset(c.x - u * .3f, c.y + u * .22f), Size(u * .6f, u * .18f))
    // Boots, one forward then the other.
    val side = Offset(-dir.y, dir.x); val swing = if (step % 2 == 0) 1f else -1f
    for (k in listOf(-1f, 1f)) { val f = c + Offset(0f, u * .26f) + side * (k * u * .13f) + dir * (k * swing * u * .05f); drawOval(Color(0xFF4A2E22), Offset(f.x - u * .08f, f.y - u * .05f), Size(u * .16f, u * .11f)) }
    // Body: blue overalls with a strap.
    drawCircle(Brush.linearGradient(listOf(Color(0xFF5FA3D9), Color(0xFF2E6FA8)), body - Offset(u * .25f, u * .25f), body + Offset(u * .25f, u * .25f)), u * .25f, body)
    drawRoundRect(Color(0xFFFFE08A), body + Offset(-u * .12f, -u * .1f), Size(u * .24f, u * .06f), CornerRadius(u * .03f))
    // Hands: at the sides, or out in front when pushing.
    for (k in listOf(-1f, 1f)) {
        val rest = body + side * (k * u * .25f) + Offset(0f, u * .04f); val out = body + dir * (u * .3f) + side * (k * u * .13f)
        val h = rest + (out - rest) * push; drawCircle(Color(0xFFF2B98E), u * .075f, h); drawCircle(Color(0xFFD9946A), u * .075f, h, style = Stroke(u * .015f))
    }
    // Head with a cap; the brim points where he looks.
    val head = body + Offset(0f, -u * .27f) + dir * (u * .03f)
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFD9B8), Color(0xFFEDAF84)), head - Offset(u * .06f, u * .08f), u * .26f), u * .2f, head)
    drawArc(Color(0xFFE8613C), 180f, 180f, true, head - Offset(u * .21f, u * .23f), Size(u * .42f, u * .38f))
    drawCircle(Color(0xFFFFB347), u * .035f, head - Offset(0f, u * .17f))
    if (facing != 0) {
        val brim = head + Offset(dir.x * u * .14f, -u * .05f); drawOval(Color(0xFFC94A2A), Offset(brim.x - u * .13f, brim.y - u * .04f), Size(u * .26f, u * .08f))
        val look = Offset(dir.x * u * .06f, if (facing == 2) u * .02f else 0f)
        for (k in listOf(-1f, 1f)) { if (facing == 1 && k < 0 || facing == 3 && k > 0) continue; val e = head + Offset(k * u * .075f, u * .03f) + look; drawCircle(Color(0xFF3A2130), u * .035f, e); drawCircle(Color.White, u * .012f, e - Offset(u * .01f, u * .012f)) }
        drawArc(Color(0xFF9A4A3A), 20f, 140f, false, head + Offset(-u * .06f + look.x, u * .06f), Size(u * .12f, u * .07f), style = Stroke(u * .022f, cap = StrokeCap.Round))
        drawCircle(Color(0xFFFF8A80).copy(alpha = .35f), u * .035f, head + Offset(-u * .12f + look.x, u * .08f)); drawCircle(Color(0xFFFF8A80).copy(alpha = .35f), u * .035f, head + Offset(u * .12f + look.x, u * .08f))
    } else drawOval(Color(0xFFC94A2A), Offset(head.x - u * .13f, head.y + u * .1f), Size(u * .26f, u * .07f))
}

private class CrateView(
    val s: CrateState, val x: List<Animatable<Float, *>>, val y: List<Animatable<Float, *>>, val hint: LogicHint?, val stuck: Boolean, val glow: () -> Float,
    val rise: () -> Float, val hop: () -> Float, val push: () -> Float, val pulse: () -> Float, val step: Int, val bump: () -> Float
)

@Composable
private fun CrateBoard(v: CrateView, modifier: Modifier) {
    val s = v.s; val dark = Look.dark
    key(dark, s.map, s.goals) { Canvas(Modifier.fillMaxSize().drawWithCache { onDrawBehind { crateRoom(s) } }) { } }
    Canvas(modifier) {
        val g = CrateGeo(size.width, s.w, s.h); val u = g.u; val rise = v.rise(); val hop = v.hop(); val h = v.hint
        // Spots breathe softly until a crate sits on them.
        if (v.pulse() > 0f) for (c in s.goals) if (Crate.crateAt(s, c) < 0) drawCircle(Color(0xFFFFC85A).copy(alpha = .35f * (1f - v.pulse())), u * (.3f + .25f * v.pulse()), g.centre(c), style = Stroke(u * .05f))
        if (h != null && !h.wrong) {
            val c = h.at.first(); val run = h.strike[0] ?: 1; val d = h.put; val dv = when (d) { 0 -> Offset(0f, -1f); 1 -> Offset(1f, 0f); 2 -> Offset(0f, 1f); else -> Offset(-1f, 0f) }
            val a = g.centre(c); val z = a + dv * (run * u)
            drawCircle(Color(0xFFFFE08A).copy(alpha = .5f * v.glow()), u * .62f, a)
            drawRoundRect(Color.White.copy(alpha = .25f + .3f * v.glow()), z - Offset(u * .4f, u * .4f), Size(u * .8f, u * .8f), CornerRadius(u * .1f), style = Stroke(u * .05f, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(u * .14f, u * .09f))))
            val tip = a + (z - a) * (.3f + .7f * v.glow()); drawLine(Color.White, a + dv * (u * .45f), tip, u * .09f, StrokeCap.Round)
            val k = g.centre(h.because.first()); for (q in listOf(-1f, 1f)) drawOval(Color.White.copy(alpha = .55f * v.glow()), Offset(k.x - u * .07f + q * u * .1f, k.y - u * .12f + q * u * .06f), Size(u * .14f, u * .22f))
        }
        if (v.stuck || h?.wrong == true) for (c in s.cells.drop(1)) if (c !in s.goals) drawCircle(Color(0xFFE8455A).copy(alpha = .3f + .25f * sin(v.pulse() * 2 * PI.toFloat()).let { it * it }), u * .58f, g.centre(c))
        // Things nearer the bottom are drawn last, so they stand in front.
        val order = s.cells.indices.sortedBy { v.y[it].value + if (it == 0) .01f else 0f }
        for (k in order) {
            val x = v.x[k].value; val y = v.y[k].value; val enter = smooth(rise, .05f * k, .5f + .05f * k); if (enter <= 0f) continue
            val jump = if (hop > 0f) sin(smooth(hop, k * .06f, .4f + k * .06f) * PI.toFloat()) * u * .2f else 0f
            val p = g.at(x, y) + Offset(0f, (1f - enter) * -u * .6f - jump)
            if (k == 0) { val shake = v.bump() * sin(v.bump() * 20f) * u * .04f; crateKeeper(p + Offset(shake, 0f), u, s.facing, v.step, v.push(), abs(sin(v.step * 1.7f))) }
            else {
                val lit = s.cells[k] in s.goals && abs(x - s.cells[k] % s.w) < .05f && abs(y - s.cells[k] / s.w) < .05f
                if (lit) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFD27A).copy(alpha = .55f), Color.Transparent), p, u * .75f), u * .75f, p)
                crateBox(p, u * .82f, lit, 0f, enter)
                if (lit) drawTick(p + Offset(u * .22f, -u * .24f), u * .08f, Color(0xFF1B8A52))
            }
        }
    }
}

// ==================== COVER AND GUIDE ====================

/** A tiny warehouse from rows of text: # wall, . floor, o spot, c crate, * crate on a spot, k keeper. */
private class CrateMini(private val rows: List<String>) {
    val w = rows.maxOf { it.length }; val h = rows.size
    private fun at(ch: Char) = rows.flatMapIndexed { y, r -> r.mapIndexedNotNull { x, c -> if (c == ch) y * w + x else null } }
    val map = List(w * h) { i -> val c = rows[i / w].getOrElse(i % w) { ' ' }; when (c) { '#' -> Crate.WALL; ' ' -> 0; else -> Crate.FLOOR } }
    val goals = at('o') + at('*'); val crates = at('c') + at('*'); val keeper = at('k').first()
    fun state() = CrateState(1, 0, false, w, h, map, goals.sorted(), listOf(keeper) + crates, 1)
}
private val CrateGuideRoom = CrateMini(listOf("#######", "#.....#", "#.kc.o#", "#.....#", "#######"))

/** Draws [m] inside a box of [box] at [o], with the keeper and crates at the given places (squares, may be between). */
private fun DrawScope.crateMiniDraw(m: CrateMini, box: Size, o: Offset, keeper: Offset, facing: Int, crates: List<Offset>, push: Float = 0f, step: Int = 0, lit: Set<Int> = emptySet()) = translate(o.x, o.y) {
    val g = CrateGeo(box.width, m.w, m.h); val old = drawContext.size; drawContext.size = box; crateRoom(m.state()); drawContext.size = old
    for ((k, c) in crates.withIndex()) crateBox(g.at(c.x, c.y), g.u * .82f, k in lit, 0f)
    crateKeeper(g.at(keeper.x, keeper.y), g.u, facing, step, push, 0f)
}
private fun DrawScope.crateBox(m: CrateMini): Pair<Size, Offset> { val k = minOf(size.width * .8f / (m.w + .6f), size.height * .66f / (m.h + .6f)); val s = Size(k * (m.w + .6f), k * (m.h + .6f)); return s to Offset((size.width - s.width) / 2, size.height * .06f + (size.height * .66f - s.height) / 2) }
private fun DrawScope.crateCaption(ink: PuzzleInk, text: String) { val c = Offset(size.width / 2, size.height * .88f); drawRoundRect(Look.Cream, c - Offset(size.width * .32f, size.height * .06f), Size(size.width * .64f, size.height * .12f), CornerRadius(size.height * .06f)); with(ink) { word(text, c, size.height * .055f, Look.Ink, FontWeight.Black) } }

internal val CrateCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val m = CrateMini(listOf("######", "#o..k#", "#.c*.#", "#..c.#", "#o...#", "######"))
    val k = minOf(size.width, size.height) * .84f / (m.w + .6f); val box = Size(k * (m.w + .6f), k * (m.h + .6f))
    crateMiniDraw(m, box, Offset((size.width - box.width) / 2, (size.height - box.height) / 2), Offset(4f, 1f), 2, listOf(Offset(2f, 2f), Offset(3f, 2f), Offset(3f, 3f)), lit = setOf(1))
}

internal val CrateGuide = listOf(
    GuidePage("Push crates onto spots", "Walk into a crate to push it. Put every crate on a glowing spot.", 4f) { t, ink ->
        val m = CrateGuideRoom; val (box, o) = crateBox(m); val k = smooth(t, .5f, 2.6f) * 2f; val pushing = t in .5f..2.6f
        crateMiniDraw(m, box, o, Offset(2f + k, 2f), 1, listOf(Offset(3f + k, 2f)), if (pushing) 1f else 0f, (k * 3).toInt(), if (k >= 1.99f) setOf(0) else emptySet())
        crateCaption(PuzzleInk(ink), if (k >= 1.99f) "on the spot!" else "push")
    },
    GuidePage("Tap to walk", "Tap a square and the keeper walks there. Swipe to take single steps.", 3.6f) { t, ink ->
        val m = CrateMini(listOf("#######", "#k....#", "#..c..#", "#....o#", "#######")); val (box, o) = crateBox(m); val k = smooth(t, .6f, 2.4f)
        val path = listOf(Offset(1f, 1f), Offset(1f, 2f), Offset(1f, 3f), Offset(2f, 3f), Offset(3f, 3f)); val f = k * (path.size - 1); val i = f.toInt().coerceAtMost(path.size - 2); val p = path[i] + (path[i + 1] - path[i]) * (f - i)
        crateMiniDraw(m, box, o, p, if (f < 2f) 2 else 1, listOf(Offset(3f, 2f)), step = (f * 2).toInt())
        val g = CrateGeo(box.width, m.w, m.h); if (t < 1f) drawFinger(o + g.at(3f, 3f) + Offset(g.u * .1f, g.u * .2f), g.u * 1.1f, 1f, t > .3f)
        crateCaption(PuzzleInk(ink), "tap to walk")
    },
    GuidePage("Crates can't be pulled", "A crate in a corner is stuck for good. Undo takes back any push.", 4f) { t, ink ->
        val m = CrateMini(listOf("######", "#....#", "#.k.o#", "#....#", "######")); val (box, o) = crateBox(m); val k = smooth(t, .4f, 1.3f); val back = smooth(t, 2.2f, 3f)
        val cx = 3f + k * 1f - back; val crate = Offset(cx, 1f + (1f - k) * 0f)
        crateMiniDraw(m, box, o, Offset(cx - 1f, 1f), 1, listOf(Offset(cx, 1f)), if (k in .01f..0.99f) 1f else 0f)
        val g = CrateGeo(box.width, m.w, m.h); if (k > .95f && back < .05f) drawCircle(Color(0xFFE8455A).copy(alpha = .45f), g.u * .55f, o + g.at(crate.x, crate.y))
        crateCaption(PuzzleInk(ink), if (back > .1f) "undo" else if (k > .95f) "stuck in the corner" else "careful")
    },
    GuidePage("Fewest pushes", "Finish within the par for three stars. A hint shows the next push.", 3.6f) { t, ink ->
        val m = CrateMini(listOf("#######", "#..o..#", "#.c.c.#", "#.k.o.#", "#######")); val (box, o) = crateBox(m)
        crateMiniDraw(m, box, o, Offset(2f, 3f), 0, listOf(Offset(2f, 2f), Offset(4f, 2f)))
        val c = Offset(size.width / 2, size.height * .88f); drawRoundRect(Look.Cream, c - Offset(size.width * .22f, size.height * .06f), Size(size.width * .44f, size.height * .12f), CornerRadius(size.height * .06f))
        val lit = (smooth(t, .4f, 2.2f) * 3.4f).toInt(); for (i in 0..2) crateStar(Offset(size.width * (.38f + .12f * i), size.height * .88f), size.height * .05f, i < lit)
    }
)
