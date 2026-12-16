package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun GardenLaneGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { GardenLaneScreen(game, state, store, endless) }
}

/** The garden lies down the screen on a phone held upright and across it when there is more width: lanes always run along the longer side. */
internal class Plot(val size: Size, d: Float) { val down = size.height > size.width * .95f; private val side = (if (down) 6f else 8f) * d; val hedge = minOf(size.width, size.height) * .145f; private val far = hedge * .55f
    val cell = if (down) Size((size.width - side * 2) / 5f, (size.height - hedge - far) / 8f) else Size((size.width - hedge * 1.5f - far) / 8f, (size.height - side * 2) / 5f); val u = minOf(cell.width, cell.height * 1.16f).coerceAtMost(130f * d)
    /** The middle of a place. [pos] counts cells from our side. */
    fun at(lane: Float, pos: Float) = if (down) Offset(side + (lane + .5f) * cell.width, size.height - hedge - pos * cell.height) else Offset(hedge * 1.5f + pos * cell.width, side + (lane + .5f) * cell.height)
    fun foot(lane: Float, pos: Float) = at(lane, pos) + Offset(0f, minOf(cell.height, u) * .40f)
    fun lane(p: Offset) = floor(if (down) (p.x - side) / cell.width else (p.y - side) / cell.height).toInt().coerceIn(0, 4)
 fun pos(p: Offset) = if (down) (size.height - hedge - p.y) / cell.height else (p.x - hedge * 1.5f) / cell.width }

@Composable
private fun GardenLaneScreen(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<LawnState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && !it.lost }
    val s = remember(session) { saved?.let { GardenLane.photo(it) } ?: GardenLane.new(level, Random.nextInt(1, 1_000_000), endless) }
    var calm by remember(session) { mutableStateOf(GardenLane.photo(s)) }; var finished by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }; var pick by remember(session) { mutableStateOf(-1) }; var dig by remember(session) { mutableStateOf(false) }; var fast by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { calm }

    val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val book = rememberSpriteBook(session); val clock = rememberWorldClock(session); val keys = remember(session) { WorldKeys() }; val night = Look.dark; val feel = remember(session) { GardenFeel() }
    var room by remember { mutableStateOf(Size(1f, 1f)) }; var dens by remember { mutableFloatStateOf(1f) }; fun plot() = Plot(room, dens)
    fun shot() { calm = GardenLane.photo(s) }
    fun rarely(what: String, gap: Float, act: () -> Unit) { if (clock.time - (feel.last[what] ?: -9f) >= gap) { feel.last[what] = clock.time; act() } }
    fun tell(e: GardenEvent) { val p = plot(); val u = p.u; val at = p.at(e.lane, e.pos); when (e.kind) {
        "plant" -> { store.playClip("farm_sow.wav"); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); sparks.burst(p.foot(e.lane, e.pos), Color(0xFFB07A4A), u * .8f, 9) }; "dig" -> { store.playClip("farm_sow.wav", -3); sparks.burst(at, Color(0xFFB07A4A), u * .8f, 9); if (e.n > 0) sparks.say("+${e.n} sun", at, Color(0xFFFFE27A)) }
        "sun" -> { rarely("sun", .05f) { store.playEffect(FoleyEffect.SUGAR_POP, 4) }; feel.sunAt = clock.time; sparks.fly(at, Offset(if (p.down) room.width * .12f else -20f, if (p.down) -30f else room.height * .12f), .55f, 0f, .16f) { q, _ -> drawSunDrop(q, u * .20f, clock.time) } }
        "throw" -> rarely("throw", .12f) { store.playClip("garden_toss.wav", if (e.n == GardenLane.CORN) -4 else (0..2).random(), .38f) }; "hit" -> { rarely("hit", .08f) { store.playClip("garden_splat.wav", (0..4).random(), .42f) }; sparks.burst(at, if (e.n == GardenLane.MINT) Color(0xFFB8FFF0) else Color(0xFF7E8DF2), u * .55f, 4) }
        "splash" -> { rarely("splash", .2f) { store.playClip("farm_water.wav", gain = .32f) }; feel.splash(e.lane, e.pos, clock.time) }; "bee" -> rarely("bee", .5f) { store.playClip("garden_bee.wav", gain = .35f) }; "sting" -> { rarely("hit", .08f) { store.playClip("garden_splat.wav", 5, .35f) }; sparks.burst(at, Color(0xFFFFD45E), u * .6f, 5) }
        "boing" -> { store.playClip("garden_boing.wav"); sparks.burst(at, Color.White, u * .7f, 7) }; "pop" -> { rarely("pop", .1f) { store.playEffect(FoleyEffect.BUBBLE_POP) }; sparks.burst(at, Color(0xFFFFFBEF), u * 1.3f, 14); sparks.burst(at, Color(0xFFFFE08A), u, 6) }
        "gone" -> { rarely("gone", .07f) { store.playEffect(FoleyEffect.SUGAR_POP, minOf(7, e.n + 1)) }; feel.gone(e.lane, e.pos, e.n, clock.time); for (k in 0..2) sparks.burst(at, listOf(Color(0xFFFFE27A), Color.White, Color(0xFFFF9CC0))[k], u, 5); if (e.n == GardenLane.BOSS) { sparks.say("Goodbye, Captain!", at, Color.White, true); haptic.performHapticFeedback(HapticFeedbackType.LongPress) } }
        "eaten" -> { store.playEffect(FoleyEffect.CUSHION_THUD); sparks.burst(at, Color(0xFF7FC46A), u, 12) }; "dug" -> { store.playClip("farm_sow.wav", -5, .6f); sparks.burst(at, Color(0xFF9A6A44), u, 10) }
        "wave" -> { cheer = if (endless) "Wave ${e.n}" else "Here they come!"; feel.cheerAt = clock.time; store.playClip("crowd_horn.wav", gain = .45f) }; "boss" -> { cheer = "Captain Snail!"; feel.cheerAt = clock.time; store.playClip("crowd_horn.wav", -4, .6f); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
        "hog" -> { store.playClip("garden_boing.wav", -5); store.playEffect(FoleyEffect.SUGAR_ROCKET); sparks.say("Hedgehog to the rescue!", p.at(2f, 2.2f), Color.White); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }; "more" -> store.updateVaultBestScore(game, s.wave) } }

    WorldLoop(clock, running = !finished) { dt ->
        for (n in 0 until if (fast) 2 else 1) GardenLane.step(s, dt); for (e in s.events.toList()) tell(e); s.events.clear(); if (cheer != null && clock.time - feel.cheerAt > 1.6f && !finished) cheer = null
        rarely("photo", .2f) { shot() }
        if (!finished && (s.lost || GardenLane.won(s))) { finished = true; shot(); if (!s.lost) { cheer = "The garden is safe!"; store.playEffect(FoleyEffect.SUGAR_WIN); haptic.performHapticFeedback(HapticFeedbackType.LongPress); val p = plot(); for (k in 0..6) sparks.burst(p.at(k % 5f, 2f + k * .8f), listOf(Color(0xFFFFD45E), Color(0xFFFF8FB3), Color(0xFF8FDCF7))[k % 3], p.u * 1.6f, 12) } }
    }
    LaunchedEffect(finished) { if (!finished) return@LaunchedEffect
        if (!s.lost) { delay(1000); store.recordVaultWin(game, 100 + s.score, "The garden is safe!", GardenLane.stars(s)) } else { store.updateVaultBestScore(game, if (endless) s.wave else 0); delay(700); store.recordVaultLoss(game, if (endless) "${s.wave} waves" else "They found the carrots", "Plant a few lamp lilies early, then one thrower in every lane.") } }

    val sunny = calm.sun; val rest = calm.rest
    @Composable fun Card(k: Int, m: Modifier) { val open = k in GardenLane.owned(s); val can = sunny >= GardenLane.Cost[k] && rest[k] <= 0f; val on = pick == k
        Surface(onClick = { dig = false; if (pick == k) pick = -1 else { pick = k; if (can) store.playTap() else { store.playEffect(FoleyEffect.SUGAR_NO); if (sunny < GardenLane.Cost[k]) store.showToast("${GardenLane.Cost[k] - sunny} more sun for this one") } } }, enabled = open && !finished, modifier = m.semantics { contentDescription = "${GardenLane.Names[k]}, ${GardenLane.Cost[k]} sun. ${GardenLane.Says[k]}" }, shape = RoundedCornerShape(14.dp), color = if (on) Color(0xFFFFD45E) else Look.Cream, contentColor = if (on) Color(0xFF3F1B45) else Look.Ink, shadowElevation = if (on) 8.dp else 4.dp) {
            Column(Modifier.padding(top = 2.dp, bottom = 3.dp), horizontalAlignment = Alignment.CenterHorizontally) { Canvas(Modifier.fillMaxWidth().height(40.dp)) { val z = minOf(size.width * .98f, size.height * 1.02f); drawGardenHelper(Offset(size.width / 2, size.height * .98f), z, k, 0f, false, 9f); if (!can) { val f = if (rest[k] > 0f) (rest[k] / GardenLane.Ready[k]).coerceIn(0f, 1f) else 1f; val c = if (on) Color(0xFFFFD45E) else Look.Cream; drawRect(c.copy(alpha = .62f), Offset.Zero, Size(size.width, size.height * f)) } }
                Text("${GardenLane.Cost[k]}", fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Black, color = if (on) Color(0xFF3F1B45) else if (sunny >= GardenLane.Cost[k]) Look.Ink else Look.InkSoft, maxLines = 1, softWrap = false) } } }
    val have = GardenLane.owned(s)
    WorldTable(side = 290.dp,
        top = { m, _ -> Surface(m, shape = RoundedCornerShape(24.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 8.dp) { Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.clip(RoundedCornerShape(18.dp)).background(Look.Plum).padding(start = 8.dp, end = 13.dp, top = 8.dp, bottom = 8.dp).semantics(mergeDescendants = true) { contentDescription = "$sunny sun" }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Canvas(Modifier.size(32.dp)) { drawSunDrop(center, size.width * .34f, 0f) }; Text("$sunny", Modifier.widthIn(min = 36.dp), color = Color.White, fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.Black) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) { if (endless) { Text("Wave ${maxOf(1, calm.wave - 1)}", fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.Black); Text("Best ${maxOf(store.statsFor(game).bestScore, calm.wave - 1, 1)}", fontSize = 14.sp, lineHeight = 17.sp, color = Look.InkSoft, fontWeight = FontWeight.Bold) } else { val left = calm.plan.size - calm.next + calm.pests.size; Text(if (left == 0) "Garden safe!" else "$left to come", fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Black, maxLines = 1); Box(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(Look.CreamDeep)) { Box(Modifier.fillMaxHeight().fillMaxWidth(GardenLane.part(calm).coerceIn(.04f, 1f)).clip(CircleShape).background(Look.Leaf)) } } }
            LookIcon(Icons.Rounded.Pause, "Pause", plain = true) { store.playTap(); clock.paused = true }
        } } },
        tools = { m, wide -> Column(m, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (wide) have.chunked(4).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) { row.forEach { Card(it, Modifier.weight(1f)) }; repeat(if (have.size > 4) 4 - row.size else 0) { Spacer(Modifier.weight(1f)) } } }
            else BoxWithConstraints { val gap = 6.dp; val w = (maxWidth - gap * (have.size - 1)) / have.size; if (w >= 41.dp) Row(horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally), modifier = Modifier.fillMaxWidth()) { have.forEach { Card(it, Modifier.width(minOf(w, 76.dp))) } } else Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(gap)) { have.forEach { Card(it, Modifier.width(45.dp)) } } }
            ToolGrid(Modifier.fillMaxWidth(), false, { ToolTile(it, Icons.Rounded.Yard, "Dig up", active = dig, ready = !finished) { store.playTap(); dig = !dig; pick = -1 } }, { ToolTile(it, Icons.Rounded.FastForward, "Faster", active = fast, ready = !finished) { store.playTap(); fast = !fast } }, { EndlessTool(it, store, game.id, endless, !state.dailyModeActive && !finished) })
        } }
    ) { _ ->
        fun use(lane: Int, cell: Int) { if (finished || cell !in 0 until GardenLane.CELLS) return; if (dig) { if (GardenLane.dig(s, lane, cell)) { dig = false; shot() } else store.playEffect(FoleyEffect.SUGAR_NO); return }
            if (pick >= 0) { val k = pick; if (GardenLane.plant(s, k, lane, cell)) { if (s.sun < GardenLane.Cost[k] || true) pick = -1; shot() } else { store.playEffect(FoleyEffect.SUGAR_NO); if (GardenLane.at(s, lane, cell) != null) store.showToast("Somebody is standing there") else if (s.sun < GardenLane.Cost[k]) store.showToast("${GardenLane.Cost[k] - s.sun} more sun for this one") else store.showToast("Ready in a moment") } } }
        Canvas(Modifier.fillMaxSize().semantics { contentDescription = "The garden. ${calm.pests.size} visitors, ${calm.helpers.size} helpers, $sunny sun." }
            .worldKeys(keys) { x, y -> val down = plot().down; if (x == 0 && y == 0) { if (feel.cur < 0) feel.cur = 10 else if (pick >= 0 || dig) use(feel.cur / 8, feel.cur % 8) else pick = have.first() } else { val c = maxOf(0, feel.cur); val l = (c / 8 + if (down) x else y).coerceIn(0, 4); val q = (c % 8 + if (down) -y else x).coerceIn(0, 7); feel.cur = l * 8 + q } }
            .pointerInput(session) { awaitEachGesture { val d0 = awaitFirstDown(); d0.consume(); val p = plot(); var took = false
                fun grab(q: Offset) { for (u in s.suns.toList()) if ((sunPlace(p, u) - q).getDistance() < p.u * .62f) { GardenLane.take(s, u); for (e in s.events.toList()) tell(e); s.events.clear(); took = true } }
                grab(d0.position); if (!took) feel.hover = d0.position; while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == d0.id } ?: break; c.consume(); if (feel.hover == null || pick < 0) grab(c.position); if (feel.hover != null) feel.hover = c.position; if (!c.pressed) { if (!took && feel.hover != null) { val q = floor(p.pos(c.position)).toInt(); use(p.lane(c.position), q.coerceIn(0, 7)) }; break } }; feel.hover = null } }
        ) { clock.frame; room = size; dens = density; drawGarden(Plot(size, density), s, feel, book, clock.time, night, pick, dig) }
        SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
        val words = if (finished) null else if (dig) "Tap a helper to dig it up" else if (pick >= 0) GardenLane.Says[pick] else if (!endless && level == 1 && calm.helpers.isEmpty()) "Choose a helper below, then a place" else null
        if (words != null) WorldHint(words, Modifier.align(Alignment.TopCenter).padding(12.dp))
        WorldPauseCard(clock)
    }
}

private class GardenGone(val lane: Float, val pos: Float, val kind: Int, val at: Float)
/** What only the picture needs: who just left, water in the air, the place under the finger. */
internal class GardenFeel { val last = HashMap<String, Float>(); var sunAt = -9f; var cheerAt = -9f; var hover: Offset? = null; var cur = -1; private val away = ArrayDeque<GardenGone>(); private val wet = ArrayDeque<GardenGone>()
    fun gone(l: Float, p: Float, k: Int, t: Float) { away.addLast(GardenGone(l, p, k, t)); if (away.size > 24) away.removeFirst() }; fun splash(l: Float, p: Float, t: Float) { wet.addLast(GardenGone(l, p, 0, t)); if (wet.size > 12) wet.removeFirst() }
    fun DrawScope.leaving(p: Plot, t: Float) { for (g in away) { val q = (t - g.at) / .7f; if (q !in 0f..1f) continue; val f = p.foot(g.lane, g.pos) - Offset(0f, sin(q * PI.toFloat()) * p.u * .9f); withTransform({ rotate(q * 300f, f - Offset(0f, p.u * .4f)); scale(1f - q * .7f, 1f - q * .7f, f) }) { drawGardenPest(f, p.u * .98f, g.kind, .1f, false, false) } } }
    fun DrawScope.water(p: Plot, t: Float) { for (g in wet) { val q = (t - g.at) / .55f; if (q !in 0f..1f) continue; for (n in 0..17) { val far = .5f + n % 6 * .42f; val a = p.at(g.lane + ((n * 7 % 5) - 2) * .13f, g.pos + far * minOf(1f, q * 1.6f)); val up = sin(minOf(1f, q * 1.3f) * PI.toFloat()) * p.u * .55f; drawOval(if (n % 3 == 0) Color.White else Color(0xFF7FD0F5), a - Offset(p.u * .05f, up + p.u * .06f), Size(p.u * .09f, p.u * .13f), .9f * (1f - q)) } } } }
private fun sunPlace(p: Plot, u: GardenSun): Offset { val end = p.at(u.lane, u.pos); return if (u.drop) { val q = (u.age / 2.2f).coerceAtMost(1f); end - Offset(0f, p.size.height * .9f * (1 - q)) } else { val q = (u.age / .5f).coerceAtMost(1f); end - Offset(-p.u * .25f * q, sin(q * PI.toFloat()) * p.u * .6f - p.u * .1f) } }

// ==================== DRAWING ====================

private class Bed(val a: Color, val b: Color, val edge: Color, val far: Color, val blossom: Color)
private val Beds = listOf(Bed(Color(0xFFA9DD6C), Color(0xFF98D05E), Color(0xFF6FB04A), Color(0xFF4F9A48), Color(0xFFFFFFFF)), Bed(Color(0xFFC5DC6A), Color(0xFFB5CF5C), Color(0xFF8FA848), Color(0xFFC98A3E), Color(0xFFFFB347)), Bed(Color(0xFF9FDCA8), Color(0xFF8CD09A), Color(0xFF58A87C), Color(0xFF3F8F78), Color(0xFFFFB3D0)), Bed(Color(0xFFEAF4FA), Color(0xFFDCEBF5), Color(0xFFA9C4DC), Color(0xFF6F9AB8), Color(0xFFBFE0FF)))

private fun DrawScope.drawGarden(p: Plot, s: LawnState, feel: GardenFeel, book: SpriteBook, t: Float, night: Boolean, pick: Int, dig: Boolean) {
    val place = (if (s.endless) (s.wave - 1) / 6 else (s.level - 1) / 5) % Beds.size; val bed = Beds[if (night && place == 1) 2 else place]; val u = p.u; val cw = p.cell.width; val ch = p.cell.height; val w = size.width; val h = size.height
    // The lawn is painted once.
    val key = "lawn${size.width.toInt()}x${size.height.toInt()}${Beds.indexOf(bed)}"; val half = maxOf(size.width, size.height) > 2040f; val z = if (half) .5f else 1f
    withTransform({ if (half) scale(2f, 2f, Offset.Zero) }) { book.draw(this, key, Offset.Zero, w * z, h * z) { withTransform({ scale(z, z, Offset.Zero) }) { drawLawn(p, bed, w, h) } } }
    // The chosen place.
    val spot = feel.hover?.let { p.lane(it) to floor(p.pos(it)).toInt().coerceIn(0, 7) } ?: if (feel.cur >= 0) feel.cur / 8 to feel.cur % 8 else null
    if (pick >= 0 || dig) for (l in 0 until 5) for (c in 0 until 8) { val free = GardenLane.at(s, l, c) == null; if (free == dig) continue; val m = p.at(l + 0f, c + .5f); drawRoundRect(Color.White, m - Offset(cw * .42f, ch * .42f), Size(cw * .84f, ch * .84f), CornerRadius(u * .16f), alpha = .20f + .06f * wave(t * .7f)) }
    if (spot != null && (pick >= 0 || dig || feel.cur >= 0)) { val m = p.at(spot.first + 0f, spot.second + .5f); drawRoundRect(Color(0xFFFFE27A), m - Offset(cw * .46f, ch * .46f), Size(cw * .92f, ch * .92f), CornerRadius(u * .18f), alpha = .55f); drawRoundRect(Color.White, m - Offset(cw * .46f, ch * .46f), Size(cw * .92f, ch * .92f), CornerRadius(u * .18f), style = Stroke(u * .04f)); if (pick >= 0 && GardenLane.at(s, spot.first, spot.second) == null) { val f = p.foot(spot.first + 0f, spot.second + .5f); book.draw(this, "h$pick-false-false-0$u", f - Offset(u * .75f, u * 1.25f), u * 1.5f, u * 1.5f, alpha = .6f) { drawGardenHelper(Offset(u * .75f, u * 1.25f), u, pick, 0f, false, 9f) } } }
    // Everybody, sorted from far to near by where their feet are.
    class One(val y: Float, val draw: () -> Unit); val all = ArrayList<One>()
    for (l in 0 until 5) { val roll = s.hogs[l]; if (roll < 98f) { val f = if (roll < 0f) p.foot(l + 0f, -.42f) else p.foot(l + 0f, roll); all += One(f.y) { if (roll < 0f) { val q = 1f + .025f * wave(t * .35f + l * .2f); withTransform({ scale(1f / q, q, f) }) { book.draw(this, "hog$u", f - Offset(u * .5f, u * .75f), u, u) { drawGardenHog(Offset(u * .5f, u * .75f), u * .74f, 0f, false) } } } else drawGardenHog(f, u * .9f, t, true) } } }
    for (q in s.helpers) { val f = p.foot(q.lane + 0f, q.cell + .5f); all += One(f.y) { val shut = (t * .37f + q.lane * .31f + q.cell * .17f) % 1f < .035f; val busy = q.act < .35f; val worn = 1f - q.hp / GardenLane.hp(q.kind); val step = if (q.kind != GardenLane.STUMP) 0 else if (worn > .6f) 2 else if (worn > .3f) 1 else 0; val grow = if (q.age < .35f) { val g = q.age / .35f; 1f - (1f - g) * (1f - g) * 1f + .18f * sin(g * PI.toFloat()) } else 1f; val act = if (q.act < .30f) sin(q.act / .30f * PI.toFloat()) else 0f; val sway = if (q.kind == GardenLane.STUMP) 0f else 2.4f * wave(t * .32f + q.lane * .23f + q.cell * .11f)
        val bitten = s.pests.any { it.bite && it.lane == q.lane && it.pos > q.cell && it.pos - q.cell < 1.3f }; val shake = if (bitten) wave(t * 7f) * u * .025f else 0f; withTransform({ translate(shake, 0f); rotate(sway, f); scale((1f + act * .12f) * grow, (1f - act * .14f + .018f * wave(t * .6f + q.cell * .2f)) * grow, f) }) { book.draw(this, "h${q.kind}-$shut-$busy-$step$u", f - Offset(u * .75f, u * 1.25f), u * 1.5f, u * 1.5f) { drawGardenHelper(Offset(u * .75f, u * 1.25f), u, q.kind, 0f, shut, if (busy) .1f else 9f, step * .35f) } }
        if (worn > .05f && q.kind != GardenLane.STUMP) gardenBar(f + Offset(0f, u * .06f), u, 1f - worn, Color(0xFF59C26A)) } }
    for (q in s.pests) { val big = q.kind == GardenLane.BOSS; val f = p.foot(q.lane + 0f, q.pos) - Offset(0f, if (q.back > 0f) sin(minOf(1f, q.back / 2.2f) * PI.toFloat()) * u * .8f else 0f); all += One(f.y + u * .02f) { val under = GardenLane.under(q); val g = u * if (big) 1.9f else .98f; val n = (q.walk * 8f).toInt().let { ((it % 8) + 8) % 8 }; val step = n / 8f; val tint = if (q.hurt < .09f) ColorFilter.tint(Color.White.copy(alpha = .75f), BlendMode.SrcAtop) else if (q.held > 0f) ColorFilter.tint(Color(0xFF6FE3E8).copy(alpha = .42f), BlendMode.SrcAtop) else null
        val lean = if (q.back > 0f) 24f else if (q.bite) 4f * wave(t * 3.2f) else 0f; withTransform({ rotate(lean, f) }) { book.draw(this, "p${q.kind}-$n-${q.bite}-$under$u", f - Offset(g * .75f, g * 1.15f), g * 1.5f, g * 1.4f, tint = tint) { drawGardenPest(Offset(g * .75f, g * 1.15f), g, q.kind, step, q.bite, under) } }
        if (q.held > 0f) for (k in 0..1) star(f + Offset((k - .5f) * g * .5f, -g * (.75f + .1f * wave(t + k * .5f))), g * .07f, Color.White, .3f); if (q.hp < q.full - .1f && !under) gardenBar(f + Offset(0f, u * .06f), if (big) u * 1.6f else u, q.hp / q.full, Color(0xFFF0694F)) } }
    all.sortBy { it.y }; for (o in all) o.draw()
    with(feel) { leaving(p, t); water(p, t) }
    for (q in s.shots) { val at = p.at(q.lane, q.pos); val lift = if (q.kind == GardenLane.CORN) sin((q.age / .9f).coerceAtMost(1f) * PI.toFloat()) * u * 1.7f + u * .2f else u * .12f; if (q.kind != GardenLane.HIVE) shade(at + Offset(0f, u * .30f), u * .12f, u * .05f, .2f); drawGardenShot(at - Offset(0f, lift), u, q.kind, t) }
    // Butterflies in between, and cloud shadows that wander across.
    for (k in 0..1) { val a = t * .11f + k * .5f; val c = Offset(w * (.5f + .42f * sin(a * 5.1f + k)), h * (.5f + .40f * cos(a * 3.7f + k * 2))); val f = .35f + .65f * abs(wave(t * 2.2f + k * .3f)); for (m in intArrayOf(-1, 1)) drawOval(if (k == 0) Color(0xFFFFE27A) else Color(0xFFBFA8FF), c + Offset(if (m < 0) -u * .11f * f else 0f, -u * .07f), Size(u * .11f * f, u * .14f)); drawLine(Color(0xFF5A4A5A), c - Offset(0f, u * .05f), c + Offset(0f, u * .06f), u * .022f) }
    val sh = Offset((t * .012f % 1.5f - .25f) * w, h * .4f); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF2A1650).copy(alpha = .10f), Color.Transparent), sh, w * .34f), w * .34f, sh)
    if (night) { nightVeil(); for (q in s.helpers) { val c = p.at(q.lane + 0f, q.cell + .5f); if (q.kind == GardenLane.LILY) lampGlow(c - Offset(0f, u * .1f), u * 1.1f, .30f) }; for (l in 0..4) lampGlow(p.at(l + 0f, -.4f), u * .8f, .16f); for (q in s.pests) lampGlow(p.at(q.lane + 0f, q.pos), u * .65f, .14f) }
    for (q in s.suns) { val c = sunPlace(p, q); if (!q.drop || q.age > 2.2f) shade(p.foot(q.lane, q.pos), u * .2f, u * .07f, .2f); drawSunDrop(c - Offset(0f, u * .04f * wave(t * .5f + q.id * .3f)), u * .25f * (1f + .05f * wave(t * .8f + q.id)), t) }
}
private fun DrawScope.gardenBar(c: Offset, u: Float, part: Float, color: Color) { val w = u * .56f; drawRoundRect(Color(0xFF2A1650).copy(alpha = .45f), c - Offset(w / 2 + u * .02f, 0f), Size(w + u * .04f, u * .10f), CornerRadius(u * .05f)); drawRoundRect(color, c - Offset(w / 2, -u * .02f), Size(w * part.coerceIn(.06f, 1f), u * .06f), CornerRadius(u * .03f)) }

/** Each place is a softly raised square of mown grass: lit on its upper left edge, shaded on the lower right, with a few pebbles in the seams. */
private fun DrawScope.gardenTile(m: Offset, cw: Float, ch: Float, u: Float, col: Color) {
    val a = m - Offset(cw / 2, ch / 2); val e = u * .045f
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, col.dim(.16f)), a.y + ch - e * 2.2f, a.y + ch), Offset(a.x, a.y + ch - e * 2.2f), Size(cw, e * 2.2f))
    drawRect(Brush.horizontalGradient(listOf(Color.Transparent, col.dim(.10f)), a.x + cw - e * 1.6f, a.x + cw), Offset(a.x + cw - e * 1.6f, a.y), Size(e * 1.6f, ch))
    drawRect(col.warm(.22f), a, Size(cw, e * .7f), alpha = .55f); drawRect(col.warm(.18f), a, Size(e * .7f, ch), alpha = .45f)
    val k = ((m.x * 13 + m.y * 7).toInt() and 7); if (k < 3) { val q = a + Offset(cw * (.2f + k * .27f), ch - e * .9f); drawOval(Color(0xFF2A1650).copy(alpha = .12f), q + Offset(-u * .04f, -u * .005f), Size(u * .10f, u * .04f)); drawOval(Color(0xFFE9E2D6), q + Offset(-u * .045f, -u * .035f), Size(u * .09f, u * .05f)); drawOval(Color.White.copy(alpha = .7f), q + Offset(-u * .03f, -u * .03f), Size(u * .035f, u * .018f)) }
}

private fun DrawScope.drawLawn(p: Plot, bed: Bed, w: Float, h: Float) {
    val u = p.u; val cw = p.cell.width; val ch = p.cell.height; drawRect(bed.edge); val r = Random(7)
    for (l in 0 until 5) for (c in 0 until 8) { val m = p.at(l + 0f, c + .5f); val col = if ((l + c) % 2 == 0) bed.a else bed.b; drawRect(Brush.linearGradient(listOf(col.warm(.14f), col, col.dim(.04f)), m - Offset(cw / 2, ch / 2), m + Offset(cw / 2, ch / 2)), m - Offset(cw / 2, ch / 2), Size(cw + 1f, ch + 1f)); gardenTile(m, cw, ch, u, col); for (k in 0..6) { val q = m + Offset((r.nextFloat() - .5f) * cw * .86f, (r.nextFloat() - .5f) * ch * .80f); for (j in -1..1) drawLine(col.dim(.15f), q, q + Offset(j * u * .035f, -u * .075f), u * .016f, StrokeCap.Round) }; if (r.nextInt(4) == 0) { val q = m + Offset((r.nextFloat() - .5f) * cw * .7f, (r.nextFloat() - .5f) * ch * .7f); for (j in 0..4) { val a = j * 72f * PI.toFloat() / 180f; drawCircle(bed.blossom, u * .024f, q + Offset(cos(a), sin(a)) * (u * .032f)) }; drawCircle(Color(0xFFFFC93E), u * .020f, q) } }
    // The lanes are parted by a soft furrow.
    for (l in 1 until 5) { val a = p.at(l - .5f, 0f); val b = p.at(l - .5f, 8f); drawLine(bed.edge, a, b, u * .05f, alpha = .55f); drawLine(Color.White, a - Offset(u * .025f, u * .025f), b - Offset(u * .025f, u * .025f), u * .014f, alpha = .35f) }
    // Light falls in from the upper left, and the bushes throw their shadow onto the first places.
    drawRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF6B0).copy(alpha = .34f), Color.Transparent), Offset(w * .12f, h * .18f), maxOf(w, h) * .62f)); drawRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.Transparent, Color(0xFF1E3F3C).copy(alpha = .16f)), Offset(w * .42f, h * .42f), maxOf(w, h) * .72f))
    val edge = p.at(2f, 8f); if (p.down) drawRect(Brush.verticalGradient(listOf(Color(0xFF12352A).copy(alpha = .34f), Color.Transparent), edge.y, edge.y + u * .75f), Offset(0f, edge.y), Size(w, u * .75f)) else drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color(0xFF12352A).copy(alpha = .30f)), edge.x - u * .75f, edge.x), Offset(edge.x - u * .75f, 0f), Size(u * .75f, h))
    // At the far end the wild bushes where they come from, at ours a bed with carrots behind a fence.
    val far = p.at(2f, 8f); if (p.down) { drawRect(Brush.verticalGradient(listOf(bed.far.dim(.25f), bed.far), 0f, far.y), Offset.Zero, Size(w, far.y)); for (k in 0..13) drawBush(Offset(w * (k + .3f) / 13f, far.y * (if (k % 2 == 0) 1.02f else .78f)), u * (.62f + k % 3 * .10f), bed.far.warm(k % 3 * .08f)); val y = p.at(2f, 0f).y; drawRect(Brush.verticalGradient(listOf(Color(0xFF8F5F3C), Color(0xFF7A4D30)), y, h), Offset(0f, y), Size(w, h - y)); for (k in 0..24) { val x = w * (k + .5f) / 25f; drawLine(Color(0xFF6B4229), Offset(x - u * .2f, h - u * .06f), Offset(x + u * .1f, h - u * .06f), u * .04f, StrokeCap.Round) }; for (k in 0..19) { val c = Offset(w * (k + .5f) / 20f, h - u * (.06f + k % 2 * .10f)); for (d in -1..1) drawLeaf(c, d * 26f, u * .24f, u * .06f, Color(0xFF4FB04F)); ball(c, u * .065f, Color(0xFFFF8A3C)) }
        drawRect(bed.b.dim(.06f), Offset(0f, y), Size(w, u * .40f)); for (k in 0..26) { val x = w * k / 26f; val top = y - u * .04f; poly(Color(0xFFFFFFFF), Offset(x - u * .07f, y + u * .42f), Offset(x - u * .07f, top + u * .28f), Offset(x, top + u * .20f), Offset(x + u * .07f, top + u * .28f), Offset(x + u * .07f, y + u * .42f)); drawLine(Color(0xFFCFC4DA), Offset(x + u * .06f, top + u * .29f), Offset(x + u * .06f, y + u * .42f), u * .02f) }; drawLine(Color(0xFFF3EEF7), Offset(0f, y + u * .31f), Offset(w, y + u * .31f), u * .05f) }
    else { drawRect(Brush.horizontalGradient(listOf(bed.far, bed.far.dim(.25f)), far.x, w), Offset(far.x, 0f), Size(w - far.x, h)); for (k in 0..11) drawBush(Offset(far.x + u * (.18f + k % 2 * .30f), h * (k + 1f) / 11f), u * (.70f + k % 3 * .10f), bed.far.warm(k % 3 * .08f)); val x = p.at(2f, 0f).x; drawRect(Brush.horizontalGradient(listOf(Color(0xFF7A4D30), Color(0xFF8F5F3C)), 0f, x), Offset.Zero, Size(x, h)); for (k in 0..17) { val c = Offset(u * (.16f + k % 2 * .24f), h * (k + .7f) / 18f); for (d in -1..1) drawLeaf(c, d * 26f, u * .26f, u * .065f, Color(0xFF4FB04F)); ball(c, u * .07f, Color(0xFFFF8A3C)) }; drawRect(bed.b.dim(.06f), Offset(x - u * .72f, 0f), Size(u * .72f, h)); for (k in 0..20) { val y = h * k / 20f; val c = Offset(x - u * .74f, y); drawRoundRect(Color(0xFFFFFFFF), c - Offset(u * .05f, u * .22f), Size(u * .10f, u * .34f), CornerRadius(u * .03f)); drawRoundRect(Color(0xFFCFC4DA), c + Offset(u * .03f, -u * .18f), Size(u * .03f, u * .30f), CornerRadius(u * .01f)) } }
}

// ==================== COVER AND GUIDE ====================

internal fun DrawScope.drawGardenCover(@Suppress("UNUSED_PARAMETER") ink: TextMeasurer) { val z = minOf(size.width * .9f, size.height * .9f); val c = Offset(size.width / 2, size.height / 2); drawRoundRect(Color(0xFF6FA048), c - Offset(z * .5f, z * .44f), Size(z, z * .94f), CornerRadius(z * .12f)); for (r in 0..2) for (k in 0..2) { val col = if ((r + k) % 2 == 0) Beds[0].a else Beds[0].b; drawRect(col, c + Offset(-z * .46f + k * z * .307f, -z * .40f + r * z * .272f), Size(z * .307f, z * .272f)) }; for (k in 0..4) drawBush(c + Offset(-z * .42f + k * z * .21f, -z * .34f), z * .20f, Color(0xFF4F9A48))
    drawGardenPest(c + Offset(z * .25f, -z * .03f), z * .40f, GardenLane.SNAIL, .1f, false, false); drawGardenPest(c + Offset(-z * .18f, -z * .10f), z * .30f, GardenLane.BEETLE, .2f, false, false); drawGardenShot(c + Offset(z * .06f, z * .02f), z * .5f, GardenLane.BERRY, 0f); drawGardenHelper(c + Offset(-z * .24f, z * .43f), z * .52f, GardenLane.LILY, 0f, false, 9f); drawGardenHelper(c + Offset(z * .20f, z * .44f), z * .54f, GardenLane.BERRY, 0f, false, .1f) }
private fun DrawScope.gardenPage(rows: Int = 3): Pair<Float, Offset> { val u = minOf(size.width / 4.6f, size.height / (rows + .7f)); val o = Offset(size.width / 2 - u * 2f, size.height / 2 - u * rows / 2f + u * .1f); drawRoundRect(Beds[0].edge, o - Offset(u * .1f, u * .1f), Size(u * 4.2f, u * (rows + .2f)), CornerRadius(u * .2f)); for (r in 0 until rows) for (c in 0..3) drawRect(if ((r + c) % 2 == 0) Beds[0].a else Beds[0].b, o + Offset(c * u, r * u), Size(u, u)); return u to o }
internal val GardenLaneGuide = pausing(listOf(
    GuidePage("Collect the sun", "Touch the sun drops. Lamp lilies make more of them.", 4f) { t, _ -> val (u, o) = gardenPage(); drawGardenHelper(o + Offset(u * 2.5f, u * 2.9f), u * 1.15f, GardenLane.LILY, 0f, false, if (t in 1.6f..2f) .1f else 9f); drawGardenHelper(o + Offset(u * .5f, u * 1.9f), u * 1.05f, GardenLane.LILY, 0f, false, 9f); val a = soft(t, 0f, 1.1f); val q = soft(t, 1.4f, 1.9f); if (q < 1f) drawSunDrop(o + Offset(u * 1.5f, u * (-.2f + 1.6f * a)) + (Offset(u * .1f, -u * .2f) - Offset(u * 1.5f, u * 1.4f)) * q, u * .3f, t); val b = soft(t, 1.9f, 2.3f); val d = soft(t, 3.1f, 3.6f); if (b > 0f && d < 1f) drawSunDrop(o + Offset(u * 3.2f, u * 1.9f) + (Offset(u * .1f, -u * .2f) - Offset(u * 3.2f, u * 1.9f)) * d, u * .3f * b, t); val f = soft(t, 2.2f, 2.8f); drawFinger(o + Offset(u * (1.55f + 1.7f * f), u * (1.55f + .5f * f)), u * .8f, 1f, t in 1.2f..1.6f || t in 2.9f..3.3f) },
    GuidePage("Plant your helpers", "Choose a helper, then tap a free place. Each one knows something different.", 4f) { t, _ -> val (u, o) = gardenPage(2); val y = o.y + u * 2.28f; for (k in 0..3) { drawRoundRect(if (k == 1 && t > .7f && t < 1.9f) Color(0xFFFFD45E) else Color(0xFFFFF8EC), Offset(o.x + k * u, y) + Offset(u * .05f, 0f), Size(u * .9f, u * .9f), CornerRadius(u * .16f)); drawGardenHelper(Offset(o.x + (k + .5f) * u, y + u * .82f), u * .8f, k, 0f, false, 9f) }; val g = soft(t, 1.8f, 2.1f); if (g > 0f) drawGardenHelper(o + Offset(u * 2.5f, u * 1.9f), u * 1.1f * g, GardenLane.BERRY, 0f, false, 9f); val a = soft(t, 1.0f, 1.6f) - soft(t, 3.3f, 3.9f); drawFinger(Offset(o.x + u * (1.55f + a), y + u * .6f - u * .95f * a), u * .8f, 1f, t in .5f..1f || t in 1.6f..2f) },
    GuidePage("Keep the visitors out", "Snails, beetles and moles want your carrots. Throwers push them back.", 4f) { t, _ -> val (u, o) = gardenPage(); for (l in 0..1) drawGardenHelper(o + Offset(u * (1.5f + l), u * 2.92f), u * 1.1f, if (l == 0) GardenLane.BERRY else GardenLane.MINT, 0f, false, if (t % 1.3f < .3f) .1f else 9f); val gone = t > 3.0f; for (l in 0..1) { val y = .55f + t * .30f * (if (l == 0) 1f else .6f); if (!gone || l == 1) drawGardenPest(o + Offset(u * (1.5f + l), u * (y + .3f)), u, if (l == 0) GardenLane.SNAIL else GardenLane.BEETLE, t * 1.2f % 1f, false, false); val q = t % 1.3f / 1.3f; val z = 2.2f - q * 2.2f; if (z > y) drawGardenShot(o + Offset(u * (1.5f + l), u * z), u * 1.3f, if (l == 0) GardenLane.BERRY else GardenLane.MINT, t) }; if (gone) for (k in 0..5) { val a = k * 1.05f; val q = soft(t, 3f, 3.6f); star(o + Offset(u * 1.5f, u * 1.4f) + Offset(cos(a), sin(a)) * (u * .6f * q), u * .12f * (1.2f - q), Color(0xFFFFE27A)) } },
    GuidePage("Hedgehogs help once", "If someone slips through, a hedgehog wakes up and clears the whole lane.", 4f) { t, _ -> val (u, o) = gardenPage(); for (l in 0..3) if (l != 1) drawGardenHog(o + Offset(u * (l + .5f), u * 2.9f), u * .85f, 0f, false); val y = minOf(.5f + t * .95f, 2.2f); val q = soft(t, 1.7f, 3f); if (t < 1.85f) drawGardenPest(o + Offset(u * 1.5f, u * (y + .2f)), u, GardenLane.GRUB, t * 1.4f % 1f, false, false); if (q < 1f) drawGardenHog(o + Offset(u * 1.5f, u * (2.9f - q * 3.2f)), u * .9f, t, t > 1.7f) }
))
