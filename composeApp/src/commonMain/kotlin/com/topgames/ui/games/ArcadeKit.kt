package com.topgames.ui.games

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.ui.GameTable
import com.topgames.ui.GuidePage
import com.topgames.ui.Look
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/*
 * Shared parts for games that move by themselves. How to use them:
 *
 *   val clock = remember(session) { GameClock() }                        // 120 steps a second, waiting for a touch
 *   RunClock(clock, alive = !over, onFrame = { dt -> dust.step(dt) }) { world.step(1f / 120f) }
 *   Canvas(Modifier.arcadeKeys { key, down -> ... }) { clock.frame; draw at body.drawX(clock.blend) }
 *   StartCard(clock, "Tap to start", "Hold right to drive")              // lies over the board while the clock waits
 *   internal val MyGuide = arcadeGuide(GuidePage(...), ...)              // instead of listOf(...)
 *   ArcadeTable(top = ..., tools = ...) { wide -> board }                // like GameTable, but the board fills the free room
 *
 * The clock always starts by waiting, also after a saved game is opened, so nothing moves before the player is ready.
 * It goes back to waiting by itself when the app is hidden, the phone was busy for long, or the guide is open (that is
 * why guides are made with `arcadeGuide`: their pictures tell the clock that they are being looked at).
 * Read `clock.frame` inside Canvas or graphicsLayer, never in composition, so only the drawing runs each frame.
 */

// ==================== CLOCK ====================

/** Counts how often a guide picture was drawn, so running games notice that the guide is open. Not a state on purpose. */
private object GuideWatch { var seen = 0 }

internal fun arcadeGuide(vararg pages: GuidePage): List<GuidePage> = pages.map { p -> GuidePage(p.title, p.text, p.loop) { t, ink -> GuideWatch.seen++; p.draw(this, t, ink) } }

@Stable
internal class GameClock(val hz: Int = 120) {
    /** Still, until the player touches the board. */
    var waiting by mutableStateOf(true); private set
    /** True once it has run, so the card can say "carry on" instead of "start". */
    var ran by mutableStateOf(false)
    /** Changes with every picture. Read it where you draw. */
    var frame by mutableLongStateOf(0L); internal set
    /** How far the picture is between the last two steps, 0..1. */
    var blend = 1f; internal set
    /** Seconds of play, for things that sway and spin. */
    var time = 0f; internal set
    /** Slows everything for a moment, 1 is normal. */
    var pace = 1f
    fun go() { if (waiting) { waiting = false; ran = true } }
    fun pause() { waiting = true }
    /** Draws on while the game waits, for things that pop up at the start. [more] gets the seconds and says if it goes on. */
    suspend fun still(more: (Float) -> Boolean) { var last = withFrameNanos { it }; while (waiting) if (!withFrameNanos { now -> val dt = ((now - last) / 1e9f).coerceIn(0f, .05f); last = now; val on = more(dt); frame = now; on }) break }
}

/** Follow in world coordinates. Repainting a frame must not move the camera. */
internal fun followArcadeCamera(current: Float, target: Float, seconds: Float, response: Float) =
    current + (target - current) * (1f - exp(-response * seconds.coerceAtLeast(0f)))

@Composable
internal fun RunClock(clock: GameClock, alive: Boolean, onFrame: (dt: Float) -> Unit = {}, onPause: () -> Unit = {}, step: () -> Unit) {
    val doStep by rememberUpdatedState(step); val doFrame by rememberUpdatedState(onFrame); val doPause by rememberUpdatedState(onPause)
    val window = LocalWindowInfo.current
    LaunchedEffect(clock, window) { var had = false; snapshotFlow { window.isWindowFocused }.collect { on -> if (had && !on && !clock.waiting) { clock.pause(); doPause() }; had = on } }
    LaunchedEffect(clock, clock.waiting, alive) {
        if (clock.waiting || !alive) return@LaunchedEffect
        var last = withFrameNanos { it }; var left = 0f; val one = 1f / clock.hz; var guide = GuideWatch.seen; var since = 0
        while (true) {
            val stop = withFrameNanos { now ->
                val raw = (now - last) / 1e9f; last = now; val looked = GuideWatch.seen != guide; guide = GuideWatch.seen; since++
                if (raw > .6f || looked && since > 1) true else {
                    val dt = raw.coerceIn(0f, .05f) * clock.pace; left += dt; clock.time += dt
                    while (left >= one) { doStep(); left -= one }
                    clock.blend = left / one; doFrame(dt); clock.frame = now; false
                }
            }
            if (stop) { clock.blend = 1f; clock.pause(); doPause(); break }
        }
    }
}

/** Says what to do while the clock waits. It lets touches through: the first touch on the board itself starts the game. */
@Composable
internal fun BoxScope.StartCard(clock: GameClock, title: String = "Tap to start", hint: String = "", show: Boolean = true, at: Alignment = Alignment.Center, modifier: Modifier = Modifier) {
    if (!clock.waiting || !show) return
    BoxWithConstraints(modifier.align(at), contentAlignment = Alignment.Center) {
        // A narrow tower or a large font can leave too little room beside the hand icon.
        val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale
        if (maxWidth < 245.dp || (maxWidth < 330.dp && scale >= 1.25f)) {
            Surface(Modifier.padding(6.dp), shape = RoundedCornerShape(18.dp), color = Look.Cream,
                contentColor = Look.Ink, shadowElevation = 6.dp) {
                Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (clock.ran) "Tap to carry on" else title, fontSize = 15.sp,
                        lineHeight = 18.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                    if (hint.isNotEmpty()) Text(hint, color = Look.InkSoft, fontSize = 13.sp,
                        lineHeight = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                }
            }
        } else {
            val beat by rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse))
            Surface(Modifier.padding(20.dp).widthIn(max = 320.dp), shape = RoundedCornerShape(28.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 10.dp) {
                Row(Modifier.padding(start = 12.dp, end = 22.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(Modifier.size(48.dp).graphicsLayer { scaleX = 1f - .09f * beat; scaleY = scaleX }, shape = CircleShape, color = Look.Plum, contentColor = Color.White) { Box(contentAlignment = Alignment.Center) { Icon(if (clock.ran) Icons.Rounded.PlayArrow else Icons.Rounded.TouchApp, null, Modifier.size(28.dp)) } }
                    Column {
                        Text(if (clock.ran) "Tap to carry on" else title, fontSize = 19.sp, lineHeight = 23.sp, fontWeight = FontWeight.Black)
                        if (hint.isNotEmpty()) Text(hint, color = Look.InkSoft, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/**
 * [GameTable] for games whose picture may have any shape: the board takes all the room there is. [tall] and [wide] say how
 * narrow and how broad it may get (width divided by height), upright and sideways.
 */
@Composable
internal fun ArcadeTable(
    tall: ClosedFloatingPointRange<Float> = .56f..1.25f, wide: ClosedFloatingPointRange<Float> = 1.1f..1.7f, side: Dp = 280.dp, topHeight: Dp = 90.dp,
    top: @Composable (Modifier, Boolean) -> Unit, tools: @Composable (Modifier, Boolean) -> Unit, board: @Composable BoxScope.(Boolean) -> Unit
) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val up = (minOf(maxWidth, 620.dp) - 24.dp) / (maxHeight - 40.dp - topHeight - 64.dp).coerceAtLeast(80.dp); val column = minOf(side, maxWidth * .36f)
    val flat = (maxWidth - column - 70.dp) / (maxHeight - 24.dp).coerceAtMost(760.dp)
    GameTable({ if (it) flat.coerceIn(wide) else up.coerceIn(tall) }, top, tools, side, 760.dp, board)
}

// ==================== TOUCH AND KEYS ====================

/** Arrow keys, letters and space for computer players. Return true from [on] for keys the game uses. */
internal fun Modifier.arcadeKeys(on: (key: Key, down: Boolean) -> Boolean): Modifier = composed {
    val focus = remember { FocusRequester() }; val act by rememberUpdatedState(on)
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    onPreviewKeyEvent { e -> if (e.type == KeyEventType.KeyDown) act(e.key, true) else if (e.type == KeyEventType.KeyUp) act(e.key, false) else false }
        .focusRequester(focus).focusable()
        .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false); runCatching { focus.requestFocus() } } }
}

internal val LeftKeys = setOf(Key.DirectionLeft, Key.A); internal val RightKeys = setOf(Key.DirectionRight, Key.D)
internal val UpKeys = setOf(Key.DirectionUp, Key.W); internal val DownKeys = setOf(Key.DirectionDown, Key.S)

// ==================== SMALL BITS THAT FLY ====================

/** Dust, sparks and smoke in world units. Fixed room, no garbage. Step it from the clock's onFrame, draw it yourself with [each]. */
internal class Motes(private val room: Int = 160) {
    class Mote { var x = 0f; var y = 0f; var vx = 0f; var vy = 0f; var r = 0f; var age = 1f; var life = 1f; var color = Color.White; var pull = 0f; var grow = 0f; var turn = 0f; var spin = 0f; var kind = 0; val k get() = age / life }
    private val all = Array(room) { Mote() }; private var next = 0
    val rng = Random(3)
    val busy get() = all.any { it.age < it.life }
    fun add(x: Float, y: Float, vx: Float, vy: Float, r: Float, life: Float, color: Color, pull: Float = 0f, grow: Float = 0f, kind: Int = 0, spin: Float = 0f) {
        val m = all[next]; next = (next + 1) % room
        m.x = x; m.y = y; m.vx = vx; m.vy = vy; m.r = r; m.life = life; m.age = 0f; m.color = color; m.pull = pull; m.grow = grow; m.kind = kind; m.turn = rng.nextFloat() * 360f; m.spin = spin
    }
    fun step(dt: Float) { for (m in all) if (m.age < m.life) { m.age += dt; m.vy += m.pull * dt; m.x += m.vx * dt; m.y += m.vy * dt; m.r += m.grow * dt; m.turn += m.spin * dt } }
    fun each(draw: (Mote) -> Unit) { for (m in all) if (m.age < m.life) draw(m) }
    fun clear() { for (m in all) m.age = m.life }
}

// ==================== SCENERY ====================

/** The same number for the same place, 0..1: scatter trees and stones along an endless road without keeping a list. */
internal fun scatter(i: Int, salt: Int = 0): Float { var h = i * 374761393 + salt * 668265263; h = (h xor (h ushr 13)) * 1274126177; return ((h xor (h ushr 16)) and 0xFFFFFF) / 16777216f }

/** A far row of hills that slides past slower than the road. [shape] gives its height 0..1 at a place along it. */
internal fun DrawScope.drawRidge(slide: Float, base: Float, tall: Float, top: Color, foot: Color, path: Path, steps: Int = 36, shape: (Float) -> Float) {
    path.rewind(); path.moveTo(0f, size.height)
    val gap = size.width / steps; val first = kotlin.math.floor(slide / gap); val off = slide - first * gap
    for (i in 0..steps + 1) { val x = i * gap - off; path.lineTo(x, base - tall * shape((first + i) * gap)) }
    path.lineTo(size.width + gap, size.height); path.close()
    drawPath(path, Brush.verticalGradient(listOf(top, foot), base - tall, base + tall * .6f))
}

internal fun DrawScope.drawPuffCloud(c: Offset, r: Float, color: Color) {
    // One outline, so a see-through cloud has no seams.
    val p = Path(); for ((x, y, k) in CloudPuffs) p.addOval(Rect(c + Offset(x * r, y * r), r * k)); p.addRoundRect(RoundRect(c.x - r * 1.9f, c.y + r * .02f, c.x + r * 2.0f, c.y + r * .82f, CornerRadius(r * .40f)))
    drawPath(p, Brush.verticalGradient(listOf(color, lerp(color, Color(0xFFB7CBE6).copy(alpha = color.alpha), .45f)), c.y - r * 1.1f, c.y + r * .9f))
}
private val CloudPuffs = listOf(Triple(-1.1f, .15f, .68f), Triple(-.1f, -.22f, .98f), Triple(1.0f, .12f, .72f))

/** Words inside a drawing, sized in dp so a larger text setting cannot push them out of their place. */
internal fun DrawScope.boardWords(ink: TextMeasurer, words: String, at: Offset, dp: Float, color: Color, weight: FontWeight = FontWeight.Black, shadow: Boolean = false, align: Float = .5f, alpha: Float = 1f, outline: Color? = null) {
    // Use one measured fill. Android can reuse a stroked text layout for the fill,
    // which closes the counters in small letters and doubles the cost of measuring.
    val m = ink.measure(words, TextStyle(color = color, fontSize = (dp / fontScale).sp, fontWeight = weight,
        textAlign = TextAlign.Center, shadow = if (shadow) Shadow(Color.Black.copy(alpha = .45f),
            Offset(0f, 1.5f * density), 4f * density) else null), maxLines = 1, softWrap = false)
    val atLeft = at - Offset(m.size.width * align, m.size.height / 2f)
    if (outline == null) drawWords(m, atLeft, alpha = alpha)
    else drawReadable(m, atLeft, color.copy(alpha = 1f), alpha * color.alpha, rim = outline)
}

internal fun easeIn(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
