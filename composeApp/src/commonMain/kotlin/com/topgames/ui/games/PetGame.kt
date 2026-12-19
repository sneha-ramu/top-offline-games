package com.topgames.ui.games

import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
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
import com.topgames.core.currentEpochMillis
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

@Composable
internal fun PetGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { PetScreen(game, state, store, endless) }
}

/** Where the pet stands and how big it is, for a room of [size]. */
internal class PetView(val size: Size) { val floor = .62f; val s = minOf(size.width * .52f, size.height * .50f); val feet = Offset(size.width / 2, size.height * (floor + .26f).coerceAtMost(.93f)) }

private val PetTaskWords = mapOf(Pet.FEED to "Feed", Pet.WASH to "Bath", Pet.GAMES to "Play a game", Pet.SLEEP to "A good sleep", Pet.TICKLE to "Tickle", Pet.CATCH to "Catch", Pet.BUBBLES to "Bubbles", Pet.HAPPY to "All needs green", Pet.HAT to "Try on a hat", Pet.FLIES to "Butterflies")
private fun petTask(t: PetTask) = when (t.kind) { Pet.CATCH, Pet.BUBBLES -> "${PetTaskWords[t.kind]} ${t.need} points"; Pet.SLEEP, Pet.HAPPY, Pet.HAT -> PetTaskWords[t.kind]!!; else -> if (t.need > 1) "${PetTaskWords[t.kind]} ${minOf(t.have, t.need)} of ${t.need}" else PetTaskWords[t.kind]!! }

@Composable
private fun PetScreen(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val kept = rememberKeepsake(store, game.id, session)
    val s = remember(session) { val now = currentEpochMillis(); val p = kept.read()?.let { decodeSavedGame(it, PetState.serializer()) } ?: Pet.new(Random.nextInt(1, 1_000_000), now)
        Pet.wake(p, now); if (p.endless != endless || (!endless && p.level != level)) Pet.plan(p, level, endless); if (!Pet.roomOpen(p, p.room)) p.room = Pet.KITCHEN; p }
    var calm by remember(session) { mutableStateOf(Pet.copy(s)) }; var finished by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var wardrobe by remember(session) { mutableStateOf(false) }; var sponge by remember(session) { mutableStateOf<Offset?>(null) }
    fun keep() { calm = Pet.copy(s); kept.put(GameSaveJson.encodeToString(PetState.serializer(), s)) }
    val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }; val clock = rememberWorldClock(session); val night = Look.dark
    val feel = remember(session) { PetFeel() }; var room by remember { mutableStateOf(Size(1f, 1f)) }
    fun rarely(what: String, gap: Float, act: () -> Unit) { if (clock.time - (feel.last[what] ?: -9f) >= gap) { feel.last[what] = clock.time; act() } }
    fun tell(e: String) { val v = PetView(room); val head = v.feet - Offset(0f, v.s * .9f); when {
        e == "munch" -> { store.playClip("pet_munch.wav", (0..3).random(), .5f); feel.crumbs = clock.time; sparks.burst(v.feet - Offset(0f, v.s * .52f), Color(0xFFFFD9A8), v.s * .12f, 6) }
        e == "full" -> { sparks.say("I'm full! Let's play first", head, Look.Ink); store.playClip("pet_boop.wav", -3) }
        e == "poor" -> { store.playEffect(FoleyEffect.SUGAR_NO); store.showToast("Not enough coins yet. Play a game or catch butterflies.") }
        e == "giggle" -> { store.playClip("pet_squeak.wav", (0..5).random(), .45f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); feel.giggle = clock.time; for (k in 0..1) sparks.fly(head, head + Offset((Random.nextFloat() - .5f) * v.s * .8f, -v.s * .4f), .8f, k * .1f, .2f) { q, a -> petHeart(q, v.s * .06f * (1f - a * .5f), 1f - a) } }
        e == "snore" -> { sparks.say("Shh, sleeping", head, Look.Ink) }
        e == "soapy" -> { store.playClip("pet_happy.wav", -2, .35f); cheer = "All soapy! Rinse"; feel.cheerAt = clock.time }
        e == "rinse" -> { store.playClip("pet_scrub.wav", 3, .5f); store.playClip("pet_happy.wav", gain = .4f); feel.rinse = clock.time; haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
        e == "sleep" -> { store.playClip("pet_snore.wav", gain = .5f) }
        e == "awake" -> { store.playClip("pet_happy.wav", 2, .35f) }
        e == "notsleepy" -> sparks.say("Not sleepy!", head, Look.Ink)
        e == "tired" -> sparks.say("Too sleepy to play", head, Look.Ink)
        e == "fly" -> { store.playClip("coins_in.wav", gain = .45f); store.playClip("pet_squeak.wav", 4, .3f) }
        e == "hat" -> { store.playClip("coins_in.wav"); store.playEffect(FoleyEffect.SUGAR_SPECIAL); feel.giggle = clock.time; sparks.burst(head - Offset(0f, v.s * .2f), Color(0xFFFFE27A), v.s * .3f, 14) }
        e == "wear" -> store.playClip("pet_boop.wav", 2)
        e == "task" -> { store.playClip("pet_happy.wav", gain = .5f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); cheer = "Goal done!"; feel.cheerAt = clock.time; sparks.burst(head, Color(0xFFFFE27A), v.s * .4f, 12) }
        e == "friend" -> { cheer = "Best friends! +5 coins"; feel.cheerAt = clock.time; store.playClip("pet_happy.wav", 3, .5f) }
        e == "missed" -> { cheer = "I missed you!"; feel.cheerAt = clock.time; feel.giggle = clock.time }
        e == "start" -> store.playClip("pet_boop.wav", 4)
        e == "catch" || e == "pop" -> rarely("pop", .05f) { store.playClip(if (e == "pop") "blade_pop.wav" else "blade_gem.wav", (0..6).random(), .32f) }
        e == "gold" -> { store.playClip("blade_gem.wav", 9, .4f); store.playClip("coins_in.wav", gain = .3f) }
        e == "yuck" -> { store.playClip("pet_boop.wav", -6, .4f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        e.startsWith("end:") -> { val (score, coins) = e.removePrefix("end:").split(":").map { it.toInt() }; cheer = "$score points! +$coins coins"; feel.cheerAt = clock.time; store.playClip("coins_in.wav"); store.playClip("pet_happy.wav", gain = .45f) }
    } }

    WorldLoop(clock, running = !finished) { dt ->
        val playing = s.play != null; Pet.step(s, dt, currentEpochMillis()); val ev = s.events.toList(); s.events.clear(); for (e in ev) tell(e)
        if (cheer != null && clock.time - feel.cheerAt > 1.8f && !finished) cheer = null
        if (s.asleep) rarely("snore", 3.2f) { store.playClip("pet_snore.wav", gain = .25f) }
        if (ev.isNotEmpty() || playing || (calm.hunger >= 96f && s.hunger < 96f)) calm = Pet.copy(s)
        rarely("keep", 4f) { keep(); if (endless) store.updateVaultBestScore(game, s.love) }
        if (!finished && Pet.done(s)) {
            finished = true
            s.coins += 10
            keep()
            cheer = null
            store.recordVaultWin(game, 100 + s.love, "Happy pet!", Pet.stars(s))
        }
    }
    DisposableEffect(session) { onDispose { kept.put(GameSaveJson.encodeToString(PetState.serializer(), s)) } }

    fun act(ok: Boolean) { if (ok) { store.playTap(); keep() } }
    WorldTable(side = 300.dp,
        top = { m, _ -> Surface(m, shape = RoundedCornerShape(24.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 8.dp) { Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.clip(RoundedCornerShape(18.dp)).background(Look.Plum).padding(start = 6.dp, end = 10.dp, top = 6.dp, bottom = 6.dp).semantics(mergeDescendants = true) { contentDescription = "${calm.coins} coins" }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { Canvas(Modifier.size(24.dp)) { drawCoin(center, size.width * .42f) }; Text("${calm.coins}", color = Color.White, fontSize = 19.sp, lineHeight = 22.sp, fontWeight = FontWeight.Black, maxLines = 1) }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceEvenly) { for ((k, v) in listOf(calm.hunger, calm.clean, calm.joy, calm.rest).withIndex()) PetNeed(k, v) }
            LookIcon(Icons.Rounded.Pause, "Pause", plain = true) { store.playTap(); clock.paused = true }
        } } },
        tools = { m, wide -> fun roomTile(r: Int, icon: androidx.compose.ui.graphics.vector.ImageVector, label: String): @Composable (Modifier) -> Unit = { mod -> ToolTile(mod, icon, label, active = calm.room == r, ready = Pet.roomOpen(calm, r) && calm.play == null) { if (Pet.go(s, r)) { store.playClip("pet_boop.wav", r); wardrobe = false; keep() } else if (!Pet.roomOpen(s, r)) store.showToast("The garden opens at level 4") } }
            ToolGrid(m, wide, roomTile(Pet.KITCHEN, Icons.Rounded.Restaurant, "Food"), roomTile(Pet.BATH, Icons.Rounded.Bathtub, "Bath"), roomTile(Pet.PLAYROOM, Icons.Rounded.SportsEsports, "Play"), roomTile(Pet.BEDROOM, Icons.Rounded.Bedtime, "Bed"), roomTile(Pet.GARDEN, Icons.Rounded.LocalFlorist, "Garden"), { EndlessTool(it, store, game.id, endless, !state.dailyModeActive && !finished) }) }
    ) { _ ->
        val p = calm.play
        Canvas(Modifier.fillMaxSize().semantics { contentDescription = if (p != null) "Mini-game. ${p.score} points." else "Your pet in the ${Pet.RoomNames[calm.room].lowercase()}. Tap to tickle." }
            .pointerInput(session) { awaitEachGesture { val d = awaitFirstDown(); d.consume(); val v = PetView(room); var last = d.position; var far = 0f; val onPet = (d.position - (v.feet - Offset(0f, v.s * .5f))).let { abs(it.x) < v.s * .42f && abs(it.y) < v.s * .55f }
                val play = s.play
                if (play != null) { if (play.kind == Pet.BUBBLES) { Pet.pop(s, d.position.x / size.width, d.position.y / size.height) } else Pet.move(s, d.position.x / size.width) }
                else if (s.room == Pet.GARDEN) { val i = s.flies.indices.minByOrNull { (petFlyAt(s.flies[it], it, clock.time, room) - d.position).getDistance() }; if (i != null && (petFlyAt(s.flies[i], i, clock.time, room) - d.position).getDistance() < v.s * .25f) { val at = petFlyAt(s.flies[i], i, clock.time, room); if (Pet.catchFly(s, i)) { sparks.burst(at, Color(0xFFFFE27A), v.s * .2f, 8); sparks.say("+1", at, Color(0xFFFFE27A)); keep() } } }
                if (s.room == Pet.BATH && s.play == null) sponge = d.position
                while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == d.id } ?: break; c.consume(); val step = (c.position - last).getDistance(); far += step
                    if (s.play?.kind == Pet.CATCH) Pet.move(s, c.position.x / size.width)
                    else if (s.room == Pet.BATH && s.play == null) { sponge = c.position; val near = (c.position - (v.feet - Offset(0f, v.s * .5f))).let { abs(it.x) < v.s * .5f && abs(it.y) < v.s * .6f }; if (near && Pet.scrub(s, step / v.s)) { rarely("scrub", .35f) { store.playClip("pet_scrub.wav", (0..4).random(), .32f) }; if (Random.nextFloat() < .3f) sparks.burst(c.position, Color.White, v.s * .08f, 2); calm = Pet.copy(s); for (ev in s.events.toList()) tell(ev); s.events.clear() } }
                    last = c.position; if (!c.pressed) break }
                sponge = null; if (s.play == null && far < 30f * density && onPet && s.room != Pet.BATH) { if (Pet.tickle(s)) keep(); for (ev in s.events.toList()) tell(ev); s.events.clear(); calm = Pet.copy(s) } } }
        ) { clock.frame; room = size; val v = PetView(size); val t = clock.time
            if (p != null) drawPetPlay(v, s, t, night) else drawPetHome(v, s, t, night, feel, sponge) }
        SparkLayer(sparks, Modifier.fillMaxSize()); Box(Modifier.align(Alignment.Center).padding(bottom = 120.dp)) { Cheer(cheer) }
        // Goals for this level, or the friendship count when caring for ever.
        if (p == null) Surface(Modifier.align(Alignment.TopStart).padding(10.dp).widthIn(max = 250.dp), shape = RoundedCornerShape(18.dp), color = Look.Cream.copy(alpha = .94f), contentColor = Look.Ink, shadowElevation = 6.dp) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (endless) { Text("Friendship ${calm.days + 1}", fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Black); GoalBar((calm.love % 100) / 100f, Modifier.width(150.dp)) }
                else { Text("Level $level goals", fontSize = 13.sp, lineHeight = 16.sp, color = Look.InkSoft, fontWeight = FontWeight.Bold)
                    for (k in calm.tasks) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { val ok = k.have >= k.need; Icon(if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null, Modifier.size(18.dp), tint = if (ok) Color(0xFF3FA65A) else Look.InkSoft); Text(petTask(k), fontSize = 14.sp, lineHeight = 17.sp, fontWeight = if (ok) FontWeight.Normal else FontWeight.Bold, color = if (ok) Look.InkSoft else Look.Ink) } } } }
        if (p == null) Surface(onClick = { store.playTap(); wardrobe = !wardrobe }, modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).size(52.dp).semantics { contentDescription = "Hats" }, shape = CircleShape, color = if (wardrobe) Look.Plum else Look.Cream, shadowElevation = 6.dp) { Canvas(Modifier.fillMaxSize()) { drawPetHat(Offset(size.width / 2, size.height * .72f), size.width * .62f, 3) } }
        // What can be done in this room.
        if (p == null && !wardrobe) Box(Modifier.align(Alignment.BottomCenter).padding(10.dp)) { when (calm.room) {
            Pet.KITCHEN -> if (Pet.canFetch(calm)) {
                PetButton(Icons.Rounded.SportsBaseball, "Full? Play fetch") {
                    if (Pet.fetch(s)) {
                        feel.fetch = clock.time
                        feel.giggle = clock.time
                        act(true)
                    }
                }
            } else Surface(shape = RoundedCornerShape(22.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 8.dp) { Row(Modifier.padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) { for (f in Pet.Foods.indices) Surface(onClick = { act(Pet.feed(s, f)) }, modifier = Modifier.width(60.dp).semantics { contentDescription = "${Pet.Foods[f]}, ${if (Pet.FoodCost[f] == 0) "free" else "${Pet.FoodCost[f]} coins"}" }, shape = RoundedCornerShape(16.dp), color = Look.CreamDeep) {
                Column(Modifier.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) { Canvas(Modifier.size(44.dp)) { drawPetFood(center, size.width * .8f, f) }; Text(if (Pet.FoodCost[f] == 0) "Free" else "${Pet.FoodCost[f]}", fontSize = 14.sp, lineHeight = 16.sp, fontWeight = FontWeight.Black, color = if (calm.coins >= Pet.FoodCost[f]) Look.Ink else Look.InkSoft) } } } }
            Pet.BATH -> if (calm.soap >= 100f) PetButton(Icons.Rounded.Shower, "Rinse off") { act(Pet.rinse(s)) } else WorldHint(if (calm.soap > 0f) "Keep rubbing · ${calm.soap.toInt()}%" else "Rub your pet with the sponge")
            Pet.PLAYROOM -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { PetButton(Icons.Rounded.Restaurant, "Catch") { act(Pet.start(s, Pet.CATCH)) }; PetButton(Icons.Rounded.BubbleChart, "Bubbles") { act(Pet.start(s, Pet.BUBBLES)) } }
            Pet.BEDROOM -> PetButton(if (calm.asleep) Icons.Rounded.WbSunny else Icons.Rounded.Bedtime, if (calm.asleep) "Wake up" else "Lights off") { act(Pet.bed(s)) }
            else -> WorldHint("Tap the butterflies for coins") } }
        if (wardrobe && p == null) Surface(Modifier.align(Alignment.BottomCenter).padding(10.dp).widthIn(max = 460.dp), shape = RoundedCornerShape(24.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 10.dp) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { Text("Hats", Modifier.padding(start = 6.dp), fontSize = 16.sp, fontWeight = FontWeight.Black)
                for (row in Pet.HatNames.indices.chunked(4)) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { for (h in row) { val own = h in calm.hats; val open = Pet.hatOpen(calm, h)
                    Surface(onClick = { if (open) act(Pet.buy(s, h)) else store.showToast("Opens at level ${h + 2}") }, modifier = Modifier.weight(1f).semantics { contentDescription = "${Pet.HatNames[h]}, ${if (own) "yours" else if (open) "${Pet.HatCost[h]} coins" else "opens at level ${h + 2}"}" }, shape = RoundedCornerShape(16.dp), color = if (calm.hat == h) Look.Plum else Look.CreamDeep) {
                        Column(Modifier.padding(vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) { Canvas(Modifier.size(46.dp)) { drawPetHat(Offset(size.width / 2, size.height * .78f), size.width * .8f, h); if (!open) drawRect(Look.CreamDeep.copy(alpha = .6f)) }
                            Text(if (own) (if (calm.hat == h) "On" else "Wear") else if (open) "${Pet.HatCost[h]}" else "Level ${h + 2}", fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.Black, color = if (calm.hat == h) Color.White else if (open) Look.Ink else Look.InkSoft, maxLines = 1) } } } } } }
        if (p != null) Surface(Modifier.align(Alignment.TopCenter).padding(10.dp), shape = CircleShape, color = Look.Cream, contentColor = Look.Ink, shadowElevation = 6.dp) { Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("${p.score} points", fontSize = 18.sp, fontWeight = FontWeight.Black); GoalBar(1f - p.time / Pet.GAME_TIME, Modifier.width(110.dp)) } }
        if (p != null && p.time < 2f) WorldHint(if (p.kind == Pet.CATCH) "Slide to catch the falling treats, not the boots" else "Pop the bubbles. Gold ones are worth three", Modifier.align(Alignment.Center))
        WorldPauseCard(clock)
    }
}

@Composable
private fun PetButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) = Surface(onClick = onClick, shape = CircleShape, color = Look.Plum, contentColor = Color.White, shadowElevation = 8.dp, modifier = Modifier.heightIn(min = 52.dp)) {
    Row(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Icon(icon, null, Modifier.size(24.dp)); Text(label, fontSize = 17.sp, lineHeight = 20.sp, fontWeight = FontWeight.Black, maxLines = 1) } }

private val PetNeedNames = listOf("Food", "Clean", "Fun", "Rest")
@Composable
private fun PetNeed(kind: Int, v: Float) = Box(Modifier.size(40.dp).semantics { contentDescription = "${PetNeedNames[kind]} ${v.toInt()} of 100" }) { Canvas(Modifier.fillMaxSize()) { val c = center; val r = size.width * .42f; val col = if (v >= 60f) Color(0xFF4FB86A) else if (v >= 35f) Color(0xFFF2A93B) else Color(0xFFE0455A)
    drawCircle(Look.CreamDeep, r, c); drawArc(col, -90f, 360f * (v / 100f).coerceIn(.02f, 1f), false, c - Offset(r, r), Size(r * 2, r * 2), style = Stroke(size.width * .1f, cap = StrokeCap.Round))
    when (kind) { 0 -> drawPetFood(c + Offset(0f, r * .1f), r * 1.15f, 0); 1 -> drawPetBubble(c, r * .5f, false, -1f); 2 -> star(c, r * .55f, Color(0xFFFFC94A)); else -> { drawCircle(Color(0xFF7A6AC8), r * .45f, c); drawCircle(Look.CreamDeep, r * .38f, c + Offset(r * .2f, -r * .15f)) } } } }

private fun DrawScope.petHeart(c: Offset, s: Float, a: Float) { val p = Path().apply { moveTo(c.x, c.y + s); cubicTo(c.x - s * 1.4f, c.y, c.x - s * .8f, c.y - s * 1.2f, c.x, c.y - s * .45f); cubicTo(c.x + s * .8f, c.y - s * 1.2f, c.x + s * 1.4f, c.y, c.x, c.y + s); close() }; drawPath(p, Color(0xFFFF5A8A), alpha = a.coerceIn(0f, 1f)) }
/** Where butterfly [i] (seed [k]) flutters. */
internal fun petFlyAt(k: Float, i: Int, t: Float, size: Size) = Offset(size.width * (.15f + .7f * ((k + .5f * sin(t * .23f + i * 2f) + 1f) % 1f)), size.height * (.22f + .25f * k + .06f * sin(t * 1.3f + i)))

internal class PetFeel { val last = HashMap<String, Float>(); var cheerAt = -9f; var giggle = -9f; var crumbs = -9f; var fetch = -9f; var rinse = -9f }

private fun DrawScope.drawPetHome(v: PetView, s: PetState, t: Float, night: Boolean, feel: PetFeel, sponge: Offset?) {
    drawPetRoom(s.room, v.floor, night, s.asleep && s.room == Pet.BEDROOM)
    if (s.room == Pet.GARDEN) for ((i, k) in s.flies.withIndex()) drawPetFly(petFlyAt(k, i, t, size), v.s * .16f, t + i, i)
    val look = sponge?.let { val d = it - (v.feet - Offset(0f, v.s * .8f)); d / (d.getDistance() + 1f) } ?: Offset(sin(t * .3f) * .4f, 0f)
    val l = PetLook(Pet.mood(s), s.clean, s.asleep, s.munch > 0f, t - feel.giggle < .9f, s.soap, s.hat, look, false, s.hunger < 40f, s.rest < 30f)
    val feet = if (s.room == Pet.BEDROOM && s.asleep) v.feet + Offset(-size.width * .16f, -v.s * .2f) else v.feet
    val chase = if (s.room == Pet.KITCHEN) ((t - feel.fetch) / .9f).coerceIn(0f, 1f) else 1f
    val arc = 4f * chase * (1f - chase)
    val hop = Offset(v.s * .16f * arc, -v.s * .13f * arc)
    drawPet(feet + hop, if (s.room == Pet.BEDROOM && s.asleep) v.s * .8f else v.s, t, l)
    if (chase < 1f) {
        val ball = feet + Offset(v.s * (.32f + .30f * arc), -v.s * (.26f + .68f * arc))
        drawCircle(Color(0xFFC84430), v.s * .085f, ball)
        drawCircle(Color(0xFFFFAF36), v.s * .073f, ball - Offset(0f, v.s * .008f))
        drawCircle(Color.White, v.s * .021f, ball - Offset(v.s * .03f, v.s * .039f))
    }
    // Shower water running after a rinse.
    val r = t - feel.rinse; if (r in 0f..1.2f) { val top = v.feet - Offset(0f, v.s * 1.5f); for (k in 0..24) { val x = top.x + ((k * 37) % 21 - 10) * v.s * .03f; val y = top.y + ((r * 3f + k * .13f) % 1f) * v.s * 1.4f; drawLine(Color(0xFF9AD8FF), Offset(x, y), Offset(x, y + v.s * .08f), v.s * .015f, StrokeCap.Round, alpha = 1f - r / 1.2f) } }
    if (sponge != null) { drawRoundRect(Color(0xFFFFE27A), sponge - Offset(v.s * .13f, v.s * .09f), Size(v.s * .26f, v.s * .18f), CornerRadius(v.s * .05f)); for (k in 0..4) drawCircle(Color(0xFFE8B84A), v.s * .015f, sponge + Offset(-v.s * .08f + k * v.s * .04f, (k % 2) * v.s * .04f - v.s * .02f)) }
    if (night && !(s.asleep && s.room == Pet.BEDROOM)) lampGlow(v.feet - Offset(0f, v.s * .6f), v.s * .9f, .2f)
}

private fun DrawScope.drawPetPlay(v: PetView, s: PetState, t: Float, night: Boolean) { val p = s.play ?: return; val w = size.width; val h = size.height; val u = minOf(w, h)
    if (p.kind == Pet.CATCH) { drawPetRoom(Pet.GARDEN, .80f, night, false); val ps = minOf(u * .28f, h * .2f)
        for (q in p.things) { val c = Offset(q.x * w, q.y * h); if (q.gone >= 0f) { if (q.y < .95f) { val k = q.gone / .5f; drawCircle(Color.White, ps * .25f * (1f + k), c, alpha = (1f - k) * .5f) }; continue }; drawPetFood(c, ps * .5f, if (q.kind == 1) 10 else if (q.kind == 2) 11 else (q.v * 100).toInt() % 5) }
        drawPet(Offset(p.at * w, h * .97f), ps, t, PetLook(mood = 90f, look = Offset(0f, -1f))) }
    else { drawRect(Brush.verticalGradient(listOf(Color(0xFFBFE8FF), Color(0xFFFFE9F4)))); for (k in 0..5) puffyCloud(Offset(w * ((k * 0.37f) % 1f), h * (.15f + k * .13f)), u * .08f, .5f)
        for (q in p.things) drawPetBubble(Offset(q.x * w, q.y * h), u * (if (q.kind == 1) .1f else .075f), q.kind == 1, q.gone)
        drawPet(Offset(w / 2, h * .98f), minOf(u * .3f, h * .22f), t, PetLook(mood = 90f, look = Offset(0f, -1f), cheer = p.score > 0 && (t % 3f) < .4f)) } }

// ==================== COVER AND GUIDE ====================

internal fun DrawScope.drawPetCover(@Suppress("UNUSED_PARAMETER") ink: TextMeasurer) {
    val z = minOf(size.width, size.height) * .86f; val c = Offset(size.width / 2, size.height / 2)
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFE0F0), Color(0xFFFFB8D8)), c, z * .5f), z * .46f, c); for (k in 0..5) { val a = k * 1.05f; petHeart(c + Offset(cos(a) * z * .38f, sin(a) * z * .34f), z * .035f, .8f) }
    drawPet(c + Offset(0f, z * .38f), z * .72f, .3f, PetLook(mood = 95f, hat = 3, giggle = true)); drawPetFood(c + Offset(z * .3f, z * .25f), z * .16f, 0)
}

private fun DrawScope.petPageRoom(room: Int, u: Float, c: Offset, body: DrawScope.() -> Unit) { val tl = c - Offset(u * 1.7f, u * 1.6f); drawRoundRect(Color(0xFFFFF6E9), tl - Offset(u * .06f, u * .06f), Size(u * 3.52f, u * 3.32f), CornerRadius(u * .3f))
    clipRect(tl.x, tl.y, tl.x + u * 3.4f, tl.y + u * 3.2f) { translate(tl.x, tl.y) { drawPetRoomSized(room, Size(u * 3.4f, u * 3.2f)) } }; body() }
private fun DrawScope.drawPetRoomSized(room: Int, sz: Size) { val outer = this; val box = androidx.compose.ui.graphics.drawscope.CanvasDrawScope();
    // The room is drawn for the whole canvas, so scale it to the little card.
    scale(sz.width / outer.size.width, sz.height / outer.size.height, Offset.Zero) { drawPetRoom(room, .62f, false, false) } }
internal val PetGuide = pausing(listOf(
    GuidePage("Look after your pet", "Keep the four rings green: food, clean, fun and rest. They go down slowly, even while you are away.", 4f) { t, _ -> val u = minOf(size.width / 3.6f, size.height / 3.6f); val c = Offset(size.width / 2, size.height / 2)
        petPageRoom(Pet.KITCHEN, u, c) { drawPet(c + Offset(0f, u * 1.45f), u * 1.9f, t, PetLook(mood = 85f, giggle = (t % 2f) < .6f)); for (k in 0..3) { val p = c + Offset(-u * 1.2f + k * u * .8f, -u * 1.25f); drawCircle(Color.White, u * .26f, p); drawArc(Color(0xFF4FB86A), -90f, 360f * (.9f - k * .12f - (t / 40f)), false, p - Offset(u * .22f, u * .22f), Size(u * .44f, u * .44f), style = Stroke(u * .06f, cap = StrokeCap.Round)) } } },
    GuidePage("Feed, wash and tickle", "Choose a food in the kitchen. In the bath, rub with the sponge, then rinse. Tap your pet to tickle it.", 4f) { t, _ -> val u = minOf(size.width / 3.6f, size.height / 3.6f); val c = Offset(size.width / 2, size.height / 2)
        petPageRoom(Pet.BATH, u, c) { val soap = ((t - .5f) / 2.2f * 100f).coerceIn(0f, 100f); drawPet(c + Offset(0f, u * 1.45f), u * 1.9f, t, PetLook(mood = 80f, soap = if (t > 3.2f) 0f else soap, clean = if (t > 3.2f) 100f else 40f, giggle = t > 3.2f)); val sp = c + Offset(sin(t * 6f) * u * .5f, -u * .1f + cos(t * 4f) * u * .3f); if (t < 2.8f) { drawRoundRect(Color(0xFFFFE27A), sp - Offset(u * .25f, u * .17f), Size(u * .5f, u * .34f), CornerRadius(u * .08f)); drawFinger(sp + Offset(u * .1f, u * .1f), u * .7f, 1f, true) } } },
    GuidePage("Play to earn coins", "In the play room, play Catch or Bubbles. Coins buy treats and hats.", 4f) { t, _ -> val u = minOf(size.width / 3.6f, size.height / 3.6f); val c = Offset(size.width / 2, size.height / 2)
        petPageRoom(Pet.PLAYROOM, u, c) { val x = sin(t * 1.5f) * u; for (k in 0..2) { val y = ((t * .5f + k * .33f) % 1f); drawPetFood(c + Offset(-u + k * u, -u * 1.5f + y * u * 2.6f), u * .4f, k) }; drawPet(c + Offset(x, u * 1.5f), u * 1.1f, t, PetLook(mood = 95f)); drawCoin(c + Offset(u * 1.3f, -u * 1.2f), u * .2f) } },
    GuidePage("Goals and bedtime", "Each level asks for a few kind things. When your pet is sleepy, turn the lights off.", 4f) { t, _ -> val u = minOf(size.width / 3.6f, size.height / 3.6f); val c = Offset(size.width / 2, size.height / 2)
        petPageRoom(Pet.BEDROOM, u, c) { drawPet(c + Offset(0f, u * 1.45f), u * 1.9f, t, PetLook(asleep = t > 1.2f, mood = 80f)); if (t > 1.2f) drawRect(Color(0xFF2A2A6A).copy(alpha = .25f), c - Offset(u * 1.7f, u * 1.6f), Size(u * 3.4f, u * 3.2f)) } }
))
