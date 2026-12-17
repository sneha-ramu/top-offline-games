package com.topgames.ui.games

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.ui.*

// Race games with a die and two to four players (Ludo, Snakes & Ladders).
//
//   RaceColors / RaceNames     the four seats: red, green, yellow, blue, clockwise from the bottom left
//   RacePawns(cell, density)   turned pawns as ready pictures; with(set) { pawn(seat, at, k, lift) }. Every colour has its own sign, so nobody needs to tell colours apart
//   RaceCards(...)             the two seats above or below the board, each at its own side
//   DieTile(...)               the tray with the die, also the button that throws it
//   PlayersCard(...)           who plays: nobody, a person or the computer for each seat

internal val RaceColors = listOf(Color(0xFFE23D4B), Color(0xFF2FA85A), Color(0xFFF2B01E), Color(0xFF2F7DE0))
internal val RaceNames = listOf("Red", "Green", "Yellow", "Blue")

/** Each seat's sign: heart, leaf, star, drop. */
internal fun DrawScope.drawRaceSign(seat: Int, c: Offset, r: Float, color: Color, alpha: Float = 1f) {
    val p = Path()
    when (seat) {
        0 -> { p.moveTo(c.x, c.y + r * .86f); p.cubicTo(c.x - r * 1.5f, c.y - r * .12f, c.x - r * .72f, c.y - r * 1.14f, c.x, c.y - r * .36f); p.cubicTo(c.x + r * .72f, c.y - r * 1.14f, c.x + r * 1.5f, c.y - r * .12f, c.x, c.y + r * .86f) }
        1 -> { p.moveTo(c.x - r * .72f, c.y + r * .76f); p.cubicTo(c.x - r * 1.15f, c.y - r * .5f, c.x - r * .1f, c.y - r * 1.0f, c.x + r * .84f, c.y - r * .84f); p.cubicTo(c.x + r * 1.0f, c.y + r * .2f, c.x + r * .45f, c.y + r * 1.05f, c.x - r * .72f, c.y + r * .76f) }
        2 -> raceStar(p, c, r)
        else -> { p.moveTo(c.x, c.y - r); p.cubicTo(c.x + r * .30f, c.y - r * .42f, c.x + r * .74f, c.y - r * .06f, c.x + r * .74f, c.y + r * .30f); p.cubicTo(c.x + r * .74f, c.y + r * 1.12f, c.x - r * .74f, c.y + r * 1.12f, c.x - r * .74f, c.y + r * .30f); p.cubicTo(c.x - r * .74f, c.y - r * .06f, c.x - r * .30f, c.y - r * .42f, c.x, c.y - r) }
    }
    p.close(); drawPath(p, color, alpha = alpha); drawPath(p, color, alpha = alpha, style = Stroke(r * .12f, join = StrokeJoin.Round))
}
internal fun raceStar(p: Path, c: Offset, r: Float, points: Int = 5, inner: Float = .48f) { for (i in 0 until points * 2) { val a = i * 3.1415927f / points - 1.5707964f; val q = if (i % 2 == 0) r else r * inner; val x = c.x + kotlin.math.cos(a) * q; val y = c.y + kotlin.math.sin(a) * q; if (i == 0) p.moveTo(x, y) else p.lineTo(x, y) }; p.close() }

/** The four pawns drawn once. [cell] is about the width of a square they stand on. */
internal class RacePawns(val cell: Float, density: Density, colors: List<Color> = RaceColors) {
    private val u = cell * 1.30f; private val w = (u * .80f).toInt() + 2; private val h = (u * 1.10f).toInt() + 2
    private val maps = colors.mapIndexed { i, c -> boardPicture(w, h, density) {
        val foot = Offset(w / 2f, h - u * .11f); drawTurned(foot, u, RacePawn, Turned.paint(c)); drawRaceSign(i, foot - Offset(-u * .012f, u * .715f), u * .085f, Color.White, .95f)
    } }
    /** [at] is the middle of the place it stands on, [lift] how high it is, in squares. */
    fun DrawScope.pawn(seat: Int, at: Offset, k: Float = 1f, lift: Float = 0f, alpha: Float = 1f, squash: Float = 0f) {
        if (alpha <= 0f) return
        val foot = at + Offset(0f, cell * .24f * k); drawContact(foot + Offset(cell * (.05f + lift * .22f), lift * cell * .16f), cell * (.50f + lift * .06f) * k, cell * (.20f + lift * .04f) * k, (.58f - lift.coerceAtMost(1f) * .24f) * alpha)
        val ww = w * k * (1f + squash * .18f); val hh = h * k * (1f - squash * .16f); putPicture(maps[seat], Offset(at.x, foot.y + u * .11f * k - hh / 2 - lift * cell), ww, hh, alpha)
    }
}
internal object RacePictures { private val sets = LinkedHashMap<Int, RacePawns>(); fun of(cell: Float, d: Density) = sets.getOrPut(cell.toInt()) { if (sets.size > 5) sets.remove(sets.keys.first()); RacePawns(cell, d) } }

/** Where several pawns stand on one square without hiding each other. */
internal fun raceCrowd(i: Int, n: Int, cell: Float): Pair<Offset, Float> = when (n) {
    1 -> Offset.Zero to 1f; 2 -> Offset((i - .5f) * cell * .44f, 0f) to .84f
    3 -> listOf(Offset(-.24f, -.14f), Offset(.24f, -.14f), Offset(0f, .16f))[i] * cell to .74f
    else -> Offset(((i % 2) - .5f) * .46f, ((i / 2 % 2) - .5f) * .34f) * cell to .70f
}

/** The seats above ([upper]) or below the board; an empty seat leaves its side free. */
@Composable
internal fun RaceCards(modifier: Modifier, upper: Boolean, seats: List<Int>, card: @Composable (Modifier, seat: Int) -> Unit) {
    val (l, r) = if (upper) 1 to 2 else 0 to 3
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (s in listOf(l, r)) if (seats[s] > 0) card(Modifier.weight(1f), s) else Spacer(Modifier.weight(1f)) }
}

/** One word on a small cream card that pops up over the board and floats away, readable on every colour. */
internal class RaceWord {
    internal var text = ""; internal var at = Offset.Zero; internal val age = Animatable(1f)
    suspend fun say(words: String, where: Offset) { text = words; at = where; age.snapTo(0f); age.animateTo(1f, tween(1100, easing = LinearEasing)) }
}
@Composable
internal fun RaceWordLayer(word: RaceWord, modifier: Modifier = Modifier) {
    val ink = rememberTextMeasurer()
    Canvas(modifier) {
        val t = word.age.value; if (t >= 1f) return@Canvas
        val m = ink.measure(word.text, TextStyle(Look.Accent, fontSize = 17.sp, fontWeight = FontWeight.Black)); val w = m.size.width + 24.dp.toPx(); val h = m.size.height + 10.dp.toPx()
        val k = if (t < .12f) .6f + .5f * t / .12f else (1.1f - (t - .12f) * 1.2f).coerceAtLeast(1f); val a = ((1f - t) / .3f).coerceIn(0f, 1f)
        val c = Offset(word.at.x.coerceIn(w / 2, (size.width - w / 2).coerceAtLeast(w / 2)), (word.at.y - t * 26.dp.toPx()).coerceAtLeast(h / 2)); val r = CornerRadius(h / 2)
        scale(k, k, c) {
            for (i in 3 downTo 1) drawRoundRect(Color.Black.copy(alpha = .07f * a), c - Offset(w / 2 + i * 1.5f, h / 2 - i * 2f), Size(w + i * 3f, h + i * 2f), r)
            drawRoundRect(Look.Cream, c - Offset(w / 2, h / 2), Size(w, h), r, alpha = a); drawRoundRect(Look.Honey, c - Offset(w / 2, h / 2), Size(w, h), r, style = Stroke(1.5.dp.toPx()), alpha = a)
            drawText(m, topLeft = c - Offset(m.size.width / 2f, m.size.height / 2f), alpha = a)
        }
    }
}

/** The die in its tray. It glows in the colour of whoever throws; [ready] means: your turn, tap it. */
@Composable
internal fun DieTile(modifier: Modifier, dice: BoardDice, color: Color, ready: Boolean, label: String, onThrow: () -> Unit) {
    val touch = remember { MutableInteractionSource() }; val pulse = rememberPulse(ready); val glow by animateColorAsState(color, tween(260))
    Surface(onClick = onThrow, enabled = ready, interactionSource = touch, modifier = modifier.height(84.dp).pressSink(touch).semantics { contentDescription = label }, shape = RoundedCornerShape(24.dp), color = Color(0xFF5E361E), shadowElevation = 9.dp) {
        Canvas(Modifier.fillMaxSize()) {
            val e = 5.dp.toPx(); val r = CornerRadius(20.dp.toPx())
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFB98150), Color(0xFF7B4B2C), Color(0xFF54301B))), cornerRadius = CornerRadius(24.dp.toPx()))
            val o = Offset(e, e); val s = Size(size.width - e * 2, size.height - e * 2)
            drawRoundRect(Brush.verticalGradient(listOf(lerp(glow, Color.Black, .52f), lerp(glow, Color.Black, .30f))), o, s, r); drawRoundRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = .38f), .22f to Color.Transparent), o, s, r)
            if (ready) drawRoundRect(Color(0xFFFFE08A).copy(alpha = .55f + .45f * pulse()), o, s, r, style = Stroke((2f + 1.5f * pulse()).dp.toPx()))
            val d = size.height * .47f; val lift = if (ready) .10f * pulse() else 0f; val look = dice.look(0); drawDie(Offset(size.width / 2, size.height * .53f), d, DieLook(look.turn, look.lift + lift, Offset(look.off.x * (size.width / d * .22f).coerceIn(.3f, 1f), look.off.y * .25f)))
        }
    }
}

/**
 * Who plays: touch a seat to change it between nobody, a person and the computer. Any two or more may play, computers only too:
 * then they race by themselves and the people watch. Start always deals a new game with exactly these seats.
 */
@Composable
internal fun PlayersCard(title: String, start: List<Int>, extra: (@Composable () -> Unit)? = null, onClose: (() -> Unit)?, onStart: (List<Int>) -> Unit) {
    var seats by remember { mutableStateOf(start) }; val fit = racePlayersFit(seats)
    androidx.compose.ui.window.Popup(alignment = Alignment.Center, onDismissRequest = { onClose?.invoke() }, properties = androidx.compose.ui.window.PopupProperties(focusable = true)) {
        Surface(Modifier.padding(14.dp).widthIn(max = 360.dp), shape = RoundedCornerShape(28.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 18.dp, border = BorderStroke(1.dp, Look.Edge)) {
            Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(title, fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                for (row in listOf(listOf(1, 2), listOf(0, 3))) Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) { for (s in row) {
                    val v = seats[s]; val words = listOf("Nobody", "Person", "Computer")[v]
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(if (v == 0) Look.CreamDeep.copy(alpha = .5f) else Look.CreamDeep).clickable(onClickLabel = "Change") { seats = seats.mapIndexed { i, x -> if (i == s) (x + 1) % 3 else x } }.padding(vertical = 9.dp).semantics { contentDescription = "${RaceNames[s]}: $words" }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Canvas(Modifier.size(50.dp)) { drawCircle(RaceColors[s], size.width * .5f, alpha = if (v == 0) .35f else 1f); if (v > 0) drawFace(raceFace(s, v), center, size.width * .42f) else drawRaceSign(s, center, size.width * .20f, Color.White, .8f) }
                        Text(RaceNames[s], fontSize = 14.sp, fontWeight = FontWeight.Black); Text(words, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (v == 0) Look.InkSoft else Look.Accent)
                    }
                } }
                extra?.invoke()
                Text(if (!fit) "Two players are needed to start" else if (1 in seats) "Touch a seat to change it" else "Only computers: they play by themselves", fontSize = 13.sp, color = Look.InkSoft, textAlign = TextAlign.Center)
                LookButton("Start", Modifier.fillMaxWidth().graphicsLayer { alpha = if (fit) 1f else .45f }, height = 50.dp) { if (fit) onStart(seats) }
                if (onClose != null) LookButton("Keep playing", Modifier.fillMaxWidth(), quiet = true, height = 44.dp) { onClose() }
            }
        }
    }
}
/** A race can start with any two or more seats taken, people or computers. */
internal fun racePlayersFit(seats: List<Int>) = seats.count { it > 0 } >= 2
internal fun raceFace(seat: Int, kind: Int) = if (kind == 1) listOf(0, 2, 4, 1)[seat] else listOf(13, 11, 10, 12)[seat]
/** Wins of everyone who plays, for the round card. */
internal fun raceWins(seats: List<Int>, wins: List<Int>, name: (Int) -> String) = seats.indices.filter { seats[it] > 0 }.joinToString("   ") { "${name(it)} ${wins[it]}" }
