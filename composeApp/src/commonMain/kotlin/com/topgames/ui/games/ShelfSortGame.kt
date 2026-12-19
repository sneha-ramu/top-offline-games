package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.topgames.core.TopGamesStore
import com.topgames.core.games.ShelfSort
import com.topgames.core.games.Shelves
import com.topgames.ui.Look
import com.topgames.ui.LookButton
import kotlin.math.PI
import kotlin.math.sin

private val objects = listOf("button", "bow", "paint", "cushion", "wool", "teacup")

private data class Transfer(val from: Int, val to: Int, val kind: Int)

@Composable
internal fun ShelfSortGame(keep: RoomKeep, store: TopGamesStore, reduced: Boolean,
                           save: (RoomKeep) -> Unit, close: () -> Unit) {
    // Freeze the displayed level through the celebration. The next deal and
    // the earned star are saved together on the final legal move.
    var level by remember { mutableLongStateOf(keep.shelfLevel.coerceAtLeast(1L)) }
    val initial = remember(level) { ShelfSort.deal(level) }
    var board by remember(level) { mutableStateOf(keep.shelves.takeIf {
        ShelfSort.valid(it, level) && !ShelfSort.cleared(it)
    } ?: initial) }
    var source by remember(level) { mutableIntStateOf(-1) }
    var transfer by remember(level) { mutableStateOf<Transfer?>(null) }
    val history = remember(level) { mutableStateListOf<Shelves>() }
    val motion = remember(transfer) { Animatable(0f) }
    var prompt by remember(level) { mutableStateOf("") }
    val done = ShelfSort.cleared(board)
    val flight = transfer
    LaunchedEffect(flight) {
        if (flight == null) return@LaunchedEffect
        motion.snapTo(0f)
        if (!reduced) motion.animateTo(1f, tween(285))
        transfer = null
        store.playClip(if (done) "garden_reveal.wav" else "wood_piece_lift.wav", if (done) 3 else 1, .65f)
    }
    fun pick(row: Int) {
        if (transfer != null || ShelfSort.cleared(board)) return
        prompt = ""
        if (source == row) { source = -1; return }
        if (source < 0) {
            if (board[row].isEmpty()) { prompt = "Pick a shelf with something on it."; return }
            source = row
            store.playTap()
            return
        }
        if (board[row].size == ShelfSort.slots) {
            prompt = "That shelf is full. Choose a gap."
            return
        }
        val next = ShelfSort.move(board, source, row)
        transfer = Transfer(source, row, board[source].last())
        source = -1
        if (history.size >= 64) history.removeAt(0)
        history.add(board)
        board = next
        save(if (ShelfSort.cleared(next)) keep.copy(stars = keep.stars + 1,
            shelfLevel = if (level == Long.MAX_VALUE) 1L else level + 1, shelves = emptyList())
        else keep.copy(shelves = next))
    }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp), contentAlignment = Alignment.Center) {
            val rowHeight = ((maxHeight - 268.dp) / board.size).coerceIn(58.dp, 96.dp)
            Column(Modifier.widthIn(max = 430.dp).fillMaxWidth()
                .background(Look.Cream, RoundedCornerShape(26.dp))
                .verticalScroll(rememberScrollState()).padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Shelf sort  ·  Level $level", color = Look.Ink, fontWeight = FontWeight.Black, fontSize = 21.sp)
                Text(when {
                    done -> "Shelves tidy! You earned a decorating star."
                    prompt.isNotEmpty() -> prompt
                    source >= 0 -> "Choose a shelf with a gap. Tap again to put it back."
                    else -> "Tap a shelf to lift its last item. Group three of a kind."
                }, color = Look.Ink, fontSize = 15.sp, lineHeight = 19.sp, minLines = 2, textAlign = TextAlign.Center)
                Box(Modifier.fillMaxWidth().height(rowHeight * board.size)
                    .background(Color(0xFF61364A), RoundedCornerShape(18.dp)).padding(horizontal = 9.dp)) {
                    Canvas(Modifier.matchParentSize()) {
                        drawShelves(board, source, flight, motion.value)
                    }
                    Column(Modifier.fillMaxSize()) {
                        board.forEachIndexed { i, row ->
                            val contents = row.joinToString { objects[it] }.ifEmpty { "empty" }
                            Box(Modifier.fillMaxWidth().weight(1f).semantics {
                                contentDescription = "Shelf ${i+1}, $contents" +
                                    if (i == source) ", selected" else if (ShelfSort.full(row)) ", complete" else ""
                            }.clickable(enabled = flight == null && !done, role = Role.Button) { pick(i) })
                        }
                    }
                }
                if (done) {
                    LookButton("Next shelf", Modifier.fillMaxWidth()) {
                        if (transfer == null) level = keep.shelfLevel
                    }
                } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    fun replace(next: Shelves) {
                        board = next
                        source = -1
                        prompt = ""
                        save(keep.copy(shelves = next))
                    }
                    LookButton("Undo", Modifier.weight(1f), quiet = true, height = 48.dp) {
                        if (transfer == null) {
                            if (history.isNotEmpty()) replace(history.removeAt(history.lastIndex))
                            else { source = -1; prompt = "No moves to undo yet." }
                        }
                    }
                    LookButton("Reset", Modifier.weight(1f), quiet = true, height = 48.dp) {
                        if (transfer == null && board != initial) { history.add(board); replace(initial) }
                    }
                }
                LookButton(if (done) "Decorate room" else "Back to room", Modifier.fillMaxWidth(), height = 50.dp) { close() }
            }
        }
    }
}

private fun DrawScope.drawShelves(board: Shelves, source: Int, flight: Transfer?, t: Float) {
    val w = size.width
    val h = size.height / board.size
    val unit = minOf(w / 3.6f, h * .84f)
    val wood = Brush.verticalGradient(listOf(Color(0xFFFFCB87), Color(0xFFB85F3C)))
    fun at(i: Int, j: Int) = Offset(w * (.2f + .3f * j), (i + .46f) * h)
    for ((i, row) in board.withIndex()) {
        val y = i * h
        val complete = ShelfSort.full(row)
        val selected = i == source
        val base = when { selected -> Color(0xFF513266); complete -> Color(0xFF145E58); else -> Color(0xFF793E39) }
        drawRoundRect(Brush.verticalGradient(listOf(base, base.copy(alpha = .42f)), y, y + h),
            Offset(0f, y + h * .04f), Size(w, .91f*h), CornerRadius(h * .12f))
        drawRoundRect(wood, Offset(0f, y + h * .87f), Size(w, .12f*h), CornerRadius(.04f*h))
        drawLine(Color(0xFFFFE7B9), Offset(.01f*w, y + .874f*h), Offset(.99f*w, y + .874f*h), .025f*h)
        for (slot in 0..2) {
            val p = at(i, slot)
            if (slot >= row.size) {
                val ready = source >= 0 && slot == row.size
                drawCircle(if (ready) Color(0xFFFFDC75) else Color(0x50FFEFDB), unit * .29f, p, style = Stroke(unit * .035f))
                if (ready) {
                    val d = Offset(.12f * unit, 0f)
                    drawLine(Color.White, p - d, p + d, unit * .04f)
                    drawLine(Color.White, p - Offset(0f, d.x), p + Offset(0f, d.x), unit * .04f)
                }
            } else if (flight?.to != i || slot != row.lastIndex) {
                val lifted = selected && slot == row.lastIndex
                if (lifted) drawCircle(Color(0xFFFFDF84), .48f * unit, p)
                drawRoomTile(row[slot], p - Offset(0f, if (lifted) unit * .08f else 0f), unit * .92f)
            }
        }
        if (complete && flight?.to != i) drawTotStar(Offset(w * .945f, y + .44f*h), minOf(.046f*w, .17f*h), 1f)
    }
    if (flight != null) {
        val arc = sin(t * PI.toFloat())
        val start = at(flight.from, board[flight.from].size)
        val end = at(flight.to, board[flight.to].lastIndex)
        val mid = start + (end - start) * t - Offset(unit * .38f, unit * .28f) * arc
        rotate(12f * arc, mid) { drawRoomTile(flight.kind, mid, unit * (.92f + .16f*arc)) }
    }
}
