package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.dp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// ==================== LOOK ====================

/** Ball colours. Each also carries its own little sign, so no two are told apart by colour alone. */
private val CannonInks = listOf(Color(0xFFF0475E), Color(0xFFFFC43A), Color(0xFF3CCB7F), Color(0xFF3E8CF2), Color(0xFFA35CF0), Color(0xFFFF6FB5))
private val CannonNames = listOf("red heart", "yellow sun", "green leaf", "blue drop", "purple moon", "pink flower")
private fun cannonInk(c: Int) = CannonInks[((c and 15) - 1).coerceIn(0, 5)]
private val CannonGold = Color(0xFFFFD86A)

private class CannonGhost(var x: Float, var y: Float, var vx: Float, var vy: Float, val colour: Int, var wait: Float, val pop: Boolean, val star: Boolean) { var age = 0f; var spin = 0f; var burst = false }
private class CannonStarFlight(val x: Float, val y: Float, var wait: Float) { var age = 0f }

private class CannonView(n: Int) {
    val dust = Motes(280); var time = 0f
    var shown = IntArray(n); var parity = 0; var drop = 0; var made = 0
    /** Rows the cluster still has to slide down (or up, below 0) to reach its place. */
    var slide = 0f
    var fly: FloatArray? = null; var flyColour = 1; var flyAt = 0f; var flyLen = 0f; var flyWall = 0
    val pending = ArrayList<CannonHappening>()
    val jig = FloatArray(n); val jx = FloatArray(n); val jy = FloatArray(n)
    val ghosts = ArrayList<CannonGhost>(); val stars = ArrayList<CannonStarFlight>()
    var recoil = 0f; var angle = PI.toFloat() / 2; var want = PI.toFloat() / 2; var shake = 0f; var lastPop = 0f; var swap = 0f
    var aim: Offset? = null; var queued = -1f; var misses = 0; var u = 1f; var ox = 0f; var oy = 0f; var keyTurn = 0; var keyAim = false; var rainbow = 0f; var railFlash = 0f
    val trail = ArrayList<Float>(16)
    fun load(r: CannonRun) { misses = r.misses; queued = -1f; shown = r.cells.copyOf(); parity = r.parity; drop = r.drop; made = r.made; slide = 0f; fly = null; pending.clear(); ghosts.clear(); stars.clear(); dust.clear() }
    val busy get() = fly != null
}

@Composable
internal fun ColourCannonGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { ColourCannonBoard(game, state, store, endless) }
}

@Composable
private fun ColourCannonBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<CannonState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level) }
    var run by remember(session) { mutableStateOf(CannonRun(saved ?: CannonRules.new(level, endless, Random.nextInt(1, 1_000_000)))) }
    val clock = remember(session) { GameClock() }; val view = remember(session) { CannonView(CannonRules.COLS * CannonRules.ROWS).also { it.load(run) } }
    val sprites = remember { MatchSprites() }; val sparks = remember(session) { Sparks() }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    var finished by remember(session) { mutableStateOf(false) }; var freed by remember(session) { mutableIntStateOf(run.freed) }; var points by remember(session) { mutableIntStateOf(run.points) }
    var misses by remember(session) { mutableIntStateOf(run.misses) }; var load by remember(session) { mutableIntStateOf(run.load) }; var next by remember(session) { mutableIntStateOf(run.next) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { points; misses; load; run.toState() }
    fun shout(s: String, ms: Long = 1000) { scope.launch { cheer = s; cannonWait(ms); if (cheer == s) cheer = null } }
    fun load(s: CannonState) { run = CannonRun(s); view.load(run); freed = s.freed; points = s.points; misses = s.misses; load = s.load; next = s.next; finished = false; clock.pause() }

    /** What happens when the ball arrives: pops, falls, stars, the rail. */
    fun land() {
        val old = view.drop + view.made
        var pops = 0; var falls = 0; var stuck = -1
        for (e in view.pending) when (e.event) {
            CannonEvent.STICK -> { stuck = e.count; store.playClip("cannon_stick.wav", 0, .55f) }
            CannonEvent.POP -> { pops++; view.ghosts += CannonGhost(e.x, e.y, 0f, 0f, e.colour, .03f + e.order * .045f, true, false) }
            CannonEvent.FALL -> { falls++; val r = view.dust.rng; view.ghosts += CannonGhost(e.x, e.y, (r.nextFloat() - .5f) * 3f, -1.5f - r.nextFloat() * 2.5f, e.colour, .08f + e.order * .02f, false, false) }
            CannonEvent.STAR -> view.stars += CannonStarFlight(e.x, e.y, .12f + e.order * .045f)
            CannonEvent.RAINBOW -> { view.rainbow = 1f; store.playClip("wing_power.wav", 0, .55f); shout("A rainbow ball!") }
            CannonEvent.DESCEND -> { view.railFlash = 1f; store.playClip("cannon_rail.wav", 0, .6f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            CannonEvent.KNOCK -> { view.shake = 1f; store.playClip("arcade_poof.wav", 0, .7f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("Low rows knocked away", 1500) }
            CannonEvent.WON -> { finished = true; store.playEffect(FoleyEffect.SUGAR_SPECIAL); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("Every star is free!", 1400); val s = run.toState(); scope.launch { cannonWait(1700); store.recordVaultWin(game, s.points, "Level $level cleared!", CannonRules.stars(s.knocks)) } }
            CannonEvent.OVER -> { finished = true; val n = run.points; store.updateVaultBestScore(game, n); store.playClip("arcade_poof.wav", -3, .6f); scope.launch { cannonWait(1400); store.recordVaultLoss(game, if (n > best && best > 0) "A new best!" else "The balls reached the line", "You scored $n with ${run.popped} balls." + if (best > n) " Your best is $best." else "") } }
            else -> {}
        }
        view.pending.clear()
        // A soft wobble runs through the balls round the one that landed.
        if (stuck >= 0) { val sx = CannonRules.x(stuck / CannonRules.COLS, stuck % CannonRules.COLS, view.parity); val sy = CannonRules.y(stuck / CannonRules.COLS, view.drop)
            for (i in view.shown.indices) if (view.shown[i] != 0 || i == stuck) { val x = CannonRules.x(i / CannonRules.COLS, i % CannonRules.COLS, view.parity); val y = CannonRules.y(i / CannonRules.COLS, view.drop); val d = hypot(x - sx, y - sy); if (d < 2.6f) { view.jig[i] = (1f - d / 2.6f) * (if (i == stuck) 1.4f else 1f); view.jx[i] = if (d > .01f) (x - sx) / d else 0f; view.jy[i] = if (d > .01f) (y - sy) / d else -1f } } }
        view.shown = run.cells.copyOf(); view.parity = run.parity; view.drop = run.drop; view.made = run.made
        view.slide += (view.drop + view.made - old).toFloat()
        val gain = run.points - points; if (gain > 0 && stuck >= 0) sparks.say("+$gain", Offset(view.ox + CannonRules.x(stuck / CannonRules.COLS, stuck % CannonRules.COLS, view.parity) * view.u, view.oy + CannonRules.y(stuck / CannonRules.COLS, view.drop) * view.u), if (gain >= 100) CannonGold else Color.White, gain >= 150)
        points = run.points; misses = run.misses; view.misses = run.misses; load = run.load; next = run.next
        if (pops >= 8 || falls >= 8) shout(if (falls >= 8) "What a drop!" else "Wonderful!") else if (pops + falls >= 5) shout("Lovely!", 700)
        if (falls > 0) scope.launch { cannonWait(380); store.playClip("cannon_drop.wav", 0, min(.75f, .35f + falls * .04f)) }
        if (pops + falls >= 3) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun react() {
        for (e in run.events) when (e.event) {
            CannonEvent.FIRE -> { view.fly = run.path.copyOf(); view.flyColour = e.colour; view.flyAt = 0f; view.flyWall = 1; view.recoil = 1f
                var len = 0f; val p = run.path; for (j in 2 until p.size step 2) len += hypot(p[j] - p[j - 2], p[j + 1] - p[j - 1]); view.flyLen = len
                store.playClip("cannon_fire.wav", 0, .55f) }
            CannonEvent.SWAP -> { view.swap = 1f; load = run.load; next = run.next; store.playClip("cannon_swap.wav", 0, .5f) }
            else -> view.pending += e
        }
        run.events.clear()
        if (view.fly == null && view.pending.isNotEmpty()) land()
    }

    fun stepView(dt: Float) {
        view.time += dt; view.dust.step(dt)
        view.recoil = max(0f, view.recoil - dt * 4f); view.shake = max(0f, view.shake - dt * 2.5f); view.swap = max(0f, view.swap - dt * 4f); view.rainbow = max(0f, view.rainbow - dt * .8f); view.railFlash = max(0f, view.railFlash - dt * 2f)
        if (view.slide != 0f) { val s = (abs(view.slide) * 5f + 2f) * dt; view.slide = if (view.slide > 0f) max(0f, view.slide - s) else min(0f, view.slide + s) }
        for (i in view.jig.indices) if (view.jig[i] > 0f) view.jig[i] = max(0f, view.jig[i] - dt * 2.6f)
        if (view.keyTurn != 0) { view.want = (view.want - view.keyTurn * dt * 1.5f).coerceIn(CannonRules.LOW, PI.toFloat() - CannonRules.LOW); view.keyAim = true }
        view.aim?.let { a -> run.aim(a.x, a.y)?.let { view.want = it } }
        view.angle += (view.want - view.angle) * min(1f, dt * 18f)
        // The ball in flight, and the soft tick at each wall it passes.
        view.fly?.let { p -> view.flyAt += dt * 30f
            var left = view.flyAt; var j = 2; var wall = 0
            while (j < p.size) { val d = hypot(p[j] - p[j - 2], p[j + 1] - p[j - 1]); if (left <= d) break; left -= d; j += 2; wall++ }
            if (wall >= view.flyWall && j < p.size) { view.flyWall = wall + 1; store.playClip("cannon_tick.wav", 0, .35f) }
            if (view.flyAt >= view.flyLen) { view.fly = null; land() } }
        if (view.queued >= 0f && view.fly == null && !finished) { val a = view.queued; view.queued = -1f; if (run.fire(a)) react() }
        // Pops and falls.
        val gi = view.ghosts.iterator(); val r = view.dust.rng
        while (gi.hasNext()) { val g = gi.next()
            if (g.wait > 0f) { g.wait -= dt; continue }
            g.age += dt
            if (g.pop) {
                if (!g.burst) { g.burst = true; val c = cannonInk(g.colour)
                    repeat(9) { val a = r.nextFloat() * 6.283f; val v = 2f + r.nextFloat() * 3.5f; view.dust.add(g.x + cos(a) * .3f, g.y + sin(a) * .3f, cos(a) * v, sin(a) * v - 1.2f, .06f + .07f * r.nextFloat(), .45f + .3f * r.nextFloat(), if (it % 3 == 0) Color.White else c, 9f) }
                    view.dust.add(g.x, g.y, 0f, 0f, .35f, .3f, if (g.colour == CannonRules.RAINBOW) Color.White else lerp(c, Color.White, .4f), 0f, 4.5f, kind = 2)
                    if (view.time - view.lastPop > .028f) { view.lastPop = view.time; store.playClip("cannon_pop.wav", min(14, (view.ghosts.count { it.pop && it.burst }) - 1), .5f) } }
                if (g.age > .14f) gi.remove()
            } else {
                g.vy += 34f * dt; g.x += g.vx * dt; g.y += g.vy * dt; g.spin += g.vx * dt * 60f
                if (g.x < .5f) { g.x = .5f; g.vx = abs(g.vx) * .6f }; if (g.x > CannonRules.COLS - .5f) { g.x = CannonRules.COLS - .5f; g.vx = -abs(g.vx) * .6f }
                if (g.y > CannonRules.H + 1f) gi.remove()
            }
        }
        val st = view.stars.iterator()
        while (st.hasNext()) { val s = st.next(); if (s.wait > 0f) { s.wait -= dt; continue }; s.age += dt
            if (s.age >= .75f) { st.remove(); freed = min(run.goal, freed + 1); store.playClip("cannon_star.wav", min(7, freed) * 2, .55f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                repeat(12) { val a = it * .5236f; view.dust.add(CannonRules.COLS / 2f, .2f, cos(a) * 3f, sin(a) * 3f, .07f, .5f, if (it % 2 == 0) CannonGold else Color.White, 0f) } } }
    }
    RunClock(clock, alive = state.activeOutcome == null, onFrame = { dt -> react(); stepView(dt) }) { }

    fun fire(angle: Float) { if (finished) return; if (view.busy) { view.queued = angle; return }; if (run.fire(angle)) react() }
    fun swap() { if (finished || view.busy) return; if (run.swap()) react() }

    val every = run.every; val left = every - misses
    ArcadeTable(tall = .5f..0.62f, wide = .5f..0.66f,
        top = { m, wide -> if (endless) GoalCard(m, if (wide) "Score" else "Score  ·  Best ${max(best, points)}", "$points", if (best > 0) min(1f, points / best.toFloat()) else null, "$left", if (left == 1) "shot" else "shots", low = left <= 1)
            else GoalCard(m, "Level $level", if (wide) "$freed of ${run.goal} stars" else "Free the stars  ·  $freed of ${run.goal}", freed / run.goal.toFloat(), "$left", if (left == 1) "shot" else "shots", low = left <= 1) },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.SwapHoriz, "Swap", ready = !finished && load != next) { swap() } },
            { ToolTile(it, Icons.Rounded.Replay, "Start again", ready = !finished) { store.playTap(); load(if (endless) CannonRules.new(1, true, Random.nextInt(1, 1_000_000)) else CannonRules.new(level, false, 0)) } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) }) }
    ) { _ ->
        val shape = RoundedCornerShape(28.dp)
        Box(Modifier.fillMaxSize().clip(shape).border(3.dp, Look.Cream, shape)
            .arcadeKeys { k, d -> when {
                k in LeftKeys -> { view.keyTurn = if (d) -1 else 0; true }
                k in RightKeys -> { view.keyTurn = if (d) 1 else 0; true }
                k == Key.Spacebar || k == Key.Enter || k in UpKeys -> { if (d) { if (clock.waiting) clock.go(); fire(view.want) }; true }
                k in DownKeys || k == Key.S -> { if (d) swap(); true }
                else -> false } }
            .semantics { contentDescription = "Colour cannon. Loaded: ${CannonNames[(load - 1).coerceIn(0, 5)].takeIf { load != CannonRules.RAINBOW } ?: "rainbow"} ball, next ${CannonNames[(next - 1).coerceIn(0, 5)].takeIf { next != CannonRules.RAINBOW } ?: "rainbow"}. Drag above the cannon to aim, let go to fire. Tap the small ball to swap." }
            .pointerInput(session) { awaitEachGesture {
                val d = awaitFirstDown(); d.consume()
                val u = min(size.width / CannonRules.COLS.toFloat(), size.height / CannonRules.H); val ox = (size.width - u * CannonRules.COLS) / 2; val oy = size.height - u * CannonRules.H
                fun field(p: Offset) = Offset((p.x - ox) / u, (p.y - oy) / u)
                clock.go(); if (finished) return@awaitEachGesture
                val f = field(d.position)
                if (hypot(f.x - CannonNextAt.x, f.y - CannonNextAt.y) < 1.15f) { swap(); return@awaitEachGesture }
                view.aim = f; view.keyAim = false
                try {
                    while (true) {
                        val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break
                        c.consume()
                        val point = field(c.position)
                        if (!c.pressed) {
                            run.aim(point.x, point.y)?.let { fire(it) }
                            break
                        }
                        view.aim = point
                    }
                } finally {
                    view.aim = null
                }
            } }
        ) {
            Canvas(Modifier.fillMaxSize()) { clock.frame; drawCannonField(run, view, sprites, dark, clock.waiting) }
            SparkLayer(sparks, Modifier.fillMaxSize())
            StartCard(clock, "Drag to aim", "Let go to fire", show = !finished && !clock.ran, at = BiasAlignment(0f, .25f))
        }
        Box(Modifier.align(Alignment.TopCenter).padding(top = 64.dp)) { Cheer(cheer) }
    }
}

/** A thick barrel with brass bands and a flared muzzle, from [base] along [dir]. */
private fun DrawScope.drawCannonBarrel(base: Offset, dir: Offset, u: Float) {
    val side = Offset(-dir.y, dir.x); val len = u * 2.05f; val tip = base + dir * len
    fun quad(a: Offset, b: Offset, wa: Float, wb: Float) = Path().apply { val p1 = a + side * wa; val p2 = b + side * wb; val p3 = b - side * wb; val p4 = a - side * wa; moveTo(p1.x, p1.y); lineTo(p2.x, p2.y); lineTo(p3.x, p3.y); lineTo(p4.x, p4.y); close() }
    val metal = Brush.linearGradient(listOf(Color(0xFFA898F0), Color(0xFF5A48B8), Color(0xFF2A1E66), Color(0xFF3E2F88)), base + side * (u * .46f), base - side * (u * .46f))
    drawPath(quad(base + side * (u * .06f) + dir * (u * .12f), tip + side * (u * .06f) + dir * (u * .12f), u * .46f, u * .38f), Color.Black, alpha = .25f)
    drawPath(quad(base, tip - dir * (u * .3f), u * .46f, u * .36f), metal)
    val gold = Brush.linearGradient(listOf(Color(0xFFFFF3C0), Color(0xFFE2A93E), Color(0xFF8A5A12)), base + side * (u * .5f), base - side * (u * .5f))
    drawPath(quad(tip - dir * (u * .34f), tip, u * .42f, u * .5f), gold)
    drawLine(Color(0xFF3A2208), tip - side * (u * .47f), tip + side * (u * .47f), u * .06f, alpha = .5f)
    for (k in listOf(.38f, .62f)) { val p = base + dir * (len * k); val wdt = u * (.47f - k * .1f); drawPath(quad(p - dir * (u * .07f), p + dir * (u * .07f), wdt, wdt), gold) }
    drawLine(Color.White, base + side * (u * .26f) + dir * (u * .3f), tip + side * (u * .22f) - dir * (u * .45f), u * .07f, StrokeCap.Round, alpha = .4f)
}

/** Where the next ball waits, in field units. */
private val CannonNextAt = Offset(CannonRules.CX - 2.6f, CannonRules.CY + .3f)
private val CannonMeterAt = Offset(CannonRules.CX + 2.6f, CannonRules.CY + .3f)

// ==================== DRAWING ====================

private fun DrawScope.drawCannonField(r: CannonRun, v: CannonView, sprites: MatchSprites, dark: Boolean, waiting: Boolean) {
    val u = min(size.width / CannonRules.COLS, size.height / CannonRules.H); val ox = (size.width - u * CannonRules.COLS) / 2; val oy = size.height - u * CannonRules.H
    val t = v.time; v.u = u; v.ox = ox; v.oy = oy
    fun at(x: Float, y: Float) = Offset(ox + x * u, oy + y * u)
    val sh = if (v.shake > 0f) sin(t * 48f) * v.shake * u * .12f else 0f
    drawCannonSky(dark, t, u, oy)
    translate(sh, 0f) {
        // The cluster, sliding to its place when the rail moves.
        val slideY = -v.slide * CannonRules.ROWH
        val px = (u * 1.02f).toInt().coerceAtLeast(4)
        for (i in v.shown.indices) { val value = v.shown[i]; if (value == 0) continue
            val row = i / CannonRules.COLS; val col = i % CannonRules.COLS
            val j = v.jig[i]; val wob = if (j > 0f) sin((1f - j) * 18f) * j * .09f else 0f
            val c = at(CannonRules.x(row, col, v.parity) + v.jx[i] * wob, CannonRules.y(row, v.drop) + slideY + v.jy[i] * wob)
            drawCannonSprite(sprites, value, c, px, u, dark, t + i * .37f)
        }
        drawCannonRail(r, v, dark, u, ox, oy, at(0f, r.rail + slideY).y, t)
        // Aim: dots that follow the bounces, and a ring where the ball will settle.
        val aiming = (v.aim != null || v.keyAim) && !v.busy && !r.done && !r.over && !waiting
        if (aiming) {
            val pts = v.trail; pts.clear(); val cell = r.trace(v.want) { x, y -> pts += x; pts += y }
            val ink = cannonInk(r.load).let { if (r.load == CannonRules.RAINBOW) Color.White else it }
            var acc = 0f; var j = 2
            while (j < pts.size) { val x0 = pts[j - 2]; val y0 = pts[j - 1]; val x1 = pts[j]; val y1 = pts[j + 1]; val d = hypot(x1 - x0, y1 - y0); var s = .55f - acc % .55f
                while (s < d) { val q = at(x0 + (x1 - x0) * s / d, y0 + (y1 - y0) * s / d); val k = acc + s; val fade = (1f - k / 22f).coerceIn(.25f, 1f); val pulse = .8f + .2f * sin(t * 8f - k * 1.3f)
                    drawCircle(Color.Black, u * .11f, q + Offset(u * .02f, u * .03f), alpha = .18f * fade); drawCircle(ink, u * .1f * pulse, q, alpha = fade); drawCircle(Color.White, u * .04f, q - Offset(u * .03f, u * .03f), alpha = .7f * fade); s += .55f }
                acc += d; j += 2 }
            if (cell >= 0) { val c = at(CannonRules.x(cell / CannonRules.COLS, cell % CannonRules.COLS, r.parity), CannonRules.y(cell / CannonRules.COLS, r.drop))
                drawCircle(ink, u * .47f, c, style = Stroke(u * .06f), alpha = .55f + .25f * sin(t * 6f)); drawCircle(ink, u * .47f, c, alpha = .16f) }
        }
        // Balls that pop and fall.
        for (g in v.ghosts) { val c = at(g.x, g.y)
            if (g.pop) { if (g.wait > 0f) drawCannonSprite(sprites, g.colour, c, px, u, dark, t) else { val k = g.age / .14f; drawCannonSprite(sprites, g.colour, c, px, u * (1f + .35f * k), dark, t, alpha = 1f - k) } }
            else if (g.wait > 0f) drawCannonSprite(sprites, g.colour, c, px, u, dark, t) else rotate(g.spin, c) { drawCannonSprite(sprites, g.colour, c, px, u, dark, t, alpha = (1f - (g.y - CannonRules.H + 2.5f) / 3.5f).coerceIn(0f, 1f)) } }
        drawCannonDeck(r, v, sprites, dark, u, ::at, t, px)
        // The ball in flight, with a short bright tail.
        v.fly?.let { p -> var left = v.flyAt; var j = 2
            while (j < p.size) { val d = hypot(p[j] - p[j - 2], p[j + 1] - p[j - 1]); if (left <= d || j + 2 >= p.size) { val k = (left / d).coerceIn(0f, 1f); val x = p[j - 2] + (p[j] - p[j - 2]) * k; val y = p[j - 1] + (p[j + 1] - p[j - 1]) * k
                val dx = (p[j] - p[j - 2]) / d; val dy = (p[j + 1] - p[j - 1]) / d; val c = at(x, y)
                for (q in 1..5) drawCircle(if (v.flyColour == CannonRules.RAINBOW) Color.White else cannonInk(v.flyColour), u * (.42f - q * .06f), c - Offset(dx, dy) * (u * q * .22f), alpha = .3f - q * .05f)
                drawCannonSprite(sprites, v.flyColour, c, px, u, dark, t); break }; left -= d; j += 2 } }
        v.dust.each { m -> val c = at(m.x, m.y); if (m.kind == 2) drawCircle(m.color, m.r * u, c, style = Stroke(u * .07f * (1f - m.k)), alpha = (1f - m.k) * .8f) else drawCircle(m.color, m.r * u, c, alpha = 1f - m.k) }
        for (s in v.stars) { if (s.wait > 0f) continue; val k = (s.age / .75f).coerceIn(0f, 1f); val e = k * k * (3 - 2 * k)
            val from = at(s.x, s.y); val to = Offset(size.width / 2, u * .3f); val mid = Offset((from.x + to.x) / 2 + (from.x - to.x) * .4f, min(from.y, to.y) - u * 1.5f)
            val q = Offset((1 - e) * (1 - e) * from.x + 2 * (1 - e) * e * mid.x + e * e * to.x, (1 - e) * (1 - e) * from.y + 2 * (1 - e) * e * mid.y + e * e * to.y)
            drawCircle(SafeBrush.radialGradient(listOf(CannonGold.copy(alpha = .6f), Color.Transparent), q, u * .9f), u * .9f, q); rotate(t * 200f, q) { drawCannonStar(q, u * (.42f + .12f * sin(k * 3.14f)), CannonGold) } }
    }
}

/** The glass sky behind the balls: deep blue at the top fading to dusk, with a soft nebula and faint stars. */
private fun DrawScope.drawCannonSky(dark: Boolean, t: Float, u: Float, oy: Float) {
    val cols = if (dark) listOf(Color(0xFF0C0F2E), Color(0xFF1E1850), Color(0xFF3D2366)) else listOf(Color(0xFF283A8C), Color(0xFF5552B5), Color(0xFFB57DBF))
    drawRect(Brush.verticalGradient(cols))
    for (i in 0 until 3) { val c = Offset(size.width * scatter(i, 71), size.height * (.15f + .6f * scatter(i, 72))); val rr = size.width * (.45f + .3f * scatter(i, 73))
        drawCircle(SafeBrush.radialGradient(listOf(listOf(Color(0xFFFF7FC8), Color(0xFF6FD3FF), Color(0xFFB08CFF))[i].copy(alpha = if (dark) .16f else .22f), Color.Transparent), c, rr), rr, c) }
    for (i in 0 until 46) { val p = Offset(size.width * scatter(i, 74), size.height * scatter(i, 75)); val tw = .5f + .5f * sin(t * (1.2f + scatter(i, 76) * 2f) + i)
        drawCircle(Color.White, u * (.025f + .035f * scatter(i, 77)), p, alpha = (if (dark) .55f else .4f) * (.35f + .65f * tw)) }
    // A big ringed planet low behind the deck.
    val pc = Offset(size.width * .86f, size.height * .74f); val pr = u * 1.6f
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFC9A8), Color(0xFFE0749A), Color(0xFF6A3A86)), pc - Offset(pr * .45f, pr * .45f), pr * 2f), pr, pc, alpha = .5f)
    rotate(-18f, pc) { drawOval(Color(0xFFFFE2C4), pc - Offset(pr * 1.7f, pr * .32f), Size(pr * 3.4f, pr * .64f), style = Stroke(u * .08f), alpha = .35f) }
    // Side walls: the glass edges a ball can bank off.
    for (x in listOf((size.width - u * CannonRules.COLS) / 2, (size.width + u * CannonRules.COLS) / 2)) drawLine(Brush.verticalGradient(listOf(Color.White.copy(alpha = .05f), Color.White.copy(alpha = .35f), Color.White.copy(alpha = .05f))), Offset(x, oy), Offset(x, size.height), u * .06f)
}

/** The brass rail the cluster hangs from, the dark plate above it, and its lamps: one lights for each shot that pops nothing. */
private fun DrawScope.drawCannonRail(r: CannonRun, v: CannonView, dark: Boolean, u: Float, ox: Float, oy: Float, railY: Float, t: Float) {
    val plate = if (dark) listOf(Color(0xFF2A2440), Color(0xFF3A3156)) else listOf(Color(0xFF3B3560), Color(0xFF524A7E))
    drawRect(Brush.verticalGradient(plate, 0f, railY), Offset.Zero, Size(size.width, railY))
    for (i in 0..12) { val x = size.width * i / 12f; drawLine(Color.Black, Offset(x, 0f), Offset(x, railY), u * .03f, alpha = .18f); drawLine(Color.White, Offset(x + u * .04f, 0f), Offset(x + u * .04f, railY), u * .015f, alpha = .07f) }
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .3f)), railY + u * .1f, railY + u * .55f), Offset(0f, railY + u * .1f), Size(size.width, u * .45f))
    val h = u * .3f; val top = railY - h * .55f
    drawRect(Brush.verticalGradient(listOf(Color(0xFFFFF0B8), Color(0xFFE2A93E), Color(0xFF9A6418)), top, top + h), Offset(0f, top), Size(size.width, h))
    drawLine(Color.White, Offset(0f, top + h * .18f), Offset(size.width, top + h * .18f), u * .03f, alpha = .6f)
    for (i in 0..11) { val x = u * .3f + i * (size.width - u * .6f) / 11f; if (abs(x - size.width / 2) < u * 2.4f) continue; drawCircle(Color(0xFF7A4A10), u * .06f, Offset(x, top + h * .5f)); drawCircle(Color(0xFFFFF3C8), u * .025f, Offset(x - u * .015f, top + h * .42f)) }
    // Lamps on the rail: one lights for each shot that pops nothing; when all are lit the rail comes down.
    val n = r.every; val lit = v.misses.coerceAtMost(n); val gap = u * .5f; val x0 = size.width / 2 - gap * (n - 1) / 2; val ly = top + h * .5f
    drawRoundRect(Color(0xFF241A3A), Offset(x0 - u * .34f, ly - u * .2f), Size(gap * (n - 1) + u * .68f, u * .4f), CornerRadius(u * .2f))
    for (i in 0 until n) { val c = Offset(x0 + gap * i, ly); val on = i < lit; val warn = lit >= n - 1
        if (on) drawCircle(SafeBrush.radialGradient(listOf((if (warn) Color(0xFFFF6A5A) else Color(0xFFFFC46A)).copy(alpha = .7f), Color.Transparent), c, u * .4f), u * .4f, c)
        drawCircle(if (on) (if (warn) Color(0xFFFF5A4A) else Color(0xFFFFC23A)) else Color(0xFF4A3E60), u * .12f, c); drawCircle(Color.White, u * .045f, c - Offset(u * .035f, u * .035f), alpha = if (on) .8f else .25f) }
    if (v.railFlash > 0f) drawRect(Color.White, Offset(0f, top), Size(size.width, h), alpha = v.railFlash * .6f)
}

/** The deck at the foot: the line not to cross, the cannon, the next ball and the rainbow meter. */
private fun DrawScope.drawCannonDeck(r: CannonRun, v: CannonView, sprites: MatchSprites, dark: Boolean, u: Float, at: (Float, Float) -> Offset, t: Float, px: Int) {
    val line = at(0f, CannonRules.DANGER).y; val danger = r.danger
    drawLine(if (danger > .6f) Color(0xFFFF6A7A) else Color.White, at(.2f, CannonRules.DANGER), at(CannonRules.COLS - .2f, CannonRules.DANGER), u * .05f, alpha = if (danger > .6f) .55f + .35f * sin(t * 7f) else .22f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(u * .25f, u * .2f)))
    // The deck: walnut with a brass edge.
    val deckTop = at(0f, CannonRules.H - 1.75f).y
    val deck = Path().apply { moveTo(0f, deckTop + u * .5f); cubicTo(size.width * .25f, deckTop - u * .1f, size.width * .75f, deckTop - u * .1f, size.width, deckTop + u * .5f); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
    drawPath(deck, Brush.verticalGradient(if (dark) listOf(Color(0xFF5A3A2A), Color(0xFF2E1C16)) else listOf(Color(0xFF8A5A3A), Color(0xFF4E2E1E)), deckTop, size.height))
    for (i in 0 until 7) { val y = deckTop + u * (.55f + i * .3f); drawLine(Color.Black, Offset(0f, y), Offset(size.width, y + u * .1f * sin(i * 1.7f)), u * .02f, alpha = .12f) }
    drawPath(deck, Brush.horizontalGradient(listOf(Color(0xFFB0782A), Color(0xFFFFE3A0), Color(0xFFB0782A))), style = Stroke(u * .09f))
    // The cannon: a brass turret with a barrel that turns to the aim.
    val c = at(CannonRules.CX, CannonRules.CY); val a = v.angle; val dir = Offset(cos(a), -sin(a)); val back = v.recoil * v.recoil * u * .35f
    drawOval(Color.Black, Offset(c.x - u * 1.15f, c.y + u * .35f), Size(u * 2.3f, u * .65f), alpha = .3f)
    drawCannonBarrel(c - dir * back, dir, u)
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFF4C4), Color(0xFFE6AE48), Color(0xFF8A5A12)), c - Offset(u * .3f, u * .35f), u * 1.1f), u * .8f, c)
    drawCircle(Color(0xFF5A3A0A), u * .8f, c, style = Stroke(u * .04f), alpha = .6f)
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFF2A2050), Color(0xFF120C2A)), c, u * .6f), u * .58f, c)
    if (!r.done && !r.over) {
        val swapK = v.swap; val show = if (v.busy) 0f else 1f
        if (show > 0f) drawCannonSprite(sprites, r.load, c + (CannonNextAt.let { at(it.x, it.y) } - c) * swapK, px, u * (1f - .25f * swapK), dark, t)
    }
    // The next ball in its little brass cup, with a curved arrow: tap to swap.
    val nc = at(CannonNextAt.x, CannonNextAt.y)
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFE9A8), Color(0xFFB27A22)), nc - Offset(u * .2f, u * .2f), u * .8f), u * .56f, nc); drawCircle(Color(0xFF1E1638), u * .44f, nc)
    if (!r.done && !r.over) drawCannonSprite(sprites, r.next, nc, px, u * .78f, dark, t)
    val arc = Rect(nc.x - u * .85f, nc.y - u * .85f, nc.x + u * .85f, nc.y + u * .85f)
    drawArc(Color.White, -70f, -60f, false, arc.topLeft, arc.size, style = Stroke(u * .06f, cap = StrokeCap.Round), alpha = .55f)
    run { val e = nc + Offset(cos((-70f) * PI.toFloat() / 180f), sin((-70f) * PI.toFloat() / 180f)) * (u * .85f); drawLine(Color.White, e, e + Offset(-u * .2f, -u * .02f), u * .06f, StrokeCap.Round, alpha = .55f); drawLine(Color.White, e, e + Offset(-u * .05f, -u * .2f), u * .06f, StrokeCap.Round, alpha = .55f) }
    // The rainbow meter fills with every shot in a row that pops something.
    val mc = at(CannonMeterAt.x, CannonMeterAt.y)
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFE9A8), Color(0xFFB27A22)), mc - Offset(u * .2f, u * .2f), u * .8f), u * .56f, mc); drawCircle(Color(0xFF1E1638), u * .44f, mc)
    val ch = if (r.next == CannonRules.RAINBOW) CannonRules.CHARGE else r.charge
    for (k in 0 until CannonRules.CHARGE) { val on = k < ch; drawArc(if (on) CannonInks[(k * 2) % 6] else Color.White.copy(alpha = .15f), -90f + k * 90f + 6f, 78f, false, mc - Offset(u * .36f, u * .36f), Size(u * .72f, u * .72f), style = Stroke(u * .13f, cap = StrokeCap.Round)) }
    if (r.next == CannonRules.RAINBOW || v.rainbow > 0f) { val g = .6f + .4f * sin(t * 6f); drawCircle(SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .6f * g), Color.Transparent), mc, u * .8f), u * .8f, mc) }
    rotate(t * 40f, mc) { drawCannonStar(mc, u * .16f, Color.White) }
}

// ==================== BALLS ====================

private fun DrawScope.drawCannonSprite(sprites: MatchSprites, value: Int, c: Offset, px: Int, size: Float, dark: Boolean, t: Float, alpha: Float = 1f) {
    val star = value != CannonRules.RAINBOW && value and CannonRules.STAR != 0; val colour = if (value == CannonRules.RAINBOW) value else value and 15
    val img = sprites.get("cb$colour/$star", px * 2, px * 2) { drawCannonBall(Offset(this.size.width / 2, this.size.height / 2), this.size.width / 4f, colour, star) }
    if (star) drawCircle(SafeBrush.radialGradient(listOf(CannonGold.copy(alpha = .45f + .15f * sin(t * 3f)), Color.Transparent), c, size * .8f), size * .8f, c, alpha = alpha)
    putSprite(img, c, size * 2f, size * 2f, alpha)
    if (colour == CannonRules.RAINBOW) rotate(t * 90f, c) { drawCannonStar(c, size * .17f, Color.White.copy(alpha = alpha)) }
}

/** One glass ball of radius [r], lit from the upper left, with its own sign in the middle and a soft shadow. */
private fun DrawScope.drawCannonBall(c: Offset, r: Float, colour: Int, star: Boolean) {
    drawCircle(Color.Black, r * 1.0f, c + Offset(r * .08f, r * .14f), alpha = .28f)
    if (colour == CannonRules.RAINBOW) {
        drawCircle(Brush.sweepGradient(CannonInks + CannonInks.first(), c), r, c)
        drawCircle(SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .85f), Color.White.copy(alpha = .1f), Color.Transparent), c - Offset(r * .25f, r * .3f), r * .9f), r, c)
    } else {
        val ink = cannonInk(colour)
        drawCircle(SafeBrush.radialGradient(listOf(lerp(ink, Color.White, .55f), ink, lerp(ink, Color.Black, .38f)), c - Offset(r * .32f, r * .36f), r * 1.55f), r, c)
        // Light passing through the glass gathers at the lower right.
        drawArc(lerp(ink, Color.White, .45f), 20f, 70f, false, c - Offset(r * .72f, r * .72f), Size(r * 1.44f, r * 1.44f), style = Stroke(r * .12f, cap = StrokeCap.Round), alpha = .6f)
        if (star) { drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFF6C8), CannonGold.copy(alpha = .0f)), c, r * .75f), r * .75f, c); drawCannonStar(c + Offset(0f, r * .04f), r * .5f, CannonGold); drawCircle(CannonGold, r * .93f, c, style = Stroke(r * .1f)) }
        else drawCannonSign(colour, c + Offset(r * .04f, r * .1f), r * .38f, Color.White.copy(alpha = .62f))
    }
    drawCircle(Color.Black, r, c, style = Stroke(r * .05f), alpha = .25f)
    rotate(-35f, c - Offset(r * .36f, r * .44f)) { drawOval(Color.White.copy(alpha = .8f), Offset(c.x - r * .66f, c.y - r * .59f), Size(r * .6f, r * .3f)) }
    drawCircle(Color.White, r * .07f, c + Offset(r * .32f, -r * .5f), alpha = .7f)
}

/** The sign inside a ball, about 2 [s] across. */
private fun DrawScope.drawCannonSign(colour: Int, c: Offset, s: Float, ink: Color) {
    val p = Path()
    when (colour) {
        1 -> { p.moveTo(c.x, c.y + s * .85f); p.cubicTo(c.x - s * 1.25f, c.y - s * .05f, c.x - s * .7f, c.y - s * 1.05f, c.x, c.y - s * .42f); p.cubicTo(c.x + s * .7f, c.y - s * 1.05f, c.x + s * 1.25f, c.y - s * .05f, c.x, c.y + s * .85f); p.close(); drawPath(p, ink) }
        2 -> { drawCircle(ink, s * .48f, c); for (k in 0 until 8) { val a = k * PI.toFloat() / 4; drawLine(ink, c + Offset(cos(a), sin(a)) * (s * .7f), c + Offset(cos(a), sin(a)) * (s * 1.0f), s * .2f, StrokeCap.Round) } }
        3 -> { p.moveTo(c.x - s * .8f, c.y + s * .8f); p.cubicTo(c.x - s * .9f, c.y - s * .4f, c.x, c.y - s * .95f, c.x + s * .85f, c.y - s * .85f); p.cubicTo(c.x + s * .9f, c.y, c.x + s * .3f, c.y + s * .85f, c.x - s * .8f, c.y + s * .8f); p.close(); drawPath(p, ink); drawLine(Color.Black.copy(alpha = .15f), c + Offset(-s * .6f, s * .6f), c + Offset(s * .5f, -s * .5f), s * .1f) }
        4 -> { p.moveTo(c.x, c.y - s); p.cubicTo(c.x + s * .3f, c.y - s * .4f, c.x + s * .78f, c.y, c.x + s * .72f, c.y + s * .38f); p.cubicTo(c.x + s * .62f, c.y + s * 1.0f, c.x - s * .62f, c.y + s * 1.0f, c.x - s * .72f, c.y + s * .38f); p.cubicTo(c.x - s * .78f, c.y, c.x - s * .3f, c.y - s * .4f, c.x, c.y - s); p.close(); drawPath(p, ink) }
        5 -> { p.addOval(Rect(c.x - s * .85f, c.y - s * .85f, c.x + s * .85f, c.y + s * .85f)); val q = Path().apply { addOval(Rect(c.x - s * .45f, c.y - s * 1.05f, c.x + s * 1.15f, c.y + s * .55f)) }; drawPath(Path.combine(PathOperation.Difference, p, q), ink) }
        else -> { for (k in 0 until 5) { val a = k * 2 * PI.toFloat() / 5 - PI.toFloat() / 2; drawCircle(ink, s * .38f, c + Offset(cos(a), sin(a)) * (s * .52f)) }; drawCircle(Color.Black.copy(alpha = .12f), s * .26f, c) }
    }
}

private fun DrawScope.drawCannonStar(c: Offset, s: Float, ink: Color) {
    val p = Path(); for (k in 0 until 10) { val a = k * PI.toFloat() / 5 - PI.toFloat() / 2; val rr = if (k % 2 == 0) s else s * .45f; val q = c + Offset(cos(a), sin(a)) * rr; if (k == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }; p.close()
    drawPath(p, ink); drawPath(p, Color(0xFFB8860B), style = Stroke(s * .08f), alpha = .6f * ink.alpha)
}

// ==================== COVER AND GUIDE ====================

internal val ColourCannonCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val w = size.width; val h = size.height; val u = min(w * .86f / 6.6f, h * .86f / 4.6f); val ox = w / 2 - u * 3.3f; val oy = h / 2 - u * 2.3f
    val rows = listOf(listOf(1, 1, 4, 4, 2, 2), listOf(3, 1, 4 + CannonRules.STAR, 2, 5), listOf(3, 3, 6, 5, 5, 0))
    for ((r, line) in rows.withIndex()) for ((c, v) in line.withIndex()) if (v != 0) drawCannonBall(Offset(ox + (c + .55f + if (r % 2 == 1) .5f else 0f) * u, oy + (r * .87f + .5f) * u), u * .5f, v and 15, v and CannonRules.STAR != 0)
    val c = Offset(w / 2, oy + u * 4.35f); val dir = Offset(.42f, -.907f)
    drawCannonBarrel(c, dir, u * .85f)
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFF4C4), Color(0xFFE6AE48), Color(0xFF8A5A12)), c - Offset(u * .3f, u * .35f), u), u * .72f, c)
    drawCannonBall(c, u * .48f, 4, false)
    for (j in 1..5) drawCircle(cannonInk(4), u * .09f, c + dir * (u * (1.7f + j * .45f)), alpha = 1f - j / 6f)
}

private fun DrawScope.cannonDemo(t: Float): Pair<Float, Offset> { val u = min(size.width / CannonRules.COLS, size.height / 11f); drawCannonSky(Look.dark, t, u, 0f); return u to Offset((size.width - u * CannonRules.COLS) / 2, 0f) }

internal val ColourCannonGuide = arcadeGuide(
    GuidePage("Drag to aim", "Touch and drag above the cannon. The dotted line shows the way, even off the walls. Let go to fire.", 3.2f) { t, _ ->
        val (u, o) = cannonDemo(t); for (c in 0 until 9) drawCannonBall(o + Offset((c + .5f) * u, u * .7f), u * .5f, 1 + (c / 3) % 3, false)
        val cn = o + Offset(4.5f * u, size.height - u * 1.2f); val a = 1.15f + .35f * sin(t * 1.6f); var p = cn; var d = Offset(cos(a), -sin(a))
        for (j in 1..14) { p += d * (u * .55f); if (p.x < o.x + u * .5f || p.x > o.x + u * 8.5f) d = Offset(-d.x, d.y); if (p.y < u * 1.4f) break; drawCircle(cannonInk(2), u * .1f, p, alpha = 1f - j / 16f) }
        drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFF4C4), Color(0xFFB27A22)), cn - Offset(u * .2f, u * .2f), u), u * .7f, cn); drawCannonBall(cn, u * .45f, 2, false)
        drawFinger(cn + Offset(cos(a), -sin(a)) * (u * 4.2f), u * 1.3f, 1f, true)
    },
    GuidePage("Three or more pop", "Land a ball on two or more of its colour and they burst. Each colour has its own sign.", 3f) { t, _ ->
        val (u, o) = cannonDemo(t); val y = o.y + u * 3f
        val popped = t > 1.3f; for (c in 0 until 2) if (!popped) drawCannonBall(o + Offset((3.5f + c) * u, y), u * .5f, 4, false) else { val k = ((t - 1.3f) / .3f).coerceIn(0f, 1f); if (k < 1f) drawCircle(cannonInk(4), u * (.5f + k * .5f), o + Offset((3.5f + c) * u, y), style = Stroke(u * .08f * (1 - k))) }
        for (c in listOf(1, 2, 6, 7)) drawCannonBall(o + Offset((c + .5f) * u, y), u * .5f, if (c < 4) 1 else 3, false)
        if (!popped) { val k = (t / 1.3f).coerceIn(0f, 1f); drawCannonBall(o + Offset(5.5f * u, y + (1f - k) * u * 6f), u * .5f, 4, false) }
    },
    GuidePage("Cut them loose", "Balls that no longer hang from the rail fall away. Free every star to clear a level.", 3.2f) { t, _ ->
        val (u, o) = cannonDemo(t); drawRect(Brush.verticalGradient(listOf(Color(0xFFFFF0B8), Color(0xFF9A6418))), Offset(0f, u * .1f), Size(size.width, u * .3f))
        drawCannonBall(o + Offset(4.5f * u, u * .9f), u * .5f, 2, false); val fall = if (t > 1.2f) (t - 1.2f) * (t - 1.2f) * 10f else 0f
        for (j in 0..2) drawCannonBall(o + Offset((4f + (j % 2)) * u, u * (1.77f + j * .87f) + fall * u), u * .5f, if (j == 1) 5 + CannonRules.STAR else 5, j == 1)
    },
    GuidePage("Mind the rail", "Each shot that pops nothing lights a lamp. When they are all lit, the rail comes down a row.", 3f) { t, _ ->
        val (u, o) = cannonDemo(t); val n = min(6, (t * 2.4f).toInt()); val down = if (n >= 6) min(1f, (t - 2.5f) * 4f) * u * .87f else 0f
        drawRect(Color(0xFF3B3560), Offset.Zero, Size(size.width, u * 1.2f + down)); drawRect(Brush.verticalGradient(listOf(Color(0xFFFFF0B8), Color(0xFF9A6418)), u * 1.1f + down, u * 1.4f + down), Offset(0f, u * 1.1f + down), Size(size.width, u * .3f))
        for (i in 0 until 6) drawCircle(if (i < n) Color(0xFFFFC23A) else Color(0xFF5A4E70), u * .16f, Offset(size.width / 2 + (i - 2.5f) * u * .6f, u * .75f + down))
        for (c in 0 until 9) drawCannonBall(o + Offset((c + .5f) * u, u * 1.95f + down), u * .5f, 1 + c % 5, false)
    }
)

/** Waits on the screen's own frames rather than a timer thread, so it keeps pace with the game and never races drawing. */
private suspend fun cannonWait(ms: Long) { val t0 = withFrameMillis { it }; while (withFrameMillis { it } - t0 < ms) Unit }
