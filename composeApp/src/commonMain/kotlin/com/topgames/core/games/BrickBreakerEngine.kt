package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Brick Breaker: a bat, a ball and a picture made of bricks. The board is 10 wide and 14.6 high, y grows down.
 * The ball moves in steps far smaller than itself, so it cannot slip through anything. It never flies nearly level, and when
 * it has hit nothing for a while the bat sends it towards a brick that is left, so no round can go on for ever.
 * Levels: a lost ball comes back, stars are for losing few. Endless: one picture after another until the last ball is lost;
 * a net under the bat catches one ball in every picture.
 */
@Serializable data class BrickState(
    val level: Int = 1, val endless: Boolean = false, val seed: Int = 1, val wave: Int = 0, val bricks: List<Int> = emptyList(), val lost: Int = 0, val points: Int = 0, val net: Boolean = false, val bat: Float = 5f
) { val isUsable get() = level >= 1 && wave >= 0 && points >= 0 && bricks.any { it > 0 } && bat in 0f..10f }

enum class BrickGift { WIDE, MORE, SLOW, FIRE, NET }
enum class BrickEvent { BAT, WALL, CRACK, BREAK, GIFT, CAUGHT, NET, LOST, WON, OVER }
class Brick(val col: Int, val row: Int, val color: Int, val most: Int) { var hp = most; val x get() = col * Bricks.BW; val y get() = Bricks.TOP + row * Bricks.BH }

object Bricks {
    const val W = 10f; const val H = 14.6f; const val BW = 1f; const val BH = .56f; const val TOP = 1.15f; const val BALL = .19f; const val BAT_Y = 13.2f; const val BAT_H = .52f; const val BAT = 2.15f; const val NET_Y = 14.2f
    const val COLORS = "royglbpkwnd"
    private val Pictures = listOf(
        "Rainbow" to "rrrrrrrrrr|oooooooooo|yyyyyyyyyy|gggggggggg|bbbbbbbbbb|pppppppppp",
        "Heart" to ".rr....rr.|rkkr..rrrr|rkrrrrrrrr|rrrrrrrrrr|rrrrrrrrrr|.rrrrrrrr.|..rrrrrr..|...rrrr...|....rr....",
        "Smile" to "..yyyyyy..|.yyyyyyyy.|yyyyyyyyyy|yyddyyddyy|yyddyyddyy|yyyyyyyyyy|yrdyyyydry|yyddddddyy|.yyyyyyyy.|..yyyyyy..",
        "Apple" to ".....n....|....ngg...|...ng.....|.rrrnnrrr.|rkrrrrrrrr|rkrrrrrrrr|rrrrrrrrrr|rrrrrrrrrr|.rrrrrrrr.|..rrr.rr..",
        "Fish" to "....bb....|...bbbb..b|..llllllbb|.llwlllllb|oldlyylyll|.lllllllyb|..llylllbb|...llll..b|....yy....",
        "House" to "....rr....|...rrrr.n.|..rrrrrrn.|.rrrrrrrr.|rrrrrrrrrr|.wwwwwwww.|.wbbwwnnw.|.wbbwwnnw.|.wwwwwnnw.|gggggggggg",
        "Flower" to "...kkkk...|..kkkkkk..|.kkkyykkk.|.kkyyyykk.|.kkyyyykk.|.kkkyykkk.|..kkkkkk..|...kggk...|.gg.gg....|..gggg.gg.|....gggg..|....gg....",
        "Boat" to "....n.....|....nw....|....nww...|..w.nwww..|.ww.nwwww.|www.nwwwww|....n.....|rrrrrrrrrr|.rryrryrr.|..rrrrrr..|bbbbbbbbbb|llllllllll",
        "Mushroom" to "...rrrr...|..rwwrrr..|.rrwwrrwr.|rrrrrrrrrr|rwrrrwwrrr|rrrrrwwrrw|.rrrrrrrr.|...wwww...|...wdwdw..|...wwww...|..wwwwww..|gggggggggg",
        "Butterfly" to "pp..dd..pp|pkp.dd.pkp|pkkpddpkkp|ppkpddpkpp|.pppddppp.|..ooddoo..|.ookddkoo.|.okkddkko.|..oo..oo..",
        "Star" to "....yy....|....yy....|...yyyy...|yyyyooyyyy|.yyooooyy.|..yooooy..|..yyooyy..|.yyyyyyyy.|.yyy..yyy.|yy......yy",
        "Cat" to "o........o|oo......oo|okoooooooo|oooooooooo|oogdoogdoo|oogdoogdoo|ooookkoooo|wwodooodww|.oooddooo.|..oooooo..",
        "Tree" to "....yy....|....gg....|...gggg...|..grgggg..|...gggg...|..ggggyg..|.gyggggrg.|..gggggg..|.ggrgggyg.|gggggggggg|....nn....|....nn....",
        "Umbrella" to "....nn....|...rryy...|..rrryyb..|.rrryyybb.|brrryyybbr|brrryyybbr|b.r.ny.b.r|....n.....|....n.....|....n..n..|.....nn...",
        "Rocket" to "....rr....|...rrrr...|...wwww...|...wbbw...|...wbbw...|...wwww...|..rwwwwr..|.rrwwwwrr.|.rrwwwwrr.|...nnnn...|...oyyo...|....oy....",
        "Crown" to "y...yy...y|y..yyyy..y|yy.yyyy.yy|yyyyyyyyyy|yryybbyyry|yyyyyyyyyy|oooooooooo|yyyyyyyyyy",
        "Duck" to "...yyy....|..yyyyy...|oyydyyy...|oooyyyy...|...yyy...y|..yyyyyyyy|.yyyyooyyy|.yyyooooyy|.yyyyyyyy.|..yyyyyy..|bbbbbbbbbb",
        "Cupcake" to "....rr....|...krrk...|..kkkkkk..|.kkwkkkyk.|.kkkkwkkk.|kkykkkkkkk|kkkkkkkwkk|.nononono.|.nononono.|..nononn..|..nonon...",
        "Turtle" to "..........|....gggg..|...gngngg.|..ggngnggg|ll.gngngng|lldngngngn|llllllllll|.lllllllll|..ll..ll..|..ll..ll..",
        "Balloon" to "...rrrr...|..rryyrr..|.rryyyyrr.|.rryyyyrr.|.rryyyyrr.|..rryyrr..|...rrrr...|....nn....|...n..n...|...nnnn...|...nnnn...",
        "Snowman" to "...dddd...|...dddd...|..dddddd..|...wwww...|...dwdw...|...woow...|...rrrr...|..wwwwrw..|.wwwdwrww.|.wwwwwwww.|.wwwdwwww.|..wwwwww..",
        "Ladybird" to "..d....d..|...dddd...|..dddddd..|.rrrddrrr.|rrdrddrdrr|rrrrddrrrr|rdrrddrrdr|rrrrddrrrr|.rdrddrdr.|..rrddrr..",
        "Car" to "..........|...llll...|..lbblbb..|..lbblbbl.|rrrrrrrrrr|rrrrrrrrrr|yrrrrrrrro|rddrrrrddr|.dwd..dwd.|..d....d..",
        "Whale" to ".....l.l..|......l...|......l...|..bbbbbb..|.bbbbbbbb.|bbbbbbbbbb|bdbbbbbbbb|bbbbbbbbbb|wwwwwwwbb.|.wwwwwwb.b|..wwww.bbb")

    fun name(s: BrickState): String { val n = if (s.endless) s.wave + s.seed % 7 else s.level - 1; return if (n < Pictures.size) Pictures[n].first else if (made(n)) PatternNames[(n - Pictures.size).mod(PatternNames.size)] else Pictures[n % Pictures.size].first }
    private val PatternNames = listOf("Mosaic", "Quilt", "Lantern", "Ripples", "Kite", "Tiles", "Stained glass", "Carpet", "Comet", "Lattice", "Waves", "Honeycomb", "Garden path", "Beads", "Patchwork", "Shield")
    private fun made(n: Int) = n >= Pictures.size && n % 3 != 0
    private fun hard(s: BrickState) = if (s.endless) min(1f, s.wave * .06f) else min(1f, (s.level - 1) * .025f)
    /** The wall of a round: known pictures first, then new patterns between the old friends with tougher bricks. */
    fun wall(s: BrickState): List<Brick> {
        val n = if (s.endless) s.wave + s.seed % 7 else s.level - 1; val rng = Random(s.seed * 17L + n * 7907L); val hard = hard(s); val out = ArrayList<Brick>()
        val rows = if (made(n)) pattern(rng) else Pictures[n % Pictures.size].second.split("|"); val tough = if (n < 4) 0f else .06f + .34f * hard; val whole = rng.nextInt(3) == 0
        for ((r, line) in rows.withIndex()) { val strong = whole && rng.nextFloat() < tough; for (c in 0 until 10) { val k = COLORS.indexOf(line.getOrElse(c) { '.' }); if (k >= 0) out += Brick(c, r, k, if (strong || !whole && rng.nextFloat() < tough) 2 else 1) } }
        return out
    }
    private fun pattern(r: Random): List<String> {
        val rows = 8 + r.nextInt(4); val pal = COLORS.take(9).toList().shuffled(r).take(3 + r.nextInt(2)); val kind = r.nextInt(5); val p = 1 + r.nextInt(3); val q = 2 + r.nextInt(3)
        return List(rows) { y -> val half = List(5) { x -> val d = when (kind) { 0 -> x + y * p; 1 -> abs(4 - x) + abs(rows / 2 - y); 2 -> (x / p) xor (y / 2); 3 -> max(4 - x, abs(rows / 2 - y)); else -> x * x / 2 + y }; val hole = when (kind) { 0 -> (x + y) % (q + 2) == 0; 1 -> d % (q + 1) == q; 2 -> (x * 3 + y * 5) % (q + 4) == 0; 3 -> d % 3 == 2 && x != 4; else -> d % (q + 3) == 1 }; if (hole) '.' else pal[(d / if (kind == 0) 2 else 1).mod(pal.size)] }; (half + half.reversed()).joinToString("") }
    }
    fun new(level: Int, endless: Boolean, seed: Int): BrickState { val s = BrickState(level, endless, if (endless) seed else level * 331 + 7, net = endless); return s.copy(bricks = wall(s).map { it.hp }) }
    fun next(s: BrickState): BrickState { val n = s.copy(wave = s.wave + 1, net = true); return n.copy(bricks = wall(n).map { it.hp }) }
    fun speed(s: BrickState) = 7.6f + 2.4f * hard(s)
    fun stars(lost: Int) = if (lost == 0) 3 else if (lost <= 2) 2 else 1
}

class BrickRun(val start: BrickState) {
    class Ball(var x: Float, var y: Float, var vx: Float, var vy: Float) { var px = x; var py = y; var stuck = false; var quiet = 0f; var bounces = 0 }
    class Falling(val gift: BrickGift, val x: Float, var y: Float) { var age = 0f }
    class Happening(val event: BrickEvent, val x: Float, val y: Float, val brick: Brick? = null, val gift: BrickGift? = null, val count: Int = 0)
    val bricks = Bricks.wall(start).also { w -> if (start.bricks.size == w.size) w.forEachIndexed { i, b -> b.hp = start.bricks[i].coerceIn(0, b.most) } }
    val balls = ArrayList<Ball>(); val falling = ArrayList<Falling>(); val events = ArrayList<Happening>()
    var bat = start.bat; var batWas = bat; private set
    var width = Bricks.BAT; private set
    var wideFor = 0f; private set
    var slowFor = 0f; private set
    var fireFor = 0f; private set
    var net = start.net; private set
    var lost = start.lost; private set
    var points = start.points; private set
    var row = 0; private set
    var done = false; private set
    var over = false; private set
    private val grid = arrayOfNulls<Brick>(10 * 16); private val rng = Random(start.seed + start.wave * 31 + start.level); private var hits = 0; private var since = 0f; private var giftIn = 5 + rng.nextInt(4)
    init { for (b in bricks) if (b.hp > 0 && b.row < 16) grid[b.row * 10 + b.col] = b; serve() }

    val left get() = bricks.count { it.hp > 0 }
    val progress get() = 1f - left / bricks.size.toFloat()
    val resting get() = balls.any { it.stuck }
    val speed get() = Bricks.speed(start) * (1f + min(.22f, hits * .006f)) * (if (slowFor > 0f) .68f else 1f)

    private fun serve() { balls.clear(); balls += Ball(bat, Bricks.BAT_Y - Bricks.BALL - .01f, 0f, 0f).also { it.stuck = true }; hits = 0 }
    /** Lets the resting ball go, leaning the way the bat stands. */
    fun launch() { for (b in balls) if (b.stuck) { b.stuck = false; val a = ((bat - 5f) / 5f * -.5f + .22f * (if (rng.nextBoolean()) 1 else -1)).coerceIn(-.7f, .7f); b.vx = sin(a) * speed; b.vy = -cos(a) * speed; row = 0; events += Happening(BrickEvent.BAT, b.x, b.y) } }
    fun move(x: Float) { bat = x.coerceIn(width / 2, Bricks.W - width / 2) }

    fun step(dt: Float) {
        if (done || over) return
        batWas = bat; wideFor = max(0f, wideFor - dt); slowFor = max(0f, slowFor - dt); fireFor = max(0f, fireFor - dt); val want = if (wideFor > 0f) 3.3f else Bricks.BAT; width += (want - width) * min(1f, dt * 9f); move(bat); since += dt
        for (b in balls) { b.px = b.x; b.py = b.y; if (b.stuck) { b.x = bat; b.y = Bricks.BAT_Y - Bricks.BALL - .01f } else { steer(b); repeat(2) { fly(b, dt / 2) } } }
        for (f in falling) { f.age += dt; f.y += dt * 2.9f; if (f.y > Bricks.BAT_Y - .25f && f.y < Bricks.BAT_Y + .6f && abs(f.x - bat) < width / 2 + .45f) { f.y = 99f; take(f) } }
        falling.removeAll { it.y > Bricks.H + .5f }
        val gone = balls.filter { it.y > Bricks.H + .4f }; balls.removeAll(gone)
        if (left == 0) { done = true; events += Happening(BrickEvent.WON, 5f, 6f); return }
        if (gone.isNotEmpty() && balls.isEmpty()) { lost++; events += Happening(BrickEvent.LOST, gone[0].x, Bricks.H); falling.clear(); slowFor = 0f; fireFor = 0f; if (start.endless) { over = true; events += Happening(BrickEvent.OVER, 5f, 6f) } else serve() }
    }

    /** Keeps the pace even and the way never too level. */
    private fun steer(b: Ball) {
        var v = hypot(b.vx, b.vy); if (v < .01f) { b.vx = .3f; b.vy = -1f; v = 1.04f }
        var x = b.vx / v; var y = b.vy / v; if (abs(y) < .30f) { y = .30f * (if (y == 0f) 1f else sign(y)); x = sign(if (x == 0f) 1f else x) * sqrt(1 - y * y) }
        val s = speed; val to = v + (s - v) * .08f; b.vx = x * to; b.vy = y * to
    }

    private fun fly(b: Ball, dt: Float) {
        b.x += b.vx * dt; b.y += b.vy * dt; val r = Bricks.BALL
        if (b.x < r && b.vx < 0) { b.x = r; b.vx = -b.vx; wall(b) } else if (b.x > Bricks.W - r && b.vx > 0) { b.x = Bricks.W - r; b.vx = -b.vx; wall(b) }
        if (b.y < r && b.vy < 0) { b.y = r; b.vy = -b.vy; wall(b) }
        if (b.vy > 0 && b.y + r > Bricks.BAT_Y && b.y < Bricks.BAT_Y + Bricks.BAT_H && abs(b.x - bat) < width / 2 + r) {
            // Where the ball meets the bat decides where it goes.
            val off = ((b.x - bat) / (width / 2 + r)).coerceIn(-1f, 1f); var a = off * 1.02f + (b.vx / speed) * .12f; b.y = Bricks.BAT_Y - r; hits++; row = 0
            if (since > 9f) bricks.filter { it.hp > 0 }.randomOrNull(rng)?.let { q -> val to = atan2(q.x + .5f - b.x, b.y - q.y - Bricks.BH / 2); a += (to - a) * (if (since > 18f) 1f else .6f) }
            a = a.coerceIn(-1.12f, 1.12f); val v = speed; b.vx = sin(a) * v; b.vy = -cos(a) * v; b.bounces = 0; events += Happening(BrickEvent.BAT, b.x, Bricks.BAT_Y); return
        }
        if (net && b.vy > 0 && b.y + r > Bricks.NET_Y) { net = false; b.y = Bricks.NET_Y - r; b.vy = -abs(b.vy); events += Happening(BrickEvent.NET, b.x, Bricks.NET_Y); return }
        val c0 = ((b.x - r) / Bricks.BW).toInt().coerceIn(0, 9); val c1 = ((b.x + r) / Bricks.BW).toInt().coerceIn(0, 9); val q0 = kotlin.math.floor((b.y - r - Bricks.TOP) / Bricks.BH).toInt(); val q1 = kotlin.math.floor((b.y + r - Bricks.TOP) / Bricks.BH).toInt(); if (q1 < 0 || q0 > 15) return
        // Of all bricks it touches, the one whose face is nearest counts, so it glides past the joints.
        var best: Brick? = null; var deep = 1e9f; var nx = 0f; var ny = 0f
        for (q in q0.coerceAtLeast(0)..q1.coerceAtMost(15)) for (c in c0..c1) { val k = grid[q * 10 + c] ?: continue; val px = b.x.coerceIn(k.x, k.x + Bricks.BW); val py = b.y.coerceIn(k.y, k.y + Bricks.BH); val dx = b.x - px; val dy = b.y - py; val d = hypot(dx, dy); if (d >= r) continue
            if (fireFor > 0f) { knock(k, b, 2); continue }
            if (d < deep) { deep = d; best = k; if (d > 1e-4f) { nx = dx / d; ny = dy / d } else { val l = b.x - k.x; val rr = k.x + Bricks.BW - b.x; val t = b.y - k.y; val u = k.y + Bricks.BH - b.y; val m = min(min(l, rr), min(t, u)); nx = if (m == l) -1f else if (m == rr) 1f else 0f; ny = if (nx != 0f) 0f else if (m == t) -1f else 1f } } }
        val k = best ?: return; val vn = b.vx * nx + b.vy * ny; if (vn < 0f) { b.vx -= 2 * vn * nx; b.vy -= 2 * vn * ny }; b.x += nx * (r - deep); b.y += ny * (r - deep); b.bounces = 0; knock(k, b, 1)
    }
    private fun wall(b: Ball) { b.bounces++; if (b.bounces > 6) { val a = (rng.nextFloat() - .5f) * .35f; val c = cos(a); val s = sin(a); val x = b.vx * c - b.vy * s; b.vy = b.vx * s + b.vy * c; b.vx = x; b.bounces = 3 }; events += Happening(BrickEvent.WALL, b.x, b.y) }

    private fun knock(k: Brick, b: Ball, force: Int) {
        k.hp -= force; since = 0f; row++
        if (k.hp > 0) { points += 5; events += Happening(BrickEvent.CRACK, k.x + .5f, k.y + Bricks.BH / 2, k, count = row); return }
        k.hp = 0; grid[k.row * 10 + k.col] = null; points += 10 + min(20, row); events += Happening(BrickEvent.BREAK, k.x + .5f, k.y + Bricks.BH / 2, k, count = row)
        if (--giftIn <= 0 && left > 3 && falling.size < 2) { giftIn = 8 + rng.nextInt(7); val can = BrickGift.entries.filter { !(it == BrickGift.NET && net) && !(it == BrickGift.MORE && balls.size > 3) }; val g = can.random(rng); falling += Falling(g, k.x + .5f, k.y + Bricks.BH / 2); events += Happening(BrickEvent.GIFT, k.x, k.y, gift = g) }
    }

    private fun take(f: Falling) {
        points += 25; events += Happening(BrickEvent.CAUGHT, f.x, Bricks.BAT_Y, gift = f.gift)
        when (f.gift) { BrickGift.WIDE -> wideFor = 18f; BrickGift.SLOW -> slowFor = 12f; BrickGift.FIRE -> fireFor = 6f; BrickGift.NET -> net = true
            BrickGift.MORE -> balls.firstOrNull { !it.stuck }?.let { b -> val v = hypot(b.vx, b.vy); val a = atan2(b.vx, -b.vy); for (i in listOf(-1, 1)) { val q = (a + i * .42f); balls += Ball(b.x, b.y, sin(q) * v, -cos(q) * v) } } ?: run { wideFor = 18f } }
    }
    fun toState() = start.copy(bricks = bricks.map { it.hp }, lost = lost, points = points, net = net, bat = bat)
}
