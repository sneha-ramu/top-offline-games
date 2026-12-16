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
    val endless = mode == BoardMode.ENDLESS; val two = mode == BoardMode.FRIENDS; val slot = mode.slot(game.id)
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<KabaddiState>(store, slot, session) { (if (two) it.two else !it.two && it.endless == endless && (endless || it.level == level)) && !it.over }
    var s by remember(session) { mutableStateOf(saved?.let { Kabaddi.copy(it).also { q -> if (q.phase == 1) { q.phase = 0; q.wait = 1.2f } } } ?: if (two) Kabaddi.duel(Random.nextInt(1, 1_000_000)) else Kabaddi.new(level, Random.nextInt(1, 1_000_000), endless)) }
    var calm by remember(session) { mutableStateOf(Kabaddi.copy(s)) }; var finished by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    AutoSaveGame(store, slot, session, inProgress = !finished) { calm }
    var result by remember(session) { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val words = remember(session) { Duel2pSay() }; val clock = rememberWorldClock(session); val night = Look.dark; val ink = rememberTextMeasurer()
    val feel = remember(session) { KabaddiFeel() }; var room by remember { mutableStateOf(Size(1f, 1f)) }
    val kit = if (two) KabaddiKits[0] else KabaddiKits[(if (endless) calm.wins else level - 1) % KabaddiKits.size]
    fun say(text: String) { cheer = text; feel.cheerAt = clock.time }
    fun tell(e: KabaddiEvent) { val v = KabaddiView(room); val at = v.at(e.x, e.y, .12f); when (e.kind) {
        "go" -> { store.playClip("ref_whistle.wav", 4, .35f); if (two) say("${duel2pName(e.n)} raids!") else if (e.n == 0) say("Your raid!") else say("Defend!") }
        "tag" -> { store.playClip("kabaddi_tag.wav", gain = .55f); sparks.burst(at, if (e.n == 0) Color(0xFFFFE27A) else Color.White, v.u * .05f, 8); if (e.n == 0 || two) { words.say("Touch!", at, Color(0xFFFFE27A)); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } }
        "dive" -> { store.playClip("kabaddi_step.wav", -3, .45f); feel.diveAt = clock.time }
        "bonus" -> { store.playClip("coins_in.wav", gain = .4f); words.say("Bonus!", at, Color(0xFFFFD45E)) }
        "pick" -> store.playTap()
        "time" -> store.playClip("crowd_ooh.wav", gain = .4f)
        "home", "caught" -> { feel.resultAt = clock.time; val good = e.n == 0 || two; if (e.kind == "caught") { store.playClip("kabaddi_tackle.wav", gain = .6f); haptic.performHapticFeedback(HapticFeedbackType.LongPress) } else store.playClip("kabaddi_step.wav", 3, .5f)
            say(s.said); if (good) { store.playClip("crowd_cheer.wav", gain = .5f); sparks.burst(at, Color(0xFFFFE27A), v.u * .1f, 12) } else store.playClip("crowd_ooh.wav", gain = .4f) }
        "allout" -> { store.playClip("crowd_horn.wav", gain = .5f); store.playClip("crowd_clap.wav", gain = .5f) }
        "extra" -> { store.playClip("ref_whistle.wav", gain = .5f); say("Level scores! One more raid each") }
        "end" -> { store.playClip("ref_whistle.wav", -2, .6f) } } }

    WorldLoop(clock, running = !finished) { dt ->
        feel.stick?.let { st -> val dv = feel.knob - st; val k = 1f / (56f * feel.dp); Kabaddi.steer(s, dv.x * k, dv.y * k) }
        for ((team, st, knob) in feel.sticks.values) { val dv = knob - st; val k = 1f / (56f * feel.dp); Kabaddi.steer(s, dv.x * k, dv.y * k, team) }
        Kabaddi.step(s, dt); for (e in s.events.toList()) tell(e); s.events.clear()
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

    val left = Kabaddi.raidsLeft(calm); val title = (if (endless) "Match ${calm.wins + 1} · " else "") + if (left == 0) "Last raid" else "$left raids left"
    WorldTable(side = 290.dp,
        top = { m, _ -> DuoCard(m, title, Side(if (two) duel2pName(0) else "You", "${calm.us}", calm.turn == 0, KabaddiOurs), Side(if (two) duel2pName(1) else Kabaddi.team(calm), "${calm.them}", calm.turn == 1, kit)) },
        tools = { m, wide -> val people: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) FriendsTool(it, store, game.id, mode) }
            if (two) ToolGrid(m, wide, { ToolTile(it, Icons.Rounded.Pause, "Pause", ready = !finished) { store.playTap(); clock.paused = true } }, people)
            else ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.PanTool, "Tackle", active = calm.turn == 1 && calm.phase == 1, ready = !finished && calm.turn == 1 && calm.phase == 1) { if (Kabaddi.tackle(s)) store.playTap() } },
            { ToolTile(it, Icons.Rounded.Pause, "Pause", ready = !finished) { store.playTap(); clock.paused = true } },
            { EndlessTool(it, store, game.id, endless, !state.dailyModeActive && !finished) }, people) }
    ) { _ ->
        Canvas(Modifier.fillMaxSize().semantics { contentDescription = if (two) "Kabaddi court. ${duel2pName(0)} ${calm.us}, ${duel2pName(1)} ${calm.them}. ${duel2pName(calm.turn)} raids. Each player uses their own half of the screen: drag to move, tap to tackle." else "Kabaddi court. You ${calm.us}, ${Kabaddi.team(calm)} ${calm.them}. ${if (calm.turn == 0) "Your raid: drag to run, touch a defender and come back over the middle line." else "Defend: drag your ringed player, tap to tackle the raider."}" }
            .pointerInput(session, two) { feel.dp = 1.dp.toPx(); if (two) kabaddiDuoTouch(feel, { s }, { room }) else awaitEachGesture { val d = awaitFirstDown(); d.consume(); var moved = false
                while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == d.id } ?: break; c.consume(); if (!c.pressed) break
                    val dv = c.position - d.position; if (dv.getDistance() > 10.dp.toPx()) { moved = true; feel.stick = d.position; feel.knob = d.position + dv * minOf(1f, 56.dp.toPx() / dv.getDistance()) } }
                feel.stick = null; if (!moved) { val (x, y) = KabaddiView(room).court(d.position); Kabaddi.tap(s, x, y) } } }
        ) { clock.frame; room = size; drawKabaddi(KabaddiView(size), s, feel, clock.time, night, kit, ink) }
        SparkLayer(sparks, Modifier.fillMaxSize()); Duel2pSayLayer(words, Modifier.fillMaxSize()); Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
        if (two) { val w = Kabaddi.duelWinner(calm)
            Duel2pCover(result, maxOf(w, 0), if (w < 0) "A draw" else "${duel2pName(w)} wins!", "${duel2pName(0)} ${calm.us}, ${duel2pName(1)} ${calm.them}. Matches won: ${calm.p1 + if (w == 0) 1 else 0} to ${calm.p2 + if (w == 1) 1 else 0}.", "Play again") {
                val n = Kabaddi.duel(Random.nextInt(1, 1_000_000), calm.copy(p1 = calm.p1 + if (w == 0) 1 else 0, p2 = calm.p2 + if (w == 1) 1 else 0)); s = n; calm = Kabaddi.copy(n); finished = false; result = false; cheer = null; store.playTap() } }
        if (calm.done < 2 && !finished) WorldHint(if (two) "Each player uses their own half · drag to move · tap to tackle" else if (calm.turn == 0) "Drag to run up · touch a defender · come back over the middle line" else "Drag your ringed player · tap to tackle when the raider is close", Modifier.align(Alignment.BottomCenter).padding(12.dp))
        WorldPauseCard(clock)
    }
}

internal class KabaddiFeel { val sticks = HashMap<Long, Triple<Int, Offset, Offset>>(); var cheerAt = -9f; var diveAt = -9f; var resultAt = -9f; var photo = 0f; var stepT = 0f; var dp = 1f; var stick: Offset? = null; var knob = Offset.Zero }

// ==================== DRAWING ====================

private fun DrawScope.drawKabaddi(v: KabaddiView, s: KabaddiState, feel: KabaddiFeel, t: Float, night: Boolean, kit: Color, ink: TextMeasurer) {
    val u = v.u; val L = Kabaddi.L
    drawKabaddiGround(v, t, night)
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
    if (s.phase == 1) { val att = s.turn; val y0 = if (att == 0) 0f else Kabaddi.MID; quad(0f, y0, 1f, y0 + Kabaddi.MID, Color.White.copy(alpha = .06f + .03f * sin(t * 4f))) }
    // Players, back to front.
    val r = s.men[s.raider]; val order = s.men.indices.sortedBy { s.men[it].y }
    for (i in order) { val m = s.men[i]; val f = v.at(m.x, m.y); val sz = u * .175f * v.k(m.y); val isR = i == s.raider
        val face = if (isR) (if (m.team == 0) 0f to -1f else 0f to 1f) else { val dx = r.x - m.x; val dy = r.y - m.y; val l = sqrt(dx * dx + dy * dy).coerceAtLeast(.001f); dx / l to dy / l }
        val sp = sqrt(m.vx * m.vx + m.vy * m.vy); val after = s.phase == 2
        val pose = when { isR && after && s.held -> 5; m.out -> 3; m.lunge > 0f -> 2; after && m.team == s.scored && t - feel.resultAt < 1.7f -> 4; isR && sp > .03f -> 1; isR -> 0; else -> 6 }
        if (i == s.active && (s.turn == 1 || s.two) && !m.out && s.phase == 1) { drawOval(Color(0xFFFFE27A), f - Offset(sz * .4f, sz * .13f), Size(sz * .8f, sz * .26f), style = Stroke(sz * .06f)); poly(Color(0xFFFFE27A), f - Offset(sz * .09f, sz * 1.22f), f - Offset(-sz * .09f, sz * 1.22f), f - Offset(0f, sz * 1.08f)) }
        if (isR && s.phase == 1) drawOval(Color.White.copy(alpha = .5f + .2f * sin(t * 8f)), f - Offset(sz * .4f, sz * .13f), Size(sz * .8f, sz * .26f), style = Stroke(sz * .05f))
        drawKabaddiPlayer(f, sz, if (m.team == 0) KabaddiOurs else kit, face.first, face.second, t * 10f + i, pose, m.n + 1, if (m.out) .55f else 1f, m.touched && !m.out)
    }
    // The raider's breath: a ring of time over his head, and a chant.
    if (s.phase == 1) { val f = v.at(r.x, r.y); val sz = u * .175f * v.k(r.y); val c = f - Offset(0f, sz * 1.45f); val left = 1f - s.time / Kabaddi.RAID
        drawCircle(Color.Black.copy(alpha = .25f), sz * .2f, c); drawArc(if (left > .3f) Color(0xFF7CE08A) else Color(0xFFFF7A6A), -90f, 360f * left, false, c - Offset(sz * .17f, sz * .17f), Size(sz * .34f, sz * .34f), style = Stroke(sz * .07f, cap = StrokeCap.Round))
        if (s.grip > 0f) { drawRoundRect(Color.Black.copy(alpha = .3f), c + Offset(-sz * .4f, sz * .28f), Size(sz * .8f, sz * .1f), CornerRadius(sz * .05f)); drawRoundRect(Color(0xFFFF5A4A), c + Offset(-sz * .4f, sz * .28f), Size(sz * .8f * s.grip, sz * .1f), CornerRadius(sz * .05f)) }
        val beat = (t * 2.2f) % 1f; duel2pText(ink, "kabaddi", c + Offset(sz * .55f + beat * sz * .3f, -sz * .1f - beat * sz * .35f), sz * .19f, Color.White, Color(0xFF4A1A10), alpha = (1f - beat) * .9f) }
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
            if (c.pressed) { val dv = c.position - f.from; if (dv.getDistance() > 10.dp.toPx()) { f.moved = true; feel.sticks[id] = Triple(f.team, f.from, f.from + dv * minOf(1f, 56.dp.toPx() / dv.getDistance())) } }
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

/** A kabaddi player in vest and shorts, feet at [f], [sz] tall. [fx], [fy] the way they face. Poses: 0 ready, 1 running, 2 diving, 3 sitting out, 4 cheering, 5 held down, 6 defending crouch. */
internal fun DrawScope.drawKabaddiPlayer(f: Offset, sz: Float, kit: Color, fx: Float, fy: Float, run: Float, pose: Int, number: Int, alpha: Float = 1f, touched: Boolean = false) {
    val skin = listOf(Color(0xFFC88A5A), Color(0xFFA86A3A), Color(0xFFE0A878), Color(0xFF8A5A3A))[number % 4]; val hair = Color(0xFF1E1A1A); val shorts = kit.lit(-.35f)
    if (pose == 5 || pose == 2) { val ang = if (pose == 5) (if (fx < 0) -80f else 80f) else if (abs(fx) < .3f) 0f else if (fx < 0) -40f else 40f
        shade(f + Offset(if (fx < 0) -sz * .2f else sz * .2f, 0f), sz * .42f, sz * .1f, .3f * alpha)
        withTransform({ rotate(ang, f); if (pose == 2 && abs(fx) < .3f) scale(1f, .82f, f) }) { drawKabaddiPlayer(f, sz, kit, 0f, if (pose == 2) fy else 1f, run, if (pose == 2) 7 else 3, number, alpha, touched) }; return }
    if (pose != 3) shade(f, sz * .24f, sz * .075f, .3f * alpha)
    val back = fy < -.3f; val side = abs(fx) > .55f; val left = fx < 0f; val stride = if (pose == 1) sin(run) else 0f
    val crouch = when (pose) { 6 -> .14f; 0 -> .1f; 7 -> .08f; 3 -> .3f; else -> .03f }; val hop = if (pose == 4) abs(sin(run * .5f)) * sz * .12f else abs(stride) * sz * .03f; val b = f - Offset(0f, hop)
    withTransform({ if (side && left) scale(-1f, 1f, f) }) {
        val hipY = -sz * (.36f - crouch); val wide = if (pose == 6 || pose == 0) 1.6f else 1f
        if (pose == 3) drawRoundRect(Color(0xFF8A5A3A), b + Offset(-sz * .22f, -sz * .16f), Size(sz * .44f, sz * .07f), CornerRadius(sz * .02f), alpha = alpha)
        else for (m in intArrayOf(-1, 1)) { val k = if (side) stride * m else 0f; val hip = b + Offset(m * sz * .07f * (if (side) .4f else 1f), hipY); val foot = b + Offset(m * sz * .08f * wide * (if (side) .5f else 1f) + k * sz * .15f, -maxOf(0f, -stride * m) * sz * .06f)
            val knee = Offset((hip.x + foot.x) / 2 + m * sz * .06f * (crouch * 6f), (hip.y + foot.y) / 2 + sz * crouch * .1f); stick(hip, knee, sz * .095f, skin); stick(knee, foot - Offset(0f, sz * .03f), sz * .085f, skin); drawOval(skin.lit(-.15f), foot - Offset(sz * .045f, sz * .04f), Size(sz * .1f, sz * .05f)) }
        val waist = b + Offset(0f, hipY - (if (pose == 3) sz * .12f else 0f)); drawRoundRect(shorts, waist + Offset(-sz * .13f, -sz * .07f), Size(sz * .26f, sz * .13f), CornerRadius(sz * .04f), alpha = alpha)
        val lean = if (pose == 6 || pose == 0) sz * .05f else 0f; val chest = waist - Offset(0f, sz * .2f) + Offset(0f, lean)
        drawRoundRect(Brush.linearGradient(listOf(kit.lit(.2f), kit, kit.lit(-.18f)), chest - Offset(sz * .14f, sz * .14f), chest + Offset(sz * .14f, sz * .14f)), chest - Offset(sz * .14f, sz * .14f), Size(sz * .28f, sz * .27f), CornerRadius(sz * .07f), alpha = alpha)
        drawLine(Color.White.copy(alpha = .7f * alpha), chest + Offset(-sz * .14f, sz * .02f), chest + Offset(sz * .14f, sz * .02f), sz * .03f)
        // Arms: forward and low when ready to catch, up when cheering, reaching when diving.
        for (m in intArrayOf(-1, 1)) { val sh = chest + Offset(m * sz * .13f, -sz * .09f); val hand = when (pose) { 4 -> sh + Offset(m * sz * .1f, -sz * .26f); 6, 0 -> sh + Offset(m * sz * .12f, sz * .14f); 7 -> sh + Offset(m * sz * .06f, -sz * .22f); 1 -> sh + Offset(m * sz * .04f + (if (side) -stride * m * sz * .1f else 0f), sz * .18f); 3 -> sh + Offset(m * sz * .05f, sz * .2f); else -> sh + Offset(m * sz * .05f, sz * .2f) }
            stick(sh, hand, sz * .075f, skin); drawCircle(skin, sz * .045f, hand) }
        if (back) for (m in intArrayOf(-1, 1)) drawLine(Color.White.copy(alpha = .8f * alpha), chest + Offset(m * sz * .07f, -sz * .13f), chest + Offset(m * sz * .07f, sz * .0f), sz * .03f, StrokeCap.Round)
        if (pose == 3) for (m in intArrayOf(-1, 1)) { val knee = b + Offset(m * sz * .085f, -sz * .19f); val foot = b + Offset(m * sz * .1f, -sz * .01f); stick(knee, foot, sz * .09f, skin.lit(-.05f)); ball(knee, sz * .055f, skin); drawOval(skin.lit(-.15f), foot - Offset(sz * .045f, sz * .03f), Size(sz * .1f, sz * .05f)); drawCircle(skin, sz * .045f, knee + Offset(-m * sz * .02f, -sz * .03f)) }
        val head = chest - Offset(0f, sz * .27f); drawRect(skin.lit(-.1f), head + Offset(-sz * .035f, sz * .08f), Size(sz * .07f, sz * .08f)); ball(head, sz * .15f, skin)
        if (back) { drawArc(hair, 160f, 220f, false, head - Offset(sz * .155f, sz * .16f), Size(sz * .31f, sz * .3f)); drawCircle(hair, sz * .13f, head - Offset(0f, sz * .03f)) }
        else { drawArc(hair, 180f, 180f, true, head - Offset(sz * .155f, sz * .17f), Size(sz * .31f, sz * .2f)); val look = if (side) sz * .045f else 0f
            for (m in intArrayOf(-1, 1)) { if (side && m < 0) continue; drawCircle(Color(0xFF1E1E2A), sz * .025f, head + Offset(m * sz * .05f + look, sz * .015f)) }
            if (pose == 4 || pose == 1) drawArc(Color(0xFF6A2A1A), 0f, 180f, true, head + Offset(-sz * .04f + look, sz * .055f), Size(sz * .08f, sz * .05f)) }
        drawRect(Color.White.copy(alpha = .9f * alpha), head - Offset(sz * .15f, sz * .1f), Size(sz * .3f, sz * .035f))
    }
    if (touched) { val c = f - Offset(0f, sz * 1.3f); drawCircle(Color(0xFFFFE27A), sz * .09f, c); drawCircle(Color(0xFF8A4A1A), sz * .09f, c, style = Stroke(sz * .02f)); drawLine(Color(0xFF8A4A1A), c + Offset(-sz * .04f, 0f), c + Offset(sz * .04f, 0f), sz * .025f) }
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
