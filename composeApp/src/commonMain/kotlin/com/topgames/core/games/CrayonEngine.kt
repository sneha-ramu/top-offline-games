package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** One crayon line inside one part of the picture. Points are packed (x and y from 0..100 on a 4096 grid). */
@Serializable
data class CrayonMark(val region: Int, val colour: Int, val pts: List<Int>)

/** A sticker on the page: which one, where (0..1000 across and down) and how it is turned. */
@Serializable
data class CrayonStick(val kind: Int, val x: Int, val y: Int, val turn: Int = 0)

/** A coloured picture: the page, the paint in each part (-1 for none), crayon lines and stickers. */
@Serializable
data class CrayonPicture(val page: Int, val fills: List<Int>, val marks: List<CrayonMark> = emptyList(), val stickers: List<CrayonStick> = emptyList(), val id: Int = 0)

@Serializable
data class CrayonState(
    val level: Int,
    val endless: Boolean = false,
    val pace: Int = 1,
    val pic: CrayonPicture,
    /** 0 paint pot, 1 crayon, 2 stickers. */
    val tool: Int = 0,
    val colour: Int = 0,
    val sticker: Int = 0,
    /** What each step did, newest last: 0 a crayon line, 1 a sticker, 2 + part * 64 + old paint + 1 a fill. */
    val undo: List<Int> = emptyList(),
    val done: Int = 0,
    val hints: Int = 0,
    val seed: Int = 1
) {
    val isUsable get() = pic.page in CrayonBook.Pages.indices && pic.fills.size == CrayonBook.Pages[pic.page].regions.size && colour in CrayonBook.Colours.indices && tool in 0..2 && sticker in 0 until CrayonBook.STICKERS
}

/** A part of a page: a closed outline on the 100 × 100 sheet, optionally only where it lies inside another part. */
class CrayonRegion(val name: String, val pts: FloatArray, val within: Int = -1) {
    val area: Float = run { var a = 0f; val n = pts.size / 2; for (i in 0 until n) { val j = (i + 1) % n; a += pts[2 * i] * pts[2 * j + 1] - pts[2 * j] * pts[2 * i + 1] }; abs(a) / 2f }
    fun contains(x: Float, y: Float): Boolean {
        var inside = false; val n = pts.size / 2; var j = n - 1
        for (i in 0 until n) { val xi = pts[2 * i]; val yi = pts[2 * i + 1]; val xj = pts[2 * j]; val yj = pts[2 * j + 1]
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) inside = !inside; j = i }
        return inside
    }
}

/** A page of the book. [inks] are dark details (eyes); [whites] little light ones; [lines] are drawn lines (closed when [closed]). */
class CrayonPage(val name: String, val kind: Int, val regions: List<CrayonRegion>, val inks: List<FloatArray>, val whites: List<FloatArray>, val lines: List<Pair<FloatArray, Boolean>>, val look: List<Int>)

private class CrayonSheet {
    val regions = ArrayList<CrayonRegion>(); val inks = ArrayList<FloatArray>(); val whites = ArrayList<FloatArray>(); val lines = ArrayList<Pair<FloatArray, Boolean>>(); val look = ArrayList<Int>()
    fun part(name: String, pts: FloatArray, colour: Int, within: Int = -1): Int { regions += CrayonRegion(name, pts, within); look += colour; return regions.size - 1 }
    fun ink(pts: FloatArray) { inks += pts }
    fun white(pts: FloatArray) { whites += pts }
    fun line(pts: FloatArray, closed: Boolean = false) { lines += pts to closed }
}

object CrayonBook {
    /** Fourteen crayons, two rows of seven. */
    val Colours = listOf(0xFFFF4D5E, 0xFFFF9A3C, 0xFFFFD93D, 0xFF9BE15D, 0xFF2FB45A, 0xFF22C3B5, 0xFF5CC8FF, 0xFF3A7BEA, 0xFF8E5CE6, 0xFFFF7EC4, 0xFFA0663A, 0xFFFFC9A0, 0xFF9AA3AD, 0xFFFFFFFF)
    val ColourNames = listOf("red", "orange", "yellow", "lime", "green", "sea green", "sky blue", "blue", "purple", "pink", "brown", "peach", "grey", "white")
    const val STICKERS = 12
    val StickerNames = listOf("star", "heart", "flower", "sun", "rainbow", "balloon", "ladybird", "crown", "moon", "music", "cloud", "bow")
    /** How wide the crayon is, in parts of the 100-wide page. */
    const val CRAYON = 5f
    const val MAX_MARKS = 500
    const val MAX_POINTS = 400
    const val MAX_STICKERS = 40

    // ---------- Shapes on the page ----------
    fun oval(cx: Float, cy: Float, rx: Float, ry: Float, n: Int = 56) = FloatArray(n * 2) { i -> val a = (i / 2) * 2 * PI.toFloat() / n; if (i % 2 == 0) cx + cos(a) * rx else cy + sin(a) * ry }
    fun box(x: Float, y: Float, w: Float, h: Float, r: Float = 0f): FloatArray {
        if (r <= 0f) return floatArrayOf(x, y, x + w, y, x + w, y + h, x, y + h)
        val out = ArrayList<Float>(); val rr = min(r, min(w, h) / 2)
        for ((cx, cy, a0) in listOf(Triple(x + w - rr, y + rr, -90f), Triple(x + w - rr, y + h - rr, 0f), Triple(x + rr, y + h - rr, 90f), Triple(x + rr, y + rr, 180f)))
            for (k in 0..8) { val a = (a0 + k * 90f / 8) * PI.toFloat() / 180f; out += cx + cos(a) * rr; out += cy + sin(a) * rr }
        return out.toFloatArray()
    }
    /** A polygon with its corners rounded by [k] of each side. */
    fun rp(k: Float, vararg xy: Float): FloatArray {
        val n = xy.size / 2; val out = ArrayList<Float>()
        for (i in 0 until n) {
            val px = xy[2 * i]; val py = xy[2 * i + 1]; val ax = xy[2 * ((i - 1 + n) % n)]; val ay = xy[2 * ((i - 1 + n) % n) + 1]; val bx = xy[2 * ((i + 1) % n)]; val by = xy[2 * ((i + 1) % n) + 1]
            val sx = px + (ax - px) * k; val sy = py + (ay - py) * k; val ex = px + (bx - px) * k; val ey = py + (by - py) * k
            for (j in 0..6) { val t = j / 6f; val u = 1 - t; out += u * u * sx + 2 * u * t * px + t * t * ex; out += u * u * sy + 2 * u * t * py + t * t * ey }
        }
        return out.toFloatArray()
    }
    /** A smooth closed shape through the points. */
    fun blob(vararg xy: Float): FloatArray = spline(xy, true)
    /** A smooth open line through the points. */
    fun curve(vararg xy: Float): FloatArray = spline(xy, false)
    private fun spline(xy: FloatArray, closed: Boolean): FloatArray {
        val n = xy.size / 2; val out = ArrayList<Float>(); val steps = 10
        fun p(i: Int): Pair<Float, Float> { val k = if (closed) (i + n) % n else i.coerceIn(0, n - 1); return xy[2 * k] to xy[2 * k + 1] }
        val segs = if (closed) n else n - 1
        for (i in 0 until segs) { val (x0, y0) = p(i - 1); val (x1, y1) = p(i); val (x2, y2) = p(i + 1); val (x3, y3) = p(i + 2)
            for (s in 0 until steps) { val t = s / steps.toFloat(); val t2 = t * t; val t3 = t2 * t
                out += .5f * ((2 * x1) + (-x0 + x2) * t + (2 * x0 - 5 * x1 + 4 * x2 - x3) * t2 + (-x0 + 3 * x1 - 3 * x2 + x3) * t3)
                out += .5f * ((2 * y1) + (-y0 + y2) * t + (2 * y0 - 5 * y1 + 4 * y2 - y3) * t2 + (-y0 + 3 * y1 - 3 * y2 + y3) * t3) } }
        if (!closed) { val (x, y) = p(n - 1); out += x; out += y }
        return out.toFloatArray()
    }
    fun star(cx: Float, cy: Float, r: Float, turn: Float = 0f) = rp(.18f, *FloatArray(20) { i -> val a = ((i / 2) * 36f - 90f + turn) * PI.toFloat() / 180f; val d = if ((i / 2) % 2 == 0) r else r * .5f; if (i % 2 == 0) cx + cos(a) * d else cy + sin(a) * d })
    private fun wedge(cx: Float, cy: Float, r: Float, a0: Float, a1: Float): FloatArray { val out = arrayListOf(cx, cy); for (k in 0..12) { val a = (a0 + (a1 - a0) * k / 12f) * PI.toFloat() / 180f; out += cx + cos(a) * r; out += cy + sin(a) * r }; return out.toFloatArray() }

    private fun page(name: String, kind: Int, build: CrayonSheet.() -> Unit): CrayonPage = CrayonSheet().apply(build).let { CrayonPage(name, kind, it.regions, it.inks, it.whites, it.lines, it.look) }

    // Colour numbers for the pictures' own suggested look (used for covers, the guide and hints): see [Colours].
    private const val RED = 0; private const val ORANGE = 1; private const val YELLOW = 2; private const val LIME = 3; private const val GREEN = 4; private const val TEAL = 5
    private const val SKY = 6; private const val BLUE = 7; private const val PURPLE = 8; private const val PINK = 9; private const val BROWN = 10; private const val PEACH = 11; private const val GREY = 12; private const val WHITE = 13

    /** Every page, in the order they come: few big parts first, more and smaller parts later. kind: 0 vehicle, 1 animal, 2 place. */
    val Pages: List<CrayonPage> = listOf(
        page("snail", 1) {
            part("the sky", box(0f, 0f, 100f, 74f), SKY)
            part("the grass", blob(-4f, 76f, 25f, 70f, 55f, 74f, 80f, 69f, 104f, 73f, 104f, 104f, -4f, 104f), LIME)
            part("the flower", blob(18f, 14f, 24f, 20f, 31f, 22f, 26f, 28f, 30f, 36f, 21f, 33f, 15f, 39f, 13f, 30f, 5f, 26f, 12f, 21f), PINK)
            part("the snail", blob(10f, 78f, 26f, 71f, 60f, 71f, 72f, 63f, 76f, 47f, 84f, 42f, 92f, 47f, 92f, 62f, 86f, 76f, 70f, 80f, 20f, 81f), PEACH)
            part("the shell", oval(48f, 52f, 21f, 20f), ORANGE)
            part("the middle", oval(19f, 27f, 4.2f, 4.2f), YELLOW)
            line(curve(48f, 52f, 54f, 50f, 54f, 58f, 44f, 60f, 38f, 50f, 46f, 40f, 60f, 42f, 64f, 56f))
            line(curve(19f, 32f, 20f, 50f, 17f, 74f)); line(curve(19f, 56f, 27f, 50f, 30f, 46f))
            line(curve(80f, 44f, 76f, 34f, 73f, 28f)); line(curve(87f, 43f, 90f, 33f, 93f, 27f))
            ink(oval(73f, 27f, 2.4f, 2.4f)); ink(oval(93f, 27f, 2.4f, 2.4f)); ink(oval(85f, 52f, 2.6f, 3f)); white(oval(84.2f, 51f, .9f, .9f))
            line(curve(82f, 60f, 86f, 62f, 90f, 59f))
        },
        page("balloons", 2) {
            part("the sky", box(0f, 0f, 100f, 80f), SKY)
            part("the grass", blob(-4f, 82f, 30f, 76f, 62f, 80f, 104f, 74f, 104f, 104f, -4f, 104f), GREEN)
            part("the sun", oval(14f, 14f, 9f, 9f), YELLOW)
            part("the cloud", blob(66f, 16f, 72f, 9f, 80f, 10f, 85f, 6f, 93f, 10f, 94f, 18f, 86f, 21f, 72f, 21f), WHITE)
            part("a balloon", oval(32f, 38f, 14f, 17f), RED)
            part("a balloon", oval(57f, 30f, 13f, 16f), BLUE)
            part("a balloon", oval(76f, 46f, 12f, 15f), PURPLE)
            for ((x, y) in listOf(32f to 55f, 57f to 46f, 76f to 61f)) { line(floatArrayOf(x - 2f, y + 2.6f, x, y, x + 2f, y + 2.6f), true); line(curve(x, y + 2.6f, x + 2f, y + 10f, (x + 54f) / 2 - 2f, y + 18f, 54f, 90f)) }
            line(curve(24f, 30f, 27f, 26f)); line(curve(50f, 22f, 53f, 18f)); line(curve(70f, 38f, 72f, 35f))
        },
        page("fish", 1) {
            part("the water", box(0f, 0f, 100f, 82f), SKY)
            part("the sand", blob(-4f, 82f, 25f, 77f, 50f, 81f, 75f, 76f, 104f, 80f, 104f, 104f, -4f, 104f), YELLOW)
            part("the seaweed", blob(84f, 82f, 80f, 70f, 86f, 60f, 82f, 48f, 88f, 50f, 92f, 62f, 88f, 72f, 92f, 82f), GREEN)
            part("the tail", rp(.3f, 26f, 50f, 6f, 34f, 6f, 66f), ORANGE)
            part("a fin", rp(.3f, 36f, 38f, 50f, 22f, 60f, 38f), ORANGE)
            part("a fin", rp(.3f, 42f, 62f, 48f, 74f, 57f, 63f), ORANGE)
            val body = part("the fish", oval(48f, 50f, 26f, 17f), YELLOW)
            part("a stripe", box(36f, 20f, 7f, 60f), BLUE, within = body)
            ink(oval(62f, 46f, 2.8f, 3.2f)); white(oval(61.2f, 45f, 1f, 1f))
            line(curve(67f, 56f, 70f, 57f, 73f, 55f))
            for ((x, y, r) in listOf(Triple(78f, 30f, 3f), Triple(83f, 20f, 2.2f), Triple(80f, 11f, 1.6f), Triple(20f, 20f, 2.4f))) line(oval(x, y, r, r, 24), true)
        },
        page("house", 2) {
            part("the sky", box(0f, 0f, 100f, 76f), SKY)
            part("the grass", blob(-4f, 78f, 30f, 73f, 70f, 77f, 104f, 72f, 104f, 104f, -4f, 104f), GREEN)
            part("the sun", oval(15f, 15f, 9f, 9f), YELLOW)
            part("the chimney", box(62f, 22f, 9f, 20f), BROWN)
            part("the walls", box(24f, 46f, 52f, 34f), PEACH)
            part("the roof", rp(.12f, 18f, 50f, 50f, 20f, 82f, 50f), RED)
            part("the door", rp(.35f, 43f, 80f, 43f, 61f, 50f, 58f, 57f, 61f, 57f, 80f), BROWN)
            part("a window", box(29f, 55f, 11f, 11f, 1.5f), SKY)
            part("a window", box(60f, 55f, 11f, 11f, 1.5f), SKY)
            part("the path", rp(.15f, 44f, 80f, 56f, 80f, 66f, 104f, 34f, 104f), GREY)
            line(floatArrayOf(34.5f, 55f, 34.5f, 66f)); line(floatArrayOf(29f, 60.5f, 40f, 60.5f)); line(floatArrayOf(65.5f, 55f, 65.5f, 66f)); line(floatArrayOf(60f, 60.5f, 71f, 60.5f))
            ink(oval(54.5f, 70f, 1.2f, 1.2f))
        },
        page("cat", 1) {
            part("the wall", box(0f, 0f, 100f, 76f), PEACH)
            part("the floor", box(0f, 76f, 100f, 24f), BROWN)
            part("the window", box(70f, 8f, 22f, 24f, 2f), SKY)
            part("the tail", blob(64f, 80f, 80f, 74f, 88f, 58f, 84f, 44f, 80f, 46f, 82f, 60f, 74f, 70f, 62f, 74f), ORANGE)
            part("the body", oval(52f, 70f, 20f, 16f), ORANGE)
            part("an ear", rp(.2f, 35f, 38f, 37f, 20f, 49f, 30f), ORANGE)
            part("an ear", rp(.2f, 52f, 30f, 63f, 20f, 65f, 38f), ORANGE)
            part("the head", oval(50f, 43f, 17f, 15f), ORANGE)
            part("the ball of wool", oval(20f, 84f, 10f, 10f), PINK)
            ink(oval(44f, 41f, 2.2f, 3f)); ink(oval(56f, 41f, 2.2f, 3f)); white(oval(43.3f, 40f, .8f, .8f)); white(oval(55.3f, 40f, .8f, .8f))
            ink(rp(.3f, 48.5f, 47f, 51.5f, 47f, 50f, 49f))
            line(curve(46f, 51f, 48f, 52.5f, 50f, 50f)); line(curve(50f, 50f, 52f, 52.5f, 54f, 51f))
            for (d in listOf(-1.5f, 1.5f)) { line(floatArrayOf(38f, 48f + d, 30f, 47f + d * 2)); line(floatArrayOf(62f, 48f + d, 70f, 47f + d * 2)) }
            line(curve(44f, 86f, 44f, 80f)); line(curve(60f, 86f, 60f, 80f))
            line(floatArrayOf(81f, 8f, 81f, 32f)); line(floatArrayOf(70f, 20f, 92f, 20f))
            line(curve(12f, 80f, 20f, 76f, 28f, 82f)); line(curve(12f, 88f, 22f, 84f, 29f, 88f)); line(curve(29f, 88f, 40f, 92f, 46f, 88f))
        },
        page("plane", 0) {
            part("the sky", box(0f, 0f, 100f, 100f), SKY)
            part("the sun", oval(14f, 14f, 9f, 9f), YELLOW)
            part("a cloud", blob(56f, 22f, 62f, 14f, 72f, 15f, 78f, 10f, 88f, 15f, 88f, 24f, 78f, 27f, 62f, 27f), WHITE)
            part("a cloud", blob(10f, 82f, 16f, 75f, 26f, 76f, 32f, 71f, 42f, 76f, 42f, 85f, 30f, 88f, 14f, 88f), WHITE)
            part("the tail", rp(.2f, 16f, 50f, 10f, 28f, 22f, 28f, 32f, 50f), RED)
            part("the plane", blob(14f, 47f, 50f, 44f, 76f, 45f, 88f, 50f, 88f, 56f, 76f, 60f, 50f, 60f, 14f, 57f, 10f, 52f), WHITE)
            part("the windows", box(48f, 47f, 26f, 5f, 2.5f), SKY)
            part("the wing", rp(.15f, 40f, 54f, 62f, 54f, 52f, 76f, 40f, 76f), RED)
            part("the propeller", oval(92f, 53f, 2.6f, 11f), YELLOW)
            line(floatArrayOf(54.5f, 47f, 54.5f, 52f)); line(floatArrayOf(61f, 47f, 61f, 52f)); line(floatArrayOf(67.5f, 47f, 67.5f, 52f))
            ink(oval(89f, 53f, 1.6f, 1.6f))
        },
        page("boat", 0) {
            part("the sky", box(0f, 0f, 100f, 66f), SKY)
            part("the sea", blob(-4f, 66f, 12f, 62f, 28f, 66f, 44f, 62f, 60f, 66f, 76f, 62f, 92f, 66f, 104f, 63f, 104f, 104f, -4f, 104f), BLUE)
            part("the sun", oval(84f, 15f, 9f, 9f), YELLOW)
            part("the cloud", blob(14f, 18f, 20f, 11f, 30f, 12f, 36f, 8f, 44f, 12f, 44f, 20f, 36f, 23f, 18f, 23f), WHITE)
            part("the mast", box(48.5f, 12f, 3f, 50f), BROWN)
            part("the flag", rp(.2f, 51f, 8f, 62f, 11f, 51f, 15f), RED)
            part("the big sail", rp(.1f, 53f, 18f, 53f, 58f, 82f, 58f), WHITE)
            part("the small sail", rp(.1f, 47f, 24f, 47f, 58f, 27f, 58f), YELLOW)
            val hull = part("the boat", rp(.12f, 16f, 60f, 86f, 60f, 74f, 78f, 28f, 78f), RED)
            part("a stripe", box(0f, 64f, 100f, 4.5f), WHITE, within = hull)
            line(oval(40f, 72f, 2.4f, 2.4f, 24), true); line(oval(50f, 72f, 2.4f, 2.4f, 24), true); line(oval(60f, 72f, 2.4f, 2.4f, 24), true)
            line(curve(10f, 88f, 18f, 85f, 26f, 88f)); line(curve(60f, 92f, 68f, 89f, 76f, 92f)); line(curve(64f, 36f, 68f, 33f, 72f, 36f)); line(curve(72f, 36f, 76f, 33f, 80f, 36f))
        },
        page("butterfly", 1) {
            part("the sky", box(0f, 0f, 100f, 100f), SKY)
            part("the hill", blob(-4f, 86f, 30f, 82f, 70f, 85f, 104f, 81f, 104f, 104f, -4f, 104f), GREEN)
            part("a wing", blob(48f, 44f, 36f, 26f, 20f, 18f, 10f, 26f, 12f, 42f, 26f, 52f), PINK)
            part("a wing", blob(52f, 44f, 64f, 26f, 80f, 18f, 90f, 26f, 88f, 42f, 74f, 52f), PINK)
            part("a wing", blob(48f, 54f, 34f, 56f, 22f, 66f, 26f, 78f, 38f, 78f, 46f, 66f), PURPLE)
            part("a wing", blob(52f, 54f, 66f, 56f, 78f, 66f, 74f, 78f, 62f, 78f, 54f, 66f), PURPLE)
            part("a spot", oval(26f, 34f, 6f, 6f), YELLOW)
            part("a spot", oval(74f, 34f, 6f, 6f), YELLOW)
            part("a spot", oval(35f, 67f, 4f, 4f), ORANGE)
            part("a spot", oval(65f, 67f, 4f, 4f), ORANGE)
            part("the body", oval(50f, 54f, 4f, 20f), BROWN)
            part("the head", oval(50f, 31f, 5.5f, 5.5f), BROWN)
            line(curve(48f, 27f, 44f, 18f, 40f, 14f)); line(curve(52f, 27f, 56f, 18f, 60f, 14f)); ink(oval(40f, 14f, 1.8f, 1.8f)); ink(oval(60f, 14f, 1.8f, 1.8f))
            ink(oval(48.2f, 30f, .9f, 1.1f)); ink(oval(51.8f, 30f, .9f, 1.1f)); line(curve(48.5f, 33f, 50f, 34f, 51.5f, 33f))
        },
        page("elephant", 1) {
            part("the sky", box(0f, 0f, 100f, 76f), SKY)
            part("the grass", blob(-4f, 78f, 30f, 73f, 70f, 77f, 104f, 72f, 104f, 104f, -4f, 104f), LIME)
            part("the sun", oval(84f, 14f, 9f, 9f), YELLOW)
            part("the body", rp(.18f, 34f, 46f, 44f, 36f, 70f, 36f, 84f, 46f, 86f, 60f, 84f, 86f, 74f, 86f, 72f, 72f, 62f, 72f, 61f, 86f, 51f, 86f, 50f, 72f, 44f, 70f, 43f, 86f, 33f, 86f, 32f, 64f), GREY)
            part("the trunk", blob(20f, 52f, 14f, 64f, 10f, 76f, 12f, 84f, 18f, 82f, 18f, 72f, 22f, 62f, 28f, 54f), GREY)
            part("the head", oval(28f, 46f, 14f, 14f), GREY)
            part("the ear", blob(30f, 36f, 40f, 32f, 47f, 40f, 46f, 54f, 38f, 60f, 32f, 54f), PINK)
            part("the ball", oval(12f, 92f, 7f, 7f), RED)
            ink(oval(22f, 42f, 1.8f, 2.4f)); white(oval(21.4f, 41.2f, .7f, .7f))
            line(curve(84f, 52f, 92f, 58f, 92f, 66f)); line(curve(26f, 54f, 24f, 55f, 22f, 53f))
            for (x in listOf(38f, 56f, 79f)) line(curve(x - 3f, 84f, x, 83f, x + 3f, 84f))
        },
        page("car", 0) {
            part("the sky", box(0f, 0f, 100f, 72f), SKY)
            part("the road", box(0f, 72f, 100f, 28f), GREY)
            part("the sun", oval(86f, 15f, 9f, 9f), YELLOW)
            part("the roof", rp(.25f, 25f, 48f, 34f, 26f, 64f, 26f, 76f, 48f), RED)
            part("the car", box(10f, 44f, 80f, 20f, 7f), RED)
            part("a window", rp(.2f, 32f, 44f, 37.5f, 30f, 48f, 30f, 48f, 44f), SKY)
            part("a window", rp(.2f, 52f, 44f, 52f, 30f, 62f, 30f, 70f, 44f), SKY)
            part("a wheel", oval(30f, 66f, 9.5f, 9.5f), GREY)
            part("a wheel", oval(70f, 66f, 9.5f, 9.5f), GREY)
            part("a hub", oval(30f, 66f, 4f, 4f), WHITE)
            part("a hub", oval(70f, 66f, 4f, 4f), WHITE)
            part("the light", oval(86f, 50f, 2.6f, 3.4f), YELLOW)
            line(floatArrayOf(50f, 46f, 50f, 60f)); line(floatArrayOf(53f, 50f, 57f, 50f)); line(curve(8f, 86f, 30f, 86f)); line(curve(44f, 86f, 64f, 86f)); line(curve(78f, 86f, 98f, 86f))
        },
        page("beach", 2) {
            part("the sky", box(0f, 0f, 100f, 58f), SKY)
            part("the sea", blob(-4f, 56f, 15f, 53f, 35f, 57f, 55f, 53f, 75f, 57f, 104f, 54f, 104f, 74f, -4f, 74f), BLUE)
            part("the sand", blob(-4f, 72f, 30f, 68f, 66f, 72f, 104f, 68f, 104f, 104f, -4f, 104f), YELLOW)
            part("the sun", oval(82f, 16f, 10f, 10f), YELLOW)
            part("the pole", box(34.8f, 40f, 2.4f, 46f), BROWN)
            part("the umbrella", wedge(36f, 40f, 26f, 180f, 240f), RED)
            part("the umbrella", wedge(36f, 40f, 26f, 240f, 300f), WHITE)
            part("the umbrella", wedge(36f, 40f, 26f, 300f, 360f), RED)
            val ball = part("the ball", oval(68f, 84f, 8f, 8f), BLUE)
            part("a stripe", box(56f, 81f, 24f, 6f), YELLOW, within = ball)
            part("the bucket", rp(.12f, 82f, 72f, 94f, 72f, 92f, 90f, 84f, 90f), GREEN)
            line(curve(82f, 72f, 88f, 64f, 94f, 72f)); line(curve(10f, 64f, 16f, 62f, 22f, 64f)); line(curve(60f, 62f, 66f, 60f, 72f, 62f))
        },
        page("train", 0) {
            part("the sky", box(0f, 0f, 100f, 78f), SKY)
            part("the grass", box(0f, 78f, 100f, 22f), GREEN)
            part("the track", box(0f, 81f, 100f, 4.5f), BROWN)
            part("the sun", oval(87f, 14f, 8f, 8f), YELLOW)
            part("a puff of smoke", oval(24f, 13f, 7f, 6f), WHITE)
            part("a puff of smoke", oval(36f, 6f, 5f, 4.5f), WHITE)
            part("the chimney", rp(.15f, 22f, 40f, 22f, 26f, 18f, 20f, 34f, 20f, 30f, 26f, 30f, 40f), GREY)
            part("the engine", box(8f, 38f, 46f, 24f, 6f), BLUE)
            part("the roof", box(48f, 22f, 40f, 6f, 2f), RED)
            part("the cabin", box(52f, 27f, 32f, 35f, 3f), RED)
            part("the window", box(58f, 32f, 20f, 12f, 2f), SKY)
            part("the base", box(6f, 60f, 82f, 8f, 2f), GREY)
            part("the bumper", rp(.15f, 7f, 60f, 7f, 70f, 1f, 70f), YELLOW)
            part("a wheel", oval(22f, 72f, 8f, 8f), YELLOW)
            part("a wheel", oval(42f, 72f, 8f, 8f), YELLOW)
            part("a wheel", oval(68f, 70f, 10f, 10f), YELLOW)
            for ((x, r) in listOf(22f to 2.6f, 42f to 2.6f, 68f to 3.2f)) ink(oval(x, if (x > 60f) 70f else 72f, r, r))
            line(floatArrayOf(22f, 72f, 68f, 70f)); line(curve(14f, 50f, 46f, 50f))
        },
        page("rocket", 0) {
            part("the night sky", box(0f, 0f, 100f, 100f), PURPLE)
            part("the ring", oval(20f, 78f, 27f, 6f), ORANGE)
            part("the planet", oval(20f, 78f, 15f, 15f), PINK)
            part("the moon", oval(84f, 16f, 9f, 9f), YELLOW)
            part("a star", star(16f, 18f, 6f), YELLOW)
            part("a star", star(60f, 8f, 4.5f), YELLOW)
            part("a star", star(88f, 62f, 5.5f, 10f), YELLOW)
            part("the flame", blob(50f, 74f, 57f, 84f, 50f, 98f, 43f, 84f), ORANGE)
            part("the little flame", blob(50f, 76f, 53.5f, 83f, 50f, 91f, 46.5f, 83f), YELLOW)
            part("a fin", rp(.18f, 41f, 58f, 30f, 76f, 41f, 72f), RED)
            part("a fin", rp(.18f, 59f, 58f, 70f, 76f, 59f, 72f), RED)
            val body = part("the rocket", blob(50f, 12f, 58f, 24f, 61f, 46f, 60f, 74f, 40f, 74f, 39f, 46f, 42f, 24f), WHITE)
            part("the tip", box(30f, 0f, 40f, 25f), RED, within = body)
            part("a stripe", box(30f, 60f, 40f, 6f), BLUE, within = body)
            part("the window", oval(50f, 40f, 6.5f, 6.5f), SKY)
            line(oval(50f, 40f, 8.5f, 8.5f, 40), true); white(oval(48f, 38f, 1.8f, 1.8f))
            for ((x, y) in listOf(30f to 40f, 76f to 34f, 90f to 86f, 8f to 50f, 70f to 92f)) ink(oval(x, y, .9f, .9f))
        },
        page("castle", 2) {
            part("the sky", box(0f, 0f, 100f, 82f), SKY)
            part("the hill", blob(-4f, 84f, 30f, 79f, 70f, 82f, 104f, 78f, 104f, 104f, -4f, 104f), GREEN)
            part("the sun", oval(88f, 12f, 7f, 7f), YELLOW)
            part("the middle tower", box(40f, 22f, 20f, 40f), GREY)
            part("a tower", box(10f, 32f, 18f, 52f), GREY)
            part("a tower", box(72f, 32f, 18f, 52f), GREY)
            part("the wall", floatArrayOf(22f, 84f, 22f, 48f, 28f, 48f, 28f, 44f, 34f, 44f, 34f, 48f, 40f, 48f, 40f, 44f, 46f, 44f, 46f, 48f, 54f, 48f, 54f, 44f, 60f, 44f, 60f, 48f, 66f, 48f, 66f, 44f, 72f, 44f, 72f, 48f, 78f, 48f, 78f, 84f), PEACH)
            part("a roof", rp(.1f, 7f, 33f, 19f, 12f, 31f, 33f), BLUE)
            part("a roof", rp(.1f, 69f, 33f, 81f, 12f, 93f, 33f), BLUE)
            part("the top roof", rp(.1f, 37f, 23f, 50f, 2f, 63f, 23f), RED)
            part("the door", rp(.35f, 42f, 84f, 42f, 66f, 50f, 60f, 58f, 66f, 58f, 84f), BROWN)
            part("a window", rp(.3f, 16f, 54f, 16f, 46f, 19f, 43f, 22f, 46f, 22f, 54f), YELLOW)
            part("a window", rp(.3f, 78f, 54f, 78f, 46f, 81f, 43f, 84f, 46f, 84f, 54f), YELLOW)
            part("a window", rp(.3f, 47f, 38f, 47f, 30f, 50f, 27f, 53f, 30f, 53f, 38f), YELLOW)
            line(floatArrayOf(50f, 66f, 50f, 84f)); ink(oval(47f, 76f, .9f, .9f)); ink(oval(53f, 76f, .9f, .9f))
        }
    )

    // ---------- Rules ----------
    /** The order pages come in: fewest parts first. */
    val Order: List<Int> = Pages.indices.sortedBy { Pages[it].regions.size }
    fun pageFor(level: Int) = Order[(level - 1).mod(Order.size)]
    /** Pages for each size of Endless: small and simple, middling, big and detailed. */
    fun pagesFor(pace: Int): List<Int> { val n = Order.size; return when (pace) { 0 -> Order.take(n / 2 + 1); 1 -> Order.drop(n / 4).take(n / 2 + 1); else -> Order.drop(n / 2) } }

    fun blank(page: Int, id: Int = 0) = CrayonPicture(page, List(Pages[page].regions.size) { -1 }, id = id)

    fun new(level: Int, endless: Boolean = false, seed: Int = 1, pace: Int = 1): CrayonState {
        val page = if (endless) pagesFor(pace).let { it[Random(seed).nextInt(it.size)] } else pageFor(level)
        return CrayonState(level, endless, pace, blank(page, seed), colour = (seed + level) % 10, seed = seed)
    }

    /** The topmost part at a point of the page, or null outside the page. */
    fun regionAt(page: Int, x: Float, y: Float): Int? {
        if (x < 0f || y < 0f || x > 100f || y > 100f) return null
        val rs = Pages[page].regions
        for (i in rs.indices.reversed()) { val r = rs[i]; if (r.contains(x, y) && (r.within < 0 || rs[r.within].contains(x, y))) return i }
        return null
    }

    fun pack(x: Float, y: Float): Int = ((x.coerceIn(0f, 100f) / 100f * 4095).toInt() shl 12) or (y.coerceIn(0f, 100f) / 100f * 4095).toInt()
    fun ux(p: Int) = (p ushr 12) / 4095f * 100f
    fun uy(p: Int) = (p and 4095) / 4095f * 100f

    fun fill(s: CrayonState, region: Int, colour: Int = s.colour): CrayonState {
        val f = s.pic.fills; if (region !in f.indices || f[region] == colour) return s
        return s.copy(pic = s.pic.copy(fills = f.toMutableList().also { it[region] = colour }), undo = (s.undo + (2 + region * 64 + f[region] + 1)).takeLast(60))
    }

    fun mark(s: CrayonState, region: Int, pts: List<Int>, colour: Int = s.colour): CrayonState {
        if (region !in s.pic.fills.indices || pts.isEmpty()) return s
        val m = CrayonMark(region, colour, pts.take(MAX_POINTS))
        return s.copy(pic = s.pic.copy(marks = (s.pic.marks + m).takeLast(MAX_MARKS)), undo = (s.undo + 0).takeLast(60))
    }

    fun stick(s: CrayonState, x: Float, y: Float, kind: Int = s.sticker, turn: Int = 0): CrayonState {
        if (x !in 0f..100f || y !in 0f..100f) return s
        val st = CrayonStick(kind.coerceIn(0, STICKERS - 1), (x * 10).toInt(), (y * 10).toInt(), turn)
        return s.copy(pic = s.pic.copy(stickers = (s.pic.stickers + st).takeLast(MAX_STICKERS)), undo = (s.undo + 1).takeLast(60))
    }

    fun undo(s: CrayonState): CrayonState {
        val last = s.undo.lastOrNull() ?: return s; val rest = s.undo.dropLast(1); val p = s.pic
        return when {
            last == 0 -> s.copy(pic = p.copy(marks = p.marks.dropLast(1)), undo = rest)
            last == 1 -> s.copy(pic = p.copy(stickers = p.stickers.dropLast(1)), undo = rest)
            else -> { val v = last - 2; val r = v / 64; val old = v % 64 - 1; if (r !in p.fills.indices) s.copy(undo = rest) else s.copy(pic = p.copy(fills = p.fills.toMutableList().also { it[r] = old }), undo = rest) }
        }
    }

    fun clear(s: CrayonState) = s.copy(pic = blank(s.pic.page, s.pic.id), undo = emptyList())

    /** How much of a part the crayon has covered, 0..1 and more. */
    fun cover(pic: CrayonPicture, region: Int): Float {
        val r = Pages[pic.page].regions.getOrNull(region) ?: return 0f
        var len = 0f
        for (m in pic.marks) if (m.region == region) { for (i in 1 until m.pts.size) len += hypot(ux(m.pts[i]) - ux(m.pts[i - 1]), uy(m.pts[i]) - uy(m.pts[i - 1])); len += CRAYON * .5f }
        val area = if (r.within >= 0) min(r.area, Pages[pic.page].regions[r.within].area) else r.area
        return len * CRAYON / area.coerceAtLeast(1f)
    }
    fun coloured(pic: CrayonPicture, region: Int) = pic.fills.getOrElse(region) { -1 } >= 0 || cover(pic, region) >= .4f
    fun count(pic: CrayonPicture) = pic.fills.indices.count { coloured(pic, it) }
    fun progress(s: CrayonState) = count(s.pic) / s.pic.fills.size.toFloat()
    fun won(s: CrayonState) = s.pic.fills.indices.all { coloured(s.pic, it) }

    /** A point well inside a part (not under any part in front of it), to point at it. */
    fun spot(page: Int, region: Int): Pair<Float, Float> {
        val r = Pages[page].regions[region]; var best = 50f to 50f; var bd = -1f
        var minX = 100f; var maxX = 0f; var minY = 100f; var maxY = 0f
        for (i in 0 until r.pts.size / 2) { minX = min(minX, r.pts[2 * i]); maxX = maxOf(maxX, r.pts[2 * i]); minY = min(minY, r.pts[2 * i + 1]); maxY = maxOf(maxY, r.pts[2 * i + 1]) }
        minX = minX.coerceIn(0f, 100f); maxX = maxX.coerceIn(0f, 100f); minY = minY.coerceIn(0f, 100f); maxY = maxY.coerceIn(0f, 100f)
        val step = maxOf(.6f, (maxX - minX + maxY - minY) / 60f)
        var y = minY + step / 2
        while (y < maxY) { var x = minX + step / 2
            while (x < maxX) { if (regionAt(page, x, y) == region) {
                // Distance to the nearest point that is not this part, searched on a few rings.
                var d = 0f; ring@ for (k in 1..24) { val rad = k * step * .5f; for (a in 0 until 12) { val ang = a * PI.toFloat() / 6; if (regionAt(page, x + cos(ang) * rad, y + sin(ang) * rad) != region) { d = rad; break@ring } }; d = rad }
                if (d > bd) { bd = d; best = x to y } }
                x += step }
            y += step }
        return best
    }

    /** The next part to colour: the biggest one still white, so small hands have a big target. */
    fun hint(s: CrayonState): Pair<Int, String>? {
        val p = Pages[s.pic.page]; val left = p.regions.indices.filter { !coloured(s.pic, it) }; if (left.isEmpty()) return null
        val r = left.maxBy { p.regions[it].area }; val name = p.regions[r].name
        return r to when (s.tool) { 1 -> "Colour ${name} next: scribble over it with the crayon."; 2 -> "Pick the paint pot or a crayon, then colour ${name}."; else -> "Colour ${name} next: pick a colour and tap it." }
    }

    fun stars(s: CrayonState) = 3

    /** Endless: the picture is finished, so a fresh page comes. */
    fun next(s: CrayonState, seed: Int): CrayonState {
        val pool = pagesFor(s.pace).filter { it != s.pic.page }; val page = pool[Random(seed).nextInt(pool.size)]
        return s.copy(pic = blank(page, seed), undo = emptyList(), done = s.done + 1, seed = seed)
    }

    /** The picture as the book suggests it, for covers and the guide. [upTo] colours only the first parts. */
    fun painted(page: Int, upTo: Int = Int.MAX_VALUE) = Pages[page].let { p -> CrayonPicture(page, p.look.mapIndexed { i, c -> if (i < upTo) c else -1 }) }
}
