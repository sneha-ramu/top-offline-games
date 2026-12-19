package com.topgames

import com.topgames.core.GameCatalog500
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.*
import java.io.File
import kotlin.math.abs
import kotlin.test.*

class SportsMotionTest {
    @Test fun pushOffAndContact() {
        val blade = stickHeel(0f)
        assertTrue(abs(blade.x + .12f - .45f) < .001f && abs(blade.z - .65f) < .04f)
        assertTrue(stickHeel(.18f).y > .9f)
        val step = skatePose(.3f, 1f, .4f, .7f, -1f, .1f)
        val switch = skatePose(.8f, 1f, .4f, .7f, -1f, .1f)
        assertTrue(step.v(14).y > step.v(17).y)
        assertTrue(switch.v(17).y > switch.v(14).y)
        for (i in 0..80) {
            val pose = curlSweep(i / 80f, -1f, 1f, .8f)
            assertTrue(pose.f.all { it.isFinite() })
            assertTrue(minOf(pose.v(14).y, pose.v(17).y) <= .075f)
        }
    }

    @Test fun glovesStayOnTheHandleAcrossAllBattingTracks() {
        val strokes = listOf(Moves.drive, Moves.loft, Moves.cut, Moves.flick, Moves.sweep, Moves.hook, Moves.glance, Moves.coverDrive, Moves.pull)
        for (stroke in strokes) for (frame in 0..90) {
            val at = frame / 100f
            val pose = stroke.at(at)
            val lean = pose.v(3)
            val neck = pose.v(0) + lean
            val centre = neck - lean.unit() * .05f
            val across = V3(kotlin.math.cos(pose.f[7])*.185f, 0f, -kotlin.math.sin(pose.f[7])*.185f)
            val left = centre - across
            val right = centre + across
            val grip = pose.battingGrip()
            assertTrue(grip.both)
            assertTrue((grip.centre - battingGrip(pose, left, right).centre).length < .0001f)
            assertTrue((left - grip.hand(-1f)).length <= .638f)
            assertTrue((right - grip.hand(1f)).length <= .638f)
            assertEquals(.122f, (grip.hand(1f) - grip.hand(-1f)).length, .0001f)
            // The standard batting camera looks approximately along the player's
            // local x axis. Also check true 3D distance from each glove to the head.
            run {
                val helmet = neck + lean.unit() * .075f + V3(0f, .085f, 0f)
                val span = grip.centre - helmet
                assertTrue(kotlin.math.hypot(span.y, span.z) > .19f, "side view helmet clearance at $at")
                for (side in listOf(-1f, 1f)) {
                    assertTrue((grip.hand(side) - helmet).length > .21f, "glove clearance at $at")
                }
            }
        }
    }

    @Test fun stablePracticeDecks() {
        for (n in listOf(3, 5, 10, 36)) {
            var last = -1
            repeat(60) { cycle ->
                val deck = (1..n).map { practiceIndex(cycle * n + it, n, 77) }
                assertEquals(n, deck.distinct().size)
                assertNotEquals(last, deck.first())
                last = deck.last()
            }
            assertTrue(practiceIndex(Int.MAX_VALUE, n, 77) in 0 until n)
        }
    }

    @Test fun clearOpeningCricketChasesBySwipe() {
        val game = GameCatalog500.fromId("super_over_cricket")
        for (level in 1..2) {
            // Find a reproducible full-length scoring opportunity with no runs
            // already on the board. The UI must still deliver, hit and score it.
            val start = (1..100).asSequence().map { Cricket.new(level, it, false) }.first { state ->
                val ball = Cricket.nextBall(state)
                val contact = ball.timeAt(Cricket.MEET) - Cricket.SWING
                listOf(-.045f, 0f, .045f).all { offset ->
                    val hit = Cricket.strike(state, ball, contact + offset, 0f, true)
                    hit.speed != null && Cricket.play(state, hit).ending == Ending.SIX
                }
            }
            val save = GameSaveJson.encodeToString(CricketState.serializer(), start)
            SportScreen("chase$level", game, w = 393, h = 852, density = 1f, level = level, save = save).use { screen ->
                screen.wait(420)
                screen.tap(.2f, .95f)
                screen.shot("start")
                screen.tap(.5f, .5f)
                val delay = (2.2f + Cricket.nextBall(start).timeAt(Cricket.MEET) - Cricket.SWING) * 1000
                screen.wait(delay.toInt() - 144)
                screen.drag(.5f, .63f, .5f, .43f, 48)
                screen.wait(64)
                screen.shot("strike")
                screen.wait(300)
                screen.shot("follow")
                // The camera follows the six before the result is posted. Wait for
                // that event separately from the three-second win animation.
                for (i in 1..80) {
                    if (screen.store.state.value.activeOutcome != null) break
                    screen.wait(160)
                }
                assertNotNull(screen.store.state.value.activeOutcome, "Missing result for level $level")
                screen.shot("result")
                assertEquals(level + 1, screen.store.statsFor(game).currentLevel, "level $level seed ${start.seed}")
                for (i in 1..40) {
                    if (screen.textCentre("Next level") != null) break
                    screen.wait(112)
                }
                screen.wait(240)
                screen.shot("card")
                val next = assertNotNull(screen.textCentre("Next level"), "Missing card for level $level")
                screen.tap(next.x / 393, next.y / 852)
                assertNull(screen.store.state.value.activeOutcome)
                screen.wait(550)
                screen.shot("next")
            }
        }
    }

    @Test fun captureSequences() {
        val root = System.getenv("SPORT_FRAMES") ?: return
        fun capture(id: String, save: String? = null, play: SportScreen.() -> Unit) {
            SportScreen(id, GameCatalog500.fromId(id), w = 393, h = 852, density = 1f, save = save).use {
                it.recordTo(File(root, id))
                it.play()
            }
        }
        val cricket = Cricket.new(1, 5, false)
        capture("super_over_cricket", GameSaveJson.encodeToString(CricketState.serializer(), cricket)) {
            wait(420)
            tap(.50f, .50f)
            val delivery = Cricket.nextBall(cricket)
            wait(((2.2f + delivery.timeAt(Cricket.MEET) - Cricket.SWING) * 1000).toInt() - 176)
            drag(.5f, .60f, .53f, .48f, 48)
            wait(2350)
        }
        capture("ice_hockey_shootout") {
            wait(350)
            drag(.46f, .56f, .60f, .49f, 752)
            wait(1750)
        }
        capture("curling_stones") {
            wait(450)
            drag(.48f,.69f,.50f,.36f,164)
            repeat(4) { drag(.27f,.6f,.69f,.6f,350); drag(.69f,.6f,.27f,.6f,350) }
            wait(850)
        }
        val derby = (1..400).map { DerbyState(1, it) }.first {
            val d = Derby.pitch(it)
            d.inZone && d.kind == DerbyPitch.FASTBALL
        }
        capture("baseball_homerun_derby", GameSaveJson.encodeToString(DerbyState.serializer(), derby)) {
            wait(1300 + 1150 + (Derby.pitch(derby).timeAt(Derby.MEET) * 1000).toInt() - 700)
            tap(.5f,.7f)
            wait(1650)
        }
    }
}
