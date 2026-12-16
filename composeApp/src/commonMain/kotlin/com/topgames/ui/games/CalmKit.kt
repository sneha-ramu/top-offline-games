package com.topgames.ui.games

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.ui.GameSaveJson
import com.topgames.ui.Look
import com.topgames.ui.decodeSavedGame
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlin.math.PI
import kotlin.math.sin

/*
 * Shared parts for the calm toys (Bubble Wrap, Wind Chimes, Newton's Cradle, Sand Garden, Fidget Board, Glow Mandala).
 *
 *   CalmPacePills(pace) { ... }                 // the three sizes of Endless: Gentle, Steady, Deep
 *   CalmHintCard(hint)                          // one plain sentence over the top of the board
 *   val voice = remember { CalmVoice(store) }   // sounds that never pile up when a finger moves fast
 *   CalmShelf(store, "game__gallery", T.serializer())   // a small gallery kept between visits
 *   Modifier.calmBoard(radius)                  // the board's frame: soft shadow, rounded, a cream rim
 */

internal val CalmPaces = listOf("Gentle", "Steady", "Deep")

internal fun calmEase(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
internal fun calmBump(t: Float) = sin(t.coerceIn(0f, 1f) * PI.toFloat())
internal fun calmMix(a: Float, b: Float, t: Float) = a + (b - a) * t

/** How big Endless is, in three words. Sits inside a goal card. */
@Composable
internal fun CalmPacePills(pace: Int, enabled: Boolean = true, onPick: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        CalmPaces.forEachIndexed { i, label ->
            val on = i == pace
            Surface(
                onClick = { if (enabled && !on) onPick(i) }, modifier = Modifier.height(30.dp).semantics { contentDescription = "$label size" + if (on) ", chosen" else "" },
                shape = CircleShape, color = if (on) Look.Plum else Look.CreamDeep, contentColor = if (on) Color.White else Look.Ink
            ) { Box(Modifier.padding(horizontal = 11.dp), contentAlignment = Alignment.Center) { Text(label, fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) } }
        }
    }
}

/** A hint in one sentence, on a cream card at the top of the board ([below]: at the bottom, when the hint shows the top). Give null to hide it. */
@Composable
internal fun BoxScope.CalmHintCard(hint: String?, below: Boolean = false, modifier: Modifier = Modifier, onClose: () -> Unit = {}) {
    val k by animateFloatAsState(if (hint != null) 1f else 0f, spring(dampingRatio = .7f, stiffness = 420f)); var words by remember { mutableStateOf("") }
    if (hint != null) words = hint
    if (k < .02f) return
    Surface(
        modifier.align(if (below) Alignment.BottomCenter else Alignment.TopCenter).padding(10.dp).widthIn(max = 420.dp).graphicsLayer { alpha = k.coerceIn(0f, 1f); translationY = (1f - k) * (if (below) 24 else -24).dp.toPx() }
            .clickable { onClose() },
        shape = RoundedCornerShape(20.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 8.dp
    ) {
        Row(Modifier.padding(start = 12.dp, end = 16.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(30.dp).clip(CircleShape).background(Look.Honey), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Lightbulb, null, Modifier.size(19.dp), tint = Color(0xFF6B4200)) }
            Text(words, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The frame around a calm board: a soft shadow, round corners and a thin cream rim that reads on every world. */
internal fun Modifier.calmBoard(radius: Dp = 28.dp): Modifier = this.shadow(10.dp, RoundedCornerShape(radius), clip = false).clip(RoundedCornerShape(radius)).border(3.dp, Look.Cream, RoundedCornerShape(radius))

/**
 * Plays the toys' own recordings. A fast finger can pop twenty bubbles in a breath; this keeps it to a pleasant
 * patter instead of a roar, and never plays the same variant twice in a row.
 */
internal class CalmVoice(private val store: TopGamesStore, private val gap: Long = 28_000_000L) {
    private var last = 0L; private var lastName = ""; private var budget = 0
    /** [now] is the frame time in nanoseconds (any clock that only grows). Returns true when it played. */
    fun play(file: String, step: Int = 0, gain: Float = 1f, now: Long = calmNanos(), force: Boolean = false): Boolean {
        if (!force && now - last < gap && budget <= 0) return false
        if (now - last >= gap) budget = 1 else budget--
        last = now; lastName = file; store.playClip(file, step, gain.coerceIn(0f, 1f)); return true
    }
    /** One of [n] numbered files "<stem>_1.wav".."<stem>_n.wav", never the same twice running. */
    fun pick(stem: String, n: Int, rng: kotlin.random.Random): String { var f: String; var tries = 0; do { f = "${stem}_${rng.nextInt(1, n + 1)}.wav"; tries++ } while (f == lastName && tries < 4); return f }
}

/** A steadily growing number for [CalmVoice] when no frame time is at hand. */
internal fun calmNanos(): Long = CalmEpoch.elapsedNow().inWholeNanoseconds
private val CalmEpoch = kotlin.time.TimeSource.Monotonic.markNow()

/** A small gallery kept between visits: newest first, at most [room] pictures. */
internal class CalmShelf<T>(private val store: TopGamesStore, private val slot: String, item: KSerializer<T>, private val room: Int = 24) {
    private val list = ListSerializer(item)
    var items by mutableStateOf(decodeSavedGame(store.loadGameJson(slot), list) ?: emptyList()); private set
    fun keep(session: Long, t: T) { items = (listOf(t) + items).take(room); write(session) }
    fun drop(session: Long, i: Int) { items = items.filterIndexed { j, _ -> j != i }; write(session) }
    private fun write(session: Long) = store.saveGameJson(slot, session, GameSaveJson.encodeToString(list, items))
}

/** The gallery: a grid of small pictures over the game. Tap one to open it; the bin removes it. */
@Composable
internal fun <T> CalmGallery(title: String, items: List<T>, empty: String, onClose: () -> Unit, onDelete: (Int) -> Unit, onOpen: (Int) -> Unit, paint: DrawScope.(T) -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color(0xFF140A1E).copy(alpha = .55f)).pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } },
        contentAlignment = Alignment.Center
    ) {
        Surface(Modifier.safeDrawingPadding().padding(16.dp).widthIn(max = 520.dp).fillMaxWidth().heightIn(max = 640.dp), shape = RoundedCornerShape(30.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 12.dp, border = BorderStroke(1.dp, Look.Edge)) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f).padding(start = 6.dp), fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.Black)
                    Surface(onClick = onClose, modifier = Modifier.size(44.dp).semantics { contentDescription = "Close the gallery" }, shape = CircleShape, color = Look.CreamDeep) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Close, null, Modifier.size(22.dp), tint = Look.Accent) } }
                }
                Spacer(Modifier.height(12.dp))
                if (items.isEmpty()) Text(empty, Modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 10.dp), color = Look.InkSoft, fontSize = 16.sp, lineHeight = 22.sp, textAlign = TextAlign.Center)
                else LazyVerticalGrid(GridCells.Adaptive(132.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    itemsIndexed(items) { i, it ->
                        Box(Modifier.aspectRatio(1f).clip(RoundedCornerShape(18.dp)).clickable { onOpen(i) }.semantics { contentDescription = "Picture ${i + 1}, tap to open" }) {
                            Canvas(Modifier.fillMaxSize()) { paint(it) }
                            Surface(onClick = { onDelete(i) }, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(40.dp).semantics { contentDescription = "Remove picture ${i + 1}" }, shape = CircleShape, color = Look.Cream.copy(alpha = .9f)) {
                                Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.DeleteOutline, null, Modifier.size(20.dp), tint = Look.Accent) }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A row of choices drawn as little pictures, like brushes or materials, on a cream bar. */
@Composable
internal fun CalmPicker(options: List<String>, selected: Int, modifier: Modifier = Modifier, enabled: Boolean = true, onPick: (Int) -> Unit, picture: DrawScope.(i: Int, on: Boolean) -> Unit) {
    Surface(modifier, shape = RoundedCornerShape(22.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 5.dp) {
        Row(Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            options.forEachIndexed { i, label ->
                val on = i == selected
                Surface(onClick = { if (enabled) onPick(i) }, modifier = Modifier.weight(1f).height(56.dp).semantics { contentDescription = label + if (on) ", chosen" else "" }, shape = RoundedCornerShape(18.dp), color = if (on) Look.Plum else Color.Transparent, contentColor = if (on) Color.White else Look.Ink) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Canvas(Modifier.size(26.dp)) { picture(i, on) }
                        Text(label, fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** Light from the upper left on a round thing: a soft highlight spot. */
internal fun DrawScope.calmShine(c: Offset, r: Float, alpha: Float = .7f) {
    drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(listOf(Color.White.copy(alpha = alpha), Color.White.copy(alpha = 0f)), c - Offset(r * .35f, r * .4f), r * .55f), r * .55f, c - Offset(r * .35f, r * .4f))
}
