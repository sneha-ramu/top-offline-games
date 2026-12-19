package com.topgames

import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.GameSaveJson
import com.topgames.ui.games.PetLook
import com.topgames.ui.games.drawPet
import com.topgames.ui.games.drawPetFood
import com.topgames.ui.games.drawPetHat
import com.topgames.ui.games.drawPetRoom
import kotlin.test.*

class PetTest {
    @Test fun fullPetCanFinishTheNextFeedingGoal() {
        val s = Pet.new(7, 0L)
        Pet.plan(s, 2, false)
        s.hunger = 100f
        s.asleep = true
        assertFalse(Pet.fetch(s))
        s.asleep = false
        repeat(2) { n ->
            val coins = s.coins
            assertFalse(Pet.feed(s, 0))
            assertTrue(Pet.fetch(s))
            assertFalse(Pet.fetch(s))
            assertEquals(coins, s.coins)
            assertEquals(n, s.tasks.single { it.kind == Pet.FEED }.have)
            assertTrue(Pet.feed(s, 0))
        }
        assertFalse(Pet.canFetch(s))
        assertTrue(Pet.scrub(s, 4f))
        assertTrue(Pet.rinse(s))
        assertTrue(Pet.done(s))
    }

    private val hour = 3_600_000L
    /** A kind carer: looks at the goals and does the next one, playing games well enough, otherwise keeps the rings green. Returns seconds taken, or null. */
    internal fun care(s: PetState, most: Float, until: (PetState) -> Boolean): Float? { val dt = 1f / 10f; var t = 0f; var now = s.seen; var think = 0f
        while (!until(s)) { if (t > most) return null; t += dt; now += 100; Pet.step(s, dt, now); s.events.clear(); val p = s.play
            if (p != null) { if (p.kind == Pet.CATCH) p.things.filter { it.gone < 0f && it.kind != 2 }.maxByOrNull { it.y }?.let { Pet.move(s, it.x) } else p.things.firstOrNull { it.gone < 0f && it.y < .9f }?.let { Pet.pop(s, it.x, it.y) }; continue }
            think -= dt; if (think > 0f) continue; think = .6f; if (s.asleep) continue
            val todo = s.tasks.firstOrNull { it.have < it.need }?.kind ?: Pet.wish(s)
            when (todo) {
                Pet.FEED -> { Pet.go(s, Pet.KITCHEN); if (!Pet.feed(s, 0)) { if (s.hunger >= 96f) { Pet.go(s, Pet.PLAYROOM); if (!Pet.start(s, Pet.CATCH)) { Pet.go(s, Pet.BEDROOM); Pet.bed(s) } } } }
                Pet.WASH -> { Pet.go(s, Pet.BATH); repeat(8) { Pet.scrub(s, .5f) }; Pet.rinse(s) }
                Pet.GAMES, Pet.CATCH -> { Pet.go(s, Pet.PLAYROOM); if (!Pet.start(s, Pet.CATCH)) { Pet.go(s, Pet.BEDROOM); Pet.bed(s) } }
                Pet.BUBBLES -> { Pet.go(s, Pet.PLAYROOM); if (!Pet.start(s, Pet.BUBBLES)) { Pet.go(s, Pet.BEDROOM); Pet.bed(s) } }
                Pet.SLEEP -> { Pet.go(s, Pet.BEDROOM); if (!Pet.bed(s)) { Pet.go(s, Pet.PLAYROOM); Pet.start(s, Pet.BUBBLES) } }
                Pet.TICKLE -> { Pet.go(s, Pet.PLAYROOM); Pet.tickle(s) }
                Pet.FLIES -> { Pet.go(s, Pet.GARDEN); if (s.flies.isNotEmpty()) Pet.catchFly(s, 0) }
                Pet.HAT -> { val h = (0..7).firstOrNull { it !in s.hats && Pet.hatOpen(s, it) }; if (h == null) { if (s.hats.isNotEmpty()) Pet.buy(s, s.hats.first()) } else if (!Pet.buy(s, h)) { if (s.hats.isNotEmpty()) Pet.buy(s, s.hats.first()) else { Pet.go(s, Pet.PLAYROOM); Pet.start(s, Pet.CATCH) } } }
                Pet.HAPPY -> { val low = listOf(s.hunger to 0, s.clean to 1, s.joy to 2, s.rest to 3).minBy { it.first }; when (low.second) { 0 -> { Pet.go(s, Pet.KITCHEN); Pet.feed(s, 1).let { ok -> if (!ok) Pet.feed(s, 0) } }; 1 -> { Pet.go(s, Pet.BATH); repeat(8) { Pet.scrub(s, .5f) }; Pet.rinse(s) }; 2 -> { Pet.go(s, Pet.PLAYROOM); Pet.tickle(s) }; else -> { Pet.go(s, Pet.BEDROOM); Pet.bed(s) } } }
                else -> { Pet.go(s, Pet.PLAYROOM); Pet.tickle(s) } } }
        return t }

    @Test fun everyLevelCanBeDone() { val sb = StringBuilder(); var s = Pet.new(5, 0L)
        for (n in 1..40) { Pet.plan(s, n, false); val t = care(s, 900f) { Pet.done(it) }; assertNotNull(t, "level $n (${s.tasks}) could not be done"); sb.append(" $n:${t.toInt()}s/${Pet.stars(s)}*"); s.coins += 10 }
        println("pet: $sb; coins ${s.coins}, hats ${s.hats}") }
    @Test fun timeAwayIsKind() { val s = Pet.new(3, 0L); val h = Pet.wake(s, 72 * hour); assertEquals(72f, h, .01f); for (v in listOf(s.hunger, s.clean, s.joy, s.rest)) assertTrue(v >= Pet.FLOOR, "never below the floor after days away: $v")
        val q = Pet.new(3, 0L); Pet.wake(q, 2 * hour); assertTrue(q.hunger < 80f && q.hunger > 60f, "two hours makes it a little hungry: ${q.hunger}")
        val z = Pet.new(3, 0L); z.rest = 40f; z.asleep = true; Pet.wake(z, 2 * hour); assertEquals(100f, z.rest, .1f); val low = Pet.new(3, 0L); low.joy = 10f; Pet.wake(low, 24 * hour); assertTrue(low.joy >= 10f, "time away never makes it worse than it was left") }
    @Test fun endlessKeepsGoing() { val s = Pet.new(9, 0L); Pet.plan(s, 1, true); care(s, 3000f) { it.love > 1500 }; println("pet endless: love ${s.love}, friendship ${s.days}, coins ${s.coins}"); assertTrue(s.days >= 10) }
    @Test fun rules() { val s = Pet.new(1, 0L); s.hunger = 50f; assertTrue(Pet.feed(s, 0)); assertEquals(68f, s.hunger, .1f); s.hunger = 99f; assertFalse(Pet.feed(s, 0), "full"); s.coins = 0; s.hunger = 10f; assertFalse(Pet.feed(s, 4), "too dear")
        assertFalse(Pet.rinse(s)); repeat(10) { Pet.scrub(s, .5f) }; assertTrue(Pet.rinse(s)); assertEquals(100f, s.clean); s.rest = 50f; assertTrue(Pet.bed(s)); assertFalse(Pet.tickle(s), "asleep"); repeat(200) { Pet.step(s, .1f, 1000L) }; assertFalse(s.asleep, "wakes when rested")
        assertTrue(Pet.start(s, Pet.CATCH)); repeat(320) { Pet.step(s, .1f, 2000L) }; assertNull(s.play, "games end by themselves"); assertTrue(s.coins >= 2); assertFalse(Pet.go(s, Pet.GARDEN), "garden is not open at level 1")
        assertEquals(Pet.tasks(12), Pet.tasks(12), "the same level asks the same"); val b = GameSaveJson.decodeFromString(PetState.serializer(), GameSaveJson.encodeToString(PetState.serializer(), s)); assertEquals(s, b) }

    @Test fun artSheet() = sheet("pet_art", 2000, 1600) { drawRect(Color(0xFFFFF0F6))
        val looks = listOf(PetLook(), PetLook(giggle = true, hat = 3), PetLook(asleep = true), PetLook(mood = 30f, clean = 20f, hungry = true), PetLook(munch = true, hat = 7), PetLook(soap = 80f), PetLook(tired = true, mood = 50f, hat = 6), PetLook(cheer = true, hat = 2))
        for ((k, l) in looks.withIndex()) drawPet(Offset(130f + k * 245f, 520f), 300f, 1.3f + k, l)
        for (k in 0..7) drawPetHat(Offset(130f + k * 245f, 700f), 180f, k); for (k in listOf(0, 1, 2, 3, 4, 10, 11)) drawPetFood(Offset(130f + (if (k > 9) k - 5 else k) * 245f, 900f), 160f, k)
        for (r in 0..4) { val tl = Offset(20f + r * 396f, 1040f); translate(tl.x, tl.y) { clipRect(0f, 0f, 380f, 540f) { scale(380f / size.width, 540f / size.height, Offset.Zero) { drawPetRoom(r, .62f, false, r == 3) } } } } }
    @Test fun playOnScreen() {
        val g = GameCatalog500.byId("pocket_pet_buddy")!!
        fun screen(name: String, level: Int, dark: Boolean = false, w: Int = 1080, h: Int = 2340, d: Float = 2.75f, endless: Boolean = false, guide: Boolean = false, pet: (PetState) -> Unit = {}): GameScreen {
            DesktopVaultTestControl.inMemoryOnlyForTests = true; DesktopVaultTestControl.clearMemory(); val st = LocalVaultStorage()
            st.saveConfigJson("""{"hasSeenOnboarding":true,"audioPrefsVersion":2,"endlessGames":[${if (endless) "\"pocket_pet_buddy\"" else ""}],"statsByGame":{"pocket_pet_buddy":{"currentLevel":$level}}}""")
            val s = Pet.new(7, System.currentTimeMillis()); Pet.plan(s, level, endless); pet(s); st.saveSlot("pocket_pet_buddy__kept", GameSaveJson.encodeToString(PetState.serializer(), s))
            return GameScreen(name, g, dark, w, h, d, guide = guide, keep = true) }
        screen("pet", 1).use { s -> s.wait(800); s.shot("start"); s.tap(.5f, .45f); s.wait(300); s.shot("tickle"); s.tap(.2f, .86f); s.wait(900); s.shot("fed") }
        screen("pet", 2) { it.clean = 30f; it.room = Pet.BATH }.use { s -> s.wait(600); s.shot("dirty"); s.drag(.4f, .45f, .6f, .5f, 1200) { s.shot("scrub") }; s.drag(.6f, .5f, .4f, .4f, 1500); s.wait(300); s.shot("soapy") }
        screen("pet", 5) { it.room = Pet.PLAYROOM }.use { s -> s.wait(600); s.shot("playroom"); s.tap(.35f, .86f); s.wait(5000); s.shot("catch"); s.drag(.5f, .8f, .3f, .8f, 800); s.wait(4000); s.shot("catch2") }
        screen("pet", 6) { it.room = Pet.PLAYROOM; it.play = PetPlay(Pet.BUBBLES, time = 8f, score = 7, things = MutableList(9) { k -> PetThing(.1f + k * .1f, .2f + (k % 4) * .18f, .2f, if (k == 4) 1 else 0) }) }.use { s -> s.wait(600); s.shot("bubbles") }
        screen("pet", 4, dark = true) { it.room = Pet.BEDROOM; it.asleep = true; it.rest = 30f }.use { s -> s.wait(900); s.shot("asleep") }
        screen("pet", 7) { it.room = Pet.GARDEN; it.coins = 40; it.flies = mutableListOf(.2f, .6f, .8f) }.use { s -> s.wait(900); s.shot("garden"); s.tap(.92f, .2f); s.wait(500); s.shot("hats") }
        screen("pet", 9, endless = true) { it.hat = 2; it.hats = mutableListOf(2); it.love = 340 }.use { s -> s.wait(900); s.shot("endless") }
        screen("pet", 8, w = 1280, h = 800, d = 1f).use { it.wait(900); it.shot("desk") }
        screen("pet", 8, dark = true, w = 2340, h = 1080).use { it.wait(900); it.shot("side") }
        screen("pet", 8, w = 720, h = 1280, d = 2.1f).use { it.wait(900); it.shot("small") }
        screen("pet", 1, guide = true).use { for (p in 1..4) { it.wait(1900); it.shot("guide$p"); it.tap(.65f, .741f); it.wait(500) } }
    }
}
