package com.topgames.ui.games

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/*
 * Word Bloom: a flower with a letter on every petal and one on its heart, standing over a garden bed. Trace touching petals to
 * spell words; garden words open the flower a little more and grow in the bed, other real words drop a seed in the jar.
 */

private const val WBPI = PI.toFloat()
private val BloomColours = listOf(
    listOf(Color(0xFFFFB3C7), Color(0xFFF0507E)), listOf(Color(0xFFFFD38A), Color(0xFFF28C28)), listOf(Color(0xFFC9B5FF), Color(0xFF7D55E0)),
    listOf(Color(0xFFA8E6FF), Color(0xFF2A9BD6)), listOf(Color(0xFFFFF0A0), Color(0xFFE8B820)), listOf(Color(0xFFFFB8A8), Color(0xFFE0503C))
)

private class BloomLook {
    var clock = 0f; var shakeAt = -9f; var bloomAt = -9f; val grewAt = HashMap<String, Float>(); var seedAt = -9f; var seedFrom = Offset.Zero
    val path = ArrayList<Int>(); val addedAt = ArrayList<Long>(); var finger: Offset? = null; var again: String? = null; var againAt = -9f
}

@Composable
internal fun WordBloomGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) = WordFiles("common", "dictionary") {
    val daily = state.dailyModeActive; val endless = !daily && game.id in state.config.endlessGames
    key(endless, daily) { BloomBed(game, state, store, endless, daily) }
}

@Composable
private fun BloomBed(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean, daily: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<WordBloomState>(store, game.id, session) { it.endless == endless && it.daily == daily && (endless || daily || it.level == level) && it.targets.isNotEmpty() }
    fun fresh(grown: Int, seeds: Int) = WordBloom.make(level, if (daily) currentEpochDay().toInt() else if (endless) Random.nextInt(1, 1_000_000) else level * 7 + 3, endless, WordCommon.all(), WordCommon.prefixes(), grown, seeds, daily)
    var now by remember(session) { mutableStateOf(saved ?: fresh(0, 0)) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(); val sparks = remember(session) { Sparks() }
    val look = remember(session) { BloomLook() }; val rng = remember(session) { Random(now.seed + 11) }
    var note by remember(session) { mutableStateOf(if (now.found.isEmpty() && now.level <= 2) "Trace touching petals to spell a word. The heart touches every petal." else "Find ${now.targets.size} garden words to make it bloom") }
    var cheer by remember(session) { mutableStateOf<String?>(null) }; var word by remember(session) { mutableStateOf("") }
    val bloom by animateFloatAsState(now.found.count { it in now.targets } / now.targets.size.toFloat(), spring(dampingRatio = .55f, stiffness = Spring.StiffnessVeryLow))
    var frame by remember { mutableStateOf(0L) }
    LaunchedEffect(session) { val start = withFrameNanos { it }; while (true) withFrameNanos { look.clock = (it - start) / 1e9f; frame = it } }
    LaunchedEffect(session) { delay(4200); if (note.startsWith("Trace") || note.startsWith("Find")) note = "" }

    fun complete() {
        val s = now; if (!s.done || finished) return
        look.bloomAt = look.clock; store.playEffect(FoleyEffect.SUGAR_WIN); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (endless) scope.launch { cheer = "In full bloom!"; delay(2300); cheer = null; val g = s.grown + 1; store.updateVaultBestScore(game, g); now = fresh(g, s.seeds); look.grewAt.clear(); note = "Flower ${g + 1}: find ${now.targets.size} garden words" }
        else { finished = true; scope.launch { cheer = "In full bloom!"; delay(1700); store.recordVaultWin(game, WordBloom.score(s), if (daily) "Daily garden done!" else "In full bloom!", WordBloom.stars(s)) } }
    }
    fun send(w: String, from: Offset) {
        val (s, r) = WordBloom.submit(now, w) { WordBank.isWord(it) }
        when (r) {
            BloomResult.GARDEN -> { now = s; look.grewAt[w] = look.clock; store.playClip("word_found_${1 + rng.nextInt(3)}.wav"); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                sparks.burst(from, BloomColours[s.found.size % BloomColours.size][1], 34f, 10); sparks.say(w.uppercase(), from - Offset(0f, 70f), Color.White, true); complete() }
            BloomResult.BONUS -> { now = s; look.seedAt = look.clock; look.seedFrom = from; store.playClip("chime_metal_${1 + rng.nextInt(8)}.wav", gain = .7f); sparks.say("Bonus: ${w.uppercase()}", from - Offset(0f, 70f), Color(0xFFFFE08A)) }
            BloomResult.AGAIN -> { look.again = w; look.againAt = look.clock; store.playClip("word_marker.wav", gain = .6f); sparks.say("Found already", from - Offset(0f, 60f), Color.White) }
            BloomResult.SHORT -> {}
            BloomResult.NOT_A_WORD -> { look.shakeAt = look.clock; store.playClip("word_no.wav", gain = .7f); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
        }
    }

    SportTable(
        top = { m, _ ->
            val s = now; val got = s.found.count { it in s.targets }
            GoalCard(m, if (daily) "Daily garden" else if (endless) "Endless garden  ·  Flower ${s.grown + 1}" else "Level ${s.level}", "Words $got of ${s.targets.size}", got / s.targets.size.toFloat(), badge = "${s.seeds}", badgeLabel = "seeds")
        },
        tools = { m, wide ->
            ToolGrid(m, wide,
                { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", ready = !finished && !now.done) { val (s, i) = WordBloom.hint(now); if (i < 0) return@ToolTile; now = s; store.playClip("word_flip_${1 + rng.nextInt(3)}.wav"); if (s.targets[i] in s.found) { look.grewAt[s.targets[i]] = look.clock; complete() } } },
                { ToolTile(it, Icons.Rounded.Refresh, "Turn", ready = !finished) { now = WordBloom.spin(now, rng); look.path.clear(); word = ""; store.playClip("wood_piece_lift.wav", gain = .6f) } },
                { if (!daily) EndlessTool(it, store, game.id, endless, !finished) })
        }, slim = .52f, broad = 1.55f
    ) { wide ->
        Box(Modifier.fillMaxSize().sportFrame()) {
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Word Bloom flower. Petals ${now.ring.uppercase().toList().joinToString(" ")}, heart ${now.heart.uppercaseChar()}. ${now.found.size} words found." }.pointerInput(session) {
                awaitEachGesture {
                    val down = awaitFirstDown(); down.consume(); if (finished) return@awaitEachGesture
                    val lay = bloomLayout(Size(size.width.toFloat(), size.height.toFloat()), now.size)
                    fun hit(p: Offset): Int? { for (i in 0..now.size) { val c = lay.node(i); if ((p - c).getDistance() < lay.hit(i)) return i }; return null }
                    look.path.clear(); look.addedAt.clear(); val first = hit(down.position) ?: return@awaitEachGesture
                    look.path += first; look.addedAt += down.uptimeMillis; look.finger = down.position; word = now.letter(first).toString(); store.playClip("chime_bamboo_1.wav", gain = .5f)
                    var lift = down.uptimeMillis
                    while (true) {
                        val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume(); lift = ch.uptimeMillis
                        if (!ch.pressed) break
                        look.finger = ch.position; val h = hit(ch.position) ?: continue; val n = now.size
                        if (look.path.size >= 2 && h == look.path[look.path.size - 2]) { look.path.removeAt(look.path.size - 1); look.addedAt.removeAt(look.addedAt.size - 1) }
                        else if (h !in look.path && WordBloom.touching(look.path.last(), h, n)) { look.path += h; look.addedAt += ch.uptimeMillis; store.playClip("chime_bamboo_${1 + (look.path.size - 1) % 8}.wav", gain = .5f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                        word = look.path.joinToString("") { now.letter(it).toString() }
                    }
                    // A petal touched only as the finger lifted off was not meant.
                    if (look.path.size > 1 && lift - look.addedAt.last() < 35) { look.path.removeAt(look.path.size - 1); look.addedAt.removeAt(look.addedAt.size - 1) }
                    val w = look.path.joinToString("") { now.letter(it).toString() }; val at = lay.heart - Offset(0f, lay.r * 1.25f)
                    look.path.clear(); look.finger = null; word = ""
                    if (w.length >= 3) send(w, at) else if (w.length == 2) { look.shakeAt = look.clock; note = "Words need three letters or more" }
                }
            }) {
                frame; val s = now; val lay = bloomLayout(size, s.size); val t = look.clock
                drawGarden(t, Look.dark)
                drawBed(s, lay, t, ink, look.grewAt)
                drawStem(lay, bloom, t)
                drawFlower(s, lay, bloom, look, t, ink)
                // The word being traced, in a little leaf-shaped label above the flower.
                val shown = word
                if (shown.isNotEmpty()) { val m = ink.measure(shown.uppercase(), TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp, color = Color(0xFF2E3D1F))); val w = m.size.width + 36.dp.toPx(); val h = m.size.height + 12.dp.toPx(); val o = Offset(size.width / 2 - w / 2, (lay.heart.y - lay.r * 1.14f - h - 6.dp.toPx()).coerceAtLeast(6.dp.toPx()))
                    drawRoundRect(Color.Black.copy(alpha = .18f), o + Offset(0f, 3.dp.toPx()), Size(w, h), CornerRadius(h / 2)); drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFF6FBE8), Color(0xFFDDEFC4)), o.y, o.y + h), o, Size(w, h), CornerRadius(h / 2)); drawText(m, topLeft = o + Offset(18.dp.toPx(), 6.dp.toPx())) }
                drawJar(s, lay, look, t, ink)
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer); if (cheer == null) NotePill(note, Alignment.TopCenter)
        }
    }
}

// ==================== LAYOUT ====================

private class BloomLayout(val size: Size, val n: Int) {
    val bedTop = size.height * .66f
    val r = min(size.width * .40f, size.height * .25f)
    val heart = Offset(size.width / 2, min(size.height * .36f, bedTop - r * 1.15f).coerceAtLeast(r * 1.35f))
    fun angle(i: Int) = -WBPI / 2 + i * 2 * WBPI / n
    fun node(i: Int) = if (i == n) heart else heart + Offset(cos(angle(i)), sin(angle(i))) * (r * .66f)
    fun hit(i: Int) = if (i == n) r * .30f else r * .26f
}
private fun bloomLayout(size: Size, n: Int) = BloomLayout(size, n)

// ==================== DRAWING ====================

private val BloomStars = List(24) { Offset(((it * 37) % 100) / 100f, ((it * 53) % 45) / 100f) }

/** Sky, hills, a fence and grass: morning light, or dusk with fireflies in the dark look. */
private fun DrawScope.drawGarden(t: Float, dark: Boolean) {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF1E1D4A), Color(0xFF51407A), Color(0xFFB0718A)) else listOf(Color(0xFF9ED8F5), Color(0xFFD7F0FA), Color(0xFFFFF6E0)), 0f, h * .7f))
    val sun = Offset(w * .82f, h * .12f); drawCircle(SafeBrush.radialGradient(listOf(if (dark) Color(0x55FFD3B0) else Color(0xAAFFF8D8), Color.Transparent), sun, w * .35f), w * .35f, sun); drawCircle(if (dark) Color(0xFFF6E7C8) else Color(0xFFFFF6CF), w * .055f, sun)
    if (dark) for ((i, p) in BloomStars.withIndex()) drawCircle(Color.White.copy(alpha = .3f + .3f * sin(t * 1.5f + i)), 1.6f, Offset(p.x * w, p.y * h))
    else for (i in 0..2) { val x = ((i * .37f + t * .008f) % 1.3f - .15f) * w; val y = h * (.08f + .07f * i); val r = w * .05f; for (j in 0..3) drawCircle(Color.White.copy(alpha = .8f), r * (.8f + .3f * (j % 2)), Offset(x + r * (j - 1.5f) * 1.1f, y - (if (j % 3 == 1) r * .4f else 0f))) }
    fun hill(y: Float, amp: Float, col: Color, ph: Float) { val p = Path(); p.moveTo(0f, h); p.lineTo(0f, y); for (i in 0..24) { val x = w * i / 24f; p.lineTo(x, y - amp * sin(i / 24f * 5f + ph)) }; p.lineTo(w, h); p.close(); drawPath(p, col) }
    hill(h * .50f, h * .025f, if (dark) Color(0xFF4A3F78) else Color(0xFFB8DFA6), 0f); hill(h * .56f, h * .02f, if (dark) Color(0xFF3B3366) else Color(0xFF94CC84), 2f)
    // A white fence.
    val fy = h * .60f; val post = w / 14f
    drawRect(if (dark) Color(0xFFCFC6DE) else Color.White, Offset(0f, fy + h * .012f), Size(w, h * .010f)); drawRect(if (dark) Color(0xFFCFC6DE) else Color.White, Offset(0f, fy + h * .036f), Size(w, h * .010f))
    for (i in 0..14) { val x = i * post; val p = Path().apply { moveTo(x - post * .16f, fy + h * .06f); lineTo(x - post * .16f, fy); lineTo(x, fy - h * .012f); lineTo(x + post * .16f, fy); lineTo(x + post * .16f, fy + h * .06f); close() }; drawPath(p, if (dark) Color(0xFFDCD3EA) else Color(0xFFFDFDFB)); drawPath(p, Color.Black.copy(alpha = .08f), style = Stroke(1f)) }
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF2F5A3A), Color(0xFF1E3F29)) else listOf(Color(0xFF7CC46A), Color(0xFF4E9E4A)), fy + h * .05f, h), Offset(0f, fy + h * .05f), Size(w, h))
    for (i in 0 until 60) { val x = (i * 97 % 100) / 100f * w; val y = fy + h * .07f + (i * 31 % 100) / 100f * h * .30f; val sway = sin(t * 1.3f + i) * 2.5f; drawLine((if (dark) Color(0xFF3F7A4C) else Color(0xFF9AD986)).copy(alpha = .7f), Offset(x, y), Offset(x + sway, y - 7.dp.toPx()), 1.6f, StrokeCap.Round) }
    if (dark) for (i in 0 until 9) { val x = w * (.1f + .8f * ((i * 0.37f + sin(t * .3f + i) * .08f) % 1f)); val y = h * (.45f + .2f * ((i * .29f) % 1f)) + sin(t * .9f + i * 2) * 14f; val a = (.4f + .6f * sin(t * 2.3f + i * 1.7f)).coerceAtLeast(0f); drawCircle(SafeBrush.radialGradient(listOf(Color(0xCCFFF59A), Color.Transparent), Offset(x, y), 12f), 12f, Offset(x, y), alpha = a); drawCircle(Color(0xFFFFFBD0), 2f, Offset(x, y), alpha = a) }
    // Two butterflies drift about.
    for (k in 0..1) { val x = w * (.5f + .38f * sin(t * .23f + k * 3f)); val y = h * (.18f + .1f * sin(t * .41f + k)) ; drawButterfly(Offset(x, y), w * .028f, t * 9f + k, if (k == 0) Color(0xFFFF9EC4) else Color(0xFFFFD36B)) }
}
private fun DrawScope.drawButterfly(c: Offset, s: Float, beat: Float, col: Color) {
    val k = .35f + .65f * abs(sin(beat))
    for (side in listOf(-1f, 1f)) { drawOval(col, Offset(c.x + (if (side < 0) -s * 1.1f * k else 0f), c.y - s * .9f), Size(s * 1.1f * k, s)); drawOval(col.copy(alpha = .85f), Offset(c.x + (if (side < 0) -s * .8f * k else 0f), c.y - s * .1f), Size(s * .8f * k, s * .7f)) }
    drawLine(Color(0xFF3B2A2A), c - Offset(0f, s * .8f), c + Offset(0f, s * .6f), s * .18f, StrokeCap.Round)
}

private fun DrawScope.drawStem(lay: BloomLayout, bloom: Float, t: Float) {
    val base = Offset(size.width / 2, lay.bedTop + 10f); val top = lay.heart + Offset(0f, lay.r * .2f); val sway = sin(t * .8f) * 4f
    val p = Path().apply { moveTo(base.x, base.y); cubicTo(base.x + 18f + sway, (base.y + top.y) / 2, top.x - 14f + sway, (base.y + top.y) / 2, top.x, top.y) }
    drawPath(p, Color(0xFF2F7A3A), style = Stroke(lay.r * .085f, cap = StrokeCap.Round)); drawPath(p, Color(0xFF5DB04E), style = Stroke(lay.r * .04f, cap = StrokeCap.Round))
    for ((side, f) in listOf(-1f to .55f, 1f to .72f)) { val at = Offset(base.x + (top.x - base.x) * f + 6f, base.y + (top.y - base.y) * f); val len = lay.r * (.42f + .14f * bloom); rotate(side * (38f + 6f * sin(t + side)), at) {
        val leaf = Path().apply { moveTo(at.x, at.y); quadraticTo(at.x + side * len * .5f, at.y - len * .38f, at.x + side * len, at.y); quadraticTo(at.x + side * len * .5f, at.y + len * .32f, at.x, at.y); close() }
        drawPath(leaf, Brush.linearGradient(listOf(Color(0xFF7DCB5E), Color(0xFF2F7A3A)), at, at + Offset(side * len, 0f))); drawLine(Color(0xFF2B6630).copy(alpha = .5f), at, at + Offset(side * len * .9f, 0f), 1.5f) } }
}

/** The flower: petals that open as words are found, each with its letter, round a heart. */
private fun DrawScope.drawFlower(s: WordBloomState, lay: BloomLayout, bloom: Float, look: BloomLook, t: Float, ink: TextMeasurer) {
    val n = s.size; val pal = BloomColours[(s.level + s.grown + s.seed) % BloomColours.size]; val shake = (1f - ((t - look.shakeAt) / .45f).coerceIn(0f, 1f)).let { sin(it * 30f) * it * 10f }
    val full = glide(t - look.bloomAt, 0f, .8f) * (if (t - look.bloomAt < 6f) 1f else 1f)
    val open = (.82f + .18f * bloom) * (1f + .05f * full * sin((t - look.bloomAt) * 6f) * (1f - glide(t - look.bloomAt, .5f, 1.5f)))
    val breathe = 1f + .012f * sin(t * 1.4f)
    val shadow = Color.Black.copy(alpha = .14f)
    val cx = lay.heart.x + shake; val heart = Offset(cx, lay.heart.y)
    // Soft shadow under the whole flower.
    drawOval(shadow, Offset(cx - lay.r * .95f, lay.heart.y + lay.r * .92f), Size(lay.r * 1.9f, lay.r * .22f))
    val style = TextStyle(fontSize = (lay.r * .24f / density).sp, fontWeight = FontWeight.Black, color = Color(0xFF3B1F2E))
    for (i in 0 until n) {
        val a = lay.angle(i); val on = i in look.path; val lift = if (on) 1.08f else 1f
        val len = lay.r * .98f * open * breathe * lift; val wid = lay.r * (2.6f / n) * open
        val dir = Offset(cos(a), sin(a)); val side = Offset(-dir.y, dir.x)
        val base = heart + dir * (lay.r * .12f); val tip = base + dir * len
        val p = Path().apply { moveTo(base.x, base.y); cubicTo(base.x + side.x * wid * .9f + dir.x * len * .25f, base.y + side.y * wid * .9f + dir.y * len * .25f, tip.x + side.x * wid * .7f - dir.x * len * .12f, tip.y + side.y * wid * .7f - dir.y * len * .12f, tip.x, tip.y)
            cubicTo(tip.x - side.x * wid * .7f - dir.x * len * .12f, tip.y - side.y * wid * .7f - dir.y * len * .12f, base.x - side.x * wid * .9f + dir.x * len * .25f, base.y - side.y * wid * .9f + dir.y * len * .25f, base.x, base.y); close() }
        val light = lerp(Color(0xFFFFF6FA), pal[0], .35f + .65f * bloom); val deep = lerp(pal[0], pal[1], .2f + .8f * bloom)
        translate(3f, 5f) { drawPath(p, shadow) }
        drawPath(p, Brush.linearGradient(listOf(deep, light, Color.White.copy(alpha = .95f)), base, tip))
        if (on) drawPath(p, Color(0xFFFFE08A).copy(alpha = .45f))
        drawPath(p, (if (on) Color(0xFFFFC233) else deep.lit(-.25f)).copy(alpha = if (on) 1f else .5f), style = Stroke(if (on) 3.dp.toPx() else 1.2.dp.toPx()))
        drawLine(Color.White.copy(alpha = .35f), base + dir * len * .15f, base + dir * len * .8f, 1.6f, StrokeCap.Round)
        // The letter sits on a pale dot on the petal.
        val c = heart + dir * (lay.r * .66f * (.9f + .1f * open)); val dot = lay.r * .17f * lift
        drawCircle(Color.White.copy(alpha = if (on) .95f else .72f), dot, c); val m = ink.measure(s.ring[i].uppercase(), style); drawText(m, topLeft = c - Offset(m.size.width / 2f, m.size.height / 2f))
    }
    // The heart, with seeds in a spiral.
    val hr = lay.r * .30f * (if (n in look.path) 1.08f else 1f) * breathe
    drawCircle(Color.Black.copy(alpha = .18f), hr, heart + Offset(2f, 4f))
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFE27A), Color(0xFFF2A81E), Color(0xFFB8650E)), heart - Offset(hr * .3f, hr * .35f), hr * 1.5f), hr, heart)
    for (k in 0 until 34) { val ang = k * 2.4f; val d = hr * .86f * kotlin.math.sqrt(k / 34f); drawCircle(Color(0xFF8A4A0C).copy(alpha = .35f), hr * .045f, heart + Offset(cos(ang), sin(ang)) * d) }
    if (n in look.path) drawCircle(Color(0xFFFFF3B0), hr, heart, style = Stroke(3.dp.toPx()))
    drawCircle(Color(0xFFFFF8E0).copy(alpha = .88f), hr * .62f, heart); val m = ink.measure(s.heart.uppercase(), style.copy(fontSize = (lay.r * .27f / density).sp)); drawText(m, topLeft = heart - Offset(m.size.width / 2f, m.size.height / 2f))
    // The trail of the word being traced: a green vine from letter to letter, to the finger.
    if (look.path.isNotEmpty()) { val pts = look.path.map { lay.node(it) + Offset(shake, 0f) } + listOfNotNull(look.finger); val vine = Path(); pts.forEachIndexed { i, q -> if (i == 0) vine.moveTo(q.x, q.y) else vine.lineTo(q.x, q.y) }
        drawPath(vine, Color(0xFF2F7A3A).copy(alpha = .75f), style = Stroke(lay.r * .07f, cap = StrokeCap.Round, join = StrokeJoin.Round)); drawPath(vine, Color(0xFF9BE07A), style = Stroke(lay.r * .03f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        for (q in pts.dropLast(if (look.finger != null) 1 else 0)) drawCircle(Color(0xFF9BE07A), lay.r * .04f, q) }
    // Full bloom: sparkles round the petals.
    if (full > 0f && t - look.bloomAt < 3f) for (k in 0 until 14) { val a = k * 2 * WBPI / 14 + t; val d = lay.r * (1.05f + .2f * sin(t * 3f + k)); val q = heart + Offset(cos(a), sin(a)) * d; val al = (1f - glide(t - look.bloomAt, 2f, 3f)); drawCircle(Color(0xFFFFF3B0).copy(alpha = al), 3.dp.toPx() * (.6f + .4f * sin(t * 8f + k)), q) }
}

/** The garden bed: a plot for every garden word, with a tag; found words grow a small flower. */
private fun DrawScope.drawBed(s: WordBloomState, lay: BloomLayout, t: Float, ink: TextMeasurer, grew: Map<String, Float> = emptyMap()) {
    val top = lay.bedTop; val pad = 10.dp.toPx(); val bed = Size(size.width - pad * 2, size.height - top - pad); val o = Offset(pad, top)
    drawRoundRect(Color.Black.copy(alpha = .22f), o + Offset(0f, 5.dp.toPx()), bed, CornerRadius(18.dp.toPx()))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFB07A48), Color(0xFF7E522C)), o.y, o.y + bed.height), o, bed, CornerRadius(18.dp.toPx()))
    val inner = 7.dp.toPx(); drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF5A3A22), Color(0xFF6E4A2C)), o.y, o.y + bed.height), o + Offset(inner, inner), Size(bed.width - inner * 2, bed.height - inner * 2), CornerRadius(12.dp.toPx()))
    for (i in 0 until 40) { val x = o.x + inner + ((i * 61) % 100) / 100f * (bed.width - inner * 2); val y = o.y + inner + ((i * 37) % 100) / 100f * (bed.height - inner * 2); drawCircle(Color(0xFF3F2716).copy(alpha = .5f), 1.6f + (i % 3), Offset(x, y)) }
    val k = s.targets.size; val cols = if (k <= 4) k else if (k <= 8) (k + 1) / 2 else (k + 2) / 3; val rows = (k + cols - 1) / cols
    val cw = (bed.width - inner * 2) / cols; val rh = (bed.height - inner * 2) / rows
    for (i in 0 until k) {
        val w = s.targets[i]; val got = w in s.found; val col = i % cols; val row = i / cols; val c = Offset(o.x + inner + cw * (col + .5f), o.y + inner + rh * (row + .5f))
        val grow = if (!got) 0f else grew[w]?.let { at -> val q = ((t - at) / .7f).coerceIn(0f, 1f); q * (1f + .35f * sin(q * WBPI)) } ?: 1f
        val pal = BloomColours[(i + s.level) % BloomColours.size]
        drawOval(Color(0xFF3F2716), c + Offset(-cw * .32f, rh * .14f), Size(cw * .64f, rh * .16f))
        if (got) { val g = grow; val stemTop = c + Offset(0f, -rh * .22f * g); drawLine(Color(0xFF3E8E3A), c + Offset(0f, rh * .2f), stemTop, 3.dp.toPx(), StrokeCap.Round)
            val fr = min(cw, rh) * .15f * g; for (p in 0 until 5) { val a = p * 2 * WBPI / 5 + t * .2f; drawCircle(pal[0], fr * .62f, stemTop + Offset(cos(a), sin(a)) * fr * .7f) }; drawCircle(pal[1], fr * .45f, stemTop); drawCircle(Color(0xFFFFE27A), fr * .25f, stemTop) }
        else { val sprout = c + Offset(0f, rh * .1f); drawLine(Color(0xFF6DBF5A), sprout, sprout - Offset(0f, rh * .1f), 2.dp.toPx(), StrokeCap.Round); drawOval(Color(0xFF6DBF5A), sprout - Offset(rh * .08f, rh * .14f), Size(rh * .08f, rh * .05f)) }
        // The tag: the word when found, else one dot a letter (and the letters hints have shown).
        val text = if (got) w.uppercase() else w.indices.joinToString(" ") { j -> if (j < s.shown.getOrElse(i) { 0 }) w[j].uppercase() else "•" }
        val m = ink.measure(text, TextStyle(fontSize = (if (got) 13 else 12).sp, fontWeight = FontWeight.Black, letterSpacing = if (got) 1.sp else 0.sp, color = if (got) Color(0xFF3B2A16) else Color(0xFF7A6040)))
        val tw = max(m.size.width + 14.dp.toPx(), cw * .5f).coerceAtMost(cw - 4.dp.toPx()); val th = m.size.height + 6.dp.toPx(); val to = Offset(c.x - tw / 2, c.y + rh * .24f - th / 2)
        drawRoundRect(Color.Black.copy(alpha = .25f), to + Offset(0f, 2.dp.toPx()), Size(tw, th), CornerRadius(5.dp.toPx())); drawRoundRect(if (got) Color(0xFFF7E7C4) else Color(0xFFE8D4AE), to, Size(tw, th), CornerRadius(5.dp.toPx()))
        val sc = min(1f, (tw - 6.dp.toPx()) / m.size.width); scale(sc, Offset(c.x, to.y + th / 2)) { drawText(m, topLeft = Offset(c.x - m.size.width / 2f, to.y + 3.dp.toPx())) }
    }
}

/** The seed jar in the corner: bonus words drop seeds in it. */
private fun DrawScope.drawJar(s: WordBloomState, lay: BloomLayout, look: BloomLook, t: Float, ink: TextMeasurer) {
    val c = Offset(size.width - 34.dp.toPx(), lay.bedTop - 30.dp.toPx()); val w = 30.dp.toPx(); val h = 36.dp.toPx(); val pop = 1f + .25f * (1f - glide(t - look.seedAt, .5f, .9f)) * glide(t - look.seedAt, .4f, .5f)
    scale(pop, c) {
        drawRoundRect(Color.Black.copy(alpha = .18f), c - Offset(w / 2 - 2f, h / 2 - 4f), Size(w, h), CornerRadius(9.dp.toPx()))
        drawRoundRect(Color.White.copy(alpha = .55f), c - Offset(w / 2, h / 2), Size(w, h), CornerRadius(9.dp.toPx())); val fill = (s.seeds.coerceAtMost(20) / 20f)
        drawRoundRect(Color(0xFFB57A3A), Offset(c.x - w / 2 + 3f, c.y + h / 2 - 3f - (h - 6f) * (.15f + .85f * fill)), Size(w - 6f, (h - 6f) * (.15f + .85f * fill)), CornerRadius(6.dp.toPx()))
        drawRoundRect(Color(0xFF8A5A2B), c - Offset(w / 2 + 2f, h / 2 + 5f), Size(w + 4f, 7f), CornerRadius(3f))
        drawRoundRect(Color.White.copy(alpha = .8f), c - Offset(w / 2, h / 2), Size(w, h), CornerRadius(9.dp.toPx()), style = Stroke(2f))
        val m = ink.measure("${s.seeds}", TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Black)); drawReadable(m, c - Offset(m.size.width / 2f, m.size.height / 2f), Color.White)
    }
    // A seed on its way.
    val k = (t - look.seedAt) / .45f; if (k in 0f..1f) { val from = look.seedFrom; val q = from + (c - from) * k + Offset(0f, -60f * sin(k * WBPI)); drawOval(Color(0xFF8A5A2B), q - Offset(5f, 3.5f), Size(10f, 7f)) }
}

// ==================== HOW TO PLAY AND COVER ====================

internal val WordBloomGuide = listOf(
    GuidePage("Trace touching petals", "Each petal touches the petals beside it. The heart in the middle touches them all.", 3.2f) { t, ink ->
        val s = WordBloomState(1, 1, ring = "rdnaeg", heart = 'e', targets = listOf("red", "need", "green"), shown = listOf(0, 0, 0)); val lay = bloomLayout(size, 6); val look = BloomLook(); look.clock = t
        val order = listOf(0, 6, 1); val k = (glide(t, .4f, 2.2f) * order.size).toInt().coerceAtMost(order.size); look.path.addAll(order.take(k.coerceAtLeast(1)))
        drawGarden(t, false); drawBed(s, lay, t, ink); drawStem(lay, .2f, t); drawFlower(s, lay, .2f, look, t, ink); drawFinger(lay.node(order[(k - 1).coerceIn(0, 2)]), size.height * .14f, 1f - glide(t, 2.6f, 3.1f), true)
    },
    GuidePage("Garden words make it bloom", "Everyday words open the flower and grow in the bed below. Fill the bed to finish.", 3.0f) { t, ink ->
        val s = WordBloomState(1, 1, ring = "rdnaeg", heart = 'e', targets = listOf("red", "need", "green"), found = if (t > 1.2f) listOf("red", "need") else listOf("red"), shown = listOf(0, 0, 0)); val lay = bloomLayout(size, 6); val look = BloomLook(); look.clock = t
        drawGarden(t, false); drawBed(s, lay, t, ink); val b = if (t > 1.2f) .66f else .33f; drawStem(lay, b, t); drawFlower(s, lay, b, look, t, ink)
    },
    GuidePage("Bonus words fill the jar", "Other real words are bonus words: each drops a seed in the jar. Stuck? Hint shows a letter, Turn spins the flower.", 3.0f) { t, ink ->
        val s = WordBloomState(1, 1, ring = "rdnaeg", heart = 'e', targets = listOf("red", "need", "green"), found = listOf("red"), bonus = listOf("dene"), seeds = 3, shown = listOf(0, 1, 0)); val lay = bloomLayout(size, 6); val look = BloomLook(); look.clock = t; look.seedAt = 1f; look.seedFrom = lay.heart
        drawGarden(t, true); drawBed(s, lay, t, ink); drawStem(lay, .33f, t); drawFlower(s, lay, .33f, look, t, ink); drawJar(s, lay, look, t, ink)
    }
)

internal fun DrawScope.drawWordBloomCover(ink: TextMeasurer) {
    val h = min(size.width, size.height); val c = center
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFD7F0FA), Color(0xFF7CC46A)), c - Offset(0f, h * .2f), h * .7f), h * .48f, c)
    val n = 6; val r = h * .30f
    for (i in 0 until n) { val a = -WBPI / 2 + i * 2 * WBPI / n; val d = Offset(cos(a), sin(a)); val tip = c + d * r * 1.05f; val s = Offset(-d.y, d.x) * r * .38f
        val p = Path().apply { moveTo(c.x, c.y); quadraticTo(c.x + d.x * r * .5f + s.x, c.y + d.y * r * .5f + s.y, tip.x, tip.y); quadraticTo(c.x + d.x * r * .5f - s.x, c.y + d.y * r * .5f - s.y, c.x, c.y); close() }
        drawPath(p, Brush.linearGradient(listOf(Color(0xFFF0507E), Color(0xFFFFD0DC)), c, tip)); val m = ink.measure("BLOOMS"[i].toString(), TextStyle(fontSize = (h * .07f / density).sp, fontWeight = FontWeight.Black, color = Color(0xFF3B1F2E))); val q = c + d * r * .62f; drawCircle(Color.White.copy(alpha = .8f), h * .05f, q); drawText(m, topLeft = q - Offset(m.size.width / 2f, m.size.height / 2f)) }
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFE27A), Color(0xFFE09A1A)), c - Offset(h * .03f, h * .03f), h * .14f), h * .1f, c)
}
