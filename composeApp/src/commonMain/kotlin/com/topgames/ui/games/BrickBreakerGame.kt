package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Replay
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.dp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private val BrickTints = listOf(Color(0xFFFF5566), Color(0xFFFF9838), Color(0xFFFFD23C), Color(0xFF52CE68), Color(0xFF5CCBF2), Color(0xFF4C7DF5), Color(0xFFA866F2), Color(0xFFFF86C0), Color(0xFFF6F2FF), Color(0xFFB27748), Color(0xFF4A4668))
private val GiftTints = listOf(Color(0xFF4CC36B), Color(0xFF4C9DF5), Color(0xFFA866F2), Color(0xFFFF7A2E), Color(0xFF22B8B0))
private val GiftWords = listOf("Wide bat!", "More balls!", "Nice and slow", "Fire ball!", "A safety net")

private class BrickPop(val brick: Brick, val age0: Float = 0f) { var age = age0 }
private class BrickNote(val x: Float, val y: Float, val mark: Int) { var age = 0f }
private class BrickView {
    val dust = Motes(240); val pops = ArrayList<BrickPop>(); val rings = ArrayList<BrickNote>(); val trail = ArrayList<FloatArray>(); val shakes = HashMap<Brick, Float>(); val path = Path(); var time = 0f; var batDip = 0f; var happy = 0f; var enter = 0f; var sad = 0f; var key = 0; var keyV = 0f; var bg = 0f
    fun step(r: BrickRun, dt: Float) {
        time += dt; batDip *= exp(-13f * dt); bg *= exp(-4f * dt); happy = max(0f, happy - dt); sad = max(0f, sad - dt); enter = min(1f, enter + dt * 1.1f); dust.step(dt); pops.forEach { it.age += dt }; pops.removeAll { it.age > .28f }; rings.forEach { it.age += dt }; rings.removeAll { it.age > .5f }
        val it = shakes.entries.iterator(); while (it.hasNext()) { val e = it.next(); val v = e.value - dt * 4f; if (v <= 0f) it.remove() else e.setValue(v) }
        for (b in r.balls) if (!b.stuck) trail += floatArrayOf(b.x, b.y, 0f, if (r.fireFor > 0f) 1f else 0f); trail.forEach { q -> q[2] += dt }; trail.removeAll { q -> q[2] > .20f }
        if (r.fireFor > 0f) for (b in r.balls) if (dust.rng.nextFloat() < dt * 60f) dust.add(b.x, b.y, (dust.rng.nextFloat() - .5f) * 1.5f, -dust.rng.nextFloat(), .10f + .08f * dust.rng.nextFloat(), .4f, if (dust.rng.nextBoolean()) Color(0xFFFFD35C) else Color(0xFFFF6A2E), -2f, -.2f)
    }
}

@Composable
internal fun BrickBreakerNewGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { BrickBreakerBoard(game, state, store, endless) }
}

@Composable
private fun BrickBreakerBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<BrickState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level) && it.bricks.size == Bricks.wall(it).size }
    var run by remember(session) { mutableStateOf(BrickRun(saved ?: Bricks.new(level, endless, Random.nextInt(1, 1_000_000)))) }
    val clock = remember(session) { GameClock() }; val view = remember(session) { BrickView() }; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    var finished by remember(session) { mutableStateOf(false) }; var over by remember(session) { mutableStateOf(false) }; var left by remember(session) { mutableIntStateOf(run.left) }; var lost by remember(session) { mutableIntStateOf(run.lost) }; var points by remember(session) { mutableIntStateOf(run.points) }; var wave by remember(session) { mutableIntStateOf(run.start.wave) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { left; lost; wave; run.toState() }
    fun shout(s: String) { scope.launch { cheer = s; delay(1100); if (cheer == s) cheer = null } }
    fun load(s: BrickState) { run = BrickRun(s); left = run.left; lost = run.lost; points = run.points; wave = s.wave; over = false; view.trail.clear(); view.pops.clear(); view.enter = 0f }

    fun react() {
        var wall = false
        for (e in run.events) when (e.event) {
            BrickEvent.BAT -> { store.playClip("arcade_bat.wav", 0, .75f); view.batDip = 1f; view.happy = .5f; view.rings += BrickNote(e.x, e.y, 0); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            BrickEvent.WALL -> if (!wall) { wall = true; store.playClip("arcade_wall.wav", 0, .28f) }
            BrickEvent.CRACK -> { store.playClip("arcade_brick.wav", -5, .7f); view.shakes[e.brick!!] = 1f; chips(view, e, 4) }
            BrickEvent.BREAK -> { store.playClip("arcade_brick.wav", listOf(0, 2, 4, 7, 9, 12, 14)[min(6, e.count - 1)], .8f); view.pops += BrickPop(e.brick!!); view.bg = 1f; chips(view, e, 8); left = run.left; points = run.points; if (e.count == 8 || e.count == 16) shout(if (e.count == 8) "Great run!" else "Amazing!") }
            BrickEvent.GIFT -> store.playClip("arcade_hop.wav", 4, .5f)
            BrickEvent.CAUGHT -> { store.playClip("arcade_gem.wav", 0, .9f); view.rings += BrickNote(e.x, e.y, 1); view.happy = 1.4f; points = run.points; shout(GiftWords[e.gift!!.ordinal]); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); repeat(14) { val a = it * .45f; view.dust.add(e.x, e.y, cos(a) * 4f, -abs(sin(a)) * 5f, .09f, .6f, GiftTints[e.gift.ordinal], 8f) } }
            BrickEvent.NET -> { store.playClip("arcade_hop.wav", -2, .9f); view.rings += BrickNote(e.x, e.y, 2); shout("The net caught it!") }
            BrickEvent.LOST -> { lost = run.lost; view.sad = 1.2f; store.playEffect(FoleyEffect.SUGAR_NO); if (!endless) shout("Here is another ball") }
            BrickEvent.WON -> { over = true; store.playEffect(FoleyEffect.SUGAR_SPECIAL); haptic.performHapticFeedback(HapticFeedbackType.LongPress); repeat(40) { val r = view.dust.rng; view.dust.add(1f + 8f * r.nextFloat(), 2f + 4f * r.nextFloat(), (r.nextFloat() - .5f) * 6f, -2f - 4f * r.nextFloat(), .08f + .08f * r.nextFloat(), 1.2f, BrickTints[r.nextInt(8)], 8f, 0f, 1, 400f) }
                val s = run.toState(); shout(if (endless) "${Bricks.name(s)} cleared!" else "All clear!")
                if (endless) { store.updateVaultBestScore(game, s.points); scope.launch { delay(1300); store.playEffect(FoleyEffect.SUGAR_SWAP); load(Bricks.next(s)) } } else { finished = true; scope.launch { delay(900); store.recordVaultWin(game, s.points, "${Bricks.name(s)} cleared!", Bricks.stars(s.lost)) } } }
            BrickEvent.OVER -> { finished = true; over = true; val p = run.points; store.updateVaultBestScore(game, p); scope.launch { delay(900); store.recordVaultLoss(game, if (p > best && best > 0) "A new best!" else "Well played!", "${grouped(p)} points and ${run.start.wave} " + (if (run.start.wave == 1) "picture" else "pictures") + " cleared." + if (best > p) " Your best is ${grouped(best)}." else "") } }
        }
        run.events.clear()
    }
    RunClock(clock, alive = state.activeOutcome == null, onFrame = { dt -> react(); view.step(run, dt) }, onPause = { view.key = 0 }) {
        if (view.key != 0 || abs(view.keyV) > .1f) { view.keyV += (view.key * 12.5f - view.keyV) * .14f; run.move(run.bat + view.keyV / 120f) }; run.step(1f / 120f) }
    // While it waits for the first touch the bricks still fly in.
    LaunchedEffect(run, clock.waiting) { if (clock.waiting) clock.still { dt -> view.enter = min(1f, view.enter + dt * 1.1f); view.enter < 1f } }

    val name = Bricks.name(run.start); val all = run.bricks.size
    GameTable(ratio = { Bricks.W / Bricks.H },
        top = { m, wide -> if (endless) GoalCard(m, if (wide) name else "Picture ${wave + 1}  ·  $name", grouped(points), if (best > 0) points / best.toFloat() else null, "$left", "left") else GoalCard(m, if (wide) "Level $level" else "Level $level  ·  $name", if (wide) name else if (left == 1) "1 brick left" else "$left bricks left", 1f - left / max(1, all).toFloat(), "$lost", "lost") },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Replay, "Start again", ready = !over) { store.playTap(); clock.pause(); load(if (endless) Bricks.new(1, true, Random.nextInt(1, 1_000_000)) else Bricks.new(level, false, 0)) } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !over) }) }
    ) { _ ->
        val shape = RoundedCornerShape(26.dp)
        Box(Modifier.fillMaxSize().clip(shape).border(3.dp, Look.Cream, shape)
            .arcadeKeys { k, d -> when (k) { in LeftKeys -> { clock.go(); view.key = if (d) -1 else if (view.key < 0) 0 else view.key; true }; in RightKeys -> { clock.go(); view.key = if (d) 1 else if (view.key > 0) 0 else view.key; true }; Key.Spacebar, Key.Enter, Key.DirectionUp -> { if (d && !over) { clock.go(); run.launch(); react() }; true }; else -> false } }
            .semantics { contentDescription = "$name, a picture of bricks with $left left. Drag to move the bat, let go to throw the ball" }
            .pointerInput(session) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull() ?: continue; val u = size.width / Bricks.W
                if (c.changedToDown()) { clock.go(); c.consume() } else if (c.pressed) { run.move(run.bat + c.positionChange().x / u); c.consume() } else if (c.previousPressed) { if (!over) {
                    clock.go()
                    val last = c.positionChange().x
                    if (last != 0f) run.move(run.bat + last / u)
                    run.launch()
                    react()
                } } else if (e.type == PointerEventType.Move && !clock.waiting) run.move(c.position.x / u) } } }
        ) {
            Canvas(Modifier.fillMaxSize()) { clock.frame; drawBrickBoard(run, view, clock, dark) }
            StartCard(clock, "Drag to aim", "Let go to throw the ball", show = !over, at = androidx.compose.ui.BiasAlignment(0f, .42f))
        }
        Box(Modifier.align(Alignment.Center).padding(top = 60.dp)) { Cheer(cheer) }
    }
}

private fun chips(v: BrickView, e: BrickRun.Happening, n: Int) { val r = v.dust.rng; val c = BrickTints[e.brick!!.color]; repeat(n) { v.dust.add(e.x + (r.nextFloat() - .5f) * .9f, e.y + (r.nextFloat() - .5f) * .4f, (r.nextFloat() - .5f) * 5f, -r.nextFloat() * 3.5f, .06f + .08f * r.nextFloat(), .5f + .4f * r.nextFloat(), if (it % 3 == 0) lerp(c, Color.White, .5f) else c, 13f, 0f, 1, (r.nextFloat() - .5f) * 800f) } }

/** A brick like a glazed tile: rounded, lit from the upper left; a tough one wears a silver frame until it cracks. */
private fun DrawScope.drawBrick(tl: Offset, s: Size, tint: Color, tough: Boolean, cracked: Boolean, seed: Int, alpha: Float = 1f) {
    val r = CornerRadius(s.height * .26f); val g = s.height * .05f; val o = tl + Offset(g, g); val q = Size(s.width - g * 2, s.height - g * 2)
    drawRoundRect(lerp(tint, Color(0xFF1B1033), .62f), o + Offset(0f, g * .9f), q, r, alpha = alpha); drawRoundRect(Brush.verticalGradient(listOf(lerp(tint, Color.White, .42f), tint, lerp(tint, Color(0xFF2A1450), .26f)), o.y, o.y + q.height), o, Size(q.width, q.height * .93f), r, alpha = alpha)
    drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .72f), Color.White.copy(alpha = .08f)), o.y, o.y + q.height * .5f), o + Offset(q.height * .20f, q.height * .10f), Size(q.width - q.height * .40f, q.height * .30f), CornerRadius(q.height * .15f), alpha = alpha)
    if (tough) { drawRoundRect(Brush.linearGradient(listOf(Color.White, Color(0xFFB9C0DA), Color(0xFFEFF2FF), Color(0xFF8A92B4)), o, o + Offset(q.width, q.height)), o + Offset(g, g), Size(q.width - g * 2, q.height * .93f - g * 2), r, style = Stroke(s.height * .13f), alpha = alpha); for (x in listOf(.13f, .87f)) drawCircle(Color(0xFF6A7296), s.height * .055f, o + Offset(q.width * x, q.height * .46f), alpha = alpha) }
    if (cracked) { val p = Path(); p.moveTo(o.x + q.width * (.35f + .2f * scatter(seed, 1)), o.y); p.lineTo(o.x + q.width * .48f, o.y + q.height * .38f); p.lineTo(o.x + q.width * (.36f + .1f * scatter(seed, 2)), o.y + q.height * .62f); p.lineTo(o.x + q.width * .54f, o.y + q.height * .93f); p.moveTo(o.x + q.width * .48f, o.y + q.height * .38f); p.lineTo(o.x + q.width * .76f, o.y + q.height * .56f); drawPath(p, Color(0xFF2A1638), style = Stroke(s.height * .07f, join = StrokeJoin.Round, cap = StrokeCap.Round), alpha = .7f * alpha); drawPath(p, Color.White, style = Stroke(s.height * .025f), alpha = .5f * alpha) }
}

private fun DrawScope.drawBall(c: Offset, r: Float, fire: Float) { val glow = if (fire > 0f) Color(0xFFFF8A2E) else Color(0xFFBFE9FF); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(glow.copy(alpha = .75f), Color.Transparent), c, r * 2.7f), r * 2.7f, c); drawCircle(com.topgames.ui.SafeBrush.radialGradient(if (fire > 0f) listOf(Color.White, Color(0xFFFFE27A), Color(0xFFFF6A1E)) else listOf(Color.White, Color(0xFFEAF6FF), Color(0xFF8FB7E8)), c - Offset(r * .34f, r * .38f), r * 1.7f), r, c); drawCircle(Color.White, r * .22f, c - Offset(r * .36f, r * .40f)) }

/** The bat is alive: it looks at the ball and smiles when it hits. mood: 0 calm, 1 happy, 2 sorry. */
private fun DrawScope.drawBat(c: Offset, w: Float, h: Float, look: Offset, mood: Int, time: Float, wide: Boolean) {
    val tl = c - Offset(w / 2, 0f); val r = CornerRadius(h * .5f); drawRoundRect(Color.Black, tl + Offset(0f, h * .22f), Size(w, h), r, alpha = .25f)
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFE9A8), Color(0xFFFFB63D), Color(0xFFE07A1A)), tl.y, tl.y + h), tl, Size(w, h), r)
    for (s in listOf(-1f, 1f)) { val cw = h * .92f; val x = if (s < 0) tl.x else tl.x + w - cw; drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFF9DB4), Color(0xFFE8436A), Color(0xFFA81F49)), tl.y, tl.y + h), Offset(x, tl.y), Size(cw, h), r); drawRect(Color(0xFFFFF4D8), Offset(if (s < 0) x + cw - h * .16f else x, tl.y + h * .02f), Size(h * .16f, h * .96f)) }
    drawRoundRect(Color.White, tl + Offset(h * .3f, h * .10f), Size(w - h * .6f, h * .22f), CornerRadius(h * .11f), alpha = .6f); drawRoundRect(Color(0xFF7A3A10), tl, Size(w, h), r, style = Stroke(h * .05f), alpha = .45f)
    val blink = (time % 3.7f) > 3.55f && mood != 1; for (s in listOf(-1f, 1f)) { val e = c + Offset(s * h * .46f, h * .46f); if (blink) drawLine(Color(0xFF3A1A20), e - Offset(h * .14f, 0f), e + Offset(h * .14f, 0f), h * .08f, StrokeCap.Round) else { drawCircle(Color(0xFF3A1A20), h * .245f, e); drawCircle(Color.White, h * .21f, e); drawCircle(Color(0xFF3A1A20), h * .115f, e + look * (h * .085f)); drawCircle(Color.White, h * .04f, e + look * (h * .085f) - Offset(h * .04f, h * .045f)) } }
    if (mood == 2) drawArc(Color(0xFF3A1A20), 200f, 140f, false, c + Offset(-h * .13f, h * .62f), Size(h * .26f, h * .18f), style = Stroke(h * .07f, cap = StrokeCap.Round)) else if (mood == 1) { drawArc(Color(0xFF7A1F2D), 0f, 180f, true, c + Offset(-h * .17f, h * .45f), Size(h * .34f, h * .42f)) } else drawArc(Color(0xFF3A1A20), 20f, 140f, false, c + Offset(-h * .13f, h * .50f), Size(h * .26f, h * .24f), style = Stroke(h * .07f, cap = StrokeCap.Round))
    for (s in listOf(-1f, 1f)) drawOval(Color(0xFFFF6A6A), c + Offset(s * h * .86f - h * .13f, h * .56f), Size(h * .26f, h * .16f), alpha = .55f)
}

private fun DrawScope.drawGift(g: BrickGift, c: Offset, u: Float, time: Float, path: Path) {
    val t = GiftTints[g.ordinal]; val w = u * .96f; val h = u * .56f; val tl = c - Offset(w / 2, h / 2); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(t.copy(alpha = .6f), Color.Transparent), c, u * .95f), u * .95f, c); drawRoundRect(Brush.verticalGradient(listOf(lerp(t, Color.White, .45f), t, lerp(t, Color.Black, .25f)), tl.y, tl.y + h), tl, Size(w, h), CornerRadius(h / 2)); drawRoundRect(Color.White, tl, Size(w, h), CornerRadius(h / 2), style = Stroke(u * .05f)); drawRoundRect(Color.White, tl + Offset(h * .3f, h * .10f), Size(w - h * .6f, h * .20f), CornerRadius(h * .1f), alpha = .55f)
    val k = h * .5f; when (g) {
        BrickGift.WIDE -> { drawLine(Color.White, c - Offset(k * .9f, 0f), c + Offset(k * .9f, 0f), u * .07f, StrokeCap.Round); for (s in listOf(-1f, 1f)) { drawLine(Color.White, c + Offset(s * k * .95f, 0f), c + Offset(s * k * .5f, -k * .36f), u * .07f, StrokeCap.Round); drawLine(Color.White, c + Offset(s * k * .95f, 0f), c + Offset(s * k * .5f, k * .36f), u * .07f, StrokeCap.Round) } }
        BrickGift.MORE -> for (i in -1..1) drawCircle(Color.White, u * .095f, c + Offset(i * k * .62f, if (i == 0) -k * .18f else k * .18f))
        BrickGift.SLOW -> { drawCircle(Color.White, k * .62f, c, style = Stroke(u * .06f)); drawLine(Color.White, c, c - Offset(0f, k * .38f), u * .055f, StrokeCap.Round); drawLine(Color.White, c, c + Offset(k * .28f, k * .1f), u * .055f, StrokeCap.Round) }
        BrickGift.FIRE -> { path.rewind(); path.moveTo(c.x, c.y - k * .80f); path.cubicTo(c.x + k * .9f, c.y - k * .1f, c.x + k * .6f, c.y + k * .7f, c.x, c.y + k * .7f); path.cubicTo(c.x - k * .75f, c.y + k * .7f, c.x - k * .6f, c.y, c.x - k * .28f, c.y - k * .2f); path.quadraticTo(c.x - k * .1f, c.y - k * .4f, c.x, c.y - k * .80f); path.close(); drawPath(path, Color.White); drawOval(t, c + Offset(-k * .2f, k * .12f), Size(k * .4f, k * .5f)) }
        BrickGift.NET -> { for (i in -2..2) drawLine(Color.White, c + Offset(i * k * .42f, -k * .42f), c + Offset(i * k * .42f + k * .2f * (if (i % 2 == 0) 1 else -1), k * .42f), u * .04f, StrokeCap.Round); for (y in listOf(-.42f, 0f, .42f)) drawLine(Color.White, c + Offset(-k * .95f, y * k), c + Offset(k * .95f, y * k), u * .04f, StrokeCap.Round) }
    }
}

private fun DrawScope.drawBrickRoom(hue: Float, dark: Boolean, time: Float, pulse: Float) {
    val w = size.width; val h = size.height; drawRect(Brush.verticalGradient(if (dark) listOf(neon(hue, .50f, .13f), neon(hue + 34, .46f, .24f)) else listOf(neon(hue, .58f, .34f), neon(hue + 30, .56f, .55f))))
    for (i in 0..2) { val c = Offset(w * (.5f + .45f * sin(time * .13f + i * 2.2f)), h * (.2f + .3f * i + .06f * sin(time * .2f + i))); val r = w * (.52f + .05f * pulse); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(neon(hue + 60f * i - 20f, .85f, .68f, if (dark) .20f else .30f), Color.Transparent), c, r), r, c) }
    for (i in 0 until 14) { val r = w * (.02f + .05f * scatter(i, 1)); val y = (scatter(i, 2) - time * (.006f + .008f * scatter(i, 3))).mod(1.1f) - .05f; drawCircle(Color.White, r, Offset(w * scatter(i, 4), h * y), alpha = .05f); drawCircle(Color.White, r, Offset(w * scatter(i, 4), h * y), style = Stroke(w * .004f), alpha = .12f) }
}

private fun DrawScope.drawBrickBoard(r: BrickRun, v: BrickView, clock: GameClock, dark: Boolean) {
    val u = size.width / Bricks.W; val t = v.time; val k = clock.blend; val path = v.path; val hue = 196f + ((r.start.level + r.start.wave) * 37f + 20f) % 130f; drawBrickRoom(hue, dark, t, v.bg)
    for (b in r.bricks) { if (b.hp <= 0) continue; val q = easeIn(v.enter, (b.row * .035f + b.col * .012f), (b.row * .035f + b.col * .012f) + .34f); val s = v.shakes[b] ?: 0f; val o = Offset((b.x + sin(s * 24f) * s * .06f) * u, (b.y - (1 - q) * 3.5f) * u); drawRoundRect(Color.Black, o + Offset(u * .08f, u * .12f), Size(u * .92f, u * .52f), CornerRadius(u * .13f), alpha = .20f * q); drawBrick(o, Size(Bricks.BW * u, Bricks.BH * u), BrickTints[b.color], b.most > 1 && b.hp > 1, b.most > 1 && b.hp == 1, b.row * 10 + b.col, q) }
    for (p in v.pops) { val a = p.age / .28f; val g = 1f + .35f * a; val c = Offset((p.brick.x + .5f) * u, (p.brick.y + Bricks.BH / 2) * u); val s = Size(Bricks.BW * u * g, Bricks.BH * u * g); drawRoundRect(lerp(BrickTints[p.brick.color], Color.White, .6f), c - Offset(s.width / 2, s.height / 2), s, CornerRadius(s.height * .3f), alpha = (1 - a) * .85f) }
    if (r.net) { val y = Bricks.NET_Y * u; for (i in 0..24) { val x = size.width * i / 24f; drawLine(Color(0xFF8CF5E8), Offset(x, y), Offset(x + u * .2f, y + u * .22f), u * .025f, alpha = .6f); drawLine(Color(0xFF8CF5E8), Offset(x + u * .2f, y), Offset(x, y + u * .22f), u * .025f, alpha = .6f) }; drawLine(Color(0xFF8CF5E8), Offset(0f, y), Offset(size.width, y), u * .16f, alpha = .28f); drawLine(Color.White, Offset(0f, y), Offset(size.width, y), u * .055f) }
    for (q in v.trail) { val a = 1f - q[2] / .20f; drawCircle(if (q[3] > 0f) Color(0xFFFFA040) else Color(0xFFD8F1FF), Bricks.BALL * u * (.35f + .6f * a), Offset(q[0] * u, q[1] * u), alpha = .26f * a) }
    for (f in r.falling) drawGift(f.gift, Offset((f.x + .08f * sin(f.age * 4f)) * u, f.y * u), u * (1f + .05f * sin(f.age * 6f)), t, path)
    v.dust.each { m -> if (m.r <= 0f) return@each; val c = Offset(m.x * u, m.y * u); if (m.kind == 1) rotate(m.turn, c) { drawRoundRect(m.color, c - Offset(m.r * 1.3f * u, m.r * u), Size(m.r * 2.6f * u, m.r * 2 * u), CornerRadius(m.r * .5f * u), alpha = 1f - m.k) } else drawCircle(m.color, m.r * u, c, alpha = (1f - m.k) * .85f) }
    val bat = if (clock.waiting) r.bat else r.batWas + (r.bat - r.batWas) * k; val low = r.balls.maxByOrNull { it.y }; val look = if (low != null) Offset(low.x - bat, low.y - Bricks.BAT_Y - .2f).let { it / max(.2f, it.getDistance()) } else Offset(0f, 1f)
    drawBat(Offset(bat * u, (Bricks.BAT_Y + .10f * v.batDip) * u), r.width * u, Bricks.BAT_H * u, look, if (v.sad > 0f) 2 else if (v.happy > 0f) 1 else 0, t, r.wideFor > 0f)
    // A dotted way for the first throw.
    if (r.resting && !clock.waiting || r.resting && !clock.ran) { val a = ((r.bat - 5f) / 5f * -.5f); for (i in 1..7) drawCircle(Color.White, u * (.085f - .007f * i), Offset((r.bat + sin(a) * i * .55f) * u, (Bricks.BAT_Y - .2f - cos(a) * i * .55f) * u), alpha = .75f - .08f * i) }
    for (b in r.balls) drawBall(Offset((if (b.stuck) bat else b.px + (b.x - b.px) * k) * u, (b.py + (b.y - b.py) * k) * u), Bricks.BALL * u, r.fireFor)
    for (q in v.rings) { val a = q.age / .5f; val c = Offset(q.x * u, q.y * u); drawOval(if (q.mark == 2) Color(0xFF8CF5E8) else Color.White, c - Offset(u * (.3f + .9f * a), u * (.12f + .3f * a)), Size(u * (.6f + 1.8f * a), u * (.24f + .6f * a)), style = Stroke(u * .08f * (1 - a)), alpha = .7f * (1 - a)) }
    // What is working now, as little bars over the bat's floor.
    var i = 0; for ((left, all, g) in listOf(Triple(r.wideFor, 18f, 0), Triple(r.slowFor, 12f, 2), Triple(r.fireFor, 6f, 3))) if (left > 0f) { val x = size.width * .5f + (i - .5f) * u * 1.7f; drawRoundRect(Color.Black, Offset(x, size.height - u * .24f), Size(u * 1.5f, u * .12f), CornerRadius(u * .06f), alpha = .3f); drawRoundRect(GiftTints[g], Offset(x, size.height - u * .24f), Size(u * 1.5f * left / all, u * .12f), CornerRadius(u * .06f)); i++ }
}

// ==================== COVER AND GUIDE ====================

internal val BrickBreakerCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val w = size.width; val h = size.height; val bw = min(w * .84f, h * 1.6f) / 7f; val bh = bw * .52f; val x0 = w / 2 - bw * 3.5f; val y0 = h * .08f
    val rows = listOf("rrrrrrr", "ooooooo", "yyyy.yy", "ggg...g"); for ((r, l) in rows.withIndex()) for ((c, ch) in l.withIndex()) { val k = Bricks.COLORS.indexOf(ch); if (k >= 0) drawBrick(Offset(x0 + c * bw, y0 + r * bh), Size(bw, bh), BrickTints[k], false, false, c) }
    for ((dx, dy, k) in listOf(Triple(3.4f, 2.7f, 2), Triple(4.8f, 3.9f, 3), Triple(5.5f, 3.2f, 3))) rotate(dx * 60f, Offset(x0 + dx * bw, y0 + dy * bh)) { drawRoundRect(BrickTints[k], Offset(x0 + dx * bw, y0 + dy * bh), Size(bw * .2f, bw * .13f), CornerRadius(bw * .03f)) }
    val ball = Offset(w / 2 + bw * .75f, h * .55f); for (i in 1..6) drawCircle(Color.White, bw * (.22f - .025f * i), ball + Offset(-bw * .20f * i, h * .045f * i), alpha = .34f - .045f * i); drawBall(ball, bw * .27f, 0f); drawBat(Offset(w / 2 - bw * .7f, h * .80f), bw * 3.1f, bw * .58f, Offset(.7f, -.7f), 1, 0f, false)
}

private fun DrawScope.brickDemo(t: Float, hue: Float, gone: (Int, Int) -> Boolean, rows: Int = 3, tough: Boolean = false): Float { val u = size.width / 8f; drawBrickRoom(hue, Look.dark, t, 0f); for (r in 0 until rows) for (c in 0 until 8) if (!gone(c, r)) drawBrick(Offset(c * u, u * (.4f + r * .5f)), Size(u, u * .5f), BrickTints[(r * 2 + 1) % 8], tough && r == 1 && c % 2 == 0, false, c); return u }
private fun tri(x: Float): Float { val q = x.mod(2f); return if (q < 1f) q else 2f - q }

internal val BrickBreakerGuide = arcadeGuide(
    GuidePage("Drag to move the bat", "Slide anywhere on the board and the bat follows your finger. Let go to throw the ball.", 3f) { t, _ ->
        val u = brickDemo(t, 232f, { c, r -> r == 2 && c == 5 && t > 2.3f }); val low = size.height - u * 1.75f; val x = u * (4f + 1.8f * sin(easeIn(t, .1f, 1.4f) * 6.28f)); val go = max(0f, t - 1.6f); val ball = if (t < 1.6f) Offset(x, low - u * .22f) else if (go < .7f) Offset(x + u * 1.7f * go / .7f, low - u * .22f - (low - u * 2.2f) * go / .7f) else Offset(x + u * 1.7f + u * 1.2f * (go - .7f), u * 2.2f + (go - .7f) * u * 3f)
        if (t < 1.6f) for (i in 1..6) drawCircle(Color.White, u * .07f, Offset(x + i * u * .16f, low - u * (.3f + .42f * i)), alpha = .7f - .08f * i); drawBat(Offset(x, low), u * 2f, u * .42f, Offset(0f, -1f), 1, t, false); drawBall(ball, u * .2f, 0f); drawFinger(Offset(x, low + u * .95f), u * 1.1f, 1f, t < 1.55f)
    },
    GuidePage("Aim with the bat", "The middle of the bat sends the ball straight up. The ends send it off to the side.", 3.6f) { t, _ ->
        val u = brickDemo(t, 200f, { _, r -> r > 1 }, 2); val low = size.height - u * .95f; val n = (t / 1.2f).toInt().coerceAtMost(2); val q = t - n * 1.2f; val off = listOf(0f, .8f, -.8f)[n]; drawBat(Offset(size.width / 2, low + (if (q in .4f..0.5f) u * .05f else 0f)), u * 2.6f, u * .5f, Offset(off, -1f), 0, t, false); val hit = Offset(size.width / 2 + off * u, low - u * .2f); val out = Offset(off * .82f, -1f).let { it / it.getDistance() }; val c = if (q < .45f) hit + Offset(-off * u * .5f, -(0.45f - q) * u * 7f) else hit + out * ((q - .45f) * u * 6.5f)
        for (i in 1..6) drawCircle(Color.White, u * .07f, hit + out * (u * .55f * i), alpha = .6f - .08f * i); drawBall(c, u * .22f, 0f)
    },
    GuidePage("Catch the gifts", "Some bricks drop a gift: a wide bat, more balls, slow time, a fire ball or a safety net.", 4f) { t, _ ->
        val u = brickDemo(t, 290f, { c, r -> r == 1 && c in 2..5 }, 2); val low = size.height - u * .95f; val n = t.toInt().coerceAtMost(3); val q = t - n; val x = u * (2f + n * 1.35f); val w = if (n == 0 && q > .7f || n == 1) 2.9f else 2f; drawBat(Offset(u * (2f + 1.35f * (n - 1 + easeIn(q, 0f, .5f))).coerceAtLeast(u * 1.6f), low), u * w, u * .46f, Offset(0f, -1f), if (q > .7f) 1 else 0, t, false); if (q < .72f) drawGift(BrickGift.entries[listOf(0, 1, 3, 4)[n]], Offset(x, u * 1.4f + (low - u * 1.5f) * q / .72f), u * 1.25f, t, Path()) else for (i in 0..7) drawCircle(GiftTints[listOf(0, 1, 3, 4)[n]], u * .09f, Offset(x, low) + Offset(cos(i * .8f), -abs(sin(i * .8f))) * (u * (q - .7f) * 4f), alpha = 1f - (q - .72f) / .28f)
        if (t > 3.75f) drawLine(Color(0xFF8CF5E8), Offset(0f, size.height - u * .2f), Offset(size.width, size.height - u * .2f), u * .07f)
    },
    GuidePage("Clear every brick", "Silver frames need two hits. A lost ball comes back, and losing few earns more stars.", 3f) { t, _ ->
        val u = brickDemo(t, 205f, { c, r -> (c * 3 + r * 5) % 24 < t * 9f }, 4, true); val low = size.height - u * .95f; val x = u * (1f + 6f * tri(t * .9f)); val y = u * 2.6f + (low - u * 2.9f) * tri(t * 1.6f + 1f); drawBat(Offset(x.coerceIn(u * 1.1f, u * 6.9f), low), u * 2.1f, u * .46f, Offset(0f, -1f), 1, t, false); drawBall(Offset(x, y), u * .2f, 0f)
    }
)
