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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.topgames.core.games.Latin
import com.topgames.core.games.Skyline
import com.topgames.core.games.SkylineState
import com.topgames.core.games.levelSeed
import com.topgames.ui.*
import kotlin.random.Random

// Skyline: a tiny city seen from above. Each number you write puts up a building that tall; the street signs say how many show.

@Composable
internal fun SkylineGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<SkylineState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.base.n in 4..7 && it.base.cells.size == it.base.n * it.base.n && it.clues.size == 4 * it.base.n }
        PreparePuzzle(session, saved, {
            if (endless) Skyline.new(level, Random.nextInt(1, Int.MAX_VALUE), true, prefs.number("grade", 1)) else if (state.dailyModeActive) Skyline.new(level, currentEpochDay().toInt() * 61 + 107, grade = 2) else Skyline.new(level, levelSeed(level, 107))
        }) { first ->
            LatinTable(game, state, store, prefs, endless, first, SkylineRules, { now, kept -> AutoSaveGame(store, game.id, session, inProgress = kept) { now } }) { s, v, m -> SkylineBoard(s, v, m) }
        }
    }
}

private val SkylineRules = LatinRules<SkylineState>(
    Skyline.Grades, listOf(Color(0xFFFFC94D), Color(0xFF7FD3FF), Color(0xFFFF8FB1)),
    { it.base }, { s, b -> s.copy(base = b) }, { it.level }, { it.grade }, { it.done }, { it.points }, { s, d, p -> s.copy(done = d, points = p) },
    Skyline::hint, Skyline::allNotes, Skyline::score, { g -> Skyline.new(1, Random.nextInt(1, Int.MAX_VALUE), true, g) },
    { 1f }, { s, w, i -> SkylineGeo(w, s.base.n).centre(i) }
)

private class SkylineGeo(val w: Float, val n: Int) {
    val u = w / (n + 2 * MARGIN + 2 * RIM); val o = Offset((MARGIN + RIM) * u, (MARGIN + RIM) * u)
    fun corner(i: Int) = o + Offset(i % n * u, i / n * u)
    fun centre(i: Int) = corner(i) + Offset(u / 2, u / 2)
    fun at(p: Offset): Int = ((p.y - o.y) / u).toInt().coerceIn(0, n - 1) * n + ((p.x - o.x) / u).toInt().coerceIn(0, n - 1)
    /** Where clue [k] stands, just outside the grid. */
    fun clue(k: Int): Offset { val j = k % n; val d = u * (MARGIN * .55f + .02f)
        return when (k / n) { 0 -> Offset(o.x + (j + .5f) * u, o.y - d); 1 -> Offset(o.x + n * u + d, o.y + (j + .5f) * u); 2 -> Offset(o.x + (j + .5f) * u, o.y + n * u + d); else -> Offset(o.x - d, o.y + (j + .5f) * u) } }
    companion object { const val MARGIN = .95f; const val RIM = .12f }
}

private object SkylineTone {
    val park get() = if (Look.dark) listOf(Color(0xFF223047), Color(0xFF151F31)) else listOf(Color(0xFFBFE6B5), Color(0xFF9ED39A))
    val road get() = if (Look.dark) Color(0xFF2E3440) else Color(0xFF6E7684)
    val block get() = if (Look.dark) Color(0xFF3A4252) else Color(0xFFD9D6CF)
    val towers get() = if (Look.dark) listOf(Color(0xFF5B6B8C), Color(0xFF6E5B8C), Color(0xFF4F7F86), Color(0xFF8C6A5B), Color(0xFF5B7F5E), Color(0xFF7C5B6E), Color(0xFF66708A))
        else listOf(Color(0xFFF2B8A2), Color(0xFFA9C8F0), Color(0xFFF5D58A), Color(0xFFB9DDB0), Color(0xFFD6B8E8), Color(0xFF9ED8D8), Color(0xFFF0A8BE))
    val ink get() = if (Look.dark) Color(0xFFF4F1EA) else Color(0xFF26222C)
    val pen get() = if (Look.dark) Color(0xFF9BC8FF) else Color(0xFF1F4F9E)
    val sign = Color(0xFF1F7A5A); val signHappy = Color(0xFFE2A93B); val red = Color(0xFFD8434F)
}

/** The park the city stands in, the roads and the empty plots. Drawn once per size and colour. */
private fun DrawScope.skylineGround(n: Int) {
    val g = SkylineGeo(size.width, n); val u = g.u; val p = SkylineTone.park
    drawRoundRect(Color.Black.copy(alpha = .14f), Offset(0f, u * .1f), size, CornerRadius(u * .5f))
    drawRoundRect(Brush.verticalGradient(p), Offset.Zero, size, CornerRadius(u * .5f))
    val rnd = Random(n); for (k in 0 until 26) { val c = Offset(rnd.nextFloat() * size.width, rnd.nextFloat() * size.height); if (c.x in g.o.x - u * .2f..g.o.x + n * u + u * .2f && c.y in g.o.y - u * .2f..g.o.y + n * u + u * .2f) continue
        drawCircle(Color.Black.copy(alpha = .12f), u * .16f, c + Offset(u * .04f, u * .06f)); drawCircle(lerp(p[1], Color(0xFF2E6B3A), .45f), u * .15f, c); drawCircle(Color.White.copy(alpha = .18f), u * .06f, c - Offset(u * .05f, u * .05f)) }
    val road = SkylineTone.road; val pad = u * .12f
    drawRoundRect(road, g.o - Offset(pad, pad), Size(n * u + 2 * pad, n * u + 2 * pad), CornerRadius(u * .18f))
    for (q in 1 until n) { drawLine(Color.White.copy(alpha = .35f), g.o + Offset(q * u, u * .1f), g.o + Offset(q * u, n * u - u * .1f), u * .012f); drawLine(Color.White.copy(alpha = .35f), g.o + Offset(u * .1f, q * u), g.o + Offset(n * u - u * .1f, q * u), u * .012f) }
    for (i in 0 until n * n) drawRoundRect(SkylineTone.block, g.corner(i) + Offset(u * .07f, u * .07f), Size(u * .86f, u * .86f), CornerRadius(u * .1f))
}

/** A building on plot [p] of side [u], [floors] tall out of [n], grown by [k]. Front face, side face, windows and a roof with its number. */
internal fun DrawScope.skylineTower(p: Offset, u: Float, floors: Int, n: Int, k: Float, colour: Color, lit: Boolean, roofTint: Color? = null) {
    val s = u * .74f; val x0 = p.x + (u - s) / 2; val y0 = p.y + (u - s) / 2 + u * .04f; val hgt = floors * u * (.4f / n.coerceAtLeast(4)) * k; val dx = hgt * .12f
    drawRect(Color.Black.copy(alpha = .22f), Offset(x0 + u * .02f, y0 + u * .04f), Size(s + dx, s))
    val front = Path().apply { moveTo(x0, y0 + s); lineTo(x0 + s, y0 + s); lineTo(x0 + s + dx, y0 + s - hgt); lineTo(x0 + dx, y0 + s - hgt); close() }
    val side = Path().apply { moveTo(x0 + s, y0 + s); lineTo(x0 + s, y0); lineTo(x0 + s + dx, y0 - hgt); lineTo(x0 + s + dx, y0 + s - hgt); close() }
    drawPath(front, lerp(colour, Color.Black, .22f)); drawPath(side, lerp(colour, Color.Black, .38f))
    // Windows on the front face, a row for each floor.
    if (hgt > u * .05f) { val rows = floors; val fh = hgt / rows
        for (r in 0 until rows) for (c in 0 until 3) { val t = (r + .5f) / rows; val wx = x0 + dx * (1f - t) + s * (.18f + c * .26f); val wy = y0 + s - hgt * (1f - t) - fh * .5f + fh * .5f
            drawRect(if (lit && (r * 3 + c + floors) % 4 != 0) Color(0xFFFFE08A) else Color.White.copy(alpha = if (Look.dark) .12f else .45f), Offset(wx, wy - fh * .3f), Size(s * .14f, fh * .5f)) } }
    val roof = Offset(x0 + dx, y0 - hgt)
    drawRect(Brush.linearGradient(listOf(lerp(colour, Color.White, .35f), colour), roof, roof + Offset(s, s)), roof, Size(s, s))
    if (roofTint != null) drawRect(roofTint, roof, Size(s, s))
    drawRect(lerp(colour, Color.Black, .3f), roof, Size(s, s), style = Stroke(u * .02f))
    drawRect(Color.White.copy(alpha = .25f), roof + Offset(s * .08f, s * .08f), Size(s * .84f, s * .12f))
}

/** The roof's middle for a building of [floors] on plot [p], where its number goes. */
private fun skylineRoof(p: Offset, u: Float, floors: Int, n: Int, k: Float): Offset { val s = u * .74f; val hgt = floors * u * (.4f / n.coerceAtLeast(4)) * k; return Offset(p.x + (u - s) / 2 + hgt * .12f + s / 2, p.y + (u - s) / 2 + u * .04f - hgt + s / 2) }

/** A street sign with a clue: green, gold when its line is right, red when it is broken. */
private fun DrawScope.skylineSign(c: Offset, u: Float, clue: Int, side: Int, ink: PuzzleInk, state: Int, glow: Float = 0f) {
    val w = u * .5f; val h = u * .44f; val col = when (state) { 1 -> SkylineTone.signHappy; 2 -> SkylineTone.red; else -> SkylineTone.sign }
    if (glow > 0f) drawRoundRect(Color(0xFFFFE08A).copy(alpha = glow * .7f), c - Offset(w * .7f, h * .75f), Size(w * 1.4f, h * 1.5f), CornerRadius(h * .5f))
    drawRoundRect(Color.Black.copy(alpha = .25f), c - Offset(w / 2, h / 2) + Offset(0f, u * .03f), Size(w, h), CornerRadius(h * .25f))
    drawRoundRect(col, c - Offset(w / 2, h / 2), Size(w, h), CornerRadius(h * .25f))
    drawRoundRect(Color.White.copy(alpha = .85f), c - Offset(w / 2 - u * .025f, h / 2 - u * .025f), Size(w - u * .05f, h - u * .05f), CornerRadius(h * .2f), style = Stroke(u * .018f))
    with(ink) { word("$clue", c, h * .62f, Color.White, FontWeight.Black) }
    // A small arrow pointing into the city.
    val dir = when (side) { 0 -> Offset(0f, 1f); 1 -> Offset(-1f, 0f); 2 -> Offset(0f, -1f); else -> Offset(1f, 0f) }; val tip = c + dir * (h * .5f + u * .14f); val back = c + dir * (h * .5f + u * .03f); val perp = Offset(-dir.y, dir.x) * (u * .07f)
    drawPath(Path().apply { moveTo(tip.x, tip.y); lineTo(back.x + perp.x, back.y + perp.y); lineTo(back.x - perp.x, back.y - perp.y); close() }, col)
}

@Composable
private fun SkylineBoard(s: SkylineState, v: LatinView, modifier: Modifier) {
    val ink = rememberPuzzleInk(); val n = s.base.n; val dark = Look.dark
    key(dark, n) { Canvas(Modifier.fillMaxSize().drawWithCache { onDrawBehind { skylineGround(n) } }) { } }
    val broken = remember(s.base.cells) { Skyline.broken(s) }; val happy = remember(s.base.cells) { Skyline.happy(s) }
    Canvas(modifier.semantics { contentDescription = skylineSay(s, v.picked) }.pointerInput(n) {
        awaitEachGesture { val down = awaitFirstDown(); down.consume(); v.tap(SkylineGeo(size.width.toFloat(), n).at(down.position))
            while (true) { val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; if (!c.pressed) break; c.consume() } }
    }) {
        val g = SkylineGeo(size.width, n); val u = g.u; val deal = v.deal(); val h = v.hint; val p = v.picked; val b = s.base; val towers = SkylineTone.towers
        // Plot highlights first, on the ground.
        for (i in 0 until n * n) { val tint = when { h != null && i in h.at -> Color(if (h.wrong) 0xFFFF9C9C else 0xFFFFD670).copy(alpha = .45f + .4f * v.glow()); h != null && i in h.because -> Color(0xFFFFE08A).copy(alpha = .35f)
                i == p -> SkylineTone.pen.copy(alpha = .3f); p != null && (i / n == p / n || i % n == p % n) -> SkylineTone.pen.copy(alpha = .1f); else -> null }
            if (tint != null) drawRoundRect(tint, g.corner(i) + Offset(u * .05f, u * .05f), Size(u * .9f, u * .9f), CornerRadius(u * .1f))
            if (i == p) drawRoundRect(SkylineTone.pen, g.corner(i) + Offset(u * .05f, u * .05f), Size(u * .9f, u * .9f), CornerRadius(u * .1f), style = Stroke(u * .045f)) }
        // Buildings, back row first so nearer ones stand in front; notes on empty plots.
        for (row in 0 until n) for (col in n - 1 downTo 0) {
            val i = row * n + col; val raw = b.cells[i]; val value = Latin.value(raw); val enter = smooth(deal, (row + col) * .03f, .4f + (row + col) * .03f)
            val shake = v.shake(i) * kotlin.math.sin(v.shake(i) * 30f) * u * .08f; val c = g.corner(i)
            if (value != 0) {
                val k = v.pop(i).let { if (it < 1f) .15f + .85f * it else 1f } * enter * (1f + .08f * v.lift(i)) * (1f + .1f * kotlin.math.sin(v.joy() * 3.14f * 2f) * v.joy().let { 1f - it })
                val given = Latin.fixed(b, i); val roofTint = when { i in v.wrong -> SkylineTone.red.copy(alpha = .55f); v.same != 0 && value == v.same -> Color(0xFFFFD670).copy(alpha = .55f); else -> null }
                translate(shake, 0f) { skylineTower(c, u, value, n, k, towers[(value - 1) % towers.size], dark, roofTint)
                    with(ink) { word("$value", skylineRoof(c, u, value, n, k), u * .34f, if (i in v.wrong) Color.White else if (given) SkylineTone.ink else lerp(SkylineTone.ink, SkylineTone.pen, .6f), FontWeight.Black) } }
            } else if (raw != 0) { val notes = Latin.notes(raw); val struck = h?.strike?.get(i) ?: 0; val per = if (n <= 4) 2 else 3
                for (d in 0 until n) if (notes and (1 shl d) != 0) { val at = c + Offset(u * (.24f + (.52f / (per - 1)) * (d % per)), u * (.26f + .24f * (d / per)))
                    with(ink) { word("${d + 1}", at, u * .19f, if (struck and (1 shl d) != 0) SkylineTone.red else SkylineTone.ink.copy(alpha = .75f), FontWeight.Bold) } } }
            if (h != null && h.put != 0 && i in h.at && value == 0) with(ink) { word("${h.put}", c + Offset(u / 2, u / 2), u * .45f, SkylineTone.pen.copy(alpha = .35f + .4f * v.glow()), FontWeight.Black) }
        }
        for (k in s.clues.indices) { val q = s.clues[k]; if (q == 0) continue; val st = if (k in broken) 2 else if (k in happy) 1 else 0
            val gl = if (h != null && Skyline.view(n, k).any { it in h.at } && h.words.contains(Skyline.Sides[k / n])) v.glow() else 0f
            skylineSign(g.clue(k), u, q, k / n, ink, st, gl) }
    }
}

private fun skylineSay(s: SkylineState, picked: Int?): String {
    val n = s.base.n; val free = s.base.cells.count { Latin.value(it) == 0 }
    val here = picked?.let { i -> val v = Latin.value(s.base.cells[i]); " Row ${i / n + 1}, column ${i % n + 1}: ${if (v == 0) "empty plot" else "building $v tall"}." } ?: ""
    return "Skyline city, $n by $n, $free plots empty.$here"
}

// ==================== COVER AND GUIDE ====================

private val SkylineMini = listOf(2, 1, 4, 3, 4, 3, 1, 2, 1, 2, 3, 4, 3, 4, 2, 1)

/** A small city for pictures, each building grown by [grow] (0..1 per square), with chosen clues shown. */
private fun DrawScope.skylineMini(values: List<Int>, grow: (Int) -> Float, clues: Map<Int, Int>, box: Size, o: Offset, ink: PuzzleInk, glowClue: Int = -1, glow: Float = 0f) = translate(o.x, o.y) {
    val n = 4; val old = drawContext.size; drawContext.size = box; skylineGround(n); drawContext.size = old
    val g = SkylineGeo(box.width, n); val u = g.u
    for (row in 0 until n) for (col in n - 1 downTo 0) { val i = row * n + col; val v = values[i]; if (v == 0) continue; val k = grow(i); if (k <= 0f) continue
        skylineTower(g.corner(i), u, v, n, k, SkylineTone.towers[(v - 1) % 7], Look.dark); with(ink) { word("$v", skylineRoof(g.corner(i), u, v, n, k), u * .34f, SkylineTone.ink, FontWeight.Black) } }
    for ((k, q) in clues) skylineSign(g.clue(k), u, q, k / n, ink, 0, if (k == glowClue) glow else 0f)
}
private fun DrawScope.skylineBox(): Pair<Size, Offset> { val w = minOf(size.width * .72f, size.height * .68f); return Size(w, w) to Offset((size.width - w) / 2, size.height * .05f + (size.height * .68f - w) / 2) }
private fun DrawScope.skylineCaption(ink: PuzzleInk, text: String) { val c = Offset(size.width / 2, size.height * .89f); drawRoundRect(Look.Cream, c - Offset(size.width * .36f, size.height * .06f), Size(size.width * .72f, size.height * .12f), CornerRadius(size.height * .06f)); with(ink) { word(text, c, size.height * .052f, Look.Ink, FontWeight.Black) } }
private val SkylineMiniClues: Map<Int, Int> = run { val full = SkylineMini.toIntArray(); val all = Skyline.clueAll(4, full); mapOf(0 to all[0], 2 to all[2], 5 to all[5], 9 to all[9], 12 to all[12], 15 to all[15]) }

internal val SkylineCover: DrawScope.(TextMeasurer) -> Unit = { m ->
    val w = minOf(size.width, size.height) * .86f; skylineMini(SkylineMini, { 1f }, SkylineMiniClues, Size(w, w), Offset((size.width - w) / 2, (size.height - w) / 2), PuzzleInk(m))
}

internal val SkylineGuide = listOf(
    GuidePage("Build the city", "Each row and column holds one building of every height, 1 to 4 here.", 3.8f) { t, m ->
        val (box, o) = skylineBox(); skylineMini(SkylineMini, { i -> smooth(t, .2f + i * .1f, .6f + i * .1f) }, emptyMap(), box, o, PuzzleInk(m)); skylineCaption(PuzzleInk(m), "one of each height")
    },
    GuidePage("Count from the sign", "A sign says how many buildings you see from there. Taller ones hide the shorter ones behind.", 4f) { t, m ->
        val (box, o) = skylineBox(); val col = listOf(2, 6, 10, 14); skylineMini(SkylineMini, { i -> if (i in col) 1f else .25f }, mapOf(2 to Skyline.clueAll(4, SkylineMini.toIntArray())[2]), box, o, PuzzleInk(m), 2, .5f + .5f * kotlin.math.sin(t * 3f))
        skylineCaption(PuzzleInk(m), "4 then 1, 3, 2: only 1 shows")
    },
    GuidePage("Tap, then pick a height", "Tap a plot and a number. The building rises. Notes and hints are always there.", 3.6f) { t, m ->
        val (box, o) = skylineBox(); skylineMini(SkylineMini, { i -> if (i == 5) smooth(t, 1f, 1.6f) else if (i < 8) 1f else 0f }, SkylineMiniClues, box, o, PuzzleInk(m))
        if (t < 1.2f) { val g = SkylineGeo(box.width, 4); drawFinger(o + g.centre(5), box.width * .09f, 1f, t > .7f) }
        skylineCaption(PuzzleInk(m), "up it goes")
    },
    GuidePage("Bigger cities ahead", "Cities grow from 4 by 4 to 7 by 7, with fewer signs to go on.", 3.6f) { t, m ->
        val (box, o) = skylineBox(); skylineMini(SkylineMini, { 1f + .1f * kotlin.math.sin(smooth(t, .3f, 1.6f) * 6.28f) }, SkylineMiniClues, box, o, PuzzleInk(m))
        val c = Offset(size.width / 2, size.height * .89f); drawRoundRect(Look.Cream, c - Offset(size.width * .22f, size.height * .06f), Size(size.width * .44f, size.height * .12f), CornerRadius(size.height * .06f))
        val lit = (smooth(t, .4f, 2.2f) * 3.4f).toInt(); for (i in 0..2) logic4ParStar(Offset(size.width * (.38f + .12f * i), size.height * .89f), size.height * .05f, i < lit)
    }
)
