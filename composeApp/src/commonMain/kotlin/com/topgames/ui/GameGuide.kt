package com.topgames.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.GameId
import com.topgames.core.SugarPopEngine
import com.topgames.core.VaultGame
import com.topgames.ui.games.Rebuilts
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/** One thing to learn: a moving picture, a short title and one sentence. [loop] is the length of the picture in seconds. */
internal class GuidePage(val title: String, val text: String, val loop: Float, val draw: DrawScope.(t: Float, ink: TextMeasurer) -> Unit)

/** Games that teach with moving pictures. Other games show their steps in words. */
internal fun guideFor(gameId: String): List<GuidePage>? = when (gameId) {
    GameId.GEM_CRUSH.id -> SugarGuide
    "european_roulette" -> RouletteGuide
    GameId.BLOCK_CLEAR.id -> BlockClearGuide
    else -> Rebuilts[gameId]?.guide
}

@Composable
internal fun GameGuide(game: VaultGame, firstTime: Boolean, onClose: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color(0xFF1C0F26).copy(alpha = .62f))
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } },
        contentAlignment = Alignment.Center
    ) {
        val pages = guideFor(game.id)
        LookCard(Modifier.safeDrawingPadding().padding(16.dp).widthIn(max = 440.dp).fillMaxWidth(), radius = 32.dp) {
            if (pages != null) PictureGuide(game.id, pages, firstTime, onClose) else StepGuide(game, firstTime, onClose)
        }
    }
}

@Composable
private fun PictureGuide(gameId: String, pages: List<GuidePage>, firstTime: Boolean, onClose: () -> Unit) {
    val pager = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()
    val ink = rememberTextMeasurer(); val scene = remember(gameId, Look.dark) { Scene.forGame(gameId, "own", Look.dark) }
    HorizontalPager(pager, beyondViewportPageCount = 0) { i ->
        val page = pages[i]
        var t by remember { mutableStateOf(0f) }
        LaunchedEffect(Unit) {
            val start = withFrameNanos { it }
            while (true) withFrameNanos { t = ((it - start) / 1e9f) % page.loop }
        }
        Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(
                Modifier.padding(12.dp).fillMaxWidth().aspectRatio(1.28f).clip(RoundedCornerShape(24.dp)).worldPicture(scene)
                    .semantics { contentDescription = "Moving picture: ${page.title}" }
            ) { page.draw(this, t, ink) }
            Text(page.title, Modifier.padding(horizontal = 24.dp), fontSize = 24.sp, lineHeight = 29.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
            Text(
                page.text, Modifier.padding(start = 24.dp, end = 24.dp, top = 6.dp), fontSize = 16.sp, lineHeight = 23.sp,
                color = Look.InkSoft, textAlign = TextAlign.Center, minLines = 2
            )
        }
    }
    val last = pager.currentPage == pages.lastIndex
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally)) {
        pages.indices.forEach { i -> Box(Modifier.size(if (i == pager.currentPage) 22.dp else 8.dp, 8.dp).clip(CircleShape).background(if (i == pager.currentPage) Look.Plum else Look.InkSoft.copy(alpha = .35f))) }
    }
    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton({ if (pager.currentPage == 0) onClose() else scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }, Modifier.height(54.dp).width(96.dp)) {
            Text(if (pager.currentPage > 0) "Back" else if (firstTime) "Skip" else "Close", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Look.Accent)
        }
        Spacer(Modifier.width(8.dp))
        LookButton(if (!last) "Next" else if (firstTime) "Play" else "Back to the game", Modifier.weight(1f)) {
            if (last) onClose() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
        }
    }
}

/** For games whose moving pictures aren't drawn yet: the cover and big numbered steps. */
@Composable
private fun StepGuide(game: VaultGame, firstTime: Boolean, onClose: () -> Unit) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
        GameCover(game, Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(22.dp)))
        Text("How to play ${game.title}", Modifier.padding(top = 16.dp, start = 6.dp, end = 6.dp), fontSize = 23.sp, lineHeight = 28.sp, fontWeight = FontWeight.Black)
        game.howToPlay.forEachIndexed { i, step ->
            Row(Modifier.padding(top = 14.dp, start = 6.dp, end = 6.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.size(34.dp).clip(CircleShape).background(Look.Plum), contentAlignment = Alignment.Center) {
                    Text("${i + 1}", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black)
                }
                Text(step, Modifier.weight(1f).padding(top = 5.dp), fontSize = 16.sp, lineHeight = 23.sp)
            }
        }
        LookButton(if (firstTime) "Play" else "Back to the game", Modifier.fillMaxWidth().padding(top = 20.dp), onClick = onClose)
    }
}

// ==================== SUGAR POP ====================

private const val GAP = -1

/** A tiny board that plays one real move on a loop: press, swap, pop, drop, and optionally a rocket firing. */
private class MiniMove(val cols: Int, start: List<Int>, val a: Int, val z: Int, popped: Set<Int>, val special: Int = 0, val fire: Boolean = false) {
    val rows = start.size / cols
    class Piece(val id: Int, val type: Int, val special: Int)
    class Stage(val before: List<Piece>, val popped: Set<Int>, val after: List<Piece>, val from: Map<Int, Int>)

    private var next = 0
    val first = start.map { Piece(next++, it, 0) }
    private val swapped = first.toMutableList().also { val p = it[a]; it[a] = it[z]; it[z] = p }
    val pop = drop(swapped, popped, if (special != 0) z else GAP)
    val blast = if (fire) pop.after.indexOfFirst { it.special != 0 }.let { at -> drop(pop.after, (0 until cols).map { at / cols * cols + it }.toSet(), GAP) } else null
    val fireRow = pop.after.indexOfFirst { it.special != 0 } / cols

    private fun drop(board: List<Piece>, gone: Set<Int>, keepAt: Int): Stage {
        val out = arrayOfNulls<Piece>(board.size); val from = HashMap<Int, Int>()
        for (c in 0 until cols) {
            var write = rows - 1
            for (r in rows - 1 downTo 0) {
                val i = r * cols + c
                val p = if (i == keepAt) Piece(next++, board[i].type, special) else if (i in gone) continue else board[i]
                out[write * cols + c] = p; if (write != r) from[p.id] = r
                write--
            }
            var up = -1
            for (r in write downTo 0) { val p = Piece(next++, (c * 2 + r * 3 + next) % 6, 0); out[r * cols + c] = p; from[p.id] = up-- }
        }
        return Stage(board, gone, out.map { it!! }, from)
    }

    fun draw(scope: DrawScope, t: Float) = with(scope) {
        val cell = minOf(size.width * .90f / cols, size.height * .86f / rows)
        val o = Offset((size.width - cell * cols) / 2, (size.height - cell * rows) / 2)
        val pad = cell * .10f
        drawRoundRect(Color(0xFF2A1844).copy(alpha = .82f), o - Offset(pad, pad), Size(cell * cols + pad * 2, cell * rows + pad * 2), CornerRadius(cell * .28f))
        for (i in first.indices) drawRoundRect(Color.White.copy(alpha = .07f), o + Offset((i % cols + .03f) * cell, (i / cols + .03f) * cell), Size(cell * .94f, cell * .94f), CornerRadius(cell * .2f))
        fun span(from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)
        fun ease(k: Float) = k * k * (3 - 2 * k)
        fun piece(p: Piece, x: Float, y: Float, k: Float = 1f, alpha: Float = 1f) {
            if (k > .02f && alpha > .02f) drawSweet(p.type, p.special, o + Offset((x + .5f) * cell, (y + .5f) * cell), cell * k)
        }
        fun fall(s: Stage, start: Float) = clipRect(o.x - pad, o.y - pad * .5f, o.x + cell * cols + pad, o.y + cell * rows + pad) {
            s.after.forEachIndexed { i, p ->
                val r = i / cols; val was = s.from[p.id] ?: r; val k = span(start, start + .16f + .10f * (r - was)); val grow = if (p.special != 0 && s === pop) 1f + .35f * sin(span(start, start + .35f) * PI.toFloat()) else 1f
                piece(p, (i % cols).toFloat(), was + (r - was) * k * k, grow)
            }
        }
        fun popOut(s: Stage, k: Float) = s.before.forEachIndexed { i, p ->
            if (i in s.popped) { if (!(s === pop && special != 0 && i == z)) piece(p, (i % cols).toFloat(), (i / cols).toFloat(), if (k < .3f) 1f + k * .6f else 1.18f * (1f - (k - .3f) / .7f)) else piece(p, (i % cols).toFloat(), (i / cols).toFloat()) }
            else piece(p, (i % cols).toFloat(), (i / cols).toFloat())
        }
        val sw = ease(span(.75f, 1.05f))
        when {
            t < 1.15f -> first.forEachIndexed { i, p ->
                val to = if (i == a) z else if (i == z) a else i
                piece(p, i % cols + (to % cols - i % cols) * sw, i / cols + (to / cols - i / cols) * sw, if (i == a) 1f + .12f * span(.45f, .65f) * (1f - span(1.0f, 1.12f)) else 1f)
            }
            t < 1.42f -> popOut(pop, span(1.15f, 1.42f))
            blast == null || t < 2.60f -> fall(pop, 1.42f)
            t < 2.95f -> {
                val k = span(2.60f, 2.95f)
                popOut(blast, k)
                val y = o.y + (fireRow + .5f) * cell; val half = cell * cols / 2 * (k * 1.8f).coerceAtMost(1f); val fade = (1.25f - k * 1.25f).coerceIn(0f, 1f); val cx = size.width / 2
                drawLine(Color(0xFFFFE08A), Offset(cx - half, y), Offset(cx + half, y), cell * .55f * fade, StrokeCap.Round, alpha = fade * .75f)
                drawLine(Color.White, Offset(cx - half, y), Offset(cx + half, y), cell * .18f * fade, StrokeCap.Round, alpha = fade)
            }
            else -> fall(blast, 2.95f)
        }
        // The finger: comes in, presses, drags, lifts.
        val show = span(.15f, .40f) * (1f - span(1.10f, 1.30f))
        if (show > 0f) {
            val x = a % cols + (z % cols - a % cols) * sw; val y = a / cols + (z / cols - a / cols) * sw
            drawFinger(o + Offset((x + .62f) * cell, (y + .70f + .5f * (1f - span(.15f, .42f))) * cell), cell * .62f, show, pressed = t > .45f && t < 1.1f)
        }
    }
}

internal fun DrawScope.drawFinger(tip: Offset, s: Float, alpha: Float, pressed: Boolean) {
    if (pressed) drawCircle(Color.White.copy(alpha = .45f * alpha), s * .52f, tip, style = Stroke(s * .09f))
    val w = s * .50f
    val skin = Brush.horizontalGradient(listOf(Color(0xFFFFE3CB), Color(0xFFF5BE9A)), tip.x - w / 2, tip.x + w / 2)
    drawRoundRect(Color(0xFF4A2340), Offset(tip.x - w / 2 - s * .05f, tip.y - s * .18f - s * .05f), Size(w + s * .10f, s * 1.55f), CornerRadius(w * .55f), alpha = alpha * .85f)
    drawRoundRect(skin, Offset(tip.x - w / 2, tip.y - s * .18f), Size(w, s * 1.45f), CornerRadius(w * .5f), alpha = alpha)
    drawRoundRect(Color.White, Offset(tip.x - w * .27f, tip.y - s * .10f), Size(w * .54f, s * .30f), CornerRadius(w * .24f), alpha = alpha * .65f)
}

private val ThreeInARow = MiniMove(5, listOf(4, 1, 3, 5, 2, 2, 0, 5, 0, 1, 3, 4, 0, 1, 5), 12, 7, setOf(6, 7, 8))
private val FourInARow = MiniMove(5, listOf(4, 1, 3, 5, 2, 0, 0, 5, 0, 1, 3, 4, 0, 1, 5), 12, 7, setOf(5, 6, 7, 8), SugarPopEngine.ROW, fire = true)

private fun DrawScope.drawRecipes(t: Float) {
    val u = minOf(size.width / 7.4f, size.height / 5.6f)
    fun k(from: Float) = ((t - from) / .30f).coerceIn(0f, 1f).let { it + .35f * sin(it * PI.toFloat()) * (1f - it) }
    fun row(y: Float, cells: List<Pair<Float, Float>>, type: Int, result: Int, resultType: Int, start: Float) {
        val tall = cells.maxOf { it.second } + 1f
        drawRoundRect(Color(0xFF2A1844).copy(alpha = .80f), Offset(size.width / 2 - u * 3.5f, y - tall * u * .5f - u * .12f), Size(u * 7f, tall * u + u * .24f), CornerRadius(u * .35f))
        val x0 = size.width / 2 - u * 3.3f + (if (cells.maxOf { it.first } < 3f) u else 0f)
        cells.forEachIndexed { i, (cx, cy) ->
            val hop = sin(((t - start - i * .09f) / .28f).coerceIn(0f, 1f) * PI.toFloat()) * .12f
            drawSweet(type, 0, Offset(x0 + (cx + .5f) * u, y + (cy + .5f - tall / 2 - hop) * u), u)
        }
        val ex = size.width / 2 + u * 2.05f
        for (dy in floatArrayOf(-.09f, .09f)) drawLine(Color.White, Offset(ex - u * .16f, y + dy * u), Offset(ex + u * .16f, y + dy * u), u * .075f, StrokeCap.Round)
        val g = k(start + .75f)
        if (g > .02f) drawSweet(resultType, result, Offset(size.width / 2 + u * 2.9f, y), u * 1.15f * g)
    }
    row(size.height * .33f, listOf(0f to 0f, 0f to 1f, 0f to 2f, 1f to 2f, 2f to 2f), 4, SugarPopEngine.BOMB, 4, .25f)
    row(size.height * .81f, listOf(0f to 0f, 1f to 0f, 2f to 0f, 3f to 0f, 4f to 0f), 2, SugarPopEngine.RAINBOW, 2, 1.45f)
}

private fun DrawScope.drawGoals(t: Float, ink: TextMeasurer) {
    val k = (t / 2.6f).coerceIn(0f, 1f); val w = size.width * .86f; val h = size.height * .36f; val x = (size.width - w) / 2
    fun words(s: String, c: Offset, sp: Float, color: Color) {
        val m = ink.measure(s, TextStyle(fontSize = (sp * size.width / density / 340f).sp / fontScale, fontWeight = FontWeight.Black, color = color))
        drawText(m, topLeft = c - Offset(m.size.width / 2f, m.size.height / 2f))
    }
    val y = size.height * .12f
    drawRoundRect(Look.Cream, Offset(x, y), Size(w, h), CornerRadius(h * .26f))
    val s = h * .62f
    val left = listOf(0 to (6 - (k * 7).toInt()).coerceAtLeast(0), 3 to (8 - (k * 9).toInt()).coerceAtLeast(0))
    left.forEachIndexed { i, (type, n) ->
        val cx = x + w * (.12f + i * .30f)
        drawSweet(type, 0, Offset(cx, y + h / 2), s)
        if (n > 0) words("$n", Offset(cx + s * .78f, y + h / 2), 25f, Look.Ink) else {
            val c = Offset(cx + s * .78f, y + h / 2); val q = s * .17f
            drawLine(Look.Leaf, c + Offset(-q, 0f), c + Offset(-q * .2f, q * .8f), q * .5f, StrokeCap.Round)
            drawLine(Look.Leaf, c + Offset(-q * .2f, q * .8f), c + Offset(q * 1.2f, -q), q * .5f, StrokeCap.Round)
        }
    }
    val m = h * .76f; val mx = x + w - m - h * .12f
    drawRoundRect(Look.Plum, Offset(mx, y + (h - m) / 2), Size(m, m), CornerRadius(m * .26f))
    words("${12 - (k * 9).toInt()}", Offset(mx + m / 2, y + h * .42f), 27f, Color.White)
    words("moves", Offset(mx + m / 2, y + h * .68f), 12f, Color.White)
    // Stars arrive once both orders are done.
    for (i in 0..2) {
        val c = Offset(size.width / 2 + (i - 1) * size.width * .21f, size.height * .75f); val r = size.width * .078f
        drawCookieStar(c, r, 0f, false)
        val g = ((t - 2.6f - i * .22f) / .26f).coerceIn(0f, 1f)
        if (g > 0f) drawCookieStar(c, r * (g + .4f * sin(g * PI.toFloat()) * (1f - g)), (1f - g) * -40f, true)
    }
}

private val SugarGuide = listOf(
    GuidePage("Swap two neighbours", "Line up three of the same sweet and they pop. Drag a sweet, or tap it and then tap the one next to it.", 2.9f) { t, _ -> ThreeInARow.draw(this, t) },
    GuidePage("Four makes a rocket", "Match the rocket again and it clears a whole line.", 4.3f) { t, _ -> FourInARow.draw(this, t) },
    GuidePage("Five is even better", "A corner makes a bomb. A straight five makes a rainbow: swap it with any sweet to clear that colour.", 4.2f) { t, _ -> drawRecipes(t) },
    GuidePage("Reach the goal in time", "The goal is at the top. Spare moves turn into rockets and earn more stars. For no limit at all, tap Endless.", 5.0f) { t, ink -> drawGoals(t, ink) }
)
