package com.topgames

import com.topgames.core.GameCatalog500
import com.topgames.core.games.BusJamRules
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class BusJamProgressTest {
    /** The solver only chooses the vehicle. Every move and level transition goes through the live screen. */
    @Test fun firstTwoParksByTouch() {
        val game = GameCatalog500.fromId("bus_jam_escape")
        SportScreen("parks", game, w = 393, h = 852, density = 1f).use { screen ->
            for (level in 1..2) {
                var plan = BusJamRules.new(level, false, 0)
                val unit = minOf(366f / (maxOf(plan.w, 5) + 2.4f), 584f / (7.2f + plan.h))
                screen.shot("start$level")
                while (!BusJamRules.done(plan)) {
                    val id = assertNotNull(BusJamRules.hint(plan))
                    val car = plan.cars[id]
                    val x = 196.5f + (car.x + .5f - plan.w / 2f) * unit
                    val y = 475f + (car.y + .5f - plan.h / 2f + 2.25f) * unit
                    screen.tap(x / 393, y / 852)
                    plan = BusJamRules.tap(plan, id, ArrayList())
                    screen.wait(520)
                    if (plan.moves == 2) screen.shot("moving$level")
                }
                for (i in 1..32) {
                    if (screen.store.state.value.activeOutcome != null) break
                    screen.wait(500)
                }
                screen.shot("win$level")
                assertEquals(level + 1, screen.store.statsFor(game).currentLevel)
                screen.wait(3400)
                screen.shot("card$level")
                val next = assertNotNull(screen.textCentre("Next level"))
                screen.tap(next.x / 393, next.y / 852)
                assertNull(screen.store.state.value.activeOutcome)
                screen.wait(550)
            }
            screen.shot("start3")
        }
    }
}
