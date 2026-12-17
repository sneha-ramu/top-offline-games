package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.setFriends
import kotlin.test.*

val GoFishEntry: VaultGame get() = GameCatalog500.byId("gin_rummy_classic")!!.copy(id = "go_fish_ocean", title = "Go Fish", subtitle = "Ask, fish and collect books of four")

class GoFishTest {
    private fun l(s: String) = Cards.list(s)
    private fun table(vararg hands: String, ocean: String = "2C 3C") = GoFish.new(3, luck = 1, players = hands.size).copy(phase = GoFishPhase.PLAY, hands = hands.map { l(it) }, ocean = l(ocean), books = List(hands.size) { emptyList() }, turn = 0)

    @Test fun askingAndFishing() {
        var s = table("7H 9C", "7S 7D KC", "4D")
        assertFalse(GoFish.canAsk(s, 1, 5)); assertNotNull(GoFish.why(s, 1, 5))
        s = GoFish.ask(s, 1, 7); assertEquals(l("7H 7S 7D").toSet(), s.hands[0].filter { it.rank == 7 }.toSet()); assertEquals(0, s.turn, "a catch means ask again")
        s = GoFish.ask(s, 2, 9); assertEquals(Cards.of("2C"), s.caught); assertEquals(1, s.turn, "go fish passes the turn"); assertTrue(s.log.last().fished)
        var lucky = table("9H 4S", "KC", ocean = "9D 3C"); lucky = GoFish.ask(lucky, 1, 9); assertTrue(lucky.log.last().lucky); assertEquals(0, lucky.turn)
    }

    @Test fun booksAndEnd() {
        var s = table("7H 7C 7D", "7S KC", ocean = "")
        s = s.copy(books = listOf(List(11) { it + 1 }.filter { it != 7 }.take(11), emptyList()))
        s = GoFish.ask(s, 1, 7); assertTrue(7 in s.books[0]); assertTrue(s.hands[0].isEmpty())
        val full = table("KH KS KD", "KC", ocean = "").copy(books = listOf((1..12).toList(), emptyList()))
        val end = GoFish.ask(full, 1, 13); assertTrue(GoFish.gameOver(end)); assertTrue(GoFish.youWon(end))
    }

    @Test fun computersRememberWhatWasAsked() {
        val v = GoFishView(1, l("7C 2D"), listOf(5, 4, 5), 20, listOf(emptyList(), emptyList(), emptyList()), listOf(GoFishAsk(2, 0, 7, 0, true, false)))
        assertEquals(2 to 7, GoFishBot.choose(v, 1f, CardRandom(3)), "player 2 asked for 7s, so they hold one")
        val fields = GoFishView::class.java.declaredFields.map { it.name }.filter { '$' !in it }.toSet()
        assertEquals(setOf("seat", "mine", "counts", "ocean", "books", "log"), fields)
    }

    private fun game(seed: Long, players: Int, mine: Float, theirs: Float): GoFishState {
        var s = GoFish.deal(GoFish.new(3, luck = seed, players = players), players); var k = 0
        while (!GoFish.gameOver(s)) { s = GoFishBot.act(s, if (s.turn == 0) mine else theirs, CardRandom(seed * 17 + k)); assertTrue(++k < 3000)
            assertEquals(52, s.hands.sumOf { it.size } + s.ocean.size + s.books.sumOf { it.size } * 4) }
        assertEquals(13, GoFish.bookCount(s)); return s
    }

    @Test fun gamesEndAndMemoryCounts() {
        val n = 60
        val good = (1L..n).count { GoFish.youWon(game(it, 2, 1f, .1f)) }; println("# go fish: a good memory beats level 1 in $good of $n")
        for (p in 2..4) game(p * 99L, p, .5f, .5f)
        assertTrue(good > n * .55f)
    }

    private val g = GoFishEntry
    private fun json(s: GoFishState) = GameSaveJson.encodeToString(GoFishState.serializer(), s)
    private fun later(seed: Long, players: Int, test: (GoFishState) -> Boolean): GoFishState {
        for (q in 0..300) { var s = GoFish.deal(GoFish.new(3, false, seed + q, players = players), players); var k = 0
            while (!GoFish.gameOver(s) && k++ < 400) { if (test(s)) return s; s = GoFishBot.act(s, .6f, CardRandom(s.step * 3L + q)) } }
        error("none")
    }

    @Test fun save() { val s = later(4, 3) { it.log.size == 6 }; assertEquals(s, GameSaveJson.decodeFromString(GoFishState.serializer(), json(s))) }

    @Test fun pictures() {
        GameScreen("gofish", g, false).use { it.wait(900); it.shot("setup"); it.duelTapText("Deal"); it.wait(500); it.shot("deal"); it.wait(2400); it.shot("start") }
        val mid = later(3, 3) { it.turn == 0 && it.books.sumOf { b -> b.size } >= 3 && it.hands[0].size >= 4 }.copy(level = 4)
        GameScreen("gofish", g, false, level = 4, save = json(mid)).use { it.wait(1200); it.shot("mid"); it.tap(.13f, .955f); it.wait(600); it.shot("hint"); it.tap(.5f, .955f); it.wait(500); it.shot("heard") }
        GameScreen("gofish", g, true, level = 4, save = json(mid)).use { it.wait(1200); it.shot("mid") }
        GameScreen("gofish", g, false, level = 7, save = json(later(5, 4) { it.turn == 0 && it.books.sumOf { b -> b.size } >= 4 }.copy(level = 7))).use { it.wait(1200); it.shot("four") }
        GameScreen("gofish", g, false, 1280, 800, 1f, level = 4, save = json(mid)).use { it.wait(1200); it.shot("desk") }
        GameScreen("gofish", g, true, 2340, 1080, 2.75f, level = 4, save = json(mid)).use { it.wait(1200); it.shot("side") }
        GameScreen("gofish", g, false, 720, 1280, 2.1f, level = 4, save = json(mid)).use { it.wait(1200); it.shot("small") }
        GameScreen("gofish", g, false, guide = true).use { s -> s.wait(2000); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .755f); s.wait(2400); s.shot("guide$i") } }
    }

    @Test fun friends() = GameScreen("gofish", g, false).use { s ->
        s.store.setFriends(g.id, true); s.wait(900); s.duelTapText("Deal"); s.wait(3000); s.shot("friends_pass")
        runCatching { s.duelTapText("Show my cards") }; s.wait(900); s.shot("friends_hand")
    }
}
