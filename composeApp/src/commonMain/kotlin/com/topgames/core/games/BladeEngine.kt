package com.topgames.core.games

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/** Creatures in plain arrays, so that hundreds cost next to nothing. */
class BladeHorde(val most: Int) {
    val x = FloatArray(most); val y = FloatArray(most); val hp = FloatArray(most); val full = FloatArray(most); val kind = IntArray(most); val hurt = FloatArray(most); val push = FloatArray(most * 2); val id = IntArray(most); var n = 0
    fun add(k: Int, x0: Float, y0: Float, h: Float, i: Int): Boolean { if (n >= most) return false; x[n] = x0; y[n] = y0; hp[n] = h; full[n] = h; kind[n] = k; hurt[n] = 9f; push[n * 2] = 0f; push[n * 2 + 1] = 0f; id[n] = i; n++; return true }
    fun drop(k: Int) { n--; x[k] = x[n]; y[k] = y[n]; hp[k] = hp[n]; full[k] = full[n]; kind[k] = kind[n]; hurt[k] = hurt[n]; push[k * 2] = push[n * 2]; push[k * 2 + 1] = push[n * 2 + 1]; id[k] = id[n] }
}
class BladeGems(val most: Int) { val x = FloatArray(most); val y = FloatArray(most); val worth = IntArray(most); val pull = BooleanArray(most); var n = 0
    fun add(x0: Float, y0: Float, w: Int) { if (n >= most) { worth[(x0 * 7).toInt().mod(most)] += w; return }; x[n] = x0; y[n] = y0; worth[n] = w; pull[n] = false; n++ }
    fun drop(k: Int) { n--; x[k] = x[n]; y[k] = y[n]; worth[k] = worth[n]; pull[k] = pull[n] } }
class BladeKnife(var x: Float, var y: Float, val vx: Float, val vy: Float, var pierce: Int, var life: Float, val dmg: Float) { val hit = HashSet<Int>() }
class BladeBomb(val fx: Float, val fy: Float, val tx: Float, val ty: Float, val dmg: Float, val r: Float, var age: Float = 0f)
class BladeEvent(val kind: String, val x: Float, val y: Float, val n: Int = 0)

/** One weapon or helper the hero carries, at [level] 1..5. */
@Serializable data class BladeGear(val kind: Int, var level: Int = 1, var wait: Float = .5f)

/** Only the hero and what he carries is saved. The creatures come back by themselves within a second. */
@Serializable data class BladeState(
    val level: Int, val endless: Boolean, val seed: Int, val goal: Float, var time: Float = 0f, var x: Float = 0f, var y: Float = 0f, var hp: Float = 100f, var top: Float = 100f,
    var xp: Int = 0, var rank: Int = 1, var kills: Int = 0, var gear: MutableList<BladeGear> = mutableListOf(BladeGear(Blade.KNIFE)), var offer: List<Int> = emptyList(),
    var spare: Boolean = true, var lost: Boolean = false, var boss: Int = 0, var spawn: Float = 0f, var ids: Int = 1, var faceX: Float = 1f, var faceY: Float = 0f, var calm: Float = 0f
) {
    @Transient val foes = BladeHorde(460); @Transient val gems = BladeGems(300); @Transient val knives = ArrayList<BladeKnife>(); @Transient val bombs = ArrayList<BladeBomb>()
    @Transient val events = ArrayList<BladeEvent>(); @Transient var dice = Random(seed * 5 + 3); @Transient var spin = 0f; @Transient var walking = false; @Transient var hurtAt = -9f
}

object Blade {
    const val SPIN = 0; const val KNIFE = 1; const val AURA = 2; const val BOLT = 3; const val BOMB = 4; const val BOOTS = 5; const val HEART = 6; const val MAGNET = 7; const val SHIELD = 8
    const val BAT = 0; const val SLIME = 1; const val IMP = 2; const val GHOST = 3; const val GOLEM = 4; const val KING = 5
    const val MAX = 5; const val SLOTS = 4
    val Names = listOf("Spinning blades", "Throwing knives", "Glow ring", "Lightning", "Fire bombs", "Swift boots", "Big heart", "Magnet", "Shield charm")
    val Says = listOf("Blades circle round you.", "Knives fly at the nearest one.", "A warm ring hurts whoever comes close.", "Lightning strikes from the sky.", "Bombs burst among a crowd.", "You run faster.", "More health, and some back now.", "Gems come to you from further away.", "Bumps hurt you less.")
    private val Hp = floatArrayOf(6f, 14f, 10f, 22f, 90f, 600f); private val Pace = floatArrayOf(2.3f, 1.25f, 1.7f, 1.55f, .95f, 1.05f); private val Bump = floatArrayOf(6f, 7f, 8f, 9f, 14f, 20f); private val Worth = intArrayOf(1, 1, 1, 2, 5, 25)
    val Size = floatArrayOf(.32f, .36f, .36f, .38f, .62f, 1.05f)

    fun new(level: Int, seed: Int, endless: Boolean) = BladeState(level, endless, seed, if (endless) 0f else minOf(60f + (level - 1) * 15f, 300f))
    fun need(s: BladeState) = 4 + s.rank * 3 + s.rank * s.rank / 4
    fun gear(s: BladeState, k: Int) = s.gear.firstOrNull { it.kind == k }
    private fun lv(s: BladeState, k: Int) = gear(s, k)?.level ?: 0
    fun speed(s: BladeState) = 3.1f * (1f + .09f * lv(s, BOOTS))
    fun reach(s: BladeState) = 1.5f * (1f + .35f * lv(s, MAGNET))
    fun spinCount(s: BladeState) = 1 + lv(s, SPIN)
    fun spinRadius(s: BladeState) = 1.25f + lv(s, SPIN) * .07f
    fun auraRadius(s: BladeState) = 1.0f + lv(s, AURA) * .16f
    /** How hard everything gets: by the level and by the minute. */
    private fun heat(s: BladeState) = (if (s.endless) 1f else 1f + (s.level - 1) * .07f * minOf(1f, s.time / 90f)) * (1f + s.time / 95f + (s.time / 240f) * (s.time / 240f))

    /** Up to three things to choose from when the hero grows: weapons he has, new ones while there is room, and helpers. */
    private fun offer(s: BladeState): List<Int> { val r = s.dice; val weapons = s.gear.count { it.kind <= BOMB }; val helpers = s.gear.count { it.kind > BOMB }
        val can = (0..8).filter { k -> val g = gear(s, k); if (g != null) g.level < MAX else if (k <= BOMB) weapons < SLOTS else helpers < SLOTS }.shuffled(r)
        // A new weapon is offered often early on, so the hero soon has something for every kind of crowd.
        val fresh = can.filter { gear(s, it) == null && it <= BOMB }; val out = ArrayList<Int>(); if (fresh.isNotEmpty() && weapons < 3) out += fresh.first()
        for (k in can) if (out.size < 3 && k !in out) out += k; while (out.size < 3) out += 9 + out.size; return out }
    /** 9 and up: a plain heal when everything is full. */
    fun pick(s: BladeState, i: Int): Boolean { val k = s.offer.getOrNull(i) ?: return false; s.offer = emptyList()
        if (k >= 9) s.hp = s.top else { val g = gear(s, k); if (g != null) g.level++ else s.gear += BladeGear(k); if (k == HEART) { s.top += 25f; s.hp = minOf(s.top, s.hp + 40f) } }
        s.events += BladeEvent("pick", s.x, s.y, k); s.calm = 1.2f; return true }

    private const val CELL = 1f; private const val GW = 40; private val head = IntArray(GW * GW); private val link = IntArray(470)
    private fun cell(s: BladeState, x: Float, y: Float) = (((y - s.y) / CELL + GW / 2).toInt().coerceIn(0, GW - 1)) * GW + ((x - s.x) / CELL + GW / 2).toInt().coerceIn(0, GW - 1)

    /** One step of 1/60 s. [ix], [iy]: where the thumb points, at most 1 long. Nothing moves while a choice is waiting. */
    fun step(s: BladeState, dt: Float, ix: Float, iy: Float) {
        if (s.lost || s.offer.isNotEmpty() || won(s)) return; val r = s.dice; s.time += dt; if (s.calm > 0f) s.calm -= dt
        val l = sqrt(ix * ix + iy * iy); s.walking = l > .08f; if (s.walking) { val k = minOf(1f, l) / l; s.x += ix * k * speed(s) * dt; s.y += iy * k * speed(s) * dt; s.faceX = ix / l; s.faceY = iy / l }
        s.hp = minOf(s.top, s.hp + dt * (1.2f + s.rank * .05f))
        val f = s.foes; val heat = heat(s)
        // New creatures come in from all round, just out of sight; a big one every minute.
        val rate = (1.1f + s.time / 18f) * (if (s.endless) 1f else 1f + (s.level - 1) * .035f) * (if (s.calm > 0f) .3f else 1f)
        s.spawn += dt * minOf(rate, 22f); while (s.spawn >= 1f && f.n < f.most - 2) { s.spawn -= 1f
            val roll = r.nextFloat(); val t = s.time + (if (s.endless) 0f else s.level * 8f); val k = if (t > 150f && roll < .03f) GOLEM else if (t > 70f && roll < .22f) GHOST else if (t > 35f && roll < .45f) IMP else if (roll < .55f) BAT else SLIME
            val a = r.nextFloat() * 2 * PI.toFloat(); val d = 6.8f + r.nextFloat() * 1.6f; f.add(k, s.x + cos(a) * d, s.y + sin(a) * d * .8f, Hp[k] * heat, s.ids++) }
        if (s.time >= (s.boss + 1) * 60f) { s.boss++; val a = r.nextFloat() * 6.28f; f.add(KING, s.x + cos(a) * 8f, s.y + sin(a) * 7f, Hp[KING] * heat * (1f + s.boss * .25f), s.ids++); s.events += BladeEvent("boss", s.x, s.y) }
        // Walking: towards the hero, keeping a little apart from each other.
        head.fill(-1); for (k in 0 until f.n) { val c = cell(s, f.x[k], f.y[k]); link[k] = head[c]; head[c] = k }
        var touch = 0f; val hurry = if (s.endless) 1f + s.time / 420f else 1f + s.time / 1200f
        for (k in 0 until f.n) { val dx = s.x - f.x[k]; val dy = s.y - f.y[k]; val d = sqrt(dx * dx + dy * dy).coerceAtLeast(.01f); var vx = dx / d * Pace[f.kind[k]] * hurry; var vy = dy / d * Pace[f.kind[k]] * hurry
            if (f.kind[k] == BAT) { val w = sin(s.time * 3f + f.id[k]) * .8f; vx += -dy / d * w; vy += dx / d * w }
            val c = cell(s, f.x[k], f.y[k]); var j = head[c]; val rk = Size[f.kind[k]]; while (j >= 0) { if (j != k) { val ex = f.x[k] - f.x[j]; val ey = f.y[k] - f.y[j]; val ee = ex * ex + ey * ey; val want = (rk + Size[f.kind[j]]) * .8f; if (ee < want * want && ee > 1e-5f) { val e = sqrt(ee); vx += ex / e * 2.2f * (1f - e / want); vy += ey / e * 2.2f * (1f - e / want) } }; j = link[j] }
            vx += f.push[k * 2]; vy += f.push[k * 2 + 1]; f.push[k * 2] *= .86f; f.push[k * 2 + 1] *= .86f; f.hurt[k] += dt
            f.x[k] += vx * dt; f.y[k] += vy * dt
            if (d < rk + .30f) touch += Bump[f.kind[k]]
            // Far behind: brought round again in front, so the crowd never thins out for good.
            if (d > 11.5f) { val a = (if (s.walking) atan2(s.faceY, s.faceX) else r.nextFloat() * 6.28f) + (r.nextFloat() - .5f) * 2.4f; f.x[k] = s.x + cos(a) * 7.5f; f.y[k] = s.y + sin(a) * 6.2f } }
        if (touch > 0f) { val shield = 1f - .12f * lv(s, SHIELD); s.hp -= minOf(touch, 26f) * shield * dt; if (s.time - s.hurtAt > .35f) { s.hurtAt = s.time; s.events += BladeEvent("hurt", s.x, s.y) } }
        if (s.hp <= 0f) { if (s.spare) { s.spare = false; s.hp = s.top; s.calm = 3f; for (k in f.n - 1 downTo 0) { val dx = f.x[k] - s.x; val dy = f.y[k] - s.y; if (dx * dx + dy * dy < 30f && f.kind[k] != KING) { s.gems.add(f.x[k], f.y[k], Worth[f.kind[k]]); f.drop(k) } }; s.events += BladeEvent("spare", s.x, s.y) } else { s.lost = true; s.events += BladeEvent("lost", s.x, s.y); return } }
        weapons(s, dt)
        // Gems drift to the hero once he is near.
        val g = s.gems; val reach = reach(s); var k = g.n - 1; while (k >= 0) { val dx = s.x - g.x[k]; val dy = s.y - g.y[k]; val dd = dx * dx + dy * dy; if (dd < reach * reach) g.pull[k] = true
            if (g.pull[k]) { val d = sqrt(dd).coerceAtLeast(.01f); val v = minOf(d, dt * (6f + 10f / (d + .3f))); g.x[k] += dx / d * v; g.y[k] += dy / d * v; if (d < .35f) { s.xp += g.worth[k]; s.events += BladeEvent("gem", g.x[k], g.y[k], g.worth[k]); g.drop(k); if (s.xp >= need(s)) { s.xp -= need(s); s.rank++; s.offer = offer(s); s.events += BladeEvent("rank", s.x, s.y, s.rank) } } }
            else if (dd > 400f) g.drop(k); k-- }
    }

    private fun weapons(s: BladeState, dt: Float) { val f = s.foes; val r = s.dice
        for (w in s.gear) { val L = w.level; w.wait -= dt
            when (w.kind) {
                SPIN -> { s.spin += dt * (2.6f + L * .25f); val n = spinCount(s); val rad = spinRadius(s); val dmg = 5f + L * 2.5f
                    for (b in 0 until n) { val a = s.spin + b * 2 * PI.toFloat() / n; val bx = s.x + cos(a) * rad; val by = s.y + sin(a) * rad * .8f
                        for (k in f.n - 1 downTo 0) { val dx = f.x[k] - bx; val dy = f.y[k] - by; val rr = Size[f.kind[k]] + .32f; if (dx * dx + dy * dy < rr * rr && f.hurt[k] > .28f) { f.push[k * 2] += dx * 6f; f.push[k * 2 + 1] += dy * 6f; hurt(s, k, dmg, "slash") } } } }
                KNIFE -> if (w.wait <= 0f) { var best = -1; var bd = 60f; for (k in 0 until f.n) { val dx = f.x[k] - s.x; val dy = f.y[k] - s.y; val dd = dx * dx + dy * dy; if (dd < bd) { bd = dd; best = k } }
                    if (best >= 0) { w.wait = maxOf(.22f, .85f - L * .12f); val dx = f.x[best] - s.x; val dy = f.y[best] - s.y; val d = sqrt(dx * dx + dy * dy).coerceAtLeast(.01f); val many = 1 + (L - 1) / 2
                        for (m in 0 until many) { val spread = (m - (many - 1) / 2f) * .16f; val c = cos(spread); val sn = sin(spread); val ux = (dx / d) * c - (dy / d) * sn; val uy = (dx / d) * sn + (dy / d) * c; s.knives += BladeKnife(s.x, s.y, ux * 11f, uy * 11f, 1 + L / 2, 1.1f, 12f + L * 4f) }
                        s.events += BladeEvent("knife", s.x, s.y) } else w.wait = .2f }
                AURA -> if (w.wait <= 0f) { w.wait = .5f; val rad = auraRadius(s); var any = false; for (k in f.n - 1 downTo 0) { val dx = f.x[k] - s.x; val dy = f.y[k] - s.y; val rr = rad + Size[f.kind[k]] * .5f; if (dx * dx + dy * dy < rr * rr) { any = true; f.push[k * 2] += dx * 2f; f.push[k * 2 + 1] += dy * 2f; hurt(s, k, 3f + L * 1.6f, "") } }; if (any) s.events += BladeEvent("glow", s.x, s.y) }
                BOLT -> if (w.wait <= 0f) { w.wait = maxOf(.8f, 1.9f - L * .2f); repeat(1 + L / 2) { val near = (0 until f.n).filter { val dx = f.x[it] - s.x; val dy = f.y[it] - s.y; dx * dx + dy * dy < 36f }; if (near.isNotEmpty()) { val k = near[r.nextInt(near.size)]; val x = f.x[k]; val y = f.y[k]; s.events += BladeEvent("bolt", x, y)
                    for (j in f.n - 1 downTo 0) { val dx = f.x[j] - x; val dy = f.y[j] - y; if (dx * dx + dy * dy < .7f) hurt(s, j, 16f + L * 6f, "") } } } }
                BOMB -> if (w.wait <= 0f) { w.wait = maxOf(1.2f, 2.6f - L * .25f); val k = if (f.n > 0) r.nextInt(f.n) else -1; if (k >= 0) { val tx = f.x[k]; val ty = f.y[k]; val dx = tx - s.x; val dy = ty - s.y; if (dx * dx + dy * dy < 49f) { s.bombs += BladeBomb(s.x, s.y, tx, ty, 18f + L * 7f, 1.2f + L * .1f); s.events += BladeEvent("throw", s.x, s.y) } } }
            }
        }
        for (q in s.knives.toList()) { q.life -= dt; q.x += q.vx * dt; q.y += q.vy * dt; if (q.life <= 0f) { s.knives -= q; continue }
            for (k in f.n - 1 downTo 0) { if (f.id[k] in q.hit) continue; val dx = f.x[k] - q.x; val dy = f.y[k] - q.y; val rr = Size[f.kind[k]] + .1f; if (dx * dx + dy * dy < rr * rr) { q.hit += f.id[k]; f.push[k * 2] += q.vx * .4f; f.push[k * 2 + 1] += q.vy * .4f; hurt(s, k, q.dmg, "stab"); q.pierce--; if (q.pierce <= 0) { s.knives -= q; break } } } }
        for (b in s.bombs.toList()) { b.age += dt; if (b.age < .6f) continue; s.bombs -= b; s.events += BladeEvent("boom", b.tx, b.ty)
            for (k in f.n - 1 downTo 0) { val dx = f.x[k] - b.tx; val dy = f.y[k] - b.ty; if (dx * dx + dy * dy < b.r * b.r) { val d = sqrt(dx * dx + dy * dy).coerceAtLeast(.1f); f.push[k * 2] += dx / d * 5f; f.push[k * 2 + 1] += dy / d * 5f; hurt(s, k, b.dmg, "") } } }
    }

    private fun hurt(s: BladeState, k: Int, d: Float, how: String) { val f = s.foes; f.hp[k] -= d; f.hurt[k] = 0f; if (how.isNotEmpty()) s.events += BladeEvent(how, f.x[k], f.y[k])
        if (f.hp[k] <= 0f) { val kind = f.kind[k]; s.kills++; s.events += BladeEvent("gone", f.x[k], f.y[k], kind); s.gems.add(f.x[k], f.y[k], Worth[kind]); if (kind == KING) { for (m in 0..7) s.gems.add(f.x[k] + cos(m * .8f), f.y[k] + sin(m * .8f), 3); s.hp = s.top }; f.drop(k) } }

    /** Creatures are not saved: after a game is opened again, a crowd as big as the time calls for gathers round, but not too close. */
    fun refill(s: BladeState) { if (s.foes.n > 0 || s.time < 5f) return; val r = s.dice; val heat = heat(s); val many = minOf(s.foes.most / 4, (s.time * .5f).toInt())
        repeat(many) { val roll = r.nextFloat(); val t = s.time + (if (s.endless) 0f else s.level * 8f); val k = if (t > 150f && roll < .03f) GOLEM else if (t > 70f && roll < .22f) GHOST else if (t > 35f && roll < .45f) IMP else if (roll < .55f) BAT else SLIME
            val a = r.nextFloat() * 6.28f; val d = 5.5f + r.nextFloat() * 5f; s.foes.add(k, s.x + cos(a) * d, s.y + sin(a) * d * .8f, Hp[k] * heat, s.ids++) } }
    fun won(s: BladeState) = !s.endless && !s.lost && s.time >= s.goal
    fun score(s: BladeState) = s.time.toInt() + s.kills
    fun stars(s: BladeState) = if (s.spare && s.hp > s.top * .5f) 3 else if (s.spare) 2 else 1
    fun copy(s: BladeState) = s.copy(gear = s.gear.map { it.copy() }.toMutableList())
}
