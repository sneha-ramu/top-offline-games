package com.topgames.ui.games

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private val FleetBattleNames = "Blue" to "Red"
private val FleetBattleFlags = listOf(Color(0xFF3D8BFF), Color(0xFFFF5A4E))

/** The big sea and the strip beside it (the small sea and both fleets). */
private class FleetBattleSpace(w: Float, h: Float) {
    val wide = w > h * 1.1f
    val big: Rect; val strip: Rect
    init { if (wide) { val s = min(h, w / 1.45f); val ox = (w - s * 1.45f) / 2; val oy = (h - s) / 2; big = Rect(ox, oy, ox + s, oy + s); strip = Rect(ox + s * 1.04f, oy, ox + s * 1.45f, oy + s) }
           else { val s = min(w, h / 1.32f); val ox = (w - s) / 2; val oy = (h - s * 1.32f) / 2; strip = Rect(ox, oy, ox + s, oy + s * .29f); big = Rect(ox, oy + s * .32f, ox + s, oy + s * 1.32f) } }
    val mini: Rect = if (wide) Rect(strip.left, strip.top, strip.right, strip.top + strip.width) else Rect(strip.left, strip.top, strip.left + strip.height, strip.bottom)
    val info: Rect = if (wide) Rect(strip.left, mini.bottom + strip.width * .06f, strip.right, strip.bottom) else Rect(mini.right + strip.height * .08f, strip.top, strip.right, strip.bottom)
}
/** A sea of 10 by 10 inside [r], leaving room for the letters and numbers on its edge. */
private class FleetBattleGrid(val r: Rect, labels: Boolean) {
    val pad = if (labels) r.width * .07f else r.width * .02f; val cell = (r.width - pad - r.width * .02f) / 10f
    val left = r.left + pad; val top = r.top + pad
    fun mid(c: Int) = Offset(left + (c % 10 + .5f) * cell, top + (c / 10 + .5f) * cell)
    fun at(o: Offset): Int? { val x = ((o.x - left) / cell).toInt(); val y = ((o.y - top) / cell).toInt(); return if (o.x >= left && o.y >= top && x in 0..9 && y in 0..9) y * 10 + x else null }
    val sea get() = Rect(left, top, left + cell * 10, top + cell * 10)
}

/** A warship from above: a long hull with a pointed bow, a deck stripe, turrets and a bridge. */
private fun DrawScope.drawFleetBattleShip(g: FleetBattleGrid, i: Int, code: Int, look: Int = 0, alpha: Float = 1f) {
    val cs = FleetBattle.cells(i, code); val a = g.mid(cs.first()); val b = g.mid(cs.last()); val v = code % 2 == 1; val n = cs.size; val c = g.cell
    val len = c * (n - .18f); val wid = c * (if (n >= 4) .62f else .56f); val m = (a + b) / 2f
    rotate(if (v) 90f else 0f, m) {
        val l = m.x - len / 2; val rgt = m.x + len / 2; val t = m.y - wid / 2; val btm = m.y + wid / 2
        val hull = Path().apply { moveTo(l + wid * .25f, t); lineTo(rgt - wid * .9f, t); quadraticTo(rgt, m.y - wid * .15f, rgt + wid * .05f, m.y); quadraticTo(rgt, m.y + wid * .15f, rgt - wid * .9f, btm); lineTo(l + wid * .25f, btm); quadraticTo(l, btm, l, m.y); quadraticTo(l, t, l + wid * .25f, t); close() }
        val base = when (look) { 1 -> Color(0xFF3A3533); 2 -> Color(0xFF8D99A6); else -> Color(0xFF7D8C99) }
        translate(c * .05f, c * .08f) { drawPath(hull, Color(0xFF02101F).copy(alpha = .45f * alpha)) }
        drawPath(hull, Brush.verticalGradient(listOf(lerp(base, Color.White, .35f), base, lerp(base, Color.Black, .45f)), t, btm), alpha = alpha)
        drawPath(hull, Color(0xFF1C242C).copy(alpha = .8f * alpha), style = Stroke(c * .035f))
        drawLine(Color(0xFFB9C4CE).copy(alpha = .55f * alpha), Offset(l + wid * .3f, m.y), Offset(rgt - wid * .8f, m.y), c * .03f)
        // Bridge and turrets.
        val bx = l + len * .38f; drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFE5EAEE), Color(0xFF9AA5AF)), t, btm).let { it }, Offset(bx - c * .2f, m.y - wid * .3f), Size(c * .4f, wid * .6f), CornerRadius(c * .06f), alpha = alpha)
        drawRect(Color(0xFF2C3540).copy(alpha = alpha), Offset(bx - c * .12f, m.y - wid * .2f), Size(c * .06f, wid * .4f))
        for (k in 0 until (n - 1).coerceAtLeast(1)) { val tx = if (k % 2 == 0) rgt - c * (.62f + k * .45f) else l + c * (.42f + k * .2f); if (tx < l + c * .2f || tx > rgt - c * .3f) continue
            drawCircle(Color(0xFF4A5560).copy(alpha = alpha), wid * .26f, Offset(tx, m.y)); drawCircle(Color(0xFFB9C4CE).copy(alpha = .5f * alpha), wid * .26f, Offset(tx, m.y), style = Stroke(c * .02f)); drawLine(Color(0xFF2A333C).copy(alpha = alpha), Offset(tx, m.y), Offset(tx + (if (k % 2 == 0) c * .32f else -c * .32f), m.y), c * .06f, StrokeCap.Round) }
        if (look == 1) { drawPath(hull, Color(0xFF8A1F1A).copy(alpha = .35f * alpha)); drawPath(hull, Color(0xFFFF6B4E).copy(alpha = .9f * alpha), style = Stroke(c * .045f)) }
    }
}

/** Deep water with soft light on it, a fine grid, and A to J and 1 to 10 on the edges. */
private fun DrawScope.drawFleetBattleSea(g: FleetBattleGrid, ink: TextMeasurer?, seed: Int, dim: Boolean = false) {
    val s = g.sea; val r = CornerRadius(g.cell * .3f)
    drawRoundRect(Color(0xFF041D33), s.topLeft - Offset(g.cell * .12f, g.cell * .12f), Size(s.width + g.cell * .24f, s.height + g.cell * .24f), CornerRadius(g.cell * .38f))
    drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF1C7DB8), Color(0xFF0E5487), Color(0xFF083A63)), s.center - Offset(s.width * .2f, s.height * .25f), s.width * .95f), s.topLeft, s.size, r)
    val rng = Random(seed); repeat(70) { val o = Offset(s.left + rng.nextFloat() * s.width, s.top + rng.nextFloat() * s.height); val w = g.cell * (.5f + rng.nextFloat() * 1.6f)
        drawArc(Color.White.copy(alpha = .05f + rng.nextFloat() * .06f), 200f, 140f, false, o - Offset(w / 2, w * .15f), Size(w, w * .3f), style = Stroke(g.cell * .04f, cap = StrokeCap.Round)) }
    for (k in 0..10) { val a = k * g.cell; val col = Color.White.copy(alpha = if (k == 0 || k == 10) .30f else .13f)
        drawLine(col, Offset(s.left + a, s.top), Offset(s.left + a, s.bottom), g.cell * .02f); drawLine(col, Offset(s.left, s.top + a), Offset(s.right, s.top + a), g.cell * .02f) }
    if (dim) drawRoundRect(Color(0xFF02101F).copy(alpha = .35f), s.topLeft, s.size, r)
    if (ink != null) for (k in 0 until 10) {
        val st = TextStyle(Color(0xFFDDEBFA), fontSize = (g.cell * .38f).toSp(), fontWeight = FontWeight.Black)
        val l = ink.measure("ABCDEFGHIJ"[k].toString(), st); drawText(l, topLeft = Offset(s.left + (k + .5f) * g.cell - l.size.width / 2f, s.top - g.pad * .5f - l.size.height / 2f))
        // Numbers line up on their right edge, clear of the frame, so 10 fits as well as 1.
        val n = ink.measure("${k + 1}", st.copy(fontSize = (g.cell * .34f).toSp())); drawText(n, topLeft = Offset(s.left - g.cell * .22f - n.size.width, s.top + (k + .5f) * g.cell - n.size.height / 2f))
    }
}
/** A miss: a white ring on the water. A hit: fire with smoke rising, moving with [t]. */
private fun DrawScope.drawFleetBattleMark(g: FleetBattleGrid, c: Int, mark: Int, t: Float) {
    val m = g.mid(c); val u = g.cell
    if (mark == 1) { drawCircle(Color.White.copy(alpha = .75f), u * .17f, m, style = Stroke(u * .05f)); drawCircle(Color.White.copy(alpha = .9f), u * .06f, m); return }
    val k = c * .37f
    if (mark == 3) {
        // A sunk ship: a scorched patch and one thin wisp, so the wreck itself stays readable.
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF140805).copy(alpha = .7f), Color(0xFF140805).copy(alpha = 0f)), m, u * .24f), u * .24f, m)
        val p = (t * .6f + k) % 1f; drawCircle(Color(0xFF3B3B42).copy(alpha = (1 - p) * .22f), u * (.08f + p * .16f), m + Offset(sin((p + k) * 6f) * u * .08f, -p * u * .6f)); return
    }
    for (j in 0..2) { val p = ((t + j / 3f + k) % 1f); val o = m + Offset(sin((p + k) * 6f) * u * .12f, -p * u * .9f); drawCircle(Color(0xFF3B3B42).copy(alpha = (1 - p) * .55f), u * (.14f + p * .22f), o) }
    val f = .85f + .15f * sin(t * 40f + k * 5f)
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF3B0), Color(0xFFFF9A2E), Color(0xFFE5361B).copy(alpha = .0f)), m, u * .42f * f), u * .42f * f, m)
    drawCircle(Color(0xFFFFE27A), u * .1f * f, m - Offset(0f, u * .05f))
}

@Composable
internal fun FleetBattleGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) { val mode = boardMode(game.id, state); key(mode) { FleetBattleTable(game, state, store, mode) } }

@Composable
private fun FleetBattleTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val session = state.gameSessionKey; val friends = mode == BoardMode.FRIENDS; val endless = mode == BoardMode.ENDLESS; val slot = mode.slot(game.id)
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<FleetBattleState>(store, slot, session) { it.friend == friends && it.endless == endless && (mode != BoardMode.LEVELS || it.level == level) && FleetBattle.valid(it.fleets[0]) && FleetBattle.valid(it.fleets[1]) }
    var now by remember(session) { mutableStateOf(saved ?: FleetBattle.new(level, Random.nextInt(1, 1_000_000), endless, friends)) }
    var closed by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !closed) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    val battle = remember(now) { FleetBattle.battle(now) }; val placing = now.placing >= 0; val over = !placing && battle.winner >= 0
    val turn = battle.turn; val mine = friends || turn == 0
    val winner: Boolean? = if (over) battle.winner == 0 else null
    /** In two-player games the phone shows the side whose turn it is, once they have taken it. */
    var seen by remember(session) { mutableStateOf(0) }
    val me = if (!friends) 0 else if (placing) now.placing else if (over) seen.coerceIn(0, 1) else turn
    val covered = friends && !over && (if (placing) now.placing != seen else turn != seen)

    val shot = remember(session) { Animatable(1f) }; var aiming by remember(session) { mutableStateOf<Pair<Int, Int>?>(null) }; var busy by remember(session) { mutableStateOf(false) }
    var hint by remember(session) { mutableStateOf<Int?>(null) }; var thinking by remember(session) { mutableStateOf(false) }; var news by remember(session) { mutableStateOf<Pair<Int, String>?>(null) }
    var ready by remember(session) { mutableStateOf(over) }; var spaceNow by remember { mutableStateOf<FleetBattleSpace?>(null) }
    var grab by remember(session) { mutableStateOf<Triple<Int, Int, Int>?>(null) }; var ghost by remember(session) { mutableStateOf<Int?>(null) }
    val waves = rememberInfiniteTransition(label = "smoke").animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "smoke")

    fun start(next: FleetBattleState) { store.playClip("sea_splash.wav", -5, .5f); now = next; seen = 0; hint = null; ready = false; grab = null }
    fun fire(c: Int) {
        val shooter = turn; val target = battle.seas[1 - shooter]; if (target.marks[c] != 0) return
        var next = FleetBattle.fire(now, c); val after = FleetBattle.battle(next); val result = after.results.last()
        if (after.winner >= 0 && mode != BoardMode.LEVELS) {
            val won = after.winner == 0
            next = next.copy(tally = if (won) next.tally.youWon() else next.tally.theyWon())
            if (endless && won) store.updateVaultBestScore(game, FleetBattle.score(next, next.strength))
        }
        now = next; hint = null; busy = true; aiming = shooter to c
        scope.launch {
            try {
                store.playClip("sea_shot.wav", if (shooter == 0) 0 else -2, .7f)
                shot.snapTo(0f); shot.animateTo(1f, tween(520, easing = LinearEasing))
                val sp = spaceNow
                when (result) {
                    1 -> { store.playClip("sea_splash.wav", Random.nextInt(-2, 3), .8f); news = shooter to "Miss" }
                    2 -> { store.playClip("sea_hit.wav", 0, .9f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); news = shooter to "Hit!" }
                    else -> { store.playClip("sea_sink.wav", 0, .9f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); val i = after.seas[1 - shooter].shipAt[c]; news = shooter to "Sunk the ${FleetBattle.NAMES[i]}!" }
                }
                if (sp != null && result >= 2) { val bigShot = !friends && shooter == 0 || friends; val g = if (bigShot) FleetBattleGrid(sp.big, true) else FleetBattleGrid(sp.mini, false); sparks.burst(g.mid(c), Color(0xFFFFB13B), g.cell, if (result == 3) 22 else 12, if (result == 3) 1.5f else 1f) }
                delay(if (result == 3) 700 else 380)
            } finally { aiming = null; busy = false }
        }
    }
    ComputerTurn(now.shots.size, !friends && !placing && !over && turn == 1 && !closed, { thinking = it }, { busy }, 700, think = { _ -> val place = now; FleetBattle.think(place, if (endless) place.strength else place.level) }) { c -> fire(c) }
    LaunchedEffect(news) { if (news != null) { delay(1400); news = null } }
    LaunchedEffect(over) {
        if (!over) { ready = false; return@LaunchedEffect }
        if (ready && mode != BoardMode.LEVELS) return@LaunchedEffect
        delay(100); while (busy) delay(30)
        if (friends || winner == true) { store.playClip("pawn_home.wav"); haptic.performHapticFeedback(HapticFeedbackType.LongPress) } else store.playClip("board_check.wav", -5, .6f)
        delay(1500)
        if (mode != BoardMode.LEVELS) { ready = true; return@LaunchedEffect }
        closed = true
        val shots = FleetBattle.shooters(now).count { it == 0 }
        if (winner == true) store.recordVaultWin(game, FleetBattle.score(now), "Fleet sunk in $shots shots", FleetBattle.stars(now)) else store.recordVaultLoss(game, "The computer sank your fleet", "After a hit, try the squares beside it until you find which way the ship lies.")
    }

    val strength = if (endless) now.strength else level
    val free = mine && !placing && !over && !busy && !thinking && !covered
    DuelTable(game, state, store, mode, strength, FleetBattleNames, true, if (placing) (if (friends) now.placing == 0 else true) else if (over) null else turn == 0,
        line = { first -> val side = if (first) 0 else 1
            duelLine(when {
                news?.first == side -> news!!.second
                placing -> if (friends) (if (now.placing == side) "Placing ships" else if (side < now.placing) "Fleet placed" else "Waiting") else if (side == 0) "Place your ships" else "Fleet ready"
                over -> if (battle.winner == side) "Fleet sunk!" else "Good game"
                else -> null }, mode, first, first == (turn == 0), false, null, level, strength) },
        mood = { first -> if (winner == null) Mood.CALM else if (winner == first) Mood.HAPPY else Mood.SAD }, thinking = thinking, started = now.shots.isNotEmpty(),
        canUndo = FleetBattle.canUndo(now) && !busy && !thinking && !closed, onUndo = { now = FleetBattle.undo(now); hint = null; store.playClip("board_lift.wav") },
        canHint = free, hinting = hint != null, onHint = {
            if (hint == null) {
                store.playTap()
                hint = FleetBattle.hint(now)
                now = now.copy(helps = now.helps + 1)
            }
        }, onTurn = null, pickSide = false,
        askLine = "Both fleets will sail home and a new battle begins.", onAgain = { start(FleetBattle.new(level, Random.nextInt(1, 1_000_000), endless, friends, now.strength).copy(tally = now.tally)) },
        ratio = { wide -> if (wide) 1.45f else 1f / 1.32f },
        swatch = { first -> { drawCircle(Color.White, size.width / 2); drawCircle(FleetBattleFlags[if (first) 0 else 1], size.width * .42f) } }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val w = constraints.maxWidth; val h = constraints.maxHeight; val ink = rememberTextMeasurer()
            val sp = remember(w, h) { FleetBattleSpace(w.toFloat(), h.toFloat()) }; SideEffect { spaceNow = sp }
            val big = remember(sp) { FleetBattleGrid(sp.big, true) }; val mini = remember(sp) { FleetBattleGrid(sp.mini, false) }
            val pulse = rememberPulse(free || placing)
            val fleet by rememberUpdatedState(now.fleets[me]); val canPlace by rememberUpdatedState(placing && !covered && (friends || now.placing == 0)); val canFire by rememberUpdatedState(free); val target by rememberUpdatedState(battle.seas[1 - me])
            val fireAt by rememberUpdatedState({ c: Int -> fire(c) }); val setFleet by rememberUpdatedState({ f: List<Int> -> now = now.copy(fleets = now.fleets.toMutableList().also { it[me] = f }) })
            Box(Modifier.fillMaxSize()) {
                Canvas(Modifier.fillMaxSize().semantics { contentDescription = if (placing) "Fleet Battle sea. Place your ships: drag a ship to move it, touch it to turn it." else "Fleet Battle sea. ${if (over) (if (battle.winner == 0) "Blue" else "Red") + " won" else (if (turn == 0) "Blue" else "Red") + " to fire"}. Enemy ships sunk: ${battle.seas[1 - me].sunk.count { it }} of 5." }
                    .pointerInput(session, sp) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            if (canPlace) {
                                val c = big.at(down.position) ?: return@awaitEachGesture; val f = fleet; val i = f.indices.firstOrNull { c in FleetBattle.cells(it, f[it]) } ?: return@awaitEachGesture
                                down.consume(); val k = FleetBattle.cells(i, f[i]).indexOf(c); grab = Triple(i, k, f[i]); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); store.playClip("tile_lift.wav", -3, .4f)
                                var moved = false; var code = f[i]
                                while (true) { val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume()
                                    if ((ch.position - down.position).getDistance() > big.cell * .35f) moved = true
                                    if (moved) big.at(ch.position)?.let { at -> val v = f[i] % 2; val start = if (v == 1) at - k * 10 else at - k; val cand = start * 2 + v; if (start in 0..99 && FleetBattle.fits(i, cand)) { code = cand; ghost = cand } }
                                    if (ch.changedToUp() || !ch.pressed) break }
                                if (!moved) {
                                    // A touch turns the ship about the square touched, nudged to stay on the sea.
                                    val v = 1 - f[i] % 2; val tries = (0 until FleetBattle.SIZES[i]).flatMap { d -> listOf(k - d, k + d) }.distinct().map { kk -> (if (v == 1) c - kk * 10 else c - kk) to kk }
                                    code = tries.map { (st, _) -> st * 2 + v }.firstOrNull { cand -> cand / 2 in 0..99 && FleetBattle.fits(i, cand) && (if (v == 1) (cand / 2) % 10 == c % 10 else (cand / 2) / 10 == c / 10) && FleetBattle.valid(f.toMutableList().also { it[i] = cand }) } ?: f[i]
                                }
                                val next = f.toMutableList().also { it[i] = code }
                                if (FleetBattle.valid(next) && code != f[i]) { setFleet(next); store.playClip("tile_set.wav", -4, .55f) } else if (code != f[i] || !moved) store.playClip("board_slide.wav", -3, .35f)
                                grab = null; ghost = null; return@awaitEachGesture
                            }
                            if (!canFire) return@awaitEachGesture
                            val c = big.at(down.position) ?: return@awaitEachGesture; down.consume()
                            if (target.marks[c] != 0) { store.playClip("board_slide.wav", 0, .3f); return@awaitEachGesture }
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); fireAt(c)
                        }
                    }) {
                    val t = waves.value; val q = pulse()
                    if (placing) {
                        drawFleetBattleSea(big, ink, 3)
                        val f = now.fleets[me]
                        if (!covered) for (i in f.indices) { val g = grab; if (g != null && g.first == i && ghost != null) continue; drawFleetBattleShip(big, i, f[i]) }
                        val g = grab; val gh = ghost
                        if (g != null && gh != null) { val ok = FleetBattle.valid(f.toMutableList().also { it[g.first] = gh }); for (c in FleetBattle.cells(g.first, gh)) { val m = big.mid(c); drawRect((if (ok) Color(0xFF6CF0A0) else Color(0xFFFF6B6B)).copy(alpha = .35f), m - Offset(big.cell / 2, big.cell / 2), Size(big.cell, big.cell)) }; drawFleetBattleShip(big, g.first, gh, 2, .9f) }
                        // The strip: who is placing, and the fleet still to come.
                        drawFleetBattleSea(mini, null, 9, dim = true)
                        val wh = mini.sea.width * .17f
                        fleetBattleWords(ink, if (covered) "Hidden" else "Drag to move", mini.sea.center - Offset(0f, wh * .75f), wh)
                        fleetBattleWords(ink, if (covered) "" else "Touch to turn", mini.sea.center + Offset(0f, wh * .75f), wh)
                    } else {
                        // The sea I fire at, big; my own fleet, small.
                        val enemy = battle.seas[1 - me]; val own = battle.seas[me]
                        drawFleetBattleSea(big, ink, 3 + me, dim = !free && !over)
                        for (i in enemy.ships.indices) if (enemy.sunk[i] || over) drawFleetBattleShip(big, i, enemy.ships[i], if (enemy.sunk[i]) 1 else 2, if (enemy.sunk[i]) 1f else .55f)
                        val a = aiming
                        for (c in 0 until 100) { val mk = enemy.marks[c]; if (mk == 0) continue; if (a != null && a.second == c && a.first == me && shot.value < 1f) continue; drawFleetBattleMark(big, c, mk, t) }
                        if (free) { drawRoundRect(Color(0xFFFFE27A).copy(alpha = .35f + .3f * q), big.sea.topLeft, big.sea.size, CornerRadius(big.cell * .3f), style = Stroke(big.cell * .08f)) }
                        hint?.let { c -> val m = big.mid(c); drawCircle(Color(0xFF5A3200).copy(alpha = .55f), big.cell * (.42f + .05f * q), m, style = Stroke(big.cell * .14f)); drawCircle(Color(0xFFFFC93C), big.cell * (.42f + .05f * q), m, style = Stroke(big.cell * .09f)) }
                        drawFleetBattleSea(mini, null, 9 + me, dim = covered)
                        if (!covered) for (i in own.ships.indices) drawFleetBattleShip(mini, i, own.ships[i], if (own.sunk[i]) 1 else 0)
                        for (c in 0 until 100) { val mk = own.marks[c]; if (mk == 0) continue; if (a != null && a.second == c && a.first != me && shot.value < 1f) continue; drawFleetBattleMark(mini, c, mk, t) }
                        // The shell on its way: a crosshair closing in, then the splash or the blast.
                        if (a != null) { val g = if (a.first == me) big else mini; val m = g.mid(a.second); val k = shot.value
                            val r = g.cell * (1.6f - 1.1f * k); drawCircle(Color.White.copy(alpha = .9f), r, m, style = Stroke(g.cell * .06f)); for (d in 0..3) rotate(d * 90f + k * 90f, m) { drawLine(Color.White, m + Offset(r * .6f, 0f), m + Offset(r * 1.25f, 0f), g.cell * .06f) }
                            if (k > .75f) { val z = (k - .75f) / .25f; drawCircle(Color.White.copy(alpha = (1 - z) * .8f), g.cell * (.2f + z * .6f), m, style = Stroke(g.cell * .08f)) } }
                        // Who is winning: ships left on each side.
                        fleetBattleTally(ink, sp.info, enemy, own, friends, me)
                    }
                }
                if (placing && !covered && (friends || now.placing == 0)) Row(Modifier.align(Alignment.TopStart).offset { androidx.compose.ui.unit.IntOffset(sp.info.left.toInt(), (sp.info.top + sp.info.height * (if (sp.wide) .15f else .30f)).toInt()) }.width(with(LocalDensity.current) { sp.info.width.toDp() }), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LookButton("Shuffle", Modifier.weight(1f), quiet = true, height = 48.dp) { store.playClip("sea_splash.wav", 3, .5f); now = now.copy(fleets = now.fleets.toMutableList().also { it[me] = FleetBattle.randomFleet(Random(Random.nextInt())) }) }
                    LookButton(if (friends && now.placing == 0) "Done" else "Battle!", Modifier.weight(1f), height = 48.dp) {
                        store.playTap(); if (friends && now.placing == 0) now = now.copy(placing = 1) else { now = now.copy(placing = -1); store.playClip("sea_shot.wav", -5, .6f) }
                    }
                }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            if (covered && !busy) AskCard("Pass the phone", if (placing) "${if (now.placing == 0) "Blue" else "Red"}, place your ships where your rival cannot see." else "${if (turn == 0) "Blue" else "Red"}, it is your turn to fire.", listOf("Ready" to { store.playTap(); seen = if (placing) now.placing else turn })) { }
            DuelRound(ready && over && !closed, mode, strength, FleetBattleNames, true, winner, "Shots fired: ${FleetBattle.shooters(now).count { it == battle.winner }}", now.tally) { store.playTap(); start(FleetBattle.new(level, Random.nextInt(1, 1_000_000), endless, friends, (now.strength + if (winner == true) 1 else -1).coerceAtLeast(1)).copy(tally = now.tally)) }
        }
    }
}

private fun DrawScope.fleetBattleWords(ink: TextMeasurer, text: String, at: Offset, h: Float, col: Color = Color(0xFFDDEBFA)) {
    if (text.isEmpty()) return
    val t = ink.measure(text, TextStyle(col, fontSize = (h * .62f).toSp(), fontWeight = FontWeight.Black)); drawWords(t, Offset(at.x - t.size.width / 2f, at.y - t.size.height / 2f))
}
/** Two rows of little ships, the sunk ones dark and crossed out. */
private fun DrawScope.fleetBattleTally(ink: TextMeasurer, r: Rect, enemy: FleetBattleSea, own: FleetBattleSea, friends: Boolean, me: Int) {
    val rowH = r.height / 2; val u = min(rowH * .26f, r.width / 18f)
    drawRoundRect(Color(0xFF041D33).copy(alpha = .78f), r.topLeft, r.size, CornerRadius(u * 1.2f))
    for ((row, sea) in listOf(enemy, own).withIndex()) {
        val top = r.top + row * rowH; val label = if (row == 0) (if (friends) "Their fleet" else "Enemy fleet") else "Your fleet"
        val t = ink.measure(label, TextStyle(Color(0xFFDDEBFA), fontSize = (u * .9f).toSp(), fontWeight = FontWeight.Black)); drawText(t, topLeft = Offset(r.left + u * .8f, top + u * .45f))
        var x = r.left + u * .8f; val y = top + rowH * .68f
        for (i in sea.ships.indices) { val n = FleetBattle.SIZES[i]; val len = u * n * .62f; val col = if (sea.sunk[i]) Color(0xFF5A4A48) else lerp(FleetBattleFlags[if (row == 0) 1 - me else me], Color.White, .25f)
            drawRoundRect(col, Offset(x, y - u * .22f), Size(len, u * .44f), CornerRadius(u * .22f))
            if (sea.sunk[i]) drawLine(Color(0xFFFF6B4E), Offset(x, y + u * .3f), Offset(x + len, y - u * .3f), u * .12f, StrokeCap.Round)
            x += len + u * .4f }
    }
}

// ==================== COVER AND GUIDE ====================

internal val FleetBattleCover: DrawScope.(TextMeasurer) -> Unit = {
    val side = min(size.width, size.height) * .92f; val g = FleetBattleGrid(Rect(center - Offset(side / 2, side / 2), Size(side, side)), false)
    drawFleetBattleSea(g, null, 4); drawFleetBattleShip(g, 1, (2 * 10 + 2) * 2); drawFleetBattleShip(g, 2, (5 * 10 + 7) * 2 + 1); drawFleetBattleShip(g, 4, (8 * 10 + 1) * 2, 1)
    for ((c, m) in listOf(23 to 2, 24 to 2, 44 to 1, 66 to 1, 81 to 3, 82 to 3, 31 to 1)) drawFleetBattleMark(g, c, m, .3f)
}

private fun fleetBattleSwell(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun DrawScope.fleetBattlePage(): FleetBattleGrid { val side = min(size.width * .8f, size.height * .92f); return FleetBattleGrid(Rect(center - Offset(side / 2, side / 2), Size(side, side)), false).also { drawFleetBattleSea(it, null, 6) } }

internal val FleetBattleGuide = listOf(
    GuidePage("Place your fleet", "Drag a ship to move it and touch it to turn it, or shuffle. Then start the battle.", 3.6f) { t, _ ->
        val g = fleetBattlePage(); val k = fleetBattleSwell(t, .6f, 1.6f); val v = t > 2.3f
        drawFleetBattleShip(g, 0, (1 * 10 + 1) * 2); drawFleetBattleShip(g, 3, (7 * 10 + 6) * 2 + 1)
        val from = g.mid(42); val to = g.mid(64); val at = boardGlide(from, to, k)
        val code = ((if (k < 1f) 42 else 64) * 2 + if (v) 1 else 0); drawFleetBattleShip(g, 2, code, 2)
        drawFinger(at + Offset(g.cell * .4f, g.cell * .5f), g.cell * 1.6f, 1f - fleetBattleSwell(t, 2.8f, 3.2f), pressed = t in .5f..1.7f || t in 2.2f..2.5f)
    },
    GuidePage("Fire in turns", "Touch a square of the enemy sea. A white ring is a miss; fire and smoke mean a hit.", 3.4f) { t, _ ->
        val g = fleetBattlePage(); for ((i, c) in listOf(12, 45, 67, 33).withIndex()) { if (t > .5f + i * .6f) drawFleetBattleMark(g, c, if (c == 45 || c == 33) 2 else 1, t * .4f) }
        val n = ((t - .2f) / .6f).toInt().coerceIn(0, 3); val c = listOf(12, 45, 67, 33)[n]; drawFinger(g.mid(c) + Offset(g.cell * .3f, g.cell * .4f), g.cell * 1.5f, 1f, pressed = ((t - .2f) % .6f) > .3f)
    },
    GuidePage("Hunt after a hit", "Try the squares beside a hit to find which way the ship lies, then follow the line until it sinks.", 4f) { t, _ ->
        val g = fleetBattlePage(); val seq = listOf(44 to 2, 34 to 1, 45 to 2, 46 to 2, 47 to 3); val n = (t / .7f).toInt().coerceIn(0, 5)
        if (n >= 5) drawFleetBattleShip(g, 3, 44 * 2, 1)
        for (j in 0 until n) { val (c, m) = seq[j]; drawFleetBattleMark(g, c, if (n >= 5 && c in 44..47) 3 else m, t * .4f) }
    },
    GuidePage("Grow with the computer", "Every level it hunts a little smarter. A friend can play too, passing the phone between turns.", 4f) { t, _ ->
        val r = size.minDimension * .17f; val n = (t / 4f * 5).toInt().coerceIn(0, 4)
        for (i in 0..4) { val on = i == n; val k = if (on) 1.12f + .06f * sin(t * 6) else .80f; drawFace(listOf(10, 11, 12, 13, 15)[i], Offset(size.width * (.14f + .18f * i), size.height * (.36f - if (on) .03f else 0f)), r * k * .62f, if (on) Mood.HAPPY else Mood.CALM) }
        val g = FleetBattleGrid(Rect(Offset(size.width * .2f, size.height * .58f), Size(size.width * .6f, size.width * .6f)), false); for (i in 0..4) { val gg = g; drawFleetBattleShip(gg, 4, ((i * 2) + 0) * 2, if (i <= n) 0 else 1, if (i <= n) 1f else .4f) }
    }
)
