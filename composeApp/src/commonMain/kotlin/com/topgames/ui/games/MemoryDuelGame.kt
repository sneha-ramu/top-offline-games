package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Style
import androidx.compose.runtime.*
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private val MemoryDuelColours = listOf(Color(0xFFE5533A), Color(0xFF2F7DD0))
private val MemoryDuelCounts = listOf(12, 16, 20, 24, 30, 36)

/** Trays for the two players at the lower and upper edges, the cards between them. Lying down, the grid turns on its side. */
private class MemoryDuelLayout(val size: Size, val n: Int) {
    val wide = size.width > size.height * 1.05f
    private val g = MemoryDuel.grid(n)
    val cols = if (wide) g.second else g.first; val rows = if (wide) g.first else g.second
    val tray = min(size.height * .12f, size.width * .2f)
    private val gap: Float; val cw: Float; val ch: Float; private val ox: Float; private val oy: Float
    init {
        val h = size.height - 2 * tray; val w = size.width
        cw = min(w / (cols + (cols + 1) * .12f), h / (rows / MemoryDuelRatio + (rows + 1) * .12f)); ch = cw / MemoryDuelRatio; gap = cw * .12f
        ox = (w - cols * cw - (cols - 1) * gap) / 2; oy = tray + (h - rows * ch - (rows - 1) * gap) / 2
    }
    /** Card [i] sits at column i % c and row i / c of the upright grid; lying down, rows and columns swap. */
    fun card(i: Int): Rect { val c0 = g.first; val col = if (wide) i / c0 else i % c0; val row = if (wide) i % c0 else i / c0; return Rect(Offset(ox + col * (cw + gap), oy + row * (ch + gap)), Size(cw, ch)) }
    fun trayRect(who: Int) = if (who == 0) Rect(0f, size.height - tray, size.width, size.height) else Rect(0f, 0f, size.width, tray)
    fun hit(p: Offset, n: Int): Int = (0 until n).firstOrNull { card(it).inflate(gap * .45f).contains(p) } ?: -1
}
private const val MemoryDuelRatio = .76f

/** The shape a board needs: width / height, upright or lying down. */
private fun memoryDuelBoardRatio(n: Int, wide: Boolean): Float {
    val (c0, r0) = MemoryDuel.grid(n); val cols = if (wide) r0 else c0; val rows = if (wide) c0 else r0
    val cw = 1f; val ch = cw / MemoryDuelRatio; val w = cols * cw + (cols + 1) * cw * .12f; val h = rows * ch + (rows + 1) * cw * .12f
    // The trays take about an eighth of the height each.
    return w / (h / .76f)
}

private val MemoryDuelPopColour = listOf(Color(0xFFFFB199), Color(0xFF9CCBFF))

private class MemoryDuelScene {
    var clock = 0f; val face = FloatArray(36); val lift = FloatArray(36); val takenAt = FloatArray(36) { -9f }; val wobble = FloatArray(36)
    var shownTurn = 0f; var busy by mutableStateOf(false); val pops = PartyPops()
}

@Composable
internal fun MemoryDuelGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { MemoryDuelHall(game, state, store, endless) }
}

@Composable
private fun MemoryDuelHall(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    fun fits(s: MemoryDuelState) = s.cards.size in MemoryDuelCounts && s.taken.size == s.cards.size && s.pairs.size == 2 && s.deck in 0 until MemoryDuel.DECKS
    val saved = rememberSavedGame<DuoSave<MemoryDuelState>>(store, game.id, session) { d -> (d.solo == null || fits(d.solo) && d.solo.endless == endless && (endless || d.solo.level == level) && !d.solo.over) && (d.duo == null || fits(d.duo)) }
    var solo by remember(session) { mutableStateOf(saved?.solo ?: MemoryDuel.deal(level, endless, false, Random.nextInt(1, 1_000_000))) }
    var duo by remember(session) { mutableStateOf(saved?.duo ?: MemoryDuel.deal(1, true, true, Random.nextInt(1, 1_000_000), 20)) }
    var two by remember(session) { mutableStateOf(saved?.two ?: false) }; var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { DuoSave(solo, duo, two) }
    key(two) {
        MemoryDuelTable(game, store, if (two) duo else solo, { if (two) duo = it else solo = it }, two, endless, finished, state.dailyModeActive, onTwo = { if (it != two) { store.playTap(); two = it } }) { s ->
            if (two || endless || s.winner == 2) { val n = MemoryDuel.next(s); if (!two && endless) store.updateVaultBestScore(game, n.won * 100); if (two) duo = n else solo = n }
            else { finished = true; if (s.winner == 0) store.recordVaultWin(game, 80 + level * 15 + s.pairs[0] * 10, "Sharp memory!", MemoryDuel.stars(s)) else store.recordVaultLoss(game, "The computer remembered more", "Watch every card the computer turns: its places are clues for you too") }
        }
    }
}

@Composable
private fun MemoryDuelTable(game: VaultGame, store: TopGamesStore, s: MemoryDuelState, set: (MemoryDuelState) -> Unit, two: Boolean, endless: Boolean, finished: Boolean, daily: Boolean, onTwo: (Boolean) -> Unit, onEnd: (MemoryDuelState) -> Unit) {
    val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer()
    val scene = remember { MemoryDuelScene() }; val clock = remember { SportClock(1f / 120f) }
    var cheer by remember { mutableStateOf<String?>(null) }
    val latest by rememberUpdatedState(s)
    val n = s.cards.size
    fun name(who: Int) = if (two) (if (who == 0) "Red" else "Blue") else if (who == 0) "You" else "Computer"

    fun flip(i: Int) {
        val now = latest; if (!MemoryDuel.canFlip(now, i)) return
        val next = MemoryDuel.flip(now, i); set(next); scene.busy = true; scene.wobble[i] = 1f
        store.playClip("memory_flip.wav", Random.nextInt(-1, 2), .55f)
        if (next.pairs != now.pairs) { val (a, b) = now.up + i; scene.takenAt[a] = scene.clock + .45f; scene.takenAt[b] = scene.clock + .45f; scene.pops.add("+1 pair", a.toFloat(), b.toFloat(), MemoryDuelPopColour[now.turn], scene.clock + .35f)
            store.playClip("memory_pair.wav", (next.pairs[now.turn] - 1).coerceAtMost(8), .55f); if (two || now.turn == 0) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        else if (next.miss) store.playClip("memory_miss.wav", 0, .35f)
    }
    fun settle() { val now = latest; if (!now.miss) return; set(MemoryDuel.settle(now)); scene.busy = true; store.playClip("memory_flip.wav", -3, .35f) }

    // The computer's turn: a pause to think, then one card, then the other.
    LaunchedEffect(s.turn, s.flips, s.miss, two, finished) {
        if (two || finished || s.over || s.miss || s.turn != 1) return@LaunchedEffect
        delay(if (s.up.isEmpty()) 750L else 700L); val pick = MemoryDuel.botPick(latest); if (pick >= 0) flip(pick)
    }
    // Two cards that differ stay up long enough to be learnt, then turn back by themselves (or at a touch).
    LaunchedEffect(s.flips, s.miss) { if (!s.miss) return@LaunchedEffect; delay(1300); settle() }
    LaunchedEffect(s.over, s.seed) {
        if (!s.over || finished) return@LaunchedEffect
        delay(1200); val fin = latest; val w = fin.winner
        if (w == 0 || two && w < 2) store.playEffect(FoleyEffect.SUGAR_WIN) else store.playClip("memory_miss.wav", -2, .4f)
        if (w < 2) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (two || endless || w == 2) { cheer = if (w == 2) "A draw!" else if (two) "${name(w)} wins!" else if (w == 0) "You win!" else "The computer wins"; delay(1700); cheer = null }
        onEnd(fin)
    }

    SportLoop(clock, scene.busy) { dt ->
        val c = scene; c.clock += dt; val now = latest; var moving = false
        for (i in 0 until now.cards.size) {
            val want = if (i in now.up || now.taken[i] >= 0) 1f else 0f
            if (abs(c.face[i] - want) > .001f) { c.face[i] += (want - c.face[i]).coerceIn(-dt / .26f, dt / .26f); moving = true }
            c.wobble[i] = max(0f, c.wobble[i] - dt * 2.5f); if (c.wobble[i] > 0f) moving = true
            val gone = now.taken[i] >= 0 && c.clock - c.takenAt[i] > .55f; val l = if (now.taken[i] >= 0 && !gone) 1f else 0f
            if (abs(c.lift[i] - l) > .001f) { c.lift[i] += (l - c.lift[i]).coerceIn(-dt * 5f, dt * 5f); moving = true }
            if (now.taken[i] >= 0 && c.clock - c.takenAt[i] < 1.2f) moving = true
        }
        val turnWant = if (two && now.turn == 1) 1f else 0f
        if (abs(c.shownTurn - turnWant) > .001f) { c.shownTurn += (turnWant - c.shownTurn).coerceIn(-dt / .35f, dt / .35f); moving = true }
        if (!moving) c.busy = false
    }

    val fresh = s.flips == 0
    SportTable(
        top = { m, _ ->
            DuoCard(m, (if (two) "Two players" else if (endless) "Endless" else "Level ${s.level}") + "  ·  ${MemoryDuelDeckNames[s.deck]}  ·  $n cards",
                Side(name(0), "${s.pairs[0]}", s.turn == 0 && !s.over, MemoryDuelColours[0]) { if (two || endless) PartyWins(s.won) },
                Side(name(1), "${s.pairs[1]}", s.turn == 1 && !s.over, MemoryDuelColours[1]) { if (two || endless) PartyWins(s.lost) })
        },
        tools = { m, wide ->
            val countTile: @Composable (Modifier) -> Unit = { mm -> ToolTile(mm, Icons.Rounded.Style, "$n cards", ready = fresh) { if (fresh) { store.playTap(); val k = (MemoryDuelCounts.indexOf(n) + 1) % MemoryDuelCounts.size; set(MemoryDuel.deal(s.level, s.endless, s.two, s.seed, MemoryDuelCounts[k], s.deck, s.starter).copy(won = s.won, lost = s.lost, drawn = s.drawn)) } } }
            if (two) PartyTools(m, wide, listOf("Computer", "Two players"), 1, { onTwo(it == 1) }, countTile, short = listOf("Computer", "Two"))
            else if (daily) PartyTools(m, wide, listOf("Computer", "Two players"), 0, { onTwo(it == 1) }, short = listOf("Computer", "Two"))
            else if (endless) PartyTools(m, wide, listOf("Computer", "Two players"), 0, { onTwo(it == 1) }, countTile, { mm -> EndlessTool(mm, store, game.id, endless, !finished) }, short = listOf("Computer", "Two"))
            else PartyTools(m, wide, listOf("Computer", "Two players"), 0, { onTwo(it == 1) }, { mm -> EndlessTool(mm, store, game.id, endless, !finished) }, short = listOf("Computer", "Two"))
        }, slim = memoryDuelBoardRatio(n, false) * .96f, broad = memoryDuelBoardRatio(n, true) * 1.04f
    ) { _ ->
        Box(Modifier.fillMaxSize().sportFrame()) {
            val dark = Look.dark
            Spacer(Modifier.fillMaxSize().drawWithCache { val lay = MemoryDuelLayout(size, n); val pic = bake(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1)) { drawMemoryDuelTableTop(lay, dark) }; onDrawBehind { drawImage(pic) } })
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Memory duel with $n cards. ${name(0)} ${s.pairs[0]} pairs, ${name(1)} ${s.pairs[1]} pairs. ${name(s.turn)} to play" }
                .pointerInput(n, two, finished) {
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent()
                            for (ch in e.changes) if (ch.pressed && !ch.previousPressed) {
                                ch.consume(); val now = latest; if (finished || now.over) continue
                                if (now.miss) { settle(); continue }
                                if (!two && now.turn == 1) continue
                                val lay = MemoryDuelLayout(Size(size.width.toFloat(), size.height.toFloat()), now.cards.size); val i = lay.hit(ch.position, now.cards.size)
                                if (i >= 0) flip(i)
                            }
                        }
                    }
                }) {
                clock.frame; val lay = MemoryDuelLayout(size, n)
                drawMemoryDuelPlay(lay, scene, latest, two, ink, name(0), name(1))
                drawPartyPops(ink, scene.pops, scene.clock, 22f) { val ca = lay.card(it.x.toInt()).center; val cb = lay.card(it.y.toInt()).center; (ca + cb) / 2f }
            }
            Cheer(cheer)
            if (fresh && s.turn == 0 && !finished && cheer == null) NotePill(if (two) "Find more pairs than your rival. Red goes first" else "Find more pairs than the computer: turn any two cards", BiasAlignment(0f, .55f))
        }
    }
}

// ==================== DRAWING ====================

/** The table: warm wood with a felt mat stitched in gold, under a lamp. */
private fun DrawScope.drawMemoryDuelTableTop(lay: MemoryDuelLayout, dark: Boolean) {
    val wood = if (dark) listOf(Color(0xFF3A2416), Color(0xFF24160E)) else listOf(Color(0xFFB07A48), Color(0xFF8A5A32))
    drawRect(Brush.verticalGradient(wood))
    val plank = size.width / 5f
    for (k in 0..5) { val x = k * plank; drawLine(Color.Black.copy(alpha = .18f), Offset(x, 0f), Offset(x, size.height), 1.5f * density)
        for (j in 0 until 7) { val y = size.height * scatter(k * 7 + j, 51); drawLine(Color.Black.copy(alpha = .07f), Offset(x + plank * .1f, y), Offset(x + plank * .9f, y + plank * .04f * (scatter(j, 52) - .5f)), plank * .02f) } }
    // The felt mat between the trays.
    val mat = Rect(lay.size.width * .025f, lay.tray * .82f, lay.size.width * .975f, lay.size.height - lay.tray * .82f); val rad = CornerRadius(min(mat.width, mat.height) * .05f)
    drawRoundRect(Color.Black.copy(alpha = .3f), mat.topLeft + Offset(0f, 4 * density), mat.size, rad)
    drawRoundRect(SafeBrush.radialGradient(if (dark) listOf(Color(0xFF1F5A50), Color(0xFF0E2E2A)) else listOf(Color(0xFF2E8A78), Color(0xFF1B5E52)), mat.center - Offset(mat.width * .2f, mat.height * .25f), max(mat.width, mat.height) * .8f), mat.topLeft, mat.size, rad)
    val inset = min(mat.width, mat.height) * .02f
    drawRoundRect(Color(0xFFE8C46A).copy(alpha = .75f), mat.topLeft + Offset(inset, inset), Size(mat.width - 2 * inset, mat.height - 2 * inset), CornerRadius(rad.x * .8f), style = Stroke(1.6f * density, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6 * density, 4 * density))))
    // The lamp's pool of light.
    drawRect(SafeBrush.radialGradient(listOf(Color(0xFFFFE8B0).copy(alpha = if (dark) .22f else .12f), Color.Transparent), Offset(size.width * .42f, size.height * .38f), max(size.width, size.height) * .7f))
    // Empty places where cards will lie, so a taken pair leaves a soft mark.
    for (i in 0 until lay.n) { val r = lay.card(i); drawRoundRect(Color.Black.copy(alpha = .12f), r.topLeft, r.size, CornerRadius(r.width * .12f)) }
}

private fun DrawScope.drawMemoryDuelPlay(lay: MemoryDuelLayout, c: MemoryDuelScene, s: MemoryDuelState, two: Boolean, ink: TextMeasurer, name0: String, name1: String) {
    val n = s.cards.size; val t = c.clock
    for (who in 0..1) drawMemoryDuelTray(lay, who, s, two, ink, if (who == 0) name0 else name1, t)
    // Face-up pictures turn to face whoever is playing, when two sit opposite.
    val faceTurn = 180f * c.shownTurn.let { it * it * (3 - 2 * it) }
    for (i in 0 until n) {
        val owner = s.taken[i]; val since = t - c.takenAt[i]
        if (owner >= 0 && since > 1.05f) continue
        var r = lay.card(i)
        if (owner >= 0 && since > .55f) {
            // A taken pair flies to its owner's tray.
            val k = ((since - .55f) / .5f).coerceIn(0f, 1f); val e = k * k * (3 - 2 * k); val dest = lay.trayRect(owner).let { Offset(it.left + it.width * .82f, it.center.y) }
            val p = r.center + (dest - r.center) * e - Offset(0f, sin(k * PI.toFloat()) * lay.cw * .8f); val sc = 1f - .55f * e; r = Rect(p - Offset(r.width * sc / 2, r.height * sc / 2), Size(r.width * sc, r.height * sc))
        }
        drawMemoryDuelCard(r, s.deck, s.cards[i], c.face[i], c.lift[i], c.wobble[i], if (owner >= 0) MemoryDuelColours[owner] else null, faceTurn, t + i)
    }
    // A ring of sparkles round a pair as it is won.
    for (i in 0 until n) { val owner = s.taken[i]; val since = t - c.takenAt[i]; if (owner < 0 || since !in -.45f..0.55f) continue
        val k = ((since + .45f) / 1f).coerceIn(0f, 1f); val r = lay.card(i); val col = MemoryDuelColours[owner].lit(.45f)
        for (j in 0 until 10) { val a = j * PI.toFloat() / 5 + i; val d = r.width * (.45f + .55f * k); val p = r.center + Offset(kotlin.math.cos(a) * d, kotlin.math.sin(a) * d * 1.2f); drawCircle(col.copy(alpha = 1f - k), r.width * .05f * (1f - k * .5f), p); drawCircle(Color.White.copy(alpha = 1f - k), r.width * .02f, p) } }
}

/** One card. [face] 0 shows the back, 1 the picture; in between it is turning. [lift] raises a taken card; [ring] is its owner's colour. */
private fun DrawScope.drawMemoryDuelCard(r: Rect, deck: Int, pic: Int, face: Float, lift: Float, wobble: Float, ring: Color?, faceTurn: Float, t: Float) {
    val k = face; val sx = abs(cos01(k)); val up = k > .5f; val rad = r.width * .12f
    val raise = lift * r.width * .08f + sin(k * PI.toFloat()) * r.width * .1f
    val ctr = r.center - Offset(0f, raise); val w = r.width * max(.02f, sx) * (1f + .06f * sin(k * PI.toFloat())); val h = r.height * (1f + .04f * sin(k * PI.toFloat()))
    val box = Rect(ctr - Offset(w / 2, h / 2), Size(w, h))
    drawRoundRect(Color.Black.copy(alpha = .28f), Offset(r.left + r.width * .04f, r.top + r.height * .05f + raise * .3f), r.size, CornerRadius(rad))
    if (ring != null && lift > 0f) drawRoundRect(SafeBrush.radialGradient(listOf(ring.copy(alpha = .7f * lift), Color.Transparent), ctr, r.height * .9f), ctr - Offset(r.width, r.height), Size(r.width * 2, r.height * 2))
    if (!up) { drawMemoryDuelBack(deck, box, rad); return }
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFFBF2), Color(0xFFF1E4CC)), box.top, box.bottom), box.topLeft, box.size, CornerRadius(rad))
    drawRoundRect(Color(0xFFD9C29A), box.topLeft, box.size, CornerRadius(rad), style = Stroke(r.width * .025f))
    if (ring != null) drawRoundRect(ring, box.topLeft, box.size, CornerRadius(rad), style = Stroke(r.width * .07f * lift))
    if (box.width > 2f) clipPath(Path().apply { addRoundRect(RoundRect(box, CornerRadius(rad))) }) {
        scale(max(.02f, sx), 1f, box.center) { rotate(faceTurn + wobble * 6f * sin(t * 30f), box.center) { drawMemoryDuelPic(deck, pic, box.center, r.width * .4f) } } }
}

private fun cos01(k: Float) = kotlin.math.cos(k * PI.toFloat())

/** A player's tray at the edge: name, pairs, the stack of won cards and a glow on their turn. The upper one faces the far player. */
private fun DrawScope.drawMemoryDuelTray(lay: MemoryDuelLayout, who: Int, s: MemoryDuelState, two: Boolean, ink: TextMeasurer, name: String, t: Float) {
    val r = lay.trayRect(who); val col = MemoryDuelColours[who]; val on = s.turn == who && !s.over
    val turn = if (who == 1 && two) 180f else 0f
    rotate(turn, r.center) {
        val pad = r.height * .12f; val plate = Rect(r.left + pad, r.top + pad, r.right - pad, r.bottom - pad)
        drawRoundRect(Color.Black.copy(alpha = .25f), plate.topLeft + Offset(0f, 3 * density), plate.size, CornerRadius(plate.height / 2))
        drawRoundRect(Brush.verticalGradient(listOf(col.lit(.25f), col.lit(-.25f)), plate.top, plate.bottom), plate.topLeft, plate.size, CornerRadius(plate.height / 2))
        drawRoundRect(Color.White.copy(alpha = if (on) .55f + .4f * sin(t * 5f) else .25f), plate.topLeft, plate.size, CornerRadius(plate.height / 2), style = Stroke(if (on) 3f * density else 1.5f * density))
        // A small face for the player: a friendly round head, the computer has a little screen face.
        val face = Offset(plate.left + plate.height * .62f, plate.center.y); val fr = plate.height * .34f
        if (!two && who == 1) { drawRoundRect(Color(0xFFE8ECF2), face - Offset(fr, fr * .85f), Size(fr * 2, fr * 1.7f), CornerRadius(fr * .4f)); drawRoundRect(Color(0xFF243048), face - Offset(fr * .78f, fr * .62f), Size(fr * 1.56f, fr * 1.24f), CornerRadius(fr * .3f))
            val blink = if ((t % 3.2f) < .12f) .2f else 1f; for (sx in listOf(-1f, 1f)) drawRoundRect(Color(0xFF7FE0FF), face + Offset(sx * fr * .35f - fr * .1f, -fr * .2f * blink), Size(fr * .2f, fr * .4f * blink), CornerRadius(fr * .1f))
            drawLine(Color(0xFFE8ECF2), face - Offset(0f, fr * .85f), face - Offset(0f, fr * 1.15f), fr * .1f); drawCircle(Color(0xFFFFC94A), fr * .14f, face - Offset(0f, fr * 1.2f)) }
        else { val skin = if (who == 0) Color(0xFFF2C7A0) else Color(0xFFC98B5E); drawCircle(SafeBrush.radialGradient(listOf(skin.lit(.2f), skin, skin.lit(-.2f)), face - Offset(fr * .3f, fr * .3f), fr * 1.4f), fr, face)
            drawArc(if (who == 0) Color(0xFF6A3A1E) else Color(0xFF1E1410), 180f, 180f, true, face - Offset(fr, fr * 1.05f), Size(fr * 2, fr * 1.3f))
            val glad = on || s.over && s.winner == who
            for (sx in listOf(-1f, 1f)) drawCircle(Color(0xFF241A16), fr * .12f, face + Offset(sx * fr * .35f, fr * .05f))
            drawArc(Color(0xFF7A2A20), 20f, 140f, false, face + Offset(-fr * .3f, fr * (if (glad) .1f else .3f)), Size(fr * .6f, fr * (if (glad) .45f else .2f)), style = Stroke(fr * .1f, cap = StrokeCap.Round)) }
        boardWords(ink, if (on) (if (two || who == 0) "$name, your turn" else "Computer thinking") else name, Offset(face.x + fr * 1.6f, plate.center.y), 15f, Color.White, shadow = true, align = 0f)
        // The won pairs, a small fanned stack with the count on top.
        val stack = Offset(plate.right - plate.height * .9f, plate.center.y); val cw = plate.height * .55f; val chh = cw / MemoryDuelRatio * .8f
        val shown = min(s.pairs[who], 5)
        for (k in 0 until shown) rotate(-12f + k * 6f, stack) { drawMemoryDuelBack(s.deck, Rect(stack - Offset(cw / 2 - k * cw * .08f, chh / 2), Size(cw, chh)), cw * .12f) }
        if (shown == 0) drawRoundRect(Color.White.copy(alpha = .3f), stack - Offset(cw / 2, chh / 2), Size(cw, chh), CornerRadius(cw * .12f), style = Stroke(1.5f * density, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * density, 3 * density))))
        val badge = stack + Offset(cw * .55f, 0f); drawCircle(Color.White, plate.height * .26f, badge); drawCircle(col, plate.height * .26f, badge, style = Stroke(2f * density))
        boardWords(ink, "${s.pairs[who]}", badge, 15f, col.lit(-.3f))
    }
}

// ==================== HOW TO PLAY AND COVER ====================

private fun DrawScope.memoryDuelMoment(t: Float, ink: TextMeasurer, s: MemoryDuelState, faces: (Int) -> Float, taken: (Int) -> Float = { -9f }) {
    val lay = MemoryDuelLayout(size, s.cards.size); drawMemoryDuelTableTop(lay, Look.dark)
    val c = MemoryDuelScene(); c.clock = t; for (i in s.cards.indices) { c.face[i] = faces(i); c.takenAt[i] = taken(i); c.lift[i] = if (s.taken[i] >= 0) 1f else 0f }
    drawMemoryDuelPlay(lay, c, s, true, ink, "Red", "Blue")
}

private val MemoryDuelGuideBoard = MemoryDuel.deal(1, false, true, 7, 12, 1)

internal val MemoryDuelGuide = listOf(
    GuidePage("Turn two cards", "On your turn, touch any two cards to see their pictures.", 2.8f) { t, ink ->
        val s = MemoryDuelGuideBoard; val a = 4; val b = s.cards.indices.first { it != a && s.cards[it] != s.cards[a] }
        memoryDuelMoment(t, ink, s.copy(up = listOfNotNull(a.takeIf { t > .5f }, b.takeIf { t > 1.3f })), { i -> if (i == a) glide(t, .5f, .8f) else if (i == b) glide(t, 1.3f, 1.6f) else 0f })
        val lay = MemoryDuelLayout(size, 12); val tip = if (t < 1.1f) lay.card(a).center else lay.card(b).center; drawFinger(tip + Offset(0f, lay.ch * .2f), lay.cw * .7f, 1f, t in .45f..0.7f || t in 1.25f..1.5f)
    },
    GuidePage("A pair is yours", "Two the same: you keep them and go again.", 3f) { t, ink ->
        val s = MemoryDuelGuideBoard; val a = 1; val b = s.cards.indices.first { it != a && s.cards[it] == s.cards[a] }
        val took = t > 1.2f
        memoryDuelMoment(t, ink, s.copy(up = if (took) emptyList() else listOfNotNull(a.takeIf { t > .3f }, b.takeIf { t > .9f }), taken = s.taken.mapIndexed { i, x -> if (took && (i == a || i == b)) 0 else x }, pairs = listOf(if (took) 1 else 0, 0)),
            { i -> if (i == a) glide(t, .3f, .6f) else if (i == b) glide(t, .9f, 1.15f) else 0f }, { i -> if (took && (i == a || i == b)) 1.2f else -9f })
    },
    GuidePage("Remember the rest", "Different cards turn back and the other player goes. Watch where things are.", 3f) { t, ink ->
        val s = MemoryDuelGuideBoard; val a = 6; val b = s.cards.indices.first { it != a && s.cards[it] != s.cards[a] && it > 7 }
        val back = t > 2f
        memoryDuelMoment(t, ink, s.copy(up = if (back) emptyList() else listOf(a, b), turn = if (back) 1 else 0), { i -> if (i == a || i == b) (if (back) 1f - glide(t, 2f, 2.3f) else 1f) else 0f })
    },
    GuidePage("Most pairs wins", "Play the computer, which remembers more each level, or a friend across the table.", 2.6f) { t, ink ->
        val s = MemoryDuelGuideBoard; val mine = s.cards.indices.filter { s.cards[it] in s.cards.take(3).toSet() }; val theirs = s.cards.indices.filter { s.cards[it] == s.cards[3] && it !in mine }
        memoryDuelMoment(t, ink, s.copy(taken = s.taken.mapIndexed { i, x -> if (i in mine) 0 else if (i in theirs) 1 else x }, pairs = listOf(mine.size / 2, theirs.size / 2)), { 0f }, { i -> if (i in mine || i in theirs) -5f else -9f })
    }
)

internal fun DrawScope.drawMemoryDuelCover() {
    val h = min(size.width, size.height) * .86f; val c = center
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFF2E8A78), Color(0xFF14463C)), c, h * .55f), h * .5f, c)
    val cw = h * .34f; val chh = cw / MemoryDuelRatio
    rotate(-14f, c) { drawMemoryDuelCard(Rect(c + Offset(-cw * 1.05f, -chh * .5f), Size(cw, chh)), 0, 0, 1f, 0f, 0f, null, 0f, 0f) }
    rotate(12f, c) { drawMemoryDuelCard(Rect(c + Offset(cw * .05f, -chh * .5f), Size(cw, chh)), 0, 0, 1f, 0f, 0f, null, 0f, 0f) }
    rotate(-4f, c) { drawMemoryDuelCard(Rect(c + Offset(-cw * .5f, -chh * .38f), Size(cw, chh)), 2, 0, 0f, 0f, 0f, null, 0f, 0f) }
    for (k in 0 until 6) { val a = k * PI.toFloat() / 3 + .3f; val p = c + Offset(kotlin.math.cos(a), kotlin.math.sin(a)) * (h * .4f); drawCircle(Color(0xFFFFE27A), h * .015f, p) }
    drawCircle(Color.White.copy(alpha = .85f), h * .5f, c, style = Stroke(h * .022f))
}
