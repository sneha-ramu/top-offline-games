package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Star Wing: a little ship that follows the finger and fires by itself; waves of space critters fly in along curves,
 * settle into a formation, swoop down now and then and drop slow, round shots. The field is 10 wide and [WingRun.h]
 * high (the screen decides, 14 to 18), y grows down.
 * The ship wears a shield of three; a hit takes one, and it grows back when the ship stays clear for a while. In a level
 * an empty shield only dazes the ship (it costs a star), so a level can always be finished. In Endless an empty shield
 * ends the flight. A boss comes every fifth level, and every sixth wave in Endless.
 */
@Serializable data class WingState(
    val level: Int = 1, val endless: Boolean = false, val seed: Int = 1, val wave: Int = 0,
    val score: Int = 0, val power: Int = 1, val shield: Int = 3, val knocks: Int = 0, val kills: Int = 0
) { val isUsable get() = level >= 1 && wave >= 0 && power in 1..4 && shield in 0..3 && knocks >= 0 && score >= 0 }

enum class WingKind(val r: Float, val hp: Int, val points: Int) { BEE(.46f, 1, 10), SAUCER(.56f, 2, 20), CRAB(.6f, 3, 30), DART(.46f, 1, 25), BOSS(1.9f, 60, 500) }
enum class WingGift { POWER, SHIELD, BURST }
enum class WingEvent { SHOT, HIT, POP, BOSS_HIT, BOSS_DOWN, GIFT, POWER, SHIELD, BURST, OUCH, DAZED, SHIELD_BACK, WAVE, BOSS, FOE_SHOT, WON, OVER }

class WingFoe(val kind: WingKind, val slotX: Float, val slotY: Float, val wait: Float, val fromLeft: Boolean, hp: Int) {
    var x = if (fromLeft) -1.5f else 11.5f; var y = -1.5f; var px = x; var py = y
    var hp = hp; val most = hp
    /** 0 waiting, 1 flying in, 2 in formation, 3 swooping, 4 coming back from the top. */
    var mode = 0; var age = 0f; var t = 0f; var hurt = 0f
    var sx = 0f; var sy = 0f; var dir = 1f; var cool = 0f
    val alive get() = hp > 0
}
class WingShot(var x: Float, var y: Float, val vx: Float, val vy: Float, val mine: Boolean) { var px = x; var py = y; var gone = false }
class WingDrop(val gift: WingGift, var x: Float, var y: Float) { var age = 0f; var gone = false }
class WingHappening(val event: WingEvent, val x: Float = 0f, val y: Float = 0f, val kind: WingKind? = null, val gift: WingGift? = null)

object Wing {
    const val W = 10f; const val HZ = 120; const val SHIP_R = .7f; const val SHIP_HIT = .34f
    fun waves(s: WingState) = if (s.endless) Int.MAX_VALUE else 3 + min(4, (s.level - 1) / 3)
    fun boss(s: WingState, wave: Int) = if (s.endless) (wave + 1) % 6 == 0 else s.level % 5 == 0 && wave == waves(s) - 1
    fun tough(s: WingState, wave: Int) = if (s.endless) min(1f, wave / 28f) else min(1f, (s.level - 1) / 32f + wave * .02f)
    fun stars(knocks: Int) = if (knocks == 0) 3 else if (knocks == 1) 2 else 1
    fun new(level: Int, endless: Boolean, seed: Int) = WingState(level, endless, if (endless) seed else level * 613 + 5)

    /** The critters of one wave, in the order they fly in. */
    fun wave(s: WingState, wave: Int): List<WingFoe> {
        val t = tough(s, wave); val r = Random(s.seed * 31L + wave * 7919L)
        if (boss(s, wave)) return listOf(WingFoe(WingKind.BOSS, 5f, 3.2f, .4f, r.nextBoolean(), (60 + 90 * t + if (s.endless) wave * 4 else s.level * 3).toInt()))
        val cols = if (t < .2f) 5 else if (t < .55f) 6 else 7; val rows = if (t < .12f) 2 else if (t < .5f) 3 else 4
        val out = ArrayList<WingFoe>(); val gapX = 7.4f / (cols - 1); var n = 0
        for (row in 0 until rows) for (c in 0 until cols) {
            if (rows >= 3 && (row + c + wave) % 5 == 4 && r.nextFloat() < .6f) continue
            val kind = when { row == 0 && (t > .08f || wave > 0) -> WingKind.CRAB; row == 1 && rows > 2 -> WingKind.SAUCER; t > .25f && r.nextFloat() < .18f + .2f * t -> WingKind.DART; row == rows - 1 && rows == 2 && wave % 2 == 1 -> WingKind.SAUCER; else -> WingKind.BEE }
            val hp = kind.hp + (if (kind == WingKind.CRAB) (t * 2.5f).toInt() else if (kind == WingKind.SAUCER && t > .6f) 1 else 0)
            val group = n / 4; out += WingFoe(kind, 1.3f + c * gapX, 1.6f + row * 1.25f, group * 1.05f + (n % 4) * .2f, group % 2 == 0, hp); n++
        }
        return out
    }
}

class WingRun(val start: WingState) {
    /** How high the field is, set by the screen. */
    var h = 16f
    var x = 5f; var y = 13f; var px = x; var py = y; var tx = 5f; var ty = 13f
    var bank = 0f; private set
    val foes = ArrayList<WingFoe>(); val shots = ArrayList<WingShot>(); val drops = ArrayList<WingDrop>(); val events = ArrayList<WingHappening>()
    var wave = start.wave; private set
    var score = start.score; private set
    var power = start.power; private set
    var shield = start.shield; private set
    var knocks = start.knocks; private set
    var kills = start.kills; private set
    var time = 0f; private set
    /** Seconds the ship cannot be hurt, after a hit. */
    var safe = 0f; private set
    var dazed = 0f; private set
    /** Seconds until the next wave flies in, while the field is empty. */
    var rest = 1.2f; private set
    var done = false; private set
    var over = false; private set
    var bossTime = 0f; private set
    private var fire = 0f; private var since = 0f; private var dive = 3f; private var waveKills = 0
    private val rng = Random(start.seed * 17L + start.wave * 101L + start.level)
    val total = Wing.waves(start)
    val boss get() = foes.firstOrNull { it.kind == WingKind.BOSS && it.alive }
    val tough get() = Wing.tough(start, wave)
    /** Past the hardest wave Endless keeps warming up: the critters fire more often and faster, so every flight ends one day. */
    private val heat get() = if (start.endless) 1f + max(0, wave - 26) * .07f else 1f

    init { if (shield <= 0) shield = 1 }

    fun move(dx: Float, dy: Float) { tx = (tx + dx).coerceIn(.6f, Wing.W - .6f); ty = (ty + dy).coerceIn(h * .5f, h - 1f) }
    fun put(nx: Float, ny: Float) { tx = nx.coerceIn(.6f, Wing.W - .6f); ty = ny.coerceIn(h * .5f, h - 1f) }

    fun step(dt: Float) {
        px = x; py = y; for (f in foes) { f.px = f.x; f.py = f.y }; for (s in shots) { s.px = s.x; s.py = s.y }
        if (done || over) return
        time += dt; safe = max(0f, safe - dt); dazed = max(0f, dazed - dt); since += dt
        ty = ty.coerceIn(h * .5f, h - 1f)
        val ox = x; x += (tx - x) * min(1f, dt * 18f); y += (ty - y) * min(1f, dt * 18f); bank += (((x - ox) / dt / 12f).coerceIn(-1f, 1f) - bank) * min(1f, dt * 10f)
        // In Endless the shield grows back ever more slowly, so a flight always ends one day.
        if (since > (if (start.endless) 14f + wave * .6f else 8f) && shield < 3) { shield++; since = 4.5f; events += WingHappening(WingEvent.SHIELD_BACK, x, y) }
        // The empty field between waves.
        if (foes.none { it.alive }) {
            if (foes.isNotEmpty()) { foes.clear(); if (!start.endless && wave + 1 >= total) { done = true; events += WingHappening(WingEvent.WON); return }; wave++; rest = 1.6f; waveKills = 0 }
            rest -= dt; if (rest <= 0f) { foes += Wing.wave(start, wave); events += WingHappening(if (boss != null) WingEvent.BOSS else WingEvent.WAVE); dive = 3.5f - 1.5f * tough }
        }
        // Firing.
        fire -= dt; if (fire <= 0f && dazed <= 0f && foes.any { it.alive && it.mode > 0 }) { fire = .16f; volley() }
        for (s in shots.toList()) { s.x += s.vx * dt; s.y += s.vy * dt; if (s.y < -1f || s.y > h + 1f || s.x < -1f || s.x > Wing.W + 1f) s.gone = true }
        for (f in foes.toList()) if (f.alive) fly(f, dt)
        dive -= dt; if (dive <= 0f) { dive = (3.4f - 1.9f * tough) * (.7f + .6f * rng.nextFloat()) / heat; foes.filter { it.alive && it.mode == 2 && it.kind != WingKind.BOSS }.let { c -> c.filter { it.kind == WingKind.DART }.randomOrNull(rng) ?: c.randomOrNull(rng) }?.let { f -> f.mode = 3; f.t = 0f; f.sx = f.x; f.sy = f.y; f.dir = if (x > f.x) 1f else -1f } }
        // My shots against critters.
        for (s in shots.toList()) if (s.mine && !s.gone) for (f in foes.toList()) if (f.alive && f.mode > 0) { val hit = if (f.kind == WingKind.BOSS) abs(s.x - f.x) < 2.1f && abs(s.y - f.y) < 1.3f else hypot(s.x - f.x, s.y - f.y) < f.kind.r + .12f; if (hit) { s.gone = true; hurt(f, 1); break } }
        // Their shots and bodies against the ship.
        for (s in shots.toList()) if (!s.mine && !s.gone && hypot(s.x - x, s.y - y) < Wing.SHIP_HIT + .2f) { s.gone = true; ouch() }
        for (f in foes.toList()) if (f.alive && f.mode > 0 && f.kind != WingKind.BOSS && hypot(f.x - x, f.y - y) < Wing.SHIP_HIT + f.kind.r * .8f) { hurt(f, 99); ouch() }
        boss?.let { b -> if (abs(b.x - x) < 1.8f && abs(b.y - y) < 1.1f) ouch() }
        for (d in drops.toList()) { d.age += dt; d.y += dt * 2.4f; d.x += sin(d.age * 3f) * dt * .4f; if (hypot(d.x - x, d.y - y) < 1f) { d.gone = true; take(d.gift) } else if (d.y > h + 1f) d.gone = true }
        shots.removeAll { it.gone }; drops.removeAll { it.gone }
    }

    private fun volley() {
        val sp = -19f
        fun bolt(dx: Float, vx: Float = 0f) { shots += WingShot(x + dx, y - .7f, vx, sp, true) }
        when (power) { 1 -> bolt(0f); 2 -> { bolt(-.22f); bolt(.22f) }; 3 -> { bolt(0f); bolt(-.25f, -2.2f); bolt(.25f, 2.2f) }; else -> { bolt(-.15f); bolt(.15f); bolt(-.35f, -2.6f); bolt(.35f, 2.6f); bolt(-.6f, -5f); bolt(.6f, 5f) } }
        events += WingHappening(WingEvent.SHOT, x, y)
    }

    private fun fly(f: WingFoe, dt: Float) {
        f.age += dt; f.hurt = max(0f, f.hurt - dt); f.cool -= dt
        val sway = sin(time * .7f) * .55f; val bob = sin(time * 1.6f + f.slotX) * .15f
        when (f.mode) {
            0 -> if (f.age >= f.wait) { f.mode = 1; f.t = 0f; f.sx = f.x; f.sy = f.y }
            1 -> { f.t += dt / (if (f.kind == WingKind.BOSS) 2.2f else 1.7f); val k = min(1f, f.t); val e = k * k * (3 - 2 * k)
                // A curve in from the side, past the middle, into its place.
                val cx = if (f.fromLeft) 7.5f else 2.5f; val cy = h * .42f; val ex = f.slotX + sway; val ey = f.slotY + bob
                val a = (1 - e) * (1 - e); val b = 2 * (1 - e) * e; val c = e * e; f.x = a * f.sx + b * cx + c * ex; f.y = a * f.sy + b * cy + c * ey
                if (k >= 1f) { f.mode = 2; f.cool = 1f + rng.nextFloat() * 2f } }
            2 -> { if (f.kind == WingKind.BOSS) { boss(f, dt); return }; f.x += (f.slotX + sway - f.x) * min(1f, dt * 4f); f.y += (f.slotY + bob - f.y) * min(1f, dt * 4f); aim(f) }
            3 -> { f.t += dt; val speed = (if (f.kind == WingKind.DART) 7.5f else 5.2f) + 2f * tough; f.y += speed * dt; f.x = (f.sx + f.dir * sin(f.t * 2.2f) * 2.6f).coerceIn(.5f, Wing.W - .5f); if (f.t > .4f) aim(f, .5f)
                if (f.y > h + 1.2f) { f.mode = 4; f.y = -1.4f; f.x = f.slotX } }
            4 -> { f.x += (f.slotX + sway - f.x) * min(1f, dt * 3f); f.y += (f.slotY + bob - f.y) * min(1f, dt * 2.6f); if (abs(f.y - f.slotY - bob) < .1f) f.mode = 2 }
        }
    }

    /** Critters with a cannon now and then send a slow round shot towards the ship. */
    private fun aim(f: WingFoe, rate: Float = 1f) {
        if (f.cool > 0f || dazed > 0f) return
        val shooter = f.kind == WingKind.CRAB || f.kind == WingKind.SAUCER && tough > .35f
        if (!shooter || f.y > y - 3f) { f.cool = 1f; return }
        f.cool = (3.6f - 1.4f * tough) * (.8f + .5f * rng.nextFloat()) / rate / heat
        if (shots.count { !it.mine } >= 4 + (tough * 6).toInt() + ((heat - 1f) * 4).toInt()) return
        val dx = x - f.x; val dy = y - f.y; val d = hypot(dx, dy); val sp = (3.6f + 1.8f * tough) * min(1.6f, heat)
        shots += WingShot(f.x, f.y + .4f, dx / d * sp, dy / d * sp, false); events += WingHappening(WingEvent.FOE_SHOT, f.x, f.y)
    }

    private fun boss(b: WingFoe, dt: Float) {
        bossTime += dt; val angry = b.hp < b.most / 2
        b.x = 5f + sin(bossTime * (if (angry) .75f else .5f)) * 2.8f; b.y = b.slotY + sin(bossTime * 1.3f) * .35f
        if (b.cool <= 0f) {
            b.cool = if (angry) 1.8f else 2.4f; val n = if (angry) 7 else 5; val sp = 3.4f + 1.2f * tough
            for (i in 0 until n) { val a = (i - (n - 1) / 2f) * .26f + atan2(x - b.x, y - b.y) * .3f; shots += WingShot(b.x + sin(a) * 1.2f, b.y + 1.1f, sin(a) * sp, cos(a) * sp, false) }
            events += WingHappening(WingEvent.FOE_SHOT, b.x, b.y)
        }
        if ((bossTime % 7f) < dt && foes.count { it.alive && it.kind != WingKind.BOSS } < 4) for (s in listOf(-1, 1)) foes += WingFoe(WingKind.BEE, (b.x + s * 2.5f).coerceIn(1f, 9f), b.y + 2.2f, 0f, s < 0, 1).also { it.mode = 4; it.x = b.x; it.y = b.y }
    }

    private fun hurt(f: WingFoe, n: Int) {
        f.hp -= n; f.hurt = .12f
        if (f.hp > 0) { events += WingHappening(if (f.kind == WingKind.BOSS) WingEvent.BOSS_HIT else WingEvent.HIT, f.x, f.y, f.kind); return }
        f.hp = 0; score += f.kind.points + (if (f.mode == 3) 10 else 0); kills++; waveKills++
        if (f.kind == WingKind.BOSS) { events += WingHappening(WingEvent.BOSS_DOWN, f.x, f.y, f.kind); for (o in foes) if (o.alive) { o.hp = 0; events += WingHappening(WingEvent.POP, o.x, o.y, o.kind) }; shots.removeAll { !it.mine }; drops += WingDrop(WingGift.POWER, f.x, f.y); return }
        events += WingHappening(WingEvent.POP, f.x, f.y, f.kind)
        // Gifts: a power-up early in each wave while the gun is weak, shields when they are low, and now and then a star burst.
        val gift = when { power < 4 && waveKills == 5 -> WingGift.POWER; shield < 2 && rng.nextFloat() < .16f -> WingGift.SHIELD; rng.nextFloat() < .05f -> WingGift.BURST; power < 4 && rng.nextFloat() < .04f -> WingGift.POWER; else -> null }
        if (gift != null && drops.size < 3) { drops += WingDrop(gift, f.x, f.y); events += WingHappening(WingEvent.GIFT, f.x, f.y, gift = gift) }
    }

    private fun take(g: WingGift) {
        score += 15
        when (g) {
            WingGift.POWER -> { power = min(4, power + 1); events += WingHappening(WingEvent.POWER, x, y, gift = g) }
            WingGift.SHIELD -> { shield = 3; events += WingHappening(WingEvent.SHIELD, x, y, gift = g) }
            WingGift.BURST -> { events += WingHappening(WingEvent.BURST, x, y, gift = g); shots.removeAll { !it.mine }; for (f in foes) if (f.alive && f.mode > 0) hurt(f, if (f.kind == WingKind.BOSS) 8 else 3) }
        }
    }

    private fun ouch() {
        if (safe > 0f || dazed > 0f) return
        since = 0f; shots.removeAll { !it.mine && hypot(it.x - x, it.y - y) < 2.5f }
        if (shield > 0) { shield--; safe = 1.6f; if (start.endless) power = max(1, power - 1); events += WingHappening(WingEvent.OUCH, x, y); return }
        if (start.endless) { over = true; events += WingHappening(WingEvent.OVER, x, y); return }
        knocks++; dazed = 2.2f; safe = 3.2f; shield = 3; power = max(1, power - 1); events += WingHappening(WingEvent.DAZED, x, y)
    }

    /** Saved at the start of the wave being played, with what the ship had then. */
    fun toState() = start.copy(wave = wave, score = score, power = power, shield = max(1, shield), knocks = knocks, kills = kills)
}
