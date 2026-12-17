package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Spellcheck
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.SecretCode
import com.topgames.core.games.SecretCodeState
import com.topgames.ui.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// Secret Code: a saying is chalked on a slate in symbols. Tap a symbol, pick a letter on the keys, and every copy of
// that symbol takes it. When every symbol has its right letter the saying is found and the eraser wipes the slate.

@Composable
internal fun SecretCodeGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) = WordFiles("proverbs") {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { SecretCodeTable(game, state, store, endless) }
}

/** Where each character of the saying sits on the slate. */
private class CodeSpace(val size: Size, val text: String) {
    val frame = min(size.width, size.height) * .045f
    val slate = Rect(frame, frame, size.width - frame, size.height - frame - size.height * .07f)
    val inner = Rect(slate.left + slate.width * .035f, slate.top + slate.height * .11f, slate.right - slate.width * .035f, slate.bottom - slate.height * .04f)
    val cell: Float; val rowH: Float
    /** The centre of each character's column and the top of its row; spaces get none. */
    val at = HashMap<Int, Offset>()
    init {
        val longest = text.split(' ').maxOf { it.length }
        var best = 0f; var bestLines = listOf(text)
        for (w in longest..text.length) {
            val ls = SecretCode.lines(text, w); val c = min(inner.width / w, inner.height / (ls.size * 2.2f))
            if (c > best * 1.04f) { best = c; bestLines = ls }
            if (ls.size == 1) break
        }
        cell = best.coerceAtMost(inner.width / 7f); rowH = cell * 2.2f
        val top0 = inner.center.y - rowH * bestLines.size / 2f
        var i = 0
        for ((li, line) in bestLines.withIndex()) {
            while (i < text.length && text[i] == ' ') i++
            val x0 = inner.center.x - cell * line.length / 2f
            for (k in line.indices) { if (line[k] != ' ') at[i] = Offset(x0 + (k + .5f) * cell, top0 + li * rowH); i++ }
        }
    }
    fun letterAt(top: Offset) = Offset(top.x, top.y + cell * .52f)
    fun symbolAt(top: Offset) = Offset(top.x, top.y + cell * 1.55f)
    fun hit(p: Offset): Int? = at.entries.filter { text[it.key] in 'A'..'Z' }.minByOrNull { (_, o) -> (p - Offset(o.x, o.y + cell)).getDistance() }?.takeIf { (_, o) -> kotlin.math.abs(p.x - o.x) < cell * .75f && p.y > o.y - cell * .3f && p.y < o.y + rowH }?.key
}

@Composable
private fun SecretCodeTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<SecretCodeState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.key.size == 26 && it.marks.length == 26 && it.text.isNotBlank() && !SecretCode.over(it) }
    var now by remember(session) { mutableStateOf(saved ?: if (endless) SecretCode.endless(0, 0, Random.nextInt(1, Int.MAX_VALUE)) else SecretCode.new(level, Random.nextInt(1, Int.MAX_VALUE))) }
    var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    var finishing by remember(session) { mutableStateOf(false) }
    var note by remember(session) { mutableStateOf<String?>(null) }; var noteJob by remember(session) { mutableStateOf<Job?>(null) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    var tappedAt by remember(session) { mutableStateOf(-1) }
    var wrongShown by remember(session) { mutableStateOf<Set<Int>>(emptySet()) }
    var boardPx by remember { mutableStateOf(Size(1f, 1f)) }
    val ink = rememberPuzzleInk()
    val write = remember(session) { HashMap<Int, Animatable<Float, AnimationVector1D>>() }
    val glow = remember(session) { Animatable(0f) }; val wave = remember(session) { Animatable(0f) }; val wipe = remember(session) { Animatable(0f) }
    val intro = remember(session) { Animatable(0f) }; val flash = remember(session) { Animatable(0f) }; val nudge = remember(session) { Animatable(0f) }
    LaunchedEffect(session) { while (true) { glow.animateTo(1f, tween(700)); glow.animateTo(0f, tween(700)) } }
    LaunchedEffect(now.text) { intro.snapTo(1f); delay(3600); intro.animateTo(0f, tween(600)) }

    fun say(words: String) { note = words; noteJob?.cancel(); noteJob = scope.launch { delay(1900); note = null } }
    fun chalk(sym: Int) { val a = write.getOrPut(sym) { Animatable(1f) }; scope.launch { a.snapTo(0f); a.animateTo(1f, tween(260, easing = FastOutSlowInEasing)) } }

    fun finish() {
        if (finishing) return
        finishing = true; now = SecretCode.settle(now); tappedAt = -1; wrongShown = emptySet()
        scope.launch {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress); store.playClip("crypto_seal.wav", gain = .6f)
            launch { wave.snapTo(0f); wave.animateTo(1f, tween(1300, easing = LinearEasing)) }
            val sp = CodeSpace(boardPx, now.text)
            for ((i, o) in sp.at.entries.sortedBy { it.key }) if (now.text[i] in 'A'..'Z') launch { delay((i * 1300L / now.text.length)); sparks.burst(sp.letterAt(o), Color(0xFFFFF3B0), sp.cell * .45f, 3, .5f) }
            for (k in 0..4) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 12, 16)[k], .55f); delay(140) }
            cheer = SecretCode.praise(now); delay(1200); cheer = null
            if (endless) {
                store.updateVaultBestScore(game, now.points)
                sparks.say("+${SecretCode.score(now)}", Offset(boardPx.width / 2, boardPx.height * .45f), Color(0xFFFFE27A), true)
                store.playClip("eraser_swish.wav", gain = .6f)
                wipe.snapTo(0f); wipe.animateTo(.5f, tween(520, easing = FastOutSlowInEasing))
                now = SecretCode.endless(now.solved, now.points, Random.nextInt(1, Int.MAX_VALUE), now.text); write.clear()
                wipe.animateTo(1f, tween(520, easing = FastOutSlowInEasing)); wipe.snapTo(0f); wave.snapTo(0f)
                finishing = false
            } else {
                delay(300); kept = false; store.recordVaultWin(game, SecretCode.score(now), SecretCode.praise(now), SecretCode.stars(now))
            }
        }
    }
    LaunchedEffect(session) { if (SecretCode.over(now)) finish() }

    fun pick(sym: Int, at: Int) {
        if (finishing) return
        tappedAt = at
        if (SecretCode.fixed(now, sym)) { say("That letter is already known"); store.playClip("word_no.wav", gain = .3f); return }
        now = SecretCode.pick(now, sym); store.playClip("paper_pencil_tap.wav", gain = .45f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    fun letter(c0: Char) {
        if (finishing) return
        val c = c0.uppercaseChar(); val sym = now.picked
        if (sym < 0) { say("Tap a symbol first"); return }
        val other = SecretCode.holder(now, c)
        if (other != null && SecretCode.fixed(now, other)) { say("$c is already known"); store.playClip("word_no.wav", gain = .35f); scope.launch { nudge.snapTo(1f); nudge.animateTo(0f, tween(360)) }; return }
        now = SecretCode.put(now, c); tappedAt = -1; wrongShown = wrongShown - sym
        chalk(sym); if (other != null && other != sym) { chalk(other); say("$c moved here") }
        store.playClip("mathtug_chalk.wav", Random.nextInt(-2, 3), .55f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (SecretCode.solved(now)) finish()
    }
    fun back() {
        if (finishing || now.picked < 0) return
        if (SecretCode.mark(now, now.picked) == null) return
        val sym = now.picked; now = SecretCode.clear(now, sym); chalk(sym); store.playClip("eraser_swish.wav", gain = .3f)
    }
    fun hint() {
        if (finishing) return
        val sym = SecretCode.hintSymbol(now) ?: return
        now = SecretCode.hint(now); chalk(sym); wrongShown = wrongShown - sym
        val sp = CodeSpace(boardPx, now.text); val c = SecretCode.letterOf(now, sym)
        for ((i, o) in sp.at) if (now.text[i] == c) sparks.burst(sp.letterAt(o), Color(0xFF9BE7FF), sp.cell * .5f, 5, .7f)
        store.playClip("crypto_key.wav", gain = .55f)
        if (SecretCode.solved(now)) finish()
    }
    fun check() {
        if (finishing) return
        if (SecretCode.filled(now) == SecretCode.used(now).count { SecretCode.fixed(now, it) }) { say("Put some letters on the symbols first"); return }
        now = SecretCode.check(now); val bad = SecretCode.wrong(now).toSet(); wrongShown = bad
        if (bad.isEmpty()) { say("Every letter so far is right"); store.playClip("word_found_1.wav", gain = .5f) }
        else { say("${bad.size} ${if (bad.size == 1) "letter is" else "letters are"} not right yet"); store.playClip("word_no.wav", gain = .4f); scope.launch { flash.snapTo(1f); delay(2600); flash.animateTo(0f, tween(500)); wrongShown = emptySet() } }
    }
    fun clearAll() {
        if (finishing) return
        var s = now; for (sym in SecretCode.used(s)) if (!SecretCode.fixed(s, sym)) s = SecretCode.clear(s, sym)
        if (s.marks == now.marks) return
        now = s.copy(picked = SecretCode.firstOpen(s, -1)); write.clear(); wrongShown = emptySet(); store.playClip("eraser_swish.wav", gain = .6f)
        scope.launch { wipe.snapTo(.15f); wipe.animateTo(.85f, tween(700)); wipe.snapTo(0f) }
    }

    PuzzleRoom({ k, _ ->
        val c = wordLetterOf(k)
        when {
            c != null -> { letter(c); true }
            k == Key.Backspace || k == Key.Delete -> { back(); true }
            k == Key.Enter || k == Key.Tab -> { val n = SecretCode.firstOpen(now, now.picked); if (n >= 0) { now = SecretCode.pick(now, n); tappedAt = -1 }; true }
            k == Key.DirectionRight || k == Key.DirectionLeft -> {
                val order = now.text.filter { it in 'A'..'Z' }.map { SecretCode.symbolOf(now, it) }.distinct().filter { !SecretCode.fixed(now, it) }
                if (order.isNotEmpty()) { val i = order.indexOf(now.picked); now = SecretCode.pick(now, order[((if (i < 0) 0 else i + if (k == Key.DirectionRight) 1 else -1) + order.size) % order.size]); tappedAt = -1 }; true
            }
            else -> false
        }
    }) { low -> BoxWithConstraints(Modifier.fillMaxSize()) { val short = !low && maxHeight < 700.dp
        val dark = Look.dark
        val used = SecretCode.used(now); val total = used.size; val filled = SecretCode.filled(now)
        GameTable(
            ratio = { wide -> if (wide) 1.25f else .95f }, side = if (low) 320.dp else 360.dp,
            top = { m, _ ->
                if (endless) GoalCard(m, "Endless  ·  ${now.solved} cracked", "${now.points} points", null, badge = "${total - filled}", badgeLabel = "to fill", low = low)
                else GoalCard(m, "Level ${now.level}  ·  Crack the code", "$filled of $total symbols filled", filled / total.toFloat().coerceAtLeast(1f), badge = "${total - filled}", badgeLabel = "to fill", low = low)
            },
            tools = { m, _ ->
                Column(m, verticalArrangement = Arrangement.spacedBy(if (low || short) 6.dp else 9.dp)) {
                    val marks = now.marks
                    val keyLook = WordKeyLook(
                        if (dark) Color(0xFF2E3B36) else Color(0xFFFFFBF2), if (dark) Color(0xFF151E1B) else Color(0xFFCFC6B2), if (dark) Color(0xFFF2F6EC) else Color(0xFF233B33),
                        Color(0xFFFFC94A), Color(0xFF4A2A0A)
                    ) { ch -> val u = ch.uppercaseChar(); val on = marks.indexOf(u); when {
                        on >= 0 && SecretCode.fixed(now, on) -> (if (dark) Color(0xFF1C2622) else Color(0xFFB8C7BF)) to (if (dark) Color(0xFF64776E) else Color(0xFF5E7068))
                        on >= 0 -> (if (dark) Color(0xFF3F6B58) else Color(0xFFD5EBDD)) to (if (dark) Color(0xFFDDF5E6) else Color(0xFF1F5A3C))
                        else -> null } }
                    WordKeyboard(Modifier.fillMaxWidth().height(if (low) 104.dp else if (short) 122.dp else 150.dp), keyLook, null, !finishing, { c -> letter(c) }, {}, ::back)
                    val list = listOf(
                        PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !finishing && SecretCode.hintSymbol(now) != null) { hint() },
                        PuzzleTool(Icons.Rounded.Spellcheck, "Check", ready = !finishing) { check() },
                        PuzzleTool(Icons.Rounded.CleaningServices, "Clear", ready = !finishing) { clearAll() },
                    ) + if (!state.dailyModeActive) listOf(endlessTool(store, game.id, endless, true)) else emptyList()
                    if (low) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) { list.forEach { RoundTool(it) } }
                    else Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { list.forEach { t -> ToolTile(Modifier.weight(1f), t.icon, t.label, ready = t.ready, onClick = t.onClick) } }
                }
            }
        ) { _ ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize().onSizeChanged { boardPx = Size(it.width.toFloat(), it.height.toFloat()) }
                    .semantics { contentDescription = codeReading(now) }
                    .pointerInput(session, now.text) { detectTapGestures { p -> val sp = CodeSpace(Size(size.width.toFloat(), size.height.toFloat()), now.text); sp.hit(p)?.let { i -> pick(SecretCode.symbolOf(now, now.text[i]), i) } } }) {
                    val sp = CodeSpace(size, now.text)
                    drawCodeSlate(sp, dark)
                    val shown = if (flash.value > 0f) wrongShown else emptySet()
                    drawCodeSaying(ink, sp, now, CodeLook(glow.value, wave.value, shown, flash.value, tappedAt, nudge.value) { sym -> write[sym]?.value ?: 1f })
                    // The opening line, chalked across the top of the slate.
                    if (intro.value > 0f) with(ink) {
                        word(if (endless) "Crack each saying. Tap a symbol, then a letter" else "Level ${now.level}  ·  Tap a symbol, then pick its letter", Offset(sp.slate.center.x, sp.slate.top + sp.slate.height * .065f),
                            min(sp.slate.width * .042f, sp.slate.height * .05f), Color(0xFFFFE9A6), FontWeight.Bold, intro.value)
                    }
                    if (wipe.value > 0f) drawCodeEraser(sp, wipe.value)
                }
                SparkLayer(sparks, Modifier.fillMaxSize())
                Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp)) { WordNote(note) }
                Cheer(cheer)
            }
        }
    } }
}

private fun codeReading(s: SecretCodeState) = "Secret code slate. " + s.text.map { ch -> if (ch in 'A'..'Z') SecretCode.mark(s, SecretCode.symbolOf(s, ch))?.toString() ?: "blank" else if (ch == ' ') "," else ch.toString() }.joinToString(" ") +
    (if (s.picked >= 0) ". Picked symbol ${codeNames[s.picked]}" else "")

private val codeNames = listOf("circle", "triangle", "square", "star", "moon", "heart", "diamond", "cross", "arrow", "spiral", "wave", "sun", "drop", "leaf", "bolt", "glasses", "bell", "flag", "house", "cloud", "fish", "flower", "crown", "hexagon", "eye", "tree")

// ==================== DRAWING ====================

private class CodeLook(val glow: Float, val wave: Float, val wrong: Set<Int>, val flash: Float, val tapped: Int, val nudge: Float, val write: (Int) -> Float)

private val ChalkWhite = Color(0xFFF4F1E6); private val ChalkYellow = Color(0xFFFFE27A); private val ChalkBlue = Color(0xFFA9DDF5); private val ChalkPink = Color(0xFFFF8FA3)

/** The slate in its wooden frame, with chalk dust, old smudges and a tray holding chalk and an eraser. */
private fun DrawScope.drawCodeSlate(sp: CodeSpace, dark: Boolean) {
    val w = size.width; val h = size.height; val f = sp.frame; val s = sp.slate
    drawRoundRect(Color.Black.copy(alpha = .25f), Offset(f * .3f, f * .6f), Size(w - f * .6f, s.bottom + f * .9f - f * .6f), CornerRadius(f * 1.2f))
    // Frame: four boards with grain.
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFB98552), Color(0xFF8A5A30)), 0f, s.bottom + f), Offset.Zero, Size(w, s.bottom + f), CornerRadius(f * 1.1f))
    for (k in 0..14) { val y = (k + .5f) * (s.bottom + f) / 15f; drawLine(Color(0xFF6B4120).copy(alpha = .18f), Offset(f * .15f, y), Offset(f * .85f, y + f * .3f), 1.2f); drawLine(Color(0xFF6B4120).copy(alpha = .18f), Offset(w - f * .85f, y), Offset(w - f * .15f, y + f * .3f), 1.2f) }
    drawLine(Color.White.copy(alpha = .28f), Offset(f, f * .28f), Offset(w - f, f * .28f), f * .12f)
    // The slate.
    drawRoundRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF22332C), Color(0xFF1A2924)) else listOf(Color(0xFF35564A), Color(0xFF2A4639)), s.top, s.bottom), s.topLeft, s.size, CornerRadius(f * .4f))
    clipRect(s.left, s.top, s.right, s.bottom) {
        val r = Random(7)
        // Wiped clouds of old chalk, faint so the symbols stay clear.
        repeat(9) { val c = Offset(s.left + r.nextFloat() * s.width, s.top + r.nextFloat() * s.height); val rr = s.width * (.08f + r.nextFloat() * .14f)
            drawOval(ChalkWhite.copy(alpha = .028f + r.nextFloat() * .02f), Offset(c.x - rr * 1.6f, c.y - rr * .5f), Size(rr * 3.2f, rr)) }
        repeat(70) { drawCircle(ChalkWhite.copy(alpha = .05f + r.nextFloat() * .07f), .8f + r.nextFloat() * 1.6f, Offset(s.left + r.nextFloat() * s.width, s.top + r.nextFloat() * s.height)) }
        drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .22f), Color.Transparent), s.top, s.top + f * 1.4f), s.topLeft, Size(s.width, f * 1.4f))
        drawRect(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = .16f), Color.Transparent, Color.Transparent, Color.Black.copy(alpha = .16f)), s.left, s.right), s.topLeft, s.size)
    }
    // The tray under the slate, with two sticks of chalk and a felt eraser.
    val ty = s.bottom + f; val th = h - ty
    drawRoundRect(Color.Black.copy(alpha = .22f), Offset(f * .2f, ty + th * .15f), Size(w - f * .4f, th * .8f), CornerRadius(th * .3f))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFC28E5B), Color(0xFF7D5029)), ty - f * .4f, h), Offset(0f, ty - f * .4f), Size(w, th * .75f + f * .4f), CornerRadius(th * .3f))
    drawLine(Color.White.copy(alpha = .3f), Offset(f, ty - f * .25f), Offset(w - f, ty - f * .25f), f * .1f)
    val cy = ty + th * .05f
    for ((x, len, col) in listOf(Triple(.16f, .09f, ChalkWhite), Triple(.29f, .06f, ChalkYellow), Triple(.36f, .045f, ChalkBlue))) {
        drawRoundRect(col.copy(alpha = .95f), Offset(w * x, cy - th * .13f), Size(w * len, th * .26f), CornerRadius(th * .13f))
        drawRoundRect(Color.Black.copy(alpha = .12f), Offset(w * x, cy + th * .01f), Size(w * len, th * .12f), CornerRadius(th * .06f))
    }
    drawCodeEraserShape(Offset(w * .74f, cy - th * .05f), th * .95f, 0f)
}

private fun DrawScope.drawCodeEraserShape(c: Offset, h: Float, tilt: Float) = rotate(tilt, c) {
    val ew = h * 2.6f; val o = c - Offset(ew / 2, h * .5f)
    drawRoundRect(Color.Black.copy(alpha = .25f), o + Offset(h * .08f, h * .12f), Size(ew, h), CornerRadius(h * .2f))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFE0B36E), Color(0xFFA9783C)), o.y, o.y + h * .62f), o, Size(ew, h * .62f), CornerRadius(h * .2f))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF6F6A78), Color(0xFF4A4552)), o.y + h * .55f, o.y + h), o + Offset(0f, h * .55f), Size(ew, h * .45f), CornerRadius(h * .14f))
    drawLine(Color.White.copy(alpha = .35f), o + Offset(h * .3f, h * .12f), o + Offset(ew - h * .3f, h * .12f), h * .06f)
}

/** The eraser sweeping across the slate: wipes from left to right, the new saying fades in behind it. */
private fun DrawScope.drawCodeEraser(sp: CodeSpace, k: Float) {
    val s = sp.slate; val x = s.left - s.width * .15f + (s.width * 1.3f) * k
    clipRect(s.left, s.top, x.coerceIn(s.left, s.right), s.bottom) { drawRect(ChalkWhite.copy(alpha = .10f * (1f - k)), s.topLeft, s.size) }
    for (row in 0..2) { val y = s.top + s.height * (.25f + row * .25f); drawCodeEraserShape(Offset(x - row * s.width * .04f, y + sin(k * 18f + row) * s.height * .02f), s.height * .14f, -12f + sin(k * 10f) * 6f) }
}

/** The saying: on each letter a chalk line for the guess, and under it the chalked symbol. */
private fun DrawScope.drawCodeSaying(ink: PuzzleInk, sp: CodeSpace, s: SecretCodeState, l: CodeLook) {
    val c = sp.cell; val solved = SecretCode.solved(s); val n = s.text.length.coerceAtLeast(1)
    for ((i, top) in sp.at) {
        val ch = s.text[i]
        if (ch !in 'A'..'Z') { with(ink) { word(ch.toString(), sp.letterAt(top) + Offset(0f, c * .1f), c * .8f, ChalkWhite, FontWeight.Bold, .85f) }; continue }
        val sym = SecretCode.symbolOf(s, ch); val picked = sym == s.picked; val mark = SecretCode.mark(s, sym); val fixed = SecretCode.fixed(s, sym)
        val bad = sym in l.wrong; val jig = if (bad) sin(l.flash * 40f) * c * .03f * l.flash else 0f
        val waveK = if (l.wave > 0f) (1f - kotlin.math.abs(l.wave * 1.3f - i / n.toFloat() - .15f) * 5f).coerceIn(0f, 1f) else 0f
        // A soft yellow box round every copy of the picked symbol, a stronger one round the tapped copy.
        if (picked && !solved) {
            val o = Offset(top.x - c * .47f, top.y - c * .05f); val z = Size(c * .94f, c * 2.12f)
            drawRoundRect(ChalkYellow.copy(alpha = .10f + .08f * l.glow), o, z, CornerRadius(c * .18f))
            drawRoundRect(ChalkYellow.copy(alpha = if (i == l.tapped) .95f else .55f + .25f * l.glow), o, z, CornerRadius(c * .18f), style = Stroke(c * (if (i == l.tapped) .07f else .045f)))
        }
        // The guess line and the letter.
        val lineY = top.y + c * 1.0f
        drawLine((if (picked) ChalkYellow else ChalkWhite).copy(alpha = .7f), Offset(top.x - c * .34f, lineY), Offset(top.x + c * .34f, lineY), c * .05f, cap = StrokeCap.Round)
        if (mark != null) {
            val wr = l.write(sym); val col = when { bad -> lerp(ChalkWhite, ChalkPink, l.flash); fixed -> ChalkBlue; solved -> lerp(ChalkWhite, ChalkYellow, .5f + .5f * waveK); else -> ChalkWhite }
            with(ink) { word(mark.toString(), sp.letterAt(top) + Offset(jig, -c * .06f * waveK - (1f - wr) * c * .15f), c * (.78f + .18f * waveK) * (.7f + .3f * wr), col, FontWeight.Black, .35f + .65f * wr) }
            if (bad && l.flash > .05f) { val m = sp.letterAt(top); drawLine(ChalkPink.copy(alpha = l.flash), m + Offset(-c * .3f, c * .3f), m + Offset(c * .3f, -c * .3f), c * .06f, cap = StrokeCap.Round) }
        }
        val nudgeX = if (l.nudge > 0f && picked) sin(l.nudge * 30f) * c * .05f else 0f
        drawCodeGlyph(sym, sp.symbolAt(top) + Offset(nudgeX, 0f), c * .74f, if (picked && !solved) ChalkYellow else if (fixed) ChalkBlue.copy(alpha = .9f) else ChalkWhite, i)
    }
}

/** One chalk symbol. A second faint stroke, a little off, gives the rough chalk edge. */
private fun DrawScope.drawCodeGlyph(id: Int, c: Offset, z: Float, color: Color, seed: Int = 0) {
    val p = codeGlyphPath(id, c, z)
    val wob = Random(seed * 31 + id)
    drawPath(p, color.copy(alpha = color.alpha * .95f), style = Stroke(z * .11f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    translate(z * (wob.nextFloat() - .5f) * .05f, z * (wob.nextFloat() - .5f) * .05f) { drawPath(p, color.copy(alpha = color.alpha * .3f), style = Stroke(z * .05f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    if (id == 24) drawCircle(color, z * .1f, c)                                  // the eye's middle
    if (id == 21) drawCircle(color, z * .09f, c)                                 // the flower's middle
}

private fun codeGlyphPath(id: Int, c: Offset, z: Float): Path = Path().apply {
    val r = z / 2f; val x = c.x; val y = c.y
    fun poly(n: Int, rot: Float, rr: Float = r) { for (k in 0..n) { val a = rot + k * 2f * PI.toFloat() / n; val q = Offset(x + cos(a) * rr, y + sin(a) * rr); if (k == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) } }
    when (id) {
        0 -> addOval(Rect(c, r * .85f))
        1 -> poly(3, -PI.toFloat() / 2, r)
        2 -> { moveTo(x - r * .8f, y - r * .8f); lineTo(x + r * .8f, y - r * .8f); lineTo(x + r * .8f, y + r * .8f); lineTo(x - r * .8f, y + r * .8f); close() }
        3 -> { for (k in 0..10) { val a = -PI.toFloat() / 2 + k * PI.toFloat() / 5; val rr = if (k % 2 == 0) r else r * .42f; val q = Offset(x + cos(a) * rr, y + sin(a) * rr); if (k == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) } }
        4 -> { arcTo(Rect(c, r * .9f), 70f, 220f, true); arcTo(Rect(Offset(x + r * .35f, y - r * .1f), r * .7f), 250f, -200f, false) }
        5 -> { moveTo(x, y + r * .85f); cubicTo(x - r * 1.3f, y - r * .1f, x - r * .5f, y - r * 1.1f, x, y - r * .35f); cubicTo(x + r * .5f, y - r * 1.1f, x + r * 1.3f, y - r * .1f, x, y + r * .85f) }
        6 -> { moveTo(x, y - r); lineTo(x + r * .7f, y); lineTo(x, y + r); lineTo(x - r * .7f, y); close() }
        7 -> { moveTo(x, y - r * .9f); lineTo(x, y + r * .9f); moveTo(x - r * .9f, y); lineTo(x + r * .9f, y) }
        8 -> { moveTo(x, y + r * .9f); lineTo(x, y - r * .9f); moveTo(x - r * .55f, y - r * .3f); lineTo(x, y - r * .9f); lineTo(x + r * .55f, y - r * .3f) }
        9 -> { for (k in 0..36) { val a = k * .45f; val rr = r * .08f + r * .85f * k / 36f; val q = Offset(x + cos(a) * rr, y + sin(a) * rr); if (k == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) } }
        10 -> { for (row in 0..1) { val yy = y - r * .3f + row * r * .6f; moveTo(x - r, yy); for (k in 1..16) { val t = k / 16f; lineTo(x - r + 2 * r * t, yy + sin(t * 2 * PI.toFloat() * 1.5f) * r * .22f) } } }
        11 -> { addOval(Rect(c, r * .45f)); for (k in 0 until 8) { val a = k * PI.toFloat() / 4; moveTo(x + cos(a) * r * .65f, y + sin(a) * r * .65f); lineTo(x + cos(a) * r, y + sin(a) * r) } }
        12 -> { moveTo(x, y - r); cubicTo(x + r * .2f, y - r * .4f, x + r * .75f, y, x + r * .65f, y + r * .4f); arcTo(Rect(Offset(x, y + r * .35f), r * .65f), 0f, 180f, false); cubicTo(x - r * .75f, y, x - r * .2f, y - r * .4f, x, y - r) }
        13 -> { moveTo(x - r * .8f, y + r * .8f); quadraticTo(x - r * .9f, y - r * .9f, x + r * .8f, y - r * .8f); quadraticTo(x + r * .9f, y + r * .9f, x - r * .8f, y + r * .8f); moveTo(x - r * .8f, y + r * .8f); lineTo(x + r * .3f, y - r * .3f) }
        14 -> { moveTo(x + r * .25f, y - r); lineTo(x - r * .45f, y + r * .1f); lineTo(x + r * .2f, y + r * .1f); lineTo(x - r * .25f, y + r) }
        15 -> { addOval(Rect(Offset(x - r * .45f, y), r * .42f)); addOval(Rect(Offset(x + r * .45f, y), r * .42f)); moveTo(x - r * .45f, y - r * .42f); lineTo(x + r * .45f, y - r * .42f) }
        16 -> { moveTo(x - r * .75f, y + r * .55f); cubicTo(x - r * .5f, y + r * .3f, x - r * .65f, y - r * .85f, x, y - r * .85f); cubicTo(x + r * .65f, y - r * .85f, x + r * .5f, y + r * .3f, x + r * .75f, y + r * .55f); close(); addOval(Rect(Offset(x, y + r * .78f), r * .14f)) }
        17 -> { moveTo(x - r * .6f, y + r); lineTo(x - r * .6f, y - r); lineTo(x + r * .75f, y - r * .6f); lineTo(x - r * .6f, y - r * .15f) }
        18 -> { moveTo(x - r * .75f, y + r * .85f); lineTo(x - r * .75f, y - r * .1f); lineTo(x, y - r * .85f); lineTo(x + r * .75f, y - r * .1f); lineTo(x + r * .75f, y + r * .85f); close(); moveTo(x - r * .2f, y + r * .85f); lineTo(x - r * .2f, y + r * .3f); lineTo(x + r * .2f, y + r * .3f); lineTo(x + r * .2f, y + r * .85f) }
        19 -> { moveTo(x - r * .8f, y + r * .4f); arcTo(Rect(Offset(x - r * .55f, y + r * .05f), r * .35f), 90f, 180f, false); arcTo(Rect(Offset(x - r * .05f, y - r * .2f), r * .5f), 200f, 160f, false); arcTo(Rect(Offset(x + r * .55f, y + r * .1f), r * .32f), 270f, 180f, false); close() }
        20 -> { moveTo(x + r * .55f, y); quadraticTo(x, y - r * .75f, x - r * .5f, y); quadraticTo(x, y + r * .75f, x + r * .55f, y); moveTo(x - r * .5f, y); lineTo(x - r * .95f, y - r * .4f); lineTo(x - r * .95f, y + r * .4f); close() }
        21 -> { for (k in 0 until 5) { val a = -PI.toFloat() / 2 + k * 2 * PI.toFloat() / 5; addOval(Rect(Offset(x + cos(a) * r * .55f, y + sin(a) * r * .55f), r * .33f)) } }
        22 -> { moveTo(x - r * .85f, y + r * .6f); lineTo(x - r * .85f, y - r * .55f); lineTo(x - r * .4f, y); lineTo(x, y - r * .75f); lineTo(x + r * .4f, y); lineTo(x + r * .85f, y - r * .55f); lineTo(x + r * .85f, y + r * .6f); close() }
        23 -> poly(6, 0f, r * .9f)
        24 -> { moveTo(x - r, y); quadraticTo(x, y - r * .9f, x + r, y); quadraticTo(x, y + r * .9f, x - r, y); addOval(Rect(c, r * .32f)) }
        else -> { moveTo(x, y - r); lineTo(x + r * .7f, y + r * .35f); lineTo(x - r * .7f, y + r * .35f); close(); moveTo(x, y + r * .35f); lineTo(x, y + r) }
    }
}

// ==================== COVER AND GUIDE ====================

private fun codeSample(marks: String = "", text: String = "LOOK BEFORE YOU LEAP."): SecretCodeState {
    val key = (0 until 26).map { (it * 7 + 3) % 26 }
    var s = SecretCodeState(text, key, given = "")
    val m = CharArray(26) { ' ' }; for (c in marks) m[s.key[c - 'A']] = c; s = s.copy(marks = m.concatToString())
    return s
}

private fun DrawScope.codeMini(ink: PuzzleInk, s: SecretCodeState, look: CodeLook, aspect: Float = 1.05f) {
    val h = min(size.height, size.width / aspect); val w = h * aspect
    translate((size.width - w) / 2, (size.height - h) / 2) {
        val sz = Size(w, h); val sp = CodeSpace(sz, s.text)
        drawCodeSlate(sp, false); drawCodeSaying(ink, sp, s, look)
    }
}

internal val SecretCodeCover: DrawScope.(TextMeasurer) -> Unit = { m ->
    val s = codeSample("LOKE").let { it.copy(picked = it.key['F' - 'A']) }
    codeMini(PuzzleInk(m), s, CodeLook(.6f, 0f, emptySet(), 0f, -1, 0f) { 1f })
}

internal val SecretCodeGuide = listOf(
    GuidePage("Every symbol is a letter", "The same symbol always stands for the same letter. Tap a symbol to pick it.", 3.6f) { t, m ->
        val s = codeSample("").let { it.copy(picked = if (t > .8f) it.key['O' - 'A'] else -1) }
        codeMini(PuzzleInk(m), s, CodeLook((sin(t * 5f) + 1f) / 2f, 0f, emptySet(), 0f, -1, 0f) { 1f })
    },
    GuidePage("Pick a letter", "Choose a letter on the keys and every copy of that symbol shows it. Change it any time.", 3.8f) { t, m ->
        val marks = when { t < 1f -> ""; t < 1.8f -> "O"; t < 2.6f -> "OE"; else -> "OEL" }
        val s = codeSample(marks).let { it.copy(picked = it.key[(if (t < 1f) 'O' else if (t < 1.8f) 'E' else 'L') - 'A']) }
        codeMini(PuzzleInk(m), s, CodeLook(.5f, 0f, emptySet(), 0f, -1, 0f) { 1f })
    },
    GuidePage("Short words help", "One-letter and short words come first. YOU and THE are good starts.", 3.6f) { t, m ->
        val s = codeSample(if (t < 1.4f) "OEL" else "OELYUA")
        codeMini(PuzzleInk(m), s, CodeLook(.5f, 0f, emptySet(), 0f, -1, 0f) { 1f })
    },
    GuidePage("Hint, Check and Endless", "Hint writes in one letter. Check marks letters that are not right yet. Endless brings saying after saying.", 3.8f) { t, m ->
        val s = codeSample("OELYUAFR").let { it.copy(marks = it.marks.replace('R', 'K').let { mk -> mk }) }
        val bad = setOf(s.key['R' - 'A']); val k = ((sin(t * 3f) + 1f) / 2f)
        codeMini(PuzzleInk(m), s, CodeLook(.5f, 0f, bad, k, -1, 0f) { 1f })
    }
)
