package com.topgames.ui.games

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.FlagAtlas
import com.topgames.core.games.FlagAtlasFlag
import com.topgames.core.games.FlagAtlasState
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// Flag Atlas: a flag waves on a pole over an old sea chart. Name it from four, find it among four flags, or type its name.
// Every flag named right lights its country on the atlas map, kept between visits.

/** One colour for each continent, used on the map and the round's ribbon. */
private val FlagAtlasLands6 = listOf(Color(0xFF4F7BE0), Color(0xFFE0604F), Color(0xFFE6A23C), Color(0xFF3FB58A), Color(0xFF9B6BD8), Color(0xFF2FB2C9), Color(0xFFDB5C8E))

/** Flags named right, kept between visits: the map lights them. */
private class FlagAtlasBook(private val store: TopGamesStore, private val slot: String) {
    private val list = ListSerializer(String.serializer())
    var known by mutableStateOf(decodeSavedGame(store.loadGameJson(slot), list)?.toSet() ?: emptySet()); private set
    fun learn(session: Long, name: String) { if (name in known) return; known = known + name; store.saveGameJson(slot, session, GameSaveJson.encodeToString(list, known.sorted())) }
}

/** The sea chart behind everything: deep water, faint land, a compass rose and old grid lines. */
private fun DrawScope.drawFlagAtlasSea(t: Float) {
    val dark = Look.dark
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF14233F), Color(0xFF0B1528)) else listOf(Color(0xFF9CCBE6), Color(0xFF5E9FC9))))
    val r = Rect(Offset(-size.width * .1f, size.height * .06f), Size(size.width * 1.2f, size.width * 1.2f * .42f).let { if (it.height < size.height * .5f) Size(size.height * .5f / .42f, size.height * .5f) else it })
    drawFlagAtlasWorld(r, (if (dark) Color(0xFF2E4A6B) else Color(0xFFBFD9C2)).copy(alpha = .55f), (if (dark) Color(0xFF41658C) else Color(0xFF8FB89A)).copy(alpha = .6f), Color.White.copy(alpha = if (dark) .05f else .12f))
    // A compass rose in the lower corner, turning very slowly.
    val c = Offset(size.width * .86f, size.height * .9f); val s = min(size.width, size.height) * .11f; val ink = Color.White.copy(alpha = if (dark) .12f else .28f)
    drawCircle(ink, s, c, style = Stroke(s * .04f)); drawCircle(ink, s * .78f, c, style = Stroke(s * .02f))
    for (i in 0 until 8) { val g = i * PI.toFloat() / 4 + t * .02f; val len = if (i % 2 == 0) s * 1.05f else s * .6f; val w = s * .12f
        val tip = c + Offset(kotlin.math.cos(g) * len, kotlin.math.sin(g) * len); val l = c + Offset(kotlin.math.cos(g + 1.57f) * w, kotlin.math.sin(g + 1.57f) * w); val rr = c - Offset(kotlin.math.cos(g + 1.57f) * w, kotlin.math.sin(g + 1.57f) * w)
        drawPath(Path().apply { moveTo(l.x, l.y); lineTo(tip.x, tip.y); lineTo(rr.x, rr.y); close() }, ink) }
    // Light glinting on the water.
    drawBrainMotes(t, 11, 18, Color.White.copy(alpha = if (dark) .18f else .35f), min(size.width, size.height) * .006f, .2f)
}

/** A flag on its pole, waving, sized to fit [box]. */
private fun DrawScope.drawFlagAtlasOnPole(f: FlagAtlasFlag, box: Rect, t: Float, rise: Float = 1f) {
    val poleW0 = min(box.height * .045f, box.width * .03f)
    val maxH = box.height * .74f; val maxW = box.width - poleW0 * 3
    val h = min(maxH, maxW / f.aspect); val w = h * f.aspect; val poleW = min(poleW0, h * .09f)
    // The pole is a little taller than the flag, and the two sit in the middle of the space.
    val poleH = min(box.height * .96f, h * 1.7f); val gTop = box.top + (box.height - poleH) / 2
    val left = box.center.x - w / 2 + poleW; val top = gTop + poleW * 1.4f + (1f - rise) * h * .5f
    val px = left - poleW * .9f
    drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF7A5230), Color(0xFFC89A63), Color(0xFF6B4527)), px - poleW / 2, px + poleW / 2), Offset(px - poleW / 2, gTop), Size(poleW, poleH), CornerRadius(poleW / 2))
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFF1B8), Color(0xFFD9A93F), Color(0xFF8A6420)), Offset(px - poleW * .3f, gTop - poleW * .2f), poleW * 1.2f), poleW * .85f, Offset(px, gTop))
    drawFlagAtlasCloth(f, Rect(Offset(left, top), Size(w, h)), t)
    // Two small rings that hold the flag to the pole.
    for (k in listOf(.15f, .85f)) drawRoundRect(Color(0xFFE7E1D6), Offset(px - poleW * .7f, top + h * k - poleW * .2f), Size(poleW * 1.4f, poleW * .4f), CornerRadius(poleW * .2f))
}

@Composable
internal fun FlagAtlasGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { FlagAtlasBoard(game, state, store, endless) }
}

@Composable
private fun FlagAtlasBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val book = remember(session) { FlagAtlasBook(store, "${game.id}__known") }
    val saved = rememberSavedGame<FlagAtlasState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level && !FlagAtlas.finished(it)) }
    var now by remember(session) { mutableStateOf(saved ?: FlagAtlas.new(level, endless, Random.nextInt(1, 1_000_000), book.known)) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val clock = rememberBrainClock(); val sparks = remember(session) { Sparks() }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var atlas by remember(session) { mutableStateOf(false) }
    var shake by remember(session) { mutableIntStateOf(0) }; var boxSize by remember { mutableStateOf(Size(1f, 1f)) }
    var shownAt by remember(session) { mutableStateOf(0f) }
    LaunchedEffect(now.at) { shownAt = clock.value; store.playClip("flag_flap.wav", Random.nextInt(-2, 3), .5f) }
    fun shout(s: String) { scope.launch { cheer = s; delay(1200); if (cheer == s) cheer = null } }

    fun after(old: FlagAtlasState, n: FlagAtlasState) {
        now = n
        if (!n.answered || old.answered) return
        if (n.wasRight) {
            book.learn(session, n.flag.name); store.playClip("flag_right.wav", (n.streak - 1).coerceIn(0, 7), .7f)
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            sparks.burst(Offset(boxSize.width / 2, boxSize.height * .3f), FlagAtlasLands6[n.flag.continent], boxSize.width / 14f, 10, .9f)
            if (n.streak >= 3 && n.streak % 3 == 0) shout("${n.streak} in a row!")
            if (endless) store.updateVaultBestScore(game, n.right)
        } else { store.playClip("flag_wrong.wav", 0, .6f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shake++ }
        if (FlagAtlas.finished(n)) {
            finished = true
            scope.launch {
                delay(1700)
                if (FlagAtlas.passed(n)) { store.playClip("flag_round.wav", 0, .7f); delay(500); store.recordVaultWin(game, FlagAtlas.score(n), if (n.right == n.qs.size) "Every flag right!" else "${FlagAtlas.placeName(level)} learned!", FlagAtlas.stars(n)) }
                else { delay(300); store.recordVaultLoss(game, "${n.right} of ${n.qs.size} flags", "Six right moves you on. The next round brings the flags you missed first.") }
            }
        } else if (n.wasRight) scope.launch { val at = n.at; delay(1150); if (now.at == at && now.answered) now = FlagAtlas.next(now, book.known) }
    }
    fun next() { if (now.answered && !FlagAtlas.finished(now)) { now = FlagAtlas.next(now, book.known); store.playTap() } }
    fun hint() { val n = FlagAtlas.hint(now); if (n != now) { store.playClip("riddle_hint.wav", 0, .5f); after(now, n) } }
    fun key(c: Char) { if (!now.answered && now.mode == 2) { store.playClip("flag_key.wav", Random.nextInt(-1, 2), .45f); after(now, FlagAtlas.type(now, c)) } }

    val place = if (endless) "World tour" else "Level $level  ·  ${FlagAtlas.placeName(level)}"
    val value = if (endless) "${now.right} right  ·  streak ${now.streak}" else "Flag ${now.at + 1} of ${now.qs.size}"
    BoxWithConstraints(Modifier.fillMaxSize().flagAtlasKeys(::key, { now = FlagAtlas.back(now) }, ::next)) {
        // Short phones get a squarer board so the answers stay wide enough for long names.
        val tallRatio = when { maxHeight < 660.dp -> .86f; maxHeight < 780.dp -> .74f; else -> .64f }
        GameTable(
            ratio = { wide -> if (wide) 1.45f else tallRatio },
            top = { m, _ -> GoalCard(m, place, value, if (endless) null else (now.at + if (now.answered) 1 else 0) / now.qs.size.toFloat(), "${now.right}", "right") },
            tools = { m, wide ->
                ToolGrid(m, wide,
                    { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", ready = !now.answered && !finished && (now.mode == 2 || now.removed.isEmpty())) { hint() } },
                    { ToolTile(it, Icons.Rounded.Public, "Atlas") { store.playClip("flag_map.wav", 0, .5f); atlas = true } },
                    { if (now.mode == 2) ToolTile(it, Icons.Rounded.Visibility, "Show", ready = !now.answered && !finished) { after(now, FlagAtlas.reveal(now)) } else ToolTile(it, Icons.Rounded.Public, "${book.known.size} known", ready = false) {} },
                    { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) })
            }
        ) { wide ->
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(26.dp)).onSizeChanged { boxSize = Size(it.width.toFloat(), it.height.toFloat()) }) {
                Canvas(Modifier.fillMaxSize()) { drawFlagAtlasSea(clock.value) }
                FlagAtlasQuestion(Modifier.fillMaxSize().padding(14.dp), now, wide, clock, shownAt, shake, ::after, ::next)
                SparkLayer(sparks, Modifier.fillMaxSize())
                Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
                if (!finished) Calm3Banner(if (endless) "tour" else level, place,
                    if (endless) "Flags from every continent, one after another. How long can your streak last?" else when (FlagAtlas.lap(level)) {
                        0 -> "Name each flag of ${FlagAtlas.placeName(level).lowercase().replaceFirstChar { it.uppercase() }}. Six right out of ten moves you on."
                        1 -> "Now some ask the other way: find the flag for the country named."
                        else -> "All kinds now, and some names to type. Six right out of ten moves you on."
                    }, Icons.Rounded.Public, below = true)
            }
        }
        if (atlas) FlagAtlasMap(book.known, clock) { atlas = false }
    }
}

/** Keys on a computer: letters type a name, backspace takes one back, enter goes on. */
private fun Modifier.flagAtlasKeys(onChar: (Char) -> Unit, onBack: () -> Unit, onNext: () -> Unit): Modifier = arcadeKeys { key, down ->
    if (!down) return@arcadeKeys false
    val letters = listOf(Key.A, Key.B, Key.C, Key.D, Key.E, Key.F, Key.G, Key.H, Key.I, Key.J, Key.K, Key.L, Key.M, Key.N, Key.O, Key.P, Key.Q, Key.R, Key.S, Key.T, Key.U, Key.V, Key.W, Key.X, Key.Y, Key.Z)
    val i = letters.indexOf(key)
    when { i >= 0 -> { onChar('A' + i); true }; key == Key.Backspace -> { onBack(); true }; key == Key.Enter || key == Key.Spacebar -> { onNext(); true }; else -> false }
}

@Composable
private fun FlagAtlasQuestion(modifier: Modifier, s: FlagAtlasState, wide: Boolean, clock: State<Float>, shownAt: Float, shake: Int, onAnswer: (FlagAtlasState, FlagAtlasState) -> Unit, onNext: () -> Unit) {
    val f = s.flag; val prompt = when (s.mode) { 0 -> "Which country flies this flag?"; 1 -> "Which is the flag of"; else -> "Type the name of this country" }
    val flagArt: @Composable (Modifier) -> Unit = { m ->
        Canvas(m.semantics { contentDescription = if (s.answered) "The flag of ${f.name}" else "A flag to name" }) {
            val k = ((clock.value - shownAt) / .45f).coerceIn(0f, 1f); val e = 1f - (1f - k) * (1f - k) * (1f - k)
            drawFlagAtlasOnPole(f, Rect(Offset.Zero, size), clock.value, e)
        }
    }
    val answers: @Composable (Modifier) -> Unit = { m ->
        Column(m, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (s.mode == 2) FlagAtlasTyping(Modifier.fillMaxWidth().weight(1f), s, shake) { c -> onAnswer(s, if (c == '<') FlagAtlas.back(s) else FlagAtlas.type(s, c)) }
            else if (s.mode == 1) FlagAtlasFlagChoices(Modifier.fillMaxWidth().weight(1f), s, clock, shake) { onAnswer(s, FlagAtlas.pick(s, it)) }
            else FlagAtlasNameChoices(Modifier.fillMaxWidth().weight(1f), s, shake) { onAnswer(s, FlagAtlas.pick(s, it)) }
            FlagAtlasVerdict(Modifier.fillMaxWidth().height(54.dp), s, onNext)
        }
    }
    val head: @Composable (Modifier) -> Unit = { m ->
        Column(m, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            ReadableText(prompt, fontSize = 17.sp, lineHeight = 20.sp, textAlign = TextAlign.Center, maxLines = 2)
            if (s.mode == 1) ReadableText(f.name, fontSize = 30.sp, lineHeight = 34.sp, textAlign = TextAlign.Center, maxLines = 2)
        }
    }
    if (wide) Row(modifier, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight()) { head(Modifier.fillMaxWidth().padding(top = 4.dp)); if (s.mode != 1) flagArt(Modifier.fillMaxWidth().weight(1f)) else Spacer(Modifier.weight(1f)) }
        answers(Modifier.weight(1.1f).fillMaxHeight())
    } else Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        head(Modifier.fillMaxWidth().padding(top = 4.dp))
        if (s.mode != 1) flagArt(Modifier.fillMaxWidth().weight(if (s.mode == 2) .8f else 1f))
        answers(Modifier.fillMaxWidth().weight(if (s.mode == 1) 2.2f else if (s.mode == 2) 1.5f else 1f))
    }
}

private val FlagAtlasTags = listOf("A", "B", "C", "D")

@Composable
private fun FlagAtlasNameChoices(modifier: Modifier, s: FlagAtlasState, shake: Int, onPick: (Int) -> Unit) {
    val look = BrainAnswerLook(Look.Cream, Look.Ink, Look.Plum)
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
    // One answer per line in a narrow column with room to spare (long names never wrap); two by two otherwise.
    val fullW = maxWidth; val cols = if (fullW < 300.dp && maxHeight >= 40.dp * 4 + 24.dp) 1 else 2; val rows = 4 / cols
    val rowH = minOf(if (cols == 2) 66.dp else 54.dp, (maxHeight - 8.dp * (rows - 1)) / rows).coerceAtLeast(40.dp)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (row in 0 until rows) Row(Modifier.width(fullW).height(rowH), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (col in 0 until cols) {
                val i = row * cols + col; val q = s.options[s.at].getOrNull(i) ?: continue
                val mark = when { !s.answered -> BrainAnswerMark.None; q == s.qs[s.at] -> BrainAnswerMark.Right; i == s.picked -> BrainAnswerMark.Wrong; else -> BrainAnswerMark.None }
                BrainAnswer(Modifier.weight(1f).fillMaxHeight(), FlagAtlas.Flags[q].name, FlagAtlasTags[i], look, mark, i in s.removed || (s.answered && mark == BrainAnswerMark.None), if (i == s.picked) shake else 0, rowH, 16) { if (!s.answered && i !in s.removed) onPick(i) }
            }
        }
    }
    }
}

@Composable
private fun FlagAtlasFlagChoices(modifier: Modifier, s: FlagAtlasState, clock: State<Float>, shake: Int, onPick: (Int) -> Unit) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
    // Tiles keep a flag's shape instead of stretching to fill a tall screen.
    val fullW = maxWidth; val tileW = (fullW - 10.dp) / 2; val tileH = minOf((maxHeight - 10.dp) / 2, tileW / 1.22f)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (row in 0..1) Row(Modifier.width(fullW).height(tileH), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (col in 0..1) {
                val i = row * 2 + col; val q = s.options[s.at].getOrNull(i) ?: continue; val f = FlagAtlas.Flags[q]
                val right = s.answered && q == s.qs[s.at]; val wrong = s.answered && i == s.picked && !right; val gone = i in s.removed || (s.answered && !right && !wrong)
                val fade by animateFloatAsState(if (gone) .3f else 1f, tween(250)); val pop by animateFloatAsState(if (right) 1.06f else 1f, spring(.45f, 420f))
                val touch = remember { MutableInteractionSource() }
                Box(Modifier.weight(1f).fillMaxHeight().graphicsLayer { alpha = fade; scaleX = pop; scaleY = pop}
                    .clip(RoundedCornerShape(18.dp)).background(Look.Cream.copy(alpha = .92f)).clickable(touch, null) { if (!s.answered && !gone) onPick(i) }
                    .semantics { contentDescription = "Flag ${FlagAtlasTags[i]}" + if (s.answered) ", ${f.name}" else "" }) {
                    Canvas(Modifier.fillMaxSize().padding(10.dp)) {
                        val h = min(size.height * .86f, size.width / f.aspect); val w = h * f.aspect
                        drawFlagAtlasCloth(f, Rect(Offset((size.width - w) / 2, (size.height - h) / 2), Size(w, h)), clock.value + i * .7f, .45f)
                        if (right) drawFlagAtlasBadge(Offset(size.width - 4.dp.toPx(), 4.dp.toPx()), true)
                        if (wrong) drawFlagAtlasBadge(Offset(size.width - 4.dp.toPx(), 4.dp.toPx()), false)
                    }
                    Text(FlagAtlasTags[i], Modifier.align(Alignment.TopStart).padding(6.dp).size(24.dp).clip(CircleShape).background(Look.Plum).wrapContentSize(), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black)
                    if (s.answered && (right || wrong)) Text(f.name, Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).clip(RoundedCornerShape(8.dp)).background(if (right) Color(0xFF2F9E67) else Color(0xFFC94C4C)).padding(horizontal = 8.dp, vertical = 2.dp), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
    }
}

private fun DrawScope.drawFlagAtlasBadge(topRight: Offset, right: Boolean) {
    val r = 13.dp.toPx(); val c = topRight + Offset(-r, r)
    drawCircle(Color.Black.copy(alpha = .2f), r, c + Offset(0f, 2.dp.toPx())); drawCircle(if (right) Color(0xFF2F9E67) else Color(0xFFC94C4C), r, c); drawCircle(Color.White, r, c, style = Stroke(2.dp.toPx()))
    if (right) drawBrainTick(c, r * .5f, Color.White) else drawBrainCross(c, r * .38f, Color.White)
}

/** The name in gaps, a gap for each letter, and a keyboard. Letters given by Hint are honey coloured and stay. */
@Composable
private fun FlagAtlasTyping(modifier: Modifier, s: FlagAtlasState, shake: Int, onKey: (Char) -> Unit) {
    val want = s.flag.letters; val words = want.split(' ')
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        // The gaps, word by word, wrapping onto a second line when long.
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val total = want.count { it != ' ' } + words.size - 1
            val cell = (maxWidth / (total.coerceAtLeast(8) + 1)).coerceAtMost(34.dp)
            var k = 0
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                for ((wi, w) in words.withIndex()) {
                    if (wi > 0) Spacer(Modifier.width(cell * .6f))
                    for (ch in w) {
                        val idx = k++; val typed = s.typed.getOrNull(idx); val given = idx < s.given
                        val show = typed ?: if (s.answered) ch else null
                        val bad = s.answered && !s.wasRight
                        Box(Modifier.padding(horizontal = 1.5.dp).size(cell - 3.dp, cell * 1.2f).clip(RoundedCornerShape(7.dp))
                            .background(when { given -> Look.Honey; bad && typed == null -> Color(0xFFE9D7D7); s.answered && s.wasRight -> Color(0xFF3BB273); else -> Look.Cream }), contentAlignment = Alignment.Center) {
                            if (show != null) Text("$show", color = if (s.answered && s.wasRight) Color.White else if (bad && typed != ch) Color(0xFFB23A3A) else Look.Ink, fontSize = (cell.value * .55f).sp, fontWeight = FontWeight.Black)
                            else Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).size(cell * .5f, 2.dp).background(Look.InkSoft.copy(alpha = .5f)))
                        }
                    }
                }
            }
        }
        val rows = listOf("QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM<")
        Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically)) {
            for (r in rows) Row(Modifier.fillMaxWidth().weight(1f, false).heightIn(min = 40.dp, max = 52.dp), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
                for (c in r) {
                    val touch = remember { MutableInteractionSource() }
                    Surface(onClick = { onKey(c) }, interactionSource = touch, enabled = !s.answered, modifier = Modifier.weight(if (c == '<') 1.6f else 1f).fillMaxHeight().pressSink(touch).semantics { contentDescription = if (c == '<') "Take back a letter" else "Letter $c" },
                        shape = RoundedCornerShape(9.dp), color = if (c == '<') Look.CreamDeep else Look.Cream, contentColor = Look.Ink, shadowElevation = 2.dp) {
                        Box(contentAlignment = Alignment.Center) { if (c == '<') Icon(Icons.AutoMirrored.Rounded.Backspace, null, Modifier.size(20.dp)) else Text("$c", fontSize = 17.sp, fontWeight = FontWeight.Black) }
                    }
                }
            }
        }
    }
}

/** Under the answers: what the flag was, and Next after a miss. */
@Composable
private fun FlagAtlasVerdict(modifier: Modifier, s: FlagAtlasState, onNext: () -> Unit) {
    val k by animateFloatAsState(if (s.answered) 1f else 0f, spring(.7f, 400f))
    Box(modifier.graphicsLayer { alpha = k; translationY = (1f - k) * 20.dp.toPx() }) {
        if (k > .01f) Surface(Modifier.fillMaxSize(), shape = RoundedCornerShape(18.dp), color = if (s.wasRight) Color(0xFF2F9E67) else Look.Cream, contentColor = if (s.wasRight) Color.White else Look.Ink, shadowElevation = 6.dp) {
            Row(Modifier.padding(start = 14.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (s.wasRight) "Right! ${s.flag.name}, ${FlagAtlas.Continents[s.flag.continent]}" else "It was ${s.flag.name}, ${FlagAtlas.Continents[s.flag.continent]}",
                    Modifier.weight(1f), fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                if (!s.wasRight && !FlagAtlas.finished(s)) LookButton("Next", Modifier.width(96.dp), height = 44.dp, onClick = onNext)
            }
        }
    }
}

/** The atlas: the world map with every flag you have named lit in its continent's colour. Tap a light to see its flag. */
@Composable
private fun FlagAtlasMap(known: Set<String>, clock: State<Float>, onClose: () -> Unit) {
    var chosen by remember { mutableStateOf<Int?>(null) }
    Box(Modifier.fillMaxSize().background(Color(0xFF140A1E).copy(alpha = .6f)).pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }, contentAlignment = Alignment.Center) {
        Surface(Modifier.safeDrawingPadding().padding(14.dp).widthIn(max = 760.dp).fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 12.dp, border = BorderStroke(1.dp, Look.Edge)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Your atlas", fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.Black)
                        Text("${known.size} of ${FlagAtlas.Flags.size} flags named. Each one lights its country.", color = Look.InkSoft, fontSize = 14.sp, lineHeight = 18.sp)
                    }
                    Surface(onClick = onClose, modifier = Modifier.size(44.dp).semantics { contentDescription = "Close the atlas" }, shape = CircleShape, color = Look.CreamDeep) { Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Close, null, Modifier.size(22.dp), tint = Look.Accent) } }
                }
                Box(Modifier.fillMaxWidth().aspectRatio(2.2f).clip(RoundedCornerShape(18.dp))) {
                    Canvas(Modifier.fillMaxSize().pointerInput(known) {
                        detectFlagAtlasTap { p ->
                            val r = Rect(Offset.Zero, Size(size.width.toFloat(), size.height.toFloat()))
                            chosen = FlagAtlas.Flags.indices.minByOrNull { (flagAtlasOnMap(r, FlagAtlas.Flags[it].lat, FlagAtlas.Flags[it].lon) - p).getDistance() }
                                ?.takeIf { (flagAtlasOnMap(r, FlagAtlas.Flags[it].lat, FlagAtlas.Flags[it].lon) - p).getDistance() < size.width * .05f }
                        }
                    }) {
                        drawRect(Brush.verticalGradient(listOf(Color(0xFF7DB8DA), Color(0xFF4C8DBA))))
                        val r = Rect(Offset.Zero, size); drawFlagAtlasWorld(r, Color(0xFFE9DFC4), Color(0xFFB9A57A), Color.White.copy(alpha = .15f))
                        val t = clock.value
                        for ((i, f) in FlagAtlas.Flags.withIndex()) {
                            val p = flagAtlasOnMap(r, f.lat, f.lon); val on = f.name in known; val col = FlagAtlasLands6[f.continent]
                            if (on) { val pulse = .5f + .5f * sin(t * 2.2f + i); drawCircle(col.copy(alpha = .25f + .15f * pulse), size.width * (.012f + .006f * pulse), p); drawCircle(col, size.width * .0075f, p); drawCircle(Color.White, size.width * .0075f, p, style = Stroke(size.width * .0018f)) }
                            else drawCircle(Color(0xFF5A4E3A).copy(alpha = .35f), size.width * .0038f, p)
                            if (i == chosen) drawCircle(Color.White, size.width * .015f, p, style = Stroke(size.width * .003f))
                        }
                    }
                    val c = chosen
                    if (c != null) {
                        val f = FlagAtlas.Flags[c]; val on = f.name in known
                        Surface(Modifier.align(Alignment.BottomStart).padding(10.dp), shape = RoundedCornerShape(14.dp), color = Look.Cream, shadowElevation = 6.dp) {
                            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (on) Canvas(Modifier.size(54.dp, 36.dp)) { val h = min(size.height, size.width / f.aspect); drawFlagAtlasCloth(f, Rect(Offset((size.width - h * f.aspect) / 2, (size.height - h) / 2), Size(h * f.aspect, h)), 0f, 0f) }
                                Text(if (on) f.name else "Not named yet", fontSize = 15.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }
                // A bar for each continent.
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (ci in FlagAtlas.Continents.indices) {
                        val all = FlagAtlas.ofContinent(ci); val got = all.count { FlagAtlas.Flags[it].name in known }
                        Column(Modifier.weight(1f)) {
                            Text(FlagAtlas.Continents[ci].replace("North ", "N. ").replace("South ", "S. "), fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, color = Look.InkSoft)
                            Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Look.CreamDeep)) { Box(Modifier.fillMaxWidth(got / all.size.toFloat().coerceAtLeast(1f)).fillMaxHeight().clip(CircleShape).background(FlagAtlasLands6[ci])) }
                            Text("$got / ${all.size}", fontSize = 12.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
        }
    }
}

private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.detectFlagAtlasTap(on: (Offset) -> Unit) = awaitPointerEventScope {
    while (true) { val e = awaitPointerEvent(); val ch = e.changes.first(); if (ch.pressed && !ch.previousPressed) { on(ch.position); ch.consume() } }
}

// ==================== COVER AND GUIDE ====================

internal val FlagAtlasCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    drawFlagAtlasSea(3f)
    val names = listOf("Japan", "Brazil", "Canada", "Kenya", "Sweden", "India")
    val fl = names.map { n -> FlagAtlas.Flags.first { it.name == n } }
    val w = size.width * .38f
    for ((i, f) in fl.withIndex()) {
        val col = i % 3; val row = i / 3; val h = w * .62f / 1.5f * 1.5f / f.aspect.coerceAtLeast(1f)
        val c = Offset(size.width * (.2f + col * .3f), size.height * (.34f + row * .34f))
        rotate((col - 1) * 6f + row * 3f, c) { drawFlagAtlasCloth(f, Rect(c - Offset(w * .42f, h * .32f), Size(w * .84f, w * .84f / f.aspect)), i * .9f, .8f) }
    }
}

internal val FlagAtlasGuide = arcadeGuide(
    GuidePage("Name the flag", "A flag waves over the sea chart. Tap the country it belongs to. Six right out of ten moves you on.", 3.4f) { t, _ ->
        drawFlagAtlasSea(t)
        val f = FlagAtlas.Flags.first { it.name == "Ghana" }
        drawFlagAtlasOnPole(f, Rect(Offset(size.width * .15f, size.height * .05f), Size(size.width * .7f, size.height * .5f)), t)
        val names = listOf("Ghana", "Mali", "Kenya", "Chad")
        for ((i, n) in names.withIndex()) { val r = Rect(Offset(size.width * (.06f + (i % 2) * .46f), size.height * (.62f + (i / 2) * .17f)), Size(size.width * .42f, size.height * .13f))
            val on = i == 0 && t > 1.6f
            drawRoundRect(if (on) Color(0xFF3BB273) else Look.Cream, r.topLeft, r.size, CornerRadius(r.height * .3f)) }
        if (t > 1f) drawFinger(Offset(size.width * .26f, size.height * .7f), size.width * .12f, 1f, t in 1.4f..1.8f)
    },
    GuidePage("Find the flag", "Later the question turns round: a country is named and you pick its flag from four.", 3.4f) { t, ink ->
        drawFlagAtlasSea(t)
        readableText(ink, "Canada", Offset(size.width / 2, size.height * .12f), size.height * .09f, Color.White)
        val fl = listOf("Peru", "Canada", "Austria", "Japan").map { n -> FlagAtlas.Flags.first { it.name == n } }
        for ((i, f) in fl.withIndex()) { val c = Offset(size.width * (.28f + (i % 2) * .44f), size.height * (.38f + (i / 2) * .34f)); val w = size.width * .31f
            drawFlagAtlasCloth(f, Rect(c - Offset(w / 2, w / f.aspect / 2), Size(w, w / f.aspect)), t + i, .5f) }
        if (t > 1.2f) drawFlagAtlasBadge(Offset(size.width * .86f, size.height * .28f), true)
        drawFinger(Offset(size.width * .72f, size.height * .42f), size.width * .12f, 1f, t in .8f..1.2f)
    },
    GuidePage("Type the name", "Some flags ask you to type the name, a gap for each letter. Stuck? Hint writes in the next letter.", 3.4f) { t, ink ->
        drawFlagAtlasSea(t)
        val f = FlagAtlas.Flags.first { it.name == "Chile" }
        drawFlagAtlasOnPole(f, Rect(Offset(size.width * .2f, size.height * .05f), Size(size.width * .6f, size.height * .45f)), t)
        val word = "CHILE"; val n = (t / 3.4f * 7).toInt().coerceAtMost(5); val cw = size.width * .13f
        for (i in 0 until 5) { val o = Offset(size.width / 2 - cw * 2.5f + i * cw, size.height * .62f); drawRoundRect(if (i < n) Look.Cream else Look.CreamDeep, o, Size(cw * .86f, cw * 1.05f), CornerRadius(cw * .2f))
            if (i < n) readableText(ink, "${word[i]}", o + Offset(cw * .43f, cw * .52f), cw * .5f, Look.Ink, rim = Color.Transparent) }
    },
    GuidePage("Light up the atlas", "Every flag you name lights its country on the atlas. Endless mode mixes the whole world.", 3.4f) { t, _ ->
        drawRect(Brush.verticalGradient(listOf(Color(0xFF7DB8DA), Color(0xFF4C8DBA))))
        val r = Rect(Offset(0f, size.height * .25f), Size(size.width, size.width / 2.2f)); drawFlagAtlasWorld(r, Color(0xFFE9DFC4), Color(0xFFB9A57A), Color.White.copy(alpha = .15f))
        val lit = (t / 3.4f * FlagAtlas.Flags.size).toInt()
        for ((i, f) in FlagAtlas.Flags.withIndex()) { val p = flagAtlasOnMap(r, f.lat, f.lon); if (i < lit) drawCircle(FlagAtlasLands6[f.continent], size.width * .012f, p) else drawCircle(Color(0xFF5A4E3A).copy(alpha = .35f), size.width * .005f, p) }
    }
)
