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
import androidx.compose.material3.Icon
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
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
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun BastionGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { BastionScreen(game, state, store, endless) }
}

/**
 * Where the map lies on screen. Upright the road runs down the screen; with more width than height the map is turned so that it runs
 * across, from left to right. Grass and forest fill whatever is left round the map.
 */
internal class BastionView(val size: Size) {
    val down = size.height >= size.width * .95f
    private val cols = if (down) 7 else 11; private val rows = if (down) 11 else 7
    val u = minOf(size.width / cols, size.height / (rows + .35f))
    val o = Offset((size.width - u * cols) / 2f, (size.height - u * rows) / 2f + u * .12f)
    /** Map place (x across the map, y along it) to screen. */
    fun at(x: Float, y: Float) = if (down) o + Offset(x * u, y * u) else o + Offset(y * u, x * u)
    fun at(p: Pair<Float, Float>) = at(p.first, p.second)
    fun map(p: Offset): Pair<Float, Float> { val q = (p - o) / u; return if (down) q.x to q.y else q.y to q.x }
}

@Composable
private fun BastionScreen(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<BastionState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && !it.lost && !Bastion.won(it) }
    val s = remember(session) { saved?.let { Bastion.photo(it) } ?: Bastion.new(level, Random.nextInt(1, 1_000_000), endless) }
    var calm by remember(session) { mutableStateOf(Bastion.photo(s)) }; var finished by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var pick by remember(session) { mutableStateOf(-1) }; var aiming by remember(session) { mutableStateOf(false) }; var fast by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { calm }

    val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val book = rememberSpriteBook(session); val clock = rememberWorldClock(session); val night = Look.dark; val feel = remember(session) { BastionFeel() }
    var room by remember { mutableStateOf(Size(1f, 1f)) }; fun view() = BastionView(room)
    fun shot() { calm = Bastion.photo(s) }
    fun rarely(what: String, gap: Float, act: () -> Unit) { if (clock.time - (feel.last[what] ?: -9f) >= gap) { feel.last[what] = clock.time; act() } }
    fun tell(e: BastionEvent) { val v = view(); val u = v.u; val at = v.at(e.x, e.y); when (e.kind) {
        "build" -> { store.playClip("farm_build.wav"); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); sparks.burst(at, Color(0xFFD9C9A8), u * .8f, 12); feel.built[e.x to e.y] = clock.time }
        "upgrade" -> { store.playClip("farm_build.wav", 3); store.playEffect(FoleyEffect.SUGAR_SPECIAL); sparks.burst(at - Offset(0f, u * .5f), Color(0xFFFFD45E), u, 14); feel.built[e.x to e.y] = clock.time }
        "sell" -> { store.playClip("coins_in.wav"); sparks.say("+${e.n}", at, Color(0xFFFFE27A)); sparks.burst(at, Color(0xFFD9C9A8), u * .8f, 10) }
        "fire" -> when (e.n) { Bastion.ARROW -> rarely("arrow", .09f) { store.playClip("bastion_arrow.wav", (0..3).random(), .40f) }; Bastion.CANNON -> rarely("cannon", .12f) { store.playClip("bastion_cannon.wav", (0..2).random(), .50f) }; Bastion.FROST -> rarely("frost", .12f) { store.playClip("bastion_frost.wav", (0..4).random(), .35f) }; else -> rarely("mortar", .2f) { store.playClip("bastion_mortar.wav", (0..2).random(), .5f) } }
        "zap" -> { feel.zap(e.path, clock.time); rarely("zap", .1f) { store.playClip("bastion_zap.wav", (0..3).random(), .38f) } }
        "hit" -> { if (e.n == Bastion.FROST) sparks.burst(at, Color(0xFFBFF4FF), u * .5f, 4) else rarely("hit", .05f) { sparks.burst(at, Color(0xFFE9D8C8), u * .4f, 3) } }
        "boom" -> { feel.boom(e.x, e.y, if (e.n == Bastion.MORTAR) 1.3f else .9f, clock.time); rarely("boom", .08f) { store.playClip("castle_boom.wav", (0..4).random(), if (e.n == Bastion.MORTAR) .55f else .35f) } }
        "gone" -> { feel.gone(e.x, e.y, e.n, clock.time); rarely("gone", .06f) { store.playEffect(FoleyEffect.SUGAR_POP, minOf(7, e.n + 1)) }; rarely("coin", .25f) { sparks.fly(at, Offset(room.width * .2f, -20f), .5f, 0f, .2f) { q, _ -> drawCoin(q, u * .13f) } }
            if (e.n == Bastion.TROLL) { cheer = "The troll is beaten!"; feel.cheerAt = clock.time; haptic.performHapticFeedback(HapticFeedbackType.LongPress); for (k in 0..2) sparks.burst(at, listOf(Color(0xFFFFE27A), Color.White, Color(0xFFFF9CC0))[k], u * 1.4f, 10) } }
        "leak" -> { feel.shake = clock.time; store.playEffect(FoleyEffect.CUSHION_THUD); haptic.performHapticFeedback(HapticFeedbackType.LongPress); sparks.say("-${e.n}", at - Offset(0f, u * .8f), Color(0xFFFF8A7A), true) }
        "wave" -> { cheer = if (endless) "Wave ${e.n}" else if (e.n == s.waves) "Last wave!" else "Wave ${e.n} of ${s.waves}"; feel.cheerAt = clock.time; store.playClip("crowd_horn.wav", gain = .45f); if (endless) store.updateVaultBestScore(game, e.n - 1) }
        "boss" -> { cheer = "A troll is coming!"; feel.cheerAt = clock.time; store.playClip("crowd_horn.wav", -5, .6f) }
        "bonus" -> sparks.say("+${e.n} gold", Offset(room.width / 2, room.height * .2f), Color(0xFFFFE27A))
        "early" -> sparks.say("+${e.n} for hurrying", Offset(room.width / 2, room.height * .25f), Color(0xFFFFE27A))
        "call" -> { store.playClip("bastion_comet.wav", gain = .5f); feel.comet = clock.time }
        "blow" -> { feel.boom(e.x, e.y, 2.1f, clock.time); store.playClip("castle_boom.wav", -3, .7f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); sparks.burst(at, Color(0xFFFFB25E), u * 1.5f, 18); sparks.burst(at, Color(0xFFFFF0B0), u, 10) } } }

    WorldLoop(clock, running = !finished) { dt ->
        for (n in 0 until if (fast) 2 else 1) Bastion.step(s, dt); for (e in s.events.toList()) tell(e); s.events.clear(); if (cheer != null && clock.time - feel.cheerAt > 1.7f && !finished) cheer = null
        rarely("photo", .2f) { shot() }
        if (!finished && (s.lost || Bastion.won(s))) { finished = true; shot(); pick = -1; aiming = false
            if (!s.lost) { cheer = "The castle holds!"; store.playEffect(FoleyEffect.SUGAR_WIN); haptic.performHapticFeedback(HapticFeedbackType.LongPress); val v = view(); for (k in 0..7) sparks.burst(v.at(.5f + k % 7, 1f + k * 1.2f), listOf(Color(0xFFFFD45E), Color(0xFFFF8FB3), Color(0xFF8FDCF7))[k % 3], v.u * 1.6f, 12) } }
    }
    LaunchedEffect(finished) { if (!finished) return@LaunchedEffect
        if (!s.lost) { delay(1100); store.recordVaultWin(game, 100 + s.score + s.hearts * 10, "The castle holds!", Bastion.stars(s)) }
        else { store.updateVaultBestScore(game, if (endless) s.wave - 1 else 0); delay(700); store.recordVaultLoss(game, if (endless) "${s.wave - 1} waves held" else "They got through", "Build near the first bends, and upgrade before you build far away.") } }

    val gold = calm.gold; val canCall = !finished && (calm.wave == 0 || (calm.spawns.isEmpty() && (endless || calm.wave < calm.waves)))
    WorldTable(side = 290.dp,
        top = { m, wide -> Surface(m, shape = RoundedCornerShape(24.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 8.dp) { Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.clip(RoundedCornerShape(18.dp)).background(Look.Plum).padding(start = 8.dp, end = 12.dp, top = 7.dp, bottom = 7.dp).semantics(mergeDescendants = true) { contentDescription = "$gold gold" }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Canvas(Modifier.size(28.dp)) { drawCoin(center, size.width * .42f) }; Text("$gold", Modifier.widthIn(min = 40.dp), color = Color.White, fontSize = 21.sp, lineHeight = 25.sp, fontWeight = FontWeight.Black, maxLines = 1) }
            Row(Modifier.semantics(mergeDescendants = true) { contentDescription = "${calm.hearts} hearts left" }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) { Icon(Icons.Rounded.Favorite, null, Modifier.size(24.dp), tint = Color(0xFFE0455A)); Text("${calm.hearts}", fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.Black, maxLines = 1) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                // Beside the board the card is narrow: there the wave shows as a small word over its number.
                if (wide) { Text("Wave", fontSize = 12.sp, lineHeight = 14.sp, color = Look.InkSoft, fontWeight = FontWeight.Bold, maxLines = 1); Text(if (endless) "${calm.wave}" else "${calm.wave}/${calm.waves}", fontSize = 18.sp, lineHeight = 21.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false) }
                else if (endless) { Text(if (calm.wave == 0) "Ready" else "Wave ${calm.wave}", fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.Black, maxLines = 1); Text("Best ${maxOf(store.statsFor(game).bestScore, calm.wave - 1)}", fontSize = 13.sp, lineHeight = 16.sp, color = Look.InkSoft, fontWeight = FontWeight.Bold, maxLines = 1) }
                else { Text(if (calm.wave == 0) "${calm.waves} waves" else "Wave ${calm.wave} of ${calm.waves}", fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Black, maxLines = 1); GoalBar(Bastion.part(calm)) } }
            LookIcon(Icons.Rounded.Pause, "Pause", plain = true) { store.playTap(); clock.paused = true }
        } } },
        tools = { m, wide -> val wait = calm.hero.coerceAtLeast(0f).toInt()
            ToolGrid(m, wide,
                { ToolTile(it, Icons.Rounded.Whatshot, if (wait > 0) "Comet ${wait}s" else "Comet", active = aiming, ready = !finished && calm.hero <= 0f && calm.wave > 0) { store.playTap(); aiming = !aiming; pick = -1 } },
                { ToolTile(it, if (calm.wave == 0) Icons.Rounded.PlayArrow else Icons.Rounded.SkipNext, if (calm.wave == 0) "Start" else "Next wave", ready = canCall) { if (Bastion.call(s)) { store.playTap(); shot() } } },
                { ToolTile(it, Icons.Rounded.FastForward, "Faster", active = fast, ready = !finished) { store.playTap(); fast = !fast } },
                { EndlessTool(it, store, game.id, endless, !state.dailyModeActive && !finished) })
        }
    ) { _ ->
        val dens = LocalDensity.current
        fun touch(p: Offset) { if (finished) return; val v = view(); val (x, y) = v.map(p)
            if (aiming) { if (Bastion.strike(s, x, y)) { aiming = false; shot() }; return }
            val m = Bastion.map(s); val near = m.pads.indices.minByOrNull { val q = m.pads[it]; (q.first - x) * (q.first - x) + (q.second - y) * (q.second - y) }
            val hit = near?.takeIf { val q = m.pads[it]; abs(q.first - x) < .62f && abs(q.second - y + .15f) < .75f }
            if (hit == null || hit == pick) pick = -1 else { pick = hit; store.playTap() } }
        Canvas(Modifier.fillMaxSize().semantics { contentDescription = "The map. ${calm.foes.size} creatures on the road, ${calm.towers.size} towers, ${calm.hearts} hearts left." }
            .pointerInput(session) { awaitEachGesture { val d = awaitFirstDown(); d.consume(); var up = d.position; while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == d.id } ?: break; c.consume(); up = c.position; if (!c.pressed) break }; if ((up - d.position).getDistance() < 40f * dens.density) touch(up) } }
        ) { clock.frame; room = size; drawBastion(BastionView(size), s, feel, book, clock.time, night, pick, aiming) }
        SparkLayer(sparks, Modifier.fillMaxSize()); Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
        // The little menu beside a chosen build place.
        if (pick >= 0 && !finished) { val v = view(); val place = v.at(Bastion.pad(s, pick)); var card by remember { mutableStateOf(IntSize(0, 0)) }; val t = Bastion.towerAt(s, pick); val gap = v.u * .75f
            Surface(Modifier.onSizeChanged { card = it }.offset { val x = (place.x - card.width / 2f).coerceIn(8f, (room.width - card.width - 8f).coerceAtLeast(8f)); val above = place.y - gap - card.height; val y = if (above > 8f) above else (place.y + gap * .7f).coerceAtMost(room.height - card.height - 8f); IntOffset(x.roundToInt(), y.roundToInt()) },
                shape = RoundedCornerShape(20.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 12.dp) {
                if (t == null) Row(Modifier.padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) { for (k in Bastion.owned(s)) { val can = gold >= Bastion.cost(k)
                    Surface(onClick = { if (Bastion.build(s, pick, k)) { pick = -1; shot() } else { store.playEffect(FoleyEffect.SUGAR_NO); store.showToast("${Bastion.cost(k) - s.gold} more gold for this one") } }, modifier = Modifier.width(56.dp).semantics { contentDescription = "${Bastion.Names[k]}, ${Bastion.cost(k)} gold. ${Bastion.Says[k]}" }, shape = RoundedCornerShape(14.dp), color = if (can) Look.CreamDeep else Look.Cream) {
                        Column(Modifier.padding(vertical = 3.dp), horizontalAlignment = Alignment.CenterHorizontally) { Canvas(Modifier.size(50.dp, 52.dp)) { drawBastionTower(Offset(size.width / 2, size.height * .92f), size.width * .86f, k, 1, 0f, 9f, 0f); if (!can) drawRect(Look.Cream.copy(alpha = .55f)) }
                            Text("${Bastion.cost(k)}", fontSize = 14.sp, lineHeight = 16.sp, fontWeight = FontWeight.Black, color = if (can) Look.Ink else Look.InkSoft, maxLines = 1) } } } }
                else Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${Bastion.Names[t.kind]} · level ${t.level}", fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Black, maxLines = 1)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { val up = Bastion.upCost(t)
                        if (t.level < 3) Surface(onClick = { if (Bastion.upgrade(s, pick)) { pick = -1; shot() } else { store.playEffect(FoleyEffect.SUGAR_NO); store.showToast("${up - s.gold} more gold to make it stronger") } }, shape = RoundedCornerShape(14.dp), color = if (gold >= up) Look.Plum else Look.CreamDeep, contentColor = if (gold >= up) Color.White else Look.InkSoft, modifier = Modifier.heightIn(min = 44.dp)) {
                            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Icon(Icons.Rounded.ArrowUpward, null, Modifier.size(20.dp)); Text("Stronger $up", fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Black, maxLines = 1) } }
                        else Text("Strongest", Modifier.padding(horizontal = 6.dp, vertical = 10.dp), fontSize = 15.sp, color = Look.InkSoft, fontWeight = FontWeight.Bold)
                        Surface(onClick = { if (Bastion.sell(s, pick)) { pick = -1; shot() } }, shape = RoundedCornerShape(14.dp), color = Look.CreamDeep, modifier = Modifier.heightIn(min = 44.dp)) {
                            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Canvas(Modifier.size(18.dp)) { drawCoin(center, size.width * .45f) }; Text("Sell ${Bastion.refund(t)}", fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Black, maxLines = 1) } } } } } }
        val words = if (finished) null else if (aiming) "Tap the road where the comet should fall" else if (calm.wave == 0 && calm.towers.isEmpty() && pick < 0) "Tap a stone place to build a tower" else if (calm.wave == 0 && pick < 0) "Press Start when you are ready" else null
        if (words != null) WorldHint(words, Modifier.align(Alignment.BottomCenter).padding(12.dp))
        WorldPauseCard(clock)
    }
}

private class BastionPuff(val x: Float, val y: Float, val n: Int, val k: Float, val at: Float)
private class BastionBolt(val path: List<Float>, val at: Float)
/** What only the picture needs: explosions, sparks of lightning, creatures leaving, new towers settling. */
internal class BastionFeel { val last = HashMap<String, Float>(); var cheerAt = -9f; var shake = -9f; var comet = -9f; val built = HashMap<Pair<Float, Float>, Float>()
    private val booms = ArrayDeque<BastionPuff>(); private val gones = ArrayDeque<BastionPuff>(); private val bolts = ArrayDeque<BastionBolt>()
    fun boom(x: Float, y: Float, k: Float, t: Float) { booms.addLast(BastionPuff(x, y, 0, k, t)); if (booms.size > 16) booms.removeFirst() }
    fun gone(x: Float, y: Float, n: Int, t: Float) { gones.addLast(BastionPuff(x, y, n, 1f, t)); if (gones.size > 24) gones.removeFirst() }
    fun zap(path: List<Float>, t: Float) { bolts.addLast(BastionBolt(path, t)); if (bolts.size > 10) bolts.removeFirst() }
    fun DrawScope.effects(v: BastionView, t: Float) { val u = v.u
        for (b in booms) { val q = (t - b.at) / .55f; if (q !in 0f..1f) continue; val c = v.at(b.x, b.y); val r = u * .55f * b.k
            drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF4C0).copy(alpha = 1f - q), Color(0xFFFF9A3C).copy(alpha = (1f - q) * .8f), Color.Transparent), c, r * (.6f + q)), r * (.6f + q), c)
            drawCircle(Color.White, r * (.4f + q * 1.1f), c, alpha = (1f - q) * .5f, style = Stroke(u * .04f))
            for (k in 0..5) { val a = k * 1.05f + b.x; drawCircle(Color(0xFFE9E1D8), r * (.25f + q * .2f), c + Offset(cos(a), sin(a) * .6f) * (r * q * .9f) - Offset(0f, u * q * .3f), alpha = (1f - q) * .55f) } }
        for (g in gones) { val q = (t - g.at) / .6f; if (q !in 0f..1f) continue; val c = v.at(g.x, g.y); for (k in 0..6) { val a = k * .9f; drawCircle(Color.White, u * (.10f + q * .08f), c + Offset(cos(a), sin(a) * .7f) * (u * .35f * q) - Offset(0f, u * (.3f + q * .3f)), alpha = (1f - q) * .7f) }
            star(c - Offset(0f, u * (.5f + q * .6f)), u * .12f * (1f - q * .5f), Color(0xFFFFE27A).copy(alpha = 1f - q)) }
        for (b in bolts) { val q = (t - b.at) / .22f; if (q !in 0f..1f || b.path.size < 4) continue; val r = Random((b.at * 1000).toInt())
            val pts = ArrayList<Offset>(); for (i in 0 until b.path.size / 2) pts += v.at(b.path[i * 2], b.path[i * 2 + 1])
            val path = Path(); path.moveTo(pts[0].x, pts[0].y); for (i in 1 until pts.size) { val a = pts[i - 1]; val c = pts[i]; for (k in 1..4) { val m = a + (c - a) * (k / 4f); val j = if (k < 4) Offset((r.nextFloat() - .5f) * u * .35f, (r.nextFloat() - .5f) * u * .35f) else Offset.Zero; path.lineTo(m.x + j.x, m.y + j.y) } }
            drawPath(path, Color(0xFF9AE4FF), alpha = (1f - q) * .55f, style = Stroke(u * .12f, cap = StrokeCap.Round, join = StrokeJoin.Round)); drawPath(path, Color.White, alpha = 1f - q, style = Stroke(u * .035f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            for (p in pts.drop(1)) drawCircle(Color(0xFFE9FBFF), u * .16f * (1f - q), p, alpha = .7f) } } }

// ==================== DRAWING ====================

private class BastionLand(val grass: Color, val grass2: Color, val road: Color, val roadEdge: Color, val tree: Int)
private val BastionLands = listOf(BastionLand(Color(0xFF8CCB5E), Color(0xFF7DBF52), Color(0xFFE6C98F), Color(0xFFB8935A), 0), BastionLand(Color(0xFF9CC766), Color(0xFF8BBB58), Color(0xFFE9D3A2), Color(0xFFB59468), 2),
    BastionLand(Color(0xFF7FC27A), Color(0xFF70B66C), Color(0xFFDCC59A), Color(0xFFA88A5E), 1), BastionLand(Color(0xFFE9F1F4), Color(0xFFDDE8EE), Color(0xFFCDB89A), Color(0xFF9C8466), 1))
private fun bastionLand(s: BastionState) = BastionLands[(if (s.endless) 0 else (s.level - 1) / 6) % BastionLands.size]

private fun DrawScope.drawBastion(v: BastionView, s: BastionState, feel: BastionFeel, book: SpriteBook, t: Float, night: Boolean, pick: Int, aiming: Boolean) {
    val m = Bastion.map(s); val u = v.u; val land = bastionLand(s)
    book.draw(this, "ground${size.width.toInt()}x${size.height.toInt()}-${s.map}-${s.flip}-${BastionLands.indexOf(land)}", Offset.Zero, size.width, size.height) { drawBastionGround(v, m, land) }
    // Range of the chosen tower or place.
    if (pick >= 0) { val p = v.at(m.pads[pick]); val tw = Bastion.towerAt(s, pick); val r = if (tw != null) Bastion.range(tw.kind, tw.level) else 2.2f
        drawCircle(Color.White, r * u, p, alpha = .16f); drawCircle(Color.White, r * u, p, alpha = .7f, style = Stroke(u * .03f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(u * .12f, u * .08f), t * u * .3f)))
        drawOval(Color(0xFFFFE27A), p - Offset(u * .42f, u * .16f), Size(u * .84f, u * .32f), alpha = .55f + .2f * wave(t * 1.2f), style = Stroke(u * .05f)) }
    else if (s.wave == 0) for ((i, p) in m.pads.withIndex()) if (Bastion.towerAt(s, i) == null) drawOval(Color.White, v.at(p) - Offset(u * .36f, u * .14f), Size(u * .72f, u * .28f), alpha = .25f + .2f * wave(t * .8f + i * .1f), style = Stroke(u * .035f))
    if (aiming) { drawRect(Color(0xFF2A1650).copy(alpha = .12f)); var d = .0f; while (d < m.long) { val p = v.at(m.at(d)); drawCircle(Color(0xFFFFB25E), u * .05f, p, alpha = .5f + .3f * wave(t + d * .2f)); d += .5f } }
    // Everybody, back to front by where their feet are.
    class One(val y: Float, val draw: () -> Unit); val all = ArrayList<One>(48)
    val gate = v.at(m.gate.first, m.gate.second + .35f); all += One(gate.y) { drawBastionGate(gate, u, t, maxOf(0f, 1f - (t - feel.shake) / .5f), v.down) }
    for (tw in s.towers) { val c = v.at(m.pads[tw.pad]) + Offset(0f, u * .2f); all += One(c.y) { val since = t - (feel.built[m.pads[tw.pad]] ?: -9f); val pop = if (since < .4f) 1f + .25f * sin(since / .4f * PI.toFloat()) * (1f - since / .4f) else 1f
        val aim = if (v.down) tw.aim else 90f - tw.aim
        withTransform({ scale(1f / pop * (2f - 1f / pop), pop, c) }) { drawBastionTower(c, u, tw.kind, tw.level, aim, tw.act, t) } } }
    for (f in s.foes) { val p = Bastion.place(s, f); val c = v.at(p) + Offset(0f, u * .18f); val big = f.kind == Bastion.TROLL; val g = u * (if (big) 1.35f else if (f.kind == Bastion.KNIGHT) .86f else .78f)
        val head = m.heading(f.d); val left = if (v.down) head == 3 else head == 2
        all += One(c.y) { val n = ((f.walk * 4f).toInt() % 8 + 8) % 8; val flash = f.hurt < .08f
            val tint = if (f.slow > 0f) ColorFilter.tint(Color(0xFF8FDCF7).copy(alpha = .40f), BlendMode.SrcAtop) else null
            book.draw(this, "f${f.kind}-$n-$left-${(g * 10).toInt()}", c - Offset(g, g * 1.45f), g * 2f, g * 1.6f, tint = tint) { drawBastionFoe(Offset(g, g * 1.45f), g, f.kind, n / 8f, left) }
            if (flash) drawCircle(Color.White, g * .32f, c - Offset(0f, g * .38f), alpha = .4f)
            if (f.stun > 0f) for (k in 0..2) { val a = t * 6f + k * 2.1f; star(c - Offset(0f, g * 1.0f) + Offset(cos(a) * g * .25f, sin(a) * g * .08f), g * .07f, Color(0xFFFFE27A)) }
            if (f.hp < f.full - .05f) drawBastionBar(c - Offset(0f, g * (if (Bastion.flies(f.kind)) 1.25f else 1.05f)), g * .62f, f.hp / f.full, f.slow > 0f) } }
    all.sortBy { it.y }; for (o in all) o.draw()
    // Shots in the air.
    for (q in s.shots) { val k = (q.age / q.long).coerceIn(0f, 1f); val a = v.at(q.fx, q.fy); val b = v.at(q.tx, q.ty); val at = a + (b - a) * k
        val lift = when (q.kind) { Bastion.CANNON -> sin(k * PI.toFloat()) * u * .7f; Bastion.MORTAR -> sin(k * PI.toFloat()) * u * 2.4f; else -> 0f }
        val dir = if (lift > 0f) Offset(b.x - a.x, (b.y - a.y) - cos(k * PI.toFloat()) * u * 2f) else b - a; drawBastionShot(at, u, q.kind, dir, lift, t) }
    with(feel) { effects(v, t) }
    // The hero's comet falls out of the sky.
    if (s.blowIn >= 0f) { val k = 1f - (s.blowIn / .55f).coerceIn(0f, 1f); val goal = v.at(s.blowX, s.blowY); val from = goal + Offset(-u * 3f, -size.height * .8f); val p = from + (goal - from) * (k * k)
        drawCircle(Color(0xFF2A1650), u * .5f * k, goal, alpha = .25f); drawLine(Color(0xFFFFB25E), p, p - (goal - from) * .12f, u * .3f, StrokeCap.Round, alpha = .5f); drawLine(Color(0xFFFFF0B0), p, p - (goal - from) * .07f, u * .14f, StrokeCap.Round, alpha = .8f); ball(p, u * .22f, Color(0xFFFF8A3C)) }
    if (night) { nightVeil(); for (tw in s.towers) lampGlow(v.at(m.pads[tw.pad]) - Offset(0f, u * .4f), u * 1.1f, if (tw.kind == Bastion.FROST || tw.kind == Bastion.BOLT) .45f else .28f, if (tw.kind == Bastion.FROST) Color(0xFF9AE4FF) else if (tw.kind == Bastion.BOLT) Color(0xFFBFEFFF) else Color(0xFFFFC766)); lampGlow(gate - Offset(0f, u * .4f), u * 1.6f, .35f); with(feel) { effects(v, t) } }
}

/** Grass, the winding road, water, the stone places to build on, and woods round the edges. Painted once for each map and size. */
private fun DrawScope.drawBastionGround(v: BastionView, m: BastionMap, land: BastionLand) {
    val u = v.u; val r = Random(m.rows.hashCode()); drawRect(land.grass)
    // Soft mown stripes and tufts everywhere, beyond the map too.
    val n = (size.width / u).toInt() + 2; val k = (size.height / u).toInt() + 2
    for (i in -1..n) for (j in -1..k) { val a = Offset(v.o.x % u + i * u - u, v.o.y % u + j * u - u); if ((i + j) % 2 == 0) drawRect(land.grass2, a, Size(u, u), alpha = .55f)
        for (q in 0..3) { val p = a + Offset(r.nextFloat() * u, r.nextFloat() * u); for (s in -1..1) drawLine(land.grass.dim(.18f), p, p + Offset(s * u * .03f, -u * .07f), u * .014f, StrokeCap.Round) } }
    // Water.
    // Water: neighbouring cells join into one pond, a darker bank first, then the water, then a few ripples.
    fun wet(x: Int, y: Int) = x in 0 until m.w && y in 0 until m.h && m.cell(x, y) == 'W'
    for (pass in 0..1) { val grow = if (pass == 0) .56f else .47f; val col = if (pass == 0) Color(0xFF5FA8C8) else Color(0xFF7FCBEA)
        for (y in 0 until m.h) for (x in 0 until m.w) if (wet(x, y)) { val c = v.at(x + .5f, y + .5f); drawRoundRect(col, c - Offset(u * grow, u * grow), Size(u * grow * 2, u * grow * 2), CornerRadius(u * .32f))
            if (wet(x + 1, y)) drawRect(col, c - Offset(0f, u * grow), Size(u, u * grow * 2)); if (wet(x, y + 1)) drawRect(col, c - Offset(u * grow, 0f), Size(u * grow * 2, u))
            if (wet(x + 1, y) && wet(x, y + 1) && wet(x + 1, y + 1)) drawRect(col, c, Size(u, u)) } }
    for (y in 0 until m.h) for (x in 0 until m.w) if (wet(x, y)) { val c = v.at(x + .5f, y + .5f); drawCircle(Color(0xFFB8EBFA), u * .2f, c - Offset(u * .12f, u * .14f), alpha = .35f)
        if ((x + y) % 2 == 0) { drawLine(Color.White, c - Offset(u * .25f, u * .1f), c + Offset(u * .05f, -u * .1f), u * .03f, StrokeCap.Round, alpha = .6f); drawLine(Color.White, c + Offset(-u * .05f, u * .15f), c + Offset(u * .2f, u * .15f), u * .025f, StrokeCap.Round, alpha = .45f) } }
    // The road: a soft edge, then the sandy middle, with pebbles and wheel ruts.
    val road = Path(); for ((i, p) in m.road.withIndex()) { val q = v.at(p); if (i == 0) road.moveTo(q.x, q.y) else road.lineTo(q.x, q.y) }
    drawPath(road, Color(0xFF2A1650), alpha = .10f, style = Stroke(u * .96f, cap = StrokeCap.Round, join = StrokeJoin.Round)); withTransform({ translate(0f, -u * .03f) }) {
        drawPath(road, land.roadEdge, style = Stroke(u * .86f, cap = StrokeCap.Round, join = StrokeJoin.Round)); drawPath(road, land.road, style = Stroke(u * .72f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(road, land.road.warm(.25f), style = Stroke(u * .34f, cap = StrokeCap.Round, join = StrokeJoin.Round), alpha = .5f) }
    var d = 0f; while (d < m.long) { val p = v.at(m.at(d, (r.nextFloat() - .5f) * .55f)); drawOval(land.roadEdge.dim(.1f), p - Offset(u * .035f, u * .02f), Size(u * .07f, u * .04f), alpha = .7f); drawOval(Color.White.copy(alpha = .5f), p - Offset(u * .02f, u * .025f), Size(u * .03f, u * .015f)); d += .37f }
    // The cave mouth the creatures come out of.
    val start = v.at(m.road[1].first, -.15f); withTransform({ if (!v.down) rotate(-90f, start) }) { drawArc(Color(0xFF6B6276), 180f, 180f, true, start - Offset(u * .75f, u * .65f), Size(u * 1.5f, u * 1.3f)); drawArc(Color(0xFF231A2E), 180f, 180f, true, start - Offset(u * .48f, u * .42f), Size(u * .96f, u * .84f)); for (q in 0..4) drawRock(start + Offset(-u * .72f + q * u * .36f, u * .06f), u * (.30f + q % 2 * .1f), Color(0xFF9C94A8)) }
    // Stone places to build on.
    for (p in m.pads) { val c = v.at(p) + Offset(0f, u * .18f); shade(c + Offset(u * .04f, u * .02f), u * .42f, u * .17f, .22f); drawOval(Color(0xFF8C8478), c - Offset(u * .40f, u * .17f), Size(u * .80f, u * .34f)); drawOval(Brush.linearGradient(listOf(Color(0xFFE9E1D2), Color(0xFFB8AE9C)), c - Offset(u * .4f, u * .2f), c + Offset(u * .4f, u * .1f)), c - Offset(u * .37f, u * .2f), Size(u * .74f, u * .3f))
        for (q in 0..5) { val a = q * 1.047f; drawLine(Color(0xFF9C9282), c - Offset(0f, u * .05f), c - Offset(0f, u * .05f) + Offset(cos(a) * u * .36f, sin(a) * u * .14f), u * .012f, alpha = .6f) } }
    // Trees, rocks and flowers on the free grass, and woods round the edges of the map.
    val things = ArrayList<Triple<Offset, Float, Int>>()
    for (y in 0 until m.h) for (x in 0 until m.w) { val c = m.cell(x, y); if (c != '.') continue; val nearRoad = (-1..1).any { a -> (-1..1).any { b -> m.isRoad(x + a, y + b) } }; val roll = r.nextFloat(); val p = v.at(x + .3f + r.nextFloat() * .4f, y + .55f + r.nextFloat() * .3f)
        if (!nearRoad && roll < .65f) things += Triple(p, u * (.85f + r.nextFloat() * .3f), land.tree + r.nextInt(2)) else if (roll < .35f) things += Triple(p, u * .32f, 9) else if (roll < .6f) things += Triple(p, u * .4f, 8) }
    val step = u * .78f; var yy = -u * .2f; while (yy < size.height + u) { var xx = -u * .2f + (if (((yy / step).toInt()) % 2 == 0) 0f else step / 2); while (xx < size.width + u) { val mp = v.map(Offset(xx, yy)); val inside = mp.first in -.3f..(m.w + .3f) && mp.second in -.3f..(m.h + .3f)
        if (!inside && r.nextFloat() < .8f) things += Triple(Offset(xx + (r.nextFloat() - .5f) * step * .5f, yy), u * (.8f + r.nextFloat() * .35f), land.tree + r.nextInt(2)); xx += step }; yy += step * .8f }
    things.sortBy { it.first.y }; for ((p, sz, kind) in things) when (kind) { 9 -> drawRock(p, sz); 8 -> drawBush(p, sz, land.grass.dim(.25f), if (r.nextBoolean()) Color(0xFFFF8FB3) else null); else -> drawBastionTree(p, sz, kind) }
    for (q in 0 until 26) { val p = Offset(r.nextFloat() * size.width, r.nextFloat() * size.height); val mp = v.map(p); val cx = mp.first.toInt(); val cy = mp.second.toInt(); if (m.isRoad(cx, cy) || m.cell(cx, cy) == 'o') continue; val col = listOf(Color.White, Color(0xFFFFE27A), Color(0xFFFF9CC0))[q % 3]
        for (j in 0..4) { val a = j * 1.256f; drawCircle(col, u * .022f, p + Offset(cos(a), sin(a)) * (u * .03f)) }; drawCircle(Color(0xFFFFB13B), u * .018f, p) }
    // Light from the upper left.
    drawRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF6B0).copy(alpha = .30f), Color.Transparent), Offset(size.width * .15f, size.height * .12f), maxOf(size.width, size.height) * .7f))
}

// ==================== COVER AND GUIDE ====================

internal fun DrawScope.drawBastionCover(@Suppress("UNUSED_PARAMETER") ink: TextMeasurer) {
    val z = minOf(size.width, size.height) * .86f; val c = Offset(size.width / 2, size.height / 2); val u = z / 3.2f
    drawRoundRect(Color(0xFF7DBF52), c - Offset(z / 2, z * .45f), Size(z, z * .9f), CornerRadius(z * .12f)); drawRoundRect(Color(0xFF8CCB5E), c - Offset(z * .46f, z * .41f), Size(z * .92f, z * .82f), CornerRadius(z * .10f))
    val road = Path().apply { moveTo(c.x - z * .46f, c.y - z * .05f); cubicTo(c.x - z * .1f, c.y - z * .35f, c.x + z * .05f, c.y + z * .35f, c.x + z * .46f, c.y + z * .1f) }
    drawPath(road, Color(0xFFB8935A), style = Stroke(u * .62f, cap = StrokeCap.Round)); drawPath(road, Color(0xFFE6C98F), style = Stroke(u * .5f, cap = StrokeCap.Round))
    drawTree(c + Offset(-z * .36f, -z * .2f), u * .8f); drawTree(c + Offset(z * .38f, -z * .22f), u * .75f, 1)
    drawBastionFoe(c + Offset(-z * .30f, z * .02f), u * .62f, Bastion.GOBLIN, .2f, false); drawBastionFoe(c + Offset(-z * .14f, -z * .04f), u * .55f, Bastion.WOLF, .6f, false)
    drawBastionTower(c + Offset(-z * .12f, z * .36f), u, Bastion.CANNON, 2, -40f, 9f, 0f); drawBastionTower(c + Offset(z * .22f, z * .02f), u * 1.05f, Bastion.ARROW, 3, 180f, 9f, 0f)
    drawBastionShot(c + Offset(z * .02f, -z * .1f), u, Bastion.ARROW, Offset(-1f, .1f), 0f, 0f)
}

private fun DrawScope.bastionPage(): Pair<Float, Offset> { val u = minOf(size.width / 4.4f, size.height / 3.6f); val o = Offset(size.width / 2 - u * 2f, size.height / 2 - u * 1.6f)
    drawRoundRect(Color(0xFF7DBF52), o - Offset(u * .1f, u * .1f), Size(u * 4.2f, u * 3.4f), CornerRadius(u * .25f)); drawRoundRect(Color(0xFF8CCB5E), o, Size(u * 4f, u * 3.2f), CornerRadius(u * .2f))
    val road = Path().apply { moveTo(o.x + u * .2f, o.y + u * .9f); lineTo(o.x + u * 2.6f, o.y + u * .9f); lineTo(o.x + u * 2.6f, o.y + u * 2.3f); lineTo(o.x + u * 3.9f, o.y + u * 2.3f) }
    drawPath(road, Color(0xFFB8935A), style = Stroke(u * .62f, join = StrokeJoin.Round)); drawPath(road, Color(0xFFE6C98F), style = Stroke(u * .5f, join = StrokeJoin.Round)); return u to o }
private fun bastionRoad(o: Offset, u: Float, k: Float): Offset { val d = k * 5.1f; return when { d < 2.4f -> o + Offset(u * (.2f + d), u * .9f); d < 3.8f -> o + Offset(u * 2.6f, u * (.9f + d - 2.4f)); else -> o + Offset(u * (2.6f + d - 3.8f), u * 2.3f) } }
internal val BastionGuide = pausing(listOf(
    GuidePage("Build beside the road", "Tap a stone place and choose a tower. Each kind is good at something else.", 4f) { t, _ -> val (u, o) = bastionPage(); val pad = o + Offset(u * 1.4f, u * 1.9f)
        drawOval(Color(0xFFDCD3C2), pad - Offset(u * .36f, u * .14f), Size(u * .72f, u * .28f)); val g = soft(t, 1.6f, 2.0f); if (g > 0f) withTransform({ scale(g, g, pad) }) { drawBastionTower(pad + Offset(0f, u * .12f), u, Bastion.ARROW, 1, 0f, 9f, t) }
        if (t in .6f..1.7f) { drawRoundRect(Color(0xFFFFF6E9), pad - Offset(u * 1.1f, u * 1.35f), Size(u * 2.2f, u * .8f), CornerRadius(u * .2f)); for (k in 0..2) drawBastionTower(pad + Offset(-u * .7f + k * u * .7f, -u * .65f), u * .55f, k, 1, 0f, 9f, t) }
        drawFinger(if (t < 1.2f) pad else pad + Offset(-u * .7f, -u * .85f) * soft(t, .9f, 1.2f) , u * .8f, 1f, t in .3f..0.6f || t in 1.3f..1.6f) },
    GuidePage("Hold the road", "Creatures walk to your castle. Towers shoot them on the way.", 4f) { t, _ -> val (u, o) = bastionPage(); drawBastionTower(o + Offset(u * 1.5f, u * 1.95f), u, Bastion.CANNON, 1, -30f, if (t % 1.3f < .2f) .05f else 9f, t); drawBastionTower(o + Offset(u * 3.4f, u * 1.55f), u, Bastion.ARROW, 2, 180f, 9f, t)
        for (k in 0..2) { val q = ((t / 4f + k * .12f) % 1f); val p = bastionRoad(o, u, q); if (!(k == 0 && t > 2.6f)) drawBastionFoe(p + Offset(0f, u * .2f), u * .7f, if (k == 1) Bastion.WOLF else Bastion.GOBLIN, t * 2f % 1f, false) }
        if (t > 2.6f && t < 3.2f) { val p = bastionRoad(o, u, (2.6f / 4f) % 1f); for (k in 0..5) { val a = k * 1.05f; drawCircle(Color.White, u * .1f, p + Offset(cos(a), sin(a)) * (u * .4f * soft(t, 2.6f, 3.2f)), alpha = .7f) } } },
    GuidePage("Make them stronger", "Tap a tower to make it stronger, or sell it to build somewhere else.", 4f) { t, _ -> val (u, o) = bastionPage(); val p = o + Offset(u * 1.5f, u * 2.0f); val lv = if (t < 1.4f) 1 else if (t < 2.6f) 2 else 3; val k = (t % 1.2f)
        drawBastionTower(p, u * (1f + if (k < .2f && t > 1.4f) .08f else 0f), Bastion.FROST, lv, 0f, 9f, t); drawFinger(p - Offset(0f, u * .4f), u * .8f, 1f, k < .3f) },
    GuidePage("Call the comet", "When it is ready, tap Comet and then the road. It knocks a whole group over.", 4f) { t, _ -> val (u, o) = bastionPage(); val goal = bastionRoad(o, u, .5f)
        for (k in 0..3) drawBastionFoe(goal + Offset(-u * .5f + k * u * .32f, u * .2f), u * .6f, Bastion.GOBLIN, t % 1f, false); val k = soft(t, 1.0f, 1.6f)
        if (t < 1.6f) { val from = goal + Offset(-u * 2f, -u * 3f); ball(from + (goal - from) * (k * k), u * .2f, Color(0xFFFF8A3C)) } else if (t < 2.4f) { val q = (t - 1.6f) / .8f; drawCircle(Color(0xFFFFB25E), u * (.3f + q), goal, alpha = 1f - q) } }
))
