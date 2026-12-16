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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Undo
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
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.changedToUp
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
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.random.Random

@Composable
internal fun TileRummyGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { TilesTable(game, state, store, endless) }
}

/** Ink for the four colours, and a small mark under each number so colours can be told apart without colour. */
private val TilesInk = listOf(Color(0xFFD12F3B), Color(0xFF1F5FC4), Color(0xFFDD7F0E), Color(0xFF23262E))
private val TilesGood = Color(0xFF8BE0A4)
private val TilesBad = Color(0xFFFF6B6B)

/** Where everything is: faces along the top, the table in the middle, your wooden rack at the foot. */
private class TilesPlan(val size: Size, d: Density, val wide: Boolean, val players: Int, rackCount: Int) {
    val dp = d.density; val edge = 14 * dp; val r: Float; val seats: List<Offset>; val tw: Float; val th: Float; val rackTop: Float; val rackRect: Rect; val tableRect: Rect; val pool: Offset; val perRow: Int; val sortRight: Float
    init {
        val w = size.width; val h = size.height
        r = minOf(if (wide) h * .06f else w * .06f, 24 * dp)
        val n = players - 1; seats = List(n) { i -> Offset(w * (if (n == 1) .44f else (if (wide) .28f else .14f) + (if (wide) .4f else .6f) * i / (n - 1f)), edge + r * 1.05f) }
        val room = (if (wide) minOf(w * .72f, h * 1.5f) else w) - 2 * edge - 24 * dp
        perRow = maxOf(if (wide) 14 else 10, ceil(rackCount / 2f).toInt()); tw = minOf(48 * dp, room / perRow, h * .075f); th = tw * 1.32f
        val rackH = th * 2 + 22 * dp; rackTop = h - edge - rackH
        rackRect = Rect(Offset((w - (perRow * tw + 24 * dp)) / 2, rackTop), Size(perRow * tw + 24 * dp, rackH))
        val top = edge + r * 1.05f + parlourSeatFoot(r, dp) + 6 * dp
        tableRect = Rect(Offset(edge, top), Size(w - 2 * edge, rackTop - top - 42 * dp))
        pool = Offset(w - edge - r * 1.4f, edge + r * 1.1f); sortRight = edge + 112 * dp
    }
    /** Upper left corner of rack tile [i] of [n]. */
    fun rackAt(i: Int, n: Int): Offset { val row = if (i < perRow) 0 else 1; val k = if (row == 0) i else i - perRow; val inRow = if (row == 0) minOf(n, perRow) else n - perRow
        val x0 = rackRect.center.x - inRow * tw / 2; return Offset(x0 + k * tw, rackRect.top + 8 * dp + row * (th + 8 * dp)) }

    /** The table laid out row by row: each set's tiles, and the size of a tile there. */
    fun table(sets: List<List<Int>>, extra: Boolean): Pair<List<List<Offset>>, Float> {
        var t = minOf(tw * .92f, 40 * dp)
        while (true) {
            val h = t * 1.32f; val gap = t * .42f; val rowH = h + t * .32f; val out = ArrayList<List<Offset>>(); var x = tableRect.left; var y = tableRect.top; var ok = true
            for (s in sets + if (extra) listOf(listOf(-1, -1, -1)) else emptyList()) {
                val w = s.size * t; if (x > tableRect.left && x + w > tableRect.right) { x = tableRect.left; y += rowH }
                if (y + h > tableRect.bottom) ok = false
                out += List(s.size) { Offset(x + it * t, y) }; x += w + gap
            }
            if (ok || t < 12 * dp) return (if (extra) out.dropLast(1) else out) to t
            t *= .92f
        }
    }
}

/** Every tile glides to where it belongs; frames run only while something moves. */
private class TilesFlow {
    class One(var x: Float, var y: Float, var s: Float) { var tx = x; var ty = y; var ts = s; var held = false; var wait = 0f; var z = 0 }
    val all = HashMap<Int, One>(); var frame by mutableStateOf(0L); var kick by mutableStateOf(0); var moving = false
    fun place(id: Int, at: Offset, size: Float, z: Int, wait: Float = 0f, jump: Boolean = false, from: Offset? = null) {
        val o = all.getOrPut(id) { One(at.x, at.y, size) }; if (o.held) return
        if (from != null) { o.x = from.x; o.y = from.y; o.s = size * .4f }
        if (o.tx == at.x && o.ty == at.y && o.ts == size && o.z == z && from == null && !jump) return
        o.tx = at.x; o.ty = at.y; o.ts = size; o.z = z; o.wait = wait; if (jump) { o.x = at.x; o.y = at.y; o.s = size }; if (!moving) kick++; moving = true; frame++ }
    fun hold(id: Int, at: Offset) { all[id]?.let { it.held = true; it.x = at.x; it.y = at.y; frame++ } }
    fun drop(id: Int) { all[id]?.let { it.held = false }; if (!moving) kick++; moving = true; frame++ }
    fun step(dt: Float): Boolean {
        var busy = false; val k = 1f - exp(-dt * 16f)
        for (o in all.values) { if (o.held) continue; if (o.wait > 0f) { o.wait -= dt; busy = true; continue }
            o.x += (o.tx - o.x) * k; o.y += (o.ty - o.y) * k; o.s += (o.ts - o.s) * k
            if (kotlin.math.abs(o.tx - o.x) + kotlin.math.abs(o.ty - o.y) > .5f || kotlin.math.abs(o.ts - o.s) > .3f) busy = true else { o.x = o.tx; o.y = o.ty; o.s = o.ts } }
        moving = busy; frame++; return busy
    }
}

@Composable
private fun TilesTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<TilesState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && (it.phase == TilesPhase.SETUP || it.racks.size == it.players && it.racks.flatten().size + it.pool.size + it.table.flatten().size == 106) && !Tiles.matchOver(it) }
    var now by remember(session) { mutableStateOf(saved?.let { if (it.phase == TilesPhase.PLAY && it.turn == 0) Tiles.undo(it) else it } ?: Tiles.new(level, endless, Random.nextLong())) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { if (now.phase == TilesPhase.PLAY && now.turn == 0) Tiles.undo(now) else now }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(160); val flow = remember(session) { TilesFlow() }; val sparks = remember(session) { Sparks() }
    var sel by remember(session) { mutableStateOf<Int?>(null) }; var hint by remember(session) { mutableStateOf<List<Int>>(emptyList()) }; var panel by remember(session) { mutableStateOf(saved?.phase == TilesPhase.OVER) }
    var note by remember(session) { mutableStateOf<String?>(null) }; var byNumber by remember(session) { mutableStateOf(false) }; var dealing by remember(session) { mutableStateOf(false) }
    var plan by remember(session) { mutableStateOf<TilesPlan?>(null) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var held by remember(session) { mutableStateOf<Int?>(null) }; val bubbles = remember(session) { mutableStateListOf<Pair<Int, String>>() }
    val faces = remember(level, endless) { val l = if (endless) 1 else level; listOf((l + 3) % 6, (l + 5) % 6, (l + 1) % 6) }
    val skill = if (endless) .7f else TilesBot.skill(level)
    fun nameOf(p: Int) = if (p == 0) "You" else CasinoRivals[faces[p - 1]].name
    val yours = now.phase == TilesPhase.PLAY && now.turn == 0 && !dealing

    fun say(who: Int, text: String) { bubbles.removeAll { it.first == who }; val b = who to text; bubbles += b; scope.launch { tablePause(1600); bubbles.remove(b) } }
    fun tell(text: String) { note = text; scope.launch { tablePause(2600); if (note == text) note = null } }
    fun mine() = now.phase == TilesPhase.PLAY && now.turn == 0 && !dealing
    fun move(t: Int, to: Int) {
        if (!mine()) return; val next = Tiles.move(now, t, to); if (next === now) { if (!Tiles.movable(now, t)) tell("First lay ${Tiles.OPENING} from your rack"); store.playTap(); return }
        hint = emptyList(); store.playClip("tile_set.wav", 0, .55f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); now = next; sel = null
    }
    fun finish() {
        if (!mine()) return; val why = Tiles.problem(now)
        if (why != null) { tell(why); store.playClip("sugar_no.wav", 0, .3f); return }
        val laid = Tiles.laid(now).size; val opening = !now.opened[0]
        haptic.performHapticFeedback(HapticFeedbackType.LongPress); store.playClip("tile_trio.wav", 0, .6f); now = Tiles.done(now); hint = emptyList(); sel = null
        if (opening) cheer = "First sets laid!" else if (laid >= 4) cheer = "$laid tiles!"
        scope.launch { tablePause(1100); if (cheer != null && now.phase != TilesPhase.OVER) cheer = null }
    }
    fun drawOne() { if (!mine()) return; store.playClip("tile_lift.wav", 0, .5f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); now = Tiles.draw(now); hint = emptyList(); sel = null }
    fun undoTurn() { if (!mine() || Tiles.laid(now).isEmpty() && now.table == now.startTable) return; store.playClip("tile_lift.wav", 0, .4f); now = Tiles.undo(now); sel = null }
    fun help() {
        if (!mine()) return; now = now.copy(hints = now.hints + 1); store.playTap()
        val base = Tiles.undo(now); val r = TilesBot.turn(TilesBot.view(base, 0), 1f, CardRandom(now.step.toLong()))
        if (r == null) { tell(if (!now.opened[0]) "No ${Tiles.OPENING} yet: draw a tile" else "Nothing fits: draw a tile"); hint = emptyList(); return }
        hint = base.racks[0] - r.second.toSet(); tell("The glowing tiles can be laid"); scope.launch { tablePause(4000); hint = emptyList() }
    }
    fun start(players: Int? = null) { panel = false; scope.launch { now = Tiles.deal(if (players != null) Tiles.seat(now, players) else now); dealing = true; store.playClip("tile_trio.wav", 0, .4f); repeat(7) { tablePause(90); store.playClip("tile_set.wav", it, .3f) }; tablePause(500); dealing = false } }

    LaunchedEffect(flow, flow.kick) { var last = withFrameNanos { it }; while (flow.moving) { val t = withFrameNanos { it }; flow.step(((t - last) / 1e9f).coerceIn(0f, .05f)); last = t } }
    LaunchedEffect(session, now.step, dealing, finished) {
        val s = now; if (dealing || finished || s.phase != TilesPhase.PLAY || s.turn == 0) return@LaunchedEffect
        tablePause(850)
        val next = withContext(Dispatchers.Default) { TilesBot.act(s, skill, CardRandom(s.luck * 17 + s.step)) }
        if (now !== s) return@LaunchedEffect
        val laid = next.lastPlayed.size; val p = s.turn
        if (laid > 0) { store.playClip("tile_trio.wav", 0, .5f); if (!s.opened[p]) say(p, "My first sets!") else if (laid >= 3) say(p, "$laid tiles") } else { store.playClip("tile_lift.wav", 0, .35f); if (s.pool.isEmpty()) say(p, "I pass") }
        now = next
    }
    LaunchedEffect(session, now.round, now.phase) {
        val s = now; if (s.phase != TilesPhase.OVER || finished || panel) return@LaunchedEffect
        tablePause(600)
        if (s.winner == 0) { store.playClip("marimba_win_note.wav", 6, .42f); cheer = "Rack cleared!"; plan?.let { p -> sparks.burst(p.rackRect.center, Color(0xFFFFD36B), p.tw * 2.5f, 20, 1.2f) } } else { store.playEffect(FoleyEffect.WOOD_THUD); cheer = "${nameOf(s.winner)} cleared the rack" }
        tablePause(1400); cheer = null
        if (endless) store.updateVaultBestScore(game, s.roundsWon)
        if (Tiles.matchOver(s)) {
            val win = Tiles.youWon(s); val best = s.scores.indices.maxBy { s.scores[it] }
            cheer = if (win) "You win the match!" else "${nameOf(best)} wins the match"; if (win) store.playEffect(FoleyEffect.SUGAR_WIN); tablePause(1400); cheer = null; finished = true
            if (win) store.recordVaultWin(game, (s.scores[0] + 100).coerceAtLeast(1), "Level $level won!", Tiles.stars(s)) else store.recordVaultLoss(game, "${nameOf(best)} scored most", "You finished on ${s.scores[0]}. Lay sets early and keep jokers for the end.")
        } else panel = true
    }

    CardRoom(
        top = { m, wide -> SlimGoal(m, if (endless) "Endless · rounds won ${now.roundsWon}" else "Level $level · round ${now.round.coerceAtLeast(1)} of ${Tiles.rounds(level)}", null, if (now.scores.isEmpty()) emptyList() else listOf("you" to "${now.scores[0]}", "pool" to "${now.pool.size}"), wide) },
        tools = { m, wide ->
            ToolGrid(m, wide, { ToolTile(it, Icons.Rounded.Check, "Done", active = yours && Tiles.problem(now) == null, ready = yours && Tiles.laid(now).isNotEmpty()) { finish() } },
                { ToolTile(it, Icons.Rounded.Add, if (now.phase == TilesPhase.PLAY && now.pool.isEmpty()) "Pass" else "Draw", ready = yours) { drawOne() } },
                { ToolTile(it, Icons.Rounded.Undo, "Undo", ready = yours && (Tiles.laid(now).isNotEmpty() || now.table != now.startTable)) { undoTurn() } },
                { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", active = hint.isNotEmpty(), ready = yours) { help() } },
                { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, now.phase == TilesPhase.SETUP || now.phase == TilesPhase.OVER) })
        }
    ) { wide ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val area = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()); val density = LocalDensity.current; val rackN = now.racks.getOrNull(0)?.size ?: 14
            val here = remember(area, density, wide, now.players, rackN > 20, rackN > 28) { TilesPlan(area, density, wide, now.players, rackN) }
            val focus = remember { FocusRequester() }; val shown = remember(flow) { arrayOfNulls<Any>(4) }
            val (spots, tt) = here.table(now.table, held != null || sel != null)
            val rack = if (byNumber) Tiles.sortRack(now.racks.getOrElse(0) { emptyList() }, true) else now.racks.getOrElse(0) { emptyList() }
            SideEffect {
                plan = here
                if (shown[0] !== now || shown[1] !== here || shown[2] != byNumber || shown[3] != held) {
                    val jump = shown[0] == null || shown[1] !== here; val fresh = dealing && (shown[0] as? TilesState)?.round != now.round
                    tilesPlace(flow, here, now, rack, spots, tt, jump, fresh)
                    shown[0] = now; shown[1] = here; shown[2] = byNumber; shown[3] = held
                }
            }
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            val pulse = if (hint.isNotEmpty() || sel != null) rememberInfiniteTransition().animateFloat(.35f, 1f, infiniteRepeatable(tween(560, easing = LinearEasing), RepeatMode.Reverse)) else null
            val think = if (now.turn != 0 && now.phase == TilesPhase.PLAY) rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Reverse)) else null
            val latest by rememberUpdatedState(now); val selNow by rememberUpdatedState(sel); val tableNow by rememberUpdatedState(spots to tt); val rackNow by rememberUpdatedState(rack)
            ParlourFelt(ParlourCloth.WALNUT, Modifier.fillMaxSize(), markAt = Offset(.5f, here.tableRect.center.y / area.height), mark = { c, r, col -> tilesMark(c, r, col) })
            Box(
                Modifier.fillMaxSize().semantics { contentDescription = tilesWords(now, ::nameOf) }.focusRequester(focus).onKeyEvent { e -> if (e.type != KeyEventType.KeyDown) false else when (e.key) {
                    Key.Enter -> { finish(); true }; Key.D -> { drawOne(); true }; Key.U -> { undoTurn(); true }; Key.H -> { help(); true }; Key.S -> { byNumber = !byNumber; true }
                    Key.N -> { sel?.let { move(it, latest.table.size) }; true }
                    Key.DirectionLeft, Key.DirectionRight -> { val r = rackNow; if (r.isNotEmpty()) { val i = r.indexOf(sel); sel = r[((if (i < 0) 0 else i + if (e.key == Key.DirectionLeft) -1 else 1) + r.size) % r.size]; store.playClip("tile_lift.wav", 0, .25f) }; true }
                    else -> false } }.focusable()
                    .pointerInput(here) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); val s = latest; if (s.phase != TilesPhase.PLAY) return@awaitEachGesture
                            val (sp, t) = tableNow; val r = rackNow
                            if ((down.position - here.pool).getDistance() < here.r * 1.4f) { drawOne(); return@awaitEachGesture }
                            var tile: Int? = null; var home = Offset.Zero; var size = t
                            r.forEachIndexed { i, id -> val a = here.rackAt(i, r.size); if (Rect(a, Size(here.tw, here.th)).contains(down.position)) { tile = id; home = a; size = here.tw } }
                            if (tile == null) s.table.forEachIndexed { si, set -> set.forEachIndexed { k, id -> val a = sp.getOrNull(si)?.getOrNull(k) ?: return@forEachIndexed; if (Rect(a, Size(t, t * 1.32f)).contains(down.position)) { tile = id; home = a; size = t } } }
                            if (tile == null) {
                                // Tap on a set or on free table with a tile chosen.
                                val chosen = selNow ?: return@awaitEachGesture
                                val target = tilesTarget(here, s, sp, t, down.position); if (target != null) move(chosen, target)
                                return@awaitEachGesture
                            }
                            val id = tile!!; if (!mine()) return@awaitEachGesture
                            down.consume(); var moved = false; var at = down.position; var lost = false
                            while (true) {
                                val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id }; if (ch == null) { lost = true; break }; ch.consume(); at = ch.position
                                if (!moved && (at - down.position).getDistance() > 8.dp.toPx()) { if (!Tiles.movable(latest, id)) { tell("First lay ${Tiles.OPENING} from your rack"); return@awaitEachGesture }; moved = true; held = id; store.playClip("tile_lift.wav", 0, .35f) }
                                if (moved) flow.hold(id, home + (at - down.position))
                                if (ch.changedToUp() || !ch.pressed) break
                            }
                            if (!moved) { if (!lost) { if (selNow == id) sel = null else if (selNow != null && id !in r) { val si = latest.table.indexOfFirst { id in it }; move(selNow!!, si) } else { sel = id; store.playClip("tile_lift.wav", 0, .3f) } }; return@awaitEachGesture }
                            flow.drop(id); held = null; if (lost) return@awaitEachGesture
                            val mid = home + (at - down.position) + Offset(size / 2, size * .66f)
                            val target = if (here.rackRect.inflate(10 * here.dp).contains(mid)) -1 else tilesTarget(here, latest, sp, t, mid)
                            if (target != null && !(target == -1 && id in latest.racks[0])) move(id, target) else tilesPlace(flow, here, latest, rackNow, sp, t, false, false)
                        }
                    }
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    flow.frame
                    tilesRackWood(here, byNumber, ink)
                    tilesPool(here.pool, here.r, now.pool.size, yours, ink)
                    // Sets on the table: a soft band, green when good, red when not yet.
                    for ((i, set) in now.table.withIndex()) { val a = spots.getOrNull(i) ?: continue; if (a.isEmpty()) continue; val ok = Tiles.valid(set); val fresh = set.any { it in now.lastPlayed }
                        drawRoundRect(if (ok) (if (fresh) TilesGood.copy(alpha = .35f) else Color.Black.copy(alpha = .14f)) else TilesBad.copy(alpha = .45f), a.first() - Offset(3 * here.dp, 3 * here.dp), Size(set.size * tt + 6 * here.dp, tt * 1.32f + 6 * here.dp), CornerRadius(tt * .22f)) }
                    if ((held != null || sel != null) && yours) { val (sp2, _) = here.table(now.table + listOf(listOf(-1, -1, -1)), false); sp2.lastOrNull()?.firstOrNull()?.let { g -> drawRoundRect(Color.White.copy(alpha = .5f), g, Size(tt * 3, tt * 1.32f), CornerRadius(tt * .18f), style = Stroke(2 * here.dp, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8 * here.dp, 6 * here.dp)))); tilesCentred("New set", g + Offset(tt * 1.5f, tt * .66f), tt * .28f, Color.White, ink) } }
                    // Tiles: table, then rack, the one in the hand last.
                    val order = flow.all.entries.filter { (id, _) -> id in rack || now.table.any { id in it } }.sortedBy { (id, o) -> if (id == held) 9999 else o.z }
                    for ((id, o) in order) {
                        val glow = when { id in hint -> pulse?.value ?: .8f; id == sel -> .9f; id in now.lastPlayed && now.turn != 0 -> .0f; else -> 0f }
                        tilesDraw(Offset(o.x, o.y), o.s, id, ink, lift = if (id == held) 1f else if (id == sel) .5f else 0f, glow = glow, fresh = id in now.lastPlayed && now.table.any { id in it })
                    }
                    for (p in 1 until now.players) { val n = now.racks.getOrNull(p)?.size ?: 0
                        parlourSeat(faces[p - 1], here.seats[p - 1], here.r, nameOf(p), if (now.phase == TilesPhase.SETUP) CasinoRivals[faces[p - 1]].style else "$n tiles" + if (now.opened.getOrElse(p) { false }) "" else " · not out yet", ink,
                            mood = if (now.phase == TilesPhase.OVER) (if (now.winner == p) 1f else -.2f) else if (n <= 3) .6f else 0f, think = if (now.turn == p) think?.value ?: 0f else 0f, active = if (now.turn == p && now.phase == TilesPhase.PLAY) 1f else 0f, accent = Color(0xFFFFD9A0)) }
                    for ((who, text) in bubbles) here.seats.getOrNull(who - 1)?.let { at -> parlourBubble(text, at + Offset(0f, -here.r * 1.5f), at, 1f, ink) }
                    tilesStatus(here, now, yours, note, ::nameOf, ink)
                }
            }
            if (now.racks.isNotEmpty()) Box(Modifier.offset { androidx.compose.ui.unit.IntOffset(here.edge.toInt(), (here.rackTop - 46 * here.dp).toInt()) }.width(104.dp)) {
                LookChip(if (byNumber) "By number" else "By colour", byNumber, Modifier.fillMaxWidth()) { byNumber = !byNumber; store.playClip("tile_lift.wav", 0, .3f) } }
            SparkLayer(sparks, Modifier.fillMaxSize()); Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            AnimatedVisibility(now.phase == TilesPhase.SETUP, Modifier.align(Alignment.Center), enter = scaleIn(spring(.65f, 380f), .8f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) { TilesSeats(now.players, endless, level) { start(it) } }
            AnimatedVisibility(panel && now.phase == TilesPhase.OVER, Modifier.align(Alignment.Center), enter = scaleIn(spring(.65f, 380f), .8f) + fadeIn(), exit = scaleOut(tween(120), .9f) + fadeOut(tween(120))) { TilesPanel(now, ::nameOf) { start() } }
        }
    }
}

/** Where a tile dropped at [at] goes: the set under it, a new set, or nowhere. */
private fun tilesTarget(p: TilesPlan, s: TilesState, spots: List<List<Offset>>, t: Float, at: Offset): Int? {
    for ((i, set) in s.table.withIndex()) { val a = spots.getOrNull(i) ?: continue; if (a.isEmpty()) continue; if (Rect(a.first(), Size(set.size * t, t * 1.32f)).inflate(t * .45f).contains(at)) return i }
    return if (p.tableRect.inflate(8 * p.dp).contains(at)) s.table.size else null
}

private fun tilesPlace(flow: TilesFlow, p: TilesPlan, s: TilesState, rack: List<Int>, spots: List<List<Offset>>, t: Float, jump: Boolean, fresh: Boolean) {
    rack.forEachIndexed { i, id -> flow.place(id, p.rackAt(i, rack.size), p.tw, 500 + i, if (fresh) i * .05f else 0f, jump && !fresh, if (fresh) p.pool else null) }
    s.table.forEachIndexed { si, set -> set.forEachIndexed { k, id -> spots.getOrNull(si)?.getOrNull(k)?.let { flow.place(id, it, t, 100 + si * 14 + k, 0f, jump) } } }
    // Tiles in other racks and the pool rest behind the faces and the pool.
    for (q in 1 until s.players) s.racks.getOrNull(q)?.forEach { id -> flow.place(id, p.seats[q - 1] - Offset(p.tw * .3f, 0f), p.tw * .3f, 0, 0f, jump) }
    for (id in s.pool) flow.place(id, p.pool - Offset(p.tw * .2f, p.tw * .2f), p.tw * .4f, 0, 0f, jump || fresh)
}

/** One tile: ivory with a bevel, the number in its colour with a small mark under it; a joker shows a laughing face. */
private fun DrawScope.tilesDraw(at: Offset, w: Float, id: Int, ink: TextMeasurer, lift: Float = 0f, glow: Float = 0f, fresh: Boolean = false) {
    val h = w * 1.32f; val r = CornerRadius(w * .16f); val up = lift * w * .12f; val a = at - Offset(0f, up)
    if (glow > .01f) for (i in 0..2) { val g = w * (.05f + .05f * i); drawRoundRect(Color(0xFFFFE27A).copy(alpha = glow * (.8f - i * .25f)), a - Offset(g, g), Size(w + 2 * g, h + 2 * g), CornerRadius(w * .16f + g)) }
    drawRoundRect(Color.Black.copy(alpha = .28f + .12f * lift), a + Offset(w * .03f, w * .07f + up * .5f), Size(w, h), r)
    drawRoundRect(Color(0xFFD9CBB0), a + Offset(0f, w * .05f), Size(w, h), r)
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFFDF6), if (fresh) Color(0xFFF4ECD2) else Color(0xFFF1E7D2)), a.y, a.y + h), a, Size(w, h * .97f), r)
    drawRoundRect(Color.White.copy(alpha = .7f), a + Offset(w * .08f, w * .06f), Size(w * .84f, w * .06f), CornerRadius(w * .03f))
    if (Tiles.joker(id)) { tilesJokerFace(a + Offset(w / 2, h * .48f), w * .36f, if (id == 104) TilesInk[0] else TilesInk[3]); return }
    val c = TilesInk[Tiles.colour(id)]; val n = Tiles.number(id)
    tilesCentred("$n", a + Offset(w / 2, h * .42f), w * .46f, c, ink)
    tilesMarkOf(Tiles.colour(id), a + Offset(w / 2, h * .78f), w * .09f, c)
}
private fun DrawScope.tilesCentred(text: String, c: Offset, cap: Float, colour: Color, ink: TextMeasurer) {
    val m = ink.measure(text, TextStyle(colour, fontSize = (cap / .72f / density).sp / fontScale, fontWeight = FontWeight.Black)); drawText(m, topLeft = c - Offset(m.size.width / 2f, m.size.height / 2f))
}
/** Circle, square, triangle, diamond: one mark per colour. */
private fun DrawScope.tilesMarkOf(colour: Int, c: Offset, r: Float, col: Color) = when (colour) {
    0 -> drawCircle(col, r, c)
    1 -> drawRect(col, c - Offset(r * .85f, r * .85f), Size(r * 1.7f, r * 1.7f))
    2 -> drawPath(Path().apply { moveTo(c.x, c.y - r * 1.05f); lineTo(c.x + r * 1.1f, c.y + r * .85f); lineTo(c.x - r * 1.1f, c.y + r * .85f); close() }, col)
    else -> drawPath(Path().apply { moveTo(c.x, c.y - r * 1.15f); lineTo(c.x + r, c.y); lineTo(c.x, c.y + r * 1.15f); lineTo(c.x - r, c.y); close() }, col)
}
private fun DrawScope.tilesJokerFace(c: Offset, r: Float, col: Color) {
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFE08A), Color(0xFFF2B33A)), c - Offset(r * .3f, r * .3f), r * 1.4f), r, c); drawCircle(col, r, c, style = Stroke(r * .1f))
    drawCircle(Color(0xFF2B2030), r * .13f, c + Offset(-r * .36f, -r * .2f)); drawCircle(Color(0xFF2B2030), r * .13f, c + Offset(r * .36f, -r * .2f))
    drawArc(Color(0xFF2B2030), 20f, 140f, false, c - Offset(r * .5f, r * .25f), Size(r, r * .85f), style = Stroke(r * .12f, cap = StrokeCap.Round))
    drawCircle(col, r * .14f, c + Offset(0f, -r * 1.12f)); drawCircle(col, r * .14f, c + Offset(-r * .8f, -r * .85f)); drawCircle(col, r * .14f, c + Offset(r * .8f, -r * .85f))
}

/** The wooden rack: two shelves, grain, and the word Sort on its end. */
private fun DrawScope.tilesRackWood(p: TilesPlan, byNumber: Boolean, ink: TextMeasurer) {
    val r = p.rackRect; val dp = p.dp
    drawRoundRect(Color.Black.copy(alpha = .3f), r.topLeft + Offset(0f, 5 * dp), r.size, CornerRadius(10 * dp))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFB27744), Color(0xFF6E4220)), r.top, r.bottom), r.topLeft, r.size, CornerRadius(10 * dp))
    for (i in 0 until 9) { val y = r.top + r.height * (i + .5f) / 9f; drawLine(Color(0xFF4E2C12).copy(alpha = .16f), Offset(r.left + 8 * dp, y), Offset(r.right - 8 * dp, y + ((i * 7) % 5 - 2) * dp), 1.2f * dp) }
    for (row in 0..1) { val y = r.top + 8 * dp + row * (p.th + 8 * dp) + p.th + 1 * dp; drawRoundRect(Color(0xFF4A2810), Offset(r.left + 6 * dp, y), Size(r.width - 12 * dp, 5 * dp), CornerRadius(2.5f * dp)); drawLine(Color(0xFFE0A86E).copy(alpha = .6f), Offset(r.left + 8 * dp, y), Offset(r.right - 8 * dp, y), 1 * dp) }
    drawRoundRect(Color(0xFFE8B57A).copy(alpha = .4f), r.topLeft + Offset(2 * dp, 2 * dp), Size(r.width - 4 * dp, 3 * dp), CornerRadius(2 * dp))
}

/** The pool: a cloth bag of tiles with how many are left. */
private fun DrawScope.tilesPool(c: Offset, r: Float, n: Int, yours: Boolean, ink: TextMeasurer) {
    val bag = Path().apply { moveTo(c.x - r * .95f, c.y + r * .9f); cubicTo(c.x - r * 1.25f, c.y - r * .1f, c.x - r * .6f, c.y - r * .55f, c.x - r * .3f, c.y - r * .75f); lineTo(c.x + r * .3f, c.y - r * .75f); cubicTo(c.x + r * .6f, c.y - r * .55f, c.x + r * 1.25f, c.y - r * .1f, c.x + r * .95f, c.y + r * .9f); close() }
    drawPath(bag, Color.Black.copy(alpha = .3f))
    withTransform({ translate(0f, -r * .08f) }) { drawPath(bag, Brush.verticalGradient(listOf(Color(0xFF7C2E3E), Color(0xFF4A1422)), c.y - r, c.y + r)); drawPath(bag, Color(0xFFE8B86A), style = Stroke(r * .06f)) }
    drawLine(Color(0xFFE8B86A), c + Offset(-r * .38f, -r * .8f), c + Offset(r * .38f, -r * .8f), r * .12f, StrokeCap.Round)
    tilesCentred("$n", c + Offset(0f, r * .22f), r * .5f, Color(0xFFFFF1D6), ink)
}

private fun DrawScope.tilesStatus(p: TilesPlan, s: TilesState, yours: Boolean, note: String?, name: (Int) -> String, ink: TextMeasurer) {
    if (s.phase == TilesPhase.SETUP || s.racks.isEmpty()) return
    val line = note ?: when {
        s.phase == TilesPhase.OVER -> if (s.winner == 0) "You cleared your rack" else "${name(s.winner)} cleared the rack"
        !yours -> if (s.turn == 0) "Dealing the tiles" else "${name(s.turn)} is thinking"
        !s.opened[0] -> if (Tiles.laid(s).isEmpty()) "Lay sets worth ${Tiles.OPENING}, or draw" else "Your sets: ${s.table.filter { set -> set.all { it in Tiles.laid(s) } }.sumOf { Tiles.value(it).coerceAtLeast(0) }} of ${Tiles.OPENING}"
        Tiles.laid(s).isEmpty() -> "Drag tiles to the table, or draw"
        Tiles.problem(s) == null -> "Looks good: tap Done"
        else -> "Fix the red sets, or Undo"
    }
    parlourPill(line, Offset((p.size.width + p.sortRight) / 2, p.rackTop - 24 * p.dp), ink, if (note != null) Color(0xFFFFE3D6) else Look.Cream, if (note != null) Color(0xFF4A2410) else Look.Ink)
}

/** A compass rose of fine lines in the leather. */
private fun DrawScope.tilesMark(c: Offset, r: Float, col: Color) {
    drawCircle(col, r, c, style = Stroke(r * .012f)); drawCircle(col, r * .93f, c, style = Stroke(r * .006f))
    for (i in 0 until 4) { val a = i * 90f; val tip = polar(c, a, r * .85f); val l = polar(c, a + 45f, r * .16f); val rr = polar(c, a - 45f, r * .16f)
        drawPath(Path().apply { moveTo(tip.x, tip.y); lineTo(l.x, l.y); lineTo(c.x, c.y); lineTo(rr.x, rr.y); close() }, col.copy(alpha = col.alpha * .6f)) }
}

@Composable
private fun TilesSeats(players: Int, endless: Boolean, level: Int, go: (Int) -> Unit) {
    var n by remember { mutableStateOf(players) }
    ParlourPanel("Tile Rummy", "You and ${n - 1} computer ${if (n == 2) "player" else "players"}. ${if (endless) "Round after round." else "${Tiles.rounds(level)} rounds; most points wins."}") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (k in 2..4) LookChip("$k", n == k, Modifier.weight(1f)) { n = k } }
        LookButton("Deal the tiles", Modifier.fillMaxWidth(), height = 50.dp) { go(n) }
    }
}

@Composable
private fun TilesPanel(s: TilesState, name: (Int) -> String, next: () -> Unit) {
    val over = Tiles.matchOver(s)
    ParlourPanel(if (s.winner == 0) "You cleared your rack!" else "${name(s.winner)} cleared the rack", "Everyone else loses what is left on their rack; the winner gains it all. Jokers count 30.") {
        ParlourScores(listOf("", "Left", "Round", "Total"), List(s.players) { p -> listOf(name(p), "${s.racks[p].size}", "${if (s.gained[p] > 0) "+" else ""}${s.gained[p]}", "${s.scores[p]}") }, mark = 0)
        Text(if (s.endless) "Rounds won: ${s.roundsWon}" else "Round ${s.round} of ${Tiles.rounds(s.level)}", fontSize = 13.sp, color = Look.InkSoft)
        LookButton(if (over) "New match" else "Next round", Modifier.fillMaxWidth(), height = 50.dp) { next() }
    }
}

private fun tilesWords(s: TilesState, name: (Int) -> String) = buildString {
    val colours = listOf("red", "blue", "orange", "black")
    fun w(t: Int) = if (Tiles.joker(t)) "joker" else "${colours[Tiles.colour(t)]} ${Tiles.number(t)}"
    append("Tile rummy. "); if (s.racks.isEmpty()) { append("Choose how many players."); return@buildString }
    append("${s.table.size} sets on the table. "); s.table.forEach { append(it.joinToString(transform = ::w)); append(". ") }
    append("Your rack: ${s.racks[0].joinToString(transform = ::w)}. "); append(if (s.turn == 0) "Your turn." else "${name(s.turn)} is playing.")
}

// ==================== HOW TO PLAY ====================

private fun DrawScope.tilesCloth() { drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF9C6A48), Color(0xFF55321E)), Offset(size.width * .4f, size.height * .3f), size.maxDimension * .8f), size = size, cornerRadius = CornerRadius(size.height * .08f)) }
private fun tilesId(colour: Int, n: Int) = colour * 13 + n - 1

internal val TileRummyGuide = listOf(
    GuidePage("Runs and groups", "A run is three or more numbers in a row of one colour. A group is one number in three or four colours.", 3.4f) { t, ink ->
        tilesCloth(); val w = size.width * .11f; val k = parlourEase(t, .4f, 1.1f)
        listOf(tilesId(1, 4), tilesId(1, 5), tilesId(1, 6), tilesId(1, 7)).forEachIndexed { i, id -> tilesDraw(Offset(size.width * .08f + i * w, size.height * .18f), w, id, ink) }
        listOf(tilesId(0, 9), tilesId(2, 9), tilesId(3, 9)).forEachIndexed { i, id -> tilesDraw(Offset(size.width * .56f + i * w, size.height * .18f + (if (i == 2) (1 - k) * size.height * .35f else 0f)), w, id, ink, lift = if (i == 2) parlourHump(k) else 0f) }
    },
    GuidePage("First sets: 30 points", "Your first turn on the table must lay sets from your own rack adding up to 30 or more.", 3.4f) { t, ink ->
        tilesCloth(); val w = size.width * .12f; val n = (t * 2.2f).toInt().coerceAtMost(6)
        val ids = listOf(tilesId(0, 10), tilesId(1, 10), tilesId(3, 10), tilesId(2, 1), tilesId(2, 2), tilesId(2, 3))
        for (i in 0 until n) tilesDraw(Offset(size.width * .08f + i * w + (if (i >= 3) w * .4f else 0f), size.height * .25f), w, ids[i], ink)
        clothWords(if (n >= 6) "36" else "${listOf(0, 10, 20, 30, 31, 33, 36)[n]}", Offset(size.width * .5f, size.height * .78f), size.width * .08f, if (n >= 3) Color(0xFFB6F0C6) else Color.White, ink)
    },
    GuidePage("Rearrange the table", "Once you are out, move any tiles on the table to fit yours in. Every set must be good when you tap Done.", 3.8f) { t, ink ->
        tilesCloth(); val w = size.width * .11f; val k = parlourEase(t, .6f, 1.5f)
        listOf(tilesId(0, 5), tilesId(0, 6), tilesId(0, 7), tilesId(0, 8)).forEachIndexed { i, id -> tilesDraw(Offset(size.width * .1f + i * w + (if (i == 3) k * w * 3.3f else 0f), size.height * .2f + (if (i == 3) k * size.height * .3f else 0f)), w, id, ink, lift = if (i == 3) parlourHump(k) else 0f) }
        listOf(tilesId(1, 8), tilesId(3, 8)).forEachIndexed { i, id -> tilesDraw(Offset(size.width * .55f + i * w, size.height * .5f), w, id, ink) }
    },
    GuidePage("Jokers and Undo", "A joker stands for any tile. Undo puts the table back as your turn began. Clear your rack to win the round.", 3.4f) { t, ink ->
        tilesCloth(); val w = size.width * .13f
        listOf(tilesId(2, 11), 104, tilesId(2, 13)).forEachIndexed { i, id -> tilesDraw(Offset(size.width * .2f + i * w, size.height * .24f), w, id, ink, glow = if (i == 1) .5f + .5f * parlourHump((t % 1.2f) / 1.2f) else 0f) }
    }
)

/** Four tiles in a run on a wooden rack, a joker leaning on them. */
internal fun DrawScope.tileRummyCover(ink: TextMeasurer) {
    val u = minOf(size.width, size.height); val w = u * .17f; val c = Offset(center.x, center.y + u * .06f)
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFB27744), Color(0xFF6E4220)), c.y + w * .55f, c.y + w * .95f), Offset(c.x - w * 2.6f, c.y + w * .55f), Size(w * 5.2f, w * .4f), CornerRadius(w * .1f))
    listOf(tilesId(0, 7), tilesId(0, 8), tilesId(0, 9), tilesId(0, 10)).forEachIndexed { i, id -> tilesDraw(Offset(c.x - w * 2.1f + i * w * 1.02f, c.y - w * .8f), w, id, ink) }
    withTransform({ rotate(14f, c + Offset(w * 2.1f, 0f)) }) { tilesDraw(Offset(c.x + w * 2.0f, c.y - w * .95f), w, 104, ink) }
}
