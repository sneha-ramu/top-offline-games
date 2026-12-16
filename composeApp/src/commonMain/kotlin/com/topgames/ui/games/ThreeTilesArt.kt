package com.topgames.ui.games

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// The 24 pictures on the tiles, each on a 100 × 100 sheet, and the tile itself.

internal val ThreeTileNames = listOf(
    "strawberry", "cherries", "lemon", "grapes", "watermelon", "pear", "orange", "tulip", "daisy", "lotus", "sunflower", "scallop shell",
    "snail shell", "starfish", "maple leaf", "clover", "fern", "mushroom", "acorn", "butterfly", "blueberries", "cactus", "ladybird", "feather"
)

private val Stem = Color(0xFF4E8B3A); private val LeafPale = Color(0xFFA6DB7C); private val LeafDeep = Color(0xFF2F7F45)
private fun at(a: Float, r: Float, c: Offset = Offset(50f, 50f)) = c + Offset(cos(a * PI.toFloat() / 180f) * r, sin(a * PI.toFloat() / 180f) * r)

internal fun DrawScope.drawThreeMotif(kind: Int, c: Offset, s: Float) = sheet(c, s) {
    when (kind) {
        0 -> { // strawberry
            solid("M50 92C30 84 13 60 15 42C17 25 33 22 50 27C67 22 83 25 85 42C87 60 70 84 50 92Z", Color(0xFFFF8A80), Color(0xFFD01F35), Color(0xFF9C1027))
            for ((x, y) in listOf(31f to 43f, 50f to 41f, 69f to 43f, 24f to 56f, 41f to 56f, 59f to 56f, 76f to 56f, 33f to 69f, 50f to 70f, 67f to 69f, 43f to 81f, 57f to 81f)) drawOval(Color(0xFFFFE58F), Offset(x - 2f, y - 3f), Size(4f, 6.4f))
            solid("M50 31C42 39 30 41 20 35C28 32 31 28 33 22C40 22 45 20 50 13C55 20 60 22 67 22C69 28 72 32 80 35C70 41 58 39 50 31Z", LeafPale, LeafDeep, Color(0xFF226136)); line("M50 16C50 12 52 8 56 6", Stem, 4.5f)
            shine(30f, 48f, 9f, 18f, .55f, 18f)
        }
        1 -> { // cherries
            line("M31 63C33 42 44 22 62 13", Color(0xFF6A8F34), 4.5f); line("M70 66C72 45 69 28 62 13", Color(0xFF6A8F34), 4.5f)
            solid("M62 13C74 3 90 7 96 19C83 27 69 25 62 13Z", LeafPale, LeafDeep, Color(0xFF226136)); line("M66 14C75 12 84 14 91 18", Color(0x88FFFFFF), 1.8f)
            for ((x, y) in listOf(29f to 70f, 71f to 73f)) { solid("M${x} ${y - 17}C${x + 8} ${y - 22} ${x + 22} ${y - 16} ${x + 21} ${y + 1}C${x + 20} ${y + 15} ${x + 10} ${y + 20} ${x} ${y + 20}C${x - 10} ${y + 20} ${x - 20} ${y + 15} ${x - 21} ${y + 1}C${x - 22} ${y - 16} ${x - 8} ${y - 22} ${x} ${y - 17}Z", Color(0xFFFF6B7A), Color(0xFFA30D2C), Color(0xFF780620)); shine(x - 9f, y - 6f, 8f, 14f, .7f, 35f) }
        }
        2 -> { // lemon with a leaf
            solid("M12 60C12 36 33 22 54 24C62 24 68 27 74 31C81 31 88 32 91 36C93 41 90 48 88 54C86 78 66 90 46 88C39 88 33 85 28 81C21 83 13 83 10 78C8 73 12 67 12 60Z", Color(0xFFFFF6A3), Color(0xFFF0B40E), Color(0xFFB98406))
            for ((x, y) in listOf(38f to 70f, 52f to 76f, 64f to 66f, 70f to 50f, 46f to 58f, 58f to 44f)) drawCircle(Color(0x44B98406), 1.8f, Offset(x, y))
            solid("M60 25C60 10 76 2 92 8C90 24 76 32 60 25Z", LeafPale, LeafDeep, Color(0xFF226136)); line("M63 23C71 17 79 12 87 11", Color(0x88FFFFFF), 1.8f); shine(34f, 46f, 12f, 24f, .75f, 48f)
        }
        3 -> { // grapes
            line("M50 24C50 16 54 10 60 7", Color(0xFF7A5A34), 5f); solid("M50 22C38 8 20 10 14 22C24 34 40 34 50 22Z", LeafPale, LeafDeep, Color(0xFF226136)); solid("M50 22C58 12 74 12 82 22C74 32 60 32 50 22Z", LeafPale, LeafDeep, Color(0xFF226136))
            for ((y, xs) in listOf(38f to listOf(23f, 41f, 59f, 77f), 53f to listOf(32f, 50f, 68f), 68f to listOf(41f, 59f), 83f to listOf(50f))) for (x in xs) { drawCircle(Color(0xFF4A1C74), 11.2f, Offset(x, y)); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFD9A8FF), Color(0xFF9447CF), Color(0xFF5E2393)), Offset(x - 4f, y - 4.5f), 15f), 10f, Offset(x, y)); drawCircle(Color.White.copy(alpha = .75f), 2.3f, Offset(x - 3.6f, y - 4.2f)) }
        }
        4 -> { // slice of watermelon
            solid("M6 32C10 66 30 88 50 88C70 88 90 66 94 32Z", Color(0xFF6CCB62), Color(0xFF1C7A3B), Color(0xFF125A2A)); flat("M13 32C17 61 34 80 50 80C66 80 83 61 87 32Z", Color(0xFFF3FBD6)); solid("M17 32C21 58 36 75 50 75C64 75 79 58 83 32Z", Color(0xFFFF8D86), Color(0xFFE5304A))
            for ((x, y, a) in listOf(Triple(33f, 44f, 15f), Triple(50f, 42f, 0f), Triple(67f, 44f, -15f), Triple(41f, 57f, 8f), Triple(59f, 57f, -8f), Triple(50f, 67f, 0f))) rotate(a, Offset(x, y)) { drawOval(Color(0xFF40161C), Offset(x - 2.6f, y - 4.4f), Size(5.2f, 8.8f)); drawCircle(Color.White.copy(alpha = .5f), 1.1f, Offset(x - .8f, y - 2f)) }
            line("M19 33.5L81 33.5", Color(0x99FFD2C8), 2.4f); line("M7 32L93 32", Color(0xFF125A2A), 2.4f)
        }
        5 -> { // pear
            line("M51 22C51 15 54 10 59 7", Color(0xFF7A5A34), 5f); solid("M54 17C60 5 76 4 85 12C79 24 65 26 54 17Z", LeafPale, LeafDeep, Color(0xFF226136))
            solid("M50 20C61 20 66 30 67 41C68 51 83 55 83 71C83 86 68 93 50 93C32 93 17 86 17 71C17 55 32 51 33 41C34 30 39 20 50 20Z", Color(0xFFEBF59A), Color(0xFF8FB526), Color(0xFF64841A)); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0x66FFA04E), Color.Transparent), Offset(66f, 74f), 17f), 17f, Offset(66f, 74f)); shine(38f, 62f, 11f, 24f, .6f, 24f)
            for ((x, y) in listOf(52f to 76f, 60f to 62f, 46f to 84f, 66f to 82f)) drawCircle(Color(0x5564841A), 1.6f, Offset(x, y))
        }
        6 -> { // half an orange
            val m = Offset(50f, 52f); drawCircle(Color(0xFFB65405), 42f, m); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFC25A), Color(0xFFF58A0C)), m, 42f), 40f, m); drawCircle(Color(0xFFFFF3D2), 33.5f, m)
            for (i in 0 until 9) rotate(i * 40f, m) { solid("M50 49C46 41 41 33 40 27C43 21 57 21 60 27C59 33 54 41 50 49Z", Color(0xFFFFD36B), Color(0xFFFF8A10)); drawOval(Color.White.copy(alpha = .55f), Offset(45f, 25f), Size(3.5f, 8f)) }
            shine(26f, 28f, 8f, 20f, .55f, 46f)
        }
        7 -> { // tulip
            line("M50 54C50 70 50 82 49 95", Stem, 6f); solid("M49 90C36 88 23 72 24 54C38 60 48 74 49 90Z", LeafPale, LeafDeep, Color(0xFF226136)); solid("M50 90C62 88 76 74 77 58C63 62 52 74 50 90Z", LeafPale, LeafDeep, Color(0xFF226136))
            solid("M28 18C34 20 39 23 42 28C43 19 46 12 50 6C54 12 57 19 58 28C61 23 66 20 72 18C78 38 72 58 50 60C28 58 22 38 28 18Z", Color(0xFFFFA8C6), Color(0xFFE03A78), Color(0xFFA61C52)); solid("M50 6C60 18 63 40 50 60C37 40 40 18 50 6Z", Color(0xFFFFC7DA), Color(0xFFF0608F), Color(0xFFB82A61), 1.8f); shine(34f, 36f, 6f, 18f, .6f, 8f)
        }
        8 -> { // daisy
            val m = Offset(50f, 50f); for (i in 0 until 12) rotate(i * 30f, m) { solid("M50 42C42 36 40 18 44 10C47 5 53 5 56 10C60 18 58 36 50 42Z", Color.White, Color(0xFFCFE0F4), Color(0xFF8FA9CC), 1.8f) }
            drawCircle(Color(0xFFC07A08), 16.5f, m + Offset(0f, 1.4f)); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFFEE8C), Color(0xFFFFBF1F), Color(0xFFEB960C)), m - Offset(5f, 6f), 24f), 15.5f, m); for (i in 0 until 14) drawCircle(Color(0x88B86F00), 1.3f, at(i * 137.5f, 3.4f * kotlin.math.sqrt(i.toFloat()), m))
        }
        9 -> { // lotus
            solid("M10 74C26 66 74 66 90 74C80 90 20 90 10 74Z", Color(0xFF9FDD9A), Color(0xFF2F8C5D), Color(0xFF1D6641))
            for ((a, l) in listOf(-66f to 1f, 66f to 1f, -38f to .4f, 38f to .4f)) rotate(a, Offset(50f, 74f)) { solid("M50 76C34 62 34 36 50 22C66 36 66 62 50 76Z", Color(0xFFFFE3F1), if (l > .5f) Color(0xFFDE5FA0) else Color(0xFFEF7FB5), Color(0xFFB23A7C), 2f) }
            solid("M50 78C32 62 32 30 50 12C68 30 68 62 50 78Z", Color(0xFFFFF4FA), Color(0xFFF590C1), Color(0xFFB23A7C), 2f); for (x in listOf(43f, 50f, 57f)) drawCircle(Color(0xFFFFCF3E), 3f, Offset(x, if (x == 50f) 68f else 70f))
        }
        10 -> { // sunflower
            val m = Offset(50f, 50f); for (ring in 0..1) for (i in 0 until 14) rotate(i * 360f / 14 + ring * 12.8f, m) { solid("M50 36C43 30 42 ${if (ring == 0) 12 else 18} 50 ${if (ring == 0) 5 else 11}C58 ${if (ring == 0) 12 else 18} 57 30 50 36Z", Color(0xFFFFE55C), if (ring == 0) Color(0xFFF08C0A) else Color(0xFFFFB31A), Color(0xFFB86A00), 1.5f) }
            drawCircle(Color(0xFF3F1F0C), 20f, m); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFA8642C), Color(0xFF643112)), m - Offset(5f, 6f), 24f), 18.4f, m); for (i in 1 until 34) drawCircle(if (i % 2 == 0) Color(0xFFE2A25A) else Color(0xFF3F1F0C), 1.3f, at(i * 137.5f, 2.9f * kotlin.math.sqrt(i.toFloat()), m))
        }
        11 -> { // scallop shell
            solid("M34 84C30 92 40 94 50 90C60 94 70 92 66 84L50 78Z", Color(0xFFFFC7A8), Color(0xFFE0704A), Color(0xFFA64627))
            val p = "M50 86C34 82 10 66 8 44C10 36 16 34 20 36C20 26 28 20 35 24C38 14 46 12 50 18C54 12 62 14 65 24C72 20 80 26 80 36C84 34 90 36 92 44C90 66 66 82 50 86Z"
            solid(p, Color(0xFFFFE6D3), Color(0xFFF0805A), Color(0xFFA64627)); clipPath(MatchInk.path(p)) { for (x in listOf(8f, 22f, 36f, 50f, 64f, 78f, 92f)) line("M50 86C${50 + (x - 50) * .3f} 70 ${50 + (x - 50) * .8f} 50 $x ${if (x == 50f) 16 else if (x in 35f..65f) 22 else 34}", Color(0x88B84E2C), 2.2f); line("M14 56C30 44 70 44 86 56", Color(0x55FFFFFF), 5f); line("M24 68C36 60 64 60 76 68", Color(0x44FFFFFF), 4f) }
        }
        12 -> { // snail shell
            solid("M16 62C10 34 34 12 60 16C84 20 96 44 88 64C84 78 70 88 52 88C42 88 20 90 10 84C10 76 16 72 16 62Z", Color(0xFFFFEFC6), Color(0xFFC98A4E), Color(0xFF80512A))
            line("M86 58C84 74 66 82 50 76C34 70 32 48 46 40C60 33 74 44 70 57C67 66 54 66 52 57C52 52 57 50 60 53", Color(0xFF9A5C2E), 5.5f); line("M84 56C82 71 66 78 51 73C37 67 36 50 47 43C58 37 70 45 67 56", Color(0x66FFF6DC), 2f)
            for ((x, y) in listOf(28f to 34f, 42f to 24f, 58f to 22f, 74f to 29f, 22f to 50f)) drawCircle(Color(0x88A5623A), 3.2f, Offset(x, y)); shine(34f, 34f, 8f, 20f, .55f, 48f)
        }
        13 -> { // starfish
            val p = "M50 7C57 7 60 24 64 33C73 35 92 34 94 41C96 48 80 56 74 64C76 74 83 90 77 94C70 98 58 84 50 80C42 84 30 98 23 94C17 90 24 74 26 64C20 56 4 48 6 41C8 34 27 35 36 33C40 24 43 7 50 7Z"
            solid(p, Color(0xFFFFC58E), Color(0xFFEE5F2F), Color(0xFFA83A16)); for (i in 0 until 5) for (k in 1..4) drawCircle(Color(0xFFFFE2BE), 3.5f - k * .5f, at(-90f + i * 72f, k * 8.6f, Offset(50f, 53f))); drawCircle(Color(0xFFFFE2BE), 3.8f, Offset(50f, 53f))
        }
        14 -> { // maple leaf
            line("M50 66C50 78 51 86 55 95", Color(0xFF9C4A1C), 4.5f)
            solid("M50 5L58 23L70 16L68 36L84 28L82 40L95 44L82 56L86 64L66 66L62 74L50 70L38 74L34 66L14 64L18 56L5 44L18 40L16 28L32 36L30 16L42 23Z", Color(0xFFFFB45C), Color(0xFFD63A1C), Color(0xFF93230E)); line("M50 70L50 22M50 62L72 40M50 62L28 40M50 66L76 58M50 66L24 58", Color(0x99FFDCA0), 2.2f)
        }
        15 -> { // four-leaf clover
            line("M50 54C52 72 58 84 68 93", Stem, 5f); for (i in 0 until 4) rotate(i * 90f + 45f, Offset(50f, 48f)) { solid("M50 48C38 42 26 28 34 15C40 7 48 10 50 17C52 10 60 7 66 15C74 28 62 42 50 48Z", Color(0xFFA6EB84), Color(0xFF2A9A4B), Color(0xFF176634), 2f); line("M50 45L50 24", Color(0x99E6FFD0), 2.2f) }
        }
        16 -> { // fern
            line("M26 94C36 66 48 38 72 8", Color(0xFF2E7346), 4f)
            for (i in 0 until 7) { val t = .13f + i * .125f; val x = 26f + 46f * t - 5f * sin(t * 3.14f) * .6f; val y = 94f - 86f * t; val l = 31f * (1f - t * .68f); for (k in listOf(-1, 1)) rotate(28f + k * 62f, Offset(x, y)) { solid("M$x ${y + 2}C${x - l * .30f} ${y - l * .3f} ${x - l * .24f} ${y - l * .8f} $x ${y - l}C${x + l * .24f} ${y - l * .8f} ${x + l * .30f} ${y - l * .3f} $x ${y + 2}Z", Color(0xFF9FE3AE), Color(0xFF1F8A63), Color(0xFF125A42), 1.6f) } }
            solid("M72 14C66 8 70 0 76 -1C80 4 79 11 72 14Z", Color(0xFF9FE3AE), Color(0xFF1F8A63), Color(0xFF125A42), 1.6f)
        }
        17 -> { // mushroom
            solid("M38 52C40 66 36 78 34 86C40 94 60 94 66 86C64 78 60 66 62 52Z", Color(0xFFFFFBEC), Color(0xFFDCC49B), Color(0xFF9C7F52)); solid("M6 54C6 26 28 8 50 8C72 8 94 26 94 54C84 62 16 62 6 54Z", Color(0xFFFF8E7A), Color(0xFFCF2A2A), Color(0xFF8E1518)); flat("M24 57.5C36 62 64 62 76 57.5C66 54 34 54 24 57.5Z", Color(0xFFB89468))
            for ((x, y, r) in listOf(Triple(32f, 34f, 8f), Triple(58f, 22f, 7f), Triple(74f, 42f, 8f), Triple(50f, 44f, 5f), Triple(16f, 47f, 4.5f))) { drawCircle(Color(0x33600010), r, Offset(x, y + 1.5f)); drawCircle(Color(0xFFFFF8EA), r, Offset(x, y)) }
        }
        18 -> { // acorn
            solid("M22 44C22 70 36 86 50 94C64 86 78 70 78 44Z", Color(0xFFFFD08A), Color(0xFFB06A22), Color(0xFF74400F)); shine(37f, 62f, 9f, 24f, .6f, 8f); line("M50 20C50 12 53 8 58 5", Color(0xFF6B4220), 6f)
            val cap = "M12 46C8 26 28 15 50 15C72 15 92 26 88 46C78 52 22 52 12 46Z"; solid(cap, Color(0xFFC08A50), Color(0xFF6E4220), Color(0xFF472709)); clipPath(MatchInk.path(cap)) { for (i in 0..8) { line("M${i * 12 - 4} 52L${i * 12 + 22} 12", Color(0x77472709), 2f); line("M${i * 12 + 8} 52L${i * 12 - 18} 12", Color(0x77472709), 2f) } }
        }
        19 -> { // butterfly
            for (k in listOf(1f, -1f)) { fun x(v: Float) = 50 + k * (v - 50)
                solid("M50 50C${x(58f)} 22 ${x(80f)} 8 ${x(93f)} 16C${x(100f)} 30 ${x(88f)} 52 50 54Z", Color(0xFF9FE0FF), Color(0xFF3170DC), Color(0xFF173E93)); solid("M50 54C${x(74f)} 50 ${x(90f)} 62 ${x(84f)} 78C${x(76f)} 92 ${x(58f)} 84 50 60Z", Color(0xFFC3B4FF), Color(0xFF6C4BD8), Color(0xFF3B2596))
                drawCircle(Color(0xFFFFE07A), 5.5f, Offset(x(80f), 28f)); drawCircle(Color.White.copy(alpha = .8f), 3f, Offset(x(68f), 36f)); drawCircle(Color(0xFFFFD0EE), 4.5f, Offset(x(74f), 71f)); line("M50 34C${x(52f)} 24 ${x(57f)} 17 ${x(62f)} 15", Color(0xFF33214F), 2.6f); drawCircle(Color(0xFF33214F), 2.6f, Offset(x(62f), 15f)) }
            solid("M50 32C55 32 56 40 55 52C55 66 53 76 50 82C47 76 45 66 45 52C44 40 45 32 50 32Z", Color(0xFF8A6BB0), Color(0xFF33214F))
        }
        20 -> { // blueberries
            solid("M52 30C58 12 80 8 92 18C86 34 68 40 52 30Z", LeafPale, LeafDeep, Color(0xFF226136)); solid("M48 30C42 14 24 10 12 20C18 36 34 40 48 30Z", LeafPale, LeafDeep, Color(0xFF226136))
            for ((x, y) in listOf(50f to 42f, 30f to 66f, 70f to 66f)) { drawCircle(Color(0xFF1D2F73), 21.5f, Offset(x, y)); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFA9C4FF), Color(0xFF4B6CD2), Color(0xFF2A3F93)), Offset(x - 8f, y - 8f), 30f), 19.8f, Offset(x, y)); val star = (0 until 10).joinToString("", "M", "Z") { i -> val p = at(i * 36f, if (i % 2 == 0) 8.4f else 4.4f, Offset(x + 2f, y + 1f)); (if (i == 0) "" else "L") + "${p.x} ${p.y}" }; flat(star, Color(0xFF1D2F73)); drawCircle(Color(0xFF4F6BC4), 2.6f, Offset(x + 2f, y + 1f)); shine(x - 10f, y - 9f, 6f, 10f, .6f, 40f) }
        }
        21 -> { // cactus in a pot
            solid("M16 34C16 28 28 28 28 34L28 44C28 48 32 48 36 48L36 58C24 58 16 54 16 46Z", Color(0xFFA9E88E), Color(0xFF2F9152), Color(0xFF1B6138)); solid("M84 26C84 20 72 20 72 26L72 36C72 40 68 40 64 40L64 50C76 50 84 46 84 38Z", Color(0xFFA9E88E), Color(0xFF2F9152), Color(0xFF1B6138))
            solid("M34 70L34 24C34 4 66 4 66 24L66 70Z", Color(0xFFB4F09A), Color(0xFF2F9152), Color(0xFF1B6138)); line("M43 18L43 64M50 14L50 64M57 18L57 64", Color(0x66125A33), 2f)
            for (i in 0 until 5) drawCircle(Color(0xFFF2508C), 4.2f, at(-90f + i * 72f, 4.6f, Offset(50f, 9f))); drawCircle(Color(0xFFFFE07A), 2.8f, Offset(50f, 9f)); solid("M26 70L74 70L68 95L32 95Z", Color(0xFFFFB487), Color(0xFFC2572B), Color(0xFF87361A)); drawRoundRect(Color(0xFFE27A49), Offset(22f, 64f), Size(56f, 10f), CornerRadius(4f)); drawRoundRect(Color(0xFF87361A), Offset(22f, 64f), Size(56f, 10f), CornerRadius(4f), style = Stroke(2f))
        }
        22 -> { // ladybird
            for (k in listOf(-1, 1)) { line("M${50 + k * 8} 18C${50 + k * 11} 9 ${50 + k * 18} 6 ${50 + k * 22} 8", Color(0xFF2B1B26), 3f); for (y in listOf(42, 58, 74)) line("M${50 + k * 34} ${y}L${50 + k * 45} ${y + (y - 58) / 3}", Color(0xFF2B1B26), 4f) }
            solid("M28 34C28 12 72 12 72 34Z", Color(0xFF6B5566), Color(0xFF1F1219), Color(0xFF120A0E)); solid("M50 24C76 24 88 42 86 60C84 82 68 94 50 94C32 94 16 82 14 60C12 42 24 24 50 24Z", Color(0xFFFF9A7E), Color(0xFFD42A22), Color(0xFF8A120F)); line("M50 25L50 93", Color(0xFF3A0F10), 3f)
            for ((x, y, r) in listOf(Triple(33f, 44f, 7f), Triple(67f, 44f, 7f), Triple(29f, 65f, 6.5f), Triple(71f, 65f, 6.5f), Triple(41f, 80f, 5.5f), Triple(59f, 80f, 5.5f))) drawCircle(Color(0xFF2B1418), r, Offset(x, y)); drawCircle(Color.White, 3.4f, Offset(41f, 21f)); drawCircle(Color.White, 3.4f, Offset(59f, 21f)); shine(30f, 38f, 7f, 17f, .55f, 42f)
        }
        else -> { // feather
            val p = "M18 92C20 70 24 40 44 22C56 10 74 4 88 8C92 24 86 44 74 58C62 72 40 78 28 78Z"; solid(p, Color(0xFFC9FFF2), Color(0xFF199C9C), Color(0xFF0C5F66)); clipPath(MatchInk.path(p)) { for (i in 0..7) { val t = i / 7f; val x = 26f + 56f * t; val y = 82f - 68f * t; line("M$x ${y}L${x - 24} ${y - 14}M$x ${y}L${x + 12} ${y + 22}", Color(0x66E8FFFA), 2.4f) }; flat("M64 4L92 2L92 34L80 36Z", Color(0x88FF8A5C)) }
            line("M14 97C26 72 48 42 82 14", Color(0xFFFFF6DE), 3.6f); line("M60 60L70 50M36 50L42 34", Color(0xFF0C5F66), 2f)
        }
    }
}

private val TileFace = listOf(Color(0xFFFFFDF4), Color(0xFFFBEFD8), Color(0xFFEFDCBB))
/** How much of a tile's width its side shows below the face. */
internal const val THREE_DEPTH = .15f

/** A thick glazed tile on a wooden back. [c] is the middle of the face, [s] its width. */
internal fun DrawScope.drawThreeTile(c: Offset, s: Float, kind: Int, shadow: Boolean = true, lifted: Boolean = false) {
    val w = s * .955f; val o = c - Offset(w / 2, w / 2); val r = CornerRadius(w * .20f); val area = Size(w, w); val deep = s * THREE_DEPTH
    // A tile nobody lies on throws a longer, darker shadow, so it stands out from the pile.
    if (lifted) { drawRoundRect(Color(0x24301008), o + Offset(s * .085f, deep + s * .105f), area, r); drawRoundRect(Color(0x40301008), o + Offset(s * .055f, deep + s * .070f), area, r); drawRoundRect(Color(0x59301008), o + Offset(s * .020f, deep + s * .034f), area, r) }
    else if (shadow) { drawRoundRect(Color(0x2E2A1020), o + Offset(s * .04f, deep + s * .07f), area, r); drawRoundRect(Color(0x332A1020), o + Offset(s * .015f, deep + s * .03f), area, r) }
    drawRoundRect(Color(0xFF7C4526), o + Offset(0f, deep), area, r)
    drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFDB9A62), Color(0xFFBE7440), Color(0xFF99562C)), o.x, o.x + w), o + Offset(0f, deep * .90f), area, r)
    drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFF3E1C0), Color(0xFFDFC398), Color(0xFFC4A274)), o.x, o.x + w), o + Offset(0f, deep * .48f), area, r)
    drawRoundRect(Brush.linearGradient(TileFace, o, o + Offset(w, w)), o, area, r)
    val i = w * .055f; drawRoundRect(Brush.linearGradient(listOf(Color(0x40B88A50), Color(0x00FFFFFF), Color(0x80FFFFFF)), o, o + Offset(w, w)), o + Offset(i, i), Size(w - 2 * i, w - 2 * i), CornerRadius(w * .15f), style = Stroke(w * .022f))
    drawRoundRect(Brush.linearGradient(listOf(Color.White, Color(0x00FFFFFF), Color(0x55A87842)), o, o + Offset(w, w)), o, area, r, style = Stroke(w * .03f))
    drawThreeMotif(kind, c, w * .80f)
}

/** Tiles that still lie under others: every colour stays itself, only lit more softly and a little warmer. */
internal val ThreeShade = ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
    .86f, 0f, 0f, 0f, 2f,  0f, .785f, 0f, 0f, 1f,  0f, 0f, .70f, 0f, 2f,  0f, 0f, 0f, 1f, 0f
)))
