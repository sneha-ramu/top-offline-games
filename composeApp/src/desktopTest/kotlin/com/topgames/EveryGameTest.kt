package com.topgames

import com.topgames.core.*
import com.topgames.ui.games.Rebuilts
import kotlin.random.Random
import kotlin.test.*

/**
 * Plays every game with a clumsy finger: random taps and drags in light and dark, Levels and Endless, phone and wide screen.
 * Then leaves, comes back and carries on. Nothing may fail. GAMES=id,id limits it; ALL=1 also takes games not rebuilt yet.
 */
class EveryGameTest {
    @Test fun namesAndIdsAreUnique() {
        val games = GameCatalog500.uniqueGames
        assertEquals(games.size, games.map { it.id }.toSet().size)
        assertEquals(games.size, games.map { it.title }.toSet().size)
        assertEquals(emptySet(), Rebuilts.keys - games.map { it.id }.toSet(), "rebuilt games missing from the list of games")
    }

    @Test fun clumsyFingerBreaksNothing() {
        val only = System.getenv("GAMES")?.split(",")?.toSet(); val all = System.getenv("ALL") == "1"
        val faults = ArrayList<String>()
        for (g in GameCatalog500.uniqueGames.filter { if (only != null) it.id in only else all || it.id in Rebuilts || it.id in setOf("gem_crush", "block_clear", "european_roulette") }) {
            for ((n, way) in listOf("levels", "endless dark", "wide").withIndex()) {
                val r = Random(g.id.hashCode() + n); val wide = n == 2
                fun open(keep: Boolean) = GameScreen("every", g, dark = n == 1, w = if (wide) 1100 else 400, h = if (wide) 700 else 860, density = 1f, level = if (wide) 12 else 1, keep = keep, endless = n == 1)
                fun play(s: GameScreen, times: Int) = repeat(times) {
                    val x = r.nextFloat() * .94f + .03f; val y = r.nextFloat() * .8f + .16f
                    if (r.nextInt(3) == 0) s.drag(x, y, r.nextFloat() * .9f + .05f, r.nextFloat() * .78f + .18f, 120) else s.tap(x, y)
                }
                try {
                    open(false).use { play(it, 30); it.store.onAppBackgrounded() }
                    open(true).use { play(it, 8) }
                } catch (e: Throwable) {
                    faults += "${g.id} ($way): $e at ${e.stackTrace.firstOrNull { it.className.startsWith("com.topgames") }}"
                }
            }
            println("played ${g.id}")
        }
        assertEquals(emptyList(), faults, faults.joinToString("\n"))
    }
}
