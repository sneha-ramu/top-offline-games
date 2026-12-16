package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// ==================== LOOK ====================

private val SquishPalettes = listOf(
    listOf(Color(0xFFFF5A6E), Color(0xFFFF9A3C), Color(0xFFFFD23F), Color(0xFF5BD46A), Color(0xFF3FA7FF), Color(0xFF8A6CFF), Color(0xFFE56CF0)),
    listOf(Color(0xFFFFB3C7), Color(0xFFFFD3A8), Color(0xFFFFF0A8), Color(0xFFC3F0B8), Color(0xFFB0DEFF), Color(0xFFD2C4FF), Color(0xFFF6C2F0)),
    listOf(Color(0xFFFF6B6B), Color(0xFFFF8E5A), Color(0xFFFFB347), Color(0xFFFFD166), Color(0xFFFF8FB1), Color(0xFFE76FB0), Color(0xFFB062D6)),
    listOf(Color(0xFF2EC4B6), Color(0xFF3FA7FF), Color(0xFF5B7CFA), Color(0xFF7A5CFA), Color(0xFF34D399), Color(0xFF22B8CF), Color(0xFF4C6EF5))
)

private fun squishColour(s: SquishState, row: Int, rows: Int): Color { val p = SquishPalettes[s.colours.mod(SquishPalettes.size)]; return p[(row * p.size / rows.coerceAtLeast(1)).coerceIn(0, p.size - 1)] }

/** The outline of the tray: found by walking round from the middle to the edge of its shape. */
private fun squishOutline(shape: Int, c: Offset, r: Float, grow: Float): Path {
    val pts = (0 until 144).map { k -> val a = k / 144f * 2f * PI.toFloat(); var lo = 0f; var hi = 1.6f
        repeat(18) { val m = (lo + hi) / 2f; if (Squish.inside(shape, cos(a) * m, sin(a) * m)) lo = m else hi = m }
        c + Offset(cos(a), sin(a)) * (r * (lo + grow)) }
    return toyRounded(pts, .5f)
}

private class SquishLay(size: Size) {
    val c = Offset(size.width / 2f, size.height * .5f); val r = min(size.width, size.height) * .385f
    fun at(b: SquishBubble) = c + Offset(b.x, b.y) * r
    fun unit(p: Offset) = (p - c) / r
}

private fun DrawScope.drawSquishTray(s: SquishState, lay: SquishLay, dark: Boolean) {
    val rows = (s.bubbles.maxOfOrNull { it.row } ?: 0) + 1; val across = Squish.across(s.level, s.endless, s.pace); val br = lay.r / across
    val outline = squishOutline(s.shape, lay.c, lay.r, br * 1.25f / lay.r)
    // A soft shadow on the table, then the silicone: coloured bands, a rolled rim and a gloss.
    translate(lay.r * .03f, lay.r * .07f) { drawPath(outline, Color.Black.copy(alpha = if (dark) .35f else .18f)) }
    translate(lay.r * .015f, lay.r * .035f) { drawPath(outline, Color.Black.copy(alpha = .1f)) }
    clipPath(outline) {
        val top = lay.c.y - lay.r * 1.3f; val band = lay.r * 2.6f / rows
        // Each row of bubbles sits on its own colour band, like a rainbow tray; the rim above and below takes the end colours.
        drawRect(squishColour(s, 0, rows), Offset(lay.c.x - lay.r * 1.4f, lay.c.y - lay.r * 1.5f), Size(lay.r * 2.8f, lay.r * 1.5f))
        drawRect(squishColour(s, rows - 1, rows), Offset(lay.c.x - lay.r * 1.4f, lay.c.y), Size(lay.r * 2.8f, lay.r * 1.5f))
        for (k in 0 until rows) { val yy = s.bubbles.firstOrNull { it.row == k }?.let { lay.at(it).y } ?: (top + band * k)
            drawRect(squishColour(s, k, rows), Offset(lay.c.x - lay.r * 1.4f, yy - br * .95f), Size(lay.r * 2.8f, br * 1.9f)) }
        drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .22f), Color.Transparent, Color.Black.copy(alpha = .14f)), lay.c.y - lay.r * 1.2f, lay.c.y + lay.r * 1.2f), Offset(lay.c.x - lay.r * 1.4f, lay.c.y - lay.r * 1.4f), Size(lay.r * 2.8f, lay.r * 2.8f))
    }
    drawPath(outline, Color.Black.copy(alpha = .16f), style = Stroke(br * .32f))
    drawPath(outline, Color.White.copy(alpha = .35f), style = Stroke(br * .1f))
    translate(-br * .08f, -br * .1f) { drawPath(outline, Color.White.copy(alpha = .25f), style = Stroke(br * .06f)) }
}

/** One bubble: a shiny dome when it sticks up, a soft hollow when pressed. [squash] flattens it while a finger is on it. */
private fun DrawScope.drawSquishBubble(c: Offset, r: Float, col: Color, down: Boolean, squash: Float, mark: Boolean, glow: Float) {
    val deep = lerp(col, Color.Black, .32f); val pale = lerp(col, Color.White, .55f)
    drawCircle(lerp(col, Color.Black, .22f), r * 1.04f, c + Offset(0f, r * .04f))
    if (!down) {
        val h = 1f - .35f * squash
        drawCircle(Color.Black.copy(alpha = .16f), r * 1.0f, c + Offset(r * .08f, r * .12f * h))
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(pale, col, deep), c - Offset(r * .35f, r * .4f) * h, r * 1.45f), r * (.95f + .03f * squash), c)
        drawOval(Color.White.copy(alpha = .7f * h), c - Offset(r * .55f, r * .62f * h), Size(r * .5f, r * .3f * h))
        drawCircle(Color.White.copy(alpha = .45f * h), r * .08f, c + Offset(r * .35f, -r * .5f * h))
        drawArc(Color.White.copy(alpha = .22f), 20f, 120f, false, c - Offset(r * .8f, r * .8f), Size(r * 1.6f, r * 1.6f), style = Stroke(r * .08f))
    } else {
        // Pressed in: a hollow, shaded from the top where the rim hides the light, with the light caught low down.
        val hollow = lerp(col, Color.Black, .12f)
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(col, Color.Black, .45f), hollow, lerp(col, Color.White, .12f)), c - Offset(r * .25f, r * .45f), r * 1.6f), r * .9f, c)
        drawArc(Color.Black.copy(alpha = .3f), 170f, 200f, false, c - Offset(r * .8f, r * .8f), Size(r * 1.6f, r * 1.6f), style = Stroke(r * .2f))
        drawArc(Color.White.copy(alpha = .55f), 15f, 120f, false, c - Offset(r * .86f, r * .86f), Size(r * 1.72f, r * 1.72f), style = Stroke(r * .07f))
        drawOval(Color.White.copy(alpha = .22f), c + Offset(-r * .1f, r * .3f), Size(r * .45f, r * .18f))
    }
    if (mark) { drawPath(toyShapePath(3, c - Offset(0f, if (down) 0f else r * .08f), r * .42f), Color.White.copy(alpha = if (down) .55f else .95f)); drawPath(toyShapePath(3, c - Offset(0f, if (down) 0f else r * .08f), r * .42f), deep.copy(alpha = .5f), style = Stroke(r * .05f)) }
    if (glow > 0f) drawCircle(Color.White.copy(alpha = .5f * glow), r * (1f + .5f * (1f - glow)), c, style = Stroke(r * .12f * glow))
}

private fun DrawScope.drawSquishTable(dark: Boolean) {
    // A warm play table: wooden planks, a soft round mat under the tray, window light from the top left and darker corners.
    drawTotWood(Offset.Zero, size, 0f, dark, if (dark) Color(0xFF8A6A9A) else Color(0xFFE8B98A))
    val m = min(size.width, size.height); val c = Offset(size.width / 2f, size.height * .5f)
    drawCircle(Color.Black.copy(alpha = .12f), m * .47f, c + Offset(0f, m * .02f))
    drawCircle(Brush.verticalGradient(if (dark) listOf(Color(0xFF3E3266), Color(0xFF2E2552)) else listOf(Color(0xFFFFF4FA), Color(0xFFFFE0EC)), c.y - m * .46f, c.y + m * .46f), m * .46f, c)
    val dot = if (dark) Color.White.copy(alpha = .06f) else Color(0xFFFFB3C7).copy(alpha = .35f)
    for (ring in 1..3) for (k in 0 until ring * 10) { val a = k * 2f * PI.toFloat() / (ring * 10) + ring; drawCircle(dot, m * .008f, c + Offset(cos(a), sin(a)) * (m * (.12f * ring + .05f))) }
    drawCircle(Color.White.copy(alpha = if (dark) .08f else .5f), m * .46f, c, style = Stroke(m * .012f))
    drawRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = if (dark) .06f else .22f), Color.Transparent), Offset(size.width * .2f, size.height * .1f), m * .9f))
    drawRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = if (dark) .35f else .18f)), c, maxOf(size.width, size.height) * .75f))
}

// ==================== SCREEN ====================

@Composable
internal fun SquishGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { SquishBoard(game, state, store, endless) }
}

@Composable
private fun SquishBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<SquishState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level && !Squish.won(it)) }
    var now by remember(session) { mutableStateOf(saved ?: Squish.new(level, endless, Random.nextInt(1, 1_000_000))) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val sprites = remember(session) { MatchSprites() }
    var frame by remember(session) { mutableLongStateOf(0L) }
    val pressedAt = remember(session) { HashMap<Int, Long>() }; val held = remember(session) { HashMap<PointerId, Int>() }
    val turn = remember(session) { Animatable(0f) }
    var hint by remember(session) { mutableStateOf<String?>(null) }; var cheer by remember(session) { mutableStateOf<String?>(null) }; var grown by remember(session) { mutableStateOf(false) }
    val rng = remember(session) { Random(calmNanos().toInt()) }; val voice = remember(session) { CalmVoice(store, 28_000_000L) }
    LaunchedEffect(session) { while (true) frame = withFrameNanos { it } }
    LaunchedEffect(hint) { if (hint != null) { totFrameDelay(9000); hint = null } }
    fun shout(s: String) { scope.launch { cheer = s; delay(1200); if (cheer == s) cheer = null } }

    fun press(i: Int, lay: SquishLay) {
        val s = now; if (turn.value != 0f || finished) return
        val s2 = Squish.press(s, i); if (s2 === s) return
        now = s2; pressedAt[i] = calmNanos(); hint = null
        val rows = (s.bubbles.maxOf { it.row }) + 1
        voice.play("squish_pop_${1 + rng.nextInt(4)}.wav", (rows / 2 - s.bubbles[i].row).coerceIn(-5, 5), .7f, force = true)
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val sideDone = s2.down.all { it } && !s.down.all { it }
        if (sideDone || (s2.marks.isNotEmpty() && s2.marks.all { s2.down[it] } && !s.marks.all { s.down[it] })) {
            store.playClip("tot_star.wav", 0, .55f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            for ((k, b) in s2.bubbles.withIndex()) if (k % 3 == 0) sparks.burst(lay.at(b), squishColour(s2, b.row, rows), lay.r * .03f, 2, .6f)
            if (Squish.won(s2)) { store.playClip("tot_tada.wav", 0, .6f); sparks.totConfetti(lay.c, lay.r * .12f, 4); shout(listOf("All popped!", "Pop star!", "Squishy!")[s2.seed % 3])
                scope.launch { finished = true; delay(1300); store.recordVaultWin(game, 50 + s2.bubbles.size * s2.need, "Tray popped!", Squish.stars(s2)) } }
            else { shout(listOf("All popped!", "Flip it!", "Pop pop pop!")[s2.flips % 3]); if (endless) store.updateVaultBestScore(game, s2.done) }
        }
    }
    fun turnOver() {
        if (turn.isRunning || finished) return
        scope.launch {
            store.playClip("squish_flip.wav", 0, .55f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            turn.animateTo(.5f, tween(220)); now = Squish.flip(now); pressedAt.clear(); hint = null
            turn.animateTo(1f, tween(260, easing = FastOutSlowInEasing)); turn.snapTo(0f); store.playClip("squish_land.wav", 0, .5f)
        }
    }

    GameTable(
        ratio = { wide -> if (wide) 1.08f else .92f },
        top = { m, _ ->
            val s = now
            if (endless) GoalCard(m, "Endless  ·  ${Squish.ShapeNames[s.shape]} tray", "${s.done} sides popped", s.down.count { it } / s.down.size.toFloat(), "${Squish.upCount(s)}", "to pop")
            else if (s.marks.isNotEmpty()) GoalCard(m, "Level $level  ·  Pop the star picture", "${s.marks.count { s.down[it] }} of ${s.marks.size} stars", Squish.progress(s), "${s.marks.count { !s.down[it] }}", "stars left")
            else GoalCard(m, "Level $level  ·  Pop ${if (s.need == 1) "every bubble" else "both sides".takeIf { s.need == 2 } ?: "${s.need} sides"}", "Side ${(s.sides + 1).coerceAtMost(s.need)} of ${s.need}", Squish.progress(s), "${Squish.upCount(s)}", "to pop")
        },
        tools = { m, wide ->
            ToolGrid(m, wide,
                { ToolTile(it, Icons.Rounded.Sync, "Turn over") { turnOver() } },
                { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", ready = !Squish.won(now)) { store.playTap(); hint = Squish.hint(now); if (hint != null) now = now.copy(hints = now.hints + 1) } },
                { TotLockTile(it) { grown = true } })
        }
    ) { _ ->
        Box(Modifier.fillMaxSize().calmBoard(28.dp)) {
            val dark = Look.dark
            Canvas(
                Modifier.fillMaxSize().semantics { contentDescription = "A pop tray. ${Squish.upCount(now)} bubbles stick up. Press them to pop." }
                    .pointerInput(session) {
                        awaitPointerEventScope {
                            while (true) {
                                val e = awaitPointerEvent(); val lay = SquishLay(Size(size.width.toFloat(), size.height.toFloat()))
                                for (ch in e.changes) {
                                    if (ch.pressed) { val u = lay.unit(ch.position); val i = Squish.at(now, u.x, u.y)
                                        if (i != null && held[ch.id] != i) { held[ch.id] = i; press(i, lay) } }
                                    else held.remove(ch.id)
                                    ch.consume()
                                }
                            }
                        }
                    }
            ) {
                val tn = frame; val s = now; val lay = SquishLay(size); val t = tn / 1e9f
                val bg = sprites.get("table$dark", size.width.toInt(), size.height.toInt()) { drawSquishTable(dark) }; putSprite(bg, center, size.width, size.height)
                val k = turn.value; val sx = abs(cos(k * PI.toFloat())).coerceAtLeast(.02f); val lift = sin(k * PI.toFloat())
                scale(sx, 1f + .06f * lift, lay.c) { translate(0f, -lay.r * .12f * lift) {
                    val tray = sprites.get("tray${s.shape}.${s.colours}.${s.bubbles.size}.$dark", size.width.toInt(), size.height.toInt()) { drawSquishTray(s, SquishLay(size), dark) }
                    putSprite(tray, center, size.width, size.height)
                    val rows = (s.bubbles.maxOfOrNull { it.row } ?: 0) + 1; val br = lay.r / Squish.across(s.level, s.endless, s.pace) * .78f
                    val hb = if (hint != null) Squish.hintBubble(s) else null; val marks = s.marks.toHashSet()
                    for ((i, b) in s.bubbles.withIndex()) {
                        val at = pressedAt[i]; val age = if (at == null) 1f else ((tn - at) / 1.6e8f).coerceIn(0f, 1f)
                        val squash = if (held.containsValue(i)) 1f else 0f
                        drawSquishBubble(lay.at(b), br * (if (age < 1f) 1f - .1f * sin(age * PI.toFloat()) else 1f), squishColour(s, b.row, rows), s.down[i], squash, i in marks, if (age < 1f) 1f - age else 0f)
                    }
                    if (hb != null) { val p = lay.at(s.bubbles[hb]); val pulse = .5f + .5f * sin(t * 6f)
                        drawCircle(Color.White.copy(alpha = .5f + .3f * pulse), br * (1.25f + .1f * pulse), p, style = Stroke(br * .16f)); drawFinger(p + Offset(br * .2f, br * .5f), br * 2.2f, 1f, (t % 1.2f) > .6f) }
                } }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center)) { ToyCheer(cheer) }
            CalmHintCard(hint, true) { hint = null }
        }
    }
    TotGrownUps(grown, store, game, endless, state.dailyModeActive, now.pace, onPace = { p -> now = Squish.new(1, true, Random.nextInt(1, 1_000_000), p, now.done); pressedAt.clear(); grown = false; hint = null }, onClose = { grown = false })
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.squishDemo(s: SquishState, k: Float = 0f, finger: Int? = null, pressed: Boolean = false) {
    drawSquishTable(false); val lay = SquishLay(size); val sx = abs(cos(k * PI.toFloat())).coerceAtLeast(.02f)
    scale(sx, 1f, lay.c) {
        drawSquishTray(s, lay, false); val rows = (s.bubbles.maxOfOrNull { it.row } ?: 0) + 1; val br = lay.r / Squish.across(s.level, s.endless, s.pace) * .78f
        for ((i, b) in s.bubbles.withIndex()) drawSquishBubble(lay.at(b), br, squishColour(s, b.row, rows), s.down[i], if (finger == i && pressed) 1f else 0f, i in s.marks, 0f)
        finger?.let { drawFinger(lay.at(s.bubbles[it]) + Offset(br * .2f, br * .5f), br * 2.2f, 1f, pressed) }
    }
}

private val SquishDemo by lazy { Squish.new(1, false, 4) }

internal val SquishCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val s = Squish.new(2, false, 11).let { st -> st.copy(shape = 1, colours = 0, bubbles = Squish.layout(1, 6), down = Squish.layout(1, 6).indices.map { it % 3 == 0 || it > 20 }) }
    val side = min(size.width, size.height) * 1.05f
    translate((size.width - side) / 2f, (size.height - side) / 2f) { val lay = SquishLay(Size(side, side)); drawSquishTray(s, lay, false)
        val rows = s.bubbles.maxOf { it.row } + 1; val br = lay.r / 6f * .78f
        for ((i, b) in s.bubbles.withIndex()) drawSquishBubble(lay.at(b), br, squishColour(s, b.row, rows), s.down[i], 0f, false, 0f) }
}

internal val SquishGuide = arcadeGuide(
    GuidePage("Press a bubble", "Press a bubble and it pops down with a soft squish.", 3f) { t, _ ->
        val n = (t / .6f).toInt().coerceAtMost(4); val s = SquishDemo.copy(down = SquishDemo.down.mapIndexed { i, _ -> i < n })
        squishDemo(s, finger = n.coerceAtMost(s.bubbles.size - 1), pressed = (t % .6f) > .3f)
    },
    GuidePage("Pop them all", "Slide your finger to pop lots at once. Use more fingers too!", 3f) { t, _ ->
        val n = (t / 3f * SquishDemo.bubbles.size).toInt(); squishDemo(SquishDemo.copy(down = SquishDemo.down.mapIndexed { i, _ -> i < n }), finger = n.coerceAtMost(SquishDemo.bubbles.size - 1), pressed = true)
    },
    GuidePage("Turn it over", "All popped? Press Turn over and every bubble sticks up again.", 3f) { t, _ ->
        val k = calmEase(t, .6f, 1.6f); squishDemo(SquishDemo.copy(down = SquishDemo.down.map { k < .5f }), k)
    },
    GuidePage("Star pictures", "Some trays have stars. Pop all the stars to finish.", 3f) { t, _ ->
        val s = Squish.new(3, false, 4); val n = (t / .5f).toInt(); squishDemo(s.copy(down = s.bubbles.indices.map { it in s.marks.take(n) }), finger = s.marks.getOrNull(n.coerceAtMost(s.marks.size - 1)), pressed = (t % .5f) > .25f)
    }
)
