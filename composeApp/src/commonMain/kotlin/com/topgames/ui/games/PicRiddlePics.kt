package com.topgames.ui.games

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// The pictures of Picture Riddles: about a hundred and thirty small stickers, every one drawn here from shapes,
// with one dark outline and one light from the upper left, so a row of them reads as one set. No emoji or fonts are used,
// except plain numbers on a round badge.

private val PicInk = Color(0xFF2E2433)

/** A small drawing pen working in a unit square: x and y from 0 to 1 across the sticker. Every fill gets the same dark outline. */
private class PicPen(val d: DrawScope, val o: Offset, val u: Float) {
    val ow get() = u * .032f
    fun p(x: Float, y: Float) = Offset(o.x + x * u, o.y + y * u)
    fun c(col: Color, x: Float, y: Float, r: Float, line: Boolean = true) { d.drawCircle(col, r * u, p(x, y)); if (line) d.drawCircle(PicInk, r * u, p(x, y), style = Stroke(ow)) }
    fun e(col: Color, x: Float, y: Float, rx: Float, ry: Float, line: Boolean = true) {
        val tl = p(x - rx, y - ry); val sz = Size(rx * 2 * u, ry * 2 * u); d.drawOval(col, tl, sz); if (line) d.drawOval(PicInk, tl, sz, style = Stroke(ow)) }
    fun b(col: Color, x: Float, y: Float, w: Float, h: Float, r: Float = .04f, line: Boolean = true) {
        val cr = androidx.compose.ui.geometry.CornerRadius(r * u); d.drawRoundRect(col, p(x, y), Size(w * u, h * u), cr); if (line) d.drawRoundRect(PicInk, p(x, y), Size(w * u, h * u), cr, style = Stroke(ow)) }
    fun g(col: Color, vararg v: Float, line: Boolean = true) {
        val path = Path(); for (i in v.indices step 2) { val q = p(v[i], v[i + 1]); if (i == 0) path.moveTo(q.x, q.y) else path.lineTo(q.x, q.y) }; path.close()
        d.drawPath(path, col); if (line) d.drawPath(path, PicInk, style = Stroke(ow, join = StrokeJoin.Round)) }
    fun l(col: Color, x1: Float, y1: Float, x2: Float, y2: Float, w: Float, line: Boolean = true) {
        if (line) d.drawLine(PicInk, p(x1, y1), p(x2, y2), w * u + ow * 2, StrokeCap.Round); d.drawLine(col, p(x1, y1), p(x2, y2), w * u, StrokeCap.Round) }
    fun a(col: Color, x: Float, y: Float, r: Float, start: Float, sweep: Float, w: Float, line: Boolean = true) {
        val tl = p(x - r, y - r); val sz = Size(r * 2 * u, r * 2 * u)
        if (line) d.drawArc(PicInk, start, sweep, false, tl, sz, style = Stroke(w * u + ow * 2, cap = StrokeCap.Round)); d.drawArc(col, start, sweep, false, tl, sz, style = Stroke(w * u, cap = StrokeCap.Round)) }
    fun pie(col: Color, x: Float, y: Float, r: Float, start: Float, sweep: Float) {
        val tl = p(x - r, y - r); val sz = Size(r * 2 * u, r * 2 * u); d.drawArc(col, start, sweep, true, tl, sz); d.drawArc(PicInk, start, sweep, true, tl, sz, style = Stroke(ow, join = StrokeJoin.Round)) }
    fun shine(x: Float, y: Float, rx: Float, ry: Float = rx * .6f) = e(Color.White.copy(alpha = .55f), x, y, rx, ry, false)
    fun star(col: Color, x: Float, y: Float, r: Float, n: Int = 5) {
        val path = flagAtlasStar(o.x + x * u, o.y + y * u, r * u, n); d.drawPath(path, col); d.drawPath(path, PicInk, style = Stroke(ow, join = StrokeJoin.Round)) }
    fun dot(x: Float, y: Float, r: Float = .03f) = c(PicInk, x, y, r, false)
}

private object PicCol {
    val sun = Color(0xFFFFC93C); val orange = Color(0xFFFF8E3C); val red = Color(0xFFE84A4A); val pink = Color(0xFFFF9BB8); val rose = Color(0xFFF06A8A)
    val leaf = Color(0xFF5BBF5A); val dark = Color(0xFF3E8E4B); val sky = Color(0xFF6CC4F0); val blue = Color(0xFF3C7DDB); val navy = Color(0xFF2B4C8C)
    val wood = Color(0xFFB9824A); val brown = Color(0xFF8A5A35); val cream = Color(0xFFFFF4DC); val white = Color(0xFFFFFFFF); val grey = Color(0xFFB8BCC6)
    val stone = Color(0xFF8E93A0); val purple = Color(0xFF9B6BD8); val gold = Color(0xFFF2B632); val black = Color(0xFF3A3340); val skin = Color(0xFFF6C9A0)
    val ice = Color(0xFFBFEAF7); val water = Color(0xFF58B6E8); val sand = Color(0xFFF2D58E); val cheese = Color(0xFFFFD45E); val night = Color(0xFF4A4E9E)
}

private fun picTint(name: String?): Color = when (name) { "blue" -> PicCol.blue; "green" -> PicCol.leaf; "red" -> PicCol.red; "black" -> PicCol.black; "gold" -> PicCol.gold; "pink" -> PicCol.pink; else -> PicCol.purple }

/** A little four legged animal body shared by the cat, dog, cow, sheep, pig, horse, bear and bull, with its own head drawn after. */
private fun PicPen.body(col: Color, legs: Color = col) {
    for (x in listOf(.3f, .42f, .6f, .72f)) b(legs, x - .04f, .6f, .08f, .2f, .03f)
    e(col, .52f, .55f, .26f, .15f)
}

/** Draws picture [name] (with an optional colour [tint]) as a sticker in [box]. Returns false for an unknown name. */
internal fun DrawScope.drawPicRiddlePicture(name: String, tint: String?, box: Rect, ink: TextMeasurer? = null): Boolean {
    val side = minOf(box.width, box.height); val q = PicPen(this, Offset(box.center.x - side / 2, box.center.y - side / 2), side)
    val C = PicCol
    with(q) {
        when (name) {
            "sun" -> { for (i in 0 until 10) { val g = i * PI.toFloat() / 5; l(C.orange, .5f + cos(g) * .3f, .5f + sin(g) * .3f, .5f + cos(g) * .42f, .5f + sin(g) * .42f, .06f) }; c(C.sun, .5f, .5f, .24f); shine(.42f, .4f, .08f) }
            "moon" -> { val m = Path().apply { addOval(Rect(p(.5f, .5f), .34f * u)) }; val cut = Path().apply { addOval(Rect(p(.66f, .4f), .3f * u)) }
                val cr = Path().apply { op(m, cut, PathOperation.Difference) }; val col = if (tint != null) picTint(tint) else Color(0xFFFFE07A); d.drawPath(cr, col); d.drawPath(cr, PicInk, style = Stroke(ow)); c(col.copy(alpha = .0f), .3f, .5f, .02f, false) }
            "star" -> { star(C.sun, .5f, .53f, .38f); shine(.44f, .42f, .07f) }
            "cloud" -> { c(C.white, .33f, .55f, .16f); c(C.white, .5f, .44f, .2f); c(C.white, .68f, .56f, .15f); b(C.white, .2f, .55f, .6f, .16f, .08f); e(C.white, .5f, .58f, .28f, .1f, false) }
            "rain" -> { for (x in listOf(.3f, .5f, .7f)) g(C.water, x, .66f, x - .05f, .8f, x + .05f, .8f).also { c(C.water, x, .82f, .05f) }
                c(C.grey, .33f, .42f, .15f); c(C.grey, .5f, .33f, .19f); c(C.grey, .67f, .43f, .14f); b(C.grey, .2f, .42f, .6f, .15f, .07f); e(C.grey, .5f, .45f, .27f, .1f, false) }
            "snow" -> { for (i in 0 until 6) { val g = i * PI.toFloat() / 3; l(C.ice, .5f, .5f, .5f + cos(g) * .36f, .5f + sin(g) * .36f, .07f)
                l(C.ice, .5f + cos(g) * .22f, .5f + sin(g) * .22f, .5f + cos(g + .5f) * .32f, .5f + sin(g + .5f) * .32f, .045f); l(C.ice, .5f + cos(g) * .22f, .5f + sin(g) * .22f, .5f + cos(g - .5f) * .32f, .5f + sin(g - .5f) * .32f, .045f) }; c(C.white, .5f, .5f, .07f) }
            "fire" -> { g(C.red, .5f, .1f, .74f, .45f, .74f, .7f, .62f, .86f, .38f, .86f, .26f, .7f, .26f, .48f, .36f, .36f, .42f, .5f); g(C.orange, .5f, .38f, .64f, .6f, .6f, .82f, .4f, .82f, .36f, .62f); g(C.sun, .5f, .58f, .56f, .72f, .52f, .82f, .46f, .82f, .44f, .7f, line = false) }
            "drop" -> { g(C.water, .5f, .12f, .72f, .52f, .72f, .62f, .66f, .76f, .5f, .84f, .34f, .76f, .28f, .62f, .28f, .52f); c(C.water, .5f, .62f, .22f, false); shine(.42f, .58f, .05f, .09f) }
            "ice" -> { g(Color(0xFFDDF4FC), .2f, .4f, .5f, .26f, .8f, .4f, .5f, .54f); g(C.ice, .2f, .4f, .5f, .54f, .5f, .86f, .2f, .72f); g(Color(0xFF9AD6EC), .5f, .54f, .8f, .4f, .8f, .72f, .5f, .86f); l(C.white, .27f, .5f, .27f, .66f, .03f, false) }
            "bolt" -> g(C.sun, .58f, .08f, .26f, .54f, .46f, .54f, .38f, .92f, .74f, .4f, .54f, .4f)
            "tree" -> { b(C.wood, .44f, .55f, .12f, .33f, .02f); c(C.leaf, .36f, .45f, .17f); c(C.leaf, .64f, .45f, .17f); c(C.leaf, .5f, .3f, .2f); shine(.44f, .24f, .07f) }
            "pine" -> { b(C.wood, .45f, .72f, .1f, .16f, .02f); g(C.dark, .5f, .1f, .68f, .38f, .6f, .38f, .76f, .58f, .64f, .58f, .82f, .76f, .18f, .76f, .36f, .58f, .24f, .58f, .4f, .38f, .32f, .38f) }
            "forest" -> { for ((x, s) in listOf(.28f to .8f, .72f to .8f, .5f to 1f)) { b(C.wood, x - .03f, .74f, .06f, .12f, .01f); g(C.dark, x, .74f - .58f * s, x + .2f * s, .74f, x - .2f * s, .74f) } }
            "flower" -> { l(C.dark, .5f, .55f, .5f, .9f, .05f); e(C.leaf, .62f, .76f, .1f, .05f); for (i in 0 until 6) { val g = i * PI.toFloat() / 3; c(C.pink, .5f + cos(g) * .17f, .4f + sin(g) * .17f, .13f) }; c(C.sun, .5f, .4f, .11f) }
            "apple" -> { c(C.red, .4f, .56f, .27f); c(C.red, .6f, .56f, .27f); e(C.red, .5f, .6f, .3f, .24f, false); l(C.brown, .5f, .32f, .53f, .16f, .04f); e(C.leaf, .62f, .2f, .1f, .05f); shine(.36f, .46f, .07f, .1f) }
            "banana" -> { a(C.sun, .5f, .2f, .5f, 50f, 80f, .16f); l(C.brown, .82f, .54f, .86f, .5f, .04f) }
            "melon" -> { pie(C.leaf, .5f, .3f, .44f, 0f, 180f); pie(C.red, .5f, .3f, .36f, 0f, 180f); for (x in listOf(.32f, .44f, .56f, .68f)) dot(x, .44f + (if (x in .4f..0.6f) .08f else 0f), .025f) }
            "corn" -> { e(C.sun, .5f, .46f, .15f, .32f); for (y in listOf(.26f, .36f, .46f, .56f, .66f)) l(Color(0xFFE5A92A), .38f, y, .62f, y, .015f, false)
                g(C.leaf, .5f, .9f, .26f, .4f, .4f, .6f); g(C.leaf, .5f, .9f, .74f, .4f, .6f, .6f) }
            "cake" -> { b(C.pink, .2f, .48f, .6f, .34f, .05f); b(C.cream, .2f, .42f, .6f, .14f, .06f); for (x in listOf(.3f, .45f, .6f)) c(C.cream, x + .05f, .56f, .05f); b(C.sky, .47f, .2f, .06f, .2f, .02f); g(C.orange, .5f, .1f, .54f, .18f, .46f, .18f); c(C.red, .5f, .4f, .06f) }
            "cup" -> { a(C.white, .72f, .52f, .1f, -90f, 180f, .05f); g(C.white, .24f, .34f, .76f, .34f, .7f, .78f, .3f, .78f); b(C.sky, .26f, .4f, .48f, .1f, .02f, false); e(C.white, .5f, .82f, .28f, .05f) }
            "pan" -> { l(C.black, .62f, .5f, .92f, .3f, .07f); c(C.black, .4f, .55f, .27f); c(Color(0xFF5A5363), .4f, .55f, .2f, false) }
            "egg" -> { e(C.cream, .5f, .52f, .24f, .32f); shine(.42f, .38f, .06f, .1f) }
            "fish" -> { val col = if (tint != null) picTint(tint) else C.orange; g(col, .7f, .5f, .9f, .3f, .9f, .7f); e(col, .46f, .5f, .3f, .2f); dot(.3f, .45f); a(PicInk, .42f, .5f, .1f, -60f, 120f, .015f, false) }
            "cat" -> { body(C.orange); a(C.orange, .82f, .3f, .14f, 90f, 120f, .05f); c(C.orange, .26f, .38f, .17f); g(C.orange, .13f, .3f, .14f, .14f, .26f, .24f); g(C.orange, .39f, .3f, .38f, .14f, .26f, .24f); dot(.21f, .37f); dot(.31f, .37f); g(C.pink, .24f, .44f, .28f, .44f, .26f, .47f) }
            "dog" -> { body(C.wood); l(C.wood, .76f, .5f, .88f, .34f, .05f); c(C.wood, .28f, .36f, .16f); e(C.brown, .4f, .38f, .06f, .13f); e(C.cream, .2f, .44f, .1f, .07f); c(PicInk, .14f, .42f, .035f, false); dot(.24f, .31f); e(C.rose, .19f, .52f, .03f, .035f) }
            "bird" -> { val col = if (tint != null) picTint(tint) else C.sky; e(col, .5f, .56f, .28f, .2f); c(col, .3f, .4f, .14f); g(C.orange, .14f, .4f, .04f, .44f, .16f, .46f); dot(.27f, .37f); e(lerp(col, Color.White, .3f), .56f, .54f, .14f, .08f); g(col, .74f, .5f, .92f, .42f, .9f, .6f) }
            "bee" -> { e(C.sun, .5f, .55f, .26f, .18f); for (x in listOf(.44f, .56f)) l(PicInk, x, .4f, x, .7f, .04f, false); e(Color(0xFFDDF4FC), .42f, .32f, .1f, .14f); e(Color(0xFFDDF4FC), .58f, .3f, .1f, .14f); dot(.3f, .52f); g(PicInk, .76f, .55f, .84f, .52f, .76f, .6f) }
            "horse" -> { body(C.brown); l(C.black, .78f, .5f, .86f, .74f, .05f, false); g(C.brown, .3f, .52f, .2f, .26f, .34f, .18f, .46f, .48f); g(C.brown, .27f, .2f, .3f, .08f, .35f, .19f)
                g(C.brown, .06f, .32f, .1f, .22f, .26f, .16f, .34f, .24f, .16f, .4f); e(Color(0xFF6E482A), .11f, .33f, .035f, .03f, false); l(C.black, .35f, .2f, .45f, .44f, .035f, false); dot(.22f, .23f) }
            "cow", "bull" -> { body(C.white); e(C.black, .6f, .5f, .08f, .06f, false); e(C.black, .44f, .58f, .06f, .05f, false); c(C.white, .26f, .4f, .15f); e(C.pink, .26f, .5f, .1f, .06f); dot(.22f, .36f); dot(.3f, .36f)
                if (name == "bull") { a(C.cream, .26f, .3f, .17f, 190f, 40f, .04f); a(C.cream, .26f, .3f, .17f, 310f, 40f, .04f); c(C.gold, .26f, .54f, .03f) } else { e(C.white, .12f, .32f, .06f, .03f); e(C.white, .4f, .32f, .06f, .03f) } }
            "sheep" -> { for (i in 0 until 7) c(C.white, .32f + (i % 4) * .13f, .48f + (i / 4) * .1f, .1f); b(C.black, .3f, .62f, .06f, .2f, .02f); b(C.black, .62f, .62f, .06f, .2f, .02f); e(C.black, .2f, .44f, .1f, .12f); dot(.18f, .42f, .02f) }
            "pig" -> { body(C.pink); c(C.pink, .26f, .4f, .16f); e(Color(0xFFFF7FA2), .2f, .45f, .07f, .05f); dot(.24f, .34f, .02f); dot(.32f, .34f, .02f); g(C.pink, .14f, .3f, .18f, .2f, .24f, .28f); a(C.pink, .82f, .48f, .05f, 0f, 300f, .03f) }
            "bear" -> { c(C.brown, .3f, .24f, .09f); c(C.brown, .7f, .24f, .09f); c(C.brown, .5f, .45f, .26f); e(C.wood, .5f, .55f, .12f, .09f); c(PicInk, .5f, .5f, .04f); dot(.4f, .4f); dot(.6f, .4f); b(C.brown, .32f, .66f, .36f, .22f, .1f) }
            "frog" -> { e(C.leaf, .5f, .6f, .3f, .2f); c(C.white, .36f, .38f, .09f); c(C.white, .64f, .38f, .09f); dot(.37f, .38f); dot(.63f, .38f); a(PicInk, .5f, .56f, .14f, 20f, 140f, .02f, false); e(C.leaf, .26f, .78f, .1f, .05f); e(C.leaf, .74f, .78f, .1f, .05f) }
            "fly" -> { e(Color(0xFFDDF4FC), .38f, .36f, .14f, .1f); e(Color(0xFFDDF4FC), .62f, .36f, .14f, .1f); e(C.black, .5f, .56f, .12f, .2f); c(C.red, .45f, .4f, .04f); c(C.red, .55f, .4f, .04f); for (s in listOf(-1f, 1f)) l(PicInk, .5f + s * .1f, .6f, .5f + s * .22f, .72f, .015f, false) }
            "bug" -> { e(C.red, .5f, .56f, .24f, .26f); l(PicInk, .5f, .32f, .5f, .82f, .02f, false); for ((x, y) in listOf(.4f to .48f, .6f to .5f, .42f to .66f, .6f to .68f)) dot(x, y, .04f); c(C.black, .5f, .28f, .1f); l(PicInk, .46f, .2f, .4f, .12f, .015f, false); l(PicInk, .54f, .2f, .6f, .12f, .015f, false) }
            "worm" -> { val path = Path().apply { moveTo(p(.14f, .62f).x, p(.14f, .62f).y); cubicTo(p(.3f, .3f).x, p(.3f, .3f).y, p(.45f, .9f).x, p(.45f, .9f).y, p(.62f, .56f).x, p(.62f, .56f).y); quadraticTo(p(.72f, .38f).x, p(.72f, .38f).y, p(.84f, .44f).x, p(.84f, .44f).y) }
                d.drawPath(path, PicInk, style = Stroke(.16f * u + ow * 2, cap = StrokeCap.Round)); d.drawPath(path, C.pink, style = Stroke(.16f * u, cap = StrokeCap.Round)); dot(.83f, .42f, .025f) }
            "owl" -> { e(C.brown, .5f, .55f, .26f, .3f); e(C.cream, .5f, .64f, .15f, .18f, false); g(C.brown, .26f, .3f, .32f, .14f, .4f, .3f); g(C.brown, .74f, .3f, .68f, .14f, .6f, .3f); c(C.white, .4f, .42f, .09f); c(C.white, .6f, .42f, .09f); dot(.4f, .42f, .04f); dot(.6f, .42f, .04f); g(C.orange, .46f, .5f, .54f, .5f, .5f, .58f) }
            "whale" -> { e(C.blue, .48f, .58f, .34f, .2f); g(C.blue, .78f, .55f, .94f, .38f, .94f, .62f); e(Color(0xFFBFD9F2), .44f, .68f, .22f, .07f, false); dot(.26f, .54f); l(C.water, .42f, .36f, .42f, .22f, .03f); l(C.water, .42f, .26f, .34f, .18f, .025f); l(C.water, .42f, .26f, .5f, .18f, .025f) }
            "jelly" -> { g(Color(0xFFFF6F91), .2f, .8f, .26f, .3f, .74f, .3f, .8f, .8f); b(Color(0xFFFF9FB3), .14f, .76f, .72f, .08f, .04f); e(Color(0xFFFF6F91), .5f, .3f, .24f, .06f); shine(.34f, .44f, .04f, .1f); c(C.red, .5f, .2f, .07f) }
            "house" -> { b(C.cream, .22f, .44f, .56f, .42f, .02f); g(C.red, .14f, .48f, .5f, .14f, .86f, .48f); b(C.wood, .44f, .62f, .13f, .24f, .02f); b(C.sky, .28f, .52f, .12f, .12f, .01f); b(C.sky, .62f, .52f, .12f, .12f, .01f) }
            "door" -> { b(C.wood, .28f, .12f, .44f, .78f, .03f); b(lerp(C.wood, Color.Black, .15f), .34f, .2f, .32f, .26f, .02f); b(lerp(C.wood, Color.Black, .15f), .34f, .52f, .32f, .3f, .02f); c(C.gold, .62f, .52f, .035f) }
            "key" -> { c(C.gold, .3f, .5f, .16f); c(Color(0xFFFFF4DC), .3f, .5f, .06f); b(C.gold, .44f, .46f, .42f, .08f, .02f); b(C.gold, .72f, .52f, .06f, .12f, .01f); b(C.gold, .82f, .52f, .06f, .09f, .01f) }
            "lock" -> { a(C.grey, .5f, .4f, .16f, 180f, 180f, .07f); b(C.gold, .26f, .4f, .48f, .4f, .06f); c(PicInk, .5f, .56f, .05f, false); b(PicInk, .48f, .58f, .04f, .1f, .01f, false) }
            "hole" -> { e(C.brown, .5f, .6f, .38f, .16f); e(Color(0xFF241A1F), .5f, .6f, .3f, .11f, false) }
            "book" -> { b(C.blue, .2f, .2f, .6f, .62f, .03f); b(C.white, .26f, .74f, .54f, .08f, .01f); b(C.sun, .32f, .3f, .36f, .1f, .02f); l(lerp(C.blue, Color.Black, .25f), .24f, .22f, .24f, .8f, .03f, false) }
            "bell" -> { g(C.gold, .5f, .14f, .7f, .3f, .74f, .66f, .84f, .74f, .16f, .74f, .26f, .66f, .3f, .3f); c(C.gold, .5f, .82f, .07f); c(C.gold, .5f, .14f, .05f); shine(.4f, .4f, .04f, .12f) }
            "ball" -> { pie(C.red, .5f, .5f, .32f, -90f, 120f); pie(C.white, .5f, .5f, .32f, 30f, 120f); pie(C.blue, .5f, .5f, .32f, 150f, 120f); c(C.sun, .5f, .5f, .06f); shine(.38f, .36f, .07f) }
            "boat" -> { l(C.brown, .5f, .2f, .5f, .62f, .03f); g(C.white, .52f, .2f, .78f, .6f, .52f, .6f); g(C.cream, .48f, .28f, .48f, .6f, .26f, .6f); g(C.red, .14f, .64f, .86f, .64f, .74f, .82f, .26f, .82f) }
            "car" -> { g(C.red, .14f, .56f, .3f, .34f, .66f, .34f, .82f, .52f, .9f, .56f, .9f, .72f, .1f, .72f); b(C.sky, .34f, .4f, .14f, .12f, .02f); b(C.sky, .52f, .4f, .14f, .12f, .02f); c(C.black, .3f, .74f, .09f); c(C.black, .72f, .74f, .09f); c(C.grey, .3f, .74f, .04f, false); c(C.grey, .72f, .74f, .04f, false) }
            "train" -> { b(C.blue, .12f, .4f, .5f, .32f, .03f); b(C.red, .56f, .24f, .3f, .48f, .03f); b(C.sky, .62f, .3f, .18f, .14f, .02f); b(C.black, .22f, .28f, .08f, .12f, .01f); for (x in listOf(.24f, .44f, .7f)) c(C.black, x, .76f, .08f) }
            "bus" -> { b(C.sun, .12f, .26f, .76f, .46f, .06f); for (x in listOf(.18f, .36f, .54f, .72f)) b(C.sky, x, .34f, .13f, .14f, .02f); l(PicInk, .14f, .58f, .86f, .58f, .015f, false); c(C.black, .3f, .74f, .08f); c(C.black, .7f, .74f, .08f) }
            "rocket" -> { g(C.red, .3f, .66f, .2f, .84f, .4f, .76f); g(C.red, .7f, .66f, .8f, .84f, .6f, .76f); g(C.white, .5f, .1f, .64f, .34f, .64f, .74f, .36f, .74f, .36f, .34f); c(C.sky, .5f, .42f, .07f); g(C.orange, .42f, .76f, .58f, .76f, .5f, .92f) }
            "foot" -> { e(C.skin, .5f, .58f, .17f, .27f); for ((i, x) in listOf(.38f, .46f, .54f, .62f).withIndex()) c(C.skin, x, .27f + (if (i == 0) .02f else 0f), .05f - i * .006f) }
            "hand" -> { b(C.skin, .32f, .44f, .38f, .4f, .12f); for ((i, x) in listOf(.34f, .43f, .52f, .61f).withIndex()) b(C.skin, x, .18f + (if (i == 0 || i == 3) .06f else 0f), .08f, .34f, .04f); g(C.skin, .32f, .58f, .18f, .44f, .22f, .38f, .36f, .5f) }
            "eye" -> { g(C.white, .1f, .5f, .3f, .3f, .7f, .3f, .9f, .5f, .7f, .7f, .3f, .7f); c(C.blue, .5f, .5f, .17f); c(PicInk, .5f, .5f, .08f, false); shine(.45f, .44f, .04f) }
            "ear" -> { e(C.skin, .5f, .5f, .22f, .32f); a(lerp(C.skin, Color.Black, .25f), .52f, .46f, .1f, 180f, 230f, .04f, false) }
            "lips" -> { g(C.rose, .16f, .5f, .34f, .34f, .5f, .4f, .66f, .34f, .84f, .5f, .66f, .68f, .34f, .68f); l(lerp(C.rose, Color.Black, .3f), .2f, .5f, .8f, .5f, .02f, false) }
            "heart" -> { c(C.red, .36f, .4f, .17f); c(C.red, .64f, .4f, .17f); g(C.red, .2f, .46f, .5f, .84f, .8f, .46f, line = false); val h = Path().apply { moveTo(p(.2f, .48f).x, p(.2f, .48f).y); lineTo(p(.5f, .84f).x, p(.5f, .84f).y); lineTo(p(.8f, .48f).x, p(.8f, .48f).y) }; d.drawPath(h, PicInk, style = Stroke(ow)); shine(.32f, .34f, .06f) }
            "brain" -> { for ((x, y) in listOf(.34f to .42f, .5f to .34f, .66f to .42f, .38f to .58f, .62f to .58f)) c(C.pink, x, y, .16f); l(lerp(C.pink, Color.Black, .25f), .5f, .3f, .5f, .7f, .02f, false) }
            "hat" -> { val col = if (tint != null) picTint(tint) else C.black; e(col, .5f, .72f, .36f, .08f); b(col, .3f, .24f, .4f, .48f, .03f); b(C.red, .3f, .56f, .4f, .08f, .0f) }
            "shoe" -> { g(C.red, .14f, .7f, .14f, .4f, .3f, .4f, .4f, .54f, .8f, .58f, .86f, .7f); b(C.white, .12f, .7f, .76f, .08f, .03f); l(C.white, .3f, .46f, .4f, .46f, .02f, false) }
            "coat" -> { g(C.orange, .3f, .16f, .7f, .16f, .84f, .36f, .76f, .42f, .74f, .86f, .26f, .86f, .24f, .42f, .16f, .36f); l(PicInk, .5f, .2f, .5f, .86f, .02f, false); for (y in listOf(.4f, .55f, .7f)) dot(.56f, y, .025f) }
            "tie" -> { g(C.red, .44f, .16f, .56f, .16f, .58f, .26f, .64f, .74f, .5f, .88f, .36f, .74f, .42f, .26f); g(lerp(C.red, Color.Black, .2f), .44f, .16f, .56f, .16f, .54f, .26f, .46f, .26f) }
            "bow" -> { g(C.rose, .5f, .5f, .14f, .3f, .14f, .7f); g(C.rose, .5f, .5f, .86f, .3f, .86f, .7f); c(C.rose, .5f, .5f, .08f); g(C.rose, .46f, .56f, .36f, .84f, .44f, .82f); g(C.rose, .54f, .56f, .64f, .84f, .56f, .82f) }
            "box" -> { g(C.wood, .2f, .38f, .5f, .28f, .8f, .38f, .5f, .48f); g(lerp(C.wood, Color.Black, .1f), .2f, .38f, .5f, .48f, .5f, .84f, .2f, .74f); g(lerp(C.wood, Color.Black, .25f), .5f, .48f, .8f, .38f, .8f, .74f, .5f, .84f) }
            "clock" -> { c(C.white, .5f, .52f, .32f); c(C.red, .5f, .52f, .32f, false); c(C.white, .5f, .52f, .26f); l(PicInk, .5f, .52f, .5f, .34f, .03f, false); l(PicInk, .5f, .52f, .64f, .58f, .03f, false); for (i in 0 until 12) { val g = i * PI.toFloat() / 6; dot(.5f + cos(g) * .21f, .52f + sin(g) * .21f, .012f) }; c(C.red, .3f, .18f, .07f); c(C.red, .7f, .18f, .07f) }
            "watch" -> { b(C.brown, .4f, .1f, .2f, .8f, .06f); c(C.gold, .5f, .5f, .22f); c(C.white, .5f, .5f, .17f, false); l(PicInk, .5f, .5f, .5f, .38f, .025f, false); l(PicInk, .5f, .5f, .6f, .54f, .025f, false) }
            "bulb" -> { b(C.grey, .4f, .66f, .2f, .16f, .03f); c(C.sun, .5f, .42f, .24f); g(C.sun, .38f, .56f, .62f, .56f, .58f, .68f, .42f, .68f, line = false); for (y in listOf(.71f, .76f)) l(PicInk, .41f, y, .59f, y, .012f, false); shine(.42f, .34f, .06f, .08f) }
            "candle" -> { b(C.cream, .38f, .38f, .24f, .48f, .03f); l(PicInk, .5f, .38f, .5f, .3f, .015f, false); g(C.orange, .5f, .1f, .58f, .24f, .5f, .32f, .42f, .24f); c(C.sun, .5f, .24f, .04f, false) }
            "bed" -> { b(C.wood, .1f, .36f, .08f, .5f, .02f); b(C.wood, .82f, .5f, .08f, .36f, .02f); b(C.blue, .14f, .56f, .72f, .18f, .03f); e(C.white, .3f, .52f, .12f, .07f) }
            "crown" -> { g(C.gold, .16f, .72f, .16f, .3f, .33f, .5f, .5f, .22f, .67f, .5f, .84f, .3f, .84f, .72f); c(C.red, .5f, .56f, .05f); c(C.sky, .3f, .6f, .035f); c(C.sky, .7f, .6f, .035f); for (x in listOf(.16f, .5f, .84f)) c(C.gold, x, if (x == .5f) .2f else .28f, .04f) }
            "ring" -> { a(C.gold, .5f, .6f, .24f, 0f, 360f, .07f); g(C.sky, .5f, .18f, .62f, .3f, .5f, .4f, .38f, .3f) }
            "gold" -> { g(C.gold, .14f, .7f, .26f, .46f, .74f, .46f, .86f, .7f); g(lerp(C.gold, Color.White, .3f), .26f, .46f, .34f, .3f, .66f, .3f, .74f, .46f); shine(.4f, .55f, .1f, .03f) }
            "coin" -> { c(C.gold, .5f, .5f, .3f); c(lerp(C.gold, Color.White, .2f), .5f, .5f, .22f); star(C.gold, .5f, .51f, .12f) }
            "mountain" -> { g(C.stone, .06f, .84f, .4f, .2f, .74f, .84f); g(lerp(C.stone, Color.Black, .15f), .4f, .84f, .64f, .4f, .94f, .84f); g(C.white, .4f, .2f, .48f, .36f, .44f, .34f, .4f, .4f, .36f, .34f, .32f, .36f) }
            "rock" -> { g(C.stone, .14f, .76f, .2f, .44f, .4f, .3f, .68f, .34f, .84f, .52f, .86f, .76f); g(lerp(C.stone, Color.White, .25f), .3f, .44f, .4f, .36f, .54f, .4f, .4f, .5f, line = false) }
            "sea" -> { for ((i, y) in listOf(.38f, .54f, .7f).withIndex()) { val path = Path(); for (k in 0..40) { val x = .1f + k * .02f; val yy = y + sin(k * .55f + i) * .05f; val pt = p(x, yy); if (k == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y) }
                d.drawPath(path, PicInk, style = Stroke(.07f * u + ow * 2, cap = StrokeCap.Round)); d.drawPath(path, listOf(C.sky, C.water, C.blue)[i], style = Stroke(.07f * u, cap = StrokeCap.Round)) } }
            "shell" -> { g(C.pink, .5f, .82f, .14f, .5f, .2f, .3f, .5f, .18f, .8f, .3f, .86f, .5f); for (x in listOf(.3f, .4f, .5f, .6f, .7f)) l(lerp(C.pink, Color.Black, .2f), .5f, .8f, x, .26f, .015f, false) }
            "island" -> { e(C.water, .5f, .8f, .44f, .1f); e(C.sand, .5f, .74f, .32f, .1f); a(C.brown, .2f, .74f, .36f, -60f, 40f, .04f); for (g0 in listOf(200f, 240f, 280f, 320f)) { val an = g0 * PI.toFloat() / 180; g(C.leaf, .5f, .3f, .5f + cos(an) * .22f, .3f + sin(an) * .1f + .08f, .5f + cos(an) * .1f, .34f) } }
            "castle" -> { b(C.grey, .22f, .42f, .56f, .44f, .01f); for (x in listOf(.14f, .7f)) { b(C.grey, x, .3f, .16f, .56f, .01f); for (k in 0..1) b(C.grey, x + k * .1f, .24f, .06f, .08f, .0f) }; b(C.brown, .43f, .62f, .14f, .24f, .06f); g(C.red, .14f, .3f, .22f, .1f, .3f, .3f); g(C.red, .7f, .3f, .78f, .1f, .86f, .3f) }
            "farm" -> { g(C.red, .16f, .46f, .5f, .2f, .84f, .46f, .84f, .86f, .16f, .86f); g(C.white, .38f, .86f, .38f, .58f, .62f, .58f, .62f, .86f); l(C.white, .38f, .58f, .62f, .86f, .03f, false); l(C.white, .62f, .58f, .38f, .86f, .03f, false); b(C.white, .44f, .34f, .12f, .1f, .01f) }
            "shop" -> { b(C.cream, .18f, .4f, .64f, .46f, .02f); for (i in 0 until 6) g(if (i % 2 == 0) C.red else C.white, .14f + i * .12f, .26f, .26f + i * .12f, .26f, .26f + i * .12f, .4f, .14f + i * .12f, .4f); b(C.sky, .26f, .54f, .22f, .18f, .02f); b(C.wood, .56f, .54f, .16f, .32f, .02f) }
            "stop" -> { val pts = (0 until 8).flatMap { i -> val g = (i * 45f + 22.5f) * PI.toFloat() / 180; listOf(.5f + cos(g) * .36f, .44f + sin(g) * .36f) }.toFloatArray(); b(C.grey, .47f, .7f, .06f, .2f, .01f); g(C.red, *pts); g(C.white, .3f, .4f, .7f, .4f, .7f, .48f, .3f, .48f, line = false) }
            "log" -> { b(C.wood, .16f, .38f, .62f, .26f, .04f); e(Color(0xFFE2B47A), .78f, .51f, .1f, .13f); a(C.brown, .78f, .51f, .05f, 0f, 300f, .015f, false); l(C.brown, .26f, .46f, .56f, .46f, .015f, false) }
            "board" -> { b(C.wood, .12f, .34f, .76f, .3f, .03f); for (y in listOf(.44f, .54f)) l(lerp(C.wood, Color.Black, .2f), .16f, y, .84f, y, .012f, false); dot(.2f, .4f, .02f); dot(.8f, .58f, .02f) }
            "piece" -> { b(C.purple, .24f, .3f, .46f, .46f, .03f); c(C.purple, .47f, .26f, .09f); c(C.purple, .74f, .53f, .09f); b(C.purple, .25f, .31f, .44f, .44f, .02f, false) }
            "up", "down" -> { val dn = name == "down"; val y0 = if (dn) .16f else .84f; val y1 = if (dn) .84f else .16f; b(C.leaf, .42f, minOf(y0, .5f), .16f, .34f, .02f); g(C.leaf, .2f, .5f, .8f, .5f, .5f, y1) }
            "glasses" -> { c(C.sky.copy(alpha = .8f), .3f, .52f, .15f); c(C.sky.copy(alpha = .8f), .7f, .52f, .15f); a(PicInk, .5f, .54f, .07f, 200f, 140f, .03f, false); l(PicInk, .15f, .5f, .06f, .42f, .03f, false); l(PicInk, .85f, .5f, .94f, .42f, .03f, false) }
            "bag" -> { a(C.brown, .5f, .38f, .14f, 180f, 180f, .05f); b(C.rose, .2f, .38f, .6f, .46f, .08f); b(C.gold, .44f, .46f, .12f, .06f, .02f) }
            "comb" -> { b(C.purple, .14f, .36f, .72f, .14f, .04f); for (i in 0 until 12) b(C.purple, .17f + i * .057f, .48f, .03f, .2f, .01f, false); l(PicInk, .16f, .68f, .84f, .68f, .0f, false) }
            "brush" -> { b(C.wood, .18f, .44f, .44f, .1f, .04f); b(C.grey, .6f, .42f, .08f, .14f, .01f); g(if (tint != null) picTint(tint) else C.white, .68f, .4f, .86f, .36f, .9f, .5f, .86f, .64f, .68f, .58f) }
            "tooth" -> { g(C.white, .26f, .3f, .36f, .2f, .5f, .26f, .64f, .2f, .74f, .3f, .72f, .52f, .64f, .84f, .56f, .84f, .5f, .62f, .44f, .84f, .36f, .84f, .28f, .52f); shine(.38f, .34f, .05f, .07f) }
            "mail" -> { b(C.white, .14f, .28f, .72f, .46f, .03f); g(C.cream, .14f, .28f, .5f, .54f, .86f, .28f); b(C.red, .68f, .34f, .1f, .1f, .01f) }
            "cheese" -> { g(C.cheese, .14f, .66f, .86f, .44f, .86f, .78f, .14f, .78f); g(lerp(C.cheese, Color.White, .3f), .14f, .66f, .86f, .44f, .62f, .4f); for ((x, y) in listOf(.34f to .7f, .6f to .62f, .74f to .7f)) c(Color(0xFFE5B43A), x, y, .04f, false) }
            "bread" -> { c(C.wood, .32f, .42f, .17f); c(C.wood, .68f, .42f, .17f); b(C.wood, .16f, .42f, .68f, .4f, .06f); e(C.wood, .5f, .5f, .3f, .12f, false); b(Color(0xFFF6DCAE), .22f, .46f, .56f, .3f, .05f, false) }
            "butter" -> { g(C.cream, .14f, .68f, .3f, .54f, .86f, .54f, .86f, .7f); g(Color(0xFFFFE89A), .3f, .54f, .5f, .4f, .86f, .4f, .86f, .54f); g(Color(0xFFFFF0B3), .14f, .68f, .3f, .54f, .3f, .7f, .14f, .82f); b(Color(0xFFFFE07A), .3f, .54f, .56f, .18f, .0f) }
            "milk" -> { g(C.white, .3f, .34f, .5f, .18f, .7f, .34f, .7f, .86f, .3f, .86f); g(C.sky, .3f, .48f, .7f, .48f, .7f, .7f, .3f, .7f); l(PicInk, .5f, .18f, .5f, .34f, .015f, false); b(C.white, .44f, .1f, .12f, .08f, .01f) }
            "honey" -> { b(C.gold, .22f, .34f, .56f, .52f, .12f); b(C.cream, .2f, .26f, .6f, .1f, .03f); b(C.cream, .32f, .5f, .36f, .18f, .03f); c(C.gold, .74f, .62f, .04f, false) }
            "pie" -> { e(C.wood, .5f, .62f, .38f, .18f); e(Color(0xFFE2B47A), .5f, .56f, .34f, .14f); for (x in listOf(.32f, .5f, .68f)) l(lerp(C.wood, Color.Black, .1f), x, .46f, x + .04f, .66f, .02f, false); pie(C.red, .5f, .56f, .34f, 300f, 40f) }
            "nut" -> { e(C.wood, .5f, .58f, .22f, .26f); b(C.brown, .26f, .26f, .48f, .16f, .08f); l(lerp(C.wood, Color.Black, .2f), .5f, .42f, .5f, .8f, .015f, false) }
            "pea" -> { e(C.leaf, .5f, .5f, .38f, .16f); for (x in listOf(.32f, .5f, .68f)) c(Color(0xFF8FDB6E), x, .5f, .09f) }
            "plant" -> { g(C.orange, .3f, .6f, .7f, .6f, .64f, .88f, .36f, .88f); l(C.dark, .5f, .6f, .5f, .3f, .03f); e(C.leaf, .38f, .36f, .13f, .07f); e(C.leaf, .62f, .28f, .13f, .07f); e(C.leaf, .5f, .18f, .07f, .1f) }
            "berry" -> { val col = if (tint != null) picTint(tint) else C.purple; for ((x, y) in listOf(.38f to .5f, .62f to .5f, .5f to .66f, .5f to .36f)) { c(col, x, y, .15f); shine(x - .04f, y - .05f, .03f) }; e(C.leaf, .5f, .2f, .1f, .05f) }
            "straw" -> { l(C.white, .5f, .86f, .64f, .12f, .07f); for (k in 0..5) l(C.red, .5f + k * .023f, .82f - k * .12f, .51f + k * .023f, .78f - k * .12f, .06f, false) }
            "bowl" -> { pie(C.sky, .5f, .44f, .36f, 0f, 180f); e(C.white, .5f, .44f, .36f, .06f); b(C.sky, .38f, .78f, .24f, .06f, .02f) }
            "cone" -> { g(Color(0xFFE2B47A), .3f, .42f, .7f, .42f, .5f, .9f); for (k in 0..3) l(lerp(C.wood, Color.Black, .1f), .34f + k * .1f, .44f, .5f, .86f, .012f, false); c(Color(0xFF9BE4FF), .5f, .36f, .2f) }
            "chili" -> { val path = Path().apply { moveTo(p(.24f, .3f).x, p(.24f, .3f).y); cubicTo(p(.3f, .7f).x, p(.3f, .7f).y, p(.6f, .86f).x, p(.6f, .86f).y, p(.86f, .8f).x, p(.86f, .8f).y) }
                d.drawPath(path, PicInk, style = Stroke(.16f * u + ow * 2, cap = StrokeCap.Round)); d.drawPath(path, C.red, style = Stroke(.16f * u, cap = StrokeCap.Round)); l(C.leaf, .24f, .3f, .3f, .14f, .05f) }
            "ghost" -> { g(C.white, .24f, .86f, .24f, .4f, .5f, .14f, .76f, .4f, .76f, .86f, .66f, .78f, .56f, .86f, .46f, .78f, .36f, .86f); c(C.white, .5f, .4f, .26f, false); dot(.42f, .42f, .04f); dot(.58f, .42f, .04f); e(PicInk, .5f, .56f, .05f, .06f, false) }
            "robot" -> { b(C.grey, .24f, .24f, .52f, .38f, .08f); c(C.sky, .38f, .42f, .07f); c(C.sky, .62f, .42f, .07f); b(PicInk, .4f, .53f, .2f, .03f, .01f, false); l(C.grey, .5f, .24f, .5f, .14f, .03f); c(C.red, .5f, .12f, .04f); b(C.blue, .3f, .64f, .4f, .24f, .04f); c(C.sun, .5f, .76f, .04f) }
            "kite" -> { l(PicInk, .5f, .78f, .3f, .94f, .015f, false); g(C.rose, .5f, .1f, .78f, .42f, .5f, .78f, .22f, .42f); g(C.sun, .5f, .1f, .78f, .42f, .5f, .42f); g(C.sun, .5f, .42f, .5f, .78f, .22f, .42f); b(C.sky, .34f, .86f, .06f, .04f, .01f) }
            "flag" -> { l(C.brown, .26f, .12f, .26f, .9f, .04f); g(C.red, .28f, .14f, .78f, .22f, .72f, .36f, .78f, .5f, .28f, .46f) }
            "globe" -> { c(C.water, .5f, .5f, .32f); g(C.leaf, .3f, .3f, .46f, .26f, .5f, .4f, .4f, .5f, .3f, .46f, line = false); g(C.leaf, .54f, .5f, .7f, .44f, .74f, .62f, .6f, .76f, .54f, .64f, line = false); c(Color.Transparent, .5f, .5f, .32f); shine(.4f, .36f, .08f) }
            "hammer" -> { l(C.wood, .3f, .84f, .58f, .36f, .07f); g(C.grey, .36f, .2f, .76f, .42f, .7f, .54f, .3f, .32f) }
            "pick" -> { l(C.wood, .3f, .86f, .6f, .3f, .06f); a(C.grey, .6f, .52f, .3f, 220f, 100f, .07f) }
            "stick" -> l(C.wood, .26f, .84f, .74f, .16f, .07f)
            "pillar" -> { b(C.cream, .32f, .26f, .36f, .54f, .01f); for (x in listOf(.4f, .5f, .6f)) l(lerp(C.cream, Color.Black, .15f), x, .3f, x, .76f, .015f, false); b(C.cream, .24f, .16f, .52f, .1f, .02f); b(C.cream, .24f, .8f, .52f, .08f, .02f) }
            "step" -> { g(C.stone, .14f, .84f, .14f, .66f, .38f, .66f, .38f, .48f, .62f, .48f, .62f, .3f, .86f, .3f, .86f, .84f) }
            "note" -> { l(PicInk, .62f, .24f, .62f, .7f, .04f, false); e(C.purple, .52f, .72f, .12f, .09f); g(C.purple, .62f, .2f, .82f, .3f, .82f, .42f, .62f, .32f) }
            "man", "boy", "lady" -> { val shirt = when (name) { "lady" -> C.rose; "boy" -> C.leaf; else -> C.blue }
                if (name == "lady") g(shirt, .5f, .44f, .76f, .86f, .24f, .86f) else b(shirt, .32f, .46f, .36f, .4f, .1f); c(C.skin, .5f, .3f, .14f)
                if (name == "boy") { pie(C.red, .5f, .26f, .15f, 180f, 180f); b(C.red, .5f, .22f, .2f, .04f, .02f) } else if (name == "lady") { a(C.brown, .5f, .3f, .14f, 180f, 180f, .06f) } else a(C.brown, .5f, .28f, .14f, 200f, 140f, .05f)
                dot(.45f, .3f, .02f); dot(.55f, .3f, .02f) }
            "blob" -> { val col = picTint(tint); val pts = (0 until 12).flatMap { i -> val g = i * PI.toFloat() / 6; val rr = if (i % 2 == 0) .32f else .26f; listOf(.5f + cos(g) * rr, .5f + sin(g) * rr) }.toFloatArray(); g(col, *pts); shine(.42f, .4f, .07f) }
            else -> {
                if (name.startsWith("n") && name.length == 2 && name[1].isDigit()) {
                    c(C.purple, .5f, .5f, .32f); c(lerp(C.purple, Color.White, .15f), .5f, .5f, .26f, false)
                    if (ink != null) { val m = ink.measure(name.drop(1), TextStyle(color = Color.White, fontSize = (side * .42f / density / fontScale).sp, fontWeight = FontWeight.Black)); d.drawText(m, topLeft = p(.5f, .5f) - Offset(m.size.width / 2f, m.size.height / 2f)) }
                } else return false
            }
        }
    }
    return true
}

/** Every picture name used by the riddles must be one this painter knows. */
internal fun picRiddleKnows(name: String): Boolean = name in PicRiddleNames || (name.startsWith("n") && name.length == 2 && name[1].isDigit())
private val PicRiddleNames = setOf("sun", "moon", "star", "cloud", "rain", "snow", "fire", "drop", "ice", "bolt", "tree", "pine", "forest", "flower", "apple", "banana", "melon", "corn", "cake", "cup", "pan", "egg", "fish",
    "cat", "dog", "bird", "bee", "horse", "cow", "bull", "sheep", "pig", "bear", "frog", "fly", "bug", "worm", "owl", "whale", "jelly", "house", "door", "key", "lock", "hole", "book", "bell", "ball", "boat", "car", "train", "bus",
    "rocket", "foot", "hand", "eye", "ear", "lips", "heart", "brain", "hat", "shoe", "coat", "tie", "bow", "box", "clock", "watch", "bulb", "candle", "bed", "crown", "ring", "gold", "coin", "mountain", "rock", "sea", "shell",
    "island", "castle", "farm", "shop", "stop", "log", "board", "piece", "up", "down", "glasses", "bag", "comb", "brush", "tooth", "mail", "cheese", "bread", "butter", "milk", "honey", "pie", "nut", "pea", "plant", "berry",
    "straw", "bowl", "cone", "chili", "ghost", "robot", "kite", "flag", "globe", "hammer", "pick", "stick", "pillar", "step", "note", "man", "boy", "lady", "blob")
