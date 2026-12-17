package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private val PongRedRubber = Color(0xFFD8322B)
private val PongBlackRubber = Color(0xFF26262C)
private val PongBlue = Color(0xFF2F72D6)
private val PongOrange = Color(0xFFF08A24)
private enum class PongStage { READY, PLAY, POINT }

/** Metres to the screen. Upright: the table runs up the screen, player 0 at the bottom. Wide: it lies across, player 0 on the left. */
private class PongView(val size: Size) {
    val wide = size.width > size.height * 1.05f
    val s = if (wide) min(size.width / (Pong.LEN + 2.6f), size.height / (Pong.WIDE + 1.3f)) else min(size.width / (Pong.WIDE + .9f), size.height / (Pong.LEN + 1.75f))
    val c = Offset(size.width / 2, size.height / 2)
    fun at(x: Float, y: Float, z: Float = 0f) = if (wide) Offset(c.x - y * s, c.y + x * s - z * s * .55f) else Offset(c.x + x * s, c.y + y * s - z * s * .55f)
    /** The point on the table under a finger. */
    fun back(o: Offset) = if (wide) Offset((o.y - c.y) / s, -(o.x - c.x) / s) else Offset((o.x - c.x) / s, (o.y - c.y) / s)
    /** Which player owns a touch: the half of the screen it lands in. */
    fun side(o: Offset) = if (wide) (if (o.x < c.x) 0 else 1) else if (o.y > c.y) 0 else 1
}

private class PongScene(server: Int, seed: Int = Random.nextInt()) {
    var hint = true
    var rally = PongRally(server, seed); var clock = 0f; val motes = Motes(120)
    val trail = ArrayDeque<PongPoint3>(); val fingers = arrayOfNulls<Offset>(2); val keys = HashSet<Key>()
    var shout = ""; var shoutAt = -9f; var shoutColour = Color.White; var shoutSize = 1f; val rings = ArrayList<Triple<Float, Float, Float>>(); var best = 0
    /** Where each paddle rests, in table metres: under the finger, and still there after the finger lifts. */
    val anchor = arrayOf(Offset(0f, Pong.LEN / 2 + .35f), Offset(0f, -Pong.LEN / 2 - .35f))
    /** The last 50 ms of each resting place, to read the swing from; cleared when a finger lands so a jump is not a swing. */
    val track = Array(2) { ArrayDeque<Offset>() }; val fresh = BooleanArray(2)
    /** The ball's coming path for each paddle, worked out once per stroke or bounce. */
    val paths = arrayOfNulls<FloatArray>(2); val pathKey = IntArray(2) { -1 }
    /** How much each player is helped: extra reach, lean, poorest contact. */
    val grace = FloatArray(2); val lean = FloatArray(2); val touch = FloatArray(2)
    /** Praise that pops up where a good shot lands. */
    var pop = ""; var popAt = Offset.Zero; var popT = -9f; var popColour = Color.White; var popBy = 0; val hitSpeed = FloatArray(2)
    var shake = 0f
    /** The last second of play, so a miss can be shown again slowly. */
    val history = ArrayDeque<FloatArray>(); var replay: List<FloatArray>? = null; var replayAt = 0f; var skip = false
    val ghosts = arrayOf(PongPaddle(0f, 0f), PongPaddle(0f, 0f))
    fun replayIndex() = replay?.let { ((clock - replayAt) * PongReplayPace / Pong.DT).toInt().coerceIn(0, it.size - 1) }
}
private class PongPoint3(val x: Float, val y: Float, val z: Float)
private const val PongReplayPace = .4f
private const val PongReplaySeconds = .85f

/** What the screen tests read: the rally in play, where the near paddle rests and is, the score, and how table metres map to window pixels. */
internal object PongSpy {
    var rally: PongRally? = null; var anchor = Offset.Zero; var paddle = Offset.Zero; var mine = 0; var theirs = 0; var returns = 0; var missed = 0; var praise = 0
    var toWindow: (Float, Float) -> Offset = { _, _ -> Offset.Zero }
    fun reset() { rally = null; mine = 0; theirs = 0; returns = 0; missed = 0; praise = 0 }
}

@Composable
internal fun PongGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { PongHall(game, state, store, endless) }
}

@Composable
private fun PongHall(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<DuoSave<PongState>>(store, game.id, session) { d -> d.solo == null || d.solo.endless == endless && (endless || d.solo.level == level) }
    var solo by remember(session) { mutableStateOf(saved?.solo ?: PongState(level, endless, seed = Random.nextInt(1, 1_000_000))) }
    var duo by remember(session) { mutableStateOf(saved?.duo ?: PongState(1, true, true, seed = Random.nextInt(1, 1_000_000))) }
    var two by remember(session) { mutableStateOf(saved?.two ?: false) }; var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { DuoSave(solo, duo, two) }
    val header = BotSkillLevel.fromId(state.config.botSkillId).ordinal
    key(two) {
        PongTable(game, store, if (two) duo else solo, { if (two) duo = it else solo = it }, header, two, endless, finished, state.dailyModeActive, onTwo = { if (it != two) { store.playTap(); two = it } }) { s ->
            if (two || endless) { val n = Pong.next(s); if (!two) store.updateVaultBestScore(game, n.won * 100); if (two) duo = n else solo = n }
            else { finished = true; if (s.winner == 0) store.recordVaultWin(game, 100 + (s.mine - s.theirs) * 10 + level * 10, "Game won!", Pong.stars(s)) else store.recordVaultLoss(game, "Game to the computer", "Swipe forward through the ball for pace; a gentle touch keeps it on the table") }
        }
    }
}

@Composable
private fun PongTable(game: VaultGame, store: TopGamesStore, now: PongState, set: (PongState) -> Unit, header: Int, two: Boolean, endless: Boolean, finished: Boolean, daily: Boolean, onTwo: (Boolean) -> Unit, onEnd: (PongState) -> Unit) {
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer()
    val scene = remember { PongScene(now.server) }; val clock = remember { SportClock(Pong.DT) }
    var stage by remember { mutableStateOf(PongStage.READY) }; var cheer by remember { mutableStateOf<String?>(null) }
    val latest by rememberUpdatedState(now)
    val strength = now.level + if (endless) now.won else 0
    val bot = remember(strength, header) { PongBot(1, kotlin.math.min(1f, kotlin.math.max(0f, Pong.skill(strength) + (header - 1) * .14f)), Random.nextInt()) }
    // A person's help fades as the levels rise; two players on one phone get a fair middle amount each.
    val helpAt = if (two) 3 else strength
    for (who in 0..1) { scene.grace[who] = Pong.grace(helpAt); scene.lean[who] = Pong.lean(helpAt); scene.touch[who] = Pong.touch(helpAt) }
    val help = Pong.help(helpAt)
    LaunchedEffect(Unit) { if (now.winner >= 0) { delay(300); onEnd(now) } }
    fun name(who: Int) = if (two) (if (who == 0) "Blue" else "Orange") else if (who == 0) "You" else "The computer"
    var view by remember { mutableStateOf(PongView(Size(1f, 1f))) }; var origin by remember { mutableStateOf(Offset.Zero) }
    PongSpy.toWindow = { x, y -> origin + view.at(x, y) }; PongSpy.mine = now.mine; PongSpy.theirs = now.theirs

    fun newRally() { scene.rally = PongRally(latest.server, Random.nextInt()); scene.trail.clear(); scene.history.clear(); scene.replay = null; scene.skip = false; stage = PongStage.PLAY
        scene.pathKey.fill(-1); scene.pop = ""
        val srv = latest.server; scene.shout = if (two) "${name(srv)} to serve" else if (srv == 0) "Your serve" else ""; scene.shoutAt = scene.clock; scene.shoutColour = Color.White; scene.shoutSize = 1f }

    fun pointOver(r: PongRally) {
        val by = r.winner; val s = Pong.point(latest, by); set(s); stage = PongStage.POINT; scene.best = max(scene.best, r.hits)
        val missed = r.why == PongWhy.MISSED && (two || by == 1)
        scene.shout = when (r.why) { PongWhy.NET -> "Net"; PongWhy.OUT -> "Out"; else -> if (by == 0 && !two) "Point!" else if (two) "${name(by)} scores" else "Missed" }
        scene.shoutAt = scene.clock; scene.shoutSize = if (missed && !two) .72f else 1f
        scene.shoutColour = if (missed && !two) Color(0xFFFFE9D6) else if (by == 0) PongBlue.lit(.45f) else PongOrange.lit(.3f)
        if (by == 1 && !two && r.why == PongWhy.MISSED) PongSpy.missed++
        // A ball that got past a player is shown again, slowly, from a little before it went by (not on the last point, so a game ends quickly).
        if (missed && s.winner < 0) { val keep = (PongReplaySeconds / Pong.DT).toInt(); scene.replay = scene.history.toList().takeLast(keep).takeIf { it.size > 40 }; scene.replayAt = scene.clock + .35f; scene.skip = false }
        if (by == 0 || two) store.playClip("crowd_clap.wav", gain = if (r.hits > 6) .55f else .3f) else store.playClip("crowd_ooh.wav", gain = .25f)
        scope.launch {
            val wait = if (scene.replay != null) 350 + ((scene.replay!!.size * Pong.DT / PongReplayPace) * 1000).toInt() + 250 else 1150
            var waited = 0; while (waited < wait && !(scene.skip && waited > 300)) { delay(50); waited += 50 }
            scene.replay = null
            if (s.winner >= 0) { if (s.winner == 0 || two) store.playEffect(FoleyEffect.SUGAR_WIN); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                if (two || endless) { cheer = if (two) "${name(s.winner)} wins the game!" else if (s.winner == 0) "Game won!" else "Game to the computer"; delay(1800); cheer = null }
                onEnd(s); if (!two && !endless) return@launch; delay(40) }
            newRally()
        }
    }

    /** The near end of the table each player may stand in. */
    fun keep(who: Int, o: Offset) = Offset(o.x.coerceIn(-1.35f, 1.35f), if (who == 0) o.y.coerceIn(.25f, Pong.LEN / 2 + 1.1f) else o.y.coerceIn(-Pong.LEN / 2 - 1.1f, -.25f))

    /** A light hand: the paddle leans from where it rests towards the ball's coming path, as far as [PongScene.lean] allows. */
    fun leanFor(who: Int, rest: Offset): Offset {
        val c = scene; val r = c.rally; val range = c.lean[who]
        if (range <= 0f || r.winner >= 0 || r.last == who || r.serving && !r.tossed) return Offset.Zero
        val key = r.hits * 100 + r.bounces[0] * 10 + r.bounces[1] + if (r.tossed) 50_000 else 0
        if (c.pathKey[who] != key) { c.paths[who] = Pong.path(r, who); c.pathKey[who] = key }
        val pts = c.paths[who] ?: return Offset.Zero; if (pts.isEmpty()) return Offset.Zero
        var bx = 0f; var by = 0f; var bd = Float.MAX_VALUE; var i = 0
        while (i < pts.size) { val dx = pts[i] - rest.x; val dy = pts[i + 1] - rest.y; val d = dx * dx + dy * dy; if (d < bd) { bd = d; bx = dx; by = dy }; i += 2 }
        val d = kotlin.math.sqrt(bd); if (d < 1e-4f) return Offset.Zero
        val amount = min((d - Pong.PADDLE * .4f).coerceAtLeast(0f), range)
        return Offset(bx / d * amount, by / d * amount)
    }

    SportLoop(clock, stage != PongStage.READY && !finished) { dt ->
        val c = scene; val r = c.rally; c.clock += dt; c.motes.step(dt); c.shake *= exp(-dt * 11f)
        for (who in 0..1) {
            if (who == 1 && !two) continue
            val f = c.fingers[who]; val p = r.paddles[who]; val toward = if (who == 0) -1f else 1f
            // Where the paddle rests: a little ahead of the finger, so the finger never hides it. When the finger lifts it stays put.
            if (f != null) { val w = view.back(f); c.anchor[who] = keep(who, Offset(w.x, w.y + toward * .2f)) }
            else {
                var kx = 0f; var ky = 0f; val ks = c.keys
                if (who == 0) { if (Key.DirectionLeft in ks || Key.A in ks && !two) kx -= 1f; if (Key.DirectionRight in ks || Key.D in ks && !two) kx += 1f; if (Key.DirectionUp in ks || Key.W in ks && !two) ky -= 1f; if (Key.DirectionDown in ks || Key.S in ks && !two) ky += 1f }
                if (kx != 0f || ky != 0f) c.anchor[who] = keep(who, c.anchor[who] + Offset(kx, ky) * (2.4f * dt))
            }
            // The swing is read from the hand over the last 50 ms, not from the paddle's glide.
            val h = c.track[who]; if (c.fresh[who]) { h.clear(); c.fresh[who] = false }
            h.addLast(c.anchor[who]); while (h.size > 13) h.removeFirst()
            var sw = if (h.size >= 4) (h.last() - h.first()) / ((h.size - 1) * dt) else Offset.Zero
            if (sw.getDistance() > 16f) sw = sw / sw.getDistance() * 16f
            if (Key.Spacebar in c.keys && who == 0) sw += Offset(0f, toward * 5f)
            // The paddle glides to its place, leaning towards the ball on early levels.
            val goal = keep(who, c.anchor[who] + leanFor(who, c.anchor[who])); val k = 1f - exp(-dt * 30f)
            p.px = p.x; p.py = p.y; p.x += (goal.x - p.x) * k; p.y += (goal.y - p.y) * k; p.vx = sw.x; p.vy = sw.y
            // A swing forward with the ball in hand serves it.
            if (r.serving && !r.tossed && r.server == who && stage == PongStage.PLAY && p.vy * toward > 2.2f) r.serve(((p.vy * toward - 2f) / 6f).coerceIn(0f, 1f), p.x / .7f) { e, _, _ -> if (e == PongEvent.SERVE) store.playClip("pong_paddle.wav", 0, .55f) }
            r.reach(who, c.grace[who])?.let { q0 ->
                // The paddle reaches out to meet a ball that was only near it.
                val dx = r.x - p.x; val dy = r.y - p.y; val d = hypot(dx, dy); if (d > Pong.PADDLE * .5f) { val m = (d - Pong.PADDLE * .5f) / d * .85f; p.x += dx * m; p.y += dy * m }
                // Early on, a wild swing is tamed a little so it still has a chance to land.
                var sy = p.vy; val fwd = sy * toward; if (fwd > 9f) sy = toward * (9f + (fwd - 9f) * (1f - .6f * help))
                r.strike(who, p.vx, sy, max(q0, c.touch[who])) { _, _, v ->
                    c.hitSpeed[who] = v; if (who == 0 && !two) PongSpy.returns++
                    store.playClip("pong_paddle.wav", if (v > 7f) 2 else 0, (.35f + v * .06f).coerceAtMost(1f)); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    c.shake = max(c.shake, if (v > 8f) 3.2f else if (v > 6f) 1.4f else .5f)
                    if (v > 8f) { val o = Offset(r.x, r.y); repeat(8) { val a = c.motes.rng.nextFloat() * 6.28f; c.motes.add(o.x, o.y, kotlin.math.cos(a) * 1.3f, kotlin.math.sin(a) * 1.3f, .016f, .32f, Color(0xFFFFE27A)) } }
                }
            }
        }
        if (!two && stage != PongStage.READY) bot.drive(r, dt)
        r.step(dt) { e, half, v ->
            when (e) {
                PongEvent.TABLE -> {
                    if (r.winner < 0 || r.time - r.endAt < .5f) store.playClip("pong_table.wav", 0, (.25f + v * .15f).coerceAtMost(.8f)); c.rings += Triple(r.x, r.y, c.clock)
                    // Praise for a good shot from a person, where it lands on the far side.
                    val by = r.last
                    if (r.winner < 0 && !r.serving && half != by && r.bounces[half] == 0 && (two || by == 0)) {
                        val sp = c.hitSpeed[by]
                        val word = if (sp >= 8f) "Smash!" else if ((sp >= 6.2f || abs(r.x) > .6f) && c.clock - c.popT > 1.4f) "Nice!" else ""
                        if (word.isNotEmpty()) { c.pop = word; c.popAt = Offset(r.x, r.y); c.popT = c.clock; c.popBy = by; PongSpy.praise++; c.popColour = if (word == "Smash!") Color(0xFFFFC94A) else Color(0xFF9BE8A8)
                            if (word == "Smash!") { c.shake = max(c.shake, 2.6f); store.playClip("crowd_clap.wav", gain = .28f) } }
                    }
                }
                PongEvent.NET -> store.playClip("pong_net.wav", 0, .6f)
                else -> {}
            }
        }
        if (stage == PongStage.PLAY && r.winner >= 0 && r.time - r.endAt > .25f) pointOver(r)
        c.trail.addLast(PongPoint3(r.x, r.y, r.z)); while (c.trail.size > 10) c.trail.removeFirst()
        c.rings.removeAll { c.clock - it.third > .5f }
        if (c.replay == null && r.tossed) { val a = r.paddles[0]; val b = r.paddles[1]; c.history.addLast(floatArrayOf(r.x, r.y, r.z, a.x, a.y, a.swing, b.x, b.y, b.swing)); while (c.history.size > 300) c.history.removeFirst() }
        PongSpy.rally = r; PongSpy.anchor = c.anchor[0]; PongSpy.paddle = Offset(r.paddles[0].x, r.paddles[0].y)
    }

    SportTable(
        top = { m, _ ->
            val srv = now.server
            DuoCard(m, if (two) "Two players  ·  Game to ${Pong.POINTS}" else if (endless) "Endless  ·  Game to ${Pong.POINTS}" else "Level ${now.level}  ·  Win a game to ${Pong.POINTS}",
                Side(if (two) "Blue" else "You", "${now.mine}", srv == 0, PongBlue) { PongServeNote(srv == 0, if (two || endless) now.won else -1) },
                Side(if (two) "Orange" else "Computer", "${now.theirs}", srv == 1, PongOrange.lit(-.1f)) { PongServeNote(srv == 1, if (two || endless) now.lost else -1) })
        },
        tools = { m, wide -> DuoTools(m, wide, two, { if (stage != PongStage.POINT) onTwo(it) }, if (daily || two) null else { mm -> EndlessTool(mm, store, game.id, endless, !finished && stage != PongStage.POINT) }) }, slim = .54f, broad = 1.75f
    ) { _ ->
        Box(Modifier.fillMaxSize()) {
            Canvas(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }
                .semantics { contentDescription = "Table tennis. ${now.mine} to ${now.theirs}. Put your paddle in the ball's way to return it; swipe forward through the ball to hit harder" }
                .arcadeKeys { key, down ->
                    if (key !in setOf(Key.DirectionLeft, Key.DirectionRight, Key.DirectionUp, Key.DirectionDown, Key.A, Key.D, Key.W, Key.S, Key.Spacebar)) return@arcadeKeys false
                    if (down) { scene.keys += key; if (stage == PongStage.READY && !finished && latest.winner < 0) newRally() } else scene.keys -= key
                    true
                }
                .pointerInput(two) {
                    awaitPointerEventScope {
                        val owner = HashMap<PointerId, Int>()
                        while (true) {
                            val e = awaitPointerEvent(); val v = PongView(Size(size.width.toFloat(), size.height.toFloat()))
                            for (ch in e.changes) {
                                if (ch.pressed && !ch.previousPressed) {
                                    val who = if (two) v.side(ch.position) else 0
                                    // A new finger for a side takes over from any old one, so a lost lift can never freeze a paddle.
                                    owner.entries.removeAll { it.value == who }; owner[ch.id] = who; scene.fresh[who] = true
                                    if (stage == PongStage.POINT && scene.replay != null) scene.skip = true
                                    if (stage == PongStage.READY && !finished && latest.winner < 0) { newRally(); store.playTap() }
                                }
                                val who = owner[ch.id]
                                if (who != null) { scene.fingers[who] = if (ch.pressed) ch.position else null; if (!ch.pressed) owner.remove(ch.id) }
                                ch.consume()
                            }
                        }
                    }
                }) {
                clock.frame; val v = PongView(size); if (v.size != view.size) view = v
                scene.hint = stage != PongStage.READY; drawPongHall(v, scene, clock.blend, ink, two)
            }
            Cheer(cheer)
            if (stage == PongStage.READY && !finished && cheer == null) NotePill(if (now.points == 0 && now.games == 0) "Touch to pick up your paddle" else "Touch to go on", BiasAlignment(0f, .3f))
        }
    }
}

/** A small ball beside the name of whoever serves, and dots for games won. */
@Composable
private fun PongServeNote(serving: Boolean, games: Int) = Canvas(Modifier.fillMaxWidth().height(10.dp)) {
    val r = size.height / 2; var x = r
    if (serving) { drawCircle(Color(0xFFF7F4EC), r * .9f, Offset(x, r)); drawCircle(Look.InkSoft.copy(alpha = .5f), r * .9f, Offset(x, r), style = Stroke(1.dp.toPx())); x += r * 3f }
    if (games >= 0) for (i in 0 until min(games, 8)) { drawCircle(Color(0xFFE9A91E), r * .7f, Offset(x, r)); x += r * 2.2f }
}

// ==================== DRAWING ====================

private fun DrawScope.drawPongHall(v: PongView, c: PongScene, blend: Float, ink: TextMeasurer, two: Boolean) {
    val dark = Look.dark; val s = v.s; val r = c.rally
    // Sports floor and the low barriers round the playing area.
    drawRect(com.topgames.ui.SafeBrush.radialGradient(if (dark) listOf(Color(0xFF3A1F2A), Color(0xFF140C12)) else listOf(Color(0xFFC0504A), Color(0xFF8E2F2D)), v.c, max(size.width, size.height) * .7f))
    for (i in 0 until 40) { val k = i / 40f; val o = if (v.wide) Offset(size.width * k, 0f) else Offset(0f, size.height * k); drawLine(Color.Black.copy(alpha = .05f), o, o + if (v.wide) Offset(0f, size.height) else Offset(size.width, 0f), 1.5f * density) }
    drawRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = if (dark) .10f else .14f), Color.Transparent), v.c, s * 2.6f))
    // During a replay everything comes from the recorded second; otherwise from the live rally.
    val rp = c.replay; val ri = c.replayIndex(); val frame = if (rp != null && ri != null) rp[ri] else null
    val bx: Float; val by: Float; val bz: Float; val speed: Float; val pads: Array<PongPaddle>
    if (frame != null) {
        bx = frame[0]; by = frame[1]; bz = frame[2]; val prev = rp!![max(0, ri!! - 1)]; speed = hypot(frame[0] - prev[0], frame[1] - prev[1]) / Pong.DT
        c.ghosts[0].x = frame[3]; c.ghosts[0].y = frame[4]; c.ghosts[0].swing = frame[5]; c.ghosts[1].x = frame[6]; c.ghosts[1].y = frame[7]; c.ghosts[1].swing = frame[8]; pads = c.ghosts
    } else { bx = r.px + (r.x - r.px) * blend; by = r.py + (r.y - r.py) * blend; bz = r.pz + (r.z - r.pz) * blend; speed = if (r.tossed) hypot(r.vx, r.vy) else 0f; pads = r.paddles }
    val shake = if (frame == null && c.shake > .05f) Offset(sin(c.clock * 97f), sin(c.clock * 71f + 1f)) * (c.shake * density) else Offset.Zero
    translate(shake.x, shake.y) {
        // Table: shadow, legs, edge and top.
        val hl = Pong.LEN / 2; val hw = Pong.WIDE / 2; val tz = 0f
        fun quad(a: Offset, b: Offset, cc: Offset, d: Offset) = Path().apply { moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(cc.x, cc.y); lineTo(d.x, d.y); close() }
        drawPath(quad(v.at(-hw, -hl) + Offset(s * .15f, s * .3f), v.at(hw, -hl) + Offset(s * .15f, s * .3f), v.at(hw, hl) + Offset(s * .15f, s * .3f), v.at(-hw, hl) + Offset(s * .15f, s * .3f)), Color.Black.copy(alpha = .3f))
        drawPath(quad(v.at(-hw, hl, tz), v.at(hw, hl, tz), v.at(hw, hl, -.08f), v.at(-hw, hl, -.08f)), Color(0xFF0E2A55))
        if (v.wide) drawPath(quad(v.at(hw, -hl, tz), v.at(hw, hl, tz), v.at(hw, hl, -.08f), v.at(hw, -hl, -.08f)), Color(0xFF0E2A55))
        drawPath(quad(v.at(-hw, -hl), v.at(hw, -hl), v.at(hw, hl), v.at(-hw, hl)), Brush.linearGradient(listOf(Color(0xFF2B6FD0), Color(0xFF1C4FA3)), v.at(-hw, -hl), v.at(hw, hl)))
        val line = s * .02f; val w = Color.White.copy(alpha = .95f)
        drawPath(quad(v.at(-hw, -hl), v.at(hw, -hl), v.at(hw, hl), v.at(-hw, hl)), w, style = Stroke(line * 1.2f))
        drawLine(w.copy(alpha = .8f), v.at(0f, -hl), v.at(0f, hl), line * .5f)
        // Soft reflection of the lights on the table.
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .12f), Color.Transparent), v.at(-.2f, -.5f), s * .8f), s * .8f, v.at(-.2f, -.5f))
        if (frame == null) for (rg in c.rings) { val k = (c.clock - rg.third) / .5f; drawCircle(Color.White.copy(alpha = .55f * (1f - k)), s * (.03f + .12f * k), v.at(rg.first, rg.second), style = Stroke(s * .009f)) }
        // The ball's shadow: dark and tight on the table, softer and wider the higher the ball flies.
        val onTable = abs(bx) <= hw && abs(by) <= hl; val ground = if (onTable) 0f else -.76f; val lift = (bz - ground).coerceAtLeast(0f)
        val sh = v.at(bx, by, ground) + Offset(s * .03f * lift, s * .05f * lift); val sa = (.6f - lift * .5f).coerceIn(.16f, .6f); val sr = s * Pong.BALL * (1.4f + lift * 1.3f) + 1.5f * density
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.Black.copy(alpha = sa), Color.Black.copy(alpha = sa * .55f), Color.Transparent), sh, sr * 1.35f), sr * 1.35f, sh)
        drawPongPaddle(v, pads[1], 1, c, if (two) r.last != 1 && r.tossed && r.winner < 0 && frame == null else null)
        // The net: posts, the mesh and its white band.
        val n0 = v.at(-hw - .15f, 0f, 0f); val n1 = v.at(hw + .15f, 0f, 0f); val t0 = v.at(-hw - .15f, 0f, Pong.NET); val t1 = v.at(hw + .15f, 0f, Pong.NET)
        drawPath(quad(n0, n1, t1, t0), Color(0xFF15181F).copy(alpha = .55f))
        val mesh = 18; for (i in 0..mesh) { val k = i / mesh.toFloat(); drawLine(Color.White.copy(alpha = .18f), n0 + (n1 - n0) * k, t0 + (t1 - t0) * k, density * .8f) }
        drawLine(Color.White, t0, t1, s * .025f); for (p in listOf(n0 to t0, n1 to t1)) drawLine(Color(0xFF2A2D35), p.first, p.second + Offset(0f, -s * .02f), s * .035f, StrokeCap.Round)
        // A short streak behind a fast ball, then the ball: a little larger the higher it is, with a thin dark rim so it shows on the white lines.
        val br = s * Pong.BALL * (1.6f + bz * .6f) + 2f * density
        val fast = ((speed - 4.5f) / 4f).coerceIn(0f, 1f)
        if (fast > 0f) {
            val pts = if (frame != null) (max(0, ri!! - 9)..ri).map { val f = rp!![it]; PongPoint3(f[0], f[1], f[2]) } else c.trail.toList()
            for (i in 1 until pts.size) { val a = pts[i - 1]; val b = pts[i]; val k = i / pts.size.toFloat(); drawLine(Color(0xFFFFE6C2).copy(alpha = .45f * k * fast), v.at(a.x, a.y, a.z), v.at(b.x, b.y, b.z), br * 1.6f * k, StrokeCap.Round) }
        }
        val bo = v.at(bx, by, bz)
        drawCircle(Color(0xFF5A2A06).copy(alpha = .55f), br + 1.1f * density, bo)
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, Color(0xFFFFB45C), Color(0xFFE98A1F)), bo - Offset(br * .35f, br * .35f), br * 1.5f), br, bo)
        drawPongPaddle(v, pads[0], 0, c, if (frame == null) r.last != 0 && r.tossed && r.winner < 0 else null)
        c.motes.each { m -> drawCircle(m.color.copy(alpha = 1f - m.k), m.r * s, v.at(m.x, m.y, .1f)) }
    }
    // Praise where a good shot landed.
    if (c.pop.isNotEmpty() && frame == null) {
        val at = v.at(c.popAt.x, c.popAt.y, .3f) + Offset(0f, -s * .12f)
        rotate(if (two && c.popBy == 1 && !v.wide) 180f else 0f, at) { drawShout(ink, c.pop, c.clock - c.popT, at, min(size.width, size.height) * .085f, c.popColour, 1.05f) }
    }
    // Serve hint and rally count.
    if (c.hint && frame == null && r.serving && !r.tossed && (r.server == 0 || two)) { val p = r.paddles[r.server]; val dir = if (r.server == 0) -1f else 1f; val a = v.at(p.x, p.y + dir * .25f); val b = v.at(p.x, p.y + dir * .55f); val k = (c.clock * 1.5f) % 1f
        drawLine(Color.White.copy(alpha = .6f * (1f - k)), a, a + (b - a) * (.3f + .7f * k), s * .03f, StrokeCap.Round)
        rotate(if (two && r.server == 1 && !v.wide) 180f else 0f, b) { boardWords(ink, "Swipe to serve", b + if (v.wide) Offset(0f, -s * .3f) else Offset(0f, -s * .12f * -dir), 13f, Color.White, shadow = true) } }
    if (r.hits >= 4 && r.winner < 0) boardWords(ink, "Rally ${r.hits}", if (v.wide) Offset(v.c.x, 18.dp.toPx()) else Offset(size.width - 52.dp.toPx(), v.c.y), 14f, Color.White.copy(alpha = .85f), shadow = true)
    // A replay is framed like television: dark bars and a small label.
    if (frame != null) {
        val bar = min(size.width, size.height) * .07f; val fade = ((c.clock - c.replayAt) / .2f).coerceIn(0f, 1f)
        drawRect(Color.Black.copy(alpha = .42f * fade), Offset.Zero, Size(size.width, bar)); drawRect(Color.Black.copy(alpha = .42f * fade), Offset(0f, size.height - bar), Size(size.width, bar))
        val m = ink.measure("Replay  ·  tap to skip", androidx.compose.ui.text.TextStyle(color = Look.Ink, fontSize = (13f / fontScale).sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), maxLines = 1, softWrap = false)
        val pad = 10.dp.toPx(); val dot = 4.dp.toPx(); val pw = m.size.width + pad * 2f + dot * 3f; val ph = m.size.height + 8.dp.toPx(); val tl = Offset((size.width - pw) / 2f, bar + 8.dp.toPx())
        drawRoundRect(Color.Black.copy(alpha = .18f * fade), tl + Offset(0f, 2.dp.toPx()), Size(pw, ph), CornerRadius(ph / 2f))
        drawRoundRect(Look.Cream.copy(alpha = fade), tl, Size(pw, ph), CornerRadius(ph / 2f))
        drawCircle(Color(0xFFD8322B).copy(alpha = fade * (.6f + .4f * sin(c.clock * 7f))), dot, tl + Offset(pad + dot, ph / 2f))
        drawText(m, topLeft = tl + Offset(pad + dot * 3f, (ph - m.size.height) / 2f), alpha = fade)
    }
    val big = min(size.width, size.height) * .11f * c.shoutSize
    val shoutAt = Offset(v.c.x, if (v.wide) size.height * .22f else v.c.y + s * .75f)
    drawShout(ink, c.shout, c.clock - c.shoutAt, shoutAt, big, c.shoutColour, if (frame != null) 2.2f else 1.4f)
    if (two && !v.wide) rotate(180f, v.c) { drawShout(ink, c.shout, c.clock - c.shoutAt, shoutAt, big, c.shoutColour, if (frame != null) 2.2f else 1.4f) }
}

/** A paddle from above: red rubber, a black rim, a wooden handle towards its player; it lifts and tilts as it swings. [coming] lights its reach. */
private fun DrawScope.drawPongPaddle(v: PongView, p: PongPaddle, who: Int, c: PongScene, coming: Boolean?) {
    val s = v.s; val dir = if (who == 0) 1f else -1f; val lift = .12f + .1f * p.swing
    val o = v.at(p.x, p.y, lift); val r = s * Pong.PADDLE * .82f; val col = if (who == 0) PongRedRubber else PongBlackRubber.lit(.1f)
    val ring = if (who == 0) PongBlue else PongOrange
    // How far the paddle reaches: a soft disc round it, brighter while the ball is on its way.
    if (coming != null && c.grace[who] > 0f) { val reach = s * (Pong.PADDLE + Pong.BALL + c.grace[who]); val a = if (coming) .16f else .07f
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = a * .2f), Color.White.copy(alpha = a * .6f), Color.White.copy(alpha = 0f)), o, reach * 1.08f), reach * 1.08f, o)
        drawCircle(ring.lit(.6f).copy(alpha = a * 1.4f), reach, o, style = Stroke(1.2f * density)) }
    drawCircle(Color.Black.copy(alpha = .28f), r, v.at(p.x, p.y, 0f) + Offset(s * .05f, s * .09f))
    val handle = v.at(p.x, p.y + dir * (Pong.PADDLE * .85f + .07f), lift)
    drawLine(Color(0xFF8A5A2E), o, handle, r * .38f, StrokeCap.Round); drawLine(Color(0xFFC9935A), o, handle, r * .2f, StrokeCap.Round)
    drawCircle(Color(0xFF1B1B20), r * 1.07f, o)
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(col.lit(.25f), col, col.lit(-.25f)), o - Offset(r * .3f, r * .3f), r * 1.4f), r, o)
    drawCircle(Color.White.copy(alpha = .10f + .2f * p.swing), r * .9f, o, style = Stroke(r * .06f))
    drawCircle(ring.copy(alpha = .9f), r * 1.18f, o, style = Stroke(r * .09f))
}

// ==================== HOW TO PLAY AND COVER ====================

private fun DrawScope.pongMoment(t: Float, ink: TextMeasurer, two: Boolean, setup: (PongScene) -> Unit, act: (PongScene, Float) -> Unit) {
    val c = PongScene(0, 7); c.grace[0] = Pong.grace(1); setup(c); var k = 0f; val bot = PongBot(1, .7f, 4)
    while (k < t) { act(c, k); bot.drive(c.rally, Pong.DT); c.rally.reach(0, c.grace[0])?.let { q -> c.rally.strike(0, 0f, -4f, q) }; c.rally.step(Pong.DT); c.trail.addLast(PongPoint3(c.rally.x, c.rally.y, c.rally.z)); while (c.trail.size > 12) c.trail.removeFirst(); k += Pong.DT }
    c.clock = t; drawPongHall(PongView(size), c, 1f, ink, two)
}

internal val PongGuide = listOf(
    GuidePage("Move your paddle", "Your paddle follows your finger and stays where you leave it. Put it in the ball's way to send it back.", 3.0f) { t, ink ->
        pongMoment(t, ink, false, { it.rally.serving = false; it.rally.tossed = true }) { c, k -> val p = c.rally.paddles[0]; p.x = .5f * sin(k * 1.6f); p.y = Pong.LEN / 2 + .3f }
        val v = PongView(size); drawFinger(v.at(.5f * sin(t * 1.6f), Pong.LEN / 2 + .3f + .2f), size.height * .1f, 1f, true)
    },
    GuidePage("Swipe to serve", "With the ball in hand, swipe up. The ball bounces on your side, then theirs.", 3.2f) { t, ink ->
        pongMoment(t, ink, false, {}) { c, k -> if (k > .6f && !c.rally.tossed) c.rally.serve(.5f, .3f); c.rally.paddles[0].y = Pong.LEN / 2 + .35f - (if (k in .4f..1f) (k - .4f) * .6f else 0f) }
        val v = PongView(size); if (t < 1f) drawFinger(v.at(0f, Pong.LEN / 2 + .5f - (if (t in .4f..1f) (t - .4f) * .6f else 0f)), size.height * .1f, 1f, true)
    },
    GuidePage("Swipe for pace and spin", "Swipe forward through the ball to hit hard with topspin, or pull back for a soft chop. Too hard and it flies long.", 3.2f) { t, ink ->
        pongMoment(t, ink, false, { it.rally.serving = false }) { c, k -> if (k < .01f) { c.rally.tossed = true; c.rally.last = 1; c.rally.x = .2f; c.rally.y = -.9f; c.rally.z = .25f; c.rally.vx = .1f; c.rally.vy = 4f; c.rally.vz = .4f } }
    },
    GuidePage("Two players", "Choose Two players: each takes one end of the table and plays from their side.", 3.0f) { t, ink ->
        pongMoment(t, ink, true, { it.rally.serving = false; it.rally.tossed = true; it.rally.last = 1; it.rally.y = -.5f; it.rally.vy = 4f; it.rally.vz = .8f; it.rally.z = .3f }) { _, _ -> }
    }
)

internal fun DrawScope.drawPongCover() {
    val h = min(size.width, size.height) * .9f; val c = center
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFC0504A), Color(0xFF7E2626)), c, h * .6f), h * .5f, c)
    rotate(-22f, c) {
        drawRect(Color.Black.copy(alpha = .25f), c - Offset(h * .27f, h * .4f) + Offset(h * .03f, h * .05f), Size(h * .54f, h * .8f))
        drawRect(Brush.linearGradient(listOf(Color(0xFF2B6FD0), Color(0xFF1C4FA3)), c - Offset(h * .27f, h * .4f), c + Offset(h * .27f, h * .4f)), c - Offset(h * .27f, h * .4f), Size(h * .54f, h * .8f))
        drawRect(Color.White, c - Offset(h * .27f, h * .4f), Size(h * .54f, h * .8f), style = Stroke(h * .012f)); drawLine(Color.White.copy(alpha = .8f), c - Offset(0f, h * .4f), c + Offset(0f, h * .4f), h * .006f)
        drawLine(Color(0xFF15181F), c - Offset(h * .32f, 0f), c + Offset(h * .32f, 0f), h * .03f); drawLine(Color.White, c - Offset(h * .32f, h * .012f), c + Offset(h * .32f, -h * .012f), h * .008f)
    }
    val p = c + Offset(h * .17f, h * .2f); drawLine(Color(0xFF8A5A2E), p, p + Offset(h * .12f, h * .12f), h * .06f, StrokeCap.Round)
    drawCircle(Color(0xFF1B1B20), h * .135f, p); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(PongRedRubber.lit(.25f), PongRedRubber), p - Offset(h * .04f, h * .04f), h * .16f), h * .125f, p)
    val b = c + Offset(-h * .12f, -h * .16f); for (i in 1..4) drawCircle(Color(0xFFFFE6C2).copy(alpha = .35f - i * .07f), h * (.045f - i * .005f), b + Offset(h * .05f * i, h * .06f * i))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, Color(0xFFFFB45C), Color(0xFFE98A1F)), b - Offset(h * .015f, h * .015f), h * .06f), h * .045f, b)
    drawCircle(Color.White.copy(alpha = .85f), h * .5f, c, style = Stroke(h * .022f))
}
