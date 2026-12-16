package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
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
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val APIf = PI.toFloat()
private val RingColours = listOf(Color(0xFFF7F4EC), Color(0xFFF7F4EC), Color(0xFF26262B), Color(0xFF26262B), Color(0xFF2E8BD8), Color(0xFF2E8BD8), Color(0xFFE23B3B), Color(0xFFE23B3B), Color(0xFFFFD23A), Color(0xFFFFD23A))
private fun ringColour(score: Int) = if (score <= 0) Color(0xFF8A8A8A) else RingColours[score - 1]

private class ArcheryScene(var s: ArcheryState) {
    val cam = SportCamera(); val man = CameraMan(V3(0f, 1.5f, 0f), V3(0f, 1.3f, 18f), 1.5f); var home = true
    var clock = 0f; var drawing = false; var power = 0f; var held = 0f; var aimX = 0f; var aimY = 0f
    var flying: ArrowHit? = null; var flyT = 0f; var flyLong = 1f; var fromX = 0f; var released = 0f; var hitAt = -9f; var lastStuck = -1
    var shout = ""; var shoutAt = -9f; var shoutColour = Color.White
    /** Arrows in the face for this end, and when each went in (for the quiver). */
    val stuck = ArrayList<Pair<ArrowHit, Float>>()
}

@Composable
internal fun ArcheryGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { ArcheryRange(game, state, store, endless) }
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
    var note by remember(session) { mutableStateOf(if (now.shot == 0 && now.end == 0) "Hold to draw the bow, slide to aim, let go to shoot" else "") }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    var busy by remember(session) { mutableStateOf(false) }

    fun release() {
        val c = scene; if (busy || finished) return
        val (sx, sy) = Archery.swayAt(now, c.held, c.clock); val hit = Archery.land(now, c.aimX + sx, c.aimY + sy, c.power, c.clock)
        val before = now; val after = Archery.shoot(before, hit); now = after; busy = true; note = ""
        c.flying = hit; c.flyT = 0f; c.flyLong = Archery.flight(Archery.distance(before), c.power); c.fromX = 0f; c.released = c.clock; c.drawing = false
        store.playClip("arrow_release.wav", 0, .55f + .4f * c.power); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        scope.launch {
            val watch = max(c.flyLong * (if (Archery.distance(before) > 26f) 2.2f else 1f), .45f); delay((watch * 1000).toLong())
            c.hitAt = c.clock; c.stuck += hit to c.clock; c.flying = null
            store.playClip("arrow_hit.wav", if (hit.score == 0) -5 else 0, if (hit.score == 0) .4f else .8f)
            val (word, col) = when { hit.score == 10 && Archery.isX(hit.x, hit.y) -> "X!" to Color(0xFFFFD34D); hit.score == 10 -> "10!" to Color(0xFFFFD34D); hit.score >= 8 -> "${hit.score}" to Color(0xFFFF8C7A); hit.score > 0 -> "${hit.score}" to Color.White; else -> "Miss" to Color(0xFFB0B0B0) }
            c.shout = word; c.shoutAt = c.clock; c.shoutColour = col
            if (hit.score >= 9) { store.playClip("crowd_clap.wav", gain = .3f); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
            if (endless) store.updateVaultBestScore(game, after.best)
            delay(1300)
            if (!endless && after.over) { finished = true; shown = after; delay(400)
                val g = Archery.goal(after.level); if (after.total >= g) { cheer = "${after.total} points"; store.playEffect(FoleyEffect.SUGAR_WIN); delay(500); store.recordVaultWin(game, 100 + after.total * 3 + level * 10, "${after.total} points!", Archery.stars(after)) }
                else store.recordVaultLoss(game, "${after.total} points", "You needed ${g}. Aim into the wind, and shoot before the bow starts to shake")
                return@launch }
            if (endless && after.hits.isEmpty()) {
                val made = before.hits.sumOf { it.score } + hit.score
                if (after.end > before.end) { cheer = "End ${before.end + 1}: $made"; delay(900); cheer = null } else { note = "$made is under ${Archery.cut(before.end)}. The run was ${before.run + hit.score}"; c.shout = "" }
                c.stuck.clear()
            }
            shown = after; c.s = after; c.home = true; busy = false
        }
    }

    SportLoop(clock, true) { dt ->
        val c = scene; c.clock += dt
        if (c.drawing) { c.power = (c.power + dt / .85f).coerceAtMost(1f); c.held += dt }
        if (c.flying != null) c.flyT += dt
        c.s = shown; filmArchery(c, dt)
    }

    SportTable(
        top = { m, _ ->
            val s = shown
            if (endless) GoalCard(m, "End ${s.end + 1}  ·  ${Archery.distance(s).toInt()} m  ·  ${Archery.cut(s.end)} to go on", "Run ${s.run}", badge = "${s.best}", badgeLabel = "best", middle = { ArrowRow(s.hits, Archery.PER_END) })
            else GoalCard(m, "${Archery.distance(s).toInt()} m  ·  ${Archery.goal(s.level)} to win", "${s.total} points", progress = s.total / Archery.goal(s.level).toFloat(), badge = "${Archery.ARROWS - s.shot}", badgeLabel = "arrows", middle = { ArrowRow(s.hits, Archery.ARROWS) })
        },
        tools = { m, wide -> ToolGrid(m, wide, { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !busy && !scene.drawing) }) }, slim = .52f, broad = 1.6f
    ) { _ ->
        Box(Modifier.fillMaxSize().sportFrame().clipToBounds()) {
            Spacer(Modifier.fillMaxSize().drawWithCache { val pic = bake(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1)) { drawForestBack(this.size) }; onDrawBehind { drawImage(pic) } })
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Archery range, ${Archery.distance(shown).toInt()} metres. ${shown.total} points. Hold to draw, slide to aim, let go to shoot" }.pointerInput(session) {
                awaitEachGesture {
                    val down = awaitFirstDown(); down.consume(); val c = scene; if (busy || finished) return@awaitEachGesture
                    c.drawing = true; c.power = 0f; c.held = 0f; store.playClip("arrow_draw.wav", 0, .6f); var last = down.position
                    while (true) {
                        val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume()
                        val per = c.cam.scale(V3(0f, Archery.MIDDLE, Archery.distance(c.s))).coerceAtLeast(1f); val d = ch.position - last; last = ch.position
                        c.aimX = (c.aimX + d.x / per * .55f).coerceIn(-2.5f, 2.5f); c.aimY = (c.aimY - d.y / per * .55f).coerceIn(-1.5f, 2f)
                        if (!ch.pressed) break
                    }
                    if (c.power < .25f) { c.drawing = false; c.power = 0f; note = "Hold a moment longer to draw the bow" } else release()
                }
            }) {
                clock.frame; val c = scene; if (c.home) { c.home = false; val (e, t, z) = archeryView(c, false); c.man.jump(e, t, z) }; c.man.set(c.cam, size)
                drawRange(c, ink)
                drawShout(ink, c.shout, c.clock - c.shoutAt, Offset(size.width / 2, size.height * .2f), min(size.width * .16f, size.height * .11f), c.shoutColour)
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer); if (cheer == null) NotePill(note, Alignment.BottomCenter)
        }
    }
}

/** The arrows of the round as small marks in the colour of the ring they hit. */
@Composable
private fun ArrowRow(hits: List<ArrowHit>, n: Int) = Row(Modifier.fillMaxWidth().height(14.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
    for (i in 0 until n) { val h = hits.getOrNull(i); Box(Modifier.size(13.dp).clip(CircleShape).background(if (h == null) Look.InkSoft.copy(alpha = .18f) else ringColour(h.score))) }
}

private fun archeryView(c: ArcheryScene, aiming: Boolean): Triple<V3, V3, Float> {
    val d = Archery.distance(c.s); val tx = Archery.targetX(c.s, c.clock)
    val wide = .085f * d / (c.cam.h / c.cam.w.coerceAtLeast(1f)).coerceIn(1f, 2f) * 1.6f
    val close = .40f * d
    return if (aiming) Triple(V3(0f, 1.5f, 0f), V3(tx * .9f + c.aimX * .3f, Archery.MIDDLE + c.aimY * .3f, d), close) else Triple(V3(0f, 1.62f, -.6f), V3(tx * .5f, Archery.MIDDLE - .05f, d), wide.coerceAtLeast(1.4f))
}

private fun filmArchery(c: ArcheryScene, dt: Float) {
    val f = c.flying; val d = Archery.distance(c.s)
    if (f != null && d > 26f) { // Ride behind the arrow, then stop short of the target.
        val p = arrowAt(c, (c.flyT / (c.flyLong * 2.2f)).coerceAtMost(1f)); val eye = V3(p.x * .8f, p.y + .12f, min(p.z - 1.6f, d - 3.2f))
        c.man.follow(eye, V3(Archery.targetX(c.s, c.clock) * .8f, Archery.MIDDLE, d), 2.6f, dt, 6f); return
    }
    if (c.hitAt > 0f && c.clock - c.hitAt < 1.2f && d > 26f) { c.man.follow(V3(c.man.eye.x, Archery.MIDDLE + .2f, d - 3.2f), V3(Archery.targetX(c.s, c.clock), Archery.MIDDLE, d), 2.4f, dt, 4f); return }
    val (e, t, z) = archeryView(c, c.drawing); c.man.follow(e, t, z, dt, if (c.drawing) 3.2f else 2.2f)
}

/** Where the arrow is at [k] of its flight, 0..1. */
private fun arrowAt(c: ArcheryScene, k: Float): V3 {
    val f = c.flying ?: return V3.Zero; val d = Archery.distance(c.s); val tx = Archery.targetX(c.s, c.released + c.flyLong)
    val end = V3(tx + f.x, Archery.MIDDLE + f.y, d); val start = V3(.05f, 1.45f, .4f); val arc = .5f * GRAVITY * c.flyLong * c.flyLong * k * (1f - k)
    return start.to(end, k) + V3(0f, arc, 0f)
}

// ==================== DRAWING ====================

private val arPath = Path()

/** Sky, far hills and a line of trees: drawn once. */
private fun DrawScope.drawForestBack(size: Size) {
    drawRect(Brush.verticalGradient(listOf(Color(0xFF8EC5F0), Color(0xFFCFE7F5), Color(0xFFEFF5E4)), 0f, size.height * .6f))
    val r = Random(11)
    for (layer in 0..2) { val base = size.height * (.40f + .05f * layer); val col = listOf(Color(0xFF9DBFA8), Color(0xFF6E9E78), Color(0xFF3F7550))[layer]
        arPath.reset(); arPath.moveTo(0f, size.height); var x = 0f; arPath.lineTo(0f, base)
        while (x < size.width + 20f) { val w = size.width * (.03f + .03f * r.nextFloat()) * (1f + layer * .3f); val h = size.height * (.05f + .06f * r.nextFloat()) * (1f + layer * .4f); arPath.lineTo(x + w / 2, base - h); arPath.lineTo(x + w, base - h * .25f); x += w * .8f }
        arPath.lineTo(size.width, size.height); arPath.close(); drawPath(arPath, col) }
}

private fun DrawScope.drawRange(c: ArcheryScene, ink: TextMeasurer) {
    val cam = c.cam; val d = Archery.distance(c.s); val hz = cam.horizon
    // Grass, mown in stripes towards the target, with the far woods' edge.
    cam.ground(listOf(V3(-30f, 0f, -2f), V3(30f, 0f, -2f), V3(30f, 0f, 120f), V3(-30f, 0f, 120f)), arPath)?.let { drawPath(it, Brush.verticalGradient(listOf(Color(0xFF6FAE52), Color(0xFF4F9440), Color(0xFF3F8436)), hz, size.height)) }
    for (i in -6..6) if (i % 2 == 0) cam.ground(listOf(V3(i * 1.2f, 0f, -2f), V3(i * 1.2f + 1.2f, 0f, -2f), V3(i * 1.2f + 1.2f, 0f, 120f), V3(i * 1.2f, 0f, 120f)), arPath)?.let { drawPath(it, Color.White.copy(alpha = .05f)) }
    // Distance lines every ten metres.
    for (z in 10..90 step 10) cam.line(this, V3(-6f, .01f, z.toFloat()), V3(6f, .01f, z.toFloat()), .04f, Color.White.copy(alpha = .35f))
    // Wind flags on poles beside the range, blowing as the wind does.
    val w = Archery.wind(c.s)
    for (z in listOf(d * .3f, d * .65f)) for (side in listOf(-3.2f, 3.2f)) drawWindFlag(cam, V3(side, 0f, z), w, c.clock)
    // The target on its stand, and a straw boss behind the face.
    val tx = Archery.targetX(c.s, c.clock); val mid = V3(tx, Archery.MIDDLE, d)
    if (Archery.swing(c.s) > 0f) cam.line(this, V3(-Archery.swing(c.s) - 1f, .25f, d + .2f), V3(Archery.swing(c.s) + 1f, .25f, d + .2f), .06f, Color(0xFF6E6E78))
    for (leg in listOf(-.55f, .55f)) cam.line(this, V3(tx + leg, 0f, d + .5f), V3(tx + leg * .3f, 1.9f, d + .15f), .07f, Color(0xFF7A5230))
    cam.line(this, V3(tx, 0f, d + 1.1f), V3(tx, 1.7f, d + .2f), .07f, Color(0xFF6A4628))
    val ps = cam.scale(mid); val pc = cam.at(mid)
    drawOval(Color.Black.copy(alpha = .25f), cam.at(V3(tx, 0f, d)) - Offset(ps * .8f, ps * .08f), Size(ps * 1.6f, ps * .16f))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFE8C877), Color(0xFFB8924A)), pc, ps * .9f), ps * .78f, pc)
    for (k in 0..14) { val a = k * .45f; drawLine(Color(0xFF9A7A3A).copy(alpha = .5f), pc + Offset(cos(a), sin(a)) * (ps * .3f), pc + Offset(cos(a + .3f), sin(a + .3f)) * (ps * .75f), max(1f, ps * .006f)) }
    for (ring in 10 downTo 1) { val rr = ps * Archery.FACE * ring / 10f; drawCircle(RingColours[10 - ring], rr, pc); drawCircle(if (ring in 3..4) Color.White.copy(alpha = .5f) else Color.Black.copy(alpha = .35f), rr, pc, style = Stroke(max(.6f, ps * .0025f))) }
    drawCircle(Color.Black.copy(alpha = .4f), ps * Archery.FACE / 20f, pc, style = Stroke(max(.5f, ps * .002f))); drawLine(Color.Black.copy(alpha = .45f), pc - Offset(ps * .01f, 0f), pc + Offset(ps * .01f, 0f), max(.5f, ps * .002f)); drawLine(Color.Black.copy(alpha = .45f), pc - Offset(0f, ps * .01f), pc + Offset(0f, ps * .01f), max(.5f, ps * .002f))
    // Arrows already in the face, quivering a little after they go in.
    for ((h, at) in c.stuck) drawStuckArrow(cam, V3(tx + h.x, Archery.MIDDLE + h.y, d - .01f), c.clock - at, h.score == 0)
    // The arrow in the air.
    c.flying?.let { f -> val k = (c.flyT / (c.flyLong * (if (d > 26f) 2.2f else 1f))).coerceIn(0f, 1f); val p = arrowAt(c, k); val q = arrowAt(c, (k - .02f).coerceAtLeast(0f)); val dir = (p - q).unit(); drawFlyingArrow(cam, p, if (dir.length < .5f) V3(0f, 0f, 1f) else dir) }
    // The bow and the sight while drawing.
    if (c.drawing) {
        val (sx, sy) = Archery.swayAt(c.s, c.held, c.clock); val aim = V3(tx + c.aimX + sx, Archery.MIDDLE + c.aimY + sy, d); val a = cam.at(aim); val r = min(size.width, size.height) * .06f
        val shake = Archery.sway(c.s, c.held) > Archery.sway(c.s, 0f) * 1.2f
        drawCircle(Color.Black.copy(alpha = .35f), r, a, style = Stroke(r * .16f)); drawCircle(if (shake) Color(0xFFFF6A5A) else Color(0xFF7CFFB2), r, a, style = Stroke(r * .09f)); drawCircle(if (shake) Color(0xFFFF6A5A) else Color(0xFF7CFFB2), r * .14f, a)
        drawLine(Color.White.copy(alpha = .7f), a - Offset(r * 1.5f, 0f), a - Offset(r * 1.1f, 0f), r * .07f); drawLine(Color.White.copy(alpha = .7f), a + Offset(r * 1.1f, 0f), a + Offset(r * 1.5f, 0f), r * .07f)
        drawBowAndString(c.power)
    } else if (c.flying == null && !c.drawing) drawBowAndString(0f)
    drawWindChip(ink, w)
}

private fun DrawScope.drawWindFlag(cam: SportCamera, base: V3, wind: Float, t: Float) {
    if (!cam.sees(base, .5f)) return
    val top = base + V3(0f, 3.2f, 0f); cam.line(this, base, top, .04f, Color(0xFFDADADA))
    val k = (abs(wind) / 6f).coerceIn(.1f, 1f); val dirX = if (wind >= 0f) 1f else -1f
    val a = cam.at(top); val sc = cam.scale(top); val len = sc * (.4f + .5f * k); val drop = sc * .55f * (1f - k)
    arPath.reset(); arPath.moveTo(a.x, a.y); val f = sin(t * (4f + 6f * k)) * sc * .05f
    arPath.quadraticTo(a.x + dirX * len * .5f, a.y + drop * .5f + f, a.x + dirX * len, a.y + drop + f * .5f); arPath.lineTo(a.x + dirX * len * .9f, a.y + drop + sc * .22f + f); arPath.quadraticTo(a.x + dirX * len * .4f, a.y + sc * .26f + drop * .5f - f, a.x, a.y + sc * .25f); arPath.close()
    drawPath(arPath, Color(0xFFFF6A2A)); drawPath(arPath, Color.White.copy(alpha = .25f), style = Stroke(max(.5f, sc * .01f)))
}

private fun DrawScope.drawStuckArrow(cam: SportCamera, tip: V3, since: Float, miss: Boolean) {
    val wob = if (since in 0f..2f) exp(-since * 3.5f) * sin(since * 38f) * .06f else 0f
    val tail = tip + V3(.04f + wob, .03f - wob * .5f, -.62f); val a = cam.at(tip); val b = cam.at(tail); val s = cam.scale(tip)
    drawLine(Color.Black.copy(alpha = .25f), a + Offset(s * .01f, s * .02f), b + Offset(s * .01f, s * .02f), max(1f, s * .008f))
    drawLine(Color(0xFF2B2B33), a, b, max(1f, s * .008f), StrokeCap.Round)
    val back = b; val dir = (b - a).let { it / it.getDistance().coerceAtLeast(1f) }; val side = Offset(-dir.y, dir.x)
    for (sg in listOf(-1f, 1f)) { arPath.reset(); arPath.moveTo(back.x, back.y); val p1 = back - dir * (s * .10f) + side * (sg * s * .035f); val p2 = back - dir * (s * .14f); arPath.lineTo(p1.x, p1.y); arPath.lineTo(p2.x, p2.y); arPath.close(); drawPath(arPath, if (sg > 0) Color(0xFFFF4F7A) else Color(0xFFFFD23A)) }
    drawCircle(Color(0xFFFF4F7A), max(1f, s * .012f), b)
}

private fun DrawScope.drawFlyingArrow(cam: SportCamera, p: V3, dir: V3) {
    if (!cam.sees(p, .3f)) return
    val tail = p - dir * .75f; val a = cam.at(p); val b = cam.at(tail); val s = cam.scale(p)
    drawLine(Color(0xFF2B2B33), a, b, max(1.2f, s * .009f), StrokeCap.Round); drawCircle(Color(0xFFDADADA), max(1f, s * .008f), a)
    val d = (b - a).let { it / it.getDistance().coerceAtLeast(1f) }; val side = Offset(-d.y, d.x)
    for (sg in listOf(-1f, 1f)) drawLine(if (sg > 0) Color(0xFFFF4F7A) else Color(0xFFFFD23A), b, b - d * (s * .08f) + side * (sg * s * .04f), max(1f, s * .02f), StrokeCap.Round)
}

/** The bow from the archer's eyes: the riser to the left, the string pulled back with the draw. */
private fun DrawScope.drawBowAndString(power: Float) {
    val h = size.height; val w = size.width; val x = w * .14f; val top = Offset(x + w * .07f, h * .30f); val bottom = Offset(x + w * .07f, h * 1.06f); val grip = Offset(x - w * .01f, h * .70f)
    arPath.reset(); arPath.moveTo(top.x, top.y); arPath.quadraticTo(x - w * .10f, h * .52f, grip.x, grip.y); arPath.quadraticTo(x - w * .10f, h * .88f, bottom.x, bottom.y)
    drawPath(arPath, Color.Black.copy(alpha = .3f), style = Stroke(w * .045f, cap = StrokeCap.Round)); drawPath(arPath, Brush.linearGradient(listOf(Color(0xFF3A3F4A), Color(0xFF8A93A6), Color(0xFF2A2E36)), Offset(x - w * .1f, 0f), Offset(x + w * .1f, 0f)), style = Stroke(w * .03f, cap = StrokeCap.Round))
    drawRoundRect(Color(0xFF1E2128), grip - Offset(w * .025f, h * .05f), Size(w * .05f, h * .10f), CornerRadius(w * .02f))
    val pull = Offset(top.x + w * .22f * power, h * .70f); drawLine(Color(0xFFF2F2F2).copy(alpha = .8f), top, pull, max(1f, w * .004f)); drawLine(Color(0xFFF2F2F2).copy(alpha = .8f), pull, bottom, max(1f, w * .004f))
    if (power > 0f) { drawLine(Color(0xFF2B2B33), pull, grip + Offset(w * .02f, 0f), w * .008f, StrokeCap.Round); drawCircle(Color(0xFFFFE27A).copy(alpha = .7f * power), w * .012f, pull)
        drawArc(Color.White.copy(alpha = .3f), -90f, 360f, false, Offset(w * .84f, h * .80f), Size(w * .1f, w * .1f), style = Stroke(w * .012f)); drawArc(if (power >= 1f) Color(0xFF7CFFB2) else Color(0xFFFFD23A), -90f, 360f * power, false, Offset(w * .84f, h * .80f), Size(w * .1f, w * .1f), style = Stroke(w * .012f, cap = StrokeCap.Round)) }
}

private fun DrawScope.drawWindChip(ink: TextMeasurer, wind: Float) {
    val text = if (abs(wind) < .05f) "No wind" else "${(abs(wind) * 10).toInt() / 10f} m/s"
    val m = ink.measure(text, TextStyle(Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black)); val pad = 10.dp.toPx(); val arrow = 22.dp.toPx()
    val box = Size(m.size.width + pad * 3 + arrow, m.size.height + pad); val o = Offset(12.dp.toPx(), 12.dp.toPx())
    drawRoundRect(Color(0xFF1C2A20).copy(alpha = .72f), o, box, CornerRadius(box.height / 2))
    val c = o + Offset(pad + arrow / 2, box.height / 2); val dx = if (wind >= 0f) 1f else -1f
    if (abs(wind) >= .05f) { drawLine(Color(0xFFFFB04A), c - Offset(dx * arrow * .45f, 0f), c + Offset(dx * arrow * .45f, 0f), 3.dp.toPx(), StrokeCap.Round); drawLine(Color(0xFFFFB04A), c + Offset(dx * arrow * .45f, 0f), c + Offset(dx * arrow * .15f, -arrow * .25f), 3.dp.toPx(), StrokeCap.Round); drawLine(Color(0xFFFFB04A), c + Offset(dx * arrow * .45f, 0f), c + Offset(dx * arrow * .15f, arrow * .25f), 3.dp.toPx(), StrokeCap.Round) }
    else drawCircle(Color(0xFF7CFFB2), 4.dp.toPx(), c)
    drawText(m, topLeft = o + Offset(pad * 2 + arrow, pad / 2))
}

// ==================== HOW TO PLAY AND COVER ====================

private fun guideRange(d: Int, wind: Int = 0): ArcheryScene = ArcheryScene(ArcheryState(1 + (d - 18) / 5, 7 + wind))

internal val ArcheryGuide = listOf(
    GuidePage("Hold to draw", "Touch and hold: the bow draws back. Wait until the ring is full for a true shot.", 3.0f) { t, ink ->
        drawForestBack(size); val c = guideRange(18); c.clock = t; c.cam.zoom = 4f; c.cam.fit(size); c.cam.look(V3(0f, 1.5f, 0f), V3(0f, 1.3f, 18f)); c.drawing = t > .4f; c.power = ((t - .4f) / .85f).coerceIn(0f, 1f); drawRange(c, ink)
        drawFinger(Offset(size.width * .62f, size.height * .72f), size.height * .16f, 1f, t > .4f)
    },
    GuidePage("Slide to aim", "Slide your finger to move the sight. The bow sways, more the longer you hold it.", 3.2f) { t, ink ->
        drawForestBack(size); val c = guideRange(18); c.clock = t; c.cam.zoom = 6f; c.cam.fit(size); c.cam.look(V3(0f, 1.5f, 0f), V3(0f, 1.3f, 18f)); c.drawing = true; c.power = 1f; c.aimX = .3f * sin(t * 1.5f); c.aimY = .15f * cos(t * 1.1f); drawRange(c, ink)
        drawFinger(Offset(size.width * (.6f + .1f * sin(t * 1.5f)), size.height * (.72f - .05f * cos(t * 1.1f))), size.height * .16f, 1f, true)
    },
    GuidePage("Aim into the wind", "The flags and the arrow on the top show the wind. Aim to the side it blows from.", 3.0f) { t, ink ->
        drawForestBack(size); val c = guideRange(38, 2); c.clock = t; c.cam.zoom = 3.5f; c.cam.fit(size); c.cam.look(V3(0f, 1.6f, -.6f), V3(0f, 1.3f, 38f)); drawRange(c, ink)
    },
    GuidePage("Gold is ten", "Rings score from 1 outside to 10 in the gold. Reach the points with six arrows to win the level.", 3.0f) { t, ink ->
        drawForestBack(size); val c = guideRange(18); c.clock = t; c.cam.zoom = 7f; c.cam.fit(size); c.cam.look(V3(0f, 1.4f, 14f), V3(0f, 1.3f, 18f))
        listOf(ArrowHit(.02f, .03f, 10, 0f), ArrowHit(-.09f, .05f, 9, 0f), ArrowHit(.13f, -.10f, 8, 0f)).forEachIndexed { i, h -> if (t > .5f + i * .6f) c.stuck += h to (.5f + i * .6f) }; drawRange(c, ink)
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
