package com.topgames.ui.games

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Map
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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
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
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

/*
 * Table Tennis Tour: you see the table from just behind your own bat. You slide the bat across and it stays where you leave
 * it; you choose the stroke with a swipe as the ball comes: up for topspin, down for a backspin chop, sideways to place it, long and fast on a high
 * ball for a smash. Four venues, each with its own room, light and rival.
 */

private const val TTPI = PI.toFloat()
private enum class TAct { MAP, SERVE, RALLY, POINT }

private class TourLook(val floor: List<Color>, val wall: List<Color>, val table: Color, val edge: Color, val light: Color, val kit: Kit)
private val TourLooks = listOf(
    TourLook(listOf(Color(0xFF6E6A63), Color(0xFF8C877E)), listOf(Color(0xFF8A7F6E), Color(0xFFA39885)), Color(0xFF2F6B4F), Color(0xFF1E4734), Color(0xFFFFD9A0),
        Kit(Color(0xFFF07A2B), trousers = Color(0xFF2E3340), trim = Color.White, hat = Hat.CAP, hatColour = Color(0xFF2E3340), shorts = true, socks = Color.White, number = 4)),
    TourLook(listOf(Color(0xFFB9824B), Color(0xFFD9A066)), listOf(Color(0xFFE9DFC8), Color(0xFFF4ECD8)), Color(0xFF1F5E8C), Color(0xFF143E5E), Color(0xFFFFF2CF),
        Kit(Color(0xFF8E54D9), trousers = Color(0xFF221A33), trim = Color(0xFFF4E9FF), hat = Hat.NONE, shorts = false, skin = Color(0xFFE2B48C), hair = Color(0xFF5A3420), number = 8)),
    TourLook(listOf(Color(0xFF4E8F3A), Color(0xFF6DB04F)), listOf(Color(0xFF8CC8F0), Color(0xFFD8F0FF)), Color(0xFF3A7E6A), Color(0xFF6F7C78), Color(0xFFFFF6DA),
        Kit(Color(0xFF2FAE58), trousers = Color(0xFF1B2B22), trim = Color(0xFFFFE15A), hat = Hat.NONE, shorts = true, skin = Color(0xFF8A5A3B), socks = Color(0xFFFFE15A), number = 9)),
    TourLook(listOf(Color(0xFF1C3E8E), Color(0xFF2A56B8)), listOf(Color(0xFF070B1E), Color(0xFF141C40)), Color(0xFF1D4FB0), Color(0xFF123372), Color(0xFFDDE9FF),
        Kit(Color(0xFF15161C), trousers = Color(0xFF15161C), trim = Color(0xFFFFC94A), hat = Hat.NONE, shorts = true, skin = Color(0xFFD9A47C), hair = Color(0xFFEDE3D0), socks = Color(0xFFFFC94A), number = 1))
)
private val GarageWatchers = listOf(V3(2.3f, 0f, 5.6f) to Kit(Color(0xFF3A7BD5), trousers = Color(0xFF2B2F3A), hat = Hat.NONE, hair = Color(0xFF3B2416), skin = Color(0xFFE0B08A)))
private val HallWatchers = listOf(
    V3(-3.9f, 0f, 6.6f) to Kit(Color(0xFFE04B4B), trousers = Color(0xFF26304A), hat = Hat.NONE, tall = .72f, skin = Color(0xFFE6B892)),
    V3(-3.2f, 0f, 6.55f) to Kit(Color(0xFF2FAE58), trousers = Color(0xFF26304A), hat = Hat.NONE, tall = .70f, skin = Color(0xFF8A5A3B)),
    V3(-2.5f, 0f, 6.6f) to Kit(Color(0xFFFFC94A), trousers = Color(0xFF26304A), hat = Hat.NONE, tall = .74f, hair = Color(0xFF8A4B22)),
    V3(-1.8f, 0f, 6.55f) to Kit(Color(0xFF2E6FD2), trousers = Color(0xFF26304A), hat = Hat.NONE, tall = .71f, skin = Color(0xFFD9A47C)))
private val ParkWatchers = listOf(
    V3(2.7f, 0f, 6.0f) to Kit(Color(0xFFF2A65A), trousers = Color(0xFF3B4A6B), hat = Hat.SUNHAT, hatColour = Color(0xFFF4E3B5)),
    V3(3.6f, 0f, 6.05f) to Kit(Color(0xFF8E54D9), trousers = Color(0xFF2B2F3A), hat = Hat.NONE, hair = Color(0xFF6B4226), skin = Color(0xFF8A5A3B)))
private val StyleNames = mapOf(TourStyle.SPIN to "Spin", TourStyle.DEFENCE to "Defence", TourStyle.POWER to "Power", TourStyle.ALL to "All-round")
private val StyleColours = mapOf(TourStyle.SPIN to Color(0xFFF07A2B), TourStyle.DEFENCE to Color(0xFF8E54D9), TourStyle.POWER to Color(0xFF2FAE58), TourStyle.ALL to Color(0xFFE0A21A))

/** A stroke asked for before the ball could be met: played when it arrives, if it is not too early. */
private class TourPending(val st: TourStroke, val at: Float, val name: String)

private class TourScene {
    val cam = SportCamera(); val man = CameraMan(V3(0f, 1.55f, -3.3f), V3(0f, .8f, .9f), .9f); var home = true
    var clock = 0f; var rally: TourRally? = null; var since = 0f; var toss = -1f; var tossRest = 0f
    /** Your bat: where it is and its swing (time since it began, -1 none; +1 up, -1 down, 2 smash). */
    var batX = 0f; var batY = TableTour.TOP + .18f; var swingAt = -9f; var swing = 1
    var rivalX = 0f; var rivalGoal = 0f; var rivalSwingAt = -9f; var rivalSwing = 1; var rivalPlan: Float? = null
    var pending: TourPending? = null; var rallyHits = 0; var lastPlayer = ""; var smashWon = false
    var shout = ""; var shoutAt = -9f; var shoutColour = Color.White; var sub = ""
    val trail = ArrayList<V3>(); val marks = ArrayList<Pair<V3, Float>>(); var shake = 0f; var incoming = 0f; var incomingSpin = 0f
    var shape = .6f; var batGoal = 0f
    /** The last point: when it ended and who won it (-1 none yet), your run of points, and the score on the boards. */
    var pointAt = -9f; var pointBy = -1; var streak = 0; var me = 0; var them = 0
}

@Composable
internal fun TableTourGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { TourHall(game, state, store, endless) }
}

@Composable
private fun TourHall(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<TourState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) }
    var now by remember(session) { mutableStateOf(saved ?: TableTour.new(level, if (state.dailyModeActive) currentEpochDay().toInt() else Random.nextInt(1, 1_000_000), endless)) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(); val sparks = remember(session) { Sparks() }
    val scene = remember(session) { TourScene() }; val clock = remember(session) { SportClock() }; val rng = remember(session) { Random(now.seed * 13 + now.points) }
    var act by remember(session) { mutableStateOf(TAct.MAP) }; var mapOnly by remember(session) { mutableStateOf(false) }
    var note by remember(session) { mutableStateOf("") }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    val venue = TableTour.Venues[now.venue]; val look = TourLooks[now.venue]
    val first = now.points == 0 && now.games == 0

    fun noteFor(s: TourState) = if (s.server == 0) "Slide to move your bat, then swipe up to serve" else "${TableTour.Venues[s.venue].rival} serves. Slide under it and swipe up"
    fun startPoint() {
        val c = scene; val s = now; val r = TourRally(s.server); c.rally = r; c.toss = -1f; c.tossRest = .5f; c.since = 0f; c.pending = null; c.rallyHits = 0; c.trail.clear(); c.smashWon = false
        c.rivalPlan = null; c.rivalGoal = if (s.server == 1) -.22f else 0f; act = TAct.SERVE
        if (s.points < 2 && s.games == 0) note = noteFor(s)
    }
    fun ended() {
        val s = now; val w = s.winner; if (w < 0) return
        if (endless) scope.launch {
            cheer = if (w == 0) "Game won!" else "Game to ${TableTour.Venues[s.venue].rival}"; if (w == 0) { store.playEffect(FoleyEffect.SUGAR_WIN); store.updateVaultBestScore(game, s.won + 1) }
            delay(1900); cheer = null; now = TableTour.nextGame(now); mapOnly = false; act = TAct.MAP
        } else { finished = true; scope.launch { delay(900); if (w == 0) store.recordVaultWin(game, 100 + (s.me - s.them) * 25 + level * 10 + s.longest * 3, "Match won!", TableTour.stars(s)) else store.recordVaultLoss(game, "Match lost", "${TableTour.Venues[s.venue].rival} won ${s.them} to ${s.me}. Mix topspin with chops and aim wide") } }
    }
    fun pointTo(r: TourRally) {
        val c = scene; val w = r.winner; val name = TableTour.Venues[now.venue].rival
        now = TableTour.point(now, w, r.hits, w == 0 && c.smashWon); act = TAct.POINT; c.since = 0f; note = ""
        val why = when (r.why) { TourWhy.NET -> "Into the net"; TourWhy.LONG -> "Long"; TourWhy.WIDE -> "Wide"; TourWhy.OWN_SIDE -> "Fault"; TourWhy.DOUBLE, TourWhy.MISSED -> if (w == 0) "Winner" else "Missed" }
        c.streak = if (w == 0) c.streak + 1 else 0; c.pointAt = c.clock; c.pointBy = w; c.me = now.me; c.them = now.them
        c.shout = if (w == 0) "Your point" else "$name's point"; c.sub = if (w == 0 && c.streak >= 3) "$why  ·  ${c.streak} in a row" else why; c.shoutAt = c.clock; c.shoutColour = if (w == 0) Color(0xFFFFD34D) else Color(0xFFFF9C8C)
        if (w == 0) { store.playClip(if (now.venue == 3) "crowd_cheer.wav" else "crowd_clap.wav", gain = if (now.venue == 3) .7f else .35f); store.playClip("chime_bamboo_5.wav", gain = .35f); haptic.performHapticFeedback(HapticFeedbackType.LongPress) } else store.playClip("crowd_ooh.wav", gain = if (now.venue == 3) .5f else .2f)
    }
    /** Your stroke is played now, on the ball where it is. */
    fun hit(st: TourStroke, name: String) {
        val c = scene; val r = c.rally ?: return; val b = r.ball
        // The bat stays where you left it: a ball out of its reach is missed, as in the real game.
        if (!r.waiting && abs(c.batX - b.x) > TableTour.batReach(now.skill)) { c.swingAt = c.clock; c.swing = if (st.spin < 0f) -1 else 1; sparks.say("Too far", c.cam.at(V3(c.batX, c.batY + .25f, -TableTour.MEET)), Color(0xFFFFC2B8)); return }
        // A serve is worked out like any stroke: too hard flies long, too wide goes wide, and a toss struck far from its top wobbles.
        if (r.waiting) { val power = st.power.coerceIn(0f, 1.2f); val miss = ((abs(c.toss - .25f) - .12f) / .25f).coerceIn(0f, 1f)
            TableTour.serve(b, 0, st.aim * TableTour.HW * .85f, .40f + .85f * power, -TableTour.HL * .5f, st.spin.coerceIn(-.8f, .8f), miss, rng) }
        else TableTour.play(b, st, 0, rng)
        r.struck(0); c.rallyHits++; c.swingAt = c.clock; c.swing = if (st.smash) 2 else if (st.spin < 0f) -1 else 1; c.smashWon = st.smash; c.toss = -1f
        c.rivalPlan = TableTour.reach(b, TableTour.MEET, 4f)?.first; c.incoming = hypot(b.vz, b.vx); c.incomingSpin = b.spin
        store.playClip("pong_paddle.wav", gain = .9f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); c.shake = if (st.smash) 1f else .3f
        val at = c.cam.at(V3(b.x, b.y, b.z)); sparks.burst(at, if (st.smash) Color(0xFFFFD34D) else Color.White, if (st.smash) 40f else 18f, if (st.smash) 12 else 5)
        if (name.isNotEmpty() && c.rallyHits > 0) sparks.say(name, at - Offset(0f, 60f), if (st.smash) Color(0xFFFFD34D) else Color.White, st.smash)
        if (r.hits >= 6 && r.hits % 4 == 2) sparks.say("Rally ${r.hits}", Offset(c.cam.w / 2, c.cam.h * .30f), Color(0xFF9EE7FF))
    }
    /** A swipe on the table: what stroke it asks for, and when. */
    fun swipe(d: Offset, seconds: Float, tall: Float) {
        val c = scene; val r = c.rally ?: return; if (act == TAct.MAP || act == TAct.POINT || finished) return
        val up = -d.y / tall; val side = d.x / tall; val len = hypot(up, side); if (len < .035f) return
        val speed = ((len / seconds.coerceAtLeast(.04f) - .5f) / 2.6f).coerceIn(0f, 1f)
        val b = r.ball; val high = b.y > TableTour.TOP + .38f
        val smash = up > 0f && high && speed > .55f && len > .18f && !r.waiting
        val spin = if (up >= 0f) (.3f + .65f * speed).coerceAtMost(.95f) else -(.5f + .45f * speed)
        val aim = (side / (abs(up) + .12f) * .95f).coerceIn(-1.7f, 1.7f)
        val power = (.15f + 1.75f * len + .12f * speed).coerceIn(0f, 1.2f)
        val name = if (smash) "Smash!" else if (up >= 0f) (if (speed > .5f) "Topspin" else "Drive") else "Chop"
        val st = TourStroke(power, aim, spin, smash)
        if (r.canHit(0)) {
            if (r.waiting) { if (c.toss in .08f..1.2f) hit(st, "") else { c.swingAt = c.clock; c.swing = 1 }; return }
            // Met now: early or late by how far the ball is from the best place to meet it.
            val z = b.z; val late = if (z < -TableTour.MEET) (-TableTour.MEET - z) / abs(b.vz).coerceAtLeast(1f) else -((z + TableTour.MEET) / abs(b.vz).coerceAtLeast(1f))
            if (late > .30f || b.y < TableTour.TOP - .12f) { c.swingAt = c.clock; c.swing = 1; return }
            if (late < -.06f && !dropping(b, 0)) { c.pending = TourPending(st, c.clock, name); return }
            hit(st.copy(late = late), name)
        } else if (!r.waiting && r.last == 1) c.pending = TourPending(st, c.clock, name)
        else { c.swingAt = c.clock; c.swing = if (up >= 0f) 1 else -1 }
    }

    LaunchedEffect(session) { if (now.winner >= 0) ended() }

    SportLoop(clock, act != TAct.MAP && !finished) { dt ->
        val c = scene; c.clock += dt; c.since += dt; c.shake = (c.shake - dt * 3f).coerceAtLeast(0f); val r = c.rally ?: return@SportLoop; val b = r.ball; val s = now
        c.marks.removeAll { c.clock - it.second > 1.2f }
        when (act) {
            TAct.SERVE -> {
                if (r.server == 0) {
                    // The toss: up, down, and caught again if you let it fall.
                    if (c.toss < 0f) { c.tossRest -= dt; b.x = c.batX - .08f; b.z = -TableTour.HL - .18f; b.y = TableTour.TOP + .12f; if (c.tossRest <= 0f) { c.toss = 0f; store.playClip("pong_table.wav", gain = .15f) } }
                    else { c.toss += dt; b.y = TableTour.TOP + .12f + 2.4f * c.toss - 4.9f * c.toss * c.toss; if (b.y < TableTour.TOP + .02f) { c.toss = -1f; c.tossRest = .6f } }
                } else {
                    val k = s.skill; c.rivalGoal = -.25f
                    if (c.toss < 0f) { b.x = c.rivalX + .08f; b.z = TableTour.HL + .18f; b.y = TableTour.TOP + .12f; if (c.since > 1.1f) c.toss = 0f }
                    else { c.toss += dt; b.y = TableTour.TOP + .12f + 2.2f * c.toss - 4.9f * c.toss * c.toss
                        if (c.toss > .32f) { val spin = if (rng.nextBoolean()) .6f else -.6f; TableTour.serve(b, 1, (rng.nextFloat() * 2f - 1f) * TableTour.HW * (.4f + .4f * k), -(.55f + .6f * rng.nextFloat()), TableTour.HL * .5f, spin * (.4f + .6f * k), .3f * (1f - k), rng)
                            r.struck(1); c.rivalSwingAt = c.clock; c.rivalSwing = 1; store.playClip("pong_paddle.wav", gain = .7f); c.toss = -1f; act = TAct.RALLY } }
                }
                if (!r.waiting) act = TAct.RALLY
            }
            TAct.RALLY -> {
                val e = r.step(dt)
                if (e == 1) { store.playClip("pong_table.wav", gain = .8f); c.marks += V3(b.x, TableTour.TOP + .002f, b.z) to c.clock }
                if (e == 2) { store.playClip("pong_net.wav"); c.shake = .5f }
                if (e == 3) store.playClip("pong_table.wav", gain = .35f)
                if (c.trail.isEmpty() || (c.trail.last() - V3(b.x, b.y, b.z)).length > .07f) { c.trail += V3(b.x, b.y, b.z); if (c.trail.size > 12) c.trail.removeAt(0) }
                // A stroke asked for early is played as the ball arrives.
                c.pending?.let { p -> if (c.clock - p.at > .55f) { c.pending = null; c.swingAt = c.clock; c.swing = if (p.st.spin < 0f) -1 else 1 }
                    else if (r.canHit(0) && (b.z <= -TableTour.MEET + .05f || dropping(b, 0))) { c.pending = null; hit(p.st.copy(late = -(c.clock - p.at) * .5f), p.name) } }
                // The rival: moves to where the ball will be met, and strikes it there, in its own style.
                if (r.last == 0 && r.winner < 0) { val plan = c.rivalPlan; if (plan != null) c.rivalGoal = plan }
                if (r.canHit(1) && ((b.z >= TableTour.MEET - .05f && b.vz > 0f) || dropping(b, 1))) {
                    val reachable = abs(c.rivalX - b.x) < .55f + .25f * s.skill
                    if (reachable && b.y > TableTour.TOP - .15f) {
                        val (kind, st) = TableTour.rival(b, s, c.incoming, c.incomingSpin, rng); TableTour.play(b, st, 1, rng); r.struck(1); c.rivalSwingAt = c.clock; c.rivalSwing = if (st.smash) 2 else if (st.spin < 0f) -1 else 1
                        store.playClip("pong_paddle.wav", gain = .75f); c.incoming = 0f; if (st.smash || kind == "Chop") sparks.say(kind, c.cam.at(V3(b.x, b.y + .3f, b.z)), Color(0xFFE6ECFF))
                    } else { c.rivalSwingAt = c.clock; c.rivalSwing = 1 }
                }
                if (r.let) { c.shout = "Let"; c.sub = "Serve again"; c.shoutAt = c.clock; c.shoutColour = Color.White; act = TAct.POINT; c.since = 0f }
                else if (r.winner >= 0) pointTo(r)
            }
            TAct.POINT -> { r.step(dt); if (c.since > 1.5f && c.since < 90f) { c.since = 100f; if (now.winner >= 0) ended() else startPoint() } }
            TAct.MAP -> {}
        }
        // Your bat glides to where your finger put it and stays there; the rival walks to the ball.
        c.batX += (c.batGoal - c.batX) * min(1f, dt * 20f); c.batY += ((if (r.last == 1 && b.z < 0f) b.y.coerceIn(TableTour.TOP, TableTour.TOP + .6f) else TableTour.TOP + .18f) - c.batY) * min(1f, dt * 8f)
        val speed = 2.2f + 3.2f * s.skill; val dx = c.rivalGoal - c.rivalX; c.rivalX += sign(dx) * min(abs(dx), speed * dt)
        filmTour(c, dt)
    }

    SportTable(
        top = { m, _ ->
            val s = now; val v = TableTour.Venues[s.venue]
            val title = (if (endless) "Endless game ${s.games + 1}" else if (s.level <= TableTour.TOUR) "Match ${s.level} of ${TableTour.TOUR}" else "Circuit level ${s.level}") + "  ·  ${v.name}"
            DuoCard(m, title, Side("You", "${s.me}", s.server == 0 && s.winner < 0, Color(0xFFE23B4E)), Side(v.rival, "${s.them}", s.server == 1 && s.winner < 0, StyleColours[v.style]!!))
        },
        tools = { m, wide ->
            ToolGrid(m, wide, { ToolTile(it, Icons.Rounded.Map, "Tour", ready = act != TAct.MAP) { if (act == TAct.MAP) return@ToolTile; store.playTap(); mapOnly = true; act = TAct.MAP } },
                { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) })
        }, slim = .56f, broad = 1.9f
    ) { _ ->
        Box(Modifier.fillMaxSize().sportFrame()) {
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Table tennis at ${venue.name} against ${venue.rival}. You ${now.me}, ${venue.rival} ${now.them}. Slide to move your bat, swipe up to hit with topspin, down to chop." }.pointerInput(session) {
                awaitEachGesture {
                    val down = awaitFirstDown(); down.consume(); val pts = ArrayList<Pair<Long, Offset>>(); pts += down.uptimeMillis to down.position
                    // Sliding moves the bat across, by as much as the finger moves; it stays wherever it is left.
                    val goals = ArrayDeque<Pair<Long, Float>>(); goals.addLast(down.uptimeMillis to scene.batGoal); var lastX = down.position.x
                    while (true) {
                        val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume()
                        if (ch.pressed) {
                            val c = scene; val perMetre = c.cam.scale(V3(c.batX, TableTour.TOP, -TableTour.MEET)).coerceAtLeast(1f)
                            if (act != TAct.MAP && !finished) c.batGoal = (c.batGoal + (ch.position.x - lastX) / perMetre * 1.15f).coerceIn(-1.15f, 1.15f)
                            lastX = ch.position.x; pts += ch.uptimeMillis to ch.position; goals.addLast(ch.uptimeMillis to c.batGoal); while (goals.size > 60) goals.removeFirst()
                        } else {
                            // A lifting finger rolls a little: the bat keeps where it was a moment before.
                            val lift = ch.uptimeMillis; goals.lastOrNull { lift - it.first >= 60 }?.let { scene.batGoal = it.second }
                            pts += ch.uptimeMillis to ch.position; break
                        }
                    }
                    // The stroke is the quick part at the end of the gesture; a slow slide only moves the bat.
                    val endT = pts.last().first; val keep = pts.lastOrNull { endT - it.first >= 35 }?.takeIf { (pts.last().second - it.second).getDistance() < 14.dp.toPx() && pts.size > 3 } ?: pts.last()
                    val from = pts.firstOrNull { keep.first - it.first <= 260 } ?: pts.first(); val secs = (keep.first - from.first) / 1000f; val d = keep.second - from.second
                    if (d.getDistance() / size.height / secs.coerceAtLeast(.04f) > .45f) swipe(d, secs, size.height.toFloat())
                }
            }) {
                clock.frame; val c = scene; c.shape = size.width / size.height; c.me = now.me; c.them = now.them
                if (c.home) { c.home = false; val (e, t, z) = tourView(c); c.man.jump(e, t, z) }; c.man.set(c.cam, size)
                val sh = c.shake * c.shake * 5.dp.toPx(); withTransform({ translate(sin(c.clock * 70f) * sh, cos(c.clock * 63f) * sh * .6f) }) { drawTour(c, look, now.venue, ink) }
                drawPointFx(c, ink)
                drawShout(ink, c.shout, c.clock - c.shoutAt, Offset(size.width / 2, size.height * .20f), min(size.width * .12f, size.height * .09f), c.shoutColour)
                val st = c.clock - c.shoutAt; if (c.sub.isNotEmpty() && st in .15f..1.5f) { val m = ink.measure(c.sub, TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Black)); drawReadable(m, Offset(size.width / 2 - m.size.width / 2, size.height * .20f + min(size.width * .12f, size.height * .09f) * .7f), Color.White.copy(alpha = 1f - glide(st, 1.2f, 1.5f))) }
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer); if (cheer == null && act != TAct.MAP) NotePill(note, Alignment.BottomCenter)
            TourMap(act == TAct.MAP, now, mapOnly) {
                store.playTap()
                if (mapOnly) { mapOnly = false; act = if (scene.rally == null) TAct.SERVE else if (scene.rally!!.waiting) TAct.SERVE else TAct.RALLY; if (scene.rally == null) startPoint() }
                else { scene.home = true; startPoint(); note = noteFor(now).let { if (first) it else "" }.ifEmpty { TableTour.Venues[now.venue].line } }
            }
        }
    }
}

/** A short ball about to bounce a second time on side [who]'s half: it must be met now, wherever it is. */
private fun dropping(b: TourBall, who: Int) = b.vy < 0f && b.y < TableTour.TOP + .10f && (if (who == 0) b.z < 0f else b.z > 0f)

// ==================== CAMERA ====================

private fun tourView(c: TourScene): Triple<V3, V3, Float> {
    // Winning a point gives the camera a small eager push in, and it settles back.
    val k = c.clock - c.pointAt; val punch = if (c.pointBy == 0 && k in 0f..1f) sin(glide(k, 0f, 1f) * TTPI) * .045f else 0f
    return Triple(V3(c.batX * .30f, 1.52f, -3.35f), V3(c.batX * .12f, .78f, .95f), (c.shape * 1.32f).coerceIn(.62f, 1.75f) * (1f + punch))
}
private fun filmTour(c: TourScene, dt: Float) { val (e, t, z) = tourView(c); c.man.follow(e, t, z, dt, 3f) }

// ==================== DRAWING ====================

private val tourPath = Path()
private fun DrawScope.quad(cam: SportCamera, a: V3, b: V3, cc: V3, d: V3, paint: (Path) -> Unit) { cam.ground(listOf(a, b, cc, d), tourPath)?.let(paint) }

private fun DrawScope.drawTour(c: TourScene, look: TourLook, venue: Int, ink: TextMeasurer) {
    val cam = c.cam; val t = c.clock
    drawRoom(c, cam, look, venue, t, ink)
    // The rival stands beyond the far end: drawn first, so the table hides its legs.
    drawRival(c, cam, look, t, ink)
    drawTourTable(cam, look)
    val r = c.rally; val b = r?.ball
    val ballFar = b != null && b.z > 0f
    // The ball beyond the net, the net, then the near ball and your bat.
    if (b != null && ballFar) drawTourBall(c, cam, b)
    drawTourNet(cam)
    for ((p, at) in c.marks) { val k = (t - at) / 1.2f; val o = cam.at(p); val s = cam.scale(p) * .05f * (1f + 2f * k); drawOval(Color.White.copy(alpha = .5f * (1f - k)), o - Offset(s, s * .35f), Size(s * 2, s * .7f), style = Stroke(2.dp.toPx())) }
    if (b != null && !ballFar) drawTourBall(c, cam, b)
    drawBat(c, cam)
}

private fun DrawScope.drawRoom(c: TourScene, cam: SportCamera, look: TourLook, venue: Int, t: Float, ink: TextMeasurer) {
    val back = 7.5f; val near = -6f; val side = 6.5f; val tall = 5f
    drawRect(Brush.verticalGradient(look.wall)); val hz = cam.horizon
    when (venue) {
        2 -> { // The park: sky, sun, clouds, trees.
            drawRect(Brush.verticalGradient(listOf(Color(0xFF5DAEEA), Color(0xFFBFE4FA), Color(0xFFF2F8E6)), 0f, hz.coerceAtLeast(1f)))
            val sun = Offset(size.width * .78f, hz - size.height * .28f); drawCircle(SafeBrush.radialGradient(listOf(Color(0xCCFFF6D0), Color(0x00FFF6D0)), sun, size.width * .3f), size.width * .3f, sun); drawCircle(Color(0xFFFFF8E1), size.width * .05f, sun)
            for (i in 0..4) { val x = ((i * .27f + t * .006f * (1 + i % 2)) % 1.3f - .15f) * size.width; val y = hz - size.height * (.18f + .05f * (i % 3)); val w = size.width * (.12f + .03f * (i % 2)); for (j in 0..3) drawCircle(Color.White.copy(alpha = .85f), w * (.32f + .1f * (j % 2)), Offset(x + w * (j - 1.5f) * .42f, y - (if (j % 3 == 1) w * .14f else 0f))) }
            drawRect(Brush.verticalGradient(look.floor, hz, size.height), Offset(0f, hz), Size(size.width, (size.height - hz).coerceAtLeast(1f)))
            // Two soft ranges of hills in the haze, then birds drifting over.
            for (layer in 0..1) { val hill = Path(); hill.moveTo(0f, hz); val hh = size.height * (.12f - .035f * layer); var x = 0f
                while (x <= size.width + 1f) { hill.lineTo(x, hz - hh * (.55f + .45f * sin(x / size.width * TTPI * (1.4f + .9f * layer) + layer * 2.2f))); x += size.width / 28f }
                hill.lineTo(size.width, hz); hill.close(); drawPath(hill, if (layer == 0) Color(0xFFA9CDB8) else Color(0xFF7FB08E)) }
            for (i in 0..3) { val bx = ((t * .025f + i * .29f) % 1.3f - .15f) * size.width; val by = hz - size.height * (.17f + .035f * i) + sin(t * 1.7f + i) * 6f; val bs = min(size.width, size.height) * (.016f - .002f * i); val flap = sin(t * 7f + i * 1.3f) * .7f
                val wing = Path().apply { moveTo(bx - bs, by - bs * flap); quadraticTo(bx - bs * .4f, by - bs * .3f, bx, by); quadraticTo(bx + bs * .4f, by - bs * .3f, bx + bs, by - bs * flap) }; drawPath(wing, Color(0xFF3A4652), style = Stroke(max(1.5f, bs * .18f), cap = StrokeCap.Round)) }
            for (i in 0..14) { val x = size.width * (i / 13f) + sin(i * 2.3f) * 18f; val h = size.height * (.09f + .05f * ((i * 7) % 4) / 3f); val sway = sin(t * .8f + i) * 3f
                drawRect(Color(0xFF5B3E2A), Offset(x - 4f, hz - h * .45f), Size(8f, h * .45f)); for (j in 0..2) drawCircle(listOf(Color(0xFF2E6B3A), Color(0xFF3D8A47), Color(0xFF24562F))[(i + j) % 3], h * (.30f - .05f * j), Offset(x + sway + (j - 1) * h * .18f, hz - h * (.55f + .18f * j))) }
            drawRect(Color(0xFF3E7D34), Offset(0f, hz - 6f), Size(size.width, 12f))
        }
        3 -> { // The arena: dark stands, a crowd, lights sweeping.
            drawRect(Brush.verticalGradient(listOf(Color(0xFF03050F), Color(0xFF0E1534)), 0f, hz.coerceAtLeast(1f)))
        }
    }
    // Walls of the room (not in the park), the floor, and what makes each place itself.
    if (venue != 2) {
        quad(cam, V3(-side, 0f, back), V3(side, 0f, back), V3(side, tall, back), V3(-side, tall, back)) { drawPath(it, Brush.verticalGradient(if (venue == 3) listOf(Color(0xFF0E1534), Color(0xFF1A2550)) else look.wall.reversed())) }
        for (s in listOf(-side, side)) quad(cam, V3(s, 0f, near), V3(s, 0f, back), V3(s, tall, back), V3(s, tall, near)) { drawPath(it, (if (venue == 3) Color(0xFF0B1230) else look.wall[0]).lit(-.08f)) }
    }
    quad(cam, V3(-side, 0f, near), V3(side, 0f, near), V3(side, 0f, back), V3(-side, 0f, back)) { drawPath(it, Brush.verticalGradient(look.floor, cam.horizon, size.height)) }
    when (venue) {
        0 -> { // Garage: block wall, a roller door, a pegboard with tools, a bulb on a wire.
            for (row in 0 until 14) { val y = row * .36f; cam.line(this, V3(-side, y, back - .01f), V3(side, y, back - .01f), .012f, Color.Black.copy(alpha = .16f)); for (i in 0 until 16) { val x = -side + i * .82f + (row % 2) * .41f; cam.line(this, V3(x, y, back - .01f), V3(x, y + .36f, back - .01f), .012f, Color.Black.copy(alpha = .12f)) } }
            quad(cam, V3(-2.2f, 0f, back - .02f), V3(2.2f, 0f, back - .02f), V3(2.2f, 2.6f, back - .02f), V3(-2.2f, 2.6f, back - .02f)) { drawPath(it, Brush.verticalGradient(listOf(Color(0xFFB9BDC2), Color(0xFF8E9298)))) }
            for (i in 0..12) { val y = .2f * i; cam.line(this, V3(-2.2f, y, back - .03f), V3(2.2f, y, back - .03f), .02f, Color(0xFF6B6F75)) }
            quad(cam, V3(side - .02f, .9f, 1f), V3(side - .02f, .9f, 4f), V3(side - .02f, 2.3f, 4f), V3(side - .02f, 2.3f, 1f)) { drawPath(it, Color(0xFFB08A5A)) }
            for (i in 0 until 6) for (j in 0 until 3) { val p = V3(side - .03f, 1.1f + j * .4f, 1.3f + i * .5f); if (cam.sees(p, .5f)) drawCircle(Color(0xFF7A5C38), max(1f, cam.scale(p) * .02f), cam.at(p)) }
            for ((i, col) in listOf(Color(0xFFD23C2E), Color(0xFF2E6FD2), Color(0xFFE6B422)).withIndex()) cam.line(this, V3(side - .05f, 1.25f + .3f * i, 1.6f + i * 1f), V3(side - .05f, 1.75f + .2f * i, 1.7f + i * 1f), .06f, col, StrokeCap.Round)
            quad(cam, V3(-side + .02f, 1.4f, 2f), V3(-side + .02f, 1.4f, 5f), V3(-side + .02f, 1.46f, 5f), V3(-side + .02f, 1.46f, 2f)) { drawPath(it, Color(0xFF5A4632)) }
            for (i in 0 until 5) { val p = V3(-side + .2f, 1.6f, 2.3f + i * .6f); val o = cam.at(p); val s = cam.scale(p) * .14f; drawRoundRect(listOf(Color(0xFFC0392B), Color(0xFF2980B9), Color(0xFF27AE60), Color(0xFFF1C40F), Color(0xFF8E44AD))[i], o - Offset(s * .6f, s), Size(s * 1.2f, s * 1.6f), CornerRadius(s * .2f)) }
            val swing = sin(t * .9f) * .08f; val bulb = V3(swing, 2.55f, .2f); val o = cam.at(bulb); cam.line(this, V3(0f, 3.4f, .2f), bulb, .01f, Color(0xFF222222))
            drawCircle(SafeBrush.radialGradient(listOf(Color(0x99FFD9A0), Color(0x00FFD9A0)), o, size.width * .45f), size.width * .45f, o); drawCircle(Color(0xFFFFF4D6), max(3f, cam.scale(bulb) * .06f), o)
            for (p in listOf(V3(-1.5f, 0f, 3f), V3(2.4f, 0f, -1f))) { val g = cam.at(p); val s = cam.scale(p) * .7f; drawOval(Color.Black.copy(alpha = .10f), g - Offset(s, s * .3f), Size(s * 2, s * .6f)) }
            // A pool of bulb light on the floor, a workbench with a radio, cardboard boxes, the chalked-up score and a friend watching.
            cam.at(V3(0f, 0f, .4f)).let { g -> val s = cam.scale(V3(0f, 0f, .4f)) * 2.4f; drawOval(SafeBrush.radialGradient(listOf(Color(0x40FFD9A0), Color.Transparent), g, s), g - Offset(s, s * .35f), Size(s * 2, s * .7f)) }
            val bz = back - .65f
            quad(cam, V3(-4.9f, .92f, bz), V3(-2.5f, .92f, bz), V3(-2.5f, .92f, back - .02f), V3(-4.9f, .92f, back - .02f)) { drawPath(it, Color(0xFFA27A4C)) }
            quad(cam, V3(-4.9f, .78f, bz), V3(-2.5f, .78f, bz), V3(-2.5f, .92f, bz), V3(-4.9f, .92f, bz)) { drawPath(it, Color(0xFF7A5634)) }
            for (x in listOf(-4.8f, -2.6f)) cam.line(this, V3(x, 0f, bz + .05f), V3(x, .78f, bz + .05f), .07f, Color(0xFF5E4128))
            quad(cam, V3(-4.4f, .92f, bz + .25f), V3(-3.9f, .92f, bz + .25f), V3(-3.9f, 1.22f, bz + .25f), V3(-4.4f, 1.22f, bz + .25f)) { drawPath(it, Color(0xFFB23A2E)) }
            cam.at(V3(-4.15f, 1.07f, bz + .24f)).let { o -> val r = max(1.5f, cam.scale(V3(-4.15f, 1.07f, bz)) * .09f); drawCircle(Color(0xFF2A1A16), r, o); drawCircle(Color(0xFF5A3A30), r * .5f, o) }
            cam.line(this, V3(-3.95f, 1.22f, bz + .25f), V3(-3.75f, 1.55f, bz + .25f), .012f, Color(0xFF333333))
            for ((i, bx) in listOf(Triple(3.0f, 0f, .62f), Triple(3.7f, 0f, .55f), Triple(3.25f, .55f, .5f)).withIndex()) { val (x0, y0, e) = bx; val zf = back - .9f + i * .05f
                quad(cam, V3(x0, y0 + e, zf), V3(x0 + e, y0 + e, zf), V3(x0 + e, y0 + e, zf + e), V3(x0, y0 + e, zf + e)) { drawPath(it, Color(0xFFD8B07A)) }
                quad(cam, V3(x0, y0, zf), V3(x0 + e, y0, zf), V3(x0 + e, y0 + e, zf), V3(x0, y0 + e, zf)) { drawPath(it, Color(0xFFC09060).lit(-.04f * i)) }
                cam.line(this, V3(x0 + e / 2, y0 + e * .55f, zf - .005f), V3(x0 + e / 2, y0 + e, zf - .005f), .06f, Color(0xFFE6CFA0)) }
            drawScoreBoard(c, cam, V3(-2.95f, 1.5f, back - .04f), 0, ink, 0f, Color(0xFF8A6A44))
            for (i in 0 until 14) { val ph = (t * .04f + i * .137f) % 1f; val p = V3(sin(t * .3f + i * 1.9f) * 1.1f, .9f + ph * 1.9f, .4f + cos(i * 2.7f) * 1.3f); if (cam.sees(p, .5f)) drawCircle(Color(0xFFFFF0C8).copy(alpha = .35f * sin(ph * TTPI)), max(1.2f, cam.scale(p) * .008f), cam.at(p)) }
            drawWatchers(c, cam, t, GarageWatchers)
        }
        1 -> { // School hall: wooden floor, court lines, wall bars, high windows with light.
            for (i in 0 until 40) { val x = -side + i * .33f; cam.line(this, V3(x, .001f, near), V3(x, .001f, back), .006f, Color(0xFF8A5A2E).copy(alpha = .35f)) }
            for ((col, w) in listOf(Color(0xFFE04B4B) to 4.2f, Color(0xFF2E6FD2) to 5.4f)) { cam.line(this, V3(-w, .002f, -4.5f), V3(-w, .002f, 6.5f), .04f, col); cam.line(this, V3(w, .002f, -4.5f), V3(w, .002f, 6.5f), .04f, col); cam.line(this, V3(-w, .002f, 6.5f), V3(w, .002f, 6.5f), .04f, col) }
            for (i in 0 until 6) { val x = -side + .02f; for (j in 0 until 9) cam.line(this, V3(x, .3f + j * .28f, -1f + i * 1.1f), V3(x, .3f + j * .28f, -.5f + i * 1.1f), .025f, Color(0xFFB98A52)); cam.line(this, V3(x, 0f, -1f + i * 1.1f), V3(x, 2.8f, -1f + i * 1.1f), .04f, Color(0xFF9C6E3E)); cam.line(this, V3(x, 0f, -.5f + i * 1.1f), V3(x, 2.8f, -.5f + i * 1.1f), .04f, Color(0xFF9C6E3E)) }
            for (i in 0 until 4) { val x0 = -4.8f + i * 2.6f; quad(cam, V3(x0, 3.1f, back - .02f), V3(x0 + 1.7f, 3.1f, back - .02f), V3(x0 + 1.7f, 4.4f, back - .02f), V3(x0, 4.4f, back - .02f)) { drawPath(it, Brush.verticalGradient(listOf(Color(0xFFEAF6FF), Color(0xFFB7D9F2)))) }
                cam.line(this, V3(x0 + .85f, 3.1f, back - .03f), V3(x0 + .85f, 4.4f, back - .03f), .03f, Color(0xFFDDD2BA))
                quad(cam, V3(x0, 4.4f, back - .02f), V3(x0 + 1.7f, 4.4f, back - .02f), V3(x0 + 2.6f + .6f * sin(t * .2f), 0f, back - 5f), V3(x0 + .9f + .6f * sin(t * .2f), 0f, back - 5f)) { drawPath(it, Color(0x14FFFBE6)) } }
            quad(cam, V3(-1.6f, 2.35f, back - .03f), V3(1.6f, 2.35f, back - .03f), V3(1.6f, 2.85f, back - .03f), V3(-1.6f, 2.85f, back - .03f)) { drawPath(it, Color(0xFF2E6FD2)) }
            val o = cam.at(V3(0f, 2.6f, back - .04f)); val m = ink.measure("SPORTS DAY", TextStyle(fontSize = (cam.scale(V3(0f, 2.6f, back)) * .28f / density).sp, fontWeight = FontWeight.Black, color = Color.White, letterSpacing = 2.sp)); drawText(m, topLeft = o - Offset(m.size.width / 2f, m.size.height / 2f))
            val hoop = V3(3.4f, 3.05f, back - .4f); cam.line(this, V3(3.4f, 3.0f, back - .02f), V3(3.4f, 3.9f, back - .02f), .9f, Color.White.copy(alpha = .9f)); val ho = cam.at(hoop); val hs = cam.scale(hoop) * .23f; drawOval(Color(0xFFE8642A), ho - Offset(hs, hs * .25f), Size(hs * 2, hs * .5f), style = Stroke(max(1.5f, hs * .1f)))
            // Bunting across the hall, a stack of gym mats, a bench of children watching, and a flip scoreboard.
            for ((n, bzz) in listOf(6.6f, 4.6f).withIndex()) { val y0 = 3.9f - .35f * n; val sway = sin(t * .9f + n) * .04f
                fun at(x: Float) = V3(x, y0 - .45f * (1f - (x / side) * (x / side)), bzz)
                for (i in 0 until 26) { val x0 = -side + i * (2 * side / 26f); val x1 = x0 + 2 * side / 26f; val a = at(x0); val b = at(x1); cam.line(this, a, b, .015f, Color(0xFF6B5A44))
                    val tip = V3((x0 + x1) / 2 + sway, (a.y + b.y) / 2 - .28f, bzz); if (!cam.sees(tip, .5f)) continue
                    val pa = cam.at(V3(x0 + .03f, a.y, bzz)); val pb = cam.at(V3(x1 - .03f, b.y, bzz)); val pt = cam.at(tip)
                    drawPath(Path().apply { moveTo(pa.x, pa.y); lineTo(pb.x, pb.y); lineTo(pt.x, pt.y); close() }, listOf(Color(0xFFE04B4B), Color(0xFFFFC94A), Color(0xFF2E6FD2), Color(0xFF2FAE58), Color.White)[(i + n) % 5]) } }
            for (j in 0..2) { val y0 = j * .16f; quad(cam, V3(3.2f, y0 + .16f, 6.0f), V3(4.7f, y0 + .16f, 6.0f), V3(4.7f, y0 + .16f, 7.3f), V3(3.2f, y0 + .16f, 7.3f)) { drawPath(it, Color(0xFF4F86D9).lit(.08f * j)) }
                quad(cam, V3(3.2f, y0, 6.0f), V3(4.7f, y0, 6.0f), V3(4.7f, y0 + .16f, 6.0f), V3(3.2f, y0 + .16f, 6.0f)) { drawPath(it, Color(0xFF2F5FAE).lit(.06f * j)) } }
            quad(cam, V3(-4.4f, .40f, 6.85f), V3(-1.2f, .40f, 6.85f), V3(-1.2f, .40f, 7.25f), V3(-4.4f, .40f, 7.25f)) { drawPath(it, Color(0xFFC79A60)) }
            quad(cam, V3(-4.4f, .32f, 6.85f), V3(-1.2f, .32f, 6.85f), V3(-1.2f, .40f, 6.85f), V3(-4.4f, .40f, 6.85f)) { drawPath(it, Color(0xFF9C7444)) }
            drawWatchers(c, cam, t, HallWatchers)
            drawScoreBoard(c, cam, V3(2.5f, 0f, 5.3f), 1, ink, .62f, Color(0xFF2E6FD2))
        }
        2 -> { // The park: grass stripes and a paved square under the table.
            for (i in 0 until 12) if (i % 2 == 0) quad(cam, V3(-side, 0f, near + i * 1.13f), V3(side, 0f, near + i * 1.13f), V3(side, 0f, near + (i + 1) * 1.13f), V3(-side, 0f, near + (i + 1) * 1.13f)) { drawPath(it, Color.White.copy(alpha = .07f)) }
            quad(cam, V3(-2.2f, .001f, -3.2f), V3(2.2f, .001f, -3.2f), V3(2.2f, .001f, 3.4f), V3(-2.2f, .001f, 3.4f)) { drawPath(it, Color(0xFFB9B4A8)) }
            for (i in 0..11) cam.line(this, V3(-2.2f, .002f, -3.2f + i * .55f), V3(2.2f, .002f, -3.2f + i * .55f), .015f, Color(0xFF8F8A7E))
            for (i in 0..8) cam.line(this, V3(-2.2f + i * .55f, .002f, -3.2f), V3(-2.2f + i * .55f, .002f, 3.4f), .015f, Color(0xFF8F8A7E))
            for (i in 0 until 7) { val ph = (t * .05f + i * .17f) % 1f; val p = V3(-3f + i * 1f + sin(t + i) * .4f, 3.2f - ph * 3.2f, 1f + i * .4f); if (cam.sees(p, .5f)) { val o = cam.at(p); val s = max(2f, cam.scale(p) * .05f); rotate(t * 90f + i * 40f, o) { drawOval(listOf(Color(0xFFE59A2E), Color(0xFFC4572A), Color(0xFF8DB03A))[i % 3], o - Offset(s, s * .5f), Size(s * 2, s)) } } }
            // Flower beds by the paving, a lamp post, a bench with people watching, and a flip scoreboard on its stand.
            for (sx in listOf(-2.5f, 2.5f)) { quad(cam, V3(sx - .22f, .002f, -2f), V3(sx + .22f, .002f, -2f), V3(sx + .22f, .002f, 3.4f), V3(sx - .22f, .002f, 3.4f)) { drawPath(it, Color(0xFF5A3E2A)) }
                for (i in 0 until 14) { val p = V3(sx + ((i * 7) % 5 - 2) * .07f, .10f + .03f * sin(t * 1.5f + i), -1.8f + i * .38f); if (!cam.sees(p, .5f)) continue; val o = cam.at(p); val r = max(1.5f, cam.scale(p) * .06f)
                    drawLine(Color(0xFF3E7D34), o, cam.at(V3(p.x, 0f, p.z)), max(1f, r * .3f)); drawCircle(listOf(Color(0xFFFF6F91), Color(0xFFFFD34D), Color(0xFFB98CFF), Color.White)[i % 4], r, o); drawCircle(Color(0xFFFFF2A8), r * .38f, o) } }
            cam.line(this, V3(-3.6f, 0f, 4.2f), V3(-3.6f, 3.1f, 4.2f), .08f, Color(0xFF2C3E36)); cam.line(this, V3(-3.6f, 3.1f, 4.2f), V3(-3.25f, 3.1f, 4.2f), .05f, Color(0xFF2C3E36))
            cam.at(V3(-3.25f, 2.98f, 4.2f)).let { o -> val r = max(2f, cam.scale(V3(-3.25f, 2.98f, 4.2f)) * .13f); drawCircle(Color(0xFF2C3E36), r, o); drawCircle(Color(0xFFFFF3C4), r * .62f, o + Offset(0f, r * .25f)) }
            quad(cam, V3(2.3f, .45f, 6.2f), V3(4.0f, .45f, 6.2f), V3(4.0f, .45f, 6.6f), V3(2.3f, .45f, 6.6f)) { drawPath(it, Color(0xFF9B6B3E)) }
            for (j in 0..2) cam.line(this, V3(2.3f, .55f + .12f * j, 6.62f), V3(4.0f, .55f + .12f * j, 6.62f), .07f, Color(0xFF8A5C33))
            for (x in listOf(2.4f, 3.9f)) cam.line(this, V3(x, 0f, 6.3f), V3(x, .45f, 6.3f), .06f, Color(0xFF2C3E36))
            drawWatchers(c, cam, t, ParkWatchers)
            drawScoreBoard(c, cam, V3(-2.3f, 0f, 4.6f), 2, ink, .55f, Color(0xFF2E6B3A))
        }
        3 -> { // Arena: tiered stands full of people on the far wall, beams of light, a red court surround, boards with lights running.
            val since = t - c.pointAt; val joy = if (c.pointBy == 0 && since in 0f..2.4f) glide(since, .05f, .3f) * (1f - glide(since, 1.6f, 2.4f)) else 0f
            for (row in 0 until 9) {
                val y = .95f + row * .42f; val z = back - .05f
                cam.line(this, V3(-side, y - .2f, z + .01f), V3(side, y - .2f, z + .01f), .07f, Color(0xFF1E2A5C))
                val n = 52; for (i in 0..n) { val x = -side + (i + (row % 2) * .5f) * (2 * side / n); val p = V3(x, y + (if ((i + row) % 5 == 0) abs(sin(t * 5f + i)) * .05f else 0f) + joy * abs(sin(t * 9f + i * 1.7f + row)) * .13f, z)
                    if (!cam.sees(p, .5f)) continue; val o = cam.at(p); val r = max(1.2f, cam.scale(p) * .085f)
                    val col = listOf(Color(0xFFE23B4E), Color(0xFFFFC94A), Color(0xFF9DB3E8), Color(0xFF3A4370), Color(0xFFEDE3D0), Color(0xFF2FAE58))[(i * 3 + row * 7) % 6]
                    drawCircle(col.copy(alpha = .78f), r * 1.15f, o + Offset(0f, r * 1.5f)); drawCircle(Color(0xFFD9A47C).lit(-.25f + .1f * ((i + row) % 3)), r * .72f, o) }
            }
            // Camera flashes popping in the stands.
            for (i in 0 until 7) { val ph = t * .55f + i * .377f; val f = ph % 1f; if (f > .07f) continue; val n = ph.toInt() * 7 + i
                val p = V3(-side + ((n * 97) % 100) / 100f * 2 * side, .95f + ((n * 31) % 9) * .42f, back - .06f); if (!cam.sees(p, .5f)) continue; val o = cam.at(p); val r = max(3f, cam.scale(p) * .35f) * (1f - f / .07f)
                drawCircle(SafeBrush.radialGradient(listOf(Color.White, Color(0x00FFFFFF)), o, r), r, o) }
            // The big screen hanging over the stands.
            val sz = back - .5f; quad(cam, V3(-1.85f, 3.05f, sz), V3(1.85f, 3.05f, sz), V3(1.85f, 4.55f, sz), V3(-1.85f, 4.55f, sz)) { drawPath(it, Color(0xFF05070F)) }
            quad(cam, V3(-1.75f, 3.13f, sz - .01f), V3(1.75f, 3.13f, sz - .01f), V3(1.75f, 4.47f, sz - .01f), V3(-1.75f, 4.47f, sz - .01f)) { drawPath(it, Brush.verticalGradient(listOf(Color(0xFF14245A), Color(0xFF0A1236)), cam.at(V3(0f, 4.47f, sz)).y, cam.at(V3(0f, 3.13f, sz)).y)) }
            cam.line(this, V3(0f, 4.55f, sz), V3(0f, 5.2f, sz), .03f, Color(0xFF1E2A5C))
            run { val mid = V3(0f, 3.8f, sz - .02f); val o = cam.at(mid); val px = cam.scale(mid); val fs = px * .34f / density
                if (fs >= 5f) { val hot = joy > 0f && (since * 4f).toInt() % 2 == 0
                    val m = ink.measure(if (hot) "POINT!" else "YOU  ${c.me}  ·  ${c.them}  NOVA", TextStyle(fontSize = fs.sp, fontWeight = FontWeight.Black, color = if (hot) Color(0xFFFFD34D) else Color.White, letterSpacing = 1.sp))
                    val fit = min(1f, px * 3.1f / m.size.width.coerceAtLeast(1)); scale(fit, fit, o) { drawText(m, topLeft = o - Offset(m.size.width / 2f, m.size.height / 2f)) } }
                val ls = px * .16f / density; if (ls >= 3.5f) { val m = ink.measure("WORLD TOUR FINALS", TextStyle(fontSize = ls.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFC94A), letterSpacing = 2.sp)); val lo = cam.at(V3(0f, 4.27f, sz - .02f)); drawText(m, topLeft = lo - Offset(m.size.width / 2f, m.size.height / 2f)) } }
            for (k in 0..2) { val a = sin(t * .35f + k * 2.1f) * .35f; val top = Offset(size.width * (.2f + .3f * k), 0f); val p = Path().apply { moveTo(top.x, top.y); lineTo(top.x + size.width * (a - .12f), hz + size.height * .1f); lineTo(top.x + size.width * (a + .12f), hz + size.height * .1f); close() }
                drawPath(p, Brush.verticalGradient(listOf(Color(0x40DDE9FF), Color(0x00DDE9FF)), 0f, hz + size.height * .1f)) }
            quad(cam, V3(-3.2f, .001f, -4.2f), V3(3.2f, .001f, -4.2f), V3(3.2f, .001f, 4.6f), V3(-3.2f, .001f, 4.6f)) { drawPath(it, Color(0xFFC0303E)) }
            quad(cam, V3(-3.0f, .002f, -4.0f), V3(3.0f, .002f, -4.0f), V3(3.0f, .002f, 4.4f), V3(-3.0f, .002f, 4.4f)) { drawPath(it, Brush.verticalGradient(listOf(Color(0xFF2A56B8), Color(0xFF1C3E8E)), cam.horizon, size.height)) }
            for (s in listOf(-3.6f, 3.6f)) quad(cam, V3(s, 0f, -3.5f), V3(s, 0f, 5f), V3(s, .7f, 5f), V3(s, .7f, -3.5f)) { drawPath(it, Color(0xFF0E1A44)) }
            quad(cam, V3(-3.6f, 0f, 5f), V3(3.6f, 0f, 5f), V3(3.6f, .7f, 5f), V3(-3.6f, .7f, 5f)) { drawPath(it, Color(0xFF0E1A44)) }
            for (i in 0 until 24) { val x = -3.6f + i * .3f; val on = ((i + (t * 6f).toInt()) % 6) < 3; cam.line(this, V3(x, .35f, 4.99f), V3(x + .22f, .35f, 4.99f), .25f, if (on) Color(0xFFFFC94A) else Color(0xFF2E3C78)) }
            val o = cam.at(V3(0f, 0f, .3f)); val s = cam.scale(V3(0f, 0f, .3f)) * 2.6f; drawOval(SafeBrush.radialGradient(listOf(Color(0x33FFFFFF), Color.Transparent), o, s), o - Offset(s, s * .4f), Size(s * 2, s * .8f))
        }
    }
    // A soft vignette and warm or cool air.
    drawRect(SafeBrush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = if (venue == 3) .45f else .22f)), center, max(size.width, size.height) * .75f))
    drawRect(look.light.copy(alpha = .06f))
}

private fun DrawScope.drawTourTable(cam: SportCamera, look: TourLook) {
    val w = TableTour.HW; val l = TableTour.HL; val top = TableTour.TOP; val th = .03f
    // Shadow, legs, then the top with its white lines.
    quad(cam, V3(-w - .2f, .001f, -l - .1f), V3(w + .2f, .001f, -l - .1f), V3(w + .3f, .001f, l + .25f), V3(-w - .1f, .001f, l + .25f)) { drawPath(it, Color.Black.copy(alpha = .28f)) }
    for (x in listOf(-w + .15f, w - .15f)) for (z in listOf(-l + .25f, l - .25f)) cam.line(this, V3(x, 0f, z), V3(x, top - th, z), .05f, Color(0xFF2B2E33))
    cam.line(this, V3(0f, .35f, -l + .25f), V3(0f, .35f, l - .25f), .03f, Color(0xFF3A3E44))
    quad(cam, V3(-w, top - th, -l), V3(w, top - th, -l), V3(w, top, -l), V3(-w, top, -l)) { drawPath(it, look.edge) }
    quad(cam, V3(-w, top, -l), V3(w, top, -l), V3(w, top, l), V3(-w, top, l)) { drawPath(it, Brush.verticalGradient(listOf(look.table.lit(-.08f), look.table.lit(.10f)), cam.at(V3(0f, top, l)).y, cam.at(V3(0f, top, -l)).y)) }
    // A soft sheen where the light falls.
    cam.at(V3(0f, top, .2f)).let { o -> val s = cam.scale(V3(0f, top, .2f)) * .9f; drawOval(SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .13f), Color.Transparent), o, s), o - Offset(s, s * .35f), Size(s * 2, s * .7f)) }
    val white = Color.White.copy(alpha = .95f); val e = .02f
    cam.line(this, V3(-w, top, -l), V3(w, top, -l), e, white); cam.line(this, V3(-w, top, l), V3(w, top, l), e, white)
    cam.line(this, V3(-w, top, -l), V3(-w, top, l), e, white); cam.line(this, V3(w, top, -l), V3(w, top, l), e, white)
    cam.line(this, V3(0f, top, -l), V3(0f, top, l), .003f, white.copy(alpha = .8f))
}

private fun DrawScope.drawTourNet(cam: SportCamera) {
    val w = TableTour.HW + .15f; val top = TableTour.TOP; val h = TableTour.NET
    quad(cam, V3(-w, top, 0f), V3(w, top, 0f), V3(w, top + h, 0f), V3(-w, top + h, 0f)) { drawPath(it, Color(0xFF1A1E26).copy(alpha = .45f)) }
    for (i in 0..40) { val x = -w + 2 * w * i / 40f; cam.line(this, V3(x, top, 0f), V3(x, top + h, 0f), .002f, Color.Black.copy(alpha = .35f)) }
    for (j in 1..4) cam.line(this, V3(-w, top + h * j / 5f, 0f), V3(w, top + h * j / 5f, 0f), .002f, Color.Black.copy(alpha = .35f))
    cam.line(this, V3(-w, top + h, 0f), V3(w, top + h, 0f), .014f, Color.White)
    for (s in listOf(-w, w)) cam.line(this, V3(s, top - .02f, 0f), V3(s, top + h + .01f, 0f), .02f, Color(0xFF30343C), StrokeCap.Round)
}

private fun DrawScope.drawTourBall(c: TourScene, cam: SportCamera, b: TourBall) {
    val p = V3(b.x, b.y, b.z); if (!cam.sees(p, .4f)) return
    val onTable = abs(b.x) <= TableTour.HW && abs(b.z) <= TableTour.HL && b.y >= TableTour.TOP
    val g = V3(b.x, if (onTable) TableTour.TOP + .001f else 0f, b.z); val go = cam.at(g); val gs = cam.scale(g) * .03f * (1f + (b.y - g.y) * .6f)
    drawOval(Color.Black.copy(alpha = (.38f - (b.y - g.y) * .25f).coerceIn(.06f, .38f)), go - Offset(gs, gs * .35f), Size(gs * 2, gs * .7f))
    for ((i, q) in c.trail.withIndex()) { val f = i / c.trail.size.toFloat(); drawCircle(Color.White.copy(alpha = .04f + .16f * f), max(1.5f, cam.scale(q) * TableTour.R * (.5f + .5f * f)), cam.at(q)) }
    val o = cam.at(p); val r = max(3.dp.toPx(), cam.scale(p) * TableTour.R * 1.3f)
    drawCircle(SafeBrush.radialGradient(listOf(Color.White, Color(0xFFF4EFE6), Color(0xFFC9C2B6)), o - Offset(r * .35f, r * .4f), r * 1.6f), r, o)
    drawCircle(Color.White.copy(alpha = .9f), r * .28f, o - Offset(r * .35f, r * .38f))
}

/** Your bat: red rubber, a wooden handle, swinging with the stroke. */
private fun DrawScope.drawBat(c: TourScene, cam: SportCamera) {
    val k = ((c.clock - c.swingAt) / .26f).coerceIn(0f, 1f); val swinging = c.clock - c.swingAt < .4f
    val arc = if (!swinging) 0f else sin(k * TTPI)
    val (dy, dz, tilt) = when (c.swing) { -1 -> Triple(.22f - .34f * k, .10f * arc, -35f); 2 -> Triple(.35f - .5f * k, .25f * arc, 25f); else -> Triple(-.12f + .34f * k, .12f * arc, 20f) }
    val p = V3(c.batX + .05f + (if (swinging) -.12f + .24f * k else 0f), c.batY + (if (swinging) dy else 0f), -TableTour.MEET - .12f + dz)
    if (!cam.sees(p, .3f)) return
    val o = cam.at(p); val s = cam.scale(p) * .085f
    rotate((if (swinging) tilt * arc else 0f) + 8f * sin(c.clock * 1.3f), o) {
        drawOval(Color.Black.copy(alpha = .25f), o - Offset(s * .95f, s * 1.05f) + Offset(s * .12f, s * .18f), Size(s * 1.9f, s * 2.1f))
        drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFB98652), Color(0xFFE0B27A), Color(0xFFA9763F)), o.x - s * .2f, o.x + s * .2f), o + Offset(-s * .2f, s * .75f), Size(s * .4f, s * 1.1f), CornerRadius(s * .12f))
        drawOval(Color(0xFF1B1B1F), o - Offset(s, s * 1.1f), Size(s * 2f, s * 2.2f))
        drawOval(SafeBrush.radialGradient(listOf(Color(0xFFFF5A5A), Color(0xFFD0202E), Color(0xFF8E1020)), o - Offset(s * .3f, s * .45f), s * 1.6f), o - Offset(s * .92f, s * 1.02f), Size(s * 1.84f, s * 2.04f))
        for (i in -4..4) drawLine(Color.Black.copy(alpha = .06f), o + Offset(i * s * .2f, -s), o + Offset(i * s * .2f, s), 1f)
        drawOval(Color.White.copy(alpha = .18f), o - Offset(s * .6f, s * .85f), Size(s * .7f, s * .45f))
    }
    if (swinging && k < 1f) drawArc(Color.White.copy(alpha = .22f * (1f - k)), if (c.swing == -1) 200f else -20f, 140f, false, o - Offset(s * 2.4f, s * 2.4f), Size(s * 4.8f, s * 4.8f), style = Stroke(s * .3f, cap = StrokeCap.Round))
}

/**
 * The rival in the venue's colours, swinging a bat. Every swing stays out to the bat side and below the chin: from low behind
 * up past the chest for topspin, from the shoulder down and across for a chop, from high out wide down through for a smash.
 * After a point it slumps (yours) or pumps a fist (its own).
 */
private fun DrawScope.drawRival(c: TourScene, cam: SportCamera, look: TourLook, t: Float, ink: TextMeasurer) {
    val z = TableTour.MEET + .35f; val place = V3(c.rivalX - .25f, 0f, z)
    val k = ((t - c.rivalSwingAt) / .3f).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }; val swinging = t - c.rivalSwingAt < .45f; val arc = sin(k * TTPI)
    // In the figure's own frame: x right, z ahead. Facing the camera, its right hand is on our left.
    val hand = if (!swinging) V3(.38f + .02f * sin(t * 1.4f), .82f + .03f * sin(t * 2.8f), .30f) else when (c.rivalSwing) {
        -1 -> V3(.52f - .34f * k, 1.02f - .40f * k, .12f + .30f * arc)
        2 -> V3(.62f - .44f * k, 1.45f - .65f * k, -.05f + .45f * arc)
        else -> V3(.55f - .35f * k, .55f + .40f * k, .05f + .40f * arc)
    }
    var pose = Moves.ready(t * 1.4f).with(rh = hand, lh = V3(-.30f, .80f, .24f))
    val since = t - c.pointAt
    if (c.pointBy >= 0 && since in 0f..2f) {
        val m = glide(since, .05f, .3f) * (1f - glide(since, 1.4f, 2f))
        val after = if (c.pointBy == 0) Moves.sad.with(rh = V3(.34f, .62f, .10f), lh = V3(-.26f, .70f, .06f))
            else Moves.idle(t).with(rh = V3(.46f, 1.30f + .10f * abs(sin(since * 9f)), .12f), lh = V3(-.30f, .86f, .10f))
        pose = pose.mix(after, m)
    }
    drawFigure(cam, place, TTPI, pose, look.kit, ink = ink)
    val rh = pose.v(11); val w = place + V3(-rh.x, rh.y, -rh.z); val o = cam.at(w); val s = max(2f, cam.scale(w) * .085f)
    drawOval(Color(0xFF1B1B1F), o - Offset(s, s * 1.1f), Size(s * 2f, s * 2.2f)); drawOval(Color(0xFF232A3A), o - Offset(s * .9f, s), Size(s * 1.8f, s * 2f))
    drawLine(Color(0xFFC89A62), o + Offset(0f, s * .9f), o + Offset(s * .15f, s * 1.8f), s * .45f, StrokeCap.Round)
}

private val ConfettiColours = listOf(Color(0xFFFFD34D), Color(0xFFFF5A7A), Color(0xFF5AD1FF), Color(0xFF7CE38B), Color(0xFFB98CFF), Color.White)

/** Over the scene after a point: yours gets a warm flash, confetti from both corners and a "+1" by your score; the rival's a red edge. */
private fun DrawScope.drawPointFx(c: TourScene, ink: TextMeasurer) {
    val k = c.clock - c.pointAt; if (c.pointBy < 0 || k < 0f || k > 2f) return
    val big = max(size.width, size.height)
    if (c.pointBy == 1) { val a = .32f * (1f - glide(k, .1f, .9f)); if (a > .01f) drawRect(SafeBrush.radialGradient(listOf(Color.Transparent, Color(0xFFB0283A).copy(alpha = a)), center, big * .7f)); return }
    val fa = .42f * (1f - glide(k, 0f, .6f)); if (fa > .01f) drawRect(SafeBrush.radialGradient(listOf(Color(0xFFFFE08A).copy(alpha = fa), Color.Transparent), Offset(size.width / 2, size.height * .45f), big * .65f))
    val u = min(size.width, size.height); val g = size.height * 1.5f; val d = 2.4f; val fade = 1f - glide(k, 1.3f, 1.95f); val f = (1f - exp(-d * k)) / d
    for (i in 0 until 64) {
        val left = i % 2 == 0; val h1 = ((i * 37 + 11) % 100) / 100f; val h2 = ((i * 53 + 29) % 100) / 100f
        val ang = .18f + .5f * h1; val speed = size.height * (1.3f + .8f * h2)
        val vx = (if (left) 1f else -1f) * sin(ang) * speed; val vy = -cos(ang) * speed
        val x = (if (left) 0f else size.width) + vx * f + sin(k * 6f + i) * u * .02f; val y = size.height * .95f + vy * f + g / d * (k - f)
        val w = u * (.018f + .01f * h2); val h = w * .5f * (.25f + .75f * abs(cos(k * 9f + i))); val o = Offset(x, y)
        rotate(k * (180f + 320f * h1) * (if (i % 3 == 0) -1f else 1f) + i * 40f, o) { drawRect(ConfettiColours[i % 6].copy(alpha = fade), o - Offset(w / 2, h / 2), Size(w, h)) }
    }
    if (k < 1.3f) {
        val pop = if (k < .16f) k / .16f * 1.3f else 1.3f - .3f * glide(k, .16f, .34f); val a = 1f - glide(k, .9f, 1.3f)
        val m = ink.measure("+1", TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Black)); val p = Offset(size.width * .22f, size.height * .08f - k * 14.dp.toPx())
        scale(pop, pop, p) { drawReadable(m, p - Offset(m.size.width / 2f, m.size.height / 2f), Color(0xFFFFD34D), alpha = a) }
    }
}

/** A flip scoreboard standing in the venue (or hung on a wall when [stand] is 0): your score, the rival's, the new number rolling in. */
private fun DrawScope.drawScoreBoard(c: TourScene, cam: SportCamera, at: V3, venue: Int, ink: TextMeasurer, stand: Float, frame: Color) {
    val w = .52f; val h = .40f; val y0 = at.y + stand; if (!cam.sees(at, .5f)) return
    if (stand > 0f) for (sx in listOf(-1f, 1f)) cam.line(this, V3(at.x + sx * w * .75f, at.y, at.z + .03f), V3(at.x + sx * w * .75f, y0 + .02f, at.z + .03f), .035f, frame.lit(-.35f))
    quad(cam, V3(at.x - w, y0, at.z), V3(at.x + w, y0, at.z), V3(at.x + w, y0 + h + .06f, at.z), V3(at.x - w, y0 + h + .06f, at.z)) { drawPath(it, frame) }
    cam.line(this, V3(at.x - w, y0 + h + .06f, at.z - .005f), V3(at.x + w, y0 + h + .06f, at.z - .005f), .02f, frame.lit(.3f))
    val roll = glide(c.clock - c.pointAt, 0f, .32f)
    for (i in 0..1) {
        val cx = at.x + (if (i == 0) -.25f else .25f); val bottom = y0 + .12f; val top = y0 + h
        quad(cam, V3(cx - .2f, bottom, at.z - .01f), V3(cx + .2f, bottom, at.z - .01f), V3(cx + .2f, top, at.z - .01f), V3(cx - .2f, top, at.z - .01f)) { drawPath(it, Brush.verticalGradient(listOf(Color(0xFF2A2F3A), Color(0xFF15181F)), cam.at(V3(cx, top, at.z)).y, cam.at(V3(cx, bottom, at.z)).y)) }
        val mid = V3(cx, (bottom + top) / 2, at.z - .02f); val o = cam.at(mid); val px = cam.scale(mid); val fs = px * .24f / density
        if (fs >= 4f) {
            val m = ink.measure("${if (i == 0) c.me else c.them}", TextStyle(fontSize = fs.sp, fontWeight = FontWeight.Black, color = Color.White))
            val sy = if (c.pointBy == i) (.08f + .92f * roll) else 1f
            scale(1f, sy, o) { drawText(m, topLeft = o - Offset(m.size.width / 2f, m.size.height / 2f)) }
        }
        cam.line(this, V3(cx - .2f, (bottom + top) / 2, at.z - .03f), V3(cx + .2f, (bottom + top) / 2, at.z - .03f), .008f, Color.Black.copy(alpha = .7f))
        val lab = V3(cx, y0 + .06f, at.z - .02f); val ls = cam.scale(lab) * .065f / density
        if (ls >= 3.5f) { val m = ink.measure(if (i == 0) "YOU" else TableTour.Venues[venue].rival.uppercase(), TextStyle(fontSize = ls.sp, fontWeight = FontWeight.Black, color = Color.White.copy(alpha = .9f), letterSpacing = 1.sp)); val lo = cam.at(lab); drawText(m, topLeft = lo - Offset(m.size.width / 2f, m.size.height / 2f)) }
    }
}

/** A few people watching from the back: they cheer your points and stand easy otherwise. */
private fun DrawScope.drawWatchers(c: TourScene, cam: SportCamera, t: Float, people: List<Pair<V3, Kit>>) {
    val since = t - c.pointAt; val joy = if (c.pointBy == 0 && since in 0f..2.2f) glide(since, .05f, .3f) * (1f - glide(since, 1.6f, 2.2f)) else 0f
    for ((i, pk) in people.withIndex()) {
        val (place, kit) = pk; val calm = Moves.idle(t * .8f + i * 1.7f)
        drawFigure(cam, place, TTPI + .25f * sin(i * 2.1f) - place.x * .05f, if (joy > 0f) calm.mix(Moves.cheer(t, i.toFloat()), joy) else calm, kit, shadow = true)
    }
}

// ==================== TOUR MAP ====================

@Composable
private fun TourMap(show: Boolean, s: TourState, viewOnly: Boolean, onGo: () -> Unit) {
    val k by animateFloatAsState(if (show) 1f else 0f, spring(dampingRatio = .8f, stiffness = 380f)); if (k < .01f) return
    val ink = rememberTextMeasurer(); val here = s.venue; val v = TableTour.Venues[here]; var clock by remember { mutableStateOf(0f) }
    LaunchedEffect(show) { val start = withFrameNanos { it }; while (show) withFrameNanos { clock = (it - start) / 1e9f } }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = k.coerceIn(0f, 1f) }.background(Brush.verticalGradient(listOf(Color(0xFF0E1A3E), Color(0xFF1C2E66), Color(0xFF0E1A3E))), RoundedCornerShape(26.dp))
        .pointerInput(show) { awaitEachGesture { awaitFirstDown().consume(); while (true) { val e = awaitPointerEvent(); e.changes.forEach { it.consume() }; if (e.changes.none { it.pressed }) break } } }, contentAlignment = Alignment.Center) {
        Column(Modifier.fillMaxSize().padding(16.dp).graphicsLayer { translationY = (1f - k) * 60f }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (s.endless) "Endless tour" else if (s.level <= TableTour.TOUR) "World Tour" else "Champions circuit", color = Color(0xFFFFC94A), fontSize = 24.sp, fontWeight = FontWeight.Black)
            Text(if (s.endless) "A new venue every game, and the rivals keep getting better" else if (s.level <= TableTour.TOUR) "Two matches at each venue. Win to move on." else "Lap ${(s.level - TableTour.TOUR - 1) / 4 + 1}: every venue again, every rival sharper", color = Color.White.copy(alpha = .8f), fontSize = 13.sp, textAlign = TextAlign.Center)
            Canvas(Modifier.fillMaxWidth().weight(1f)) { drawTourMap(s, ink, clock) }
            Box(Modifier.shadow(8.dp, RoundedCornerShape(18.dp)).background(Look.Cream, RoundedCornerShape(18.dp)).padding(horizontal = 16.dp, vertical = 10.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${v.name}  ·  ${v.rival}", color = Look.Ink, fontSize = 17.sp, fontWeight = FontWeight.Black)
                    Text(v.line + ".", color = Look.InkSoft, fontSize = 13.sp, textAlign = TextAlign.Center)
                    Text("Slide to move your bat; it stays where you leave it. Swipe up through the ball for topspin, down to chop, long and fast to smash a high one. First to 11, two clear.", color = Look.InkSoft, fontSize = 12.sp, textAlign = TextAlign.Center, lineHeight = 16.sp)
                }
            }
            LookButton(if (viewOnly) "Back to the table" else if (s.points > 0) "Carry on" else "Play match", Modifier.fillMaxWidth().widthIn(max = 360.dp), height = 50.dp, onClick = onGo)
        }
    }
}

private fun DrawScope.drawTourMap(s: TourState, ink: TextMeasurer, t: Float) {
    val n = 4; val here = s.venue
    val pts = List(n) { i -> val y = size.height * (.14f + .72f * (1f - i / (n - 1f))); val x = size.width * (if (i % 2 == 0) .30f else .70f); Offset(x, y) }
    val path = Path(); pts.forEachIndexed { i, p -> if (i == 0) path.moveTo(p.x, p.y) else { val a = pts[i - 1]; path.cubicTo(a.x, (a.y + p.y) / 2, p.x, (a.y + p.y) / 2, p.x, p.y) } }
    drawPath(path, Color.White.copy(alpha = .25f), style = Stroke(5.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 10.dp.toPx()), -t * 30f)))
    val r = min(size.width * .14f, size.height * .1f)
    for (i in 0 until n) {
        val p = pts[i]; val v = TableTour.Venues[i]; val done = !s.endless && s.level <= TableTour.TOUR && i < here || (!s.endless && s.level > TableTour.TOUR); val now = i == here; val locked = !s.endless && s.level <= TableTour.TOUR && i > here
        if (now) { val q = (t % 1.6f) / 1.6f; drawCircle(Color(0xFFFFC94A).copy(alpha = .5f * (1f - q)), r * (1.1f + .5f * q), p, style = Stroke(3.dp.toPx())) }
        drawCircle(Color.Black.copy(alpha = .35f), r, p + Offset(0f, 4.dp.toPx()))
        drawCircle(SafeBrush.radialGradient(listOf(TourLooks[i].table.lit(.25f), TourLooks[i].table.lit(-.3f)), p - Offset(r * .3f, r * .4f), r * 1.6f), r, p)
        drawCircle(if (now) Color(0xFFFFC94A) else Color.White.copy(alpha = .7f), r, p, style = Stroke((if (now) 4f else 2f).dp.toPx()))
        drawVenueIcon(i, p, r * .55f)
        if (locked) { drawCircle(Color(0xCC0E1A3E), r, p); val b = r * .32f; drawRoundRect(Color.White.copy(alpha = .85f), p - Offset(b, b * .3f), Size(b * 2, b * 1.4f), CornerRadius(b * .25f)); drawArc(Color.White.copy(alpha = .85f), 180f, 180f, false, p - Offset(b * .65f, b * 1.25f), Size(b * 1.3f, b * 1.6f), style = Stroke(b * .3f)) }
        if (done) { val c = p + Offset(r * .72f, -r * .72f); drawCircle(Color(0xFF2BC46B), r * .3f, c); drawLine(Color.White, c + Offset(-r * .13f, 0f), c + Offset(-r * .03f, r * .11f), 2.5.dp.toPx(), StrokeCap.Round); drawLine(Color.White, c + Offset(-r * .03f, r * .11f), c + Offset(r * .15f, -r * .12f), 2.5.dp.toPx(), StrokeCap.Round) }
        val name = ink.measure(v.name, TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Black)); val side = if (i % 2 == 0) 1f else -1f
        val tx = if (side > 0) p.x + r * 1.25f else p.x - r * 1.25f - name.size.width
        drawReadable(name, Offset(tx, p.y - name.size.height), if (locked) Color.White.copy(alpha = .55f) else Color.White)
        val sub = ink.measure("${v.rival}  ·  ${StyleNames[v.style]}", TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold)); val sx = if (side > 0) p.x + r * 1.25f else p.x - r * 1.25f - sub.size.width
        drawRoundRect(StyleColours[v.style]!!.copy(alpha = if (locked) .3f else .85f), Offset(sx - 6.dp.toPx(), p.y + 2.dp.toPx()), Size(sub.size.width + 12.dp.toPx(), sub.size.height + 4.dp.toPx()), CornerRadius(8.dp.toPx()))
        drawText(sub, Color.White, Offset(sx, p.y + 4.dp.toPx()))
    }
}

/** Small pictures for the four venues: a garage door, a school with a flag, a tree, a stadium bowl. */
private fun DrawScope.drawVenueIcon(i: Int, c: Offset, r: Float) {
    val w = Color.White
    when (i) {
        0 -> { val p = Path().apply { moveTo(c.x - r, c.y - r * .1f); lineTo(c.x, c.y - r * .85f); lineTo(c.x + r, c.y - r * .1f); close() }; drawPath(p, w); drawRect(w, Offset(c.x - r * .8f, c.y - r * .1f), Size(r * 1.6f, r * .95f)); for (j in 0..3) drawLine(Color(0xFF2F6B4F), Offset(c.x - r * .5f, c.y + r * (.05f + .2f * j)), Offset(c.x + r * .5f, c.y + r * (.05f + .2f * j)), r * .08f) }
        1 -> { drawRect(w, Offset(c.x - r * .9f, c.y - r * .3f), Size(r * 1.8f, r * 1.1f)); drawLine(w, Offset(c.x, c.y - r * .3f), Offset(c.x, c.y - r * 1.0f), r * .08f); drawRect(Color(0xFFE04B4B), Offset(c.x, c.y - r), Size(r * .5f, r * .3f)); for (j in 0..2) drawRect(Color(0xFF1F5E8C), Offset(c.x - r * .7f + j * r * .5f, c.y - r * .1f), Size(r * .3f, r * .3f)) }
        2 -> { drawRect(Color(0xFFE8D5B5), Offset(c.x - r * .1f, c.y), Size(r * .2f, r * .8f)); drawCircle(w, r * .55f, c - Offset(0f, r * .3f)); drawCircle(w, r * .4f, c + Offset(-r * .45f, -r * .05f)); drawCircle(w, r * .4f, c + Offset(r * .45f, -r * .05f)) }
        else -> { drawArc(w, 0f, 180f, true, Offset(c.x - r, c.y - r * .6f), Size(r * 2, r * 1.4f)); drawOval(Color(0xFF1D4FB0), Offset(c.x - r * .65f, c.y - r * .25f), Size(r * 1.3f, r * .5f)); for (s in listOf(-1f, 1f)) { drawLine(w, Offset(c.x + s * r * .9f, c.y + r * .1f), Offset(c.x + s * r * .9f, c.y - r), r * .08f); drawCircle(Color(0xFFFFE9A8), r * .14f, Offset(c.x + s * r * .9f, c.y - r)) } }
    }
}

// ==================== HOW TO PLAY AND COVER ====================

internal val TableTourGuide = listOf(
    GuidePage("Swipe up to hit", "Slide your finger to move your bat: it stays where you leave it. As the ball comes, swipe up through it.", 3.0f) { t, ink ->
        val c = TourScene(); c.clock = t; c.shape = size.width / size.height; val (e, to, z) = tourView(c); c.cam.zoom = z; c.cam.fit(size); c.cam.look(e, to)
        drawRoom(c, c.cam, TourLooks[0], 0, t, ink); drawRival(c, c.cam, TourLooks[0], t, ink); drawTourTable(c.cam, TourLooks[0]); drawTourNet(c.cam)
        val u = (t / 3f); val b = TourBall(); b.x = .2f - .2f * u; b.z = 1.2f - 2.9f * u; b.y = TableTour.TOP + .05f + .5f * abs(sin(u * TTPI * 1.6f)); c.rally = null; c.trail.clear(); drawTourBall(c, c.cam, b)
        c.batX = b.x; c.swing = 1; c.swingAt = 2.1f; drawBat(c, c.cam); val p = Offset(size.width * .5f, size.height * (.86f - .22f * glide(t, 1.8f, 2.3f))); drawFinger(p, size.height * .14f, 1f - glide(t, 2.6f, 3f), t in 1.6f..2.4f)
    },
    GuidePage("Up for topspin, down to chop", "A swipe up dips the ball down onto the table. A swipe down cuts under it: backspin floats and stays low.", 3.0f) { t, ink ->
        val c = TourScene(); c.clock = t; c.shape = size.width / size.height; val (e, to, z) = tourView(c); c.cam.zoom = z; c.cam.fit(size); c.cam.look(e, to)
        drawRoom(c, c.cam, TourLooks[1], 1, t, ink); drawRival(c, c.cam, TourLooks[1], t, ink); drawTourTable(c.cam, TourLooks[1]); drawTourNet(c.cam)
        val down = t > 1.5f; c.swing = if (down) -1 else 1; c.swingAt = if (down) 1.9f else .4f; drawBat(c, c.cam)
        val y0 = size.height * .7f; val q = glide(t % 1.5f, .1f, .7f); val p = Offset(size.width * .5f, if (down) y0 - size.height * .1f + size.height * .2f * q else y0 + size.height * .1f - size.height * .2f * q); drawFinger(p, size.height * .14f, 1f, q < .9f)
        val m = ink.measure(if (down) "Chop" else "Topspin", TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Black)); drawReadable(m, Offset(size.width / 2 - m.size.width / 2, size.height * .2f), Color.White)
    },
    GuidePage("Place it, or smash it", "Swipe a little sideways to aim for a corner. On a high ball, a long fast swipe up is a smash.", 3.0f) { t, ink ->
        val c = TourScene(); c.clock = t; c.shape = size.width / size.height; val (e, to, z) = tourView(c); c.cam.zoom = z; c.cam.fit(size); c.cam.look(e, to)
        drawRoom(c, c.cam, TourLooks[2], 2, t, ink); drawRival(c, c.cam, TourLooks[2], t, ink); drawTourTable(c.cam, TourLooks[2]); drawTourNet(c.cam)
        c.swing = 2; c.swingAt = 1.5f; c.batY = TableTour.TOP + .5f; drawBat(c, c.cam); val q = glide(t, 1.2f, 1.6f); drawFinger(Offset(size.width * (.45f + .2f * q), size.height * (.85f - .35f * q)), size.height * .14f, 1f - glide(t, 2.4f, 3f), t < 1.7f)
        if (t > 1.6f) { val m = ink.measure("Smash!", TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Black)); drawReadable(m, Offset(size.width / 2 - m.size.width / 2, size.height * .22f), Color(0xFFFFD34D)) }
    },
    GuidePage("Win the point", "Every point you win lights the place up. First to 11, two clear; the serve changes every two points.", 3.0f) { t, ink ->
        val c = TourScene(); c.clock = t; c.shape = size.width / size.height; c.pointAt = 1.7f; c.pointBy = 0; c.me = 7; c.them = 5; c.streak = 3
        val (e, to, z) = tourView(c); c.cam.zoom = z; c.cam.fit(size); c.cam.look(e, to)
        drawRoom(c, c.cam, TourLooks[3], 3, t, ink); drawRival(c, c.cam, TourLooks[3], t, ink); drawTourTable(c.cam, TourLooks[3]); drawTourNet(c.cam); drawBat(c, c.cam)
        drawPointFx(c, ink); drawShout(ink, "Your point", t - 1.7f, Offset(size.width / 2, size.height * .2f), min(size.width * .12f, size.height * .09f), Color(0xFFFFD34D))
    },
    GuidePage("Win the World Tour", "A garage, a school hall, a park and a big arena, each with a rival of its own. Then the champions' circuit goes on and on.", 3.0f) { t, ink ->
        drawRect(Brush.verticalGradient(listOf(Color(0xFF0E1A3E), Color(0xFF1C2E66)))); drawTourMap(TourState(3, 1), ink, t)
    }
)

internal fun DrawScope.drawTableTourCover(ink: TextMeasurer) {
    val h = min(size.width, size.height) * .9f; val c = center
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFF2A56B8), Color(0xFF0B1A4A)), c - Offset(0f, h * .2f), h * .7f), h * .5f, c)
    // A table in perspective, a net, a ball flying, a red bat.
    val top = c.y + h * .02f; val p = Path().apply { moveTo(c.x - h * .18f, top - h * .12f); lineTo(c.x + h * .18f, top - h * .12f); lineTo(c.x + h * .38f, top + h * .22f); lineTo(c.x - h * .38f, top + h * .22f); close() }
    drawPath(p, Color(0xFF1D4FB0)); drawPath(p, Color.White, style = Stroke(h * .012f)); drawLine(Color.White, Offset(c.x, top - h * .12f), Offset(c.x, top + h * .22f), h * .005f)
    drawRect(Color(0xFF1A1E26).copy(alpha = .7f), Offset(c.x - h * .3f, top + h * .02f - h * .06f), Size(h * .6f, h * .06f)); drawLine(Color.White, Offset(c.x - h * .3f, top - h * .04f), Offset(c.x + h * .3f, top - h * .04f), h * .01f)
    val ball = Offset(c.x + h * .08f, c.y - h * .24f); for (i in 1..5) drawCircle(Color.White.copy(alpha = .3f - i * .05f), h * (.035f - i * .004f), ball + Offset(-h * .05f * i, h * .03f * i)); drawCircle(Color.White, h * .035f, ball)
    val bat = Offset(c.x - h * .2f, c.y + h * .05f); rotate(-30f, bat) { drawRoundRect(Color(0xFFD9A86C), bat + Offset(-h * .03f, h * .08f), Size(h * .06f, h * .14f), CornerRadius(h * .02f)); drawOval(Color(0xFF1B1B1F), bat - Offset(h * .12f, h * .13f), Size(h * .24f, h * .26f)); drawOval(Color(0xFFD0202E), bat - Offset(h * .11f, h * .12f), Size(h * .22f, h * .24f)) }
}
