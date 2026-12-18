package com.topgames.ui

/**
 * Switches set by the build, not by the player.
 *
 * casinoGames: the betting games (chips, slots, poker, bingo, keno, scratch cards...). On in debug, qa and desktop
 * builds so they can be played and tested; off in the store (release) build, where this app has no casino.
 * The games stay in the code for the separate casino app.
 */
internal expect val CasinoGamesFlag: Boolean
