package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.Crypto
import com.topgames.core.games.CryptoHint
import com.topgames.core.games.CryptoState
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

// Cryptogram: an old saying in code, written on a parchment scroll between two wooden rollers.
// Pick a letter, type what it stands for, and it fills in everywhere that code letter stands.

@Composable
internal fun CryptoGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) = WordFiles("sayings") {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<CryptoState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.key.length == 26 && it.guess.size == 26 && Crypto.sayings.getOrNull(it.id)?.text == it.text }
        val first = remember(session) { saved ?: if (endless) Crypto.endless(prefs.number("grade", 1), Random.nextInt(1, Int.MAX_VALUE)) else Crypto.new(level) }
        CryptoTable(game, state, store, prefs, endless, first)
    }
}

@Composable
private fun CryptoTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: CryptoState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    var now by remember(session) { mutableStateOf(first) }
    var finished by remember(session) { mutableStateOf(false) }
    var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    var hint by remember(session) { mutableStateOf<CryptoHint?>(null) }
    var options by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var note by remember(session) { mutableStateOf<String?>(null) }; var noteJob by remember(session) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val deal = remember(session) { Animatable(0f) }; val glow = remember(session) { Animatable(0f) }; val wave = remember(session) { Animatable(0f) }; val seal = remember(session) { Animatable(0f) }
    val pop = remember(session) { Animatable(1f) }; var popCode by remember(session) { mutableStateOf(-1) }
    var boardPx by remember { mutableStateOf(Size(1f, 1f)) }
    val ink = rememberPuzzleInk(); val showWrong = prefs.on("wrong", false)
    LaunchedEffect(session) { deal.animateTo(1f, tween(900, easing = LinearEasing)) }
    LaunchedEffect(hint) { if (hint != null) while (true) { glow.animateTo(1f, tween(600)); glow.animateTo(.3f, tween(600)) } else glow.snapTo(0f) }

    fun say(words: String) { note = words; noteJob?.cancel(); noteJob = scope.launch { delay(1700); note = null } }

    suspend fun next() {
        val old = now; deal.animateTo(0f, tween(320))
        now = Crypto.endless(prefs.number("grade", 1), Random.nextInt(1, Int.MAX_VALUE), old.id).copy(done = old.done, points = old.points, streak = old.streak)
        hint = null; cheer = null; finished = false; wave.snapTo(0f); seal.snapTo(0f); store.playClip("paper_swipe_brush.wav", gain = .5f)
        deal.animateTo(1f, tween(900, easing = LinearEasing))
    }
    fun finish() {
        if (finished) return
        finished = true; hint = null
        if (!now.settled) now = if (endless) now.copy(settled = true, done = now.done + 1, streak = now.streak + 1, points = now.points + Crypto.score(now), at = -1) else now.copy(settled = true, at = -1)
        scope.launch {
            delay(250); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            launch { wave.snapTo(0f); wave.animateTo(1f, tween(1300, easing = LinearEasing)) }
            for (k in 0..4) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 12, 16)[k], .65f); delay(110) }
            delay(300); store.playClip("crypto_seal.wav", gain = .7f); seal.animateTo(1f, spring(dampingRatio = .45f, stiffness = 260f))
            val g = cryptoLayout(boardPx, now); sparks.burst(g.sealAt, Color(0xFFE0483E), g.cell * 1.2f, 10, 1f)
            cheer = Crypto.praise(now); delay(900)
            when {
                endless -> { store.updateVaultBestScore(game, now.done * 100 + now.points / 20); delay(1600); next() }
                else -> { kept = false; store.recordVaultWin(game, Crypto.score(now), Crypto.praise(now), Crypto.stars(now)) }
            }
        }
    }
    LaunchedEffect(session) { if (Crypto.won(now)) { delay(600); finish() } }

    fun land(code: Int) { popCode = code; scope.launch { pop.snapTo(0f); pop.animateTo(1f, spring(dampingRatio = .45f, stiffness = 420f)) } }
    fun write(c: Char) {
        if (finished) return
        val at = now.at.takeIf { it >= 0 && Crypto.codeAt(now, it) >= 0 } ?: Crypto.next(now, -1); if (at < 0) return
        val code = Crypto.codeAt(now, at); val plain = c.lowercaseChar() - 'a'
        if (Crypto.isGiven(now, code)) { now = now.copy(at = Crypto.next(now, at)); say("That letter was given to you"); store.playClip("word_back.wav", gain = .35f); return }
        if (now.guess[code] == plain + 1) { now = now.copy(at = Crypto.next(now, at)); store.playClip("typewriter_key_soft.wav", gain = .4f); return }
        val t = Crypto.put(now.copy(at = at), code, plain)
        if (t.guess == now.guess) { say("${c.uppercaseChar()} is one of the given letters"); store.playClip("word_no.wav", gain = .3f); return }
        now = t; land(code); if (hint?.code == code) hint = null
        val many = Crypto.placesOf(now, code).size
        store.playClip("crypto_key.wav", gain = .7f)
        if (many > 1) scope.launch { for (k in 1 until minOf(many, 4)) { delay(55); store.playClip("word_flip_${k % 3 + 1}.wav", k * 2, .28f) } }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (Crypto.won(now)) finish()
        else if (Crypto.full(now)) say(if (showWrong) "Every letter is filled. Fix the red ones" else "Every letter is filled, but some are not right")
    }
    fun back() {
        if (finished) return
        var at = now.at.takeIf { it >= 0 && Crypto.codeAt(now, it) >= 0 } ?: return
        var code = Crypto.codeAt(now, at)
        if (now.guess[code] == 0 || Crypto.isGiven(now, code)) { at = Crypto.step(now, at, -1); code = Crypto.codeAt(now, at) }
        now = Crypto.clear(now, code).copy(at = at); store.playClip("word_back.wav", gain = .45f)
    }
    fun pick(i: Int) { if (finished) return; now = now.copy(at = i); store.playClip("paper_pencil_tap.wav", gain = .35f) }
    fun move(by: Int) { if (finished || now.at < 0) return; now = now.copy(at = Crypto.step(now, now.at, by)) }
    fun undo() { if (finished || !now.log.canUndo) return; now = Crypto.undo(now); store.playClip("word_back.wav", gain = .45f) }
    fun redo() { if (finished || !now.log.canRedo) return; now = Crypto.redo(now); store.playClip("typewriter_key_soft.wav", gain = .45f) }
    fun askHint() { if (finished) return; hint = Crypto.hint(now) ?: return; val h = hint!!; now = now.copy(at = h.at.min()); store.playClip("marimba_win_note.wav", -5, .5f) }
    fun follow() {
        val h = hint ?: return; hint = null; now = Crypto.follow(now, h).let { it.copy(at = Crypto.next(it, h.at.min())) }
        if (!h.wrong) { land(h.code); store.playClip("word_tile_set.wav", gain = .6f) } else store.playClip("eraser_swish.wav", gain = .5f)
        if (Crypto.won(now)) finish()
    }

    val used = (0..25).filter { now.guess[it] != 0 }.map { 'a' + now.guess[it] - 1 }.toSet()
    val keyLook = WordKeyLook(Color(0xFF2E2826), Color(0xFF0E0A09), Color(0xFFF6E9CF), Color(0xFFC9A251), Color(0xFF3A2610)) { ch -> if (ch in used) Color(0xFF6F655C) to Color(0xFFD9CDBB) else null }

    PuzzleRoom({ k, _ ->
        val c = wordLetterOf(k)
        when {
            options -> false
            c != null -> { write(c); true }
            k == Key.Backspace || k == Key.Delete -> { back(); true }
            k == Key.DirectionLeft -> { move(-1); true }
            k == Key.DirectionRight -> { move(1); true }
            k == Key.Enter || k == Key.NumPadEnter || k == Key.Tab -> { if (!finished) now = now.copy(at = Crypto.next(now, now.at)); true }
            k == Key.Escape -> { hint = null; true }
            else -> false
        }
    }) { low -> BoxWithConstraints(Modifier.fillMaxSize()) { val short = !low && maxHeight < 700.dp
        GameTable(
            ratio = { wide -> if (wide) 1.05f else if (short) 1.5f else .92f }, side = if (low) 330.dp else 380.dp,
            top = { m, _ ->
                val title = if (endless) "Endless  ·  ${Crypto.Grades[now.grade]}" + (if (now.done > 0) "  ·  ${now.done} solved" else "") else "Level ${now.level}"
                val cs = Crypto.codes(now); val right = cs.count { now.guess[it] == Crypto.answerOf(now, it) + 1 }
                PuzzleTop(m, title, if (Crypto.won(now)) "Saying solved!" else "$right of ${cs.size} letters", Crypto.progress(now), { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.words, if (hint?.wrong == true) "Take it out" else "Show me", ::follow, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(if (low) 6.dp else 9.dp)) {
                        WordKeyboard(Modifier.fillMaxWidth().height(if (low) 108.dp else if (short) 124.dp else if (wide) 150.dp else 156.dp), keyLook, null, !finished, ::write, {}, ::back)
                        PuzzleTools(Modifier.fillMaxWidth(), wide, low || short, if (now.log.canUndo && !finished) ::undo else null, if (now.log.canRedo && !finished) ::redo else null,
                            listOf(PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !finished) { askHint() }, endlessTool(store, game.id, endless, true)))
                    }
                }
            }
        ) { _ ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize().onSizeChanged { boardPx = Size(it.width.toFloat(), it.height.toFloat()) }
                    .semantics { contentDescription = cryptoReading(now) }
                    .pointerInput(session) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); val g = cryptoLayout(Size(size.width.toFloat(), size.height.toFloat()), now)
                            g.spotAt(down.position)?.let { if (Crypto.codeAt(now, it) >= 0) pick(it) }
                        }
                    }) {
                    val g = cryptoLayout(size, now)
                    drawCryptoBoard(ink, g, now, CryptoLook(hint, glow.value, popCode, pop.value, wave.value, seal.value, deal.value, showWrong, !finished))
                }
                SparkLayer(sparks, Modifier.fillMaxSize())
                Box(Modifier.align(Alignment.TopCenter).padding(top = 4.dp)) { WordNote(note) }
                Cheer(cheer)
            }
        }
        OptionsSheet(options, "Options", { options = false }) {
            SwitchRow("Show wrong letters", "A letter that is not right turns red", showWrong) { prefs.set("wrong", it) }
            if (endless) ChoiceRow("How hard", "Starts a new saying", Crypto.Grades, prefs.number("grade", 1)) { prefs.set("grade", it); options = false; if (!finished) { finished = true; scope.launch { next() } } }
            Text("Each letter of the saying is swapped for another. Tap a letter and type what you think it stands for: it fills in everywhere at once. Later levels are longer and give fewer letters away.", color = Look.InkSoft, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(4.dp))
        }
    } }
}

private fun cryptoReading(s: CryptoState): String = "Cryptogram, ${s.source}. " + s.text.indices.joinToString("") { i -> val c = Crypto.codeAt(s, i); if (c < 0) s.text[i].toString() else if (s.guess[c] != 0) ('a' + s.guess[c] - 1).toString() else "blank " }

// ==================== THE SCROLL ====================

/** Where each place of the saying lies on the parchment: [x] and [y] are the top left of its cell. */
private class CryptoSpot(val i: Int, val x: Float, val y: Float, val w: Float)
private class CryptoGeometry(val spots: List<CryptoSpot>, val cell: Float, val high: Float, val paper: Offset, val paperSize: Size, val roller: Float, val sourceAt: Offset, val sealAt: Offset) {
    fun spotAt(p: Offset): Int? = spots.filter { p.y >= it.y - high * .15f && p.y <= it.y + high * 1.1f }.minByOrNull { kotlin.math.abs(it.x + it.w / 2 - p.x) }?.takeIf { kotlin.math.abs(it.x + it.w / 2 - p.x) < cell * 1.2f }?.i
}

private fun cryptoMark(c: Char) = !Crypto.isLetter(c)

/** Lays the saying out in lines on the parchment, with cells as large as the room allows. */
private fun cryptoLayout(area: Size, s: CryptoState): CryptoGeometry {
    val roller = minOf(area.width * .075f, area.height * .085f)
    val paper = Offset(area.width * .075f, roller * .55f); val paperSize = Size(area.width * .85f, area.height - roller * 1.1f)
    val padX = paperSize.width * .06f; val top = paper.y + roller * .75f + paperSize.height * .02f
    val roomW = paperSize.width - padX * 2; val roomH = paperSize.height - roller * 1.5f - paperSize.height * .04f
    val words = s.text.split(' ').filter { it.isNotEmpty() }
    fun width(w: String) = w.sumOf { (if (cryptoMark(it)) .55 else 1.0) }.toFloat()
    var best: Pair<Float, List<List<String>>>? = null
    for (cols in 8..26) {
        val lines = ArrayList<MutableList<String>>(); var used = 0f; var fits = true
        for (w in words) { val ww = width(w); if (ww > cols) { fits = false; break }
            if (lines.isEmpty() || used + (if (used > 0f) 1f else 0f) + ww > cols) { lines += mutableListOf(w); used = ww } else { lines.last() += w; used += 1f + ww } }
        if (!fits) continue
        // The cells grow as large as both the width and the height allow.
        val u = minOf(roomW / cols, roomH / ((lines.size + .75f) * 1.62f), roomW / 8f)
        if (best == null || u > best.first * 1.02f) best = u to lines
    }
    val (u, lines) = best!!; val high = u * 1.62f
    val total = lines.size * high + high * .75f; var y = top + (roomH - total) / 2
    val spots = ArrayList<CryptoSpot>(); var i = 0
    for (line in lines) {
        val lw = line.sumOf { width(it).toDouble() }.toFloat() + (line.size - 1); var x = paper.x + padX + (roomW - lw * u) / 2
        for ((k, w) in line.withIndex()) {
            if (k > 0) { while (i < s.text.length && s.text[i] == ' ') i++; x += u }
            for (ch in w) { while (i < s.text.length && s.text[i] == ' ') i++; val cw = if (cryptoMark(ch)) u * .55f else u; spots += CryptoSpot(i, x, y, cw); x += cw; i++ }
        }
        y += high
    }
    val sourceAt = Offset(paper.x + paperSize.width / 2, y + high * .4f)
    val sealAt = Offset(paper.x + paperSize.width - padX * .2f - u * .9f, paper.y + paperSize.height - roller * .75f - u * 1.2f)
    return CryptoGeometry(spots, u, high, paper, paperSize, roller, sourceAt, sealAt)
}

private class CryptoLook(val hint: CryptoHint?, val glow: Float, val popCode: Int, val pop: Float, val wave: Float, val seal: Float, val deal: Float, val showWrong: Boolean, val picking: Boolean)

private val CryptoGrain = Random(11).let { r -> List(22) { Triple(r.nextFloat(), r.nextFloat(), r.nextFloat()) } }

private fun DrawScope.drawCryptoScroll(g: CryptoGeometry) {
    val dark = Look.dark; val p = g.paper; val ps = g.paperSize; val rr = g.roller
    val sheetHi = if (dark) Color(0xFFE6D2A8) else Color(0xFFF8EBCB); val sheetLo = if (dark) Color(0xFFC9AF80) else Color(0xFFE9D2A2)
    // Shadow, then the parchment with darker edges where it curls round the rollers.
    drawRoundRect(Color.Black.copy(alpha = .22f), p + Offset(rr * .12f, rr * .35f), ps, CornerRadius(rr * .2f))
    drawRect(Brush.verticalGradient(listOf(sheetLo, sheetHi, sheetHi, sheetLo), p.y, p.y + ps.height), p, ps)
    drawRect(Brush.horizontalGradient(listOf(Color(0xFF8A5A2B).copy(alpha = .22f), Color.Transparent, Color.Transparent, Color(0xFF8A5A2B).copy(alpha = .26f)), p.x, p.x + ps.width), p, ps)
    for ((a, b, w) in CryptoGrain) {
        val y = p.y + ps.height * (.08f + a * .84f); val x0 = p.x + ps.width * b * .7f
        drawLine(Color(0xFF8A6235).copy(alpha = .05f + .06f * w), Offset(x0, y), Offset(x0 + ps.width * (.12f + .25f * w), y + ps.height * .004f), rr * .03f, StrokeCap.Round)
    }
    // A few small stains, as old paper has.
    drawCircle(Color(0xFFB07B3E).copy(alpha = .06f), ps.width * .09f, p + Offset(ps.width * .82f, ps.height * .3f))
    drawCircle(Color(0xFFB07B3E).copy(alpha = .05f), ps.width * .06f, p + Offset(ps.width * .14f, ps.height * .74f))
    // The two rollers with brass ends.
    for (top in listOf(true, false)) {
        val cy = if (top) p.y + rr * .05f else p.y + ps.height - rr * .05f; val x0 = p.x - ps.width * .025f; val w = ps.width * 1.05f
        drawRoundRect(Color.Black.copy(alpha = .25f), Offset(x0, cy - rr * .42f + rr * .2f), Size(w, rr * .9f), CornerRadius(rr * .45f))
        drawRoundRect(Brush.verticalGradient(listOf(if (dark) Color(0xFF9A6A42) else Color(0xFFC48A55), if (dark) Color(0xFF5E3B22) else Color(0xFF8A5530), if (dark) Color(0xFF3E2716) else Color(0xFF5E361C)), cy - rr * .45f, cy + rr * .45f), Offset(x0, cy - rr * .45f), Size(w, rr * .9f), CornerRadius(rr * .45f))
        drawRoundRect(Color.White.copy(alpha = .28f), Offset(x0 + rr * .4f, cy - rr * .32f), Size(w - rr * .8f, rr * .14f), CornerRadius(rr * .07f))
        for (end in listOf(x0 - rr * .35f, x0 + w + rr * .35f)) {
            drawCircle(Color.Black.copy(alpha = .25f), rr * .55f, Offset(end, cy + rr * .12f))
            drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFE7A0), Color(0xFFD9A440), Color(0xFF8C5E16)), Offset(end - rr * .18f, cy - rr * .18f), rr * .7f), rr * .55f, Offset(end, cy))
            drawCircle(Color(0xFF7A4E10).copy(alpha = .5f), rr * .22f, Offset(end, cy), style = Stroke(rr * .07f))
        }
    }
}

/** The scroll with the saying. Read every animated value here, never in composition. */
private fun DrawScope.drawCryptoBoard(ink: PuzzleInk, g: CryptoGeometry, s: CryptoState, l: CryptoLook) {
    drawCryptoScroll(g)
    val picked = if (l.picking && s.at >= 0) Crypto.codeAt(s, s.at) else -1
    val wrong = if (l.showWrong) Crypto.wrongCodes(s) else emptySet()
    val hint = l.hint; val u = g.cell; val h = g.high
    val inkCol = Color(0xFF22304F); val given = Color(0xFF8B3A1E); val sepia = Color(0xFF7A5A3A); val red = Color(0xFFD0342C)
    val letters = g.spots.filter { Crypto.codeAt(s, it.i) >= 0 }; val order = letters.withIndex().associate { (k, sp) -> sp.i to k / letters.size.coerceAtLeast(1).toFloat() }
    for (sp in g.spots) {
        val k = ((l.deal - (order[sp.i] ?: 0f) * .5f) / .5f).coerceIn(0f, 1f); if (k <= 0f) continue
        val code = Crypto.codeAt(s, sp.i); val ch = s.text[sp.i]
        val lift = if (l.wave > 0f && l.wave < 1f) { val t = ((l.wave * 1.6f - (order[sp.i] ?: 0f) * .6f) / .45f).coerceIn(0f, 1f); sin(t * PI.toFloat()) * h * .14f } else 0f
        val x = sp.x; val y = sp.y - lift + (1f - k) * h * .3f; val mid = x + sp.w / 2
        if (code < 0) { with(ink) { word(ch.toString(), Offset(mid, y + h * .36f), u * .62f, sepia, FontWeight.Black, k) }; continue }
        val box = Offset(x + u * .05f, y + h * .02f); val boxSize = Size(u * .9f, h * .9f); val r = CornerRadius(u * .16f)
        if (hint != null && sp.i in hint.because && sp.i !in hint.at) drawRoundRect(Color(0xFF5FB98A).copy(alpha = .28f * k), box, boxSize, r)
        if (code == picked) drawRoundRect(Color(0xFFFFC94A).copy(alpha = .34f * k), box, boxSize, r)
        if (hint != null && sp.i in hint.at) drawRoundRect(Color(0xFFFFB020).copy(alpha = (.25f + .45f * l.glow) * k), box, boxSize, r, style = Stroke(u * .1f))
        if (l.picking && sp.i == s.at) drawRoundRect(Color(0xFFB8741A).copy(alpha = k), box, boxSize, r, style = Stroke(u * .08f))
        val gv = s.guess[code]
        if (gv != 0) {
            val sc = if (code == l.popCode) .6f + .4f * l.pop else 1f
            val col = when { Crypto.isGiven(s, code) -> given; code in wrong -> red; else -> inkCol }
            scale(sc, Offset(mid, y + h * .34f)) { with(ink) { word(('A' + gv - 1).toString(), Offset(mid, y + h * .34f), u * .78f, col, FontWeight.Black, k) } }
            if (code in wrong) { val wy = y + h * .62f; val path = Path().apply { moveTo(x + u * .18f, wy); var xx = x + u * .18f; var up = true; while (xx < x + u * .82f) { xx += u * .1f; lineTo(xx, wy + (if (up) -1 else 1) * u * .04f); up = !up } }; drawPath(path, red.copy(alpha = .8f * k), style = Stroke(u * .045f)) }
        }
        drawLine(sepia.copy(alpha = .55f * k), Offset(x + u * .16f, y + h * .64f), Offset(x + u * .84f, y + h * .64f), u * .05f, StrokeCap.Round)
        with(ink) { word(('A' + code).toString(), Offset(mid, y + h * .82f), u * .40f, sepia.copy(alpha = .9f), FontWeight.Bold, k) }
    }
    // The source, and a wax seal once the saying is read.
    with(ink) { word("~ ${s.source} ~", g.sourceAt, minOf(u * .5f, g.paperSize.width * .045f), Color(0xFF6E4A2A).copy(alpha = l.deal.coerceIn(0f, 1f)), FontWeight.Bold) }
    if (l.seal > .01f) drawCryptoSeal(g.sealAt, u * 1.0f * l.seal)
}

private fun DrawScope.drawCryptoSeal(c: Offset, r: Float) {
    if (r <= 0f) return
    drawCircle(Color.Black.copy(alpha = .25f), r * 1.05f, c + Offset(r * .08f, r * .16f))
    val blob = Path(); for (k in 0 until 14) { val a = k / 14f * 2 * PI.toFloat(); val rr = r * (1f + .08f * sin(a * 5f)); val p = c + Offset(kotlin.math.cos(a) * rr, sin(a) * rr); if (k == 0) blob.moveTo(p.x, p.y) else blob.lineTo(p.x, p.y) }; blob.close()
    drawPath(blob, com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFE5594B), Color(0xFFB0221B), Color(0xFF7A120E)), c - Offset(r * .3f, r * .3f), r * 1.4f))
    drawCircle(Color(0xFF7A120E).copy(alpha = .6f), r * .68f, c, style = Stroke(r * .08f))
    // A small star pressed into the wax.
    val star = Path(); for (k in 0 until 10) { val a = -PI.toFloat() / 2 + k * PI.toFloat() / 5; val rr = if (k % 2 == 0) r * .42f else r * .18f; val p = c + Offset(kotlin.math.cos(a) * rr, sin(a) * rr); if (k == 0) star.moveTo(p.x, p.y) else star.lineTo(p.x, p.y) }; star.close()
    drawPath(star, Color(0xFF8E1610)); translate(-r * .03f, -r * .03f) { drawPath(star, Color(0xFFF07A6A).copy(alpha = .55f), style = Stroke(r * .04f)) }
    drawCircle(Color.White.copy(alpha = .3f), r * .22f, c - Offset(r * .45f, r * .45f))
}

// ==================== COVER AND GUIDE ====================

private fun cryptoSample(guess: String = ""): CryptoState {
    val text = "Little strokes fell great oaks."; val key = "QWERTYUIOPASDFGHJKLZXCVBNM"
    val g = MutableList(26) { 0 }; for (c in guess) g[key[c - 'a'] - 'A'] = c - 'a' + 1
    return CryptoState(text, "Benjamin Franklin", key, g, "", at = -1)
}

private fun DrawScope.cryptoMini(ink: PuzzleInk, s: CryptoState, area: Size, at: Offset, l: CryptoLook) {
    translate(at.x, at.y) { drawCryptoBoard(ink, cryptoLayout(area, s), s, l) }
}

internal val CryptoCover: DrawScope.(TextMeasurer) -> Unit = { m ->
    val ink = PuzzleInk(m); val w = minOf(size.width * .7f, size.height * .86f * 1.25f); val h = w / 1.25f
    cryptoMini(ink, cryptoSample("lteroak"), Size(w, h), Offset((size.width - w) / 2, (size.height - h) / 2), CryptoLook(null, 0f, -1, 1f, 0f, 1f, 1f, false, false))
}

internal val CryptoGuide = listOf(
    GuidePage("Every letter in code", "Each letter of an old saying is swapped for another. The small letters are the code.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val w = minOf(size.width * .86f, size.height * .9f * 1.3f)
        cryptoMini(ink, cryptoSample(), Size(w, w / 1.3f), Offset((size.width - w) / 2, size.height * .02f), CryptoLook(null, 0f, -1, 1f, 0f, 0f, (t / 1.2f).coerceIn(0f, 1f), false, false))
    },
    GuidePage("Write once, see it everywhere", "Tap a letter and type what it stands for. It fills in every place that code letter stands.", 4.2f) { t, m ->
        val ink = PuzzleInk(m); val w = minOf(size.width * .86f, size.height * .9f * 1.3f); val s0 = cryptoSample("lo")
        val typed = t > 1.4f; val s = if (typed) cryptoSample("lot") else s0
        val pop = if (typed) ((t - 1.4f) / .4f).coerceIn(0f, 1f) else 1f
        cryptoMini(ink, s.copy(at = 2), Size(w, w / 1.3f), Offset((size.width - w) / 2, size.height * .02f), CryptoLook(null, 0f, s.key['t' - 'a'] - 'A', pop, 0f, 0f, 1f, false, true))
    },
    GuidePage("Hints show the way", "Stuck? A hint explains the next letter in one sentence and lights it up.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val w = minOf(size.width * .86f, size.height * .9f * 1.3f); val s = cryptoSample("lttero")
        val code = s.key['k' - 'a'] - 'A'; val at = Crypto.placesOf(s, code)
        cryptoMini(ink, s, Size(w, w / 1.3f), Offset((size.width - w) / 2, size.height * .02f), CryptoLook(CryptoHint("", code, 10, at), (sin(t * 4f) + 1f) / 2f, -1, 1f, 0f, 0f, 1f, false, false))
    },
    GuidePage("Collect the sayings", "Solve one to read it whole. Levels grow longer and give fewer letters. Endless never stops.", 3.6f) { t, m ->
        val ink = PuzzleInk(m); val w = minOf(size.width * .86f, size.height * .9f * 1.3f)
        cryptoMini(ink, cryptoSample("littlestrokesfellgreatoaks"), Size(w, w / 1.3f), Offset((size.width - w) / 2, size.height * .02f), CryptoLook(null, 0f, -1, 1f, (t / 1.6f).coerceIn(0f, 1f), smooth(t, 1.2f, 1.6f), 1f, false, false))
    }
)
