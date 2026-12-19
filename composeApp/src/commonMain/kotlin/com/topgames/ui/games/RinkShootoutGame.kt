package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/*
 * Hockey Shootout: one on one in a packed indoor arena. The camera rides behind the shooter. When you shoot, hold your finger
 * where you want the puck to go and let go to shoot; the longer you hold, the harder. When you keep goal, your goalie's glove
 * follows your finger across the net. Two players: the shooter uses the lower part of the screen, the goalie the net itself.
 */

private const val RkPi = PI.toFloat()
private val RkBlue = Color(0xFF2F6FE0)
private val RkRed = Color(0xFFE0533A)
private val RkTeams = listOf(Color(0xFF2BAE66), Color(0xFF8E5BD6), Color(0xFFF2A33A), Color(0xFF1FA3B8), Color(0xFFD94C8A), Color(0xFF6B4A3A))
private val RkWords = listOf("Ice Cup", "Shoot!", "Rink Rats", "Fair play", "Top shelf", "Great save", "Hot cocoa", "Go team")
private const val RkEndZ = Rink.GOAL_Z + 3.4f
private const val RkHalf = 13f

@Composable
internal fun RinkShootoutGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val mode = boardMode(game.id, state)
    key(mode) { RinkMatch(game, state, store, mode) }
}

private var rinkStandsCache: Pair<TextMeasurer, Sport5Stadium>? = null
private fun rinkStands(ink: TextMeasurer) = rinkStandsCache?.takeIf { it.first === ink }?.second
    ?: Sport5Stadium(boxBays(RkHalf + .4f, -6.4f, RkEndZ + .4f), emptyList(), listOf(RkBlue, RkRed, Color(0xFFF3F0E8)), RkWords, ink, 30f, .5f).also { rinkStandsCache = ink to it }

private class RinkScene(ink: TextMeasurer) {
    var shot = RinkShot(1); var goalie: RinkGoalieBot? = null; var shooter: RinkShooterBot? = null
    var clock = 0f; var started = 0f; var waitingForTouch = true; var endSeen = false; var endClock = 0f; var recorded = false
    val cam = SportCamera(); val man = CameraMan(V3(0f, 2.3f, 3f), V3(0f, .7f, Rink.GOAL_Z), 1.2f)
    val stands = rinkStands(ink)
    var shout = ""; var shoutAt = -9f; var shoutColour = Color.White; var call = ""
    // The human shooter: finger, aim history, wind-up.
    var aim: Offset? = null; var holding = false; var holdAt = 0f; var charge = 0f; var aimX = 0f; var aimY = .5f
    val hist = ArrayList<Pair<Float, Offset>>()
    var pad = Rect.Zero
    var aimOnPad = false
    var gloveOnPad = false
    fun target(p: Offset, onPad: Boolean) =
        if (onPad && !pad.isEmpty) rinkPadPoint(pad, p) else rinkGoalPoint(cam, p)
    // The human goalie.
    var glove: Offset? = null; var keyReach = Offset(.3f, .5f)
    var lastSkate = 0f; var lamp = -9f; var bulge = -9f; val trail = ArrayList<V3>(); val motes = Motes(120); var joy = 0f
    var shooterKit = Kit(RkBlue); var goalieKit = Kit(RkRed); var humanShoots = true; var humanKeeps = false
    fun say(text: String, colour: Color, line: String = "") { shout = text; shoutColour = colour; call = line; shoutAt = clock }
}

@Composable
private fun RinkMatch(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val endless = mode == BoardMode.ENDLESS; val two = mode == BoardMode.FRIENDS; val slot = mode.slot(game.id)
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<RinkState>(store, slot, session) { it.two == two && it.endless == (endless && !two) && (two || endless || it.level == level) }
    var now by remember(session) { mutableStateOf(saved ?: Rink.new(level, Random.nextInt(1, 1_000_000), endless && !two, two)) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(); val sparks = remember(session) { Sparks() }
    val scene = remember(session) { RinkScene(ink) }
    val clock = remember(session) { SportClock(1f / 120f) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    val header = BotSkillLevel.fromId(state.config.botSkillId).ordinal
    val rival = Rink.rival(now)
    fun name(who: Int) = if (two) (if (who == 0) "Blue" else "Red") else if (who == 0) "You" else rival
    fun sound(file: String, gain: Float = 1f) = store.playClip(file, 0, gain)
    fun k() = (Rink.skill(Rink.strength(now)) + (header - 1) * .12f).coerceIn(0f, 1f)
    val goalLine = when {
        two -> "Two players · ${now.shots} shots each"
        endless -> "Endless · Game ${now.games + 1} · Wins ${now.wins[0]}"
        else -> "Level ${now.level} · Beat the $rival · ${now.shots} shots each"
    }

    // Read the newly recorded turn directly. A composition snapshot still holds
    // the previous shooter until the next frame.
    fun newShot() {
        val s = now; val c = scene; val sh = s.shooter
        c.shot = RinkShot(Random.nextInt()); c.waitingForTouch = true; c.started = c.clock; c.aimX = 0f; c.aimY = .55f; c.keyReach = Offset(0f, .55f); c.endSeen = false; c.recorded = false; c.trail.clear(); c.aim = null; c.holding = false; c.charge = 0f; c.glove = null; c.hist.clear()
        c.humanShoots = two || sh == 0; c.humanKeeps = two || sh == 1
        c.goalie = if (c.humanKeeps) null else RinkGoalieBot(k(), Random.nextInt())
        c.shooter = if (c.humanShoots) null else RinkShooterBot(k(), Random.nextInt())
        val team = RkTeams[(Rink.strength(s) + s.seed).mod(RkTeams.size)]
        val shooterCol = if (two) (if (sh == 0) RkBlue else RkRed) else if (sh == 0) RkBlue else team
        val goalieCol = if (two) (if (sh == 0) RkRed else RkBlue) else if (sh == 0) team else RkBlue
        c.shooterKit = Kit(shooterCol, trousers = Color(0xFF1C1F2A), trim = Color.White, skin = if (sh == 0) Color(0xFFEDBE98) else Color(0xFFB57A52), hat = Hat.HELMET, hatColour = shooterCol.lit(-.2f), shoes = Color(0xFF202020), socks = shooterCol, shorts = true, gloves = shooterCol.lit(-.35f), number = if (sh == 0) 9 else 17, sleeves = true)
        c.goalieKit = Kit(goalieCol, trousers = Color(0xFF1C1F2A), trim = Color.White, skin = Color(0xFFF0C39B), hat = Hat.HELMET, hatColour = Color.White, shoes = Color.White, socks = goalieCol, shorts = true, pads = true, gloves = Color.White, number = 1, sleeves = true)
        c.man.jump(V3(.9f, 2.6f, Rink.START_Z - 5.4f), V3(0f, .5f, Rink.GOAL_Z), if (c.cam.h > c.cam.w) 1.4f else 1.45f)
        val who = if (two) name(sh) else if (sh == 0) "Your shot" else "Save it!"
        val sudden = s.sudden
        c.say(if (two) "${name(sh)} shoots" else who, if (sh == 0) Color(0xFFBFD8FF) else Color(0xFFFFC2B5), if (sudden) "Sudden death" else "Shot ${s.taken[sh] + 1} of ${s.shots}")
    }
    LaunchedEffect(session) { if (now.winner >= 0) now = Rink.next(now, Random.nextInt(1, 1_000_000)); newShot(); scene.started = scene.clock }

    fun matchOver(n: RinkState) {
        val w = n.winner
        if (two || endless) scope.launch {
            delay(600)
            cheer = if (two) "${name(w)} wins the shootout!" else if (w == 0) "You beat the $rival!" else "The $rival win this one"
            if (w == 0 || two) { store.playEffect(FoleyEffect.SUGAR_WIN); for (i in 0..5) sparks.burst(Offset(140f + i * 120f, 420f), listOf(Color(0xFFFFD45E), if (w == 1) RkRed else RkBlue, Color.White)[i % 3], 70f, 12) }
            delay(2400); cheer = null; val nx = Rink.next(now, Random.nextInt(1, 1_000_000)); if (endless) store.updateVaultBestScore(game, nx.wins[0]); now = nx; newShot()
        } else {
            finished = true
            scope.launch {
                delay(900)
                if (w == 0) store.recordVaultWin(game, 100 + level * 10 + (n.goals[0] - n.goals[1]) * 30, "You beat the $rival!", Rink.stars(n))
                else store.recordVaultLoss(game, "The $rival win", "Shoot for the corners, and keep your glove where the puck is going")
            }
        }
    }

    fun shotDone(goal: Boolean) {
        val n = Rink.record(now, goal); now = n
        if (n.winner >= 0) matchOver(n) else newShot()
    }

    fun human(): Boolean = !finished && cheer == null && scene.shot.moving
    fun startTurn() {
        if (scene.waitingForTouch && human()) {
            scene.waitingForTouch = false
            scene.shoutAt = -9f
            sound("ref_whistle.wav", .35f)
        }
    }
    fun aimDown(at: Offset, pad: Boolean = false) { val c = scene; if (!human() || !c.humanShoots || c.shot.shot) return; startTurn(); c.aimOnPad = pad; c.aim = at; c.holding = true; c.holdAt = c.clock; c.charge = 0f; c.hist.clear() }
    fun aimMove(at: Offset) { if (scene.holding) scene.aim = at }
    fun aimUp() {
        val c = scene; if (!c.holding) return; c.holding = false
        if (!human()) return
        // Aim where the finger was a moment before it lifted, so lifting never pulls the shot.
        val last = c.aim ?: return
        val stable = c.hist.lastOrNull { c.clock - it.first >= .055f }?.second
        val p = stable?.takeIf { (it - last).getDistance() < c.cam.w * .035f } ?: last
        val g = c.target(p, c.aimOnPad)
        val power = 17f + 13f * c.charge; val err = .025f + .045f * c.charge
        val r = Random(c.shot.hashCode())
        c.shot.shoot(g.x + (r.nextFloat() - .5f) * 2f * err, (g.y + (r.nextFloat() - .5f) * 2f * err).coerceAtLeast(.03f), power)
        sound("hockey_shot.wav"); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    SportLoop(clock, true) { dt ->
        val c = scene; c.clock += dt; c.motes.step(dt); c.joy = max(0f, c.joy - dt * .5f)
        val s = c.shot
        if (c.waitingForTouch) return@SportLoop
        if (finished || cheer != null) return@SportLoop
        // People and the computer move.
        c.shooter?.drive(s); c.goalie?.drive(s)
        if (c.humanShoots && !s.shot) {
            c.aim?.let { a -> if (c.holding) { c.hist.add(c.clock to a); if (c.hist.size > 60) c.hist.removeAt(0); val g = c.target(a, c.aimOnPad); c.aimX = g.x; c.aimY = g.y; s.steerTo(g.x * 2.4f); c.charge = min(1f, c.charge + dt / .7f); if (s.windAt < 0f) s.windAt = s.t } }
        }
        if (c.humanKeeps) {
            s.reachSpeed = 9f
            val g = c.glove
            if (g != null && c.cam.w > 0f) { val p = c.target(g, c.gloveOnPad); s.reach(p.x, p.y) } else s.reach(c.keyReach.x, c.keyReach.y)
        }
        val was = s.end; val wasShot = s.shot
        s.step(dt)
        if (!wasShot && s.shot && c.shooter != null) sound("hockey_shot.wav")
        if (s.shot && s.end == null) { c.trail.add(V3(s.px, s.py, s.pz)); if (c.trail.size > 14) c.trail.removeAt(0) }
        if (!s.shot && c.clock - c.lastSkate > .55f) { sound("hockey_skate.wav", .35f); c.lastSkate = c.clock }
        if (was == null && s.end != null) {
            c.endClock = c.clock; c.endSeen = true
            val mine = (s.goal && c.humanShoots && !c.humanKeeps) || (!s.goal && c.humanKeeps && !c.humanShoots)
            when (s.end) {
                RinkEnd.GOAL -> { sound("crowd_horn.wav", .7f); sound("crowd_cheer.wav", .8f); c.lamp = c.clock; c.bulge = c.clock; c.joy = 1f; c.say("Goal!", Color(0xFFFFD45E)); if (mine || two) for (i in 0..4) sparks.burst(Offset(160f + i * 160f, 380f), listOf(Color(0xFFFFD45E), Color.White, RkRed)[i % 3], 60f, 10) }
                RinkEnd.SAVE -> { sound("hockey_pad.wav"); sound(if (mine) "crowd_cheer.wav" else "crowd_ooh.wav", .6f); c.say("Save!", Color.White, if (two) "${name(1 - now.shooter)} stops it" else ""); c.joy = .5f; repeat(14) { val a = c.motes.rng.nextFloat() * 2f * RkPi; c.motes.add(s.crossX, s.crossY, cos(a) * 1.6f, sin(a) * 1.6f + 1f, .03f, .5f, Color.White, pull = -6f) } }
                RinkEnd.POST -> { sound("hockey_board.wav"); sound("crowd_ooh.wav", .6f); c.say("Off the post!", Color.White) }
                RinkEnd.OVER -> { sound("hockey_board.wav", .6f); sound("crowd_ooh.wav", .5f); c.say("Over the bar", Color.White) }
                RinkEnd.WIDE -> { sound("hockey_board.wav", .6f); sound("crowd_ooh.wav", .5f); c.say("Wide", Color.White) }
                RinkEnd.POKE -> { sound("hockey_pad.wav", .8f); c.say("Poke check!", Color.White, if (c.humanShoots) "Shoot before you reach the crease" else ""); repeat(16) { c.motes.add(s.px, .05f, (c.motes.rng.nextFloat() - .5f) * 3f, c.motes.rng.nextFloat() * 1.5f, .04f, .6f, Color(0xFFEAF6FF), pull = -6f) } }
                null -> {}
            }
            if (s.end == RinkEnd.GOAL || s.end == RinkEnd.SAVE) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        // Snow spray when the shooter cuts hard.
        if (!s.shot && abs(s.steer - s.sx) > .8f && c.motes.rng.nextFloat() < .4f) c.motes.add(s.sx, .05f, -(s.steer - s.sx) * .8f, .8f, .03f, .45f, Color(0xFFEAF6FF), pull = -6f)
        if (c.endSeen && !c.recorded && c.clock - c.endClock > 1.9f) { c.recorded = true; shotDone(s.goal) }
        // Camera: behind the shooter, rising over the crease at the end.
        val tall = c.cam.h > c.cam.w
        val ez = if (s.shot || s.end != null) min(s.sz, Rink.GOAL_Z - 9f) - 3.6f else s.sz - 5.4f
        c.man.follow(V3(s.sx * .8f + (if (s.shot) 0f else .9f), if (s.end != null) 2.9f else 2.6f, ez), V3(s.sx * .25f, .5f, Rink.GOAL_Z), if (tall) 1.4f else 1.45f, dt, 3.5f)
    }

    SportTable(
        top = { m, _ ->
            val s = now
            DuoCard(m, goalLine,
                Side(name(0), "${s.goals[0]}", s.shooter == 0 && !finished, RkBlue) { RinkMarks(s.marks[0], s.shots) },
                Side(name(1), "${s.goals[1]}", s.shooter == 1 && !finished, if (two) RkRed else RkTeams[(Rink.strength(s) + s.seed).mod(RkTeams.size)]) { RinkMarks(s.marks[1], s.shots) })
        },
        tools = { m, wide ->
            if (state.dailyModeActive) Spacer(m.height(1.dp))
            else ToolGrid(m, wide, { EndlessTool(it, store, game.id, endless, !finished && cheer == null) }, { FriendsTool(it, store, game.id, mode, ready = !finished && cheer == null) })
        }, slim = .5f, broad = 1.8f
    ) { _ ->
        Box(Modifier.fillMaxSize().sportFrame()) {
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Hockey Shootout. ${if (two) name(now.shooter) + " shoots" else if (scene.humanShoots) "Shoot" else "Keep goal"}. ${name(0)} ${now.goals[0]}, ${name(1)} ${now.goals[1]}. ${if (scene.humanShoots) "Hold your finger where to shoot and let go" else "Your glove follows your finger"}" }
                .arcadeKeys { key, down ->
                    val c = scene
                    when (key) {
                        Key.DirectionLeft, Key.DirectionRight, Key.DirectionUp, Key.DirectionDown -> {
                            if (down) { val d = when (key) { Key.DirectionLeft -> Offset(-.3f, 0f); Key.DirectionRight -> Offset(.3f, 0f); Key.DirectionUp -> Offset(0f, .25f); else -> Offset(0f, -.25f) }
                                if (c.humanKeeps && !c.humanShoots) { startTurn(); c.glove = null; c.keyReach = Offset((c.keyReach.x + d.x).coerceIn(-1.3f, 1.3f), (c.keyReach.y + d.y).coerceIn(.1f, 1.3f)) }
                                else { c.aimX = (c.aimX + d.x).coerceIn(-1.2f, 1.2f); c.aimY = (c.aimY + d.y).coerceIn(.05f, 1.3f) } }
                            true
                        }
                        Key.Spacebar -> {
                            if (c.humanShoots && !c.shot.shot) {
                                if (down && !c.holding) { val p = c.cam.at(V3(c.aimX, c.aimY, Rink.GOALIE_Z)); aimDown(p) }
                                else if (!down) { c.aim = c.cam.at(V3(c.aimX, c.aimY, Rink.GOALIE_Z)); c.hist.clear(); aimUp() }
                            }
                            true
                        }
                        else -> false
                    }
                }
                .pointerInput(session, two) {
                    awaitPointerEventScope {
                        val role = HashMap<PointerId, Int>()
                        while (true) {
                            val e = awaitPointerEvent()
                            for (ch in e.changes) {
                                val h = size.height.toFloat(); val c = scene
                                if (ch.pressed && !ch.previousPressed) {
                                    // In two-player games the shooter has the lower part, the goalie the rest; alone, it is whoever you are.
                                    val r = if (two) (if (ch.position.y > h * .62f) 0 else 1) else if (c.humanShoots) 0 else 1
                                    role[ch.id] = r
                                    if (r == 0) aimDown(ch.position, c.pad.contains(ch.position)) else {
                                        c.gloveOnPad = !two && c.pad.contains(ch.position)
                                        c.glove = ch.position
                                        if (!two) startTurn()
                                    }
                                } else if (ch.pressed) { when (role[ch.id]) { 0 -> aimMove(ch.position); 1 -> c.glove = ch.position; else -> {} } }
                                if (!ch.pressed && ch.previousPressed) { when (role.remove(ch.id)) { 0 -> aimUp(); else -> {} } }
                                ch.consume()
                            }
                        }
                    }
                }) {
                clock.frame
                drawRink(scene, two, ink)
                val ct = scene.clock - scene.shoutAt
                drawShout(ink, scene.shout, ct, Offset(size.width / 2, size.height * .36f), min(size.width * .13f, size.height * .085f), scene.shoutColour, 1.7f)
                if (ct in .25f..2.0f && scene.call.isNotEmpty()) readableText(ink, scene.call, Offset(size.width / 2, size.height * .36f + min(size.width * .11f, size.height * .075f)), min(size.width * .05f, 19.dp.toPx()), Color.White, alpha = glide(ct, .25f, .45f) * (1f - glide(ct, 1.7f, 2.0f)))
                val intro = when { two -> "Shooter: hold below and let go · Goalie: drag on the net"; scene.humanShoots -> "Drag to aim · Lift to shoot"; else -> "Drag to move your glove" }
                if (scene.waitingForTouch) sport5Intro(ink, intro, .8f, .1f)
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
        }
    }
}

@Composable
private fun RinkMarks(marks: String, shots: Int) = Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    val n = max(shots, marks.length)
    for (i in 0 until n) { val m = marks.getOrNull(i); Box(Modifier.size(11.dp).clip(CircleShape).background(when (m) { 'G' -> Color(0xFF2BAE66); 'x' -> Color(0xFFE0533A).copy(alpha = .75f); else -> Look.Ink.copy(alpha = .12f) })) }
}

/** Inverse of the inset marker in the bottom pad. Keep this mapping for a
 * gesture that starts here, even when it strays outside the pad. */
internal fun rinkPadPoint(pad: Rect, at: Offset): Offset {
    val dx = ((at.x - pad.center.x) / (.43f * pad.width)).coerceIn(-1f, 1f)
    val dy = ((pad.center.y - at.y) / (.36f * pad.height)).coerceIn(-1f, 1f)
    return Offset(dx * Rink.POST, (.5f + .5f * dy) * (Rink.BAR - .06f) + .03f)
}

/** The point on the goalie's line under a finger: solved a few times over so any camera angle works. Two players aim from below. */
private fun rinkGoalPoint(cam: SportCamera, p: Offset): Offset {
    if (cam.w <= 0f) return Offset(0f, .5f)
    if (p.y > cam.h * .62f) {
        val x = ((p.x / cam.w) - .5f) * 2.08f; val y = (1f - (p.y - cam.h * .62f) / (cam.h * .38f)) * 1.18f
        return Offset(x.coerceIn(-1.4f, 1.4f), y.coerceIn(.03f, 1.4f))
    }
    var x = 0f; var y = .6f; val z = Rink.GOALIE_Z
    repeat(4) {
        val a = cam.at(V3(x, y, z)); val ax = cam.at(V3(x + .1f, y, z)); val ay = cam.at(V3(x, y + .1f, z))
        val j11 = (ax.x - a.x) / .1f; val j12 = (ay.x - a.x) / .1f; val j21 = (ax.y - a.y) / .1f; val j22 = (ay.y - a.y) / .1f
        val det = j11 * j22 - j12 * j21; if (abs(det) < 1e-4f) return Offset(x, y)
        val dx = p.x - a.x; val dy = p.y - a.y
        x += (j22 * dx - j12 * dy) / det; y += (-j21 * dx + j11 * dy) / det
    }
    return Offset(x.coerceIn(-1.6f, 1.6f), y.coerceIn(.03f, 1.5f))
}

// ==================== DRAWING ====================

private val rinkPath = Path()
private fun SportCamera.flatR(x0: Float, z0: Float, x1: Float, z1: Float, y: Float = 0f) = ground(listOf(V3(x0, y, z0), V3(x1, y, z0), V3(x1, y, z1), V3(x0, y, z1)), rinkPath)
private fun SportCamera.ring(cx: Float, cz: Float, r: Float, n: Int = 40, y: Float = .004f): List<V3> = List(n + 1) { i -> val a = i * 2f * RkPi / n; V3(cx + cos(a) * r, y, cz + sin(a) * r) }

private fun DrawScope.drawRink(c: RinkScene, two: Boolean, ink: TextMeasurer) {
    val cam = c.cam; c.man.set(cam, size); val night = Look.dark; val s = c.shot
    // The arena roof: dark steel with rows of lights, a scoreboard over centre ice.
    val hz = cam.horizon
    drawRect(Brush.verticalGradient(if (night) listOf(Color(0xFF05070F), Color(0xFF10162A), Color(0xFF1C2440)) else listOf(Color(0xFF1C2232), Color(0xFF34405C), Color(0xFF55627F)), 0f, hz.coerceAtLeast(1f)), size = Size(size.width, hz.coerceIn(0f, size.height) + 2f))
    for (row in 0 until 3) for (i in -4..4) { val p = V3(i * 4.5f, 14f, 4f + row * 11f); if (!cam.sees(p, 2f)) continue; val o = cam.at(p); val r = cam.scale(p) * .5f
        drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFF4D8).copy(alpha = if (night) .9f else .7f), Color.Transparent), o, r * 5f), r * 5f, o); drawCircle(Color(0xFFFFFBEF), r, o) }
    // The stands round the rink.
    c.stands.draw(this, cam, c.clock, c.joy, night)
    // Ice, with a soft sheen under the lights.
    cam.flatR(-RkHalf, -6f, RkHalf, RkEndZ)?.let { drawPath(it, if (night) Color(0xFFCFDCEB) else Color(0xFFEAF3FB)) }
    for (i in 0 until 4) cam.flatR(-RkHalf, 4f + i * 7f, RkHalf, 6.2f + i * 7f)?.let { drawPath(it, Color.White.copy(alpha = .18f)) }
    // Lines: the blue line, the red goal line, faceoff circles, the crease.
    cam.flatR(-RkHalf, Rink.GOAL_Z - 17.3f, RkHalf, Rink.GOAL_Z - 17.0f)?.let { drawPath(it, Color(0xFF2F5FC8)) }
    cam.flatR(-RkHalf, Rink.GOAL_Z - .03f, RkHalf, Rink.GOAL_Z + .03f)?.let { drawPath(it, Color(0xFFD9363E)) }
    for (sx in listOf(-6.7f, 6.7f)) {
        val pts = cam.ring(sx, Rink.GOAL_Z - 6f, 4.5f); for (i in 0 until pts.size - 1) cam.line(this, pts[i], pts[i + 1], .05f, Color(0xFFD9363E))
        cam.ground(cam.ring(sx, Rink.GOAL_Z - 6f, .3f, 16), rinkPath)?.let { drawPath(it, Color(0xFFD9363E)) }
    }
    cam.ground(List(21) { i -> val a = RkPi * i / 20f; V3(cos(a) * 1.83f, .003f, Rink.GOAL_Z - sin(a) * 1.83f) }, rinkPath)?.let { drawPath(it, Color(0xFF8FC6F2).copy(alpha = .75f)) }
    // Shadows and scratches.
    val rr = Random(7); for (i in 0 until 40) { val x = (rr.nextFloat() - .5f) * 20f; val z = rr.nextFloat() * 28f; val a = rr.nextFloat() * RkPi; cam.line(this, V3(x, .002f, z), V3(x + cos(a) * 1.4f, .002f, z + sin(a) * 1.4f), .02f, Color(0xFF9FB3C8).copy(alpha = .3f)) }
    // Glass above the end boards.
    run { val a = cam.at(V3(-RkHalf, 1.25f, RkEndZ)); val b = cam.at(V3(RkHalf, 3.2f, RkEndZ)); drawRect(Color(0xFFDDF0FF).copy(alpha = .10f), Offset(min(a.x, b.x), b.y), Size(abs(b.x - a.x), a.y - b.y)); drawLine(Color.White.copy(alpha = .35f), Offset(min(a.x, b.x), b.y), Offset(max(a.x, b.x), b.y), 1.5f * density) }
    // The goal light flashes red after a goal.
    val lampOn = c.clock - c.lamp < 2f && ((c.clock - c.lamp) * 5f).toInt() % 2 == 0
    run { val p = V3(0f, 1.9f, RkEndZ - .1f); val o = cam.at(p); val r = cam.scale(p) * .14f; drawRoundRect(Color(0xFF3A1010), o - Offset(r, r * 1.4f), Size(r * 2, r * 2.4f), CornerRadius(r * .5f)); drawCircle(if (lampOn) Color(0xFFFF3B30) else Color(0xFF6A2020), r * .8f, o)
        if (lampOn) drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFF3B30).copy(alpha = .6f), Color.Transparent), o, r * 12f), r * 12f, o) }

    // Things in depth order: the goal, the goalie, the shooter, the puck.
    val items = ArrayList<Pair<Float, () -> Unit>>()
    items += cam.far(V3(0f, .6f, Rink.GOAL_Z + .5f)) to { drawRinkGoal(cam, c.clock - c.bulge, s) }
    items += cam.far(V3(s.gx, .6f, Rink.GOALIE_Z + .25f)) to { drawRinkGoalie(cam, s, c.goalieKit, ink, night) }
    items += cam.far(V3(s.sx, .9f, s.sz)) to { drawRinkShooter(cam, s, c.shooterKit, c.clock, ink, night, c.holding, c.charge) }
    items += cam.far(V3(s.px, s.py, s.pz)) - .05f to {
        val p = V3(s.px, s.py, s.pz)
        for ((i, q) in c.trail.withIndex()) if (cam.sees(q, .3f)) drawCircle(Color(0xFF1A1E28).copy(alpha = .05f + .2f * i / c.trail.size), cam.scale(q) * .035f, cam.at(q))
        if (cam.sees(p, .2f)) {
            val g = cam.at(V3(s.px, 0f, s.pz)); val r = cam.scale(p) * Rink.PUCK * 2f
            drawOval(Color.Black.copy(alpha = .25f), Offset(g.x - r * 1.3f, g.y - r * .4f), Size(r * 2.6f, r * .8f))
            val o = cam.at(p); drawOval(Color(0xFF15171C), Offset(o.x - r * 1.9f, o.y - r * .7f), Size(r * 3.8f, r * 1.4f)); drawOval(Color(0xFF3A3F4A), Offset(o.x - r * 1.6f, o.y - r * .8f), Size(r * 3.2f, r * .9f))
        }
    }
    items.sortByDescending { it.first }; items.forEach { it.second() }
    c.motes.each { m -> val q = V3(m.x, m.y, if (m.y > .3f) Rink.GOALIE_Z - .2f else c.shot.sz + .5f); if (cam.sees(q, .3f)) drawCircle(m.color.copy(alpha = (1f - m.k) * .9f), max(cam.scale(q) * m.r, 1.2f), cam.at(q)) }

    // Aim: a soft ring on the net where your finger is, swelling as you wind up.
    if (c.humanShoots && c.holding && !s.shot) {
        val p = V3(c.aimX, c.aimY, Rink.GOALIE_Z); val o = cam.at(p); val r = cam.scale(p) * (.22f - .08f * c.charge)
        drawCircle(Color.White.copy(alpha = .85f), r, o, style = Stroke(2.5f * density)); drawCircle(Color(0xFFFFD45E).copy(alpha = .4f), r * .35f, o)
        drawArc(Color(0xFFFFD45E), -90f, 360f * c.charge, false, o - Offset(r * 1.35f, r * 1.35f), Size(r * 2.7f, r * 2.7f), style = Stroke(4f * density, cap = StrokeCap.Round))
    }
    if (c.humanKeeps && !c.humanShoots && c.glove != null && s.moving) { val o = cam.at(V3(s.rx, s.ry, Rink.GOALIE_Z - .2f)); drawCircle(Color.White.copy(alpha = .35f), 14f * density, o, style = Stroke(2f * density)) }
    if (two) { val y = size.height * .62f; drawLine(Color.White.copy(alpha = .25f), Offset(16f * density, y), Offset(size.width - 16f * density, y), 1.5f * density, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f * density, 8f * density))); readableText(ink, "Shooter", Offset(size.width / 2, y + 16f * density), 13f * density, Color.White, alpha = .7f); readableText(ink, "Goalie", Offset(size.width / 2, y - 16f * density), 13f * density, Color.White, alpha = .7f) }
    if (s.moving && !s.shot) {
        val mark = if (c.humanShoots) Offset(c.aimX, c.aimY) else Offset(s.rx, s.ry)
        val x = size.width * .5f
        val base = size.height * .925f
        val span = min(size.width * .72f, size.height * .7f)
        val height = min(size.height * .094f, 48f * density)
        val corner = CornerRadius(height * .3f)
        val pad = Offset(x - span / 2, base - height / 2)
        c.pad = Rect(pad, Size(span, height))
        drawRoundRect(Color(0xE4192845), pad, Size(span, height), corner)
        drawRoundRect(Color(0xFF78DEFC), pad, Size(span, height), corner, style = Stroke(1.3f * density))
        val active = c.holding || (!c.humanShoots && c.glove != null)
        if (active) {
            val target = Offset(x + span * .43f * (mark.x / Rink.POST).coerceIn(-1f, 1f),
                base + height * .36f * (1f - 2f * mark.y / Rink.BAR).coerceIn(-1f, 1f))
            drawLine(Color.White.copy(alpha = .22f), Offset(x, pad.y), Offset(x, pad.y + height), density)
            drawCircle(Color(0xFFFFDD67), height * .115f, target)
            drawCircle(Color.White, height * .19f, target, style = Stroke(1.6f * density))
            val from = cam.at(V3(s.px, s.py, s.pz))
            val to = cam.at(V3(mark.x, mark.y, Rink.GOALIE_Z))
            if (c.humanShoots) for (i in 1..9) {
                val dot = from + (to - from) * (i / 10f)
                drawCircle(Color(0xC5174978), density * (2.9f - i * .13f), dot)
            }
        } else readableText(ink, if (c.humanShoots) "Drag here to aim" else "Move your glove", Offset(x, base),
            min(15f * density, height * .42f), Color.White)
    }
}

private fun DrawScope.drawRinkGoal(cam: SportCamera, bulgeAge: Float, s: RinkShot) {
    val z = Rink.GOAL_Z; val back = z + 1.0f; val p = Rink.POST; val bar = Rink.BAR
    val red = Color(0xFFD9363E); val net = Color.White.copy(alpha = .55f)
    val b = if (bulgeAge in 0f..1.2f) (1f - bulgeAge / 1.2f) * .35f else 0f; val bx = if (b > 0f) s.crossX else 0f; val by = if (b > 0f) s.crossY else .6f
    fun bulge(v: V3): V3 { if (b <= 0f) return v; val d = hypot(v.x - bx, v.y - by); val k = max(0f, 1f - d / .8f); return V3(v.x, v.y, v.z + b * k) }
    // Back frame and net mesh.
    cam.ground(listOf(V3(-p, 0f, z), V3(p, 0f, z), V3(p * .8f, 0f, back), V3(-p * .8f, 0f, back)), rinkPath)?.let { drawPath(it, Color(0xFFDDE6EE)) }
    for (i in 0..10) { val x = -p + 2 * p * i / 10f; val xb = x * .8f; cam.line(this, bulge(V3(x, bar, z)), bulge(V3(xb, .2f, back)), .012f, net); cam.line(this, bulge(V3(xb, .2f, back)), V3(xb, 0f, back), .012f, net) }
    for (j in 0..6) { val y = bar * j / 6f; val k = y / bar; cam.line(this, bulge(V3(-p, y, z + (1f - k) * .8f)), bulge(V3(p, y, z + (1f - k) * .8f)), .012f, net) }
    for (sd in listOf(-1f, 1f)) for (j in 0..5) { val k = j / 5f; cam.line(this, V3(sd * p, bar * (1 - k), z), V3(sd * p * .8f, .2f * (1 - k), back), .012f, net) }
    cam.line(this, V3(-p * .8f, 0f, back), V3(p * .8f, 0f, back), .05f, red)
    cam.line(this, V3(-p, bar, z), V3(-p * .8f, .2f, back), .04f, red); cam.line(this, V3(p, bar, z), V3(p * .8f, .2f, back), .04f, red)
    // Posts and bar.
    cam.line(this, V3(-p, 0f, z), V3(-p, bar, z), .06f, red, StrokeCap.Round); cam.line(this, V3(p, 0f, z), V3(p, bar, z), .06f, red, StrokeCap.Round); cam.line(this, V3(-p, bar, z), V3(p, bar, z), .06f, red, StrokeCap.Round)
    cam.line(this, V3(-p + .02f, bar, z - .01f), V3(p - .02f, bar, z - .01f), .015f, Color.White.copy(alpha = .5f))
}

private fun DrawScope.drawRinkGoalie(cam: SportCamera, s: RinkShot, kit: Kit, ink: TextMeasurer, night: Boolean) {
    val place = V3(s.gx, 0f, Rink.GOALIE_Z + .25f)
    // Facing the shooter (towards -z): local x is the world's -x, local z the world's -z.
    fun local(w: V3) = V3(place.x - w.x, w.y, place.z - w.z)
    val reach = local(V3(s.rx, s.ry.coerceAtLeast(.12f), Rink.GOALIE_Z - .15f))
    val gloveLeft = reach.x < 0f
    val other = if (gloveLeft) V3(.36f, if (s.down) .45f else .62f, .32f) else V3(-.36f, if (s.down) .45f else .62f, .32f)
    val pose = if (s.down) Pose(hip = V3(0f, .44f, -.05f), lean = V3(0f, .5f, .12f), lh = if (gloveLeft) reach else other, rh = if (gloveLeft) other else reach, lf = V3(-.62f, .1f, .12f), rf = V3(.62f, .1f, .12f), nod = -.2f)
        else Pose(hip = V3(0f, .70f, -.12f), lean = V3(0f, .42f, .26f), lh = if (gloveLeft) reach else other, rh = if (gloveLeft) other else reach, lf = V3(-.3f, .07f, .02f), rf = V3(.3f, .07f, .02f), nod = -.2f)
    drawFigure(cam, place, RkPi, pose, kit, ink = ink, dim = if (night) .05f else 0f)
    // Stick from the blocker hand to a wide paddle on the ice.
    val hand = V3(place.x - other.x, other.y, place.z - other.z); val blade = V3(place.x - other.x * .5f, .03f, place.z - .55f)
    cam.line(this, hand, blade, .035f, Color(0xFF3A2A1C)); cam.line(this, blade + V3(-.25f, 0f, 0f), blade + V3(.25f, 0f, 0f), .07f, Color(0xFF2A2A2A))
    // The catching glove, big and bright.
    val g = V3(s.rx, s.ry.coerceAtLeast(.12f), Rink.GOALIE_Z - .15f); if (cam.sees(g, .3f)) { val o = cam.at(g); val r = cam.scale(g) * .14f; drawCircle(Color(0xFFF4F4F6), r, o); drawCircle(kit.shirt, r * .55f, o + Offset(r * .1f, -r * .1f)); drawCircle(Color.White.copy(alpha = .8f), r, o, style = Stroke(r * .12f)) }
}

private fun DrawScope.drawRinkShooter(cam: SportCamera, s: RinkShot, kit: Kit, time: Float, ink: TextMeasurer, night: Boolean, holding: Boolean, charge: Float) {
    val place = V3(s.sx, 0f, s.sz)
    val after = if (s.shot) s.t - s.shotAt else -1f
    val loading = if (holding) charge else if (s.windAt >= 0f) glide(s.t - s.windAt, 0f, .45f) else 0f
    val drive = (s.speed / 6.2f).coerceIn(0f, 1f) * glide(s.t, 0f, .22f)
    val pose = skatePose((s.sz - Rink.START_Z) / 4.3f, drive, s.steer - s.sx, loading, after, time)
    drawFigure(cam, place, 0f, pose, kit, ink = ink, dim = if (night) .05f else 0f)
    // Keep the blade beside the moving puck through the load. It releases
    // from the actual puck position before following the shooting hand.
    val lh = place + pose.v(8)
    val blade = place + stickHeel(after)
    cam.line(this, lh, blade, .032f, Color(0xFF2B2E36))
    cam.line(this, blade, blade + V3(.26f, .01f, .025f), .054f, Color(0xFF1C1E24))
    cam.line(this, lh, lh + (blade - lh) * .18f, .045f, Color.White)
    // A skate has a narrow steel runner under the boot.
    for (ankle in intArrayOf(14, 17)) {
        val boot = place + pose.v(ankle)
        val tip = V3(if (ankle == 14) -.038f else .038f, 0f, .16f)
        val base = boot - V3(0f, .062f, 0f)
        cam.line(this, base - tip * .5f, base + tip, .024f, Color(0xFF425973))
    }
}

internal fun stickHeel(after: Float): V3 {
    val carry = V3(.33f, .026f, .63f)
    val finish = V3(-.56f, 1.03f, 1.31f)
    return carry.to(finish, glide(after, 0f, .18f)).to(carry, glide(after, .39f, .96f))
}

internal fun skatePose(phase: Float, drive: Float, steer: Float, charge: Float, after: Float, time: Float): Pose {
    val a = 2f * RkPi * phase
    val turn = steer.coerceIn(-1f, 1f)
    val shot = glide(after, 0f, .17f) * (1f - glide(after, .39f, .95f))
    val load = charge.coerceIn(0f, 1f) * (1f - glide(after, 0f, .13f))
    val sway = .085f * cos(a) * drive
    fun foot(side: Float): V3 {
        val q = phase + if (side > 0f) 0f else .5f
        val stride = q - kotlin.math.floor(q)
        val push = glide(stride, 0f, .6f)
        val recover = glide(stride, .6f, 1f)
        val extend = (push - recover) * drive
        val up = sin(recover * RkPi) * drive
        val back = if (side > 0f) shot else 0f
        return V3(side * (.15f + .27f * extend), .078f + .146f * up + .09f * back,
            .12f - .38f * extend - .24f * back)
    }
    val left = V3(-.12f + .23f * load - .36f * shot, .94f + .08f * load + .23f * shot, .28f - .14f * load + .2f * shot)
    return Pose(hip = V3(sway + .13f * turn - .068f * shot,
        .755f + .037f * cos(2*a) * drive - .066f * load + .01f * sin(time*3f), -.085f),
        lean = V3(.09f * turn - sway * .4f, .40f, .265f),
        hipTurn = .19f * sin(a) * drive + .18f * load - .33f * shot,
        turn = -.14f * sin(a) * drive + .36f * load - .65f * shot,
        lh = left, rh = left.to(stickHeel(after), .38f), lf = foot(-1f), rf = foot(1f),
        head = turn * .2f, nod = -.16f + .11f * shot)

}

// ==================== GUIDE AND COVER ====================

private fun DrawScope.guideRink() {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(listOf(Color(0xFF1C2232), Color(0xFF34405C)), 0f, h * .38f), size = Size(w, h * .38f))
    drawRect(Color(0xFF2F4A7A), Offset(0f, h * .3f), Size(w, h * .08f))
    drawRect(Color(0xFFEAF3FB), Offset(0f, h * .38f), Size(w, h * .62f))
    drawRect(Color(0xFFD9363E), Offset(0f, h * .52f), Size(w, h * .006f))
    drawArc(Color(0xFF8FC6F2), 0f, 180f, true, Offset(w * .3f, h * .45f), Size(w * .4f, h * .14f))
}
private fun DrawScope.guideGoal(): Pair<Offset, Size> {
    val w = size.width; val h = size.height; val o = Offset(w * .3f, h * .32f); val sz = Size(w * .4f, h * .2f)
    for (i in 0..8) drawLine(Color.White.copy(alpha = .5f), Offset(o.x + sz.width * i / 8f, o.y), Offset(o.x + sz.width * i / 8f, o.y + sz.height), 1.5f)
    for (j in 0..4) drawLine(Color.White.copy(alpha = .5f), Offset(o.x, o.y + sz.height * j / 4f), Offset(o.x + sz.width, o.y + sz.height * j / 4f), 1.5f)
    drawLine(Color(0xFFD9363E), o, o + Offset(0f, sz.height), w * .015f); drawLine(Color(0xFFD9363E), o + Offset(sz.width, 0f), o + Offset(sz.width, sz.height), w * .015f); drawLine(Color(0xFFD9363E), o, o + Offset(sz.width, 0f), w * .015f)
    return o to sz
}

internal val RinkShootoutGuide = listOf(
    GuidePage("Hold where you want to shoot", "Drag on the pad below or aim directly at the net. Your player skates in and winds up.", 3.8f) { t, _ ->
        guideRink(); val (o, sz) = guideGoal(); val w = size.width; val h = size.height
        val tip = Offset(o.x + sz.width * .86f, o.y + sz.height * .2f); val k = glide(t, .2f, 1f)
        val f = Offset(w * .5f, h * .8f) + (tip - Offset(w * .5f, h * .8f)) * k
        if (t > 1f) { drawCircle(Color.White, w * .04f, tip, style = Stroke(3f)); drawArc(Color(0xFFFFD45E), -90f, 360f * min(1f, (t - 1f) / 1.5f), false, tip - Offset(w * .055f, w * .055f), Size(w * .11f, w * .11f), style = Stroke(4f)) }
        drawFinger(f, w * .16f, 1f, t > 1f)
    },
    GuidePage("Let go to shoot", "The longer you hold, the harder the shot, but a hard shot is a little less exact. Shoot before the blue crease.", 3.6f) { t, _ ->
        guideRink(); val (o, sz) = guideGoal(); val w = size.width; val h = size.height; val tip = Offset(o.x + sz.width * .86f, o.y + sz.height * .2f)
        val u = glide(t, .6f, 1.3f); val puck = Offset(w * .5f, h * .78f) + (tip - Offset(w * .5f, h * .78f)) * u
        drawOval(Color(0xFF15171C), Offset(puck.x - w * .025f, puck.y - w * .01f), Size(w * .05f, w * .02f))
        if (t < .6f) drawFinger(tip, w * .16f, 1f, true) else drawFinger(tip + Offset(0f, w * .08f * glide(t, .6f, 1f)), w * .16f, 1f - glide(t, 1f, 1.6f), false)
        if (t > 1.3f) drawCircle(Color(0xFFFF3B30).copy(alpha = .5f), w * .06f, Offset(w * .5f, h * .25f))
    },
    GuidePage("Then keep goal", "Move your glove across the net to block the puck. In solo play, you can also use the pad below.", 3.8f) { t, _ ->
        guideRink(); val (o, sz) = guideGoal(); val w = size.width; val h = size.height
        val target = Offset(o.x + sz.width * .2f, o.y + sz.height * .3f); val g = Offset(w * .5f, o.y + sz.height * .6f) + (target - Offset(w * .5f, o.y + sz.height * .6f)) * glide(t, .3f, 1.2f)
        drawCircle(Color(0xFFF4F4F6), w * .05f, g); drawCircle(RkBlue, w * .028f, g)
        val u = glide(t, 1f, 1.8f); val puck = Offset(w * .5f, h * .85f) + (target - Offset(w * .5f, h * .85f)) * u
        drawOval(Color(0xFF15171C), Offset(puck.x - w * .025f, puck.y - w * .01f), Size(w * .05f, w * .02f))
        drawFinger(g + Offset(0f, w * .02f), w * .16f, 1f, true)
    },
    GuidePage("Most goals wins", "Each side takes the same number of shots. Level after that? One more each until someone scores. Two players share the phone.", 3.6f) { t, _ ->
        guideRink(); guideGoal(); val w = size.width; val h = size.height
        for (i in 0 until 3) { drawCircle(if (i < (t * 1.2f).toInt()) Color(0xFF2BAE66) else Color(0x33000000), w * .04f, Offset(w * (.3f + i * .2f), h * .72f)) }
        for (i in 0 until 3) drawCircle(if (i == 0 && t > 2f) Color(0xFFE0533A) else Color(0x33000000), w * .04f, Offset(w * (.3f + i * .2f), h * .86f))
    }
)

internal fun DrawScope.drawRinkShootoutCover() {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(listOf(Color(0xFF141A2C), Color(0xFF2E3A58)), 0f, h * .45f), size = Size(w, h * .45f))
    for (i in 0 until 5) { val o = Offset(w * (.1f + .2f * i), h * .06f); drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFF4D8).copy(alpha = .8f), Color.Transparent), o, w * .1f), w * .1f, o) }
    for (i in 0 until 14) drawRoundRect(listOf(RkBlue, RkRed, Color(0xFFF3F0E8))[i % 3].copy(alpha = .7f), Offset(i * w / 14f, h * .3f), Size(w / 14f - 2f, h * .1f), CornerRadius(3f))
    drawRect(Color(0xFF2F4A7A), Offset(0f, h * .4f), Size(w, h * .06f))
    drawRect(Brush.verticalGradient(listOf(Color(0xFFDCEAF6), Color(0xFFF4F9FD)), h * .46f, h), Offset(0f, h * .46f), Size(w, h * .54f))
    drawArc(Color(0xFF8FC6F2), 180f, 180f, true, Offset(w * .2f, h * .5f), Size(w * .6f, h * .2f))
    drawRect(Color(0xFFD9363E), Offset(0f, h * .595f), Size(w, h * .008f))
    // Goal.
    val gl = w * .28f; val gr = w * .72f; val gt = h * .4f; val gb = h * .6f
    for (i in 0..8) drawLine(Color.White.copy(alpha = .6f), Offset(gl + (gr - gl) * i / 8f, gt), Offset(gl + (gr - gl) * i / 8f, gb), 2f)
    for (j in 0..4) drawLine(Color.White.copy(alpha = .6f), Offset(gl, gt + (gb - gt) * j / 4f), Offset(gr, gt + (gb - gt) * j / 4f), 2f)
    drawLine(Color(0xFFD9363E), Offset(gl, gb), Offset(gl, gt), w * .02f, StrokeCap.Round); drawLine(Color(0xFFD9363E), Offset(gr, gb), Offset(gr, gt), w * .02f, StrokeCap.Round); drawLine(Color(0xFFD9363E), Offset(gl, gt), Offset(gr, gt), w * .02f, StrokeCap.Round)
    // A puck flying into the top corner with speed lines.
    val p = Offset(w * .66f, h * .46f)
    for (i in 0 until 4) drawLine(Color(0xFF15171C).copy(alpha = .3f - i * .06f), p + Offset(-w * (.06f + i * .06f), h * (.05f + i * .05f)), p + Offset(-w * (.1f + i * .06f), h * (.09f + i * .05f)), w * .012f, StrokeCap.Round)
    drawOval(Color(0xFF15171C), Offset(p.x - w * .04f, p.y - w * .016f), Size(w * .08f, w * .032f))
    // Stick.
    drawLine(Color(0xFF2B2E36), Offset(w * .15f, h * .7f), Offset(w * .38f, h * .95f), w * .03f, StrokeCap.Round); drawLine(Color(0xFF1C1E24), Offset(w * .38f, h * .95f), Offset(w * .5f, h * .95f), w * .04f, StrokeCap.Round)
    for (i in 0 until 6) { val a = i * RkPi / 3f; drawLine(Color(0xFFFFD45E), p + Offset(cos(a) * w * .07f, sin(a) * w * .07f), p + Offset(cos(a) * w * .1f, sin(a) * w * .1f), w * .012f, StrokeCap.Round) }
}
