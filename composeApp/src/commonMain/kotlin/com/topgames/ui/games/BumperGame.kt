package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.rotateRad
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val BumperPi = PI.toFloat()
private val BumperColours = listOf(Color(0xFFE8423C), Color(0xFF2F7DE0), Color(0xFF2FAE62), Color(0xFFF2A51F))
private val BumperFriendNames = listOf("Red", "Blue", "Green", "Gold")
private val BumperBotNames = listOf("You", "Bo", "Pip", "Zed")
private enum class BumperStage { READY, COUNT, PLAY, OVER }

/**
 * The rink in the middle of the board and a stick pad in each driver's corner. Seat 0 lower left, 1 upper right,
 * 2 lower right, 3 upper left: the same corners the cars start in, so each driver sits behind their own car.
 */
private class BumperLayout(val size: Size, val cars: Int) {
    val c = Offset(size.width / 2, size.height / 2)
    val m = min(size.width, size.height)
    val padR = m * .115f
    /** Pixels of one metre on the rink. */
    val s = min(size.width, size.height) * .455f / Bumper.RINK
    fun corner(seat: Int): Offset { val inset = padR * 1.22f
        return when (seat) { 0 -> Offset(inset, size.height - inset); 1 -> Offset(size.width - inset, inset); 2 -> Offset(size.width - inset, size.height - inset); else -> Offset(inset, inset) } }
    /** Upper seats read their words turned round. */
    fun turn(seat: Int) = if (seat == 1 || seat == 3) 180f else 0f
    fun at(x: Float, y: Float) = Offset(c.x + x * s, c.y + y * s)
    /** Which driver a touch belongs to with [people] drivers: the half or quarter of the board nearest their corner. */
    fun owner(p: Offset, people: Int): Int = when (people) {
        1 -> 0
        2 -> if (p.y > size.height / 2) 0 else 1
        3 -> if (p.y > size.height / 2) (if (p.x < size.width / 2) 0 else 2) else 1
        else -> if (p.y > size.height / 2) (if (p.x < size.width / 2) 0 else 2) else (if (p.x > size.width / 2) 1 else 3)
    }
}

/** One finger on a stick: where it went down and where it is now. */
private class BumperStick { var on = false; var base = Offset.Zero; var tip = Offset.Zero; var id: PointerId? = null }

private class BumperScene(n: Int, seed: Int) {
    var rink = BumperRink(n, seed); var clock = 0f; var since = 0f; val motes = Motes(320)
    val sticks = Array(4) { BumperStick() }; val keys = HashSet<Key>()
    var shout = ""; var shoutAt = -9f; var shoutColour = Color.White; var shake = 0f; var roundWinner = -1
    val flashes = ArrayList<Triple<Offset, Float, Color>>()
    var floorPic: ImageBitmap? = null; var padR = 60f
}

@Composable
internal fun BumperGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { BumperFair(game, state, store, endless) }
}

@Composable
private fun BumperFair(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<DuoSave<BumperState>>(store, game.id, session) { d -> (d.solo == null || d.solo.endless == endless && (endless || d.solo.level == level) && d.solo.winner < 0 && d.solo.cars in 2..4) && (d.duo == null || d.duo.cars in 2..4 && d.duo.people in 2..d.duo.cars) }
    var solo by remember(session) { mutableStateOf(saved?.solo ?: BumperState(level, endless, cars = 4, people = 1, seed = Random.nextInt(1, 1_000_000))) }
    var duo by remember(session) { mutableStateOf(saved?.duo ?: BumperState(1, true, true, cars = 4, people = 2, seed = Random.nextInt(1, 1_000_000))) }
    var two by remember(session) { mutableStateOf(saved?.two ?: false) }; var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { DuoSave(solo, duo, two) }
    val header = BotSkillLevel.fromId(state.config.botSkillId).ordinal
    key(two) {
        BumperArena(game, store, if (two) duo else solo, { if (two) duo = it else solo = it }, header, two, endless, finished, state.dailyModeActive, onTwo = { if (it != two) { store.playTap(); two = it } }) { s ->
            if (two || endless) { val n = Bumper.next(s); if (!two) store.updateVaultBestScore(game, n.won * 100); if (two) duo = n else solo = n }
            else { finished = true; if (s.winner == 0) store.recordVaultWin(game, 100 + level * 12 + s.points[0] * 20, "King of the rink!", Bumper.stars(s)) else store.recordVaultLoss(game, "Splashed out", "Keep to the middle and bump them when they are near the lights") }
        }
    }
}

@Composable
private fun BumperArena(game: VaultGame, store: TopGamesStore, now: BumperState, set: (BumperState) -> Unit, header: Int, two: Boolean, endless: Boolean, finished: Boolean, daily: Boolean, onTwo: (Boolean) -> Unit, onEnd: (BumperState) -> Unit) {
    val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer()
    val n = now.cars; val people = if (two) now.people.coerceIn(2, n) else 1
    val scene = remember(n) { BumperScene(n, now.seed * 31 + now.round) }; val clock = remember { SportClock(Bumper.DT) }
    var stage by remember { mutableStateOf(BumperStage.READY) }; var cheer by remember { mutableStateOf<String?>(null) }; var over by remember { mutableStateOf(false) }
    val latest by rememberUpdatedState(now)
    val strength = now.level + if (endless) now.won else 0
    var bots by remember { mutableStateOf(emptyList<BumperBot>()) }
    LaunchedEffect(Unit) { if (now.winner >= 0) { delay(300); onEnd(now) } }
    fun human(seat: Int) = seat < people
    fun name(seat: Int) = if (two) BumperFriendNames[seat] else BumperBotNames[seat]
    fun shout(t: String, col: Color) { scene.shout = t; scene.shoutAt = scene.clock; scene.shoutColour = col }

    fun newRound() {
        val s = latest; scene.rink = BumperRink(s.cars, s.seed * 31 + s.round); scene.motes.clear(); scene.since = 0f; scene.roundWinner = -1; scene.flashes.clear(); clock.pace = 1f
        bots = (people until s.cars).map { BumperBot(it, if (two) BumperBot.mix(3, header) else BumperBot.mix(strength, header), s.seed * 7 + it + s.round * 13) }
        stage = BumperStage.COUNT; shout("3", Color.White); store.playClip("bumper_count.wav", 0, .5f)
    }

    fun roundOver(w: Int) {
        val s = if (w >= 0) Bumper.point(latest, w) else Bumper.draw(latest); set(s); stage = BumperStage.OVER; scene.since = 0f; scene.roundWinner = w; clock.pace = 1f
        shout(if (w < 0) "Everyone's wet!" else if (two) "${name(w)} takes it" else if (w == 0) "Last car standing!" else "${name(w)} takes it", if (w >= 0) BumperColours[w].lit(.45f) else Color(0xFFBFE6FF))
        store.playClip(if (w == 0 || two && w >= 0) "crowd_cheer.wav" else "crowd_ooh.wav", gain = .45f)
        if (w >= 0 && human(w)) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (s.winner >= 0) over = true
    }

    SportLoop(clock, stage != BumperStage.READY && !finished) { dt ->
        val c = scene; val r = c.rink; c.clock += dt; c.since += dt; c.motes.step(dt); c.shake = max(0f, c.shake - dt * 3f)
        if (stage == BumperStage.COUNT) {
            val k = (c.since / .6f).toInt()
            if (k >= 3) { stage = BumperStage.PLAY; c.since = 0f; shout("Go!", Color(0xFFFFE27A)); store.playClip("bumper_go.wav", 0, .55f) }
            else if (c.shout != "${3 - k}") { shout("${3 - k}", Color.White); store.playClip("bumper_count.wav", k, .5f) }
        }
        val live = stage == BumperStage.PLAY
        // Sticks: a finger, or keys on a computer.
        for (seat in 0 until n) { val car = r.cars[seat]; if (!human(seat)) continue
            val st = c.sticks[seat]
            // The finger's pull, as part of the stick's reach, with a dead zone in the middle and a smooth rise to full.
            if (live && st.on) { val v = (st.tip - st.base) / max(1f, c.padR * BumperReach); val (sx, sy) = Bumper.stick(v.x, v.y); car.sx = sx; car.sy = sy }
            else { val keys = c.keys; val (l, rr, u, d) = if (two && seat == 1) bumperArrows else if (two) bumperWasd else bumperBoth
                var x = 0f; var y = 0f; if (keys.any { it in l }) x -= 1f; if (keys.any { it in rr }) x += 1f; if (keys.any { it in u }) y -= 1f; if (keys.any { it in d }) y += 1f
                val len = hypot(x, y); if (live && len > 0f && (seat == 0 || two && seat == 1)) { car.sx = x / len; car.sy = y / len } else { car.sx = 0f; car.sy = 0f } }
        }
        if (live) bots.forEach { it.drive(r, dt) } else for (car in r.cars) if (!human(car.seat) || !live) { car.sx = 0f; car.sy = 0f }
        if (stage == BumperStage.PLAY || stage == BumperStage.OVER) r.step(dt) { e, who, v ->
            when (e) {
                BumperEvent.BUMP -> { store.playClip("bumper_bump.wav", Random.nextInt(-2, 3), min(.85f, .35f + v * .1f)); bumperSpark(c, r, who, v, v > 2.5f); c.shake = max(c.shake, min(.5f, v * .1f)); if (human(who) || bumperNear(r, who).let { it >= 0 && human(it) }) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                BumperEvent.WALLOP -> { store.playClip("bumper_wallop.wav", 0, min(.9f, .4f + v * .08f)); c.shake = min(1f, v * .16f); bumperSpark(c, r, who, v, true); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                BumperEvent.PICK -> { val car = r.cars[who]; store.playClip("bumper_pick.wav", v.toInt() * 2, .55f); repeat(16) { val a = c.motes.rng.nextFloat() * 2 * BumperPi; c.motes.add(car.x, car.y, cos(a) * 2.2f, sin(a) * 2.2f, .07f, .5f, BumperPowerColours[v.toInt()].lit(.3f), kind = 2) }
                    c.flashes += Triple(Offset(car.x, car.y), c.clock, BumperPowerColours[v.toInt()]) }
                BumperEvent.TEETER -> { store.playClip("pool_cushion_thud.wav", -2, min(.7f, .3f + v * .1f)); store.playClip("crowd_ooh.wav", gain = .22f); bumperRailPuff(c, r.cars[who]) }
                BumperEvent.RAIL -> { store.playClip("pool_cushion_thud.wav", Random.nextInt(-1, 2), min(.55f, .18f + v * .09f)); if (v > 2f) bumperRailPuff(c, r.cars[who]) }
                BumperEvent.FALL -> { val car = r.cars[who]; store.playClip("bumper_splash.wav", 0, .75f); bumperSplash(c, car.x, car.y); if (human(who)) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (live && !two && who == 0 && r.alive > 1) { clock.pace = 2.2f; shout("Splash!", Color(0xFFBFE6FF)) } }
                BumperEvent.SHRINK -> { store.playClip("bumper_count.wav", -5, .4f); shout("Lights going out!", Color(0xFFFFD27A)) }
            }
        }
        if (live && r.winner != -2) roundOver(r.winner)
        if (stage == BumperStage.OVER && c.since > 2.2f && !over) newRound()
        c.flashes.removeAll { c.clock - it.second > .6f }
    }
    LaunchedEffect(over) {
        if (!over) return@LaunchedEffect
        delay(2300); val fin = latest
        if (fin.winner == 0 || two) store.playEffect(FoleyEffect.SUGAR_WIN)
        if (two || endless) { cheer = if (two) "${name(fin.winner)} wins the match!" else if (fin.winner == 0) "You win the match!" else "${name(fin.winner)} wins the match"; delay(1800); cheer = null; onEnd(fin); over = false; stage = BumperStage.READY }
        else onEnd(fin)
    }

    val idle = stage == BumperStage.READY
    // The touch handler keeps running between frames, so it reads these through updated states.
    val canStart by rememberUpdatedState(!finished && !over && now.winner < 0)
    val startRound by rememberUpdatedState { newRound() }
    SportTable(
        top = { m, _ -> BumperCard(m, now, two, endless, scene.roundWinner, stage == BumperStage.OVER) },
        tools = { m, wide ->
            val fresh = idle && now.round == 0
            val carsTile: @Composable (Modifier) -> Unit = { mm -> ToolTile(mm, Icons.Rounded.DirectionsCar, "${now.cars} cars", ready = fresh) { if (fresh) { store.playTap(); val c2 = if (now.cars >= 4) 2 else now.cars + 1; set(now.copy(cars = c2, people = now.people.coerceAtMost(c2))) } } }
            val peopleTile: @Composable (Modifier) -> Unit = { mm -> ToolTile(mm, Icons.Rounded.Groups, "$people people", ready = fresh) { if (fresh) { store.playTap(); set(now.copy(people = if (now.people >= now.cars) 2 else now.people + 1)) } } }
            if (two) PartyTools(m, wide, listOf("Computer", "Friends"), 1, { if (idle) onTwo(it == 1) }, carsTile, peopleTile, short = listOf("Solo", "Friends"))
            else if (daily) PartyTools(m, wide, listOf("Computer", "Friends"), 0, { if (idle) onTwo(it == 1) }, carsTile, short = listOf("Solo", "Friends"))
            else PartyTools(m, wide, listOf("Computer", "Friends"), 0, { if (idle) onTwo(it == 1) }, carsTile, { mm -> EndlessTool(mm, store, game.id, endless, !finished && idle) }, short = listOf("Solo", "Friends"))
        }, slim = .56f, broad = 1.75f
    ) { _ ->
        Box(Modifier.fillMaxSize().sportFrame()) {
            val dark = Look.dark
            Spacer(Modifier.fillMaxSize().drawWithCache { val lay = BumperLayout(size, n); val pic = bake(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1)) { drawBumperWater(lay, dark) }
                val floor = bake(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1)) { drawBumperFloor(lay, dark) }; onDrawBehind { drawImage(pic); scene.floorPic = floor } })
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Bumper car rink with $n cars. Round ${now.round + 1}. Drag on your side to steer and bump the others off" }
                .arcadeKeys { key, down ->
                    val used = key in bumperBoth.toList().flatten() || key == Key.Spacebar || key == Key.Enter
                    if (!used) return@arcadeKeys false
                    if (down) { if (key !in scene.keys && stage == BumperStage.READY && canStart) { store.playTap(); startRound() }; scene.keys += key } else scene.keys -= key
                    true
                }
                .pointerInput(two, people, n) {
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent(); val lay = BumperLayout(Size(size.width.toFloat(), size.height.toFloat()), n); scene.padR = lay.padR
                            for (ch in e.changes) {
                                if (ch.pressed && !ch.previousPressed) {
                                    ch.consume()
                                    if (stage == BumperStage.READY) { if (canStart) { store.playTap(); startRound() }; continue }
                                    val seat = lay.owner(ch.position, people); val st = scene.sticks[seat]
                                    st.on = true; st.id = ch.id; st.base = ch.position; st.tip = ch.position
                                } else {
                                    val st = scene.sticks.firstOrNull { it.id == ch.id } ?: continue
                                    if (!ch.pressed) { st.on = false; st.id = null } else { st.tip = ch.position
                                        // The base follows a finger that goes far, so a driver never has to come back to steer the other way.
                                        val v = st.tip - st.base; val l = hypot(v.x, v.y); val most = lay.padR * BumperReach * 1.1f; if (l > most) st.base = st.tip - v * (most / l) }
                                    ch.consume()
                                }
                            }
                        }
                    }
                }) {
                clock.frame; val lay = BumperLayout(size, n); scene.padR = lay.padR
                drawBumperPlay(lay, scene, clock.blend, people, two, stage, ink)
            }
            Cheer(cheer)
            if (stage == BumperStage.READY && !finished && cheer == null) NotePill(if (now.round == 0) "Bump the others into the water. Touch to start" else "Touch to go on", BiasAlignment(0f, .18f))
        }
    }
}

/** How far a finger pulls for full speed, in stick radii. */
private const val BumperReach = 1.25f

/** The car nearest to car [who], or -1. */
private fun bumperNear(r: BumperRink, who: Int): Int = r.cars.filter { it.seat != who && !it.out }.minByOrNull { hypot(it.x - r.cars[who].x, it.y - r.cars[who].y) }?.seat ?: -1

/** A puff of rubber dust where a car meets the rail. */
private fun bumperRailPuff(c: BumperScene, car: BumperCar) {
    val d = max(.01f, hypot(car.x, car.y)); val x = car.x + car.x / d * Bumper.CAR; val y = car.y + car.y / d * Bumper.CAR; val rng = c.motes.rng
    repeat(8) { val a = rng.nextFloat() * 2 * BumperPi; c.motes.add(x, y, cos(a) * 1.2f, sin(a) * 1.2f, .05f, .4f, if (it % 2 == 0) Color(0xFFFFE27A) else Color.White, kind = 1) }
    c.flashes += Triple(Offset(x, y), c.clock, Color(0xFFFFE2B0))
}

private val bumperWasd = listOf(setOf(Key.A), setOf(Key.D), setOf(Key.W), setOf(Key.S))
private val bumperArrows = listOf(setOf(Key.DirectionLeft), setOf(Key.DirectionRight), setOf(Key.DirectionUp), setOf(Key.DirectionDown))
private val bumperBoth = listOf(setOf(Key.A, Key.DirectionLeft), setOf(Key.D, Key.DirectionRight), setOf(Key.W, Key.DirectionUp), setOf(Key.S, Key.DirectionDown))
private val BumperPowerColours = listOf(Color(0xFFFFB020), Color(0xFF6A7BD8), Color(0xFF39C27A))

/** Every car's name and rounds won; the round's winner is lit. */
@Composable
private fun BumperCard(modifier: Modifier, s: BumperState, two: Boolean, endless: Boolean, roundWinner: Int, showing: Boolean) = Surface(modifier, shape = RoundedCornerShape(24.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 8.dp) {
    Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("${if (two) "Friends" else if (endless) "Endless" else "Level ${s.level}"}  ·  First to ${Bumper.WINS} rounds", color = Look.InkSoft, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        BoxWithConstraints { val across = if (maxWidth < 330.dp && s.cars > 2) 2 else s.cars
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) { for (line in (0 until s.cars).chunked(across)) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (i in line) {
                    val col = BumperColours[i]; val lit = showing && roundWinner == i
                    Row(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (lit) col.copy(alpha = .3f) else Look.CreamDeep).padding(start = 5.dp, end = 7.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(5.dp, 18.dp).clip(RoundedCornerShape(3.dp)).background(col))
                        Spacer(Modifier.width(5.dp))
                        Text(if (two) (if (i < s.people) BumperFriendNames[i] else "Computer") else BumperBotNames[i], Modifier.weight(1f), fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${s.points[i]}", fontSize = 18.sp, lineHeight = 20.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                    }
                }
            } }
        }
    }
}


private fun bumperSpark(c: BumperScene, r: BumperRink, who: Int, v: Float, big: Boolean) {
    val a = r.cars[who]; val b = r.cars.filter { it.seat != who && !it.out }.minByOrNull { hypot(it.x - a.x, it.y - a.y) } ?: return
    val m = Offset((a.x + b.x) / 2, (a.y + b.y) / 2); c.flashes += Triple(m, c.clock, Color(0xFFFFF2C4))
    repeat(if (big) 24 else 12) { val ang = c.motes.rng.nextFloat() * 2 * BumperPi; val sp = (1.6f + c.motes.rng.nextFloat() * 2.4f) * (if (big) 1.5f else 1f); c.motes.add(m.x, m.y, cos(ang) * sp, sin(ang) * sp, .05f, .3f + c.motes.rng.nextFloat() * .2f, if (it % 3 == 0) Color(0xFFFF9A3C) else if (it % 3 == 1) Color(0xFFFFE27A) else Color.White, kind = 1) }
}

private fun bumperSplash(c: BumperScene, x: Float, y: Float) {
    val rng = c.motes.rng
    repeat(30) { val a = rng.nextFloat() * 2 * BumperPi; val sp = .8f + rng.nextFloat() * 2.4f; c.motes.add(x, y, cos(a) * sp, sin(a) * sp, .06f + rng.nextFloat() * .06f, .7f + rng.nextFloat() * .3f, if (it % 3 == 0) Color.White else Color(0xFFBFE6FF), kind = 3) }
    repeat(3) { c.motes.add(x, y, 0f, 0f, .3f, 1.1f + it * .3f, Color.White, grow = 1.4f + it * .5f, kind = 4) }
}

// ==================== DRAWING ====================

/** The water round the rink: a sunny lake with glints by day, a dark lake holding the fair's lights by night. */
private fun DrawScope.drawBumperWater(lay: BumperLayout, dark: Boolean) {
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF0B1630), Color(0xFF132A4E)) else listOf(Color(0xFF3FB6D9), Color(0xFF1E86B8))))
    // Soft swells across the water.
    for (i in 0 until 46) { val p = Offset(size.width * scatter(i, 71), size.height * scatter(i, 72)); val w = lay.m * (.05f + .07f * scatter(i, 73))
        drawArc((if (dark) Color(0xFF6FA8FF) else Color.White).copy(alpha = if (dark) .14f else .30f), 200f, 140f, false, p - Offset(w, w * .3f), Size(w * 2, w * .6f), style = Stroke(1.6f * density, cap = StrokeCap.Round)) }
    if (dark) for (i in 0 until 24) { val p = Offset(size.width * scatter(i, 74), size.height * scatter(i, 75)); val col = BumperColours[i % 4].lit(.3f)
        drawLine(col.copy(alpha = .35f), p, p + Offset(0f, lay.m * .05f), 3f * density, StrokeCap.Round) }
    else for (i in 0 until 30) { val p = Offset(size.width * scatter(i, 76), size.height * scatter(i, 77)); drawCircle(Color.White.copy(alpha = .7f), 1.6f * density, p) }
    // Wooden docks along the free edges, where the drivers stand, and a few floats bobbing on the water.
    val rinkR = Bumper.RINK * lay.s; val tall = size.height > size.width
    val free = if (tall) (size.height / 2 - rinkR) else (size.width / 2 - rinkR)
    if (free > lay.padR * 1.2f) {
        val deep = min(free * .7f, lay.padR * 2.6f)
        for (side in listOf(0, 1)) {
            val r = if (tall) Rect(0f, if (side == 0) size.height - deep else 0f, size.width, if (side == 0) size.height else deep) else Rect(if (side == 0) 0f else size.width - deep, 0f, if (side == 0) deep else size.width, size.height)
            drawRect(Color.Black.copy(alpha = .25f), r.topLeft + Offset(0f, if (tall && side == 1) 6 * density else 0f), r.size)
            drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF5A4230), Color(0xFF3A2A1E)) else listOf(Color(0xFFC89A62), Color(0xFFA27444)), r.top, r.bottom), r.topLeft, r.size)
            val n = 9; for (k in 0..n) { if (tall) { val x = r.left + k * r.width / n; drawLine(Color.Black.copy(alpha = .22f), Offset(x, r.top), Offset(x, r.bottom), 1.5f * density) } else { val y = r.top + k * r.height / n; drawLine(Color.Black.copy(alpha = .22f), Offset(r.left, y), Offset(r.right, y), 1.5f * density) } }
            for (k in 0 until 30) { val p = Offset(r.left + r.width * scatter(k + side * 40, 91), r.top + r.height * scatter(k + side * 40, 92)); drawLine(Color.Black.copy(alpha = .08f), p, p + (if (tall) Offset(0f, r.height * .2f) else Offset(r.width * .2f, 0f)), 1.2f * density) }
            // The dock's front edge and its posts.
            val edge = if (tall) (if (side == 0) r.top else r.bottom) else (if (side == 0) r.right else r.left)
            if (tall) { drawLine(Color(0xFF6A4A2A), Offset(0f, edge), Offset(size.width, edge), 4 * density); for (k in 0..5) { val x = size.width * (k + .5f) / 6f; drawCircle(Color(0xFF5A3A20), 6 * density, Offset(x, edge)); drawCircle(Color(0xFF8A6A48), 4 * density, Offset(x, edge)) } }
            else { drawLine(Color(0xFF6A4A2A), Offset(edge, 0f), Offset(edge, size.height), 4 * density); for (k in 0..5) { val y = size.height * (k + .5f) / 6f; drawCircle(Color(0xFF5A3A20), 6 * density, Offset(edge, y)); drawCircle(Color(0xFF8A6A48), 4 * density, Offset(edge, y)) } }
        }
        // A string of fair lights hung along each dock.
        for (side in listOf(0, 1)) for (k in 0 until 14) { val u = (k + .5f) / 14f; val sag = sin(u * 14f * BumperPi / 2f).let { kotlin.math.abs(it) } * lay.s * .25f
            val p = if (tall) Offset(size.width * u, if (side == 0) size.height - min(free * .7f, lay.padR * 2.6f) + lay.s * .2f + sag else min(free * .7f, lay.padR * 2.6f) - lay.s * .2f - sag) else Offset(if (side == 0) min(free * .7f, lay.padR * 2.6f) - lay.s * .2f - sag else size.width - min(free * .7f, lay.padR * 2.6f) + lay.s * .2f + sag, size.height * u)
            val col = BumperColours[k % 4].lit(.35f); if (dark) drawCircle(SafeBrush.radialGradient(listOf(col.copy(alpha = .5f), Color.Transparent), p, lay.s * .5f), lay.s * .5f, p); drawCircle(col, lay.s * .09f, p) }
    }
    // Floats: red and white rings and a rubber duck, in the open water by the rink.
    for (k in 0 until 3) { val a = (.15f + k * .33f) * 2 * BumperPi + .4f; val p = lay.c + Offset(cos(a), sin(a)) * (rinkR + lay.s * 1.1f); if (p.x < lay.s || p.x > size.width - lay.s || p.y < lay.s || p.y > size.height - lay.s) continue
        if (k == 1) { drawOval(Color.Black.copy(alpha = .2f), p + Offset(-lay.s * .4f, lay.s * .15f), Size(lay.s * .8f, lay.s * .3f)); drawOval(Color(0xFFFFD23F), p - Offset(lay.s * .4f, lay.s * .2f), Size(lay.s * .8f, lay.s * .45f)); drawCircle(Color(0xFFFFD23F), lay.s * .22f, p + Offset(lay.s * .18f, -lay.s * .3f)); drawCircle(Color.Black, lay.s * .04f, p + Offset(lay.s * .24f, -lay.s * .34f)); drawOval(Color(0xFFF7931E), p + Offset(lay.s * .34f, -lay.s * .32f), Size(lay.s * .18f, lay.s * .08f)) }
        else { val rr = lay.s * .34f; drawCircle(Color.Black.copy(alpha = .2f), rr, p + Offset(0f, lay.s * .1f), style = Stroke(rr * .55f)); for (q in 0 until 8) drawArc(if (q % 2 == 0) Color(0xFFE8423C) else Color.White, q * 45f, 45f, false, p - Offset(rr, rr), Size(rr * 2, rr * 2), style = Stroke(rr * .5f)) } }
    // The shadow the platform throws on the water.
    drawCircle(SafeBrush.radialGradient(listOf(Color.Black.copy(alpha = .35f), Color.Transparent), lay.c + Offset(lay.s * .5f, lay.s * .9f), Bumper.RINK * lay.s * 1.15f), Bumper.RINK * lay.s * 1.15f, lay.c + Offset(lay.s * .5f, lay.s * .9f))
}

/** The floor of the rink: dark steel plates worn shiny by years of cars, a painted ring, the rim's side below. */
private fun DrawScope.drawBumperFloor(lay: BumperLayout, dark: Boolean) {
    val r = Bumper.RINK * lay.s; val c = lay.c
    drawCircle(Brush.verticalGradient(listOf(Color(0xFF5A6478), Color(0xFF2B3140)), c.y, c.y + r + lay.s * .45f), r, c + Offset(0f, lay.s * .42f))
    drawCircle(SafeBrush.radialGradient(listOf(if (dark) Color(0xFF4A5470) else Color(0xFF7D879E), if (dark) Color(0xFF262C3E) else Color(0xFF465068)), c - Offset(r * .3f, r * .35f), r * 1.5f), r, c)
    clipPath(Path().apply { addOval(Rect(c, r)) }) {
        val step = r / 3.2f
        var x = c.x - r; while (x < c.x + r) { drawLine(Color.Black.copy(alpha = .22f), Offset(x, c.y - r), Offset(x, c.y + r), 1.4f * density); x += step }
        var y = c.y - r; while (y < c.y + r) { drawLine(Color.Black.copy(alpha = .22f), Offset(c.x - r, y), Offset(c.x + r, y), 1.4f * density); y += step }
        // Rivets at plate corners.
        x = c.x - r; while (x < c.x + r) { y = c.y - r; while (y < c.y + r) { drawCircle(Color.White.copy(alpha = .18f), 1.6f * density, Offset(x + 3 * density, y + 3 * density)); y += step }; x += step }
        // Swirls polished by cars going round.
        for (k in 0 until 9) { val rr = r * (.25f + .08f * k); drawArc(Color.White.copy(alpha = .045f), 20f + k * 37f, 120f, false, c - Offset(rr, rr), Size(rr * 2, rr * 2), style = Stroke(r * .05f)) }
        drawCircle(SafeBrush.radialGradient(listOf(Color.White.copy(alpha = if (dark) .10f else .16f), Color.Transparent), c - Offset(r * .35f, r * .4f), r * .9f), r, c)
        // The painted rings: a middle spot and a warning band near the rim.
        drawCircle(Color(0xFFFFD24A).copy(alpha = .55f), r * .16f, c, style = Stroke(lay.s * .1f))
        drawCircle(Color(0xFFFFD24A).copy(alpha = .35f), r * .84f, c, style = Stroke(lay.s * .1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(lay.s * .5f, lay.s * .35f))))
    }
    drawCircle(Color.White.copy(alpha = .25f), r, c, style = Stroke(1.5f * density))
}

/** The rubber rail round the rim, seen from above: a dark tyre with a light top and a yellow line. [dark] 0..1 sinks it. */
private fun DrawScope.drawBumperRail(lay: BumperLayout, rimPx: Float, dark: Float) {
    if (dark >= .999f) return
    val k = 1f - .65f * dark; val w = lay.s * .34f * k; val rr = rimPx - w * .5f
    drawCircle(Color.Black.copy(alpha = .35f * k), rr, lay.c + Offset(0f, lay.s * .06f), style = Stroke(w * 1.15f))
    drawCircle(Color(0xFF22252C), rr, lay.c, style = Stroke(w))
    drawCircle(Color(0xFF4A505C), rr - w * .12f, lay.c, style = Stroke(w * .42f))
    drawCircle(Color(0xFFFFC83A).copy(alpha = .85f * k), rr + w * .18f, lay.c, style = Stroke(w * .12f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(lay.s * .45f, lay.s * .3f))))
    drawArc(Color.White.copy(alpha = .28f * k), 195f, 80f, false, lay.c - Offset(rr, rr), Size(rr * 2, rr * 2), style = Stroke(w * .2f, cap = StrokeCap.Round))
}

/** Ring of bulbs, power-ups, cars, sparks, splashes, sticks and the shout. */
private fun DrawScope.drawBumperPlay(lay: BumperLayout, c: BumperScene, blend: Float, people: Int, two: Boolean, stage: BumperStage, ink: TextMeasurer) {
    val r = c.rink; val t = c.clock; val rimPx = r.rim * lay.s
    val sh = if (c.shake > 0f) Offset(sin(t * 61f) * c.shake * lay.s * .08f, cos(t * 53f) * c.shake * lay.s * .06f) else Offset.Zero
    translate(sh.x, sh.y) {
        // The floor, shrunk to what is left of the rink: the outer plates have sunk away.
        val floor = c.floorPic
        if (floor != null) {
            if (r.rim < Bumper.RINK - .01f) { drawCircle(Color.Black.copy(alpha = .25f), Bumper.RINK * lay.s, lay.c, style = Stroke(lay.s * .12f)); clipPath(Path().apply { addOval(Rect(lay.c, rimPx + lay.s * .5f)) }) { drawImage(floor) }; drawCircle(Color(0xFF2B3140), rimPx + lay.s * .25f, lay.c, style = Stroke(lay.s * .5f)) }
            else drawImage(floor)
        }
        // The rubber rail round the rim: it bounces cars back. As the lights go out it sinks away, and with every light out it is gone.
        drawBumperRail(lay, rimPx, r.dark)
        // The bulbs: a slow chase of warm light; they go out as the rink shrinks, and flicker near a car about to drop.
        val bulbs = 44; val lit = (bulbs * (1f - r.dark)).toInt()
        for (i in 0 until bulbs) { val a = i * 2 * BumperPi / bulbs - BumperPi / 2; val p = lay.c + Offset(cos(a), sin(a)) * (rimPx + lay.s * .05f); val on = i < lit || r.dark == 0f
            val col = listOf(Color(0xFFFFE08A), Color(0xFFFF8A65), Color(0xFF8AD8FF))[i % 3]; val chase = .55f + .45f * sin(t * 5f - i * .9f)
            drawCircle(Color(0xFF1A1E28), lay.s * .16f, p)
            if (on) { drawCircle(SafeBrush.radialGradient(listOf(col.copy(alpha = .55f * chase), Color.Transparent), p, lay.s * .55f), lay.s * .55f, p); drawCircle(col.lit(.4f * chase), lay.s * .11f, p); drawCircle(Color.White.copy(alpha = .8f), lay.s * .04f, p - Offset(lay.s * .03f, lay.s * .03f)) }
            else drawCircle(Color(0xFF555A66), lay.s * .1f, p)
        }
        // Power-ups bob and glow.
        for (tok in r.tokens) { if (tok.taken) continue; val p = lay.at(tok.x, tok.y); val pop = min(1f, tok.age / .35f); val fade = if (tok.age > 12f) (14f - tok.age) / 2f else 1f
            drawBumperToken(p, lay.s * .42f * (pop + .25f * sin(pop * BumperPi)), tok.kind, t + tok.x, fade.coerceIn(0f, 1f)) }
        // Splash rings on the water and sinking cars, under the rest.
        c.motes.each { m -> if (m.kind == 4) drawCircle(m.color.copy(alpha = .6f * (1f - m.k)), m.r * lay.s, lay.at(m.x, m.y), style = Stroke(lay.s * .08f * (1f - m.k))) }
        for (car in r.cars) if (car.out) { val k = ((r.time - car.outAt) / .9f).coerceIn(0f, 1f); if (k < 1f) { val fd = max(.01f, hypot(car.fallX, car.fallY)); val p = lay.at(car.fallX + car.fallX / fd * Bumper.CAR * 1.7f * glide(k, 0f, .5f), car.fallY + car.fallY / fd * Bumper.CAR * 1.7f * glide(k, 0f, .5f))
            scale(1f - .45f * k, 1f - .45f * k, p) { drawBumperCar(p, lay.s, car, BumperColours[car.seat], t, sink = k, cheer = false) } } }
        // Cars, the lower ones last.
        val order = r.cars.filter { !it.out }.sortedBy { it.py + (it.y - it.py) * blend }
        for (car in order) { val p = lay.at(car.px + (car.x - car.px) * blend, car.py + (car.y - car.py) * blend)
            // Each driver's own car wears a ring in their colour on the floor.
            if (car.seat < people) { drawCircle(Color.White.copy(alpha = .55f), Bumper.CAR * lay.s * 1.32f, p, style = Stroke(lay.s * .07f)); drawCircle(BumperColours[car.seat].lit(.2f).copy(alpha = .8f), Bumper.CAR * lay.s * 1.32f, p, style = Stroke(lay.s * .035f)) }
            drawBumperCar(p, lay.s, car, BumperColours[car.seat], t, sink = 0f, cheer = stage == BumperStage.OVER && c.roundWinner == car.seat) }
        // Names over the drivers' cars while a round gets going.
        if (stage == BumperStage.COUNT || stage == BumperStage.PLAY && r.time < 3f) for (car in r.cars) if (car.seat < people && !car.out) {
            val p = lay.at(car.x, car.y) - Offset(0f, Bumper.CAR * lay.s * 1.9f); readableText(ink, if (two) BumperFriendNames[car.seat] else "You", p, 15f * density, Color.White) }
        // Flashes where bumpers met.
        for ((at, from, col) in c.flashes) { val k = ((t - from) / .6f).coerceIn(0f, 1f); val p = lay.at(at.x, at.y); val rr = lay.s * (.4f + 1.2f * k)
            drawCircle(SafeBrush.radialGradient(listOf(col.copy(alpha = .8f * (1f - k)), Color.Transparent), p, rr), rr, p) }
        c.motes.each { m -> val p = lay.at(m.x, m.y); when (m.kind) {
            1 -> drawLine(m.color.copy(alpha = 1f - m.k), p, p - Offset(m.vx, m.vy) * (lay.s * .05f), lay.s * .06f, StrokeCap.Round)
            2 -> drawCircle(m.color.copy(alpha = 1f - m.k), m.r * lay.s * (1f - m.k * .5f), p)
            3 -> drawCircle(m.color.copy(alpha = .9f * (1f - m.k)), m.r * lay.s, p)
            else -> {} } }
    }
    // The sticks: a soft dish in each driver's corner; a held stick shows where the finger went down and its knob.
    for (seat in 0 until people) { val st = c.sticks[seat]; val col = BumperColours[seat]
        val base = if (st.on) st.base else lay.corner(seat); val tip = if (st.on) st.tip else base
        val v = (tip - base) / BumperReach; val l = hypot(v.x, v.y); val knob = if (l > lay.padR) base + v * (lay.padR / l) else base + v
        drawCircle(Color.Black.copy(alpha = .22f), lay.padR * 1.02f, base + Offset(0f, 3 * density))
        drawCircle(SafeBrush.radialGradient(listOf(col.copy(alpha = .30f), col.copy(alpha = .55f)), base, lay.padR), lay.padR, base)
        drawCircle(Color.White.copy(alpha = if (st.on) .8f else .55f), lay.padR, base, style = Stroke(2.5f * density))
        for (k in 0 until 4) { val a = k * BumperPi / 2; val p = base + Offset(cos(a), sin(a)) * (lay.padR * .78f); drawCircle(Color.White.copy(alpha = .45f), lay.padR * .06f, p) }
        drawCircle(Color.Black.copy(alpha = .25f), lay.padR * .42f, knob + Offset(0f, 3 * density))
        drawCircle(SafeBrush.radialGradient(listOf(col.lit(.5f), col, col.lit(-.3f)), knob - Offset(lay.padR * .15f, lay.padR * .18f), lay.padR * .6f), lay.padR * .42f, knob)
        drawCircle(Color.White.copy(alpha = .5f), lay.padR * .12f, knob - Offset(lay.padR * .13f, lay.padR * .14f))
        if (!st.on && stage != BumperStage.PLAY) { val up = lay.turn(seat) == 180f; val p = base + Offset(0f, (lay.padR + 12 * density) * (if (up) 1f else -1f))
            rotate(lay.turn(seat), p) { boardWords(ink, if (two) BumperFriendNames[seat] else "Steer", p, 13f, Color.White, shadow = true) } }
    }
    drawShout(ink, c.shout, t - c.shoutAt, lay.c, min(size.width, size.height) * .15f, c.shoutColour, if (c.shout.length < 3) .62f else 1.5f)
}

/**
 * A bumper car seen from above: a black rubber skirt, a glossy shell in its colour, the pole that takes the power and a
 * round driver who looks where the car goes. [sink] 0..1 dips it into the water; [cheer] puts the driver's arms up.
 */
private fun DrawScope.drawBumperCar(at: Offset, s: Float, car: BumperCar, col: Color, t: Float, sink: Float, cheer: Boolean) {
    val r = Bumper.CAR * s; val jolt = car.jolt; val wob = if (jolt > 0f) sin(t * 40f) * jolt * .12f else 0f
    drawOval(Color.Black.copy(alpha = .3f * (1f - sink)), at + Offset(r * .15f, r * .3f) - Offset(r * 1.05f, r * .95f), Size(r * 2.1f, r * 1.9f))
    rotateRad(car.face + wob, at) {
        val body = Rect(at - Offset(r * 1.08f, r * .92f), Size(r * 2.16f, r * 1.84f))
        // A thin black rubber skirt all round.
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF50545E), Color(0xFF1C1E24)), body.top, body.bottom), body.topLeft, body.size, CornerRadius(r * .9f))
        val paint = if (car.heavy > 0f) lerp(col, Color(0xFF6E7890), .45f) else col; val glow = if (car.turbo > 0f) .25f + .15f * sin(t * 30f) else 0f
        // The shell fills the car: a long nose forward (+x), a raised back behind the driver.
        val shell = Rect(at - Offset(r * .96f, r * .8f), Size(r * 1.92f, r * 1.6f))
        drawRoundRect(SafeBrush.radialGradient(listOf(paint.lit(.5f + glow), paint, paint.lit(-.4f)), shell.center - Offset(r * .35f, r * .45f), r * 1.6f), shell.topLeft, shell.size, CornerRadius(r * .75f))
        drawRoundRect(paint.lit(-.25f), Offset(shell.left, at.y - r * .62f), Size(r * .42f, r * 1.24f), CornerRadius(r * .3f))
        drawRoundRect(paint.lit(.15f), Offset(shell.left + r * .04f, at.y - r * .56f), Size(r * .3f, r * 1.12f), CornerRadius(r * .25f))
        drawRoundRect(Color.White.copy(alpha = .4f), Offset(at.x + r * .05f, shell.top + r * .1f), Size(r * .75f, r * .16f), CornerRadius(r * .08f))
        // A chrome stripe down the nose, two headlamps and the car's own mark.
        drawLine(Color(0xFFE8ECF2), Offset(at.x + r * .45f, at.y), Offset(shell.right - r * .08f, at.y), r * .12f, StrokeCap.Round)
        for (sd in listOf(-1f, 1f)) { val lamp = Offset(shell.right - r * .2f, at.y + sd * r * .5f); drawCircle(Color(0xFF8A7A40), r * .13f, lamp); drawCircle(Color(0xFFFFF2B0), r * .1f, lamp); drawCircle(Color.White, r * .04f, lamp - Offset(r * .03f, r * .03f)) }
        // The cockpit and the driver.
        drawRoundRect(Color(0xFF2A1E22), Offset(at.x - r * .55f, at.y - r * .46f), Size(r * .95f, r * .92f), CornerRadius(r * .4f))
        val head = at + Offset(-r * .2f, 0f); val hr = r * .32f
        val skin = listOf(Color(0xFFF2C7A0), Color(0xFFC98B5E), Color(0xFF8A5A3A), Color(0xFFF0C8A8))[car.seat]
        // Arms: on the wheel, or up in joy.
        for (side in listOf(-1f, 1f)) { val sh0 = head + Offset(0f, side * hr * .8f); val hand = if (cheer) head + Offset(-r * .05f, side * r * (.95f + .1f * sin(t * 12f))) else at + Offset(r * .26f, side * r * .24f)
            drawLine(paint.lit(-.3f), sh0, hand, r * .15f, StrokeCap.Round); drawCircle(skin, r * .1f, hand) }
        if (!cheer) { drawCircle(Color(0xFF30333C), r * .26f, at + Offset(r * .32f, 0f), style = Stroke(r * .08f)); drawLine(Color(0xFF30333C), at + Offset(r * .32f, -r * .26f), at + Offset(r * .32f, r * .26f), r * .05f) }
        drawCircle(SafeBrush.radialGradient(listOf(skin.lit(.2f), skin, skin.lit(-.2f)), head - Offset(hr * .3f, hr * .3f), hr * 1.4f), hr, head)
        // Hair on the back of the head, eyes and mouth to the front.
        drawArc(listOf(Color(0xFF3A2418), Color(0xFF6A3A1E), Color(0xFF1E1410), Color(0xFFE0B040))[car.seat], 100f, 160f, true, head - Offset(hr, hr), Size(hr * 2, hr * 2))
        val big = if (jolt > .3f || sink > 0f) .34f else .24f
        for (side in listOf(-1f, 1f)) { val e = head + Offset(hr * .42f, side * hr * .38f); drawCircle(Color.White, hr * big, e); drawCircle(Color(0xFF241A16), hr * .13f, e + Offset(hr * .07f, 0f)) }
        if (jolt > .3f || sink > 0f) drawCircle(Color(0xFF7A2A20), hr * .17f, head + Offset(hr * .82f, 0f)) else drawArc(Color(0xFF7A2A20), -50f, 100f, false, head + Offset(hr * .45f, -hr * .3f), Size(hr * .55f, hr * .6f), style = Stroke(hr * .12f, cap = StrokeCap.Round))
        // The pole at the back that reaches up to the ceiling net, with a crackle at its top while driving.
        val foot = at + Offset(-r * .88f, 0f); drawCircle(Color(0xFF9AA2B2), r * .12f, foot)
    }
    // The pole leans to the upper left (towards the light), drawn unturned so every pole leans the same way.
    val back = at + Offset(cos(car.face + wob) * -r * .88f, sin(car.face + wob) * -r * .88f); val top = back + Offset(-r * .35f, -r * 1.25f) * (1f - sink)
    drawLine(Color(0xFF5A6270), back, top, r * .1f, StrokeCap.Round); drawLine(Color(0xFFCAD2E0), back - Offset(r * .03f, 0f), top - Offset(r * .03f, 0f), r * .035f, StrokeCap.Round)
    if (sink == 0f && car.speed > .5f && sin(t * 37f + car.seat * 2f) > .3f) { for (k in 0 until 4) { val a = k * BumperPi / 2 + t * 9f; drawLine(Color(0xFFBFE6FF), top, top + Offset(cos(a), sin(a)) * (r * .28f), r * .05f, StrokeCap.Round) }; drawCircle(Color.White, r * .07f, top) }
    else drawCircle(Color(0xFFCAD2E0), r * .07f, top)
    // A shield ring round a car with a spring bumper; water over a sinking one.
    if (car.spring > 0f) drawCircle(Color(0xFF39C27A).copy(alpha = .55f + .3f * sin(t * 10f)), r * 1.25f, at, style = Stroke(r * .14f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(r * .35f, r * .2f), t * r * 3f)))
    if (car.heavy > 0f) drawCircle(Color(0xFF6A7BD8).copy(alpha = .5f), r * 1.2f, at, style = Stroke(r * .2f))
    if (sink > 0f) drawCircle(Color(0xFF7FC8E8).copy(alpha = .75f * sink), r * 1.15f, at)
}

/** A floating power-up: a glowing disc with its sign drawn on it. */
private fun DrawScope.drawBumperToken(at: Offset, r: Float, kind: BumperPower, t: Float, alpha: Float) {
    if (r <= 0f) return
    val col = BumperPowerColours[kind.ordinal]; val bob = sin(t * 3f) * r * .12f; val p = at + Offset(0f, bob)
    drawCircle(SafeBrush.radialGradient(listOf(col.copy(alpha = .5f * alpha), Color.Transparent), p, r * 2f), r * 2f, p)
    drawOval(Color.Black.copy(alpha = .25f * alpha), at + Offset(-r * .9f, r * .7f), Size(r * 1.8f, r * .5f))
    drawCircle(SafeBrush.radialGradient(listOf(col.lit(.5f), col, col.lit(-.35f)), p - Offset(r * .3f, r * .35f), r * 1.4f), r, p, alpha = alpha)
    drawCircle(Color.White.copy(alpha = .8f * alpha), r, p, style = Stroke(r * .1f))
    val w = Color.White.copy(alpha = alpha)
    when (kind) {
        BumperPower.TURBO -> drawPath(Path().apply { moveTo(p.x + r * .12f, p.y - r * .62f); lineTo(p.x - r * .38f, p.y + r * .08f); lineTo(p.x - r * .02f, p.y + r * .08f); lineTo(p.x - r * .14f, p.y + r * .62f); lineTo(p.x + r * .38f, p.y - r * .1f); lineTo(p.x + r * .03f, p.y - r * .1f); close() }, w)
        BumperPower.HEAVY -> { drawArc(w, 180f, 180f, false, p - Offset(r * .25f, r * .55f), Size(r * .5f, r * .45f), style = Stroke(r * .12f)); drawPath(Path().apply { moveTo(p.x - r * .3f, p.y - r * .22f); lineTo(p.x + r * .3f, p.y - r * .22f); lineTo(p.x + r * .45f, p.y + r * .48f); lineTo(p.x - r * .45f, p.y + r * .48f); close() }, w) }
        BumperPower.SPRING -> { val path = Path(); path.moveTo(p.x - r * .35f, p.y + r * .5f); for (k in 0 until 6) { val y = p.y + r * .5f - (k + 1) * r * .17f; path.lineTo(if (k % 2 == 0) p.x + r * .35f else p.x - r * .35f, y) }
            drawPath(path, w, style = Stroke(r * .13f, cap = StrokeCap.Round, join = StrokeJoin.Round)); drawLine(w, p + Offset(-r * .4f, r * .55f), p + Offset(r * .4f, r * .55f), r * .13f, StrokeCap.Round) }
    }
}

// ==================== HOW TO PLAY AND COVER ====================

private fun DrawScope.bumperMoment(t: Float, ink: TextMeasurer, cars: Int, people: Int, setUp: (BumperScene, BumperLayout) -> Unit) {
    val lay = BumperLayout(size, cars); val c = BumperScene(cars, 4); c.clock = t; setUp(c, lay)
    drawBumperWater(lay, Look.dark); clipPath(Path().apply { addOval(Rect(lay.c, (c.rink.rim + .5f) * lay.s)) }) { drawBumperFloor(lay, Look.dark) }; drawBumperPlay(lay, c, 1f, people, true, BumperStage.PLAY, ink)
}

/** Places a car on the rink, facing [face]. */
private fun bumperPut(car: BumperCar, x: Float, y: Float, face: Float, vx: Float = 0f, vy: Float = 0f) { car.x = x; car.y = y; car.px = x; car.py = y; car.face = face; car.vx = vx; car.vy = vy }

internal val BumperGuide = listOf(
    GuidePage("Steer with your pad", "Put a finger down on your side and push the way to go. Let go to brake.", 3f) { t, ink ->
        val k = glide(t, .5f, 2.4f)
        bumperMoment(t, ink, 2, 1) { c, lay -> val car = c.rink.cars[0]; bumperPut(car, -2.6f + 3.2f * k, 2.2f - 2.6f * k, -.68f, 2f, -2f); bumperPut(c.rink.cars[1], 2.6f, -2.4f, 2.4f)
            val st = c.sticks[0]; st.on = t > .4f; st.base = lay.corner(0); st.tip = st.base + Offset(lay.padR * .75f, -lay.padR * .7f) * glide(t, .3f, .7f) }
        if (t > .3f) { val lay = BumperLayout(size, 2); drawFinger(lay.corner(0) + Offset(lay.padR * .75f, -lay.padR * .7f) * glide(t, .3f, .7f), size.height * .08f, 1f, t in .3f..2.6f) }
    },
    GuidePage("Bump them off", "The rail bounces cars back, but a hard bump near it sends a car into the water. Last car left wins.", 3.2f) { t, ink ->
        bumperMoment(t, ink, 2, 1) { c, _ -> val hit = 1.1f
            val a = c.rink.cars[0]; val b = c.rink.cars[1]
            if (t < hit) { bumperPut(a, -1.6f + 2.4f * (t / hit), .3f, 0f, 3f); bumperPut(b, 2.9f, .3f, BumperPi) }
            else { val k = t - hit; bumperPut(a, .8f + .4f * glide(k, 0f, .4f), .3f, 0f); bumperPut(b, 2.9f + 2.6f * glide(k, 0f, .55f), .3f, BumperPi + k * 2f); b.jolt = max(0f, 1f - k); a.jolt = max(0f, .5f - k)
                if (k > .55f) { b.out = true; b.outAt = hit + .55f; b.fallX = 5.5f; b.fallY = .3f; c.rink.time = t; repeat(3) { c.motes.add(5.5f, .3f, 0f, 0f, .3f, 1.5f + it * .3f, Color.White, grow = 1.5f + it * .5f, kind = 4) }; c.motes.step(k - .55f) }
                c.flashes += Triple(Offset(2.05f, .3f), hit, Color(0xFFFFF2C4)) }
        }
    },
    GuidePage("Grab a power-up", "Lightning for speed, a weight to stand firm, a spring to throw them far.", 3f) { t, ink ->
        bumperMoment(t, ink, 2, 1) { c, _ -> c.rink.tokens += BumperToken(1.2f, -.4f, BumperPower.TURBO).also { it.age = 1f; it.taken = t > 1.4f }; c.rink.tokens += BumperToken(-1.6f, -2f, BumperPower.HEAVY).also { it.age = 1f }; c.rink.tokens += BumperToken(-.8f, 2.4f, BumperPower.SPRING).also { it.age = 1f }
            val k = glide(t, .2f, 1.4f); val a = c.rink.cars[0]; bumperPut(a, -1.8f + 3f * k, 1.4f - 1.8f * k, -.54f, 2f, -1f); if (t > 1.4f) a.turbo = 2f; bumperPut(c.rink.cars[1], 2.8f, -2.6f, 2.4f)
            if (t in 1.4f..2f) c.flashes += Triple(Offset(1.2f, -.4f), 1.4f, BumperPowerColours[0]) }
    },
    GuidePage("The lights go out", "Late in a round the rink shrinks and the rail sinks. Play the computer or up to four friends.", 3f) { t, ink ->
        bumperMoment(t, ink, 4, 4) { c, _ -> val r = c.rink; r.time = Bumper.SHRINK_AT + t * 8f; r.rim = Bumper.RINK - (Bumper.RINK - 3.2f) * glide(t, .2f, 2.6f)
            bumperPut(r.cars[0], -1.2f, 1.1f, -.7f); bumperPut(r.cars[1], 1.3f, -1f, 2.3f); bumperPut(r.cars[2], 1.2f, 1.3f, -2.4f); bumperPut(r.cars[3], -1.3f, -1.1f, .8f) }
    }
)

internal fun DrawScope.drawBumperCover() {
    val h = min(size.width, size.height) * .9f; val c = center; val s = h * .46f / Bumper.RINK
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFF3FB6D9), Color(0xFF1E6A98)), c, h * .55f), h * .5f, c)
    clipPath(Path().apply { addOval(Rect(c, h * .5f)) }) {
        val rr = h * .36f
        drawCircle(Color(0xFF2B3140), rr, c + Offset(0f, h * .03f)); drawCircle(SafeBrush.radialGradient(listOf(Color(0xFF7D879E), Color(0xFF3A4258)), c - Offset(rr * .3f, rr * .3f), rr * 1.5f), rr, c)
        for (i in 0 until 28) { val a = i * 2 * BumperPi / 28; val p = c + Offset(cos(a), sin(a)) * rr; val col = listOf(Color(0xFFFFE08A), Color(0xFFFF8A65), Color(0xFF8AD8FF))[i % 3]
            drawCircle(SafeBrush.radialGradient(listOf(col.copy(alpha = .6f), Color.Transparent), p, h * .03f), h * .03f, p); drawCircle(col, h * .011f, p) }
        val a = BumperCar(0f, 0f, 0).also { it.face = -.3f; it.jolt = .6f }; val b = BumperCar(0f, 0f, 1).also { it.face = BumperPi - .5f; it.jolt = .9f }
        drawBumperCar(c + Offset(-h * .12f, h * .05f), s * 1.35f, a, BumperColours[0], .3f, 0f, false)
        drawBumperCar(c + Offset(h * .14f, -h * .06f), s * 1.35f, b, BumperColours[1], .3f, 0f, false)
        val m = c + Offset(h * .01f, -h * .005f); drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFF2C4), Color.Transparent), m, h * .1f), h * .1f, m)
        for (k in 0 until 8) { val ang = k * BumperPi / 4 + .2f; drawLine(Color(0xFFFFE27A), m + Offset(cos(ang), sin(ang)) * (h * .04f), m + Offset(cos(ang), sin(ang)) * (h * .08f), h * .012f, StrokeCap.Round) }
    }
    drawCircle(Color.White.copy(alpha = .85f), h * .5f, c, style = Stroke(h * .022f))
}
