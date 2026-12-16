package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// ==================== DRAWING ====================

/** The colour of each key, a rainbow from the low C to the high one. */
private val AnimalPianoKeys = listOf(Color(0xFFFF5A6E), Color(0xFFFF8E3C), Color(0xFFFFCB3A), Color(0xFF7CCF4E), Color(0xFF2FC4B2), Color(0xFF3FA2F0), Color(0xFF8B6CF0), Color(0xFFFF6FB5))

/** The little pictures songs are known by. */
internal fun DrawScope.drawAnimalPianoPicture(pic: Int, c: Offset, r: Float, t: Float = 0f) {
    when (pic) {
        TotPiano.PIC_STAR -> drawTotStar(c, r * .9f, 1f, sin(t * 2f) * 8f)
        TotPiano.PIC_SHEEP -> drawTotAnimal(5, c + Offset(0f, r * .15f), r * 1.7f, 0)
        TotPiano.PIC_BUN -> { drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFF5C27A), Color(0xFFC8823E)), c - Offset(r * .2f, r * .3f), r * 1.2f), c - Offset(r * .85f, r * .6f), Size(r * 1.7f, r * 1.25f))
            drawLine(Color(0xFFFFF4DE), c - Offset(r * .5f, r * .05f), c + Offset(r * .5f, -r * .05f), r * .2f, StrokeCap.Round); drawLine(Color(0xFFFFF4DE), c - Offset(0f, r * .5f), c + Offset(0f, r * .45f), r * .2f, StrokeCap.Round) }
        TotPiano.PIC_BOAT -> { drawPath(Path().apply { moveTo(c.x - r * .9f, c.y + r * .1f); lineTo(c.x + r * .9f, c.y + r * .1f); lineTo(c.x + r * .6f, c.y + r * .6f); lineTo(c.x - r * .6f, c.y + r * .6f); close() }, Color(0xFFE0483E))
            drawLine(Color(0xFF8A5A3A), c + Offset(0f, r * .1f), c - Offset(0f, r * .9f), r * .1f); drawPath(Path().apply { moveTo(c.x + r * .05f, c.y - r * .85f); lineTo(c.x + r * .7f, c.y); lineTo(c.x + r * .05f, c.y); close() }, Color.White)
            drawLine(Color(0xFF3FA2F0), c + Offset(-r, r * .72f), c + Offset(r, r * .72f), r * .16f, StrokeCap.Round) }
        TotPiano.PIC_BRIDGE -> { drawRect(Color(0xFFB9A7E8), c - Offset(r * .95f, r * .4f), Size(r * 1.9f, r * .9f)); drawArc(Color(0xFF8ED3F5), 180f, 180f, true, c + Offset(-r * .55f, r * .05f), Size(r * 1.1f, r * 1.0f))
            for (k in 0 until 4) drawRect(Color(0xFF8A78C8), c + Offset(-r * .95f + k * r * .58f, -r * .58f), Size(r * .3f, r * .22f)) }
        TotPiano.PIC_COW -> drawTotAnimal(2, c + Offset(0f, r * .15f), r * 1.7f, 0)
        TotPiano.PIC_BELL -> { drawPath(Path().apply { moveTo(c.x - r * .75f, c.y + r * .5f); cubicTo(c.x - r * .5f, c.y + r * .1f, c.x - r * .7f, c.y - r * .8f, c.x, c.y - r * .8f); cubicTo(c.x + r * .7f, c.y - r * .8f, c.x + r * .5f, c.y + r * .1f, c.x + r * .75f, c.y + r * .5f); close() },
            com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF1A0), Color(0xFFFFC83A), Color(0xFFD9942A)), c - Offset(r * .3f, r * .4f), r * 1.4f))
            drawCircle(Color(0xFFD9942A), r * .18f, c + Offset(0f, r * .62f)); drawCircle(Color(0xFFE0483E), r * .16f, c - Offset(0f, r * .88f)) }
        else -> { rotate(t * 30f, c) { for (k in 0 until 8) { val a = k * PI.toFloat() / 4f; drawLine(Color(0xFFFFB23D), c + Offset(kotlin.math.cos(a), sin(a)) * r * .7f, c + Offset(kotlin.math.cos(a), sin(a)) * r * .98f, r * .14f, StrokeCap.Round) } }
            drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF4A8), Color(0xFFFFC93C)), c - Offset(r * .2f, r * .2f), r * .8f), r * .58f, c) }
    }
}

private fun DrawScope.drawAnimalPianoNote(c: Offset, r: Float, colour: Color, alpha: Float) {
    drawOval(colour.copy(alpha = alpha), c - Offset(r * .6f, r * .42f), Size(r * 1.2f, r * .84f))
    drawLine(colour.copy(alpha = alpha), c + Offset(r * .52f, 0f), c + Offset(r * .52f, -r * 1.9f), r * .22f, StrokeCap.Round)
    drawLine(colour.copy(alpha = alpha), c + Offset(r * .52f, -r * 1.9f), c + Offset(r * 1.15f, -r * 1.4f), r * .22f, StrokeCap.Round)
}

/** Where things are: the stage with the animals on top, the piano below. */
private class AnimalPianoLay(val size: Size) {
    val g = min(size.width, size.height) * .025f
    val piano = Rect(g, size.height * .5f, size.width - g, size.height - g)
    val stage = Rect(g, g, size.width - g, piano.top - g * .4f)
    val rim = piano.height * .1f
    val keyArea = Rect(piano.left + rim, piano.top + rim * 1.6f, piano.right - rim, piano.bottom - rim * .7f)
    val keyW = keyArea.width / TotPiano.KEYS
    fun key(i: Int) = Rect(keyArea.left + i * keyW + keyW * .04f, keyArea.top, keyArea.left + (i + 1) * keyW - keyW * .04f, keyArea.bottom)
    fun keyAt(p: Offset): Int = if (p.y < keyArea.top - rim || p.y > piano.bottom || p.x < keyArea.left || p.x > keyArea.right) -1 else ((p.x - keyArea.left) / keyW).toInt().coerceIn(0, TotPiano.KEYS - 1)
    val animalSize = min(keyW * 1.5f, stage.height * .44f)
    fun home(i: Int) = Offset(keyArea.left + (i + .5f) * keyW, stage.bottom - animalSize * .36f)
}

private class AnimalPianoFloat(val key: Int, val born: Long, val drift: Float)

// ==================== SCREEN ====================

@Composable
internal fun AnimalPianoGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { AnimalPianoBoard(game, state, store, endless) }
}

@Composable
private fun AnimalPianoBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<TotPianoState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level && !TotPiano.finished(it)) }
    var now by remember(session) { mutableStateOf(saved?.let { if (TotPiano.finished(it)) TotPiano.next(it, Random.nextInt(1, 1_000_000)) else it } ?: TotPiano.new(level, endless, Random.nextInt(1, 1_000_000))) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    var frame by remember(session) { mutableLongStateOf(0L) }; val start = remember(session) { calmNanos() }
    val pressedAt = remember(session) { LongArray(TotPiano.KEYS) }; val down = remember(session) { mutableStateMapOf<PointerId, Int>() }
    val floats = remember(session) { mutableStateListOf<AnimalPianoFloat>() }
    var ballFrom by remember(session) { mutableIntStateOf(-1) }; var ballSince by remember(session) { mutableLongStateOf(0L) }
    var party by remember(session) { mutableLongStateOf(0L) }
    var hint by remember(session) { mutableStateOf<String?>(null) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var grown by remember(session) { mutableStateOf(false) }; var flash by remember(session) { mutableLongStateOf(0L) }
    val rng = remember(session) { Random(5) }
    LaunchedEffect(session) { while (true) { frame = withFrameNanos { it }; floats.removeAll { frame - it.born > 1_400_000_000L } } }
    LaunchedEffect(hint) { if (hint != null) { totFrameDelay(8000); hint = null } }
    fun shout(s: String) { scope.launch { cheer = s; delay(1500); if (cheer == s) cheer = null } }

    fun songDone(lay: AnimalPianoLay) {
        val s = now; party = calmNanos(); hint = null
        scope.launch { delay(300); store.playClip("tot_tada.wav", 0, .8f) }; haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        for (k in 0 until 6) sparks.totConfetti(Offset(lay.stage.left + lay.stage.width * (k + .5f) / 6f, lay.stage.top + lay.stage.height * .4f), lay.keyW * .2f, 2)
        shout(listOf("Bravo!", "Lovely song!", "Encore!")[s.song % 3])
        if (endless) { store.updateVaultBestScore(game, s.done + 1); scope.launch { delay(3400); if (now === s) { now = TotPiano.next(s, Random.nextInt(1, 1_000_000)); ballFrom = -1 } } }
        else if (!finished) { finished = true; scope.launch { delay(2800); store.recordVaultWin(game, TotPiano.Songs[s.song].notes.size * 5, "Song played!", 3) } }
    }

    fun play(key: Int, lay: AnimalPianoLay) {
        val t = calmNanos(); pressedAt[key] = t
        val before = now; val (next, right) = TotPiano.press(before, key); now = next
        if (now.voices) store.playClip(totAnimalVoice(TotPiano.Animals[key]), TotPiano.Midi[key] - 65, .75f) else store.playClip("tot_key_${TotPiano.Midi[key]}.wav", 0, .85f)
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        floats += AnimalPianoFloat(key, t, rng.nextFloat() * 2f - 1f); if (floats.size > 24) floats.removeAt(0)
        if (right) { ballFrom = key; ballSince = t; if (key == TotPiano.nextKey(now)) ballFrom = -2
            sparks.burst(lay.key(key).topCenter + Offset(0f, lay.keyW * .3f), AnimalPianoKeys[key], lay.keyW * .25f, 6, .7f)
            if (TotPiano.finished(now)) songDone(lay) else if (TotPiano.phraseEnded(now)) store.playClip("tot_star.wav", 4, .35f) }
    }

    val current by rememberUpdatedState(now)
    val song = TotPiano.Songs[now.song]
    GameTable(
        ratio = { wide -> if (wide) 2.0f else .8f },
        top = { m, _ ->
            val (ph, phs) = TotPiano.phrase(now)
            when {
                now.free -> GoalCard(m, if (endless) "Endless  ·  Free play" else "Level $level  ·  Free play", "Tap any key to sing", 0f, "${now.played}", "notes")
                endless -> GoalCard(m, "Endless  ·  ${song.name}", "Line ${ph.coerceAtMost(phs)} of $phs", TotPiano.progress(now), "${now.done + if (TotPiano.finished(now)) 1 else 0}", "songs")
                else -> GoalCard(m, "Level $level  ·  ${song.name}", "Line ${ph.coerceAtMost(phs)} of $phs", TotPiano.progress(now), "${now.at}/${song.notes.size}", "notes")
            }
        },
        tools = { m, wide ->
            ToolGrid(m, wide,
                { ToolTile(it, if (now.free) Icons.Rounded.LibraryMusic else Icons.Rounded.MusicNote, if (now.free) "Song" else "Free play", active = now.free) { store.playTap(); now = now.copy(free = !now.free); hint = null } },
                { ToolTile(it, Icons.Rounded.Pets, "Animals", active = now.voices) { now = now.copy(voices = !now.voices); store.playClip(if (now.voices) totAnimalVoice(TotPiano.Animals[4]) else "tot_key_67.wav", 0, .7f) } },
                { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", ready = !TotPiano.finished(now)) { store.playTap(); hint = TotPiano.hint(now); flash = calmNanos() } },
                { TotLockTile(it) { grown = true } })
        }
    ) { wide ->
        Box(Modifier.fillMaxSize()) {
            Canvas(
                Modifier.fillMaxSize().semantics { contentDescription = if (now.free) "A piano with eight animal keys. Tap any key." else "A piano with eight animal keys. Playing ${song.name}: tap the glowing key." }
                    .pointerInput(session) {
                        awaitPointerEventScope {
                            while (true) {
                                val e = awaitPointerEvent(); val lay = AnimalPianoLay(Size(size.width.toFloat(), size.height.toFloat()))
                                for (ch in e.changes) {
                                    if (ch.changedToDown()) { val k = lay.keyAt(ch.position); if (k >= 0) { down[ch.id] = k; play(k, lay); ch.consume() } }
                                    else if (ch.pressed && down.containsKey(ch.id)) { val k = lay.keyAt(ch.position); if (k >= 0 && k != down[ch.id]) { down[ch.id] = k; play(k, lay) }; ch.consume() }
                                    else if (!ch.pressed) down.remove(ch.id)
                                }
                            }
                        }
                    }
            ) {
                val tn = frame; val t = (tn - start).coerceAtLeast(0L) / 1e9f; val lay = AnimalPianoLay(size); val s = now; val dark = Look.dark
                val partyK = if (party == 0L) 0f else ((tn - party) / 1e9f).let { if (it in 0f..3f) 1f - (it / 3f).let { k -> k * k } else 0f }
                // The stage: a soft curtain, a spotlight and a wooden floor.
                val st = lay.stage
                drawRoundRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF3A2558), Color(0xFF5A3A78)) else listOf(Color(0xFFFFE3F0), Color(0xFFFFF4D6)), st.top, st.bottom), st.topLeft, st.size, CornerRadius(lay.g * 1.5f))
                clipRect(st.left, st.top, st.right, st.bottom) {
                    for (k in 0..9) { val x = st.left + st.width * k / 9f; drawLine(Color(if (dark) 0x22FFFFFF else 0x18E05A8A), Offset(x, st.top), Offset(x, st.top + st.height * .22f), st.width / 30f) }
                    drawArc(if (dark) Color(0xFF8E3A6A) else Color(0xFFFF7EAE), 0f, 180f, true, Offset(st.left - st.width * .1f, st.top - st.height * .2f), Size(st.width * 1.2f, st.height * .36f))
                    for (k in 0 until 9) drawCircle(if (dark) Color(0xFF8E3A6A) else Color(0xFFFF7EAE), st.width / 18f, Offset(st.left + st.width * (k + .5f) / 9f, st.top + st.height * .12f))
                    drawRect(Brush.verticalGradient(listOf(Color(0xFFD9A066), Color(0xFFB07A44)), st.bottom - st.height * .16f, st.bottom), Offset(st.left, st.bottom - st.height * .16f), Size(st.width, st.height * .16f))
                }
                // The song strip: this line of the song as coloured dots, done ones with a star.
                if (!s.free) { val notes = TotPiano.Songs[s.song].notes; val ends = TotPiano.Songs[s.song].phrases
                    val pi = ends.indexOfFirst { s.at < it }.let { if (it < 0) ends.size - 1 else it }; val from = if (pi == 0) 0 else ends[pi - 1]; val to = ends[pi]
                    val r = min(st.width / (to - from + 3.5f) * .4f, st.height * .075f); val y = st.top + st.height * .36f; val gap = r * 2.5f
                    drawAnimalPianoPicture(TotPiano.Songs[s.song].picture, Offset(st.left + st.width * .09f, y), st.width * .055f, t)
                    for (k in from until to) { val x = st.left + st.width * .56f + (k - from - (to - from - 1) / 2f) * gap; val c = Offset(x, y); val col = AnimalPianoKeys[notes[k]]
                        if (k < s.at) { drawCircle(col, r, c); drawTotStar(c, r * .62f, 1f) }
                        else if (k == s.at) { val b = 1f + .18f * sin(t * 6f); drawCircle(col.copy(alpha = .3f), r * 1.5f * b, c); drawCircle(col, r * b, c); drawCircle(Color.White, r * b, c, style = Stroke(r * .2f)) }
                        else drawCircle(col.copy(alpha = .45f), r * .78f, c) } }
                // The animals, each over its key: they hop up and sing when it is played, and dance when the song is done.
                for (i in 0 until TotPiano.KEYS) { val since = (tn - pressedAt[i]) / 1e9f; val hop = if (pressedAt[i] == 0L || since > .55f) 0f else sin((since / .55f) * PI.toFloat())
                    val dance = if (partyK > 0f) abs(sin(t * 7f + i * .8f)) * partyK else 0f
                    val c = lay.home(i) - Offset(0f, lay.animalSize * (.3f * hop + .18f * dance)); val sing = hop > .05f || dance > .3f
                    drawOval(Color.Black.copy(alpha = .16f), Offset(c.x - lay.animalSize * .3f, lay.home(i).y + lay.animalSize * .36f), Size(lay.animalSize * .6f, lay.animalSize * .1f))
                    rotate(if (dance > 0f) sin(t * 7f + i) * 8f * partyK else 0f, c) { drawTotAnimal(TotPiano.Animals[i], c, lay.animalSize * (1f + .08f * hop), if (sing) 1 else if (((t + i * .7f) % 4f) < .15f) 2 else 0) } }
                // Notes float up from the animals who sang.
                for (f in floats) { val k = ((tn - f.born) / 1.4e9f).coerceIn(0f, 1f); val c = lay.home(f.key) + Offset(f.drift * lay.keyW * .5f * k + sin(k * 9f) * lay.keyW * .08f, -lay.animalSize * (.55f + 1.4f * k))
                    drawAnimalPianoNote(c, lay.keyW * .16f, AnimalPianoKeys[f.key], (1f - k) * .95f) }
                // The piano: a red toy case and big rainbow keys.
                val p = lay.piano
                drawRoundRect(Color.Black.copy(alpha = .25f), p.topLeft + Offset(0f, lay.rim * .35f), p.size, CornerRadius(lay.rim * 1.2f))
                drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFE85A5A), Color(0xFFB8333A)), p.top, p.bottom), p.topLeft, p.size, CornerRadius(lay.rim * 1.2f))
                drawRoundRect(Color.White.copy(alpha = .3f), p.topLeft + Offset(lay.rim * .5f, lay.rim * .3f), Size(p.width - lay.rim, lay.rim * .35f), CornerRadius(lay.rim * .2f))
                for (k in 0 until 5) drawCircle(Color(0xFFFFD84A), lay.rim * .22f, Offset(p.left + p.width * (k + 1) / 6f, p.top + lay.rim * .95f))
                val next = TotPiano.nextKey(s); val flashK = if (flash == 0L) 0f else (1f - (tn - flash) / 1.6e9f).coerceIn(0f, 1f)
                for (i in 0 until TotPiano.KEYS) { val r = lay.key(i); val since = (tn - pressedAt[i]) / 1e9f; val press = if (pressedAt[i] == 0L) 0f else (1f - since / .22f).coerceIn(0f, 1f)
                    val col = AnimalPianoKeys[i]; val sink = lay.rim * .35f * press; val cr = CornerRadius(r.width * .16f)
                    drawRoundRect(lerp(col, Color.Black, .35f), Offset(r.left, r.top + lay.rim * .35f), Size(r.width, r.height), cr)
                    drawRoundRect(Brush.verticalGradient(listOf(lerp(col, Color.White, .35f), col, lerp(col, Color.Black, .1f + .1f * press)), r.top + sink, r.bottom + sink), Offset(r.left, r.top + sink), r.size, cr)
                    drawRoundRect(Color.White.copy(alpha = .45f), Offset(r.left + r.width * .14f, r.top + sink + r.height * .05f), Size(r.width * .2f, r.height * .55f), CornerRadius(r.width * .1f))
                    if (i == next) { val glow = .55f + .45f * sin(t * 6f) + flashK
                        drawRoundRect(Color.White.copy(alpha = (.25f * glow).coerceAtMost(.6f)), Offset(r.left, r.top + sink), r.size, cr)
                        drawRoundRect(Color.White, Offset(r.left - lay.rim * .12f, r.top + sink - lay.rim * .12f), Size(r.width + lay.rim * .24f, r.height + lay.rim * .24f), CornerRadius(r.width * .2f), style = Stroke(lay.rim * (.16f + .1f * glow))) }
                    // A small animal badge on every key, so a child knows whose key it is.
                    drawCircle(Color.White.copy(alpha = .85f), r.width * .3f, Offset(r.center.x, r.bottom - r.width * .42f + sink))
                    drawTotAnimal(TotPiano.Animals[i], Offset(r.center.x, r.bottom - r.width * .4f + sink), r.width * .48f, 0) }
                // The ball bounces on the key to play next, hopping over from the last one.
                if (next >= 0) { val target = lay.key(next).topCenter; val hopK = if (ballFrom >= 0) ((tn - ballSince) / 2.6e8f).coerceIn(0f, 1f) else 1f
                    val from = if (ballFrom >= 0) lay.key(ballFrom).topCenter else target; val x = from.x + (target.x - from.x) * hopK
                    val bounce = abs(sin(t * 4.5f)); val y = target.y - lay.rim * .5f - lay.keyW * (.35f * bounce + .5f * sin(hopK * PI.toFloat()) * (if (ballFrom >= 0 && ballFrom != next) 1f else 0f))
                    val br = lay.keyW * .14f
                    drawOval(Color.Black.copy(alpha = .2f * (1f - bounce * .5f)), Offset(target.x - br, target.y - lay.rim * .1f), Size(br * 2f, br * .5f))
                    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, Color(0xFFFFE07A), Color(0xFFFFA92E)), Offset(x - br * .3f, y - br * .3f), br * 1.4f), br, Offset(x, y)) }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            CalmHintCard(hint, false) { hint = null }
        }
    }
    TotGrownUps(grown, store, game, endless, state.dailyModeActive, now.pace, onPace = { p -> now = TotPiano.new(1, true, Random.nextInt(1, 1_000_000), p, now.done, now.recent, now.voices); grown = false }, onClose = { grown = false }) {
        if (endless) {
            androidx.compose.material3.Text("Pick a song", color = Look.Ink, fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Black)
            for (row in TotPiano.Songs.indices.chunked(4)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (i in row) TotPictureButton(TotPiano.Songs[i].name, Modifier.weight(1f).height(56.dp), on = now.song == i && !now.free, onClick = { now = TotPiano.pick(now, i); grown = false; ballFrom = -1 }) { drawAnimalPianoPicture(TotPiano.Songs[i].picture, center, size.minDimension * .34f) }
            }
        }
    }
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.animalPianoDemo(t: Float, pressed: Int, next: Int, voicesUp: Boolean = false) {
    val lay = AnimalPianoLay(size)
    drawRoundRect(Color(0xFFFFE9F2), lay.stage.topLeft, lay.stage.size, CornerRadius(lay.g))
    for (i in 0 until TotPiano.KEYS) { val hop = if (i == pressed) .3f else 0f; drawTotAnimal(TotPiano.Animals[i], lay.home(i) - Offset(0f, lay.animalSize * hop), lay.animalSize, if (i == pressed || voicesUp) 1 else 0) }
    if (pressed >= 0) drawAnimalPianoNote(lay.home(pressed) - Offset(-lay.keyW * .3f, lay.animalSize * (.8f + (t % 1f) * .5f)), lay.keyW * .16f, AnimalPianoKeys[pressed], 1f - (t % 1f))
    val p = lay.piano
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFE85A5A), Color(0xFFB8333A)), p.top, p.bottom), p.topLeft, p.size, CornerRadius(lay.rim * 1.2f))
    for (i in 0 until TotPiano.KEYS) { val r = lay.key(i); val col = AnimalPianoKeys[i]; val sink = if (i == pressed) lay.rim * .3f else 0f
        drawRoundRect(lerp(col, Color.Black, .35f), Offset(r.left, r.top + lay.rim * .35f), r.size, CornerRadius(r.width * .16f))
        drawRoundRect(Brush.verticalGradient(listOf(lerp(col, Color.White, .35f), col), r.top + sink, r.bottom), Offset(r.left, r.top + sink), r.size, CornerRadius(r.width * .16f))
        if (i == next) drawRoundRect(Color.White, Offset(r.left - lay.rim * .1f, r.top - lay.rim * .1f), Size(r.width + lay.rim * .2f, r.height + lay.rim * .2f), CornerRadius(r.width * .2f), style = Stroke(lay.rim * (.2f + .08f * sin(t * 6f))))
        drawTotAnimal(TotPiano.Animals[i], Offset(r.center.x, r.bottom - r.width * .4f + sink), r.width * .48f, 0) }
    if (next >= 0) { val c = lay.key(next).topCenter - Offset(0f, lay.rim * .5f + lay.keyW * .35f * abs(sin(t * 4.5f))); drawCircle(Color(0xFFFFC23A), lay.keyW * .14f, c) }
}

internal val AnimalPianoCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val s = min(size.width, size.height) * .9f
    val o = Offset((size.width - s * 1.25f) / 2f, (size.height - s * .9f) / 2f)
    drawIntoPianoArea(o, Size(s * 1.25f, s * .9f)) { animalPianoDemo(.4f, 4, 2) }
}

private inline fun DrawScope.drawIntoPianoArea(o: Offset, area: Size, crossinline paint: DrawScope.() -> Unit) {
    val keep = drawContext.size; drawContext.transform.translate(o.x, o.y); drawContext.size = area; paint(); drawContext.size = keep; drawContext.transform.translate(-o.x, -o.y)
}

internal val AnimalPianoGuide = arcadeGuide(
    GuidePage("Tap a key", "Every key has an animal. Tap it and the animal pops up and sings.", 3f) { t, _ ->
        val k = ((t / .75f).toInt()) % TotPiano.KEYS; animalPianoDemo(t, k, -1)
        val lay = AnimalPianoLay(size); drawFinger(lay.key(k).center, lay.keyW * .5f, 1f, true)
    },
    GuidePage("Play a song", "The bouncing ball shows the next key. Tap it and the song goes on.", 3f) { t, _ ->
        val notes = TotPiano.Songs[2].notes; val i = (t / .5f).toInt().coerceAtMost(5); animalPianoDemo(t, if (t % .5f < .25f) notes[i] else -1, notes[(i + 1).coerceAtMost(notes.size - 1)])
    },
    GuidePage("Animal voices", "Tap the paw to hear the animals sing the tune in their own voices.", 3f) { t, _ -> animalPianoDemo(t, ((t / .4f).toInt()) % TotPiano.KEYS, -1, true) },
    GuidePage("Free play", "Tap Free play to make your own music. Grown-ups hold the lock for Endless songs.", 3f) { t, _ -> animalPianoDemo(t, listOf(0, 4, 2, 7, 5, 3)[((t / .5f).toInt()) % 6], -1) }
)
