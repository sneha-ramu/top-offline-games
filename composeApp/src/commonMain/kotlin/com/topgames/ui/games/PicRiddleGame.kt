package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.PicRiddle
import com.topgames.core.games.PicRiddleState
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// Picture Riddles: a row of stickers on a cork board stands for a word or saying. Spell it with wooden letter tiles.

private val PicTileWood = Color(0xFFF3D9A4)
private val PicTileEdge = Color(0xFFC99A5B)
private val PicGreen = Color(0xFF3BB273)

/** The board behind the riddle: a soft wall with a cork panel and pinned paper, drifting sparkles. */
private fun DrawScope.drawPicRiddleWall(t: Float) {
    val dark = Look.dark
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF2A1E3C), Color(0xFF1A1426)) else listOf(Color(0xFFFFE3C8), Color(0xFFF7C6B0))))
    // Soft polka dots like wallpaper.
    val step = min(size.width, size.height) / 7f
    for (i in 0..(size.width / step).toInt() + 1) for (j in 0..(size.height / step).toInt() + 1) drawCircle(Color.White.copy(alpha = if (dark) .03f else .16f), step * .08f, Offset(i * step + (j % 2) * step / 2, j * step))
    drawBrainMotes(t, 31, 14, if (dark) Color(0xFFFFD27A).copy(alpha = .25f) else Color.White.copy(alpha = .5f), min(size.width, size.height) * .007f, .3f)
}

/** The cork panel the pictures are pinned to. */
private fun DrawScope.drawPicRiddleCork(r: Rect) {
    val cr = CornerRadius(r.height * .12f)
    drawRoundRect(Color.Black.copy(alpha = .18f), r.topLeft + Offset(0f, r.height * .04f), r.size, cr)
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFB9824A), Color(0xFF8E5E33)), r.top, r.bottom), r.topLeft, r.size, cr)
    val inner = Rect(r.left + r.height * .06f, r.top + r.height * .06f, r.right - r.height * .06f, r.bottom - r.height * .06f)
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFD9A86E), Color(0xFFC8925A)), inner.top, inner.bottom), inner.topLeft, inner.size, CornerRadius(r.height * .08f))
    val rng = Random(7); repeat(160) { drawCircle(Color(0xFF8E5E33).copy(alpha = .25f), r.height * (.006f + rng.nextFloat() * .008f), Offset(inner.left + rng.nextFloat() * inner.width, inner.top + rng.nextFloat() * inner.height)) }
}

/** The pictures of a riddle pinned on the cork, each on a white card, bobbing a little. */
private fun DrawScope.drawPicRiddlePictures(pics: List<String>, r0: Rect, t: Float, ink: TextMeasurer, pop: Float) {
    val n = pics.size; val gap = min(r0.height * .1f, r0.width * .06f); val card = min((r0.width - gap * (n + 1)) / n, r0.height * .78f)
    // The cork board hugs its cards, so a tall screen does not leave a wide empty board.
    val corkH = min(r0.height, card * 1.42f + gap); val r = Rect(Offset(r0.left, r0.center.y - corkH / 2), Size(r0.width, corkH))
    drawPicRiddleCork(r)
    val total = card * n + gap * (n - 1); var x = r.center.x - total / 2
    for ((i, p) in pics.withIndex()) {
        val bob = sin(t * 1.6f + i * 1.3f) * card * .02f; val tilt = sin(t * .9f + i * 2.1f) * 3f + (i - (n - 1) / 2f) * 2f
        val c = Offset(x + card / 2, r.center.y + bob); val k = (pop * 1.3f - i * .15f).coerceIn(0f, 1f); val sc = .6f + .4f * (1f - (1f - k) * (1f - k))
        rotate(tilt, c) {
            scale(sc, c) {
                val cardR = Rect(c - Offset(card / 2, card / 2), Size(card, card))
                drawRoundRect(Color.Black.copy(alpha = .2f), cardR.topLeft + Offset(card * .02f, card * .05f), cardR.size, CornerRadius(card * .12f))
                drawRoundRect(Color(0xFFFFFDF8), cardR.topLeft, cardR.size, CornerRadius(card * .12f))
                drawRoundRect(Color(0xFFE9DCCB), cardR.topLeft, cardR.size, CornerRadius(card * .12f), style = Stroke(card * .015f))
                val name = p.substringBefore(':'); val tint = p.substringAfter(':', "").ifEmpty { null }
                drawPicRiddlePicture(name, tint, Rect(cardR.center - Offset(card * .4f, card * .4f), Size(card * .8f, card * .8f)), ink)
                // A pin at the top.
                val pin = Offset(c.x, cardR.top + card * .06f)
                drawCircle(Color.Black.copy(alpha = .25f), card * .055f, pin + Offset(card * .015f, card * .02f))
                drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFF8A8A), Color(0xFFD23C3C)), pin - Offset(card * .015f, card * .015f), card * .06f), card * .05f, pin)
            }
        }
        x += card + gap
    }
}

@Composable
internal fun PicRiddleGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { PicRiddleBoard(game, state, store, endless) }
}

@Composable
private fun PicRiddleBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<PicRiddleState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level) && !it.done }
    var now by remember(session) { mutableStateOf(saved ?: PicRiddle.new(level, endless, Random.nextInt(1, 1_000_000))) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val clock = rememberBrainClock(); val sparks = remember(session) { Sparks() }
    val ink = rememberTextMeasurer(); var cheer by remember(session) { mutableStateOf<String?>(null) }; var boxSize by remember { mutableStateOf(Size(1f, 1f)) }
    val shake = remember { Animatable(0f) }; var shownAt by remember(session) { mutableStateOf(0f) }
    LaunchedEffect(now.riddle, now.seed) { shownAt = clock.value }

    fun settle(n: PicRiddleState) {
        val was = now; now = n
        if (!n.full || was.full && was.slots == n.slots) return
        val c = PicRiddle.check(n); now = c
        if (c.done) {
            store.playClip("pic_right.wav", 0, .7f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            cheer = listOf("You got it!", "Spot on!", "Nicely solved!", "Bright spark!")[c.solved % 4]
            sparks.burst(Offset(boxSize.width / 2, boxSize.height * .3f), Look.Honey, boxSize.width / 9f, 16, 1.1f)
            if (endless) {
                store.updateVaultBestScore(game, c.solved)
                scope.launch { delay(1700); cheer = null; now = PicRiddle.new(1, true, Random.nextInt(1, 1_000_000), c.solved, c.streak, c.riddle) }
            } else {
                finished = true
                scope.launch { delay(1600); store.recordVaultWin(game, PicRiddle.score(c), "Riddle solved: ${c.r.answer.lowercase().replaceFirstChar { it.uppercase() }}", PicRiddle.stars(c)) }
            }
        } else {
            store.playClip("pic_wrong.wav", 0, .55f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            scope.launch { shake.snapTo(1f); shake.animateTo(0f, tween(450, easing = LinearEasing)) }
        }
    }
    fun put(t: Int) { if (!now.done && t !in now.slots && !now.full) { store.playClip("pic_tile.wav", Random.nextInt(-2, 3), .5f); settle(PicRiddle.put(now, t)) } }
    fun back(g: Int) { if (!now.done) { val n = PicRiddle.takeBack(now, g); if (n != now) { store.playClip("pic_tile.wav", -4, .4f); now = n } } }
    fun backLast() { val g = now.slots.indices.lastOrNull { now.slots[it] >= 0 && it !in now.given }; if (g != null) back(g) }
    fun hint() { val n = PicRiddle.hint(now); if (n != now) { store.playClip("riddle_hint.wav", 0, .5f); settle(n) } }
    fun typeKey(c: Char) { val t = now.tiles.indices.firstOrNull { now.tiles[it] == c && it !in now.slots }; if (t != null) put(t) }

    val title = if (endless) "Riddle run  ·  ${now.r.kind}" else "Riddle $level  ·  ${now.r.kind}"
    val value = if (endless) (if (now.solved == 1) "1 solved" else "${now.solved} solved") else "${now.r.letters.length} letters" + if (now.r.answer.contains(' ')) ", ${now.r.answer.count { it == ' ' } + 1} words" else ""
    BoxWithConstraints(Modifier.fillMaxSize().arcadeKeys { key, down ->
        if (!down) return@arcadeKeys false
        val letters = listOf(Key.A, Key.B, Key.C, Key.D, Key.E, Key.F, Key.G, Key.H, Key.I, Key.J, Key.K, Key.L, Key.M, Key.N, Key.O, Key.P, Key.Q, Key.R, Key.S, Key.T, Key.U, Key.V, Key.W, Key.X, Key.Y, Key.Z)
        val i = letters.indexOf(key); when { i >= 0 -> { typeKey('A' + i); true }; key == Key.Backspace -> { backLast(); true }; else -> false }
    }) {
        // Short phones get a squarer board, so letters and gaps stay big enough to tap.
        val tallRatio = when { maxHeight < 660.dp -> .9f; maxHeight < 780.dp -> .76f; else -> .66f }
        GameTable(
            ratio = { wide -> if (wide) 1.5f else tallRatio },
            top = { m, _ -> GoalCard(m, title, value, null, if (endless) "${now.streak}" else "${now.hints}", if (endless) "streak" else "hints") },
            tools = { m, wide ->
                ToolGrid(m, wide,
                    { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", ready = !now.done) { hint() } },
                    { ToolTile(it, Icons.Rounded.Shuffle, "Shuffle", ready = !now.done) { store.playClip("pic_tile.wav", 3, .4f); now = PicRiddle.shuffle(now) } },
                    { ToolTile(it, Icons.AutoMirrored.Rounded.Backspace, "Clear", ready = !now.done && now.slots.indices.any { g -> now.slots[g] >= 0 && g !in now.given }) { store.playTap(); now = PicRiddle.clear(now) } },
                    { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) })
            }
        ) { wide ->
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(26.dp)).onSizeChanged { boxSize = Size(it.width.toFloat(), it.height.toFloat()) }) {
                Canvas(Modifier.fillMaxSize()) { drawPicRiddleWall(clock.value) }
                val pics: @Composable (Modifier) -> Unit = { m ->
                    Canvas(m.semantics { contentDescription = "Pictures: " + now.r.pictures.joinToString(", ") { it.substringAfter(':', "").let { c -> if (c.isEmpty()) "" else "$c " } + it.substringBefore(':').let { n -> if (n.startsWith("n") && n.length == 2) "number ${n[1]}" else if (n == "blob") "colour" else n } } }) {
                        drawPicRiddlePictures(now.r.pictures, Rect(Offset.Zero, size), clock.value, ink, ((clock.value - shownAt) / .7f).coerceIn(0f, 1f))
                    }
                }
                val slots: @Composable (Modifier) -> Unit = { m -> PicRiddleSlots(m, now, shake.value, ::back) }
                val tiles: @Composable (Modifier) -> Unit = { m -> PicRiddleTiles(m, now, ::put) }
                if (wide) Row(Modifier.fillMaxSize().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) { PicRiddleKind(now); pics(Modifier.fillMaxWidth().weight(1f)) }
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)) { slots(Modifier.fillMaxWidth()); tiles(Modifier.fillMaxWidth()) }
                } else Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    PicRiddleKind(now)
                    pics(Modifier.fillMaxWidth().weight(1f))
                    slots(Modifier.fillMaxWidth())
                    tiles(Modifier.fillMaxWidth())
                }
                SparkLayer(sparks, Modifier.fillMaxSize())
                Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
                if (!finished) Calm3Banner(if (endless) "run" else level, if (endless) "Riddle run" else "Riddle $level",
                    "What do the pictures say together? Tap letters to spell it. It's a ${now.r.kind.lowercase()}.", Icons.Rounded.Image)
            }
        }
    }
}

@Composable
private fun PicRiddleKind(s: PicRiddleState) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        Surface(shape = RoundedCornerShape(50), color = Look.Plum, contentColor = Color.White, shadowElevation = 4.dp) {
            Text(s.r.kind, Modifier.padding(horizontal = 16.dp, vertical = 5.dp), fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Black)
        }
    }
}

/** The gaps of the answer, word by word; long answers wrap onto a second row at a space. */
@Composable
private fun PicRiddleSlots(modifier: Modifier, s: PicRiddleState, shake: Float, onBack: (Int) -> Unit) {
    val words = s.r.answer.split(' ')
    // Split words into at most two rows of about equal length.
    val rows: List<List<Int>> = run {
        val total = s.r.letters.length + words.size - 1
        if (total <= 9 || words.size == 1) listOf(words.indices.toList())
        else { var best = 1; var bestDiff = 99; for (cut in 1 until words.size) { val a = words.take(cut).sumOf { it.length + 1 } - 1; val b = total - a - 1; if (kotlin.math.abs(a - b) < bestDiff) { bestDiff = kotlin.math.abs(a - b); best = cut } }
            listOf((0 until best).toList(), (best until words.size).toList()) }
    }
    val starts = words.runningFold(0) { acc, w -> acc + w.length }
    val wrong = s.full && !s.done
    BoxWithConstraints(modifier.graphicsLayer { translationX = sin(shake * 30f) * shake * 10.dp.toPx() }) {
        val longest = rows.maxOf { r -> r.sumOf { words[it].length } + (r.size - 1) }
        val cell: Dp = (maxWidth / (longest + .5f)).coerceAtMost(46.dp)
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            for (row in rows) Row(horizontalArrangement = Arrangement.Center) {
                for ((k, wi) in row.withIndex()) {
                    if (k > 0) Spacer(Modifier.width(cell * .6f))
                    for (j in words[wi].indices) {
                        val gap = starts[wi] + j; val tile = s.slots[gap]; val given = gap in s.given
                        val ch = if (tile >= 0) s.tiles[tile] else null
                        val bg = when { s.done -> PicGreen; given -> Look.Honey; wrong -> Color(0xFFF3C3C3); ch != null -> PicTileWood; else -> Color.White.copy(alpha = .55f) }
                        val touch = remember { MutableInteractionSource() }
                        Box(Modifier.padding(1.5.dp).size(cell - 3.dp, (cell - 3.dp) * 1.15f).clip(RoundedCornerShape(8.dp))
                            .semantics { contentDescription = "Gap ${gap + 1}" + if (ch != null) ", $ch" else ", empty" }
                            .pointerInput(gap, tile) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(); val c = e.changes.first(); if (c.pressed && !c.previousPressed) { onBack(gap); c.consume() } } } }) {
                            Canvas(Modifier.fillMaxSize()) {
                                drawRoundRect(bg, cornerRadius = CornerRadius(8.dp.toPx()))
                                if (ch == null) drawLine(Look.InkSoft.copy(alpha = .5f), Offset(size.width * .25f, size.height * .8f), Offset(size.width * .75f, size.height * .8f), 2.dp.toPx(), StrokeCap.Round)
                                else drawRoundRect(Color.Black.copy(alpha = .18f), Offset(0f, size.height * .9f), Size(size.width, size.height * .1f), CornerRadius(4.dp.toPx()))
                            }
                            if (ch != null) Text("$ch", Modifier.align(Alignment.Center), color = if (s.done) Color.White else Color(0xFF4A3426), fontSize = (cell.value * .52f).sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
        }
    }
}

/** The wooden letter tiles in two rows. A used tile leaves a soft hollow where it sat. */
@Composable
private fun PicRiddleTiles(modifier: Modifier, s: PicRiddleState, onPut: (Int) -> Unit) {
    val n = s.tiles.size; val perRow = (n + 1) / 2
    BoxWithConstraints(modifier) {
        val cell = ((maxWidth - 6.dp * (perRow - 1)) / perRow).coerceAtMost(52.dp)
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            for (r in 0..1) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (i in r * perRow until minOf(n, (r + 1) * perRow)) {
                    val used = i in s.slots
                    val lift by animateFloatAsState(if (used) 0f else 1f, spring(.6f, 600f))
                    val touch = remember { MutableInteractionSource() }
                    Box(Modifier.size(cell, cell * 1.08f).semantics { contentDescription = if (used) "Used letter" else "Letter ${s.tiles[i]}" }
                        .pointerInput(i, used, s.done) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(); val c = e.changes.first(); if (c.pressed && !c.previousPressed) { if (!used && !s.done) onPut(i); c.consume() } } } }) {
                        Canvas(Modifier.fillMaxSize()) {
                            val r0 = CornerRadius(size.minDimension * .2f)
                            drawRoundRect(Color.Black.copy(alpha = .14f), cornerRadius = r0)
                            if (lift > .02f) {
                                val up = size.height * .08f * lift
                                drawRoundRect(PicTileEdge, Offset(0f, up * .2f), Size(size.width, size.height - up * .2f), r0)
                                drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFEBC4), PicTileWood), 0f, size.height), Offset(0f, -up + size.height * .08f * (1 - lift)), Size(size.width, size.height * .9f), r0)
                                drawRoundRect(Color.White.copy(alpha = .4f), Offset(size.width * .12f, size.height * .06f - up), Size(size.width * .76f, size.height * .1f), CornerRadius(size.height * .05f))
                            }
                        }
                        if (lift > .02f) Text("${s.tiles[i]}", Modifier.align(Alignment.Center).offset(y = -(cell * .06f) * lift), color = Color(0xFF4A3426).copy(alpha = lift), fontSize = (cell.value * .5f).sp, fontWeight = FontWeight.Black)
                    }
                }
            }
        }
    }
}

// ==================== COVER AND GUIDE ====================

internal val PicRiddleCover: DrawScope.(TextMeasurer) -> Unit = { ink ->
    drawPicRiddleWall(2f)
    drawPicRiddlePictures(listOf("sun", "flower"), Rect(Offset(size.width * .08f, size.height * .14f), Size(size.width * .84f, size.height * .46f)), 1.4f, ink, 1f)
    val word = "SUNFLOWER"; val cw = size.width * .095f
    for ((i, ch) in word.withIndex()) {
        val o = Offset(size.width / 2 - cw * word.length / 2 + i * cw, size.height * .7f)
        drawRoundRect(PicTileEdge, o + Offset(cw * .05f, cw * .1f), Size(cw * .9f, cw), CornerRadius(cw * .18f)); drawRoundRect(PicTileWood, o + Offset(cw * .05f, 0f), Size(cw * .9f, cw), CornerRadius(cw * .18f))
        val m = ink.measure("$ch", TextStyle(color = Color(0xFF4A3426), fontSize = (cw * .55f / density / fontScale).sp, fontWeight = FontWeight.Black)); drawText(m, topLeft = o + Offset(cw / 2 - m.size.width / 2f, cw / 2 - m.size.height / 2f))
    }
}

internal val PicRiddleGuide = arcadeGuide(
    GuidePage("Read the pictures", "Each riddle is a row of pictures. Put their names together: sun and flower make SUNFLOWER.", 3.6f) { t, ink ->
        drawPicRiddleWall(t)
        drawPicRiddlePictures(listOf("sun", "flower"), Rect(Offset(size.width * .06f, size.height * .12f), Size(size.width * .88f, size.height * .44f)), t, ink, (t / .8f).coerceIn(0f, 1f))
        if (t > 1.6f) readableText(ink, "SUNFLOWER", Offset(size.width / 2, size.height * .74f), size.width * .1f)
    },
    GuidePage("Spell with tiles", "Tap the wooden letters to fill the gaps. Tap a filled gap to take its letter back.", 3.6f) { t, ink ->
        drawPicRiddleWall(t)
        val word = "RAINBOW"; val cw = size.width * .12f; val n = (t / 3.6f * 10).toInt().coerceAtMost(7)
        for (i in word.indices) { val o = Offset(size.width / 2 - cw * 3.5f + i * cw, size.height * .3f); drawRoundRect(if (i < n) PicTileWood else Color.White.copy(alpha = .6f), o, Size(cw * .88f, cw), CornerRadius(cw * .18f))
            if (i < n) picRiddlePlain(ink, "${word[i]}", o + Offset(cw * .44f, cw * .5f), cw * .5f) }
        val tiles = "OWBRANIET"; for ((i, ch) in tiles.withIndex()) { val o = Offset(size.width * .05f + (i % 5) * size.width * .18f, size.height * (.58f + (i / 5) * .17f)); drawRoundRect(PicTileEdge, o + Offset(0f, cw * .1f), Size(cw * 1.1f, cw * 1.1f), CornerRadius(cw * .2f)); drawRoundRect(PicTileWood, o, Size(cw * 1.1f, cw * 1.1f), CornerRadius(cw * .2f))
            picRiddlePlain(ink, "$ch", o + Offset(cw * .55f, cw * .55f), cw * .55f) }
        drawFinger(Offset(size.width * .5f, size.height * .66f), size.width * .13f, 1f, (t * 2f) % 1f < .4f)
    },
    GuidePage("Hints when you want them", "Stuck? Hint writes in one right letter. Shuffle mixes the tiles. A wrong answer just shakes: change any letter.", 3.6f) { t, ink ->
        drawPicRiddleWall(t)
        drawPicRiddlePictures(listOf("clock", "fly"), Rect(Offset(size.width * .06f, size.height * .1f), Size(size.width * .88f, size.height * .4f)), t, ink, 1f)
        val word = "TIME FLIES"; val cw = size.width * .088f
        for ((i, ch) in word.withIndex()) { if (ch == ' ') continue; val o = Offset(size.width / 2 - cw * 5f + i * cw, size.height * .64f); val given = i == 0 && t > 1.2f
            drawRoundRect(if (given) Look.Honey else Color.White.copy(alpha = .6f), o, Size(cw * .88f, cw * 1.05f), CornerRadius(cw * .18f)); if (given) picRiddlePlain(ink, "$ch", o + Offset(cw * .44f, cw * .52f), cw * .5f) }
    },
    GuidePage("Hundreds of riddles", "Words, foods, animals, places, sayings and made-up film titles. Riddle run keeps them coming.", 3.6f) { t, ink ->
        drawPicRiddleWall(t)
        val sets = listOf(listOf("pine", "apple"), listOf("cow", "boy"), listOf("moon", "crown"), listOf("ice", "island"))
        val k = ((t / 3.6f) * 4).toInt().coerceIn(0, 3)
        drawPicRiddlePictures(sets[k], Rect(Offset(size.width * .06f, size.height * .22f), Size(size.width * .88f, size.height * .46f)), t, ink, (((t / 3.6f) * 4) % 1f / .3f).coerceIn(0f, 1f))
    }
)

/** A crisp letter on a wooden tile, with no shadow, for the guide pictures. */
private fun DrawScope.picRiddlePlain(ink: TextMeasurer, text: String, c: Offset, px: Float) {
    val m = ink.measure(text, TextStyle(Color(0xFF4A3426), fontSize = (px / density / fontScale).sp, fontWeight = FontWeight.Black), softWrap = false, maxLines = 1)
    drawText(m, topLeft = c - Offset(m.size.width / 2f, m.size.height / 2f))
}
