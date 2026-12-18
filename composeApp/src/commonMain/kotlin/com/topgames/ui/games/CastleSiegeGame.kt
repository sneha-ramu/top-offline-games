package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private val SiegeColours = listOf(Color(0xFFD8423A), Color(0xFF2F6FD0))
private const val SiegePi = PI.toFloat()
private enum class SiegeStage { AIM, THINK, FLY, OVER }

/** The valley seen from the side: world units across the width, the ground low on the screen and sky above. */
/** World to screen. On a tall phone the camera zooms in to follow the shot and watch it land, then pulls back out to
 * the whole field for the next aim; [cx] is the world x it centres on and [view] how many units it shows across. */
private class SiegeLayout(val size: Size, cx: Float = Siege.W / 2, view: Float = Siege.W) {
    val u: Float; val ox: Float; val base: Float
    init {
        val wide = size.width > size.height * 1.1f
        if (wide) { u = min(size.width / Siege.W, size.height / 19f); ox = (size.width - u * Siege.W) / 2; base = size.height - u * 1.2f }
        else { val v = view.coerceIn(8f, Siege.W); u = size.width / v; val c = cx.coerceIn(v / 2, Siege.W - v / 2); ox = size.width / 2 - c * u
            // Zoomed in, the ground rises a little so the towers fill the middle of the screen.
            val k = (Siege.W - v) / (Siege.W * .45f); base = size.height * (.84f - .1f * k.coerceIn(0f, 1f)) }
    }
    fun p(x: Float, y: Float) = Offset(ox + x * u, base - y * u)
    fun world(o: Offset) = Offset((o.x - ox) / u, (base - o.y) / u)
}

private class SiegeScene {
    var clock = 0f; val motes = Motes(420); var shake = 0f; var world: SiegeWorld? = null; var quiet = 0f
    var shout = ""; var shoutAt = -9f; var shoutColour = Color.White
    /** The aim shown on the cannon while it is set, and the pull of the finger. */
    var angle = 45f; var power = .6f; var pullFrom: Offset? = null; var pullTo: Offset? = null; var recoil = 0f; var flashAt = -9f
    /** True once the finger has pulled far enough to aim; the band and the power meter show at the cannon. */
    var pulling = false
    /** The aim while the finger is down: (time, angle, power). On lifting, the aim from a moment before is used, so the lift itself cannot move it. */
    val aims = ArrayList<Triple<Long, Float, Float>>()
    val scorch = ArrayList<Triple<Float, Float, Float>>()
    val trail = ArrayList<Offset>()
    /** The camera: where it looks, how wide, and where it is heading. */
    var camX = Siege.W / 2; var camView = Siege.W; var camAt = -1f; var focusX = Siege.W / 2
}

@Composable
internal fun CastleSiegeGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { CastleSiegeField(game, state, store, endless) }
}

@Composable
private fun CastleSiegeField(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    fun fits(s: SiegeState) = s.ground.size == Siege.columns && s.blocks.isNotEmpty() && s.winner < 0 && s.bombs.size == 2 && s.angle.size == 2
    val saved = rememberSavedGame<DuoSave<SiegeState>>(store, game.id, session) { d -> (d.solo == null || fits(d.solo) && d.solo.endless == endless && (endless || d.solo.level == level)) && (d.duo == null || fits(d.duo)) }
    var solo by remember(session) { mutableStateOf(saved?.solo ?: Siege.start(level, endless, false, Random.nextInt(1, 1_000_000))) }
    var duo by remember(session) { mutableStateOf(saved?.duo ?: Siege.start(3, true, true, Random.nextInt(1, 1_000_000))) }
    var two by remember(session) { mutableStateOf(saved?.two ?: false) }; var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { DuoSave(solo, duo, two) }
    val header = BotSkillLevel.fromId(state.config.botSkillId).ordinal
    key(two) {
        CastleSiegeBattle(game, store, if (two) duo else solo, { if (two) duo = it else solo = it }, header, two, endless, finished, state.dailyModeActive, onTwo = { if (it != two) { store.playTap(); two = it } }) { s ->
            if (two || endless) { val n = Siege.next(s, s.seed + 7); if (!two) store.updateVaultBestScore(game, n.won * 100); if (two) duo = n else solo = n }
            else { finished = true; if (s.winner == 0) store.recordVaultWin(game, 100 + level * 15 + max(0, 30 - s.shots) * 4, "Crown taken!", Siege.stars(s, 0)) else store.recordVaultLoss(game, "Your crown fell", "Knock out the blocks under their crown, and watch the wind flag before you fire") }
        }
    }
}

@Composable
private fun CastleSiegeBattle(game: VaultGame, store: TopGamesStore, now: SiegeState, set: (SiegeState) -> Unit, header: Int, two: Boolean, endless: Boolean, finished: Boolean, daily: Boolean, onTwo: (Boolean) -> Unit, onEnd: (SiegeState) -> Unit) {
    val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer()
    val scene = remember { SiegeScene() }; val clock = remember { SportClock(Siege.DT) }
    val latest by rememberUpdatedState(now)
    var stage by remember(now.seed) { mutableStateOf(if (now.winner >= 0) SiegeStage.OVER else SiegeStage.AIM) }
    var kind by remember { mutableStateOf(SiegeShot.STONE) }; var cheer by remember { mutableStateOf<String?>(null) }
    // Hint shows the flight of the aim being set, for this turn only. Each side is told how to fire on its first turn of a battle.
    var hint by remember(now.seed, now.shots) { mutableStateOf(false) }; var taught by remember(now.seed) { mutableStateOf(setOf<Int>()) }
    val strength = now.level + if (endless) now.won else 0
    val bot = remember(two, now.seed) { SiegeBot(if (two) 0f else SiegeBot.mix(strength, header), now.seed * 5) }
    fun human(side: Int) = two || side == 0
    fun name(side: Int) = if (two) listOf("Red", "Blue")[side] else listOf("You", "Computer")[side]
    fun shout(t: String, c: Color) { scene.shout = t; scene.shoutAt = scene.clock; scene.shoutColour = c }
    LaunchedEffect(now.seed, now.turn, now.shots) { scene.angle = now.angle[now.turn]; scene.power = now.power[now.turn]; kind = SiegeShot.STONE }

    fun fire(angle: Float, power: Float, k0: SiegeShot, byBot: Boolean) {
        val s = latest
        // A person fires only their own cannon on their own turn; the computer only while it is thinking.
        if (byBot) { if (stage != SiegeStage.THINK || human(s.turn)) return } else if (stage != SiegeStage.AIM || !human(s.turn) || finished) return
        scene.pulling = false; scene.pullFrom = null; scene.pullTo = null; scene.aims.clear()
        val k = if (k0 == SiegeShot.BOMB && s.bombs[s.turn] <= 0 || k0 == SiegeShot.SPLIT && s.splits[s.turn] <= 0) SiegeShot.STONE else k0
        val w = SiegeWorld(s); scene.world = w; scene.angle = angle; scene.power = power; scene.trail.clear(); scene.quiet = 0f
        w.fire(s.turn, angle, power, k); scene.recoil = 1f; scene.flashAt = scene.clock
        val (mx, my) = Siege.muzzle(s, s.turn, angle); val rng = scene.motes.rng; val d = if (s.turn == 0) 1f else -1f; val a = angle * SiegePi / 180f
        repeat(12) { scene.motes.add(mx, my, (cos(a) * d * (1f + rng.nextFloat() * 3f)) + (rng.nextFloat() - .5f), sin(a) * (1f + rng.nextFloat() * 2f) + rng.nextFloat(), .2f + rng.nextFloat() * .2f, 1f + rng.nextFloat() * .6f, Color(0xFFCFCAC0).copy(alpha = .6f), pull = -1.2f, grow = .5f, kind = 0) }
        store.playClip("siege_fire.wav", Random.nextInt(-1, 2), .6f); scene.shake = max(scene.shake, .25f)
        if (human(s.turn)) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        stage = SiegeStage.FLY
    }

    // The computer takes a moment, swings its cannon round and fires.
    LaunchedEffect(stage, now.turn, now.shots, two) {
        if (stage != SiegeStage.AIM || human(now.turn) || finished) return@LaunchedEffect
        stage = SiegeStage.THINK; delay(700); val (a, p, k) = bot.aim(latest)
        val a0 = scene.angle; val p0 = scene.power; kind = k
        for (i in 1..30) { val t = glide(i / 30f, 0f, 1f); scene.angle = a0 + (a - a0) * t; scene.power = p0 + (p - p0) * t; delay(20) }
        delay(250); fire(a, p, k, true)
    }

    SportLoop(clock, !finished) { dt ->
        val c = scene; c.clock += dt; c.motes.step(dt); c.shake = max(0f, c.shake - dt * 1.6f); c.recoil = max(0f, c.recoil - dt * 3f)
        val w = c.world ?: return@SportLoop
        if (stage != SiegeStage.FLY) return@SportLoop
        w.step(dt) { e, x, y, v ->
            val rng = c.motes.rng
            when (e) {
                SiegeEvent.BURST -> { c.scorch += Triple(x, y, v); c.shake = max(c.shake, .25f + v * .18f); store.playClip("siege_burst.wav", Random.nextInt(-2, 2) - (v * 1.5f).toInt(), min(.75f, .4f + v * .12f))
                    repeat(14) { val an = rng.nextFloat() * 2 * SiegePi; val sp = 2f + rng.nextFloat() * 5f * v; c.motes.add(x, y, cos(an) * sp, sin(an) * sp, .18f + rng.nextFloat() * .2f, .35f + rng.nextFloat() * .3f, if (rng.nextBoolean()) Color(0xFFFFC94A) else Color(0xFFFF7A2E), pull = 0f, kind = 1) }
                    repeat(8) { val an = rng.nextFloat() * 2 * SiegePi; c.motes.add(x + cos(an) * v * .4f, y + sin(an) * v * .4f, cos(an) * 1.2f, 1f + rng.nextFloat(), .25f + rng.nextFloat() * .2f * v, 1.2f + rng.nextFloat() * .6f, Color(0xFF8E8A84).copy(alpha = .5f), pull = -1.5f, grow = .5f, kind = 0) }
                    repeat(8) { val an = rng.nextFloat() * SiegePi; c.motes.add(x, y, cos(an) * (2f + rng.nextFloat() * 4f), sin(an) * (3f + rng.nextFloat() * 5f), .12f + rng.nextFloat() * .1f, 1.4f, Color(0xFF6E5A44), pull = 14f, kind = 2, spin = (rng.nextFloat() - .5f) * 900f) } }
                SiegeEvent.CRACK -> { store.playClip("siege_crack.wav", Random.nextInt(-2, 3), .5f); val col = if (v == 0f) Color(0xFF9EA3AB) else Color(0xFFA9773F)
                    repeat(7) { c.motes.add(x + (rng.nextFloat() - .5f) * .8f, y + (rng.nextFloat() - .5f) * .8f, (rng.nextFloat() - .5f) * 6f, 2f + rng.nextFloat() * 5f, .14f + rng.nextFloat() * .14f, 1.6f, col, pull = 14f, kind = 2, spin = (rng.nextFloat() - .5f) * 800f) } }
                SiegeEvent.THUD -> { store.playClip("siege_thud.wav", Random.nextInt(-2, 2), min(.6f, .25f + v * .08f)); c.shake = max(c.shake, .08f + v * .03f); repeat(4) { c.motes.add(x + (rng.nextFloat() - .5f), y, (rng.nextFloat() - .5f) * 2f, .5f, .3f, .9f, Color(0xFFB8AC98).copy(alpha = .6f), pull = -.5f, grow = .6f, kind = 0) } }
                SiegeEvent.CROWN -> { store.playClip("siege_crown.wav", 0, .6f); repeat(22) { val an = rng.nextFloat() * 2 * SiegePi; c.motes.add(x, y, cos(an) * 5f, sin(an) * 5f + 3f, .12f, 1.2f, if (rng.nextBoolean()) Color(0xFFFFD54A) else Color.White, pull = 8f, kind = 3, spin = 400f) } }
                SiegeEvent.SPLIT -> store.playClip("siege_split.wav", 2, .45f)
                else -> {}
            }
        }
        w.balls.firstOrNull()?.let { b -> if (c.trail.size < 400) c.trail += Offset(b.x, b.y) }
        if (!w.busy) c.quiet += dt else c.quiet = 0f
        if (c.quiet > .55f) {
            val s = latest; val n = w.result(s.turn, c.angle, c.power, kind); c.world = null; c.trail.clear()
            if (c.scorch.size > 24) c.scorch.subList(0, c.scorch.size - 24).clear()
            set(n)
            if (n.winner >= 0) { stage = SiegeStage.OVER; val wonByMe = human(n.winner)
                shout(if (two) "${name(n.winner)} wins!" else if (n.winner == 0) "Crown taken!" else "Crown lost", SiegeColours[n.winner].lit(.4f))
                store.playClip(if (wonByMe) "crowd_cheer.wav" else "crowd_ooh.wav", gain = .45f); if (wonByMe) { store.playEffect(FoleyEffect.SUGAR_WIN); haptic.performHapticFeedback(HapticFeedbackType.LongPress) } }
            else { stage = SiegeStage.AIM; if (two) shout("${name(n.turn)}'s turn", SiegeColours[n.turn].lit(.4f)) }
        }
    }
    LaunchedEffect(stage, now.winner) {
        if (stage != SiegeStage.OVER || now.winner < 0) return@LaunchedEffect
        delay(2400); if (two || endless) cheer = if (two) "${name(now.winner)} wins the battle" else if (now.winner == 0) "Castle won" else "Try again"
        onEnd(now)
    }
    LaunchedEffect(cheer) { if (cheer != null) { delay(1800); cheer = null } }

    val myTurn = stage == SiegeStage.AIM && human(now.turn) && !finished
    // The touch handler runs for as long as the board is shown, so it reads these through updated states, never values from the first frame.
    val canAim by rememberUpdatedState(myTurn)
    val shoot by rememberUpdatedState { a: Float, p: Float -> fire(a, p, kind, false) }
    val began by rememberUpdatedState { taught = taught + latest.turn }
    SportTable(
        top = { m, _ ->
            val start = remember(now.seed) { now.blocks.groupBy { it.side }.mapValues { it.value.count { b -> b.kind != 2 } } }
            fun strong(side: Int) = "${(Siege.castleLeftOf(now, side) * 100 / max(1, start[side] ?: 1))}%"
            val wind = now.wind; val arrow = if (wind > .05f) "▶" else if (wind < -.05f) "◀" else "·"
            DuoCard(m, "${if (two) "Two players" else if (endless) "Endless · won ${now.won}" else "Level ${now.level}"}  ·  Wind $arrow ${kotlin.math.abs(wind).let { (it * 10).roundToInt() / 10f }}",
                Side(name(0), strong(0), now.turn == 0 && now.winner < 0, SiegeColours[0]),
                Side(name(1), strong(1), now.turn == 1 && now.winner < 0, SiegeColours[1]))
        },
        tools = { m, wide ->
            val side = now.turn; val ready = myTurn
            val left = when (kind) { SiegeShot.BOMB -> now.bombs[side]; SiegeShot.SPLIT -> now.splits[side]; else -> null }
            val shotTile: @Composable (Modifier) -> Unit = { mm -> ToolTile(mm, when (kind) { SiegeShot.STONE -> Icons.Rounded.RadioButtonUnchecked; SiegeShot.BOMB -> Icons.Rounded.LocalFireDepartment; else -> Icons.Rounded.Shuffle },
                when (kind) { SiegeShot.STONE -> "Stone"; SiegeShot.BOMB -> "Bomb ×${now.bombs[side]}"; else -> "Split ×${now.splits[side]}" }, left = left, active = kind != SiegeShot.STONE, ready = ready) {
                if (ready) { store.playTap(); var k = kind
                    for (step in 0 until 3) { k = SiegeShot.entries[(k.ordinal + 1) % 3]; if (k == SiegeShot.STONE || k == SiegeShot.BOMB && now.bombs[side] > 0 || k == SiegeShot.SPLIT && now.splits[side] > 0) break }
                    kind = k } } }
            val hintTile: @Composable (Modifier) -> Unit = { mm -> ToolTile(mm, Icons.Rounded.Lightbulb, "Hint", active = hint, ready = ready) { if (ready) { store.playTap(); hint = !hint } } }
            val idle = stage == SiegeStage.AIM && now.shots == 0
            if (two || daily) PartyTools(m, wide, listOf("Computer", "Two players"), if (two) 1 else 0, { if (idle || two) onTwo(it == 1) }, shotTile, hintTile, short = listOf("Computer", "Two"))
            else PartyTools(m, wide, listOf("Computer", "Two players"), 0, { if (stage == SiegeStage.AIM) onTwo(it == 1) }, shotTile, hintTile, { mm -> EndlessTool(mm, store, game.id, endless, !finished && idle) }, short = listOf("Computer", "Two"))
        }, slim = .62f, broad = 1.45f
    ) { _ ->
        Box(Modifier.fillMaxSize().sportFrame()) {
            val dark = Look.dark
            Spacer(Modifier.fillMaxSize().drawWithCache { val lay = SiegeLayout(size); val pic = bake(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1)) { drawSiegeSky(lay, dark, now.seed) }; onDrawBehind { drawImage(pic) } })
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Castle siege. ${if (two) "${name(now.turn)} to fire" else if (now.turn == 0) "Your turn" else "Computer's turn"}. Your castle ${Siege.castleLeftOf(now, 0)} blocks, theirs ${Siege.castleLeftOf(now, 1)}. Drag back from your cannon to aim, let go to fire" }
                .arcadeKeys { key, down ->
                    if (!down || !myTurn) return@arcadeKeys key in listOf(Key.DirectionUp, Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight, Key.Spacebar, Key.Enter)
                    when (key) {
                        Key.DirectionUp -> scene.angle = (scene.angle + 1f).coerceIn(5f, 88f); Key.DirectionDown -> scene.angle = (scene.angle - 1f).coerceIn(5f, 88f)
                        Key.DirectionRight -> scene.power = (scene.power + .01f).coerceIn(.02f, 1f); Key.DirectionLeft -> scene.power = (scene.power - .01f).coerceIn(.02f, 1f)
                        Key.Spacebar, Key.Enter -> fire(scene.angle, scene.power, kind, false)
                        else -> return@arcadeKeys false
                    }
                    true
                }
                .pointerInput(two, now.seed) {
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent(); val ch = e.changes.firstOrNull() ?: continue
                            if (!canAim) { if (scene.pullFrom != null) { scene.pullFrom = null; scene.pullTo = null; scene.pulling = false; scene.aims.clear() }; continue }
                            // Like a slingshot: the pull from where the finger came down sets the aim; the cannon points the other way.
                            val reach = min(size.width, size.height) * .32f; val dead = 12.dp.toPx()
                            if (ch.pressed && !ch.previousPressed) { scene.pullFrom = ch.position; scene.pullTo = ch.position; scene.pulling = false; scene.aims.clear(); ch.consume() }
                            else if (ch.pressed && scene.pullFrom != null) {
                                scene.pullTo = ch.position; val v = scene.pullFrom!! - ch.position; ch.consume()
                                if (hypot(v.x, v.y) > dead) { val d = if (latest.turn == 0) 1f else -1f
                                    if (!scene.pulling) { scene.pulling = true; began() }
                                    scene.angle = siegeAimAngle(v.x * d, -v.y); scene.power = ((hypot(v.x, v.y) - dead) / reach).coerceIn(.02f, 1f)
                                    scene.aims += Triple(ch.uptimeMillis, scene.angle, scene.power)
                                    while (scene.aims.size > 2 && ch.uptimeMillis - scene.aims[0].first > 1000L) scene.aims.removeAt(0) }
                            } else if (!ch.pressed && ch.previousPressed && scene.pullFrom != null) {
                                // The lift's own movement is ignored: fire the aim held at least 90 ms before the finger came up.
                                val pulled = scene.pullFrom!! - (scene.pullTo ?: scene.pullFrom!!); val kept = scene.pulling && hypot(pulled.x, pulled.y) > dead
                                val pick = scene.aims.lastOrNull { it.first <= ch.uptimeMillis - 90L } ?: scene.aims.lastOrNull()
                                scene.pullFrom = null; scene.pullTo = null; scene.pulling = false; scene.aims.clear(); ch.consume()
                                if (kept && pick != null) { scene.angle = pick.second; scene.power = pick.third; shoot(pick.second, pick.third) }
                            }
                        }
                    }
                }) {
                clock.frame
                // The camera eases towards the ball in flight, lingers where it landed, then pulls back out to aim.
                val w0 = scene.world; val ball = w0?.balls?.firstOrNull { !it.done }
                if (ball != null) scene.focusX = ball.x else w0?.bursts?.lastOrNull()?.let { scene.focusX = it.first }
                val close = stage == SiegeStage.FLY && w0 != null
                val wantView = if (close) Siege.W * .58f else Siege.W; val wantX = if (close) scene.focusX else Siege.W / 2
                val dtc = if (scene.camAt < 0f) 0f else (scene.clock - scene.camAt).coerceIn(0f, .1f); scene.camAt = scene.clock
                val ease = 1f - exp(-dtc * (if (close) 3.2f else 2.2f))
                scene.camView += (wantView - scene.camView) * ease; scene.camX += (wantX - scene.camX) * ease
                val lay = SiegeLayout(size, scene.camX, scene.camView)
                val sh = scene.shake; val jx = if (sh > 0f) sin(scene.clock * 70f) * sh * lay.u * .5f else 0f; val jy = if (sh > 0f) cos(scene.clock * 53f) * sh * lay.u * .4f else 0f
                translate(jx, jy) { drawSiegePlay(lay, scene, latest, scene.world, stage, dark, kind, ink, hint = hint && myTurn) { name(it) } }
            }
            Cheer(cheer)
            if (myTurn && now.turn !in taught && cheer == null) NotePill(if (two) "${name(now.turn)}: drag back from your cannon, let go to fire" else "Drag back from your cannon, let go to fire", Alignment.TopCenter, 10.dp)
        }
    }
}


// ==================== DRAWING ====================

/** Sky, far hills and the sun or moon; baked once. */
private fun DrawScope.drawSiegeSky(lay: SiegeLayout, dark: Boolean, seed: Int) {
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF0E1530), Color(0xFF26315A), Color(0xFF4A4470)) else listOf(Color(0xFF6FB6F0), Color(0xFFA9D8F6), Color(0xFFF6E6C4))))
    val u = lay.u
    if (dark) { for (i in 0 until 90) { val p = Offset(size.width * scatter(i, 31), size.height * .7f * scatter(i, 32)); drawCircle(Color.White.copy(alpha = .3f + .6f * scatter(i, 33)), u * (.04f + .07f * scatter(i, 34)), p) }
        val m = Offset(size.width * .78f, size.height * .12f); drawCircle(SafeBrush.radialGradient(listOf(Color(0x55FFF4D0), Color.Transparent), m, u * 4f), u * 4f, m); drawCircle(Color(0xFFF4EED8), u * 1.4f, m); drawCircle(Color(0xFFDCD4B8), u * .3f, m + Offset(-u * .4f, u * .2f)); drawCircle(Color(0xFFDCD4B8), u * .2f, m + Offset(u * .5f, -u * .4f)) }
    else { val sun = Offset(size.width * .8f, size.height * .12f); drawCircle(SafeBrush.radialGradient(listOf(Color(0x88FFF3B0), Color.Transparent), sun, u * 6f), u * 6f, sun); drawCircle(Color(0xFFFFE78A), u * 1.6f, sun)
        for (i in 0 until 4) drawPuffCloud(Offset(size.width * (.1f + .27f * i + .08f * scatter(i + seed, 3)), size.height * (.12f + .12f * scatter(i + seed, 4))), u * (1f + .5f * scatter(i, 5)), Color.White.copy(alpha = .8f)) }
    // Two rows of far hills, bluer the farther they are.
    for (row in 0..1) { val path = Path(); val baseY = lay.base - u * (8f - row * 3f); path.moveTo(0f, size.height); path.lineTo(0f, baseY)
        var x = 0f; while (x <= size.width + 10) { val w = x / u; path.lineTo(x, baseY - u * (1.6f + 1.4f * sin(w * .23f + row * 2f + seed) + .8f * sin(w * .61f + row))); x += 6f }
        path.lineTo(size.width, size.height); path.close()
        val col = if (dark) (if (row == 0) Color(0xFF2E3560) else Color(0xFF283052)) else (if (row == 0) Color(0xFF9FC4D8) else Color(0xFF86B49A)); drawPath(path, col) }
}

/** The cannon's angle for a pull: [fx] forwards (towards the other castle), [up] upwards. Any pull fires; pulls that point backwards keep to the nearest sensible angle. */
private fun siegeAimAngle(fx: Float, up: Float): Float {
    val a = atan2(up, fx) * 180f / SiegePi
    return if (a < 0f) (if (a < -90f) 88f else 5f) else a.coerceIn(5f, 88f)
}

/** Where the slingshot's handle is drawn for an aim: behind the cannon, further back for more power. */
private fun siegeHandle(lay: SiegeLayout, g: Float, side: Int, angle: Float, power: Float): Pair<Offset, Offset> {
    val d = if (side == 0) 1f else -1f; val a = angle * SiegePi / 180f; val pivot = lay.p(Siege.cannonX(side), g + .55f)
    val dir = Offset(cos(a) * d, -sin(a)); return pivot to pivot - dir * (lay.u * (1.2f + 2.8f * power))
}

/** The first part of a ball's flight for an aim, with the wind, up to where it first hits: what Hint shows. */
private fun siegeArc(s: SiegeState, ground: List<Float>, side: Int, angle: Float, power: Float): List<Offset> {
    val (mx, my) = Siege.muzzle(s.copy(ground = ground), side, angle); val a = angle * SiegePi / 180f; val v = Siege.speed(power); val d = if (side == 0) 1f else -1f
    var x = mx; var y = my; var vx = cos(a) * v * d; var vy = sin(a) * v; val out = ArrayList<Offset>(); val dt = 1f / 60f
    for (i in 0 until 480) {
        vx += s.wind * dt; vy -= Siege.G * dt; x += vx * dt; y += vy * dt
        if (y <= Siege.groundAt(ground, x) || x < -2f || x > Siege.W + 2f) break
        if (s.blocks.any { x >= it.x - .12f && x <= it.x + 1.12f && y >= it.y - .12f && y <= it.y + 1.12f }) { out += Offset(x, y); break }
        if (i % 4 == 0) out += Offset(x, y)
    }
    return out
}

private fun DrawScope.drawSiegePlay(lay: SiegeLayout, c: SiegeScene, s: SiegeState, w: SiegeWorld?, stage: SiegeStage, dark: Boolean, kind: SiegeShot, ink: TextMeasurer, hint: Boolean = false, tags: Boolean = true, name: (Int) -> String) {
    val u = lay.u; val t = c.clock
    val ground = w?.ground?.toList() ?: s.ground
    // The ground: grass on top, layers of earth below, the scorch of old bursts.
    val path = Path(); path.moveTo(lay.p(0f, 0f).x, size.height + 40f)
    for ((i, h) in ground.withIndex()) { val p = lay.p(i * Siege.STEP, h); path.lineTo(p.x, p.y) }
    path.lineTo(lay.p(Siege.W, 0f).x, size.height + 40f); path.close()
    drawPath(path, Brush.verticalGradient(if (dark) listOf(Color(0xFF4A3A2E), Color(0xFF2A2018)) else listOf(Color(0xFF9A6E44), Color(0xFF5E3E24)), lay.base - u * 8f, size.height))
    for (i in 0 until 40) { val x = Siege.W * scatter(i, 41); val g = Siege.groundAt(ground, x); val y = g - .8f - 6f * scatter(i, 42); if (y < .3f) continue; val p = lay.p(x, y); drawOval(Color.Black.copy(alpha = .12f), p, Size(u * (.3f + .5f * scatter(i, 43)), u * .22f)) }
    for ((x, y, r) in c.scorch) { val p = lay.p(x, y); drawCircle(SafeBrush.radialGradient(listOf(Color(0x66201810), Color.Transparent), p, u * r * 1.1f), u * r * 1.1f, p) }
    val grass = Path(); for ((i, h) in ground.withIndex()) { val p = lay.p(i * Siege.STEP, h); if (i == 0) grass.moveTo(p.x, p.y) else grass.lineTo(p.x, p.y) }
    drawPath(grass, if (dark) Color(0xFF3E6A3A) else Color(0xFF6DB84E), style = Stroke(u * .45f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(grass, if (dark) Color(0xFF5A8A4A) else Color(0xFF9AD86A), style = Stroke(u * .14f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    // Castles.
    val bricks: List<SiegeBrick> = w?.bricks ?: s.blocks.map { SiegeBrick(it.side, it.x, it.y, it.hp, it.kind) }
    for (b in bricks) drawSiegeBlock(lay, b, dark, t)
    // Cannons.
    for (side in 0..1) {
        val aimNow = if (side == s.turn) c.angle else s.angle[side]; val rec = if (side == s.turn) c.recoil else 0f
        drawSiegeCannon(lay, side, Siege.cannonX(side), Siege.groundAt(ground, Siege.cannonX(side)), aimNow, rec, s.wind, t, dark)
    }
    // The flight path behind the ball, fading.
    for ((i, p) in c.trail.withIndex()) if (i % 3 == 0) { val k = i.toFloat() / max(1, c.trail.size); drawCircle(Color.White.copy(alpha = .15f + .35f * k), u * .08f, lay.p(p.x, p.y)) }
    w?.balls?.forEach { b -> val p = lay.p(b.x, b.y)
        if (p.y < 0f) { drawPath(Path().apply { moveTo(p.x, 6f * density); lineTo(p.x - u * .4f, u * .7f + 6f * density); lineTo(p.x + u * .4f, u * .7f + 6f * density); close() }, Color.White.copy(alpha = .9f)) }
        else drawSiegeBall(p, u, b.kind, t, b.child) }
    // Smoke, fire and flying bits.
    c.motes.each { m -> val p = lay.p(m.x, m.y)
        when (m.kind) {
            0 -> drawCircle(m.color.copy(alpha = m.color.alpha * (1f - m.k)), m.r * u * (1f + m.k * 1.2f), p)
            1 -> drawCircle(m.color.copy(alpha = 1f - m.k), m.r * u * (1f - m.k * .5f), p)
            2 -> rotate(m.turn + m.spin * m.age, p) { drawRect(m.color.copy(alpha = 1f - m.k * m.k), p - Offset(m.r * u, m.r * u), Size(m.r * u * 2, m.r * u * 2)) }
            else -> drawCircle(m.color.copy(alpha = 1f - m.k), m.r * u, p)
        } }
    // Muzzle flash.
    val fk = (t - c.flashAt) / .12f; if (fk in 0f..1f) { val (mx, my) = Siege.muzzle(s.copy(ground = ground), s.turn, c.angle); val p = lay.p(mx, my); drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFF4C0), Color(0xAAFFA040), Color.Transparent), p, u * 1.6f), u * 1.6f * (1f - fk * .4f), p) }
    val aiming = stage == SiegeStage.AIM || stage == SiegeStage.THINK
    // Hint: the flight of the aim being set, as fading dots up to where it would first hit.
    if (hint && stage == SiegeStage.AIM) { val arc = siegeArc(s, ground, s.turn, c.angle, c.power)
        for ((i, q) in arc.withIndex()) { val k = 1f - i.toFloat() / max(1, arc.size); val p = lay.p(q.x, q.y); drawCircle(Color.Black.copy(alpha = .25f * k + .1f), u * .14f, p + Offset(0f, u * .04f)); drawCircle(Color(0xFFFFF4C8).copy(alpha = .55f + .4f * k), u * .1f, p) }
        arc.lastOrNull()?.let { q -> val p = lay.p(q.x, q.y); drawCircle(Color(0xFFFFE27A), u * .42f, p, style = Stroke(u * .1f)) } }
    // The slingshot band behind the cannon while a person pulls: it stretches with the power.
    if (aiming && c.pulling) { val side = s.turn; val g = Siege.groundAt(ground, Siege.cannonX(side)); val (pivot, handle) = siegeHandle(lay, g, side, c.angle, c.power)
        val dir = handle - pivot; val l = max(1f, hypot(dir.x, dir.y)); val n = Offset(-dir.y / l, dir.x / l) * (u * .38f)
        for (sd in listOf(-1f, 1f)) drawLine(Color(0xFF3A2414), pivot + n * sd, handle, u * .13f, StrokeCap.Round)
        drawCircle(Color.Black.copy(alpha = .3f), u * .36f, handle + Offset(u * .05f, u * .1f))
        drawCircle(SafeBrush.radialGradient(listOf(SiegeColours[side].lit(.45f), SiegeColours[side], SiegeColours[side].lit(-.35f)), handle - Offset(u * .1f, u * .12f), u * .5f), u * .34f, handle)
        drawCircle(Color.White, u * .34f, handle, style = Stroke(u * .07f))
        // Where the finger came down, and the finger now: small marks, not a line.
        c.pullFrom?.let { drawCircle(Color.White.copy(alpha = .55f), 7f * density, it, style = Stroke(2f * density)) }
        c.pullTo?.let { drawCircle(SiegeColours[side].copy(alpha = .75f), 9f * density, it); drawCircle(Color.White.copy(alpha = .8f), 9f * density, it, style = Stroke(2f * density)) } }
    // Each cannon's tag: whose it is, and whose turn it is. While a cannon is being aimed its tag becomes the power meter.
    if (tags) for (side in 0..1) {
        val d = if (side == 0) 1f else -1f; val cx = Siege.cannonX(side); val g = Siege.groundAt(ground, cx); val on = aiming && side == s.turn && s.winner < 0
        val at = lay.p(cx + d * .3f, g + 2.6f)
        if (on && (c.pulling || stage == SiegeStage.THINK)) drawSiegeMeter(ink, at, c.angle, c.power, SiegeColours[side])
        else drawSiegeTag(ink, name(side), at, SiegeColours[side], on, t)
    }
    drawShout(ink, c.shout, t - c.shoutAt, Offset(size.width / 2, size.height * .3f), min(size.width, size.height) * .1f, c.shoutColour, 1.6f)
}

/** A flag-shaped tag over a cannon with its owner's name; the side whose turn it is glows and has an arrow bobbing down at its cannon. */
private fun DrawScope.drawSiegeTag(ink: TextMeasurer, words: String, at: Offset, col: Color, on: Boolean, t: Float) {
    val px = 14f * density; val m = ink.measure(words, androidx.compose.ui.text.TextStyle(fontSize = (px / density / fontScale).sp, fontWeight = FontWeight.Black), softWrap = false, maxLines = 1)
    val w = m.size.width + 22f * density; val h = m.size.height + 10f * density; val r = Rect(at - Offset(w / 2, h / 2), Size(w, h)); val rad = CornerRadius(h / 2)
    val a = if (on) 1f else .78f
    if (on) { val glow = .5f + .5f * sin(t * 4f); drawRoundRect(Color.White.copy(alpha = .25f + .3f * glow), r.topLeft - Offset(4f * density, 4f * density), Size(w + 8f * density, h + 8f * density), CornerRadius(h / 2 + 4f * density)) }
    drawRoundRect(Color.Black.copy(alpha = .3f * a), r.topLeft + Offset(0f, 3f * density), r.size, rad)
    drawRoundRect(Brush.verticalGradient(listOf(col.lit(.25f), col, col.lit(-.25f)), r.top, r.bottom), r.topLeft, r.size, rad, alpha = a)
    drawRoundRect(Color.White.copy(alpha = .85f * a), r.topLeft, r.size, rad, style = Stroke(2f * density))
    drawReadable(m, Offset(at.x - m.size.width / 2f, at.y - m.size.height / 2f), Color.White, alpha = a)
    if (on) { val y = r.bottom + 5f * density + (1f + sin(t * 6f)) * 3f * density; val s = 7f * density
        val tri = Path().apply { moveTo(at.x - s, y); lineTo(at.x + s, y); lineTo(at.x, y + s * 1.1f); close() }
        drawPath(tri, Color.Black.copy(alpha = .3f), style = Stroke(3f * density, join = StrokeJoin.Round)); drawPath(tri, Color.White) }
}

/** The power meter shown over a cannon while it is aimed: a bar that fills green to red, with the power and angle on it. */
private fun DrawScope.drawSiegeMeter(ink: TextMeasurer, at: Offset, angle: Float, power: Float, col: Color) {
    val w = 132f * density; val h = 28f * density; val r = Rect(at - Offset(w / 2, h / 2), Size(w, h)); val rad = CornerRadius(h / 2)
    drawRoundRect(Color.Black.copy(alpha = .3f), r.topLeft + Offset(0f, 3f * density), r.size, rad)
    drawRoundRect(Color(0xFF1E2230).copy(alpha = .88f), r.topLeft, r.size, rad)
    val fill = Size(max(h, w * power.coerceIn(0f, 1f)), h)
    drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF4CC46A), Color(0xFFF2C335), Color(0xFFE8503A)), r.left, r.right), r.topLeft, fill, rad)
    drawRoundRect(Color.White.copy(alpha = .22f), r.topLeft + Offset(3f * density, 2f * density), Size(fill.width - 6f * density, h * .35f), rad)
    drawRoundRect(col.lit(.3f), r.topLeft, r.size, rad, style = Stroke(2.5f * density))
    readableText(ink, "Power ${(power * 100).roundToInt()}%  ·  ${angle.roundToInt()}°", at, 13f * density)
}

private fun DrawScope.drawSiegeBlock(lay: SiegeLayout, b: SiegeBrick, dark: Boolean, t: Float) {
    val u = lay.u; val p = lay.p(b.x, b.y + 1f); val r = Rect(p, Size(u, u)); val jig = if (b.hit > 0f) sin(t * 60f) * b.hit * u * .06f else 0f
    rotate(b.tilt * 12f * (if (b.side == 0) 1f else -1f), r.center) { translate(jig, 0f) {
        when (b.kind) {
            0 -> { // Stone: a grey block with mortar and light on its top.
                val base = if (dark) Color(0xFF7E828C) else Color(0xFFA9AEB6); drawRect(base, r.topLeft, r.size)
                drawRect(Color.White.copy(alpha = .22f), r.topLeft, Size(u, u * .14f)); drawRect(Color.Black.copy(alpha = .18f), Offset(r.left, r.bottom - u * .12f), Size(u, u * .12f))
                drawLine(Color.Black.copy(alpha = .2f), Offset(r.left + u * (.3f + .4f * scatter((b.x * 7 + b.y).toInt(), 2)), r.top), Offset(r.left + u * (.3f + .4f * scatter((b.x * 7 + b.y).toInt(), 2)), r.center.y), u * .05f)
                drawLine(Color.Black.copy(alpha = .2f), Offset(r.left, r.center.y), Offset(r.right, r.center.y), u * .05f)
                if (b.hp < 2) { val c0 = r.center; drawPath(Path().apply { moveTo(c0.x - u * .3f, c0.y - u * .35f); lineTo(c0.x - u * .05f, c0.y - u * .05f); lineTo(c0.x - u * .15f, c0.y + u * .15f); lineTo(c0.x + u * .25f, c0.y + u * .38f) }, Color(0xFF3A3A40), style = Stroke(u * .06f)) }
                drawRect(Color.Black.copy(alpha = .3f), r.topLeft, r.size, style = Stroke(u * .05f)) }
            1 -> { // Wood: planks with grain.
                drawRect(if (dark) Color(0xFF7A5232) else Color(0xFFB07A44), r.topLeft, r.size)
                for (k in 1..2) drawLine(Color(0xFF6A4224), Offset(r.left + u * k / 3f, r.top), Offset(r.left + u * k / 3f, r.bottom), u * .05f)
                drawLine(Color(0xFF8A5A30).copy(alpha = .6f), Offset(r.left + u * .15f, r.top + u * .3f), Offset(r.left + u * .2f, r.top + u * .7f), u * .03f)
                drawRect(Color(0xFF4A2E18).copy(alpha = .6f), r.topLeft, r.size, style = Stroke(u * .05f))
                // A window that glows at night.
                if (((b.x * 3 + b.y) % 3f).toInt() == 0) { val wr = Rect(r.center - Offset(u * .14f, u * .2f), Size(u * .28f, u * .36f)); drawRoundRect(if (dark) Color(0xFFFFC860) else Color(0xFF3A2A1E), wr.topLeft, wr.size, CornerRadius(u * .14f, u * .14f))
                    if (dark) drawCircle(SafeBrush.radialGradient(listOf(Color(0x55FFC860), Color.Transparent), wr.center, u * .8f), u * .8f, wr.center) } }
            else -> { drawSiegeCrown(r, b.side, t)
                // Cracked by a first direct hit: a dark split down its face.
                if (b.hp < 2) drawPath(Path().apply { moveTo(r.center.x - u * .05f, r.top + u * .15f); lineTo(r.center.x + u * .08f, r.top + u * .4f); lineTo(r.center.x - u * .06f, r.top + u * .55f); lineTo(r.center.x + u * .04f, r.bottom - u * .3f) }, Color(0xFF3A2208), style = Stroke(u * .06f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
        }
    } }
}

/** The crown on its red cushion, gold with three jewels. */
private fun DrawScope.drawSiegeCrown(r: Rect, side: Int, t: Float) {
    val u = r.width; val c = r.center
    drawRoundRect(Color(0xFF8A1E2E), Offset(r.left + u * .02f, r.bottom - u * .32f), Size(u * .96f, u * .3f), CornerRadius(u * .15f))
    drawRoundRect(Color(0xFFC03048), Offset(r.left + u * .06f, r.bottom - u * .32f), Size(u * .88f, u * .12f), CornerRadius(u * .08f))
    val crown = Path().apply { moveTo(r.left + u * .1f, r.bottom - u * .3f); lineTo(r.left + u * .1f, r.top + u * .3f); lineTo(c.x - u * .2f, r.top + u * .55f); lineTo(c.x, r.top + u * .12f); lineTo(c.x + u * .2f, r.top + u * .55f); lineTo(r.right - u * .1f, r.top + u * .3f); lineTo(r.right - u * .1f, r.bottom - u * .3f); close() }
    drawPath(crown, Brush.verticalGradient(listOf(Color(0xFFFFE68A), Color(0xFFE0A020)), r.top, r.bottom)); drawPath(crown, Color(0xFF8A5A10), style = Stroke(u * .05f))
    for ((k, col) in listOf(Color(0xFFE53950), Color(0xFF3A8AE0), Color(0xFF3FBF6A)).withIndex()) drawCircle(col, u * .07f, Offset(r.left + u * (.3f + k * .2f), r.bottom - u * .42f))
    drawCircle(SiegeColours[side], u * .06f, Offset(c.x, r.top + u * .14f))
    val g = .5f + .5f * sin(t * 3f + side); drawCircle(Color.White.copy(alpha = .6f * g), u * .05f, Offset(c.x - u * .25f, r.top + u * .45f))
}

private fun DrawScope.drawSiegeCannon(lay: SiegeLayout, side: Int, x: Float, g: Float, angle: Float, recoil: Float, wind: Float, t: Float, dark: Boolean) {
    val u = lay.u; val d = if (side == 0) 1f else -1f; val pivot = lay.p(x - d * recoil * .2f, g + .55f)
    // A little flag on a pole beside the cannon shows the wind.
    val pole = lay.p(x - d * 1.4f, g); val top = pole - Offset(0f, u * 2.6f); drawLine(Color(0xFF5A4030), pole, top, u * .09f)
    val flap = (wind / 3.2f).coerceIn(-1f, 1f); val len = u * (.5f + .9f * kotlin.math.abs(flap)); val droop = u * (.7f - .55f * kotlin.math.abs(flap))
    val wave = sin(t * (4f + 6f * kotlin.math.abs(flap))) * u * .08f; val dir = if (flap >= 0f) 1f else -1f
    drawPath(Path().apply { moveTo(top.x, top.y); quadraticTo(top.x + dir * len * .5f, top.y + wave + droop * .2f, top.x + dir * len, top.y + droop * .6f + wave); lineTo(top.x + dir * len * .9f, top.y + droop * .6f + u * .35f + wave); quadraticTo(top.x + dir * len * .45f, top.y + u * .4f + droop * .3f - wave, top.x, top.y + u * .5f); close() }, SiegeColours[side])
    // The barrel.
    rotate(-angle * d + if (side == 1) 180f else 0f, pivot) {
        drawRoundRect(Color(0xFF2E3138), pivot - Offset(u * .2f, u * .26f), Size(u * 1.35f, u * .52f), CornerRadius(u * .22f))
        drawRoundRect(Color(0xFF4A4E58), pivot - Offset(u * .15f, u * .2f), Size(u * 1.2f, u * .14f), CornerRadius(u * .08f))
        drawRect(SiegeColours[side], pivot + Offset(u * .55f, -u * .27f), Size(u * .14f, u * .54f))
        drawCircle(Color(0xFF15161A), u * .2f, pivot + Offset(u * 1.15f, 0f))
    }
    // The wooden carriage and its wheel.
    drawRoundRect(if (dark) Color(0xFF5A3A22) else Color(0xFF8A5A30), lay.p(x - .6f, g + .65f), Size(u * 1.2f, u * .5f), CornerRadius(u * .12f))
    val wheel = lay.p(x - d * .15f, g + .38f); drawCircle(Color(0xFF3A2614), u * .4f, wheel); drawCircle(Color(0xFF9A6A3A), u * .32f, wheel)
    for (k in 0 until 6) { val a = k * SiegePi / 3 + x; drawLine(Color(0xFF3A2614), wheel, wheel + Offset(cos(a), sin(a)) * (u * .3f), u * .06f) }
    drawCircle(Color(0xFF3A2614), u * .08f, wheel)
}

private fun DrawScope.drawSiegeBall(p: Offset, u: Float, kind: SiegeShot, t: Float, child: Boolean) {
    val r = u * (if (child) .2f else if (kind == SiegeShot.BOMB) .36f else .28f)
    drawCircle(Color.Black.copy(alpha = .25f), r, p + Offset(r * .2f, r * .3f))
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFF6A6E78), Color(0xFF1E2026)), p - Offset(r * .35f, r * .35f), r * 1.6f), r, p)
    if (kind == SiegeShot.BOMB) { drawLine(Color(0xFF8A6A40), p - Offset(0f, r), p - Offset(-r * .3f, r * 1.5f), r * .18f); val sp = p - Offset(-r * .3f, r * 1.55f); drawCircle(Color(0xFFFFD060), r * (.2f + .1f * sin(t * 40f)), sp); drawCircle(Color.White, r * .08f, sp) }
    if (kind == SiegeShot.SPLIT && !child) for (k in 0..2) { val a = k * 2 * SiegePi / 3 + t * 6f; drawCircle(Color(0xFF9AA0AA), r * .22f, p + Offset(cos(a), sin(a)) * (r * .55f)) }
    drawCircle(Color.White.copy(alpha = .5f), r * .25f, p - Offset(r * .35f, r * .35f))
}

// ==================== HOW TO PLAY AND COVER ====================

private fun DrawScope.siegeMoment(t: Float, ink: TextMeasurer, s: SiegeState, setUp: (SiegeScene) -> SiegeWorld?) {
    val lay = SiegeLayout(size); drawSiegeSky(lay, Look.dark, s.seed); val c = SiegeScene(); c.clock = t
    val w = setUp(c); drawSiegePlay(lay, c, s, w, if (w == null) SiegeStage.AIM else SiegeStage.FLY, Look.dark, SiegeShot.STONE, ink) { listOf("You", "Them")[it] }
}

/** A world after a shot, run up to [t] seconds, for the guide pages. */
private fun siegeAfter(s: SiegeState, angle: Float, power: Float, kind: SiegeShot, t: Float, c: SiegeScene): SiegeWorld {
    val w = SiegeWorld(s); w.fire(s.turn, angle, power, kind); var time = 0f
    while (time < t) { w.step(Siege.DT); w.balls.firstOrNull()?.let { b -> c.trail += Offset(b.x, b.y) }; time += Siege.DT }
    for ((x, y, r) in w.bursts) c.scorch += Triple(x, y, r)
    return w
}

/** An aim that hits the right-hand crown on a calm day, found the same way the computer does. */
private val siegeGuideState by lazy { Siege.start(2, false, true, 11).copy(wind = 0f) }
private val siegeGuideAim by lazy { val a = SiegeRules.bestAim(siegeGuideState, 0, 0f); a.first to a.second }

internal val CastleSiegeGuide = listOf(
    GuidePage("Pull back to aim", "Drag back from your cannon, like a slingshot. Further back fires harder. Let go to fire.", 3.4f) { t, ink ->
        val s = siegeGuideState; val (a, p) = siegeGuideAim; val k = glide(t, .3f, 1.6f); val lay = SiegeLayout(size)
        val g = Siege.groundAt(s.ground, Siege.cannonX(0)); val ang = 30f + (a - 30f) * k; val pw = .25f + (p - .25f) * k
        val from = lay.p(Siege.cannonX(0) + .6f, g + 1.4f); val dir = Offset(cos(ang * SiegePi / 180f), -sin(ang * SiegePi / 180f)); val reach = min(size.width, size.height) * .32f
        val finger = from - dir * (reach * pw * glide(t, .05f, .3f))
        siegeMoment(t, ink, s) { c -> c.angle = ang; c.power = pw
            if (t in .3f..2f) { c.pulling = true; c.pullFrom = from; c.pullTo = finger }
            if (t > 2f) siegeAfter(s, a, p, SiegeShot.STONE, t - 2f, c) else null }
        if (t < 2f) drawFinger(finger, min(size.width, size.height) * .12f, 1f, true)
    },
    GuidePage("Mind the wind", "The flag shows the wind. It pushes every ball, so allow for it.", 3.2f) { t, ink ->
        val s = siegeGuideState.copy(wind = -2.6f); val (a, p) = siegeGuideAim
        siegeMoment(t, ink, s) { c -> c.angle = a; c.power = p; if (t > .5f) siegeAfter(s, a, p, SiegeShot.STONE, t - .5f, c) else null }
    },
    GuidePage("Bring the walls down", "Blocks break and anything left hanging falls. Bombs and split shots are rare.", 3.4f) { t, ink ->
        val s = siegeGuideState; val (a, p) = siegeGuideAim
        siegeMoment(t, ink, s) { c -> c.angle = a - 6f; c.power = p * .97f; if (t > .3f) siegeAfter(s, a - 6f, p * .97f, SiegeShot.BOMB, t - .3f, c) else null }
    },
    GuidePage("Topple the crown", "Break their crown or knock it down to win. Play the computer or a friend.", 3.2f) { t, ink ->
        val s = siegeGuideState; val (a, p) = siegeGuideAim
        siegeMoment(t, ink, s) { c -> c.angle = a; c.power = p; if (t > .3f) siegeAfter(s, a, p, SiegeShot.STONE, t - .3f, c) else null }
    }
)

internal fun DrawScope.drawCastleSiegeCover() {
    val h = min(size.width, size.height); val c = center; val u = h / 9f
    drawCircle(Brush.verticalGradient(listOf(Color(0xFF6FB6F0), Color(0xFFF6E6C4)), c.y - h * .45f, c.y + h * .45f), h * .45f, c)
    drawPath(Path().apply { moveTo(c.x - h * .45f, c.y + u * 1.2f); quadraticTo(c.x, c.y + u * .2f, c.x + h * .45f, c.y + u * 1.2f); lineTo(c.x + h * .3f, c.y + h * .35f); lineTo(c.x - h * .3f, c.y + h * .35f); close() }, Color(0xFF6DB84E))
    // A small castle with its crown, and a ball flying at it.
    for ((i, hh) in listOf(2, 3, 4, 3, 2).withIndex()) for (r in 0 until hh) { val p = Offset(c.x - u * 1.6f + i * u * .72f, c.y + u * .6f - (r + 1) * u * .72f); drawRect(if (r < 2) Color(0xFFA9AEB6) else Color(0xFFB07A44), p, Size(u * .72f, u * .72f)); drawRect(Color.Black.copy(alpha = .3f), p, Size(u * .72f, u * .72f), style = Stroke(u * .05f)) }
    drawSiegeCrown(Rect(Offset(c.x - u * .2f, c.y + u * .6f - 5 * u * .72f), Size(u * .72f, u * .72f)), 1, 0f)
    for (k in 0 until 6) drawCircle(Color.White.copy(alpha = .3f + k * .1f), u * .08f, Offset(c.x - h * .38f + k * u * .4f, c.y - u * 1.2f - sin(k * .5f) * u * .9f))
    drawSiegeBall(Offset(c.x - u * 2.2f, c.y - u * 2.3f), u * 1.4f, SiegeShot.STONE, 0f, false)
}
