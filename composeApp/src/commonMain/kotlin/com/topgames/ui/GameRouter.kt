package com.topgames.ui

import androidx.compose.runtime.Composable
import com.topgames.core.GameId
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState

/**
 * Exhaustive 50-game router. Kotlin compiler enforces every GameId entry (#1–#50)
 * has a real, playable screen implementation.
 */
@Composable
fun RenderGameById(game: GameId, state: TopGamesUiState, store: TopGamesStore) {
    when (game) {
        // Tab 1: Daily Brain Shorts & Viral Hits (1–10)
        GameId.BLOCK_CLEAR -> BlockClear8x8Game(state, store)
        GameId.GEM_CRUSH -> GemCrushMatch3Game(state, store)
        GameId.LIQUID_SORT -> LiquidSortGame(state, store)
        GameId.TILE_2048 -> Tile2048Game(state, store)
        GameId.CROWN_QUEENS -> CrownQueensGame(state, store)
        GameId.SUN_MOON_BINARY -> SunMoonBinaryGame(state, store)
        GameId.PATH_ZIP -> PathZipGame(state, store)
        GameId.MINI_SUDOKU_6X6 -> MiniSudoku6x6Game(state, store)
        GameId.FIVE_LETTER_GUESS -> FiveLetterGuessGame(state, store)
        GameId.WORD_LINKS_4X4 -> WordLinks4x4Game(state, store)

        // Tab 2: Classic Board & Thinking AI Bot (11–22)
        GameId.CHESS_BOT -> ChessBotGame(state, store)
        GameId.CHECKERS_BOT -> CheckersBotGame(state, store)
        GameId.REVERSI_BOT -> ReversiBotGame(state, store)
        GameId.FOUR_IN_ROW_BOT -> FourInRowBotGame(state, store)
        GameId.DOTS_AND_BOXES -> DotsAndBoxesGame(state, store)
        GameId.MANCALA_KALAH -> MancalaKalahGame(state, store)
        GameId.ULTIMATE_TTT -> UltimateTttGame(state, store)
        GameId.LUDO_RACE -> LudoRaceGame(state, store)
        GameId.SNAKES_LADDERS -> SnakesLaddersGame(state, store)
        GameId.NAVAL_GRID -> NavalGridGame(state, store)
        GameId.BACKGAMMON_CLASSIC -> BackgammonClassicGame(state, store)
        GameId.DOMINOES_DRAW -> DominoesDrawGame(state, store)

        // Tab 3: Classic Logic & Grid Puzzles (23–34)
        GameId.SUDOKU_CLASSIC -> ClassicSudoku9x9Game(state, store)
        GameId.NONOGRAM_PICROSS -> NonogramPicrossGame(state, store)
        GameId.MINESWEEPER -> MinesweeperGame(state, store)
        GameId.COLOR_FLOW -> ColorFlowGame(state, store)
        GameId.UNBLOCK_ESCAPE -> UnblockEscapeGame(state, store)
        GameId.KAKURO_SUMS -> KakuroSumsGame(state, store)
        GameId.SLITHERLINK_LOOP -> SlitherlinkLoopGame(state, store)
        GameId.SOKOBAN_CRATES -> SokobanCratesGame(state, store)
        GameId.TANGRAM_FIT -> TangramFitGame(state, store)
        GameId.LIGHTS_OUT -> LightsOutGame(state, store)
        GameId.PIPE_ROTATE -> PipeRotateGame(state, store)
        GameId.SLIDE_15 -> Slide15Game(state, store)

        // Tab 4: Word, Crossword & Cipher Vault (35–41)
        GameId.MINI_CROSSWORD -> MiniCrosswordGame(state, store)
        GameId.WORD_SEARCH -> WordSearchGame(state, store)
        GameId.LETTER_WHEEL -> LetterWheelGame(state, store)
        GameId.SPELLING_HIVE -> SpellingHiveGame(state, store)
        GameId.CRYPTOGRAM_QUOTES -> CryptogramQuotesGame(state, store)
        GameId.WORD_RESCUE -> WordRescueGame(state, store)
        GameId.IMPOSTOR_PARTY -> ImpostorPartyGame(state, store)

        // Tab 5: Cards, Dice & One-Thumb Arcade (42–50)
        GameId.KLONDIKE_SOLITAIRE -> KlondikeSolitaireGame(state, store)
        GameId.SPIDER_SOLITAIRE -> SpiderSolitaireGame(state, store)
        GameId.FREECELL_SOLITAIRE -> FreeCellSolitaireGame(state, store)
        GameId.TRIPEAKS_SOLITAIRE -> TriPeaksSolitaireGame(state, store)
        GameId.MAHJONG_PAIRS -> MahjongPairsGame(state, store)
        GameId.YATZY_DICE -> YatzyDiceGame(state, store)
        GameId.BRICK_BREAKER -> BrickBreakerGame(state, store)
        GameId.CLASSIC_SNAKE -> ClassicSnakeGame(state, store)
        GameId.STACK_TOWER -> StackTowerGame(state, store)
    }
}
