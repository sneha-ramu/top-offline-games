package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.hypot
import kotlin.test.*

class FishReefTest {
    /** Casts where the net, aimed a little ahead, would hold the most coins (or the most of the kind wanted). */
    private var lastCast = 0f
    private fun fisher(r: ReefRun, careless: Boolean = false, t: Int = 0) {
        if (!r.ready) return
        if (r.time < lastCast) lastCast = 0f
        if (careless) { if (t % 160 == 0) r.cast(1f + (t * 37 % 80) / 10f, 2f + (t * 53 % 100) / 10f); return }
        val want = Reef.goal(r.start.level).second
        var best = 0f; var bx = 0f; var by = 0f
        for (f in r.fish) { if (f.caught >= 0f) continue; val x = f.x + f.vx * .4f; val y = f.y + f.vy * .4f
            val value = r.fish.filter { it.caught < 0f && hypot(it.x + it.vx * .4f - x, it.y + it.vy * .4f - y) < Reef.NET * .8f }.sumOf { if (want != null) (if (it.kind == want) 10 else 0) + it.kind.coins / 10 else it.kind.coins }.toFloat()
            if (value > best) { best = value; bx = x; by = y } }
        if (best >= (if (want != null) 10f else 8f) || best >= 3f && r.time - lastCast > 5f) { r.cast(bx, by); lastCast = r.time }
    }
    private fun play(r: ReefRun, secs: Int, careless: Boolean = false): Float { var t = 0f; var n = 0; while (!r.done && t < secs) { fisher(r, careless, n++); r.step(1f / Reef.HZ); t += 1f / Reef.HZ; r.events.clear() }; return t }

    @Test fun everyLevelCanBeCaught() {
        val out = ArrayList<String>()
        for (level in (1..60) + listOf(100, 200)) { val r = ReefRun(Reef.new(level, false, 0)); val t = play(r, 900); assertTrue(r.done, "level $level: ${r.progress} of ${r.need} after ${t.toInt()} s"); out += "$level:${r.casts}/${Reef.par(level)}c/${t.toInt()}s/*${Reef.stars(r.toState())}" }
        println(out.joinToString(" "))
    }

    @Test fun carelessCastingStillFinishes() { for (level in listOf(1, 4, 9, 16, 30)) { val r = ReefRun(Reef.new(level, false, 0)); play(r, 3000, careless = true); assertTrue(r.done, "level $level"); println("careless level $level: ${r.casts} casts, ${Reef.stars(r.toState())} stars") } }

    @Test fun aGoodFisherEarnsThreeStars() { var three = 0; for (level in 1..20) { val r = ReefRun(Reef.new(level, false, 0)); play(r, 900); if (Reef.stars(r.toState()) == 3) three++ }; assertTrue(three >= 14, "only $three of 20") }

    @Test fun theReefNeverEmpties() { val r = ReefRun(Reef.new(1, true, 7)); var t = 0f; var golden = 0; while (t < 600f) { fisher(r); r.step(1f / Reef.HZ); t += 1f / Reef.HZ; if (r.events.any { it.event == ReefEvent.GOLD }) golden++; r.events.clear(); assertTrue(r.fish.count { it.caught < 0f } >= 6) }; assertFalse(r.done); assertTrue(golden >= 3, "only $golden golden fish caught in ten minutes"); println("endless: ${r.coins} coins in ${r.casts} casts, $golden golden") }

    @Test fun theNetCatchesWhatIsInside() { val r = ReefRun(Reef.new(1, false, 0)); r.step(.01f); val f = r.fish.first { it.x in 2f..8f && it.y in 2f..13f }; val coins = r.coins; r.cast(f.x + f.vx * .2f, f.y); while (!r.ready) r.step(1f / Reef.HZ); assertTrue(r.coins > coins, "net caught nothing") }

    @Test fun saveCarriesOn() { val r = ReefRun(Reef.new(6, false, 0)); play(r, 10); val s = r.toState(); assertTrue(s.isUsable); assertEquals(s, GameSaveJson.decodeFromString(ReefState.serializer(), GameSaveJson.encodeToString(ReefState.serializer(), s))) }

    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("one_net_fish_reef")!!
        fun after(level: Int, secs: Int, endless: Boolean = false) = GameSaveJson.encodeToString(ReefState.serializer(), ReefRun(Reef.new(level, endless, 3)).also { play(it, secs) }.toState())
        GameScreen("reef", g, false).use { s -> s.wait(600); s.shot("start"); s.tap(.5f, .45f); s.wait(250); s.shot("cast"); s.wait(400); s.shot("catch"); s.wait(1500); s.shot("swim") }
        for ((l, secs) in listOf(4 to 6, 7 to 8, 12 to 10)) GameScreen("reef$l", g, l == 7, level = l, save = after(l, secs)).use { s -> s.tap(.4f, .5f); s.wait(2200); s.shot("play") }
        GameScreen("reef", g, true, endless = true, save = after(1, 30, true)).use { s -> s.tap(.6f, .6f); s.wait(350); s.shot("endless") }
        GameScreen("reef", g, false, 1280, 800, 1f, level = 5).use { s -> s.tap(.6f, .5f); s.wait(300); s.shot("desk") }
        GameScreen("reef", g, true, 2340, 1080, 2.75f, level = 9).use { s -> s.tap(.6f, .5f); s.wait(300); s.shot("side") }
        GameScreen("reef", g, false, 720, 1280, 2.1f, level = 2).use { s -> s.tap(.5f, .5f); s.wait(2000); s.shot("small") }
        GameScreen("reef", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1400); s.shot("guide$i") } }
    }
}
