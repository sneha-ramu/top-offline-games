package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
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
import kotlinx.coroutines.delay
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

private const val TankPi = PI.toFloat()
private val TankBlue = Color(0xFF2F7BEA)
private val TankOrange = Color(0xFFF28A1E)
private enum class TankStage { READY, INTRO, PLAY, HIT }

/** Where the maze and the control pads lie. Upright: pads under (and over, for two) the maze. Wide: pads beside it. */
private class TankLayout(size: Size, val two: Boolean, density: Float) {
    val wide = size.width > size.height * 1.05f
    val pads = ArrayList<Rect>(); val u: Float; val o: Offset
    init {
        val gap = 8f * density
        if (!wide) {
            val ph = min(118f * density, size.height * .22f); val n = if (two) 2 else 1; val room = size.height - ph * n - gap * n
            u = min(size.width / TankMaze.COLS, room / TankMaze.ROWS); val aw = u * TankMaze.COLS; val ah = u * TankMaze.ROWS
            val top = if (two) ph + gap + (room - ah) / 2 else (room - ah) / 2
            o = Offset((size.width - aw) / 2, top)
            pads += Rect(0f, size.height - ph, size.width, size.height); if (two) pads += Rect(0f, 0f, size.width, ph)
        } else {
            val pw = min(170f * density, size.width * .24f); val room = size.width - (pw + gap) * 2
            u = min(room / TankMaze.COLS, size.height / TankMaze.ROWS); val aw = u * TankMaze.COLS; val ah = u * TankMaze.ROWS
            o = Offset((size.width - aw) / 2, (size.height - ah) / 2)
            val ph = min(size.height, 260f * density); pads += Rect(0f, (size.height - ph) / 2, pw, (size.height + ph) / 2); if (two) pads += Rect(size.width - pw, (size.height - ph) / 2, size.width, (size.height + ph) / 2)
        }
    }
    fun at(x: Float, y: Float) = Offset(o.x + x * u, o.y + y * u)
    /** Player 2's pad is turned round on an upright screen so that they can read it from the other side. */
    fun turned(who: Int) = who == 1 && !wide
    fun stick(who: Int): Rect { val p = pads[who]; return if (turned(who)) Rect(p.left + p.width * .36f, p.top, p.right, p.bottom) else Rect(p.left, p.top, p.right - p.width * .36f, p.bottom).let { if (wide) Rect(p.left, p.top, p.right, p.bottom - p.height * .42f) else it } }
    fun fire(who: Int): Rect { val p = pads[who]; return if (turned(who)) Rect(p.left, p.top, p.left + p.width * .36f, p.bottom) else if (wide) Rect(p.left, p.bottom - p.height * .42f, p.right, p.bottom) else Rect(p.right - p.width * .36f, p.top, p.right, p.bottom) }
}

/** A finger on a stick: where it went down and where it is now. */
private class TankStick(var origin: Offset = Offset.Zero, var now: Offset = Offset.Zero, var on: Boolean = false)
private class TankScorch(val x: Float, val y: Float, val r: Float)

private class TankScene(seed: Int, open: Float) {
    var world = TankWorld(TankMaze(seed, open), seed); var stage = TankStage.READY; var since = 0f; var clock = 0f; var idle = 0f
    val sticks = arrayOf(TankStick(), TankStick()); val firing = BooleanArray(2); val keys = HashSet<Key>()
    val motes = Motes(260); val scorch = ArrayList<TankScorch>(); val tracks = Array(2) { ArrayList<Offset>() }
    var shake = 0f; var scorer = -2; var layoutWide = false; var layoutTwoFlip = false; var lens = 1f; var shout = ""; var shoutAt = -9f; var shoutColour = Color.White
}

@Composable
internal fun TankGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { TankRoom(game, state, store, endless) }
}

@Composable
private fun TankRoom(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<DuoSave<TankState>>(store, game.id, session) { d -> d.solo == null || d.solo.endless == endless && (endless || d.solo.level == level) }
    var solo by remember(session) { mutableStateOf(saved?.solo ?: TankState(level, endless, seed = Random.nextInt(1, 1_000_000))) }
    var duo by remember(session) { mutableStateOf(saved?.duo ?: TankState(1, true, true, seed = Random.nextInt(1, 1_000_000))) }
    var two by remember(session) { mutableStateOf(saved?.two ?: false) }; var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { DuoSave(solo, duo, two) }
    val header = BotSkillLevel.fromId(state.config.botSkillId).ordinal
    key(two) {
        TankArena(game, store, if (two) duo else solo, { if (two) duo = it else solo = it }, header, two, endless, finished, state.dailyModeActive, onTwo = { if (it != two) { store.playTap(); two = it } }) { s ->
            if (two || endless) { val n = Tank.next(s); if (!two) store.updateVaultBestScore(game, n.won * 100); if (two) duo = n else solo = n }
            else { finished = true; if (s.winner == 0) store.recordVaultWin(game, 100 + (s.mine - s.theirs) * 40 + level * 10, "Match won!", Tank.stars(s)) else store.recordVaultLoss(game, "The computer wins", if (s.mine == Tank.POINTS - 1) "One round short. Try again" else "Shoot off the walls, and keep moving when shells fly") }
        }
    }
}

private fun tankOpen(s: TankState) = .22f + (s.round % 4) * .07f

@Composable
private fun TankArena(game: VaultGame, store: TopGamesStore, now: TankState, set: (TankState) -> Unit, header: Int, two: Boolean, endless: Boolean, finished: Boolean, daily: Boolean, onTwo: (Boolean) -> Unit, onEnd: (TankState) -> Unit) {
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer()
    val scene = remember { TankScene(now.seed * 31 + now.round, tankOpen(now)) }; val clock = remember { SportClock(Tank.DT) }
    var stage by remember { mutableStateOf(TankStage.READY) }; var cheer by remember { mutableStateOf<String?>(null) }
    val latest by rememberUpdatedState(now); val strength = now.level + if (endless) now.won else 0
    val bot = remember(strength, header, now.round) { TankBot(1, TankBot.mix(strength, header), Random.nextInt()) }
    LaunchedEffect(Unit) { if (now.winner >= 0) { delay(300); onEnd(now) } }
    fun name(who: Int) = if (two) (if (who == 0) "Blue" else "Orange") else if (who == 0) "You" else "The computer"

    fun newRound(s: TankState) { scene.world = TankWorld(TankMaze(s.seed * 31 + s.round, tankOpen(s)), s.seed + s.round); scene.scorch.clear(); scene.tracks.forEach { it.clear() }; scene.motes.clear(); scene.scorer = -2; scene.since = 0f; stage = TankStage.INTRO; scene.shout = "Round ${s.round + 1}"; scene.shoutAt = scene.clock; scene.shoutColour = Color.White; store.playClip("tank_cannon_thump.wav", -7, .35f) }

    fun roundOver() {
        val w = scene.world; val by = if (w.hit2 >= 0) -1 else 1 - w.hit; val s = Tank.point(latest, by); set(s); stage = TankStage.HIT; scene.since = 0f; scene.scorer = by
        scene.shout = if (by < 0) "Both hit" else if (two) "${name(by)} scores" else if (by == 0) "Got them!" else "You were hit"; scene.shoutAt = scene.clock; scene.shoutColour = if (by == 0) TankBlue.lit(.35f) else if (by == 1) TankOrange.lit(.3f) else Color.White
        if (by == 0 || two && by >= 0) store.playClip("crowd_clap.wav", gain = .35f)
        scope.launch {
            if (s.winner >= 0) { delay(1200); if (s.winner == 0 || two) store.playEffect(FoleyEffect.SUGAR_WIN); haptic.performHapticFeedback(HapticFeedbackType.LongPress); if (two || endless) { cheer = if (two) "${name(s.winner)} wins!" else if (s.winner == 0) "You win!" else "The computer wins"; delay(1700); cheer = null }; onEnd(s); if (!two && !endless) return@launch; delay(40); newRound(latest) }
            else { delay(1500); newRound(latest) }
        }
    }

    SportLoop(clock, stage != TankStage.READY && !finished) { dt ->
        val c = scene; val w = c.world; c.clock += dt; c.since += dt; c.shake = max(0f, c.shake - dt * 2.5f); c.motes.step(dt)
        if (stage == TankStage.INTRO && c.since > 1.1f) { stage = TankStage.PLAY; c.since = 0f }
        val live = stage == TankStage.PLAY || stage == TankStage.HIT
        // Sticks and keys to wishes.
        for (who in 0..1) {
            val t = w.tanks[who]; if (who == 1 && !two) continue
            val st = c.sticks[who]; var x = 0f; var y = 0f
            if (st.on) { val r = 34f * c.lens; val d = (st.now - st.origin) / r; x = d.x; y = d.y; if (two && who == 1 && !c.layoutWide) { x = -x; y = -y } }
            val up = if (two) (if (who == 0) setOf(Key.W) else setOf(Key.DirectionUp)) else setOf(Key.W, Key.DirectionUp); val dn = if (two) (if (who == 0) setOf(Key.S) else setOf(Key.DirectionDown)) else setOf(Key.S, Key.DirectionDown)
            val lf = if (two) (if (who == 0) setOf(Key.A) else setOf(Key.DirectionLeft)) else setOf(Key.A, Key.DirectionLeft); val rt = if (two) (if (who == 0) setOf(Key.D) else setOf(Key.DirectionRight)) else setOf(Key.D, Key.DirectionRight)
            if (c.keys.any { it in up }) y -= 1f; if (c.keys.any { it in dn }) y += 1f; if (c.keys.any { it in lf }) x -= 1f; if (c.keys.any { it in rt }) x += 1f
            t.wantX = if (live) x else 0f; t.wantY = if (live) y else 0f
            if (c.firing[who] && live && stage == TankStage.PLAY) { t.fire = true }; c.firing[who] = false
        }
        if (!two && live) bot.drive(w, dt)
        if (stage == TankStage.INTRO) for (t in w.tanks) { t.wantX = 0f; t.wantY = 0f; t.fire = false }
        w.step(dt) { e, x, y, who ->
            when (e) {
                TankEvent.FIRE -> { store.playClip("tank_cannon_thump.wav", if (who == 0) 0 else -2, .5f); val t = w.tanks[who]; repeat(5) { c.motes.add(t.x + cos(t.heading) * .45f, t.y + sin(t.heading) * .45f, cos(t.heading) * .6f + (c.motes.rng.nextFloat() - .5f) * .5f, sin(t.heading) * .6f + (c.motes.rng.nextFloat() - .5f) * .5f, .06f, .45f, Color(0xFFDADFE6), grow = .25f, kind = 1) }; if (who == 0 || two) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                TankEvent.BOUNCE -> { store.playClip("tank_ping.wav", c.motes.rng.nextInt(-2, 3), .22f); repeat(3) { c.motes.add(x, y, (c.motes.rng.nextFloat() - .5f) * 1.6f, (c.motes.rng.nextFloat() - .5f) * 1.6f, .025f, .22f, Color(0xFFFFE08A)) } }
                TankEvent.HIT -> { store.playClip("tank_blast.wav", 0, .8f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); c.shake = 1f; c.scorch += TankScorch(x, y, .42f)
                    val r = c.motes.rng; repeat(26) { val a = r.nextFloat() * 2 * TankPi; val v = .5f + r.nextFloat() * 2.2f; c.motes.add(x, y, cos(a) * v, sin(a) * v, .05f + r.nextFloat() * .07f, .4f + r.nextFloat() * .4f, listOf(Color(0xFFFFD36B), Color(0xFFFF8A2A), Color(0xFFE2402B))[it % 3]) }
                    repeat(12) { val a = r.nextFloat() * 2 * TankPi; c.motes.add(x + cos(a) * .1f, y + sin(a) * .1f, cos(a) * .35f, sin(a) * .35f, .14f, 1.1f + r.nextFloat() * .6f, Color(0xFF3A3A40), grow = .32f, kind = 1) }
                    repeat(8) { val a = r.nextFloat() * 2 * TankPi; c.motes.add(x, y, cos(a) * 2.2f, sin(a) * 2.2f, .05f, .7f, if (who == 0) TankBlue.lit(-.3f) else TankOrange.lit(-.3f), kind = 2, spin = 400f) } }
                TankEvent.SHIELD -> { store.playClip("tank_ping.wav", 5, .5f); repeat(10) { val a = c.motes.rng.nextFloat() * 2 * TankPi; c.motes.add(x, y, cos(a) * 1.4f, sin(a) * 1.4f, .04f, .4f, Color(0xFF9EE6FF)) } }
                TankEvent.PICK -> { store.playClip("tank_pickup.wav", 0, .5f); repeat(12) { val a = it * TankPi / 6; c.motes.add(x, y, cos(a) * 1.2f, sin(a) * 1.2f, .04f, .5f, Color(0xFFFFE27A)) } }
                TankEvent.FIZZLE -> repeat(4) { c.motes.add(x, y, (c.motes.rng.nextFloat() - .5f) * .4f, (c.motes.rng.nextFloat() - .5f) * .4f, .05f, .5f, Color(0xFFB8BCC4), grow = .12f, kind = 1) }
            }
        }
        for ((i, t) in w.tanks.withIndex()) if (t.alive) { val tr = c.tracks[i]; val p = Offset(t.x, t.y); if (tr.isEmpty() || (tr.last() - p).getDistance() > .08f) { tr += p; if (tr.size > 160) tr.removeAt(0) } }
        if (stage == TankStage.PLAY && w.hit >= 0 && w.time - w.hitAt > .9f) roundOver()
        c.idle += dt; if (stage == TankStage.PLAY && !two && c.idle > 14f && w.hit < 0) stage = TankStage.READY
    }

    SportTable(
        top = { m, _ ->
            DuoCard(m, if (two) "Two players  ·  First to ${Tank.POINTS}" else if (endless) "Endless  ·  First to ${Tank.POINTS}" else "Level ${now.level}  ·  First to ${Tank.POINTS}",
                Side(name(0).let { if (it == "The computer") "Computer" else it }, "${now.mine}", scene.scorer == 0, TankBlue) { if (two || endless) TankWins(now.won) }, Side(if (two) "Orange" else "Computer", "${now.theirs}", scene.scorer == 1, TankOrange.lit(-.15f)) { if (two || endless) TankWins(now.lost) })
        },
        tools = { m, wide -> DuoTools(m, wide, two, { if (stage != TankStage.HIT) onTwo(it) }, if (daily || two) null else { mm -> EndlessTool(mm, store, game.id, endless, !finished && stage != TankStage.HIT) }) }, slim = .56f, broad = 1.7f
    ) { _ ->
        Box(Modifier.fillMaxSize()) {
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Tank maze. ${now.mine} to ${now.theirs}. Drag on the stick to drive, press fire to shoot" }
                .arcadeKeys { key, down ->
                    val used = key in setOf(Key.W, Key.A, Key.S, Key.D, Key.DirectionUp, Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight, Key.Spacebar, Key.Enter, Key.F)
                    if (!used) return@arcadeKeys false
                    if (down) { scene.keys += key; scene.idle = 0f; if (stage == TankStage.READY && !finished && latest.winner < 0) { stage = if (scene.world.time > 0f) TankStage.PLAY else TankStage.INTRO; if (stage == TankStage.INTRO) newRound(latest) }
                        if (key == Key.Spacebar || key == Key.F) scene.firing[0] = true; if (key == Key.Enter) scene.firing[if (two) 1 else 0] = true } else scene.keys -= key
                    true
                }
                .pointerInput(two) {
                    awaitPointerEventScope {
                        val owner = HashMap<PointerId, Pair<Int, Boolean>>()
                        while (true) {
                            val e = awaitPointerEvent(); val lay = TankLayout(Size(size.width.toFloat(), size.height.toFloat()), two, density)
                            for (ch in e.changes) {
                                if (ch.pressed && !ch.previousPressed) {
                                    val p = ch.position; var role: Pair<Int, Boolean>? = null
                                    for (who in 0 until lay.pads.size) { if (lay.fire(who).contains(p)) role = who to true else if (lay.stick(who).contains(p)) role = who to false }
                                    if (role == null && !two) role = 0 to false
                                    if (role != null) { owner[ch.id] = role; scene.idle = 0f
                                        if (stage == TankStage.READY && !finished && latest.winner < 0) { if (scene.world.time > 0f) stage = TankStage.PLAY else newRound(latest); store.playTap() }
                                        if (role.second) { scene.firing[role.first] = true } else { val st = scene.sticks[role.first]; st.origin = p; st.now = p; st.on = true } }
                                    ch.consume()
                                }
                                val r = owner[ch.id] ?: continue
                                if (!r.second) scene.sticks[r.first].now = ch.position
                                if (!ch.pressed) { owner.remove(ch.id); if (!r.second) scene.sticks[r.first].on = false }
                                ch.consume()
                            }
                        }
                    }
                }) {
                clock.frame; val lay = TankLayout(size, two, density); scene.layoutWide = lay.wide; scene.layoutTwoFlip = two && !lay.wide; scene.lens = density
                drawTankWorld(lay, scene, clock.blend, ink)
                for (who in 0 until lay.pads.size) drawTankPad(lay, who, scene, two, ink)
            }
            Cheer(cheer)
            if (stage == TankStage.READY && !finished && cheer == null) NotePill(if (now.round == 0 && now.won + now.lost == 0) "Drag on your stick to start" else "Touch to go on", BiasAlignment(0f, .2f))
        }
    }
}

/** Matches won so far, one dot each, at most ten. */
@Composable
private fun TankWins(n: Int) = Canvas(Modifier.fillMaxWidth().height(8.dp)) { val r = size.height / 2; for (i in 0 until min(n, 10)) drawCircle(Color(0xFFE9A91E), r * .9f, Offset(r + i * r * 2.6f, r)); if (n == 0) drawCircle(Look.InkSoft.copy(alpha = .25f), r * .7f, Offset(r, r)) }

// ==================== DRAWING ====================

private class TankPalette(val floor: Color, val floor2: Color, val joint: Color, val top: Color, val side: Color, val edge: Color, val shadow: Color, val glow: Color?)
private val TankDay = TankPalette(Color(0xFFE8D4A6), Color(0xFFDCC392), Color(0xFFC6A877), Color(0xFFC97A4C), Color(0xFF8A4A2C), Color(0xFFEDAA7C), Color(0xFF5A3A1C), null)
private val TankNight = TankPalette(Color(0xFF242B3D), Color(0xFF1E2435), Color(0xFF35405C), Color(0xFF3A4462), Color(0xFF151A28), Color(0xFF63F2FF), Color(0xFF000000), Color(0xFF3BE6FF))
private val tankWork = Path()

private fun DrawScope.drawTankWorld(lay: TankLayout, c: TankScene, blend: Float, ink: TextMeasurer) {
    val pal = if (Look.dark) TankNight else TankDay; val u = lay.u; val w = c.world
    val sh = if (c.shake > 0f) Offset(sin(c.clock * 70f) * c.shake * u * .06f, cos(c.clock * 53f) * c.shake * u * .05f) else Offset.Zero
    translate(sh.x, sh.y) {
        val aw = u * TankMaze.COLS; val ah = u * TankMaze.ROWS; val rim = u * .16f
        // The frame round the yard, raised and lit from the upper left.
        drawRoundRect(Color.Black.copy(alpha = .30f), lay.o + Offset(-rim + u * .06f, -rim + u * .10f), Size(aw + rim * 2, ah + rim * 2), CornerRadius(rim * 1.4f))
        drawRoundRect(Brush.linearGradient(listOf(pal.top.lit(.10f), pal.side.lit(-.1f)), lay.o - Offset(rim, rim), lay.o + Offset(aw + rim, ah + rim)), lay.o - Offset(rim, rim), Size(aw + rim * 2, ah + rim * 2), CornerRadius(rim * 1.4f))
        // Floor slabs, each a slightly different shade, with joints between.
        for (y in 0 until TankMaze.ROWS) for (x in 0 until TankMaze.COLS) {
            val k = scatter(x * 13 + y * 7, w.maze.seed); val p = lay.at(x.toFloat(), y.toFloat())
            drawRect(lerp(pal.floor, pal.floor2, k), p, Size(u, u)); drawRect(pal.joint.copy(alpha = .55f), p, Size(u, u), style = Stroke(max(1f, u * .02f)))
            if (pal.glow == null) { if (k > .7f) drawCircle(pal.joint.copy(alpha = .35f), u * .03f, p + Offset(u * scatter(x, y + 3), u * scatter(y, x + 5))); if (k < .12f) drawOval(Color(0xFF5A4630).copy(alpha = .10f), p + Offset(u * .2f, u * .3f), Size(u * .5f, u * .3f)) }
            else if (k > .8f) drawCircle(pal.glow.copy(alpha = .10f), u * .04f, p + Offset(u * .5f, u * .5f))
        }
        // Scorch marks and tread marks from this round.
        for (s in c.scorch) { val p = lay.at(s.x, s.y); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.Black.copy(alpha = .42f), Color.Transparent), p, s.r * u), s.r * u, p) }
        for (tr in c.tracks) for (j in 1 until tr.size) { val a = lay.at(tr[j - 1].x, tr[j - 1].y); val b = lay.at(tr[j].x, tr[j].y); val d = b - a; val l = d.getDistance(); if (l < .5f || l > u) continue
            // Two faint tread prints, one under each track.
            val n = Offset(-d.y / l, d.x / l) * (Tank.R * u * .62f); val col = (if (pal.glow != null) Color.White else Color(0xFF5A4630)).copy(alpha = .16f * j / tr.size)
            drawLine(col, a + n, b + n, u * .07f); drawLine(col, a - n, b - n, u * .07f) }
        // Walls: a shadow, the side and the top, so they stand up from the floor.
        val t = Tank.WALL * u * 1.25f; val drop = u * .10f
        for (wl in w.maze.walls) { val a = lay.at(wl.ax, wl.ay); val b = lay.at(wl.bx, wl.by); drawLine(pal.shadow.copy(alpha = .28f), a + Offset(drop * .9f, drop * 1.3f), b + Offset(drop * .9f, drop * 1.3f), t * 2.2f, StrokeCap.Square) }
        for (wl in w.maze.walls) { val a = lay.at(wl.ax, wl.ay); val b = lay.at(wl.bx, wl.by); drawLine(pal.side, a + Offset(0f, drop * .5f), b + Offset(0f, drop * .5f), t * 2f, StrokeCap.Square) }
        for (wl in w.maze.walls) {
            val a = lay.at(wl.ax, wl.ay); val b = lay.at(wl.bx, wl.by)
            if (pal.glow != null) drawLine(pal.glow.copy(alpha = .16f), a, b, t * 4.2f, StrokeCap.Square)
            drawLine(pal.top, a, b, t * 2f, StrokeCap.Square)
            val along = (b - a); val l = along.getDistance().coerceAtLeast(1f); val n = Offset(-along.y / l, along.x / l)
            drawLine(pal.edge.copy(alpha = if (pal.glow != null) .9f else .7f), a - n * (t * .7f) * (if (n.y > 0 || n.x > 0) 1f else -1f), b - n * (t * .7f) * (if (n.y > 0 || n.x > 0) 1f else -1f), max(1f, t * .35f), StrokeCap.Square)
            // Block joints along the long walls.
            if (pal.glow == null) { val steps = (l / (u * .5f)).toInt(); for (k in 1 until steps) { val p = a + along * (k / steps.toFloat()); drawLine(pal.side.copy(alpha = .45f), p - n * t, p + n * t, max(1f, u * .015f)) } }
        }
        // Crates.
        for (cr in w.crates) drawTankCrate(lay.at(cr.x, cr.y), u, cr.kind, cr.age, pal)
        // Shells with a short streak.
        for (s in w.shells) {
            val x = s.px + (s.x - s.px) * blend; val y = s.py + (s.y - s.py) * blend; val p = lay.at(x, y); val col = if (s.owner == 0) TankBlue.lit(.45f) else TankOrange.lit(.35f)
            val back = lay.at(x - s.vx * .09f, y - s.vy * .09f); drawLine(col.copy(alpha = .45f), back, p, Tank.SHELL * u * 1.6f, StrokeCap.Round)
            drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(col.copy(alpha = .55f), Color.Transparent), p, Tank.SHELL * u * 4f), Tank.SHELL * u * 4f, p)
            drawCircle(Color(0xFF26262C), Tank.SHELL * u * 1.15f, p + Offset(u * .015f, u * .025f)); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, col), p - Offset(Tank.SHELL * u * .3f, Tank.SHELL * u * .3f), Tank.SHELL * u * 1.3f), Tank.SHELL * u, p)
        }
        for ((i, tk) in w.tanks.withIndex()) if (tk.alive) drawTankBody(lay, tk, i, blend, c.clock) else drawTankWreck(lay.at(tk.x, tk.y), u, i, w.time - w.hitAt)
        c.motes.each { m -> val p = lay.at(m.x, m.y); val k = m.k
            when (m.kind) { 1 -> drawCircle(m.color.copy(alpha = (1f - k) * .55f), m.r * u, p); 2 -> rotate(m.turn, p) { drawRect(m.color.copy(alpha = 1f - k), p - Offset(m.r * u, m.r * u * .6f), Size(m.r * u * 2, m.r * u * 1.2f)) }; else -> drawCircle(m.color.copy(alpha = 1f - k), m.r * u * (1f - k * .5f), p) } }
        val since = c.clock - c.shoutAt; val mid = lay.at(TankMaze.COLS / 2f, TankMaze.ROWS / 2f)
        if (c.layoutTwoFlip) rotate(180f, mid) { drawShout(ink, c.shout, since, mid - Offset(0f, u * 1.6f), u * .62f, c.shoutColour, 1.4f) }
        drawShout(ink, c.shout, since, mid + if (c.layoutTwoFlip) Offset(0f, u * 1.6f) else Offset.Zero, u * .62f, c.shoutColour, 1.4f)
    }
}

/** A tank from above: two treads that roll as it drives, the hull, the turret and the barrel that kicks back when it fires. */
private fun DrawScope.drawTankBody(lay: TankLayout, t: TankBody, who: Int, blend: Float, time: Float) {
    val u = lay.u; val x = t.px + (t.x - t.px) * blend; val y = t.py + (t.py - t.py + (t.y - t.py) * blend); val c = lay.at(x, y)
    var h = t.heading; val col = if (who == 0) TankBlue else TankOrange; val r = Tank.R * u
    drawOval(Color.Black.copy(alpha = .28f), c - Offset(r * 1.05f, r * .85f) + Offset(r * .16f, r * .26f), Size(r * 2.1f, r * 1.7f))
    if (t.shield > 0f) { val a = (if (t.shield < 2f) (sin(time * 20f) * .5f + .5f) else 1f); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0x009EE6FF), Color(0x669EE6FF)), c, r * 1.55f), r * 1.55f, c, alpha = a); drawCircle(Color(0xFFBDF1FF), r * 1.55f, c, style = Stroke(r * .08f), alpha = a) }
    if (t.fast > 0f) for (i in 1..3) { val p = c - Offset(cos(h), sin(h)) * (r * (1.1f + i * .3f)); drawCircle(Color.White.copy(alpha = .22f / i), r * (.18f + .06f * i), p) }
    rotate(h * 57.2958f, c) {
        // Treads, their links sliding past.
        for (s in listOf(-1f, 1f)) {
            val top = c + Offset(-r * 1.02f, s * r * .62f - r * .26f); drawRoundRect(Color(0xFF26262B), top, Size(r * 2.04f, r * .52f), CornerRadius(r * .2f))
            val step = r * .26f; val off = (t.tread * u) % step
            for (k in 0..8) { val lx = top.x + k * step - off; if (lx > top.x + r * .06f && lx < top.x + r * 1.98f) drawLine(Color(0xFF55555E), Offset(lx, top.y + r * .06f), Offset(lx, top.y + r * .46f), r * .07f) }
        }
        // The hull.
        val hullTop = c - Offset(r * .86f, r * .52f)
        drawRoundRect(Brush.linearGradient(listOf(col.lit(.30f), col, col.lit(-.35f)), hullTop, hullTop + Offset(r * 1.7f, r * 1.04f)), hullTop, Size(r * 1.72f, r * 1.04f), CornerRadius(r * .22f))
        drawRoundRect(col.lit(.5f).copy(alpha = .6f), hullTop + Offset(r * .06f, r * .06f), Size(r * 1.6f, r * .92f), CornerRadius(r * .18f), style = Stroke(r * .05f))
        drawRect(col.lit(-.25f), c + Offset(-r * .86f, -r * .1f), Size(r * .14f, r * .2f))
        // The barrel and its recoil.
        val kick = t.recoil * r * .22f
        drawRoundRect(Color(0xFF2E3038), c + Offset(r * .15f - kick, -r * .13f), Size(r * 1.15f, r * .26f), CornerRadius(r * .08f)); drawRoundRect(col.lit(-.15f), c + Offset(r * .15f - kick, -r * .10f), Size(r * 1.10f, r * .20f), CornerRadius(r * .06f))
        drawRoundRect(Color(0xFF2E3038), c + Offset(r * 1.15f - kick, -r * .16f), Size(r * .18f, r * .32f), CornerRadius(r * .05f))
        if (t.recoil > .5f) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF2B0), Color(0x00FF9A2A)), c + Offset(r * 1.5f, 0f), r * .5f * t.recoil), r * .5f * t.recoil, c + Offset(r * 1.5f, 0f))
        // Turret, with a different mark for each side.
        drawCircle(Color.Black.copy(alpha = .3f), r * .50f, c + Offset(r * .05f, r * .08f))
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(col.lit(.45f), col.lit(-.15f)), c - Offset(r * .18f, r * .2f), r * .7f), r * .48f, c)
        if (who == 0) { val st = Path(); for (i in 0 until 10) { val a = i * TankPi / 5 - TankPi / 2; val rr = if (i % 2 == 0) r * .26f else r * .11f; val p = c + Offset(cos(a) * rr, sin(a) * rr); if (i == 0) st.moveTo(p.x, p.y) else st.lineTo(p.x, p.y) }; st.close(); drawPath(st, Color.White.copy(alpha = .92f)) }
        else for (k in listOf(-1f, 1f)) drawLine(Color.White.copy(alpha = .9f), c + Offset(-r * .2f, k * r * .12f), c + Offset(r * .2f, k * r * .12f), r * .09f, StrokeCap.Round)
        if (t.spread > 0) for (k in 0 until t.spread) drawCircle(Color(0xFFFFE27A), r * .07f, c + Offset(-r * .62f, (k - 1) * r * .2f))
    }
}

private fun DrawScope.drawTankWreck(c: Offset, u: Float, who: Int, since: Float) {
    val r = Tank.R * u; val col = (if (who == 0) TankBlue else TankOrange).lit(-.55f)
    drawRoundRect(col, c - Offset(r * .8f, r * .5f), Size(r * 1.6f, r));  drawCircle(Color(0xFF2A2A30), r * .42f, c + Offset(r * .1f, -r * .05f))
    if (since < 3f) for (i in 0..2) { val k = ((since * .8f + i * .33f) % 1f); drawCircle(Color(0xFF55555C).copy(alpha = .35f * (1f - k)), r * (.3f + k * .8f), c + Offset(r * .3f * k, -r * 1.8f * k)) }
}

private fun DrawScope.drawTankCrate(c: Offset, u: Float, kind: TankPower, age: Float, pal: TankPalette) {
    val pop = glide(age, 0f, .35f).let { it + .25f * sin(it * TankPi) }; val s = u * .26f * pop; if (s < 1f) return
    val glow = Color(0xFFFFE27A); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(glow.copy(alpha = .35f + .15f * sin(age * 4f)), Color.Transparent), c, s * 2.4f), s * 2.4f, c)
    drawRoundRect(Color.Black.copy(alpha = .3f), c - Offset(s, s) + Offset(s * .15f, s * .25f), Size(s * 2, s * 2), CornerRadius(s * .2f))
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFFC88B4A), Color(0xFF8E5A2B)), c - Offset(s, s), c + Offset(s, s)), c - Offset(s, s), Size(s * 2, s * 2), CornerRadius(s * .2f))
    drawRoundRect(Color(0xFF6B4120), c - Offset(s * .82f, s * .82f), Size(s * 1.64f, s * 1.64f), CornerRadius(s * .12f), style = Stroke(s * .12f))
    val ic = Color(0xFFFFF4D2); val w = s * .16f
    when (kind) {
        TankPower.SPREAD -> for (k in -1..1) { val a = k * .45f - TankPi / 2; drawLine(ic, c + Offset(0f, s * .45f), c + Offset(0f, s * .45f) + Offset(cos(a), sin(a)) * (s * .95f), w, StrokeCap.Round) }
        TankPower.SHIELD -> { val p = Path().apply { moveTo(c.x, c.y - s * .62f); lineTo(c.x + s * .52f, c.y - s * .38f); quadraticTo(c.x + s * .5f, c.y + s * .35f, c.x, c.y + s * .64f); quadraticTo(c.x - s * .5f, c.y + s * .35f, c.x - s * .52f, c.y - s * .38f); close() }; drawPath(p, ic, style = Stroke(w, join = StrokeJoin.Round)) }
        TankPower.SPEED -> for (k in listOf(-.28f, .22f)) { val p = Path().apply { moveTo(c.x + k * s - s * .25f, c.y - s * .5f); lineTo(c.x + k * s + s * .25f, c.y); lineTo(c.x + k * s - s * .25f, c.y + s * .5f) }; drawPath(p, ic, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    }
}

/** A player's console: a stick well on one side and a big fire button on the other. */
private fun DrawScope.drawTankPad(lay: TankLayout, who: Int, c: TankScene, two: Boolean, ink: TextMeasurer) {
    val p = lay.pads[who]; val col = if (who == 0) TankBlue else TankOrange; val mid = p.center
    val flip = lay.turned(who)
    val body = Rect(p.left + 6.dp.toPx(), p.top + 4.dp.toPx(), p.right - 6.dp.toPx(), p.bottom - 4.dp.toPx()); val rad = CornerRadius(22.dp.toPx())
    drawRoundRect(Color.Black.copy(alpha = .25f), body.topLeft + Offset(0f, 4.dp.toPx()), body.size, rad)
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF3B4152), Color(0xFF232733)), body.top, body.bottom), body.topLeft, body.size, rad)
    drawRoundRect(col.copy(alpha = .8f), body.topLeft, body.size, rad, style = Stroke(2.dp.toPx()))
    val st = lay.stick(who); val fr = lay.fire(who)
    // Stick well: a ring where the thumb starts, a knob that follows it.
    val s = c.sticks[who]; val base = if (s.on && st.contains(s.origin)) s.origin else st.center; val rr = min(st.width, st.height) * .30f
    drawCircle(Color.Black.copy(alpha = .35f), rr * 1.05f, base + Offset(0f, 2.dp.toPx())); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF2A2E3A), Color(0xFF181B24)), base, rr), rr, base); drawCircle(Color.White.copy(alpha = .14f), rr, base, style = Stroke(2.dp.toPx()))
    for (k in 0 until 4) { val a = k * TankPi / 2; drawCircle(Color.White.copy(alpha = .22f), 2.5.dp.toPx(), base + Offset(cos(a), sin(a)) * (rr * .78f)) }
    val pull = if (s.on) (s.now - s.origin).let { d -> val l = d.getDistance(); if (l > rr * .9f) d * (rr * .9f / l) else d } else Offset.Zero
    val knob = base + pull; drawCircle(Color.Black.copy(alpha = .35f), rr * .5f, knob + Offset(0f, 3.dp.toPx())); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(col.lit(.5f), col, col.lit(-.35f)), knob - Offset(rr * .15f, rr * .18f), rr * .65f), rr * .48f, knob); drawCircle(Color.White.copy(alpha = .5f), rr * .48f, knob, style = Stroke(1.5.dp.toPx()))
    // Fire.
    val fc = fr.center; val fr2 = min(fr.width, fr.height) * .34f; val pressed = c.firing[who]
    drawCircle(Color.Black.copy(alpha = .4f), fr2 * 1.08f, fc + Offset(0f, 4.dp.toPx())); drawCircle(Color(0xFF7A1C1C), fr2 * 1.08f, fc)
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFF8A7A), Color(0xFFE0392B), Color(0xFF9E1E16)), fc - Offset(fr2 * .3f, fr2 * .35f), fr2 * 1.4f), fr2 * (if (pressed) .92f else 1f), fc + Offset(0f, if (pressed) 2.dp.toPx() else 0f))
    rotate(if (flip) 180f else 0f, fc) { boardWords(ink, "Fire", fc, 15f, Color.White, shadow = true) }
    rotate(if (flip) 180f else 0f, mid) { val lbl = if (two) (if (who == 0) "Blue" else "Orange") else "Drive"; boardWords(ink, lbl, if (flip) Offset(mid.x, body.bottom - 14.dp.toPx()) .let { Offset(2 * mid.x - it.x, 2 * mid.y - it.y) } else Offset(base.x, body.top + 14.dp.toPx()), 12f, Color.White.copy(alpha = .6f)) }
}

// ==================== HOW TO PLAY AND COVER ====================

internal val TankGuide = listOf(
    GuidePage("Drag to drive", "Hold your stick and drag the way you want to go. The tank turns and rolls that way.", 3.2f) { t, ink ->
        val lay = TankLayout(size, false, density); val c = TankScene(7, .3f); val w = c.world; w.tanks[0].x = 2.5f; w.tanks[0].y = 7.5f
        var k = 0f; while (k < t) { w.tanks[0].wantX = .6f * sin(k * 1.3f); w.tanks[0].wantY = -.8f; w.step(Tank.DT * 2); k += Tank.DT * 2 }
        drawTankWorld(lay, c, 1f, ink); c.sticks[0].on = true; c.sticks[0].origin = lay.stick(0).center; c.sticks[0].now = c.sticks[0].origin + Offset(.6f * sin(t * 1.3f), -.8f) * (30.dp.toPx()); drawTankPad(lay, 0, c, false, ink); drawFinger(c.sticks[0].now, size.height * .12f, 1f, true)
    },
    GuidePage("Shells bounce", "Every shell bounces off the walls. Use them to shoot round corners, but mind your own.", 3.4f) { t, ink ->
        val lay = TankLayout(size, false, density); val c = TankScene(11, .3f); val w = c.world; w.tanks[0].x = 1.5f; w.tanks[0].y = 7.5f; w.tanks[0].heading = -1.0f; w.tanks[1].x = 5.5f; w.tanks[1].y = 1.5f
        var k = 0f; var fired = false; while (k < t) { if (!fired && k > .4f) { w.tanks[0].fire = true; fired = true }; w.step(Tank.DT); k += Tank.DT }
        drawTankWorld(lay, c, 1f, ink); drawTankPad(lay, 0, c, false, ink); if (t in .1f..1f) drawFinger(lay.fire(0).center, size.height * .12f, 1f, t > .4f)
    },
    GuidePage("Crates help", "Drive over a crate: three shells at once, a shield for one hit, or more speed.", 3.0f) { t, ink ->
        val lay = TankLayout(size, false, density); val c = TankScene(5, .3f); val w = c.world
        w.crates += TankCrate(1.5f, 4.5f, TankPower.SPREAD); w.crates += TankCrate(3.5f, 4.5f, TankPower.SHIELD); w.crates += TankCrate(5.5f, 4.5f, TankPower.SPEED); for (cr in w.crates) cr.age = t + 1f
        w.tanks[0].shield = 5f; drawTankWorld(lay, c, 1f, ink); drawTankPad(lay, 0, c, false, ink)
    },
    GuidePage("Two players, one screen", "Choose Two players and sit face to face. Each holds the console on their side.", 3.0f) { t, ink ->
        val lay = TankLayout(size, true, density); val c = TankScene(3, .3f); val w = c.world; var k = 0f
        while (k < t) { w.tanks[0].wantX = sin(k); w.tanks[0].wantY = -.6f; w.tanks[1].wantX = -sin(k * 1.2f); w.tanks[1].wantY = .6f; w.step(Tank.DT * 2); k += Tank.DT * 2 }
        c.layoutTwoFlip = true; drawTankWorld(lay, c, 1f, ink); drawTankPad(lay, 0, c, true, ink); drawTankPad(lay, 1, c, true, ink)
    }
)

internal fun DrawScope.drawTankCover() {
    val h = min(size.width, size.height) * .9f; val c = center
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFFF1DDB0), Color(0xFFCFAE78)), c - Offset(h * .5f, h * .5f), c + Offset(h * .5f, h * .5f)), c - Offset(h * .5f, h * .5f), Size(h, h), CornerRadius(h * .18f))
    for (y in 0 until 3) for (x in 0 until 3) drawRect(Color(0xFFBFA273).copy(alpha = .5f), c - Offset(h * .5f, h * .5f) + Offset(x * h / 3, y * h / 3), Size(h / 3, h / 3), style = Stroke(h * .006f))
    for ((a, b) in listOf(Offset(-.5f, -.17f) to Offset(.0f, -.17f), Offset(.17f, .5f) to Offset(.17f, .0f))) { drawLine(Color(0xFFB98D58), c + a * h + Offset(0f, h * .02f), c + b * h + Offset(0f, h * .02f), h * .06f); drawLine(Color(0xFFF7E6BE), c + a * h, c + b * h, h * .05f) }
    // A shell's path off the wall.
    val p0 = c + Offset(-h * .18f, h * .18f); val p1 = c + Offset(h * .04f, -h * .14f); val p2 = c + Offset(h * .30f, h * .02f); val dash = PathEffect.dashPathEffect(floatArrayOf(h * .04f, h * .03f))
    drawLine(TankBlue.copy(alpha = .55f), p0, p1, h * .02f, StrokeCap.Round, dash); drawLine(TankBlue.copy(alpha = .55f), p1, p2, h * .02f, StrokeCap.Round, dash)
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, Color(0xFF8DBBFF)), p2, h * .04f), h * .03f, p2)
    drawTankCoverBody(c + Offset(-h * .26f, h * .26f), h * .36f, -.85f, 0)
    drawTankCoverBody(c + Offset(h * .27f, -h * .28f), h * .30f, 2.3f, 1)
    drawRoundRect(Color.White.copy(alpha = .85f), c - Offset(h * .5f, h * .5f), Size(h, h), CornerRadius(h * .18f), style = Stroke(h * .022f))
}

/** Draws one tank about [w] wide with its middle at [c]. */
private fun DrawScope.drawTankCoverBody(c: Offset, w: Float, heading: Float, who: Int) {
    val u = w / (Tank.R * 2.4f); val lay = TankLayout(Size(u * TankMaze.COLS, u * TankMaze.ROWS + 1f), false, 1f)
    val k = u / lay.u; val t = TankBody(0f, 0f, heading)
    val at = lay.at(0f, 0f)
    translate(c.x - at.x, c.y - at.y) { scale(k, k, at) { drawTankBody(lay, t, who, 1f, 0f) } }
}
