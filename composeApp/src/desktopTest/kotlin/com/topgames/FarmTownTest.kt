package com.topgames

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.*
import kotlin.test.*

class FarmTownTest {
    @Test fun artSheet() {
        sheet("farm_goods", 1900, 620) { drawRect(Color(0xFFFFF6E9)); for (g in 0..19) { drawGood(g, Offset(100f + g % 10 * 188f, 90f + g / 10 * 170f), 70f) }
            for (c in 0..5) for (s in 1..4) { } }
        sheet("farm_crops", 1900, 900) { drawRect(Color(0xFF8CCB74)); for (c in 0..5) for (s in 0..4) { val iso = Iso(110f, Offset(170f + s * 380f, 60f + c * 140f)); patch(iso.p(.05f, .05f), iso.p(.95f, .05f), iso.p(.95f, .95f), iso.p(.05f, .95f), Color(0xFF9A6238)); drawCrop(c, s, iso.p(.5f, .5f), 110f) } }
        val kinds = listOf("barn", "farmhouse") + FarmTown.Kinds.map { it.id }.filter { it != "field" }
        for (night in listOf(false, true)) sheet("farm_houses_$night", 2400, 2500) { drawRect(Color(0xFF8CCB74)); kinds.forEachIndexed { n, k -> val iso = Iso(82f, Offset(230f + n % 6 * 400f, 260f + n / 6 * 480f)); drawFarmThing(iso, k, n, night); drawFarmLife(iso, k, n, 3.3f, true) }; if (night) nightVeil() }
        sheet("farm_train", 1500, 900) { drawRect(Color(0xFF8CCB74)); val iso = Iso(90f, Offset(1000f, 60f)); drawFarmTrain(iso, 0f, 7f, listOf(0 to true, 9 to true, 3 to false), 1f, false); drawFarmTruck(iso, 3f, 3f, true); drawFarmTruck(iso, 3f, 5.5f, false) }
    }

    /** A patient but ordinary farmer: reaps, sows what is missing, makes, sends, buys what the goals ask for. Returns the minutes a level took. */
    private fun play(start: FarmState, from: Long, look: (FarmState) -> Unit = {}): Pair<FarmState, Float>? {
        var s = start; var now = from; val goods = FarmTown.Goods
        while (!FarmTown.done(s)) {
            now += 2000; s = FarmTown.tick(s, now); if (now - from > 90 * 60_000L) return null
            for (t in s.things) { FarmTown.reap(s, t.id, now)?.let { s = it }; FarmTown.collect(s, t.id)?.let { s = it } }
            // What is needed: goals first, then orders and train, then whatever those are made of.
            val need = HashMap<Int, Int>(); fun want(g: Int, n: Int) { val lack = n - ((s.barn[g] ?: 0)) + (need[g] ?: 0); need[g] = (need[g] ?: 0) + n; if (lack > 0) goods[g].from.forEach { (f, m) -> want(f, m * minOf(lack, n)) } }
            for (g in s.goals) if (FarmTown.have(s, g) < g.count && g.kind in listOf("grow", "make")) want(g.what, g.count - g.have + (s.barn[g.what] ?: 0))
            val trucks = s.goals.any { it.kind in listOf("order", "own", "land", "people") && FarmTown.have(s, it) < it.count }; val trains = s.goals.any { it.kind == "train" && FarmTown.have(s, it) < it.count }
            if (trucks) s.orders.forEach { o -> o.wants.forEach { (g, n) -> want(g, n) } }; if (trains) s.wagons.forEach { if (!it.full) want(it.good, it.count) }
            for (g in s.goals) if (g.kind == "own" && FarmTown.have(s, g) < 1) { val k = FarmTown.Kinds[g.what]; if (s.coins >= FarmTown.priceOf(s, k)) { val at = FarmTown.spot(s, k.id, 9, 12); if (at != null) s = FarmTown.build(s, k.id, at.first, at.second)!! else if (s.coins >= FarmTown.landPrice(s)) s = FarmTown.buyLand(s, (0..8).first { it !in s.land })!! } }
            if (s.goals.any { it.kind == "land" && FarmTown.have(s, it) < it.count }) FarmTown.buyLand(s, (0..8).filter { it !in s.land }.first())?.let { s = it }
            if (s.goals.any { it.kind == "people" && FarmTown.have(s, it) < it.count }) { val k = FarmTown.Kinds.filter { it.people > 0 && FarmTown.canBuild(s, it) && FarmTown.priceOf(s, it) <= s.coins }.maxByOrNull { it.people }; if (k != null) { val at = FarmTown.spot(s, k.id, 9, 16); if (at != null) s = FarmTown.build(s, k.id, at.first, at.second)!! else FarmTown.buyLand(s, (0..8).first { it !in s.land })?.let { s = it } } }
            if (trucks) s.orders.toList().forEach { o -> FarmTown.send(s, o.id)?.let { s = it } }; for (k in s.wagons.indices) if (k < s.wagons.size) FarmTown.load(s, k, now)?.let { s = it }
            for (t in s.things.toList()) if (t.kind != "field") FarmTown.recipes(t.kind).filter { it.level <= s.level && (need[it.id] ?: 0) > (s.barn[it.id] ?: 0) + s.things.sumOf { q -> q.queue.count { x -> x == it.id } } }.forEach { g -> FarmTown.make(s, t.id, g.id, now)?.let { s = it } }
            for (t in s.things.toList()) if (t.kind == "field" && t.crop < 0) { val c = goods.filter { FarmTown.canGrow(s, it.id) }.maxByOrNull { g -> (need[g.id] ?: 0) - (s.barn[g.id] ?: 0) - 2 * s.things.count { it.crop == g.id } }!!; s = FarmTown.sow(s, t.id, c.id, now)!! }
            assertTrue(s.coins >= 0 && s.barn.values.all { it > 0 }, "never less than nothing"); assertTrue(s.orders.size == 3); look(s)
            for (o in s.orders) for (g in o.wants.keys) assertTrue(goods[g].level <= s.level && (goods[g].maker == "field" || s.things.any { it.kind == goods[g].maker }), "asks only for what this town can make")
        }
        return s to (now - from) / 60_000f
    }

    @Test fun aTownGrowsThroughThirtyLevels() {
        for (seed in 1..4) { var now = 1_000_000L; var s = FarmTown.new(1, seed, now, false); val took = ArrayList<String>()
            repeat(30) { val (next, minutes) = assertNotNull(play(s, now), "level ${s.level} with seed $seed never ended: ${s.goals.map { FarmTown.words(it) + " " + FarmTown.have(s, it) }} coins ${s.coins}"); took += "${s.level}:${"%.1f".format(minutes)}"; now += (minutes * 60_000).toLong(); s = FarmTown.levelUp(next, now); assertFalse(FarmTown.done(s), "a new level has something to do") }
            println("seed $seed minutes per level ${took.joinToString(" ")}; coins ${s.coins}, people ${FarmTown.people(s)}, land ${s.land.size}") }
    }

    @Test fun workGoesOnWhileAway() {
        val t0 = 5_000_000L; var s = FarmTown.new(5, 3, t0, false); val f = s.things.first { it.kind == "field" && it.crop < 0 }; s = assertNotNull(FarmTown.sow(s, f.id, 0, t0)); assertNull(FarmTown.reap(s, f.id, t0 + 9_000)); assertNotNull(FarmTown.reap(s, f.id, t0 + 10_000))
        s = s.copy(coins = 1000, barn = mapOf(0 to 20)); val at = assertNotNull(FarmTown.spot(s, "bakery", 9, 12)); s = assertNotNull(FarmTown.build(s, "bakery", at.first, at.second)); val b = s.things.last()
        repeat(4) { s = assertNotNull(FarmTown.make(s, b.id, 9, t0)) }; assertNull(FarmTown.make(s, b.id, 9, t0), "only four places"); assertEquals(12, s.barn[0])
        val half = FarmTown.tick(s, t0 + 31_000).things.last(); assertEquals(2, half.ready.size); assertEquals(2, half.queue.size); val later = FarmTown.tick(s, t0 + 3_600_000); assertEquals(4, later.things.last().ready.size); assertEquals(4, FarmTown.collect(later, b.id)!!.barn[9])
        // A clock that was turned back does not make anybody wait longer than a full turn.
        val back = FarmTown.tick(s, t0 - 900_000_000); assertEquals(15, FarmTown.jobLeft(back.things.last(), t0 - 900_000_000))
        assertEquals(s, GameSaveJson.decodeFromString(FarmState.serializer(), GameSaveJson.encodeToString(FarmState.serializer(), s)))
    }

    @Test fun buildingKeepsToTheLand() {
        val s = FarmTown.new(4, 1, 0, false).copy(coins = 900); assertFalse(FarmTown.fits(s, "cows", 4, 7), "not over a road"); assertFalse(FarmTown.fits(s, "tree", 0, 0), "not on wild land"); assertFalse(FarmTown.fits(s, "bakery", 7, 7), "not on the barn")
        val at = FarmTown.spot(s, "cows", 9, 16)!!; val b = FarmTown.build(s, "cows", at.first, at.second)!!; assertEquals(750, b.coins); val id = b.things.last().id; assertNotNull(FarmTown.move(b, id, at.first, at.second)); assertEquals(900, FarmTown.remove(b, id)!!.coins, "the full price comes back"); assertNull(FarmTown.remove(b, 1), "the barn stays")
    }

    /** A grown town for pictures. */
    private fun grown(level: Int, ms: Long): FarmState { var s = FarmTown.new(level, 4, ms, false).copy(coins = 99_000); for (b in listOf(3, 5, 1, 8)) s = FarmTown.buyLand(s, b)!!
        for ((k, x, y) in listOf(Triple("bakery", 7, 10), Triple("coop", 9, 7), Triple("windmill", 14, 7), Triple("cows", 9, 14), Triple("dairy", 14, 10), Triple("kitchen", 17, 7), Triple("sheep", 14, 14), Triple("cottage", 0, 7), Triple("cottage", 3, 7), Triple("cottage", 0, 10), Triple("townhouse", 3, 10), Triple("townhouse", 7, 0), Triple("villa", 9, 3), Triple("school", 17, 10), Triple("shop", 9, 17), Triple("cafe", 17, 17), Triple("fountain", 17, 14), Triple("pond", 4, 12), Triple("tree", 7, 17), Triple("blossom", 7, 19), Triple("flats", 10, 0), Triple("lamp", 12, 12), Triple("lamp", 14, 17), Triple("flowers", 2, 9), Triple("flowers", 5, 9), Triple("hedge", 16, 9), Triple("bench", 16, 16), Triple("clock", 12, 9))) {
            val at = FarmTown.spot(s, k, x, y)!!; s = FarmTown.build(s.copy(level = 20), k, at.first, at.second)!!.copy(level = level) }
        s = s.copy(coins = 1240, barn = (0..17).associateWith { 4 + it * 5 % 7 }); s = s.copy(level = 20); val mill = s.things.first { it.kind == "bakery" }; s = FarmTown.make(FarmTown.make(s, mill.id, 9, ms - 20_000)!!, mill.id, 10, ms - 20_000)!!.copy(level = level); var n = 0
        return s.copy(things = s.things.map { if (it.kind == "field") { n++; it.copy(crop = n % 6, since = ms - (if (n % 3 == 0) 20_000 else 200_000)) } else it }) }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("township_farm_city")!!; val json = { s: FarmState -> GameSaveJson.encodeToString(FarmState.serializer(), s) }
        GameScreen("farm", g, false).use { s -> s.wait(900); s.shot("start"); s.drag(.34f, .565f, .60f, .575f, 600) { s.shot("reap") }; s.wait(300); s.shot("reaped") }
        for (dark in listOf(false, true)) GameScreen("farm", g, dark, level = 9, save = json(grown(9, System.currentTimeMillis()))).use { s -> s.wait(900); s.shot("town"); s.tap(.38f, .94f); s.wait(700); s.shot("orders"); s.tap(.14f, .94f); s.wait(700); s.shot("build"); s.tap(.14f, .94f); s.wait(400) }
        GameScreen("farm", g, false, 1280, 800, 1f, level = 9, save = json(grown(9, System.currentTimeMillis()))).use { it.wait(900); it.shot("desk") }
        GameScreen("farm", g, true, 2340, 1080, 2.75f, level = 9, save = json(grown(9, System.currentTimeMillis()))).use { it.wait(900); it.shot("side") }
        GameScreen("farm", g, false, 720, 1280, 2.1f, level = 9, save = json(grown(9, System.currentTimeMillis()))).use { it.wait(900); it.shot("small") }
        GameScreen("farm", g, false, endless = true).use { it.wait(900); it.shot("free") }
        GameScreen("farm", g, false, guide = true).use { for (p in 1..4) { it.wait(1500); it.shot("guide$p"); it.tap(.65f, .741f); it.wait(500) } }
    }
}
