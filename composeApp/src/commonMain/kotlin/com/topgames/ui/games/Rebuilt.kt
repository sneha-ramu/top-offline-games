package com.topgames.ui.games

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.ui.GuidePage

/**
 * One game rebuilt to the new standard: its screen, its picture guide and the picture on its card in the list.
 * Each family of games lists its own in its own file, so work on one family never touches another.
 * How to build one: docs/HOW_TO_BUILD_A_GAME.md
 */
internal class Rebuilt(
    val guide: List<GuidePage>,
    /** Drawn over the game's world. Keep the picture inside the middle `min(width * .86, height * .86)`. */
    val cover: DrawScope.(ink: TextMeasurer) -> Unit,
    val screen: @Composable (game: VaultGame, state: TopGamesUiState, store: TopGamesStore) -> Unit
)

internal val Rebuilts: Map<String, Rebuilt> by lazy {
    MatchGames + LogicGames + BoardGames + WordGames + CardGames + CasinoGames + ArcadeGames + ActionGames + SportGames + CalmGames + BrainGames
}
