package com.topgames.ui.games

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import com.topgames.core.games.CastleGems
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

internal val CastleNames = listOf("shields", "crowns", "books", "leaves", "potions")
internal val CastleTints = listOf(Color(0xFF3B86F0), Color(0xFFFFC22E), Color(0xFFE9404F), Color(0xFF3FB65A), Color(0xFFA05AE8))
private val Gold = Color(0xFFFFD463); private val GoldDeep = Color(0xFFD08A14); private val GoldEdge = Color(0xFF8A5206)

/** Everything that can lie on the board, on a 100 × 100 sheet. [hp] shows the cracks of a crate or stone, or a lantern's colour. */
internal fun DrawScope.drawCastlePiece(kind: Int, hp: Int, c: Offset, s: Float) = sheet(c, s) {
    if (kind < CastleGems.CRATE) drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0x66100A20), Color.Transparent), Offset(50f, 90f), 40f), Offset(10f, 80f), Size(80f, 18f))
    when (kind) {
        0 -> { // shield
            val p = "M50 7C62 14 76 17 90 16C92 46 84 76 50 95C16 76 8 46 10 16C24 17 38 14 50 7Z"
            solid("M50 10C62 17 76 20 90 19C92 49 84 79 50 98C16 79 8 49 10 19C24 20 38 17 50 10Z", Color(0xFF7A4A08), Color(0xFF5E3604)); solid(p, Color(0xFFFFEBA0), GoldDeep, GoldEdge)
            val q = "M50 18C59 23 70 26 80 25.5C81 48 74 69 50 84C26 69 19 48 20 25.5C30 26 41 23 50 18Z"; solid(q, Color(0xFF8CC4FF), Color(0xFF1B55C4), Color(0xFF123B8E), 2f)
            clipPath(MatchInk.path(q)) { flat("M42 10L58 10L58 92L42 92Z", Color(0xFFF2F7FF)); flat("M10 38L90 38L90 53L10 53Z", Color(0xFFF2F7FF)); flat("M50 10L90 10L90 92L50 92Z", Color(0x26051B55)) }
            shine(30f, 33f, 8f, 18f, .65f, 20f); drawCircle(Gold, 7.5f, Offset(50f, 45.5f)); drawCircle(GoldEdge, 7.5f, Offset(50f, 45.5f), style = Stroke(1.8f)); drawCircle(Color.White.copy(alpha = .8f), 2.2f, Offset(47.6f, 43f))
        }
        1 -> { // crown
            solid("M8 30L28 48L50 12L72 48L92 30L84 86C64 93 36 93 16 86Z", Color(0xFF8A5206), Color(0xFF8A5206)); solid("M8 26L28 45L50 9L72 45L92 26L85 80C64 88 36 88 15 80Z", Color(0xFFFFF3A8), Color(0xFFF2A516), GoldEdge, 2.6f)
            solid("M14 68C36 76 64 76 86 68L85 81C64 89 36 89 15 81Z", Color(0xFFFFE27A), Color(0xFFCB7E0C), GoldEdge, 2f); for ((x, y) in listOf(8f to 25f, 50f to 9f, 92f to 25f)) { drawCircle(GoldEdge, 7.4f, Offset(x, y)); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, Color(0xFFFF8BA0), Color(0xFFD81E45)), Offset(x - 2f, y - 2f), 8f), 6f, Offset(x, y)) }
            solid("M50 46L60 58L50 70L40 58Z", Color(0xFFFF9AAE), Color(0xFFC3123A), Color(0xFF7D0622), 2f); drawCircle(Color(0xFF57C9F5), 4.5f, Offset(27f, 76f)); drawCircle(Color(0xFF57C9F5), 4.5f, Offset(73f, 76f)); drawCircle(Color(0xFF7BE08A), 4.5f, Offset(50f, 79f)); line("M22 43L27 63", Color(0xAAFFFFFF), 4f)
        }
        2 -> { // book
            solid("M18 14C18 9 22 7 26 7L80 7C86 7 89 10 89 15L89 86C89 91 86 94 81 94L26 94C20 94 16 91 16 86Z", Color(0xFF7E0E22), Color(0xFF55061A)); solid("M24 78L86 78L86 90L26 90C20 90 20 79 24 78Z", Color(0xFFFFFBEA), Color(0xFFDCC9A0), Color(0xFF9C8250), 1.4f); line("M27 82L85 82M27 86L85 86", Color(0xFFC9B383), 1.2f)
            solid("M16 14C16 9 20 6 25 6L80 6C85 6 88 9 88 14L88 78L26 78C20 78 16 81 16 86Z", Color(0xFFFF8C8C), Color(0xFFCB1B35), Color(0xFF7E0E22), 2.4f); flat("M16 14C16 9 20 6 25 6L29 6L29 78L26 78C20 78 16 81 16 86Z", Color(0x44430010))
            drawRoundRect(Gold, Offset(35f, 14f), Size(46f, 56f), CornerRadius(5f), style = Stroke(2.6f)); solid("M58 22L63 35L77 36L66 45L70 59L58 51L46 59L50 45L39 36L53 35Z", Color(0xFFFFF0A0), Color(0xFFE9A11B), GoldEdge, 1.6f); solid("M72 78L82 78L82 99L77 94L72 99Z", Color(0xFF7CC8FF), Color(0xFF2A6AD0), Color(0xFF123B8E), 1.6f); line("M22 12L22 70", Color(0x66FFFFFF), 2.6f)
        }
        3 -> { // oak leaf
            line("M50 70C49 82 46 90 40 97", Color(0xFF2B6B2E), 6f)
            val p = "M50 4C61 8 62 16 60 22C70 15 82 20 83 30C84 38 77 41 73 43C84 43 92 52 88 61C84 70 74 69 68 66C71 76 63 83 50 80C37 83 29 76 32 66C26 69 16 70 12 61C8 52 16 43 27 43C23 41 16 38 17 30C18 20 30 15 40 22C38 16 39 8 50 4Z"
            solid("M50 8C61 12 62 20 60 26C70 19 82 24 83 34C84 42 77 45 73 47C84 47 92 56 88 65C84 74 74 73 68 70C71 80 63 87 50 84C37 87 29 80 32 70C26 73 16 74 12 65C8 56 16 47 27 47C23 45 16 42 17 34C18 24 30 19 40 26C38 20 39 12 50 8Z", Color(0xFF14602F), Color(0xFF0D4521)); solid(p, Color(0xFFB9F27E), Color(0xFF1F9444), Color(0xFF12602D), 2.4f)
            line("M50 14L50 78M50 40L68 29M50 40L32 29M50 60L74 55M50 60L26 55", Color(0xAAE8FFC4), 3f); shine(28f, 28f, 6f, 12f, .6f, 30f)
        }
        4 -> { // potion
            val p = "M39 28L39 40C22 48 12 60 13 73C14 88 30 95 50 95C70 95 86 88 87 73C88 60 78 48 61 40L61 28Z"; solid(p, Color(0xFFF2E4FF), Color(0xFFC4A3F0), Color(0xFF552291), 2.8f)
            clipPath(MatchInk.path(p)) { solid("M8 62C24 55 36 68 52 62C66 57 78 60 92 63L92 98L8 98Z", Color(0xFFD59AFF), Color(0xFF7A22C8)); for ((x, y, r) in listOf(Triple(38f, 76f, 4.5f), Triple(56f, 83f, 3.2f), Triple(66f, 72f, 5.2f), Triple(48f, 69f, 2.4f))) { drawCircle(Color(0x88FFFFFF), r, Offset(x, y)); drawCircle(Color.White, r * .35f, Offset(x - r * .3f, y - r * .3f)) } }
            solid("M34 20C34 17 66 17 66 20L65 30C62 32 38 32 35 30Z", Color(0xFFFFEBA0), GoldDeep, GoldEdge, 2f); solid("M40 4C45 2 55 2 60 4L59 19L41 19Z", Color(0xFFE8B47E), Color(0xFF9A5E2C), Color(0xFF5E3414), 2f); shine(27f, 64f, 7f, 22f, .85f, 20f); line("M44 36L44 42", Color.White, 3f)
        }
        CastleGems.ROCKET_ROW, CastleGems.ROCKET_COL -> rotate(if (kind == CastleGems.ROCKET_COL) 0f else 90f, Offset(50f, 50f)) {
            // Two fireworks tied back to back: they leave in both directions.
            for (k in listOf(0f, 180f)) rotate(k, Offset(50f, 50f)) {
                solid("M34 50L34 28L66 28L66 50Z", Color(0xFFFFFFFF), Color(0xFFC9D4EA), Color(0xFF2C3A66), 2.2f); flat("M34 32L66 40L66 48L34 40Z", Color(0xFFE9404F)); solid("M28 29C34 14 43 6 50 2C57 6 66 14 72 29Z", Color(0xFFFF9C8F), Color(0xFFD4223C), Color(0xFF7E0E22), 2.2f); shine(43f, 17f, 4f, 11f, .8f, 24f); line("M39 30L39 48", Color.White, 3.4f)
            }
            drawRoundRect(GoldEdge, Offset(27f, 43f), Size(46f, 14f), CornerRadius(6f)); drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFF0A0), GoldDeep), 44f, 57f), Offset(29f, 44.5f), Size(42f, 11f), CornerRadius(5f))
        }
        CastleGems.BOMB -> {
            drawCircle(Color(0xFF120C22), 37f, Offset(48f, 58f)); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF9AA3D6), Color(0xFF474B7E), Color(0xFF1E1A3C)), Offset(34f, 42f), 52f), 34.5f, Offset(48f, 58f)); rotate(35f, Offset(68f, 30f)) { drawRoundRect(Color(0xFF120C22), Offset(56f, 22f), Size(26f, 16f), CornerRadius(4f)); drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFFFEBA0), GoldDeep), 58f, 80f), Offset(58f, 24f), Size(22f, 12f), CornerRadius(3f)) }
            line("M74 23C80 12 90 14 90 5", Color(0xFF6E4A2A), 4.6f); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, Color(0xFFFFD23E), Color(0x00FF7A1A)), Offset(90f, 8f), 14f), 14f, Offset(90f, 8f)); shine(32f, 42f, 11f, 20f, .75f, 42f); line("M22 68C28 80 42 86 56 83", Color(0x557E8AD8), 4f)
        }
        CastleGems.LANTERN -> {
            val g = CastleTints[hp.coerceIn(0, 4)]; drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(g.copy(alpha = .75f), Color.Transparent), Offset(50f, 54f), 50f), 50f, Offset(50f, 54f)); drawCircle(GoldEdge, 8f, Offset(50f, 11f), style = Stroke(5.4f)); drawCircle(Gold, 8f, Offset(50f, 11f), style = Stroke(2.8f))
            solid("M24 34L76 34L70 84L30 84Z", Color.White, g, GoldEdge, 2f); solid("M50 38C60 50 66 58 64 67C62 77 38 77 36 67C34 58 40 50 50 38Z", Color.White, lerp(g, Color.White, .45f)); line("M40 36L42 82M60 36L58 82", GoldDeep, 3f)
            solid("M18 36C26 18 40 18 50 16C60 18 74 18 82 36Z", Color(0xFFFFF0A0), GoldDeep, GoldEdge, 2.2f); solid("M22 82L78 82L84 95L16 95Z", Color(0xFFFFE27A), GoldDeep, GoldEdge, 2.2f); shine(33f, 52f, 5f, 18f, .8f, 6f)
        }
        CastleGems.CRATE -> {
            drawRoundRect(Color(0xFF4A2A12), Offset(3f, 6f), Size(94f, 92f), CornerRadius(9f)); drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFE9B673), Color(0xFFB97B3C)), 3f, 92f), Offset(3f, 2f), Size(94f, 90f), CornerRadius(9f)); for (x in listOf(27f, 50f, 73f)) line("M$x 8L$x 88", Color(0x77512C10), 2.6f); line("M16 14L16 84M38 12L39 86M62 12L61 86M85 14L84 84", Color(0x33512C10), 1.5f)
            solid("M14 10L24 10L88 78L88 86L78 86L14 20Z", Color(0xFFF6CB8C), Color(0xFFA96A2E), Color(0xFF6B3E18), 1.8f)
            for (y in listOf(4f, 76f)) { drawRoundRect(Color(0xFF6B3E18), Offset(4f, y + 1.6f), Size(92f, 15f), CornerRadius(5f)); drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFF8D49A), Color(0xFFC48744)), y, y + 14f), Offset(4f, y), Size(92f, 14f), CornerRadius(5f)) }
            for ((x, y) in listOf(12f to 11f, 88f to 11f, 12f to 83f, 88f to 83f)) { drawCircle(Color(0xFF3B3B52), 4f, Offset(x, y)); drawCircle(Color(0xFFC9D0E6), 2f, Offset(x - 1f, y - 1.2f)) }
            if (hp >= 2) { drawRoundRect(Color(0xFF2E3350), Offset(2f, 37f), Size(96f, 19f), CornerRadius(3f)); drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFC6D0EA), Color(0xFF69759F)), 37f, 55f), Offset(2f, 37f), Size(96f, 16f), CornerRadius(3f)); for (x in listOf(14f, 50f, 86f)) { drawCircle(Color(0xFF2E3350), 4f, Offset(x, 45f)); drawCircle(Color.White, 1.8f, Offset(x - 1f, 43.8f)) } }
        }
        else -> { // stone
            solid("M6 22C7 10 18 4 32 5L72 4C88 4 96 14 96 28L95 78C95 92 84 98 68 97L28 98C12 98 4 88 5 74Z", Color(0xFF6C6880), Color(0xFF3B3650)); solid("M6 18C7 8 18 2 32 3L72 2C88 2 96 11 96 24L95 72C95 86 84 92 68 91L28 92C12 92 4 82 5 68Z", Color(0xFFE6E3F0), Color(0xFF918CA8), Color(0xFF4A4562), 2.4f); line("M14 24C16 15 24 11 36 11L64 10", Color(0xAAFFFFFF), 4f)
            for ((x, y, r) in listOf(Triple(26f, 70f, 4f), Triple(76f, 30f, 5f), Triple(70f, 76f, 3f), Triple(30f, 34f, 3f))) drawCircle(Color(0x44504A68), r, Offset(x, y))
            if (hp < 3) line("M62 3L54 24L66 38L52 56", Color(0xFF4A4562), 3.6f); if (hp < 2) line("M52 56L60 72L50 91M54 24L34 34L22 30M52 56L30 62L6 56M66 38L95 42", Color(0xFF4A4562), 3.6f)
        }
    }
}

/** The castle wall round the board, with its battlements, and the dark place the pieces lie in. [u] is one cell. */
internal fun DrawScope.drawCastleWall(u: Float, at: Offset, cols: Int, rows: Int, rim: Float, tooth: Float) {
    val w = cols * u + rim * 2; val h = rows * u + rim * 2; val light = Color(0xFFDCD3EA); val body = Color(0xFFB3A6CC); val deep = Color(0xFF6F6090)
    val n = cols; val step = w / (n - .0f); fun tooth(i: Int, dy: Float, c: Brush) = drawRoundRect(c, at + Offset(i * step + step * .10f, dy - tooth), Size(step * .80f, tooth + rim), CornerRadius(u * .10f))
    for (i in 0 until n) { tooth(i, u * .06f, Brush.verticalGradient(listOf(deep, deep))); tooth(i, 0f, Brush.verticalGradient(listOf(Color(0xFFEDE6F6), body), at.y - tooth, at.y + rim)) }
    drawRoundRect(lerp(deep, Color.Black, .25f), at + Offset(0f, u * .13f), Size(w, h), CornerRadius(u * .24f)); drawRoundRect(Brush.verticalGradient(listOf(light, body, lerp(body, deep, .45f)), at.y, at.y + h), at, Size(w, h), CornerRadius(u * .24f))
    // Joints between the stones.
    val joint = deep.copy(alpha = .50f); val j = (u * .03f).coerceAtLeast(1f); for (i in 1 until cols) { val x = at.x + i * step; for (y in listOf(at.y, at.y + h - rim)) drawLine(joint, Offset(x + (if (y == at.y) 0f else step * .4f), y + rim * .12f), Offset(x + (if (y == at.y) 0f else step * .4f), y + rim * .88f), j) }
    for (i in 1 until rows) { val y = at.y + i * h / rows; for (x in listOf(at.x, at.x + w - rim)) drawLine(joint, Offset(x + rim * .1f, y), Offset(x + rim * .9f, y), j) }
    drawRoundRect(Color.White.copy(alpha = .55f), at + Offset(j, j), Size(w - 2 * j, h - 2 * j), CornerRadius(u * .23f), style = Stroke(j * 1.2f))
    val o = at + Offset(rim, rim) - Offset(u * .06f, u * .06f); val a = Size(cols * u + u * .12f, rows * u + u * .12f)
    drawRoundRect(Color.White.copy(alpha = .5f), o + Offset(0f, u * .04f), a, CornerRadius(u * .20f)); drawRoundRect(Color(0xFF2A2147), o, a, CornerRadius(u * .20f)); drawRoundRect(Brush.verticalGradient(listOf(Color(0xAA0B0620), Color.Transparent), o.y, o.y + u * .55f), o, Size(a.width, u * .6f), CornerRadius(u * .20f))
}

// ==================== THE ROOM ====================

internal val CastleRepairs = listOf("the floor", "the walls", "the window", "the fireplace", "the carpet", "the curtains", "the throne", "the banners", "the bookshelf", "the chandelier", "the portrait", "a friend for the king")
private class CastleHall(val name: String, val wall: Color, val panel: Color, val cloth: Color, val clothDeep: Color, val tileA: Color, val tileB: Color)
private val Halls = listOf(
    CastleHall("Great hall", Color(0xFFF2DFC0), Color(0xFFB5794A), Color(0xFFDA3B4C), Color(0xFF8E1630), Color(0xFFF3E4CC), Color(0xFFCB9F72)),
    CastleHall("Garden hall", Color(0xFFDCEBCB), Color(0xFF7E9A62), Color(0xFF35A063), Color(0xFF12603A), Color(0xFFF1F2DF), Color(0xFF9DBB8B)),
    CastleHall("Sea hall", Color(0xFFD3E8F4), Color(0xFF5F8DB5), Color(0xFF2F7FD6), Color(0xFF154583), Color(0xFFEFF6FA), Color(0xFF93B9D6)),
    CastleHall("Rose hall", Color(0xFFF6DDE8), Color(0xFFA9708F), Color(0xFFB455C9), Color(0xFF662083), Color(0xFFFBEFF5), Color(0xFFD6A5C2))
)
internal fun castleRoomName(room: Int) = Halls[room % Halls.size].name

/**
 * The room on a 400 × 300 sheet. A taller canvas shows more ceiling above and more floor below, never less of the room. [done] repairs are finished; the last of them grows in with [fresh] 0..1.
 * [t] in seconds moves the fire, the candles and the cat's tail.
 */
internal fun DrawScope.drawCastleRoom(room: Int, done: Int, fresh: Float = 1f, t: Float = 0f) {
    val hall = Halls[room % Halls.size]; val k = size.width / 400f; val extra = size.height / k - 300f; val up = (extra * .36f).coerceAtLeast(0f); val down = 300f + (extra - up).coerceAtLeast(0f)
    fun has(i: Int) = i < done
    /** Draws a repair; the newest one pops up from its foot. */
    fun DrawScope.put(i: Int, x: Float, y: Float, paint: DrawScope.() -> Unit) { if (!has(i)) return; val f = if (i == done - 1) fresh else 1f; if (f >= 1f) paint() else if (f > .01f) { val b = f + .22f * sin(f * PI.toFloat()); scale(b, b, Offset(x, y)) { paint() } } }
    fun fade(i: Int) = if (!has(i)) 0f else if (i == done - 1) fresh.coerceIn(0f, 1f) else 1f
    clipRect { withTransform({ translate(0f, if (extra < 0f) extra * k * .35f else up * k); scale(k, k, Offset.Zero) }) {
        // Bare old wall: stones, cracks, cobwebs.
        drawRect(Brush.verticalGradient(listOf(Color(0xFF8E889C), Color(0xFF6C6680)), -up, 206f), Offset(0f, -up), Size(400f, 206f + up))
        for (r in -(up / 26f).toInt() - 1..7) for (c in -1..8) { val x = c * 52f + if (r % 2 == 0) 0f else 26f; drawRoundRect(Color.White.copy(alpha = if ((r * 5 + c * 3).mod(4) == 0) .10f else .04f), Offset(x + 1.5f, r * 26f + 1.5f), Size(49f, 23f), CornerRadius(4f)); drawRoundRect(Color(0x33201838), Offset(x + 1.5f, r * 26f + 1.5f), Size(49f, 23f), CornerRadius(4f), style = Stroke(1.2f)) }
        if (!has(1)) { line("M60 0L74 34L62 60L80 92M330 206L318 170L332 150M250 0L242 22L254 40", Color(0x88302848), 3f); line("M0 46C24 40 40 24 46 0M0 28C14 26 24 16 28 0M0 0L40 36M400 52C372 44 358 28 354 0M400 30C386 28 376 16 374 0M400 0L362 38", Color(0x77E8E4F4), 1.4f) }
        // Painted wall with wooden panels.
        val wall = fade(1); if (wall > 0f) clipRect(0f, 0f, 400f * wall, 206f) {
            drawRect(Brush.verticalGradient(listOf(hall.wall, lerp(hall.wall, hall.panel, .22f)), 0f, 150f), Offset.Zero, Size(400f, 206f)); for (r in 0..4) for (c in 0..13) sheet(Offset(c * 31f + if (r % 2 == 0) 8f else 23.5f, 22f + r * 27f), 15f) { flat("M50 4C62 24 80 38 96 50C80 62 62 76 50 96C38 76 20 62 4 50C20 38 38 24 50 4Z", hall.panel.copy(alpha = .16f)) }
            drawRect(Brush.verticalGradient(listOf(lerp(hall.panel, Color.White, .20f), hall.panel), 150f, 206f), Offset(0f, 150f), Size(400f, 56f)); for (c in 0..7) { drawRoundRect(lerp(hall.panel, Color.Black, .25f), Offset(c * 50f + 6f, 160f), Size(38f, 36f), CornerRadius(3f), style = Stroke(2.4f)); drawRoundRect(Color.White.copy(alpha = .22f), Offset(c * 50f + 8f, 162f), Size(38f, 36f), CornerRadius(3f), style = Stroke(1.4f)) }
            drawRect(lerp(hall.panel, Color.White, .42f), Offset(0f, 147f), Size(400f, 6f)); drawRect(lerp(hall.panel, Color.Black, .25f), Offset(0f, 153f), Size(400f, 2f)); drawRect(Brush.verticalGradient(listOf(Gold, GoldDeep), 0f, 8f), Offset.Zero, Size(400f, 8f))
        }
        // The ceiling: wooden beams running away from you.
        if (up > 2f && wall > 0f) clipRect(0f, -up, 400f * wall, 0f) { drawRect(Brush.verticalGradient(listOf(lerp(hall.panel, Color.Black, .12f), lerp(hall.panel, Color.Black, .48f)), -up, 0f), Offset(0f, -up), Size(400f, up)); for (i in -7..7) { val p = Path().apply { moveTo(200f + i * 31f - 4f, 0f); lineTo(200f + i * 31f + 4f, 0f); lineTo(200f + i * (31f + up * .30f) + 8f, -up); lineTo(200f + i * (31f + up * .30f) - 8f, -up); close() }; drawPath(p, Brush.verticalGradient(listOf(lerp(hall.panel, Color.White, .28f), lerp(hall.panel, Color.Black, .15f)), -up, 0f)) }
            var y = -9f; while (y > -up) { drawRect(lerp(hall.panel, Color.Black, .30f), Offset(0f, y), Size(400f, 2f - y * .05f)); drawRect(lerp(hall.panel, Color.White, .20f).copy(alpha = .6f), Offset(0f, y), Size(400f, 1.2f)); y = y * 1.9f - 8f } }
        // Window: boards first, later a tall arch with coloured glass and a view.
        val arch = "M152 132L152 70C152 40 176 20 200 14C224 20 248 40 248 70L248 132Z"
        if (!has(2)) { solid("M144 138L144 70C144 36 172 14 200 6C228 14 256 36 256 70L256 138Z", Color(0xFF8A849A), Color(0xFF575069)); flat(arch, Color(0xFF241C3C)); for ((y, a) in listOf(44f to -7f, 74f to 5f, 106f to -4f)) rotate(a, Offset(200f, y)) { drawRoundRect(Color(0xFF3F2614), Offset(146f, y - 6f), Size(108f, 16f), CornerRadius(2f)); drawRoundRect(Color(0xFF9A6A40), Offset(146f, y - 8f), Size(108f, 15f), CornerRadius(2f)); drawCircle(Color(0xFF3F2614), 2f, Offset(152f, y)); drawCircle(Color(0xFF3F2614), 2f, Offset(248f, y)) } }
        put(2, 200f, 132f) {
            solid("M142 140L142 70C142 34 172 10 200 3C228 10 258 34 258 70L258 140Z", Color(0xFFFFF2C4), GoldDeep, GoldEdge, 2f); val p = MatchInk.path(arch); drawPath(p, Brush.verticalGradient(listOf(Color(0xFF7CCBF5), Color(0xFFD8F2FB), Color(0xFFFFF0CE)), 14f, 132f))
            clipPath(p) { drawCircle(Color(0xFFFFF3B8), 11f, Offset(226f, 50f)); solid("M140 112C164 92 186 104 204 110C222 96 244 98 262 112L262 140L140 140Z", Color(0xFFA9DE92), Color(0xFF53A468)); solid("M166 112L166 92L171 92L171 88L176 88L176 92L181 92L181 112Z", Color(0xFFF4ECF8), Color(0xFFA99CC4)); flat("M165 92L173.5 78L182 92Z", Color(0xFFE9606A))
                for ((x, y, c) in listOf(Triple(168f, 42f, Color(0xFFFF6E7F)), Triple(200f, 26f, Color(0xFFFFD463)), Triple(232f, 42f, Color(0xFF6EA8FF)), Triple(184f, 34f, Color(0xFF7FDB8E)), Triple(216f, 34f, Color(0xFFC08BF5)))) drawCircle(c.copy(alpha = .75f), 12f, Offset(x, y)) }
            line("M200 14L200 132M152 84L248 84M176 26L176 132M224 26L224 132M152 62C170 52 230 52 248 62", GoldEdge, 2.6f); drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFF4D4), Color(0xFFC79A5E)), 132f, 142f), Offset(136f, 132f), Size(128f, 10f), CornerRadius(4f))
        }
        put(5, 200f, 10f) { for (d in listOf(-1f, 1f)) { fun x(v: Float) = 200 + d * v
            solid("M${x(70f)} 12L${x(34f)} 12C${x(38f)} 46 ${x(54f)} 70 ${x(50f)} 92C${x(48f)} 112 ${x(44f)} 128 ${x(50f)} 146L${x(76f)} 146Z", lerp(hall.cloth, Color.White, .28f), hall.clothDeep, hall.clothDeep, 1.6f); line("M${x(66f)} 16C${x(62f)} 60 ${x(66f)} 100 ${x(64f)} 144M${x(52f)} 16C${x(56f)} 52 ${x(60f)} 80 ${x(57f)} 144M${x(42f)} 16C${x(46f)} 44 ${x(52f)} 66 ${x(54f)} 88", hall.clothDeep.copy(alpha = .55f), 2f); drawRoundRect(Gold, Offset(x(62f) - 13f, 89f), Size(26f, 6f), CornerRadius(3f)) }
            solid("M122 10C140 34 158 30 170 12C182 34 218 34 230 12C242 30 260 34 278 10Z", lerp(hall.cloth, Color.White, .22f), hall.clothDeep, hall.clothDeep, 1.6f); drawRoundRect(GoldEdge, Offset(116f, 5f), Size(168f, 8f), CornerRadius(4f)); drawRoundRect(Gold, Offset(116f, 4f), Size(168f, 6.4f), CornerRadius(3f)); drawCircle(Gold, 6f, Offset(115f, 8f)); drawCircle(Gold, 6f, Offset(285f, 8f)) }
        put(7, 100f, 10f) { for (x in listOf(112f, 292f)) { val w = 24f; solid("M${x - 14} 24L${x + 10 + w / 2} 24L${x + 10 + w / 2} 88L${x - 2 + 2} 104L${x - 14} 88Z".let { "M${x - 16} 24L${x + 16} 24L${x + 16} 86L$x 104L${x - 16} 86Z" }, lerp(hall.cloth, Color.White, .20f), hall.clothDeep, GoldEdge, 2f); line("M${x - 12} 28L${x - 12} 84L$x 98L${x + 12} 84L${x + 12} 28", Gold, 1.8f); sheet(Offset(x, 56f), 24f) { solid("M8 26L28 45L50 9L72 45L92 26L85 80C64 88 36 88 15 80Z", Color(0xFFFFF3A8), Color(0xFFF2A516), GoldEdge, 3f) }; drawRoundRect(Gold, Offset(x - 20f, 20f), Size(40f, 5f), CornerRadius(2.5f)) } }
        // Floor: rough planks, later chequered tiles running towards you.
        drawRect(Brush.verticalGradient(listOf(Color(0xFF4F4258), Color(0xFF6E5E72)), 206f, down), Offset(0f, 206f), Size(400f, down - 206f)); for (i in -6..6) drawLine(Color(0x66281C36), Offset(200f + i * 34f, 206f), Offset(200f + i * (34f + 40f * (down - 206f) / 94f), down), 2f); if (!has(0)) { flat("M88 250C100 242 128 244 132 252C126 262 96 262 88 250Z", Color(0xFF2A1F38)); flat("M286 276C300 268 330 272 332 280C322 290 292 288 286 276Z", Color(0xFF2A1F38)); for ((x, y, s) in listOf(Triple(40f, 262f, 22f), Triple(62f, 270f, 16f), Triple(350f, 240f, 20f), Triple(332f, 248f, 13f))) sheet(Offset(x, y), s) { solid("M10 70L24 24L64 10L92 44L84 88L30 92Z", Color(0xFFB4AEC4), Color(0xFF5E5772)) } }
        val floor = fade(0); if (floor > 0f) clipRect(200f - 200f * floor, 206f, 200f + 200f * floor, down) { val ys = listOf(206f, 216f, 229f, 246f, 269f, 300f, 341f, 394f, 462f); for (r in 0 until 8) for (i in -8..7) { val a = (ys[r] - 206f) / 94f; val b = (ys[r + 1] - 206f) / 94f; fun x(n: Int, v: Float) = 200f + n * (34f + 42f * v)
            val p = Path().apply { moveTo(x(i, a), ys[r]); lineTo(x(i + 1, a), ys[r]); lineTo(x(i + 1, b), ys[r + 1]); lineTo(x(i, b), ys[r + 1]); close() }; drawPath(p, if ((r + i) % 2 == 0) hall.tileA else hall.tileB); drawPath(p, Color(0x22301020), style = Stroke(1f)) }
            drawRect(Brush.verticalGradient(listOf(Color(0x55301830), Color.Transparent), 206f, 232f), Offset(0f, 206f), Size(400f, 26f)) }
        if (has(2)) { flat("M168 206L232 206L313 462L74 462Z", Color(0xFFFFF3B8).copy(alpha = .16f * fade(2))) }
        put(4, 200f, 206f) { val far = down - 206f + 4f; val out = far * 54f / 94f; solid(Path().apply { moveTo(172f, 206f); lineTo(228f, 206f); lineTo(228f + out, 206f + far); lineTo(172f - out, 206f + far); close() }, lerp(hall.cloth, Color.White, .12f), hall.clothDeep); for (d in listOf(-1f, 1f)) drawLine(Gold, Offset(200f + d * 23f, 207f), Offset(200f + d * (23f + far * .50f), 206f + far), 4f); for (i in 0..((down - 216f) / 22f).toInt()) { val y = 216f + i * 22f; sheet(Offset(200f, y), 13f + i * 4f) { flat("M50 10L90 50L50 90L10 50Z", Gold.copy(alpha = .55f)) } } }
        // Fireplace on the right: a cold black hole until it is mended.
        solid("M300 206L300 138L392 138L392 206Z", Color(0xFF7B748C), Color(0xFF4C455E)); flat("M316 206L316 172C316 152 376 152 376 172L376 206Z", Color(0xFF1C1428))
        put(3, 346f, 206f) { solid("M296 206L296 136L396 136L396 206Z", Color(0xFFFFF7EA), Color(0xFFCDBBA6), Color(0xFF8A7458), 1.6f); drawRoundRect(Color(0xFF8A7458), Offset(288f, 129f), Size(116f, 12f), CornerRadius(4f)); drawRoundRect(Brush.verticalGradient(listOf(Color.White, Color(0xFFDDCBB2)), 126f, 137f), Offset(288f, 126f), Size(116f, 11f), CornerRadius(4f)); flat("M314 206L314 172C314 150 378 150 378 172L378 206Z", Color(0xFF2A1420)); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xCCFF9A3D), Color.Transparent), Offset(346f, 192f), 46f), 46f, Offset(346f, 192f)); for (i in 0..2) { drawRoundRect(Color(0xFF5A3018), Offset(326f + i * 5f, 197f - i % 2 * 4f), Size(32f, 7f), CornerRadius(3.5f)) }
            for (i in 0..3) { val f = 1f + .16f * sin(t * (7f + i * 1.7f) + i * 2f); val x = 330f + i * 10.5f; val h = (if (i == 1 || i == 2) 34f else 24f) * f; solid("M$x 200C${x - 9} ${200 - h * .45f} ${x - 3} ${200 - h * .6f} $x ${200 - h}C${x + 3} ${200 - h * .6f} ${x + 9} ${200 - h * .45f} $x 200Z".let { it }.let { androidx.compose.ui.graphics.vector.PathParser().parsePathString(it).toPath() }, Color(0xFFFFF29A), Color(0xFFFF7A1F)) } }
        put(10, 346f, 126f) { drawRoundRect(GoldEdge, Offset(318f, 58f), Size(56f, 62f), CornerRadius(5f)); drawRoundRect(Brush.linearGradient(listOf(Color(0xFFFFF0A0), GoldDeep), Offset(318f, 58f), Offset(374f, 120f)), Offset(319f, 58f), Size(54f, 60f), CornerRadius(5f)); drawRect(Brush.verticalGradient(listOf(Color(0xFF4E7F86), Color(0xFF244B57)), 64f, 112f), Offset(325f, 64f), Size(42f, 48f)); clipRect(325f, 64f, 367f, 112f) { solid("M326 114C328 98 338 94 346 94C354 94 364 98 366 114Z", lerp(hall.cloth, Color.White, .2f), hall.clothDeep); castleCat(Offset(346f, 86f), 13f, 0f) ; sheet(Offset(346f, 70f), 18f) { solid("M8 26L28 45L50 9L72 45L92 26L85 80C64 88 36 88 15 80Z", Color(0xFFFFF3A8), Color(0xFFF2A516), GoldEdge, 4f) } } }
        put(8, 40f, 206f) { drawRoundRect(Color(0xFF3F2112), Offset(4f, 44f), Size(82f, 164f), CornerRadius(4f)); drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFB77A48), Color(0xFF7C4824)), 4f, 86f), Offset(4f, 42f), Size(82f, 163f), CornerRadius(4f)); for (r in 0..3) { val y = 52f + r * 37f; drawRect(Color(0xFF3F2112), Offset(11f, y), Size(68f, 31f)); var x = 13f; var i = 0; while (x < 74f) { val w = 5f + (i * 7 + r * 3) % 5; val h = 20f + (i * 5 + r * 11) % 8; if (!(r == 1 && i in 4..5) && !(r == 2 && i in 1..2)) { val c = listOf(Color(0xFFD9485A), Color(0xFF3F7FD0), Color(0xFF3FA968), Color(0xFFE5A93B), Color(0xFF8F5BC8), Color(0xFFE8DCC4))[(i * 5 + r * 2) % 6]; drawRoundRect(Brush.horizontalGradient(listOf(lerp(c, Color.White, .25f), lerp(c, Color.Black, .25f)), x, x + w), Offset(x, y + 30f - h), Size(w, h), CornerRadius(1f)); drawRect(Gold.copy(alpha = .8f), Offset(x, y + 34f - h), Size(w, 1.6f)) }; x += w + .8f; i++ } }
            drawCircle(Color(0xFF4AA3D8), 8f, Offset(26f, 148f)); line("M19 152C24 144 29 152 33 146", Color(0xFF7BD08A), 2.6f); drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFE2A66C), Color(0xFF8E5730)), 38f, 48f), Offset(0f, 38f), Size(90f, 9f), CornerRadius(3f)) }
        put(9, 200f, 0f) { drawLine(GoldEdge, Offset(200f, -up), Offset(200f, 32f), 3f); for (x in listOf(-44f, -15f, 15f, 44f)) { drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0x77FFE9A0), Color.Transparent), Offset(200f + x, 36f), 24f), 24f, Offset(200f + x, 36f)) }; line("M156 46C164 64 190 62 200 50C210 62 236 64 244 46M185 46C188 56 196 58 200 50C204 58 212 56 215 46", GoldEdge, 5f); line("M156 46C164 64 190 62 200 50C210 62 236 64 244 46M185 46C188 56 196 58 200 50C204 58 212 56 215 46", Gold, 2.8f); drawCircle(Gold, 7f, Offset(200f, 36f)); solid("M200 58L205 66L200 76L195 66Z", Color.White, Color(0xFF8AD0F0))
            for ((i, x) in listOf(-44f, -15f, 15f, 44f).withIndex()) { drawRoundRect(Color(0xFFFFF8E8), Offset(197f + x, 35f), Size(6f, 12f), CornerRadius(1.5f)); val f = 1f + .15f * sin(t * 8f + i * 1.9f); drawOval(Brush.verticalGradient(listOf(Color(0xFFFFF6C0), Color(0xFFFF9A2E)), 24f, 36f), Offset(197.4f + x, 35f - 10f * f), Size(5.2f, 10f * f)) } }
        // The throne stands where the carpet begins.
        put(6, 200f, 226f) { drawOval(Color(0x44200A28), Offset(160f, 216f), Size(80f, 14f)); solid("M170 224L170 132C170 112 186 106 200 98C214 106 230 112 230 132L230 224Z", Color(0xFFFFF0A0), GoldDeep, GoldEdge, 2f); solid("M177 196L177 136C177 121 190 116 200 110C210 116 223 121 223 136L223 196Z", lerp(hall.cloth, Color.White, .3f), hall.clothDeep, GoldEdge, 1.6f); for ((x, y) in listOf(190f to 138f, 210f to 138f, 200f to 152f, 190f to 166f, 210f to 166f)) drawCircle(Gold, 2.2f, Offset(x, y)); drawCircle(GoldEdge, 8f, Offset(200f, 98f)); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, Color(0xFFFF6E86), Color(0xFFC01238)), Offset(198f, 96f), 8f), 6.4f, Offset(200f, 98f))
            solid("M170 190L230 190L234 206L166 206Z", lerp(hall.cloth, Color.White, .4f), hall.cloth, GoldEdge, 1.6f); for (x in listOf(160f, 228f)) { solid("M$x 178C$x 168 ${x + 12} 168 ${x + 12} 178L${x + 12} 226L$x 226Z", Color(0xFFFFF0A0), GoldDeep, GoldEdge, 1.8f); drawCircle(Gold, 7f, Offset(x + 6f, 174f)); drawCircle(GoldEdge, 7f, Offset(x + 6f, 174f), style = Stroke(1.6f)) }; solid("M172 206L228 206L228 222L172 222Z", Color(0xFFFFE27A), GoldDeep, GoldEdge, 1.6f) }
        put(11, 284f, 268f) { drawOval(Color(0x44200A28), Offset(248f, 262f), Size(76f, 16f)); solid("M246 262C246 248 322 248 322 262C322 276 246 276 246 262Z", lerp(hall.cloth, Color.White, .35f), hall.clothDeep, hall.clothDeep, 1.6f); line("M250 262C262 268 306 268 318 262", Gold, 2.4f); val wag = sin(t * 1.8f) * 7f; val tail = Path().apply { moveTo(304f, 254f); cubicTo(324f, 252f, 326f + wag, 238f, 318f + wag, 226f) }; drawPath(tail, Color(0xFF8A4A1C), style = Stroke(9f, cap = androidx.compose.ui.graphics.StrokeCap.Round)); drawPath(tail, Color(0xFFF2A14E), style = Stroke(6.4f, cap = androidx.compose.ui.graphics.StrokeCap.Round))
            solid("M262 260C258 236 272 222 286 222C302 222 314 238 308 260Z", Color(0xFFFFC27A), Color(0xFFE08A34), Color(0xFF8A4A1C), 1.8f); drawOval(Color(0xFFFFF1DC), Offset(274f, 234f), Size(20f, 24f)); castleCat(Offset(284f, 214f), 17f, if (t % 4f > 3.8f) 1f else 0f) }
        // Evening dust while much is still broken, warm light at the end.
        val warm = done / 12f; drawRect(Color(0xFF1C1238).copy(alpha = .20f * (1f - warm)), Offset(0f, -up), Size(400f, down + up)); drawRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFE2A0).copy(alpha = .20f * warm), Color.Transparent), Offset(200f, 90f), 260f), Offset(0f, -up), Size(400f, down + up), blendMode = BlendMode.Plus)
    } }
}

/** The king's cat, face on. */
private fun DrawScope.castleCat(c: Offset, r: Float, blink: Float) = sheet(c, r * 2.5f) {
    solid("M14 48L16 8L42 26Z", Color(0xFFFFC27A), Color(0xFFE08A34), Color(0xFF8A4A1C), 4f); solid("M86 48L84 8L58 26Z", Color(0xFFFFC27A), Color(0xFFE08A34), Color(0xFF8A4A1C), 4f); flat("M21 34L22 18L33 26Z", Color(0xFFFFB6B0)); flat("M79 34L78 18L67 26Z", Color(0xFFFFB6B0))
    solid("M50 22C78 22 92 38 90 58C88 80 70 90 50 90C30 90 12 80 10 58C8 38 22 22 50 22Z", Color(0xFFFFCB8A), Color(0xFFEB9A45), Color(0xFF8A4A1C), 4f); line("M50 24L50 38M39 26L41 37M61 26L59 37", Color(0xFFB8651F), 5f); drawOval(Color(0xFFFFF4E2), Offset(30f, 60f), Size(40f, 26f))
    if (blink > .5f) line("M26 56C30 60 36 60 40 56M60 56C64 60 70 60 74 56", Color(0xFF3A2012), 4f) else for (x in listOf(33f, 67f)) { drawOval(Color(0xFF3A2012), Offset(x - 6.5f, 47f), Size(13f, 16f)); drawCircle(Color.White, 3.2f, Offset(x - 2f, 51.5f)) }
    flat("M44 66L56 66L50 73Z", Color(0xFFE0606E)); line("M50 73C50 80 40 81 38 76M50 73C50 80 60 81 62 76", Color(0xFF6B3A1C), 3f); line("M4 62L22 66M4 74L22 72M96 62L78 66M96 74L78 72", Color(0xCCFFFFFF), 2.4f)
}

