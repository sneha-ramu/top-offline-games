package com.topgames.ui.games

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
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
import com.topgames.core.FoleyEffect
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun MahjongLiteGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val mode = boardMode(game.id, state)
    key(mode) { MjTable(game, state, store, mode) }
}

private val MjJade = Color(0xFF1E7A5A)
private val MjGold = Color(0xFFFFD36B)
private val MjInk = Color(0xFF1C2340)
private val MjRed = Color(0xFFD23A2E)
private val MjGreen = Color(0xFF1F8A4C)
private val MjBlue = Color(0xFF2257B0)
/** Mahjong's table: deep jade cloth in a dark lacquer rim. */
private val MjCloth = CroupierCloth(Color(0xFF2F9A76) to Color(0xFF0F4E3C), Color(0xFF1C6550) to Color(0xFF062A20), RimKind.LACQUER, Color(0xFF5A2A22) to Color(0xFF2A0F0A), Color(0xFF3A1A14) to Color(0xFF140604), Color(0xFFE9C46A), 64)
private val MjWindWords = listOf("East", "South", "West", "North")

/**
 * Where the tiles lie, seen by player [me] at the foot. Turn order runs anticlockwise: the next player sits on the right, the one after at the head,
 * the last on the left. Each pond of discards faces its owner round a square in the middle.
 */
private class MjPlan(val size: Size, d: Density, val me: Int) {
    val dp = d.density; val e = 8 * dp; val tw: Int; val th: Float; val handY: Float; val c: Offset; val box: Float; val sw: Float; val sh: Float; val back: Float
    /** The players at the sides keep their hand and called sets in one column along the rail, smaller when the table is short. */
    val sideK: Float
    init {
        val w = size.width; val h = size.height
        tw = minOf((w - 2 * e) / 15.2f, (h - 2 * e) / (CARD_RATIO * 7.6f), 62 * dp).toInt().coerceAtLeast(14); th = tw * CARD_RATIO
        handY = h - e - th
        back = .56f
        val side = e + th * back + 8 * dp
        val y0 = e + th * back + 6 * dp; val y1 = handY - 10 * dp
        val span = minOf(w - 2 * side, y1 - y0)
        sw = minOf(span / (6f + 2 * 3 * CARD_RATIO + .4f), tw * .95f); sh = sw * CARD_RATIO; box = sw * 6
        c = Offset(w / 2, (y0 + y1) / 2)
        sideK = minOf(back, (y1 - y0) / (16.5f * tw))
    }
    /** Middle of the tile [k] units along side player [p]'s column of [total] units. */
    fun sizeAt(p: Int) = if (side(p) == 2) back else sideK
    fun sideSpot(p: Int, k: Float, total: Float): Offset { val sk = sizeAt(p); val step = tw * sk; val half = th * sk / 2
        if (side(p) == 2) return Offset(c.x - step * 2 + total * step / 2 - (k + .5f) * step, e + half)
        return if (side(p) == 1) Offset(size.width - e - half, c.y - total * step / 2 + (k + .5f) * step) else Offset(e + half, c.y + total * step / 2 - (k + .5f) * step) }
    /** Seat [p] seen from [me]: 0 foot, 1 right, 2 head, 3 left. */
    fun side(p: Int) = (p - me + 4) % 4
    fun tilt(p: Int) = when (side(p)) { 0 -> 0f; 1 -> -90f; 2 -> 180f; else -> 90f }
    /** Middle of discard [i] of player [p]. */
    fun pond(p: Int, i: Int): Offset {
        val col = i % 6; val row = i / 6; val b = box / 2; val g = 3 * dp
        return when (side(p)) {
            0 -> Offset(c.x - b + (col + .5f) * sw, c.y + b + g + (row + .5f) * sh)
            1 -> Offset(c.x + b + g + (row + .5f) * sh, c.y + b - (col + .5f) * sw)
            2 -> Offset(c.x + b - (col + .5f) * sw, c.y - b - g - (row + .5f) * sh)
            else -> Offset(c.x - b - g - (row + .5f) * sh, c.y - b + (col + .5f) * sw)
        }
    }
    /** Middle of hidden tile [i] of [n] in another player's hand. */
    fun hidden(p: Int, i: Int, n: Int): Offset {
        val step = tw * back; val k = i - (n - 1) / 2f; val w = size.width; val half = th * back / 2
        return when (side(p)) { 1 -> Offset(w - e - half, c.y - k * step); 2 -> Offset(c.x + k * step - step * 2, e + half); else -> Offset(e + half, c.y + k * step) }
    }
    /** Middle of called tile [i] (counted over all melds) of player [p], at a size of [meld]. */
    val meld = .62f
    fun called(p: Int, i: Int): Offset {
        val step = tw * meld; val w = size.width; val half = th * meld / 2
        return when (side(p)) {
            0 -> Offset(w - e - step / 2 - i * step, handY + th - th * meld / 2)
            1 -> Offset(w - e - half, e + step / 2 + i * step)
            2 -> Offset(w - e - step / 2 - i * step, e + half)
            else -> Offset(e + half, size.height - e - th - 10 * dp - step / 2 - i * step)
        }
    }
    /** Left edges of your own tiles; the tile just drawn stands a little apart. */
    fun hand(n: Int, drawnApart: Boolean): List<Float> = List(n) { i -> e + i * (tw + 1 * dp) + if (drawnApart && i == n - 1) tw * .4f else 0f }
    fun corner(m: Offset) = Offset(m.x - tw / 2f, m.y - th / 2)
}

@Composable
private fun MjTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val endless = mode == BoardMode.ENDLESS; val two = mode == BoardMode.FRIENDS; val slot = mode.slot(game.id)
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<MjState>(store, slot, session) { s -> (if (two) s.people >= 2 else s.people == 1 && s.endless == endless && (endless || s.level == level)) && (s.step == MjStep.SETUP || s.hands.sumOf { it.size } + s.wall.size + s.pond.sumOf { it.size } - s.taken.size + s.melds.sumOf { m -> m.sumOf { it.tiles.size } } == 136) && (two || endless || s.step != MjStep.OVER) }
    var now by remember(session) { mutableStateOf(saved ?: Mahjong.new(level, endless, Random.nextLong(), if (two) 2 else 1)) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(96); val motion = remember(session) { CardMotion() }; val sparks = remember(session) { Sparks() }
    val words = remember(session) { Duel2pSay() }
    var plan by remember(session) { mutableStateOf<MjPlan?>(null) }
    var sel by remember(session) { mutableStateOf(-1) }; var riichiMode by remember(session) { mutableStateOf(false) }
    var hint by remember(session) { mutableStateOf<String?>(null) }
    var viewer by remember(session) { mutableStateOf(if (two) -1 else 0) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var call by remember(session) { mutableStateOf<Pair<Int, String>?>(null) }
    var dealing by remember(session) { mutableStateOf(false) }
    val faces = remember(level, endless) { val l = if (endless) 3 else level; listOf(l % 6, (l + 2) % 6, (l + 4) % 6) }
    val pulse = rememberInfiniteTransition().animateFloat(.35f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse))
    fun human(p: Int) = Mahjong.human(now, p)
    fun nameOf(p: Int) = if (human(p)) (if (now.people == 1) "You" else "Player ${p + 1}") else CasinoRivals[faces[(p - now.people).coerceIn(0, 2)]].name
    /** Who has to act now: the player on turn, or the first person still to answer a discard. */
    val actor = when (now.step) { MjStep.TURN -> now.turn; MjStep.CALL -> now.waiting.firstOrNull { human(it) }?.takeIf { now.waiting.none { w -> !human(w) } } ?: -1; else -> -1 }
    val me = if (two) (if (viewer >= 0) viewer else if (actor >= 0 && human(actor)) actor else 0) else 0
    val covered = two && actor >= 0 && human(actor) && viewer != actor
    val mineTurn = now.step == MjStep.TURN && now.turn == me && human(me) && !covered && !dealing
    val mineCall = now.step == MjStep.CALL && actor == me && human(me) && !covered && !dealing
    LaunchedEffect(motion) { motion.landed = { store.playClip("tile_set.wav", Random.nextInt(4), .45f) } }

    fun shout(p: Int, text: String) { val b = p to text; call = b; scope.launch { tablePause(1300); if (call === b) call = null }
        plan?.let { q -> val at = when (q.side(p)) { 0 -> Offset(q.c.x, q.handY - q.th * .8f); 1 -> Offset(q.size.width - q.th, q.c.y); 2 -> Offset(q.c.x, q.th * 1.2f); else -> Offset(q.th, q.c.y) }; words.say(text, at, MjGold, true); sparks.burst(at, MjGold, q.tw * .8f, 10, 1f) } }
    fun apply(next: MjState) {
        val before = now; now = next; hint = null
        if (next.step == MjStep.TURN && before.step == MjStep.CALL && next.turn != before.discarder && next.melds[next.turn].size > before.melds[next.turn].size) {
            val m = next.melds[next.turn].last(); shout(next.turn, when (m.kind) { MjMeldKind.CHI -> "Chi!"; MjMeldKind.PON -> "Pon!"; else -> "Kan!" }); store.playClip("slap_hit.wav", 1, .55f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        if (next.step == MjStep.TURN && before.step == MjStep.TURN && next.turn == before.turn && next.melds[next.turn].size > before.melds[next.turn].size) { shout(next.turn, "Kan!"); store.playClip("slap_hit.wav", 1, .55f) }
        if ((0 until 4).any { next.riichi[it] && !before.riichi[it] }) { val p = (0 until 4).first { next.riichi[it] && !before.riichi[it] }; shout(p, "Riichi!"); store.playClip("duel_claim.wav", 0, .5f); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
        if (next.pond.sumOf { it.size } > before.pond.sumOf { it.size }) store.playClip("domino_click_${1 + next.tick % 3}.wav", 0, .55f)
        if (next.result != null && before.result == null) {
            val r = next.result!!
            if (r.winner >= 0) { shout(r.winner, if (r.from < 0) "Tsumo!" else "Ron!"); store.playClip("chance_bonus.wav", 0, .6f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                plan?.let { q -> repeat(3) { i -> sparks.burst(q.c + Offset((i - 1) * q.box * .4f, 0f), listOf(MjGold, Color(0xFFFF8A7A), Color(0xFF8AE6B8))[i], q.tw * 1.2f, 16, 1.2f) } } }
            else store.playEffect(FoleyEffect.WOOD_THUD)
            viewer = if (two) -1 else 0
        }
        if (two && next.step == MjStep.TURN && before.step != MjStep.TURN || two && next.step == MjStep.TURN && next.turn != before.turn) viewer = -1
        if (next.step != MjStep.TURN) { sel = -1; riichiMode = false }
    }
    fun begin(people: Int? = null) {
        if (dealing) return; sel = -1; riichiMode = false
        scope.launch { store.playClip("dice_cup_shake.wav", 0, .5f); var s = now; if (people != null) s = s.copy(people = people)
            s = if (s.step == MjStep.ROUND) Mahjong.nextHand(s) else Mahjong.begin(s); viewer = if (two) -1 else 0; motion.clear(); now = s; dealing = true }
    }
    fun wrong(text: String) { store.playEffect(FoleyEffect.WOOD_THUD); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); plan?.let { words.say(text, Offset(it.c.x, it.handY - it.th * .7f), Color.White) } }

    // ----- What a person does -----
    fun tapTile(t: Int) {
        val s = now; if (!mineTurn) return
        if (sel != t) { sel = t; hint = null; store.playClip("tile_lift.wav", 0, .5f); return }
        if (s.riichi[me] && t != s.drawn) { wrong("In riichi you throw away each tile you draw"); return }
        if (riichiMode && t !in Mahjong.riichiTiles(s, me)) { wrong("Throwing that leaves your hand not ready"); return }
        motion.next = Flight(.08f); val next = Mahjong.discard(s, me, t, riichiMode) ?: return; sel = -1; riichiMode = false; apply(next)
    }
    fun answer(claim: MjClaim?) { if (!mineCall) return; store.playTap(); motion.next = Flight(.1f); apply(Mahjong.answer(now, me, claim)) }
    fun showHint() {
        val s = now; store.playTap()
        if (mineTurn) { if (Mahjong.canTsumo(s, me)) { hint = "tsumo"; return }; val t = MjBot.pick(s, me); sel = t; hint = if (t in Mahjong.riichiTiles(s, me)) "riichi" else "tile" }
        else if (mineCall) hint = MjBot.answer(s, me)?.call?.name ?: "pass"
    }

    LaunchedEffect(session, dealing) { if (!dealing) return@LaunchedEffect; repeat(6) { tablePause(110); store.playClip("domino_click_${1 + it % 3}.wav", 0, .4f) }; tablePause(700); dealing = false }
    // Computer players: their own turns, and their answers to a discard (before any person is asked).
    LaunchedEffect(session, now.tick, dealing) {
        val s = now; if (dealing) return@LaunchedEffect
        if (s.step == MjStep.TURN && !human(s.turn)) { tablePause(if (s.mustDiscard) 600 else 700); val n = withContext(Dispatchers.Default) { MjBot.turn(s, s.turn) }; if (now === s) { motion.next = Flight(.08f); apply(n) } }
        else if (s.step == MjStep.CALL) { val bot = s.waiting.firstOrNull { !human(it) } ?: return@LaunchedEffect; tablePause(260); val c = withContext(Dispatchers.Default) { MjBot.answer(s, bot) }; if (now === s) { motion.next = Flight(.1f); apply(Mahjong.answer(s, bot, c)) } }
        else if (s.step == MjStep.TURN && human(s.turn) && s.riichi[s.turn] && !Mahjong.canTsumo(s, s.turn) && Mahjong.ownKans(s, s.turn).isEmpty() && s.drawn >= 0) {
            // In riichi a tile that doesn't win is thrown away by itself.
            tablePause(800); if (now === s) { motion.next = Flight(.08f); apply(Mahjong.discard(s, s.turn, s.drawn)!!) }
        }
    }
    // The end of a game.
    LaunchedEffect(session, now.step, now.games) {
        val s = now; if (s.step != MjStep.OVER || finished) return@LaunchedEffect
        tablePause(2200); val top = Mahjong.place(s).first()
        if (human(top)) store.playEffect(FoleyEffect.SUGAR_WIN) else store.playEffect(FoleyEffect.CARD_SNAP)
        if (endless) store.updateVaultBestScore(game, s.tops[0])
        if (!endless && !two) { finished = true; val place = Mahjong.place(s).indexOf(0) + 1
            if (Mahjong.youWon(s)) store.recordVaultWin(game, s.scores[0].coerceAtLeast(0) / 100, "Level $level won!", Mahjong.stars(s))
            else store.recordVaultLoss(game, "You finished ${listOf("first", "second", "third", "fourth")[place - 1]}", "Aim for ${if (Mahjong.needPlace(level) == 1) "first place" else "the top two"}: call riichi when ready and watch the ponds.")
        }
    }

    CardRoom(
        top = { m, wide ->
            val s = now
            val title = when { s.step == MjStep.SETUP -> if (two) "Mahjong Lite · ${s.people} players" else if (endless) "Endless · four hands a game" else "Level $level · finish ${if (Mahjong.needPlace(level) == 1) "first" else "in the top two"}"
                else -> "${MjWindWords[0]} ${s.hand} · ${Mahjong.liveLeft(s)} tiles left" }
            SlimGoal(m, title, if (s.step == MjStep.SETUP) null else (s.hand - 1).toFloat() / s.hands4, if (s.step == MjStep.SETUP) emptyList() else listOf("points" to "${s.scores[me]}", "place" to "${Mahjong.place(s).indexOf(me) + 1}"), wide)
        },
        tools = { m, wide ->
            val hintTile: @Composable (Modifier) -> Unit = { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", ready = mineTurn || mineCall) { showHint() } }
            val showTile: @Composable (Modifier) -> Unit = { ToolTile(it, if (now.show) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, "Moves", active = now.show) { store.playTap(); now = now.copy(show = !now.show) } }
            val people: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) FriendsTool(it, store, game.id, mode, label = "Friends", ready = !dealing) }
            if (two) ToolGrid(m, wide, hintTile, showTile, people)
            else ToolGrid(m, wide, hintTile, showTile, { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !dealing && (now.step == MjStep.SETUP || now.step == MjStep.OVER || now.hand <= 1 && now.pond.all { it.isEmpty() })) }, people)
        }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current
            val here = remember(area, density, me) { MjPlan(area, density, me) }
            val art = rememberCardArt(here.tw, CardPrint.CLASSIC, CardBack.FERN); val shown = remember(motion) { arrayOfNulls<Any>(5) }
            val hand = now.hands.getOrNull(me)?.let { h -> val d = now.drawn.takeIf { it in h && now.turn == me && now.step == MjStep.TURN }; (h - listOfNotNull(d).toSet()).sortedBy { it } + listOfNotNull(d) } ?: emptyList()
            val open = now.step == MjStep.ROUND || now.step == MjStep.OVER
            SideEffect {
                plan = here
                if (shown[0] !== now || shown[1] !== here || shown[2] != sel || shown[3] != covered || shown[4] != dealing) {
                    val f = motion.next ?: Flight(); motion.next = null
                    val places = mjPlaces(here, now, me, hand, sel, covered, open)
                    // A tile coming from the wall rises from the middle of the table.
                    for (p in places) if (!motion.has(p.card)) motion.put(p.card, here.corner(here.c), true, p.z)
                    motion.settle(places.map { if (f.bend != 0f) Placed(it.card, it.at, it.up, it.z, f.wait(it.card), f.bend, it.turnWait, it.tilt, it.dim, it.size) else it }, here.tw.toFloat(), jump = shown[1] != null && shown[1] !== here)
                    shown[0] = now; shown[1] = here; shown[2] = sel; shown[3] = covered; shown[4] = dealing
                }
            }
            val hidden = remember(now, me, covered, open) { val v = HashSet<Int>(); for (p in 0 until 4) if (now.hands.isNotEmpty() && (p != me || covered) && !(open && now.result?.winner == p)) v += now.hands[p]; v }
            val latest by rememberUpdatedState(now); val handNow by rememberUpdatedState(hand)
            CroupierFelt(MjCloth, Modifier.fillMaxSize(), print = { r -> mjEmblem(here.c, here.box * .42f, if (Look.dark) Color.White.copy(alpha = .05f) else Color(0xFF00281C).copy(alpha = .12f)) })
            MjSheen(Modifier.fillMaxSize())
            // A deal and a call can both transfer control without resizing the table.
            Box(Modifier.fillMaxSize().semantics { contentDescription = mjWords(now, me, hand, ::nameOf) }.pointerInput(here, session, me, mineTurn) {
                detectTapGestures { at -> val h = handNow; val xs = here.hand(h.size, latest.drawn in h && latest.turn == me)
                    val i = h.indices.firstOrNull { at.x >= xs[it] && at.x <= xs[it] + here.tw && at.y >= here.handY - 16 * here.dp && at.y <= here.handY + here.th }
                    if (i != null) tapTile(h[i]) else if (sel >= 0) sel = -1 }
            }) {
                Canvas(Modifier.fillMaxSize()) { mjCentre(here, now, me, ::nameOf, pulse.value, ink) }
                CardLayer(motion, art, Modifier.fillMaxSize(), { c -> if (c.id in hidden) art.own("mjback") { mjBack() } else art.own("mj${c.id / 4}") { mjFace(c.id / 4, ink) } }) { c, at ->
                    if (c.id == sel && mineTurn) drawCardGlow(art, at, .9f, if (hint != null) MjGold else Color.White)
                    else if (c.id == now.lastDiscard && now.step == MjStep.CALL) drawCardGlow(art, at, .55f * pulse.value + .2f, Color(0xFFFFB0A0))
                }
                Canvas(Modifier.fillMaxSize()) {
                    for (p in 0 until 4) if (p != me) mjSeat(here, now, p, nameOf(p), faces, pulse.value, ink)
                    mjStatus(here, now, me, mineTurn, mineCall, riichiMode, covered, actor, ::nameOf, ink)
                }
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Duel2pSayLayer(words, Modifier.fillMaxSize()); Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            // Choices that only exist now: win, kan, riichi on your turn; ron, kan, pon, chi or pass on a discard.
            val turnChoices = if (mineTurn) buildList { if (Mahjong.canTsumo(now, me)) add("Tsumo"); Mahjong.ownKans(now, me).forEach { add("Kan ${MjTiles.words(it)}") }; if (Mahjong.riichiTiles(now, me).isNotEmpty()) add(if (riichiMode) "Cancel riichi" else "Riichi") } else emptyList()
            val callChoices = if (mineCall) Mahjong.options(now, me) else emptyList()
            val bar = turnChoices.isNotEmpty() || callChoices.isNotEmpty()
            AnimatedVisibility(bar, Modifier.align(Alignment.TopCenter).padding(top = with(density) { (here.handY - here.th * .62f - 54 * here.dp).coerceAtLeast(0f).toDp() }), enter = slideInVertically { it / 2 } + fadeIn(), exit = slideOutVertically { it / 2 } + fadeOut()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (t in turnChoices) LookButton(t, Modifier.widthIn(min = 96.dp), quiet = t.startsWith("Cancel"), height = 44.dp) {
                        when {
                            t == "Tsumo" -> { Mahjong.tsumo(now, me)?.let { apply(it) } }
                            t.startsWith("Kan") -> { val k = Mahjong.ownKans(now, me).first { "Kan ${MjTiles.words(it)}" == t }; motion.next = Flight(.1f); Mahjong.ownKan(now, me, k)?.let { apply(it) } }
                            else -> { riichiMode = !riichiMode; store.playTap(); if (riichiMode && sel !in Mahjong.riichiTiles(now, me)) sel = -1 }
                        }
                    }
                    for (o in callChoices) LookButton(when (o.call) { MjCall.RON -> "Ron"; MjCall.KAN -> "Kan"; MjCall.PON -> "Pon"; MjCall.CHI -> "Chi " + (o.tiles.map { it / 4 } + now.lastDiscard / 4).sorted().joinToString("-") { "${MjTiles.number(it)}" } }, Modifier.widthIn(min = 80.dp), height = 44.dp) { answer(o) }
                    if (callChoices.isNotEmpty()) LookButton("Pass", Modifier.widthIn(min = 80.dp), quiet = true, height = 44.dp) { answer(null) }
                }
            }
            AnimatedVisibility(now.step == MjStep.SETUP && !dealing, Modifier.align(Alignment.Center), enter = scaleIn(spring(.65f, 380f), .8f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) {
                MjSeats(now, two, endless, level) { people -> begin(people) }
            }
            AnimatedVisibility(open && !dealing && cheer == null, Modifier.align(Alignment.Center), enter = scaleIn(spring(.65f, 380f), .8f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) {
                MjResultPanel(now, ::nameOf, art, ink, endless || two) { if (now.step == MjStep.OVER) { now = now.copy(step = MjStep.SETUP) } else begin() }
            }
            if (two) Duel2pCover(covered && !dealing, actor.coerceAtLeast(0) % 2, if (now.step == MjStep.CALL) "${nameOf(actor)}: a call?" else "Pass to ${nameOf(actor)}",
                if (now.step == MjStep.CALL) "${nameOf(now.discarder)} threw a tile that ${nameOf(actor)} could take. Only they should look." else "Only ${nameOf(actor)} should look. Their tiles stay hidden until they are ready.", "Show my tiles") { viewer = actor; sel = -1; hint = null; store.playTap() }
        }
    }
}

@Composable
private fun MjSheen(modifier: Modifier) {
    val t = rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(18000, easing = LinearEasing)))
    Canvas(modifier) { val a = t.value * 2 * PI.toFloat(); val c = Offset(size.width * (.5f + .3f * cos(a)), size.height * (.45f + .2f * sin(a * 2))); val r = size.maxDimension * .5f
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = if (Look.dark) .04f else .08f), Color.Transparent), c, r), r, c) }
}

private fun mjPlaces(p: MjPlan, s: MjState, me: Int, hand: List<Int>, sel: Int, covered: Boolean, open: Boolean): List<Placed> = buildList {
    if (s.step == MjStep.SETUP || s.hands.isEmpty()) return@buildList
    // Ponds: each discard faces its owner; a riichi tile lies sideways.
    for (q in 0 until 4) { var i = 0; s.pond[q].forEachIndexed { k, t -> if (t in s.taken) return@forEachIndexed; val side = k == s.riichiAt[q]
        add(Placed(Card(t), p.corner(p.pond(q, i)), true, 100 + q * 40 + i, tilt = p.tilt(q) + if (side) 90f else 0f, size = p.sw / p.tw)); i++ } }
    // Called sets; the players at the sides keep hand and sets in one column.
    for (q in 0 until 4) { if (q != me) continue; var i = 0; s.melds[q].forEach { m -> m.tiles.forEach { t -> add(Placed(Card(t), p.corner(p.called(q, i)), true, 300 + q * 20 + i, tilt = p.tilt(q), size = p.meld)); i++ }; i++ } }
    // Other hands, standing; shown face up when the hand is over.
    for (q in 0 until 4) if (q != me) { val h = s.hands[q].sortedBy { it }
        if (p.side(q) != 0) { val total = mjSideUnits(s, q); var k = 0f
            h.forEachIndexed { i, t -> add(Placed(Card(t), p.corner(p.sideSpot(q, k, total)), true, 500 + q * 20 + i, tilt = p.tilt(q), size = p.sizeAt(q))); k += 1f }
            if (s.melds[q].isNotEmpty()) k += .5f
            var j = 0; s.melds[q].forEach { m -> m.tiles.forEach { t -> add(Placed(Card(t), p.corner(p.sideSpot(q, k, total)), true, 300 + q * 20 + j, tilt = p.tilt(q), size = p.sizeAt(q))); k += 1f; j++ }; k += .5f } }
        else h.forEachIndexed { i, t -> add(Placed(Card(t), p.corner(p.hidden(q, i, h.size)), true, 500 + q * 20 + i, tilt = p.tilt(q), size = p.back)) } }
    // Your hand along the foot; the chosen tile rises.
    val xs = p.hand(hand.size, s.drawn in hand && s.turn == me && s.step == MjStep.TURN)
    hand.forEachIndexed { i, t -> add(Placed(Card(t), Offset(xs[i], p.handY - if (t == sel) 14 * p.dp else 0f), true, 800 + i)) }
}

/** How long a side player's column is, in tiles: the hand, then each called set with a small gap. */
private fun mjSideUnits(s: MjState, q: Int) = s.hands[q].size + s.melds[q].sumOf { it.tiles.size + .5 }.toFloat() + if (s.melds[q].isNotEmpty()) .5f else 0f

/** The square in the middle: each seat's wind and points on its side, the tiles left, riichi sticks. */
private fun DrawScope.mjCentre(p: MjPlan, s: MjState, me: Int, name: (Int) -> String, pulse: Float, ink: TextMeasurer) {
    if (s.step == MjStep.SETUP) return
    val b = p.box; val o = p.c - Offset(b / 2, b / 2); val dp = p.dp
    drawRoundRect(Color.Black.copy(alpha = .3f), o + Offset(0f, 3 * dp), Size(b, b), CornerRadius(12 * dp))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF26302E), Color(0xFF111816)), o.y, o.y + b), o, Size(b, b), CornerRadius(12 * dp))
    drawRoundRect(MjGold.copy(alpha = .55f), o + Offset(3 * dp, 3 * dp), Size(b - 6 * dp, b - 6 * dp), CornerRadius(10 * dp), style = Stroke(1.2f * dp))
    val big = TextStyle(Color.White, fontSize = (minOf(b * .11f, 22 * dp) / density).sp / fontScale, fontWeight = FontWeight.Black)
    val m = ink.measure("${MjWindWords[0]} ${s.hand}", big); drawText(m, topLeft = p.c - Offset(m.size.width / 2f, m.size.height * .95f))
    val left = ink.measure("${Mahjong.liveLeft(s)} left", big.copy(color = MjGold, fontSize = big.fontSize * .7f, fontWeight = FontWeight.Bold)); drawText(left, topLeft = p.c + Offset(-left.size.width / 2f, 2 * dp))
    if (s.sticks > 0) { val st = ink.measure("${s.sticks} × 1000", big.copy(color = Color.White, fontSize = big.fontSize * .55f)); drawRoundRect(Color.White, p.c + Offset(-b * .22f, left.size.height + 8 * dp), Size(b * .44f, 4 * dp), CornerRadius(2 * dp)); drawCircle(MjRed, 2.2f * dp, p.c + Offset(0f, left.size.height + 10 * dp)); drawText(st, topLeft = p.c + Offset(-st.size.width / 2f, left.size.height + 14 * dp)) }
    for (q in 0 until 4) {
        val side = p.side(q); val active = (s.step == MjStep.TURN && s.turn == q) || (s.step == MjStep.CALL && q in s.waiting)
        rotate(when (side) { 0 -> 0f; 1 -> -90f; 2 -> 180f; else -> 90f }, p.c) {
            val k = (b / (150 * dp)).coerceIn(.55f, 1f); val y = p.c.y + b / 2 - 15 * dp * k; val wind = MjWindWords[(q - s.dealer + 4) % 4].take(1)
            val wm = ink.measure(wind, TextStyle(if (q == s.dealer) MjRed else Color.White, fontSize = (14 * dp * k / density).sp / fontScale, fontWeight = FontWeight.Black))
            val sc = ink.measure("${s.scores[q]}", TextStyle(if (active) MjGold else Color.White.copy(alpha = .9f), fontSize = (13 * dp * k / density).sp / fontScale, fontWeight = FontWeight.Bold))
            val total = wm.size.width + 6 * dp + sc.size.width; val x = p.c.x - total / 2
            if (active) drawRoundRect(MjGold.copy(alpha = .25f + .25f * pulse), Offset(x - 6 * dp, y - sc.size.height / 2f - 2 * dp), Size(total + 12 * dp, sc.size.height + 4f * dp), CornerRadius(8 * dp))
            drawText(wm, topLeft = Offset(x, y - wm.size.height / 2f)); drawText(sc, topLeft = Offset(x + wm.size.width + 6 * dp, y - sc.size.height / 2f))
            if (s.riichi[q]) { drawRoundRect(Color.White, Offset(p.c.x - b * .3f, y - sc.size.height / 2f - 9 * dp), Size(b * .6f, 4 * dp), CornerRadius(2 * dp)); drawCircle(MjRed, 2 * dp, Offset(p.c.x, y - sc.size.height / 2f - 7 * dp)) }
        }
    }
}

/** A player's face and name by their side of the table. */
private fun DrawScope.mjSeat(p: MjPlan, s: MjState, q: Int, name: String, faces: List<Int>, pulse: Float, ink: TextMeasurer) {
    if (s.step == MjStep.SETUP) return
    val r = 17 * p.dp; val w = p.size.width; val side = p.side(q)
    val step = p.tw * p.back; val half = p.th * p.back / 2; val n = s.hands.getOrNull(q)?.size ?: 13; val units = if (s.hands.isEmpty()) 13f else mjSideUnits(s, q); val ss = p.tw * p.sideK
    val c = when (side) { 1 -> Offset(w - p.e - p.th * p.sideK - 10 * p.dp - r, p.c.y - units * ss / 2 + r); 2 -> Offset(p.c.x - step * 2 + units * step / 2 + r * 1.6f, p.e + half); else -> Offset(p.e + p.th * p.sideK + 10 * p.dp + r, p.c.y + units * ss / 2 - r - 14 * p.dp) }
    val active = s.step == MjStep.TURN && s.turn == q
    if (active) { drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(MjGold.copy(alpha = .5f * pulse), Color.Transparent), c, r * 2f), r * 2f, c); drawCircle(MjGold, r * 1.14f, c, style = Stroke(2.5f * p.dp)) }
    if (Mahjong.human(s, q)) drawFace(q, c, r, Mood.CALM) else drawRival(faces[(q - s.people).coerceIn(0, 2)], c, r, if (s.result?.winner == q) 1f else if (s.riichi[q]) .4f else 0f, if (active) pulse * .6f else 0f)
    val m = ink.measure(name, TextStyle(Color.White, fontSize = (12 * p.dp / density).sp / fontScale, fontWeight = FontWeight.Black))
    duel2pRimmed(m, Offset(c.x - m.size.width / 2f, c.y + r + 2 * p.dp), Color.White, Color(0xFF0A2018), 1.2f * p.dp)
}

private fun DrawScope.mjStatus(p: MjPlan, s: MjState, me: Int, turn: Boolean, call: Boolean, riichi: Boolean, covered: Boolean, actor: Int, name: (Int) -> String, ink: TextMeasurer) {
    if (s.step == MjStep.SETUP || s.step == MjStep.ROUND || s.step == MjStep.OVER || covered) return
    val line = when {
        call -> "${name(s.discarder)} threw the ${MjTiles.words(MjTiles.kind(s.lastDiscard))}"
        turn && riichi -> "Riichi: choose the tile to throw away"
        turn && s.riichi[me] -> "Riichi: wait for your winning tile"
        turn && s.mustDiscard -> "Throw away a tile"
        turn -> "Tap a tile, tap again to throw it away"
        s.step == MjStep.CALL -> "Waiting for a call…"
        else -> "${name(s.turn)} is thinking…"
    }
    parlourPill(line, Offset(p.c.x, p.handY - 14 * p.dp - p.th * .0f - 6 * p.dp), ink, if (turn || call) Look.Cream else Color(0xFF14322A), if (turn || call) Look.Ink else Color.White, 13f)
}

@Composable
private fun MjSeats(s: MjState, two: Boolean, endless: Boolean, level: Int, go: (Int?) -> Unit) {
    var n by remember { mutableStateOf(s.people.coerceAtLeast(2)) }
    val line = when { two -> "$n people pass one phone${if (n < 4) ", with ${4 - n} computer ${if (n == 3) "player" else "players"}" else ""}. Four hands, one dealt by each."
        endless -> "You and three computer players. Four hands a game."
        else -> "You and three computer players, four hands. Finish ${if (Mahjong.needPlace(level) == 1) "first" else "in the top two"}." }
    ParlourPanel("Mahjong Lite", line) {
        if (two) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (k in 2..4) LookChip("$k", n == k, Modifier.weight(1f)) { n = k } }
        LookButton("Deal", Modifier.fillMaxWidth(), height = 50.dp) { go(if (two) n else null) }
    }
}

@Composable
private fun MjResultPanel(s: MjState, name: (Int) -> String, art: CardArt, ink: TextMeasurer, again: Boolean, go: () -> Unit) {
    val r = s.result ?: MjResult()
    val title = when { s.step == MjStep.OVER -> "${name(Mahjong.place(s).first())} ${if (s.people == 1 && Mahjong.place(s).first() == 0) "come" else "comes"} first"; r.winner < 0 -> "A draw: the wall is empty"; else -> "${name(r.winner)} ${if (r.from < 0) "draws the winning tile" else "wins on ${name(r.from)}'s tile"}" }
    val line = if (r.winner >= 0) r.yaku.joinToString(" · ") { "${it.first} ${it.second}" } + " = ${r.han} han, ${r.points} points" else "Nobody won this hand."
    ParlourPanel(title, line, width = 340.dp) {
        if (r.winner >= 0 && r.hand.isNotEmpty()) Canvas(Modifier.fillMaxWidth().height(44.dp)) { val n = r.hand.size; val w = size.width / (n + .5f); val k = w / art.w
            (if (r.tile in r.hand) r.hand.filter { it != r.tile } + r.tile else r.hand).forEachIndexed { i, t -> drawCard(art, null, Offset(i * w + w / 2 - art.w / 2f + (if (i == n - 1 && t == r.tile) w * .5f else 0f), size.height / 2 - art.h / 2f), 1f, 0f, 0f, 0f, k, art.own("mj${t / 4}") { mjFace(t / 4, ink) }) } }
        ParlourScores(listOf("", "Change", "Points"), List(4) { q -> listOf(name(q), r.change.getOrElse(q) { 0 }.let { if (it > 0) "+$it" else "$it" }, "${s.scores[q]}") }, mark = if (s.people == 1) 0 else -1)
        if (s.step != MjStep.OVER || again) LookButton(if (s.step == MjStep.OVER) "New game" else "Next hand", Modifier.fillMaxWidth(), height = 50.dp, onClick = go)
    }
}

private fun mjWords(s: MjState, me: Int, hand: List<Int>, name: (Int) -> String) = buildString {
    append("Mahjong Lite. "); if (s.step == MjStep.SETUP) { append("Deal to begin."); return@buildString }
    append("Hand ${s.hand}, ${Mahjong.liveLeft(s)} tiles left. "); for (q in 0 until 4) append("${name(q)}: ${s.scores[q]} points${if (s.riichi[q]) ", in riichi" else ""}. ")
    append("Your tiles: ${hand.joinToString { MjTiles.words(it / 4) }}.")
}

// ==================== TILES ====================

/** The back of a tile: jade with an ivory edge. */
internal fun DrawScope.mjBack() {
    val w = size.width; val h = size.height; val r = CornerRadius(w * .14f)
    drawRoundRect(Color(0xFFF3EBD6), size = size, cornerRadius = r)
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFF3FB58A), MjJade, Color(0xFF0D4A34)), Offset.Zero, Offset(w, h)), Offset(w * .05f, w * .05f), Size(w * .9f, h - w * .16f), CornerRadius(w * .11f))
    drawRoundRect(Color.White.copy(alpha = .25f), Offset(w * .12f, w * .1f), Size(w * .76f, h * .08f), CornerRadius(w * .04f))
    mjKnot(Offset(w / 2, h * .47f), w * .22f, Color.White.copy(alpha = .22f))
}

private fun DrawScope.mjKnot(c: Offset, r: Float, col: Color) { rotate(45f, c) { drawRoundRect(col, c - Offset(r, r), Size(2 * r, 2 * r), CornerRadius(r * .3f), style = Stroke(r * .2f)) }; drawCircle(col, r * .35f, c) }

private fun DrawScope.mjText(ink: TextMeasurer, text: String, c: Offset, cap: Float, col: Color, weight: FontWeight = FontWeight.Black) {
    val m = ink.measure(text, TextStyle(col, fontSize = (cap / density).sp / fontScale, fontWeight = weight)); drawText(m, topLeft = c - Offset(m.size.width / 2f, m.size.height / 2f))
}

/** One tile face, drawn once per size: ivory with a jade back showing at the foot, the suit's pictures, and a small figure in the corner for beginners. */
internal fun DrawScope.mjFace(k: Int, ink: TextMeasurer) {
    val w = size.width; val h = size.height; val r = CornerRadius(w * .14f)
    drawRoundRect(MjJade, size = size, cornerRadius = r)
    val face = Size(w, h - w * .13f)
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFFFFFDF6), Color(0xFFF4ECD8), Color(0xFFE6DCC2)), Offset.Zero, Offset(w * .4f, face.height)), size = face, cornerRadius = r)
    drawRoundRect(Color.White.copy(alpha = .9f), Offset(w * .05f, w * .05f), Size(w * .9f, face.height - w * .1f), CornerRadius(w * .1f), style = Stroke(w * .025f))
    val c = Offset(w / 2, face.height * .54f); val u = w * .8f
    when {
        k < 9 -> { val n = k + 1; mjText(ink, "$n", Offset(w / 2, face.height * .36f), w * .62f, MjInk); mjChar(Offset(w / 2, face.height * .76f), w * .3f, MjRed) }
        k < 18 -> mjDots(k - 8, c, u, face.height)
        k < 27 -> mjBamboo(k - 17, c, u, face.height)
        k < 31 -> { mjText(ink, listOf("E", "S", "W", "N")[k - 27], c, w * .66f, MjInk); drawLine(MjRed.copy(alpha = .8f), Offset(w * .25f, face.height * .86f), Offset(w * .75f, face.height * .86f), w * .05f, StrokeCap.Round) }
        k == 31 -> { drawRoundRect(MjBlue, Offset(w * .2f, face.height * .2f), Size(w * .6f, face.height * .62f), CornerRadius(w * .06f), style = Stroke(w * .07f)); drawRoundRect(MjBlue.copy(alpha = .35f), Offset(w * .3f, face.height * .3f), Size(w * .4f, face.height * .42f), CornerRadius(w * .04f), style = Stroke(w * .03f)) }
        k == 32 -> mjLeaf(c, w * .36f, MjGreen)
        else -> { drawRoundRect(MjRed, Offset(w * .18f, face.height * .34f), Size(w * .64f, face.height * .32f), CornerRadius(w * .05f), style = Stroke(w * .085f)); drawLine(MjRed, Offset(w / 2, face.height * .16f), Offset(w / 2, face.height * .86f), w * .1f, StrokeCap.Round) }
    }
    // A small figure in the corner, so a beginner never has to count dots.
    val tag = when { k < 27 -> "${k % 9 + 1}"; k < 31 -> ""; else -> "" }
    if (tag.isNotEmpty() && k >= 9) mjText(ink, tag, Offset(w * .2f, face.height * .13f), w * .26f, if (k < 18) MjBlue else MjGreen, FontWeight.Bold)
}

/** A stylised character mark: three strokes and a hook, in seal red. */
private fun DrawScope.mjChar(c: Offset, s: Float, col: Color) {
    val t = s * .16f
    drawLine(col, c + Offset(-s * .7f, -s * .5f), c + Offset(s * .7f, -s * .5f), t, StrokeCap.Round)
    drawLine(col, c + Offset(-s * .5f, 0f), c + Offset(s * .5f, 0f), t, StrokeCap.Round)
    drawLine(col, c + Offset(0f, -s * .8f), c + Offset(0f, s * .6f), t, StrokeCap.Round)
    drawLine(col, c + Offset(-s * .7f, s * .45f), c + Offset(-s * .2f, s * .8f), t, StrokeCap.Round); drawLine(col, c + Offset(s * .7f, s * .45f), c + Offset(s * .2f, s * .8f), t, StrokeCap.Round)
}

private fun DrawScope.mjDot(c: Offset, r: Float, col: Color) {
    drawCircle(col, r, c); drawCircle(Color.White, r * .72f, c); drawCircle(col, r * .5f, c); drawCircle(Color.White.copy(alpha = .7f), r * .16f, c - Offset(r * .15f, r * .15f))
    for (i in 0 until 8) { val a = i * PI.toFloat() / 4; drawCircle(Color.White, r * .07f, c + Offset(cos(a), sin(a)) * (r * .86f)) }
}

private fun DrawScope.mjDots(n: Int, c: Offset, u: Float, fh: Float) {
    val cols = listOf(MjBlue, MjGreen, MjRed)
    val spots: List<Pair<Float, Float>> = when (n) {
        1 -> listOf(0f to 0f); 2 -> listOf(0f to -.6f, 0f to .6f); 3 -> listOf(-.5f to -.6f, 0f to 0f, .5f to .6f); 4 -> listOf(-.5f to -.5f, .5f to -.5f, -.5f to .5f, .5f to .5f)
        5 -> listOf(-.5f to -.6f, .5f to -.6f, 0f to 0f, -.5f to .6f, .5f to .6f); 6 -> listOf(-.5f to -.7f, .5f to -.7f, -.5f to 0f, .5f to 0f, -.5f to .7f, .5f to .7f)
        7 -> listOf(-.55f to -.8f, 0f to -.6f, .55f to -.4f, -.5f to .25f, .5f to .25f, -.5f to .8f, .5f to .8f); 8 -> listOf(-.5f to -.78f, .5f to -.78f, -.5f to -.26f, .5f to -.26f, -.5f to .26f, .5f to .26f, -.5f to .78f, .5f to .78f)
        else -> listOf(-.62f to -.72f, 0f to -.72f, .62f to -.72f, -.62f to 0f, 0f to 0f, .62f to 0f, -.62f to .72f, 0f to .72f, .62f to .72f)
    }
    val r = if (n == 1) u * .38f else if (n <= 4) u * .2f else u * .155f
    spots.forEachIndexed { i, (x, y) -> mjDot(c + Offset(x * u * .5f, y * fh * .36f), r, cols[(i + n) % 3]) }
}

private fun DrawScope.mjStick(c: Offset, len: Float, wid: Float, col: Color) {
    drawRoundRect(lerp(col, Color.Black, .25f), c - Offset(wid / 2, len / 2), Size(wid, len), CornerRadius(wid / 2))
    drawRoundRect(col, c - Offset(wid / 2 - wid * .12f, len / 2 - wid * .1f), Size(wid * .76f, len - wid * .2f), CornerRadius(wid / 2))
    drawLine(Color.White.copy(alpha = .8f), c + Offset(-wid * .38f, 0f), c + Offset(wid * .38f, 0f), wid * .16f); drawLine(Color.White.copy(alpha = .4f), c + Offset(-wid * .1f, -len * .35f), c + Offset(-wid * .1f, len * .35f), wid * .1f)
}

private fun DrawScope.mjBamboo(n: Int, c: Offset, u: Float, fh: Float) {
    if (n == 1) { // A peacock's tail: one big stick with a red crown.
        mjStick(c + Offset(0f, fh * .06f), fh * .5f, u * .22f, MjGreen); drawCircle(MjRed, u * .16f, c - Offset(0f, fh * .24f)); drawCircle(Color.White.copy(alpha = .6f), u * .05f, c - Offset(u * .04f, fh * .26f)); return
    }
    val rows = if (n <= 3) 1 else if (n <= 6) 2 else 3; val per = (n + rows - 1) / rows; val len = fh * (if (rows == 1) .5f else if (rows == 2) .3f else .21f)
    var left = n
    for (row in 0 until rows) { val k = minOf(per, left); left -= k
        val y = c.y + (row - (rows - 1) / 2f) * len * 1.08f
        for (i in 0 until k) { val x = c.x + (i - (k - 1) / 2f) * u * .28f; mjStick(Offset(x, y), len, u * .17f, if ((n == 5 || n == 7 || n == 9) && row == (rows - 1) / 2 && i == k / 2) MjRed else MjGreen) } }
}

private fun DrawScope.mjLeaf(c: Offset, s: Float, col: Color) {
    val p = Path().apply { moveTo(c.x, c.y + s); cubicTo(c.x - s * 1.1f, c.y + s * .2f, c.x - s * .5f, c.y - s * .9f, c.x, c.y - s); cubicTo(c.x + s * .5f, c.y - s * .9f, c.x + s * 1.1f, c.y + s * .2f, c.x, c.y + s); close() }
    drawPath(p, col); drawLine(Color.White.copy(alpha = .7f), c + Offset(0f, s * .85f), c - Offset(0f, s * .8f), s * .1f, StrokeCap.Round)
    for (i in -1..1) { drawLine(Color.White.copy(alpha = .5f), c + Offset(0f, i * s * .35f), c + Offset(-s * .45f, i * s * .35f - s * .25f), s * .07f, StrokeCap.Round); drawLine(Color.White.copy(alpha = .5f), c + Offset(0f, i * s * .35f), c + Offset(s * .45f, i * s * .35f - s * .25f), s * .07f, StrokeCap.Round) }
}

/** Four winds round a tile, woven into the cloth. */
private fun DrawScope.mjEmblem(c: Offset, r: Float, col: Color) {
    drawCircle(col, r, c, style = Stroke(r * .03f)); drawCircle(col, r * .9f, c, style = Stroke(r * .012f))
    for (i in 0 until 4) rotate(i * 90f, c) { drawPath(Path().apply { moveTo(c.x, c.y - r * .85f); lineTo(c.x + r * .12f, c.y - r * .2f); lineTo(c.x - r * .12f, c.y - r * .2f); close() }, col) }
}

// ==================== HOW TO PLAY ====================

private fun DrawScope.mjGuideCloth() { drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF2F9A76), Color(0xFF0F4E3C)), Offset(size.width * .4f, size.height * .3f), size.maxDimension * .8f), size = size, cornerRadius = CornerRadius(size.height * .08f)) }
private fun DrawScope.mjGuideTile(k: Int, at: Offset, w: Float, ink: TextMeasurer, lift: Float = 0f, tilt: Float = 0f) { val a = artFor(w, ink, CardPrint.CLASSIC, CardBack.FERN); drawCard(a, null, at, 1f, lift, tilt, picture = a.own("mj$k") { mjFace(k, ink) }) }
private fun DrawScope.mjGuideRow(kinds: List<Int>, x: Float, y: Float, w: Float, ink: TextMeasurer, gap: Float = 1.06f) = kinds.forEachIndexed { i, k -> mjGuideTile(k, Offset(x + i * w * gap, y), w, ink) }

internal val MahjongLiteGuide = listOf(
    GuidePage("Four sets and a pair", "Build 14 tiles into four sets and one pair. A set is three in a row of one suit, or three the same.", 3.6f) { t, ink ->
        mjGuideCloth(); val w = size.width * .078f
        val sets = listOf(listOf(1, 2, 3), listOf(13, 13, 13), listOf(22, 23, 24), listOf(31, 31, 31), listOf(4, 4))
        var x = size.width * .03f; sets.forEachIndexed { g, set -> val k = parlourEase(t, .2f + g * .3f, .6f + g * .3f); mjGuideRow(set, x, size.height * (.3f + (1 - k) * .5f), w, ink); x += set.size * w * 1.06f + w * .35f }
        clothWords("sets", Offset(size.width * .4f, size.height * .14f), size.width * .05f, Color.White, ink); clothWords("pair", Offset(size.width * .9f, size.height * .14f), size.width * .05f, MjGold, ink)
    },
    GuidePage("Draw one, throw one", "On your turn take a tile from the wall, then throw one away. Tap a tile, then tap it again.", 3.0f) { t, ink ->
        mjGuideCloth(); val w = size.width * .1f
        mjGuideRow(listOf(0, 1, 9, 10, 11, 19, 20), size.width * .06f, size.height * .55f, w, ink)
        val k = parlourEase(t, .3f, .9f); mjGuideTile(2, Offset(size.width * (.5f + .3f * k), size.height * (.1f + .45f * k)), w, ink, parlourHump(k) * .4f)
        val d = parlourEase(t, 1.6f, 2.2f); if (d > 0f) mjGuideTile(19, Offset(size.width * (.56f - .1f * d), size.height * (.55f - .45f * d)), w, ink, parlourHump(d) * .4f, d * 8f)
    },
    GuidePage("Pon, chi, ron", "Take a thrown tile to finish three the same (pon), a run from the player before you (chi), or to win (ron).", 3.4f) { t, ink ->
        mjGuideCloth(); val w = size.width * .1f
        mjGuideRow(listOf(33, 33), size.width * .1f, size.height * .5f, w, ink)
        val k = parlourEase(t, .5f, 1.2f); val to = Offset(size.width * .1f + w * 2.12f, size.height * .5f); val from = Offset(size.width * .6f, size.height * .1f); mjGuideTile(33, from + (to - from) * k, w, ink, parlourHump(k) * .5f)
        if (k >= 1f) clothWords("Pon!", Offset(size.width * .75f, size.height * .6f), size.width * .09f, MjGold, ink)
    },
    GuidePage("Ready, riichi, win", "Need a way to score: all simples (2 to 8 only), a dragon triplet, one suit, seven pairs, or riichi when one tile from winning.", 3.6f) { t, ink ->
        mjGuideCloth(); val w = size.width * .075f
        mjGuideRow(listOf(1, 2, 3, 12, 13, 14, 21, 22, 23, 5, 5, 6, 7), size.width * .02f, size.height * .4f, w, ink, 1.02f)
        val k = parlourHump(parlourEase(t, .4f, 1.4f)); drawWinGlow(Offset(size.width * .5f, size.height * .2f), w * 2f, k, MjGold)
        clothWords("Riichi!", Offset(size.width * .5f, size.height * .2f), size.width * .08f, Color.White, ink)
        clothWords("all simples · 1 han", Offset(size.width * .5f, size.height * .88f), size.width * .05f, MjGold, ink)
    }
)

/** Three tiles standing, a red dragon in front. */
internal fun DrawScope.mahjongLiteCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height); val w = u * .22f; val c = Offset(center.x, center.y + u * .02f)
    drawWinGlow(c, u * .5f, 1f, MjGold)
    mjGuideTile(10, Offset(c.x - w * 1.5f, c.y - w * .9f), w, ink, .2f, -14f); mjGuideTile(22, Offset(c.x + w * .5f, c.y - w * .9f), w, ink, .2f, 14f)
    mjGuideTile(33, Offset(c.x - w * .5f, c.y - w * .7f), w, ink, .5f, 0f)
}
