package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.topgames.core.FoleyEffect
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

@Composable
internal fun KabaddiGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val mode = boardMode(game.id, state)
    key(mode) { KabaddiScreen(game, state, store, mode) }
}

/** The whole court seen from a little above the home end; nearer is a touch bigger. */
internal class KabaddiView(val size: Size) {
    val u = minOf(size.width / 1.16f, size.height / (Kabaddi.L * .86f + .5f)); private val top = size.height / 2 - Kabaddi.L * .86f * u / 2
    fun k(y: Float) = .92f + y * .12f
    fun at(x: Float, y: Float, z: Float = 0f) = Offset(size.width / 2 + (x - .5f) * u * k(y), top + y * .86f * u - z * u)
    fun court(p: Offset): Pair<Float, Float> { val y = (p.y - top) / (.86f * u); return (.5f + (p.x - size.width / 2) / (u * k(y))) to y }
}

private val KabaddiOurs = Color(0xFF2F6FE0)
private val KabaddiKits = listOf(Color(0xFFE8423A), Color(0xFF2E9E5A), Color(0xFF8A4AC8), Color(0xFFF2A93B), Color(0xFF2A2A3A), Color(0xFFE85A9A), Color(0xFF3AB8C8), Color(0xFFB8603A), Color(0xFF6A8A2A), Color(0xFF9A2A4A))

@Composable
private fun KabaddiScreen(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val reduced = state.config.reduceMotion
    val endless = mode == BoardMode.ENDLESS; val two = mode == BoardMode.FRIENDS; val slot = mode.slot(game.id)
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<KabaddiState>(store, slot, session) { (if (two) it.two else !it.two && it.endless == endless && (endless || it.level == level)) && !it.over }
    var s by remember(session) { mutableStateOf(saved?.let { Kabaddi.copy(it).also { q -> if (q.phase == 1) { q.phase = 0; q.wait = 1.2f } } } ?: if (two) Kabaddi.duel(Random.nextInt(1, 1_000_000)) else Kabaddi.new(level, Random.nextInt(1, 1_000_000), endless)) }
    var calm by remember(session) { mutableStateOf(Kabaddi.copy(s)) }; var finished by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    AutoSaveGame(store, slot, session, inProgress = !finished) { calm }
    var result by remember(session) { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val clock = rememberWorldClock(session); val night = Look.dark; val ink = rememberTextMeasurer()
    val feel = remember(session) { KabaddiFeel() }; var room by remember { mutableStateOf(Size(1f, 1f)) }
    val kit = if (two) KabaddiKits[0] else KabaddiKits[(if (endless) calm.wins else level - 1) % KabaddiKits.size]
    fun say(text: String) { cheer = text; feel.cheerAt = clock.time }
    fun tell(e: KabaddiEvent) { val v = KabaddiView(room); val at = v.at(e.x, e.y, .12f); when (e.kind) {
        "go" -> { store.playClip("ref_whistle.wav", 4, .35f); cheer = null }
        "tag" -> { store.playClip("kabaddi_tag.wav", gain = .55f); if (!reduced) sparks.burst(at, if (e.n == 0) Color(0xFFFFE27A) else Color.White, v.u * .05f, 8); if (e.n == 0 || two) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } }
        "dive" -> { store.playClip("kabaddi_step.wav", -3, .45f); feel.diveAt = clock.time }
        "bonus" -> { store.playClip("coins_in.wav", gain = .4f) }
        "pick" -> store.playTap()
        "time" -> store.playClip("crowd_ooh.wav", gain = .4f)
        "home", "caught" -> { feel.resultAt = clock.time; val good = e.n == 0 || two; if (e.kind == "caught") { store.playClip("kabaddi_tackle.wav", gain = .6f); haptic.performHapticFeedback(HapticFeedbackType.LongPress) } else store.playClip("kabaddi_step.wav", 3, .5f)
            say(s.said); if (e.n < 0) return
            if (good) { store.playClip("crowd_cheer.wav", gain = .5f); if (!reduced) sparks.burst(at, Color(0xFFFFE27A), v.u * .1f, 12) } else store.playClip("crowd_ooh.wav", gain = .4f) }
        "allout" -> { store.playClip("crowd_horn.wav", gain = .5f); store.playClip("crowd_clap.wav", gain = .5f) }
        "extra" -> { store.playClip("ref_whistle.wav", gain = .5f); say("Level scores! One more raid each") }
        "end" -> { store.playClip("ref_whistle.wav", -2, .6f) } } }

    WorldLoop(clock, running = !finished) { dt ->
        feel.stick?.let { st -> val dv = feel.knob - st; val k = 1f / (56f * feel.dp); Kabaddi.steer(s, dv.x * k, dv.y * k) }
        for ((team, st, knob) in feel.sticks.values) { val dv = knob - st; val k = 1f / (56f * feel.dp); Kabaddi.steer(s, dv.x * k, dv.y * k, team) }
        Kabaddi.step(s, dt)
        for (i in s.men.indices) feel.bodies[i].advance(s, i, clock.time, dt)
        for (e in s.events.toList()) tell(e); s.events.clear()
        if (s.phase == 1 && (s.turn == 0 || two) && s.men[s.raider].let { abs(it.vx) + abs(it.vy) > .05f }) { feel.stepT += dt; if (feel.stepT > .32f) { feel.stepT = 0f; store.playClip("kabaddi_step.wav", (0..4).random(), .14f) } }
        if (cheer != null && clock.time - feel.cheerAt > 1.7f && !finished) cheer = null
        if (clock.time - feel.photo > .25f || s.phase != calm.phase) { feel.photo = clock.time; calm = Kabaddi.copy(s) }
        if (!finished && s.over) { calm = Kabaddi.copy(s)
            if (two) { finished = true; result = true; val w = Kabaddi.duelWinner(s); say(if (w < 0) "A draw" else "${duel2pName(w)} wins!"); store.playEffect(FoleyEffect.SUGAR_WIN); store.playClip("crowd_cheer.wav", gain = .7f) }
            else if (Kabaddi.won(s) && endless) { say("You win! Next match"); store.playClip("crowd_cheer.wav", gain = .6f); store.updateVaultBestScore(game, s.wins + 1); val next = Kabaddi.nextMatch(s); s = next; calm = Kabaddi.copy(next) }
            else { finished = true; if (Kabaddi.won(s)) { say("You win ${s.us} to ${s.them}!"); store.playEffect(FoleyEffect.SUGAR_WIN); store.playClip("crowd_cheer.wav", gain = .7f) } else say("They win this time") } }
    }
    LaunchedEffect(finished) { if (!finished || two) return@LaunchedEffect; delay(1500)
        if (Kabaddi.won(s)) store.recordVaultWin(game, 100 + (s.us - s.them) * 15 + s.us * 5, "You win ${s.us} to ${s.them}!", Kabaddi.stars(s))
        else { if (endless) store.updateVaultBestScore(game, s.wins); store.recordVaultLoss(game, if (endless) "${s.wins} wins in a row" else "${s.us} to ${s.them}", "Touch one defender and run straight home. On defence, wait until the raider is close, then tap.") } }

    val left = Kabaddi.raidsLeft(calm)
    val seconds = kotlin.math.ceil(Kabaddi.RAID - calm.time).toInt().coerceIn(0, 10)
    val returning = calm.tags > 0 || calm.bonus
    val role = when {
        two -> "${duel2pName(calm.turn)} raids"
        calm.turn == 1 -> "Defend"
        returning -> "Run home"
        else -> "Your raid"
    }
    val remaining = when (left) {
        0 -> if (calm.us == calm.them) "Level scores" else "Full time"
        1 -> "Last raid"
        else -> "$left raids left"
    }
    val title = when {
        calm.phase == 1 -> "$role · ${seconds}s · $remaining"
        endless -> "Match ${calm.wins + 1} · $remaining"
        else -> remaining
    }
    WorldTable(side = 290.dp,
        top = { m, _ -> DuoCard(m, title, Side(if (two) duel2pName(0) else "You", "${calm.us}", calm.turn == 0, KabaddiOurs), Side(if (two) duel2pName(1) else Kabaddi.team(calm), "${calm.them}", calm.turn == 1, kit)) },
        tools = { m, wide -> val people: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) FriendsTool(it, store, game.id, mode) }
            if (two) ToolGrid(m, wide, { ToolTile(it, Icons.Rounded.Pause, "Pause", ready = !finished) { store.playTap(); clock.paused = true } }, people)
            else ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.PanTool, "Tackle", active = calm.turn == 1 && calm.phase == 1, ready = !finished && calm.turn == 1 && calm.phase == 1) { if (Kabaddi.tackle(s)) store.playTap() else if (s.turn == 1 && s.phase == 1) say("Move closer") } },
            { ToolTile(it, Icons.Rounded.Pause, "Pause", ready = !finished) { store.playTap(); clock.paused = true } },
            { EndlessTool(it, store, game.id, endless, !state.dailyModeActive && !finished) }, people) }
    ) { _ ->
        Canvas(Modifier.fillMaxSize().semantics { contentDescription = if (two) "Kabaddi court. ${duel2pName(0)} ${calm.us}, ${duel2pName(1)} ${calm.them}. ${duel2pName(calm.turn)} raids. Each player uses their own half of the screen: drag to move, tap to tackle." else "Kabaddi court. You ${calm.us}, ${Kabaddi.team(calm)} ${calm.them}. ${if (calm.turn == 0) "Your raid: drag to run, touch a defender and come back over the middle line." else "Defend: drag your ringed player, tap to tackle the raider."}" }
            .pointerInput(session, two) {
                feel.dp = 1.dp.toPx()
                try {
                    if (two) kabaddiDuoTouch(feel, { s }, { room }) else awaitEachGesture {
                        val d = awaitFirstDown()
                        d.consume()
                        var moved = false
                        while (true) {
                            val e = awaitPointerEvent()
                            val c = e.changes.firstOrNull { it.id == d.id } ?: break
                            c.consume()
                            if (!c.pressed) break
                            val dv = c.position - d.position
                            if (moved || dv.getDistance() > 10.dp.toPx()) {
                                moved = true
                                feel.stick = d.position
                                feel.knob = raidKnob(d.position, dv, feel.dp)
                            }
                        }
                        feel.stick = null
                        if (!moved) {
                            val (x, y) = KabaddiView(room).court(d.position)
                            Kabaddi.tap(s, x, y)
                        }
                    }
                } finally {
                    feel.stick = null
                    feel.sticks.clear()
                }
            }
        ) { clock.frame; room = size; drawKabaddi(KabaddiView(size), s, feel, clock.time, night, kit, ink, reduced) }
        SparkLayer(sparks, Modifier.fillMaxSize())
        Box(Modifier.align(Alignment.TopCenter).padding(top = 6.dp)) { Cheer(cheer) }
        if (two) { val w = Kabaddi.duelWinner(calm)
            Duel2pCover(result, maxOf(w, 0), if (w < 0) "A draw" else "${duel2pName(w)} wins!", "${duel2pName(0)} ${calm.us}, ${duel2pName(1)} ${calm.them}. Matches won: ${calm.p1 + if (w == 0) 1 else 0} to ${calm.p2 + if (w == 1) 1 else 0}.", "Play again") {
                val n = Kabaddi.duel(Random.nextInt(1, 1_000_000), calm.copy(p1 = calm.p1 + if (w == 0) 1 else 0, p2 = calm.p2 + if (w == 1) 1 else 0)); s = n; calm = Kabaddi.copy(n); finished = false; result = false; cheer = null; store.playTap() } }
        if (!finished && calm.phase != 2) {
            val cue = when {
                two && returning -> "${duel2pName(calm.turn)} · Run back to the line"
                two && calm.done < 2 -> "Drag on your half · Tap to tackle"
                two -> null
                calm.turn == 0 && returning -> {
                    val points = calm.tags + if (calm.bonus) 1 else 0
                    "Drag down to score $points"
                }
                calm.turn == 0 && calm.done < 2 -> "Drag up to tag a defender"
                calm.turn == 1 && calm.phase == 1 && Kabaddi.canTackle(calm, 0) -> "Tap to tackle now"
                calm.turn == 1 && calm.done < 2 -> "Drag the marked defender closer"
                else -> null
            }
            if (cue != null) WorldHint(cue, Modifier.align(Alignment.BottomCenter).padding(6.dp))
        }
        WorldPauseCard(clock)
    }
}

/** Once engaged, returning the thumb to the centre must also stop the player. */
internal fun raidKnob(origin: Offset, delta: Offset, density: Float): Offset {
    val distance = delta.getDistance()
    if (distance < 6f * density) return origin
    return origin + delta * minOf(1f, 56f * density / distance)
}

internal class KabaddiFeel {
    val bodies = Array(14) { RaidMotion(it) }
    val sticks = HashMap<Long, Triple<Int, Offset, Offset>>(); var cheerAt = -9f; var diveAt = -9f; var resultAt = -9f; var photo = 0f; var stepT = 0f; var dp = 1f; var stick: Offset? = null; var knob = Offset.Zero }

// ==================== DRAWING ====================

private fun DrawScope.drawKabaddi(v: KabaddiView, s: KabaddiState, feel: KabaddiFeel, t: Float, night: Boolean, kit: Color, ink: TextMeasurer, reduced: Boolean) {
    val u = v.u; val L = Kabaddi.L
    drawKabaddiGround(v, if (reduced) 0f else t, night)
    // The mat: saffron with darker side strips and white lines.
    fun quad(x0: Float, y0: Float, x1: Float, y1: Float, c: Color) { val a = v.at(x0, y0); val b = v.at(x1, y0); val cc = v.at(x1, y1); val d = v.at(x0, y1); drawPath(Path().apply { moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(cc.x, cc.y); lineTo(d.x, d.y); close() }, c) }
    quad(-.03f, -.03f, 1.03f, L + .05f, Color(0xFF6A3A2A).copy(alpha = .35f)); quad(-.02f, -.02f, 1.02f, L + .02f, Color(0xFFB8452A))
    quad(0f, 0f, 1f, L, Color(0xFFF08A3A)); quad(0f, 0f, .07f, L, Color(0xFFD86A2A)); quad(.93f, 0f, 1f, L, Color(0xFFD86A2A))
    for (b in 0 until 8) quad(.07f, L * b / 8f, .93f, L * (b + 1) / 8f, if (b % 2 == 0) Color(0xFFF3963F) else Color(0xFFEE8836))
    val lw = u * .007f; fun line(x0: Float, y0: Float, x1: Float, y1: Float, w: Float = lw, c: Color = Color.White.copy(alpha = .92f)) = drawLine(c, v.at(x0, y0), v.at(x1, y1), w, StrokeCap.Round)
    line(0f, 0f, 1f, 0f); line(0f, L, 1f, L); line(0f, 0f, 0f, L); line(1f, 0f, 1f, L); line(.07f, 0f, .07f, L, lw * .7f); line(.93f, 0f, .93f, L, lw * .7f)
    line(0f, Kabaddi.MID, 1f, Kabaddi.MID, lw * 2.4f)
    for (sgn in intArrayOf(-1, 1)) { val by = Kabaddi.MID + sgn * Kabaddi.BAULK; line(.07f, by, .93f, by); val bo = Kabaddi.MID + sgn * Kabaddi.BONUS; var x = .07f; while (x < .93f) { line(x, bo, minOf(.93f, x + .025f), bo, lw * .8f, Color(0xFFFFE9A8)); x += .045f } }
    // Which half is raiding: a soft light over it.
    if (s.phase == 1) { val att = s.turn; val y0 = if (att == 0) 0f else Kabaddi.MID; quad(0f, y0, 1f, y0 + Kabaddi.MID, Color.White.copy(alpha = if (reduced) .06f else .06f + .03f * sin(t * 4f))) }
    // Players, back to front.
    val r = s.men[s.raider]; val order = s.men.indices.sortedBy { s.men[it].y }
    for (i in order) { val m = s.men[i]; val f = v.at(m.x, m.y); val sz = u * .175f * v.k(m.y); val isR = i == s.raider
        if (i == s.active && (s.turn == 1 || s.two) && !m.out && s.phase == 1) { drawOval(Color(0xFFFFE27A), f - Offset(sz * .4f, sz * .13f), Size(sz * .8f, sz * .26f), style = Stroke(sz * .06f)); poly(Color(0xFFFFE27A), f - Offset(sz * .09f, sz * 1.22f), f - Offset(-sz * .09f, sz * 1.22f), f - Offset(0f, sz * 1.08f)) }
        if (isR && s.phase != 2) {
            val ring = if (s.tags > 0 || s.bonus) Color(0xFFFFE27A) else Color.White
            val foot = f - Offset(sz * .42f, sz * .14f)
            val oval = Size(sz * .84f, sz * .28f)
            drawOval(Color(0xFF472139), foot, oval, style = Stroke(sz * .10f))
            drawOval(ring, foot, oval, style = Stroke(sz * .055f))
        }
        val motion = feel.bodies[i]
        raidFigure(f, sz, if (m.team == 0) KabaddiOurs else kit, motion.facing, motion.body, m.n + 1,
            if (m.out) .5f else 1f, m.touched && !m.out, ink)
    }
    // Keep the breath timer above the raider.
    if (s.phase == 1) { val f = v.at(r.x, r.y); val sz = u * .175f * v.k(r.y); val c = f - Offset(0f, sz * 1.45f); val left = 1f - s.time / Kabaddi.RAID
        drawCircle(Color.Black.copy(alpha = .25f), sz * .2f, c); drawArc(if (left > .3f) Color(0xFF7CE08A) else Color(0xFFFF7A6A), -90f, 360f * left, false, c - Offset(sz * .17f, sz * .17f), Size(sz * .34f, sz * .34f), style = Stroke(sz * .07f, cap = StrokeCap.Round))
        if (s.grip > 0f) { drawRoundRect(Color.Black.copy(alpha = .3f), c + Offset(-sz * .4f, sz * .28f), Size(sz * .8f, sz * .1f), CornerRadius(sz * .05f)); drawRoundRect(Color(0xFFFF5A4A), c + Offset(-sz * .4f, sz * .28f), Size(sz * .8f * s.grip, sz * .1f), CornerRadius(sz * .05f)) }
        // Point to the return line without drawing text across a moving face.
        if ((s.turn == 0 || s.two) && (s.tags > 0 || s.bonus)) {
            val dir = if (s.turn == 0) 1f else -1f
            val aim = v.at(r.x.coerceIn(.1f, .9f), Kabaddi.MID)
            val offset = if (reduced) 0f else .04f * sin(t * 6f)
            val tip = aim + Offset(0f, dir * sz * (.21f + offset))
            for ((colour, width) in listOf(Color(0xFF46293E) to .13f, Color(0xFFFFE27A) to .075f)) {
                for (side in listOf(-1, 1)) drawLine(colour, tip + Offset(side * sz * .19f, -dir * sz * .16f), tip, sz * width, StrokeCap.Round)
            }
        }
    }
    if (night) { nightVeil(); for (k in 0..3) lampGlow(Offset(if (k % 2 == 0) size.width * .05f else size.width * .95f, if (k < 2) size.height * .08f else size.height * .92f), size.width * .8f, .3f, Color(0xFFFFF0C8)); lampGlow(v.at(.5f, Kabaddi.MID), u * 1.1f, .3f, Color(0xFFFFC27A)) }
    feel.stick?.let { c -> drawCircle(Color.White, 56f * feel.dp, c, alpha = .16f); drawCircle(Color.White, 56f * feel.dp, c, alpha = .45f, style = Stroke(2f * feel.dp)); drawCircle(Color.White, 22f * feel.dp, feel.knob, alpha = .7f) }
    for ((_, c, knob) in feel.sticks.values) { drawCircle(Color.White, 56f * feel.dp, c, alpha = .16f); drawCircle(Color.White, 56f * feel.dp, c, alpha = .45f, style = Stroke(2f * feel.dp)); drawCircle(Color.White, 22f * feel.dp, knob, alpha = .7f) }
}

/** Two players on one screen: each finger belongs to the half of the screen it first touched; the top half plays for Player 2. A drag moves, a tap picks a defender or tackles. */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.kabaddiDuoTouch(feel: KabaddiFeel, s: () -> KabaddiState, room: () -> Size) {
    class Finger(val team: Int, val from: Offset) { var moved = false }
    val fingers = HashMap<Long, Finger>()
    awaitPointerEventScope { while (true) { val e = awaitPointerEvent()
        for (c in e.changes) { val id = c.id.value
            if (c.pressed && !c.previousPressed) { fingers[id] = Finger(if (c.position.y < size.height / 2f) 1 else 0, c.position); c.consume(); continue }
            val f = fingers[id] ?: continue; c.consume()
            if (c.pressed) { val dv = c.position - f.from; if (f.moved || dv.getDistance() > 10.dp.toPx()) { f.moved = true; feel.sticks[id] = Triple(f.team, f.from, raidKnob(f.from, dv, feel.dp)) } }
            else { fingers.remove(id); feel.sticks.remove(id); if (!f.moved) { val (x, y) = KabaddiView(room()).court(f.from); Kabaddi.tap(s(), x, y, f.team) } }
        } } }
}

/** The village ground round the mat: packed earth, marigold bunting, a few trees and the crowd. */
private fun DrawScope.drawKabaddiGround(v: KabaddiView, t: Float, night: Boolean) {
    val u = v.u; drawRect(Brush.verticalGradient(listOf(Color(0xFFE2B47A), Color(0xFFD49A5E), Color(0xFFC88A50))))
    for (k in 0 until 40) { val x = (k * 97 % 101) / 101f * size.width; val y = (k * 53 % 97) / 97f * size.height; drawOval(Color(0xFFB87A40), Offset(x, y), Size(u * .04f, u * .012f), alpha = .3f) }
    val top = v.at(0f, -.06f).y; val bottom = v.at(0f, Kabaddi.L + .08f).y
    // Crowd rows above and below the mat.
    val heads = listOf(Color(0xFF3A2A1A), Color(0xFF1A1A1A), Color(0xFF6A3A1A)); val shirts = listOf(Color(0xFFE85A9A), Color(0xFFFFD45E), Color(0xFF3AB8C8), Color(0xFF7CC86A), Color(0xFFFF8A4A), Color(0xFFFFFFFF), Color(0xFF8A6AE0))
    fun person(c0: Offset, sz: Float, k: Int, seed: Int, back: Boolean) { val hop = if ((k + seed) % 3 == 0) abs(sin(t * 3f + k)) * sz * .15f else 0f; val c = c0 - Offset(0f, hop)
        drawRoundRect(shirts[(k * 5 + seed) % shirts.size], c - Offset(sz * .3f, sz * .1f), Size(sz * .6f, sz * .6f), CornerRadius(sz * .2f)); drawCircle(Color(0xFFC88A5A), sz * .22f, c - Offset(0f, sz * .25f)); drawArc(heads[(k + seed) % 3], 180f, 180f, true, c - Offset(sz * .23f, sz * .5f), Size(sz * .46f, sz * .36f))
        if (back && (k + seed) % 4 == 0) { val arm = if (sin(t * 4f + k) > 0) -sz * .35f else -sz * .2f; stick(c + Offset(sz * .25f, 0f), c + Offset(sz * .4f, arm), sz * .1f, Color(0xFFC88A5A)) } }
    fun crowd(y: Float, n: Int, sz: Float, seed: Int, back: Boolean) { for (k in 0 until n) person(Offset((k + .5f) / n * size.width + ((k * 37 + seed) % 7 - 3) * sz * .1f, y), sz, k, seed, back) }
    // On a wide screen the mat sits in the middle: fill the earth on either side with more of the village.
    val side = v.at(-.08f, Kabaddi.L / 2).x; if (side > u * .2f) { val step = u * .13f; var row = 0; var y = top + u * .04f
        while (y < bottom) { for (col in 0 until 6) { val dx = u * .09f + col * u * .13f + (if (row % 2 == 0) 0f else u * .06f); if (dx > side - u * .05f) break
            person(Offset(side - dx, y), u * .1f, row * 7 + col, col + 2, true); person(Offset(size.width - side + dx, y), u * .1f, row * 5 + col + 3, col + 4, true) }
            y += step; row++ } }
    val room = top; if (room > u * .25f) { for (row in 0..2) { val y = top - u * .06f - row * u * .09f; if (y > u * .05f) crowd(y, 11 - row, u * .1f, row * 3, true) } }
    // Marigold bunting across the top.
    val by = maxOf(u * .04f, top - u * .32f); for (k in 0..14) { val x0 = size.width * k / 14f; val x1 = size.width * (k + 1) / 14f; val sag = u * .03f; for (j in 0..5) { val q = j / 5f; val x = x0 + (x1 - x0) * q; val y = by + sag * 4 * q * (1 - q) + sin(t * 1.5f + k) * u * .004f; drawCircle(if (j % 2 == 0) Color(0xFFFFA62B) else Color(0xFFFFD45E), u * .013f, Offset(x, y)) }
        poly(listOf(Color(0xFFE8423A), Color(0xFF2E9E5A), Color(0xFF2F6FE0), Color(0xFFFFD45E))[k % 4], Offset(x0 + (x1 - x0) * .35f, by + sag * .9f), Offset(x0 + (x1 - x0) * .65f, by + sag * .9f), Offset(x0 + (x1 - x0) * .5f, by + sag + u * .05f)) }
    if (size.height - bottom > u * .2f) { for (row in 0..2) { val y = bottom + u * .1f + row * u * .1f; if (y < size.height - u * .02f) crowd(y, 9 + row, u * .11f, row * 5 + 1, false) } }
    if (!night) for (k in 0..1) drawTree(Offset(if (k == 0) size.width * .06f else size.width * .94f, top - u * .02f), u * .32f, k)
}

/** Render state stays out of the match save. Footfalls follow distance travelled, even under a tackle. */
internal class RaidMotion(index: Int) {
    var facing = if (index < 7) 0f else kotlin.math.PI.toFloat()
    var body = Moves.ready(index.toFloat())
    private var cycle = index * .17f
    fun advance(s: KabaddiState, index: Int, time: Float, dt: Float) {
        val m = s.men[index]
        val raid = index == s.raider
        val opponent = s.men[s.raider]
        val speed = sqrt(m.vx * m.vx + m.vy * m.vy)
        val running = (speed / .36f).coerceIn(0f, 1f)
        val chasing = !raid && m.team != s.turn && !m.out
        val angle = when {
            chasing -> kotlin.math.atan2(opponent.x - m.x, m.y - opponent.y)
            raid && speed > .035f -> kotlin.math.atan2(m.vx, -m.vy)
            else -> facing
        }
        val change = kotlin.math.atan2(sin(angle - facing), cos(angle - facing))
        facing += change * (1f - kotlin.math.exp(-dt * 13f))
        cycle = (cycle + speed * dt / (.13f + .097f * running)) % 1f
        val target = when {
            raid && s.phase == 2 && s.held -> RaidDown
            m.out -> RaidBench
            s.phase == 2 && s.scored < 0 -> Moves.ready(time + index)
            s.phase == 2 -> if (m.team == s.scored) Moves.cheer(time, index.toFloat()) else Moves.sad
            chasing && (m.hold || m.lunge > 0f) -> RaidGuard.mix(RaidReach, if (m.hold) 1f else glide(.45f - m.lunge, 0f, .14f))
            !raid && !chasing -> Moves.idle(time + index)
            else -> {
                val low = if (raid) Moves.ready(time) else RaidGuard
                val run = Moves.run(cycle, running)
                val move = low.mix(run, running * if (raid) 1f else .62f)
                val dodge = if (raid && s.dodge > 0f) sin(s.dodge * 6.28f) else 0f
                move.with(lean = move.v(3) + V3(change.coerceIn(-1f, 1f) * .105f + .18f * dodge, -.065f * dodge, .02f),
                    head = change.coerceIn(-.7f, .7f) * .48f)
            }
        }
        body = body.mix(target, 1f - kotlin.math.exp(-dt * if (speed > .1f) 29f else 15f))
    }
}
private val RaidGuard = Pose(hip = V3(0f, .67f, -.10f), lean = V3(0f, .43f, .23f),
    lf = V3(-.32f, .08f, .11f), rf = V3(.32f, .08f, -.11f), lh = V3(-.55f, .83f, .38f), rh = V3(.55f, .83f, .38f))
private val RaidReach = Pose(hip = V3(0f, .44f, -.13f), lean = V3(0f, .18f, .46f),
    lf = V3(-.17f, .08f, .26f), rf = V3(.13f, .12f, -.81f), lh = V3(-.16f, .41f, .82f), rh = V3(.16f, .37f, .82f), roll = .52f)
private val RaidDown = Pose(hip = V3(0f, .13f, -.2f), lean = V3(.04f, .03f, .48f),
    lf = V3(-.22f, .09f, -.98f), rf = V3(.25f, .09f, -.92f), lh = V3(-.30f, .08f, .66f), rh = V3(.24f, .08f, .65f), roll = 1.16f)
private val RaidBench = Moves.sad.with(hip = V3(0f, .38f, -.12f), lh = V3(-.16f, .43f, .26f), rh = V3(.16f, .43f, .26f),
    lf = V3(-.14f, .07f, .34f), rf = V3(.14f, .07f, .34f))
private val RaidSkin = listOf(Color(0xFFBC7C51), Color(0xFF87502F), Color(0xFFD99E72), Color(0xFF67402E))

private fun DrawScope.raidFigure(f: Offset, sz: Float, kit: Color, facing: Float, body: Pose, number: Int,
    alpha: Float, touched: Boolean, ink: TextMeasurer? = null) {
    val cam = SportCamera().apply {
        zoom = 4.75f
        fit(Size(sz, sz))
        look(V3(0f, 3.9f, -7.6f), V3(0f, .8f, 0f))
    }
    val feet = cam.at(V3.Zero)
    val shirt = if (alpha < 1f) kit.lit(-.35f) else kit
    val gear = Kit(shirt, shirt.lit(-.48f), skin = RaidSkin[number % 4], hat = Hat.NONE,
        shorts = true, number = number, tall = .97f + .018f * (number % 4))
    withTransform({ translate(f.x - feet.x, f.y - feet.y) }) {
        drawFigure(cam, V3.Zero, facing, body, gear, ink = ink, dim = (1f - alpha) * .45f)
    }
    if (touched) {
        val c = f - Offset(0f, sz * 1.18f)
        drawCircle(Color(0xFF563206), sz * .097f, c)
        drawCircle(Color(0xFFFFE27A), sz * .075f, c)
    }
}

internal fun DrawScope.drawKabaddiPlayer(f: Offset, sz: Float, kit: Color, fx: Float, fy: Float, run: Float, pose: Int,
    number: Int, alpha: Float = 1f, touched: Boolean = false) {
    val body = when (pose) {
        1 -> Moves.run(run / 6.28f)
        2 -> RaidReach
        3 -> RaidBench
        4 -> Moves.cheer(run * .1f)
        5 -> RaidDown
        6 -> RaidGuard
        else -> Moves.ready(run * .1f)
    }
    raidFigure(f, sz, kit, kotlin.math.atan2(fx, -fy), body, number, alpha, touched)
}

// ==================== COVER AND GUIDE ====================

internal fun DrawScope.drawKabaddiCover(@Suppress("UNUSED_PARAMETER") ink: TextMeasurer) {
    val z = minOf(size.width, size.height) * .86f; val c = Offset(size.width / 2, size.height / 2)
    drawRoundRect(Color(0xFFF08A3A), c - Offset(z * .46f, z * .46f), Size(z * .92f, z * .92f), CornerRadius(z * .14f))
    drawLine(Color.White, c + Offset(-z * .46f, -z * .02f), c + Offset(z * .46f, -z * .02f), z * .025f); drawLine(Color.White.copy(alpha = .8f), c + Offset(-z * .46f, -z * .2f), c + Offset(z * .46f, -z * .2f), z * .01f)
    for (k in 0..6) drawCircle(if (k % 2 == 0) Color(0xFFFFA62B) else Color(0xFFFFD45E), z * .035f, c + Offset(-z * .36f + k * z * .12f, -z * .38f + sin(k * 1.1f) * z * .02f))
    drawKabaddiPlayer(c + Offset(-z * .2f, z * .1f), z * .55f, KabaddiKits[0], .9f, .2f, 0f, 6, 3)
    drawKabaddiPlayer(c + Offset(z * .14f, z * .36f), z * .62f, KabaddiOurs, -.8f, -.4f, 1.6f, 1, 7)
}

private fun DrawScope.kabaddiPage(): Pair<Float, Offset> { val u = minOf(size.width / 3.6f, size.height / 3.4f); val c = Offset(size.width / 2, size.height / 2)
    drawRoundRect(Color(0xFFF08A3A), c - Offset(u * 1.7f, u * 1.6f), Size(u * 3.4f, u * 3.2f), CornerRadius(u * .3f)); drawLine(Color.White, c + Offset(-u * 1.7f, u * .3f), c + Offset(u * 1.7f, u * .3f), u * .05f)
    drawLine(Color.White.copy(alpha = .8f), c + Offset(-u * 1.7f, -u * .3f), c + Offset(u * 1.7f, -u * .3f), u * .02f); return u to c }
internal val KabaddiGuide = pausing(listOf(
    GuidePage("Raid", "Drag to run into their half. Touch a defender, then get back over the middle line.", 4f) { t, _ -> val (u, c) = kabaddiPage(); val k = if (t < 2f) soft(t, .2f, 1.6f) else 1f - soft(t, 2.2f, 3.6f); val p = c + Offset(-u * .2f + k * u * .7f, u * .9f - k * u * 1.8f)
        drawKabaddiPlayer(c + Offset(u * .6f, -u * 1f), u * .9f, KabaddiKits[0], 0f, 1f, 0f, 6, 2, touched = t > 1.6f); drawKabaddiPlayer(c + Offset(-u * .9f, -u * 1.1f), u * .9f, KabaddiKits[0], 0f, 1f, 0f, 6, 4)
        drawKabaddiPlayer(p, u * .9f, KabaddiOurs, 0f, if (t < 2f) -1f else 1f, t * 10f, 1, 5); drawFinger(c + Offset(u * 1.2f, u * 1.2f) + Offset(k * u * .3f, -k * u * .4f), u * .6f, 1f, true) },
    GuidePage("Bonus line", "With six or more defenders, step over the dotted line for an extra point.", 4f) { t, _ -> val (u, c) = kabaddiPage(); var x = -u * 1.5f; while (x < u * 1.5f) { drawLine(Color(0xFFFFE9A8), c + Offset(x, -u * .9f), c + Offset(x + u * .1f, -u * .9f), u * .03f); x += u * .18f }
        val k = soft(t, .3f, 1.8f); drawKabaddiPlayer(c + Offset(0f, u * .6f - k * u * 1.7f), u * 1f, KabaddiOurs, 0f, -1f, t * 10f, if (k < 1f) 1 else 4, 5); if (t > 1.9f) drawCircle(Color(0xFFFFD45E), u * .15f * soft(t, 1.9f, 2.3f), c + Offset(u * .5f, -u * 1.3f)) },
    GuidePage("Tackle", "When they raid, drag your ringed defender close, then tap to grab the raider together.", 4f) { t, _ -> val (u, c) = kabaddiPage(); val dive = t > 2f; val p = c + Offset(0f, u * .1f)
        drawKabaddiPlayer(p, u * .9f, KabaddiKits[0], 0f, 1f, t * 8f, if (dive) 5 else 1, 4); for (m in intArrayOf(-1, 1)) drawKabaddiPlayer(p + Offset(m * u * (if (dive) .35f else .9f), u * .7f - (if (dive) u * .4f else 0f)), u * .9f, KabaddiOurs, -m * .9f, -.3f, 0f, if (dive) 2 else 6, 3 + m)
        if (t > 1.4f && t < 2.2f) drawFinger(c + Offset(u * .9f, u * 1.1f), u * .6f, 1f, true) },
    GuidePage("Breath and grip", "The ring over the raider is his breath. If it runs out, or the red grip bar fills, the raid is lost.", 4f) { t, _ -> val (u, c) = kabaddiPage(); val left = 1f - (t / 4f); drawKabaddiPlayer(c + Offset(0f, u * .8f), u * 1.2f, KabaddiOurs, 0f, -1f, t * 10f, 1, 5)
        val h = c - Offset(0f, u * .9f); drawCircle(Color.Black.copy(alpha = .25f), u * .3f, h); drawArc(if (left > .3f) Color(0xFF7CE08A) else Color(0xFFFF7A6A), -90f, 360f * left, false, h - Offset(u * .25f, u * .25f), Size(u * .5f, u * .5f), style = Stroke(u * .1f, cap = StrokeCap.Round)) }
))
