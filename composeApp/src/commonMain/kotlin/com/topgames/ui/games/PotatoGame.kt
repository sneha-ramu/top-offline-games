package com.topgames.ui.games

import com.topgames.ui.SafeBrush
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val PotatoPi = PI.toFloat()
private val PotatoColours = listOf(Color(0xFF2F6FE0), Color(0xFF3BAA5C), Color(0xFFE0453A), Color(0xFFE9A91E))
private val PotatoFriendNames = listOf("Blue", "Green", "Red", "Gold")
private val PotatoBotNames = listOf("You", "Bo", "Kit", "Zig")
private enum class PotatoStage { READY, LIVE, BOOM }

/** The blanket in the middle; a pad at each seat's edge. Places: 0 bottom, 1 left, 2 top, 3 right. */
/** [friends]: every seat has its own pad. Against the computer only the bottom seat has one, so the friends sit wider and bigger. */
private class PotatoLayout(val size: Size, val seats: Int, val friends: Boolean = true) {
    val lying = size.width > size.height * 1.1f
    val c = Offset(size.width / 2, size.height / 2)
    private val deep = if (lying) size.height * .2f else size.height * .16f
    private val side = if (lying) size.width * .17f else size.width * .22f
    private val room = if (friends) side else size.width * .05f
    fun place(seat: Int) = Potato.places(seats)[seat]
    fun pad(seat: Int): Rect = when (place(seat)) {
        0 -> { val inset = if (friends) (if (seats > 2) side else 0f) else room; Rect(inset, size.height - deep, size.width - inset, size.height) }
        2 -> Rect(side * (if (seats > 3) 1f else 0f), 0f, size.width - side * (if (seats > 3) 1f else 0f), deep)
        1 -> Rect(0f, size.height * .3f, side, size.height * .7f)
        else -> Rect(size.width - side, size.height * .3f, size.width, size.height * .7f)
    }
    fun turn(seat: Int) = when (place(seat)) { 0 -> 0f; 1 -> 90f; 2 -> 180f; else -> -90f }
    private fun dir(seat: Int) = when (place(seat)) { 0 -> Offset(0f, 1f); 1 -> Offset(-1f, 0f); 2 -> Offset(0f, -1f); else -> Offset(1f, 0f) }
    val rx get() = (size.width / 2 - room) * (if (friends) .78f else .7f)
    // Lying down against the computer the one pad runs nearly the whole width: the friends sit a little nearer the middle to stay clear of it.
    val ry get() = (size.height / 2 - deep) * (if (lying && !friends) .6f else .72f)
    /** Where the friend sits and where the bomb rests in their hands. */
    fun friend(seat: Int) = dir(seat).let { c + Offset(it.x * (rx + bodyR * .2f), it.y * (ry + bodyR * .2f)) }
    fun hands(seat: Int) = dir(seat).let { c + Offset(it.x * (rx - bodyR * .9f), it.y * (ry - bodyR * .9f)) }
    val bodyR get() = min(size.width, size.height) * (if (!friends) .125f else if (seats > 2) .095f else .11f)
    /** The player's own left, as they face the middle. */
    fun left(seat: Int) = when (place(seat)) { 0 -> Offset(-1f, 0f); 1 -> Offset(0f, -1f); 2 -> Offset(1f, 0f); else -> Offset(0f, 1f) }
    /** For three or four seats: is this touch on the left half of the pad, as its player sees it? */
    fun onLeft(seat: Int, p: Offset): Boolean { val v = p - pad(seat).center; val l = left(seat); return v.x * l.x + v.y * l.y > 0f }
    fun half(seat: Int, left: Boolean): Rect { val r = pad(seat); val l = left(seat); val c = r.center
        return when { l.x < 0f -> if (left) Rect(r.left, r.top, c.x, r.bottom) else Rect(c.x, r.top, r.right, r.bottom); l.x > 0f -> if (left) Rect(c.x, r.top, r.right, r.bottom) else Rect(r.left, r.top, c.x, r.bottom)
            l.y < 0f -> if (left) Rect(r.left, r.top, r.right, c.y) else Rect(r.left, c.y, r.right, r.bottom); else -> if (left) Rect(r.left, c.y, r.right, r.bottom) else Rect(r.left, r.top, r.right, c.y) } }
    fun seatAt(p: Offset) = (0 until seats).firstOrNull { pad(it).contains(p) }
}

private class PotatoScene {
    var clock = 0f; var round = PotatoRound(10f, 0); var lit = 0f; var holder = 0; var from = 0; var to = 0; var flyAt = -9f; var flying = false; var caughtAt = 0f
    var blown = -1; var boomAt = -9f; var botAt = 99f; var fizzAt = -9f; var tickAt = 0f; val press = FloatArray(4)
    var shout = ""; var shoutAt = -9f; var shoutColour = Color.White; val motes = Motes(260); val sooty = IntArray(4)
    /** When the bomb last landed in someone's hands, for the little squash and dust ring as it is caught. */
    var landAt = -9f; var trailAt = 0f
}

@Composable
internal fun PotatoGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { PotatoClub(game, state, store, endless) }
}

@Composable
private fun PotatoClub(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<DuoSave<PotatoState>>(store, game.id, session) { d -> d.solo == null || d.solo.endless == endless && (endless || d.solo.level == level) && d.solo.winner < 0 && d.solo.points.size == 4 && d.solo.seats in 2..4 }
    var solo by remember(session) { mutableStateOf(saved?.solo ?: PotatoState(level, endless, seats = 4, seed = Random.nextInt(1, 1_000_000))) }
    var duo by remember(session) { mutableStateOf(saved?.duo ?: PotatoState(1, true, true, seats = 2, seed = Random.nextInt(1, 1_000_000))) }
    var two by remember(session) { mutableStateOf(saved?.two ?: false) }; var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { DuoSave(solo, duo, two) }
    val header = BotSkillLevel.fromId(state.config.botSkillId).ordinal
    key(two) {
        PotatoPicnic(game, store, if (two) duo else solo, { if (two) duo = it else solo = it }, header, two, endless, finished, state.dailyModeActive, onTwo = { if (it != two) { store.playTap(); two = it } }) { s ->
            if (two || endless) { val n = Potato.next(s); if (!two) store.updateVaultBestScore(game, n.won * 100); if (two) duo = n else solo = n }
            else { finished = true; if (s.winner == 0) store.recordVaultWin(game, 100 + level * 12 + s.points[0] * 15, "Cool as a cucumber!", Potato.stars(s)) else store.recordVaultLoss(game, "Kaboom!", "Throw it on the moment it lands in your hands: the fuse could be short") }
        }
    }
}

@Composable
private fun PotatoPicnic(game: VaultGame, store: TopGamesStore, now: PotatoState, set: (PotatoState) -> Unit, header: Int, two: Boolean, endless: Boolean, finished: Boolean, daily: Boolean, onTwo: (Boolean) -> Unit, onEnd: (PotatoState) -> Unit) {
    val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer()
    val scene = remember { PotatoScene() }; val clock = remember { SportClock(1f / 120f) }
    var stage by remember { mutableStateOf(PotatoStage.READY) }; var cheer by remember { mutableStateOf<String?>(null) }; var over by remember { mutableStateOf(false) }
    val latest by rememberUpdatedState(now)
    val strength = now.level + if (endless) now.won else 0
    val rng = remember { Random(now.seed + 5) }
    LaunchedEffect(Unit) { if (now.winner >= 0) { delay(300); onEnd(now) } }
    fun human(seat: Int) = two || seat == 0
    fun name(seat: Int) = if (two) PotatoFriendNames[seat] else PotatoBotNames[seat]
    fun shout(t: String, col: Color) { scene.shout = t; scene.shoutAt = scene.clock; scene.shoutColour = col }

    fun startRound() {
        val c = scene; val s = latest; c.round = Potato.round(s); c.lit = c.clock; c.holder = c.round.starter; c.flying = false; c.blown = -1; c.caughtAt = c.clock; c.sooty.fill(0)
        c.botAt = if (human(c.holder)) 99f else c.clock + Potato.botHold(strength, header, rng) + .6f
        stage = PotatoStage.LIVE; shout(if (human(c.holder)) "${if (two) name(c.holder) else "You"} first!" else "Round ${s.round + 1}", PotatoColours[c.holder].lit(.4f)); store.playClip("potato_fizz.wav", 0, .35f); c.fizzAt = c.clock
    }

    fun boom(on: Int) {
        val c = scene; c.blown = on; c.boomAt = c.clock; c.sooty[on] = 1; stage = PotatoStage.BOOM
        val s = Potato.boom(latest, on); set(s)
        store.playClip("potato_pop.wav", 0, .8f); store.playClip("crowd_cheer.wav", gain = .3f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        shout("Boom!", Color(0xFFFFD23F))
        if (s.winner >= 0) over = true
    }

    fun throwFrom(seat: Int, left: Boolean) {
        val c = scene; if (stage != PotatoStage.LIVE || c.flying || c.holder != seat || c.clock - c.caughtAt < Potato.CATCH) return
        c.from = seat; c.to = Potato.target(latest.seats, seat, left); c.flying = true; c.flyAt = c.clock; c.press[seat] = 1f
        store.playClip("potato_toss.wav", rng.nextInt(-2, 3), .5f); if (human(seat)) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    SportLoop(clock, !finished) { dt ->
        val c = scene; c.clock += dt; c.motes.step(dt); for (i in 0..3) c.press[i] = max(0f, c.press[i] - dt * 5f)
        if (stage == PotatoStage.LIVE) {
            if (c.clock - c.fizzAt > .95f) { c.fizzAt = c.clock; store.playClip("potato_fizz.wav", 0, .3f) }
            // The tick quickens the longer the bomb has been lit, whatever its hidden fuse.
            val age = c.clock - c.lit; val gap = max(.22f, .75f - age * .03f)
            if (c.clock - c.tickAt > gap) { c.tickAt = c.clock; store.playClip("potato_tick.wav", if ((age / gap).toInt() % 2 == 0) 0 else 2, .35f) }
            if (c.flying && c.clock - c.flyAt >= Potato.FLIGHT) {
                c.flying = false; c.holder = c.to; c.caughtAt = c.clock; c.landAt = c.clock; store.playClip("potato_catch.wav", 0, .5f)
                run { val at = potatoBombAt(c, latest.seats); repeat(8) { val a = it * PotatoPi / 4; c.motes.add(at.x, at.y, cos(a) * .35f, sin(a) * .35f, .02f, .4f, Color.White.copy(alpha = .8f), grow = .05f, kind = 3) } }
                c.botAt = if (human(c.holder)) 99f else c.clock + Potato.botHold(strength, header, rng)
                if (human(c.holder) && !two) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            if (age >= c.round.fuse && !c.flying) boom(c.holder)
            else if (!c.flying && !human(c.holder) && c.clock >= c.botAt) throwFrom(c.holder, rng.nextBoolean())
            // A puff of smoke trails the bomb through the air.
            if (c.flying && c.clock - c.trailAt > .03f) { c.trailAt = c.clock; val at = potatoBombAt(c, latest.seats); c.motes.add(at.x, at.y, (rng.nextFloat() - .5f) * .1f, -.05f, .025f + rng.nextFloat() * .015f, .45f, Color(0xFFE8E2EA).copy(alpha = .8f), grow = .04f, kind = 3) }
            // Sparks from the fuse.
            if (rng.nextFloat() < dt * 30f) { val at = potatoBombAt(c, latest.seats); c.motes.add(at.x, at.y, (rng.nextFloat() - .5f) * .6f, -rng.nextFloat() * .8f, .006f + rng.nextFloat() * .006f, .35f, if (rng.nextBoolean()) Color(0xFFFFE27A) else Color(0xFFFF8A3A), pull = 1.5f, kind = 1) }
        }
        if (stage == PotatoStage.BOOM) {
            val k = c.clock - c.boomAt
            if (k < dt * 1.5f) { val at = potatoBombAt(c, latest.seats); repeat(120) { val a = rng.nextFloat() * 2 * PotatoPi; val sp = .4f + rng.nextFloat() * 1.4f; c.motes.add(at.x, at.y, cos(a) * sp, sin(a) * sp - .3f, .008f + rng.nextFloat() * .01f, 1.4f + rng.nextFloat() * .6f, PotatoColours[it % 4].lit(.15f * (it % 3)), pull = .9f, kind = 2, spin = 360f) }
                repeat(10) { val a = it * PotatoPi / 5; c.motes.add(at.x, at.y, cos(a) * .25f, sin(a) * .25f, .04f, .9f, Color(0xFFEDE6F0), grow = .12f, kind = 3) } }
            if (k > 2.6f && !over) startRound()
        }
    }
    LaunchedEffect(over) {
        if (!over) return@LaunchedEffect
        delay(2600); val fin = latest
        if (fin.winner == 0 || two) store.playEffect(FoleyEffect.SUGAR_WIN)
        if (two || endless) { cheer = "${if (two) name(fin.winner) else if (fin.winner == 0) "You" else name(fin.winner)} win${if (two || fin.winner == 0) "" else "s"}!"; delay(1700); cheer = null; onEnd(fin); over = false; stage = PotatoStage.READY }
        else onEnd(fin)
    }

    SportTable(
        top = { m, _ -> PotatoCard(m, now, two, endless, scene.blown, stage == PotatoStage.LIVE) },
        tools = { m, wide ->
            val seatsTile: @Composable (Modifier) -> Unit = { mm -> ToolTile(mm, Icons.Rounded.Groups, "${now.seats} seats", active = false, ready = stage == PotatoStage.READY && now.round == 0) { if (stage == PotatoStage.READY && now.round == 0) { store.playTap(); set(now.copy(seats = if (now.seats >= 4) 2 else now.seats + 1)) } } }
            if (daily || two) PartyTools(m, wide, listOf("Computer", "Friends"), if (two) 1 else 0, { if (stage == PotatoStage.READY) onTwo(it == 1) }, seatsTile, short = listOf("Solo", "Friends"))
            else PartyTools(m, wide, listOf("Computer", "Friends"), if (two) 1 else 0, { if (stage == PotatoStage.READY) onTwo(it == 1) }, seatsTile, { mm -> EndlessTool(mm, store, game.id, endless, !finished && stage == PotatoStage.READY) }, short = listOf("Solo", "Friends"))
        }, slim = .56f, broad = 1.7f
    ) { _ ->
        Box(Modifier.fillMaxSize().graphicsLayer {
            // The boom shakes the whole picnic for a moment.
            clock.frame; val k = scene.clock - scene.boomAt; val q = if (k in 0f..0.45f) (1f - k / .45f).let { it * it } else 0f
            translationX = sin(scene.clock * 83f) * q * 9.dp.toPx(); translationY = cos(scene.clock * 71f) * q * 6.dp.toPx()
        }) {
            val dark = Look.dark; val seats = now.seats
            Spacer(Modifier.fillMaxSize().drawWithCache { val lay = PotatoLayout(size, seats, two); val pic = bake(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1)) { drawPotatoBlanket(lay, dark) }; onDrawBehind { drawImage(pic) } })
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Hot potato picnic with $seats seats. Round ${now.round + 1}. Tap your pad to throw the bomb on" }
                .arcadeKeys { key, down -> when (key) {
                    Key.Spacebar, Key.Enter -> { if (down) { if (stage == PotatoStage.READY && !finished && !over) startRound() else throwFrom(0, true) }; true }
                    Key.DirectionLeft -> { if (down) throwFrom(0, true); true }; Key.DirectionRight -> { if (down) throwFrom(0, false); true }
                    else -> false } }
                .pointerInput(two, seats) {
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent(); val lay = PotatoLayout(Size(size.width.toFloat(), size.height.toFloat()), seats, two)
                            for (ch in e.changes) if (ch.pressed && !ch.previousPressed) {
                                ch.consume()
                                if (stage == PotatoStage.READY) { if (!finished && !over) { store.playTap(); startRound() }; continue }
                                val seat = lay.seatAt(ch.position)?.takeIf { human(it) } ?: (if (!two) 0 else null) ?: continue
                                throwFrom(seat, if (seats == 2) true else lay.onLeft(seat, ch.position))
                            }
                        }
                    }
                }) {
                clock.frame; val lay = PotatoLayout(size, seats, two)
                drawPotatoPlay(lay, scene, now, stage, two, ink)
            }
            Cheer(cheer)
            if (stage == PotatoStage.READY && !finished && cheer == null) NotePill(if (now.round == 0) "Touch to light the fuse" else "Touch to go on", androidx.compose.ui.BiasAlignment(0f, -.12f))
        }
    }
}

/** Every seat's name and points; the one who got the bang is lit. */
@Composable
private fun PotatoCard(modifier: Modifier, s: PotatoState, two: Boolean, endless: Boolean, blown: Int, live: Boolean) = Surface(modifier, shape = RoundedCornerShape(24.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 8.dp) {
    Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("${if (two) "Friends" else if (endless) "Endless" else "Level ${s.level}"}  ·  Round ${min(s.round + if (live) 1 else 0, max(Potato.ROUNDS, s.round + 1)).coerceAtLeast(1)} of ${max(Potato.ROUNDS, s.round)}", color = Look.InkSoft, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        // Narrow cards (a small phone, the side column when lying down) keep every name by going two by two.
        BoxWithConstraints { val across = if (maxWidth < 330.dp && s.seats > 2) 2 else s.seats
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) { for (line in (0 until s.seats).chunked(across)) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (i in line) {
                val col = PotatoColours[i]; val hit = blown == i
                Row(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (hit) col.copy(alpha = .3f) else Look.CreamDeep).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(RoundedCornerShape(5.dp)).background(col)); Spacer(Modifier.width(5.dp))
                    Text(if (two) PotatoFriendNames[i] else PotatoBotNames[i], Modifier.weight(1f), fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${s.points[i]}", fontSize = 18.sp, lineHeight = 20.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                }
            }
        } } }
    }
}

/** Where the bomb is just now, in parts of the blanket's radii from the middle (for sparks). */
private fun potatoBombAt(c: PotatoScene, seats: Int): Offset {
    val d = { seat: Int -> when (Potato.places(seats)[seat]) { 0 -> Offset(0f, .8f); 1 -> Offset(-.8f, 0f); 2 -> Offset(0f, -.8f); else -> Offset(.8f, 0f) } }
    if (!c.flying) return d(c.holder)
    val k = ((c.clock - c.flyAt) / Potato.FLIGHT).coerceIn(0f, 1f); return d(c.from) + (d(c.to) - d(c.from)) * k
}

// ==================== DRAWING ====================

/** A checked picnic blanket on the grass with a basket, by day; by lantern light at night. */
private fun DrawScope.drawPotatoBlanket(lay: PotatoLayout, dark: Boolean) {
    val rad = CornerRadius(26.dp.toPx())
    drawRoundRect(Color.Black.copy(alpha = .2f), Offset(0f, 6.dp.toPx()), size, rad)
    clipPath(Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), rad)) }) {
        drawRect(SafeBrush.radialGradient(if (dark) listOf(Color(0xFF2E5A3A), Color(0xFF14261A)) else listOf(Color(0xFF9ADB6E), Color(0xFF5FA845)), lay.c, max(size.width, size.height) * .7f), size = size)
        for (i in 0 until 160) { val p = Offset(size.width * scatter(i, 61), size.height * scatter(i, 62)); drawLine((if (dark) Color(0xFF4A8A5A) else Color(0xFF3E8A3A)).copy(alpha = .5f), p, p + Offset(2 * density, -6 * density * (.5f + scatter(i, 63))), 1.4f * density) }
        // Light falls brighter in the middle of the lawn; the corners lie in the shade of the trees.
        drawRect(SafeBrush.radialGradient(.45f to Color.Transparent, 1f to Color(0xFF0A2A10).copy(alpha = if (dark) .45f else .28f), center = lay.c, radius = max(size.width, size.height) * .75f), size = size)
        for ((k, corner) in listOf(Offset(0f, 0f), Offset(1f, 1f), Offset(1f, 0f)).withIndex()) { val p = Offset(size.width * corner.x, size.height * corner.y); val rr = min(size.width, size.height) * (.3f + .06f * k)
            for (b in 0 until 6) { val q = p + Offset((scatter(b + k * 7, 66) - .5f) * rr * 1.1f, (scatter(b + k * 7, 67) - .5f) * rr * 1.1f); val br = rr * (.4f + .22f * scatter(b, 68))
                drawCircle(SafeBrush.radialGradient(listOf(Color(0xFF0E3A14).copy(alpha = if (dark) .3f else .16f), Color(0xFF0E3A14).copy(alpha = if (dark) .22f else .1f), Color.Transparent), q, br), br, q) } }
        // Daisies by day.
        if (!dark) for (i in 0 until 22) { val p = Offset(size.width * scatter(i, 64), size.height * scatter(i, 65)); for (k in 0 until 5) { val a = k * 2 * PotatoPi / 5; drawCircle(Color.White, 2.2f * density, p + Offset(cos(a), sin(a)) * (3 * density)) }; drawCircle(Color(0xFFFFD23F), 2 * density, p) }
        // Round bushes with berries at two corners.
        for ((k, corner) in listOf(Offset(.04f, .96f), Offset(.96f, .04f)).withIndex()) { val p = Offset(size.width * corner.x, size.height * corner.y); val br = min(size.width, size.height) * .11f
            drawCircle(Color.Black.copy(alpha = .2f), br * 1.1f, p + Offset(br * .15f, br * .2f))
            for (b in 0 until 5) { val a = b * 2 * PotatoPi / 5 + k; val q = p + Offset(cos(a), sin(a)) * br * .5f; drawCircle(SafeBrush.radialGradient(listOf(if (dark) Color(0xFF3E7A4A) else Color(0xFF7CC85A), if (dark) Color(0xFF1E4A2A) else Color(0xFF3A8A3A)), q - Offset(br * .2f, br * .2f), br * .8f), br * .62f, q) }
            for (b in 0 until 6) drawCircle(Color(0xFFE0453A), br * .07f, p + Offset((scatter(b, 69 + k) - .5f) * br * 1.3f, (scatter(b, 70 + k) - .5f) * br * 1.3f)) }
        // The blanket: red and cream checks, a little turned.
        val bw = lay.rx * 2.1f; val bh = lay.ry * 2.1f
        rotate(-4f, lay.c) {
            drawRoundRect(Color.Black.copy(alpha = .2f), lay.c - Offset(bw / 2 - 4 * density, bh / 2 - 6 * density), Size(bw, bh), CornerRadius(14 * density))
            val r = Rect(lay.c - Offset(bw / 2, bh / 2), Size(bw, bh))
            clipPath(Path().apply { addRoundRect(RoundRect(r, CornerRadius(14 * density))) }) {
                drawRect(Color(0xFFFFF2DC), r.topLeft, r.size); val step = min(bw, bh) / 9f
                var x = r.left; var i = 0; while (x < r.right) { if (i % 2 == 0) drawRect(Color(0xFFE0453A).copy(alpha = .55f), Offset(x, r.top), Size(step, bh)); x += step; i++ }
                var y = r.top; i = 0; while (y < r.bottom) { if (i % 2 == 0) drawRect(Color(0xFFE0453A).copy(alpha = .55f), Offset(r.left, y), Size(bw, step)); y += step; i++ }
                drawRect(SafeBrush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .12f)), lay.c, max(bw, bh) * .7f), r.topLeft, r.size)
                // A stitched hem just inside the edge.
                drawRoundRect(Color.White.copy(alpha = .7f), r.topLeft + Offset(5 * density, 5 * density), Size(bw - 10 * density, bh - 10 * density), CornerRadius(10 * density), style = Stroke(1.4f * density, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5 * density, 4 * density))))
            }
            // A plate of sandwiches and a slice of watermelon on the blanket.
            val pl = lay.c + Offset(-lay.rx * .62f, -lay.ry * .66f); val pr = lay.bodyR * .42f
            drawCircle(Color.Black.copy(alpha = .15f), pr * 1.05f, pl + Offset(pr * .1f, pr * .15f)); drawCircle(Color.White, pr, pl); drawCircle(Color(0xFFE6EEF6), pr * .78f, pl, style = Stroke(1.2f * density))
            // Three cookies with chocolate chips.
            for (k in 0 until 3) { val a = k * 2f * PotatoPi / 3f + .4f; val q = pl + Offset(cos(a), sin(a)) * pr * .38f
                drawCircle(Color(0xFF9A6A3A), pr * .34f, q + Offset(0f, pr * .04f)); drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFF2C27A), Color(0xFFD8964A)), q - Offset(pr * .1f, pr * .1f), pr * .4f), pr * .32f, q)
                for (j in 0 until 3) drawCircle(Color(0xFF5A321A), pr * .055f, q + Offset(cos(a + j * 2.1f), sin(a + j * 2.1f)) * pr * .16f) }
            val wm = lay.c + Offset(lay.rx * .66f, lay.ry * .7f); val wr = lay.bodyR * .38f
            drawArc(Color.Black.copy(alpha = .15f), 0f, 180f, true, wm - Offset(wr, wr) + Offset(wr * .1f, wr * .15f), Size(wr * 2f, wr * 2f))
            drawArc(Color(0xFF3A9A4A), 0f, 180f, true, wm - Offset(wr, wr), Size(wr * 2f, wr * 2f)); drawArc(Color(0xFFF2F6E0), 0f, 180f, true, wm - Offset(wr * .88f, wr * .88f), Size(wr * 1.76f, wr * 1.76f)); drawArc(Color(0xFFF2506A), 0f, 180f, true, wm - Offset(wr * .78f, wr * .78f), Size(wr * 1.56f, wr * 1.56f))
            for (k in 0 until 4) drawCircle(Color(0xFF2A1A20), wr * .06f, wm + Offset((k - 1.5f) * wr * .32f, wr * (.25f + .12f * (k % 2))))
        }
        // A basket and lemonade at a corner of the blanket.
        val bk = lay.c + Offset(lay.rx * .78f, -lay.ry * .8f); val s = lay.bodyR * .7f
        drawOval(Color.Black.copy(alpha = .2f), bk - Offset(s * .9f, -s * .45f), Size(s * 2f, s * .6f))
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFD8A060), Color(0xFF9A6A3A)), bk.y - s * .3f, bk.y + s * .6f), bk - Offset(s, s * .3f), Size(s * 2f, s * .9f), CornerRadius(s * .2f))
        for (k in 1 until 5) drawLine(Color(0xFF7A4A24).copy(alpha = .5f), bk + Offset(-s + k * s * .4f, -s * .3f), bk + Offset(-s + k * s * .4f, s * .6f), 1.2f * density)
        drawArc(Color(0xFF7A4A24), 180f, 180f, false, bk - Offset(s * .7f, s * .9f), Size(s * 1.4f, s * 1.2f), style = Stroke(3 * density))
        val gl = lay.c + Offset(-lay.rx * .8f, lay.ry * .78f)
        drawRoundRect(Color(0xFFFFF0A0).copy(alpha = .85f), gl - Offset(s * .25f, s * .4f), Size(s * .5f, s * .7f), CornerRadius(s * .08f)); drawRoundRect(Color.White.copy(alpha = .6f), gl - Offset(s * .25f, s * .4f), Size(s * .5f, s * .7f), CornerRadius(s * .08f), style = Stroke(1.5f * density))
        if (dark) for (corner in listOf(Offset(.08f, .08f), Offset(.92f, .08f), Offset(.08f, .92f), Offset(.92f, .92f))) { val p = Offset(size.width * corner.x, size.height * corner.y); drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFD080).copy(alpha = .55f), Color.Transparent), p, lay.bodyR * 2.2f), lay.bodyR * 2.2f, p); drawRoundRect(Color(0xFFFFC060), p - Offset(lay.bodyR * .18f, lay.bodyR * .25f), Size(lay.bodyR * .36f, lay.bodyR * .5f), CornerRadius(lay.bodyR * .1f)) }
    }
}

/** Pads, friends, the bomb in flight or in hand, sparks, confetti and the shout. */
private fun DrawScope.drawPotatoPlay(lay: PotatoLayout, c: PotatoScene, s: PotatoState, stage: PotatoStage, two: Boolean, ink: TextMeasurer) {
    val t = c.clock; val n = s.seats; val dark = Look.dark
    // Life in the park: cloud shadows drift over the grass by day; at night fireflies blink and wander.
    if (!dark) for (i in 0 until 3) { val w = size.width * (.5f + .2f * scatter(i, 81)); val x = ((scatter(i, 82) * 1.6f + t * .012f * (1f + i * .3f)) % 1.6f - .3f) * size.width; val y = size.height * (.15f + .32f * i)
        drawOval(SafeBrush.radialGradient(listOf(Color(0xFF1E4A1A).copy(alpha = .16f), Color.Transparent), Offset(x, y), w * .5f), Offset(x - w * .5f, y - w * .22f), Size(w, w * .44f)) }
    else for (i in 0 until 12) { val p = Offset(size.width * (scatter(i, 84) + .04f * sin(t * .5f + i)), size.height * (scatter(i, 85) + .03f * cos(t * .4f + i * 1.7f))); val blink = (.5f + .5f * sin(t * (1.1f + scatter(i, 86)) + i * 2f)).let { it * it }
        drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFF4A0).copy(alpha = .7f * blink), Color.Transparent), p, 9.dp.toPx()), 9.dp.toPx(), p); drawCircle(Color(0xFFFFFBD0).copy(alpha = blink), 1.6f.dp.toPx(), p) }
    // Butterflies by day, flitting round the blanket.
    if (!dark) for (i in 0 until 2) { val a = t * (.35f + .1f * i) + i * 3f; val p = lay.c + Offset(cos(a) * lay.rx * (1.05f + .1f * i), sin(a * 1.3f) * lay.ry * 1.15f); val flap = kotlin.math.abs(sin(t * 14f + i)); val wr = lay.bodyR * .16f; val col = if (i == 0) Color(0xFFFFB3D9) else Color(0xFFFFE27A)
        for (sd in listOf(-1f, 1f)) { val ww = wr * 1.2f * flap + 1f; drawOval(col, Offset(if (sd < 0) p.x - ww else p.x, p.y - wr * .6f), Size(ww, wr * 1.2f)) }; drawLine(Color(0xFF3A2A40), p - Offset(0f, wr * .6f), p + Offset(0f, wr * .6f), wr * .25f, StrokeCap.Round) }
    // The heat: the longer the fuse has burned, the redder the edges glow, throbbing with every tick.
    if (stage == PotatoStage.LIVE) { val hot = ((t - c.lit) / 12f).coerceIn(0f, 1f); val tick = (1f - (t - c.tickAt) / .2f).coerceIn(0f, 1f); val a = (.06f + .22f * hot) * (.65f + .35f * tick)
        drawRect(SafeBrush.radialGradient(.55f to Color.Transparent, 1f to Color(0xFFFF4A2A).copy(alpha = a), center = lay.c, radius = max(size.width, size.height) * .72f), size = size) }
    // Pads for the people at the table.
    for (seat in 0 until n) { if (!(two || seat == 0)) continue
        val col = PotatoColours[seat]; val mine = stage == PotatoStage.LIVE && c.holder == seat && !c.flying; val glow = if (mine) .5f + .5f * sin(t * 12f) else 0f
        if (n == 2) drawPartyPad(lay.pad(seat), col, ink, if (mine) "Throw!" else "Wait", if (mine) "tap to throw it on" else "", lay.turn(seat), c.press[seat], glow, dim = !mine)
        else for (left in listOf(true, false)) { val to = Potato.target(n, seat, left); drawPartyPad(lay.half(seat, left), col, ink, if (left) "◀ ${if (two) PotatoFriendNames[to] else PotatoBotNames[to]}" else "${if (two) PotatoFriendNames[to] else PotatoBotNames[to]} ▶", if (mine) "throw" else "", lay.turn(seat), c.press[seat], glow, dim = !mine) }
    }
    // Friends round the blanket: everyone watches the bomb.
    val bomb = potatoBombScreen(lay, c, n, t)
    for (seat in 0 until n) drawPotatoFriend(lay, seat, bomb, t, holding = stage == PotatoStage.LIVE && !c.flying && c.holder == seat, sooty = c.sooty[seat] == 1 && stage == PotatoStage.BOOM, bot = !(two || seat == 0))
    if (stage != PotatoStage.BOOM) {
        val fk = ((t - c.flyAt) / Potato.FLIGHT).coerceIn(0f, 1f); val caught = (1f - (t - c.landAt) / .25f).coerceIn(0f, 1f); val tick = if (stage == PotatoStage.LIVE) (1f - (t - c.tickAt) / .12f).coerceIn(0f, 1f) else 0f
        val r = lay.bodyR * .62f * (if (c.flying) 1f + .35f * sin(PotatoPi * fk) else 1f) * (1f + .06f * tick)
        // Its shadow stays on the blanket while it flies high.
        if (c.flying) { val ground = lay.hands(c.from) + (lay.hands(c.to) - lay.hands(c.from)) * (fk * fk * (3 - 2 * fk)); drawOval(Color.Black.copy(alpha = .18f), Offset(ground.x - r * .8f, ground.y + r * .5f), Size(r * 1.6f, r * .45f)) }
        val sq = sin(caught * PotatoPi) * .22f
        rotate(if (c.flying) fk * 360f * (if (Potato.places(n)[c.to] == 1 || Potato.places(n)[c.to] == 2) -1f else 1f) else 0f, bomb) { scale(1f + sq, 1f - sq, bomb + Offset(0f, r)) {
            drawPotatoBomb(bomb, r, t, if (stage == PotatoStage.LIVE) t - c.lit else 0f, stage == PotatoStage.LIVE) } }
        if (caught > 0f) drawCircle(Color.White.copy(alpha = .7f * caught), r * (1.2f + (1f - caught) * 1.2f), bomb, style = Stroke(3.dp.toPx() * caught + .5f))
    }
    // The boom: a white flash, a ring that rushes out and a puff of smoke where the bomb was.
    if (stage == PotatoStage.BOOM) { val k = t - c.boomAt; val at = lay.hands(c.blown.coerceAtLeast(0))
        if (k in 0f..0.3f) { val a = 1f - k / .3f; drawRect(Color.White.copy(alpha = .55f * a * a), size = size); drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFF4C0).copy(alpha = a), Color(0xFFFF9A3A).copy(alpha = .6f * a), Color.Transparent), at, lay.bodyR * 3f), lay.bodyR * 3f, at) }
        if (k in 0f..0.6f) { val e = k / .6f; drawCircle(Color.White.copy(alpha = .8f * (1f - e)), lay.bodyR * (.6f + 4.5f * (1f - (1f - e) * (1f - e))), at, style = Stroke(lay.bodyR * .18f * (1f - e) + 1f)) }
    }
    // Sparks, smoke and confetti.
    c.motes.each { m ->
        val p = lay.c + Offset(m.x * lay.rx, m.y * lay.ry)
        when (m.kind) {
            1 -> drawCircle(m.color.copy(alpha = 1f - m.k), m.r * lay.rx, p + Offset(lay.bodyR * .34f, -lay.bodyR * .71f))
            2 -> rotate(m.turn, p) { drawRect(m.color.copy(alpha = (1f - m.k * m.k)), p - Offset(m.r * lay.rx, m.r * lay.rx * .5f), Size(m.r * lay.rx * 2f, m.r * lay.rx)) }
            3 -> drawCircle(m.color.copy(alpha = .7f * (1f - m.k)), m.r * lay.rx, p)
            else -> drawCircle(m.color.copy(alpha = 1f - m.k), m.r * lay.rx, p)
        }
    }
    val big = min(size.width, size.height) * .13f
    // The shout sits a little above the middle, clear of the friends at the sides.
    drawShout(ink, c.shout, t - c.shoutAt, lay.c - Offset(0f, if (n > 2) lay.ry * .42f else 0f), big, c.shoutColour, 1.4f)
}

private fun potatoBombScreen(lay: PotatoLayout, c: PotatoScene, n: Int, t: Float): Offset {
    if (!c.flying) return lay.hands(c.holder)
    val k = ((t - c.flyAt) / Potato.FLIGHT).coerceIn(0f, 1f); val a = lay.hands(c.from); val b = lay.hands(c.to)
    val e = k * k * (3 - 2 * k); val lift = sin(PotatoPi * k) * min(lay.rx, lay.ry) * .3f
    return a + (b - a) * e - Offset(0f, lift)
}

private fun bombFuse(at: Offset, r: Float) = at + Offset(r * .55f, -r * 1.15f)

/** The bomb: a black ball with a shine, a short fuse that fizzes and two worried eyes. [age] makes it throb and redden. */
private fun DrawScope.drawPotatoBomb(at: Offset, r: Float, t: Float, age: Float, lit: Boolean) {
    val throb = if (lit) 1f + .04f * sin(t * (8f + age * .8f)) else 1f; val rr = r * throb; val hot = (age / 14f).coerceIn(0f, 1f)
    drawOval(Color.Black.copy(alpha = .25f), Offset(at.x - rr * .9f, at.y + rr * .75f), Size(rr * 1.8f, rr * .45f))
    if (lit) drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFF6A3A).copy(alpha = .35f * hot), Color.Transparent), at, rr * 2f), rr * 2f, at)
    drawCircle(SafeBrush.radialGradient(listOf(lerp(Color(0xFF4A4A5A), Color(0xFF8A2A2A), hot), Color(0xFF1A1A22)), at - Offset(rr * .35f, rr * .35f), rr * 1.3f), rr, at)
    drawOval(Color.White.copy(alpha = .45f), at - Offset(rr * .6f, rr * .7f), Size(rr * .5f, rr * .3f))
    // The cap and the fuse.
    rotate(25f, at) { drawRoundRect(Color(0xFF6A6A78), at - Offset(rr * .22f, rr * 1.12f), Size(rr * .44f, rr * .25f), CornerRadius(rr * .06f)) }
    val f = bombFuse(at, rr); drawPath(Path().apply { val a = at + Offset(rr * .4f, -rr * .95f); moveTo(a.x, a.y); quadraticTo(a.x + rr * .25f, a.y - rr * .05f, f.x, f.y) }, Color(0xFFC8A070), style = Stroke(rr * .1f, cap = StrokeCap.Round))
    if (lit) { val s = rr * (.22f + .08f * sin(t * 40f)); for (i in 0 until 8) { val a = i * PotatoPi / 4 + t * 7f; drawLine(if (i % 2 == 0) Color(0xFFFFE27A) else Color(0xFFFF8A3A), f, f + Offset(cos(a), sin(a)) * s, rr * .05f, StrokeCap.Round) }; drawCircle(Color.White, rr * .07f, f) }
    // Worried eyes that look about.
    val look = Offset(sin(t * 2.3f), cos(t * 1.7f)) * (rr * .05f)
    for (s in listOf(-1f, 1f)) { val e = at + Offset(s * rr * .3f, -rr * .05f); drawOval(Color.White, e - Offset(rr * .17f, rr * .21f), Size(rr * .34f, rr * .42f)); drawCircle(Color(0xFF1A1A22), rr * .1f, e + look)
        drawLine(Color.White, e + Offset(-s * rr * .2f, -rr * .34f), e + Offset(s * rr * .12f, -rr * (.26f + .04f * hot)), rr * .06f, StrokeCap.Round) }
    drawArc(Color.White, 200f, 140f, false, at + Offset(-rr * .18f, rr * .3f), Size(rr * .36f, rr * .2f), style = Stroke(rr * .06f, cap = StrokeCap.Round))
}

/** A round friend sitting at the blanket's edge, facing the middle: eyes on the bomb, hands out when holding it. */
private fun DrawScope.drawPotatoFriend(lay: PotatoLayout, seat: Int, bomb: Offset, t: Float, holding: Boolean, sooty: Boolean, bot: Boolean) {
    val r = lay.bodyR; val at = lay.friend(seat); val col = PotatoColours[seat]; val turn = lay.turn(seat)
    val skin = listOf(Color(0xFFF2C7A0), Color(0xFFC98B5E), Color(0xFF8A5A3A), Color(0xFFF0C8A8))[seat]
    val bob = if (holding) sin(t * 18f) * r * .03f else sin(t * 2f + seat) * r * .02f
    rotate(turn, at) {
        val c = at + Offset(0f, bob)
        drawOval(Color.Black.copy(alpha = .2f), Offset(c.x - r * 1.05f, c.y - r * .35f), Size(r * 2.1f, r * 1.1f))
        // Body seen from above and behind: shoulders in their colour, a head with a cap.
        drawOval(Brush.verticalGradient(listOf(col.lit(.15f), col.lit(-.2f)), c.y - r * .5f, c.y + r * .6f), Offset(c.x - r, c.y - r * .5f), Size(r * 2f, r * 1.1f))
        // Arms towards the middle; hands cupped when holding.
        val reach = if (holding) .95f else .55f
        for (s in listOf(-1f, 1f)) { val sh = c + Offset(s * r * .75f, -r * .2f); val hand = c + Offset(s * r * (if (holding) .5f else .8f), -r * (.2f + reach)); drawLine(col.lit(-.1f), sh, hand, r * .3f, StrokeCap.Round); drawCircle(skin, r * .18f, hand) }
        val head = c + Offset(0f, -r * .15f); val hr = r * .62f
        drawCircle(SafeBrush.radialGradient(listOf(skin.lit(.15f), skin, skin.lit(-.15f)), head - Offset(hr * .3f, hr * .4f), hr * 1.4f), hr, head)
        if (sooty) { drawCircle(Color(0xFF2A2A30).copy(alpha = .55f), hr, head); for (k in 0 until 7) { val a = k * PotatoPi / 6 + PotatoPi; drawLine(Color(0xFF3A3A40), head + Offset(cos(a), sin(a)) * hr * .9f, head + Offset(cos(a), sin(a)) * hr * 1.35f, r * .06f, StrokeCap.Round) } }
        else drawArc(col.lit(-.25f), 180f, 180f, true, head - Offset(hr * 1.02f, hr * 1.02f) + Offset(0f, hr * .25f), Size(hr * 2.04f, hr * 1.6f))
    }
    // Eyes are drawn unturned so they can look straight at the bomb.
    val head = at + Offset(0f, bob) + rotOffset(Offset(0f, -r * .15f), turn); val hr = r * .62f
    val towards = (bomb - head).let { v -> val l = v.getDistance().coerceAtLeast(1f); Offset(v.x / l, v.y / l) }
    val faceDir = rotOffset(Offset(0f, -1f), turn); val side = Offset(-faceDir.y, faceDir.x)
    for (s in listOf(-1f, 1f)) { val e = head + faceDir * (hr * .45f) + side * (s * hr * .38f); val big = if (holding || sooty) .26f else .2f
        drawCircle(Color.White, hr * big, e); drawCircle(Color(0xFF241A16), hr * .11f, e + towards * (hr * .08f)) }
    if (holding) { val m = head + faceDir * (hr * .82f); drawCircle(Color(0xFF7A2A20), hr * .12f, m); val sw = head + side * (hr * .9f) - faceDir * (hr * .1f) + faceDir * ((t * 2f) % 1f) * hr * -.3f; drawCircle(Color(0xFFBFE6FF), hr * .1f, sw) }
}

private fun rotOffset(v: Offset, deg: Float): Offset { val a = deg * PotatoPi / 180f; return Offset(v.x * cos(a) - v.y * sin(a), v.x * sin(a) + v.y * cos(a)) }

// ==================== HOW TO PLAY AND COVER ====================

private fun DrawScope.potatoMoment(t: Float, ink: TextMeasurer, seats: Int, stage: PotatoStage, setUp: (PotatoScene) -> Unit) {
    val c = PotatoScene(); c.clock = t; setUp(c); val lay = PotatoLayout(size, seats); drawPotatoBlanket(lay, Look.dark); drawPotatoPlay(lay, c, PotatoState(1, two = true, seats = seats), stage, true, ink)
}

internal val PotatoGuide = listOf(
    GuidePage("Throw it on", "When the fizzing bomb lands in your hands, tap your pad to throw it to the next friend.", 2.6f) { t, ink ->
        potatoMoment(t, ink, 2, PotatoStage.LIVE) { c -> c.lit = 0f; c.holder = 0; if (t > 1f) { c.flying = true; c.from = 0; c.to = 1; c.flyAt = 1f; if (t > 1f + Potato.FLIGHT) { c.flying = false; c.holder = 1 } } }
        drawFinger(PotatoLayout(size, 2).pad(0).center, size.height * .09f, 1f, t in .9f..1.1f)
    },
    GuidePage("Left or right", "With three or four friends, tap the left or right half of your pad to choose who gets it.", 2.6f) { t, ink ->
        potatoMoment(t, ink, 4, PotatoStage.LIVE) { c -> c.lit = 0f; c.holder = 0; if (t > 1f) { c.flying = true; c.from = 0; c.to = 1; c.flyAt = 1f; if (t > 1f + Potato.FLIGHT) { c.flying = false; c.holder = 1 } } }
    },
    GuidePage("The fuse is hidden", "Nobody knows when it goes. When it goes off, everyone else scores a point.", 3f) { t, ink ->
        potatoMoment(t, ink, 3, if (t < 1.2f) PotatoStage.LIVE else PotatoStage.BOOM) { c -> c.lit = 0f; c.holder = 2; c.boomAt = 1.2f; c.blown = 2; c.sooty[2] = 1; if (t >= 1.2f) { val rng = Random(2); repeat(90) { val a = rng.nextFloat() * 2 * PotatoPi; val sp = .4f + rng.nextFloat() * 1.3f; c.motes.add(.8f, 0f, cos(a) * sp, sin(a) * sp - .3f, .01f, 1.6f, PotatoColours[it % 4], pull = .9f, kind = 2, spin = 300f) }; c.motes.step(t - 1.2f) }; c.shout = "Boom!"; c.shoutAt = 1.2f; c.shoutColour = Color(0xFFFFD23F) }
    },
    GuidePage("Five rounds", "After five rounds the most points wins. Play friends on one phone, or the computer pals.", 2.4f) { t, ink ->
        potatoMoment(t, ink, 4, PotatoStage.READY) { }
    }
)

internal fun DrawScope.drawPotatoCover() {
    val h = min(size.width, size.height) * .9f; val c = center
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFF9ADB6E), Color(0xFF5FA845)), c, h * .55f), h * .5f, c)
    clipPath(Path().apply { addOval(Rect(c, h * .5f)) }) {
        val step = h / 7f; rotate(-8f, c) { for (i in -4..4) for (j in -4..4) if ((i + j) % 2 == 0) drawRect(Color(0xFFE0453A).copy(alpha = .5f), Offset(c.x + i * step, c.y + j * step), Size(step, step)) }
        val rng = Random(3); for (i in 0 until 40) { val a = rng.nextFloat() * 2 * PotatoPi; val d = h * (.2f + rng.nextFloat() * .25f); rotate(rng.nextFloat() * 360f, c + Offset(cos(a), sin(a)) * d) { drawRect(PotatoColours[i % 4], c + Offset(cos(a), sin(a)) * d - Offset(h * .012f, h * .006f), Size(h * .024f, h * .012f)) } }
        drawPotatoBomb(c + Offset(0f, h * .04f), h * .22f, .3f, 8f, true)
    }
    drawCircle(Color.White.copy(alpha = .85f), h * .5f, c, style = Stroke(h * .022f))
}
