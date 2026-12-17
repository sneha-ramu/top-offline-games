package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Restaurant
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
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.CountFeed
import com.topgames.core.games.CountFeedState
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// Count & Feed, ages 2 to 8: a hungry friend sits at the picnic table and asks for some treats, shown as dots and a big
// number. Drag treats from the basket into the bowl (or tap the basket); each one is counted with a rising note and a
// big number. When the bowl holds just enough, the friend eats it all up. Later friends ask for little sums.

// ==================== LAYOUT ====================

private class CfLay(val size: Size, val wide: Boolean) {
    val w = size.width; val h = size.height
    /** The back edge of the table top and its front edge. */
    val tableBack = if (wide) h * .57f else h * .47f
    val tableFront = if (wide) h * .72f else h * .585f
    val tableFoot = if (wide) h * .80f else h * .64f
    /** The friend stands behind the table: [animal] is its middle and [animalSize] its height. */
    val animalSize = if (wide) h * .46f else min(w * .5f, h * .31f)
    val animal = if (wide) Offset(w * .22f, tableBack - animalSize * .44f) else Offset(w * .70f, tableBack - animalSize * .44f)
    val mouth get() = animal + Offset(0f, animalSize * .02f)
    /** The bowl on the table. */
    val bowlR = if (wide) h * .165f else min(w * .26f, h * .125f)
    val bowl = if (wide) Offset(w * .53f, h * .655f) else Offset(w * .5f, h * .545f)
    /** The bubble with the dots and the number. */
    val bubble = if (wide) Rect(w * .37f, h * .05f, w * .70f, h * .40f) else Rect(w * .035f, h * .035f, w * .53f, h * .30f)
    /** The basket of treats. */
    val basket = if (wide) Rect(w * .74f, h * .50f, w * .97f, h * .90f) else Rect(w * .17f, h * .73f, w * .83f, h * .95f)
    val treatR = bowlR * .23f
    /** Where treat [i] lies in the heap in the bowl: rows of six, five, four, three and two. */
    fun slot(i: Int): Offset {
        var row = 0; var left = i; var n = 6
        while (left >= n && n > 1) { left -= n; row++; n-- }
        val x = (left - (n - 1) / 2f) * .31f + (if (row % 2 == 1) .02f else -.02f); val y = -.06f - row * .25f
        return bowl + Offset(x * bowlR, y * bowlR)
    }
    fun inBowl(p: Offset) = hypot((p.x - bowl.x) / (bowlR * 1.55f), (p.y - (bowl.y - bowlR * .35f)) / (bowlR * 1.35f)) < 1f
    fun inBasket(p: Offset) = p.x in (basket.left - bowlR * .2f)..(basket.right + bowlR * .2f) && p.y in (basket.top - bowlR * .35f)..(basket.bottom + bowlR * .1f)
    fun inAnimal(p: Offset) = hypot(p.x - animal.x, p.y - animal.y) < animalSize * .42f
    val basketTop get() = Offset(basket.center.x, basket.top + basket.height * .3f)
}

/** A treat on its way: from where it was let go (or the basket) into its place in the bowl. */
private class CfArrive(val from: Offset, val born: Float, val slot: Int)
/** A treat on its way back to the basket. */
private class CfBack(val from: Offset, val born: Float, val kind: Int)

/** Everything that moves but is not the game itself. */
private class CfView {
    var t by mutableFloatStateOf(0f)
    val arrive = ArrayList<CfArrive>()
    val back = ArrayList<CfBack>()
    /** The finger's treat, if one is held. */
    var held by mutableStateOf<Offset?>(null)
    var heldKind = 0
    var happyAt = -9f; var popAt = -9f; var tapAt = -9f; var basketAt = -9f
    /** The friend eating: the full bowl as it was, and when the eating began. */
    var meal by mutableStateOf<CountFeedState?>(null); var mealAt = -9f
    var enterAt = -9f
    val crumbs = ArrayList<Triple<Offset, Float, Int>>()
}

private const val CfFly = .34f
private fun cfMealLength(need: Int) = .45f + cfGap(need) * (need - 1) + .38f + 1.15f + .55f
private fun cfGap(need: Int) = min(.2f, 1.5f / need)

@Composable
internal fun CountFeedGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { CountFeedBoard(game, state, store, endless) }
}

@Composable
private fun CountFeedBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<CountFeedState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level && !CountFeed.won(it)) }
    var now by remember(session) { mutableStateOf(saved ?: CountFeed.new(level, endless, Random.nextInt(1, 1_000_000))) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    val sprites = remember(session) { MatchSprites() }; val view = remember(session) { CfView() }; val ink = rememberTextMeasurer()
    val rng = remember(session) { Random(calmNanos().toInt()) }
    var hint by remember(session) { mutableStateOf<String?>(null) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var grown by remember(session) { mutableStateOf(false) }; var lay by remember { mutableStateOf<CfLay?>(null) }
    var hintOn by remember(session) { mutableStateOf(false) }
    fun shout(s: String) { scope.launch { cheer = s; totFrameDelay(1300); if (cheer == s) cheer = null } }

    LaunchedEffect(session) {
        view.enterAt = 0f; store.playClip("tot_boing.wav", 2, .45f)
        var last = 0L
        while (true) withFrameNanos { n -> val dt = if (last == 0L) 0f else ((n - last) / 1e9f).coerceAtMost(.05f); last = n; view.t += dt
            view.crumbs.removeAll { view.t - it.second > .8f }
            view.back.removeAll { view.t - it.born > .45f }
        }
    }

    /** A treat lands in the bowl: it is counted with a note and a big number. The last one starts the meal. */
    fun landed(count: Int, full: CountFeedState?) {
        val l = lay ?: return
        val notes = listOf(60, 62, 64, 65, 67, 69, 71, 72, 74, 76)
        store.playClip("pizza_plop_${1 + rng.nextInt(3)}.wav", rng.nextInt(-1, 2), .5f)
        store.playClip("tot_key_${notes[(count - 1) % 10]}.wav", if (count > 10) 5 else 0, .6f)
        sparks.say("$count", l.slot(count - 1) - Offset(0f, l.bowlR * .55f), TotRainbow[(count - 1) % TotRainbow.size], big = true)
        sparks.burst(l.slot(count - 1), Color(0xFFFFF4C8), l.treatR * 1.6f, 5, .5f)
        view.happyAt = view.t; view.popAt = view.t; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (full != null) {
            view.meal = full; view.mealAt = view.t; hint = null; hintOn = false
            store.playClip("tot_yay.wav", 0, .5f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            val n = full.need; val gap = cfGap(n)
            scope.launch {
                totFrameDelay(450)
                for (k in 0 until n) { totFrameDelay((gap * 1000).toLong()); if (k % 2 == 0 || n < 8) store.playClip(if (k % 3 == 2) "pet_munch.wav" else "pizza_munch_${1 + k % 2}.wav", rng.nextInt(-1, 2), .45f) }
                totFrameDelay(380); store.playClip(totAnimalVoice(full.animal), 0, .7f); sparks.totConfetti(l.animal - Offset(0f, l.animalSize * .2f), l.animalSize * .14f, 3)
                shout(listOf("Yum!", "Thank you!", "So full!", "Yummy!")[rng.nextInt(4)])
                totFrameDelay(1150)
                if (CountFeed.won(now)) { finished = true; store.playClip("tot_tada.wav", 0, .7f); totFrameDelay(500); store.recordVaultWin(game, 30 * now.toFeed, "All fed!", CountFeed.stars(now)) }
                else { store.playClip("tot_boing.wav", rng.nextInt(0, 3), .45f); if (endless) store.updateVaultBestScore(game, now.done) }
                totFrameDelay(550); view.meal = null; view.enterAt = view.t
            }
        }
    }

    /** One more treat goes in: the state changes now, the treat flies there, then it is counted. */
    fun give(from: Offset) {
        val s = now; if (CountFeed.full(s) || view.meal != null || finished) return
        val s2 = CountFeed.add(s); val count = s2.inBowl
        val full = if (CountFeed.full(s2)) s2 else null
        now = if (full != null) CountFeed.next(s2, Random.nextInt(1, 1_000_000)) else s2
        if (full != null) { view.mealAt = 9999f; view.meal = full }
        view.arrive += CfArrive(from, view.t, count - 1)
        scope.launch { totFrameDelay((CfFly * 1000).toLong()); view.arrive.removeAll { it.slot == count - 1 }; landed(count, full) }
    }

    LaunchedEffect(hint) { if (hint != null) { totFrameDelay(9000); hint = null; hintOn = false } }
    GameTable(
        ratio = { wide -> if (wide) 1.62f else .78f },
        top = { m, _ ->
            val s = view.meal ?: now
            if (endless) GoalCard(m, "Endless  ·  Friend ${s.done + 1}", CountFeed.line(s), CountFeed.progress(s), "${s.done}", "fed")
            else GoalCard(m, "Level $level  ·  Friend ${(s.fed + 1).coerceAtMost(s.toFeed)} of ${s.toFeed}", CountFeed.line(s), CountFeed.progress(s), "${s.need}", if (s.need == 1) "treat" else "treats")
        },
        tools = { m, wide ->
            ToolGrid(m, wide,
                { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", ready = view.meal == null && !finished) { store.playTap(); hint = CountFeed.hint(now); hintOn = true; if (!endless) now = now.copy(hints = now.hints + 1) } },
                { TotLockTile(it) { grown = true } })
        }
    ) { wide ->
        Box(Modifier.fillMaxSize().calmBoard(28.dp)) {
            val dark = Look.dark
            Canvas(Modifier.fillMaxSize()) { val img = sprites.get("cfscene$dark$wide", size.width.toInt(), size.height.toInt()) { drawCfScene(CfLay(size, wide), dark) }; putSprite(img, center, size.width, size.height) }
            Canvas(
                Modifier.fillMaxSize().semantics { val sh = view.meal ?: now; contentDescription = "A picnic table. A hungry ${TotAnimalNames[sh.animal]} wants ${sh.need} ${CountFeed.TreatPlural[sh.treat]}. ${sh.inBowl} are in the bowl. Drag treats from the basket into the bowl, or tap the basket." }
                    .pointerInput(session, wide) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); val l = lay ?: return@awaitEachGesture; val p0 = down.position
                            if (finished) return@awaitEachGesture
                            var moved = 0f; var from = -1 // 0 basket, 1 bowl
                            if (view.meal == null && l.inBasket(p0)) { from = 0; view.held = p0; view.heldKind = now.treat; view.basketAt = view.t; store.playClip("tot_pick.wav", rng.nextInt(-1, 2), .55f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                            else if (view.meal == null && now.inBowl > now.first && view.arrive.isEmpty() && hypot(p0.x - l.slot(now.inBowl - 1).x, p0.y - l.slot(now.inBowl - 1).y) < l.treatR * 2.2f) {
                                from = 1; view.held = p0; view.heldKind = now.treat; now = CountFeed.take(now); store.playClip("tot_pick.wav", 2, .5f)
                            }
                            down.consume()
                            while (true) {
                                val e = awaitPointerEvent(); val ch = e.changes.firstOrNull { it.id == down.id } ?: break
                                if (!ch.pressed) break
                                moved += ch.positionChange().getDistance()
                                if (view.held != null) { view.held = ch.position; ch.consume() }
                            }
                            val at = view.held
                            if (at != null) {
                                view.held = null
                                if (from == 0 && moved < 18f) give(l.basketTop)                         // a tap on the basket sends one over
                                else if (l.inBowl(at)) give(at)
                                else { view.back += CfBack(at, view.t, view.heldKind); store.playClip("tot_pat.wav", 0, .45f) }
                            } else if (moved < 24f && l.inAnimal(p0)) { view.tapAt = view.t; store.playClip(totAnimalVoice((view.meal ?: now).animal), rng.nextInt(-1, 2), .55f); sparks.burst(l.animal - Offset(0f, l.animalSize * .3f), Color(0xFFFF7A9A), l.treatR * 1.5f, 4, .5f) }
                        }
                    }
            ) {
                val l = CfLay(size, wide).also { if (lay?.size != it.size || lay?.wide != it.wide) lay = it }; val shown = view.meal ?: now
                drawCfLive(l, view.t, dark)
                drawCfAnimal(l, shown, view, sprites)
                drawCfTable(l, dark)
                drawCfBowlBack(l)
                drawCfHeap(l, shown, view)
                drawCfBowlFront(l)
                drawCfBasket(l, shown.treat, view.t, view.basketAt)
                drawCfBubble(l, shown, view, ink, hintOn)
                for (b in view.back) { val k = soft((view.t - b.born) / .42f); val to = l.basketTop; val p = b.from + (to - b.from) * k - Offset(0f, sin(k * PI.toFloat()) * l.bowlR * .5f); drawCfTreat(b.kind, p, l.treatR * (1.25f - .25f * k)) }
                view.held?.let { f -> val p = f - Offset(0f, l.treatR * 1.6f); drawToyShadow(f + Offset(0f, l.treatR * .6f), l.treatR * 2.2f, l.treatR * .7f, .25f)
                    val wob = 1.1f + .05f * sin(view.t * 12f); scale(wob, wob, p) { drawCfTreat(view.heldKind, p, l.treatR * 1.25f, sin(view.t * 5f) * 10f) } }
                if (hintOn && view.meal == null && view.held == null) { val k = (view.t % 2.2f) / 2.2f; val e = calmEase(k, .12f, .7f); val a = l.basketTop; val b = l.slot(now.inBowl.coerceAtMost(19))
                    val p = a + (b - a) * e - Offset(0f, sin(e * PI.toFloat()) * l.bowlR * .6f); if (e > 0f && e < 1f) drawCfTreat(now.treat, p - Offset(0f, l.treatR * 1.4f), l.treatR * 1.15f, 0f)
                    drawFinger(p + Offset(l.treatR * .3f, l.treatR * .2f), l.bowlR * .6f, 1f - calmEase(k, .85f, 1f), e > 0f && e < 1f) }
            }
            SparkLayer(sparks, Modifier.fillMaxSize())
            Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
            Calm3Banner(session, if (endless) "Endless  ·  Feed every friend" else "Level $level  ·  Feed ${now.toFeed} hungry friends", "Count the treats into the bowl", Icons.Rounded.Restaurant, below = true)
            CalmHintCard(hint, true) { hint = null; hintOn = false }
        }
    }
    TotGrownUps(grown, store, game, endless, state.dailyModeActive, now.pace, onPace = { p -> now = CountFeed.new(1, true, Random.nextInt(1, 1_000_000), p, now.done); grown = false; hint = null; view.meal = null; view.enterAt = view.t }, onClose = { grown = false })
}

// ==================== THE PICNIC ====================

/** The garden behind the table, drawn once: sky, hills, a hedge with flowers, a fence, grass, the table and a blanket. */
private fun DrawScope.drawCfScene(l: CfLay, dark: Boolean) {
    val w = l.w; val h = l.h; val m = min(w, h); val horizon = l.tableBack - l.animalSize * .55f
    // Sky with a soft sun (or moon) glow from the upper left.
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF1C1640), Color(0xFF3B2E6A), Color(0xFF5A4A86)) else listOf(Color(0xFF7FCBF5), Color(0xFFBDE6FA), Color(0xFFEAF8FF)), 0f, horizon + m * .1f), Offset.Zero, Size(w, horizon + m * .1f))
    val orb = Offset(w * .13f, h * .07f)
    drawCircle(SafeBrush.radialGradient(listOf((if (dark) Color(0xFFFFF2C0) else Color(0xFFFFF6C8)).copy(alpha = .55f), Color.Transparent), orb, m * .45f), m * .45f, orb)
    if (dark) { for (k in 0 until 26) drawCircle(Color.White.copy(alpha = .35f + .45f * scatter(k, 3)), m * (.002f + .003f * scatter(k, 5)), Offset(w * scatter(k, 7), horizon * .85f * scatter(k, 9)))
        drawCircle(Color(0xFFFFF4D0), m * .045f, orb); drawCircle(Color(0xFF3B2E6A), m * .038f, orb + Offset(m * .02f, -m * .012f)) }
    else drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFF7D0), Color(0xFFFFD25A)), orb, m * .05f), m * .05f, orb)
    // Far hills, then near hills, each with a light top edge.
    fun hill(y0: Float, amp: Float, ph: Float, top: Color, foot: Color) {
        val p = Path().apply { moveTo(0f, h); lineTo(0f, y0); var x = 0f; while (x <= w + 8f) { lineTo(x, y0 - amp * (.5f + .5f * sin(x / w * 5.2f + ph)) - amp * .3f * sin(x / w * 11f + ph * 2f)); x += w / 48f }; lineTo(w, h); close() }
        drawPath(p, Brush.verticalGradient(listOf(top, foot), y0 - amp, y0 + m * .2f))
    }
    hill(horizon - m * .02f, m * .06f, 1.3f, if (dark) Color(0xFF3E5A7A) else Color(0xFFA8DCA0), if (dark) Color(0xFF2E4660) else Color(0xFF86C47E))
    // Round trees on the far hill.
    for (k in 0 until 5) { val x = w * (.08f + .21f * k + .05f * scatter(k, 4)); val y = horizon - m * (.02f + .03f * scatter(k, 6)); val r = m * (.035f + .02f * scatter(k, 8))
        drawRect(if (dark) Color(0xFF3A2E40) else Color(0xFF8A5A3A), Offset(x - r * .12f, y - r * .2f), Size(r * .24f, r * .8f))
        drawCircle(SafeBrush.radialGradient(listOf(if (dark) Color(0xFF4A7A6A) else Color(0xFF8ED47A), if (dark) Color(0xFF2A5048) else Color(0xFF4FA04A)), Offset(x - r * .3f, y - r * .9f), r * 1.4f), r, Offset(x, y - r * .6f)) }
    hill(horizon + m * .05f, m * .045f, 4.1f, if (dark) Color(0xFF35614E) else Color(0xFF8FD47E), if (dark) Color(0xFF24463A) else Color(0xFF6CB85E))
    // The hedge with little flowers, and a white fence in front of it.
    val hedgeY = horizon + m * .09f
    for (k in 0..((w / (m * .07f)).toInt() + 1)) { val x = k * m * .07f; val r = m * (.05f + .012f * scatter(k, 2))
        drawCircle(if (dark) Color(0xFF285A44) else Color(0xFF4CA24E), r, Offset(x, hedgeY - r * .2f)) }
    for (k in 0..((w / (m * .07f)).toInt() + 1)) { val x = k * m * .07f + m * .03f; drawCircle((if (dark) Color(0xFF3A7A5A) else Color(0xFF6CC062)).copy(alpha = .8f), m * .022f, Offset(x, hedgeY - m * .045f)) }
    for (k in 0 until 18) { val x = w * scatter(k, 11); val y = hedgeY - m * (.01f + .04f * scatter(k, 12)); val c = listOf(Color(0xFFFF8FB0), Color(0xFFFFF0A0), Color.White, Color(0xFFFFB86A))[k % 4]
        for (pp in 0 until 5) { val a = pp * 1.2566f; drawCircle(c.copy(alpha = if (dark) .55f else 1f), m * .007f, Offset(x + cos(a) * m * .008f, y + sin(a) * m * .008f)) }
        drawCircle(Color(0xFFFFC93C).copy(alpha = if (dark) .5f else 1f), m * .005f, Offset(x, y)) }
    val fenceTop = hedgeY + m * .01f; val fenceBot = l.tableBack + m * .02f
    val pale = if (dark) Color(0xFFB8AED0) else Color(0xFFFFFBF2)
    drawRect(pale.copy(alpha = .9f), Offset(0f, fenceTop + (fenceBot - fenceTop) * .3f), Size(w, m * .018f))
    drawRect(pale.copy(alpha = .9f), Offset(0f, fenceTop + (fenceBot - fenceTop) * .68f), Size(w, m * .018f))
    var fx = m * .02f
    while (fx < w) { val pw = m * .038f; val post = Path().apply { moveTo(fx, fenceBot); lineTo(fx, fenceTop + pw * .5f); lineTo(fx + pw / 2, fenceTop); lineTo(fx + pw, fenceTop + pw * .5f); lineTo(fx + pw, fenceBot); close() }
        drawPath(post, Brush.horizontalGradient(listOf(pale, lerp(pale, Color(0xFF9A8AA8), .25f)), fx, fx + pw)); drawPath(post, Color(0xFF8A7A90).copy(alpha = .35f), style = Stroke(m * .003f)); fx += m * .075f }
    // Grass from the fence down, with soft stripes and tufts.
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF2E5A44), Color(0xFF1E3E30)) else listOf(Color(0xFF8AD06E), Color(0xFF5FAE4E)), l.tableBack, h), Offset(0f, l.tableBack - m * .01f), Size(w, h - l.tableBack + m * .01f))
    for (k in 0 until 60) { val x = w * scatter(k, 21); val y = l.tableFoot + (h - l.tableFoot) * scatter(k, 22); val g = m * (.012f + .01f * scatter(k, 23))
        for (b in -1..1) drawLine((if (dark) Color(0xFF4A8A62) else Color(0xFF3F8F3A)).copy(alpha = .5f), Offset(x + b * g * .3f, y), Offset(x + b * g * .8f, y - g * 1.4f), m * .003f, StrokeCap.Round) }
    // A checked blanket under the basket.
    val bl = l.basket; val blanket = Path().apply { moveTo(bl.left - bl.width * .12f, bl.top + bl.height * .45f); lineTo(bl.right + bl.width * .12f, bl.top + bl.height * .45f); lineTo(bl.right + bl.width * .2f, bl.bottom + bl.height * .08f); lineTo(bl.left - bl.width * .2f, bl.bottom + bl.height * .08f); close() }
    drawPath(blanket, if (dark) Color(0xFFB0506A) else Color(0xFFFF7A86))
    clipPath(blanket) { val sq = bl.width * .09f; var y = bl.top + bl.height * .45f; var row = 0
        while (y < bl.bottom + bl.height * .1f) { var x = bl.left - bl.width * .25f + (row % 2) * sq; while (x < bl.right + bl.width * .25f) { drawRect(Color.White.copy(alpha = if (dark) .25f else .55f), Offset(x, y), Size(sq, sq * .6f)); x += sq * 2 }; y += sq * .6f; row++ } }
    // The table: a plank top seen from the front, its front board, and a shadow on the grass.
    drawRect(Color.Black.copy(alpha = .16f), Offset(w * .03f, l.tableFoot), Size(w * .94f, m * .025f))
    val top = Path().apply { moveTo(w * .07f, l.tableBack); lineTo(w * .93f, l.tableBack); lineTo(w * .985f, l.tableFront); lineTo(w * .015f, l.tableFront); close() }
    val wood = if (dark) Color(0xFF8A5E52) else Color(0xFFE0A468); val woodDeep = if (dark) Color(0xFF5E3E3A) else Color(0xFFB8783E)
    drawPath(top, Brush.verticalGradient(listOf(lerp(wood, Color.White, .12f), wood), l.tableBack, l.tableFront))
    clipPath(top) { for (k in 1 until 4) { val y = l.tableBack + (l.tableFront - l.tableBack) * k / 4f; drawLine(woodDeep.copy(alpha = .45f), Offset(0f, y), Offset(w, y), m * .004f) }
        for (k in 0 until 24) { val y = l.tableBack + (l.tableFront - l.tableBack) * scatter(k, 31); val x = w * scatter(k, 32); drawLine(woodDeep.copy(alpha = .22f), Offset(x, y), Offset(x + w * .12f, y + m * .003f), m * .003f, StrokeCap.Round) }
        // The friend's shadow falls on the table.
        drawOval(Color.Black.copy(alpha = .16f), Offset(l.animal.x - l.animalSize * .32f, l.tableBack - m * .008f), Size(l.animalSize * .64f, (l.tableFront - l.tableBack) * .45f)) }
    drawRect(Brush.verticalGradient(listOf(woodDeep, lerp(woodDeep, Color.Black, .2f)), l.tableFront, l.tableFoot), Offset(w * .015f, l.tableFront), Size(w * .97f, l.tableFoot - l.tableFront))
    drawRect(Color.White.copy(alpha = if (dark) .12f else .35f), Offset(w * .015f, l.tableFront), Size(w * .97f, m * .006f))
    for (k in 0 until 3) { val x = w * (.2f + .3f * k); drawCircle(lerp(woodDeep, Color.Black, .35f), m * .007f, Offset(x, (l.tableFront + l.tableFoot) / 2)) }
    // A soft vignette keeps the eye in the middle.
    drawRect(SafeBrush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = if (dark) .3f else .12f)), Offset(w / 2, h * .5f), maxOf(w, h) * .75f), Offset.Zero, size)
}

/** What moves in the garden: two clouds drifting by day, fireflies at night, and a butterfly. */
private fun DrawScope.drawCfLive(l: CfLay, t: Float, dark: Boolean) {
    val m = min(l.w, l.h); val top = l.tableBack - l.animalSize * .6f
    if (!dark) for (k in 0 until 2) { val x = ((t * (.012f + k * .006f) + k * .55f) % 1.3f - .15f) * l.w; drawPuffCloud(Offset(x, top * (.25f + .3f * k)), m * (.05f + .015f * k), Color.White.copy(alpha = .9f)) }
    else for (k in 0 until 9) { val x = l.w * scatter(k, 41) + sin(t * .6f + k) * m * .03f; val y = l.tableBack * (.35f + .5f * scatter(k, 42)) + cos(t * .5f + k * 2f) * m * .02f; val a = .5f + .5f * sin(t * 2f + k * 1.7f)
        drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFF4A0).copy(alpha = .6f * a), Color.Transparent), Offset(x, y), m * .02f), m * .02f, Offset(x, y)); drawCircle(Color(0xFFFFFAD0).copy(alpha = a), m * .004f, Offset(x, y)) }
    // A butterfly wanders over the hedge.
    val bx = l.w * (.5f + .4f * sin(t * .23f)); val by = top + m * .05f + sin(t * .9f) * m * .03f; val flap = .25f + .75f * abs(sin(t * 9f))
    val col = if (dark) Color(0xFFB8A8FF) else Color(0xFFFF8FC0)
    for (side in listOf(-1f, 1f)) { val ww = m * .016f * flap
        drawOval(col, Offset(if (side < 0) bx - ww else bx, by - m * .014f), Size(ww, m * .016f))
        drawOval(lerp(col, Color.White, .35f), Offset(if (side < 0) bx - ww * .8f else bx, by + m * .001f), Size(ww * .8f, m * .011f)) }
    drawLine(Color(0xFF3A2440), Offset(bx, by - m * .01f), Offset(bx, by + m * .012f), m * .003f, StrokeCap.Round)
}

private fun DrawScope.drawCfTable(l: CfLay, dark: Boolean) {
    // The table top is in the scene; here only the front lip, drawn over the friend's feet.
    val m = min(l.w, l.h); val wood = if (dark) Color(0xFF8A5E52) else Color(0xFFE0A468)
    val lip = Path().apply { moveTo(l.w * .07f, l.tableBack); lineTo(l.w * .93f, l.tableBack); lineTo(l.w * .935f, l.tableBack + m * .03f); lineTo(l.w * .065f, l.tableBack + m * .03f); close() }
    drawPath(lip, Brush.verticalGradient(listOf(lerp(wood, Color.White, .15f), wood), l.tableBack, l.tableBack + m * .03f))
    drawLine(Color.White.copy(alpha = if (dark) .15f else .4f), Offset(l.w * .07f, l.tableBack + m * .002f), Offset(l.w * .93f, l.tableBack + m * .002f), m * .004f)
}

/** The friend behind the table: breathing, blinking, hopping in and out, chewing while it eats. */
private fun DrawScope.drawCfAnimal(l: CfLay, s: CountFeedState, v: CfView, sprites: MatchSprites) {
    val t = v.t; var c = l.animal; var pose = if (((t + s.animal * .7f) % 3.9f) < .14f) 2 else 0; var squash = 1f + sin(t * 2.2f) * .018f
    val meal = v.meal
    val eat = if (meal != null && v.mealAt < 9000f) t - v.mealAt else -1f
    if (eat >= 0f) {
        val n = meal!!.need; val chewEnd = .45f + cfGap(n) * (n - 1) + .38f
        when {
            eat < .45f -> { pose = 1; squash = 1f + .05f * sin(eat * 20f) }
            eat < chewEnd -> { pose = if (((eat * 7f).toInt()) % 2 == 0) 1 else 0; squash = 1f - .06f * abs(sin(eat * 22f)) }
            eat < chewEnd + 1.15f -> { pose = 1; c += Offset(0f, -abs(sin((eat - chewEnd) * 6f)) * l.animalSize * .06f) }
            else -> { val k = soft((eat - chewEnd - 1.15f) / .55f); c += Offset(-k * (l.animal.x + l.animalSize), -abs(sin(k * 9f)) * l.animalSize * .05f); pose = 1 }
        }
    } else {
        val e = t - v.enterAt
        if (e in 0f..1f) { val k = soft(e / .7f); c += Offset((1f - k) * (l.w - l.animal.x + l.animalSize * .6f), -abs(sin(k * 9f)) * (1f - k) * l.animalSize * .08f) }
        val hap = t - v.happyAt; if (hap in 0f..0.45f) { pose = 1; c += Offset(0f, -sin(hap / .45f * PI.toFloat()) * l.animalSize * .05f) }
        val tap = t - v.tapAt; if (tap in 0f..0.6f) { pose = 1; squash = 1f - .08f * sin(tap / .6f * PI.toFloat() * 3f) * (1f - tap / .6f) }
    }
    putTotAnimal(sprites, s.animal, c, l.animalSize, pose, squash = squash)
}

private fun DrawScope.drawCfBowlBack(l: CfLay) {
    val c = l.bowl; val r = l.bowlR
    drawToyShadow(c + Offset(r * .06f, r * .5f), r * 2.3f, r * .5f, .3f)
    val body = Path().apply { moveTo(c.x - r, c.y - r * .1f); cubicTo(c.x - r * .98f, c.y + r * .55f, c.x - r * .5f, c.y + r * .62f, c.x, c.y + r * .62f); cubicTo(c.x + r * .5f, c.y + r * .62f, c.x + r * .98f, c.y + r * .55f, c.x + r, c.y - r * .1f); close() }
    drawPath(body, Brush.horizontalGradient(listOf(Color(0xFF5AA8E8), Color(0xFF8FD0FF), Color(0xFF3F86CC)), c.x - r, c.x + r))
    // A band of white dots round the bowl.
    clipPath(body) { for (k in 0 until 9) drawCircle(Color.White.copy(alpha = .85f), r * .055f, Offset(c.x - r * .8f + k * r * .2f, c.y + r * .22f + abs(k - 4) * r * .012f)) }
    drawOval(Color(0xFFDDF0FF), Offset(c.x - r, c.y - r * .38f), Size(r * 2f, r * .56f))
    drawOval(Brush.verticalGradient(listOf(Color(0xFFB4A2D4), Color(0xFFE9E1F7)), c.y - r * .32f, c.y + r * .1f), Offset(c.x - r * .9f, c.y - r * .32f), Size(r * 1.8f, r * .44f))
}

private fun DrawScope.drawCfBowlFront(l: CfLay) {
    val c = l.bowl; val r = l.bowlR
    drawArc(Color(0xFFEAF6FF), 0f, 180f, false, Offset(c.x - r * .95f, c.y - r * .35f), Size(r * 1.9f, r * .5f), style = Stroke(r * .1f, cap = StrokeCap.Round))
    drawArc(Color.White.copy(alpha = .8f), 150f, 25f, false, Offset(c.x - r * .95f, c.y - r * .35f), Size(r * 1.9f, r * .5f), style = Stroke(r * .05f, cap = StrokeCap.Round))
    drawOval(Color.White.copy(alpha = .35f), Offset(c.x - r * .8f, c.y + r * .05f), Size(r * .3f, r * .16f))
}

/** The treats in the bowl. Ones flying in are drawn on their way; while the friend eats they fly to its mouth one by one. */
private fun DrawScope.drawCfHeap(l: CfLay, s: CountFeedState, v: CfView) {
    val t = v.t; val r = l.treatR; val flying = v.arrive.map { it.slot }.toSet()
    val eat = if (v.meal != null && v.mealAt < 9000f) t - v.mealAt else -1f
    val gap = cfGap(s.need)
    for (i in 0 until s.inBowl) {
        if (i in flying) continue
        val p = l.slot(i); val turn = (scatter(i, 51) - .5f) * 50f
        if (eat >= 0f) {
            // The top of the heap goes first.
            val order = s.inBowl - 1 - i; val k = ((eat - .45f - order * gap) / .38f)
            if (k >= 1f) continue
            if (k > 0f) { val e = soft(k); val q = p + (l.mouth - p) * e - Offset(0f, sin(e * PI.toFloat()) * l.bowlR * .7f); drawCfTreat(s.treat, q, r * (1f - .75f * e), turn + 200f * e); continue }
        }
        // The ones there from the start of a sum glow softly, so the two parts of the sum can be told apart.
        if (i < s.first) drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFB98BFF).copy(alpha = .55f), Color.Transparent), p, r * 1.5f), r * 1.5f, p)
        drawCfTreat(s.treat, p, r, turn)
    }
    for (a in v.arrive) { val k = ((t - a.born) / CfFly).coerceIn(0f, 1f); val e = soft(k); val to = l.slot(a.slot); val p = a.from + (to - a.from) * e - Offset(0f, sin(e * PI.toFloat()) * l.bowlR * .55f)
        val sq = if (k > .85f) 1f + .25f * sin((k - .85f) / .15f * PI.toFloat()) else 1f
        scale(sq, 2f - sq, p) { drawCfTreat(s.treat, p, r * (1.2f - .2f * e), (scatter(a.slot, 51) - .5f) * 50f * e) } }
}

/** The wicker basket, always full: the treats peep over its rim. */
private fun DrawScope.drawCfBasket(l: CfLay, kind: Int, t: Float, pickAt: Float) {
    val b = l.basket; val c = b.center; val rw = b.width / 2f; val m = min(l.w, l.h)
    val wob = (t - pickAt).let { if (it in 0f..0.4f) sin(it / .4f * PI.toFloat() * 2f) * (1f - it / .4f) * 3f else 0f }
    rotate(wob, Offset(c.x, b.bottom)) {
        drawToyShadow(Offset(c.x, b.bottom), b.width * 1.05f, b.height * .2f, .3f)
        val rimY = b.top + b.height * .42f; val rimH = b.height * .22f
        // The handle behind.
        drawArc(Color(0xFF9A6A38), 180f, 180f, false, Offset(c.x - rw * .62f, b.top - b.height * .05f), Size(rw * 1.24f, (rimY - b.top) * 2f + b.height * .1f), style = Stroke(b.height * .07f, cap = StrokeCap.Round))
        drawArc(Color(0xFFD9A868), 190f, 160f, false, Offset(c.x - rw * .62f, b.top - b.height * .05f), Size(rw * 1.24f, (rimY - b.top) * 2f + b.height * .1f), style = Stroke(b.height * .025f, cap = StrokeCap.Round))
        drawOval(Color(0xFF6A4220), Offset(c.x - rw * .92f, rimY - rimH / 2), Size(rw * 1.84f, rimH))
        // A heap of treats.
        val tr = min(l.treatR * 1.15f, b.height * .2f)
        val spots = listOf(-.55f to .0f, -.2f to -.05f, .18f to -.02f, .55f to .02f, -.38f to -.42f, .0f to -.48f, .38f to -.4f, -.15f to -.8f, .2f to -.82f)
        for ((i, sp) in spots.withIndex()) drawCfTreat(kind, Offset(c.x + sp.first * rw, rimY + sp.second * tr * 1.6f), tr, (scatter(i, 61) - .5f) * 70f)
        // The woven front.
        val body = Path().apply { moveTo(c.x - rw, rimY); lineTo(c.x + rw, rimY); cubicTo(c.x + rw * .98f, b.bottom - b.height * .05f, c.x + rw * .8f, b.bottom, c.x + rw * .7f, b.bottom); lineTo(c.x - rw * .7f, b.bottom); cubicTo(c.x - rw * .8f, b.bottom, c.x - rw * .98f, b.bottom - b.height * .05f, c.x - rw, rimY); close() }
        drawPath(body, Brush.verticalGradient(listOf(Color(0xFFE2B070), Color(0xFFB07A3E)), rimY, b.bottom))
        clipPath(body) {
            val band = b.height * .085f; var y = rimY + band * .4f; var row = 0
            while (y < b.bottom) { var x = c.x - rw + (row % 2) * band * 1.1f; while (x < c.x + rw) { drawRoundRect(Color(0xFFF2C888).copy(alpha = .7f), Offset(x, y), Size(band * 1.6f, band * .7f), CornerRadius(band * .35f)); drawRoundRect(Color(0xFF8A5A2A).copy(alpha = .35f), Offset(x, y + band * .55f), Size(band * 1.6f, band * .16f), CornerRadius(band * .08f)); x += band * 2.2f }; y += band; row++ }
            drawRect(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = .22f), Color.Transparent, Color.Transparent, Color.Black.copy(alpha = .25f)), c.x - rw, c.x + rw), Offset(c.x - rw, rimY), Size(rw * 2, b.height))
        }
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFF0C27E), Color(0xFFB8803E)), rimY - b.height * .04f, rimY + b.height * .06f), Offset(c.x - rw * 1.02f, rimY - b.height * .04f), Size(rw * 2.04f, b.height * .1f), CornerRadius(b.height * .05f))
        for (k in 0 until 14) { val x = c.x - rw + (k + .5f) * rw * 2f / 14f; drawLine(Color(0xFF8A5A2A).copy(alpha = .4f), Offset(x - b.height * .02f, rimY - b.height * .035f), Offset(x + b.height * .02f, rimY + b.height * .05f), m * .003f) }
        drawLine(Color.White.copy(alpha = .5f), Offset(c.x - rw * .9f, rimY - b.height * .02f), Offset(c.x + rw * .2f, rimY - b.height * .02f), b.height * .015f, StrokeCap.Round)
    }
}

/** The speech bubble: the big number (or the sum) and a dot for every treat, lit as each one lands. */
private fun DrawScope.drawCfBubble(l: CfLay, s: CountFeedState, v: CfView, ink: TextMeasurer, hinting: Boolean) {
    val b = l.bubble; val t = v.t
    val enter = if (v.meal == null) soft((t - v.enterAt - .35f) / .35f) else 1f
    if (enter <= 0f) return
    val eat = if (v.meal != null && v.mealAt < 9000f) t - v.mealAt else -1f
    val leaving = if (eat >= 0f) soft((eat - cfMealLength(s.need) + .7f) / .3f) else 0f
    val k = enter * (1f - leaving); if (k <= 0f) return
    val pivot = if (l.wide) Offset(b.left, b.bottom) else Offset(b.right, b.bottom)
    val pop = (t - v.popAt).let { if (it in 0f..0.3f) 1f + .04f * sin(it / .3f * PI.toFloat()) else 1f }
    scale(k * pop, k * pop, pivot) {
        val r = b.height * .16f
        drawRoundRect(Color.Black.copy(alpha = .14f), b.topLeft + Offset(0f, b.height * .04f), b.size, CornerRadius(r))
        val tail = if (l.wide) Path().apply { moveTo(b.left + 2f, b.bottom - b.height * .38f); lineTo(b.left - b.width * .1f, b.bottom - b.height * .12f); lineTo(b.left + 2f, b.bottom - b.height * .18f); close() }
            else Path().apply { moveTo(b.right - b.width * .3f, b.bottom - 2f); lineTo(b.right + b.width * .08f, b.bottom + b.height * .1f); lineTo(b.right - b.width * .12f, b.bottom - 2f); close() }
        drawPath(tail, Color.White); drawRoundRect(Brush.verticalGradient(listOf(Color.White, Color(0xFFF6F0FF)), b.top, b.bottom), b.topLeft, b.size, CornerRadius(r))
        drawRoundRect(Color(0xFFD8C8F0), b.topLeft, b.size, CornerRadius(r), style = Stroke(b.height * .012f))
        // The number on the left.
        val numW = b.width * (if (s.adding) .42f else .36f); val nc = Offset(b.left + numW * .55f, b.center.y)
        val full = s.inBowl >= s.need
        if (s.adding) {
            val chars = "${s.first}+${s.need - s.first}".length
            val px = min(b.height * .26f, numW * .86f / (chars * .6f))
            cfWords(ink, "${s.first}+${s.need - s.first}", nc - Offset(0f, b.height * .14f), px, Color(0xFF7A3E8E))
            cfWords(ink, if (full) "=${s.need}" else "=?", nc + Offset(0f, b.height * .2f), px * (if (full) 1.1f else 1f), if (full) Color(0xFF2E9A4A) else Color(0xFFB0A0C8))
        } else {
            val bounce = if (full) 1f + .08f * abs(sin(t * 5f)) else 1f
            val px = min(b.height * .6f, numW * .86f / ("${s.need}".length * .62f))
            scale(bounce, bounce, nc) { cfWords(ink, "${s.need}", nc, px, if (full) Color(0xFF2E9A4A) else Color(0xFF7A3E8E)) }
        }
        // The dots, in rows of five.
        val area = Rect(b.left + numW, b.top + b.height * .12f, b.right - b.width * .05f, b.bottom - b.height * .12f)
        val rows = (s.need + 4) / 5; val cell = min(area.width / min(5, s.need).coerceAtLeast(2), area.height / rows).coerceAtMost(area.height * .46f); val dr = cell * .37f
        val oy = area.center.y - cell * rows / 2f
        for (i in 0 until s.need) {
            val row = i / 5; val col = i % 5; val inRow = min(5, s.need - row * 5)
            val p = Offset(area.center.x + (col - (inRow - 1) / 2f) * cell, oy + (row + .5f) * cell)
            val lit = i < s.inBowl; val firstPart = i < s.first
            val col0 = if (firstPart) Color(0xFF9B6CF0) else TotRainbow[i % TotRainbow.size]
            if (lit) {
                val grow = if (i == s.inBowl - 1) (t - v.popAt).let { if (it in 0f..0.3f) .6f + .4f * soft(it / .3f) + .15f * sin(it / .3f * PI.toFloat()) else 1f } else 1f
                drawCircle(Color.Black.copy(alpha = .15f), dr * grow, p + Offset(0f, dr * .15f))
                drawCircle(SafeBrush.radialGradient(listOf(lerp(col0, Color.White, .45f), col0, lerp(col0, Color.Black, .18f)), p - Offset(dr * .35f, dr * .4f), dr * 1.4f), dr * grow, p)
                drawCircle(Color.White.copy(alpha = .6f), dr * .25f * grow, p - Offset(dr * .32f, dr * .35f))
            } else {
                val next = i == s.inBowl && hinting; val pulse = if (next) 1f + .2f * sin(t * 8f) else 1f
                drawCircle(Color(0xFFEDE4F8), dr * pulse, p); drawCircle(if (next) Color(0xFFFFB13B) else Color(0xFFC8B8E0), dr * pulse, p, style = Stroke(dr * (if (next) .22f else .14f)))
            }
        }
    }
}

private fun DrawScope.cfWords(ink: TextMeasurer, text: String, c: Offset, px: Float, color: Color) {
    if (px < 1f) return
    val m = ink.measure(text, TextStyle(color, fontSize = (px / density / fontScale).sp, fontWeight = FontWeight.Black), softWrap = false, maxLines = 1)
    drawText(m, Color.Black.copy(alpha = .12f), c - Offset(m.size.width / 2f, m.size.height / 2f - px * .05f))
    drawText(m, topLeft = c - Offset(m.size.width / 2f, m.size.height / 2f))
}

// ==================== TREATS ====================

/** One treat, [r] about half its size, lit from the upper left with a darker edge. */
internal fun DrawScope.drawCfTreat(kind: Int, c: Offset, r: Float, turn: Float = 0f) {
    if (r < .5f) return
    val ink = Color(0xFF3A2030)
    fun edge(col: Color) = lerp(col, ink, .45f).copy(alpha = .7f)
    rotate(turn, c) {
        when (kind) {
            0 -> { // carrot
                val body = Path().apply { moveTo(c.x - r * .42f, c.y - r * .55f); cubicTo(c.x - r * .5f, c.y + r * .1f, c.x - r * .1f, c.y + r * .8f, c.x + r * .05f, c.y + r * 1.0f); cubicTo(c.x + r * .2f, c.y + r * .75f, c.x + r * .5f, c.y + r * .05f, c.x + r * .42f, c.y - r * .55f); close() }
                for ((a, col) in listOf(-30f to Color(0xFF3FA04A), 0f to Color(0xFF5CC05A), 30f to Color(0xFF3FA04A))) rotate(a, c - Offset(0f, r * .55f)) {
                    drawOval(col, Offset(c.x - r * .13f, c.y - r * 1.15f), Size(r * .26f, r * .7f)); drawLine(Color(0xFF2E7A36), Offset(c.x, c.y - r * 1.05f), Offset(c.x, c.y - r * .55f), r * .04f) }
                drawPath(body, Brush.horizontalGradient(listOf(Color(0xFFFFB45A), Color(0xFFFF8A2A), Color(0xFFE0651A)), c.x - r * .45f, c.x + r * .45f)); drawPath(body, edge(Color(0xFFE0651A)), style = Stroke(r * .06f))
                for (k in 0 until 3) { val y = c.y - r * .25f + k * r * .3f; drawLine(Color(0xFFC0501A).copy(alpha = .6f), Offset(c.x - r * (.3f - k * .07f), y), Offset(c.x - r * (.05f - k * .02f), y + r * .04f), r * .05f, StrokeCap.Round) }
                drawLine(Color.White.copy(alpha = .45f), Offset(c.x - r * .22f, c.y - r * .4f), Offset(c.x - r * .1f, c.y + r * .3f), r * .08f, StrokeCap.Round)
            }
            1 -> { // fish
                val tail = Path().apply { moveTo(c.x + r * .5f, c.y); lineTo(c.x + r * 1.0f, c.y - r * .42f); quadraticTo(c.x + r * .88f, c.y, c.x + r * 1.0f, c.y + r * .42f); close() }
                drawPath(tail, Color(0xFF2E86C8)); drawPath(tail, edge(Color(0xFF2E86C8)), style = Stroke(r * .05f))
                drawOval(Brush.verticalGradient(listOf(Color(0xFF8AD8FF), Color(0xFF3FA2E0), Color(0xFF2A78B8)), c.y - r * .5f, c.y + r * .5f), Offset(c.x - r * .9f, c.y - r * .5f), Size(r * 1.5f, r))
                drawOval(Color(0xFFDDF4FF).copy(alpha = .8f), Offset(c.x - r * .75f, c.y + r * .05f), Size(r * 1.1f, r * .35f))
                for (k in 0 until 3) drawArc(Color(0xFF2A78B8).copy(alpha = .5f), -60f, 120f, false, Offset(c.x - r * .2f + k * r * .22f, c.y - r * .25f), Size(r * .25f, r * .4f), style = Stroke(r * .04f))
                drawOval(edge(Color(0xFF2A78B8)), Offset(c.x - r * .9f, c.y - r * .5f), Size(r * 1.5f, r), style = Stroke(r * .05f))
                drawCircle(Color.White, r * .15f, c + Offset(-r * .5f, -r * .1f)); drawCircle(ink, r * .09f, c + Offset(-r * .53f, -r * .1f)); drawCircle(Color.White, r * .035f, c + Offset(-r * .56f, -r * .14f))
                drawPath(Path().apply { moveTo(c.x - r * .1f, c.y - r * .48f); quadraticTo(c.x + r * .1f, c.y - r * .8f, c.x + r * .3f, c.y - r * .42f); close() }, Color(0xFF2E86C8))
                drawOval(Color.White.copy(alpha = .5f), Offset(c.x - r * .6f, c.y - r * .4f), Size(r * .5f, r * .14f))
            }
            2 -> { // bone
                val bone = Color(0xFFFFF4DC)
                rotate(-20f, c) {
                    for (sx in listOf(-1f, 1f)) for (sy in listOf(-1f, 1f)) drawCircle(SafeBrush.radialGradient(listOf(Color.White, bone, Color(0xFFE2CBA0)), c + Offset(sx * r * .7f - r * .08f, sy * r * .22f - r * .08f), r * .4f), r * .28f, c + Offset(sx * r * .72f, sy * r * .22f))
                    drawRoundRect(Brush.verticalGradient(listOf(Color.White, bone, Color(0xFFE2CBA0)), c.y - r * .2f, c.y + r * .2f), Offset(c.x - r * .75f, c.y - r * .2f), Size(r * 1.5f, r * .4f), CornerRadius(r * .1f))
                    for (sx in listOf(-1f, 1f)) for (sy in listOf(-1f, 1f)) drawCircle(Color(0xFFC9AE80).copy(alpha = .7f), r * .28f, c + Offset(sx * r * .72f, sy * r * .22f), style = Stroke(r * .05f))
                    drawLine(Color.White, Offset(c.x - r * .5f, c.y - r * .08f), Offset(c.x + r * .4f, c.y - r * .08f), r * .06f, StrokeCap.Round)
                }
            }
            3 -> { // banana
                val p = Path().apply { moveTo(c.x - r * .85f, c.y - r * .45f); cubicTo(c.x - r * .7f, c.y + r * .75f, c.x + r * .55f, c.y + r * .75f, c.x + r * .9f, c.y - r * .2f); cubicTo(c.x + r * .5f, c.y + r * .25f, c.x - r * .35f, c.y + r * .25f, c.x - r * .6f, c.y - r * .5f); close() }
                drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFFF08A), Color(0xFFFFD43A), Color(0xFFE8A81E)), c.y - r * .5f, c.y + r * .6f)); drawPath(p, edge(Color(0xFFE8A81E)), style = Stroke(r * .05f))
                drawLine(Color(0xFF6A4A20), Offset(c.x - r * .85f, c.y - r * .45f), Offset(c.x - r * .62f, c.y - r * .52f), r * .14f, StrokeCap.Round)
                drawCircle(Color(0xFF6A4A20), r * .06f, Offset(c.x + r * .9f, c.y - r * .2f))
                drawPath(Path().apply { moveTo(c.x - r * .5f, c.y - r * .05f); quadraticTo(c.x, c.y + r * .38f, c.x + r * .55f, c.y + r * .05f) }, Color(0xFFFFFBD0).copy(alpha = .8f), style = Stroke(r * .07f, cap = StrokeCap.Round))
            }
            4 -> { // apple
                val p = Path().apply { moveTo(c.x, c.y - r * .55f); cubicTo(c.x - r * .5f, c.y - r * .9f, c.x - r * 1.05f, c.y - r * .4f, c.x - r * .85f, c.y + r * .25f); cubicTo(c.x - r * .7f, c.y + r * .85f, c.x - r * .2f, c.y + r * .95f, c.x, c.y + r * .78f); cubicTo(c.x + r * .2f, c.y + r * .95f, c.x + r * .7f, c.y + r * .85f, c.x + r * .85f, c.y + r * .25f); cubicTo(c.x + r * 1.05f, c.y - r * .4f, c.x + r * .5f, c.y - r * .9f, c.x, c.y - r * .55f); close() }
                drawLine(Color(0xFF6A4420), Offset(c.x, c.y - r * .5f), Offset(c.x + r * .1f, c.y - r * .95f), r * .09f, StrokeCap.Round)
                drawPath(Path().apply { moveTo(c.x + r * .08f, c.y - r * .8f); quadraticTo(c.x + r * .45f, c.y - r * 1.15f, c.x + r * .7f, c.y - r * .85f); quadraticTo(c.x + r * .4f, c.y - r * .62f, c.x + r * .08f, c.y - r * .8f); close() }, Color(0xFF4CB04A))
                drawPath(p, SafeBrush.radialGradient(listOf(Color(0xFFFF8A80), Color(0xFFE8343A), Color(0xFFA81E2A)), c - Offset(r * .35f, r * .3f), r * 1.4f)); drawPath(p, edge(Color(0xFFA81E2A)), style = Stroke(r * .05f))
                drawOval(Color.White.copy(alpha = .55f), Offset(c.x - r * .6f, c.y - r * .35f), Size(r * .28f, r * .4f))
            }
            5 -> { // strawberry
                val p = Path().apply { moveTo(c.x, c.y + r * .95f); cubicTo(c.x - r * .5f, c.y + r * .6f, c.x - r * .95f, c.y - r * .05f, c.x - r * .75f, c.y - r * .45f); cubicTo(c.x - r * .5f, c.y - r * .75f, c.x + r * .5f, c.y - r * .75f, c.x + r * .75f, c.y - r * .45f); cubicTo(c.x + r * .95f, c.y - r * .05f, c.x + r * .5f, c.y + r * .6f, c.x, c.y + r * .95f); close() }
                drawPath(p, SafeBrush.radialGradient(listOf(Color(0xFFFF7A7A), Color(0xFFE8283E), Color(0xFFB0182E)), c - Offset(r * .3f, r * .3f), r * 1.4f)); drawPath(p, edge(Color(0xFFB0182E)), style = Stroke(r * .05f))
                for (k in 0 until 9) { val sx = (scatter(k, 71) - .5f) * 1.1f; val sy = -.25f + scatter(k, 72) * .85f; if (abs(sx) < .7f - sy * .5f) drawOval(Color(0xFFFFE27A), Offset(c.x + sx * r - r * .035f, c.y + sy * r - r * .055f), Size(r * .07f, r * .11f)) }
                for (k in 0 until 5) { val a = (k * 72f - 90f) * PI.toFloat() / 180f; drawOval(Color(0xFF3FA04A), Offset(c.x + cos(a) * r * .28f - r * .16f, c.y - r * .62f + sin(a) * r * .12f - r * .08f), Size(r * .32f, r * .16f)) }
                drawLine(Color(0xFF2E7A36), Offset(c.x, c.y - r * .65f), Offset(c.x + r * .05f, c.y - r * .9f), r * .07f, StrokeCap.Round)
                drawOval(Color.White.copy(alpha = .5f), Offset(c.x - r * .55f, c.y - r * .35f), Size(r * .22f, r * .32f))
            }
            6 -> { // cookie
                drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFF6C98A), Color(0xFFD9964A), Color(0xFFA86A2A)), c - Offset(r * .3f, r * .3f), r * 1.3f), r * .85f, c)
                drawCircle(edge(Color(0xFFA86A2A)), r * .85f, c, style = Stroke(r * .05f))
                for (k in 0 until 6) { val a = k * 1.1f + .4f; val d = r * (.15f + .45f * scatter(k, 81)); val q = c + Offset(cos(a) * d, sin(a) * d)
                    drawOval(Color(0xFF4A2A1A), Offset(q.x - r * .11f, q.y - r * .09f), Size(r * .22f, r * .18f)); drawCircle(Color.White.copy(alpha = .3f), r * .035f, q - Offset(r * .04f, r * .03f)) }
                for (k in 0 until 8) { val a = k * .8f; drawCircle(Color(0xFFFFE2B0).copy(alpha = .6f), r * .03f, c + Offset(cos(a), sin(a)) * (r * .6f)) }
                drawOval(Color.White.copy(alpha = .3f), Offset(c.x - r * .55f, c.y - r * .6f), Size(r * .4f, r * .2f))
            }
            else -> { // clover
                drawLine(Color(0xFF3A8A3A), c + Offset(0f, r * .1f), c + Offset(r * .2f, r * .95f), r * .09f, StrokeCap.Round)
                for (k in 0 until 3) { val a = (k * 120f - 90f); rotate(a + 90f, c) {
                    val leaf = Path().apply { moveTo(c.x, c.y); cubicTo(c.x - r * .55f, c.y - r * .25f, c.x - r * .55f, c.y - r * .85f, c.x - r * .05f, c.y - r * .7f); lineTo(c.x, c.y - r * .6f); lineTo(c.x + r * .05f, c.y - r * .7f); cubicTo(c.x + r * .55f, c.y - r * .85f, c.x + r * .55f, c.y - r * .25f, c.x, c.y); close() }
                    drawPath(leaf, Brush.verticalGradient(listOf(Color(0xFF8EE07A), Color(0xFF4CB04A), Color(0xFF2E8A3A)), c.y - r * .8f, c.y)); drawPath(leaf, edge(Color(0xFF2E8A3A)), style = Stroke(r * .04f))
                    drawPath(Path().apply { moveTo(c.x - r * .22f, c.y - r * .45f); quadraticTo(c.x, c.y - r * .3f, c.x + r * .22f, c.y - r * .45f) }, Color.White.copy(alpha = .6f), style = Stroke(r * .05f, cap = StrokeCap.Round)) } }
                drawCircle(Color(0xFF3A8A3A), r * .09f, c)
            }
        }
    }
}

// ==================== GUIDE AND COVER ====================

/** A picnic for the guide pages and the cover: the friend, the bowl with [count] treats, the bubble and the basket. */
private fun DrawScope.cfDemo(s: CountFeedState, t: Float, ink: TextMeasurer, sprites: MatchSprites? = null) {
    val l = CfLay(size, false); drawCfScene(l, false)
    val v = CfView().also { it.t = t; it.enterAt = -5f }
    if (sprites != null) drawCfAnimal(l, s, v, sprites) else drawTotAnimal(s.animal, l.animal, l.animalSize, if ((t % 1.2f) < .3f) 1 else 0)
    drawCfTable(l, false); drawCfBowlBack(l); drawCfHeap(l, s, v); drawCfBowlFront(l); drawCfBasket(l, s.treat, t, -9f); drawCfBubble(l, s, v, ink, false)
}

internal val CountFeedGuide = arcadeGuide(
    GuidePage("Count the treats", "The friend shows how many it wants. Drag that many from the basket into the bowl.", 3.6f) { t, ink ->
        val l = CfLay(size, false); val n = ((t - .2f) / 1.1f).toInt().coerceIn(0, 3)
        cfDemo(CountFeedState(1, animal = 10, treat = 0, need = 3, inBowl = n), t, ink)
        if (n < 3) { val k = ((t - .2f) % 1.1f) / 1.1f; val e = calmEase(k, .1f, .8f); val p = l.basketTop + (l.slot(n) - l.basketTop) * e - Offset(0f, sin(e * PI.toFloat()) * l.bowlR * .6f)
            drawCfTreat(0, p - Offset(0f, l.treatR * 1.4f), l.treatR * 1.2f); drawFinger(p, l.bowlR * .6f, 1f, true) }
    },
    GuidePage("Tap the basket", "Little fingers can tap the basket too. A treat hops into the bowl by itself.", 3f) { t, ink ->
        val l = CfLay(size, false); val k = (t % 1f); val n = (t / 1f).toInt().coerceAtMost(2)
        cfDemo(CountFeedState(2, animal = 13, treat = 1, need = 4, inBowl = n), t, ink)
        val e = calmEase(k, .3f, .8f); if (e > 0f && e < 1f) { val p = l.basketTop + (l.slot(n) - l.basketTop) * e - Offset(0f, sin(e * PI.toFloat()) * l.bowlR * .6f); drawCfTreat(1, p, l.treatR * 1.1f) }
        drawFinger(l.basketTop + Offset(0f, l.bowlR * .2f), l.bowlR * .6f, 1f, k < .3f)
    },
    GuidePage("Yum!", "When the bowl has just enough, the friend eats it all up and the next friend comes along.", 2.8f) { t, ink ->
        cfDemo(CountFeedState(3, animal = 11, treat = 5, need = 5, inBowl = if (t < 1.2f) 5 else 0), t, ink)
        val l = CfLay(size, false)
        if (t >= 1.2f) for (k in 0 until 5) { val a = ((t - 1.2f) * .8f + k * .2f) % 1f; drawPath(toyShapePath(4, l.animal + Offset((k - 2) * l.animalSize * .15f, -l.animalSize * (.5f + a * .4f)), l.animalSize * .07f), Color(0xFFFF5A7A).copy(alpha = 1f - a)) }
    },
    GuidePage("Adding up", "Later some treats are already there. Add the rest to make the number.", 3.2f) { t, ink ->
        val n = if (t > 1.6f) 2 else if (t > .9f) 1 else 0
        cfDemo(CountFeedState(9, animal = 1, treat = 2, first = 3, need = 5, inBowl = 3 + n), t, ink)
    }
)

internal val CountFeedCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val s = min(size.width, size.height) * .86f; val c = center
    // A friend with its bowl of carrots and a big bubble with three dots.
    drawTotAnimal(10, c + Offset(-s * .28f, -s * .02f), s * .62f, 1)
    val bc = c + Offset(s * .12f, s * .3f); val r = s * .3f
    drawToyShadow(bc + Offset(0f, r * .45f), r * 2.2f, r * .45f, .3f)
    val body = Path().apply { moveTo(bc.x - r, bc.y - r * .1f); cubicTo(bc.x - r * .98f, bc.y + r * .55f, bc.x - r * .5f, bc.y + r * .62f, bc.x, bc.y + r * .62f); cubicTo(bc.x + r * .5f, bc.y + r * .62f, bc.x + r * .98f, bc.y + r * .55f, bc.x + r, bc.y - r * .1f); close() }
    drawPath(body, Brush.horizontalGradient(listOf(Color(0xFF5AA8E8), Color(0xFF8FD0FF), Color(0xFF3F86CC)), bc.x - r, bc.x + r))
    drawOval(Color(0xFFDDF0FF), Offset(bc.x - r, bc.y - r * .38f), Size(r * 2f, r * .56f))
    for ((i, o) in listOf(-.45f to -.05f, 0f to -.1f, .45f to -.05f, -.22f to -.35f, .22f to -.35f).withIndex()) drawCfTreat(0, bc + Offset(o.first * r, o.second * r), r * .24f, (i - 2) * 15f)
    drawArc(Color(0xFFEAF6FF), 0f, 180f, false, Offset(bc.x - r * .95f, bc.y - r * .35f), Size(r * 1.9f, r * .5f), style = Stroke(r * .1f, cap = StrokeCap.Round))
    val b = Rect(c.x + s * .02f, c.y - s * .43f, c.x + s * .47f, c.y - s * .08f)
    drawRoundRect(Color.Black.copy(alpha = .15f), b.topLeft + Offset(0f, s * .012f), b.size, CornerRadius(s * .06f))
    drawPath(Path().apply { moveTo(b.left + b.width * .1f, b.bottom - 2f); lineTo(b.left - b.width * .08f, b.bottom + b.height * .2f); lineTo(b.left + b.width * .32f, b.bottom - 2f); close() }, Color.White)
    drawRoundRect(Color.White, b.topLeft, b.size, CornerRadius(s * .06f))
    for (i in 0 until 3) { val p = Offset(b.left + b.width * (.22f + i * .28f), b.center.y); val col = TotRainbow[i * 2]; drawCircle(SafeBrush.radialGradient(listOf(lerp(col, Color.White, .45f), col), p - Offset(s * .015f, s * .02f), s * .06f), s * .055f, p); drawCircle(Color.White.copy(alpha = .6f), s * .015f, p - Offset(s * .018f, s * .02f)) }
}
