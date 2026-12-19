package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerType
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
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val PIf = PI.toFloat()
private val Blue = Color(0xFF27D3FF); private val Pink = Color(0xFFFF4D8D); private val Lime = Color(0xFFF7FF7A)
private enum class Rally { READY, PLAY, GOAL }

/** Upright on a phone, on its side when there is width; then the lower player is on the left. */
private class HockeyLayout(size: Size) {
    val lying = size.width > size.height * 1.15f; private val rim = .085f
    val u = if (lying) min(size.width / (Hockey.L + rim * 2), size.height / (1f + rim * 2)) else min(size.width / (1f + rim * 2), size.height / (Hockey.L + rim * 2))
    val inner = Size(u * (if (lying) Hockey.L else 1f), u * (if (lying) 1f else Hockey.L)); val o = Offset((size.width - inner.width) / 2, (size.height - inner.height) / 2); val edge = rim * u
    fun at(x: Float, y: Float) = if (lying) Offset(o.x + (Hockey.L - y) * u, o.y + x * u) else Offset(o.x + x * u, o.y + y * u)
    fun back(p: Offset): Offset { val q = (p - o) / u; return if (lying) Offset(q.y, Hockey.L - q.x) else q }
    /** How far to turn words so that this player can read them. */
    fun facing(who: Int) = if (who == 0) (if (lying) 90f else 0f) else (if (lying) -90f else 180f)
}

private class Flash(val x: Float, val y: Float, val at: Float, val power: Float, val colour: Color)
private class HockeyScene(s: HockeyState) {
    val fingers = arrayOfNulls<Offset>(2)
    val table = HockeyTable().also { it.serve(s.serve) }; val flashes = ArrayList<Flash>(); val trail = ArrayList<Offset>(); var since = 0f; var idle = 0f; var heard = -1f; var scorer = -1; var asleep = 0f
}

@Composable
internal fun HockeyGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { HockeyRoom(game, state, store, endless) }
}

@Composable
private fun HockeyRoom(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<DuoSave<HockeyState>>(store, game.id, session)
    val soloSave = saved?.solo?.takeIf { !it.two && it.endless == endless && (endless || it.level == level) }
    var solo by remember(session) { mutableStateOf(soloSave ?: HockeyState(level, endless)) }
    var duo by rememberLocalMatch(store, game.id, session, saved?.duo, HockeyState.serializer(),
        isLocal = { it.two }, hasScore = { it.mine + it.theirs + it.won + it.lost > 0 }
    ) { HockeyState(1, true, true) }
    var two by remember(session) { mutableStateOf(saved?.two ?: false) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { DuoSave(solo, duo, two) }
    val header = BotSkillLevel.fromId(state.config.botSkillId).ordinal
    key(two) {
        HockeyRink(game, store, if (two) duo else solo, { if (two) duo = it else solo = it }, header, two, endless, finished, state.dailyModeActive, onTwo = { if (it != two) { store.playTap(); two = it } }) { s ->
            if (two || endless) { val n = Hockey.next(s); if (!two) store.updateVaultBestScore(game, n.won * 100); if (two) duo = n else solo = n }
            else { finished = true; if (s.winner == 0) store.recordVaultWin(game, 100 + (s.mine - s.theirs) * 40 + level * 10, "Match won!", Hockey.stars(s)) else store.recordVaultLoss(game, "The computer wins", if (s.mine == Hockey.GOALS - 1) "One goal short. Try again" else "Stay near your goal and let the puck come") }
        }
    }
}

@Composable
private fun HockeyRink(game: VaultGame, store: TopGamesStore, now: HockeyState, set: (HockeyState) -> Unit, header: Int, two: Boolean, endless: Boolean, finished: Boolean, daily: Boolean, onTwo: (Boolean) -> Unit, onEnd: (HockeyState) -> Unit) {
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(); val sparks = remember { Sparks() }
    val scene = remember { HockeyScene(now) }; val clock = remember { SportClock(Hockey.DT) }; var rally by remember { mutableStateOf(Rally.READY) }; var cheer by remember { mutableStateOf<String?>(null) }
    val latest by rememberUpdatedState(now); val strength = now.level + if (endless) now.won else 0
    val bot = remember(strength, header, now.goals) { HockeyBot(1, HockeyBot.mix(strength, header), Random.nextInt()) }
    LaunchedEffect(Unit) { if (now.winner >= 0) { delay(300); onEnd(now) } }

    fun scored(by: Int) {
        val s = Hockey.goal(latest, by); set(s); rally = Rally.GOAL; scene.since = 0f; scene.scorer = by
        store.playClip("air_hockey_goal_horn.wav", gain = if (by == 0 || two) .9f else .5f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            if (s.winner >= 0) { delay(900); if (s.winner == 0 || two) store.playEffect(FoleyEffect.SUGAR_WIN); if (two || endless) { cheer = if (two) (if (s.winner == 0) "Blue wins!" else "Pink wins!") else if (s.winner == 0) "You win!" else "The computer wins"; delay(1700); cheer = null }; onEnd(s); if (!two && !endless) return@launch; delay(40) } else delay(1250)
            scene.table.serve(latest.serve); scene.trail.clear(); scene.scorer = -1; scene.asleep = if (two) 0f else .5f; rally = Rally.PLAY; store.playClip("air_hockey_puck_wall.wav", 4, .4f)
        }
    }

    SportLoop(clock, rally != Rally.READY && !finished) { dt ->
        val t = scene.table; scene.since += dt
        if (!two) { if (scene.asleep > 0f) scene.asleep -= dt else if (rally == Rally.PLAY) bot.drive(t, dt) else { t.mallets[1].tx = .5f; t.mallets[1].ty = .22f; t.mallets[1].cap = .8f } }
        t.step(dt) { what, x, y, v ->
            val loud = (v / 2.4f).coerceIn(0f, 1f); val mine = y > Hockey.L / 2
            if (what != HockeyHit.GOAL && v > .10f && scene.flashes.none { clock.time - it.at < .10f && abs(it.x - x) + abs(it.y - y) < .15f }) { scene.flashes += Flash(x, y, clock.time, loud, if (what == HockeyHit.MALLET) Color.White else if (mine) Blue else Pink); if (scene.flashes.size > 14) scene.flashes.removeAt(0)
                if (clock.time - scene.heard > .035f) { scene.heard = clock.time; store.playClip("air_hockey_puck_wall.wav", if (what == HockeyHit.MALLET) 3 else if (what == HockeyHit.POST) 7 else 0, .15f + .8f * loud); if (what == HockeyHit.MALLET && (mine || two) && v > .6f) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } }
        }
        if (t.live) { val p = Offset(t.x, t.y); if (scene.trail.isEmpty() || (scene.trail.last() - p).getDistance() > .022f) { scene.trail += p; if (scene.trail.size > 16) scene.trail.removeAt(0) } else if (t.speed < .05f && scene.trail.size > 1 && clock.time % .05f < dt) scene.trail.removeAt(0) }
        if (rally == Rally.PLAY && t.inGoal >= 0) scored(1 - t.inGoal)
        if (scene.fingers.all { it == null }) scene.idle += dt
        if (rally == Rally.PLAY && scene.idle > 9f && t.speed < .12f) rally = Rally.READY
    }

    SportTable(
        top = { m, _ ->
            DuoCard(m, if (two) "Two players  ·  First to ${Hockey.GOALS}" else if (endless) "Endless  ·  First to ${Hockey.GOALS}" else "Level ${now.level}  ·  First to ${Hockey.GOALS}",
                Side(if (two) "Blue" else "You", "${now.mine}", rally != Rally.READY && scene.scorer != 1, Blue.lit(-.25f)) { if (two || endless) Wins(now.won) }, Side(if (two) "Pink" else "Computer", "${now.theirs}", scene.scorer == 1, Pink.lit(-.1f)) { if (two || endless) Wins(now.lost) })
        },
        tools = { m, wide -> DuoTools(m, wide, two, { if (rally != Rally.GOAL) onTwo(it) }, if (daily || two) null else { mm -> EndlessTool(mm, store, game.id, endless, !finished && rally != Rally.GOAL) }) }, slim = .60f, broad = 1.6f
    ) { _ ->
        Box(Modifier.fillMaxSize()) {
            Spacer(Modifier.fillMaxSize().drawWithCache { val lay = HockeyLayout(size); val pic = bake(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1)) { drawRink(lay.o, lay.inner, lay.u, lay.edge, lay.lying, (now.level - 1) % 3) }; onDrawBehind { drawImage(pic) } })
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Air hockey table. ${now.mine} to ${now.theirs}" }.pointerInput(Unit) {
                awaitPointerEventScope {
                    val owner = HashMap<PointerId, Int>()
                    try { while (true) {
                        val e = awaitPointerEvent(); val lay = HockeyLayout(Size(size.width.toFloat(), size.height.toFloat()))
                        for (c in e.changes) {
                            val q = lay.back(c.position); val mouse = c.type == PointerType.Mouse
                            if (c.pressed && !c.previousPressed) {
                                val side = if (two && q.y < Hockey.L / 2) 1 else 0
                                // A second finger on the same half cannot steal or release the first mallet.
                                if (side in owner.values) continue
                                owner[c.id] = side
                                if (rally == Rally.READY && !finished && latest.winner < 0) {
                                    rally = Rally.PLAY
                                    scene.asleep = if (two) 0f else .7f
                                    store.playTap()
                                }
                            }
                            val who = owner[c.id] ?: if (mouse && !two) 0 else continue
                            // Keep each mallet just ahead of the fingertip in either orientation.
                            val lead = if (mouse) 0f else Hockey.MALLET * (if (who == 0) -1.08f else 1.08f)
                            scene.fingers[who] = if (c.pressed) c.position else null
                            scene.table.mallets[who].let { it.tx = q.x; it.ty = q.y + lead }
                            scene.idle = 0f
                            c.consume()
                            if (!c.pressed) owner.remove(c.id)
                        }
                    } } finally { scene.fingers.fill(null) }
                }
            }) { clock.frame; drawHockey(HockeyLayout(size), scene, now, clock.time, clock.blend, rally, two, ink) }
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
            if (rally == Rally.READY && !finished && cheer == null) NotePill(if (now.goals == 0 && now.won + now.lost == 0) "Touch your mallet to start" else "Touch to go on", androidx.compose.ui.BiasAlignment(0f, .44f))
        }
    }
}

/** Matches won so far, one dot each, at most ten. */
@Composable
private fun Wins(n: Int) = Canvas(Modifier.fillMaxWidth().height(8.dp)) { val r = size.height / 2; for (i in 0 until min(n, 10)) drawCircle(Color(0xFFE9A91E), r * .9f, Offset(r + i * r * 2.6f, r)); if (n == 0) drawCircle(Look.InkSoft.copy(alpha = .25f), r * .7f, Offset(r, r)) }

// ==================== DRAWING ====================

private fun DrawScope.neon(col: Color, w: Float, draw: (Color, Float) -> Unit) { for ((k, a) in listOf(7f to .07f, 4.4f to .12f, 2.6f to .22f)) draw(col.copy(alpha = a), w * k); draw(col, w); draw(Color.White.copy(alpha = .75f), w * .38f) }

/** The table: a dark cabinet, a shining blue top with air holes, lit rails in the colour of each side. */
private fun DrawScope.drawRink(o: Offset, inner: Size, u: Float, e: Float, lying: Boolean, arena: Int = 0) {
    val c = o - Offset(e, e); val all = Size(inner.width + 2 * e, inner.height + 2 * e); val rad = u * (Hockey.ROUND + .06f); val w = u * .010f
    for (i in 7 downTo 1) drawRoundRect(Color.Black.copy(alpha = .05f), c + Offset(-i * density, i * 1.1f * density), Size(all.width + 2f * i * density, all.height + i * .6f * density), CornerRadius(rad))
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFF3B4274), Color(0xFF1B1F42), Color(0xFF0C0E24)), c, c + Offset(all.width, all.height)), c, all, CornerRadius(rad)); drawRoundRect(Brush.linearGradient(listOf(Color.White.copy(alpha = .6f), Color.White.copy(alpha = .04f), Color.White.copy(alpha = .22f)), c, c + Offset(all.width, all.height)), c + Offset(density, density), Size(all.width - 2 * density, all.height - 2 * density), CornerRadius(rad), style = Stroke(1.5f * density))
    val bed = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(o, inner), CornerRadius(u * Hockey.ROUND))) }; val a = if (lying) o else o + Offset(0f, inner.height); val b = if (lying) o + Offset(inner.width, 0f) else o
    val colours = when (arena) {
        1 -> listOf(Color(0xFF056B6A), Color(0xFF072D49), Color(0xFF342056), Color(0xFF701C75))
        2 -> listOf(Color(0xFF24477F), Color(0xFF14122F), Color(0xFF321535), Color(0xFF922D37))
        else -> listOf(Color(0xFF0E5A86), Color(0xFF15296B), Color(0xFF2A1F66), Color(0xFF7A2160))
    }
    drawPath(bed, Brush.linearGradient(0f to colours[0], .40f to colours[1], .60f to colours[2], 1f to colours[3], start = a, end = b))
    fun at(x: Float, y: Float) = if (lying) Offset(o.x + (Hockey.L - y) * u, o.y + x * u) else Offset(o.x + x * u, o.y + y * u)
    clipPath(bed) {
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .16f), Color.Transparent), at(.32f, Hockey.L * .36f), u * .8f), u * .8f, at(.32f, Hockey.L * .36f))
        val n = 17; for (i in 0 until n) for (j in 0 until (n * Hockey.L).toInt()) drawCircle(Color.Black.copy(alpha = .26f), u * .0042f, at((i + .5f) / n, (j + .5f) / n))
        // A soft stripe of light across the gloss.
        drawPath(Path().apply { val p = at(-.1f, Hockey.L * .95f); val q = at(1.1f, Hockey.L * .45f); val d = Offset(u * .05f, u * .13f); moveTo(p.x, p.y); lineTo(q.x, q.y); lineTo(q.x + d.x, q.y + d.y); lineTo(p.x + d.x, p.y + d.y); close() }, Color.White.copy(alpha = .045f))
        neon(Color(0xFFB9C6FF), w * .55f) { k, s -> drawLine(k, at(0f, Hockey.L / 2), at(1f, Hockey.L / 2), s); drawCircle(k, u * .165f, at(.5f, Hockey.L / 2), style = Stroke(s)) }; drawCircle(Color(0xFFDCE4FF), u * .012f, at(.5f, Hockey.L / 2))
        for (who in 0..1) neon(if (who == 0) Blue else Pink, w * .5f) { k, s -> drawCircle(k, u * Hockey.GOAL * .62f, at(.5f, if (who == 0) Hockey.L else 0f), style = Stroke(s)) }
        // The rails throw a shadow inwards.
        for (i in 1..6) drawPath(bed, Color.Black.copy(alpha = .10f), style = Stroke(u * .012f * i))
    }
    // Lit rails, open at the goals.
    val g0 = (1f - Hockey.GOAL) / 2; val g1 = g0 + Hockey.GOAL; val r = Hockey.ROUND
    for (who in 0..1) {
        fun y(v: Float) = if (who == 0) Hockey.L - v else v
        for (side in 0..1) { fun x(v: Float) = if (side == 0) v else 1f - v
        val p = Path().apply { val a0 = at(x(g0), y(0f)); moveTo(a0.x, a0.y); val a1 = at(x(r), y(0f)); lineTo(a1.x, a1.y); for (i in 1..10) { val t = i / 10f * PIf / 2; val q = at(x(r - sin(t) * r), y(r - cos(t) * r)); lineTo(q.x, q.y) }; val z = at(x(0f), Hockey.L / 2); lineTo(z.x, z.y) }; neon(if (who == 0) Blue else Pink, w) { k, s -> drawPath(p, k, style = Stroke(s, cap = StrokeCap.Round, join = StrokeJoin.Round)) } }
        // The goal: a dark slot.
        val m0 = at(g0, y(0f)); val m1 = at(g1, y(-.052f)); val rc = Rect(min(m0.x, m1.x), min(m0.y, m1.y), maxOf(m0.x, m1.x), maxOf(m0.y, m1.y)); drawRect(Color(0xFF05060F), rc.topLeft, rc.size); drawRect((if (who == 0) Blue else Pink).copy(alpha = .9f), rc.topLeft, rc.size, style = Stroke(1.6f * density)); drawLine(Color(0xFF05060F), at(g0 + .006f, y(0f)), at(g1 - .006f, y(0f)), 3f * density)
        for (gx in listOf(g0, g1)) { val q = at(gx, y(0f)); drawCircle((if (who == 0) Blue else Pink).copy(alpha = .35f), u * .030f, q); drawCircle(Color.White, u * .013f, q) }
    }
}

/** A mallet seen from above: wide foot, ring, round grip with a shine. */
private fun DrawScope.drawMallet(c: Offset, r: Float, col: Color) {
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(col.copy(alpha = .40f), Color.Transparent), c, r * 1.75f), r * 1.75f, c); drawCircle(Color.Black.copy(alpha = .38f), r * 1.02f, c + Offset(r * .10f, r * .18f))
    drawCircle(Brush.linearGradient(listOf(col.lit(.45f), col, col.lit(-.45f)), c - Offset(r, r), c + Offset(r, r)), r, c); drawCircle(Brush.linearGradient(listOf(col.lit(-.40f), col.lit(.10f)), c - Offset(r, r) * .7f, c + Offset(r, r) * .7f), r * .80f, c); drawCircle(col.lit(.5f), r * .80f, c, style = Stroke(r * .035f))
    val k = r * .46f; drawCircle(Color.Black.copy(alpha = .40f), k * 1.08f, c + Offset(k * .22f, k * .34f)); drawCircle(com.topgames.ui.SafeBrush.radialGradient(0f to col.lit(.65f), .5f to col.lit(.08f), 1f to col.lit(-.42f), center = c - Offset(k * .35f, k * .42f), radius = k * 1.6f), k, c); drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .95f), Color.Transparent), c - Offset(k * .34f, k * .42f), k * .42f), c - Offset(k * .74f, k * .74f), Size(k * .8f, k * .64f))
    drawArc(Color.White.copy(alpha = .75f), 195f, 80f, false, c - Offset(r * .93f, r * .93f), Size(r * 1.86f, r * 1.86f), style = Stroke(r * .05f, cap = StrokeCap.Round))
}

private fun DrawScope.drawPuck(c: Offset, r: Float, turn: Float) {
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Lime.copy(alpha = .55f), Color.Transparent), c, r * 2.5f), r * 2.5f, c); drawCircle(Color.Black.copy(alpha = .40f), r, c + Offset(r * .14f, r * .22f)); drawCircle(Brush.linearGradient(listOf(Color.White, Color(0xFFF2F29A), Color(0xFFB0A83C)), c - Offset(r, r), c + Offset(r, r)), r, c); drawCircle(Color(0xFFFF8A3D), r * .70f, c, style = Stroke(r * .13f)); rotate(turn * 57f, c) { for (i in 0 until 3) rotate(i * 120f, c) { drawLine(Color(0xFFFF8A3D), c, c - Offset(0f, r * .58f), r * .15f, StrokeCap.Round) } }; drawCircle(Color.White, r * .16f, c); drawArc(Color.White, 195f, 80f, false, c - Offset(r * .9f, r * .9f), Size(r * 1.8f, r * 1.8f), style = Stroke(r * .09f, cap = StrokeCap.Round))
}

private fun DrawScope.drawHockey(lay: HockeyLayout, sc: HockeyScene, s: HockeyState, time: Float, blend: Float, rally: Rally, two: Boolean, ink: TextMeasurer) {
    val t = sc.table; val u = lay.u; fun mix(a: Float, b: Float) = a + (b - a) * blend
    // The score shines on the table, readable for its own player.
    for (who in 0..1) { val n = if (who == 0) s.mine else s.theirs; val c = lay.at(if (who == 0) .86f else .14f, Hockey.L / 2 + if (who == 0) .115f else -.115f); val hot = if (rally == Rally.GOAL && sc.scorer == who) 1f + .5f * glide(sc.since, 0f, .18f) * (1f - glide(sc.since, .5f, 1.1f)) else 1f; val l = ink.measure("$n", TextStyle(fontSize = (u * .15f * hot / density).sp / fontScale, fontWeight = FontWeight.Black)); rotate(if (two) lay.facing(who) else 0f, c) { drawText(l, (if (who == 0) Blue else Pink).copy(alpha = if (hot > 1f) 1f else .55f), c - Offset(l.size.width / 2f, l.size.height / 2f)) } }
    for (f in sc.flashes) { val k = (time - f.at) / .38f; if (k !in 0f..1f) continue; val c = lay.at(f.x, f.y); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(f.colour.copy(alpha = .50f * (1 - k) * (.35f + .65f * f.power)), Color.Transparent), c, u * (.06f + .13f * f.power)), u * (.06f + .13f * f.power), c); for (i in 0 until 6) { val a = i * PIf / 3 + f.at * 9f; val d = Offset(cos(a), sin(a)); drawLine(f.colour.lit(.4f).copy(alpha = (1 - k) * f.power), c + d * (u * .10f * k), c + d * (u * (.02f + .14f * k)), u * .006f, StrokeCap.Round) } }
    // The leading hand gets a brief fan of sparks, with no particle objects retained between frames.
    for (hit in sc.flashes) {
        val age = (time - hit.at) / .23f
        if (age !in 0f..1f || hit.power < .55f) continue
        val p = lay.at(hit.x, hit.y)
        for (i in 0..6) {
            val a = i * 2.4f + hit.at
            val ray = Offset(kotlin.math.cos(a), kotlin.math.sin(a)) * (u * .095f * hit.power)
            drawLine(hit.colour.lit(.5f), p + ray * age, p + ray * (age + .18f), .005f * u, StrokeCap.Round, alpha = 1f - age)
        }
    }
    for (i in 0..1) sc.fingers[i]?.let { finger ->
        val a = t.mallets[i]
        val mallet = lay.at(mix(a.px, a.x), mix(a.py, a.y))
        val colour = if (i == 0) Blue else Pink
        drawLine(colour.copy(alpha = .42f), finger, mallet, u * .026f, StrokeCap.Round)
        drawCircle(colour.copy(alpha = .7f), u * Hockey.MALLET * 1.2f, mallet, style = Stroke(u * .009f))
    }
    val pc = lay.at(mix(t.px, t.x), mix(t.py, t.y)); val r = u * Hockey.PUCK
    if (t.live) { val n = sc.trail.size; for (i in 1 until n) { val k = i / n.toFloat(); drawLine(Lime.copy(alpha = .38f * k * k), lay.at(sc.trail[i - 1].x, sc.trail[i - 1].y), if (i == n - 1) pc else lay.at(sc.trail[i].x, sc.trail[i].y), r * 1.7f * k, StrokeCap.Round) }; drawPuck(pc, r, t.turn) }
    for (i in 0..1) { val a = t.mallets[i]; val c = lay.at(mix(a.px, a.x), mix(a.py, a.y)); if (i == 0 && rally == Rally.READY) drawCircle(Color.White.copy(alpha = .8f), u * Hockey.MALLET * 1.25f, c, style = Stroke(2.dp.toPx())); drawMallet(c, u * Hockey.MALLET, if (i == 0) Blue.lit(-.10f) else Pink) }
    if (rally == Rally.GOAL) {
        val who = sc.scorer.coerceAtLeast(0); val col = if (who == 0) Blue else Pink; val g = lay.at(.5f, if (who == 0) 0f else Hockey.L); val q = sc.since
        val bed = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(lay.o, lay.inner), CornerRadius(u * Hockey.ROUND))) }
        clipPath(bed) { drawRect(col.copy(alpha = .34f * (1f - glide(q, 0f, .7f)))); for (i in 0..3) { val k = (q - i * .13f) / .95f; if (k in 0f..1f) drawCircle(col.lit(.35f).copy(alpha = (1 - k) * .9f), u * (.1f + 1.5f * k), g, style = Stroke(u * .030f * (1 - k) + 1f)) }
            for (i in 0 until 34) { val a = i * 2.4f; val v = .5f + .9f * ((i * 37) % 10) / 10f; val k = glide(q, 0f, 1.2f); val side = if (lay.lying) Offset(if (who == 0) -1f else 1f, 0f) else Offset(0f, if (who == 0) 1f else -1f); val across = Offset(side.y, side.x); val p = g + side * (u * v * k * (.35f + .65f * kotlin.math.abs(cos(a)))) + across * (u * .55f * sin(a) * k); drawCircle(listOf(col, Color.White, Lime)[i % 3].copy(alpha = (1 - k)), u * .013f, p) } }
        val words = if (two) "Goal!" else if (who == 0) "Goal!" else "They score"; val z = u * (if (words.length > 6) .13f else .22f); val mid = lay.at(.5f, Hockey.L / 2)
        if (two) for (p in 0..1) { val c = lay.at(.5f, if (p == 0) Hockey.L * .70f else Hockey.L * .30f); rotate(lay.facing(p), c) { drawShout(ink, words, q, c, z, col.lit(.35f), 1.15f) } } else drawShout(ink, words, q, mid, z, col.lit(.35f), 1.15f)
    }
}

// ==================== HOW TO PLAY AND COVER ====================

private fun DrawScope.guideRink(): Pair<Offset, Float> { val u = size.width / 1.12f; val o = Offset((size.width - u) / 2, size.height * .93f - Hockey.L * u); drawRink(o, Size(u, u * Hockey.L), u, u * .085f, false); return o to u }

internal val HockeyGuide = listOf(
    GuidePage("The mallet follows your finger", "Hold your finger on your half. Hit the puck into the goal at the far end.", 3.0f) { t, _ ->
        val (o, u) = guideRink(); fun at(x: Float, y: Float) = o + Offset(x * u, y * u)
        val k = glide(t, .3f, 1.0f); val m = Offset(.30f + .12f * k, 1.50f - .10f * k); val go = (t - .95f).coerceAtLeast(0f); val p = Offset(.50f, 1.30f) + Offset(.25f, -1.1f) * go; drawPuck(at(p.x, p.y), u * Hockey.PUCK * 1.2f, t); drawMallet(at(m.x, m.y), u * Hockey.MALLET * 1.15f, Blue.lit(-.1f)); drawFinger(at(m.x, m.y), size.height * .18f, 1f, true)
    },
    GuidePage("Use the rails", "The puck bounces off the sides. A shot around the corner is hard to stop.", 2.8f) { t, _ ->
        val u = size.width / 1.9f; val o = Offset((size.width - u * Hockey.L) / 2, (size.height - u) / 2); drawRink(o, Size(u * Hockey.L, u), u, u * .085f, true); fun at(x: Float, y: Float) = Offset(o.x + (Hockey.L - y) * u, o.y + x * u)
        val pts = listOf(Offset(.62f, 1.40f), Offset(.047f, .78f), Offset(.50f, .02f)); val k = glide(t, .4f, 1.7f) * 2f; val i = k.toInt().coerceAtMost(1); val p = pts[i] + (pts[i + 1] - pts[i]) * (k - i)
        for (j in 0..i) drawLine(Lime.copy(alpha = .5f), at(pts[j].x, pts[j].y), if (j == i) at(p.x, p.y) else at(pts[j + 1].x, pts[j + 1].y), u * .03f, StrokeCap.Round); if (k < 1.97f) drawPuck(at(p.x, p.y), u * Hockey.PUCK, t * 3f) else { val g = at(.5f, 0f); drawCircle(Pink.copy(alpha = 1f - glide(t, 1.7f, 2.5f)), u * (.1f + .5f * glide(t, 1.7f, 2.5f)), g, style = Stroke(u * .03f)) }; drawMallet(at(.70f, 1.48f), u * Hockey.MALLET, Blue.lit(-.1f)); drawMallet(at(.62f, .24f), u * Hockey.MALLET, Pink)
    },
    GuidePage("First to five goals wins", "Guard your goal between shots. Who lets a goal in gets the puck next.", 3.0f) { t, ink ->
        val (o, u) = guideRink(); fun at(x: Float, y: Float) = o + Offset(x * u, y * u)
        val x = .5f + .13f * sin(t * 2.1f); val k = (t % 1.5f) / 1.5f; val p = if (k < .5f) Offset(.5f + .26f * k, .95f + .9f * k) else Offset(.63f - .5f * (k - .5f), 1.40f - .9f * (k - .5f)); drawPuck(at(p.x, p.y), u * Hockey.PUCK * 1.1f, t); drawMallet(at(if (k < .5f) .5f + .26f * k else .63f - .2f * (k - .5f), 1.53f), u * Hockey.MALLET * 1.15f, Blue.lit(-.1f))
    },
    GuidePage("Two players, one screen", "Choose Two players and sit face to face. Both may touch the screen at the same time.", 3.0f) { t, _ ->
        val u = size.width / 1.9f; val o = Offset((size.width - u * Hockey.L) / 2, (size.height - u) / 2); drawRink(o, Size(u * Hockey.L, u), u, u * .085f, true); fun at(x: Float, y: Float) = Offset(o.x + (Hockey.L - y) * u, o.y + x * u)
        val a = at(.5f + .18f * sin(t * 2.1f), 1.42f); val b = at(.5f + .18f * cos(t * 2.1f), .28f); drawPuck(at(.5f + .2f * sin(t * 4.2f), .85f + .4f * cos(t * 2.1f)), u * Hockey.PUCK, t); drawMallet(a, u * Hockey.MALLET, Blue.lit(-.1f)); drawMallet(b, u * Hockey.MALLET, Pink); val s = size.height * .17f; drawFinger(a, s, 1f, true); drawFinger(b, s, 1f, true)
    }
)

internal fun DrawScope.drawHockeyCover() {
    val h = min(size.width * .86f, size.height * .86f); val c = center; val w = min(size.width * .86f, h * 1.45f)
    rotate(-8f, c) {
        val u = h * .86f; val long = min(w, u * Hockey.L); val o = c - Offset(u * Hockey.L / 2, u / 2); val card = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(c - Offset(long / 2 + u * .07f, h * .5f), Size(long + u * .14f, h)), CornerRadius(h * .16f))) }
        drawPath(card, Color(0xFF14183A)); clipPath(card) { drawRink(o, Size(u * Hockey.L, u), u, u * .07f, true); val p = c + Offset(u * .10f, -u * .08f); for (i in 1..8) drawLine(Lime.copy(alpha = .40f - i * .045f), p - Offset(u * .07f * (i - 1), -u * .045f * (i - 1)), p - Offset(u * .07f * i, -u * .045f * i), u * .12f * (1 - i * .09f), StrokeCap.Round); drawPuck(p, u * .085f, .4f); drawMallet(c + Offset(-long * .26f, u * .20f), u * .165f, Blue.lit(-.1f)); drawMallet(c + Offset(long * .30f, -u * .14f), u * .15f, Pink) }
        drawPath(card, Color.White.copy(alpha = .5f), style = Stroke(h * .012f))
    }
}
