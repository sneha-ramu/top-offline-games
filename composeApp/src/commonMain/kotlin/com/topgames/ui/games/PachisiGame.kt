package com.topgames.ui.games

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Lightbulb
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// ==================== PIECES AND SHELLS ====================

/** A beehive piece, turned and painted. */
private val PachisiHive = TurnedShape { start(.31f, 0f); line(.33f, .025f); bead(.345f, .085f, .30f); curve(.33f, .26f, .22f, .43f); curve(.13f, .56f, .05f, .615f); ball(.06f, .61f) }

private class PachisiPieces(val cell: Float, density: Density) {
    private val u = cell * 1.65f; private val w = (u * .80f).toInt() + 2; private val h = (u * .95f).toInt() + 2
    private val maps = RaceColors.mapIndexed { i, c -> boardPicture(w, h, density) { val foot = Offset(w / 2f, h - u * .10f); drawTurned(foot, u, PachisiHive, Turned.paint(c)); drawRaceSign(i, foot - Offset(0f, u * .27f), u * .085f, Color.White, .95f) } }
    fun DrawScope.piece(seat: Int, at: Offset, k: Float = 1f, lift: Float = 0f, alpha: Float = 1f) {
        if (alpha <= 0f) return
        val foot = at + Offset(0f, cell * .26f * k); drawContact(foot + Offset(cell * (.05f + lift * .2f), lift * cell * .15f), cell * (.48f + lift * .06f) * k, cell * (.19f + lift * .04f) * k, (.55f - lift.coerceAtMost(1f) * .22f) * alpha)
        putPicture(maps[seat], Offset(at.x, foot.y + u * .10f * k - h * k / 2 - lift * cell), w * k, h * k, alpha)
    }
}
private object PachisiPictures { private val sets = LinkedHashMap<Int, PachisiPieces>(); fun of(cell: Float, d: Density) = sets.getOrPut(cell.toInt()) { if (sets.size > 5) sets.remove(sets.keys.first()); PachisiPieces(cell, d) } }

/** A cowrie shell, [w] long, lying on its back (mouth up) or on its belly. */
internal fun DrawScope.drawCowrie(c: Offset, w: Float, up: Boolean, turn: Float = 0f, alpha: Float = 1f) = rotate(turn, c) {
    val h = w * .64f; val o = c - Offset(w / 2, h / 2)
    drawOval(Color.Black.copy(alpha = .28f * alpha), o + Offset(w * .05f, h * .16f), Size(w, h))
    if (up) {
        drawOval(Brush.linearGradient(listOf(Color(0xFFFFF8EA), Color(0xFFF1DEC0), Color(0xFFCDAE84)), o, o + Offset(w, h)), o, Size(w, h), alpha = alpha)
        val slit = Path().apply { moveTo(c.x - w * .40f, c.y + h * .02f); quadraticTo(c.x, c.y - h * .16f, c.x + w * .40f, c.y + h * .02f); quadraticTo(c.x, c.y + h * .12f, c.x - w * .40f, c.y + h * .02f); close() }
        drawPath(slit, Color(0xFF4A2A18), alpha = alpha)
        for (i in -5..5) { val x = c.x + i * w * .065f; val y = c.y + h * .02f - (1 - (i / 6f) * (i / 6f)) * h * .07f; drawLine(Color(0xFFFFF4E0), Offset(x, y - h * .12f), Offset(x, y - h * .04f), w * .025f, alpha = alpha); drawLine(Color(0xFFFFF4E0), Offset(x, y + h * .05f), Offset(x, y + h * .13f), w * .025f, alpha = alpha) }
    } else {
        drawOval(Brush.linearGradient(listOf(Color(0xFFFFF1D6), Color(0xFFE8C894), Color(0xFFB98A52)), o, o + Offset(w, h)), o, Size(w, h), alpha = alpha)
        for (i in 0..8) { val a = i * 2.1f; val p = c + Offset(cos(a) * w * (.12f + (i % 3) * .09f), sin(a * 1.3f) * h * .26f); drawCircle(Color(0xFF9A6534).copy(alpha = .45f), w * (.035f + (i % 2) * .02f), p, alpha = alpha) }
        drawOval(Color.White.copy(alpha = .55f * alpha), o + Offset(w * .18f, h * .12f), Size(w * .40f, h * .22f))
    }
    drawOval(Color.Black.copy(alpha = .25f * alpha), o, Size(w, h), style = Stroke(w * .02f))
}

/** The tray with six shells, also the button that throws them. */
@Composable
private fun ShellTile(modifier: Modifier, faces: Int, up: Int, toss: Float, tossSeed: Int, color: Color, ready: Boolean, label: String, onThrow: () -> Unit) {
    val touch = remember { MutableInteractionSource() }; val pulse = rememberPulse(ready); val ink = rememberTextMeasurer()
    Surface(onClick = onThrow, enabled = ready, interactionSource = touch, modifier = modifier.height(84.dp).pressSink(touch).semantics { contentDescription = label }, shape = RoundedCornerShape(24.dp), color = Color(0xFF5E361E), shadowElevation = 9.dp) {
        Canvas(Modifier.fillMaxSize()) {
            val e = 5.dp.toPx(); val r = CornerRadius(20.dp.toPx())
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFB98150), Color(0xFF7B4B2C), Color(0xFF54301B))), cornerRadius = CornerRadius(24.dp.toPx()))
            val o = Offset(e, e); val s = Size(size.width - e * 2, size.height - e * 2)
            drawRoundRect(Brush.verticalGradient(listOf(lerp(color, Color.Black, .55f), lerp(color, Color.Black, .35f))), o, s, r); drawRoundRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = .38f), .22f to Color.Transparent), o, s, r)
            if (ready) drawRoundRect(Color(0xFFFFE08A).copy(alpha = .55f + .45f * pulse()), o, s, r, style = Stroke((2f + 1.5f * pulse()).dp.toPx()))
            val showN = up >= 0 && toss >= 1f; val room = if (showN) size.width - size.height * .9f else size.width
            val w = minOf(room / 7.4f, size.height * .36f); val rng = Random(tossSeed)
            for (i in 0..5) {
                val home = Offset(e + room * (i + .8f) / 7.0f, size.height * (if (i % 2 == 0) .44f else .58f)); val k = toss.coerceIn(0f, 1f)
                val start = Offset(size.width * (.2f + rng.nextFloat() * .6f), size.height * (.2f + rng.nextFloat() * .6f)); val spin = rng.nextFloat() * 720f - 360f
                val p = if (k >= 1f) home else boardGlide(start, home, k) - Offset(0f, sin(k * PI.toFloat() * 2.5f).let { it * it } * size.height * .18f * (1 - k))
                val faceUp = if (k >= .82f) (faces shr i) and 1 == 1 else ((k * 9 + i) % 2) < 1f
                drawCowrie(p, w, faceUp, if (k >= 1f) (i * 11f - 25f) else spin * (1 - k) + i * 11f - 25f)
            }
            if (showN) {
                val c = Offset(size.width - size.height * .48f, size.height / 2); drawCircle(Color(0xFFFFF6E9), size.height * .32f, c); drawCircle(Look.Honey, size.height * .32f, c, style = Stroke(2.dp.toPx()))
                val n = Pachisi.move(up); val m = ink.measure("$n", TextStyle(Color(0xFF3F1B45), fontSize = (if (n >= 10) 22 else 26).sp, fontWeight = FontWeight.Black)); drawText(m, topLeft = c - Offset(m.size.width / 2f, m.size.height / 2f))
            }
        }
    }
}

// ==================== BOARD ====================

private class PachisiSpace(val side: Float) {
    val cell = side / 20.2f; val edge = cell * .6f
    fun at(x: Float, y: Float) = Offset(edge + x * cell, edge + y * cell)
    fun mid(c: Pair<Int, Int>) = at(c.first + .5f, c.second + .5f)
    /** Where a seat's waiting pieces stand: the middle square next to its arm. */
    fun wait(seat: Int, i: Int, n: Int): Offset { val m = mid(Pachisi.cell(seat, 1, 0)); return m + (at(9.5f, 9.5f) - m) * .66f + raceCrowd(i, n, cell * .9f).first }
    /** Where finished pieces rest: the table corner beside the seat's arm. */
    fun done(seat: Int, i: Int): Offset { val corners = listOf(Offset(15f, 15f), Offset(15f, 4f), Offset(4f, 4f), Offset(4f, 15f)); val c = corners[seat]; return at(c.x + (i % 2 - .5f) * 1.3f, c.y + (i / 2 - .5f) * 1.3f) }
    fun place(seat: Int, piece: Int, at: Int, n: Int = 4): Offset = when { at < 0 -> wait(seat, piece, n); at >= Pachisi.HOME -> done(seat, piece); else -> mid(Pachisi.square(seat, at)!!) }
}

private val PachisiCloth = Color(0xFF9C1C2E); private val PachisiGold = Color(0xFFE9B949)

private fun DrawScope.drawPachisiBoard(sp: PachisiSpace) {
    val c = sp.cell; val w = size.width; val whole = Rect(0f, 0f, w, w)
    drawWood(whole.deflate(c * .35f), Woods.Walnut, 17, strong = .4f); drawWoodFrame(whole, c * .45f, Woods.Mahogany, brass = false)
    // Corner trays for finished pieces.
    for (s in 0..3) { val m = sp.done(s, 0) + Offset(c * .65f, c * .65f); val r = c * 1.75f; val col = RaceColors[s]
        // A brass-rimmed bowl sunk into the table, lined with the seat's colour, with four rests for pieces that came home.
        drawCircle(Color.Black.copy(alpha = .22f), r * 1.08f, m + Offset(c * .06f, c * .12f))
        drawCircle(Brush.linearGradient(listOf(Color(0xFFFFE7A8), Color(0xFFB9822F), Color(0xFFF3CD7A), Color(0xFF8F5E1E)), m - Offset(r, r), m + Offset(r, r)), r, m)
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(col, Color.Black, .55f), lerp(col, Color.Black, .25f), lerp(col, Color.White, .05f)), m - Offset(r * .25f, r * .3f), r * 1.1f), r * .86f, m)
        drawCircle(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .45f), Color.Transparent), m.y - r * .86f, m.y - r * .2f), r * .86f, m)
        for (k in 0 until 16) { val a = k * PI.toFloat() / 8; drawCircle(PachisiGold.copy(alpha = .55f), c * .06f, m + Offset(cos(a), sin(a)) * (r * .74f)) }
        for (i in 0..3) { val p = sp.done(s, i); drawCircle(Color.Black.copy(alpha = .28f), c * .34f, p + Offset(0f, c * .04f)); drawCircle(lerp(col, Color.White, .35f).copy(alpha = .35f), c * .34f, p, style = Stroke(c * .05f)) }
        drawCircle(Color.White.copy(alpha = .35f), r * .97f, m, style = Stroke(c * .05f))
    }
    val outline = Path().apply { op(Path().apply { addRect(Rect(sp.at(8f, 0f), sp.at(11f, 19f))) }, Path().apply { addRect(Rect(sp.at(0f, 8f), sp.at(19f, 11f))) }, PathOperation.Union) }
    // The cloth lies a little above the table.
    for (i in 5 downTo 1) drawPath(outline, Color.Black.copy(alpha = .07f), style = Stroke(c * .12f * i))
    drawPath(outline, Brush.linearGradient(listOf(lerp(PachisiCloth, Color.White, .10f), PachisiCloth, lerp(PachisiCloth, Color.Black, .25f)), Offset.Zero, Offset(w, w)))
    clipPath(outline) {
        val f = c * .11f; var y = 0f; var i = 0
        while (y < w) { drawLine(Color.Black.copy(alpha = if (i % 2 == 0) .07f else .03f), Offset(0f, y), Offset(w, y), f * .5f); drawLine(Color.White.copy(alpha = if (i % 3 == 0) .05f else .02f), Offset(y, 0f), Offset(y, w), f * .5f); y += f; i++ }
        // Each seat's middle lane is woven in its colour, so everyone sees the way home.
        for (a in 0..3) for (d in 0..7) { val (x, yy) = Pachisi.cell(a, 1, d); drawRect(RaceColors[a].copy(alpha = .30f), sp.at(x.toFloat(), yy.toFloat()), Size(c, c)) }
    }
    val thread = PachisiGold.copy(alpha = .85f)
    for ((x, y) in Pachisi.Squares) { val o = sp.at(x + .07f, y + .07f); drawRoundRect(thread, o, Size(c * .86f, c * .86f), CornerRadius(c * .12f), style = Stroke(c * .055f)); drawRoundRect(Color.Black.copy(alpha = .18f), o + Offset(c * .03f, c * .05f), Size(c * .86f, c * .86f), CornerRadius(c * .12f), style = Stroke(c * .03f)) }
    for ((x, y) in Pachisi.Castles) { val m = sp.at(x + .5f, y + .5f); val r = c * .30f; drawLine(PachisiGold, m - Offset(r, r), m + Offset(r, r), c * .07f, StrokeCap.Round); drawLine(PachisiGold, m + Offset(-r, r), m + Offset(r, -r), c * .07f, StrokeCap.Round); for (k in 0..3) { val a = k * PI.toFloat() / 2 + PI.toFloat() / 4; drawCircle(Color(0xFFFFF1C8), c * .09f, m + Offset(cos(a), sin(a)) * (r * 1.05f)) }; drawCircle(Color(0xFFFFF1C8), c * .11f, m) }
    // The middle: four coloured points to each arm and a flower of gold thread.
    val mid = sp.at(9.5f, 9.5f); val o = sp.at(8f, 8f); val e = sp.at(11f, 11f)
    for (a in 0..3) { val (x, y) = Pachisi.cell(a, 1, 0); val tip = sp.at(x + .5f, y + .5f) - (sp.at(x + .5f, y + .5f) - mid) * .55f; val dir = (sp.at(x + .5f, y + .5f) - mid); val n = Offset(-dir.y, dir.x) / dir.getDistance() * (c * 1.5f); val base = mid + dir * .62f
        val tri = Path().apply { moveTo(mid.x, mid.y); lineTo(base.x + n.x, base.y + n.y); lineTo(base.x - n.x, base.y - n.y); close() }; drawPath(tri, Brush.linearGradient(listOf(lerp(RaceColors[a], Color.White, .25f), lerp(RaceColors[a], Color.Black, .25f)), mid, base)) }
    drawRect(PachisiGold, o, Size(e.x - o.x, e.y - o.y), style = Stroke(c * .08f))
    for (k in 0 until 12) { val a = k * PI.toFloat() / 6; val p = mid + Offset(cos(a), sin(a)) * (c * .62f); drawCircle(Color(0xFFFFF1C8), c * .26f, p); drawCircle(PachisiGold, c * .26f, p, style = Stroke(c * .05f)) }
    drawCircle(PachisiGold, c * .42f, mid); drawCircle(Color(0xFFFFF1C8), c * .22f, mid)
    drawPath(outline, Brush.linearGradient(listOf(Color(0xFFFFE7A8), Color(0xFFB9822F), Color(0xFFF3CD7A), Color(0xFF8F5E1E)), Offset.Zero, Offset(w, w)), style = Stroke(c * .14f))
}

// ==================== SCREEN ====================

private class PachisiShow(val before: PachisiState, val step: PachisiStep) {
    val path: List<Int> = if (step.from < 0) listOf(-1) + (0..step.to).toList() else (step.from..step.to).toList()
}

@Composable
internal fun PachisiGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) { val mode = boardMode(game.id, state); key(mode) { PachisiTable(game, state, store, mode) } }

@Composable
private fun PachisiTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val session = state.gameSessionKey; val friends = mode == BoardMode.FRIENDS; val endless = mode == BoardMode.ENDLESS; val slot = mode.slot(game.id)
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<PachisiState>(store, slot, session) { it.friend == friends && it.endless == endless && (mode != BoardMode.LEVELS || it.level == level) }
    var now by remember(session) { mutableStateOf(saved ?: Pachisi.new(level, Random.nextInt(1, 1_000_000), if (friends) listOf(1, 0, 1, 0) else if (endless) listOf(1, 2, 2, 2) else Pachisi.rivals(level), if (friends || endless) true else Pachisi.quickLevel(level), endless, friends)) }
    var closed by remember(session) { mutableStateOf(false) }; var asking by remember(session) { mutableStateOf(friends && saved == null) }; var quick by remember(session) { mutableStateOf(now.quick) }
    AutoSaveGame(store, slot, session, inProgress = !closed && !(asking && now.turns == 0)) { now }
    val opts = rememberEastOptions(store, state)

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val word = remember(session) { RaceWord() }
    val toss = remember(session) { Animatable(1f) }; var tossSeed by remember(session) { mutableStateOf(1) }
    var busy by remember(session) { mutableStateOf(false) }; var show by remember(session) { mutableStateOf<PachisiShow?>(null) }
    val run = remember(session) { Animatable(0f) }; val back = remember(session) { Animatable(0f) }; var news by remember(session) { mutableStateOf<String?>(null) }; var ready by remember(session) { mutableStateOf(now.winner >= 0) }
    var hint by remember(session) { mutableStateOf<Int?>(null) }
    var cell by remember { mutableStateOf(40f) }; var spaceNow by remember { mutableStateOf<PachisiSpace?>(null) }
    val seat = now.turn; val person = now.seats[seat] == 1; val choices = remember(now) { Pachisi.choices(now) }; val strength = if (endless) now.strength else level
    fun name(s: Int) = if (!friends && now.seats[s] == 1) "You" else RaceNames[s]
    val canThrow = person && now.throwN == 0 && now.winner < 0 && !busy && !asking; val canPick = person && now.throwN > 0 && choices.size > 1 && !busy && now.winner < 0 && !asking

    // A new deal makes the old one's animations that are still running harmless: they may finish, but no longer change anything.
    val round = remember(session) { intArrayOf(0) }
    fun start(next: PachisiState) { round[0]++; now = next; show = null; busy = false; ready = false; asking = false; news = null; hint = null }
    fun throwShells() {
        if (busy || now.throwN != 0 || now.winner >= 0) return
        busy = true; news = null; hint = null; val slow = now.seats[now.turn] == 1; now = Pachisi.throwShells(now); tossSeed = now.seed; val r = round[0]
        scope.launch {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); store.playClip("dice_cup_shake.wav", 0, .6f); toss.snapTo(0f)
            toss.animateTo(1f, tween(if (slow) 760 else 560, easing = LinearOutSlowInEasing)); store.playClip("dice_roll_wood_0${1 + now.seed.mod(4)}.wav", 0, .8f)
            if (Pachisi.grace(now.throwN)) { store.playClip("chime_bamboo_${1 + now.throwN % 8}.wav", 0, .6f); spaceNow?.let { sp -> scope.launch { word.say(if (now.throwN == 25) "25! Throw again" else "${now.throwN}! Throw again", sp.at(9.5f, 7.0f)) } } }
            if (r == round[0]) busy = false
        }
    }
    fun move(piece: Int, keep: Boolean) {
        val sh = PachisiShow(now, Pachisi.step(now, piece, keep)); val st = sh.step; val quickly = now.seats[now.turn] == 2; busy = true; news = null; hint = null; show = sh; now = st.state; val r = round[0]
        scope.launch {
            run.snapTo(0f); back.snapTo(0f); val hops = sh.path.size - 1; val each = (minOf(1700, (if (quickly) 100 else 125) * hops) / hops.coerceAtLeast(1)).coerceAtLeast(45)
            for (i in 1..hops) { run.animateTo(i.toFloat(), tween(each, easing = LinearEasing)); if (hops <= 12 || i % 2 == 0 || i == hops) store.playClip("pawn_hop_${1 + i % 2}.wav", i, .7f) }
            if (!quickly) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            val sp = spaceNow; val spot = sp?.place(st.seat, st.piece, st.to)
            if (st.hit.isNotEmpty()) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress); store.playClip("board_take.wav"); if (spot != null) { sparks.burst(spot, RaceColors[st.hit[0].first], cell, 12); scope.launch { word.say("Caught!", spot - Offset(0f, cell * 1.5f)) } }
                back.animateTo(1f, tween(560, easing = FastOutSlowInEasing))
            }
            if (st.to == Pachisi.HOME) { store.playClip("pawn_home.wav"); if (spot != null) sparks.burst(spot, RaceColors[st.seat], cell, 18, 1.3f) }
            if (r != round[0]) return@launch
            show = null; news = if (st.again) "Throw again" else null; busy = false
        }
    }
    // One thing at a time: throw, look for a move, go, next player. Everything is decided in the state before it is shown.
    LaunchedEffect(now, busy, asking) {
        if (busy || asking || closed || now.winner >= 0) return@LaunchedEffect
        if (now.throwN == 0) { if (!person) { delay(if (now.graces > 0) 300 else 460); throwShells() }; return@LaunchedEffect }
        if (choices.isEmpty()) { val next = Pachisi.pass(now); news = "No move"; delay(if (person) 900 else 520); news = null; now = next; return@LaunchedEffect }
        if (!person) { delay(260); move(Pachisi.think(now, strength), false) } else if (choices.size == 1) { delay(320); move(choices[0], false) }
    }
    LaunchedEffect(now.winner, busy) {
        if (now.winner < 0 || busy) { if (now.winner < 0) ready = false; return@LaunchedEffect }
        if (ready) return@LaunchedEffect
        spaceNow?.let { sp -> repeat(4) { sparks.burst(sp.at(9.5f, 9.5f), RaceColors[it], cell, 16, 1.7f) } }; delay(1100)
        if (mode != BoardMode.LEVELS) { if (endless && now.seats[now.winner] == 1) store.updateVaultBestScore(game, Pachisi.score(now)); ready = true; return@LaunchedEffect }
        closed = true
        if (now.seats[now.winner] == 1) store.recordVaultWin(game, Pachisi.score(now), "All home first!", Pachisi.stars(now)) else store.recordVaultLoss(game, "${RaceNames[now.winner]} is home first", "So close. The shells may be kinder next time.")
    }

    val card: @Composable (Modifier, Int) -> Unit = { m, s ->
        val bot = now.seats[s] == 2; val turn = s == seat && now.winner < 0
        val line = when { now.winner == s -> "Home first"; now.winner >= 0 -> "Nice try"; turn && news != null -> news!!; turn && bot -> "Playing"; turn && now.throwN == 0 -> if (busy) "Moving" else "Throw"; turn && choices.size > 1 -> "Pick one"; turn -> "Moving"; else -> "Waiting" }
        SeatCard(m, raceFace(s, now.seats[s]), name(s), line, turn, if (now.winner == s) Mood.HAPPY else if (turn && news == "Throw again") Mood.HAPPY else Mood.CALM, false, swatch = { drawCircle(Color.White, size.width / 2); drawCircle(RaceColors[s], size.width * .42f); drawRaceSign(s, center, size.width * .20f, Color.White) }, face = 40.dp) {
            val need = Pachisi.need(now.quick); val home = now.pieces[s].count { it == Pachisi.HOME }
            Canvas(Modifier.size(if (need == 2) 10.dp else 22.dp, 22.dp).semantics { contentDescription = "$home of $need home" }) { for (i in 0 until need) { val p = Offset(size.width * (if (need == 2) .5f else .25f + .5f * (i % 2)), size.height * (.25f + .5f * (if (need == 2) i else i / 2))); drawCircle(Look.InkSoft.copy(alpha = .35f), 4.dp.toPx(), p); if (i < home) drawCircle(RaceColors[s], 4.dp.toPx(), p) } }
            if (s == 0) EastOptionsButton(opts, store, size = 34.dp, about = "Light up the pieces that can move and where they would land")
        }
    }
    val rows: @Composable (Modifier, Boolean) -> Unit = { m, upper -> val (l, r) = if (upper) 3 to 2 else 0 to 1; if (now.seats[l] > 0 || now.seats[r] > 0) Row(m, horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (s in listOf(l, r)) if (now.seats[s] > 0) card(Modifier.weight(1f), s) else Spacer(Modifier.weight(1f)) } }
    BoardTable(
        above = { m, _ -> rows(m, true) }, below = { m, _ -> rows(m, false) }, side = 330.dp,
        tools = { m, wide ->
            val hintTool: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = hint != null, ready = canPick) { store.playTap(); hint = Pachisi.best(now); now = now.copy(helps = now.helps + 1) } }
            val undo: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.AutoMirrored.Rounded.Undo, "Undo", ready = now.back != null && !busy && !closed && now.winner < 0 && person) { now = Pachisi.undo(now); news = null; hint = null; store.playClip("board_slide.wav") } }
            val shells: @Composable (Modifier) -> Unit = { ShellTile(it, now.faces, now.shells, toss.value, tossSeed, RaceColors[seat], canThrow, if (canThrow) "Throw the shells" else "The shells show ${if (now.shells >= 0) Pachisi.move(now.shells) else 0}") { throwShells() } }
            val who: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) { if (friends) ToolTile(it, Icons.Rounded.Flag, "Levels") { store.playTap(); store.setFriends(game.id, false) } else ToolTile(it, Icons.Rounded.Group, "Players") { store.playTap(); store.setFriends(game.id, true) } } else Spacer(it) }
            val more: @Composable (Modifier) -> Unit = { if (friends) ToolTile(it, Icons.Rounded.Group, "New") { store.playTap(); asking = true } else if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless) else Spacer(it) }
            if (wide) Column(m, verticalArrangement = Arrangement.spacedBy(10.dp)) { Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { shells(Modifier.weight(2f)); undo(Modifier.weight(1f)); hintTool(Modifier.weight(1f)) }; Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { who(Modifier.weight(1f)); more(Modifier.weight(1f)) } }
            else Row(m, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { undo(Modifier.weight(1f)); hintTool(Modifier.weight(1f)); shells(Modifier.weight(1.7f)); who(Modifier.weight(1f)); more(Modifier.weight(1f)) }
        }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val side = constraints.maxWidth; val density = LocalDensity.current; val sp = remember(side) { PachisiSpace(side.toFloat()) }; SideEffect { cell = sp.cell; spaceNow = sp }
            val art = remember(side) { boardPicture(side, side, density) { drawPachisiBoard(sp) } }; val set = remember(side) { PachisiPictures.of(sp.cell, density) }; val pulse = rememberPulse(canPick && (opts.showMoves || hint != null)); val showMoves = opts.showMoves
            val picks by rememberUpdatedState(if (canPick) choices else emptyList()); val live by rememberUpdatedState(now); val go by rememberUpdatedState({ p: Int, keep: Boolean -> move(p, keep) }); val throwIt by rememberUpdatedState({ if (canThrow) throwShells() })
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Pachisi board. " + now.seats.indices.filter { now.seats[it] > 0 }.joinToString(" ") { s -> "${RaceNames[s]}: ${now.pieces[s].count { it == Pachisi.HOME }} home, ${now.pieces[s].count { it in 0 until Pachisi.HOME }} on the way." } }
                .pointerInput(session, sp) { awaitEachGesture {
                    val down = awaitFirstDown(); down.consume()
                    if (picks.isEmpty()) { if ((down.position - sp.at(9.5f, 9.5f)).getDistance() < sp.cell * 2f) throwIt(); return@awaitEachGesture }
                    val pcs = live.pieces[live.turn]; val n = pcs.count { it < 0 }
                    val hit = pcs.indices.filter { p -> picks.any { pcs[it] == pcs[p] } }.minByOrNull { (sp.place(live.turn, it, pcs[it], n) - Offset(0f, sp.cell * .2f) - down.position).getDistance() } ?: return@awaitEachGesture
                    if ((sp.place(live.turn, hit, pcs[hit], n) - Offset(0f, sp.cell * .2f) - down.position).getDistance() < maxOf(sp.cell * 1.4f, 26.dp.toPx())) go(hit, true) else store.playClip("board_slide.wav", 0, .3f)
                } }) {
                val c = sp.cell; drawBoardShadow(Rect(0f, 0f, size.width, size.height), c * 1.2f, c * 1.1f); drawImage(art)
                val sh = show; val here = sh?.before ?: now
                // Where pieces could land, only when the player asked for it (Show moves) or for a hint.
                val lights = if (canPick) (if (hint != null) listOf(hint!!) else if (showMoves) choices else emptyList()) else emptyList()
                for (p in lights) { val to = Pachisi.target(now.pieces[seat][p], now.throwN); val t = sp.place(seat, p, to); val r = c * (.40f + .06f * pulse()); drawCircle(Color.White, r, t, alpha = .5f); drawCircle(RaceColors[seat], r, t, alpha = .3f); drawCircle(Color.White, r, t, style = Stroke(c * .16f)); drawCircle(if (hint != null) Color(0xFFFFC93C) else RaceColors[seat], r, t, style = Stroke(c * .09f)) }
                class Stand(val seat: Int, val piece: Int, val at: Offset, val k: Float, val glow: Boolean)
                val stands = ArrayList<Stand>()
                for (s in 0..3) { val waiting = here.pieces[s].indices.filter { here.pieces[s][it] < 0 }; for (p in here.pieces[s].indices) {
                    if (sh != null && ((s == sh.step.seat && p == sh.step.piece) || (s to p) in sh.step.hit)) continue
                    val at = here.pieces[s][p]; val glow = s == seat && canPick && (p == hint || (hint == null && showMoves && choices.any { now.pieces[seat][it] == at }))
                    if (at < 0) { stands += Stand(s, p, sp.mid(Pachisi.cell(s, 1, 0)) + (sp.at(9.5f, 9.5f) - sp.mid(Pachisi.cell(s, 1, 0))) * .66f + raceCrowd(waiting.indexOf(p), waiting.size, c * .9f).first, .78f, glow); continue }
                    if (at >= Pachisi.HOME) { stands += Stand(s, p, sp.done(s, p), .80f, false); continue }
                    val spot = Pachisi.square(s, at); val mates = (0..3).flatMap { o -> here.pieces[o].indices.filter { here.pieces[o][it] in 0 until Pachisi.HOME && Pachisi.square(o, here.pieces[o][it]) == spot && !(sh != null && o == sh.step.seat && it == sh.step.piece) }.map { o to it } }
                    val (off, k) = raceCrowd(mates.indexOf(s to p), mates.size, c); stands += Stand(s, p, sp.mid(spot!!) + off, k, glow)
                } }
                with(set) {
                    for (z in stands.sortedBy { it.at.y }) {
                        if (z.glow) { val q = pulse(); val f = z.at + Offset(0f, c * .20f * z.k); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF3C0), Color(0xFFFFD23F).copy(alpha = .8f), Color.Transparent), f, c * (.74f + .12f * q)), c * (.74f + .12f * q), f) }
                        piece(z.seat, z.at, z.k, if (z.glow) .16f * pulse() else 0f)
                    }
                    if (sh != null) {
                        val waitAt = sp.mid(Pachisi.cell(sh.step.seat, 1, 0)) + (sp.at(9.5f, 9.5f) - sp.mid(Pachisi.cell(sh.step.seat, 1, 0))) * .66f
                        for ((s, p) in sh.step.hit) { val from = sp.mid(Pachisi.square(s, here.pieces[s][p])!!); val k = back.value; val home = sp.mid(Pachisi.cell(s, 1, 0)) + (sp.at(9.5f, 9.5f) - sp.mid(Pachisi.cell(s, 1, 0))) * .66f; if (k <= 0f) piece(s, from) else piece(s, boardGlide(from, home, k), 1f + .1f * k, liftAt(k) * 1.6f) }
                        val pts = sh.path.map { if (it < 0) waitAt else if (it >= Pachisi.HOME) sp.done(sh.step.seat, sh.step.piece) else sp.mid(Pachisi.square(sh.step.seat, it)!!) }
                        val (at, h) = hopAt(pts, run.value); piece(sh.step.seat, at, 1.06f, h * .55f)
                    }
                }
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); RaceWordLayer(word, Modifier.fillMaxSize())
            EastGoalBanner(now.pieces.all { p -> p.all { it < 0 } }, "Bring all your pieces home before the others.")
            val w = now.winner
            RoundCard(ready && w >= 0 && !closed, if (w >= 0) raceFace(w, now.seats[w]) else 0, Mood.HAPPY, if (w >= 0 && !friends && now.seats[w] == 1) "You win!" else "${RaceNames[w.coerceAtLeast(0)]} wins!", "Rounds won:\n" + raceWins(now.seats, now.wins, ::name), null, "" to "") {
                store.playTap(); val up = if (w >= 0 && now.seats[w] == 1) 2 else -1; start(Pachisi.new(level, Random.nextInt(1, 1_000_000), now.seats, now.quick, endless, friends, now.wins, (now.strength + up).coerceAtLeast(1)))
            }
        }
    }
    if (asking) PlayersCard("Who is playing?", now.seats, {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Look.CreamDeep).padding(4.dp)) { for ((on, words) in listOf(true to "Quick", false to "Long")) Column(Modifier.weight(1f).clip(RoundedCornerShape(13.dp)).background(if (quick == on) Look.Plum else Color.Transparent).clickable { quick = on }.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(words, fontSize = 14.sp, fontWeight = FontWeight.Black, color = if (quick == on) Color.White else Look.Ink); Text(if (on) "Two pieces each" else "Four pieces each", fontSize = 13.sp, color = if (quick == on) Color.White.copy(alpha = .85f) else Look.InkSoft)
        } }
    }, if (now.turns > 0 || now.throwN > 0) ({ asking = false }) else null) { seats -> store.playTap(); start(Pachisi.new(level, Random.nextInt(1, 1_000_000), seats, quick, endless = false, friend = true)) }
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.pachisiArm(o: Offset, c: Float, cols: Int, rows: Int) {
    val r = Rect(o, Size(c * cols, c * rows)); drawRoundRect(Color.Black.copy(alpha = .18f), r.topLeft + Offset(c * .08f, c * .16f), r.size, CornerRadius(c * .1f))
    drawRect(Brush.linearGradient(listOf(lerp(PachisiCloth, Color.White, .12f), PachisiCloth, lerp(PachisiCloth, Color.Black, .2f)), r.topLeft, r.bottomRight), r.topLeft, r.size)
    for (x in 0 until cols) for (y in 0 until rows) drawRoundRect(PachisiGold.copy(alpha = .85f), o + Offset((x + .07f) * c, (y + .07f) * c), Size(c * .86f, c * .86f), CornerRadius(c * .12f), style = Stroke(c * .05f))
    drawRect(PachisiGold, r.topLeft, r.size, style = Stroke(c * .1f))
}

internal val PachisiCover: DrawScope.(TextMeasurer) -> Unit = {
    val u = minOf(size.width, size.height) * .86f; val c = u / 4.4f; val o = Offset(size.width / 2 - c * 2.2f, size.height / 2 - c * .5f)
    pachisiArm(o, c, 3, 1); val set = PachisiPictures.of(c, this)
    with(set) { piece(0, o + Offset(c * .5f, c * .5f)); piece(2, o + Offset(c * 1.5f, c * .5f), 1.1f) }
    for (i in 0..2) drawCowrie(o + Offset(c * (3.5f + (i % 2) * .4f), c * (.0f + i * .5f)), c * .62f, i != 1, i * 40f - 30f)
}

private fun paEase(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

internal val PachisiGuide = listOf(
    GuidePage("Throw the six shells", "Count the shells lying mouth up: that many squares. None up is 25, one up is 10. One throw a turn; only a 25 throws again.", 4.6f) { t, _ ->
        val w = size.minDimension * .17f; val k = paEase(t, .3f, 1.3f); val up = listOf(true, false, true, true, false, false)
        for (i in 0..5) { val home = Offset(size.width * (.17f + i * .133f), size.height * (if (i % 2 == 0) .42f else .52f)); val start = Offset(size.width * (.4f + (i * 37 % 20) / 100f), size.height * .15f); val p = if (k >= 1f) home else boardGlide(start, home, k) - Offset(0f, sin(k * PI.toFloat() * 2f).let { it * it } * size.height * .1f * (1 - k)); drawCowrie(p, w, if (k > .85f) up[i] else (i + (k * 8).toInt()) % 2 == 0, (1 - k) * (i * 90f) + i * 9f - 20f) }
        val a = paEase(t, 1.5f, 1.9f); if (a > 0f) { val m = Offset(size.width / 2, size.height * .80f); drawCircle(Color(0xFFFFF6E9), size.minDimension * .11f * a, m); drawCircle(Color(0xFFFFC94A), size.minDimension * .11f * a, m, style = Stroke(size.minDimension * .012f)); for (i in 0 until 3) drawCircle(Color(0xFF3F1B45), size.minDimension * .016f, m + Offset((i - 1) * size.minDimension * .045f, 0f), alpha = a) }
    },
    GuidePage("Down, around and home", "Pieces start in the middle, go down their own lane, all the way round the cross and back up to the middle.", 4.6f) { _, _ ->
        val c = size.minDimension / 21f; val o = Offset(size.width / 2 - c * 9.5f, size.height / 2 - c * 9.5f)
        val cross = Path().apply { op(Path().apply { addRect(Rect(o + Offset(8 * c, 0f), Size(3 * c, 19 * c))) }, Path().apply { addRect(Rect(o + Offset(0f, 8 * c), Size(19 * c, 3 * c))) }, PathOperation.Union) }
        drawPath(cross, PachisiCloth); for ((x, y) in Pachisi.Squares) drawRect(PachisiGold.copy(alpha = .6f), o + Offset(x * c + c * .1f, y * c + c * .1f), Size(c * .8f, c * .8f), style = Stroke(c * .06f))
        val way = (0 until Pachisi.HOME).map { Pachisi.square(0, it)!! }.map { o + Offset((it.first + .5f) * c, (it.second + .5f) * c) }
        val p = Path().apply { moveTo(way[0].x, way[0].y); for (q in way.drop(1)) lineTo(q.x, q.y) }; drawPath(p, Color(0xFFFFE7A8), style = Stroke(c * .28f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        for (i in listOf(4, 30, 55, 79)) { val a = way[i]; val b = way[i + 1]; val d = (b - a) / (b - a).getDistance(); val n = Offset(-d.y, d.x); val tip = a + d * (c * .7f); drawPath(Path().apply { moveTo(tip.x, tip.y); val l = a + n * (c * .45f); val r = a - n * (c * .45f); lineTo(l.x, l.y); lineTo(r.x, r.y); close() }, Color(0xFF3F1B45)) }
        drawPath(cross, PachisiGold, style = Stroke(c * .14f))
    },
    GuidePage("Catch, but not on castles", "Land on a rival to send it back to the middle. Squares with a gold cross are safe. If nothing can move, the turn passes.", 4.2f) { t, _ ->
        val c = minOf(size.width / 6f, size.height / 3f); val o = Offset(size.width / 2 - c * 2.5f, size.height / 2 - c * .5f); pachisiArm(o, c, 5, 1)
        val m = o + Offset(c * 3.5f, c * .5f); val r = c * .3f; drawLine(PachisiGold, m - Offset(r, r), m + Offset(r, r), c * .07f, StrokeCap.Round); drawLine(PachisiGold, m + Offset(-r, r), m + Offset(r, -r), c * .07f, StrokeCap.Round)
        val set = PachisiPictures.of(c, this); val k = paEase(t, .6f, 1.5f); val fly = paEase(t, 1.6f, 2.2f)
        with(set) { piece(1, o + Offset(c * 4.5f, c * .5f)); if (fly < 1f) piece(3, boardGlide(o + Offset(c * 2.5f, c * .5f), o + Offset(c * 2.5f, -c * 1.5f), fly), 1f, liftAt(fly) * 1.5f, 1f - fly); val (p, h) = hopAt(listOf(.5f, 1.5f, 2.5f).map { o + Offset(c * it, c * .5f) }, k * 2f); piece(0, p, 1.05f, h * .6f) }
    },
    GuidePage("Home first wins", "Bring all your pieces home. Any throw that reaches the middle will do. Play the computer, or up to four friends on one phone.", 4f) { t, _ ->
        val r = size.minDimension * .16f; val n = (t / 4f * 4).toInt().coerceIn(0, 3)
        for (i in 0..3) { val on = i == n; val p = Offset(size.width * (.2f + .2f * i), size.height * (.42f - if (on) .03f else 0f)); drawCircle(RaceColors[i], r * (if (on) .82f else .62f), p); drawFace(raceFace(i, if (i == 0) 1 else 2), p, r * (if (on) .70f else .52f), if (on) Mood.HAPPY else Mood.CALM) }
        val set = PachisiPictures.of(size.minDimension * .16f, this); with(set) { for (i in 0..3) piece(i, Offset(size.width * (.2f + .2f * i), size.height * .78f), if (i == n) 1.1f else .95f) }
    }
)
