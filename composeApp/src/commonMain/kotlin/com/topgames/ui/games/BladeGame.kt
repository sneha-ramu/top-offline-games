package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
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
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.FoleyEffect
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

@Composable
internal fun BladeGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { BladeScreen(game, state, store, endless) }
}

/** The camera follows the hero; [u] is the pixels of one step on the field. */
internal class BladeView(val size: Size, val cx: Float, val cy: Float) {
    val u = minOf(size.width, size.height * .64f) / 8.6f
    fun at(x: Float, y: Float) = Offset(size.width / 2 + (x - cx) * u, size.height * .52f + (y - cy) * u)
}

private fun bladeTime(sec: Float): String { val t = sec.toInt().coerceAtLeast(0); return "${t / 60}:${(t % 60).toString().padStart(2, '0')}" }

@Composable
private fun BladeScreen(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<BladeState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && !it.lost && !Blade.won(it) }
    val s = remember(session) { saved?.let { Blade.copy(it).also { q -> q.calm = 2.5f; Blade.refill(q) } } ?: Blade.new(level, Random.nextInt(1, 1_000_000), endless) }
    var calm by remember(session) { mutableStateOf(Blade.copy(s)) }; var finished by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var begun by remember(session) { mutableStateOf(saved != null) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { calm }

    val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val book = rememberSpriteBook(session); val clock = rememberWorldClock(session); val keys = remember(session) { WorldKeys() }; val night = Look.dark
    val feel = remember(session) { BladeFeel() }; var room by remember { mutableStateOf(Size(1f, 1f)) }
    fun rarely(what: String, gap: Float, act: () -> Unit) { if (clock.time - (feel.last[what] ?: -9f) >= gap) { feel.last[what] = clock.time; act() } }
    fun tell(e: BladeEvent) { val v = BladeView(room, feel.camX, feel.camY); val at = v.at(e.x, e.y); val u = v.u; when (e.kind) {
        "slash" -> rarely("slash", .07f) { store.playClip("blade_slash.wav", (0..4).random(), .32f) }
        "stab" -> rarely("stab", .06f) { store.playClip("blade_hit.wav", (0..3).random(), .28f) }
        "knife" -> rarely("knife", .1f) { store.playClip("blade_knife.wav", (0..3).random(), .30f) }
        "glow" -> feel.glowAt = clock.time
        "bolt" -> { feel.bolt(e.x, e.y, clock.time); rarely("bolt", .1f) { store.playClip("bastion_zap.wav", (0..3).random(), .36f) } }
        "throw" -> rarely("throw", .2f) { store.playClip("garden_toss.wav", -2, .35f) }
        "boom" -> { feel.boom(e.x, e.y, clock.time); rarely("boom", .1f) { store.playClip("castle_boom.wav", (0..3).random(), .4f) } }
        "gone" -> { feel.gone(e.x, e.y, clock.time); rarely("gone", .05f) { store.playClip("blade_pop.wav", (0..5).random(), .26f) }; if (e.n == Blade.KING) { cheer = "The shadow king falls!"; feel.cheerAt = clock.time; haptic.performHapticFeedback(HapticFeedbackType.LongPress); for (k in 0..2) sparks.burst(at, listOf(Color(0xFFFFE27A), Color.White, Color(0xFFC07AF0))[k], u * 1.2f, 12) } }
        "gem" -> rarely("gem", .045f) { store.playClip("blade_gem.wav", minOf(9, feel.gems++ % 10), .22f) }
        "rank" -> { store.playClip("blade_level.wav", gain = .5f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); sparks.burst(at - Offset(0f, u * .5f), Color(0xFFFFE27A), u, 16) }
        "pick" -> { store.playEffect(FoleyEffect.SUGAR_SPECIAL); feel.gems = 0; sparks.say(Blade.Names.getOrElse(e.n) { "Healed" }, at - Offset(0f, u * 1.2f), Color(0xFFFFE27A)) }
        "hurt" -> { feel.hurtAt = clock.time; rarely("hurt", .4f) { store.playEffect(FoleyEffect.CUSHION_THUD); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } }
        "boss" -> { cheer = "The shadow king is here!"; feel.cheerAt = clock.time; store.playClip("crowd_horn.wav", -5, .55f) }
        "spare" -> { cheer = "Back on your feet!"; feel.cheerAt = clock.time; feel.boom(e.x, e.y, clock.time, 3f); store.playEffect(FoleyEffect.SUGAR_BURST); haptic.performHapticFeedback(HapticFeedbackType.LongPress) } } }

    WorldLoop(clock, running = !finished) { dt ->
        var ix = keys.x.toFloat() + feel.ix; var iy = keys.y.toFloat() + feel.iy; val l = sqrt(ix * ix + iy * iy); if (l > 1f) { ix /= l; iy /= l }; if (l > .1f) begun = true
        if (begun) Blade.step(s, dt, ix, iy); for (e in s.events.toList()) tell(e); s.events.clear()
        feel.camX += (s.x + s.faceX * .4f - feel.camX) * .08f; feel.camY += (s.y + s.faceY * .3f - feel.camY) * .08f; if (s.walking) feel.walk += dt * 2.6f
        if (cheer != null && clock.time - feel.cheerAt > 1.8f && !finished) cheer = null
        rarely("photo", .25f) { calm = Blade.copy(s) }; if (s.offer != calm.offer) calm = Blade.copy(s)
        if (!finished && (s.lost || Blade.won(s))) { finished = true; calm = Blade.copy(s); if (!s.lost) { cheer = "You made it!"; store.playEffect(FoleyEffect.SUGAR_WIN); haptic.performHapticFeedback(HapticFeedbackType.LongPress); val v = BladeView(room, feel.camX, feel.camY); for (k in 0..s.foes.n - 1) feel.gone(s.foes.x[k], s.foes.y[k], clock.time); s.foes.n = 0; for (k in 0..6) sparks.burst(v.at(s.x + cos(k * .9f) * 2f, s.y + sin(k * .9f) * 2f), listOf(Color(0xFFFFD45E), Color(0xFFFF8FB3), Color(0xFF8FDCF7))[k % 3], v.u * 1.3f, 12) } }
    }
    LaunchedEffect(finished) { if (!finished) return@LaunchedEffect
        if (!s.lost) { delay(1200); store.recordVaultWin(game, Blade.score(s), "You made it!", Blade.stars(s)) }
        else { store.updateVaultBestScore(game, if (endless) s.time.toInt() else 0); delay(800); store.recordVaultLoss(game, if (endless) "You lasted ${bladeTime(s.time)}" else "So close!", "Keep moving in wide circles, and pick a second weapon early.") } }

    WorldTable(side = 290.dp,
        top = { m, _ -> Surface(m, shape = RoundedCornerShape(24.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 8.dp) { Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.clip(RoundedCornerShape(16.dp)).background(Look.Plum).padding(horizontal = 10.dp, vertical = 5.dp).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (endless) bladeTime(calm.time) else bladeTime(calm.goal - calm.time), color = Color.White, fontSize = 21.sp, lineHeight = 24.sp, fontWeight = FontWeight.Black, maxLines = 1)
                    Text(if (endless) "survived" else "to go", color = Color.White.copy(alpha = .85f), fontSize = 12.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Icon(Icons.Rounded.Favorite, null, Modifier.size(18.dp), tint = Color(0xFFE0455A)); Box(Modifier.weight(1f).height(11.dp).clip(CircleShape).background(Look.CreamDeep)) { Box(Modifier.fillMaxHeight().fillMaxWidth((calm.hp / calm.top).coerceIn(.02f, 1f)).clip(CircleShape).background(Color(0xFFE0455A))) } }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Text("${calm.rank}", Modifier.widthIn(min = 18.dp), fontSize = 14.sp, lineHeight = 16.sp, fontWeight = FontWeight.Black, color = Color(0xFF3A8FD8), maxLines = 1); Box(Modifier.weight(1f).height(11.dp).clip(CircleShape).background(Look.CreamDeep)) { Box(Modifier.fillMaxHeight().fillMaxWidth((calm.xp / Blade.need(calm).toFloat()).coerceIn(.02f, 1f)).clip(CircleShape).background(Color(0xFF5BB8F5))) } } }
                LookIcon(Icons.Rounded.Pause, "Pause", plain = true) { store.playTap(); clock.paused = true } }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { for (g in calm.gear) Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(Look.CreamDeep).semantics { contentDescription = "${Blade.Names[g.kind]}, level ${g.level}" }) { Canvas(Modifier.fillMaxSize()) { drawBladeIcon(center, size.width * .8f, g.kind) }; Text("${g.level}", Modifier.align(Alignment.BottomEnd).padding(end = 2.dp), fontSize = 11.sp, lineHeight = 12.sp, fontWeight = FontWeight.Black, color = Look.Accent) }
                Spacer(Modifier.weight(1f)); Text("${calm.kills} beaten", fontSize = 13.sp, lineHeight = 16.sp, color = Look.InkSoft, fontWeight = FontWeight.Bold, maxLines = 1) }
        } } },
        tools = { m, wide -> if (wide) ToolGrid(m, true, { ToolTile(it, Icons.Rounded.Pause, "Pause", ready = !finished) { store.playTap(); clock.paused = true } }, { EndlessTool(it, store, game.id, endless, !state.dailyModeActive && !finished) })
            else ToolGrid(m, false, { EndlessTool(it, store, game.id, endless, !state.dailyModeActive && !finished) }) }
    ) { _ ->
        Canvas(Modifier.fillMaxSize().semantics { contentDescription = "The field. Drag anywhere to move. ${calm.kills} beaten, health ${calm.hp.toInt()} of ${calm.top.toInt()}." }
            .worldKeys(keys)
            .pointerInput(session) { awaitEachGesture { val d = awaitFirstDown(); d.consume(); feel.stick = d.position; feel.knob = d.position
                val most = 52.dp.toPx()
                try {
                    while (true) {
                        val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break
                        c.consume()
                        if (!c.pressed) break
                        val delta = c.position - d.position
                        val dv = delta * (most / delta.getDistance().coerceAtLeast(most))
                        feel.knob = d.position + dv
                        feel.ix = dv.x / most
                        feel.iy = dv.y / most
                    }
                } finally {
                    feel.stick = null; feel.ix = 0f; feel.iy = 0f
                } } }
        ) { clock.frame; room = size; drawBladeField(BladeView(size, feel.camX, feel.camY), s, feel, book, clock.time, night) }
        SparkLayer(sparks, Modifier.fillMaxSize()); Box(Modifier.align(Alignment.TopCenter).padding(top = 18.dp)) { Cheer(cheer) }
        if (!begun) WorldHint("Drag anywhere to move", Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp))
        // Choosing what to take when the hero grows.
        if (calm.offer.isNotEmpty() && !finished) Box(Modifier.matchParentSize().background(Color(0xFF1C0F26).copy(alpha = .42f)), contentAlignment = Alignment.Center) {
            Column(Modifier.padding(14.dp).widthIn(max = 420.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(shape = CircleShape, color = Look.Cream, contentColor = Look.Ink, shadowElevation = 8.dp) { Text("Level ${calm.rank}! Choose one", Modifier.padding(horizontal = 20.dp, vertical = 9.dp), fontSize = 18.sp, fontWeight = FontWeight.Black) }
                calm.offer.forEachIndexed { i, k -> val have = Blade.gear(calm, k)?.level ?: 0
                    Surface(onClick = { if (Blade.pick(s, i)) { calm = Blade.copy(s); store.playTap() } }, modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).semantics { contentDescription = "${Blade.Names.getOrElse(k) { "Heal" }}. ${Blade.Says.getOrElse(k) { "Health back to full." }}" }, shape = RoundedCornerShape(20.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 8.dp) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)).background(Look.CreamDeep)) { Canvas(Modifier.fillMaxSize()) { drawBladeIcon(center, size.width * .82f, k) } }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) { Text(Blade.Names.getOrElse(k) { "Heal" }, fontSize = 17.sp, lineHeight = 20.sp, fontWeight = FontWeight.Black, maxLines = 1); Text(Blade.Says.getOrElse(k) { "Health back to full." }, fontSize = 14.sp, lineHeight = 17.sp, color = Look.InkSoft) }
                            Text(if (k >= 9) "" else if (have == 0) "New" else "${have + 1}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black, modifier = Modifier.clip(CircleShape).background(if (have == 0) Look.Berry else Look.Plum).padding(horizontal = 9.dp, vertical = 3.dp)) } } } } }
        WorldPauseCard(clock)
    }
}

private class BladeMark(val x: Float, val y: Float, val at: Float, val k: Float = 1f)
/** What only the picture needs: the camera, the thumb stick, puffs, bolts and blasts. */
internal class BladeFeel { val last = HashMap<String, Float>(); var camX = 0f; var camY = 0f; var walk = 0f; var cheerAt = -9f; var hurtAt = -9f; var glowAt = -9f; var gems = 0
    var stick: Offset? = null; var knob = Offset.Zero; var ix = 0f; var iy = 0f
    private val puffs = ArrayDeque<BladeMark>(); private val bolts = ArrayDeque<BladeMark>(); private val booms = ArrayDeque<BladeMark>()
    fun gone(x: Float, y: Float, t: Float) { puffs.addLast(BladeMark(x, y, t)); if (puffs.size > 60) puffs.removeFirst() }
    fun bolt(x: Float, y: Float, t: Float) { bolts.addLast(BladeMark(x, y, t)); if (bolts.size > 10) bolts.removeFirst() }
    fun boom(x: Float, y: Float, t: Float, k: Float = 1.2f) { booms.addLast(BladeMark(x, y, t, k)); if (booms.size > 10) booms.removeFirst() }
    fun DrawScope.marks(v: BladeView, t: Float) { val u = v.u
        for (p in puffs) { val q = (t - p.at) / .45f; if (q !in 0f..1f) continue; val c = v.at(p.x, p.y) - Offset(0f, u * .3f); for (k in 0..4) { val a = k * 1.26f + p.x; drawCircle(Color(0xFFEDE6FF), u * (.10f + q * .06f), c + Offset(cos(a), sin(a)) * (u * .4f * q), alpha = (1f - q) * .75f) } }
        for (b in booms) { val q = (t - b.at) / .5f; if (q !in 0f..1f) continue; val c = v.at(b.x, b.y); val r = u * b.k * (.5f + q * .7f)
            drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFF4C0).copy(alpha = 1f - q), Color(0xFFFF8A3C).copy(alpha = (1f - q) * .7f), Color.Transparent), c, r), r, c); drawCircle(Color.White, r * 1.1f, c, alpha = (1f - q) * .45f, style = Stroke(u * .05f)) }
        for (b in bolts) { val q = (t - b.at) / .25f; if (q !in 0f..1f) continue; val c = v.at(b.x, b.y); val r = Random((b.at * 977).toInt()); val path = Path(); var p = Offset(c.x + (r.nextFloat() - .5f) * u, c.y - u * 6f); path.moveTo(p.x, p.y)
            while (p.y < c.y) { p = Offset(p.x + (r.nextFloat() - .5f) * u * .6f, minOf(c.y, p.y + u * .7f)); path.lineTo(if (p.y >= c.y) c.x else p.x, p.y) }
            drawPath(path, Color(0xFFFFF0A0), alpha = (1f - q) * .5f, style = Stroke(u * .22f, cap = StrokeCap.Round, join = StrokeJoin.Round)); drawPath(path, Color.White, alpha = 1f - q, style = Stroke(u * .07f, cap = StrokeCap.Round, join = StrokeJoin.Round)); drawCircle(Color(0xFFFFF7B0), u * .7f * (1f - q), c, alpha = .6f) } } }

// ==================== DRAWING ====================

private class BladeLand(val a: Color, val b: Color, val flower: Color, val stone: Color)
private val BladeLands = listOf(BladeLand(Color(0xFF8FCB6A), Color(0xFF82BF60), Color(0xFFFFF2A6), Color(0xFFD8D0C4)), BladeLand(Color(0xFFD8B46A), Color(0xFFCCA65E), Color(0xFFE85A3A), Color(0xFFE2D4BC)),
    BladeLand(Color(0xFF9AD0B4), Color(0xFF8CC4A6), Color(0xFFFFB3D0), Color(0xFFCFD8D4)), BladeLand(Color(0xFFE6EEF4), Color(0xFFDAE5EE), Color(0xFF8FD8F5), Color(0xFFBFC8D8)))

private fun DrawScope.drawBladeField(v: BladeView, s: BladeState, feel: BladeFeel, book: SpriteBook, t: Float, night: Boolean) {
    val u = v.u; val land = BladeLands[(if (s.endless) 0 else (s.level - 1) / 4) % BladeLands.size]; val tile = 4f; val tp = tile * u
    // The ground: one painted square of four by four steps, stamped over and over.
    val key = "tile${tp.toInt()}-${BladeLands.indexOf(land)}"; val x0 = floor((v.cx - size.width / 2 / u) / tile) * tile; val y0 = floor((v.cy - size.height * .52f / u) / tile) * tile
    var ty = y0; while (v.at(0f, ty).y < size.height) { var tx = x0; while (v.at(tx, 0f).x < size.width) { book.draw(this, key, Offset(v.at(tx, ty).x, v.at(tx, ty).y), tp + 1f, tp + 1f) { bladeTile(tp, u, land) }; tx += tile }; ty += tile }
    // Lanterns standing in a loose grid; they glow at night.
    val lanterns = ArrayList<Offset>(); val lx0 = floor((v.cx - size.width / u) / 6f).toInt(); val ly0 = floor((v.cy - size.height / u) / 6f).toInt()
    for (gx in lx0..lx0 + (size.width / u / 6f).toInt() + 3) for (gy in ly0..ly0 + (size.height / u / 6f).toInt() + 3) { val h = (gx * 73856093) xor (gy * 19349663); if (h and 3 != 0) continue; val p = v.at(gx * 6f + (h shr 4 and 7) * .4f, gy * 6f + (h shr 8 and 7) * .4f); if (p.x in -u..size.width + u && p.y in -u..size.height + u * 2) lanterns += p }
    // The glow ring lies on the ground under everybody.
    Blade.gear(s, Blade.AURA)?.let { val c = v.at(s.x, s.y); val r = Blade.auraRadius(s) * u; val pulse = maxOf(0f, 1f - (t - feel.glowAt) / .4f)
        drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFE27A).copy(alpha = .05f), Color(0xFFFFC94A).copy(alpha = .26f + .2f * pulse), Color.Transparent), c, r), c - Offset(r, r * .8f), Size(r * 2, r * 1.6f)); drawOval(Color(0xFFFFE27A), c - Offset(r, r * .8f), Size(r * 2, r * 1.6f), alpha = .35f + .3f * pulse, style = Stroke(u * .04f)) }
    val g = s.gems; for (k in 0 until g.n) { val p = v.at(g.x[k], g.y[k]); if (p.x in -u..size.width + u && p.y in -u..size.height + u) drawBladeGem(p, u * .5f, g.worth[k], t) }
    // Everybody sorted by their feet: creatures, lanterns and the hero.
    class One(val y: Float, val draw: () -> Unit); val all = ArrayList<One>(s.foes.n + 16); val f = s.foes
    for (k in 0 until f.n) { val p = v.at(f.x[k], f.y[k]); if (p.x !in -u * 2..size.width + u * 2 || p.y !in -u..size.height + u * 3) continue; val kind = f.kind[k]; val sz = u * Blade.Size[kind] * 2.5f; val left = f.x[k] > s.x; val n = ((t * 5f + f.id[k] * .37f).toInt() % 4); val hit = f.hurt[k] < .1f
        all += One(p.y) { book.draw(this, "b$kind-$n-$left-${sz.toInt()}", p - Offset(sz, sz * 1.5f), sz * 2f, sz * 1.7f, tint = if (hit) ColorFilter.tint(Color.White.copy(alpha = .7f), BlendMode.SrcAtop) else null) { drawBladeFoe(Offset(sz, sz * 1.5f), sz, kind, n / 4f, left) }
            if (kind >= Blade.GOLEM && f.hp[k] < f.full[k]) drawBastionBar(p - Offset(0f, sz * 1.25f), sz * .7f, f.hp[k] / f.full[k], false) } }
    for (p in lanterns) all += One(p.y) { drawBladeLantern(p, u * 1.1f, t) }
    val hero = v.at(s.x, s.y); all += One(hero.y) { drawBladeHero(hero, u * 1.25f, feel.walk, s.walking, s.faceX < -.1f, t, t - feel.hurtAt < .25f, Blade.won(s)) }
    all.sortBy { it.y }; for (o in all) o.draw()
    // Weapons in the air.
    if (Blade.gear(s, Blade.SPIN) != null) { val n = Blade.spinCount(s); val rad = Blade.spinRadius(s); for (b in 0 until n) { val a = s.spin + b * 2 * PI.toFloat() / n; drawBladeSpinner(v.at(s.x + cos(a) * rad, s.y + sin(a) * rad * .8f) - Offset(0f, u * .45f), u * .5f, a * 180f / PI.toFloat() + 90f) } }
    for (q in s.knives) { val p = v.at(q.x, q.y) - Offset(0f, u * .45f); val ang = kotlin.math.atan2(q.vy, q.vx) * 180f / PI.toFloat() + 90f; withTransform({ rotate(ang, p) }) { drawLine(Color.White, p + Offset(0f, u * .1f), p + Offset(0f, u * .45f), u * .06f, StrokeCap.Round, alpha = .25f); drawBladeIcon(p, u * .42f, Blade.KNIFE) } }
    for (b in s.bombs) { val k = (b.age / .6f).coerceIn(0f, 1f); val a = v.at(b.fx, b.fy); val c = v.at(b.tx, b.ty); val p = a + (c - a) * k - Offset(0f, sin(k * PI.toFloat()) * u * 1.6f + u * .3f); shade(a + (c - a) * k, u * .14f, u * .05f, .25f); withTransform({ rotate(k * 360f, p) }) { drawBladeIcon(p, u * .45f, Blade.BOMB) } }
    with(feel) { marks(v, t) }
    if (night) { nightVeil(); for (p in lanterns) lampGlow(p - Offset(0f, u * .9f), u * 2.2f, .5f, Color(0xFFFFB25E)); lampGlow(hero - Offset(0f, u * .6f), u * 2.6f, .22f, Color(0xFFBFD8FF)); for (k in 0 until g.n) { val p = v.at(g.x[k], g.y[k]); if (p.x in 0f..size.width && p.y in 0f..size.height) lampGlow(p - Offset(0f, u * .15f), u * .4f, .35f, Color(0xFF8FDCF7)) }; with(feel) { marks(v, t) } }
    // Edges fade a little so the eye stays on the hero.
    drawRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.Transparent, Color(0xFF1C0F26).copy(alpha = if (night) .35f else .16f)), hero, maxOf(size.width, size.height) * .75f))
    feel.stick?.let { c -> drawCircle(Color.White, 52f * density, c, alpha = .18f); drawCircle(Color.White, 52f * density, c, alpha = .5f, style = Stroke(2f * density)); drawCircle(Color.White, 24f * density, feel.knob, alpha = .75f); drawCircle(Color(0xFF7A3E8E), 24f * density, feel.knob, alpha = .4f, style = Stroke(2f * density)) }
}

/** One square of ground: soft grass with flagstones, flowers and pebbles, its edges matching its neighbours. */
private fun DrawScope.bladeTile(tp: Float, u: Float, land: BladeLand) {
    val r = Random(41); drawRect(land.a); for (i in 0..3) for (j in 0..3) if ((i + j) % 2 == 0) drawRect(land.b, Offset(i * u, j * u), Size(u, u), alpha = .5f)
    for (k in 0 until 50) { val p = Offset(r.nextFloat() * tp, r.nextFloat() * tp); for (m in -1..1) drawLine(land.a.dim(.2f), p, p + Offset(m * u * .05f, -u * .1f), u * .02f, StrokeCap.Round) }
    for (k in 0 until 3) { val c = Offset(u * (.6f + k * 1.3f), u * (.8f + (k * 1.7f) % 2.4f)); for (m in 0..2) { val q = c + Offset(m * u * .38f, (m % 2) * u * .2f); drawOval(land.stone.dim(.25f), q - Offset(u * .17f, u * .09f) + Offset(0f, u * .025f), Size(u * .34f, u * .18f)); drawOval(Brush.linearGradient(listOf(land.stone.warm(.3f), land.stone), q - Offset(u * .17f, u * .1f), q + Offset(u * .17f, u * .08f)), q - Offset(u * .17f, u * .1f), Size(u * .34f, u * .18f)) } }
    for (k in 0 until 9) { val c = Offset(r.nextFloat() * tp, r.nextFloat() * tp); for (j in 0..4) { val a = j * 1.256f; drawCircle(land.flower, u * .035f, c + Offset(cos(a), sin(a)) * (u * .045f)) }; drawCircle(Color(0xFFFFB13B), u * .028f, c) }
    for (k in 0 until 6) { val c = Offset(r.nextFloat() * tp, r.nextFloat() * tp); drawOval(land.stone.dim(.3f), c, Size(u * .1f, u * .06f)); drawOval(Color.White.copy(alpha = .5f), c, Size(u * .05f, u * .025f)) }
}

// ==================== COVER AND GUIDE ====================

internal fun DrawScope.drawBladeCover(@Suppress("UNUSED_PARAMETER") ink: TextMeasurer) {
    val z = minOf(size.width, size.height) * .86f; val c = Offset(size.width / 2, size.height / 2); val u = z / 3.2f
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF9AD07A), Color(0xFF6FA858)), c, z * .5f), z * .46f, c); drawCircle(Color(0xFFFFE27A), z * .30f, c + Offset(0f, u * .1f), alpha = .25f)
    for (k in 0..5) { val a = k * 1.05f + .3f; drawBladeFoe(c + Offset(cos(a) * z * .34f, sin(a) * z * .28f + u * .35f), u * .55f, k % 4, k * .2f, cos(a) > 0) }
    drawBladeHero(c + Offset(0f, u * .55f), u * 1.1f, .2f, true, false, .3f)
    for (k in 0..2) { val a = k * 2.09f + .4f; drawBladeSpinner(c + Offset(cos(a) * u * .85f, sin(a) * u * .65f), u * .45f, a * 57.3f + 90f) }
}

private fun DrawScope.bladePage(): Pair<Float, Offset> { val u = minOf(size.width / 5f, size.height / 3.8f); val c = Offset(size.width / 2, size.height / 2); drawRoundRect(Color(0xFF8FCB6A), c - Offset(u * 2.4f, u * 1.75f), Size(u * 4.8f, u * 3.5f), CornerRadius(u * .3f)); for (k in 0..14) { val p = c + Offset(((k * 37) % 46 - 23) * u * .1f, ((k * 53) % 32 - 16) * u * .1f); drawCircle(Color(0xFFFFF2A6), u * .04f, p) }; return u to c }
internal val BladeGuide = pausing(listOf(
    GuidePage("Drag to run", "Put a thumb anywhere and slide it. Your hero runs that way.", 4f) { t, _ -> val (u, c) = bladePage(); val a = t * 1.6f; val dir = Offset(cos(a), sin(a) * .7f); val hero = c + dir * (u * .7f)
        drawBladeHero(hero + Offset(0f, u * .4f), u, t * 3f, true, dir.x < 0f, t); val st = c + Offset(u * 1.4f, u * 1.0f); drawCircle(Color.White, u * .4f, st, alpha = .3f); drawCircle(Color.White, u * .18f, st + dir * (u * .25f), alpha = .8f); drawFinger(st + dir * (u * .25f), u * .7f, 1f, true) },
    GuidePage("Weapons work alone", "Blades, knives and more strike by themselves. Just keep moving.", 4f) { t, _ -> val (u, c) = bladePage(); drawBladeHero(c + Offset(0f, u * .45f), u, t * 3f, true, false, t)
        for (k in 0..3) { val a = k * 1.57f + t * .4f; val far = 1.6f - (t % 2f) * .3f; if (!(k == 0 && t % 2f > 1.5f)) drawBladeFoe(c + Offset(cos(a) * u * far, sin(a) * u * far * .7f + u * .4f), u * .6f, k % 3, t, cos(a) > 0) }
        for (b in 0..2) { val a = t * 3f + b * 2.09f; drawBladeSpinner(c + Offset(cos(a) * u * .9f, sin(a) * u * .7f), u * .4f, a * 57.3f + 90f) } },
    GuidePage("Gems make you grow", "Pick up gems. Each new level lets you choose one of three gifts.", 4f) { t, _ -> val (u, c) = bladePage(); val k = soft(t, .3f, 1.6f)
        for (i in 0..4) { val p = c + Offset(-u * 1.6f + i * u * .45f, u * .2f); if (p.x > c.x - u * 1.6f + k * u * 2f) drawBladeGem(p, u * .4f, if (i == 4) 5 else 1, t) }; drawBladeHero(c + Offset(-u * 1.6f + k * u * 2f, u * .55f), u * .9f, t * 3f, k < 1f, false, t)
        if (t > 2f) { for (i in 0..2) { drawRoundRect(Color(0xFFFFF6E9), c + Offset(u * .55f, -u * 1.45f + i * u * .62f), Size(u * 1.7f, u * .52f), CornerRadius(u * .14f)); drawBladeIcon(c + Offset(u * .85f, -u * 1.19f + i * u * .62f), u * .4f, i + 1) } } },
    GuidePage("Last until the end", "Stay alive until the clock runs out. If you fall once, you get back up.", 4f) { t, _ -> val (u, c) = bladePage(); drawRoundRect(Color(0xFF7A3E8E), c - Offset(u * .7f, u * 1.55f), Size(u * 1.4f, u * .6f), CornerRadius(u * .2f)); val sec = (30 - (t * 7).toInt()).coerceAtLeast(0)
        drawBladeIcon(c - Offset(u * .45f, u * 1.25f), u * .35f, Blade.HEART); drawRect(Color.White, c - Offset(u * .2f, u * 1.3f), Size(u * .8f * sec / 30f, u * .1f)); drawBladeHero(c + Offset(0f, u * .9f), u * 1.1f, t, false, false, t, cheer = sec == 0) }
))
