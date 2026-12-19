package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochDay
import com.topgames.core.games.FoxTrap
import com.topgames.core.games.FoxTrapState
import com.topgames.core.games.LogicHint
import com.topgames.core.games.levelSeed
import com.topgames.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// Trap the Fox: a meadow of turf hexes inside a hedge. Put up a wooden fence each turn; the fox hops towards the edge. Shut it in to win.

@Composable
internal fun FoxTrapGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<FoxTrapState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.cells.size == it.w * it.h + 3 && it.start.size == it.cells.size }
        PreparePuzzle(session, saved, {
            if (endless) FoxTrap.new(level, Random.nextInt(1, Int.MAX_VALUE), true, foxTrapGrade(prefs)) else if (state.dailyModeActive) FoxTrap.new(level, currentEpochDay().toInt() * 41 + 83, grade = 2) else FoxTrap.new(level, levelSeed(level, 83))
        }) { FoxTrapTable(game, state, store, prefs, endless, it) }
    }
}
private fun foxTrapGrade(prefs: PuzzlePrefs) = prefs.number("grade", 1)

@Composable
private fun FoxTrapTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: FoxTrapState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val ahead = remember(session) { PuzzleAhead<FoxTrapState>(scope) }
    var now by remember(session) { mutableStateOf(first) }
    var finished by remember(session) { mutableStateOf(false) }; var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    var hint by remember(session) { mutableStateOf<LogicHint?>(null) }; var thinking by remember(session) { mutableStateOf(false) }
    var options by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var boardW by remember(session) { mutableStateOf(0f) }; var aim by remember(session) { mutableStateOf(-1) }
    // The fox glides from [foxFrom] to where the rules put it; [hop] runs 0..1 for each hop.
    var foxFrom by remember(session) { mutableStateOf(FoxTrap.fox(first)) }; var facing by remember(session) { mutableStateOf(1f) }
    val hop = remember(session) { Animatable(1f) }; val rise = remember(session) { Animatable(0f) }; val glow = remember(session) { Animatable(0f) }
    val dash = remember(session) { Animatable(0f) }; val joy = remember(session) { Animatable(0f) }; val bump = remember(session) { Animatable(0f) }
    var dropped by remember(session) { mutableStateOf(-1) }; val drop = remember(session) { Animatable(1f) }; var sniff by remember(session) { mutableStateOf(false) }
    LaunchedEffect(session) { rise.animateTo(1f, tween(800, easing = LinearEasing)) }
    LaunchedEffect(hint) { if (hint != null) while (true) { glow.animateTo(1f, tween(560)); glow.animateTo(.25f, tween(560)) } else glow.snapTo(0f) }
    fun prepareNext() { if (endless) { val g = foxTrapGrade(prefs); ahead.prepare(g) { FoxTrap.new(1, Random.nextInt(1, Int.MAX_VALUE), true, g) } } }
    LaunchedEffect(session) { prepareNext() }
    fun geo() = FoxTrapGeo(boardW, now.w, now.h)

    suspend fun next(done: Int, points: Int) {
        val g = foxTrapGrade(prefs); val f = ahead.take(g) { FoxTrap.new(1, Random.nextInt(1, Int.MAX_VALUE), true, g) }
        rise.animateTo(0f, tween(280)); now = f.copy(done = done, points = points); foxFrom = FoxTrap.fox(now); hop.snapTo(1f); dash.snapTo(0f); joy.snapTo(0f); hint = null; aim = -1; finished = false
        store.playClip("sand_brush_soft.wav", gain = .5f); prepareNext(); rise.animateTo(1f, tween(800, easing = LinearEasing))
    }
    fun finish() {
        if (finished) return
        finished = true; hint = null; aim = -1
        scope.launch {
            delay(260); haptic.performHapticFeedback(HapticFeedbackType.LongPress); store.playClip("pet_snore.wav", gain = .45f)
            launch { for (k in 0..5) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 12, 16, 19)[k], .7f); delay(140) } }
            val g = geo(); val fences = (0 until now.w * now.h).filter { now.cells[it] == FoxTrap.FENCE }
            launch { for (c in fences) { sparks.burst(g.centre(c), FoxTrapSparks.random(), g.r * 1.2f, 6, .7f); delay(90) } }
            joy.animateTo(1f, tween(1300, easing = LinearEasing))
            val stars = FoxTrap.stars(now)
            if (endless) { val points = now.points + FoxTrap.score(now); store.updateVaultBestScore(game, points); cheer = if (stars == 3) "Trapped in par!" else listOf("Got it!", "Fenced in!", "Snug as a fox!").random(); delay(1300); cheer = null; next(now.done + 1, points) }
            else { delay(200); kept = false; store.recordVaultWin(game, FoxTrap.score(now), if (stars == 3) "Trapped in par!" else "Fox trapped!", stars) }
        }
    }
    LaunchedEffect(session) { if (FoxTrap.status(now) == FoxTrap.TRAPPED) { delay(700); finish() } }

    /** Plays what a move did: the fence drops in, then the fox hops, dozes, curls up or runs for it. */
    fun show(before: FoxTrapState, fence: Int) {
        val from = FoxTrap.fox(before); val to = FoxTrap.fox(now)
        dropped = fence; scope.launch { drop.snapTo(0f); drop.animateTo(1f, spring(dampingRatio = .45f, stiffness = 520f)) }
        store.playClip("wood_piece_place_heavy.wav", Random.nextInt(-2, 3), .55f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        sparks.burst(geo().centre(fence), FoxTrapDust, geo().r * .9f, 6, .45f)
        when (FoxTrap.status(now)) {
            FoxTrap.TRAPPED -> { foxFrom = to; finish() }
            else -> {
                sniff = from == to && FoxTrap.status(now) == FoxTrap.PLAYING
                if (from != to) { facing = if (geo().centre(to).x >= geo().centre(from).x) 1f else -1f; foxFrom = from
                    scope.launch { delay(170); store.playClip(listOf("hop_1.wav", "hop_2.wav", "hop_3.wav").random(), 2, .32f); hop.snapTo(0f); hop.animateTo(1f, tween(300, easing = FastOutSlowInEasing)); foxFrom = to
                        if (FoxTrap.status(now) == FoxTrap.AWAY) { store.playClip("doggy_whoosh.wav", gain = .5f); dash.snapTo(0f); dash.animateTo(1f, tween(650, easing = LinearEasing)); store.playClip("sugar_no.wav", gain = .3f) } } }
                else if (sniff) scope.launch { delay(200); store.playClip("pet_boop.wav", 3, .3f) }
            }
        }
    }
    fun put(i: Int) {
        if (finished || thinking || hint != null) return
        if (FoxTrap.status(now) != FoxTrap.PLAYING) return
        if (!FoxTrap.free(now, i)) { scope.launch { bump.snapTo(1f); bump.animateTo(0f, tween(320)) }; store.playClip("wood_capture_thock.wav", -4, .22f); return }
        val before = now; now = FoxTrap.place(now, i); hint = null; aim = -1
        if (now !== before) show(before, i)
    }
    fun change(to: FoxTrapState) {
        if (finished || to == now) return
        now = to; foxFrom = FoxTrap.fox(now); scope.launch { hop.snapTo(1f); dash.snapTo(0f) }; hint = null; sniff = false; store.playClip("sand_brush_soft.wav", gain = .45f)
        if (FoxTrap.status(now) == FoxTrap.TRAPPED) finish()
    }
    fun askHint() {
        if (finished || thinking || hint != null) return
        thinking = true
        scope.launch {
            val at = now; val h = withContext(Dispatchers.Default) { FoxTrap.hint(at) }; thinking = false
            if (h != null && !finished && now == at) { hint = h; if (!h.wrong) now = now.copy(hints = now.hints + 1); store.playClip("marimba_win_note.wav", -5, .5f) }
        }
    }
    fun follow() { val h = hint ?: return; hint = null; if (h.wrong) change(FoxTrap.undo(now)) else put(h.at.first()) }

    val away = FoxTrap.status(now) == FoxTrap.AWAY
    PuzzleRoom({ k, e ->
        val go = arrowOf(k); val cmd = e.isCtrlPressed || e.isMetaPressed
        when {
            options -> false
            go != null && !finished -> { val a = if (aim < 0) FoxTrap.fox(now) else aim; val x = (a % now.w + go.first).coerceIn(0, now.w - 1); val y = (a / now.w + go.second).coerceIn(0, now.h - 1); aim = y * now.w + x; store.playClip("wood_piece_lift.wav", gain = .2f); true }
            (k == Key.Enter || k == Key.Spacebar) && aim >= 0 -> { put(aim); true }
            k == Key.Z && cmd && e.isShiftPressed || k == Key.Y && cmd -> { change(FoxTrap.redo(now)); true }
            k == Key.Z && cmd || k == Key.U || k == Key.Backspace -> { change(FoxTrap.undo(now)); true }
            k == Key.R -> { change(FoxTrap.restart(now)); true }
            k == Key.H -> { askHint(); true }
            k == Key.Escape && (hint != null || aim >= 0) -> { hint = null; aim = -1; true }
            else -> false
        }
    }) { low ->
        GameTable(
            ratio = { _ -> FoxTrapGeo.ratio(now.w, now.h) }, side = if (low) 290.dp else 300.dp,
            top = { m, _ ->
                PuzzleTop(m, if (endless) "${FoxTrap.Grades[now.grade]}" + (if (now.done > 0) "  ·  ${now.done} trapped" else "") else (if (state.dailyModeActive) "Today's meadow" else "Level ${now.level}") + "  ·  ${FoxTrap.Brains[now.brain]}",
                    when { finished -> "Trapped!  ·  ${FoxTrap.fences(now)} fences"; away -> "The fox got away"; else -> "Fences ${FoxTrap.fences(now)}  ·  par ${now.par}" }, null, { options = true; store.playTap() }) {
                    val stars = FoxTrap.stars(now)
                    Canvas(Modifier.size(70.dp, 26.dp).semantics { contentDescription = "$stars stars if you trap it now" }) { for (i in 0..2) foxTrapStar(Offset(size.width * (.17f + .33f * i), size.height * .52f), size.height * .46f, i < stars) }
                }
            },
            tools = { m, wide ->
                val shown = hint ?: if (away) LogicHint("The fox slipped out through a gap. Undo your last fence and close its way sooner.", emptySet(), wrong = true) else null
                HintOver(shown?.words, if (shown?.wrong == true) "Undo" else "Show me", { if (hint == null && away) change(FoxTrap.undo(now)) else follow() }, { hint = null; if (away) change(FoxTrap.restart(now)) }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        FoxTrapMeter(FoxTrap.fences(now), now.par, if (low) 46.dp else 54.dp)
                        PuzzleTools(Modifier.fillMaxWidth(), wide, low, if (now.log.canUndo && !finished) ({ change(FoxTrap.undo(now)) }) else null, if (now.log.canRedo && !finished) ({ change(FoxTrap.redo(now)) }) else null, buildList {
                            add(PuzzleTool(Icons.Rounded.RestartAlt, "Restart", ready = !finished && now.cells != now.start) { change(FoxTrap.restart(now)) })
                            add(PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !finished && !thinking && hint == null && !away) { askHint() }); if (!state.dailyModeActive) add(endlessTool(store, game.id, endless, !finished))
                        })
                    }
                }
            }
        ) { _ ->
            val putNow by rememberUpdatedState(::put); val nowState by rememberUpdatedState(now)
            val view = FoxTrapView(now, foxFrom, facing, { hop.value }, { rise.value }, { glow.value }, { dash.value }, { joy.value }, { bump.value }, dropped, { drop.value }, sniff, hint, aim)
            FoxTrapBoard(view, Modifier.fillMaxSize().onSizeChanged { boardW = it.width.toFloat() }.semantics { contentDescription = foxTrapSay(now) }
                .pointerInput(session) {
                    awaitEachGesture {
                        val down = awaitFirstDown(); down.consume(); val s = nowState; val g = FoxTrapGeo(size.width.toFloat(), s.w, s.h)
                        val i = g.cellAt(down.position) ?: return@awaitEachGesture
                        aim = i
                        val at = try {
                            while (true) {
                                val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                                c.consume()
                                aim = g.cellAt(c.position) ?: -1
                                if (!c.pressed) break
                            }
                            aim
                        } finally {
                            aim = -1
                        }
                        if (at >= 0) putNow(at)
                    }
                })
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
        }
        OptionsSheet(options, "Options", { options = false }) {
            if (endless) ChoiceRow("How hard?", "Starts a new meadow", FoxTrap.Grades, foxTrapGrade(prefs)) { prefs.set("grade", it); options = false; if (!finished) scope.launch { finished = true; next(now.done, now.points) } }
            else Text("Tap a hex to put a fence there. The fox hops after every fence. Shut it in before it reaches the edge.", color = Look.InkSoft)
        }
    }
}

/** How many fences keep three, two or one star: a twig with acorns and a little fence riding along it. */
@Composable
private fun FoxTrapMeter(fences: Int, par: Int, height: Dp) {
    val ink = rememberPuzzleInk(); val two = par + 2; val end = two + 3
    val shownFences by animateFloatAsState(fences.toFloat(), spring(dampingRatio = .7f, stiffness = 300f))
    Surface(Modifier.fillMaxWidth().height(height).semantics { contentDescription = "$fences fences. Par is $par: up to $par fences gives three stars, up to $two gives two." }, shape = RoundedCornerShape(22.dp), color = Look.Cream, shadowElevation = 6.dp) {
        Canvas(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            val y = size.height * .55f; val w = size.width; val th = size.height * .16f
            fun x(m: Float) = w * (m / end).coerceIn(0f, 1f)
            val zones = listOf(0f to par + .5f, par + .5f to two + .5f, two + .5f to end.toFloat())
            val tones = listOf(Color(0xFF9BD36A), Color(0xFFD7D2E0), Color(0xFFE2A577))
            for ((i, z) in zones.withIndex()) drawRoundRect(tones[i].copy(alpha = if (Look.dark) .75f else 1f), Offset(x(z.first), y - th / 2), Size(x(z.second) - x(z.first), th), CornerRadius(th / 2))
            for ((i, z) in zones.withIndex()) { val c = (x(z.first) + x(z.second)) / 2; val r = size.height * .13f; for (k in 0 until 3 - i) foxTrapStar(Offset(c + (k - (2 - i) / 2f) * r * 2.1f, size.height * .22f), r, true) }
            with(ink) { word("par $par", Offset(x(par + .5f), size.height * .86f), size.height * .19f, Look.InkSoft, FontWeight.Bold) }
            val mx = x(shownFences); val bw = size.height * .62f; val bh = size.height * .40f
            drawRoundRect(Color.Black.copy(alpha = .18f), Offset(mx - bw / 2 + 2f, y - bh / 2 + 3f), Size(bw, bh), CornerRadius(bh * .3f))
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFC98A4E), Color(0xFF8A5528)), y - bh / 2, y + bh / 2), Offset(mx - bw / 2, y - bh / 2), Size(bw, bh), CornerRadius(bh * .3f))
            with(ink) { word("$fences", Offset(mx, y), bh * .64f, Color.White, FontWeight.Black) }
        }
    }
}

private fun foxTrapSay(s: FoxTrapState): String {
    val f = FoxTrap.fox(s); val x = f % s.w + 1; val y = f / s.w + 1
    return "Fox meadow, ${s.w} by ${s.h} hexes. The fox is in row $y, place $x. ${FoxTrap.fences(s)} fences, par ${s.par}." + when (FoxTrap.status(s)) { FoxTrap.TRAPPED -> " The fox is trapped."; FoxTrap.AWAY -> " The fox got away."; else -> "" }
}

// ==================== THE MEADOW ====================

/** Where things are on a meadow [w] pixels wide: one hex has radius [r]; odd rows sit half a hex to the right. */
private class FoxTrapGeo(val w: Float, val cols: Int, val rows: Int) {
    val r = w / units(cols); val o = Offset(RIM * r, RIM * r)
    fun centre(i: Int): Offset { val x = i % cols; val y = i / cols; return Offset(o.x + S3 * r * (x + .5f + if (y % 2 == 1) .5f else 0f), o.y + r + y * 1.5f * r) }
    /** A place between hexes, for pictures: column [x] and row [y] may be fractions. */
    fun at(x: Float, y: Float): Offset { val a = kotlin.math.floor(y).toInt(); val f = y - a; val shift = (if (a % 2 == 1) .5f else 0f) * (1 - f) + (if ((a + 1) % 2 == 1) .5f else 0f) * f; return Offset(o.x + S3 * r * (x + .5f + shift), o.y + r + y * 1.5f * r) }
    /** The hex nearest to [p], forgiving a near miss; null well outside the meadow. */
    fun cellAt(p: Offset): Int? { var best: Int? = null; var near = r * 1.15f; for (i in 0 until cols * rows) { val d = (centre(i) - p).getDistance(); if (d < near) { near = d; best = i } }; return best }
    companion object {
        const val RIM = .62f; const val S3 = 1.7320508f
        fun units(cols: Int) = (cols + .5f) * S3 + 2 * RIM
        fun ratio(cols: Int, rows: Int) = units(cols) / ((rows - 1) * 1.5f + 2f + 2 * RIM + .2f)
    }
}

private val FoxTrapSparks = listOf(Color(0xFFFFE27A), Color(0xFFFFB0C8), Color(0xFFFFFFFF), Color(0xFFB8F08A))
private val FoxTrapDust = Color(0xFFD9B98A)

private object FoxTrapTone {
    val grass get() = if (Look.dark) listOf(Color(0xFF5E9A6A), Color(0xFF3C7451), Color(0xFF285640)) else listOf(Color(0xFFB4E27C), Color(0xFF7CC459), Color(0xFF4F9A3F))
    val meadowEdge get() = if (Look.dark) listOf(Color(0xFF7FA673), Color(0xFF557F54), Color(0xFF3A5E40)) else listOf(Color(0xFFE2EC93), Color(0xFFB9D667), Color(0xFF86AD45))
    val soil get() = if (Look.dark) Color(0xFF3B2A2A) else Color(0xFF8A5E3B)
    val soilLow get() = if (Look.dark) Color(0xFF261A1C) else Color(0xFF5E3B22)
    val hedge get() = if (Look.dark) listOf(Color(0xFF2F5B4A), Color(0xFF214437), Color(0xFF173126)) else listOf(Color(0xFF5FA65A), Color(0xFF3E8445), Color(0xFF2A6236))
    val blade get() = if (Look.dark) Color(0xFF214D38) else Color(0xFF3E8A36)
    val rock = listOf(Color(0xFFD9D4CC), Color(0xFFA8A097), Color(0xFF6E665F))
    val moss get() = if (Look.dark) Color(0xFF4E8A5E) else Color(0xFF8CC65A)
    val wood = listOf(Color(0xFFF0C48A), Color(0xFFC98A4E), Color(0xFF7E4A22))
}

private fun hexPath(c: Offset, r: Float, into: Path = Path()): Path = into.apply { for (k in 0 until 6) { val a = (-90f + 60f * k) * PI.toFloat() / 180f; val x = c.x + r * cos(a); val y = c.y + r * sin(a); if (k == 0) moveTo(x, y) else lineTo(x, y) }; close() }

/** The hedge around the meadow and every turf hex with its flowers. Drawn once per board and colour. */
private fun DrawScope.foxTrapMeadow(cols: Int, rows: Int, seed: Int) {
    val g = FoxTrapGeo(size.width, cols, rows); val r = g.r; val hedge = FoxTrapTone.hedge; val round = CornerRadius(r * 1.4f)
    for (i in 3 downTo 1) drawRoundRect(Color.Black.copy(alpha = .07f), Offset(r * .05f * i, r * .16f * i), size, round)
    drawRoundRect(hedge[2], Offset(0f, r * .12f), size, round)
    drawRoundRect(Brush.linearGradient(listOf(hedge[0], hedge[1], hedge[2]), Offset.Zero, Offset(size.width, size.height)), Offset.Zero, size, round)
    // Leafy bumps all round the hedge, lit from the upper left.
    val rnd = Random(7); val step = r * .55f
    fun bump(p: Offset) { val k = rnd.nextFloat(); drawCircle(hedge[2].copy(alpha = .55f), r * (.30f + .1f * k), p + Offset(r * .05f, r * .08f)); drawCircle(lerp(hedge[0], hedge[1], k), r * (.28f + .1f * k), p); drawCircle(Color.White.copy(alpha = if (Look.dark) .06f else .16f), r * .12f, p - Offset(r * .09f, r * .1f)) }
    var x = r * .4f; while (x < size.width - r * .3f) { bump(Offset(x, r * .30f)); bump(Offset(x + step * .5f, size.height - r * .32f)); x += step }
    var y = r * .5f; while (y < size.height - r * .4f) { bump(Offset(r * .30f, y)); bump(Offset(size.width - r * .30f, y + step * .5f)); y += step }
    val bed = Offset(r * .42f, r * .42f); val bedSize = Size(size.width - r * .84f, size.height - r * .84f)
    drawRoundRect(Brush.verticalGradient(listOf(FoxTrapTone.soilLow, FoxTrapTone.soil), bed.y, bed.y + bedSize.height), bed, bedSize, CornerRadius(r * .9f))
    drawInnerShade(bed, bedSize, r * .9f, r * .5f)
    val p = Path(); val f = Random(seed)
    for (i in 0 until cols * rows) {
        val c = g.centre(i); val edge = i % cols == 0 || i / cols == 0 || i % cols == cols - 1 || i / cols == rows - 1; val tone = if (edge) FoxTrapTone.meadowEdge else FoxTrapTone.grass
        val rr = r * .93f
        hexPath(c + Offset(0f, r * .15f), rr, p.also { it.reset() }); drawPath(p, FoxTrapTone.soilLow)
        hexPath(c + Offset(0f, r * .08f), rr, p.also { it.reset() }); drawPath(p, lerp(tone[2], FoxTrapTone.soil, .35f))
        hexPath(c, rr, p.also { it.reset() }); drawPath(p, Brush.linearGradient(listOf(tone[0], tone[1], tone[2]), c - Offset(rr * .7f, rr * .8f), c + Offset(rr * .7f, rr * .9f)))
        drawPath(p, Color.White.copy(alpha = if (Look.dark) .10f else .30f), style = Stroke(r * .05f))
        // A few blades of grass, and on some hexes a flower.
        repeat(4) { val a = c + Offset((f.nextFloat() - .5f) * rr * 1.1f, (f.nextFloat() - .3f) * rr * .9f); drawLine(FoxTrapTone.blade.copy(alpha = .55f), a, a + Offset((f.nextFloat() - .5f) * r * .12f, -r * (.12f + f.nextFloat() * .1f)), r * .035f, StrokeCap.Round) }
        if (f.nextFloat() < .16f) foxTrapFlower(c + Offset((f.nextFloat() - .5f) * rr * .8f, (f.nextFloat() - .5f) * rr * .6f), r * .14f, f.nextInt(3))
    }
}

private fun DrawScope.foxTrapFlower(c: Offset, s: Float, kind: Int) {
    val petal = listOf(Color.White, Color(0xFFFFC2D4), Color(0xFFBFD8FF))[kind]
    for (k in 0 until 5) { val a = k * 72f * PI.toFloat() / 180f; drawCircle(petal, s * .42f, c + Offset(cos(a), sin(a)) * (s * .5f)) }
    drawCircle(Color(0xFFFFC93C), s * .34f, c)
}

/** A mossy boulder that was there from the start. */
private fun DrawScope.foxTrapRock(c: Offset, r: Float, seed: Int, alpha: Float = 1f) {
    val t = FoxTrapTone.rock; val k = Random(seed).nextFloat()
    drawOval(Color.Black.copy(alpha = .26f * alpha), Offset(c.x - r * .62f, c.y + r * .12f), Size(r * 1.24f, r * .5f))
    val body = Path().apply { moveTo(c.x - r * .6f, c.y + r * .3f); cubicTo(c.x - r * .72f, c.y - r * .25f, c.x - r * .3f, c.y - r * (.7f + .1f * k), c.x + r * .05f, c.y - r * .62f); cubicTo(c.x + r * .5f, c.y - r * .58f, c.x + r * .72f, c.y - r * .1f, c.x + r * .6f, c.y + r * .3f); close() }
    drawPath(body, Brush.linearGradient(listOf(t[0], t[1], t[2]), c - Offset(r * .5f, r * .6f), c + Offset(r * .5f, r * .4f)), alpha = alpha)
    drawPath(body, t[2].copy(alpha = .5f * alpha), style = Stroke(r * .04f))
    drawOval(Color.White.copy(alpha = .45f * alpha), Offset(c.x - r * .38f, c.y - r * .5f), Size(r * .32f, r * .16f))
    drawOval(FoxTrapTone.moss.copy(alpha = .9f * alpha), Offset(c.x - r * .05f, c.y - r * .66f), Size(r * .5f, r * .2f))
    drawLine(t[2].copy(alpha = .5f * alpha), c + Offset(r * .1f, -r * .2f), c + Offset(r * .28f, r * .12f), r * .03f, StrokeCap.Round)
}

/** A short wooden fence across a hex: two posts and two rails. [drop] 0..1 brings it down from above. */
private fun DrawScope.foxTrapFence(c: Offset, r: Float, drop: Float = 1f, alpha: Float = 1f) {
    val t = FoxTrapTone.wood; val fall = (1f - drop) * -r * 1.4f; val p = c + Offset(0f, fall)
    drawOval(Color.Black.copy(alpha = .24f * alpha * drop.coerceIn(0f, 1f)), Offset(c.x - r * .62f, c.y + r * .14f), Size(r * 1.24f, r * .36f))
    val left = p + Offset(-r * .42f, 0f); val right = p + Offset(r * .42f, 0f)
    for (rail in listOf(-.30f, .04f)) {
        val a = left + Offset(-r * .1f, r * rail); val b = right + Offset(r * .1f, r * rail)
        drawLine(t[2].copy(alpha = alpha), a + Offset(0f, r * .05f), b + Offset(0f, r * .05f), r * .15f, StrokeCap.Round)
        drawLine(t[1].copy(alpha = alpha), a, b, r * .13f, StrokeCap.Round); drawLine(t[0].copy(alpha = .8f * alpha), a - Offset(0f, r * .03f), b - Offset(0f, r * .03f), r * .04f, StrokeCap.Round)
    }
    for (post in listOf(left, right, p)) {
        val top = post + Offset(0f, -r * .62f); val w = r * .17f; val h = r * .82f
        val shape = Path().apply { moveTo(top.x - w / 2, top.y + w * .5f); lineTo(top.x, top.y); lineTo(top.x + w / 2, top.y + w * .5f); lineTo(top.x + w / 2, top.y + h); lineTo(top.x - w / 2, top.y + h); close() }
        drawPath(shape, Brush.horizontalGradient(listOf(t[0], t[1], t[2]), top.x - w / 2, top.x + w / 2), alpha = alpha)
        drawPath(shape, t[2].copy(alpha = .6f * alpha), style = Stroke(r * .025f))
    }
}

/**
 * The fox. [pose]: 0 sitting, 1 hopping (stretched by [k]), 2 sniffing, 3 curled up asleep, 4 running off.
 * [face] is 1 when it looks right and -1 when it looks left. [t] keeps the tail and ears alive.
 */
internal fun DrawScope.foxTrapFox(c: Offset, r: Float, face: Float, pose: Int, k: Float = 0f, t: Float = 0f) {
    val orange = listOf(Color(0xFFFFA351), Color(0xFFF07A2A), Color(0xFFB9501A)); val cream = Color(0xFFFFF4E4); val dark = Color(0xFF3A2228)
    drawOval(Color.Black.copy(alpha = .25f), Offset(c.x - r * .55f, c.y + r * .26f), Size(r * 1.1f, r * .3f))
    scale(face, 1f, c) {
        if (pose == 3) {
            // Curled up in a ring, tail over the nose.
            val body = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c.x - r * .62f, c.y - r * .28f, c.x + r * .62f, c.y + r * .36f)) }
            drawPath(body, Brush.linearGradient(listOf(orange[0], orange[1], orange[2]), c - Offset(r * .5f, r * .4f), c + Offset(r * .5f, r * .4f)))
            val head = c + Offset(r * .26f, -r * .06f)
            drawCircle(orange[0], r * .3f, head)
            for (s in listOf(-1f, 1f)) { val e = head + Offset(s * r * .17f, -r * .2f); drawPath(Path().apply { moveTo(e.x - r * .1f, e.y + r * .04f); lineTo(e.x + s * r * .04f, e.y - r * .2f); lineTo(e.x + r * .1f, e.y + r * .05f); close() }, orange[1]) }
            for (s in listOf(-1f, 1f)) drawArc(dark, 20f, 140f, false, head + Offset(s * r * .11f - r * .06f, -r * .05f), Size(r * .12f, r * .08f), style = Stroke(r * .035f, cap = StrokeCap.Round))
            val tail = Path().apply { moveTo(c.x - r * .55f, c.y + r * .1f); cubicTo(c.x - r * .7f, c.y + r * .5f, c.x + r * .2f, c.y + r * .55f, c.x + r * .62f, c.y + r * .18f); cubicTo(c.x + r * .3f, c.y + r * .3f, c.x - r * .2f, c.y + r * .32f, c.x - r * .55f, c.y + r * .1f); close() }
            drawPath(tail, orange[1]); drawCircle(cream, r * .12f, c + Offset(r * .6f, r * .2f))
            drawCircle(cream.copy(alpha = .9f), r * .07f, head + Offset(r * .2f, r * .1f))
            return@scale
        }
        val stretch = if (pose == 1 || pose == 4) sin(k * PI.toFloat()) else 0f
        val lift = stretch * r * .32f; val base = c + Offset(0f, -lift)
        // Tail first, behind the body, swishing.
        val swish = sin(t * 2.4f) * .18f + if (pose == 4) .5f else 0f
        val tb = base + Offset(-r * .28f, r * .12f); val tipAt = tb + Offset(-r * (.62f + .2f * stretch), -r * (.42f - swish * 1.2f))
        val tail = Path().apply { moveTo(tb.x, tb.y - r * .12f); cubicTo(tb.x - r * .3f, tb.y - r * .45f, tipAt.x - r * .2f, tipAt.y - r * .2f, tipAt.x, tipAt.y); cubicTo(tipAt.x + r * .25f, tipAt.y + r * .3f, tb.x - r * .1f, tb.y + r * .2f, tb.x + r * .05f, tb.y + r * .1f); close() }
        drawPath(tail, Brush.linearGradient(listOf(orange[0], orange[2]), tb, tipAt))
        drawCircle(cream, r * .13f, tipAt + Offset(r * .04f, r * .02f))
        // Body.
        val body = Path().apply { moveTo(base.x - r * .3f, base.y + r * .28f); cubicTo(base.x - r * (.42f + .15f * stretch), base.y - r * .05f, base.x - r * .15f, base.y - r * .42f, base.x + r * .1f, base.y - r * .36f); cubicTo(base.x + r * .36f, base.y - r * .3f, base.x + r * .36f, base.y + r * .05f, base.x + r * .26f, base.y + r * .28f); close() }
        drawPath(body, Brush.linearGradient(listOf(orange[0], orange[1], orange[2]), base - Offset(r * .3f, r * .4f), base + Offset(r * .3f, r * .3f)))
        drawOval(cream, Offset(base.x - r * .02f, base.y - r * .2f), Size(r * .26f, r * .4f))
        // Paws with dark socks.
        val legs = if (pose == 1 || pose == 4) listOf(-.22f - .1f * stretch, .2f + .1f * stretch) else listOf(-.12f, .14f)
        for (lx in legs) { drawRoundRect(dark, Offset(base.x + r * lx - r * .07f, base.y + r * .14f + lift * .4f), Size(r * .14f, r * .18f), CornerRadius(r * .06f)) }
        // Head, a little down when sniffing.
        val head = base + Offset(r * .16f, if (pose == 2) -r * .22f else -r * .5f) + Offset(0f, if (pose == 2) sin(t * 9f) * r * .02f else 0f)
        for (s in listOf(-1f, 1f)) {
            val e = head + Offset(s * r * .17f - r * .02f, -r * .2f); val flick = if (s > 0) sin(t * 1.7f).let { if (it > .96f) r * .05f else 0f } else 0f
            val ear = Path().apply { moveTo(e.x - r * .12f, e.y + r * .06f); lineTo(e.x + s * r * .03f, e.y - r * .26f + flick); lineTo(e.x + r * .12f, e.y + r * .07f); close() }
            drawPath(ear, orange[1]); drawPath(Path().apply { moveTo(e.x - r * .06f, e.y + r * .03f); lineTo(e.x + s * r * .02f, e.y - r * .15f + flick); lineTo(e.x + r * .06f, e.y + r * .04f); close() }, Color(0xFFFFC6B0))
            drawPath(Path().apply { moveTo(e.x - r * .04f + s * r * .01f, e.y - r * .17f + flick); lineTo(e.x + s * r * .03f, e.y - r * .26f + flick); lineTo(e.x + r * .05f + s * r * .01f, e.y - r * .17f + flick); close() }, dark)
        }
        val face = Path().apply { moveTo(head.x - r * .26f, head.y - r * .05f); cubicTo(head.x - r * .26f, head.y - r * .26f, head.x + r * .18f, head.y - r * .3f, head.x + r * .24f, head.y - r * .08f); lineTo(head.x + r * .42f, head.y + r * .06f); cubicTo(head.x + r * .3f, head.y + r * .2f, head.x - r * .1f, head.y + r * .22f, head.x - r * .26f, head.y - r * .05f); close() }
        drawPath(face, Brush.linearGradient(listOf(orange[0], orange[1]), head - Offset(r * .2f, r * .2f), head + Offset(r * .2f, r * .2f)))
        drawPath(Path().apply { moveTo(head.x - r * .02f, head.y + r * .02f); cubicTo(head.x + r * .1f, head.y + r * .16f, head.x + r * .32f, head.y + r * .14f, head.x + r * .42f, head.y + r * .06f); cubicTo(head.x + r * .28f, head.y + r * .22f, head.x - r * .04f, head.y + r * .22f, head.x - r * .12f, head.y + r * .1f); close() }, cream)
        drawCircle(dark, r * .055f, head + Offset(r * .42f, r * .05f))
        val blink = (t * .9f % 4f).let { if (it > 3.85f) .15f else 1f }
        val eye = head + Offset(r * .1f, -r * .07f)
        if (pose == 2) drawArc(dark, 200f, 140f, false, eye - Offset(r * .06f, r * .02f), Size(r * .12f, r * .08f), style = Stroke(r * .035f, cap = StrokeCap.Round))
        else { drawOval(dark, Offset(eye.x - r * .045f, eye.y - r * .065f * blink), Size(r * .09f, r * .13f * blink)); if (blink > .5f) drawCircle(Color.White, r * .02f, eye + Offset(-r * .012f, -r * .03f)) }
        drawCircle(Color(0xFFFF8F8F).copy(alpha = .35f), r * .05f, head + Offset(r * .02f, r * .08f))
        if (pose == 2) for (q in 0..2) { val a = head + Offset(r * (.55f + q * .12f), r * (.02f - q * .06f)); drawArc(Color.White.copy(alpha = .8f), -60f, 120f, false, a - Offset(r * .05f, r * .05f), Size(r * .1f, r * .1f), style = Stroke(r * .025f, cap = StrokeCap.Round)) }
    }
}

private fun DrawScope.foxTrapStar(c: Offset, r: Float, on: Boolean) {
    val p = Path(); for (i in 0 until 10) { val a = -PI / 2 + i * PI / 5; val q = if (i % 2 == 0) r else r * .46f; val x = c.x + (q * cos(a)).toFloat(); val y = c.y + (q * sin(a)).toFloat(); if (i == 0) p.moveTo(x, y) else p.lineTo(x, y) }; p.close()
    if (on) { drawPath(p, Color(0xFFB9781F), alpha = .9f); translate(0f, -r * .08f) { drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFFE58A), Color(0xFFFFB531)), c.y - r, c.y + r)) } }
    else drawPath(p, Look.InkSoft.copy(alpha = .28f))
}

private class FoxTrapView(
    val s: FoxTrapState, val foxFrom: Int, val facing: Float, val hop: () -> Float, val rise: () -> Float, val glow: () -> Float, val dash: () -> Float, val joy: () -> Float, val bump: () -> Float,
    val dropped: Int, val drop: () -> Float, val sniff: Boolean, val hint: LogicHint?, val aim: Int
)

@Composable
private fun FoxTrapBoard(v: FoxTrapView, modifier: Modifier) {
    val s = v.s; val dark = Look.dark
    key(dark, s.start, s.w) { Canvas(Modifier.fillMaxSize().drawWithCache { onDrawBehind { foxTrapMeadow(s.w, s.h, s.seed) } }) { } }
    // The tail and ears move gently for a few seconds after anything happens, then rest.
    val life = remember { Animatable(0f) }
    LaunchedEffect(s.cells, v.hint) { life.snapTo(life.value % 100f); life.animateTo(life.value + 9f, tween(9000, easing = LinearEasing)) }
    Canvas(modifier) {
        val g = FoxTrapGeo(size.width, s.w, s.h); val r = g.r; val rise = v.rise(); val h = v.hint; val n = s.w * s.h; val t = life.value
        val path = Path()
        if (v.aim >= 0 && FoxTrap.free(s, v.aim)) { hexPath(g.centre(v.aim), r * .9f, path); drawPath(path, Color.White.copy(alpha = .35f)); foxTrapFence(g.centre(v.aim), r, 1f, .45f) }
        if (h != null) {
            // Paw prints along the fox's way out, and the hex to fence glowing.
            for ((k, c) in h.because.withIndex()) { val p = g.centre(c); val a = (.35f + .5f * v.glow()); rotate(if (k % 2 == 0) -12f else 12f, p) { for (q in listOf(-1f, 1f)) drawOval(Color(0xFF5A3A28).copy(alpha = a * .55f), Offset(p.x + q * r * .1f - r * .05f, p.y - r * .2f), Size(r * .1f, r * .12f)); drawOval(Color(0xFF5A3A28).copy(alpha = a * .55f), Offset(p.x - r * .12f, p.y - r * .06f), Size(r * .24f, r * .2f)) } }
            if (!h.wrong) for (c in h.at) { hexPath(g.centre(c), r * .92f, path.also { it.reset() }); drawPath(path, Color(0xFFFFE08A).copy(alpha = .35f + .4f * v.glow())); drawPath(path, Color.White.copy(alpha = .8f * v.glow()), style = Stroke(r * .08f)); foxTrapFence(g.centre(c), r, 1f, .35f + .3f * v.glow()) }
        }
        // Rocks, fences and the fox, back rows first so nearer things stand in front.
        val fox = FoxTrap.fox(s); val status = FoxTrap.status(s); val hop = v.hop()
        if (status != FoxTrap.AWAY && rise > .5f) { val at = if (hop < 1f) v.foxFrom else fox; hexPath(g.centre(at), r * .9f, path.also { it.reset() }); drawPath(path, Color(0xFFFFC27A).copy(alpha = .45f * hop.coerceIn(0f, 1f).let { if (at == fox) it else 1f - it })); drawPath(path, Color(0xFFFFE6B8).copy(alpha = .7f), style = Stroke(r * .07f)) }
        val foxRow = if (hop < 1f) maxOf(v.foxFrom / s.w, fox / s.w) else fox / s.w
        for (row in 0 until s.h) {
            for (x in 0 until s.w) {
                val i = row * s.w + x; val c = g.centre(i); val enter = smooth(rise, (row + x) * .018f, .4f + (row + x) * .018f); if (enter <= 0f) continue
                val joyHop = if (v.joy() > 0f && s.cells[i] == FoxTrap.FENCE) sin(smooth(v.joy(), (row + x) * .02f, .35f + (row + x) * .02f) * PI.toFloat()) * r * .22f else 0f
                when (s.cells[i]) {
                    FoxTrap.ROCK -> foxTrapRock(c + Offset(0f, (1f - enter) * -r * .6f), r, i, enter)
                    FoxTrap.FENCE -> foxTrapFence(c - Offset(0f, joyHop), r * 1.12f, if (i == v.dropped) v.drop() else 1f)
                }
            }
            if (row == foxRow) {
                val from = g.centre(v.foxFrom); val to = g.centre(fox); val k = if (v.foxFrom == fox) 1f else hop
                var p = from + (to - from) * k; val shake = v.bump() * sin(v.bump() * 22f) * r * .05f
                val enter = smooth(rise, .3f, .8f)
                if (status == FoxTrap.AWAY && hop >= 1f) {
                    // Off it runs, past the hedge, and fades.
                    val out = (to - g.centre(g.cols * (g.rows / 2) + g.cols / 2)).let { d -> d / d.getDistance().coerceAtLeast(1f) }
                    val d = v.dash(); p = to + out * (d * r * 3.2f)
                    if (d < .98f) translate(0f, 0f) { foxTrapFoxFaded(p, r, if (out.x >= 0f) 1f else -1f, d) }
                } else {
                    val pose = when { status == FoxTrap.TRAPPED -> 3; k < 1f -> 1; v.sniff -> 2; else -> 0 }
                    translate(shake, (1f - enter) * -r) { foxTrapFox(p + Offset(0f, -r * .2f), r * 1.62f, v.facing, pose, k, t) }
                    if (status == FoxTrap.TRAPPED) for (q in 0..2) { val z = ((t * .5f + q / 3f) % 1f); drawCircle(Color.White.copy(alpha = (1f - z) * .8f), r * (.05f + .05f * z), p + Offset(r * (.5f + z * .4f), -r * (.4f + z * .9f))) }
                }
            }
        }
    }
}

private fun DrawScope.foxTrapFoxFaded(p: Offset, r: Float, face: Float, d: Float) {
    val a = (1f - d).coerceIn(0f, 1f)
    drawContext.canvas.saveLayer(androidx.compose.ui.geometry.Rect(p.x - r * 3, p.y - r * 3, p.x + r * 3, p.y + r * 3), androidx.compose.ui.graphics.Paint().apply { alpha = a })
    foxTrapFox(p + Offset(0f, -r * .2f), r * 1.62f, face, 4, (d * 4f) % 1f, d * 6f); drawContext.canvas.restore()
}

// ==================== COVER AND GUIDE ====================

/** A small meadow: [rows] strings of '.' grass, 'r' rock, 'f' fence, 'x' the fox. Odd rows sit half a hex right. */
private fun DrawScope.foxTrapMini(rows: List<String>, box: Size, o: Offset, fox: Offset? = null, face: Float = 1f, pose: Int = 0, k: Float = 0f, t: Float = 0f, drops: Map<Pair<Int, Int>, Float> = emptyMap(), glowAt: Pair<Int, Int>? = null): FoxTrapGeo {
    val cols = rows.maxOf { it.length }; val g = FoxTrapGeo(box.width, cols, rows.size)
    translate(o.x, o.y) {
    val old = drawContext.size; drawContext.size = box; foxTrapMeadow(cols, rows.size, 5); drawContext.size = old
    if (glowAt != null) { val p = hexPath(g.centre(glowAt.second * cols + glowAt.first), g.r * .9f); drawPath(p, Color(0xFFFFE08A).copy(alpha = .6f)) }
    for ((y, line) in rows.withIndex()) {
        for ((x, ch) in line.withIndex()) { val c = g.centre(y * cols + x); if (ch == 'r') foxTrapRock(c, g.r, x * 7 + y); if (ch == 'f') foxTrapFence(c, g.r, drops[x to y] ?: 1f) }
    }
    if (fox != null) foxTrapFox(g.at(fox.x, fox.y) + Offset(0f, -g.r * .15f), g.r * 1.5f, face, pose, k, t)
    }
    return g
}
private fun DrawScope.foxTrapBox(cols: Int, rows: Int): Pair<Size, Offset> { val ratio = FoxTrapGeo.ratio(cols, rows); val w = minOf(size.width * .82f, size.height * .68f * ratio); val s = Size(w, w / ratio); return s to Offset((size.width - s.width) / 2, size.height * .05f + (size.height * .68f - s.height) / 2) }
private fun DrawScope.foxTrapCaption(ink: PuzzleInk, text: String) { val c = Offset(size.width / 2, size.height * .88f); drawRoundRect(Look.Cream, c - Offset(size.width * .32f, size.height * .06f), Size(size.width * .64f, size.height * .12f), CornerRadius(size.height * .06f)); with(ink) { word(text, c, size.height * .055f, Look.Ink, FontWeight.Black) } }

internal val FoxTrapCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val rows = listOf(".f.r.", "f...f", ".f.f.", "..r..")
    val ratio = FoxTrapGeo.ratio(5, 4); val w = minOf(size.width * .86f, size.height * .86f * ratio); val box = Size(w, w / ratio)
    foxTrapMini(rows, box, Offset((size.width - w) / 2, (size.height - box.height) / 2), Offset(2f, 1f), 1f, 0, 0f, 1.2f)
}

internal val FoxTrapGuide = listOf(
    GuidePage("A fence each turn", "Tap a hex to put up a fence. Then the fox hops one hex towards the edge.", 4f) { t, m ->
        val rows = listOf(".....", ".....", ".....", "....."); val (box, o) = foxTrapBox(5, 4)
        val fence = smooth(t, .9f, 1.3f); val hopK = smooth(t, 1.6f, 2.0f)
        val shown = if (t > .9f) rows.mapIndexed { y, l -> if (y == 1) l.substring(0, 3) + "f" + l.substring(4) else l } else rows
        foxTrapMini(shown, box, o, Offset(2f - hopK, 1f + hopK), if (hopK > 0f) -1f else 1f, if (hopK in .01f..0.99f) 1 else 0, hopK, t, mapOf((3 to 1) to fence))
        val g = FoxTrapGeo(box.width, 5, 4); if (t < 1.2f) drawFinger(o + g.centre(1 * 5 + 3) + Offset(g.r * .2f, g.r * .4f), g.r * 1.4f, 1f - smooth(t, 1.0f, 1.2f), t in .6f..1.0f)
        foxTrapCaption(PuzzleInk(m), if (hopK > .5f) "the fox hops" else "put a fence")
    },
    GuidePage("Shut every way out", "When the fox can't reach the edge any more, it curls up and you win.", 4f) { t, m ->
        val rows = listOf(".fff.", "f..f.", ".fff.", "....."); val (box, o) = foxTrapBox(5, 4); val last = smooth(t, 1.0f, 1.4f)
        val shown = if (t > 1f) listOf(".fff.", "f.ff.", ".fff.", ".....") else rows
        val g = foxTrapMini(shown, box, o, Offset(1f, 1f), 1f, if (t > 1.6f) 3 else 0, 0f, t, mapOf((2 to 1) to last))
        if (t < 1.2f) drawFinger(o + g.centre(1 * 5 + 2) + Offset(g.r * .2f, g.r * .4f), g.r * 1.4f, 1f - smooth(t, 1.0f, 1.2f), t in .6f..1.0f)
        foxTrapCaption(PuzzleInk(m), if (t > 1.6f) "trapped!" else "close the ring")
    },
    GuidePage("Foxes get smarter", "A dozy fox stops to sniff flowers. Later foxes are quick and pick the way that is hardest to block.", 4.4f) { t, m ->
        val rows = listOf("..r..", ".r...", "....r", "r...."); val (box, o) = foxTrapBox(5, 4)
        val sniffing = t < 2.2f; val run = smooth(t, 2.4f, 2.8f) + smooth(t, 3.2f, 3.6f)
        foxTrapMini(rows, box, o, Offset(2f + run, 2f - run.coerceAtMost(1f)), 1f, if (sniffing) 2 else 1, (run % 1f), t * 2)
        foxTrapCaption(PuzzleInk(m), if (sniffing) "dozy fox" else "quick fox")
    },
    GuidePage("Beat the par", "Trap it with par fences or fewer for three stars. Undo and Hint are always there.", 3.6f) { t, m ->
        val (box, o) = foxTrapBox(5, 4); foxTrapMini(listOf(".ff..", "f..f.", ".ff.r", "....."), box, o, Offset(1f, 1f), 1f, 3, 0f, t)
        val c = Offset(size.width / 2, size.height * .88f); drawRoundRect(Look.Cream, c - Offset(size.width * .22f, size.height * .06f), Size(size.width * .44f, size.height * .12f), CornerRadius(size.height * .06f))
        val lit = (smooth(t, .4f, 2.2f) * 3.4f).toInt(); for (i in 0..2) foxTrapStar(Offset(size.width * (.38f + .12f * i), size.height * .88f), size.height * .05f, i < lit)
    }
)

/** The gold star of the par meters, shared by the newer logic puzzles. */
internal fun DrawScope.logic4ParStar(c: Offset, r: Float, on: Boolean = true) = foxTrapStar(c, r, on)
