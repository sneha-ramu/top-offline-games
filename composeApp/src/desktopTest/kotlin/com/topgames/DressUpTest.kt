package com.topgames

import androidx.compose.ui.unit.Density
import com.topgames.core.*
import com.topgames.core.games.DressState
import com.topgames.core.games.DressUp
import com.topgames.ui.GameSaveJson
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.*

class DressUpTest {
    private val game get() = GameCatalog500.byId("penalty_kick")!!.copy(id = "kids_bear_dressup", title = "Dress the Bear", subtitle = "Dress up for sun, rain and snow")

    @Test fun wardrobeOpensByPlayingAndKeepsEveryOutfit() {
        var s = DressUp.start(1, false)
        assertTrue(s.isUsable); assertEquals(DressUp.BEAR, s.friend); assertEquals(2, DressUp.outfit(s).size, "the bear starts in a top and a hat")
        assertEquals(DressUp.Starters.toSet(), DressUp.items(s)); assertEquals(listOf(DressUp.BEAR), DressUp.friends(s))
        // Something new opens every level until all is open, then colours, then presents. Never runs out.
        var seen = DressUp.items(s).size + DressUp.friends(s).size
        for (level in 2..40) {
            while (!DressUp.levelDone(s)) s = DressUp.touch(s)
            val code = DressUp.nextOpen(s)
            s = DressUp.atLevel(s, level); assertFalse(DressUp.levelDone(s), "a new level starts from nothing")
            val now = DressUp.items(s).size + DressUp.friends(s).size
            if (code >= 0) { assertEquals(seen + 1, now, "level $level opens one thing"); assertTrue(code >= 100 && code - 100 in DressUp.friends(s) || code in DressUp.items(s)) }
            else assertTrue(code == -1 || code == -2)
            seen = now; assertTrue(DressUp.need(level) in 10..36)
        }
        assertEquals(DressUp.Items.size, DressUp.items(s).size); assertEquals(9, DressUp.friends(s).size); assertEquals(DressUp.COLOURS, DressUp.colours(s))
        assertEquals(-2, DressUp.nextOpen(s), "after everything, a present each time")
        // Endless opens everything at once.
        val e = DressUp.start(1, true); assertEquals(DressUp.Items.size, DressUp.items(e).size); assertFalse(DressUp.levelDone(e.copy(play = 999)))
    }

    @Test fun dressFreelyAndSave() {
        var s = DressUp.start(1, false)
        // A locked piece does nothing; an open one replaces whatever is in its place.
        assertSame(s, DressUp.wear(s, 16)); s = DressUp.wear(s, 2)
        assertEquals(listOf(2, 11), DressUp.outfit(s).map { it.item }.sorted(), "the rain hat took the sun hat's place")
        s = DressUp.recolour(s, DressUp.HEAD); assertEquals(1, DressUp.outfit(s).first { it.slot == DressUp.HEAD }.colour)
        s = DressUp.recolour(s, DressUp.HEAD); assertEquals(0, DressUp.outfit(s).first { it.slot == DressUp.HEAD }.colour, "colours go round")
        assertSame(s, DressUp.recolour(s, DressUp.FEET), "nothing on the feet to colour")
        // Suits the weather: rain hat and raincoat in the rain.
        s = DressUp.weather(s, 1); assertFalse(DressUp.ready(s)); s = DressUp.wear(s, 12); assertTrue(DressUp.ready(s))
        assertEquals(0, DressUp.weather(s, 5).weather); assertEquals(4, DressUp.weather(s, -1).weather)
        // Every friend keeps its own clothes.
        val all = s.copy(level = 30); val bunny = DressUp.friend(all, 10); assertEquals(10, bunny.friend); assertTrue(DressUp.outfit(bunny).isEmpty())
        val dressedBunny = DressUp.wear(bunny, 22); val back = DressUp.friend(dressedBunny, DressUp.BEAR)
        assertEquals(DressUp.outfit(s), DressUp.outfit(back)); assertEquals(listOf(22), DressUp.outfit(DressUp.friend(back, 10)).map { it.item })
        assertSame(s, DressUp.friend(s, 10), "a friend that has not come yet cannot be chosen")
        // Off, clear, photos (twelve kept, newest first).
        assertTrue(DressUp.outfit(DressUp.takeOff(s, DressUp.HEAD)).none { it.slot == DressUp.HEAD }); assertTrue(DressUp.outfit(DressUp.clear(s)).isEmpty())
        var p = s; repeat(15) { p = DressUp.snap(p) }; assertEquals(12, p.photos.size); assertEquals(15, p.photos.first().n); assertEquals(15, p.shots)
        assertEquals(DressUp.outfit(s), p.photos.first().worn)
        // Saved exactly, and broken saves are refused.
        val json = GameSaveJson.encodeToString(DressState.serializer(), p); assertEquals(p, GameSaveJson.decodeFromString(DressState.serializer(), json))
        assertFalse(p.copy(weather = 9).isUsable)
        assertFalse(p.copy(outfits = listOf(com.topgames.core.games.DressOutfit(11, listOf(com.topgames.core.games.DressWorn(DressUp.FEET, 0))))).isUsable)
        // Moving up a level keeps the wardrobe.
        val up = DressUp.atLevel(p, 2); assertEquals(DressUp.outfit(p), DressUp.outfit(up)); assertEquals(p.photos, up.photos); assertEquals(p.play, up.playAtLevel)
    }

    /** Opens the game with a saved wardrobe [s] at [level]. */
    private fun dressed(name: String, dark: Boolean, s: DressState, level: Int, endless: Boolean = false, w: Int = 1080, h: Int = 2340, d: Float = 2.75f): GameScreen {
        GameScreen(name, game, dark, level = level, endless = endless).close()
        LocalVaultStorage().saveSlot("${game.id}__kept", GameSaveJson.encodeToString(DressState.serializer(), s))
        return GameScreen(name, game, dark, w, h, d, level = level, keep = true, endless = endless)
    }

    @Test fun friendsDrawerIsValidWhenReturningToAnOutfit() {
        val first = DressUp.start(12, false)
        val friend = DressUp.friends(first).first { it != first.friend }
        val changed = DressUp.friend(first, friend).copy(tab = DressUp.FRIENDS_TAB)
        val json = GameSaveJson.encodeToString(DressState.serializer(), changed)
        val restored = GameSaveJson.decodeFromString(DressState.serializer(), json)
        assertTrue(restored.isUsable)
        assertEquals(friend, restored.friend)
        assertFalse(restored.copy(tab = DressUp.FRIENDS_TAB + 1).isUsable)
    }

    @Test fun playOnScreen() {
        val tabY = .662f; val cardY = .7555f
        GameScreen("du", game, false).use { s -> s.wait(1500); s.shot("start"); s.wait(3200); s.shot("start2")
            s.tap(.108f, tabY); s.wait(300); s.tap(.572f, cardY); s.wait(500); s.shot("hat")
            s.tap(.572f, cardY); s.wait(500); s.shot("colour")
            s.tap(.218f, .374f); s.wait(900); s.shot("rain")
            s.tap(.444f, tabY); s.wait(300); s.tap(.5f, cardY); s.wait(700); s.shot("twirl"); s.wait(1500)
            s.tap(.135f, .947f); s.wait(200); s.shot("flash"); s.wait(900); s.shot("photo"); s.wait(1600); s.shot("pinned")
            s.tap(.556f, tabY); s.wait(300); s.drag(.356f, cardY, .5f, .5f, 500, hold = { s.shot("drag") }); s.wait(600); s.shot("dropped")
            s.tap(.89f, tabY); s.wait(400); s.shot("friends")
            s.tap(.62f, .947f); s.wait(600); s.shot("hint") }
        // Later levels: more clothes and friends, snow and night.
        var w = DressUp.start(12, false)
        for (k in listOf(1, 8, 13, 16, 22)) w = DressUp.wear(w, k)
        w = DressUp.snap(DressUp.weather(w, 2)); w = DressUp.snap(DressUp.weather(DressUp.wear(DressUp.friend(w, 10), 23), 4)); w = DressUp.friend(w, DressUp.BEAR)
        dressed("du12", false, w, 12).use { s -> s.wait(1500); s.shot("snow"); s.tap(.89f, .662f); s.wait(400); s.shot("friends") }
        dressed("du12", true, DressUp.friend(w, 10).copy(weather = 4), 12).use { s -> s.wait(1500); s.shot("night") }
        dressed("du", false, DressUp.weather(w, 3), 1, endless = true).use { s -> s.wait(1500); s.shot("endless") }
        dressed("du", false, w.copy(weather = 1), 5, w = 1280, h = 800, d = 1f).use { s -> s.wait(1500); s.shot("desk") }
        dressed("du", true, w, 6, w = 2340, h = 1080).use { s -> s.wait(1500); s.shot("side") }
        dressed("du", false, w.copy(weather = 0), 3, w = 720, h = 1280, d = 2.1f).use { s -> s.wait(1500); s.shot("small") }
        dressed("du", false, w.copy(weather = 2), 7, w = 1600, h = 2560, d = 2f).use { s -> s.wait(1500); s.shot("tablet") }
        GameScreen("du", game, false, guide = true).use { s -> for (p in 0 until 4) { s.wait(1900); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
        val dir = System.getenv("SHOTS") ?: return
        val scene = androidx.compose.ui.ImageComposeScene(1200, 290, Density(1f)) { com.topgames.ui.CoverSheet(listOf(game)) }
        repeat(4) { scene.render(it * 100_000_000L) }; File(dir, "du_cover.png").writeBytes(scene.render(500_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes); scene.close()
    }
}
