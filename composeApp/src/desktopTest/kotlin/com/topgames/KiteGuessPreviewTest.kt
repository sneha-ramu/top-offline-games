package com.topgames

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.rememberTextMeasurer
import com.topgames.ui.games.KiteGuessCover
import com.topgames.ui.games.KiteGuessGuide
import kotlin.test.Test
import kotlin.test.assertEquals

class KiteGuessPreviewTest {
    // Run on a cold process too. No WordTestFiles.load or game setup here.
    @OptIn(ExperimentalComposeUiApi::class)
    @Test fun coverAndGuideRenderWithoutLoadingTheWordFile() {
        var draws = 0
        val scene = ImageComposeScene(320, 320) {
            val measurer = rememberTextMeasurer()
            Canvas(Modifier.fillMaxSize()) {
                KiteGuessCover(measurer)
                for (page in KiteGuessGuide) page.draw(this, 1.7f, measurer)
                draws++
            }
        }
        try {
            scene.render(0L).close()
            assertEquals(1, draws)
        } finally {
            scene.close()
        }
    }
}
