package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.KiteGuess
import com.topgames.core.games.KiteGuessState
import com.topgames.core.games.Tally
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// Kite Guess: a child on a grassy hill flies a kite. Every letter that is not in the hidden word lets out string and a bow
// flutters off the tail; find the word before the string runs out. The word lies on a paper strip under the picture.

@Composable
internal fun KiteGuessGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) = WordFiles("kite", "dictionary") {
    val mode = boardMode(game.id, state)
    key(mode) { KiteGuessTable(game, state, store, mode) }
}

@Composable
private fun KiteGuessTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val session = state.gameSessionKey; val endless = mode == BoardMode.ENDLESS; val friends = mode == BoardMode.FRIENDS; val slot = mode.slot(game.id)
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<KiteGuessState>(store, slot, session) {
        it.endless == endless && it.friends == friends && (endless || friends || it.level == level) && (it.choosing || (it.word.length in 3..KiteGuess.Longest && it.word.all { c -> c in 'a'..'z' } && it.topic < KiteGuess.topics.size))
    }
    var now by remember(session) { mutableStateOf(saved ?: when { friends -> KiteGuess.choose(0, Tally()); endless -> KiteGuess.endless(0, 0, Random.nextInt(1, Int.MAX_VALUE)); else -> KiteGuess.new(level, Random.nextInt(1, Int.MAX_VALUE)) }) }
    var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, slot, session, inProgress = kept) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    val ink = rememberPuzzleInk(); val measurer = rememberTextMeasurer()
    var boardPx by remember { mutableStateOf(Size(1f, 1f)) }
    var note by remember(session) { mutableStateOf<String?>(null) }; var noteJob by remember(session) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    var finishing by remember(session) { mutableStateOf(false) }; var roundUp by remember(session) { mutableStateOf(false) }
    var cover by remember(session) { mutableStateOf(friends && !KiteGuess.over(now)) }

    val clock = rememberInfiniteTransition().animateFloat(0f, 600f, infiniteRepeatable(tween(600_000, easing = LinearEasing)))
    val rise = remember(session) { Animatable(KiteGuess.misses(now) / now.string.toFloat()) }
    val tug = remember(session) { Animatable(0f) }; val bow = remember(session) { Animatable(1f) }; var bowFrom by remember(session) { mutableStateOf(0) }
    val away = remember(session) { Animatable(if (KiteGuess.lost(now) && now.settled) 1f else 0f) }; val joy = remember(session) { Animatable(if (KiteGuess.won(now) && now.settled) 1f else 0f) }
    val flip = remember(session) { Animatable(1f) }; var flipLetter by remember(session) { mutableStateOf(' ') }
    val deal = remember(session) { Animatable(0f) }; val shake = remember(session) { Animatable(0f) }; val intro = remember(session) { Animatable(0f) }; val spin = remember(session) { Animatable(0f) }

    val misses = KiteGuess.misses(now)
    LaunchedEffect(misses, now.string) { rise.animateTo(misses / now.string.toFloat(), spring(dampingRatio = .55f, stiffness = 90f)) }
    // Each new word: the tiles drop in and one line says what to do.
    LaunchedEffect(now.word, now.choosing, cover) {
        deal.snapTo(0f); deal.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
        if (!cover && !now.choosing && !KiteGuess.over(now)) { intro.snapTo(0f); intro.animateTo(1f, tween(300)); delay(2600); intro.animateTo(0f, tween(500)) }
    }

    fun say(words: String) { note = words; noteJob?.cancel(); noteJob = scope.launch { delay(1800); note = null } }

    fun nextWord(fresh: Boolean) {
        val old = now
        now = if (fresh) KiteGuess.endless(0, 0, Random.nextInt(1, Int.MAX_VALUE)) else KiteGuess.endless(old.solved, old.points, Random.nextInt(1, Int.MAX_VALUE), old.word)
        finishing = false; roundUp = false; cheer = null; flipLetter = ' '
        scope.launch { away.snapTo(0f); joy.snapTo(0f); rise.snapTo(0f) }
        store.playClip("kite_wind.wav", gain = .45f)
    }
    fun nextRound() {
        now = KiteGuess.choose(1 - now.setter, now.tally, -1); finishing = false; roundUp = false; cheer = null; cover = true; flipLetter = ' '
        scope.launch { away.snapTo(0f); joy.snapTo(0f); rise.snapTo(0f) }; store.playTap()
    }

    fun finish() {
        if (finishing || !KiteGuess.over(now)) return
        finishing = true; val won = KiteGuess.won(now)
        // The result is counted before anything moves, so leaving now loses nothing.
        if (!now.settled) now = KiteGuess.settle(now).let { if (endless && won) it.copy(solved = now.solved + 1, points = now.points + KiteGuess.score(now)) else it }
        scope.launch {
            if (won) {
                delay(350); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                launch { joy.snapTo(0f); joy.animateTo(1f, tween(1400, easing = LinearEasing)) }
                val sp = KiteSpace(boardPx); val n = now.word.length
                for (i in 0 until n) sparks.burst(sp.tile(i, n).center, listOf(Color(0xFFFFC94A), Color(0xFF3FAE6A), Color(0xFF3D8BD9), Color(0xFFE8546B))[i % 4], sp.tileSize * .6f, 6, .8f)
                for (k in 0..4) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 12, 16)[k], .6f); delay(105) }
                store.playClip("kite_flutter.wav", gain = .55f)
                cheer = if (friends) "${duel2pName(1 - now.setter)} found it!" else KiteGuess.praise(now)
                if (endless) sparks.say("+${KiteGuess.score(now)}", sp.kiteHome, Color(0xFFFFE07A), true)
                delay(1000)
            } else {
                delay(300); store.playClip("kite_cut.wav", gain = .6f)
                launch { away.snapTo(0f); away.animateTo(1f, tween(2600, easing = FastOutSlowInEasing)) }
                delay(400); store.playClip("kite_wind.wav", gain = .5f); delay(1500)
            }
            when {
                endless && won -> { store.updateVaultBestScore(game, now.points); delay(700); nextWord(false) }
                endless || friends -> { roundUp = true; cheer = null }
                won -> { kept = false; store.recordVaultWin(game, KiteGuess.score(now), KiteGuess.praise(now), KiteGuess.stars(now)) }
                else -> { kept = false; store.recordVaultLoss(game, "The kite flew away", "The word was ${now.word.uppercase()}. A new word is waiting.") }
            }
        }
    }
    LaunchedEffect(session) { if (KiteGuess.over(now)) { delay(400); if (now.settled && (friends || (endless && KiteGuess.lost(now)))) roundUp = true else finish() } }

    fun guess(c: Char) {
        if (cover || finishing || now.choosing || KiteGuess.over(now)) return
        val l = c.lowercaseChar()
        if (KiteGuess.known(now, l)) { say("${l.uppercase()} is already tried"); store.playClip("word_back.wav", gain = .3f); return }
        now = KiteGuess.guess(now, l)
        val sp = KiteSpace(boardPx); val n = now.word.length
        if (l in now.word) {
            flipLetter = l; scope.launch { flip.snapTo(0f); flip.animateTo(1f, spring(dampingRatio = .5f, stiffness = 380f)) }
            val places = now.word.indices.filter { now.word[it] == l }
            for (i in places) sparks.burst(sp.tile(i, n).center, Color(0xFF6CD39A), sp.tileSize * .5f, 5, .6f)
            store.playClip("word_found_${places.size.coerceIn(1, 3)}.wav", gain = .5f)
            scope.launch { for (k in places.indices.drop(1).take(3)) { delay(70); store.playClip("word_flip_${k % 3 + 1}.wav", k * 2, .3f) } }
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        } else {
            bowFrom = KiteGuess.left(now)
            scope.launch { bow.snapTo(0f); bow.animateTo(1f, tween(1300, easing = LinearEasing)) }
            scope.launch { tug.snapTo(1f); tug.animateTo(0f, spring(dampingRatio = .35f, stiffness = 160f)) }
            scope.launch { spin.animateTo(spin.value + 1f, tween(700, easing = FastOutSlowInEasing)) }
            scope.launch { shake.snapTo(1f); shake.animateTo(0f, tween(380, easing = LinearEasing)) }
            store.playClip("kite_pull.wav", gain = .55f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            if (KiteGuess.left(now) == 1) say("One more slip and the kite flies away")
        }
        if (KiteGuess.over(now)) finish()
    }
    fun type(c: Char) { if (cover || !now.choosing) return; val t = KiteGuess.type(now, c); if (t == now) { say("At most ${KiteGuess.Longest} letters"); return }; now = t; store.playClip("typewriter_key_soft.wav", gain = .45f) }
    fun back() { if (cover || !now.choosing) return; now = KiteGuess.back(now); store.playClip("word_back.wav", gain = .4f) }
    fun hide() {
        if (cover || !now.choosing) return
        val why = KiteGuess.refuse(now.draft); if (why != null) { say(why); store.playClip("word_no.wav", gain = .4f); return }
        now = KiteGuess.hide(now); cover = true; store.playClip("paper_swipe_brush.wav", gain = .5f)
    }
    fun askHint() {
        if (cover || finishing || now.choosing || KiteGuess.over(now)) return
        val c = KiteGuess.hintLetter(now) ?: run { say("Only one letter is hidden. You can do it"); return }
        now = KiteGuess.useHint(now); flipLetter = c
        scope.launch { flip.snapTo(0f); flip.animateTo(1f, spring(dampingRatio = .5f, stiffness = 380f)) }
        store.playClip("marimba_win_note.wav", -5, .5f)
    }

    val word = now.word; val right = now.guessed.filter { it in word }.toSet() + now.given.toSet(); val wrong = KiteGuess.missed(now).toSet()
    val dark = Look.dark
    val keyLook = WordKeyLook(
        if (dark) Color(0xFF3A2F5A) else Color(0xFFFFFBF2), if (dark) Color(0xFF1D1633) else Color(0xFFD9C7B0), if (dark) Color(0xFFF6EEDF) else Color(0xFF2B3A67),
        Color(0xFFFFC94A), Color(0xFF4A2A0A)
    ) { ch -> when (ch) { in right -> Color(0xFF3FAE6A) to Color.White; in wrong -> (if (dark) Color(0xFF241D38) else Color(0xFFB9B0C2)) to (if (dark) Color(0xFF6E6588) else Color(0xFF7A7088)); else -> null } }

    PuzzleRoom({ k, _ ->
        val c = wordLetterOf(k)
        when {
            c != null -> { if (now.choosing) type(c) else guess(c); true }
            k == Key.Backspace -> { back(); true }
            k == Key.Enter || k == Key.NumPadEnter -> { if (cover) { cover = false; true } else if (now.choosing) { hide(); true } else false }
            else -> false
        }
    }) { low -> BoxWithConstraints(Modifier.fillMaxSize()) { val short = !low && maxHeight < 700.dp
        GameTable(
            ratio = { wide -> if (wide) 1.12f else if (short) .92f else .80f }, side = if (low) 320.dp else 360.dp,
            top = { m, _ ->
                val title = when {
                    friends -> "Two players  ·  ${duel2pName(0)} ${now.tally.you}, ${duel2pName(1)} ${now.tally.they}"
                    endless -> "Endless  ·  ${now.solved} found in a row"
                    else -> "Level ${now.level}  ·  Guess the word"
                }
                val value = when {
                    now.choosing -> "${duel2pName(now.setter)} picks a word"
                    KiteGuess.won(now) -> "Found it: ${word.uppercase()}"
                    KiteGuess.lost(now) -> "It was ${word.uppercase()}"
                    else -> KiteGuess.what(now).replaceFirstChar { it.uppercaseChar() }
                }
                val distinct = word.toSet().size.coerceAtLeast(1)
                GoalCard(m, title, value, if (now.choosing) null else (distinct - KiteGuess.hidden(now)) / distinct.toFloat(),
                    badge = if (now.choosing) null else "${KiteGuess.left(now)}", badgeLabel = "string", low = !now.choosing && KiteGuess.left(now) <= 2)
            },
            tools = { m, wide ->
                Column(m, verticalArrangement = Arrangement.spacedBy(if (low || short) 6.dp else 9.dp)) {
                    WordKeyboard(Modifier.fillMaxWidth().height(if (low) 104.dp else if (short) 120.dp else 150.dp), keyLook, if (now.choosing) "Done" else null, !cover && !finishing,
                        { c -> if (now.choosing) type(c) else guess(c) }, ::hide, ::back)
                    val tools = buildList<PuzzleTool> {
                        add(PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = !now.choosing && !finishing && KiteGuess.hintLetter(now) != null) { askHint() })
                        if (!state.dailyModeActive) {
                            if (!friends) add(endlessTool(store, game.id, endless, true))
                        }
                    }
                    if (low) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) { tools.forEach { RoundTool(it) }; if (!state.dailyModeActive) FriendsTool(Modifier.width(96.dp).height(44.dp), store, game.id, mode) }
                    else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        tools.forEach { t -> ToolTile(Modifier.weight(1f).height(if (short) 56.dp else 64.dp), t.icon, t.label, left = t.left, ready = t.ready, onClick = t.onClick) }
                        if (!state.dailyModeActive) FriendsTool(Modifier.weight(1f), store, game.id, mode)
                    }
                }
            }
        ) { _ ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize().onSizeChanged { boardPx = Size(it.width.toFloat(), it.height.toFloat()) }.semantics { contentDescription = kiteReading(now) }) {
                    val sp = KiteSpace(size)
                    val topic = KiteGuess.topics.getOrNull(if (now.choosing) now.clue else now.topic)
                    drawKiteBoard(ink, measurer, sp, now, topic, KiteLook(clock.value, rise.value, tug.value, bow.value, bowFrom, away.value, joy.value, flipLetter, flip.value, deal.value, shake.value, intro.value, spin.value, cover))
                }
                SparkLayer(sparks, Modifier.fillMaxSize())
                Box(Modifier.align(Alignment.TopCenter).padding(top = if (now.choosing) 62.dp else 6.dp)) { WordNote(note) }
                Cheer(cheer)
                if (now.choosing && !cover) {
                    val clueName = KiteGuess.topics.getOrNull(now.clue)?.name ?: "No clue"
                    Surface(onClick = { now = now.copy(clue = if (now.clue + 1 >= KiteGuess.topics.size) -1 else now.clue + 1); store.playClip("paper_pencil_tap.wav", gain = .4f) },
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 10.dp).heightIn(min = 40.dp).semantics { contentDescription = "Clue: $clueName. Tap to change" },
                        shape = CircleShape, color = Look.Plum, contentColor = Color.White, shadowElevation = 6.dp) {
                        Text("Clue: $clueName  ›", Modifier.padding(horizontal = 16.dp, vertical = 9.dp), fontSize = 14.sp, fontWeight = FontWeight.Black, maxLines = 1)
                    }
                }
                if (roundUp) {
                    val won = KiteGuess.won(now)
                    if (friends) RoundCard(true, if (won) 1 - now.setter else now.setter, Mood.HAPPY, if (won) "${duel2pName(1 - now.setter)} found it!" else "The kite flew away",
                        "The word was ${word.uppercase()}. A point to ${duel2pName(if (won) 1 - now.setter else now.setter)}.", now.tally, duel2pName(0) to duel2pName(1), "Next round") { nextRound() }
                    else RoundCard(true, 0, if (now.solved > 0) Mood.HAPPY else Mood.CALM, "The kite flew away", "The word was ${word.uppercase()}. You found ${now.solved} ${if (now.solved == 1) "word" else "words"} in a row.", null, "You" to "Computer", "Fly again") { nextWord(true) }
                }
                if (friends) {
                    val who = if (now.choosing) now.setter else 1 - now.setter
                    Duel2pCover(cover, who, if (now.choosing) "${duel2pName(now.setter)} picks a word" else "${duel2pName(who)}, your turn",
                        if (now.choosing) "${duel2pName(1 - now.setter)}, look away while a secret word is typed." else "Find ${duel2pName(now.setter)}'s word before the string runs out.",
                        if (now.choosing) "I'm ready" else "Start guessing") { cover = false; store.playTap() }
                }
            }
        }
    } }
}

private fun kiteReading(s: KiteGuessState): String =
    if (s.choosing) "Kite Guess. ${duel2pName(s.setter)} is typing a secret word, ${s.draft.length} letters so far."
    else "Kite Guess. It is ${KiteGuess.what(s)}. Word: " + s.word.map { if (KiteGuess.known(s, it)) it.uppercase() else "blank" }.joinToString(" ") +
        ". ${KiteGuess.left(s)} lengths of string left." + (if (KiteGuess.missed(s).isNotEmpty()) " Not in the word: ${KiteGuess.missed(s).uppercase().toList().joinToString(", ")}." else "")

// ==================== WHERE THINGS ARE ====================

/** The picture fills the top of the board; the paper strip with the word lies under it. */
private class KiteSpace(val size: Size) {
    val scene = Rect(0f, 0f, size.width, size.height * .70f)
    val strip = Rect(size.width * .015f, size.height * .735f, size.width * .985f, size.height * .995f)
    val u = min(size.width, scene.height)
    val kidFeet = Offset(size.width * .20f, scene.height * .895f)
    val kid = scene.height * .34f
    val hands = kidFeet + Offset(kid * .26f, -kid * .50f)
    val kiteHome = Offset(size.width * .64f, scene.height * .42f)
    val kiteHigh = Offset(size.width * .80f, scene.height * .16f)
    val kite = u * .085f
    var tileSize = 0f; private set
    private var shown = -1
    fun tile(i: Int, n: Int): Rect {
        if (shown != n) { shown = n; tileSize = min(strip.width * .92f / (n * 1.12f), strip.height * .46f) }
        val gap = tileSize * .12f; val w = n * tileSize + (n - 1) * gap; val x = strip.center.x - w / 2 + i * (tileSize + gap); val y = strip.top + strip.height * .38f - tileSize / 2
        return Rect(x, y, x + tileSize, y + tileSize)
    }
}

/** Everything that moves, read while drawing. */
private class KiteLook(
    val t: Float, val rise: Float = 0f, val tug: Float = 0f, val bow: Float = 1f, val bowFrom: Int = 0, val away: Float = 0f, val joy: Float = 0f,
    val flipLetter: Char = ' ', val flip: Float = 1f, val deal: Float = 1f, val shake: Float = 0f, val intro: Float = 0f, val spin: Float = 0f, val hush: Boolean = false
)

private val KitePanels = listOf(Color(0xFFE8546B), Color(0xFFFFC94A), Color(0xFF3D8BD9), Color(0xFF3FAE6A))
private val KiteBows = listOf(Color(0xFFE8546B), Color(0xFF3D8BD9), Color(0xFFFFB020), Color(0xFF9B5BD6))

// ==================== DRAWING ====================

private fun DrawScope.drawKiteBoard(ink: PuzzleInk, measurer: TextMeasurer, sp: KiteSpace, s: KiteGuessState, topic: KiteGuess.Topic?, l: KiteLook) {
    drawKiteScene(measurer, sp, s, topic, l)
    drawKiteStrip(ink, sp, s, l)
}

private fun DrawScope.drawKiteScene(measurer: TextMeasurer, sp: KiteSpace, s: KiteGuessState, topic: KiteGuess.Topic?, l: KiteLook) {
    val dark = Look.dark; val sc = sp.scene; val w = sc.width; val h = sc.height; val r = CornerRadius(sp.u * .07f); val t = l.t
    // A soft shadow under the picture, then the picture inside a rounded frame.
    drawRoundRect(Color.Black.copy(alpha = .18f), Offset(0f, h * .022f), Size(w, h), r)
    val frame = Path().apply { addRoundRect(RoundRect(sc, r)) }
    clipPath(frame) {
        drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF1C1E4E), Color(0xFF3E3A78), Color(0xFF8C5E8C)) else listOf(Color(0xFF6CBDEB), Color(0xFFAEDDF5), Color(0xFFEAF7F1)), 0f, h * .85f), Offset.Zero, sc.size)
        val orb = Offset(w * .14f, h * .16f)
        if (dark) {
            for ((i, st) in KiteStars.withIndex()) drawCircle(Color.White.copy(alpha = .35f + .35f * ((sin(t * 1.7f + i) + 1f) / 2f)), sp.u * (if (i % 4 == 0) .006f else .0035f), Offset(w * st.first, h * st.second))
            drawCircle(SafeBrush.radialGradient(listOf(Color(0x66DCE3FF), Color.Transparent), orb, sp.u * .22f), sp.u * .22f, orb)
            drawCircle(Color(0xFFF4F0DC), sp.u * .062f, orb); drawCircle(Color(0xFF2A2A60).copy(alpha = .92f), sp.u * .054f, orb + Offset(sp.u * .028f, -sp.u * .014f))
        } else {
            drawCircle(SafeBrush.radialGradient(listOf(Color(0xAAFFFFFF), Color.Transparent), orb, sp.u * .34f), sp.u * .34f, orb)
            drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFF6CF), Color(0xFFFFE08A)), orb - Offset(sp.u * .02f, sp.u * .02f), sp.u * .08f), sp.u * .07f, orb)
        }
        // Clouds drift past, the far ones slower.
        for ((i, c) in KiteClouds.withIndex()) {
            val span = w * 1.5f; val x = ((c.first * w + t * w * c.third * .012f) % span) - w * .25f; val y = h * c.second; val k = sp.u * .07f * (1.1f - i * .12f)
            drawKiteCloud(Offset(x, y), k, if (dark) .22f else .85f)
        }
        // Far hills, near hills, then the hill the child stands on.
        kiteHill(h * .70f, h * .05f, w, h, if (dark) Color(0xFF3C4479) else Color(0xFFA5D7A6), 0f)
        kiteHill(h * .78f, h * .045f, w, h, if (dark) Color(0xFF2D3766) else Color(0xFF7CC17F), 1.7f)
        for (k in 0..2) { val tx = w * (.48f + k * .17f); val ty = h * (.775f - .012f * k); drawKiteTree(Offset(tx, ty), sp.u * (.045f + .008f * k), dark) }
        val near = Path().apply { moveTo(0f, h * .80f); cubicTo(w * .18f, h * .78f, w * .32f, h * .84f, w * .52f, h * .92f); cubicTo(w * .70f, h * .98f, w * .86f, h * .93f, w, h * .90f); lineTo(w, h); lineTo(0f, h); close() }
        drawPath(near, Brush.verticalGradient(if (dark) listOf(Color(0xFF2B5C4D), Color(0xFF1C3D36)) else listOf(Color(0xFF68B663), Color(0xFF3E8E46)), h * .78f, h))
        // Grass blades sway in the wind; a few flowers.
        val rng = Random(5)
        repeat(26) { i ->
            val x = w * (i / 26f) + rng.nextFloat() * w * .03f; val base = kiteNearY(x, w, h) + h * .02f + rng.nextFloat() * h * .05f; val len = sp.u * (.025f + rng.nextFloat() * .02f)
            val lean = sin(t * 2.1f + i * .7f) * len * .35f + len * .25f
            drawLine((if (dark) Color(0xFF3F7A62) else Color(0xFF2F7A3A)).copy(alpha = .8f), Offset(x, base), Offset(x + lean, base - len), sp.u * .006f, StrokeCap.Round)
            if (i % 5 == 2) { val f = Offset(x + lean * .5f, base - len * .6f); drawCircle(if (i % 2 == 0) Color(0xFFFFF4C2) else Color(0xFFFF9FB2), sp.u * .010f, f); drawCircle(Color(0xFFFFC94A), sp.u * .004f, f) }
        }
        drawKiteSign(measurer, Offset(w * .87f, kiteNearY(w * .87f, w, h) + h * .02f), sp.u * .16f, topic?.name ?: if (s.choosing) "No clue" else "Mystery", l.deal)

        // The kite: higher with every slip; on the last it slips away on the wind.
        val bob = Offset(sin(t * 1.3f) * sp.u * .018f, sin(t * 1.9f) * sp.u * .014f)
        val home = lerp(sp.kiteHome, sp.kiteHigh, l.rise) + bob + Offset(sp.u * .03f, -sp.u * .05f) * l.tug
        val goneTo = Offset(w * 1.25f, -h * .25f)
        val at = if (l.away > 0f) lerp(home, goneTo, l.away * l.away) + Offset(0f, sin(l.away * 9f) * sp.u * .03f) else home
        val joyTurn = if (l.joy > 0f && l.joy < 1f) sin(l.joy * PI.toFloat() * 2f) * 28f else 0f
        val tilt = sin(t * 1.1f) * 7f + l.tug * 10f + joyTurn + l.away * 40f
        val ks = sp.kite * (1f - .25f * l.rise) * (1f - .35f * l.away)
        val left = if (s.choosing) s.string else KiteGuess.left(s)
        val pose = when { KiteGuess.won(s) && !s.choosing -> 1; KiteGuess.lost(s) && !s.choosing -> 2; else -> 0 }
        val jump = if (pose == 1) abs(sin(t * 6f)) * sp.kid * .07f * (1f - l.joy * .3f) else 0f
        val hands = sp.hands + Offset(0f, -jump)
        val cross = kiteCross(at, ks, tilt)
        if (l.away < .02f) {
            val mid = (hands + cross) / 2f + Offset(0f, (cross - hands).getDistance() * .10f)
            val line = Path().apply { moveTo(hands.x, hands.y); quadraticTo(mid.x, mid.y, cross.x, cross.y) }
            drawPath(line, Color.White.copy(alpha = .55f), style = Stroke(sp.u * .008f))
            drawPath(line, Color(0xFF5C4636), style = Stroke(sp.u * .0045f))
        } else {
            // The loose string trails under the kite as it goes.
            val p = Path().apply { moveTo(cross.x, cross.y); for (k in 1..8) { val y = cross.y + k * sp.u * .04f; lineTo(cross.x - k * sp.u * .02f + sin(t * 6f + k) * sp.u * .012f, y) } }
            drawPath(p, Color(0xFF5C4636).copy(alpha = 1f - l.away * .5f), style = Stroke(sp.u * .0045f))
        }
        drawKite(at, ks, tilt, left.coerceAtMost(8), t, 1f)
        // The bow that just let go flutters down and away.
        if (l.bow < 1f) {
            val start = kiteTailPoint(at, ks, tilt, l.bowFrom.coerceIn(1, 8) + 1, t)
            val p = start + Offset(-sp.u * .30f * l.bow, sp.u * .45f * l.bow * l.bow) + Offset(sin(l.bow * 14f) * sp.u * .04f, 0f)
            rotate(l.bow * 540f, p) { drawKiteBow(p, ks * .26f, KiteBows[l.bowFrom % KiteBows.size], 1f - l.bow * l.bow) }
        }
        drawKiteKid(sp.kidFeet + Offset(0f, -jump), sp.kid, pose, t, l.spin, left / s.string.toFloat())
        // One line at the start of every word: what to do.
        if (l.intro > .01f && !l.hush) {
            val head = "It is ${topic?.what ?: "a secret word"}"; val drop = (1f - l.intro) * -h * .04f
            val px = min(sp.u * .085f, w * .9f / (head.length * .58f))
            readableText(measurer, head, Offset(w / 2, h * .085f + drop), px, Color.White, FontWeight.Black, l.intro)
            readableText(measurer, "Guess it letter by letter", Offset(w / 2, h * .085f + px * 1.15f + drop), min(px * .72f, sp.u * .055f), Color(0xFFFFF1B8), FontWeight.Black, l.intro)
        }
    }
    drawRoundRect(Color.White.copy(alpha = if (dark) .22f else .75f), sc.topLeft, sc.size, r, style = Stroke(sp.u * .012f))
}

private val KiteStars = Random(17).let { r -> List(34) { r.nextFloat() to r.nextFloat() * .55f } }
private val KiteClouds = listOf(Triple(.15f, .28f, 1.0f), Triple(.62f, .13f, .7f), Triple(1.05f, .36f, .85f))

private fun kiteNearY(x: Float, w: Float, h: Float): Float {
    // The same curve as the near hill, read at x (close enough for where things stand).
    val k = x / w
    return if (k < .52f) h * (.80f + (.92f - .80f) * smooth(k, 0f, .52f) - .02f * sin(k / .52f * PI.toFloat())) else h * (.92f + (.90f - .92f) * smooth(k, .52f, 1f) + .03f * sin((k - .52f) / .48f * PI.toFloat()))
}

private fun DrawScope.kiteHill(top: Float, dip: Float, w: Float, h: Float, color: Color, phase: Float) {
    val p = Path().apply {
        moveTo(0f, top + dip * sin(phase)); val n = 6
        for (i in 1..n) { val x0 = w * (i - .5f) / n; val x1 = w * i / n; quadraticTo(x0, top - dip * (1f + .5f * sin(i * 1.3f + phase)), x1, top + dip * .2f * sin(i + phase)) }
        lineTo(w, h); lineTo(0f, h); close()
    }
    drawPath(p, Brush.verticalGradient(listOf(lerp(color, Color.White, .12f), color), top - dip * 2, top + h * .15f))
}

private fun DrawScope.drawKiteTree(base: Offset, s: Float, dark: Boolean) {
    drawLine(if (dark) Color(0xFF3A2C3C) else Color(0xFF7A5536), base, base - Offset(0f, s * .9f), s * .18f, StrokeCap.Round)
    val leaf = if (dark) Color(0xFF2A4E54) else Color(0xFF4E9E58)
    for ((dx, dy, rr) in listOf(Triple(0f, -1.25f, .62f), Triple(-.4f, -.95f, .48f), Triple(.42f, -.98f, .5f))) drawCircle(Brush.linearGradient(listOf(lerp(leaf, Color.White, .22f), leaf), base + Offset((dx - .5f) * s, (dy - .5f) * s), base + Offset((dx + .5f) * s, (dy + .5f) * s)), s * rr, base + Offset(dx * s, dy * s))
}

private fun DrawScope.drawKiteCloud(c: Offset, k: Float, a: Float) {
    drawOval(Color.Black.copy(alpha = .05f * a), c + Offset(-k * 1.9f, k * .3f), Size(k * 3.9f, k * .7f))
    for ((dx, dy, rr) in listOf(Triple(-1.2f, .1f, .62f), Triple(-.4f, -.35f, .85f), Triple(.55f, -.2f, .75f), Triple(1.35f, .15f, .55f), Triple(0f, .2f, .7f)))
        drawCircle(Brush.verticalGradient(listOf(Color.White.copy(alpha = a), Color(0xFFE6EEF6).copy(alpha = a)), c.y + (dy - rr) * k, c.y + (dy + rr) * k), rr * k, c + Offset(dx * k, dy * k))
}

/** A little wooden sign in the grass saying the topic. */
private fun DrawScope.drawKiteSign(measurer: TextMeasurer, foot: Offset, s: Float, words: String, k: Float) {
    if (k <= .01f) return
    val up = (1f - k) * s * .4f; val f = foot + Offset(0f, up)
    drawLine(Color.Black.copy(alpha = .18f), f + Offset(s * .04f, 0f), f + Offset(s * .04f, -s * .55f), s * .09f)
    drawLine(Brush.horizontalGradient(listOf(Color(0xFF8A5A33), Color(0xFF6A4222)), f.x - s * .05f, f.x + s * .05f), f, f - Offset(0f, s * .62f), s * .08f)
    val bw = s * 1.15f; val bh = s * .38f; val o = f - Offset(bw / 2, s * .62f + bh * .6f)
    drawRoundRect(Color.Black.copy(alpha = .22f), o + Offset(s * .03f, s * .05f), Size(bw, bh), CornerRadius(bh * .25f))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFE8B97E), Color(0xFFC98E52)), o.y, o.y + bh), o, Size(bw, bh), CornerRadius(bh * .25f))
    drawLine(Color(0xFF9A6A3A).copy(alpha = .35f), o + Offset(bw * .08f, bh * .35f), o + Offset(bw * .92f, bh * .30f), bh * .05f)
    drawLine(Color(0xFF9A6A3A).copy(alpha = .30f), o + Offset(bw * .12f, bh * .72f), o + Offset(bw * .86f, bh * .76f), bh * .04f)
    drawRoundRect(Color.White.copy(alpha = .35f), o + Offset(bw * .05f, bh * .06f), Size(bw * .9f, bh * .12f), CornerRadius(bh * .06f))
    for (d in listOf(-1f, 1f)) drawCircle(Color(0xFF6A4222), bh * .06f, o + Offset(bw / 2 + d * bw * .42f, bh / 2))
    val px = min(bh * .52f, bw * .9f / (words.length * .58f).coerceAtLeast(1f))
    val m = measurer.measure(words, androidx.compose.ui.text.TextStyle(color = Color(0xFF3B2412), fontSize = (px / density / fontScale).sp, fontWeight = FontWeight.Black), softWrap = false, maxLines = 1)
    drawText(m, topLeft = o + Offset((bw - m.size.width) / 2, (bh - m.size.height) / 2))
}

private fun rotateAround(p: Offset, c: Offset, deg: Float): Offset { val a = deg * PI.toFloat() / 180f; val d = p - c; return c + Offset(d.x * cos(a) - d.y * sin(a), d.x * sin(a) + d.y * cos(a)) }
/** Where the string is tied: the middle of the cross. */
private fun kiteCross(c: Offset, s: Float, tilt: Float) = rotateAround(c + Offset(0f, -s * .12f), c, tilt)
private fun kiteTailPoint(c: Offset, s: Float, tilt: Float, i: Int, t: Float): Offset {
    val bottom = rotateAround(c + Offset(0f, s * 1.15f), c, tilt); val n = i.toFloat()
    return bottom + Offset(-n * s * .26f, n * s * .30f) + Offset(sin(t * 5f - n * .9f) * s * .12f * (n / 8f + .2f), cos(t * 5f - n * .9f) * s * .05f)
}

/** A diamond kite with four coloured panels, wooden spars and a long tail of bows. [bows] is how many are left. */
private fun DrawScope.drawKite(c: Offset, s: Float, tilt: Float, bows: Int, t: Float, alpha: Float) {
    // The tail first, under the kite.
    val tail = Path(); var prev = rotateAround(c + Offset(0f, s * 1.15f), c, tilt); tail.moveTo(prev.x, prev.y)
    for (i in 1..9) { val p = kiteTailPoint(c, s, tilt, i, t); tail.quadraticTo((prev.x + p.x) / 2 + s * .05f, (prev.y + p.y) / 2, p.x, p.y); prev = p }
    drawPath(tail, Color(0xFF5C4636).copy(alpha = alpha), style = Stroke(s * .035f))
    for (i in 1..bows) { val p = kiteTailPoint(c, s, tilt, i, t); rotate(sin(t * 5f - i) * 25f, p) { drawKiteBow(p, s * .26f, KiteBows[i % KiteBows.size], alpha) } }
    rotate(tilt, c) {
        val top = c + Offset(0f, -s); val right = c + Offset(s * .72f, -s * .12f); val bottom = c + Offset(0f, s * 1.15f); val left = c + Offset(-s * .72f, -s * .12f); val mid = c + Offset(0f, -s * .12f)
        fun tri(a: Offset, b: Offset, d: Offset) = Path().apply { moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(d.x, d.y); close() }
        val whole = Path().apply { moveTo(top.x, top.y); lineTo(right.x, right.y); lineTo(bottom.x, bottom.y); lineTo(left.x, left.y); close() }
        translate(s * .10f, s * .16f) { drawPath(whole, Color.Black.copy(alpha = .14f * alpha)) }
        val parts = listOf(tri(top, mid, left), tri(top, right, mid), tri(right, bottom, mid), tri(bottom, left, mid))
        for ((k, p) in parts.withIndex()) { val col = KitePanels[k]; drawPath(p, Brush.linearGradient(listOf(lerp(col, Color.White, .35f), col, lerp(col, Color.Black, .12f)), top + Offset(-s, 0f), bottom + Offset(s, 0f)), alpha = alpha) }
        drawLine(Color(0xFF6B4A2B).copy(alpha = alpha), top, bottom, s * .045f, StrokeCap.Round); drawLine(Color(0xFF6B4A2B).copy(alpha = alpha), left, right, s * .045f, StrokeCap.Round)
        drawPath(whole, Color(0xFF3A2A40).copy(alpha = .55f * alpha), style = Stroke(s * .035f))
        drawLine(Color.White.copy(alpha = .55f * alpha), lerp(top, left, .12f) + Offset(s * .05f, s * .02f), lerp(top, left, .7f) + Offset(s * .06f, s * .02f), s * .04f, StrokeCap.Round)
        drawCircle(Color(0xFFFFE9B0).copy(alpha = alpha), s * .06f, mid)
    }
}

private fun DrawScope.drawKiteBow(c: Offset, s: Float, col: Color, alpha: Float) {
    if (alpha <= .01f) return
    for (d in listOf(-1f, 1f)) { val p = Path().apply { moveTo(c.x, c.y); lineTo(c.x + d * s, c.y - s * .55f); lineTo(c.x + d * s, c.y + s * .55f); close() }; drawPath(p, Brush.linearGradient(listOf(lerp(col, Color.White, .3f), col), c, c + Offset(d * s, s * .5f)), alpha = alpha) }
    drawCircle(lerp(col, Color.Black, .25f), s * .22f, c, alpha = alpha)
}

/** A child in a yellow jumper: holding the spool (0), cheering (1) or waving the kite goodbye (2). */
private fun DrawScope.drawKiteKid(feet: Offset, s: Float, pose: Int, t: Float, spin: Float, string: Float) {
    val skin = Color(0xFFF6C49A); val hair = Color(0xFF5A3420); val shirt = Color(0xFFF6B533); val jeans = Color(0xFF3E5C9A); val dark = Color(0xFF2B1A2E)
    drawOval(Color.Black.copy(alpha = .22f), feet + Offset(-s * .20f, -s * .03f), Size(s * .40f, s * .07f))
    // Legs and shoes.
    for (d in listOf(-1f, 1f)) {
        drawRoundRect(Brush.horizontalGradient(listOf(lerp(jeans, Color.White, .15f), jeans), feet.x + d * s * .06f - s * .05f, feet.x + d * s * .06f + s * .05f), Offset(feet.x + d * s * .06f - s * .05f, feet.y - s * .32f), Size(s * .10f, s * .30f), CornerRadius(s * .04f))
        drawOval(Color(0xFF8E2F3A), Offset(feet.x + d * s * .07f - s * .065f + d * s * .02f, feet.y - s * .045f), Size(s * .13f, s * .07f))
    }
    val sh = feet + Offset(0f, -s * .58f)
    // Arms behind the body when cheering or waving, in front when holding the spool.
    fun arm(from: Offset, to: Offset) { drawLine(lerp(shirt, Color.Black, .08f), from, lerp(from, to, .62f), s * .085f, StrokeCap.Round); drawLine(skin, lerp(from, to, .55f), to, s * .065f, StrokeCap.Round); drawCircle(skin, s * .045f, to) }
    val lShoulder = sh + Offset(-s * .13f, 0f); val rShoulder = sh + Offset(s * .13f, 0f)
    when (pose) {
        1 -> { val wig = sin(t * 9f) * s * .03f; arm(lShoulder, sh + Offset(-s * .30f, -s * .40f + wig)); arm(rShoulder, sh + Offset(s * .30f, -s * .40f - wig)) }
        2 -> { arm(lShoulder, sh + Offset(-s * .20f, s * .24f)); arm(rShoulder, sh + Offset(s * .26f + sin(t * 8f) * s * .06f, -s * .40f)) }
    }
    // Jumper with a stripe.
    val body = Path().apply { moveTo(sh.x - s * .15f, sh.y - s * .02f); lineTo(sh.x + s * .15f, sh.y - s * .02f); lineTo(sh.x + s * .17f, sh.y + s * .30f); lineTo(sh.x - s * .17f, sh.y + s * .30f); close() }
    drawPath(body, Brush.horizontalGradient(listOf(lerp(shirt, Color.White, .25f), shirt, lerp(shirt, Color.Black, .1f)), sh.x - s * .17f, sh.x + s * .17f))
    drawRect(Color(0xFFE8546B), Offset(sh.x - s * .16f, sh.y + s * .12f), Size(s * .32f, s * .05f))
    // Head.
    val head = sh + Offset(0f, -s * .17f); val hr = s * .16f
    drawCircle(skin, s * .05f, sh + Offset(0f, -s * .02f))
    drawCircle(Brush.linearGradient(listOf(lerp(skin, Color.White, .3f), skin, lerp(skin, Color(0xFF8A4A2A), .12f)), head - Offset(hr, hr), head + Offset(hr, hr)), hr, head)
    val hairPath = Path().apply { moveTo(head.x - hr * 1.02f, head.y + hr * .05f); quadraticTo(head.x - hr * 1.1f, head.y - hr * 1.25f, head.x + hr * .1f, head.y - hr * 1.08f); quadraticTo(head.x + hr * 1.1f, head.y - hr * .95f, head.x + hr * 1.02f, head.y + hr * .02f); quadraticTo(head.x + hr * .5f, head.y - hr * .55f, head.x - hr * .1f, head.y - hr * .5f); quadraticTo(head.x - hr * .7f, head.y - hr * .45f, head.x - hr * 1.02f, head.y + hr * .05f); close() }
    drawPath(hairPath, Brush.verticalGradient(listOf(lerp(hair, Color.White, .2f), hair), head.y - hr * 1.2f, head.y))
    val happy = pose == 1
    for (d in listOf(-1f, 1f)) {
        val e = head + Offset(d * hr * .36f + hr * .08f, hr * .05f)
        if (happy) drawArc(dark, 200f, 140f, false, e - Offset(hr * .14f, hr * .1f), Size(hr * .28f, hr * .24f), style = Stroke(hr * .08f, cap = StrokeCap.Round))
        else { drawOval(dark, e - Offset(hr * .085f, hr * .12f), Size(hr * .17f, hr * .24f)); drawCircle(Color.White, hr * .045f, e - Offset(hr * .03f, hr * .05f)) }
        drawCircle(SafeBrush.radialGradient(listOf(Color(0x88FF7F7F), Color(0x00FF7F7F)), head + Offset(d * hr * .55f + hr * .08f, hr * .38f), hr * .22f), hr * .22f, head + Offset(d * hr * .55f + hr * .08f, hr * .38f))
    }
    val m = head + Offset(hr * .08f, hr * .48f)
    when (pose) {
        1 -> { val p = Path().apply { moveTo(m.x - hr * .26f, m.y - hr * .06f); quadraticTo(m.x, m.y + hr * .42f, m.x + hr * .26f, m.y - hr * .06f); close() }; drawPath(p, Color(0xFF8A2A3A)) }
        2 -> drawCircle(Color(0xFF8A2A3A), hr * .09f, m + Offset(0f, hr * .02f))
        else -> drawArc(Color(0xFF8A2A3A), 20f, 140f, false, m - Offset(hr * .2f, hr * .18f), Size(hr * .4f, hr * .3f), style = Stroke(hr * .07f, cap = StrokeCap.Round))
    }
    // Holding the spool: both hands round it; the string winds off as it turns.
    if (pose == 0) {
        val hands = feet + Offset(s * .26f, -s * .50f)
        arm(lShoulder, hands + Offset(-s * .03f, s * .03f)); arm(rShoulder, hands + Offset(s * .02f, -s * .02f))
        val rr = s * .085f
        drawCircle(Color.Black.copy(alpha = .2f), rr * 1.05f, hands + Offset(rr * .1f, rr * .2f))
        drawCircle(Brush.linearGradient(listOf(Color(0xFFE3B27A), Color(0xFFA56C3C)), hands - Offset(rr, rr), hands + Offset(rr, rr)), rr, hands)
        val wound = rr * (.35f + .5f * string.coerceIn(0f, 1f))
        drawCircle(Brush.linearGradient(listOf(Color.White, Color(0xFFE5DCCB)), hands - Offset(wound, wound), hands + Offset(wound, wound)), wound, hands)
        for (k in 0..2) { val a = (spin * 360f + k * 120f) * PI.toFloat() / 180f; drawLine(Color(0xFF9A8A70), hands + Offset(cos(a), sin(a)) * wound * .3f, hands + Offset(cos(a), sin(a)) * wound * .95f, rr * .06f) }
        drawCircle(Color(0xFF7A4E2A), rr * .2f, hands)
        for (d in listOf(-1f, 1f)) drawCircle(skin, s * .045f, hands + Offset(d * rr * .8f, rr * .5f))
    }
}

/** The paper strip with the word: a tile for each letter; letters not in the word are listed below, crossed out. */
private fun DrawScope.drawKiteStrip(ink: PuzzleInk, sp: KiteSpace, s: KiteGuessState, l: KiteLook) {
    val st = sp.strip; val r = CornerRadius(st.height * .14f); val dark = Look.dark
    drawRoundRect(Color.Black.copy(alpha = .18f), st.topLeft + Offset(0f, st.height * .04f), st.size, r)
    drawRoundRect(Brush.verticalGradient(if (dark) listOf(Color(0xFFEADBC0), Color(0xFFD3BE98)) else listOf(Color(0xFFFFF8E8), Color(0xFFF3E2C2)), st.top, st.bottom), st.topLeft, st.size, r)
    drawRoundRect(Color.White.copy(alpha = .5f), st.topLeft + Offset(st.width * .02f, st.height * .05f), Size(st.width * .96f, st.height * .05f), CornerRadius(st.height * .025f))
    // Two bits of tape hold it down.
    for (x in listOf(st.left + st.width * .05f, st.right - st.width * .05f)) rotate(if (x < st.center.x) -28f else 28f, Offset(x, st.top + st.height * .02f)) { drawRect(Color(0xFFBFE3F7).copy(alpha = .75f), Offset(x - st.height * .14f, st.top - st.height * .04f), Size(st.height * .28f, st.height * .12f)) }
    val n = if (s.choosing) (s.draft.length + 1).coerceIn(3, KiteGuess.Longest) else s.word.length
    if (n <= 0) return
    val jig = sin(l.shake * 30f) * l.shake * sp.u * .02f
    val lost = KiteGuess.lost(s) && !s.choosing
    for (i in 0 until n) {
        val box = sp.tile(i, n); val k = ((l.deal * (n + 3) - i) / 3f).coerceIn(0f, 1f); if (k <= 0f) continue
        val ch = if (s.choosing) s.draft.getOrNull(i) else s.word[i]
        val shown = ch != null && (s.choosing || KiteGuess.known(s, ch) || lost)
        val o = box.topLeft + Offset(jig, (1f - k) * -box.height * .6f); val z = box.width; val rr = CornerRadius(z * .18f)
        val sy = if (!s.choosing && ch == l.flipLetter && shown) l.flip.coerceIn(0f, 1.2f) else 1f
        scale(1f, sy.coerceAtLeast(.05f), o + Offset(z / 2, z / 2)) {
            drawRoundRect(Color.Black.copy(alpha = .22f * k), o + Offset(0f, z * .07f), Size(z, z), rr)
            if (shown) {
                val wasMissed = lost && !KiteGuess.known(s, ch!!)
                val face = if (wasMissed) Color(0xFFFFE1DC) else Color(0xFFFFFDF7)
                drawRoundRect(if (wasMissed) Color(0xFFD9A49C) else Color(0xFFCBB896), o, Size(z, z), rr, alpha = k)
                drawRoundRect(Brush.verticalGradient(listOf(Color.White, face), o.y, o.y + z), o, Size(z, z * .92f), rr, alpha = k)
                with(ink) { word(ch!!.uppercase(), o + Offset(z / 2, z * .46f), z * .62f, if (wasMissed) Color(0xFFD0342C) else Color(0xFF243466), FontWeight.Black, k) }
            } else {
                drawRoundRect(Color(0xFFB9A57E).copy(alpha = .45f * k), o, Size(z, z), rr)
                drawRoundRect(Color(0xFFF6EBD3).copy(alpha = k), o + Offset(z * .05f, z * .05f), Size(z * .9f, z * .86f), rr)
                val blink = if (s.choosing && i == s.draft.length) (sin(l.t * 6f) + 1f) / 2f else .7f
                drawLine(Color(0xFF7A6A52).copy(alpha = blink * k), o + Offset(z * .25f, z * .72f), o + Offset(z * .75f, z * .72f), z * .07f, StrokeCap.Round)
            }
        }
    }
    // Under the tiles: the letters that are not in the word, or what to do while a word is typed.
    val y = st.top + st.height * .82f; val px = st.height * .15f
    if (s.choosing) { with(ink) { word(if (s.draft.isEmpty()) "Type a secret word, then tap Done" else "${s.draft.length} letters", Offset(st.center.x, y), px, Color(0xFF6B5440), FontWeight.Bold) }; return }
    val missed = KiteGuess.missed(s)
    if (missed.isEmpty()) { with(ink) { word("Every slip lets out some string", Offset(st.center.x, y), px, Color(0xFF8A7458), FontWeight.Bold) }; return }
    val chip = px * 1.5f; val total = missed.length * chip * 1.1f; var x = st.center.x - total / 2 + chip / 2
    for (c in missed) {
        drawCircle(Color(0xFFE8D8BC), chip * .5f, Offset(x, y))
        with(ink) { word(c.uppercase(), Offset(x, y), chip * .62f, Color(0xFF8A7458), FontWeight.Black) }
        drawLine(Color(0xFFD0342C).copy(alpha = .8f), Offset(x - chip * .32f, y + chip * .28f), Offset(x + chip * .32f, y - chip * .28f), chip * .08f, StrokeCap.Round)
        x += chip * 1.1f
    }
}

// ==================== COVER AND GUIDE ====================

// The cover and guide can draw before WordFiles loads the playable words.
private val kittenTopic = KiteGuess.Topic("Animals", "an animal", listOf("kitten"))
private fun kiteSample(guessed: String = "", word: String = "kitten", given: String = "") = KiteGuessState(word, 0, guessed = guessed, given = given, string = 7, level = 4)

private fun DrawScope.kiteMini(m: TextMeasurer, s: KiteGuessState, l: KiteLook, scale: Float = .9f) {
    val w = min(size.width * scale, size.height * scale * 1.15f); val h = w / 1.15f
    translate((size.width - w) / 2, (size.height - h) / 2) { val sp = KiteSpace(Size(w, h)); drawKiteBoard(PuzzleInk(m), m, sp, s, kittenTopic, l) }
}

internal val KiteGuessCover: DrawScope.(TextMeasurer) -> Unit = { m -> kiteMini(m, kiteSample("ketnas"), KiteLook(2.2f, rise = .3f), .86f) }

internal val KiteGuessGuide = listOf(
    GuidePage("Guess a letter", "Tap a letter. If it is in the word, it shows in every place it stands.", 3.6f) { t, m ->
        val got = if (t > 1.2f) "t" else ""; kiteMini(m, kiteSample(got, given = "k"), KiteLook(t, flipLetter = 't', flip = smooth(t, 1.2f, 1.6f).let { if (t > 1.2f) it else 1f }))
    },
    GuidePage("Mind the string", "A letter that is not in the word lets out string, and a bow flies off. Find the word before it runs out.", 4.0f) { t, m ->
        val missed = t > 1.0f; val s = kiteSample(if (missed) "tes" else "te", given = "k")
        kiteMini(m, s, KiteLook(t, rise = if (missed) 1f / 7 * smooth(t, 1f, 2f) + 1f / 7 else 1f / 7, bow = if (missed) ((t - 1f) / 1.3f).coerceIn(0f, 1f) else 1f, bowFrom = 6, tug = if (missed) (1f - smooth(t, 1f, 1.6f)) else 0f))
    },
    GuidePage("Read the sign", "The sign says the topic. Stuck? Hint shows one letter, only when you ask.", 3.6f) { t, m ->
        kiteMini(m, kiteSample("tn", given = "ki"), KiteLook(t, intro = (sin(t * 2f) + 1f) / 2f * .9f + .1f))
    },
    GuidePage("Play with a friend", "Two players take turns: one types a secret word, the other guesses it. Endless keeps the words coming.", 4f) { t, m ->
        kiteMini(m, kiteSample("kitens"), KiteLook(t, joy = (t / 2f).coerceIn(0f, 1f)))
        val r = size.minDimension * .11f
        for (who in 0..1) { val c = Offset(size.width * (.2f + .6f * who), size.height * .82f); drawCircle(Color.Black.copy(alpha = .2f), r * 1.05f, c + Offset(0f, r * .12f)); drawFace(who, c, r, if ((t * .5f).toInt() % 2 == who) Mood.HAPPY else Mood.CALM) }
    }
)
