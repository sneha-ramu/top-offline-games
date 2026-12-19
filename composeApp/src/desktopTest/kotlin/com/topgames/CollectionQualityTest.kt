package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import com.topgames.ui.games.*
import kotlinx.coroutines.runBlocking
import kotlin.math.abs
import kotlin.test.*

class CollectionQualityTest {
    private fun fresh(): TopGamesStore {
        DesktopVaultTestControl.inMemoryOnlyForTests = true
        DesktopVaultTestControl.muteAudioForTests = true
        DesktopVaultTestControl.clearMemory()
        return TopGamesStore().apply { finishSplash(); completeOnboarding() }
    }

    @Test fun backDismissesOneLayerAtATime() {
        val place = HomePlace()
        place.browse(Section.SPORTS)
        place.search = "ball"
        place.gate = "parent"
        assertTrue(place.back())
        assertNull(place.gate)
        assertTrue(place.back())
        assertEquals("", place.search)
        assertTrue(place.back())
        assertNull(place.section)
        assertTrue(place.back())
        assertFalse(place.back())
        val store = fresh()
        store.openParentControls()
        store.onAppBackgrounded()
        assertEquals(VaultScreen.HOME, store.state.value.currentScreen)
        store.setKidsSafeMode(true)
        assertEquals("", store.challengeFriendSeed())
        store.recordVaultWin(GameCatalog500.fromId("gem_crush"), 47)
        assertEquals(47, store.state.value.activeOutcome?.scoreEarned)
    }

    @Test fun releaseDiscoveryAndChildRestrictions() {
        val store = fresh()
        val home = homeLists(store.state.value, casino = false)
        assertEquals(250, home.all.size)
        assertEquals(12, SpotlightIds.distinct().size)
        assertEquals(SpotlightIds, home.all.take(12).map { it.id })
        assertEquals(SpotlightIds, home.kinds.getValue(Section.TOP).take(12).map { it.id })
        assertTrue(home.all.none { isBettingGame(it) || it.id in GameCatalog500.rummyIds })
        assertTrue(home.all.all { it.title.isNotBlank() && it.howToPlay.isNotEmpty() })
        assertTrue(SpotlightIds.all { !guideFor(it).isNullOrEmpty() })
        assertTrue("pool_8_ball" in home.kinds.getValue(Section.TWO).map { it.id })
        assertTrue("impostor_party" !in home.kinds.getValue(Section.TWO).map { it.id })
        assertTrue(home.kinds.getValue(Section.SPORTS).none { it.id == "kids_train_track" })
        assertTrue(GameId.SUDOKU_CLASSIC in store.todaysDailyLineup())
        assertEquals(4, store.todaysDailyLineup().distinct().size)
        store.setKidsGamesAllowed(listOf("ludo_race"), false)
        store.setKidsSafeMode(true)
        for (id in listOf("ludo_race", "european_roulette", "indian_rummy_13")) {
            store.openVaultGame(GameCatalog500.fromId(id))
            assertEquals(VaultScreen.HOME, store.state.value.currentScreen)
        }
        store.openVaultGame(GameCatalog500.fromId("gem_crush"))
        assertEquals(VaultScreen.GAME, store.state.value.currentScreen)
    }

    @Test fun parentPinIsLocalAndSurvivesRestart() = runBlocking {
        val store = fresh()
        assertFalse(store.changeParentPin("", "20"))
        assertTrue(store.changeParentPin("", "091727"))
        val first = store.state.value.config.parentPinHash
        assertFalse(LocalVaultStorage().loadConfigJson().orEmpty().contains("091727"))
        val next = TopGamesStore()
        assertFalse(next.changeParentPin("1111", null))
        assertTrue(next.verifyParent("091727"))
        assertTrue(next.changeParentPin("091727", "091727"))
        assertNotEquals(first, next.state.value.config.parentPinHash)
        assertTrue(next.changeParentPin("091727", "8456"))
        assertFalse(next.verifyParent("091727"))
        assertTrue(next.changeParentPin("8456", null))
        assertNull(TopGamesStore().state.value.config.parentPinHash)
        assertTrue(next.changeParentPin("", "7864"))
        repeat(5) { assertFalse(next.verifyParent("1122")) }
        val locked = TopGamesStore()
        assertTrue(locked.state.value.config.parentRetryAfter > currentEpochMillis())
        assertFalse(locked.verifyParent("7864"))
    }

    @Test fun victoryWaitsThenAdvancesOnce() {
        val game = GameCatalog500.fromId("pool_8_ball")
        SportScreen("poolWin", game, w = 393, h = 852, density = 1f).use { s ->
            val key = s.store.state.value.gameSessionKey
            s.store.recordVaultWin(game, 400, "Through to the semi-final!")
            s.wait(576)
            s.shot("burst")
            assertNull(s.textCentre("Next level"))
            s.wait(2144)
            assertNull(s.textCentre("Next level"))
            s.wait(1008)
            s.shot("card")
            val button = assertNotNull(s.textCentre("Next level"))
            s.tap(button.x / 393, button.y / 852)
            assertNull(s.textCentre("Next level"))
            assertNull(s.store.state.value.activeOutcome)
            assertEquals(key + 1, s.store.state.value.gameSessionKey)
            assertEquals(2, s.store.statsFor(game).currentLevel)
            s.wait(680)
            s.shot("next")
        }
    }

    @Test fun skipIsSeparateAndReducedMotionIsImmediate() {
        val game = GameCatalog500.fromId("gem_crush")
        SportScreen("sweets", game, w = 393, h = 852, density = 1f).use { s ->
            val key = s.store.state.value.gameSessionKey
            s.store.recordVaultWin(game)
            s.wait(320)
            s.tap(.5f, .5f)
            s.wait(144)
            assertNotNull(s.textCentre("Next level"))
            assertEquals(key, s.store.state.value.gameSessionKey)
            s.store.clearOutcome()
            s.store.toggleReduceMotion()
            s.wait(80)
            s.store.recordVaultWin(game)
            s.wait(64)
            assertNotNull(s.textCentre("Next level"))
            s.store.clearOutcome()
            s.store.recordVaultLoss(game, "Try again", "Test")
            s.wait(64)
            assertNotNull(s.textCentre("Try again"))
            assertNull(s.textCentre("Next level"))
        }
    }

    @Test fun racingAndShotControls() {
        assertEquals(0, tiltDirection(.7f, 1))
        assertEquals(1, tiltDirection(1.2f, 1))
        assertEquals(0, tiltDirection(1.2f, 0))
        assertEquals(-1, tiltDirection(-2f, 0))
        assertEquals(1, tiltDirection(2f, -1))
        assertEquals(0f, curlWeight(0f, 330f, 500f))
        for (dy in listOf(-128f, 128f)) {
            assertTrue(curlWeight(dy, 330f, 500f) > .8f)
            val (power, curve) = golfPull(androidx.compose.ui.geometry.Offset(0f, dy), 330f, 500f)
            assertTrue(power >= .95f)
            assertEquals(0f, curve)
        }
    }

    @Test fun bothEndlessCrossingsAcceptQuickInputs() {
        val run = ChickenCrossRun(ChickenCrossRules.new(1, true, 0, 62))
        val events = ArrayList<ChickenCrossHappening>()
        val startingRow = run.birds[0].row
        run.hop(0, 0, events)
        run.step(1f / 120, events)
        run.hop(0, 0, events)
        repeat(40) { run.step(1f / 120, events) }
        assertEquals(startingRow + 2, run.birds[0].row)
        assertFalse(run.over)
        val hop = CrosswalkHop.new(1, 42, true)
        CrosswalkHop.press(hop, CrosswalkHop.LEFT)
        CrosswalkHop.press(hop, CrosswalkHop.RIGHT)
        repeat(80) { CrosswalkHop.step(hop, 1f / 120) }
        assertEquals(2, hop.events.count { it == "hop" })
        assertEquals(4f, hop.x)
        assertFalse(hop.over)
    }

    @Test fun unlockBusBaysAndFinishTwoParks() {
        for (endless in listOf(false, true)) for (level in 1..6) {
            var s = BusJamRules.new(level, endless, 45, round = level)
            assertEquals(if (level < 3) 3 else if (level < 6) 4 else 5, s.bays.size)
            if (level <= 2) {
                repeat(s.cars.size) {
                    val move = assertNotNull(BusJamRules.hint(s))
                    s = BusJamRules.tap(s, move, ArrayList())
                }
                assertEquals(s.queue.size, s.served)
                assertFalse(BusJamRules.stuck(s))
            }
        }
    }

    @Test fun tableCupsAndStride() {
        assertEquals(listOf(0, 0, 150, 0, 0, 150), (1..6).map { TableCup(it).bonus })
        assertEquals(2, TableCup(4).series)
        assertEquals(0, TableCup(4).round)
        for (speed in listOf(0f, .5f, 1f)) for (i in -120..120) {
            val step = Moves.run(i / 120f, speed)
            val opposite = Moves.run((i + 60) / 120f, speed)
            assertTrue(step.f.all { it.isFinite() })
            assertTrue(step.f[15] > .07f && step.f[18] > .07f)
            assertTrue(abs(step.f[15] - opposite.f[18]) < .0001f)
            assertTrue(abs(step.f[16] - opposite.f[19]) < .0001f)
        }
        val raid = Kabaddi.new(1, 174, false)
        val motions = Array(14) { RaidMotion(it) }
        repeat(1800) { tick ->
            Kabaddi.step(raid, 1f / 120)
            for (j in motions.indices) {
                val motion = motions[j]
                val last = motion.facing
                motion.advance(raid, j, tick / 120f, 1f / 120)
                assertTrue(abs(last - motion.facing) < .36f)
                assertTrue(motion.body.f.all { it.isFinite() })
            }
        }
    }
}
