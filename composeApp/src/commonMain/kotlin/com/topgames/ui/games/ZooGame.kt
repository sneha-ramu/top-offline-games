package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// ==================== DRAWING ====================

/** Soft backgrounds for the card faces, one per animal. */
private val ZooFaces = listOf(Color(0xFFFFE3C2), Color(0xFFDDEBFF), Color(0xFFE6F7D6), Color(0xFFFFE0EA), Color(0xFFFFF3C4), Color(0xFFEDE3FF), Color(0xFFD9F5EE), Color(0xFFFFE6D0))

/** The back of a card: a leafy green pattern with a paw print, the same for every card. */
private fun DrawScope.drawZooBack(r: Rect, glow: Float) {
    val cr = CornerRadius(r.width * .14f); val p = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(r, cr)) }
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFF5CCB7A), Color(0xFF2E9A5A)), r.topLeft, r.bottomRight), r.topLeft, r.size, cr)
    clipPath(p) {
        for (k in 0 until 7) { val a = r.topLeft + Offset(r.width * scatter(k, 5), r.height * scatter(k, 9)); rotate(k * 52f, a) { drawOval(Color.White.copy(alpha = .12f), a - Offset(r.width * .16f, r.width * .06f), Size(r.width * .32f, r.width * .12f)) } }
        drawRect(Color.White.copy(alpha = .14f), r.topLeft, Size(r.width, r.height * .45f))
    }
    val c = r.center; val u = r.width * .07f; val paw = Color(0xFFFFF4D6)
    drawOval(paw, c + Offset(-u * 1.7f, -u * .2f), Size(u * 3.4f, u * 2.8f))
    for ((x, y) in listOf(-1.9f to -1.7f, -.7f to -2.7f, .7f to -2.7f, 1.9f to -1.7f)) drawCircle(paw, u * .78f, c + Offset(x * u, y * u))
    drawRoundRect(Color.White.copy(alpha = .9f), r.topLeft + Offset(r.width * .05f, r.width * .05f), Size(r.size.width - r.width * .1f, r.size.height - r.width * .1f), CornerRadius(r.width * .1f), style = Stroke(r.width * .025f))
    if (glow > 0f) drawRoundRect(Look.Honey, r.topLeft - Offset(r.width * .03f, r.width * .03f), Size(r.size.width + r.width * .06f, r.size.height + r.width * .06f), CornerRadius(r.width * .17f), style = Stroke(r.width * (.04f + .04f * glow)))
}

/** The face of a card: the animal on a soft colour. A found pair gets a gold rim and dances. */
private fun DrawScope.drawZooFace(r: Rect, kind: Int, found: Boolean, t: Float, sprites: MatchSprites?) {
    val cr = CornerRadius(r.width * .14f)
    drawRoundRect(Color.White, r.topLeft, r.size, cr)
    drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, ZooFaces[kind % ZooFaces.size]), r.center - Offset(0f, r.height * .1f), r.maxDimension * .7f), r.topLeft + Offset(r.width * .05f, r.width * .05f), Size(r.size.width - r.width * .1f, r.size.height - r.width * .1f), CornerRadius(r.width * .1f))
    val dance = if (found) abs(sin(t * 5f + kind)) else 0f; val sz = min(r.width, r.height) * .82f
    val c = r.center + Offset(0f, r.height * .06f - dance * r.height * .06f)
    if (sprites != null) putTotAnimal(sprites, kind, c, sz, if (found) 1 else 0, 1f, if (found) sin(t * 5f + kind) * 7f else 0f)
    else drawTotAnimal(kind, c, sz, if (found) 1 else 0)
    if (found) drawRoundRect(Color(0xFFFFC83A), r.topLeft, r.size, cr, style = Stroke(r.width * .045f))
}

/** A card turning over: [turn] 0 shows the back, 1 the face; it squeezes thin in the middle of the turn. */
private fun DrawScope.drawZooCard(r: Rect, kind: Int, turn: Float, found: Boolean, t: Float, sprites: MatchSprites?, glow: Float = 0f, pop: Float = 0f) {
    val sx = abs(cos(turn * PI.toFloat())).coerceAtLeast(.02f); val lift = sin(turn * PI.toFloat()) * r.height * .06f
    val big = 1f + .1f * pop
    drawRoundRect(Color.Black.copy(alpha = .2f), r.topLeft + Offset(r.width * .03f, r.height * .04f + lift * .5f), r.size, CornerRadius(r.width * .14f))
    scale(sx * big, big, r.center) {
        val rr = r.translate(0f, -lift)
        if (turn < .5f) drawZooBack(rr, glow) else drawZooFace(rr, kind, found, t, sprites)
    }
}

private fun DrawScope.drawZooMeadow(dark: Boolean, t: Float) {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF173A35), Color(0xFF235445)) else listOf(Color(0xFFB8F0C8), Color(0xFF7FD69A)), 0f, h))
    for (k in 0 until 14) { val x = w * scatter(k, 2); val y = h * scatter(k, 4); val s = min(w, h) * (.05f + .05f * scatter(k, 6))
        rotate(k * 40f + sin(t * .6f + k) * 4f, Offset(x, y)) { drawOval(Color.White.copy(alpha = if (dark) .04f else .12f), Offset(x - s, y - s * .35f), Size(s * 2f, s * .7f)) } }
    for (k in 0 until 10) { val x = w * scatter(k, 11); val y = h * scatter(k, 13); drawCircle(if (dark) Color(0x33FFE08A) else Color(0x66FFFFFF), min(w, h) * .008f, Offset(x, y)) }
}

/** The two players' colours: orange and blue paws. */
private val ZooPlayers = listOf(Color(0xFFFF8A3A), Color(0xFF3A8EF0))

private class ZooLay(val full: Size, val n: Int, val two: Boolean = false) {
    /** With two players a strip along the top shows whose turn it is. */
    val top = if (two) full.height * .15f else 0f
    val size = Size(full.width, full.height - top)
    val grid = Zoo.grid(n, size.width / size.height)
    val cols = grid.first; val rows = grid.second
    // Cards keep their shape; the whole grid sits snugly in the middle with an even gap all round.
    val cardW = min(size.width / cols / 1.14f, size.height / rows / (1.18f * 1.12f)); val cardH = cardW * 1.18f
    val cell = cardW * 1.14f; val pitchY = cardH * 1.12f
    val ox = (size.width - cell * cols) / 2f; val oy = (size.height - pitchY * rows) / 2f
    fun card(i: Int): Rect { val c = Offset(ox + (i % cols + .5f) * cell, top + oy + (i / cols + .5f) * pitchY); return Rect(c.x - cardW / 2f, c.y - cardH / 2f, c.x + cardW / 2f, c.y + cardH / 2f) }
    fun at(p: Offset): Int = (0 until n).firstOrNull { card(it).inflate(cell * .05f).contains(p) } ?: -1
}

/** The two players: a paw badge each with the pairs found; the one whose turn it is stands tall and bounces. */
private fun DrawScope.drawZooPlayers(s: ZooState, lay: ZooLay, t: Float) {
    if (s.players < 2) return
    val h = lay.top; val r = min(h * .42f, lay.full.width * .075f)
    for (p in 0..1) {
        val on = p == s.turn && !Zoo.won(s); val win = Zoo.winner(s) == p
        val c = Offset(if (p == 0) lay.full.width * .25f else lay.full.width * .75f, h * .52f - (if (on || win) kotlin.math.abs(sin(t * 4f)) * h * .08f else 0f))
        val k = if (on || win) 1.1f else .95f; val col = ZooPlayers[p]
        drawRoundRect(Color.Black.copy(alpha = .15f), Offset(c.x - r * 2.6f * k, c.y - r * k + h * .06f), Size(r * 5.2f * k, r * 2f * k), CornerRadius(r * k))
        drawRoundRect(if (on || win) col else lerp(col, Color.White, .55f), Offset(c.x - r * 2.6f * k, c.y - r * k), Size(r * 5.2f * k, r * 2f * k), CornerRadius(r * k))
        if (on) drawRoundRect(Color.White, Offset(c.x - r * 2.6f * k, c.y - r * k), Size(r * 5.2f * k, r * 2f * k), CornerRadius(r * k), style = Stroke(r * .14f))
        // A paw, then one small gold dot for each pair found.
        val pc = c - Offset(r * 1.7f * k, 0f); val u = r * .26f * k
        drawOval(Color.White, pc + Offset(-u * 1.5f, -u * .1f), Size(u * 3f, u * 2.4f))
        for ((x, y) in listOf(-1.7f to -1.4f, -.6f to -2.3f, .6f to -2.3f, 1.7f to -1.4f)) drawCircle(Color.White, u * .68f, pc + Offset(x * u, y * u))
        val n = s.found[p]; val per = 5; val dot = r * .26f * k
        for (i in 0 until n.coerceAtMost(10)) { val row = i / per; val col2 = i % per
            drawCircle(Color(0xFFFFD84A), dot, Offset(c.x - r * .8f * k + col2 * dot * 2.5f, c.y + (row - (if (n > per) .5f else 0f)) * dot * 2.4f))
            drawCircle(Color.White.copy(alpha = .8f), dot, Offset(c.x - r * .8f * k + col2 * dot * 2.5f, c.y + (row - (if (n > per) .5f else 0f)) * dot * 2.4f), style = Stroke(dot * .25f)) }
        if (win) drawTotStar(c + Offset(r * 2.5f * k, -r * .9f * k), r * .55f, 1f, t * 40f)
    }
}

// ==================== SCREEN ====================

@Composable
internal fun ZooGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { ZooBoard(game, state, store, endless) }
}

@Composable
private fun ZooBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<ZooState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.players == 2 || it.level == level && !Zoo.won(it)) }
    var now by remember(session) { mutableStateOf((saved?.let { if (Zoo.won(it)) Zoo.next(it, Random.nextInt(1, 1_000_000)) else it } ?: Zoo.new(level, endless, Random.nextInt(1, 1_000_000))).let(Zoo::settle)) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    val sprites = remember(session) { MatchSprites() }
    var frame by remember(session) { mutableLongStateOf(0L) }; val start = remember(session) { calmNanos() }
    // How far each card is turned, 0 back to 1 face, eased towards where it should be.
    val turns = remember(session) { mutableStateListOf<Float>() }; val pops = remember(session) { mutableStateMapOf<Int, Long>() }
    var peek by remember(session) { mutableStateOf(false) }; var hintPair by remember(session) { mutableStateOf<Pair<Int, Int>?>(null) }
    var hint by remember(session) { mutableStateOf<String?>(null) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var grown by remember(session) { mutableStateOf(false) }; var party by remember(session) { mutableLongStateOf(0L) }
    var closer by remember(session) { mutableStateOf<Job?>(null) }
    val deal = remember(session) { Animatable(if (saved == null) 0f else 1f) }
    LaunchedEffect(now.seed, now.done) { if (deal.value < 1f) { store.playClip("tot_flip.wav", 0, .5f); deal.animateTo(1f, tween(800)) } }
    LaunchedEffect(session) {
        var last = 0L
        while (true) { val t = withFrameNanos { it }; frame = t; val dt = if (last == 0L) 0f else ((t - last) / 1e9f).coerceAtMost(.05f); last = t
            val s = now; while (turns.size < s.cards.size) turns += 0f; while (turns.size > s.cards.size) turns.removeAt(turns.size - 1)
            for (i in s.cards.indices) { val want = if (s.matched[i] || i in s.open || peek) 1f else 0f; val v = turns[i]; if (v != want) turns[i] = if (want > v) (v + dt * 3.6f).coerceAtMost(want) else (v - dt * 3.6f).coerceAtLeast(want) } }
    }
    LaunchedEffect(hint) { if (hint != null) { totFrameDelay(7000); hint = null; hintPair = null } }
    fun shout(s: String) { scope.launch { cheer = s; delay(1400); if (cheer == s) cheer = null } }

    fun allFound(lay: ZooLay) {
        val s = now; party = calmNanos(); hint = null; hintPair = null
        scope.launch { delay(500); store.playClip("tot_tada.wav", 0, .8f) }; haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        for (i in s.cards.indices step 2) sparks.totConfetti(lay.card(i).center, lay.cardW * .2f, 2)
        if (s.players == 2) { shout(when (Zoo.winner(s)) { 0 -> "Orange wins!"; 1 -> "Blue wins!"; else -> "A draw!" })
            scope.launch { delay(3800); if (now === s) { deal.snapTo(0f); now = Zoo.new(s.level, s.endless, Random.nextInt(1, 1_000_000), s.pace, s.done, 2).copy(turn = (s.turn + 1) % 2); party = 0L } }; return }
        shout(listOf("You found them all!", "Super memory!", "Hooray!")[s.cards.size % 3])
        if (endless) { store.updateVaultBestScore(game, s.done + 1); scope.launch { delay(3400); if (now === s) { deal.snapTo(0f); now = Zoo.next(s, Random.nextInt(1, 1_000_000)); party = 0L } } }
        else if (!finished) { finished = true; scope.launch { delay(2800); store.recordVaultWin(game, s.cards.size * 5, "All pairs found!", Zoo.stars(s)) } }
    }

    fun tap(i: Int, lay: ZooLay) {
        if (peek || finished && !endless) return
        val (next, what) = Zoo.flip(now, i); if (what == ZooTurn.Nothing) return
        closer?.cancel(); now = next
        if (hintPair != null && i != hintPair!!.first && i != hintPair!!.second) { hintPair = null; hint = null }
        when (what) {
            ZooTurn.First -> { store.playClip("tot_flip.wav", 0, .7f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            ZooTurn.Pair -> {
                store.playClip("tot_flip.wav", 0, .7f); val kind = now.cards[i]; pops[i] = calmNanos(); now.cards.indices.firstOrNull { it != i && now.cards[it] == kind }?.let { pops[it] = calmNanos() }
                scope.launch { delay(260); store.playClip("tot_pair.wav", Zoo.pairs(now) - 1, .8f); delay(240); store.playClip(totAnimalVoice(kind), 0, .75f) }
                haptic.performHapticFeedback(HapticFeedbackType.LongPress); hintPair = null; hint = null
                sparks.burst(lay.card(i).center, Color(0xFFFFD84A), lay.cardW * .3f, 8, .9f)
                if (Zoo.won(now)) allFound(lay) else if (Zoo.pairs(now) == now.cards.size / 4 && now.cards.size >= 12) shout("Half way!")
            }
            ZooTurn.Miss -> { store.playClip("tot_flip.wav", 2, .7f); val s = now
                closer = scope.launch { delay(1300); if (now === s) { now = Zoo.settle(s); store.playClip("tot_unflip.wav", 0, .45f); if (s.players == 2) store.playClip("tot_pick.wav", if (now.turn == 0) 0 else 4, .5f) } } }
            else -> {}
        }
    }

    val current by rememberUpdatedState(now)
    GameTable(
        ratio = { wide -> if (wide) 1.7f else .78f },
        top = { m, _ ->
            val got = Zoo.pairs(now); val n = now.cards.size / 2
            if (now.players == 2) GoalCard(m, "Two players  ·  ${now.cards.size} cards", if (Zoo.won(now)) "Orange ${now.found[0]}  ·  Blue ${now.found[1]}" else "${if (now.turn == 0) "Orange" else "Blue"}'s turn", got / n.toFloat(), "${now.found[0]}–${now.found[1]}", "pairs")
            else if (endless) GoalCard(m, "Endless  ·  Game ${now.done + 1}  ·  ${now.cards.size} cards", "$got of $n pairs found", got / n.toFloat(), "${now.done + if (Zoo.won(now)) 1 else 0}", "done")
            else GoalCard(m, "Level $level  ·  Find the pairs", "$got of $n pairs found", got / n.toFloat(), "${now.cards.size}", "cards")
        },
        tools = { m, wide ->
            ToolGrid(m, wide,
                { ToolTile(it, Icons.Rounded.Visibility, "Peek", ready = !Zoo.won(now) && !peek) { store.playClip("tot_flip.wav", 3, .6f); closer?.cancel(); now = Zoo.settle(now); if (!endless) now = now.copy(hints = now.hints + 1)
                    scope.launch { peek = true; delay(1500); peek = false } } },
                { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", ready = !Zoo.won(now) && !peek && hint == null && now.open.size < 2) {
                    if (hint == null && !peek && now.open.size < 2) {
                        store.playTap()
                        hintPair = Zoo.hint(now)
                        hint = if (now.open.isEmpty()) "Tap the two glowing cards to find a pair." else "Tap the glowing partner."
                        if (!endless) now = now.copy(hints = now.hints + 1)
                    }
                } },
                { TotLockTile(it) { grown = true } })
        }
    ) { _ ->
        Box(Modifier.fillMaxSize()) {
            Canvas(
                Modifier.fillMaxSize().semantics { contentDescription = "${if (peek) 0 else now.cards.size - now.matched.count { it } - now.open.size} cards face down. ${Zoo.pairs(now)} pairs found. Tap two cards to find animals that match." }
                    .pointerInput(session) {
                        awaitPointerEventScope {
                            while (true) {
                                val e = awaitPointerEvent()
                                for (ch in e.changes) if (ch.changedToDown()) { val lay = ZooLay(Size(size.width.toFloat(), size.height.toFloat()), current.cards.size, current.players == 2); val i = lay.at(ch.position); if (i >= 0) { tap(i, lay); ch.consume() } }
                            }
                        }
                    }
            ) {
                val tn = frame; val t = (tn - start).coerceAtLeast(0L) / 1e9f; val s = now; val lay = ZooLay(size, s.cards.size, s.players == 2)
                drawZooMeadow(Look.dark, t); drawZooPlayers(s, lay, t)
                val partyK = if (party == 0L) 0f else ((tn - party) / 1e9f).let { if (it in 0f..3.2f) 1f else 0f }
                val pulse = .5f + .5f * sin(t * 6f)
                for (i in s.cards.indices) {
                    val d = calmEase(deal.value, i * .02f, i * .02f + .5f); if (d <= 0f) continue
                    var r = lay.card(i); r = Rect(r.center - Offset(r.width / 2 * d, r.height / 2 * d), Size(r.width * d, r.height * d))
                    val popK = pops[i]?.let { ((tn - it) / 5e8f).coerceIn(0f, 1f) }?.let { sin(it * PI.toFloat()) } ?: 0f
                    val hop = if (partyK > 0f) abs(sin(t * 6f + i * .5f)) * r.height * .08f else 0f
                    val glow = if (hintPair?.let { i == it.first || i == it.second } == true) pulse else 0f
                    drawZooCard(r.translate(0f, -hop), s.cards[i], turns.getOrElse(i) { 0f }, s.matched[i], t, sprites, glow, popK)
                }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            CalmHintCard(hint, false) { hint = null; hintPair = null }
        }
    }
    TotGrownUps(grown, store, game, endless, state.dailyModeActive, now.pace, onPace = { p -> scope.launch { deal.snapTo(0f) }; now = Zoo.new(1, true, Random.nextInt(1, 1_000_000), p, now.done, now.players); grown = false }, onClose = { grown = false }) {
        androidx.compose.material3.Text("Players", color = Look.InkSoft, fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
        B5ModePills(listOf("One", "Two"), now.players - 1) { i -> if (i + 1 != now.players) { store.playTap(); scope.launch { deal.snapTo(0f) }; closer?.cancel()
            now = Zoo.new(now.level, now.endless, Random.nextInt(1, 1_000_000), now.pace, now.done, i + 1).let { if (endless || i == 1) it else Zoo.new(level, false, it.seed) }; grown = false; hint = null; hintPair = null } }
    }
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.zooDemo(cards: List<Int>, turn: (Int) -> Float, found: (Int) -> Boolean, t: Float, glow: Int = -1) {
    drawZooMeadow(false, t); val lay = ZooLay(size, cards.size)
    for (i in cards.indices) drawZooCard(lay.card(i), cards[i], turn(i), found(i), t, null, if (i == glow) 1f else 0f)
}

internal val ZooCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val s = min(size.width, size.height) * .86f; val o = Offset((size.width - s * 1.2f) / 2f, (size.height - s) / 2f)
    drawContext.transform.translate(o.x, o.y); val keep = drawContext.size; drawContext.size = Size(s * 1.2f, s)
    zooDemo(listOf(0, 3, 0, 15, 3, 15), { if (it == 0 || it == 2 || it == 1) 1f else 0f }, { it == 0 || it == 2 }, .3f)
    drawContext.size = keep; drawContext.transform.translate(-o.x, -o.y)
}

internal val ZooGuide = arcadeGuide(
    GuidePage("Turn two cards", "Tap a card to turn it over. Then tap another one.", 3f) { t, _ ->
        val a = calmEase(t, .3f, .7f); val b = calmEase(t, 1.3f, 1.7f); zooDemo(listOf(1, 4, 9, 1, 9, 4), { when (it) { 0 -> a; 4 -> b; else -> 0f } }, { false }, t)
        val lay = ZooLay(size, 6); drawFinger(if (t < 1.1f) lay.card(0).center else lay.card(4).center, lay.cardW * .5f, 1f, (t % 1.1f) in .2f..0.5f)
    },
    GuidePage("Find a pair", "Two the same? They stay up and the animals dance and call out.", 3f) { t, _ ->
        val a = calmEase(t, .3f, .7f); val b = calmEase(t, 1.1f, 1.5f); zooDemo(listOf(1, 4, 9, 1, 9, 4), { when (it) { 0 -> a; 3 -> b; else -> 0f } }, { it in listOf(0, 3) && t > 1.6f }, t)
    },
    GuidePage("No rush at all", "Not a pair? They turn back by themselves. Take as long as you like.", 3f) { t, _ ->
        val up = calmEase(t, .2f, .6f) - calmEase(t, 2.0f, 2.4f); zooDemo(listOf(1, 4, 9, 1, 9, 4), { if (it == 1 || it == 2) up else 0f }, { false }, t)
    },
    GuidePage("More cards as you go", "Games grow from 4 cards to 20. Grown-ups hold the lock for Endless.", 3f) { t, _ ->
        val n = listOf(4, 8, 12, 20)[((t / .75f).toInt()).coerceIn(0, 3)]; zooDemo(List(n) { it / 2 % 16 }, { 0f }, { false }, t)
    }
)
