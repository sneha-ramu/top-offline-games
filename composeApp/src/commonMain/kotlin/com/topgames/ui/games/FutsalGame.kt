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
import androidx.compose.ui.graphics.drawscope.clipPath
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
internal fun FutsalGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val mode = boardMode(game.id, state)
    key(mode) { FutsalScreen(game, state, store, mode) }
}

/** A gently tilted view of the pitch that follows the ball up and down. Things nearer the bottom are a little bigger. [whole] shows all the pitch, flat, for two players. */
internal class FutsalView(val size: Size, val camY: Float, val whole: Boolean = false) {
    val u = if (whole) minOf(size.width / 1.08f, size.height / (Futsal.L * .9f + .16f)) else minOf(size.width / 1.03f, size.height / 1.18f); private val cy = size.height * if (whole) .5f else .52f
    fun k(y: Float) = if (whole) 1f else 1f + (y - camY) * .16f
    fun at(x: Float, y: Float, z: Float = 0f) = Offset(size.width / 2 + (x - .5f) * u * k(y), cy + (y - camY) * u * .9f - z * u * k(y))
    fun pitch(p: Offset): Pair<Float, Float> { val y = camY + (p.y - cy) / (u * .9f); return (.5f + (p.x - size.width / 2) / (u * k(y))) to y }
    companion object { fun cam(size: Size, ball: Float): Float { val u = minOf(size.width / 1.03f, size.height / 1.18f); val half = size.height / (u * .9f) / 2f; return if (half * 2 >= Futsal.L + .2f) Futsal.L / 2 else ball.coerceIn(half - .1f, Futsal.L - half + .1f) } }
}

private val FutsalKits = listOf(Color(0xFFE8423A), Color(0xFF2E9E5A), Color(0xFFF2A93B), Color(0xFF8A4AC8), Color(0xFF2A2A3A), Color(0xFFE85A9A), Color(0xFF3AB8C8), Color(0xFFB8603A))
private val FutsalOurs = Color(0xFF2F6FE0)

@Composable
private fun FutsalScreen(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val endless = mode == BoardMode.ENDLESS; val two = mode == BoardMode.FRIENDS; val slot = mode.slot(game.id)
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<FutsalState>(store, slot, session) { (if (two) it.two else !it.two && it.endless == endless && (endless || it.level == level)) && !it.over }
    var s by remember(session) { mutableStateOf(saved?.let { Futsal.copy(it) } ?: if (two) Futsal.duel(Random.nextInt(1, 1_000_000)) else Futsal.new(level, Random.nextInt(1, 1_000_000), endless)) }
    var calm by remember(session) { mutableStateOf(Futsal.copy(s)) }; var finished by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    AutoSaveGame(store, slot, session, inProgress = !finished) { calm }
    // For two: the result card, then a new match on "Play again".
    var result by remember(session) { mutableStateOf(false) }
    fun who(team: Int) = if (two) duel2pName(team) else if (team == 0) "You" else Futsal.teamName(calm)
    val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val words = remember(session) { Duel2pSay() }; val clock = rememberWorldClock(session); val book = rememberSpriteBook(session); val night = Look.dark; val ink = rememberTextMeasurer()
    val feel = remember(session) { FutsalFeel() }; var room by remember { mutableStateOf(Size(1f, 1f)) }
    fun rarely(what: String, gap: Float, act: () -> Unit) { if (clock.time - (feel.last[what] ?: -9f) >= gap) { feel.last[what] = clock.time; act() } }
    fun say(text: String) { cheer = text; feel.cheerAt = clock.time }
    fun tell(e: FutsalEvent) { val v = FutsalView(room, feel.cam, two); val at = v.at(e.x, e.y); when (e.kind) {
        "pass" -> store.playClip("ball_kick.wav", 3, .35f); "shot" -> { store.playClip("ball_kick.wav", -2, .6f); feel.shotAt = clock.time }
        "board" -> rarely("board", .15f) { store.playClip("air_hockey_puck_wall.wav", -4, .35f) }; "post" -> { store.playClip("goal_post.wav", gain = .6f); store.playClip("crowd_ooh.wav", gain = .4f) }
        "save" -> { feel.diveAt = clock.time; feel.diveWho = if (e.n == 0) 0 else 5; store.playClip("glove_catch.wav", gain = .55f); if (e.n == 0 || two) words.say("Save!", at, Color.White) else store.playClip("crowd_ooh.wav", gain = .35f) }
        "parry" -> { feel.diveAt = clock.time; feel.diveWho = if (e.n == 0) 0 else 5; store.playClip("glove_catch.wav", 2, .5f); sparks.burst(at, Color.White, v.u * .05f, 6) }
        "steal" -> { if (e.n == 0 || two) { store.playClip("kabaddi_tag.wav", gain = .35f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } }
        "slide" -> store.playClip("kabaddi_tackle.wav", 2, .3f); "trap" -> rarely("trap", .2f) { store.playClip("ball_kick.wav", 6, .18f) }
        "switch" -> store.playTap()
        "foul" -> { store.playClip("ref_whistle.wav", gain = .5f); say(if (two) "Foul! Free kick to ${duel2pName(1 - e.n)}" else if (e.n == 0) "Foul! Free kick to them" else "Foul! Free kick to you") }
        "golden" -> { store.playClip("ref_whistle.wav", gain = .5f); say("Golden goal! Next goal wins") }
        "goal" -> { store.playClip("net_swish.wav", gain = .7f); feel.netAt = clock.time; feel.netEnd = if (e.y < 1f) 0 else 1
            if (two) { store.playClip("crowd_cheer.wav", gain = .6f); say("GOAL! ${duel2pName(e.n)}"); haptic.performHapticFeedback(HapticFeedbackType.LongPress); for (k in 0..2) sparks.burst(at, listOf(Color(0xFFFFE27A), Color.White, if (e.n == 0) FutsalOurs else FutsalKits[0])[k], v.u * .15f, 12) }
            else if (e.n == 0) { store.playClip("crowd_cheer.wav", gain = .6f); say("GOAL!"); haptic.performHapticFeedback(HapticFeedbackType.LongPress); for (k in 0..2) sparks.burst(at, listOf(Color(0xFFFFE27A), Color.White, FutsalOurs)[k], v.u * .15f, 12) } else { store.playClip("crowd_ooh.wav", gain = .45f); say("They score") } }
        "end" -> { store.playClip("ref_whistle.wav", -2, .6f); store.playClip("ref_whistle.wav", -2, .5f) } } }

    WorldLoop(clock, running = !finished) { dt ->
        if (feel.idle < 9f) feel.idle += dt; Futsal.step(s, dt); for (e in s.events.toList()) tell(e); s.events.clear()
        feel.cam += ((if (two) Futsal.L / 2 else FutsalView.cam(room, s.by)) - feel.cam) * minOf(1f, dt * 3f); feel.ball = s.by
        if (cheer != null && clock.time - feel.cheerAt > 1.6f && !finished) cheer = null
        rarely("photo", .25f) { calm = Futsal.copy(s) }
        if (!finished && s.over) { calm = Futsal.copy(s)
            if (two) { finished = true; result = true; val w = Futsal.duelWinner(s); say(if (w < 0) "A draw" else "${duel2pName(w)} wins!"); store.playEffect(FoleyEffect.SUGAR_WIN); store.playClip("crowd_cheer.wav", gain = .7f) }
            else if (Futsal.won(s) && endless) { say("You win! Next match"); store.playClip("crowd_cheer.wav", gain = .6f); store.updateVaultBestScore(game, s.wins + 1); val next = Futsal.nextMatch(s); s = next; calm = Futsal.copy(next) }
            else { finished = true; if (Futsal.won(s)) { say("You win ${s.us} to ${s.them}!"); store.playEffect(FoleyEffect.SUGAR_WIN); store.playClip("crowd_cheer.wav", gain = .7f) } else say(if (s.us == s.them) "A draw" else "They win this time") } }
    }
    LaunchedEffect(finished) { if (!finished || two) return@LaunchedEffect; delay(1400)
        if (Futsal.won(s)) store.recordVaultWin(game, 100 + (s.us - s.them) * 40 + s.us * 10, "You win ${s.us} to ${s.them}!", Futsal.stars(s))
        else { if (endless) store.updateVaultBestScore(game, s.wins); store.recordVaultLoss(game, if (endless) "${s.wins} wins in a row" else "${s.us} to ${s.them}", "Pass before they close you down, and shoot from near the goal.") } }

    val left = if (calm.golden) "Golden goal" else { val t = (calm.length - calm.time).coerceAtLeast(0f).toInt(); "${t / 60}:${(t % 60).toString().padStart(2, '0')}" }
    WorldTable(side = 290.dp,
        top = { m, _ -> DuoCard(m, if (two) "First to ${calm.target} · $left" else if (endless) "Match ${calm.wins + 1} · $left" else left, Side(who(0), "${calm.us}", Futsal.ours(calm), FutsalOurs), Side(who(1), "${calm.them}", calm.owner >= 5, if (two) FutsalKits[0] else FutsalKits[(if (endless) calm.wins else level - 1) % FutsalKits.size])) },
        tools = { m, wide -> val people: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) FriendsTool(it, store, game.id, mode) }
            if (two) ToolGrid(m, wide, { ToolTile(it, Icons.Rounded.Pause, "Pause", ready = !finished) { store.playTap(); clock.paused = true } }, people)
            else ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.SwapHoriz, "Switch", ready = !finished && !Futsal.ours(calm)) { val near = (1..4).filter { k -> k != s.active }.minBy { k -> val p = s.men[k]; (p.x - s.bx) * (p.x - s.bx) + (p.y - s.by) * (p.y - s.by) }; s.active = near; store.playTap() } },
            { ToolTile(it, Icons.Rounded.Pause, "Pause", ready = !finished) { store.playTap(); clock.paused = true } },
            { EndlessTool(it, store, game.id, endless, !state.dailyModeActive && !finished) }, people) }
    ) { _ ->
        Canvas(Modifier.fillMaxSize().semantics { contentDescription = if (two) "The pitch. ${duel2pName(0)} ${calm.us}, ${duel2pName(1)} ${calm.them}. Each player uses their own half of the screen: drag to run, tap a teammate to pass, swipe to shoot." else "The pitch. You ${calm.us}, ${Futsal.teamName(calm)} ${calm.them}. Drag to run, tap a teammate to pass, swipe to shoot." }
            .pointerInput(session, two) { if (two) try { futsalDuoTouch(s = { s }, feel, { room }) } finally { feel.sticks.clear() } else awaitEachGesture { val d = awaitFirstDown(); d.consume(); val t0 = d.uptimeMillis
                var last: Offset
                var ms: Long
                var moved = false
                feel.idle = 0f
                val reach = 60.dp.toPx()
                try {
                    while (true) {
                        val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: return@awaitEachGesture
                        c.consume()
                        last = c.position
                        ms = c.uptimeMillis - t0
                        if (!c.pressed) break
                        val delta = last - d.position
                        if (delta.getDistance() > 12.dp.toPx() && ms > 160) {
                            moved = true
                            Futsal.steer(s, delta.x / reach, delta.y / reach)
                            feel.stick = d.position
                            feel.knob = d.position + delta * minOf(1f, reach / delta.getDistance())
                        }
                    }
                } finally {
                    feel.stick = null
                    if (moved) s.men[s.active].run = .12f
                }
                val dv = last - d.position; val v = FutsalView(room, feel.cam)
                if (!moved && dv.getDistance() < 16.dp.toPx()) { val (x, y) = v.pitch(last); Futsal.tap(s, x, y) }
                else if (ms < 320 && dv.getDistance() > 40.dp.toPx()) { Futsal.swipe(s, dv.x, dv.y, (dv.getDistance() / ms.coerceAtLeast(40) / 4f.dp.toPx()).coerceIn(0f, 1f)) }
                s.men[s.active].run = .12f } }
        ) { clock.frame; room = size; drawFutsal(FutsalView(size, feel.cam, two), s, feel, book, clock.time, night, level, ink) }
        SparkLayer(sparks, Modifier.fillMaxSize()); Duel2pSayLayer(words, Modifier.fillMaxSize()); Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
        if (calm.time < 4f && !finished && calm.us + calm.them == 0) WorldHint(if (two) "Each player uses their own half of the screen" else "Drag to run · tap a teammate to pass · swipe to shoot", Modifier.align(Alignment.BottomCenter).padding(12.dp))
        if (two) { val w = Futsal.duelWinner(calm)
            Duel2pCover(result, maxOf(w, 0), if (w < 0) "A draw" else "${duel2pName(w)} wins!", "${duel2pName(0)} ${calm.us}, ${duel2pName(1)} ${calm.them}. Matches won: ${calm.wins + if (w == 0) 1 else 0} to ${calm.points + if (w == 1) 1 else 0}.", "Play again") {
                val n = Futsal.duel(Random.nextInt(1, 1_000_000), calm.copy(wins = calm.wins + if (w == 0) 1 else 0, points = calm.points + if (w == 1) 1 else 0)); s = n; calm = Futsal.copy(n); finished = false; result = false; cheer = null; store.playTap() } }
        WorldPauseCard(clock)
    }
}

/** Milliseconds for gesture timing. */


internal class FutsalFeel { val sticks = HashMap<Long, Pair<Offset, Offset>>(); val last = HashMap<String, Float>(); var cam = Futsal.L / 2; var ball = Futsal.L / 2; var cheerAt = -9f; var shotAt = -9f; var netAt = -9f; var netEnd = 0; var idle = 9f; var diveAt = -9f; var diveWho = -1; var stick: Offset? = null; var knob = Offset.Zero }

// ==================== DRAWING ====================

private fun DrawScope.drawFutsal(v: FutsalView, s: FutsalState, feel: FutsalFeel, book: SpriteBook, t: Float, night: Boolean, level: Int, ink: TextMeasurer) {
    val u = v.u; val kit = FutsalKits[(if (s.endless) s.wins else level - 1) % FutsalKits.size]
    // Outside the boards: a dark cage of netting with floodlights.
    drawRect(Brush.verticalGradient(listOf(Color(0xFF2F5A3A), Color(0xFF3F7A4A)))); var gx = 0f; while (gx < size.width) { drawLine(Color.White.copy(alpha = .06f), Offset(gx, 0f), Offset(gx + size.height * .3f, size.height), 1.5f); drawLine(Color.White.copy(alpha = .06f), Offset(gx, 0f), Offset(gx - size.height * .3f, size.height), 1.5f); gx += u * .05f }
    // Grass in mown bands, then the boards round it.
    val c0 = v.at(0f, 0f); val c1 = v.at(1f, 0f); val c2 = v.at(1f, Futsal.L); val c3 = v.at(0f, Futsal.L)
    val band = Futsal.L / 10f; for (b in 0 until 10) { val y0 = b * band; val p = Path().apply { val a = v.at(0f, y0); val bb = v.at(1f, y0); val cc = v.at(1f, y0 + band); val dd = v.at(0f, y0 + band); moveTo(a.x, a.y); lineTo(bb.x, bb.y); lineTo(cc.x, cc.y); lineTo(dd.x, dd.y); close() }; drawPath(p, if (b % 2 == 0) Color(0xFF5DB85A) else Color(0xFF52AC50)) }
    val edge = Path().apply { moveTo(c0.x, c0.y); lineTo(c1.x, c1.y); lineTo(c2.x, c2.y); lineTo(c3.x, c3.y); close() }
    val lw = u * .008f; fun line(a: Offset, b: Offset) = drawLine(Color.White.copy(alpha = .85f), a, b, lw * v.k((v.pitch(a).second + v.pitch(b).second) / 2), StrokeCap.Round)
    drawPath(edge, Color.White.copy(alpha = .85f), style = Stroke(lw)); line(v.at(0f, Futsal.L / 2), v.at(1f, Futsal.L / 2))
    fun ring(cx: Float, cy: Float, r: Float, from: Float = 0f, sweep: Float = 360f) { val p = Path(); val n = 40; for (i in 0..n) { val a = (from + sweep * i / n) * (FutsalMath.PI / 180f); val q = v.at(cx + cos(a) * r, cy + sin(a) * r); if (i == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }; drawPath(p, Color.White.copy(alpha = .85f), style = Stroke(lw)) }
    ring(.5f, Futsal.L / 2, .13f); drawCircle(Color.White, lw * 1.6f, v.at(.5f, Futsal.L / 2)); ring(.5f, 0f, .22f, 0f, 180f); ring(.5f, Futsal.L, .22f, 180f, 180f); drawCircle(Color.White, lw * 1.4f, v.at(.5f, .3f)); drawCircle(Color.White, lw * 1.4f, v.at(.5f, Futsal.L - .3f))
    // Boards: a low wall with coloured panels.
    val wall = u * .035f; for (side in 0..1) { val x = if (side == 0) 0f else 1f; val a = v.at(x, 0f); val b = v.at(x, Futsal.L); val off = if (side == 0) -wall else 0f; val p = Path().apply { moveTo(a.x + off, a.y - wall); lineTo(a.x + off + wall, a.y - wall); lineTo(b.x + off + wall * v.k(Futsal.L), b.y); lineTo(b.x + off, b.y); close() }; drawPath(p, Color(0xFFF4F0E8)); drawPath(p, Color(0xFF2A2A4A).copy(alpha = .15f), style = Stroke(1.5f)) }
    for (end in 0..1) { val y = if (end == 0) 0f else Futsal.L; val a = v.at(0f, y); val b = v.at(1f, y); drawRect(Color(0xFFF4F0E8), Offset(a.x - wall, a.y - wall * 1.2f), Size(b.x - a.x + wall * 2, wall * 1.2f)); for (k in 0..5) drawRect(listOf(Color(0xFFFFD45E), Color(0xFF8FDCF7), Color(0xFFFF8FB3))[k % 3], Offset(a.x + (b.x - a.x) * (k / 6f) + u * .01f, a.y - wall), Size((b.x - a.x) / 6f - u * .02f, wall * .7f), alpha = .8f) }
    // Far goal behind the players, near goal in front.
    drawFutsalGoal(v, 0, t - feel.netAt < 1f && feel.netEnd == 0, t - feel.netAt)
    // Players and ball, back to front.
    class One(val y: Float, val draw: () -> Unit); val all = ArrayList<One>(14)
    for ((i, m) in s.men.withIndex()) { val f = v.at(m.x, m.y); val sz = u * .135f * v.k(m.y); val sp = sqrt(m.vx * m.vx + m.vy * m.vy)
        all += One(f.y) { if (i == s.active || s.two && i == s.active2) { drawOval(Color(0xFFFFE27A), f - Offset(sz * .42f, sz * .14f), Size(sz * .84f, sz * .28f), style = Stroke(sz * .06f)); poly(Color(0xFFFFE27A), f - Offset(sz * .1f, sz * 1.25f), f - Offset(-sz * .1f, sz * 1.25f), f - Offset(0f, sz * 1.1f)) }
            val diving = i == feel.diveWho && t - feel.diveAt < .6f; drawFutsalPlayer(f, sz, if (m.team == 0) FutsalOurs else kit, m.role == 0, if (diving) (if (m.x < .5f) -1f else 1f) else m.fx, m.fy, if (sp > .04f) t * 9f + i else 0f, m.down > 0f || diving, i % 5 + 1, (s.over && ((m.team == 0) == (s.us > s.them))) || (t - feel.netAt < 2f && ((m.team == 0) == (feel.netEnd == 0)))) } }
    val ball = v.at(s.bx, s.by); val br = u * .016f * v.k(s.by); all += One(ball.y) { shade(ball, br * (1.2f - minOf(s.bz * 4f, .5f)), br * .45f, .35f); drawFutsalBall(v.at(s.bx, s.by, s.bz), br, s.spin) }
    all.sortBy { it.y }; for (o in all) o.draw()
    drawFutsalGoal(v, 1, t - feel.netAt < 1f && feel.netEnd == 1, t - feel.netAt)
    // Where a shot is heading for a moment.
    if (night) { nightVeil(); for (k in 0..3) { val p = Offset(if (k % 2 == 0) size.width * .02f else size.width * .98f, if (k < 2) size.height * .05f else size.height * .95f); lampGlow(p, size.width * .7f, .28f, Color(0xFFFFF0C8)) }; lampGlow(ball, u * .06f, .4f, Color.White) }
    feel.stick?.let { c -> drawCircle(Color.White, 60f * density, c, alpha = .16f); drawCircle(Color.White, 60f * density, c, alpha = .45f, style = Stroke(2f * density)); drawCircle(Color.White, 24f * density, feel.knob, alpha = .7f) }
    for ((c, knob) in feel.sticks.values) { drawCircle(Color.White, 60f * density, c, alpha = .16f); drawCircle(Color.White, 60f * density, c, alpha = .45f, style = Stroke(2f * density)); drawCircle(Color.White, 24f * density, knob, alpha = .7f) }
}

/** Two players on one screen: each finger belongs to the half of the screen it first touched; the top half plays for Player 2. */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.futsalDuoTouch(s: () -> FutsalState, feel: FutsalFeel, room: () -> Size) {
    class Finger(val team: Int, val from: Offset, val t0: Long) { var last = from; var moved = false }
    val fingers = HashMap<Long, Finger>()
    awaitPointerEventScope { while (true) { val e = awaitPointerEvent()
        for (c in e.changes) { val id = c.id.value
            if (c.pressed && !c.previousPressed) { fingers[id] = Finger(if (c.position.y < size.height / 2f) 1 else 0, c.position, c.uptimeMillis); feel.idle = 0f; c.consume(); continue }
            val f = fingers[id] ?: continue; c.consume()
            f.last = c.position
            if (c.pressed) { val dv = c.position - f.from
                if (dv.getDistance() > 12.dp.toPx() && c.uptimeMillis - f.t0 > 160) { f.moved = true; val k = 1f / 60.dp.toPx(); Futsal.steer(s(), dv.x * k, dv.y * k, f.team); feel.sticks[id] = f.from to (f.from + dv * minOf(1f, 60.dp.toPx() / dv.getDistance())) } }
            else { fingers.remove(id); feel.sticks.remove(id); val st = s(); val dv = f.last - f.from; val ms = c.uptimeMillis - f.t0; val v = FutsalView(room(), feel.cam, true)
                if (!f.moved && dv.getDistance() < 16.dp.toPx()) { val (x, y) = v.pitch(f.last); Futsal.tap(st, x, y, f.team) }
                else if (ms < 320 && dv.getDistance() > 40.dp.toPx()) Futsal.swipe(st, dv.x, dv.y, (dv.getDistance() / ms.coerceAtLeast(40) / 4f.dp.toPx()).coerceIn(0f, 1f), f.team)
                st.men[Futsal.activeOf(st, f.team)].run = .12f }
        } } }
}
private object FutsalMath { const val PI = 3.1415927f }

/** A goal with posts, bar and net; [end] 0 is the far goal at the top. */
private fun DrawScope.drawFutsalGoal(v: FutsalView, end: Int, shake: Boolean, since: Float) {
    val y = if (end == 0) 0f else Futsal.L; val back = if (end == 0) -.07f else .07f; val l = .5f - Futsal.GOAL / 2; val r = .5f + Futsal.GOAL / 2; val h = Futsal.BAR
    val pl = v.at(l, y); val pr = v.at(r, y); val tl = v.at(l, y, h); val tr = v.at(r, y, h); val bl = v.at(l, y + back); val brr = v.at(r, y + back); val btl = v.at(l, y + back, h * .8f); val btr = v.at(r, y + back, h * .8f)
    val wob = if (shake) sin(since * 30f) * (1f - since) * v.u * .01f else 0f
    val net = Path().apply { moveTo(tl.x, tl.y); lineTo(tr.x, tr.y); lineTo(btr.x, btr.y + wob); lineTo(btl.x, btl.y + wob); close() }; drawPath(net, Color.White.copy(alpha = .18f))
    val back2 = Path().apply { moveTo(btl.x, btl.y + wob); lineTo(btr.x, btr.y + wob); lineTo(brr.x, brr.y); lineTo(bl.x, bl.y); close() }; drawPath(back2, Color.White.copy(alpha = .22f))
    for (k in 0..10) { val q = k / 10f; drawLine(Color.White.copy(alpha = .45f), Offset(btl.x + (btr.x - btl.x) * q, btl.y + wob), Offset(bl.x + (brr.x - bl.x) * q, bl.y), 1.2f); drawLine(Color.White.copy(alpha = .45f), Offset(tl.x + (tr.x - tl.x) * q, tl.y), Offset(btl.x + (btr.x - btl.x) * q, btl.y + wob), 1.2f) }
    for (k in 0..4) { val q = k / 4f; drawLine(Color.White.copy(alpha = .45f), Offset(btl.x + (bl.x - btl.x) * q, btl.y + (bl.y - btl.y) * q + wob * (1 - q)), Offset(btr.x + (brr.x - btr.x) * q, btr.y + (brr.y - btr.y) * q + wob * (1 - q)), 1.2f) }
    val pw = v.u * .012f * v.k(y); drawLine(Color(0xFF2A2A4A).copy(alpha = .3f), pl + Offset(pw, 0f), tl + Offset(pw, pw), pw); drawLine(Color.White, pl, tl, pw, StrokeCap.Round); drawLine(Color.White, pr, tr, pw, StrokeCap.Round); drawLine(Color.White, tl, tr, pw, StrokeCap.Round)
}

/** A football with patches turned by [spin]. */
internal fun DrawScope.drawFutsalBall(c: Offset, r: Float, spin: Float) {
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, Color(0xFFD4D6E0)), c - Offset(r * .35f, r * .35f), r * 1.4f), r, c)
    val ink = Color(0xFF262838); val a0 = spin * .35f
    // A black pentagon in the middle, seams out to five half-seen patches at the edge.
    fun pent(at: Offset, rr: Float, turn: Float, squash: Float) { val p = Path(); for (k in 0..4) { val a = turn + k * 1.2566f - 1.5708f; val q = at + Offset(cos(a) * rr * squash, sin(a) * rr); if (k == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }; p.close(); drawPath(p, ink) }
    val mid = c + Offset(sin(a0) * r * .12f, 0f); clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, r)) }) { pent(mid, r * .3f, a0, 1f)
    for (k in 0..4) { val a = a0 + k * 1.2566f - 1.5708f; val v = mid + Offset(cos(a) * r * .3f, sin(a) * r * .3f); val e = c + Offset(cos(a) * r * .74f, sin(a) * r * .74f); drawLine(ink.copy(alpha = .55f), v, e, r * .06f)
        pent(c + Offset(cos(a) * r * .9f, sin(a) * r * .9f), r * .24f, a + .6f, .7f) } }
    drawCircle(ink, r, c, style = Stroke(r * .07f), alpha = .55f); drawCircle(Color.White, r * .16f, c - Offset(r * .4f, r * .42f), alpha = .55f)
}

/** A five-a-side player seen from a little above, feet at [f]; [sz] is the height. [fx], [fy] the way they face; [run] counts strides. */
internal fun DrawScope.drawFutsalPlayer(f: Offset, sz: Float, kit: Color, keeper: Boolean, fx: Float, fy: Float, run: Float, down: Boolean, number: Int, cheer: Boolean, shadow: Boolean = true) {
    val shirt = if (keeper) Color(0xFFF2D23B) else kit; val shorts = if (keeper) Color(0xFF2A2A3A) else Color.White; val skin = listOf(Color(0xFFF2C8A0), Color(0xFFC88A5A), Color(0xFF8A5A3A))[number % 3]; val hair = listOf(Color(0xFF3A2A1A), Color(0xFF1A1A1A), Color(0xFFB8803A), Color(0xFF6A3A1A))[number % 4]
    if (down) { shade(f + Offset(if (fx < 0) -sz * .25f else sz * .25f, 0f), sz * .45f, sz * .1f, .3f); withTransform({ rotate(if (fx < 0) -70f else 70f, f) }) { drawFutsalPlayer(f, sz, kit, keeper, 0f, 1f, 0f, false, number, false, shadow = false) }; return }
    if (shadow) shade(f, sz * .26f, sz * .08f, .3f)
    val back = fy < -.3f; val side = abs(fx) > .55f; val left = fx < 0f; val stride = sin(run); val hop = if (cheer) abs(sin(run + 1f)) * sz * .12f else abs(stride) * sz * .03f; val b = f - Offset(0f, hop)
    withTransform({ if (side && left) scale(-1f, 1f, f) }) {
        // Legs and boots.
        for (m in intArrayOf(-1, 1)) { val k = if (side) stride * m else 0f; val hip = b + Offset(m * sz * .07f * (if (side) .4f else 1f), -sz * .36f); val foot = b + Offset(m * sz * .07f * (if (side) .4f else 1f) + k * sz * .14f, -maxOf(0f, -stride * m) * sz * .06f * (if (side) 1f else 1.5f))
            stick(hip, foot - Offset(0f, sz * .04f), sz * .09f, skin); drawLine(Color.White, foot - Offset(0f, sz * .16f), foot - Offset(0f, sz * .05f), sz * .095f, StrokeCap.Round); drawOval(Color(0xFF1E1E2A), foot - Offset(sz * .05f - (if (side) sz * .02f else 0f), sz * .05f), Size(sz * .12f, sz * .07f)) }
        drawRoundRect(shorts, b + Offset(-sz * .13f, -sz * .46f), Size(sz * .26f, sz * .14f), CornerRadius(sz * .04f))
        // Shirt with a number on the back.
        val chest = b - Offset(0f, sz * .6f); drawRoundRect(Brush.linearGradient(listOf(shirt.lit(.2f), shirt, shirt.lit(-.2f)), chest - Offset(sz * .15f, sz * .14f), chest + Offset(sz * .15f, sz * .16f)), chest - Offset(sz * .15f, sz * .14f), Size(sz * .3f, sz * .3f), CornerRadius(sz * .08f))
        for (m in intArrayOf(-1, 1)) { val sh = chest + Offset(m * sz * .14f, -sz * .08f); val swing = if (cheer) -sz * .22f else if (side) -stride * m * sz * .06f else 0f; val hand = sh + Offset(m * sz * .05f + (if (side) stride * m * sz * .08f else 0f), sz * .2f + swing); stick(sh, hand, sz * .075f, shirt.lit(-.08f)); drawCircle(if (keeper) Color(0xFF3A8A3A) else skin, sz * .045f, hand) }
        if (back) { drawLine(Color.White, chest + Offset(-sz * .03f, -sz * .05f), chest + Offset(-sz * .03f, sz * .08f), sz * .025f); if (number > 1) drawLine(Color.White, chest + Offset(sz * .03f, -sz * .05f), chest + Offset(sz * .03f, sz * .08f), sz * .025f) }
        else drawRect(Color.White.copy(alpha = .8f), chest + Offset(sz * .02f, -sz * .08f), Size(sz * .05f, sz * .05f))
        // Head.
        val head = chest - Offset(0f, sz * .27f); drawRect(skin.lit(-.1f), head + Offset(-sz * .035f, sz * .08f), Size(sz * .07f, sz * .08f)); ball(head, sz * .15f, skin)
        if (back) { for (m in intArrayOf(-1, 1)) drawCircle(skin.lit(-.08f), sz * .035f, head + Offset(m * sz * .145f, sz * .02f)); drawArc(hair, 160f, 220f, false, head - Offset(sz * .155f, sz * .16f), Size(sz * .31f, sz * .3f)); drawCircle(hair, sz * .13f, head - Offset(0f, sz * .03f)) } else { drawArc(hair, 180f, 180f, true, head - Offset(sz * .155f, sz * .165f), Size(sz * .31f, sz * .22f)); val look = if (side) sz * .04f else 0f; for (m in intArrayOf(-1, 1)) { if (side && m < 0) continue; drawCircle(Color(0xFF1E1E2A), sz * .025f, head + Offset(m * sz * .05f + look, sz * .015f)) } }
    }
}

// ==================== COVER AND GUIDE ====================

internal fun DrawScope.drawFutsalCover(@Suppress("UNUSED_PARAMETER") ink: TextMeasurer) {
    val z = minOf(size.width, size.height) * .86f; val c = Offset(size.width / 2, size.height / 2)
    drawRoundRect(Color(0xFF52AC50), c - Offset(z * .46f, z * .46f), Size(z * .92f, z * .92f), CornerRadius(z * .14f)); for (k in 0..3) drawRect(Color(0xFF5DB85A), c - Offset(z * .46f, z * .46f - k * z * .23f), Size(z * .92f, z * .115f))
    drawCircle(Color.White, z * .18f, c + Offset(0f, z * .1f), style = Stroke(z * .012f)); drawLine(Color.White, c + Offset(-z * .46f, z * .1f), c + Offset(z * .46f, z * .1f), z * .012f)
    val gl = c + Offset(-z * .2f, -z * .4f); drawRect(Color.White.copy(alpha = .3f), gl, Size(z * .4f, z * .14f)); drawLine(Color.White, gl, gl + Offset(0f, z * .14f), z * .02f); drawLine(Color.White, gl + Offset(z * .4f, 0f), gl + Offset(z * .4f, z * .14f), z * .02f); drawLine(Color.White, gl, gl + Offset(z * .4f, 0f), z * .02f)
    drawFutsalPlayer(c + Offset(-z * .12f, z * .38f), z * .5f, FutsalOurs, false, .8f, -.2f, 1.2f, false, 9, false); drawFutsalPlayer(c + Offset(z * .2f, z * .2f), z * .42f, FutsalKits[0], false, -.8f, .3f, 2.4f, false, 4, false)
    drawFutsalBall(c + Offset(z * .08f, -z * .05f), z * .06f, 1f); for (k in 0..2) drawLine(Color.White.copy(alpha = .6f), c + Offset(z * (.0f - k * .03f), z * (.05f + k * .05f)), c + Offset(z * (-.06f - k * .03f), z * (.12f + k * .05f)), z * .01f, StrokeCap.Round)
}

private fun DrawScope.kickPage(): Pair<Float, Offset> { val u = minOf(size.width / 3.6f, size.height / 3.4f); val c = Offset(size.width / 2, size.height / 2)
    drawRoundRect(Color(0xFF52AC50), c - Offset(u * 1.7f, u * 1.6f), Size(u * 3.4f, u * 3.2f), CornerRadius(u * .3f)); for (k in 0..3) drawRect(Color(0xFF5DB85A), c - Offset(u * 1.7f, u * 1.6f - k * u * .8f), Size(u * 3.4f, u * .4f))
    // A small goal at the top: net, two posts and the bar, standing on the goal line.
    val gl = -u * 1.05f; drawRect(Color.White.copy(alpha = .22f), c + Offset(-u * .6f, gl - u * .4f), Size(u * 1.2f, u * .4f))
    for (k in 1..7) drawLine(Color.White.copy(alpha = .35f), c + Offset(-u * .6f + k * u * .15f, gl - u * .4f), c + Offset(-u * .6f + k * u * .15f, gl), u * .008f)
    for (k in 1..2) drawLine(Color.White.copy(alpha = .35f), c + Offset(-u * .6f, gl - k * u * .13f), c + Offset(u * .6f, gl - k * u * .13f), u * .008f)
    drawLine(Color.White, c + Offset(-u * 1.7f, gl), c + Offset(u * 1.7f, gl), u * .03f)
    for (m in intArrayOf(-1, 1)) drawLine(Color.White, c + Offset(m * u * .6f, gl), c + Offset(m * u * .6f, gl - u * .4f), u * .05f, StrokeCap.Round)
    drawLine(Color.White, c + Offset(-u * .6f, gl - u * .4f), c + Offset(u * .6f, gl - u * .4f), u * .05f, StrokeCap.Round); return u to c }
internal val FutsalGuide = pausing(listOf(
    GuidePage("Drag to run", "Hold and slide anywhere. The player with the yellow ring runs that way.", 4f) { t, _ -> val (u, c) = kickPage(); val dir = Offset(cos(t * 1.4f), sin(t * 1.4f) * .6f); val p = c + Offset(0f, u * .6f) + dir * (u * .5f)
        drawFutsalPlayer(p, u * .9f, FutsalOurs, false, dir.x, dir.y, t * 9f, false, 7, false); drawOval(Color(0xFFFFE27A), p - Offset(u * .35f, u * .1f), Size(u * .7f, u * .2f), style = Stroke(u * .04f)); drawFutsalBall(p + dir * (u * .18f), u * .08f, t * 6f)
        val st = c + Offset(u * 1.1f, u * 1.1f); drawCircle(Color.White, u * .35f, st, alpha = .3f); drawFinger(st + dir * (u * .2f), u * .6f, 1f, true) },
    GuidePage("Tap to pass", "Tap a teammate and the ball goes to them.", 4f) { t, _ -> val (u, c) = kickPage(); val a = c + Offset(-u * .8f, u * .8f); val b = c + Offset(u * .7f, -u * .1f); val k = soft(t, 1.2f, 2.0f)
        drawFutsalPlayer(a, u * .9f, FutsalOurs, false, .7f, -.5f, 0f, false, 4, false); drawFutsalPlayer(b, u * .9f, FutsalOurs, false, -.5f, .5f, 0f, false, 9, false); drawFutsalPlayer(c + Offset(0f, u * .3f), u * .9f, FutsalKits[0], false, -1f, 0f, t * 4f, false, 5, false)
        drawFutsalBall(a + (b - a) * k + Offset(u * .15f, -u * .02f), u * .08f, t * 8f); if (t < 1.4f) drawFinger(b - Offset(0f, u * .4f), u * .6f, 1f, t in .6f..1.1f) },
    GuidePage("Swipe to shoot", "Flick towards the goal. A faster swipe hits it harder.", 4f) { t, _ -> val (u, c) = kickPage(); val p = c + Offset(-u * .2f, u * .5f); val k = soft(t, 1.4f, 2.0f)
        drawFutsalPlayer(p, u * .9f, FutsalOurs, false, 0f, -1f, 0f, false, 9, false); drawFutsalPlayer(c + Offset(-u * .12f * soft(t, 1.5f, 2.1f), -u * 1.0f), u * .62f, FutsalKits[0], true, 0f, 1f, 0f, false, 1, false); drawFutsalBall(p + (c + Offset(u * .42f, -u * 1.3f) - p) * k + Offset(0f, -u * .1f), u * .08f, t * 9f)
        if (t < 1.6f) drawFinger(c + Offset(u * .9f, u * 1f) - Offset(0f, u * 1.2f * soft(t, .8f, 1.3f)), u * .6f, 1f, t in .8f..1.3f) },
    GuidePage("Win it back", "Run into whoever has the ball. Swipe at them to slide in, but not from behind, or it is a foul.", 4f) { t, _ -> val (u, c) = kickPage(); val k = soft(t, .8f, 1.8f); val them = c + Offset(u * .4f, 0f)
        drawFutsalPlayer(them, u * .9f, FutsalKits[0], false, -1f, 0f, t * 9f, false, 8, false); drawFutsalPlayer(c + Offset(-u * 1.1f + k * u * .9f, u * .1f), u * .9f, FutsalOurs, false, 1f, 0f, if (k < 1f) t * 9f else 0f, t > 1.6f && t < 2.6f, 5, false); drawFutsalBall(them + Offset(-u * .2f + (if (t > 1.8f) -u * .6f * soft(t, 1.8f, 2.6f) else 0f), 0f), u * .08f, t * 6f) }
))
