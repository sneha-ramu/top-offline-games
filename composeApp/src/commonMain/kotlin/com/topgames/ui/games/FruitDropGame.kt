package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochDay
import com.topgames.core.games.FruitBody
import com.topgames.core.games.FruitDrop
import com.topgames.core.games.FruitDropState
import com.topgames.core.games.FruitWorld
import com.topgames.ui.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val FRUIT_RATIO = FruitLayout.WIDE / FruitLayout.HIGH
private const val MARGIN = 1.62f

/** The two that met, melting into each other for a moment, with a ring of juice. */
private class FruitSplash(val kind: Int, val a: Offset, val b: Offset, val mid: Offset, var t: Float = 0f)

private fun DrawScope.putFruit(sprites: MatchSprites, kind: Int, c: Offset, r: Float, u: Float, turn: Float, mood: FruitMood, kx: Float = 1f, ky: Float = 1f, seen: Float = 1f) {
    val px = (FruitDrop.R[kind] * 2 * u).roundToInt().coerceAtLeast(6); val box = (px * MARGIN).roundToInt(); val m = Offset(box / 2f, box / 2f); val k = r * 2 * u / px
    val body = sprites.get("fruit$kind$mood", box) { sheet(m, px.toFloat()) { fruitBody(kind); fruitFace(kind, mood) } }; val light = sprites.get("gloss$kind", box) { sheet(m, px.toFloat()) { fruitLight(kind) } }
    rotate(turn * 180f / PI.toFloat(), c) { putSprite(body, c, box * k * kx, box * k * ky, seen) }; putSprite(light, c, box * k * kx, box * k * ky, seen)
}

@Composable
internal fun FruitDropGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { FruitDropBoard(game, state, store, endless) }
}

@Composable
private fun FruitDropBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val dark = Look.dark
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<FruitDropState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) }
    var now by remember(session) { mutableStateOf(saved ?: FruitDrop.new(level, if (state.dailyModeActive) currentEpochDay().toInt() else Random.nextInt(1, 1_000_000), endless)) }
    var world by remember(session) { mutableStateOf(FruitWorld(now.fruits)) }; var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val sprites = remember { MatchSprites() }
    var area by remember(session) { mutableStateOf(IntSize.Zero) }; var tick by remember(session) { mutableLongStateOf(0L) }; var moving by remember(session) { mutableStateOf(true) }; var wait by remember(session) { mutableFloatStateOf(0f) }
    var aim by remember(session) { mutableFloatStateOf(.5f) }; var hand by remember(session) { mutableFloatStateOf(.5f) }; var sway by remember(session) { mutableFloatStateOf(0f) }; val arrive = remember(session) { Animatable(1f) }; var picking by remember(session) { mutableStateOf(false) }; var aiming by remember(session) { mutableStateOf(false) }; val quake = remember(session) { Animatable(0f) }
    val splashes = remember(session) { ArrayList<FruitSplash>() }; var run by remember(session) { mutableStateOf(0) }; var since by remember(session) { mutableFloatStateOf(9f) }; var loud by remember(session) { mutableFloatStateOf(0f) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var cheering by remember(session) { mutableStateOf<Job?>(null) }
    fun shout(text: String) { cheering?.cancel(); cheering = scope.launch { cheer = text; delay(1000); cheer = null } }
    fun layout() = FruitLayout(Size(area.width.toFloat(), area.height.toFloat()))
    fun keep() { now = now.copy(fruits = world.list()) }
    fun wake() { moving = true; tick++ }

    // The box runs only while something in it moves.
    LaunchedEffect(session, moving, world) {
        if (!moving) return@LaunchedEffect
        var last = withFrameNanos { it }; var debt = 0f; var sinceSave = 0f
        while (moving) withFrameNanos { time ->
            val dt = ((time - last) / 1e9f).coerceIn(0f, .05f); last = time; debt += dt; since += dt; loud = (loud - dt).coerceAtLeast(0f); if (wait > 0f) wait -= dt; val l = layout(); var melted = false; var steps = 0
            val speed = aim - hand; hand += speed * (dt * 22f).coerceAtMost(1f); sway += (-speed * 2.2f - sway) * (dt * 9f).coerceAtMost(1f)
            while (debt >= 1f / 60 && steps < 3) { debt -= 1f / 60; steps++; world.step()
                for (b in world.bumps) if (loud <= 0f) { store.playClip("fruit_land.wav", (6 - b.kind).coerceIn(-5, 6), (b.speed * .28f).coerceIn(.12f, .6f)); loud = .09f }
                for (m in world.melts) { melted = true; val won = FruitDrop.won(now); now = FruitDrop.melted(now, m.kind); run = if (since < .9f) run + 1 else 1; since = 0f
                    val mid = l.p(m.x, m.y); val r = FruitDrop.R[m.kind] * l.u; splashes += FruitSplash(m.kind, l.p(m.ax, m.ay), l.p(m.bx, m.by), mid); val juice = FruitJuice[m.kind]; sparks.burst(mid, juice, r * 2.1f, 10 + m.kind, 1.1f); sparks.burst(mid, Color.White.copy(alpha = .9f), r * 1.5f, 4, .8f)
                    sparks.say("+${FruitDrop.POINTS[(m.kind + 1).coerceAtMost(10)]}", mid - Offset(0f, r), big = m.kind >= 6 || run >= 4); store.playClip("fruit_melt.wav", (9 - m.kind + run - 1).coerceIn(-2, 12), .85f); haptic.performHapticFeedback(if (m.kind >= 4) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
                    if (m.kind == 10) shout("Watermelon party!") else if (m.kind + 1 >= 7 && (endless || m.kind + 1 != now.goal)) shout("A ${FruitNames[m.kind + 1]}!") else if (run == 4) shout("Juicy!") else if (run == 6) shout("Fruit salad!")
                    if (!finished && !won && FruitDrop.won(now)) { finished = true; keep(); world.bodies.firstOrNull { it.id == m.madeId }?.joy = 5f; sparks.burst(mid, Color(0xFFFFE08A), r * 2.4f, 22, 1.5f); store.playClip("tile_trio.wav", 5); scope.launch { delay(1100); store.recordVaultWin(game, now.score.coerceAtLeast(100), if (now.count > 1) "All ${now.count} made!" else "You made a ${FruitNames[now.goal]}!".replace("a apple", "an apple"), FruitDrop.stars(now)) } } } }
            if (steps == 3) debt = 0f
            val it = splashes.iterator(); while (it.hasNext()) { val s = it.next(); s.t += dt / .34f; if (s.t >= 1f) it.remove() }
            if (endless && melted) store.updateVaultBestScore(game, now.score)
            if (!finished && world.full) { finished = true; keep(); store.playClip("fruit_land.wav", -4); scope.launch { delay(900); if (endless) store.updateVaultBestScore(game, now.score); store.recordVaultLoss(game, "The box is full", if (endless) "You scored ${grouped(now.score)}" else "Keep equal fruit close together and the big ones at the bottom") } }
            sinceSave += dt; if (melted || sinceSave > .7f) { sinceSave = 0f; if (!finished) keep() }
            tick = time; val still = world.asleep && splashes.isEmpty() && wait <= 0f && kotlin.math.abs(aim - hand) < .0008f && kotlin.math.abs(sway) < .002f; if (still) { hand = aim; sway = 0f; if (!finished) keep(); moving = false }
        }
    }

    fun drop() {
        if (finished || wait > 0f || arrive.value < .55f) return
        now = FruitDrop.drop(now, world.list(), hand.let { if (kotlin.math.abs(aim - it) > .02f) aim else it }); world.add(now.fruits.last()); run = 0; wait = .42f; store.playClip("fruit_let_go.wav", 3 - now.fruits.last().kind, .7f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); wake()
        scope.launch { arrive.snapTo(0f); delay(230); arrive.animateTo(1f, spring(dampingRatio = .6f, stiffness = 420f)) }; aim = FruitDrop.clampX(aim, now.held)
    }
    fun pick(p: Offset) { val l = layout(); val b = world.bodies.filter { (l.p(it.x, it.y) - p).getDistance() <= it.r * l.u * 1.1f }.minByOrNull { (l.p(it.x, it.y) - p).getDistance() } ?: return; world.remove(b.id); picking = false; now = now.copy(fruits = world.list(), picks = now.picks - 1, helps = now.helps + 1, before = null)
        val c = l.p(b.x, b.y); sparks.burst(c, FruitJuice[b.kind], b.r * l.u * 2, 12); sparks.fly(c, c - Offset(0f, l.u * .9f), .45f, bend = .1f) { q, k -> drawFruit(b.kind, q, b.r * 2 * l.u * (1f - .5f * k), FruitMood.HAPPY, k * 60f) }; store.playClip("fruit_let_go.wav", 5); haptic.performHapticFeedback(HapticFeedbackType.LongPress); wake() }
    val onDrop by rememberUpdatedState(::drop); val onPick by rememberUpdatedState(::pick); val onWake by rememberUpdatedState(::wake)

    MatchTable(
        slim = FRUIT_RATIO, stout = FRUIT_RATIO, wide = FRUIT_RATIO,
        top = { m, wide -> GoalCard(m, if (endless) "Endless  ·  Best ${grouped(maxOf(store.statsFor(game).bestScore, now.score))}" else "Make ${if (now.count == 1) (if (now.goal == 5) "an " else "a ") + FruitNames[now.goal] else "${now.count} ${FruitPlurals[now.goal]}"}", badge = grouped(now.score), badgeLabel = "points") {
            val compact = wide || LocalDensity.current.fontScale >= 1.25f
            val fruitSize = if (compact) 32.dp else 40.dp
            Row(verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(fruitSize)) {
                    val mood = if (!endless && now.made >= now.count) FruitMood.HAPPY else FruitMood.CALM
                    drawFruit(if (endless) now.top else now.goal, center + Offset(0f, size.height * .07f), size.width * .8f, mood)
                }
                Spacer(Modifier.width(8.dp))
                if (endless) {
                    Text(if (compact) "Top" else "Biggest", fontSize = 15.sp, color = Look.InkSoft, fontWeight = FontWeight.Bold)
                } else {
                    val made = now.made.coerceAtMost(now.count)
                    Text(if (compact) "$made/${now.count}" else "$made of ${now.count}",
                        fontSize = if (compact) 18.sp else 21.sp, fontWeight = FontWeight.Black, maxLines = 1)
                }
                Spacer(Modifier.weight(1f))
                if (!compact) {
                    Text("Next", fontSize = 14.sp, color = Look.InkSoft, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(4.dp))
                }
                Canvas(Modifier.size(fruitSize).semantics { contentDescription = "Next fruit: ${FruitNames[now.next]}" }) {
                    drawCircle(Look.CreamDeep, size.width / 2, center)
                    drawFruit(now.next, center + Offset(0f, size.height * .05f), size.width * (.46f + .05f * now.next))
                }
            }
        } },
        tools = { m, wide ->
            ToolGrid(m, wide,
                { ToolTile(it, Icons.AutoMirrored.Rounded.Undo, "Undo", now.undos, ready = now.before != null && !finished) { FruitDrop.undo(now)?.let { b -> now = b; world = FruitWorld(b.fruits); splashes.clear(); wait = 0f; store.playClip("tile_lift.wav", -2); wake() } } },
                { ToolTile(it, Icons.Rounded.TouchApp, "Take out", now.picks, active = picking, ready = !finished && now.fruits.isNotEmpty()) { picking = !picking; store.playTap(); if (picking) store.showToast("Tap a fruit to take it out") } },
                { ToolTile(it, Icons.Rounded.Vibration, "Shake", now.shakes, ready = !finished && now.fruits.isNotEmpty()) { world.shake(Random(now.drops * 31 + now.shakes)); now = now.copy(shakes = now.shakes - 1, helps = now.helps + 1, before = null); store.playClip("castle_crate.wav", -4, .5f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); wake(); scope.launch { quake.snapTo(1f); quake.animateTo(0f, androidx.compose.animation.core.tween(420)) } } },
                { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) })
        }
    ) { _ ->
        Canvas(Modifier.fillMaxSize()) { drawFruitBoxBack(FruitLayout(size), dark) }
        Canvas(Modifier.fillMaxSize().onSizeChanged { area = it }
            .semantics { contentDescription = "Glass box with ${now.fruits.groupingBy { it.kind }.eachCount().entries.sortedBy { it.key }.joinToString { (k, n) -> "$n ${if (n == 1) FruitNames[k] else FruitPlurals[k]}" }.ifEmpty { "nothing in it" }}. Holding: ${FruitNames[now.held]}" }
            .pointerInput(session) { awaitEachGesture {
                val d = awaitFirstDown(); d.consume(); val l = FruitLayout(Size(size.width.toFloat(), size.height.toFloat())); if (picking) { onPick(d.position); return@awaitEachGesture }
                fun to(p: Offset) { aim = FruitDrop.clampX((p.x - l.at.x) / l.u, now.held); onWake() }
                aiming = true; to(d.position); var ok = true; while (true) { val ch = awaitPointerEvent().changes.firstOrNull { it.id == d.id }; if (ch == null) { ok = false; break }; to(ch.position); ch.consume(); if (!ch.pressed) break }; aiming = false; if (ok) onDrop()
            } }
        ) {
            tick; val l = FruitLayout(size); val u = l.u; val time = (tick % 1_000_000_000_000L) / 1e9f; val jog = Offset(sin(quake.value * 26f) * quake.value * u * .018f, 0f)
            val hx = FruitDrop.clampX(hand, now.held); val hr = FruitDrop.R[now.held]; val come = arrive.value; val hy = FruitDrop.dropY(now.held) - (1f - come) * .10f
            if (!finished) {
                drawFruitRail(l, hx, hr * come.coerceIn(0f, 1f), hy)
                if (come > .8f && !picking) { var low = FruitDrop.DEEP; for (b in world.bodies) { val dx = kotlin.math.abs(b.x - hx); val s = b.r + hr; if (dx < s) low = minOf(low, b.y - sqrt(s * s - dx * dx)) }; low = minOf(low, FruitDrop.DEEP - hr); var y = hy + hr + .03f; val a = if (aiming) .95f else .50f; while (y < low + hr * .4f) { drawCircle(Color(0x33203040), u * .0075f, l.p(hx, y + .003f)); drawCircle(Color.White.copy(alpha = a), u * .0062f, l.p(hx, y)); y += .036f }; if (aiming) drawCircle(Color.White.copy(alpha = .55f), hr * u, l.p(hx, low), style = Stroke(u * .005f)) }
                if (come > .02f) putFruit(sprites, now.held, l.p(hx, hy) + Offset(sway * u * .25f, 0f), hr * come, u, sway * 1.2f, if (aiming) FruitMood.SURPRISED else FruitMood.CALM)
            }
            for (b in world.bodies) { val c = l.p(b.x, b.y) + jog; val grow = b.r / b.full; drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0x40102030), Color.Transparent), c + Offset(0f, b.r * u * .86f), b.r * u), c + Offset(-b.r * u, b.r * u * .55f), Size(b.r * u * 2, b.r * u * .62f)) }
            for (b in world.bodies.sortedBy { it.kind }) {
                val c = l.p(b.x, b.y) + jog; val mood = when { b.joy > 0f -> FruitMood.HAPPY; b.over > .4f -> FruitMood.WORRIED; b.age < .7f && b.vy > .5f -> FruitMood.SURPRISED; picking -> FruitMood.WORRIED; else -> FruitMood.CALM }
                val jelly = if (b.joy > .45f && b.joy < 1f) sin((.9f - b.joy) * 21f) * (b.joy - .45f) * .22f else 0f; putFruit(sprites, b.kind, c, b.r, u, b.turn, mood, 1f + jelly, 1f - jelly)
                if (picking) drawCircle(Color(0xFFFFE08A), b.r * u, c, style = Stroke(u * .008f))
            }
            for (s in splashes) { val r = FruitDrop.R[s.kind] * u; val j = FruitJuice[s.kind]; val k = s.t; if (k < .45f) { val q = k / .45f; for (p in listOf(s.a, s.b)) putFruit(sprites, s.kind, matchMix(p, s.mid, q * .8f), FruitDrop.R[s.kind] * (1f - .6f * q), u, 0f, FruitMood.HAPPY, seen = 1f - q) }
                drawCircle(j.copy(alpha = (1f - k) * .75f), r * (.7f + 1.5f * matchEase(k, 0f, 1f)), s.mid, style = Stroke(r * .34f * (1f - k) + 1f)); for (i in 0..8) { val a = i * .698f + s.kind; val d = r * (.8f + 1.5f * sqrt(k)) * (if (i % 2 == 0) 1f else .78f); drawCircle(j.copy(alpha = 1f - k), r * .17f * (1f - k * .7f), s.mid + Offset(cos(a) * d, sin(a) * d + k * k * r * .8f)) } }
        }
        Canvas(Modifier.fillMaxSize()) { tick; val l = FruitLayout(size); val w = world.warning; val warn = (w / .5f).coerceIn(0f, 1f) * (.65f + .35f * sin(w * 9f)); drawFruitBoxFront(l, warn, maxOf(now.top, 4)) { k, c, s, seen -> if (!endless && k == now.goal) { drawCircle(Color(0xFFFFE08A), s * .70f, c); drawCircle(Color(0xFFB57508), s * .70f, c, style = Stroke(s * .07f)) }; putFruit(sprites, k, c, s / 2 / l.u, l.u, 0f, FruitMood.CALM, seen = if (!endless && k == now.goal) 1f else seen) } }
        SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
    }
}

// ==================== HOW TO PLAY ====================

private fun DrawScope.guideBox(paint: DrawScope.(FruitLayout) -> Unit) { val l = FruitLayout(size); drawFruitBoxBack(l, false); paint(l); drawFruitBoxFront(l, 0f, 10) { k, c, s, a -> drawFruit(k, c, s) } }
private fun DrawScope.guideFruit(l: FruitLayout, kind: Int, x: Float, y: Float, k: Float = 1f, mood: FruitMood = FruitMood.CALM, turn: Float = 0f) { if (k > .03f) drawFruit(kind, l.p(x, y), FruitDrop.R[kind] * 2 * l.u * k, mood, turn) }
private const val FLOOR = FruitDrop.DEEP

internal val FruitDropGuide = listOf(
    GuidePage("Aim and let go", "Slide your finger to aim, lift it to drop the fruit.", 3f) { t, _ -> guideBox { l ->
        val x = .25f + .48f * matchEase(t, .3f, 1.2f); val k = matchEase(t, 1.45f, 2.05f).let { it * it }; val r = FruitDrop.R[3]; val y0 = FruitDrop.dropY(3); guideFruit(l, 5, .2f, FLOOR - FruitDrop.R[5]); guideFruit(l, 4, .43f, FLOOR - FruitDrop.R[4], turn = 12f); drawFruitRail(l, x, r, y0); if (t < 1.45f) for (i in 0..24) drawCircle(Color.White.copy(alpha = .85f), l.u * .007f, l.p(x, y0 + r + .04f + i * .042f)); guideFruit(l, 3, x, matchMix(y0, FLOOR - r, k), mood = if (k in .01f..0.99f) FruitMood.SURPRISED else FruitMood.CALM)
        drawFinger(l.p(x + .03f, .42f), l.u * .36f, 1f - matchEase(t, 1.6f, 2f), pressed = t < 1.4f) } },
    GuidePage("Equal fruit melts", "Two of a kind become the next bigger fruit. The row below shows the order.", 2.8f) { t, _ -> guideBox { l ->
        val k = matchEase(t, .4f, 1f).let { it * it }; val r = FruitDrop.R[5]; val met = t > 1f; val y = FLOOR - r; if (!met) { guideFruit(l, 5, .40f, y); guideFruit(l, 5, .61f, matchMix(-.1f, y - .03f, k), mood = FruitMood.SURPRISED) } else { val g = matchEase(t, 1f, 1.3f); val q = ((t - 1f) / .5f).coerceIn(0f, 1f); guideFruit(l, 6, .5f, FLOOR - FruitDrop.R[6], .7f + .3f * g + .1f * matchBump(g), FruitMood.HAPPY); for (i in 0..11) { val a = i * .5236f; drawCircle(FruitJuice[5].copy(alpha = 1f - q), l.u * .020f, l.p(.5f, y) + Offset(cos(a), sin(a)) * l.u * (.12f + .22f * q)) } }
        guideFruit(l, 2, .12f, FLOOR - FruitDrop.R[2], turn = -14f); guideFruit(l, 1, .90f, FLOOR - FruitDrop.R[1]) } },
    GuidePage("Mind the dashed line", "The box is full only when fruit rests above the line for a while. Rolling past is fine.", 3f) { t, _ -> val l = FruitLayout(size); drawFruitBoxBack(l, false); val w = matchEase(t, .6f, 1f) * (.6f + .4f * sin(t * 7f))
        for ((k, x, y) in listOf(Triple(9, .25f, FLOOR - .222f), Triple(8, .68f, FLOOR - .188f), Triple(7, .80f, .65f), Triple(7, .42f, .60f), Triple(6, .16f, .52f), Triple(6, .66f, .37f), Triple(5, .37f, .33f), Triple(4, .15f, .29f))) guideFruit(l, k, x, y, turn = k * 9f); guideFruit(l, 5, .56f, .155f, mood = if (w > .1f) FruitMood.WORRIED else FruitMood.CALM); drawFruitBoxFront(l, w, 10) { k, c, s, _ -> drawFruit(k, c, s) } },
    GuidePage("Make the goal fruit", "Undo a drop, take one fruit out or shake the box when things get tight.", 3f) { t, _ -> guideBox { l -> val s = (1f - ((t - 1f) / .7f).coerceIn(0f, 1f)) * (if (t > 1f) 1f else 0f); for ((i, f) in listOf(Triple(8, .30f, FLOOR - .188f), Triple(7, .74f, FLOOR - .162f), Triple(4, .56f, .78f), Triple(3, .16f, .75f), Triple(5, .80f, .74f), Triple(2, .41f, .72f)).withIndex()) guideFruit(l, f.first, f.second + sin(t * 40f + i) * .008f * s, f.third - matchBump((t - 1f - i * .03f) / .5f) * .09f, mood = if (s > 0f) FruitMood.SURPRISED else FruitMood.CALM, turn = i * 14f + sin(t * 30f) * 5f * s)
        if (s > 0f) for (d in listOf(-1f, 1f)) for (i in 0..2) { val c = l.p(.5f + d * .60f, .45f + i * .16f); drawLine(Color.White.copy(alpha = s), c, c + Offset(d * l.u * .06f, 0f), l.u * .016f, androidx.compose.ui.graphics.StrokeCap.Round) } } }
)

internal val FruitDropCover: DrawScope.(androidx.compose.ui.text.TextMeasurer) -> Unit = {
    val u = minOf(size.width, size.height); val c = Offset(size.width / 2, size.height / 2)
    drawFruit(10, c + Offset(u * .26f, u * .14f), u * .66f, turn = 8f); drawFruit(7, c + Offset(-u * .33f, u * .20f), u * .50f, FruitMood.HAPPY, -8f); drawFruit(3, c + Offset(-u * .06f, -u * .21f), u * .29f, FruitMood.SURPRISED); drawFruit(0, c + Offset(-u * .42f, -u * .20f), u * .19f)
}
