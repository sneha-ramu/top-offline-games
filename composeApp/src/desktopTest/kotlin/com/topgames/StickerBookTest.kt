package com.topgames

import androidx.compose.ui.unit.Density
import com.topgames.core.*
import com.topgames.core.games.StickerBook
import com.topgames.core.games.StickerBookState
import com.topgames.ui.GameSaveJson
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.*

class StickerBookTest {
    private val game get() = GameCatalog500.byId("penalty_kick")!!.copy(id = "kids_sticker_scenes", title = "Sticker Scenes", subtitle = "Stick stickers anywhere")

    @Test fun pagesOpenByPlayingAndAreKeptExactly() {
        var s = StickerBookState(level = 1)
        assertEquals(1, StickerBook.open(s)); assertSame(s, StickerBook.scene(s, 1), "the sea is not open yet")
        assertSame(s, StickerBook.place(s, 20, .5f, .5f), "a sea sticker is not in the farm tray")
        s = StickerBook.place(s, 2, .3f, .6f); s = StickerBook.place(s, 34, 2f, -1f)
        assertEquals(listOf(2, 34), StickerBook.page(s).map { it.kind }); assertEquals(1f, StickerBook.page(s)[1].x); assertEquals(0f, StickerBook.page(s)[1].y)
        val id = StickerBook.page(s)[0].id
        s = StickerBook.flip(s, id); assertTrue(StickerBook.page(s).first { it.id == id }.flip)
        s = StickerBook.move(s, id, .7f, .8f); assertEquals(.7f, StickerBook.page(s).first { it.id == id }.x)
        assertEquals(id, StickerBook.page(s).last().id, "a moved sticker comes to the front")
        s = StickerBook.remove(s, id); assertEquals(1, StickerBook.page(s).size)
        // A full page lets the oldest go.
        var f = s; repeat(60) { f = StickerBook.place(f, StickerBook.Trays[0][it % 12], .5f, .5f) }; assertEquals(StickerBook.MOST, StickerBook.page(f).size); assertTrue(f.isUsable)
        // Each level opens one more page; the pages keep their stickers.
        for (level in 2..12) { while (!StickerBook.levelDone(s)) s = StickerBook.touch(s); s = StickerBook.atLevel(s, level); assertFalse(StickerBook.levelDone(s))
            assertEquals(level.coerceAtMost(StickerBook.SCENES), StickerBook.open(s)); s = StickerBook.scene(s, StickerBook.open(s) - 1); s = StickerBook.place(s, StickerBook.Trays[s.scene][level % 12], .4f, .5f) }
        assertEquals(-1, StickerBook.nextOpen(s)); assertEquals(StickerBook.SCENES, s.pages.size)
        assertEquals(1, StickerBook.page(s, 0).size, "the farm page is still as it was")
        val back = GameSaveJson.decodeFromString(StickerBookState.serializer(), GameSaveJson.encodeToString(StickerBookState.serializer(), s)); assertEquals(s, back); assertTrue(back.isUsable)
        assertFalse(s.copy(scene = 7).isUsable); assertFalse(s.copy(nextId = 1).isUsable)
        assertEquals(StickerBook.SCENES, StickerBook.open(StickerBookState(endless = true))); assertFalse(StickerBook.levelDone(StickerBookState(endless = true, play = 999)))
        for (tray in StickerBook.Trays) { assertEquals(12, tray.size); assertEquals(12, tray.toSet().size); assertTrue(tray.all { it in 0 until StickerBook.KINDS }) }
    }

    private fun opened(name: String, dark: Boolean, s: StickerBookState, level: Int, endless: Boolean = false, w: Int = 1080, h: Int = 2340, d: Float = 2.75f): GameScreen {
        GameScreen(name, game, dark, level = level, endless = endless).close()
        LocalVaultStorage().saveSlot("${game.id}__kept", GameSaveJson.encodeToString(StickerBookState.serializer(), s))
        return GameScreen(name, game, dark, w, h, d, level = level, keep = true, endless = endless)
    }

    @Test fun playOnScreen() {
        val slots = listOf(.131f, .279f, .427f, .574f, .721f, .869f); val row0 = .746f
        GameScreen("sb", game, false).use { s -> s.wait(1500); s.shot("start"); s.wait(3000); s.shot("empty")
            s.tap(slots[0], row0); s.wait(500); s.tap(slots[1], row0); s.wait(500); s.shot("tapped")
            s.drag(slots[2], row0, .3f, .45f, 500, hold = { s.shot("drag") }); s.wait(500); s.shot("dropped")
            s.tap(.3f, .45f); s.wait(300); s.shot("flip")
            s.drag(.3f, .45f, .62f, .42f, 400); s.wait(400); s.shot("moved")
            s.drag(.62f, .42f, .5f, .8f, 400); s.wait(500); s.shot("removed")
            s.tap(.19f, .947f); s.wait(300); s.shot("dance")
            s.tap(.5f, .947f); s.wait(900); s.shot("hint") }
        fun book(level: Int, scene: Int): StickerBookState { var b = StickerBookState(level = level)
            for (sc in 0 until StickerBook.SCENES) { b = b.copy(scene = sc, level = 6); for (k in 0 until 7) b = StickerBook.place(b, StickerBook.Trays[sc][k], .12f + .13f * k, .35f + .5f * ((k * 37) % 10) / 10f) }
            return b.copy(level = level, scene = scene, play = 0, playAtLevel = 0) }
        opened("sb2", false, book(2, 1), 2).use { s -> s.wait(1500); s.shot("sea") }
        opened("sb3", true, book(3, 2), 3).use { s -> s.wait(1500); s.shot("space") }
        opened("sb4", false, book(4, 3), 4).use { s -> s.wait(1500); s.shot("city") }
        opened("sb5", false, book(5, 4), 5).use { s -> s.wait(1500); s.shot("jungle") }
        opened("sb6", true, book(6, 5), 6).use { s -> s.wait(1500); s.shot("snow") }
        opened("sb", false, book(1, 0), 1, endless = true).use { s -> s.wait(1500); s.shot("endless") }
        opened("sb", false, book(4, 1), 4, w = 1280, h = 800, d = 1f).use { s -> s.wait(1500); s.shot("desk") }
        opened("sb", true, book(3, 0), 3, w = 2340, h = 1080).use { s -> s.wait(1500); s.shot("side") }
        opened("sb", false, book(2, 0), 2, w = 720, h = 1280, d = 2.1f).use { s -> s.wait(1500); s.shot("small") }
        opened("sb", false, book(5, 3), 5, w = 1600, h = 2560, d = 2f).use { s -> s.wait(1500); s.shot("tablet") }
        GameScreen("sb", game, false, guide = true).use { s -> for (p in 0 until 4) { s.wait(1900); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
        val dir = System.getenv("SHOTS") ?: return
        val scene = androidx.compose.ui.ImageComposeScene(1200, 290, Density(1f)) { com.topgames.ui.CoverSheet(listOf(game)) }
        repeat(4) { scene.render(it * 100_000_000L) }; File(dir, "sb_cover.png").writeBytes(scene.render(500_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes); scene.close()
    }
}
