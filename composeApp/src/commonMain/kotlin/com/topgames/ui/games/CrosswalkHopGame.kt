package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.text.rememberTextMeasurer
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
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun CrosswalkHopGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { CrosswalkHopScreen(game, state, store, endless) }
}

private fun rowCount(rows: Int) = if (rows == 1) "1 row" else "$rows rows"

@Composable
private fun CrosswalkHopScreen(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<HopState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && !it.over && !(it.endless && it.down > 0f) }
    val s = remember(session) { saved?.copy(taken = saved.taken.toMutableList()) ?: CrosswalkHop.new(level, Random.nextInt(1, 1_000_000), endless) }
    val kept = rememberKeepsake(store, game.id, session); var purse by remember(session) { mutableStateOf(kept.read()?.let { decodeSavedGame(it, HopPurse.serializer()) } ?: HopPurse()) }
    var still by remember(session) { mutableStateOf(s.copy(taken = s.taken.toMutableList())) }; var finished by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }; var zoo by remember(session) { mutableStateOf(false) }
    // Save the actual landing, including sideways movement and elapsed traffic time.
    AutoSaveGame(store, game.id, session, inProgress = !finished) { s.copy(taken = s.taken.toMutableList()) }

    val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(32); val sparks = remember(session) { Sparks() }; val book = rememberSpriteBook(session, Look.dark); val clock = rememberWorldClock(session); val keys = remember(session) { WorldKeys() }; val night = Look.dark
    val cam = remember(session) { floatArrayOf(s.x, s.row + 0f, 0f, -9f) }; var unit by remember { mutableFloatStateOf(1f) }; var room by remember { mutableStateOf(Size(1f, 1f)) }
    fun skew() = Skew(unit, hopOrigin(room, unit, cam))
    fun keep(p: HopPurse) { purse = p; kept.put(GameSaveJson.encodeToString(HopPurse.serializer(), p)) }
    // Legacy scores are unambiguously rows only before the first level win.
    LaunchedEffect(session) {
        val stats = store.statsFor(game)
        if (stats.winsCount == 0 && stats.bestScore > purse.bestRows) {
            keep(purse.copy(bestRows = stats.bestScore))
        }
    }
    fun go(way: Int) { if (finished || zoo) return; if (clock.paused) clock.paused = false; CrosswalkHop.press(s, way) }

    fun tell(e: String) { val at = skew().p(s.x, s.row + 0f, .4f); when (e) {
        "hop" -> store.playClip("hop_${1 + s.row % 3}.wav", gain = .7f); "no" -> { store.playEffect(FoleyEffect.SOFT_TICK); sparks.say("Try a side swipe", at - Offset(0f, unit), Color.White) }; "log" -> store.playEffect(FoleyEffect.WOOD_THUD)
        "coin" -> { keep(purse.copy(coins = purse.coins + 1)); store.playClip("coins_in.wav", 3); sparks.burst(at, Color(0xFFFFE27A), unit, 8); sparks.fly(at, Offset(room.width - 40f, -24f), .6f, 0f, .18f) { p, _ -> drawCoin(p, unit * .24f) }; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        "home" -> { store.playEffect(FoleyEffect.SUGAR_POP, 4); sparks.say("Safe place!", at - Offset(0f, unit), Color.White) }
        "bump" -> { store.playEffect(FoleyEffect.CUSHION_THUD); cam[2] = 1f; haptic.performHapticFeedback(HapticFeedbackType.LongPress); sparks.burst(at, Color.White, unit * 1.4f, 14); for (k in 0..2) sparks.burst(at, Color(0xFFFFE27A), unit, 4) }
        "splash" -> { store.playClip("hotel_splash.wav"); haptic.performHapticFeedback(HapticFeedbackType.LongPress); sparks.burst(at, Color(0xFFBDEBFF), unit * 1.6f, 20); sparks.burst(at, Color.White, unit, 10) }
        "back" -> store.playEffect(FoleyEffect.SUGAR_SWAP)
        "goal" -> { cheer = "You made it!"; store.playEffect(FoleyEffect.SUGAR_WIN); for (k in 0..5) sparks.burst(skew().p(1f + k * 1.4f, s.row + 0f, 1.6f), listOf(Color(0xFFFFD45E), Color(0xFFFF8FB3), Color(0xFF8FDCF7))[k % 3], unit * 1.6f, 12); haptic.performHapticFeedback(HapticFeedbackType.LongPress) } } }

    WorldLoop(clock, running = !finished && !zoo) { dt ->
        CrosswalkHop.step(s, dt); for (e in s.events.toList()) tell(e); s.events.clear()
        // A bell before a train that is close enough to matter, and the train itself.
        for (r in s.row - 1..s.row + 4) { val l = CrosswalkHop.lane(s, r); if (l.kind == CrosswalkHop.RAIL) { val q = CrosswalkHop.soon(l, s.time); if (q in .9f..1.3f && s.time - cam[3] > 1.2f) { cam[3] = s.time; store.playClip("hop_bell.wav", gain = .6f) } } }
        val p = s.hop.coerceIn(0f, 1f); val ty = s.row + (s.toRow - s.row) * p; val tx = s.x + (s.toX - s.x) * p; cam[0] += (tx - cam[0]) * .08f; cam[1] += (ty - cam[1]) * .085f; cam[2] *= .88f
        if (s.best != still.best || s.coins != still.coins || s.home != still.home || s.bumps != still.bumps) still = s.copy(taken = s.taken.toMutableList())
        if (s.over && !finished) { finished = true }
    }
    LaunchedEffect(finished) { if (!finished) return@LaunchedEffect
        if (s.row >= s.goal) { delay(1000); store.recordVaultWin(game, s.goal * 10 + s.coins * 20 + CrosswalkHop.stars(s) * 50, "Safely across!", CrosswalkHop.stars(s)) }
        else {
            if (s.best > purse.bestRows) keep(purse.copy(bestRows = s.best))
            store.updateVaultBestScore(game, s.best)
            delay(700)
            store.recordVaultLoss(game, rowCount(s.best), if (s.how == 1) "Look both ways and wait for a gap. You will get further!" else "Wait for the next log to float by. You will get further!") } }

    WorldTable(
        top = { m, _ -> Surface(m, shape = RoundedCornerShape(24.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 8.dp) { Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Canvas(Modifier.size(48.dp).clip(CircleShape).background(Color(0xFFBFE6A0))) { drawHopIcon(center + Offset(size.width * .02f, size.width * .04f), size.width * 1.12f, purse.animal) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) { if (endless) { Text(rowCount(still.best), fontSize = 21.sp, lineHeight = 25.sp, fontWeight = FontWeight.Black); Text("Best ${maxOf(purse.bestRows, still.best)}", fontSize = 14.sp, lineHeight = 17.sp, color = Look.InkSoft, fontWeight = FontWeight.Bold) } else { Text(if (still.best >= s.goal) "You are across!" else if (s.goal - still.best == 1) "1 row to go" else "${s.goal - still.best} to go", fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.Black, maxLines = 1); Box(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(Look.CreamDeep)) { Box(Modifier.fillMaxHeight().fillMaxWidth((still.best.toFloat() / s.goal).coerceIn(.04f, 1f)).clip(CircleShape).background(Look.Accent)) } } }
            Row(Modifier.clip(RoundedCornerShape(18.dp)).background(Look.Plum).padding(horizontal = 12.dp, vertical = 12.dp).semantics(mergeDescendants = true) { contentDescription = "${purse.coins} coins" }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Canvas(Modifier.size(22.dp)) { drawCoin(center, size.width * .48f) }; Text("${purse.coins}", color = Color.White, fontSize = 19.sp, lineHeight = 22.sp, fontWeight = FontWeight.Black) }
        } } },
        tools = { m, wide -> ToolGrid(m, wide, { ToolTile(it, Icons.Rounded.Pets, "Animals", active = zoo) { store.playTap(); zoo = !zoo } }, { ToolTile(it, Icons.Rounded.Pause, "Pause", ready = !finished) { store.playTap(); clock.paused = true } }, { EndlessTool(it, store, game.id, endless, !state.dailyModeActive && !finished) }) }
    ) { _ ->
        Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Row ${still.best}. Tap to hop forwards, swipe to go another way." }
            .worldKeys(keys) { x, y -> go(if (x > 0) CrosswalkHop.RIGHT else if (x < 0) CrosswalkHop.LEFT else if (y > 0) CrosswalkHop.DOWN else CrosswalkHop.UP) }
            .pointerInput(session) { awaitEachGesture { val down = awaitFirstDown(); var sent = false; val slop = 16.dp.toPx(); var from = down.position
                while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == down.id } ?: break; c.consume(); val d = c.position - from
                    // A long swipe goes on hopping for as long as the finger keeps moving.
                    if (d.getDistance() > if (sent) slop * 3.2f else slop) { go(if (abs(d.x) > abs(d.y)) (if (d.x > 0) CrosswalkHop.RIGHT else CrosswalkHop.LEFT) else if (d.y < 0) CrosswalkHop.UP else CrosswalkHop.DOWN); sent = true; from = c.position }
                    if (!c.pressed) { if (!sent) go(CrosswalkHop.UP); break } } } }
        ) {
            clock.frame; room = size; unit = minOf(size.width / 9.6f, size.height / 8.2f).coerceAtMost(92.dp.toPx())
            val shake = (if (state.config.reduceMotion) 0f else cam[2]) * unit * .10f * sin(clock.time * 70f); drawHop(Skew(unit, hopOrigin(size, unit, cam) + Offset(shake, 0f)), s, purse.animal, book, ink, clock.time, night)
        }
        SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
        if ((endless || level == 1) && still.best <= 1 && !zoo) WorldHint("Tap to hop, swipe to turn", Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp))
        if (zoo) HopZooCard(purse, { zoo = false; store.playTap() }) { k -> when { k in purse.owned -> { keep(purse.copy(animal = k)); store.playEffect(FoleyEffect.SUGAR_POP, k % 6) }; purse.coins >= CrosswalkHop.cost(k) -> { keep(purse.copy(coins = purse.coins - CrosswalkHop.cost(k), animal = k, owned = purse.owned + k)); store.playEffect(FoleyEffect.SUGAR_SPECIAL) }; else -> { store.playEffect(FoleyEffect.SUGAR_NO); store.showToast("${CrosswalkHop.cost(k) - purse.coins} more coins for the ${CrosswalkHop.Animals[k].lowercase()}") } } }
        WorldPauseCard(clock)
    }
}

@Composable
private fun BoxScope.HopZooCard(p: HopPurse, close: () -> Unit, pick: (Int) -> Unit) = Surface(onClick = close, modifier = Modifier.matchParentSize(), color = Color(0xFF1C0F26).copy(alpha = .30f)) { Box(contentAlignment = Alignment.Center) {
    Surface(onClick = {}, modifier = Modifier.padding(12.dp).widthIn(max = 430.dp), shape = RoundedCornerShape(28.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 12.dp) { Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Text("Who shall hop?", Modifier.weight(1f).padding(start = 4.dp), fontSize = 20.sp, fontWeight = FontWeight.Black); LookIcon(Icons.Rounded.Close, "Close", plain = true, onClick = close) }
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) { for (r in 0..2) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (c in 0..3) { val k = r * 4 + c; val have = k in p.owned; val on = k == p.animal
            Surface(onClick = { pick(k) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(18.dp), color = if (on) Color(0xFFFFD45E) else Look.CreamDeep, contentColor = if (on) Color(0xFF3F1B45) else Look.Ink) { Column(Modifier.padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(Modifier.size(56.dp)) { drawHopIcon(center, size.width * 1.02f, k); if (!have) drawRect(Look.CreamDeep.copy(alpha = .38f)) }; Text(CrosswalkHop.Animals[k], fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                if (have) Text(if (on) "Hopping" else "Yours", fontSize = 13.sp, lineHeight = 17.sp, color = if (on) Color(0xFF6A3B12) else Look.InkSoft, maxLines = 1, softWrap = false) else Row(verticalAlignment = Alignment.CenterVertically) { Canvas(Modifier.size(15.dp)) { drawCoin(center, size.width * .48f) }; Text(" ${CrosswalkHop.cost(k)}", fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Black) } } } } } }
    } } } }

// ==================== DRAWING ====================

/** The player stands a little below the middle. */
private fun hopOrigin(size: Size, u: Float, cam: FloatArray): Offset { val x = 4f + (cam[0] - 4f) * .45f; val y = cam[1]; return Offset(size.width / 2 - (x + y * Skew.SX) * u, size.height * .71f + (y * Skew.DEEP - x * Skew.TILT) * u) }

private fun lookAt(s: HopState, row: Int) = HopLooks[if (s.endless) (row / 45) % HopLooks.size else ((s.level - 1) / 3) % HopLooks.size]
private fun DrawScope.drawHop(k: Skew, s: HopState, animal: Int, book: SpriteBook, ink: TextMeasurer, t: Float, night: Boolean) {
    val u = k.u; val w = size.width; val h = size.height
    // The rows in view: worked out from the corners of the screen.
    val lowY = floor((k.o.y - h) / (Skew.DEEP * u)).toInt() - 2; val highY = floor((k.o.y + 2 * u) / (Skew.DEEP * u)).toInt() + 3
    fun xAt(px: Float, y: Float) = (px - k.o.x) / u - y * Skew.SX
    fun strip(y0: Float, y1: Float, z: Float, c: Brush) { val a = xAt(-u, y0) - 1f; val b = xAt(w + u, y0) + 1f; patch(k.p(a, y0, z), k.p(b, y0, z), k.p(b, y1, z), k.p(a, y1, z), c) }
    fun strip(y0: Float, y1: Float, z: Float, c: Color) = strip(y0, y1, z, SolidColor(c))
    fun face(y: Float, z0: Float, z1: Float, c: Color) { val a = xAt(-u, y) - 1f; val b = xAt(w + u, y) + 1f; patch(k.p(a, y, z0), k.p(b, y, z0), k.p(b, y, z1), k.p(a, y, z1), c) }
    fun stamp(key: String, x: Float, y: Float, z: Float, wide: Float, tall: Float, left: Float = 1.2f, squash: Float = 1f, alpha: Float = 1f, paint: DrawScope.(Skew) -> Unit) { val o = Offset(left * u, (tall * Skew.HIGH + .9f) * u); val at = k.p(x, y, z); val draw = { book.draw(this, "$key$u", at - o, (left + wide) * u, o.y + .9f * u, 1f, alpha) { paint(Skew(u, o)) } }; if (squash == 1f) draw() else withTransform({ scale(1f + (1f - squash) * .7f, squash, at) }) { draw() } }
    fun ground(l: HopLane) = when (l.kind) { CrosswalkHop.GRASS -> 0f; CrosswalkHop.ROAD -> -.06f; CrosswalkHop.RAIL -> -.05f; else -> -.20f }
    val p = s.hop.coerceIn(0f, 1f); val py = s.row + (s.toRow - s.row) * p; val px = s.x + (s.toX - s.x) * p
    fun hero() {
        val l = CrosswalkHop.lane(s, if (p < .5f) s.row else s.toRow); val base = when (l.kind) { CrosswalkHop.RIVER -> .10f + .03f * wave(t * .5f); CrosswalkHop.PADS -> .02f; else -> ground(l) }; val z = base + sin(p * PI.toFloat()) * .55f * if (s.toX == s.x && s.toRow == s.row) .35f else 1f
        if (s.down > 0f && s.how == 2) { val q = 1f - s.down; val c = k.p(px, py, -.2f); for (n in 0..2) { val r = (q * 1.3f + n * .22f) * u; drawOval(Color.White, c - Offset(r, r * .5f), Size(r * 2, r), (.8f - q * .8f).coerceAtLeast(0f), Stroke(u * .05f)) }; return }
        val flat = if (s.down > 0f) .28f + .05f * wave(s.down * 2f) else if (s.hop < 1f) 1f + .16f * sin(p * PI.toFloat()) else { 1f - .05f * abs(wave(t * .7f)) }; val sh = k.p(px, py, base); drawOval(Color(0xFF1E0F3C), sh + Offset(-u * .30f + z * u * .30f, -u * .14f), Size(u * (.72f - (z - base) * .3f), u * .28f), .28f)
        val land = if (s.hop >= 1f) 1f else if (p < .12f) .80f + p * 1.6f else 1f
        stamp("hero$animal${s.face}", px, py, z, 1.3f, 1.4f, squash = flat * land) { drawHopAnimal(it, animal, s.face) }
        if (s.down > 0f) for (n in 0..3) { val a = t * .8f + n / 4f; star(k.p(px, py, .55f) + Offset(kotlin.math.cos(a * 2 * PI.toFloat()) * u * .36f, sin(a * 2 * PI.toFloat()) * u * .12f), u * .10f, Color(0xFFFFE27A)) }
    }
    for (r in highY downTo lowY) {
        val l = CrosswalkHop.lane(s, r); val look = lookAt(s, maxOf(r, 0)); val y0 = r - .5f; val y1 = r + .5f; val z = ground(l); val near = ground(CrosswalkHop.lane(s, r - 1)); val even = r % 2 == 0
        when (l.kind) {
            CrosswalkHop.GRASS -> { val c = if (even) look.grassA else look.grassB; strip(y0, y1, 0f, c); if (l.mark) strip(y0 + .04f, y1 - .04f, 0f, c.warm(.45f)); if (near < 0f) face(y0, near, 0f, c.dim(.30f))
                for (n in -5..13) { val q = (r * 31 + n * 17) and 15; val a = k.p(n + (q % 5) * .16f - .3f, r + (q % 3) * .25f - .25f); if (q < 4) for (j in -1..1) drawLine(c.dim(.20f), a, a + Offset(j * u * .05f, -u * .10f), u * .025f, StrokeCap.Round) else if (q == 5) { drawRect(Color.White, a, Size(u * .08f, u * .07f)); drawRect(Color(0xFFFFD45E), a + Offset(u * .025f, u * .02f), Size(u * .03f, u * .03f)) } } }
            CrosswalkHop.ROAD -> { val c = look.road; strip(y0, y1, z, Brush.verticalGradient(listOf(c.warm(.06f), c), k.p(4f, y1).y, k.p(4f, y0).y)); val up = CrosswalkHop.lane(s, r + 1).kind; if (up == CrosswalkHop.ROAD) { var x = floor(xAt(-u, y1)) ; while (x < xAt(w + u, y1)) { patch(k.p(x, y1 - .03f, z), k.p(x + .5f, y1 - .03f, z), k.p(x + .5f, y1 + .03f, z), k.p(x, y1 + .03f, z), Color.White.copy(alpha = .75f)); x += 1f } } else strip(y1 - .06f, y1, z, Color(0xFF2A1650).copy(alpha = .16f)); if (CrosswalkHop.lane(s, r - 1).kind != CrosswalkHop.ROAD) strip(y0, y0 + .07f, z, Color.White.copy(alpha = .45f))
                // A zebra crossing over the whole road, always in line with itself.
                var low = r; while (low > 0 && CrosswalkHop.lane(s, low - 1).kind == CrosswalkHop.ROAD) low--; val mid = 2f + (low * 37 % 5); for (q in 0..3) { val x = mid - .56f + q * .31f; patch(k.p(x, y0 + .06f, z), k.p(x + .18f, y0 + .06f, z), k.p(x + .18f, y1 - .10f, z), k.p(x, y1 - .10f, z), Color.White.copy(alpha = .62f)) } }
            CrosswalkHop.RAIL -> { strip(y0, y1, z, Color(0xFFB9A99C)); var x = floor(xAt(-u, y0)); while (x < xAt(w + u, y0)) { patch(k.p(x, y0 + .12f, z), k.p(x + .22f, y0 + .12f, z), k.p(x + .22f, y1 - .12f, z), k.p(x, y1 - .12f, z), Color(0xFF8A5F40)); x += .5f }; for (q in floatArrayOf(-.26f, .22f)) { strip(r + q, r + q + .07f, z + .05f, Color(0xFFDDE0EC)); face(r + q, z, z + .05f, Color(0xFF6E6A80)) } }
            else -> { strip(y0, y1, z, Brush.verticalGradient(listOf(look.water, look.deep), k.p(4f, y1).y, k.p(4f, y0).y)); if (CrosswalkHop.lane(s, r + 1).kind.let { it != CrosswalkHop.RIVER && it != CrosswalkHop.PADS }) { strip(y1 - .16f, y1, z, Color(0xFF1E3F7A).copy(alpha = .22f)); strip(y1 - .22f - .03f * wave(t * .3f), y1 - .16f, z, Color.White.copy(alpha = .55f)) }
                val v = if (l.kind == CrosswalkHop.RIVER) l.dir * l.speed * .5f else .12f; for (n in 0..7) { val x = ((n * 2.7f + r * 1.3f + t * v) % 21.6f + 21.6f) % 21.6f - 6f; val q = r - .25f + (n * 7 % 5) * .12f; patch(k.p(x, q, z), k.p(x + .55f, q, z), k.p(x + .55f, q + .035f, z), k.p(x, q + .035f, z), Color.White.copy(alpha = .42f)) } } }
        if (p < 1f && py > r + .02f && py < r + .5f || p >= 1f && s.row == r && l.kind in listOf(CrosswalkHop.RIVER)) { /* drawn below, in the order of x */ }
        // Things on this strip from left to right, with the hero among them.
        class Thing(val x: Float, val draw: () -> Unit); val all = ArrayList<Thing>()
        when (l.kind) {
            CrosswalkHop.GRASS -> { val gate = !s.endless && r == s.goal; val beyond = if (r < 0) -r else if (!s.endless && r > s.goal + 2) r - s.goal - 2 else 0
                if (beyond == 1) for (c in -4..12) all += Thing(c.toFloat()) { stamp("fence", c.toFloat(), r.toFloat(), 0f, 1.2f, .9f, .8f) { drawHopFence(it) } }
                if (beyond == 4) { val hx = if (r < 0) 1f else 6f; all += Thing(hx) { stamp("house${HopLooks.indexOf(look)}", hx, r.toFloat(), 0f, 2.9f, 3.2f, 1.6f) { drawHopHouse(it, look) } } }
                if (beyond == 3) { val c = if (r < 0) 6f else 1.5f; all += Thing(c) { val b = look.water; patch(k.p(c - 1.3f, r - .42f), k.p(c + 1.3f, r - .42f), k.p(c + 1.3f, r + .42f), k.p(c - 1.3f, r + .42f), Color.White.copy(alpha = .75f)); patch(k.p(c - 1.22f, r - .36f), k.p(c + 1.22f, r - .36f), k.p(c + 1.22f, r + .36f), k.p(c - 1.22f, r + .36f), Brush.verticalGradient(listOf(look.deep, b), k.p(c, r + .4f).y, k.p(c, r - .4f).y)); val d = .62f * wave(t * .07f); stamp("pad1", c + .75f, r + .05f, .03f, 1.1f, .6f) { drawHopPad(it, 3) }; stamp("swim${wave(t * .07f + .25f) > 0f}", c - .2f + d, r - .06f, -.10f + .02f * wave(t * .6f), 1.3f, 1.4f) { drawHopAnimal(it, 0, if (wave(t * .07f + .25f) > 0f) CrosswalkHop.RIGHT else CrosswalkHop.LEFT, .8f) } } }
                for (c in -6..14) { val inside = c in 0 until CrosswalkHop.COLS; val on = if (inside) l.solid[c] else { val q = (r * 53 + c * 29) and 7; !l.mark && (c == -1 || c == 9 || q < 5) }; if (!on || gate && inside || beyond == 1) continue; if (beyond > 0) { val hx = if (r < 0) 1f else 6f; val pond = if (r < 0) 6f else 1.5f; if (((r * 41 + c * 67) % 23 + 23) % 23 > 7 || beyond in 3..6 && abs(c - hx) < 2.3f || beyond in 2..3 && abs(c - pond) < 2.4f) continue }; val q = ((r * 73 + c * 151) % 97 + 97) % 97; val kind = if (r == 0 && inside) intArrayOf(5, 0, 5, 1, 2, 5, 0)[q % 7] else if (q < 24) 0 else if (q < 46) 1 else if (q < 64) 2 else if (q < 74) 3 else if (q < 84) 4 else 5
                    val a = k.p(c.toFloat(), r.toFloat()); if (a.x < -2 * u || a.x > w + u || a.y < -u || a.y > h + 2.4f * u) continue; all += Thing(c.toFloat()) { val dark = !inside; stamp("plant$kind${HopLooks.indexOf(look)}", c.toFloat(), r.toFloat(), 0f, 2.4f, 2.1f, .9f) { drawHopPlant(it, kind, look) }; if (dark) { } } }
                if (l.mark && !gate) for (x in floatArrayOf(-.75f, 8.75f)) all += Thing(x) { withTransform({ translate(k.p(x, r + 0f).x, k.p(x, r + 0f).y) }) { drawHopFlag(Skew(u), t, r <= s.home, Color(0xFFE85D75)) } }
                if (gate) all += Thing(20f) { withTransform({ translate(k.p(0f, r + .2f).x, k.p(0f, r + .2f).y) }) { drawHopGate(Skew(u), t) } } }
            CrosswalkHop.ROAD -> l.at.indices.forEach { n -> val x = CrosswalkHop.place(l, n, s.time) - .5f + l.long[n] / 2; if (x > -4.5f && x < 16f) all += Thing(x) { val q = l.look[n] + 6 * ((r * 7 + n * 5) % 3); stamp("car$q${l.dir}", x, r.toFloat(), z, 2.6f, 1.3f, 1.6f) { voxShade(it, -l.long[n] / 2 + .05f, -.34f, l.long[n] - .1f, .68f, .7f); drawBits(it, 0f, 0f, 0f, HopCars.all[q], if (l.dir > 0) CrosswalkHop.RIGHT else CrosswalkHop.LEFT) }; if (night) { val a = k.p(x + l.dir * l.long[n] / 2, r - .1f, .3f); lampGlow(a + Offset(l.dir * u * .5f, u * .1f), u * .8f, .4f) } } }
            CrosswalkHop.RIVER -> l.at.indices.forEach { n -> val x = CrosswalkHop.place(l, n, s.time); if (x > -6f && x < 15f) all += Thing(x - .2f) { val b = -.02f + .03f * wave(t * .5f + n * .3f) - if (s.row == r && s.hop >= 1f && CrosswalkHop.log(l, s.x, s.time) == n) .03f else 0f; val len = l.long[n].toInt(); for (q in 0..1) drawOval(Color.White, k.p(x - .62f, r - .42f, z) + Offset(q * u * .02f, u * (-.30f - q * .02f)), Size(u * (len + .26f), u * .62f), .28f); stamp("log$len", x, r.toFloat(), b, len + 1f, .9f, .8f) { drawHopLog(it, len) } } }
            CrosswalkHop.PADS -> for (c in 0 until CrosswalkHop.COLS) if (!l.solid[c]) all += Thing(c - .2f) { stamp("pad${c % 6}", c.toFloat(), r.toFloat(), -.12f + .015f * wave(t * .4f + c * .2f), 1.1f, .6f) { drawHopPad(it, c) } }
            CrosswalkHop.RAIL -> { val red = CrosswalkHop.soon(l, s.time) < 1.5f && (t * 2.4f % 1f < .5f); all += Thing(-.9f) { stamp("signal$red", -.95f, r - .34f, 0f, 1f, 1.5f, .6f) { drawHopSignal(it, red) }; if (red) lampGlow(k.p(-.95f, r - .34f, 1.1f), u * .9f, .5f, Color(0xFFFF6A5A)) }
                CrosswalkHop.train(l, s.time)?.let { a -> for (n in 0..3) { val x = a + 1.25f + n * 3.5f; if (x > -7f && x < 17f) all += Thing(x) { val engine = if (l.dir > 0) n == 3 else n == 0; stamp("train$engine${l.dir}", x, r.toFloat(), z + .06f, 3f, 1.5f, 2.2f) { voxShade(it, -1.7f, -.36f, 3.4f, .7f, .8f); HopCars.train(it, this, engine, if (l.dir > 0) CrosswalkHop.RIGHT else CrosswalkHop.LEFT) } } } } }
        }
        if (l.coin >= 0 && r !in s.taken) all += Thing(l.coin - .1f) { withTransform({ val a = k.p(l.coin.toFloat(), r.toFloat(), z); translate(a.x, a.y) }) { drawHopCoin(Skew(u), t + r * .3f) } }
        if (py > r - .01f && py <= r + .99f && floor(py + .01f).toInt() == r) all += Thing(px + .12f) { hero() }
        all.sortBy { it.x }; all.forEach { it.draw() }
    }
    // Quiet edges: everything outside the nine columns lies in a soft shade.
    for (m in 0..1) for (n in 0..2) { val x = if (m == 0) -.7f - n * .5f else 8.7f + n * .5f; val a = k.p(x, lowY.toFloat()); val b = k.p(x, highY.toFloat()); val out = if (m == 0) -w else w; poly(Color(0xFF1E0F3C).copy(alpha = .045f), a, b, b + Offset(out, 0f), a + Offset(out, 0f)) }
    if (night) { nightVeil(); lampGlow(k.p(px, py, .4f), u * 2.4f, .42f); for (r in highY downTo lowY) { val l = CrosswalkHop.lane(s, r); if (l.kind == CrosswalkHop.ROAD) l.at.indices.forEach { n -> val x = CrosswalkHop.place(l, n, s.time) - .5f + l.long[n] / 2; if (x > -2f && x < 11f) { val a = k.p(x + l.dir * (l.long[n] / 2 + .1f), r - .05f, .28f); lampGlow(a, u * .34f, .8f, Color(0xFFFFF0B0)); lampGlow(a + Offset(l.dir * u * .7f, u * .12f), u * .95f, .34f, Color(0xFFFFE6A0)) } } else if (l.mark) for (x in floatArrayOf(-.75f, 8.75f)) lampGlow(k.p(x, r.toFloat(), 1f), u * .9f, .4f) } }
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.hopStage(u: Float, o: Offset, kinds: List<Int>, w: Float = 5f): Skew { val k = Skew(u, o); val look = HopLooks[0]; for (r in kinds.indices.reversed()) { val z = if (kinds[r] == 0) 0f else if (kinds[r] == 2) -.2f else -.06f; val c = when (kinds[r]) { 0 -> if (r % 2 == 0) look.grassA else look.grassB; 1 -> look.road; 3 -> Color(0xFFB9A99C); else -> look.water }; if (r == 0) vox(k, -.5f, -.5f, -.5f, w, 1f, .5f + z, if (kinds[r] == 0) Color(0xFFA9774B) else c.dim(.3f), top = c) else { vox(k, -.5f, r - .5f, -.5f, w, 1f, .5f + z, Color(0xFFA9774B), top = c) }
    if (kinds[r] == 1) for (q in 0 until w.toInt()) patch(k.p(-.4f + q, r + .44f, z), k.p(.1f + q, r + .44f, z), k.p(.1f + q, r + .50f, z), k.p(-.4f + q, r + .50f, z), Color.White.copy(alpha = .8f)); if (kinds[r] == 3) { for (q in 0..9) patch(k.p(-.45f + q * .5f, r - .38f, z), k.p(-.23f + q * .5f, r - .38f, z), k.p(-.23f + q * .5f, r + .38f, z), k.p(-.45f + q * .5f, r + .38f, z), Color(0xFF8A5F40)); for (q in floatArrayOf(-.24f, .2f)) vox(k, -.5f, r + q, z, w, .06f, .05f, Color(0xFFDDE0EC)) } }; return k }
private inline fun DrawScope.hopPut(k: Skew, x: Float, y: Float, z: Float = 0f, crossinline paint: DrawScope.(Skew) -> Unit) { val a = k.p(x, y, z); paint(Skew(k.u, a)) }

internal fun DrawScope.drawHopCover(@Suppress("UNUSED_PARAMETER") ink: TextMeasurer) {
    val z = minOf(size.width * .86f, size.height * .86f); val u = z * .215f; val k = hopStage(u, Offset(size.width * .5f - u * 1.95f, size.height * .5f + u * 1.35f), listOf(0, 1, 2, 0), 4f)
    hopPut(k, 0f, 3f) { drawHopPlant(it, 1, HopLooks[0]) }; hopPut(k, 2.45f, 3f) { drawHopPlant(it, 0, HopLooks[0]) }; hopPut(k, .5f, 2f, -.02f) { drawHopLog(it, 3) }
    hopPut(k, .55f, 1f, -.06f) { voxShade(it, -.7f, -.34f, 1.4f, .68f, .7f); drawBits(it, 0f, 0f, 0f, HopCars.all[1], CrosswalkHop.RIGHT) }
    shade(k.p(2.55f, .1f), u * .45f, u * .17f); hopPut(k, 2.5f, .1f, .34f) { drawHopAnimal(it, 0, CrosswalkHop.DOWN, 1.35f) }; hopPut(k, .2f, -.05f) { drawHopCoin(it, .1f) }
}
internal val CrosswalkHopGuide = pausing(listOf(
    GuidePage("Tap to hop", "Every tap is one hop forwards. Swipe to the side or back to go another way.", 4f) { t, _ ->
        val u = minOf(size.width / 5.8f, size.height / 4.8f); val k = hopStage(u, Offset(size.width * .5f - u * 2.2f, size.height * .80f), listOf(0, 0, 0)); hopPut(k, 4f, 2f) { drawHopPlant(it, 1, HopLooks[0]) }; hopPut(k, 2f, 2f) { drawHopPlant(it, 5, HopLooks[0]) }; hopPut(k, 0f, 1f) { drawHopPlant(it, 0, HopLooks[0]) }
        val a = ((t - .5f) / .3f).coerceIn(0f, 1f); val b = ((t - 1.7f) / .3f).coerceIn(0f, 1f); val c = ((t - 2.7f) / .3f).coerceIn(0f, 1f); val z = (sin(a * PI.toFloat()) + sin(b * PI.toFloat()) + sin(c * PI.toFloat())) * .5f; shade(k.p(2f + b, a + c), u * .3f, u * .12f); hopPut(k, 2f + b, a + c, z) { drawHopAnimal(it, 0, if (b > 0f && c == 0f) CrosswalkHop.RIGHT else CrosswalkHop.UP) }
        val f = k.p(2.2f + if (t in 1.5f..2.2f) soft(t, 1.5f, 1.9f) * 1.2f else 0f, -.35f); drawFinger(f, u * .9f, 1f - soft(t, 3.1f, 3.5f), t in .4f.. .7f || t in 1.5f..2f || t in 2.6f..2.9f) },
    GuidePage("Wait for a gap", "Cars never stop, but there is always a gap. On grass you can wait as long as you like.", 4f) { t, _ ->
        val u = minOf(size.width / 5.8f, size.height / 4.8f); val k = hopStage(u, Offset(size.width * .5f - u * 2.2f, size.height * .80f), listOf(0, 1, 0)); hopPut(k, 4f, 2f) { drawHopPlant(it, 0, HopLooks[0]) }; hopPut(k, 1f, 2f) { drawHopPlant(it, 2, HopLooks[0]) }; val x = -.2f + t * 2.1f; if (x < 4f) hopPut(k, x, 1f, -.06f) { voxShade(it, -.7f, -.34f, 1.4f, .68f, .7f); drawBits(it, 0f, 0f, 0f, HopCars.all[0], CrosswalkHop.RIGHT) }
        val a = ((t - 1.9f) / .25f).coerceIn(0f, 1f); val b = ((t - 2.3f) / .25f).coerceIn(0f, 1f); shade(k.p(2f, a + b), u * .3f, u * .12f); hopPut(k, 2f, a + b, (sin(a * PI.toFloat()) + sin(b * PI.toFloat())) * .5f) { drawHopAnimal(it, 1, CrosswalkHop.UP) } },
    GuidePage("Ride the logs", "Hop onto a log or a lily pad, and hop off before it floats away.", 4f) { t, _ ->
        val u = minOf(size.width / 5.8f, size.height / 4.8f); val k = hopStage(u, Offset(size.width * .5f - u * 2.2f, size.height * .80f), listOf(0, 2, 0)); hopPut(k, 0f, 2f) { drawHopPlant(it, 1, HopLooks[0]) }; val x = -.2f + t * .75f; hopPut(k, x, 1f, -.02f) { drawHopLog(it, 2) }; val a = ((t - .9f) / .25f).coerceIn(0f, 1f); val b = ((t - 2.6f) / .25f).coerceIn(0f, 1f); val px = if (a < 1f) 1.2f else if (b == 0f) x + .72f else 2.45f; val pz = (sin(a * PI.toFloat()) + sin(b * PI.toFloat())) * .5f + if (a >= 1f && b < .5f) .12f else 0f
        hopPut(k, px, a + b, pz) { drawHopAnimal(it, 2, CrosswalkHop.UP) } },
    GuidePage("Coins and new friends", "Flags are safe places to come back to. Collect coins to invite more animals.", 4f) { t, _ ->
        val u = minOf(size.width / 5.8f, size.height / 4.8f); val k = hopStage(u, Offset(size.width * .5f - u * 2.2f, size.height * .80f), listOf(0, 0, 3)); hopPut(k, -.2f, 1f) { drawHopFlag(it, t, t > 1.1f, Color(0xFFE85D75)) }; val a = ((t - .8f) / .3f).coerceIn(0f, 1f); val b = ((t - 1.8f) / .3f).coerceIn(0f, 1f); if (b < .8f) hopPut(k, 2f, 1f) { drawHopCoin(it, t) }; hopPut(k, 1f + b, a, (sin(a * PI.toFloat()) + sin(b * PI.toFloat())) * .5f) { drawHopAnimal(it, 3, if (b > 0f) CrosswalkHop.RIGHT else CrosswalkHop.UP) }; for ((n, q) in listOf(5, 7, 11).withIndex()) { val z = soft(t, 2.4f + n * .2f, 2.8f + n * .2f); if (z > 0f) hopPut(k, 2.2f + n * .9f, 0f) { drawHopAnimal(it, q, CrosswalkHop.DOWN, .9f * z) } } }
))
