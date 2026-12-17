package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.ChainLink
import com.topgames.core.games.Tally
import com.topgames.core.games.WordChain
import com.topgames.core.games.WordChainState
import com.topgames.ui.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// Word Chain: a paper chain of words. Each new loop must start with the last letter of the loop above it, before your
// clock runs out. Against the computer, against one clock alone, or with a friend on the same phone.

@Composable
internal fun WordChainGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) = WordFiles("common", "dictionary") {
    val mode = boardMode(game.id, state)
    key(mode) { WordChainTable(game, state, store, mode) }
}

private val ChainYou = Color(0xFF2FB3A0); private val ChainThem = Color(0xFFF2943A); private val ChainTwo = Color(0xFF8E6BE0); private val ChainStart = Color(0xFFF2C94C)
private fun chainColour(who: Int, mode: Int) = when (who) { -1 -> ChainStart; 0 -> ChainYou; else -> if (mode == WordChain.FRIENDS) ChainTwo else ChainThem }

/** The board: seats with clocks at the top, the chain in the middle, the loop being made at the bottom. */
private class ChainSpace(val size: Size) {
    val u = min(size.width, size.height * .9f)
    val seatH = size.height * .2f
    val chain = Rect(size.width * .04f, seatH + size.height * .02f, size.width * .96f, size.height * .80f)
    val loopH = min((size.height * .58f) / 5.2f, u * .15f)
    val draftC = Offset(size.width / 2, size.height * .89f)
    fun seat(i: Int) = Offset(size.width * (if (i == 0) .2f else .8f), seatH * .52f)
}

@Composable
private fun WordChainTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, bm: BoardMode) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    val mode = when (bm) { BoardMode.LEVELS -> WordChain.LEVELS; BoardMode.ENDLESS -> WordChain.ENDLESS; BoardMode.FRIENDS -> WordChain.FRIENDS }
    val slot = bm.slot(game.id)
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<WordChainState>(store, slot, session) { it.mode == mode && it.links.isNotEmpty() && (mode != WordChain.LEVELS || it.level == level) && !WordChain.over(it) }
    fun fresh(tally: Tally = Tally(), starter: Int = 0) = when (mode) { WordChain.ENDLESS -> WordChain.endless(Random.nextInt(1, Int.MAX_VALUE)); WordChain.FRIENDS -> WordChain.friends(starter, tally, Random.nextInt(1, Int.MAX_VALUE)); else -> WordChain.new(level, Random.nextInt(1, Int.MAX_VALUE)) }
    var now by remember(session) { mutableStateOf(saved ?: fresh()) }
    var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, slot, session, inProgress = kept) { now }
    var finishing by remember(session) { mutableStateOf(false) }; var roundUp by remember(session) { mutableStateOf(false) }
    var ready by remember(session) { mutableStateOf(false) }
    var note by remember(session) { mutableStateOf<String?>(null) }; var noteJob by remember(session) { mutableStateOf<Job?>(null) }
    var bubble by remember(session) { mutableStateOf<String?>(null) }
    var thinking by remember(session) { mutableStateOf(false) }
    var boardPx by remember { mutableStateOf(Size(1f, 1f)) }
    val slide = remember(session) { Animatable(1f) }; val shake = remember(session) { Animatable(0f) }; val intro = remember(session) { Animatable(0f) }
    val joy = remember(session) { Animatable(0f) }; val snap = remember(session) { Animatable(0f) }
    var blink by remember { mutableStateOf(0f) }; var lastSecond by remember(session) { mutableStateOf(99) }
    val ink = rememberPuzzleInk(); val measurer = rememberTextMeasurer(0)
    val you = 1; val them = if (mode == WordChain.FRIENDS) 3 else computerFace(now.level)
    fun nameOf(who: Int) = when { mode == WordChain.FRIENDS -> duel2pName(who); who == 0 -> "You"; else -> "Computer" }

    fun say(words: String) { note = words; noteJob?.cancel(); noteJob = scope.launch { delay(1800); note = null } }
    LaunchedEffect(session) { while (true) { delay(2600 + Random.nextLong(1800)); blink = 1f; delay(120); blink = 0f } }
    // Each chain opens with its instruction; the clock waits until it has been read.
    LaunchedEffect(now.links.first().word, roundUp) {
        if (roundUp || WordChain.over(now)) return@LaunchedEffect
        ready = false; intro.snapTo(0f); intro.animateTo(1f, tween(300)); delay(if (now.links.size > 1) 900 else 2300); ready = true; delay(1200); intro.animateTo(0f, tween(500))
    }

    fun finish() {
        if (finishing) return
        finishing = true; now = WordChain.settle(now); thinking = false
        scope.launch {
            val sp = ChainSpace(boardPx)
            store.playClip("knife_clink.wav", gain = .5f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            snap.snapTo(0f); snap.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
            val winner = 1 - now.loser
            if (mode == WordChain.ENDLESS || winner == 1 && mode == WordChain.LEVELS) store.playClip("word_no.wav", -4, .5f)
            else {
                joy.snapTo(0f); launch { joy.animateTo(1f, tween(900)) }
                for (k in 0..6) sparks.burst(sp.seat(winner) + Offset((k - 3) * sp.u * .04f, 0f), listOf(ChainYou, ChainThem, ChainStart, ChainTwo)[k % 4], sp.u * .06f, 6, 1f)
                for (k in 0..4) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 12, 16)[k], .55f); delay(110) }
            }
            delay(900)
            when (mode) {
                WordChain.LEVELS -> { kept = false; if (WordChain.youWon(now)) store.recordVaultWin(game, WordChain.finalScore(now), WordChain.praise(now), WordChain.stars(now))
                    else store.recordVaultLoss(game, "The chain broke", "Your clock ran out after ${now.links.size} loops. A new chain is waiting.") }
                WordChain.ENDLESS -> { store.updateVaultBestScore(game, now.score); roundUp = true }
                else -> roundUp = true
            }
        }
    }
    LaunchedEffect(session) { if (WordChain.over(now)) finish() }

    fun land(w: String) {
        val before = now; now = WordChain.play(now, w); if (now === before) return
        scope.launch { slide.snapTo(0f); slide.animateTo(1f, spring(dampingRatio = .62f, stiffness = 260f)) }
        store.playClip("chime_metal_${Random.nextInt(1, 9)}.wav", gain = .4f); store.playClip("word_card_drop.wav", gain = .45f)
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); lastSecond = 99
        val sp = ChainSpace(boardPx); sparks.burst(Offset(sp.size.width / 2, sp.chain.bottom - sp.loopH * .6f), chainColour(now.links.last().who, mode), sp.loopH * .9f, 7, .9f)
        if (mode != WordChain.LEVELS || now.links.last().who == 0) sparks.say("+${WordChain.points(w)}", Offset(sp.size.width * .78f, sp.chain.bottom - sp.loopH), Color.White, w.length >= 7)
        if (w.length >= 7) scope.launch { delay(250); store.playClip("word_found_3.wav", gain = .5f) }
    }
    fun submit() {
        if (finishing || !ready || (mode == WordChain.LEVELS && now.turn == 1)) return
        val w = now.draft; if (w.isEmpty()) return
        val why = WordChain.refuse(now, w)
        if (why != null) { say(why); store.playClip("word_no.wav", gain = .4f); scope.launch { shake.snapTo(1f); shake.animateTo(0f, tween(380, easing = LinearEasing)) }; return }
        land(w)
    }
    fun typed(c: Char) {
        if (finishing || !ready || (mode == WordChain.LEVELS && now.turn == 1)) return
        val d = now.draft; now = WordChain.type(now, c); if (now.draft != d) store.playClip("typewriter_key_soft.wav", Random.nextInt(-2, 3), .4f)
    }
    fun back() { if (!finishing && now.draft.isNotEmpty() && !(mode == WordChain.LEVELS && now.turn == 1)) { now = WordChain.back(now); store.playClip("word_back.wav", gain = .3f) } }
    fun hint() {
        if (finishing || !ready || (mode == WordChain.LEVELS && now.turn == 1)) return
        val w = WordChain.hintWord(now) ?: run { say("No everyday word left for ${WordChain.need(now).uppercaseChar()}"); return }
        now = WordChain.hint(now); store.playClip("marimba_win_note.wav", -5, .45f); say("Try ${w.uppercase()}")
    }

    // The clock runs for whoever's turn it is, once the opening line has been read.
    val running = ready && !finishing && !roundUp && !WordChain.over(now)
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) withFrameNanos { t ->
            val dt = ((t - last) / 1e9f).coerceIn(0f, .1f); last = t
            now = WordChain.tick(now, dt)
            val sec = now.left.toInt()
            if (sec < 5 && sec != lastSecond && !WordChain.over(now)) { lastSecond = sec; store.playClip("clash_tick.wav", gain = .35f + (5 - sec) * .06f) }
            if (WordChain.over(now)) finish()
        }
    }
    // The computer thinks, then types its word one letter at a time, or says it is stuck.
    LaunchedEffect(now.links.size, now.turn, ready) {
        if (mode != WordChain.LEVELS || now.turn != 1 || !ready || WordChain.over(now) || finishing) return@LaunchedEffect
        thinking = true; val r = Random(now.seed + now.links.size * 131)
        delay((900 + r.nextInt((2600 - now.level * 60).coerceAtLeast(500))).toLong().coerceAtMost((now.left * 1000).toLong() - 1500).coerceAtLeast(300))
        val w = WordChain.computerWord(now, r)
        thinking = false
        if (w == null) { bubble = "Hmm, I'm stuck!"; delay(1300); bubble = null; if (!WordChain.over(now)) { now = WordChain.giveUp(now); finish() }; return@LaunchedEffect }
        for (k in 1..w.length) { now = now.copy(draft = w.take(k)); store.playClip("typewriter_key_soft.wav", Random.nextInt(-2, 3), .3f); delay(85) }
        delay(250); if (!WordChain.over(now)) land(w)
    }

    PuzzleRoom({ k, _ ->
        val c = wordLetterOf(k)
        when {
            c != null -> { typed(c); true }
            k == Key.Enter || k == Key.NumPadEnter -> { submit(); true }
            k == Key.Backspace -> { back(); true }
            else -> false
        }
    }) { low -> BoxWithConstraints(Modifier.fillMaxSize()) { val short = !low && maxHeight < 700.dp
        val dark = Look.dark; val myTurn = mode != WordChain.LEVELS || now.turn == 0
        GameTable(
            ratio = { wide -> if (wide) 1.05f else .9f }, side = if (low) 320.dp else 360.dp,
            top = { m, _ ->
                when (mode) {
                    WordChain.LEVELS -> GoalCard(m, "Level ${now.level}  ·  Beat the computer", if (now.turn == 0) "Your turn: start with ${WordChain.need(now).uppercaseChar()}" else "The computer is thinking", null, badge = "${now.links.size - 1}", badgeLabel = "loops", low = low)
                    WordChain.ENDLESS -> GoalCard(m, "Endless  ·  Beat the clock", "Words add time", null, badge = "${now.score}", badgeLabel = "points", low = low)
                    else -> GoalCard(m, "Two players  ·  ${duel2pName(0)} ${now.tally.you}, ${duel2pName(1)} ${now.tally.they}", "${duel2pName(now.turn)}: start with ${WordChain.need(now).uppercaseChar()}", null, badge = "${now.links.size - 1}", badgeLabel = "loops", low = low)
                }
            },
            tools = { m, _ ->
                Column(m, verticalArrangement = Arrangement.spacedBy(if (low || short) 6.dp else 9.dp)) {
                    val keyLook = WordKeyLook(
                        if (dark) Color(0xFF2F3550) else Color(0xFFFFFBF2), if (dark) Color(0xFF181B2C) else Color(0xFFD9CBB4), if (dark) Color(0xFFF2F0FA) else Color(0xFF2B3550),
                        chainColour(now.turn, mode), Color.White
                    ) { ch -> if (ch == WordChain.need(now) && now.draft.isEmpty()) chainColour(now.turn, mode) to Color.White else null }
                    WordKeyboard(Modifier.fillMaxWidth().height(if (low) 104.dp else if (short) 122.dp else 150.dp), keyLook, "Link", myTurn && ready && !finishing, { c -> typed(c) }, ::submit, ::back)
                    val tools = buildList<PuzzleTool> {
                        add(PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = myTurn && ready && !finishing) { hint() })
                        if (!state.dailyModeActive && mode != WordChain.FRIENDS) add(endlessTool(store, game.id, mode == WordChain.ENDLESS, true))
                    }
                    if (low) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) { tools.forEach { RoundTool(it) }; if (!state.dailyModeActive) FriendsTool(Modifier.width(96.dp).height(44.dp), store, game.id, bm) }
                    else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        tools.forEach { t -> ToolTile(Modifier.weight(1f).height(if (short) 56.dp else 64.dp), t.icon, t.label, ready = t.ready, onClick = t.onClick) }
                        if (!state.dailyModeActive) FriendsTool(Modifier.weight(1f).height(if (short) 56.dp else 64.dp), store, game.id, bm)
                    }
                }
            }
        ) { _ ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize().onSizeChanged { boardPx = Size(it.width.toFloat(), it.height.toFloat()) }.semantics { contentDescription = chainReading(now) }) {
                    val sp = ChainSpace(size)
                    drawChainRoom(sp, dark)
                    drawChainSeats(ink, sp, now, mode, you, them, ::nameOf, ChainMood(blink, thinking, joy.value, if (WordChain.over(now)) now.loser else -1))
                    drawChainLoops(ink, sp, now, mode, slide.value, snap.value)
                    drawChainDraft(ink, sp, now, mode, shake.value)
                    if (intro.value > 0f) {
                        val line = when (mode) { WordChain.ENDLESS -> "Each word starts with the last letter. Beat the clock!"; WordChain.FRIENDS -> "${duel2pName(now.turn)} starts: a word that begins with ${WordChain.need(now).uppercaseChar()}"
                            else -> "Level ${now.level}  ·  Start your word with ${WordChain.need(now).uppercaseChar()}" }
                        readableText(measurer, line, Offset(sp.size.width / 2, sp.chain.top + sp.loopH * .55f), minOf(sp.u * .062f, sp.size.height * .042f, sp.size.width * .9f / (line.length * .56f)), Color.White, FontWeight.Black, intro.value)
                    }
                    bubble?.let { b -> drawChainBubble(ink, sp.seat(1) + Offset(-sp.u * .02f, sp.seatH * .55f), b, sp.u) }
                }
                SparkLayer(sparks, Modifier.fillMaxSize())
                Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 70.dp)) { WordNote(note) }
                if (roundUp) {
                    if (mode == WordChain.ENDLESS) RoundCard(true, you, Mood.HAPPY, "Time is up", "${now.links.size - 1} words and ${now.score} points. Longest: ${now.links.drop(1).maxByOrNull { it.word.length }?.word?.uppercase() ?: "none"}.", null, "You" to "Clock", "Play again") {
                        now = fresh(); roundUp = false; finishing = false; store.playTap()
                    } else {
                        val w = 1 - now.loser
                        RoundCard(true, if (w == 0) 0 else 3, Mood.HAPPY, "${duel2pName(w)} wins the round", "${duel2pName(now.loser)} ${if (now.gaveUp) "gave up" else "ran out of time"} after ${now.links.size - 1} loops.", now.tally, duel2pName(0) to duel2pName(1)) {
                            now = fresh(now.tally, 1 - now.starter); roundUp = false; finishing = false; store.playTap()
                        }
                    }
                }
            }
        }
    } }
}

private fun chainReading(s: WordChainState) = "Word chain: " + s.links.joinToString(", ") { it.word } + ". Next word starts with ${WordChain.need(s).uppercaseChar()}. ${s.left.toInt()} seconds left."

private class ChainMood(val blink: Float, val thinking: Boolean, val joy: Float, val loser: Int)

// ==================== DRAWING ====================

/** A warm wall with a strip of bunting: light by day, a lamp-lit blue at night. */
private fun DrawScope.drawChainRoom(sp: ChainSpace, dark: Boolean) {
    val w = size.width; val h = size.height; val r = CornerRadius(sp.u * .06f)
    drawRoundRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF252B4A), Color(0xFF1B2038)) else listOf(Color(0xFFFFF4E0), Color(0xFFFBE3C4)), 0f, h), Offset.Zero, size, r)
    clipRect {
        // Soft wallpaper stripes and dots.
        val step = sp.u * .09f; var x = -h
        while (x < w) { drawLine((if (dark) Color.White else Color(0xFFE8B98A)).copy(alpha = if (dark) .025f else .16f), Offset(x, h), Offset(x + h, 0f), step * .32f); x += step }
        // The board where the chain hangs.
        val b = sp.chain; drawRoundRect(Color.Black.copy(alpha = .10f), b.topLeft + Offset(0f, sp.u * .012f), b.size, CornerRadius(sp.u * .05f))
        drawRoundRect(if (dark) Color(0xFF2E3558) else Color(0xFFFFFBF4), b.topLeft, b.size, CornerRadius(sp.u * .05f))
        drawRoundRect((if (dark) Color.White else Color(0xFFE2C9A6)).copy(alpha = .35f), b.topLeft, b.size, CornerRadius(sp.u * .05f), style = Stroke(sp.u * .006f))
        // Bunting along the top.
        val flags = 9; val y0 = h * .006f
        val rope = Path().apply { moveTo(0f, y0); quadraticTo(w / 2, y0 + sp.seatH * .22f, w, y0) }
        drawPath(rope, Color(0xFF9C7A5A).copy(alpha = .7f), style = Stroke(sp.u * .006f))
        for (k in 0 until flags) { val t = (k + .5f) / flags; val x0 = w * t; val yy = y0 + sp.seatH * .22f * 4 * t * (1 - t) * .5f * 2
            val c = listOf(ChainYou, ChainThem, ChainStart, ChainTwo, Color(0xFFE8546B))[k % 5].copy(alpha = if (dark) .55f else .75f); val fw = w / flags * .36f
            drawPath(Path().apply { moveTo(x0 - fw, yy); lineTo(x0 + fw, yy); lineTo(x0, yy + fw * 1.4f); close() }, c) }
    }
}

private fun DrawScope.drawChainSeats(ink: PuzzleInk, sp: ChainSpace, s: WordChainState, mode: Int, you: Int, them: Int, nameOf: (Int) -> String, m: ChainMood) {
    val r = sp.seatH * .26f
    val seats = if (mode == WordChain.ENDLESS) listOf(0) else listOf(0, 1)
    for (i in seats) {
        val c = if (mode == WordChain.ENDLESS) Offset(sp.size.width * .3f, sp.seatH * .55f) else sp.seat(i); val on = s.turn == i && !WordChain.over(s)
        val col = chainColour(i, mode)
        val lift = if (on) -sp.seatH * .03f else 0f; val cc = c + Offset(0f, lift)
        drawCircle(Color.Black.copy(alpha = .14f), r * 1.32f, cc + Offset(0f, r * .12f))
        drawCircle(if (on) col.copy(alpha = .22f) else Color.White.copy(alpha = if (Look.dark) .06f else .5f), r * 1.32f, cc)
        // The clock ring: full at the start of a turn, empty when time is up.
        val k = if (on) (s.left / s.full).coerceIn(0f, 1f) else if (WordChain.over(s) && s.loser == i) 0f else 1f
        val warn = on && s.left < 5f
        drawArc(Color.Black.copy(alpha = .12f), 0f, 360f, false, cc - Offset(r * 1.25f, r * 1.25f), Size(r * 2.5f, r * 2.5f), style = Stroke(r * .16f))
        drawArc(if (warn) Color(0xFFE8546B) else col, -90f, 360f * k, false, cc - Offset(r * 1.25f, r * 1.25f), Size(r * 2.5f, r * 2.5f), style = Stroke(r * .16f, cap = StrokeCap.Round))
        val who = if (i == 0) (if (mode == WordChain.FRIENDS) 0 else you) else them
        val mood = when { m.loser == i -> Mood.SAD; m.loser >= 0 -> Mood.HAPPY; i == 1 && m.thinking -> Mood.THINK; else -> Mood.CALM }
        val bounce = if (m.loser >= 0 && m.loser != i) sin(m.joy * 12f) * (1f - m.joy) * r * .25f else 0f
        drawFace(who, cc + Offset(0f, -bounce), r, mood, m.blink)
        with(ink) {
            val tag = nameOf(i); val tx = if (mode == WordChain.ENDLESS) cc.x + r * 3.2f else cc.x
            if (mode == WordChain.ENDLESS) {
                word("${s.left.toInt().coerceAtLeast(0)}s", Offset(tx, cc.y - r * .25f), r * 1.1f, if (warn) Color(0xFFE8546B) else Look.Ink, FontWeight.Black)
                word("on the clock", Offset(tx, cc.y + r * .75f), r * .4f, Look.InkSoft, FontWeight.Bold)
            } else {
                word(tag, Offset(tx, cc.y + r * 1.72f), r * .42f, Look.Ink, FontWeight.Black)
                if (on) {
                    val tb = Offset(cc.x + r * 1.05f, cc.y - r * 1.0f)
                    drawCircle(if (warn) Color(0xFFE8546B) else col, r * .42f, tb); drawCircle(Color.White, r * .42f, tb, style = Stroke(r * .06f))
                    word("${s.left.toInt().coerceAtLeast(0)}", tb, r * .44f, Color.White, FontWeight.Black)
                }
            }
        }
    }
}

/** The chain: the newest loop at the bottom, older ones climbing up and fading. A small ring joins each pair, at the shared letter. */
private fun DrawScope.drawChainLoops(ink: PuzzleInk, sp: ChainSpace, s: WordChainState, mode: Int, slide: Float, snap: Float) {
    val b = sp.chain; val h = sp.loopH; val gap = h * 1.32f
    val show = s.links.takeLast(((b.height - h) / gap).toInt().coerceAtLeast(2) + 1)
    val n = show.size
    clipRect(b.left, b.top, b.right, b.bottom) {
        val rise = (1f - slide) * gap
        val places = show.mapIndexed { i, _ -> val fromEnd = n - 1 - i; Offset(b.center.x + (if (fromEnd % 2 == 0) -1f else 1f) * b.width * .07f, b.bottom - h * .85f - fromEnd * gap + rise) }
        for (i in 0 until n) {
            val link = show[i]; val c = places[i]; val fromEnd = n - 1 - i
            val fade = (1f - fromEnd * .13f).coerceIn(.35f, 1f); val broke = snap > 0f && i == n - 1 && s.loser >= 0
            val tilt = if (broke) snap * 14f * (if (fromEnd % 2 == 0) 1f else -1f) else (if (fromEnd % 2 == 0) -2f else 2f)
            val drop = if (broke) snap * snap * h * .5f else 0f
            if (i > 0) drawChainJoin(places[i - 1], c, sp, if (broke) 1f - snap else 1f)
            translate(0f, drop) { rotate(tilt, c) { drawChainLoop(ink, c, link.word, chainColour(link.who, mode), h, fade * (if (i == n - 1) .4f + .6f * slide else 1f)) } }
        }
    }
}

/** A small metal ring hooking two loops together. */
private fun DrawScope.drawChainJoin(a: Offset, b: Offset, sp: ChainSpace, alpha: Float) {
    if (alpha <= .02f) return
    val m = Offset((a.x + b.x) / 2, (a.y + b.y) / 2); val r = sp.loopH * .26f
    drawOval(Color.Black.copy(alpha = .18f * alpha), Offset(m.x - r * .7f, m.y - r * 1.05f + r * .15f), Size(r * 1.4f, r * 2.1f), style = Stroke(r * .32f))
    drawOval(Brush.verticalGradient(listOf(Color(0xFFF1F3F7), Color(0xFF9AA3B5)), m.y - r, m.y + r), Offset(m.x - r * .7f, m.y - r * 1.05f), Size(r * 1.4f, r * 2.1f), alpha = alpha, style = Stroke(r * .28f))
}

/** One paper loop with its word. The first and last letters sit in round tags, because they are the ones that join. */
private fun DrawScope.drawChainLoop(ink: PuzzleInk, c: Offset, word: String, col: Color, h: Float, alpha: Float) {
    val wpx = (h * .34f * word.length + h * 1.5f).coerceAtMost(size.width * .86f); val o = c - Offset(wpx / 2, h / 2); val cr = CornerRadius(h * .5f)
    drawRoundRect(Color.Black.copy(alpha = .16f * alpha), o + Offset(0f, h * .09f), Size(wpx, h), cr)
    drawRoundRect(lerp(col, Color.Black, .25f), o, Size(wpx, h), cr, alpha = alpha)
    drawRoundRect(Brush.verticalGradient(listOf(lerp(col, Color.White, .32f), col), o.y, o.y + h * .9f), o, Size(wpx, h * .9f), cr, alpha = alpha)
    drawLine(Color.White.copy(alpha = .4f * alpha), o + Offset(h * .5f, h * .17f), o + Offset(wpx - h * .5f, h * .17f), h * .06f, StrokeCap.Round)
    // The glued end of the paper strip, by the joining letter.
    drawLine(lerp(col, Color.Black, .18f).copy(alpha = .5f * alpha), o + Offset(wpx - h * 1.02f, h * .1f), o + Offset(wpx - h * 1.02f, h * .8f), h * .025f)
    val tagR = h * .36f; val right = o + Offset(wpx - h * .5f, h * .45f); val dark = lerp(col, Color.Black, .55f)
    drawCircle(Color.White.copy(alpha = .97f * alpha), tagR, right); drawCircle(dark.copy(alpha = alpha), tagR, right, style = Stroke(h * .045f))
    with(ink) {
        word(word.last().uppercase(), right, h * .46f, dark, FontWeight.Black, alpha)
        word(word.dropLast(1).uppercase(), Offset(o.x + (wpx - h * .9f) / 2 + h * .05f, c.y - h * .05f), h * .48f, dark, FontWeight.Black, alpha)
    }
}

/** The loop being made: dashed while it is empty, the needed letter waiting at its start. */
private fun DrawScope.drawChainDraft(ink: PuzzleInk, sp: ChainSpace, s: WordChainState, mode: Int, shake: Float) {
    if (WordChain.over(s)) return
    val h = sp.loopH * 1.1f; val col = chainColour(s.turn, mode); val need = WordChain.need(s)
    val text = (if (s.draft.isEmpty()) need.toString() else s.draft).uppercase()
    val wpx = maxOf(h * 4.6f, (h * .6f * text.length * .62f + h * 1.9f).coerceAtLeast(sp.size.width * .45f)).coerceAtMost(sp.size.width * .92f)
    val jig = sin(shake * 32f) * shake * h * .18f; val c = sp.draftC + Offset(jig, 0f); val o = c - Offset(wpx / 2, h / 2)
    drawRoundRect(col.copy(alpha = .14f), o, Size(wpx, h), CornerRadius(h * .5f))
    drawRoundRect(col, o, Size(wpx, h), CornerRadius(h * .5f), style = Stroke(h * .05f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(h * .22f, h * .14f))))
    val tag = o + Offset(h * .55f, h / 2); drawCircle(col, h * .36f, tag)
    with(ink) {
        word(need.uppercase(), tag, h * .44f, Color.White, FontWeight.Black)
        val rest = if (s.draft.length > 1) text.substring(1) else ""
        if (rest.isNotEmpty()) word(rest, Offset(o.x + h * 1.0f + (wpx - h * 1.5f) / 2, c.y), h * .5f, Look.Ink, FontWeight.Black)
        else word(if (mode == WordChain.LEVELS && s.turn == 1) "…" else "type a word", Offset(o.x + h * .45f + wpx / 2, c.y), h * .34f, Look.InkSoft, FontWeight.Bold)
    }
}

private fun DrawScope.drawChainBubble(ink: PuzzleInk, at: Offset, text: String, u: Float) {
    val w = u * .42f; val h = u * .1f; val o = Offset((at.x - w * .75f).coerceAtLeast(u * .02f), at.y)
    drawRoundRect(Color.Black.copy(alpha = .15f), o + Offset(0f, h * .08f), Size(w, h), CornerRadius(h * .45f))
    drawRoundRect(Color.White, o, Size(w, h), CornerRadius(h * .45f))
    drawPath(Path().apply { moveTo(at.x - h * .1f, at.y + h * .05f); lineTo(at.x + h * .25f, at.y - h * .35f); lineTo(at.x + h * .4f, at.y + h * .05f); close() }, Color.White)
    with(ink) { word(text, o + Offset(w / 2, h / 2), h * .42f, Color(0xFF2B3550), FontWeight.Black) }
}

// ==================== COVER AND GUIDE ====================

private fun chainSample(words: List<String>, draft: String = "", turn: Int = 0) =
    WordChainState(words.mapIndexed { i, w -> ChainLink(w, if (i == 0) -1 else (i + 1) % 2) }, turn, 9f, 15f, draft = draft)

private fun DrawScope.chainMini(ink: PuzzleInk, s: WordChainState, slide: Float = 1f, snap: Float = 0f, mode: Int = WordChain.LEVELS) {
    val h = min(size.height, size.width / .95f); val w = h * .95f
    translate((size.width - w) / 2, (size.height - h) / 2) {
        val sp = ChainSpace(Size(w, h)); drawChainRoom(sp, false)
        drawChainSeats(ink, sp, s, mode, 1, 11, { if (it == 0) "You" else "Computer" }, ChainMood(0f, false, 0f, -1))
        drawChainLoops(ink, sp, s, mode, slide, snap); drawChainDraft(ink, sp, s, mode, 0f)
    }
}

internal val WordChainCover: DrawScope.(TextMeasurer) -> Unit = { m -> chainMini(PuzzleInk(m), chainSample(listOf("apple", "eagle", "earth", "honey"), "y")) }

internal val WordChainGuide = listOf(
    GuidePage("Link the last letter", "Each word starts with the last letter of the word above it. APPLE, then EAGLE, then EARTH.", 3.8f) { t, m ->
        val words = listOf("apple", "eagle", "earth"); val k = ((t - .4f) / 1.1f).toInt().coerceIn(0, 2)
        chainMini(PuzzleInk(m), chainSample(words.take(k + 1)), slide = ((t - .4f) % 1.1f / .5f).coerceIn(0f, 1f).let { if (t < .4f) 1f else it })
    },
    GuidePage("Mind your clock", "Your ring empties while you think. Type a word and tap Link before it runs out.", 3.6f) { t, m ->
        val s = chainSample(listOf("apple", "eagle", "earth"), "ho".take(((t - .5f) / .6f).toInt().coerceIn(0, 2))).copy(left = 15f - t * 3f)
        chainMini(PuzzleInk(m), s)
    },
    GuidePage("No word twice", "A word can only be on the chain once, so think ahead. Long words score more.", 3.4f) { _, m ->
        chainMini(PuzzleInk(m), chainSample(listOf("apple", "eagle", "earth", "hat", "tree"), "e", turn = 1))
    },
    GuidePage("Computer, friend or clock", "Beat the computer to win a level, pass the phone to a friend, or race the clock in Endless.", 3.6f) { t, m ->
        chainMini(PuzzleInk(m), chainSample(listOf("apple", "eagle", "earth", "hat")).copy(loser = 1), snap = (t / 1.2f).coerceIn(0f, 1f), mode = WordChain.FRIENDS)
    }
)
