package com.topgames

import com.topgames.core.GameCatalog500
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class FarmGestureTest {
    private val game = GameCatalog500.byId("township_farm_city")!!
    private fun town(v: SportScreen): FarmState {
        v.store.onAppBackgrounded()
        val raw = assertNotNull(v.store.loadGameJson(game.id))
        return GameSaveJson.decodeFromString(FarmState.serializer(),raw)
    }

    @Test fun swipeAcrossTheHeadsOfTheWheat() {
        SportScreen("field-wheat",game,w=390,h=832,density=1f).use { v ->
            val c = assertNotNull(v.descriptionCentre("Town map"))
            v.shot("start")
            v.drag((c.x-30)/390f,(c.y-24)/832f,(c.x+30)/390f,(c.y+6)/832f,288)
            v.wait(704)
            v.shot("reaped")
            val s = town(v)
            assertEquals(6, s.barn[0], "Swipe should reach all three wheat plants")
            assertTrue(s.things.none { it.crop == 1 }, "Reaping must not sow on the same swipe")
        }
    }

    @Test fun collectAtTheFloatingBreadIcon() {
        val base = FarmTown.new(2,1,System.currentTimeMillis(),false)
        val bakery = FarmThing(base.next,"bakery",7,12,ready=listOf(9,9))
        val s = base.copy(things=base.things+bakery,next=base.next+1)
        SportScreen("field-bread",game,w=390,h=832,density=1f,level=2,
            save=GameSaveJson.encodeToString(FarmState.serializer(),s)).use { v ->
            val c = assertNotNull(v.descriptionCentre("Town map"))
            v.shot("ready")
            v.tap((c.x-150f)/390f,(c.y-109f)/832f)
            v.wait(704)
            v.shot("picked")
            assertEquals(2,town(v).barn[9])
        }
    }
}
