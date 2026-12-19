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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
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
import com.topgames.core.games.Glacier
import com.topgames.core.games.GlacierState
import com.topgames.core.games.LogicHint
import com.topgames.core.games.levelSeed
import com.topgames.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

// Ice Slide: a penguin on a frozen lake. Every slide goes on until a rock, the shore or a snow patch stops it. Reach the fish in few slides.

@Composable
internal fun GlacierGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<GlacierState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.map.size == it.w * it.h && it.cells.size == 1 && it.cells[0] in it.map.indices }
        PreparePuzzle(session, saved, {
            if (endless) Glacier.new(level, Random.nextInt(1, Int.MAX_VALUE), true, glacierGrade(prefs)) else if (state.dailyModeActive) Glacier.new(level, currentEpochDay().toInt() * 47 + 97, grade = 2) else Glacier.new(level, levelSeed(level, 97))
        }) { GlacierTable(game, state, store, prefs, endless, it) }
    }
}
private fun glacierGrade(prefs: PuzzlePrefs) = prefs.number("grade", 1)

@Composable
private fun GlacierTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: GlacierState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val ahead = remember(session) { PuzzleAhead<GlacierState>(scope) }
    var now by remember(session) { mutableStateOf(first) }
    var finished by remember(session) { mutableStateOf(false) }; var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    var hint by remember(session) { mutableStateOf<LogicHint?>(null) }; var options by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var boardW by remember(session) { mutableStateOf(0f) }
    // The slide being shown: the squares passed, from where, and how it ends. The state already holds the result.
    var path by remember(session) { mutableStateOf<List<Int>>(emptyList()) }; var from by remember(session) { mutableStateOf(Glacier.at(first)) }; var how by remember(session) { mutableStateOf(Glacier.REST) }
    var facing by remember(session) { mutableStateOf(1f) }; var busy by remember(session) { mutableStateOf(false) }
    val go = remember(session) { Animatable(1f) }; val bonk = remember(session) { Animatable(0f) }; val splash = remember(session) { Animatable(0f) }
    val rise = remember(session) { Animatable(0f) }; val glow = remember(session) { Animatable(0f) }; val joy = remember(session) { Animatable(0f) }
    LaunchedEffect(session, now.map) { rise.snapTo(0f); rise.animateTo(1f, tween(800, easing = LinearEasing)) }
    LaunchedEffect(hint) { if (hint != null) while (true) { glow.animateTo(1f, tween(560)); glow.animateTo(.25f, tween(560)) } else glow.snapTo(0f) }
    fun prepareNext() { if (endless) { val g = glacierGrade(prefs); ahead.prepare(g) { Glacier.new(1, Random.nextInt(1, Int.MAX_VALUE), true, g) } } }
    LaunchedEffect(session) { prepareNext() }
    fun geo() = GlacierGeo(boardW, now.w, now.h)

    suspend fun next(done: Int, points: Int) {
        val g = glacierGrade(prefs); val f = ahead.take(g) { Glacier.new(1, Random.nextInt(1, Int.MAX_VALUE), true, g) }
        rise.animateTo(0f, tween(260)); now = f.copy(done = done, points = points); from = Glacier.at(now); path = emptyList(); joy.snapTo(0f); hint = null; finished = false
        store.playClip("board_slide.wav", gain = .45f); prepareNext()
    }
    fun finish() {
        if (finished) return
        finished = true; hint = null
        scope.launch {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress); store.playClip("pet_munch.wav", gain = .7f)
            launch { delay(260); store.playClip("pet_happy.wav", gain = .6f); for (k in 0..3) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 12)[k], .5f); delay(140) } }
            val g = geo(); sparks.burst(g.centre(Glacier.at(now)), Color(0xFF9FE6FF), g.u * 1.4f, 16, 1f)
            joy.animateTo(1f, tween(1300, easing = LinearEasing))
            val stars = Glacier.stars(now)
            if (endless) { val points = now.points + Glacier.score(now); store.updateVaultBestScore(game, points); cheer = if (stars == 3) "Fish in par!" else listOf("Yum!", "Lovely slide!", "Got it!").random(); delay(1200); cheer = null; next(now.done + 1, points) }
            else { delay(200); kept = false; store.recordVaultWin(game, Glacier.score(now), if (stars == 3) "Fish in par!" else "Fish caught!", stars) }
        }
    }
    LaunchedEffect(session) { if (Glacier.won(now)) { delay(900); finish() } }

    fun slide(d: Int) {
        if (finished || busy) return
        val r = Glacier.slide(now, d)
        if (r.path.isEmpty()) { // Pressed against a rock or the shore: a little wobble.
            scope.launch { bonk.snapTo(1f); bonk.animateTo(0f, tween(320)) }; store.playClip("glide_bonk.wav", -3, .3f); return
        }
        val before = now; from = Glacier.at(before); path = r.path; how = r.how; hint = null
        if (d == 1) facing = 1f else if (d == 3) facing = -1f
        now = Glacier.move(now, d); busy = true
        val n = r.path.size
        scope.launch {
            store.playClip("snake_slide.wav", Random.nextInt(-1, 2), .45f)
            go.snapTo(0f); go.animateTo(n.toFloat(), tween((n * 75 + 90).coerceAtMost(900), easing = androidx.compose.animation.core.FastOutSlowInEasing))
            when (r.how) {
                Glacier.SPLASH -> {
                    store.playClip("golf_splash.wav", gain = .7f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    splash.snapTo(0f); splash.animateTo(1f, tween(900, easing = LinearEasing)); path = emptyList(); splash.snapTo(0f)
                    store.playClip("pet_squeak.wav", gain = .5f); store.showToast("Splash! Back where you were. Holes don't count as a slide.")
                }
                Glacier.FISH_GOT -> finish()
                else -> {
                    if (r.why == Glacier.BY_SNOW) store.playClip("sand_brush_soft.wav", gain = .6f) else { store.playClip("glide_bonk.wav", gain = .45f); scope.launch { bonk.snapTo(1f); bonk.animateTo(0f, tween(380)) } }
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            }
            from = Glacier.at(now); path = emptyList(); busy = false
        }
    }
    fun change(to: GlacierState) { if (finished || busy || to == now) return; now = to; from = Glacier.at(now); path = emptyList(); hint = null; store.playClip("paper_swipe_brush.wav", gain = .4f) }
    fun askHint() {
        if (finished || busy) return
        scope.launch { val at = now; val h = withContext(Dispatchers.Default) { Glacier.hint(at) }; if (h != null && now == at && !finished) { hint = h; now = now.copy(hints = now.hints + 1); store.playClip("marimba_win_note.wav", -5, .5f) } }
    }
    fun follow() { val h = hint ?: return; hint = null; if (h.wrong) change(Glacier.undo(now)) else slide(h.put) }

    PuzzleRoom({ k, e ->
        val a = arrowOf(k); val cmd = e.isCtrlPressed || e.isMetaPressed
        when {
            options -> false
            a != null -> { slide(when { a.second < 0 -> 0; a.first > 0 -> 1; a.second > 0 -> 2; else -> 3 }); true }
            k == Key.Z && cmd && e.isShiftPressed || k == Key.Y && cmd -> { change(Glacier.redo(now)); true }
            k == Key.Z && cmd || k == Key.U || k == Key.Backspace -> { change(Glacier.undo(now)); true }
            k == Key.R -> { change(Glacier.restart(now)); true }
            k == Key.H -> { askHint(); true }
            k == Key.Escape && hint != null -> { hint = null; true }
            else -> false
        }
    }) { low ->
        GameTable(
            ratio = { _ -> GlacierGeo.ratio(now.w, now.h) }, side = if (low) 290.dp else 300.dp,
            top = { m, _ ->
                val stars = Glacier.stars(now)
                PuzzleTop(m, if (endless) "${Glacier.Grades[now.grade]}" + (if (now.done > 0) "  ·  ${now.done} fish" else "") else if (state.dailyModeActive) "Today's lake" else "Level ${now.level}  ·  ${Glacier.Grades[now.grade]}",
                    if (androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.25f) {
                        if (finished) "Caught in ${now.moves}" else "${now.moves} / ${now.par} par"
                    } else if (finished) "Fish caught in ${now.moves}!" else "Slides ${now.moves}  ·  par ${now.par}", null, { options = true; store.playTap() }) { GlacierStars(stars) }
            },
            tools = { m, wide ->
                HintOver(hint?.words, if (hint?.wrong == true) "Undo" else "Slide", ::follow, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        GlacierMeter(now.moves, now.par, if (low) 46.dp else 54.dp)
                        PuzzleTools(Modifier.fillMaxWidth(), wide, low, if (now.log.canUndo && !finished) ({ change(Glacier.undo(now)) }) else null, if (now.log.canRedo && !finished) ({ change(Glacier.redo(now)) }) else null, buildList {
                            add(PuzzleTool(Icons.Rounded.RestartAlt, "Restart", ready = !finished && Glacier.at(now) != now.start) { change(Glacier.restart(now)) })
                            add(PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !finished) { askHint() }); if (!state.dailyModeActive) add(endlessTool(store, game.id, endless, !finished))
                        })
                    }
                }
            }
        ) { _ ->
            val slideNow by rememberUpdatedState(::slide); val nowState by rememberUpdatedState(now)
            val view = GlacierView(now, from, path, how, facing, { go.value }, { bonk.value }, { splash.value }, { rise.value }, { glow.value }, { joy.value }, hint, busy)
            GlacierBoard(view, Modifier.fillMaxSize().onSizeChanged { boardW = it.width.toFloat() }.semantics { contentDescription = glacierSay(now) }
                .pointerInput(session) {
                    awaitEachGesture {
                        val down = awaitFirstDown(); down.consume(); val s = nowState; val g = GlacierGeo(size.width.toFloat(), s.w, s.h)
                        var last = down.position
                        while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull() ?: break; last = c.position; c.consume(); if (!c.pressed) break }
                        val dv = last - down.position
                        val d = if (dv.getDistance() > g.u * .35f) { if (abs(dv.x) > abs(dv.y)) (if (dv.x > 0) 1 else 3) else (if (dv.y > 0) 2 else 0) } else {
                            // A tap in line with the penguin slides towards it.
                            val i = g.at(down.position); val p = Glacier.at(s)
                            if (i == null || i == p) -1 else if (i / s.w == p / s.w) (if (i % s.w > p % s.w) 1 else 3) else if (i % s.w == p % s.w) (if (i / s.w > p / s.w) 2 else 0) else {
                                val o = g.centre(p); val q = down.position - o; if (abs(q.x) > abs(q.y)) (if (q.x > 0) 1 else 3) else (if (q.y > 0) 2 else 0)
                            }
                        }
                        if (d >= 0) slideNow(d) else store.showToast("Swipe or tap an arrow to slide")
                    }
                })
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
        }
        OptionsSheet(options, "Options", { options = false }) {
            if (endless) ChoiceRow("How hard?", "Starts a new lake", Glacier.Grades, glacierGrade(prefs)) { prefs.set("grade", it); options = false; if (!finished && !busy) scope.launch { finished = true; next(now.done, now.points) } }
            else Text("Swipe, use the arrow keys, or tap a square in line with the penguin. It slides until a rock, the shore or a snow patch stops it. Holes send it back.", color = Look.InkSoft)
        }
    }
}

@Composable
private fun GlacierStars(stars: Int) {
    Canvas(Modifier.size(86.dp, 28.dp)) { val r = size.height * .42f; for (i in 0..2) logic4ParStar(Offset(size.width * (.18f + .32f * i), size.height / 2), r, i < stars) }
}

/** Slides against par on a frosty rail: three, two and one star zones and a little penguin badge riding along. */
@Composable
private fun GlacierMeter(moves: Int, par: Int, height: Dp) {
    val ink = rememberPuzzleInk(); val two = par + maxOf(2, par / 3); val end = two + maxOf(3, par / 3)
    val shown by animateFloatAsState(moves.toFloat(), spring(dampingRatio = .7f, stiffness = 300f))
    Surface(Modifier.fillMaxWidth().height(height).semantics { contentDescription = "$moves slides. Par is $par: up to $par slides gives three stars, up to $two gives two." }, shape = RoundedCornerShape(22.dp), color = Look.Cream, shadowElevation = 6.dp) {
        Canvas(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            val y = size.height * .55f; val w = size.width; val th = size.height * .16f
            fun x(m: Float) = w * (m / end).coerceIn(0f, 1f)
            val zones = listOf(0f to par + .5f, par + .5f to two + .5f, two + .5f to end.toFloat())
            val tones = listOf(Color(0xFF8FD8F2), Color(0xFFD5DEE8), Color(0xFFE8B99A))
            for ((i, z) in zones.withIndex()) drawRoundRect(tones[i].copy(alpha = if (Look.dark) .75f else 1f), Offset(x(z.first), y - th / 2), Size(x(z.second) - x(z.first), th), CornerRadius(th / 2))
            for ((i, z) in zones.withIndex()) { val c = (x(z.first) + x(z.second)) / 2; val r = size.height * .13f; for (k in 0 until 3 - i) logic4ParStar(Offset(c + (k - (2 - i) / 2f) * r * 2.1f, size.height * .22f), r) }
            with(ink) { word("par $par", Offset(x(par + .5f), size.height * .86f), size.height * .19f, Look.InkSoft, FontWeight.Bold) }
            val mx = x(shown); val bw = size.height * .62f; val bh = size.height * .40f
            drawRoundRect(Color.Black.copy(alpha = .18f), Offset(mx - bw / 2 + 2f, y - bh / 2 + 3f), Size(bw, bh), CornerRadius(bh * .5f))
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF2E3A4E), Color(0xFF151C2A)), y - bh / 2, y + bh / 2), Offset(mx - bw / 2, y - bh / 2), Size(bw, bh), CornerRadius(bh * .5f))
            with(ink) { word("$moves", Offset(mx, y), bh * .64f, Color.White, FontWeight.Black) }
        }
    }
}

private fun glacierSay(s: GlacierState): String {
    val p = Glacier.at(s); val f = Glacier.fish(s)
    return "Ice lake, ${s.w} by ${s.h}. Penguin in column ${p % s.w + 1}, row ${p / s.w + 1}. Fish in column ${f % s.w + 1}, row ${f / s.w + 1}. ${s.moves} slides, par ${s.par}. " +
        (0..3).joinToString { d -> val r = Glacier.slide(s, d); "${Glacier.Ways[d]} " + when { r.path.isEmpty() -> "blocked"; r.how == Glacier.SPLASH -> "into a hole"; r.how == Glacier.FISH_GOT -> "to the fish"; else -> "${r.path.size} squares" } }
}

// ==================== THE LAKE ====================

private class GlacierGeo(val w: Float, val cols: Int, val rows: Int) {
    val u = w / (cols + 2 * RIM); val o = Offset(RIM * u, RIM * u)
    fun centre(i: Int) = o + Offset((i % cols + .5f) * u, (i / cols + .5f) * u)
    fun at(p: Offset): Int? { val x = kotlin.math.floor((p.x - o.x) / u).toInt(); val y = kotlin.math.floor((p.y - o.y) / u).toInt(); return if (x in 0 until cols && y in 0 until rows) y * cols + x else null }
    companion object { const val RIM = .5f; fun ratio(c: Int, r: Int) = (c + 2 * RIM) / (r + 2 * RIM) }
}

private object GlacierTone {
    val ice get() = if (Look.dark) listOf(Color(0xFF3D6D8E), Color(0xFF2B5574), Color(0xFF1D3D58)) else listOf(Color(0xFFDDF5FF), Color(0xFFB4E4F8), Color(0xFF86CBEA))
    val snow get() = if (Look.dark) listOf(Color(0xFFDCE6F2), Color(0xFFAFC0D6), Color(0xFF7D90AA)) else listOf(Color(0xFFFFFFFF), Color(0xFFE8F1FA), Color(0xFFC3D5E6))
    val rock get() = if (Look.dark) listOf(Color(0xFF6F7888), Color(0xFF4C5464), Color(0xFF2C323E)) else listOf(Color(0xFF9EA7B5), Color(0xFF737D8D), Color(0xFF4A5261))
    val water get() = if (Look.dark) listOf(Color(0xFF0E2D45), Color(0xFF061826)) else listOf(Color(0xFF2B7CB0), Color(0xFF0F4A75))
}

/** The snowy shore, the ice with its cracks and glints, snow patches, rocks and holes. Drawn once per lake. */
private fun DrawScope.glacierLake(s: GlacierState) {
    val g = GlacierGeo(size.width, s.w, s.h); val u = g.u; val sn = GlacierTone.snow; val round = CornerRadius(u * .6f)
    drawRoundRect(Color.Black.copy(alpha = .10f), Offset(u * .05f, u * .16f), size, round)
    drawRoundRect(Brush.verticalGradient(listOf(sn[0], sn[1], sn[2]), 0f, size.height), Offset.Zero, size, round)
    // Drifts along the shore: soft bumps.
    val rnd = Random(s.w * 31 + s.h)
    for (k in 0 until (s.w + s.h) * 3) { val side = k % 4; val f = rnd.nextFloat(); val p = when (side) { 0 -> Offset(f * size.width, u * .18f); 1 -> Offset(size.width - u * .18f, f * size.height); 2 -> Offset(f * size.width, size.height - u * .22f); else -> Offset(u * .18f, f * size.height) }
        drawCircle(sn[2].copy(alpha = .35f), u * (.16f + rnd.nextFloat() * .14f), p + Offset(0f, u * .05f)); drawCircle(sn[0], u * (.14f + rnd.nextFloat() * .12f), p) }
    val bed = Size(s.w * u, s.h * u); val ice = GlacierTone.ice
    drawRoundRect(sn[2], g.o - Offset(u * .06f, u * .02f), Size(bed.width + u * .12f, bed.height + u * .12f), CornerRadius(u * .3f))
    drawRoundRect(Brush.linearGradient(listOf(ice[0], ice[1], ice[2]), g.o, g.o + Offset(bed.width, bed.height)), g.o, bed, CornerRadius(u * .26f))
    // Faint square lines in the ice so slides can be counted.
    for (x in 1 until s.w) drawLine(Color.White.copy(alpha = .22f), g.o + Offset(x * u, u * .1f), g.o + Offset(x * u, bed.height - u * .1f), u * .012f)
    for (y in 1 until s.h) drawLine(Color.White.copy(alpha = .22f), g.o + Offset(u * .1f, y * u), g.o + Offset(bed.width - u * .1f, y * u), u * .012f)
    // Cracks and glints.
    for (k in 0 until s.w * s.h / 5) { val a = g.o + Offset(rnd.nextFloat() * bed.width, rnd.nextFloat() * bed.height); var p = a; for (q in 0..2) { val n = p + Offset((rnd.nextFloat() - .5f) * u * .7f, (rnd.nextFloat() - .5f) * u * .7f); drawLine(Color.White.copy(alpha = .4f), p, n, u * .015f); p = n } }
    for (k in 0 until s.w * s.h / 4) { val a = g.o + Offset(rnd.nextFloat() * bed.width, rnd.nextFloat() * bed.height); drawLine(Color.White.copy(alpha = .5f), a, a + Offset(u * .3f, -u * .3f), u * .03f, StrokeCap.Round) }
    for (i in s.map.indices) {
        val c = g.centre(i)
        when (s.map[i]) {
            Glacier.SNOW -> glacierSnow(c, u, i); Glacier.HOLE -> glacierHole(c, u, i)
        }
    }
    drawInnerShade(g.o, bed, u * .26f, u * .25f)
}

private fun DrawScope.glacierSnow(c: Offset, u: Float, seed: Int) {
    val sn = GlacierTone.snow; val rnd = Random(seed)
    drawRoundRect(sn[2].copy(alpha = .7f), c - Offset(u * .46f, u * .4f), Size(u * .92f, u * .86f), CornerRadius(u * .3f))
    for (k in 0 until 6) { val p = c + Offset((rnd.nextFloat() - .5f) * u * .6f, (rnd.nextFloat() - .5f) * u * .5f); drawCircle(sn[1], u * (.18f + rnd.nextFloat() * .08f), p + Offset(0f, u * .03f)); drawCircle(sn[0], u * (.16f + rnd.nextFloat() * .08f), p) }
    for (k in 0 until 4) drawCircle(Color.White, u * .025f, c + Offset((rnd.nextFloat() - .5f) * u * .6f, (rnd.nextFloat() - .5f) * u * .5f))
}

private fun DrawScope.glacierHole(c: Offset, u: Float, seed: Int) {
    val w = GlacierTone.water; val rnd = Random(seed)
    val edge = Path().apply { for (k in 0 until 12) { val a = k / 12f * 2f * PI.toFloat(); val r = u * (.36f + rnd.nextFloat() * .06f); val p = c + Offset(kotlin.math.cos(a) * r, kotlin.math.sin(a) * r * .9f); if (k == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; close() }
    drawPath(edge, Color.White.copy(alpha = .85f), style = Stroke(u * .08f))
    drawPath(edge, com.topgames.ui.SafeBrush.radialGradient(listOf(w[0], w[1]), c - Offset(u * .1f, u * .1f), u * .45f))
    drawArc(Color.White.copy(alpha = .35f), 200f, 70f, false, c - Offset(u * .22f, u * .2f), Size(u * .44f, u * .4f), style = Stroke(u * .025f, cap = StrokeCap.Round))
}

private fun DrawScope.glacierRock(c: Offset, u: Float, seed: Int, enter: Float = 1f) {
    val t = GlacierTone.rock; val sn = GlacierTone.snow; val rnd = Random(seed * 7 + 3); val r = u * .42f * enter
    drawOval(Color.Black.copy(alpha = .22f), Offset(c.x - r * 1.05f, c.y + r * .45f), Size(r * 2.1f, r * .55f))
    val shape = Path().apply { for (k in 0 until 9) { val a = (k / 9f) * 2f * PI.toFloat() + PI.toFloat(); val q = r * (.86f + rnd.nextFloat() * .16f); val p = c + Offset(kotlin.math.cos(a) * q, kotlin.math.sin(a) * q * .85f - r * .05f); if (k == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; close() }
    drawPath(shape, Brush.linearGradient(listOf(t[0], t[1], t[2]), c - Offset(r, r), c + Offset(r, r)))
    drawPath(shape, t[2].copy(alpha = .6f), style = Stroke(u * .02f))
    // A cap of snow.
    val cap = Path().apply { moveTo(c.x - r * .8f, c.y - r * .25f); cubicTo(c.x - r * .6f, c.y - r * .95f, c.x + r * .6f, c.y - r * 1.0f, c.x + r * .82f, c.y - r * .3f); cubicTo(c.x + r * .5f, c.y - r * .15f, c.x + r * .2f, c.y - r * .4f, c.x, c.y - r * .22f); cubicTo(c.x - r * .3f, c.y - r * .1f, c.x - r * .5f, c.y - r * .32f, c.x - r * .8f, c.y - r * .25f); close() }
    drawPath(cap, sn[0]); drawPath(cap, sn[2].copy(alpha = .5f), style = Stroke(u * .015f))
    drawLine(Color.White.copy(alpha = .3f), c + Offset(-r * .5f, r * .05f), c + Offset(-r * .2f, r * .35f), u * .025f, StrokeCap.Round)
}

/** A silver fish flopping on the ice. */
internal fun DrawScope.glacierFish(c: Offset, u: Float, t: Float, eaten: Float = 0f) {
    if (eaten >= 1f || u <= .5f) return
    val flop = sin(t * 5f) * 10f; val s = u * (1f - eaten)
    drawOval(Color.Black.copy(alpha = .18f), Offset(c.x - s * .32f, c.y + s * .16f), Size(s * .64f, s * .14f))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0x66FFF4B0), Color.Transparent), c, s * .6f), s * .6f, c)
    rotate(flop, c) {
        val body = Path().apply { moveTo(c.x - s * .26f, c.y); cubicTo(c.x - s * .12f, c.y - s * .2f, c.x + s * .18f, c.y - s * .18f, c.x + s * .28f, c.y); cubicTo(c.x + s * .18f, c.y + s * .17f, c.x - s * .12f, c.y + s * .18f, c.x - s * .26f, c.y); close() }
        val tail = Path().apply { moveTo(c.x - s * .22f, c.y); lineTo(c.x - s * .42f, c.y - s * .14f); lineTo(c.x - s * .38f, c.y); lineTo(c.x - s * .42f, c.y + s * .14f); close() }
        drawPath(tail, Color(0xFF4F86C6)); drawPath(body, Brush.verticalGradient(listOf(Color(0xFF8EC5FF), Color(0xFF4F86C6), Color(0xFFE8F4FF)), c.y - s * .2f, c.y + s * .18f))
        drawLine(Color.White.copy(alpha = .7f), c + Offset(-s * .1f, -s * .08f), c + Offset(s * .14f, -s * .09f), s * .025f, StrokeCap.Round)
        drawCircle(Color.White, s * .05f, c + Offset(s * .15f, -s * .03f)); drawCircle(Color(0xFF1C2433), s * .03f, c + Offset(s * .16f, -s * .03f))
        drawArc(Color(0xFF2E5A8F), 100f, 160f, false, c + Offset(s * .0f, -s * .1f), Size(s * .1f, s * .2f), style = Stroke(s * .02f))
    }
}

/**
 * The penguin. [pose]: 0 standing, 1 sliding on its tummy, 2 bonked (squashed by [k]), 3 happy with wings up, 4 falling in.
 * [face] 1 looks right, -1 left. [t] keeps it blinking and swaying.
 */
internal fun DrawScope.glacierPenguin(c: Offset, u: Float, face: Float, pose: Int, k: Float = 0f, t: Float = 0f) {
    val black = Color(0xFF1F2733); val belly = Color(0xFFFFFBF2); val orange = Color(0xFFFFA62B); val blue = Color(0xFF34435A)
    drawOval(Color.Black.copy(alpha = .22f), Offset(c.x - u * .3f, c.y + u * .28f), Size(u * .6f, u * .14f))
    scale(face, 1f, c) {
        if (pose == 1) {
            // On its tummy, wings back, beak forward.
            val b = c + Offset(0f, u * .1f)
            drawOval(Brush.verticalGradient(listOf(blue, black), b.y - u * .2f, b.y + u * .2f), Offset(b.x - u * .4f, b.y - u * .2f), Size(u * .8f, u * .36f))
            drawOval(belly, Offset(b.x - u * .32f, b.y), Size(u * .66f, u * .17f))
            drawOval(orange, Offset(b.x - u * .5f, b.y + u * .02f), Size(u * .16f, u * .08f))
            val head = b + Offset(u * .34f, -u * .08f); drawCircle(black, u * .17f, head); drawOval(belly, Offset(head.x - u * .02f, head.y - u * .06f), Size(u * .14f, u * .16f))
            drawCircle(black, u * .03f, head + Offset(u * .06f, -u * .03f)); drawCircle(Color.White, u * .01f, head + Offset(u * .055f, -u * .04f))
            drawPath(Path().apply { moveTo(head.x + u * .14f, head.y - u * .02f); lineTo(head.x + u * .3f, head.y + u * .03f); lineTo(head.x + u * .14f, head.y + u * .06f); close() }, orange)
            drawPath(Path().apply { moveTo(b.x - u * .05f, b.y - u * .14f); lineTo(b.x - u * .42f, b.y - u * .26f); lineTo(b.x - u * .2f, b.y - u * .06f); close() }, black)
            for (q in 0..2) drawLine(Color.White.copy(alpha = .7f), b + Offset(-u * (.5f + q * .12f), u * (.1f - q * .08f)), b + Offset(-u * (.75f + q * .14f), u * (.1f - q * .08f)), u * .02f, StrokeCap.Round)
            return@scale
        }
        val squash = if (pose == 2) 1f - .18f * k else 1f; val sway = if (pose == 0) sin(t * 1.6f) * 3f else 0f
        scale(1f + (1f - squash) * .8f, squash, c + Offset(0f, u * .3f)) {
            rotate(sway, c + Offset(0f, u * .3f)) {
                val h = u * .8f; val top = c.y - h * .55f
                for (s in listOf(-1f, 1f)) drawOval(orange, Offset(c.x + s * u * .1f - u * .09f, c.y + u * .24f), Size(u * .18f, u * .08f))
                val body = Path().apply { moveTo(c.x, top); cubicTo(c.x + u * .3f, top, c.x + u * .34f, c.y + u * .1f, c.x + u * .26f, c.y + u * .26f); lineTo(c.x - u * .26f, c.y + u * .26f); cubicTo(c.x - u * .34f, c.y + u * .1f, c.x - u * .3f, top, c.x, top); close() }
                drawPath(body, Brush.horizontalGradient(listOf(blue, black), c.x - u * .3f, c.x + u * .3f))
                drawOval(belly, Offset(c.x - u * .14f, c.y - u * .16f), Size(u * .32f, u * .42f))
                drawOval(Color.White.copy(alpha = .6f), Offset(c.x - u * .08f, c.y - u * .1f), Size(u * .1f, u * .18f))
                // Wings, up when happy.
                val up = if (pose == 3) sin(t * 14f) * .5f + .6f else if (pose == 4) .9f else 0f
                for (s in listOf(-1f, 1f)) rotate(s * (12f + up * 70f), c + Offset(s * u * .26f, -u * .1f)) { drawOval(black, Offset(c.x + s * u * .26f - u * .06f, c.y - u * .12f), Size(u * .12f, u * .32f)) }
                // Face: white patches, eyes, beak, rosy cheek.
                val eye = Offset(c.x + u * .08f, top + u * .2f)
                drawOval(belly, Offset(eye.x - u * .1f, eye.y - u * .08f), Size(u * .2f, u * .18f))
                val blink = (t * .8f % 5f).let { if (it > 4.85f) .15f else 1f }
                if (pose == 3) drawArc(black, 200f, 140f, false, eye - Offset(u * .05f, u * .02f), Size(u * .1f, u * .07f), style = Stroke(u * .03f, cap = StrokeCap.Round))
                else if (pose == 2) { drawLine(black, eye - Offset(u * .04f, u * .04f), eye + Offset(u * .04f, u * .04f), u * .03f, StrokeCap.Round); drawLine(black, eye + Offset(-u * .04f, u * .04f), eye + Offset(u * .04f, -u * .04f), u * .03f, StrokeCap.Round) }
                else { drawOval(black, Offset(eye.x - u * .035f, eye.y - u * .05f * blink), Size(u * .07f, u * .1f * blink)); if (blink > .5f) drawCircle(Color.White, u * .016f, eye + Offset(-u * .01f, -u * .025f)) }
                drawPath(Path().apply { moveTo(c.x + u * .18f, top + u * .25f); lineTo(c.x + u * .36f, top + u * .3f); lineTo(c.x + u * .18f, top + u * .35f); close() }, orange)
                drawCircle(Color(0xFFFF9BB0).copy(alpha = .5f), u * .035f, Offset(c.x + u * .14f, top + u * .38f))
                if (pose == 2) for (q in 0..2) { val a = (t * 3f + q * 2.1f); drawCircle(Color(0xFFFFE08A), u * .03f, Offset(c.x + kotlin.math.cos(a) * u * .25f, top - u * .05f + kotlin.math.sin(a) * u * .06f)) }
            }
        }
    }
}

private class GlacierView(
    val s: GlacierState, val from: Int, val path: List<Int>, val how: Int, val facing: Float, val go: () -> Float, val bonk: () -> Float, val splash: () -> Float,
    val rise: () -> Float, val glow: () -> Float, val joy: () -> Float, val hint: LogicHint?, val busy: Boolean
)

@Composable
private fun GlacierBoard(v: GlacierView, modifier: Modifier) {
    val s = v.s; val dark = Look.dark
    key(dark, s.map, s.w) { Canvas(Modifier.fillMaxSize().drawWithCache { onDrawBehind { glacierLake(s) } }) { } }
    val life = remember { Animatable(0f) }
    LaunchedEffect(s.cells, v.hint) { life.snapTo(life.value % 100f); life.animateTo(life.value + 8f, tween(8000, easing = LinearEasing)) }
    Canvas(modifier) {
        val g = GlacierGeo(size.width, s.w, s.h); val u = g.u; val rise = v.rise(); val t = life.value; val h = v.hint
        if (rise < .02f) return@Canvas
        // Where each slide would stop, as faint marks, so the next move is easy to read.
        if (!v.busy && !Glacier.won(s)) for (d in 0..3) { val r = Glacier.slide(s, d); if (r.path.isEmpty() || r.how == Glacier.SPLASH) continue; val e = g.centre(r.end); val p = g.centre(Glacier.at(s))
            val dir = (e - p) / (e - p).getDistance().coerceAtLeast(1f)
            val across = Offset(-dir.y, dir.x)
            val tint = Color(0xFF2074AF).copy(alpha = .84f * rise)
            val tip = e + dir * (u * .10f)
            drawLine(tint, p + dir * (u * .52f), e, u * .044f, StrokeCap.Round)
            drawCircle(Color.White.copy(alpha = .88f * rise), u * .26f, e)
            for (side in listOf(-1f, 1f)) drawLine(tint, tip, tip - dir * (u * .17f) + across * (side * u * .13f), u * .081f, StrokeCap.Round) }
        if (h != null && !h.wrong) {
            val pts = listOf(Glacier.at(s)) + h.because.toList().sortedBy { val p = Glacier.at(s); abs(it % s.w - p % s.w) + abs(it / s.w - p / s.w) }
            for (k in 1 until pts.size) { val a = g.centre(pts[k - 1]); val b = g.centre(pts[k]); drawLine(Color(0xFFFFE08A).copy(alpha = .45f + .4f * v.glow()), a, b, u * .12f, StrokeCap.Round) }
            for (e in h.at) { drawCircle(Color(0xFFFFE08A).copy(alpha = .35f + .4f * v.glow()), u * .4f, g.centre(e)); drawCircle(Color.White.copy(alpha = .8f * v.glow()), u * .4f, g.centre(e), style = Stroke(u * .05f)) }
        }
        // Rows back to front so the penguin stands in front of rocks above it.
        val go = v.go(); val n = v.path.size
        val pos: Offset = if (n == 0) g.centre(Glacier.at(s)) else { val k = go.coerceIn(0f, n.toFloat()); val i = k.toInt().coerceAtMost(n - 1); val a = if (i == 0) g.centre(v.from) else g.centre(v.path[i - 1]); val b = g.centre(v.path[i]); a + (b - a) * (k - i).coerceIn(0f, 1f) }
        val penRow = ((pos.y - g.o.y) / u).toInt().coerceIn(0, s.h - 1)
        val fish = Glacier.fish(s)
        for (row in 0 until s.h) {
            for (x in 0 until s.w) { val i = row * s.w + x; val c = g.centre(i); val enter = smooth(rise, (row + x) * .02f, .4f + (row + x) * .02f)
                when (s.map[i]) { Glacier.ROCK -> if (enter > 0f) glacierRock(c, u, i, enter); Glacier.FISH -> glacierFish(c, u * enter, t, if (Glacier.won(s) && (n == 0 || go >= n)) v.joy().coerceAtMost(1f) * 1.4f else 0f) } }
            if (row == penRow) {
                val sliding = n > 0 && go < n; val sp = v.splash()
                val pose = when { Glacier.won(s) && !sliding -> 3; sliding && v.how == Glacier.SPLASH && go > n - 1 -> 4; sliding -> 1; v.bonk() > 0f -> 2; else -> 0 }
                val enter = smooth(rise, .35f, .85f)
                if (v.how == Glacier.SPLASH && sp > 0f) {
                    // Into the water: ripples, then back up where it started with a pop.
                    val hole = g.centre(v.path.last())
                    for (q in 0..2) { val z = (sp * 1.6f - q * .25f).coerceIn(0f, 1f); if (z > 0f && z < 1f) drawCircle(Color.White.copy(alpha = (1f - z) * .8f), u * (.2f + z * .5f), hole, style = Stroke(u * .04f)) }
                    if (sp < .3f) glacierPenguin(hole + Offset(0f, u * sp * 1.2f), u * (1f - sp * 2.5f), v.facing, 4, 0f, t)
                    if (sp > .6f) { val pop = sin(smooth(sp, .6f, 1f) * PI.toFloat()) * u * .2f; glacierPenguin(g.centre(v.from) - Offset(0f, pop), u, v.facing, 2, 1f - smooth(sp, .6f, 1f), t) }
                } else {
                    val jump = if (pose == 3) abs(sin(v.joy() * PI.toFloat() * 3f)) * u * .25f else 0f
                    translate(0f, (1f - enter) * -u * .6f - jump) { glacierPenguin(pos, u, v.facing, pose, v.bonk(), t) }
                    if (pose == 3) for (q in 0..2) { val z = (v.joy() * 1.5f + q / 3f) % 1f; glacierHeart(pos + Offset(u * (q - 1) * .25f, -u * (.6f + z * .5f)), u * .09f, (1f - z) * v.joy().coerceAtMost(1f)) }
                }
            }
        }
        if (Glacier.at(s) != fish && n == 0 && h == null) { /* the fish keeps flopping while life runs */ }
    }
}

private fun DrawScope.glacierHeart(c: Offset, r: Float, a: Float) {
    if (a <= 0f) return
    val p = Path().apply { moveTo(c.x, c.y + r); cubicTo(c.x - r * 1.6f, c.y - r * .2f, c.x - r * .6f, c.y - r * 1.4f, c.x, c.y - r * .4f); cubicTo(c.x + r * .6f, c.y - r * 1.4f, c.x + r * 1.6f, c.y - r * .2f, c.x, c.y + r); close() }
    drawPath(p, Color(0xFFFF6F91).copy(alpha = a))
}

// ==================== COVER AND GUIDE ====================

/** A small lake from rows of text: '.' ice, '#' rock, '*' snow, 'o' hole, 'f' fish, 'P' the penguin's start. */
private fun glacierMini(rows: List<String>): GlacierState {
    val w = rows.maxOf { it.length }; val h = rows.size; val map = MutableList(w * h) { Glacier.ICE }; var start = 0
    for ((y, r) in rows.withIndex()) for ((x, ch) in r.withIndex()) { val i = y * w + x; when (ch) { '#' -> map[i] = Glacier.ROCK; '*' -> map[i] = Glacier.SNOW; 'o' -> map[i] = Glacier.HOLE; 'f' -> map[i] = Glacier.FISH; 'P' -> start = i } }
    return GlacierState(1, 0, false, w, h, map, start, 1)
}
private val GlacierCoverLake = glacierMini(listOf("#....", "..f.#", "P....", "...*.", ".o..#"))
private val GlacierGuideOne = glacierMini(listOf(".....", "P...#", ".....", "..f.."))
private val GlacierGuideTwo = glacierMini(listOf(".....", "P..*.", ".....", "#...f"))
private val GlacierGuideThree = glacierMini(listOf(".....", "P.o..", ".....", "..f.."))

/** Draws a guide lake with the penguin moving from square [a] to [b] by [k], in [pose]. */
private fun DrawScope.glacierMiniDraw(s: GlacierState, box: Size, o: Offset, a: Int, b: Int, k: Float, pose: Int, t: Float, face: Float = 1f, splash: Float = 0f, showFish: Boolean = true) = translate(o.x, o.y) {
    val old = drawContext.size; drawContext.size = box; glacierLake(s); drawContext.size = old
    val g = GlacierGeo(box.width, s.w, s.h)
    for (i in s.map.indices) when (s.map[i]) { Glacier.ROCK -> glacierRock(g.centre(i), g.u, i); Glacier.FISH -> if (showFish) glacierFish(g.centre(i), g.u, t) }
    val p = g.centre(a) + (g.centre(b) - g.centre(a)) * k
    if (splash > 0f) { for (q in 0..1) { val z = (splash * 1.5f - q * .3f).coerceIn(0f, 1f); if (z in .01f..0.99f) drawCircle(Color.White.copy(alpha = 1f - z), g.u * (.2f + .4f * z), p, style = Stroke(g.u * .04f)) } }
    else glacierPenguin(p, g.u, face, pose, if (pose == 2) 1f else 0f, t)
}
private fun DrawScope.glacierBox(s: GlacierState): Pair<Size, Offset> { val r = GlacierGeo.ratio(s.w, s.h); val w = minOf(size.width * .8f, size.height * .68f * r); val b = Size(w, w / r); return b to Offset((size.width - b.width) / 2, size.height * .05f + (size.height * .68f - b.height) / 2) }
private fun DrawScope.glacierCaption(ink: PuzzleInk, text: String) { val c = Offset(size.width / 2, size.height * .88f); drawRoundRect(Look.Cream, c - Offset(size.width * .32f, size.height * .06f), Size(size.width * .64f, size.height * .12f), CornerRadius(size.height * .06f)); with(ink) { word(text, c, size.height * .055f, Look.Ink, FontWeight.Black) } }

internal val GlacierCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val s = GlacierCoverLake; val r = GlacierGeo.ratio(s.w, s.h); val w = minOf(size.width * .86f, size.height * .86f * r); val box = Size(w, w / r)
    glacierMiniDraw(s, box, Offset((size.width - w) / 2, (size.height - box.height) / 2), 10, 13, .55f, 1, 0f)
}

internal val GlacierGuide = listOf(
    GuidePage("Slide until you stop", "Swipe and the penguin slides on and on, until a rock or the shore stops it.", 3.6f) { t, m ->
        val s = GlacierGuideOne; val (box, o) = glacierBox(s); val k = smooth(t, .8f, 1.7f)
        glacierMiniDraw(s, box, o, 5, 8, k, if (k in .01f..0.99f) 1 else if (t in 1.7f..2.1f) 2 else 0, t)
        if (t < .9f) drawFinger(o + Offset(box.width * (.25f + t * .3f), box.height * .45f), box.width * .14f, 1f, true)
        glacierCaption(PuzzleInk(m), if (k >= 1f) "the rock stops it" else "swipe right")
    },
    GuidePage("Snow stops you", "A patch of snow is a soft stop: the penguin rests right on it.", 3.6f) { t, m ->
        val s = GlacierGuideTwo; val (box, o) = glacierBox(s); val k = smooth(t, .6f, 1.4f)
        glacierMiniDraw(s, box, o, 5, 8, k, if (k in .01f..0.99f) 1 else 0, t); glacierCaption(PuzzleInk(m), if (k >= 1f) "stopped on snow" else "slide right")
    },
    GuidePage("Mind the holes", "Slide into a hole and splash! The penguin climbs back out where it was. It costs no slide.", 4f) { t, m ->
        val s = GlacierGuideThree; val (box, o) = glacierBox(s); val k = smooth(t, .5f, 1.1f); val sp = smooth(t, 1.1f, 2.2f)
        if (t < 2.3f) glacierMiniDraw(s, box, o, 5, 7, k, if (k < 1f) 1 else 4, t, splash = if (k >= 1f) sp else 0f) else glacierMiniDraw(s, box, o, 5, 5, 0f, 2, t)
        glacierCaption(PuzzleInk(m), if (t < 1.1f) "slide right" else if (t < 2.3f) "splash!" else "back again")
    },
    GuidePage("Reach the fish in par", "Touch the fish to win. Do it in par slides or fewer for three stars. Undo and Hint are always there.", 3.8f) { t, m ->
        val s = GlacierCoverLake; val (box, o) = glacierBox(s); val k = smooth(t, .4f, 1.2f)
        glacierMiniDraw(s, box, o, 10, 12, k, if (k < 1f) 1 else 3, t, showFish = k < 1f)
        val c = Offset(size.width / 2, size.height * .88f); drawRoundRect(Look.Cream, c - Offset(size.width * .22f, size.height * .06f), Size(size.width * .44f, size.height * .12f), CornerRadius(size.height * .06f))
        val lit = (smooth(t, 1.2f, 2.6f) * 3.4f).toInt(); for (i in 0..2) logic4ParStar(Offset(size.width * (.38f + .12f * i), size.height * .88f), size.height * .05f, i < lit)
    }
)
