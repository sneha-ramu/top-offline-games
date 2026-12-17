package com.topgames.ui.games

/** Game id -> game, for short brain games: riddles, quizzes, memory and quick sums. */
internal val BrainGames: Map<String, Rebuilt> = mapOf(
    "tricky_brain_riddles" to Rebuilt(RiddleGuide, RiddleCover) { g, s, st -> RiddleGame(g, s, st) },
    "world_atlas_trivia" to Rebuilt(AtlasGuide, AtlasCover) { g, s, st -> AtlasGame(g, s, st) },
    "stroop_brain_flash" to Rebuilt(ClashGuide, ClashCover) { g, s, st -> ClashGame(g, s, st) },
    "memory_matrix" to Rebuilt(MemoryGridGuide, MemoryGridCover) { g, s, st -> MemoryGridGame(g, s, st) },
    "echo_lights" to Rebuilt(EchoGuide, EchoCover) { g, s, st -> EchoGame(g, s, st) },
    "number_grid_sprint" to Rebuilt(HuntGuide, HuntCover) { g, s, st -> HuntGame(g, s, st) },
    "mental_math_sprint" to Rebuilt(MathSprintGuide, MathSprintCover) { g, s, st -> MathSprintGame(g, s, st) },
    "flag_atlas_quiz" to Rebuilt(FlagAtlasGuide, FlagAtlasCover) { g, s, st -> FlagAtlasGame(g, s, st) },
    "emoji_riddle_quiz" to Rebuilt(PicRiddleGuide, PicRiddleCover) { g, s, st -> PicRiddleGame(g, s, st) },
)
