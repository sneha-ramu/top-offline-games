package com.topgames

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.unit.Density
import com.topgames.core.GameCatalog500
import com.topgames.core.games.*
import com.topgames.ui.games.ParlourFourPlan
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * QA pass 5, card games. Each level is a whole match: the computers and a strong player play it with the game's own
 * rules up to the very last decision of a match the player wins, that moment is saved, and the last move is made on
 * the screen with taps (a card, Knock, Finish, Peg). The result must then come by itself and move to the next level.
 * Patience games with no choices left are played to the end on screen. Endless, the guide, save → reopen and New
 * game are checked for each.
 */
class Qa5CardTest {
    private fun g(id: String) = GameCatalog500.byId(id)!!
    private fun done(q: Qa5) = assertTrue(q.problems.isEmpty(), "${q.folder}: ${q.problems.joinToString("\n")}")

    /** The first state [pick] accepts while [step] plays matches from many shuffles. */
    private fun <S> find(start: (Long) -> S, step: (S, Long) -> S, over: (S) -> Boolean, pick: (S) -> Boolean, tries: Long = 600): S {
        for (q in 1L..tries) { var s = start(q); var n = 0; while (!over(s) && n++ < 40_000) { if (pick(s)) return s; s = step(s, q) } }
        error("no such moment in $tries matches")
    }
    /** Plays on from [s] with [step] until [stop]. */
    private fun <S> run(s0: S, step: (S, Long) -> S, stop: (S) -> Boolean): S { var s = s0; var n = 0; while (!stop(s) && n++ < 2000) s = step(s, 7); return s }

    /** Taps your only card twice (choose, then play) where the four-seat tables put it. */
    private fun lastCard(s: GameScreen, board: String) {
        s.qa5TapWords("Hint", true); s.wait(700)
        val b = s.qa5Board(board); val plan = ParlourFourPlan(Size(b.width, b.height), Density(s.qa5Density), s.qa5Wide)
        val at = b.topLeft + Offset(plan.hand(1)[0], plan.handY); s.duelTap(at); s.wait(500); s.shot("chosen"); s.duelTap(at); s.wait(600)
    }
    /** Hint, then Enter: plays whatever the hint chose. Used for a save in the middle of a hand. */
    private fun hintAndPlay(s: GameScreen) { s.qa5TapWords("Hint", true); s.wait(800); s.qa5Key(Key.Enter); s.wait(2500) }

    // ==================== TRICK GAMES ====================

    private fun callBreakStep(s: CallBreakState, q: Long) = if (s.phase == CallBreakPhase.OVER) CallBreak.deal(s) else CallBreakBot.act(s, if (s.turn == 0) 1f else .25f, CardRandom(s.step * 31L + q))
    private fun callBreakNear(level: Int) = find({ CallBreak.deal(CallBreak.new(level, false, level * 7919L + it)) }, ::callBreakStep, CallBreak::gameOver, { s ->
        s.phase == CallBreakPhase.PLAY && s.turn == 0 && s.hands[0].size == 1 && s.round >= s.rounds && run(s, ::callBreakStep) { it.phase == CallBreakPhase.OVER }.let { CallBreak.gameOver(it) && CallBreak.youWon(it) } })

    @Test fun callBreak() = Qa5("callbreak", g("call_break")).use { q ->
        for (lv in 1..5) q.play(lv, qa5Json(CallBreakState.serializer(), callBreakNear(lv)), 20000) { s -> lastCard(s, "Call Break, round") }
        q.endless(); q.guide()
        q.resume(2, qa5Json(CallBreakState.serializer(), find({ CallBreak.deal(CallBreak.new(2, false, it)) }, ::callBreakStep, CallBreak::gameOver, { it.phase == CallBreakPhase.PLAY && it.turn == 0 && it.hands[0].size == 9 }))) { s -> hintAndPlay(s) }
        done(q)
    }

    private fun spadesStep(s: SpadesState, q: Long) = if (s.phase == SpadesPhase.OVER) Spades.deal(s) else SpadesBot.act(s, if (s.turn % 2 == 0) 1f else .25f, CardRandom(s.step * 31L + q))
    private fun spadesNear(level: Int) = find({ Spades.deal(Spades.new(level, false, level * 7919L + it)) }, ::spadesStep, Spades::gameOver, { s ->
        s.phase == SpadesPhase.PLAY && s.turn == 0 && s.hands[0].size == 1 && run(s, ::spadesStep) { it.phase == SpadesPhase.OVER }.let { Spades.gameOver(it) && Spades.youWon(it) } })

    @Test fun spades() = Qa5("spades", g("classic_spades_4p")).use { q ->
        for (lv in 1..5) q.play(lv, qa5Json(SpadesState.serializer(), spadesNear(lv)), 20000) { s -> lastCard(s, "Spades. Your team") }
        q.endless(); q.guide()
        q.resume(2, qa5Json(SpadesState.serializer(), find({ Spades.deal(Spades.new(2, false, it)) }, ::spadesStep, Spades::gameOver, { it.phase == SpadesPhase.PLAY && it.turn == 0 && it.hands[0].size == 9 }))) { s -> hintAndPlay(s) }
        done(q)
    }

    private fun euchreStep(s: EuchreState, q: Long) = if (s.phase == EuchrePhase.OVER) Euchre.deal(s) else EuchreBot.act(s, if (s.turn % 2 == 0) 1f else .25f, CardRandom(s.step * 31L + q))
    private fun euchreNear(level: Int) = find({ Euchre.deal(Euchre.new(level, false, level * 7919L + it)) }, ::euchreStep, Euchre::gameOver, { s ->
        s.phase == EuchrePhase.PLAY && s.turn == 0 && s.hands[0].size == 1 && run(s, ::euchreStep) { it.phase == EuchrePhase.OVER }.let { Euchre.gameOver(it) && Euchre.youWon(it) } })

    @Test fun euchre() = Qa5("euchre", g("euchre_trump")).use { q ->
        for (lv in 1..5) q.play(lv, qa5Json(EuchreState.serializer(), euchreNear(lv)), 20000) { s -> lastCard(s, "Euchre. Your team") }
        q.endless(); q.guide()
        q.resume(2, qa5Json(EuchreState.serializer(), find({ Euchre.deal(Euchre.new(2, false, it)) }, ::euchreStep, Euchre::gameOver, { it.phase == EuchrePhase.PLAY && it.turn == 0 && it.hands[0].size == 4 }))) { s -> hintAndPlay(s) }
        done(q)
    }

    // ==================== SHEDDING GAMES ====================

    private fun eightsStep(s: EightsState, q: Long) = if (s.phase == EightsPhase.OVER) Eights.deal(s) else EightsBot.act(s, if (s.turn == 0) 1f else .25f, CardRandom(s.step * 5L + q))
    private fun eightsNear(level: Int) = find({ Eights.deal(Eights.new(level, false, level * 7919L + it)) }, ::eightsStep, Eights::matchOver, { s ->
        s.phase == EightsPhase.PLAY && s.turn == 0 && s.hands[0].size == 1 && s.hands[0][0].rank != 8 &&
            EightsBot.act(s, 1f, CardRandom(1)).let { it.hands[0].isEmpty() && Eights.matchOver(it) && Eights.youWon(it) } })

    @Test fun eights() = Qa5("eights", g("crazy_eights_parlor")).use { q ->
        for (lv in 1..5) q.play(lv, qa5Json(EightsState.serializer(), eightsNear(lv)), 15000) { s -> lastCard(s, "Crazy Eights.") }
        q.endless(); q.guide()
        q.resume(2, qa5Json(EightsState.serializer(), find({ Eights.deal(Eights.new(2, false, it)) }, ::eightsStep, Eights::matchOver, { it.phase == EightsPhase.PLAY && it.turn == 0 && it.hands[0].size >= 5 && EightsBot.choose(EightsBot.view(it, 0), 1f, CardRandom(it.step.toLong())) != null }))) { s -> hintAndPlay(s) }
        done(q)
    }

    private fun colourStep(s0: ColourState, q: Long): ColourState {
        if (s0.phase == ColourPhase.OVER) return ColourMatch.round(s0)
        val luck = CardRandom(s0.luck * 31 + s0.step + q); val s = s0; if (s.owes >= 0) return if (s.owes == 0 || ColourBot.calls(50, luck)) ColourMatch.call(s, s.owes) else ColourMatch.forgot(s)
        val (c, k) = ColourBot.choose(ColourBot.view(s), if (s.turn == 0) 1f else .25f, luck)
        return if (c != null) ColourMatch.play(s, c, if (ColourMatch.colour(c) < 0) k else -1) else if (s.phase == ColourPhase.DREW) ColourMatch.keep(s) else ColourMatch.draw(s)
    }
    private fun colourNear(level: Int) = find({ ColourMatch.new(level, false, level * 7919L + it) }, ::colourStep, ColourMatch::matchOver, { s ->
        s.phase == ColourPhase.PLAY && s.turn == 0 && s.owes < 0 && s.hands[0].size == 1 && ColourMatch.colour(s.hands[0][0]) >= 0 && s.hands[0][0] in ColourMatch.playable(s) &&
            ColourMatch.play(s, s.hands[0][0]).let { ColourMatch.matchOver(it) && it.winner == 0 && it.points[0] >= it.points.max() } })

    private fun colourLast(s: GameScreen) {
        s.qa5TapWords("Hint", true); s.wait(700)
        val b = s.qa5Board("Colour Match. Open card"); val plan = qa5Make("MatchPlan", qa5Size(b), Density(s.qa5Density), s.qa5Wide)
        val at = b.topLeft + qa5Off(plan.qa5("mine", 0, 1)) - Offset(0f, (plan.qa5("ch") as Float) * .10f); s.duelTap(at); s.wait(600)
    }

    @Test fun colourMatch() = Qa5("colour", g("color_match_4p_classic")).use { q ->
        for (lv in 1..5) q.play(lv, qa5Json(ColourState.serializer(), colourNear(lv)), 15000) { s -> colourLast(s) }
        q.endless(); q.guide()
        q.resume(2, qa5Json(ColourState.serializer(), find({ ColourMatch.new(2, false, it) }, ::colourStep, ColourMatch::matchOver, { it.phase == ColourPhase.PLAY && it.turn == 0 && it.owes < 0 && it.hands[0].size >= 5 }))) { s -> s.qa5TapWords("Hint", true); s.wait(1200) }
        done(q)
    }

    // ==================== GO FISH ====================

    private fun fishStep(s: GoFishState, q: Long) = if (s.phase == GoFishPhase.SETUP) GoFish.deal(s) else GoFishBot.act(s, if (s.turn == 0) 1f else .25f, CardRandom(s.step * 3L + q))
    private fun fishNear(level: Int) = find({ GoFish.deal(GoFish.new(level, false, level * 7919L + it)) }, ::fishStep, GoFish::gameOver, { s ->
        s.phase == GoFishPhase.PLAY && s.turn == 0 && GoFish.targets(s).isNotEmpty() &&
            GoFish.ask(s, GoFish.targets(s).first(), GoFishBot.choose(GoFishBot.view(s, 0), 1f, CardRandom(1)).second).let { GoFish.gameOver(it) && GoFish.youWon(it) } }, 3000)

    @Test fun goFish() = Qa5("gofish", g("go_fish_ocean")).use { q ->
        for (lv in 1..5) q.play(lv, qa5Json(GoFishState.serializer(), fishNear(lv)), 15000) { s -> s.qa5TapWords("Hint", true); s.wait(800); s.shot("hint"); if (!s.qa5TapWords("Ask ")) q.problem("level $lv: no Ask button after Hint"); s.wait(2500) }
        q.endless(); q.guide()
        q.resume(2, qa5Json(GoFishState.serializer(), find({ GoFish.deal(GoFish.new(2, false, it)) }, ::fishStep, GoFish::gameOver, { it.phase == GoFishPhase.PLAY && it.turn == 0 && it.hands[0].size >= 5 }))) { s -> hintAndPlay(s) }
        done(q)
    }

    // ==================== GIN AND CRIBBAGE ====================

    private fun ginStep(s: GinState, q: Long) = if (s.phase == GinPhase.OVER) Gin.deal(s) else GinBot.act(s, if (s.turn == 0) 1f else .25f, CardRandom(s.step * 17L + q))
    private fun ginNear(level: Int) = find({ Gin.new(level, false, level * 7919L + it) }, ::ginStep, Gin::gameOver, { s ->
        s.turn == 0 && s.phase == GinPhase.DISCARD && Gin.knockCard(s)?.let { c -> Gin.knock(s, c).let { Gin.gameOver(it) && Gin.youWon(it) } } == true })

    @Test fun gin() = Qa5("gin", g("gin_rummy_classic")).use { q ->
        for (lv in 1..5) q.play(lv, qa5Json(GinState.serializer(), ginNear(lv)), 15000) { s -> s.qa5TapWords("Hint", true); s.wait(700); s.shot("hint"); if (!s.qa5TapWords("Knock", true)) q.problem("level $lv: no Knock button when a knock wins"); s.wait(800) }
        q.endless(); q.guide()
        q.resume(2, qa5Json(GinState.serializer(), find({ Gin.new(2, false, it) }, ::ginStep, Gin::gameOver, { it.turn == 0 && it.phase == GinPhase.DRAW && it.step > 6 }))) { s -> s.qa5TapWords("Hint", true); s.wait(800); s.qa5Key(Key.S); s.wait(900); s.qa5TapWords("Hint", true); s.wait(600); s.qa5Key(Key.Enter); s.wait(2500) }
        done(q)
    }

    private fun cribStep(s: CribbageState, q: Long): CribbageState = when {
        Cribbage.showDone(s) -> Cribbage.next(s)
        s.phase == CribbagePhase.DISCARD -> { val p = (0..1).first { !s.thrown[it] }; Cribbage.discard(s, p, CribbageBot.discard(CribbageBot.view(s, p), if (p == 0) .95f else .2f, CardRandom(s.step * 7L + q))) }
        s.phase == CribbagePhase.SHOW -> if (Cribbage.counted(s)) Cribbage.advance(s) else Cribbage.count(s)
        else -> CribbageBot.act(s, if (s.turn == 0) .95f else .2f, CardRandom(s.step * 7L + q))
    }
    private fun cribNear(level: Int) = find({ Cribbage.dealNext(Cribbage.new(level, false, level * 7919L + it)) }, ::cribStep, { Cribbage.gameOver(it) || Cribbage.winner(it) != null }, { s ->
        s.phase == CribbagePhase.SHOW && !Cribbage.counted(s) && Cribbage.showOwner(s) == 0 && s.showStep <= 1 && Cribbage.showItems(s).sumOf { it.points } in 1..12 &&
            Cribbage.winner(Cribbage.count(s)) == 0 && s.front[1] < s.goal }, 2000)

    @Test fun cribbage() = Qa5("cribbage", g("cribbage_board")).use { q ->
        for (lv in 1..5) {
            val near = cribNear(lv); val pts = Cribbage.showItems(near).sumOf { it.points }
            q.play(lv, qa5Json(CribbageState.serializer(), near), 15000) { s -> repeat(pts) { s.qa5TapWords("+", true); s.wait(120) }; s.shot("claim"); if (!s.qa5TapWords("Peg $pts", true)) q.problem("level $lv: no 'Peg $pts' button") ; s.wait(900) }
        }
        q.endless(); q.guide()
        q.resume(2, qa5Json(CribbageState.serializer(), find({ Cribbage.dealNext(Cribbage.new(2, false, it)) }, ::cribStep, Cribbage::gameOver, { it.phase == CribbagePhase.PEG && it.turn == 0 && it.pile.size == 1 }))) { s -> hintAndPlay(s) }
        done(q)
    }

    // ==================== PATIENCE ====================

    private val clockBoard = "Clock Patience."
    @Test fun clock() = Qa5("clock", g("clock_solitaire")).use { q ->
        for (lv in 1..5) q.play(lv, waitMs = 9000) { s ->
            repeat(60) { k -> if (s.store.state.value.activeOutcome != null) return@play; val b = s.qa5Board(clockBoard); s.duelTap(Offset(b.center.x, b.top + b.height * .06f)); s.wait(450); if (k == 8) s.shot("mid") }
        }
        q.endless(); q.guide()
        q.resume(2) { s -> repeat(5) { val b = s.qa5Board(clockBoard); s.duelTap(Offset(b.center.x, b.top + b.height * .06f)); s.wait(450) } }
        done(q)
    }

    private fun pyramidNear(level: Int): Pair<PyramidState, PyramidMove> {
        val s0 = Pyramid.new(level); val k = PyramidSolver(3_000_000); check(k.solve(s0)) { "pyramid level $level cannot be won" }
        var s = s0; for (m in k.moves.dropLast(1)) s = Pyramid.play(s, m); return s.copy(past = emptyList()) to k.moves.last()
    }
    private fun pyramidTap(s: GameScreen, st: PyramidState, i: Int) {
        val b = s.qa5Board("Pyramid. "); val plan = qa5Make("PyramidPlan", qa5Size(b), Density(s.qa5Density), s.qa5Wide)
        val cw = (plan.qa5("cw") as Int).toFloat(); val ch = plan.qa5("ch") as Float; val big = plan.qa5("big") as Float
        val at = if (i == Pyramid.WASTE) qa5Off(plan.qa5("wasteSpot", st.at - 1, st.at)) + Offset(cw * big / 2, ch * big / 2) else qa5Off(plan.qa5("spot", i)) + Offset(cw / 2, ch / 2)
        s.duelTap(b.topLeft + at); s.wait(500)
    }

    @Test fun pyramid() = Qa5("pyramid", g("golden_pyramid_stack")).use { q ->
        for (lv in 1..5) { val (near, last) = pyramidNear(lv)
            q.play(lv, qa5Json(PyramidState.serializer(), near)) { s -> pyramidTap(s, near, last.a); if (last.b != Pyramid.NONE) pyramidTap(s, near, last.b) }
        }
        q.endless(); q.guide()
        q.resume(2) { s -> s.qa5TapWords("Hint", true); s.wait(1500) }
        done(q)
    }

    /** Solver moves until the game offers Finish; then Finish is tapped on screen. */
    private fun <S, M> solitaire(name: String, id: String, ser: kotlinx.serialization.KSerializer<S>, new: (Int) -> S, solve: (S) -> List<M>, play: (S, M) -> S, ready: (S) -> Boolean, clean: (S) -> S) =
        Qa5(name, g(id)).use { q ->
            for (lv in 1..5) {
                val s0 = new(lv); var s = s0; for (m in solve(s0)) { if (ready(s)) break; s = play(s, m) }
                if (!ready(s)) q.problem("level $lv: Finish never offered along the solver's way")
                q.play(lv, qa5Json(ser, clean(s)), 20000) { sc -> if (!sc.qa5TapWords("Finish", true)) { q.problem("level $lv: no Finish button on screen"); sc.qa5Key(Key.F) }; sc.wait(1500); sc.shot("finishing") }
            }
            q.endless(); q.guide()
            q.resume(2) { sc -> sc.qa5TapWords("Hint", true); sc.wait(1800) }
            done(q)
        }

    @Test fun canfield() = solitaire("canfield", "canfield_solitaire", CanfieldState.serializer(), { Canfield.new(it) },
        { s -> val k = CanfieldSolver(400_000); check(k.solve(s)); k.moves }, Canfield::play, Canfield::canFinish, { it.copy(past = emptyList()) })

    @Test fun forty() = solitaire("forty", "forty_thieves", FortyState.serializer(), { Forty.new(it) },
        { s -> val k = FortySolver(400_000); check(k.solve(s)); k.moves }, Forty::play, Forty::canFinish, { it.copy(past = emptyList()) })

    @Test fun freecell() = solitaire("freecell", "freecell_solitaire", FreecellState.serializer(), { Freecell.new(it) },
        { s -> val k = FreecellSolver(400_000); check(k.solve(s)); k.moves }, Freecell::play, { Freecell.finishing(it) != null && !Freecell.won(it) }, { it.copy(past = emptyList()) })
}
