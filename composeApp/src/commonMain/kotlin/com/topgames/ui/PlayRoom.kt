package com.topgames.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import kotlinx.coroutines.delay
import kotlin.random.Random

private val colours = listOf(0xFFFFCF77, 0xFF87E0C5, 0xFFEEAFE8, 0xFF81D6FA, 0xFFFFA883, 0xFFE0D1FC)
private val white = Color(0xFFFFFCF1)

@Composable
internal fun PlayRoomCard(room: PlayTable, open: () -> Unit) {
    Surface(onClick = open, color = white, shape = RoundedCornerShape(22.dp), shadowElevation = 2.dp) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().height(94.dp).background(Color(colours[room.ordinal])).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                LearnerArt(LearningTile(Picture.FACE, room.art), Modifier.size(65.dp))
                Icon(when (room) {
                    PlayTable.CALL -> Icons.Rounded.Call
                    PlayTable.DRAW -> Icons.Rounded.Brush
                    PlayTable.ECHO -> Icons.Rounded.MusicNote
                }, null, Modifier.size(40.dp).background(white, CircleShape).padding(7.dp), tint = forestInk)
            }
            Text(room.label, Modifier.padding(6.dp), fontWeight = FontWeight.Black, fontSize = 16.sp, color = forestInk)
            Text(if (room == PlayTable.ECHO) "Listen & repeat" else "Free play", Modifier.padding(bottom = 8.dp),
                fontWeight = FontWeight.Bold, fontSize = 13.sp, color = forestInk)
        }
    }
}

@Composable
internal fun PlayRoom(room: PlayTable, store: TopGamesStore, reduce: Boolean, exit: () -> Unit) {
    var version by remember(room) { mutableIntStateOf(0) }
    val state by store.state.collectAsState()
    val slot = practiceKey(room.name)
    val practice = slot in state.config.endlessGames
    val marks = remember(room, version) { mutableStateListOf<Mark>() }
    var number by remember(room, version) { mutableStateOf("") }
    val instruction = when (room) {
        PlayTable.DRAW -> "Choose a colour and draw. Tap Mirror to draw on both sides. Undo removes the last stroke."
        PlayTable.CALL -> "Tap the numbers to play notes. The paw changes your animal friend. The cross clears the numbers."
        PlayTable.ECHO -> "Watch the animals light up, then tap them in the same order. Tap Hint to hear the tune again."
    }
    if (room == PlayTable.ECHO) {
        val saved = state.config.learnerSteps[if (practice) slot else room.name] ?: 0L
        key(room, version, practice) {
            EchoKeys(store, reduce, saved.coerceAtLeast(0L), practice, instruction, exit) {
                if (practice) store.restartPractice(room.name)
                version++
            }
        }
        return
    }
    ActivityFrame(id = room.name, title = room.label, store = store, place = "Free play",
        help = instruction, hint = null, onRestart = { version++ }, exit = exit,
        undo = when {
            room == PlayTable.DRAW && marks.isNotEmpty() -> ({
                val last = marks.lastOrNull()?.stroke
                marks.removeAll { it.stroke == last }
            })
            room == PlayTable.CALL && number.isNotEmpty() -> ({ number = number.dropLast(1) })
            else -> null
        }) {
    key(version) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        when (room) {
            PlayTable.DRAW -> GlowBook(marks)
            PlayTable.ECHO -> Unit
            PlayTable.CALL -> {
                var friend by remember { mutableIntStateOf(0) }
                var ringing by remember { mutableStateOf(false) }
                val size by animateFloatAsState(if (ringing && !reduce) 1.12f else 1f, tween(120))
                LaunchedEffect(number) {
                    if (number.isNotEmpty()) {
                        ringing = true
                        delay(220)
                        ringing = false
                    }
                }
                LearnerArt(LearningTile(Picture.FACE, friend), Modifier.size(134.dp).scale(size))
                Text(number.ifEmpty { "Tap a number" }, fontWeight = FontWeight.Black, color = forestInk, fontSize = 24.sp)
                for (row in 0..3) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (col in 0..2) {
                            val key = row * 3 + col
                            val digit = (key + 1) % 10
                            Surface(onClick = {
                                if (key == 9) number = ""
                                else {
                                    val value = if (key == 10) 0 else digit
                                    if (key != 11) number = (number + value).takeLast(6)
                                    friend = (friend + value % 5 + 1) % 6
                                    store.rewardLearner(if (key == 11) friend else value)
                                }
                            }, shape = RoundedCornerShape(28.dp), color = if (key < 9) Color(colours[key % 6]) else white,
                                modifier = Modifier.weight(1f).height(75.dp), shadowElevation = 3.dp) {
                                Box(contentAlignment = Alignment.Center) {
                                    when (key) {
                                        9 -> Icon(Icons.Rounded.Clear, "Clear", tint = forestInk)
                                        11 -> Icon(Icons.Rounded.Pets, "New friend", tint = forestInk)
                                        else -> Text(if (key == 10) "0" else digit.toString(), fontWeight = FontWeight.Black, fontSize = 30.sp, color = forestInk)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    }
    }
}

@Composable
private fun EchoKeys(
    store: TopGamesStore, reduce: Boolean, saved: Long, practice: Boolean,
    instruction: String, exit: () -> Unit, restart: () -> Unit
) {
    var level by remember { mutableLongStateOf(saved) }
    val sequence = remember(level) { echoSequence(level, practice) }
    var replay by remember { mutableIntStateOf(0) }
    var position by remember(level) { mutableIntStateOf(0) }
    var active by remember(level) { mutableIntStateOf(-1) }
    var playing by remember(level) { mutableStateOf(true) }
    var tryAgain by remember(level) { mutableStateOf(false) }
    val won = position == sequence.size
    LaunchedEffect(level, replay) {
        playing = true
        position = 0
        delay(450)
        for (note in sequence) {
            active = note
            store.rewardLearner(note)
            delay(690L - minOf(260L, level * 12))
            active = -1
            delay(170)
        }
        playing = false
    }
    LaunchedEffect(won, level) {
        if (won && practice) {
            delay(950)
            level++
        }
    }
    ActivityFrame(
        id = PlayTable.ECHO.name, title = PlayTable.ECHO.label, store = store,
        place = if (practice) "Endless" else "Level ${level+1}",
        help = instruction, onRestart = restart, exit = exit, practice = practice,
        undo = if (!playing && !won && (position > 0 || tryAgain)) ({
            if (!tryAgain && position > 0) position--
            tryAgain = false
        }) else null,
        hint = if (!playing && !won) ({ tryAgain = false; playing = true; replay++ }) else null
    ) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(if (won && !practice) "Level ${level+1} complete" else "${sequence.size} notes", fontWeight = FontWeight.Black, color = forestInk, fontSize = 22.sp)
            Text(when {
                won -> "Beautiful!"
                playing -> "Watch the band"
                tryAgain -> "Try the next note again"
                else -> "Your turn"
            }, color = forestInk, fontWeight = FontWeight.Bold, fontSize = 19.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                sequence.indices.forEach { i ->
                    Box(Modifier.size(16.dp).background(if (i < position) forestInk else white, CircleShape))
                }
            }
            for (row in 0..1) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    repeat(2) { col ->
                        val i = row * 2 + col
                        val lit = active == i
                        val scale by animateFloatAsState(if (lit && !reduce) 1.08f else 1f, tween(120))
                        Surface(onClick = {
                            if (!playing && !won) {
                                store.rewardLearner(i)
                                tryAgain = sequence[position] != i
                                if (!tryAgain) {
                                    position++
                                    if (position == sequence.size) store.advanceEcho(level, practice)
                                }
                            }
                        }, enabled = !playing && !won, modifier = Modifier.weight(1f).height(136.dp).scale(scale),
                            shape = RoundedCornerShape(24.dp), color = if (lit) forestInk else Color(colours[i])) {
                            Box(contentAlignment = Alignment.Center) {
                                LearnerArt(LearningTile(Picture.FACE, i), Modifier.size(98.dp))
                                if (lit) Icon(Icons.Rounded.MusicNote, "Playing", Modifier.align(Alignment.TopEnd).padding(8.dp), tint = white)
                            }
                        }
                    }
                }
            }
            if (won && !practice) Button(onClick = { level++ }, modifier = Modifier.heightIn(min = 52.dp)) {
                Text("Next level")
            }
        }
    }
}

private data class Mark(val from: Offset, val to: Offset, val color: Color, val mirror: Boolean, val stroke: Int)

@Composable
private fun GlowBook(marks: androidx.compose.runtime.snapshots.SnapshotStateList<Mark>) {
    var pen by remember { mutableIntStateOf(0) }
    var mirror by remember { mutableStateOf(false) }
    var stroke by remember { mutableIntStateOf(0) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        colours.forEachIndexed { i, c ->
            val name = listOf("Gold","Mint","Pink","Blue","Coral","Purple")[i]
            Surface(onClick = { pen = i }, shape = CircleShape, color = Color(c),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).padding(2.dp).semantics { contentDescription = name }) {
                if (pen == i) Icon(Icons.Rounded.Check, "Selected", tint = forestInk, modifier = Modifier.padding(7.dp))
            }
        }
    }
    Canvas(Modifier.fillMaxWidth().aspectRatio(.95f).background(Color(0xFF14254B), RoundedCornerShape(20.dp))
        .semantics { contentDescription = "Draw here" }
        .pointerInput(pen, mirror) {
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                stroke++
                fun keep(point: Offset) = Offset((point.x / size.width).coerceIn(.04f,.96f), (point.y / size.height).coerceIn(.04f,.96f))
                var previous = keep(down.position)
                fun line(to: Offset) {
                    if (marks.size >= 3200) marks.removeRange(0, 400)
                    marks.add(Mark(previous, to, Color(colours[pen]), mirror, stroke))
                    previous = to
                }
                line(previous)
                do {
                    val p = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    val next = keep(p.position)
                    if (next != previous) line(next)
                    p.consume()
                } while (p.pressed)
            }
        }) {
        fun pixel(p: Offset, flip: Boolean) = Offset(size.width * if (flip) 1f-p.x else p.x, size.height*p.y)
        for (m in marks) repeat(if (m.mirror) 2 else 1) { side ->
            val a = pixel(m.from, side == 1)
            val b = pixel(m.to, side == 1)
            for (i in 0..2) {
                val width = (if (i == 0) 20f else if (i == 1) 10f else 4f) * density
                val ink = if (i == 2) white else m.color.copy(alpha = if (i == 0) .13f else .75f)
                if (a == b) drawCircle(ink, width/2, a) else drawLine(ink, a, b, width, StrokeCap.Round)
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = mirror, onClick = { mirror = !mirror }, label = { Text("Mirror") })
    }
}
