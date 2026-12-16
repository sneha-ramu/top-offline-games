package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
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
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun MetroLaneGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { MetroLaneScreen(game, state, store, endless) }
}
private fun still(s: MetroState) = s.copy(taken = s.taken.toMutableList())

@Composable
private fun MetroLaneScreen(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<MetroState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && !it.over }
    val s = remember(session) { saved?.let { still(it) } ?: MetroLane.new(level, Random.nextInt(1, 1_000_000), endless) }
    val kept = rememberKeepsake(store, game.id, session); var purse by remember(session) { mutableStateOf(kept.read()?.let { decodeSavedGame(it, MetroPurse.serializer()) } ?: MetroPurse()) }
    var calm by remember(session) { mutableStateOf(still(s)) }; var finished by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }; var begun by remember(session) { mutableStateOf(false) }; var club by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { calm }

    val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val book = rememberSpriteBook(session); val clock = rememberWorldClock(session); val keys = remember(session) { WorldKeys() }; val night = Look.dark
    var room by remember { mutableStateOf(Size(1f, 1f)) }; val feel = remember(session) { MetroFeel().also { it.camX = s.x * .62f } }
    fun keep(p: MetroPurse) { purse = p; kept.put(GameSaveJson.encodeToString(MetroPurse.serializer(), p)) }
    fun go(way: Int) { if (finished || clock.paused || club) return; if (!begun) { begun = true; if (way == 0) return }; MetroLane.press(s, way) }
    fun rail() = metroRail(room, s, feel, clock.time, night)

    fun tell(e: String) { val r = rail(); val u = r.s(0f); val at = r.p(s.x, s.y + .9f, 0f); when (e.substringBefore(' ')) {
        "jump" -> store.playClip("metro_jump.wav", gain = .6f); "slide" -> store.playClip("metro_slide.wav", gain = .55f); "lane" -> { store.playClip("metro_jump.wav", 4, .30f); feel.lean = if (s.lane > s.from) 1f else -1f }
        "land" -> store.playClip("hop_1.wav", gain = .5f); "edge" -> store.playEffect(FoleyEffect.SOFT_TICK); "knock" -> { store.playEffect(FoleyEffect.WOOD_THUD); feel.shake = .5f; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        "coin", "pull" -> { if (clock.time - feel.lastCoin > .9f) feel.streak = 0; feel.streak++; feel.lastCoin = clock.time; store.playClip("coins_in.wav", minOf(feel.streak / 2, 9), .62f); sparks.burst(at, Color(0xFFFFE27A), u * .45f, 3) }
        "magnet", "board", "twice" -> { store.playEffect(FoleyEffect.SUGAR_SPECIAL); haptic.performHapticFeedback(HapticFeedbackType.LongPress); sparks.burst(at, Color(0xFFFFE27A), u, 16); sparks.say(when (e) { "magnet" -> "Magnet!"; "board" -> "Board!"; else -> "Double coins!" }, at - Offset(0f, u * 1.6f), Color.White, true) }
        "crash" -> { store.playEffect(FoleyEffect.SUGAR_BURST); feel.shake = 1f; haptic.performHapticFeedback(HapticFeedbackType.LongPress); sparks.burst(at, Color(0xFF8AF0F2), u * 1.4f, 22); sparks.say("The board saved you!", at - Offset(0f, u * 1.6f), Color.White) }
        "bump" -> { store.playEffect(FoleyEffect.CUSHION_THUD); feel.shake = 1f; haptic.performHapticFeedback(HapticFeedbackType.LongPress); sparks.burst(at, Color.White, u * 1.2f, 14) }
        "back" -> { store.playEffect(FoleyEffect.SUGAR_SWAP); sparks.say("Up you get!", at - Offset(0f, u * 1.6f), Color.White) }
        "goal" -> { cheer = if (s.forCoins) "All coins found!" else "You made it!"; store.playEffect(FoleyEffect.SUGAR_WIN); haptic.performHapticFeedback(HapticFeedbackType.LongPress); for (k in 0..5) sparks.burst(r.p(-3f + k * 1.2f, 3f, 2f), listOf(Color(0xFFFFD45E), Color(0xFFFF8FB3), Color(0xFF8FDCF7))[k % 3], u * 1.6f, 12) } } }

    WorldLoop(clock, running = !finished && !club) { dt ->
        if (begun) { val old = s.coins; MetroLane.step(s, dt); if (s.coins > old) keep(purse.copy(coins = purse.coins + s.coins - old)); for (e in s.events.toList()) tell(e); s.events.clear() } else feel.idle += dt
        feel.step(s, dt, begun && s.down <= 0f)
        if (s.slide <= 0f && s.down <= 0f && s.y > .4f) feel.air += dt else feel.air = 0f
        for (k in MetroLane.near(s, 5f, 30f)) for (t in MetroLane.part(s, k).things) if (t.moves) { val z = MetroLane.place(s, t) - s.dist; if (z in 0f..9f && feel.passed != t) { feel.passed = t; store.playClip("metro_pass.wav", gain = .6f) } }
        if (clock.time - feel.kept > .25f) { feel.kept = clock.time; calm = still(s) }
        if (s.over && !finished) { finished = true; calm = still(s) }
    }
    LaunchedEffect(finished) { if (!finished) return@LaunchedEffect
        if (MetroLane.reached(s)) { delay(1000); store.recordVaultWin(game, MetroLane.score(s), if (s.forCoins) "All coins found!" else "What a run!", MetroLane.stars(s)) }
        else { store.updateVaultBestScore(game, s.dist.toInt()); delay(600); store.recordVaultLoss(game, "${grouped(s.dist.toInt())} metres", "A fine run. Look a little further ahead and you will beat it!") } }

    WorldTable(
        top = { m, _ -> Surface(m, shape = RoundedCornerShape(24.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 8.dp) { Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) { if (endless) { Text("${grouped(calm.dist.toInt())} m", fontSize = 21.sp, lineHeight = 25.sp, fontWeight = FontWeight.Black); Text("Best ${grouped(maxOf(store.statsFor(game).bestScore, calm.dist.toInt()))} m", fontSize = 14.sp, lineHeight = 17.sp, color = Look.InkSoft, fontWeight = FontWeight.Bold) } else { val have = if (s.forCoins) calm.coins else calm.dist.toInt(); val left = maxOf(0, s.goal - have); Text(if (left == 0) "Well done!" else if (s.forCoins) (if (left == 1) "1 coin to find" else "$left coins to find") else "${grouped(left)} m to go", fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.Black, maxLines = 1); Box(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(Look.CreamDeep)) { Box(Modifier.fillMaxHeight().fillMaxWidth((have.toFloat() / s.goal).coerceIn(.04f, 1f)).clip(CircleShape).background(Look.Accent)) } } }
            Row(Modifier.clip(RoundedCornerShape(18.dp)).background(Look.Plum).padding(horizontal = 12.dp, vertical = 12.dp).semantics(mergeDescendants = true) { contentDescription = "${purse.coins} coins" }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Canvas(Modifier.size(22.dp)) { drawCoin(center, size.width * .48f) }; Text("${purse.coins}", color = Color.White, fontSize = 19.sp, lineHeight = 22.sp, fontWeight = FontWeight.Black) }
        } } },
        tools = { m, wide -> ToolGrid(m, wide, { ToolTile(it, Icons.Rounded.Face, "Runners", active = club) { store.playTap(); club = !club } }, { ToolTile(it, Icons.Rounded.Pause, "Pause", ready = !finished) { store.playTap(); clock.paused = true } }, { EndlessTool(it, store, game.id, endless, !state.dailyModeActive && !finished) }) }
    ) { _ ->
        Canvas(Modifier.fillMaxSize().semantics { contentDescription = "${calm.dist.toInt()} metres, ${calm.coins} coins. Swipe sideways to change lane, up to jump, down to slide." }
            .worldKeys(keys) { x, y -> go(if (x < 0) 2 else if (x > 0) 3 else if (y > 0) 1 else 0) }
            .pointerInput(session) { awaitEachGesture { val down = awaitFirstDown(); var from = down.position; var sent = false; val slop = 18.dp.toPx(); if (!begun) begun = true
                while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == down.id } ?: break; c.consume(); val d = c.position - from; if (d.getDistance() > if (sent) slop * 2.6f else slop) { go(if (abs(d.x) > abs(d.y)) (if (d.x < 0) 2 else 3) else if (d.y < 0) 0 else 1); sent = true; from = c.position }; if (!c.pressed) break } } }
        ) { clock.frame; room = size; val r = metroRail(size, s, feel, clock.time, night); drawMetro(r, s, feel, purse.runner, book, clock.time, night, begun, metroLook(s)) }
        SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
        Column(Modifier.align(Alignment.TopStart).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { for ((left, most, kind) in listOf(Triple(calm.magnet, 11f, MetroLane.MAGNET), Triple(calm.board, 16f, MetroLane.BOARD), Triple(calm.twice, 13f, MetroLane.TWICE))) if (left > 0f) Surface(shape = CircleShape, color = Look.Cream, contentColor = Look.Ink, shadowElevation = 4.dp) { Row(Modifier.padding(start = 5.dp, end = 13.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Canvas(Modifier.size(32.dp)) { drawMetroGift(center, size.width * .46f, kind, 0f) }; Box(Modifier.width(64.dp).height(9.dp).clip(CircleShape).background(Look.CreamDeep)) { Box(Modifier.fillMaxHeight().fillMaxWidth((left / most).coerceIn(0f, 1f)).clip(CircleShape).background(Look.Honey)) } } } }
        val words = if (!begun) (if (saved != null) "Touch to run on" else "Touch to run") else if (!endless && level <= 2 && calm.dist < 130f) "Swipe up to jump, down to slide" else null
        if (words != null && !club) WorldHint(words, Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp))
        if (club) MetroClub(purse, { club = false; store.playTap() }) { k -> when { k in purse.owned -> { keep(purse.copy(runner = k)); store.playEffect(FoleyEffect.SUGAR_POP, k % 6) }; purse.coins >= MetroLane.cost(k) -> { keep(purse.copy(coins = purse.coins - MetroLane.cost(k), runner = k, owned = purse.owned + k)); store.playEffect(FoleyEffect.SUGAR_SPECIAL) }; else -> { store.playEffect(FoleyEffect.SUGAR_NO); store.showToast("${MetroLane.cost(k) - purse.coins} more coins for ${MetroLane.Runners[k]}") } } }
        WorldPauseCard(clock)
    }
}

/** What only the picture needs: the camera, the steps and the streak of coins. */
internal class MetroFeel { var camX = 0f; var camY = 0f; var lean = 0f; var shake = 0f; var phase = 0f; var lastCoin = -9f; var streak = 0; var air = 0f; var kept = -9f; var idle = 0f; var passed: MetroThing? = null
    fun step(s: MetroState, dt: Float, runs: Boolean) { camX += (s.x * .62f - camX) * .16f; camY += (s.y * .55f - camY) * .09f; lean *= .88f; shake *= .88f; if (runs) phase = (phase + dt * (1.15f + s.speed * .058f)) % 1f } }
private fun metroRail(size: Size, s: MetroState, feel: MetroFeel, t: Float, night: Boolean) = Rail(size.width, size.height, feel.camX + feel.shake * .10f * sin(t * 80f), 3.9f + feel.camY, t, if (night) Color(0xFF3A3A66) else metroLook(s).haze, sin(s.dist * .006f) * .8f)
internal fun metroLook(s: MetroState) = MetroLooks[(if (s.endless) (s.dist / 520f).toInt() else (s.level - 1) / 2) % MetroLooks.size]

@Composable
private fun BoxScope.MetroClub(p: MetroPurse, close: () -> Unit, pick: (Int) -> Unit) = Surface(onClick = close, modifier = Modifier.matchParentSize(), color = Color(0xFF1C0F26).copy(alpha = .30f)) { Box(contentAlignment = Alignment.Center) {
    Surface(onClick = {}, modifier = Modifier.padding(12.dp).widthIn(max = 430.dp), shape = RoundedCornerShape(28.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 12.dp) { Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Text("Who shall run?", Modifier.weight(1f).padding(start = 4.dp), fontSize = 20.sp, fontWeight = FontWeight.Black); LookIcon(Icons.Rounded.Close, "Close", plain = true, onClick = close) }
        for (r in 0..1) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (c in 0..2) { val k = r * 3 + c; val have = k in p.owned; val on = k == p.runner
            Surface(onClick = { pick(k) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(18.dp), color = if (on) Color(0xFFFFD45E) else Look.CreamDeep, contentColor = if (on) Color(0xFF3F1B45) else Look.Ink) { Column(Modifier.padding(vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(Modifier.size(82.dp)) { shade(Offset(size.width / 2, size.height * .95f), size.width * .26f, size.width * .07f); drawMetroKid(Offset(size.width / 2, size.height * .95f), size.height * .86f, MetroKids[k], .1f * k, 5) }; Text(MetroLane.Runners[k], fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold)
                if (have) Text(if (on) "Running" else "Yours", fontSize = 13.sp, lineHeight = 17.sp, color = if (on) Color(0xFF6A3B12) else Look.InkSoft) else Row(verticalAlignment = Alignment.CenterVertically) { Canvas(Modifier.size(15.dp)) { drawCoin(center, size.width * .48f) }; Text(" ${MetroLane.cost(k)}", fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Black) } } } } }
    } } } }

// ==================== DRAWING ====================

private fun DrawScope.drawMetro(r: Rail, s: MetroState, feel: MetroFeel, runner: Int, book: SpriteBook, t: Float, night: Boolean, begun: Boolean, look: MetroLook) {
    val w = size.width; val h = size.height; val far = 92f
    // Sky with sun, hills and slow clouds.
    val edge = r.p(0f, 0f, far); drawRect(Brush.verticalGradient(if (night) listOf(Color(0xFF1B1D45), Color(0xFF4A3F74)) else listOf(look.sky, look.low), 0f, edge.y)); val sun = Offset(w * .22f - r.camX * 6f, h * .10f); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .8f), Color(0xFFFFF0B0).copy(alpha = .28f), Color.Transparent), sun, h * .12f), h * .12f, sun); drawCircle(if (night) Color(0xFFF3EEDD) else Color(0xFFFFF8D8), h * .028f, sun)
    if (night) for (n in 0..26) drawCircle(Color.White, 1.2f + n % 3, Offset((n * 137 % 101) / 101f * w, (n * 71 % 53) / 53f * edge.y * .8f), .5f + .4f * wave(t * .3f + n)) else for (n in 0..3) puffyCloud(Offset(((n * .31f + t * .006f + s.dist * .00008f) % 1.3f - .15f) * w, h * (.05f + n % 3 * .045f)), h * (.030f + n % 2 * .014f), .85f)
    val hill = if (night) Color(0xFF3A3A66) else look.haze; for (n in -1..5) { val x = (n * .24f + .05f) * w - r.camX * 9f - (s.dist * .02f % 1f) * 0f; val z = w * (.17f + (n + 7) % 3 * .035f); if (look.kind == 2) continue; drawOval(hill.dim(.07f + (n + 7) % 2 * .035f), Offset(x - z, edge.y - z * .40f), Size(z * 2, z)) }
    if (look.kind == 2) { drawRect(Brush.verticalGradient(listOf(Color(0xFF7FD3E8), Color(0xFFBFEFF0)), edge.y - h * .035f, edge.y), Offset(0f, edge.y - h * .035f), Size(w, h * .04f)) }
    // The ground in strips that bend into the distance.
    val grass = if (night) look.side.dim(.25f) else look.side; drawRect(r.fog(grass, far), Offset(0f, edge.y - 1f), Size(w, h - edge.y + 1f))
    val step = 4f; val z0 = floor((s.dist - r.back) / step) * step - s.dist; var z = z0 + step * 24; while (z >= z0 - .1f) { val a = maxOf(z, -r.back + .95f); val b = z + step; if (b > a) { val even = ((z + s.dist) / step + .5f).toInt() % 2 == 0; val side = r.fog(if (even) grass else grass.dim(.05f), z); patch(r.p(-40f, 0f, a), r.p(40f, 0f, a), r.p(40f, 0f, b), r.p(-40f, 0f, b), side, 0f); patch(r.p(-3.6f, .02f, a), r.p(3.6f, .02f, a), r.p(3.6f, .02f, b), r.p(-3.6f, .02f, b), r.fog(look.bed, z), 0f)
        if (z < 60f) for (j in 0..5) { val q = z + j * step / 6f; if (q > -r.back + 1f) for (l in -1..1) { val x = l * MetroLane.WIDE; patch(r.p(x - .92f, .03f, q), r.p(x + .92f, .03f, q), r.p(x + .92f, .03f, q + .24f), r.p(x - .92f, .03f, q + .24f), r.fog(Color(0xFF8A6550), q), 0f) } }; if (z < 24f) for (j in 0..7) { val n = ((z + s.dist) * 3 + j * 17).toInt(); val far = a + (n % 9) * .4f; val q = r.p((n * 37 % 71) / 10f - 3.5f, .03f, far); val g = r.s(far) * (.035f + n % 4 * .008f); drawOval(look.bed.dim(if (n % 2 == 0) .18f else .08f), q - Offset(g, g * .5f), Size(g * 2f, g)); drawOval(look.bed.warm(.25f), q - Offset(g * .8f, g * .55f), Size(g * 1.2f, g * .5f)) } }; z -= step }
    for (l in -1..1) for (m in intArrayOf(-1, 1)) { val x = l * MetroLane.WIDE + m * .62f; var q = -r.back + 1f; while (q < far) { val e = q + if (q < 12f) 3f else 10f; patch(r.p(x - .05f, .13f, q), r.p(x + .05f, .13f, q), r.p(x + .05f, .13f, e), r.p(x - .05f, .13f, e), r.fog(Color(0xFFE9ECF4), q), 0f); patch(r.p(x + .05f, .13f, q), r.p(x + .05f, .02f, q), r.p(x + .05f, .02f, e), r.p(x + .05f, .13f, e), r.fog(Color(0xFF7C7890), q), 0f); q = e } }
    // Both sides: walkways, houses or trees, and masts with a beam across the line.
    val first = floor((s.dist - r.back - 8f) / 8f).toInt(); for (n in first + 13 downTo first) { val q = n * 8f - s.dist; for (m in intArrayOf(-1, 1)) { drawTrackside(r, look, n, m, q, night, book) }
        for (m in intArrayOf(-1, 1)) { railBox(r, if (m < 0) -4.7f else 3.7f, if (m < 0) -3.7f else 4.7f, q, q + 8f, 0f, .34f, Color(0xFFD8CEC6), front = false, top = Color(0xFFEFE6DC)) }
        if (n % 3 == 0) { val zz = q + 1f; if (zz > -r.back + 1.4f) { for (m in intArrayOf(-1, 1)) { railBox(r, m * 4.1f - .12f, m * 4.1f + .12f, zz, zz + .25f, .3f, 7.1f, Color(0xFF5A7186)); if (night) { val l = r.p(m * 4.1f, 5.4f, zz); lampGlow(l, r.s(zz) * 2.2f, .5f) } }; railBox(r, -4.3f, 4.3f, zz, zz + .25f, 6.85f, 7.15f, Color(0xFF5A7186)); for (l in -1..1) { val a = r.p(l * 2.2f, 6.85f, zz); drawLine(r.fog(Color(0xFF5A7186), zz), a, r.p(l * 2.2f, 6.35f, zz), r.s(zz) * .07f) } } } }
    // Trains, barriers and coins: the outer lanes first, our own lane last, each from far to near.
    val view = (r.camX / MetroLane.WIDE).let { if (it > .5f) 1 else if (it < -.5f) -1 else 0 }; val order = when (view) { 0 -> intArrayOf(-1, 1, 0); 1 -> intArrayOf(-1, 0, 1); else -> intArrayOf(1, 0, -1) }; val span = MetroLane.near(s, 18f, far)
    class Item(val z: Float, val end: Float, val draw: () -> Unit)
    fun lane(l: Int): List<Item> { val all = ArrayList<Item>(); val x = l * MetroLane.WIDE; for (k in span) { val part = MetroLane.part(s, k); for (g in part.things) { if (g.lane != l) continue; val q = MetroLane.place(s, g) - s.dist; if (q > far || q + g.long < -r.back) continue; if (g.kind >= MetroLane.MAGNET && -(k + 1) in s.taken) continue
        all += Item(q, q + g.long) { when (g.kind) { MetroLane.TRAIN -> drawTrain(r, x, q, g.long, g.look, g.moves, night); MetroLane.RAMP -> drawRamp(r, x, q, g.long); MetroLane.LOW, MetroLane.HIGH, MetroLane.CRATE -> drawBarrier(r, x, q, g.kind); else -> if (q > -r.back + 1.2f) { shade(r.p(x, 0f, q), r.s(q) * .5f, r.s(q) * .12f); drawMetroGift(r.p(x, 1.15f + .12f * wave(t * .6f), q), r.s(q) * .75f, g.kind, t) } } } }
        for (c in part.coins) { if (c.lane != l || c.id in s.taken) continue; val q = c.z - s.dist; if (q > 70f || q < -r.back + 1.5f) continue; all += Item(q - .01f, q) { val u = r.s(q); if (c.y < 1.2f && q < 40f) shade(r.p(x, .03f, q), u * .24f, u * .06f, .22f); val turn = ((t * 1.4f + c.z * .06f) * 6f).toInt() % 6; val base = 44f; val k2 = u * .36f / base; val at = r.p(x, c.y, q); book.draw(this, "coin$turn", at - Offset(base * 1.1f * k2, base * 1.1f * k2), base * 2.2f, base * 2.2f, k2, (1f - (q - 45f) / 25f).coerceIn(0f, 1f)) { drawCoin(center, base, cos6[turn]) } } } }
        all.sortByDescending { it.z }; return all }
    val lanes = order.map { lane(it) }; for (l in lanes) for (i in l) if (i.end > .3f) i.draw()
    // The runner and his shadow.
    val feet = r.p(s.x, s.y, 0f); val u = r.s(0f); val blink = s.safe > .4f && (s.time * 7f % 1f) < .35f; shade(r.p(s.x, s.ground + .04f, 0f) + Offset(u * .08f, 0f), u * (.50f - (s.y - s.ground) * .10f).coerceAtLeast(.2f), u * .13f, .34f)
    val kid = MetroKids[runner]; val pose = if (!begun) 5 else if (s.down > 0f) 4 else if (s.slide > 0f && s.y < s.ground + .3f) 2 else if (s.y > s.ground + .12f) 1 else if (s.board > 0f) 3 else 0
    if (s.board > 0f && s.down <= 0f) { val c = feet + Offset(0f, -u * .04f + wave(t * .8f) * u * .02f); drawOval(Color(0xFF8AF0F2), c - Offset(u * .75f, u * .02f), Size(u * 1.5f, u * .24f), .5f); drawRoundRect(Color(0xFF1D6E8E), c - Offset(u * .68f, u * .06f), Size(u * 1.36f, u * .19f), androidx.compose.ui.geometry.CornerRadius(u * .1f)); drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF8AF0F2), Color(0xFF2EB8D8)), c.x - u * .68f, c.x + u * .68f), c - Offset(u * .68f, u * .13f), Size(u * 1.36f, u * .18f), androidx.compose.ui.geometry.CornerRadius(u * .09f)) }
    if (!blink) drawMetroKid(feet - Offset(0f, if (s.board > 0f && s.down <= 0f) u * .10f else 0f), u * 1.78f, kid, if (begun) feel.phase else feel.idle * .8f, pose, feel.lean * 1.4f)
    if (s.down > 0f) for (n in 0..3) { val a = (t * .8f + n / 4f) * 2 * PI.toFloat(); star(feet + Offset(kotlin.math.cos(a) * u * .55f, -u * 1.45f + sin(a) * u * .16f), u * .13f, Color(0xFFFFE27A)) }
    if (s.magnet > 0f) { drawMetroGift(feet + Offset(u * .75f, -u * 1.3f + wave(t * .7f) * u * .05f), u * .26f, MetroLane.MAGNET, t) }
    if (pose == 2) for (n in 0..4) drawCircle(Color.White, u * (.10f + n * .02f), feet + Offset((n - 2) * u * .22f + wave(t * 3f + n * .3f) * u * .05f, u * .05f), .35f)
    for (l in lanes) for (i in l) if (i.end <= .3f) i.draw()
    // Speed lines at the edges and the night.
    if (s.speed > 12f && s.down <= 0f) for (n in 0..7) { val q = (t * 1.6f + n * .37f) % 1f; val m = if (n % 2 == 0) -1 else 1; val y = h * (.30f + (n * 29 % 50) / 100f); val x = w / 2 + m * w * (.34f + q * .2f); drawLine(Color.White, Offset(x, y), Offset(x + m * w * .05f, y + h * .012f), 2f + n % 3, alpha = .22f * (1f - q)) }
    if (night) { drawRect(Color(0xFF15123A).copy(alpha = .28f)); lampGlow(feet - Offset(0f, u), u * 3f, .40f); for (l in lanes) for (i in l) { /* the lights of the trains shine by themselves */ } }
}
private val cos6 = floatArrayOf(1f, .86f, .5f, .14f, -.5f, -.86f)

// ==================== COVER AND GUIDE ====================

private fun DrawScope.metroScene(x: Float, y: Float, dist: Float, t: Float, pose: Int, kid: Int, sparse: Boolean, things: DrawScope.(Rail) -> Unit, after: DrawScope.(Rail, Offset) -> Unit = { _, _ -> }) { val r = Rail(size.width, size.height, x * .5f, 3.7f, t, Color(0xFFCFE8F3), 0f); val look = MetroLooks[0]; val edge = r.p(0f, 0f, 80f); if (!sparse) { drawRect(Brush.verticalGradient(listOf(look.sky, look.low), 0f, edge.y)); puffyCloud(Offset(size.width * .22f, size.height * .12f), size.height * .05f, .9f); puffyCloud(Offset(size.width * .82f, size.height * .08f), size.height * .04f, .8f) }; drawRect(Brush.verticalGradient(listOf(Color(0xFFC9E6B4), Color(0xFF9DD070)), edge.y, size.height), Offset(0f, edge.y), Size(size.width, size.height)); var z = 72f; while (z > -r.back) { val a = maxOf(z, -r.back + 1f); patch(r.p(-3.6f, 0f, a), r.p(3.6f, 0f, a), r.p(3.6f, 0f, z + 6f), r.p(-3.6f, 0f, z + 6f), r.fog(look.bed, z), 0f); z -= 6f }
    var q = 40f - dist % 1.4f; while (q > -r.back + 1f) { for (l in -1..1) patch(r.p(l * 2.2f - .9f, .02f, q), r.p(l * 2.2f + .9f, .02f, q), r.p(l * 2.2f + .9f, .02f, q + .3f), r.p(l * 2.2f - .9f, .02f, q + .3f), r.fog(Color(0xFF8A6550), q), 0f); q -= 1.4f }; for (l in -1..1) for (m in intArrayOf(-1, 1)) { val rx = l * 2.2f + m * .6f; patch(r.p(rx - .06f, .1f, -r.back + 1f), r.p(rx + .06f, .1f, -r.back + 1f), r.p(rx + .06f, .1f, 10f), r.p(rx - .06f, .1f, 10f), Color(0xFFE9ECF4), 0f); patch(r.p(rx - .06f, .1f, 10f), r.p(rx + .06f, .1f, 10f), r.p(rx + .06f, .1f, 60f), r.p(rx - .06f, .1f, 60f), Color(0xFFDDE6EE), 0f) }
    for (n in 5 downTo 0) for (m in intArrayOf(-1, 1)) { val z = n * 7f + 2f - dist * .6f % 7f; val b = r.p(m * 6.2f, 0f, z); drawTree(b, r.s(z) * 4.2f, (n + (dist * .6f / 7f).toInt() + (if (m > 0) 2 else 0)) % 4) }
    things(r); val feet = r.p(x, y, 0f); val u = r.s(0f); shade(r.p(x, .03f, 0f), u * .5f, u * .13f, .32f); drawMetroKid(feet, u * 1.78f, MetroKids[kid], t * 1.7f % 1f, pose); after(r, feet) }

internal fun DrawScope.drawMetroCover(@Suppress("UNUSED_PARAMETER") ink: TextMeasurer) {
    val z = minOf(size.width * .9f, size.height * .9f); val o = Offset((size.width - z) / 2, (size.height - z) / 2); val inner = Size(z, z)
    val path = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(androidx.compose.ui.geometry.Rect(o, inner), androidx.compose.ui.geometry.CornerRadius(z * .14f))) }
    drawContext.canvas.save(); drawContext.canvas.clipPath(path); drawContext.canvas.translate(o.x, o.y); val old = drawContext.size; drawContext.size = inner
    metroScene(0f, .9f, 0f, .2f, 1, 0, false, { r -> for (m in intArrayOf(-1, 1)) for (n in 3 downTo 0) railBox(r, if (m < 0) -10f else 5.2f, if (m < 0) -5.2f else 10f, n * 9f - 4f, n * 9f + 4f, 0f, 7f + (n + m) % 2 * 2f, MetroLooks[0].walls[(n * 2 + m + 5) % 5]); drawTrain(r, -2.2f, 3.5f, 14f, 1, true, false); drawTrain(r, 2.2f, 9f, 14f, 0, false, false); drawBarrier(r, 0f, 1.4f, MetroLane.LOW) })
    val r = Rail(z, z, 0f, 3.7f, 0f, Color.White, 0f); for ((n, y) in listOf(3.2f, 3.6f, 3.2f).withIndex()) drawCoin(r.p(-.95f + n * .95f, y + .25f, 0f), r.s(0f) * .27f, if (n == 1) 1f else .7f)
    drawContext.size = old; drawContext.canvas.restore()
}
internal val MetroLaneGuide = pausing(listOf(
    GuidePage("Swipe to change lane", "Run on three tracks. Swipe left or right to keep out of the way of trains.", 4f) { t, _ -> val a = soft(t, .9f, 1.3f) - soft(t, 2.7f, 3.1f); val q = (4f - t) * 8f; metroScene(a * 2.2f, 0f, t * 9f, t, 0, 0, false, { r -> for (m in intArrayOf(-1, 1)) for (n in 3 downTo 0) railBox(r, if (m < 0) -10f else 5.2f, if (m < 0) -5.2f else 10f, n * 12f - t * 4f % 12f, n * 12f + 10f - t * 4f % 12f, 0f, 7f, MetroLooks[0].walls[(n + m + 2) % 5]); val z = 16f - t * 8f; if (z + 14f > -5f) drawTrain(r, 0f, z, 14f, 0, true, false) }) { _, feet -> val h = size.height; drawFinger(Offset(size.width * (.40f + .22f * (soft(t, .7f, 1.2f) - soft(t, 2.5f, 3f))), maxOf(feet.y, h * .84f)), h * .13f, 1f, t in .6f..1.3f || t in 2.4f..3.1f) } },
    GuidePage("Jump and slide", "Swipe up to jump over the low barriers, and down to slide under the blue signs.", 4f) { t, _ -> val j = sin((soft(t, .8f, 1.6f)) * PI.toFloat()) * 1.8f; val slides = t in 2.5f..3.3f; metroScene(0f, j, t * 9f, t, if (j > .15f) 1 else if (slides) 2 else 0, 1, false, { r -> val z1 = (1.2f - t) * 9f; val z2 = (2.9f - t) * 9f; for ((z, k) in listOf(z2 to MetroLane.HIGH, z1 to MetroLane.LOW)) if (z > 0f && z < 40f) drawBarrier(r, 0f, z, k) }) { r, _ -> val z1 = (1.2f - t) * 9f; val z2 = (2.9f - t) * 9f; if (z1 in -4.5f..0f) drawBarrier(r, 0f, z1, MetroLane.LOW); if (z2 in -4.5f..0f) drawBarrier(r, 0f, z2, MetroLane.HIGH); val h = size.height; val a = soft(t, .6f, .95f); val b = soft(t, 2.3f, 2.6f); drawFinger(Offset(size.width * .76f, h * (.76f - .14f * a + .20f * b)), h * .13f, 1f, t in .5f..1f || t in 2.2f..2.7f) } },
    GuidePage("Up the ramp", "A ramp takes you onto the roof of a train. Coins are waiting there.", 4f) { t, _ -> val z = 12f - t * 7f; val y = ((-z) / 4f).coerceIn(0f, 1f) * MetroLane.ROOF * (1f - soft(t, 3.7f, 4f)); metroScene(0f, y, t * 7f, t, 0, 3, false, { r -> drawTrain(r, 0f, z + 4f, 14f, 2, false, false); drawRamp(r, 0f, z, 4f); for (n in 5 downTo 0) { val c = z + 5f + n * 1.8f; if (c > .2f) drawCoin(r.p(0f, MetroLane.ROOF + .9f, c), r.s(c) * .30f, abs(wave(t + n * .1f))) } }) },
    GuidePage("Magnet, board and star", "The magnet draws in coins, the star doubles them, and the board saves you from one bump.", 4f) { t, _ -> val u = minOf(size.width / 7.5f, size.height / 4.4f); val c = Offset(size.width / 2, size.height * .40f); for ((n, k) in listOf(MetroLane.MAGNET, MetroLane.BOARD, MetroLane.TWICE).withIndex()) { val a = c + Offset((n - 1) * u * 2.3f, wave(t * .4f + n * .2f) * u * .12f); shade(Offset(a.x, size.height * .72f), u * .7f, u * .16f, .16f); drawMetroGift(a, u * 1.15f, k, t) }; for (n in 0..4) { val q = (t * .7f + n / 5f) % 1f; val a = c + Offset(-u * 2.3f, 0f); val g = n * 1.4f + 3.4f; drawCoin(a + Offset(kotlin.math.cos(g), sin(g)) * (u * 1.9f * (1 - q) + u * .4f), u * .22f * (1f - q * .4f), abs(wave(t + n * .2f))) } }
))
