package com.topgames

import com.topgames.core.GameCatalog500
import com.topgames.core.games.BalloonState
import com.topgames.core.games.DinoState
import com.topgames.core.games.PizzaState
import com.topgames.core.games.SpotterState
import com.topgames.core.games.CascadeState
import com.topgames.core.games.SorterState
import com.topgames.core.games.ZooState
import com.topgames.ui.GameSaveJson
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class ToddlerHintTest {
    private fun repeatHint(id: String, readHints: (String) -> Int) {
        val game = assertNotNull(GameCatalog500.byId(id))
        SportScreen(id, game, w = 360, h = 760, density = 1f).use { screen ->
            screen.wait(1200)
            val button = assertNotNull(screen.textCentre("Hint"))
            repeat(2) { screen.tap(button.x / 360, button.y / 760) }
            screen.store.onAppBackgrounded()
            val saved = assertNotNull(screen.store.loadGameJson(screen.store.saveSlotFor(id)))
            assertEquals(1, readHints(saved), "A repeated tap on a visible hint must only count once")
        }
    }

    @Test fun sorterHintOnlyCountsOnce() = repeatHint("kids_shape_sorter") {
        GameSaveJson.decodeFromString(SorterState.serializer(), it).hints
    }

    @Test fun zooHintOnlyCountsOnce() = repeatHint("kids_memory_zoo") {
        GameSaveJson.decodeFromString(ZooState.serializer(), it).hints
    }

    @Test fun balloonHintOnlyCountsOnce() = repeatHint("kids_balloon_pop") {
        GameSaveJson.decodeFromString(BalloonState.serializer(), it).hints
    }

    @Test fun dinoHintOnlyCountsOnce() = repeatHint("kids_dino_dig") {
        GameSaveJson.decodeFromString(DinoState.serializer(), it).hints
    }

    @Test fun pizzaHintOnlyCountsOnce() = repeatHint("kids_pizza_chef") {
        GameSaveJson.decodeFromString(PizzaState.serializer(), it).hints
    }

    @Test fun spotterHintOnlyCountsOnce() = repeatHint("kids_spot_difference") {
        GameSaveJson.decodeFromString(SpotterState.serializer(), it).hints
    }

    @Test fun cascadeHintOnlyCountsOnce() = repeatHint("wooden_dominoes_zen") {
        GameSaveJson.decodeFromString(CascadeState.serializer(), it).hints
    }

    @Test fun largeTextLeavesHintAndAdultsOnScreenInShortLandscape() {
        val prompts = mapOf(
            "kids_animal_piano" to "Tap the glowing key with the bouncing ball on it.",
            "kids_memory_zoo" to "Tap the two glowing cards to find a pair."
        )
        for ((id, prompt) in prompts) {
            val game = assertNotNull(GameCatalog500.byId(id))
            for ((width, height) in listOf(740 to 360, 690 to 320)) {
                SportScreen(id, game, w = width, h = height, density = 1f, fontScale = 1.5f).use { screen ->
                    screen.wait(800)
                    for (label in listOf("Hint", "Adults")) {
                        val at = assertNotNull(screen.textCentre(label), "$id needs $label at $width x $height")
                        assertTrue(at.x in 1f..(width - 1f) && at.y in 1f..(height - 1f),
                            "$id $label at $at outside $width x $height")
                    }
                    val hint = assertNotNull(screen.textCentre("Hint"))
                    screen.tap(hint.x / width, hint.y / height)
                    screen.wait(480)
                    assertNotNull(screen.textCentre(prompt), "$id hint did not open at $width x $height")
                }
            }
        }
    }
}
