package com.topgames

import com.topgames.core.*
import com.topgames.core.games.RangeState
import com.topgames.core.games.TargetRange
import com.topgames.ui.GameSaveJson
import kotlin.random.Random
import kotlin.test.*

class TargetRangeTest {
    private val game get() = GameCatalog500.byId("color_cannon_blast")!!.copy(id = "scope_target_range", title = "Target Range", subtitle = "Hold to aim, mind the wind")

    /** A player who aims where the Hint would, with a steady or shaky hand. Takes about a second for each shot. */
    private fun play(start: RangeState, shake: Float, seed: Int, shots: Int = 200): RangeState {
        var s = start; var t = s.time; val r = Random(seed)
        repeat(shots) {
            if (TargetRange.done(s) || TargetRange.lost(s)) return s
            t += .7f + r.nextFloat() * .6f
            val g = s.targets.filter { it.hit < 0f }.firstOrNull { val (x, _) = TargetRange.place(s, it, t + TargetRange.flight(it.lane)); TargetRange.inView(x, it.lane) && x in 1.4f..8.6f } ?: return@repeat
            val (ax, ay) = TargetRange.aimFor(s, g, t)
            s = TargetRange.fire(s, ax + (r.nextFloat() + r.nextFloat() - 1f) * shake, ay + (r.nextFloat() + r.nextFloat() - 1f) * shake, t)!!.state
        }
        return s
    }

    @Test fun aimingIntoTheWindHits() {
        var s = TargetRange.new(12, 5, false); assertTrue(s.wind != 0f, "wind by level 12")
        val g = s.targets.first { it.lane == 2 && it.kind != TargetRange.BALLOON }
        val (x, y) = TargetRange.place(s, g, 1f + TargetRange.flight(2))
        if (TargetRange.inView(x, 2)) {
            val straight = TargetRange.fire(s, x, y, 1f)!!; assertNotEquals(g.id, straight.target?.id, "aiming straight at a far target in the wind misses it")
            val (ax, ay) = TargetRange.aimFor(s, g, 1f); val good = TargetRange.fire(s, ax, ay, 1f)!!
            assertEquals(g.id, good.target?.id); assertTrue(good.points > 0); assertEquals(s.corks - 1, good.state.corks)
        }
        // A save comes back the same.
        s = s.copy(time = 3.5f); assertEquals(s, GameSaveJson.decodeFromString(RangeState.serializer(), GameSaveJson.encodeToString(RangeState.serializer(), s)))
    }

    @Test fun everyTargetCanBeReached() {
        for (level in 1..40) for (seed in 1..6) {
            val s = TargetRange.new(level, seed, false)
            assertTrue(s.corks >= s.targets.size + 3, "level $level has spare corks")
            for (g in s.targets) { val (x, y) = TargetRange.place(s, g, 0f); assertTrue(y in .8f..11f, "target in the gallery"); if (s.laneSpeed[g.lane] == 0f) assertTrue(TargetRange.inView(x, g.lane), "still targets are in view") }
            val ids = s.targets.filter { it.kind != TargetRange.BALLOON }.map { it.lane to it.x }; assertEquals(ids.size, ids.toSet().size, "no two targets share a spot on a shelf")
        }
    }

    @Test fun levelsCanBeWon() {
        for ((level, shake) in listOf(1 to .22f, 2 to .2f, 3 to .14f, 5 to .1f, 8 to .08f, 12 to .07f, 20 to .06f, 30 to .06f, 50 to .06f)) {
            val wins = (1..12).count { seed -> TargetRange.done(play(TargetRange.new(level, seed, false), shake, seed)) }
            println("level $level won $wins of 12"); assertTrue(wins >= 9, "level $level won only $wins of 12")
        }
    }

    @Test fun endlessGoesOnForAGoodShot() {
        val s = play(TargetRange.new(1, 3, true), .03f, 3, 400)
        println("endless: wave ${s.wave}, score ${s.score}, corks ${s.corks}"); assertTrue(s.wave >= 10, "a steady shot keeps going"); assertFalse(TargetRange.lost(s))
        val sloppy = play(TargetRange.new(1, 3, true), .9f, 4, 400); assertTrue(TargetRange.lost(sloppy), "endless ends only by missing")
    }

    @Test fun aSecondPressCanRetargetDuringZoomOut() {
        val s = TargetRange.new(1, 15, false)
        val save = GameSaveJson.encodeToString(RangeState.serializer(), s)
        SportScreen("quickAim", game, false, 360, 760, 1f, save = save).use { screen ->
            screen.wait(3808)
            // Two level-one boards on opposite sides of the same shelf.
            for (x in listOf(.76f, .24f)) {
                screen.press(x, .682f)
                screen.wait(448)
                screen.release(x, .682f)
                screen.wait(752)
            }
            assertNotNull(screen.descriptionCentre("Shooting gallery. 2 targets left, 9 corks"))
        }
    }

    @Test fun playOnScreen() {
        for (dark in listOf(false, true)) GameScreen("range", game, dark, level = if (dark) 6 else 3).use { s ->
            s.wait(900); s.shot("start"); s.wait(3200); s.shot("ready")
            s.press(.5f, .5f); s.wait(500); s.shot("scope"); s.move(.52f, .47f); s.wait(400); s.release(.52f, .47f); s.wait(160); s.shot("fly"); s.wait(300); s.shot("hit"); s.wait(700)
            for (x in listOf(.3f, .7f, .45f)) { s.press(x, .62f); s.wait(350); s.release(x, .62f); s.wait(500) }; s.shot("later")
            s.tap(.18f, .93f); s.wait(400); s.shot("hint")
        }
        // A bottle about to burst, to see the glass fly.
        val near = TargetRange.new(4, 2, false)
        GameScreen("range", game, false, level = 4, save = GameSaveJson.encodeToString(RangeState.serializer(), near)).use { s -> s.wait(3900); s.shot("lvl4") }
        GameScreen("range", game, false, endless = true).use { it.wait(4000); it.shot("endless") }
        GameScreen("range", game, false, 1280, 800, 1f, level = 9).use { it.wait(3900); it.shot("desk") }
        GameScreen("range", game, true, 2340, 1080, 2.75f, level = 7).use { it.wait(3900); it.shot("side") }
        GameScreen("range", game, false, 720, 1280, 2.1f, level = 2).use { it.wait(3900); it.shot("small") }
        GameScreen("range", game, false, guide = true).use { s -> for (p in 0 until 4) { s.wait(1700); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
