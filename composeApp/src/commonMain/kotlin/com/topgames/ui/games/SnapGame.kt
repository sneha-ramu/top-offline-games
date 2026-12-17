package com.topgames.ui.games

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.changedToDown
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
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun SnapReflexGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val mode = boardMode(game.id, state)
    key(mode) { SnapTable(game, state, store, mode) }
}

/** Each seat's colour: on its pad, its glove and its name. */
private val SnapColours = listOf(Color(0xFF22B8A0), Color(0xFFF2675A), Color(0xFFF0B43A), Color(0xFF8E6BE0))
private val SnapGold = Color(0xFFFFD36B)
/** Snap's table: tangerine cloth in a cream lacquer rim. */
private val SnapCloth = CroupierCloth(Color(0xFFF08A4B) to Color(0xFFB0441E), Color(0xFF8E3E1E) to Color(0xFF3A1408), RimKind.LACQUER, Color(0xFFFFF4DE) to Color(0xFFD9C29A), Color(0xFF6A5A4A) to Color(0xFF2A2018), Color(0xFFFFF0C8), 62)

/** Which side of the table each player sits at, as a turn in degrees: 0 the foot, 90 the left, 180 the head, 270 the right. */
private fun snapAngle(players: Int, p: Int) = when (players) { 2 -> listOf(0f, 180f)[p]; 3 -> listOf(0f, 90f, 270f)[p]; else -> listOf(0f, 90f, 180f, 270f)[p] }

/** A square table: the middle pile, and for each seat a pile, a face and (for people) a pad, all laid out at the foot and turned to the seat's side. */
private class SnapPlan(val w: Float, val h: Float, d: Density) {
    val side = minOf(w, h)
    val dp = d.density; val c = Offset(w / 2, h / 2); val rim = 11 * dp; val cw = (side * .125f).toInt().coerceAtLeast(18); val ch = cw * CARD_RATIO
    /** Seats at the head and foot sit at the ends of a long table; those at the sides use its width. */
    private var a = 0f
    val reach get() = (if (a == 90f || a == 270f) w else h) / 2 - rim
    fun seat(angle: Float) = apply { a = angle }
    val r = minOf(side * .055f, 24 * dp)
    val padW = side * .52f; val padH = minOf(side * .15f, 74 * dp)
    /** A place in the foot seat's own frame (x across, y towards the foot), turned to seat angle [a]. */
    fun at(a: Float, local: Offset): Offset { val t = a * kotlin.math.PI.toFloat() / 180f; return c + Offset(local.x * cos(t) - local.y * sin(t), local.x * sin(t) + local.y * cos(t)) }
    fun pileLocal(person: Boolean) = if (person) Offset(-side * .355f, reach - ch / 2 - 8 * dp) else Offset(side * .07f, reach - ch / 2 - 8 * dp)
    fun faceLocal() = Offset(-side * .13f, reach - r - 16 * dp)
    fun padLocal() = Rect(Offset(-padW / 2 + side * .055f, reach - padH - 8 * dp), Size(padW, padH))
    /** The upper left corner a card needs so that its middle lies on [m]. */
    fun corner(m: Offset) = Offset(m.x - cw / 2f, m.y - ch / 2)
}

private class SnapHit(val who: Int, val right: Boolean, val id: Int)

@Composable
private fun SnapTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val endless = mode == BoardMode.ENDLESS; val two = mode == BoardMode.FRIENDS; val slot = mode.slot(game.id)
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<SnapState>(store, slot, session) { (if (two) it.people >= 2 else it.people == 1 && it.endless == endless && (endless || it.level == level)) && (it.phase == SnapPhase.SETUP || it.piles.size == it.players && it.piles.sumOf { p -> p.size } + it.centre.size == 52) && (two || endless || it.phase != SnapPhase.OVER) }
    var now by remember(session) { mutableStateOf(saved ?: Snap.new(level, endless, Random.nextLong()).let { if (two) it.copy(players = 2, people = 2) else it }) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !finished) { now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(64); val motion = remember(session) { CardMotion() }; val sparks = remember(session) { Sparks() }
    val words = remember(session) { Duel2pSay() }
    var plan by remember(session) { mutableStateOf<SnapPlan?>(null) }; var dealing by remember(session) { mutableStateOf(false) }
    // A game that was left in the middle waits until someone says go.
    var paused by remember(session) { mutableStateOf(saved?.phase == SnapPhase.PLAY) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var panel by remember(session) { mutableStateOf(saved?.phase == SnapPhase.OVER) }
    var hit by remember(session) { mutableStateOf<SnapHit?>(null) }; val hitK = remember(session) { Animatable(1f) }; val beatK = remember(session) { Animatable(0f) }
    val pressed = remember(session) { mutableStateListOf<Int>() }
    val faces = remember(level, endless) { val l = if (endless) 4 else level; listOf(l % 6, (l + 2) % 6, (l + 4) % 6) }
    fun nameOf(p: Int) = if (Snap.human(now, p)) (if (now.people == 1) "You" else "Player ${p + 1}") else CasinoRivals[faces[(p - now.people).coerceIn(0, 2)]].name
    LaunchedEffect(motion) { motion.landed = { store.playCardSnap() } }

    fun apply(next: SnapState) { now = next }
    fun slap(p: Int) {
        val s = now; if (s.phase != SnapPhase.PLAY || dealing || paused || p !in 0 until s.players || !Snap.inGame(s, p) && !s.open) return
        val right = s.open; val n = s.centre.size; val q = plan
        motion.next = if (right) Flight(.16f) { c -> s.centre.indexOf(c).coerceAtLeast(0) * .02f } else Flight(-.1f)
        apply(Snap.slap(s, p))
        val h = SnapHit(p, right, Random.nextInt()); hit = h; scope.launch { hitK.snapTo(0f); hitK.animateTo(1f, tween(620)); if (hit === h) hit = null }
        if (right) {
            store.playClip("slap_hit.wav", 2, .8f); if (Snap.human(s, p)) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            q?.let { words.say("Snap! +$n", it.c - Offset(0f, it.ch * .9f), SnapColours[p], true); sparks.burst(it.c, SnapColours[p], it.cw * .6f, 16, 1.1f) }
        } else {
            store.playClip("slap_whoosh.wav", 0, .6f); store.playEffect(FoleyEffect.WOOD_THUD)
            q?.let { words.say(if (Snap.human(s, p)) "Not a pair: −1" else "${nameOf(p)} slapped too soon", it.c - Offset(0f, it.ch * .9f), Color.White) }
        }
    }
    fun start(players: Int? = null, people: Int? = null) {
        if (dealing) return; panel = false; paused = false
        scope.launch { store.playCardRiffle(); now = Snap.deal(if (players != null) Snap.seat(now, players, people ?: now.people) else now); dealing = true }
    }

    LaunchedEffect(session, dealing) { if (!dealing) return@LaunchedEffect; repeat(8) { tablePause(100); store.playCardSlide() }; tablePause(650); dealing = false }
    // The beat: a card is flipped at a steady pace, a little longer after a pile was taken.
    LaunchedEffect(session, now.step, dealing, paused, now.phase) {
        val s = now; if (s.phase != SnapPhase.PLAY || dealing || paused) return@LaunchedEffect
        val beat = Snap.beat(s.level, s.endless || s.people > 1) + if (s.slapper >= 0 && s.right) 700 else 0
        beatK.snapTo(0f); beatK.animateTo(1f, tween(beat, easing = LinearEasing))
        if (now === s) { store.playCardSlide(); motion.next = Flight(if (snapAngle(s.players, s.turn) == 0f) -.06f else .06f); apply(Snap.flip(s)) }
    }
    // Computer players watch the middle pile and slap when they see a pair (and, when weak, sometimes when they only think they do).
    LaunchedEffect(session, now.step, dealing, paused) {
        val s = now; if (s.phase != SnapPhase.PLAY || dealing || paused || s.people >= s.players) return@LaunchedEffect
        val r = CardRandom(s.luck * 7 + s.step); val bots = (s.people until s.players).filter { Snap.inGame(s, it) || s.open }
        if (bots.isEmpty()) return@LaunchedEffect
        val who: Int; val wait: Int
        if (s.open) { val times = bots.map { it to SnapBot.reflex(s.level, it, s.endless, r) }; val first = times.minBy { it.second }; who = first.first; wait = first.second }
        else { val f = bots.firstOrNull { SnapBot.fooled(s.level, s.endless, s.centre, r) } ?: return@LaunchedEffect; who = f; wait = SnapBot.reflex(s.level, f, s.endless, r) + 150 }
        tablePause(wait); if (now === s) slap(who)
    }
    // The end of a match.
    LaunchedEffect(session, now.phase) {
        val s = now; if (s.phase != SnapPhase.OVER || finished || panel) return@LaunchedEffect
        tablePause(700); val p = plan
        if (s.winner >= 0 && Snap.human(s, s.winner)) { store.playEffect(FoleyEffect.SUGAR_WIN); haptic.performHapticFeedback(HapticFeedbackType.LongPress); p?.let { q -> repeat(3) { i -> sparks.burst(q.c + Offset((i - 1) * q.cw * 1.2f, 0f), SnapColours[(s.winner + i) % 4], q.cw * .8f, 16, 1.2f) } } }
        else store.playEffect(FoleyEffect.CARD_SNAP)
        cheer = when { s.winner < 0 -> "A draw!"; s.people == 1 && s.winner == 0 -> if (s.piles[0].size == 52) "Every card is yours!" else "You win the match!"; else -> "${nameOf(s.winner)} wins!" }
        tablePause(1600); cheer = null
        if (endless) store.updateVaultBestScore(game, s.wins[0])
        if (!endless && !two) { finished = true
            if (Snap.youWon(s)) store.recordVaultWin(game, s.piles[0].size, "Level $level won!", Snap.stars(s))
            else store.recordVaultLoss(game, if (s.winner < 0) "A draw" else "${nameOf(s.winner)} holds the most cards", "Watch the middle pile and slap the moment a pair lands.")
        } else panel = true
    }

    GameTable({ wide -> if (wide) 1f else .8f },
        top = { m, wide ->
            val title = when { two -> "${now.people} players · most cards wins"; endless -> "Endless · matches won ${now.wins.getOrNull(0) ?: 0}"; else -> "Level $level · ${Snap.seats(level)} players, ${Snap.limit(level)} flips" }
            SlimGoal(m, title, if (now.phase == SnapPhase.PLAY && now.limit > 0) (now.flips.toFloat() / now.limit).coerceIn(0f, 1f) else null,
                if (now.phase == SnapPhase.SETUP || now.piles.isEmpty()) emptyList() else (0 until minOf(now.players, 3)).map { (if (now.people > 1) "p${it + 1}" else nameOf(it).lowercase()) to "${now.piles[it].size}" }, wide)
        },
        tools = { m, wide ->
            val pause: @Composable (Modifier) -> Unit = { ToolTile(it, if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, if (paused) "Go on" else "Pause", active = paused, ready = now.phase == SnapPhase.PLAY && !dealing) { store.playTap(); paused = !paused } }
            val people: @Composable (Modifier) -> Unit = { if (!state.dailyModeActive) FriendsTool(it, store, game.id, mode, label = "Friends", ready = !dealing) }
            if (two) ToolGrid(m, wide, pause, people)
            else ToolGrid(m, wide, pause, { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !dealing && now.phase != SnapPhase.PLAY) }, people)
        }
    ) { _ ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val bw = constraints.maxWidth.toFloat(); val bh = constraints.maxHeight.toFloat(); val density = LocalDensity.current; val here = remember(bw, bh, density) { SnapPlan(bw, bh, density) }
            val art = rememberCardArt(here.cw, CardPrint.CLASSIC, CardBack.PETALS); val shown = remember(motion) { arrayOfNulls<Any>(3) }; val focus = remember { FocusRequester() }
            SideEffect {
                plan = here
                if (shown[0] !== now || shown[1] !== here || shown[2] != dealing) {
                    val fresh = dealing && (shown[0] as? SnapState)?.let { it.phase != SnapPhase.PLAY || it.round != now.round } != false
                    if (fresh) { var z = 0; for (c in Cards.deck()) motion.put(c, here.corner(here.c) + packStep(z, here.cw, 6), false, z++) }
                    val f = motion.next ?: Flight(); motion.next = null
                    motion.settle(snapPlaces(here, now, fresh, f), here.cw.toFloat(), jump = !fresh && (shown[0] == null || shown[1] !== here))
                    shown[0] = now; shown[1] = here; shown[2] = dealing
                }
            }
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            val latest by rememberUpdatedState(now); val slapLatest by rememberUpdatedState<(Int) -> Unit>({ slap(it) })
            CroupierFelt(SnapCloth, Modifier.fillMaxSize(), print = { r -> snapEmblem(r.center, minOf(r.width, r.height) * .22f, if (Look.dark) Color.White.copy(alpha = .07f) else Color(0xFF5A1E06).copy(alpha = .13f)) })
            SnapSheen(Modifier.fillMaxSize())
            Box(
                Modifier.fillMaxSize().semantics { contentDescription = snapWords(now, ::nameOf) }.focusRequester(focus)
                    .onKeyEvent { e -> if (e.type != KeyEventType.KeyDown) false else when (e.key) { Key.Spacebar, Key.Enter, Key.A -> { slapLatest(0); true }; Key.L -> { slapLatest(1); true }; Key.Z -> { slapLatest(2); true }; Key.M -> { slapLatest(3); true }; else -> false } }.focusable()
                    .pointerInput(here) {
                        // Every finger counts on its own, so two people can slap at the same moment and the quicker one wins.
                        awaitPointerEventScope {
                            while (true) {
                                val e = awaitPointerEvent()
                                for (ch in e.changes) if (ch.changedToDown()) {
                                    val s = latest; if (s.phase != SnapPhase.PLAY) continue
                                    ch.consume()
                                    val who = if (s.people == 1) 0 else (0 until s.people).firstOrNull { p -> snapPadHit(here, snapAngle(s.players, p), ch.position) } ?: continue
                                    pressed += who; scope.launch { tablePause(140); pressed.remove(who) }
                                    slapLatest(who)
                                }
                            }
                        }
                    }
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    if (now.phase != SnapPhase.SETUP) for (p in 0 until now.players) snapSeat(here, now, p, nameOf(p), faces, p in pressed, if (p == now.turn && now.phase == SnapPhase.PLAY && !paused) beatK.value else 0f, ink)
                }
                CardLayer(motion, art, Modifier.fillMaxSize()) { c, at -> if (now.open && c == now.centre.lastOrNull() && hit == null) Unit }
                Canvas(Modifier.fillMaxSize()) {
                    hit?.let { h -> snapHand(here, snapAngle(now.players, h.who), SnapColours[h.who], h.right, hitK.value) }
                    if (paused && now.phase == SnapPhase.PLAY) parlourPill("Paused", here.c, ink, cap = 16f)
                }
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Duel2pSayLayer(words, Modifier.fillMaxSize()); Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            AnimatedVisibility(now.phase == SnapPhase.SETUP && !dealing, Modifier.align(Alignment.Center), enter = scaleIn(spring(.65f, 380f), .8f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) {
                SnapSeats(now, two, endless) { players, people -> start(players, people) }
            }
            AnimatedVisibility(panel && now.phase == SnapPhase.OVER, Modifier.align(Alignment.Center), enter = scaleIn(spring(.65f, 380f), .8f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) {
                val s = now
                ParlourPanel(when { s.winner < 0 -> "A draw"; s.people == 1 && s.winner == 0 -> "You win the match!"; else -> "${nameOf(s.winner)} wins!" }, "Snaps won and false slaps this match.", width = 320.dp) {
                    ParlourScores(listOf("", "Cards", "Snaps", "Slips", "Won"), List(s.players) { p -> listOf(nameOf(p), "${s.piles[p].size}", "${s.snaps[p]}", "${s.misses[p]}", "${s.wins[p]}") }, mark = if (s.people == 1) 0 else -1)
                    LookButton("Next match", Modifier.fillMaxWidth(), height = 50.dp) { start() }
                }
            }
        }
    }
}

private fun snapPadHit(p: SnapPlan, a: Float, at: Offset): Boolean {
    // Back into the foot seat's frame: turn the point the other way round the middle.
    val t = -a * kotlin.math.PI.toFloat() / 180f; val d = at - p.c; val local = Offset(d.x * cos(t) - d.y * sin(t), d.x * sin(t) + d.y * cos(t))
    return p.seat(a).padLocal().inflate(14 * p.dp).contains(local)
}

private fun snapPlaces(p: SnapPlan, s: SnapState, fresh: Boolean, f: Flight): List<Placed> = buildList {
    if (s.phase == SnapPhase.SETUP || s.piles.isEmpty()) { Cards.deck().forEachIndexed { i, c -> add(Placed(c, p.corner(p.c) + packStep(i, p.cw, 6), false, i)) }; return@buildList }
    for (who in 0 until s.players) {
        val a = snapAngle(s.players, who); val m = p.at(a, p.seat(a).pileLocal(Snap.human(s, who))); val n = s.piles[who].size
        s.piles[who].forEachIndexed { i, c -> add(Placed(c, p.corner(m) + packStep(n - 1 - i, p.cw, 6), false, 100 * who + (n - i), if (fresh) ((51 - (i * s.players + who)).coerceAtLeast(0)) * .016f else f.wait(c), f.bend, tilt = a)) }
    }
    val shownFrom = (s.centre.size - 7).coerceAtLeast(0)
    s.centre.forEachIndexed { i, c -> val tilt = ((c.id * 53) % 31 - 15).toFloat(); val off = Offset(((c.id * 17) % 9 - 4) * p.dp * 1.6f, ((c.id * 29) % 9 - 4) * p.dp * 1.6f)
        add(Placed(c, p.corner(p.c) + off, i >= shownFrom || i == 0 && s.centre.size > 1 && s.slapper >= 0 && !s.right, 2000 + i, f.wait(c), f.bend, turnWait = .02f, tilt = tilt)) }
}

/** One seat: the player's pile with its count, a face, and for people a big pad to slap; a ring round the pile shows the beat of the next flip. */
private fun DrawScope.snapSeat(p: SnapPlan, s: SnapState, who: Int, name: String, faces: List<Int>, down: Boolean, beat: Float, ink: TextMeasurer) {
    val a = snapAngle(s.players, who); val person = Snap.human(s, who); val colour = SnapColours[who]; val dp = p.dp; val out = s.piles.getOrNull(who)?.isEmpty() == true && s.phase == SnapPhase.PLAY
    p.seat(a)
    withTransform({ rotate(a, p.c) }) {
        val pile = p.c + p.pileLocal(person)
        if (beat > 0f) { drawArc(colour.copy(alpha = .35f), -90f, 360f, false, pile - Offset(p.ch * .62f, p.ch * .62f), Size(p.ch * 1.24f, p.ch * 1.24f), style = Stroke(3 * dp)); drawArc(colour, -90f, 360f * beat, false, pile - Offset(p.ch * .62f, p.ch * .62f), Size(p.ch * 1.24f, p.ch * 1.24f), style = Stroke(3 * dp, cap = StrokeCap.Round)) }
        val n = s.piles.getOrNull(who)?.size ?: 0
        parlourPill(if (out) "Out" else "$n", pile + Offset(0f, -p.ch * .5f - 12 * dp), ink, if (out) Look.Berry else Look.Cream, if (out) Color.White else Look.Ink, 13f)
        if (person) {
            val r = p.padLocal().translate(p.c); val sink = if (down) 3 * dp else 0f; val round = CornerRadius(r.height * .42f)
            drawRoundRect(Color.Black.copy(alpha = .28f), r.topLeft + Offset(0f, 4 * dp), r.size, round)
            drawRoundRect(Brush.verticalGradient(listOf(lerp(colour, Color.Black, .35f), lerp(colour, Color.Black, .5f)), r.top, r.bottom), r.topLeft + Offset(0f, 3 * dp), r.size, round)
            val top = Rect(r.topLeft + Offset(0f, sink), r.size)
            drawRoundRect(Brush.verticalGradient(listOf(lerp(colour, Color.White, if (down) .05f else .30f), colour, lerp(colour, Color.Black, .12f)), top.top, top.bottom), top.topLeft, top.size, round)
            drawRoundRect(Color.White.copy(alpha = .35f), top.topLeft + Offset(r.height * .3f, 3 * dp), Size(top.width - r.height * .6f, top.height * .16f), CornerRadius(top.height * .08f))
            snapPalm(Offset(top.left + top.height * .62f, top.center.y), top.height * .34f, Color.White.copy(alpha = .9f))
            val m = ink.measure("Snap!", TextStyle(Color.White, fontSize = (minOf(top.height * .34f, 26 * dp) / density).sp / fontScale, fontWeight = FontWeight.Black))
            duel2pRimmed(m, Offset(top.center.x - m.size.width / 2f + top.height * .25f, top.center.y - m.size.height / 2f), Color.White, lerp(colour, Color.Black, .55f), 1.3f * dp)
            if (s.people > 1) { val k = ink.measure(name, TextStyle(lerp(colour, Color.Black, .55f), fontSize = (12 * dp / density).sp / fontScale, fontWeight = FontWeight.Black)); drawText(k, topLeft = Offset(top.center.x + top.height * .25f - k.size.width / 2f, top.center.y - m.size.height / 2f - k.size.height + 3 * dp)) }
        } else {
            val f = p.c + p.faceLocal()
            withTransform({ rotate(-a, f) }) { drawRival(faces[(who - s.people).coerceIn(0, 2)], f, p.r, if (s.phase == SnapPhase.OVER) (if (s.winner == who) 1f else -.3f) else if (s.slapper == who) (if (s.right) .9f else -.6f) else 0f) }
            withTransform({ rotate(-a, f) }) { parlourPill(name, f + Offset(0f, p.r * 1.45f + 8 * dp), ink, lerp(Look.Cream, colour, .25f), Look.Ink, 12f) }
        }
    }
}

/** A hand coming down on the middle pile from the slapper's side: [k] 0..1, down by a third, then it lifts and fades. */
private fun DrawScope.snapHand(p: SnapPlan, a: Float, colour: Color, right: Boolean, k: Float) {
    if (k >= 1f) return
    val land = (k / .3f).coerceAtMost(1f).let { 1 - (1 - it) * (1 - it) }; val fade = ((1f - k) / .45f).coerceIn(0f, 1f)
    withTransform({ rotate(a, p.c) }) {
        val c = p.c + Offset(0f, p.seat(a).reach * .7f * (1 - land) + p.ch * .05f)
        if (land >= 1f) { val ring = (k - .3f) / .7f; drawCircle((if (right) SnapGold else Color(0xFFE2574C)).copy(alpha = .55f * (1 - ring)), p.cw * (.8f + ring * 1.1f), p.c, style = Stroke(p.cw * .12f * (1 - ring))) }
        withTransform({ scale(1.15f - .15f * land, 1.15f - .15f * land, c) }) {
            drawOval(Color.Black.copy(alpha = .25f * fade), c + Offset(-p.cw * .6f, p.cw * .1f), Size(p.cw * 1.2f, p.cw * 1.05f))
            snapGlove(c, p.cw * .62f, colour, fade)
        }
    }
}

/** A friendly cartoon hand seen from above, fingers to the middle, with a cuff in the player's colour. */
private fun DrawScope.snapGlove(c: Offset, s: Float, colour: Color, alpha: Float) {
    val skin = Color(0xFFF6D2B0); val edge = Color(0xFF8A4A2A)
    for (i in 0..3) { val x = c.x + (i - 1.5f) * s * .36f; val len = s * (if (i == 1 || i == 2) .95f else .8f); drawRoundRect(edge.copy(alpha = alpha), Offset(x - s * .16f, c.y - s * .35f - len), Size(s * .32f, len + s * .2f), CornerRadius(s * .16f)); drawRoundRect(skin.copy(alpha = alpha), Offset(x - s * .14f, c.y - s * .33f - len), Size(s * .28f, len + s * .16f), CornerRadius(s * .14f)) }
    rotate(-38f, c) { drawRoundRect(edge.copy(alpha = alpha), Offset(c.x - s * .95f, c.y - s * .3f), Size(s * .7f, s * .32f), CornerRadius(s * .16f)); drawRoundRect(skin.copy(alpha = alpha), Offset(c.x - s * .93f, c.y - s * .28f), Size(s * .66f, s * .28f), CornerRadius(s * .14f)) }
    drawRoundRect(edge.copy(alpha = alpha), Offset(c.x - s * .74f, c.y - s * .52f), Size(s * 1.48f, s * 1.0f), CornerRadius(s * .42f))
    drawRoundRect(Brush.verticalGradient(listOf(lerp(skin, Color.White, .3f), skin)), Offset(c.x - s * .71f, c.y - s * .49f), Size(s * 1.42f, s * .94f), CornerRadius(s * .4f), alpha = alpha)
    drawRoundRect(colour.copy(alpha = alpha), Offset(c.x - s * .62f, c.y + s * .34f), Size(s * 1.24f, s * .42f), CornerRadius(s * .14f))
    drawRoundRect(Color.White.copy(alpha = .35f * alpha), Offset(c.x - s * .55f, c.y + s * .38f), Size(s * 1.1f, s * .08f), CornerRadius(s * .04f))
}

/** A small hand print for the pad. */
private fun DrawScope.snapPalm(c: Offset, s: Float, col: Color) {
    drawRoundRect(col, Offset(c.x - s * .55f, c.y - s * .2f), Size(s * 1.1f, s * .95f), CornerRadius(s * .4f))
    for (i in 0..3) drawRoundRect(col, Offset(c.x + (i - 1.5f) * s * .3f - s * .11f, c.y - s * .95f + (if (i == 0 || i == 3) s * .15f else 0f)), Size(s * .22f, s * .75f), CornerRadius(s * .11f))
    rotate(-40f, c) { drawRoundRect(col, Offset(c.x - s * 1.05f, c.y), Size(s * .6f, s * .22f), CornerRadius(s * .11f)) }
}

/** Two cards of one rank, side by side, woven into the cloth. */
private fun DrawScope.snapEmblem(c: Offset, r: Float, col: Color) {
    drawCircle(col, r, c, style = Stroke(r * .03f)); drawCircle(col, r * .92f, c, style = Stroke(r * .012f))
    for (s in listOf(-1f, 1f)) rotate(s * 10f, c) { drawRoundRect(col, Offset(c.x + s * r * .2f - r * .24f, c.y - r * .36f), Size(r * .48f, r * .7f), CornerRadius(r * .07f), style = Stroke(r * .03f)) }
    for (i in 0 until 8) { val g = i * 45f; drawLine(col, polar(c, g, r * .55f), polar(c, g, r * .7f), r * .03f, StrokeCap.Round) }
}

@Composable
private fun SnapSeats(s: SnapState, two: Boolean, endless: Boolean, go: (Int, Int) -> Unit) {
    var n by remember { mutableStateOf(if (two) s.people.coerceAtLeast(2) else s.players) }
    val line = when { two -> "$n people at one phone. Each slaps their own pad when two cards in a row match."; endless -> "You and ${n - 1} computer ${if (n == 2) "player" else "players"}. Match after match."; else -> "You and ${s.players - 1} computer ${if (s.players == 2) "player" else "players"}. Slap the moment two cards in a row match." }
    ParlourPanel("Snap", line) {
        if (two || endless) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (k in 2..4) LookChip("$k", n == k, Modifier.weight(1f)) { n = k } }
        LookButton("Deal", Modifier.fillMaxWidth(), height = 50.dp) { if (two) go(n, n) else if (endless) go(n, 1) else go(s.players, 1) }
    }
}

private fun snapWords(s: SnapState, name: (Int) -> String) = buildString {
    append("Snap. "); if (s.phase == SnapPhase.SETUP || s.piles.isEmpty()) { append("Deal to begin."); return@buildString }
    for (p in 0 until s.players) append("${name(p)}: ${s.piles[p].size} cards. ")
    s.centre.lastOrNull()?.let { append("Top of the middle pile: ${it.words}. ") }; if (s.open) append("A pair: slap now!")
}

// ==================== HOW TO PLAY ====================

private fun DrawScope.snapGuideCloth() { drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFF08A4B), Color(0xFFB0441E)), Offset(size.width * .4f, size.height * .3f), size.maxDimension * .8f), size = size, cornerRadius = CornerRadius(size.height * .08f)) }
private fun DrawScope.snapGuideCards(w: Float, ink: TextMeasurer) = artFor(w, ink, CardPrint.CLASSIC, CardBack.PETALS)

internal val SnapReflexGuide = listOf(
    GuidePage("Flip in turn", "Everyone flips their top card onto the middle pile, one after another.", 3.0f) { t, ink ->
        snapGuideCloth(); val a = snapGuideCards(size.width * .18f, ink); val mid = Offset(size.width * .41f, size.height * .25f)
        Cards.list("3H 9C KD").forEachIndexed { i, c -> val k = parlourEase(t, .3f + i * .7f, .8f + i * .7f); if (k > 0f) { val from = Offset(size.width * (.1f + i * .3f), size.height * .8f); drawCard(a, c, from + (mid - from) * k, k, parlourHump(k) * .5f, ((c.id * 53) % 31 - 15) * k) } }
    },
    GuidePage("Two in a row? Snap!", "When a card matches the rank of the card under it, slap your pad first to win the pile.", 3.4f) { t, ink ->
        snapGuideCloth(); val a = snapGuideCards(size.width * .2f, ink); val mid = Offset(size.width * .4f, size.height * .14f)
        drawCard(a, Cards.of("7C"), mid, 1f, 0f, -8f); val k = parlourEase(t, .3f, .8f); drawCard(a, Cards.of("7H"), mid + Offset(a.w * .25f, a.h * .1f) * k + Offset(0f, (1 - k) * size.height * .6f), 1f, parlourHump(k) * .4f, 9f)
        val h = parlourEase(t, 1.2f, 1.45f); if (h > 0f) { snapGlove(Offset(size.width * .55f, size.height * (.95f - .45f * h)), a.w * .7f, SnapColours[0], 1f) }
        val w = parlourEase(t, 1.5f, 1.9f); if (w > 0f) clothWords("Snap!", Offset(size.width * .5f, size.height * .9f), size.width * .09f * (.6f + .4f * w), Color.White, ink)
    },
    GuidePage("Too soon costs a card", "Slap when there is no pair and one of your cards goes under the middle pile.", 3.2f) { t, ink ->
        snapGuideCloth(); val a = snapGuideCards(size.width * .2f, ink); val mid = Offset(size.width * .4f, size.height * .16f)
        drawCard(a, Cards.of("5S"), mid, 1f, 0f, -6f); drawCard(a, Cards.of("6S"), mid + Offset(a.w * .2f, a.h * .08f), 1f, 0f, 7f)
        val k = parlourEase(t, .8f, 1.5f); val from = Offset(size.width * .1f, size.height * .7f); drawCard(a, null, from + (mid - Offset(a.w * .2f, 0f) - from) * k, 0f, parlourHump(k) * .4f)
        if (k > .1f) clothWords("−1", Offset(size.width * .2f, size.height * .62f), size.width * .09f, Color(0xFFFFE0D8), ink)
    },
    GuidePage("Hold the most cards", "Win every card, or hold the most when the flips run out. Friends each get a pad of their own.", 3.2f) { t, ink ->
        snapGuideCloth(); val k = parlourEase(t, .2f, .9f)
        for (i in 0..1) { val r = Rect(size.width * (.08f + i * .47f), size.height * (.62f - .05f * k), size.width * (.45f + i * .47f), size.height * .9f); drawRoundRect(SnapColours[i], r.topLeft, r.size, CornerRadius(r.height * .4f)); snapPalm(Offset(r.left + r.height * .55f, r.center.y), r.height * .3f, Color.White); clothWords("Snap!", Offset(r.center.x + r.height * .25f, r.center.y), r.height * .3f, Color.White, ink) }
        val a = snapGuideCards(size.width * .16f, ink); for (i in 0..5) drawCard(a, null, Offset(size.width * .42f, size.height * .12f) - Offset(i * 2f, i * 2f), 0f)
    }
)

/** A gloved hand coming down on two matching cards. */
internal fun DrawScope.snapReflexCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height); val a = snapGuideCards(u * .3f, ink); val c = Offset(center.x, center.y + u * .02f)
    drawWinGlow(c, u * .5f, 1f, SnapGold)
    drawCard(a, Cards.of("QS"), Offset(c.x - a.w * .85f, c.y - a.h * .5f), 1f, .3f, -14f); drawCard(a, Cards.of("QH"), Offset(c.x - a.w * .2f, c.y - a.h * .45f), 1f, .4f, 10f)
    for (i in 0 until 8) { val g = -160f + i * 20f; drawLine(Color.White, polar(c, g, u * .36f), polar(c, g, u * .44f), u * .014f, StrokeCap.Round) }
    snapGlove(Offset(c.x + u * .1f, c.y + u * .22f), u * .17f, SnapColours[1], 1f)
}

/** A slow pool of light that drifts over the cloth, and a few motes of dust floating up through it. */
@Composable
private fun SnapSheen(modifier: Modifier) {
    val t = rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(18000, easing = LinearEasing)))
    Canvas(modifier) {
        val a = t.value * 2 * kotlin.math.PI.toFloat(); val c = Offset(size.width * (.5f + .3f * kotlin.math.cos(a)), size.height * (.45f + .2f * kotlin.math.sin(a * 2))); val r = size.maxDimension * .55f
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFE0B0).copy(alpha = if (Look.dark) .06f else .1f), Color.Transparent), c, r), r, c)
        for (i in 0 until 14) { val k = (t.value * (1.5f + i % 3 * .5f) + i * .137f) % 1f; val x = size.width * ((i * .618f) % 1f) + kotlin.math.sin(k * 6.28f + i) * size.width * .03f
            drawCircle(Color.White.copy(alpha = .16f * kotlin.math.sin(k * kotlin.math.PI.toFloat())), (1.2f + i % 3) * density, Offset(x, size.height * (1.05f - k * 1.1f))) }
    }
}
