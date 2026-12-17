package com.topgames

import androidx.compose.ui.unit.Density
import com.topgames.core.*
import com.topgames.core.games.CarWash
import com.topgames.core.games.CarWashState
import com.topgames.ui.GameSaveJson
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.random.Random
import kotlin.test.*

class CarWashTest {
    private val game get() = GameCatalog500.byId("penalty_kick")!!.copy(id = "kids_car_wash", title = "Car Wash", subtitle = "Soap, scrub, rinse and shine")

    /** Rubs one tool all over, a few cells at a time, like a finger would. */
    private fun rub(s0: CarWashState, tool: Int, r: Random): CarWashState {
        var s = s0; val body = CarWash.body(s.vehicle)
        repeat(40) { val c = body[r.nextInt(body.size)]; s = CarWash.use(s, tool, listOf(c, c + 1, c - 1, c + CarWash.COLS, c - CarWash.COLS).filter { it in 0 until CarWash.CELLS }, 22) }
        repeat(3) { s = CarWash.use(s, tool, body, 22) }
        return s
    }

    @Test fun everyVehicleWashesCleanInAnyOrder() {
        for (level in 1..24) for (seed in 1..6) {
            var s = CarWash.new(level, false, seed); val r = Random(seed)
            assertTrue(s.isUsable); assertEquals(CarWash.vehicleFor(level), s.vehicle); assertEquals(CarWash.SOAP, CarWash.step(s))
            assertTrue(CarWash.body(s.vehicle).count { s.mud[it] > 10 } >= 4, "there is mud to wash")
            // Polish does nothing on muddy spots (clean spots may already shine a little), and nothing breaks.
            val muddy = CarWash.body(s.vehicle).filter { s.mud[it] > 10 }; val polished = CarWash.use(s, CarWash.POLISH, CarWash.body(s.vehicle))
            assertEquals(muddy.map { s.shine[it] }, muddy.map { polished.shine[it] }); assertTrue(polished.isUsable)
            var guard = 0
            while (s.stage == 0) { val step = CarWash.step(s); s = rub(s, if (seed % 3 == 0) r.nextInt(CarWash.TOOLS) else step, r); assertTrue(s.isUsable); assertTrue(++guard < 400, "level $level seed $seed stuck at ${CarWash.step(s)}") }
            assertEquals(5, CarWash.step(s)); assertEquals(1f, CarWash.progress(s))
            assertSame(s, CarWash.use(s, CarWash.SOAP, CarWash.body(s.vehicle)), "the tools rest once it shines")
            s = CarWash.stick(s, 3, .5f, .5f); s = CarWash.stick(s, 9, .5f, .5f); assertEquals(1, s.stickers.size, "only real stickers")
            s = CarWash.moveSticker(s, 0, 2f, -1f); assertEquals(1f, s.stickers[0].x); assertEquals(0f, s.stickers[0].y)
            s = CarWash.drive(s, 5); assertTrue(CarWash.won(s)); assertEquals(6, CarWash.step(s))
        }
        assertTrue(CarWash.muddy(1) < CarWash.muddy(8), "later vehicles are muddier")
    }

    @Test fun endlessAndSave() {
        var s = CarWash.new(1, true, 9); val r = Random(3)
        repeat(12) { k ->
            while (s.stage == 0) s = rub(s, CarWash.step(s), r)
            s = CarWash.drive(CarWash.stick(s, k % 8, .4f, .6f), 100 + k); assertFalse(CarWash.won(s)); assertEquals(0, s.stage); assertEquals(k + 1, s.washed); assertTrue(s.stickers.isEmpty())
        }
        s = rub(s, CarWash.SOAP, r)
        val back = GameSaveJson.decodeFromString(CarWashState.serializer(), GameSaveJson.encodeToString(CarWashState.serializer(), s)); assertEquals(s, back)
        assertFalse(s.copy(mud = listOf(1, 2)).isUsable); assertFalse(s.copy(vehicle = 9).isUsable)
        assertNotNull(CarWash.hint(s))
    }

    @Test fun playOnScreen() {
        val tools = listOf(.143f, .321f, .5f, .679f, .857f); val toolY = .757f
        fun wash(s: GameScreen, tool: Int, passes: Int, name: String? = null) {
            s.tap(tools[tool], toolY); s.wait(200)
            for (k in 0 until passes) { val y = .43f + .04f * (k % 5); s.drag(.12f, y, .88f, y, 480, hold = if (k == 1 && name != null) ({ s.shot(name) }) else null); s.wait(60) }
            s.wait(700)
        }
        GameScreen("cw", game, false).use { s -> s.wait(500); s.shot("enter"); s.wait(1500); s.shot("start")
            wash(s, 0, 6, "soap"); s.shot("soaped")
            wash(s, 1, 6, "scrub"); s.shot("scrubbed")
            wash(s, 2, 6, "hose"); s.shot("rinsed")
            wash(s, 3, 6, "dry"); s.shot("dried")
            wash(s, 4, 7, "polish"); s.wait(800); s.shot("shiny")
            s.tap(.161f, .719f); s.wait(300); s.drag(.387f, .719f, .45f, .47f, 400, hold = { s.shot("sticker") }); s.tap(.838f, .782f); s.wait(500); s.shot("stickers")
            s.tap(.82f, .339f); s.wait(700); s.shot("drive"); s.wait(1500); s.shot("won") }
        GameScreen("cw2", game, true, level = 2).use { s -> s.wait(1800); s.shot("truck"); s.tap(.17f, .95f); s.wait(900); s.shot("hint") }
        GameScreen("cw3", game, false, level = 3).use { s -> s.wait(1800); s.shot("tractor") }
        GameScreen("cw4", game, false, level = 10).use { s -> s.wait(1800); s.shot("bus") }
        GameScreen("cw5", game, true, level = 5).use { s -> s.wait(1800); s.shot("camper") }
        GameScreen("cw6", game, false, level = 6).use { s -> s.wait(1800); s.shot("racer") }
        GameScreen("cw", game, false, endless = true).use { s -> s.wait(1800); s.shot("endless") }
        GameScreen("cw", game, false, 1280, 800, 1f, level = 4).use { s -> s.wait(1800); s.shot("desk") }
        GameScreen("cw", game, true, 2340, 1080, 2.75f, level = 2).use { s -> s.wait(1800); s.shot("side") }
        GameScreen("cw", game, false, 720, 1280, 2.1f, level = 3).use { s -> s.wait(1800); s.shot("small") }
        GameScreen("cw", game, false, 1600, 2560, 2f, level = 5).use { s -> s.wait(1800); s.shot("tablet") }
        GameScreen("cw", game, false, guide = true).use { s -> for (p in 0 until 4) { s.wait(1900); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
        val dir = System.getenv("SHOTS") ?: return
        val scene = androidx.compose.ui.ImageComposeScene(1200, 290, Density(1f)) { com.topgames.ui.CoverSheet(listOf(game)) }
        repeat(4) { scene.render(it * 100_000_000L) }; File(dir, "cw_cover.png").writeBytes(scene.render(500_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes); scene.close()
    }
}
