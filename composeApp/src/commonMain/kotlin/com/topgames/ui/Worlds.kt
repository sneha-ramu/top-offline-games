package com.topgames.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** The colours of one world at one time of day. */
internal class WorldInk(
    val top: Color, val middle: Color, val low: Color, val far: Color, val near: Color, val front: Color, val orb: Color, val bits: Color
)

private fun ink(top: Long, middle: Long, low: Long, far: Long, near: Long, front: Long, orb: Long, bits: Long) =
    WorldInk(Color(top), Color(middle), Color(low), Color(far), Color(near), Color(front), Color(orb), Color(bits))

/** Places a game can happen in. Each one has a day and a night, and something that gently moves. */
internal enum class World(val id: String, val label: String, val day: WorldInk, val night: WorldInk) {
    HILLS("hills", "Hills", ink(0xFF93D5F2, 0xFFC5EBF8, 0xFFEFFAF4, 0xFFA6D99A, 0xFF74C07C, 0xFF4CA069, 0xFFFFF3C4, 0xFFFFFFFF), ink(0xFF1B1840, 0xFF3A2F66, 0xFF6E4F86, 0xFF4B4379, 0xFF332F5F, 0xFF211F45, 0xFFF4F0DC, 0xFFFFE08A)),
    OCEAN("ocean", "Coral reef", ink(0xFFB4F0F2, 0xFF6FD3E3, 0xFF3CAFD0, 0xFF63C3CB, 0xFFF3DDAE, 0xFFE8C68C, 0xFFFFFFFF, 0xFFFF8A6B), ink(0xFF0E3A5E, 0xFF0A2747, 0xFF071A35, 0xFF104363, 0xFF1C3A56, 0xFF13293F, 0xFF9FE8FF, 0xFFE26D8A)),
    FOREST("forest", "Pine forest", ink(0xFFD3F0E4, 0xFFE6F7E6, 0xFFF8FBE4, 0xFF9FD1B0, 0xFF62AE84, 0xFF337C5B, 0xFFFFF6CF, 0xFFFFFFFF), ink(0xFF0D2430, 0xFF15383E, 0xFF23534C, 0xFF1B4545, 0xFF123433, 0xFF0A2322, 0xFFE9F3DA, 0xFFD9F56B)),
    SPACE("space", "Outer space", ink(0xFFC9C4F7, 0xFFDED3FA, 0xFFFADDEB, 0xFFB7A7EE, 0xFFF4A9C4, 0xFF8E9BEA, 0xFFFFE6A8, 0xFFFFFFFF), ink(0xFF0B0B2A, 0xFF1B1547, 0xFF361F5E, 0xFF5B3D97, 0xFFD46A8E, 0xFF3B5FB5, 0xFFFFD98A, 0xFFFFFFFF)),
    DESERT("desert", "Desert", ink(0xFFFFE2B0, 0xFFFFEBC8, 0xFFFFF4DF, 0xFFF3C285, 0xFFE8A462, 0xFFD58443, 0xFFFFFBE6, 0xFF6FA36B), ink(0xFF2A1840, 0xFF5B2C54, 0xFFA1505A, 0xFF70385A, 0xFF4E2549, 0xFF331836, 0xFFFFE7C2, 0xFF2A3A41)),
    SNOW("snow", "Snowy peaks", ink(0xFFBFE0F7, 0xFFDDF0FB, 0xFFF5FBFF, 0xFFA9C9E4, 0xFFE4F1FA, 0xFFFFFFFF, 0xFFFFFDF0, 0xFFFFFFFF), ink(0xFF0B1B3B, 0xFF16325C, 0xFF2D5B80, 0xFF274C74, 0xFF1B3659, 0xFF3A5E86, 0xFFE9F6FF, 0xFFEAF6FF)),
    CITY("city", "Big city", ink(0xFFBBDDF5, 0xFFE3EFF6, 0xFFFDEFE0, 0xFFC3D0E4, 0xFF93A9CC, 0xFF647FAE, 0xFFFFF4CF, 0xFFFFF7DD), ink(0xFF10122F, 0xFF2A1F52, 0xFF5E3470, 0xFF33295F, 0xFF221C48, 0xFF141230, 0xFFF6EFD8, 0xFFFFD479)),
    BLOSSOM("blossom", "Blossom", ink(0xFFFFDCE6, 0xFFFFEAEF, 0xFFFFF8F3, 0xFFC9DFC4, 0xFFA2CBA5, 0xFF77AF87, 0xFFFFFFFF, 0xFFFF9DBB), ink(0xFF23153C, 0xFF4A2557, 0xFF87456F, 0xFF4C2C5C, 0xFF371F4A, 0xFF241436, 0xFFFFEBDD, 0xFFFF9FC0)),
    ISLAND("island", "Island beach", ink(0xFF8FDDF5, 0xFFC7F0F6, 0xFFFFF3D8, 0xFF45BBD3, 0xFF2AA0C2, 0xFFF7DFA9, 0xFFFFF6C9, 0xFF2F9A66), ink(0xFF1D1A4B, 0xFF6A3470, 0xFFEE8568, 0xFF3D3E7E, 0xFF2A2C62, 0xFF43305A, 0xFFFFD28A, 0xFF171B3A)),
    AUTUMN("autumn", "Autumn park", ink(0xFFFFE7C4, 0xFFFFF0D8, 0xFFFFF8E8, 0xFFF2C46E, 0xFFE99A4C, 0xFFCF6E3A, 0xFFFFFBE0, 0xFFE4703A), ink(0xFF2B1730, 0xFF4F2438, 0xFF8A4038, 0xFF6B2F38, 0xFF4B202F, 0xFF301523, 0xFFFFE2B4, 0xFFF29A4A)),
    BALLOONS("balloons", "Balloons", ink(0xFF8ECDF4, 0xFFBFE4F9, 0xFFFDF2E6, 0xFFFFFFFF, 0xFFE9F5FC, 0xFFD3EAF8, 0xFFFFF5CF, 0xFFFF7A66), ink(0xFF1A1B4B, 0xFF43357A, 0xFF9A5F8F, 0xFF574A8C, 0xFF40386F, 0xFF2B2754, 0xFFFDF0D8, 0xFFFF9A6C)),
    LANTERNS("lanterns", "Lanterns", ink(0xFFDDEBF2, 0xFFF1F1EA, 0xFFFFF1DE, 0xFFA9C6C8, 0xFF8FB9C2, 0xFF6FA0B0, 0xFFFFFFFF, 0xFFF2735A), ink(0xFF0D1636, 0xFF1C2A55, 0xFF3A3F6E, 0xFF1C2A4C, 0xFF14203E, 0xFF0C152C, 0xFFF3EBD2, 0xFFFFB257)),
    PARLOUR("parlour", "Card room", ink(0xFFF3E7D3, 0xFFEFE0C8, 0xFFE4D0B2, 0xFFDDC6A3, 0xFFB98A5C, 0xFF8F6038, 0xFFFFF9E8, 0xFFC9A978), ink(0xFF17352D, 0xFF12291F, 0xFF0C1D17, 0xFF1E4437, 0xFF4A2B1B, 0xFF2E1A10, 0xFFFFDC9B, 0xFFD9B36A)),
    ARCADE("arcade", "Arcade", ink(0xFFFFD6EC, 0xFFE4DBFF, 0xFFCFEFFF, 0xFFB9A7F5, 0xFF8C7BE8, 0xFF6A5AD6, 0xFFFFE38F, 0xFFFF7FB6), ink(0xFF120A33, 0xFF2C1160, 0xFF6A1B7C, 0xFF281058, 0xFF1A0A40, 0xFF0D0626, 0xFFFFB45E, 0xFFFF5FC0));

    companion object {
        fun of(id: String): World? = entries.firstOrNull { it.id == id }

        private val homes: Map<String, World> = buildMap {
            fun put(w: World, ids: String) = ids.split(' ').forEach { put(it, w) }
            put(HILLS, "gem_crush hill_climb_buggy township_farm_city mini_golf_9 save_the_doggy_bees kids_magnetic_jigsaw kids_travel_coloring link_2248 snakes_ladders minesweeper")
            put(OCEAN, "one_net_fish_reef naval_grid bubble_cannon_pop bubble_wrap_zen liquid_sort color_flow pebble_ripple_zen mancala_kalah")
            put(FOREST, "trap_path_hex_fox classic_snake archery_wind_master garden_lane_defense bastion_tower_defense wooden_dominoes_zen unblock_escape sokoban_crates checkers_bot dominoes_draw")
            put(SPACE, "star_blaster_wing lucky_crash_rocket word_rescue sky_tower_stack casino_mines_grid limbo_target_mult hex_bridge_strategy sun_moon_binary tile_2048 color_cannon_blast")
            put(DESERT, "slingshot_fortress tank_ricochet_2p cryptogram_quotes tangram_fit golden_scratch_cards dragon_tiger_duel backgammon_classic")
            put(SNOW, "glacier_ice_slide slitherlink_loop nonogram_picross chess_bot newton_cradle_3d freecell_solitaire")
            put(CITY, "metro_lane_surfer crosswalk_hop pocket_hotel_tycoon crowd_gate_rush basketball_swipe lights_out pipe_rotate penalty_kick super_over_cricket american_football_fg baseball_homerun_derby")
            put(BLOSSOM, "sudoku_classic mini_sudoku_6x6 mahjong_pairs mahjong_3d_triple three_tiles_zen_match gomoku_five_stones bamboo_chimes_zen kakuro_sums calcudoku_math_grid sumo_ring_clash_2p spider_solitaire")
            put(ISLAND, "island_bridges_hashi word_swipe_grid spelling_hive gravity_fruit_mix kinetic_sand_studio fruit_slice carrom_flick tripeaks_solitaire party_tug_of_war")
            put(AUTUMN, "letter_wheel word_search five_letter_guess mini_crossword anagram_tile_sprint word_links_4x4 slide_15 crown_queens dots_and_boxes")
            put(BALLOONS, "flappy_glide pocket_pet_buddy ludo_race color_match_4p_classic block_clear kids_abc_123_trace royal_kingdom_castle bingo_75_hall plinko_prize_drop silicone_pop_it_3d world_atlas_trivia")
            put(LANTERNS, "path_zip glow_mandala_zen reversi_bot shadow_blade_survival hilo_card_streak keno_80_draw yatzy_dice tricky_brain_riddles impostor_party")
            put(PARLOUR, "pool_8_ball klondike_solitaire club_21_blackjack pro_darts royal_video_poker european_roulette royal_baccarat pub_snooker_147 teen_patti_classic indian_rummy_13 classic_craps_dice sic_bo_dice texas_holdem_club gin_rummy_classic classic_spades_4p hearts_moonshot_4p crazy_eights_parlor tile_rummy_walnut farkle_10k_dice")
            put(ARCADE, "air_hockey_2p brick_breaker piano_tiles_rhythm neon_cube_jump royal_777_slots mega_fortune_wheel vegas_5reel_slots laser_mirror_prism ballz_volley_bounce alley_strike_bowling stroop_brain_flash fidget_switches_zen four_in_row_bot ultimate_ttt")
        }

        /** A game's own home, so no two neighbours in the list look the same. */
        fun homeOf(gameId: String): World = homes[gameId] ?: entries[(gameId.hashCode() and 0x7FFFFFFF) % entries.size]
    }
}

/** One picture: a world, turned a little in colour and laid out its own way for each game. */
internal class Scene(val world: World, val dark: Boolean, val seed: Int) {
    private val turn = ((seed and 0x7FFF) % 33 - 16).toFloat()
    private val raw = if (dark) world.night else world.day
    val ink = WorldInk(
        raw.top.turned(turn), raw.middle.turned(turn), raw.low.turned(turn), raw.far.turned(turn),
        raw.near.turned(turn), raw.front.turned(turn), raw.orb, raw.bits
    )
    /** Words laid straight on the background use this. */
    val words: Color = if (dark) Color(0xFFFFF6E9) else Color(0xFF3F1B45)
    val rnd = Random(seed)
    val orbX = .16f + .68f * rnd.nextFloat()
    val flip = rnd.nextBoolean()
    val spots: List<Triple<Float, Float, Float>> = List(40) { Triple(rnd.nextFloat(), rnd.nextFloat(), rnd.nextFloat()) }

    companion object {
        fun forGame(gameId: String, picked: String, dark: Boolean) = Scene(World.of(picked) ?: World.homeOf(gameId), dark, gameId.hashCode() and 0x7FFFFFFF)
    }
}

/** The same colour, moved [by] degrees round the colour circle. */
internal fun Color.turned(by: Float): Color {
    val mx = max(red, max(green, blue)); val mn = min(red, min(green, blue)); val d = mx - mn
    if (d < .02f) return this
    val h = when (mx) { red -> ((green - blue) / d).mod(6f); green -> (blue - red) / d + 2f; else -> (red - green) / d + 4f } * 60f
    return Color.hsv((h + by).mod(360f), if (mx == 0f) 0f else d / mx, mx, alpha)
}

/** Paints [scene] behind [content]. The land stays put in a cache; only the drifting bits are drawn again. */
@Composable
internal fun WorldStage(scene: Scene, moving: Boolean, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    var t by remember(scene) { mutableFloatStateOf(scene.spots[0].first * 20f) }
    LaunchedEffect(scene, moving) { if (moving) while (true) { delay(33); t += .033f } }
    Box(modifier.fillMaxSize()) {
        Spacer(Modifier.fillMaxSize().drawWithCache {
            val parts = land(scene, size)
            onDrawBehind { for (p in parts) p() }
        })
        Canvas(Modifier.fillMaxSize()) { drift(scene, t) }
        content()
    }
}

/** The same picture, standing still: for covers and guides. */
internal fun Modifier.worldPicture(scene: Scene): Modifier = drawWithCache {
    val parts = land(scene, size)
    onDrawBehind { clipRect { for (p in parts) p(); drift(scene, 6f) } }
}

/** The still picture drawn once, straight onto any canvas: for covers kept as pictures. */
internal fun DrawScope.drawWorldPicture(scene: Scene) {
    val parts = land(scene, size)
    clipRect { for (p in parts) p(); drift(scene, 6f) }
}

private typealias Part = DrawScope.() -> Unit

private fun wave(w: Float, h: Float, top: Float, dip: Float, bumps: Float, phase: Float): Path = Path().apply {
    moveTo(0f, h)
    val n = 36
    for (i in 0..n) lineTo(w * i / n, h * (top + dip * sin(i / n.toFloat() * bumps * 2 * PI.toFloat() + phase)))
    lineTo(w, h); close()
}

/** Everything that stands still, with its shapes worked out once. */
private fun land(s: Scene, size: Size): List<Part> {
    val w = size.width; val h = size.height; val u = min(w, h); val c = s.ink; val parts = mutableListOf<Part>()
    if (w <= 0f || h <= 0f) return parts
    val sky = Brush.verticalGradient(listOf(c.top, c.middle, c.low), 0f, h * .9f)
    parts += { drawRect(sky) }
    fun orb(x: Float, y: Float, r: Float, moon: Boolean = s.dark) {
        val at = Offset(w * x, h * y); val glow = com.topgames.ui.SafeBrush.radialGradient(listOf(c.orb.copy(alpha = if (s.dark) .28f else .75f), Color.Transparent), at, u * r * 4.5f)
        parts += { drawCircle(glow, u * r * 4.5f, at); drawCircle(c.orb, u * r, at); if (moon) drawCircle(c.top.copy(alpha = .16f), u * r * .22f, at + Offset(-u * r * .3f, u * r * .2f)) }
    }
    fun ground(top: Float, dip: Float, bumps: Float, color: Color, phase: Float = s.orbX * 6f) {
        val p = wave(w, h, top, dip, bumps, phase); val b = Brush.verticalGradient(listOf(lerp(color, Color.White, if (s.dark) .07f else .14f), color), h * (top - dip), h * min(1f, top + .2f))
        parts += { drawPath(p, b) }
    }
    fun stars(n: Int, below: Float = .6f) { if (s.dark) parts += { for (i in 0 until n) { val (x, y, k) = s.spots[i]; drawCircle(Color.White.copy(alpha = .25f + .4f * k), u * (.0015f + .0020f * k), Offset(w * x, h * y * below)) } } }
    fun clouds(list: List<Triple<Float, Float, Float>>, alpha: Float) { parts += { for ((x, y, k) in list) puff(Offset(w * x, h * y), u * .05f * (.6f + k), c.orb.copy(alpha = alpha)) } }
    fun row(y: Float, count: Int, draw: DrawScope.(Offset, Float) -> Unit) {
        val r = Random(s.seed + (y * 100).toInt()); val many = (count * max(1f, w / h * 1.2f)).toInt()
        val at = List(many) { Triple((it + r.nextFloat() * .8f) / many, r.nextFloat(), r.nextFloat()) }
        parts += { for ((x, dy, k) in at) draw(Offset(w * x, h * (y + dy * .02f)), u * (.75f + .5f * k)) }
    }
    when (s.world) {
        World.HILLS -> {
            stars(30); orb(s.orbX, .12f, .075f); if (!s.dark) clouds(s.spots.take(4).map { Triple(it.first, .08f + it.second * .3f, it.third) }, .6f)
            ground(.72f, .035f, 1.2f, c.far); ground(.81f, .030f, 1.6f, c.near, 2f); ground(.91f, .022f, 1.1f, c.front, 4f)
            row(.83f, 5) { at, k -> drawLine(c.front, at, at - Offset(0f, k * .05f), k * .010f); drawCircle(lerp(c.front, c.near, .4f), k * .034f, at - Offset(0f, k * .065f)) }
        }
        World.OCEAN -> {
            val rays = List(5) { i -> Path().apply { val x = w * (.1f + i * .2f + s.spots[i].first * .08f); moveTo(x, 0f); lineTo(x + u * .10f, 0f); lineTo(x + u * .34f, h * .72f); lineTo(x + u * .06f, h * .72f); close() } }
            val fade = Brush.verticalGradient(listOf(Color.White.copy(alpha = if (s.dark) .07f else .30f), Color.Transparent), 0f, h * .7f)
            parts += { for (r in rays) drawPath(r, fade) }
            ground(.80f, .020f, 1.4f, c.far); ground(.90f, .014f, 1.8f, c.near, 1f)
            row(.95f, 7) { at, k -> coral(at, k * .10f, if (at.x.toInt() % 2 == 0) c.bits else lerp(c.bits, c.orb, .45f)) }
            ground(.965f, .006f, 2f, c.front, 3f)
        }
        World.FOREST -> {
            stars(24, .4f); orb(s.orbX, .14f, .06f)
            row(.66f, 11) { at, k -> pine(at, k * .17f, c.far) }; ground(.66f, .015f, 1.5f, c.far)
            row(.80f, 8) { at, k -> pine(at, k * .23f, c.near) }; ground(.80f, .015f, 1.2f, c.near, 2f)
            row(.97f, 6) { at, k -> pine(at, k * .27f, c.front) }; ground(.95f, .010f, 1.6f, c.front, 4f)
        }
        World.SPACE -> {
            for ((i, p) in listOf(Offset(w * .2f, h * .25f), Offset(w * .85f, h * .6f)).withIndex()) { val b = com.topgames.ui.SafeBrush.radialGradient(listOf((if (i == 0) c.far else c.near).copy(alpha = .45f), Color.Transparent), p, u * .75f); parts += { drawCircle(b, u * .75f, p) } }
            parts += { for ((x, y, k) in s.spots) drawCircle(c.bits.copy(alpha = .35f + .5f * k), u * (.0016f + .0026f * k), Offset(w * x, h * y)) }
            planet(parts, Offset(w * (if (s.flip) .86f else .14f), h * .90f), u * .30f, c.front, c.far, ring = false)
            planet(parts, Offset(w * s.orbX, h * .11f), u * .075f, c.orb, c.near, ring = true)
        }
        World.DESERT -> {
            stars(26); orb(s.orbX, .20f, .10f)
            ground(.70f, .030f, 1.0f, c.far); ground(.80f, .035f, .8f, c.near, 1.4f)
            row(.83f, 2) { at, k -> cactus(at, k * .13f, c.bits) }; ground(.90f, .028f, .9f, c.front, 3.4f)
        }
        World.SNOW -> {
            stars(34, .5f); orb(s.orbX, .12f, .055f)
            peaks(parts, s, w, h, .70f, .26f, 3, c.far, c.front); peaks(parts, s, w, h, .80f, .18f, 4, lerp(c.far, c.near, .5f), c.front)
            ground(.82f, .018f, 1.3f, c.near); row(.90f, 6) { at, k -> pine(at, k * .16f, lerp(c.far, Color(0xFF1E4A5C), if (s.dark) .3f else .55f), snow = true) }; ground(.92f, .012f, 1.1f, c.front, 2f)
        }
        World.CITY -> {
            stars(26, .5f); orb(s.orbX, .13f, .055f)
            towers(parts, s, w, h, .50f, 11, c.far, 1); towers(parts, s, w, h, .66f, 8, c.near, 2); towers(parts, s, w, h, .84f, 7, c.front, 3)
        }
        World.BLOSSOM -> {
            stars(24); orb(s.orbX, .16f, .09f); ground(.76f, .030f, 1.2f, c.far); ground(.86f, .022f, 1.5f, c.near, 2f)
            row(.85f, 4) { at, k -> roundTree(at, k * .15f, c.bits, lerp(c.front, Color(0xFF6B3F3A), .6f)) }; ground(.94f, .012f, 1.1f, c.front, 4f)
            val side = if (s.flip) 1f else -1f
            parts += { branch(Offset(if (s.flip) w else 0f, h * .03f), side, u * .62f, c.bits, lerp(c.front, Color(0xFF6B3F3A), .65f)) }
        }
        World.ISLAND -> {
            stars(20, .4f); orb(.5f, if (s.dark) .58f else .14f, if (s.dark) .12f else .07f)
            if (!s.dark) clouds(s.spots.take(4).map { Triple(it.first, .08f + it.second * .25f, it.third) }, .65f)
            val sea = Brush.verticalGradient(listOf(c.far, c.near), h * .62f, h * .9f); parts += { drawRect(sea, Offset(0f, h * .62f), Size(w, h * .38f)) }
            ground(.89f, .018f, .7f, c.front)
            parts += { palm(Offset(w * (if (s.flip) .88f else .12f), h * .93f), u * .46f, if (s.flip) -1f else 1f, c.bits, lerp(c.bits, Color(0xFF7A4B2C), .7f)) }
        }
        World.AUTUMN -> {
            stars(20); orb(s.orbX, .15f, .07f); row(.74f, 8) { at, k -> roundTree(at, k * .12f, c.far, c.near) }; ground(.74f, .014f, 1.4f, lerp(c.far, c.near, .25f))
            row(.87f, 5) { at, k -> roundTree(at, k * .18f, if (at.x.toInt() % 3 == 0) c.bits else c.near, lerp(c.front, Color(0xFF5A3424), .5f)) }; ground(.87f, .014f, 1.1f, c.near, 2f); ground(.95f, .010f, 1.5f, c.front, 4f)
        }
        World.BALLOONS -> {
            stars(30); orb(s.orbX, .10f, .065f)
            row(.97f, 7) { at, k -> puff(at, k * .13f, c.far.copy(alpha = if (s.dark) .55f else .75f)) }; row(1.0f, 7) { at, k -> puff(at, k * .12f, c.near) }
        }
        World.LANTERNS -> {
            stars(34, .5f); orb(s.orbX, .12f, .06f); peaks(parts, s, w, h, .64f, .13f, 5, lerp(c.far, c.low, .35f), null); peaks(parts, s, w, h, .66f, .08f, 6, c.far, null)
            val lake = Brush.verticalGradient(listOf(lerp(c.near, c.low, .4f), c.near, c.front), h * .65f, h); parts += { drawRect(lake, Offset(0f, h * .65f), Size(w, h * .35f)) }
            parts += { for ((x, y, k) in s.spots.take(16)) drawLine(c.orb.copy(alpha = .10f + .12f * k), Offset(w * x, h * (.68f + y * .30f)), Offset(w * x + u * (.05f + .12f * k), h * (.68f + y * .30f)), u * .003f, StrokeCap.Round) }
        }
        World.PARLOUR -> {
            val step = u * .17f
            parts += {
                var y = 0f; var odd = false
                while (y < h * .88f) { var x = if (odd) step / 2 else 0f; while (x < w + step) { crest(Offset(x, y), step * .34f, c.far); x += step }; y += step * .62f; odd = !odd }
                drawRect(c.front, Offset(0f, h * .88f), Size(w, h * .12f)); drawRect(c.near, Offset(0f, h * .88f), Size(w, h * .010f)); drawRect(c.bits.copy(alpha = .5f), Offset(0f, h * .896f), Size(w, h * .002f))
            }
            for (x in listOf(.2f, .8f)) { val at = Offset(w * x, h * .02f); val b = com.topgames.ui.SafeBrush.radialGradient(listOf(c.orb.copy(alpha = if (s.dark) .30f else .55f), Color.Transparent), at, u * .72f); parts += { drawCircle(b, u * .72f, at) } }
        }
        World.ARCADE -> {
            stars(40, .6f); val at = Offset(w / 2, h * .60f); val r = u * .34f
            val b = Brush.verticalGradient(listOf(c.orb, c.bits), at.y - r, at.y + r); val glow = com.topgames.ui.SafeBrush.radialGradient(listOf(c.bits.copy(alpha = .35f), Color.Transparent), at, r * 2f)
            parts += { drawCircle(glow, r * 2f, at); drawCircle(b, r, at); for (i in 0 until 6) drawRect(lerp(c.middle, c.low, .8f), Offset(at.x - r, at.y - r * .15f + i * r * .17f), Size(r * 2, r * (.02f + .012f * i))) }
            val floor = Brush.verticalGradient(listOf(c.far, c.front), h * .66f, h); parts += { drawRect(floor, Offset(0f, h * .66f), Size(w, h * .34f)); for (i in -14..14) drawLine(c.bits.copy(alpha = .45f), Offset(w / 2 + i * u * .05f, h * .66f), Offset(w / 2 + i * u * .30f, h), u * .0025f) }
        }
    }
    return parts
}

/** The part that moves: bubbles, petals, snow, lanterns. [t] is seconds. */
private fun DrawScope.drift(s: Scene, t: Float) {
    val w = size.width; val h = size.height; val u = min(w, h); val c = s.ink
    fun each(n: Int, draw: (x: Float, y: Float, k: Float, i: Int) -> Unit) { for (i in 0 until n) { val (x, y, k) = s.spots[i]; draw(x, y, k, i) } }
    fun twinkle(n: Int, below: Float = .55f) = each(n) { x, y, k, i -> drawCircle(Color.White.copy(alpha = .45f + .45f * sin(t * (1.1f + k) + i)), u * .0034f, Offset(w * ((x + .37f) % 1f), h * y * below)) }
    fun falling(n: Int, speed: Float, draw: (Offset, Float, Float) -> Unit) = each(n) { x, y, k, i ->
        val fall = (y + t * speed * (.6f + .6f * k)) % 1.1f - .05f
        draw(Offset(w * ((x + .05f * sin(t * .7f + i) + 1f) % 1f), h * fall), u * (.006f + .007f * k), t * (25 + 50 * k) + i * 40)
    }
    when (s.world) {
        World.HILLS -> if (s.dark) { twinkle(6); fireflies(s, t, 12) } else falling(10, .022f) { at, r, _ -> drawCircle(c.bits.copy(alpha = .8f), r * .7f, at); drawLine(c.bits.copy(alpha = .6f), at, at + Offset(r * .5f, r * 2f), r * .22f) }
        World.OCEAN -> {
            each(16) { x, y, k, i -> val up = 1.05f - (y + t * .045f * (.5f + k)) % 1.1f; val r = u * (.006f + .013f * k); val at = Offset(w * x + sin(t + i) * u * .012f, h * up); drawCircle(Color.White.copy(alpha = .30f), r, at); drawCircle(Color.White.copy(alpha = .65f), r, at, style = Stroke(u * .0022f)) }
            each(5) { x, y, k, i -> val left = i % 2 == 0; val go = (x + t * .018f * (.6f + k)) % 1.3f - .15f; fish(Offset(w * (if (left) 1 - go else go), h * (.14f + y * .68f) + sin(t * 1.3f + i) * u * .008f), u * (.020f + .016f * k), left, if (i % 2 == 0) c.bits.copy(alpha = .75f) else c.orb.copy(alpha = .55f), sin(t * 6 + i)) }
        }
        World.FOREST -> if (s.dark) fireflies(s, t, 18) else falling(9, .030f) { at, r, a -> leaf(at, r * 1.3f, a, c.near.copy(alpha = .8f)) }
        World.SPACE -> {
            twinkle(14, 1f); val at = Offset(w * s.orbX, h * .11f); drawCircle(c.bits.copy(alpha = .9f), u * .011f, at + Offset(cos(t * .35f) * u * .17f, sin(t * .35f) * u * .06f))
            val p = t % 9f; if (p < 1.1f) { val a = Offset(w * (.95f - p * .55f), h * (.10f + p * .22f)); drawLine(Brush.linearGradient(listOf(Color.White.copy(alpha = .9f * (1 - p / 1.1f)), Color.Transparent), a, a + Offset(u * .16f, -u * .07f)), a, a + Offset(u * .16f, -u * .07f), u * .005f, StrokeCap.Round) }
        }
        World.DESERT -> { if (s.dark) twinkle(8, .45f); each(12) { x, y, k, _ -> val go = (x + t * .03f * (.5f + k)) % 1.2f - .1f; drawLine(c.far.copy(alpha = .55f), Offset(w * go, h * (.62f + y * .34f)), Offset(w * go + u * (.02f + .05f * k), h * (.62f + y * .34f)), u * .0028f, StrokeCap.Round) } }
        World.SNOW -> {
            if (s.dark) for (i in 0..2) { val p = Path(); val y0 = h * (.14f + i * .06f); p.moveTo(0f, y0); for (j in 0..24) p.lineTo(w * j / 24f, y0 + sin(j * .42f + t * .28f + i) * h * .032f); for (j in 24 downTo 0) p.lineTo(w * j / 24f, y0 + h * .12f + sin(j * .36f + t * .22f + i) * h * .03f); p.close(); drawPath(p, Brush.verticalGradient(listOf(Color.Transparent, listOf(Color(0xFF6CF0C2), Color(0xFF7AB8FF), Color(0xFFC08CFF))[i].copy(alpha = .20f), Color.Transparent), y0 - h * .03f, y0 + h * .15f)) }
            falling(30, .050f) { at, r, _ -> drawCircle(c.bits.copy(alpha = .85f), r * .62f, at) }
        }
        World.CITY -> {
            if (s.dark) { twinkle(8, .4f); each(22) { x, y, k, i -> if (sin(t * .5f * (.4f + k) + i * 1.7f) > .1f) drawRect(c.bits.copy(alpha = .75f), Offset(w * x, h * (.70f + y * .28f)), Size(u * .011f, u * .015f)) } }
            else each(4) { x, y, k, _ -> puff(Offset(w * ((x + t * .008f * (.5f + k)) % 1.3f - .15f), h * (.10f + y * .25f)), u * .045f * (.7f + k), Color.White.copy(alpha = .7f)) }
        }
        World.BLOSSOM -> falling(18, .032f) { at, r, a -> leaf(at, r * 1.15f, a, c.bits.copy(alpha = .85f)) }
        World.ISLAND -> {
            for (i in 0..5) { val y = h * (.655f + i * .038f); val p = Path(); p.moveTo(0f, y); for (j in 0..20) p.lineTo(w * j / 20f, y + sin(j * .9f + t * (.7f + i * .1f) + i * 2) * u * .006f); drawPath(p, c.orb.copy(alpha = .16f + .05f * i), style = Stroke(u * .005f)) }
            if (!s.dark) each(3) { x, y, _, i -> gull(Offset(w * ((x + t * .02f) % 1.2f - .1f), h * (.10f + y * .22f)), u * .022f, sin(t * 4 + i), Color(0xFF4F6F86)) } else twinkle(8, .35f)
        }
        World.AUTUMN -> falling(18, .036f) { at, r, a -> leaf(at, r * 1.5f, a, (if (a.toInt() % 2 == 0) c.bits else c.near).copy(alpha = .9f)) }
        World.BALLOONS -> {
            if (s.dark) twinkle(8) else each(4) { x, y, k, _ -> puff(Offset(w * ((x + t * .007f * (.5f + k)) % 1.3f - .15f), h * (.10f + y * .5f)), u * .05f * (.7f + k), Color.White.copy(alpha = .75f)) }
            for (i in 0..3) { val (x, y, k) = s.spots[i + 6]; balloon(Offset(w * (.10f + .80f * ((i * .28f + x * .18f) % 1f)), h * (.14f + .62f * ((i * .37f + y * .2f) % 1f)) + sin(t * .5f + i * 2) * u * .018f), u * (.055f + .035f * k), c.bits.turned(i * 85f), s.dark) }
        }
        World.LANTERNS -> {
            if (s.dark) { twinkle(8, .4f); each(13) { x, y, k, i -> val up = 1.05f - (y + t * .016f * (.5f + k)) % 1.15f; lantern(Offset(w * x + sin(t * .5f + i) * u * .02f, h * up), u * (.014f + .018f * k), c.bits, .85f + .15f * sin(t * 2 + i)) } }
            else for (i in 0..3) { val (x, y, k) = s.spots[i + 3]; kite(Offset(w * (.08f + .84f * x) + sin(t * .6f + i) * u * .03f, h * (.10f + .40f * y) + cos(t * .8f + i) * u * .014f), u * (.035f + .02f * k), c.bits.turned(i * 70f), t + i) }
        }
        World.PARLOUR -> each(14) { x, y, k, i -> drawCircle(c.orb.copy(alpha = (.20f + .20f * sin(t * .6f + i))), u * (.002f + .003f * k), Offset(w * ((x + sin(t * .09f + i) * .05f + 1f) % 1f), h * ((y + 1f - t * .006f * (.5f + k)).mod(1f)))) }
        World.ARCADE -> {
            if (s.dark) twinkle(12); for (i in 0..7) { val f = ((i + t * .35f) % 8f) / 8f; val y = h * (.66f + .34f * f * f); drawLine(c.bits.copy(alpha = .20f + .45f * f), Offset(0f, y), Offset(w, y), u * (.0012f + .003f * f)) }
            each(7) { x, y, k, i -> val at = Offset(w * (.08f + .84f * ((x + t * .006f) % 1f)), h * (.06f + .5f * ((y + 1f - t * .010f * (.4f + k)).mod(1f))))
                // The outlines fade before they rise behind the bars at the top, so none pokes out past a bar's end.
                val clear = ((at.y / h - .2f) / .1f).coerceIn(0f, 1f); if (clear <= 0f) return@each
                rotate(t * 14 * (if (i % 2 == 0) 1 else -1) + i * 50, at) { val r = u * (.014f + .012f * k); val col = c.bits.turned(i * 55f).copy(alpha = .5f * clear); when (i % 3) { 0 -> drawCircle(col, r, at, style = Stroke(u * .004f)); 1 -> drawRect(col, at - Offset(r, r), Size(r * 2, r * 2), style = Stroke(u * .004f)); else -> drawPath(Path().apply { moveTo(at.x, at.y - r); lineTo(at.x + r, at.y + r); lineTo(at.x - r, at.y + r); close() }, col, style = Stroke(u * .004f)) } } }
        }
    }
}

private fun DrawScope.fireflies(s: Scene, t: Float, n: Int) {
    val u = min(size.width, size.height)
    for (i in 0 until n) { val (x, y, k) = s.spots[i]; val at = Offset(size.width * x + sin(t * .4f * (1 + k) + i) * u * .06f, size.height * (.40f + .55f * y) + cos(t * .5f + i) * u * .04f); val a = (.5f + .5f * sin(t * (1 + k) + i * 2)).coerceIn(0f, 1f); drawCircle(s.ink.bits.copy(alpha = .18f * a), u * .018f, at); drawCircle(s.ink.bits.copy(alpha = .9f * a), u * .0048f, at) }
}

private val PuffShape = listOf(Triple(-1.1f, .15f, .7f), Triple(0f, -.2f, 1f), Triple(1f, .1f, .75f), Triple(1.9f, .3f, .5f), Triple(-1.9f, .35f, .45f))
private fun DrawScope.puff(c: Offset, r: Float, color: Color) { for ((dx, dy, k) in PuffShape) drawCircle(color, r * k, Offset(c.x + dx * r, c.y + dy * r)) }

private fun DrawScope.pine(at: Offset, tall: Float, color: Color, snow: Boolean = false) {
    drawLine(lerp(color, Color.Black, .25f), at, at - Offset(0f, tall * .3f), tall * .07f)
    for (i in 0..2) { val y = at.y - tall * (.16f + i * .24f); val half = tall * (.27f - i * .06f); drawPath(Path().apply { moveTo(at.x - half, y); lineTo(at.x + half, y); lineTo(at.x, y - tall * .40f); close() }, color); if (snow) drawPath(Path().apply { moveTo(at.x - half * .42f, y - tall * .23f); lineTo(at.x + half * .42f, y - tall * .23f); lineTo(at.x, y - tall * .40f); close() }, Color.White.copy(alpha = .85f)) }
}

private fun DrawScope.roundTree(at: Offset, tall: Float, top: Color, trunk: Color) {
    drawLine(trunk, at, at - Offset(0f, tall * .6f), tall * .10f, StrokeCap.Round)
    drawCircle(lerp(top, Color.Black, .08f), tall * .34f, at - Offset(-tall * .18f, tall * .72f)); drawCircle(top, tall * .38f, at - Offset(tall * .12f, tall * .82f)); drawCircle(lerp(top, Color.White, .18f), tall * .20f, at - Offset(tall * .16f, tall * .95f))
}

private fun DrawScope.coral(at: Offset, r: Float, color: Color) { for (a in listOf(-34f, -12f, 10f, 32f)) { val e = at + Offset(sin(a * PI.toFloat() / 180) * r, -cos(a * PI.toFloat() / 180) * r); drawLine(color, at, e, r * .16f, StrokeCap.Round); drawCircle(color, r * .12f, e) } }

private fun DrawScope.cactus(at: Offset, tall: Float, color: Color) {
    val k = tall * .20f; drawLine(color, at + Offset(0f, tall * .2f), at - Offset(0f, tall), k, StrokeCap.Round)
    for (d in listOf(-1f, 1f)) { val a = at - Offset(0f, tall * (if (d < 0) .38f else .52f)); val b = a + Offset(d * tall * .34f, 0f); drawLine(color, a, b, k * .75f, StrokeCap.Round); drawLine(color, b, b - Offset(0f, tall * .30f), k * .75f, StrokeCap.Round) }
}

private fun DrawScope.palm(at: Offset, tall: Float, lean: Float, leaf: Color, trunk: Color) {
    val top = at + Offset(lean * tall * .22f, -tall)
    drawPath(Path().apply { moveTo(at.x, at.y); quadraticTo(at.x + lean * tall * .02f, at.y - tall * .6f, top.x, top.y) }, trunk, style = Stroke(tall * .055f, cap = StrokeCap.Round))
    for (a in listOf(-165f, -125f, -80f, -40f, -5f, 25f, 160f)) { val r = a * PI.toFloat() / 180; val e = top + Offset(cos(r) * tall * .42f, sin(r) * tall * .26f + tall * .12f); val m = top + Offset(cos(r) * tall * .24f, sin(r) * tall * .26f - tall * .06f); drawPath(Path().apply { moveTo(top.x, top.y); quadraticTo(m.x, m.y, e.x, e.y); quadraticTo(m.x, m.y + tall * .10f, top.x, top.y); close() }, leaf) }
}

private fun DrawScope.branch(at: Offset, side: Float, long: Float, flower: Color, wood: Color) {
    fun p(x: Float, y: Float) = Offset(at.x - side * x * long, at.y + y * long)
    drawPath(Path().apply { val a = p(-.05f, .0f); val b = p(.4f, .02f); val d = p(.9f, .20f); moveTo(a.x, a.y); quadraticTo(b.x, b.y, d.x, d.y) }, wood, style = Stroke(long * .028f, cap = StrokeCap.Round))
    drawLine(wood, p(.45f, .06f), p(.62f, .24f), long * .016f, StrokeCap.Round); drawLine(wood, p(.25f, .03f), p(.34f, .19f), long * .016f, StrokeCap.Round)
    for ((x, y, k) in listOf(Triple(.18f, .04f, .9f), Triple(.33f, .19f, 1.1f), Triple(.46f, .07f, .8f), Triple(.61f, .24f, 1.2f), Triple(.70f, .12f, 1f), Triple(.86f, .20f, .9f), Triple(.52f, .16f, .7f))) {
        val o = p(x, y); val r = long * .030f * k; for (i in 0..4) { val a = i * 72f * PI.toFloat() / 180; drawCircle(flower, r * .62f, o + Offset(cos(a) * r, sin(a) * r)) }; drawCircle(Color(0xFFFFE9A8), r * .38f, o)
    }
}

private fun DrawScope.leaf(at: Offset, r: Float, turn: Float, color: Color) = rotate(turn, at) { drawPath(Path().apply { moveTo(at.x - r * 1.4f, at.y); quadraticTo(at.x, at.y - r * 1.2f, at.x + r * 1.4f, at.y); quadraticTo(at.x, at.y + r * 1.2f, at.x - r * 1.4f, at.y); close() }, color) }

private fun DrawScope.fish(at: Offset, r: Float, left: Boolean, color: Color, wag: Float) {
    val d = if (left) -1f else 1f
    drawOval(color, Offset(at.x - r, at.y - r * .55f), Size(r * 2, r * 1.1f))
    drawPath(Path().apply { moveTo(at.x - d * r * .8f, at.y); lineTo(at.x - d * r * 1.6f, at.y - r * (.6f + .15f * wag)); lineTo(at.x - d * r * 1.6f, at.y + r * (.6f - .15f * wag)); close() }, color)
    drawCircle(Color.White.copy(alpha = .9f), r * .16f, Offset(at.x + d * r * .55f, at.y - r * .12f))
}

private fun DrawScope.gull(at: Offset, r: Float, flap: Float, color: Color) = drawPath(Path().apply { moveTo(at.x - r, at.y - r * .3f * flap); quadraticTo(at.x - r * .4f, at.y - r * .5f, at.x, at.y); quadraticTo(at.x + r * .4f, at.y - r * .5f, at.x + r, at.y - r * .3f * flap) }, color.copy(alpha = .7f), style = Stroke(r * .14f, cap = StrokeCap.Round))

private fun DrawScope.balloon(at: Offset, r: Float, color: Color, lit: Boolean) {
    if (lit) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(color.copy(alpha = .35f), Color.Transparent), at, r * 2f), r * 2f, at)
    val body = Path().apply { moveTo(at.x - r * .24f, at.y + r * 1.25f); cubicTo(at.x - r * 1.4f, at.y + r * .2f, at.x - r * 1.05f, at.y - r * 1.05f, at.x, at.y - r * 1.05f); cubicTo(at.x + r * 1.05f, at.y - r * 1.05f, at.x + r * 1.4f, at.y + r * .2f, at.x + r * .24f, at.y + r * 1.25f); close() }
    drawPath(body, color)
    drawPath(Path().apply { moveTo(at.x - r * .10f, at.y + r * 1.25f); cubicTo(at.x - r * .60f, at.y + r * .2f, at.x - r * .45f, at.y - r, at.x, at.y - r * 1.05f); cubicTo(at.x + r * .45f, at.y - r, at.x + r * .60f, at.y + r * .2f, at.x + r * .10f, at.y + r * 1.25f); close() }, Color.White.copy(alpha = .38f))
    for (d in listOf(-1f, 1f)) drawLine(Color(0xFF8A6244), Offset(at.x + d * r * .2f, at.y + r * 1.25f), Offset(at.x + d * r * .17f, at.y + r * 1.6f), r * .05f)
    drawRoundRect(Color(0xFF9A6B47), Offset(at.x - r * .22f, at.y + r * 1.58f), Size(r * .44f, r * .34f), CornerRadius(r * .08f))
}

private fun DrawScope.lantern(at: Offset, r: Float, color: Color, glow: Float) {
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(color.copy(alpha = .40f * glow), Color.Transparent), at, r * 3f), r * 3f, at)
    drawPath(Path().apply { moveTo(at.x - r * .62f, at.y + r); lineTo(at.x - r * .85f, at.y - r * .7f); quadraticTo(at.x, at.y - r * 1.5f, at.x + r * .85f, at.y - r * .7f); lineTo(at.x + r * .62f, at.y + r); close() }, Brush.verticalGradient(listOf(color, lerp(color, Color.White, .55f)), at.y - r, at.y + r))
}

private fun DrawScope.kite(at: Offset, r: Float, color: Color, t: Float) {
    drawPath(Path().apply { moveTo(at.x, at.y - r * 1.2f); lineTo(at.x + r * .85f, at.y); lineTo(at.x, at.y + r * 1.4f); lineTo(at.x - r * .85f, at.y); close() }, color)
    drawPath(Path().apply { moveTo(at.x, at.y - r * 1.2f); lineTo(at.x + r * .85f, at.y); lineTo(at.x, at.y); close() }, Color.White.copy(alpha = .35f))
    drawPath(Path().apply { moveTo(at.x, at.y + r * 1.4f); for (i in 1..10) lineTo(at.x + sin(i * .9f + t * 2) * r * .22f, at.y + r * (1.4f + i * .28f)) }, color.copy(alpha = .8f), style = Stroke(r * .08f))
}

private fun DrawScope.crest(at: Offset, r: Float, color: Color) {
    val p = Path().apply { for (i in 0..3) { val a = i * PI.toFloat() / 2; val ex = at.x + cos(a) * r; val ey = at.y + sin(a) * r; val lx = at.x + cos(a + .55f) * r * .62f; val ly = at.y + sin(a + .55f) * r * .62f; val rx = at.x + cos(a - .55f) * r * .62f; val ry = at.y + sin(a - .55f) * r * .62f; moveTo(at.x, at.y); quadraticTo(lx, ly, ex, ey); quadraticTo(rx, ry, at.x, at.y) } }
    drawPath(p, color.copy(alpha = .55f)); drawCircle(color.copy(alpha = .9f), r * .10f, at)
}

private fun planet(parts: MutableList<Part>, at: Offset, r: Float, a: Color, b: Color, ring: Boolean) {
    val body = com.topgames.ui.SafeBrush.radialGradient(listOf(lerp(a, Color.White, .30f), a, lerp(a, b, .7f)), at + Offset(-r * .35f, -r * .4f), r * 1.6f)
    parts += {
        if (ring) rotate(-18f, at) { drawArc(b.copy(alpha = .9f), 180f, 180f, false, Offset(at.x - r * 1.75f, at.y - r * .45f), Size(r * 3.5f, r * .9f), style = Stroke(r * .16f)) }
        drawCircle(body, r, at); for ((x, y, k) in listOf(Triple(-.3f, .2f, .16f), Triple(.25f, -.35f, .11f), Triple(.35f, .3f, .2f))) drawCircle(b.copy(alpha = .28f), r * k, at + Offset(r * x, r * y))
        if (ring) rotate(-18f, at) { drawArc(b.copy(alpha = .9f), 0f, 180f, false, Offset(at.x - r * 1.75f, at.y - r * .45f), Size(r * 3.5f, r * .9f), style = Stroke(r * .16f)) }
    }
}

private fun peaks(parts: MutableList<Part>, s: Scene, w: Float, h: Float, base: Float, tall: Float, n: Int, color: Color, cap: Color?) {
    val r = Random(s.seed + n); val many = max(n, (n * w / h * 1.4f).toInt())
    val tops = List(many + 1) { Triple(w * (it + r.nextFloat() * .5f - .25f) / many, h * (base - tall * (.6f + .4f * r.nextFloat())), w / many * (.75f + .3f * r.nextFloat())) }
    val shapes = tops.map { (x, y, half) -> Path().apply { moveTo(x - half, h * base + h * .12f); lineTo(x, y); lineTo(x + half, h * base + h * .12f); close() } }
    val caps = tops.map { (x, y, half) -> val k = (h * (base + .12f) - y) * .24f; val m = half * .24f; Path().apply { moveTo(x, y); lineTo(x + m, y + k); lineTo(x + m * .35f, y + k * .78f); lineTo(x, y + k * 1.05f); lineTo(x - m * .4f, y + k * .78f); lineTo(x - m, y + k); close() } }
    parts += { shapes.forEachIndexed { i, p -> drawPath(p, color); if (cap != null) drawPath(caps[i], cap.copy(alpha = .92f)) }; drawRect(color, Offset(0f, h * (base + .115f)), Size(w, h * (1 - base))) }
}

private fun towers(parts: MutableList<Part>, s: Scene, w: Float, h: Float, top: Float, n: Int, color: Color, layer: Int) {
    val r = Random(s.seed + layer); val many = max(n, (n * w / h * 1.3f).toInt()); val bw = w / many
    val boxes = List(many + 1) { Rect(bw * it - bw * .1f * r.nextFloat(), h * (top + .16f * r.nextFloat()), bw * (it + 1), h) }
    val dots = boxes.flatMap { b -> buildList { val step = bw * .28f; var y = b.top + step; while (y < h * .97f) { for (i in 0..2) if (r.nextFloat() < .42f) add(Offset(b.left + step * (.35f + i * 1.0f), y)); y += step * 1.15f } } }
    val light = s.ink.bits.copy(alpha = if (s.dark) .16f + .12f * layer else .30f); val dot = Size(bw * .13f, bw * .17f)
    parts += { for ((i, b) in boxes.withIndex()) { drawRect(color, b.topLeft, b.size); if (i % 3 == 0) drawLine(color, Offset(b.center.x, b.top), Offset(b.center.x, b.top - h * .03f), bw * .05f) }; for (d in dots) drawRect(light, d, dot) }
}
