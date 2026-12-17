package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SkiSlalomTest {
    private val game get() = GameCatalog500.byId("sumo_ring_clash_2p")!!.copy(id = "ski_slalom", title = "Ski Slalom", subtitle = "Carve through the gates against the clock")

    /** Steers for the middle of the next gate, turning a little early: a fair skier. */
    private fun aim(r: SkiRun, sloppy: Float = 0f): Float {
        val g = r.gates.getOrNull(r.nextGateIndex) ?: return 0f
        val dz = (g.z - r.z).coerceAtLeast(2f); val want = atan2(g.x - r.x, dz) + sloppy
        return ((want * 1.6f - r.heading * .4f) / 1.25f).coerceIn(-1f, 1f)
    }
    private fun ski(r: SkiRun, limit: Float = 240f, steer: (SkiRun) -> Float): List<SkiEvent> {
        val seen = ArrayList<SkiEvent>(); r.start(); var t = 0f
        while (!r.finished && t < limit) { r.steer = steer(r); r.step(Ski.DT) { e, _ -> seen += e }; t += Ski.DT }
        return seen
    }

    @Test fun physics() {
        // Straight down is faster than across, and carving costs speed.
        val a = SkiRun(1, false, 3); a.start(); repeat(600) { a.steer = 0f; a.step(Ski.DT) }
        val b = SkiRun(1, false, 3); b.start(); repeat(600) { b.steer = if ((it / 60) % 2 == 0) 1f else -1f; b.step(Ski.DT) }
        println("@ after 5 s: straight ${a.speed} m/s at z ${a.z}; zig-zag ${b.speed} m/s at z ${b.z}")
        assertTrue(a.z > b.z && a.speed > b.speed)
        assertTrue(a.speed in 12f..28f, "speed ${a.speed}")
    }

    @Test fun levelsCanBeBeaten() {
        for (level in listOf(1, 2, 5, 10, 20, 40)) {
            val r = SkiRun(level, false, 100 + level); val seen = ski(r) { aim(it) }
            println("@ level $level: ${r.gates.size} gates, passed ${r.passed}, missed ${r.missed}, crashes ${seen.count { it == SkiEvent.CRASH }}, time ${r.total} target ${r.target}")
            assertTrue(r.finished, "level $level never finished"); assertTrue(r.passed >= r.gates.size - 2, "a fair skier misses too many at $level")
            assertTrue(r.total <= r.target, "level $level too hard: ${r.total} > ${r.target}")
        }
        // Doing nothing at all still reaches the bottom (never stuck), but slowly and with gates missed.
        val idle = SkiRun(1, false, 5); ski(idle) { 0f }; assertTrue(idle.finished); assertTrue(idle.missed > 0)
        // Any steering is allowed, even hard across into the fence: the skier is pushed back and goes on.
        val wild = SkiRun(1, false, 6); ski(wild) { if (it.time % 6f < 3f) 1f else -1f }; assertTrue(wild.finished, "a wild skier got stuck")
    }

    @Test fun endlessGoesOnAndEnds() {
        val r = SkiRun(1, true, 9); val seen = ski(r, 600f) { aim(it) }
        println("@ endless: ${r.passed} gates in ${r.time} s, ${r.gates.size} gates kept, ${r.things.size} things kept, out ${r.out}")
        assertTrue(r.passed > 60, "a good endless run should go far: ${r.passed}"); assertTrue(r.gates.size < 200 && r.things.size < 900, "the endless run keeps everything")
        val lazy = SkiRun(1, true, 9); ski(lazy, 600f) { 0f }; assertTrue(lazy.out && lazy.finished, "a run with no gates should end when the clock runs out"); assertTrue(seen.contains(SkiEvent.GATE))
        val s = Ski.next(SkiState(3, true), 40f, 77); assertEquals(77, s.bestGates)
        val json = GameSaveJson.encodeToString(SkiState.serializer(), s); assertEquals(s, GameSaveJson.decodeFromString(SkiState.serializer(), json))
    }

    @Test fun jumpsAndTrees() {
        var jumps = 0; var clean = 0; var crashes = 0
        for (seed in 1..30) { val r = SkiRun(12, false, seed); val seen = ski(r) { aim(it, if (it.air) 0f else 0f) }; jumps += r.jumps; clean += r.cleanLandings; crashes += seen.count { it == SkiEvent.CRASH } }
        println("@ 30 runs at level 12: $jumps jumps, $clean clean landings, $crashes crashes")
        assertTrue(jumps > 5)
        // Steering straight into a tree knocks the skier down, and the run goes on.
        val r = SkiRun(15, false, 4); r.start(); val tree = r.things.first { it.kind == SkiThingKind.TREE && abs(it.x) < 12f }
        var hit = false; var t = 0f
        while (!r.finished && t < 120f) { r.steer = if (r.z < tree.z - 1f) ((atan2(tree.x - r.x, (tree.z - r.z).coerceAtLeast(1f)) - r.heading) * 3f).coerceIn(-1f, 1f) else 0f; r.step(Ski.DT) { e, _ -> if (e == SkiEvent.CRASH) hit = true }; t += Ski.DT }
        assertTrue(hit, "never hit the tree"); assertTrue(r.finished)
    }

    @Test fun playOnScreen() {
        val g = game
        SportScreen("ski", g, false, level = 3).use { v ->
            v.wait(500); v.shot("start"); v.tap(.5f, .6f); v.wait(1200); v.shot("count"); v.wait(1500)
            v.drag(.5f, .7f, .7f, .7f) { v.wait(700); v.shot("carve") }; v.wait(900); v.shot("later")
            v.drag(.5f, .7f, .3f, .7f) { v.wait(1500) }; v.wait(1500); v.shot("run")
        }
        SportScreen("ski", g, true, level = 9).use { v -> v.wait(400); v.tap(.5f, .6f); v.wait(5000); v.shot("night") }
        SportScreen("ski", g, false, 1280, 800, 1f, level = 6).use { it.wait(400); it.tap(.6f, .6f); it.wait(4500); it.shot("desk") }
        SportScreen("ski", g, true, 2340, 1080, 2.75f, level = 6).use { it.wait(400); it.tap(.6f, .6f); it.wait(4500); it.shot("side") }
        SportScreen("ski", g, false, 720, 1280, 2.1f, endless = true).use { it.wait(400); it.tap(.5f, .6f); it.wait(4000); it.shot("small") }
        for (i in 0..3) SportScreen("ski", g, i == 2, guide = true).use { v -> repeat(i) { v.tap(.6f, .74f); v.wait(500) }; v.wait(1500); v.shot("guide$i") }
    }
}
