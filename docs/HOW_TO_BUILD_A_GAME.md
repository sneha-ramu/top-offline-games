# How to build a game here

Every game is rebuilt to one standard: a person who has played the best app of that kind on the Play Store should not
feel a step down. Calm, quick to understand, beautiful, never stuck. Three games show how it is done. Read them first:

| Read this | To learn |
| :-- | :-- |
| `core/BlockClearEngine.kt`, `ui/BlockClearGame.kt`, `desktopTest/BlockClearTest.kt` | the whole pattern: rules, screen, dragging, sparks, guide, tests |
| `core/RouletteEngine.kt`, `ui/RouletteGame.kt` | real materials (wood, brass, cloth), layers that turn without redrawing, sound in step with the picture |
| `ui/GameKit.kt`, `ui/GameControls.kt`, `ui/AppLook.kt`, `ui/GameSession.kt` | the shared parts. Use them, do not write them again |

## Files for one game

- `core/games/<Name>Engine.kt` (package `com.topgames.core.games`): rules only, no Compose. One `@Serializable data class <Name>State`
  holding everything needed to carry on, and an `object` with pure functions. Random numbers come from a seed kept in the state.
- `ui/games/<Name>Game.kt` (package `com.topgames.ui.games`, `import com.topgames.ui.*`): the screen and `internal val <Name>Guide`.
- One line in your family's file `ui/games/<Family>Games.kt`: `"game_id" to Rebuilt(NameGuide, { ink -> /* cover */ }) { g, s, st -> NameGame(g, s, st) }`.
  This replaces the old screen, guide and cover everywhere. Nothing else needs registering.
- `composeApp/src/desktopTest/kotlin/com/topgames/<Name>Test.kt`: rules, a bot that really plays, and `GameScreen` pictures.
- Family-wide parts (playing cards, dice, a keyboard) go in one shared file in the same folders, for example `ui/games/CardKit.kt`. Look
  whether it already exists before making one.
- Make file-level helpers `private`, or start their name with the game's name, so two games never clash.
- Do NOT edit any other existing file. If a shared part has a fault or lacks something, work around it and say so in your report.
- The old screen of each game is named in `ui/GameRouter.kt`. Take its content (word lists, level data, good ideas); do not copy its looks. Leave the old file alone.

## Rules every game follows

1. **Levels and Endless.** Level = `store.statsFor(game).currentLevel` and has a clear goal; `recordVaultWin` moves to the next. Difficulty rises gently
   from very easy; there is no last level. Endless has no goal and no end (or ends only by the player's own mistake) and keeps `updateVaultBestScore`.
   Offer it with `EndlessTool`. Board and card games against the computer: level = strength of the computer, Endless = round after round with a running tally.
   `val endless = !state.dailyModeActive && game.id in state.config.endlessGames`, and wrap the board in `key(endless) { }`.
2. **Never stuck.** Every puzzle is made so that it can be solved (prove it with a solver in the generator or the test). Offer Undo and Hint where they make sense.
   No dead end without a way out or a clear result. No timers that punish, no lives, no waiting, nothing to buy.
3. **Saved at every step** with `rememberSavedGame` / `AutoSaveGame`; check in `isUsable` that the save fits this level. The result is decided in the state *before* an
   animation plays, so leaving mid-animation never loses or repeats anything.
4. **Light and dark.** The game is drawn on an animated world that the app already provides (do not draw your own full background). Every colour for cards, words and buttons comes from
   `Look.*`. Words must never lie straight on the world: put them on a `Look.Cream` card or on the board. Boards have their own material and must look right on a light and on a dark world.
5. **Layout.** `GameTable(ratio, top, tools) { wide -> board }` handles phones, small phones, sideways and computers. Check all of them. Touch targets at least 40 dp; smallest words 13 sp on cards.
   Nothing may be cut off, overlap or shrink to unreadable. Text size may be enlarged by the user: use dp-based text inside drawings (`.sp / fontScale`).
6. **Touch.** React on touch-down, follow the finger exactly, forgive near misses, snap with a spring. Support mouse too; add arrow keys or typing where a computer player expects them.
7. **Motion.** Things enter, land, flip, burst and fly: springs and eased curves, 120–450 ms, never blocking the next move for long. Sparks, floating points and cheers come from `Sparks`, `SparkLayer`, `Cheer`.
   Only run frames while something moves. Read animated values inside `Canvas`/`graphicsLayer` lambdas, not in composition. Cache heavy drawing (`drawWithCache`, sprites, separate layers). Aim for 60 fps on a cheap phone.
8. **Pictures.** Drawn in code with real material and light: gradient, rim, inner shade, highlight, contact shadow, light from the upper left. No flat placeholder shapes, no emoji as art, no letters standing in for pictures.
   Each game needs its own look. People and animals: simple, rounded, friendly, with eyes and at least two poses.
9. **Sound.** Real recordings in `composeResources/files/audio` through `store.playEffect(FoleyEffect.X, step)` or `store.playClip("file.wav", step, gain)`: every touch that does something makes a short, soft, fitting sound; wins climb in pitch.
   No beeps. If nothing fits, add a small Python script in `tools/audio/` that makes a natural sound (filtered noise, struck-wood or bell models; see the existing scripts) and writes a 44.1 kHz mono 16-bit WAV, at most 2 s and peak at most .7.
   Gentle haptics through `LocalHapticFeedback` for landing and winning.
10. **Guide.** 3 or 4 `GuidePage`s: a moving picture with a title of at most 5 words and one or two short sentences. It opens by itself only the first time.
11. **Words.** Plain, short, friendly, British spelling, sentence case. No shouting capitals, no "AI" (say "Computer"), no technical words, no brand names, no dashes used as pauses.
12. **Fair.** Chance is really random and pays what the guide says. The computer never peeks at hidden cards or letters. Chips are only for fun: start 500, the house lends more when they run out.
13. **Access.** `semantics { contentDescription }` on the board and on icon-only buttons; never tell things apart by colour only.
14. **Offline.** No internet, no new permissions, no new libraries.

Ends of games: `store.recordVaultWin(game, score, "Short title!", stars /* 1..3 */)` and `store.recordVaultLoss(game, "Short title", "one kind sentence")`, both about 600 ms after the last move, so it can be seen. Set `finished = true` first.

## The game to measure against

`250_GAME_OVERNIGHT_PROGRESS.md` names the leading Play Store game for every number on the list. Before building, write down from
memory what players love in that game (feel, feedback, pace, clarity) and what they complain about (ads, waiting, unfair deals).
Ours must match the first and have none of the second. Never copy its name, characters, art, sounds or levels.

## Checking

```bash
./gradlew :composeApp:compileKotlinDesktop --offline --console=plain -q 2>&1 | grep "^e:"
SHOTS=/some/folder ./gradlew :composeApp:desktopTest --tests '*NameTest*' --offline --console=plain 2>&1 | grep -E "^e:|FAILED|BUILD|Error"
bash tools/shots/row.sh out 1200 picture1 picture2 picture3     # in the pictures' folder, names without .png: puts them side by side
```

`GameScreen` (in desktopTest) opens a game on a pretend screen: `tap`, `drag`, `wait`, `shot`, with `dark`, `level`, `endless`, `guide`, `save` (a saved state as JSON, to start from any moment) and the screen size.
Take and LOOK AT: start, mid-game, the best moment (a big clear, a win animation), dark, the guide's pages, a small phone (720×1280 at 2.1), sideways (2340×1080 at 2.75) and a computer (1280×800 at 1).
Compare with how the best apps of that kind look. If anything is cut off, hard to read, ugly, empty or cheap-looking, fix it and look again. A game is done when you would pay for it.
Bots in tests must show that early levels are won easily, later ones are still winnable, and that no state is stuck.
Never run `./gradlew --stop`, and never stop programs you did not start.
