package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Style
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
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
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Coins and the chosen knife outlive every log. */
@Serializable internal data class KnifePurse(val coins: Int = 0, val knife: Int = 0)

private class KnifeKind(val name: String, val price: Int, val blade: List<Color>, val handle: List<Color>, val band: Color)
private val KnifeKinds = listOf(
    KnifeKind("Kitchen knife", 0, listOf(Color(0xFFF4F7FB), Color(0xFFB8C2CF), Color(0xFF7D8896)), listOf(Color(0xFF4A4A58), Color(0xFF1E1E28)), Color(0xFFC8CED8)),
    KnifeKind("Hunter", 10, listOf(Color(0xFFF2F2EE), Color(0xFFB9BDB8), Color(0xFF6F7672)), listOf(Color(0xFFC98A4E), Color(0xFF6E3E1C)), Color(0xFFE6B456)),
    KnifeKind("Golden blade", 25, listOf(Color(0xFFFFF4C2), Color(0xFFF0C24A), Color(0xFFA9721A)), listOf(Color(0xFFD8344A), Color(0xFF7A1424)), Color(0xFFFFE08A)),
    KnifeKind("Jade blade", 50, listOf(Color(0xFFD8FFE9), Color(0xFF59C98E), Color(0xFF1E7A52)), listOf(Color(0xFF3A3A44), Color(0xFF15151C)), Color(0xFFE6B456)),
    KnifeKind("Frost blade", 90, listOf(Color(0xFFF2FCFF), Color(0xFF9EDCF5), Color(0xFF4C93C8)), listOf(Color(0xFFEDEFF7), Color(0xFF9AA4C4)), Color(0xFF7FD3F7)),
    KnifeKind("Sunset blade", 150, listOf(Color(0xFFFFE6A8), Color(0xFFFF8A5A), Color(0xFFB03A78)), listOf(Color(0xFF3B2A5A), Color(0xFF150E2A)), Color(0xFFFFC46A))
)

/** Woods for the logs, light to dark; every fifth log is a boss in iron. */
private val KnifeWoods = listOf(
    listOf(Color(0xFFF3D9A8), Color(0xFFD9AE6E), Color(0xFF8A5A2E)),   // pine
    listOf(Color(0xFFF7E8D0), Color(0xFFE2C79E), Color(0xFF5A4A3A)),   // birch
    listOf(Color(0xFFE9B48A), Color(0xFFC07A4A), Color(0xFF6E3A1E)),   // cherry
    listOf(Color(0xFFD9B07A), Color(0xFFA9773E), Color(0xFF5E3A18))    // oak
)
private val KnifeBossWood = listOf(Color(0xFFB8764A), Color(0xFF7A3E22), Color(0xFF2E1A12))

private const val KW = 6f; private const val KH = 10.4f; private const val KCX = 3f; private const val KCY = 3.7f; private const val KTHROW = 8.3f; private const val KLEN = 1.8f; private const val KDEEP = .36f
private fun knifeRadius(boss: Boolean) = if (boss) 1.85f else 1.62f

private class KnifeFly(var x: Float, var y: Float, var vx: Float, var vy: Float, var turn: Float, var spin: Float, val kind: Int) { var age = 0f }
private class KnifeChunk(val from: Float, val to: Float, var x: Float, var y: Float, var vx: Float, var vy: Float, var turn: Float, val spin: Float)
/** A log that just burst, drawn until its pieces are gone. */
private class KnifeBurst(val state: KnifeState, val angle: Float, val chunks: List<KnifeChunk>, val knives: List<KnifeFly>) { var age = 0f }

private class KnifeView {
    val dust = Motes(260); var time = 0f; var bump = 0f; var flash = 0f; var shake = 0f; var throwK = -1f; var arrive = 0f; var ready = 1f
    /** The log as it was before the throw, shown while the knife flies (and a moment longer after a miss). */
    var show: KnifeState? = null; var showAngle = 0f; var showT = 0f; var holdAge = -1f; var enter = 1f
    val pending = ArrayList<KnifeHappening>()
    var burst: KnifeBurst? = null
    val falling = ArrayList<KnifeFly>()
    val halves = ArrayList<KnifeFly>()
}

@Composable
internal fun KnifeTossGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { KnifeTossBoard(game, state, store, endless) }
}

@Composable
private fun KnifeTossBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<KnifeState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level && it.stage == level) }
    var run by remember(session) { mutableStateOf(KnifeRun(saved ?: KnifeRules.new(level, endless, Random.nextInt(1, 1_000_000)))) }
    val kept = rememberKeepsake(store, game.id, session); var purse by remember(session) { mutableStateOf(kept.read()?.let { decodeSavedGame(it, KnifePurse.serializer()) } ?: KnifePurse()) }
    fun keep(p: KnifePurse) { purse = p; kept.put(GameSaveJson.encodeToString(KnifePurse.serializer(), p)) }
    val clock = remember(session) { GameClock() }; val view = remember(session) { KnifeView() }; val sprites = remember { MatchSprites() }; val ink = rememberTextMeasurer()
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    var finished by remember(session) { mutableStateOf(false) }; var left by remember(session) { mutableIntStateOf(run.state.left) }; var points by remember(session) { mutableIntStateOf(run.state.points) }
    var stage by remember(session) { mutableIntStateOf(run.stage) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { left; stage; points; run.toState() }
    fun shout(s: String, ms: Long = 1000) { scope.launch { cheer = s; knifeWait(ms); if (cheer == s) cheer = null } }
    fun load(s: KnifeState) { run = KnifeRun(s); left = s.left; points = s.points; stage = s.stage; finished = false; view.show = null; view.holdAge = -1f; view.pending.clear(); view.burst = null; view.falling.clear(); view.halves.clear(); view.dust.clear(); view.throwK = -1f; clock.pause() }
    val kind = purse.knife.coerceIn(0, KnifeKinds.size - 1)

    fun chips(at: Float, angle: Float, boss: Boolean, n: Int, wood: List<Color>, power: Float) { val r = view.dust.rng; val a = (at + angle) * PI.toFloat() / 180f; val rad = knifeRadius(boss)
        repeat(n) { val s = a + (r.nextFloat() - .5f) * 1.4f; val v = power * (1.5f + r.nextFloat() * 2.5f); view.dust.add(KCX + cos(a) * rad, KCY + sin(a) * rad, cos(s) * v, sin(s) * v, .05f + .06f * r.nextFloat(), .45f + .3f * r.nextFloat(), wood[r.nextInt(3)], 14f, kind = 1, spin = 500f) } }

    fun burst(old: KnifeState, angle: Float, boss: Boolean) {
        val r = view.dust.rng; val n = if (boss) 7 else 4; val off = r.nextFloat() * 360f
        val chunks = List(n) { i -> val a0 = off + i * 360f / n; val mid = (a0 + 180f / n) * PI.toFloat() / 180f; KnifeChunk(a0, a0 + 360f / n, KCX, KCY, cos(mid) * (2.5f + r.nextFloat() * 2f), sin(mid) * 3f - 4.5f, 0f, (r.nextFloat() - .5f) * 400f) }
        val knives = old.stuck.map { a -> val t = (a + angle) * PI.toFloat() / 180f; val rad = knifeRadius(boss); KnifeFly(KCX + cos(t) * (rad + KLEN * .4f), KCY + sin(t) * (rad + KLEN * .4f), cos(t) * (3f + r.nextFloat() * 3f), sin(t) * 3f - 5f, (a + angle) - 90f, (r.nextFloat() - .5f) * 900f, kind) }
        view.burst = KnifeBurst(old, angle, chunks, knives)
        val wood = if (boss) KnifeBossWood else KnifeWoods[(old.stage - 1) % 4]
        repeat(if (boss) 46 else 26) { val a = r.nextFloat() * 6.283f; val v = 2f + r.nextFloat() * 6f; val d = r.nextFloat() * knifeRadius(boss); view.dust.add(KCX + cos(a) * d, KCY + sin(a) * d, cos(a) * v, sin(a) * v - 3f, if (boss) .05f + .1f * r.nextFloat() else .05f + .07f * r.nextFloat(), .7f + .5f * r.nextFloat(), wood[r.nextInt(3)], 14f, kind = if (boss) 3 else 1, spin = 700f) }
    }

    /** The knife arrives: everything the throw settled now shows. */
    fun arrive() {
        val old = view.show ?: run.state; val angle = view.showAngle; val boss = KnifeRules.boss(old.stage); val wood = if (boss) KnifeBossWood else KnifeWoods[(old.stage - 1) % 4]
        var hit = false
        for (e in view.pending) when (e.event) {
            KnifeEvent.STICK -> { view.bump = 1f; view.flash = 1f; chips(e.at, angle, boss, 7, wood, 1f); store.playClip("knife_stick.wav", min(9, e.count), .55f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            KnifeEvent.APPLE -> { val t = (e.at + angle) * PI.toFloat() / 180f; val x = KCX + cos(t) * (knifeRadius(boss) + .14f); val y = KCY + sin(t) * (knifeRadius(boss) + .14f)
                view.halves += KnifeFly(x, y, -2.2f, -3f, 0f, -300f, 0); view.halves += KnifeFly(x, y, 2.2f, -3f, 0f, 300f, 1)
                repeat(10) { val r = view.dust.rng; val a = r.nextFloat() * 6.283f; view.dust.add(x, y, cos(a) * 3f, sin(a) * 3f - 1f, .05f, .5f, if (it % 2 == 0) Color(0xFFFFF0C8) else Color(0xFFE8303A), 12f) }
                store.playClip("knife_apple.wav", 0, .6f); val before = KnifeKinds.indexOfLast { it.price <= purse.coins }; keep(purse.copy(coins = purse.coins + e.count)); val now = KnifeKinds.indexOfLast { it.price <= purse.coins }
                if (now > before) { store.playClip("wing_power.wav", 0, .5f); shout("New knife: ${KnifeKinds[now].name}!", 1600) } }
            KnifeEvent.HIT -> { hit = true; view.shake = 1f; store.playClip("knife_clink.wav", 0, .6f); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                view.falling += KnifeFly(KCX, KCY + knifeRadius(boss) + KLEN * .5f, (view.dust.rng.nextFloat() - .5f) * 5f, 1.5f, 0f, (if (view.dust.rng.nextBoolean()) 1 else -1) * 720f, kind)
                repeat(8) { val r = view.dust.rng; val a = r.nextFloat() * 6.283f; view.dust.add(KCX, KCY + knifeRadius(boss) + .2f, cos(a) * 4f, sin(a) * 4f, .04f, .3f, Color.White, 0f) }
                if (!endless) shout("Knife on knife!", 1500) }
            KnifeEvent.CLEAR -> { burst(old.copy(stuck = old.stuck + e.at), angle, boss); store.playClip(if (boss) "knife_boss.wav" else "knife_burst.wav", 0, .7f); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
            KnifeEvent.NEXT -> { stage = run.stage; if (KnifeRules.boss(run.stage)) shout("Here comes a boss log!", 1300) else if (run.stage % 5 == 1) shout("Round ${(run.stage + 4) / 5}", 900) }
            KnifeEvent.WON -> { finished = true; store.playEffect(FoleyEffect.SUGAR_SPECIAL); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout(if (boss) "Boss log broken!" else "Log cleared!", 1400); val s = run.toState(); scope.launch { knifeWait(1500); store.recordVaultWin(game, s.points, if (boss) "Boss log broken!" else "Level $level cleared!", KnifeRules.stars(s.fails)) } }
            KnifeEvent.OVER -> { finished = true; val n = run.state.points; store.updateVaultBestScore(game, n); scope.launch { knifeWait(1500); store.recordVaultLoss(game, if (n > best && best > 0) "A new best!" else "Knife on knife", "You broke ${run.state.logs} " + (if (run.state.logs == 1) "log" else "logs") + " for $n points." + if (best > n) " Your best is $best." else "") } }
            else -> {}
        }
        view.pending.clear()
        // A miss in a level holds the old log a moment, slowing to a stop, before the fresh one comes.
        if (hit && !endless) { view.holdAge = 0f } else if (!hit) view.show = null
        left = run.state.left; points = run.state.points
    }

    fun throwKnife() {
        if (finished || view.throwK >= 0f || view.show != null) return
        if (clock.waiting) { clock.go(); return }
        val old = run.state
        if (!run.throwKnife()) return
        view.show = old; view.showAngle = old.angle; view.showT = old.time; view.holdAge = -1f; view.throwK = 0f; view.ready = 0f
        store.playClip("knife_throw.wav", 0, .45f)
        for (e in run.events) if (e.event != KnifeEvent.THROW) view.pending += e
        run.events.clear()
    }

    fun stepView(dt: Float) {
        view.time += dt; view.dust.step(dt)
        view.bump = max(0f, view.bump - dt * 7f); view.flash = max(0f, view.flash - dt * 6f); view.shake = max(0f, view.shake - dt * 2.6f)
        view.ready = min(1f, view.ready + dt * 7f)
        view.show?.let { s -> val slow = if (view.holdAge >= 0f) max(0f, 1f - view.holdAge * 1.3f) else 1f; view.showAngle += KnifeRules.speed(s.stage, s.seed, view.showT) * dt * slow; view.showT += dt
            if (view.holdAge >= 0f) { view.holdAge += dt; if (view.holdAge > .9f && !finished) { view.show = null; view.holdAge = -1f; view.ready = 0f; view.enter = 0f } } }
        view.enter = min(1f, view.enter + dt * 3.2f)
        if (view.throwK >= 0f) { view.throwK += dt / KnifeRules.FLIGHT; if (view.throwK >= 1f) { view.throwK = -1f; arrive() } }
        view.burst?.let { b -> b.age += dt; for (c in b.chunks) { c.vy += 22f * dt; c.x += c.vx * dt; c.y += c.vy * dt; c.turn += c.spin * dt }; for (k in b.knives) { k.vy += 22f * dt; k.x += k.vx * dt; k.y += k.vy * dt; k.turn += k.spin * dt }; if (b.age > 1.6f) view.burst = null; if (b.age > .45f && b.age - dt <= .45f) view.enter = 0f }
        for (k in view.falling) { k.age += dt; k.vy += 26f * dt; k.x += k.vx * dt; k.y += k.vy * dt; k.turn += k.spin * dt }; view.falling.removeAll { it.y > KH + 2f }
        for (k in view.halves) { k.age += dt; k.vy += 22f * dt; k.x += k.vx * dt; k.y += k.vy * dt; k.turn += k.spin * dt }; view.halves.removeAll { it.y > KH + 2f }
    }
    RunClock(clock, alive = state.activeOutcome == null, onFrame = { dt -> stepView(dt) }) { if (!finished && view.holdAge < 0f) run.step(1f / KnifeRules.HZ) }

    val total = KnifeRules.knives(stage)
    ArcadeTable(tall = .52f..0.62f, wide = .52f..0.7f,
        top = { m, wide -> if (endless) GoalCard(m, if (wide) "Score" else "Score  ·  Best ${max(best, points)}", "$points", if (best > 0) min(1f, points / best.toFloat()) else null, "$left", if (left == 1) "knife" else "knives")
            else GoalCard(m, "Level $level", if (KnifeRules.boss(level)) "Break the boss log" else "Stick every knife", (total - left) / total.toFloat(), "$left", if (left == 1) "knife" else "knives") },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Style, "Knife") { val owned = KnifeKinds.indices.filter { KnifeKinds[it].price <= purse.coins }; val nx = owned[(owned.indexOf(kind) + 1) % owned.size]; keep(purse.copy(knife = nx)); store.playClip("knife_throw.wav", 4, .3f); shout(KnifeKinds[nx].name, 800) } },
            { ToolTile(it, Icons.Rounded.Replay, "Start again", ready = !finished) { store.playTap(); load(if (endless) KnifeRules.new(1, true, Random.nextInt(1, 1_000_000)) else KnifeRules.new(level, false, 0)) } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) }) }
    ) { _ ->
        val shape = RoundedCornerShape(28.dp)
        Box(Modifier.fillMaxSize().clip(shape).border(3.dp, Look.Cream, shape)
            .arcadeKeys { k, d -> if (k == Key.Spacebar || k == Key.Enter || k in UpKeys) { if (d) throwKnife(); true } else false }
            .semantics { contentDescription = "Knife toss. A wooden log spins with ${run.state.stuck.size} knives in it; $left knives to throw. Tap to throw a knife up into the log, away from the others" }
            .pointerInput(session) { awaitEachGesture { val d = awaitFirstDown(); d.consume(); throwKnife() } }
        ) {
            Canvas(Modifier.fillMaxSize()) { clock.frame; drawKnifeScene(run, view, sprites, kind, purse.coins, dark, ink, endless) }
            StartCard(clock, "Tap to throw", "Miss the other knives", show = !finished && !clock.ran, at = BiasAlignment(0f, .55f))
        }
        Box(Modifier.align(Alignment.TopCenter).padding(top = 64.dp)) { Cheer(cheer) }
    }
}

// ==================== DRAWING ====================

private fun DrawScope.drawKnifeScene(r: KnifeRun, v: KnifeView, sprites: MatchSprites, kind: Int, coins: Int, dark: Boolean, ink: TextMeasurer, endless: Boolean) {
    val u = min(size.width / KW, size.height / KH); val ox = (size.width - u * KW) / 2; val oy = (size.height - u * KH) / 2
    fun at(x: Float, y: Float) = Offset(ox + x * u, oy + y * u)
    drawKnifeWall(dark, u, v.time)
    val sh = if (v.shake > 0f) sin(v.time * 50f) * v.shake * u * .12f else 0f
    translate(sh, 0f) {
        // The log: as it was before the throw while the knife flies, then the one in play, which springs in after a burst.
        val showing = v.show ?: r.state; val angle = if (v.show != null) v.showAngle else r.state.angle
        val boss = KnifeRules.boss(showing.stage); val fade = if (v.holdAge >= 0f) (1f - (v.holdAge - .5f) / .4f).coerceIn(0f, 1f) else 1f
        val pop = if (v.show == null) .55f + .45f * easeIn(v.enter, 0f, 1f) + .06f * sin(v.enter * PI.toFloat()) else 1f
        if (v.show != null || !r.done && (v.burst == null || v.burst!!.age > .45f)) drawKnifeLog(showing, angle, boss, kind, sprites, u, ::at, v, pop, fade * (if (v.show == null) easeIn(v.enter, 0f, .4f) else 1f))
        v.burst?.let { b -> drawKnifeBurst(b, sprites, u, ::at, kind) }
        // Apple halves and the knife that bounced off.
        for (h in v.halves) { val c = at(h.x, h.y); rotate(h.turn, c) { drawKnifeAppleHalf(c, u * .26f, h.kind == 0) } }
        for (k in v.falling) { val c = at(k.x, k.y); rotate(k.turn, c) { drawKnife(c - Offset(0f, KLEN * u * .5f), u, kind) } }
        // The knife in the hand, or in the air.
        if (!r.done && !r.over || v.throwK >= 0f) {
            val y = if (v.throwK >= 0f) KTHROW + (KCY + knifeRadius(boss) - KDEEP - KTHROW) * v.throwK else KTHROW + (1f - v.ready) * (1f - v.ready) * .9f
            val c = at(KCX, y)
            if (v.throwK >= 0f) for (q in 1..4) drawKnife(c + Offset(0f, q * u * .45f), u, kind, alpha = .16f - q * .03f)
            if (v.throwK < 0f) drawOval(Color.Black, at(KCX - .35f, KTHROW + KLEN + .05f), Size(u * .7f, u * .16f), alpha = .18f * v.ready)
            drawKnife(c, u, kind, alpha = if (v.throwK >= 0f) 1f else v.ready)
        }
        v.dust.each { m -> val c = at(m.x, m.y); when (m.kind) {
            1 -> rotate(m.turn, c) { drawRect(m.color, c - Offset(m.r * u, m.r * u * .5f), Size(m.r * 2 * u, m.r * u), alpha = 1f - m.k) }
            3 -> rotate(m.turn, c) { drawRect(m.color, c - Offset(m.r * u * 2f, m.r * u * .35f), Size(m.r * 4 * u, m.r * u * .7f), alpha = 1f - m.k) }
            else -> drawCircle(m.color, m.r * u, c, alpha = 1f - m.k) } }
    }
    drawKnifeHud(r, u, ::at, kind, coins, ink, dark, endless)
}

/** Wooden planks on the wall behind, with a warm pool of light round the log. */
private fun DrawScope.drawKnifeWall(dark: Boolean, u: Float, t: Float) {
    val planks = if (dark) listOf(Color(0xFF3A2A22), Color(0xFF2E2019), Color(0xFF35251D), Color(0xFF291C16)) else listOf(Color(0xFFE9CFA4), Color(0xFFDDBF92), Color(0xFFE4C89C), Color(0xFFD6B585))
    val n = 6; val w = size.width / n
    for (i in 0 until n) { val x = i * w; drawRect(planks[i % 4], Offset(x, 0f), Size(w + 1f, size.height))
        for (g in 0 until 5) { val gx = x + w * (.15f + .17f * g + .05f * scatter(i * 7 + g, 81)); drawLine(Color.Black, Offset(gx, 0f), Offset(gx + w * .04f * sin(g + i * 1.3f), size.height), u * .012f, alpha = if (dark) .16f else .08f) }
        drawLine(Color.Black, Offset(x, 0f), Offset(x, size.height), u * .05f, alpha = if (dark) .45f else .22f); drawLine(Color.White, Offset(x + u * .04f, 0f), Offset(x + u * .04f, size.height), u * .02f, alpha = if (dark) .06f else .25f)
        for (k in 0..1) { val ky = size.height * (.18f + .55f * scatter(i, 82 + k)); drawOval(Color.Black, Offset(x + w * .35f, ky), Size(w * .2f, u * .3f), alpha = if (dark) .12f else .07f) } }
    val c = Offset(size.width / 2, size.height * .34f)
    drawCircle(SafeBrush.radialGradient(listOf((if (dark) Color(0xFFFFC27A) else Color(0xFFFFF6E0)).copy(alpha = if (dark) .32f else .55f), Color.Transparent), c, size.width * .75f), size.width * .75f, c)
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = if (dark) .35f else .12f)), size.height * .7f, size.height), Offset(0f, size.height * .7f), Size(size.width, size.height * .3f))
}

/** The log: a sprite of its face turned with it, knives stuck in its rim and apples sitting on it. */
private fun DrawScope.drawKnifeLog(s: KnifeState, angle: Float, boss: Boolean, kind: Int, sprites: MatchSprites, u: Float, at: (Float, Float) -> Offset, v: KnifeView, pop: Float, alpha: Float) {
    val rad = knifeRadius(boss) * pop; val c = at(KCX, KCY - v.bump * .1f); val px = (rad * 2 * u * 1.08f).toInt().coerceAtLeast(8)
    val wood = (s.stage - 1) % 4; val emblem = (s.stage / 5) % 3
    // Knives behind the face first: only their handles show beyond the rim.
    for (a in s.stuck) rotate(a + angle - 90f, c) { drawKnife(c + Offset(0f, rad * u - KDEEP * u), u, kind, alpha = alpha) }
    drawCircle(Color.Black, rad * u * 1.02f, c + Offset(u * .1f, u * .16f), alpha = .3f * alpha)
    val img = sprites.get("log$boss/$wood/$emblem", px, px) { drawKnifeLogFace(Offset(this.size.width / 2, this.size.height / 2), this.size.width / 2.16f, boss, wood, emblem) }
    rotate(angle, c) { putSprite(img, c, rad * 2 * u * 1.08f, rad * 2 * u * 1.08f, alpha) }
    // Light stays where it is while the log turns.
    drawCircle(SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .22f), Color.Transparent), c - Offset(rad * u * .4f, rad * u * .45f), rad * u * .9f), rad * u, c, alpha = alpha)
    drawCircle(SafeBrush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .28f)), c, rad * u), rad * u, c, alpha = alpha)
    if (v.flash > 0f) drawCircle(Color.White, rad * u, c, alpha = v.flash * .22f)
    for (a in s.apples) { val t = (a + angle) * PI.toFloat() / 180f; drawKnifeApple(c + Offset(cos(t), sin(t)) * ((rad + .14f) * u), u * .3f, a + angle + 90f) }
}

private fun DrawScope.drawKnifeLogFace(c: Offset, r: Float, boss: Boolean, wood: Int, emblem: Int) {
    val w = if (boss) KnifeBossWood else KnifeWoods[wood]
    // Bark rim, then the cut face with its rings.
    drawCircle(SafeBrush.radialGradient(listOf(lerp(w[2], Color.Black, .1f), lerp(w[2], Color.Black, .45f)), c, r), r, c)
    for (k in 0 until 28) { val a = k * 2 * PI.toFloat() / 28; drawLine(lerp(w[2], Color.Black, .55f), c + Offset(cos(a), sin(a)) * (r * .86f), c + Offset(cos(a), sin(a)) * (r * .99f), r * .035f, alpha = .6f) }
    val face = r * .84f
    drawCircle(SafeBrush.radialGradient(listOf(lerp(w[0], Color.White, .15f), w[0], w[1]), c - Offset(face * .1f, face * .12f), face * 1.1f), face, c)
    for (k in 1..7) { val rr = face * k / 8f; drawCircle(lerp(w[1], w[2], .35f), rr + face * .015f * sin(k * 2.3f), c + Offset(face * .02f * sin(k * 1.7f), face * .02f * cos(k * 1.1f)), style = Stroke(face * (.012f + .01f * (k % 2))), alpha = .55f) }
    for (k in 0 until 4) { val a = k * 1.7f + .4f; drawLine(lerp(w[2], Color.Black, .2f), c + Offset(cos(a), sin(a)) * (face * .15f), c + Offset(cos(a + .08f), sin(a + .08f)) * (face * (.55f + .3f * scatter(k, 9))), face * .018f, alpha = .45f) }
    drawCircle(lerp(w[2], Color.Black, .1f), face * .07f, c, alpha = .6f)
    if (boss) {
        // Iron bands with rivets, and a carved sign in the middle.
        drawCircle(Brush.sweepGradient(listOf(Color(0xFF9AA0AE), Color(0xFF4A4E5C), Color(0xFFC8CCD8), Color(0xFF4A4E5C), Color(0xFF9AA0AE)), c), r * .92f, c, style = Stroke(r * .1f))
        for (k in 0 until 12) { val a = k * 2 * PI.toFloat() / 12; val p = c + Offset(cos(a), sin(a)) * (r * .92f); drawCircle(Color(0xFF2E3038), r * .04f, p); drawCircle(Color(0xFFE6E8F0), r * .018f, p - Offset(r * .01f, r * .01f)) }
        drawCircle(Color(0xFF4A4E5C), face * .42f, c, style = Stroke(face * .06f))
        val p = Path(); when (emblem) {
            0 -> { for (k in 0 until 10) { val a = k * PI.toFloat() / 5 - PI.toFloat() / 2; val rr = if (k % 2 == 0) face * .32f else face * .14f; val q = c + Offset(cos(a), sin(a)) * rr; if (k == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }; p.close() }
            1 -> { p.moveTo(c.x, c.y - face * .34f); p.lineTo(c.x + face * .28f, c.y); p.lineTo(c.x, c.y + face * .34f); p.lineTo(c.x - face * .28f, c.y); p.close() }
            else -> { p.addOval(androidx.compose.ui.geometry.Rect(c.x - face * .26f, c.y - face * .26f, c.x + face * .26f, c.y + face * .26f)) }
        }
        drawPath(p, lerp(w[2], Color.Black, .25f)); drawPath(p, Color(0xFFFFD27A), style = Stroke(face * .03f), alpha = .7f)
    }
}

private fun DrawScope.drawKnifeBurst(b: KnifeBurst, sprites: MatchSprites, u: Float, at: (Float, Float) -> Offset, kind: Int) {
    val boss = KnifeRules.boss(b.state.stage); val rad = knifeRadius(boss); val px = (rad * 2 * u * 1.08f).toInt().coerceAtLeast(8)
    val img = sprites.get("log$boss/${(b.state.stage - 1) % 4}/${(b.state.stage / 5) % 3}", px, px) { drawKnifeLogFace(Offset(this.size.width / 2, this.size.height / 2), this.size.width / 2.16f, boss, (b.state.stage - 1) % 4, (b.state.stage / 5) % 3) }
    val fade = (1f - (b.age - 1f) / .6f).coerceIn(0f, 1f)
    for (ch in b.chunks) { val c = at(ch.x, ch.y); val wedge = Path().apply { moveTo(c.x, c.y); arcTo(androidx.compose.ui.geometry.Rect(c, rad * u * 1.02f), ch.from + b.angle, ch.to - ch.from, false); close() }
        rotate(ch.turn, c) { clipPath(wedge) { rotate(b.angle, c) { putSprite(img, c, rad * 2 * u * 1.08f, rad * 2 * u * 1.08f, fade) } } } }
    for (k in b.knives) { val c = at(k.x, k.y); rotate(k.turn, c) { drawKnife(c - Offset(0f, KLEN * u * .5f), u, kind, alpha = fade) } }
}

/** One knife, tip up, with its tip at [tip]. */
private fun DrawScope.drawKnife(tip: Offset, u0: Float, kind: Int, alpha: Float = 1f) {
    if (alpha <= .01f) return
    val u = u0 * 1.15f
    val k = KnifeKinds[kind.coerceIn(0, KnifeKinds.size - 1)]; val bw = u * .2f; val blade = u * .92f; val hy = tip.y + blade; val hl = u * .58f
    val p = Path().apply { moveTo(tip.x, tip.y); cubicTo(tip.x + bw * .9f, tip.y + blade * .25f, tip.x + bw * .62f, tip.y + blade * .7f, tip.x + bw * .55f, hy); lineTo(tip.x - bw * .5f, hy); lineTo(tip.x - bw * .45f, tip.y + blade * .2f); close() }
    drawPath(p, Brush.horizontalGradient(k.blade, tip.x - bw * .5f, tip.x + bw * .6f), alpha = alpha)
    drawLine(Color.White, Offset(tip.x - bw * .3f, tip.y + blade * .22f), Offset(tip.x - bw * .3f, hy - u * .04f), u * .02f, alpha = .7f * alpha)
    drawPath(p, Color.Black, style = Stroke(u * .015f), alpha = .25f * alpha)
    drawRoundRect(Brush.horizontalGradient(listOf(lerp(k.band, Color.White, .4f), k.band, lerp(k.band, Color.Black, .35f)), tip.x - bw * .8f, tip.x + bw * .8f), Offset(tip.x - bw * .8f, hy - u * .01f), Size(bw * 1.6f, u * .09f), CornerRadius(u * .03f), alpha = alpha)
    drawRoundRect(Brush.horizontalGradient(k.handle, tip.x - bw * .55f, tip.x + bw * .55f), Offset(tip.x - bw * .55f, hy + u * .08f), Size(bw * 1.1f, hl), CornerRadius(bw * .5f), alpha = alpha)
    drawLine(Color.White, Offset(tip.x - bw * .25f, hy + u * .14f), Offset(tip.x - bw * .25f, hy + hl), u * .025f, alpha = .25f * alpha)
    for (q in listOf(.3f, .72f)) drawCircle(k.band, u * .035f, Offset(tip.x, hy + u * .08f + hl * q), alpha = alpha)
}

private fun DrawScope.drawKnifeApple(c: Offset, r: Float, turn: Float) = rotate(turn, c) {
    drawCircle(Color.Black, r, c + Offset(r * .1f, r * .14f), alpha = .25f)
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFF8A80), Color(0xFFE8303A), Color(0xFF9A1420)), c - Offset(r * .35f, r * .35f), r * 1.4f), r, c)
    drawLine(Color(0xFF6A3A1A), c - Offset(0f, r * .75f), c - Offset(-r * .1f, r * 1.2f), r * .14f, StrokeCap.Round)
    val leaf = Path().apply { moveTo(c.x + r * .05f, c.y - r * 1.0f); quadraticTo(c.x + r * .5f, c.y - r * 1.45f, c.x + r * .75f, c.y - r * 1.05f); quadraticTo(c.x + r * .4f, c.y - r * .85f, c.x + r * .05f, c.y - r * 1.0f); close() }
    drawPath(leaf, Color(0xFF4CB04A)); drawCircle(Color.White, r * .2f, c - Offset(r * .4f, r * .35f), alpha = .6f)
}

private fun DrawScope.drawKnifeAppleHalf(c: Offset, r: Float, left: Boolean) {
    val s = if (left) -1f else 1f
    drawArc(SafeBrush.radialGradient(listOf(Color(0xFFFF8A80), Color(0xFFC8202A)), c, r), if (left) 90f else -90f, 180f, true, c - Offset(r, r), Size(r * 2, r * 2))
    drawArc(Color(0xFFFFF4DA), if (left) 90f else -90f, 180f, true, c - Offset(r * .82f, r * .82f) + Offset(s * -r * .06f, 0f), Size(r * 1.64f, r * 1.64f))
    drawCircle(Color(0xFF6A3A1A), r * .1f, c + Offset(s * r * .3f, -r * .1f)); drawCircle(Color(0xFF6A3A1A), r * .1f, c + Offset(s * r * .3f, r * .2f))
}

/** Knives still to throw down the left, the stage of five with its boss at the top, and the coins. */
private fun DrawScope.drawKnifeHud(r: KnifeRun, u: Float, at: (Float, Float) -> Offset, kind: Int, coins: Int, ink: TextMeasurer, dark: Boolean, endless: Boolean) {
    val total = KnifeRules.knives(r.stage); val left = r.state.left
    for (i in 0 until total) { val c = at(.45f, KH - .6f - i * .56f); val on = i < left && !r.done
        drawKnifeIcon(c, u * .52f, on, dark) }
    // Five logs to a round: the boss is the last, shown larger.
    val first = (r.stage - 1) / 5 * 5 + 1
    for (i in 0 until 5) { val st = first + i; val c = at(KW / 2 + (i - 2) * .62f, .48f); val boss = KnifeRules.boss(st); val rr = u * (if (boss) .2f else .13f)
        val done = st < r.stage || (st == r.stage && r.done); val now = st == r.stage && !r.done
        drawCircle(Color.Black, rr * 1.25f, c, alpha = .25f)
        drawCircle(if (done) Color(0xFFFFC94A) else if (now) Color.White else Color.White.copy(alpha = .3f), rr, c)
        if (boss) drawCircle(Color(0xFF7A3E22), rr * .5f, c)
        if (now) drawCircle(Color.White, rr * 1.6f, c, style = Stroke(u * .03f), alpha = .7f) }
    // Coins kept from sliced apples.
    val cc = at(KW - .9f, .48f)
    drawRoundRect(Color.Black.copy(alpha = .3f), cc - Offset(u * .62f, u * .24f), Size(u * 1.24f, u * .48f), CornerRadius(u * .24f))
    drawKnifeApple(cc - Offset(u * .34f, -u * .02f), u * .15f, 0f)
    boardWords(ink, "$coins", cc + Offset(u * .2f, 0f), (u / density) * .3f, Color.White)
}

private fun DrawScope.drawKnifeIcon(c: Offset, s: Float, on: Boolean, dark: Boolean) {
    val col = if (on) Color.White else Color.Black.copy(alpha = if (dark) .4f else .18f)
    val p = Path().apply { moveTo(c.x, c.y - s * .5f); quadraticTo(c.x + s * .2f, c.y - s * .25f, c.x + s * .13f, c.y + s * .05f); lineTo(c.x - s * .12f, c.y + s * .05f); lineTo(c.x - s * .12f, c.y - s * .3f); close() }
    if (on) translate(s * .04f, s * .05f) { drawPath(p, Color.Black, alpha = .25f) }
    drawPath(p, col); drawRoundRect(col, Offset(c.x - s * .09f, c.y + s * .1f), Size(s * .18f, s * .4f), CornerRadius(s * .08f))
}

// ==================== COVER AND GUIDE ====================

internal val KnifeTossCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val w = size.width; val h = size.height; val u = min(w * .86f, h * .86f) / 4.6f; val c = Offset(w / 2, h * .42f); val rad = u * 1.05f
    for ((a, k) in listOf(-30f to 0, 60f to 2, 150f to 1, 215f to 3)) rotate(a - 90f, c) { drawKnife(c + Offset(0f, rad - u * .22f), u * .78f, k) }
    drawCircle(Color.Black, rad, c + Offset(u * .08f, u * .12f), alpha = .3f)
    drawKnifeLogFace(c, rad, false, 3, 0)
    drawKnifeApple(c + Offset(cos(-1.9f), sin(-1.9f)) * (rad + u * .1f), u * .2f, -18f)
    drawKnife(Offset(w / 2, h * .42f + rad + u * .55f), u * .78f, 2)
}

private fun DrawScope.knifeDemo(t: Float): Float { drawKnifeWall(Look.dark, size.width / KW, t); return min(size.width / KW, size.height / KH) }

internal val KnifeTossGuide = arcadeGuide(
    GuidePage("Tap to throw", "Each tap throws a knife up into the spinning log. It sticks and turns with it.", 3f) { t, _ ->
        val u = knifeDemo(t); val c = Offset(size.width / 2, size.height * .35f); val a = t * 70f; val rad = u * 1.3f
        for (k in listOf(10f, 130f)) rotate(k + a - 90f, c) { drawKnife(c + Offset(0f, rad - u * .3f), u, 0) }
        rotate(a, c) { drawKnifeLogFace(c, rad / .925f * .925f, false, 0, 0) }
        val k = ((t % 1.5f) / .25f).coerceIn(0f, 1f); drawKnife(Offset(size.width / 2, size.height * .8f + (c.y + rad - u * .3f - size.height * .8f) * k), u, 0)
        drawFinger(Offset(size.width * .78f, size.height * .72f), u * 1.2f, 1f, (t % 1.5f) < .3f)
    },
    GuidePage("Never knife on knife", "A knife that meets one already stuck bounces off, and the log starts again.", 3f) { t, _ ->
        val u = knifeDemo(t); val c = Offset(size.width / 2, size.height * .35f); val rad = u * 1.3f
        rotate(0f, c) { drawKnife(c + Offset(0f, rad - u * .3f), u, 0) }; drawKnifeLogFace(c, rad, false, 2, 0)
        val k = (t / .4f).coerceIn(0f, 1f); val back = (t - .4f).coerceAtLeast(0f)
        val tip = Offset(size.width / 2 + back * u * 2f, size.height * .8f + (c.y + rad + u * 1.25f - size.height * .8f) * k + back * back * u * 6f)
        rotate(back * 400f, tip) { drawKnife(tip, u, 0) }
        if (t in .4f..1.0f) drawCircle(Color.White, u * (.2f + (t - .4f)), Offset(size.width / 2, c.y + rad + u * 1.25f), style = Stroke(u * .06f), alpha = 1f - (t - .4f) / .6f)
    },
    GuidePage("Slice the apples", "Hit an apple on the rim to slice it. Apples are coins, and coins bring new knives.", 3f) { t, _ ->
        val u = knifeDemo(t); val c = Offset(size.width / 2, size.height * .35f); val rad = u * 1.3f; drawKnifeLogFace(c, rad, false, 1, 0)
        if (t < 1f) drawKnifeApple(c + Offset(0f, rad + u * .2f), u * .32f, 180f) else { val q = t - 1f; drawKnifeAppleHalf(c + Offset(-q * u * 1.5f, rad + u * .2f + q * q * u * 3f), u * .3f, true); drawKnifeAppleHalf(c + Offset(q * u * 1.5f, rad + u * .2f + q * q * u * 3f), u * .3f, false) }
        val k = (t / 1f).coerceIn(0f, 1f); drawKnife(Offset(size.width / 2, size.height * .8f + (c.y + rad - u * .3f - size.height * .8f) * k), u, 1)
    },
    GuidePage("Boss logs", "Every fifth log is a boss in iron bands. Fill it with knives and it shatters into splinters.", 3f) { t, _ ->
        val u = knifeDemo(t); val c = Offset(size.width / 2, size.height * .38f); val rad = u * 1.5f; val a = t * 90f
        for (k in 0 until 6) rotate(k * 60f + a - 90f, c) { drawKnife(c + Offset(0f, rad - u * .3f), u, 2) }
        rotate(a, c) { drawKnifeLogFace(c, rad, true, 0, 0) }
    }
)

/** Waits on the screen's own frames rather than a timer thread, so it keeps pace with the game and never races drawing. */
private suspend fun knifeWait(ms: Long) { val t0 = withFrameMillis { it }; while (withFrameMillis { it } - t0 < ms) Unit }
