package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import kotlin.random.Random

@Composable
internal fun KiteGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val mode = boardMode(game.id, state)
    key(mode) { KiteScreen(game, state, store, mode) }
}

/** The sky in [Kite] units, roofs on the bottom edge, as wide as the screen allows. */
internal class KiteView(val size: Size) {
    val u = minOf(size.width / Kite.W, size.height / (Kite.H - .05f)); val ox = (size.width - u * Kite.W) / 2; val oy = size.height - Kite.H * u
    fun at(x: Float, y: Float) = Offset(ox + x * u, oy + y * u)
    fun sky(p: Offset) = (p.x - ox) / u to (p.y - oy) / u
}

internal val KiteColors = listOf(
    Color(0xFFFF4A6A) to Color(0xFFFFD45E), Color(0xFF7A4AE0) to Color(0xFF7CE0C8), Color(0xFF2E9E5A) to Color(0xFFFFF4E0), Color(0xFFFF8A2A) to Color(0xFF2A6AE0),
    Color(0xFFE8423A) to Color(0xFF1E1E2A), Color(0xFFFFD45E) to Color(0xFFE85A9A), Color(0xFF3AB8C8) to Color(0xFFFF6A3A), Color(0xFFFFFFFF) to Color(0xFF8A4AC8))

@Composable
private fun KiteScreen(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val endless = mode == BoardMode.ENDLESS; val two = mode == BoardMode.FRIENDS; val slot = mode.slot(game.id)
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<KiteState>(store, slot, session) { (if (two) it.two else !it.two && it.endless == endless && (endless || it.level == level)) && !it.over }
    var s by remember(session) { mutableStateOf(saved?.let { Kite.copy(it).also { q -> q.holding = false; q.holding2 = false } } ?: if (two) Kite.duel(Random.nextInt(1, 1_000_000)) else Kite.new(level, Random.nextInt(1, 1_000_000), endless)) }
    var calm by remember(session) { mutableStateOf(Kite.copy(s)) }; var finished by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    AutoSaveGame(store, slot, session, inProgress = !finished) { calm }
    var result by remember(session) { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val words = remember(session) { Duel2pSay() }; val clock = rememberWorldClock(session); val book = rememberSpriteBook(session); val night = Look.dark
    val feel = remember(session) { KiteFeel() }; var room by remember { mutableStateOf(Size(1f, 1f)) }
    fun say(text: String) { cheer = text; feel.cheerAt = clock.time }
    fun rarely(what: String, gap: Float, act: () -> Unit) { if (clock.time - (feel.last[what] ?: -9f) >= gap) { feel.last[what] = clock.time; act() } }
    fun tell(e: KiteEvent) { val v = KiteView(room); val at = v.at(e.x, e.y); when (e.kind) {
        "gust" -> { store.playClip("kite_wind.wav", gain = .45f); feel.gustAt = clock.time; feel.gustDir = e.n.toFloat(); words.say(if (e.n > 0) "Gust →" else "← Gust", v.at(.5f, .3f), Color.White) }
        "rival" -> store.playClip("kite_flutter.wav", 2, .3f); "launch" -> { store.playClip("kite_flutter.wav", gain = .4f); say(if (two) "${duel2pName(e.n)}: a new kite!" else "A new kite!") }
        "cross" -> { store.playClip("kite_pull.wav", gain = .45f); feel.crossAt = clock.time; feel.crossX = e.x; feel.crossY = e.y; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        "saw" -> { feel.crossAt = clock.time; feel.crossX = e.x; feel.crossY = e.y; sparks.burst(at, Color(0xFFFFF4C0), v.u * .015f, 2, .5f); rarely("saw", .18f) { store.playClip("kite_pull.wav", (2..6).random(), .18f) } }
        "cut" -> { store.playClip("kite_cut.wav", gain = .65f); store.playClip("crowd_cheer.wav", gain = .45f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); say("Bo kata! Cut!"); for (c in listOf(Color(0xFFFFD45E), KiteColors[e.n].first, Color.White)) sparks.burst(at, c, v.u * .06f, 10) }
        "lost" -> { store.playClip("kite_cut.wav", -4, .55f); store.playClip("crowd_ooh.wav", gain = .4f); say(if (s.spares > 0 || s.relaunch > 0f) "Your string was cut. Pull tighter next time!" else "Your last kite is cut") }
        "caught" -> { store.playClip("coins_in.wav", gain = .5f); words.say("Caught! +40", at, Color(0xFFFFE27A)); sparks.burst(at, KiteColors[e.n].first, v.u * .04f, 8) }
        "spare" -> { store.playClip("farm_build.wav", gain = .4f); say("A spare kite!") }
        "duelcut" -> { store.playClip("kite_cut.wav", gain = .65f); store.playClip("crowd_cheer.wav", gain = .45f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); say("Bo kata! ${duel2pName(1 - e.n)} cuts!"); for (c in listOf(Color(0xFFFFD45E), KiteColors[if (e.n == 0) 0 else 1].first, Color.White)) sparks.burst(at, c, v.u * .06f, 10) }
        "won" -> { } } }

    WorldLoop(clock, running = !finished) { dt ->
        val v = KiteView(room)
        if (two) { feel.hands[0]?.let { p -> val (x, y) = v.sky(p); Kite.hold(s, x, y) } ?: Kite.release(s); feel.hands[1]?.let { p -> val (x, y) = v.sky(p); Kite.hold2(s, x, y) } ?: Kite.release2(s) }
        else feel.finger?.let { p -> val (x, y) = v.sky(p); Kite.hold(s, x, y) } ?: Kite.release(s)
        Kite.step(s, dt); for (e in s.events.toList()) tell(e); s.events.clear()
        if (cheer != null && clock.time - feel.cheerAt > 1.8f && !finished) cheer = null
        rarely("photo", .25f) { calm = Kite.copy(s) }
        if (endless) store.updateVaultBestScore(game, s.cuts)
        if (two && !finished && s.over) { finished = true; result = true; calm = Kite.copy(s); say("${duel2pName(Kite.duelWinner(s))} wins!"); store.playEffect(FoleyEffect.SUGAR_WIN); store.playClip("crowd_cheer.wav", gain = .7f) }
        if (!finished && s.over) { finished = true; calm = Kite.copy(s); if (Kite.won(s)) { say("All ${s.goal} cut!"); store.playEffect(FoleyEffect.SUGAR_WIN); store.playClip("crowd_cheer.wav", gain = .7f) } else say(if (endless) "${s.cuts} kites cut" else "Out of kites") }
    }
    LaunchedEffect(finished) { if (!finished || two) return@LaunchedEffect; delay(1500)
        if (Kite.won(s)) store.recordVaultWin(game, Kite.score(s), "All ${s.goal} kites cut!", Kite.stars(s))
        else store.recordVaultLoss(game, if (endless) "${s.cuts} kites cut" else "${s.cuts} of ${s.goal} cut", "Hold your finger down while the strings cross: a tight string cuts, a loose one is cut.") }

    WorldTable(side = 290.dp,
        top = { m, _ -> if (two) KiteDuoTop(m, calm) else KiteTop(m, calm, endless) },
        tools = { m, wide -> val people: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) FriendsTool(it, store, game.id, mode) }
            if (two) ToolGrid(m, wide, { ToolTile(it, Icons.Rounded.Pause, "Pause", ready = !finished) { store.playTap(); clock.paused = true } }, people)
            else ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Pause, "Pause", ready = !finished) { store.playTap(); clock.paused = true } },
            { EndlessTool(it, store, game.id, endless, !state.dailyModeActive && !finished) }, people) }
    ) { _ ->
        Canvas(Modifier.fillMaxSize().semantics { contentDescription = if (two) "Festival sky. ${duel2pName(0)} flies from the left roof and ${duel2pName(1)} from the right. Each holds their own side of the screen; a tight string crossing the other cuts it." else "Festival sky. ${calm.cuts} kites cut${if (endless) "" else " of ${calm.goal}"}, ${calm.spares} spare kites. Hold and drag to fly your kite; cross a rival string while holding to cut it." }
            .pointerInput(session, two) { if (two) try { kiteDuoTouch(feel) } finally { feel.hands.clear() } else awaitEachGesture { val d = awaitFirstDown(); d.consume(); val (x, y) = KiteView(room).sky(d.position)
                if (Kite.catch(s, x, y)) { while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == d.id } ?: break; c.consume(); if (!c.pressed) break }; return@awaitEachGesture }
                feel.finger = d.position
                try {
                    while (true) {
                        val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break
                        c.consume()
                        if (!c.pressed) break
                        feel.finger = c.position
                    }
                } finally {
                    feel.finger = null
                } } }
        ) { clock.frame; room = size; drawKiteSky(KiteView(size), s, feel, book, clock.time, night) }
        SparkLayer(sparks, Modifier.fillMaxSize()); Duel2pSayLayer(words, Modifier.fillMaxSize()); Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
        if (two) { val w = Kite.duelWinner(calm).coerceAtLeast(0)
            Duel2pCover(result, w, "${duel2pName(w)} wins!", "${duel2pName(w)} cut ${if (w == 0) calm.cuts else calm.cuts2} kites. Fights won: ${calm.p1} to ${calm.p2}.", "Play again") {
                val n = Kite.duel(Random.nextInt(1, 1_000_000), calm); s = n; calm = Kite.copy(n); finished = false; result = false; cheer = null; store.playTap() } }
        if (calm.time < 5f && !finished) WorldHint(if (two) "Each player holds their own side · cross the other string while holding to cut it" else "Hold and drag to fly · cross their string while holding to cut it", Modifier.align(Alignment.TopCenter).padding(12.dp))
        else if (!two && clock.time - feel.crossAt < .3f && !s.holding && !finished) WorldHint("Hold to pull tight!", Modifier.align(Alignment.Center).padding(top = 120.dp))
        WorldPauseCard(clock)
    }
}

internal class KiteFeel { val hands = HashMap<Int, Offset>(); val last = HashMap<String, Float>(); var cheerAt = -9f; var gustAt = -9f; var gustDir = 1f; var crossAt = -9f; var crossX = 0f; var crossY = 0f; var finger: Offset? = null }

@Composable
private fun KiteTop(m: Modifier, s: KiteState, endless: Boolean) {
    androidx.compose.material3.Surface(m, shape = androidx.compose.foundation.shape.RoundedCornerShape(22.dp), color = if (Look.dark) Color(0xFF2A1E44) else Color(0xFFFFF6E8), shadowElevation = 3.dp) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (endless) "${s.cuts} cut" else "Cut ${s.cuts} of ${s.goal}", fontSize = 20.sp, fontWeight = FontWeight.Black, color = if (Look.dark) Color.White else Look.Ink)
                if (!endless) GoalBar(s.cuts / s.goal.toFloat(), Modifier.fillMaxWidth().padding(top = 6.dp)) else Text("${s.caught} caught", fontSize = 14.sp, color = if (Look.dark) Color.White.copy(alpha = .7f) else Look.InkSoft) }
            Spacer(Modifier.width(12.dp))
            Canvas(Modifier.size(width = (30 * 4).dp, height = 34.dp)) { val n = s.spares + (if (Kite.flying(s)) 1 else 0); for (k in 0 until 4) { val c = Offset(size.width * (k + .5f) / 4f, size.height * .5f); if (k < n) drawKitePatang(c, size.height * .9f, 0f, 0, 0f, alpha = if (k == 0 && Kite.flying(s)) 1f else .75f) else drawKitePatang(c, size.height * .9f, 0f, 0, 0f, alpha = .18f) } }
        }
    }
}

/** Two players on one screen: a finger belongs to the side of the screen it first touched (left Player 1, right Player 2), then may go anywhere. */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.kiteDuoTouch(feel: KiteFeel) {
    val owner = HashMap<Long, Int>()
    awaitPointerEventScope { while (true) { val e = awaitPointerEvent()
        for (c in e.changes) { val id = c.id.value
            if (c.pressed && !c.previousPressed) { val team = if (c.position.x < size.width / 2f) 0 else 1; owner.entries.removeAll { it.value == team }; owner[id] = team; feel.hands[team] = c.position; c.consume(); continue }
            val team = owner[id] ?: continue; c.consume()
            if (c.pressed) feel.hands[team] = c.position else { owner.remove(id); feel.hands.remove(team) } } } }
}

/** Both players: fights cut, and the kites each still has. */
@Composable
private fun KiteDuoTop(m: Modifier, s: KiteState) {
    fun side(who: Int): Side { val left = if (who == 0) s.spares + (if (Kite.flying(s) || s.relaunch > 0f) 1 else 0) else s.spares2 + (if (Kite.foeFlying(s) || s.relaunch2 > 0f) 1 else 0)
        return Side(duel2pName(who), "${if (who == 0) s.cuts else s.cuts2}", if (who == 0) s.holding else s.holding2, KiteColors[who].first) {
            Canvas(Modifier.fillMaxWidth().height(22.dp)) { for (k in 0 until 3) { val c = Offset(size.height * .55f + k * size.height * 1.15f, size.height * .5f); drawKitePatang(c, size.height * .9f, 0f, who, 0f, alpha = if (k < left) 1f else .18f) } } } }
    DuoCard(m, "Fight ${s.p1 + s.p2 + 1} · three kites each", side(0), side(1))
}

// ==================== DRAWING ====================

private fun DrawScope.drawKiteSky(v: KiteView, s: KiteState, feel: KiteFeel, book: SpriteBook, t: Float, night: Boolean) {
    val u = v.u
    book.draw(this, "kite_sky_${night}_${size.width.toInt()}_${size.height.toInt()}", Offset.Zero, size.width, size.height) { drawKiteBackdrop(v, night) }
    // Clouds and birds drift with the wind.
    val wind = s.wind + s.gust
    for (k in 0..4) { val x = ((k * .27f + t * wind * .08f * (1 + k % 2)) % 1.4f + 1.4f) % 1.4f - .2f; puffyCloud(v.at(x, .12f + k * .13f), u * (.05f + (k % 3) * .015f), if (night) .25f else .85f) }
    if (!night) for (k in 0..2) { val x = ((t * .05f + k * .37f) % 1.3f) - .15f; val c = v.at(x, .2f + k * .07f + sin(t + k) * .01f); val w = sin(t * 8f + k) * u * .008f; drawLine(Color(0xFF3A2A4A), c, c + Offset(-u * .018f, -u * .006f - w), u * .004f, StrokeCap.Round); drawLine(Color(0xFF3A2A4A), c, c + Offset(u * .018f, -u * .006f - w), u * .004f, StrokeCap.Round) }
    else for (k in 0..5) { val y = ((1.3f - (t * .02f + k * .23f) % 1.3f)); val c = v.at(.08f + k * .17f + sin(t * .3f + k) * .02f, y); lampGlow(c, u * .05f, .35f, Color(0xFFFFB04A)); drawRoundRect(Color(0xFFFFC266), c - Offset(u * .01f, u * .013f), Size(u * .02f, u * .026f), CornerRadius(u * .006f)) }
    // Gust streaks.
    val g = t - feel.gustAt; if (g < 1.6f) for (k in 0..7) { val y = .15f + k * .12f; val x = ((g * .9f * feel.gustDir + k * .13f) % 1.2f + 1.2f) % 1.2f - .1f; val a = v.at(x, y); drawLine(Color.White.copy(alpha = .5f * (1f - g / 1.6f)), a, a - Offset(feel.gustDir * u * .12f, 0f), u * .004f, StrokeCap.Round) }
    // Kites that were cut drift down with a broken string.
    for (k in s.drift) { val c = v.at(k.x, k.y); val path = Path().apply { moveTo(c.x, c.y); quadraticBezierTo(c.x + sin(t * 3f + k.id) * u * .05f, c.y + u * .08f, c.x + u * .02f, c.y + u * .16f) }; drawPath(path, Color.White.copy(alpha = .6f), style = Stroke(u * .002f))
        drawKitePatang(c, u * .085f, sin(k.spin) * 40f, k.look, t * 6f + k.id); if (k.y < Kite.ROOF && !s.two) drawCircle(Color(0xFFFFE27A), u * .055f + sin(t * 5f) * u * .005f, c, alpha = .5f, style = Stroke(u * .004f)) }
    // Strings first, then kites, so a kite is never hidden by a line.
    val foe = s.foe?.takeIf { s.two && Kite.foeFlying(s) }
    val all = s.rivals + (if (Kite.flying(s)) listOf(s.me) else emptyList()) + listOfNotNull(foe)
    for (k in all) { val held = if (k === foe) s.holding2 else s.holding; val hand = if (k === s.me || k === foe) v.at(k.ax + .012f + (k.x - k.ax).coerceIn(-.4f, .4f) * .08f, k.ay - (if (held) .163f else .14f)) else v.at(k.ax, k.ay - .05f); val c = v.at(k.x, k.y); val sag = (1f - k.taut) * u * .14f; val mine = k === s.me || k === foe
        val p = Path().apply { moveTo(hand.x, hand.y); quadraticBezierTo((hand.x + c.x) / 2, (hand.y + c.y) / 2 + sag, c.x, c.y) }
        drawPath(p, if (k === foe) Color(0xFF6A3AE0) else if (mine) Color(0xFFFF3A6A) else Color.White.copy(alpha = if (night) .55f else .8f), style = Stroke(u * (if (mine) .0045f else .0028f)))
        if (mine && k.taut > .7f) drawPath(p, Color(0xFFFFE27A).copy(alpha = (k.taut - .7f) * 1.5f), style = Stroke(u * .002f)) }
    if (t - feel.crossAt < .25f) { val c = v.at(feel.crossX, feel.crossY); drawCircle(Color(0xFFFFF4C0), u * .03f, c, alpha = .7f); star(c, u * .02f, Color.White) }
    for (k in all) drawKitePatang(v.at(k.x, k.y), u * (if (k === s.me || k === foe) .11f else .095f) * (.6f + .4f * k.rise), Kite.angle(k) * 57.3f * .5f + sin(t * 4f + k.id) * 6f, k.look, t * 7f + k.id)
    // Your roof and the flyer with the spool, at the bottom.
    drawKiteFlyer(v.at(s.me.ax, s.me.ay), u * .19f, if (Kite.flying(s)) s.me.x - s.me.ax else 0f, s.holding, t)
    if (s.two) s.foe?.let { k -> drawKiteFlyer(v.at(k.ax, k.ay), u * .19f, if (Kite.foeFlying(s)) k.x - k.ax else 0f, s.holding2, t + 1.3f, Color(0xFF7A4AE0), Color(0xFF5A2AC0)) }
    if (night) nightVeil()
    if (night) { for (k in 0..6) lampGlow(v.at(.07f + k * .145f, 1.36f + (k % 2) * .05f), u * .07f, .45f, Color(0xFFFFC266)) }
}

/** The painted sky and the old city's roofs; drawn once and kept. */
private fun DrawScope.drawKiteBackdrop(v: KiteView, night: Boolean) { val u = v.u
    drawRect(Brush.verticalGradient(if (night) listOf(Color(0xFF1E1A4A), Color(0xFF5A3A7A), Color(0xFFE07A5A)) else listOf(Color(0xFF4AA8F0), Color(0xFF9AD4F7), Color(0xFFFFE6B8))))
    if (night) { for (k in 0 until 50) drawCircle(Color.White, (1 + k % 3) * .6f * density, Offset((k * 131 % 997) / 997f * size.width, (k * 71 % 499) / 499f * size.height * .5f), alpha = .4f + (k % 4) * .12f); drawCircle(Color(0xFFFFF4D0), u * .05f, Offset(size.width * .8f, size.height * .1f)) }
    else { drawCircle(Color(0xFFFFF2B0), u * .11f, Offset(size.width * .82f, v.at(0f, .14f).y), alpha = .5f); drawCircle(Color(0xFFFFE680), u * .07f, Offset(size.width * .82f, v.at(0f, .14f).y)) }
    // Far city: pale domes and towers.
    val far = if (night) Color(0xFF6A4A8A) else Color(0xFFB8C8E8); var x = -.05f; var i = 0
    while (x < 1.05f) { val w = .06f + (i * 37 % 5) * .015f; val h = .08f + (i * 53 % 7) * .02f; val a = v.at(x, 1.24f - h); drawRect(far, a, Size(w * u, size.height - a.y)); if (i % 4 == 1) drawCircle(far, w * u * .4f, a + Offset(w * u / 2, 0f)); if (i % 5 == 3) drawRect(far, a + Offset(w * u * .4f, -u * .06f), Size(w * u * .2f, u * .06f)); x += w; i++ }
    // Near roofs: terraces with low walls, water tanks and little flyers.
    val walls = if (night) listOf(Color(0xFF8A5A6A), Color(0xFF6A4A6A), Color(0xFF9A6A5A)) else listOf(Color(0xFFF2C88A), Color(0xFFE8A07A), Color(0xFFF7DCA8), Color(0xFFD8B0E0), Color(0xFFA8D8C8))
    x = -.04f; i = 0; while (x < 1.04f) { val w = .14f + (i * 29 % 4) * .03f; val top = 1.3f + (i * 41 % 5) * .025f; val a = v.at(x, top); val col = walls[i % walls.size]
        drawRect(col, a, Size(w * u, size.height - a.y)); drawRect(col.lit(-.12f), a, Size(w * u, u * .018f)); for (k in 0 until (w / .045f).toInt()) drawRect(col.lit(-.2f), a + Offset(u * (.012f + k * .045f), u * .05f), Size(u * .022f, u * .035f))
        for (k in 0 until 4) drawRect(col.lit(.1f), a + Offset(u * w * k / 4f, -u * .02f), Size(u * w / 8f, u * .02f))
        if (i % 3 == 0) { drawRoundRect(Color(0xFF3A3A4A), a + Offset(u * w * .6f, -u * .06f), Size(u * .045f, u * .045f), CornerRadius(u * .008f)) }
        if (i % 3 == 1 && x > .05f && x < .9f) { val p = a + Offset(u * w * .3f, -u * .02f); drawCircle(Color(0xFF8A5A3A), u * .012f, p - Offset(0f, u * .045f)); drawRoundRect(listOf(Color(0xFFFFD45E), Color(0xFF3AB8C8), Color(0xFFFF6A8A))[i % 3], p - Offset(u * .012f, u * .035f), Size(u * .024f, u * .035f), CornerRadius(u * .008f)) }
        x += w; i++ }
    // Bunting between the roofs.
    for (row in 0..1) { val y0 = 1.27f + row * .07f; for (k in 0..16) { val q = k / 16f; val p = v.at(q, y0 + sin(q * 3.14f) * .03f); poly(listOf(Color(0xFFFF4A6A), Color(0xFFFFD45E), Color(0xFF3AB8C8), Color(0xFF7CC86A))[(k + row) % 4], p - Offset(u * .012f, 0f), p + Offset(u * .012f, 0f), p + Offset(0f, u * .03f)) } }
}

/** A diamond kite (a patang) of [looks][KiteColors] at [c], [z] across, tilted [deg]; [flap] makes the tail and paper flutter. */
internal fun DrawScope.drawKitePatang(c: Offset, z: Float, deg: Float, look: Int, flap: Float, alpha: Float = 1f) {
    val (a, b) = KiteColors[look % KiteColors.size]; val h = z * .62f; val w = z * .5f
    rotate(deg, c) {
        val top = c - Offset(0f, h); val bot = c + Offset(0f, h * .9f); val l = c - Offset(w, h * .05f); val r = c + Offset(w, -h * .05f)
        // Tail: a little paper triangle and two tassels.
        val tail = bot + Offset(sin(flap) * z * .06f, z * .14f); poly(b.copy(alpha = alpha), bot - Offset(z * .08f, 0f), bot + Offset(z * .08f, 0f), tail)
        for (m in intArrayOf(-1, 1)) drawLine(a.copy(alpha = alpha), l, l + Offset(-z * .08f, z * .1f + sin(flap + m) * z * .03f), z * .02f, StrokeCap.Round)
        val body = Path().apply { moveTo(top.x, top.y); quadraticBezierTo(c.x - w * .55f, c.y - h * .55f, l.x, l.y); lineTo(bot.x, bot.y); lineTo(r.x, r.y); quadraticBezierTo(c.x + w * .55f, c.y - h * .55f, top.x, top.y); close() }
        drawPath(body, a.copy(alpha = alpha))
        // A pattern per kite: halves, a moon, stripes or an eye.
        when (look % 4) { 0 -> drawPath(Path().apply { moveTo(top.x, top.y); lineTo(bot.x, bot.y); lineTo(r.x, r.y); quadraticBezierTo(c.x + w * .55f, c.y - h * .55f, top.x, top.y); close() }, b.copy(alpha = alpha * .9f))
            1 -> { drawCircle(b.copy(alpha = alpha), z * .16f, c - Offset(0f, h * .15f)); drawCircle(a.copy(alpha = alpha), z * .12f, c - Offset(-z * .05f, h * .2f)) }
            2 -> drawPath(Path().apply { moveTo(l.x, l.y); lineTo(r.x, r.y); lineTo(bot.x, bot.y); close() }, b.copy(alpha = alpha * .9f))
            else -> { drawCircle(b.copy(alpha = alpha), z * .14f, c - Offset(0f, h * .1f)); drawCircle(a.lit(-.4f).copy(alpha = alpha), z * .06f, c - Offset(0f, h * .1f)) } }
        drawLine(Color(0xFF6A4A2A).copy(alpha = .8f * alpha), top, bot, z * .025f); val bow = Path().apply { moveTo(l.x, l.y); quadraticBezierTo(c.x, c.y - h * .5f, r.x, r.y) }; drawPath(bow, Color(0xFF6A4A2A).copy(alpha = .8f * alpha), style = Stroke(z * .022f))
        drawPath(body, Color.Black.copy(alpha = .18f * alpha), style = Stroke(z * .015f))
    }
}

/** You on your roof with the spool, at [f] (the feet), [sz] tall; [lean] towards the kite. */
internal fun DrawScope.drawKiteFlyer(f: Offset, sz: Float, lean: Float, pulling: Boolean, t: Float, shirt: Color = Color(0xFFFF8A2A), shirtDark: Color = Color(0xFFE0661A)) {
    shade(f, sz * .3f, sz * .07f, .3f); val tilt = lean.coerceIn(-.4f, .4f) * sz * .3f; val skin = Color(0xFFC88A5A)
    val pants = Color(0xFFF4ECDC); val hair = Color(0xFF1E1A1A)
    // Loose cotton trousers and sandals.
    for (m in intArrayOf(-1, 1)) { val hip = f + Offset(m * sz * .06f - tilt * .2f, -sz * .32f); val ankle = f + Offset(m * sz * .1f, -sz * .03f)
        stick(hip, ankle, sz * .1f, pants); drawRoundRect(Color(0xFF7A4A2A), ankle + Offset(-sz * .06f + m * sz * .015f, -sz * .01f), Size(sz * .12f, sz * .045f), CornerRadius(sz * .02f)) }
    // A long kurta that flares at the hem, with a placket of buttons.
    val chest = f - Offset(-tilt * .4f, sz * .52f); val sh = chest - Offset(0f, sz * .16f)
    val kurta = Path().apply { moveTo(sh.x - sz * .14f, sh.y); lineTo(sh.x + sz * .14f, sh.y); lineTo(chest.x + sz * .19f, chest.y + sz * .3f); quadraticTo(chest.x, chest.y + sz * .35f, chest.x - sz * .19f, chest.y + sz * .3f); close() }
    drawPath(kurta, Brush.horizontalGradient(listOf(shirt.lit(.12f), shirt, shirtDark), sh.x - sz * .19f, sh.x + sz * .19f))
    drawLine(shirtDark, sh + Offset(0f, sz * .02f), sh + Offset(0f, sz * .2f), sz * .018f); for (i in 0..2) drawCircle(Color(0xFFFFD45E), sz * .012f, sh + Offset(sz * .02f, sz * (.06f + i * .06f)))
    drawPath(Path().apply { moveTo(chest.x - sz * .19f, chest.y + sz * .29f); quadraticTo(chest.x, chest.y + sz * .34f, chest.x + sz * .19f, chest.y + sz * .29f) }, Color(0xFFFFD45E), style = Stroke(sz * .02f))
    // Arms: the right hand pulls the string, the left holds the spool.
    val hand = chest + Offset(tilt + sz * .06f, -sz * (if (pulling) .34f else .22f) + sin(t * 6f) * sz * .01f); val elbowR = chest + Offset(sz * .17f, -sz * .05f)
    stick(sh + Offset(sz * .12f, sz * .02f), elbowR, sz * .085f, shirt); stick(elbowR, hand, sz * .065f, skin); drawCircle(skin, sz * .045f, hand)
    val spool = chest + Offset(-sz * .24f, sz * .06f); val elbowL = chest + Offset(-sz * .19f, -sz * .04f)
    stick(sh + Offset(-sz * .12f, sz * .02f), elbowL, sz * .085f, shirt); stick(elbowL, spool, sz * .065f, skin)
    drawCircle(Color(0xFFB8803A), sz * .1f, spool); drawCircle(Color(0xFFFF3A6A), sz * .07f, spool); drawCircle(Color(0xFFFFE08A), sz * .025f, spool); rotate(t * (if (pulling) 400f else 60f), spool) { drawLine(Color(0xFF6A4A2A), spool - Offset(sz * .1f, 0f), spool + Offset(sz * .1f, 0f), sz * .02f) }
    // Head: ears, hair with a side parting, a festival headband whose tails flutter in the wind.
    val head = sh - Offset(0f, sz * .15f); stick(sh, head, sz * .07f, skin)
    for (m in intArrayOf(-1, 1)) drawCircle(skin.dim(.08f), sz * .035f, head + Offset(m * sz * .135f, sz * .01f))
    ball(head, sz * .14f, skin); drawArc(hair, 175f, 190f, true, head - Offset(sz * .15f, sz * .165f), Size(sz * .3f, sz * .22f))
    drawPath(Path().apply { moveTo(head.x - sz * .06f, head.y - sz * .14f); quadraticTo(head.x + sz * .1f, head.y - sz * .2f, head.x + sz * .15f, head.y - sz * .04f); lineTo(head.x + sz * .05f, head.y - sz * .09f); close() }, hair)
    val band = Color(0xFFFFD45E); drawRoundRect(band, head - Offset(sz * .148f, sz * .1f), Size(sz * .296f, sz * .045f), CornerRadius(sz * .02f))
    val knot = head + Offset(-sz * .14f, -sz * .08f); val flap = sin(t * 9f) * sz * .02f
    drawLine(band, knot, knot + Offset(-sz * .12f, sz * .02f + flap), sz * .03f, StrokeCap.Round); drawLine(band, knot, knot + Offset(-sz * .1f, sz * .07f - flap), sz * .028f, StrokeCap.Round)
    for (m in intArrayOf(-1, 1)) { drawCircle(hair, sz * .022f, head + Offset(m * sz * .05f, sz * .0f)); drawCircle(Color.White, sz * .008f, head + Offset(m * sz * .05f + sz * .007f, -sz * .007f))
        drawLine(hair, head + Offset(m * sz * .03f, -sz * .045f), head + Offset(m * sz * .075f, -sz * .05f), sz * .012f, StrokeCap.Round); drawCircle(Color(0xFFFF7A6A), sz * .025f, head + Offset(m * sz * .085f, sz * .045f), alpha = .35f) }
    drawArc(Color(0xFF8A2A1A), 0f, 180f, true, head + Offset(-sz * .04f, sz * .045f), Size(sz * .08f, sz * .05f))
}

// ==================== COVER AND GUIDE ====================

internal fun DrawScope.drawKiteCover(@Suppress("UNUSED_PARAMETER") ink: TextMeasurer) {
    val z = minOf(size.width, size.height) * .86f; val c = Offset(size.width / 2, size.height / 2)
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF4AA8F0), Color(0xFFFFE6B8)), c.y - z * .46f, c.y + z * .46f), c - Offset(z * .46f, z * .46f), Size(z * .92f, z * .92f), CornerRadius(z * .14f))
    drawRect(Color(0xFFE8A07A), c + Offset(-z * .46f, z * .3f), Size(z * .4f, z * .16f)); drawRect(Color(0xFFF2C88A), c + Offset(-z * .06f, z * .26f), Size(z * .52f, z * .2f))
    val h1 = c + Offset(-z * .3f, z * .3f); val h2 = c + Offset(z * .32f, z * .26f); val k1 = c + Offset(z * .12f, -z * .22f); val k2 = c + Offset(-z * .14f, -z * .2f)
    drawLine(Color(0xFFFF3A6A), h1, k1, z * .012f); drawLine(Color.White, h2, k2, z * .01f); star(c + Offset(-z * .005f, -z * .0f), z * .04f, Color(0xFFFFF4C0))
    drawKitePatang(k1, z * .3f, 15f, 0, 1f); drawKitePatang(k2, z * .26f, -20f, 1, 2f)
}

private fun DrawScope.kitePage(): Pair<Float, Offset> { val u = minOf(size.width / 3.6f, size.height / 3.4f); val c = Offset(size.width / 2, size.height / 2)
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF4AA8F0), Color(0xFFFFE6B8)), c.y - u * 1.6f, c.y + u * 1.6f), c - Offset(u * 1.7f, u * 1.6f), Size(u * 3.4f, u * 3.2f), CornerRadius(u * .3f))
    drawRect(Color(0xFFF2C88A), c + Offset(-u * 1.7f, u * 1.2f), Size(u * 3.4f, u * .4f)); return u to c }
internal val KiteGuide = pausing(listOf(
    GuidePage("Fly", "Hold anywhere and drag. Your kite climbs towards your finger.", 4f) { t, _ -> val (u, c) = kitePage(); val f = c + Offset(cos(t * 1.3f) * u * .9f, -u * .5f + sin(t * 1.3f) * u * .4f); val k = f - Offset(0f, u * .1f); val hand = c + Offset(0f, u * 1.15f)
        drawLine(Color(0xFFFF3A6A), hand, k, u * .025f); drawKitePatang(k, u * .6f, (k.x - hand.x) / u * 20f, 0, t * 6f); drawKiteFlyer(c + Offset(0f, u * 1.4f), u * .6f, (k.x - hand.x) / u, true, t); drawFinger(f + Offset(u * .3f, u * .4f), u * .6f, 1f, true) },
    GuidePage("Cross and pull", "Swing across a rival's string and keep holding. Wiggle to saw: a tight, moving string cuts a slack one.", 4f) { t, _ -> val (u, c) = kitePage(); val k = soft(t, .3f, 1.8f); val mine = c + Offset(-u * .9f + k * u * 1.6f, -u * .9f); val hand = c + Offset(-u * .2f, u * 1.15f); val rh = c + Offset(u * 1.3f, u * 1.15f); val rk = c + Offset(-u * .7f, -u * .3f - (if (t > 2.2f) u * .0f else 0f))
        drawLine(Color(0xFFFF3A6A), hand, mine, u * .025f); if (t < 2.2f) drawLine(Color.White, rh, rk, u * .02f) else drawLine(Color.White, rh, rh + (rk - rh) * .45f, u * .02f)
        drawKitePatang(mine, u * .55f, 10f, 0, t * 6f); drawKitePatang(if (t < 2.2f) rk else rk + Offset(-u * .2f * (t - 2.2f), u * .5f * (t - 2.2f)), u * .5f, if (t < 2.2f) -10f else (t - 2.2f) * 200f, 1, t * 6f); if (t > 1.6f && t < 2.4f) star(c + Offset(-u * .05f, -u * .1f), u * .15f, Color(0xFFFFF4C0)) },
    GuidePage("Mind the wind", "Gusts push every kite sideways. Use them to swing in fast, or hold on to stay put.", 4f) { t, _ -> val (u, c) = kitePage(); val g = (t % 2f) / 2f; for (k in 0..4) { val y = c.y - u * 1.2f + k * u * .45f; val x = c.x - u * 1.5f + g * u * 3f; drawLine(Color.White.copy(alpha = .7f * (1f - g)), Offset(x, y), Offset(x - u * .5f, y), u * .03f, StrokeCap.Round) }
        drawKitePatang(c + Offset(sin(t * 3f) * u * .3f + g * u * .3f, -u * .4f), u * .6f, 20f * sin(t * 3f), 2, t * 7f) },
    GuidePage("Catch the cut kites", "Kites that are cut drift down. Tap one to catch it for extra points.", 4f) { t, _ -> val (u, c) = kitePage(); val y = (t / 4f) * u * 1.8f; val k = c + Offset(sin(t * 2f) * u * .5f, -u * 1.2f + y); val caught = t > 2.6f
        if (!caught) { drawKitePatang(k, u * .5f, sin(t * 3f) * 40f, 3, t * 6f); drawCircle(Color(0xFFFFE27A), u * .35f, k, alpha = .6f, style = Stroke(u * .03f)) } else star(c + Offset(sin(2.6f * 2f) * u * .5f, -u * 1.2f + 2.6f / 4f * u * 1.8f), u * .25f * soft(t, 2.6f, 3f), Color(0xFFFFE27A))
        if (t > 1.8f && t < 2.8f) drawFinger(c + Offset(sin(2.6f * 2f) * u * .5f, -u * 1.2f + 2.6f / 4f * u * 1.8f) + Offset(u * .15f, u * .3f), u * .6f, 1f, t > 2.4f) }
))
