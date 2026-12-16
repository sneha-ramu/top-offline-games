package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.games.WordBank
import com.topgames.ui.Look
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.ExperimentalResourceApi
import topofflinegames.composeapp.generated.resources.Res

// Shared by all word games; the rules side is core/games/WordTools.kt.
//
//  WordFiles("dictionary", ...) { content }   reads word files once, in the background; a calm card waits if that takes a moment
//  WordKeyboard(...)                          letters A to Z with Enter and Back, coloured per key, forgiving near misses
//  wordLetterOf(key)                          the letter of a key on a computer keyboard

// ==================== GETTING READY ====================

/** Shows [content] once the word files [names] (without .txt) are read. Each file is read only once while the app runs. */
@OptIn(ExperimentalResourceApi::class)
@Composable
internal fun WordFiles(vararg names: String, content: @Composable () -> Unit) {
    val all = names.toList()
    var ready by remember(all) { mutableStateOf(all.all { WordBank.has(it) }) }
    var slow by remember(all) { mutableStateOf(false) }
    if (!ready) {
        LaunchedEffect(all) {
            withContext(Dispatchers.Default) {
                for (n in all) if (!WordBank.has(n)) WordBank.install(n, Res.readBytes("files/words/$n.txt").decodeToString())
                if ("dictionary" in all) WordBank.words
            }
            ready = true
        }
        LaunchedEffect(all) { delay(350); slow = true }
    }
    if (ready) content()
    else if (slow) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Surface(shape = CircleShape, color = Look.Cream, contentColor = Look.Ink, shadowElevation = 6.dp) { Text("Opening the box of words", Modifier.padding(horizontal = 22.dp, vertical = 12.dp), fontSize = 16.sp, fontWeight = FontWeight.Bold) }
    }
}

/** The letter of a computer key, or null. */
internal fun wordLetterOf(k: Key): Char? = WordKeyLetters[k]
private val WordKeyLetters: Map<Key, Char> = mapOf(
    Key.A to 'a', Key.B to 'b', Key.C to 'c', Key.D to 'd', Key.E to 'e', Key.F to 'f', Key.G to 'g', Key.H to 'h', Key.I to 'i', Key.J to 'j', Key.K to 'k', Key.L to 'l', Key.M to 'm',
    Key.N to 'n', Key.O to 'o', Key.P to 'p', Key.Q to 'q', Key.R to 'r', Key.S to 's', Key.T to 't', Key.U to 'u', Key.V to 'v', Key.W to 'w', Key.X to 'x', Key.Y to 'y', Key.Z to 'z'
)

// ==================== KEYBOARD ====================

/** How the keys of one game look. [tint] gives a key its own face and letter colour (a found letter), or null for the usual. */
internal class WordKeyLook(val face: Color, val edge: Color, val ink: Color, val wideFace: Color, val wideInk: Color, val tint: (Char) -> Pair<Color, Color>? = { null })

private const val WordEnter = '>'
private const val WordBack = '<'
private val WordRows = listOf("qwertyuiop", "asdfghjkl", ">zxcvbnm<")

/**
 * Three rows of letters with Enter on the left and Back on the right of the last row. A touch goes to the nearest key,
 * so the gaps between keys count too. [enter] is the word on the Enter key; pass null to leave Enter out.
 */
@Composable
internal fun WordKeyboard(modifier: Modifier, look: WordKeyLook, enter: String?, ready: Boolean, onLetter: (Char) -> Unit, onEnter: () -> Unit, onBack: () -> Unit) {
    val ink = rememberPuzzleInk(); val scope = rememberCoroutineScope()
    var pressed by remember { mutableStateOf<Char?>(null) }; val pop = remember { Animatable(0f) }
    val act by rememberUpdatedState { c: Char -> if (c == WordEnter) onEnter() else if (c == WordBack) onBack() else onLetter(c) }
    val canEnter = enter != null
    Canvas(modifier.semantics { contentDescription = "Letter keys" }.pointerInput(ready, canEnter) {
        if (!ready) return@pointerInput
        awaitEachGesture {
            val down = awaitFirstDown(); down.consume()
            val k = wordKeyAt(down.position, Size(size.width.toFloat(), size.height.toFloat()), canEnter) ?: return@awaitEachGesture
            pressed = k; scope.launch { pop.snapTo(0f); pop.animateTo(1f, spring(dampingRatio = .5f, stiffness = 900f)) }; act(k)
            while (true) { val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; c.consume(); if (!c.pressed) break }
            scope.launch { delay(90); if (pressed == k) pressed = null }
        }
    }) {
        val gap = size.width * .014f; val rowH = (size.height - gap * 2) / 3f
        for ((r, row) in WordRows.withIndex()) for (c in row) {
            if (c == WordEnter && !canEnter) continue
            val box = wordKeyBox(c, r, size, canEnter); val wide = c == WordEnter || c == WordBack; val up = if (pressed == c) pop.value else 0f
            val t = if (wide) null else look.tint(c); val face = t?.first ?: if (wide) look.wideFace else look.face; val words = t?.second ?: if (wide) look.wideInk else look.ink
            val o = Offset(box.left, box.top - up * rowH * .06f); val s = Size(box.width, box.height); val rr = CornerRadius(minOf(s.width, s.height) * .22f); val foot = rowH * .07f
            drawRoundRect(Color.Black.copy(alpha = if (Look.dark) .30f else .16f), Offset(box.left, box.top + foot * .9f), s, rr)
            drawRoundRect(if (t != null) lerp(face, Color.Black, .30f) else lerp(face, look.edge, .55f), o, s, rr)
            drawRoundRect(Brush.verticalGradient(listOf(lerp(face, Color.White, if (up > 0f) .28f else .14f), face), o.y, o.y + s.height), o, Size(s.width, s.height - foot), rr)
            drawRoundRect(Color.White.copy(alpha = .22f), o + Offset(s.width * .12f, s.height * .07f), Size(s.width * .76f, s.height * .10f), CornerRadius(s.height * .05f))
            val mid = Offset(o.x + s.width / 2, o.y + (s.height - foot) / 2)
            with(ink) {
                when (c) {
                    WordEnter -> word(enter ?: "", mid, minOf(s.height * .30f, s.width * .24f), words, FontWeight.Black)
                    WordBack -> drawWordBackKey(mid, minOf(s.height, s.width) * .26f, words)
                    else -> word(c.uppercase(), mid, minOf(s.height * .42f, s.width * .58f), words, FontWeight.Bold)
                }
            }
        }
    }
}

private fun wordKeyBox(c: Char, r: Int, area: Size, canEnter: Boolean): Rect {
    val gap = area.width * .014f; val rowH = (area.height - gap * 2) / 3f; val unit = (area.width + gap) / 10f
    val row = WordRows[r]; val y = r * (rowH + gap)
    val widths = row.map { if (it == WordEnter || it == WordBack) 1.5f else 1f }.let { w -> if (!canEnter && r == 2) w.mapIndexed { i, v -> if (row[i] == WordEnter) 0f else if (row[i] == WordBack) 2f else v } else w }
    val total = widths.sum(); var x = (10f - total) / 2f * unit
    for ((i, k) in row.withIndex()) { val w = widths[i] * unit; if (k == c) return Rect(x, y, x + w - gap, y + rowH); x += w }
    return Rect.Zero
}

/** The key nearest to [p]; the gaps between keys belong to the closest one. */
internal fun wordKeyAt(p: Offset, area: Size, canEnter: Boolean = true): Char? {
    val gap = area.width * .014f; val rowH = (area.height - gap * 2) / 3f
    val r = (p.y / (rowH + gap)).toInt().coerceIn(0, 2)
    return WordRows[r].filter { canEnter || it != WordEnter }.minByOrNull { c -> val b = wordKeyBox(c, r, area, canEnter); if (p.x < b.left) b.left - p.x else if (p.x > b.right) p.x - b.right else 0f }
}

/** Where the middle of key [c] is on a keyboard of [area], for tests and for things that fly from a key. */
internal fun wordKeyCentre(c: Char, area: Size, canEnter: Boolean = true): Offset {
    val key = if (c == '\n') WordEnter else if (c == '\b') WordBack else c.lowercaseChar(); val r = WordRows.indexOfFirst { key in it }.coerceAtLeast(0)
    return wordKeyBox(key, r, area, canEnter).center
}

private fun DrawScope.drawWordBackKey(c: Offset, q: Float, col: Color) {
    val p = Path().apply { moveTo(c.x - q * 1.5f, c.y); lineTo(c.x - q * .7f, c.y - q * .85f); lineTo(c.x + q * 1.3f, c.y - q * .85f); lineTo(c.x + q * 1.3f, c.y + q * .85f); lineTo(c.x - q * .7f, c.y + q * .85f); close() }
    drawPath(p, col, style = Stroke(q * .22f, join = StrokeJoin.Round))
    for (s in listOf(-1f, 1f)) drawLine(col, c + Offset(-q * .05f, -q * .38f * s), c + Offset(q * .7f, q * .38f * s), q * .22f, StrokeCap.Round)
}

/** A short dark pill that drops in with a few words, such as why a try was refused. */
@Composable
internal fun WordNote(text: String?) {
    val k by animateFloatAsState(if (text != null) 1f else 0f, spring(dampingRatio = .6f, stiffness = 520f)); var words by remember { mutableStateOf("") }
    if (text != null) words = text
    if (k > .02f) Surface(Modifier.graphicsLayer { alpha = k.coerceIn(0f, 1f); translationY = (1f - k) * -16.dp.toPx() }, shape = RoundedCornerShape(14.dp), color = Look.Ink, contentColor = Look.Cream, shadowElevation = 8.dp) {
        Text(words, Modifier.padding(horizontal = 16.dp, vertical = 9.dp), fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1)
    }
}

