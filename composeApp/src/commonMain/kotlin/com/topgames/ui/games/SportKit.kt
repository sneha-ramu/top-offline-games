package com.topgames.ui.games

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.games.V3
import com.topgames.ui.Look
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * Parts for sports games. Balls themselves move in core/games/BallPhysics.kt.
 *
 * 1. Time     val clock = remember { SportClock() }; SportLoop(clock, running) { dt -> one small fixed step }
 *             In the Canvas read `clock.frame` (so it redraws) and mix old and new places with `clock.blend`.
 *             Frames stop while the app is hidden, and a long gap never makes the game jump.
 * 2. Camera   val cam = SportCamera(); cam.fit(size); cam.look(from, to); cam.at(V3) gives the place on the picture,
 *             cam.scale(V3) the pixels of one metre there. cam.ground(points) gives the outline of a flat shape, cut off
 *             cleanly behind the camera. x is right, y up, z away; everything in metres.
 * 3. People   drawFigure(cam, place, facing, pose, kit, ...). A pose says where hip, chest, hands and feet are; elbows and knees
 *             follow by themselves. Ready poses: Moves.stand, ready, run(phase), cheer(t), and tracks of key poses for bowling,
 *             batting, throwing, kicking and diving. Make your own with Pose(...) and Track(...).
 * 4. Stadium  val arena = remember { Arena(ovalBays(72f, 10f), lamps, colours, words, ink) }; arena.draw(this, cam, time, joy) draws stands full of people, boards and floodlights.
 * 5. Layout   SportTable puts the goal card on top, tools below, and lets the picture fill everything between.
 * 6. For two  DuoSave keeps a game against the computer and one for two players; DuoCard shows both scores; DuoTools switches.
 */

// ==================== TIME ====================

@Stable
internal class SportClock(val step: Float = 1f / 120f) {
    var frame by mutableStateOf(0L)
    /** How far we are between the last two steps, 0..1. */
    var blend = 1f
    /** Seconds played. Stands still while the loop does not run. */
    var time = 0f
    /** 1 is real time; smaller is slow motion. */
    var pace = 1f
}

@Composable
internal fun SportLoop(clock: SportClock, running: Boolean, onStep: (Float) -> Unit) {
    val act by rememberUpdatedState(onStep)
    LaunchedEffect(clock, running) {
        if (!running) return@LaunchedEffect
        var last = withFrameNanos { it }; var left = 0f
        while (true) withFrameNanos { now ->
            val dt = ((now - last) / 1e9f).coerceIn(0f, .05f); last = now; left += dt * clock.pace
            while (left >= clock.step) { act(clock.step); clock.time += clock.step; left -= clock.step }
            clock.blend = left / clock.step; clock.frame = now
        }
    }
}

// ==================== LAYOUT ====================

/** Like GameTable, but the board takes all the room there is, as far as its shape (width / height) stays between [slim] and [broad]. */
@Composable
internal fun SportTable(
    top: @Composable (Modifier, Boolean) -> Unit, tools: @Composable (Modifier, Boolean) -> Unit,
    slim: Float = .50f, broad: Float = 1.6f, side: Dp = 280.dp, board: @Composable BoxScope.(wide: Boolean) -> Unit
) = BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    val wide = maxWidth > 600.dp && maxWidth > maxHeight * 1.05f; val column = minOf(side, maxWidth * .34f)
    val place: @Composable (Modifier) -> Unit = { m -> BoxWithConstraints(m, contentAlignment = Alignment.Center) {
        val r = (maxWidth / maxHeight).coerceIn(slim, broad); val w = minOf(maxWidth, maxHeight * r)
        Box(Modifier.size(w, w / r), contentAlignment = Alignment.Center) { board(wide) }
    } }
    if (wide) Row(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(column), verticalArrangement = Arrangement.spacedBy(12.dp)) { top(Modifier.fillMaxWidth(), true); tools(Modifier.fillMaxWidth(), true) }
        place(Modifier.weight(1f).fillMaxHeight())
    } else Column(Modifier.widthIn(max = 620.dp).fillMaxSize().padding(horizontal = 10.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) {
        top(Modifier.fillMaxWidth(), false); place(Modifier.fillMaxWidth().weight(1f)); tools(Modifier.fillMaxWidth(), false)
    }
}

/** The frame round a picture that fills the board. */
internal fun Modifier.sportFrame(radius: Dp = 26.dp) = shadow(10.dp, RoundedCornerShape(radius)).clip(RoundedCornerShape(radius))

// ==================== CAMERA ====================

internal class SportCamera {
    var eye = V3(0f, 2f, -6f); private set
    var yaw = 0f; private set
    var pitch = 0f; private set
    /** Length of the lens in parts of the picture's height: bigger is closer. */
    var zoom = 1.2f
    /** Where the horizon's middle sits, 0 top, 1 bottom. */
    var mid = .5f
    var w = 1f; private set
    var h = 1f; private set
    private var cy = 1f; private var sy = 0f; private var cp = 1f; private var sp = 0f
    /** Pixels of one metre at one metre away. */
    var lens = 1f; private set

    fun fit(size: Size) { w = size.width; h = size.height; lens = zoom * h }
    fun look(from: V3, to: V3) { val d = to - from; aim(from, kotlin.math.atan2(d.x, d.z), kotlin.math.atan2(d.y, d.flat)) }
    fun aim(from: V3, yaw: Float, pitch: Float) { eye = from; this.yaw = yaw; this.pitch = pitch; cy = cos(yaw); sy = sin(yaw); cp = cos(pitch); sp = sin(pitch); lens = zoom * h }

    private fun across(p: V3) = (p.x - eye.x) * cy - (p.z - eye.z) * sy
    private fun ahead(p: V3) = (p.x - eye.x) * sy + (p.z - eye.z) * cy
    fun far(p: V3) = ahead(p) * cp + (p.y - eye.y) * sp
    private fun up(p: V3) = (p.y - eye.y) * cp - ahead(p) * sp
    fun sees(p: V3, near: Float = NEAR) = far(p) > near
    fun scale(p: V3) = lens / far(p).coerceAtLeast(NEAR)
    fun at(p: V3): Offset { val d = far(p).coerceAtLeast(NEAR); return Offset(w / 2 + lens * across(p) / d, h * mid - lens * up(p) / d) }
    /** The height on the picture where flat ground ends. */
    val horizon get() = h * mid + lens * sp / cp.coerceAtLeast(.05f)
    /** A unit vector from a point towards the eye. */
    fun toEye(p: V3) = (eye - p).unit()

    /** The outline of a shape in space, cut where it would pass behind the camera. Null when nothing is left. */
    fun ground(points: List<V3>, path: Path = Path()): Path? {
        path.rewind(); var begun = false; val n = points.size
        fun add(x: Float, y: Float, d: Float) { val sx = (w / 2 + lens * x / d).coerceIn(-w * 60, w * 60); val syy = (h * mid - lens * y / d).coerceIn(-h * 60, h * 60); if (begun) path.lineTo(sx, syy) else { path.moveTo(sx, syy); begun = true } }
        for (i in 0 until n) {
            val a = points[i]; val b = points[(i + 1) % n]; val da = far(a); val db = far(b)
            if (da > NEAR) add(across(a), up(a), da)
            if ((da > NEAR) != (db > NEAR)) { val k = (NEAR - da) / (db - da); val m = a.to(b, k); add(across(m), up(m), NEAR) }
        }
        if (!begun) return null
        path.close(); return path
    }
    fun line(d: DrawScope, a: V3, b: V3, width: Float, color: Color, cap: StrokeCap = StrokeCap.Butt, alpha: Float = 1f) {
        var p = a; var q = b; val da = far(a); val db = far(b)
        if (da < NEAR && db < NEAR) return
        if (da < NEAR) p = a.to(b, (NEAR * 1.01f - da) / (db - da)) else if (db < NEAR) q = a.to(b, (NEAR * 1.01f - da) / (db - da))
        d.drawLine(color, at(p), at(q), (width * (scale(p) + scale(q)) / 2).coerceAtLeast(1f), cap, alpha = alpha)
    }
    companion object { const val NEAR = .30f }
}

/** Moves a camera softly towards where it should be. */
internal class CameraMan(var eye: V3, var to: V3, var zoom: Float) {
    private var ve = V3.Zero; private var vt = V3.Zero; private var vz = 0f
    /** [quick] is about how many times per second it catches up. */
    fun follow(goalEye: V3, goalTo: V3, goalZoom: Float, dt: Float, quick: Float = 5f) {
        fun go(x: V3, v: V3, g: V3): Pair<V3, V3> { val a = (g - x) * (quick * quick) - v * (2 * quick); val nv = v + a * dt; return x + nv * dt to nv }
        go(eye, ve, goalEye).let { eye = it.first; ve = it.second }; go(to, vt, goalTo).let { to = it.first; vt = it.second }
        vz += ((goalZoom - zoom) * quick * quick - vz * 2 * quick) * dt; zoom += vz * dt
    }
    fun jump(e: V3, t: V3, z: Float) { eye = e; to = t; zoom = z; ve = V3.Zero; vt = V3.Zero; vz = 0f }
    fun set(cam: SportCamera, size: Size) { cam.zoom = zoom; cam.fit(size); cam.look(eye, to) }
}

// ==================== ROUND SHAPES ====================

/** Outline round a few circles, as if a skin were pulled over them. The base of all limbs and clothes here. */
internal class Skin {
    // Identical ring samples are reused for every joint and every athlete.
    private val rings = Array(17) { count -> FloatArray(count * 2) { i ->
        val angle = (i / 2) * 2f * PI.toFloat() / count
        if (i % 2 == 0) cos(angle) else sin(angle)
    } }
    private val xs = FloatArray(220); private val ys = FloatArray(220); private var n = 0
    private val order = ArrayList<Int>(220); private val hull = IntArray(440)
    val path = Path()
    fun clear() { n = 0 }
    fun add(p: Offset, r: Float, samples: Int = 10) {
        val circle = rings.getOrNull(samples)
        for (i in 0 until samples) {
            if (n >= xs.size) return
            xs[n] = p.x + (circle?.get(2 * i) ?: cos(i * 2f * PI.toFloat() / samples)) * r
            ys[n] = p.y + (circle?.get(2 * i + 1) ?: sin(i * 2f * PI.toFloat() / samples)) * r
            n++
        }
    }
    fun add(p: Offset) { if (n < xs.size) { xs[n] = p.x; ys[n] = p.y; n++ } }
    fun close(): Path {
        path.rewind(); if (n < 3) return path
        order.clear(); for (i in 0 until n) order.add(i); order.sortWith { a, b -> if (xs[a] != xs[b]) xs[a].compareTo(xs[b]) else ys[a].compareTo(ys[b]) }
        var k = 0
        fun turn(o: Int, a: Int, b: Int) = (xs[a] - xs[o]) * (ys[b] - ys[o]) - (ys[a] - ys[o]) * (xs[b] - xs[o])
        for (i in order) { while (k >= 2 && turn(hull[k - 2], hull[k - 1], i) <= 0) k--; hull[k++] = i }
        val low = k + 1
        for (j in n - 2 downTo 0) { val i = order[j]; while (k >= low && turn(hull[k - 2], hull[k - 1], i) <= 0) k--; hull[k++] = i }
        for (i in 0 until k - 1) if (i == 0) path.moveTo(xs[hull[i]], ys[hull[i]]) else path.lineTo(xs[hull[i]], ys[hull[i]])
        path.close(); return path
    }
}

internal fun Color.lit(k: Float) = if (k >= 0) lerp(this, Color.White, k) else lerp(this, Color.Black, -k)

// ==================== PEOPLE ====================

internal enum class Hat { NONE, CAP, HELMET, SUNHAT }

/** What someone wears. */
internal class Kit(
    val shirt: Color, val trousers: Color = shirt, val trim: Color = Color.White, val skin: Color = Color(0xFFC98B5E), val hair: Color = Color(0xFF2B1B14),
    val hat: Hat = Hat.CAP, val hatColour: Color = shirt, val shoes: Color = Color(0xFFF4F4F6), val socks: Color? = null, val shorts: Boolean = false,
    val pads: Boolean = false, val gloves: Color? = null, val number: Int? = null, val sleeves: Boolean = false, val tall: Float = 1f, val coat: Boolean = false
)

/**
 * One moment of a body. The figure looks along its own z; x is its right, y is up; hands and feet are measured from the ground under it.
 * [lean] is the way from hip to neck, [turn] twists the shoulders and [hipTurn] the hips to the right, [head] turns the head to the right,
 * [nod] lowers it, [bat] is where a held thing points.
 */
internal class Pose(val f: FloatArray) {
    constructor(
        hip: V3 = V3(0f, .90f, 0f), lean: V3 = V3(0f, .50f, .02f), hipTurn: Float = 0f, turn: Float = 0f,
        lh: V3 = V3(-.27f, .82f, .06f), rh: V3 = V3(.27f, .82f, .06f), lf: V3 = V3(-.11f, .07f, 0f), rf: V3 = V3(.11f, .07f, 0f),
        head: Float = 0f, nod: Float = 0f, bat: V3 = V3(0f, -1f, 0f), lt: Float = 0f, rt: Float = 0f, roll: Float = 0f
    ) : this(floatArrayOf(hip.x, hip.y, hip.z, lean.x, lean.y, lean.z, hipTurn, turn, lh.x, lh.y, lh.z, rh.x, rh.y, rh.z, lf.x, lf.y, lf.z, rf.x, rf.y, rf.z, head, nod, bat.x, bat.y, bat.z, lt, rt, roll))
    fun v(i: Int) = V3(f[i], f[i + 1], f[i + 2])
    fun mix(o: Pose, k: Float): Pose = if (k <= 0f) this else if (k >= 1f) o else Pose(FloatArray(f.size) { f[it] + (o.f[it] - f[it]) * k })
    /** The same with a few things changed. */
    fun with(lh: V3 = v(8), rh: V3 = v(11), lean: V3 = v(3), hip: V3 = v(0), head: Float = f[20], nod: Float = f[21], lf: V3 = v(14), rf: V3 = v(17), bat: V3 = v(22), turn: Float = f[7], hipTurn: Float = f[6]) =
        Pose(hip, lean, hipTurn, turn, lh, rh, lf, rf, head, nod, bat, f[25], f[26], f[27])
}

/** Key poses at moments in time, joined by smooth curves. */
internal class Track(vararg keys: Pair<Float, Pose>) {
    private val t = keys.map { it.first }; private val p = keys.map { it.second }
    val end get() = t.last()
    fun at(time: Float): Pose {
        if (time <= t.first()) return p.first(); if (time >= t.last()) return p.last()
        val i = t.indexOfLast { it <= time }; val h = t[i + 1] - t[i]; val s = (time - t[i]) / h; val s2 = s * s; val s3 = s2 * s
        val a = p[max(0, i - 1)].f; val b = p[i].f; val c = p[i + 1].f; val d = p[min(p.lastIndex, i + 2)].f
        val ha = t[i + 1] - t[max(0, i - 1)]; val hb = t[min(p.lastIndex, i + 2)] - t[i]
        return Pose(FloatArray(b.size) { k ->
            val m0 = (c[k] - a[k]) / ha * h * .85f; val m1 = (d[k] - b[k]) / hb * h * .85f
            (2 * s3 - 3 * s2 + 1) * b[k] + (s3 - 2 * s2 + s) * m0 + (-2 * s3 + 3 * s2) * c[k] + (s3 - s2) * m1
        })
    }
}

/** Everything the figures can do. Times are in seconds. */
internal object Moves {
    private fun v(x: Float, y: Float, z: Float) = V3(x, y, z)
    val stand = Pose()
    fun idle(t: Float) = Pose(hip = v(.01f * sin(t * .9f), .90f + .006f * sin(t * 1.9f), 0f), lh = v(-.27f, .83f, .07f), rh = v(.27f, .83f, .07f), head = .18f * sin(t * .5f))
    /** Waiting low, hands ready: a fielder or a keeper. */
    fun ready(t: Float) = Pose(hip = v(0f, .70f + .02f * sin(t * 3f), -.14f), lean = v(0f, .40f, .30f), lh = v(-.22f, .62f, .38f), rh = v(.22f, .62f, .38f), lf = v(-.26f, .07f, .02f), rf = v(.26f, .07f, .02f), nod = -.25f)
    /** [phase] turns once for two steps; [power] 0 is a walk, 1 a sprint. */
    fun run(phase: Float, power: Float = 1f): Pose {
        // Each foot travels back along the ground under load, then lifts and recovers.
        // Use a separate pitch for each ankle so one toe pushes off while the other lands.
        val drive = power.coerceIn(0f, 1f)
        val a = phase * 2f * PI.toFloat()
        val reach = .20f + .22f * drive
        fun foot(q: Float, side: Float): V3 {
            val cycle = q - kotlin.math.floor(q)
            val contact = .54f - drive * .22f
            val push = (cycle / contact).coerceAtMost(1f)
            val recovery = ((cycle - contact) / (1f - contact)).coerceAtLeast(0f)
            val lift = sin(recovery * PI.toFloat())
            val swing = recovery * recovery * (3f - 2f * recovery)
            return v(side * (.11f - .038f * drive + lift * .032f),
                .078f + lift * (.10f + drive * (.38f - .21f * recovery)),
                reach * (1f - 2f * push + 2f * swing) - lift * .10f * drive)
        }
        val swing = cos(a + .38f * drive)
        fun arm(side: Float): V3 {
            val k = -side * swing
            return v(side * (.255f - .085f * max(0f, k)), .95f + .19f * drive + k * (.10f + .16f * drive),
                .11f + k * (.22f + .22f * drive))
        }
        val bounce = .5f - .5f * cos(2f * a - 1.82f)
        return Pose(hip = v(.022f * sin(a), .861f - .046f * drive + (.032f + .07f * drive) * bounce, 0f),
            lean = v(-.023f * swing, .494f - .027f * drive, .04f + .14f * drive),
            hipTurn = -.16f * swing, turn = .24f * swing, head = -.07f * swing, nod = -.06f * drive,
            lh = arm(-1f), rh = arm(1f), lf = foot(phase + .5f, -1f), rf = foot(phase, 1f),
            lt = -.55f * max(0f, sin(a)) * drive, rt = -.55f * max(0f, -sin(a)) * drive)
    }
    fun cheer(t: Float, k: Float = 0f): Pose { val j = abs(sin(t * 5f + k)); return Pose(hip = v(0f, .86f + .20f * j, 0f), lean = v(0f, .50f, -.02f), lh = v(-.36f, 1.78f + .14f * j, .08f), rh = v(.36f, 1.78f + .12f * j, .08f), lf = v(-.14f, .07f + .18f * j, 0f), rf = v(.14f, .07f + .18f * j, 0f), nod = .25f) }
    val sad = Pose(hip = v(0f, .88f, 0f), lean = v(0f, .46f, .13f), lh = v(-.20f, .88f, .02f), rh = v(.20f, .88f, .02f), nod = -.55f)

    /** Right arm over, side on, time 0 is the moment the ball leaves the hand. Starts and ends in a run. */
    val bowl = Track(
        -.62f to run(.02f, .9f),
        -.46f to Pose(hip = v(0f, 1.02f, 0f), lean = v(0f, .50f, -.04f), hipTurn = .5f, turn = .75f, lh = v(-.08f, 1.50f, .34f), rh = v(.16f, 1.22f, .22f), lf = v(-.06f, .62f, .30f), rf = v(.10f, .22f, -.12f), head = -.6f, rt = -.7f),
        -.30f to Pose(hip = v(0f, 1.08f, .04f), lean = v(.02f, .49f, -.10f), hipTurn = .95f, turn = 1.2f, lh = v(-.04f, 1.93f, .28f), rh = v(.14f, 1.16f, .10f), lf = v(-.02f, .55f, .46f), rf = v(.08f, .20f, -.22f), head = -1.1f, rt = -.4f),
        -.17f to Pose(hip = v(0f, .88f, .02f), lean = v(.04f, .47f, -.16f), hipTurn = 1.0f, turn = 1.3f, lh = v(-.06f, 1.86f, .46f), rh = v(.20f, .78f, -.40f), lf = v(-.04f, .42f, .74f), rf = v(.08f, .07f, -.30f), head = -1.2f),
        -.07f to Pose(hip = v(0f, .86f, .24f), lean = v(.02f, .50f, -.06f), hipTurn = .55f, turn = .75f, lh = v(-.16f, 1.46f, .74f), rh = v(.34f, 1.55f, -.42f), lf = v(-.06f, .09f, .74f), rf = v(.10f, .10f, -.30f), head = -.7f, lt = .35f),
        0f to Pose(hip = v(0f, .88f, .46f), lean = v(-.06f, .49f, .12f), hipTurn = .10f, turn = .05f, lh = v(-.30f, 1.02f, .62f), rh = v(.12f, 2.02f, .64f), lf = v(-.06f, .07f, .74f), rf = v(.12f, .20f, -.16f), head = -.05f, rt = -.6f),
        .10f to Pose(hip = v(0f, .86f, .66f), lean = v(-.06f, .42f, .30f), hipTurn = -.20f, turn = -.50f, lh = v(-.36f, .84f, .42f), rh = v(-.04f, 1.36f, 1.36f), lf = v(-.06f, .07f, .74f), rf = v(.13f, .36f, .22f), head = .40f, nod = .1f, rt = -.8f),
        .24f to Pose(hip = v(0f, .84f, .96f), lean = v(-.04f, .36f, .36f), hipTurn = -.35f, turn = -.85f, lh = v(-.34f, .98f, .62f), rh = v(-.26f, .66f, 1.30f), lf = v(-.06f, .08f, .80f), rf = v(.10f, .34f, 1.06f), head = .75f, nod = .2f, lt = -.5f),
        .42f to Pose(hip = v(0f, .86f, 1.42f), lean = v(0f, .42f, .28f), hipTurn = -.1f, turn = -.5f, lh = v(-.30f, .98f, 1.46f), rh = v(-.10f, .80f, 1.50f), lf = v(-.10f, .30f, 1.30f), rf = v(.10f, .07f, 1.70f), head = .4f, nod = .15f, lt = -.5f),
        .70f to Pose(hip = v(0f, .80f, 2.05f), lean = v(0f, .42f, .24f), lh = v(-.26f, .74f, 2.40f), rh = v(.26f, .74f, 2.40f), lf = v(-.22f, .07f, 2.15f), rf = v(.22f, .07f, 2.0f), nod = -.1f)
    )

    // The batter stands side on: the bowler is on his left (-x), the stumps on his right. Both hands hold the bat.
    private fun bat(hands: V3, dir: V3, hip: V3, lean: V3, lf: V3, rf: V3, turn: Float = 0f, hipTurn: Float = 0f, head: Float = -1.25f, nod: Float = -.15f, lt: Float = 0f, rt: Float = 0f): Pose {
        val d = dir.unit(); return Pose(hip, lean, hipTurn, turn, hands - d * .05f, hands + d * .07f, lf, rf, head, nod, d, lt, rt)
    }
    private val lf0 = V3(-.20f, .07f, .02f); private val rf0 = V3(.20f, .07f, 0f)
    /** Bat tapping the ground. */
    fun guard(t: Float) = bat(v(.10f, .76f + .02f * max(0f, sin(t * 4f)), .34f), v(.18f, -.95f, -.06f - .10f * max(0f, sin(t * 4f))), v(0f, .80f, -.08f), v(-.02f, .40f, .28f), lf0, rf0)
    val lifted = bat(v(.21f, 1.06f, .48f), v(.45f, .87f, .26f), v(.04f, .80f, -.08f), v(.0f, .43f, .24f), lf0, rf0, turn = .25f)
    private fun stroke(vararg k: Pair<Float, Pose>) = Track(*k)
    /** Strokes start at 0 with the bat lifted; the ball is met at [HIT]. */
    const val HIT = .16f
    private val stepL = v(-.46f, .07f, .10f)
    /** Straight bat, through the line. */
    val drive = stroke(0f to lifted,
        .08f to bat(v(.16f, .98f, .34f), v(.70f, -.62f, .05f), v(-.06f, .80f, -.04f), v(-.06f, .42f, .24f), v(-.40f, .16f, .08f), rf0, turn = .15f),
        HIT to bat(v(-.20f, .84f, .40f), v(.06f, -.99f, .16f), v(-.16f, .78f, 0f), v(-.10f, .41f, .24f), stepL, rf0, turn = -.10f),
        .26f to bat(v(-.46f, 1.10f, .44f), v(-.82f, -.10f, .40f), v(-.20f, .80f, .02f), v(-.08f, .45f, .18f), stepL, v(.18f, .12f, 0f), turn = -.45f, hipTurn = -.2f, rt = -.5f),
        .42f to bat(v(-.33f, 1.67f, .43f), v(-.28f, .56f, .79f), v(-.20f, .82f, .02f), v(-.04f, .49f, .08f), stepL, v(.14f, .16f, .02f), turn = -.80f, hipTurn = -.4f, head = -.9f, nod = .05f, rt = -.7f),
        .90f to bat(v(-.24f, 1.76f, .32f), v(.10f, .20f, .93f), v(-.18f, .84f, .02f), v(-.02f, .50f, .04f), stepL, v(.14f, .14f, .02f), turn = -.80f, hipTurn = -.4f, head = -.8f, nod = .1f, rt = -.7f))
    /** The same, leaning back and swinging up and over: for the big ones. */
    val loft = stroke(0f to lifted,
        .08f to bat(v(.14f, .94f, .36f), v(.72f, -.64f, .10f), v(-.02f, .80f, -.04f), v(.02f, .43f, .20f), v(-.36f, .12f, .10f), rf0, turn = .2f),
        HIT to bat(v(-.22f, .88f, .46f), v(-.20f, -.94f, .24f), v(-.08f, .82f, .0f), v(.06f, .46f, .14f), stepL, rf0, turn = -.15f),
        .27f to bat(v(-.42f, 1.40f, .40f), v(-.72f, .60f, .34f), v(-.10f, .86f, .02f), v(.08f, .49f, .02f), stepL, v(.18f, .12f, 0f), turn = -.7f, hipTurn = -.35f, rt = -.5f),
        .44f to bat(v(-.24f, 1.78f, .31f), v(.19f, .34f, .94f), v(-.10f, .88f, .02f), v(.08f, .50f, -.04f), stepL, v(.12f, .18f, .04f), turn = -1.1f, hipTurn = -.6f, head = -.7f, nod = .35f, rt = -.8f),
        .95f to bat(v(-.17f, 1.79f, .25f), v(.42f, .12f, .86f), v(-.10f, .88f, .02f), v(.06f, .50f, -.04f), stepL, v(.12f, .16f, .04f), turn = -1.1f, hipTurn = -.6f, head = -.7f, nod = .45f, rt = -.8f))
    /** Flat bat to the off side, away from the body. */
    val cut = stroke(0f to lifted,
        .08f to bat(v(.22f, 1.14f, .40f), v(.78f, .10f, .50f), v(.06f, .80f, -.10f), v(.02f, .40f, .28f), lf0, v(.30f, .08f, .10f), turn = .3f),
        HIT to bat(v(-.02f, .98f, .60f), v(-.12f, -.22f, .96f), v(.08f, .78f, -.04f), v(.0f, .38f, .32f), lf0, v(.34f, .07f, .16f), turn = 0f),
        .27f to bat(v(-.40f, 1.06f, .46f), v(-.92f, .10f, .30f), v(.04f, .80f, -.02f), v(-.04f, .42f, .24f), lf0, v(.34f, .07f, .16f), turn = -.5f),
        .45f to bat(v(-.44f, 1.34f, .43f), v(-.75f, .60f, .28f), v(.02f, .82f, -.02f), v(-.02f, .46f, .14f), lf0, v(.32f, .07f, .14f), turn = -.9f, head = -.4f),
        .90f to bat(v(-.42f, 1.32f, .40f), v(-.72f, .63f, .35f), v(.02f, .83f, -.02f), v(-.02f, .46f, .14f), lf0, v(.32f, .07f, .14f), turn = -.9f, head = -.3f))
    /** Swivel and swing across to the leg side. */
    val pull = stroke(0f to lifted,
        .08f to bat(v(.24f, 1.10f, .36f), v(.80f, .10f, .40f), v(.04f, .82f, -.06f), v(.02f, .46f, .16f), v(-.20f, .10f, -.06f), rf0, turn = .2f),
        HIT to bat(v(-.30f, 1.02f, .48f), v(-.40f, -.16f, .88f), v(.02f, .82f, -.02f), v(.0f, .46f, .14f), v(-.18f, .12f, -.18f), v(.18f, .07f, .06f), turn = -.5f, hipTurn = -.4f),
        .27f to bat(v(-.50f, 1.20f, .02f), v(-.82f, .20f, -.50f), v(.0f, .83f, .0f), v(-.02f, .48f, .06f), v(-.10f, .14f, -.30f), v(.16f, .07f, .06f), turn = -1.3f, hipTurn = -.9f, head = -.5f, lt = -.3f),
        .45f to bat(v(-.26f, 1.50f, -.26f), v(.40f, .34f, -.84f), v(.0f, .85f, .0f), v(-.02f, .50f, .0f), v(-.06f, .10f, -.34f), v(.14f, .08f, .06f), turn = -1.8f, hipTurn = -1.3f, head = -.2f, nod = .15f),
        .90f to bat(v(-.24f, 1.48f, -.28f), v(.46f, .30f, -.84f), v(.0f, .86f, .0f), v(-.02f, .50f, .0f), v(-.06f, .07f, -.34f), v(.14f, .07f, .06f), turn = -1.8f, hipTurn = -1.3f, head = -.2f, nod = .2f))
    /** Front foot out towards the off side and the bat through the line, finishing high: through the covers. */
    val coverDrive = stroke(0f to lifted,
        .08f to bat(v(.16f, .98f, .36f), v(.66f, -.66f, .20f), v(-.06f, .80f, -.02f), v(-.06f, .42f, .24f), v(-.38f, .16f, .16f), rf0, turn = .15f),
        HIT to bat(v(-.16f, .84f, .50f), v(.02f, -.96f, .34f), v(-.14f, .78f, .04f), v(-.10f, .41f, .26f), v(-.42f, .07f, .24f), rf0, turn = -.05f),
        .26f to bat(v(-.36f, 1.10f, .66f), v(-.62f, -.06f, .72f), v(-.18f, .80f, .06f), v(-.08f, .45f, .22f), v(-.42f, .07f, .24f), v(.18f, .12f, 0f), turn = -.35f, hipTurn = -.15f, rt = -.5f),
        .42f to bat(v(-.31f, 1.66f, .49f), v(-.27f, .58f, .75f), v(-.18f, .82f, .06f), v(-.04f, .49f, .10f), v(-.42f, .07f, .24f), v(.14f, .16f, .02f), turn = -.75f, hipTurn = -.35f, head = -.9f, nod = .05f, rt = -.7f),
        .90f to bat(v(-.25f, 1.71f, .40f), v(-.08f, .32f, .91f), v(-.16f, .84f, .06f), v(-.02f, .50f, .08f), v(-.42f, .07f, .24f), v(.14f, .14f, .02f), turn = -.75f, hipTurn = -.35f, head = -.8f, nod = .1f, rt = -.7f))
    /** Wrists rolled over at the last moment to send it to the leg side, off the pads. */
    val flick = stroke(0f to lifted,
        .08f to bat(v(.14f, .96f, .32f), v(.66f, -.70f, 0f), v(-.06f, .80f, -.04f), v(-.06f, .42f, .22f), v(-.40f, .14f, 0f), rf0, turn = .12f),
        HIT to bat(v(-.18f, .84f, .34f), v(.10f, -.99f, .02f), v(-.14f, .78f, -.02f), v(-.10f, .41f, .22f), v(-.44f, .07f, -.02f), rf0, turn = -.2f, hipTurn = -.1f),
        .24f to bat(v(-.34f, .96f, .10f), v(-.40f, -.62f, -.66f), v(-.16f, .80f, -.02f), v(-.08f, .44f, .16f), v(-.44f, .07f, -.02f), v(.18f, .12f, 0f), turn = -.8f, hipTurn = -.45f, head = -.6f, rt = -.5f),
        .42f to bat(v(-.24f, 1.34f, -.16f), v(.20f, .50f, -.84f), v(-.14f, .82f, -.02f), v(-.04f, .48f, .06f), v(-.44f, .07f, -.02f), v(.14f, .14f, .02f), turn = -1.2f, hipTurn = -.7f, head = -.4f, nod = .1f, rt = -.7f),
        .90f to bat(v(-.22f, 1.32f, -.18f), v(.26f, .46f, -.84f), v(-.12f, .84f, -.02f), v(-.02f, .49f, .04f), v(-.44f, .07f, -.02f), v(.14f, .12f, .02f), turn = -1.2f, hipTurn = -.7f, head = -.3f, nod = .15f, rt = -.7f))
    /** Down on one knee, the bat swept flat across the line to the leg side: for slow balls and spin. */
    val sweep = stroke(0f to lifted,
        .08f to bat(v(-.10f, .74f, .52f), v(-.20f, -.30f, .93f), v(-.08f, .60f, .04f), v(-.08f, .40f, .30f), v(-.60f, .07f, .12f), v(.22f, .07f, -.06f), turn = .1f, nod = -.3f),
        HIT to bat(v(-.46f, .52f, .34f), v(-.66f, -.70f, .20f), v(-.10f, .52f, .06f), v(-.10f, .38f, .32f), v(-.64f, .07f, .12f), v(.22f, .07f, -.06f), turn = -.35f, hipTurn = -.2f, nod = -.35f),
        .26f to bat(v(-.40f, .56f, -.12f), v(-.32f, -.46f, -.83f), v(-.10f, .52f, .06f), v(-.10f, .38f, .32f), v(-.64f, .07f, .12f), v(.22f, .07f, -.06f), turn = -.9f, hipTurn = -.45f, head = -.6f, nod = -.25f),
        .44f to bat(v(-.20f, .92f, -.30f), v(.20f, .36f, -.91f), v(-.10f, .56f, .06f), v(-.06f, .42f, .22f), v(-.64f, .07f, .12f), v(.22f, .07f, -.06f), turn = -1.2f, hipTurn = -.6f, head = -.4f),
        .90f to bat(v(-.18f, .94f, -.30f), v(.24f, .34f, -.91f), v(-.10f, .58f, .06f), v(-.06f, .43f, .20f), v(-.64f, .07f, .12f), v(.22f, .07f, -.06f), turn = -1.2f, hipTurn = -.6f, head = -.3f))
    /** The pull played high, over the shoulder, at a short ball that climbs: it goes up and over. */
    val hook = stroke(0f to lifted,
        .08f to bat(v(.24f, 1.30f, .30f), v(.80f, .30f, .40f), v(.04f, .84f, -.08f), v(.02f, .48f, .12f), v(-.16f, .10f, -.08f), rf0, turn = .2f),
        HIT to bat(v(-.30f, 1.36f, .44f), v(-.42f, .18f, .88f), v(.02f, .84f, -.04f), v(0f, .48f, .10f), v(-.16f, .12f, -.20f), v(.18f, .07f, .06f), turn = -.5f, hipTurn = -.4f, nod = .15f),
        // Lift the wrists on the far side of the helmet before wrapping over
        // the shoulder. Keep the contact key and the bat direction at impact.
        .22f to bat(v(-.34f, 1.66f, .29f), v(-.91f, .38f, .16f), v(0f, .85f, 0f), v(-.02f, .50f, .04f), v(-.12f, .14f, -.26f), v(.17f, .07f, .06f), turn = -1.05f, hipTurn = -.74f, head = -.7f, nod = .21f, lt = -.2f),
        .27f to bat(v(-.30f, 1.88f, .08f), v(-.80f, .40f, -.44f), v(0f, .85f, 0f), v(-.02f, .50f, .02f), v(-.08f, .14f, -.30f), v(.16f, .07f, .06f), turn = -1.4f, hipTurn = -1.0f, head = -.4f, nod = .25f, lt = -.3f),
        .35f to bat(v(-.20f, 1.90f, -.15f), v(-.22f, .54f, -.81f), v(0f, .86f, 0f), v(-.02f, .50f, 0f), v(-.07f, .13f, -.32f), v(.15f, .08f, .06f), turn = -1.72f, hipTurn = -1.25f, head = -.25f, nod = .31f),
        .45f to bat(v(-.20f, 1.78f, -.24f), v(.42f, .56f, -.72f), v(0f, .86f, 0f), v(-.02f, .50f, 0f), v(-.06f, .10f, -.34f), v(.14f, .08f, .06f), turn = -1.9f, hipTurn = -1.35f, head = -.2f, nod = .35f),
        .90f to bat(v(-.18f, 1.76f, -.26f), v(.46f, .52f, -.72f), v(0f, .86f, 0f), v(-.02f, .50f, 0f), v(-.06f, .07f, -.34f), v(.14f, .07f, .06f), turn = -1.9f, hipTurn = -1.35f, head = -.2f, nod = .4f))
    /** A soft turn of the wrists to send it fine. */
    val glance = stroke(0f to lifted,
        .08f to bat(v(.06f, .94f, .38f), v(.50f, -.80f, .10f), v(-.02f, .80f, -.06f), v(-.02f, .42f, .24f), lf0, rf0),
        HIT to bat(v(-.16f, .90f, .44f), v(.10f, -.96f, .26f), v(-.04f, .80f, -.04f), v(-.04f, .42f, .24f), v(-.26f, .07f, .04f), rf0, turn = -.15f),
        .30f to bat(v(-.28f, .98f, .34f), v(-.16f, -.78f, .60f), v(-.04f, .82f, -.02f), v(-.04f, .44f, .18f), v(-.26f, .07f, .04f), rf0, turn = -.6f, hipTurn = -.2f, head = -.4f),
        .90f to bat(v(-.24f, .98f, .32f), v(-.10f, -.84f, .50f), v(-.02f, .84f, -.02f), v(-.02f, .46f, .14f), v(-.26f, .07f, .04f), rf0, turn = -.5f, hipTurn = -.2f, head = -.1f))
    /** Running between the wickets with the bat in one hand. */
    fun batRun(phase: Float) = run(phase, .95f).let { p -> p.with(bat = V3(.1f, -.45f, .85f + .1f * sin(phase * 6.28f))) }

    /** Overarm throw; the ball leaves at 0. */
    val throwIt = Track(
        -.42f to ready(0f),
        -.22f to Pose(hip = v(0f, .88f, -.08f), lean = v(.04f, .48f, -.12f), hipTurn = .6f, turn = .9f, lh = v(-.20f, 1.34f, .50f), rh = v(.36f, 1.30f, -.44f), lf = v(-.10f, .20f, .30f), rf = v(.12f, .07f, -.16f), head = -.8f),
        -.08f to Pose(hip = v(0f, .88f, .08f), lean = v(.0f, .50f, .0f), hipTurn = .2f, turn = .5f, lh = v(-.34f, 1.10f, .36f), rh = v(.42f, 1.62f, -.22f), lf = v(-.10f, .07f, .44f), rf = v(.12f, .10f, -.20f), head = -.4f),
        0f to Pose(hip = v(0f, .88f, .16f), lean = v(-.04f, .48f, .14f), turn = -.1f, lh = v(-.34f, .96f, .14f), rh = v(.20f, 1.78f, .52f), lf = v(-.10f, .07f, .44f), rf = v(.12f, .16f, -.16f), rt = -.5f),
        .16f to Pose(hip = v(0f, .86f, .26f), lean = v(-.04f, .42f, .28f), turn = -.7f, lh = v(-.32f, .88f, .02f), rh = v(-.14f, .86f, .72f), lf = v(-.10f, .07f, .44f), rf = v(.12f, .22f, .02f), head = .5f, rt = -.7f),
        .50f to ready(0f))
    /** Bending down to the ball, it is in the hands at 0. */
    val pickUp = Track(-.30f to run(.1f, .8f), 0f to Pose(hip = v(0f, .58f, -.10f), lean = v(0f, .30f, .40f), lh = v(-.10f, .14f, .42f), rh = v(.10f, .14f, .42f), lf = v(-.22f, .07f, .20f), rf = v(.22f, .07f, -.16f), nod = -.5f), .22f to Pose(hip = v(0f, .80f, 0f), lean = v(0f, .48f, .10f), lh = v(-.06f, 1.10f, .34f), rh = v(.10f, 1.10f, .34f), lf = v(-.16f, .07f, .14f), rf = v(.16f, .07f, -.10f)))
    /** Waiting under a high ball with both hands up, then holding it. */
    val catchIt = Track(-.35f to ready(0f), 0f to Pose(hip = v(0f, .84f, 0f), lean = v(0f, .50f, -.02f), lh = v(-.07f, 1.66f, .30f), rh = v(.07f, 1.66f, .30f), lf = v(-.18f, .07f, .10f), rf = v(.18f, .07f, -.08f), nod = .45f), .20f to Pose(hip = v(0f, .74f, 0f), lean = v(0f, .46f, .10f), lh = v(-.06f, 1.16f, .22f), rh = v(.06f, 1.16f, .22f), lf = v(-.20f, .07f, .10f), rf = v(.20f, .07f, -.10f), nod = -.2f))

    /** Right foot kick; the ball is met at 0. Run up before it with [run]. */
    val kick = Track(
        -.34f to run(.25f, .9f),
        -.16f to Pose(hip = v(0f, .86f, -.10f), lean = v(.02f, .50f, -.04f), hipTurn = .45f, turn = -.35f, lh = v(-.55f, 1.26f, .10f), rh = v(.34f, 1.00f, -.26f), lf = v(-.12f, .07f, .14f), rf = v(.14f, .50f, -.56f), nod = -.35f, rt = -1.1f),
        0f to Pose(hip = v(-.02f, .86f, .04f), lean = v(-.06f, .50f, .02f), hipTurn = -.10f, turn = .10f, lh = v(-.50f, 1.10f, -.06f), rh = v(.42f, 1.06f, .02f), lf = v(-.14f, .07f, .12f), rf = v(.10f, .11f, .34f), nod = -.35f, rt = -.6f),
        .14f to Pose(hip = v(-.02f, .90f, .14f), lean = v(-.04f, .50f, -.08f), hipTurn = -.50f, turn = .45f, lh = v(-.30f, 1.16f, .30f), rh = v(.44f, 1.12f, -.24f), lf = v(-.14f, .12f, .14f), rf = v(-.02f, .82f, .86f), nod = -.1f, rt = -.3f, lt = -.4f),
        .34f to Pose(hip = v(0f, .88f, .34f), lean = v(0f, .50f, .04f), hipTurn = -.25f, turn = .2f, lh = v(-.34f, 1.02f, .34f), rh = v(.36f, 1.02f, .10f), lf = v(-.12f, .14f, .22f), rf = v(.04f, .34f, .66f), lt = -.5f),
        .60f to Pose(hip = v(0f, .88f, .60f), lh = v(-.30f, .86f, .62f), rh = v(.30f, .86f, .62f), lf = v(-.12f, .07f, .60f), rf = v(.12f, .07f, .62f)))

    /** A goalkeeper going to his right (+x). [k] 0 standing low .. 1 stretched out; [high] 0 along the ground .. 1 top corner. Place him with a move of [diveReach]. */
    fun dive(k: Float, high: Float): Pose {
        val low = Pose(hip = v(0f, .66f, -.06f), lean = v(0f, .42f, .22f), lh = v(-.34f, .78f, .30f), rh = v(.34f, .78f, .30f), lf = v(-.28f, .07f, 0f), rf = v(.28f, .07f, 0f), nod = -.1f)
        val push = Pose(hip = v(.30f, .62f + .14f * high, 0f), lean = v(.30f, .40f, .10f), lh = v(.20f, 1.00f + .3f * high, .34f), rh = v(.78f, .94f + .5f * high, .30f), lf = v(-.30f, .08f, 0f), rf = v(.26f, .08f, 0f), head = .5f, roll = .5f)
        val y = .38f + 1.05f * high
        val out = Pose(hip = v(.95f, y, 0f), lean = v(.49f, .10f + .10f * high, .04f), lh = v(1.92f, y + .28f + .16f * high, .16f), rh = v(1.98f, y + .10f + .16f * high, .12f), lf = v(.10f, y - .02f, -.06f), rf = v(.16f, y - .24f, .02f), head = .2f, roll = 1.2f, lt = -.9f, rt = -.9f)
        return if (k < .4f) low.mix(push, (k / .4f).let { it * it * (3 - 2 * it) }) else push.mix(out, ((k - .4f) / .6f).let { it * (2 - it) })
    }
    const val diveReach = 1.95f
}

private val skin = Skin()
private class Part(var far: Float = 0f, var draw: () -> Unit = {})

private fun elbow(a: V3, b: V3, l1: Float, l2: Float, pole: V3): Pair<V3, V3> {
    val way = b - a; val far = way.length.coerceIn(.05f, (l1 + l2) * .998f); val u = way.unit(); val end = a + u * far
    val x = (l1 * l1 - l2 * l2 + far * far) / (2 * far); val hgt = sqrt(max(0f, l1 * l1 - x * x))
    val side = (pole - u * (pole dot u)).unit()
    return a + u * x + side * hgt to end
}

/** Two gloves share one rigid handle. Intersect the two arm reach constraints
 * before posing the elbows so neither hand can be shortened away from the bat.
 * A runner carries the same bat in the right hand only. */
internal class BatGrip(val centre: V3, val axis: V3, val both: Boolean) {
    fun hand(side: Float) = centre + axis * (if (both) side * .061f else 0f)
}

// The shot solver and renderer need the same reachable contact point.
internal fun Pose.battingGrip(): BatGrip {
    val spine = v(3).unit()
    val centre = v(0) + v(3) - spine * .05f
    val flat = V3(cos(f[7]) * .185f, 0f, -sin(f[7]) * .185f)
    val across = flat - spine * ((flat dot spine) * f[27].coerceIn(0f, 1f))
    return battingGrip(this, centre - across, centre + across)
}

internal fun battingGrip(pose: Pose, left: V3, right: V3): BatGrip {
    val l = pose.v(8)
    val r = pose.v(11)
    val axis = pose.v(22).unit()
    val both = (l - r).length < .24f
    var centre = if (both) l.to(r, .5f) else r
    fun constrain(shoulder: V3, offset: Float) {
        val delta = centre + axis * offset - shoulder
        if (delta.length > .635f) centre = shoulder + delta.unit() * .635f - axis * offset
    }
    if (both) repeat(5) {
        constrain(left, -.061f)
        constrain(right, .061f)
    } else constrain(right, 0f)
    return BatGrip(centre, axis, both)
}

/** Draws one person. [left] makes a mirror image (a left-hander). [ball] is drawn in the right hand when given. */
internal fun DrawScope.drawFigure(cam: SportCamera, place: V3, facing: Float, pose: Pose, kit: Kit, withBat: Boolean = false, left: Boolean = false, shadow: Boolean = true, ball: Color? = null, ink: TextMeasurer? = null, dim: Float = 0f) {
    val s = cam.scale(place + V3(0f, 1f, 0f)); if (!cam.sees(place, .9f)) return
    val scr = cam.at(place); if (scr.x < -s * 2.5f || scr.x > cam.w + s * 2.5f) return
    val c = cos(facing); val sn = sin(facing); val mir = if (left) -1f else 1f; val tall = kit.tall
    fun dir(p: V3) = V3((p.x * mir) * c + p.z * sn, p.y, -(p.x * mir) * sn + p.z * c)
    fun body(p: V3) = place + dir(p) * tall
    fun twist(p: V3, a: Float) = V3(p.x * cos(a) + p.z * sin(a), p.y, -p.x * sin(a) + p.z * cos(a))
    val f = pose.f; val hip = pose.v(0); val lean = pose.v(3); val neck = hip + lean; val roll = f[27]
    val spine = lean.unit()
    fun across(x: Float, a: Float): V3 { val flat = twist(V3(x, 0f, 0f), a); return flat - spine * (flat dot spine * roll.coerceIn(0f, 1f)) }
    val shL = neck + across(-.185f, f[7]) - spine * .05f; val shR = neck + across(.185f, f[7]) - spine * .05f
    val hpL = hip + across(-.095f, f[6]); val hpR = hip + across(.095f, f[6])
    val grip = if (withBat) battingGrip(pose, shL, shR) else null
    val fine = s > 60f; val n = if (s > 220f) 16 else if (fine) 11 else 7
    fun tone(col: Color) = if (dim > 0f) lerp(col, Color(0xFF0B1230), dim) else col

    if (shadow) {
        val g = cam.at(V3(place.x + dir(hip).x, 0f, place.z + dir(hip).z))
        val lift = (place.y + min(f[15], f[18]) - .08f).coerceAtLeast(0f)
        if (fine) for (joint in intArrayOf(14, 17)) {
            val shoe = body(pose.v(joint))
            val contact = (1f - (shoe.y - .08f) / .22f).coerceIn(0f, 1f)
            if (contact > 0f) {
                val point = cam.at(shoe.copy(y = 0f))
                drawOval(Color.Black.copy(alpha = .32f * contact), point - Offset(.115f * s, .035f * s), Size(.23f * s, .07f * s))
            }
        }
        // Place the cast shadow on the ground. A wide screen-space oval makes
        // even a stationary athlete look like they are on a moving platform.
        val strength = .16f / (1f + lift * 2f)
        if (fine) {
            fun onGround(joint: V3): Offset {
                val p = body(joint)
                return cam.at(V3(p.x - .26f * p.y, 0f, p.z + .18f * p.y))
            }
            val pelvis = onGround(hip)
            val chest = onGround(neck)
            val shade = Color(0xFF1B2A44).copy(alpha = strength)
            for (j in intArrayOf(14, 17)) drawLine(shade, onGround(pose.v(j)), pelvis, .097f*s, StrokeCap.Round)
            drawLine(shade, pelvis, chest, .26f*s, StrokeCap.Round)
            drawCircle(shade, .089f*s, onGround(neck + spine * .20f))
            if (grip != null) {
                val hands = onGround(grip.centre)
                drawLine(shade, onGround(shR), hands, .074f*s, StrokeCap.Round)
                if (grip.both) drawLine(shade, onGround(shL), hands, .068f*s, StrokeCap.Round)
                val splice = onGround(grip.centre + grip.axis * .17f)
                drawLine(shade, hands, splice, .033f*s)
                drawLine(shade, splice, onGround(grip.centre + grip.axis * .74f), .085f*s, StrokeCap.Round)
            }
        } else {
            drawOval(Color.Black.copy(alpha = strength), g - Offset(.25f*s,.05f*s), Size(.5f*s,.10f*s))
        }
    }

    val parts = ArrayList<Part>(18)
    /** A limb or a piece of cloth: circles in space with a skin over them, lit from the upper left. */
    fun piece(col: Color, vararg ball: Pair<V3, Float>, bias: Float = 0f, after: (() -> Unit)? = null) {
        var far = 0f; for ((p, _) in ball) far += cam.far(body(p)); far = far / ball.size + bias
        parts += Part(far) {
            skin.clear(); var x0 = 1e9f; var y0 = 1e9f; var x1 = -1e9f; var y1 = -1e9f; var rr = 0f
            for ((p, r) in ball) { val q = body(p); val o = cam.at(q); val pr = r * tall * cam.scale(q); skin.add(o, pr, n); x0 = min(x0, o.x - pr); x1 = max(x1, o.x + pr); y0 = min(y0, o.y - pr); y1 = max(y1, o.y + pr); rr = max(rr, pr) }
            val path = skin.close(); val k = tone(col)
            if (!fine) { drawPath(path, k) } else {
                val a = cam.at(body(ball.first().first)); val b = cam.at(body(ball.last().first)); var ax = b - a
                val len = ax.getDistance(); var nrm = if (len < rr * .3f) Offset(-.6f, -.8f) else Offset(-ax.y / len, ax.x / len)
                if (nrm.x * -.55f + nrm.y * -.83f < 0) nrm = -nrm
                val mid = Offset((x0 + x1) / 2, (y0 + y1) / 2)
                drawPath(path, Brush.linearGradient(0f to k.lit(.24f), .42f to k, 1f to k.lit(-.36f), start = mid + nrm * rr, end = mid - nrm * rr))
            }
            after?.invoke()
        }
    }

    // Legs
    val knee = { side: Float -> twist(V3(side * .22f, .05f, 1f), f[6]) }
    for ((side, hp, at, pitch) in listOf(Leg(-1f, hpL, pose.v(14), f[25]), Leg(1f, hpR, pose.v(17), f[26]))) {
        val (kn, an) = elbow(hp, at, .43f, .43f, knee(side) + spine * (-.4f * roll))
        val shin = if (kit.shorts) kit.socks ?: kit.skin else kit.trousers
        if (kit.shorts) { piece(kit.skin, hp.to(kn, .45f) to .084f, kn to .066f); piece(kit.trousers, hp to .108f, hp.to(kn, .58f) to .102f, bias = -.05f) } else piece(kit.trousers, hp to .104f, kn to .072f)
        if (kit.pads) {
            val fwd = twist(V3(0f, 0f, 1f), f[6]); val up = kn + (kn - an).unit() * .13f + fwd * .05f
            piece(Color(0xFFF2F1EC), up to .075f, kn + fwd * .055f to .088f, an + fwd * .045f to .078f, bias = -.06f) {
                if (fine) {
                    val top = cam.at(body(kn + fwd * .055f))
                    val base = cam.at(body(an + fwd * .045f))
                    val shinAxis = base - top
                    val acrossPad = Offset(-shinAxis.y, shinAxis.x) / shinAxis.getDistance().coerceAtLeast(1f)
                    val radius = .08f * tall * cam.scale(body(kn))
                    for (rib in -1..1) {
                        val offset = acrossPad * (rib * radius * .42f)
                        drawLine(tone(Color(0xFFBCBBC1)), top + offset, base + offset, radius * .09f)
                    }
                    for (t in listOf(-.08f, .18f, .68f, .88f)) {
                        val o = top + shinAxis * t
                        val strap = if (t == .18f || t == .68f) kit.shirt else Color(0xFFB9B7B0)
                        val span = acrossPad * (radius * .91f)
                        drawLine(tone(strap), o - span, o + span, radius * .18f, StrokeCap.Round)
                    }
                }
            }
        } else piece(shin, kn to .066f, an to .046f)
        val turnedOut = twist(V3(side * .22f, 0f, 1f).unit(), f[6]); val low = -sin(-pitch); val toe = an + V3(turnedOut.x * cos(pitch), low, turnedOut.z * cos(pitch)).unit() * .17f
        piece(kit.shoes, an + V3(0f, -.025f, 0f) - turnedOut * .05f to .046f, an + V3(0f, -.02f, 0f) to .050f, toe + V3(0f, -.032f, 0f) to .038f, bias = -.02f)
    }

    // Body
    val number = kit.number
    if (kit.coat) piece(kit.shirt, hpL to .125f, hpR to .125f, hip - V3(0f, .34f, 0f) + twist(V3(-.10f, 0f, 0f), f[6]) to .12f, hip - V3(0f, .34f, 0f) + twist(V3(.10f, 0f, 0f), f[6]) to .12f, bias = -.04f)
    else piece(kit.trousers, hpL to .098f, hpR to .098f, hip + spine * .07f to .115f, bias = .02f)
    val chest = neck.to(hip, .42f); val fwdChest = twist(V3(0f, 0f, 1f), f[7])
    piece(kit.shirt, shL to .082f, shR to .082f, chest to .165f, hpL + spine * .02f to .078f, hpR + spine * .02f to .078f, bias = -.03f) {
        if (fine) {
            val back = body(neck.to(hip, .40f) - fwdChest * .15f); val front = body(neck.to(hip, .40f) + fwdChest * .15f); val seeBack = cam.far(back) < cam.far(front)
            val r = cam.scale(back)
            // A stripe of the second colour down each side and round the collar.
            for (sd in listOf(-1f, 1f)) { val a = cam.at(body((if (sd < 0) shL else shR) - spine * .09f + twist(V3(sd * .045f, 0f, 0f), f[7]))); val b = cam.at(body(hip + spine * .02f + twist(V3(sd * .125f, 0f, 0f), f[6]))); drawLine(tone(kit.trim).copy(alpha = .85f), a, b, r * .022f, StrokeCap.Round) }
            if (grip != null) {
                val collar = body(neck - spine * .024f)
                val seam = twist(V3(.091f, 0f, 0f), f[7])
                val mid = cam.at(collar)
                for (sign in listOf(-1f, 1f)) {
                    val edge = cam.at(body(neck + seam * sign))
                    drawLine(tone(kit.trim), mid, edge, r * .024f, StrokeCap.Round)
                }
            }
            if (number != null && ink != null && seeBack) {
                val face = (-fwdChest.let { dir(it) } dot cam.toEye(back)); if (face > .35f) {
                    val m = ink.measure("$number", TextStyle(tone(kit.trim), fontSize = (r * .20f * tall / density).sp / fontScale, fontWeight = FontWeight.Black)); val o = cam.at(back)
                    val tiltTop = cam.at(body(neck)) - cam.at(body(hip)); val deg = kotlin.math.atan2(tiltTop.x, -tiltTop.y) * 180f / PI.toFloat()
                    withTransform({ rotate(deg, o); scale(face.coerceIn(.4f, 1f), 1f, o) }) { drawText(m, topLeft = o - Offset(m.size.width / 2f, m.size.height / 2f)) }
                }
            }
        }
    }

    // Arms
    for ((side, sh, target) in listOf(Triple(-1f, shL, pose.v(8)), Triple(1f, shR, pose.v(11)))) {
        val gripping = grip != null && (grip.both || side > 0f)
        val at = if (gripping) grip!!.hand(side) else target
        val pole = if (gripping) V3(side * .83f, -.62f, .12f) else twist(V3(side * .75f, -.75f, -.55f), f[7])
        val (el, hd) = if (gripping) elbow(sh, at, .33f, .31f, pole) else elbow(sh, at, .285f, .265f, pole)
        piece(kit.shirt, sh to .076f, (if (kit.sleeves) el else sh.to(el, .62f)) to .060f, bias = -.01f)
        if (kit.sleeves) piece(kit.shirt, el to .058f, hd to .040f) else piece(kit.skin, sh.to(el, .55f) to .046f, el to .045f, bias = .0f).also { piece(kit.skin, el to .046f, hd to .034f) }
        val g = kit.gloves; val w = (hd - el).unit()
        if (gripping && g != null) {
            val axis = grip!!.axis
            piece(kit.trim, hd - w * .085f to .045f, hd - w * .038f to .048f, bias = -.045f)
            piece(kit.shirt, hd - w * .071f to .049f, hd - w * .055f to .050f, bias = -.050f)
            if (!fine) {
                piece(g, hd - axis * .028f to .052f, hd + axis * .028f to .052f, bias = -.07f)
            } else {
                // Build both sides of a closed glove around the shaft. Mirror the
                // thumbs and rotate the pads with the forearm through the stroke.
                val normal = w - axis * (w dot axis)
                val palm = if (normal.length > .01f) normal.unit() else
                    (axis cross if (abs(axis.y) < .9f) V3(0f, 1f, 0f) else V3(1f, 0f, 0f)).unit()
                val wrap = (axis cross palm) * side
                val back = hd - palm * .026f
                piece(g, back - axis * .027f to .036f, back + axis * .027f to .036f, bias = -.074f)
                piece(g.lit(-.24f), hd - axis * .018f to .043f, hd + axis * .018f to .043f, bias = -.062f)
                for (finger in 0..3) {
                    val root = hd + axis * ((finger - 1.5f) * .027f)
                    val joint = root + palm * .031f + wrap * .032f
                    val tip = root + palm * .038f - wrap * .014f
                    piece(g, root - palm * .028f + wrap * .034f to .014f, joint to .014f, bias = -.08f)
                    piece(g, joint to .013f, tip to .012f, bias = -.081f)
                }
                piece(g, back - wrap * .029f to .023f,
                    hd + palm * .015f - wrap * .037f - axis * (side * .029f) to .019f, bias = -.084f)
            }
        } else if (g != null) piece(g, hd - w * .03f to .056f, hd + w * .05f to .062f, bias = -.03f) else piece(kit.skin, hd to .046f, hd + w * .035f to .044f, bias = -.02f)
        if (side > 0 && ball != null) parts += Part(cam.far(body(hd)) - .08f) { val q = body(hd + w * .08f); drawSportBall(cam.at(q), .052f * cam.scale(q), ball) }
    }

    if (grip != null) {
        val bat = grip.axis
        val hands = grip.centre
        val side = V3(-1f, 0f, 0f).let { (it - bat * (it dot bat)).unit() }; val wid = bat cross side
        val top = hands - bat * .148f; val shoulder = hands + bat * .17f; val toe = hands + bat * .74f
        parts += Part(cam.far(body(hands)) - .005f) {
            val r = tall * cam.scale(body(hands)); drawLine(tone(Color(0xFF1E2A4A)), cam.at(body(top)), cam.at(body(shoulder)), r * .036f, StrokeCap.Round); drawLine(tone(Color(0xFF6E86C9)), cam.at(body(top)), cam.at(body(shoulder)), r * .012f, StrokeCap.Round)
        }
        parts += Part(cam.far(body(shoulder.to(toe, .5f))) - .03f) {
            val r = cam.scale(body(hands))
            val hw = .058f; val hd = .024f
            fun corners(p: V3, d: Float, narrow: Float) = listOf(body(p + wid * (hw * narrow) + side * d), body(p - wid * (hw * narrow) + side * d))
            skin.clear(); for (q in corners(shoulder, hd * .5f, .7f) + corners(shoulder, -hd, .7f) + corners(toe, hd, 1f) + corners(toe, -hd * 1.1f, 1f) + corners(shoulder + bat * .06f, hd, 1f)) skin.add(cam.at(q), r * .012f, 6)
            drawPath(skin.close(), tone(Color(0xFFB98A4E)))
            val seen = dir(side) dot cam.toEye(body(toe)); val d = if (seen > 0) hd else -hd
            val pts = corners(shoulder + bat * .03f, d, .85f) + corners(toe, d, .92f).reversed()
            val face = Path().apply { pts.forEachIndexed { i, q -> val o = cam.at(q); if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) }; close() }
            drawPath(face, Brush.linearGradient(listOf(tone(Color(0xFFF6DDA8)), tone(Color(0xFFE2B673))), cam.at(body(shoulder)), cam.at(body(toe))))
            if (fine) { val a = shoulder + bat * .08f; val b = shoulder + bat * .26f; skin.clear(); for (q in corners(a, d, .55f) + corners(b, d, .55f)) skin.add(cam.at(q)); drawPath(skin.close(), tone(kit.shirt)); if (seen < 0) drawLine(tone(Color(0xFFCB9B58)), cam.at(body(shoulder + bat * .05f + side * d)), cam.at(body(toe + side * d)), r * .012f, StrokeCap.Round) }
        }
    }

    // Head
    val ht = f[7] * .25f + f[20]; val nod = f[21]; val hf = twist(V3(0f, sin(nod), cos(nod)), ht); val hr = twist(V3(1f, 0f, 0f), ht); val hu = hf cross hr
    val lying = roll.coerceIn(0f, 1.2f) / 1.2f
    val c0 = neck + spine * .075f + V3(0f, .085f * (1f - lying * .6f), 0f) + spine * (.07f * lying) + V3(hf.x * .02f, 0f, hf.z * .02f)
    parts += Part(cam.far(body(neck)) + .02f) { val a = body(neck - spine * .02f); drawLine(tone(kit.skin.lit(-.14f)), cam.at(a), cam.at(body(c0)), .105f * tall * cam.scale(a)) }
    parts += Part(cam.far(body(c0)) - .10f) {
        val q = body(c0); val o = cam.at(q); val r = .128f * tall * cam.scale(q); val eye = cam.toEye(q)
        fun on(x: Float, y: Float, z: Float, k: Float = 1f) = cam.at(body(c0 + (hr * x + hu * y + hf * z) * (.128f * k)))
        val front = dir(hf) dot eye
        val sk = tone(kit.skin)
        if (!fine) { drawCircle(tone(kit.hair), r, o); if (front > -.1f) drawCircle(sk, r * .9f, o + (on(0f, 0f, 1f) - o) * .25f) }
        else {
            drawCircle(com.topgames.ui.SafeBrush.radialGradient(0f to sk.lit(.06f), 1f to sk.lit(-.22f), center = o - Offset(r * .35f, r * .4f), radius = r * 1.5f), r, o)
            // Hair reaches down the back of the head.
            skin.clear(); for (a in 0 until 12) { val t = a * 2 * PI.toFloat() / 12; for (y in listOf(.30f, if (sin(t) < -.15f) -.38f else .30f, .75f)) { val k = sqrt(max(0f, 1f - y * y)) * 1.02f; val w = hr * (cos(t) * k) + hu * y + hf * (sin(t) * k - .03f); if ((dir(w) dot eye) > -.02f) skin.add(on(cos(t) * k, y, sin(t) * k - .03f)) } }
            if (front < .75f) drawPath(skin.close(), tone(kit.hair))
            // The face is a lighter cap on the front of the ball of the head.
            if (front > -.55f) {
                skin.clear(); for (a in 0 until 14) { val t = a * 2 * PI.toFloat() / 14; val x = cos(t) * .86f; val y = sin(t) * .92f - .16f; val z = sqrt(max(0f, 1f - min(.98f, x * x + y * y))); val p = hr * x + hu * y + hf * z; if ((dir(p) dot eye) > -.05f) skin.add(on(x, y, z)) }
                if (front > 0f) { val m = on(0f, -.1f, .75f); skin.add(m, r * .5f, 12) }
                drawPath(skin.close(), com.topgames.ui.SafeBrush.radialGradient(0f to sk.lit(.16f), 1f to sk.lit(-.14f), center = o - Offset(r * .3f, r * .35f), radius = r * 1.7f))
            }
            for (sd in listOf(-1f, 1f)) { val ear = hr * sd; if ((dir(ear) dot eye) > -.15f) drawCircle(sk.lit(-.08f), r * .17f, on(sd * .99f, -.10f, -.05f)) }
            if (front > .15f) {
                val joy = ((min(f[9], f[12]) - 1.53f) * 3f).coerceIn(0f, 1f)
                val down = ((-nod - .18f) * 3f).coerceIn(0f, 1f)
                val brow = tone(kit.hair.lit(-.15f))
                for (sd in listOf(-1f, 1f)) {
                    if ((dir(hr * (sd * .36f) + hf * .90f) dot eye) < .1f) continue
                    val e = on(sd * .345f, -.016f, .93f)
                    val half = r * .141f
                    drawOval(Color(0xFFF7EADD), e - Offset(half, half * .55f), Size(2 * half, half * 1.1f))
                    drawCircle(brow, r * .081f, e)
                    drawCircle(Color.White, r * .023f, e - Offset(.02f * r, .03f * r))
                    drawLine(brow, on(sd * .18f, .116f + down * .10f, .97f), on(sd * .51f, .163f + joy * .05f, .84f), .061f * r, StrokeCap.Round)
                }
                val nose = on(0f, -.26f, 1.06f)
                drawLine(sk.lit(-.18f), on(-.09f, -.27f, .93f), nose, .053f * r, StrokeCap.Round)
                drawLine(sk.lit(.18f), on(.025f, -.12f, 1f), nose, .048f * r, StrokeCap.Round)
                val corner = -.48f + .09f * joy - .06f * down
                val ml = on(-.215f, corner, .84f); val mr = on(.215f, corner, .84f)
                val mb = on(0f, -.52f - .12f * joy + .08f * down, .87f)
                drawPath(Path().apply { moveTo(ml.x, ml.y); quadraticTo(mb.x, mb.y, mr.x, mr.y) },
                    sk.lit(-.54f), style = Stroke(r * .064f, cap = StrokeCap.Round))
            }
        }
        val hc = tone(kit.hatColour)
        fun ring(y: Float, k: Float, count: Int) { for (a in 0 until count) { val t = a * 2 * PI.toFloat() / count; skin.add(on(cos(t) * k, y, sin(t) * k)) } }
        fun shade() = com.topgames.ui.SafeBrush.radialGradient(0f to hc.lit(.34f), .5f to hc, 1f to hc.lit(-.35f), center = o - Offset(r * .45f, r * .8f), radius = r * 2.1f)
        fun peak(y: Float, reach: Float, wide: Float) { skin.clear(); for (a in -4..4) { val t = a / 4f * wide; skin.add(on(sin(t) * 1.02f, y, cos(t) * .9f)); skin.add(on(sin(t) * 1.02f * .9f, y - .10f, cos(t) * reach)) }; drawPath(skin.close(), hc.lit(if (kit.hat == Hat.HELMET) -.25f else -.16f)) }
        val m = if (fine) 14 else 8
        when (kit.hat) {
            Hat.CAP -> { if (front < 0) peak(.22f, 1.75f, 1f); skin.clear(); ring(.20f, 1.06f, m); ring(.62f, .86f, m); ring(.98f, .46f, m); drawPath(skin.close(), shade()); if (front >= 0) peak(.22f, 1.75f, 1f); if (fine) drawCircle(hc.lit(.25f), r * .09f, on(0f, 1.04f, 0f)) }
            Hat.HELMET -> {
                if (front < 0) peak(.30f, 1.55f, 1.1f)
                skin.clear(); ring(.12f, 1.14f, m); ring(.66f, .95f, m); ring(1.06f, .50f, m)
                for (a in 0 until 7) { val t = PI.toFloat() * (.08f + a / 6f * .84f) + PI.toFloat(); skin.add(on(cos(t) * 1.14f, -.52f, sin(t) * 1.10f)) }
                drawPath(skin.close(), shade())
                if (fine && front < -.35f && grip != null) {
                    val rim = on(0f, -.42f, -1.08f)
                    drawLine(hc.lit(-.32f), on(-.78f, -.39f, -.80f), rim, r * .15f, StrokeCap.Round)
                    drawLine(hc.lit(-.32f), rim, on(.78f, -.39f, -.80f), r * .15f, StrokeCap.Round)
                    for (side in listOf(-1f, 1f)) {
                        drawCircle(hc.lit(-.5f), r * .087f, on(.45f * side, .22f, -.98f))
                        drawCircle(hc.lit(-.5f), r * .070f, on(.65f * side, .32f, -.85f))
                    }
                }
                if (fine) { // A stripe over the top, and the grille in front of the face.
                    for (k in listOf(-.16f, .16f)) { var last: Offset? = null; for (a in 0..8) { val t = PI.toFloat() * (.10f + a / 8f * .86f); val p = V3(k, sin(t) * 1.06f + .02f, cos(t) * 1.12f); val w = hr * p.x + hu * p.y + hf * p.z; if ((dir(w) dot eye) > -.05f) { val pt = on(p.x, p.y, p.z); last?.let { drawLine(tone(kit.trim).copy(alpha = .55f), it, pt, r * .07f, StrokeCap.Round) }; last = pt } else last = null } }
                    if (front > -.35f) for (y in listOf(-.12f, -.36f, -.60f)) { var last: Offset? = null; for (a in -5..5) { val t = a / 5f * 1.35f; val w = hr * sin(t) + hf * cos(t); if ((dir(w) dot eye) > -.15f) { val pt = on(sin(t) * 1.16f, y, cos(t) * 1.28f); last?.let { drawLine(Color(0xFF2E3542), it, pt, r * .075f, StrokeCap.Round) }; last = pt } else last = null } }
                }
                if (front >= 0) peak(.30f, 1.55f, 1.1f)
            }
            Hat.SUNHAT -> { skin.clear(); ring(.30f, 1.75f, m); drawPath(skin.close(), hc.lit(-.12f)); skin.clear(); ring(.32f, 1.04f, m); ring(.95f, .78f, m); drawPath(skin.close(), shade()) }
            Hat.NONE -> if (fine) { skin.clear(); for (a in 0 until m) { val t = a * 2 * PI.toFloat() / m; skin.add(on(cos(t) * 1.04f, .34f + .10f * sin(t), sin(t) * 1.02f)) }; ring(.80f, .74f, m); ring(1.04f, .34f, m); drawPath(skin.close(), tone(kit.hair)) }
        }
    }
    parts.sortByDescending { it.far }; for (p in parts) p.draw()
}

private data class Leg(val side: Float, val hip: V3, val foot: V3, val pitch: Float)

/** A shiny ball with its light from the upper left. */
internal fun DrawScope.drawSportBall(at: Offset, r: Float, col: Color) {
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(0f to col.lit(.55f), .45f to col, 1f to col.lit(-.45f), center = at - Offset(r * .35f, r * .42f), radius = r * 1.7f), r, at)
}

/** Draws straight into a picture that is kept, for things too heavy to draw every frame. */
internal fun bake(w: Int, h: Int, draw: DrawScope.() -> Unit): ImageBitmap {
    val b = ImageBitmap(w, h); CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(b), Size(w.toFloat(), h.toFloat()), draw); return b
}

// ==================== STADIUM ====================

/** One stretch of a stand on the ground, seen from inside: from (ax, az) to (bx, bz). */
internal class Bay(val ax: Float, val az: Float, val bx: Float, val bz: Float) { val nx: Float; val nz: Float; init { val dx = bx - ax; val dz = bz - az; val l = sqrt(dx * dx + dz * dz); nx = dz / l; nz = -dx / l } }

/** Stands, boards, roof and floodlights. [bays] go round clockwise seen from above; [lamps] are the feet of the light masts. */
internal class Arena(private val bays: List<Bay>, private val lamps: List<V3>, private val tint: List<Color>, private val words: List<String>, private val ink: TextMeasurer, private val lampHeight: Float = 36f) {
    private val people = listOf(false, true).map { up -> crowd(up) }
    private val boards = boardPicture()
    private val glow = bake(256, 256) { drawRect(com.topgames.ui.SafeBrush.radialGradient(0f to Color.White, .10f to Color(0xEEFFFFFF), .26f to Color(0x66DCE8FF), .55f to Color(0x1EB9CCFF), 1f to Color.Transparent, center = center, radius = 128f)) }
    private val stars = Random(4).let { r -> List(70) { Triple(r.nextFloat(), r.nextFloat(), r.nextFloat()) } }
    private val flash = Random(9)
    /** Which way is outwards at the start of each bay: half way between it and the one before, so that stands meet without gaps, also in corners. */
    private val outs = bays.indices.map { i -> val b = bays[i]; val p = bays[(i + bays.size - 1) % bays.size]; if (abs(p.bx - b.ax) + abs(p.bz - b.az) > .1f) V3(-b.nx, 0f, -b.nz) else { val x = -(b.nx + p.nx); val z = -(b.nz + p.nz); val k = 2f / (x * x + z * z).coerceAtLeast(.2f); V3(x * k, 0f, z * k) } }

    private fun crowd(up: Boolean) = bake(960, 220) {
        val rng = Random(3)
        drawRect(Color(0xFF1B2138)); val rows = 8; val rh = size.height / rows; val sw = size.width / 60f
        for (r in 0 until rows) {
            val y = r * rh; drawRect(Color(0xFF39415F), Offset(0f, y + rh * .80f), Size(size.width, rh * .20f)); drawRect(Color(0xFF4B5577), Offset(0f, y + rh * .80f), Size(size.width, rh * .05f))
            for (i in 0 until 60) {
                val g = rng.nextFloat(); val pick = rng.nextFloat(); val x = (i + .5f) * sw + (rng.nextFloat() - .5f) * sw * .24f
                if (i % 20 == 0) { drawRect(Color(0xFF59648A), Offset(i * sw + sw * .1f, y), Size(sw * .8f, rh)); drawRect(Color(0xFF454E6E), Offset(i * sw + sw * .1f, y + rh * .5f), Size(sw * .8f, rh * .5f)); continue }
                if (g < .04f) continue
                val col = if (pick < .40f) tint[0] else if (pick < .62f) tint[1] else Crowd[(pick * 997).toInt() % Crowd.size]
                val face = Faces[(g * 991).toInt() % Faces.size]; val hop = if (up) rh * (.06f + .14f * rng.nextFloat()) else 0f; val cy = y + rh * .40f - hop; val k = .9f + .2f * rng.nextFloat()
                drawRoundRect(col.lit(-.10f), Offset(x - sw * .33f * k, cy), Size(sw * .66f * k, rh * .62f), CornerRadius(sw * .24f)); drawRoundRect(col.lit(.14f), Offset(x - sw * .33f * k, cy), Size(sw * .34f * k, rh * .30f), CornerRadius(sw * .2f))
                if (up && pick > .25f) for (s in listOf(-1f, 1f)) drawLine(face, Offset(x + s * sw * .28f, cy + rh * .10f), Offset(x + s * sw * (.34f + .12f * g), cy - rh * (.28f + .16f * g)), sw * .15f, StrokeCap.Round)
                drawCircle(Color(0xFF241A18), sw * .25f * k, Offset(x, cy - rh * .10f)); drawCircle(face, sw * .21f * k, Offset(x, cy - rh * .06f))
                if (g > .90f) drawRect(tint[(i + r) % 2].lit(.2f), Offset(x + sw * .2f, cy - rh * .5f), Size(sw * .9f, rh * .30f))
            }
        }
        drawRect(Brush.verticalGradient(listOf(Color(0xFF0A1026).copy(alpha = .62f), Color(0xFF0A1026).copy(alpha = .16f), Color(0xFF0A1026).copy(alpha = .05f))))
    }
    private fun boardPicture() = bake(2640, 64) {
        // One round is 2400 wide; the first 240 come again at the end, so that any piece can be cut out whole.
        val each = 2400f / words.size
        (words + words.first()).forEachIndexed { at, t ->
            val i = at % words.size; if (at > 0 && i == 0) drawRect(Color.Black, Offset(2400f, 0f), Size(240f, size.height))
            val col = listOf(Color(0xFF16307A), Color(0xFFB3223E), Color(0xFF0E6A58), Color(0xFF6B2C91))[i % 4]
            drawRect(Brush.horizontalGradient(listOf(col.lit(-.25f), col.lit(.12f), col.lit(-.25f)), at * each, (at + 1) * each), Offset(at * each, 0f), Size(each, size.height))
            val m = ink.measure(t, TextStyle(Color.White, fontSize = 34.sp, fontWeight = FontWeight.Black)); val k = min(1f, each * .86f / m.size.width) * min(1f, 50f / m.size.height)
            withTransform({ translate(at * each + each / 2 - m.size.width * k / 2, size.height / 2 - m.size.height * k / 2); scale(k, k, Offset.Zero) }) { drawText(m) }
        }
        drawRect(Color.White.copy(alpha = .30f), size = Size(size.width, 4f)); drawRect(Color.Black.copy(alpha = .35f), Offset(0f, size.height - 6f), Size(size.width, 6f))
    }

    private fun DrawScope.slice(img: ImageBitmap, sx: Int, sw: Int, bl: Offset, br: Offset, tl: Offset) {
        if (br.x <= bl.x + .2f) return
        val h = img.height.toFloat(); val m = Matrix(); val over = 1f + 1.2f / (br.x - bl.x)
        m.values[Matrix.ScaleX] = (br.x - bl.x) * over / sw; m.values[Matrix.SkewY] = (br.y - bl.y) * over / sw
        m.values[Matrix.SkewX] = (bl.x - tl.x) / h; m.values[Matrix.ScaleY] = (bl.y - tl.y) / h; m.values[Matrix.TranslateX] = tl.x; m.values[Matrix.TranslateY] = tl.y
        withTransform({ transform(m) }) { drawImage(img, IntOffset(sx, 0), IntSize(sw, img.height), IntOffset.Zero, IntSize(sw, img.height), filterQuality = FilterQuality.Low) }
    }

    /** [joy] 0..1 makes people jump and cameras flash. */
    fun draw(d: DrawScope, cam: SportCamera, time: Float, joy: Float) = with(d) {
        val hz = cam.horizon
        drawRect(Brush.verticalGradient(0f to Color(0xFF050A22), .55f to Color(0xFF12204C), 1f to Color(0xFF3A4C86), startY = hz - cam.lens * .75f, endY = hz), size = Size(cam.w, hz.coerceIn(0f, cam.h) + 2f))
        for ((a, b, k) in stars) { val x = ((a * 8f - cam.yaw * 1.273f).mod(8f) - 4f) * cam.lens * .35f + cam.w / 2; val y = hz - cam.lens * (.38f + b * .7f); if (x in 0f..cam.w && y in 0f..hz) drawCircle(Color.White.copy(alpha = .25f + .5f * k), cam.h * .0011f * (1 + k), Offset(x, y)) }
        // Light masts stand behind the stands.
        for (l in lamps) { val foot = l.copy(y = 0f); val top = l.copy(y = lampHeight); if (cam.far(top) < 8f) continue
            val p = cam.at(top); if (p.x < -cam.w || p.x > cam.w * 2) continue
            val s = cam.scale(top); drawLine(Color(0xFF2B3558), cam.at(foot), p, s * .9f); drawLine(Color(0xFF4A588A), cam.at(foot) - Offset(s * .25f, 0f), p - Offset(s * .25f, 0f), s * .2f)
            val w = s * 6.4f; val h = s * 4.2f; drawRoundRect(Color(0xFF232B47), p - Offset(w / 2, h), Size(w, h), CornerRadius(s * .4f))
            for (r in 0 until 4) for (q in 0 until 6) { val o = p + Offset((q - 2.5f) * w / 6.4f, -h + (r + .5f) * h / 4); drawCircle(Color(0xFFBFD2FF), s * .46f, o); drawCircle(Color.White, s * .34f, o) }
            val g = s * 30f; drawImage(glow, dstOffset = IntOffset((p.x - g / 2).toInt(), (p.y - h / 2 - g / 2).toInt()), dstSize = IntSize(g.toInt(), g.toInt()), alpha = .85f, blendMode = BlendMode.Plus)
        }
        val beat = (time * (if (joy > .1f) 7f else 1.1f)).toInt(); val boardSlide = (time * 26f).toInt(); val rounds = (bays.size / 10).coerceAtLeast(1)
        bays.forEachIndexed { i, b ->
            val a0 = V3(b.ax, 0f, b.az); val b0 = V3(b.bx, 0f, b.bz); if (cam.far(a0) < 1f || cam.far(b0) < 1f) return@forEachIndexed
            val pa = cam.at(a0); val pb = cam.at(b0); if (pb.x < -4f || pa.x > cam.w + 4f || pb.x <= pa.x) return@forEachIndexed
            val oa = outs[i]; val ob = outs[(i + 1) % bays.size].let { o -> if (abs(bays[(i + 1) % bays.size].ax - b.bx) + abs(bays[(i + 1) % bays.size].az - b.bz) > .1f) V3(-b.nx, 0f, -b.nz) else o }
            fun q(p: V3, out: Float, y: Float): Offset { val o = if (p === a0) oa else ob; return cam.at(V3(p.x + o.x * out, y, p.z + o.z * out)) }
            fun band(out0: Float, y0: Float, out1: Float, y1: Float, col: Color) { val p = Path(); val a = q(a0, out0, y0); val c = q(b0, out0, y0); val e = q(b0, out1, y1); val f = q(a0, out1, y1); p.moveTo(a.x, a.y); p.lineTo(c.x + 1.2f, c.y); p.lineTo(e.x + 1.2f, e.y); p.lineTo(f.x, f.y); p.close(); drawPath(p, col) }
            val third = 240; val tile = i * 240 % 960; val tile2 = (i * 240 + 480) % 960
            val jump = joy > .1f && (beat + i * 7) % 3 != 0 || (beat * 5 + i * 11) % 17 == 0
            // Back wall and roof first, then the upper tier, then the lower one.
            band(19f, 20f, 19f, 26f, Color(0xFF10172F)); band(19f, 26f, 9f, 27.5f, Color(0xFF1D2745)); band(9f, 27.5f, 9f, 28.6f, Color(0xFF6E80BE)); band(9f, 27.2f, 9f, 27.5f, Color(0xFFDCE7FF))
            slice(people[if (jump) 1 else 0], tile2, third, q(a0, 10f, 12.4f), q(b0, 10f, 12.4f), q(a0, 19f, 22f))
            band(9.6f, 10.6f, 9.6f, 12.6f, Color(0xFF202B4F)); band(9.6f, 12.3f, 9.6f, 12.7f, Color(0xFF8FA5E6))
            slice(people[if (jump) 0 else if ((beat + i) % 9 == 0) 1 else 0].let { if (joy > .1f && (beat + i) % 2 == 0) people[1] else it }, tile, third, q(a0, 1.2f, 1.7f), q(b0, 1.2f, 1.7f), q(a0, 9.8f, 10.8f))
            band(.8f, 1.0f, .8f, 1.9f, Color(0xFF2A3560))
            val sx = (2400 * rounds * i / bays.size + boardSlide) % 2400; slice(boards, sx, (2400 * rounds * (i + 1) / bays.size - 2400 * rounds * i / bays.size).coerceAtMost(240), q(a0, 0f, 0f), q(b0, 0f, 0f), q(a0, 0f, 1.25f))
        }
        if (joy > .05f) repeat(if (joy > .5f) 3 else 1) { val b = bays[flash.nextInt(bays.size)]; val k = flash.nextFloat(); val t = flash.nextFloat(); val y = if (flash.nextBoolean()) 2f + 8f * t else 13f + 8f * t; val p = V3(b.ax + (b.bx - b.ax) * k - b.nx * 5f, y, b.az + (b.bz - b.az) * k - b.nz * 5f); if (cam.far(p) > 5f) { val o = cam.at(p); val r = cam.scale(p) * 3f; drawImage(glow, dstOffset = IntOffset((o.x - r).toInt(), (o.y - r).toInt()), dstSize = IntSize((2 * r).toInt().coerceAtLeast(1), (2 * r).toInt().coerceAtLeast(1)), blendMode = BlendMode.Plus) } }
    }
    private companion object {
        val Crowd = listOf(Color(0xFFE8E4DA), Color(0xFFF0B63C), Color(0xFF3F6FD1), Color(0xFFD44B4B), Color(0xFF3B9B68), Color(0xFF7A4FB0), Color(0xFF30384F), Color(0xFFE9814A))
        val Faces = listOf(Color(0xFFF0C39B), Color(0xFFC98B5E), Color(0xFF9A6440), Color(0xFF6F4530), Color(0xFFE0AB80))
    }
}

/** A round ground with stands [radius] metres from the middle (0, [middle]). */
internal fun ovalBays(radius: Float, middle: Float, count: Int = 96) = List(count) { i ->
    val a = i * 2 * PI.toFloat() / count; val b = (i + 1) * 2 * PI.toFloat() / count
    Bay(sin(a) * radius, middle + cos(a) * radius, sin(b) * radius, middle + cos(b) * radius)
}

/** Eases from 0 to 1 while [t] goes from [a] to [b]. */
internal fun glide(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

/** A big word that jumps into the picture: "Six!". [t] is seconds since it came. */
internal fun DrawScope.drawShout(ink: TextMeasurer, text: String, t: Float, at: Offset, size: Float, col: Color, long: Float = 1.5f) {
    if (t < 0f || t > long) return
    val k = if (t < .16f) .3f + t / .16f * .9f else 1.2f - .2f * glide(t, .16f, .30f); val a = 1f - glide(t, long - .3f, long)
    val style = TextStyle(fontSize = (size / density).sp / fontScale, fontWeight = FontWeight.Black)
    val m = ink.measure(text, style); val fit = min(1f, this.size.width * .9f / m.size.width)
    withTransform({ scale(k * fit, k * fit, at); rotate(-4f * (1f - glide(t, 0f, .25f)), at) }) {
        val o = at - Offset(m.size.width / 2f, m.size.height / 2f)
        drawReadable(m, o, alpha = a, brush = Brush.verticalGradient(listOf(Color.White, col), o.y + m.size.height * .25f, o.y + m.size.height * .8f), thick = 1.05f)
    }
}

// ==================== GAMES FOR TWO ====================

/** A game against the computer and a game for two, side by side in one save: switching never loses either. */
@kotlinx.serialization.Serializable
internal data class DuoSave<T>(val solo: T? = null, val duo: T? = null, val two: Boolean = false)

/** One side of a [DuoCard]. */
internal class Side(val name: String, val score: String, val on: Boolean, val colour: Color, val extra: (@Composable () -> Unit)? = null)

/** Both players with their scores; the one whose turn it is is lit up. */
@Composable
internal fun DuoCard(modifier: Modifier, title: String, left: Side, right: Side) = androidx.compose.material3.Surface(modifier, shape = RoundedCornerShape(24.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 8.dp) {
    Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (title.isNotEmpty()) androidx.compose.material3.Text(title, color = Look.InkSoft, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (s in listOf(left, right)) {
            val k by androidx.compose.animation.core.animateFloatAsState(if (s.on) 1f else 0f)
            Box(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).drawBehindSide(s.colour, { k }, Look.CreamDeep).padding(horizontal = 12.dp, vertical = 6.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f).padding(end = 4.dp)) {
                            com.topgames.ui.ToolLabel(s.name, Look.Ink, 14)
                        }
                        androidx.compose.material3.Text(s.score, fontSize = 20.sp, lineHeight = 22.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                    }
                    s.extra?.invoke()
                }
            }
        } }
    }
}

private fun Modifier.drawBehindSide(col: Color, k: () -> Float, rest: Color) = this.drawBehind {
    val v = k(); drawRect(lerp(rest, col, .26f * v)); drawRoundRect(col.copy(alpha = v), Offset(1.5.dp.toPx(), 1.5.dp.toPx()), Size(size.width - 3.dp.toPx(), size.height - 3.dp.toPx()), CornerRadius(15.dp.toPx()), style = Stroke(3.dp.toPx())); drawRoundRect(col, Offset(0f, size.height * .25f), Size(4.dp.toPx(), size.height * .5f), CornerRadius(2.dp.toPx()), alpha = 1f - v)
}

/** "Computer" or "Two players" next to the switch for playing on and on. */
@Composable
internal fun DuoTools(modifier: Modifier, wide: Boolean, two: Boolean, onTwo: (Boolean) -> Unit, more: (@Composable (Modifier) -> Unit)?) {
    val pills: @Composable () -> Unit = { com.topgames.ui.B5ModePills(listOf("Computer", "Two players"), if (two) 1 else 0) { onTwo(it == 1) } }
    if (wide) Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) { pills(); if (more != null) more(Modifier.fillMaxWidth()) }
    else Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.weight(1f)) { pills() }; if (more != null) more(Modifier.width(92.dp)) }
}

/** A short note over the board: what happened, what to do. */
@Composable
internal fun BoxScope.NotePill(text: String, align: Alignment = Alignment.BottomCenter, pad: Dp = 14.dp) {
    // Plain drawing, no Surface: a Surface would swallow touches, and people tap right on the words.
    val round = androidx.compose.foundation.shape.CircleShape
    if (text.isNotEmpty()) Box(Modifier.align(align).padding(pad).shadow(8.dp, round, clip = false).background(Look.Cream, round)) {
        androidx.compose.material3.Text(text, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), color = Look.Ink, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}
