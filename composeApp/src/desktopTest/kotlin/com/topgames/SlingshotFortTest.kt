package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.*

class SlingshotFortTest {
    private fun settle(r: FortRun, tapAt: Float = -1f) { var t = 0f; var tapped = tapAt < 0f; while (t < 7f && (r.flyers.isNotEmpty() || t < 2.5f && !r.world.quiet)) { r.step(); t += Fort.STEP; if (!tapped && (t >= tapAt || r.flyers.any { it.struck })) { r.power(); tapped = true } } }

    /** Tries many throws in its head and takes the best one. */
    private fun bot(s0: FortState, most: Int): FortState {
        var s = s0
        while (s.pieces.any { it.kind == Fort.IMP } && s.shots < most) {
            var best: FortState? = null; var value = -1e9f
            for (deg in listOf(-4, 4, 12, 20, 30, 42, 56, 66)) for (p in listOf(1f, .84f, .7f)) { val r = FortRun(s); val a = deg * 3.14159f / 180f; if (!r.fire(-cos(a) * Fort.PULL * p, sin(a) * Fort.PULL * p)) continue; settle(r, if (Fort.critter(s, s.shots) == FortCritter.BOOM) 9f else -1f)
                val v = -r.impsLeft * 1000f + r.points; if (v > value) { value = v; best = r.toState() } }
            s = best ?: return s
        }
        return s
    }

    @Test fun fortsStandStill() {
        for (level in (1..60) + listOf(90, 150)) { val s = Fort.new(level, false, 0); assertTrue(s.isUsable); val r = FortRun(s); for (t in r.things) t.body.wake(); val off = LinkedHashMap<Int, Int>(); repeat(600) { i -> r.step(); for (q in r.things) if (kotlin.math.hypot(q.body.x - q.piece.x, q.body.y - q.piece.y) > .05f) off.getOrPut(s.pieces.indexOf(q.piece)) { i } }; if (off.isNotEmpty()) println("level $level moving (piece: step) $off in ${s.pieces.map { "${it.kind}/${it.form} ${it.x},${it.y} ${it.a} ${it.w}x${it.h}" }}")
            val moved = r.things.maxOf { kotlin.math.hypot(it.body.x - it.piece.x, it.body.y - it.piece.y) }; assertTrue(moved < .12f, "level $level moved $moved"); assertEquals(s.pieces.size, r.things.size, "level $level: something broke by itself") }
        val sizes = (1..60).map { Fort.new(it, false, 0) }; val t0 = System.currentTimeMillis(); for (i in 20..39) Fort.new(i, false, 0); println("building one fort takes ${(System.currentTimeMillis() - t0) / 20} ms"); println("pieces ${sizes.map { it.pieces.size }}"); println("imps ${sizes.map { it.imps }}")
    }

    @Test fun fortsCanBeWon() {
        val line = ArrayList<String>(); var three = 0; val levels = listOf(1, 2, 3, 4, 5, 6, 7, 8, 10, 12, 15, 19, 24, 30, 38, 50)
        for (level in levels) { val s = Fort.new(level, false, 0); val e = bot(s, 14); assertTrue(e.pieces.none { it.kind == Fort.IMP }, "level $level: ${e.pieces.count { it.kind == Fort.IMP }} imps left after ${e.shots}"); if (Fort.stars(e) == 3) three++; line += "$level: ${e.shots}/${Fort.par(s)}" }
        println("critters used / for three stars: $line"); assertTrue(three > levels.size / 2)
    }

    @Test fun savesAndPowers() {
        val s = Fort.new(8, false, 0); val r = FortRun(s); assertFalse(r.fire(.5f, 0f)); assertTrue(r.fire(-1.6f, .5f)); assertFalse(r.fire(-1f, 0f)); repeat(20) { r.step() }; r.power(); settle(r); val t = r.toState()
        assertEquals(t, GameSaveJson.decodeFromString(FortState.serializer(), GameSaveJson.encodeToString(FortState.serializer(), t))); assertEquals(1, t.shots)
        val n = Fort.next(t.copy(endless = true)); assertEquals(1, n.fort); assertEquals(0, n.shots); assertTrue(n.bank >= t.points)
    }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("slingshot_fortress")!!
        GameScreen("fort", g, false).use { s -> s.wait(700); s.shot("start"); s.drag(.35f, .55f, .12f, .60f, 300) { s.wait(100); s.shot("pull") }; s.wait(500); s.shot("fly"); s.wait(500); s.shot("hit"); s.wait(3500); s.shot("after") }
        for (l in listOf(5, 9, 13, 18, 30)) GameScreen("fort$l", g, l == 13, level = l).use { s -> s.wait(700); s.shot("start"); s.drag(.35f, .55f, .08f, .58f, 300); s.wait(560); s.tap(.5f, .5f); s.wait(160); s.shot("hit"); s.wait(700); s.shot("later") }
        GameScreen("fort", g, false, 1280, 800, 1f, endless = true, level = 12).use { s -> s.wait(700); s.drag(.5f, .5f, .36f, .56f, 300) { s.wait(100); s.shot("desk") } }
        GameScreen("fort", g, true, 2340, 1080, 2.75f, level = 11).use { s -> s.wait(700); s.shot("side") }
        GameScreen("fort", g, false, 720, 1280, 2.1f, level = 8).use { s -> s.wait(700); s.shot("small") }
        GameScreen("fort", g, false, guide = true).use { s -> s.wait(900); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1500); s.shot("guide$i") } }
    }
}
