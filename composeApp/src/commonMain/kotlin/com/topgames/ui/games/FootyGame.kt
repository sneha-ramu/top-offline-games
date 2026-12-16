package com.topgames.ui.games

import com.topgames.ui.SafeBrush
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.runtime.*
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val FootyPi = PI.toFloat()
private val FootyBlue = Color(0xFF2F6FE0)
private val FootyRed = Color(0xFFE0453A)
private val FootySkins = listOf(Color(0xFFF0C8A0), Color(0xFF9A6440), Color(0xFFD9A47A), Color(0xFF6F4530), Color(0xFFEDBE98), Color(0xFFC98B5E))
private val FootyHair = listOf(Color(0xFF3A2416), Color(0xFF15110F), Color(0xFFE0B860), Color(0xFF15110F), Color(0xFFB5672E), Color(0xFF2B1B14))

/** The table seen from above. Upright on a phone; lying with blue on the left when there is width. */
private class FootyLayout(size: Size) {
    val lying = size.width > size.height * 1.1f
    private val rim = .085f; private val end = rim + Footy.DEPTH
    val u = if (lying) min(size.width / (Footy.L + end * 2), size.height / (1f + rim * 2)) else min(size.width / (1f + rim * 2), size.height / (Footy.L + end * 2))
    val inner = if (lying) Size(Footy.L * u, u) else Size(u, Footy.L * u)
    val o = Offset((size.width - inner.width) / 2, (size.height - inner.height) / 2)
    val frame = Rect(o.x - (if (lying) end else rim) * u, o.y - (if (lying) rim else end) * u, o.x + inner.width + (if (lying) end else rim) * u, o.y + inner.height + (if (lying) rim else end) * u)
    fun at(x: Float, y: Float) = if (lying) Offset(o.x + (Footy.L - y) * u, o.y + x * u) else Offset(o.x + x * u, o.y + y * u)
    fun back(p: Offset): Offset { val q = (p - o) / u; return if (lying) Offset(q.y, Footy.L - q.x) else q }
    /** How far to turn words so the player of [team] reads them. */
    fun facing(team: Int) = if (team == 0) (if (lying) 90f else 0f) else (if (lying) -90f else 180f)
}

/** Everything that moves on the screen but is not kept. */
private class FootyScene(s: FootyState) {
    var table = Footy.table(s)
    /** The ball's turn as it rolls, as a quaternion. */
    var qw = 1f; var qx = 0f; var qy = 0f; var qz = 0f
    val glow = FloatArray(7) { -9f }; var netAt = -9f; var netSide = -1; var netX = .5f
    val trail = ArrayList<Offset>(); val motes = Motes(200)
    var shout = ""; var shoutAt = -9f; var shoutColour = Color.White; var clock = 0f
    val ready = floatArrayOf(0f, 0f); var botWait = .8f; var stillFor = 0f
    /** Pieces gliding back to their places after a goal: where from, and how far, 0..1. */
    var from: List<Offset>? = null; var back = 1f
    fun reset(s: FootyState) { table = Footy.table(s); trail.clear() }
    fun roll(dt: Float) {
        val b = table.discs[Footy.BALL_PIECE]; val r = Footy.BALL
        val wx = -b.vy / r * dt / 2; val wy = b.vx / r * dt / 2
        val w = qw - (wx * qx + wy * qy); val x1 = qx + wx * qw + wy * qz; val y1 = qy + wy * qw - wx * qz; val z1 = qz + wx * qy - wy * qx
        val l = sqrt(w * w + x1 * x1 + y1 * y1 + z1 * z1); qw = w / l; qx = x1 / l; qy = y1 / l; qz = z1 / l
    }
}

/** What a finger is doing with a piece: which, and the pull so far in pitch units. */
private class FootyAim(val piece: Int, var dx: Float = 0f, var dy: Float = 0f) {
    val long get() = hypot(dx, dy)
    val power get() = ((long - .02f) / .34f).coerceIn(0f, 1f)
    val angle get() = atan2(-dy, -dx)
}

@Composable
internal fun FootyGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { FootyClub(game, state, store, endless) }
}

@Composable
private fun FootyClub(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<DuoSave<FootyState>>(store, game.id, session) { d -> (d.solo == null || d.solo.endless == endless && (endless || d.solo.level == level)) && (d.solo ?: d.duo)?.xs?.size == 7 }
    fun seed() = Random.nextInt(1, 1_000_000)
    var solo by remember(session) { mutableStateOf(saved?.solo ?: Footy.new(level, seed(), endless, false, false)) }
    var duo by remember(session) { mutableStateOf(saved?.duo ?: Footy.new(1, seed(), true, true, false)) }
    var two by remember(session) { mutableStateOf(saved?.two ?: false) }; var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { DuoSave(solo, duo, two) }
    val header = BotSkillLevel.fromId(state.config.botSkillId).ordinal
    key(two) {
        FootyPitch(game, store, if (two) duo else solo, { if (two) duo = it else solo = it }, header, two, endless, finished, state.dailyModeActive, onTwo = { if (it != two) { store.playTap(); two = it } }) { s ->
            if (two || endless) { val n = Footy.next(s); if (!two) store.updateVaultBestScore(game, n.won * 100); if (two) duo = n else solo = n }
            else { finished = true; if (s.winner == 0) store.recordVaultWin(game, 100 + (s.mine - s.theirs) * 40 + level * 10, "Match won!", Footy.stars(s)) else store.recordVaultLoss(game, "The computer wins", if (s.mine == Footy.GOALS - 1) "One goal short. Try again" else "Strike the ball on its far side to send it where you want") }
        }
    }
}

@Composable
private fun FootyPitch(game: VaultGame, store: TopGamesStore, now: FootyState, set: (FootyState) -> Unit, header: Int, two: Boolean, endless: Boolean, finished: Boolean, daily: Boolean, onTwo: (Boolean) -> Unit, onEnd: (FootyState) -> Unit) {
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(); val sparks = remember { Sparks() }
    val scene = remember { FootyScene(now) }; val clock = remember { SportClock(Footy.DT) }
    var shown by remember { mutableStateOf(now) }; var busy by remember { mutableStateOf(false) }; var rolling by remember { mutableStateOf(false) }
    var cheer by remember { mutableStateOf<String?>(null) }; var started by remember { mutableStateOf(!now.rush) }
    // Keeps the picture moving while a goal is shown: the scene's own fields are not watched by Compose.
    var showing by remember { mutableStateOf(false) }
    val aims = remember { mutableStateMapOf<PointerId, FootyAim>() }; var botAim by remember { mutableStateOf<FootyAim?>(null) }
    val latest by rememberUpdatedState(now)
    val strength = now.level + if (endless) now.won else 0
    val k = (Footy.skill(strength) + (header - 1) * .15f).coerceIn(0f, 1f)
    fun name(team: Int) = if (two) (if (team == 0) "Blue" else "Red") else if (team == 0) "You" else "The computer"
    LaunchedEffect(Unit) { if (now.winner >= 0) { busy = true; delay(300); onEnd(now); shown = latest; scene.reset(latest); busy = false } }

    fun sound(what: Touch, a: Disc, b: Disc?, v: Float) {
        val loud = (v / 2.4f).coerceIn(0f, 1f); val ball = scene.table.discs[Footy.BALL_PIECE]
        when (what) {
            Touch.DISC -> if (v > .05f) { if (a === ball || b === ball) store.playClip("footy_ball.wav", 0, .15f + .75f * loud) else store.playClip("footy_clack.wav", (v * 7).toInt() % 3, .12f + .7f * loud)
                scene.glow[scene.table.discs.indexOf(a)] = scene.clock; b?.let { scene.glow[scene.table.discs.indexOf(it)] = scene.clock } }
            Touch.WALL -> if (v > .12f) store.playClip("wood_piece_place_heavy.wav", 4, .06f + .35f * loud)
            else -> {}
        }
    }

    /** A goal: the result is already kept; this is the show. */
    fun goalShow(by: Int, s: FootyState) {
        val b = scene.table.discs[Footy.BALL_PIECE]; scene.netAt = scene.clock; scene.netSide = 1 - by; scene.netX = b.x
        showing = true; scope.launch { delay(2200); showing = false }
        scene.shout = "Goal!"; scene.shoutAt = scene.clock; scene.shoutColour = if (by == 0) FootyBlue.lit(.45f) else FootyRed.lit(.4f)
        store.playClip("net_swish.wav", 0, .7f); store.playClip("ref_whistle.wav", 0, .5f); store.playClip(if (by == 0 || two) "crowd_cheer.wav" else "crowd_ooh.wav", gain = .55f)
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        val r = scene.motes.rng; val gy = if (by == 0) -.02f else Footy.L + .02f
        repeat(46) { val a = r.nextFloat() * FootyPi + (if (by == 0) FootyPi else 0f); val v = .3f + r.nextFloat() * .9f
            scene.motes.add(b.x, gy, cos(a) * v, sin(a) * v, .008f + r.nextFloat() * .01f, .9f + r.nextFloat() * .6f, listOf(Color(0xFFFFE27A), if (by == 0) FootyBlue.lit(.3f) else FootyRed.lit(.25f), Color.White)[it % 3], pull = 0f, kind = 1, spin = 400f) }
        if (s.winner < 0) store.playEffect(FoleyEffect.SUGAR_WIN, if (by == 0 || two) 2 else -3)
    }

    /** Slides every piece back to its kick-off place. */
    suspend fun walkBack(s: FootyState) {
        scene.from = scene.table.discs.map { Offset(it.x, it.y) }; scene.back = 0f; scene.reset(s)
        val go = Animatable(0f); go.animateTo(1f, tween(520, easing = FastOutSlowInEasing)) { scene.back = value }
        scene.from = null; scene.back = 1f
    }

    suspend fun finishMatch(s: FootyState) {
        if (s.winner == 0 || two) store.playEffect(FoleyEffect.SUGAR_WIN)
        cheer = if (two) "${name(s.winner)} wins!" else if (s.winner == 0) "You win!" else "The computer wins"
        delay(if (two || endless) 1700 else 700); onEnd(s)
        if (two || endless) { cheer = null; delay(60); shown = latest; walkBack(latest); started = !latest.rush }
    }

    fun shoot(shot: FootyShot) {
        if (rolling || busy) return
        busy = true; val before = latest; aims.clear(); botAim = null
        scope.launch {
            val done = withContext(Dispatchers.Default) { Footy.play(before, shot) }
            scene.reset(before); Footy.flick(scene.table, shot); store.playClip("footy_flick.wav", 0, .35f + .5f * shot.power); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            set(done.state); rolling = true
            while (rolling) delay(30)
            if (done.goal >= 0) { goalShow(done.goal, done.state); delay(1500); if (done.state.winner >= 0) { finishMatch(done.state); if (!two && !endless) return@launch } else walkBack(done.state) }
            else { delay(120); scene.reset(done.state) }
            shown = latest; busy = false
        }
    }

    // The computer's turn in Turns: think, show the pull, let go.
    LaunchedEffect(shown, busy, finished) {
        if (two || busy || finished || shown.rush || shown.turn != 1 || shown.winner >= 0) return@LaunchedEffect
        val s = latest; val shot = withContext(Dispatchers.Default) { Footy.think(s, 1, k) }; delay(450)
        val a = FootyAim(shot.piece); botAim = a; val go = Animatable(0f)
        val long = .02f + shot.power * .34f
        go.animateTo(1f, tween(560, easing = FastOutSlowInEasing)) { a.dx = -cos(shot.angle) * long * value; a.dy = -sin(shot.angle) * long * value; botAim = FootyAim(a.piece, a.dx, a.dy) }
        delay(140); shoot(shot)
    }

    fun rushFlick(team: Int, shot: FootyShot) {
        if (scene.ready[team] > 0f || busy || !started) return
        scene.ready[team] = Footy.READY; Footy.flick(scene.table, shot); scene.stillFor = 0f; rolling = true
        store.playClip("footy_flick.wav", 0, .35f + .5f * shot.power); if (team == 0 || two) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    SportLoop(clock, (rolling || now.rush && started && !busy || showing) && !finished) { dt ->
        val c = scene; c.clock += dt; c.motes.step(dt)
        if (!rolling && !(now.rush && started)) return@SportLoop
        val t = c.table
        if (now.rush && !busy) {
            for (i in 0..1) c.ready[i] = max(0f, c.ready[i] - dt)
            if (!two && c.ready[1] <= 0f) { c.botWait -= dt; if (c.botWait <= 0f) { val r = Random(c.clock.toBits()); rushFlick(1, Footy.snap(t.discs.map { it.x }, t.discs.map { it.y }, 1, k, r)); c.botWait = .25f + (1f - k) * .9f + r.nextFloat() * .5f } }
        }
        t.step(dt) { what, a, b, v -> sound(what, a, b, v) }; c.roll(dt)
        val ball = t.discs[Footy.BALL_PIECE]; val p = Offset(ball.x, ball.y)
        if (ball.speed > .15f) { if (c.trail.isEmpty() || (c.trail.last() - p).getDistance() > .012f) { c.trail += p; if (c.trail.size > 14) c.trail.removeAt(0) } } else if (c.trail.isNotEmpty()) c.trail.removeAt(0)
        val g = Footy.scorer(t)
        if (g >= 0) {
            t.discs.forEach { it.stop() }; rolling = false
            if (now.rush && !busy) {
                // In Rush the goal is decided here, kept at once, then shown.
                busy = true; val s = Footy.after(latest, t, g, 1 - g); set(s); goalShow(g, s)
                scope.launch { delay(1500); if (s.winner >= 0) { finishMatch(s); if (!two && !endless) return@launch } else walkBack(s); c.ready.fill(0f); c.botWait = .9f; shown = latest; busy = false }
            }
            return@SportLoop
        }
        if (t.still) {
            if (!now.rush) rolling = false
            else { c.stillFor += dt; if (c.stillFor > .25f && rolling) { rolling = false; set(latest.copy(xs = t.discs.map { it.x }, ys = t.discs.map { it.y })) } }
        } else c.stillFor = 0f
        if (!now.rush) clock.pace = if (t.discs.maxOf { it.speed } < .25f) 1.6f else 1f
    }

    val free by rememberUpdatedState(!busy && !finished && shown.winner < 0 && !rolling && !shown.rush && (two || shown.turn == 0))
    fun mayHold(team: Int) = if (latest.rush) !busy && !finished && started && (team == 0 || two) else free && team == shown.turn

    SportTable(
        top = { m, _ ->
            val s = if (now.rush) now else shown; val title = (if (two) "Two players" else if (endless) "Endless" else "Level ${s.level}") + "  ·  First to ${Footy.GOALS}  ·  ${if (s.rush) "Rush" else "Turns"}"
            DuoCard(m, title, Side(if (two) "Blue" else "You", "${s.mine}", !s.rush && s.turn == 0 && s.winner < 0, FootyBlue) { if (two || endless) PartyWins(s.won) },
                Side(if (two) "Red" else "Computer", "${s.theirs}", !s.rush && s.turn == 1 && s.winner < 0, FootyRed) { if (two || endless) PartyWins(s.lost) })
        },
        tools = { m, wide ->
            val quiet = !busy && !rolling
            val rushTile: @Composable (Modifier) -> Unit = { mm -> ToolTile(mm, if (now.rush) Icons.Rounded.Bolt else Icons.Rounded.SwapVert, if (now.rush) "Rush" else "Turns", ready = quiet) { store.playTap(); val s = latest.copy(rush = !latest.rush); set(s); shown = s; started = !s.rush; scene.ready.fill(0f) } }
            if (daily || two) PartyTools(m, wide, listOf("Computer", "Two players"), if (two) 1 else 0, { if (quiet) onTwo(it == 1) }, rushTile, short = listOf("1 player", "2 players"))
            else PartyTools(m, wide, listOf("Computer", "Two players"), 0, { if (quiet) onTwo(it == 1) }, rushTile, { mm -> EndlessTool(mm, store, game.id, endless, !finished && quiet) }, short = listOf("1 player", "2 players"))
        }, slim = .62f, broad = 1.75f
    ) { _ ->
        Box(Modifier.fillMaxSize()) {
            val dark = Look.dark
            Spacer(Modifier.fillMaxSize().drawWithCache { val lay = FootyLayout(size); val pic = bake(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1)) { drawFootyTable(lay, dark) }; onDrawBehind { drawImage(pic) } })
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Finger football table. Blue ${now.mine}, red ${now.theirs}. ${if (now.rush) "Rush: flick whenever your hand is ready" else if (shown.turn == 0) "Blue to flick" else "Red to flick"}. Pull back one of your pieces and let go" }
                .pointerInput(two) {
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent(); val lay = FootyLayout(Size(size.width.toFloat(), size.height.toFloat()))
                            for (ch in e.changes) {
                                val q = lay.back(ch.position)
                                if (ch.pressed && !ch.previousPressed) {
                                    if (latest.rush && !started && !busy && latest.winner < 0) { started = true; scene.ready.fill(0f); scene.botWait = 1.1f; store.playClip("ref_whistle.wav", 0, .5f); scene.shout = "Go!"; scene.shoutAt = scene.clock; scene.shoutColour = Color(0xFFFFE27A); ch.consume(); continue }
                                    // The nearest piece of a side that may play, forgiving a near miss.
                                    val t = scene.table; var best = -1; var bestD = Footy.MAN * 2.3f
                                    for (i in 0..5) { val team = Footy.team(i); if (!mayHold(team) || aims.values.any { it.piece == i }) continue; val d = hypot(t.discs[i].x - q.x, t.discs[i].y - q.y); if (d < bestD) { bestD = d; best = i } }
                                    if (best >= 0) { aims[ch.id] = FootyAim(best); store.playClip("footy_clack.wav", 5, .12f); ch.consume() }
                                    continue
                                }
                                val a = aims[ch.id] ?: continue; val d = scene.table.discs[a.piece]
                                aims[ch.id] = FootyAim(a.piece, q.x - d.x, q.y - d.y); ch.consume()
                                if (!ch.pressed) {
                                    val done = aims.remove(ch.id)!!; val team = Footy.team(done.piece)
                                    if (done.power > .05f && mayHold(team)) { val shot = FootyShot(done.piece, done.angle, done.power); if (latest.rush) rushFlick(team, shot) else shoot(shot) }
                                }
                            }
                        }
                    }
                }) {
                clock.frame; val lay = FootyLayout(size)
                drawFootyPlay(lay, scene, clock.blend, aims.values.toList() + listOfNotNull(botAim), mayHoldNow = { team -> mayHold(team) }, rush = now.rush, ink = ink)
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
            val hint = when {
                cheer != null || finished -> ""
                now.rush && !started && now.winner < 0 -> "Rush: both sides flick at once. Touch to kick off"
                !now.rush && shown.flicks == 0 && shown.mine + shown.theirs == 0 && free -> if (two) "Blue starts: pull back a piece" else "Pull back a piece and let go"
                else -> ""
            }
            // Lying down the pitch fills the height: keep the words off the pieces, at the halfway line's foot.
            BoxWithConstraints(Modifier.fillMaxSize()) { NotePill(hint, BiasAlignment(0f, if (maxWidth > maxHeight * 1.1f) .97f else .5f)) }
        }
    }
}

// ==================== DRAWING ====================

/** The wooden table, the felt pitch and its lines: drawn once and kept. */
private fun DrawScope.drawFootyTable(lay: FootyLayout, dark: Boolean) {
    val u = lay.u; val f = lay.frame; val rad = CornerRadius(u * .07f)
    // Wood frame with a soft shadow on the world, a bevel and grain.
    drawRoundRect(Color.Black.copy(alpha = .28f), f.topLeft + Offset(u * .012f, u * .03f), f.size, rad)
    val wood = if (dark) listOf(Color(0xFF5A3620), Color(0xFF3B2213)) else listOf(Color(0xFF9A6232), Color(0xFF6E4020))
    drawRoundRect(Brush.linearGradient(wood, f.topLeft, f.bottomRight), f.topLeft, f.size, rad)
    clipPath(Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(f, rad)) }) {
        val long = lay.lying; val n = 70
        for (i in 0 until n) { val k = i / n.toFloat(); val wob = scatter(i, 3)
            val col = Color.Black.copy(alpha = .05f + .07f * scatter(i, 8))
            if (long) { val y = f.top + f.height * k; drawLine(col, Offset(f.left, y + sin(k * 40f) * u * .004f), Offset(f.right, y + sin(k * 40f + 2f) * u * .006f), u * (.002f + .004f * wob)) }
            else { val x = f.left + f.width * k; drawLine(col, Offset(x + sin(k * 40f) * u * .004f, f.top), Offset(x + sin(k * 40f + 2f) * u * .006f, f.bottom), u * (.002f + .004f * wob)) } }
        for (i in 0 until 5) { val cx = f.left + f.width * scatter(i, 11); val cy = f.top + f.height * scatter(i, 12); drawOval(Color.Black.copy(alpha = .08f), Offset(cx - u * .03f, cy - u * .012f), Size(u * .06f, u * .024f)) }
    }
    drawRoundRect(Color.White.copy(alpha = .22f), f.topLeft + Offset(u * .006f, u * .006f), Size(f.width - u * .012f, f.height - u * .012f), rad, style = Stroke(u * .006f))
    // Brass screws in the corners.
    for ((cx, cy) in listOf(f.left to f.top, f.right to f.top, f.left to f.bottom, f.right to f.bottom)) { val c = Offset(cx + (if (cx < f.center.x) 1 else -1) * u * .04f, cy + (if (cy < f.center.y) 1 else -1) * u * .04f)
        drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFE9A8), Color(0xFFB8862E), Color(0xFF6E4E18)), c - Offset(u * .006f, u * .006f), u * .018f), u * .015f, c); drawLine(Color(0xFF5A3E12), c - Offset(u * .009f, -u * .009f), c + Offset(u * .009f, -u * .009f), u * .004f) }
    // The pitch: felt with mown stripes, a little darker at the edges.
    val cut = .07f
    val pitch = Path().apply { val pts = listOf(cut to 0f, 1f - cut to 0f, 1f to cut, 1f to Footy.L - cut, 1f - cut to Footy.L, cut to Footy.L, 0f to Footy.L - cut, 0f to cut)
        pts.forEachIndexed { i, (x, y) -> val p = lay.at(x, y); if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; close() }
    // The lip of the frame casts a shadow inside.
    drawPath(pitch, Color(0xFF1F2A14).copy(alpha = .9f))
    val grass = if (dark) listOf(Color(0xFF1E5A33), Color(0xFF17462A)) else listOf(Color(0xFF3DA35A), Color(0xFF2E8A48))
    clipPath(pitch) {
        val c = lay.at(.5f, Footy.L / 2)
        drawRect(SafeBrush.radialGradient(listOf(grass[0].lit(.06f), grass[0], grass[1]), c - Offset(u * .2f, u * .3f), u * 1.2f), lay.o - Offset(u, u), Size(lay.inner.width + 2 * u, lay.inner.height + 2 * u))
        for (i in 0 until 12) if (i % 2 == 0) { val a = lay.at(0f, Footy.L * i / 12f); val b = lay.at(1f, Footy.L * (i + 1) / 12f); drawRect(Color.White.copy(alpha = .055f), Offset(min(a.x, b.x), min(a.y, b.y)), Size(abs(b.x - a.x), abs(b.y - a.y))) }
        for (i in 0 until 400) { val p = lay.at(scatter(i, 21), scatter(i, 22) * Footy.L); drawCircle(Color.Black.copy(alpha = .05f + .05f * scatter(i, 23)), u * .0025f, p) }
        // Shade along the frame: the lip stands up from the felt.
        val lip = u * .03f
        drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .30f), Color.Transparent), lay.o.y, lay.o.y + lip), lay.o, Size(lay.inner.width, lip))
        drawRect(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = .26f), Color.Transparent), lay.o.x, lay.o.x + lip), lay.o, Size(lip, lay.inner.height))
    }
    // Painted lines.
    val line = Color.White.copy(alpha = .86f); val w = u * .008f
    fun seg(x0: Float, y0: Float, x1: Float, y1: Float) = drawLine(line, lay.at(x0, y0), lay.at(x1, y1), w, StrokeCap.Round)
    val m = .035f
    drawPath(Path().apply { val pts = listOf(m + .04f to m, 1f - m - .04f to m, 1f - m to m + .04f, 1f - m to Footy.L - m - .04f, 1f - m - .04f to Footy.L - m, m + .04f to Footy.L - m, m to Footy.L - m - .04f, m to m + .04f)
        pts.forEachIndexed { i, (x, y) -> val p = lay.at(x, y); if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; close() }, line, style = Stroke(w))
    seg(m, Footy.L / 2, 1f - m, Footy.L / 2)
    val mid = lay.at(.5f, Footy.L / 2); drawCircle(line, u * .15f, mid, style = Stroke(w)); drawCircle(line, u * .014f, mid)
    for (end in 0..1) {
        val y0 = if (end == 0) m else Footy.L - m; val dir = if (end == 0) 1f else -1f
        fun box(half: Float, deep: Float) { seg(.5f - half, y0, .5f - half, y0 + dir * deep); seg(.5f + half, y0, .5f + half, y0 + dir * deep); seg(.5f - half, y0 + dir * deep, .5f + half, y0 + dir * deep) }
        box(.30f, .22f); box(.15f, .085f); drawCircle(line, u * .011f, lay.at(.5f, y0 + dir * .16f))
        val arcC = lay.at(.5f, y0 + dir * .16f); val start = (if (lay.lying) (if (end == 0) 180f else 0f) else (if (end == 0) 90f else 270f)) - 53f
        drawArc(line, start, 106f, false, arcC - Offset(u * .1f, u * .1f), Size(u * .2f, u * .2f), style = Stroke(w))
        // The net: a dark box with white mesh behind the line, posts at the mouth.
        val a = lay.at(.5f - Footy.GOAL, if (end == 0) 0f else Footy.L); val b = lay.at(.5f + Footy.GOAL, if (end == 0) -Footy.DEPTH else Footy.L + Footy.DEPTH)
        val net = Rect(min(a.x, b.x), min(a.y, b.y), max(a.x, b.x), max(a.y, b.y))
        drawRect(Color(0xFF1B2230), net.topLeft, net.size); drawRect(SafeBrush.radialGradient(listOf(Color(0xFF3A4C3A), Color(0xFF141A22)), net.center, net.maxDimension * .6f), net.topLeft, net.size)
        val step = u * .022f; var x = net.left; while (x <= net.right) { drawLine(Color.White.copy(alpha = .38f), Offset(x, net.top), Offset(x, net.bottom), u * .0025f); x += step }
        var y = net.top; while (y <= net.bottom) { drawLine(Color.White.copy(alpha = .38f), Offset(net.left, y), Offset(net.right, y), u * .0025f); y += step }
        drawRect(Color.White.copy(alpha = .9f), net.topLeft, net.size, style = Stroke(u * .007f))
        for (px in listOf(.5f - Footy.GOAL, .5f + Footy.GOAL)) { val pp = lay.at(px, if (end == 0) 0f else Footy.L); drawCircle(Color.Black.copy(alpha = .3f), u * .016f, pp + Offset(u * .004f, u * .006f)); drawCircle(SafeBrush.radialGradient(listOf(Color.White, Color(0xFFC9CED8)), pp - Offset(u * .004f, u * .004f), u * .02f), u * .014f, pp) }
        // A brass plate with each side's badge on the frame by its goal.
        val team = if (end == 0) 1 else 0; val col = if (team == 0) FootyBlue else FootyRed
        val plate = lay.at(.5f, if (end == 0) -Footy.DEPTH - .045f else Footy.L + Footy.DEPTH + .045f); val pw = u * .2f; val ph = u * .05f
        val pr = if (lay.lying) Rect(plate.x - ph / 2, plate.y - pw / 2, plate.x + ph / 2, plate.y + pw / 2) else Rect(plate.x - pw / 2, plate.y - ph / 2, plate.x + pw / 2, plate.y + ph / 2)
        drawRoundRect(Brush.linearGradient(listOf(Color(0xFFF3D88A), Color(0xFFB88A34)), pr.topLeft, pr.bottomRight), pr.topLeft, pr.size, CornerRadius(u * .012f))
        footyBadge(plate, u * .02f, team, col)
    }
    // Corner flags.
    for ((x, y) in listOf(cut * .45f to cut * .45f, 1f - cut * .45f to cut * .45f, cut * .45f to Footy.L - cut * .45f, 1f - cut * .45f to Footy.L - cut * .45f)) {
        val p = lay.at(x, y); drawCircle(Color.Black.copy(alpha = .25f), u * .008f, p + Offset(u * .006f, u * .008f)); drawLine(Color(0xFFEDEDED), p, p - Offset(0f, u * .05f), u * .005f, StrokeCap.Round)
        drawPath(Path().apply { moveTo(p.x, p.y - u * .05f); lineTo(p.x + u * .035f, p.y - u * .04f); lineTo(p.x, p.y - u * .03f); close() }, Color(0xFFFFD23F))
    }
}

/** A small shield: blue has stripes, red has a ring, so they differ by more than colour. */
private fun DrawScope.footyBadge(c: Offset, r: Float, team: Int, col: Color) {
    val p = Path().apply { moveTo(c.x - r, c.y - r); lineTo(c.x + r, c.y - r); lineTo(c.x + r, c.y + r * .2f); quadraticTo(c.x + r * .6f, c.y + r * .9f, c.x, c.y + r * 1.2f); quadraticTo(c.x - r * .6f, c.y + r * .9f, c.x - r, c.y + r * .2f); close() }
    drawPath(p, col); clipPath(p) { if (team == 0) for (i in -1..1) drawLine(Color.White, Offset(c.x + i * r * .6f, c.y - r), Offset(c.x + i * r * .6f, c.y + r * 1.2f), r * .26f) else drawCircle(Color(0xFFFFE27A), r * .55f, c, style = Stroke(r * .25f)) }
    drawPath(p, Color.Black.copy(alpha = .35f), style = Stroke(r * .12f))
}

/** Pieces, ball, aim and joy: drawn every frame. [still] is the kept state when nothing moves, so the picture matches it exactly. */
private fun DrawScope.drawFootyPlay(lay: FootyLayout, c: FootyScene, blend: Float, aims: List<FootyAim>, mayHoldNow: (Int) -> Boolean, rush: Boolean, ink: TextMeasurer) {
    val u = lay.u; val t = c.table
    fun where(i: Int): Offset {
        val d = t.discs[i]; val from = c.from
        val p = if (from != null) { val k = c.back; Offset(from[i].x + (d.x - from[i].x) * k, from[i].y + (d.y - from[i].y) * k) } else Offset(d.px + (d.x - d.px) * blend, d.py + (d.y - d.py) * blend)
        return lay.at(p.x, p.y)
    }
    val ballAt = where(Footy.BALL_PIECE)
    // Net bulge where the ball went in.
    val since = c.clock - c.netAt
    if (since in 0f..1.2f && c.netSide >= 0) { val k = (1f - since / 1.2f); val ny = if (c.netSide == 0) Footy.L + Footy.DEPTH else -Footy.DEPTH; val p = lay.at(c.netX, ny)
        drawCircle(SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .45f * k), Color.Transparent), p, u * .12f), u * .12f, p) }
    // A faint trail behind a fast ball.
    for ((i, p) in c.trail.withIndex()) { val q = lay.at(p.x, p.y); drawCircle(Color.White.copy(alpha = .12f * i / c.trail.size), Footy.BALL * u * (.5f + .5f * i / c.trail.size), q) }
    // Rings under the pieces that may be flicked, and each side's ready bar in Rush.
    val pulse = .5f + .5f * sin(c.clock * 4f)
    for (i in 0..5) { val team = Footy.team(i); if (!mayHoldNow(team) || (rush && c.ready[team] > 0f)) continue; drawCircle(Color.White.copy(alpha = .25f + .3f * pulse), Footy.MAN * u * 1.28f, where(i), style = Stroke(u * .006f)) }
    // Shadows first, then pieces, ball last.
    for (i in 0..6) { val p = where(i); val r = (if (i == Footy.BALL_PIECE) Footy.BALL else Footy.MAN) * u; drawOval(SafeBrush.radialGradient(listOf(Color.Black.copy(alpha = .42f), Color.Transparent), p + Offset(r * .25f, r * .35f), r * 1.25f), p + Offset(r * .25f, r * .35f) - Offset(r * 1.2f, r * 1.05f), Size(r * 2.4f, r * 2.1f)) }
    for (i in 0..5) {
        val team = Footy.team(i); val dim = rush && c.ready[team] > 0f
        drawFootyMan(where(i), Footy.MAN * u, team, i, ballAt, (1f - (c.clock - c.glow[i]) / .25f).coerceIn(0f, 1f), dim, if (rush) 1f - c.ready[team] / Footy.READY else 1f)
    }
    drawFootyBall(ballAt, Footy.BALL * u, c.qw, c.qx, c.qy, c.qz)
    // Aim: a pull back from the piece, an arrow ahead, and where it will first touch.
    for (a in aims) {
        if (a.power <= 0f) continue
        val d = t.discs[a.piece]; val from = lay.at(d.x, d.y); val team = Footy.team(a.piece); val col = if (team == 0) Color(0xFFBFE0FF) else Color(0xFFFFD0C4)
        val dx = cos(a.angle); val dy = sin(a.angle)
        drawLine(Color.White.copy(alpha = .35f), from, lay.at(d.x + a.dx, d.y + a.dy), u * .006f, StrokeCap.Round)
        val meet = t.look(d, dx, dy); val far = min(meet?.far ?: .6f, .15f + .55f * a.power)
        var k = Footy.MAN * 1.3f; var n = 0
        while (k < far) { val p = lay.at(d.x + dx * k, d.y + dy * k); drawCircle(col.copy(alpha = .85f - .5f * k / far), u * (.009f - .004f * k / far), p); k += .035f; n++ }
        if (meet != null && meet.far <= far + .01f) { val g = lay.at(meet.x, meet.y); drawCircle(Color.White.copy(alpha = .55f), Footy.MAN * u, g, style = Stroke(u * .005f))
            meet.disc?.let { o -> val ox = -meet.nx; val oy = -meet.ny; val s = lay.at(o.x, o.y); drawLine(Color(0xFFFFE27A).copy(alpha = .9f), s, lay.at(o.x + ox * .16f, o.y + oy * .16f), u * .007f, StrokeCap.Round) } }
        val tip = lay.at(d.x + dx * (Footy.MAN * 1.3f + .05f + .12f * a.power), d.y + dy * (Footy.MAN * 1.3f + .05f + .12f * a.power)); val ang = atan2(tip.y - from.y, tip.x - from.x)
        rotate(ang * 180f / FootyPi, tip) { drawPath(Path().apply { moveTo(tip.x + u * .03f, tip.y); lineTo(tip.x - u * .015f, tip.y - u * .022f); lineTo(tip.x - u * .015f, tip.y + u * .022f); close() }, col) }
        drawArc(Color.White.copy(alpha = .3f), -90f, 360f, false, from - Offset(Footy.MAN * u * 1.45f, Footy.MAN * u * 1.45f), Size(Footy.MAN * u * 2.9f, Footy.MAN * u * 2.9f), style = Stroke(u * .012f))
        drawArc(lerp(Color(0xFF7CE38B), Color(0xFFFF7A59), a.power), -90f, 360f * a.power, false, from - Offset(Footy.MAN * u * 1.45f, Footy.MAN * u * 1.45f), Size(Footy.MAN * u * 2.9f, Footy.MAN * u * 2.9f), style = Stroke(u * .012f, cap = StrokeCap.Round))
    }
    // Confetti after a goal.
    c.motes.each { m -> val p = lay.at(m.x, m.y); val a = 1f - m.k; withTransform({ rotate(m.turn, p) }) { drawRect(m.color.copy(alpha = a), p - Offset(m.r * u, m.r * u * .5f), Size(m.r * u * 2f, m.r * u)) } }
    drawShout(ink, c.shout, c.clock - c.shoutAt, lay.at(.5f, Footy.L * .5f), min(size.width * .16f, u * .2f), c.shoutColour, 1.6f)
}

/** One playing piece: a thick plastic cap with a smiling player printed on top whose eyes follow the ball. */
private fun DrawScope.drawFootyMan(c: Offset, r: Float, team: Int, i: Int, ball: Offset, hit: Float, dim: Boolean, ready: Float) {
    val col = if (team == 0) FootyBlue else FootyRed; val dark = col.lit(-.42f); val trim = if (team == 0) Color.White else Color(0xFFFFE27A)
    val k = 1f + .08f * hit
    // The side of the cap, seen a little from the front, then its top.
    drawCircle(dark, r * k, c + Offset(0f, r * .14f))
    drawCircle(SafeBrush.radialGradient(listOf(col.lit(.32f), col, col.lit(-.28f)), c - Offset(r * .35f, r * .4f), r * 1.5f), r * k, c)
    if (team == 0) for (s in 0 until 10) { val a = s * 2 * FootyPi / 10; drawLine(trim.copy(alpha = .9f), c + Offset(cos(a), sin(a)) * (r * .80f), c + Offset(cos(a), sin(a)) * (r * .96f), r * .11f, StrokeCap.Round) }
    else drawCircle(trim, r * .88f, c, style = Stroke(r * .11f))
    // The printed player: shoulders in the shirt, a round face, hair, eyes on the ball.
    val skin = FootySkins[i]; val hair = FootyHair[i]
    val face = c + Offset(0f, -r * .08f)
    drawOval(col.lit(-.12f), Offset(c.x - r * .58f, c.y + r * .12f), Size(r * 1.16f, r * .55f))
    drawLine(trim, Offset(c.x - r * .2f, c.y + r * .22f), Offset(c.x + r * .2f, c.y + r * .22f), r * .07f, StrokeCap.Round)
    drawCircle(SafeBrush.radialGradient(listOf(skin.lit(.18f), skin, skin.lit(-.18f)), face - Offset(r * .14f, r * .16f), r * .6f), r * .42f, face)
    drawArc(hair, 180f, 180f, true, face - Offset(r * .44f, r * .46f), Size(r * .88f, r * .62f))
    if (i % 3 == 1) drawCircle(hair, r * .16f, face + Offset(r * .3f, -r * .3f))
    val look = (ball - face).let { v -> val l = v.getDistance().coerceAtLeast(1f); Offset(v.x / l, v.y / l) * (r * .06f) }
    for (s in listOf(-1f, 1f)) { val e = face + Offset(s * r * .16f, r * .02f); drawCircle(Color.White, r * .1f, e); drawCircle(Color(0xFF241A16), r * .06f, e + look); drawCircle(Color.White, r * .02f, e + look - Offset(r * .02f, r * .02f)) }
    drawArc(Color(0xFF7A2E2A), 20f, 140f, false, face + Offset(-r * .13f, r * .08f), Size(r * .26f, r * .16f), style = Stroke(r * .045f, cap = StrokeCap.Round))
    // A shine on the top, and a grey veil while its side is not ready in Rush.
    drawArc(Color.White.copy(alpha = .40f), 200f, 70f, false, c - Offset(r * .82f, r * .82f), Size(r * 1.64f, r * 1.64f), style = Stroke(r * .09f, cap = StrokeCap.Round))
    if (dim) { drawCircle(Color(0xFF1B2230).copy(alpha = .45f), r * k, c); drawArc(Color.White.copy(alpha = .85f), -90f, 360f * ready.coerceIn(0f, 1f), false, c - Offset(r * 1.1f, r * 1.1f), Size(r * 2.2f, r * 2.2f), style = Stroke(r * .12f, cap = StrokeCap.Round)) }
}

private val FootyPatches: List<FloatArray> = run {
    val g = (1f + sqrt(5f)) / 2f; val raw = ArrayList<FloatArray>()
    for (a in listOf(-1f, 1f)) for (b in listOf(-g, g)) { raw += floatArrayOf(0f, a, b); raw += floatArrayOf(a, b, 0f); raw += floatArrayOf(b, 0f, a) }
    raw.map { v -> val l = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]); floatArrayOf(v[0] / l, v[1] / l, v[2] / l) }
}
private val footyPatchPath = Path()

/** The ball: white leather with black patches that turn as it rolls. */
private fun DrawScope.drawFootyBall(c: Offset, r: Float, w: Float, x: Float, y: Float, z: Float) {
    drawCircle(SafeBrush.radialGradient(listOf(Color.White, Color(0xFFE9ECF2), Color(0xFFA9B0BE)), c - Offset(r * .35f, r * .4f), r * 1.5f), r, c)
    fun turn(v: FloatArray): FloatArray {
        // Rotate by the quaternion (w, x, y, z).
        val tx = 2 * (y * v[2] - z * v[1]); val ty = 2 * (z * v[0] - x * v[2]); val tz = 2 * (x * v[1] - y * v[0])
        return floatArrayOf(v[0] + w * tx + (y * tz - z * ty), v[1] + w * ty + (z * tx - x * tz), v[2] + w * tz + (x * ty - y * tx))
    }
    for (p in FootyPatches) {
        val n = turn(p); if (n[2] < -.1f) continue
        // A small pentagon on the sphere around n, seen from above (z towards the eye).
        val ax = if (abs(n[2]) < .9f) floatArrayOf(-n[1], n[0], 0f) else floatArrayOf(1f, 0f, 0f); val al = sqrt(ax[0] * ax[0] + ax[1] * ax[1] + ax[2] * ax[2]); for (j in 0..2) ax[j] /= al
        val bx = floatArrayOf(n[1] * ax[2] - n[2] * ax[1], n[2] * ax[0] - n[0] * ax[2], n[0] * ax[1] - n[1] * ax[0])
        footyPatchPath.rewind(); val ca = cos(.30f); val sa = sin(.30f)
        for (j in 0 until 5) { val t = j * 2 * FootyPi / 5; val px = n[0] * ca + (ax[0] * cos(t) + bx[0] * sin(t)) * sa; val py = n[1] * ca + (ax[1] * cos(t) + bx[1] * sin(t)) * sa
            val o = c + Offset(px * r, py * r); if (j == 0) footyPatchPath.moveTo(o.x, o.y) else footyPatchPath.lineTo(o.x, o.y) }
        footyPatchPath.close(); drawPath(footyPatchPath, Color(0xFF1E2230).copy(alpha = (n[2] * 2.5f + .25f).coerceIn(0f, 1f)))
    }
    drawCircle(Color.White.copy(alpha = .55f), r * .28f, c - Offset(r * .38f, r * .42f))
    drawCircle(Color.Black.copy(alpha = .25f), r, c, style = Stroke(r * .08f))
}

// ==================== HOW TO PLAY AND COVER ====================

/** A moment on the table for the guide: start from [s], flick, run [t] seconds. */
private fun DrawScope.footyMoment(s: FootyState, t: Float, shot: FootyShot?, at: Float, aim: FootyAim?, ink: TextMeasurer, two: Boolean = false) {
    val lay = FootyLayout(size); val c = FootyScene(s); var k = 0f; var flicked = false; var goalAt = -1f
    while (k < t) { if (shot != null && !flicked && k >= at) { Footy.flick(c.table, shot); flicked = true }; if (flicked && goalAt < 0f) { c.table.step(Footy.DT); c.roll(Footy.DT); if (Footy.scorer(c.table) >= 0) { goalAt = k; c.table.discs.forEach { it.stop() } } }; k += Footy.DT }
    c.clock = t
    if (goalAt >= 0f) { c.netAt = goalAt; c.netSide = 0; c.netX = c.table.discs[Footy.BALL_PIECE].x; c.shout = "Goal!"; c.shoutAt = goalAt; c.shoutColour = FootyBlue.lit(.45f) }
    drawFootyTable(lay, Look.dark)
    drawFootyPlay(lay, c, 1f, listOfNotNull(if (!flicked) aim else null), { team -> team == 0 || two }, false, ink)
}

internal val FootyGuide = listOf(
    GuidePage("Pull back and let go", "Touch one of your pieces, pull back like a catapult and let go. The farther you pull, the harder the flick.", 3.6f) { t, ink ->
        val s = Footy.new(1, 1, false, false, false); val shot = FootyShot(1, -1.25f, .55f); val pull = (t / 1.4f).coerceIn(0f, 1f) * (.02f + .55f * .34f)
        footyMoment(s, t, shot, 1.5f, FootyAim(1, -cos(shot.angle) * pull, -sin(shot.angle) * pull), ink)
        val lay = FootyLayout(size); if (t < 1.6f) { val d = s.xs[1] + -cos(shot.angle) * pull; val e = s.ys[1] + -sin(shot.angle) * pull; drawFinger(lay.at(d, e), size.height * .1f, 1f, true) }
    },
    GuidePage("Strike the far side", "Hit the ball on the side away from the goal and it goes towards the goal. Take turns, one flick each.", 3.6f) { t, ink ->
        val s = Footy.new(1, 1, false, false, false).let { it.copy(xs = it.xs.toMutableList().also { x -> x[6] = .5f; x[1] = .38f; x[3] = .22f; x[4] = .2f; x[5] = .82f }, ys = it.ys.toMutableList().also { y -> y[6] = .42f; y[1] = .64f }) }
        val shot = FootyShot(1, atan2(.42f + Footy.MAN + Footy.BALL - .64f, .5f - .38f), .9f)
        footyMoment(s, t, shot, 1.0f, FootyAim(1, -cos(shot.angle) * .3f * (t / 1f).coerceIn(0f, 1f), -sin(shot.angle) * .3f * (t / 1f).coerceIn(0f, 1f)), ink)
    },
    GuidePage("First to three", "A goal counts when the ball is over the line. The side that let it in kicks off. First to three goals wins.", 3.2f) { t, ink ->
        val s = Footy.new(1, 1, false, false, false).let { it.copy(xs = it.xs.toMutableList().also { x -> x[6] = .5f; x[2] = .5f }, ys = it.ys.toMutableList().also { y -> y[6] = .25f; y[2] = .45f; y[3] = .06f }) }.let { it.copy(xs = it.xs.toMutableList().also { x -> x[3] = .25f }) }
        footyMoment(s, t, FootyShot(2, -FootyPi / 2, .9f), .4f, null, ink)
    },
    GuidePage("Turns or Rush", "Choose Rush and both sides flick at once, as soon as the ring round their pieces is full. Two players hold an end each.", 3.4f) { t, ink ->
        val s = Footy.new(1, 1, true, true, true); val lay = FootyLayout(size); val c = FootyScene(s); var k = 0f; var a = false; var b = false
        while (k < t) { if (!a && k > .3f) { Footy.flick(c.table, FootyShot(1, -1.2f, .7f)); c.ready[0] = Footy.READY; a = true }; if (!b && k > .6f) { Footy.flick(c.table, FootyShot(4, 1.9f, .7f)); c.ready[1] = Footy.READY; b = true }
            c.table.step(Footy.DT); c.roll(Footy.DT); for (i in 0..1) c.ready[i] = max(0f, c.ready[i] - Footy.DT); k += Footy.DT }
        c.clock = t; drawFootyTable(lay, Look.dark); drawFootyPlay(lay, c, 1f, emptyList(), { true }, true, ink)
    }
)

internal fun DrawScope.drawFootyCover() {
    val h = min(size.width, size.height) * .9f; val c = center
    // A round of green felt in a wooden ring, a goal mouth, two caps and the ball between them.
    drawCircle(Color.Black.copy(alpha = .25f), h * .5f, c + Offset(h * .01f, h * .025f))
    drawCircle(Brush.linearGradient(listOf(Color(0xFF9A6232), Color(0xFF5E361A)), c - Offset(h / 2, h / 2), c + Offset(h / 2, h / 2)), h * .5f, c)
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFF4CB866), Color(0xFF2E8A48)), c - Offset(h * .1f, h * .1f), h * .5f), h * .44f, c)
    clipPath(Path().apply { addOval(Rect(c, h * .44f)) }) {
        for (i in -3..3) if (i % 2 == 0) drawRect(Color.White.copy(alpha = .06f), Offset(c.x - h / 2, c.y + i * h * .1f), Size(h, h * .1f))
        drawLine(Color.White.copy(alpha = .85f), Offset(c.x - h / 2, c.y + h * .12f), Offset(c.x + h / 2, c.y + h * .12f), h * .012f)
        drawCircle(Color.White.copy(alpha = .85f), h * .16f, c + Offset(0f, h * .12f), style = Stroke(h * .012f))
        val net = Rect(c.x - h * .17f, c.y - h * .46f, c.x + h * .17f, c.y - h * .33f); drawRect(Color(0xFF1B2230), net.topLeft, net.size)
        var x = net.left; while (x < net.right) { drawLine(Color.White.copy(alpha = .4f), Offset(x, net.top), Offset(x, net.bottom), h * .004f); x += h * .028f }
        var y = net.top; while (y < net.bottom) { drawLine(Color.White.copy(alpha = .4f), Offset(net.left, y), Offset(net.right, y), h * .004f); y += h * .028f }
        drawRect(Color.White, net.topLeft, net.size, style = Stroke(h * .012f))
    }
    val ball = c + Offset(h * .02f, -h * .12f)
    for ((p, team, i) in listOf(Triple(c + Offset(-h * .2f, h * .14f), 0, 1), Triple(c + Offset(h * .22f, -h * .02f), 1, 4))) {
        val r = h * .13f; drawOval(Color.Black.copy(alpha = .3f), p + Offset(-r, -r * .7f) + Offset(r * .2f, r * .4f), Size(r * 2.1f, r * 1.8f)); drawFootyMan(p, r, team, i, ball, 0f, false, 1f)
    }
    drawCircle(Color.Black.copy(alpha = .3f), h * .055f, ball + Offset(h * .012f, h * .018f)); drawFootyBall(ball, h * .055f, .93f, .3f, .2f, 0f)
    // Speed lines behind the ball.
    for (k in 0..2) drawLine(Color.White.copy(alpha = .7f - k * .2f), ball + Offset(-h * (.09f + k * .02f), h * (.08f + k * .03f)), ball + Offset(-h * (.15f + k * .03f), h * (.16f + k * .04f)), h * .012f, StrokeCap.Round)
    drawCircle(Color.White.copy(alpha = .85f), h * .5f, c, style = Stroke(h * .022f))
}
