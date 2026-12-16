package com.topgames

import androidx.compose.ui.unit.Density
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.*

class PizzaTest {
    private val game get() = GameCatalog500.byId("penalty_kick")!!.copy(id = "kids_pizza_chef", title = "Pizza Chef", subtitle = "Make pizzas for hungry animals")

    /** Makes the pizza the customer asked for, step by step, the way a child would. */
    private fun make(start: PizzaState, perfect: Boolean = true): PizzaState {
        var s = start
        while (s.stage == 0) s = Pizza.rollBy(s, .13f)
        s = Pizza.spread(s, Pizza.inside); s = Pizza.goOn(s); assertEquals(2, s.stage)
        if (s.wantsCheese == perfect) s = Pizza.spread(s, Pizza.inside); s = Pizza.goOn(s); assertEquals(3, s.stage)
        var a = 0f
        for (k in 0 until Pizza.KINDS) repeat(if (perfect) s.order[k] else (s.order[k] + 1) % 3) { a += 1f; s = Pizza.drop(s, k, .6f * kotlin.math.cos(a), .6f * kotlin.math.sin(a)) }
        s = Pizza.goOn(s); assertEquals(4, s.stage); assertFalse(Pizza.canGoOn(s), "bake first")
        s = Pizza.oven(s); assertTrue(s.inOven)
        repeat(if (perfect) 400 else 20) { s = Pizza.baking(s, 1f / 60f) }
        if (perfect) { assertEquals(1f, s.bake); assertFalse(s.inOven, "the oven stops by itself") } else s = Pizza.oven(s)
        s = Pizza.goOn(s); assertEquals(5, s.stage)
        for (an in listOf(0f, 60f, 120f, 65f)) s = Pizza.cut(s, an); assertEquals(3, s.cuts.size, "a cut next to another is the same cut")
        return Pizza.goOn(s)
    }

    @Test fun everyLevelCanBePlayed() {
        for (level in 1..30) for (seed in 1..15) {
            var s = Pizza.new(level, false, seed); assertTrue(s.isUsable)
            assertTrue(s.order.sum() in 1..15 && s.order.count { it > 0 } <= 3)
            var n = 0
            while (!Pizza.won(s)) { val m = make(s, n % 2 == 0); assertEquals(6, m.stage); if (n % 2 == 0) assertEquals(3, Pizza.happiness(m)) else assertTrue(Pizza.happiness(m) in 1..2)
                s = Pizza.serve(m, seed * 100 + n); n++; assertTrue(s.isUsable); assertTrue(n <= 5) }
            assertEquals(s.need, n); assertTrue(Pizza.stars(s) in 1..3)
        }
        assertEquals(1, Pizza.new(1).order.count { it > 0 }); assertTrue(Pizza.new(1).wantsCheese)
    }

    @Test fun anythingGoesOn() {
        var s = Pizza.new(3, false, 9)
        assertSame(s, Pizza.drop(s, 0, 0f, 0f), "toppings wait for their step")
        while (s.stage == 0) s = Pizza.rollBy(s, .5f)
        assertFalse(Pizza.canGoOn(s)); s = Pizza.spread(s, Pizza.inside.take(20)); assertTrue(Pizza.canGoOn(s))
        s = Pizza.goOn(Pizza.goOn(s)); assertEquals(3, s.stage)
        repeat(60) { s = Pizza.drop(s, it % 8, 0f, 0f) }; assertEquals(Pizza.MAX_TOPS, s.tops.size, "piles of toppings are fine, up to a limit")
        assertSame(s, Pizza.drop(Pizza.lift(s, 0), 1, .95f, 0f).let { if (it.tops.size == Pizza.MAX_TOPS - 1) s else it }, "off the edge falls back")
        s = Pizza.lift(s, 3); assertEquals(Pizza.MAX_TOPS - 1, s.tops.size)
        s = Pizza.goOn(s); s = Pizza.oven(s); s = Pizza.baking(s, .5f); s = Pizza.oven(s); assertFalse(s.inOven); assertTrue(Pizza.canGoOn(s), "out early is allowed")
        assertNotNull(Pizza.hint(s))
    }

    @Test fun endlessAndSaving() {
        for (pace in 0..2) { var s = Pizza.new(1, true, 5, pace); repeat(6) { k -> s = Pizza.serve(make(s), 70 + k); assertEquals(k + 1, s.done); assertFalse(Pizza.won(s)) } }
        val s = Pizza.drop(Pizza.goOn(Pizza.goOn(Pizza.spread(Pizza.rollBy(Pizza.new(4, false, 3), 1f), Pizza.inside))), 2, .1f, .2f, 33f)
        assertEquals(s, GameSaveJson.decodeFromString(PizzaState.serializer(), GameSaveJson.encodeToString(PizzaState.serializer(), s)))
    }

    @Test fun playOnScreen() {
        val g = game
        fun at(level: Int, stage: Int, endless: Boolean = false, bake: Float = 0f, oven: Boolean = false, pace: Int = 1): String {
            var s = Pizza.new(level, endless, 8, pace)
            if (stage >= 1) s = Pizza.rollBy(s, 1f)
            if (stage >= 2) s = Pizza.goOn(Pizza.spread(s, Pizza.inside))
            if (stage >= 3) s = Pizza.goOn(if (s.wantsCheese) Pizza.spread(s, Pizza.inside) else s)
            if (stage >= 4) { var a = 0f; for (k in 0 until Pizza.KINDS) repeat(s.order[k]) { a += 1.3f; s = Pizza.drop(s, k, .55f * kotlin.math.cos(a), .55f * kotlin.math.sin(a), a * 50f) }; s = Pizza.goOn(s) }
            if (stage == 4 && bake > 0f) { s = Pizza.baking(Pizza.oven(s), bake * Pizza.BAKE_SECONDS); if (!oven && s.inOven) s = Pizza.oven(s) }
            if (stage >= 5) { s = Pizza.goOn(Pizza.baking(Pizza.oven(s), 99f)); s = Pizza.cut(Pizza.cut(s, 30f), 100f) }
            return GameSaveJson.encodeToString(PizzaState.serializer(), s)
        }
        GameScreen("pizza", g, false).use { s -> s.wait(1200); s.shot("start")
            repeat(4) { s.drag(.35f, .52f, .65f, .54f, 220); s.drag(.65f, .54f, .35f, .52f, 220) }; s.wait(300); s.shot("rolled")
            s.drag(.3f, .45f, .7f, .48f, 400); s.drag(.7f, .55f, .3f, .58f, 400); s.wait(200); s.shot("sauce") }
        GameScreen("pizza3", g, false, level = 3, save = at(3, 3)).use { s -> s.wait(1200); s.shot("toppings"); s.drag(.16f, .74f, .5f, .55f, 500); s.wait(120); s.shot("dropping"); s.wait(400); s.shot("dropped"); s.tap(.17f, .94f); s.wait(1000); s.shot("hint") }
        GameScreen("pizza4", g, false, level = 4, save = at(4, 4, bake = .4f, oven = true)).use { s -> s.wait(1200); s.shot("baking") }
        GameScreen("pizza5", g, false, level = 5, save = at(5, 5)).use { s -> s.wait(1200); s.shot("slicing"); s.drag(.2f, .4f, .8f, .65f, 300); s.wait(200); s.shot("cut") }
        GameScreen("pizza6", g, true, level = 6, save = at(6, 3)).use { s -> s.wait(1200); s.shot("dark") }
        GameScreen("pizza", g, false, endless = true, save = at(1, 2, true, pace = 2)).use { s -> s.wait(1200); s.shot("endless") }
        GameScreen("pizza", g, false, 1280, 800, 1f, level = 4, save = at(4, 3)).use { s -> s.wait(1200); s.shot("desk") }
        GameScreen("pizza", g, true, 2340, 1080, 2.75f, level = 4, save = at(4, 4, bake = .6f, oven = true)).use { s -> s.wait(1200); s.shot("side") }
        GameScreen("pizza", g, false, 720, 1280, 2.1f, level = 3, save = at(3, 3)).use { s -> s.wait(1200); s.shot("small") }
        GameScreen("pizza", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1700); s.shot("guide$i") } }
        val dir = System.getenv("SHOTS") ?: return
        val scene = androidx.compose.ui.ImageComposeScene(1200, 290, Density(1f)) { com.topgames.ui.CoverSheet(listOf(g)) }
        repeat(4) { scene.render(it * 100_000_000L) }; File(dir, "pizza_cover.png").writeBytes(scene.render(500_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes); scene.close()
    }
}
