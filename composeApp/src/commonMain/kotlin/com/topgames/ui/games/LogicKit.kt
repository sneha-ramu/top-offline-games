package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.ui.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sin

// Shared by all logic and number puzzles; the rules side is core/games/LogicTools.kt. See SudokuGame.kt for all of it in use.
//
//  PreparePuzzle(...) { start -> Board(start) }   makes the puzzle on another thread; a calm card waits if that takes a moment
//  PuzzleAhead                                    makes the next Endless puzzle while this one is played
//  rememberPuzzlePrefs(...)                       the player's switches for this game (show mistakes and so on), kept for ever
//  PuzzleRoom(onKey) { low -> GameTable(...) }    keyboard for computers, and `low` for a phone held sideways
//  PuzzleTop(...)                                 the card over the board: level, progress and the button that opens the options
//  PuzzleTools(...)                               undo and redo plus any tools, laid out for upright, sideways and computer
//  NumberPad(...)                                 1..n with how many are left; hold a number to keep it in hand
//  ModeSwitch(...)                                what a tap does: one of two things, such as Fill and Cross
//  HintOver(hint, ...) { pad and tools }          one sentence over the pad while a hint is shown on the board
//  OptionsSheet(...) { SwitchRow; ChoiceRow }     switches, and how hard Endless should be
//  BoardWave                                      the "well done" hop that runs over some or all cells
//  rememberPuzzleInk()                            numbers and words inside a Canvas, measured once and kept
//  PanZoom + Modifier.boardTouch                  tap, hold, right click, pinch, drag and mouse wheel for boards bigger than the screen
//  makeSprite(...)                                a drawing kept as a picture, for boards with hundreds of equal tiles
//  drawWoodFrame / drawPaperSheet                 board materials for a light and a dark world

// ==================== GETTING READY ====================

/** Uses [saved], or makes a puzzle in the background and shows [content] when it is there. */
@Composable
internal fun <T : Any> PreparePuzzle(session: Long, saved: T?, make: () -> T, content: @Composable (T) -> Unit) {
    var ready by remember(session) { mutableStateOf(saved) }; var slow by remember(session) { mutableStateOf(false) }
    LaunchedEffect(session) { if (ready == null) ready = withContext(Dispatchers.Default) { make() } }
    LaunchedEffect(session) { delay(350); slow = true }
    val now = ready
    if (now != null) content(now)
    else if (slow) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Surface(shape = CircleShape, color = Look.Cream, contentColor = Look.Ink, shadowElevation = 6.dp) { Text("Laying out your puzzle", Modifier.padding(horizontal = 22.dp, vertical = 12.dp), fontSize = 16.sp, fontWeight = FontWeight.Bold) }
    }
}

/** Makes the next puzzle while this one is being played, so Endless never waits. [key] tells one wish from another. */
internal class PuzzleAhead<T>(private val scope: CoroutineScope) {
    private var job: Deferred<T>? = null; private var key: Any? = null
    fun prepare(k: Any, make: () -> T) { if (key == k && job != null) return; job?.cancel(); key = k; job = scope.async(Dispatchers.Default) { delay(1200); make() } }
    suspend fun take(k: Any, make: () -> T): T { val j = job.takeIf { key == k }; if (j == null) job?.cancel(); job = null; return j?.await() ?: withContext(Dispatchers.Default) { make() } }
}

/** Small switches that outlive a puzzle. Reading one in composition redraws when it changes. */
@Stable
internal class PuzzlePrefs(first: Map<String, Int>, private val keep: (Map<String, Int>) -> Unit) {
    private var all by mutableStateOf(first)
    fun on(name: String, usual: Boolean) = (all[name] ?: if (usual) 1 else 0) != 0
    fun number(name: String, usual: Int) = all[name] ?: usual
    fun set(name: String, v: Int) { all = all + (name to v); keep(all) }
    fun set(name: String, v: Boolean) = set(name, if (v) 1 else 0)
}

@Composable
internal fun rememberPuzzlePrefs(store: TopGamesStore, state: TopGamesUiState): PuzzlePrefs {
    val id = state.activeVaultGame.id; val session = state.gameSessionKey; val form = remember { MapSerializer(String.serializer(), Int.serializer()) }
    return remember(id, session) { PuzzlePrefs(decodeSavedGame(store.loadGameJson("${id}__options"), form) ?: emptyMap()) { store.saveGameJson("${id}__options", session, GameSaveJson.encodeToString(form, it)) } }
}

/** Listens to the keyboard and tells whether there is little height (a phone held sideways). Return true from [onKey] when the key was used. */
@Composable
internal fun PuzzleRoom(onKey: (Key, KeyEvent) -> Boolean, content: @Composable BoxScope.(low: Boolean) -> Unit) {
    val focus = remember { FocusRequester() }; val act by rememberUpdatedState(onKey)
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    BoxWithConstraints(Modifier.fillMaxSize().onPreviewKeyEvent { it.type == KeyEventType.KeyDown && act(it.key, it) }.focusRequester(focus).focusable(), contentAlignment = Alignment.Center) { content(maxHeight < 440.dp) }
}

/** The number on a key, from the top row or the number block, or null. */
internal fun digitOf(k: Key): Int? = when (k) {
    Key.One, Key.NumPad1 -> 1; Key.Two, Key.NumPad2 -> 2; Key.Three, Key.NumPad3 -> 3; Key.Four, Key.NumPad4 -> 4; Key.Five, Key.NumPad5 -> 5
    Key.Six, Key.NumPad6 -> 6; Key.Seven, Key.NumPad7 -> 7; Key.Eight, Key.NumPad8 -> 8; Key.Nine, Key.NumPad9 -> 9; Key.Zero, Key.NumPad0 -> 0; else -> null
}
/** Where an arrow key points, as (columns, rows), or null. */
internal fun arrowOf(k: Key): Pair<Int, Int>? = when (k) { Key.DirectionLeft -> -1 to 0; Key.DirectionRight -> 1 to 0; Key.DirectionUp -> 0 to -1; Key.DirectionDown -> 0 to 1; else -> null }

// ==================== CARDS AND TOOLS ====================

/** Level, how far you are, and the way to the options. [value] is the one line that matters. */
@Composable
internal fun PuzzleTop(modifier: Modifier, title: String, value: String, progress: Float?, onOptions: (() -> Unit)?, extra: (@Composable RowScope.() -> Unit)? = null) =
    Surface(modifier, shape = RoundedCornerShape(24.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 8.dp) {
        Row(Modifier.heightIn(min = 80.dp).padding(start = 18.dp, end = 10.dp, top = 8.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                // A large accessibility font needs room for both the level and the goal.
                val largeText = LocalDensity.current.fontScale >= 1.25f
                Text(title, color = Look.InkSoft, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold,
                    maxLines = if (largeText) 2 else 1, overflow = TextOverflow.Ellipsis)
                var big by remember(value.length, largeText) { mutableStateOf(if (largeText) 17 else 21) }
                Text(value, fontSize = big.sp, lineHeight = (big + 4).sp, fontWeight = FontWeight.Black,
                    maxLines = if (largeText) 2 else 1, softWrap = largeText, overflow = TextOverflow.Ellipsis,
                    onTextLayout = { if (it.hasVisualOverflow && big > 15) big -= 2 })
                if (progress != null) GoalBar(progress, Modifier.padding(top = 2.dp))
            }
            extra?.invoke(this)
            if (onOptions != null) {
                val touch = remember { MutableInteractionSource() }
                Surface(onClick = onOptions, interactionSource = touch, modifier = Modifier.size(48.dp).pressSink(touch).semantics { contentDescription = "Options" }, shape = RoundedCornerShape(16.dp), color = Look.CreamDeep) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Tune, null, Modifier.size(25.dp), tint = Look.Accent) } }
            }
        }
    }

internal class PuzzleTool(val icon: ImageVector, val label: String, val active: Boolean = false, val ready: Boolean = true, val left: Int? = null, val onClick: () -> Unit)

internal fun endlessTool(store: TopGamesStore, gameId: String, endless: Boolean, ready: Boolean) =
    PuzzleTool(if (endless) Icons.Rounded.Flag else Icons.Rounded.AllInclusive, if (endless) "Levels" else "Endless", ready = ready) { store.playTap(); store.setEndless(gameId, !endless) }

/** Upright: one row, with undo and redo sharing a tile. Computer: three by three. Sideways: round buttons. Pass null for an undo or redo that can't be used now. */
@Composable
internal fun PuzzleTools(modifier: Modifier, wide: Boolean, low: Boolean, undo: (() -> Unit)?, redo: (() -> Unit)?, tools: List<PuzzleTool>) {
    if (wide) {
        val all = listOf(PuzzleTool(Icons.AutoMirrored.Rounded.Undo, "Undo", ready = undo != null) { undo?.invoke() }, PuzzleTool(Icons.AutoMirrored.Rounded.Redo, "Redo", ready = redo != null) { redo?.invoke() }) + tools
        if (low) Row(modifier, horizontalArrangement = Arrangement.SpaceBetween) { all.forEach { t -> RoundTool(t) } }
        else Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) { all.chunked(3).forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { r.forEach { t -> ToolTile(Modifier.weight(1f), t.icon, t.label, t.left, t.active, t.ready, t.onClick) } } } }
    } else BoxWithConstraints(modifier) { val tight = tools.size > 3 && maxWidth < 330.dp; Row(horizontalArrangement = Arrangement.spacedBy(if (tight) 5.dp else 6.dp)) {
        Surface(Modifier.weight(if (tight) 1.05f else 1.42f).height(64.dp), shape = RoundedCornerShape(20.dp), color = Look.Cream, shadowElevation = 6.dp) { Row { HistoryHalf(Modifier.weight(1f), Icons.AutoMirrored.Rounded.Undo, "Undo", tight, undo); HistoryHalf(Modifier.weight(1f), Icons.AutoMirrored.Rounded.Redo, "Redo", tight, redo) } }
        tools.forEach { t -> ToolTile(Modifier.weight(1f), t.icon, t.label, t.left, t.active, t.ready, t.onClick) }
    } }
}

@Composable
private fun HistoryHalf(modifier: Modifier, icon: ImageVector, label: String, bare: Boolean, act: (() -> Unit)?) {
    val touch = remember { MutableInteractionSource() }
    Column(modifier.fillMaxHeight().clickable(touch, null, enabled = act != null) { act?.invoke() }.pressSink(touch), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        val a = if (act != null) 1f else .42f
        Icon(icon, if (bare) label else null, Modifier.size(25.dp), tint = Look.Accent.copy(alpha = a)); if (!bare) com.topgames.ui.ToolLabel(label, Look.Ink.copy(alpha = a))
    }
}

@Composable
internal fun RoundTool(t: PuzzleTool) {
    val touch = remember { MutableInteractionSource() }
    Surface(onClick = t.onClick, enabled = t.ready, interactionSource = touch, modifier = Modifier.size(44.dp).pressSink(touch).semantics { contentDescription = t.label }, shape = RoundedCornerShape(15.dp), color = if (t.active) Look.Honey else Look.Cream, shadowElevation = if (t.ready) 4.dp else 0.dp) {
        Box(contentAlignment = Alignment.Center) { Icon(t.icon, null, Modifier.size(23.dp), tint = if (t.active) Color(0xFF7A3E8E) else if (t.ready) Look.Accent else Look.InkSoft.copy(alpha = .45f)) }
    }
}

/**
 * Keys 1..[n]. [left] says how many of a number are still to place; at 0 the key rests and shows a tick.
 * A tap writes, holding a key keeps that number in hand ([held]) so that cells can be tapped one after another.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun NumberPad(modifier: Modifier, n: Int, perRow: Int, keyHeight: Dp, left: (Int) -> Int, held: Int?, pencil: Boolean, ready: Boolean, name: (Int) -> String, onHold: (Int) -> Unit, onTap: (Int) -> Unit, counts: Boolean = true, face: DrawScope.(v: Int, at: Offset, size: Float, alpha: Float) -> Unit) {
    val ink = rememberPuzzleInk()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        (1..n).chunked(perRow).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(if (n > 6 && perRow > 6) 4.dp else 7.dp)) {
                for (v in row) {
                    val touch = remember { MutableInteractionSource() }; val more = left(v); val on = held == v; val up by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = .5f, stiffness = 500f)); val pen by animateFloatAsState(if (pencil) 1f else 0f, tween(180))
                    val cream = Look.Cream; val deep = Look.CreamDeep; val soft = Look.InkSoft; val edge = lerp(Look.CreamDeep, Look.Ink, if (Look.dark) .10f else .16f); val leaf = Look.Leaf; val words = Look.Ink
                    Canvas(Modifier.weight(1f).height(keyHeight).pressSink(touch).combinedClickable(touch, null, enabled = ready, onLongClickLabel = "Keep in hand", onLongClick = { onHold(v) }) { onTap(v) }
                        .semantics { contentDescription = "${name(v)}${if (!counts) "" else if (more > 0) ", $more left" else ", all placed"}${if (on) ", in hand" else ""}" }) {
                        val r = CornerRadius(minOf(size.width, size.height) * .28f); val rest = counts && more <= 0; val lift = up * size.height * .06f; val foot = 3.dp.toPx()
                        drawRoundRect(Color.Black.copy(alpha = .16f), Offset(0f, foot * 1.1f), size, r)
                        drawRoundRect(if (on) Color(0xFFD9962B) else edge, Offset(0f, -lift), size, r)
                        drawRoundRect(if (on) Look.Honey else lerp(cream, deep, if (rest) .6f else 0f), Offset(0f, -lift), Size(size.width, size.height - foot), r)
                        val a = if (rest && !on) .38f else 1f; val h = size.height - foot
                        if (!counts) { face(v, Offset(size.width / 2, h * .50f - lift), minOf(size.width * .86f, h * .66f) * (1f - .24f * pen), a); if (pen > .01f) drawLine(Color(0xFF5B8FD6).copy(alpha = pen), Offset(size.width * .30f, h * .84f - lift), Offset(size.width * .70f, h * .84f - lift), 2.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round); return@Canvas }
                        face(v, Offset(size.width / 2, h * .40f - lift), minOf(size.width * .86f, h * .62f) * (1f - .24f * pen), a)
                        if (pen > .01f) drawLine(Color(0xFF5B8FD6).copy(alpha = pen), Offset(size.width * .30f, h * .70f - lift), Offset(size.width * .70f, h * .70f - lift), 2.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round)
                        val foot2 = Offset(size.width / 2, h * .84f - lift); val small = minOf(13.dp.toPx(), h * .26f)
                        if (rest) drawTick(foot2, small * .46f, leaf) else with(ink) { word("$more", foot2, small, if (on) Color(0xFF6B4311) else soft, FontWeight.Bold) }
                    }
                }
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

internal fun DrawScope.drawTick(c: Offset, q: Float, color: Color, k: Float = 1f) {
    val a = c + Offset(-q, 0f); val b = c + Offset(-q * .2f, q * .8f); val e = c + Offset(q * 1.2f, -q); val w = q * .5f; val cap = androidx.compose.ui.graphics.StrokeCap.Round
    val p = (k * 3f).coerceIn(0f, 1f); drawLine(color, a, a + (b - a) * p, w, cap); if (k > .33f) drawLine(color, b, b + (e - b) * ((k - .33f) / .67f).coerceIn(0f, 1f), w, cap)
}

/** What a tap does: the [left] or the [right] thing, each with a small drawing. */
@Composable
internal fun ModeSwitch(rightOn: Boolean, left: String, right: String, high: Dp, onChange: (Boolean) -> Unit, icon: DrawScope.(right: Boolean) -> Unit) {
    val k by animateFloatAsState(if (rightOn) 1f else 0f, spring(dampingRatio = .72f, stiffness = 520f)); val honey = Look.Honey
    Surface(Modifier.fillMaxWidth().height(high), shape = RoundedCornerShape(20.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 6.dp) {
        Box {
            Canvas(Modifier.fillMaxSize()) { val p = 5.dp.toPx(); val w = size.width / 2 - p; drawRoundRect(honey, Offset(p + (size.width / 2 - p) * k, p), Size(w, size.height - 2 * p), CornerRadius(15.dp.toPx())) }
            Row(Modifier.fillMaxSize()) { for (m in listOf(false, true)) Surface(onClick = { onChange(m) }, modifier = Modifier.weight(1f).fillMaxHeight().semantics { selected = m == rightOn }, shape = RoundedCornerShape(16.dp), color = Color.Transparent) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    val compact = LocalDensity.current.fontScale >= 1.25f && maxOf(left.length, right.length) > 6
                    if (!compact) Canvas(Modifier.size(34.dp)) { icon(m) }
                    Text(if (m) right else left, Modifier.padding(start = if (compact) 0.dp else 8.dp),
                        fontSize = if (compact) 15.sp else 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.Black, color = if (m == rightOn) Color(0xFF3F1B45) else Look.Ink)
                }
            } }
        }
    }
}

/** While [words] is set, a lamp and one sentence lie over the pad and tools. The board stays in full view. */
@Composable
internal fun HintOver(words: String?, action: String, onDo: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    var last by remember { mutableStateOf("") }; var lastAction by remember { mutableStateOf("") }; if (words != null) { last = words; lastAction = action }
    val k by animateFloatAsState(if (words != null) 1f else 0f, spring(dampingRatio = .8f, stiffness = 520f))
    Box(modifier) {
        // Keep the pad measured but remove obscured actions from the accessibility tree.
        val pad = if (words == null) Modifier else Modifier.clearAndSetSemantics { }
        Box(pad.graphicsLayer { alpha = 1f - .9f * k }) { content() }
        if (k > .01f) Surface(
            Modifier.matchParentSize().graphicsLayer { alpha = k.coerceIn(0f, 1f); translationY = (1f - k) * 26.dp.toPx() }.pointerInput(Unit) { detectTapGestures { } },
            shape = RoundedCornerShape(24.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 12.dp
        ) {
            Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 9.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(38.dp).clip(CircleShape).background(Look.Honey), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Lightbulb, null, Modifier.size(24.dp), tint = Color(0xFF6B4311)) }
                    Text(last, Modifier.weight(1f).verticalScroll(rememberScrollState()), fontSize = 15.sp, lineHeight = 19.5.sp, fontWeight = FontWeight.SemiBold)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LookButton("I'll do it", Modifier.weight(1f), quiet = true, height = 42.dp, onClick = onClose)
                    LookButton(lastAction, Modifier.weight(1.15f), height = 42.dp, onClick = onDo)
                }
            }
        }
    }
}

/** A card over the whole game for switches and choices. */
@Composable
internal fun OptionsSheet(open: Boolean, title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val k by animateFloatAsState(if (open) 1f else 0f, spring(dampingRatio = .78f, stiffness = 480f)); if (k < .01f) return
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = k.coerceIn(0f, 1f) }.background(Color(0xFF1C0F26).copy(alpha = .55f)).clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Close") { onClose() }, contentAlignment = Alignment.Center) {
        LookCard(Modifier.padding(18.dp).widthIn(max = 400.dp).fillMaxWidth().graphicsLayer { scaleX = .9f + .1f * k; scaleY = scaleX }.pointerInput(Unit) { detectTapGestures { } }, radius = 28.dp) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) { Text(title, Modifier.weight(1f).padding(start = 4.dp), fontSize = 21.sp, lineHeight = 26.sp, fontWeight = FontWeight.Black); LookIcon(Icons.Rounded.Close, "Close", plain = true, onClick = onClose) }
                content()
            }
        }
    }
}

@Composable
internal fun SwitchRow(label: String, about: String, on: Boolean, onChange: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(16.dp)).clickable { onChange(!on) }.padding(horizontal = 4.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) { Text(label, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold); Text(about, fontSize = 13.sp, lineHeight = 17.sp, color = Look.InkSoft) }
        Switch(on, null, colors = SwitchDefaults.colors(checkedTrackColor = Look.Plum, checkedThumbColor = Color.White, uncheckedTrackColor = Look.CreamDeep, uncheckedThumbColor = Look.InkSoft, uncheckedBorderColor = Look.InkSoft.copy(alpha = .4f)))
    }

/** A question with a few answers, such as how hard Endless should be. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChoiceRow(label: String, about: String, options: List<String>, selected: Int, onPick: (Int) -> Unit) = Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 5.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Column { Text(label, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold); if (about.isNotEmpty()) Text(about, fontSize = 13.sp, lineHeight = 17.sp, color = Look.InkSoft) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { i, o -> Surface(onClick = { onPick(i) }, modifier = Modifier.height(42.dp), shape = CircleShape, color = if (i == selected) Look.Plum else Look.CreamDeep, contentColor = if (i == selected) Color.White else Look.Ink) { Box(Modifier.padding(horizontal = 15.dp), contentAlignment = Alignment.Center) { Text(o, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, textAlign = TextAlign.Center) } } }
    }
}

// ==================== WELL DONE ====================

/** A hop that runs outwards from one cell. [lift] gives 0..1 for a cell right now; read it while drawing. */
@Stable
internal class BoardWave {
    private val time = Animatable(99f); private var x = 0f; private var y = 0f; private var only: Set<Int>? = null; private var across = 1
    val running get() = time.value < 98f
    /** [cells] limits the hop to some cells (a finished row), null means all. [step] is the wait in seconds from one cell to the next. */
    suspend fun run(from: Int, columns: Int, cells: Set<Int>? = null, step: Float = .055f) {
        x = (from % columns).toFloat(); y = (from / columns).toFloat(); only = cells; across = columns; val long = HOP + step * columns * 1.5f; gap = step
        time.snapTo(0f); time.animateTo(long, tween((long * 1000).toInt(), easing = LinearEasing)); time.snapTo(99f)
    }
    private var gap = .055f
    fun lift(cell: Int): Float {
        val t = time.value; if (t > 98f || only?.contains(cell) == false) return 0f
        val k = ((t - hypot(cell % across - x, cell / across - y) * gap) / HOP); return if (k <= 0f || k >= 1f) 0f else sin(k * PI.toFloat())
    }
    private companion object { const val HOP = .46f }
}

// ==================== DRAWING ====================

/** Writes numbers and short words in a Canvas. Sizes are in pixels, so the board keeps its looks whatever text size the phone uses. */
internal class PuzzleInk(private val measurer: TextMeasurer) {
    private val kept = HashMap<Triple<String, Int, Int>, TextLayoutResult>()
    fun DrawScope.word(text: String, at: Offset, px: Float, color: Color, weight: FontWeight = FontWeight.Bold, alpha: Float = 1f) {
        if (px < 1f || alpha <= .01f) return
        val m = kept.getOrPut(Triple(text, (px * 2).toInt(), weight.weight)) { measurer.measure(text, TextStyle(fontSize = (px / density / fontScale).sp, fontWeight = weight), softWrap = false, maxLines = 1) }
        drawText(m, color, at - Offset(m.size.width / 2f, m.size.height / 2f), alpha)
    }
}

@Composable
internal fun rememberPuzzleInk(): PuzzleInk { val m = rememberTextMeasurer(0); return remember(m) { PuzzleInk(m) } }

/** The colours of a paper board by day and by night. */
internal object Paper {
    val sheet get() = if (Look.dark) Color(0xFF2E2449) else Color(0xFFFFFCF5)
    val shade get() = if (Look.dark) Color(0xFF382C58) else Color(0xFFF8EFE2)
    val line get() = if (Look.dark) Color(0xFF55467A) else Color(0xFFDCCBC0)
    val bold get() = if (Look.dark) Color(0xFFA992D2) else Color(0xFF73506C)
    val ink get() = if (Look.dark) Color(0xFFFBF0E2) else Color(0xFF3A2140)
    val pen get() = if (Look.dark) Color(0xFF8FC7FF) else Color(0xFF2566C4)
    val picked get() = if (Look.dark) Color(0xFF8C62D6) else Color(0xFFFFD466)
    val near get() = if (Look.dark) Color(0xFF43366A) else Color(0xFFFDEFCF)
    val same get() = if (Look.dark) Color(0xFF33639A) else Color(0xFFC7DFFB)
    val wrong get() = if (Look.dark) Color(0xFFFF8CA3) else Color(0xFFD2264F)
    val wrongFill get() = if (Look.dark) Color(0xFF6B2A48) else Color(0xFFFBD5DC)
    val proof get() = if (Look.dark) Color(0xFF2E6B57) else Color(0xFFCDEFD9)
    val answer get() = if (Look.dark) Color(0xFF3FA57E) else Color(0xFF7FD9A6)
}

private val Grain = kotlin.random.Random(4).let { r -> List(26) { Triple(r.nextFloat(), r.nextFloat() * .05f - .025f, r.nextFloat()) } }

/** A bevelled wooden frame with grain. [thick] is how wide the wood is; draw the sheet inside it. */
internal fun DrawScope.drawWoodFrame(radius: Float, thick: Float, area: Size = size, topLeft: Offset = Offset.Zero) {
    val dark = Look.dark; val light = if (dark) Color(0xFF8A5A3C) else Color(0xFFE3B27A); val mid = if (dark) Color(0xFF6A4029) else Color(0xFFCB935A); val low = if (dark) Color(0xFF442617) else Color(0xFFA56C3C); val r = CornerRadius(radius)
    for (i in 3 downTo 1) drawRoundRect(Color.Black.copy(alpha = .07f), topLeft + Offset(thick * .05f * i, thick * .16f * i), area, r)
    drawRoundRect(low, topLeft + Offset(0f, thick * .12f), area, r)
    drawRoundRect(Brush.linearGradient(listOf(light, mid, lerp(mid, low, .35f)), topLeft, topLeft + Offset(area.width, area.height)), topLeft, area, r)
    val shape = Path().apply { addRoundRect(RoundRect(topLeft.x, topLeft.y, topLeft.x + area.width, topLeft.y + area.height, r)) }
    clipPath(shape) {
        for ((p, bend, w) in Grain) {
            val y = topLeft.y + area.height * p
            val line = Path().apply { moveTo(topLeft.x, y); cubicTo(topLeft.x + area.width * .3f, y + area.height * bend, topLeft.x + area.width * .7f, y - area.height * bend, topLeft.x + area.width, y + area.height * bend * .5f) }
            drawPath(line, low.copy(alpha = .10f + .14f * w), style = Stroke(thick * (.03f + .08f * w)))
        }
    }
    drawRoundRect(Color.White.copy(alpha = if (dark) .18f else .50f), topLeft + Offset(thick * .05f, thick * .05f), Size(area.width - thick * .10f, area.height - thick * .10f), r, style = Stroke(thick * .07f))
    val o = thick * .86f; drawRoundRect(low.copy(alpha = .75f), topLeft + Offset(o, o), Size(area.width - 2 * o, area.height - 2 * o), CornerRadius((radius - thick * .7f).coerceAtLeast(thick * .3f)))
}

/** A sheet of soft paper with a shadow along its upper and left edge, as if it lies a little deeper than the frame. */
internal fun DrawScope.drawPaperSheet(topLeft: Offset, area: Size, radius: Float) {
    drawRoundRect(Paper.sheet, topLeft, area, CornerRadius(radius))
}
internal fun DrawScope.drawInnerShade(topLeft: Offset, area: Size, radius: Float, depth: Float) {
    val shape = Path().apply { addRoundRect(RoundRect(topLeft.x, topLeft.y, topLeft.x + area.width, topLeft.y + area.height, CornerRadius(radius))) }
    clipPath(shape) {
        val c = Color(0xFF3A1E14).copy(alpha = if (Look.dark) .40f else .20f)
        drawRect(Brush.verticalGradient(listOf(c, Color.Transparent), topLeft.y, topLeft.y + depth), topLeft, Size(area.width, depth))
        drawRect(Brush.horizontalGradient(listOf(c.copy(alpha = c.alpha * .7f), Color.Transparent), topLeft.x, topLeft.x + depth), topLeft, Size(depth, area.height))
    }
}

internal fun smooth(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

/** Draws once into a picture of [px] by [px], to be stamped many times with drawImage. */
internal fun makeSprite(px: Int, density: androidx.compose.ui.unit.Density, draw: DrawScope.() -> Unit): ImageBitmap {
    val out = ImageBitmap(px.coerceAtLeast(1), px.coerceAtLeast(1))
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(out), Size(px.toFloat(), px.toFloat()), draw); return out
}

// ==================== BIG BOARDS ====================

/**
 * Where a board of [columns] by [rows] cells lies in its window. At zoom 1 the whole board is in view.
 * Read [cell] (pixels) and [corner] while drawing; use [cellAt] for touches.
 */
@Stable
internal class PanZoom(val columns: Int, val rows: Int) {
    var view by mutableStateOf(Size.Zero); private set
    var zoom by mutableStateOf(1f); private set
    private var pan by mutableStateOf(Offset.Zero)
    val fit get() = minOf(view.width / columns, view.height / rows)
    val cell get() = fit * zoom
    /** The closest look: a cell of about 64 dp, but always some way in. */
    var most by mutableStateOf(1f); private set
    val corner get() = Offset(place(pan.x, view.width, columns * cell), place(pan.y, view.height, rows * cell))
    private fun place(p: Float, room: Float, long: Float) = if (long <= room) (room - long) / 2 else p.coerceIn(room - long, 0f)

    /** Call when the window's size is known. Starts close enough for a fingertip when cells would be smaller than [least]. */
    fun fitTo(size: Size, least: Float, good: Float, biggest: Float) { if (size == view) return; view = size; most = maxOf(1f, biggest / fit); zoom = if (fit < least) (good / fit).coerceAtMost(most) else 1f; pan = (Offset(size.width, size.height) - Offset(columns * cell, rows * cell)) / 2f }
    fun move(by: Offset) { pan = corner + by; pan = corner }
    fun zoomBy(k: Float, at: Offset) { val c = corner; val z = (zoom * k).coerceIn(1f, most); val real = z / zoom; zoom = z; pan = at - (at - c) * real; pan = corner }
    /** Brings a cell into view if it lies outside or at the edge. */
    fun show(i: Int) { val c = corner + Offset((i % columns + .5f) * cell, (i / columns + .5f) * cell); val m = cell * 1.2f; move(Offset(if (c.x < m) m - c.x else if (c.x > view.width - m) view.width - m - c.x else 0f, if (c.y < m) m - c.y else if (c.y > view.height - m) view.height - m - c.y else 0f)) }
    fun cellAt(p: Offset): Int? { val q = (p - corner) / cell; val x = kotlin.math.floor(q.x).toInt(); val y = kotlin.math.floor(q.y).toInt(); return if (x in 0 until columns && y in 0 until rows) y * columns + x else null }
    fun centre(i: Int) = corner + Offset((i % columns + .5f) * cell, (i / columns + .5f) * cell)
}

/** [onDown] on touch, then one of [onTap] or [onHold] (also a right click). Dragging moves a zoomed board, two fingers or the wheel zoom it. */
internal fun Modifier.boardTouch(key: Any?, pz: PanZoom, onDown: (Int?) -> Unit, onTap: (Int) -> Unit, onHold: (Int) -> Unit): Modifier = pointerInput(key, pz) {
    awaitEachGesture {
        val down = awaitFirstDown(); down.consume(); val cell = pz.cellAt(down.position); val second = currentEvent.buttons.isSecondaryPressed
        if (second) { if (cell != null) onHold(cell); while (currentEvent.changes.any { it.pressed }) awaitPointerEvent(); return@awaitEachGesture }
        onDown(cell); var moved = Offset.Zero; var dragging = false; var held = false; val until = down.uptimeMillis + 330L; var now = down.uptimeMillis
        while (true) {
            val e = if (dragging || held) awaitPointerEvent() else withTimeoutOrNull((until - now).coerceAtLeast(1L)) { awaitPointerEvent() }
            if (e == null) { held = true; onDown(null); if (cell != null) onHold(cell); continue }
            now = e.changes.maxOf { it.uptimeMillis }
            if (e.changes.none { it.pressed }) break
            if (held) { e.changes.forEach { it.consume() }; continue }
            val fingers = e.changes.count { it.pressed }
            if (fingers >= 2) { if (!dragging) { dragging = true; onDown(null) }; pz.zoomBy(e.calculateZoom(), e.calculateCentroid()); pz.move(e.calculatePan()) }
            else { val by = e.calculatePan(); moved += by; if (!dragging && moved.getDistance() > viewConfiguration.touchSlop * 1.2f) { dragging = true; onDown(null); pz.move(moved) } else if (dragging) pz.move(by) }
            e.changes.forEach { it.consume() }
        }
        onDown(null)
        if (!held && cell != null && (!dragging || moved.getDistance() < pz.cell * .3f && pz.zoom <= 1f)) onTap(cell)
    }
}.pointerInput(pz) {
    awaitPointerEventScope { while (true) { val e = awaitPointerEvent(); if (e.type == PointerEventType.Scroll) { val c = e.changes.first(); pz.zoomBy(if (c.scrollDelta.y < 0) 1.15f else 1f / 1.15f, c.position); c.consume() } } }
}
