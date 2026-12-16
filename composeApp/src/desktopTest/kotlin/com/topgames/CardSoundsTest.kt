package com.topgames

import com.topgames.core.BundledAudioLoader
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class CardSoundsTest {
    /** Real recordings must be present, clean and start at once, or a card is heard after it has landed. */
    @Test
    fun everyCardChipAndDiceRecordingIsReadyToPlay() {
        val files = List(6) { "card_deal_slide_0${it + 1}" } +
            listOf("card_flip_snap", "card_flip_snap_02", "card_flip_snap_03", "card_shuffle_riffle", "chip_stack_clink") +
            List(5) { "chip_stack_clink_0${it + 2}" } + List(4) { "dice_roll_wood_0${it + 1}" }
        files.forEach { name ->
            val pcm = assertNotNull(BundledAudioLoader.loadWavPcm("$name.wav"), "$name is missing")
            val loudest = pcm.maxOf { abs(it.toInt()) }
            assertTrue(loudest in 20_000..26_000, "$name peaks at $loudest")
            val start = pcm.indexOfFirst { abs(it.toInt()) > loudest / 20 } / 44.1
            assertTrue(start < 12, "$name starts after $start ms")
            assertTrue(abs(pcm.last().toInt()) < 400, "$name ends with a click")
        }
    }
}
