package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.abs
import kotlin.test.*

class HillBuggyTest {
    /** A careful driver: keeps some speed, eases off over crests, levels the car in the air. */
    private fun HillDrive.bot() {
        val slope = road.slope(x + 1f); val ahead = road.slope(x + 4f + speed * .35f); val tilt = car.angle - kotlin.math.atan(slope)
        val limit = 8.5f - 5f * (ahead - slope).coerceIn(0f, 1f)
        val gas: Boolean; val brake: Boolean
        if (inAir > .05f) { val land = road.slope(x + speed * .35f); val off = car.angle + car.spin * .35f - kotlin.math.atan(land); gas = off > .12f; brake = off < -.12f }
        else { gas = (speed < limit || slope < -.2f && speed < limit + 2f) && tilt > -.7f; brake = speed > limit + 3.5f || tilt < -.9f }
        step(gas, brake)
    }

    @Test fun levelsCanBeDriven() {
        for (level in listOf(1, 2, 3, 4, 5, 7, 8, 10, 12, 13, 16, 20, 25, 30, 45)) {
            // Even without a single upgrade, in the newest car that is open.
            val s = Hill.new(level, false, Hill.openCars(level).last(), 0, 0); val d = HillDrive(s, HillGarage()); var t = 0f; var lowest = 1f
            while (!d.done && t < 600f) { d.bot(); t += Hill.STEP; lowest = minOf(lowest, d.fuel) }
            println("level $level ${Hill.Lands[s.land].name} ${d.spec.name} goal ${d.goal}: done ${d.done} in ${t.toInt()} s, falls ${d.falls}, coins ${d.coins}, lowest fuel ${(lowest * 100).toInt()}, x ${d.x.toInt()}")
            assertTrue(d.done, "level $level")
            assertEquals(Hill.goal(level), d.metres, "Finish and odometer must agree for level $level")
        }
    }

    @Test fun endlessGoesFar() {
        for (car in Hill.Cars.indices) for (land in Hill.Lands.indices) {
            val d = HillDrive(Hill.new(1, true, car, land, 77 + land), HillGarage()); var t = 0f
            while (!d.over && t < 400f) { d.bot(); t += Hill.STEP }
            println("${d.spec.name} on ${d.land.name}: ${d.metres} m in ${t.toInt()} s, coins ${d.coins}, fuel ${(d.fuel * 100).toInt()}, over ${d.over}")
        }
    }

    @Test fun theCarStandsStillOnItsWheels() {
        for (car in Hill.Cars.indices) for (x in listOf(4f, 61f, 140f)) {
            val d = HillDrive(Hill.new(6, true, car, 0, 5), HillGarage()); d.putAt(x); repeat(360) { d.step(false, false) }
            println("${d.spec.name} at $x: moved ${d.x - x}, tilt ${d.car.angle}, spring ${d.world.springs.map { it.pressed }}, gap ${d.road.height(d.rear.x) - d.rear.y - d.rear.r}")
            assertTrue(abs(d.x - x) < 8f && d.downFor < 0f, "${d.spec.name} at $x slid to ${d.x}")
        }
    }

    @Test fun savesAndGarageAddUp() {
        val s = Hill.new(9, false, 1, 0, 0).copy(x = 90f, fuel = .4f, coins = 7, taken = listOf(3, 9, -1), flag = 1, falls = 1, far = 95f)
        assertEquals(s, GameSaveJson.decodeFromString(HillState.serializer(), GameSaveJson.encodeToString(HillState.serializer(), s)))
        val d = HillDrive(s, HillGarage()); repeat(60) { d.step(false, false) }; assertTrue(d.downFor < 0f, "stands upright after carrying on"); assertTrue(abs(d.x - 90f) < 1.5f)
        var g = HillGarage(coins = 100); g = assertNotNull(Hill.buy(g, 0, 0)); assertEquals(60, g.coins); assertEquals(1, g.up(0, 0)); assertNull(Hill.buy(g, 0, 0)); assertEquals(0, g.up(1, 0))
        assertEquals(2, Hill.stars(s)); for (l in 1..200) { assertTrue(Hill.goal(l + 1) >= Hill.goal(l)) }
    }

    /** Full gas all the time may tip the car over, but a level always goes on from the last flag. */
    @Test fun aWildDriverIsNeverStuck() {
        for (level in listOf(2, 6, 14, 22)) { val d = HillDrive(Hill.new(level, false, 0, 0, 0), HillGarage()); var t = 0f; while (!d.done && t < 900f) { d.step(true, false); t += Hill.STEP }; println("full gas, level $level: done ${d.done} after ${t.toInt()} s with ${d.falls} falls, at ${d.x.toInt()}"); assertFalse(d.over) }
    }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("hill_climb_buggy")!!; val purse = GameSaveJson.encodeToString(HillGarage.serializer(), HillGarage(coins = 260, ups = mapOf(0 to listOf(3, 1, 2, 0))))
        fun GameScreen.gas(ms: Int) { press(.8f, .6f); wait(ms); release(.8f, .6f); wait(32) }
        GameScreen("hill", g, false).use { s -> s.shot("start"); s.gas(2600); s.shot("drive"); s.press(.8f, .6f); s.wait(1500); s.shot("fast"); s.release(.8f, .6f); s.wait(200)
            LocalVaultStorage().saveSlot("hill_climb_buggy__garage", purse) }
        GameScreen("hill", g, true, level = 4).use { s -> s.gas(3200); s.shot("drive") }
        for ((i, level) in listOf(4, 7, 11, 15).withIndex()) GameScreen("hill$level", g, false, level = level, save = GameSaveJson.encodeToString(HillState.serializer(), Hill.new(level, false, i + 1, 0, 0).copy(x = 70f + 20 * i))).use { s -> s.gas(1800 + 300 * i); s.press(.8f, .6f); s.wait(300); s.shot("drive"); s.release(.8f, .6f) }
        GameScreen("hill", g, false, 1280, 800, 1f, endless = true, level = 12).use { s -> s.press(.8f, .6f); s.wait(2500); s.shot("desk"); s.release(.8f, .6f); s.tap(.07f, .56f); s.wait(500); s.shot("deskgarage") }
        GameScreen("hill", g, true, 2340, 1080, 2.75f, level = 5).use { s -> s.press(.8f, .6f); s.wait(2500); s.shot("side"); s.release(.8f, .6f) }
        GameScreen("hill", g, false, 720, 1280, 2.1f, level = 2).use { s -> s.gas(2000); s.shot("small"); s.tap(.18f, .95f); s.wait(500); s.shot("smallgarage") }
        GameScreen("hill", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1500); s.shot("guide$i") } }
    }
}
