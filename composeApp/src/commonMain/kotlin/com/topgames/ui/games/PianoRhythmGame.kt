package com.topgames.ui.games

import androidx.compose.ui.text.style.TextOverflow

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val SHELF = "piano_tiles_rhythm__songs"
@Serializable private data class PianoShelf(val stars: Map<Int, Int> = emptyMap())
private val LaneKeys = mapOf(Key.D to 0, Key.F to 1, Key.J to 2, Key.K to 3, Key.One to 0, Key.Two to 1, Key.Three to 2, Key.Four to 3, Key.DirectionLeft to 0, Key.DirectionDown to 1, Key.DirectionUp to 2, Key.DirectionRight to 3)

private class PianoRing(val lane: Int, val mark: Int) { var age = 0f }
private class PianoView {
    val dust = Motes(90); val rings = ArrayList<PianoRing>(); val keys = FloatArray(128); val lanes = FloatArray(4); val wrong = FloatArray(4); val path = Path(); var word = 0; var wordAge = 9f; var time = 0f; var swell = 0f
    fun step(dt: Float) { time += dt; swell *= exp(-2.2f * dt); wordAge += dt; for (i in keys.indices) keys[i] *= exp(-5f * dt); for (i in 0..3) { lanes[i] *= exp(-7f * dt); wrong[i] *= exp(-7f * dt) }; rings.forEach { it.age += dt }; rings.removeAll { it.age > .6f }; dust.step(dt) }
}

/** Plays a note from the nearest of the ten samples. */
private fun TopGamesStore.piano(pitch: Int, gain: Float) { val p = pitch.coerceIn(Piano.LOW, Piano.HIGH + 2); val base = min(Piano.HIGH, Piano.LOW + (p - Piano.LOW + 2) / 4 * 4); playClip("piano_$base.wav", p - base, gain) }

@Composable
internal fun PianoRhythmGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { PianoRhythmBoard(game, state, store, endless) }
}

@Composable
private fun PianoRhythmBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<PianoState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level) }
    var run by remember(session) { mutableStateOf(PianoRun(saved ?: Piano.new(level, endless, Random.nextInt(1, 1_000_000)))) }
    var shelf by remember(session) { mutableStateOf(decodeSavedGame(store.loadGameJson(SHELF), PianoShelf.serializer()) ?: PianoShelf()) }
    val clock = remember(session) { GameClock() }; val view = remember(session) { PianoView() }; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(); val dark = Look.dark
    var finished by remember(session) { mutableStateOf(false) }; var played by remember(session) { mutableIntStateOf(run.played) }; var combo by remember(session) { mutableIntStateOf(run.combo) }; var points by remember(session) { mutableIntStateOf(run.points) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var open by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { played; run.toState() }
    fun shout(s: String) { scope.launch { cheer = s; delay(1300); if (cheer == s) cheer = null } }
    fun load(s: PianoState) { run = PianoRun(s); played = run.played; combo = run.combo; points = run.points; view.rings.clear(); view.dust.clear() }
    fun keepStars(song: Int, n: Int) { if (n > (shelf.stars[song] ?: 0)) { shelf = PianoShelf(shelf.stars + (song to n)); store.saveGameJson(SHELF, session, GameSaveJson.encodeToString(PianoShelf.serializer(), shelf)) } }

    fun react() {
        for (e in run.events) when (e.event) {
            PianoEvent.PERFECT, PianoEvent.GOOD, PianoEvent.FINE -> { val n = e.note!!; if (n.bass >= 0) { store.piano(n.bass, .5f); view.keys[n.bass] = 1f }; store.piano(n.pitch, if (n.left) .62f else .95f); view.keys[n.pitch] = 1f; view.lanes[e.lane] = 1f; view.rings += PianoRing(e.lane, n.mark); view.word = n.mark; view.wordAge = 0f; view.swell = 1f
                val r = view.dust.rng; repeat(if (n.mark == 3) 3 else 1) { view.dust.add(e.lane + .25f + .5f * r.nextFloat(), 0f, (r.nextFloat() - .5f) * .5f, -.22f - .18f * r.nextFloat(), .10f + .05f * r.nextFloat(), 1.3f, Color.White, .05f, 0f, r.nextInt(2), (r.nextFloat() - .5f) * 60f) }
                played = run.played; combo = run.combo; points = run.points; if (combo > 0 && combo % 25 == 0) shout("$combo in a row!") }
            PianoEvent.SLIP -> { view.wrong[e.lane] = 1f; combo = run.combo; store.playEffect(FoleyEffect.CUSHION_THUD) }
            PianoEvent.WAIT -> combo = 0
            PianoEvent.HELD -> { points = run.points; view.rings += PianoRing(e.lane, 3); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            PianoEvent.END -> { val s = run.toState(); val stars = Piano.stars(s, run.notes.size); keepStars(s.song, stars); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                when { endless -> { store.updateVaultBestScore(game, s.points); val n = Piano.next(s); load(n); shout("Next: ${Piano.Songs[n.song].name}") }
                    s.free -> { shout(if (stars == 3) "Beautifully played!" else "Lovely!"); load(Piano.new(level, false, 0)); clock.pause() }
                    else -> { finished = true; shout(if (stars == 3) "Beautifully played!" else "Lovely!"); scope.launch { delay(900); store.recordVaultWin(game, s.points, run.song.name, stars) } } } }
        }
        run.events.clear()
    }
    RunClock(clock, alive = state.activeOutcome == null && !finished && !open, onFrame = { dt -> react(); view.step(dt) }) { run.step(Cube.DT) }
    fun tap(lane: Int) { if (finished) return; if (clock.waiting) { clock.go(); return }; val n = run.tap(lane); if (n != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); react() }

    val song = run.song; val total = run.notes.size
    ArcadeTable(tall = .56f..1.0f, wide = .72f..1.15f,
        top = { m, wide -> GoalCard(m, if (wide) song.name else (if (endless) "Song ${run.start.round + 1}  ·  " else if (run.start.free) "" else "Level $level  ·  ") + song.by, if (wide) "$played of $total" else null, played / total.toFloat(), if (endless) grouped(points) else "$combo", if (endless) "points" else "in a row",
            middle = if (wide) null else ({ Text(song.name, fontSize = if (song.name.length > 18) 19.sp else if (song.name.length > 16) 22.sp else 25.sp, lineHeight = 28.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis) })) },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.LibraryMusic, "Songs", ready = !finished) { clock.pause(); open = true; store.playTap() } },
            { ToolTile(it, Icons.Rounded.Replay, "Start again", ready = !finished) { clock.pause(); store.playTap(); load(run.start.copy(played = 0, perfect = 0, good = 0, waits = 0, slips = 0, points = if (endless) run.start.points else 0, combo = 0)) } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) }) }
    ) { _ ->
        val shape = RoundedCornerShape(28.dp); val pressed = remember(session) { HashSet<Key>() }
        Box(Modifier.fillMaxSize().clip(shape).border(3.dp, Look.Cream, shape)
            .arcadeKeys { k, d -> val l = LaneKeys[k]; if (l != null) { if (d) { if (pressed.add(k)) tap(l) } else { pressed -= k; run.lift(l) }; true } else if (k == Key.Spacebar) { if (d) clock.go(); true } else false }
            .semantics { contentDescription = "Four lanes with falling piano keys. ${song.name}, $played of $total notes played" }
            .pointerInput(session) { awaitPointerEventScope { val down = HashMap<PointerId, Int>(); while (true) { val e = awaitPointerEvent(); for (c in e.changes) { if (c.changedToDown()) { c.consume(); val l = (c.position.x / size.width * 4).toInt().coerceIn(0, 3); down[c.id] = l; tap(l) } else if (c.changedToUp() || !c.pressed) { down.remove(c.id)?.let { run.lift(it) } } } } } }
        ) {
            Canvas(Modifier.fillMaxSize()) { clock.frame; drawPianoBoard(run, view, clock, dark, ink) }
            StartCard(clock, song.name, "Tap each key as it reaches the line", show = !finished && !open, at = Alignment.Center)
        }
        Box(Modifier.align(Alignment.TopCenter).padding(top = 92.dp)) { Cheer(cheer) }
    }
    if (open) PianoShelfCard(shelf, level, run.start.song, onClose = { open = false; store.playTap() }) { i -> open = false; store.playTap(); load(if (endless) run.toState().copy(song = i, played = 0, perfect = 0, good = 0, waits = 0, slips = 0) else if (i == Piano.songOf(level)) Piano.new(level, false, 0) else Piano.new(level, false, 0).copy(song = i, free = true)) }
}

/** What the lanes are coloured with: every song has its own mood. */
private class PianoInk(val top: Color, val low: Color, val line: Color, val glow: Color, val tile: Color, val tileDeep: Color, val edge: Color)
private fun pianoInk(song: Int, dark: Boolean): PianoInk { val h = hueOf(song); val d = 232f + song * 29f % 66f; return if (dark) PianoInk(neon(h, .48f, .15f), neon(h + 30, .46f, .27f), neon(h, .5f, .72f, .20f), neon(h + 20, .95f, .74f), Color(0xFFF6F0FF), neon(h, .55f, .80f), Color(0xFFFFFFFF)) else PianoInk(neon(h, .75f, .955f), neon(h + 30, .78f, .86f), neon(h, .42f, .46f, .20f), neon(h + 10, .92f, .60f), neon(d + 6, .34f, .31f), neon(d, .48f, .13f), neon(d, .7f, .84f)) }

private fun DrawScope.drawPianoTile(tl: Offset, s: Size, k: PianoInk, dark: Boolean, long: Boolean, left: Boolean, fill: Float, glow: Float, path: Path) {
    val r = CornerRadius(min(s.width, s.height) * .18f); val w = s.width; if (glow > 0f) { val g = w * .10f * glow; drawRoundRect(k.glow, tl - Offset(g, g), Size(w + g * 2, s.height + g * 2), CornerRadius(r.x + g), alpha = .45f * glow) }
    drawRoundRect(Color.Black, tl + Offset(w * .015f, w * .035f), s, r, alpha = .22f)
    val a = if (left) lerp(k.tile, Color(0xFF1FA3A3), .55f) else k.tile; val b = if (left) lerp(k.tileDeep, Color(0xFF0B5A66), .55f) else k.tileDeep
    drawRoundRect(Brush.verticalGradient(listOf(a, b), tl.y, tl.y + s.height), tl, s, r); drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = if (dark) .75f else .34f), Color.Transparent), tl.y, tl.y + min(s.height * .5f, w * .42f)), tl + Offset(w * .05f, w * .035f), Size(w * .90f, min(s.height * .5f, w * .42f)), r)
    drawRoundRect(if (dark) Color.White else k.edge, tl, s, r, style = Stroke(w * .014f), alpha = .55f)
    if (long) { val c = tl.x + w / 2; if (fill > 0f) { val f = s.height * fill; drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFE58A), k.glow), tl.y + s.height - f, tl.y + s.height), Offset(tl.x, tl.y + s.height - f), Size(w, f), r, alpha = .9f) }
        val mark = if (dark) k.tileDeep.let { lerp(it, Color.Black, .45f) } else Color.White; drawLine(mark, Offset(c, tl.y + w * .28f), Offset(c, tl.y + s.height - w * .62f), w * .035f, StrokeCap.Round, alpha = .55f); drawCircle(mark, w * .13f, Offset(c, tl.y + s.height - w * .42f), style = Stroke(w * .04f), alpha = .8f); drawCircle(mark, w * .05f, Offset(c, tl.y + s.height - w * .42f), alpha = .8f); drawCircle(mark, w * .05f, Offset(c, tl.y + w * .22f), alpha = .7f) }
}

/** A quaver, drawn round and friendly. */
internal fun DrawScope.drawQuaver(c: Offset, r: Float, color: Color, alpha: Float, pair: Boolean, path: Path) {
    fun head(o: Offset) = rotate(-22f, o) { drawOval(color, o - Offset(r * .62f, r * .46f), Size(r * 1.24f, r * .92f), alpha = alpha) }
    if (pair) { head(c + Offset(-r * .75f, r)); head(c + Offset(r * .85f, r * .7f)); path.rewind(); path.moveTo(c.x - r * .22f, c.y + r * .9f); path.lineTo(c.x - r * .22f, c.y - r * 1.2f); path.lineTo(c.x + r * 1.38f, c.y - r * 1.5f); path.lineTo(c.x + r * 1.38f, c.y + r * .6f); drawPath(path, color, alpha = alpha, style = Stroke(r * .22f, join = StrokeJoin.Round, cap = StrokeCap.Round)); drawLine(color, c + Offset(-r * .22f, -r * .85f), c + Offset(r * 1.38f, -r * 1.15f), r * .42f, alpha = alpha) }
    else { head(c + Offset(-r * .2f, r)); drawLine(color, c + Offset(r * .34f, r * .9f), c + Offset(r * .34f, -r * 1.3f), r * .22f, StrokeCap.Round, alpha = alpha); path.rewind(); path.moveTo(c.x + r * .34f, c.y - r * 1.3f); path.quadraticTo(c.x + r * .5f, c.y - r * .7f, c.x + r * 1.1f, c.y - r * .3f); path.quadraticTo(c.x + r * 1.2f, c.y + r * .1f, c.x + r * .95f, c.y + r * .35f); path.quadraticTo(c.x + r * 1.0f, c.y - r * .1f, c.x + r * .34f, c.y - r * .45f); path.close(); drawPath(path, color, alpha = alpha) }
}

/** The real keyboard at the foot of the board: the key that sounds goes down and lights up. */
private fun DrawScope.drawKeyboard(top: Float, bottom: Float, press: (Int) -> Float, glow: Color, from: Int = 48, whites: Int = 22) {
    val w = size.width; val kw = w / whites; val h = bottom - top; drawRect(Color(0xFF2A1638), Offset(0f, top - h * .10f), Size(w, h * 1.1f)); drawRect(Color(0xFFB3324B), Offset(0f, top - h * .03f), Size(w, h * .05f))
    var p = from; for (i in 0 until whites) { val d = press(p); val c = lerp(Color(0xFFFFFDF8), glow, d * .75f); val drop = h * .035f * d; drawRoundRect(Brush.verticalGradient(listOf(lerp(c, Color(0xFFD8CFE0), .55f), c, lerp(c, Color(0xFFE6DDEB), .5f)), top, bottom), Offset(i * kw + kw * .03f, top + drop), Size(kw * .94f, h - h * .07f), CornerRadius(kw * .16f)); drawRect(Color(0xFFB8AFC6), Offset(i * kw + kw * .08f, bottom - h * .075f + drop), Size(kw * .84f, h * .03f)); if (d > .05f) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(glow.copy(alpha = .7f * d), Color.Transparent), Offset((i + .5f) * kw, top), kw * 2.2f), kw * 2.2f, Offset((i + .5f) * kw, top)); p += if (p % 12 == 4 || p % 12 == 11) 1 else 2 }
    p = from; for (i in 0 until whites - 1) { val next = p + (if (p % 12 == 4 || p % 12 == 11) 1 else 2); if (next - p == 2) { val d = press(p + 1); val x = (i + 1) * kw - kw * .31f; val long = h * .58f; drawRoundRect(Color(0xFF120A1E), Offset(x - kw * .03f, top), Size(kw * .68f, long + h * .03f), CornerRadius(kw * .14f)); drawRoundRect(Brush.verticalGradient(listOf(lerp(Color(0xFF50415F), glow, d), lerp(Color(0xFF1D1229), glow, d * .8f)), top, top + long), Offset(x + kw * .04f, top), Size(kw * .54f, long - h * .06f * (1 - d)), CornerRadius(kw * .12f)) }; p = next }
}

private fun DrawScope.drawPianoBoard(r: PianoRun, v: PianoView, clock: GameClock, dark: Boolean, ink: TextMeasurer) {
    val w = size.width; val h = size.height; val k = pianoInk(r.start.song, dark); val keysTop = h * .885f; val line = h * .765f; val lane = w / 4; val row = line / 4.25f; val t = v.time; val path = v.path; val beat = r.song.beat.toFloat()
    drawRect(Brush.verticalGradient(listOf(k.top, k.low), 0f, keysTop))
    // Slow light behind the lanes, and quiet notes drifting up.
    for (i in 0..2) { val c = Offset(w * (.5f + .42f * sin(t * .16f + i * 2.1f)), h * (.18f + .22f * i + .05f * sin(t * .23f + i))); val q = w * (.55f + .06f * v.swell); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(neon(hueOf(r.start.song) + 40f * i - 30f, .9f, if (dark) .55f else .78f, if (dark) .26f else .42f), Color.Transparent), c, q), q, c) }
    for (i in 0 until 9) { val q = (t * (.018f + .014f * scatter(i, 1)) + scatter(i, 2)) % 1f; drawQuaver(Offset(w * (scatter(i, 3) + .02f * sin(t + i)), line * (1f - q)), w * (.022f + .016f * scatter(i, 4)), k.line.copy(alpha = 1f), .16f * (1 - abs(q * 2 - 1)), i % 3 == 0, path) }
    for (i in 0..3) { if (v.lanes[i] > .02f) drawRect(Brush.verticalGradient(listOf(Color.Transparent, k.glow.copy(alpha = .55f * v.lanes[i])), line - row * 2.4f, line + row * .5f), Offset(i * lane, line - row * 2.4f), Size(lane, row * 2.9f)); if (v.wrong[i] > .02f) drawRect(Color(0xFFFF6B6B), Offset(i * lane, 0f), Size(lane, keysTop), alpha = .22f * v.wrong[i]) }
    for (i in 1..3) drawLine(k.line, Offset(i * lane, 0f), Offset(i * lane, keysTop), w * .004f)
    val pos = r.pos
    fun y(at: Float) = line - (at - pos) / beat * row
    val band = row * .46f; drawRect(Brush.verticalGradient(listOf(Color.Transparent, k.glow.copy(alpha = .20f), k.glow.copy(alpha = .20f), Color.Transparent), line - band * 1.3f, line + band * 1.3f), Offset(0f, line - band * 1.3f), Size(w, band * 2.6f))
    for (i in 0..3) { val c = Offset((i + .5f) * lane, line); val q = lane * .46f; drawRoundRect(k.glow, c - Offset(q, band), Size(q * 2, band * 2), CornerRadius(lane * .14f), style = Stroke(w * .006f), alpha = .55f) }
    drawRect(Brush.horizontalGradient(listOf(Color.Transparent, k.glow, k.glow, Color.Transparent)), Offset(0f, line - h * .0022f), Size(w, h * .0044f))
    for (i in r.notes.indices) { if (i < r.next - 8) continue; val n = r.notes[i]; val mid = y(n.at); if (mid < -row * 1.2f) break; val one = min(1f, n.len / beat) * row * .90f; val foot = mid + one / 2; val tall = if (n.long) (n.len / beat - 1f) * row + one * .9f else one; val tl = Offset(n.lane * lane + lane * .045f, foot - tall); val s = Size(lane * .91f, tall)
        if (n.done) { if (n.long && (r.held[n.lane] === n || n.heldTo > 0f && foot - tall < keysTop)) drawPianoTile(tl, s, k, dark, true, n.left, (n.heldTo / n.len).coerceIn(.06f, 1f), if (r.held[n.lane] === n) .8f else 0f, path); continue }
        val glow = if (i == r.next && r.waiting) .55f + .45f * sin(t * 6f) else if (i == r.next && abs(n.at - pos) < beat * .5f) .5f else 0f; drawPianoTile(tl, s, k, dark, n.long, n.left, 0f, glow, path) }
    drawKeyboard(keysTop, h, { v.keys[it.coerceIn(0, 127)] }, k.glow)
    if (r.waiting && r.start.level <= 3) r.notes.getOrNull(r.next)?.let { n -> drawFinger(Offset((n.lane + .56f) * lane, y(n.at) + row * .12f + row * .05f * sin(t * 6f)), lane * .62f, 1f, sin(t * 6f) > 0) }
    for (q in v.rings) { val a = q.age / .6f; val c = Offset((q.lane + .5f) * lane, line); val col = if (q.mark == 3) Color(0xFFFFD84A) else k.glow; val g = lane * (.30f + .45f * easeIn(a, 0f, .8f)); drawRoundRect(col, c - Offset(g, g * .8f), Size(g * 2, g * 1.6f), CornerRadius(g * .4f), style = Stroke(w * .014f * (1 - a)), alpha = 1 - a); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(col.copy(alpha = .6f * (1 - a)), Color.Transparent), c, lane * .9f), lane * .9f, c) }
    v.dust.each { m -> val c = Offset(m.x * lane, line + m.y * h); drawQuaver(c, m.r * lane * .8f, if (dark) Color(0xFFFFE9A8) else lerp(k.glow, Color(0xFF3A1F55), .25f), (1f - m.k) * .95f, m.kind == 1, path) }
    if (r.waiting) pianoWord(ink, "The song waits for you", Offset(w / 2, h * .075f), 17f, 1f) else if (v.wordAge < .7f && v.word >= 2) { val a = v.wordAge / .7f; pianoWord(ink, if (v.word == 3) "Perfect" else "Good", Offset(w / 2, h * .075f), 19f, 1f - easeIn(a, .55f, 1f), v.word == 3) }
}
/** A word on a small card near the top, so it can be read over keys of any colour. */
private fun DrawScope.pianoWord(ink: TextMeasurer, word: String, at: Offset, dp: Float, alpha: Float, gold: Boolean = false) { val p = dp * density; val half = p * (word.length * .31f + 1.1f); drawRoundRect(Color.Black, at - Offset(half, p * .86f), Size(half * 2, p * 1.9f), CornerRadius(p), alpha = .14f * alpha); drawRoundRect(if (gold) Color(0xFFFFD84A) else Color(0xFFFFF6E8), at - Offset(half, p * .95f), Size(half * 2, p * 1.9f), CornerRadius(p), alpha = alpha); boardWords(ink, word, at, dp, Color(0xFF45215C), alpha = alpha) }
private fun hueOf(song: Int) = 178f + (30f + song * 47f) % 212f

@Composable
private fun PianoShelfCard(shelf: PianoShelf, level: Int, now: Int, onClose: () -> Unit, onPick: (Int) -> Unit) {
    val list = rememberLazyListState((now - 2).coerceAtLeast(0))
    Box(Modifier.fillMaxSize().background(Color(0xFF1C0F26).copy(alpha = .45f)).pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume() } }.padding(12.dp), contentAlignment = Alignment.Center) {
        Surface(Modifier.widthIn(max = 520.dp).fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 14.dp) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Songs", fontSize = 22.sp, fontWeight = FontWeight.Black)
                LazyColumn(Modifier.weight(1f, fill = false), list, verticalArrangement = Arrangement.spacedBy(7.dp)) { itemsIndexed(Piano.Songs) { i, s -> val ok = i < level
                    Surface(onClick = { onPick(i) }, enabled = ok, shape = RoundedCornerShape(18.dp), color = if (i == now) Look.Plum else Look.CreamDeep, contentColor = if (i == now) Color.White else Look.Ink) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Canvas(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp))) { val k = pianoInk(i, Look.dark); drawRect(Brush.verticalGradient(listOf(k.top, neon(hueOf(i) + 30, .8f, .62f)))); drawQuaver(center, size.width * .20f, Color.White, if (ok) 1f else .5f, i % 2 == 0, Path()) }
                            Column(Modifier.weight(1f)) { Text(s.name, fontSize = 16.sp, lineHeight = 19.sp, fontWeight = FontWeight.Black, maxLines = 1); Text(if (ok) s.by else "Opens at level ${i + 1}", fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, color = if (i == now) Color.White.copy(alpha = .85f) else Look.InkSoft, maxLines = 1) }
                            if (ok) { val n = shelf.stars[i] ?: 0; Canvas(Modifier.size(54.dp, 20.dp).semantics { contentDescription = "$n of 3 stars" }) { for (q in 0..2) drawFortShard(9, Offset(size.width * (.17f + .33f * q), size.height / 2), size.height * .32f, 0f, if (q < n) 1f else .22f, Path()) } } else Icon(Icons.Rounded.Lock, null, Modifier.size(20.dp), tint = Look.InkSoft)
                        }
                    }
                } }
                LookButton("Back to the piano", Modifier.fillMaxWidth()) { onClose() }
            }
        }
    }
}

// ==================== COVER AND GUIDE ====================

internal val PianoRhythmCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val w = size.width; val h = size.height; val bw = min(w * .62f, h * 1.1f); val x0 = (w - bw) / 2; val top = h * .07f; val bh = h * .86f; val path = Path(); val k = pianoInk(3, Look.dark); val box = CornerRadius(h * .09f)
    drawRoundRect(Color.Black, Offset(x0, top + h * .03f), Size(bw, bh), box, alpha = .25f); drawRoundRect(Brush.verticalGradient(listOf(k.top, k.low), top, top + bh), Offset(x0, top), Size(bw, bh), box); val lane = bw / 4; for (i in 1..3) drawLine(k.line, Offset(x0 + lane * i, top), Offset(x0 + lane * i, top + bh * .7f), bw * .008f)
    for ((l, y, tall) in listOf(Triple(0, .04f, .20f), Triple(3, .10f, .32f), Triple(1, .27f, .20f), Triple(2, .48f, .20f))) drawPianoTile(Offset(x0 + lane * l + lane * .06f, top + bh * y), Size(lane * .88f, bh * tall), k, Look.dark, l == 3, false, 0f, if (l == 2) 1f else 0f, path)
    drawContext.canvas.save(); drawContext.canvas.clipPath(Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(x0, top, x0 + bw, top + bh, box)) }); drawContext.transform.translate(x0, 0f); val old = drawContext.size; drawContext.size = Size(bw, h); drawKeyboard(top + bh * .74f, top + bh, { if (it == 64) 1f else 0f }, k.glow, 60, 8); drawContext.size = old; drawContext.canvas.restore()
    drawQuaver(Offset(x0 - h * .08f, h * .36f), h * .085f, Color.White, .95f, true, path); drawQuaver(Offset(x0 + bw + h * .07f, h * .55f), h * .08f, Color.White, .95f, false, path); drawQuaver(Offset(x0 + bw + h * .12f, h * .22f), h * .055f, Color.White, .8f, true, path)
}

private class PianoDemo(val k: PianoInk, val lane: Float, val line: Float, val path: Path)
private fun DrawScope.pianoDemo(song: Int, pressed: Int, glow: Float): PianoDemo { val k = pianoInk(song, Look.dark); val line = size.height * .62f; val lane = size.width / 4; drawRect(Brush.verticalGradient(listOf(k.top, k.low))); for (i in 1..3) drawLine(k.line, Offset(i * lane, 0f), Offset(i * lane, size.height), size.width * .006f); drawRect(k.glow, Offset(0f, line - size.height * .05f), Size(size.width, size.height * .10f), alpha = .22f); drawRect(k.glow, Offset(0f, line - 1.5f), Size(size.width, 3f)); drawKeyboard(size.height * .82f, size.height, { if (it == pressed) glow else 0f }, k.glow, 60, 10); return PianoDemo(k, lane, line, Path()) }
private fun DrawScope.demoRing(d: PianoDemo, lane: Int, a: Float) { if (a !in 0f..1f) return; val g = d.lane * (.3f + .45f * a); val c = Offset((lane + .5f) * d.lane, d.line); drawRoundRect(Color(0xFFFFD84A), c - Offset(g, g * .7f), Size(g * 2, g * 1.4f), CornerRadius(g * .4f), style = Stroke(size.width * .02f * (1 - a)), alpha = 1 - a); drawQuaver(c - Offset(0f, size.height * .25f * a), d.lane * .13f, d.k.glow, 1 - a, false, d.path) }

internal val PianoRhythmGuide = arcadeGuide(
    GuidePage("Tap keys on the line", "Touch each dark key as it reaches the glowing line. Every key plays the next note of the song.", 3.2f) { t, _ ->
        val at = listOf(.8f, 1.5f, 2.2f); val lanes = listOf(1, 2, 0); val last = at.indexOfLast { t >= it }; val d = pianoDemo(0, listOf(64, 67, 62).getOrElse(last) { 0 }, if (last >= 0) (1f - (t - at[last]) * 2.2f).coerceIn(0f, 1f) else 0f); val s = Size(d.lane * .9f, size.height * .19f)
        for (i in at.indices) if (t < at[i]) drawPianoTile(Offset(lanes[i] * d.lane + d.lane * .05f, d.line - (at[i] - t) * size.height * .42f - s.height / 2), s, d.k, Look.dark, false, false, 0f, 0f, d.path) else demoRing(d, lanes[i], (t - at[i]) * 1.8f)
        val to = at.indexOfFirst { t < it + .18f }.let { if (it < 0) 2 else it }; val from = max(0, to - 1); val q = easeIn(t, at[from] + .18f, at[to] - .05f); val x = (lanes[from] + (lanes[to] - lanes[from]) * (if (to == 0) 1f else q) + .5f) * d.lane; drawFinger(Offset(x, d.line + size.height * .02f), size.width * .13f, 1f, at.any { abs(t - it) < .13f })
    },
    GuidePage("Hold the long keys", "Keep your finger down on a long key until it has passed. It fills up with light.", 3.2f) { t, _ ->
        val d = pianoDemo(3, 64, if (t in .8f..2.2f) 1f else 0f); val tall = size.height * .62f; val foot = d.line + size.height * .09f - (.8f - t) * size.height * .42f; drawPianoTile(Offset(2 * d.lane + d.lane * .05f, foot - tall), Size(d.lane * .9f, tall), d.k, Look.dark, true, false, ((t - .8f) / 1.3f).coerceIn(0f, 1f), if (t in .8f..2.1f) .9f else 0f, d.path); demoRing(d, 2, (t - 2.15f) * 1.6f); drawFinger(Offset(2.5f * d.lane, d.line + size.height * .02f), size.width * .13f, 1f, t in .78f..2.15f)
    },
    GuidePage("The song waits for you", "Miss a key and the music simply stops until you play it. Good timing earns more stars.", 3f) { t, _ ->
        val d = pianoDemo(6, 65, if (t > 1.9f) (1f - (t - 1.9f) * 2f).coerceIn(0f, 1f) else 0f); val s = Size(d.lane * .9f, size.height * .19f); val y = min(d.line + size.height * .06f, d.line - (.7f - t) * size.height * .42f); val go = max(0f, t - 1.9f) * size.height * .42f
        if (t < 1.9f) drawPianoTile(Offset(d.lane * 1.05f, y - s.height / 2), s, d.k, Look.dark, false, false, 0f, if (t > .8f) .5f + .5f * sin(t * 9f) else 0f, d.path) else demoRing(d, 1, (t - 1.9f) * 1.5f); drawPianoTile(Offset(d.lane * 2.05f, min(y, d.line + size.height * .06f) - size.height * .30f + go - s.height / 2), s, d.k, Look.dark, false, false, 0f, 0f, d.path)
        drawFinger(Offset(d.lane * (2.9f - 1.4f * easeIn(t, 1.1f, 1.75f)), d.line + size.height * (.14f - .12f * easeIn(t, 1.1f, 1.75f))), size.width * .13f, 1f, t in 1.85f..2.1f)
    },
    GuidePage("Pick a song you like", "Each level opens a new song. Endless plays them all in a row, a little faster each time.", 3f) { t, _ ->
        val d = pianoDemo(9, listOf(60, 64, 67, 72, 67, 64)[(t * 2).toInt().coerceAtMost(5)], 1f - (t * 2) % 1f); for (i in 0..2) { val n = (i * 4 + 2); val k = pianoInk(n, Look.dark); val x = size.width * (.09f + .29f * i); val up = sin(t * 2.1f + i) * size.height * .015f + if ((t / 1f).toInt() == i) -size.height * .04f else 0f; val s = Size(size.width * .24f, size.height * .46f); drawRoundRect(Color.Black, Offset(x, size.height * .18f + up + size.height * .02f), s, CornerRadius(size.width * .04f), alpha = .18f); drawRoundRect(Brush.verticalGradient(listOf(k.glow, neon(hueOf(n) + 30, .7f, .48f)), size.height * .18f, size.height * .64f), Offset(x, size.height * .18f + up), s, CornerRadius(size.width * .04f)); drawQuaver(Offset(x + s.width / 2, size.height * .41f + up), size.width * .045f, Color.White, 1f, i % 2 == 0, d.path) }
    }
)
