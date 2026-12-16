package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Castle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.FoleyEffect
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochDay
import com.topgames.core.games.CastleGems
import com.topgames.core.games.CastleGemsState
import com.topgames.core.games.CastleMove
import com.topgames.core.games.CastlePiece
import com.topgames.core.games.CastleRoomState
import com.topgames.ui.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val COLS = CastleGems.COLS
private const val ROWS = CastleGems.ROWS
private const val RIM = .30f
private const val TOOTH = .42f
private const val CASTLE_RATIO = (COLS + RIM * 2) / (ROWS + RIM * 2 + TOOTH + .14f)

private class CastleLayout(size: Size) {
    val u = size.width / (COLS + RIM * 2); val wall = Offset(0f, u * TOOTH); val board = wall + Offset(u * RIM, u * RIM)
    fun cell(i: Int) = board + Offset((i % COLS + .5f) * u, (i / COLS + .5f) * u)
    fun at(p: Offset): Int { val q = (p - board) / u; return q.y.toInt().coerceIn(0, ROWS - 1) * COLS + q.x.toInt().coerceIn(0, COLS - 1) }
}

/** What is being shown: first the blast, then the fall. The result itself is already settled and saved. */
private class CastleShow(val before: List<CastlePiece>, val move: CastleMove) {
    val step = if (move.group > 1) 20f else 40f
    val blast = (move.gone.values.maxOrNull() ?: 0) * step + if (move.made != null) 210f else 150f
    val after = move.state.board
    val fall = move.from.maxOfOrNull { (uid, r) -> val i = after.indexOfFirst { it.uid == uid }; if (i < 0) 0f else FALL * sqrt((i / COLS - r).toFloat()) } ?: 0f
    val rows = HashMap<Int, Int>().also { m -> after.forEachIndexed { i, p -> m[p.uid] = i / COLS } }
    companion object { const val FALL = 104f; const val BOUNCE = 170f }
}

@Composable
internal fun CastleGemsGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { CastleGemsBoard(game, state, store, endless) }
}

@Composable
private fun CastleGemsBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val roomSlot = "${game.id}__room"
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<CastleGemsState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.board.size == CastleGems.CELLS }
    var now by remember(session) { mutableStateOf(saved ?: CastleGems.new(level, if (state.dailyModeActive) currentEpochDay().toInt() else Random.nextInt(1, 1_000_000), endless)) }
    var back by remember(session) { mutableStateOf<CastleGemsState?>(null) }
    var room by remember(session) { mutableStateOf(decodeSavedGame(store.loadGameJson(roomSlot), CastleRoomState.serializer()) ?: CastleRoomState()) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    fun keep(r: CastleRoomState) { room = r; store.saveGameJson(roomSlot, session, GameSaveJson.encodeToString(CastleRoomState.serializer(), r)) }

    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val sprites = remember { MatchSprites() }
    var show by remember(session) { mutableStateOf<CastleShow?>(null) }; var clock by remember(session) { mutableFloatStateOf(0f) }; var playing by remember(session) { mutableStateOf<Job?>(null) }
    var hammer by remember(session) { mutableStateOf(false) }; var pressed by remember(session) { mutableStateOf<Set<Int>>(emptySet()) }
    val sink = remember(session) { Animatable(0f) }; val enter = remember(session) { Animatable(if (saved == null) 0f else 1f) }; val shake = remember(session) { Animatable(0f) }; var shaken by remember(session) { mutableStateOf(-1) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var cheering by remember(session) { mutableStateOf<Job?>(null) }; var inRoom by remember(session) { mutableStateOf(false) }
    var lay by remember(session) { mutableStateOf<CastleLayout?>(null) }
    fun shout(text: String) { cheering?.cancel(); cheering = scope.launch { cheer = text; delay(1000); cheer = null } }
    LaunchedEffect(session) { if (enter.value < 1f) { launch { delay(330); store.playClip("castle_stone.wav", 0, .5f) }; enter.animateTo(1f, spring(dampingRatio = .80f, stiffness = 90f)) } }

    /** Plays a move on screen, with every sound and crumb at its moment. */
    suspend fun perform(before: List<CastlePiece>, m: CastleMove) {
        val s = CastleShow(before, m); clock = 0f; show = s; val l = lay; val u = l?.u ?: 1f
        val due = ArrayList<Pair<Float, () -> Unit>>()
        val plain = m.group > 1; if (plain) due += 0f to { store.playClip("castle_blast.wav", (m.group - 3).coerceIn(-1, 8)) }
        m.gone.entries.groupBy { it.value }.forEach { (t, cells) -> due += t * s.step + 30f to {
            if (l != null) for ((i, _) in cells) { val p = before[i]; when { p.kind == CastleGems.CRATE -> { sparks.burst(l.cell(i), Color(0xFFD99A55), u, 10); sparks.burst(l.cell(i), Color(0xFF8A5528), u, 5, .8f) }; p.kind == CastleGems.STONE -> sparks.burst(l.cell(i), Color(0xFFBDB6CE), u, 12); CastleGems.isGem(p) -> if (m.made == null) sparks.burst(l.cell(i), CastleTints[p.kind], u, if (m.gone.size > 24) 3 else 6); else -> sparks.burst(l.cell(i), Color(0xFFFFE08A), u, 8, 1.2f) } }
            if (cells.any { before[it.key].kind == CastleGems.CRATE }) store.playClip("castle_crate.wav", 0, .8f); if (cells.any { before[it.key].kind == CastleGems.STONE }) store.playClip("castle_stone.wav", 0, .9f)
        } }
        m.cracked.entries.groupBy { it.value }.forEach { (t, cells) -> due += t * s.step + 30f to { if (l != null) for ((i, _) in cells) sparks.burst(l.cell(i), if (before[i].kind == CastleGems.STONE) Color(0xFFBDB6CE) else Color(0xFFD99A55), u, 5, .7f); store.playClip(if (cells.any { before[it.key].kind == CastleGems.STONE }) "castle_stone.wav" else "castle_crate.wav", 3, .55f) } }
        m.shots.map { it.wait }.distinct().forEach { due += it * s.step to { store.playEffect(FoleyEffect.SUGAR_ROCKET) } }
        m.booms.values.map { it.first }.distinct().forEach { due += it * s.step to { store.playClip("castle_boom.wav"); haptic.performHapticFeedback(HapticFeedbackType.LongPress) } }
        if (m.called.isNotEmpty()) due += 0f to { store.playEffect(FoleyEffect.SUGAR_SPECIAL) }
        if (m.made != null) due += s.blast - 40f to { store.playEffect(FoleyEffect.SUGAR_SPECIAL); l?.let { sparks.burst(it.cell(m.madeAt), Color(0xFFFFE9A0), u, 14, 1.2f) } }
        due += 10f to { l?.let { val mid = it.cell(if (m.madeAt >= 0) m.madeAt else 0); sparks.say("+${grouped(m.points)}", mid - Offset(0f, u * .6f), big = m.points >= 300) } }
        var landed = false; due += s.blast + s.fall * .92f to { landed = true; store.playEffect(FoleyEffect.SUGAR_LAND) }
        due.sortBy { it.first }; var k = 0; val end = s.blast + s.fall + CastleShow.BOUNCE; var last = withFrameNanos { it }
        while (clock < end) withFrameNanos { t -> clock += ((t - last) / 1e6f).coerceIn(0f, 40f); last = t; while (k < due.size && due[k].first <= clock) due[k++].second() }
        show = null
    }

    suspend fun settle() {
        if (finished) return
        if (CastleGems.won(now)) {
            finished = true; var total = now.score; val stars = CastleGems.stars(now); delay(220)
            CastleGems.finale(now)?.let { f -> shout("${now.movesLeft} ${if (now.movesLeft == 1) "move" else "moves"} to spare!"); delay(420); perform(now.board.let { b -> val lit = b.toMutableList(); f.gone.keys.forEach { i -> f.shots.firstOrNull { s -> s.at == i }?.let { s -> lit[i] = lit[i].copy(kind = if (s.row) CastleGems.ROCKET_ROW else CastleGems.ROCKET_COL) } }; lit }, f); total = f.state.score; now = f.state }
            delay(420); keep(room.copy(stars = room.stars + stars)); store.recordVaultWin(game, total, "Level $level cleared!", stars)
        } else if (CastleGems.lost(now)) {
            if (now.undos > 0 && back != null) { store.showToast("Out of moves. Undo gives you one more try."); return }
            finished = true; delay(600); store.recordVaultLoss(game, "Out of moves", now.goals.filterValues { it > 0 }.entries.joinToString(" and ", "Only ", " left") { (g, n) -> "$n ${when (g) { CastleGems.CRATE -> "crates"; CastleGems.STONE -> "stones"; else -> CastleNames[g] }}" })
        }
    }
    LaunchedEffect(session) { delay(800); settle() }

    fun go(m: CastleMove) {
        val before = now; back = before.copy(hammers = m.state.hammers); now = m.state; pressed = emptySet(); hammer = false; haptic.performHapticFeedback(if (m.gone.size > 6) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
        if (endless) { store.updateVaultBestScore(game, now.score); val won = now.score / CastleGems.STAR_EVERY - before.score / CastleGems.STAR_EVERY; if (won > 0) { keep(room.copy(stars = room.stars + won)); shout("A star for your castle!") } }
        if (m.mixed) shout("Double power!") else if (m.group >= 9) shout("A lantern!") else if (m.gone.size >= 26) shout("Magnificent!")
        playing = scope.launch { perform(before.board, m); settle() }
    }
    fun tap(i: Int) {
        if (finished || inRoom) return
        val s = show; if (s != null) { if (clock < s.blast) return; playing?.cancel(); show = null }
        if (!endless && now.movesLeft <= 0) { scope.launch { settle() }; return }
        val m = if (hammer) CastleGems.hammer(now, i) else CastleGems.tap(now, i)
        if (m != null) go(m) else { shaken = i; store.playClip("castle_stone.wav", 5, .28f); scope.launch { shake.snapTo(1f); shake.animateTo(0f, androidx.compose.animation.core.tween(320)) } }
    }

    val current by rememberUpdatedState(now); val locked by rememberUpdatedState(finished)
    val canMend = room.stars >= CastleGems.price(room.done) && !CastleGems.roomReady(room)
    Box(Modifier.fillMaxSize()) {
        MatchTable(
            slim = CASTLE_RATIO, stout = CASTLE_RATIO, wide = CASTLE_RATIO,
            top = { m, _ ->
                if (endless) { val rest = now.score % CastleGems.STAR_EVERY; GoalCard(m, "Endless  ·  Star in ${grouped(CastleGems.STAR_EVERY - rest)}", grouped(now.score), rest / CastleGems.STAR_EVERY.toFloat(), grouped(maxOf(store.statsFor(game).bestScore, now.score)), "best") }
                else GoalCard(m, "Level $level  ·  ${if (now.goals.keys.all { it >= CastleGems.CRATE }) "Break" else if (now.goals.keys.none { it >= CastleGems.CRATE }) "Collect" else "Clear"}", badge = "${now.movesLeft}", badgeLabel = if (now.movesLeft == 1) "move" else "moves", low = now.movesLeft <= 3) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { now.goals.forEach { (k, left) -> Row(Modifier.semantics { contentDescription = "$left ${if (k == CastleGems.CRATE) "crates" else if (k == CastleGems.STONE) "stones" else CastleNames[k]} left" }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Canvas(Modifier.size(38.dp)) { drawCastlePiece(k, if (k == CastleGems.STONE) 3 else 1, center, size.width) }
                        Text(if (left > 0) "$left" else "✓", color = if (left > 0) Look.Ink else Look.Leaf, fontSize = 21.sp, fontWeight = FontWeight.Black)
                    } } }
                }
            },
            tools = { m, wide ->
                ToolGrid(m, wide,
                    { ToolTile(it, Icons.AutoMirrored.Rounded.Undo, "Undo", now.undos, ready = back != null && !finished && show == null) { back?.let { b -> now = b.copy(undos = now.undos - 1, helps = now.helps + 1, hammers = now.hammers); back = null; store.playClip("clay_slide.wav") } } },
                    { ToolTile(it, Icons.Rounded.Gavel, "Hammer", now.hammers, active = hammer, ready = !finished) { hammer = !hammer; store.playTap(); if (hammer) store.showToast("Tap anything to break it") } },
                    { ToolTile(it, Icons.Rounded.Castle, "Castle", if (room.stars > 0) room.stars else null, active = canMend) { inRoom = true; store.playTap() } },
                    { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) })
            }
        ) { _ ->
            Box(Modifier.fillMaxSize().drawWithCache { val l = CastleLayout(size); lay = l; onDrawBehind { drawCastleWall(l.u, l.wall, COLS, ROWS, l.u * RIM, l.u * TOOTH) } })
            Canvas(
                Modifier.fillMaxSize().semantics { contentDescription = "Castle board, 8 across and 9 down. ${now.goals.filterValues { it > 0 }.entries.joinToString { (k, n) -> "$n ${if (k == CastleGems.CRATE) "crates" else if (k == CastleGems.STONE) "stones" else CastleNames[k]}" }} to go, ${now.movesLeft} moves" }
                    .pointerInput(session) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); if (locked) return@awaitEachGesture; down.consume(); val l = CastleLayout(Size(size.width.toFloat(), size.height.toFloat())); if (down.position.y < l.wall.y) return@awaitEachGesture
                            val i = l.at(down.position); pressed = (if (hammer) setOf(i) else CastleGems.group(current.board, i).keys.ifEmpty { setOf(i) }).toSet(); scope.launch { sink.animateTo(1f, spring(stiffness = 1400f)) }
                            var same = true
                            while (true) { val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume(); same = (ch.position - down.position).getDistance() < l.u * .9f; if (ch.changedToUp() || !ch.pressed) break }
                            scope.launch { sink.animateTo(0f, spring(dampingRatio = .5f, stiffness = 700f)) }; if (same) tap(i) else pressed = emptySet()
                        }
                    }
            ) {
                val l = CastleLayout(size); val u = l.u; val s = show; val ms = clock
                fun sprite(p: CastlePiece, c: Offset, k: Float = 1f, ky: Float = k, alpha: Float = 1f) { val px = u.roundToInt().coerceAtLeast(8); val mark = if (p.kind >= CastleGems.LANTERN) p.hp else 0; putSprite(sprites.get("c${p.kind}_$mark", px) { drawCastlePiece(p.kind, mark, Offset(px / 2f, px / 2f), px * .95f) }, c, u * k, u * ky, alpha) }
                clipRect(l.board.x - u * .06f, l.board.y - u * .06f, l.board.x + u * (COLS + .06f), l.board.y + u * (ROWS + .06f)) {
                    for (i in 0 until CastleGems.CELLS) if ((i / COLS + i % COLS) % 2 == 0) drawRoundRect(Color.White.copy(alpha = .045f), l.cell(i) - Offset(u * .5f, u * .5f), Size(u, u), CornerRadius(u * .12f))
                    if (s == null) { drawCarpets(now.board, l, enter.value)
                        val e = enter.value; now.board.forEachIndexed { i, p ->
                            val inn = (e * 1.9f - (ROWS - 1 - i / COLS) * .085f - (i % COLS) * .012f).coerceIn(0f, 1f); val c = l.cell(i) - Offset(0f, (1f - inn) * (1f - inn) * u * ROWS)
                            val down = if (i in pressed) sink.value else 0f; val off = if (i == shaken) sin(shake.value * 24f) * shake.value * u * .09f else 0f
                            sprite(p, c + Offset(off, 0f), 1f - .10f * down)
                        }
                    } else if (ms < s.blast) {
                        val m = s.move
                        s.before.forEachIndexed { i, p ->
                            val t = m.gone[i]?.let { (ms - it * s.step) / 150f }; val crack = m.cracked[i]?.let { (ms - it * s.step) / 150f }; val c = l.cell(i)
                            when {
                                t != null && m.made != null && i != m.madeAt -> { val g = matchEase(ms, 20f, s.blast - 50f); sprite(p, matchMix(c, l.cell(m.madeAt), g * g), 1f - .55f * g, alpha = if (g > .96f) 0f else 1f) }
                                t != null && m.made != null -> { val g = matchEase(ms, s.blast - 120f, s.blast - 20f); if (g < .5f) sprite(p, c, 1f + g * .6f) else sprite(m.made, c, .7f + .3f * g + .25f * sin(g * PI.toFloat())) }
                                t != null && t > 0f -> if (t < 1f) sprite(p, c, if (t < .3f) 1f + t * .7f else 1.21f * (1f - (t - .3f) / .7f))
                                crack != null && crack > 0f -> sprite(if (crack > .3f) p.copy(hp = p.hp - 1) else p, c + Offset(sin(crack * 20f) * u * .05f * (1f - crack).coerceAtLeast(0f), 0f))
                                i in m.called && ms > m.called.getValue(i) * s.step -> { val k = matchBump((ms - m.called.getValue(i) * s.step) / 160f); drawCircle(Color.White.copy(alpha = .5f), u * .5f, c); sprite(p, c, 1f + .18f * k) }
                                else -> sprite(p, c)
                            }
                        }
                        drawPowers(m, l, ms, s.step)
                    } else {
                        val t = ms - s.blast
                        s.after.forEachIndexed { i, p ->
                            val from = s.move.from[p.uid]; val c = l.cell(i)
                            if (from == null) sprite(p, c) else { val to = i / COLS; val far = (to - from).toFloat(); val long = CastleShow.FALL * sqrt(far); val q = (t - long) / CastleShow.BOUNCE
                                if (q < 0f) sprite(p, c - Offset(0f, far * u * (1f - (t / long) * (t / long)))) else { val b = sin(q.coerceIn(0f, 1f) * PI.toFloat()) * (1f - q.coerceIn(0f, 1f) * .5f); sprite(p, c - Offset(0f, b * u * .07f - b * u * .03f), 1f + .05f * b, 1f - .06f * b) } }
                        }
                    }
                }
                if (hammer) drawRoundRect(Color(0xFFFFD45E), l.board - Offset(u * .06f, u * .06f), Size(u * (COLS + .12f), u * (ROWS + .12f)), CornerRadius(u * .2f), style = Stroke(u * .07f))
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
        }
        CastleRoomPage(inRoom, room, store, onClose = { inRoom = false; store.playTap() }, onChange = ::keep)
    }
}

/** Equal gems that touch lie on one carpet. A golden edge says: this group makes something special. */
private fun DrawScope.drawCarpets(board: List<CastlePiece>, l: CastleLayout, seen: Float) {
    if (seen < .97f) return; val u = l.u; val a = ((seen - .97f) / .03f).coerceIn(0f, 1f)
    for (g in CastleGems.groups(board)) {
        val tint = CastleTints[board[g.first()].kind]
        fun layer(grow: Float, c: Color) { val w = u * (.94f + grow); for (i in g) { val m = l.cell(i); drawRoundRect(c, m - Offset(w / 2, w / 2), Size(w, w), CornerRadius(u * .24f)); if (i % COLS < COLS - 1 && i + 1 in g) drawRect(c, m + Offset(0f, -w / 2), Size(u, w)); if (i + COLS in g) drawRect(c, m + Offset(-w / 2, 0f), Size(w, u)); if (i % COLS < COLS - 1 && i + 1 in g && i + COLS in g && i + COLS + 1 in g) drawRect(c, m, Size(u, u)) } }
        if (g.size >= 5) layer(.06f, lerp(Color(0xFF2A2147), Color(0xFFFFD45E), .85f * a))
        layer(if (g.size >= 5) -.05f else 0f, lerp(Color(0xFF2A2147), tint, (if (g.size >= 5) .42f else .30f) * a))
    }
}

private fun DrawScope.drawPowers(m: CastleMove, l: CastleLayout, ms: Float, step: Float) {
    val u = l.u
    for (s in m.shots) {
        val t = (ms - s.wait * step) / step; if (t < 0f) continue; val c = l.cell(s.at); val w = Offset(if (s.row) 1f else 0f, if (s.row) 0f else 1f)
        for (d in listOf(-1f, 1f)) { val head = c + w * (d * t * u); val tail = c + w * (d * (t - 3.6f).coerceAtLeast(0f) * u); drawLine(Brush.linearGradient(listOf(Color.Transparent, Color(0xFFFF8A3D), Color(0xFFFFF3B0)), tail, head), tail, head, u * .42f, StrokeCap.Round); drawLine(Color.White.copy(alpha = .9f), tail + (head - tail) * .55f, head, u * .14f, StrokeCap.Round); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, Color(0x88FFD463), Color.Transparent), head, u * .55f), u * .55f, head) }
    }
    for ((i, b) in m.booms) { val t = (ms - b.first * step) / 330f; if (t !in 0f..1f) continue; val r = u * (b.second + .9f) * (1f - (1f - t) * (1f - t)); val c = l.cell(i); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .85f * (1f - t)), Color(0xFFFFB347).copy(alpha = .7f * (1f - t)), Color.Transparent), c, r.coerceAtLeast(1f)), r, c); drawCircle(Color(0xFFFFF0C0).copy(alpha = 1f - t), r * .92f, c, style = Stroke(u * .16f * (1f - t) + 1f)) }
    if (m.called.isNotEmpty()) { val c = l.cell(m.gone.entries.first { it.value == 0 }.key); for ((i, wait) in m.called) { val t = (ms - (wait - 1) * step) / 190f; if (t in 0f..1f) { val e = l.cell(i); val head = matchMix(c, e, matchEase(t, 0f, .6f)); drawLine(Color(0xFFFFF0B0).copy(alpha = (1f - t) * .9f), matchMix(c, e, matchEase(t, .35f, 1f)), head, u * .09f, StrokeCap.Round); drawCircle(Color.White.copy(alpha = 1f - t), u * .12f, head) } } }
}

// ==================== THE CASTLE ROOM ====================

@Composable
private fun CastleRoomPage(open: Boolean, room: CastleRoomState, store: TopGamesStore, onClose: () -> Unit, onChange: (CastleRoomState) -> Unit) {
    val k = remember { Animatable(0f) }; LaunchedEffect(open) { k.animateTo(if (open) 1f else 0f, spring(dampingRatio = .86f, stiffness = 420f)) }
    if (!open && k.value < .02f) return
    val scope = rememberCoroutineScope(); val fresh = remember { Animatable(1f) }; val sparks = remember { Sparks() }; var t by remember { mutableFloatStateOf(0f) }; val ready = CastleGems.roomReady(room); val step = room.done - room.room * CastleGems.ROOM_STEPS; val price = CastleGems.price(room.done)
    LaunchedEffect(open) { if (open) while (true) { delay(48); t += .048f } }
    val picture: @Composable (Modifier) -> Unit = { m -> Box(m.clip(RoundedCornerShape(20.dp))) { Canvas(Modifier.fillMaxSize().semantics { contentDescription = "${castleRoomName(room.room)}, $step of 12 repairs done" }) { drawCastleRoom(room.room, step, fresh.value, t) }; SparkLayer(sparks, Modifier.fillMaxSize()) } }
    val words: @Composable (Modifier) -> Unit = { m -> Column(m, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(castleRoomName(room.room), fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.Black); Text("$step of 12 repairs done", fontSize = 14.sp, color = Look.InkSoft, fontWeight = FontWeight.Bold) }
            Canvas(Modifier.size(34.dp)) { drawGem(1, center, size.width * .42f) }; Text("${room.stars}", Modifier.semantics { contentDescription = "${room.stars} stars" }.padding(start = 4.dp, end = 8.dp), fontSize = 24.sp, fontWeight = FontWeight.Black); LookIcon(Icons.Rounded.Close, "Back to the board", onClick = onClose)
        }
        GoalBar(step / 12f)
        Spacer(Modifier.height(2.dp))
        if (ready) LookButton("Open the ${castleRoomName(room.room + 1).lowercase()}", Modifier.fillMaxWidth(), Icons.Rounded.Castle) { onChange(room.copy(room = room.room + 1)); store.playClip("castle_build.wav", 4) }
        else if (room.stars >= price) LookButton("Restore ${CastleRepairs[step]}  ·  $price ${if (price == 1) "star" else "stars"}".let { if (step == 11) "Invite $it".replace("Restore ", "") else it }, Modifier.fillMaxWidth(), Icons.Rounded.Build) {
            if (fresh.isRunning) return@LookButton
            CastleGems.restore(room)?.let { next -> scope.launch { fresh.snapTo(0f); onChange(next); store.playClip("castle_build.wav", next.done % 5); fresh.animateTo(1f, spring(dampingRatio = .75f, stiffness = 110f)) } }
        } else Text("Next: ${CastleRepairs[step]}, $price ${if (price == 1) "star" else "stars"}. Every level you clear brings up to three.", fontSize = 15.sp, lineHeight = 20.sp, color = Look.InkSoft, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 8.dp))
    } }
    BoxWithConstraints(Modifier.fillMaxSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }.background(Color(0xFF1A1030).copy(alpha = .62f * k.value.coerceIn(0f, 1f))).graphicsLayer { alpha = k.value.coerceIn(0f, 1f); scaleX = .92f + .08f * k.value; scaleY = scaleX }.padding(10.dp), contentAlignment = Alignment.Center) {
        val wide = maxWidth > 600.dp && maxWidth > maxHeight * 1.05f
        LookCard(if (wide) Modifier.fillMaxSize() else Modifier.fillMaxWidth(), radius = 28.dp) {
            if (wide) Row(Modifier.fillMaxSize().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) { picture(Modifier.weight(1.5f).fillMaxHeight()); words(Modifier.weight(1f).widthIn(max = 420.dp)) }
            else Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) { picture(Modifier.fillMaxWidth().height(minOf((this@BoxWithConstraints.maxWidth - 48.dp) * 1.30f, this@BoxWithConstraints.maxHeight - 230.dp))); words(Modifier.fillMaxWidth()) }
        }
    }
}

// ==================== HOW TO PLAY ====================

private fun DrawScope.guideWall(cols: Int, rows: Int, y: Float = .5f): Pair<Offset, Float> {
    val u = minOf(size.width / (cols + 1.4f), size.height / (rows + 1.7f)); val at = Offset(size.width / 2 - u * (cols / 2f + RIM), size.height * y - u * (rows / 2f + RIM - TOOTH / 2)); drawCastleWall(u, at, cols, rows, u * RIM, u * TOOTH); return at + Offset(u * RIM, u * RIM) to u
}
private fun DrawScope.guidePiece(o: Offset, u: Float, c: Float, r: Float, kind: Int, k: Float = 1f, hp: Int = 0) { if (k > .02f) drawCastlePiece(kind, hp, o + Offset((c + .5f) * u, (r + .5f) * u), u * .95f * k) }
private fun DrawScope.guideCarpet(o: Offset, u: Float, cells: List<Pair<Int, Int>>, kind: Int, gold: Boolean) { for (pass in if (gold) 0..1 else 1..1) for ((c, r) in cells) { val col = if (pass == 0) Color(0xFFFFD45E) else lerp(Color(0xFF2A2147), CastleTints[kind], .42f); val w = u * if (pass == 0) 1f else .89f; val m = o + Offset((c + .5f) * u, (r + .5f) * u); drawRoundRect(col, m - Offset(w / 2, w / 2), Size(w, w), CornerRadius(u * .22f)); if (c + 1 to r in cells) drawRect(col, m - Offset(0f, w / 2), Size(u, w)); if (c to r + 1 in cells) drawRect(col, m - Offset(w / 2, 0f), Size(w, u)) } }

internal val CastleGemsGuide = listOf(
    GuidePage("Tap gems that touch", "Two or more equal ones side by side vanish together. The gems above fall into place.", 3f) { t, _ ->
        val (o, u) = guideWall(5, 4); val grid = listOf(1, 0, 3, 2, 4, 3, 0, 0, 1, 2, 2, 4, 0, 3, 1, 4, 1, 2, 2, 3); val group = setOf(1, 6, 7, 12); val gone = matchEase(t, 1f, 1.3f); val fall = matchEase(t, 1.4f, 1.8f).let { it * it }
        if (gone == 0f) guideCarpet(o, u, group.map { it % 5 to it / 5 }, 0, false)
        for (i in grid.indices) { val c = i % 5; val r = i / 5; if (i in group) guidePiece(o, u, c.toFloat(), r.toFloat(), 0, 1f - gone) else guidePiece(o, u, c.toFloat(), r + if (c == 2 && r == 0) 2f * fall else 0f, grid[i]) }
        if (fall > 0f) clipRect(o.x, o.y, o.x + 5 * u, o.y + 4 * u) { guidePiece(o, u, 1f, -2f + 2 * fall, 4); guidePiece(o, u, 1f, -1f + 2 * fall, 1); guidePiece(o, u, 2f, -2f + 2 * fall, 0); guidePiece(o, u, 2f, -1f + 2 * fall, 3) }
        drawFinger(o + Offset(1.65f * u, 1.75f * u), u * .9f, 1f - matchEase(t, 1.3f, 1.7f), pressed = t in .5f..1.1f)
    },
    GuidePage("Big groups make power", "Five make a firework, seven a bomb, nine a lantern. A golden edge shows you where.", 4.2f) { t, _ ->
        val turn = (t / 1.4f).toInt().coerceIn(0, 2); val k = t % 1.4f; val n = listOf(5, 7, 9)[turn]; val (o, u) = guideWall(5, 3); val cells = listOf(1 to 1, 2 to 1, 3 to 1, 2 to 0, 2 to 2, 1 to 0, 3 to 2, 3 to 0, 1 to 2).take(n); val g = matchEase(k, .5f, .8f)
        if (g == 0f) guideCarpet(o, u, cells, turn, true)
        for ((c, r) in cells) guidePiece(o, u, c + (2 - c) * g, r + (1 - r) * g, turn, 1f - g); if (g > .5f) guidePiece(o, u, 2f, 1f, listOf(CastleGems.ROCKET_ROW, CastleGems.BOMB, CastleGems.LANTERN)[turn], (g - .5f) * 2f * (1.25f + .25f * matchBump((k - .8f) / .3f)), hp = 2)
    },
    GuidePage("Clear the way", "Blast gems next to crates and stones, or set off a power. Two powers side by side join forces.", 3.4f) { t, _ ->
        val (o, u) = guideWall(5, 3); val a = matchEase(t, .7f, .95f); val fly = (t - 1.5f) / .5f; val swept = matchEase(t, 1.6f, 2.0f)
        for (c in 0..4) guidePiece(o, u, c.toFloat(), 2f, if (c == 2) CastleGems.STONE else CastleGems.CRATE, 1f - if (c in 1..2 && c == 1) a else swept, hp = if (c == 2) (if (a > .5f) 1 else 2) else 1)
        guidePiece(o, u, 1f, 1f, 3, 1f - a); guidePiece(o, u, 2f, 1f, 3, 1f - a); guidePiece(o, u, 0f, 1f, 4); guidePiece(o, u, 4f, 1f, 2); if (fly < 0f) guidePiece(o, u, 3f, if (a < 1f) 1f else 1f + matchEase(t, 1f, 1.2f) * 0f, CastleGems.ROCKET_ROW, 1f - matchEase(t, 1.4f, 1.5f)) else if (fly < 1.2f) { val y = o.y + 2.5f * u; for (d in listOf(-1f, 1f)) drawLine(Color(0xFFFFF0B0).copy(alpha = (1.2f - fly).coerceIn(0f, 1f)), Offset(o.x + 3.5f * u, y), Offset(o.x + (3.5f + d * 4f * fly).coerceIn(0f, 5f) * u, y), u * .3f, StrokeCap.Round) }
        drawFinger(o + Offset(if (t < 1.1f) 1.7f * u else 3.6f * u, 1.75f * u), u * .9f, 1f - matchEase(t, 1.9f, 2.2f), pressed = t in .4f..0.75f || t in 1.25f..1.5f)
    },
    GuidePage("Restore your castle", "Every level earns up to three stars. Tap Castle and spend them to mend the old hall.", 5.2f) { t, _ -> val n = (t / .4f).toInt().coerceIn(0, 12); drawCastleRoom(0, n, matchEase(t % .4f, 0f, .35f).let { if (n == 12) 1f else it }, t) }
)

internal val CastleGemsCover: DrawScope.(androidx.compose.ui.text.TextMeasurer) -> Unit = {
    val u = minOf(size.width, size.height) * .86f; val c = Offset(size.width / 2, size.height / 2); val s = u * .46f
    for ((i, a) in listOf(-14f, 14f).withIndex()) rotate(a, c + Offset(0f, u * .4f)) { drawCastlePiece(if (i == 0) 2 else 3, 0, c + Offset((i * 2 - 1) * s * .88f, s * .42f), s * .98f) }
    drawCastlePiece(0, 0, c + Offset(0f, s * .34f), s * 1.30f); drawCastlePiece(1, 0, c + Offset(0f, -s * .62f), s * 1.02f)
}
