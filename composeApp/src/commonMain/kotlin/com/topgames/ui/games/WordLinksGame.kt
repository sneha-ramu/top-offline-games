package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochDay
import com.topgames.core.games.LinksHint
import com.topgames.core.games.WordLinks
import com.topgames.core.games.WordLinksState
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

// Word Links: sixteen paper cards pinned to a cork board. Four that belong together fly up and become a coloured ribbon.

@Composable
internal fun WordLinksGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) = WordFiles("links") {
    val daily = state.dailyModeActive; val endless = !daily && game.id in state.config.endlessGames
    key(endless, daily) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<WordLinksState>(store, game.id, session) { it.endless == endless && it.daily == daily && (endless || daily || it.level == level) && it.groups.size == 4 && it.puzzle < WordLinks.bank.size }
        val first = remember(session) {
            saved ?: when {
                daily -> WordLinks.daily(currentEpochDay())
                endless -> WordLinks.endless(prefs.number("grade", 1), Random.nextInt(1, Int.MAX_VALUE))
                else -> WordLinks.new(level, Random.nextInt())
            }
        }
        LinksTable(game, state, store, prefs, endless, first)
    }
}

/** The ribbon colours, easiest group first. Light enough for dark ink by day and by night. */
private val LinksRibbons = listOf(Color(0xFFF4C542), Color(0xFF5EC4B6), Color(0xFFF08A6C), Color(0xFFA98BE0))

@Composable
private fun LinksTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: WordLinksState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    var now by remember(session) { mutableStateOf(first) }
    var finished by remember(session) { mutableStateOf(false) }
    var kept by remember(session) { mutableStateOf(true) }
    var busy by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    var hint by remember(session) { mutableStateOf<LinksHint?>(null) }
    var options by remember(session) { mutableStateOf(false) }
    var note by remember(session) { mutableStateOf<String?>(null) }; var noteJob by remember(session) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    // Where each card is, in grid units (column, row), so moves are smooth whatever the board size.
    val spots = remember(session) { HashMap<String, Animatable<Offset, AnimationVector2D>>() }
    val hops = remember(session) { HashMap<String, Animatable<Float, androidx.compose.animation.core.AnimationVector1D>>() }
    val shake = remember(session) { Animatable(0f) }; val deal = remember(session) { Animatable(0f) }
    var landing by remember(session) { mutableStateOf(-1) }; val ribbonIn = remember(session) { Animatable(1f) }
    var pinLost by remember(session) { mutableStateOf(-1) }; val pinFall = remember(session) { Animatable(1f) }
    var boardPx by remember { mutableStateOf(Size(1f, 1f)) }
    val ink = rememberLinksInk()

    fun target(s: WordLinksState): Map<String, Offset> = s.order.mapIndexed { i, w -> w to Offset((i % 4).toFloat(), (s.solved.size + i / 4).toFloat()) }.toMap()
    fun place(s: WordLinksState, snap: Boolean) {
        val t = target(s)
        for ((i, e) in t.entries.withIndex()) { val a = spots.getOrPut(e.key) { Animatable(e.value, Offset.VectorConverter) }
            if (snap) scope.launch { a.snapTo(e.value) } else scope.launch { delay(i * 12L); a.animateTo(e.value, spring(dampingRatio = .78f, stiffness = 330f)) } }
    }
    LaunchedEffect(session) { place(now, true); deal.animateTo(1f, tween(700, easing = LinearEasing)) }

    fun say(words: String) { note = words; noteJob?.cancel(); noteJob = scope.launch { delay(1700); note = null } }
    fun ribbonCentre(row: Int): Offset { val g = linksGeometry(boardPx); return Offset(g.left + g.gridW / 2, g.top + row * (g.cardH + g.gap) + g.cardH / 2) }

    /** Endless: the next puzzle, tally carried on. */
    suspend fun next() {
        val old = now; deal.animateTo(0f, tween(280))
        now = WordLinks.endless(prefs.number("grade", 1), Random.nextInt(1, Int.MAX_VALUE), old.puzzle).copy(streak = old.streak, done = old.done, points = old.points)
        spots.clear(); place(now, true); hint = null; cheer = null; finished = false; landing = -1; pinLost = -1; store.playClip("paper_swipe_brush.wav", gain = .5f)
        deal.animateTo(1f, tween(700, easing = LinearEasing))
    }

    /** Moves the four cards of group [g] up into its ribbon row, then lets the ribbon glow in. [s] already has the group found. */
    suspend fun land(g: Int, s: WordLinksState, quiet: Boolean = false) {
        val row = s.solved.size - 1; val words = s.groups[g].words
        landing = g; ribbonIn.snapTo(0f)
        for ((k, w) in words.withIndex()) { val a = spots.getOrPut(w) { Animatable(Offset(k.toFloat(), row.toFloat()), Offset.VectorConverter) }; scope.launch { delay(k * 40L); a.animateTo(Offset(k.toFloat(), row.toFloat()), spring(dampingRatio = .8f, stiffness = 300f)) } }
        now = s; place(s, false)
        delay(420)
        store.playClip(if (quiet) "word_card_drop.wav" else "word_group.wav", if (quiet) 0 else s.solved.size - 1, if (quiet) .5f else .75f)
        if (!quiet) { val c = ribbonCentre(row); val g2 = linksGeometry(boardPx); for (k in 0..3) sparks.burst(c + Offset((k - 1.5f) * g2.cardW, 0f), listOf(LinksRibbons[s.groups[g].tier], Color.White, Color(0xFFFFE08A))[k % 3], g2.cardH, 7, .9f) }
        ribbonIn.animateTo(1f, spring(dampingRatio = .55f, stiffness = 260f))
        landing = -1
    }

    fun finish() {
        if (finished) return
        finished = true; hint = null; val win = WordLinks.won(now)
        if (!now.settled) {
            prefs.set("played", prefs.number("played", 0) + 1)
            if (win) { prefs.set("won", prefs.number("won", 0) + 1); if (now.mistakes == 0) prefs.set("perfect", prefs.number("perfect", 0) + 1); val st = prefs.number("streak", 0) + 1; prefs.set("streak", st); prefs.set("best", maxOf(st, prefs.number("best", 0))) } else prefs.set("streak", 0)
            now = if (endless) now.copy(settled = true, done = now.done + 1, streak = if (win) now.streak + 1 else 0, points = now.points + if (win) WordLinks.score(now) else 0) else now.copy(settled = true)
        }
        scope.launch {
            if (win) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); cheer = WordLinks.praise(now); for (k in 0..4) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 12, 16)[k], .7f); delay(100) }; delay(500) }
            else {
                // Show the answers, one ribbon at a time.
                delay(500)
                for (g in WordLinks.left(now)) { now = now.copy(picked = now.groups[g].words.filter { it in now.order }); delay(380); land(g, WordLinks.showGroup(now, g).copy(settled = now.settled), quiet = true); delay(160) }
                delay(500)
            }
            when {
                endless -> { store.updateVaultBestScore(game, now.streak.coerceAtLeast(1) * 100 + now.points / 10); delay(if (win) 1300 else 2400); next() }
                now.daily -> if (win) store.recordVaultWin(game, WordLinks.score(now), "Today's links found!", WordLinks.stars(now)) else store.recordVaultLoss(game, "Out of chances", "A fresh board comes tomorrow.")
                else -> { kept = false; if (win) store.recordVaultWin(game, WordLinks.score(now), WordLinks.praise(now), WordLinks.stars(now)) else store.recordVaultLoss(game, "Out of chances", "The groups are on the board. Have another go.") }
            }
        }
    }
    LaunchedEffect(session) { if (WordLinks.over(now) && !(now.daily && now.settled)) { delay(700); finish() } }

    fun tap(word: String) {
        if (finished || busy || WordLinks.over(now)) return
        val before = now.picked.size; val was = word in now.picked; now = WordLinks.pick(now, word)
        if (now.picked.size == before && !was) { say("Four at a time"); return }
        store.playClip(if (was) "word_card_drop.wav" else "word_card_pick.wav", if (was) 0 else now.picked.size, .6f)
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    fun shuffle() { if (finished || busy) return; now = WordLinks.shuffle(now, Random.nextInt()); place(now, false); store.playClip("paper_swipe_brush.wav", gain = .45f) }
    fun clearPicks() { if (finished || busy || now.picked.isEmpty()) return; now = WordLinks.clear(now); store.playClip("word_card_drop.wav", gain = .5f) }
    fun check() {
        if (finished || busy || WordLinks.over(now)) return
        when (val c = WordLinks.check(now)) {
            is WordLinks.Check.Refused -> { if (c.why.isNotEmpty()) say(c.why); store.playClip("word_no.wav", gain = .45f) }
            is WordLinks.Check.Found -> { busy = true; hint = null; val picked = now.picked
                scope.launch {
                    for ((k, w) in picked.withIndex()) { val h = hops.getOrPut(w) { Animatable(0f) }; launch { delay(k * 85L); h.snapTo(0f); h.animateTo(1f, tween(300, easing = LinearEasing)); h.snapTo(0f) } }
                    delay(4 * 85L + 260); land(c.group, c.state); busy = false
                    if (WordLinks.won(now)) finish()
                } }
            is WordLinks.Check.Wrong -> { busy = true; val picked = now.picked
                scope.launch {
                    for ((k, w) in picked.withIndex()) { val h = hops.getOrPut(w) { Animatable(0f) }; launch { delay(k * 85L); h.snapTo(0f); h.animateTo(1f, tween(300, easing = LinearEasing)); h.snapTo(0f) } }
                    delay(4 * 85L + 240)
                    now = c.state; pinLost = now.mistakes - 1; launch { pinFall.snapTo(0f); pinFall.animateTo(1f, tween(650)) }
                    store.playClip("word_no.wav", gain = .6f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (c.close) say("One away!") else if (!WordLinks.lost(now)) say("Not a group")
                    shake.snapTo(1f); shake.animateTo(0f, tween(460, easing = LinearEasing)); busy = false
                    if (WordLinks.lost(now)) finish()
                } }
        }
    }
    fun askHint() { if (finished || busy || WordLinks.over(now)) return; hint = WordLinks.hint(now) ?: return; store.playClip("marimba_win_note.wav", -5, .5f) }
    fun follow() { val h = hint ?: return; hint = null; now = WordLinks.take(now, h); store.playClip("word_card_pick.wav", 4, .6f) }

    PuzzleRoom({ k, _ ->
        when {
            options -> false
            k == Key.Enter || k == Key.NumPadEnter -> { check(); true }
            k == Key.Escape -> { if (hint != null) hint = null else clearPicks(); true }
            k == Key.Spacebar -> { shuffle(); true }
            else -> false
        }
    }) { low ->
        GameTable(
            ratio = { _ -> LINKS_RATIO }, side = if (low) 330.dp else 360.dp,
            top = { m, _ ->
                val title = (if (endless) "Endless  ·  ${WordLinks.Grades[now.grade]}" else if (now.daily) "Today's board" else "Level ${now.level}") + (if (endless && now.streak > 0) "  ·  ${now.streak} in a row" else "")
                val value = when { WordLinks.lost(now) -> "Out of chances"; WordLinks.won(now) -> "All four found!"; else -> "${now.solved.size} of 4 groups" }
                PuzzleTop(m, title, value, now.solved.size / 4f, { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.words, "Pick them", ::follow, { hint = null }, m) {
                    Column(verticalArrangement = Arrangement.spacedBy(if (low) 6.dp else 9.dp)) {
                        val ready = !finished && !busy && !WordLinks.over(now)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LookButton("Clear", Modifier.weight(1f), quiet = true, height = if (low) 46.dp else 54.dp) { clearPicks() }
                            LookButton(if (now.picked.size == 4) "Check" else "Pick ${4 - now.picked.size} more", Modifier.weight(1.6f), Icons.Rounded.Check, height = if (low) 46.dp else 54.dp) { check() }
                        }
                        if (low) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            RoundTool(PuzzleTool(Icons.Rounded.Shuffle, "Shuffle", ready = ready) { shuffle() })
                            RoundTool(PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = ready) { askHint() })
                            RoundTool(PuzzleTool(if (now.daily) Icons.Rounded.Flag else Icons.Rounded.CalendarToday, if (now.daily) "Levels" else "Today") { store.playTap(); store.openVaultGame(game, !now.daily) })
                            if (!now.daily) RoundTool(endlessTool(store, game.id, endless, !busy))
                        } else {
                            val tiles = buildList<@Composable (Modifier) -> Unit> {
                                add { md -> ToolTile(md, Icons.Rounded.Shuffle, "Shuffle", ready = ready) { shuffle() } }
                                add { md -> ToolTile(md, Icons.Rounded.Lightbulb, "Hint", ready = ready) { askHint() } }
                                add { md -> ToolTile(md, if (now.daily) Icons.Rounded.Flag else Icons.Rounded.CalendarToday, if (now.daily) "Levels" else "Today", ready = !busy) { store.playTap(); store.openVaultGame(game, !now.daily) } }
                                if (!now.daily) add { md -> EndlessTool(md, store, game.id, endless, !busy) }
                            }
                            ToolGrid(Modifier.fillMaxWidth(), wide, *tiles.toTypedArray())
                        }
                    }
                }
            }
        ) { _ ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize().onSizeChanged { boardPx = Size(it.width.toFloat(), it.height.toFloat()) }
                    .semantics { contentDescription = linksWords(now) }
                    .pointerInput(session) { detectTapGestures { p -> val g = linksGeometry(Size(size.width.toFloat(), size.height.toFloat())); linksWordAt(now, g, p)?.let { tap(it) } } }) {
                    val g = linksGeometry(size); val d = deal.value
                    drawLinksCork(g, size)
                    // Ribbons for the groups found.
                    for ((row, gi) in now.solved.withIndex()) { val k = if (gi == landing) ribbonIn.value else 1f; if (k > .01f) drawLinksRibbon(ink, g, row, now.groups[gi].name, now.groups[gi].words, LinksRibbons[now.groups[gi].tier], k) }
                    // Cards still in play, and the four on their way into a ribbon.
                    val showing = now.order + (if (landing >= 0) now.groups[landing].words else emptyList())
                    for ((i, w) in showing.withIndex()) {
                        val at = spots[w]?.value ?: continue; val fade = if (landing >= 0 && w in now.groups[landing].words) 1f - ribbonIn.value else 1f
                        val enter = ((d - i * .03f) / .45f).coerceIn(0f, 1f); if (enter <= 0f || fade <= .01f) continue
                        val hop = hops[w]?.value ?: 0f; val lift = sin(hop * PI.toFloat()) * g.cardH * .22f
                        val jig = if (w in now.picked && shake.value > 0f) sin(shake.value * 26f) * shake.value * g.cardW * .06f else 0f
                        drawLinksCard(ink, g, at, w, w in now.picked, w in now.marked || hint?.mark?.contains(w) == true, enter * fade, lift, jig)
                    }
                    drawLinksPins(g, now.mistakes, pinLost, pinFall.value)
                }
                SparkLayer(sparks, Modifier.fillMaxSize())
                Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp)) { WordNote(note) }
                Cheer(cheer)
            }
        }
        OptionsSheet(options, "Options", { options = false }) {
            if (endless) ChoiceRow("Which puzzles?", "Starts a new board", WordLinks.Grades, prefs.number("grade", 1)) { prefs.set("grade", it); options = false; if (!finished) { finished = true; now = now.copy(streak = if (now.mistakes == 0 && now.solved.isEmpty()) now.streak else 0); scope.launch { next() } } }
            val played = prefs.number("played", 0)
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                for ((v, label) in listOf("$played" to "Played", "${if (played == 0) 0 else prefs.number("won", 0) * 100 / played}%" to "Won", "${prefs.number("perfect", 0)}" to "Perfect", "${prefs.number("best", 0)}" to "Best run")) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    androidx.compose.material3.Text(v, fontSize = 24.sp, lineHeight = 28.sp, fontWeight = FontWeight.Black); androidx.compose.material3.Text(label, fontSize = 13.sp, lineHeight = 16.sp, color = Look.InkSoft, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private fun linksWords(s: WordLinksState): String {
    val found = s.solved.joinToString(". ") { "${s.groups[it].name}: ${s.groups[it].words.joinToString(", ")}" }
    return "Word Links. ${WordLinks.MISTAKES - s.mistakes} chances left. ${if (found.isNotEmpty()) "Found: $found. " else ""}On the board: ${s.order.joinToString(", ") { if (it in s.picked) "$it, picked" else it }}"
}

// ==================== THE BOARD ====================

private const val LINKS_RATIO = 1.02f

/** Where things are on a board of [area]: the grid's left and top, card size and gap, and the line of pins below. */
private class LinksGeometry(val left: Float, val top: Float, val cardW: Float, val cardH: Float, val gap: Float, val pad: Float, val pinY: Float) { val gridW get() = cardW * 4 + gap * 3 }
private fun linksGeometry(area: Size): LinksGeometry {
    // In card heights: 4 rows, 3 gaps of .14, pins line of .62, padding .30 each side. Width: 4 cards of 1.18 and 3 gaps.
    val h1 = minOf(area.width / (4 * 1.18f + 3 * .14f + 2 * .30f), area.height / (4f + 3 * .14f + .62f + 2 * .30f))
    val cardH = h1; val cardW = h1 * 1.18f; val gap = h1 * .14f; val pad = h1 * .30f
    val gridW = cardW * 4 + gap * 3; val totalH = cardH * 4 + gap * 3 + cardH * .62f + pad * 2
    val left = (area.width - gridW) / 2; val top = (area.height - totalH) / 2 + pad
    return LinksGeometry(left, top, cardW, cardH, gap, pad, top + cardH * 4 + gap * 3 + cardH * .34f)
}

private fun linksWordAt(s: WordLinksState, g: LinksGeometry, p: Offset): String? {
    val col = ((p.x - g.left) / (g.cardW + g.gap)).toInt(); val row = ((p.y - g.top) / (g.cardH + g.gap)).toInt()
    if (p.x < g.left - g.gap / 2 || p.y < g.top - g.gap / 2 || col !in 0..3 || row !in 0..3) return null
    val i = (row - s.solved.size) * 4 + col; return s.order.getOrNull(i)
}

/** A cork board in a soft painted frame, with speckles fixed by a seed so it never shimmers. */
private fun DrawScope.drawLinksCork(g: LinksGeometry, area: Size) {
    val dark = Look.dark; val w = g.gridW + g.pad * 2; val h = g.pinY - g.top + g.cardH * .40f + g.pad * 2; val at = Offset(g.left - g.pad, g.top - g.pad); val r = CornerRadius(g.pad * 1.1f)
    drawRoundRect(Color.Black.copy(alpha = .18f), at + Offset(0f, g.pad * .25f), Size(w, h), r)
    drawRoundRect(if (dark) Color(0xFF5B3F2C) else Color(0xFF9A6A43), at, Size(w, h), r)
    val inner = at + Offset(g.pad * .32f, g.pad * .32f); val iw = Size(w - g.pad * .64f, h - g.pad * .64f); val ir = CornerRadius(g.pad * .8f)
    drawRoundRect(Brush.verticalGradient(listOf(if (dark) Color(0xFF8A6544) else Color(0xFFD9AE7C), if (dark) Color(0xFF735238) else Color(0xFFC7975F)), inner.y, inner.y + iw.height), inner, iw, ir)
    val rnd = Random(77); repeat(240) { val x = inner.x + rnd.nextFloat() * iw.width; val y = inner.y + rnd.nextFloat() * iw.height; drawCircle(if (rnd.nextBoolean()) Color(0xFF5E3A1E).copy(alpha = if (dark) .35f else .22f) else Color.White.copy(alpha = if (dark) .08f else .18f), g.cardH * (.012f + rnd.nextFloat() * .02f), Offset(x, y)) }
    drawRoundRect(Color.Black.copy(alpha = .16f), inner, iw, ir, style = Stroke(g.pad * .14f))
}

/** One paper card at grid place [at]. Picked cards turn ink-blue and lift; a hint's cards wear a gold star. */
private fun DrawScope.drawLinksCard(ink: LinksInk, g: LinksGeometry, at: Offset, word: String, picked: Boolean, marked: Boolean, alpha: Float, lift: Float, jig: Float) {
    val dark = Look.dark; val x = g.left + at.x * (g.cardW + g.gap) + jig; val y = g.top + at.y * (g.cardH + g.gap) - lift; val r = CornerRadius(g.cardH * .14f)
    val s = .86f + .14f * alpha; val c = Offset(x + g.cardW / 2, y + g.cardH / 2)
    scale(s, s, c) {
        drawRoundRect(Color.Black.copy(alpha = (if (picked) .26f else .16f) * alpha), Offset(x, y + g.cardH * (if (picked) .09f else .05f) + lift * .3f), Size(g.cardW, g.cardH), r)
        val face = if (picked) (if (dark) Color(0xFF3C3470) else Color(0xFF3B3566)) else (if (dark) Color(0xFFEFE4CF) else Color(0xFFFFFBF1))
        drawRoundRect(face, Offset(x, y), Size(g.cardW, g.cardH), r, alpha = alpha)
        if (!picked) {
            drawLine(Color(0xFFE07A6A).copy(alpha = .55f * alpha), Offset(x + g.cardW * .08f, y + g.cardH * .2f), Offset(x + g.cardW * .92f, y + g.cardH * .2f), g.cardH * .022f)
            for (k in 1..2) drawLine(Color(0xFF8DB3D9).copy(alpha = .35f * alpha), Offset(x + g.cardW * .08f, y + g.cardH * (.2f + k * .26f)), Offset(x + g.cardW * .92f, y + g.cardH * (.2f + k * .26f)), g.cardH * .016f)
        }
        drawRoundRect(Color.White.copy(alpha = (if (picked) .10f else .55f) * alpha), Offset(x + 1f, y + 1f), Size(g.cardW - 2f, g.cardH - 2f), r, style = Stroke(g.cardH * .02f))
        ink.fit(this, word.replaceFirstChar { it.uppercaseChar() }, c + Offset(0f, g.cardH * .05f), g.cardW * .9f, g.cardH * .62f, g.cardH * .27f, if (picked) Color(0xFFFFF4DC) else Color(0xFF3A2A44), alpha, FontWeight.ExtraBold)
        if (marked) drawLinksStar(Offset(x + g.cardW * .88f, y + g.cardH * .14f), g.cardH * .11f, alpha)
    }
}

private fun DrawScope.drawLinksStar(c: Offset, r: Float, alpha: Float) {
    val p = Path(); for (k in 0 until 10) { val a = -PI / 2 + k * PI / 5; val rr = if (k % 2 == 0) r else r * .45f; val pt = Offset(c.x + (kotlin.math.cos(a) * rr).toFloat(), c.y + (sin(a) * rr).toFloat()); if (k == 0) p.moveTo(pt.x, pt.y) else p.lineTo(pt.x, pt.y) }; p.close()
    drawPath(p, Color(0xFFF2B21F), alpha = alpha); drawPath(p, Color(0xFF9A6A10), alpha = alpha * .6f, style = Stroke(r * .14f))
}

/** A found group: a ribbon across the row with its name and its four words. [k] grows it in with a glow. */
private fun DrawScope.drawLinksRibbon(ink: LinksInk, g: LinksGeometry, row: Int, name: String, words: List<String>, colour: Color, k: Float) {
    val y = g.top + row * (g.cardH + g.gap); val c = Offset(g.left + g.gridW / 2, y + g.cardH / 2); val r = CornerRadius(g.cardH * .16f)
    if (k < 1f) drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(colour.copy(alpha = .55f * (1f - k)), Color.Transparent), c, g.gridW * .7f), Offset(g.left - g.gap * 2, y - g.gap * 2), Size(g.gridW + g.gap * 4, g.cardH + g.gap * 4), r)
    val s = .9f + .1f * k
    scale(s, s, c) {
        drawRoundRect(Color.Black.copy(alpha = .18f * k), Offset(g.left, y + g.cardH * .06f), Size(g.gridW, g.cardH), r)
        drawRoundRect(Brush.verticalGradient(listOf(lerp(colour, Color.White, .25f), colour), y, y + g.cardH), Offset(g.left, y), Size(g.gridW, g.cardH), r, alpha = k)
        // Little notches at the ends, like a ribbon.
        for (side in listOf(g.left, g.left + g.gridW)) drawCircle(Color.Black.copy(alpha = .10f * k), g.cardH * .09f, Offset(side + (if (side == g.left) 1 else -1) * g.cardH * .2f, c.y))
        val title = name.trimEnd(':').replaceFirstChar { it.uppercase() }
        ink.fit(this, title, c - Offset(0f, g.cardH * .17f), g.gridW * .86f, g.cardH * .40f, g.cardH * .27f, Color(0xFF2D1F33), k, FontWeight.Black)
        ink.fit(this, words.joinToString(",  ") { it.uppercase() }, c + Offset(0f, g.cardH * .21f), g.gridW * .9f, g.cardH * .32f, g.cardH * .19f, Color(0xFF2D1F33).copy(alpha = .82f), k, FontWeight.Bold)
    }
}

/** Four red pins: one goes for each wrong four. */
private fun DrawScope.drawLinksPins(g: LinksGeometry, mistakes: Int, falling: Int, fall: Float) {
    val r = g.cardH * .13f; val step = r * 3.2f; val cx = g.left + g.gridW / 2
    for (k in 0 until WordLinks.MISTAKES) {
        val c = Offset(cx + (k - 1.5f) * step, g.pinY); val gone = k < mistakes
        drawCircle(Color.Black.copy(alpha = .20f), r * .9f, c + Offset(r * .25f, r * .35f))
        if (gone && !(k == falling && fall < 1f)) { drawCircle(Color(0xFF5E3A1E).copy(alpha = .45f), r * .22f, c); continue }
        val drop = if (gone) fall else 0f
        translate(r * 1.2f * drop, r * 4f * drop * drop) { rotate(drop * 90f, c) {
            drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFF8A7A), Color(0xFFD23C3C), Color(0xFF8E1F28)), c - Offset(r * .35f, r * .35f), r * 1.4f), r, c, alpha = 1f - drop * .8f)
            drawCircle(Color.White.copy(alpha = .55f * (1f - drop)), r * .28f, c - Offset(r * .35f, r * .38f))
        } }
    }
}

// ==================== TEXT ====================

/** Writes words that shrink to fit a box, and splits two-word names over two lines when that reads better. */
private class LinksInk(private val m: TextMeasurer) {
    private val kept = HashMap<Triple<String, Int, Int>, TextLayoutResult>()
    private fun lay(text: String, px: Float, weight: FontWeight, density: Float, scale: Float) = kept.getOrPut(Triple(text, (px * 4).toInt(), weight.weight)) { m.measure(text, TextStyle(fontSize = (px / density / scale).sp, fontWeight = weight, lineHeight = (px * 1.05f / density / scale).sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center), softWrap = false) }
    fun fit(d: DrawScope, text: String, at: Offset, w: Float, h: Float, most: Float, colour: Color, alpha: Float, weight: FontWeight = FontWeight.Black) = with(d) {
        if (alpha <= .01f) return
        var px = most; var t = text
        var l = lay(t, px, weight, density, fontScale)
        if (l.size.width > w && ' ' in text) { val mid = text.length / 2; val cut = text.indices.filter { text[it] == ' ' }.minByOrNull { kotlin.math.abs(it - mid) }!!; val two = text.substring(0, cut) + "\n" + text.substring(cut + 1); val l2 = lay(two, px, weight, density, fontScale); if (l2.size.height <= h) { t = two; l = l2 } }
        while ((l.size.width > w || l.size.height > h) && px > most * .45f) { px *= .92f; l = lay(t, px, weight, density, fontScale) }
        drawText(l, colour, at - Offset(l.size.width / 2f, l.size.height / 2f), alpha)
    }
}

@Composable
private fun rememberLinksInk(): LinksInk { val m = rememberTextMeasurer(64); return remember(m) { LinksInk(m) } }

// ==================== COVER AND GUIDE ====================

private val LinksSample = listOf("pine", "rose", "cactus", "daisy", "tulip", "compass", "lily", "hedgehog", "oak", "fir", "elm", "ash", "bee", "sea", "tea", "why")

/** A small board in [w] by its own ratio, at [at]. [ribbons] rows are found. [pick] marks cards picked. */
private fun DrawScope.linksMini(ink: LinksInk, w: Float, at: Offset, ribbons: Int, pick: Set<String> = emptySet(), cards: List<String> = LinksSample, groups: List<Pair<String, List<String>>> = LinksGuideGroups, mistakes: Int = 0, ribbonK: Float = 1f) {
    val h = w / LINKS_RATIO
    translate(at.x, at.y) {
        val g = linksGeometry(Size(w, h)); drawLinksCork(g, Size(w, h))
        for (r in 0 until ribbons) drawLinksRibbon(ink, g, r, groups[r].first, groups[r].second, LinksRibbons[r], if (r == ribbons - 1) ribbonK else 1f)
        val rest = cards.filter { c -> groups.take(ribbons).none { c in it.second } }
        for ((i, wd) in rest.withIndex()) drawLinksCard(ink, g, Offset((i % 4).toFloat(), (ribbons + i / 4).toFloat()), wd, wd in pick, false, 1f, 0f, 0f)
        drawLinksPins(g, mistakes, -1, 1f)
    }
}
private val LinksGuideGroups = listOf("Things with needles" to listOf("pine", "cactus", "hedgehog", "compass"), "Flowers" to listOf("rose", "daisy", "tulip", "lily"), "Trees" to listOf("oak", "fir", "elm", "ash"), "Sounds like letters" to listOf("bee", "sea", "tea", "why"))

internal val WordLinksCover: DrawScope.(TextMeasurer) -> Unit = { m ->
    val ink = LinksInk(m); val w = minOf(size.width * .86f, size.height * .90f * LINKS_RATIO)
    linksMini(ink, w, Offset((size.width - w) / 2, (size.height - w / LINKS_RATIO) / 2), 1, setOf("rose", "daisy"))
}

internal val WordLinksGuide = listOf(
    GuidePage("Find four that belong", "Sixteen words hide four groups. Tap four words that share something, then press Check.", 4.8f) { t, m ->
        val ink = LinksInk(m); val w = minOf(size.width * .9f, size.height * .84f * LINKS_RATIO); val at = Offset((size.width - w) / 2, size.height * .03f)
        val order = listOf("pine", "cactus", "hedgehog", "compass"); val n = ((t - .4f) / .55f).toInt().coerceIn(0, 4)
        linksMini(ink, w, at, 0, order.take(n).toSet())
        val g = linksGeometry(Size(w, w / LINKS_RATIO)); val target = order.getOrNull(n.coerceAtMost(3)) ?: "compass"; val i = LinksSample.indexOf(target)
        val tip = at + Offset(g.left + (i % 4 + .6f) * (g.cardW + g.gap), g.top + (i / 4 + .7f) * (g.cardH + g.gap))
        drawFinger(tip, size.width * .11f, smooth(t, .1f, .4f) * (1f - smooth(t, 3.0f, 3.4f)), ((t - .4f) % .55f) < .14f && t < 2.6f)
    },
    GuidePage("Groups glow and stack", "A right four flies up and becomes a coloured ribbon with its name. Keep going until all four are found.", 4.2f) { t, m ->
        val ink = LinksInk(m); val w = minOf(size.width * .9f, size.height * .84f * LINKS_RATIO); val at = Offset((size.width - w) / 2, size.height * .03f)
        val k = smooth(t, .8f, 1.5f); val k2 = smooth(t, 2.2f, 2.9f)
        if (k2 > 0f) linksMini(ink, w, at, 2, ribbonK = k2) else if (k > 0f) linksMini(ink, w, at, 1, ribbonK = k) else linksMini(ink, w, at, 0, setOf("pine", "cactus", "hedgehog", "compass"))
    },
    GuidePage("Four chances", "Each wrong four takes a pin. Three right and one wrong shows One away. Lose all four pins and the round ends.", 4.4f) { t, m ->
        val ink = LinksInk(m); val w = minOf(size.width * .9f, size.height * .84f * LINKS_RATIO); val at = Offset((size.width - w) / 2, size.height * .03f)
        val lost = when { t < 1.2f -> 0; t < 2.4f -> 1; else -> 2 }
        linksMini(ink, w, at, 1, if (t < 1.2f) setOf("oak", "fir", "elm", "bee") else emptySet(), mistakes = lost)
        if (t in 1.2f..2.6f) { val c = Offset(size.width / 2, at.y + w / LINKS_RATIO * .55f); val a = smooth(t, 1.2f, 1.4f) * (1f - smooth(t, 2.3f, 2.6f)); drawRoundRect(Look.Ink, c - Offset(size.width * .2f, size.height * .05f), Size(size.width * .4f, size.height * .1f), CornerRadius(size.height * .03f), alpha = a); ink.fit(this, "One away!", c, size.width * .36f, size.height * .08f, size.height * .055f, Look.Cream, a) }
    },
    GuidePage("Help when stuck", "Hint names a group and marks a word from it. Shuffle mixes the cards. Play today's board or keep going in Endless.", 3.8f) { t, m ->
        val ink = LinksInk(m); val w = minOf(size.width * .9f, size.height * .84f * LINKS_RATIO); val at = Offset((size.width - w) / 2, size.height * .03f)
        val h = w / LINKS_RATIO
        translate(at.x, at.y) {
            val g = linksGeometry(Size(w, h)); drawLinksCork(g, Size(w, h))
            for ((i, wd) in LinksSample.withIndex()) drawLinksCard(ink, g, Offset((i % 4).toFloat(), (i / 4).toFloat()), wd, false, wd == "bee" && t > .8f, 1f, if (wd == "bee") sin((t * 3f).coerceAtMost(PI.toFloat())) * g.cardH * .1f else 0f, 0f)
            drawLinksPins(g, 0, -1, 1f)
        }
        val c = Offset(size.width * .88f, size.height * .80f); val r = size.height * .07f; val a = .5f + .5f * kotlin.math.abs(sin(t * 2.8f))
        drawCircle(Look.Cream, r, c); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFE08A).copy(alpha = a * .8f), Color.Transparent), c, r * 2f), r * 2f, c)
        drawCircle(Color(0xFFF2A41F), r * .42f, c - Offset(0f, r * .14f)); drawRoundRect(Color(0xFFB87A1C), c + Offset(-r * .20f, r * .28f), Size(r * .40f, r * .26f), CornerRadius(r * .08f))
    }
)
