package com.topgames

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import com.topgames.core.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.TopOfflineGamesApp
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.*

/** Plays the real screen with real touches: swap, save, leave, come back, win. Set SHOTS=dir to keep pictures. */
class SugarPopScreenTest {
    private class Player(val store: TopGamesStore, w: Int, h: Int, val d: Float) {
        val scene = ImageComposeScene(w, h, Density(d)) { TopOfflineGamesApp(store) }
        var now = 0L
        fun run(ms: Int) = repeat(ms / 16) { now += 16_000_000L; scene.render(now).close(); Thread.sleep(8) }
        fun shot(name: String) {
            val dir = System.getenv("SHOTS") ?: return
            now += 16_000_000L
            File(dir, "$name.png").writeBytes(scene.render(now).encodeToData(EncodedImageFormat.PNG)!!.bytes)
        }
        fun drag(a: Offset, b: Offset) {
            scene.sendPointerEvent(PointerEventType.Press, a); run(32)
            for (k in 1..5) { scene.sendPointerEvent(PointerEventType.Move, a + (b - a) * (k / 5f)); run(16) }
            scene.sendPointerEvent(PointerEventType.Release, b)
        }
    }

    private fun store() = run {
        DesktopVaultTestControl.inMemoryOnlyForTests = true
        DesktopVaultTestControl.muteAudioForTests = true
        DesktopVaultTestControl.clearMemory()
        TopGamesStore().also { it.finishSplash(); it.completeOnboarding(); it.markGuideSeen(GameId.GEM_CRUSH.id) }
    }

    private val sugar = GameCatalog500.fromLegacy(GameId.GEM_CRUSH)
    private fun saved(s: TopGamesStore) = s.loadGameJson(sugar.id)?.let { GameSaveJson.decodeFromString(SugarPopState.serializer(), it) }

    @Test fun aSwipePlaysSavesAndResumesExactly() {
        val s = store(); s.openVaultGame(sugar)
        val p = Player(s, 1080, 2340, 2.75f)
        p.run(300); p.shot("sugar_0_enter"); p.run(1500); p.shot("sugar_1_start")
        val start = assertNotNull(saved(s), "a new game must be saved straight away")
        // Find the board on screen from the layout maths used by the game.
        val (a, z) = assertNotNull(SugarPopEngine.bestMove(start.board))
        val cell = cellOn(p); val o = originOn(p, cell)
        fun at(i: Int) = Offset(o.x + (i % 7 + .5f) * cell, o.y + (i / 7 + .5f) * cell)
        p.drag(at(a), at(z)); p.run(230); p.shot("sugar_2_pop"); p.run(260); p.shot("sugar_3_fall"); p.run(6000); p.shot("sugar_4_after")
        val after = assertNotNull(saved(s))
        assertEquals(start.movesLeft - 1, after.movesLeft, "one swipe must use exactly one move")
        assertTrue(after.score > 0)
        // Leave, then come back.
        s.openHome(); p.run(400); assertTrue(s.hasSavedGame(sugar.id))
        s.openVaultGame(sugar); p.run(1200); p.shot("sugar_5_resumed")
        assertEquals(after, saved(s), "coming back must restore the exact board, score and moves")
        p.scene.close()
    }

    @Test fun endlessAndLevelsEachWaitForYou() {
        val s = store(); s.openVaultGame(sugar)
        val p = Player(s, 1080, 2340, 2.75f); p.run(1800)
        val level = assertNotNull(saved(s)); assertFalse(level.endless)
        s.setEndless(sugar.id, true); p.run(1200); p.shot("sugar_9_endless_start"); p.run(2200)
        fun endless() = s.loadGameJson(s.saveSlotFor(sugar.id))?.let { GameSaveJson.decodeFromString(SugarPopState.serializer(), it) }
        val start = assertNotNull(endless()); assertTrue(start.endless)
        val (a, z) = assertNotNull(SugarPopEngine.bestMove(start.board))
        val cell = cellOn(p); val o = originOn(p, cell)
        fun at(i: Int) = Offset(o.x + (i % 7 + .5f) * cell, o.y + (i / 7 + .5f) * cell)
        p.drag(at(a), at(z)); p.run(7000); p.shot("sugar_9_endless")
        val after = assertNotNull(endless()); assertTrue(after.score > 0)
        assertEquals(level, saved(s), "playing endless must not touch the level")
        s.openHome(); p.run(600); p.shot("sugar_9_home"); assertTrue(s.hasSavedGame(sugar.id))
        s.openVaultGame(sugar); p.run(1200); assertEquals(after, endless(), "endless must carry on exactly")
        s.setEndless(sugar.id, false); p.run(900); assertEquals(level, saved(s)); p.shot("sugar_9_back_to_levels")
        p.scene.close()
        for ((name, w, h, d) in listOf(Size4("small", 720, 1280, 2f), Size4("desktop", 1440, 900, 1f), Size4("landscape", 1600, 720, 2f))) {
            s.setEndless(sugar.id, name != "small"); s.openVaultGame(sugar)
            Player(s, w, h, d).let { it.run(1600); it.shot("sugar_9_$name"); it.scene.close() }
        }
    }
    private data class Size4(val n: String, val w: Int, val h: Int, val d: Float)

    @Test fun winningClearsTheSaveAndMovesUpALevel() {
        val s = store()
        val near = SugarPopEngine.newGame(1, 5).copy(score = SugarPopEngine.levelFor(1).targetScore - 10)
        s.openVaultGame(sugar)
        s.saveGameJson(sugar.id, s.state.value.gameSessionKey, GameSaveJson.encodeToString(SugarPopState.serializer(), near))
        val p = Player(s, 1080, 2340, 2.75f); p.run(900)
        val (a, z) = SugarPopEngine.bestMove(near.board)!!
        val cell = cellOn(p); val o = originOn(p, cell)
        fun at(i: Int) = Offset(o.x + (i % 7 + .5f) * cell, o.y + (i / 7 + .5f) * cell)
        p.drag(at(a), at(z)); p.run(1500)
        repeat(6) { p.run(260); p.shot("sugar_6_finale_$it") }
        p.run(7000); p.shot("sugar_7_win")
        assertEquals(OutcomeKind.WIN, s.state.value.activeOutcome?.kind)
        assertEquals(2, s.statsFor(GameId.GEM_CRUSH).currentLevel)
        assertFalse(s.hasSavedGame(sugar.id), "a finished level must not be offered as resume")
        p.scene.close()
    }

    @Test fun otherLayouts() {
        for ((name, level, w, h, d) in listOf(L("small", 2, 720, 1280, 2f), L("frost", 3, 1080, 2340, 2.75f), L("desktop", 5, 1440, 900, 1f), L("tablet", 6, 1600, 2560, 2f))) {
            val s = store()
            repeat(level - 1) { s.recordWin(GameId.GEM_CRUSH, 100) }
            s.openVaultGame(sugar)
            val p = Player(s, w, h, d); p.run(1600); p.shot("sugar_8_$name"); p.scene.close()
        }
    }
    private data class L(val n: String, val lv: Int, val w: Int, val h: Int, val d: Float)

    // The board's description is exposed to accessibility, so its position is read the way a screen reader would.
    private fun node(p: Player) = p.scene.semanticsOwnersCompat()
    private fun cellOn(p: Player) = node(p).width / 7f
    private fun originOn(p: Player, cell: Float) = node(p).topLeft
}
