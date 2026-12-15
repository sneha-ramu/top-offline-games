#!/usr/bin/env python3
"""
Deterministic 5,000-Game Catalog Generator for Top Offline Games (Pocket Arcade).

Architecture:
- 40 Core Modular 2D / 2.5D_Tilt / 3D_PBR Game Engines
- 10 Content Pillars totaling EXACTLY 5,000 genuinely distinct, trademark-safe games:
    Pillar A: 3D & 2.5D Board & Tabletop Classics       (600)
    Pillar B: Grid & Mathematical Logic Vault         (1,200)
    Pillar C: Solitaire, Card & Dice Lounge             (750)
    Pillar D: Word, Lexicon & Cipher Club               (650)
    Pillar E: 3D Physics, Merge & Sorting Satisfiers    (600)
    Pillar F: Fast Reflex & Arcade Action               (450)
    Pillar G: 2-4 Player Same-Screen Party Arena        (300)
    Pillar H: Tactile ASMR & Stress-Relief Toys         (150)
    Pillar I: Kids & Toddler Travel Box                 (200)
    Pillar J: Daily Seeded Brain & Speed Challenges     (100)
    ----------------------------------------------------------
    TOTAL                                             (5,000)

Outputs:
- catalog/game_catalog.json            (Full 5,000-entry JSON)
- catalog/game_catalog_sample_250.json (First 250 flagship entries)
"""

from __future__ import annotations

import json
import os
import re
from pathlib import Path
from typing import Any

FORBIDDEN_TRADEMARKS = [
    "candy crush",
    "tetris",
    "monopoly",
    "scrabble",
    "wordle",
    "connect 4",
    "connect four",
    "boggle",
    "uno ",
    " uno",
    "yahtzee",
    "jenga",
    "pictionary",
    "clue ",
]

AUDIO_STEMS = {
    "lofi_piano": "Lo-Fi Piano",
    "velvet_jazz": "Velvet Jazz",
    "wooden_zen": "Wooden Zen",
    "upbeat_synth": "Upbeat Synth",
    "party_beat": "Party Beat",
    "kids_marimba": "Kids Marimba",
    "rain_vinyl": "Rain/Vinyl Ambience",
    "victory_fanfare": "Victory Fanfare",
}

THEME_PACKS = [
    "obsidian_gold",
    "royal_walnut",
    "emerald_felt",
    "sunlit_ceramic",
    "neon_oled",
    "sakura_paper",
    "arctic_glass",
    "coral_coastal",
    "velvet_club",
    "meadow_wood",
]

# 40 Core Engines with pillar mapping, dimension, audio stem, and ruleset parameter matrices
PILLAR_SPECS: list[dict[str, Any]] = [
    # ==================== PILLAR A: 3D & 2.5D BOARD & TABLETOP CLASSICS (600) ====================
    {
        "pillar": "Pillar A",
        "category": "3D & 2.5D Board & Tabletop Classics",
        "target_count": 600,
        "engines": [
            {
                "engine_id": "ENGINE_01_CHESS_3D",
                "sub_genre": "Chess & Variants",
                "dimension": "3D_PBR",
                "player_count": "vs_AI",
                "audio_stem_id": "wooden_zen",
                "avg_session_sec": 360,
                "mechanic_tags": ["chess_classic", "chess_960", "chess_atomic", "chess_king_hill", "chess_horde", "chess_endgame"],
                "nouns": ["Chess", "Gambit", "Endgame", "Checkmate", "Crown Match", "Royal Duel"],
                "ruleset_matrix": {
                    "board_size": ["8x8", "6x6_mini", "8x8_960"],
                    "clock_sec": [180, 300, 600, 0],
                    "variant": ["standard", "three_check", "king_of_hill", "crazy_capture", "mate_in_2", "knights_charge"],
                },
                "count": 100,
            },
            {
                "engine_id": "ENGINE_02_DRAUGHTS_REVERSI",
                "sub_genre": "Draughts & Othello",
                "dimension": "2.5D_Tilt",
                "player_count": "vs_AI",
                "audio_stem_id": "wooden_zen",
                "avg_session_sec": 240,
                "mechanic_tags": ["draughts_8x8", "draughts_10x10", "reversi_flip", "anti_reversi", "hex_reversi"],
                "nouns": ["Draughts", "Checkers", "Disc Flip", "Reversi", "Territory Board"],
                "ruleset_matrix": {
                    "board_size": ["8x8", "10x10", "6x6_blitz"],
                    "forced_jump": [True, False],
                    "variant": ["classic", "flying_kings", "anti_capture", "corner_lock", "blitz_flips"],
                },
                "count": 80,
            },
            {
                "engine_id": "ENGINE_03_LUDO_SNAKES_3D",
                "sub_genre": "Ludo & Snakes Race",
                "dimension": "3D_PBR",
                "player_count": "2-4P_SameScreen",
                "audio_stem_id": "party_beat",
                "avg_session_sec": 300,
                "mechanic_tags": ["ludo_pachisi", "snakes_ladders", "double_dice_race", "safe_star_dash"],
                "nouns": ["Ludo Race", "Pachisi Board", "Snakes & Ladders", "Royal Dice Trail", "Pawn Sprint"],
                "ruleset_matrix": {
                    "seats": [2, 3, 4],
                    "dice_count": [1, 2],
                    "safe_stars": [4, 8, 12],
                    "variant": ["classic", "quick_home", "double_six_turbo", "ladder_surge"],
                },
                "count": 80,
            },
            {
                "engine_id": "ENGINE_04_MANCALA_BACKGAMMON",
                "sub_genre": "Mancala & Backgammon",
                "dimension": "3D_PBR",
                "player_count": "2P_PassAndPlay",
                "audio_stem_id": "wooden_zen",
                "avg_session_sec": 240,
                "mechanic_tags": ["mancala_kalah", "oware_sow", "backgammon_classic", "narde_race"],
                "nouns": ["Mancala", "Kalah Pits", "Backgammon", "Sowing Stones", "Tavla Race"],
                "ruleset_matrix": {
                    "pits_or_points": [6, 8, 24],
                    "seeds": [4, 5, 6],
                    "variant": ["kalah", "oware", "avalanche", "doubling_cube", "hyper_gammon"],
                },
                "count": 80,
            },
            {
                "engine_id": "ENGINE_05_GOMOKU_HEX_GO",
                "sub_genre": "Go, Gomoku & Hex",
                "dimension": "2.5D_Tilt",
                "player_count": "vs_AI",
                "audio_stem_id": "wooden_zen",
                "avg_session_sec": 210,
                "mechanic_tags": ["gomoku_5", "pente_capture", "hex_bridge", "atari_go_9x9", "connect_six"],
                "nouns": ["Gomoku", "Five Stones", "Hex Bridge", "Atari Board", "Stone Territory"],
                "ruleset_matrix": {
                    "board_size": ["9x9", "11x11", "13x13", "15x15"],
                    "win_line": [4, 5, 6],
                    "variant": ["standard", "capture_pairs", "swap_2", "territory_hex"],
                },
                "count": 90,
            },
            {
                "engine_id": "ENGINE_06_CARROM_DOMINOES",
                "sub_genre": "Carrom & Dominoes",
                "dimension": "3D_PBR",
                "player_count": "2P_PassAndPlay",
                "audio_stem_id": "velvet_jazz",
                "avg_session_sec": 220,
                "mechanic_tags": ["carrom_striker", "domino_draw", "domino_all_fives", "domino_block"],
                "nouns": ["Carrom Board", "Striker Club", "Dominoes", "All-Fives Tiles", "Bone Yard"],
                "ruleset_matrix": {
                    "set_size": ["double_6", "double_9", "carrom_19"],
                    "scoring": ["draw", "block", "all_fives", "queen_cover", "freestyle"],
                },
                "count": 80,
            },
            {
                "engine_id": "ENGINE_07_NAVAL_DOTS_FOUR",
                "sub_genre": "Naval Grid, Dots & Four-in-a-Row",
                "dimension": "2.5D_Tilt",
                "player_count": "2P_PassAndPlay",
                "audio_stem_id": "lofi_piano",
                "avg_session_sec": 180,
                "mechanic_tags": ["four_in_row", "dots_boxes", "naval_salvo", "ultimate_ttt_9x9"],
                "nouns": ["Four-in-a-Row", "Dots & Boxes", "Naval Fleet", "Grid Salvo", "Nine-Board Duel"],
                "ruleset_matrix": {
                    "grid": ["7x6", "8x7", "5x5_dots", "10x10_fleet", "9x9_ultimate"],
                    "variant": ["gravity_drop", "pop_out", "salvo_3", "chain_boxes"],
                },
                "count": 90,
            },
        ],
    },
    # ==================== PILLAR B: GRID & MATHEMATICAL LOGIC VAULT (1,200) ====================
    {
        "pillar": "Pillar B",
        "category": "Grid & Mathematical Logic Vault",
        "target_count": 1200,
        "engines": [
            {
                "engine_id": "ENGINE_08_SUDOKU_SUITE",
                "sub_genre": "Sudoku & Variants",
                "dimension": "2.5D_Tilt",
                "player_count": "1P",
                "audio_stem_id": "lofi_piano",
                "avg_session_sec": 300,
                "mechanic_tags": ["sudoku_9x9", "sudoku_6x6", "killer_sudoku", "diagonal_x", "thermo_sudoku", "jigsaw_sudoku"],
                "nouns": ["Sudoku", "Killer Grid", "Diagonal Nine", "Mini Six", "Cage Logic"],
                "ruleset_matrix": {
                    "grid_size": [4, 6, 9, 12],
                    "constraint": ["classic", "killer_cages", "x_diagonal", "even_odd", "anti_knight", "window_hyper"],
                },
                "count": 200,
            },
            {
                "engine_id": "ENGINE_09_NONOGRAM_PICROSS",
                "sub_genre": "Nonograms & Pixel Logic",
                "dimension": "2D",
                "player_count": "1P",
                "audio_stem_id": "lofi_piano",
                "avg_session_sec": 240,
                "mechanic_tags": ["nonogram_5x5", "nonogram_10x10", "nonogram_15x15", "color_nonogram"],
                "nouns": ["Nonogram", "Picross Grid", "Pixel Matrix", "Mosaic Logic", "Silhouette Grid"],
                "ruleset_matrix": {
                    "grid_size": ["5x5", "8x8", "10x10", "12x12", "15x15"],
                    "palette": ["mono", "duo_tone", "tri_color"],
                },
                "count": 160,
            },
            {
                "engine_id": "ENGINE_10_MINESWEEPER_HEX",
                "sub_genre": "Minesweeper & Hazard Grids",
                "dimension": "2.5D_Tilt",
                "player_count": "1P",
                "audio_stem_id": "rain_vinyl",
                "avg_session_sec": 180,
                "mechanic_tags": ["mines_classic", "mines_no_guess", "mines_hex", "mines_tri"],
                "nouns": ["Mine Field", "Sweep Grid", "Hazard Radar", "Hex Sweeper", "Sonar Clear"],
                "ruleset_matrix": {
                    "density": [0.12, 0.16, 0.21, 0.25],
                    "topology": ["square", "hex", "no_guess", "torus_wrap"],
                },
                "count": 140,
            },
            {
                "engine_id": "ENGINE_11_KAKURO_KENKEN",
                "sub_genre": "Kakuro & Calcudoku",
                "dimension": "2D",
                "player_count": "1P",
                "audio_stem_id": "lofi_piano",
                "avg_session_sec": 270,
                "mechanic_tags": ["kakuro_sums", "kenken_math", "futoshiki", "skyscraper_grid"],
                "nouns": ["Kakuro", "Cross Sums", "Math Cages", "Futoshiki", "Skyscraper Logic"],
                "ruleset_matrix": {
                    "grid_size": [4, 5, 6, 7, 8],
                    "ops": ["add_only", "add_sub", "all_four_ops", "inequality_signs"],
                },
                "count": 160,
            },
            {
                "engine_id": "ENGINE_12_SLITHERLINK_HASHI",
                "sub_genre": "Loops & Bridges",
                "dimension": "2D",
                "player_count": "1P",
                "audio_stem_id": "wooden_zen",
                "avg_session_sec": 240,
                "mechanic_tags": ["slitherlink_loop", "hashi_bridges", "masyu_pearls", "yajilin_path"],
                "nouns": ["Slitherlink", "Loop Fence", "Island Bridges", "Pearl Trail", "Fence Circuit"],
                "ruleset_matrix": {
                    "grid_size": ["5x5", "7x7", "9x9", "10x10"],
                    "loop_rule": ["single_loop", "double_bridge", "pearl_turn", "shaded_blocks"],
                },
                "count": 150,
            },
            {
                "engine_id": "ENGINE_13_BINAIRO_QUEENS_HITORI",
                "sub_genre": "Binary, Queens & Shade Logic",
                "dimension": "2D",
                "player_count": "1P",
                "audio_stem_id": "lofi_piano",
                "avg_session_sec": 150,
                "mechanic_tags": ["crown_queens", "sun_moon_binary", "hitori_shade", "nurikabe_sea", "star_battle"],
                "nouns": ["Crown Queens", "Sun & Moon", "Binairo", "Hitori Shade", "Star Regions"],
                "ruleset_matrix": {
                    "grid_size": [6, 7, 8, 9, 10],
                    "rule": ["one_per_zone", "two_stars", "no_three_adjacent", "ortho_connected"],
                },
                "count": 150,
            },
            {
                "engine_id": "ENGINE_14_NUMBERLINK_PATH_ZIP",
                "sub_genre": "Flow, Path Zip & Hidato",
                "dimension": "2.5D_Tilt",
                "player_count": "1P",
                "audio_stem_id": "rain_vinyl",
                "avg_session_sec": 140,
                "mechanic_tags": ["color_flow", "path_zip", "hidato_chain", "shikaku_rects", "pipe_rotate"],
                "nouns": ["Color Flow", "Path Zip", "Hidato Chain", "Shikaku Rects", "Circuit Pipes"],
                "ruleset_matrix": {
                    "grid_size": [5, 6, 7, 8, 9],
                    "mechanic": ["pair_pipes", "hamiltonian_zip", "number_chain", "area_partition", "rotary_conduit"],
                },
                "count": 140,
            },
            {
                "engine_id": "ENGINE_15_LASER_ICE_LIGHTS",
                "sub_genre": "Optics, Ice Slide & Flip Grids",
                "dimension": "2.5D_Tilt",
                "player_count": "1P",
                "audio_stem_id": "upbeat_synth",
                "avg_session_sec": 160,
                "mechanic_tags": ["laser_mirrors", "ice_slide_maze", "lights_toggle", "sokoban_crates"],
                "nouns": ["Laser Prism", "Ice Slide", "Lights Toggle", "Crate Pusher", "Mirror Beam"],
                "ruleset_matrix": {
                    "grid_size": [5, 6, 7, 8],
                    "mechanic": ["beam_split", "zero_friction_ice", "cross_toggle", "warehouse_crates"],
                },
                "count": 100,
            },
        ],
    },
    # ==================== PILLAR C: SOLITAIRE, CARD & DICE LOUNGE (750) ====================
    {
        "pillar": "Pillar C",
        "category": "Solitaire, Card & Dice Lounge",
        "target_count": 750,
        "engines": [
            {
                "engine_id": "ENGINE_16_KLONDIKE_FREECELL",
                "sub_genre": "Klondike, FreeCell & Yukon",
                "dimension": "2.5D_Tilt",
                "player_count": "1P",
                "audio_stem_id": "velvet_jazz",
                "avg_session_sec": 260,
                "mechanic_tags": ["klondike_draw1", "klondike_draw3", "freecell_4", "yukon_open", "canfield_club"],
                "nouns": ["Klondike", "FreeCell", "Yukon Solitaire", "Royal Tableau", "Velvet Patience"],
                "ruleset_matrix": {
                    "draw_count": [1, 3],
                    "free_cells": [0, 2, 4],
                    "redeal_limit": ["unlimited", "three", "vegas_one"],
                },
                "count": 180,
            },
            {
                "engine_id": "ENGINE_17_SPIDER_TRIPEAKS_PYRAMID",
                "sub_genre": "Spider, TriPeaks & Pyramid",
                "dimension": "2.5D_Tilt",
                "player_count": "1P",
                "audio_stem_id": "velvet_jazz",
                "avg_session_sec": 210,
                "mechanic_tags": ["spider_1suit", "spider_2suit", "spider_4suit", "tripeaks_run", "pyramid_13", "golf_solitaire"],
                "nouns": ["Spider Deck", "TriPeaks Run", "Pyramid 13", "Golf Cards", "Summit Solitaire"],
                "ruleset_matrix": {
                    "suits": [1, 2, 4],
                    "layout": ["spider_10col", "three_peaks", "pyramid_28", "golf_7col", "scorpion_tail"],
                },
                "count": 170,
            },
            {
                "engine_id": "ENGINE_18_COLOR_SHEDDING_4P",
                "sub_genre": "4P Color Shedding & Crazy Eights",
                "dimension": "2.5D_Tilt",
                "player_count": "vs_AI",
                "audio_stem_id": "party_beat",
                "avg_session_sec": 180,
                "mechanic_tags": ["color_match_4p", "crazy_eights", "mau_mau_rules", "wild_stack_4p"],
                "nouns": ["Color Match 4P", "Crazy Eights", "Wild Deck", "Four-Seat Shed", "Action Hand"],
                "ruleset_matrix": {
                    "hand_size": [5, 7, 8],
                    "stack_draw": [True, False],
                    "wild_density": ["classic", "high_wild", "turbo_skip"],
                },
                "count": 120,
            },
            {
                "engine_id": "ENGINE_19_BLACKJACK_TRICK_POKER",
                "sub_genre": "21 Table, Hearts, Spades & Video Hand",
                "dimension": "3D_PBR",
                "player_count": "vs_AI",
                "audio_stem_id": "velvet_jazz",
                "avg_session_sec": 200,
                "mechanic_tags": ["blackjack_21", "hearts_trick", "spades_bid", "euchre_trump", "five_card_draw"],
                "nouns": ["Club 21", "Hearts Table", "Spades Bid", "Trump Trick", "Parlor Poker"],
                "ruleset_matrix": {
                    "decks": [1, 2, 6],
                    "variant": ["hit_soft_17", "hearts_pass", "spades_nil", "draw_poker", "gin_rummy"],
                },
                "count": 130,
            },
            {
                "engine_id": "ENGINE_20_YATZY_FARKLE_LIARS_3D",
                "sub_genre": "3D Dice Lounge",
                "dimension": "3D_PBR",
                "player_count": "2-4P_SameScreen",
                "audio_stem_id": "velvet_jazz",
                "avg_session_sec": 190,
                "mechanic_tags": ["yatzy_5dice", "farkle_10k", "liars_dice_bluff", "pig_dice", "shut_the_box"],
                "nouns": ["Yatzy 3D", "Farkle 10K", "Bluff Dice", "Shut the Box", "Ivory Roll"],
                "ruleset_matrix": {
                    "dice_count": [2, 5, 6],
                    "scoring": ["yatzy_sheet", "push_luck_10k", "bluff_cup", "tile_flip_12"],
                },
                "count": 150,
            },
        ],
    },
    # ==================== PILLAR D: WORD, LEXICON & CIPHER CLUB (650) ====================
    {
        "pillar": "Pillar D",
        "category": "Word, Lexicon & Cipher Club",
        "target_count": 650,
        "engines": [
            {
                "engine_id": "ENGINE_21_WORD_GUESS_PRO",
                "sub_genre": "4-to-8 Letter Word Guess",
                "dimension": "2.5D_Tilt",
                "player_count": "1P",
                "audio_stem_id": "lofi_piano",
                "avg_session_sec": 120,
                "mechanic_tags": ["word_guess_4", "word_guess_5", "word_guess_6", "word_guess_7", "duo_board_guess"],
                "nouns": ["Letter Guess", "Word Vault", "Lexicon Flip", "Tile Decoder", "Daily Guess"],
                "ruleset_matrix": {
                    "word_len": [4, 5, 6, 7, 8],
                    "boards": [1, 2, 4],
                    "hard_mode": [False, True],
                },
                "count": 140,
            },
            {
                "engine_id": "ENGINE_22_CROSSWORD_WORD_SEARCH",
                "sub_genre": "Crosswords & Thematic Word Search",
                "dimension": "2D",
                "player_count": "1P",
                "audio_stem_id": "rain_vinyl",
                "avg_session_sec": 240,
                "mechanic_tags": ["mini_crossword_5x5", "midi_crossword_9x9", "word_search_swipe", "word_links_4x4"],
                "nouns": ["Crossword", "Word Search", "Cross Grid", "Theme Finder", "Word Links"],
                "ruleset_matrix": {
                    "grid_size": ["5x5", "7x7", "9x9", "11x11"],
                    "theme": ["travel", "nature", "science", "culinary", "cinema", "world_cities", "ocean", "space"],
                },
                "count": 180,
            },
            {
                "engine_id": "ENGINE_23_LETTER_WHEEL_HIVE",
                "sub_genre": "Letter Wheel & Honeycomb Spelling",
                "dimension": "2.5D_Tilt",
                "player_count": "1P",
                "audio_stem_id": "lofi_piano",
                "avg_session_sec": 180,
                "mechanic_tags": ["letter_wheel", "honeycomb_hive", "boggle_swipe_grid", "word_ladder"],
                "nouns": ["Letter Wheel", "Spelling Hive", "Swipe Grid", "Word Ladder", "Honeycomb Lexicon"],
                "ruleset_matrix": {
                    "letters": [6, 7, 8, 9],
                    "center_required": [True, False],
                    "min_word_len": [3, 4],
                },
                "count": 170,
            },
            {
                "engine_id": "ENGINE_24_CRYPTOGRAM_ANAGRAM_RESCUE",
                "sub_genre": "Cryptograms, Anagrams & Word Rescue",
                "dimension": "2D",
                "player_count": "1P",
                "audio_stem_id": "wooden_zen",
                "avg_session_sec": 190,
                "mechanic_tags": ["cryptogram_cipher", "anagram_scramble", "word_rescue", "trivia_globe"],
                "nouns": ["Cryptogram", "Quote Cipher", "Anagram Sprint", "Word Rescue", "Atlas Trivia"],
                "ruleset_matrix": {
                    "cipher_type": ["substitution", "caesar", "scramble_6", "category_rescue", "world_quiz"],
                    "hints": [1, 2, 3],
                },
                "count": 160,
            },
        ],
    },
    # ==================== PILLAR E: 3D PHYSICS, MERGE & SORTING SATISFIERS (600) ====================
    {
        "pillar": "Pillar E",
        "category": "3D Physics, Merge & Sorting Satisfiers",
        "target_count": 600,
        "engines": [
            {
                "engine_id": "ENGINE_25_LIQUID_BALL_SORT_3D",
                "sub_genre": "3D Liquid & Ball Sort",
                "dimension": "3D_PBR",
                "player_count": "1P",
                "audio_stem_id": "wooden_zen",
                "avg_session_sec": 180,
                "mechanic_tags": ["liquid_pour_shader", "ball_tube_sort", "mystery_vial_sort", "hex_stack_sort"],
                "nouns": ["Liquid Sort", "Flask Pour", "Orb Tube Sort", "Alchemy Vials", "Color Beakers"],
                "ruleset_matrix": {
                    "tubes": [5, 7, 9, 11, 13],
                    "layers": [4, 5],
                    "mystery_hidden": [False, True],
                },
                "count": 130,
            },
            {
                "engine_id": "ENGINE_26_MERGE_2048_GRAVITY_FRUIT",
                "sub_genre": "2048 Ceramic & Gravity Fruit Merge",
                "dimension": "3D_PBR",
                "player_count": "1P",
                "audio_stem_id": "upbeat_synth",
                "avg_session_sec": 210,
                "mechanic_tags": ["ceramic_2048", "gravity_fruit_jar", "link_2248", "hex_merge_2048", "cube_merge_3d"],
                "nouns": ["2048 Ceramic", "Fruit Gravity", "Orb Fusion", "Number Slide", "Melon Drop"],
                "ruleset_matrix": {
                    "mode": ["4x4_slide", "5x5_slide", "jar_physics", "link_chain", "fibonacci_merge"],
                    "gravity": ["slide", "earth_2d", "low_g_float"],
                },
                "count": 140,
            },
            {
                "engine_id": "ENGINE_27_BLOCK_POLYOMINO_TANGRAM",
                "sub_genre": "Block Clear 8x8, Tangram & Mahjong 3D",
                "dimension": "2.5D_Tilt",
                "player_count": "1P",
                "audio_stem_id": "lofi_piano",
                "avg_session_sec": 200,
                "mechanic_tags": ["block_clear_8x8", "block_clear_10x10", "tangram_silhouette", "mahjong_3d_match"],
                "nouns": ["Block Clear", "Polyomino Fit", "Tangram Art", "Mahjong Triple", "Tile Stack"],
                "ruleset_matrix": {
                    "board": ["8x8", "9x9_wood", "10x10", "tangram_7pc", "mahjong_layers"],
                    "combo_mode": ["line_blast", "3x3_box", "triple_clear"],
                },
                "count": 130,
            },
            {
                "engine_id": "ENGINE_28_UNBLOCK_TOWER_PEG_SLIDE",
                "sub_genre": "Unblock Escape, 3D Tower Stack & Peg",
                "dimension": "3D_PBR",
                "player_count": "1P",
                "audio_stem_id": "upbeat_synth",
                "avg_session_sec": 150,
                "mechanic_tags": ["unblock_escape", "sky_tower_stack", "slide_15_tiles", "peg_solitaire", "marble_maze"],
                "nouns": ["Unblock Escape", "Sky Tower", "Slide 15", "Peg Vault", "Marble Tilt"],
                "ruleset_matrix": {
                    "mechanic": ["car_grid_6x6", "slab_slice_3d", "4x4_sliding", "english_peg", "tilt_labyrinth"],
                    "speed": ["calm", "standard", "pro"],
                },
                "count": 200,
            },
        ],
    },
    # ==================== PILLAR F: FAST REFLEX & ARCADE ACTION (450) ====================
    {
        "pillar": "Pillar F",
        "category": "Fast Reflex & Arcade Action",
        "target_count": 450,
        "engines": [
            {
                "engine_id": "ENGINE_29_MATCH3_BUBBLE_CASCADE",
                "sub_genre": "Match-3 Cascade & Bubble Shooter",
                "dimension": "2.5D_Tilt",
                "player_count": "1P",
                "audio_stem_id": "upbeat_synth",
                "avg_session_sec": 180,
                "mechanic_tags": ["sugar_match3_3d", "bubble_cannon", "hex_pop_shooter", "jewel_swap"],
                "nouns": ["Sugar Pop", "Bubble Cannon", "Gem Cascade", "Orb Pop", "Crystal Swap"],
                "ruleset_matrix": {
                    "grid": ["7x7", "8x8", "hex_cannon"],
                    "specials": ["striped_wrapped_bomb", "ricochet_laser", "color_burst"],
                },
                "count": 120,
            },
            {
                "engine_id": "ENGINE_30_BRICK_BALLZ_BREAKER",
                "sub_genre": "Brick Breaker & Ballz Bounce",
                "dimension": "2.5D_Tilt",
                "player_count": "1P",
                "audio_stem_id": "upbeat_synth",
                "avg_session_sec": 160,
                "mechanic_tags": ["brick_arkanoid", "ballz_100_bounce", "neon_paddle", "pinball_bumpers"],
                "nouns": ["Brick Breaker", "Bounce Volley", "Neon Paddle", "Prism Shatter", "Pinball Arcade"],
                "ruleset_matrix": {
                    "balls": [1, 3, 25, 50],
                    "powerups": ["multi_ball", "wide_paddle", "laser_rail", "gravity_curve"],
                },
                "count": 110,
            },
            {
                "engine_id": "ENGINE_31_NEON_SNAKE_CUBE_RUNNER",
                "sub_genre": "Neon Snake, Cube Jump & Lane Dodger",
                "dimension": "2.5D_Tilt",
                "player_count": "1P",
                "audio_stem_id": "upbeat_synth",
                "avg_session_sec": 130,
                "mechanic_tags": ["neon_snake", "cube_jump_dash", "lane_dodger", "flappy_glide", "maze_chase"],
                "nouns": ["Neon Snake", "Cube Jump", "Lane Sprint", "Wing Glide", "Maze Chase"],
                "ruleset_matrix": {
                    "speed_tier": [1.0, 1.25, 1.5],
                    "mechanic": ["grid_snake", "spike_dash", "3lane_dodge", "flap_gate", "pellet_maze"],
                },
                "count": 120,
            },
            {
                "engine_id": "ENGINE_32_STAR_BLASTER_FRUIT_SLICE",
                "sub_genre": "Orbital Shooter, Fruit Slice & Tower Defense",
                "dimension": "2.5D_Tilt",
                "player_count": "1P",
                "audio_stem_id": "party_beat",
                "avg_session_sec": 170,
                "mechanic_tags": ["star_blaster", "fruit_blade_slice", "tower_defense", "rhythm_tap"],
                "nouns": ["Star Blaster", "Blade Slice", "Bastion Defense", "Beat Tap", "Orbital Dodge"],
                "ruleset_matrix": {
                    "waves": [10, 20, 999],
                    "mechanic": ["twin_laser", "katana_swipe", "turret_path", "rhythm_4lane"],
                },
                "count": 100,
            },
        ],
    },
    # ==================== PILLAR G: 2-4 PLAYER SAME-SCREEN PARTY ARENA (300) ====================
    {
        "pillar": "Pillar G",
        "category": "2-4 Player Same-Screen Party Arena",
        "target_count": 300,
        "engines": [
            {
                "engine_id": "ENGINE_33_POOL_HOCKEY_SOCCER_3D",
                "sub_genre": "3D Pocket Pool, Air Hockey & Finger Soccer",
                "dimension": "3D_PBR",
                "player_count": "2P_PassAndPlay",
                "audio_stem_id": "party_beat",
                "avg_session_sec": 180,
                "mechanic_tags": ["pool_8ball_pro", "pool_9ball", "air_hockey_2p", "finger_soccer", "mini_golf_9"],
                "nouns": ["Pocket Pool", "Air Hockey", "Finger Soccer", "Mini Golf", "Darts & Hoops"],
                "ruleset_matrix": {
                    "mode": ["8_ball", "9_ball", "first_to_7", "penalty_shootout", "9_hole_par"],
                    "friction": ["pro_felt", "ice_glide", "turf_grass"],
                },
                "count": 100,
            },
            {
                "engine_id": "ENGINE_34_TANK_RICOCHET_ARENA",
                "sub_genre": "2P Tank Ricochet & Micro Racing",
                "dimension": "2.5D_Tilt",
                "player_count": "2-4P_SameScreen",
                "audio_stem_id": "party_beat",
                "avg_session_sec": 120,
                "mechanic_tags": ["tank_ricochet_2p", "micro_drift_race", "laser_duel_2p", "cannon_volley"],
                "nouns": ["Tank Ricochet", "Micro Drift", "Turret Clash", "Arena Volley", "Shell Bounce"],
                "ruleset_matrix": {
                    "bounces": [2, 3, 5],
                    "arena": ["maze_walls", "open_pillars", "ice_rink", "oval_circuit"],
                },
                "count": 100,
            },
            {
                "engine_id": "ENGINE_35_SUMO_PUSH_REACTION_PARTY",
                "sub_genre": "Sumo Ring Push, Reaction Duel & Impostor Party",
                "dimension": "2.5D_Tilt",
                "player_count": "2-4P_SameScreen",
                "audio_stem_id": "party_beat",
                "avg_session_sec": 90,
                "mechanic_tags": ["sumo_ring_4p", "reaction_duel_2p", "impostor_word_party", "tug_of_war_2p"],
                "nouns": ["Sumo Ring", "Reaction Duel", "Impostor Party", "Split Tap Clash", "Arena Bump"],
                "ruleset_matrix": {
                    "players": [2, 3, 4],
                    "rounds": [3, 5, 7],
                    "mechanic": ["ring_knockout", "reflex_flash", "secret_word", "rapid_tug"],
                },
                "count": 100,
            },
        ],
    },
    # ==================== PILLAR H: TACTILE ASMR & STRESS-RELIEF TOYS (150) ====================
    {
        "pillar": "Pillar H",
        "category": "Tactile ASMR & Stress-Relief Toys",
        "target_count": 150,
        "engines": [
            {
                "engine_id": "ENGINE_36_ASMR_POP_SWITCH_TOYS",
                "sub_genre": "Silicone Pop-It, Bubble Wrap & Mechanical Switches",
                "dimension": "3D_PBR",
                "player_count": "1P",
                "audio_stem_id": "rain_vinyl",
                "avg_session_sec": 180,
                "mechanic_tags": ["silicone_pop_it", "bubble_wrap_endless", "mechanical_keycaps", "toggle_panel"],
                "nouns": ["Pop-It Studio", "Bubble Sheet", "Clicky Keycaps", "Toggle Board", "Tactile Dimples"],
                "ruleset_matrix": {
                    "grid": ["5x5", "6x6", "8x8", "hex_pop"],
                    "sound_feel": ["silicone_pop", "cherry_blue_click", "wooden_clack", "glass_tap"],
                },
                "count": 55,
            },
            {
                "engine_id": "ENGINE_37_ASMR_NEWTON_CHIMES_MUSIC",
                "sub_genre": "Newton's Cradle, Bamboo Chimes & Pocket Instruments",
                "dimension": "3D_PBR",
                "player_count": "1P",
                "audio_stem_id": "wooden_zen",
                "avg_session_sec": 210,
                "mechanic_tags": ["newtons_cradle", "bamboo_chimes", "kalimba_thumb", "pocket_piano", "looper_pads"],
                "nouns": ["Newton Cradle", "Bamboo Chimes", "Zen Kalimba", "Pocket Keys", "Harmony Pads"],
                "ruleset_matrix": {
                    "scale": ["pentatonic_c", "hirajoshi", "lydian_dream", "major_warm"],
                    "spheres_or_bars": [5, 7, 8, 12],
                },
                "count": 50,
            },
            {
                "engine_id": "ENGINE_38_ASMR_KINETIC_SAND_MANDALA",
                "sub_genre": "Kinetic Sand, Slime Ripple & Glow Mandala",
                "dimension": "2.5D_Tilt",
                "player_count": "1P",
                "audio_stem_id": "rain_vinyl",
                "avg_session_sec": 240,
                "mechanic_tags": ["kinetic_sand_rake", "pebble_pond_ripple", "glow_mandala", "wooden_domino_chain"],
                "nouns": ["Kinetic Sand", "Pebble Pond", "Glow Mandala", "Slime Swirl", "Domino Cascade"],
                "ruleset_matrix": {
                    "symmetry": [1, 6, 8, 12],
                    "material": ["zen_sand", "velvet_slime", "koi_water", "neon_silk"],
                },
                "count": 45,
            },
        ],
    },
    # ==================== PILLAR I: KIDS & TODDLER TRAVEL BOX (200) ====================
    {
        "pillar": "Pillar I",
        "category": "Kids & Toddler Travel Box",
        "target_count": 200,
        "engines": [
            {
                "engine_id": "ENGINE_39_KIDS_COLOR_JIGSAW_TRACE",
                "sub_genre": "Tap Coloring, Magnetic Jigsaw, Tracing & Memory",
                "dimension": "2.5D_Tilt",
                "player_count": "1P",
                "audio_stem_id": "kids_marimba",
                "avg_session_sec": 240,
                "mechanic_tags": ["kids_tap_coloring", "kids_jigsaw_snap", "kids_abc_tracing", "kids_memory_pairs", "kids_sticker_scene"],
                "nouns": ["Color Book", "Jigsaw Snap", "Trace Pad", "Animal Pairs", "Sticker Scene"],
                "ruleset_matrix": {
                    "age_band": ["ages_2_4", "ages_4_6", "ages_5_7"],
                    "theme": ["airplanes", "dinosaurs", "ocean", "safari", "space", "trains", "bakery", "garden"],
                    "pieces": [4, 6, 9, 12, 16],
                },
                "count": 200,
            },
        ],
    },
    # ==================== PILLAR J: DAILY SEEDED BRAIN & SPEED CHALLENGES (100) ====================
    {
        "pillar": "Pillar J",
        "category": "Daily Seeded Brain & Speed Challenges",
        "target_count": 100,
        "engines": [
            {
                "engine_id": "ENGINE_40_DAILY_BRAIN_SPRINT",
                "sub_genre": "60-Second Sprint, Stroop, Blindfold Memory & Math",
                "dimension": "2.5D_Tilt",
                "player_count": "1P",
                "audio_stem_id": "victory_fanfare",
                "avg_session_sec": 60,
                "mechanic_tags": ["speed_arithmetic_60s", "stroop_color_flash", "blindfold_memory", "n_back_iq", "one_move_checkmate"],
                "nouns": ["60s Brain Sprint", "Mental Math Rush", "Stroop Reflex", "Memory Grid", "IQ Pattern Dash"],
                "ruleset_matrix": {
                    "timer_sec": [30, 60, 90],
                    "mode": ["arithmetic_blitz", "stroop_clash", "sequence_recall", "matrix_iq", "daily_seed_mix"],
                },
                "count": 100,
            },
        ],
    },
]

# 85 evocative, trademark-safe style/region prefixes to guarantee natural, memorable unique titles
STYLE_PREFIXES = [
    "Obsidian", "Royal", "Emerald", "Golden", "Midnight", "Alpine", "Coastal", "Velvet",
    "Sunlit", "Arctic", "Neon", "Sakura", "Cedar", "Ivory", "Prism", "Harbor",
    "Meadow", "Starlight", "Copper", "Coral", "Zenith", "Amber", "Sapphire", "Crimson",
    "Aurora", "Glacier", "Tropic", "Orchard", "Canyon", "Lagoon", "Solstice", "Horizon",
    "Summit", "Lantern", "Breeze", "Quartz", "Opal", "Marble", "Timber", "Velour",
    "Saffron", "Indigo", "Cobalt", "Topaz", "Garnet", "Jade", "Pearl", "Beryl",
    "Mist", "Dune", "Fjord", "Grove", "Haven", "Isle", "Knoll", "Lodge",
    "Manor", "Oasis", "Plaza", "Quay", "Ridge", "Spire", "Terrace", "Vale",
    "Metro", "Express", "Pocket", "Flight", "Commute", "Parlor", "Studio", "Club",
    "Classic", "Grand", "Master", "Turbo", "Calm", "Cozy", "Swift", "Zen",
    "Nordic", "Kyoto", "London", "Vienna", "Lisbon",
]

MODE_QUALIFIERS = [
    "", "Pro", "Blitz", "Zen", "Master", "Daily", "Deluxe", "Mini", "Ultra", "Club", "Plus", "Studio"
]


def slugify(text: str) -> str:
    return re.sub(r"[^a-z0-9]+", "_", text.lower()).strip("_")


def assert_trademark_safe(title: str) -> None:
    low = f" {title.lower()} "
    for bad in FORBIDDEN_TRADEMARKS:
        if bad in low:
            raise ValueError(f"Trademark violation detected in title: '{title}' (matched '{bad}')")


def generate_5000_catalog() -> list[dict[str, Any]]:
    catalog: list[dict[str, Any]] = []
    used_titles: set[str] = set()
    used_ids: set[str] = set()
    global_idx = 1

    for pillar_spec in PILLAR_SPECS:
        pillar_name = pillar_spec["pillar"]
        category = pillar_spec["category"]
        pillar_entries = 0

        for eng in pillar_spec["engines"]:
            engine_id = eng["engine_id"]
            count = eng["count"]
            nouns = eng["nouns"]
            mech_tags = eng["mechanic_tags"]
            matrix = eng["ruleset_matrix"]
            matrix_keys = list(matrix.keys())

            for i in range(count):
                noun = nouns[i % len(nouns)]
                mech = mech_tags[i % len(mech_tags)]
                prefix = STYLE_PREFIXES[(global_idx * 7 + i * 3) % len(STYLE_PREFIXES)]
                qual = MODE_QUALIFIERS[(i // len(nouns)) % len(MODE_QUALIFIERS)]

                # Compose natural, non-repetitive title
                candidate = f"{prefix} {noun}" if not qual else f"{prefix} {noun} {qual}"
                # Resolve rare collision deterministically using secondary adjective
                suffix_attempt = 1
                while candidate in used_titles:
                    alt_prefix = STYLE_PREFIXES[(global_idx + suffix_attempt * 13) % len(STYLE_PREFIXES)]
                    alt_qual = MODE_QUALIFIERS[(suffix_attempt + 2) % len(MODE_QUALIFIERS)] or "Edition"
                    candidate = f"{alt_prefix} {noun} {alt_qual}"
                    if candidate in used_titles:
                        candidate = f"{alt_prefix} {noun} {alt_qual} {suffix_attempt + 1}"
                    suffix_attempt += 1

                assert_trademark_safe(candidate)
                used_titles.add(candidate)

                game_id = f"pg_{global_idx:04d}_{slugify(candidate)[:34]}"
                while game_id in used_ids:
                    game_id = f"{game_id}_{global_idx}"
                used_ids.add(game_id)

                # Deterministic ruleset_params slice from engine matrix
                ruleset_params: dict[str, Any] = {"seed_offset": global_idx * 1013 + 7}
                stride = 1
                for key in matrix_keys:
                    vals = matrix[key]
                    ruleset_params[key] = vals[(i // stride) % len(vals)]
                    stride = max(1, stride * min(len(vals), 3))

                # First 30 flagship games across pillars are 100% free tier (zero ads forever)
                is_free = (i == 0) or (global_idx <= 30)

                # Difficulty tiers customized per pillar
                if pillar_name in ("Pillar H", "Pillar I"):
                    diff_tiers = ["Calm", "Cozy", "Playful"]
                else:
                    diff_tiers = ["Casual", "Club", "Master", "Endless"]

                entry = {
                    "id": game_id,
                    "title": candidate,
                    "original_mechanic_tag": mech,
                    "engine_id": engine_id,
                    "dimension": eng["dimension"],
                    "category": category,
                    "sub_genre": eng["sub_genre"],
                    "player_count": eng["player_count"],
                    "avg_session_sec": eng["avg_session_sec"],
                    "difficulty_tiers": diff_tiers,
                    "ruleset_params": ruleset_params,
                    "theme_pack": THEME_PACKS[(global_idx + i) % len(THEME_PACKS)],
                    "audio_stem_id": eng["audio_stem_id"],
                    "is_free_tier": is_free,
                    "pillar": pillar_name,
                }
                catalog.append(entry)
                global_idx += 1
                pillar_entries += 1

        assert pillar_entries == pillar_spec["target_count"], (
            f"{pillar_name} mismatch: {pillar_entries} != {pillar_spec['target_count']}"
        )

    assert len(catalog) == 5000, f"Expected 5000 games, got {len(catalog)}"
    assert len(used_titles) == 5000, f"Expected 5000 unique titles, got {len(used_titles)}"
    assert len(used_ids) == 5000, f"Expected 5000 unique IDs, got {len(used_ids)}"
    return catalog


def main() -> None:
    root = Path(__file__).resolve().parent.parent
    out_dir = root / "catalog"
    out_dir.mkdir(parents=True, exist_ok=True)

    catalog = generate_5000_catalog()

    full_path = out_dir / "game_catalog.json"
    with full_path.open("w", encoding="utf-8") as f:
        json.dump(
            {
                "schema_version": "2.0.0",
                "suite_name": "Top Offline Games — Pocket Arcade",
                "total_games": len(catalog),
                "core_engines": 40,
                "audio_stems": AUDIO_STEMS,
                "zero_ads": True,
                "zero_internet_permission": True,
                "games": catalog,
            },
            f,
            indent=None,
            separators=(",", ":"),
        )

    sample_path = out_dir / "game_catalog_sample_250.json"
    with sample_path.open("w", encoding="utf-8") as f:
        json.dump(
            {
                "schema_version": "2.0.0",
                "sample_count": 250,
                "total_catalog_size": len(catalog),
                "games": catalog[:250],
            },
            f,
            indent=2,
        )

    # Pillar summary verification
    by_pillar: dict[str, int] = {}
    by_engine: set[str] = set()
    free_count = 0
    for g in catalog:
        by_pillar[g["pillar"]] = by_pillar.get(g["pillar"], 0) + 1
        by_engine.add(g["engine_id"])
        if g["is_free_tier"]:
            free_count += 1

    print(f"Generated {len(catalog)} unique, trademark-safe offline games across {len(by_engine)} core engines.")
    print(f"Free-tier games (zero ads forever): {free_count}")
    for p, cnt in sorted(by_pillar.items()):
        print(f"  {p}: {cnt}")
    print(f"Full catalog size: {full_path.stat().st_size / 1024:.1f} KB -> {full_path}")
    print(f"250-entry sample : {sample_path.stat().st_size / 1024:.1f} KB -> {sample_path}")


if __name__ == "__main__":
    main()
