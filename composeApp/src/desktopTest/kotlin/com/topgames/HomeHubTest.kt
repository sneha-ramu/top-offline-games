package com.topgames

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.withTimeout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import com.topgames.core.*
import com.topgames.ui.*
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.*

/** The home hub: its kinds of game, its order, its search, keeping its place, and pictures of all three tabs. Set SHOTS=dir for pictures. */
class HomeHubTest {
    private fun store(hour: Int, dark: Boolean, kids: Boolean = false) = run {
        DesktopVaultTestControl.inMemoryOnlyForTests = true
        DesktopVaultTestControl.muteAudioForTests = true
        DesktopVaultTestControl.clearMemory()
        DesktopVaultTestControl.fixedHour = hour
        TopGamesStore().also { it.finishSplash(); it.completeOnboarding(); it.setBrightness(if (dark) "dark" else "light"); if (kids) it.setKidsSafeMode(true); it.clearToast() }
    }

    /** A player who has a game waiting, played a few and loves two. */
    private fun played(s: TopGamesStore) = s.also {
        for (id in listOf("klondike_solitaire", "chess_bot", "liquid_sort", "gem_crush")) {
            val g = GameCatalog500.fromId(id); it.markGuideSeen(id); it.openVaultGame(g)
            if (id == "gem_crush" || id == "klondike_solitaire") it.saveGameJson(id, it.state.value.gameSessionKey, "{}")
        }
        it.openHome()
        it.toggleFavoriteGame(GameCatalog500.fromId("ludo_race")); it.toggleFavoriteGame(GameCatalog500.fromId("word_swipe_grid"))
        it.clearToast()
    }

    private fun scene(s: TopGamesStore, place: HomePlace, w: Int, h: Int, d: Float) = ImageComposeScene(w, h, Density(d)) {
        val st by s.state.collectAsState()
        Look.dark = st.config.brightnessId == "dark"
        MaterialTheme(colorScheme = Look.scheme) {
            Surface(Modifier.fillMaxSize(), color = Sky.now().top, contentColor = Look.Ink) {
                if (st.currentScreen == VaultScreen.HOME) HomeScreen(st, s, place) else Box(Modifier.fillMaxSize())
            }
        }
    }

    private fun ImageComposeScene.run(ms: Int, from: Long = 0L): Long { var now = from; repeat(ms / 16) { now += 16_000_000L; render(now).close() }; return now }

    @AfterTest fun reset() { DesktopVaultTestControl.fixedHour = null }

    @Test fun everyGameHasAKindAndTopGamesExist() {
        val ids = GameCatalog500.uniqueGames.map { it.id }.toSet()
        assertEquals(TopGameIds.size, TopGameIds.toSet().size, "no game twice in the top list")
        assertTrue(TopGameIds.all { it in ids }, "top games that are not in the app: ${TopGameIds.filterNot { it in ids }}")
        val lost = GameCatalog500.uniqueGames.filter { g -> Section.kinds(false).none { it != Section.TOP && it.has(g) } }
        assertTrue(lost.isEmpty(), "games in no kind: ${lost.map { it.id }}")
        assertTrue(Section.CASINO !in Section.kinds(true), "no casino for kids")
        assertTrue(kidsGames(emptyList()).none { Section.CASINO.has(it) }, "no casino game reaches kids mode")
        for (s in Section.kinds(false)) assertTrue(GameCatalog500.uniqueGames.count { s.has(it) } >= 4, "${s.title} has too few games")
    }

    @Test fun topGamesFirstThenMostPlayedThenRebuilt() {
        val games = GameCatalog500.uniqueGames
        val plays = mapOf("minesweeper" to GameStats(playedCount = 9), "lights_out" to GameStats(playedCount = 3))
        val ranked = rankGames(games, plays)
        assertEquals(TopGameIds, ranked.take(TopGameIds.size).map { it.id })
        assertEquals(listOf("minesweeper", "lights_out"), ranked.drop(TopGameIds.size).take(2).map { it.id })
        val rest = ranked.drop(TopGameIds.size + 2)
        val firstPlain = rest.indexOfFirst { it.id !in RebuiltGames }
        assertTrue(firstPlain < 0 || rest.drop(firstPlain).none { it.id in RebuiltGames }, "rebuilt games come before the rest")
        val cards = ranked.filter { Section.CARDS.has(it) }.map { it.id }
        assertEquals(listOf("klondike_solitaire", "spider_solitaire"), cards.take(2), "each row starts with its top games")
    }

    @Test fun partialTitlesOutrankScatteredLetters() {
        val grid = GameCatalog500.byId("memory_matrix")!!
        val duel = GameCatalog500.byId("memory_duel_2p")!!
        val tiles = GameCatalog500.byId("mahjong_pairs")!!
        val lite = GameCatalog500.byId("mahjong_riichi_lite")!!
        val shelf = listOf(grid, duel, tiles, lite)
        val words = shelf.associate { it.id to searchText(it) }
        assertEquals(listOf(duel, grid), findGames(shelf, words, " memory  D "))
        assertEquals(listOf(lite, tiles), findGames(shelf, words, "mahjong l"))
        assertEquals(listOf(grid), findGames(listOf(grid), words, "memory d"))
    }

    @Test fun titleMatchesComeBeforeSubtitleAndCategoryMatches() {
        val flow = GameCatalog500.byId("color_flow")!!
        val dots = GameCatalog500.byId("dots_and_boxes")!!
        val shelf = listOf(flow, dots)
        val words = shelf.associate { it.id to searchText(it) }
        assertEquals(listOf(dots, flow), findGames(shelf, words, " DOTS "))
        assertEquals(listOf(dots), findGames(shelf, words, "boxes  dots"))
        assertEquals(listOf(flow), findGames(listOf(flow), words, "dots"))
        assertSame(shelf, findGames(shelf, words, "  "))
    }

    @Test fun searchFindsByNameAndByKind() {
        fun find(q: String) = GameCatalog500.uniqueGames.filter { matches(searchText(it), q) }.map { it.id }
        assertTrue("chess_bot" in find("chess"))
        assertTrue("european_roulette" in find("casino"))
        assertTrue("klondike_solitaire" in find("Solitaire klon"))
        assertTrue(find("zzzz").isEmpty())
    }

    @Test fun comingBackFromAGameLandsWhereYouWere() {
        val s = played(store(13, false)); val place = HomePlace()
        val sc = scene(s, place, 1080, 2340, 2.75f)
        var now = sc.run(400)
        place.openMine(1); now = sc.run(600, now)
        place.tab = HomeTab.HOME; now = sc.run(400, now)
        runBlocking { kotlinx.coroutines.withTimeout(5000) { place.home.scrollToItem(8) } }
        now = sc.run(200, now)
        runBlocking { kotlinx.coroutines.withTimeout(5000) { place.row(Section.CASINO).scrollToItem(5) } }
        now = sc.run(200, now)
        place.tab = HomeTab.MINE; now = sc.run(600, now)
        assertEquals(1, place.minePage)
        s.openVaultGame(GameCatalog500.fromId("chess_bot")); now = sc.run(300, now)
        s.openHome(); now = sc.run(600, now)
        assertEquals(HomeTab.MINE, place.tab); assertEquals(1, place.minePage, "the pager comes back on Favourites")
        place.tab = HomeTab.HOME; sc.run(600, now)
        assertEquals(8, place.home.firstVisibleItemIndex, "Home keeps its scroll")
        assertEquals(5, place.row(Section.CASINO).firstVisibleItemIndex, "each row keeps its own scroll")
        sc.close()
    }

    @Test fun aTurnedOffGameLeavesEveryKidsListAndComesBack() {
        val s = store(13, false)
        val ludo = GameCatalog500.fromId("ludo_race")
        s.markGuideSeen(ludo.id); s.openVaultGame(ludo); s.saveGameJson(ludo.id, s.state.value.gameSessionKey, "{}"); s.openHome()
        s.openVaultGame(GameCatalog500.fromId("liquid_sort")); s.openHome(); s.toggleFavoriteGame(ludo)
        s.setKidsSafeMode(true)
        fun everywhere(): List<List<VaultGame>> = homeLists(s.state.value).let { l -> listOf(l.all, l.saved, l.loved, l.recent, listOfNotNull(l.featured)) + l.kinds.values }
        fun shows() = everywhere().any { list -> list.any { it.id == ludo.id } }
        assertTrue(shows(), "allowed: Ludo is there")
        assertTrue(homeLists(s.state.value).let { l -> l.loved.any { it.id == ludo.id } && l.saved.any { it.id == ludo.id } })
        s.setKidsGamesAllowed(listOf(ludo.id), false)
        assertFalse(shows(), "turned off: not in Home rows, All games, Continue, Favourites or the big card")
        assertTrue(homeLists(s.state.value).all.none { matches(searchText(it), "ludo") }, "nor in search")
        assertEquals(listOf(ludo.id), TopGamesStore().state.value.config.kidsOffGameIds, "the choice is saved")
        s.setKidsGamesAllowed(listOf(ludo.id), true)
        assertTrue(shows(), "turned on again: back everywhere")
        s.setKidsSafeMode(false)
        s.setKidsGamesAllowed(listOf(ludo.id), false)
        assertTrue(homeLists(s.state.value).all.any { it.id == ludo.id }, "outside kids mode every game shows")
        assertTrue(kidsGames(emptyList()).none { Section.CASINO.has(it) }, "betting games never reach kids mode")
        val none = kidsGames(emptyList()).map { it.id }
        s.setKidsSafeMode(true); s.setKidsGamesAllowed(none, false)
        assertNull(homeLists(s.state.value).featured, "with everything off there is nothing to show")
        val sc = scene(s, HomePlace(), 393, 852, 1f); sc.run(400); sc.close()
    }

    @Test fun leavingKidsModeNeedsTheGrownUpSum() {
        val s = store(13, false, kids = true); val place = HomePlace()
        val sc = scene(s, place, 393, 852, 1f)
        var now = sc.run(600)
        sc.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Press, androidx.compose.ui.geometry.Offset(337f, 41f)); now = sc.run(64, now)
        sc.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Release, androidx.compose.ui.geometry.Offset(337f, 41f)); now = sc.run(400, now)
        assertEquals("leave", place.gate, "Leave asks for the sum first")
        assertTrue(s.state.value.config.kidsSafeModeEnabled, "and kids mode stays on until it is answered")
        sc.close()
    }

    @Test fun parentPagePictures() {
        val dir = System.getenv("SHOTS")?.let { File(it).apply { mkdirs() } } ?: return
        for (dark in listOf(false, true)) for ((tag, w, h, d) in listOf(Quad("phone", 1080, 2340, 2.75f), Quad("desk", 1440, 900, 1f))) {
            val s = store(if (dark) 22 else 13, dark, kids = true)
            s.setKidsGamesAllowed(listOf("liquid_sort", "snakes_ladders"), false); s.setKidsGamesAllowed(kidsGames(emptyList()).filter { Section.SPORTS.has(it) }.map { it.id }, false)
            s.openParentControls(); s.clearToast()
            val sc = ImageComposeScene(w, h, Density(d)) { TopOfflineGamesApp(s, autoAdvanceSplash = false) }
            val now = sc.run(900)
            File(dir, "parent_${tag}_${if (dark) "dark" else "light"}.png").writeBytes(sc.render(now + 16_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes)
            sc.close()
        }
    }
    private data class Quad(val tag: String, val w: Int, val h: Int, val d: Float)

    private class Size(val tag: String, val w: Int, val h: Int, val d: Float)
    private val sizes = listOf(Size("phone", 1080, 2340, 2.75f), Size("small", 720, 1280, 2.1f), Size("tablet", 1600, 2560, 2f), Size("land", 2340, 1080, 2.75f), Size("desk", 1440, 900, 1f))

    @Test fun pictures() {
        val dir = System.getenv("SHOTS")?.let { File(it).apply { mkdirs() } } ?: return
        val only = System.getenv("SIZES")?.split(",")
        for (dark in listOf(false, true)) for (z in sizes.filter { only == null || it.tag in only }) {
            val tone = if (dark) "dark" else "light"
            fun shot(name: String, s: TopGamesStore, set: suspend (HomePlace) -> Unit = {}) {
                val place = HomePlace()
                val sc = scene(s, place, z.w, z.h, z.d)
                var now = sc.run(160)
                runBlocking { kotlinx.coroutines.withTimeout(5000) { set(place) } }
                now = sc.run(900, now)
                File(dir, "${name}_${z.tag}_$tone.png").writeBytes(sc.render(now + 16_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes)
                sc.close()
            }
            val hour = if (dark) 22 else 13
            shot("home", played(store(hour, dark)))
            shot("homefresh", store(hour, dark))
            shot("homemid", played(store(hour, dark))) { it.home.scrollToItem(5) }
            shot("all", played(store(hour, dark))) { it.browse(null) }
            shot("allcasino", played(store(hour, dark))) { it.browse(Section.CASINO) }
            shot("allsearch", played(store(hour, dark))) { it.browse(null); it.search = "card" }
            shot("homesearch", played(store(hour, dark))) { it.search = "ball" }
            shot("minesaved", played(store(hour, dark))) { it.openMine(0) }
            shot("minelove", played(store(hour, dark))) { it.openMine(1) }
            shot("mineempty", store(hour, dark)) { it.openMine(1) }
            shot("kids", store(hour, dark, kids = true)) { it.home.scrollToItem(3) }
        }
    }

    @Test fun casinoSwitchHidesBettingGamesEverywhere() {
        val s = played(store(14, false))
        val roulette = GameCatalog500.fromId("european_roulette")
        s.toggleFavoriteGame(roulette); s.markGuideSeen(roulette.id); s.openVaultGame(roulette); s.saveGameJson(roulette.id, s.state.value.gameSessionKey, "{}"); s.openHome()
        val st = s.state.value
        fun everywhere(l: HomeLists) = listOf(l.all, l.saved, l.loved, l.recent, listOfNotNull(l.featured)) + l.kinds.values
        val on = homeLists(st, casino = true)
        assertTrue(Section.CASINO in on.kinds, "with the switch on the Casino row shows")
        assertTrue(on.all.any { it.id == roulette.id } && on.loved.any { it.id == roulette.id } && on.saved.any { it.id == roulette.id })
        assertTrue(on.all.any { matches(searchText(it), "roulette") }, "and search finds it")
        assertEquals(on.all.map { it.id }, homeLists(st).all.map { it.id }, "the switch is on for now")
        assertTrue(SHOW_CASINO_GAMES)

        val off = homeLists(st, casino = false)
        assertTrue(Section.CASINO !in off.kinds && Section.CASINO !in Section.kinds(false, casino = false), "no Casino row or chip")
        assertTrue(everywhere(off).all { list -> list.none { isBettingGame(it) } }, "no betting game in any list, row, chip or saved/favourite/continue")
        assertTrue(off.all.none { matches(searchText(it), "roulette") || matches(searchText(it), "poker") || matches(searchText(it), "slots") }, "nor in search")
        assertEquals(GameCatalog500.uniqueGames.count { !isBettingGame(it) && it.id !in GameCatalog500.rummyIds }, off.all.size, "every other game still shows")
        assertTrue(off.kinds.values.all { it.isNotEmpty() })
        for (id in listOf("european_roulette", "club_21_blackjack", "teen_patti_classic")) assertTrue(isBettingGame(GameCatalog500.fromId(id)), "$id counts as betting")
        for (id in listOf("klondike_solitaire", "indian_rummy_13", "ludo_race", "chess_bot")) assertFalse(isBettingGame(GameCatalog500.fromId(id)), "$id is not betting")
    }

    /**
     * The owner's report: right after the app opens, the first swipe on Home sticks, then scrolling is fine.
     * This opens Home in a fresh test (run it alone, so nothing is warmed up before it), waits 200 ms like a person
     * reaching for the screen, then swipes up with a finger and lets it fling, then does the same again later.
     * Every frame is timed as the main thread sees it: the frame itself plus any work handed back to the main thread.
     * A single "main" thread is modelled by [MainLoop], so work an effect does between frames counts, as it would on a phone.
     * Run alone: --tests com.topgames.HomeHubTest.firstSwipeAfterLaunchFrameTimes ; numbers go to stdout and to $SHOTS/first_scroll.txt.
     */
    @Test fun firstSwipeAfterLaunchFrameTimes() {
        val s = played(store(14, false)); val place = HomePlace()
        val main = MainLoop()
        val w = 1080; val h = 2340
        val scene = ImageComposeScene(w, h, Density(2.75f), coroutineContext = main) {
            val st by s.state.collectAsState()
            Look.dark = st.config.brightnessId == "dark"
            MaterialTheme(colorScheme = Look.scheme) {
                Surface(Modifier.fillMaxSize(), color = Sky.now().top, contentColor = Look.Ink) {
                    if (st.currentScreen == VaultScreen.HOME) HomeScreen(st, s, place) else Box(Modifier.fillMaxSize())
                }
            }
        }
        var now = 0L
        val start = System.nanoTime()
        fun frame(before: () -> Unit = {}): Double {
            now += 16_666_667L
            val t = System.nanoTime(); main.pump(); before(); scene.render(now).close(); main.pump()
            return (System.nanoTime() - t) / 1e6
        }
        val firstFrame = frame()
        val waiting = List(12) { frame() }
        fun swipe(): List<Double> {
            val times = mutableListOf<Double>()
            var y = h * .80f; val x = w * .5f
            fun touch(type: androidx.compose.ui.input.pointer.PointerEventType) =
                scene.sendPointerEvent(type, androidx.compose.ui.geometry.Offset(x, y), timeMillis = now / 1_000_000L, type = androidx.compose.ui.input.pointer.PointerType.Touch)
            times += frame { touch(androidx.compose.ui.input.pointer.PointerEventType.Press) }
            repeat(18) { times += frame { y -= 46f; touch(androidx.compose.ui.input.pointer.PointerEventType.Move) } }
            times += frame { touch(androidx.compose.ui.input.pointer.PointerEventType.Release) }
            var still = 0
            while (still < 3 && times.size < 140) { val at = place.home.firstVisibleItemIndex to place.home.firstVisibleItemScrollOffset; times += frame(); still = if (at == (place.home.firstVisibleItemIndex to place.home.firstVisibleItemScrollOffset)) still + 1 else 0 }
            return times
        }
        val first = swipe()
        val firstAt = place.home.firstVisibleItemIndex
        val rest = List(60) { frame() }
        val second = swipe()
        val third = swipe()
        val total = (System.nanoTime() - start) / 1e6
        // How long one cover takes to draw when nothing has drawn it yet: the work a new row costs if its pictures were not made ahead.
        val ink = androidx.compose.ui.text.TextMeasurer(androidx.compose.ui.text.font.createFontFamilyResolver(), Density(2.75f), androidx.compose.ui.unit.LayoutDirection.Ltr, 0)
        val coverTimes = homeLists(s.state.value).all.filter { canKeepCover(it) }.takeLast(40).map { g ->
            val t = System.nanoTime(); paintCover(g, 435, 308, Density(2.75f), ink, false); (System.nanoTime() - t) / 1e6
        }
        scene.close()
        fun List<Double>.line(n: String) = sorted().let { v ->
            "%-26s frames %3d  mean %6.1f ms  p90 %6.1f ms  worst %6.1f ms  over 16.7 ms: %2d  over 8.3 ms: %2d  first five: %s".format(
                n, v.size, v.average(), v[(v.size * .9).toInt().coerceAtMost(v.size - 1)], v.last(), v.count { it > 16.7 }, v.count { it > 8.3 },
                this.take(5).joinToString(" ") { "%.0f".format(it) })
        }
        val text = listOf(
            "Home on a phone (1080x2340 @2.75), fresh start, swipe 200 ms after Home appears (cover cache ${if (CoverCache.enabled) "on" else "off"})",
            "first frame of Home        %.1f ms".format(firstFrame),
            waiting.line("waiting before the touch"),
            first.line("first swipe + fling"),
            rest.line("resting 1 s"),
            second.line("second swipe + fling"),
            third.line("third swipe + fling"),
            coverTimes.line("one cover drawn cold"),
            // The test draws every pixel on the processor each frame (a phone's graphics chip does that part), so a still
            // frame already costs the resting median; what is above it is the work the swipe itself brought.
            rest.sorted()[rest.size / 2].let { floor -> listOf("first" to first, "second" to second, "third" to third).joinToString("\n") { (n, v) ->
                "$n swipe above a still frame: total %.0f ms, frames more than 8 ms above: %d, worst %.0f ms".format(v.sumOf { (it - floor).coerceAtLeast(0.0) }, v.count { it - floor > 8.0 }, v.max() - floor)
            } },
            "first swipe reached row $firstAt; covers kept ${CoverCache.size}; whole run %.0f ms".format(total)
        ).joinToString("\n")
        println(text)
        System.getenv("SHOTS")?.let { File(it).apply { mkdirs() }.resolve("first_scroll.txt").writeText(text + "\n") }
        assertTrue(firstAt > 0, "the first swipe moved Home")
    }

    /** The phone's main thread in a test: work handed to it waits until [pump], between frames, as on Android. */
    private class MainLoop : kotlinx.coroutines.CoroutineDispatcher() {
        private val queue = ArrayDeque<Runnable>()
        override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: Runnable) { synchronized(queue) { queue.addLast(block) } }
        fun pump() { while (true) { val r = synchronized(queue) { queue.removeFirstOrNull() } ?: return; r.run() } }
    }

    /** A grid of 250 tiles scrolled top to bottom twice: the time each frame takes, the old way and with covers kept as pictures. */
    @Test fun twoHundredFiftyTilesScrollSmoothly() {
        val s = store(14, false)
        val games = List(250) { GameCatalog500.uniqueGames[it % GameCatalog500.uniqueGames.size] }
        fun pass(kept: Boolean): List<String> {
            CoverCache.enabled = kept; CoverCache.clear()
            val grid = LazyGridState()
            val scene = ImageComposeScene(1080, 2340, Density(2.75f)) {
                val st by s.state.collectAsState()
                MaterialTheme(colorScheme = Look.scheme) {
                    Surface(Modifier.fillMaxSize(), color = Look.CreamDeep) {
                        LazyVerticalGrid(GridCells.Adaptive(156.dp), Modifier.fillMaxSize(), grid, contentPadding = PaddingValues(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            itemsIndexed(games, key = { i, g -> "$i:${g.id}" }, contentType = { _, _ -> "game" }) { _, g ->
                                GameTile(g, st.config.statsByGame[g.id] ?: GameStats(), false, false, Modifier, {}) {}
                            }
                        }
                    }
                }
            }
            var now = 0L
            fun frame(): Double { now += 16_000_000L; val t = System.nanoTime(); scene.render(now).close(); return (System.nanoTime() - t) / 1e6 }
            frame()
            val first = mutableListOf<Double>()
            while (grid.canScrollForward) { grid.dispatchRawDelta(180f); first += frame() }
            runBlocking { withTimeout(5000) { grid.scrollToItem(0) } }; frame()
            val again = mutableListOf<Double>()
            while (grid.canScrollForward) { grid.dispatchRawDelta(180f); again += frame() }
            scene.close()
            fun List<Double>.line(n: String) = sorted().let { v -> "%-22s frames %3d  mean %5.1f ms  p90 %5.1f ms  worst %6.1f ms  over 16 ms: %d".format(n, v.size, v.average(), v[(v.size * .9).toInt().coerceAtMost(v.size - 1)], v.last(), v.count { it > 16.0 }) }
            assertTrue(grid.firstVisibleItemIndex > 200 || !grid.canScrollForward, "scrolled to the end")
            if (kept) assertTrue(CoverCache.size > 0, "covers were kept")
            return listOf(first.line(if (kept) "kept, first scroll" else "old, first scroll"), again.line(if (kept) "kept, scroll again" else "old, scroll again"))
        }
        try {
            pass(true) // warm the JIT so both measurements are fair
            val report = pass(false) + pass(true)
            val text = "250 tiles, phone 1080x2340, one frame per 180 px of scroll\n" + report.joinToString("\n")
            println(text)
            System.getenv("SHOTS")?.let { File(it).apply { mkdirs() }.resolve("scroll_250.txt").writeText(text + "\n") }
        } finally { CoverCache.enabled = true; CoverCache.clear() }
    }
}
