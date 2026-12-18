package com.topgames

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.topgames.core.GameCatalog500
import com.topgames.core.VaultGame
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * QA pass 5, calm games: each game is played on screen through its first five levels with the moves a player makes,
 * then Endless, the guide, leaving and coming back, and New game. Pictures and notes go to SHOTS/<game>.
 */
class Qa5CalmTest {
    private fun g(id: String, @Suppress("UNUSED_PARAMETER") title: String): VaultGame = GameCatalog500.byId(id)!!
    private fun done(q: Qa5) = assertTrue(q.problems.isEmpty(), "${q.folder}: ${q.problems.joinToString("\n")}")

    // ==================== MEMORY ZOO ====================

    private fun zooCard(s: GameScreen, st: ZooState, i: Int): Offset {
        val b = s.qa5Board("cards face down"); val lay = qa5Make("ZooLay", qa5Size(b), st.cards.size, st.players == 2)
        return b.topLeft + (lay.qa5("card", i) as Rect).center
    }
    private fun zooPlay(s: GameScreen, game: VaultGame, miss: Boolean) {
        var st = s.qa5Saved<ZooState>(game)!!
        if (miss) { val a = 0; val b = st.cards.indices.first { st.cards[it] != st.cards[a] }; s.duelTap(zooCard(s, st, a)); s.wait(300); s.duelTap(zooCard(s, st, b)); s.wait(500); s.shot("miss"); s.wait(1400) }
        repeat(40) {
            st = Zoo.settle(s.qa5Saved<ZooState>(game) ?: return); if (Zoo.won(st)) return
            val (a, b) = Zoo.hint(st) ?: return
            s.duelTap(zooCard(s, st, a)); s.wait(300); s.duelTap(zooCard(s, st, b)); s.wait(700)
            if (it == 1) s.shot("mid")
        }
    }

    @Test fun zoo() = Qa5("zoo", g("kids_memory_zoo", "Memory Zoo")).use { q ->
        for (lv in 1..5) q.play(lv) { s -> zooPlay(s, q.game, lv % 2 == 1) }
        q.endless(); q.guide()
        q.resume(2) { s -> val st = s.qa5Saved<ZooState>(q.game)!!; val (a, b) = Zoo.hint(st)!!; s.duelTap(zooCard(s, st, a)); s.wait(300); s.duelTap(zooCard(s, st, b)); s.wait(900) }
        done(q)
    }

    // ==================== SHAPE SORTER ====================

    private fun sorterLay(s: GameScreen, st: SorterState): Pair<Rect, Any> { val b = s.qa5Board("A toy truck with"); return b to qa5Make("SorterLay", qa5Size(b), st, s.qa5Wide) }
    private fun sorterMove(s: GameScreen, st: SorterState, block: Int, hole: Int) {
        val (b, lay) = sorterLay(s, st); s.duelDrag(b.topLeft + qa5Off(lay.qa5("slot", block)), b.topLeft + qa5Off(lay.qa5("holeAt", hole)), 420); s.wait(700)
    }

    @Test fun sorter() = Qa5("sorter", g("kids_shape_sorter", "Shape Sorter")).use { q ->
        for (lv in 1..5) q.play(lv) { s ->
            var st = s.qa5Saved<SorterState>(q.game)!!
            // A wrong hole first: the block must tumble back and nothing is lost.
            val wrong = st.holes.indices.firstOrNull { !Sorter.fits(st, 0, it) }
            if (wrong != null) { sorterMove(s, st, 0, wrong); s.shot("wrong"); val after = s.qa5Saved<SorterState>(q.game)!!; if (after.inHole[0] >= 0) q.problem("level $lv: a block went into a hole of another shape") }
            repeat(20) { k ->
                st = s.qa5Saved<SorterState>(q.game) ?: return@play; if (Sorter.won(st)) return@play
                val b = Sorter.hint(st)!!.first; sorterMove(s, st, b, Sorter.homeOf(st, b)); if (k == 1) s.shot("mid")
            }
        }
        q.endless(); q.guide()
        q.resume(3) { s -> val st = s.qa5Saved<SorterState>(q.game)!!; val b = Sorter.hint(st)!!.first; sorterMove(s, st, b, Sorter.homeOf(st, b)) }
        done(q)
    }

    // ==================== SPOT THE DIFFERENCE ====================

    private fun spotAt(s: GameScreen, x: Float, y: Float): Offset {
        val b = s.qa5Board("Two pictures."); val lay = qa5Make("SpotterLay", qa5Size(b), s.qa5Wide)
        return b.topLeft + qa5Off(lay.qa5("at", lay.qa5("b"), x, y))
    }

    @Test fun spotter() = Qa5("spot", g("kids_spot_difference", "Spot the Difference")).use { q ->
        for (lv in 1..5) q.play(lv) { s ->
            var st = s.qa5Saved<SpotterState>(q.game)!!
            val away = (0..99).map { (it % 10) / 9f to (it / 10) / 9f }.first { (x, y) -> st.diffs.all { kotlin.math.hypot(it.x - x, it.y - y) > it.r + .08f } }
            s.duelTap(spotAt(s, away.first, away.second)); s.wait(500); s.shot("miss")
            if (s.qa5Saved<SpotterState>(q.game)!!.found.isNotEmpty()) q.problem("level $lv: a tap far from every difference found one")
            for ((i, d) in st.diffs.withIndex()) { s.duelTap(spotAt(s, d.x, d.y)); s.wait(600); if (i == 1) s.shot("mid") }
            st = s.qa5Saved<SpotterState>(q.game) ?: return@play
            if (st.found.size < st.diffs.size && !Spotter.won(st)) q.note("level $lv: found ${st.found.size} of ${st.diffs.size} after tapping each")
        }
        q.endless(); q.guide()
        q.resume(2) { s -> val st = s.qa5Saved<SpotterState>(q.game)!!; s.duelTap(spotAt(s, st.diffs[0].x, st.diffs[0].y)); s.wait(600) }
        done(q)
    }

    // ==================== POP TRAY ====================

    private fun squishTap(s: GameScreen, st: SquishState, i: Int) {
        val b = s.qa5Board("A pop tray."); val lay = qa5Make("SquishLay", qa5Size(b)); s.duelTap(b.topLeft + qa5Off(lay.qa5("at", st.bubbles[i]))); s.wait(90)
    }

    @Test fun squish() = Qa5("squish", g("silicone_pop_it_3d", "Pop Tray")).use { q ->
        for (lv in 1..5) q.play(lv) { s ->
            var turns = 0
            repeat(400) { k ->
                val st = s.qa5Saved<SquishState>(q.game) ?: return@play; if (Squish.won(st)) return@play
                val up = st.down.indices.filter { !st.down[it] }.let { all -> if (st.marks.isNotEmpty()) all.filter { it in st.marks } else all }
                if (up.isEmpty()) { if (++turns > 6) { q.problem("level $lv: turned over $turns times without winning"); return@play }; s.qa5TapWords("Turn over"); s.wait(1300); s.shot("turned$turns") }
                else { for (i in up) squishTap(s, st, i); s.wait(400) }
                if (k == 0) s.shot("mid")
            }
        }
        q.endless(); q.guide()
        q.resume(3) { s -> val st = s.qa5Saved<SquishState>(q.game)!!; for (i in 0 until 4) squishTap(s, st, i); s.wait(400) }
        done(q)
    }

    // ==================== JIGSAW ====================

    private fun jigsawPlace(s: GameScreen, st: JigsawState, i: Int) {
        val b = s.qa5Board("A jigsaw of"); val lay = qa5Make("JigsawLay", qa5Size(b), st, s.qa5Wide)
        val from = b.topLeft + qa5Off(lay.qa5("loose", st.pieces[i])); val to = b.topLeft + qa5Off(lay.qa5("home", i, st))
        s.duelDrag(from, to, 500); s.wait(500)
    }

    @Test fun jigsaw() = Qa5("jigsaw", g("kids_magnetic_jigsaw", "Jigsaw")).use { q ->
        for (lv in 1..5) q.play(lv) { s ->
            repeat(40) { k ->
                val st = s.qa5Saved<JigsawState>(q.game) ?: return@play; if (Jigsaw.won(st)) return@play
                val (i, _) = Jigsaw.hint(st) ?: return@play; jigsawPlace(s, st, i); if (k == 1) s.shot("mid")
            }
        }
        q.endless(); q.guide()
        q.resume(2) { s -> val st = s.qa5Saved<JigsawState>(q.game)!!; jigsawPlace(s, st, Jigsaw.hint(st)!!.first) }
        done(q)
    }

    // ==================== COLOURING BOOK ====================

    private fun crayonTap(s: GameScreen, page: Int, r: Int) {
        val b = s.qa5Board("A colouring page of"); val side = min(b.width, b.height); val m = side * .05f; val unit = (side - 2 * m) / 100f
        val o = Offset(b.left + (b.width - side) / 2 + m, b.top + (b.height - side) / 2 + m); val (x, y) = CrayonBook.spot(page, r)
        s.duelTap(o + Offset(x * unit, y * unit)); s.wait(450)
    }

    @Test fun crayon() = Qa5("crayon", g("kids_travel_coloring", "Colouring Book")).use { q ->
        for (lv in 1..5) q.play(lv) { s ->
            repeat(30) { k ->
                val st = s.qa5Saved<CrayonState>(q.game) ?: return@play; if (CrayonBook.won(st)) return@play
                val r = st.pic.fills.indices.first { !CrayonBook.coloured(st.pic, it) }; crayonTap(s, st.pic.page, r); if (k == 2) s.shot("mid")
            }
        }
        q.endless(); q.guide()
        q.resume(3) { s -> val st = s.qa5Saved<CrayonState>(q.game)!!; crayonTap(s, st.pic.page, 0); crayonTap(s, st.pic.page, 1) }
        done(q)
    }

    // ==================== STICKER SCENES ====================

    private fun stickerTap(s: GameScreen, k: Int) {
        val b = s.qa5Board("Sticker book, the"); val lay = qa5Make("SbLay", qa5Size(b), s.qa5Wide); s.duelTap(b.topLeft + qa5Off(lay.qa5("slot", k % 6))); s.wait(350)
    }

    @Test fun stickers() = Qa5("stickers", g("kids_sticker_scenes", "Sticker Scenes")).use { q ->
        for (lv in 1..5) q.play(lv) { s ->
            s.wait(2500)
            repeat(StickerBook.need(lv) + 4) { k -> if (s.store.state.value.activeOutcome != null) return@play; stickerTap(s, k); if (k == 4) s.shot("mid") }
        }
        q.endless(); q.guide()
        q.resume(2, kept = "kids_sticker_scenes__kept") { s -> s.wait(2500); stickerTap(s, 0); stickerTap(s, 1) }
        done(q)
    }

    // ==================== TRAIN BUILDER ====================

    private fun trainLay(s: GameScreen, st: TrainState): Pair<Rect, Any> { val b = s.qa5Board("A toy train set with"); return b to qa5Make("TtLay", qa5Size(b), s.qa5Wide, st.cols, st.rows) }

    @Test fun train() = Qa5("train", g("kids_train_track", "Train Builder")).use { q ->
        for (lv in 1..5) q.play(lv, waitMs = 30000) { s ->
            s.wait(1500)
            repeat(12) { k ->
                val st = s.qa5Saved<TrainState>(q.game) ?: return@play; if (TrainSet.joined(st) || TrainSet.won(st)) return@play
                val path = TrainSet.hintPath(st); if (path.size < 2) { q.problem("level $lv: no hint path"); return@play }
                val (b, lay) = trainLay(s, st); s.qa5Path(path.map { b.topLeft + qa5Off(lay.qa5("centre", it)) }); s.wait(700); if (k == 0) s.shot("mid")
            }
        }
        q.endless(); q.guide()
        q.resume(3) { s -> s.wait(1500); val st = s.qa5Saved<TrainState>(q.game)!!; val p = TrainSet.hintPath(st).take(3); val (b, lay) = trainLay(s, st); s.qa5Path(p.map { b.topLeft + qa5Off(lay.qa5("centre", it)) }); s.wait(700) }
        done(q)
    }

    // ==================== SAND GARDEN ====================

    private fun sandStroke(s: GameScreen, pts: List<Int>) {
        val b = s.qa5Board("A sand garden."); val u = b.width
        val run = if (pts.size == 1) listOf(pts[0], pts[0] + 1) else pts
        s.qa5Path(run.map { b.topLeft + Offset(SandGarden.ux(it) * u, SandGarden.uy(it) * u) }, 3); s.wait(500)
    }

    @Test fun sand() = Qa5("sand", GameCatalog500.byId("kinetic_sand_studio")!!).use { q ->
        for (lv in 1..5) q.play(lv) { s ->
            repeat(16) { k ->
                val st = s.qa5Saved<SandState>(q.game) ?: return@play; if (SandGarden.won(st) || s.store.state.value.activeOutcome != null) return@play
                val (a, b, _) = SandGarden.hint(st) ?: return@play; sandStroke(s, sandAlong(st, a, b)); if (k == 1) s.shot("mid")
            }
        }
        q.endless(); q.guide()
        q.resume(2) { s -> val st = s.qa5Saved<SandState>(q.game)!!; val (a, b, _) = SandGarden.hint(st)!!; sandStroke(s, sandAlong(st, a, b)) }
        done(q)
    }

    // ==================== NEWTON'S CRADLE ====================

    private fun cradleSwing(s: GameScreen, st: CradleState, ball: Int, angle: Float = .62f) {
        val b = s.qa5Board("A cradle of"); val rig = CradleRig(st.balls, st.material)
        val half = rig.pivot(rig.count - 1) + rig.length * .74f + rig.radius + .35f; val w = half * 2 + 1f; val h = rig.length + rig.radius + 2.35f
        val u = min(b.width / w, b.height * .80f / h); val o = b.topLeft + Offset(b.width / 2, (b.height * .80f - h * u) / 2 + .85f * u)
        fun p(x: Float, y: Float) = o + Offset(x * u, y * u)
        val from = p(rig.pivot(ball), rig.length); val n = 18
        s.qa5Path((0..n).map { k -> val a = -angle * k / n; p(rig.pivot(ball) + sin(a) * rig.length, cos(a) * rig.length) }.let { listOf(from) + it }, 2)
    }

    @Test fun cradle() = Qa5("cradle", GameCatalog500.byId("newton_cradle_3d")!!).use { q ->
        for (lv in 1..5) q.play(lv, waitMs = 4000) { s ->
            repeat(8) { k ->
                if (s.store.state.value.activeOutcome != null) return@play
                val st = s.qa5Saved<CradleState>(q.game) ?: return@play
                when (st.goal) {
                    CradleGoal.MATERIAL -> if (st.material.ordinal != st.need) { s.qa5TapWords(CradleMaterial.entries[st.need].word.replaceFirstChar { it.uppercase() }, true); s.wait(600); s.shot("material") }
                    CradleGoal.SLOW -> if (!st.slow) { s.qa5TapWords("Slow", true); s.wait(500) }
                    CradleGoal.LONG -> if (st.material != CradleMaterial.STEEL) { s.qa5TapWords("Steel", true); s.wait(500) }
                    else -> {}
                }
                val now2 = s.qa5Saved<CradleState>(q.game)!!
                cradleSwing(s, now2, if (now2.goal == CradleGoal.LIFT) now2.need - 1 else 0); s.wait(400); if (k == 0) s.shot("swing")
                var t = 0; while (s.store.state.value.activeOutcome == null && t < 9000) { s.wait(500); t += 500 }
                if (k == 0) s.shot("after")
            }
        }
        q.endless(); q.guide()
        q.resume(2) { s -> val st = s.qa5Saved<CradleState>(q.game)!!; cradleSwing(s, st, 0); s.wait(1500) }
        done(q)
    }

    // ==================== KOI POND ====================

    private fun koiAt(s: GameScreen, x: Float, y: Float): Offset { val b = s.qa5Board("A koi pond with"); return b.topLeft + Offset(x * b.width, y * b.width / .72f) }
    private fun koiNear(level: Int, seed: Int): KoiPondState {
        var st = KoiPond.new(level, false, seed)
        repeat(st.goal - 1) { i -> st = when (st.task) { 0 -> KoiPond.fed(st); 2 -> KoiPond.gathered(st); else -> { var r = st; repeat(2) { r = KoiPond.rock(r, i) }; r } } }
        return if (st.task == 0) st.copy(food = true) else st
    }

    @Test fun koi() = Qa5("koi", g("pond_ripple_zen", "Koi Pond")).use { q ->
        for (lv in 1..5) q.play(lv, qa5Json(KoiPondState.serializer(), koiNear(lv, lv * 7)), waitMs = 3000) { s ->
            s.wait(4500)
            repeat(10) { k ->
                if (s.store.state.value.activeOutcome != null) return@play
                val st = s.qa5Saved<KoiPondState>(q.game) ?: return@play
                when (st.task) {
                    0 -> { for (p in listOf(.5f to .5f, .35f to .4f, .65f to .6f)) { s.duelTap(koiAt(s, p.first, p.second)); s.wait(300) }; s.wait(3500) }
                    2 -> { val c = koiAt(s, .5f, .55f); val (w, h) = s.duelSize(); s.press(c.x / w, c.y / h); repeat(20) { s.wait(500); if (s.store.state.value.activeOutcome != null) return@repeat }; s.release(c.x / w, c.y / h); s.wait(500) }
                    else -> { val t = st.targets.firstOrNull { !it.woken } ?: return@play; repeat(2) { s.duelTap(koiAt(s, t.x, t.y) + Offset(24f, 6f)); s.wait(1300) } }
                }
                if (k == 0) s.shot("acting")
            }
        }
        q.endless(); q.guide()
        // Level 3 (gather the koi): a tap makes a ripple and changes the save but cannot finish the level.
        q.resume(3) { s -> s.wait(4500); s.duelTap(koiAt(s, .5f, .5f)); s.wait(900); s.duelTap(koiAt(s, .3f, .6f)); s.wait(900) }
        done(q)
    }

    // ==================== DOMINO CASCADE ====================

    private val cascadeSolve = CascadeTest::class.java.getDeclaredMethod("solve", CascadeState::class.java).apply { isAccessible = true }
    private fun cascadeBuilt(level: Int): CascadeState {
        for (seed in 1..60) { val s = cascadeSolve.invoke(CascadeTest(), Cascade.new(level, false, seed)) as CascadeState; if (Cascade.simulate(s).first.all { it }) return s }
        error("no table of level $level is rung by the simple builder")
    }

    @Test fun cascade() = Qa5("cascade", g("wooden_dominoes_zen", "Domino Cascade")).use { q ->
        for (lv in 1..5) q.play(lv, qa5Json(CascadeState.serializer(), cascadeBuilt(lv))) { s -> s.qa5TapWords("Go", true); s.wait(900); s.shot("falling") }
        q.endless(); q.guide()
        q.resume(2) { s -> val b = s.qa5Board("A domino table."); s.duelDrag(b.topLeft + Offset(b.width * .25f, b.height * .8f), b.topLeft + Offset(b.width * .55f, b.height * .82f), 600); s.wait(600) }
        done(q)
    }

    // ==================== PIZZA CHEF ====================

    private fun pizzaTo5(start: PizzaState): PizzaState {
        var s = start; while (s.stage == 0) s = Pizza.rollBy(s, .13f)
        s = Pizza.goOn(Pizza.spread(s, Pizza.inside)); if (s.wantsCheese) s = Pizza.spread(s, Pizza.inside); s = Pizza.goOn(s)
        var a = 0f; for (k in 0 until Pizza.KINDS) repeat(s.order[k]) { a += 1f; s = Pizza.drop(s, k, .6f * cos(a), .6f * sin(a)) }
        s = Pizza.oven(Pizza.goOn(s)); repeat(400) { s = Pizza.baking(s, 1f / 60f) }
        return Pizza.goOn(s)
    }
    private fun pizzaNear(level: Int): PizzaState {
        var s = Pizza.new(level, false, level * 11)
        while (s.served.size < s.need - 1) s = Pizza.serve(Pizza.goOn(Pizza.cut(pizzaTo5(s), 30f)), level * 100 + s.served.size)
        return pizzaTo5(s)
    }

    @Test fun pizza() = Qa5("pizza", g("kids_pizza_chef", "Pizza Chef")).use { q ->
        for (lv in 1..5) q.play(lv, qa5Json(PizzaState.serializer(), pizzaNear(lv)), waitMs = 12000) { s ->
            val b = s.qa5Board("A pizza kitchen."); s.duelDrag(b.topLeft + Offset(b.width * .2f, b.height * .42f), b.topLeft + Offset(b.width * .8f, b.height * .6f), 300); s.wait(500); s.shot("cut")
            if (!s.qa5TapWords("Next step")) q.problem("level $lv: no Next step button at the slicing step")
        }
        q.endless(); q.guide()
        q.resume(2) { s -> val b = s.qa5Board("A pizza kitchen."); repeat(3) { s.duelDrag(b.topLeft + Offset(b.width * .35f, b.height * .5f), b.topLeft + Offset(b.width * .65f, b.height * .52f), 220) }; s.wait(500) }
        done(q)
    }
}

fun <T> qa5Json(ser: kotlinx.serialization.KSerializer<T>, s: T): String = GameSaveJson.encodeToString(ser, s)
