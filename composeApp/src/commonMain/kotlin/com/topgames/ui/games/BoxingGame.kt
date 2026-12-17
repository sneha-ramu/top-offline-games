package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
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
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val BoxingPi = PI.toFloat()
private val BoxingBlue = Color(0xFF2C63E0)
private val BoxingRed = Color(0xFFD8323A)
private val BoxingKits = listOf(
    Kit(Color(0xFFE9B994), trousers = Color(0xFF2456C9), trim = Color(0xFFD9A47F), skin = Color(0xFFE9B994), hair = Color(0xFF4A2E1C), hat = Hat.NONE, shorts = true, socks = Color(0xFF1E2230), shoes = Color(0xFF1E2230)),
    Kit(Color(0xFF9A6440), trousers = Color(0xFFC6262E), trim = Color(0xFF85553A), skin = Color(0xFF9A6440), hair = Color(0xFF15110F), hat = Hat.NONE, shorts = true, socks = Color(0xFFF2F2F2), shoes = Color(0xFFF2F2F2))
)
private val BoxingGloves = listOf(Color(0xFF2A5BE0), Color(0xFFD8262E))
private val BoxingReferee = Kit(Color(0xFFF7F7F4), trousers = Color(0xFF22232A), trim = Color(0xFFDDDDDD), skin = Color(0xFFD9A27A), hair = Color(0xFF8A8580), hat = Hat.NONE, sleeves = true, shoes = Color(0xFF15151A))
private enum class BoxingStage { READY, BELL, PLAY, REST, OVER }

private class BoxingScene(var fight: BoxingFight) {
    val cam = SportCamera(); val man = CameraMan(V3(0f, 2.0f, -6f), V3(0f, 1.15f, 0f), 1.1f); var clock = 0f
    val motes = Motes(200); val say = Duel2pSay()
    var shout = ""; var shoutAt = -9f; var shoutColour = Color.White
    var shake = 0f; var flash = 0f; var slow = 0f
    /** The pose each boxer shows, eased towards what he does. */
    val shown = arrayOf(BoxingPoses.guard(0f), BoxingPoses.guard(0f)); val ghost = floatArrayOf(100f, 100f)
    val guardBy = HashMap<PointerId, Int>(); val keys = HashSet<Key>()
    var refX = 0f; var refZ = 2.4f; var refArm = 0f; var crowdJoy = 0f
    val hits = ArrayList<BoxingHit>()
    var countShown = 0; var restAt = 0f; var camT = 0f
    /** Where each head was last drawn, in pixels, so words can pop up over it. */
    val headPx = arrayOf(Offset(100f, 100f), Offset(200f, 100f))
}

private class BoxingHit(val at: V3, val power: Float, val blocked: Boolean) { var age = 0f }

@Composable
internal fun BoxingGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { BoxingHall(game, state, store, endless) }
}

@Composable
private fun BoxingHall(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<DuoSave<BoxingState>>(store, game.id, session) { d -> d.solo == null || d.solo.endless == endless && (endless || d.solo.level == level) }
    var solo by remember(session) { mutableStateOf(saved?.solo ?: BoxingState(level, endless, seed = Random.nextInt(1, 1_000_000))) }
    var duo by remember(session) { mutableStateOf(saved?.duo ?: BoxingState(1, true, true, seed = Random.nextInt(1, 1_000_000))) }
    var two by remember(session) { mutableStateOf(saved?.two ?: false) }; var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { DuoSave(solo, duo, two) }
    val header = BotSkillLevel.fromId(state.config.botSkillId).ordinal
    key(two) {
        BoxingRing(game, store, if (two) duo else solo, { if (two) duo = it else solo = it }, header, two, endless, finished, state.dailyModeActive, onTwo = { if (it != two) { store.playTap(); two = it } }) { s ->
            if (two || endless) { val n = Boxing.next(s); if (!two) store.updateVaultBestScore(game, n.won * 100); if (two) duo = n else solo = n }
            else { finished = true
                if (s.result == 0) store.recordVaultWin(game, 120 + level * 15 + (if (s.how == "KO") 60 else 0) - s.a.downs * 25, if (s.how == "KO") "Knock-out!" else "Won on points!", Boxing.stars(s))
                else store.recordVaultLoss(game, if (s.result == 2) "A draw" else if (s.how == "KO") "Knocked out" else "Lost on points", "Slip a jab or a hook, then answer with a hook while he is open") }
        }
    }
}

@Composable
private fun BoxingRing(game: VaultGame, store: TopGamesStore, now: BoxingState, set: (BoxingState) -> Unit, header: Int, two: Boolean, endless: Boolean, finished: Boolean, daily: Boolean, onTwo: (Boolean) -> Unit, onEnd: (BoxingState) -> Unit) {
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer()
    val strength = now.level + if (endless) now.fights else 0
    val powers = floatArrayOf(1f, if (two) 1f else Boxing.power(strength))
    val bots = booleanArrayOf(false, !two)
    val scene = remember { BoxingScene(BoxingFight.from(now, powers, bots)) }; val clock = remember { SportClock(Boxing.DT) }
    var stage by remember { mutableStateOf(if (now.result >= 0) BoxingStage.OVER else BoxingStage.READY) }; var cheer by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableStateOf(0) }
    val latest by rememberUpdatedState(now)
    val bot = remember(strength, header, now.fights) { BoxingBot(1, Boxing.mix(strength, header), Random.nextInt()) }
    LaunchedEffect(Unit) { if (now.result >= 0) { delay(300); onEnd(now) } }
    fun name(who: Int) = if (two) (if (who == 0) "Blue" else "Red") else if (who == 0) "You" else "The computer"
    fun shout(text: String, col: Color = Color.White) { scene.shout = text; scene.shoutAt = scene.clock; scene.shoutColour = col }

    fun startRound() {
        val g = scene.fight; if (g.between) g.nextRound()
        stage = BoxingStage.BELL; shout("Round ${g.round}"); store.playClip("box_bell.wav", 0, .55f)
        scope.launch { delay(1100); if (stage == BoxingStage.BELL) { stage = BoxingStage.PLAY; shout("Box!", Color(0xFFFFD25E)); store.playClip("crowd_go.wav", gain = .35f) } }
    }

    fun fightOver() {
        val g = scene.fight; val s = g.save(latest); set(s); stage = BoxingStage.OVER
        scope.launch {
            delay(if (g.how == "KO") 2400 else 1500)
            val r = s.result; if (r == 0 || two && r == 1) store.playEffect(FoleyEffect.SUGAR_WIN); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            if (two || endless) { cheer = when { r == 2 -> "A draw"; two -> "${name(r)} wins!"; r == 0 -> "You win the fight!"; else -> "The computer wins" }; delay(1900); cheer = null }
            onEnd(s); if (!two && !endless) return@launch
            delay(60); scene.fight = BoxingFight.from(Boxing.next(s), powers, bots); stage = BoxingStage.READY
            scene.shown[0] = BoxingPoses.guard(0f); scene.shown[1] = BoxingPoses.guard(0f); scene.ghost[0] = 100f; scene.ghost[1] = 100f
        }
    }

    SportLoop(clock, stage != BoxingStage.READY && !finished) { dt0 ->
        val c = scene; val g = c.fight
        c.slow = max(0f, c.slow - dt0); clock.pace = if (c.slow > 0f) .35f else 1f
        val dt = dt0; c.clock += dt; c.motes.step(dt); c.say.step(dt); c.shake = max(0f, c.shake - dt * 3.2f); c.flash = max(0f, c.flash - dt * 4f)
        c.hits.forEach { it.age += dt }; c.hits.removeAll { it.age > .5f }
        val live = stage == BoxingStage.PLAY
        // Keys for a computer player.
        if (live) {
            val k = c.keys
            g.f[0].guard = c.guardBy.values.any { it == 0 } || (if (two) Key.S in k else Key.Spacebar in k)
            if (two) g.f[1].guard = c.guardBy.values.any { it == 1 } || Key.K in k
        } else for (b in g.f) { b.guard = false; b.want = null }
        if (!two && live) bot.drive(g, dt)
        val wasRound = g.round; val wasBetween = g.between
        g.step(if (live || stage == BoxingStage.OVER || stage == BoxingStage.REST) dt else 0f) { e, who, v ->
            val other = g.f[1 - who]; val head = boxingHead(other, c.shown[1 - who])
            when (e) {
                BoxingEvent.THROW -> store.playClip("box_whoosh.wav", if (v.toInt() == 0) 2 else -1, .25f)
                BoxingEvent.LAND, BoxingEvent.COUNTER -> {
                    val heavy = v > 9f; store.playClip(if (heavy) "box_punch.wav" else "box_jab.wav", Random.nextInt(-1, 2), (.35f + v * .035f).coerceAtMost(.95f))
                    c.hits += BoxingHit(head, v, false); c.shake = min(1f, c.shake + v * .045f); c.crowdJoy = min(1f, c.crowdJoy + v * .03f)
                    repeat((4 + v).toInt()) { val a = c.motes.rng.nextFloat() * 2 * BoxingPi; val s = 1.2f + c.motes.rng.nextFloat() * 2.2f; c.motes.add(head.x, head.y, cos(a) * s + g.f[who].facing * 1.4f, sin(a) * s + 1f, .016f + c.motes.rng.nextFloat() * .014f, .5f + c.motes.rng.nextFloat() * .3f, Color(0xFFDCEBFF), pull = -7f, kind = 1) }
                    val over = c.headPx[1 - who] - Offset(0f, 30f)
                    if (e == BoxingEvent.COUNTER) c.say.say("Counter!", over, Color(0xFFFFD25E), big = true)
                    else if (heavy) c.say.say(if (g.f[who].punch == BoxingPunch.UPPER) "Uppercut!" else "Hook!", over, Color.White)
                    if (who == 0 || two) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (heavy) store.playClip("crowd_ooh.wav", gain = .22f)
                }
                BoxingEvent.BLOCKED -> { store.playClip("box_block.wav", Random.nextInt(-1, 2), .45f); c.hits += BoxingHit(head, v, true) }
                BoxingEvent.SLIPPED -> { c.say.say("Slipped!", c.headPx[1 - who] - Offset(0f, 30f), Color(0xFF9EE7FF)); store.playClip("box_whoosh.wav", -3, .35f) }
                BoxingEvent.WHIFF -> {}
                BoxingEvent.DOWN -> { store.playClip("box_punch.wav", -3, .9f); c.slow = .9f; c.flash = 1f; c.shake = 1f; c.crowdJoy = 1f; store.playClip("crowd_cheer.wav", gain = .5f)
                    scope.launch { delay(650); store.playClip("box_canvas.wav", 0, .8f); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                    shout("Down!", Color(0xFFFFD25E)) }
                BoxingEvent.COUNT -> { store.playClip("box_count.wav", 0, .5f); c.countShown = v.toInt(); shout("${v.toInt()}", if (v >= 8f) Color(0xFFFF8A6A) else Color.White) }
                BoxingEvent.RISE -> { store.playClip("crowd_cheer.wav", gain = .35f); shout("He's up!", Color(0xFF9EE7FF)) }
                BoxingEvent.KO -> { shout("Knock-out!", Color(0xFFFFD25E)); store.playClip("box_bell.wav", 0, .6f); store.playClip("crowd_cheer.wav", gain = .6f) }
                BoxingEvent.BELL -> { store.playClip("box_bell.wav", 0, .55f) }
            }
        }
        c.crowdJoy = max(0f, c.crowdJoy - dt * .5f)
        if (live && g.over) fightOver()
        else if (live && g.between && !wasBetween) { stage = BoxingStage.REST; c.restAt = c.clock; set(g.save(latest)); shout("End of round $wasRound") }
        // Poses and the ghost of lost health.
        for (i in 0..1) { val b = g.f[i]; val target = BoxingPoses.of(b, c.clock + i * 1.3f); c.shown[i] = c.shown[i].mix(target, 1f - exp(-dt * (if (b.act == BoxingAct.PUNCH) 38f else 16f)))
            c.ghost[i] = if (c.ghost[i] > b.health) max(b.health, c.ghost[i] - dt * 22f) else b.health }
        // The referee keeps out of the way, and steps in for a count.
        val mid = (g.f[0].x + g.f[1].x) / 2; val goal = if (g.counting >= 0) g.f[g.counting].x - g.f[g.counting].facing * .2f else (mid + .95f).coerceIn(-2.1f, 2.1f)
        c.refX += (goal - c.refX) * min(1f, dt * 2f); c.refZ += ((if (g.counting >= 0) 1.45f else 2.45f) - c.refZ) * min(1f, dt * 2f); c.refArm = if (g.counting >= 0) ((g.countT % Boxing.COUNT_STEP) / Boxing.COUNT_STEP) else max(0f, c.refArm - dt * 3f)
        if ((c.clock * 1f).toInt() != ((c.clock - dt) * 1f).toInt()) tick++
    }
    // The fight saved once a second while it moves, and when left.
    LaunchedEffect(tick) { if (stage == BoxingStage.PLAY) set(scene.fight.save(latest)) }

    fun act(who: Int, kind: Int) {
        val g = scene.fight; val b = g.f[who]
        if (stage == BoxingStage.READY && !finished && latest.result < 0) { startRound(); store.playTap(); return }
        if (stage == BoxingStage.REST && g.between) { if (scene.clock - scene.restAt > 1.4f) startRound(); return }
        if (stage != BoxingStage.PLAY) return
        if (g.counting == who) { g.tapRise(who); store.playClip("box_count.wav", 4, .2f); return }
        when (kind) { 0 -> b.want = BoxingPunch.JAB; 1 -> b.want = BoxingPunch.HOOK; 2 -> b.want = BoxingPunch.UPPER; 3 -> b.slip = true }
    }

    SportTable(
        top = { m, _ ->
            val g = scene.fight; tick
            val title = when { two -> "Two players"; endless -> "Endless  ·  Fight ${now.fights + 1}"; else -> "Level ${now.level}" } + "  ·  Round ${g.round} of ${Boxing.ROUNDS}"
            DuoCard(m, title, Side(if (two) "Blue" else "You", "${g.cardA.indices.count { g.cardA[it] > g.cardB[it] }}", g.f[0].act == BoxingAct.WIN, BoxingBlue) { if (two || endless) PartyWins(now.won) },
                Side(if (two) "Red" else "Computer", "${g.cardB.indices.count { g.cardB[it] > g.cardA[it] }}", g.f[1].act == BoxingAct.WIN, BoxingRed) { if (two || endless) PartyWins(now.lost) })
        },
        tools = { m, wide -> DuoTools(m, wide, two, { if (stage != BoxingStage.OVER) onTwo(it) }, if (daily || two) null else { mm -> EndlessTool(mm, store, game.id, endless, !finished && stage != BoxingStage.OVER) }) }, slim = .56f, broad = 1.9f
    ) { _ ->
        Box(Modifier.fillMaxSize()) {
            Canvas(Modifier.fillMaxSize().sportFrame().semantics { contentDescription = "Boxing ring. Round ${scene.fight.round}. Tap to jab, swipe towards the other boxer to hook, swipe up to uppercut, swipe down to slip, hold to block" }
                .arcadeKeys { key, down ->
                    val one = mapOf(Key.J to 0, Key.DirectionRight to 1, Key.K to 1, Key.DirectionUp to 2, Key.I to 2, Key.L to 3, Key.DirectionDown to 3)
                    val p1 = mapOf(Key.A to 0, Key.D to 1, Key.W to 2, Key.X to 3); val p2 = mapOf(Key.J to 0, Key.H to 1, Key.I to 2, Key.M to 3)
                    val used = key in one || key in p1 || key in p2 || key == Key.Spacebar || key == Key.S || key == Key.K
                    if (!used) return@arcadeKeys false
                    if (down && key !in scene.keys) {
                        if (two) { p1[key]?.let { act(0, it) }; p2[key]?.let { act(1, it) } } else one[key]?.let { act(0, it) } ?: run { if (key == Key.Spacebar && stage != BoxingStage.PLAY) act(0, 0) }
                    }
                    if (down) scene.keys += key else scene.keys -= key
                    true
                }
                .pointerInput(two) {
                    awaitPointerEventScope {
                        class Touch(val who: Int, val at: Offset, val time: Long) { var done = false }
                        val touches = HashMap<PointerId, Touch>()
                        while (true) {
                            val e = awaitPointerEvent()
                            for (ch in e.changes) {
                                if (ch.pressed && !ch.previousPressed) {
                                    val who = if (two && ch.position.x > size.width / 2) 1 else 0
                                    touches[ch.id] = Touch(who, ch.position, ch.uptimeMillis)
                                    val g = scene.fight
                                    if (stage != BoxingStage.PLAY || g.counting == who) { act(who, 0); touches[ch.id]?.done = true }
                                    else scene.guardBy[ch.id] = who
                                    ch.consume()
                                }
                                val t = touches[ch.id] ?: continue
                                if (!t.done) {
                                    val d = ch.position - t.at; val far = 30f * density
                                    if (d.getDistance() > far) {
                                        t.done = true; scene.guardBy.remove(ch.id); val face = if (t.who == 0) 1f else -1f
                                        val kind = when { -d.y > abs(d.x) * .8f -> 2; d.y > abs(d.x) * .8f -> 3; d.x * face > 0f -> 1; else -> 3 }
                                        act(t.who, kind)
                                    } else if (!ch.pressed && ch.uptimeMillis - t.time < 220) { t.done = true; act(t.who, 0) }
                                }
                                if (!ch.pressed) { touches.remove(ch.id); scene.guardBy.remove(ch.id) }
                                ch.consume()
                            }
                        }
                    }
                }) {
                clock.frame
                drawBoxingScene(scene, ink, two, clock.step)
            }
            Duel2pSayLayer(scene.say, Modifier.fillMaxSize())
            Cheer(cheer)
            val g = scene.fight
            if (stage == BoxingStage.READY && !finished && cheer == null) NotePill(if (now.fights == 0 && g.round == 1 && g.clock >= Boxing.ROUND) (if (two) "Knock out your friend or win on points. Touch to start" else "Knock him out or win on points. Touch to start") else "Touch to go on", BiasAlignment(0f, .42f))
            if (stage == BoxingStage.REST && cheer == null) NotePill("Touch to start round ${g.round + 1}", BiasAlignment(0f, .42f))
            if (stage == BoxingStage.PLAY && g.counting >= 0 && (two || g.counting == 0) && !g.over) NotePill(if (two) "${name(g.counting)}: tap fast to get up!" else "Tap fast to get up!", BiasAlignment(0f, .42f))
        }
    }
}

// ==================== POSES ====================

/** Poses for a boxer in an orthodox stance: left hand and left foot in front. The figure looks along its own z. */
private object BoxingPoses {
    private fun v(x: Float, y: Float, z: Float) = V3(x, y, z)
    fun guard(t: Float) = Pose(hip = v(.01f * sin(t * 3.1f), .86f + .022f * sin(t * 6.2f), 0f), lean = v(0f, .50f, .07f), hipTurn = .35f, turn = .50f,
        lh = v(-.06f, 1.40f + .02f * sin(t * 6.2f + .5f), .30f), rh = v(.10f, 1.42f + .015f * sin(t * 6.2f), .13f), lf = v(-.13f, .07f, .24f), rf = v(.15f, .07f, -.24f), nod = -.12f, rt = -.25f)
    val block = Pose(hip = v(0f, .83f, -.02f), lean = v(0f, .49f, .10f), hipTurn = .3f, turn = .25f, lh = v(-.05f, 1.50f, .24f), rh = v(.07f, 1.50f, .22f), lf = v(-.13f, .07f, .24f), rf = v(.15f, .07f, -.24f), nod = -.3f, rt = -.25f)
    private val jab = Track(
        0f to guard(0f),
        .07f to Pose(hip = v(0f, .85f, .02f), lean = v(0f, .50f, .10f), hipTurn = .45f, turn = .75f, lh = v(-.06f, 1.40f, .45f), rh = v(.10f, 1.42f, .13f), lf = v(-.13f, .07f, .30f), rf = v(.15f, .07f, -.22f), nod = -.15f),
        BoxingPunch.JAB.windup to Pose(hip = v(0f, .84f, .06f), lean = v(0f, .49f, .16f), hipTurn = .55f, turn = .95f, lh = v(-.02f, 1.43f, .80f), rh = v(.10f, 1.42f, .15f), lf = v(-.13f, .07f, .36f), rf = v(.15f, .07f, -.20f), nod = -.15f),
        BoxingPunch.JAB.windup + BoxingPunch.JAB.recover to guard(0f))
    private val hook = Track(
        0f to guard(0f),
        .12f to Pose(hip = v(0f, .84f, -.02f), lean = v(0f, .50f, .04f), hipTurn = .6f, turn = .85f, lh = v(-.08f, 1.40f, .26f), rh = v(.30f, 1.38f, .02f), lf = v(-.13f, .07f, .24f), rf = v(.15f, .07f, -.24f), nod = -.15f, rt = -.4f),
        BoxingPunch.HOOK.windup to Pose(hip = v(0f, .84f, .06f), lean = v(0f, .49f, .16f), hipTurn = -.25f, turn = -.55f, lh = v(-.18f, 1.36f, .16f), rh = v(-.04f, 1.46f, .62f), lf = v(-.13f, .07f, .26f), rf = v(.12f, .10f, -.18f), nod = -.12f, rt = -.9f),
        BoxingPunch.HOOK.windup + .12f to Pose(hip = v(0f, .84f, .05f), lean = v(0f, .49f, .14f), hipTurn = -.35f, turn = -.7f, lh = v(-.18f, 1.36f, .14f), rh = v(-.22f, 1.40f, .45f), lf = v(-.13f, .07f, .26f), rf = v(.12f, .10f, -.18f), nod = -.1f, rt = -.9f),
        BoxingPunch.HOOK.windup + BoxingPunch.HOOK.recover to guard(0f))
    private val upper = Track(
        0f to guard(0f),
        .16f to Pose(hip = v(0f, .74f, -.02f), lean = v(.02f, .47f, .14f), hipTurn = .5f, turn = .6f, lh = v(-.07f, 1.32f, .26f), rh = v(.16f, .98f, .22f), lf = v(-.15f, .07f, .26f), rf = v(.16f, .07f, -.24f), nod = -.2f, rt = -.3f),
        BoxingPunch.UPPER.windup to Pose(hip = v(0f, .90f, .08f), lean = v(0f, .50f, .10f), hipTurn = -.1f, turn = -.35f, lh = v(-.12f, 1.36f, .20f), rh = v(.00f, 1.66f, .52f), lf = v(-.13f, .07f, .28f), rf = v(.14f, .14f, -.18f), nod = .1f, rt = -.9f),
        BoxingPunch.UPPER.windup + BoxingPunch.UPPER.recover to guard(0f))
    private val slip = Track(
        0f to guard(0f),
        .12f to Pose(hip = v(0f, .74f, -.14f), lean = v(.10f, .42f, -.10f), hipTurn = .3f, turn = .55f, lh = v(-.04f, 1.20f, .22f), rh = v(.12f, 1.22f, .08f), lf = v(-.15f, .07f, .24f), rf = v(.17f, .07f, -.26f), nod = -.35f, rt = -.2f),
        .34f to Pose(hip = v(0f, .76f, -.12f), lean = v(.08f, .43f, -.08f), hipTurn = .3f, turn = .55f, lh = v(-.04f, 1.22f, .24f), rh = v(.12f, 1.24f, .10f), lf = v(-.15f, .07f, .24f), rf = v(.17f, .07f, -.26f), nod = -.3f),
        Boxing.SLIP to guard(0f))
    fun hurt(k: Float, up: Boolean) = Pose(hip = v(0f, .86f, -.06f * k), lean = v(.03f, .48f, -.18f * k), hipTurn = .3f, turn = .3f, lh = v(-.20f, 1.24f, .22f), rh = v(.22f, 1.22f, .10f), lf = v(-.13f, .07f, .24f), rf = v(.15f, .07f, -.26f),
        head = if (up) 0f else .55f * k, nod = if (up) .55f * k else .15f)
    val down = Pose(hip = v(0f, .40f, -.18f), lean = v(.02f, .44f, .20f), hipTurn = .1f, turn = .1f, lh = v(-.22f, .10f, .30f), rh = v(.20f, .70f, .22f), lf = v(-.14f, .07f, .38f), rf = v(.16f, .05f, -.52f), nod = -.6f, rt = .9f)
    val out = Pose(hip = v(0f, .13f, -.42f), lean = v(0f, .10f, -.49f), hipTurn = 0f, turn = 0f, lh = v(-.48f, .10f, -.62f), rh = v(.46f, .10f, -.42f), lf = v(-.16f, .07f, .45f), rf = v(.20f, .14f, .32f), nod = .3f, roll = 1.2f)
    fun of(b: BoxingFighter, t: Float): Pose = when (b.act) {
        BoxingAct.GUARD -> guard(t)
        BoxingAct.BLOCK -> block
        BoxingAct.PUNCH -> when (b.punch) { BoxingPunch.JAB -> jab; BoxingPunch.HOOK -> hook; BoxingPunch.UPPER -> upper }.at(b.t)
        BoxingAct.SLIP -> slip.at(b.t)
        BoxingAct.HURT -> hurt((1f - b.t / b.extra.coerceAtLeast(.05f)).coerceIn(0f, 1f) * min(1f, b.shock + .5f), b.lastHit == BoxingPunch.UPPER)
        BoxingAct.DOWN -> down
        BoxingAct.RISE -> down.mix(guard(t), glide(b.t, 0f, .85f))
        BoxingAct.OUT -> out
        BoxingAct.WIN -> Moves.cheer(t).with(lh = V3(-.30f, 1.86f + .08f * abs(sin(t * 5f)), .10f), rh = V3(.30f, 1.86f + .08f * abs(sin(t * 5f + 1f)), .10f))
    }
    fun facing(side: Int) = if (side == 0) BoxingPi / 2 else -BoxingPi / 2
}

/** From a boxer's own frame to the ring. */
private fun boxingWorld(x: Float, side: Int, p: V3): V3 { val f = BoxingPoses.facing(side); return V3(x + p.x * cos(f) + p.z * sin(f), p.y, -p.x * sin(f) + p.z * cos(f)) }
private fun boxingHead(b: BoxingFighter, pose: Pose): V3 { val hip = pose.v(0); val lean = pose.v(3); return boxingWorld(b.x, b.side, hip + lean + V3(0f, .17f, 0f) + lean.unit() * .02f) }

// ==================== DRAWING ====================

private val BoxingCrowdCache = HashMap<Boolean, ImageBitmap>()
private fun boxingCrowd(dark: Boolean) = BoxingCrowdCache.getOrPut(dark) {
    bake(1024, 300) {
        val rng = Random(17); val rows = 7; val rh = size.height / rows
        drawRect(if (dark) Color(0xFF0D0A16) else Color(0xFF4A3A4A))
        for (r in 0 until rows) {
            val y = r * rh; val n = 46 + r * 2; val sw = size.width / n
            drawRect(if (dark) Color(0xFF1A1426) else Color(0xFF5E4A58), Offset(0f, y + rh * .78f), Size(size.width, rh * .22f))
            for (i in 0 until n) {
                val x = (i + .5f + (r % 2) * .5f) * sw + (rng.nextFloat() - .5f) * sw * .3f; if (rng.nextFloat() < .05f) continue
                val shirt = listOf(Color(0xFF2F3F6E), Color(0xFF7A2A36), Color(0xFF2E5A48), Color(0xFF6A5A3A), Color(0xFF4A3466), Color(0xFF8A8A96), Color(0xFF222230))[rng.nextInt(7)]
                val col = if (dark) lerp(shirt, Color(0xFF0D0A16), .55f) else lerp(shirt, Color(0xFFB8A8B0), .12f)
                val face = listOf(Color(0xFFE0B08A), Color(0xFFB57A52), Color(0xFF7A4E34), Color(0xFFF0C8A4))[rng.nextInt(4)].let { if (dark) lerp(it, Color(0xFF0D0A16), .55f) else it }
                val cy = y + rh * .42f; val k = .85f + rng.nextFloat() * .3f
                drawRoundRect(col, Offset(x - sw * .36f * k, cy), Size(sw * .72f * k, rh * .55f), CornerRadius(sw * .3f))
                drawCircle(face, sw * .22f * k, Offset(x, cy - rh * .06f))
                drawArc(if (dark) Color(0xFF07060C) else Color(0xFF3A2A22), 180f, 180f, true, Offset(x - sw * .23f * k, cy - rh * .06f - sw * .24f * k), Size(sw * .46f * k, sw * .3f * k))
                if (rng.nextFloat() < .05f) drawRoundRect(Color(0xFFE8F0FF).copy(alpha = if (dark) .9f else .5f), Offset(x + sw * .15f, cy - rh * .3f), Size(sw * .22f, sw * .34f), CornerRadius(sw * .05f))
            }
        }
    }
}

private fun DrawScope.drawBoxingScene(c: BoxingScene, ink: TextMeasurer, two: Boolean, step: Float) {
    val dark = Look.dark; val g = c.fight; val cam = c.cam
    // The camera: side on, following the middle of the two, closer for a count.
    val aspect = size.width / size.height; val mid = (g.f[0].x + g.f[1].x) / 2
    val dist = 6.2f; val wantW = if (aspect < 1f) 3.05f else 5.0f; val zoom = (dist * aspect / wantW).coerceIn(.8f, dist / 2.8f)
    val focus = if (g.counting >= 0) g.f[g.counting].x * .6f + mid * .4f else mid
    val k = if (g.counting >= 0 || g.over) 1.12f else 1f
    val frameDt = (c.clock - c.camT).coerceIn(0f, .05f); c.camT = c.clock
    c.man.follow(V3(focus * .85f, 2.05f, -dist), V3(focus, 1.12f, 0f), zoom * k, frameDt, 3.5f)
    cam.mid = if (aspect < 1f) .53f else .54f; c.man.set(cam, size)
    val sh = if (c.shake > 0f) Offset(sin(c.clock * 71f) * c.shake * size.minDimension * .012f, cos(c.clock * 57f) * c.shake * size.minDimension * .010f) else Offset.Zero
    translate(sh.x, sh.y) {
        drawBoxingArena(c, cam, dark)
        drawBoxingFloor(c, cam, dark)
        // Far ropes, the referee, the boxers, the near rope.
        drawBoxingRopes(cam, far = true, dark)
        val refPose = if (g.counting >= 0) Moves.stand.with(rh = V3(.30f, 1.20f + .55f * (1f - c.refArm), .30f), lh = V3(-.25f, .95f, .1f), nod = -.3f) else Moves.idle(c.clock).with(lh = V3(-.25f, 1.05f, .25f), rh = V3(.25f, 1.05f, .25f))
        drawFigure(cam, V3(c.refX, 0f, c.refZ), if (g.counting >= 0) (if (g.f[g.counting].x > c.refX) BoxingPi * .7f else -BoxingPi * .7f) else BoxingPi, refPose, BoxingReferee, dim = if (dark) .12f else 0f)
        val bowAt = cam.at(V3(c.refX, 1.43f, c.refZ - .1f)); val bs = cam.scale(V3(c.refX, 1.43f, c.refZ - .1f)) * .05f
        drawPath(Path().apply { moveTo(bowAt.x, bowAt.y); lineTo(bowAt.x - bs * 1.6f, bowAt.y - bs); lineTo(bowAt.x - bs * 1.6f, bowAt.y + bs); close(); moveTo(bowAt.x, bowAt.y); lineTo(bowAt.x + bs * 1.6f, bowAt.y - bs); lineTo(bowAt.x + bs * 1.6f, bowAt.y + bs); close() }, Color(0xFF15151A))
        val order = if (g.f[1].act == BoxingAct.PUNCH && g.f[0].act != BoxingAct.PUNCH) listOf(0, 1) else listOf(1, 0)
        for (i in order) drawBoxingBoxer(c, i)
        for (h in c.hits) drawBoxingHit(cam, h)
        c.motes.each { m -> val p = cam.at(V3(m.x, m.y, -.2f)); val r = m.r * cam.scale(V3(m.x, m.y, 0f)); drawCircle(m.color.copy(alpha = (1f - m.k) * .9f), r.coerceAtLeast(1f), p) }
        drawBoxingRopes(cam, far = false, dark)
    }
    // Light from the rig over the ring, and a flash on a knock-down.
    if (c.flash > 0f) drawRect(Color.White.copy(alpha = c.flash * .35f))
    drawRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = if (dark) .45f else .25f)), center, size.maxDimension * .75f))
    drawBoxingHud(c, ink, two)
    // Two players: each owns a half of the screen; a faint split and the two names say whose is whose.
    if (two) {
        drawLine(Color.White.copy(alpha = .22f), Offset(size.width / 2, size.height * .62f), Offset(size.width / 2, size.height * .97f), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 8.dp.toPx())))
        val s = min(size.width, size.height) * .038f
        duel2pText(ink, "Blue side", Offset(size.width * .25f, size.height * .95f), s, Color(0xFF9EC2FF))
        duel2pText(ink, "Red side", Offset(size.width * .75f, size.height * .95f), s, Color(0xFFFFA8A8))
    }
    val since = c.clock - c.shoutAt; drawShout(ink, c.shout, since, Offset(size.width / 2, size.height * .30f), min(size.width * .14f, size.height * .09f), c.shoutColour, if (c.shout.length <= 2) .8f else 1.5f)
}

private fun DrawScope.drawBoxingArena(c: BoxingScene, cam: SportCamera, dark: Boolean) {
    val hz = cam.horizon
    // The hall: dark at the roof, warmer near the ring.
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF07060D), Color(0xFF151024), Color(0xFF2A1A2E)) else listOf(Color(0xFF3A2C3E), Color(0xFF6A4E5C), Color(0xFF9A7468)), 0f, hz + size.height * .1f))
    // Tiers of people rising away behind the ring.
    val crowd = boxingCrowd(dark)
    for ((i, z) in listOf(15f, 11f, 7.2f).withIndex()) {
        val base = 1.0f + (2 - i) * .9f; val tl = cam.at(V3(-16f, base + 3.4f, z)); val br = cam.at(V3(16f, base - .2f, z))
        if (br.x <= tl.x || br.y <= tl.y) continue
        drawImage(crowd, IntOffset(0, 0), IntSize(crowd.width, crowd.height), IntOffset(tl.x.toInt(), tl.y.toInt()), IntSize((br.x - tl.x).toInt().coerceAtLeast(1), (br.y - tl.y).toInt().coerceAtLeast(1)), alpha = 1f, filterQuality = FilterQuality.Low)
        drawRect(Color.Black.copy(alpha = if (dark) .32f - i * .08f else .18f - i * .05f), tl, Size(br.x - tl.x, br.y - tl.y))
        // The rail in front of each tier.
        drawRect(if (dark) Color(0xFF2A2236) else Color(0xFF6E5A66), Offset(tl.x, br.y - (br.y - tl.y) * .06f), Size(br.x - tl.x, (br.y - tl.y) * .06f))
    }
    // Camera flashes and phone lights in the crowd, more when it gets loud.
    val rng = Random((c.clock * 9f).toInt()); repeat(if (c.crowdJoy > .4f) 4 else 1) { if (rng.nextFloat() < .3f + c.crowdJoy * .6f) { val p = cam.at(V3(rng.nextFloat() * 24f - 12f, 1.5f + rng.nextFloat() * 4f, 7.5f + rng.nextFloat() * 7f)); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .9f), Color.Transparent), p, size.minDimension * .03f), size.minDimension * .03f, p) } }
    // Beams from the lights over the ring, swaying slowly through the haze.
    val ringTop = cam.at(V3(0f, 0f, 0f)).y
    for (i in 0..3) { val sway = sin(c.clock * .3f + i * 1.7f) * size.width * .05f; val top = Offset(size.width * (.12f + i * .25f) + sway, -size.height * .05f); val a = cam.at(V3(-2.2f + i * 1.45f, 0f, .5f))
        drawPath(Path().apply { moveTo(top.x - size.width * .015f, top.y); lineTo(top.x + size.width * .015f, top.y); lineTo(a.x + size.width * .16f, a.y); lineTo(a.x - size.width * .16f, a.y); close() },
            Brush.verticalGradient(listOf(Color(0xFFFFF3D6).copy(alpha = if (dark) .16f else .09f), Color(0xFFFFF3D6).copy(alpha = 0f)), top.y, ringTop + size.height * .05f)) }
    // The light rig itself at the top.
    val rigY = size.height * .035f; drawRect(Color(0xFF15131C), Offset(0f, rigY - size.height * .006f), Size(size.width, size.height * .012f))
    for (i in 0 until 6) { val x = size.width * (.08f + i * .168f); drawRoundRect(Color(0xFF26232E), Offset(x - size.width * .03f, rigY), Size(size.width * .06f, size.height * .03f), CornerRadius(size.width * .01f))
        drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, Color(0xFFFFE6B0), Color.Transparent), Offset(x, rigY + size.height * .028f), size.width * .05f), Offset(x - size.width * .05f, rigY + size.height * .012f), Size(size.width * .10f, size.height * .03f)) }
}

private fun DrawScope.drawBoxingFloor(c: BoxingScene, cam: SportCamera, dark: Boolean) {
    val e = 3f
    fun quad(a: V3, b: V3, cc: V3, d: V3) = Path().apply { val p = listOf(a, b, cc, d).map { cam.at(it) }; moveTo(p[0].x, p[0].y); p.drop(1).forEach { lineTo(it.x, it.y) }; close() }
    // The raised platform: its front skirt with a band of the two corner colours.
    val skirt = quad(V3(-e - .4f, 0f, -e - .4f), V3(e + .4f, 0f, -e - .4f), V3(e + .4f, -1.1f, -e - .4f), V3(-e - .4f, -1.1f, -e - .4f))
    drawPath(skirt, Brush.verticalGradient(listOf(Color(0xFF1C2A5A), Color(0xFF0E1430)), cam.at(V3(0f, 0f, -e)).y, cam.at(V3(0f, -1.1f, -e)).y))
    val band0 = cam.at(V3(-e - .4f, -.25f, -e - .4f)); val band1 = cam.at(V3(e + .4f, -.38f, -e - .4f))
    drawRect(Brush.horizontalGradient(listOf(BoxingBlue, Color(0xFFF2F2F2), BoxingRed), band0.x, band1.x), band0, Size(band1.x - band0.x, band1.y - band0.y))
    // The canvas: pale, a little worn, brightest under the lights.
    val apron = quad(V3(-e - .4f, 0f, -e - .4f), V3(e + .4f, 0f, -e - .4f), V3(e + .4f, 0f, e + .4f), V3(-e - .4f, 0f, e + .4f))
    drawPath(apron, Color(0xFF1C2A5A))
    val floor = quad(V3(-e, 0f, -e), V3(e, 0f, -e), V3(e, 0f, e), V3(-e, 0f, e))
    val centre = cam.at(V3(0f, 0f, 0f)); val r = cam.scale(V3(0f, 0f, 0f)) * 4.2f
    drawPath(floor, com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFF2F1EA), Color(0xFFCFD3DA), Color(0xFF8E97A8)), centre, r))
    // The emblem in the middle: a ring of stars round a circle.
    val m = Path(); for (i in 0..40) { val a = i * 2 * BoxingPi / 40; val p = cam.at(V3(cos(a) * 1.3f, 0f, sin(a) * 1.3f)); if (i == 0) m.moveTo(p.x, p.y) else m.lineTo(p.x, p.y) }
    drawPath(m, Color(0xFF2C3E7A).copy(alpha = .18f)); drawPath(m, Color(0xFF2C3E7A).copy(alpha = .35f), style = Stroke(cam.scale(V3.Zero) * .05f))
    for (i in 0 until 10) { val a = i * 2 * BoxingPi / 10 + .3f; val p = cam.at(V3(cos(a) * 1.05f, 0f, sin(a) * 1.05f)); val s = cam.scale(V3(cos(a), 0f, sin(a))) * .09f; drawBoxingStar(p, s, Color(0xFFD8323A).copy(alpha = .45f)) }
    // Scuffs where feet have turned.
    for (i in 0 until 14) { val p = cam.at(V3(scatter(i, 3) * 4.6f - 2.3f, 0f, scatter(i, 5) * 3f - 1.5f)); drawOval(Color(0xFF6A7080).copy(alpha = .07f), p - Offset(r * .03f, r * .008f), Size(r * .06f, r * .016f)) }
    // Shadows of the boxers, soft and wide under the lights.
    for (b in c.fight.f) { val p = cam.at(V3(b.x, 0f, 0f)); val s = cam.scale(V3(b.x, 0f, 0f)); drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.Black.copy(alpha = .30f), Color.Transparent), p, s * .7f), p - Offset(s * .7f, s * .16f), Size(s * 1.4f, s * .32f)) }
}

private fun DrawScope.drawBoxingStar(c: Offset, r: Float, col: Color) {
    if (r < .5f) return
    val p = Path(); for (i in 0 until 10) { val a = -BoxingPi / 2 + i * BoxingPi / 5; val rr = if (i % 2 == 0) r else r * .45f; val q = c + Offset(cos(a) * rr, sin(a) * rr * .45f); if (i == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }; p.close(); drawPath(p, col)
}

private fun DrawScope.drawBoxingRopes(cam: SportCamera, far: Boolean, dark: Boolean) {
    val e = 3f; val heights = listOf(.42f, .82f, 1.22f); val cols = listOf(Color(0xFF2350C8), Color(0xFFF4F4F4), Color(0xFFD8262E))
    fun rope(a: V3, b: V3, col: Color, sag: Float) {
        if (!cam.sees(a, .5f) || !cam.sees(b, .5f)) return
        val p = Path(); for (i in 0..12) { val k = i / 12f; val w = a.to(b, k) - V3(0f, sag * sin(k * BoxingPi), 0f); val o = cam.at(w); if (i == 0) p.moveTo(o.x, o.y) else p.lineTo(o.x, o.y) }
        val s = cam.scale(a.to(b, .5f)) * .045f
        drawPath(p, Color.Black.copy(alpha = .25f), style = Stroke(s * 1.5f, cap = StrokeCap.Round)); drawPath(p, col.lit(-.15f), style = Stroke(s, cap = StrokeCap.Round))
        translate(0f, -s * .22f) { drawPath(p, col.lit(.45f).copy(alpha = .8f), style = Stroke(s * .3f, cap = StrokeCap.Round)) }
    }
    fun post(x: Float, z: Float, pad: Color) {
        val a = cam.at(V3(x, 0f, z)); val b = cam.at(V3(x, 1.42f, z)); val s = cam.scale(V3(x, .7f, z)) * .07f
        drawLine(Color(0xFF8C93A0), a, b, s, StrokeCap.Round); drawLine(Color.White.copy(alpha = .5f), a - Offset(s * .25f, 0f), b - Offset(s * .25f, 0f), s * .25f)
        for (h in heights) { val p = cam.at(V3(x, h, z)); drawRoundRect(pad.lit(-.1f), p - Offset(s * 1.3f, s * 1.5f), Size(s * 2.6f, s * 3f), CornerRadius(s)); drawRoundRect(pad.lit(.3f), p - Offset(s * 1.1f, s * 1.4f), Size(s * 1.2f, s * 2.6f), CornerRadius(s * .7f)) }
    }
    if (far) {
        post(-e, e, BoxingBlue); post(e, e, BoxingRed)
        for ((i, h) in heights.withIndex()) { rope(V3(-e, h, e), V3(e, h, e), cols[i], .03f); rope(V3(-e, h, -e), V3(-e, h, e), cols[i], .04f); rope(V3(e, h, -e), V3(e, h, e), cols[i], .04f) }
    } else {
        rope(V3(-e, heights[0], -e), V3(e, heights[0], -e), cols[0], .05f)
        post(-e, -e, Color(0xFFF2F2F2)); post(e, -e, Color(0xFFF2F2F2))
    }
}

private fun DrawScope.drawBoxingBoxer(c: BoxingScene, i: Int) {
    val b = c.fight.f[i]; val cam = c.cam; val pose = c.shown[i]; val face = BoxingPoses.facing(i); val place = V3(b.x, 0f, 0f)
    val hands = listOf(pose.v(8), pose.v(11)).map { boxingWorld(b.x, i, it) }
    val shoulders = listOf(V3(-.19f, 0f, 0f), V3(.19f, 0f, 0f)).map { boxingWorld(b.x, i, pose.v(0) + pose.v(3) + it - V3(0f, .05f, 0f)) }
    val near = if (hands[0].z < hands[1].z) 0 else 1
    drawBoxingGlove(cam, hands[1 - near], shoulders[1 - near], BoxingGloves[i], .82f)
    drawFigure(cam, place, face, pose, BoxingKits[i])
    // A sheen of sweat on the shoulders under the lights.
    c.headPx[i] = cam.at(boxingHead(b, pose))
    val chest = cam.at(boxingWorld(b.x, i, pose.v(0) + pose.v(3) * .8f)); val s = cam.scale(place + V3(0f, 1.3f, 0f))
    drawOval(Color.White.copy(alpha = .10f), chest - Offset(s * .12f, s * .2f), Size(s * .1f, s * .05f))
    drawBoxingGlove(cam, hands[near], shoulders[near], BoxingGloves[i], 1f)
    // Stars round the head of a boxer who is rocked.
    if (b.act == BoxingAct.DOWN || b.act == BoxingAct.HURT && b.shock > .7f) {
        val h = cam.at(boxingHead(b, pose) + V3(0f, .2f, 0f)); val r = cam.scale(place + V3(0f, 1.6f, 0f)) * .2f
        for (k in 0 until 4) { val a = c.clock * 4f + k * BoxingPi / 2; drawBoxingStar(h + Offset(cos(a) * r, sin(a) * r * .35f), r * .25f, Color(0xFFFFD25E)) }
    }
}

/** A padded glove: a round fist, the thumb along the top, a white cuff at the wrist, a shine from the lights. */
private fun DrawScope.drawBoxingGlove(cam: SportCamera, hand: V3, shoulder: V3, col: Color, light: Float) {
    if (!cam.sees(hand, .3f)) return
    val dir = (hand - shoulder).let { V3(it.x, it.y, it.z).unit() }
    val c = cam.at(hand + dir * .04f); val r = cam.scale(hand) * .105f; val wrist = cam.at(hand - dir * .08f)
    val tone = col.lit(-(1f - light) * .5f)
    drawCircle(Color.Black.copy(alpha = .25f), r * 1.05f, c + Offset(r * .1f, r * .15f))
    drawLine(Color(0xFFF2F2F2).lit(-(1f - light) * .4f), wrist, c, r * 1.15f, StrokeCap.Round)
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(0f to tone.lit(.45f), .45f to tone, 1f to tone.lit(-.45f), center = c - Offset(r * .35f, r * .45f), radius = r * 1.7f), r, c)
    val th = c + Offset(-r * .1f, -r * .55f); drawOval(tone.lit(.1f), th - Offset(r * .45f, r * .25f), Size(r * .9f, r * .5f))
    drawCircle(Color.White.copy(alpha = .55f * light), r * .22f, c - Offset(r * .38f, r * .42f))
    drawLine(tone.lit(-.3f), c + Offset(-r * .5f, r * .35f), c + Offset(r * .45f, r * .3f), r * .08f, StrokeCap.Round)
}

private fun DrawScope.drawBoxingHit(cam: SportCamera, h: BoxingHit) {
    val p = cam.at(h.at); val s = cam.scale(h.at); val k = h.age / .5f
    if (h.blocked) { drawCircle(Color(0xFFBFD8FF).copy(alpha = (1f - k) * .6f), s * (.12f + .25f * k), p, style = Stroke(s * .03f)); return }
    val big = (h.power / 14f).coerceIn(.3f, 1.2f); val a = (1f - k).coerceIn(0f, 1f)
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = a), Color(0xFFFFE08A).copy(alpha = a * .6f), Color.Transparent), p, s * (.18f + .3f * big)), s * (.18f + .3f * big), p)
    for (i in 0 until 8) { val ang = i * BoxingPi / 4 + h.power; val r0 = s * (.08f + .2f * k) * big; val r1 = s * (.22f + .35f * k) * big
        drawLine(Color.White.copy(alpha = a), p + Offset(cos(ang) * r0, sin(ang) * r0), p + Offset(cos(ang) * r1, sin(ang) * r1), s * .025f * (1f - k) + 1f, StrokeCap.Round) }
    drawCircle(Color.White.copy(alpha = a * .7f), s * (.15f + .5f * k) * big, p, style = Stroke(s * .02f * (1f - k) + .5f))
}

/** Health and breath for both, the round and the clock between them. */
private fun DrawScope.drawBoxingHud(c: BoxingScene, ink: TextMeasurer, two: Boolean) {
    val g = c.fight; val pad = 10.dp.toPx(); val top = 10.dp.toPx(); val mid = 64.dp.toPx(); val bw = (size.width - pad * 2 - mid) / 2; val bh = 15.dp.toPx()
    fun bar(x: Float, right: Boolean, b: BoxingFighter, ghost: Float, col: Color, name: String) {
        val y = top + 16.dp.toPx(); val r = CornerRadius(bh / 2)
        drawRoundRect(Color.Black.copy(alpha = .35f), Offset(x, y + 2.dp.toPx()), Size(bw, bh), r)
        drawRoundRect(Color(0xFF15111F).copy(alpha = .82f), Offset(x, y), Size(bw, bh), r)
        val inset = 2.dp.toPx(); val w = bw - inset * 2; val h = bh - inset * 2
        fun fill(k: Float, brush: Brush) { val fw = w * k.coerceIn(0f, 1f); if (fw > 1f) drawRoundRect(brush, Offset(if (right) x + inset + w - fw else x + inset, y + inset), Size(fw, h), CornerRadius(h / 2)) }
        fill(ghost / 100f, SolidColor(Color.White.copy(alpha = .85f)))
        val hk = b.health / 100f; val hc = if (hk > .5f) Color(0xFF4BD66E) else if (hk > .25f) Color(0xFFF2C230) else Color(0xFFF2513A)
        fill(hk, Brush.verticalGradient(listOf(hc.lit(.35f), hc, hc.lit(-.25f)), y, y + bh))
        drawRoundRect(Color.White.copy(alpha = .22f), Offset(x + inset * 2, y + inset * 1.2f), Size(bw - inset * 4, h * .35f), CornerRadius(h / 4))
        drawRoundRect(col, Offset(x, y), Size(bw, bh), r, style = Stroke(1.5.dp.toPx()))
        // Breath under it.
        val sy = y + bh + 4.dp.toPx(); val sh = 5.dp.toPx(); drawRoundRect(Color(0xFF15111F).copy(alpha = .7f), Offset(x, sy), Size(bw * .8f, sh), CornerRadius(sh / 2))
        val sw = bw * .8f * (b.stamina / 100f); if (sw > 1f) drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF7FD3FF), Color(0xFF3B8BEA))), Offset(if (right) x + bw * .8f - sw + bw * .2f else x, sy), Size(sw, sh), CornerRadius(sh / 2))
        // Knock-downs as small marks.
        for (k in 0 until b.downs) drawBoxingStar(Offset(if (right) x + bw - 8.dp.toPx() - k * 14.dp.toPx() else x + 8.dp.toPx() + k * 14.dp.toPx(), sy + sh + 9.dp.toPx()), 6.dp.toPx(), Color(0xFFFFD25E))
        val nameAt = Offset(if (right) x + bw - 4.dp.toPx() else x + 4.dp.toPx(), top + 6.dp.toPx())
        val m = ink.measure(name, androidx.compose.ui.text.TextStyle(fontSize = (13f / fontScale).sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Black))
        duel2pRimmed(m, Offset(if (right) nameAt.x - m.size.width else nameAt.x, nameAt.y - m.size.height / 2), Color.White, r = 1.3f.dp.toPx())
    }
    bar(pad, false, g.f[0], c.ghost[0], BoxingBlue, if (two) "Blue" else "You")
    bar(size.width - pad - bw, true, g.f[1], c.ghost[1], BoxingRed, if (two) "Red" else "Computer")
    // The round and the clock.
    val cx = size.width / 2; val bxW = mid - 8.dp.toPx(); val bxH = 40.dp.toPx(); val o = Offset(cx - bxW / 2, top)
    drawRoundRect(Color.Black.copy(alpha = .35f), o + Offset(0f, 2.dp.toPx()), Size(bxW, bxH), CornerRadius(12.dp.toPx()))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF2E2440), Color(0xFF15111F)), o.y, o.y + bxH), o, Size(bxW, bxH), CornerRadius(12.dp.toPx()))
    drawRoundRect(Color(0xFFFFD25E).copy(alpha = .6f), o, Size(bxW, bxH), CornerRadius(12.dp.toPx()), style = Stroke(1.dp.toPx()))
    val secs = g.clock.toInt().coerceAtLeast(0); val low = g.clock < 10f && !g.between && !g.over
    boardWords(ink, "Round ${g.round}", Offset(cx, o.y + 11.dp.toPx()), 11f, Color(0xFFFFD25E))
    boardWords(ink, "${secs / 60}:${(secs % 60).toString().padStart(2, '0')}", Offset(cx, o.y + 27.dp.toPx()), 17f, if (low) Color(0xFFFF8A6A) else Color.White)
    // The rise meter for a boxer on the floor who is getting up by tapping.
    val d = g.counting; if (d >= 0 && !g.bots[d] && g.f[d].act == BoxingAct.DOWN && g.f[d].downs < 3) {
        val k = (g.f[d].rise / g.riseNeed(d)).coerceIn(0f, 1f); val w = size.width * .5f; val y = size.height * .62f; val x = (size.width - w) / 2; val h = 12.dp.toPx()
        drawRoundRect(Color(0xFF15111F).copy(alpha = .85f), Offset(x, y), Size(w, h), CornerRadius(h / 2)); if (k > .02f) drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFFFD25E), Color(0xFF4BD66E))), Offset(x + 2f, y + 2f), Size((w - 4f) * k, h - 4f), CornerRadius(h / 2))
        drawRoundRect(Color.White.copy(alpha = .7f), Offset(x, y), Size(w, h), CornerRadius(h / 2), style = Stroke(1.5f.dp.toPx()))
    }
}

// ==================== HOW TO PLAY AND COVER ====================

/** A moment in the ring for the guide: the fight run from the start for [t] seconds with the given wishes. */
private fun DrawScope.boxingMoment(t: Float, ink: TextMeasurer, wish: (BoxingFight, Float) -> Unit) {
    val g = BoxingFight(1); val c = BoxingScene(g); var k = 0f; c.man.jump(V3(0f, 2.05f, -6.2f), V3(0f, 1.12f, 0f), 1.1f)
    while (k < t) { wish(g, k); g.step(Boxing.DT) { e, who, v -> if (e == BoxingEvent.LAND || e == BoxingEvent.COUNTER) c.hits += BoxingHit(boxingHead(g.f[1 - who], c.shown[1 - who]), v, false); if (e == BoxingEvent.BLOCKED) c.hits += BoxingHit(boxingHead(g.f[1 - who], c.shown[1 - who]), v, true) }
        for (i in 0..1) c.shown[i] = c.shown[i].mix(BoxingPoses.of(g.f[i], k), 1f - exp(-Boxing.DT * 30f)); c.hits.forEach { it.age += Boxing.DT }; c.hits.removeAll { it.age > .5f }; k += Boxing.DT }
    c.clock = t; drawBoxingScene(c, ink, false, 1f)
}

internal val BoxingGuide = listOf(
    GuidePage("Tap to jab", "Tap to jab. Swipe towards him to throw a hook. Punches tire your arms.", 3.0f) { t, ink ->
        boxingMoment(t, ink) { g, k -> if (abs(k - .4f) < .005f || abs(k - 1.4f) < .005f) g.f[0].want = BoxingPunch.JAB; if (abs(k - 2.1f) < .005f) g.f[0].want = BoxingPunch.HOOK }
        val p = Offset(size.width * .62f, size.height * .72f); if (t < 1.9f) drawFinger(p, size.height * .1f, 1f, (t % 1f) in .35f..0.5f) else drawFinger(p + Offset(size.width * .25f * glide(t, 2.0f, 2.3f), 0f), size.height * .1f, 1f, true)
    },
    GuidePage("Uppercut, block, slip", "Swipe up for an uppercut. Hold to block. Swipe down to slip a jab or a hook.", 3.4f) { t, ink ->
        boxingMoment(t, ink) { g, k -> if (abs(k - .3f) < .005f) g.f[1].want = BoxingPunch.HOOK; g.f[0].slip = abs(k - .38f) < .005f; if (abs(k - 1.3f) < .005f) g.f[0].want = BoxingPunch.UPPER; g.f[0].guard = k in 2.2f..3.2f; if (abs(k - 2.5f) < .005f) g.f[1].want = BoxingPunch.JAB }
        val p = Offset(size.width * .5f, size.height * .7f); if (t < 1f) drawFinger(p + Offset(0f, size.height * .1f * glide(t, .2f, .45f)), size.height * .1f, 1f, true) else if (t < 2f) drawFinger(p - Offset(0f, size.height * .12f * glide(t, 1.15f, 1.4f)), size.height * .1f, 1f, true) else drawFinger(p, size.height * .1f, 1f, t > 2.2f)
    },
    GuidePage("Knock him down", "At no health a boxer goes down. Tap fast to get up before ten. Three times down is a knock-out.", 3.4f) { t, ink ->
        boxingMoment(t, ink) { g, k -> if (k < .01f) g.f[1].health = 8f; if (abs(k - .3f) < .005f) g.f[0].want = BoxingPunch.HOOK; g.bots[1] = true }
    },
    GuidePage("Two players", "Choose Two players. Blue boxes on the left half of the screen, Red on the right.", 3.0f) { t, ink ->
        boxingMoment(t, ink) { g, k -> if (abs(k % 1.2f - .3f) < .005f) g.f[0].want = BoxingPunch.JAB; if (abs(k % 1.2f - .9f) < .005f) g.f[1].want = BoxingPunch.JAB }
        drawLine(Color.White.copy(alpha = .5f), Offset(size.width / 2, size.height * .2f), Offset(size.width / 2, size.height * .95f), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f)))
        drawFinger(Offset(size.width * .25f, size.height * .78f), size.height * .09f, 1f, (t % 1.2f) in .25f..0.4f); drawFinger(Offset(size.width * .75f, size.height * .78f), size.height * .09f, 1f, (t % 1.2f) in .85f..1.0f)
    }
)

internal fun DrawScope.drawBoxingCover() {
    val h = min(size.width, size.height) * .9f; val c = center
    // A spotlit ring corner: dark round, pale canvas, ropes, two boxers trading.
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF3A2A4E), Color(0xFF120E1C)), c - Offset(0f, h * .15f), h * .6f), h * .5f, c)
    val clip = Path().apply { addOval(Rect(c, h * .5f)) }
    clipPath(clip) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFFFFF3D6).copy(alpha = .22f), Color.Transparent), c.y - h * .5f, c.y + h * .1f), Offset(c.x - h * .2f, c.y - h * .5f), Size(h * .4f, h * .6f))
        drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFF2F1EA), Color(0xFF9AA2B2)), c + Offset(0f, h * .3f), h * .5f), c + Offset(-h * .55f, h * .16f), Size(h * 1.1f, h * .34f))
        for ((i, col) in listOf(Color(0xFFD8262E), Color(0xFFF4F4F4), Color(0xFF2350C8)).withIndex()) drawLine(col, c + Offset(-h * .5f, -h * .02f + i * h * .08f), c + Offset(h * .5f, -h * .06f + i * h * .08f), h * .022f, StrokeCap.Round)
        val cam = SportCamera().apply { zoom = 1.0f; mid = .5f; fit(Size(h, h)); look(V3(0f, 1.5f, -3.4f), V3(0f, 1.15f, 0f)) }
        val shift = c - Offset(h / 2, h / 2)
        translate(shift.x, shift.y + h * .02f) {
            drawFigure(cam, V3(.48f, 0f, 0f), -BoxingPi / 2, BoxingPoses.hurt(1f, false), BoxingKits[1])
            drawBoxingGlove(cam, boxingWorld(.48f, 1, V3(.22f, 1.22f, .10f)), boxingWorld(.48f, 1, V3(.19f, 1.3f, 0f)), BoxingGloves[1], .85f)
            val pose = Pose(hip = V3(0f, .84f, .06f), lean = V3(0f, .49f, .16f), hipTurn = -.25f, turn = -.55f, lh = V3(-.08f, 1.40f, .20f), rh = V3(-.02f, 1.48f, .64f), lf = V3(-.13f, .07f, .26f), rf = V3(.12f, .10f, -.18f), nod = -.12f, rt = -.9f)
            drawBoxingGlove(cam, boxingWorld(-.45f, 0, pose.v(8)), boxingWorld(-.45f, 0, V3(-.19f, 1.3f, 0f)), BoxingGloves[0], .85f)
            drawFigure(cam, V3(-.45f, 0f, 0f), BoxingPi / 2, pose, BoxingKits[0])
            drawBoxingGlove(cam, boxingWorld(-.45f, 0, pose.v(11)), boxingWorld(-.45f, 0, V3(.19f, 1.3f, 0f)), BoxingGloves[0], 1f)
            drawBoxingHit(cam, BoxingHit(V3(.30f, 1.55f, 0f), 13f, false).also { it.age = .08f })
        }
    }
    drawCircle(Color.White.copy(alpha = .85f), h * .5f, c, style = Stroke(h * .022f))
}
