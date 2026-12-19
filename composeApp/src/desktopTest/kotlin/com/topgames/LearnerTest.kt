package com.topgames

import androidx.compose.runtime.collectAsState
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import com.topgames.core.*
import com.topgames.ui.*
import java.io.File
import kotlin.random.Random
import kotlin.test.*
import org.jetbrains.skia.EncodedImageFormat

class LearnerTest {
    private fun fresh(): TopGamesStore {
        DesktopVaultTestControl.inMemoryOnlyForTests = true
        DesktopVaultTestControl.muteAudioForTests = true
        DesktopVaultTestControl.clearMemory()
        return TopGamesStore().apply { finishSplash(); completeOnboarding() }
    }

    @Test fun eachActivityHasItsOwnShelfTitle() {
        val labels = Lesson.entries.map { it.label } + PlayTable.entries.map { it.label }
        assertEquals(labels.size, labels.distinct().size, "The All shelf needs distinct activity titles")
    }

    @Test fun answersAreDistinctAndSolvable() {
        for (lesson in Lesson.entries) for (seed in 0 until 300) {
            val r = lesson.question(seed.toLong())
            val chosen = r.choices[r.answers.first()]
            assertTrue(r.answers.isNotEmpty() && r.answers.distinct() == r.answers && r.answers.all { it in r.choices.indices })
            assertEquals(1, r.choices.count { it == chosen })
            val label = r.clue.firstOrNull()?.label.orEmpty()
            val digits = label.split(" ").mapNotNull { it.toIntOrNull() }
            when (lesson) {
                Lesson.SHAPES, Lesson.SOCKS -> assertEquals(r.clue.single().value, chosen.value)
                Lesson.FIREFLY -> assertEquals(r.choices.single { it.picture == Picture.LIT_FIREFLY }, chosen)
                Lesson.HOMES, Lesson.BRIDGE -> {
                    val home = lesson == Lesson.HOMES
                    assertEquals(if (home) Picture.CRITTER else Picture.ARCH, r.clue.single().picture)
                    assertEquals(if (home) Picture.HOME else Picture.STRIPE, chosen.picture)
                    assertEquals(r.clue.single().value, chosen.value)
                    assertEquals(r.choices.size, r.choices.map { it.description() }.distinct().size)
                }
                Lesson.JUICE -> {
                    assertEquals(1, r.choices.map { it.value / 5 }.distinct().size)
                    assertEquals(chosen, r.choices.maxBy { it.value % 5 })
                    assertEquals(1, r.choices.count { it.value % 5 == chosen.value % 5 })
                }
                Lesson.THREAD -> assertEquals(chosen, r.choices.single { it.value % 2 == 1 })
                Lesson.KEY -> {
                    assertEquals(Picture.LOCK, r.clue.single().picture)
                    assertTrue(r.choices.all { it.picture == Picture.KEY && it.value in 1..3 })
                    assertEquals(r.clue.single().value, chosen.value)
                }
                Lesson.STACK -> {
                    val widths = r.answers.map { r.choices[it].value % 4 }
                    assertEquals(if (r.choices.size == 2) listOf(3, 1) else listOf(3, 2, 1), widths)
                }
                Lesson.LUGGAGE, Lesson.PEAS -> {
                    val bags = lesson == Lesson.LUGGAGE
                    assertEquals(if (bags) Picture.TICKET else Picture.POD, r.clue.single().picture)
                    assertEquals(r.clue.single().value, chosen.value)
                    for (choice in r.choices) {
                        assertEquals(if (bags) Picture.LUGGAGE else Picture.PEAS, choice.picture)
                        if (bags) {
                            assertTrue(choice.value in 1..15)
                            assertEquals(2, choice.value.countOneBits())
                        } else assertTrue(choice.value in 1..3)
                    }
                    assertEquals(r.choices.size, r.choices.map { it.description() }.distinct().size)
                }
                Lesson.LANTERN -> {
                    assertEquals(Picture.STAR_ROW, r.clue.single().picture)
                    assertEquals(r.clue.single().value, chosen.value)
                    assertTrue(r.choices.all { it.picture == Picture.LANTERN && it.value in 1..6 })
                    assertEquals(r.choices.size, r.choices.map { it.description() }.distinct().size)
                }
                Lesson.BISCUIT, Lesson.BELLS -> {
                    val shape = chosen.picture == Picture.BISCUIT
                    assertEquals(if (shape) Picture.CUTOUT else Picture.RIBBONS, r.clue.single().picture)
                    assertEquals(chosen.value, r.clue.single().value)
                    assertTrue(r.choices.all { it.value in 0..2 && it.picture == chosen.picture })
                    assertEquals(r.choices.size, r.choices.map { it.value }.distinct().size)
                }
                Lesson.SUNFLOWERS -> {
                    assertTrue(r.choices.all { it.picture == Picture.SUNFLOWERS && it.value in 1..4 })
                    assertEquals(chosen.value, r.choices.maxOf { it.value })
                    assertEquals(r.choices.size, r.choices.map { it.value }.distinct().size)
                }
                Lesson.SCOOPS -> {
                    assertEquals(Picture.SCOOP_CARD, r.clue.single().picture)
                    assertEquals(r.clue.single().value, chosen.value)
                    assertTrue(r.choices.all { it.picture == Picture.SCOOPS && it.value in 0..8 && it.value / 3 != it.value % 3 })
                    assertEquals(r.choices.size, r.choices.map { it.description() }.distinct().size)
                }
                Lesson.PERCH -> {
                    assertTrue(r.choices.all { it.picture == Picture.PERCH && it.value in 0..3 })
                    assertEquals(chosen.value, r.choices.maxOf { it.value })
                    assertEquals(r.choices.size, r.choices.map { it.description() }.distinct().size)
                }
                Lesson.JELLY -> {
                    assertTrue(r.choices.all { it.picture == Picture.JELLY && it.value in 0..3 })
                    assertEquals(chosen.value, r.choices.maxOf { it.value })
                    assertEquals(r.choices.size, r.choices.map { it.description() }.distinct().size)
                }
                Lesson.ZOOM -> {
                    assertEquals(Picture.ZOOM, r.clue.single().picture)
                    assertEquals(r.clue.single().value, chosen.value)
                    assertTrue(r.choices.all { it.picture == Picture.TOY })
                    assertEquals(r.choices.size, r.choices.map { it.description() }.distinct().size)
                }
                Lesson.BEADS -> {
                    assertEquals(chosen.value + 3, r.clue.single().value)
                    assertEquals((1..r.choices.size).toList(), r.choices.map { it.value }.sorted())
                    assertTrue((r.choices + r.clue).all { it.picture == Picture.BEADS })
                }
                Lesson.MISSING -> {
                    assertEquals(chosen, r.choices.single { it !in r.clue })
                    assertEquals(r.choices.size - 1, r.clue.size)
                    assertTrue(r.choices.all { it.picture == Picture.TOY })
                }
                Lesson.STARS -> {
                    assertEquals(r.clue.single(), chosen)
                    assertEquals(Picture.STARS, chosen.picture)
                    assertEquals(r.choices.size, r.choices.map { it.description() }.distinct().size)
                }
                Lesson.TOOL -> {
                    assertEquals(Picture.JOB, r.clue.single().picture)
                    assertEquals(Picture.TOOL, chosen.picture)
                    assertEquals(r.clue.single().value, chosen.value)
                    assertEquals(r.choices.size, r.choices.map { it.description() }.distinct().size)
                }
                Lesson.WINDOW, Lesson.BREEZE -> {
                    val window = lesson == Lesson.WINDOW
                    assertEquals(if (window) Picture.OWL else Picture.WINDSOCK, r.clue.single().picture)
                    assertEquals(if (window) Picture.WINDOW else Picture.WIND_ARROW, chosen.picture)
                    assertEquals(r.clue.single().value, chosen.value)
                    assertEquals(r.choices.size, r.choices.map { it.description() }.distinct().size)
                }
                Lesson.DRUM -> {
                    assertEquals(r.clue.single().value, chosen.value % 3)
                    assertEquals(r.choices.size, r.choices.map { it.description() }.distinct().size)
                }
                Lesson.FLAG -> {
                    assertEquals(if (r.clue.size == 2) r.clue.first() else r.clue[1], chosen)
                    assertEquals(r.clue.first(), r.clue.last())
                    assertEquals(r.choices.size, r.choices.map { it.description() }.distinct().size)
                }
                Lesson.LID -> {
                    assertEquals(chosen, r.choices.single { it.value == r.clue.single().value })
                    assertEquals(r.choices.size, r.choices.map { it.description() }.distinct().size)
                }
                Lesson.CHRYSALIS, Lesson.GLIDER, Lesson.YARN, Lesson.TENT, Lesson.POTTERY, Lesson.CASTLE, Lesson.ROBOT, Lesson.APPLE, Lesson.FLUTE, Lesson.WASH, Lesson.CUPCAKE, Lesson.SNOW, Lesson.ORBIT, Lesson.SLIDE, Lesson.CORN, Lesson.TUNNEL, Lesson.MELT -> {
                    assertEquals(if (r.choices.size == 2) listOf(0, 2) else listOf(0, 1, 2),
                        r.answers.map { r.choices[it].value % 3 })
                    assertEquals(1, r.choices.map { it.value / 3 }.distinct().size)
                }
                Lesson.WINGS -> {
                    assertEquals(chosen, r.choices.single { it.value / 10 == it.value % 10 })
                    assertTrue(r.choices.all { it.value / 10 in 1..3 && it.value % 10 in 1..3 })
                    assertEquals(r.choices.size, r.choices.map { it.description() }.distinct().size)
                }
                Lesson.MARBLE_RUN, Lesson.WELLIES, Lesson.PICNIC_RUG, Lesson.BOOKMARK, Lesson.PATCH, Lesson.KITE, Lesson.HELMET, Lesson.PUPPY, Lesson.PEG, Lesson.STOOL, Lesson.WHEEL, Lesson.PIPE, Lesson.FLOAT, Lesson.LADDER, Lesson.MIRROR, Lesson.TOSS, Lesson.POST, Lesson.BALANCE, Lesson.ROLL, Lesson.POUR, Lesson.ROPE, Lesson.PENCIL, Lesson.ZIP, Lesson.DIVE, Lesson.BEAM,
                Lesson.HIDE, Lesson.WISH, Lesson.SNAIL, Lesson.PARCEL, Lesson.RAIN, Lesson.SIGNAL -> {
                    assertEquals(chosen, r.choices.single { it.value % 3 == 0 })
                    assertEquals(r.choices.size, r.choices.map { it.description() }.distinct().size)
                }
                Lesson.HATCH -> {
                    val stages = r.answers.map { r.choices[it].value % 3 }
                    assertEquals(if (stages.size == 2) listOf(0, 2) else listOf(0, 1, 2), stages)
                }
                Lesson.SHARE -> {
                    assertEquals(chosen, r.choices.single { it.value / 5 == it.value % 5 })
                    assertEquals(1, r.choices.map { it.value / 5 }.distinct().size)
                }
                Lesson.TRIPS, Lesson.TRACKS -> {
                    val travel = lesson == Lesson.TRIPS
                    assertEquals(if (travel) Picture.ROUTE else Picture.PRINT, r.clue.single().picture)
                    assertEquals(if (travel) Picture.RIDE else Picture.WALKER, chosen.picture)
                    assertEquals(r.clue.single().value, chosen.value)
                    assertEquals(r.choices.size, r.choices.map { it.description() }.distinct().size)
                }
                Lesson.MOONS -> {
                    assertEquals(r.choices.size, r.choices.map { it.value }.distinct().size)
                    assertEquals(r.choices.indices.sortedBy { r.choices[it].value }, r.answers)
                }
                Lesson.BLOOM -> {
                    assertEquals(chosen, r.choices.single { it.value >= 4 })
                    assertEquals(r.choices.size, r.choices.map { it.value % 4 }.distinct().size)
                }
                Lesson.BRUSH -> assertEquals(chosen, r.choices.single { it.value >= 3 })
                Lesson.MOOD, Lesson.PAINT -> {
                    val clue = r.clue.single()
                    assertEquals(clue.value, chosen.value)
                    assertEquals(if (lesson == Lesson.MOOD) Picture.BEAR_MOOD else Picture.MIXED_PAINT, chosen.picture)
                }
                Lesson.TILT -> {
                    val layout = r.clue.single().value
                    assertEquals(if (layout == 0 || layout == 3) 0 else 1, chosen.value)
                    assertEquals(setOf(0, 1), r.choices.map { it.value }.toSet())
                }
                Lesson.SPOTS -> assertEquals(chosen, r.choices.single { it.value / 10 == it.value % 10 })
                Lesson.RAIL -> {
                    assertEquals(r.choices.indices.sortedBy { r.choices[it].value % 4 }, r.answers)
                    assertEquals(r.choices.size, r.choices.map { it.value % 4 }.distinct().size)
                }
                Lesson.CUT -> assertEquals(r.clue.single().value, chosen.value)
                Lesson.STRING -> {
                    val clue = r.clue.single()
                    assertEquals(r.choices.size, clue.value / 10)
                    assertEquals(clue.value % 10 % 3, chosen.value)
                    assertEquals(r.choices.indices.toList(), r.choices.map { it.value }.sorted())
                }
                Lesson.SHOAL, Lesson.MEND -> {
                    val fish = lesson == Lesson.SHOAL
                    val clue = r.clue.single()
                    val range = if (fish) 4 else 3
                    assertEquals(if (fish) Picture.FISH else Picture.VEHICLE, clue.picture)
                    assertEquals(clue.value % range, chosen.value)
                    assertTrue(r.choices.all { it.value in 0 until range && it.picture == if (fish) Picture.ARROW else Picture.PART })
                    assertEquals(r.choices.size, r.choices.map { it.description() }.distinct().size)
                }
                Lesson.WEATHER -> {
                    assertEquals(Picture.SKY, r.clue.single().picture)
                    assertEquals(Picture.GEAR, chosen.picture)
                    assertEquals(r.clue.single().value, chosen.value)
                    assertTrue(r.choices.all { it.value in 0..2 })
                }
                Lesson.GARDEN -> {
                    val stages = r.answers.map { r.choices[it].value % 3 }
                    assertEquals(stages.distinct().sorted(), stages)
                    assertEquals(r.choices.size, stages.size)
                    assertTrue(r.choices.all { it.picture == Picture.PLANT && it.value in 0..11 })
                }
                Lesson.SNACK -> assertEquals(r.choices.single { it.picture == Picture.FRUIT }, chosen)
                Lesson.WAKE -> assertEquals(r.choices.single { it.picture == Picture.ASLEEP }, chosen)
                Lesson.INSIDE -> assertEquals(r.choices.single { it.picture == Picture.IN_BASKET }, chosen)
                Lesson.TRAIL -> assertEquals(r.clue, r.answers.map { r.choices[it] })
                Lesson.BUBBLES -> assertEquals(r.choices.sortedByDescending { it.scale }, r.answers.map { r.choices[it] })
                Lesson.DIVIDE -> assertEquals(digits[0]/digits[1], chosen.label.toInt())
                Lesson.MIX -> assertEquals(digits[0]*digits[1]+digits[2], chosen.label.toInt())
                Lesson.GAP -> assertEquals(digits.last()-digits.first(), chosen.label.toInt())
                Lesson.PERCENT -> assertEquals(label.substringBefore("%").toInt() * digits.last() / 100, chosen.label.toInt())
                Lesson.REVERSE -> assertEquals(digits.last() + digits[1] - digits[0], chosen.label.toInt())
                Lesson.SCRAMBLE -> assertEquals(label.lowercase().toList().sorted(), chosen.label.toList().sorted())
                Lesson.MORE -> assertEquals(r.choices.maxOf { it.value }, chosen.value)
                Lesson.WORDS -> assertEquals(animalNames[r.clue.first().value], chosen.label)
                Lesson.INITIAL -> assertEquals(animalNames[r.clue.first().value].first(), chosen.label.first())
                Lesson.DOTS -> assertEquals(label.toInt(), chosen.value)
                Lesson.SPELL -> assertEquals(animalNames[r.clue.first().value].uppercase(), r.clue[1].label.replace("_", chosen.label))
                Lesson.TIMES -> assertEquals(digits.first()*digits.last(), chosen.label.toInt())
                Lesson.CLOCK -> assertEquals("${r.clue.single().value}:00", chosen.label)
                Lesson.ORDER -> assertEquals(r.choices.map { it.label.toInt() }.sorted(), r.answers.map { r.choices[it].label.toInt() })
                Lesson.SHADOW, Lesson.FRIENDS, Lesson.MEMORY, Lesson.BASKETS -> assertEquals(r.clue.first().value, chosen.value)
                Lesson.ODD -> assertEquals(2, r.choices.distinct().size)
                Lesson.BIG -> assertEquals(r.choices.maxOf { it.scale }, chosen.scale)
                Lesson.SMALL -> assertEquals(r.choices.minOf { it.scale }, chosen.scale)
                Lesson.LETTERS -> assertEquals(label.lowercase(), chosen.label)
                Lesson.NEXT -> assertEquals(label.first() + 2, chosen.label.single())
                Lesson.SUM -> assertEquals(digits.sum(), chosen.label.toInt())
                Lesson.TAKE -> assertEquals(digits.first() - digits.last(), chosen.label.toInt())
                Lesson.STEPS -> assertEquals(digits.last() + digits[1] - digits[0], chosen.label.toInt())
                Lesson.PATTERN -> assertEquals(r.clue[if (seed % 5 % 2 == 0) 0 else 1], chosen)
                Lesson.COUNT -> assertEquals(r.clue.single().value, chosen.label.toInt())
            }
        }
    }

    @Test fun repairQuestionsVaryEvenAcrossLevelBoundaries() {
        for (practice in listOf(false, true)) {
            val rides = (0L until 300L).map { step ->
                Lesson.MEND.question(step, practice).clue.single().value % 3
            }
            assertTrue(rides.windowed(3).all { it.toSet().size == 3 })
        }
    }

    @Test fun bandsStayLocalAndRespectParentSettings() {
        val store = fresh()
        assertEquals(LearnerBand.ALL, LearnerBand.from("unknown"))
        val all = shelfGames(LearnerBand.ALL, emptyList())
        assertEquals(32, all.map { it.id }.distinct().size)
        assertTrue(all.all { it in kidsGames(emptyList()) })
        assertEquals(24, all.count { Section.KIDS.has(it) })
        for (band in LearnerBand.entries) {
            val games = shelfGames(band, emptyList())
            assertTrue(games.isNotEmpty() && games.all { it in all })
            assertTrue(shelfGames(band, games.map { it.id }).isEmpty())
        }
        store.selectLearnerBand(LearnerBand.TODDLER)
        store.setLearnerActivities(false)
        val restored = TopGamesStore().state.value.config
        assertFalse(restored.learnerActivitiesEnabled)
        assertEquals(LearnerBand.TODDLER, LearnerBand.from(restored.learnerBand))
        val place = HomePlace().apply { tab = HomeTab.LEARN; lesson = Lesson.FRIENDS }
        assertTrue(place.back())
        assertEquals(HomeTab.LEARN, place.tab)
        assertNull(place.lesson)
        assertTrue(place.back())
        assertEquals(HomeTab.HOME, place.tab)
    }

    @Test fun ongoingLevelsResumeAndIncreaseChallenge() {
        val s = fresh()
        for (lesson in Lesson.entries) {
            for (count in listOf(0L, 5L, 10L, 1500L, 4_000_000_000L)) {
                val q = lesson.question(count)
                assertEquals(q, lesson.question(count))
                assertTrue(q.answers.all { it in q.choices.indices })
            }
            repeat(11) { s.advanceLesson(lesson, it.toLong()) }
            s.advanceLesson(lesson, 10L)
        }
        s.advanceEcho(0L)
        val restored = TopGamesStore().state.value.config
        for (lesson in Lesson.entries) assertEquals(11L, restored.learnerProgress(lesson))
        assertEquals(1L, restored.learnerSteps[PlayTable.ECHO.name])
        assertTrue(echoSequence(0).size < echoSequence(15).size)
        assertTrue(Lesson.FRIENDS.question(0).choices.size < Lesson.FRIENDS.question(10).choices.size)
        assertTrue(Lesson.SUM.question(0).choices.size < Lesson.SUM.question(40).choices.size)
    }

    @Test fun endlessKeepsLevelProgressSeparate() {
        val store = fresh()
        for (lesson in Lesson.entries) {
            store.advanceLesson(lesson, 0, false)
            val slot = practiceKey(lesson.name)
            store.setEndless(slot, true)
            for (i in 0L..10L) {
                val q = lesson.question(i, true)
                assertTrue(q.answers.isNotEmpty() && q.answers.all { it in q.choices.indices })
                store.advanceLesson(lesson, i, true)
            }
            val cfg = TopGamesStore().state.value.config
            assertEquals(1L, cfg.learnerProgress(lesson))
            assertEquals(11L, cfg.learnerSteps[slot])
            store.restartPractice(lesson.name)
            assertNull(store.state.value.config.learnerSteps[slot])
            store.setEndless(slot, false)
            assertEquals(1L, store.state.value.config.learnerProgress(lesson))
        }
        store.advanceEcho(0, true)
        assertEquals(1L, store.state.value.config.learnerSteps[practiceKey(PlayTable.ECHO.name)])
        assertNull(store.state.value.config.learnerSteps[PlayTable.ECHO.name])
    }

    @Test fun chooseAgeAndEnterActivity() {
        val store = fresh()
        val place = HomePlace().apply { tab = HomeTab.LEARN }
        val scene = ImageComposeScene(393, 852, Density(1f)) {
            LearnerShelf(store.state.collectAsState().value, store, place)
        }
        var time = 0L
        fun render(name: String? = null) {
            repeat(8) { time += 16_000_000L; scene.render(time).close() }
            val folder = System.getenv("SHOTS")
            if (name != null && folder != null) scene.render(time).use {
                File(folder, "learn-$name.png").writeBytes(it.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            }
        }
        fun tap(x: Float, y: Float) {
            scene.sendPointerEvent(PointerEventType.Press, Offset(x,y))
            render()
            scene.sendPointerEvent(PointerEventType.Release, Offset(x,y))
            render()
        }
        try {
            render("all")
            tap(120f, 106f)
            assertEquals("TODDLER", store.state.value.config.learnerBand)
            render("toddlers")
            tap(100f, 230f)
            assertEquals(PlayTable.CALL, place.playTable)
            tap(80f, 340f)
            render("phone")
            assertNotNull(place.playTable)
            assertTrue(place.back())
            render()
            for (toy in listOf(PlayTable.DRAW, PlayTable.ECHO)) {
                store.selectLearnerBand(toy.band)
                place.playTable = toy
                render(toy.name.lowercase())
                assertTrue(place.back())
                render()
            }
            store.selectLearnerBand(LearnerBand.TODDLER)
            render()
            tap(100f, 412f)
            assertEquals(Lesson.FRIENDS, place.lesson)
            for (activity in Lesson.entries) {
                store.selectLearnerBand(activity.band)
                place.lesson = activity
                render(activity.name.lowercase())
            }
            tap(39f, 41f)
            assertNull(place.lesson)
        } finally {
            scene.close()
            CoverPainter.stop()
        }
    }

    @Test fun practiceControlsAndUndoOnShortScreen() {
        val store = fresh()
        val place = HomePlace().apply { tab = HomeTab.LEARN; lesson = Lesson.BUBBLES }
        val scene = ImageComposeScene(360, 640, Density(1f)) {
            LearnerShelf(store.state.collectAsState().value, store, place)
        }
        var time = 0L
        fun render(name: String? = null) {
            repeat(12) { time += 16_000_000L; scene.render(time).close() }
            if (name != null) System.getenv("SHOTS")?.let { folder ->
                scene.render(time).use { File(folder, "lesson-bar-$name.png").writeBytes(it.encodeToData(EncodedImageFormat.PNG)!!.bytes) }
            }
        }
        fun centre(label: String): Offset? {
            val k = androidx.compose.ui.semantics.SemanticsProperties.Text
            val d = androidx.compose.ui.semantics.SemanticsProperties.ContentDescription
            fun find(n: androidx.compose.ui.semantics.SemanticsNode): Offset? {
                if ((n.config.contains(k) && n.config[k].any { it.text == label }) ||
                    (n.config.contains(d) && label in n.config[d])) return n.boundsInRoot.center
                return n.children.firstNotNullOfOrNull { find(it) }
            }
            return newGameOwners(scene).firstNotNullOfOrNull { find(it.unmergedRootSemanticsNode) }
        }
        fun tap(label: String) {
            val p = assertNotNull(centre(label), label)
            scene.sendPointerEvent(PointerEventType.Press, p)
            render()
            scene.sendPointerEvent(PointerEventType.Release, p)
            render()
        }
        try {
            render("start")
            tap("Hint")
            assertNotNull(centre("Try here"))
            tap("Big bubble")
            render("popped")
            assertNotNull(centre("Correct"))
            tap("Undo")
            assertNull(centre("Correct"))
            tap("Endless")
            render("practice")
            assertNotNull(centre("Levels"))
            tap("Big bubble")
            tap("Small bubble")
            val key = practiceKey(Lesson.BUBBLES.name)
            assertEquals(1L, store.state.value.config.learnerSteps[key])
            assertEquals(0L, store.state.value.config.learnerProgress(Lesson.BUBBLES))
            tap("Levels")
            render("levels")
            assertNotNull(centre("Question 1 of 5"))
            tap("Endless")
            assertNotNull(centre("Question 2"))
            tap("New game")
            render("confirm")
            tap("Keep playing")
            assertEquals(1L, store.state.value.config.learnerSteps[key])
            tap("New game")
            tap("Start again")
            assertNull(store.state.value.config.learnerSteps[key])
        } finally { scene.close(); CoverPainter.stop() }
    }
}
