package com.topgames

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.ArcadeCoverRow
import com.topgames.ui.GameSaveJson
import com.topgames.ui.Look
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.random.Random
import kotlin.test.*

class MoleBopTest {
    private val game get() = GameCatalog500.byId("color_cannon_blast")!!.copy(id = "mole_bop_garden", title = "Mole Bop", subtitle = "Bop the moles, not the bunny")
    private val h = 1f / 120

    /**
     * A player with a reaction time: notices a mole [react] seconds after it shows and bops it, but sometimes is too slow,
     * and now and then bops the bunny by mistake.
     */
    private fun play(r: MoleRun, secs: Float, react: Float = .3f, slow: Float = 0f, bunnyOops: Float = 0f, seed: Int = 1): Float {
        val rng = Random(seed); var t = 0f; val seen = HashMap<Int, Float>()
        while (!r.done && !r.over && t < secs) {
            r.step(h); t += h
            for ((i, hole) in r.state.holes.withIndex()) {
                if (!MoleRules.bopable(hole)) continue
                val wait = seen.getOrPut(hole.id) { react * (.7f + rng.nextFloat() * .6f) + (if (rng.nextFloat() < slow) 3f else 0f) }
                if (hole.t < wait) continue
                if (hole.kind == MoleRules.BUNNY) { if (rng.nextFloat() < bunnyOops * h * 4f) r.bop(i) } else r.bop(i)
            }
            r.events.clear()
        }
        return t
    }

    @Test fun everyLevelIsFinished() {
        val out = ArrayList<String>()
        for (level in (1..20) + listOf(30, 50)) { val r = MoleRun(MoleRules.new(level, false, 0)); val t = play(r, 600f); assertTrue(r.done, "level $level not done")
            out += "$level:${t.toInt()}s/slip${r.state.slips}/${MoleRules.stars(r.state)}*"; if (level <= 5) assertEquals(3, MoleRules.stars(r.state), "level $level: a quick player should get three stars") }
        println(out.joinToString(" "))
    }

    @Test fun aSlowPlayerStillFinishes() {
        for (level in listOf(1, 5, 12, 25)) { val r = MoleRun(MoleRules.new(level, false, 0)); val t = play(r, 900f, react = .9f, slow = .3f, bunnyOops = .5f, seed = level)
            assertTrue(r.done, "level $level: a slow player got stuck"); println("slow level $level: ${t.toInt()} s, ${r.state.slips} slips") }
    }

    @Test fun moleOnlyBopsWhileUp() {
        val r = MoleRun(MoleRules.new(1, false, 0)); while (r.state.holes.none { it.kind != MoleRules.NONE }) r.step(h)
        val i = r.state.holes.indexOfFirst { it.kind != MoleRules.NONE }; r.events.clear()
        r.bop(i); assertEquals(MoleEvent.WHIFF, r.events.single().event, "a mole just starting to rise is not yet bopable"); r.events.clear()
        repeat(30) { r.step(h) }; r.events.clear(); r.bop(i); assertTrue(r.events.any { it.event == MoleEvent.BOP }); assertEquals(1, r.state.bopped)
        r.events.clear(); r.bop(i); assertEquals(MoleEvent.WHIFF, r.events.single().event, "a bopped mole cannot be bopped twice")
    }

    @Test fun hatsTakeTwoAndBunniesCost() {
        val s = MoleRules.new(5, false, 0)
        val hat = MoleRun(s.copy(holes = s.holes.mapIndexed { i, hole -> if (i == 0) MoleHole(MoleRules.HAT, .5f, 2f, 2, id = 9) else hole }))
        hat.bop(0); assertTrue(hat.events.any { it.event == MoleEvent.HAT_OFF }); assertEquals(0, hat.state.bopped); hat.bop(0); assertEquals(1, hat.state.bopped)
        val e = MoleRules.new(1, true, 3); val b = MoleRun(e.copy(holes = e.holes.mapIndexed { i, hole -> if (i == 4) MoleHole(MoleRules.BUNNY, .5f, 2f, id = 9) else hole }, combo = 7))
        b.bop(4); assertEquals(0, b.state.combo); assertEquals(MoleRules.CARROTS - 1, b.state.carrots); assertEquals(1, b.state.bunnyBops)
    }

    @Test fun comboMultiplies() {
        val s = MoleRules.new(1, false, 0); var r = MoleRun(s)
        var total = 0
        for (k in 1..12) { r = MoleRun(r.state.copy(holes = r.state.holes.mapIndexed { i, hole -> if (i == 0) MoleHole(MoleRules.MOLE, .5f, 2f, id = 100 + k) else hole })); r.bop(0); total += 10 * MoleRules.multiplier(k) }
        assertEquals(12, r.state.combo); assertEquals(total, r.state.score); assertEquals(3, MoleRules.multiplier(12))
    }

    @Test fun endlessEndsWhenTheCarrotsAreGone() {
        val good = MoleRun(MoleRules.new(1, true, 3)); play(good, 120f, react = .25f); println("endless quick: ${good.state.bopped} bopped, ${good.state.score} points, ${good.state.carrots} carrots, over=${good.over}"); assertTrue(good.state.bopped > 80)
        for (seed in 1..3) { val r = MoleRun(MoleRules.new(1, true, seed)); play(r, 900f, react = .8f, slow = .25f, seed = seed); assertTrue(r.over, "a sleepy player should run out of carrots"); println("endless sleepy $seed: ${r.state.bopped} bopped") }
        val idle = MoleRun(MoleRules.new(1, true, 9)); var t = 0f; while (!idle.over && t < 120f) { idle.step(h); t += h }; assertTrue(idle.over); println("endless idle ends after ${t.toInt()} s")
    }

    @Test fun saveCarriesOn() {
        val r = MoleRun(MoleRules.new(6, false, 0)); play(r, 8f); val s = r.toState(); assertTrue(s.isUsable)
        assertEquals(s, GameSaveJson.decodeFromString(MoleState.serializer(), GameSaveJson.encodeToString(MoleState.serializer(), s)))
        val b = MoleRun(s); play(b, 600f); assertTrue(b.done)
    }

    @Test fun playOnScreen() {
        val g = game
        fun json(s: MoleState) = GameSaveJson.encodeToString(MoleState.serializer(), s)
        fun after(level: Int, secs: Float, endless: Boolean = false) = json(MoleRun(MoleRules.new(level, endless, 4)).also { play(it, secs, react = .5f) }.toState())
        fun posed(level: Int, endless: Boolean = false, vararg put: Pair<Int, MoleHole>): String { val s = MoleRules.new(level, endless, 4); return json(s.copy(holes = s.holes.mapIndexed { i, h -> put.firstOrNull { it.first == i }?.second ?: h }, bopped = 6, score = 140, combo = 6, time = 9f, nextAt = 99f)) }
        val busy = arrayOf(0 to MoleHole(MoleRules.MOLE, .4f, 9f, id = 1), 2 to MoleHole(MoleRules.HAT, .4f, 9f, 2, id = 2), 4 to MoleHole(MoleRules.BUNNY, .4f, 9f, id = 3), 6 to MoleHole(MoleRules.GOLD, .4f, 9f, id = 4), 7 to MoleHole(MoleRules.MOLE, .4f, 9f, 1, .2f, id = 5))
        GameScreen("mole", g, false).use { s -> s.wait(500); s.shot("start"); s.tap(.5f, .5f); s.wait(2500); s.shot("play") }
        GameScreen("mole", g, false, level = 5, save = posed(5, false, *busy)).use { s -> s.wait(300); s.shot("posed"); s.tap(.5f, .5f); s.wait(200); s.shot("posed_run") }
        GameScreen("mole", g, true, level = 5, save = posed(5, false, *busy)).use { s -> s.tap(.5f, .5f); s.wait(200); s.shot("posed") }
        GameScreen("mole", g, true, level = 9, save = after(9, 15f)).use { s -> s.tap(.5f, .5f); s.wait(600); s.shot("twelve") }
        GameScreen("mole", g, false, endless = true, save = posed(1, true, *busy).replace("\"carrots\":5", "\"carrots\":3")).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("endless") }
        GameScreen("mole", g, true, endless = true, save = after(1, 20f, true)).use { s -> s.tap(.5f, .5f); s.wait(300); s.shot("endless") }
        GameScreen("mole", g, false, level = 1, save = json(MoleRules.new(1, false, 4).let { it.copy(bopped = MoleRules.goal(1) - 1, holes = it.holes.mapIndexed { i, h -> if (i == 3) MoleHole(MoleRules.MOLE, .4f, 9f, id = 7) else h }, nextAt = 99f) })).use { s ->
            s.tap(.5f, .5f); s.wait(100); for (y in listOf(.5f, .55f, .6f, .65f)) for (x in listOf(.3f, .7f)) s.tap(x, y); s.wait(500); s.shot("goal"); s.wait(2000); s.shot("result") }
        GameScreen("mole", g, false, 1280, 800, 1f, level = 4, save = posed(4, false, *busy)).use { s -> s.tap(.5f, .5f); s.wait(200); s.shot("desk") }
        GameScreen("mole", g, true, 2340, 1080, 2.75f, level = 9, save = posed(9, false, *busy)).use { s -> s.tap(.5f, .5f); s.wait(200); s.shot("side") }
        GameScreen("mole", g, false, 720, 1280, 2.1f, level = 2, save = after(2, 8f)).use { s -> s.tap(.5f, .5f); s.wait(400); s.shot("small") }
        GameScreen("mole", g, false, guide = true).use { s -> s.wait(1500); s.shot("guide1"); for (i in 2..4) { s.tap(.65f, .74f); s.wait(1400); s.shot("guide$i") } }
        val dir = System.getenv("SHOTS") ?: return
        // All six covers of this set side by side.
        val base = GameCatalog500.byId("color_cannon_blast")!!
        val six = listOf(g, base.copy(id = "block_drop_fall", title = "Block Drop"), base.copy(id = "sky_hopper_jump", title = "Sky Hopper"), base.copy(id = "swing_hero_rope", title = "Swing Hero"),
            base.copy(id = "paper_plane_glide", title = "Paper Plane"), base.copy(id = "snowball_fight_2p", title = "Snowball Fight"))
        for (dark in listOf(false, true)) { Look.dark = dark; val sc = ImageComposeScene(920, 410, Density(1.5f)) { ArcadeCoverRow(six) }; File(dir, "covers_${if (dark) "dark" else "light"}.png").writeBytes(sc.render(0).encodeToData(EncodedImageFormat.PNG)!!.bytes); sc.close() }
        Look.dark = false
    }
}
