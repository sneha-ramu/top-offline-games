package com.topgames.ui.games

import com.topgames.ui.SafeBrush
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private const val SlapPi = PI.toFloat()
private val SlapBlue = Color(0xFF2F6FE0)
private val SlapRed = Color(0xFFE0453A)
private val SlapSkin = listOf(Color(0xFFF2C7A0), Color(0xFFA8714B))

/** The hands meet in the middle; each player's end of the table is their pad. Upright on a phone, lying with blue on the left. */
private class SlapLayout(size: Size) {
    val lying = size.width > size.height * 1.1f
    // The hands live in the middle, between the two ends, so the pads stay clear.
    val u = if (lying) min(size.width / 4.6f, size.height / 2.6f) else min(size.width / 2.6f, size.height / 4.6f)
    val c = Offset(size.width / 2, size.height / 2)
    fun at(x: Float, y: Float) = if (lying) Offset(c.x - y * u, c.y + x * u) else Offset(c.x + x * u, c.y + y * u)
    /** Degrees: turn a drawing made pointing up so it points along world -y as player [who] sees it. */
    fun facing(who: Int) = if (who == 0) (if (lying) 90f else 0f) else (if (lying) -90f else 180f)
    val world get() = if (lying) 90f else 0f
    /** Player [who]'s end of the table. */
    fun end(who: Int, size: Size): Rect {
        val k = .27f
        return if (lying) (if (who == 0) Rect(0f, 0f, size.width * k, size.height) else Rect(size.width * (1 - k), 0f, size.width, size.height))
        else (if (who == 0) Rect(0f, size.height * (1 - k), size.width, size.height) else Rect(0f, 0f, size.width, size.height * k))
    }
    /** The fake pad is the first third of the end, from that player's left. */
    fun fake(who: Int, size: Size): Rect { val e = end(who, size)
        return if (lying) (if (who == 0) Rect(e.left, e.top, e.right, e.top + e.height * .36f) else Rect(e.left, e.bottom - e.height * .36f, e.right, e.bottom))
        else (if (who == 0) Rect(e.left, e.top, e.left + e.width * .36f, e.bottom) else Rect(e.right - e.width * .36f, e.top, e.right, e.bottom)) }
    fun slap(who: Int, size: Size): Rect { val e = end(who, size); val f = fake(who, size)
        return if (lying) (if (who == 0) Rect(e.left, f.bottom, e.right, e.bottom) else Rect(e.left, e.top, e.right, f.top))
        else (if (who == 0) Rect(f.right, e.top, e.right, e.bottom) else Rect(e.left, e.top, f.left, e.bottom)) }
    fun side(p: Offset) = if (lying) (if (p.x < c.x) 0 else 1) else (if (p.y > c.y) 0 else 1)
}

private class SlapScene(val reduced: Boolean = false) {
    var clock = 0f; var move: SlapMove? = null; var liftAt: Float? = null; var resting = false; var lift = 1f; var decided = false
    var plan = -1f; var planKind = SlapKind.SLAP; var fakes = 0; var restAt = 0f; var botLift: Float? = null
    var resultAt = -9f; var result: SlapOutcome? = null; var note = ""; var noteAt = -9f; var shout = ""; var shoutAt = -9f; var shoutColour = Color.White
    var hitAt = -9f; var shake = 0f; val motes = Motes(120); var press = FloatArray(4); var cool = 0f
}

@Composable
internal fun SlapGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { SlapClub(game, state, store, endless) }
}

@Composable
private fun SlapClub(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<DuoSave<SlapState>>(store, game.id, session) { d -> d.solo == null || d.solo.endless == endless && (endless || d.solo.level == level) && d.solo.winner < 0 }
    var solo by remember(session) { mutableStateOf(saved?.solo ?: SlapState(level, endless, seed = Random.nextInt(1, 1_000_000))) }
    var duo by remember(session) { mutableStateOf(saved?.duo ?: SlapState(1, true, true, seed = Random.nextInt(1, 1_000_000))) }
    var two by remember(session) { mutableStateOf(saved?.two ?: false) }; var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { DuoSave(solo, duo, two) }
    val header = BotSkillLevel.fromId(state.config.botSkillId).ordinal
    key(two) {
        SlapTable(game, store, state.config.reduceMotion, if (two) duo else solo, { if (two) duo = it else solo = it }, header, two, endless, finished, state.dailyModeActive, onTwo = { if (it != two) { store.playTap(); two = it } }) { s ->
            if (two || endless) { val n = Slap.next(s); if (!two) store.updateVaultBestScore(game, n.won * 100); if (two) duo = n else solo = n }
            else { finished = true; if (s.winner == 0) store.recordVaultWin(game, 100 + level * 12 + (Slap.WINS - s.theirs) * 20, "Quickest hands in town!", Slap.stars(s)) else store.recordVaultLoss(game, "Slapped silly", "Lift the moment the hands move, but stay still for a fake: a fake stops short") }
        }
    }
}

@Composable
private fun SlapTable(game: VaultGame, store: TopGamesStore, reduced: Boolean, now: SlapState, set: (SlapState) -> Unit, header: Int, two: Boolean, endless: Boolean, finished: Boolean, daily: Boolean, onTwo: (Boolean) -> Unit, onEnd: (SlapState) -> Unit) {
    val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer()
    val scene = remember { SlapScene(reduced) }; val clock = remember { SportClock(1f / 120f) }
    val latest by rememberUpdatedState(now); var over by remember { mutableStateOf(false) }; var cheer by remember { mutableStateOf<String?>(null) }
    val strength = now.level + if (endless) now.won else 0
    val travel = if (two) Slap.TRAVEL else if (now.slapper == 1) Slap.botTravel(strength, header) else Slap.TRAVEL
    val dodgeBot = remember(strength, header) { SlapDodgeBot(Slap.botReact(strength, header), Slap.botFlinch(strength, header), Random.nextInt()) }
    val strikeBot = remember(strength, header) { SlapStrikeBot(Random.nextInt(), Slap.skill(strength)) }
    LaunchedEffect(Unit) { if (now.winner >= 0) { delay(300); onEnd(now) } }
    fun human(who: Int) = two || who == 0
    fun name(who: Int) = if (two) (if (who == 0) "Blue" else "Red") else if (who == 0) "You" else "The computer"
    fun shout(t: String, col: Color) { scene.shout = t; scene.shoutAt = scene.clock; scene.shoutColour = col }

    fun begin(kind: SlapKind) {
        val c = scene; if (c.move != null || !c.resting || over || finished || c.cool > 0f) return
        c.move = SlapMove(kind, c.clock, travel); c.liftAt = null; c.decided = false; c.plan = -1f
        if (kind == SlapKind.FAKE) { c.fakes++; store.playClip("slap_twitch.wav", 0, .55f) } else store.playClip("slap_whoosh.wav", 2, .45f)
        c.botLift = if (!human(1 - latest.slapper)) dodgeBot.liftFor(c.move!!) else null
    }

    fun decide(out: SlapOutcome) {
        val c = scene; val m = c.move ?: return; if (c.decided) return; c.decided = true; c.result = out; c.resultAt = c.clock
        val s = Slap.score(latest, out); val slapper = latest.slapper; val dodger = 1 - slapper; val took = c.liftAt?.let { it - m.start }
        fun secs(t: Float) = "${(t * 100).roundToInt() / 100f}".let { if (it.length < 4) it + "0" else it }
        when (out) {
            SlapOutcome.HIT -> { c.hitAt = m.start + m.travel; if (!c.reduced) c.shake = 1f; store.playClip("slap_hit.wav", 0, .85f); shout("Slap!", Color(0xFFFF9A7A))
                c.note = if (took != null) "Too slow: ${secs(took)} s" else "${name(dodger)} stayed still"; if (human(dodger) || human(slapper)) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                val at = c.motes.rng; if (!c.reduced) repeat(14) { val a = at.nextFloat() * 2 * SlapPi; val sp = .6f + at.nextFloat(); c.motes.add(.36f * (if (it % 2 == 0) 1 else -1), 0f, cos(a) * sp, sin(a) * sp, .025f + at.nextFloat() * .02f, .45f, if (it % 3 == 0) Color.White else Color(0xFFFFD23F), grow = -.03f) } }
            SlapOutcome.DODGE -> { store.playClip("crowd_ooh.wav", gain = .35f); shout("Missed!", Color(0xFF9AD7FF)); c.note = "${name(dodger)} dodged in ${secs(took ?: 0f)} s" }
            SlapOutcome.FLINCH -> { store.playClip("crowd_ooh.wav", gain = .45f); store.playClip("slap_twitch.wav", -3, .4f); shout("Flinch!", Color(0xFFFFE27A)); c.note = "It was a fake: point to ${name(slapper).lowercase().let { if (two) name(slapper) else it }}" }
            SlapOutcome.CALM -> { c.note = "Steady hands"; store.playClip("slap_twitch.wav", -5, .25f) }
        }
        c.noteAt = c.clock
        if (out == SlapOutcome.DODGE) store.playClip("slap_whoosh.wav", -2, .5f)
        if (s != latest) set(s)
        if (s.winner >= 0) { over = true
            // Confetti from the middle of the table for the match.
            val r = c.motes.rng; if (!c.reduced) repeat(70) { val a = r.nextFloat() * 2 * SlapPi; val sp = .5f + r.nextFloat() * 1.4f; c.motes.add(0f, 0f, cos(a) * sp, sin(a) * sp - .6f, .02f + r.nextFloat() * .015f, 1.3f + r.nextFloat() * .5f, listOf(SlapBlue, SlapRed, Color(0xFFFFD23F), Color(0xFF7CE38B), Color.White)[it % 5], pull = 1.2f, kind = 2, spin = 300f) } }
    }

    SportLoop(clock, !finished) { dt ->
        val c = scene; c.clock += dt; c.motes.step(dt); c.shake = max(0f, c.shake - dt * 4f); c.cool = max(0f, c.cool - dt)
        for (i in c.press.indices) c.press[i] = max(0f, c.press[i] - dt * 5f)
        c.lift += ((if (c.resting) 0f else 1f) - c.lift) * min(1f, dt * 22f)
        val s = latest; val dodger = 1 - s.slapper
        // The computer dodger rests its hands again soon after a move.
        if (!human(dodger) && !c.resting && c.move == null && c.clock - c.resultAt > .75f && !over) { c.resting = true; c.restAt = c.clock }
        val m = c.move
        if (m != null) {
            val bl = c.botLift; if (bl != null && c.clock >= bl && c.resting) { c.resting = false; c.liftAt = bl }
            val lift = c.liftAt
            if (!c.decided) when (m.kind) {
                SlapKind.SLAP -> if (c.clock >= m.start + m.travel) decide(m.judge(lift))
                SlapKind.FAKE -> if (lift != null && m.judge(lift) == SlapOutcome.FLINCH) decide(SlapOutcome.FLINCH) else if (c.clock >= m.start + Slap.FLINCH) decide(SlapOutcome.CALM)
            }
            if (c.clock >= max(m.over, c.resultAt + .55f) && c.decided) {
                c.move = null; c.cool = .25f
                val r = c.result; if (r != SlapOutcome.CALM) c.fakes = 0
                if (r == SlapOutcome.DODGE || r == SlapOutcome.HIT || r == SlapOutcome.FLINCH) { if (human(dodger)) { /* a human lifts and rests again by hand */ } else c.resting = false }
                if (over) {
                    // Solo levels use the shared result celebration. Do not leave a second
                    // winner message frozen underneath it when the game clock stops.
                    val winner = latest.winner
                    if (two || endless) {
                        if (winner == 0 || two) store.playEffect(FoleyEffect.SUGAR_WIN)
                        else store.playClip("crowd_ooh.wav", gain = .4f)
                        val title = if (two) "${name(winner)} wins!" else if (winner == 0) "You win!" else "Computer wins"
                        shout(title, if (winner == 0) SlapBlue.lit(.5f) else SlapRed.lit(.45f))
                    } else {
                        if (winner == 1) store.playClip("crowd_ooh.wav", gain = .4f)
                        c.shout = ""
                        c.note = ""
                    }
                }
            }
        } else if (!over) {
            // The computer slapper waits a moment once the hands rest, maybe fakes, then slaps.
            if (!human(s.slapper) && c.resting) {
                if (c.plan < 0f) { val (w, k) = strikeBot.plan(c.fakes); c.plan = c.clock + w; c.planKind = k }
                if (c.clock >= c.plan) begin(c.planKind)
            } else if (!c.resting) c.plan = -1f
        }
    }
    LaunchedEffect(over) {
        if (!over) return@LaunchedEffect
        delay(1900); val fin = latest
        if (two || endless) { cheer = if (two) "${name(fin.winner)} wins!" else if (fin.winner == 0) "You win the match!" else "The computer wins"; delay(1500); cheer = null; onEnd(fin); scene.resting = false; scene.result = null; over = false }
        else onEnd(fin)
    }

    SportTable(
        top = { m, _ ->
            // The lit side is the slapper; the title says so in words, so the names stay whole on a small phone.
            val slapperName = if (two) (if (now.slapper == 0) "Blue" else "Red") else if (now.slapper == 0) "You" else "Computer"
            DuoCard(m, "First to ${Slap.WINS} · $slapperName ${if (slapperName == "You") "slap" else "slaps"}",
                Side(if (two) "Blue" else "You", "${now.mine}", now.slapper == 0, SlapBlue) { if (two || endless) PartyWins(now.won) },
                Side(if (two) "Red" else "Computer", "${now.theirs}", now.slapper == 1, SlapRed) { if (two || endless) PartyWins(now.lost) })
        },
        tools = { m, wide -> DuoTools(m, wide, two, { if (!over && scene.move == null) onTwo(it) }, if (daily || two) null else { mm -> EndlessTool(mm, store, game.id, endless, !finished && !over) }) }, slim = .56f, broad = 1.75f
    ) { _ ->
        Box(Modifier.fillMaxSize()) {
            val dark = Look.dark
            Spacer(Modifier.fillMaxSize().drawWithCache { val lay = SlapLayout(size); val pic = bake(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1)) { drawSlapTable(lay, dark) }; onDrawBehind { drawImage(pic) } })
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Hand slap table. ${if (two) (if (now.slapper == 0) "Blue slaps" else "Red slaps") else if (now.slapper == 0) "Tap Slap or Fake" else "Hold, then lift to dodge"}. Score ${now.mine} to ${now.theirs}" }
                .arcadeKeys { key, down ->
                    // On a computer: S slaps, F fakes, and holding the space bar rests your hands.
                    val c = scene; val me = 0
                    when (key) {
                        Key.S, Key.Enter -> { if (down && latest.slapper == me) begin(SlapKind.SLAP); true }
                        Key.F -> { if (down && latest.slapper == me) begin(SlapKind.FAKE); true }
                        Key.Spacebar -> { if (latest.slapper != me) { if (down && c.move == null && !over) { c.resting = true; c.restAt = c.clock } else if (!down && c.resting) { c.resting = false; if (c.move != null && c.liftAt == null) c.liftAt = c.clock } } else if (down) begin(SlapKind.SLAP); true }
                        else -> false
                    }
                }
                .pointerInput(two) {
                    awaitPointerEventScope {
                        val owner = HashMap<PointerId, Int>()
                        while (true) {
                            val e = awaitPointerEvent(); val sz = Size(size.width.toFloat(), size.height.toFloat()); val lay = SlapLayout(sz)
                            for (ch in e.changes) {
                                val c = scene
                                if (ch.pressed && !ch.previousPressed) {
                                    val who = if (two) lay.side(ch.position) else 0; ch.consume()
                                    if (over || finished) continue
                                    if (latest.slapper == who) {
                                        val fake = lay.fake(who, sz).contains(ch.position)
                                        c.press[who * 2 + if (fake) 1 else 0] = 1f; begin(if (fake) SlapKind.FAKE else SlapKind.SLAP); if (human(who)) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    } else if (owner.values.none { it == who } && c.move == null) { owner[ch.id] = who; c.resting = true; c.restAt = c.clock; store.playClip("slap_twitch.wav", 4, .18f) }
                                    continue
                                }
                                val who = owner[ch.id] ?: continue
                                if (!ch.pressed) { owner.remove(ch.id); if (c.resting && latest.slapper != who) { c.resting = false; if (c.move != null && c.liftAt == null) c.liftAt = c.clock } }
                                ch.consume()
                            }
                        }
                    }
                }) {
                clock.frame; val lay = SlapLayout(size)
                drawSlapPlay(lay, scene, now, two, ink)
            }
            Cheer(cheer)
        }
    }
}

// ==================== DRAWING ====================

/** A retro diner counter: speckled mint top with a chrome rim, a milkshake and a napkin box at the corners. */
private fun DrawScope.drawSlapTable(lay: SlapLayout, dark: Boolean) {
    val board = Rect(0f, 0f, size.width, size.height); val rad = CornerRadius(26.dp.toPx())
    val top = if (dark) listOf(Color(0xFF2F5B5A), Color(0xFF1C3A3B)) else listOf(Color(0xFFBFEDE3), Color(0xFF8FD3C6))
    drawRoundRect(Color.Black.copy(alpha = .25f), Offset(0f, 6.dp.toPx()), size, rad)
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFFF4F6FA), Color(0xFF8C96A6), Color(0xFFE6EAF0), Color(0xFF7A8494)), Offset.Zero, Offset(size.width, size.height)), Offset.Zero, size, rad)
    val m = 7.dp.toPx(); val inner = Rect(m, m, size.width - m, size.height - m)
    clipPath(Path().apply { addRoundRect(RoundRect(inner, CornerRadius(rad.x - m))) }) {
        drawRect(SafeBrush.radialGradient(top, lay.c, max(size.width, size.height) * .7f), inner.topLeft, inner.size)
        // Formica boomerangs and speckles.
        for (i in 0 until 90) { val p = Offset(size.width * scatter(i, 41), size.height * scatter(i, 42)); val col = listOf(Color(0xFFE86A6A), Color(0xFF3E6FA8), Color(0xFFFFFFFF), Color(0xFF2D2D2D))[i % 4]
            if (i % 9 == 0) rotate(scatter(i, 43) * 360f, p) { drawArc(col.copy(alpha = .35f), 200f, 140f, false, p - Offset(8.dp.toPx(), 4.dp.toPx()), Size(16.dp.toPx(), 8.dp.toPx()), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round)) }
            else drawCircle(col.copy(alpha = .28f), (1f + 1.6f * scatter(i, 44)) * density, p) }
        drawRect(SafeBrush.radialGradient(listOf(Color(0xFFFFF2CC).copy(alpha = if (dark) .28f else .2f), Color.Transparent), lay.c, lay.u * 1.6f), size = size)
        // The glossy top catches a long streak of the diner's light, and the edges fall into a soft shade.
        rotate(-28f, lay.c) { val d = max(size.width, size.height); drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = if (dark) .06f else .16f), Color.Transparent), lay.c.x - d * .25f, lay.c.x - d * .05f), Offset(lay.c.x - d * .25f, lay.c.y - d), Size(d * .2f, d * 2f))
            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = if (dark) .04f else .1f), Color.Transparent), lay.c.x + d * .02f, lay.c.x + d * .1f), Offset(lay.c.x + d * .02f, lay.c.y - d), Size(d * .08f, d * 2f)) }
        drawRect(SafeBrush.radialGradient(.6f to Color.Transparent, 1f to Color(0xFF0A2A2A).copy(alpha = if (dark) .4f else .16f), center = lay.c, radius = max(size.width, size.height) * .72f), size = size)
        // Each player's end: a soft mat in their colour.
        for (who in 0..1) { val e = lay.end(who, size); val col = if (who == 0) SlapBlue else SlapRed
            drawRect(Brush.linearGradient(listOf(col.copy(alpha = 0f), col.copy(alpha = .16f)), if (lay.lying) Offset(if (who == 0) e.right else e.left, 0f) else Offset(0f, if (who == 0) e.top else e.bottom), if (lay.lying) Offset(if (who == 0) e.left else e.right, 0f) else Offset(0f, if (who == 0) e.bottom else e.top)), e.topLeft, e.size) }
        // A milkshake and a napkin box sit out of the way at two corners.
        val shake = if (lay.lying) Offset(size.width * .5f, size.height * .1f) else Offset(size.width * .1f, size.height * .5f); val r = lay.u * .13f
        drawCircle(Color.Black.copy(alpha = .2f), r * 1.1f, shake + Offset(r * .3f, r * .4f)); drawCircle(SafeBrush.radialGradient(listOf(Color.White, Color(0xFFDDE6EE)), shake, r), r, shake)
        drawCircle(Color(0xFFF5A6C0), r * .8f, shake); drawCircle(Color.White, r * .5f, shake - Offset(r * .1f, r * .1f)); drawCircle(Color(0xFFD8323C), r * .2f, shake - Offset(r * .15f, r * .2f))
        drawLine(Color(0xFFE8473F), shake, shake + Offset(r * 1.2f, -r * 1.1f), r * .16f, StrokeCap.Round)
        val box = if (lay.lying) Offset(size.width * .5f, size.height * .9f) else Offset(size.width * .9f, size.height * .5f); val bw = lay.u * .16f
        drawRoundRect(Color.Black.copy(alpha = .2f), box - Offset(bw * .9f, bw * .5f), Size(bw * 2f, bw * 1.3f), CornerRadius(bw * .2f))
        drawRoundRect(Brush.linearGradient(listOf(Color(0xFFF2F4F8), Color(0xFF9AA4B4)), box - Offset(bw, bw * .6f), box + Offset(bw, bw * .6f)), box - Offset(bw, bw * .6f), Size(bw * 2f, bw * 1.2f), CornerRadius(bw * .2f))
        drawRect(Color.White, box - Offset(bw * .6f, bw * .7f), Size(bw * 1.2f, bw * .25f))
    }
}

/** Pads, hands, the flash of a slap and the words: every frame. */
private fun DrawScope.drawSlapPlay(lay: SlapLayout, c: SlapScene, s: SlapState, two: Boolean, ink: TextMeasurer) {
    val u = lay.u; val m = c.move
    // A dodge changes the next turn at judgement. Keep the moving hands on the correct
    // player until their follow-through finishes, then present the new controls.
    val slapper = if (m != null && c.decided && c.result == SlapOutcome.DODGE) 1 - s.slapper else s.slapper
    val dodger = 1 - slapper; val t = c.clock
    val shakeOff = if (c.shake > 0f) Offset(sin(t * 90f) * c.shake * 5.dp.toPx(), cos(t * 77f) * c.shake * 3.dp.toPx()) else Offset.Zero
    clipRect(0f, 0f, size.width, size.height) { withTransform({ translate(shakeOff.x, shakeOff.y) }) {
        val reach = m?.reach(t) ?: 0f
        val slapOnTop = reach > .5f
        if (!slapOnTop) { drawSlapPair(lay, c, slapper, true, reach); drawSlapPair(lay, c, dodger, false, reach) } else { drawSlapPair(lay, c, dodger, false, reach); drawSlapPair(lay, c, slapper, true, reach) }
        // The slap's flash and stars.
        val k = t - c.hitAt
        if (!c.reduced && k in 0f..0.5f) for (x in listOf(-.36f, .36f)) { val p = lay.at(x, 0f); val e = k / .5f
            drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFE6A0).copy(alpha = .8f * (1f - e)), Color(0xFFFF7A4A).copy(alpha = .35f * (1f - e)), Color.Transparent), p, u * .7f), u * .7f, p)
            drawCircle(Color.White.copy(alpha = .75f * (1f - e)), u * (.25f + .7f * (1f - (1f - e) * (1f - e))), p, style = Stroke(u * .04f * (1f - e) + 1f)) }
        if (!c.reduced && k in 0f..0.35f) for (x in listOf(-.36f, .36f)) { val p = lay.at(x, 0f); val r = u * (.2f + k * 1.2f)
            val star = Path(); for (i in 0 until 16) { val a = i * SlapPi / 8 + k; val rr = if (i % 2 == 0) r else r * .5f; val q = p + Offset(cos(a) * rr, sin(a) * rr); if (i == 0) star.moveTo(q.x, q.y) else star.lineTo(q.x, q.y) }; star.close()
            drawPath(star, Color(0xFFFFE27A).copy(alpha = (1f - k / .35f) * .85f)); drawPath(star, Color.White.copy(alpha = 1f - k / .35f), style = Stroke(2.dp.toPx())) }
        c.motes.each { mo -> val p = lay.at(mo.x, mo.y)
            if (mo.kind == 2) rotate(mo.turn, p) { drawRect(mo.color.copy(alpha = (1f - mo.k * mo.k)), p - Offset(mo.r * u, mo.r * u * .5f), Size(mo.r * u * 2f, mo.r * u)) }
            else drawCircle(mo.color.copy(alpha = 1f - mo.k), mo.r * u, p) }
    } }
    // The pads at each end, over the sleeves: the arms run back under them to the players.
    for (who in 0..1) { if (!two && who == 1) continue
        // Alone on a phone lying down, the player holds it upright: the words on the pads stay upright too.
        val turn = if (lay.lying && !two) 0f else lay.facing(who); val col = if (who == 0) SlapBlue else SlapRed
        if (slapper == who) {
            val ready = m == null && c.resting && c.cool <= 0f
            drawPartyPad(lay.slap(who, size), col, ink, "Slap!", if (ready) "tap now" else "wait", turn, c.press[who * 2], if (ready && !c.reduced) .5f + .5f * sin(t * 5f) else 0f, dim = !ready)
            drawPartyPad(lay.fake(who, size), Color(0xFF8A6BD6), ink, "Fake", "", turn, c.press[who * 2 + 1], dim = !ready)
        } else drawPartyPad(lay.end(who, size), col, ink, if (c.resting) "Resting" else "Hold here", if (c.resting) "lift to dodge" else "to rest your hands", turn, if (c.resting) 1f else 0f, if (c.resting || c.reduced) 0f else .5f + .5f * sin(t * 4f), dim = false)
    }
    if (!two) drawSlapCaption(ink, if (slapper == 1) "Lift to dodge" else if (m == null && c.resting && c.cool <= 0f) "Your turn" else "Get ready", lay.end(1, size).center, lay)
    val big = min(size.width, size.height) * .14f
    drawShout(ink, c.shout, t - c.shoutAt, lay.c - Offset(0f, if (lay.lying) 0f else u * .02f), big, c.shoutColour, 1.3f)
    val nk = t - c.noteAt
    if (nk in 0f..2.2f) { val a = 1f - glide(nk, 1.8f, 2.2f); val at = lay.at(0f, .78f * if (two) 0f else 1f).let { if (two) lay.c + Offset(0f, big * .9f) else it }
        drawSlapCaption(ink, c.note, at, lay, a) }
}

private fun DrawScope.drawSlapCaption(ink: TextMeasurer, text: String, at: Offset, lay: SlapLayout, a: Float = 1f) {
    val w = min(size.width * .8f, (text.length * 8.5f + 30f) * density); val h = 28.dp.toPx(); val m = 8.dp.toPx()
    // Kept whole inside the board, even when it belongs to a narrow end of a phone lying down.
    val at = Offset(at.x.coerceIn(w / 2 + m, (size.width - w / 2 - m).coerceAtLeast(w / 2 + m)), at.y)
    drawRoundRect(Color(0xFF1B1430).copy(alpha = .6f * a), at - Offset(w / 2, h / 2), Size(w, h), CornerRadius(h / 2))
    drawRoundRect(Color.White.copy(alpha = .22f * a), at - Offset(w / 2, h / 2), Size(w, h), CornerRadius(h / 2), style = Stroke(1.dp.toPx()))
    boardWords(ink, text, at, 14f, Color.White.copy(alpha = a))
}

/** Both hands of one player, at rest, slapping (reach 0..1) or lifted. */
private fun DrawScope.drawSlapPair(lay: SlapLayout, c: SlapScene, who: Int, slapping: Boolean, reach: Float) {
    val u = lay.u; val dir = if (who == 0) 1f else -1f
    for (side in listOf(-1f, 1f)) {
        val x = .36f * side * dir
        if (slapping) {
            // Palms up under the other hands; on a slap they rise, flip over and come down on top.
            val arc = sin(SlapPi * reach.coerceIn(0f, 1f)); val y = dir * (.56f - .36f * reach)
            val flip = cos(SlapPi * reach.coerceIn(0f, 1f))
            // Speed lines stream back along both sides of a hand on its way.
            if (arc > .15f) { val hx = x + side * dir * .1f * arc; for (j in listOf(-1f, 1f)) for (q in 0..1) { val lx = hx + j * (.24f + .05f * q); drawLine(Color.White.copy(alpha = .6f * arc * (1f - .35f * q)), lay.at(lx, y - dir * (.35f - .1f * q)), lay.at(lx, y + dir * (.05f + .3f * arc)), u * (.022f - .006f * q), StrokeCap.Round) } }
            drawSlapHand(lay, lay.at(x + side * dir * .1f * arc, y), who, side, 1f + .32f * arc, if (flip >= 0f) 1f else 0f, max(.12f, abs(flip)), arc)
        } else {
            val l = c.lift; val y = dir * (.44f + .36f * l); val mark = (1f - (c.clock - c.hitAt) / 2.5f).coerceIn(0f, 1f) * if (c.hitAt > 0f) 1f else 0f
            // A quick whoosh as the hands snap back out of the way.
            val lt = c.clock - (c.liftAt ?: -9f); if (lt in 0f..0.3f) { val e = lt / .3f; for (j in listOf(-1f, 1f)) drawLine(Color.White.copy(alpha = .7f * (1f - e)), lay.at(x + j * .23f, y - dir * (.1f + .25f * (1f - e))), lay.at(x + j * .23f, y - dir * (.55f + .1f * e)), u * .02f, StrokeCap.Round) }
            drawSlapHand(lay, lay.at(x, y), who, side, 1f + .22f * l, 0f, 1f, l * .8f, mark)
        }
    }
}

/**
 * One hand seen from above, wrist at [wrist], fingers towards the middle. [palm] 1 shows the palm, 0 the back.
 * [squash] narrows it across while it turns over; [lift] raises it off the table; [mark] a red slap mark on its back.
 */
private fun DrawScope.drawSlapHand(lay: SlapLayout, wrist: Offset, who: Int, side: Float, scale: Float, palm: Float, squash: Float, lift: Float, mark: Float = 0f) {
    val u = lay.u * scale; val skin = SlapSkin[who]; val team = if (who == 0) SlapBlue else SlapRed
    val shadow = Offset(u * (.05f + .18f * lift), u * (.08f + .25f * lift))
    // The forearm rolls with a dodge, the wrist flexes into the strike.
    val pronation = side * (5.5f * lift + 3f * (1f - squash))
    withTransform({ rotate(lay.facing(who) + pronation, wrist); translate(wrist.x, wrist.y) }) {
        val o = Offset.Zero
        // A short wrist keeps skin and cuff joined as the palm turns edge-on.
        drawRoundRect(skin.lit(-.08f), Offset(-u * .11f, -u * .15f), Size(u * .22f, u * .28f), CornerRadius(u * .06f))
        // Sleeve running back to the player's edge: a soft round tube with a few creases and a crisp cuff.
        val sx = -u * .21f; val sl = Size(u * .42f, u * 1.62f)
        drawRoundRect(Color.Black.copy(alpha = .2f), Offset(sx, u * .02f) + shadow, sl, CornerRadius(u * .1f))
        drawRoundRect(Brush.horizontalGradient(listOf(team.lit(-.45f), team.lit(-.08f), team.lit(.22f), team.lit(.02f), team.lit(-.42f)), sx, sx + sl.width), Offset(sx, u * .04f), sl, CornerRadius(u * .1f))
        if (who == 0) for (i in 0 until 5) drawLine(Color.White.copy(alpha = .55f), Offset(sx + u * .015f, u * (.3f + i * .26f)), Offset(sx + sl.width - u * .015f, u * (.3f + i * .26f)), u * .045f)
        else for (i in 0 until 8) drawCircle(Color(0xFFFFE27A).copy(alpha = .9f), u * .032f, Offset(u * (-.13f + .26f * scatter(i, 3)), u * (.25f + .17f * i)))
        for (i in 0 until 3) drawArc(team.lit(-.55f).copy(alpha = .35f), 200f, 140f, false, Offset(-u * .17f, u * (.34f + i * .4f)), Size(u * .34f, u * .12f), style = Stroke(u * .014f, cap = StrokeCap.Round))
        drawLine(Color.White.copy(alpha = .2f), Offset(u * .05f, u * .22f), Offset(u * .05f, u * 1.6f), u * .035f, StrokeCap.Round)
        drawRoundRect(Color.Black.copy(alpha = .15f), Offset(-u * .225f, u * .05f), Size(u * .45f, u * .13f), CornerRadius(u * .05f))
        drawRoundRect(Brush.verticalGradient(listOf(Color.White, Color(0xFFD6DCE6)), u * .01f, u * .14f), Offset(-u * .225f, u * .01f), Size(u * .45f, u * .13f), CornerRadius(u * .05f))
        drawCircle(team.lit(-.15f), u * .022f, Offset(u * .13f, u * .075f)); drawCircle(Color.White.copy(alpha = .6f), u * .008f, Offset(u * .125f, u * .07f))
        withTransform({ scale(squash * side * (if (palm > .5f) 1f else -1f), 1f, o) }) {
            // Shadow of the hand.
            drawSlapHandShape(o + Offset(shadow.x * side * squash, shadow.y), u, Color.Black.copy(alpha = .22f - .08f * lift), null)
            val base = if (palm > .5f) skin.lit(.12f) else skin
            drawSlapHandShape(o, u, base, SafeBrush.radialGradient(listOf(base.lit(.15f), base, base.lit(-.2f)), Offset(-u * .05f, -u * .3f), u * .5f))
            for (i in 0..3) {
                val x = u * (-.135f + .09f * i)
                val y = -u * (if (i == 3) .47f else .51f)
                drawLine(base.lit(-.26f).copy(alpha = .56f), Offset(x - .024f * u, y), Offset(x + .026f * u, y), .009f * u, StrokeCap.Round)
                drawLine(base.lit(.38f).copy(alpha = .68f), Offset(x - .021f * u, y - .015f * u), Offset(x + .018f * u, y - .015f * u), .009f * u, StrokeCap.Round)
            }
            if (palm > .5f) {
                // Palm lines.
                drawArc(skin.lit(-.25f), 200f, 110f, false, Offset(-u * .14f, -u * .36f), Size(u * .3f, u * .24f), style = Stroke(u * .012f, cap = StrokeCap.Round))
                drawArc(skin.lit(-.25f), 180f, 90f, false, Offset(-u * .06f, -u * .28f), Size(u * .24f, u * .3f), style = Stroke(u * .012f, cap = StrokeCap.Round))
            } else {
                // Knuckles and nails on the back of the hand.
                for (i in 0 until 4) { val fx = -u * .135f + i * u * .09f; drawCircle(skin.lit(.18f), u * .03f, Offset(fx, -u * .4f)); drawRoundRect(Color(0xFFFFE6DC), Offset(fx - u * .025f, -u * (.68f - .03f * abs(i - 1.5f))), Size(u * .05f, u * .06f), CornerRadius(u * .025f)) }
                // A glowing red mark where the slap landed, fading over a couple of seconds.
                if (mark > 0f) drawOval(SafeBrush.radialGradient(listOf(Color(0xFFE0302A).copy(alpha = .7f * mark), Color(0xFFE0453A).copy(alpha = .3f * mark), Color.Transparent), Offset(0f, -u * .3f), u * .24f), Offset(-u * .2f, -u * .5f), Size(u * .4f, u * .4f))
            }
        }
    }
}

/** The hand outline: a palm, four fingers and a thumb on the inside edge, pointing up from the wrist at [o]. */
private fun DrawScope.drawSlapHandShape(o: Offset, u: Float, col: Color, brush: Brush?) {
    val p = Path()
    p.addRoundRect(RoundRect(Rect(o.x - u * .17f, o.y - u * .44f, o.x + u * .17f, o.y), CornerRadius(u * .1f)))
    for (i in 0 until 4) { val fx = o.x - u * .135f + i * u * .09f; val len = u * (.24f + .04f * (1.5f - abs(i - 1.5f))); p.addRoundRect(RoundRect(Rect(fx - u * .04f, o.y - u * .4f - len, fx + u * .04f, o.y - u * .36f), CornerRadius(u * .04f))) }
    // The thumb sticks out on the inner side, towards the other hand.
    val tp = Path().apply { addRoundRect(RoundRect(Rect(o.x + u * .12f, o.y - u * .36f, o.x + u * .2f, o.y - u * .1f), CornerRadius(u * .04f))) }
    withTransform({ rotate(28f, Offset(o.x + u * .16f, o.y - u * .1f)) }) { if (brush != null) drawPath(tp, brush) else drawPath(tp, col) }
    if (brush != null) drawPath(p, brush) else drawPath(p, col)
    if (brush != null) drawPath(p, col.lit(-.3f).copy(alpha = .5f), style = Stroke(u * .01f))
}

// ==================== HOW TO PLAY AND COVER ====================

private fun DrawScope.slapMoment(t: Float, ink: TextMeasurer, slapper: Int, kind: SlapKind?, at: Float, liftAt: Float?) {
    val c = SlapScene(); c.clock = t; c.resting = liftAt == null || t < liftAt; c.lift = if (liftAt != null && t >= liftAt) glide(t, liftAt, liftAt + .12f) else 0f
    if (kind != null && t >= at) c.move = SlapMove(kind, at, Slap.TRAVEL)
    if (kind == SlapKind.SLAP && (liftAt == null || liftAt > at + Slap.TRAVEL)) c.hitAt = at + Slap.TRAVEL
    val lay = SlapLayout(size); drawSlapTable(lay, Look.dark); drawSlapPlay(lay, c, SlapState(1, slapper = slapper), true, ink)
}

internal val SlapGuide = listOf(
    GuidePage("Slap or fake", "The slapper taps Slap to strike, or Fake to pretend. A slap that lands is a point.", 2.6f) { t, ink -> slapMoment(t % 2.6f, ink, 0, SlapKind.SLAP, 1.2f, null); drawFinger(SlapLayout(size).slap(0, size).center, size.height * .1f, 1f, t % 2.6f in 1.1f..1.3f) },
    GuidePage("Hold, then lift", "The dodger holds their end to rest their hands. Lift your finger the moment the hands move to dodge.", 2.6f) { t, ink -> slapMoment(t % 2.6f, ink, 1, SlapKind.SLAP, 1.0f, 1.22f) },
    GuidePage("Do not flinch", "A fake stops short. Lift for a fake and the slapper scores anyway.", 2.6f) { t, ink -> slapMoment(t % 2.6f, ink, 0, SlapKind.FAKE, 1.0f, 1.18f) },
    GuidePage("Swap and score", "Dodge a real slap and you swap: now you slap. First to five points wins. The computer gets quicker every level.", 2.4f) { t, ink -> slapMoment(t % 2.4f, ink, 1, null, 9f, null) }
)

internal fun DrawScope.drawSlapCover() {
    val h = min(size.width, size.height) * .9f; val c = center
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFBFEDE3), Color(0xFF7CC4B6)), c - Offset(h * .1f, h * .1f), h * .6f), h * .5f, c)
    clipPath(Path().apply { addOval(Rect(c, h * .5f)) }) {
        val lay = SlapLayout(Size(h * 1.1f, h * 1.9f)); val shift = c - Offset(h * .55f, h * .95f)
        withTransform({ translate(shift.x, shift.y) }) {
            val s = SlapScene(); s.resting = true; s.lift = 0f
            drawSlapHand(lay, lay.at(.18f, -.44f), 1, 1f, 1f, 0f, 1f, 0f, .8f)
            drawSlapHand(lay, lay.at(.14f, .2f), 0, -1f, 1.25f, 0f, .8f, .7f)
            val p = lay.at(.18f, -.1f); val r = lay.u * .3f; val star = Path(); for (i in 0 until 16) { val a = i * SlapPi / 8; val rr = if (i % 2 == 0) r else r * .5f; val q = p + Offset(cos(a) * rr, sin(a) * rr); if (i == 0) star.moveTo(q.x, q.y) else star.lineTo(q.x, q.y) }; star.close()
            drawPath(star, Color(0xFFFFE27A).copy(alpha = .9f)); drawPath(star, Color.White, style = Stroke(h * .01f))
        }
    }
    drawCircle(Color.White.copy(alpha = .85f), h * .5f, c, style = Stroke(h * .022f))
}
