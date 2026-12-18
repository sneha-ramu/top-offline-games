package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * Penalty Duel: a night shoot-out under floodlights. Each kick has two secret halves: the keeper picks one of six dives
 * (seen from behind the goal), then the striker places a target anywhere and stops the power bar. The kick is filmed like
 * television, from high behind the taker, and saves, posts and deciding kicks are shown again in slow motion from behind the net.
 */

private const val PDPI = PI.toFloat()
private const val GZ = 11f
private const val BALL = .11f
private const val RUNUP = 1.0f
private enum class DAct { PICK, WAIT, AIM, RUN, AFTER, REPLAY, OVER }

private val DuelShirts = listOf(Color(0xFFE23B4E), Color(0xFF17B3A3))
private val DuelOut = listOf(
    Kit(DuelShirts[0], trousers = Color(0xFFF7F3EE), trim = Color.White, shorts = true, hat = Hat.NONE, socks = DuelShirts[0], number = 7),
    Kit(DuelShirts[1], trousers = Color(0xFF0E2D44), trim = Color(0xFF0E2D44), shorts = true, hat = Hat.NONE, socks = Color(0xFFF2F2F2), skin = Color(0xFF8E5A3A), number = 11)
)
private val DuelGloves = listOf(
    Kit(Color(0xFFFFC233), trousers = Color(0xFF2A2433), trim = Color(0xFF2A2433), shorts = true, hat = Hat.NONE, socks = Color(0xFFFFC233), gloves = Color.White, number = 1, sleeves = true, skin = Color(0xFFE9B892)),
    Kit(Color(0xFF8A5CF5), trousers = Color(0xFF1C1430), trim = Color(0xFFE9E3FF), shorts = true, hat = Hat.NONE, socks = Color(0xFF8A5CF5), gloves = Color(0xFFB8F04A), number = 1, sleeves = true, skin = Color(0xFFB57A52))
)
private val DuelWords = listOf("Penalty Duel", "Night of nerves", "Shoot-out", "Fair play", "Keep calm", "One more kick")

private fun duelArena(ink: TextMeasurer) = Arena(boxBays(38f, -62f, 33f), listOf(V3(-42f, 0f, 60f), V3(42f, 0f, 60f), V3(-42f, 0f, -90f), V3(42f, 0f, -90f)), listOf(DuelShirts[0], DuelShirts[1], Color(0xFFF3F0E8)), DuelWords, ink, 40f)

private class DuelScene {
    val cam = SportCamera(); val man = CameraMan(V3(0f, 1.5f, -3.6f), V3(0f, 1.1f, 11f), 1.2f); var shape = .75f; var home = true
    var clock = 0f; var t = -9f; var since = 0f
    /** The kick on screen, who took it and the dive the keeper chose. */
    var kick: DuelKick? = null; var side = 0
    var last: DuelKick? = null; var lastSide = 0
    var replay = false; var told = false
    var keeperNow = 1; var aimX = 0f; var aimY = 1.2f; var meterAt = 0f; var picked = -1; var pickAt = -9f
    var shout = ""; var shoutAt = -9f; var shoutColour = Color.White; var joy = 0f; var joyGoal = 0f; var fade = 0f; var flash = 0f
    val trail = ArrayList<V3>()
}

private fun flightTime(k: DuelKick) = .82f - .38f * k.power
private fun fallTo(y0: Float, down: Float, u: Float): Float {
    if (u <= 0f) return y0; val y = y0 - down * u - 4.9f * u * u; if (y > BALL) return y
    val land = (-down + sqrt(down * down + 4 * 4.9f * (y0 - BALL).coerceAtLeast(0f))) / 9.8f; val v = u - land; return BALL + max(0f, 2.0f * v - 4.9f * v * v)
}
/** The ball [t] seconds after the kick. */
private fun duelBall(k: DuelKick?, t: Float): V3 {
    if (k == null || t <= 0f) return V3(0f, BALL, 0f)
    val time = flightTime(k); val lift = .25f + .7f * (1f - k.power)
    fun at(u: Float) = V3(k.bx * u, BALL + (k.by - BALL) * u + lift * u * (1f - u) * 1.4f, GZ * u)
    if (t <= time) return at(t / time)
    val v = t - time; val p = at(1f); val way = if (k.bx >= 0) 1f else -1f
    return when (k.end) {
        PenaltyDuel.GOAL -> V3(p.x * (1f + .02f * min(v, 1f)), fallTo(p.y, 1.0f, v - .08f), GZ + 1.55f * (1f - exp(-5f * v)))
        PenaltyDuel.SAVED -> V3(p.x + way * 3.0f * v * (1f - .22f * min(v, 2f)), fallTo(p.y, -2.0f, v), p.z - .3f - 2.5f * v * (1f - .2f * min(v, 2f)))
        PenaltyDuel.POST -> V3(p.x - way * 1.3f * v, fallTo(p.y, 0f, v), p.z - .2f - 5.2f * v * (1f - .2f * min(v, 2f)))
        else -> { val q = at(1f + min(v, 1.3f) / time); V3(q.x, max(BALL, q.y), min(q.z, 27f)) }
    }
}

@Composable
internal fun PenaltyDuelGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val mode = boardMode(game.id, state)
    key(mode) { DuelPitch(game, state, store, mode) }
}

@Composable
private fun DuelPitch(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val endless = mode == BoardMode.ENDLESS; val two = mode == BoardMode.FRIENDS; val slot = mode.slot(game.id)
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<PenaltyDuelState>(store, slot, session) { it.two == two && (two || it.endless == endless) && (two || endless || it.level == level) }
    var now by remember(session) { mutableStateOf(saved ?: PenaltyDuel.new(level, if (state.dailyModeActive) currentEpochDay().toInt() else Random.nextInt(1, 1_000_000), endless, two)) }
    var seen by remember(session) { mutableStateOf(now) }; var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(); val sparks = remember(session) { Sparks() }
    val scene = remember(session) { DuelScene() }; val clock = remember(session) { SportClock() }; val arena = remember(session) { duelArena(ink) }; val rng = remember(session) { Random(now.seed * 7 + now.firstKicks.size) }
    var act by remember(session) { mutableStateOf(DAct.PICK) }; var dive by remember(session) { mutableStateOf(-1) }
    // For two: 0 nothing, 1 pass to the keeper, 2 pass to the striker, 3 the shoot-out is over.
    var cover by remember(session) { mutableStateOf(0) }; var note by remember(session) { mutableStateOf("") }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var resume by remember(session) { mutableStateOf(DAct.PICK) }; var restart by remember(session) { mutableStateOf(0) }
    fun name(side: Int) = if (two) duel2pName(side) else if (side == 0) "You" else "Computer"
    val firstNote = now.firstKicks.isEmpty() && now.won + now.lost == 0

    fun end() {
        val w = PenaltyDuel.winner(now); if (finished || w < 0) return
        store.playClip("crowd_horn.wav", gain = .7f)
        if (two) { cover = 3; store.playEffect(FoleyEffect.SUGAR_WIN); return }
        if (endless) scope.launch {
            cheer = if (w == 0) "Shoot-out won!" else "The computer wins it"
            if (w == 0) { store.playEffect(FoleyEffect.SUGAR_WIN); for (i in 0..5) sparks.burst(Offset(160f + i * 110f, 380f), listOf(DuelShirts[0], Color(0xFFFFD34D), Color.White)[i % 3], 70f, 12) }
            delay(2000); cheer = null; val won = now.won + if (w == 0) 1 else 0; if (w == 0) store.updateVaultBestScore(game, won)
            now = PenaltyDuel.new(level, Random.nextInt(1, 1_000_000), true, false, now.copy(won = won, lost = now.lost + if (w == 1) 1 else 0), 1 - now.first); seen = now; scene.fade = 1f; scene.last = null; restart++
        } else { finished = true; scope.launch { delay(1400); if (w == 0) store.recordVaultWin(game, 100 + (now.goalsOf(0) - now.goalsOf(1)) * 60 + level * 10, "Shoot-out won!", PenaltyDuel.stars(now)) else store.recordVaultLoss(game, "Beaten on penalties", if (now.goalsOf(1) - now.goalsOf(0) == 1) "One kick made the difference" else "Mix up your corners and stop the bar in the green") } }
    }
    fun pickNote() = if (two) "${duel2pName(now.keeper)}: pick your dive in secret" else "You keep goal: pick where to dive"
    fun aimNote() = if (two) "${duel2pName(now.striker)}: move the target, then tap Kick" else "Move the target anywhere, then tap Kick"
    // Starts the next kick: the keeper chooses first, always in secret.
    fun next() {
        val c = scene; if (PenaltyDuel.winner(now) >= 0) { act = DAct.OVER; c.replay = false; clock.pace = 1f; end(); return }
        c.kick = null; c.t = -9f; c.told = false; c.home = true; c.fade = 1f; c.joyGoal = 0f; c.aimX = 0f; c.aimY = 1.2f; c.picked = -1; c.trail.clear(); c.replay = false; clock.pace = 1f
        val s = now; c.keeperNow = s.keeper; c.side = s.striker
        when {
            two -> { dive = -1; act = DAct.PICK; cover = 1; note = pickNote() }
            s.striker == 0 -> { dive = PenaltyDuel.computerDive(s); act = DAct.AIM; c.meterAt = c.clock; note = if (s.firstKicks.size + s.secondKicks.size < 2 && firstNote) aimNote() else "" }
            else -> { dive = -1; act = DAct.PICK; note = if (s.secondKicks.size < 1 && firstNote) pickNote() else "Pick your dive" }
        }
    }
    LaunchedEffect(restart) { if (restart > 0) next() }
    fun shoot(x: Float, y: Float, power: Float) {
        if (act != DAct.AIM && act != DAct.WAIT || finished || cover != 0) return
        val k = PenaltyDuel.kick(x, y, power, dive.coerceAtLeast(0), PenaltyDuel.reach(now), rng); val c = scene
        c.side = now.striker; c.kick = k; c.t = -RUNUP - .35f; c.told = false; c.trail.clear(); now = PenaltyDuel.add(now, k); act = DAct.RUN; note = ""
        store.playClip("ref_whistle.wav", gain = .5f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    fun pick(d: Int) {
        if (act != DAct.PICK || cover != 0) return
        dive = d; scene.picked = d; scene.pickAt = scene.clock; store.playClip("glove_catch.wav", gain = .45f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (two) scope.launch { delay(380); cover = 2; act = DAct.AIM; scene.home = true; scene.meterAt = scene.clock; note = aimNote() } else { act = DAct.WAIT; scene.since = 0f; note = "" }
    }
    fun tell(c: DuelScene, k: DuelKick) {
        val mine = two || c.side == 0; val goal = k.end == PenaltyDuel.GOAL; val good = two || goal == mine
        val gold = Color(0xFFFFD34D); val green = Color(0xFF8CF0B0); val red = Color(0xFFFF9C8C)
        c.shout = when (k.end) { PenaltyDuel.GOAL -> "GOAL!"; PenaltyDuel.SAVED -> "SAVED!"; PenaltyDuel.POST -> "OFF THE POST!"; PenaltyDuel.WIDE -> "WIDE!"; else -> "OVER THE BAR!" }
        c.shoutAt = c.clock; c.shoutColour = if (two) (if (goal) gold else green) else if (good) (if (goal) gold else green) else red; c.joyGoal = if (good) 1f else .2f; c.flash = if (goal) 1f else .5f
        when (k.end) { PenaltyDuel.GOAL -> store.playClip("net_swish.wav"); PenaltyDuel.SAVED -> store.playClip("glove_catch.wav"); PenaltyDuel.POST -> store.playClip("goal_post.wav"); else -> store.playClip("crowd_puff.wav", gain = .6f) }
        store.playClip(if (goal) "crowd_cheer.wav" else if (k.end == PenaltyDuel.SAVED) "crowd_clap.wav" else "crowd_ooh.wav", gain = .85f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); seen = now
    }
    LaunchedEffect(session) { if (PenaltyDuel.winner(now) >= 0) { if (two) cover = 3 else end() } else next() }

    SportLoop(clock, true) { dt ->
        val c = scene; c.clock += dt; c.joy += (c.joyGoal - c.joy) * dt * 3f; c.fade = (c.fade - dt * 3.2f).coerceAtLeast(0f); c.flash = (c.flash - dt * 1.6f).coerceAtLeast(0f); c.since += dt
        when (act) {
            DAct.PICK, DAct.AIM, DAct.OVER -> {}
            DAct.WAIT -> if (c.since > .75f) { val (x, y, p) = PenaltyDuel.computerKick(now); act = DAct.AIM; shoot(x, y, p) }
            DAct.RUN -> { val was = c.t; c.t += dt; if (was < 0f && c.t >= 0f) { store.playClip("football_kick.wav"); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                val k = c.kick!!; if (c.t >= flightTime(k) && !c.told) { c.told = true; tell(c, k); if (k.end == PenaltyDuel.GOAL) sparks.burst(Offset(c.cam.at(V3(k.bx, k.by, GZ + .5f)).x, c.cam.at(V3(k.bx, k.by, GZ + .5f)).y), Color(0xFFFFD34D), 60f, 14) }
                if (c.t > flightTime(k) + .1f) { act = DAct.AFTER; c.since = 0f } }
            DAct.AFTER -> { c.t += dt; if (c.since > 1.7f) {
                val k = c.kick!!; c.last = k; c.lastSide = c.side
                // Saves, posts and the kick that decides it are shown once more, slowly, from behind the net.
                if (k.end == PenaltyDuel.SAVED || k.end == PenaltyDuel.POST || PenaltyDuel.winner(now) >= 0) { c.replay = true; c.t = -.45f; clock.pace = .38f; c.home = true; c.fade = 1f; act = DAct.REPLAY; resume = DAct.PICK } else next() } }
            DAct.REPLAY -> { c.t += dt; val k = (if (c.kick != null && resume == DAct.PICK) c.kick else c.last)!!; if (c.t > flightTime(k) + 1.0f) { clock.pace = 1f; c.replay = false; c.home = true; c.fade = 1f; if (resume == DAct.PICK) next() else { c.kick = null; c.t = -9f; act = resume } } }
        }
        if (act == DAct.RUN || act == DAct.AFTER || act == DAct.REPLAY) { val b = duelBall(c.kick ?: c.last, c.t); if (c.t > 0f && (c.trail.isEmpty() || (c.trail.last() - b).length > .3f)) { c.trail += b; if (c.trail.size > 14) c.trail.removeAt(0) } }
        filmDuel(c, act, two, dt)
    }

    SportTable(
        top = { m, _ ->
            val s = seen; val over = PenaltyDuel.winner(s) >= 0
            val title = (if (two) "Shoot-out ${s.won + s.lost + 1}" else if (endless) "Endless  ·  Shoot-out ${s.won + s.lost + 1}" else "Level ${s.level}") + if (PenaltyDuel.suddenDeath(s) && !over) "  ·  Sudden death" else "  ·  Five each"
            DuelBoard(m, title, s, ::name, if (over) -1 else s.striker)
        },
        tools = { m, wide ->
            val replay: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Replay, "Replay", ready = scene.last != null && (act == DAct.PICK || act == DAct.AIM) && cover == 0) {
                val c = scene; if (c.last == null || (act != DAct.PICK && act != DAct.AIM) || cover != 0) return@ToolTile
                store.playTap(); resume = act; c.kick = null; c.replay = true; c.t = -.45f; clock.pace = .38f; c.home = true; c.fade = 1f; c.trail.clear(); act = DAct.REPLAY } }
            if (two) ToolGrid(m, wide, replay, { FriendsTool(it, store, game.id, mode) })
            else ToolGrid(m, wide, replay, { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) }, { if (!state.dailyModeActive) FriendsTool(it, store, game.id, mode) })
        }, slim = .62f, broad = 1.9f
    ) { _ ->
        Box(Modifier.fillMaxSize().sportFrame()) {
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Penalty Duel. ${name(0)} ${seen.goalsOf(0)}, ${name(1)} ${seen.goalsOf(1)}. " + when (act) { DAct.PICK -> "Pick a dive: six places on the goal"; DAct.AIM -> "Move the target and tap Kick"; else -> "" } }.pointerInput(session) {
                awaitEachGesture {
                    val down = awaitFirstDown(); down.consume(); val c = scene
                    if (act == DAct.REPLAY) { c.t = 99f; return@awaitEachGesture }
                    if (cover != 0) return@awaitEachGesture
                    if (act == DAct.PICK) { duelPlane(c.cam, down.position, GZ)?.let { p -> pick((if (p.x < -1.22f) 0 else if (p.x > 1.22f) 2 else 1) + if (p.y > 1.22f) 3 else 0) }; return@awaitEachGesture }
                    if (act != DAct.AIM) return@awaitEachGesture
                    // The target follows the finger's movement; a tap puts it where it was tapped.
                    val start = duelPlane(c.cam, down.position, GZ); val ax0 = c.aimX; val ay0 = c.aimY; var moved = false; val trail = ArrayDeque<Triple<Long, Float, Float>>()
                    val per = c.cam.scale(V3(0f, 1f, GZ)).coerceAtLeast(1f)
                    while (true) {
                        val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume()
                        if (ch.pressed) { val d = ch.position - down.position; if (d.getDistance() > 8.dp.toPx()) moved = true
                            if (moved) { c.aimX = (ax0 + d.x / per * 1.1f).coerceIn(-4.8f, 4.8f); c.aimY = (ay0 - d.y / per * 1.1f).coerceIn(.12f, 3.4f); trail.addLast(Triple(ch.uptimeMillis, c.aimX, c.aimY)); while (trail.size > 40) trail.removeFirst() } }
                        else {
                            // A lifting finger rolls a little: keep the target where it was a moment before.
                            if (moved) { val lift = ch.uptimeMillis; val keep = trail.lastOrNull { lift - it.first >= 150 } ?: trail.firstOrNull(); if (keep != null) { c.aimX = keep.second; c.aimY = keep.third } }
                            else if (start != null) { c.aimX = start.x.coerceIn(-4.8f, 4.8f); c.aimY = start.y.coerceIn(.12f, 3.4f) }
                            store.playTap(); break
                        }
                    }
                }
            }) {
                clock.frame; val c = scene; c.shape = size.width / size.height
                if (c.home) { c.home = false; val (e, t, z) = duelView(c, act, two); c.man.jump(e, t, z) }; c.man.set(c.cam, size)
                drawDuel(c, arena, ink, act, two, dive)
                drawShout(ink, c.shout, c.clock - c.shoutAt, Offset(size.width / 2, size.height * .24f), min(size.width * .15f, size.height * .13f), c.shoutColour)
                if (act == DAct.AIM && cover == 0) drawMeter(c, ink)
                if (c.replay) drawReplayBug(ink, c.clock) else drawLiveBug(ink, c.clock)
                if (c.fade > 0f) drawRect(Color(0xFF060B1E).copy(alpha = c.fade * c.fade * .94f))
            }
            if (act == DAct.AIM && cover == 0) KickButton(Modifier.align(Alignment.BottomEnd).padding(14.dp)) {
                val c = scene; val p = PenaltyDuel.meter(c.clock - c.meterAt); shoot(c.aimX, c.aimY, p)
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer); if (cheer == null) NotePill(note, Alignment.TopCenter, 40.dp)
            if (two) {
                val s = now; val w = PenaltyDuel.winner(s)
                Duel2pCover(cover != 0, when (cover) { 1 -> s.keeper; 2 -> s.striker; else -> max(w, 0) },
                    when (cover) { 1 -> "Pass to ${duel2pName(s.keeper)}"; 2 -> "Pass to ${duel2pName(s.striker)}"; else -> "${duel2pName(w)} wins!" },
                    when (cover) {
                        1 -> "You are in goal. Pick one of six dives in secret; ${duel2pName(s.striker)} must not look."
                        2 -> "The keeper has chosen. Move the target anywhere and tap Kick to stop the power bar."
                        else -> "${s.goalsOf(w)} to ${s.goalsOf(1 - w)}. Shoot-outs won: ${s.won + if (w == 0) 1 else 0} to ${s.lost + if (w == 1) 1 else 0}."
                    },
                    when (cover) { 1 -> "I am in goal"; 2 -> "I am taking it"; else -> "Play again" }) {
                    when (cover) {
                        1 -> { cover = 0; store.playTap(); scene.home = true }
                        2 -> { cover = 0; store.playTap(); scene.meterAt = scene.clock }
                        else -> { now = PenaltyDuel.new(1, Random.nextInt(1, 1_000_000), false, true, now.copy(won = now.won + if (w == 0) 1 else 0, lost = now.lost + if (w == 1) 1 else 0), 1 - now.first); seen = now; scene.last = null; cover = 0; next() }
                    }
                }
            }
        }
    }
}

// ==================== CAMERA ====================

/** Where the camera wants to be: behind the taker to aim, behind the net to keep, high like television for the kick. */
private fun duelView(c: DuelScene, act: DAct, two: Boolean): Triple<V3, V3, Float> {
    val s = c.shape
    if (c.replay) return Triple(V3(4.2f, 1.25f, 16.4f), V3(-.6f, 1.05f, 6f), (s * 1.25f).coerceIn(.75f, 2.1f))
    val keeping = act == DAct.PICK || (!two && c.side == 1 && act != DAct.AIM && act != DAct.PICK && c.kick != null) || act == DAct.WAIT
    if (keeping) return Triple(V3(0f, 1.85f, 17.2f), V3(0f, .95f, 2f), (s * .78f).coerceIn(.48f, 1.4f))
    if (act == DAct.AIM) return Triple(V3(0f, 1.45f, -3.8f), V3(0f, 1.15f, GZ), (s * 1.62f).coerceIn(.85f, 2.6f))
    return Triple(V3(0f, 3.9f, -9.2f), V3(0f, 1.7f, GZ - 1f), (s * 1.42f).coerceIn(.8f, 2.3f))
}
private fun filmDuel(c: DuelScene, act: DAct, two: Boolean, dt: Float) {
    val (e, t, z) = duelView(c, act, two); val k = c.kick ?: c.last
    if ((act == DAct.RUN || act == DAct.AFTER || act == DAct.REPLAY) && k != null && c.t > 0f) {
        val b = duelBall(k, c.t); val push = glide(c.t, 0f, .6f)
        c.man.follow(e + V3(b.x * .10f * push, 0f, if (c.replay) 0f else .9f * push), V3(t.x + b.x.coerceIn(-4f, 4f) * .25f * push, t.y, t.z), z * (1f + .06f * push), dt, if (c.replay) 2.2f else 3.2f)
    } else c.man.follow(e, t, z, dt, 3.4f)
}

/** The place on the upright plane z = [z] under a point of the picture. */
private fun duelPlane(cam: SportCamera, p: Offset, z: Float): V3? {
    val a = (p.x - cam.w / 2) / cam.lens; val b = (cam.h * cam.mid - p.y) / cam.lens; val cp = kotlin.math.cos(cam.pitch); val sp = kotlin.math.sin(cam.pitch); val ahead = cp - b * sp; val up = sp + b * cp
    val dx = a * kotlin.math.cos(cam.yaw) + ahead * kotlin.math.sin(cam.yaw); val dz = -a * kotlin.math.sin(cam.yaw) + ahead * kotlin.math.cos(cam.yaw)
    if (abs(dz) < 1e-4f) return null; val k = (z - cam.eye.z) / dz; if (k <= 0f) return null
    return V3(cam.eye.x + dx * k, (cam.eye.y + up * k).coerceAtLeast(0f), z)
}

// ==================== DRAWING ====================

private val duelArea = Path()
private val DuelGrass = listOf(V3(-38f, 0f, -62f), V3(38f, 0f, -62f), V3(38f, 0f, 33f), V3(-38f, 0f, 33f))
private val DuelRound = List(36) { val a = it * 2 * PDPI / 36; V3(kotlin.math.sin(a), 0f, kotlin.math.cos(a)) }

private fun DrawScope.drawDuelPitch(cam: SportCamera) {
    val hz = cam.horizon.coerceIn(-10f, size.height)
    cam.ground(DuelGrass, duelArea)?.let { drawPath(it, Brush.verticalGradient(listOf(Color(0xFF123F27), Color(0xFF1E6A3B)), hz, size.height)) }
    // Mown in squares, as stadiums are on big nights.
    for (i in 0 until 14) for (j in 0 until 18) { if ((i + j) % 2 == 0) continue; val x = -38f + i * 5.43f; val z = -62f + j * 5.28f
        cam.ground(listOf(V3(x, 0f, z), V3(x + 5.43f, 0f, z), V3(x + 5.43f, 0f, z + 5.28f), V3(x, 0f, z + 5.28f)), duelArea)?.let { drawPath(it, Color(0xFF3FA35A).copy(alpha = .30f)) } }
    // Pools of floodlight.
    for (p in listOf(V3(0f, 0f, 9f), V3(0f, 0f, 1f), V3(-14f, 0f, 4f), V3(14f, 0f, 4f))) { if (!cam.sees(p, 1f)) continue; val o = cam.at(p); val r = cam.scale(p) * 9f; if (r > 1f) drawOval(SafeBrush.radialGradient(listOf(Color(0x30E8F4FF), Color.Transparent), o, r), o - Offset(r, r * .42f), Size(r * 2, r * .84f)) }
    cam.ground(DuelGrass, duelArea)?.let { drawPath(it, Brush.verticalGradient(0f to Color(0xFF040B1C).copy(alpha = .55f), .3f to Color(0xFF040B1C).copy(alpha = .10f), 1f to Color.Transparent, startY = hz, endY = size.height)) }
    val white = Color.White.copy(alpha = .86f)
    fun l(x0: Float, z0: Float, x1: Float, z1: Float) { val n = 6; for (i in 0 until n) cam.line(this, V3(x0 + (x1 - x0) * i / n, 0f, z0 + (z1 - z0) * i / n), V3(x0 + (x1 - x0) * (i + 1) / n, 0f, z0 + (z1 - z0) * (i + 1) / n), .12f, white) }
    l(-36f, GZ, 36f, GZ); l(-9.16f, GZ, -9.16f, 5.5f); l(9.16f, GZ, 9.16f, 5.5f); l(-9.16f, 5.5f, 9.16f, 5.5f); l(-20.16f, GZ, -20.16f, -5.5f); l(20.16f, GZ, 20.16f, -5.5f); l(-20.16f, -5.5f, 20.16f, -5.5f)
    for (i in 0 until 36) { val a = DuelRound[i] * 9.15f; val b = DuelRound[(i + 1) % 36] * 9.15f; if (a.z < -5.4f && b.z < -5.4f) cam.line(this, a, b, .12f, white) }
    cam.ground(DuelRound.map { it * .15f }, duelArea)?.let { drawPath(it, Color.White) }
    cam.ground(DuelRound.map { V3(it.x * 1.2f, 0f, it.z * .7f) }, duelArea)?.let { drawPath(it, Color(0xFF8C7A4A).copy(alpha = .22f)) }
}

/** A diamond-mesh net, pushed out where a ball went in. */
private fun DrawScope.drawDuelNet(cam: SportCamera, hit: V3?, push: Float, alpha: Float) {
    val w = PenaltyDuel.HALF; val h = PenaltyDuel.TALL; val deep = 2.0f; val col = Color(0xFFE6F0FF).copy(alpha = alpha)
    fun out(p: V3): V3 { if (hit == null || push <= 0f) return p; val dx = p.x - hit.x; val dy = p.y - hit.y; return p.copy(z = p.z + push * exp(-(dx * dx + dy * dy) * 1.2f)) }
    fun back(u: Float, v: Float) = out(V3(-w + 2 * w * u, h * v, GZ + deep - (deep - 1f) * v * v))
    val thick = max(1f, cam.scale(V3(0f, 1f, GZ + 1.5f)) * .012f)
    fun thread(n: Int, f: (Float) -> V3) { val p = Path(); for (i in 0..n) { val q = cam.at(f(i / n.toFloat())); if (i == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }; drawPath(p, col, style = Stroke(thick)) }
    // Diagonal threads both ways make diamonds.
    val n = 18
    for (i in -n..n) { val a = i / n.toFloat(); thread(8) { v -> back((a + v * .35f).coerceIn(0f, 1f), v) }; thread(8) { v -> back((a - v * .35f + .35f).coerceIn(0f, 1f), v) } }
    for (j in 0..4) { val q = j / 4f; thread(6) { V3(-w + 2 * w * it, h, GZ + q * 1f) } }
    for (s in listOf(-w, w)) { for (j in 0..7) { val v = j / 7f; thread(4) { V3(s, h * v, GZ + (deep - (deep - 1f) * v * v) * it) } }; for (j in 1..4) { val q = j / 5f; thread(8) { V3(s, h * it, GZ + (deep - (deep - 1f) * it * it) * q) } } }
}
private fun DrawScope.drawDuelPosts(cam: SportCamera) {
    val w = PenaltyDuel.HALF + .06f; val h = PenaltyDuel.TALL + .06f
    for (s in listOf(-w, w)) { cam.line(this, V3(s, 0f, GZ), V3(s + .6f, 0f, GZ + 1.8f), .12f, Color.Black.copy(alpha = .25f)); cam.line(this, V3(s, 0f, GZ + 2f), V3(s, h, GZ + 1f), .05f, Color(0xFFB4BED0)) }
    cam.line(this, V3(-w, 0f, GZ), V3(w, 0f, GZ), .14f, Color.Black.copy(alpha = .18f))
    for ((a, b) in listOf(V3(-w, 0f, GZ) to V3(-w, h, GZ), V3(w, 0f, GZ) to V3(w, h, GZ), V3(-w, h, GZ) to V3(w, h, GZ))) {
        cam.line(this, a, b, .14f, Color(0xFF8792A8), StrokeCap.Round); cam.line(this, a, b, .12f, Color(0xFFF6F8FC), StrokeCap.Round)
        val o = if (a.y == b.y) V3(0f, .025f, 0f) else V3(-.025f, 0f, 0f); cam.line(this, a + o, b + o, .04f, Color.White, StrokeCap.Round)
    }
}

/** The keeper waiting, then diving so the hands come to (tx, ty). */
private fun DrawScope.drawDuelKeeper(cam: SportCamera, tx: Float, ty: Float, diving: Boolean, t: Float, time: Float, kit: Kit, ink: TextMeasurer, happy: Int) {
    val z = GZ - .35f; val start = -.06f; val long = .46f; val k = if (!diving) 0f else ((t - start) / long).coerceIn(0f, 1f)
    if (!diving || k <= 0f) { val sway = .22f * sin(time * 2.1f); drawFigure(cam, V3(if (happy != 0) 0f else sway, 0f, z), PDPI, if (happy > 0) Moves.cheer(time) else if (happy < 0) Moves.sad else Moves.ready(time * 1.6f), kit, ink = ink); return }
    val side = if (tx >= 0) 1f else -1f; val far = abs(tx); val down = (t - start - long).coerceAtLeast(0f); val sink = glide(down, .05f, .55f)
    if (far < .8f) { val q = k * (2 - k); val p = Moves.ready(time).with(lh = V3((-tx - .10f) * q, .62f + (ty - .62f) * q, .42f), rh = V3((-tx + .10f) * q, .62f + (ty - .62f) * q, .42f), lean = V3(-tx * .3f * q, .42f + .08f * q * glide(ty, .8f, 1.8f), .2f), hip = V3(0f, .70f + .25f * q * glide(ty, 1.4f, 2.2f), -.14f))
        drawFigure(cam, V3(tx * .45f * q, 0f, z), PDPI, if (happy > 0 && down > .7f) Moves.cheer(time) else p, kit, ink = ink); return }
    val high = ((ty - .50f) / 1.22f).coerceIn(0f, 1.35f); val full = glide(far, .4f, 2.1f); val stretch = k * (.45f + .55f * full)
    val reach = if (stretch < .4f) .34f + .44f * (stretch / .4f) else .78f + 1.18f * ((stretch - .4f) / .6f).let { it * (2 - it) }
    val x = tx - side * reach; val lie = high * (1f - sink)
    drawFigure(cam, V3(x * min(1f, k * 1.6f), 0f, z), PDPI, Moves.dive(stretch, if (sink > 0f) lie - .22f * sink else high), kit, left = side > 0, ink = ink)
}

private class DuelThing(val far: Float, val draw: () -> Unit)

private fun DrawScope.drawDuel(c: DuelScene, arena: Arena, ink: TextMeasurer, act: DAct, two: Boolean, dive: Int) {
    val cam = c.cam; val time = c.clock; arena.draw(this, cam, time, c.joy); drawDuelPitch(cam)
    val k = if (act == DAct.RUN || act == DAct.AFTER || act == DAct.REPLAY || act == DAct.OVER) (c.kick ?: c.last) else null; val side = if (c.replay && c.kick == null) c.lastSide else c.side
    val t = if (k == null) -9f else c.t; val b = duelBall(k, t); val behind = cam.eye.z > GZ
    val inNet = k != null && k.end == PenaltyDuel.GOAL && t > flightTime(k); val u = if (k != null) t - flightTime(k) else 0f
    val push = if (inNet) .95f * glide(u, .02f, .14f) * exp(-2.2f * (u - .1f).coerceAtLeast(0f)) * (1f + .25f * sin(u * 18f)) else 0f
    if (!behind) drawDuelNet(cam, if (inNet) b else null, push, .55f)
    val all = ArrayList<DuelThing>(); all += DuelThing(cam.far(V3(0f, 1f, GZ)) + if (behind) 0f else .02f) { drawDuelPosts(cam) }
    // The taker: waits at the edge of the box, runs in, strikes, then shows how it went.
    val strikerKit = DuelOut[if (k != null) side else (if (act == DAct.PICK || act == DAct.WAIT) 1 - keeperSideOf(c, two) else c.side)]
    run {
        val run = RUNUP; val start = V3(-1.15f, 0f, -3.1f); val end = V3(-.12f, 0f, -.34f); val face = kotlin.math.atan2(end.x - start.x, end.z - start.z)
        val done = if (k != null && (act == DAct.AFTER || act == DAct.OVER || act == DAct.REPLAY && u > .3f)) (if (k.end == PenaltyDuel.GOAL) 1 else -1) else 0
        fun put(at: V3, f: Float, p: Pose) { if (cam.sees(at, 1f)) all += DuelThing(cam.far(at)) { drawFigure(cam, at, f, p, strikerKit, ink = ink) } }
        if (t < -.34f - run) put(start, face, Moves.idle(time))
        else if (t < -.34f) { val q = (t + .34f + run) / run; put(start.to(end, q), face, Moves.run(q * run * 1.9f + 4.25f - run * 1.9f, .8f)) }
        else if (t < .6f) put(end, face * (1f - glide(t, -.3f, 0f)), Moves.kick.at(t))
        else put(end + V3(0f, 0f, .6f), 0f, if (done > 0) Moves.cheer(time) else if (done < 0) Moves.sad else Moves.stand)
    }
    // The keeper of the other side, who dives where it was chosen (or towards the ball, when it is saved).
    val keeperKit = DuelGloves[if (k != null) 1 - side else keeperSideOf(c, two)]
    val chosen = PenaltyDuel.Dives.getOrNull(if (k != null) k.dive else dive.coerceAtLeast(0)) ?: (0f to .55f)
    val (tx, ty) = if (k != null && k.end == PenaltyDuel.SAVED) k.bx to k.by else chosen
    val kept = if (k == null || u < .5f) 0 else if (k.end != PenaltyDuel.GOAL) 1 else -1
    all += DuelThing(cam.far(V3(0f, 1f, GZ - .35f))) { drawDuelKeeper(cam, tx, ty, k != null, t, time, keeperKit, ink, kept) }
    all += DuelThing(cam.far(b) - .12f) {
        val s = cam.scale(b); val rr = max(s * .12f, 4.dp.toPx()); val o = cam.at(b); val g = cam.at(V3(b.x, 0f, b.z)); val w = max(cam.scale(V3(b.x, 0f, b.z)) * .14f, 4.dp.toPx())
        drawOval(Color.Black.copy(alpha = (.45f - b.y * .07f).coerceAtLeast(.12f)), g - Offset(w, w * .32f), Size(w * 2, w * .64f))
        val n = c.trail.size; for (i in 0 until n) { val q = c.trail[i]; val f = i / n.toFloat(); drawCircle(Color(0xFFDCEBFF).copy(alpha = .04f + .22f * f), max(cam.scale(q) * .11f, 3.dp.toPx()) * (.35f + .6f * f), cam.at(q)) }
        drawFootball(o, rr, if (t > 0f && k != null) min(t, flightTime(k) + .6f) * 14f else 0f)
    }
    all.sortByDescending { it.far }; for (a in all) a.draw(); if (behind) drawDuelNet(cam, if (inNet) b else null, push, .34f)
    if (act == DAct.PICK) drawZones(c, cam, ink, -1)
    if (act == DAct.WAIT) drawZones(c, cam, ink, c.picked)
    if (act == DAct.AIM) drawTarget(cam, c.aimX, c.aimY, time)
    if (c.flash > 0f) drawRect(Color.White.copy(alpha = .10f * c.flash * c.flash))
}
/** Who keeps goal while nothing is flying. */
private fun keeperSideOf(c: DuelScene, @Suppress("UNUSED_PARAMETER") two: Boolean) = c.keeperNow

/** The six places a keeper can dive, on the face of the goal. */
private fun DrawScope.drawZones(c: DuelScene, cam: SportCamera, ink: TextMeasurer, picked: Int) {
    val xs = listOf(-PenaltyDuel.HALF, -1.22f, 1.22f, PenaltyDuel.HALF); val ys = listOf(.02f, 1.22f, PenaltyDuel.TALL)
    for (row in 0..1) for (col in 0..2) {
        val i = col + row * 3; val on = i == picked; val gap = .07f
        val x0 = xs[col] + gap; val x1 = xs[col + 1] - gap; val y0 = ys[row] + gap; val y1 = ys[row + 1] - gap
        val p = Path(); listOf(V3(x0, y0, GZ - .05f), V3(x1, y0, GZ - .05f), V3(x1, y1, GZ - .05f), V3(x0, y1, GZ - .05f)).forEachIndexed { j, v -> val q = cam.at(v); if (j == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }; p.close()
        val pulse = .5f + .5f * sin(c.clock * 3f + i)
        val k = if (on) glide(c.clock - c.pickAt, 0f, .25f) else 0f
        drawPath(p, (if (on) Color(0xFFFFC233) else Color.White).copy(alpha = if (on) .42f * k else if (picked >= 0) .04f else .10f + .05f * pulse))
        drawPath(p, (if (on) Color(0xFFFFE08A) else Color.White).copy(alpha = if (on) .95f else if (picked >= 0) .18f else .55f), style = Stroke((if (on) 3.5f else 2f).dp.toPx(), join = StrokeJoin.Round))
        // A small arrow: which way the keeper goes.
        val mid = cam.at(V3((x0 + x1) / 2, (y0 + y1) / 2, GZ - .05f)); val r = cam.scale(V3(0f, 1f, GZ)) * .22f; if (r < 2f) continue
        val dx = (if (col == 0) -1f else if (col == 2) 1f else 0f); val dy = if (row == 1) -1f else if (col == 1) 1f else 0f
        val o = cam.at(V3((x0 + x1) / 2 + dx, (y0 + y1) / 2 - dy * .5f, GZ - .05f)) - mid; val l = o.getDistance().coerceAtLeast(1f); val dir = o / l
        val tip = mid + dir * r; val tail = mid - dir * r * .8f; val col2 = Color.White.copy(alpha = if (picked >= 0 && !on) .25f else .9f)
        drawLine(Color.Black.copy(alpha = .3f), tail + Offset(1.5f, 2f), tip + Offset(1.5f, 2f), r * .26f, StrokeCap.Round); drawLine(col2, tail, tip, r * .22f, StrokeCap.Round)
        val n = Offset(-dir.y, dir.x); drawLine(col2, tip, tip - dir * r * .5f + n * r * .45f, r * .22f, StrokeCap.Round); drawLine(col2, tip, tip - dir * r * .5f - n * r * .45f, r * .22f, StrokeCap.Round)
    }
}
/** The striker's target: a ring that breathes, with a soft shadow, anywhere on or off the goal. */
private fun DrawScope.drawTarget(cam: SportCamera, x: Float, y: Float, time: Float) {
    val p = V3(x, y, GZ); val o = cam.at(p); val r = (cam.scale(p) * .34f).coerceAtLeast(14.dp.toPx()); val b = 1f + .06f * sin(time * 5f)
    drawCircle(Color.Black.copy(alpha = .28f), r * 1.05f * b, o + Offset(2.dp.toPx(), 3.dp.toPx()), style = Stroke(r * .18f))
    drawCircle(SafeBrush.radialGradient(listOf(Color(0x55FF5A5A), Color.Transparent), o, r * 1.3f), r * 1.3f, o)
    drawCircle(Color(0xFFFF4F5E), r * b, o, style = Stroke(r * .16f)); drawCircle(Color.White, r * b, o, style = Stroke(r * .06f))
    for (a in 0 until 4) { val d = Offset(kotlin.math.cos(a * PDPI / 2), kotlin.math.sin(a * PDPI / 2)); drawLine(Color.White, o + d * r * .45f, o + d * r * 1.25f, r * .09f, StrokeCap.Round) }
    drawCircle(Color.White, r * .10f, o)
}
/** The swinging power bar at the right edge, with its best band. */
private fun DrawScope.drawMeter(c: DuelScene, ink: TextMeasurer) {
    val h = size.height * .40f; val w = 16.dp.toPx(); val x = size.width - w - 30.dp.toPx(); val bottom = size.height - 96.dp.toPx(); val top = bottom - h
    drawRoundRect(Color.Black.copy(alpha = .45f), Offset(x - 5.dp.toPx(), top - 5.dp.toPx()), Size(w + 10.dp.toPx(), h + 10.dp.toPx()), CornerRadius(14.dp.toPx()))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFF5A4E), Color(0xFFFFB13B), Color(0xFF7FE07A), Color(0xFF5DA8FF)), top, bottom), Offset(x, top), Size(w, h), CornerRadius(8.dp.toPx()))
    val a = bottom - h * PenaltyDuel.SWEET_HIGH; val b = bottom - h * PenaltyDuel.SWEET_LOW
    drawRoundRect(Color.White.copy(alpha = .30f), Offset(x - 2.dp.toPx(), a), Size(w + 4.dp.toPx(), b - a), CornerRadius(4.dp.toPx()), style = Stroke(2.dp.toPx()))
    val v = PenaltyDuel.meter(c.clock - c.meterAt); val y = bottom - h * v
    drawRoundRect(Color.Black.copy(alpha = .35f), Offset(x - 9.dp.toPx(), y - 4.dp.toPx() + 2.dp.toPx()), Size(w + 18.dp.toPx(), 8.dp.toPx()), CornerRadius(4.dp.toPx()))
    drawRoundRect(Color.White, Offset(x - 9.dp.toPx(), y - 4.dp.toPx()), Size(w + 18.dp.toPx(), 8.dp.toPx()), CornerRadius(4.dp.toPx()))
    val m = ink.measure("POWER", TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)); drawReadable(m, Offset(x + w / 2 - m.size.width / 2, top - 8.dp.toPx() - m.size.height), Color.White)
}
private fun DrawScope.drawLiveBug(ink: TextMeasurer, time: Float) {
    val m = ink.measure("LIVE", TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp, color = Color.White)); val p = Offset(12.dp.toPx(), 12.dp.toPx())
    val w = m.size.width + 26.dp.toPx(); val h = m.size.height + 8.dp.toPx(); drawRoundRect(Color(0xCC0A1232), p, Size(w, h), CornerRadius(h / 2))
    drawCircle(Color(0xFFFF3B4E).copy(alpha = .6f + .4f * sin(time * 4f)), 4.dp.toPx(), p + Offset(10.dp.toPx(), h / 2)); drawText(m, topLeft = p + Offset(18.dp.toPx(), 4.dp.toPx()))
}
private fun DrawScope.drawReplayBug(ink: TextMeasurer, time: Float) {
    val bar = size.height * .075f; drawRect(Color.Black.copy(alpha = .88f), Offset.Zero, Size(size.width, bar)); drawRect(Color.Black.copy(alpha = .88f), Offset(0f, size.height - bar), Size(size.width, bar))
    val m = ink.measure("REPLAY", TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp, color = Color(0xFF0A1232))); val p = Offset(14.dp.toPx(), bar + 10.dp.toPx())
    val w = m.size.width + 34.dp.toPx(); val h = m.size.height + 10.dp.toPx(); drawRoundRect(Color(0xFFFFC233), p, Size(w, h), CornerRadius(8.dp.toPx()))
    val tri = Path().apply { moveTo(p.x + 9.dp.toPx(), p.y + h * .28f); lineTo(p.x + 9.dp.toPx(), p.y + h * .72f); lineTo(p.x + 17.dp.toPx(), p.y + h / 2); close() }; drawPath(tri, Color(0xFF0A1232))
    drawText(m, topLeft = p + Offset(24.dp.toPx(), 5.dp.toPx()))
    val s = ink.measure("Tap to skip", TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold)); drawReadable(s, Offset(size.width - s.size.width - 14.dp.toPx(), size.height - bar - s.size.height - 8.dp.toPx()), Color.White.copy(alpha = .6f + .3f * sin(time * 3f)))
}

// ==================== CONTROLS ====================

@Composable
private fun KickButton(modifier: Modifier, onKick: () -> Unit) {
    var pressed by remember { mutableStateOf(false) }; val ink = rememberTextMeasurer()
    Canvas(modifier.size(76.dp).semantics { contentDescription = "Kick" }.pointerInput(Unit) {
        awaitEachGesture { awaitFirstDown().consume(); pressed = true; while (true) { val e = awaitPointerEvent(); e.changes.forEach { it.consume() }; if (e.changes.none { it.pressed }) break }; pressed = false; onKick() }
    }) {
        val r = size.minDimension / 2 * (if (pressed) .93f else 1f); val c = center
        drawCircle(Color.Black.copy(alpha = .35f), r, c + Offset(0f, 4.dp.toPx()))
        drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFF7A6E), Color(0xFFE02E45), Color(0xFF9E1328)), c - Offset(r * .3f, r * .4f), r * 1.5f), r, c)
        drawCircle(Color.White.copy(alpha = .85f), r * .94f, c, style = Stroke(2.dp.toPx()))
        drawFootball(c - Offset(0f, r * .18f), r * .34f, 0f)
        val m = ink.measure("KICK", TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)); drawReadable(m, Offset(c.x - m.size.width / 2, c.y + r * .28f), Color.White)
    }
}

/** The stadium scoreboard: two rows of kicks with amber digits. */
@Composable
private fun DuelBoard(m: Modifier, title: String, s: PenaltyDuelState, name: (Int) -> String, on: Int) {
    val shape = RoundedCornerShape(22.dp)
    Box(m.shadow(10.dp, shape).background(Brush.verticalGradient(listOf(Color(0xFF16204A), Color(0xFF0A1030))), shape).padding(horizontal = 12.dp, vertical = 8.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title.uppercase(), color = Color(0xFFFFC85A), fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp, maxLines = 1, modifier = Modifier.align(Alignment.CenterHorizontally))
            val n = max(s.firstKicks.size, s.secondKicks.size); val from = max(0, n - PenaltyDuel.EACH)
            for (side in 0..1) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(width = 5.dp, height = 22.dp).background(DuelShirts[side], RoundedCornerShape(3.dp)))
                Text(name(side), color = Color.White.copy(alpha = if (on == side || on < 0) 1f else .72f), fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
                val kicks = s.kicksOf(side); val next = if (on == side) kicks.size else -1
                Canvas(Modifier.size(width = 112.dp, height = 20.dp)) { drawKickDots(kicks, from, next) }
                Text("${s.goalsOf(side)}", color = Color(0xFFFFC85A), fontSize = 22.sp, lineHeight = 24.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace, modifier = Modifier.widthIn(min = 22.dp))
            }
        }
    }
}
private fun DrawScope.drawKickDots(kicks: List<DuelKick>, from: Int, next: Int) {
    val r = min(size.height / 2, size.width / 11.6f) * .9f
    for (i in 0 until PenaltyDuel.EACH) {
        val c = Offset(r + i * (size.width - 2 * r) / (PenaltyDuel.EACH - 1), size.height / 2); val k = kicks.getOrNull(from + i)
        if (k == null) { drawCircle(Color.White.copy(alpha = .22f), r * .86f, c, style = Stroke(1.6.dp.toPx())); if (from + i == next) drawCircle(Color(0xFFFFC85A), r * .86f, c, style = Stroke(2.4.dp.toPx())); continue }
        val goal = k.end == PenaltyDuel.GOAL; drawCircle(if (goal) Color(0xFF2BC46B) else Color(0xFFE8445A), r, c); drawCircle(Color.White.copy(alpha = .25f), r * .55f, c - Offset(r * .25f, r * .3f))
        val w = 2.dp.toPx(); if (goal) { drawLine(Color.White, c + Offset(-r * .42f, 0f), c + Offset(-r * .1f, r * .34f), w, StrokeCap.Round); drawLine(Color.White, c + Offset(-r * .1f, r * .34f), c + Offset(r * .45f, -r * .36f), w, StrokeCap.Round) }
        else { drawLine(Color.White, c + Offset(-r * .36f, -r * .36f), c + Offset(r * .36f, r * .36f), w, StrokeCap.Round); drawLine(Color.White, c + Offset(r * .36f, -r * .36f), c + Offset(-r * .36f, r * .36f), w, StrokeCap.Round) }
    }
}

// ==================== HOW TO PLAY AND COVER ====================

private fun DrawScope.duelGuideScene(eye: V3, to: V3, zoom: Float, draw: (SportCamera) -> Unit) {
    val cam = SportCamera(); cam.zoom = zoom; cam.fit(size); cam.look(eye, to); val hz = cam.horizon
    drawRect(Brush.verticalGradient(listOf(Color(0xFF050A1E), Color(0xFF1A2658)), 0f, hz.coerceAtLeast(1f)))
    val rows = 6; val top = hz - size.height * .26f; val rh = (hz - top) / rows; val n = 30
    for (r in 0 until rows) for (i in 0..n) drawCircle(listOf(DuelShirts[0], DuelShirts[1], Color(0xFFE8E4DA), Color(0xFF3A4370))[(i * 7 + r * 3) % 4].lit(-.45f + .05f * r), rh * .46f, Offset(size.width * (i + (r % 2) * .5f) / n, top + r * rh + rh * .5f))
    for (x in listOf(.12f, .88f)) drawCircle(SafeBrush.radialGradient(listOf(Color(0xCCFFFFFF), Color.Transparent), Offset(size.width * x, top - rh), rh * 4f), rh * 4f, Offset(size.width * x, top - rh))
    drawDuelPitch(cam); draw(cam)
}

internal val PenaltyDuelGuide = listOf(
    GuidePage("The keeper picks in secret", "Before every kick the keeper taps one of six dives. The striker never sees it.", 3.2f) { t, ink ->
        duelGuideScene(V3(0f, 1.85f, 17.2f), V3(0f, .95f, 2f), .55f) { cam -> drawDuelNet(cam, null, 0f, .5f); drawDuelPosts(cam); drawDuelKeeper(cam, 0f, .55f, false, 0f, t, DuelGloves[0], ink, 0)
            val c = DuelScene(); c.clock = t; c.pickAt = 1.4f; drawZones(c, cam, ink, if (t > 1.4f) 2 else -1); val p = cam.at(V3(2.45f, .6f, GZ)); drawFinger(p, size.height * .16f, 1f - glide(t, 2.4f, 3f), t in 1.2f..1.6f) }
    },
    GuidePage("Aim anywhere", "Drag the target to any spot, even the corners. Too close to a post and it may go wide.", 3.2f) { t, ink ->
        duelGuideScene(V3(0f, 1.45f, -3.8f), V3(0f, 1.15f, GZ), 1.3f) { cam -> drawDuelNet(cam, null, 0f, .55f); drawDuelPosts(cam); drawDuelKeeper(cam, 0f, .55f, false, 0f, t, DuelGloves[1], ink, 0)
            val q = glide(t, .5f, 2.2f); val x = -2.9f * q; val y = 1.2f + .7f * q; drawTarget(cam, x, y, t); drawFinger(cam.at(V3(x, y, GZ)) + Offset(size.width * .05f, size.height * .06f), size.height * .16f, 1f - glide(t, 2.5f, 3f), t < 2.3f) }
    },
    GuidePage("Stop the bar in the green", "Tap Kick as the bar swings. Too soft is easy to save; too hard flies high.", 3.0f) { t, ink ->
        duelGuideScene(V3(0f, 4.6f, -10.5f), V3(0f, 1f, 10f), 1.4f) { cam ->
            val k = DuelKick(-2.8f, 1.7f, .7f, 2, PenaltyDuel.GOAL, -2.8f, 1.7f); val go = t - 1.4f; val b = duelBall(k, go)
            drawDuelNet(cam, if (go > flightTime(k)) b else null, if (go > flightTime(k)) .8f * exp(-2f * (go - flightTime(k))) else 0f, .55f); drawDuelPosts(cam); drawDuelKeeper(cam, 2.45f, .55f, go > -.06f, go, t, DuelGloves[1], ink, 0)
            drawFigure(cam, if (go < -.34f) V3(-.6f, 0f, -1.6f) else V3(-.12f, 0f, -.34f), .3f, if (go < -.34f) Moves.run(t * 2f, .8f) else Moves.kick.at(go.coerceAtMost(.6f)), DuelOut[0], ink = ink)
            drawFootball(cam.at(b), max(cam.scale(b) * .12f, 4.dp.toPx()), go.coerceAtLeast(0f) * 12f)
            val c = DuelScene(); c.clock = t.coerceAtMost(1.2f); c.meterAt = 0f; if (t < 1.4f) drawMeter(c, ink) }
    },
    GuidePage("Five each, then sudden death", "Take turns as striker and keeper. Level after five? One kick each until someone misses.", 3.0f) { _, _ ->
        drawRect(Brush.verticalGradient(listOf(Color(0xFF0A1232), Color(0xFF1A2658))))
        val a = listOf(PenaltyDuel.GOAL, PenaltyDuel.GOAL, PenaltyDuel.SAVED, PenaltyDuel.GOAL, PenaltyDuel.GOAL); val b = listOf(PenaltyDuel.GOAL, PenaltyDuel.POST, PenaltyDuel.GOAL, PenaltyDuel.GOAL, PenaltyDuel.SAVED)
        for ((row, list) in listOf(a, b).withIndex()) { val y = size.height * (.38f + row * .2f); drawRoundRect(DuelShirts[row], Offset(size.width * .08f, y - size.height * .05f), Size(size.width * .02f, size.height * .1f), CornerRadius(6f))
            val r = size.width * .055f; for ((i, e) in list.withIndex()) { val c = Offset(size.width * .22f + i * r * 2.6f, y); drawCircle(if (e == PenaltyDuel.GOAL) Color(0xFF2BC46B) else Color(0xFFE8445A), r, c); drawCircle(Color.White.copy(alpha = .25f), r * .5f, c - Offset(r * .25f, r * .3f)) } }
    }
)

internal fun DrawScope.drawPenaltyDuelCover(ink: TextMeasurer) {
    val h = min(size.width, size.height) * .86f; val c = center
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFF2B3C86), Color(0xFF070C24)), c - Offset(0f, h * .25f), h * .7f), h * .5f, c)
    // Two floodlight towers and their beams.
    for (s in listOf(-1f, 1f)) { val top = c + Offset(s * h * .36f, -h * .36f); drawCircle(SafeBrush.radialGradient(listOf(Color(0xDDFFFFFF), Color(0x22CFE0FF), Color.Transparent), top, h * .2f), h * .2f, top); drawRoundRect(Color(0xFFEFF4FF), top - Offset(h * .05f, h * .025f), Size(h * .1f, h * .05f), CornerRadius(h * .01f)) }
    drawArc(Color(0xFF1E6A3B), 0f, 180f, true, c - Offset(h * .5f, h * .5f), Size(h, h))
    val gw = h * .62f; val gh = h * .22f; val gl = c + Offset(-gw / 2, -gh * .2f)
    for (i in 0..12) drawLine(Color.White.copy(alpha = .35f), gl + Offset(gw * i / 12f, 0f), gl + Offset(gw * (i + 3) / 12f, gh), 1.2f)
    drawLine(Color.White, gl + Offset(0f, gh), gl, h * .02f, StrokeCap.Round); drawLine(Color.White, gl, gl + Offset(gw, 0f), h * .02f, StrokeCap.Round); drawLine(Color.White, gl + Offset(gw, 0f), gl + Offset(gw, gh), h * .02f, StrokeCap.Round)
    // A keeper at full stretch and the ball beyond the gloves.
    val k = c + Offset(-h * .04f, gh * .45f); drawLine(DuelGloves[1].shirt, k, k + Offset(-h * .2f, -h * .08f), h * .07f, StrokeCap.Round); drawCircle(Color(0xFFB57A52), h * .035f, k + Offset(h * .04f, -h * .03f)); drawCircle(Color(0xFFB8F04A), h * .03f, k + Offset(-h * .25f, -h * .1f))
    drawFootball(gl + Offset(gw * .1f, gh * .22f), h * .06f, .5f)
    drawArc(Color.White.copy(alpha = .55f), 200f, 70f, false, c + Offset(-h * .08f, h * .02f), Size(h * .3f, h * .3f), style = Stroke(h * .012f, cap = StrokeCap.Round))
}
