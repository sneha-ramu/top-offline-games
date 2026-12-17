package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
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
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan
import kotlin.random.Random

/*
 * Archery at a real range. The camera stands behind the archer on the shooting line, so the target is small and far
 * away. Holding draws the bow, sliding moves the sight (shown close up in the round scope), letting go shoots. The
 * arrow flies the whole way under gravity and wind, the camera rides behind it, then looks closely at where it went in.
 */

private const val APIf = PI.toFloat()
private val RingColours = listOf(Color(0xFFF7F4EC), Color(0xFFF7F4EC), Color(0xFF26262B), Color(0xFF26262B), Color(0xFF2E8BD8), Color(0xFF2E8BD8), Color(0xFFE23B3B), Color(0xFFE23B3B), Color(0xFFFFD23A), Color(0xFFFFD23A))
private fun ringColour(score: Int) = if (score <= 0) Color(0xFF8A8A8A) else RingColours[score - 1]
private val ArUp = V3(0f, 1f, 0f)

/** The colours of the range by day and at dusk. */
private class ArRangeLight(val dark: Boolean) {
    val skyTop = if (dark) Color(0xFF151B45) else Color(0xFF5CA6E6)
    val skyMid = if (dark) Color(0xFF4A3B7B) else Color(0xFF9ECFF2)
    val skyLow = if (dark) Color(0xFFF0986A) else Color(0xFFE3F1EA)
    val sun = if (dark) Color(0xFFFFD49A) else Color(0xFFFFF7DC)
    val glow = if (dark) Color(0xFFFF9A5A) else Color(0xFFFFF0B8)
    val cloud = if (dark) Color(0xFFFFB08C) else Color.White
    val hills = if (dark) listOf(Color(0xFF5A4C7E), Color(0xFF3D3E69), Color(0xFF283250)) else listOf(Color(0xFFA6C6C2), Color(0xFF84B294), Color(0xFF5B9765))
    val grassFar = if (dark) Color(0xFF4A6B53) else Color(0xFF8DC16B)
    val grassNear = if (dark) Color(0xFF27492F) else Color(0xFF468F36)
    val stripe = Color.White.copy(alpha = if (dark) .035f else .075f)
    val haze = if (dark) Color(0xFF7D6A92) else Color(0xFFD9ECEA)
    val tree = if (dark) Color(0xFF223D3C) else Color(0xFF3B7244)
    val treeLit = if (dark) Color(0xFF3A5C50) else Color(0xFF5E9858)
    val treeDeep = if (dark) Color(0xFF142829) else Color(0xFF29553A)
    val trunk = if (dark) Color(0xFF3A2B25) else Color(0xFF6A4A33)
    val hedge = if (dark) Color(0xFF1F3F2E) else Color(0xFF3A7A3B)
    val hedgeLit = if (dark) Color(0xFF345E48) else Color(0xFF66A955)
    val hedgeDeep = if (dark) Color(0xFF13281D) else Color(0xFF285A2B)
    val shade = Color.Black.copy(alpha = if (dark) .34f else .26f)
    val dim = if (dark) .16f else 0f
}
private val ArDayRange = ArRangeLight(false)
private val ArDuskRange = ArRangeLight(true)

private class ArcheryScene(var s: ArcheryState) {
    val cam = SportCamera(); val scope = SportCamera(); val man = CameraMan(V3(.5f, 1.9f, -3.3f), V3(0f, 1.2f, 18f), 1.3f)
    /** Jump the camera back to the shooting line at the next picture. */
    var home = true
    /** The camera is looking closely at the target after a shot. */
    var close = false
    var clock = 0f
    var drawing = false; var power = 0f; var held = 0f; var raise = 0f
    /** The sight, on the plane of the face: x across the range, y up from the target's middle. */
    var aimX = 0f; var aimY = 0f
    /** How far the scope has opened, 0..1, and its size in pixels the last time it was drawn. */
    var lens = 0f; var scopeR = 200f
    var hint = false
    var flying: ArrowHit? = null; var flyD = 18f; var flyLong = 1f; var released = -9f; var tip0 = V3(.07f, 1.47f, .8f)
    var hitAt = -9f; var hitPlace = V3.Zero
    var shout = ""; var shoutAt = -9f; var shoutColour = Color.White
    /** Arrows in the face for this end, and when each went in. */
    val stuck = ArrayList<Pair<ArrowHit, Float>>()
}

@Composable
internal fun ArcheryGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { ArcheryRange(game, state, store, endless) }
}

private fun firstNote(s: ArcheryState): String {
    val d = Archery.distance(s).toInt()
    return when {
        s.endless -> "Score ${Archery.cut(s.end)} per three arrows at $d m"
        s.level == 1 -> "Hold, slide to aim, let go: ${Archery.goal(1)} wins"
        else -> "Score ${Archery.goal(s.level)} with six arrows at $d m"
    }
}

@Composable
private fun ArcheryRange(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<ArcheryState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && !it.over }
    var now by remember(session) { mutableStateOf(saved ?: ArcheryState(level, if (state.dailyModeActive) currentEpochDay().toInt() else Random.nextInt(1, 1_000_000), endless)) }
    var shown by remember(session) { mutableStateOf(now) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(); val sparks = remember(session) { Sparks() }
    val scene = remember(session) { ArcheryScene(now).also { sc -> now.hits.forEach { sc.stuck += it to -9f } } }; val clock = remember(session) { SportClock() }
    var note by remember(session) { mutableStateOf(if (now.shot == 0) firstNote(now) else "") }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    var busy by remember(session) { mutableStateOf(false) }
    var hinting by remember(session) { mutableStateOf(false) }

    fun release() {
        val c = scene; if (busy || finished) return
        val (sx, sy) = Archery.swayAt(now, c.held, c.clock); val hit = Archery.land(now, c.aimX + sx, c.aimY + sy, c.power, c.clock)
        val before = now; val after = Archery.shoot(before, hit); now = after; busy = true; note = ""; c.hint = false; hinting = false
        val d = Archery.distance(before); val rig = c.rig()
        c.flying = hit; c.flyD = d; c.flyLong = Archery.flight(d, c.power); c.released = c.clock; c.drawing = false
        c.tip0 = rig.nock + rig.way * ArArrowLength
        // The flight is watched in slow motion: longer for far targets, never a wait.
        val watch = (.80f + d * .011f).coerceIn(.95f, 1.6f); clock.pace = (c.flyLong / watch).coerceIn(.2f, 1f)
        store.playClip("arrow_release.wav", 0, .55f + .4f * c.power); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        scope.launch {
            delay((c.flyLong / clock.pace * 1000).toLong())
            clock.pace = 1f
            val place = c.hitWorld(); c.hitAt = c.clock; c.hitPlace = place; c.stuck += hit to c.clock; c.flying = null; c.close = true
            val (word, col) = when { hit.score == 10 && Archery.isX(hit.x, hit.y) -> "Perfect X!" to Color(0xFFFFD34D); hit.score == 10 -> "Bullseye!" to Color(0xFFFFD34D); hit.score >= 8 -> "${hit.score}" to Color(0xFFFF8C7A); hit.score > 0 -> "${hit.score}" to Color(0xFFBFE6FF); else -> "Miss" to Color(0xFFC8C8C8) }
            c.shout = word; c.shoutAt = c.clock; c.shoutColour = col
            store.playClip("arrow_hit.wav", if (hit.score == 0) -5 else 0, if (hit.score == 0) .45f else .85f)
            val px = c.cam.at(place); val unit = min(c.cam.w, c.cam.h) * .05f
            if (hit.score > 0) { sparks.burst(px, Color(0xFFE8C877), unit, 9, .7f); sparks.say("+${hit.score}", px - Offset(0f, unit * 1.6f), ringColour(hit.score).let { if (hit.score <= 4) Color.White else it }, hit.score >= 9) }
            if (hit.score == 10) { sparks.burst(px, Color(0xFFFFD23A), unit * 1.4f, 18, 1.3f); sparks.burst(px, Color(0xFFFF6A8A), unit, 10, 1.1f); store.playClip("crowd_cheer.wav", gain = .32f); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
            else if (hit.score == 9) { store.playClip("crowd_clap.wav", gain = .3f); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
            else if (hit.score == 0) store.playClip("crowd_ooh.wav", gain = .25f)
            if (endless) store.updateVaultBestScore(game, after.best)
            delay(1500)
            if (!endless && after.over) { finished = true; shown = after; delay(400)
                val g = Archery.goal(after.level); if (after.total >= g) { cheer = "${after.total} points"; store.playEffect(FoleyEffect.SUGAR_WIN); delay(500); store.recordVaultWin(game, 100 + after.total * 3 + level * 10, "${after.total} points!", Archery.stars(after)) }
                else store.recordVaultLoss(game, "${after.total} points", "You needed $g. Aim high for far targets and into the wind")
                return@launch }
            if (endless && after.hits.isEmpty()) {
                val made = before.hits.sumOf { it.score } + hit.score
                if (after.end > before.end) { cheer = "End ${before.end + 1}: $made"; delay(900); cheer = null; note = "Now ${Archery.distance(after).toInt()} m: score ${Archery.cut(after.end)} or more" }
                else { note = "$made is under ${Archery.cut(before.end)}. The run was ${before.run + hit.score}"; c.shout = "" }
                c.stuck.clear()
            }
            shown = after; c.s = after; c.close = false; c.home = true; busy = false
        }
    }

    SportLoop(clock, true) { dt ->
        val c = scene; c.clock += dt
        if (c.drawing) { c.raise = (c.raise + dt / .28f).coerceAtMost(1f); c.power = (c.power + dt / .85f).coerceAtMost(1f); c.held += dt }
        else if (c.flying == null && c.clock - c.released > .55f) c.raise = (c.raise - dt / .5f).coerceAtLeast(0f)
        c.lens = if (c.drawing) (c.lens + dt / .16f).coerceAtMost(1f) else (c.lens - dt / .12f).coerceAtLeast(0f)
        c.s = shown; filmArchery(c, dt)
    }

    SportTable(
        top = { m, _ ->
            val s = shown
            if (endless) GoalCard(m, "End ${s.end + 1}  ·  ${Archery.distance(s).toInt()} m  ·  ${Archery.cut(s.end)} to go on", "Run ${s.run}", badge = "${s.best}", badgeLabel = "best", middle = { ArrowRow(s.hits, Archery.PER_END) })
            else GoalCard(m, "${Archery.distance(s).toInt()} m  ·  ${Archery.goal(s.level)} to win", "${s.total} points", progress = s.total / Archery.goal(s.level).toFloat(), badge = "${Archery.ARROWS - s.shot}", badgeLabel = "arrows", middle = { ArrowRow(s.hits, Archery.ARROWS) })
        },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = hinting, ready = !busy && !finished) { store.playTap(); hinting = !hinting; scene.hint = hinting; if (hinting) note = "Put the sight on the gold mark in the scope" else if (note.startsWith("Put the sight")) note = "" } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !busy && !scene.drawing) }) }, slim = .52f, broad = 1.6f
    ) { _ ->
        Box(Modifier.fillMaxSize().sportFrame().clipToBounds()) {
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Archery range, ${Archery.distance(shown).toInt()} metres to the target. ${shown.total} points. Hold to draw, slide to aim, let go to shoot" }.pointerInput(session) {
                awaitEachGesture {
                    val down = awaitFirstDown(); down.consume(); val c = scene; if (busy || finished) return@awaitEachGesture
                    c.drawing = true; c.power = 0f; c.held = 0f; store.playClip("arrow_draw.wav", 0, .6f); if (note.isNotEmpty() && !c.hint) note = ""
                    // The last moments of the aim, so a finger lifting off cannot nudge it.
                    val trail = ArrayDeque<ArAim>(); trail.add(ArAim(down.uptimeMillis, c.clock, c.aimX, c.aimY))
                    var last = down.position; var lift = down.uptimeMillis
                    while (true) {
                        val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume(); lift = ch.uptimeMillis
                        if (!ch.pressed) break
                        val per = .55f / (.62f * c.scopeR.coerceAtLeast(60f)); val d = ch.position - last; last = ch.position
                        c.aimX = (c.aimX + d.x * per).coerceIn(-3f, 3f); c.aimY = (c.aimY - d.y * per).coerceIn(-1.6f, 2.6f)
                        trail.add(ArAim(ch.uptimeMillis, c.clock, c.aimX, c.aimY)); while (trail.size > 2 && trail[1].at < ch.uptimeMillis - 700 && trail[1].scene < c.clock - .7f) trail.removeFirst()
                    }
                    // Old enough by the event's own time and by the picture's clock, so a late or re-sent move cannot slip in.
                    val clockNow = c.clock; (trail.lastOrNull { it.at <= lift - 90 && it.scene <= clockNow - .09f } ?: trail.first()).let { c.aimX = it.x; c.aimY = it.y }
                    if (c.power < .25f) { c.drawing = false; c.power = 0f; note = "Hold a moment longer to draw the bow" } else release()
                }
            }) {
                clock.frame; val c = scene; val light = if (Look.dark) ArDuskRange else ArDayRange
                if (c.home) { c.home = false; c.cam.fit(size); val (e, t, z) = restView(c, false); c.man.jump(e, t, z) }; c.man.set(c.cam, size)
                drawArcheryFrame(c, ink, light, true)
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer); if (cheer == null) NotePill(note, Alignment.BottomCenter)
        }
    }
}

/** One moment of the aim while the finger is down: the event's time, the picture's clock and the sight. */
private class ArAim(val at: Long, val scene: Float, val x: Float, val y: Float)

/** The arrows of the round as small marks in the colour of the ring they hit. */
@Composable
private fun ArrowRow(hits: List<ArrowHit>, n: Int) = Row(Modifier.fillMaxWidth().height(14.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
    for (i in 0 until n) { val h = hits.getOrNull(i); Box(Modifier.size(13.dp).clip(CircleShape).background(if (h == null) Look.InkSoft.copy(alpha = .18f) else ringColour(h.score))) }
}

// ==================== THE ARROW IN THE AIR ====================

private const val ArArrowLength = .76f

/** Where the arrow goes in, in metres on the range. */
private fun ArcheryScene.hitWorld(): V3 { val f = flying ?: return hitPlace; return V3(Archery.targetX(s, released + flyLong) + f.x, Archery.MIDDLE + f.y, flyD) }

/** The tip of the arrow at [k] of its flight, 0..1: a true fall under gravity, bent by the wind. */
private fun ArcheryScene.path(k: Float): V3 {
    val f = flying ?: return hitPlace; val h = hitWorld(); val drift = Archery.drift(f.wind, flyLong); val a = tip0
    return V3(a.x + (h.x - drift - a.x) * k + drift * k * k, a.y + (h.y - a.y) * k + .5f * GRAVITY * flyLong * flyLong * (k - k * k), a.z + (h.z - a.z) * k)
}
private fun ArcheryScene.flown() = ((clock - released) / flyLong).coerceIn(0f, 1f)
private fun ArcheryScene.heading(k: Float): V3 { val a = path((k - .01f).coerceAtLeast(0f)); val b = path((k + .01f).coerceAtMost(1f)); return (b - a).unit().let { if (it.length < .5f) V3(0f, 0f, 1f) else it } }

/** Which way an arrow in the face points, from where it came. */
private fun arrival(d: Float, h: ArrowHit): V3 = V3(h.x - .07f + Archery.drift(h.wind, Archery.flight(d, 1f)), Archery.MIDDLE + h.y - 1.5f - Archery.fall(d, 1f), d - .75f).unit()

// ==================== CAMERA ====================

/** Behind the archer on the shooting line: the archer on the left, the target small and far beyond. */
private fun restView(c: ArcheryScene, aiming: Boolean): Triple<V3, V3, Float> {
    val asp = (c.cam.w / c.cam.h.coerceAtLeast(1f)).coerceIn(.45f, 2.2f); val d = Archery.distance(c.s)
    val side = (.70f * asp).coerceIn(.36f, 1.45f); val tx = Archery.targetX(c.s, c.clock) * .25f
    return if (aiming) Triple(V3(side * .92f, 1.86f, -3.0f), V3(tx + side * .12f, 1.16f, d), 1.28f)
    else Triple(V3(side, 1.94f, -3.4f), V3(tx + side * .12f, 1.12f, d), 1.20f)
}

private fun filmArchery(c: ArcheryScene, dt: Float) {
    val f = c.flying; val d = Archery.distance(c.s)
    if (f != null) { // Ride behind the arrow, then stop short of the target and watch it go in.
        val k = c.flown(); val p = c.path(k); val way = c.heading(k); val (re, rt, rz) = restView(c, false)
        val stop = d - 3.4f; val ride = V3(p.x + .10f, p.y + .15f, min(p.z - 2.4f, stop)); val h = c.hitWorld()
        val ahead = (p + way * 7f).to(V3(Archery.targetX(c.s, c.clock) * .5f + h.x * .5f, Archery.MIDDLE + h.y * .5f, d), glide(k, .45f, .92f))
        val b = glide(k, 0f, .14f); c.man.jump(re.to(ride, b), rt.to(ahead, b), rz + (1.22f - rz) * b); return
    }
    if (c.close) { // A close look at where it went in.
        val h = c.hitPlace; val tx = Archery.targetX(c.s, c.clock); val hx = (h.x - tx).coerceIn(-.7f, .7f); val hy = (h.y - Archery.MIDDLE).coerceIn(-.7f, .7f)
        c.man.follow(V3(tx + hx * .6f + 1.25f, Archery.MIDDLE + .45f + hy * .3f, d - 2.4f), V3(tx + hx * .55f, Archery.MIDDLE + hy * .5f, d), 1.40f, dt, 3.2f); return
    }
    val (e, t, z) = restView(c, c.drawing); c.man.follow(e, t, z, dt, if (c.drawing) 3f else 2.4f)
}

// ==================== THE ARCHER ====================

private val ArArcherKit = Kit(shirt = Color(0xFF2F6CD3), trousers = Color(0xFF2A2D37), trim = Color(0xFFFFD23A), hat = Hat.CAP, hatColour = Color(0xFFF3F3F5), shoes = Color(0xFFF1F1F3), skin = Color(0xFFC98B5E))
/** Under the chin, where the string comes to at full draw. */
private val ArAnchor = V3(.075f, 1.475f, .045f)
private val ArGripDown = V3(.12f, .96f, .42f); private val ArHandDown = V3(.12f, .92f, -.28f); private val ArWayDown = V3(.10f, -.62f, 1f).unit()
private const val ArReach = .5488f

/** Where a hand ends up when it reaches from [sh] towards [to]: as far as the arm goes. */
private fun arReach(sh: V3, to: V3): V3 { val w = to - sh; val l = w.length; return if (l <= ArReach) to else sh + w * (ArReach / l) }
/** From the range into the archer's own frame (the archer faces across the range, left side to the target). */
private fun arLocal(w: V3) = V3(-w.z, w.y, w.x)

private class ArRig(val pose: Pose, val grip: V3, val way: V3, val up: V3, val nock: V3, val bend: Float, val arrow: Float, val hand: V3, val held: Float)

/** The archer's body, bow, string and arrow at this moment. */
private fun ArcheryScene.rig(): ArRig {
    val d = Archery.distance(s); val breath = .005f * sin(clock * 1.7f)
    val shL = V3(0f, 1.37f + breath, .185f); val shR = V3(0f, 1.37f + breath, -.185f)
    val k = glide(raise, 0f, 1f); val since = clock - released; val after = !drawing && since in 0f..1.2f
    val (sx, sy) = if (drawing) Archery.swayAt(s, held, clock) else 0f to 0f
    val aimWay = (V3(aimX + sx, Archery.MIDDLE + aimY + sy + Archery.lift(d), d) - ArAnchor).unit()
    val way = (ArWayDown * (1f - k) + aimWay * k).unit(); val up = (ArUp - way * (ArUp dot way)).unit()
    val aimUp = (ArUp - aimWay * (ArUp dot aimWay)).unit()
    val gripT = ArGripDown.to(ArAnchor + aimWay * .70f - aimUp * .055f, k); val grip = arReach(shL, gripT)
    val rest = grip + up * .055f; val brace = rest - way * .18f
    val pullT = rest - way * (.40f + .30f * power)
    val handT = when {
        drawing -> ArHandDown.to(pullT, glide(raise, .2f, 1f))
        after -> (ArAnchor - aimWay * .15f + V3(.05f, .03f, 0f)).to(ArHandDown, glide(since, .45f, 1.2f))
        else -> ArHandDown
    }
    val hand = arReach(shR, handT)
    val on = if (drawing) glide(raise, .55f, .95f) else 0f
    val twang = if (after) .03f * exp(-since * 11f) * sin(since * 95f) else 0f
    val nock = brace.to(hand, on) + (way cross up) * twang
    val bend = (((rest - nock) dot way) - .18f).coerceIn(0f, .52f) / .52f
    val pose = Pose(hip = V3(0f, .92f + breath, 0f), lean = V3(0f, .50f, 0f), lh = arLocal(gripT), rh = arLocal(handT), lf = V3(-.20f, .07f, .03f), rf = V3(.20f, .07f, -.03f),
        head = -.95f - .52f * k, nod = .14f * (1f - k) - .04f * k)
    return ArRig(pose, grip, way, up, nock, bend, on, hand, k)
}

private fun DrawScope.drawArcher(c: ArcheryScene, L: ArRangeLight) {
    val cam = c.cam; if (!cam.sees(V3(0f, 1f, 0f), 1f)) return
    val r = c.rig()
    // The shadow falls back and to the right, away from the sun.
    val g = cam.at(V3(.15f, 0f, -.25f)); val sc = cam.scale(V3(.15f, 0f, -.25f))
    drawOval(L.shade.copy(alpha = L.shade.alpha * .55f), g - Offset(sc * .75f, sc * .12f), Size(sc * 1.5f, sc * .30f))
    drawBow(cam, r, L, back = true)
    drawFigure(cam, V3.Zero, APIf / 2f, r.pose, ArArcherKit, dim = L.dim)
    drawBow(cam, r, L, back = false)
}

/** The bow: [back] draws the limbs and riser (behind the archer from here), otherwise the string, the arrow and the fingers on it. */
private fun DrawScope.drawBow(cam: SportCamera, r: ArRig, L: ArRangeLight, back: Boolean) {
    val g = r.grip; val f = r.way; val v = r.up; val side = f cross v; val s = cam.scale(g); val b = r.bend
    fun p(a: Float, fw: Float, sd: Float = 0f) = cam.at(g + v * a + f * fw + side * sd)
    val tipF = .05f - .085f * b; val top = g + v * .70f + f * tipF; val bot = g + v * -.70f + f * tipF
    if (back) {
        // Long rod forwards, the sight bar and its pin.
        drawLine(Color(0xFF2A2C33), p(-.06f, .03f), p(-.10f, .62f), max(1.2f, s * .011f), StrokeCap.Round); drawCircle(Color(0xFF555A66), max(1.5f, s * .018f), p(-.10f, .63f))
        drawLine(Color(0xFF8C93A3), p(.10f, .04f), p(.11f, .20f, .015f), max(1f, s * .007f), StrokeCap.Round); drawCircle(Color(0xFF7CFFB2), max(1.2f, s * .008f), p(.11f, .21f, .015f))
        for (sg in listOf(1f, -1f)) {
            val a0 = p(sg * .27f, .045f); val ctl = p(sg * .52f, .15f - .035f * b); val tip = p(sg * .70f, tipF); val hook = p(sg * .765f, .105f - .07f * b)
            arPath.reset(); arPath.moveTo(a0.x, a0.y); arPath.quadraticTo(ctl.x, ctl.y, tip.x, tip.y); arPath.quadraticTo(tip.x + (hook.x - tip.x) * .2f, tip.y + (hook.y - tip.y) * .8f, hook.x, hook.y)
            drawPath(arPath, Color(0xFF17171C), style = Stroke(max(2f, s * .030f), cap = StrokeCap.Round))
            drawPath(arPath, Color(0xFFD8344A), style = Stroke(max(1f, s * .012f), cap = StrokeCap.Round))
            drawPath(arPath, Color.White.copy(alpha = .35f), style = Stroke(max(.6f, s * .004f), cap = StrokeCap.Round))
        }
        // The riser: shaped metal with a wooden grip.
        val rt = p(.30f, .035f); val rb = p(-.30f, .035f); val gr = p(0f, -.012f)
        arPath.reset(); arPath.moveTo(rt.x, rt.y); arPath.quadraticTo(gr.x, gr.y, rb.x, rb.y)
        drawPath(arPath, Brush.linearGradient(listOf(Color(0xFF2B3038), Color(0xFF9EA7B8), Color(0xFF3A404C)), rt - Offset(s * .03f, 0f), rt + Offset(s * .03f, 0f)), style = Stroke(max(2.5f, s * .040f), cap = StrokeCap.Round))
        drawLine(Color(0xFF6B4630), p(.06f, -.005f), p(-.07f, -.005f), max(2f, s * .036f), StrokeCap.Round)
        return
    }
    val string = Color(0xFFF1EBDD).copy(alpha = if (L.dark) .8f else .95f); val sw = max(1f, s * .0045f)
    val n = cam.at(r.nock); drawLine(string, cam.at(top), n, sw, StrokeCap.Round); drawLine(string, n, cam.at(bot), sw, StrokeCap.Round)
    if (r.arrow > .02f) drawArrow3D(cam, r.nock, r.way, alpha = r.arrow)
    if (r.held > .5f && r.arrow > .3f) { val hs = cam.scale(r.hand); val o = cam.at(r.hand); drawCircle(ArArcherKit.skin.lit(-.06f).let { if (L.dim > 0f) lerp(it, Color(0xFF0B1230), L.dim) else it }, hs * .038f, o); drawCircle(ArArcherKit.skin.lit(.15f).copy(alpha = .6f), hs * .018f, o - Offset(hs * .012f, hs * .012f)) }
}

/** An arrow from its nock [tail] along [way]: carbon shaft, steel point, three vanes and an orange nock. */
private fun DrawScope.drawArrow3D(cam: SportCamera, tail: V3, way: V3, len: Float = ArArrowLength, alpha: Float = 1f, vanes: Boolean = true) {
    val tip = tail + way * len; if (!cam.sees(tip, .35f) || !cam.sees(tail, .35f)) return
    val a = cam.at(tail); val b = cam.at(tip); val s = cam.scale(tail.to(tip, .5f))
    drawLine(Color(0xFF24242C), a, b, max(1.3f, s * .0075f), StrokeCap.Round, alpha = alpha)
    drawLine(Color.White.copy(alpha = .28f), a + Offset(-.4f, -.4f), b + Offset(-.4f, -.4f), max(.6f, s * .002f), alpha = alpha)
    drawLine(Color(0xFFCFD5DE), cam.at(tip - way * .03f), b, max(1.2f, s * .009f), StrokeCap.Round, alpha = alpha)
    if (vanes) {
        val pa = (way cross ArUp).unit().let { if (it.length < .5f) V3(1f, 0f, 0f) else it }; val pb = way cross pa
        for (i in 0..2) {
            val an = i * 2f * APIf / 3f + .5f; val rad = pa * cos(an) + pb * sin(an)
            val q0 = cam.at(tail + way * .025f); val q1 = cam.at(tail + way * .11f); val q2 = cam.at(tail + way * .09f + rad * .017f); val q3 = cam.at(tail + way * .035f + rad * .021f)
            arPath.reset(); arPath.moveTo(q0.x, q0.y); arPath.lineTo(q1.x, q1.y); arPath.lineTo(q2.x, q2.y); arPath.lineTo(q3.x, q3.y); arPath.close()
            drawPath(arPath, if (i == 0) Color(0xFFFFD23A) else Color(0xFFFF4F7A), alpha = alpha)
        }
    }
    drawCircle(Color(0xFFFF8A2A), max(1f, s * .006f), a, alpha = alpha)
}

// ==================== THE RANGE ====================

private val arPath = Path()
private val arClipRound = Path()

private class ArBush(val x: Float, val z: Float, val r: Float)
private class ArTree(val x: Float, val z: Float, val high: Float, val r: Float, val tone: Float)
private val ArHedge: List<ArBush> = Random(21).let { rn -> (0 until 2).flatMap { side -> List(70) { i -> ArBush((if (side == 0) -1 else 1) * (7.2f + rn.nextFloat() * .9f), -8f + i * 2.25f + rn.nextFloat() * .6f, 1.05f + rn.nextFloat() * .45f) } } }
private val ArWoods: List<ArTree> = Random(33).let { rn -> List(46) { i -> ArTree(-62f + i * 2.8f + rn.nextFloat() * 1.6f, 30f + rn.nextFloat() * 22f, 8f + rn.nextFloat() * 6f, 2.3f + rn.nextFloat() * 1.6f, rn.nextFloat()) }.sortedByDescending { it.z } }
private class ArCloud(val a: Float, val e: Float, val w: Float)
private val ArClouds = listOf(ArCloud(-.55f, .30f, .16f), ArCloud(-.12f, .40f, .11f), ArCloud(.28f, .27f, .19f), ArCloud(.70f, .36f, .13f), ArCloud(1.05f, .24f, .17f), ArCloud(-.95f, .38f, .14f))

private fun arHaze(col: Color, L: ArRangeLight, far: Float, most: Float = .55f) = lerp(col, L.haze, (far / 210f).coerceIn(0f, most))

/** Sky, sun, clouds and far hills, all placed by the direction the camera looks, so they turn and zoom with it. */
private fun DrawScope.drawSky(cam: SportCamera, L: ArRangeLight) {
    val hz = cam.horizon; val lens = cam.lens; val w = cam.w
    drawRect(Brush.verticalGradient(listOf(L.skyTop, L.skyMid, L.skyLow), hz - lens * .75f, hz + 1f), Offset.Zero, Size(w, max(hz + 2f, 1f)))
    fun sx(a: Float): Float? { val q = a - cam.yaw; return if (cos(q) < .25f) null else w / 2 + lens * tan(q) }
    // The sun high on the left by day, low and warm at dusk.
    sx(-.62f)?.let { x -> val y = hz - lens * (if (L.dark) .07f else .46f); val r = lens * .05f
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(L.glow.copy(alpha = .55f), L.glow.copy(alpha = 0f)), Offset(x, y), r * 7f), r * 7f, Offset(x, y))
        drawCircle(L.sun, r, Offset(x, y)); drawCircle(Color.White.copy(alpha = .6f), r * .6f, Offset(x, y)) }
    for (cl in ArClouds) sx(cl.a)?.let { x -> val y = hz - lens * cl.e; val u = lens * cl.w
        val col = L.cloud.copy(alpha = if (L.dark) .30f else .72f)
        drawOval(col, Offset(x - u, y - u * .16f), Size(u * 2f, u * .34f)); drawOval(col, Offset(x - u * .55f, y - u * .34f), Size(u * 1.0f, u * .40f)); drawOval(col, Offset(x - u * .05f, y - u * .42f), Size(u * .75f, u * .44f))
        drawOval(Color.White.copy(alpha = if (L.dark) .10f else .35f), Offset(x - u * .45f, y - u * .36f), Size(u * .6f, u * .16f)) }
    // Three ridges of hills, the nearest lowest and darkest, with a soft haze at their feet.
    for (layer in 0..2) {
        val base = listOf(.052f, .034f, .020f)[layer]; val col = L.hills[layer]
        arPath.reset(); arPath.moveTo(-4f, hz + 2f); var x = -4f; val step = w / 46f
        while (x <= w + step) { val th = cam.yaw + atan((x - w / 2) / lens); val k = th * (3.5f + layer * 1.7f) + layer * 2.1f
            val hgt = lens * base * (1f + .55f * sin(k) + .30f * sin(k * 2.3f + 1f) + .12f * sin(k * 5.1f)) + lens * .0035f * (layer) * sin(th * 90f)
            arPath.lineTo(x, hz - hgt); x += step }
        arPath.lineTo(w + 4f, hz + 2f); arPath.close(); drawPath(arPath, col)
    }
    drawRect(Brush.verticalGradient(listOf(L.haze.copy(alpha = 0f), L.haze.copy(alpha = .45f)), hz - lens * .03f, hz + 1f), Offset(0f, hz - lens * .03f), Size(w, lens * .03f + 1f))
}

/** The ground and everything standing on it, the target included. [main] is false inside the scope. */
private fun DrawScope.drawGrounds(cam: SportCamera, c: ArcheryScene, L: ArRangeLight, ink: TextMeasurer, main: Boolean) {
    val d = Archery.distance(c.s); val hz = cam.horizon; val w = cam.w; val h = cam.h
    cam.ground(listOf(V3(-90f, 0f, -12f), V3(90f, 0f, -12f), V3(90f, 0f, 260f), V3(-90f, 0f, 260f)), arPath)?.let { drawPath(it, Brush.verticalGradient(listOf(L.grassFar, L.grassNear), hz, max(h, hz + 2f))) }
    // Mown bands across the range, so the eye can count the metres.
    var z = -12f; while (z < d + 40f) { cam.ground(listOf(V3(-90f, 0f, z), V3(90f, 0f, z), V3(90f, 0f, z + 4f), V3(-90f, 0f, z + 4f)), arPath)?.let { drawPath(it, L.stripe) }; z += 8f }
    // The shooting line, a waiting line behind it and faint marks every ten metres.
    cam.line(this, V3(-6.5f, .005f, 0f), V3(6.5f, .005f, 0f), .06f, Color.White.copy(alpha = .9f))
    cam.line(this, V3(-6.5f, .005f, -3f), V3(6.5f, .005f, -3f), .04f, Color.White.copy(alpha = .45f))
    var m = 10; while (m < d) { cam.line(this, V3(-5.6f, .005f, m.toFloat()), V3(5.6f, .005f, m.toFloat()), .04f, Color.White.copy(alpha = .22f)); m += 10 }
    // The light pool under the floodlights at dusk.
    if (L.dark) { val pc = cam.at(V3(0f, 0f, d - 1f)); val pr = cam.scale(V3(0f, 0f, d - 1f)) * 4.5f
        drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0x55FFD58A), Color(0x00FFD58A)), pc, pr), pc - Offset(pr, pr * .35f), Size(pr * 2f, pr * .7f)) }
    // The woods behind the target.
    for (t in ArWoods) { val p = V3(t.x, 0f, d + t.z); if (!cam.sees(p, 1f)) continue
        val s = cam.scale(p); val o = cam.at(p); if (o.x < -s * 6f || o.x > w + s * 6f) continue
        val far = cam.far(p); val top = cam.at(V3(t.x, t.high - t.r * .6f, d + t.z)); val rr = t.r * s
        drawLine(arHaze(L.trunk, L, far), o, top, max(1f, s * .35f))
        val base = arHaze(if (t.tone > .5f) L.tree else L.treeDeep, L, far, .6f)
        drawCircle(arHaze(L.treeDeep, L, far, .6f), rr, top + Offset(rr * .12f, rr * .10f)); drawCircle(base, rr * .92f, top)
        drawCircle(base, rr * .70f, top + Offset(-rr * .55f, rr * .35f)); drawCircle(base, rr * .70f, top + Offset(rr * .55f, rr * .4f))
        drawCircle(arHaze(L.treeLit, L, far, .6f).copy(alpha = .85f), rr * .45f, top - Offset(rr * .35f, rr * .35f))
    }
    // Hedges down both sides, distance boards, flags and lamps, far to near; the target among them.
    val things = ArrayList<Pair<Float, () -> Unit>>(160)
    for (b in ArHedge) if (b.z < d + 13f) things += b.z to { val p = V3(b.x, b.r * .72f, b.z); if (cam.sees(p, .6f)) { val s = cam.scale(p); val o = cam.at(p); val rr = b.r * s; if (o.x > -rr * 2 && o.x < w + rr * 2) { val far = cam.far(p)
        drawCircle(arHaze(L.hedgeDeep, L, far), rr, o + Offset(0f, rr * .12f)); drawCircle(arHaze(L.hedge, L, far), rr * .9f, o - Offset(rr * .04f, rr * .02f)); drawCircle(arHaze(L.hedgeLit, L, far).copy(alpha = .75f), rr * .5f, o - Offset(rr * .34f, rr * .38f)) } } }
    if (main) { var k = 10; while (k < d - 3) { val kk = k; things += kk.toFloat() to { drawBoard(cam, kk, L, ink) }; k += 10 } }
    val wind = Archery.wind(c.s)
    for (fz in listOf(d * .3f, d * .62f, d + .8f)) for (sd in listOf(-3.4f, 3.4f)) things += fz to { drawWindFlag(cam, V3(sd, 0f, fz), wind, c.clock, L) }
    if (L.dark) for (sd in listOf(-4.8f, 4.8f)) things += (d - 4f) to { drawLamp(cam, V3(sd, 0f, d - 4f), sd) }
    things += d to { drawTarget(cam, c, L, d) }
    things.sortByDescending { it.first }; for ((_, draw) in things) draw()
}

/** A post with a white board and the metres on it. */
private fun DrawScope.drawBoard(cam: SportCamera, metres: Int, L: ArRangeLight, ink: TextMeasurer) {
    val base = V3(-4.6f, 0f, metres.toFloat()); if (!cam.sees(base, .8f)) return
    val s = cam.scale(V3(-4.6f, .8f, metres.toFloat())); if (s < 4f) return
    cam.line(this, base, base + V3(0f, .85f, 0f), .07f, Color(0xFF7A5434))
    val a = cam.at(V3(-4.86f, 1.15f, metres.toFloat())); val b = cam.at(V3(-4.34f, .78f, metres.toFloat()))
    val r = Rect(min(a.x, b.x), min(a.y, b.y), max(a.x, b.x), max(a.y, b.y)); if (r.width < 6f) return
    drawRoundRect(Color.Black.copy(alpha = .25f), r.topLeft + Offset(r.width * .05f, r.height * .08f), r.size, CornerRadius(r.height * .12f))
    drawRoundRect(if (L.dark) Color(0xFFDCD8D0) else Color(0xFFF7F5EE), r.topLeft, r.size, CornerRadius(r.height * .12f))
    if (r.height > 11f) { val t = ink.measure("$metres", TextStyle(Color(0xFF2B2B33), fontSize = (r.height * .62f / density / fontScale).sp, fontWeight = FontWeight.Black)); drawText(t, topLeft = r.center - Offset(t.size.width / 2f, t.size.height / 2f)) }
}

private fun DrawScope.drawLamp(cam: SportCamera, base: V3, side: Float) {
    if (!cam.sees(base, .8f)) return
    val top = base + V3(0f, 7f, 0f); cam.line(this, base, top, .12f, Color(0xFF3B3F4C)); val head = top + V3(-side * .08f, .1f, 0f); val o = cam.at(head); val s = cam.scale(head)
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0x99FFE2A8), Color(0x00FFE2A8)), o, s * 2.6f), s * 2.6f, o)
    drawRoundRect(Color(0xFF2A2D36), o - Offset(s * .35f, s * .18f), Size(s * .7f, s * .36f), CornerRadius(s * .08f)); drawRoundRect(Color(0xFFFFF1C8), o - Offset(s * .28f, s * .02f), Size(s * .56f, s * .14f), CornerRadius(s * .05f))
}

private fun DrawScope.drawWindFlag(cam: SportCamera, base: V3, wind: Float, t: Float, L: ArRangeLight) {
    if (!cam.sees(base, .6f)) return
    val top = base + V3(0f, 3.2f, 0f); cam.line(this, base, top, .05f, if (L.dark) Color(0xFFB8B8C4) else Color(0xFFE6E6EA))
    val k = (abs(wind) / 6f).coerceIn(.08f, 1f); val dirX = if (wind >= 0f) 1f else -1f
    val a = cam.at(top); val sc = cam.scale(top); if (a.x < -sc * 3 || a.x > cam.w + sc * 3) return
    val len = sc * (.45f + .55f * k); val drop = sc * .6f * (1f - k); val f = sin(t * (4f + 7f * k) + base.z) * sc * .06f
    arPath.reset(); arPath.moveTo(a.x, a.y)
    arPath.quadraticTo(a.x + dirX * len * .5f, a.y + drop * .5f + f, a.x + dirX * len, a.y + drop + f * .5f); arPath.lineTo(a.x + dirX * len * .9f, a.y + drop + sc * .2f + f)
    arPath.quadraticTo(a.x + dirX * len * .4f, a.y + sc * .26f + drop * .5f - f, a.x, a.y + sc * .26f); arPath.close()
    drawPath(arPath, Brush.linearGradient(listOf(Color(0xFFFF8A2A), Color(0xFFFF5A3A)), a, a + Offset(dirX * len, 0f)))
    drawLine(Color.White.copy(alpha = .55f), a + Offset(dirX * len * .30f, sc * .03f + f * .4f), a + Offset(dirX * len * .30f, sc * .22f + f * .4f), max(1f, sc * .05f))
}

/** The target on its stand: a thick straw boss and a paper face, with the arrows in it. It rocks when hit. */
private fun DrawScope.drawTarget(cam: SportCamera, c: ArcheryScene, L: ArRangeLight, d: Float) {
    val since = c.clock - c.hitAt; val rock = if (since in 0f..1.4f) exp(-since * 5f) * sin(since * 34f) * .022f else 0f
    val tx = Archery.targetX(c.s, c.clock) + rock; val mid = V3(tx, Archery.MIDDLE, d); if (!cam.sees(mid, .5f)) return
    val far = cam.far(mid); val ps = cam.scale(mid); val pc = cam.at(mid)
    val sw = Archery.swing(c.s); if (sw > 0f) cam.line(this, V3(-sw - 1.2f, .22f, d + .3f), V3(sw + 1.2f, .22f, d + .3f), .07f, Color(0xFF6E6E78))
    // Shadow, then the back leg and the two front legs.
    val sh = cam.at(V3(tx + .45f, 0f, d + .55f)); drawOval(L.shade, sh - Offset(ps * 1.05f, ps * .14f), Size(ps * 2.1f, ps * .28f))
    val wood = arHaze(Color(0xFF8A5E36), L, far, .3f); val woodDark = arHaze(Color(0xFF5E3E24), L, far, .3f)
    cam.line(this, V3(tx, 0f, d + 1.15f), V3(tx, 1.95f, d + .22f), .075f, woodDark)
    for (leg in listOf(-.62f, .62f)) cam.line(this, V3(tx + leg, 0f, d + .42f), V3(tx + leg * .32f, 2.05f, d + .14f), .08f, wood)
    // The boss: a thick round of straw, its side in shade.
    val back = cam.at(V3(tx, Archery.MIDDLE, d + .28f)); val br = ps * .80f
    drawCircle(arHaze(Color(0xFF9C7A3C), L, far, .3f), br * .99f, back)
    drawLine(arHaze(Color(0xFF9C7A3C), L, far, .3f), pc, back, br * 2f * .98f)
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(arHaze(Color(0xFFEBCF84), L, far, .3f), arHaze(Color(0xFFC09A50), L, far, .3f)), pc - Offset(br * .35f, br * .4f), br * 1.5f), br, pc)
    if (ps > 30f) for (k in 0..22) { val a = k * .29f; drawLine(Color(0xFF8C6C32).copy(alpha = .35f), pc + Offset(cos(a), sin(a)) * (br * .78f), pc + Offset(cos(a + .22f), sin(a + .22f)) * (br * .97f), max(.8f, ps * .006f)) }
    // The face: ten rings, thin lines between, the X in the middle.
    for (ring in 10 downTo 1) { val rr = ps * Archery.FACE * ring / 10f; drawCircle(RingColours[10 - ring], rr, pc); if (ps > 14f) drawCircle(if (ring in 3..4) Color.White.copy(alpha = .55f) else Color.Black.copy(alpha = .30f), rr, pc, style = Stroke(max(.6f, ps * .0028f))) }
    if (ps > 14f) { drawCircle(Color.Black.copy(alpha = .35f), ps * Archery.FACE / 20f, pc, style = Stroke(max(.5f, ps * .002f))); drawLine(Color.Black.copy(alpha = .4f), pc - Offset(ps * .01f, 0f), pc + Offset(ps * .01f, 0f), max(.5f, ps * .002f)); drawLine(Color.Black.copy(alpha = .4f), pc - Offset(0f, ps * .01f), pc + Offset(0f, ps * .01f), max(.5f, ps * .002f)) }
    // Paper sheen from the upper left, and the whole face a touch dimmer at dusk outside the floodlight.
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .20f), Color.White.copy(alpha = 0f)), pc - Offset(ps * .25f, ps * .3f), ps * .7f), ps * Archery.FACE, pc)
    drawCircle(L.haze.copy(alpha = (far / 210f).coerceIn(0f, .25f)), ps * Archery.FACE, pc)
    // A ring of light where the last arrow went in.
    if (since in 0f..0.5f) { val o = cam.at(c.hitPlace + V3(rock, 0f, -.01f)); val k = since / .5f; drawCircle(Color.White.copy(alpha = .7f * (1f - k)), ps * (.04f + .22f * k), o, style = Stroke(ps * .018f * (1f - k) + 1f)) }
    for ((h, at) in c.stuck) drawStuckArrow(cam, V3(tx + h.x, Archery.MIDDLE + h.y, d), arrival(d, h), c.clock - at)
}

private fun DrawScope.drawStuckArrow(cam: SportCamera, tip: V3, way: V3, since: Float) {
    val wob = if (since in 0f..2f) exp(-since * 4f) * sin(since * 42f) * .05f else 0f
    val bent = (way + V3(wob, -wob * .5f, 0f)).unit()
    val tail = tip - bent * (ArArrowLength - .07f); if (!cam.sees(tail, .3f)) return
    val a = cam.at(tip); val s = cam.scale(tip); drawCircle(Color.Black.copy(alpha = .35f), max(1f, s * .009f), a)
    drawArrow3D(cam, tail, bent, ArArrowLength - .07f)
}

// ==================== THE WHOLE PICTURE ====================

private fun DrawScope.drawArcheryFrame(c: ArcheryScene, ink: TextMeasurer, L: ArRangeLight, chips: Boolean) {
    val cam = c.cam
    drawSky(cam, L); drawGrounds(cam, c, L, ink, true)
    // The archer and a quiver of the arrows still to shoot, when we are on the line.
    if (cam.eye.z < 1f) { drawArcher(c, L); drawQuiver(c, L) }
    c.flying?.let { val k = c.flown(); val p = c.path(k); val way = c.heading(k)
        for (j in 1..9) { val a = c.path((k - j * .012f).coerceAtLeast(0f)) - way * ArArrowLength; val b = c.path((k - (j - 1) * .012f).coerceAtLeast(0f)) - way * ArArrowLength; if (cam.sees(a, .4f) && cam.sees(b, .4f)) drawLine(Color.White.copy(alpha = .30f * (1f - j / 10f)), cam.at(a), cam.at(b), max(1f, cam.scale(b) * .006f), StrokeCap.Round) }
        drawArrow3D(cam, p - way * ArArrowLength, way) }
    // The sight's spot on the range while drawing: small, because the target is far away.
    if (c.drawing && c.raise > .6f) { val d = Archery.distance(c.s); val (sx, sy) = Archery.swayAt(c.s, c.held, c.clock); val o = cam.at(V3(c.aimX + sx, Archery.MIDDLE + c.aimY + sy, d)); val r = 4.dp.toPx()
        drawCircle(Color.Black.copy(alpha = .45f), r * 1.5f, o, style = Stroke(r * .7f)); drawCircle(Color(0xFF7CFFB2), r * 1.5f, o, style = Stroke(r * .35f)); drawCircle(Color(0xFF7CFFB2), r * .35f, o) }
    if (chips) drawWindChip(ink, Archery.wind(c.s), Archery.distance(c.s))
    drawSightScope(c, ink, L)
    drawShout(ink, c.shout, c.clock - c.shoutAt, Offset(size.width / 2, size.height * .22f), min(size.width * .15f, size.height * .1f), c.shoutColour)
}

/** A quiver pushed into the ground beside the archer, holding the arrows still to shoot. */
private fun DrawScope.drawQuiver(c: ArcheryScene, L: ArRangeLight) {
    val cam = c.cam; val s0 = c.s; val left = (if (s0.endless) Archery.PER_END else Archery.ARROWS) - s0.shot - (if (c.flying != null || (c.drawing && c.raise > .6f)) 1 else 0)
    val base = V3(.95f, 0f, -.65f); val top = V3(1.0f, .78f, -.62f); if (!cam.sees(base, .6f)) return
    val s = cam.scale(top); val g = cam.at(base); drawOval(L.shade, g - Offset(s * .14f, s * .03f), Size(s * .34f, s * .07f))
    for (i in 0 until left.coerceAtLeast(0)) { val ox = (i % 3 - 1) * .03f; val oz = (i / 3) * .03f - .015f; val tail = top + V3(ox, .30f + (i % 2) * .03f, oz); drawArrow3D(cam, tail, (top + V3(ox * .5f, -.2f, oz) - tail).unit(), .5f) }
    cam.line(this, base, top, .11f, Color(0xFF5A3A26), StrokeCap.Round); cam.line(this, base.to(top, .1f) + V3(-.02f, 0f, -.03f), top + V3(-.02f, 0f, -.03f), .03f, Color(0xFF8A5E3E)); cam.line(this, top, top + V3(.002f, .01f, 0f), .13f, Color(0xFF3E2718), StrokeCap.Round)
    cam.line(this, base.to(top, .35f), base.to(top, .4f), .115f, Color(0xFFD8344A))
}

/** The round scope in the corner: the target close up, the sight pin in the middle, the draw shown round its rim. */
private fun DrawScope.drawSightScope(c: ArcheryScene, ink: TextMeasurer, L: ArRangeLight) {
    val R = min(size.width, size.height) * .2f; c.scopeR = R
    val k = glide(c.lens, 0f, 1f); if (k <= .01f) return
    val m = 12.dp.toPx(); val ctr = Offset(size.width - R - m, R + m + 4.dp.toPx()); val d = Archery.distance(c.s)
    val (sx, sy) = Archery.swayAt(c.s, c.held, c.clock)
    val sc = c.scope; sc.zoom = .40f * d / (2f * Archery.FACE); sc.mid = .5f; sc.fit(Size(2 * R, 2 * R)); sc.look(V3(.05f, 1.56f, 0f), V3(c.aimX + sx, Archery.MIDDLE + c.aimY + sy, d))
    val grow = .55f + .45f * k
    drawIntoCanvas { it.saveLayer(Rect(ctr.x - R * 1.2f, ctr.y - R * 1.2f, ctr.x + R * 1.2f, ctr.y + R * 1.25f), Paint().apply { alpha = k }) }
    withTransform({ scale(grow, grow, ctr) }) {
        drawCircle(Color.Black.copy(alpha = .32f), R * 1.06f, ctr + Offset(0f, R * .06f))
        arClipRound.reset(); arClipRound.addOval(Rect(ctr, R))
        clipPath(arClipRound) { translate(ctr.x - R, ctr.y - R) {
            drawSky(sc, L); drawGrounds(sc, c, L, ink, false)
            if (c.hint) { val (hx, hy) = Archery.aimFor(c.s, c.clock); val o = sc.at(V3(hx, Archery.MIDDLE + hy, d)); val r = R * .075f
                drawCircle(Color.Black.copy(alpha = .4f), r, o, style = Stroke(r * .34f)); drawCircle(Color(0xFFFFD23A), r, o, style = Stroke(r * .2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(r * .45f, r * .3f)))); drawCircle(Color(0xFFFFD23A), r * .2f, o) }
            drawCircle(com.topgames.ui.SafeBrush.radialGradient(.72f to Color.Transparent, 1f to Color.Black.copy(alpha = .45f), center = Offset(R, R), radius = R), R, Offset(R, R))
        } }
        // The sight pin: a ring and a dot, red when the bow has been held too long and shakes.
        val shake = Archery.sway(c.s, c.held) > Archery.sway(c.s, 0f) * 1.2f; val pin = if (shake) Color(0xFFFF6A5A) else Color(0xFF7CFFB2); val pr = R * .10f
        drawLine(Color.Black.copy(alpha = .5f), ctr - Offset(R, 0f), ctr - Offset(pr * 1.6f, 0f), R * .012f); drawLine(Color.Black.copy(alpha = .5f), ctr + Offset(pr * 1.6f, 0f), ctr + Offset(R, 0f), R * .012f)
        drawLine(Color.Black.copy(alpha = .5f), ctr - Offset(0f, R), ctr - Offset(0f, pr * 1.6f), R * .012f); drawLine(Color.Black.copy(alpha = .5f), ctr + Offset(0f, pr * 1.6f), ctr + Offset(0f, R), R * .012f)
        drawCircle(Color.Black.copy(alpha = .45f), pr, ctr, style = Stroke(pr * .38f)); drawCircle(pin, pr, ctr, style = Stroke(pr * .18f)); drawCircle(Color.Black.copy(alpha = .45f), pr * .26f, ctr); drawCircle(pin, pr * .17f, ctr)
        // The rim, with the draw filling round it: gold while drawing, green when full.
        drawCircle(Brush.linearGradient(listOf(Color(0xFF5A6070), Color(0xFF1C1F27), Color(0xFF3A3F4C)), ctr - Offset(R, R), ctr + Offset(R, R)), R * 1.04f, ctr, style = Stroke(R * .09f))
        drawCircle(Color.White.copy(alpha = .22f), R * .99f, ctr, style = Stroke(R * .012f))
        val full = c.power >= 1f
        drawArc(if (full) Color(0xFF7CFFB2) else Color(0xFFFFC94A), -90f, 360f * c.power, false, ctr - Offset(R * 1.04f, R * 1.04f), Size(R * 2.08f, R * 2.08f), style = Stroke(R * .05f, cap = StrokeCap.Round))
    }
    drawIntoCanvas { it.restore() }
}

private fun DrawScope.drawWindChip(ink: TextMeasurer, wind: Float, d: Float) {
    val calm = abs(wind) < .05f; val text = if (calm) "No wind" else "${(abs(wind) * 10).toInt() / 10f} m/s"
    val m = ink.measure(text, TextStyle(Color.White, fontSize = (14.dp.toPx() / density / fontScale).sp, fontWeight = FontWeight.Black)); val pad = 10.dp.toPx(); val arrow = 22.dp.toPx()
    val box = Size(m.size.width + pad * 3 + arrow, m.size.height + pad); val o = Offset(12.dp.toPx(), 12.dp.toPx())
    drawRoundRect(Color(0xFF15201A).copy(alpha = .70f), o, box, CornerRadius(box.height / 2))
    val c = o + Offset(pad + arrow / 2, box.height / 2); val dx = if (wind >= 0f) 1f else -1f; val stroke = 3.dp.toPx()
    if (!calm) { drawLine(Color(0xFFFFB04A), c - Offset(dx * arrow * .45f, 0f), c + Offset(dx * arrow * .45f, 0f), stroke, StrokeCap.Round); drawLine(Color(0xFFFFB04A), c + Offset(dx * arrow * .45f, 0f), c + Offset(dx * arrow * .12f, -arrow * .27f), stroke, StrokeCap.Round); drawLine(Color(0xFFFFB04A), c + Offset(dx * arrow * .45f, 0f), c + Offset(dx * arrow * .12f, arrow * .27f), stroke, StrokeCap.Round) }
    else drawCircle(Color(0xFF7CFFB2), 4.dp.toPx(), c)
    drawText(m, topLeft = o + Offset(pad * 2 + arrow, pad / 2))
}

// ==================== HOW TO PLAY AND COVER ====================

private fun guideRange(level: Int, seed: Int = 7): ArcheryScene = ArcheryScene(ArcheryState(level, seed))
private fun DrawScope.guideCamera(c: ArcheryScene, aiming: Boolean) { c.cam.fit(size); val (e, t, z) = restView(c, aiming); c.cam.zoom = z; c.cam.fit(size); c.cam.look(e, t) }
private fun guideLight() = if (Look.dark) ArDuskRange else ArDayRange

internal val ArcheryGuide = listOf(
    GuidePage("Hold to draw", "Touch and hold: the archer draws the bow. When the ring round the scope is full, the draw is full.", 3.2f) { t, ink ->
        val c = guideRange(1); c.clock = t; c.drawing = t > .5f; c.raise = glide(t, .5f, .8f); c.power = ((t - .6f) / .85f).coerceIn(0f, 1f); c.held = (t - .6f).coerceAtLeast(0f); c.lens = glide(t, .5f, .7f)
        guideCamera(c, t > .5f); drawArcheryFrame(c, ink, guideLight(), false)
        drawFinger(Offset(size.width * .66f, size.height * .80f), size.height * .14f, 1f, t > .5f)
    },
    GuidePage("Slide to aim", "Slide your finger to move the sight in the scope. Let go to shoot.", 3.4f) { t, ink ->
        val c = guideRange(1); c.clock = t; c.drawing = true; c.raise = 1f; c.power = 1f; c.held = 1f; c.lens = 1f
        c.aimX = .22f * sin(t * 1.6f); c.aimY = .12f * cos(t * 1.2f); guideCamera(c, true); drawArcheryFrame(c, ink, guideLight(), false)
        drawFinger(Offset(size.width * (.66f + .08f * sin(t * 1.6f)), size.height * (.80f - .04f * cos(t * 1.2f))), size.height * .14f, 1f, true)
    },
    GuidePage("Aim high, into the wind", "Far away the arrow falls, and the wind blows it. Aim above the gold and towards the wind.", 3.6f) { t, ink ->
        val c = guideRange(9, 5); val d = Archery.distance(c.s); val (ax, ay) = Archery.aimFor(c.s, 0f); c.aimX = ax; c.aimY = ay
        if (t < 1.8f) { c.clock = t; c.drawing = true; c.raise = 1f; c.power = 1f; c.held = 1f; c.lens = glide(t, 0f, .2f); c.hint = true; guideCamera(c, true) }
        else { val hit = Archery.land(c.s, ax, ay, 1f, 0f); c.raise = 1f; c.clock = 0f; c.drawing = true; val r = c.rig(); c.drawing = false
            c.tip0 = r.nock + r.way * ArArrowLength; c.flying = hit; c.flyD = d; c.flyLong = Archery.flight(d, 1f); c.released = 0f
            c.clock = ((t - 1.8f) / 1.2f).coerceAtMost(1f) * c.flyLong
            if (t > 3.0f) { c.hitPlace = c.hitWorld(); c.flying = null; val at = c.clock - (t - 3.0f); c.stuck += hit to at; c.hitAt = at }
            guideCamera(c, false) }
        drawArcheryFrame(c, ink, guideLight(), true)
        // The guide alone shows the arc the arrow takes, as a dotted line.
        if (t >= 1.8f) { val hit = Archery.land(c.s, ax, ay, 1f, 0f); c.flying = hit; val upto = ((t - 1.8f) / 1.2f).coerceIn(0f, 1f)
            for (i in 0..40) { val k = i / 40f; if (k > upto) break; drawCircle(Color.White.copy(alpha = .85f), max(1.5f, 2.2f * density * (1f - k * .5f)), c.cam.at(c.path(k))) }; c.flying = null }
    },
    GuidePage("Gold is ten", "Rings score 1 outside to 10 in the gold. Reach the points with six arrows to win the level.", 3.2f) { t, ink ->
        val c = guideRange(1); c.clock = t; val d = Archery.distance(c.s); c.cam.zoom = 1.40f; c.cam.fit(size); c.cam.look(V3(1.25f, Archery.MIDDLE + .45f, d - 2.4f), V3(0f, Archery.MIDDLE, d))
        listOf(ArrowHit(.02f, .03f, 10, 0f), ArrowHit(-.09f, .05f, 9, 0f), ArrowHit(.13f, -.10f, 8, 0f)).forEachIndexed { i, h -> val at = .4f + i * .7f; if (t > at) { c.stuck += h to at; c.hitAt = at; c.hitPlace = V3(h.x, Archery.MIDDLE + h.y, d) } }
        drawArcheryFrame(c, ink, guideLight(), false)
        val last = c.stuck.lastOrNull(); if (last != null) drawShout(ink, if (last.first.score == 10) "Bullseye!" else "${last.first.score}", t - last.second, Offset(size.width / 2, size.height * .2f), min(size.width * .15f, size.height * .1f), if (last.first.score >= 9) Color(0xFFFFD34D) else Color(0xFFFF8C7A))
    }
)

internal fun DrawScope.drawArcheryCover() {
    val h = min(size.width, size.height) * .9f; val c = center
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF8BCB7A), Color(0xFF2F6B3A)), c - Offset(0f, h * .2f), h * .7f), h * .5f, c)
    val pc = c + Offset(-h * .04f, -h * .02f); val ps = h * .62f
    for (ring in 10 downTo 1) drawCircle(RingColours[10 - ring], ps * Archery.FACE * ring / 10f, pc)
    val tip = pc + Offset(h * .03f, -h * .02f); val tail = tip + Offset(h * .30f, h * .22f); drawLine(Color.Black.copy(alpha = .3f), tip + Offset(h * .01f, h * .02f), tail + Offset(h * .01f, h * .02f), h * .03f); drawLine(Color(0xFF2B2B33), tip, tail, h * .025f, StrokeCap.Round)
    for (sg in listOf(-1f, 1f)) drawLine(if (sg > 0) Color(0xFFFF4F7A) else Color(0xFFFFD23A), tail, tail + Offset(h * (.03f - sg * .06f), h * (.10f + sg * .02f)), h * .045f, StrokeCap.Round)
    drawCircle(Color.White.copy(alpha = .85f), h * .5f, c, style = Stroke(h * .022f))
}
