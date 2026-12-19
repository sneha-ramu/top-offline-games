package com.topgames.ui.games

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Flag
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
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.FoleyEffect
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

private class LudoSpace(val side: Float) {
    val edge = side * .034f; val cell = (side - edge * 2) / 15
    fun at(x: Float, y: Float) = Offset(edge + x * cell, edge + y * cell)
    fun mid(c: Pair<Int, Int>) = at(c.first + .5f, c.second + .5f)
    /** The four corners of the yards, as squares from the upper left. */
    fun yard(seat: Int) = listOf(0 to 9, 0 to 0, 9 to 0, 9 to 9)[seat]
    fun bed(seat: Int, pawn: Int): Offset { val (x, y) = yard(seat); return at(x + 3f + (if (pawn % 2 == 0) -.95f else .95f), y + 3f + (if (pawn < 2) -.95f else .95f)) }
    fun home(seat: Int, i: Int): Offset { val m = at(7.5f, 7.5f); val out = listOf(Offset(0f, 1f), Offset(-1f, 0f), Offset(0f, -1f), Offset(1f, 0f))[seat]; val side = Offset(-out.y, out.x); return m + out * (cell * .98f) + side * ((i - 1.5f) * cell * .46f) }
    fun place(seat: Int, pawn: Int, at: Int) = if (at < 0) bed(seat, pawn) else if (at == Ludo.HOME) home(seat, pawn) else mid(Ludo.cell(seat, at))
}

/** A move on its way: the state it left, the steps, and then the ones sent back. */
private class LudoShow(val before: LudoState, val step: LudoStep) { val path = if (step.from < 0) listOf(-1, 0) else (step.from..step.to).toList() }

@Composable
internal fun LudoGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) { val mode = boardMode(game.id, state); key(mode) { LudoTable(game, state, store, mode) } }

@Composable
private fun LudoTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val session = state.gameSessionKey; val friends = mode == BoardMode.FRIENDS; val endless = mode == BoardMode.ENDLESS; val slot = mode.slot(game.id)
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<LudoState>(store, slot, session) { it.friend == friends && it.endless == endless && (mode != BoardMode.LEVELS || it.level == level) }
    var now by remember(session) { mutableStateOf(saved ?: Ludo.new(level, Random.nextInt(1, 1_000_000), if (friends) listOf(1, 0, 1, 0) else if (endless) listOf(1, 2, 2, 2) else Ludo.rivals(level), true, endless, friends)) }
    var closed by remember(session) { mutableStateOf(false) }; var asking by remember(session) { mutableStateOf(friends && saved == null) }; var quick by remember(session) { mutableStateOf(now.quick) }
    AutoSaveGame(store, slot, session, inProgress = !closed && !(asking && now.turns == 0)) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val word = remember(session) { RaceWord() }
    val dice = rememberDice(1, session); LaunchedEffect(session) { if (now.die > 0) dice.show(listOf(now.die)) }
    var busy by remember(session) { mutableStateOf(false) }; var show by remember(session) { mutableStateOf<LudoShow?>(null) }
    val run = remember(session) { Animatable(0f) }; val back = remember(session) { Animatable(0f) }; var news by remember(session) { mutableStateOf<String?>(null) }; var ready by remember(session) { mutableStateOf(now.winner >= 0) }
    var cell by remember { mutableStateOf(40f) }; var spaceNow by remember { mutableStateOf<LudoSpace?>(null) }
    val seat = now.turn; val person = now.seats[seat] == 1; val choices = remember(now) { Ludo.choices(now) }; val strength = if (endless) now.strength else level
    fun name(s: Int) = if (!friends && now.seats[s] == 1) "You" else RaceNames[s]
    val canThrow = person && now.die == 0 && now.winner < 0 && !busy && !asking; val canPick = person && now.die > 0 && choices.size > 1 && !busy && now.winner < 0 && !asking

    // A new deal makes the old one's animations that are still running harmless: they may finish, but no longer change anything.
    val round = remember(session) { intArrayOf(0) }
    fun start(next: LudoState) { round[0]++; now = next; show = null; busy = false; ready = false; asking = false; news = null }
    fun throwDie() {
        if (busy || asking || closed || now.die != 0 || now.winner >= 0) return
        busy = true; news = null; val slow = now.seats[now.turn] == 1; now = Ludo.roll(now); val r = round[0]
        scope.launch { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); store.playEffect(FoleyEffect.DICE_ROLL); dice.throwTo(listOf(now.die), if (slow) 720 else 520); if (r == round[0]) busy = false }
    }
    fun move(pawn: Int, keep: Boolean) {
        if (busy || asking || closed || !Ludo.canMove(now, pawn)) return
        val sh = LudoShow(now, Ludo.move(now, pawn, keep)); val st = sh.step; val quickly = now.seats[now.turn] == 2; busy = true; news = null; show = sh; now = st.state; val r = round[0]
        scope.launch {
            run.snapTo(0f); back.snapTo(0f)
            for (i in 1 until sh.path.size) { run.animateTo(i.toFloat(), tween(if (st.from < 0) 340 else if (quickly) 110 else 140, easing = LinearEasing)); store.playClip("pawn_hop_${1 + i % 2}.wav", i, .8f); if (!quickly) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            val sp = spaceNow; val spot = sp?.place(st.seat, st.pawn, st.to)
            if (st.hit.isNotEmpty()) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress); store.playClip("board_take.wav"); if (spot != null) { sparks.burst(spot, RaceColors[st.hit[0].first], cell, 12); scope.launch { word.say("Caught!", spot - Offset(0f, cell * 1.5f)) } }
                back.animateTo(1f, tween(520, easing = FastOutSlowInEasing)); store.playClip("pawn_hop_1.wav", -3)
            }
            if (st.to == Ludo.HOME) { store.playClip("pawn_home.wav"); if (spot != null) sparks.burst(spot, RaceColors[st.seat], cell, 18, 1.3f) }
            if (r != round[0]) return@launch
            show = null; news = if (st.again) "Go again" else null; busy = false
        }
    }
    // One thing happens at a time: throw, look for a move, go, next player. Everything is decided in the state before it is shown.
    LaunchedEffect(now, busy, asking) {
        if (busy || asking || closed || now.winner >= 0) return@LaunchedEffect
        if (now.die == 0) { if (!person) { delay(if (now.sixes > 0 || now.tries > 0) 260 else 420); throwDie() }; return@LaunchedEffect }
        if (Ludo.tooManySixes(now)) { news = "3 sixes"; store.playClip("board_slide.wav", 0, .5f); delay(1100); news = null; now = Ludo.pass(now); return@LaunchedEffect }
        if (choices.isEmpty()) { val next = Ludo.pass(now); news = if (now.pawns[seat].all { it < 0 }) "Need a 6" else "No move"; delay(if (person) 800 else 480); news = null; now = next; return@LaunchedEffect }
        if (!person) { delay(220); move(Ludo.think(now, strength), false) } else if (choices.size == 1) { delay(260); move(choices[0], false) }
    }
    LaunchedEffect(now.winner, busy) {
        if (now.winner < 0 || busy) { if (now.winner < 0) ready = false; return@LaunchedEffect }
        if (ready) return@LaunchedEffect
        spaceNow?.let { sp -> repeat(4) { sparks.burst(sp.at(7.5f, 7.5f), RaceColors[it], cell, 16, 1.7f) } }; delay(1100)
        if (mode != BoardMode.LEVELS) { if (endless && now.seats[now.winner] == 1) store.updateVaultBestScore(game, Ludo.score(now)); ready = true; return@LaunchedEffect }
        closed = true
        if (now.winner == 0) store.recordVaultWin(game, Ludo.score(now), "You are home first!", Ludo.stars(now)) else store.recordVaultLoss(game, "${RaceNames[now.winner]} is home first", "So close. The next race can be yours.")
    }

    val waitingForSix = now.pawns[seat].all { it < 0 }
    val card: @Composable (Modifier, Int) -> Unit = { m, s ->
        val bot = now.seats[s] == 2; val turn = s == seat && now.winner < 0
        val line = when { now.winner == s -> "Home first"; now.winner >= 0 -> "Nice try"; turn && news != null -> news!!; turn && bot -> "Playing"; turn && busy -> if (show == null) "Rolling" else "Moving"
            turn && now.die == 0 && waitingForSix -> "Roll a 6"
            turn && now.die == 0 -> if (now.sixes > 0) "Roll again" else "Your turn"
            turn && choices.size > 1 -> "Tap a pawn"
            turn -> "Moving"; else -> "Waiting" }
        SeatCard(m, raceFace(s, now.seats[s]), name(s), line, turn, if (now.winner == s) Mood.HAPPY else if (turn && news == "Go again") Mood.HAPPY else Mood.CALM, false, swatch = { drawCircle(Color.White, size.width / 2); drawCircle(RaceColors[s], size.width * .42f); drawRaceSign(s, center, size.width * .20f, Color.White) }, face = 40.dp) {
            val need = Ludo.need(now.quick); val home = now.pawns[s].count { it == Ludo.HOME }.coerceAtMost(need)
            Canvas(Modifier.size(if (need == 2) 10.dp else 22.dp, 22.dp).semantics { contentDescription = "$home of $need home" }) { for (i in 0 until need) { val p = Offset(size.width * (if (need == 2) .5f else .25f + .5f * (i % 2)), size.height * (.25f + .5f * (if (need == 2) i else i / 2))); drawCircle(Look.InkSoft.copy(alpha = .35f), 4.dp.toPx(), p); if (i < home) drawCircle(RaceColors[s], 4.dp.toPx(), p) } }
        }
    }
    BoardTable(
        above = { m, _ -> if (now.seats[1] > 0 || now.seats[2] > 0) RaceCards(m, true, now.seats, card) }, below = { m, _ -> if (now.seats[0] > 0 || now.seats[3] > 0) RaceCards(m, false, now.seats, card) }, side = 330.dp,
        tools = { m, wide ->
            val undo: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.AutoMirrored.Rounded.Undo, "Undo", ready = now.back != null && !busy && !closed && now.winner < 0 && person) { now = Ludo.undo(now); news = null; dice.show(listOf(now.die.coerceAtLeast(1))); store.playClip("board_slide.wav") } }
            val die: @Composable (Modifier) -> Unit = { DieTile(it, dice, RaceColors[seat], canThrow, if (canThrow && waitingForSix) "Throw the die. Only a six brings a pawn out." else if (canThrow) "Throw the die" else "Die shows ${dice.faces[0]}") { throwDie() } }
            val who: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) { if (friends) ToolTile(it, Icons.Rounded.Flag, "Levels") { store.playTap(); store.setFriends(game.id, false) } else ToolTile(it, Icons.Rounded.Group, "Players") { store.playTap(); store.setFriends(game.id, true) } } else Spacer(it) }
            val more: @Composable (Modifier) -> Unit = { if (friends) ToolTile(it, Icons.Rounded.Group, "New") { store.playTap(); asking = true } else if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless) else Spacer(it) }
            if (wide) Column(m, verticalArrangement = Arrangement.spacedBy(10.dp)) { die(Modifier.fillMaxWidth()); Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { undo(Modifier.weight(1f)); who(Modifier.weight(1f)); more(Modifier.weight(1f)) } }
            else Row(m, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { undo(Modifier.weight(1f)); die(Modifier.weight(1.45f)); who(Modifier.weight(1f)); more(Modifier.weight(1f)) }
        }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val side = constraints.maxWidth; val density = LocalDensity.current; val sp = remember(side) { LudoSpace(side.toFloat()) }; SideEffect { cell = sp.cell; spaceNow = sp }
            val art = remember(side) { boardPicture(side, side, density) { drawLudoBoard(sp) } }; val set = remember(side) { RacePictures.of(sp.cell, density) }; val pulse = rememberPulse(canPick)
            val picks by rememberUpdatedState(if (canPick) choices else emptyList()); val live by rememberUpdatedState(now); val go by rememberUpdatedState({ pawn: Int, keep: Boolean -> move(pawn, keep) }); val toss by rememberUpdatedState({ if (canThrow) throwDie() })
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Ludo board. " + now.seats.indices.filter { now.seats[it] > 0 }.joinToString(" ") { s -> "${RaceNames[s]}: ${now.pawns[s].count { it == Ludo.HOME }} home, ${now.pawns[s].count { it in 0..55 }} on the way." } }
                .pointerInput(session, sp) { awaitEachGesture {
                    val down = awaitFirstDown(); down.consume()
                    if (picks.isEmpty()) {
                        val (x, y) = sp.yard(live.turn)
                        val inYard = Rect(sp.at(x.toFloat(), y.toFloat()), sp.at(x + 6f, y + 6f))
                        if ((down.position - sp.at(7.5f, 7.5f)).getDistance() < sp.cell * 1.8f ||
                            (live.pawns[live.turn].all { it < 0 } && inYard.contains(down.position))) toss()
                        return@awaitEachGesture
                    }
                    // Any pawn on the same place is the same choice; the nearest one that can move is meant.
                    val hit = live.pawns[live.turn].indices.filter { p -> picks.any { live.pawns[live.turn][it] == live.pawns[live.turn][p] } }.minByOrNull { (sp.place(live.turn, it, live.pawns[live.turn][it]) - Offset(0f, sp.cell * .2f) - down.position).getDistance() } ?: return@awaitEachGesture
                    if ((sp.place(live.turn, hit, live.pawns[live.turn][hit]) - Offset(0f, sp.cell * .2f) - down.position).getDistance() < maxOf(sp.cell * 1.5f, 30.dp.toPx())) go(hit, true) else store.playClip("board_slide.wav", 0, .3f)
                } }) {
                val c = sp.cell; drawBoardShadow(Rect(0f, 0f, size.width, size.height), sp.edge * 1.4f, sp.edge * 1.3f); drawImage(art)
                if (now.winner < 0) { val (x, y) = sp.yard(seat); val o = sp.at(x + .12f, y + .12f); drawRoundRect(Color(0xFFFFF1B8), o, Size(c * 5.76f, c * 5.76f), CornerRadius(c * .9f), style = Stroke(c * .16f)) }
                val sh = show; val here = sh?.before ?: now
                if (canPick) for (p in choices) { val at = now.pawns[seat][p]; val to = if (at < 0) 0 else at + now.die; val t = sp.place(seat, p, to); val r = c * (.36f + .06f * pulse()); drawCircle(Color.White, r, t, alpha = .55f); drawCircle(RaceColors[seat], r, t, alpha = .30f); drawCircle(Color.White, r, t, style = Stroke(c * .17f)); drawCircle(RaceColors[seat], r, t, style = Stroke(c * .10f)) }
                class Stand(val seat: Int, val pawn: Int, val at: Offset, val k: Float, val glow: Boolean)
                val stands = ArrayList<Stand>()
                for (s in 0..3) for (p in here.pawns[s].indices) {
                    if (sh != null && ((s == sh.step.seat && p == sh.step.pawn) || (s to p) in sh.step.hit)) continue
                    val at = here.pawns[s][p]; val can = canPick && choices.any { now.pawns[seat][it] == at } && s == seat
                    if (at < 0) { stands += Stand(s, p, sp.bed(s, p), 1.12f, can); continue }
                    if (at == Ludo.HOME) { stands += Stand(s, p, sp.home(s, p), .78f, false); continue }
                    val spot = Ludo.cell(s, at); val mates = (0..3).flatMap { o -> here.pawns[o].indices.filter { here.pawns[o][it] in 0..55 && Ludo.cell(o, here.pawns[o][it]) == spot && !(sh != null && o == sh.step.seat && it == sh.step.pawn) }.map { o to it } }
                    val (off, k) = raceCrowd(mates.indexOf(s to p), mates.size, c); stands += Stand(s, p, sp.mid(spot) + off, k, can)
                }
                with(set) {
                    for (z in stands.sortedBy { it.at.y }) {
                        if (z.glow) { val q = pulse(); val f = z.at + Offset(0f, c * .20f * z.k); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF3C0), Color(0xFFFFD23F).copy(alpha = .8f), Color.Transparent), f, c * (.74f + .12f * q)), c * (.74f + .12f * q), f) }
                        pawn(z.seat, z.at, z.k, if (z.glow) .16f * pulse() else 0f)
                    }
                    if (sh != null) {
                        for ((s, p) in sh.step.hit) { val from = sp.place(s, p, here.pawns[s][p]); val k = back.value; if (k <= 0f) pawn(s, from) else pawn(s, boardGlide(from, sp.bed(s, p), k), 1f + .12f * k, liftAt(k) * 1.6f) }
                        val pts = sh.path.map { sp.place(sh.step.seat, sh.step.pawn, it) }; val (at, h) = hopAt(pts, run.value); pawn(sh.step.seat, at, if (sh.step.from < 0 && run.value < .5f) 1.12f else 1.06f, h * (if (sh.step.from < 0) 1.2f else .62f), 1f, (1 - h * 3f).coerceIn(0f, 1f) * .5f)
                    }
                }
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); RaceWordLayer(word, Modifier.fillMaxSize())
            val w = now.winner
            RoundCard(ready && w >= 0 && !closed, if (w >= 0) raceFace(w, now.seats[w]) else 0, Mood.HAPPY, if (w >= 0 && !friends && now.seats[w] == 1) "You win!" else "${RaceNames[w.coerceAtLeast(0)]} wins!", "Rounds won:\n" + raceWins(now.seats, now.wins, ::name), null, "" to "") {
                store.playTap(); val up = if (w >= 0 && now.seats[w] == 1) 2 else -1; start(Ludo.new(level, Random.nextInt(1, 1_000_000), now.seats, now.quick, endless, friends, now.wins, (now.strength + up).coerceAtLeast(1)))
            }
        }
    }
    if (asking) PlayersCard("Who is playing?", now.seats, {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Look.CreamDeep).padding(4.dp)) { for ((on, words) in listOf(true to "Quick", false to "Classic")) Column(Modifier.weight(1f).clip(RoundedCornerShape(13.dp)).background(if (quick == on) Look.Plum else Color.Transparent).clickable { quick = on }.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(words, fontSize = 14.sp, fontWeight = FontWeight.Black, color = if (quick == on) Color.White else Look.Ink); Text(if (on) "Two pawns home" else "All four home", fontSize = 13.sp, color = if (quick == on) Color.White.copy(alpha = .85f) else Look.InkSoft)
        } }
    }, if (now.turns > 0 || now.die > 0) ({ asking = false }) else null) { seats -> store.playTap(); start(Ludo.new(level, Random.nextInt(1, 1_000_000), seats, quick, endless = false, friend = true)) }
}

/** Lacquered cream board with inlaid squares, four yards and the home in the middle. */
private fun DrawScope.drawLudoBoard(sp: LudoSpace) {
    val c = sp.cell; val w = size.width; val whole = Rect(0f, 0f, w, w); val inner = whole.deflate(sp.edge)
    drawRect(Color(0xFF3A1D10), Offset(sp.edge / 2, sp.edge / 2), Size(w - sp.edge, w - sp.edge)); drawWood(inner, WoodTone(Color(0xFFFFF6E2), Color(0xFFF8E6C4), Color(0xFFD9B988)), 11)
    fun tile(x: Int, y: Int, col: Color) {
        val o = sp.at(x.toFloat(), y.toFloat()); val g = c * .035f; val s = Size(c - g * 2, c - g * 2); val r = CornerRadius(c * .16f)
        drawRoundRect(Color(0xFF6B3F22).copy(alpha = .40f), o + Offset(g, g * 1.9f), s, r); drawRoundRect(Brush.linearGradient(listOf(lerp(col, Color.White, .34f), col, lerp(col, Color(0xFF4A2340), .10f)), o, o + Offset(c, c)), o + Offset(g, g), s, r); drawRoundRect(Color.White.copy(alpha = .55f), o + Offset(g * 1.7f, g * 1.7f), Size(s.width - g * 1.4f, s.height - g * 1.4f), CornerRadius(c * .14f), style = Stroke(c * .022f))
    }
    for (s in 0..3) {
        val (x, y) = sp.yard(s); val col = RaceColors[s]; val g = c * .12f; val o = sp.at(x.toFloat(), y.toFloat()) + Offset(g, g); val z = Size(c * 6 - g * 2, c * 6 - g * 2)
        drawRoundRect(Color(0xFF3A1D10).copy(alpha = .45f), o + Offset(0f, c * .10f), z, CornerRadius(c * .9f)); drawRoundRect(Brush.linearGradient(listOf(lerp(col, Color.White, .30f), col, lerp(col, Color(0xFF2A1040), .28f)), o, o + Offset(z.width, z.height)), o, z, CornerRadius(c * .9f))
        drawRoundRect(Color.White.copy(alpha = .38f), o + Offset(c * .09f, c * .09f), Size(z.width - c * .18f, z.height - c * .18f), CornerRadius(c * .82f), style = Stroke(c * .05f))
        // A quiet pattern of the seat's sign in the yard's corners, and a cream dish for the pawns.
        for ((dx, dy) in listOf(.72f to .72f, 5.28f to .72f, .72f to 5.28f, 5.28f to 5.28f)) drawRaceSign(s, sp.at(x + dx, y + dy), c * .26f, Color.White, .80f)
        val m = sp.at(x + 3f, y + 3f); val r = c * 2.18f; drawCircle(Color.Black.copy(alpha = .20f), r, m + Offset(0f, c * .05f)); drawCircle(Brush.linearGradient(listOf(Color(0xFFF1DDB8), Color(0xFFFFF8E8)), m - Offset(r, r), m + Offset(r, r)), r, m); drawCircle(com.topgames.ui.SafeBrush.radialGradient(0f to Color.Transparent, .86f to Color.Transparent, 1f to Color(0xFF6B3F22).copy(alpha = .30f), center = m, radius = r), r, m)
        for (p in 0..3) { val b = sp.bed(s, p); drawCircle(lerp(col, Color(0xFF2A1040), .30f), c * .62f, b + Offset(0f, -c * .03f)); drawCircle(Brush.linearGradient(listOf(lerp(col, Color(0xFF2A1040), .18f), lerp(col, Color.White, .22f)), b - Offset(c * .5f, c * .5f), b + Offset(c * .5f, c * .5f)), c * .57f, b) }
    }
    val cream = Color(0xFFFFF4DC)
    for ((i, q) in Ludo.Ring.withIndex()) {
        val start = if (i % 13 == 0) i / 13 else -1; tile(q.first, q.second, if (start >= 0) RaceColors[start] else cream); val m = sp.mid(q)
        if (start >= 0) rotate(start * 90f, m) { val p = Path().apply { moveTo(m.x, m.y - c * .26f); lineTo(m.x + c * .24f, m.y + c * .04f); lineTo(m.x + c * .09f, m.y + c * .04f); lineTo(m.x + c * .09f, m.y + c * .24f); lineTo(m.x - c * .09f, m.y + c * .24f); lineTo(m.x - c * .09f, m.y + c * .04f); lineTo(m.x - c * .24f, m.y + c * .04f); close() }; drawPath(p, Color.White.copy(alpha = .92f)); drawPath(p, Color.White.copy(alpha = .92f), style = Stroke(c * .04f, join = StrokeJoin.Round)) }
        else if (i in Ludo.Safe) { for ((d, col) in listOf(c * .035f to Color(0xFF8A5512).copy(alpha = .45f), 0f to Color(0xFFF2B93B))) { val p = Path(); raceStar(p, m + Offset(d * .4f, d), c * .33f, 5, .5f); drawPath(p, col); drawPath(p, col, style = Stroke(c * .05f, join = StrokeJoin.Round)) }; val p = Path(); raceStar(p, m - Offset(c * .02f, c * .03f), c * .20f, 5, .5f); drawPath(p, Color(0xFFFFE08A)) }
    }
    for (s in 0..3) for (k in 51..55) { val (x, y) = Ludo.cell(s, k); tile(x, y, lerp(RaceColors[s], Color.White, .12f)) }
    // Home: four polished triangles and a golden star.
    val a = sp.at(6f, 6f); val b = sp.at(9f, 9f); val m = sp.at(7.5f, 7.5f); val tl = a; val tr = Offset(b.x, a.y); val br = b; val bl = Offset(a.x, b.y)
    drawRect(Color(0xFF3A1D10), a, Size(c * 3, c * 3))
    for ((s, pq) in listOf(0 to (bl to br), 1 to (tl to bl), 2 to (tr to tl), 3 to (br to tr))) { val (p, q) = pq; val t = Path().apply { moveTo(m.x, m.y); lineTo(p.x, p.y); lineTo(q.x, q.y); close() }; val col = RaceColors[s]; drawPath(t, Brush.linearGradient(listOf(lerp(col, Color.White, .26f), col, lerp(col, Color(0xFF2A1040), .22f)), a, b)); drawPath(t, Color.White.copy(alpha = .75f), style = Stroke(c * .045f, join = StrokeJoin.Round)) }
    drawCircle(Color.Black.copy(alpha = .22f), c * .48f, m + Offset(0f, c * .05f)); drawCircle(Brush.linearGradient(listOf(Color(0xFFFFF3C4), Color(0xFFF2B93B), Color(0xFFB97B1E)), m - Offset(c * .4f, c * .4f), m + Offset(c * .4f, c * .4f)), c * .46f, m); val st = Path(); raceStar(st, m, c * .30f, 5, .5f); drawPath(st, Color.White)
    drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = .16f), Color.Transparent, Color.Black.copy(alpha = .08f)), Offset.Zero, Offset(w, w)), inner.topLeft, inner.size)
    drawWoodFrame(whole, sp.edge, Woods.Cherry, sp.edge * 1.4f)
}

// ==================== COVER AND GUIDE ====================

internal val LudoCover: DrawScope.(TextMeasurer) -> Unit = {
    val u = minOf(size.width, size.height) * .86f; val c = u / 2.6f; val m = center + Offset(0f, u * .10f)
    for (s in 0..3) { val (x, y) = listOf(-1 to 1, -1 to -1, 1 to -1, 1 to 1)[s]; val z = c * .92f; val o = m + Offset(if (x < 0) -z * 1.06f else z * .06f, if (y < 0) -z * 1.06f else z * .06f); val col = RaceColors[s]; drawRoundRect(Color.Black.copy(alpha = .25f), o + Offset(0f, c * .06f), Size(z, z), CornerRadius(c * .20f)); drawRoundRect(Brush.linearGradient(listOf(lerp(col, Color.White, .32f), col, lerp(col, Color(0xFF2A1040), .25f)), o, o + Offset(z, z)), o, Size(z, z), CornerRadius(c * .20f)); drawRaceSign(s, o + Offset(z * .5f, z * .5f), z * .24f, Color.White, .85f) }
    with(RacePictures.of(c * .82f, this)) { pawn(0, m + Offset(-c * .72f, c * .30f)); pawn(2, m + Offset(c * .72f, -c * .34f)) }
    drawDie(m + Offset(c * .42f, c * .46f), c * .66f, restingDie(6, .42f))
}

private fun ease(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
/** The lower left part of the real board, drawn once for the guide and shown at any place and size. */
private object LudoSmall { private var map: ImageBitmap? = null; private var side = 0; fun of(d: DrawScope, s: Int): ImageBitmap { val m = map; if (m != null && side == s) return m; return boardPicture(s, s, d) { drawLudoBoard(LudoSpace(s.toFloat())) }.also { map = it; side = s } } }
/** Shows the board so that [focus] (in squares) is in the middle, [across] squares wide. */
private fun DrawScope.ludoView(focus: Offset, across: Float, draw: DrawScope.(LudoSpace, RacePawns, Offset) -> Unit) {
    val side = (size.width / across * 15 / .932f).toInt(); val sp = LudoSpace(side.toFloat()); val map = LudoSmall.of(this, side); val o = center - sp.at(focus.x, focus.y)
    clipRect { drawImage(map, o); draw(sp, RacePictures.of(sp.cell, this), o) }
}
internal val LudoGuide = listOf(
    GuidePage("Throw a six to start", "All four pawns start in the yard. Only a six brings one out and lets you throw again.", 3.8f) { t, _ ->
        ludoView(Offset(4.4f, 11.8f), 8.6f) { sp, set, o -> val k = ease(t, 1.5f, 2.0f); val roll = ease(t, .4f, 1.2f); val (p, h) = hopAt(listOf(sp.bed(0, 1), sp.mid(Ludo.cell(0, 0))), k); val d = sp.cell * 1.25f
            with(set) { for (i in listOf(0, 2, 3)) pawn(0, o + sp.bed(0, i), 1.12f); pawn(0, o + p, 1.08f, h * 1.2f) }
            val r = restingDie(6, .3f + (1 - roll) * 7f); drawDie(o + sp.at(7.9f, 9.4f) + Offset(0f, 0f), d, if (roll < 1f) DieLook(restingDie(1 + (t * 14).toInt() % 6, t * 9f).turn, (1 - roll) * kotlin.math.abs(kotlin.math.sin(t * 9f)) * .9f, Offset((1 - roll) * 1.4f, (1 - roll) * .8f)) else r) }
    },
    GuidePage("Catch the others", "Land on another colour and it goes back to its yard. One throw each; only a six throws again.", 3.8f) { t, _ ->
        ludoView(Offset(4.6f, 8.4f), 8.6f) { sp, set, o -> val k = ease(t, .6f, .85f) + ease(t, .85f, 1.1f) + ease(t, 1.1f, 1.35f); val b = ease(t, 1.5f, 2.1f); val path = listOf(5, 6, 7).let { listOf(4, 5, 6, 7) }.map { sp.mid(Ludo.cell(0, it)) }; val (p, h) = hopAt(path, k); val foe = path.last()
            with(set) { if (b <= 0f) pawn(1, o + foe) ; pawn(0, o + p, 1.08f, h * .62f); if (b > 0f) pawn(1, o + boardGlide(foe, sp.at(3f, 4.6f), b), 1f, liftAt(b) * 1.6f) } }
    },
    GuidePage("Stars are safe", "On a star or a start square nobody can catch you. Two pawns together make a wall that nobody can pass.", 4f) { t, _ ->
        ludoView(Offset(4.4f, 7.6f), 8.6f) { sp, set, o -> val glow = .5f + .5f * kotlin.math.sin(t * 5f); val s = o + sp.mid(Ludo.cell(0, 8)); drawCircle(Color(0xFFFFD23F), sp.cell * (.60f + .08f * glow), s, style = Stroke(sp.cell * .12f), alpha = .9f); val w = o + sp.mid(Ludo.cell(0, 14)); val k = ease(t, 1f, 1.4f) - ease(t, 1.6f, 1.9f)
            with(set) { pawn(0, s); for (i in 0..1) { val (d, z) = raceCrowd(i, 2, sp.cell); pawn(3, w + d, z) }; pawn(1, o + boardGlide(sp.mid(Ludo.cell(0, 12)), sp.mid(Ludo.cell(0, 13)), k * .7f), 1f, kotlin.math.abs(k - .5f).let { .5f - it } * .7f) } }
    },
    GuidePage("First home wins", "Go once round and up your own lane. The last throw must fit. Two pawns home win the quick game, four the classic one.", 3.8f) { t, _ ->
        ludoView(Offset(7.5f, 9.2f), 8.6f) { sp, set, o -> val n = 4; val k = (0 until n).sumOf { ease(t, .5f + it * .26f, .74f + it * .26f).toDouble() }.toFloat(); val path = (52..56).map { sp.place(0, 1, it) }; val (p, h) = hopAt(path, k); val done = ease(t, 1.6f, 2.0f)
            if (done > 0f) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF3C0), Color.Transparent), o + path.last(), sp.cell * 2f), sp.cell * 2f * done, o + path.last(), alpha = 1f - ease(t, 2f, 3f) * .6f)
            with(set) { pawn(0, o + sp.home(0, 2), .78f); pawn(0, o + p, 1.06f - .28f * ease(t, 1.3f, 1.6f), h * .62f); pawn(3, o + sp.mid(Ludo.cell(3, 40))) } }
    }
)
