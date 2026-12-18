package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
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

// 9-Ball Pool: a tournament table under a long lamp, blue cloth, black rails with steel corners.
// The rolling is the 8-ball game's (core/games/PoolEngine.kt); the rules are core/games/NineBallEngine.kt.

private const val NPI = PI.toFloat()
private val NineYou = Color(0xFF2F8FE8); private val NineRival = Color(0xFFE8613D)
private fun nineColour(n: Int) = PoolColours[if (n > 8) n - 8 else n]

/** The three games kept side by side, so switching never loses one. */
@Serializable
internal data class NineSave(val ladder: NineState? = null, val versus: NineState? = null, val duo: NineState? = null, val mode: Int = 0)

/** Where the table lies on the screen: upright on a phone, on its side when there is width. All table places go through [at] and [back]. */
private class NineLayout(size: Size, density: Float) {
    val lying = size.width > size.height * 1.15f
    val bar = 58f * density; private val rim = .128f; private val roomW = size.width - bar - 10f * density; private val roomH = size.height
    val u = if (lying) min(roomW / (Pool.L + rim * 2), roomH / (Pool.W + rim * 2)) else min(roomW / (Pool.W + rim * 2), roomH / (Pool.L + rim * 2))
    private val tw = u * ((if (lying) Pool.L else Pool.W) + rim * 2); private val th = u * ((if (lying) Pool.W else Pool.L) + rim * 2)
    val corner = Offset((size.width - bar - 10f * density - tw) / 2, (size.height - th) / 2); val table = Size(tw, th)
    val o = corner + Offset(rim * u, rim * u); val edge = rim * u
    fun at(x: Float, y: Float) = if (lying) Offset(o.x + (Pool.L - y) * u, o.y + x * u) else Offset(o.x + x * u, o.y + y * u)
    fun back(p: Offset): Offset { val q = (p - o) / u; return if (lying) Offset(q.y, Pool.L - q.x) else q }
    fun way(dx: Float, dy: Float) = if (lying) Offset(-dy, dx) else Offset(dx, dy)
    val barX = corner.x + tw + 10f * density + bar / 2; val spinAt = Offset(barX, corner.y + bar * .52f); val spinR = bar * .40f
    val pullTop = corner.y + bar * 1.16f; val pullEnd = corner.y + th - 4f * density; val pullLong = pullEnd - pullTop
}

/** Balls rolling on the screen now. Not saved: the result is already known. */
private class NineScene(s: NineState) {
    var table = NineBall.table(s); val sunk = HashMap<Int, Float>(); val sunkAt = HashMap<Int, Pair<Float, Float>>()
    /** Rings that spread from a pocket a ball just fell into: pocket index to age. */
    val ripples = HashMap<Int, Float>(); var since = 0f
    fun reset(s: NineState) { val old = table.discs; table = NineBall.table(s); for (i in 0..15) { val a = old[i]; val b = table.discs[i]; b.qw = a.qw; b.qx = a.qx; b.qy = a.qy; b.qz = a.qz }; sunk.clear(); sunkAt.clear() }
    init { val r = Random(s.seed); for (d in table.discs) { var a = r.nextFloat() - .5f; var b = r.nextFloat() - .5f; var c = r.nextFloat() - .5f; val w = .8f; val l = sqrt(a * a + b * b + c * c + w * w); a /= l; b /= l; c /= l; d.qw = w / l; d.qx = a; d.qy = b; d.qz = c } }
}

@Composable
internal fun NineBallGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { NineRoom(game, state, store, endless) }
}

@Composable
private fun NineRoom(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val daily = state.dailyModeActive
    val saved = rememberSavedGame<NineSave>(store, game.id, session) { true }
    val ladderSeed = remember(session) { if (daily) currentEpochDay().toInt() else level * 1009 + 17 }
    fun seed() = Random.nextInt(1, 1_000_000)
    var ladder by remember(session) { mutableStateOf(saved?.ladder?.takeIf { it.endless == endless && (endless || it.level == level) && it.xs.size == 10 && it.mode == 0 }) }
    var versus by remember(session) { mutableStateOf(saved?.versus?.takeIf { it.xs.size == 10 } ?: NineBall.rack(1, seed(), 1, 1, 0)) }
    var duo by remember(session) { mutableStateOf(saved?.duo?.takeIf { it.xs.size == 10 } ?: NineBall.rack(1, seed(), 2, 1, 0)) }
    var mode by remember(session) { mutableStateOf(if (daily) 0 else saved?.mode ?: 0) }
    var finished by remember(session) { mutableStateOf(false) }
    var pending by remember(session) { mutableStateOf(0) }
    // A rung of the ladder is proved solvable before it is laid out, away from the screen's thread.
    LaunchedEffect(session, ladder == null) { if (ladder == null) { val c = pending; ladder = withContext(Dispatchers.Default) { NineBall.ladder(level, if (endless) seed() else ladderSeed, endless, c) } } }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { NineSave(ladder, versus, duo, mode) }

    val now = when (mode) { 0 -> ladder; 1 -> versus; else -> duo }
    val top: @Composable (Modifier, Boolean) -> Unit = { m, _ -> NineCard(m, now, mode, endless, level, maxOf(store.statsFor(game).bestScore, now?.cleared ?: 0)) }
    if (now == null) {
        SportTable(top = top, tools = { m, wide -> NineModes(m, wide, mode, daily) { if (it != mode) { store.playTap(); mode = it } } }, slim = .46f, broad = 2.0f) { _ ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Spacer(Modifier.fillMaxSize().drawWithCache { val lay = NineLayout(size, density); val pic = bakeNineTable(lay, size, density); onDrawBehind { drawImage(pic) } }); NotePill("Setting up the table", Alignment.Center) }
        }
        return
    }
    key(mode, now.seed, now.cleared) {
        NineTable(game, store, now, { s -> when (mode) { 0 -> ladder = s; 1 -> versus = s; else -> duo = s } }, mode, endless, finished, daily, level, top,
            onMode = { if (it != mode) { store.playTap(); mode = it } },
            onEnd = { s ->
                when (mode) {
                    0 -> if (endless) {
                        if (s.winner == 0) { val c = s.cleared + 1; store.updateVaultBestScore(game, c); pending = c; ladder = null }
                        else { finished = true; store.updateVaultBestScore(game, s.cleared); store.recordVaultLoss(game, "Run ended", if (s.cleared == 1) "You cleared one table" else "You cleared ${s.cleared} tables") }
                    } else {
                        finished = true
                        if (s.winner == 0) store.recordVaultWin(game, 100 + level * 10 + (3 - s.hints.coerceAtMost(3)) * 40, "Table cleared!", NineBall.stars(s))
                        else store.recordVaultLoss(game, "Run-out missed", if (s.why == 2) "A foul ends the run. Try this table again" else "Every shot must pot a ball. Try this table again")
                    }
                    1 -> { val a = s.won + if (s.winner == 0) 1 else 0; val b = s.lost + if (s.winner == 0) 0 else 1; versus = NineBall.rack(1, seed(), 1, s.strength, 1 - s.breaker, s.copy(won = a, lost = b)) }
                    else -> { val a = s.won + if (s.winner == 0) 1 else 0; val b = s.lost + if (s.winner == 0) 0 else 1; duo = NineBall.rack(1, seed(), 2, 1, 1 - s.breaker, s.copy(won = a, lost = b)) }
                }
            })
    }
}

private fun nineWho(turn: Int, mode: Int) = if (mode == 2) duel2pName(turn) else if (turn == 0) "You" else "The computer"

private fun nineNoteWords(n: NineNote, me: Int, mode: Int, spotted: Boolean): String {
    val other = nineWho(1 - me, mode); val may = if (other == "You") "You may place the white anywhere" else "$other may place the white anywhere"
    val extra = if (spotted) ". The 9 goes back on its spot" else ""
    return when (n) {
        NineNote.FOUL_WHITE -> "The white went down. $may$extra"
        NineNote.FOUL_NOTHING -> "No ball touched. $may$extra"
        NineNote.FOUL_WRONG -> "The lowest ball must be hit first. $may$extra"
        NineNote.FOUL_RAIL -> "No cushion after the touch. $may$extra"
        NineNote.FOUL_BREAK -> "Four balls must reach a cushion on the break. $may"
        NineNote.PUSH -> if (spotted) "Push out. The 9 goes back on its spot" else ""
        else -> if (spotted) "The 9 goes back on its spot" else ""
    }
}

@Composable
private fun NineTable(
    game: VaultGame, store: TopGamesStore, now: NineState, set: (NineState) -> Unit, mode: Int, endless: Boolean, finished: Boolean, daily: Boolean, level: Int,
    top: @Composable (Modifier, Boolean) -> Unit, onMode: (Int) -> Unit, onEnd: (NineState) -> Unit
) {
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(); val sparks = remember { Sparks() }
    val scene = remember { NineScene(now) }; val clock = remember { SportClock(Pool.DT) }
    var shown by remember { mutableStateOf(now) }; var busy by remember { mutableStateOf(false) }; var rolling by remember { mutableStateOf(false) }
    var angle by remember { mutableStateOf(NineBall.towards(now).let { if (now.breaking) -NPI / 2 else it }) }
    var power by remember { mutableStateOf(0f) }; var side by remember { mutableStateOf(0f) }; var follow by remember { mutableStateOf(0f) }
    var spinning by remember { mutableStateOf(false) }; var moving by remember { mutableStateOf(false) }; var cheer by remember { mutableStateOf<String?>(null) }
    var hint by remember { mutableStateOf<NineBall.Idea?>(null) }; var thinking by remember { mutableStateOf(false) }; var pushing by remember { mutableStateOf(false) }
    val start = when { mode == 0 && now.shots == 0 -> if (now.left == 1) "Pot the 9 to clear the table" else "Pot all ${now.left} balls, lowest first, without a miss"; now.breaking && (mode == 2 || now.turn == 0) -> "Break: hit the 1 ball first. Drag to aim, pull the bar"; else -> "" }
    var note by remember { mutableStateOf(start) }
    val jab = remember { Animatable(0f) }; val show = remember { Animatable(0f) }; val rackLift = remember { Animatable(if (now.breaking && now.shots == 0) 0f else 1f) }
    LaunchedEffect(Unit) { if (now.breaking && now.shots == 0) store.playClip("pool_rack.wav", gain = .7f); show.animateTo(1f, tween(480)); if (rackLift.value < 1f) { delay(250); rackLift.animateTo(1f, tween(650, easing = FastOutSlowInEasing)) } }
    val latest by rememberUpdatedState(now)

    fun shoot(shot: NineShot, push: Boolean) {
        if (rolling) return
        busy = true; val before = latest
        scope.launch {
            val pull = power.coerceAtLeast(.15f)
            jab.snapTo(0f); jab.animateTo(1f, tween((110 - 50 * pull).toInt(), easing = FastOutLinearInEasing))
            val done = withContext(Dispatchers.Default) { NineBall.play(before, shot, push) }
            scene.reset(before); NineBall.strike(scene.table, shot); store.playClip("pool_cue_hit.wav", gain = .35f + .65f * shot.power)
            val w = scene.table.discs[0]; val lay0 = lastLayout; if (lay0 != null) sparks.burst(lay0.at(w.x, w.y), Color.White, lay0.u * Pool.R * 1.6f, 6, .5f)
            power = 0f; side = 0f; follow = 0f; scene.since = 0f; note = ""; hint = null; pushing = false
            val fresh = done.state; set(fresh); rolling = true
            while (rolling) delay(30)
            delay(120); val pots = done.potted.filter { it != 0 }
            shown = fresh; scene.reset(fresh)
            note = nineNoteWords(done.note, before.turn, mode, done.nineSpotted)
            if (done.note.name.startsWith("FOUL")) store.playClip("sugar_no.wav", gain = .45f)
            if (done.note == NineNote.PUSH) note = if (mode == 1 && before.turn == 0) "You pushed out. The computer chooses" else if (mode == 2) "${duel2pName(before.turn)} pushed out. ${duel2pName(1 - before.turn)} chooses" else note
            if (done.note == NineNote.THREE_FOULS) note = "Three fouls in a row lose the rack"
            if (pots.size > 1 && done.note == NineNote.POTTED) { cheer = if (pots.size == 2) "Two at once!" else "${pots.size} at once!"; scope.launch { delay(1100); cheer = null } }
            if (mode != 0 && fresh.winner < 0 && fresh.fouls[fresh.turn] == 2 && done.note.name.startsWith("FOUL")) note = "$note. ${nineWho(fresh.turn, mode)} ${if (fresh.turn == 0 && mode == 1) "are" else "is"} on two fouls"
            angle = if (fresh.winner < 0) NineBall.towards(fresh) else angle
            if (fresh.winner >= 0) {
                val good = fresh.winner == 0 || mode == 2
                if (good) { val lay = lastLayout; if (lay != null) for (i in 1..9) sparks.burst(lay.at(Pool.W * (i / 10f), Pool.L * (.3f + .05f * i)), nineColour(i), lay.u * .07f, 10); store.playEffect(FoleyEffect.SUGAR_WIN); store.playClip("crowd_clap.wav", gain = .45f); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                cheer = when { mode == 0 && fresh.winner == 0 -> if (9 in pots) "Nine ball!" else "Table cleared!"; mode == 0 -> if (fresh.why == 2) "Foul" else "Missed"; mode == 2 -> "${duel2pName(fresh.winner)} wins the rack!"; fresh.winner == 0 -> "You win the rack!"; else -> "The computer wins the rack" }
                delay(if (mode == 0 && !endless && true) 900 else 1700); onEnd(fresh); cheer = null
                return@launch
            }
            if (9 in done.potted && done.nineSpotted) store.playClip("pool_rack.wav", gain = .35f)
            busy = false
        }
    }
    LaunchedEffect(Unit) { if (now.winner >= 0) { busy = true; delay(400); onEnd(now) } }

    // The computer chooses after a push-out, or looks at the table, turns the cue and plays.
    LaunchedEffect(shown, busy, finished) {
        if (mode != 1 || busy || finished || shown.turn != 1 || shown.winner >= 0) return@LaunchedEffect
        val s = latest
        if (s.pushed) { delay(700); val take = NineBall.takesPush(s); val next = if (take) NineBall.accept(s) else NineBall.pass(s); set(next); shown = next; note = if (take) "The computer plays on from here" else "The computer hands the shot back to you"; angle = NineBall.towards(next); return@LaunchedEffect }
        thinking = true; val idea = withContext(Dispatchers.Default) { NineBall.think(s) }; delay(380); thinking = false
        var at = s
        if (s.inHand) { val w = scene.table.discs[0]; val x0 = w.x; val y0 = w.y; val go = Animatable(0f); store.playClip("wood_piece_lift.wav", gain = .5f); go.animateTo(1f, tween(440, easing = FastOutSlowInEasing)) { w.put(x0 + (idea.x - x0) * value, y0 + (idea.y - y0) * value); clock.frame++ }; at = NineBall.place(s, idea.x, idea.y); set(at); shown = at.copy(); scene.reset(at) }
        val from = angle; var by = (idea.shot.angle - from).mod(2 * NPI); if (by > NPI) by -= 2 * NPI
        val turn = Animatable(0f); turn.animateTo(1f, tween((380 + 260 * abs(by)).toInt().coerceAtMost(950), easing = FastOutSlowInEasing)) { angle = from + by * value }
        delay(160); turn.snapTo(0f); turn.animateTo(1f, tween(430, easing = FastOutSlowInEasing)) { power = idea.shot.power * value }
        delay(90); shoot(idea.shot.copy(angle = angle), false)
    }

    SportLoop(clock, rolling || scene.sunk.isNotEmpty() || scene.ripples.isNotEmpty()) { dt ->
        if (rolling) {
            scene.table.step(dt) { what, p, q, v ->
                val loud = (v / 3.2f).coerceIn(0f, 1f)
                when (what) {
                    Touch.DISC -> if (v > .03f) { store.playClip("pool_ball_clack_hard.wav", if (loud > .5f) 0 else 1, .10f + .85f * loud); if (v > 1.6f && q != null) { val lay = lastLayout; if (lay != null) sparks.burst(lay.at((p.x + q.x) / 2, (p.y + q.y) / 2), Color.White, lay.u * Pool.R, 4, .4f) }; if (v > 2.5f) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                    Touch.WALL -> if (v > .10f) store.playClip("pool_cushion_thud.wav", 0, .10f + .6f * loud)
                    Touch.POCKET -> { val i = scene.table.discs.indexOf(p); val k = Pool.Pockets.indices.minBy { Pool.far(Pool.Pockets[it].x, Pool.Pockets[it].y, p.x, p.y) }; val h = Pool.Pockets[k]; scene.sunk[i] = 0f; scene.sunkAt[i] = h.x to h.y; scene.ripples[k] = 0f
                        store.playClip("pool_pocket_drop.wav", gain = .5f + .5f * loud); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        val lay = lastLayout; if (lay != null && i in 1..9) sparks.say(if (i == 9) "Nine!" else "$i", lay.at(h.x, h.y) + Offset(0f, -lay.u * .05f), lerp(nineColour(i), Color.White, .25f), big = i == 9) }
                }
            }
            scene.since += dt; val most = scene.table.discs.maxOf { if (it.live) it.speed else 0f }; clock.pace = if (scene.since > 2.5f && most < .45f) 2.2f else 1.1f
            if (scene.table.still && scene.sunk.values.all { it > .35f }) rolling = false
        }
        for (i in scene.sunk.keys.toList()) scene.sunk[i] = scene.sunk.getValue(i) + dt; if (!rolling) scene.sunk.keys.removeAll { scene.sunk.getValue(it) > .5f }
        for (k in scene.ripples.keys.toList()) { val a = scene.ripples.getValue(k) + dt; if (a > .7f) scene.ripples.remove(k) else scene.ripples[k] = a }
    }

    val free by rememberUpdatedState(!busy && !finished && shown.winner < 0 && !shown.pushed && (mode == 2 || shown.turn == 0))
    val choosing = !busy && !finished && shown.pushed && shown.winner < 0 && (mode == 2 || shown.turn == 0)
    SportTable(
        top = top,
        tools = { m, wide ->
            Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NineModes(Modifier.fillMaxWidth(), wide, mode, daily) { if (!rolling && !busy) onMode(it) }
                val tiles = ArrayList<@Composable (Modifier) -> Unit>()
                tiles += { tm -> ToolTile(tm, Icons.Rounded.Lightbulb, "Hint", ready = free && !rolling && hint == null) {
                    store.playTap(); val s = latest
                    scope.launch {
                        val idea = withContext(Dispatchers.Default) { NineBall.think(s, 1f, Random(s.seed + s.shots * 13), exact = true) }
                        var at = s; if (s.inHand) { at = NineBall.place(s, idea.x, idea.y); set(at); shown = at; scene.reset(at) }
                        if (mode == 0) { at = at.copy(hints = at.hints + 1); set(at) }
                        angle = idea.shot.angle; hint = idea; store.playClip("word_marker.wav", gain = .5f)
                        note = if (idea.ball == 0) "No clear pot. A safe touch on the ${s.lowest} is shown" else "Pull the bar to the gold mark"
                    }
                } }
                if (mode != 0) tiles += { tm -> ToolTile(tm, Icons.Rounded.OpenWith, "Push out", active = pushing, ready = free && !rolling && shown.pushChance && !shown.breaking) { store.playTap(); pushing = !pushing; note = if (pushing) "Push out: no ball needs touching. The other player then chooses" else "" } }
                if (mode == 1) tiles += { tm -> ToolTile(tm, Icons.Rounded.Speed, NineBall.Strengths[latest.strength], ready = !rolling && !busy) { store.playTap(); val s = latest.copy(strength = (latest.strength + 1) % 4); set(s); shown = s.copy(); note = "The computer now plays like a ${NineBall.Strengths[s.strength].lowercase()}" } }
                if (mode == 0 && !daily) tiles += { tm -> EndlessTool(tm, store, game.id, endless, !rolling && !busy) }
                ToolGrid(Modifier.fillMaxWidth(), wide, *tiles.toTypedArray())
            }
        },
        slim = .46f, broad = 2.0f
    ) { _ ->
        Box(Modifier.fillMaxSize()) {
            Spacer(Modifier.fillMaxSize().drawWithCache { val lay = NineLayout(size, density); val pic = bakeNineTable(lay, size, density); onDrawBehind { drawImage(pic) } })
            Canvas(Modifier.fillMaxSize().clipToBounds().semantics { contentDescription = "Nine ball table. ${nineWho(shown.turn, mode)} to play. Lowest ball ${shown.lowest}. ${shown.left} balls left" }.pointerInput(mode) {
                awaitEachGesture {
                    val down = awaitFirstDown(); down.consume(); if (!free) return@awaitEachGesture
                    val lay = NineLayout(Size(size.width.toFloat(), size.height.toFloat()), density); val p = down.position; val w = scene.table.discs[0]; val white = lay.at(w.x, w.y)
                    val kind = when { (p - lay.spinAt).getDistance() < lay.spinR * 1.35f -> 1; p.x > lay.barX - lay.bar * .62f && p.y > lay.pullTop - lay.bar * .2f -> 2; latest.inHand && (p - white).getDistance() < maxOf(lay.u * Pool.R * 3f, 26.dp.toPx()) -> 3; else -> 0 }
                    var last = p; val start0 = angle; var turned = 0f; var moved = false; val s0 = side; val f0 = follow
                    // The aim as it was a moment ago: a finger lifting off rolls a little, and that roll must not turn the cue.
                    val trail = ArrayDeque<Pair<Long, Float>>()
                    if (kind == 1) spinning = true; if (kind == 3) { moving = true; store.playClip("wood_piece_lift.wav", gain = .5f) }
                    while (true) {
                        val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume(); val q = ch.position; if ((q - p).getDistance() > 5.dp.toPx()) moved = true
                        when (kind) {
                            1 -> if (ch.pressed) { val r = min(size.width, size.height) * .30f; var a = s0 + (q.x - p.x) / r; var b = f0 - (q.y - p.y) / r; val l = hypot(a, b); if (l > 1f) { a /= l; b /= l }; side = a; follow = b }
                            2 -> if (ch.pressed) power = ((q.y - p.y) / (lay.pullLong * .62f)).coerceIn(0f, 1f)
                            3 -> { val b = lay.back(q); val s = NineBall.place(latest, b.x, b.y); if (s !== latest) { set(s); w.put(s.xs[0], s.ys[0]); hint = null; clock.frame++ } }
                            else -> if (moved && ch.pressed) { val a = atan2(last.y - white.y, last.x - white.x); val b = atan2(q.y - white.y, q.x - white.x); var d = b - a; if (d > NPI) d -= 2 * NPI; if (d < -NPI) d += 2 * NPI
                                // Far from the white the cue turns more slowly, for fine aiming.
                                val far = (q - white).getDistance(); if (far > lay.u * Pool.R * 2) turned += d * (if (far > lay.u * .5f) .5f else 1f); angle = start0 + turned
                                trail.addLast(ch.uptimeMillis to angle); while (trail.size > 40) trail.removeFirst() }
                        }
                        if (ch.pressed) last = q
                        if (!ch.pressed) { if (kind == 0 && moved) { val lift = ch.uptimeMillis; angle = trail.lastOrNull { lift - it.first >= 150 }?.second ?: trail.firstOrNull()?.second ?: angle }; break }
                    }
                    if (kind == 0 && !moved) { val b = lay.back(p); val near = (1..9).filter { latest.up(it) }.minByOrNull { hypot(latest.xs[it] - b.x, latest.ys[it] - b.y) }?.takeIf { hypot(latest.xs[it] - b.x, latest.ys[it] - b.y) < Pool.R * 1.8f }; val tx = near?.let { latest.xs[it] } ?: b.x; val ty = near?.let { latest.ys[it] } ?: b.y; angle = atan2(ty - w.y, tx - w.x); store.playTap() }
                    if (kind == 2) { if (power > .05f) shoot(NineShot(angle, power, side, follow), pushing) else power = 0f }
                    spinning = false; if (moving) { moving = false; store.playClip("wood_piece_place_heavy.wav", gain = .3f); if (hint == null) angle = NineBall.towards(latest) }
                }
            }) {
                clock.frame; val lay = NineLayout(size, density); lastLayout = lay
                drawNineBalls(lay, scene, shown, clock.blend, show.value, rolling, ink)
                if (shown.breaking && rackLift.value < 1f) drawRackFrame(lay, shown, rackLift.value)
                for ((k, a) in scene.ripples) { val h = Pool.Pockets[k]; val c = lay.at(h.x, h.y); val t = a / .7f; drawCircle(Color.White.copy(alpha = .55f * (1f - t)), lay.u * (.05f + .09f * t), c, style = Stroke(2.dp.toPx() * (1f - t * .6f))) }
                val ready = shown.winner < 0 && !rolling && show.value >= 1f && !shown.pushed
                if (ready) drawNineAim(lay, scene, shown, angle, power, jab.value, jab.isRunning, moving, hint != null && (mode == 2 || shown.turn == 0))
                if (latest.inHand && free && ready) { val c = lay.at(scene.table.discs[0].x, scene.table.discs[0].y); val r = lay.u * Pool.R * 1.75f; drawCircle(Color.White.copy(alpha = .9f), r, c, style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(r * .5f, r * .35f)))) }
                drawNinePowerBar(lay, if (rolling) 0f else power, free, side, follow, hint?.takeIf { it.ball > 0 }?.shot?.power)
                if (spinning) drawNineSpin(lay, side, follow)
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
            if (cheer == null && !choosing) NotePill(if (thinking) "The computer is thinking" else note, BiasAlignment(-.35f, .82f))
            if (choosing) NinePushChoice(nineWho(1 - shown.turn, mode), if (mode == 2) duel2pName(shown.turn) else "You",
                onPlay = { store.playTap(); val s = NineBall.accept(latest); set(s); shown = s; note = "Play from here. Hit the ${s.lowest} first"; angle = NineBall.towards(s) },
                onPass = { store.playTap(); val s = NineBall.pass(latest); set(s); shown = s; note = "${nineWho(s.turn, mode)} must play from here"; angle = NineBall.towards(s) })
        }
    }
}

/** The last layout the table was drawn with, so sparks know where pockets are. Only read on the screen's thread. */
private var lastLayout: NineLayout? = null

@Composable
private fun BoxScope.NinePushChoice(pusher: String, chooser: String, onPlay: () -> Unit, onPass: () -> Unit) {
    Surface(Modifier.align(Alignment.Center).padding(20.dp).widthIn(max = 320.dp), shape = RoundedCornerShape(26.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 16.dp, border = BorderStroke(1.dp, Look.Edge)) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("$pusher pushed out", fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
            Text(if (chooser == "You") "Play from here, or hand the shot back" else "$chooser: play from here, or hand the shot back", fontSize = 14.sp, lineHeight = 19.sp, color = Look.InkSoft, textAlign = TextAlign.Center)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LookButton("Play", Modifier.weight(1f).semantics { contentDescription = "Play from here" }, height = 48.dp, onClick = onPlay)
                LookButton("Hand back", Modifier.weight(1f).semantics { contentDescription = "Hand the shot back" }, quiet = true, height = 48.dp, onClick = onPass)
            }
        }
    }
}

@Composable
private fun NineModes(modifier: Modifier, wide: Boolean, mode: Int, daily: Boolean, onMode: (Int) -> Unit) {
    if (daily) return
    Box(modifier) { B5ModePills(listOf("Run-outs", "Computer", "Two players"), mode) { onMode(it) } }
}

/** The score card: what this game is about, the nine balls with the one to hit ringed, and for a match both players with their fouls. */
@Composable
private fun NineCard(modifier: Modifier, s: NineState?, mode: Int, endless: Boolean, level: Int, best: Int) = Surface(modifier, shape = RoundedCornerShape(24.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 8.dp) {
    Column(Modifier.padding(horizontal = 14.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val title = when {
            s == null -> "Level $level  ·  Setting up"
            mode == 0 && endless -> "Endless run-outs  ·  ${s.cleared} cleared  ·  best ${max(best, s.cleared)}"
            mode == 0 -> "Level $level  ·  Run out ${NineBall.ladderBalls(level)} ball${if (NineBall.ladderBalls(level) == 1) "" else "s"}"
            mode == 1 -> "Against the computer  ·  ${NineBall.Strengths[s.strength]}"
            else -> "Two players on one phone"
        }
        Text(title, color = Look.InkSoft, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (s != null && mode != 0) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (who in 0..1) {
                val on = s.turn == who && s.winner < 0; val col = if (who == 0) NineYou else NineRival
                val k by androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0f)
                Row(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(lerp(Look.CreamDeep, col, .26f * k)).border(2.dp, col.copy(alpha = .85f * k), RoundedCornerShape(14.dp)).padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(col.copy(alpha = .4f + .6f * k)))
                    Column(Modifier.weight(1f)) {
                        Text(if (mode == 2) duel2pName(who) else if (who == 0) "You" else "Computer", fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                            repeat(2) { i -> Box(Modifier.size(7.dp).clip(CircleShape).background(if (i < s.fouls[who]) Color(0xFFE0465A) else Look.InkSoft.copy(alpha = .22f))) }
                            Text(if (on) " to play" else if (s.fouls[who] == 1) " 1 foul" else if (s.fouls[who] > 1) " 2 fouls" else "", fontSize = 11.sp, lineHeight = 13.sp, color = if (on) col.copy(alpha = .9f) else Color(0xFFE0465A), fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
                        }
                    }
                    Text("${if (who == 0) s.won else s.lost}", fontSize = 20.sp, lineHeight = 22.sp, fontWeight = FontWeight.Black)
                }
            }
        }
        if (s != null) Canvas(Modifier.fillMaxWidth().height(26.dp).semantics { contentDescription = "Lowest ball ${s.lowest}. Balls left: ${(1..9).filter { s.up(it) }.joinToString()}" }) {
            val show = if (mode == 0) (10 - (if (s.endless) NineBall.endlessBalls(s.cleared) else NineBall.ladderBalls(s.level))..9).toList() else (1..9).toList()
            val r = min(size.height * .42f, size.width / (show.size * 2.6f + 1f)); val gap = r * 2.6f; val x0 = size.width / 2 - gap * (show.size - 1) / 2f
            for ((i, n) in show.withIndex()) {
                val c = Offset(x0 + i * gap, size.height / 2); val up = s.up(n)
                if (up) { if (n == s.lowest && s.winner < 0) drawCircle(Color(0xFFFFC83D), r * 1.32f, c, style = Stroke(r * .22f)); drawNineFlatBall(c, r, n, ink = null) }
                else { drawCircle(Look.InkSoft.copy(alpha = .16f), r, c); drawCircle(Look.InkSoft.copy(alpha = .35f), r * .25f, c) }
            }
        }
    }
}

// ==================== DRAWING ====================

/** A small ball for the score card: its colour, a stripe for the 9, a light from the upper left. */
private fun DrawScope.drawNineFlatBall(c: Offset, r: Float, n: Int, ink: TextMeasurer?) {
    val col = nineColour(n)
    if (n > 8) { drawCircle(PoolColours[0], r, c); drawRect(col, c - Offset(r * .9f, r * .52f), Size(r * 1.8f, r * 1.04f)) } else drawCircle(col, r, c)
    drawCircle(PoolColours[0], r * .42f, c)
    drawCircle(SafeBrush.radialGradient(0f to Color.White.copy(alpha = .55f), .35f to Color.Transparent, 1f to Color.Black.copy(alpha = .40f), center = c - Offset(r * .35f, r * .4f), radius = r * 1.6f), r, c)
}

/** The table painted once: black lacquer rails, a steel cap on each pocket, blue cloth lit by a long lamp. */
private fun bakeNineTable(lay: NineLayout, size: Size, density: Float): ImageBitmap = bake(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1)) {
    val u = lay.u; val c = lay.corner; val t = lay.table; val rad = CornerRadius(u * .06f); val rng = Random(9)
    // A soft shadow on the floor, then the lacquered frame with a chrome line round it.
    for (i in 8 downTo 1) drawRoundRect(Color.Black.copy(alpha = .05f), c + Offset(-i * 1.0f * density, i * 1.4f * density), Size(t.width + i * 2f * density, t.height + i * .8f * density), CornerRadius(u * .06f + i * density))
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFF3A3F4A), Color(0xFF16181E), Color(0xFF0A0B0F)), c, c + Offset(t.width * .6f, t.height)), c, t, rad)
    drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .20f), Color.Transparent), c.y, c.y + lay.edge * .6f), c, Size(t.width, lay.edge * .7f), rad)
    val e = lay.edge
    // A thin steel inlay half way across the rail.
    val inlay = e * .30f; drawRoundRect(Brush.linearGradient(listOf(Color(0xFFE9EEF5), Color(0xFF7D8694), Color(0xFFD5DBE3)), c, c + Offset(t.width, t.height)), c + Offset(inlay, inlay), Size(t.width - inlay * 2, t.height - inlay * 2), CornerRadius(u * .04f), style = Stroke(1.4f * density))
    // Cloth reaches under the cushions.
    val d = Pool.DEEP * u; val a = lay.o - Offset(d, d); val bed = Size(t.width - 2 * e + 2 * d, t.height - 2 * e + 2 * d)
    drawRect(Color(0xFF05070C), a - Offset(u * .008f, u * .008f), Size(bed.width + u * .016f, bed.height + u * .016f))
    drawRect(Brush.linearGradient(listOf(Color(0xFF2A86DA), Color(0xFF1667B8), Color(0xFF0C4A8C)), a, a + Offset(bed.width * .3f, bed.height)), a, bed)
    // The long lamp over the table makes a soft bright band down its middle.
    val mid = a + Offset(bed.width / 2, bed.height / 2); val long = max(bed.width, bed.height); val narrow = min(bed.width, bed.height)
    for (k in listOf(-.28f, 0f, .28f)) { val p = if (lay.lying) mid + Offset(long * k, 0f) else mid + Offset(0f, long * k); drawCircle(SafeBrush.radialGradient(listOf(Color(0x4CBFE3FF), Color(0x00BFE3FF)), p, narrow * .62f), narrow * .62f, p) }
    drawRect(SafeBrush.radialGradient(listOf(Color.Transparent, Color(0x55031530)), mid, long * .72f), a, bed)
    repeat(2400) { val p = a + Offset(rng.nextFloat() * bed.width, rng.nextFloat() * bed.height); drawLine((if (it % 2 == 0) Color.White else Color(0xFF00122A)).copy(alpha = .04f), p, p + Offset(rng.nextFloat() * 2.4f * density, rng.nextFloat() * 1.2f * density), density * .8f) }
    // The head string and the foot spot where the 1 ball stands.
    val l0 = lay.at(0f, Pool.HeadY); val l1 = lay.at(Pool.W, Pool.HeadY); drawLine(Color.White.copy(alpha = .14f), l0, l1, 1.1f * density)
    drawCircle(Color.White.copy(alpha = .45f), u * .007f, lay.at(Pool.W / 2, NineBall.FootY)); drawCircle(Color.White.copy(alpha = .30f), u * .006f, lay.at(Pool.W / 2, Pool.HeadY))
    // Cushions: a shadow on the cloth, the rubber with its lit nose.
    for (q in Pool.Cushions) {
        fun path(dx: Float, dy: Float) = Path().apply { q.forEachIndexed { i, (x, y) -> val p = lay.at(x, y) + Offset(dx, dy); if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; close() }
        drawPath(path(u * .010f, u * .016f), Color.Black.copy(alpha = .26f))
        val p0 = lay.at(q[0].first, q[0].second); val p1 = lay.at(q[1].first, q[1].second); val back = lay.at((q[2].first + q[3].first) / 2, (q[2].second + q[3].second) / 2); val far = (p0 + p1) / 2f
        val run = p1 - p0; val along = run / run.getDistance().coerceAtLeast(1f); val v = back - far; val straight = v - along * (v.x * along.x + v.y * along.y)
        drawPath(path(0f, 0f), Brush.linearGradient(listOf(Color(0xFF2A8CE0), Color(0xFF0B3F7A)), far, far + straight)); drawLine(Color(0xFF9CD3FF).copy(alpha = .7f), p0, p1, 1.4f * density, StrokeCap.Round)
    }
    // Pockets: a brushed steel cap over black rubber, then the dark drop.
    for ((i, p) in Pool.Pockets.withIndex()) {
        val m = lay.at(p.x, p.y); val r = u * (if (i == 2 || i == 3) .058f else .066f)
        drawCircle(Color.Black.copy(alpha = .35f), r * 1.42f, m + Offset(0f, r * .12f))
        drawCircle(Brush.linearGradient(listOf(Color(0xFFF4F7FB), Color(0xFF8C95A3), Color(0xFFDDE3EA), Color(0xFF6E7684)), m - Offset(r, r), m + Offset(r, r)), r * 1.34f, m)
        drawCircle(Color(0xFF15171C), r * 1.14f, m)
        drawCircle(SafeBrush.radialGradient(0f to Color.Black, .74f to Color(0xFF050507), 1f to Color(0xFF26282E), center = m + Offset(r * .1f, r * .14f), radius = r * 1.08f), r * 1.04f, m)
        drawArc(Color.White.copy(alpha = .55f), 200f, 70f, false, m - Offset(r * 1.25f, r * 1.25f), Size(r * 2.5f, r * 2.5f), style = Stroke(1.2f * density))
    }
    // Round pearl sights set in the rails.
    fun sight(x: Float, y: Float) { val p = lay.at(x, y); val r = u * .0085f; drawCircle(Color(0xFF0A0B0F), r * 1.5f, p); drawCircle(SafeBrush.radialGradient(listOf(Color.White, Color(0xFFBFD6EA)), p - Offset(r * .3f, r * .3f), r * 1.4f), r, p) }
    val out = .086f; for (k in 1..3) { sight(Pool.W * k / 4, -out); sight(Pool.W * k / 4, Pool.L + out) }; for (k in listOf(1, 2, 3, 5, 6, 7)) { sight(-out, Pool.L * k / 8); sight(Pool.W + out, Pool.L * k / 8) }
}

private fun DrawScope.nineLabel(ink: TextMeasurer, n: Int, r: Float) = if (n == 0) null else ink.measure("$n", TextStyle(fontSize = (r * .62f / density).sp / fontScale, fontWeight = FontWeight.Black))

private fun DrawScope.drawNineBalls(lay: NineLayout, scene: NineScene, s: NineState, blend: Float, show: Float, rolling: Boolean, ink: TextMeasurer) {
    val r = lay.u * Pool.R; val discs = scene.table.discs
    fun spot(d: Disc) = if (rolling) lay.at(d.px + (d.x - d.px) * blend, d.py + (d.y - d.py) * blend) else lay.at(d.x, d.y)
    // Shadows from the long lamp fall a little down and to the right.
    for (i in 0..9) { val d = discs[i]; if (!d.live) continue; val c = spot(d); drawOval(SafeBrush.radialGradient(listOf(Color.Black.copy(alpha = .52f), Color.Transparent), c + Offset(r * .38f, r * .52f), r * 1.35f), c + Offset(r * (.38f - 1.35f), r * (.52f - 1.2f)), Size(r * 2.7f, r * 2.4f), alpha = show) }
    // A faint streak behind a fast ball.
    if (rolling) for (i in 0..9) { val d = discs[i]; if (!d.live || d.speed < .9f) continue; val c = spot(d); val v = lay.way(d.vx, d.vy) / d.speed; val k = ((d.speed - .9f) / 3f).coerceIn(0f, 1f); drawLine(Brush.linearGradient(listOf(nineColour(i).copy(alpha = 0f), nineColour(i).copy(alpha = .35f * k)), c - v * (r * (2f + 5f * k)), c), c - v * (r * (2f + 5f * k)), c, r * 1.5f, StrokeCap.Round) }
    for ((i, t) in scene.sunk) { if (t > .34f || i > 9) continue; val d = discs[i]; val (hx, hy) = scene.sunkAt.getValue(i); val k = (t / .34f); val c = lay.at(d.x + (hx - d.x) * k.coerceAtMost(1f), d.y + (hy - d.y) * k.coerceAtMost(1f)); val rr = r * (1f - .35f * k); drawPoolBall(c, rr, i, d, null, lay::way); drawCircle(Color.Black.copy(alpha = (k * 1.1f).coerceIn(0f, 1f)), rr * 1.02f, c) }
    for (i in 0..9) { val d = discs[i]; if (!d.live) continue; val c = spot(d); val k = ((show * 1.5f) - i * .035f).coerceIn(0f, 1f); if (k <= 0f) continue; val rr = r * (1f + .5f * (1f - k)); drawPoolBall(c - Offset(0f, (1f - k) * r * 3f), rr, i, d, nineLabel(ink, i, rr), lay::way)
        // The ball to hit first wears a thin gold ring while it is your turn to look.
        if (i == s.lowest && !rolling && s.winner < 0 && show >= 1f) drawCircle(Color(0xFFFFD15A).copy(alpha = .75f), rr * 1.32f, c, style = Stroke(1.6.dp.toPx())) }
}

/** The wooden diamond rack, lifted off the balls at the start of a rack. */
private fun DrawScope.drawRackFrame(lay: NineLayout, s: NineState, lift: Float) {
    val r = Pool.R; val gap = r * 2 + .0004f; val front = NineBall.FootY + r * 1.6f; val back = NineBall.FootY - gap * .8665f * 4 - r * 1.6f; val midY = NineBall.FootY - gap * .8665f * 2; val half = gap * 1.5f + r * 1.7f
    val pts = listOf(Pool.W / 2 to front, Pool.W / 2 + half to midY, Pool.W / 2 to back, Pool.W / 2 - half to midY).map { lay.at(it.first, it.second) }
    val up = lay.way(0f, -1f) * (lift * lay.u * .25f); val a = (1f - lift).coerceIn(0f, 1f)
    val path = Path().apply { pts.forEachIndexed { i, p -> val q = p + up; if (i == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) }; close() }
    drawPath(path, Color.Black.copy(alpha = .3f * a), style = Stroke(lay.u * .022f, join = StrokeJoin.Round))
    drawPath(path, Brush.linearGradient(listOf(Color(0xFFD9A066), Color(0xFF8A5126)), pts[0], pts[2]), alpha = a, style = Stroke(lay.u * .016f, join = StrokeJoin.Round))
    drawPath(path, Color(0xFFFFE2B8), alpha = a * .6f, style = Stroke(lay.u * .004f, join = StrokeJoin.Round))
}

/** The cue, and only with a hint: where the white will meet a ball and where that ball goes. */
private fun DrawScope.drawNineAim(lay: NineLayout, scene: NineScene, s: NineState, angle: Float, power: Float, jab: Float, jabbing: Boolean, moving: Boolean, guide: Boolean) {
    val w = scene.table.discs[0]; if (!w.live) return
    val c = lay.at(w.x, w.y); val dir = lay.way(cos(angle), sin(angle)); val r = lay.u * Pool.R; val thin = 1.7.dp.toPx()
    val one = lay.at(0f, 0f); val two = lay.at(Pool.W, Pool.L)
    if (guide && !moving) clipRect(min(one.x, two.x), min(one.y, two.y), max(one.x, two.x), max(one.y, two.y)) { scene.table.look(w, cos(angle), sin(angle))?.let { m ->
        val g = lay.at(m.x, m.y); val from = c + dir * (r * 1.15f); if ((g - c).getDistance() > r * 2) drawLine(Color(0xFFFFE27A).copy(alpha = .85f), from, g - dir * r, thin, StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(thin * 4, thin * 3)))
        drawCircle(Color.White.copy(alpha = .18f), r, g); drawCircle(Color(0xFFFFE27A), r, g, style = Stroke(thin))
        val b = m.disc; if (b != null) {
            val full = -(m.nx * cos(angle) + m.ny * sin(angle)); val n = lay.way(-m.nx, -m.ny); val bc = lay.at(b.x, b.y)
            drawLine(Color(0xFFFFE27A), bc + n * (r * 1.1f), bc + n * (r * (1.4f + 8f * full)), thin * 1.3f, StrokeCap.Round)
            val tx = cos(angle) + m.nx * full; val ty = sin(angle) + m.ny * full; val l = hypot(tx, ty); if (l > .06f) { val q = lay.way(tx / l, ty / l); drawLine(Color.White.copy(alpha = .5f), g + q * r, g + q * (r * (1f + 5f * l)), thin, StrokeCap.Round) }
        }
    } }
    if (moving) return
    // A modern cue: maple shaft, a steel joint, black butt with a blue ring and a rubber end.
    val back = r * (1.5f + 7.5f * power) * (if (jabbing) 1f - jab else 1f) + r * .3f; val tip = c - dir * (r + back); val long = lay.u * 1.2f; val butt = tip - dir * long; val side = Offset(-dir.y, dir.x); val w0 = r * .19f; val w1 = r * .44f
    val sh = Offset(r * .55f, r * .95f)
    fun taper(a: Float, b: Float, col: List<Color>) { val p = tip - dir * (long * a); val q = tip - dir * (long * b); val wa = w0 + (w1 - w0) * a; val wb = w0 + (w1 - w0) * b; val lit = if (side.x * -.6f + side.y * -.8f > 0) side else -side; val path = Path().apply { moveTo(p.x + side.x * wa, p.y + side.y * wa); lineTo(q.x + side.x * wb, q.y + side.y * wb); lineTo(q.x - side.x * wb, q.y - side.y * wb); lineTo(p.x - side.x * wa, p.y - side.y * wa); close() }; drawPath(path, Brush.linearGradient(col, p + lit * wb, p - lit * wb)) }
    drawLine(Color.Black.copy(alpha = .28f), tip + sh, butt + sh, w1 * 1.7f, StrokeCap.Round)
    taper(.012f, .52f, listOf(Color(0xFFFFF1D6), Color(0xFFEBCB97), Color(0xFFB08550)))
    taper(.52f, .56f, listOf(Color(0xFFF7FAFF), Color(0xFF9AA4B4), Color(0xFF4A5260)))
    taper(.56f, .97f, listOf(Color(0xFF4A4F5C), Color(0xFF1A1C22), Color(0xFF07080B)))
    taper(.70f, .73f, listOf(Color(0xFF7CC4FF), Color(0xFF2479D0), Color(0xFF0E3E78))); taper(.88f, .90f, listOf(Color(0xFF7CC4FF), Color(0xFF2479D0), Color(0xFF0E3E78)))
    taper(.97f, 1f, listOf(Color(0xFF3A3A3A), Color(0xFF0E0E0E)))
    taper(.006f, .03f, listOf(Color.White, Color(0xFFEDE6D6), Color(0xFFB9AF98))); drawLine(Color(0xFF3C83C8), tip - dir * (r * .02f), tip - dir * (r * .16f), w0 * 1.9f)
}

private fun DrawScope.drawNinePowerBar(lay: NineLayout, power: Float, ready: Boolean, side: Float, follow: Float, mark: Float?) {
    val w = lay.bar * .70f; val x = lay.barX - w / 2; val y = lay.pullTop; val h = lay.pullLong; val dim = if (ready) 1f else .5f
    drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF2A2F3A), Color(0xFF101318), Color(0xFF2A2F3A)), x, x + w), Offset(x, y), Size(w, h), CornerRadius(w * .5f))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFE9EEF5), Color(0xFF7D8694)), y, y + h), Offset(x, y), Size(w, h), CornerRadius(w * .5f), style = Stroke(1.6.dp.toPx()))
    val go = h * .62f * power; val inner = w * .62f; val top = y + w * .2f
    if (power > .01f) drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF9FD8FF), Color(0xFF2E8BEA), Color(0xFF7A3EE6)), top, top + h * .62f), Offset(lay.barX - inner / 2, top), Size(inner, go + inner), CornerRadius(inner / 2), alpha = .95f)
    for (i in 1..5) drawLine(Color.White.copy(alpha = .30f * dim), Offset(x + w * .14f, top + h * .62f * i / 5), Offset(x + w * .30f, top + h * .62f * i / 5), 1.4.dp.toPx(), StrokeCap.Round)
    if (mark != null) { val my = top + h * .62f * mark + inner / 2; drawLine(Color(0xFFFFD15A), Offset(x - w * .12f, my), Offset(x + w * 1.12f, my), 3.dp.toPx(), StrokeCap.Round) }
    // A little cue rides in the slot.
    val cx = lay.barX; val t = top + go; val end = min(y + h - w * .12f, t + (h - w * .4f) * .86f); val cw = w * .15f
    drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFFFF1D6), Color(0xFFDCB37A), Color(0xFF9A6E3A)), cx - cw, cx + cw), Offset(cx - cw * .72f, t), Size(cw * 1.44f, (end - t) * .55f), CornerRadius(cw * .5f), alpha = dim)
    drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF4A4F5C), Color(0xFF07080B)), cx - cw, cx + cw), Offset(cx - cw, t + (end - t) * .55f), Size(cw * 2, (end - t) * .45f), CornerRadius(cw * .5f), alpha = dim)
    drawRoundRect(Color(0xFF3C83C8), Offset(cx - cw * .72f, t), Size(cw * 1.44f, cw * .7f), CornerRadius(cw * .3f), alpha = dim)
    if (ready && power < .01f) for (i in 0..1) { val yy = top + h * (.40f + .05f * i); drawPath(Path().apply { moveTo(cx - w * .22f, yy); lineTo(cx, yy + w * .16f); lineTo(cx + w * .22f, yy) }, Color.White.copy(alpha = .85f - .3f * i), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    val s = lay.spinAt; val r = lay.spinR; drawCircle(Color(0xFF101318), r * 1.2f, s); drawCircle(Color(0xFFB9C2CF), r * 1.2f, s, style = Stroke(1.2.dp.toPx()))
    drawCircle(SafeBrush.radialGradient(0f to Color.White, .6f to Color(0xFFF3EDDC), 1f to Color(0xFFB9B09A), center = s - Offset(r * .35f, r * .4f), radius = r * 1.6f), r, s, alpha = dim); drawCircle(Color(0xFF2E6FD8), r * .20f, s + Offset(side * r * .66f, -follow * r * .66f), alpha = dim)
}

private fun DrawScope.drawNineSpin(lay: NineLayout, side: Float, follow: Float) {
    val r = min(size.width, size.height) * .30f; val c = lay.corner + Offset(lay.table.width / 2, lay.table.height / 2); drawRoundRect(Color.Black.copy(alpha = .42f), lay.corner, lay.table, CornerRadius(lay.u * .06f)); drawCircle(Color.Black.copy(alpha = .3f), r * 1.04f, c + Offset(r * .05f, r * .1f))
    drawCircle(SafeBrush.radialGradient(0f to Color.White, .55f to Color(0xFFF6F0E0), 1f to Color(0xFFB4AA94), center = c - Offset(r * .35f, r * .4f), radius = r * 1.6f), r, c)
    for (k in listOf(.35f, .70f)) drawCircle(Color(0xFFB0A58E).copy(alpha = .6f), r * k, c, style = Stroke(1.5.dp.toPx())); drawLine(Color(0xFFB0A58E).copy(alpha = .6f), c - Offset(r * .8f, 0f), c + Offset(r * .8f, 0f), 1.2.dp.toPx()); drawLine(Color(0xFFB0A58E).copy(alpha = .6f), c - Offset(0f, r * .8f), c + Offset(0f, r * .8f), 1.2.dp.toPx())
    val p = c + Offset(side, -follow) * (r * .70f); drawCircle(Color.Black.copy(alpha = .25f), r * .13f, p + Offset(r * .01f, r * .03f)); drawSportBall(p, r * .12f, Color(0xFF2E6FD8))
}

// ==================== HOW TO PLAY AND COVER ====================

private fun DrawScope.nineCloth() {
    drawRect(Brush.linearGradient(listOf(Color(0xFF2A86DA), Color(0xFF0C4A8C)), Offset.Zero, Offset(size.width * .4f, size.height)))
    drawCircle(SafeBrush.radialGradient(listOf(Color(0x40BFE3FF), Color.Transparent), center, size.maxDimension * .6f), size.maxDimension * .6f, center)
    val h = size.height * .07f; drawRect(Brush.verticalGradient(listOf(Color(0xFF3A3F4A), Color(0xFF0A0B0F)), 0f, h), size = Size(size.width, h)); drawLine(Color(0xFFD5DBE3), Offset(0f, h * .4f), Offset(size.width, h * .4f), 1.2.dp.toPx())
    drawRect(Brush.verticalGradient(listOf(Color(0xFF0B3F7A), Color(0xFF2A8CE0)), h, h * 1.8f), Offset(0f, h), Size(size.width, h * .8f)); drawLine(Color(0xFF9CD3FF).copy(alpha = .7f), Offset(0f, h * 1.8f), Offset(size.width, h * 1.8f), 1.5.dp.toPx())
}
private fun DrawScope.nineHole(c: Offset, r: Float) { drawCircle(Brush.linearGradient(listOf(Color(0xFFF4F7FB), Color(0xFF8C95A3), Color(0xFFDDE3EA)), c - Offset(r, r), c + Offset(r, r)), r * 1.25f, c); drawCircle(Color(0xFF060608), r * 1.06f, c) }
private fun DrawScope.nineGuideBall(c: Offset, r: Float, n: Int, ink: TextMeasurer, roll: Float = 0f, dx: Float = 1f, dy: Float = 0f) {
    drawCircle(Color.Black.copy(alpha = .30f), r, c + Offset(r * .3f, r * .42f))
    val a = roll / r / 2; val d = Disc(0f, 0f, 1f); val co = cos(a) * .7071f; val k = sin(a) * .7071f; val ax = dy; val ay = -dx
    d.qw = co + ax * k; d.qx = -ay * k; d.qy = ax * k - co; d.qz = ay * k
    drawPoolBall(c, r, n, d, nineLabel(ink, n, r)) { x, y -> Offset(-y, x) }
}
private fun DrawScope.nineGuideCue(tip: Offset, dir: Offset, long: Float, r: Float) { drawLine(Color.Black.copy(alpha = .25f), tip + Offset(r * .5f, r * .7f), tip - dir * long + Offset(r * .5f, r * .7f), r * .6f, StrokeCap.Round); drawLine(Color(0xFFEBCB97), tip, tip - dir * (long * .55f), r * .42f, StrokeCap.Round); drawLine(Color(0xFFB9C2CF), tip - dir * (long * .55f), tip - dir * (long * .6f), r * .5f); drawLine(Color(0xFF1A1C22), tip - dir * (long * .6f), tip - dir * long, r * .62f, StrokeCap.Round); drawLine(Color(0xFF2479D0), tip - dir * (long * .74f), tip - dir * (long * .77f), r * .64f); drawLine(Color(0xFF3C83C8), tip, tip - dir * (r * .2f), r * .44f) }

internal val NineBallGuide = listOf(
    GuidePage("Hit the lowest ball first", "Drag on the table to turn the cue, then pull the bar and let go. The white must touch the lowest ball first.", 3.4f) { t, ink ->
        nineCloth(); val r = size.height * .072f; val w = Offset(size.width * .22f, size.height * .70f); val one = Offset(size.width * .58f, size.height * .46f); val other = Offset(size.width * .78f, size.height * .72f)
        val go = glide(t, 1.3f, 2.0f); val dir = (one - w) / (one - w).getDistance(); val wc = w + (one - dir * (r * 2) - w) * go; val hit = glide(t, 2.0f, 2.8f); val oc = one + Offset(size.width * .14f, -size.height * .22f) * hit
        drawCircle(Color(0xFFFFD15A), r * 1.35f, oc, style = Stroke(2.dp.toPx())); nineGuideBall(oc, r, 1, ink, hit * 30f); nineGuideBall(other, r, 4, ink); nineGuideBall(wc, r, 0, ink, (wc - w).getDistance())
        if (go < .02f) nineGuideCue(w - dir * (r * (1.6f + 1.5f * glide(t, .3f, 1.1f))), dir, r * 12f, r)
        drawFinger(Offset(size.width * .86f, size.height * (.30f + .36f * glide(t, .3f, 1.1f))), r * 2.1f, 1f - glide(t, 1.2f, 1.5f), t > .25f && t < 1.25f)
    },
    GuidePage("Sink the nine to win", "Pot balls in any order once the lowest is hit first. Whoever sinks the 9 in a fair shot wins the rack.", 3.4f) { t, ink ->
        nineCloth(); val r = size.height * .072f; val hole = Offset(size.width * .88f, size.height * .2f); nineHole(hole, r * 1.5f)
        val nine = Offset(size.width * .66f, size.height * .38f); val three = Offset(size.width * .46f, size.height * .54f); val k = glide(t, .5f, 1.1f); val j = glide(t, 1.1f, 1.9f)
        val dir = (hole - nine) / (hole - nine).getDistance(); val tc = three + (nine - dir * (r * 2) - three) * k
        nineGuideBall(if (j < 1f) nine + (hole - nine) * j else hole, r * (1f - .6f * glide(t, 1.7f, 1.9f)), 9, ink, j * 40f, dir.x, dir.y); nineGuideBall(tc, r, 3, ink, k * 30f)
        if (t > 1.9f) { val a = glide(t, 1.9f, 2.4f); drawCircle(Color(0xFFFFD15A).copy(alpha = 1f - a), r * (1.2f + 2.5f * a), hole, style = Stroke(3.dp.toPx())); readableText(ink, "Nine ball!", Offset(size.width * .45f, size.height * .2f), size.height * .1f * (.7f + .3f * a), Color(0xFFFFE27A)) }
    },
    GuidePage("Fouls give ball in hand", "Miss the lowest ball or sink the white, and the other player puts the white anywhere. Three fouls in a row lose.", 3.4f) { t, ink ->
        nineCloth(); val r = size.height * .072f; val hole = Offset(size.width * .14f, size.height * .26f); nineHole(hole, r * 1.5f)
        val drop = glide(t, .3f, 1.0f); val wc = Offset(size.width * .5f, size.height * .6f) + (hole - Offset(size.width * .5f, size.height * .6f)) * drop
        if (drop < 1f) nineGuideBall(wc, r * (1f - .5f * glide(t, .8f, 1.0f)), 0, ink, drop * 50f)
        val back = glide(t, 1.4f, 2.4f); if (t > 1.3f) { val p = Offset(size.width * .30f, size.height * .75f) + Offset(size.width * .36f, -size.height * .22f) * back; drawCircle(Color.White, r * 1.7f, p, style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(r * .5f, r * .35f)))); nineGuideBall(p, r, 0, ink); drawFinger(p + Offset(r * .2f, r * .9f), r * 2.1f, 1f - glide(t, 2.6f, 3f), t < 2.6f) }
        nineGuideBall(Offset(size.width * .82f, size.height * .62f), r, 2, ink)
    },
    GuidePage("Climb the run-out ladder", "Each level lays out balls with the white in your hand. Pot them all, lowest first, without a miss.", 3.6f) { t, ink ->
        nineCloth(); val r = size.height * .07f; for (i in 0 until 4) { val gone = glide(t, .4f + i * .55f, .7f + i * .55f); if (gone < 1f) nineGuideBall(Offset(size.width * (.2f + i * .2f), size.height * .5f + gone * r), r * (1f - gone), 6 + i, ink) }
        for (i in 0 until 4) { val on = t > .7f + i * .55f; drawCircle(if (on) Color(0xFFFFD15A) else Color.White.copy(alpha = .35f), r * .22f, Offset(size.width * (.38f + i * .08f), size.height * .82f)) }
    }
)

internal fun DrawScope.drawNineCover(ink: TextMeasurer) {
    val h = min(size.width * .86f, size.height * .86f); val c = center; val w = min(size.width * .86f, h * 1.55f); val o = c - Offset(w / 2, h / 2)
    drawRoundRect(Color.Black.copy(alpha = .30f), o + Offset(0f, h * .045f), Size(w, h), CornerRadius(h * .14f))
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFF3A3F4A), Color(0xFF0A0B0F)), o, o + Offset(w, h)), o, Size(w, h), CornerRadius(h * .14f))
    drawRoundRect(Color(0xFFD5DBE3), o + Offset(h * .035f, h * .035f), Size(w - h * .07f, h * .93f), CornerRadius(h * .11f), style = Stroke(h * .008f))
    val ci = o + Offset(h * .09f, h * .09f); val cs = Size(w - h * .18f, h * .82f)
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFF2A86DA), Color(0xFF0C4A8C)), ci, ci + Offset(cs.width * .4f, cs.height)), ci, cs, CornerRadius(h * .07f))
    drawCircle(SafeBrush.radialGradient(listOf(Color(0x50BFE3FF), Color.Transparent), c, w * .45f), w * .45f, c)
    nineHole(o + Offset(w - h * .12f, h * .12f), h * .08f); nineHole(o + Offset(h * .12f, h * .88f), h * .08f)
    // A small diamond of balls with the 9 in front.
    val r = h * .105f; val g = r * 2.02f
    val spots = listOf(0f to -2f, -.5f to -1f, .5f to -1f, -1f to 0f, 1f to 0f, -.5f to 1f, .5f to 1f, 0f to 2f)
    val nums = listOf(1, 3, 7, 5, 4, 8, 2, 6)
    for ((i, p) in spots.withIndex()) nineGuideBall(c + Offset(p.first * g - r * 1.3f, p.second * g * .87f), r * .92f, nums[i], ink, r * (i % 3), 1f, .3f * (i % 2))
    nineGuideBall(c + Offset(-r * 1.3f, 0f), r * 1.12f, 9, ink, r * .2f)
    nineGuideBall(c + Offset(r * 2.6f, r * 1.2f), r * .95f, 0, ink, r)
}
