package com.topgames

import androidx.compose.ui.unit.Density
import com.topgames.core.*
import com.topgames.core.games.CountFeed
import com.topgames.core.games.CountFeedState
import com.topgames.ui.GameSaveJson
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.*

class CountFeedTest {
    private val game get() = GameCatalog500.byId("penalty_kick")!!.copy(id = "kids_count_feed", title = "Count & Feed", subtitle = "Count treats for hungry friends")

    /** Feeds every friend of a level the way a child would: one treat at a time until the friend eats. */
    private fun playLevel(start: CountFeedState, seed: Int): Pair<CountFeedState, List<CountFeedState>> {
        var s = start; val seen = ArrayList<CountFeedState>(); var n = 0
        while (!CountFeed.won(s)) {
            assertTrue(s.isUsable, "usable: $s"); seen += s
            var guard = 0
            while (!CountFeed.full(s)) { s = CountFeed.add(s); guard++; assertTrue(guard <= CountFeed.MOST) }
            assertSame(s, CountFeed.add(s), "nothing more goes into a full bowl")
            s = CountFeed.next(s, seed * 31 + n++); assertTrue(n <= 6)
        }
        return s to seen
    }

    @Test fun numbersGrowGentlyAndNeverRunOut() {
        for (level in 1..60) for (seed in 1..12) {
            val (end, friends) = playLevel(CountFeed.new(level, false, seed), seed)
            assertEquals(CountFeed.animalsIn(level), friends.size); assertEquals(end.toFeed, end.fed)
            for ((i, f) in friends.withIndex()) {
                assertTrue(f.need in 1..20 && f.inBowl == f.first, "a friend starts with only its first treats: $f")
                if (f.adding) { assertTrue(level >= 8 && i % 2 == 1, "sums come later, every other friend"); assertTrue(f.need <= CountFeed.sumMost(level) && f.first in 1 until f.need) }
                else assertTrue(f.need in CountFeed.range(level), "level $level asks for ${f.need}")
                if (i > 0) assertNotEquals(friends[i - 1].animal, f.animal, "a new friend each time")
                assertEquals(CountFeed.Likes[f.animal], f.treat)
            }
        }
        assertTrue(CountFeed.range(1).last <= 3 && CountFeed.range(2).last <= 5, "the first levels are tiny numbers")
        assertEquals(20, CountFeed.range(30).last); assertEquals(20, CountFeed.sumMost(40))
    }

    @Test fun playFreelyAndSave() {
        var s = CountFeed.new(9, false, 4)
        // Take treats in and out as you like; the ones there from the start of a sum stay.
        while (!s.adding) s = CountFeed.next(generateSequence(s) { CountFeed.add(it) }.first { CountFeed.full(it) }, s.seed + 1)
        s = s.copy(need = s.first + 3)   // room for one more and one back out before the bowl is full
        val first = s.first; repeat(5) { s = CountFeed.take(s) }; assertEquals(first, s.inBowl)
        s = CountFeed.add(s); assertEquals(first + 1, s.inBowl); s = CountFeed.take(s); assertEquals(first, s.inBowl)
        assertSame(s, CountFeed.next(s, 9), "a friend only moves on once fed")
        assertNotNull(CountFeed.hint(s)); assertTrue(CountFeed.line(s).contains("more makes"))
        // Endless never ends, at every size.
        for (pace in 0..2) { var e = CountFeed.new(1, true, 5, pace); repeat(40) { k ->
            while (!CountFeed.full(e)) e = CountFeed.add(e); e = CountFeed.next(e, 100 + k); assertFalse(CountFeed.won(e)); assertTrue(e.isUsable)
            assertTrue(e.need <= listOf(5, 10, 20)[pace]) }
            assertEquals(40, e.done) }
        val back = GameSaveJson.decodeFromString(CountFeedState.serializer(), GameSaveJson.encodeToString(CountFeedState.serializer(), s)); assertEquals(s, back)
    }

    @Test fun playOnScreen() {
        fun at(level: Int, inBowl: Int? = null, endless: Boolean = false, pace: Int = 1, adding: Boolean = false): String {
            var s = CountFeed.new(level, endless, 21, pace)
            if (adding) while (!s.adding) s = CountFeed.next(generateSequence(s) { CountFeed.add(it) }.first { CountFeed.full(it) }, s.seed + 3)
            if (inBowl != null) while (s.inBowl < inBowl.coerceAtMost(s.need - 1)) s = CountFeed.add(s)
            return GameSaveJson.encodeToString(CountFeedState.serializer(), s)
        }
        GameScreen("cf", game, false).use { s -> s.wait(1500); s.shot("start"); s.wait(3000); s.shot("start2")
            s.tap(.5f, .76f); s.wait(500); s.shot("tap1")
            s.drag(.5f, .76f, .5f, .55f, 500, hold = { s.shot("held") }); s.wait(600); s.shot("drop2")
            s.tap(.5f, .76f); s.wait(900); s.shot("eat1"); s.wait(900); s.shot("eat2"); s.wait(1500); s.shot("next") }
        GameScreen("cf6", game, false, level = 6, save = at(6, 7)).use { s -> s.wait(1500); s.shot("seven"); s.tap(.17f, .95f); s.wait(1500); s.shot("hint") }
        GameScreen("cf9", game, true, level = 9, save = at(9, adding = true)).use { s -> s.wait(1500); s.shot("adding") }
        GameScreen("cf20", game, false, level = 30, save = at(30, 14)).use { s -> s.wait(1500); s.shot("big") }
        GameScreen("cf", game, false, endless = true, save = at(1, 2, true, 2)).use { s -> s.wait(1500); s.shot("endless") }
        GameScreen("cf", game, false, 1280, 800, 1f, level = 4, save = at(4, 3)).use { s -> s.wait(1500); s.shot("desk") }
        GameScreen("cf", game, true, 2340, 1080, 2.75f, level = 5, save = at(5, 4)).use { s -> s.wait(1500); s.shot("side") }
        GameScreen("cf", game, false, 720, 1280, 2.1f, level = 3, save = at(3, 2)).use { s -> s.wait(1500); s.shot("small") }
        GameScreen("cf", game, false, 1600, 2560, 2f, level = 7, save = at(7, 5)).use { s -> s.wait(1500); s.shot("tablet") }
        GameScreen("cf", game, false, guide = true).use { s -> for (p in 0 until 4) { s.wait(1800); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
        val dir = System.getenv("SHOTS") ?: return
        val scene = androidx.compose.ui.ImageComposeScene(1200, 290, Density(1f)) { com.topgames.ui.CoverSheet(listOf(game)) }
        repeat(4) { scene.render(it * 100_000_000L) }; File(dir, "cf_cover.png").writeBytes(scene.render(500_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes); scene.close()
    }
}
