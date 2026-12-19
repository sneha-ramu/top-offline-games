package com.topgames.ui.games

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.FoleyEffect
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochMillis
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

// ==================== THE LAND ====================

private val FarmGrass = Color(0xFF93D06F); private val FarmRoad = Color(0xFFE6D3B6)
private const val RAIL = 21.15f
/** Coast, grass and roads, worked out once in tiles (u = 1) and only enlarged when drawn. */
private object FarmLand {
    private val one = Iso(1f)
    private fun ring(inset: Float): Path {
        val lo = -1.5f + inset; val hiX = 23.2f - inset; val hiY = 21.5f - inset; val r = 3.2f; val pts = ArrayList<Offset>(); val n = 12
        fun corner(cx: Float, cy: Float, from: Float) { for (k in 0..n) { val a = (from + 90f * k / n) * PI.toFloat() / 180f; pts += Offset(cx + r * kotlin.math.cos(a), cy + r * sin(a)) } }
        fun edge(a: Offset, b: Offset) { for (k in 1..9) pts += a + (b - a) * (k / 10f) }
        corner(lo + r, lo + r, 180f); edge(Offset(lo + r, lo), Offset(hiX - r, lo)); corner(hiX - r, lo + r, 270f); edge(Offset(hiX, lo + r), Offset(hiX, hiY - r)); corner(hiX - r, hiY - r, 0f); edge(Offset(hiX - r, hiY), Offset(lo + r, hiY)); corner(lo + r, hiY - r, 90f); edge(Offset(lo, hiY - r), Offset(lo, lo + r))
        val mid = Offset((lo + hiX) / 2, (lo + hiY) / 2)
        val w = pts.mapIndexed { i, p -> val d = (p - mid) / (p - mid).getDistance(); p + d * (.22f * sin(i * 1.13f) + .16f * sin(i * .47f + 1f)) }
        return Path().apply { for (i in w.indices) { val a = w[i]; val b = w[(i + 1) % w.size]; val m = one.p((a.x + b.x) / 2, (a.y + b.y) / 2); val q = one.p(a.x, a.y); if (i == 0) { val z = w.last(); val s = one.p((z.x + a.x) / 2, (z.y + a.y) / 2); moveTo(s.x, s.y) }; quadraticTo(q.x, q.y, m.x, m.y) }; close() }
    }
    val coast = ring(0f); val grass = ring(1.0f)
    private fun Path.tile(x0: Float, y0: Float, x1: Float, y1: Float) { val a = one.p(x0, y0); val b = one.p(x1, y0); val c = one.p(x1, y1); val d = one.p(x0, y1); moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); lineTo(d.x, d.y); close() }
    fun area(x0: Float, y0: Float, x1: Float, y1: Float) = Path().apply { tile(x0, y0, x1, y1) }
    private val lanes = listOf(6f, 13f)
    fun roads(grow: Float) = Path().apply { for (l in lanes) { tile(l + .08f - grow, -.2f - grow, l + .92f + grow, 20.2f + grow); tile(-.2f - grow, l + .08f - grow, 20.2f + grow, l + .92f + grow) }; tile(20f, 9.4f - grow, 20.6f, 10.6f + grow) }
    val road = roads(0f); val kerb = roads(.10f)
    val dashes = Path().apply { for (l in lanes) for (k in 0..24) { val a = k * .8f + .2f; if (a % 7f in 5.6f..7f || a > 19.6f) continue; tile(l + .47f, a, l + .53f, a + .36f); tile(a, l + .47f, a + .36f, l + .53f) } }
    val block = List(9) { b -> area(b % 3 * 7f + .06f, b / 3 * 7f + .06f, b % 3 * 7f + 5.94f, b / 3 * 7f + 5.94f) }
    val checks = List(9) { b -> Path().apply { for (x in 0..5) for (y in 0..5) if ((x + y) % 2 == 0) tile(b % 3 * 7f + x, b / 3 * 7f + y, b % 3 * 7f + x + 1f, b / 3 * 7f + y + 1f) } }
    /** Wild trees on land that nobody owns yet. */
    val wild: Map<Int, List<FarmThing>> = (0..8).associateWith { b -> val r = Random(b * 77 + 3); val out = ArrayList<FarmThing>(); for (x in 0..5) for (y in 0..5) if (!(x in 2..3 && y in 2..3) && r.nextFloat() < .46f) out += FarmThing(-(b * 100 + x * 6 + y) - 1, (if (x == 0 || y == 0) listOf("bush", "rock", "bush") else listOf("tree", "pine", "tree", "bush", "rock", "pine", "blossom")).random(r), b % 3 * 7 + x, b / 3 * 7 + y); out }
    val tufts = Random(5).let { r -> List(150) { Triple(r.nextFloat() * 20f, r.nextFloat() * 20f, r.nextInt(5)) }.filter { (x, y, _) -> x % 7f < 5.8f && y % 7f < 5.8f } }
    val ripples = Random(9).let { r -> List(90) { Triple(r.nextFloat() * 76f - 38f, r.nextFloat() * 44f - 11f, r.nextFloat()) } }
}

private fun DrawScope.drawLand(i: Iso, s: FarmState, t: Float, show: (Float, Float, Float) -> Boolean) {
    val u = i.u; drawRect(Brush.verticalGradient(listOf(Color(0xFF63C5E8), Color(0xFF3FA7D8), Color(0xFF2E8CC6))))
    for ((x, y, k) in FarmLand.ripples) { val p = Offset(i.o.x + x * u, i.o.y + y * u); if (p.x < -u || p.y < -u || p.x > size.width + u || p.y > size.height + u) continue; val a = sin((t * .25f + k) * 2 * PI.toFloat()); if (a > 0f) drawArc(Color.White, 200f, 140f, false, p + Offset(wave(t * .05f + k) * u * .3f, 0f), Size(u * (.5f + k * .5f), u * .16f), a * .40f, Stroke(u * .05f, cap = StrokeCap.Round)) }
    withTransform({ translate(i.o.x, i.o.y); scale(u, u, Offset.Zero) }) {
        drawPath(FarmLand.coast, Color(0xFF9BE3EE), alpha = .45f, style = Stroke(2.3f)); drawPath(FarmLand.coast, Color.White, alpha = .55f, style = Stroke(.75f + .22f * wave(t * .16f)))
        withTransform({ translate(0f, .34f) }) { drawPath(FarmLand.coast, Color(0xFFC79C62)) }; drawPath(FarmLand.coast, Brush.verticalGradient(listOf(Color(0xFFFFEBBD), Color(0xFFF2D393)), 0f, 22f))
        withTransform({ translate(0f, .13f) }) { drawPath(FarmLand.grass, Color(0xFF5C9F45)) }; drawPath(FarmLand.grass, Brush.linearGradient(listOf(Color(0xFFA6DC7D), Color(0xFF7FC460)), Offset(-14f, 0f), Offset(16f, 20f)))
        for (b in 0..8) if (b in s.land) { drawPath(FarmLand.block[b], Color(0xFFB7E68C), alpha = .62f); drawPath(FarmLand.checks[b], Color.White, alpha = .10f) } else { drawPath(FarmLand.block[b], Color(0xFF4E9B52), alpha = .62f) }
        drawPath(FarmLand.kerb, Color(0xFFF9F1E2)); withTransform({ translate(0f, .05f) }) { drawPath(FarmLand.kerb, Color(0xFFB59B7D), style = Stroke(.05f)) }; drawPath(FarmLand.road, FarmRoad); drawPath(FarmLand.dashes, Color.White, alpha = .85f)
    }
    for ((x, y, k) in FarmLand.tufts) if (show(x, y, 1f)) { val a = i.p(x, y); if (k < 4) for (j in -1..1) drawLine(Color(0xFF5FA84C), a, a + Offset(j * u * .06f, -u * .12f), u * .028f, StrokeCap.Round) else { drawCircle(Color.White, u * .045f, a); drawCircle(Color(0xFFFFC94A), u * .02f, a) } }
    // The railway runs over the island and on wooden bridges across the water.
    for (k in -22..52) { val y = k * .75f; if (!show(RAIL + .4f, y, 2f)) continue; if (y < -1.6f || y > 21f) { val a = i.p(RAIL + .9f, y, -.02f); drawLine(Color(0xFF7B5236), a, a + Offset(0f, u * 1.0f), u * .12f); drawOval(Color.White, a + Offset(-u * .22f, u * .92f), Size(u * .44f, u * .16f), .5f) } }
    fun strip(a: Float, b: Float, y0: Float, y1: Float, z: Float, c: Color) = patch(i.p(RAIL + a, y0, z), i.p(RAIL + b, y0, z), i.p(RAIL + b, y1, z), i.p(RAIL + a, y1, z), c)
    for ((y0, y1) in listOf(-17f to -1.4f, 21f to 40f)) isoBox(i, RAIL - .15f, y0, -.14f, 1.0f, y1 - y0, .14f, Color(0xFFB98453)); strip(-.12f, .82f, -1.4f, 21f, 0f, Color(0xFFBFAE9C))
    for (k in -50..122) { val y = k * .33f; if (show(RAIL + .35f, y, 1.5f)) strip(-.08f, .78f, y, y + .13f, .02f, Color(0xFF8A5F40)) }
    for (a in floatArrayOf(.10f, .56f)) { strip(a, a + .05f, -17f, 40f, .05f, Color(0xFF6E6A80)); strip(a, a + .02f, -17f, 40f, .06f, Color(0xFFD7D9E6)) }
    for (f in s.things) if (f.kind == "field" && show(f.x + .5f, f.y + .5f, 1f)) drawSoil(i, f.x.toFloat(), f.y.toFloat(), f.wet)
}
internal fun DrawScope.drawSoil(i: Iso, x: Float, y: Float, wet: Boolean) {
    val soil = if (wet) Color(0xFF75462B) else Color(0xFFA56B3F); patch(i.p(x + .03f, y + .03f), i.p(x + .97f, y + .03f), i.p(x + .97f, y + .97f), i.p(x + .03f, y + .97f), soil.dim(.28f)); patch(i.p(x + .07f, y + .07f, .05f), i.p(x + .93f, y + .07f, .05f), i.p(x + .93f, y + .93f, .05f), i.p(x + .07f, y + .93f, .05f), Brush.linearGradient(listOf(soil.warm(.14f), soil), i.p(x, y), i.p(x + 1f, y + 1f)))
    for (k in 1..3) { val a = y + k * .25f; drawLine(soil.dim(.26f), i.p(x + .12f, a, .05f), i.p(x + .88f, a, .05f), i.u * .045f, StrokeCap.Round); drawLine(soil.warm(.22f), i.p(x + .12f, a - .05f, .05f), i.p(x + .88f, a - .05f, .05f), i.u * .025f, StrokeCap.Round) }
}

// ==================== WHAT STANDS ON IT ====================

private fun FarmThing.w() = if (id < 0) 1 else FarmTown.kind(kind).w
private fun FarmThing.d() = if (id < 0) 1 else FarmTown.kind(kind).d
/** From back to front, so nothing is drawn over something nearer. */
private fun backToFront(all: List<FarmThing>): List<FarmThing> {
    val n = all.size; val ahead = Array(n) { ArrayList<Int>() }; val waits = IntArray(n)
    for (a in 0 until n) for (b in a + 1 until n) {
        val p = all[a]; val q = all[b]; if (abs((p.x + p.w() / 2f - p.y - p.d() / 2f) - (q.x + q.w() / 2f - q.y - q.d() / 2f)) > (p.w() + p.d() + q.w() + q.d()) / 2f + 2f) continue
        if (p.x + p.w() <= q.x || p.y + p.d() <= q.y) { if (!(q.x + q.w() <= p.x || q.y + q.d() <= p.y) || p.x + p.y + (p.w() + p.d()) / 2f <= q.x + q.y + (q.w() + q.d()) / 2f) { ahead[a].add(b); waits[b]++ } else { ahead[b].add(a); waits[a]++ } } else { ahead[b].add(a); waits[a]++ }
    }
    val out = ArrayList<FarmThing>(n); val free = (0 until n).filter { waits[it] == 0 }.sortedBy { all[it].x + all[it].y }.toMutableList(); val done = BooleanArray(n)
    while (out.size < n) { val k = if (free.isNotEmpty()) free.removeAt(0) else (0 until n).first { !done[it] }; if (done[k]) continue; done[k] = true; out += all[k]; for (j in ahead[k]) { waits[j]--; if (waits[j] == 0) free += j } }
    return out
}

private class Walker(val x: Float, val y: Float, val dx: Float, val dy: Float)
/** People stroll round the blocks on the pavement, each at their own pace. */
private fun walker(k: Int, t: Float): Walker {
    val b = listOf(4, 7, 4, 3, 1, 5, 7, 8, 4, 6, 0, 2)[k % 12]; val x0 = b % 3 * 7f - .30f + k % 2 * .10f; val y0 = b / 3 * 7f - .30f + k % 2 * .10f; val side = 6.60f - k % 2 * .20f; val back = k % 3 == 1
    val lap = side * 4
    val way = ((t * (.30f + k % 4 * .05f) + k * 7.7f) % lap + lap) % lap; val a = if (back) (lap - way) % lap else way; val q = a / side; val f = (q % 1f) * side; val m = if (back) -1f else 1f
    return when (q.toInt()) { 0 -> Walker(x0 + f, y0, m, 0f); 1 -> Walker(x0 + side, y0 + f, 0f, m); 2 -> Walker(x0 + side - f, y0 + side, -m, 0f); else -> Walker(x0, y0 + side - f, 0f, -m) }
}

// ==================== THE SCREEN ====================

private sealed interface FarmPanel { data object None : FarmPanel; data object Seeds : FarmPanel; data object Orders : FarmPanel; data object Train : FarmPanel; data object Barn : FarmPanel; data object Goals : FarmPanel; data class Build(val tab: Int) : FarmPanel; data class Thing(val id: Int) : FarmPanel; data class Land(val block: Int) : FarmPanel; data object Placing : FarmPanel }
/** A building in the hand. [id] 0 is a new one. */
private data class FarmGhost(val kind: String, val id: Int, val x: Int, val y: Int)

@Composable
internal fun FarmTownGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { FarmTownScreen(game, state, store, endless) }
}

@Composable
private fun FarmTownScreen(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val reduced = state.config.reduceMotion
    val saved = rememberSavedGame<FarmState>(store, game.id, session) { it.endless == endless }
    val kept = rememberKeepsake(store, "${game.id}__${if (state.dailyModeActive) "day" else if (endless) "free" else "town"}", session)
    var now by remember(session) { mutableStateOf((saved ?: kept.read()?.let { decodeSavedGame(it, FarmState.serializer()) }).let { s ->
        val ms = currentEpochMillis(); if (s == null || s.endless != endless) FarmTown.new(level, Random.nextInt(1, 1_000_000), ms, endless) else FarmTown.tick(if (s.level == level || endless) s else s.copy(level = level).let { it.copy(goals = FarmTown.goals(it)) }, ms) }) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = true) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(64); val sparks = remember(session) { Sparks() }; val book = rememberSpriteBook(session)
    val clock = rememberWorldClock(session); val night = Look.dark
    var camX by remember(session) { mutableFloatStateOf(0f) }; var camY by remember(session) { mutableFloatStateOf(if (saved == null) 10.2f else 11.5f) }; var unit by remember(session) { mutableFloatStateOf(0f) }
    var glide by remember(session) { mutableStateOf<Job?>(null) }
    var panel by remember(session) { mutableStateOf<FarmPanel>(FarmPanel.None) }
    fun nextSeed(s: FarmState) = s.goals.firstOrNull { it.kind == "grow" && it.have < it.count }?.what ?: 0
    var seed by remember(session) { mutableStateOf(nextSeed(now)) }
    var ghost by remember(session) { mutableStateOf<FarmGhost?>(null) }
    var label by remember(session) { mutableStateOf<Pair<Int, Float>?>(null) }
    val pops = remember(session) { HashMap<Int, Float>() }; var truckAt by remember(session) { mutableFloatStateOf(-99f) }; var trainAt by remember(session) { mutableFloatStateOf(-99f) }
    var leftLoad by remember(session) { mutableStateOf<List<Pair<Int, Boolean>>>(emptyList()) }; var lastPick by remember(session) { mutableFloatStateOf(-9f) }; var streak by remember(session) { mutableStateOf(0) }
    var room by remember { mutableStateOf(Size(1f, 1f)) }; var tickAt by remember(session) { mutableFloatStateOf(0f) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    val order = remember(now.things, now.land) { backToFront(now.things.filter { it.kind != "field" || it.crop >= 0 } + (0..8).filter { it !in now.land }.flatMap { FarmLand.wild.getValue(it) }) }

    fun ms() = currentEpochMillis()
    fun iso() = Iso(unit, Offset(room.width / 2 - camX * unit, room.height / 2 - camY * unit))
    fun hold() { camX = camX.coerceIn(-21f, 22f); camY = camY.coerceIn(-1f, 22f) }
    fun glideTo(x: Float, y: Float, up: Float = 0f) { glide?.cancel(); val p = Iso(1f).p(x, y); if (reduced) { camX = p.x; camY = p.y + up; return }; val fx = camX; val fy = camY; glide = scope.launch { animate(0f, 1f, animationSpec = tween(520, easing = FastOutSlowInEasing)) { k, _ -> camX = fx + (p.x - fx) * k; camY = fy + (p.y + up - fy) * k } } }
    fun over(t: FarmThing, z: Float = .4f): Offset = iso().p(t.x + t.w() / 2f, t.y + t.d() / 2f, z)
    fun barnDoor() = Offset(room.width * if (endless) .5f else .62f, room.height + unit * .5f)
    fun checkGoals() { if (!finished && FarmTown.done(now)) { finished = true; panel = FarmPanel.None; cheer = "All done!"; scope.launch {
        delay(1100); val next = FarmTown.levelUp(now, ms()); val score = now.earned + FarmTown.people(now) * 10 + 100; now = next; kept.put(GameSaveJson.encodeToString(FarmState.serializer(), next))
        store.recordVaultWin(game, score, "Your town grows!", 3) } } }
    fun gain(coins: Int, at: Offset) { store.playClip("coins_in.wav"); for (k in 0 until 6) sparks.fly(at, Offset(room.width - 34f, -20f), .62f, k * .06f, .16f) { p, _ -> drawCoin(p, unit * .20f) }; sparks.say("+$coins", at, Color(0xFFFFE27A), true); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
    LaunchedEffect(session) { delay(500); checkGoals() }

    // ---------- fields ----------
    fun reap(f: FarmThing): Boolean {
        val next = FarmTown.reap(now, f.id, ms()) ?: return false; val crop = f.crop
        if (now.level == 1 && !endless && panel == FarmPanel.None && seed == crop && nextSeed(now) == crop) seed = nextSeed(next)
        now = next; streak = if (clock.time - lastPick < .8f) streak + 1 else 0; lastPick = clock.time
        store.playClip("farm_pick_${streak % 3 + 1}.wav", (streak % 8), .9f); val at = over(f, .3f); sparks.burst(at, if (crop == 0) Color(0xFFF4C542) else Color(0xFF6CC05A), unit * .9f, 5)
        for (k in 0..1) sparks.fly(at + Offset((k - .5f) * unit * .5f, 0f), barnDoor(), .60f, k * .07f, .18f) { p, t -> drawGood(crop, p, unit * (.40f - .12f * t)) }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); checkGoals(); return true
    }
    fun sow(f: FarmThing): Boolean { val next = FarmTown.sow(now, f.id, seed, ms()) ?: return false; now = next; store.playClip("farm_sow.wav", (0..2).random(), .8f); sparks.burst(over(f, .05f), Color(0xFF8A5634), unit * .6f, 4, .7f); return true }
    fun water(f: FarmThing) { label = f.id to clock.time; val next = FarmTown.water(now, f.id, ms()) ?: return; now = next; store.playClip("farm_water.wav"); val at = over(f, .9f); repeat(3) { k -> sparks.burst(at + Offset((k - 1) * unit * .3f, 0f), Color(0xFF8FDCF7), unit * .7f, 5, .5f) } }

    // ---------- makers, truck and train ----------
    fun collect(t: FarmThing): Boolean { val next = FarmTown.collect(now, t.id) ?: return false; val at = over(t, 1.1f); now = next; store.playEffect(FoleyEffect.SUGAR_POP, 2); t.ready.forEachIndexed { k, g -> sparks.fly(at, barnDoor(), .62f, k * .09f, .2f) { p, f -> drawGood(g, p, unit * (.46f - .14f * f)) } }; checkGoals(); return true }
    fun make(t: FarmThing, good: Int) { val next = FarmTown.make(now, t.id, good, ms()); if (next == null) { store.playEffect(FoleyEffect.SUGAR_NO); store.showToast(if (t.queue.size + t.ready.size >= FarmTown.SLOTS) "It is full. Collect first." else "You need ${FarmTown.Goods[good].from.entries.filter { (g, n) -> (now.barn[g] ?: 0) < n }.joinToString(" and ") { (g, n) -> "${n - (now.barn[g] ?: 0)} more ${FarmTown.Goods[g].many}" }}"); return }
        now = next; store.playEffect(FoleyEffect.WOOD_THUD); pops[t.id] = clock.time }
    fun send(o: FarmOrder) { val pay = FarmTown.pay(now, o); val next = FarmTown.send(now, o.id); if (next == null) { store.playEffect(FoleyEffect.SUGAR_NO); store.showToast("Not everything is ready yet"); return }; now = next; truckAt = clock.time; store.playClip("farm_truck.wav"); gain(pay, Offset(room.width * .5f, room.height * .42f)); panel = FarmPanel.None; glideTo(13.5f, 12f, 1f); checkGoals() }
    fun load(k: Int) { val before = now; val next = FarmTown.load(now, k, ms()); if (next == null) { store.playEffect(FoleyEffect.SUGAR_NO); store.showToast("You need more ${FarmTown.Goods[before.wagons[k].good].many}"); return }
        now = next; store.playEffect(FoleyEffect.WOOD_THUD); if (next.wagons.isEmpty()) { leftLoad = before.wagons.map { it.good to true }; trainAt = clock.time; store.playClip("farm_train.wav"); gain(next.coins - before.coins, Offset(room.width * .5f, room.height * .42f)); panel = FarmPanel.None; glideTo(RAIL, 12f, 1f) }; checkGoals() }

    // ---------- building ----------
    fun lift(kind: String, id: Int, x: Int, y: Int) { val (a, b) = FarmTown.spot(now, kind, x, y, id) ?: run { store.showToast("No room for it. Open more land first."); return }; ghost = FarmGhost(kind, id, a, b); panel = FarmPanel.Placing; store.playEffect(FoleyEffect.SOFT_TICK); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
    fun put() { val g = ghost ?: return; val next = if (g.id == 0) FarmTown.build(now, g.kind, g.x, g.y) else FarmTown.move(now, g.id, g.x, g.y); if (next == null) { store.playEffect(FoleyEffect.SUGAR_NO); store.showToast("It does not fit there"); return }
        val id = if (g.id == 0) now.next else g.id; now = next; pops[id] = clock.time; store.playClip("farm_build.wav"); val k = FarmTown.kind(g.kind); val c = iso().p(g.x + k.w / 2f, g.y + k.d / 2f); repeat(4) { sparks.burst(c + Offset((it - 1.5f) * unit * .5f, unit * .2f), Color(0xFFE9D8B8), unit, 5, .6f) }; haptic.performHapticFeedback(HapticFeedbackType.LongPress); if (endless) store.updateVaultBestScore(game, FarmTown.people(now) * 10)
        // Fields and flowers are laid one after another without opening the list again.
        val more = if (g.id == 0 && k.w == 1 && (endless || now.coins >= FarmTown.priceOf(now, k))) FarmTown.spot(now, g.kind, g.x, g.y) else null; if (more != null) ghost = g.copy(x = more.first, y = more.second) else { ghost = null; panel = FarmPanel.None }; checkGoals() }
    fun clearAway() { val g = ghost ?: return; val next = FarmTown.remove(now, g.id); if (next == null) { store.showToast("The farm cannot do without this one"); return }; now = next; ghost = null; panel = FarmPanel.None; store.playEffect(FoleyEffect.SUGAR_SWAP); checkGoals() }
    fun buyLand(b: Int) { val next = FarmTown.buyLand(now, b); if (next == null) { store.playEffect(FoleyEffect.SUGAR_NO); store.showToast("Send the truck to earn more coins"); return }; now = next; panel = FarmPanel.None; store.playClip("farm_build.wav"); val c = iso(); for (t in FarmLand.wild.getValue(b)) sparks.burst(c.p(t.x + .5f, t.y + .5f, .5f), Color(0xFF6CC05A), unit, 5); cheer = "New land!"; scope.launch { delay(1100); cheer = null }; checkGoals() }

    fun showGoal(g: FarmGoal) { when (g.kind) {
        "grow" -> { seed = g.what; panel = FarmPanel.Seeds; now.things.firstOrNull { it.kind == "field" && (it.crop == g.what || it.crop < 0) }?.let { glideTo(it.x + .5f, it.y + .5f, 2f) } }
        "make" -> { val maker = FarmTown.Goods[g.what].maker; val t = now.things.firstOrNull { it.kind == maker }; if (t != null) { panel = FarmPanel.Thing(t.id); glideTo(t.x + 1f, t.y + 1f, 2f) } else panel = FarmPanel.Build(0) }
        "order" -> panel = FarmPanel.Orders; "train" -> panel = FarmPanel.Train; "own" -> panel = FarmPanel.Build(FarmTown.Kinds[g.what].group); "people" -> panel = FarmPanel.Build(1)
        "land" -> (0..8).filter { it !in now.land }.minByOrNull { abs(it % 3 - 1) + abs(it / 3 - 1) }?.let { panel = FarmPanel.Land(it); glideTo(it % 3 * 7 + 3f, it / 3 * 7 + 3f, 2f) } } }

    /** Looks through the buildings from the front to the back. */
    fun thingAt(at: Offset): FarmThing? { val g = iso().ground(at); var z = 1.9f; while (z >= 0f) { val x = floor(g.x + z * Iso.RISE).toInt(); val y = floor(g.y + z * Iso.RISE).toInt(); FarmTown.at(now, x, y)?.let { if (farmHeight(it.kind) * .85f >= z) return it }; z -= .2f }; return null }
    fun fieldAt(at: Offset): FarmThing? { val g = iso().ground(at); return FarmTown.at(now, floor(g.x).toInt(), floor(g.y).toInt())?.takeIf { it.kind == "field" } }
    // Badges are drawn above the ground plane. Route a tap on one before looking
    // through the roof, plot or locked land behind it.
    fun badgeAt(at: Offset, radius: Float): FarmPanel? {
        val i = iso()
        fun near(c: Offset) = (c - at).getDistance() <= maxOf(radius, unit * .52f)
        if (!endless && clock.time - truckAt > 12f && now.orders.any { FarmTown.has(now, it.wants) } &&
            near(i.p(13.4f, 10f, 1.35f))) return FarmPanel.Orders
        if (!endless && now.level >= 3 && clock.time - trainAt > 5f && near(i.p(RAIL + .3f, 10f, 1.4f)) &&
            now.wagons.any { !it.full && FarmTown.has(now, mapOf(it.good to it.count)) }) return FarmPanel.Train
        return order.lastOrNull { b -> b.ready.isNotEmpty() && near(over(b, farmHeight(b.kind) * .92f + .25f)) }
            ?.let { FarmPanel.Thing(it.id) }
    }
    fun openBadge(badge: FarmPanel) {
        if (badge is FarmPanel.Thing) {
            now.things.firstOrNull { it.id == badge.id }?.let { collect(it) }
        } else store.playTap()
        if (!finished) panel = badge
    }
    fun tap(at: Offset) {
        val g = iso().ground(at)
        if (!endless && g.x in 12.6f..14.6f && g.y in 8.6f..12.0f) { store.playTap(); panel = FarmPanel.Orders; return }
        if (!endless && now.level >= 3 && g.x in 20.2f..23f && g.y in 5f..15f) { store.playTap(); panel = FarmPanel.Train; return }
        val t = thingAt(at)
        if (t == null) { val b = FarmTown.blockOf(floor(g.x).toInt(), floor(g.y).toInt()); if (b >= 0 && b !in now.land) { store.playTap(); panel = FarmPanel.Land(b) } else panel = FarmPanel.None; return }
        pops[t.id] = clock.time
        when (t.kind) { "barn" -> { store.playTap(); panel = FarmPanel.Barn }; else -> { if (!collect(t)) store.playTap(); panel = FarmPanel.Thing(t.id) } }
    }

    WorldLoop(clock, running = true, calm = true) { dt -> tickAt += dt; if (tickAt > .2f) { tickAt = 0f; val s = FarmTown.tick(now, ms()); if (s !== now) { if (s.wagons.isNotEmpty() && now.wagons.isEmpty()) trainAt = clock.time; now = s } } }

    WorldTable(
        top = { m, _ -> FarmTop(m, now, finished) { store.playTap(); showGoal(it) } },
        tools = { m, wide ->
            val full = panel
            if (endless) ToolGrid(m, wide, { ToolTile(it, Icons.Rounded.Home, "Build", active = full is FarmPanel.Build) { store.playTap(); ghost = null; panel = if (full is FarmPanel.Build) FarmPanel.None else FarmPanel.Build(1) } }, { ToolTile(it, Icons.Rounded.Grass, "Seeds", active = full == FarmPanel.Seeds) { store.playTap(); ghost = null; panel = if (full == FarmPanel.Seeds) FarmPanel.None else FarmPanel.Seeds } }, { EndlessTool(it, store, game.id, true) })
            else ToolGrid(m, wide, { ToolTile(it, Icons.Rounded.Home, "Build", active = full is FarmPanel.Build) { store.playTap(); ghost = null; panel = if (full is FarmPanel.Build) FarmPanel.None else FarmPanel.Build(0) } },
                { val ready = now.orders.count { o -> FarmTown.has(now, o.wants) }; ToolTile(it, Icons.Rounded.LocalShipping, "Orders", if (ready > 0) ready else null, active = full == FarmPanel.Orders) { store.playTap(); ghost = null; panel = if (full == FarmPanel.Orders) FarmPanel.None else FarmPanel.Orders } },
                { ToolTile(it, Icons.Rounded.Inventory2, "Barn", active = full == FarmPanel.Barn) { store.playTap(); ghost = null; panel = if (full == FarmPanel.Barn) FarmPanel.None else FarmPanel.Barn } },
                { if (!state.dailyModeActive) EndlessTool(it, store, game.id, false, !finished) })
        }
    ) { wide ->
        Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Town map. ${now.things.count { it.kind == "field" && it.crop >= 0 && FarmTown.growth(it, ms()) >= 1f }} fields are ripe, ${FarmTown.people(now)} people live here" }
            .pointerInput(session) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(); if (e.type == PointerEventType.Scroll) { val d = e.changes[0].scrollDelta.y; val at = e.changes[0].position; val before = iso(); val wx = (at.x - before.o.x) / unit; val wy = (at.y - before.o.y) / unit; unit = (unit * (if (d > 0) .9f else 1.11f)).coerceIn(9.dp.toPx(), 64.dp.toPx()); camX = wx - (at.x - room.width / 2) / unit; camY = wy - (at.y - room.height / 2) / unit; hold(); e.changes.forEach { it.consume() } } } } }
            .pointerInput(session) {
                awaitEachGesture {
                    val down = awaitFirstDown(); if (finished) return@awaitEachGesture; glide?.cancel(); val slop = 9.dp.toPx(); var mode = ""; var last = down.position; var gone = 0f; val began = down.uptimeMillis; var vel = Offset.Zero
                    val g = ghost
                    val badge = if (g == null) badgeAt(down.position, 21.dp.toPx()) else null
                    // A swipe through the visible crop heads should follow the same
                    // plots as a swipe across their bases, even between sparse events.
                    var cropOffset = Offset.Zero
                    val field = if (g == null && badge == null) fieldAt(down.position) ?: run {
                        val shift = Offset(0f, unit * .60f)
                        fieldAt(down.position + shift)?.takeIf { it.crop >= 0 && FarmTown.growth(it, ms()) >= 1f }
                            ?.also { cropOffset = shift }
                    } else null
                    if (g != null) { val k = FarmTown.kind(g.kind); val a = iso().ground(down.position); if (a.x > g.x - 1.2f && a.y > g.y - 1.2f && a.x < g.x + k.w + 1.4f && a.y < g.y + k.d + 1.4f) mode = "ghost" }
                    else if (badge != null) mode = "badge" else field?.let { f -> if (f.crop >= 0 && FarmTown.growth(f, ms()) >= 1f) { if (reap(f)) mode = "reap" } else if (f.crop < 0) { mode = "sow?" } }
                    val gx = g?.let { iso().ground(down.position).x - it.x } ?: 0f; val gy = g?.let { iso().ground(down.position).y - it.y } ?: 0f; val first = field
                    while (true) {
                        val e = withTimeoutOrNull(if (mode == "" && ghost == null) 430L else 60_000L) { awaitPointerEvent() }
                        if (e == null) { if (gone < slop) thingAt(down.position)?.let { t -> lift(t.kind, t.id, t.x, t.y); mode = "lifted" } else mode = "pan"; if (mode == "") mode = "pan"; continue }
                        val on = e.changes.filter { it.pressed }
                        if (on.size >= 2) { mode = "pinch"; val a = on[0]; val b = on[1]; val was = (a.previousPosition - b.previousPosition).getDistance(); val isNow = (a.position - b.position).getDistance(); val mid = (a.position + b.position) / 2f; val old = (a.previousPosition + b.previousPosition) / 2f; val o = iso().o; val wx = (old.x - o.x) / unit; val wy = (old.y - o.y) / unit
                            if (was > 1f) unit = (unit * isNow / was).coerceIn(9.dp.toPx(), 64.dp.toPx()); camX = wx - (mid.x - room.width / 2) / unit; camY = wy - (mid.y - room.height / 2) / unit; hold(); e.changes.forEach { it.consume() }; continue }
                        val c = e.changes.firstOrNull { it.id == down.id } ?: e.changes.first(); if (!c.pressed) break
                        val step = c.position - last; last = c.position; gone = maxOf(gone, (c.position - down.position).getDistance()); c.consume()
                        when (mode) {
                            "ghost" -> { val p = iso().ground(c.position); val q = ghost; if (q != null) { val nx = floor(p.x - gx + .5f).toInt().coerceIn(0, 19); val ny = floor(p.y - gy + .5f).toInt().coerceIn(0, 19); if (nx != q.x || ny != q.y) { ghost = q.copy(x = nx, y = ny); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } } }
                            "reap", "sow?", "sow" -> {
                                if (mode == "sow?") {
                                    if (gone <= slop) continue
                                    if (first != null && sow(first)) panel = FarmPanel.Seeds
                                    mode = "sow"
                                }
                                val count = kotlin.math.ceil(step.getDistance() / (unit * .32f)).toInt().coerceIn(1, 128)
                                for (j in 1..count) {
                                    val f = fieldAt(c.position + cropOffset - step * (1f - j.toFloat() / count)) ?: continue
                                    if (mode == "reap" && f.crop >= 0) reap(f)
                                    if (mode == "sow" && f.crop < 0) sow(f)
                                }
                            }
                            "lifted" -> { val p = iso().ground(c.position); val q = ghost; if (q != null && gone > slop) { val k = FarmTown.kind(q.kind); ghost = q.copy(x = floor(p.x - k.w / 2f + .5f).toInt().coerceIn(0, 19), y = floor(p.y - k.d / 2f + .5f).toInt().coerceIn(0, 19)) } }
                            "pinch" -> {}
                            else -> if (gone > slop) { mode = "pan"; val quick = (c.uptimeMillis - c.previousUptimeMillis).coerceAtLeast(1L); vel = vel * .6f + step / quick.toFloat() * .4f; camX -= step.x / unit; camY -= step.y / unit; hold() }
                        }
                    }
                    when (mode) {
                        "badge" -> badge?.let { openBadge(it) }
                        "sow?" -> first?.let { if (sow(it)) panel = FarmPanel.Seeds }
                        "" -> if (ghost != null) { val p = iso().ground(down.position); val k = FarmTown.kind(ghost!!.kind); ghost = ghost!!.copy(x = floor(p.x - k.w / 2f + .5f).toInt().coerceIn(0, 19), y = floor(p.y - k.d / 2f + .5f).toInt().coerceIn(0, 19)); store.playEffect(FoleyEffect.SOFT_TICK) } else { val f = fieldAt(down.position); if (f != null && f.crop >= 0) water(f) else tap(down.position) }
                        "pan" -> if (!reduced && vel.getDistance() > .25f) glide = scope.launch { var v = vel * min(1f, unit * .024f / vel.getDistance())
                            var last = withFrameNanos { it }
                            while (v.getDistance() > .02f) {
                                val time = withFrameNanos { it }
                                val dt = ((time - last) / 1e6f).coerceIn(1f, 40f)
                                last = time
                                camX -= v.x * dt / unit
                                camY -= v.y * dt / unit
                                v *= kotlin.math.exp(-dt / 112f)
                                hold()
                            } }
                    }
                }
            }
        ) {
            clock.frame; room = size; if (unit == 0f) unit = minOf(30.dp.toPx(), size.width / 10.5f)
            drawTown(Iso(unit, Offset(size.width / 2 - camX * unit, size.height / 2 - camY * unit)), now, order, book, ink, clock.time, ms(), night, pops, ghost, label, truckAt, trainAt, leftLoad, panel is FarmPanel.Seeds, reduced)
        }
        SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
        if (!finished && panel == FarmPanel.None && ghost == null && !endless && now.level == 1 &&
            abs(camX) < 2.8f && abs(camY - 10.5f) < 2.4f) {
            val grow = now.goals.firstOrNull { it.kind == "grow" && it.have < it.count }
            val delivery = now.goals.firstOrNull { it.kind == "order" && it.have < it.count }
            val action = when {
                delivery != null && now.orders.any { FarmTown.has(now, it.wants) } -> "Send a truck" to delivery
                grow != null -> {
                    val crop = FarmTown.Goods[grow.what].many
                    val planted = now.things.any { it.crop == grow.what }
                    (if (planted) "Find $crop" else "Plant $crop") to grow
                }
                delivery != null -> "View orders" to delivery
                else -> null
            }
            if (action != null) Surface(onClick = { store.playTap(); showGoal(action.second) },
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp),
                shape = CircleShape, color = Look.Cream, contentColor = Look.Ink, shadowElevation = 4.dp) {
                Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (action.second.kind == "grow") GoodIcon(action.second.what, 28.dp)
                    else Icon(Icons.Rounded.LocalShipping, null, tint = Look.Plum)
                    Text(action.first, Modifier.padding(horizontal = 8.dp), fontSize = 15.sp, fontWeight = FontWeight.Black)
                    Icon(Icons.Rounded.ChevronRight, null, tint = Look.Plum)
                }
            }
        }
        if (panel == FarmPanel.None && ghost == null && (abs(camX) > 3f || abs(camY - 10.5f) > 2.5f)) {
            Surface(onClick = {
                store.playTap()
                val field = now.things.firstOrNull { it.kind == "field" }
                if (field != null) glideTo(field.x + .5f, field.y + .5f) else glideTo(11f, 11f)
            }, modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).size(48.dp),
                shape = CircleShape, color = Look.Cream, shadowElevation = 5.dp) {
                Icon(Icons.Rounded.MyLocation, "Return to fields", Modifier.padding(12.dp), tint = Look.Plum)
            }
        }
        FarmPanels(Modifier.align(Alignment.BottomCenter).padding(8.dp).widthIn(max = 470.dp), panel, now, seed, ghost, wide, { panel = it }, { seed = it; store.playTap() }, ::make, ::send, { now = FarmTown.swapOrder(now, it.id) ?: now; store.playEffect(FoleyEffect.CARD_SLIDE) }, ::load,
            { k -> if (now.coins < FarmTown.priceOf(now, k)) { store.playEffect(FoleyEffect.SUGAR_NO); store.showToast("${FarmTown.priceOf(now, k) - now.coins} more coins needed. Send the truck!") } else { val c = iso().ground(Offset(room.width / 2, room.height * .4f)); lift(k.id, 0, c.x.toInt(), c.y.toInt()) } }, { t -> lift(t.kind, t.id, t.x, t.y) }, ::put, { ghost = null; panel = FarmPanel.None; store.playTap() }, ::clearAway, ::buyLand, ::showGoal)
    }
}

// ==================== DRAWING THE TOWN ====================

private fun DrawScope.drawTown(i: Iso, s: FarmState, order: List<FarmThing>, book: SpriteBook, ink: TextMeasurer, t: Float, ms: Long, night: Boolean, pops: Map<Int, Float>, ghost: FarmGhost?, label: Pair<Int, Float>?, truckAt: Float, trainAt: Float, leftLoad: List<Pair<Int, Boolean>>, sowing: Boolean, reduced: Boolean) {
    val u = i.u; val dp = density; val glows = ArrayList<Triple<Offset, Float, Float>>()
    fun show(x: Float, y: Float, r: Float): Boolean { val p = i.p(x, y); return p.x > -r * 2 * u && p.x < size.width + r * 2 * u && p.y > -r * u && p.y < size.height + r * 3.2f * u }
    drawLand(i, s, t, ::show)
    if (sowing) for (f in s.things) if (f.kind == "field" && f.crop < 0) { val c = i.p(f.x + .5f, f.y + .5f, .05f); drawOval(Color.White, c - Offset(u * .5f, u * .25f), Size(u, u * .5f), .35f + .25f * wave(t * .9f), Stroke(u * .05f)) }
    // Buildings are painted once per size step and stamped after that.
    val su = floatArrayOf(12f, 18f, 26f, 36f, 52f).firstOrNull { it * dp >= u * .94f }?.times(dp) ?: (52f * dp); val k = u / su
    fun stamp(kind: String, look: Int, x: Float, y: Float, w: Int, d: Int, alpha: Float = 1f, squash: Float = 1f, tint: ColorFilter? = null) {
        val tall = farmHeight(kind); val o = Offset((d + .6f) * su, (tall * Iso.RISE + .4f) * su); val at = i.p(x, y); val foot = i.p(x + w / 2f, y + d / 2f)
        withTransform({ if (squash != 1f) scale(2f - squash, squash, foot) }) { book.draw(this, "$kind$look$night$su", at - o * k, (w + d + 2.2f) * su, o.y + ((w + d) / 2f + .5f) * su, k, alpha, tint) { val iso = Iso(su, o); when (kind) { "bush" -> drawBush(iso.p(.5f, .5f), su * .9f); "rock" -> drawRock(iso.p(.5f, .5f), su * .8f); else -> drawFarmThing(iso, kind, look, night) } } }
    }
    class Mover(val x: Float, val y: Float, val draw: () -> Unit)
    val movers = ArrayList<Mover>(); val people = minOf(16, 4 + FarmTown.people(s) / 6)
    for (n in 0 until people) { val w = walker(n, if (reduced) 0f else t); if (show(w.x, w.y, 1f)) movers += Mover(w.x, w.y) { drawPerson(i.p(w.x, w.y), u * .99f, Folk[n % Folk.size].let { if (n == 0) Person(it.skin, it.hair, it.top, it.legs, it.hairdo, 1) else it }, t * (.86f + n % 4 * .14f), !reduced, w.dx < 0f || w.dy < 0f, w.dy > 0f || w.dx < 0f) } }
    walker(0, (if (reduced) 0f else t) - 1.6f).let { w -> movers += Mover(w.x + .1f, w.y) { drawDog(i.p(w.x + .1f, w.y), u * .62f, if (reduced) 0f else t * 2.6f, w.dy > 0f || w.dx < 0f, happy = t) } }
    if (!s.endless) {
        val a = t - truckAt; val y = when { a < 6f -> 9.2f + 11.5f * soft(a / 6f).let { it * it }; a < 8f -> 99f; a < 12f -> -1.5f + 10.7f * (1f - (1f - (a - 8f) / 4f).let { it * it }); else -> 9.2f }; val fade = if (y > 18f) ((20.6f - y) / 2.6f).coerceIn(0f, 1f) else if (y < 0f) ((y + 1.5f) / 1.5f).coerceIn(0f, 1f) else 1f
        if (fade > .02f) movers += Mover(13.6f, y + 1.4f) { val bump = if (a < 12f) 0f else wave(t * 3f) * u * .008f; withTransform({ translate(0f, bump); if (fade < 1f) scale(fade, fade, i.p(13.4f, y + .7f)) }) { drawFarmTruck(i, 13.1f, y, a < 6f) } }
        movers += Mover(13.0f, 11.4f) { val c = i.p(12.96f, 11.2f); stick(c, c - Offset(0f, u * .9f), u * .07f, Color(0xFF8A5A3A)); val b = c - Offset(0f, u * 1.1f); drawRoundRect(Color(0xFF7C4E31), b - Offset(u * .42f, u * .32f), Size(u * .84f, u * .64f), CornerRadius(u * .08f)); drawRoundRect(Color(0xFFFFF4DE), b - Offset(u * .35f, u * .25f), Size(u * .70f, u * .50f), CornerRadius(u * .05f)); for (q in 0..2) { drawLine(Color(0xFFB59B7D), b + Offset(-u * .10f, u * (-.14f + q * .14f)), b + Offset(u * .26f, u * (-.14f + q * .14f)), u * .04f, StrokeCap.Round); drawCircle(listOf(Color(0xFFE8504F), Color(0xFFFFC43D), Color(0xFF4DB974))[q], u * .05f, b + Offset(-u * .22f, u * (-.14f + q * .14f))) } }
    }
    val after = HashMap<Int, ArrayList<Mover>>(); for (m in movers) { var rank = -1; order.forEachIndexed { n, b -> if (abs((b.x + b.w() / 2f - b.y - b.d() / 2f) - (m.x - m.y)) < (b.w() + b.d()) / 2f + 1f && (b.x + b.w() <= m.x + .05f || b.y + b.d() <= m.y + .05f) && !(b.x >= m.x && b.y + b.d() > m.y) && !(b.y >= m.y && b.x + b.w() > m.x)) rank = n }; after.getOrPut(rank) { ArrayList() } += m }
    fun walk(n: Int) { after[n]?.sortedBy { it.x + it.y }?.forEach { it.draw() } }
    walk(-1)
    order.forEachIndexed { n, b ->
        if (show(b.x + b.w() / 2f, b.y + b.d() / 2f, (b.w() + b.d()) / 2f + 1f) && b.id != ghost?.id) {
            if (b.kind == "field") {
                val g = FarmTown.growth(b, ms); val stage = if (g >= 1f) 4 else if (g > .66f) 3 else if (g > .33f) 2 else if (g > .08f) 1 else 0; val c = i.p(b.x + .5f, b.y + .5f, .05f); val o = Offset(su * 1.1f, su * 1.5f)
                val sway = if (!reduced && stage > 1) wave(t * .22f + b.x * .17f + b.y * .11f) * 1.6f else 0f; withTransform({ rotate(sway, c + Offset(0f, u * .2f)) }) { book.draw(this, "crop${b.crop}$stage$su", c - o * k, su * 2.2f, su * 2.1f, k) { drawCrop(b.crop, stage, o, su) } }
                if (stage == 4) { val q = (t * .5f + (b.x * 37 + b.y * 17) % 10 * .1f) % 1f; if (q < .35f) { val r = u * .13f * sin(q / .35f * PI.toFloat()); val p = c + Offset(u * ((b.x * 13 + b.y * 7) % 7 - 3) * .12f, -u * .65f); drawLine(Color.White, p - Offset(r, 0f), p + Offset(r, 0f), u * .035f, StrokeCap.Round); drawLine(Color.White, p - Offset(0f, r), p + Offset(0f, r), u * .035f, StrokeCap.Round) } }
            } else {
                val since = t - (pops[b.id] ?: -9f); val squash = if (!reduced && since < .5f) 1f - .16f * kotlin.math.cos(since * 22f) * (1f - since * 2f) else 1f
                stamp(b.kind, if (b.kind in listOf("cottage", "townhouse", "flats", "flowers")) b.id % 4 else 0, b.x.toFloat(), b.y.toFloat(), b.w(), b.d(), squash = squash)
                if (b.id > 0) drawFarmLife(Iso(u, i.p(b.x.toFloat(), b.y.toFloat())), b.kind, b.id, t, b.queue.isNotEmpty())
                if (night && b.id > 0) { val c = i.p(b.x + b.w() / 2f, b.y + b.d() / 2f, .5f); if (b.kind == "lamp") glows += Triple(i.p(b.x + .5f, b.y + .5f, 1.2f), u * 1.9f, .62f) else if (FarmTown.kind(b.kind).group in listOf(1, 2, 4, 0) && b.kind !in listOf("pond", "fountain", "cows", "sheep")) glows += Triple(c + Offset(0f, u * .3f), u * (b.w() + b.d()) * .46f, .30f) }
            }
        }
        walk(n)
    }
    // ---------- station and train ----------
    if (!s.endless && s.level >= 3) {
        isoBox(i, 20.35f, 5.4f, 0f, .62f, 6.2f, .12f, Color(0xFFE3D3C0)); for (q in floatArrayOf(6.2f, 8.4f)) for (x in floatArrayOf(20.45f, 20.80f)) isoBox(i, x, q, .12f, .07f, .07f, .78f, Color(0xFF6E8FC7)); isoGable(i, 20.35f, 6.0f, .88f, .62f, 2.7f, .24f, Color(0xFFD9574C), Color(0xFFFFF1DC), alongX = false, over = .10f, rows = 3)
        val a = t - trainAt; val here = s.wagons.isNotEmpty(); val y = if (here) (if (a < 5f) 12.6f - 30f * (1f - a / 5f).let { it * it } else 12.6f) else if (a < 9f) 12.6f + 1.0f * a * a * .5f else 99f
        if (y < 60f) drawFarmTrain(i, RAIL + .02f, y, if (here) s.wagons.map { it.good to it.full } else leftLoad, t, !here || a < 5f)
    }
    // ---------- the building in the hand ----------
    if (ghost != null) {
        val g = FarmTown.kind(ghost.kind); val fits = FarmTown.fits(s, ghost.kind, ghost.x, ghost.y, ghost.id); val col = if (fits) Color(0xFF4CD07D) else Color(0xFFFF5A5F)
        for (b in s.land) { val x0 = b % 3 * 7; val y0 = b / 3 * 7; for (q in 0..6) { drawLine(Color.White, i.p(x0 + q.toFloat(), y0.toFloat()), i.p(x0 + q.toFloat(), y0 + 6f), 1.2f * dp, alpha = .35f); drawLine(Color.White, i.p(x0.toFloat(), y0 + q.toFloat()), i.p(x0 + 6f, y0 + q.toFloat()), 1.2f * dp, alpha = .35f) } }
        poly(col.copy(alpha = .55f), i.p(ghost.x.toFloat(), ghost.y.toFloat()), i.p(ghost.x + g.w.toFloat(), ghost.y.toFloat()), i.p(ghost.x + g.w.toFloat(), ghost.y + g.d.toFloat()), i.p(ghost.x.toFloat(), ghost.y + g.d.toFloat()))
        val up = u * (.16f + .05f * wave(t * .8f)); withTransform({ translate(0f, -up) }) { if (ghost.kind == "field") drawSoil(i, ghost.x.toFloat(), ghost.y.toFloat(), false) else stamp(ghost.kind, if (ghost.id > 0) ghost.id % 4 else s.next % 4, ghost.x.toFloat(), ghost.y.toFloat(), g.w, g.d, .92f, tint = if (fits) null else ColorFilter.tint(Color(0xFFFF8A8A), BlendMode.Modulate)) }
        val c = i.p(ghost.x + g.w / 2f, ghost.y + g.d / 2f); for ((x, y) in listOf(1f to 0f, -1f to 0f, 0f to 1f, 0f to -1f)) { val q = c + Offset((x - y) * u * (g.w * .5f + .55f), (x + y) * u * .5f * (g.w * .5f + .55f)); val d = Offset((x - y) * u * .20f, (x + y) * u * .10f); val n = Offset(-d.y, d.x); poly(Color.White, q + d * 1.4f, q + n * 1.2f, q - n * 1.2f) }
    }
    if (night) { nightVeil(); for ((c, r, a) in glows) lampGlow(c, r, a) }
    // ---------- clouds, seen only from high up ----------
    val high = (1f - (u / dp - 15f) / 10f).coerceIn(0f, 1f); for (n in 0..4) { val x = ((t * .22f + n * 11.3f) % 60f) - 30f; val y = n * 5.1f - 1f; val p = Offset(i.o.x + x * u, i.o.y + y * u); withTransform({ scale(1f, .38f, p + Offset(0f, u * 4f)) }) { val c = p + Offset(0f, u * 4f); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF123B2A).copy(alpha = .13f), Color(0xFF123B2A).copy(alpha = .09f), Color.Transparent), c, u * 3.2f), u * 3.2f, c) }; if (high > 0f) puffyCloud(p, u * 1.1f, .85f * high) }
    // ---------- signs and bubbles ----------
    fun pill(c: Offset, words: String, good: Int = -1, part: Float = -1f, fill: Color = Color(0xFFFFFCF5)) { val h = 26f * dp; val w = (if (good >= 0) 30f else 12f) * dp + words.length * 8.2f * dp + 8f * dp; drawRoundRect(Color(0xFF2A1650).copy(alpha = .25f), c - Offset(w / 2, h / 2 - 2f * dp), Size(w, h), CornerRadius(h / 2)); drawRoundRect(fill, c - Offset(w / 2, h / 2), Size(w, h), CornerRadius(h / 2)); if (part >= 0f) drawArc(Color(0xFF4CB86B), -90f, 360f * part, false, c + Offset(-w / 2 + 2f * dp, -h / 2 + 2f * dp), Size(h - 4f * dp, h - 4f * dp), style = Stroke(3f * dp, cap = StrokeCap.Round)); if (good >= 0) drawGood(good, c + Offset(-w / 2 + h / 2, 0f), 8f * dp); worldText(ink, words, c + Offset(if (good >= 0) h * .42f else 0f, 0f), 13f * dp, Color(0xFF3F1B45), null) }
    if (ghost == null) {
        if (!s.endless) { val price = FarmTown.landPrice(s); for (b in 0..8) if (b !in s.land) { val c = i.p(b % 3 * 7 + 3f, b / 3 * 7 + 3f); if (c.x < -u * 2 || c.x > size.width + u * 2 || c.y < 0f || c.y > size.height + u * 2) continue; val can = s.coins >= price; stick(c, c - Offset(0f, u * .9f), u * .09f, Color(0xFF8A5A3A)); val q = c - Offset(0f, maxOf(u * 1.1f, 16f * dp)); val w = 30f * dp + price.toString().length * 10f * dp; val h = 30f * dp; drawRoundRect(Color(0xFF6B4128), q - Offset(w / 2 + 3f * dp, h / 2 + 2f * dp), Size(w + 6f * dp, h + 6f * dp), CornerRadius(9f * dp)); drawRoundRect(if (can) Color(0xFFDDF6C6) else Color(0xFFFFF0D6), q - Offset(w / 2, h / 2), Size(w, h), CornerRadius(7f * dp)); drawCoin(q + Offset(-w / 2 + 14f * dp, 0f), 9f * dp); worldText(ink, "$price", q + Offset(10f * dp, 0f), 15f * dp, Color(0xFF3F1B45), null) } }
        val bob = if (reduced) 0f else wave(t * .55f) * u * .05f
        for (b in order) if (b.id > 0 && b.kind != "field") { val c = i.p(b.x + b.w() / 2f, b.y + b.d() / 2f, farmHeight(b.kind) * .92f + .25f); val r = maxOf(u * .42f, 15f * dp); if (b.ready.isNotEmpty()) { bubble(c + Offset(0f, bob), r); drawGood(b.ready[0], c + Offset(0f, bob), r * .66f); if (b.ready.size > 1) { drawCircle(Color(0xFF7A3E8E), r * .42f, c + Offset(r * .8f, bob - r * .7f)); worldText(ink, "${b.ready.size}", c + Offset(r * .8f, bob - r * .7f), r * .52f, rim = null) } } else if (b.queue.isNotEmpty() && u > 16f * dp) pill(c, "${FarmTown.jobLeft(b, ms)} s", b.queue[0], FarmTown.jobPart(b, ms)) }
        if (!s.endless) { val r = maxOf(u * .42f, 15f * dp); val truck = t - truckAt > 12f; if (truck && s.orders.any { FarmTown.has(s, it.wants) }) { val c = i.p(13.4f, 10f, 1.35f) + Offset(0f, bob); bubble(c, r, Color(0xFFDDF6C6)); drawCoin(c, r * .62f) }
            if (s.level >= 3 && s.wagons.any { !it.full && FarmTown.has(s, mapOf(it.good to it.count)) } && t - trainAt > 5f) { val w = s.wagons.first { !it.full && FarmTown.has(s, mapOf(it.good to it.count)) }; val c = i.p(RAIL + .3f, 10f, 1.4f) + Offset(0f, bob); bubble(c, r, Color(0xFFDDF6C6)); drawGood(w.good, c, r * .62f) } }
        label?.let { (id, at) -> if (t - at < 2.6f) s.things.firstOrNull { it.id == id && it.crop >= 0 }?.let { f -> val left = FarmTown.left(f, ms); pill(i.p(f.x + .5f, f.y + .5f, 1.1f), if (left > 0) "$left s" else "Ripe!", f.crop, FarmTown.growth(f, ms)) } }
        // A pointing arrow over the very first things to do.
        if (s.level == 1 && !s.endless) { val goal = s.goals.firstOrNull { it.kind == "grow" && it.have < it.count }
            val aim = goal?.let { g -> s.things.firstOrNull { it.crop == g.what && FarmTown.growth(it, ms) >= 1f }
                ?: s.things.firstOrNull { it.kind == "field" && it.crop < 0 && sowing } }
            if (aim != null) { val c = i.p(aim.x + .5f, aim.y + .5f, 1.0f) - Offset(0f, u * (.25f + .18f * abs(wave(t * .6f)))); for ((g, q) in listOf(1.22f to Color(0xFF7A3E8E), 1f to Color(0xFFFFD45E))) { drawRoundRect(q, c + Offset(-u * .13f * g, -u * .70f - u * .05f * (g - 1) * 5), Size(u * .26f * g, u * .52f), CornerRadius(u * .06f)); poly(q, c + Offset(-u * .34f * g, -u * .28f - u * .05f * (g - 1) * 3), c + Offset(u * .34f * g, -u * .28f - u * .05f * (g - 1) * 3), c + Offset(0f, u * .10f * g)) } } }
    }
}

// ==================== CARDS ====================

@Composable
private fun GoodIcon(good: Int, size: Dp, modifier: Modifier = Modifier) = Canvas(modifier.size(size)) { drawGood(good, center, this.size.width * .46f) }
@Composable
private fun CoinText(n: Int, modifier: Modifier = Modifier, color: Color = Look.Ink, size: Int = 15) = Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) { Canvas(Modifier.size((size + 3).dp)) { drawCoin(center, this.size.width * .48f) }; Text(grouped(n), color = color, fontSize = size.sp, lineHeight = (size + 3).sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false) }

@Composable
private fun FarmTop(m: Modifier, s: FarmState, finished: Boolean, onGoal: (FarmGoal) -> Unit) = Surface(m, shape = RoundedCornerShape(24.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 8.dp) {
    @Composable fun Goals(m: Modifier) { if (s.endless) Column(m.padding(6.dp)) { Text("Build freely", fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.Black); Text("Everything is free here", fontSize = 13.sp, color = Look.InkSoft) }
        else Column(m) { s.goals.forEach { g -> val have = FarmTown.have(s, g); val ok = have >= g.count || finished
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(enabled = !ok, onClickLabel = "Show me") { onGoal(g) }.heightIn(min = 27.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(20.dp).clip(CircleShape).background(if (ok) Look.Leaf else Look.CreamDeep), contentAlignment = Alignment.Center) { if (ok) Icon(Icons.Rounded.Check, null, Modifier.size(15.dp), tint = if (Look.dark) Color(0xFF12301F) else Color.White) else Canvas(Modifier.size(20.dp)) { drawArc(Color(0xFFF2385F), -90f, 360f * have / g.count, true) } }
                Text(FarmTown.words(g), Modifier.weight(1f).padding(start = 8.dp), fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, color = if (ok) Look.InkSoft else Look.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("$have/${g.count}", fontSize = 14.sp, fontWeight = FontWeight.Black, color = if (ok) Look.Leaf else Look.Accent, maxLines = 1, softWrap = false)
            } } } }
    @Composable fun Coins() { if (!s.endless) { val shown by animateIntAsState(s.coins, tween(600)); CoinText(shown, color = Color.White, size = if (s.coins > 99_999) 14 else 16) } }
    @Composable fun People() = Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics { contentDescription = "${FarmTown.people(s)} people" }) { Icon(Icons.Rounded.Group, null, Modifier.size(18.dp), tint = Color.White); Text(" ${FarmTown.people(s)}", color = Color.White, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Black) }
    // Where there is little width the goals need all of it, and the coins go underneath.
    BoxWithConstraints { if (maxWidth < 350.dp) Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) { Goals(Modifier.fillMaxWidth()); Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Look.Plum).padding(horizontal = 14.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) { Coins(); People() } }
        else Row(Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Goals(Modifier.weight(1f)); Column(Modifier.widthIn(min = 76.dp).clip(RoundedCornerShape(18.dp)).background(Look.Plum).padding(horizontal = 10.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) { Coins(); People() } } }
}

@Composable
private fun FarmPanels(modifier: Modifier, panel: FarmPanel, s: FarmState, seed: Int, ghost: FarmGhost?, wide: Boolean, open: (FarmPanel) -> Unit, pick: (Int) -> Unit, make: (FarmThing, Int) -> Unit, send: (FarmOrder) -> Unit, other: (FarmOrder) -> Unit, load: (Int) -> Unit, build: (FarmKind) -> Unit, lift: (FarmThing) -> Unit, put: () -> Unit, cancel: () -> Unit, away: () -> Unit, land: (Int) -> Unit, goal: (FarmGoal) -> Unit) {
    AnimatedContent(panel, modifier, transitionSpec = { (slideInVertically(spring(.8f, 500f)) { it } + fadeIn()) togetherWith (slideOutVertically(tween(160)) { it } + fadeOut(tween(160))) }, contentKey = { if (it is FarmPanel.Build) "build" else it.toString() }, contentAlignment = Alignment.BottomCenter) { p ->
        if (p == FarmPanel.None) { Spacer(Modifier.fillMaxWidth()); return@AnimatedContent }
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(26.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 12.dp) { Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            @Composable fun head(title: String, more: String? = null, extra: (@Composable RowScope.() -> Unit)? = null) = Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f).padding(start = 4.dp)) { Text(title, fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis); if (more != null) Text(more, fontSize = 13.sp, lineHeight = 17.sp, color = Look.InkSoft) }; extra?.invoke(this); LookIcon(Icons.Rounded.Close, "Close", size = 40.dp, plain = true) { if (p == FarmPanel.Placing) cancel() else open(FarmPanel.None) } }
            when (p) {
                FarmPanel.Seeds -> { head("What shall grow here?", "Pick one, then swipe over empty fields"); Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { FarmTown.recipes("field").forEach { g -> val ok = FarmTown.canGrow(s, g.id); val on = g.id == seed
                    Surface(onClick = { pick(g.id) }, enabled = ok, shape = RoundedCornerShape(18.dp), color = if (on) Color(0xFFFFD45E) else Look.CreamDeep, contentColor = if (on) Color(0xFF3F1B45) else Look.Ink) { Column(Modifier.width(78.dp).padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) { if (ok) GoodIcon(g.id, 38.dp) else Icon(Icons.Rounded.Lock, null, Modifier.size(38.dp).padding(7.dp), tint = Look.InkSoft); Text(if (ok) "${g.seconds} s" else "Level ${g.level}", fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold); if (ok && !s.endless) Text("${s.barn[g.id] ?: 0} in barn", fontSize = 13.sp, lineHeight = 16.sp, maxLines = 1, softWrap = false) } } } } }
                FarmPanel.Orders -> { head("Orders", "A lively town pays ${FarmTown.bonus(s)}% more"); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { s.orders.forEach { o -> val ready = FarmTown.has(s, o.wants)
                    Surface(Modifier.weight(1f), shape = RoundedCornerShape(18.dp), color = Look.CreamDeep, contentColor = Look.Ink) { Column(Modifier.padding(7.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) { Canvas(Modifier.size(38.dp).clip(CircleShape).background(Color(0xFFB9E3F2))) { drawPerson(Offset(size.width / 2, size.height * 2.02f), size.width * 2.15f, Folk[o.who], floor = false) }; Spacer(Modifier.weight(1f)); LookIcon(Icons.Rounded.Autorenew, "Another order instead", size = 36.dp, plain = true) { other(o) } }
                        Column(Modifier.height(78.dp), verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)) { o.wants.forEach { (g, n) -> val have = (s.barn[g] ?: 0); Row(Modifier.semantics { contentDescription = "$n ${FarmTown.Goods[g].many}, you have $have" }, verticalAlignment = Alignment.CenterVertically) { GoodIcon(g, 24.dp); Text(" ${minOf(have, n)}/$n", fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Black, color = if (have >= n) Look.Leaf else Look.Ink) } } }
                        Surface(onClick = { send(o) }, Modifier.fillMaxWidth().height(42.dp).semantics { contentDescription = "Send for ${FarmTown.pay(s, o)} coins" }, shape = RoundedCornerShape(14.dp), color = if (ready) Look.Plum else Look.Cream) { Box(contentAlignment = Alignment.Center) { CoinText(FarmTown.pay(s, o), color = if (ready) Color.White else Look.InkSoft) } }
                    } } } } }
                FarmPanel.Train -> { head("The train", if (s.level < 3) "The railway opens at level 3" else if (s.wagons.isEmpty()) "It is on its way and will be back soon" else "Fill all three wagons for a big reward") { if (s.wagons.isNotEmpty()) CoinText(FarmTown.trainPay(s), Modifier.padding(end = 6.dp)) }
                    if (s.wagons.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { s.wagons.forEachIndexed { k, w -> val have = s.barn[w.good] ?: 0; val ok = w.full || have >= w.count; Surface(onClick = { if (!w.full) load(k) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(18.dp), color = if (w.full) Look.Leaf.copy(alpha = .25f) else Look.CreamDeep, contentColor = Look.Ink) { Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) { GoodIcon(w.good, 44.dp); Text(if (w.full) "Full" else "${minOf(have, w.count)}/${w.count}", fontSize = 16.sp, fontWeight = FontWeight.Black, color = if (ok) Look.Leaf else Look.Ink); Box(Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(12.dp)).background(if (w.full) Color.Transparent else if (ok) Look.Plum else Look.Cream), contentAlignment = Alignment.Center) { if (w.full) Icon(Icons.Rounded.Check, "Full", tint = Look.Leaf) else Text("Load", color = if (ok) Color.White else Look.InkSoft, fontSize = 14.sp, fontWeight = FontWeight.Bold) } } } } } }
                FarmPanel.Barn -> { head("In the barn"); if (s.barn.isEmpty()) Text("Nothing yet. Harvest a ripe field and it lands here.", Modifier.padding(4.dp), fontSize = 14.sp, color = Look.InkSoft) else s.barn.entries.sortedBy { it.key }.chunked(5).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { row.forEach { (g, n) -> Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Look.CreamDeep).padding(5.dp).semantics { contentDescription = "$n ${FarmTown.Goods[g].many}" }, horizontalAlignment = Alignment.CenterHorizontally) { GoodIcon(g, 32.dp); Text("$n", fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Black) } }; repeat(5 - row.size) { Spacer(Modifier.weight(1f)) } } } }
                is FarmPanel.Build -> { Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.weight(1f)) { B5ModePills(listOf("Work", "Homes", "Town", "Nature"), p.tab) { open(FarmPanel.Build(it)) } }; LookIcon(Icons.Rounded.Close, "Close", size = 40.dp, plain = true) { open(FarmPanel.None) } }
                    key(p.tab) { Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { FarmTown.Kinds.filter { it.group == p.tab && !(s.endless && it.group == 0 && it.id !in listOf("field", "cows", "sheep", "coop")) }.sortedBy { if (FarmTown.canBuild(s, it)) 0 else 1 }.forEach { k -> val ok = FarmTown.canBuild(s, k); val price = FarmTown.priceOf(s, k); val rich = s.coins >= price
                        Surface(onClick = { build(k) }, enabled = ok, shape = RoundedCornerShape(18.dp), color = Look.CreamDeep, contentColor = Look.Ink) { Column(Modifier.width(108.dp).padding(7.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Canvas(Modifier.size(94.dp, 78.dp)) { val tall = farmHeight(k.id); val u = minOf(size.width / (k.w + k.d + .5f), size.height / ((k.w + k.d) / 2f + tall * 1.1f + .1f)); val i = Iso(u, Offset(size.width / 2 + (k.d - k.w) * u / 2f, size.height - (k.w + k.d) / 2f * u - u * .05f)); if (k.id == "field") { drawSoil(i, 0f, 0f, false); drawCrop(0, 4, i.p(.5f, .5f), u) } else { drawFarmThing(i, k.id, 1, Look.dark); drawFarmLife(i, k.id, 1, 2f, false) }; if (!ok) drawRect(Look.CreamDeep.copy(alpha = .62f)) }
                            Text(k.name, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false); if (!ok) Text("Level ${k.level}", fontSize = 13.sp, lineHeight = 18.sp, color = Look.InkSoft) else if (!s.endless) CoinText(price, color = if (rich) Look.Ink else Look.Berry, size = 14)
                        } } } } } }
                is FarmPanel.Thing -> { val t = s.things.firstOrNull { it.id == p.id }; if (t == null) Spacer(Modifier) else { val k = FarmTown.kind(t.kind); val maker = FarmTown.recipes(t.kind)
                    head(k.name, when { maker.isNotEmpty() -> if (t.ready.size + t.queue.size >= FarmTown.SLOTS) "All places are taken" else "What shall be made?"; k.people > 0 -> "${k.people} people live here"; k.joy > 0 -> "Orders pay ${k.joy}% more"; else -> "A pretty spot" }) { QuietButton({ lift(t) }) { Text("Move", fontWeight = FontWeight.Bold, fontSize = 14.sp) } }
                    if (maker.isNotEmpty() && !s.endless) { Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(start = 4.dp)) { val all = t.ready + t.queue; for (n in 0 until FarmTown.SLOTS) Box(Modifier.size(38.dp).clip(CircleShape).background(if (n < t.ready.size) Look.Leaf.copy(alpha = .3f) else Look.CreamDeep), contentAlignment = Alignment.Center) { all.getOrNull(n)?.let { GoodIcon(it, 28.dp) } } }
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { maker.forEach { g -> val ok = g.level <= s.level; val can = ok && FarmTown.has(s, g.from); Surface(onClick = { make(t, g.id) }, enabled = ok, shape = RoundedCornerShape(18.dp), color = Look.CreamDeep, contentColor = Look.Ink) { Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { if (ok) GoodIcon(g.id, 46.dp) else Icon(Icons.Rounded.Lock, null, Modifier.size(46.dp).padding(9.dp), tint = Look.InkSoft)
                            Column { Text(if (ok) g.name.replaceFirstChar { it.uppercase() } else "Level ${g.level}", fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Black); if (ok) { Row(verticalAlignment = Alignment.CenterVertically) { g.from.forEach { (f, n) -> GoodIcon(f, 20.dp); Text("${minOf(n, s.barn[f] ?: 0)}/$n ", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if ((s.barn[f] ?: 0) >= n) Look.Leaf else Look.Berry) } }; Text("${g.seconds} s", fontSize = 13.sp, lineHeight = 16.sp, color = if (can) Look.Accent else Look.InkSoft, fontWeight = FontWeight.Bold) } } } } } } } } }
                is FarmPanel.Land -> { val price = FarmTown.landPrice(s); head("More land", "Clear the woods and build here"); Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { CoinText(price, Modifier.weight(1f).padding(start = 6.dp), if (s.coins >= price) Look.Ink else Look.Berry, 20); LookButton(if (s.coins >= price) "Open it" else "${grouped(price - s.coins)} to go", quiet = s.coins < price, height = 46.dp) { land(p.block) } } }
                FarmPanel.Placing -> { val g = ghost; val k = g?.let { FarmTown.kind(it.kind) }; if (g != null && k != null) { head(k.name, "Drag it to a free place") { if (g.id == 0 && !s.endless) CoinText(FarmTown.priceOf(s, k), Modifier.padding(end = 4.dp)) }; Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { if (g.id > 0 && k.group != 4) LookButton("Put away", Modifier.weight(1f), quiet = true, height = 46.dp, onClick = away); LookButton(if (g.id == 0) "Build here" else "Put here", Modifier.weight(1.2f), height = 46.dp, onClick = put) } } else Spacer(Modifier.height(4.dp)) }
                else -> {}
            }
        } }
    }
}

// ==================== COVER AND GUIDE ====================

/** A little farm in one picture. */
internal fun DrawScope.drawFarmCover(@Suppress("UNUSED_PARAMETER") ink: TextMeasurer) {
    val s = minOf(size.width * .86f, size.height * .86f); val u = s * .17f; val i = Iso(u, Offset(size.width * .50f, size.height * .50f - u * 1.35f))
    val side = Color(0xFF9A6A42); val lo = -.25f; val hi = 4.05f
    patch(i.p(lo, hi), i.p(hi, hi), i.p(hi, hi, -.5f), i.p(lo, hi, -.5f), Brush.verticalGradient(listOf(side.warm(.2f), side), i.p(hi, hi).y - u, i.p(hi, hi).y + u)); patch(i.p(hi, hi), i.p(hi, lo), i.p(hi, lo, -.5f), i.p(hi, hi, -.5f), side.dim(.25f)); patch(i.p(lo, lo), i.p(hi, lo), i.p(hi, hi), i.p(lo, hi), Brush.linearGradient(listOf(Color(0xFFB7E68C), Color(0xFF7FC460)), i.p(0f, 0f), i.p(4f, 4f)))
    drawFarmThing(Iso(u, i.p(-.1f, 1.5f)), "windmill", 0, Look.dark); drawFarmLife(Iso(u, i.p(-.1f, 1.5f)), "windmill", 0, 1.2f, false); drawFarmThing(Iso(u, i.p(.7f, -.2f)), "barn", 0, Look.dark)
    for (y in 2..3) for (x in 1..3) { drawSoil(i, x + .0f, y + .0f, false) }; for (y in 2..3) for (x in 1..3) drawCrop(listOf(0, 4, 5)[(x + y) % 3], 4, i.p(x + .5f, y + .5f, .05f), u)
    drawCow(i.p(3.5f, 1.3f), u * 1.15f, left = true); drawPerson(i.p(.6f, 3.65f), u * 1.25f, Folk[0].let { Person(it.skin, it.hair, it.top, it.legs, 0, 1) }, hands = 2)
}

private fun DrawScope.guideFields(u: Float, o: Offset, stage: (Int) -> Int, crop: Int): Iso { val i = Iso(u, o); patch(i.p(-.3f, -.3f), i.p(3.3f, -.3f), i.p(3.3f, 2.3f), i.p(-.3f, 2.3f), Color(0xFF93D06F)); for (n in 0..5) drawSoil(i, n % 3f, (n / 3).toFloat(), false); for (n in 0..5) if (stage(n) >= 0) drawCrop(crop, stage(n), i.p(n % 3 + .5f, n / 3 + .5f, .05f), u); return i }

internal val FarmTownGuide = pausing(listOf(
    GuidePage("Swipe to harvest", "Ripe fields sparkle. Swipe over them, then pick a seed and swipe again to plant.", 5f) { t, _ ->
        val u = minOf(size.width / 6.2f, size.height / 4.6f); val o = Offset(size.width / 2 - u * .5f, size.height * .24f)
        fun row(n: Int) = .7f + n * .22f
        fun again(n: Int) = 2.7f + n * .22f
        val i = guideFields(u, o, { n -> if (t < row(n)) 4 else if (t < again(n)) -1 else ((t - again(n)) * 1.6f).toInt().coerceAtMost(3) }, 0)
        for (n in 0..5) { val k = (t - row(n)) / .7f; if (k in 0f..1f) { val a = i.p(n % 3 + .5f, n / 3 + .5f, .4f); val b = Offset(size.width * .9f, size.height * .12f); drawGood(0, a + (b - a) * soft(k) - Offset(0f, sin(k * PI.toFloat()) * u), u * .36f) } }
        val f = if (t < 2.4f) ((t - .7f) / 1.1f).coerceIn(0f, 1f) else ((t - 2.7f) / 1.1f).coerceIn(0f, 1f); val x = (f * 2 % 1.0001f) * 2.2f + .4f; val y = if (f < .5f) .6f else 1.6f; drawFinger(i.p(x, y), u * .9f, 1f - soft(t, 4.1f, 4.5f), t in .6f..2f || t in 2.6f..4f)
    },
    GuidePage("Bake and make", "The hen house, the bakery and others turn your crops into eggs, bread and more.", 4f) { t, _ ->
        val u = minOf(size.width / 6f, size.height / 4.6f); val i = Iso(u, Offset(size.width * .62f, size.height * .42f)); drawFarmThing(i, "bakery", 0, Look.dark); drawFarmLife(i, "bakery", 0, t, t in 1f..3f)
        for (k in 0..1) { val q = soft(t, .2f + k * .25f, .9f + k * .25f); if (q < 1f) { val a = Offset(size.width * .14f, size.height * (.45f + k * .22f)); drawGood(0, a + (i.p(1f, 1.5f, .5f) - a) * q, u * .45f) } }
        if (t > 2.8f) { val q = soft(t, 2.8f, 3.2f); val c = i.p(1f, 1f, 2.4f); bubble(c, u * .5f * q); drawGood(9, c, u * .34f * q) }
    },
    GuidePage("Fill the truck and the train", "Every order pays coins. If you do not like an order, ask for another one.", 4f) { t, ink ->
        val u = minOf(size.width / 6.2f, size.height / 4.6f); val i = Iso(u, Offset(size.width * .56f, size.height * .16f)); patch(i.p(-.2f, -4f), i.p(1f, -4f), i.p(1f, 8f), i.p(-.2f, 8f), FarmRoad); val go = soft(t, 2.2f, 3.8f); drawFarmTruck(i, .08f, .6f + go * go * 4f, t > 1.2f)
        for ((k, g) in listOf(1, 9, 5).withIndex()) { val q = soft(t, .3f + k * .22f, 1f + k * .22f); if (q < 1f) { val a = Offset(size.width * .16f, size.height * (.30f + k * .22f)); drawGood(g, a + (i.p(.4f, 1.2f, .5f) - a) * q, u * .38f) } }
        if (t > 2.4f) { val q = soft(t, 2.4f, 3.4f); drawCoin(Offset(size.width * .80f, size.height * (.70f - .30f * q)), u * .34f, kotlin.math.cos(t * 6f)); worldText(ink, "+48", Offset(size.width * .80f, size.height * (.88f - .30f * q)), u * .42f, Color(0xFFFFE27A)) }
    },
    GuidePage("Build your own town", "Choose a house and drag it into place. Hold a building to move it whenever you like.", 4f) { t, _ ->
        val u = minOf(size.width / 7f, size.height / 4.8f); val i = Iso(u, Offset(size.width * .5f, size.height * .20f)); patch(i.p(0f, 0f), i.p(4f, 0f), i.p(4f, 4f), i.p(0f, 4f), Color(0xFF93D06F)); for (q in 0..4) { drawLine(Color.White, i.p(q.toFloat(), 0f), i.p(q.toFloat(), 4f), u * .03f, alpha = .4f); drawLine(Color.White, i.p(0f, q.toFloat()), i.p(4f, q.toFloat()), u * .03f, alpha = .4f) }
        val k = soft(t, .5f, 1.7f); val x = 2f * k; val y = 2f - 0f * k; val down = soft(t, 2f, 2.2f); drawFarmThing(Iso(u, i.p(0f, 0f)), "tree", 0, Look.dark); val up = (1f - down) * .3f; if (down < 1f) poly(Color(0xFF4CD07D).copy(alpha = .6f), i.p(x, y), i.p(x + 2f, y), i.p(x + 2f, y + 2f), i.p(x, y + 2f)); drawFarmThing(Iso(u, i.p(x, y, up)), "cottage", 0, Look.dark); if (t > 2.2f) drawPerson(i.p(3.2f - soft(t, 2.3f, 3.6f), 4.0f), u * .95f, Folk[2], t * 1.6f, t < 3.6f, left = true, hands = if (t > 3.6f) 2 else 0); drawFinger(i.p(x + 1.2f, y + 1.4f), u * .9f, 1f - soft(t, 2.2f, 2.6f), t in .4f..2f)
    }
))
