package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochDay
import com.topgames.core.games.Futo
import com.topgames.core.games.FutoState
import com.topgames.core.games.Latin
import com.topgames.core.games.levelSeed
import com.topgames.ui.*
import kotlin.random.Random

// Greater Than: a Latin square on washi paper in a bamboo frame. Red lacquer signs say which neighbour is bigger.

@Composable
internal fun FutoGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<FutoState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.base.n in 4..9 && it.base.cells.size == it.base.n * it.base.n && it.signs.size == it.base.cells.size }
        PreparePuzzle(session, saved, {
            if (endless) Futo.new(level, Random.nextInt(1, Int.MAX_VALUE), true, prefs.number("grade", 1)) else if (state.dailyModeActive) Futo.new(level, currentEpochDay().toInt() * 59 + 103, grade = 2) else Futo.new(level, levelSeed(level, 103))
        }) { first ->
            LatinTable(game, state, store, prefs, endless, first, FutoRules, { now, kept -> AutoSaveGame(store, game.id, session, inProgress = kept) { now } }) { s, v, m -> FutoBoard(s, v, m) }
        }
    }
}

private val FutoRules = LatinRules<FutoState>(
    Futo.Grades, listOf(Color(0xFFE0483C), Color(0xFFFFC94D), Color(0xFF7DBE6B)),
    { it.base }, { s, b -> s.copy(base = b) }, { it.level }, { it.grade }, { it.done }, { it.points }, { s, d, p -> s.copy(done = d, points = p) },
    Futo::hint, Futo::allNotes, Futo::score, { g -> Futo.new(1, Random.nextInt(1, Int.MAX_VALUE), true, g) },
    { 1f }, { s, w, i -> FutoGeo(w, s.base.n).centre(i) }
)

private class FutoGeo(val w: Float, val n: Int) {
    val rim = w * .055f; val u = (w - 2 * rim) / (n + (n - 1) * GAP); val gp = u * GAP
    fun corner(i: Int) = Offset(rim + i % n * (u + gp), rim + i / n * (u + gp))
    fun centre(i: Int) = corner(i) + Offset(u / 2, u / 2)
    fun at(p: Offset): Int { val x = ((p.x - rim + gp / 2) / (u + gp)).toInt().coerceIn(0, n - 1); val y = ((p.y - rim + gp / 2) / (u + gp)).toInt().coerceIn(0, n - 1); return y * n + x }
    companion object { const val GAP = .42f }
}

private object FutoTone {
    val bed get() = if (Look.dark) listOf(Color(0xFF2B3326), Color(0xFF1C2219)) else listOf(Color(0xFFE9E2CC), Color(0xFFD8CFB2))
    val bamboo get() = if (Look.dark) listOf(Color(0xFF8C8A4A), Color(0xFF5E5C2C), Color(0xFF3A3818)) else listOf(Color(0xFFE6D98A), Color(0xFFC2AE52), Color(0xFF7E6E2A))
    val washi get() = if (Look.dark) listOf(Color(0xFF3B3A42), Color(0xFF302F37)) else listOf(Color(0xFFFFFDF6), Color(0xFFF4EEDF))
    val lacquer = listOf(Color(0xFFF2604F), Color(0xFFC62F28), Color(0xFF7E1A16))
    val ink get() = if (Look.dark) Color(0xFFF4EEE2) else Color(0xFF26222C)
    val pen get() = if (Look.dark) Color(0xFF9BC8FF) else Color(0xFF2A5BAE)
    val red = Color(0xFFD8434F)
}

/** The bamboo frame and the paper bed under the squares. Drawn once per size and colour. */
private fun DrawScope.futoFrame(n: Int) {
    val g = FutoGeo(size.width, n); val b = FutoTone.bamboo; val r = g.rim
    drawRoundRect(Color.Black.copy(alpha = .15f), Offset(0f, r * .3f), size, CornerRadius(r))
    drawRoundRect(Brush.verticalGradient(FutoTone.bed), Offset.Zero, size, CornerRadius(r))
    // Four bamboo poles with nodes, lashed at the corners.
    fun pole(a: Offset, z: Offset, vertical: Boolean) {
        val t = r * .78f
        if (vertical) drawRoundRect(Brush.horizontalGradient(b + b[1], a.x - t / 2, a.x + t / 2), Offset(a.x - t / 2, a.y), Size(t, z.y - a.y), CornerRadius(t / 2))
        else drawRoundRect(Brush.verticalGradient(b + b[1], a.y - t / 2, a.y + t / 2), Offset(a.x, a.y - t / 2), Size(z.x - a.x, t), CornerRadius(t / 2))
        val len = if (vertical) z.y - a.y else z.x - a.x; val nodes = (len / (r * 4.5f)).toInt().coerceAtLeast(2)
        for (k in 1 until nodes) { val p = if (vertical) Offset(a.x, a.y + len * k / nodes) else Offset(a.x + len * k / nodes, a.y)
            if (vertical) { drawLine(b[2], p - Offset(t / 2, 0f), p + Offset(t / 2, 0f), r * .08f); drawLine(b[0], p - Offset(t / 2, r * .07f), p + Offset(t / 2, -r * .07f), r * .04f) }
            else { drawLine(b[2], p - Offset(0f, t / 2), p + Offset(0f, t / 2), r * .08f); drawLine(b[0], p - Offset(r * .07f, t / 2), p + Offset(-r * .07f, t / 2), r * .04f) } }
        if (vertical) drawLine(Color.White.copy(alpha = .35f), Offset(a.x - t * .22f, a.y + r), Offset(a.x - t * .22f, z.y - r), r * .07f, StrokeCap.Round)
        else drawLine(Color.White.copy(alpha = .35f), Offset(a.x + r, a.y - t * .22f), Offset(z.x - r, a.y - t * .22f), r * .07f, StrokeCap.Round)
    }
    val h = r * .5f
    pole(Offset(h, h * .4f), Offset(size.width - h, h * .4f), false); pole(Offset(h, size.height - h * 1.0f), Offset(size.width - h, size.height - h * 1.0f), false)
    pole(Offset(h, h * .2f), Offset(h, size.height - h * .2f), true); pole(Offset(size.width - h, h * .2f), Offset(size.width - h, size.height - h * .2f), true)
    for (c in listOf(Offset(h, h * .6f), Offset(size.width - h, h * .6f), Offset(h, size.height - h), Offset(size.width - h, size.height - h))) {
        for (k in -1..1) drawLine(Color(0xFF6B4A2A), c + Offset(-r * .4f, k * r * .14f - r * .2f), c + Offset(r * .4f, k * r * .14f + r * .2f), r * .07f, StrokeCap.Round)
    }
}

/** One washi square: soft fibres, a shadow and a little lift. */
private fun DrawScope.futoTile(p: Offset, u: Float, lift: Float, tint: Color?, given: Boolean) {
    val w = FutoTone.washi; val r = CornerRadius(u * .14f)
    drawRoundRect(Color.Black.copy(alpha = .16f + .1f * lift), p + Offset(u * .02f, u * (.05f + .05f * lift)), Size(u, u), r)
    val q = p - Offset(0f, u * .08f * lift)
    drawRoundRect(Brush.verticalGradient(if (given) listOf(lerp(w[0], FutoTone.bamboo[0], .25f), lerp(w[1], FutoTone.bamboo[0], .3f)) else w, q.y, q.y + u), q, Size(u, u), r)
    if (tint != null) drawRoundRect(tint, q, Size(u, u), r)
    drawRoundRect(Color.White.copy(alpha = if (Look.dark) .08f else .7f), q + Offset(u * .03f, u * .03f), Size(u * .94f, u * .3f), CornerRadius(u * .1f))
}

/** A red lacquer chevron at [c] pointing at the smaller side: [dir] 0 points right (left is bigger), 1 down, 2 left, 3 up. */
internal fun DrawScope.futoSign(c: Offset, s: Float, dir: Int, alpha: Float = 1f, broken: Boolean = false, glow: Float = 0f) {
    val l = FutoTone.lacquer
    rotate(dir * 90f, c) {
        val p = Path().apply { moveTo(c.x - s * .32f, c.y - s * .42f); lineTo(c.x + s * .3f, c.y); lineTo(c.x - s * .32f, c.y + s * .42f) }
        if (glow > 0f) drawPath(p, Color(0xFFFFE08A).copy(alpha = glow * .7f), style = Stroke(s * .42f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(p, Color.Black.copy(alpha = .25f * alpha), style = Stroke(s * .22f, cap = StrokeCap.Round, join = StrokeJoin.Round)).let { }
        translate(0f, -s * .04f) {
            drawPath(p, (if (broken) Color(0xFF8A8A8A) else l[2]).copy(alpha = alpha), style = Stroke(s * .22f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(p, (if (broken) Color(0xFFBDBDBD) else l[1]).copy(alpha = alpha), style = Stroke(s * .16f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(p, Color.White.copy(alpha = .45f * alpha), style = Stroke(s * .04f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
private fun FutoBoard(s: FutoState, v: LatinView, modifier: Modifier) {
    val ink = rememberPuzzleInk(); val n = s.base.n; val dark = Look.dark
    key(dark, n) { Canvas(Modifier.fillMaxSize().drawWithCache { onDrawBehind { futoFrame(n) } }) { } }
    val broken = remember(s.base.cells, s.signs) { Futo.broken(s) }
    Canvas(modifier.semantics { contentDescription = futoSay(s, v.picked) }.pointerInput(n) {
        awaitEachGesture { val down = awaitFirstDown(); down.consume(); v.tap(FutoGeo(size.width.toFloat(), n).at(down.position))
            while (true) { val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; if (!c.pressed) break; c.consume() } }
    }) {
        val g = FutoGeo(size.width, n); val u = g.u; val deal = v.deal(); val h = v.hint; val p = v.picked; val b = s.base
        for (i in 0 until n * n) {
            val enter = smooth(deal, (i % n + i / n) * .03f, .4f + (i % n + i / n) * .03f); if (enter <= 0f) continue
            val tint = when { h != null && i in h.at -> Color(if (h.wrong) 0xFFFF9C9C else 0xFFFFD670).copy(alpha = .35f + .4f * v.glow()); h != null && i in h.because -> Color(0xFFFFE08A).copy(alpha = .3f)
                i == p -> FutoTone.pen.copy(alpha = .22f); p != null && (i / n == p / n || i % n == p % n) -> FutoTone.pen.copy(alpha = .07f); else -> null }
            translate(0f, (1f - enter) * -u * .5f) { futoTile(g.corner(i), u, v.lift(i), tint, Latin.fixed(b, i)) }
            if (i == p) drawRoundRect(FutoTone.pen.copy(alpha = .85f), g.corner(i) + Offset(u * .04f, u * .04f - u * .08f * v.lift(i)), Size(u * .92f, u * .92f), CornerRadius(u * .12f), style = Stroke(u * .05f))
        }
        // Signs between the squares.
        for (i in 0 until n * n) {
            val c = g.centre(i); val j = v.joy()
            when (Futo.right(s.signs, i)) { Futo.LESS -> futoSign(c + Offset(u / 2 + g.gp / 2, 0f), g.gp * 1.05f, 2, deal, (i to i + 1) in broken, if (j > 0f) kotlin.math.sin(j * 3.14f) else 0f); Futo.MORE -> futoSign(c + Offset(u / 2 + g.gp / 2, 0f), g.gp * 1.05f, 0, deal, (i + 1 to i) in broken, if (j > 0f) kotlin.math.sin(j * 3.14f) else 0f) }
            when (Futo.down(s.signs, i)) { Futo.LESS -> futoSign(c + Offset(0f, u / 2 + g.gp / 2), g.gp * 1.05f, 3, deal, (i to i + n) in broken, if (j > 0f) kotlin.math.sin(j * 3.14f) else 0f); Futo.MORE -> futoSign(c + Offset(0f, u / 2 + g.gp / 2), g.gp * 1.05f, 1, deal, (i + n to i) in broken, if (j > 0f) kotlin.math.sin(j * 3.14f) else 0f) }
        }
        for (i in 0 until n * n) {
            val raw = b.cells[i]; val value = Latin.value(raw); val c = g.centre(i) - Offset(0f, u * .08f * v.lift(i)); val shake = v.shake(i) * kotlin.math.sin(v.shake(i) * 30f) * u * .08f
            if (v.same != 0 && value == v.same) drawCircle(Color(0xFFFFD670).copy(alpha = .45f), u * .36f, c)
            if (value != 0) { val given = Latin.fixed(b, i); val k = v.pop(i); val px = u * .56f * (if (k < 1f) .7f + .3f * k else 1f)
                translate(shake, 0f) { with(ink) { word("$value", c + Offset(0f, u * .03f), px, when { i in v.wrong -> FutoTone.red; given -> FutoTone.ink; else -> FutoTone.pen }, if (given) FontWeight.Black else FontWeight.Bold) } } }
            else if (raw != 0) { val notes = Latin.notes(raw); val struck = h?.strike?.get(i) ?: 0; val per = if (n <= 4) 2 else 3
                for (d in 0 until n) if (notes and (1 shl d) != 0) { val at = g.corner(i) + Offset(u * (.2f + (.6f / (per - 1)) * (d % per)), u * (.22f + .28f * (d / per)))
                    with(ink) { word("${d + 1}", at, u * .2f, if (struck and (1 shl d) != 0) FutoTone.red else FutoTone.ink.copy(alpha = .7f), FontWeight.Bold) } } }
            if (h != null && h.put != 0 && i in h.at && value == 0) with(ink) { word("${h.put}", c, u * .5f, FutoTone.pen.copy(alpha = .3f + .4f * v.glow()), FontWeight.Bold) }
        }
    }
}

private fun futoSay(s: FutoState, picked: Int?): String {
    val n = s.base.n; val free = s.base.cells.count { Latin.value(it) == 0 }
    val here = picked?.let { i -> val v = Latin.value(s.base.cells[i]); " Row ${i / n + 1}, column ${i % n + 1}: ${if (v == 0) "free" else "$v"}." } ?: ""
    return "Greater Than board, $n by $n, $free squares free.$here"
}

// ==================== COVER AND GUIDE ====================

/** A small board for pictures: [values] 0 for empty, signs as in the game. */
private fun DrawScope.futoMini(n: Int, values: List<Int>, signs: List<Int>, box: Size, o: Offset, ink: PuzzleInk, glowAt: Set<Int> = emptySet(), glow: Float = 0f, signGlow: Set<Int> = emptySet()) = translate(o.x, o.y) {
    val old = drawContext.size; drawContext.size = box; futoFrame(n); drawContext.size = old
    val g = FutoGeo(box.width, n); val u = g.u
    for (i in 0 until n * n) futoTile(g.corner(i), u, 0f, if (i in glowAt) Color(0xFFFFD670).copy(alpha = .3f + .4f * glow) else null, false)
    for (i in 0 until n * n) { val c = g.centre(i); val gl = if (i in signGlow) glow else 0f
        when (Futo.right(signs, i)) { Futo.LESS -> futoSign(c + Offset(u / 2 + g.gp / 2, 0f), g.gp * 1.05f, 2, glow = gl); Futo.MORE -> futoSign(c + Offset(u / 2 + g.gp / 2, 0f), g.gp * 1.05f, 0, glow = gl) }
        when (Futo.down(signs, i)) { Futo.LESS -> futoSign(c + Offset(0f, u / 2 + g.gp / 2), g.gp * 1.05f, 3, glow = gl); Futo.MORE -> futoSign(c + Offset(0f, u / 2 + g.gp / 2), g.gp * 1.05f, 1, glow = gl) } }
    for (i in 0 until n * n) if (values[i] != 0) with(ink) { word("${values[i]}", g.centre(i) + Offset(0f, u * .03f), u * .56f, FutoTone.ink, FontWeight.Black) }
}
private fun DrawScope.futoBox(): Pair<Size, Offset> { val w = minOf(size.width * .7f, size.height * .66f); return Size(w, w) to Offset((size.width - w) / 2, size.height * .06f + (size.height * .66f - w) / 2) }
private fun DrawScope.futoCaption(ink: PuzzleInk, text: String) { val c = Offset(size.width / 2, size.height * .88f); drawRoundRect(Look.Cream, c - Offset(size.width * .34f, size.height * .06f), Size(size.width * .68f, size.height * .12f), CornerRadius(size.height * .06f)); with(ink) { word(text, c, size.height * .055f, Look.Ink, FontWeight.Black) } }

// 4 by 4: 1 2 3 4 / 3 4 1 2 / 4 1 2 3 / 2 3 4 1, with a few signs.
private val FutoMiniAnswer = listOf(1, 2, 3, 4, 3, 4, 1, 2, 4, 1, 2, 3, 2, 3, 4, 1)
private val FutoMiniSigns = List(16) { i -> var s = 0; if (i in setOf(0, 5, 10, 13)) s = s or (if (FutoMiniAnswer[i] < FutoMiniAnswer[i + 1]) Futo.LESS else Futo.MORE); if (i in setOf(1, 6, 8, 3)) s = s or ((if (FutoMiniAnswer[i] < FutoMiniAnswer[i + 4]) Futo.LESS else Futo.MORE) shl 2); s }

internal val FutoCover: DrawScope.(TextMeasurer) -> Unit = { m ->
    val w = minOf(size.width, size.height) * .86f; futoMini(4, FutoMiniAnswer.mapIndexed { i, x -> if (i in setOf(0, 5, 7, 10, 15)) x else 0 }, FutoMiniSigns, Size(w, w), Offset((size.width - w) / 2, (size.height - w) / 2), PuzzleInk(m))
}

internal val FutoGuide = listOf(
    GuidePage("Each number once", "Fill the grid so every row and column holds each number once.", 3.6f) { t, m ->
        val (box, o) = futoBox(); val shown = (smooth(t, .2f, 2.6f) * 4).toInt(); futoMini(4, FutoMiniAnswer.mapIndexed { i, x -> if (i < 4 && i < shown || i in setOf(5, 10, 15)) x else 0 }, List(16) { 0 }, box, o, PuzzleInk(m), glowAt = (0 until 4).toSet(), glow = .5f)
        futoCaption(PuzzleInk(m), "1 to 4 in every row")
    },
    GuidePage("Follow the signs", "The sign between two squares points at the smaller one, like the < and > of sums.", 3.6f) { t, m ->
        val (box, o) = futoBox(); futoMini(4, FutoMiniAnswer.mapIndexed { i, x -> if (i == 0 || i == 1 && t > 1.6f) x else 0 }, FutoMiniSigns, box, o, PuzzleInk(m), glowAt = setOf(0, 1), glow = .5f + .5f * kotlin.math.sin(t * 3f), signGlow = setOf(0))
        futoCaption(PuzzleInk(m), "1 < 2")
    },
    GuidePage("Notes and hints", "Switch on Notes to pencil in ideas. A hint shows the next step and says why.", 3.6f) { t, m ->
        val (box, o) = futoBox(); futoMini(4, FutoMiniAnswer.mapIndexed { i, x -> if (i in setOf(0, 5, 7, 10, 15)) x else 0 }, FutoMiniSigns, box, o, PuzzleInk(m), glowAt = setOf(6), glow = .5f + .5f * kotlin.math.sin(t * 3f))
        futoCaption(PuzzleInk(m), "only 1 fits here")
    },
    GuidePage("Bigger grids ahead", "Grids grow from 4 by 4 to 9 by 9, with fewer numbers and signs to help.", 3.6f) { t, m ->
        val (box, o) = futoBox(); futoMini(4, FutoMiniAnswer, FutoMiniSigns, box, o, PuzzleInk(m), signGlow = (0 until 16).toSet(), glow = kotlin.math.sin(smooth(t, .3f, 2f) * 3.14f))
        val c = Offset(size.width / 2, size.height * .88f); drawRoundRect(Look.Cream, c - Offset(size.width * .22f, size.height * .06f), Size(size.width * .44f, size.height * .12f), CornerRadius(size.height * .06f))
        val lit = (smooth(t, .4f, 2.2f) * 3.4f).toInt(); for (i in 0..2) logic4ParStar(Offset(size.width * (.38f + .12f * i), size.height * .88f), size.height * .05f, i < lit)
    }
)
