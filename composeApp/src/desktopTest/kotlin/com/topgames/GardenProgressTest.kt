package com.topgames

import com.topgames.core.GameCatalog500
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class GardenProgressTest {
    @Test fun undoAfterResumingABoardKeepsHintCost() {
        val game = GameCatalog500.fromId("bus_jam_escape")
        for (endless in listOf(false, true)) {
            val original = BusJamRules.new(3, endless, 5)
            val moved = BusJamRules.tap(original, assertNotNull(BusJamRules.hint(original)), ArrayList()).copy(hints = 1)
            val codec = BusJamState.serializer()
            SportScreen("garden-resume-$endless", game, w = 393, h = 852, density = 1f,
                level = 3, endless = endless, save = GameSaveJson.encodeToString(codec, moved)).use { screen ->
                screen.shot("resumed")
                val undo = assertNotNull(screen.textCentre("Undo"))
                screen.tap(undo.x / 393, undo.y / 852)
                screen.wait(460)
                screen.shot("undo")
                val saved = assertNotNull(screen.store.loadGameJson(screen.store.saveSlotFor(game.id)))
                val after = GameSaveJson.decodeFromString(codec, saved)
                assertEquals(0, after.moves, "Undo should still work after returning")
                assertEquals(original.copy(undos = 1, hints = 1), after)
            }
        }
    }

    @Test fun resumingDuringAnEndlessCelebrationOpensOneFreshGarden() {
        val game = GameCatalog500.fromId("kids_bug_hunt")
        var garden = BugHunt.new(1, true, 47, gardens = 2)
        while (!BugHunt.done(garden)) garden = BugHunt.lift(garden, BugHunt.hint(garden))
        val codec = BugHuntState.serializer()
        val save = GameSaveJson.encodeToString(codec, garden)
        SportScreen("garden-resume", game, w = 360, h = 740, density = 1f, endless = true, save = save).use { v ->
            v.wait(900)
            v.shot("endless")
            v.store.onAppBackgrounded()
            val json = assertNotNull(v.store.loadGameJson(v.store.saveSlotFor(game.id)))
            val next = GameSaveJson.decodeFromString(codec, json)
            assertEquals(3, next.gardens)
            assertFalse(BugHunt.done(next))
            assertEquals(3, v.store.statsFor(game).bestScore)
        }
    }

    @Test fun earlierEndlessParksStayOutsideUndoHistory() {
        var board = BusJamRules.new(1, true, 12)
        repeat(4) {
            val initial = board
            while (!BusJamRules.done(board)) {
                board = BusJamRules.tap(board, assertNotNull(BusJamRules.hint(board)), ArrayList())
                if (!BusJamRules.done(board)) {
                    val history = BusJamRules.undoHistory(board)
                    assertEquals(initial, history.first())
                    assertEquals(board.moves - initial.moves, history.size)
                }
            }
            assertEquals(board.queue.size, board.served)
            board = BusJamRules.nextRound(board)
            assertTrue(BusJamRules.undoHistory(board).isEmpty())
        }
    }

    @Test fun everyGardenOffersALiftableStone() {
        for (seed in 1..80) for (level in 1..10) {
            val garden = BugHunt.new(level, false, seed)
            assertTrue(garden.covers.any { it.kind == 1 }, "No stone at level $level, seed $seed")
        }
    }
}
