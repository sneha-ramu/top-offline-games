package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// ==================== DRAWING ====================

/** The colour of each key, a rainbow from the low C to the high one. */
private val AnimalPianoKeys = listOf(Color(0xFFFF5A6E), Color(0xFFFF8E3C), Color(0xFFFFCB3A), Color(0xFF7CCF4E), Color(0xFF2FC4B2), Color(0xFF3FA2F0), Color(0xFF8B6CF0), Color(0xFFFF6FB5))

/** The little pictures songs are known by. */
internal fun DrawScope.drawAnimalPianoPicture(pic: Int, c: Offset, r: Float, t: Float = 0f) {
    when (pic) {
        TotPiano.PIC_STAR -> drawTotStar(c, r * .9f, 1f, sin(t * 2f) * 8f)
        TotPiano.PIC_SHEEP -> drawTotAnimal(5, c + Offset(0f, r * .15f), r * 1.7f, 0)
        TotPiano.PIC_BUN -> { drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFF5C27A), Color(0xFFC8823E)), c - Offset(r * .2f, r * .3f), r * 1.2f), c - Offset(r * .85f, r * .6f), Size(r * 1.7f, r * 1.25f))
            drawLine(Color(0xFFFFF4DE), c - Offset(r * .5f, r * .05f), c + Offset(r * .5f, -r * .05f), r * .2f, StrokeCap.Round); drawLine(Color(0xFFFFF4DE), c - Offset(0f, r * .5f), c + Offset(0f, r * .45f), r * .2f, StrokeCap.Round) }
        TotPiano.PIC_BOAT -> { drawPath(Path().apply { moveTo(c.x - r * .9f, c.y + r * .1f); lineTo(c.x + r * .9f, c.y + r * .1f); lineTo(c.x + r * .6f, c.y + r * .6f); lineTo(c.x - r * .6f, c.y + r * .6f); close() }, Color(0xFFE0483E))
            drawLine(Color(0xFF8A5A3A), c + Offset(0f, r * .1f), c - Offset(0f, r * .9f), r * .1f); drawPath(Path().apply { moveTo(c.x + r * .05f, c.y - r * .85f); lineTo(c.x + r * .7f, c.y); lineTo(c.x + r * .05f, c.y); close() }, Color.White)
            drawLine(Color(0xFF3FA2F0), c + Offset(-r, r * .72f), c + Offset(r, r * .72f), r * .16f, StrokeCap.Round) }
        TotPiano.PIC_BRIDGE -> { drawRect(Color(0xFFB9A7E8), c - Offset(r * .95f, r * .4f), Size(r * 1.9f, r * .9f)); drawArc(Color(0xFF8ED3F5), 180f, 180f, true, c + Offset(-r * .55f, r * .05f), Size(r * 1.1f, r * 1.0f))
            for (k in 0 until 4) drawRect(Color(0xFF8A78C8), c + Offset(-r * .95f + k * r * .58f, -r * .58f), Size(r * .3f, r * .22f)) }
        TotPiano.PIC_COW -> drawTotAnimal(2, c + Offset(0f, r * .15f), r * 1.7f, 0)
        TotPiano.PIC_BELL -> { drawPath(Path().apply { moveTo(c.x - r * .75f, c.y + r * .5f); cubicTo(c.x - r * .5f, c.y + r * .1f, c.x - r * .7f, c.y - r * .8f, c.x, c.y - r * .8f); cubicTo(c.x + r * .7f, c.y - r * .8f, c.x + r * .5f, c.y + r * .1f, c.x + r * .75f, c.y + r * .5f); close() },
            com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF1A0), Color(0xFFFFC83A), Color(0xFFD9942A)), c - Offset(r * .3f, r * .4f), r * 1.4f))
            drawCircle(Color(0xFFD9942A), r * .18f, c + Offset(0f, r * .62f)); drawCircle(Color(0xFFE0483E), r * .16f, c - Offset(0f, r * .88f)) }
        else -> { rotate(t * 30f, c) { for (k in 0 until 8) { val a = k * PI.toFloat() / 4f; drawLine(Color(0xFFFFB23D), c + Offset(kotlin.math.cos(a), sin(a)) * r * .7f, c + Offset(kotlin.math.cos(a), sin(a)) * r * .98f, r * .14f, StrokeCap.Round) } }
            drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF4A8), Color(0xFFFFC93C)), c - Offset(r * .2f, r * .2f), r * .8f), r * .58f, c) }
    }
}

private fun DrawScope.drawAnimalPianoNote(c: Offset, r: Float, colour: Color, alpha: Float) {
    if (alpha <= .01f) return
    // A white rim first, so a note stays easy to see on the curtain, the wall or the floor.
    val rim = Color.White.copy(alpha = alpha * .9f); val w = r * .22f
    drawOval(rim, c - Offset(r * .6f + w * .7f, r * .42f + w * .7f), Size(r * 1.2f + w * 1.4f, r * .84f + w * 1.4f))
    drawLine(rim, c + Offset(r * .52f, 0f), c + Offset(r * .52f, -r * 1.9f), w * 2.4f, StrokeCap.Round)
    drawLine(rim, c + Offset(r * .52f, -r * 1.9f), c + Offset(r * 1.15f, -r * 1.4f), w * 2.4f, StrokeCap.Round)
    drawOval(colour.copy(alpha = alpha), c - Offset(r * .6f, r * .42f), Size(r * 1.2f, r * .84f))
    drawLine(colour.copy(alpha = alpha), c + Offset(r * .52f, 0f), c + Offset(r * .52f, -r * 1.9f), w, StrokeCap.Round)
    drawLine(colour.copy(alpha = alpha), c + Offset(r * .52f, -r * 1.9f), c + Offset(r * 1.15f, -r * 1.4f), w, StrokeCap.Round)
    drawOval(Color.White.copy(alpha = alpha * .55f), c - Offset(r * .38f, r * .3f), Size(r * .4f, r * .22f))
}

/** Where things are: the stage with the animals on top, the piano below. */
private class AnimalPianoLay(val size: Size) {
    val g = min(size.width, size.height) * .025f
    // The piano keeps a toy's proportions on a tall phone: the extra height goes to the stage.
    private val pianoH = min(size.height * .5f, size.width * .56f)
    val piano = Rect(g, size.height - g - pianoH, size.width - g, size.height - g)
    val stage = Rect(g, g, size.width - g, piano.top - g * .4f)
    val rim = piano.height * .1f
    val keyArea = Rect(piano.left + rim, piano.top + rim * 1.6f, piano.right - rim, piano.bottom - rim * .7f)
    val keyW = keyArea.width / TotPiano.KEYS
    fun key(i: Int) = Rect(keyArea.left + i * keyW + keyW * .04f, keyArea.top, keyArea.left + (i + 1) * keyW - keyW * .04f, keyArea.bottom)
    fun keyAt(p: Offset): Int = if (p.y < keyArea.top - rim || p.y > piano.bottom || p.x < keyArea.left || p.x > keyArea.right) -1 else ((p.x - keyArea.left) / keyW).toInt().coerceIn(0, TotPiano.KEYS - 1)
    // The animals stand shoulder to shoulder like a little choir, each over its own key.
    val animalSize = min(keyW * 1.85f, stage.height * .42f)
    fun home(i: Int) = Offset(keyArea.left + (i + .5f) * keyW, stage.bottom - animalSize * .36f)
    /** The wooden floor the animals stand on, and the valance with its bulbs across the top. */
    val floorTop = stage.bottom - stage.height * .2f
    val valance = stage.top + stage.height * .13f
    /** The song sheet: a music card in the middle of the space between the bulbs and the animals' heads. */
    private val sheetH = min(stage.height * .22f, stage.width * .18f)
    private val heads = stage.bottom - animalSize * 1.2f
    private val sheetTop = max(valance + stage.height * .07f, min((valance + heads) / 2f - sheetH / 2f, heads - sheetH - stage.height * .02f))
    val sheet = Rect(stage.left + stage.width * .07f, sheetTop, stage.right - stage.width * .07f, sheetTop + sheetH)
}

/** A soft round glow; [SafeBrush] keeps a zero-size one from crashing on Android. */
private fun DrawScope.animalPianoGlow(c: Offset, r: Float, colour: Color) {
    if (r < 1f || colour.alpha <= .005f) return
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(colour, colour.copy(alpha = colour.alpha * .35f), Color.Transparent), c, r), r, c)
}

/**
 * The little theatre: a wall with a soft pattern, tied-back velvet curtains that sway, a valance with chasing bulbs,
 * a spotlight on whoever sang last and a polished plank floor. [spotX] is where the spotlight points; [party] 0..1
 * makes the bulbs race and two lights sweep the stage.
 */
private fun DrawScope.drawAnimalPianoStage(lay: AnimalPianoLay, t: Float, dark: Boolean, spotX: Float, spotK: Float, party: Float) {
    val st = lay.stage; val cr = CornerRadius(lay.g * 1.5f)
    drawRoundRect(Color.Black.copy(alpha = if (dark) .35f else .16f), st.topLeft + Offset(0f, lay.g * .35f), st.size, cr)
    clipPath(Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(st, cr)) }) {
        // The back wall: warm by day, deep plum at night, with a quiet pattern of little diamonds.
        drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF2B1846), Color(0xFF4A2A6A), Color(0xFF3A2152)) else listOf(Color(0xFFFFD9E8), Color(0xFFFFEEDD), Color(0xFFFFE2C8)), st.top, lay.floorTop), st.topLeft, Size(st.width, lay.floorTop - st.top))
        val step = st.width / 9f
        for (row in 0 until 12) for (col in 0..9) { val p = Offset(st.left + col * step + if (row % 2 == 0) 0f else step / 2f, lay.valance + row * step * .55f); if (p.y > lay.floorTop) continue
            drawPath(Path().apply { moveTo(p.x, p.y - step * .08f); lineTo(p.x + step * .06f, p.y); lineTo(p.x, p.y + step * .08f); lineTo(p.x - step * .06f, p.y); close() }, if (dark) Color(0x22FFD7FF) else Color(0x22D0587A)) }
        // At night tiny stars twinkle on the wall.
        if (dark) for (i in 0 until 14) { val p = Offset(st.left + st.width * scatter(i, 71), lay.valance + (lay.floorTop - lay.valance) * scatter(i, 72) * .7f); val tw = .5f + .5f * sin(t * (1.3f + scatter(i, 73)) + i)
            animalPianoGlow(p, st.width * .014f * (1f + tw), Color(0xFFFFF2B0).copy(alpha = .35f * tw)); drawCircle(Color(0xFFFFF6D0).copy(alpha = .5f + .4f * tw), st.width * .0035f, p) }
        // The floor: planks running away from us, polished, with a bright front lip.
        val fl = lay.floorTop; val fh = st.bottom - fl
        drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF6A4128), Color(0xFF4A2C1A)) else listOf(Color(0xFFE2A866), Color(0xFFC0844A)), fl, st.bottom), Offset(st.left, fl), Size(st.width, fh))
        for (k in -6..14) { val x = st.left + st.width * k / 8f; drawLine(Color.Black.copy(alpha = .13f), Offset(st.center.x + (x - st.center.x) * .78f, fl), Offset(x, st.bottom), lay.g * .12f) }
        drawLine(Color.Black.copy(alpha = .1f), Offset(st.left, fl + fh * .45f), Offset(st.right, fl + fh * .45f), lay.g * .1f)
        drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = if (dark) .10f else .28f), Color.Transparent), fl, fl + fh * .5f), Offset(st.left, fl), Size(st.width, fh * .5f))
        drawRect(Color.Black.copy(alpha = .18f), Offset(st.left, fl - lay.g * .15f), Size(st.width, lay.g * .3f))
        // The spotlight: a soft beam from above and a pool of light on the floor.
        val sx = spotX; val beamTop = Offset(st.center.x + (sx - st.center.x) * .25f, st.top); val pool = Offset(sx, fl + fh * .4f); val pw = lay.keyW * (1.5f + .3f * spotK)
        fun beam(from: Offset, to: Offset, w: Float, a: Float) {
            drawPath(Path().apply { moveTo(from.x - w * .12f, from.y); lineTo(from.x + w * .12f, from.y); lineTo(to.x + w, to.y); lineTo(to.x - w, to.y); close() },
                Brush.verticalGradient(listOf(Color.White.copy(alpha = a * .05f), Color(0xFFFFF4C8).copy(alpha = a * .3f)), from.y, to.y))
            drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF6D6).copy(alpha = a * .6f), Color(0xFFFFF0C0).copy(alpha = a * .2f), Color.Transparent), to, w * 1.2f), to - Offset(w * 1.2f, w * .3f), Size(w * 2.4f, w * .6f))
        }
        beam(beamTop, pool, pw, (if (dark) .85f else .55f) * (.55f + .45f * spotK) * (1f - party * .5f))
        if (party > 0f) for (s in listOf(-1f, 1f)) { val x = st.center.x + s * st.width * .32f * sin(t * 2.2f + (if (s > 0) 1.4f else 0f)); beam(Offset(st.center.x + s * st.width * .3f, st.top), Offset(x, fl + fh * .4f), lay.keyW * 1.3f, party * if (dark) .9f else .7f) }
        // Velvet curtains, tied back to the sides with gold rope; they sway very gently.
        val velvet = if (dark) listOf(Color(0xFF8E2A5A), Color(0xFF5A1438)) else listOf(Color(0xFFFF5F8F), Color(0xFFD8336A))
        for (s in listOf(-1f, 1f)) {
            val edge = if (s < 0) st.left else st.right; val sway = sin(t * .9f + s) * st.width * .006f
            val topW = st.width * .2f; val tie = st.top + (fl - st.top) * .58f; val tieW = st.width * .035f; val footW = st.width * .07f
            val p = Path().apply { moveTo(edge, st.top); lineTo(edge - s * topW, st.top); cubicTo(edge - s * topW * .9f, st.top + (tie - st.top) * .5f, edge - s * (tieW + sway * 2f), tie - (tie - st.top) * .25f, edge - s * tieW, tie)
                cubicTo(edge - s * (tieW + st.width * .01f), tie + (fl - tie) * .3f, edge - s * (footW + sway), fl - (fl - tie) * .2f, edge - s * footW, fl + fh * .2f); lineTo(edge, fl + fh * .2f); close() }
            drawPath(p, Brush.horizontalGradient(listOf(velvet[0], velvet[1], velvet[0], velvet[1]).let { if (s < 0) it else it.reversed() }, edge, edge - s * topW))
            for (k in 1..3) { val fx = edge - s * topW * k / 4.2f; drawLine(Color.Black.copy(alpha = .12f), Offset(fx, st.top), Offset(edge - s * tieW * k / 4f, tie), lay.g * .18f, StrokeCap.Round) }
            drawLine(Color.White.copy(alpha = .18f), Offset(edge - s * topW * .72f, st.top), Offset(edge - s * tieW * .8f, tie), lay.g * .12f, StrokeCap.Round)
            // The rope and its tassel.
            drawLine(Color(0xFFFFC94A), Offset(edge, tie - lay.g * .3f), Offset(edge - s * tieW * 1.25f, tie), lay.g * .35f, StrokeCap.Round)
            drawCircle(Color(0xFFFFD86A), lay.g * .38f, Offset(edge - s * tieW * 1.25f, tie)); drawLine(Color(0xFFE8A82A), Offset(edge - s * tieW * 1.25f, tie), Offset(edge - s * tieW * 1.25f + sway, tie + lay.g * 1.3f), lay.g * .5f, StrokeCap.Round)
        }
        // The valance: a scalloped band with a gold trim line, and bulbs that chase round it.
        val vb = lay.valance; val sc = 9; val sw = st.width / sc
        drawRect(Brush.verticalGradient(velvet, st.top, vb), st.topLeft, Size(st.width, vb - st.top))
        for (k in 0 until sc) drawArc(Brush.verticalGradient(velvet, vb - sw * .2f, vb + sw * .4f), 0f, 180f, true, Offset(st.left + k * sw, vb - sw * .42f), Size(sw, sw * .84f))
        for (k in 0 until sc) drawArc(Color(0xFFFFC94A), 10f, 160f, false, Offset(st.left + k * sw + sw * .08f, vb - sw * .36f), Size(sw * .84f, sw * .72f), style = Stroke(lay.g * .16f))
        drawRect(Color(0xFFFFC94A), Offset(st.left, st.top + (vb - st.top) * .14f), Size(st.width, lay.g * .2f))
        val bulbs = 15; val chase = t * (3f + 9f * party)
        for (k in 0 until bulbs) { val p = Offset(st.left + st.width * (k + .5f) / bulbs, st.top + (vb - st.top) * .52f)
            val on = ((k + chase.toInt()) % 3 == 0) || party > .5f && (k + (t * 8f).toInt()) % 2 == 0; val br = lay.g * .32f
            if (on) animalPianoGlow(p, br * 3.2f, Color(0xFFFFE89A).copy(alpha = if (dark) .75f else .5f))
            drawCircle(if (on) Color(0xFFFFF6C8) else Color(0xFFE8B860).copy(alpha = .85f), br, p); drawCircle(Color.White.copy(alpha = if (on) .9f else .35f), br * .35f, p - Offset(br * .3f, br * .3f)) }
        // Footlights along the front of the floor.
        for (k in 0 until 7) { val p = Offset(st.left + st.width * (k + .5f) / 7f, st.bottom - lay.g * .1f); animalPianoGlow(p, lay.g * 1.6f, Color(0xFFFFE8A0).copy(alpha = if (dark) .55f else .35f)); drawArc(Color(0xFFFFF2C0), 180f, 180f, true, p - Offset(lay.g * .45f, lay.g * .4f), Size(lay.g * .9f, lay.g * .8f)) }
    }
}

/** Free play: the music card shows the child's own tune, the newest note popping in at the right; a treble clef when it is empty. */
private fun DrawScope.drawAnimalPianoTune(lay: AnimalPianoLay, tune: List<Int>, t: Float, dark: Boolean, pop: Float) {
    val sh = lay.sheet; val cr = CornerRadius(sh.height * .3f)
    drawRoundRect(Color.Black.copy(alpha = .16f), sh.topLeft + Offset(0f, sh.height * .07f), sh.size, cr)
    drawRoundRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF3A2860), Color(0xFF2A1C48)) else listOf(Color.White, Color(0xFFFFF4E4)), sh.top, sh.bottom), sh.topLeft, sh.size, cr)
    drawRoundRect(if (dark) Color(0x55FFD9F0) else Color(0xFFFFC2D6), sh.topLeft, sh.size, cr, style = Stroke(lay.g * .14f))
    val left = sh.left + sh.height * .4f; val right = sh.right - sh.height * .3f
    for (k in 0 until 5) { val y = sh.top + sh.height * (.24f + .13f * k); drawLine(if (dark) Color(0x33FFFFFF) else Color(0x22B0306A), Offset(left, y), Offset(right, y), lay.g * .06f) }
    if (tune.isEmpty()) { drawAnimalPianoNote(Offset(sh.center.x - sh.height * .1f, sh.center.y + sh.height * .22f), sh.height * .22f, Color(0xFFFF6FB5), .55f + .2f * sin(t * 3f)); return }
    val slots = 10; val gap = (right - left) / slots; val r = min(gap * .34f, sh.height * .2f)
    for ((j, key) in tune.withIndex()) { val newest = j == tune.size - 1; val x = right - (tune.size - 1 - j + .5f) * gap; val y = sh.top + sh.height * (.76f - .52f * key / 7f)
        val b = if (newest) 1f + .5f * pop else 1f; val col = AnimalPianoKeys[key]
        if (newest) animalPianoGlow(Offset(x, y), r * 2.6f * b, col.copy(alpha = .5f))
        drawCircle(Color.White, r * b * 1.18f, Offset(x, y)); drawCircle(col.copy(alpha = .55f + .45f * (j + 1f) / tune.size), r * b, Offset(x, y)); drawCircle(Color.White.copy(alpha = .6f), r * .3f * b, Offset(x - r * .3f, y - r * .3f)) }
}

/** The song as a music card: a stave with the notes of this line on it, done ones turned into gold stars. */
private fun DrawScope.drawAnimalPianoSheet(lay: AnimalPianoLay, s: TotPianoState, t: Float, dark: Boolean, pop: Float) {
    val sh = lay.sheet; val cr = CornerRadius(sh.height * .3f)
    drawRoundRect(Color.Black.copy(alpha = .16f), sh.topLeft + Offset(0f, sh.height * .07f), sh.size, cr)
    drawRoundRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF3A2860), Color(0xFF2A1C48)) else listOf(Color.White, Color(0xFFFFF4E4)), sh.top, sh.bottom), sh.topLeft, sh.size, cr)
    drawRoundRect(if (dark) Color(0x55FFD9F0) else Color(0xFFFFC2D6), sh.topLeft, sh.size, cr, style = Stroke(lay.g * .14f))
    // The picture the song is known by, in a round badge at the left.
    val badge = Offset(sh.left + sh.height * .55f, sh.center.y); val br = sh.height * .38f
    drawCircle(if (dark) Color(0xFF4F3A7A) else Color(0xFFFFE6EF), br, badge); drawCircle(if (dark) Color(0x66FFFFFF) else Color(0xFFFFB3CC), br, badge, style = Stroke(lay.g * .1f))
    drawAnimalPianoPicture(TotPiano.Songs[s.song].picture, badge, br * .72f, t)
    val notes = TotPiano.Songs[s.song].notes; val ends = TotPiano.Songs[s.song].phrases
    val pi = ends.indexOfFirst { s.at < it }.let { if (it < 0) ends.size - 1 else it }; val from = if (pi == 0) 0 else ends[pi - 1]; val to = ends[pi]
    val left = badge.x + br * 1.5f; val right = sh.right - sh.height * .3f
    // Five soft stave lines.
    for (k in 0 until 5) { val y = sh.top + sh.height * (.24f + .13f * k); drawLine(if (dark) Color(0x33FFFFFF) else Color(0x22B0306A), Offset(left - br * .3f, y), Offset(right, y), lay.g * .06f) }
    val n = to - from; val gap = (right - left) / n.coerceAtLeast(1); val r = min(gap * .36f, sh.height * .22f)
    for (k in from until to) { val x = left + (k - from + .5f) * gap; val y = sh.top + sh.height * (.76f - .52f * notes[k] / 7f); val c = Offset(x, y); val col = AnimalPianoKeys[notes[k]]
        when {
            k < s.at -> { val just = if (k == s.at - 1) pop else 0f; drawTotStar(c, r * (1.15f + .45f * just), 1f, sin(t * 2f + k) * 6f) }
            k == s.at -> { val b = 1f + .16f * sin(t * 6f); animalPianoGlow(c, r * 2.6f * b, col.copy(alpha = .55f)); drawCircle(Color.White, r * b * 1.18f, c); drawCircle(col, r * b, c); drawCircle(Color.White.copy(alpha = .6f), r * .32f * b, c - Offset(r * .3f, r * .3f)) }
            else -> { drawCircle(col.copy(alpha = if (dark) .55f else .4f), r * .8f, c); drawCircle(Color.White.copy(alpha = .5f), r * .8f, c, style = Stroke(lay.g * .06f)) }
        }
    }
}

private class AnimalPianoFloat(val key: Int, val born: Long, val drift: Float)

// ==================== SCREEN ====================

@Composable
internal fun AnimalPianoGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { AnimalPianoBoard(game, state, store, endless) }
}

@Composable
private fun AnimalPianoBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<TotPianoState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level && !TotPiano.finished(it)) }
    var now by remember(session) { mutableStateOf(saved?.let { if (TotPiano.finished(it)) TotPiano.next(it, Random.nextInt(1, 1_000_000)) else it } ?: TotPiano.new(level, endless, Random.nextInt(1, 1_000_000))) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    var frame by remember(session) { mutableLongStateOf(0L) }; var start by remember(session) { mutableLongStateOf(0L) }
    // Every moment (a press, a hop, the party) is stamped with the frame clock the drawing reads, so they line up on every phone.
    fun stamp() = frame.coerceAtLeast(1L)
    val pressedAt = remember(session) { LongArray(TotPiano.KEYS) }; val down = remember(session) { mutableStateMapOf<PointerId, Int>() }
    val floats = remember(session) { mutableStateListOf<AnimalPianoFloat>() }
    var ballFrom by remember(session) { mutableIntStateOf(-1) }; var ballSince by remember(session) { mutableLongStateOf(0L) }
    var party by remember(session) { mutableLongStateOf(0L) }
    // The spotlight glides from the last animal who sang to the one singing now; [lastKey] is who it is on.
    var spotFrom by remember(session) { mutableIntStateOf(-1) }; var lastKey by remember(session) { mutableIntStateOf(-1) }; var spotAt by remember(session) { mutableLongStateOf(0L) }
    var starAt by remember(session) { mutableLongStateOf(0L) }
    // In free play the sheet shows the child's own tune: the last notes they played.
    val tune = remember(session) { mutableStateListOf<Int>() }
    var hint by remember(session) { mutableStateOf<String?>(null) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var grown by remember(session) { mutableStateOf(false) }; var flash by remember(session) { mutableLongStateOf(0L) }
    val rng = remember(session) { Random(5) }
    LaunchedEffect(session) { while (true) { frame = withFrameNanos { it }; if (start == 0L) start = frame; floats.removeAll { frame - it.born > 1_400_000_000L } } }
    LaunchedEffect(hint) { if (hint != null) { totFrameDelay(8000); hint = null } }
    fun shout(s: String) { scope.launch { cheer = s; delay(1500); if (cheer == s) cheer = null } }

    fun songDone(lay: AnimalPianoLay) {
        val s = now; party = stamp(); hint = null
        scope.launch { delay(300); store.playClip("tot_tada.wav", 0, .8f) }; haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        for (k in 0 until 6) sparks.totConfetti(Offset(lay.stage.left + lay.stage.width * (k + .5f) / 6f, lay.stage.top + lay.stage.height * .4f), lay.keyW * .2f, 2)
        shout(listOf("Bravo!", "Lovely song!", "Encore!")[s.song % 3])
        if (endless) { store.updateVaultBestScore(game, s.done + 1); scope.launch { delay(3400); if (now === s) { now = TotPiano.next(s, Random.nextInt(1, 1_000_000)); ballFrom = -1 } } }
        else if (!finished) { finished = true; scope.launch { delay(2800); store.recordVaultWin(game, TotPiano.Songs[s.song].notes.size * 5, "Song played!", 3) } }
    }

    fun play(key: Int, lay: AnimalPianoLay) {
        val t = stamp(); pressedAt[key] = t
        if (key != lastKey) { spotFrom = lastKey; lastKey = key; spotAt = t }
        val before = now; val (next, right) = TotPiano.press(before, key); now = next
        if (right) starAt = t
        if (now.free) { tune += key; if (tune.size > 10) tune.removeAt(0) }
        if (now.voices) store.playClip(totAnimalVoice(TotPiano.Animals[key]), TotPiano.Midi[key] - 65, .75f) else store.playClip("tot_key_${TotPiano.Midi[key]}.wav", 0, .85f)
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        floats += AnimalPianoFloat(key, t, rng.nextFloat() * 2f - 1f); if (floats.size > 24) floats.removeAt(0)
        if (right) { ballFrom = key; ballSince = t; if (key == TotPiano.nextKey(now)) ballFrom = -2
            sparks.burst(lay.key(key).topCenter + Offset(0f, lay.keyW * .3f), AnimalPianoKeys[key], lay.keyW * .25f, 6, .7f)
            if (TotPiano.finished(now)) songDone(lay) else if (TotPiano.phraseEnded(now)) store.playClip("tot_star.wav", 4, .35f) }
    }

    val current by rememberUpdatedState(now)
    val song = TotPiano.Songs[now.song]
    // On a tall phone the board grows taller rather than leaving bare wallpaper above and below it.
    BoxWithConstraints(Modifier.fillMaxSize()) { val tall = ((minOf(maxWidth, 620.dp) - 24.dp) / (maxHeight - 225.dp).coerceAtLeast(1.dp)).coerceIn(.64f, .8f)
    GameTable(
        ratio = { wide -> if (wide) 2.0f else tall },
        top = { m, _ ->
            val (ph, phs) = TotPiano.phrase(now)
            when {
                now.free -> GoalCard(m, if (endless) "Endless  ·  Free play" else "Level $level  ·  Free play", "Tap any key to sing", 0f, "${now.played}", "notes")
                endless -> GoalCard(m, "Endless  ·  ${song.name}", "Line ${ph.coerceAtMost(phs)} of $phs", TotPiano.progress(now), "${now.done + if (TotPiano.finished(now)) 1 else 0}", "songs")
                else -> GoalCard(m, "Level $level  ·  ${song.name}", "Line ${ph.coerceAtMost(phs)} of $phs", TotPiano.progress(now), "${now.at}/${song.notes.size}", "notes")
            }
        },
        tools = { m, wide ->
            ToolGrid(m, wide,
                { ToolTile(it, if (now.free) Icons.Rounded.LibraryMusic else Icons.Rounded.MusicNote, if (now.free) "Song" else "Free play", active = now.free) { store.playTap(); now = now.copy(free = !now.free); hint = null } },
                { ToolTile(it, Icons.Rounded.Pets, "Animals", active = now.voices) { now = now.copy(voices = !now.voices); store.playClip(if (now.voices) totAnimalVoice(TotPiano.Animals[4]) else "tot_key_67.wav", 0, .7f) } },
                { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", ready = !TotPiano.finished(now)) { store.playTap(); hint = TotPiano.hint(now); flash = stamp() } },
                { TotLockTile(it) { grown = true } })
        }
    ) { wide ->
        Box(Modifier.fillMaxSize()) {
            Canvas(
                Modifier.fillMaxSize().semantics { contentDescription = if (now.free) "A piano with eight animal keys. Tap any key." else "A piano with eight animal keys. Playing ${song.name}: tap the glowing key." }
                    .pointerInput(session) {
                        try {
                            awaitPointerEventScope {
                                while (true) {
                                    val e = awaitPointerEvent(); val lay = AnimalPianoLay(Size(size.width.toFloat(), size.height.toFloat()))
                                    for (ch in e.changes) {
                                        if (ch.changedToDown()) { val k = lay.keyAt(ch.position); if (k >= 0) { down[ch.id] = k; play(k, lay); ch.consume() } }
                                        else if (ch.pressed && down.containsKey(ch.id)) { val k = lay.keyAt(ch.position); if (k >= 0 && k != down[ch.id]) { down[ch.id] = k; play(k, lay) }; ch.consume() }
                                        else if (!ch.pressed) down.remove(ch.id)
                                    }
                                }
                            }
                        } finally {
                            down.clear()
                        }
                    }
            ) {
                val tn = frame; val t = (tn - start).coerceAtLeast(0L) / 1e9f; val lay = AnimalPianoLay(size); val s = now; val dark = Look.dark
                val partyK = if (party == 0L) 0f else ((tn - party) / 1e9f).let { if (it in 0f..3f) 1f - (it / 3f).let { k -> k * k } else 0f }
                // The spotlight eases over to whoever sang last; before anyone sings it rests in the middle.
                val spotK = if (lastKey < 0) 0f else calmEase((tn - spotAt) / 1e9f, 0f, .35f)
                val spotTo = if (lastKey < 0) lay.stage.center.x else lay.home(lastKey).x; val spotStart = if (spotFrom < 0) spotTo else lay.home(spotFrom).x
                val singing = if (lastKey < 0) 0f else (1f - ((tn - pressedAt[lastKey]) / 1e9f) / 1.2f).coerceIn(0f, 1f)
                drawAnimalPianoStage(lay, t, dark, spotStart + (spotTo - spotStart) * spotK, singing, partyK)
                // A sunburst behind the animals while they take their bow.
                if (partyK > 0f) { val c = Offset(lay.stage.center.x, lay.floorTop); val rr = lay.stage.width * .62f
                    clipRect(lay.stage.left, lay.stage.top, lay.stage.right, lay.floorTop) { rotate(t * 25f, c) { for (k in 0 until 16) { val a0 = k * PI.toFloat() / 8f; val a1 = a0 + PI.toFloat() / 16f
                        drawPath(Path().apply { moveTo(c.x, c.y); lineTo(c.x + kotlin.math.cos(a0) * rr, c.y + sin(a0) * rr); lineTo(c.x + kotlin.math.cos(a1) * rr, c.y + sin(a1) * rr); close() }, Color(0xFFFFF0B0).copy(alpha = .28f * partyK)) } } } }
                // The song sheet: this line of the song on a stave; the note just played pops into a gold star.
                if (!s.free) drawAnimalPianoSheet(lay, s, t, dark, if (starAt == 0L) 0f else (1f - (tn - starAt) / 3.5e8f).coerceIn(0f, 1f).let { it * it })
                else drawAnimalPianoTune(lay, tune, t, dark, if (lastKey < 0) 0f else (1f - (tn - pressedAt[lastKey]) / 3e8f).coerceIn(0f, 1f))
                // The animals, each over its key: they hop up and sing when it is played, and dance when the song is done.
                for (i in 0 until TotPiano.KEYS) { val since = (tn - pressedAt[i]) / 1e9f; val hop = if (pressedAt[i] == 0L || since > .55f) 0f else sin((since / .55f) * PI.toFloat())
                    // A squash as it lands and a stretch on the way up, so the hop feels springy rather than stiff.
                    val squash = if (pressedAt[i] == 0L || since > .7f) 0f else if (since < .55f) -.06f * sin((since / .55f) * PI.toFloat()) else .1f * sin(((since - .55f) / .15f) * PI.toFloat())
                    val dance = if (partyK > 0f) abs(sin(t * 7f + i * .8f)) * partyK else 0f
                    val c = lay.home(i) - Offset(0f, lay.animalSize * (.3f * hop + .18f * dance)); val sing = hop > .05f || dance > .3f
                    // A ring of the key's colour pops out from an animal as it sings.
                    if (pressedAt[i] != 0L && since < .5f) { val k = since / .5f; drawCircle(AnimalPianoKeys[i].copy(alpha = .7f * (1f - k)), lay.animalSize * (.35f + .45f * k), c, style = Stroke(lay.g * .3f * (1f - k) + 1f))
                        animalPianoGlow(c, lay.animalSize * .7f, AnimalPianoKeys[i].copy(alpha = .4f * (1f - k))) }
                    drawOval(Color.Black.copy(alpha = .18f * (1f - .5f * hop)), Offset(c.x - lay.animalSize * .3f * (1f - .3f * hop), lay.home(i).y + lay.animalSize * .37f), Size(lay.animalSize * .6f * (1f - .3f * hop), lay.animalSize * .1f))
                    val feet = Offset(c.x, c.y + lay.animalSize * .46f)
                    rotate(if (dance > 0f) sin(t * 7f + i) * 8f * partyK else 0f, c) { scale(1f + squash, 1f - squash, feet) {
                        drawTotAnimal(TotPiano.Animals[i], c, lay.animalSize * (1f + .08f * hop), if (sing) 1 else if (((t + i * .7f) % 4f) < .15f) 2 else 0) } } }
                // Notes float up from the animals who sang, swaying as they go.
                for (f in floats) { val k = ((tn - f.born) / 1.4e9f).coerceIn(0f, 1f); val c = lay.home(f.key) + Offset(f.drift * lay.keyW * .5f * k + sin(k * 9f) * lay.keyW * .08f, -lay.animalSize * (.55f + 1.4f * k))
                    val grow = calmEase(k, 0f, .12f); drawAnimalPianoNote(c, lay.keyW * .17f * (.6f + .4f * grow), AnimalPianoKeys[f.key], (1f - k * k) * .95f) }
                // The piano: a red toy case with gold piping, brass studs and big rainbow keys.
                val p = lay.piano; val pc = CornerRadius(lay.rim * 1.2f)
                drawRoundRect(Color.Black.copy(alpha = .28f), p.topLeft + Offset(0f, lay.rim * .45f), p.size, pc)
                drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFF06A62), Color(0xFFD2404A), Color(0xFFA82A34)), p.top, p.bottom), p.topLeft, p.size, pc)
                drawRoundRect(Color(0xFFFFC94A), p.topLeft + Offset(lay.rim * .22f, lay.rim * .22f), Size(p.width - lay.rim * .44f, p.height - lay.rim * .44f), CornerRadius(lay.rim), style = Stroke(lay.rim * .07f))
                drawRoundRect(Color.White.copy(alpha = .3f), p.topLeft + Offset(lay.rim * .5f, lay.rim * .3f), Size(p.width - lay.rim, lay.rim * .35f), CornerRadius(lay.rim * .2f))
                for (k in 0 until 5) { val sc = Offset(p.left + p.width * (k + 1) / 6f, p.top + lay.rim * .95f); drawCircle(Color(0xFFB8862A), lay.rim * .24f, sc + Offset(0f, lay.rim * .05f))
                    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF4B8), Color(0xFFFFD84A), Color(0xFFE0A830)), sc - Offset(lay.rim * .08f, lay.rim * .08f), lay.rim * .3f), lay.rim * .22f, sc) }
                // The well the keys sit in.
                drawRoundRect(Color.Black.copy(alpha = .28f), Offset(lay.keyArea.left - lay.rim * .2f, lay.keyArea.top - lay.rim * .25f), Size(lay.keyArea.width + lay.rim * .4f, lay.keyArea.height + lay.rim * .55f), CornerRadius(lay.rim * .6f))
                val next = TotPiano.nextKey(s); val flashK = if (flash == 0L) 0f else (1f - (tn - flash) / 1.6e9f).coerceIn(0f, 1f)
                for (i in 0 until TotPiano.KEYS) { val r = lay.key(i); val since = (tn - pressedAt[i]) / 1e9f; val press = if (pressedAt[i] == 0L) 0f else (1f - since / .22f).coerceIn(0f, 1f)
                    val lit = if (pressedAt[i] == 0L) 0f else (1f - since / .45f).coerceIn(0f, 1f)
                    val col = AnimalPianoKeys[i]; val sink = lay.rim * .35f * press; val cr = CornerRadius(r.width * .16f)
                    drawRoundRect(lerp(col, Color.Black, .35f), Offset(r.left, r.top + lay.rim * .35f), Size(r.width, r.height), cr)
                    drawRoundRect(Brush.verticalGradient(listOf(lerp(col, Color.White, .35f + .3f * lit), lerp(col, Color.White, .25f * lit), lerp(col, Color.Black, .1f + .1f * press)), r.top + sink, r.bottom + sink), Offset(r.left, r.top + sink), r.size, cr)
                    drawRoundRect(Color.White.copy(alpha = .45f), Offset(r.left + r.width * .14f, r.top + sink + r.height * .05f), Size(r.width * .2f, r.height * .55f), CornerRadius(r.width * .1f))
                    if (i == next) { val glow = .55f + .45f * sin(t * 6f) + flashK
                        animalPianoGlow(Offset(r.center.x, r.top + sink + r.height * .3f), r.width * (1.1f + .2f * glow), Color.White.copy(alpha = (.22f * glow).coerceAtMost(.5f)))
                        drawRoundRect(Color.White.copy(alpha = (.25f * glow).coerceAtMost(.6f)), Offset(r.left, r.top + sink), r.size, cr)
                        drawRoundRect(Color.White, Offset(r.left - lay.rim * .12f, r.top + sink - lay.rim * .12f), Size(r.width + lay.rim * .24f, r.height + lay.rim * .24f), CornerRadius(r.width * .2f), style = Stroke(lay.rim * (.16f + .1f * glow))) }
                    // A small animal badge on every key, so a child knows whose key it is.
                    drawCircle(Color.Black.copy(alpha = .12f), r.width * .33f, Offset(r.center.x, r.bottom - r.width * .38f + sink))
                    drawCircle(Color.White.copy(alpha = .9f), r.width * .32f, Offset(r.center.x, r.bottom - r.width * .42f + sink))
                    drawTotAnimal(TotPiano.Animals[i], Offset(r.center.x, r.bottom - r.width * .4f + sink), r.width * .5f, if (lit > .3f) 1 else 0)
                    // A press lights the key up and sends a glow up out of its top.
                    if (lit > 0f) { animalPianoGlow(Offset(r.center.x, r.top + sink), r.width * (.9f + .6f * (1f - lit)), lerp(col, Color.White, .5f).copy(alpha = .7f * lit))
                        drawRoundRect(Color.White.copy(alpha = .9f * lit), Offset(r.left, r.top + sink), r.size, cr, style = Stroke(lay.rim * .12f)) } }
                // The ball bounces on the key to play next, hopping over from the last one; it squashes as it lands.
                if (next >= 0) { val target = lay.key(next).topCenter; val hopK = if (ballFrom >= 0) ((tn - ballSince) / 2.6e8f).coerceIn(0f, 1f) else 1f
                    val from = if (ballFrom >= 0) lay.key(ballFrom).topCenter else target; val ease = calmEase(hopK, 0f, 1f); val x = from.x + (target.x - from.x) * ease
                    val bounce = abs(sin(t * 4.5f)); val y = target.y - lay.rim * .5f - lay.keyW * (.35f * bounce + .5f * sin(hopK * PI.toFloat()) * (if (ballFrom >= 0 && ballFrom != next) 1f else 0f))
                    val br = lay.keyW * .15f; val sq = ((1f - bounce) * (1f - bounce) * .28f).let { if (hopK < 1f) 0f else it }
                    drawOval(Color.Black.copy(alpha = .22f * (1f - bounce * .5f)), Offset(target.x - br * (1.1f - .3f * bounce), target.y - lay.rim * .1f), Size(br * 2f * (1.1f - .3f * bounce), br * .5f))
                    animalPianoGlow(Offset(x, y), br * 2.4f, Color(0xFFFFE07A).copy(alpha = .45f))
                    val bw = br * (1f + sq); val bh = br * (1f - sq)
                    drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, Color(0xFFFFE07A), Color(0xFFFFA92E)), Offset(x - br * .3f, y - br * .3f), br * 1.4f), Offset(x - bw, y + br - bh * 2f), Size(bw * 2f, bh * 2f))
                    drawOval(Color.White.copy(alpha = .8f), Offset(x - bw * .55f, y + br - bh * 1.75f), Size(bw * .5f, bh * .3f)) }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            CalmHintCard(hint, false) { hint = null }
        }
    }
    }
    TotGrownUps(grown, store, game, endless, state.dailyModeActive, now.pace, onPace = { p -> now = TotPiano.new(1, true, Random.nextInt(1, 1_000_000), p, now.done, now.recent, now.voices); grown = false }, onClose = { grown = false }) {
        if (endless) {
            androidx.compose.material3.Text("Pick a song", color = Look.Ink, fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Black)
            for (row in TotPiano.Songs.indices.chunked(4)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (i in row) TotPictureButton(TotPiano.Songs[i].name, Modifier.weight(1f).height(56.dp), on = now.song == i && !now.free, onClick = { now = TotPiano.pick(now, i); grown = false; ballFrom = -1 }) { drawAnimalPianoPicture(TotPiano.Songs[i].picture, center, size.minDimension * .34f) }
            }
        }
    }
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.animalPianoDemo(t: Float, pressed: Int, next: Int, voicesUp: Boolean = false) {
    val lay = AnimalPianoLay(size)
    drawAnimalPianoStage(lay, t, false, if (pressed >= 0) lay.home(pressed).x else lay.stage.center.x, if (pressed >= 0) 1f else 0f, 0f)
    for (i in 0 until TotPiano.KEYS) { val hop = if (i == pressed) .3f else 0f; drawTotAnimal(TotPiano.Animals[i], lay.home(i) - Offset(0f, lay.animalSize * hop), lay.animalSize, if (i == pressed || voicesUp) 1 else 0) }
    if (pressed >= 0) drawAnimalPianoNote(lay.home(pressed) - Offset(-lay.keyW * .3f, lay.animalSize * (.8f + (t % 1f) * .5f)), lay.keyW * .16f, AnimalPianoKeys[pressed], 1f - (t % 1f))
    val p = lay.piano
    drawRoundRect(Color.Black.copy(alpha = .25f), p.topLeft + Offset(0f, lay.rim * .4f), p.size, CornerRadius(lay.rim * 1.2f))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFF06A62), Color(0xFFD2404A), Color(0xFFA82A34)), p.top, p.bottom), p.topLeft, p.size, CornerRadius(lay.rim * 1.2f))
    drawRoundRect(Color(0xFFFFC94A), p.topLeft + Offset(lay.rim * .22f, lay.rim * .22f), Size(p.width - lay.rim * .44f, p.height - lay.rim * .44f), CornerRadius(lay.rim), style = Stroke(lay.rim * .07f))
    for (i in 0 until TotPiano.KEYS) { val r = lay.key(i); val col = AnimalPianoKeys[i]; val sink = if (i == pressed) lay.rim * .3f else 0f
        drawRoundRect(lerp(col, Color.Black, .35f), Offset(r.left, r.top + lay.rim * .35f), r.size, CornerRadius(r.width * .16f))
        drawRoundRect(Brush.verticalGradient(listOf(lerp(col, Color.White, .35f), col), r.top + sink, r.bottom), Offset(r.left, r.top + sink), r.size, CornerRadius(r.width * .16f))
        if (i == next) drawRoundRect(Color.White, Offset(r.left - lay.rim * .1f, r.top - lay.rim * .1f), Size(r.width + lay.rim * .2f, r.height + lay.rim * .2f), CornerRadius(r.width * .2f), style = Stroke(lay.rim * (.2f + .08f * sin(t * 6f))))
        drawTotAnimal(TotPiano.Animals[i], Offset(r.center.x, r.bottom - r.width * .4f + sink), r.width * .48f, 0) }
    if (next >= 0) { val c = lay.key(next).topCenter - Offset(0f, lay.rim * .5f + lay.keyW * .35f * abs(sin(t * 4.5f))); drawCircle(Color(0xFFFFC23A), lay.keyW * .14f, c) }
}

internal val AnimalPianoCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val s = min(size.width, size.height) * .9f
    val o = Offset((size.width - s * 1.25f) / 2f, (size.height - s * .9f) / 2f)
    drawIntoPianoArea(o, Size(s * 1.25f, s * .9f)) { animalPianoDemo(.4f, 4, 2) }
}

private inline fun DrawScope.drawIntoPianoArea(o: Offset, area: Size, crossinline paint: DrawScope.() -> Unit) {
    val keep = drawContext.size; drawContext.transform.translate(o.x, o.y); drawContext.size = area; paint(); drawContext.size = keep; drawContext.transform.translate(-o.x, -o.y)
}

internal val AnimalPianoGuide = arcadeGuide(
    GuidePage("Tap a key", "Every key has an animal. Tap it and the animal pops up and sings.", 3f) { t, _ ->
        val k = ((t / .75f).toInt()) % TotPiano.KEYS; animalPianoDemo(t, k, -1)
        val lay = AnimalPianoLay(size); drawFinger(lay.key(k).center, lay.keyW * .5f, 1f, true)
    },
    GuidePage("Play a song", "The bouncing ball shows the next key. Tap it and the song goes on.", 3f) { t, _ ->
        val notes = TotPiano.Songs[2].notes; val i = (t / .5f).toInt().coerceAtMost(5); animalPianoDemo(t, if (t % .5f < .25f) notes[i] else -1, notes[(i + 1).coerceAtMost(notes.size - 1)])
    },
    GuidePage("Animal voices", "Tap the paw to hear the animals sing the tune in their own voices.", 3f) { t, _ -> animalPianoDemo(t, ((t / .4f).toInt()) % TotPiano.KEYS, -1, true) },
    GuidePage("Free play", "Tap Free play to make your own music. Grown-ups hold the lock for Endless songs.", 3f) { t, _ -> animalPianoDemo(t, listOf(0, 4, 2, 7, 5, 3)[((t / .5f).toInt()) % 6], -1) }
)
