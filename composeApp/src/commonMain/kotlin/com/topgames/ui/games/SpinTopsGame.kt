package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.runtime.*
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
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private val SpinColours = listOf(Color(0xFFE5484D), Color(0xFF3B82F6))
private const val SpinPi = PI.toFloat()
private enum class SpinStage { READY, PULL, BATTLE, OVER }

/** The bowl in the middle, each player's launch band on their own side. */
private class SpinLayout(val size: Size) {
    val wide = size.width > size.height * 1.05f
    val band: Float; val s: Float; val c = Offset(size.width / 2, size.height / 2)
    init { if (!wide) { band = size.height * .14f; s = min(size.width * .47f, size.height / 2 - band) / SpinTops.BOWL } else { band = size.width * .16f; s = min(size.height * .47f, size.width / 2 - band) / SpinTops.BOWL } }
    /** World to screen. Side 0 sits at the bottom (or the left when wide), side 1 opposite. */
    fun p(x: Float, y: Float) = if (!wide) c + Offset(x * s, y * s) else c + Offset(y * s, -x * s)
    fun world(o: Offset): Offset { val d = (o - c) / s; return if (!wide) d else Offset(-d.y, d.x) }
    fun mine(o: Offset) = if (!wide) (if (o.y > c.y) 0 else 1) else (if (o.x < c.x) 0 else 1)
    fun bandRect(side: Int) = if (!wide) (if (side == 0) Rect(0f, size.height - band, size.width, size.height) else Rect(0f, 0f, size.width, band)) else (if (side == 0) Rect(0f, 0f, band, size.height) else Rect(size.width - band, 0f, size.width, size.height))
    fun turn(side: Int) = if (!wide) (if (side == 0) 0f else 180f) else (if (side == 0) 90f else -90f)
}

private class SpinScene {
    var bowl = SpinBowl(0, 1, 1); var clock = 0f; var since = 0f; val motes = Motes(260); var shake = 0f
    var shout = ""; var shoutAt = -9f; var shoutColour = Color.White; var roundWinner = -1
    /** Each side's pull while launching: where the finger came down and where it is. */
    val from = arrayOfNulls<Offset>(2); val to = arrayOfNulls<Offset>(2); val ids = arrayOfNulls<PointerId>(2)
    val flicks = HashMap<PointerId, Pair<Offset, Int>>()
}

@Composable
internal fun SpinTopsGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { SpinTopsTable(game, state, store, endless) }
}

@Composable
private fun SpinTopsTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    fun fits(s: SpinState) = s.design.size == 2 && s.design.all { it in 0..2 } && s.points.size == 2 && s.winner < 0
    val saved = rememberSavedGame<DuoSave<SpinState>>(store, game.id, session) { d -> (d.solo == null || fits(d.solo) && d.solo.endless == endless && (endless || d.solo.level == level)) && (d.duo == null || fits(d.duo)) }
    var solo by remember(session) { mutableStateOf(saved?.solo ?: SpinState(level, endless, seed = Random.nextInt(1, 1_000_000))) }
    var duo by remember(session) { mutableStateOf(saved?.duo ?: SpinState(3, true, true, listOf(0, 2), seed = Random.nextInt(1, 1_000_000))) }
    var two by remember(session) { mutableStateOf(saved?.two ?: false) }; var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { DuoSave(solo, duo, two) }
    val header = BotSkillLevel.fromId(state.config.botSkillId).ordinal
    key(two) {
        SpinTopsBowl(game, store, if (two) duo else solo, { if (two) duo = it else solo = it }, header, two, endless, finished, state.dailyModeActive, onTwo = { if (it != two) { store.playTap(); two = it } }) { s ->
            if (two || endless) { val n = SpinTops.next(s); if (!two) store.updateVaultBestScore(game, n.won * 100); if (two) duo = n else solo = n }
            else { finished = true; if (s.winner == 0) store.recordVaultWin(game, 100 + level * 12 + (2 - s.points[1]) * 30, "Last top spinning!", SpinTops.stars(s)) else store.recordVaultLoss(game, "Spun out", "Launch hard for more spin, and flick into their top only when yours is spinning faster") }
        }
    }
}

@Composable
private fun SpinTopsBowl(game: VaultGame, store: TopGamesStore, now: SpinState, set: (SpinState) -> Unit, header: Int, two: Boolean, endless: Boolean, finished: Boolean, daily: Boolean, onTwo: (Boolean) -> Unit, onEnd: (SpinState) -> Unit) {
    val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer()
    val scene = remember { SpinScene().also { it.bowl = SpinBowl(now.design[0], now.design[1], now.seed) } }; val clock = remember { SportClock(SpinTops.DT) }
    var stage by remember { mutableStateOf(SpinStage.READY) }; var cheer by remember { mutableStateOf<String?>(null) }; var over by remember { mutableStateOf(false) }
    val latest by rememberUpdatedState(now)
    val strength = now.level + if (endless) now.won else 0
    val bot = remember(two, now.seed, now.round) { SpinBot(1, if (two) 0f else SpinBot.mix(strength, header), now.seed * 3 + now.round) }
    LaunchedEffect(Unit) { if (now.winner >= 0) { delay(300); onEnd(now) } }
    fun human(side: Int) = two || side == 0
    fun name(side: Int) = if (two) listOf("Red", "Blue")[side] else listOf("You", "Computer")[side]
    fun shout(t: String, c: Color) { scene.shout = t; scene.shoutAt = scene.clock; scene.shoutColour = c }

    fun begin() {
        var s = latest
        if (!two) { val d = bot.pick(s.design[0]); if (d != s.design[1]) { s = s.copy(design = listOf(s.design[0], d)); set(s) } }
        scene.bowl = SpinBowl(s.design[0], s.design[1], s.seed * 11 + s.round); scene.motes.clear(); scene.since = 0f; scene.roundWinner = -1; clock.pace = 1f
        for (i in 0..1) { scene.from[i] = null; scene.to[i] = null; scene.ids[i] = null }
        stage = SpinStage.PULL; shout("3", Color.White); store.playClip("spin_count.wav", 0, .5f)
    }
    fun pullOf(side: Int, lay: SpinLayout): Triple<Float, Float, Float>? {
        val f = scene.from[side] ?: return null; val t = scene.to[side] ?: return null
        val v = lay.world(f) - lay.world(t); val l = hypot(v.x, v.y); if (l < .15f) return null
        return Triple(v.x, v.y, (l / (SpinTops.BOWL * .6f)).coerceIn(0f, 1f))
    }
    val layBox = remember { arrayOf(SpinLayout(Size(100f, 100f))) }
    fun rip() {
        val b = scene.bowl
        for (side in 0..1) if (human(side)) { val p = pullOf(side, layBox[0]); val home = SpinTops.home(side)
            if (p != null) b.launch(side, p.first, p.second, p.third) else b.launch(side, -home.first, -home.second, .35f) }
        if (!two) bot.launch(b)
        for (i in 0..1) { scene.from[i] = null; scene.to[i] = null; scene.ids[i] = null }
        stage = SpinStage.BATTLE; scene.since = 0f; shout("Let it rip!", Color(0xFFFFE27A)); store.playClip("spin_rip.wav", 0, .6f)
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }
    fun roundOver(w: Int) {
        val s = if (w >= 0) SpinTops.point(latest, w) else SpinTops.draw(latest); set(s); stage = SpinStage.OVER; scene.since = 0f; scene.roundWinner = w; clock.pace = 1f
        shout(if (w < 0) "A draw!" else if (two) "${name(w)} wins the round" else if (w == 0) "Still spinning!" else "Computer's round", if (w >= 0) SpinColours[w].lit(.4f) else Color.White)
        store.playClip(if (w == 0 || two && w >= 0) "crowd_cheer.wav" else "crowd_ooh.wav", gain = .45f)
        if (s.winner >= 0) over = true
    }

    SportLoop(clock, stage != SpinStage.READY && !finished) { dt ->
        val c = scene; val b = c.bowl; c.clock += dt; c.since += dt; c.motes.step(dt); c.shake = max(0f, c.shake - dt * 3f)
        if (stage == SpinStage.PULL) { val k = (c.since / .8f).toInt()
            if (k >= 3) rip() else if (c.shout != "${3 - k}") { shout("${3 - k}", Color.White); store.playClip("spin_count.wav", k, .5f) } }
        if (stage == SpinStage.BATTLE || stage == SpinStage.OVER) {
            if (stage == SpinStage.BATTLE && !two) bot.think(b, dt)
            b.step(dt) { e, who, v ->
                when (e) {
                    SpinEvent.CLASH -> { store.playClip("spin_clash.wav", Random.nextInt(-2, 3), min(.8f, .3f + v * .08f)); c.shake = max(c.shake, min(.7f, v * .08f))
                        val a = b.tops[0]; val o = b.tops[1]; val m = Offset((a.x + o.x) / 2, (a.y + o.y) / 2); val rng = c.motes.rng
                        repeat(8 + (v * 2).toInt().coerceAtMost(14)) { val an = rng.nextFloat() * 2 * SpinPi; val sp = 2f + rng.nextFloat() * (3f + v); c.motes.add(m.x, m.y, cos(an) * sp, sin(an) * sp, .05f + rng.nextFloat() * .05f, .3f + rng.nextFloat() * .3f, if (rng.nextBoolean()) Color(0xFFFFE08A) else Color.White, kind = 1) }
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                    SpinEvent.RIM -> store.playClip("spin_rim.wav", Random.nextInt(-1, 2), min(.6f, .2f + v * .08f))
                    SpinEvent.NUDGE -> store.playClip("spin_nudge.wav", if (who == 0) 0 else 2, .4f)
                    SpinEvent.WOBBLE -> store.playClip("spin_wobble.wav", 0, .4f)
                    SpinEvent.TOPPLE -> { store.playClip("spin_topple.wav", 0, .6f); if (human(who)) haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                    SpinEvent.FLY_OUT -> { store.playClip("spin_flyout.wav", 0, .65f); c.shake = .8f; if (human(who)) haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                    else -> {}
                }
            }
            if (stage == SpinStage.BATTLE && b.winner != -2) roundOver(b.winner)
        }
        if (stage == SpinStage.OVER && c.since > 2.4f && !over) { stage = SpinStage.READY }
    }
    LaunchedEffect(over) {
        if (!over) return@LaunchedEffect
        delay(2300); val fin = latest
        if (fin.winner == 0 || two) store.playEffect(FoleyEffect.SUGAR_WIN)
        if (two || endless) { cheer = if (two) "${name(fin.winner)} wins the match!" else if (fin.winner == 0) "You win the match!" else "Computer wins the match"; delay(1800); cheer = null; onEnd(fin); over = false; stage = SpinStage.READY }
        else onEnd(fin)
    }

    val idle = stage == SpinStage.READY
    SportTable(
        top = { m, _ ->
            DuoCard(m, "${if (two) "Two players" else if (endless) "Endless · won ${now.won}" else "Level ${now.level}"}  ·  First to ${SpinTops.WINS} rounds",
                Side("${name(0)} · ${SpinTops.designs[now.design[0]].name}", "${now.points[0]}", scene.roundWinner == 0 && stage == SpinStage.OVER, SpinColours[0]),
                Side("${name(1)} · ${SpinTops.designs[now.design[1]].name}", "${now.points[1]}", scene.roundWinner == 1 && stage == SpinStage.OVER, SpinColours[1]))
        },
        tools = { m, wide ->
            val designTile: @Composable (Modifier) -> Unit = { mm -> ToolTile(mm, Icons.Rounded.Autorenew, SpinTops.designs[now.design[0]].name, ready = idle) { if (idle) { store.playTap(); set(now.copy(design = listOf((now.design[0] + 1) % 3, now.design[1]))) } } }
            if (two || daily) PartyTools(m, wide, listOf("Computer", "Two players"), if (two) 1 else 0, { if (idle) onTwo(it == 1) }, designTile, short = listOf("Computer", "Two"))
            else PartyTools(m, wide, listOf("Computer", "Two players"), 0, { if (idle) onTwo(it == 1) }, designTile, { mm -> EndlessTool(mm, store, game.id, endless, !finished && idle && now.round == 0) }, short = listOf("Computer", "Two"))
        }, slim = .56f, broad = 1.7f
    ) { _ ->
        Box(Modifier.fillMaxSize().sportFrame()) {
            val dark = Look.dark
            Spacer(Modifier.fillMaxSize().drawWithCache { val lay = SpinLayout(size); val pic = bake(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1)) { drawSpinTable(lay, dark) }; onDrawBehind { drawImage(pic) } })
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Spin tops bowl. ${name(0)} ${now.points[0]}, ${name(1)} ${now.points[1]}. Pull back on your side to launch, flick to nudge your top" }
                .arcadeKeys { key, down ->
                    val dirs = mapOf(Key.DirectionUp to Offset(0f, -1f), Key.DirectionDown to Offset(0f, 1f), Key.DirectionLeft to Offset(-1f, 0f), Key.DirectionRight to Offset(1f, 0f), Key.W to Offset(0f, -1f), Key.S to Offset(0f, 1f), Key.A to Offset(-1f, 0f), Key.D to Offset(1f, 0f))
                    if (key !in dirs && key != Key.Spacebar && key != Key.Enter) return@arcadeKeys false
                    if (!down) return@arcadeKeys true
                    if (stage == SpinStage.READY) { if (!finished && !over && latest.winner < 0) { store.playTap(); begin() }; return@arcadeKeys true }
                    if (stage == SpinStage.PULL && (key == Key.Spacebar || key == Key.Enter)) { rip(); return@arcadeKeys true }
                    val v = dirs[key] ?: return@arcadeKeys true
                    if (stage == SpinStage.BATTLE) { val side = if (two && key in listOf(Key.DirectionUp, Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight)) 1 else 0; val w = layBox[0].world(layBox[0].c + v) ; scene.bowl.nudge(side, w.x, w.y) { _, _, _ -> store.playClip("spin_nudge.wav", 0, .4f) } }
                    true
                }
                .pointerInput(two) {
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent(); val lay = SpinLayout(Size(size.width.toFloat(), size.height.toFloat()))
                            for (ch in e.changes) {
                                if (ch.pressed && !ch.previousPressed) {
                                    ch.consume()
                                    if (stage == SpinStage.READY) {
                                        // On a launch band between rounds: change that player's top.
                                        val side = (0..1).firstOrNull { lay.bandRect(it).contains(ch.position) && human(it) }
                                        if (side != null && !over && !finished) { store.playTap(); val d = latest.design.toMutableList(); d[side] = (d[side] + 1) % 3; set(latest.copy(design = d)) }
                                        else if (!finished && !over && latest.winner < 0) { store.playTap(); begin() }
                                        continue
                                    }
                                    val side = if (two) lay.mine(ch.position) else 0
                                    if (stage == SpinStage.PULL) { if (scene.ids[side] == null) { scene.ids[side] = ch.id; scene.from[side] = ch.position; scene.to[side] = ch.position } }
                                    else if (stage == SpinStage.BATTLE) scene.flicks[ch.id] = ch.position to side
                                } else if (ch.pressed) {
                                    val side = scene.ids.indexOf(ch.id); if (side >= 0) { scene.to[side] = ch.position; ch.consume() }
                                    val f = scene.flicks[ch.id]
                                    if (f != null && stage == SpinStage.BATTLE) { val v = ch.position - f.first
                                        if (hypot(v.x, v.y) > 22.dp.toPx()) { scene.flicks.remove(ch.id); val w = lay.world(lay.c + v); if (scene.bowl.nudge(f.second, w.x, w.y)) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } }
                                } else if (!ch.pressed && ch.previousPressed) {
                                    scene.flicks.remove(ch.id); val side = scene.ids.indexOf(ch.id); if (side >= 0) scene.ids[side] = null
                                }
                            }
                        }
                    }
                }) {
                clock.frame; val lay = SpinLayout(size); layBox[0] = lay
                val sh = scene.shake; translate(if (sh > 0f) sin(scene.clock * 70f) * sh * lay.s * .12f else 0f, if (sh > 0f) cos(scene.clock * 53f) * sh * lay.s * .1f else 0f) {
                    drawSpinPlay(lay, scene, latest, stage, two, dark, ink, { pullOf(it, lay) }) { name(it) } }
            }
            Cheer(cheer)
            if (stage == SpinStage.READY && !finished && cheer == null && !over) NotePill(if (now.round == 0) "Outspin your rival or knock it out. Touch the bowl" else "Touch the bowl for the next round", BiasAlignment(0f, .0f))
        }
    }
}

// ==================== DRAWING ====================

/** The table and the wooden bowl; baked once. */
private fun DrawScope.drawSpinTable(lay: SpinLayout, dark: Boolean) {
    // A checked tablecloth.
    drawRect(if (dark) Color(0xFF2A2A3A) else Color(0xFFF3EBDD))
    val sq = lay.s * .9f; var y = 0f; var j = 0
    while (y < size.height) { var x = 0f; var i = 0; while (x < size.width) { if ((i + j) % 2 == 0) drawRect((if (dark) Color(0xFF3A2E46) else Color(0xFF2E8A6A)).copy(alpha = .35f), Offset(x, y), Size(sq, sq)); x += sq; i++ }; y += sq; j++ }
    for (k in 0 until (size.width / sq).toInt() + 1) drawRect((if (dark) Color(0xFF3A2E46) else Color(0xFF2E8A6A)).copy(alpha = .18f), Offset(k * sq, 0f), Size(sq, size.height))
    val r = SpinTops.BOWL * lay.s; val c = lay.c
    // Shadow, then the bowl's wide rim and its turned inside.
    drawCircle(Color.Black.copy(alpha = .3f), r * 1.1f, c + Offset(0f, r * .04f))
    drawCircle(Brush.sweepGradient(listOf(Color(0xFFB07A44), Color(0xFFD9A066), Color(0xFF9A6634), Color(0xFFD0965A), Color(0xFFB07A44)), c), r * 1.08f, c)
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFE0B27A), Color(0xFFC08A52), Color(0xFF7A4A26)), c - Offset(r * .15f, r * .2f), r * 1.05f), r, c)
    // Turning rings in the wood.
    for (k in 1..14) drawCircle(Color(0xFF6A3A1A).copy(alpha = .06f + .04f * scatter(k, 7)), r * k / 14f, c, style = Stroke(max(1f, r * .006f)))
    // The middle is deeper: a soft shade and a polished dip.
    drawCircle(SafeBrush.radialGradient(listOf(Color.Black.copy(alpha = .18f), Color.Transparent), c, r * .45f), r * .45f, c)
    drawCircle(Color.White.copy(alpha = .18f), r * .98f, c, style = Stroke(r * .03f))
    drawArc(Color.White.copy(alpha = .3f), 200f, 70f, false, c - Offset(r * .9f, r * .9f), Size(r * 1.8f, r * 1.8f), style = Stroke(r * .05f, cap = StrokeCap.Round))
    if (dark) drawRect(SafeBrush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .55f)), c, max(size.width, size.height) * .7f))
}

private fun DrawScope.drawSpinPlay(lay: SpinLayout, c: SpinScene, s: SpinState, stage: SpinStage, two: Boolean, dark: Boolean, ink: TextMeasurer, pull: (Int) -> Triple<Float, Float, Float>?, name: (Int) -> String) {
    val b = c.bowl; val u = lay.s; val t = c.clock
    // The launch bands.
    for (side in 0..1) { val r = lay.bandRect(side); val col = SpinColours[side]; val m = 6f * density; val br = Rect(r.left + m, r.top + m, r.right - m, r.bottom - m)
        drawRoundRect(col.copy(alpha = .16f), br.topLeft, br.size, CornerRadius(18 * density)); drawRoundRect(col.copy(alpha = .55f), br.topLeft, br.size, CornerRadius(18 * density), style = Stroke(2 * density))
        val words = when { stage == SpinStage.READY && (two || side == 0) -> "${name(side)}: ${SpinTops.designs[s.design[side]].name}  ·  tap to change"; stage == SpinStage.READY -> "Computer: ${SpinTops.designs[s.design[side]].name}"
            stage == SpinStage.PULL && (two || side == 0) -> "${name(side)}, pull back to launch"; stage == SpinStage.BATTLE && (two || side == 0) -> if (b.tops[side].nudgeWait <= 0f && !b.tops[side].out) "${name(side)}: flick to nudge" else name(side); else -> name(side) }
        rotate(if (two || side == 0) lay.turn(side) else 0f, br.center) { boardWords(ink, words, br.center, 17f, if (dark) Color.White else Look.Ink, shadow = dark) } }
    // Pull bands while launching.
    if (stage == SpinStage.PULL) for (side in 0..1) { val p = pull(side) ?: continue; val f = c.from[side] ?: continue; val to = c.to[side] ?: continue
        drawLine(SpinColours[side].copy(alpha = .6f), f, to, 4f * density, StrokeCap.Round); drawCircle(SpinColours[side], 10 * density, to)
        val home = SpinTops.home(side); val h = lay.p(home.first, home.second); val dir = lay.p(home.first + p.first, home.second + p.second) - h; val l = max(1f, hypot(dir.x, dir.y))
        drawLine(Color.White.copy(alpha = .8f), h, h + dir / l * (u * (1f + 2f * p.third)), 5f * density, StrokeCap.Round)
        drawArc(SpinColours[side], -90f, 360f * p.third, false, h - Offset(u * .9f, u * .9f), Size(u * 1.8f, u * 1.8f), style = Stroke(4 * density, cap = StrokeCap.Round)) }
    // Tops: those still waiting sit at home; the rest spin, rock, lie down or fly off.
    for (top in b.tops.sortedBy { if (it.out) 0 else 1 }) {
        val at = if (top.flying) lay.p(top.fx, top.fy) else lay.p(top.x, top.y)
        val k = if (top.flying) ((b.time - top.outAt) / .8f).coerceIn(0f, 1f) else 0f
        if (top.flying && k >= 1f) continue
        drawSpinTop(at, u * (1f + k * .8f), top, s.design[top.seat], SpinColours[top.seat], t, alpha = 1f - k, lying = top.out && !top.flying)
        // The spin left, as a thin ring round the top.
        if (!top.out && top.launched) drawArc(Color.White.copy(alpha = .8f), -90f, 360f * top.spin, false, at - Offset(top.r * u * 1.35f, top.r * u * 1.35f), Size(top.r * u * 2.7f, top.r * u * 2.7f), style = Stroke(2.5f * density, cap = StrokeCap.Round))
    }
    c.motes.each { m -> drawCircle(m.color.copy(alpha = 1f - m.k), m.r * u, lay.p(m.x, m.y)) }
    drawShout(ink, c.shout, t - c.shoutAt, lay.c, min(size.width, size.height) * .12f, c.shoutColour, if (c.shout.length < 3) .7f else 1.4f)
}

/** A top seen from above: its design's ring, a coloured face, the hub; turning with its spin, rocking when it is slow. */
private fun DrawScope.drawSpinTop(at: Offset, u: Float, top: SpinTop, design: Int, col: Color, t: Float, alpha: Float = 1f, lying: Boolean = false) {
    val r = top.r * u; val wob = if (!top.out && top.spin < .2f && top.launched) (.2f - top.spin) * 5f else 0f
    val p = at + Offset(cos(t * 9f), sin(t * 9f)) * (wob * r * .15f) + Offset(if (top.jolt > 0f) sin(t * 60f) * top.jolt * r * .1f else 0f, 0f)
    if (lying) { // On its side: an oval with its stem out.
        rotate(top.turn * 20f % 360f, p) { drawOval(Color.Black.copy(alpha = .3f), p - Offset(r, r * .35f) + Offset(r * .1f, r * .15f), Size(r * 2, r * .8f)); drawOval(col.lit(-.2f), p - Offset(r, r * .4f), Size(r * 2, r * .8f)); drawOval(col.lit(.2f), p - Offset(r * .9f, r * .3f), Size(r * 1.8f, r * .35f)); drawLine(Color(0xFFD0D4DC), p + Offset(r * .9f, 0f), p + Offset(r * 1.4f, 0f), r * .15f, StrokeCap.Round) }
        return }
    drawCircle(Color.Black.copy(alpha = .28f * alpha), r * 1.05f, p + Offset(r * .15f, r * .25f))
    val spinAngle = top.turn * 57.3f
    rotate(spinAngle, p) {
        when (design) {
            0 -> { // Striker: three curved blades.
                for (k in 0..2) { val a = k * 2 * SpinPi / 3; val blade = Path().apply { moveTo(p.x + cos(a) * r * .4f, p.y + sin(a) * r * .4f); quadraticTo(p.x + cos(a + .5f) * r * 1.2f, p.y + sin(a + .5f) * r * 1.2f, p.x + cos(a + .9f) * r * 1.05f, p.y + sin(a + .9f) * r * 1.05f); lineTo(p.x + cos(a + .8f) * r * .55f, p.y + sin(a + .8f) * r * .55f); close() }
                    drawPath(blade, Color(0xFFD8DCE4).copy(alpha = alpha)); drawPath(blade, Color(0xFF6A707C).copy(alpha = alpha), style = Stroke(r * .05f)) } }
            1 -> { // Guard: a thick round ring with studs.
                drawCircle(Color(0xFF8A919E).copy(alpha = alpha), r, p); drawCircle(Color(0xFFC8CDD6).copy(alpha = alpha), r * .92f, p, style = Stroke(r * .14f))
                for (k in 0 until 8) { val a = k * SpinPi / 4; drawCircle(Color(0xFFEDEFF3).copy(alpha = alpha), r * .1f, p + Offset(cos(a), sin(a)) * (r * .82f)) } }
            else -> { // Stayer: a wide thin disc with weights near its edge.
                drawCircle(Color(0xFFB8BEC8).copy(alpha = alpha), r, p); drawCircle(Color(0xFF7A8290).copy(alpha = alpha), r, p, style = Stroke(r * .05f))
                for (k in 0 until 4) { val a = k * SpinPi / 2 + .4f; drawCircle(Color(0xFF555C68).copy(alpha = alpha), r * .14f, p + Offset(cos(a), sin(a)) * (r * .72f)) } }
        }
        // The coloured face with a stripe, so the spin shows.
        drawCircle(SafeBrush.radialGradient(listOf(col.lit(.45f), col, col.lit(-.35f)), p - Offset(r * .15f, r * .15f), r * .7f), r * .6f, p, alpha = alpha)
        drawLine(Color.White.copy(alpha = .8f * alpha), p - Offset(r * .55f, 0f), p + Offset(r * .55f, 0f), r * .1f, StrokeCap.Round)
        drawCircle(col.lit(-.5f).copy(alpha = alpha), r * .6f, p, style = Stroke(r * .05f))
    }
    // Blur rings when it spins fast.
    if (top.spin > .3f && top.launched && !top.out) for (k in 1..2) drawCircle(Color.White.copy(alpha = .12f * top.spin * alpha), r * (.75f + k * .12f), p, style = Stroke(r * .06f))
    drawCircle(Color(0xFFEDEFF3).copy(alpha = alpha), r * .18f, p); drawCircle(Color(0xFF8A919E).copy(alpha = alpha), r * .18f, p, style = Stroke(r * .04f)); drawCircle(Color.White.copy(alpha = .9f * alpha), r * .06f, p - Offset(r * .05f, r * .05f))
}

// ==================== HOW TO PLAY AND COVER ====================

private fun DrawScope.spinMoment(t: Float, ink: TextMeasurer, b: SpinBowl, s: SpinState, stage: SpinStage = SpinStage.BATTLE, set: (SpinScene) -> Unit = {}) {
    val lay = SpinLayout(size); drawSpinTable(lay, Look.dark); val c = SpinScene(); c.bowl = b; c.clock = t; set(c)
    drawSpinPlay(lay, c, s, stage, true, Look.dark, ink, { null }) { listOf("Red", "Blue")[it] }
}

/** Two tops launched at each other and run to a moment, for the guide pages. */
private fun spinSample(d0: Int, d1: Int, seed: Int, t: Float, p0: Float = .8f, p1: Float = .7f, more: (SpinBowl, Float) -> Unit = { _, _ -> }): SpinBowl {
    val b = SpinBowl(d0, d1, seed); b.launch(0, .4f, -1f, p0); b.launch(1, -.3f, 1f, p1); var time = 0f
    while (time < t && b.winner == -2) { more(b, time); b.step(SpinTops.DT); time += SpinTops.DT }; return b
}

internal val SpinTopsGuide = listOf(
    GuidePage("Pull back to launch", "On three, pull back on your side. A harder pull spins faster.", 3f) { t, ink ->
        val s = SpinState(1, two = true, design = listOf(0, 1)); val lay = SpinLayout(size); val b = SpinBowl(0, 1, 1)
        val from = lay.c + Offset(0f, size.height * .3f); val k = glide(t, .2f, 1.6f); val to = from + Offset(-size.width * .08f * k, size.height * .12f * k)
        if (t < 1.8f) spinMoment(t, ink, b, s, SpinStage.PULL) { c -> c.from[0] = from; c.to[0] = to }
        else { val bb = spinSample(0, 1, 1, t - 1.8f, .9f, .6f); spinMoment(t, ink, bb, s) }
        if (t < 1.8f) drawFinger(to, min(size.width, size.height) * .12f, 1f, true)
    },
    GuidePage("Knock them out", "Tops clash and lose spin. Hit one hard over the rim and it is out.", 3.4f) { t, ink ->
        spinMoment(t, ink, spinSample(0, 2, 5, .3f + t * 1.6f, 1f, .5f), SpinState(1, two = true, design = listOf(0, 2)))
    },
    GuidePage("Flick to nudge", "Flick on your side to push your top. Then it needs a moment to rest.", 3f) { t, ink ->
        spinMoment(t, ink, spinSample(1, 2, 8, .5f + t * 1.4f) { b, time -> if (time in 1f..1.01f) b.nudge(0, 1f, -1f) }, SpinState(1, two = true, design = listOf(1, 2)))
    },
    GuidePage("Pick your top", "Striker hits hard, Guard is heavy, Stayer spins longest. Play the computer or a friend.", 3f) { t, ink ->
        val lay = SpinLayout(size); drawSpinTable(lay, Look.dark)
        for (d in 0..2) { val top = SpinTop(0f, 0f, d % 2, SpinTops.designs[d]); top.launched = true; top.spin = 1f; top.turn = t * 12f
            val p = lay.p((d - 1) * 3f, 0f); drawSpinTop(p, lay.s * 1.6f, top, d, SpinColours[d % 2], t)
            boardWords(ink, SpinTops.designs[d].name, p + Offset(0f, lay.s * 1.8f), 15f, Color.White, shadow = true) }
    }
)

internal fun DrawScope.drawSpinTopsCover() {
    val h = min(size.width, size.height); val c = center; val r = h * .44f
    drawCircle(Color(0xFF9A6634), r * 1.02f, c); drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFE0B27A), Color(0xFFC08A52), Color(0xFF7A4A26)), c - Offset(r * .15f, r * .2f), r), r * .94f, c)
    val a = SpinTop(0f, 0f, 0, SpinTops.designs[0]).also { it.launched = true; it.spin = 1f; it.turn = .3f }; val b = SpinTop(0f, 0f, 1, SpinTops.designs[1]).also { it.launched = true; it.spin = 1f; it.turn = 1.1f }
    drawSpinTop(c + Offset(-r * .28f, r * .12f), r * .5f, a, 0, SpinColours[0], 0f); drawSpinTop(c + Offset(r * .3f, -r * .14f), r * .46f, b, 1, SpinColours[1], 0f)
    for (k in 0 until 7) { val an = -.5f + k * .17f; drawLine(Color(0xFFFFE08A), c + Offset(cos(an), sin(an)) * (r * .08f), c + Offset(cos(an), sin(an)) * (r * .2f), r * .02f, StrokeCap.Round) }
}
