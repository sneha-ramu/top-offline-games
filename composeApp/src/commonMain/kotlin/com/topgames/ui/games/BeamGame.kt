package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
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
import com.topgames.core.games.Beam
import com.topgames.core.games.BeamLight
import com.topgames.core.games.BeamState
import com.topgames.core.games.LogicHint
import com.topgames.core.games.levelSeed
import com.topgames.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// Light Beam: brass lamps on a dark lab table. Turn silver mirrors and glass splitters so the light runs through every crystal in its own colour.

@Composable
internal fun BeamGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<BeamState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.cells.size == it.w * it.h && it.pieces.size == it.cells.size }
        PreparePuzzle(session, saved, {
            if (endless) Beam.new(level, Random.nextInt(1, Int.MAX_VALUE), true, beamGrade(prefs)) else if (state.dailyModeActive) Beam.new(level, currentEpochDay().toInt() * 43 + 89, grade = 2) else Beam.new(level, levelSeed(level, 89))
        }) { BeamTable(game, state, store, prefs, endless, it) }
    }
}
private fun beamGrade(prefs: PuzzlePrefs) = prefs.number("grade", 1)

@Composable
private fun BeamTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: BeamState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val ahead = remember(session) { PuzzleAhead<BeamState>(scope) }
    var now by remember(session) { mutableStateOf(first) }
    var finished by remember(session) { mutableStateOf(false) }; var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    var hint by remember(session) { mutableStateOf<LogicHint?>(null) }; var thinking by remember(session) { mutableStateOf(false) }
    var options by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var boardW by remember(session) { mutableStateOf(0f) }; var aim by remember(session) { mutableStateOf(-1) }
    val light = remember(now.cells, now.pieces) { Beam.light(now) }
    // Each mirror turns smoothly to where the rules put it; the light grows out from the piece that moved.
    val angles = remember(session, now.pieces) { List(now.cells.size) { Animatable(beamAngle(now.cells[it])) } }
    val grow = remember(session) { Animatable(0f) }; val rise = remember(session) { Animatable(0f) }; val glow = remember(session) { Animatable(0f) }; val joy = remember(session) { Animatable(0f) }
    val bump = remember(session) { Animatable(0f) }; var bumped by remember(session) { mutableStateOf(-1) }
    val longest = light.rays.maxOfOrNull { it.to } ?: 0
    LaunchedEffect(session, now.pieces) { rise.snapTo(0f); grow.snapTo(0f); rise.animateTo(1f, tween(700, easing = LinearEasing)); grow.animateTo(longest + 2f, tween((longest * 28).coerceIn(300, 1400), easing = LinearEasing)) }
    LaunchedEffect(hint) { if (hint != null) while (true) { glow.animateTo(1f, tween(560)); glow.animateTo(.25f, tween(560)) } else glow.snapTo(0f) }
    LaunchedEffect(now.cells, angles) { for (i in angles.indices) { var target = beamAngle(now.cells[i]); val a = angles[i]; if (a.targetValue != target && Beam.turnable(now.pieces[i])) { while (target < a.value - 1f) target += 180f; launch { a.animateTo(target, spring(dampingRatio = .55f, stiffness = 420f)) } } } }
    fun prepareNext() { if (endless) { val g = beamGrade(prefs); ahead.prepare(g) { Beam.new(1, Random.nextInt(1, Int.MAX_VALUE), true, g) } } }
    LaunchedEffect(session) { prepareNext() }
    fun geo() = BeamGeo(boardW, now.w, now.h)

    suspend fun next(done: Int, points: Int) {
        val g = beamGrade(prefs); val f = ahead.take(g) { Beam.new(1, Random.nextInt(1, Int.MAX_VALUE), true, g) }
        rise.animateTo(0f, tween(260)); now = f.copy(done = done, points = points); joy.snapTo(0f); hint = null; aim = -1; finished = false
        store.playClip("board_slide.wav", gain = .45f); prepareNext()
    }
    fun finish() {
        if (finished) return
        finished = true; hint = null; aim = -1
        scope.launch {
            delay(350); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            launch { for (k in 0..5) { store.playClip("glass_clink_chime.wav", listOf(0, 4, 7, 12, 16, 19)[k], .55f); delay(130) } }
            val g = geo(); launch { for (c in Beam.crystals(now)) { sparks.burst(g.centre(c), beamColour(Beam.colour(now.pieces[c])), g.u * 1.2f, 12, .9f); delay(110) } }
            joy.animateTo(1f, tween(1300, easing = LinearEasing))
            val stars = Beam.stars(now)
            if (endless) { val points = now.points + Beam.score(now); store.updateVaultBestScore(game, points); cheer = if (stars == 3) "Lit in par!" else listOf("All aglow!", "Brilliant!", "Shining!").random(); delay(1200); cheer = null; next(now.done + 1, points) }
            else { delay(200); kept = false; store.recordVaultWin(game, Beam.score(now), if (stars == 3) "Lit in par!" else "All crystals lit!", stars) }
        }
    }
    LaunchedEffect(session) { if (Beam.solved(now)) { delay(900); finish() } }

    fun changed(before: BeamState, at: Int) {
        val l0 = Beam.light(before); val l1 = Beam.light(now)
        val from = if (at >= 0) l1.reach[at].let { if (it == Int.MAX_VALUE) l0.reach[at] else it }.let { if (it == Int.MAX_VALUE) 9999 else it } else 0
        val top = l1.rays.maxOfOrNull { it.to } ?: 0
        if (from < top) scope.launch { grow.snapTo(from.toFloat()); grow.animateTo(top + 2f, tween(((top - from) * 22).coerceIn(160, 900), easing = LinearEasing)) } else scope.launch { grow.snapTo(top + 2f) }
        val was = Beam.crystals(now).filter { l0.through[it] == Beam.colour(now.pieces[it]) }.toSet(); val newly = Beam.crystals(now).filter { l1.through[it] == Beam.colour(now.pieces[it]) && it !in was }
        if (newly.isNotEmpty()) scope.launch { delay(((l1.reach[newly.first()] - from).coerceAtLeast(0) * 22L).coerceAtMost(800)); val k = Beam.lit(now, l1); store.playClip("glass_clink_chime.wav", 2 + 2 * k, .5f); for (c in newly) sparks.burst(geo().centre(c), beamColour(Beam.colour(now.pieces[c])), geo().u * .8f, 7, .6f) }
        if (Beam.solved(now, l1)) finish()
    }
    fun turn(i: Int) {
        if (finished) return
        if (i !in now.pieces.indices || !Beam.turnable(now.pieces[i])) { if (i in now.pieces.indices && Beam.kind(now.pieces[i]) != Beam.EMPTY) { bumped = i; scope.launch { bump.snapTo(1f); bump.animateTo(0f, tween(320)) }; store.playClip("wood_capture_thock.wav", -4, .2f) }; return }
        val before = now; now = Beam.turn(now, i); hint = null
        store.playClip("wheel_tick.wav", Random.nextInt(-1, 2), .6f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        changed(before, i)
    }
    fun change(to: BeamState) { if (finished || to == now) return; val before = now; now = to; hint = null; store.playClip("paper_swipe_brush.wav", gain = .4f); changed(before, -1) }
    fun askHint() {
        if (finished || thinking) return
        thinking = true
        scope.launch {
            val at = now; val h = withContext(Dispatchers.Default) { Beam.hint(at) }; thinking = false
            if (h != null && !finished && now == at) { hint = h; now = now.copy(hints = now.hints + 1); store.playClip("marimba_win_note.wav", -5, .5f) }
        }
    }
    fun follow() { val h = hint ?: return; hint = null; turn(h.at.first()) }

    PuzzleRoom({ k, e ->
        val go = arrowOf(k); val cmd = e.isCtrlPressed || e.isMetaPressed
        when {
            options -> false
            go != null && !finished -> { val a = if (aim < 0) Beam.turnables(now).firstOrNull() ?: 0 else aim; aim = ((a / now.w + go.second).coerceIn(0, now.h - 1)) * now.w + (a % now.w + go.first).coerceIn(0, now.w - 1); true }
            (k == Key.Enter || k == Key.Spacebar) && aim >= 0 -> { turn(aim); true }
            k == Key.Z && cmd && e.isShiftPressed || k == Key.Y && cmd -> { change(Beam.redo(now)); true }
            k == Key.Z && cmd || k == Key.U || k == Key.Backspace -> { change(Beam.undo(now)); true }
            k == Key.R -> { change(Beam.restart(now)); true }
            k == Key.H -> { askHint(); true }
            k == Key.Escape && (hint != null || aim >= 0) -> { hint = null; aim = -1; true }
            else -> false
        }
    }) { low ->
        val total = Beam.crystals(now).size; val lit = Beam.lit(now, light)
        GameTable(
            ratio = { _ -> BeamGeo.ratio(now.w, now.h) }, side = if (low) 290.dp else 300.dp,
            top = { m, _ ->
                PuzzleTop(m, (if (endless) "Endless" + (if (now.done > 0) "  ·  ${now.done} lit" else "") + "  ·  ${Beam.Grades[now.grade]}" else if (state.dailyModeActive) "Today's table" else "Level ${now.level}  ·  ${Beam.Grades[now.grade]}"),
                    if (finished) "All crystals lit!" else "$lit of $total crystals lit", lit / total.coerceAtLeast(1).toFloat(), { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.words, "Turn it", ::follow, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        BeamMeter(now.turns, now.par, if (low) 46.dp else 54.dp)
                        PuzzleTools(Modifier.fillMaxWidth(), wide, low, if (now.log.canUndo && !finished) ({ change(Beam.undo(now)) }) else null, if (now.log.canRedo && !finished) ({ change(Beam.redo(now)) }) else null, buildList {
                            add(PuzzleTool(Icons.Rounded.RestartAlt, "Restart", ready = !finished && now.cells != now.start) { change(Beam.restart(now)) })
                            add(PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !finished && !thinking) { askHint() }); if (!state.dailyModeActive) add(endlessTool(store, game.id, endless, !finished))
                        })
                    }
                }
            }
        ) { _ ->
            val turnNow by rememberUpdatedState(::turn); val nowState by rememberUpdatedState(now)
            val ghost = remember(hint, now) { hint?.let { Beam.light(Beam.turn(now, it.at.first())) } }
            val view = BeamView(now, light, angles, { grow.value }, { rise.value }, { glow.value }, { joy.value }, hint, ghost, aim, bumped, { bump.value })
            BeamBoard(view, Modifier.fillMaxSize().onSizeChanged { boardW = it.width.toFloat() }.semantics { contentDescription = beamSay(now, light) }
                .pointerInput(session) {
                    awaitEachGesture {
                        val down = awaitFirstDown(); down.consume(); val s = nowState; val g = BeamGeo(size.width.toFloat(), s.w, s.h)
                        val i = g.pick(s, down.position); aim = -1
                        while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull() ?: break; if (!c.pressed) break; c.consume() }
                        if (i != null) turnNow(i)
                    }
                })
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
        }
        OptionsSheet(options, "Options", { options = false }) {
            if (endless) ChoiceRow("How hard?", "Starts a new table", Beam.Grades, beamGrade(prefs)) { prefs.set("grade", it); options = false; if (!finished) scope.launch { finished = true; next(now.done, now.points) } }
            else Text("Tap a mirror or a glass splitter to turn it. Light every crystal in its own colour. A prism sends red left, green straight on and blue right.", color = Look.InkSoft)
        }
    }
}

private fun beamAngle(turn: Int) = if (turn == 0) -45f else 45f

/** Turns against par: a brass rail with three, two and one star zones and a little lamp riding along. */
@Composable
private fun BeamMeter(turns: Int, par: Int, height: Dp) {
    val ink = rememberPuzzleInk(); val two = par + maxOf(2, par / 2); val end = two + maxOf(3, par / 2)
    val shown by animateFloatAsState(turns.toFloat(), spring(dampingRatio = .7f, stiffness = 300f))
    Surface(Modifier.fillMaxWidth().height(height).semantics { contentDescription = "$turns turns. Par is $par: up to $par turns gives three stars, up to $two gives two." }, shape = RoundedCornerShape(22.dp), color = Look.Cream, shadowElevation = 6.dp) {
        Canvas(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            val y = size.height * .55f; val w = size.width; val th = size.height * .16f
            fun x(m: Float) = w * (m / end).coerceIn(0f, 1f)
            val zones = listOf(0f to par + .5f, par + .5f to two + .5f, two + .5f to end.toFloat())
            val tones = listOf(Color(0xFF7FD9F0), Color(0xFFD7D2E0), Color(0xFFE2A577))
            for ((i, z) in zones.withIndex()) drawRoundRect(tones[i].copy(alpha = if (Look.dark) .75f else 1f), Offset(x(z.first), y - th / 2), Size(x(z.second) - x(z.first), th), CornerRadius(th / 2))
            for ((i, z) in zones.withIndex()) { val c = (x(z.first) + x(z.second)) / 2; val r = size.height * .13f; for (k in 0 until 3 - i) logic4ParStar(Offset(c + (k - (2 - i) / 2f) * r * 2.1f, size.height * .22f), r) }
            with(ink) { word("par $par", Offset(x(par + .5f), size.height * .86f), size.height * .19f, Look.InkSoft, FontWeight.Bold) }
            val mx = x(shown); val bw = size.height * .62f; val bh = size.height * .40f
            drawRoundRect(Color.Black.copy(alpha = .18f), Offset(mx - bw / 2 + 2f, y - bh / 2 + 3f), Size(bw, bh), CornerRadius(bh * .3f))
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF3B4A78), Color(0xFF1C2446)), y - bh / 2, y + bh / 2), Offset(mx - bw / 2, y - bh / 2), Size(bw, bh), CornerRadius(bh * .3f))
            with(ink) { word("$turns", Offset(mx, y), bh * .64f, Color(0xFFBFF4FF), FontWeight.Black) }
        }
    }
}

private fun beamSay(s: BeamState, l: BeamLight): String = "Light Beam table, ${s.w} by ${s.h}. ${Beam.lit(s, l)} of ${Beam.crystals(s).size} crystals lit: " +
    Beam.crystals(s).joinToString { "${Beam.colourName(Beam.colour(s.pieces[it]))} crystal ${if (l.through[it] == Beam.colour(s.pieces[it])) "lit" else "dark"}" } + ". ${s.turns} turns, par ${s.par}."

// ==================== THE TABLE ====================

private class BeamGeo(val w: Float, val cols: Int, val rows: Int) {
    val u = w / (cols + 2 * RIM); val o = Offset(RIM * u, RIM * u)
    fun centre(i: Int) = o + Offset((i % cols + .5f) * u, (i / cols + .5f) * u)
    fun half(x: Int, y: Int) = o + Offset(x * u / 2, y * u / 2)
    /** The turnable piece nearest to [p] within a forgiving reach, else the square under it. */
    fun pick(s: BeamState, p: Offset): Int? {
        var best: Int? = null; var near = u * .75f
        for (i in Beam.turnables(s)) { val d = (centre(i) - p).getDistance(); if (d < near) { near = d; best = i } }
        if (best != null) return best
        val x = kotlin.math.floor((p.x - o.x) / u).toInt(); val y = kotlin.math.floor((p.y - o.y) / u).toInt(); return if (x in 0 until cols && y in 0 until rows) y * cols + x else null
    }
    companion object { const val RIM = .42f; fun ratio(c: Int, r: Int) = (c + 2 * RIM) / (r + 2 * RIM) }
}

internal fun beamColour(c: Int): Color = when (c) {
    Beam.RED -> Color(0xFFFF4F5E); Beam.GREEN -> Color(0xFF55F08C); Beam.BLUE -> Color(0xFF4F9DFF)
    Beam.RED or Beam.GREEN -> Color(0xFFFFD84A); Beam.RED or Beam.BLUE -> Color(0xFFD45CFF); Beam.GREEN or Beam.BLUE -> Color(0xFF4FE8F0); else -> Color(0xFFF4F7FF)
}

private object BeamTone {
    val table get() = if (Look.dark) listOf(Color(0xFF151B2E), Color(0xFF0E1322)) else listOf(Color(0xFF22304F), Color(0xFF17213A))
    val tile get() = if (Look.dark) Color(0xFF1A2238) else Color(0xFF283858)
    val brass get() = if (Look.dark) listOf(Color(0xFFC9A45E), Color(0xFF8C6A30), Color(0xFF4E3818)) else listOf(Color(0xFFFFE3A0), Color(0xFFD9A94E), Color(0xFF8A6020))
    val stone = listOf(Color(0xFF59607A), Color(0xFF3A4058), Color(0xFF23283A))
}

/** The brass frame, the dark table with its tiles, the walls and the lamps. Drawn once per table and colour. */
private fun DrawScope.beamDesk(s: BeamState) {
    val g = BeamGeo(size.width, s.w, s.h); val u = g.u; val br = BeamTone.brass; val round = CornerRadius(u * .5f)
    for (i in 3 downTo 1) drawRoundRect(Color.Black.copy(alpha = .08f), Offset(u * .03f * i, u * .1f * i), size, round)
    drawRoundRect(br[2], Offset(0f, u * .08f), size, round)
    drawRoundRect(Brush.linearGradient(listOf(br[0], br[1], br[2]), Offset.Zero, Offset(size.width, size.height)), Offset.Zero, size, round)
    // Brushed lines in the brass.
    val rnd = Random(3); for (k in 0 until 40) { val y = rnd.nextFloat() * size.height; drawLine(Color.White.copy(alpha = .05f + rnd.nextFloat() * .06f), Offset(0f, y), Offset(size.width, y + (rnd.nextFloat() - .5f) * u * .2f), u * .012f) }
    drawRoundRect(Color.White.copy(alpha = if (Look.dark) .2f else .5f), Offset(u * .04f, u * .04f), Size(size.width - u * .08f, size.height - u * .08f), round, style = Stroke(u * .05f))
    for ((x, y) in listOf(g.o.x * .5f to g.o.y * .5f, size.width - g.o.x * .5f to g.o.y * .5f, g.o.x * .5f to size.height - g.o.y * .5f, size.width - g.o.x * .5f to size.height - g.o.y * .5f)) { drawCircle(br[2], u * .09f, Offset(x, y + u * .01f)); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(br[0], br[1]), Offset(x - u * .03f, y - u * .03f), u * .1f), u * .08f, Offset(x, y)) }
    val bed = Size(s.w * u, s.h * u); val tr = CornerRadius(u * .18f)
    drawRoundRect(Brush.verticalGradient(BeamTone.table, g.o.y, g.o.y + bed.height), g.o, bed, tr)
    for (i in 0 until s.w * s.h) {
        val p = g.o + Offset(i % s.w * u + u * .05f, i / s.w * u + u * .05f)
        drawRoundRect(BeamTone.tile, p, Size(u * .9f, u * .9f), CornerRadius(u * .1f)); drawRoundRect(Color.White.copy(alpha = .04f), p, Size(u * .9f, u * .9f), CornerRadius(u * .1f), style = Stroke(u * .02f))
        when (Beam.kind(s.pieces[i])) { Beam.WALL -> beamWall(g.centre(i), u); Beam.LAMP -> beamLamp(g.centre(i), u, Beam.dir(s.pieces[i]), Beam.colour(s.pieces[i])); Beam.PRISM -> beamPrism(g.centre(i), u) }
    }
    drawInnerShade(g.o, bed, tr.x, u * .3f)
}

private fun DrawScope.beamWall(c: Offset, u: Float) {
    val t = BeamTone.stone; val s = u * .84f; val p = c - Offset(s / 2, s / 2)
    drawRoundRect(Color.Black.copy(alpha = .35f), p + Offset(u * .03f, u * .07f), Size(s, s), CornerRadius(u * .12f))
    drawRoundRect(t[2], p, Size(s, s), CornerRadius(u * .12f)); drawRoundRect(Brush.linearGradient(listOf(t[0], t[1]), p, p + Offset(s, s)), p, Size(s, s * .92f), CornerRadius(u * .12f))
    drawLine(t[2].copy(alpha = .6f), p + Offset(s * .1f, s * .48f), p + Offset(s * .9f, s * .48f), u * .03f); drawLine(t[2].copy(alpha = .6f), p + Offset(s * .5f, s * .1f), p + Offset(s * .5f, s * .46f), u * .03f)
    drawRoundRect(Color.White.copy(alpha = .16f), p + Offset(u * .04f, u * .04f), Size(s - u * .08f, s * .4f), CornerRadius(u * .08f))
}

/** A brass lamp housing with a glowing lens, pointing the way it shines. */
private fun DrawScope.beamLamp(c: Offset, u: Float, d: Int, colour: Int) {
    val br = BeamTone.brass
    rotate(d * 90f, c) {
        drawRoundRect(Color.Black.copy(alpha = .35f), c - Offset(u * .32f, u * .26f) + Offset(u * .03f, u * .06f), Size(u * .64f, u * .64f), CornerRadius(u * .16f))
        drawRoundRect(Brush.linearGradient(listOf(br[0], br[1], br[2]), c - Offset(u * .32f, u * .3f), c + Offset(u * .32f, u * .34f)), c - Offset(u * .32f, u * .26f), Size(u * .64f, u * .64f), CornerRadius(u * .16f))
        drawRoundRect(br[2], c - Offset(u * .16f, u * .44f), Size(u * .32f, u * .26f), CornerRadius(u * .06f))
        val lens = c - Offset(0f, u * .42f); val col = beamColour(colour)
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(col.copy(alpha = .7f), Color.Transparent), lens, u * .4f), u * .4f, lens)
        drawCircle(lerp(col, Color.White, .45f), u * .12f, lens); drawCircle(Color.White, u * .05f, lens - Offset(u * .03f, u * .03f))
        for (k in 0..1) drawLine(br[2].copy(alpha = .7f), c + Offset(-u * .2f, u * (.08f + .12f * k)), c + Offset(u * .2f, u * (.08f + .12f * k)), u * .03f, StrokeCap.Round)
    }
}

/** A glass prism: a triangle with a rainbow along its back edge. */
private fun DrawScope.beamPrism(c: Offset, u: Float) {
    val r = u * .4f; val tri = Path().apply { moveTo(c.x, c.y - r); lineTo(c.x + r * .9f, c.y + r * .6f); lineTo(c.x - r * .9f, c.y + r * .6f); close() }
    drawPath(tri, Color.Black.copy(alpha = .3f)); translate(0f, -u * .03f) {
        drawPath(tri, Brush.linearGradient(listOf(Color(0xCCE8F6FF), Color(0x8899C8FF), Color(0xAAE8D8FF)), c - Offset(r, r), c + Offset(r, r)))
        drawPath(tri, Color.White.copy(alpha = .8f), style = Stroke(u * .03f))
        val bands = listOf(Color(0xFFFF4F5E), Color(0xFFFFD84A), Color(0xFF55F08C), Color(0xFF4F9DFF))
        for ((k, b) in bands.withIndex()) drawLine(b.copy(alpha = .8f), Offset(c.x - r * .7f + k * r * .02f, c.y + r * (.46f - k * .07f)), Offset(c.x + r * .7f - k * r * .02f, c.y + r * (.46f - k * .07f)), u * .025f)
        drawLine(Color.White.copy(alpha = .9f), c + Offset(-r * .15f, -r * .55f), c + Offset(-r * .5f, r * .1f), u * .025f, StrokeCap.Round)
    }
}

/** A round silver mirror on a brass mount, or a glass splitter; [angle] in degrees, -45 like "/". */
private fun DrawScope.beamMirror(c: Offset, u: Float, angle: Float, split: Boolean, lift: Float = 0f) {
    val br = BeamTone.brass
    drawCircle(Color.Black.copy(alpha = .35f), u * .38f, c + Offset(u * .03f, u * .07f))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(br[0], br[1], br[2]), c - Offset(u * .12f, u * .14f), u * .48f), u * .38f, c)
    drawCircle(br[2].copy(alpha = .6f), u * .3f, c, style = Stroke(u * .02f))
    // Little arrows round the mount say "turn me".
    for (k in 0..1) rotate(k * 180f + angle * .2f, c) { drawArc(Color.White.copy(alpha = .35f), 200f, 50f, false, c - Offset(u * .33f, u * .33f), Size(u * .66f, u * .66f), style = Stroke(u * .025f, cap = StrokeCap.Round)) }
    rotate(angle, c) {
        val l = u * .40f; val t = u * .11f
        drawRoundRect(Color.Black.copy(alpha = .3f), c - Offset(l, t / 2) + Offset(0f, u * .02f + lift), Size(2 * l, t), CornerRadius(t / 2))
        if (split) {
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xCCDFF8FF), Color(0x8870C8F0)), c.y - t / 2, c.y + t / 2), c - Offset(l, t / 2), Size(2 * l, t), CornerRadius(t / 2))
            drawRoundRect(Color.White.copy(alpha = .85f), c - Offset(l, t / 2), Size(2 * l, t), CornerRadius(t / 2), style = Stroke(u * .02f))
            drawLine(Color.White.copy(alpha = .6f), c + Offset(-l * .8f, -t * .2f), c + Offset(l * .8f, -t * .2f), u * .015f, StrokeCap.Round)
        } else {
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFB8C4D8), Color(0xFF6E7A92)), c.y - t / 2, c.y + t / 2), c - Offset(l, t / 2), Size(2 * l, t), CornerRadius(t / 2))
            drawLine(Color.White, c + Offset(-l * .75f, -t * .22f), c + Offset(l * .3f, -t * .22f), u * .02f, StrokeCap.Round)
        }
    }
    drawCircle(br[2], u * .05f, c); drawCircle(br[0], u * .03f, c - Offset(u * .01f, u * .01f))
}

/** A cut crystal: its shape says its colour as well (red four sides, green three, blue six, mixes five or eight, white round). */
internal fun DrawScope.beamCrystal(c: Offset, u: Float, need: Int, on: Float, wrong: Int, pulse: Float = 0f) {
    val col = beamColour(need); val sides = when (need) { Beam.RED -> 4; Beam.GREEN -> 3; Beam.BLUE -> 6; Beam.RED or Beam.GREEN -> 5; Beam.RED or Beam.BLUE -> 8; Beam.GREEN or Beam.BLUE -> 7; else -> 0 }
    val r = u * (.35f + .04f * pulse)
    if (on > .01f) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(col.copy(alpha = .65f * on), Color.Transparent), c, u * (.75f + .15f * pulse)), u * (.75f + .15f * pulse), c)
    val shape = Path().apply { if (sides == 0) addOval(androidx.compose.ui.geometry.Rect(c.x - r, c.y - r, c.x + r, c.y + r)) else for (k in 0 until sides) { val a = (-90f + 360f / sides * k) * PI.toFloat() / 180f; val p = c + Offset(cos(a), sin(a)) * r; if (k == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; close() }
    drawPath(shape, Color.Black.copy(alpha = .35f)); translate(0f, -u * .03f) {
        val dim = lerp(col, Color(0xFF1A1F33), .62f); val face = lerp(dim, col, on)
        drawPath(shape, Brush.linearGradient(listOf(lerp(face, Color.White, .45f * on + .1f), face, lerp(face, Color.Black, .35f)), c - Offset(r, r), c + Offset(r, r)))
        // Facets: lines from the middle to the corners.
        if (sides > 0) for (k in 0 until sides) { val a = (-90f + 360f / sides * k) * PI.toFloat() / 180f; drawLine(Color.White.copy(alpha = .18f + .25f * on), c, c + Offset(cos(a), sin(a)) * r, u * .015f) }
        drawPath(shape, lerp(col, Color.White, .3f).copy(alpha = .5f + .5f * on), style = Stroke(u * .03f))
        drawCircle(Color.White.copy(alpha = .35f + .5f * on), u * .05f, c - Offset(r * .35f, r * .4f))
        if (wrong != 0 && on < .5f) drawCircle(beamColour(wrong).copy(alpha = .55f), r * .45f, c)
    }
    if (on > .5f) drawTick(c + Offset(r * .95f, -r * .95f), u * .07f, Color.White.copy(alpha = on))
}

private class BeamView(
    val s: BeamState, val light: BeamLight, val angles: List<Animatable<Float, *>>, val grow: () -> Float, val rise: () -> Float, val glow: () -> Float, val joy: () -> Float,
    val hint: LogicHint?, val ghost: BeamLight?, val aim: Int, val bumped: Int, val bump: () -> Float
)

private fun DrawScope.beamRays(g: BeamGeo, light: BeamLight, upTo: Float, alpha: Float = 1f, dashed: Boolean = false) {
    val u = g.u
    for (pass in 0..2) for (r in light.rays) {
        if (r.from >= upTo) continue
        val a = g.half(r.x0, r.y0); val b0 = g.half(r.x1, r.y1); val k = ((upTo - r.from) / (r.to - r.from)).coerceIn(0f, 1f); val b = a + (b0 - a) * k
        val col = beamColour(r.colour)
        when (pass) {
            0 -> drawLine(col.copy(alpha = .16f * alpha), a, b, u * .34f, StrokeCap.Round, blendMode = BlendMode.Plus)
            1 -> drawLine(col.copy(alpha = .45f * alpha), a, b, u * .14f, StrokeCap.Round, pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(u * .16f, u * .12f)) else null, blendMode = BlendMode.Plus)
            else -> if (!dashed) drawLine(lerp(col, Color.White, .65f).copy(alpha = .95f * alpha), a, b, u * .045f, StrokeCap.Round)
        }
    }
}

@Composable
private fun BeamBoard(v: BeamView, modifier: Modifier) {
    val s = v.s; val dark = Look.dark
    key(dark, s.pieces, s.w) { Canvas(Modifier.fillMaxSize().drawWithCache { onDrawBehind { beamDesk(s) } }) { } }
    val life = remember { Animatable(0f) }
    LaunchedEffect(s.cells) { life.snapTo(0f); life.animateTo(6f, tween(6000, easing = LinearEasing)) }
    Canvas(modifier) {
        val g = BeamGeo(size.width, s.w, s.h); val u = g.u; val rise = v.rise(); val joy = v.joy(); val h = v.hint; val t = life.value
        if (rise < .02f) return@Canvas
        val ghost = v.ghost; if (h != null && ghost != null) beamRays(g, ghost, 9999f, .35f + .3f * v.glow(), dashed = true)
        beamRays(g, v.light, v.grow(), rise * (1f + .4f * sin(joy * PI.toFloat())))
        // Sparks running along the light for a little while after each change.
        if (t < 5.9f) for ((n, r) in v.light.rays.withIndex()) { if (r.to > v.grow()) continue; val k = ((t * 2.2f + n * .37f) % 1f); val a = g.half(r.x0, r.y0); val b = g.half(r.x1, r.y1); drawCircle(Color.White.copy(alpha = .7f * (1f - t / 6f)), u * .04f, a + (b - a) * k) }
        for (i in s.pieces.indices) {
            val p = s.pieces[i]; val c = g.centre(i); val enter = smooth(rise, (i % s.w + i / s.w) * .03f, .4f + (i % s.w + i / s.w) * .03f)
            val shake = if (i == v.bumped) sin(v.bump() * 24f) * v.bump() * u * .05f else 0f
            when (Beam.kind(p)) {
                Beam.MIRROR, Beam.SPLIT -> {
                    if (h != null && i in h.at) drawCircle(Color(0xFFFFE08A).copy(alpha = .3f + .45f * v.glow()), u * .5f, c)
                    if (i == v.aim) drawCircle(Color(0xFFFFE08A), u * .46f, c, style = Stroke(u * .05f))
                    translate(shake, (1f - enter) * -u * .4f) { beamMirror(c, u, v.angles[i].value, Beam.kind(p) == Beam.SPLIT) }
                }
                Beam.CRYSTAL -> {
                    val need = Beam.colour(p); val got = v.light.through[i]; val reached = v.light.reach[i].toFloat() <= v.grow()
                    val on = if (got == need && reached) 1f else 0f
                    translate(shake, 0f) { beamCrystal(c, u, need, on, if (reached) got else 0, sin(smooth(joy, (i % s.w) * .05f, .5f + (i % s.w) * .05f) * PI.toFloat())) }
                }
                else -> if (i == v.aim) drawRoundRect(Color(0xFFFFE08A), c - Offset(u * .45f, u * .45f), Size(u * .9f, u * .9f), CornerRadius(u * .12f), style = Stroke(u * .04f))
            }
        }
    }
}

// ==================== COVER AND GUIDE ====================

/** A small table drawn from rows of text: '.' empty, '#' wall, '/' and '\' mirrors, 's' splitter ("/"), 'p' prism, digits crystals by colour, letters ^ > v < lamps. */
private class BeamMini(rows: List<String>, lampColour: List<Int> = listOf(Beam.RED)) {
    val w = rows.maxOf { it.length }; val h = rows.size
    val pieces = MutableList(w * h) { 0 }; val turns = MutableList(w * h) { 0 }
    init {
        var lamp = 0
        for ((y, r) in rows.withIndex()) for ((x, ch) in r.withIndex()) { val i = y * w + x
            when (ch) {
                '#' -> pieces[i] = Beam.piece(Beam.WALL); '/' -> pieces[i] = Beam.piece(Beam.MIRROR, turnable = true); '\\' -> { pieces[i] = Beam.piece(Beam.MIRROR, turnable = true); turns[i] = 1 }
                's' -> pieces[i] = Beam.piece(Beam.SPLIT, turnable = true); 'p' -> pieces[i] = Beam.piece(Beam.PRISM)
                '^', '>', 'v', '<' -> pieces[i] = Beam.piece(Beam.LAMP, lampColour[lamp++ % lampColour.size], "^>v<".indexOf(ch))
                in '1'..'7' -> pieces[i] = Beam.piece(Beam.CRYSTAL, ch - '0')
            } }
    }
    fun state() = BeamState(1, 0, false, w, h, pieces, turns, 1)
}

private fun DrawScope.beamMiniDraw(m: BeamMini, box: Size, o: Offset, turns: List<Int> = m.turns, angles: Map<Int, Float> = emptyMap(), grow: Float = 999f, finger: Int = -1, pressed: Boolean = false) = translate(o.x, o.y) {
    val s = m.state().copy(cells = turns); val old = drawContext.size; drawContext.size = box; beamDesk(s); drawContext.size = old
    val g = BeamGeo(box.width, m.w, m.h); val light = Beam.light(s); beamRays(g, light, grow)
    for (i in s.pieces.indices) when (Beam.kind(s.pieces[i])) {
        Beam.MIRROR, Beam.SPLIT -> beamMirror(g.centre(i), g.u, angles[i] ?: beamAngle(turns[i]), Beam.kind(s.pieces[i]) == Beam.SPLIT)
        Beam.CRYSTAL -> { val need = Beam.colour(s.pieces[i]); val reached = light.reach[i] <= grow; beamCrystal(g.centre(i), g.u, need, if (light.through[i] == need && reached) 1f else 0f, if (reached) light.through[i] else 0) }
    }
    if (finger >= 0) drawFinger(g.centre(finger) + Offset(g.u * .1f, g.u * .15f), g.u * .55f, 1f, pressed)
}
private fun DrawScope.beamBox(m: BeamMini): Pair<Size, Offset> { val r = BeamGeo.ratio(m.w, m.h); val w = minOf(size.width * .8f, size.height * .68f * r); val s = Size(w, w / r); return s to Offset((size.width - s.width) / 2, size.height * .05f + (size.height * .68f - s.height) / 2) }
private fun DrawScope.beamCaption(ink: PuzzleInk, text: String) { val c = Offset(size.width / 2, size.height * .88f); drawRoundRect(Look.Cream, c - Offset(size.width * .32f, size.height * .06f), Size(size.width * .64f, size.height * .12f), CornerRadius(size.height * .06f)); with(ink) { word(text, c, size.height * .055f, Look.Ink, FontWeight.Black) } }

private val BeamCoverMini = BeamMini(listOf(">..\\", ".#.1", "1../"))
private val BeamGuideOne = BeamMini(listOf(">..\\", "....", "...1"))
private val BeamGuideTwo = BeamMini(listOf(">.\\.", "..1.", "...."))
private val BeamGuideThree = BeamMini(listOf("v...", "s.5.", "/.^."), listOf(Beam.RED, Beam.BLUE))

internal val BeamCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val m = BeamCoverMini; val r = BeamGeo.ratio(m.w, m.h); val w = minOf(size.width * .86f, size.height * .86f * r); val box = Size(w, w / r)
    beamMiniDraw(m, box, Offset((size.width - w) / 2, (size.height - box.height) / 2))
}

internal val BeamGuide = listOf(
    GuidePage("Light every crystal", "Light runs from the lamp, bounces off mirrors and lights the crystals it passes.", 4f) { t, m ->
        val (box, o) = beamBox(BeamGuideOne); beamMiniDraw(BeamGuideOne, box, o, grow = smooth(t, .2f, 2.2f) * 14f); beamCaption(PuzzleInk(m), if (t > 2.2f) "lit!" else "follow the light")
    },
    GuidePage("Tap to turn a mirror", "Each tap turns a mirror a quarter round, and the light finds its new way.", 4f) { t, m ->
        val mm = BeamGuideTwo; val (box, o) = beamBox(mm); val k = smooth(t, 1.0f, 1.4f); val turned = t > 1.2f
        val turns = mm.turns.toMutableList().also { if (turned) it[2] = 0 }
        beamMiniDraw(mm, box, o, turns, mapOf(2 to 45f - 90f * k), if (turned) (t - 1.2f) * 10f else 999f, 2, t in .7f..1.1f)
        beamCaption(PuzzleInk(m), if (turned) "the light turns too" else "tap the mirror")
    },
    GuidePage("Split and mix", "A glass splitter sends light two ways. Red and blue together make purple.", 4.2f) { t, m ->
        val mm = BeamGuideThree; val (box, o) = beamBox(mm); beamMiniDraw(mm, box, o, grow = smooth(t, .2f, 2.6f) * 14f); beamCaption(PuzzleInk(m), "red + blue = purple")
    },
    GuidePage("Beat the par", "Light them all in par turns or fewer for three stars. Undo and Hint are always there.", 3.6f) { t, m ->
        val (box, o) = beamBox(BeamCoverMini); beamMiniDraw(BeamCoverMini, box, o)
        val c = Offset(size.width / 2, size.height * .88f); drawRoundRect(Look.Cream, c - Offset(size.width * .22f, size.height * .06f), Size(size.width * .44f, size.height * .12f), CornerRadius(size.height * .06f))
        val lit = (smooth(t, .4f, 2.2f) * 3.4f).toInt(); for (i in 0..2) logic4ParStar(Offset(size.width * (.38f + .12f * i), size.height * .88f), size.height * .05f, i < lit)
    }
)
