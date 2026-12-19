package com.topgames

import androidx.compose.ui.geometry.Size
import com.topgames.core.games.BeachVolleyRally
import com.topgames.ui.games.CameraMan
import com.topgames.ui.games.SportCamera
import com.topgames.core.games.V3
import com.topgames.ui.games.fitBeachCourt
import kotlin.test.Test
import kotlin.test.assertTrue

class BeachCourtCameraTest {
    @Test fun allPlayersAndBothServersStayVisible() {
        for (size in listOf(Size(320f, 565f), Size(410f, 530f), Size(700f, 370f))) {
            for (two in listOf(false, true)) {
                val camera = SportCamera()
                val man = CameraMan(V3.Zero, V3.Zero, 1f)
                for (i in 0..3) {
                    val rally = BeachVolleyRally(i % 2, i / 2, 20, floatArrayOf(.8f, .8f), booleanArrayOf(false, false))
                    var depth = if (rally.serverMan.idx == 0) 1.1f else -1f
                    for (frame in 0 until 360) {
                        fitBeachCourt(camera, man, size, rally, depth, two, .016f, i == 0 && frame == 0)
                        fun visible(p: V3) {
                            val at = camera.at(p)
                            assertTrue(at.x in 0f..size.width && at.y in 0f..size.height, "Point $p at $at outside $size")
                        }
                        visible(V3(rally.bx, rally.by, depth))
                        for (player in rally.men) {
                            val z = if (player.idx == 0) 1.1f else -1f
                            visible(V3(player.x, player.y, z))
                            visible(V3(player.x, player.y + 1.85f, z))
                        }
                        if (rally.winner >= 0) break
                        rally.step(.016f)
                        if (rally.served) depth += ((if (rally.receiver?.idx == 0) 1.1f else -1f) - depth) * .04f
                    }
                }
            }
        }
    }
}
