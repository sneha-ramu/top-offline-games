package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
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
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/*
 * Fairway Golf: the hole seen from above like a course map come alive, the tee at the bottom and the flag at the top.
 * Tap the map to aim, swipe up from the round pad to swing (sideways bends the shot), and watch the ball fly with its shadow.
 */

private const val GolfPi = PI.toFloat()
private val GolfBlue = Color(0xFF2F6FE0)
private val GolfRed = Color(0xFFE0533A)
private val GolfGreen = Color(0xFF2E9E4F)
private val GolfCourses = listOf("Meadow Links", "Lakeside", "Pine Valley", "Sea Dunes")

@Composable
internal fun GolfGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val mode = boardMode(game.id, state)
    key(mode) { GolfRound(game, state, store, mode) }
}

/** What the course looks like, made once for each hole: the outlines in metres (x across, -z up). */
private class GolfArt(val h: FairwayHole) {
    val rough = Path(); val fairway = Path(); val stripes = Path(); val tee = Path()
    val tuftsLight = ArrayList<Offset>(); val tuftsDark = ArrayList<Offset>(); val forest = ArrayList<FloatArray>()
    val cupX = h.cup.first; val cupZ = h.cup.second
    /** The way up the screen: the tee to the green. */
    val angle = atan2(h.green.first, h.green.second)
    init {
        band(rough, -20f, h.length + 52f) { h.half + Golf.ROUGH }
        band(fairway, h.fairwayFrom - 2f, h.length + 4f) { s -> h.fairwayHalf(s).coerceAtLeast(.5f) }
        var s = h.fairwayFrom; var on = true
        while (s < h.length) { if (on) band(stripes, s, min(s + 11f, h.length + 4f), step = 2f) { q -> h.fairwayHalf(q).coerceAtLeast(.5f) }; on = !on; s += 11f }
        val (tx, tz) = 0f to 0f; tee.addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(tx - 4f, -tz - 5f, tx + 4f, -tz + 5f), CornerRadius(1.6f)))
        val r = Random(h.seed + 5)
        var q = -18f
        while (q < h.length + 50f) {
            val (x, z) = h.spineAt(q); val (dx, dz) = dir(q)
            for (side in listOf(-1f, 1f)) {
                val out = h.half + Golf.ROUGH + 4f + r.nextFloat() * 14f
                forest += floatArrayOf(x + dz * side * out, z - dx * side * out, 5f + r.nextFloat() * 4f, r.nextFloat())
            }
            repeat(9) { val side = r.nextFloat() * 2f - 1f; val w = side * (h.half + Golf.ROUGH); val p = Offset(x + dz * w + (r.nextFloat() - .5f) * 6f, -(z - dx * w + (r.nextFloat() - .5f) * 6f)); if (it % 2 == 0) tuftsLight += p else tuftsDark += p }
            q += 7f
        }
        // Beyond the far end, round the back of the green.
        val (ex, ez) = h.spineAt(h.length + 58f); for (i in -4..4) forest += floatArrayOf(ex + i * 9f + (r.nextFloat() - .5f) * 4f, ez + (r.nextFloat() - .5f) * 6f, 6f + r.nextFloat() * 3f, r.nextFloat())
    }
    fun dir(s: Float): Pair<Float, Float> { val (ax, az) = h.spineAt(s - 9f); val (bx, bz) = h.spineAt(s + 9f); val l = hypot(bx - ax, bz - az).coerceAtLeast(.01f); return (bx - ax) / l to (bz - az) / l }
    private fun band(path: Path, from: Float, to: Float, step: Float = 3f, width: (Float) -> Float) {
        val left = ArrayList<Offset>(); val right = ArrayList<Offset>(); var s = from
        while (true) { val q = min(s, to); val (x, z) = h.spineAt(q); val (dx, dz) = dir(q); val w = width(q); left += Offset(x - dz * w, -(z + dx * w)); right += Offset(x + dz * w, -(z - dx * w)); if (q >= to) break; s += step }
        path.moveTo(left[0].x, left[0].y); for (p in left) path.lineTo(p.x, p.y)
        // Round the far end and the near end with a few points.
        val (ex, ez) = h.spineAt(to); val (edx, edz) = dir(to); val we = width(to)
        for (i in 1..5) { val a = GolfPi * i / 6f; val c = cos(a); val sn = sin(a); val ox = -edz * c + edx * sn; val oz = edx * c + edz * sn; path.lineTo(ex + ox * we, -(ez + oz * we)) }
        for (p in right.asReversed()) path.lineTo(p.x, p.y)
        val (sx, sz) = h.spineAt(from); val (sdx, sdz) = dir(from); val ws = width(from)
        for (i in 1..5) { val a = GolfPi * i / 6f; val c = cos(a); val sn = sin(a); val ox = sdz * c - sdx * sn; val oz = -sdx * c - sdz * sn; path.lineTo(sx + ox * ws, -(sz + oz * ws)) }
        path.close()
    }
}

/** Where the picture looks: the middle in metres, the turn of the map and pixels per metre. */
private class GolfView(var cx: Float = 0f, var cz: Float = 0f, var a: Float = 0f, var k: Float = 3f, var w: Float = 1f, var h: Float = 1f, var ox: Float = 0f, var oy: Float = 0f) {
    private val ca get() = cos(a); private val sa get() = sin(a)
    fun at(x: Float, z: Float): Offset { val dx = x - cx; val dz = z - cz; return Offset(ox + w / 2 + (dx * ca - dz * sa) * k, oy + h / 2 - (dx * sa + dz * ca) * k) }
    fun world(p: Offset): Pair<Float, Float> { val across = (p.x - ox - w / 2) / k; val up = (oy + h / 2 - p.y) / k; return cx + across * ca + up * sa to cz - across * sa + up * ca }
    /** A direction on the ground as an angle on the screen (0 up, clockwise). */
    fun screenAngle(worldAngle: Float) = worldAngle - a
}

private class FairwayScene {
    var clock = 0f; var started = 0f
    var shot: GolfShot? = null; var shotT = 0f; var shotWho = 0; var shotClub = 0; var shotFrom = V3(0f, 0f, 0f); var landed = false; var fast = false
    var swingAt = -9f; var swingWho = 0; var swingAim = 0f
    // The camera, eased.
    var cx = 0f; var cz = 0f; var view = 200f; var vx = 0f; var vz = 0f; var vv = 0f; var placed = false
    val pull = ArrayList<Pair<Long, Offset>>(); var pullFrom: Offset? = null; var pullNow: Offset? = null
    val aims = ArrayList<Pair<Long, Float>>()
    var shout = ""; var shoutAt = -9f; var shoutColour = Color.White; var call = ""
    val motes = Motes(220)
    val ripples = ArrayList<FloatArray>()
    val trail = ArrayList<V3>()
    var charge = -1f
    val v = GolfView(w = 400f, h = 700f)
    fun say(text: String, colour: Color, line: String = "") { shout = text; shoutColour = colour; call = line; shoutAt = clock }
}

@Composable
private fun GolfRound(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val endless = mode == BoardMode.ENDLESS; val two = mode == BoardMode.FRIENDS; val slot = mode.slot(game.id)
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<FairwayState>(store, slot, session) { it.two == two && it.endless == (endless && !two) && (two || endless || it.level == level) }
    var now by remember(session) { mutableStateOf(saved ?: Golf.new(level, Random.nextInt(1, 1_000_000), endless && !two, two)) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(); val sparks = remember(session) { Sparks() }
    val hole = remember(now.seed, now.hole, now.level, now.endless, now.two) { Golf.hole(now) }
    val art = remember(hole) { GolfArt(hole) }
    val scene = remember(session) { FairwayScene() }
    val clock = remember(session) { SportClock(1f / 60f) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    var busy by remember(session) { mutableStateOf(false) }
    val latest by rememberUpdatedState(now)
    fun name(who: Int) = if (two) (if (who == 0) "Blue" else "Red") else "You"
    val par = hole.par; val target = Golf.target(now.level, par)
    val course = GolfCourses[(now.level - 1).mod(GolfCourses.size)]
    val largeText = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.15f
    val goalLine = when {
        two -> "Hole ${now.hole} · Par $par · ${hole.cupDistance.roundToInt()} m"
        endless -> "Endless · Hole ${now.hole} · Par $par"
        largeText -> "Par $par · ${hole.cupDistance.roundToInt()} m"
        else -> "Level ${now.level} · $course · Par $par · ${hole.cupDistance.roundToInt()} m"
    }
    val intro = when {
        two -> "Hole ${now.hole} · Fewest strokes wins the hole"
        endless -> "Hole ${now.hole} · Par $par · Play on and on"
        else -> "Level ${now.level} · Hole out in $target strokes or fewer"
    }
    fun sound(file: String, gain: Float = 1f) = store.playClip(file, 0, gain)
    val canPlay = !busy && !finished && cheer == null && !now.done

    fun reach(s: FairwayState): Float = if (s.club == Golf.PUTTER) 24f else Golf.carryOf(s.club, s.lie(s.turn), 1f)

    fun holeOver(s: FairwayState) {
        val strokes = s.strokes[0]
        if (two || endless) {
            scope.launch {
                delay(1500)
                cheer = if (two) { val a = s.strokes[0]; val b = s.strokes[1]; if (a == b) "Hole halved · $a each" else "${name(if (a < b) 0 else 1)} wins the hole · ${min(a, b)} to ${max(a, b)}" }
                else "Hole ${s.hole}: ${Golf.scoreName(strokes, par)}"
                if (two || strokes <= par) { store.playEffect(FoleyEffect.SUGAR_WIN); for (i in 0..5) sparks.burst(Offset(140f + i * 120f, 420f), listOf(GolfGreen, Color.White, Color(0xFFFFD45E))[i % 3], 70f, 12) }
                delay(2100); cheer = null
                val n = Golf.nextHole(latest, Random.nextInt(1, 1_000_000))
                if (endless) store.updateVaultBestScore(game, n.parsOrBetter)
                now = n; scene.placed = false; scene.started = scene.clock; scene.trail.clear(); busy = false
            }
        } else {
            finished = true
            scope.launch {
                delay(1700)
                if (strokes <= target) store.recordVaultWin(game, 100 + (target - strokes) * 40 + level * 10, Golf.scoreName(strokes, par), Golf.stars(strokes, par))
                else store.recordVaultLoss(game, "$strokes strokes", "Hole out in $target or fewer: pick the club that reaches, and mind the wind")
            }
        }
    }

    fun outOfStrokes() {
        finished = true
        scope.launch {
            delay(1700)
            store.recordVaultLoss(game, "Out of strokes", "Hole out in $target or fewer. Pick a club that reaches and mind the wind.")
        }
    }

    fun shotDone() {
        val sh = scene.shot ?: return; val s = latest; val who = scene.shotWho
        scene.shot = null; scene.fast = false
        val strokes = s.strokes[who]
        when {
            sh.holed -> { val word = Golf.scoreName(strokes, par); scene.say(word, if (strokes <= par) Color(0xFFFFD45E) else Color.White, if (two) "${name(who)} holes out in $strokes" else "In the hole in $strokes")
                sound("golf_cup.wav"); sound(if (strokes < par) "crowd_cheer.wav" else "crowd_clap.wav", .8f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                repeat(18) { val a = Random.nextFloat() * 6.28f; scene.motes.add(hole.cup.first, hole.cup.second, cos(a) * 3f, sin(a) * 3f, .25f, .9f, listOf(Color(0xFFFFD45E), Color.White, GolfGreen)[it % 3], kind = 1) } }
            s.holed[who] && strokes >= Golf.MAX -> scene.say("Picked up", Color.White, "Ten strokes is the most on one hole")
            sh.lie == GolfLie.WATER -> { scene.say("Splash!", Color(0xFF8FD3FF), "One stroke added · Drop by the water"); sound("crowd_ooh.wav", .7f) }
            sh.lie == GolfLie.OUT -> { scene.say("Out of bounds", Color(0xFFFF9A8A), "One stroke added · Play again from the same place"); sound("crowd_ooh.wav", .7f) }
            sh.lie == GolfLie.BUNKER -> scene.say("In the sand", Color(0xFFFFE3A0), "The sand wedge gets out best")
            sh.lie == GolfLie.GREEN && scene.shotClub != Golf.PUTTER -> { scene.say("On the green!", Color(0xFFB8F5A0), "${hypot(hole.cup.first - sh.end.x, hole.cup.second - sh.end.z).roundToInt()} m to the hole"); sound("crowd_clap.wav", .5f) }
            sh.hitTree -> scene.say("Off the trees", Color.White)
            scene.shotClub != Golf.PUTTER -> scene.say(if (sh.lie == GolfLie.FAIRWAY) "Fairway" else sh.lie.title, if (sh.lie == GolfLie.FAIRWAY) Color(0xFFB8F5A0) else Color(0xFFE6F0C0), "${hypot(sh.end.x - scene.shotFrom.x, sh.end.z - scene.shotFrom.z).roundToInt()} m")
            else -> {}
        }
        if (s.done) holeOver(s)
        else if (!two && !endless && s.strokes[0] >= target) {
            outOfStrokes()
        } else busy = false
    }

    fun shoot(power: Float, curve: Float) {
        if (!canPlay || power < .04f) return
        val s = latest; val who = s.turn; val (bx, bz) = s.ball(who)
        val (n, sh) = Golf.shoot(s, hole, power, if (s.club == Golf.PUTTER) 0f else curve, Random(Random.nextInt()))
        scene.shot = sh; scene.shotT = -.42f; scene.shotWho = who; scene.shotClub = s.club; scene.shotFrom = V3(bx, 0f, bz); scene.landed = false
        scene.swingAt = scene.clock; scene.swingWho = who; scene.swingAim = s.aim; scene.trail.clear(); busy = true
        now = n
    }

    fun setAim(a: Float) { if (canPlay) now = latest.copy(aim = a) }
    fun club(step: Int) { if (!canPlay) return; val s = latest; val c = (s.club + step).coerceIn(0, Golf.PUTTER); if (c != s.club) { store.playTap(); now = s.copy(club = c) } }

    SportLoop(clock, true) { dt ->
        val c = scene; c.clock += dt; c.motes.step(dt)
        c.ripples.forEach { it[2] += dt }; c.ripples.removeAll { it[2] > 1.6f }
        if (c.charge >= 0f) c.charge = (c.charge + dt / 1.3f).coerceAtMost(1.05f)
        val sh = c.shot
        if (sh != null) {
            val windingUp = c.shotT < 0f
            c.shotT += dt * (if (c.fast) 3f else 1f)
            if (windingUp && c.shotT >= 0f) {
                sound(if (c.shotClub == Golf.PUTTER) "golf_putt.wav" else if (c.shotClub <= 1) "golf_drive.wav" else "golf_iron.wav")
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            val i = (c.shotT / Golf.FRAME).toInt()
            if (i >= 0 && i < sh.path.size) {
                val p = sh.path[i]
                if (c.trail.lastOrNull() != p) { c.trail += p; if (c.trail.size > 26) c.trail.removeAt(0) }
                if (!c.landed && i > 2 && p.y <= .02f && c.shotClub != Golf.PUTTER) {
                    c.landed = true
                    val lie = hole.lie(p.x, p.z)
                    when (lie) {
                        GolfLie.WATER -> { sound("golf_splash.wav"); c.ripples += floatArrayOf(p.x, p.z, 0f); repeat(14) { val a = c.motes.rng.nextFloat() * 6.28f; c.motes.add(p.x, p.z, cos(a) * 4f, sin(a) * 4f, .35f, .7f, Color(0xFFD8F2FF), kind = 1) } }
                        GolfLie.BUNKER -> { sound("beach_sand.wav", .8f); repeat(16) { val a = c.motes.rng.nextFloat() * 6.28f; c.motes.add(p.x, p.z, cos(a) * 3f, sin(a) * 3f, .3f, .8f, Color(0xFFF1DFA8), kind = 1) } }
                        else -> { sound("golf_land.wav", .9f); repeat(8) { val a = c.motes.rng.nextFloat() * 6.28f; c.motes.add(p.x, p.z, cos(a) * 1.6f, sin(a) * 1.6f, .3f, .6f, Color(0xFF9BD46A), kind = 1) } }
                    }
                }
            }
            if (i >= sh.path.size + 24) shotDone()
        }
        // The camera: while a ball flies, after it; otherwise over the ball and where it is aimed.
        val s = latest; val a = art.angle
        var goalX: Float; var goalZ: Float; var goalV: Float
        if (sh != null && c.shotT > 0f) {
            val i = (c.shotT / Golf.FRAME).toInt().coerceIn(0, sh.path.size - 1); val p = sh.path[i]
            val far = hypot(p.x - c.shotFrom.x, p.z - c.shotFrom.z)
            // Keep both the ball and where it will come down in view: no sudden zoom at the strike.
            val e = sh.path.last(); val left = hypot(e.x - p.x, e.z - p.z)
            goalX = (p.x + e.x) / 2f; goalZ = (p.z + e.z) / 2f
            goalV = if (c.shotClub == Golf.PUTTER) max(c.view, 16f) else (left * 1.5f + 60f).coerceIn(70f, max(c.view, 90f)) + 0f * far
        } else if (sh != null) { goalX = c.cx; goalZ = c.cz; goalV = c.view }
        else {
            val who = s.turn; val (bx, bz) = s.ball(who)
            val r = if (s.club == Golf.PUTTER) max(hypot(hole.cup.first - bx, hole.cup.second - bz) * 1.25f, 6f) else reach(s)
            val rel = s.aim - a; val up = abs(cos(rel)) * r; val across = abs(sin(rel)) * r
            val ratio = (c.v.w / c.v.h).coerceIn(.3f, 3f)
            val margin = if (s.club == Golf.PUTTER) 5f else 22f
            goalV = max(up * 1.3f + margin * 2f, (across * 1.3f + margin * 2f) / ratio).coerceIn(14f, 520f)
            goalX = bx + sin(s.aim) * r * .48f; goalZ = bz + cos(s.aim) * r * .48f
            // Keep the ball clear of the bottom edge: the view shifts back a little.
            goalX -= sin(a) * goalV * .04f; goalZ -= cos(a) * goalV * .04f
        }
        if (!c.placed) { c.cx = goalX; c.cz = goalZ; c.view = goalV; c.vx = 0f; c.vz = 0f; c.vv = 0f; c.placed = true }
        val q = if (sh != null) 4.5f else 3.2f
        c.vx += ((goalX - c.cx) * q * q - c.vx * 2 * q) * dt; c.cx += c.vx * dt
        c.vz += ((goalZ - c.cz) * q * q - c.vz * 2 * q) * dt; c.cz += c.vz * dt
        c.vv += ((goalV - c.view) * q * q - c.vv * 2 * q) * dt; c.view = (c.view + c.vv * dt).coerceAtLeast(10f)
    }
    LaunchedEffect(session) {
        scene.started = scene.clock
        // The saved ball position already includes any stroke in flight when play stopped.
        if (saved != null) {
            if (saved.done) {
                busy = true
                holeOver(saved)
            } else if (!two && !endless && saved.strokes[0] >= target) outOfStrokes()
        }
    }

    SportTable(
        top = { m, _ ->
            val s = now
            if (two) DuoCard(m, goalLine,
                Side(name(0), "${s.strokes[0]}", s.turn == 0 && !s.done, GolfBlue) { GolfLine(if (s.holed[0]) "Holed" else s.lie(0).title, s.wins[0]) },
                Side(name(1), "${s.strokes[1]}", s.turn == 1 && !s.done, GolfRed) { GolfLine(if (s.holed[1]) "Holed" else s.lie(1).title, s.wins[1]) })
            else DuoCard(m, goalLine,
                Side("Strokes", "${s.strokes[0]}", true, GolfGreen) { GolfLine(if (s.holed[0]) "Holed" else s.lie(0).title, -1) },
                Side(if (endless) "Round" else "Pass", if (endless) golfToPar(s.toPar) else "≤ $target", false, Color(0xFFE9A91E)) { GolfLine(if (endless) "${s.holesPlayed} holes" else "Par $par", -1) })
        },
        tools = { m, wide ->
            if (state.dailyModeActive) Spacer(m.height(1.dp))
            else ToolGrid(m, wide, { EndlessTool(it, store, game.id, endless, !finished && !busy) }, { FriendsTool(it, store, game.id, mode, ready = !finished && !busy) })
        }, slim = .52f, broad = 1.7f
    ) { _ ->
        Box(Modifier.fillMaxSize().sportFrame()) {
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Fairway Golf. Hole ${now.hole}, par $par. ${hypot(hole.cup.first - now.ball(now.turn).first, hole.cup.second - now.ball(now.turn).second).roundToInt()} metres to the hole. Tap the map to aim, swipe up from the round pad to swing" }
                .arcadeKeys { key, down ->
                    val keys = setOf(Key.Spacebar, Key.DirectionUp, Key.DirectionLeft, Key.DirectionRight, Key.DirectionDown)
                    if (key !in keys) return@arcadeKeys false
                    if (key == Key.Spacebar) { if (down) { if (scene.shot != null) scene.fast = true else if (canPlay && scene.charge < 0f) scene.charge = 0f } else if (scene.charge >= 0f) { val p = scene.charge; scene.charge = -1f; shoot(p, 0f) }; return@arcadeKeys true }
                    if (!down) return@arcadeKeys true
                    when (key) {
                        Key.DirectionLeft -> setAim(latest.aim - if (latest.club == Golf.PUTTER) .01f else .02f)
                        Key.DirectionRight -> setAim(latest.aim + if (latest.club == Golf.PUTTER) .01f else .02f)
                        Key.DirectionUp -> club(-1); Key.DirectionDown -> club(1)
                        else -> {}
                    }
                    true
                }
                .pointerInput(session, hole) {
                    awaitPointerEventScope {
                        var kind = 0
                        var owner: androidx.compose.ui.input.pointer.PointerId? = null
                        while (true) {
                            val e = awaitPointerEvent()
                            val ch = e.changes.firstOrNull { it.id == owner }
                                ?: e.changes.firstOrNull { owner == null && it.pressed && !it.previousPressed }
                                ?: continue
                            owner = if (ch.pressed) ch.id else null
                            val v = scene.v
                            if (ch.pressed && !ch.previousPressed) {
                                if (scene.shot != null) { scene.fast = true; kind = 0 }
                                else if (!canPlayNow(scene, latest, finished, cheer)) kind = 0
                                else {
                                    val pad = golfPad(size.width.toFloat(), size.height.toFloat(), density)
                                    val (bx, bz) = latest.ball(latest.turn); val ballAt = v.at(bx, bz)
                                    kind = if ((ch.position - pad.first).getDistance() < pad.second * 1.5f || (ch.position - ballAt).getDistance() < 34f * density) 2 else 1
                                    if (kind == 2) { scene.pullFrom = ch.position; scene.pullNow = ch.position; scene.pull.clear(); scene.pull += ch.uptimeMillis to ch.position }
                                    else { scene.aims.clear() }
                                }
                            }
                            if (kind == 1 && ch.pressed) {
                                val (bx, bz) = latest.ball(latest.turn); val (wx, wz) = v.world(ch.position)
                                if (hypot(wx - bx, wz - bz) > 1.2f) { val a = atan2(wx - bx, wz - bz); scene.aims += ch.uptimeMillis to a; if (scene.aims.size > 40) scene.aims.removeAt(0); setAim(a) }
                            }
                            if (kind == 2 && ch.pressed) { scene.pullNow = ch.position; scene.pull += ch.uptimeMillis to ch.position; if (scene.pull.size > 40) scene.pull.removeAt(1) }
                            if (!ch.pressed && ch.previousPressed) {
                                if (kind == 1) { scene.aims.lastOrNull()?.let { setAim(it.second) } }
                                if (kind == 2) {
                                    val from = scene.pullFrom ?: ch.position
                                    val keep = ch.position
                                    val (power, curve) = golfPull(keep - from, size.width.toFloat(), size.height.toFloat())
                                    scene.pullFrom = null; scene.pullNow = null
                                    shoot(power, curve)
                                }
                                kind = 0
                            }
                            ch.consume()
                        }
                    }
                }) {
                clock.frame
                drawGolf(scene, art, latest, two, ink)
                val ct = scene.clock - scene.shoutAt
                drawShout(ink, scene.shout, ct, Offset(size.width / 2, size.height * .30f), min(size.width * .12f, size.height * .08f), scene.shoutColour, 1.9f)
                if (ct in .25f..2.2f && scene.call.isNotEmpty()) readableText(ink, scene.call, Offset(size.width / 2, size.height * .30f + min(size.width * .10f, size.height * .07f)), min(size.width * .05f, 19.dp.toPx()), Color.White, alpha = glide(ct, .25f, .45f) * (1f - glide(ct, 1.9f, 2.2f)))
                if (scene.shot == null && scene.pullFrom == null && latest.strokes.sum() == 0) {
                    sport5Intro(ink, if (latest.level == 1) "Tap to aim · Swipe up to swing" else intro, scene.clock - scene.started, .22f)
                }
            }
            GolfClubs(Modifier.align(Alignment.BottomStart).padding(10.dp), now, canPlay, { club(-1) }, { club(1) })
            SparkLayer(sparks, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            if (two && canPlay && scene.shot == null && cheer == null) NotePill("${name(now.turn)} to play", Alignment.TopCenter, 54.dp)
        }
    }
}

private fun canPlayNow(c: FairwayScene, s: FairwayState, finished: Boolean, cheer: String?) = c.shot == null && !finished && cheer == null && !s.done

private fun golfToPar(n: Int) = if (n == 0) "E" else if (n > 0) "+$n" else "$n"

/** The swing pad: where it is and how big, in pixels. */
private fun golfPad(w: Float, h: Float, density: Float): Pair<Offset, Float> { val r = min(min(w, h) * .11f, 46f * density); return Offset(w - r - 16f * density, h - r - 18f * density) to r }

/** Power and bend from how far the pad was pulled: vertical is straight, sideways bends. */
internal fun golfPull(d: Offset, w: Float, h: Float): Pair<Float, Float> {
    val full = min(w, h) * .38f
    val power = (abs(d.y) / full).coerceIn(0f, 1.05f)
    val curve = (d.x / (full * .7f)).coerceIn(-1f, 1f).let { if (abs(it) < .08f) 0f else it }
    return power to curve
}

@Composable
private fun GolfLine(text: String, wins: Int) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(text, Modifier.clip(CircleShape).background(Look.Ink.copy(alpha = .1f)).padding(horizontal = 9.dp, vertical = 1.dp), fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Black, maxLines = 1)
    if (wins > 0) Text("$wins won", fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, color = Look.InkSoft, maxLines = 1)
}

/** The club in hand, with arrows either side. */
@Composable
private fun GolfClubs(modifier: Modifier, s: FairwayState, ready: Boolean, less: () -> Unit, more: () -> Unit) {
    val club = Golf.Clubs[s.club]; val far = if (s.club == Golf.PUTTER) "putt" else "${Golf.carryOf(s.club, s.lie(s.turn), 1f).roundToInt()} m"
    Row(modifier.shadow(8.dp, RoundedCornerShape(20.dp)).clip(RoundedCornerShape(20.dp)).background(Look.Cream).padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.ChevronLeft, "Longer club", Modifier.size(40.dp).clip(CircleShape).clickable(enabled = ready && s.club > 0) { less() }.padding(6.dp), tint = if (ready && s.club > 0) Look.Accent else Look.InkSoft.copy(alpha = .4f))
        Column(Modifier.widthIn(min = 78.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(club.name, color = Look.Ink, fontSize = 15.sp, lineHeight = 17.sp, fontWeight = FontWeight.Black, maxLines = 1)
            Text(far, color = Look.InkSoft, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        Icon(Icons.Rounded.ChevronRight, "Shorter club", Modifier.size(40.dp).clip(CircleShape).clickable(enabled = ready && s.club < Golf.PUTTER) { more() }.padding(6.dp), tint = if (ready && s.club < Golf.PUTTER) Look.Accent else Look.InkSoft.copy(alpha = .4f))
    }
}

// ==================== DRAWING ====================

private fun DrawScope.drawGolf(c: FairwayScene, art: GolfArt, s: FairwayState, two: Boolean, ink: TextMeasurer) {
    val h = art.h; val night = Look.dark
    val v = c.v; v.w = size.width; v.h = size.height; v.ox = 0f; v.oy = 0f; v.a = art.angle; v.cx = c.cx; v.cz = c.cz; v.k = size.height / c.view
    drawCourse(art, v, c.clock, night, detail = true)
    // The cup and its flag, then motes and ripples on the ground.
    val cup = v.at(h.cup.first, h.cup.second)
    withTransform({ translate(v.w / 2, v.h / 2); rotate(-art.angle * 180f / GolfPi, Offset.Zero); scale(v.k, v.k, Offset.Zero); translate(-v.cx, v.cz) }) {
        for (r in c.ripples) { val k = r[2] / 1.6f; drawCircle(Color.White.copy(alpha = (1f - k) * .7f), .4f + k * 4f, Offset(r[0], -r[1]), style = Stroke(.25f)) }
        c.motes.each { m -> drawCircle(m.color.copy(alpha = (1f - m.k) * .9f), m.r * (1f - m.k * .4f), Offset(m.x, -m.y)) }
    }
    drawCircle(Color(0xFF1B2A14), max(Golf.CUP * 1.6f * v.k, 3.2f * density), cup)
    drawCircle(Color.White.copy(alpha = .7f), max(Golf.CUP * 1.6f * v.k, 3.2f * density), cup, style = Stroke(1.2f * density))
    val (wx, wz) = h.wind; val wind = hypot(wx, wz)
    run {
        val pole = max(2.3f * v.k * .55f, 26f * density).coerceAtMost(70f * density); val top = cup - Offset(0f, pole)
        drawLine(Color.Black.copy(alpha = .25f), cup, cup + Offset(pole * .55f, pole * .18f), 2.4f * density, StrokeCap.Round)
        drawLine(Color(0xFFF4F1E8), cup, top, 2.2f * density, StrokeCap.Round)
        val sa = v.screenAngle(atan2(wx, wz)); val fx = sin(sa); val fy = -cos(sa); val len = pole * .5f * (.55f + .45f * (wind / 6f).coerceIn(0f, 1f))
        val wave = sin(c.clock * (4f + wind)) * .18f
        val flag = Path().apply { moveTo(top.x, top.y); quadraticTo(top.x + fx * len * .5f - fy * len * wave, top.y + fy * len * .5f + fx * len * wave + pole * .06f, top.x + fx * len, top.y + fy * len + pole * .12f); lineTo(top.x, top.y + pole * .3f); close() }
        drawPath(flag, Brush.linearGradient(listOf(Color(0xFFFF5A4A), Color(0xFFC92B2B)), top, top + Offset(fx * len, fy * len + pole * .2f)))
        drawCircle(Color(0xFFFFD45E), 2.6f * density, top)
    }
    // Balls and the golfer.
    val sh = c.shot
    for (who in (if (two) listOf(1, 0) else listOf(0))) {
        val moving = sh != null && c.shotWho == who
        if (!moving && s.holed[who]) continue
        val p: V3 = if (moving) {
            val f = (c.shotT / Golf.FRAME); val i = f.toInt()
            when { c.shotT <= 0f -> c.shotFrom; i >= sh!!.path.size - 1 -> sh.path.last(); else -> sh.path[i].to(sh.path[i + 1], f - i) }
        } else { val (bx, bz) = s.ball(who); V3(bx, 0f, bz) }
        if (p.y < -.03f) continue
        val g = v.at(p.x, p.z); val lift = p.y * v.k * .55f + p.y * .9f * density
        val br = (2.8f * density + p.y * .1f * density).coerceAtMost(7f * density) * (1f + min(v.k / 30f, .8f))
        if (moving && c.trail.size > 1) for (i in 1 until c.trail.size) { val a0 = c.trail[i - 1]; val a1 = c.trail[i]; drawLine(Color.White.copy(alpha = .45f * i / c.trail.size), v.at(a0.x, a0.z) - Offset(0f, a0.y * v.k * .55f + a0.y * .9f * density), v.at(a1.x, a1.z) - Offset(0f, a1.y * v.k * .55f + a1.y * .9f * density), br * .8f * i / c.trail.size, StrokeCap.Round) }
        drawOval(Color.Black.copy(alpha = .28f / (1f + p.y * .05f)), Offset(g.x - br * 1.1f + lift * .12f, g.y - br * .5f), Size(br * 2.2f, br * 1.2f))
        val b = g - Offset(0f, lift)
        if (two) drawCircle(if (who == 0) GolfBlue else GolfRed, br * 1.55f, b, alpha = .9f)
        drawCircle(SafeBrush.radialGradient(listOf(Color.White, Color(0xFFE4E7EA), Color(0xFFB9BEC4)), b - Offset(br * .35f, br * .35f), br * 1.4f), br, b)
    }
    // The golfer stands beside the ball of whoever plays, until the next player walks up.
    val golfer = if (sh != null || c.clock - c.swingAt < 1.2f) c.swingWho else s.turn
    if (!s.done || sh != null) {
        val (bx, bz) = if (sh != null || c.clock - c.swingAt < 1.2f) c.shotFrom.x to c.shotFrom.z else s.ball(golfer)
        val aim = if (sh != null || c.clock - c.swingAt < 1.2f) c.swingAim else s.aim
        drawGolfer(v.at(bx, bz), v.screenAngle(aim), c.clock - c.swingAt, if (two && golfer == 1) GolfRed else GolfBlue, density, s.club == Golf.PUTTER && sh == null || c.shotClub == Golf.PUTTER && sh != null)
    }
    // Aim: a dotted line to the full length of the club, and a ring where it reaches.
    if (sh == null && !s.done && c.clock - c.swingAt > 1.0f) {
        val who = s.turn; val (bx, bz) = s.ball(who)
        val putter = s.club == Golf.PUTTER
        val full = if (putter) 24f else Golf.carryOf(s.club, s.lie(who), 1f)
        val pull = c.pullFrom?.let { f -> c.pullNow?.let { n -> golfPull(n - f, size.width, size.height) } } ?: (if (c.charge >= 0f) c.charge to 0f else null)
        val showLen = if (putter) min(full, hypot(h.cup.first - bx, h.cup.second - bz) * 1.15f + 2f) else full
        val dx = sin(s.aim); val dz = cos(s.aim); val px = dz; val pz = -dx
        val bend = if (putter) 0f else (pull?.second ?: 0f) * full * .16f
        val n = 28; var last = v.at(bx, bz)
        for (i in 1..n) {
            val t = i / n.toFloat(); val x = bx + dx * showLen * t + px * bend * t * t * (showLen / full); val z = bz + dz * showLen * t + pz * bend * t * t * (showLen / full); val q = v.at(x, z)
            if (i % 2 == 0) drawLine(Color.White.copy(alpha = .85f), last, q, 2.6f * density, StrokeCap.Round)
            last = q
        }
        if (!putter) {
            val ring = v.at(bx + dx * full + px * bend, bz + dz * full + pz * bend); val rr = max(full * .05f * v.k, 10f * density)
            drawCircle(Color.White.copy(alpha = .22f), rr, ring); drawCircle(Color.White, rr, ring, style = Stroke(2.2f * density))
            readableText(ink, "${full.roundToInt()} m", ring - Offset(0f, rr + 12f * density), 14f * density, Color.White)
        }
        if (pull != null) {
            val reachNow = full * pull.first; val m = v.at(bx + dx * reachNow + px * bend * pull.first * pull.first, bz + dz * reachNow + pz * bend * pull.first * pull.first)
            val length = if (putter) "${(reachNow * 10f).roundToInt() / 10f} m" else "Carry ${reachNow.roundToInt()} m"
            readableText(ink, length, Offset(m.x.coerceIn(size.width * .2f, size.width * .8f), (m.y + 24f * density).coerceIn(size.height * .12f, size.height * .76f)), min(size.width * .04f, 15.dp.toPx()), Color.White)
            drawCircle(Color(0xFFFFD45E), 7f * density, m); drawCircle(Color.White, 7f * density, m, style = Stroke(2f * density))
        }
        // How far to the hole, by the ball.
        val toCup = hypot(h.cup.first - bx, h.cup.second - bz)
        readableText(ink, "${if (toCup < 10f) ((toCup * 10).roundToInt() / 10f).toString() else toCup.roundToInt().toString()} m to the hole", v.at(bx, bz) + Offset(0f, 30f * density), 13f * density, Color.White)
    }
    drawGolfHud(c, art, s, ink, v)
}

/** The ground of the whole hole, drawn in metres under the map's turn and zoom. */
private fun DrawScope.drawCourse(art: GolfArt, v: GolfView, time: Float, night: Boolean, detail: Boolean) {
    val h = art.h
    drawRect(Color(0xFF2B5524), Offset(v.ox, v.oy), Size(v.w, v.h))
    withTransform({ translate(v.ox + v.w / 2, v.oy + v.h / 2); rotate(-art.angle * 180f / GolfPi, Offset.Zero); scale(v.k, v.k, Offset.Zero); translate(-v.cx, v.cz) }) {
        // Out of bounds is a dark wood; inside it the rough, then the mown fairway with stripes.
        drawPath(art.rough, Color(0xFF5E9C3E))
        if (detail) { drawPoints(art.tuftsDark, PointMode.Points, Color(0xFF4C8732), 1.6f, StrokeCap.Round); drawPoints(art.tuftsLight, PointMode.Points, Color(0xFF74B04D), 1.3f, StrokeCap.Round) }
        drawPath(art.rough, Color(0xFF3E7A2C), style = Stroke(2.4f))
        drawPath(art.fairway, Color(0xFF4F8F35), style = Stroke(2.2f))
        drawPath(art.fairway, Color(0xFF86C653))
        drawPath(art.stripes, Color(0xFF97D462))
        // The tee.
        drawPath(art.tee, Color(0xFF9AD86A)); drawPath(art.tee, Color(0xFF6FA845), style = Stroke(.4f))
        drawCircle(Color.White, .55f, Offset(-2.6f, -1.5f)); drawCircle(Color.White, .55f, Offset(2.6f, -1.5f))
        // Water: a shore, deep middle and moving glints.
        for (wt in h.water) {
            val c = Offset(wt[0], -wt[1]); val sz = Size(wt[2] * 2f, wt[3] * 2f)
            drawOval(Color(0xFF3E7A2C), c - Offset(wt[2] + 1.6f, wt[3] + 1.6f), Size(sz.width + 3.2f, sz.height + 3.2f))
            drawOval(SafeBrush.radialGradient(listOf(Color(0xFF1C5F9E), Color(0xFF2C86C6), Color(0xFF63B7E6)), c, max(wt[2], wt[3])), c - Offset(wt[2], wt[3]), sz)
            for (i in 0 until 7) { val a = i * 2.4f; val r = (.25f + .6f * ((i * .37f) % 1f)); val gx = c.x + cos(a) * wt[2] * r * .8f; val gy = c.y + sin(a) * wt[3] * r * .8f; val k = .5f + .5f * sin(time * 1.6f + i * 1.3f); drawLine(Color.White.copy(alpha = .35f * k), Offset(gx - 2.2f, gy), Offset(gx + 2.2f, gy), .5f, StrokeCap.Round) }
        }
        // The green and its fringe, then sand.
        val g = Offset(h.green.first, -h.green.second); val (gr, gz) = h.greenR
        drawOval(Color(0xFF79BA4C), g - Offset(gr + 2.2f, gz + 2.2f), Size((gr + 2.2f) * 2f, (gz + 2.2f) * 2f))
        drawOval(SafeBrush.radialGradient(listOf(Color(0xFFB4EC7E), Color(0xFF8FD460), Color(0xFF7CC552)), g - Offset(gr * .25f, gz * .25f), max(gr, gz) * 1.2f), g - Offset(gr, gz), Size(gr * 2f, gz * 2f))
        if (detail && v.k > 6f) {
            // The slope of the green, read from faint chevrons drifting downhill.
            val (sx, sz) = h.slope; val sl = hypot(sx, sz)
            if (sl > .02f) { val ux = sx / sl; val uy = -sz / sl; val drift = (time * .8f) % 3f
                for (i in -3..3) for (j in -3..3) { val cx = g.x + i * gr / 3.6f + ux * drift; val cy = g.y + j * gz / 3.6f + uy * drift; val dx = (cx - g.x) / gr; val dy = (cy - g.y) / gz; if (dx * dx + dy * dy > .8f) continue
                    val l = .5f; val nx = -uy; val ny = ux; drawLine(Color.White.copy(alpha = .2f), Offset(cx - ux * l + nx * l * .7f, cy - uy * l + ny * l * .7f), Offset(cx, cy), .14f, StrokeCap.Round); drawLine(Color.White.copy(alpha = .2f), Offset(cx - ux * l - nx * l * .7f, cy - uy * l - ny * l * .7f), Offset(cx, cy), .12f, StrokeCap.Round) } }
        }
        for (b in h.bunkers) {
            val c = Offset(b[0], -b[1])
            drawOval(Color(0xFF4E8A33), c - Offset(b[2] + .8f, b[3] + .8f), Size(b[2] * 2f + 1.6f, b[3] * 2f + 1.6f))
            drawOval(SafeBrush.radialGradient(listOf(Color(0xFFF7EBC4), Color(0xFFEAD49A), Color(0xFFD2B676)), c + Offset(b[2] * .2f, b[3] * .2f), max(b[2], b[3]) * 1.1f), c - Offset(b[2], b[3]), Size(b[2] * 2f, b[3] * 2f))
            if (detail) for (i in 0 until 4) drawArc(Color(0xFFD9C084).copy(alpha = .55f), 200f, 120f, false, c - Offset(b[2] * (.3f + i * .15f), b[3] * (.3f + i * .15f)), Size(b[2] * (.6f + i * .3f), b[3] * (.6f + i * .3f)), style = Stroke(.18f))
        }
        // Trees: their shadow first, then a crown of three tones.
        for (t in art.forest) golfTree(t[0], t[1], t[2], t[3], true)
        for (t in h.trees) golfTree(t[0], t[1], t[2], t[4], false)
        // Drifting cloud shadows make the day move.
        if (detail) for (i in 0 until 3) { val span = h.length + 160f; val along = ((time * (1.2f + i * .3f) + i * span / 3f) % span) - 60f; val (x, z) = h.spineAt(along); drawOval(Color.Black.copy(alpha = .07f), Offset(x - 40f + i * 18f - 20f, -z - 22f), Size(80f, 44f)) }
    }
    if (night) drawRect(Color(0xFF0B1230).copy(alpha = .28f), Offset(v.ox, v.oy), Size(v.w, v.h))
}

private fun DrawScope.golfTree(x: Float, z: Float, r: Float, tone: Float, wood: Boolean) {
    val c = Offset(x, -z)
    drawCircle(Color.Black.copy(alpha = .22f), r * 1.05f, c + Offset(r * .45f, r * .35f))
    val base = if (wood) lerp(Color(0xFF1F4A22), Color(0xFF2C5A26), tone) else lerp(Color(0xFF2E6B2E), Color(0xFF3F7F2E), tone)
    drawCircle(base, r, c)
    drawCircle(base.lit(.12f), r * .72f, c - Offset(r * .18f, r * .18f))
    drawCircle(base.lit(.28f), r * .38f, c - Offset(r * .34f, r * .36f))
}

/** A golfer seen from above: feet, body, arms and club; [t] is seconds since the swing began. */
private fun DrawScope.drawGolfer(ball: Offset, aimScreen: Float, t: Float, shirt: Color, density: Float, putter: Boolean) {
    val s = 15f * density
    // The golfer faces the ball with the target to the left: stand to the left of the ball (seen up the line).
    val fx = sin(aimScreen); val fy = -cos(aimScreen); val rx = -fy; val ry = fx
    val body = ball - Offset(rx, ry) * (s * 1.6f) + Offset(fx, fy) * (s * .1f)
    // Swing angle of the club round the body: 0 at the ball, back is away from the target.
    val back = if (putter) .5f else 2.2f; val thru = if (putter) .45f else 2.4f
    val ang = when { t < 0f || t > 1.6f -> 0f; t < .28f -> -back * glide(t, 0f, .28f); t < .38f -> -back + back * glide(t, .28f, .38f); t < .7f -> thru * glide(t, .38f, .7f); else -> thru * (1f - glide(t, 1.0f, 1.6f)) }
    val ca = cos(ang); val sa = sin(ang)
    val toBall = Offset(rx, ry)
    // Rotate the line from the body to the ball by the swing angle (negative turns towards the back of the swing).
    val dirX = toBall.x * ca + fx * sa; val dirY = toBall.y * ca + fy * sa
    val hands = body + Offset(dirX, dirY) * (s * .55f); val head = body + Offset(dirX, dirY) * (s * 1.55f)
    drawCircle(Color.Black.copy(alpha = .22f), s * .9f, body + Offset(s * .25f, s * .2f))
    for (side in listOf(-1f, 1f)) drawOval(Color(0xFF2A2A30), body + Offset(fx, fy) * (side * s * .42f) + Offset(rx, ry) * (s * .1f) - Offset(s * .2f, s * .2f), Size(s * .4f, s * .4f))
    drawLine(Color(0xFF8D96A0), hands, head, 2.2f * density, StrokeCap.Round)
    drawCircle(Color(0xFF3B3F46), 3.2f * density, head)
    // Shoulders as an oval across the line of the shot.
    rotate(aimScreen * 180f / GolfPi, body) { drawOval(shirt, body - Offset(s * .32f, s * .62f), Size(s * .64f, s * 1.24f)); drawOval(shirt.lit(.25f), body - Offset(s * .26f, s * .5f), Size(s * .3f, s * .7f)) }
    drawLine(Color(0xFFEDBE98), body + Offset(fx, fy) * (s * .35f), hands, 3.4f * density, StrokeCap.Round)
    drawLine(Color(0xFFEDBE98), body - Offset(fx, fy) * (s * .35f), hands, 3.4f * density, StrokeCap.Round)
    drawCircle(Color.White, 2.6f * density, hands)
    drawCircle(Color(0xFFEDBE98), s * .34f, body)
    drawCircle(Color.White, s * .30f, body + Offset(rx, ry) * (s * .04f))
    drawCircle(shirt, s * .12f, body + Offset(rx, ry) * (s * .2f))
}

/** Wind, the overview of the hole and the swing pad. */
private fun DrawScope.drawGolfHud(c: FairwayScene, art: GolfArt, s: FairwayState, ink: TextMeasurer, v: GolfView) {
    val h = art.h; val u = density
    // Wind badge, top left.
    val (wx, wz) = h.wind; val wind = hypot(wx, wz); val wc = Offset(34f * u, 34f * u)
    drawCircle(Color(0xFF14233A).copy(alpha = .72f), 25f * u, wc); drawCircle(Color.White.copy(alpha = .7f), 25f * u, wc, style = Stroke(1.5f * u))
    if (wind > .3f) {
        val a = v.screenAngle(atan2(wx, wz)); val dx = sin(a); val dy = -cos(a); val l = 13f * u
        val tip = wc + Offset(dx, dy) * l; val tail = wc - Offset(dx, dy) * l
        drawLine(Color(0xFF8FE3FF), tail, tip, 3.4f * u, StrokeCap.Round)
        drawPath(Path().apply { moveTo(tip.x + dx * 4f * u, tip.y + dy * 4f * u); lineTo(tip.x - dx * 5f * u - dy * 6f * u, tip.y - dy * 5f * u + dx * 6f * u); lineTo(tip.x - dx * 5f * u + dy * 6f * u, tip.y - dy * 5f * u - dx * 6f * u); close() }, Color(0xFF8FE3FF))
    } else drawCircle(Color(0xFF8FE3FF), 3f * u, wc)
    readableText(ink, if (wind > .3f) "${(wind * 10).roundToInt() / 10f} m/s" else "Calm", wc + Offset(0f, 36f * u), 12f * u, Color.White)
    // The whole hole in a little map, top right.
    val mw = min(v.w * .2f, 96f * u); val mh = min(v.h * .34f, mw * 2.1f); val mo = Offset(v.w - mw - 10f * u, 10f * u)
    val m = GolfView(h.green.first * .5f, h.green.second * .5f + 10f, art.angle, 0f, mw, mh, mo.x, mo.y)
    m.k = min(mh / (h.length + 70f), mw / (h.half * 2f + Golf.ROUGH * 2f + 30f))
    val box = RoundRect(mo.x, mo.y, mo.x + mw, mo.y + mh, CornerRadius(14f * u))
    drawRoundRect(Color.Black.copy(alpha = .25f), Offset(mo.x + 2f * u, mo.y + 3f * u), Size(mw, mh), CornerRadius(14f * u))
    clipPath(Path().apply { addRoundRect(box) }) { drawCourse(art, m, c.clock, false, detail = false) ; for (who in 0..1) if (who == 0 || s.two) { if (s.holed[who]) continue; val (bx, bz) = s.ball(who); drawCircle(Color.White, 3.4f * u, m.at(bx, bz)); drawCircle(if (who == 0) GolfBlue else GolfRed, 3.4f * u, m.at(bx, bz), style = Stroke(1.4f * u)) }; drawCircle(Color(0xFFFF5A4A), 3f * u, m.at(h.cup.first, h.cup.second))
        // Where the main picture is looking.
        val tl = m.at(v.world(Offset(0f, 0f)).first, v.world(Offset(0f, 0f)).second); val br = m.at(v.world(Offset(v.w, v.h)).first, v.world(Offset(v.w, v.h)).second)
        drawRect(Color.White.copy(alpha = .8f), Offset(min(tl.x, br.x), min(tl.y, br.y)), Size(abs(br.x - tl.x), abs(br.y - tl.y)), style = Stroke(1.2f * u)) }
    drawRoundRect(Color.White.copy(alpha = .85f), mo, Size(mw, mh), CornerRadius(14f * u), style = Stroke(2f * u))
    // The swing pad, bottom right.
    if (c.shot == null && !s.done) {
        val (pc, pr) = golfPad(v.w, v.h, u)
        val pulled = c.pullFrom?.let { f -> c.pullNow?.let { n -> n - f } }
        val pw = pulled?.let { golfPull(it, v.w, v.h).first } ?: (if (c.charge >= 0f) c.charge else 0f)
        drawCircle(Color.Black.copy(alpha = .22f), pr * 1.05f, pc + Offset(0f, 3f * u))
        drawCircle(Brush.verticalGradient(listOf(Color(0xFF2B3D58), Color(0xFF15233A)), pc.y - pr, pc.y + pr), pr, pc, alpha = .88f)
        drawCircle(Color.White.copy(alpha = .8f), pr, pc, style = Stroke(2f * u))
        val col = lerp(Color(0xFF7BE07B), Color(0xFFFF6B4A), (pw - .7f).coerceIn(0f, .35f) / .35f)
        if (pulled == null && pw <= 0f) {
            val tip = pc - Offset(0f, pr * 1.95f)
            drawLine(Color.White, pc - Offset(0f, pr * 1.2f), tip, 2.8f * u, StrokeCap.Round)
            for (side in listOf(-1f, 1f)) drawLine(Color.White, tip, tip + Offset(side * pr * .21f, pr * .22f), 2.8f * u, StrokeCap.Round)
            readableText(ink, "Swipe up", tip - Offset(0f, 13f * u), min(pr * .39f, 15f * u), Color.White)
        }
        if (pw > 0f) drawArc(col, 90f, 360f * min(pw, 1.05f) / 1.05f, false, pc - Offset(pr * .82f, pr * .82f), Size(pr * 1.64f, pr * 1.64f), style = Stroke(6f * u, cap = StrokeCap.Round))
        val ballAt = if (pulled != null) pc + Offset(pulled.x.coerceIn(-pr * 1.4f, pr * 1.4f), pulled.y.coerceIn(-pr * 2.2f, pr * 2.2f)) * .45f else pc
        if (pulled != null) drawLine(Color.White.copy(alpha = .6f), pc, ballAt, 3f * u, StrokeCap.Round)
        drawCircle(SafeBrush.radialGradient(listOf(Color.White, Color(0xFFD5DADF)), ballAt - Offset(pr * .1f, pr * .1f), pr * .4f), pr * .3f, ballAt)
        readableText(ink, if (pw > 0f) "${(pw * 100).roundToInt()}%" else "", pc - Offset(0f, pr + 12f * u), 13f * u, Color.White)
    }
}

// ==================== GUIDE AND COVER ====================

private fun DrawScope.guideHole(t: Float, aim: Float = 0f, putt: Boolean = false) {
    val h = size.height; val w = size.width
    drawRect(Color(0xFF5E9C3E))
    if (!putt) {
        val fw = Path().apply { moveTo(w * .36f, h); cubicTo(w * .30f, h * .6f, w * .44f, h * .3f, w * .5f, h * .12f); lineTo(w * .66f, h * .12f); cubicTo(w * .62f, h * .3f, w * .70f, h * .6f, w * .64f, h); close() }
        drawPath(fw, Color(0xFF86C653))
        drawOval(Color(0xFFEAD49A), Offset(w * .7f, h * .2f), Size(w * .12f, h * .08f))
        drawOval(Color(0xFF9EDB6C), Offset(w * .44f, h * .06f), Size(w * .2f, h * .12f))
        for (i in 0 until 6) { val x = if (i % 2 == 0) w * .16f else w * .84f; val y = h * (.2f + i * .13f); drawCircle(Color(0xFF2E6B2E), w * .06f, Offset(x, y)); drawCircle(Color(0xFF3F7F2E), w * .035f, Offset(x - w * .01f, y - w * .01f)) }
    } else {
        drawOval(SafeBrush.radialGradient(listOf(Color(0xFFB4EC7E), Color(0xFF8FD460)), Offset(w / 2, h / 2), w * .6f), Offset(w * .08f, h * .12f), Size(w * .84f, h * .76f))
    }
}

internal val GolfGuide = listOf(
    GuidePage("Tap the map to aim", "Touch anywhere on the hole and the white line turns that way. The ring shows how far your club flies.", 4.2f) { t, _ ->
        guideHole(t); val w = size.width; val h = size.height; val ball = Offset(w * .5f, h * .86f)
        val tx = w * (.5f + .18f * sin(t * 1.4f)); val target = Offset(tx, h * .2f)
        for (i in 1..12) if (i % 2 == 0) drawLine(Color.White, ball + (target - ball) * ((i - 1) / 12f), ball + (target - ball) * (i / 12f), 3f, StrokeCap.Round)
        drawCircle(Color.White, w * .05f, target, style = Stroke(3f)); drawCircle(Color.White, w * .025f, ball)
        drawFinger(target + Offset(0f, w * .04f), w * .16f, 1f, true)
    },
    GuidePage("Swipe up to swing", "Swipe up from the round pad and release. A longer swipe adds power. Angle it sideways to curve the ball.", 4.2f) { t, _ ->
        guideHole(t); val w = size.width; val h = size.height; val pad = Offset(w * .78f, h * .78f); val k = glide(t, .4f, 1.8f) * (1f - glide(t, 2.0f, 2.1f))
        val fly = glide(t, 2.0f, 3.6f); val ball = Offset(w * .5f, h * (.86f - .66f * fly)); val lift = sin(fly * GolfPi) * h * .08f
        drawCircle(Color.Black.copy(alpha = .25f), w * .02f, ball); drawCircle(Color.White, w * .025f + lift * .05f, ball - Offset(0f, lift))
        drawCircle(Color(0xFF15233A), w * .1f, pad, alpha = .9f); drawCircle(Color.White, w * .1f, pad, style = Stroke(3f))
        drawArc(Color(0xFF7BE07B), 90f, 330f * k, false, pad - Offset(w * .082f, w * .082f), Size(w * .164f, w * .164f), style = Stroke(6f, cap = StrokeCap.Round))
        drawFinger(pad - Offset(0f, h * .32f * k), w * .16f, 1f, t < 2.05f)
    },
    GuidePage("Pick the right club", "The driver goes furthest, the wedge is short and high. Sand needs the sand wedge; on the green the putter comes out.", 4.6f) { t, ink ->
        guideHole(t); val w = size.width; val h = size.height; val ball = Offset(w * .5f, h * .86f)
        val clubs = listOf("Driver" to .78f, "7 iron" to .52f, "Wedge" to .34f); val i = ((t / 1.5f).toInt()).coerceIn(0, 2); val (name, far) = clubs[i]
        val ring = Offset(w * .5f, ball.y - h * far)
        for (j in 1..14) if (j % 2 == 0) drawLine(Color.White, ball + (ring - ball) * ((j - 1) / 14f), ball + (ring - ball) * (j / 14f), 3f, StrokeCap.Round)
        drawCircle(Color.White, w * .06f, ring, style = Stroke(3f)); drawCircle(Color.White, w * .025f, ball)
        readableText(ink, name, Offset(w * .5f, h * .94f), w * .07f, Color.White)
    },
    GuidePage("Wind and slopes", "The flag and the arrow show the wind: it pushes the ball. On the green, chevrons show which way it rolls.", 4.4f) { t, _ ->
        guideHole(t, putt = true); val w = size.width; val h = size.height
        for (i in -2..2) for (j in -2..2) { val c = Offset(w / 2 + i * w * .14f + (t * 12f) % (w * .14f), h / 2 + j * h * .12f); drawLine(Color.White.copy(alpha = .35f), c - Offset(8f, 8f), c, 2f); drawLine(Color.White.copy(alpha = .35f), c - Offset(8f, -8f), c, 2f) }
        val k = glide(t, .6f, 3.2f); val ball = Offset(w * (.25f + .4f * k), h * (.75f - .4f * k + .1f * sin(k * GolfPi))); val cup = Offset(w * .66f, h * .36f)
        drawCircle(Color(0xFF1B2A14), w * .03f, cup); drawLine(Color.White, cup, cup - Offset(0f, h * .22f), 4f); drawPath(Path().apply { moveTo(cup.x, cup.y - h * .22f); lineTo(cup.x + w * .14f + sin(t * 6f) * 6f, cup.y - h * .18f); lineTo(cup.x, cup.y - h * .14f); close() }, Color(0xFFFF5A4A))
        drawCircle(Color.White, w * .022f, ball)
    }
)

internal fun DrawScope.drawGolfCover() {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(listOf(Color(0xFF4F9A3A), Color(0xFF2F6E2A))))
    val fw = Path().apply { moveTo(w * .2f, h); cubicTo(w * .15f, h * .62f, w * .55f, h * .52f, w * .55f, h * .26f); lineTo(w * .82f, h * .26f); cubicTo(w * .84f, h * .55f, w * .52f, h * .7f, w * .58f, h); close() }
    drawPath(fw, Color(0xFF86C653))
    for (i in 0 until 5) drawPath(Path().apply { val y0 = h * (.3f + i * .15f); moveTo(0f, y0); lineTo(w, y0 - h * .05f); lineTo(w, y0 + h * .03f); lineTo(0f, y0 + h * .08f); close() }, Color.White.copy(alpha = .05f))
    drawOval(Color(0xFF3E7A2C), Offset(w * .02f, h * .36f), Size(w * .34f, h * .2f)); drawOval(SafeBrush.radialGradient(listOf(Color(0xFF2C86C6), Color(0xFF63B7E6)), Offset(w * .19f, h * .46f), w * .2f), Offset(w * .04f, h * .38f), Size(w * .3f, h * .16f))
    drawOval(SafeBrush.radialGradient(listOf(Color(0xFFB4EC7E), Color(0xFF8FD460)), Offset(w * .68f, h * .22f), w * .25f), Offset(w * .5f, h * .1f), Size(w * .38f, h * .24f))
    drawOval(Color(0xFFEAD49A), Offset(w * .84f, h * .3f), Size(w * .13f, h * .09f))
    for ((x, y, r) in listOf(Triple(.1f, .12f, .09f), Triple(.26f, .2f, .07f), Triple(.9f, .62f, .1f), Triple(.84f, .82f, .08f), Triple(.06f, .74f, .08f))) { drawCircle(Color.Black.copy(alpha = .2f), w * r, Offset(w * (x + .03f), h * (y + .02f))); drawCircle(Color(0xFF2E6B2E), w * r, Offset(w * x, h * y)); drawCircle(Color(0xFF4A8A36), w * r * .6f, Offset(w * (x - .02f), h * (y - .015f))) }
    val cup = Offset(w * .68f, h * .2f)
    drawCircle(Color(0xFF1B2A14), w * .025f, cup); drawLine(Color.White, cup, cup - Offset(0f, h * .2f), w * .012f, StrokeCap.Round)
    drawPath(Path().apply { moveTo(cup.x, cup.y - h * .2f); quadraticTo(cup.x + w * .08f, cup.y - h * .2f, cup.x + w * .16f, cup.y - h * .16f); lineTo(cup.x, cup.y - h * .11f); close() }, Brush.linearGradient(listOf(Color(0xFFFF5A4A), Color(0xFFC92B2B)), cup, cup + Offset(w * .16f, 0f)))
    val arc = Path().apply { moveTo(w * .38f, h * .92f); quadraticTo(w * .2f, h * .3f, w * .6f, h * .24f) }
    drawPath(arc, Color.White.copy(alpha = .75f), style = Stroke(w * .014f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(w * .03f, w * .025f))))
    drawCircle(Color.Black.copy(alpha = .25f), w * .05f, Offset(w * .4f, h * .93f))
    drawCircle(SafeBrush.radialGradient(listOf(Color.White, Color(0xFFD5DADF)), Offset(w * .37f, h * .88f), w * .08f), w * .055f, Offset(w * .38f, h * .9f))
}
