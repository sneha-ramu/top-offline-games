package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.abs
import kotlin.test.*

class KoiPondTest {
    private val game get() = GameCatalog500.byId("bamboo_chimes_zen")!!.copy(id = "pond_ripple_zen", title = "Koi Pond", subtitle = "Ripples, koi and lanterns on a quiet pond")

    /** Plays a level the way a calm person would: food near the fish, a tap beside each lantern or bud, a still finger for the koi. */
    private fun play(s0: KoiPondState, limit: Float = 400f): Pair<KoiPondState, Float> {
        var s = s0; val w = KoiPondWorld(KoiPondWorld.SHORT, KoiPondWorld.SHORT / .72f, s.koi, s.seed); w.gatherTask = s.task == 2
        var t = 0f; val dt = 1f / 60f; var act = .5f; var k = 0
        while (!KoiPond.won(s) && t < limit) {
            w.targets = s.targets
            if (t >= act) {
                when (s.task) {
                    0 -> { val f = w.koi[k++ % w.koi.size]; w.tap(f.x + 1.2f, f.y, true); act = t + 2.2f }
                    1, 3 -> { val i = s.targets.indexOfFirst { !it.woken }; if (i >= 0) { val g = s.targets[i]; w.tap(g.x * w.w + .9f, g.y * w.h + .3f, false) }; act = t + 1.6f }
                    2 -> { if (w.finger == null) { w.finger = (w.w * (.35f + .3f * (k % 2))) to (w.h * .5f); w.fingerHeld = 0f; k++ }; act = t + 1f }
                }
            }
            w.step(dt); t += dt
            for (e in w.events) when (e) {
                is KoiPondEvent.Bite -> s = KoiPond.fed(s)
                is KoiPondEvent.Woke -> s = KoiPond.rock(s, e.index)
                is KoiPondEvent.Gathered -> { s = KoiPond.gathered(s); w.finger = null; act = t + .8f }
                else -> {}
            }
            w.events.clear()
        }
        return s to t
    }

    @Test fun everyLevelIsPlayedCalmly() {
        val out = ArrayList<String>()
        for (level in (1..32) + listOf(57, 99, 300)) {
            val s0 = KoiPond.new(level, seed = level * 17 + 3); assertTrue(s0.isUsable, "level $level")
            val (s, t) = play(s0); assertTrue(KoiPond.won(s), "level $level (${KoiPond.Tasks[s0.task]}, goal ${s0.goal}) not done after ${t.toInt()} s: ${s.done}")
            out += "$level:${s0.task}/${s0.goal}=${t.toInt()}s"
        }
        println(out.joinToString(" "))
        // Early levels are quick; later ones ask for more but never far more.
        assertTrue(play(KoiPond.new(1, seed = 4)).second < 60f)
    }

    @Test fun goalsRiseGently() {
        for (task in 0..3) { val goals = (0..12).map { KoiPond.goalFor(1 + task + it * 4) }; assertEquals(goals.sorted(), goals, "task $task: $goals"); assertTrue(goals.last() <= 15) }
        assertEquals(listOf(0, 1, 2, 3, 0), (1..5).map { KoiPond.taskOf(it) })
        assertEquals(0, KoiPond.skyFor(1, false)); assertEquals(1, KoiPond.skyFor(1, true)); assertEquals(2, KoiPond.skyFor(5, false))
        for (seed in 1..60) { val t = KoiPond.place(seed, 8, seed % 2 == 0); assertEquals(8, t.size); assertTrue(t.all { it.x in 0.1f..0.9f && it.y in 0.1f..0.9f }) }
    }

    @Test fun ripplesSpreadMeetAndFade() {
        val w = KoiPondWorld(10f, 14f, 0, 1)
        w.drop(5f, 7f); repeat(60) { w.step(1f / 60f) }
        // After a second the crest is about SPEED away, and the middle has calmed.
        val ring = (0..40).maxOf { abs(w.heightAt(5f + it * .1f, 7f)) }; val front = (0..40).maxByOrNull { abs(w.heightAt(5f + it * .1f, 7f)) }!! * .1f
        assertTrue(abs(front - KoiPondWorld.SPEED) < 1f, "crest at $front"); assertTrue(ring > .1f)
        // Two rings meeting in the middle stand higher together than either alone.
        val one = KoiPondWorld(10f, 14f, 0, 1).apply { drop(3f, 7f); repeat(52) { step(1f / 60f) } }.heightAt(5f, 7f)
        val two = KoiPondWorld(10f, 14f, 0, 1).apply { drop(3f, 7f); drop(7f, 7f); repeat(52) { step(1f / 60f) } }.heightAt(5f, 7f)
        assertTrue(abs(two) > abs(one) * 1.6f, "one $one two $two")
        w.petalsFall = false; w.petals.clear(); repeat(60 * 6) { w.step(1f / 60f) }; assertTrue(w.ripples.isEmpty(), "rings fade away")
    }

    @Test fun koiComeToAFingerAndDartFromASplash() {
        val w = KoiPondWorld(10f, 14f, 6, 3); w.finger = 5f to 7f
        repeat(60 * 25) { w.step(1f / 60f) }
        val near = w.koi.count { kotlin.math.hypot(it.x - 5f, it.y - 7f) < 2f }; assertEquals(6, near, "koi near the finger")
        w.finger = null; repeat(30) { w.step(1f / 60f) }
        val f = w.koi.first(); val before = kotlin.math.hypot(f.x - 5f, f.y - 7f)
        w.tap(f.x, f.y, false); assertTrue(f.scare > 0f); repeat(40) { w.step(1f / 60f) }
        assertTrue(kotlin.math.hypot(f.x - 5f, f.y - 7f) > before || f.speed > 1.5f, "a fish darts away from a splash")
        // Fish always stay in the water.
        val r = KoiPondWorld(8f, 8f, 8, 9); repeat(60 * 120) { k -> r.step(1f / 60f); if (k % 50 == 0) r.tap(1f + (k % 7), 1f + (k % 5), k % 3 == 0) }
        assertTrue(r.koi.all { r.inside(it.x, it.y) }, "a koi left the pond")
    }

    @Test fun lanternsLightOnceAndBudsNeedTwo() {
        var s = KoiPond.new(2, seed = 5); assertEquals(1, s.task)
        s = KoiPond.rock(s, 0); assertTrue(s.targets[0].woken); assertEquals(1, s.done)
        s = KoiPond.rock(s, 0); assertEquals(1, s.done, "a lit lantern does not count twice")
        var b = KoiPond.new(4, seed = 5); assertEquals(3, b.task)
        b = KoiPond.rock(b, 1); assertFalse(b.targets[1].woken); assertEquals(0, b.done)
        b = KoiPond.rock(b, 1); assertTrue(b.targets[1].woken); assertEquals(1, b.done)
        var e = KoiPond.new(1, true, 8); for (i in e.targets.indices) repeat(2) { e = KoiPond.rock(e, i) }
        assertTrue(e.moments >= e.targets.size); val f = KoiPond.refill(e); assertTrue(f.targets.none { it.woken }, "endless brings new lanterns")
    }

    @Test fun saveCarriesOn() {
        val s = KoiPond.rock(KoiPond.new(6, seed = 3), 1).copy(rain = true, skyPick = 2)
        val back = GameSaveJson.decodeFromString(KoiPondState.serializer(), GameSaveJson.encodeToString(KoiPondState.serializer(), s)); assertEquals(s, back)
    }

    @Test fun playOnScreen() {
        val g = game
        fun at(level: Int, done: Int = 0, endless: Boolean = false, rain: Boolean = false, sky: Int = -1, food: Boolean? = null): String {
            var s = KoiPond.new(level, endless, 7).copy(rain = rain, skyPick = sky); if (food != null) s = s.copy(food = food)
            repeat(done) { i -> s = when (s.task) { 0 -> KoiPond.fed(s); 2 -> KoiPond.gathered(s); else -> { var q = s; repeat(2) { q = KoiPond.rock(q, i) }; q } } }
            return GameSaveJson.encodeToString(KoiPondState.serializer(), s)
        }
        GameScreen("koi", g, false, save = at(1)).use { s -> s.wait(1600); s.shot("start"); s.wait(3000); s.tap(.5f, .45f); s.wait(500); s.tap(.35f, .6f); s.wait(250); s.shot("feed"); s.wait(2500); s.shot("eat") }
        GameScreen("koi", g, false, level = 2, save = at(2, 1)).use { s -> s.wait(4500); s.tap(.3f, .35f); s.wait(350); s.tap(.7f, .5f); s.wait(260); s.shot("rings"); s.wait(900); s.shot("lanterns") }
        GameScreen("koi", g, false, level = 3, save = at(3)).use { s -> s.wait(4300); s.press(.5f, .5f); s.wait(4000); s.shot("gather"); s.release(.5f, .5f); s.wait(200) }
        GameScreen("koi", g, true, level = 6, save = at(6, 2)).use { s -> s.wait(4500); s.tap(.45f, .45f); s.wait(700); s.shot("night") }
        GameScreen("koi", g, true, level = 4, save = at(4, 2, sky = 1)).use { s -> s.wait(4500); s.tap(.5f, .4f); s.wait(500); s.shot("lotus") }
        GameScreen("koi", g, false, endless = true, save = at(1, 0, true, rain = true)).use { s -> s.wait(4500); s.drag(.2f, .3f, .8f, .55f, 600); s.wait(300); s.shot("rain") }
        GameScreen("koi", g, false, 1280, 800, 1f, level = 5, save = at(5, 3)).use { s -> s.wait(4500); s.tap(.6f, .5f); s.wait(400); s.shot("desk") }
        GameScreen("koi", g, true, 2340, 1080, 2.75f, level = 8, save = at(8, 1)).use { s -> s.wait(4500); s.tap(.6f, .5f); s.wait(400); s.shot("side") }
        GameScreen("koi", g, false, 720, 1280, 2.1f, level = 9, save = at(9, 2)).use { s -> s.wait(1000); s.shot("small") }
        GameScreen("koi", g, false, guide = true).use { s -> s.wait(2200); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(2300); s.shot("guide$i") } }
    }
}
