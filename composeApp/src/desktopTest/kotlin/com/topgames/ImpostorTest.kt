package com.topgames

import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.test.*

class ImpostorTest {
    init { WordTestFiles.load("party") }
    private fun json(s: ImpostorState) = GameSaveJson.encodeToString(ImpostorState.serializer(), s)

    @Test fun bankIsLargeAndClean() {
        val cats = Impostor.categories()
        println("    ${cats.size} categories, ${cats.sumOf { it.words.size }} words")
        assertTrue(cats.size >= 25); assertEquals(cats.size, cats.map { it.name }.toSet().size)
        for (c in cats) { assertTrue(c.words.size >= 18, c.name); assertEquals(c.words.size, c.words.toSet().size, c.name); assertTrue(c.words.all { it.length in 2..22 && it.none { ch -> ch.isDigit() } }, c.name) }
    }

    @Test fun roundsDealFairlyAndScore() {
        var s = Impostor.party(1, false, 5, 1, "Any", 0, 42)
        assertEquals(Impostor.roundsFor(1), s.rounds)
        val seenBad = IntArray(5); val words = HashSet<String>()
        repeat(200) { k ->
            val d = Impostor.deal(s.copy(seed = 42 + k, used = emptyList())); assertEquals(1, d.bad.size); seenBad[d.bad[0]]++; words += d.word
            assertTrue(d.word in Impostor.categories().first { it.name == d.category }.words)
        }
        println("    impostor seats over 200 deals: ${seenBad.toList()}, ${words.size} words")
        assertTrue(seenBad.all { it in 20..70 }); assertTrue(words.size > 120)
        // A full party: pass, clues, vote, guess, tally.
        s = Impostor.deal(s)
        repeat(5) { assertEquals(Impostor.PASS, s.phase); s = Impostor.seen(s) }
        assertEquals(Impostor.CLUES, s.phase); s = Impostor.toVote(s)
        val bad = s.bad[0]; val g = Impostor.vote(s, bad); assertEquals(Impostor.GUESS, g.phase)
        assertTrue(s.word in Impostor.choices(g)); assertEquals(6, Impostor.choices(g).toSet().size)
        val miss = Impostor.guess(g, Impostor.choices(g).first { it != s.word }); assertTrue(Impostor.crewWon(miss))
        assertEquals((0 until 5).map { if (it == bad) 0 else 1 }, miss.scores)
        val steal = Impostor.guess(g, s.word); assertFalse(Impostor.crewWon(steal)); assertEquals((0 until 5).map { if (it == bad) 2 else 0 }, steal.scores)
        val wrong = Impostor.vote(s, (bad + 1) % 5); assertEquals(Impostor.TALLY, wrong.phase); assertEquals(2, wrong.scores[bad])
        assertEquals(miss, GameSaveJson.decodeFromString(ImpostorState.serializer(), json(miss)))
        // Words do not repeat within a party, and the party ends after its rounds.
        var p = miss; val played = mutableListOf(s.word)
        while (!Impostor.done(p)) { p = Impostor.next(p); played += p.word; repeat(5) { p = Impostor.seen(p) }; p = Impostor.vote(Impostor.toVote(p), p.bad[0]); p = Impostor.guess(p, "nothing") }
        assertEquals(played.size, played.toSet().size); assertEquals(s.rounds, p.round); assertEquals(p, Impostor.next(p))
        // Two impostors only from six players.
        assertEquals(1, Impostor.party(1, true, 5, 2, "Any", 0, 1).impostors); assertEquals(2, Impostor.party(1, true, 7, 2, "Any", 0, 1).impostors)
        assertEquals(2, Impostor.deal(Impostor.party(1, true, 7, 2, "Animals", 0, 1)).bad.size)
        assertEquals("Animals", Impostor.deal(Impostor.party(1, true, 7, 2, "Animals", 0, 1)).category)
        // Endless never ends.
        var e = Impostor.deal(Impostor.party(1, true, 3, 1, "Any", 0, 9)); repeat(30) { repeat(3) { e = Impostor.seen(e) }; e = Impostor.vote(Impostor.toVote(e), 0); if (e.phase == Impostor.GUESS) e = Impostor.guess(e, e.word); assertFalse(Impostor.done(e)); e = Impostor.next(e) }
        assertEquals(Impostor.PASS, e.phase)
    }

    @Test fun shortTapCannotPassAndReleaseHidesTheWord() {
        val game = GameCatalog500.byId("impostor_party")!!
        SportScreen("private_card", game, false, 360, 760, 1f).use { screen ->
            screen.wait(800)
            screen.tap(.5f, .947f)
            screen.wait(752)
            assertNotNull(screen.textCentre("Done, pass to Owl"))
            screen.tap(.5f, .6f)
            screen.wait(400)
            screen.tap(.5f, .947f)
            screen.wait(480)
            assertNotNull(screen.textCentre("Done, pass to Owl"))
            screen.press(.5f, .6f)
            screen.wait(480)
            assertNull(screen.descriptionCentre("Card face down"))
            screen.release(.5f, .6f)
            screen.wait(32)
            assertNotNull(screen.descriptionCentre("Card face down"))
            screen.tap(.5f, .947f)
            screen.wait(480)
            assertNotNull(screen.textCentre("Done, pass to Bear"))
            assertNotNull(screen.descriptionCentre("Card face down"))
        }
    }

    @Test fun impostorOnScreen() {
        val g = GameCatalog500.byId("impostor_party")!!
        for (dark in listOf(false, true)) StepScreen("impostor", g, dark, level = 2).use { s ->
            s.wait(1200); s.shot("setup")
            s.tap(.5f, .955f); s.wait(900); s.shot("pass")
            // Hold the card to peek.
            s.press(.5f, .5f); s.wait(500); s.shot("peek"); s.release(.5f, .5f); s.wait(400)
        }
        // Each step of a round, from saved games.
        var r = Impostor.deal(Impostor.party(3, false, 6, 1, "Any", 90, 5))
        val bad = r.bad[0]
        StepScreen("impostor", g, false, level = 3, save = json(r.copy(viewer = bad))).use { s -> s.wait(1000); s.press(.5f, .5f); s.wait(500); s.shot("impostor_card"); s.release(.5f, .5f) }
        repeat(6) { r = Impostor.seen(r) }
        StepScreen("impostor", g, false, level = 3, save = json(r)).use { s -> s.wait(4200); s.shot("clues") }
        r = Impostor.toVote(r)
        StepScreen("impostor", g, false, level = 3, save = json(r)).use { s -> s.wait(1000); s.shot("vote"); s.key(androidx.compose.ui.input.key.Key.One); s.wait(400); s.shot("voted") }
        val guess = Impostor.vote(r, bad)
        StepScreen("impostor", g, false, level = 3, save = json(guess)).use { s -> s.wait(1000); s.shot("guess") }
        val tally = Impostor.guess(guess, guess.word)
        StepScreen("impostor", g, true, level = 3, save = json(tally)).use { s -> s.wait(1200); s.shot("tally") }
        // The last round of a party: finishing moves the level on.
        var last = Impostor.deal(Impostor.party(1, false, 4, 1, "Any", 0, 3))
        while (true) { repeat(4) { last = Impostor.seen(last) }; last = Impostor.vote(Impostor.toVote(last), last.bad[0]); last = Impostor.guess(last, "x"); if (Impostor.done(last)) break; last = Impostor.next(last) }
        StepScreen("impostor", g, false, level = 1, save = json(last)).use { s -> s.wait(1000); s.shot("last"); s.key(androidx.compose.ui.input.key.Key.Enter); s.wait(2400); s.shot("won"); assertEquals(2, s.store.statsFor(g).currentLevel) }
        StepScreen("impostor", g, false, 1280, 800, 1f, level = 3, save = json(Impostor.toVote(r))).use { it.wait(1200); it.shot("desk") }
        StepScreen("impostor", g, true, 2340, 1080, 2.75f, level = 3).use { it.wait(1200); it.shot("side") }
        StepScreen("impostor", g, false, 720, 1280, 2.1f, level = 3, save = json(Impostor.settings(Impostor.party(3, false, 10, 2, "Any", 0, 1)))).use { it.wait(1200); it.shot("small") }
        StepScreen("impostor", g, false, guide = true).use { s -> for (p in 0..3) { s.wait(2600); s.shot("guide$p"); s.tap(.68f, .735f); s.wait(500) } }
    }
}
