package com.topgames

import com.topgames.core.GameCatalog500
import com.topgames.core.games.ShelfSort
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.RoomKeep
import kotlin.test.*

class ShelfSortTest {
    @Test fun reversibleLevelsAndCompatibleSave() {
        val old = GameSaveJson.decodeFromString(RoomKeep.serializer(), """{"stars":2,"picks":[0,1]}""")
        assertEquals(RoomKeep(2, listOf(0, 1)), old)
        for (l in (1L..500L).toList() + listOf(1000000L, Long.MAX_VALUE)) {
            val path = mutableListOf<Pair<Int,Int>>()
            var b = ShelfSort.deal(l) { a, z -> path += a to z }
            assertTrue(ShelfSort.valid(b, l))
            assertFalse(ShelfSort.cleared(b))
            assertEquals(b, ShelfSort.deal(l))
            assertEquals(b, ShelfSort.move(b, 0, 0))
            assertEquals(b, ShelfSort.move(b, -1, 1))
            val progress = old.copy(shelfLevel = l, shelves = b)
            val saved = GameSaveJson.encodeToString(RoomKeep.serializer(), progress)
            assertEquals(progress, GameSaveJson.decodeFromString(RoomKeep.serializer(), saved))
            for ((a, z) in path.asReversed()) {
                assertFalse(ShelfSort.cleared(b))
                b = ShelfSort.move(b, z, a)
            }
            assertTrue(ShelfSort.cleared(b))
        }
    }

    @Test fun playTwoShelvesAndSpendAStar() {
        val game = GameCatalog500.fromId("room_makeover_match")
        SportScreen("shelf", game, w = 393, h = 852, density = 1f).use { v ->
            fun tap(text: String) {
                val centre = assertNotNull(v.textCentre(text), text)
                v.tap(centre.x / 393, centre.y / 852)
                v.wait(450)
            }
            fun progress() = GameSaveJson.decodeFromString(RoomKeep.serializer(),
                assertNotNull(v.store.loadGameJson("${game.id}__kept")))
            v.wait(600)
            tap("Room")
            v.shot("menu")
            tap("Shelf sort")
            for (level in 1..2) {
                val steps = mutableListOf<Pair<Int, Int>>()
                val board = ShelfSort.deal(level.toLong()) { a, z -> steps += a to z }
                v.shot("level$level")
                fun row(i: Int) {
                    val centre = assertNotNull(v.descriptionCentre("Shelf ${i+1},"), "row $i")
                    v.tap(centre.x / 393, centre.y / 852)
                }
                val moves = steps.asReversed()
                row(moves.first().second)
                row(moves.first().first)
                v.wait(420)
                tap("Undo")
                assertEquals(board, progress().shelves)
                for ((from, to) in moves) {
                    row(to)
                    row(from)
                    v.wait(410)
                }
                v.shot("win$level")
                assertEquals(level + 1L, progress().shelfLevel)
                assertEquals(level, progress().stars)
                assertTrue(progress().shelves.isEmpty())
                if (level == 1) tap("Next shelf")
            }
            tap("Decorate room")
            v.shot("styles")
            val picture = assertNotNull(v.descriptionCentre(com.topgames.ui.games.RoomParts.Styles[0][0] + " wallpaper"))
            v.tap(picture.x / 393, picture.y / 852)
            v.wait(1600)
            assertEquals(1, progress().stars)
            assertEquals(listOf(0), progress().picks)
            v.shot("decorated")
        }
    }
}
