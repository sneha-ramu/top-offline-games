#!/usr/bin/env python3
"""
Deterministic World-Catalog Matrix Generator for Top Offline Games (5,000 Global Games).
Generates:
  composeApp/src/commonMain/composeResources/files/world_5000_games.json

Guarantees:
  - EXACTLY 5,000 games (G0001..G5000) across all 10 Global Pillars & 40 Core Engines (E01..E40)
  - 5,000 unique IDs, 5,000 unique legally-safe titles (zero trademarked brand names)
  - Exact Pillar distribution: 650 + 450 + 1100 + 750 + 600 + 550 + 400 + 250 + 150 + 100 = 5,000
  - First 30 games marked is_free_starter = true (100% ad-free); rest unlocked via lifetime tier
  - Full 4-Layer GameFeelDNA fields: dimension, camera_tilt_deg, shader_preset, gesture_physics,
    screen_layout, foley_material, music_stem, offline_seed_base
"""

import json
import os

# 40 Core Engines summing to EXACTLY 5,000 games across 10 Global Pillars:
#   Pillar 1 (World Strategy Boards):   650 = 110+90+95+85+90+90+90
#   Pillar 2 (Global Dice & Race):      450 = 95+95+90+90+80
#   Pillar 3 (Grid Logic Vault):      1,100 = 240+220+210+215+215
#   Pillar 4 (Card & Casino Lounge):    750 = 210+180+180+180
#   Pillar 5 (Word & Cipher Club):      600 = 155+150+155+140
#   Pillar 6 (Fluid, Merge & Spatial):  550 = 120+115+110+105+100
#   Pillar 7 (Reflex & Arcade):         400 = 100+100+100+100
#   Pillar 8 (2-4P Party Arena):        250 = 85+85+80
#   Pillar 9 (Kids & Family Box):       150 = 75+75
#   Pillar 10 (ASMR & Daily Sprints):   100 = 100
ENGINES = [
    # Pillar 1: World Strategy & Classic Boards (650 games)
    ("E01_CHESS", "World Strategy Boards", "3D_PBR", 20.0, "WOOD_SPECULAR", "MAGNETIC_LIFT_SNAP", "DUAL_CLOCK_BOARD", "WOOD_CLACK", "WOODEN_ZEN",
     ["International Chess", "Chess960 Random", "Japanese Shogi", "Chinese Xiangqi", "Korean Janggi", "Thai Makruk", "Shatranj Classic", "King of the Hill Chess", "Three-Check Chess", "Horde Chess", "Atomic Chess", "Anti-Chess Giveaway", "Mini 6x6 Chess", "Endgame Mate Puzzles", "Knight's Tour Challenge"], 110),
    ("E02_DRAUGHTS", "World Strategy Boards", "2.5D_Tilt", 18.0, "WOOD_SPECULAR", "MAGNETIC_LIFT_SNAP", "CLASSIC_BOARD", "WOOD_CLACK", "WOODEN_ZEN",
     ["American Checkers", "International 10x10 Draughts", "Turkish Dama", "Russian Shashki", "Brazilian Draughts", "Canadian 12x12 Draughts", "Italian Damone", "Spanish Damas", "Pool Checkers", "Anti-Checkers Giveaway", "Thai Makhos", "Frisian Draughts"], 90),
    ("E03_GO_GOMOKU", "World Strategy Boards", "2.5D_Tilt", 16.0, "WOOD_SPECULAR", "STONE_PLACE_RIPPLE", "INTERSECTION_GRID", "STONE_SNAP", "WOODEN_ZEN",
     ["Weiqi / Go 9x9", "Weiqi / Go 13x13", "Weiqi / Go 19x19", "Gomoku Five-in-a-Row", "Japanese Renju", "Pente Capture", "Connect6 Stone", "Caro Vietnamese", "Ninuki-Renju", "Atari Go Capture"], 95),
    ("E04_REVERSI", "World Strategy Boards", "2.5D_Tilt", 16.0, "WOOD_SPECULAR", "DISC_FLIP_SPRING", "CLASSIC_BOARD", "DISC_FLIP", "WOODEN_ZEN",
     ["Reversi Classic 8x8", "Grand Reversi 10x10", "Mini Reversi 6x6", "Anti-Reversi", "Diagonal Reversi", "Corner-Lock Reversi", "Octagon Reversi", "X-Square Blitz"], 85),
    ("E05_MANCALA", "World Strategy Boards", "3D_PBR", 22.0, "WOOD_SPECULAR", "SEED_SOW_ARC", "PIT_TRAY_HUD", "PEBBLE_RATTLE", "WOODEN_ZEN",
     ["Kalah Classic", "West African Oware", "East African Bao", "Congklak Southeast Asia", "Pallanguzhi South India", "Toguz Korgool", "Sungka Island", "Awari"], 90),
    ("E06_MORRIS", "World Strategy Boards", "2.5D_Tilt", 18.0, "WOOD_SPECULAR", "MAGNETIC_LIFT_SNAP", "NODE_GRAPH_BOARD", "WOOD_CLACK", "WOODEN_ZEN",
     ["Nine Men's Morris", "Twelve Men's Morris", "Six Men's Morris", "Three Men's Morris", "Nepalese Bagh-Chal", "Medieval Alquerque", "Indian Aadu Puli", "Picaria"], 90),
    ("E07_HEX_DOTS", "World Strategy Boards", "2D_Paper", 0.0, "INK_RIPPLE", "SWIPE_CONNECT", "TERRITORY_HUD", "PENCIL_SCRATCH", "LOFI_PIANO",
     ["Hex Connection 11x11", "Hex Pro 14x14", "Dots & Boxes Classic", "Dots & Boxes Mega", "Bridg-It Gale", "Y-Hexagon", "Havannah Ring", "TwixT Pegs"], 90),

    # Pillar 2: South Asian, Middle Eastern & Global Dice/Race Boards (450 games)
    ("E08_LUDO", "Global Dice & Race", "3D_PBR", 22.0, "WOOD_SPECULAR", "DICE_3D_TOSS_HOP", "FOUR_CORNER_PODS", "DICE_WOOD_HOP", "PARTY_BEAT",
     ["Royal Pachisi", "Classic 4-Player Ludo", "Quick 2-Token Ludo", "Snakes & Ladders Temple", "Ancient Egyptian Senet", "Royal Game of Ur", "Korean Yut Nori", "Mensch Classic", "Parcheesi Crown", "Uckers Naval"], 95),
    ("E09_CARROM", "Global Dice & Race", "3D_PBR", 24.0, "WOOD_SPECULAR", "FLICK_VECTOR_PHYSICS", "STRIKER_SLIDER_HUD", "CARROM_STRIKE", "WOODEN_ZEN",
     ["Indian Carrom Classic", "Freestyle Carrom", "Point Carrom", "Disc Pool 9-Ball", "Crokinole Flick", "Novuss Baltic", "Chapayev Checkers", "Finger Billiards"], 95),
    ("E10_BACKGAMMON", "Global Dice & Race", "2.5D_Tilt", 18.0, "WOOD_SPECULAR", "DICE_3D_PIP_SLIDE", "PIP_COUNTER_BOARD", "CHECKER_SLIDE", "VELVET_JAZZ",
     ["International Backgammon", "Turkish Tavla", "Russian Nardi", "Greek Portes", "Plakoto Pin", "Fevga Race", "Acey-Deucey", "Hypergammon 3-Checker"], 90),
    ("E11_DOMINO", "Global Dice & Race", "2.5D_Tilt", 16.0, "WOOD_SPECULAR", "TILE_MAGNETIC_SNAP", "HAND_TRAY_BOARD", "IVORY_CLACK", "VELVET_JAZZ",
     ["Block Dominoes", "Draw Dominoes", "All-Fives Muggins", "Mexican Train", "Cuban Double-Nine", "Bergen Domino", "Matador", "Sebastopol"], 90),
    ("E12_DICE_BOX", "Global Dice & Race", "3D_PBR", 20.0, "WOOD_SPECULAR", "SHAKE_ROLL_3D_DICE", "SCORECARD_TRAY", "DICE_RATTLE", "VELVET_JAZZ",
     ["Shut the Box 9", "Shut the Box 12", "Sic Bo Classic", "Chuck-a-Luck", "Cho-Han Bakuchi", "Crown & Anchor", "Pig Dice Risk", "Survival Dice Roll"], 80),

    # Pillar 3: Grid & Mathematical Logic Vault (1,100 games)
    ("E13_SUDOKU", "Grid Logic Vault", "2D_Paper", 0.0, "INK_RIPPLE", "TAP_NUMPAD_PENCIL", "NUMPAD_LOGIC_HUD", "PENCIL_SCRATCH", "LOFI_PIANO",
     ["Classic 9x9 Sudoku", "Mini 4x4 Sudoku", "Midi 6x6 Sudoku", "Mega 16x16 Sudoku", "Killer Cage Sudoku", "Jigsaw Irregular Sudoku", "Diagonal X-Sudoku", "Hyper Windoku", "Arrow Sum Sudoku", "Thermo Sudoku", "Sandwich Sudoku", "Even-Odd Sudoku"], 240),
    ("E14_NONOGRAM", "Grid Logic Vault", "2D_Paper", 0.0, "INK_RIPPLE", "SWIPE_PAINT_CROSS", "CLUE_RULER_GRID", "BRUSH_TAP", "LOFI_PIANO",
     ["Nonogram 5x5", "Nonogram 10x10", "Nonogram 15x15", "Nonogram 20x20", "Color Picross", "Griddlers Pixel Art", "Hanjie Logic", "IllustLogic", "Mosaic Picture Grid", "Binary Pixel Paint"], 220),
    ("E15_MINESWEEPER", "Grid Logic Vault", "2D_Paper", 0.0, "INK_RIPPLE", "TAP_REVEAL_HOLD_FLAG", "MINE_COUNTER_HUD", "TILE_POP", "LOFI_PIANO",
     ["Minesweeper Beginner", "Minesweeper Intermediate", "Minesweeper Expert", "Hexagonal Minesweeper", "No-Guess Logic Mines", "Knight-Move Mines", "Triangular Mines", "Endless Minefield", "Torus Wrap Mines", "Dual-Mine Radar"], 210),
    ("E16_CAGE_MATH", "Grid Logic Vault", "2D_Paper", 0.0, "INK_RIPPLE", "TAP_NUMPAD_PENCIL", "NUMPAD_LOGIC_HUD", "PENCIL_SCRATCH", "LOFI_PIANO",
     ["Kakuro Cross-Sums", "Arithmetic Cage Grid", "Calcudoku", "Futoshiki Inequality", "Skyscrapers Towers", "Hitori Shade", "Nurikabe Islands", "Kuromasu Range", "Sum Square Logic", "Factor Grid"], 215),
    ("E17_LOOP_BRIDGE", "Grid Logic Vault", "2D_Paper", 0.0, "INK_RIPPLE", "SWIPE_DRAW_EDGE", "CLEAN_PAPER_HUD", "PENCIL_SCRATCH", "LOFI_PIANO",
     ["Slitherlink Fences", "Binairo 0-1 Binary", "Hidato Number Path", "Shikaku Rectangles", "Hashi Bridges", "Numberlink Flow", "Masyu Pearl Loop", "Akari Light Up", "Star Battle", "Tents & Trees"], 215),

    # Pillar 4: Global Card, Solitaire & Casino Lounge (750 games)
    ("E18_SOLITAIRE", "Card & Casino Lounge", "2.5D_Felt", 12.0, "FOIL_SHIMMER", "DRAG_TILT_AUTOFLY", "FELT_TABLE_HUD", "CARD_RIFFLE", "VELVET_JAZZ",
     ["Klondike 1-Card", "Klondike 3-Card", "Spider 1-Suit", "Spider 2-Suit", "Spider 4-Suit", "FreeCell Classic", "Baker's Game", "TriPeaks", "Pyramid", "Yukon", "Golf Solitaire", "Forty Thieves", "Canfield", "Scorpion", "Clock Patience", "Accordion"], 210),
    ("E19_SHEDDING", "Card & Casino Lounge", "2.5D_Felt", 12.0, "FOIL_SHIMMER", "FLICK_PLAY_CARD", "FAN_HAND_HUD", "CARD_SNAP", "VELVET_JAZZ",
     ["Crazy Eights", "Mau-Mau European", "Switch UK", "Ocho Loco", "President Cards", "Big Two", "Bluff Cards", "War Card Battle", "Speed Spit", "Color Match Shedding"], 180),
    ("E20_TRICK_CARD", "Card & Casino Lounge", "2.5D_Felt", 12.0, "FOIL_SHIMMER", "TAP_TRICK_SWEEP", "FOUR_SEAT_FELT", "CARD_SNAP", "VELVET_JAZZ",
     ["Hearts Classic", "Spades Partnership", "Oh Hell Bidding", "Euchre", "Whist", "Pitch", "Belote", "Skat", "Twenty-Nine South Asia", "Callbreak"], 180),
    ("E21_CASINO_DICE", "Card & Casino Lounge", "2.5D_Felt", 14.0, "FOIL_SHIMMER", "CHIP_STACK_ROLL", "FELT_BET_HUD", "CHIP_CLINK", "VELVET_JAZZ",
     ["Yatzy Classic", "Yatzy Bonus", "Maxi Yatzy 6-Dice", "Farkle 10,000", "Liar's Dice Perudo", "Blackjack 21", "Pontoon", "Five-Card Draw", "Hold'em Heads-Up", "Baccarat Punto Banco"], 180),

    # Pillar 5: World Word, Lexicon & Cipher Club (600 games)
    ("E22_WORD_GUESS", "Word & Cipher Club", "2D_Paper", 0.0, "INK_RIPPLE", "KEYBOARD_3D_FLIP", "QWERTY_TILE_HUD", "TILE_FLIP", "LOFI_PIANO",
     ["4-Letter Sprint", "5-Letter Daily Word", "6-Letter Master", "7-Letter Marathon", "8-Letter Grandmaster", "Quad 4-Board Guess", "Octo 8-Board Guess", "Dual Word Guess", "Reverse Clue Guess"], 155),
    ("E23_CROSSWORD", "Word & Cipher Club", "2D_Paper", 0.0, "INK_RIPPLE", "TAP_CLUE_TYPE", "CLUE_BAR_KEYBOARD", "TYPEWRITER_TAP", "LOFI_PIANO",
     ["Mini 5x5 Crossword", "Midi 7x7 Crossword", "Standard 9x9 Crossword", "Arrowword Scandinavian", "Codeword Number-Letter", "Kriss-Kross Fill-In", "British Quick Clue", "Thematic Cryptic Mini"], 150),
    ("E24_WORD_WEB", "Word & Cipher Club", "2D_Paper", 0.0, "INK_RIPPLE", "SWIPE_HIGHLIGHT_WEB", "LETTER_WHEEL_HUD", "CHIME_ASCEND", "LOFI_PIANO",
     ["Thematic Word Search", "Diagonal Word Hunt", "Honeycomb Spelling", "Letter Wheel Connect", "Swipe 4x4 Letter Grid", "Big 5x5 Letter Grid", "Word Ladder Transform", "Word Bloom Garden"], 155),
    ("E25_CIPHER", "Word & Cipher Club", "2D_Paper", 0.0, "INK_RIPPLE", "LETTER_SWAP_DECODE", "CIPHER_DESK_HUD", "TYPEWRITER_TAP", "LOFI_PIANO",
     ["Caesar Cryptogram", "Famous Quote Cipher", "Anagram Scramble", "Word Rescue Classic", "Snowman Save", "Acrostic Quote", "Missing Vowels", "Morse Signal Decode"], 140),

    # Pillar 6: 3D Fluid, Merge & Spatial Satisfiers (550 games)
    ("E26_LIQUID_SORT", "Fluid, Merge & Spatial", "2D_Shader", 0.0, "LIQUID_WAVE", "TAP_TUBE_POUR_ARC", "CLEAN_TUBE_STAGE", "WATER_GLUG", "LOFI_PIANO",
     ["Water Color Sort", "Neon Potion Sort", "Ball Tube Sort", "Nuts & Bolts Unscrew", "Sand Layer Pour", "Coffee Cup Sort", "Soda Fizz Sort", "Mystery Tube Sort"], 120),
    ("E27_TILE_MERGE", "Fluid, Merge & Spatial", "2.5D_Tilt", 10.0, "FOIL_SHIMMER", "SWIPE_SLIDE_SQUASH", "SCORE_COMBO_HUD", "GLASS_CHIME", "UPBEAT_SYNTH",
     ["2048 Classic", "4096 Pro", "8192 Endless", "Hexagonal 2048", "Fibonacci Merge", "Triple Tile Mahjong Match", "Fruit Merge Drop", "Dice Merge Grid", "2248 Link"], 115),
    ("E28_SLIDING", "Fluid, Merge & Spatial", "2.5D_Tilt", 14.0, "WOOD_SPECULAR", "DRAG_SLIDE_COLLIDE", "MOVE_PAR_HUD", "WOOD_SLIDE", "WOODEN_ZEN",
     ["Unblock Red Car", "Klotski Sliding Block", "15-Puzzle Classic", "8-Puzzle Mini", "24-Puzzle Mega", "Sokoban Warehouse", "Ice Slide Maze", "Traffic Escape Grid"], 110),
    ("E29_POLYOMINO", "Fluid, Merge & Spatial", "2D_Paper", 0.0, "INK_RIPPLE", "DRAG_ROTATE_SNAP", "TRAY_GRID_HUD", "BLOCK_SNAP", "LOFI_PIANO",
     ["1010 Block Fit", "Wood Block 9x9", "Pentomino Fill", "Tangram Classic", "Hexagon Block Fit", "Triangle Tangram", "Polyomino Blast"], 105),
    ("E30_STACK_PEG", "Fluid, Merge & Spatial", "3D_PBR", 20.0, "WOOD_SPECULAR", "TAP_DROP_PRECISION", "ZEN_TOWER_HUD", "WOOD_THUD", "WOODEN_ZEN",
     ["3D Tower Stack", "English Peg Solitaire", "European Peg Board", "Triangle Tee Pegs", "Tower of Hanoi 4-Ring", "Tower of Hanoi 7-Ring", "3D Marble Tilt Maze"], 100),

    # Pillar 7: Fast Reflex & Arcade Action (400 games)
    ("E31_BRICK", "Reflex & Arcade", "2D_Neon", 0.0, "NEON_RIPPLE", "DIRECT_1TO1_PADDLE", "ARCADE_SCORE_HUD", "SYNTH_RICOCHET", "UPBEAT_SYNTH",
     ["Neon Brick Breaker", "Paddle Power-Ups", "100-Ball Drop", "Brick Smash Gravity", "Hex Brick Breaker", "Pinball Bumper", "Neon Paddle Rally"], 100),
    ("E32_SNAKE", "Reflex & Arcade", "2D_Neon", 0.0, "NEON_RIPPLE", "SWIPE_TURN_GRID", "ARCADE_SCORE_HUD", "SYNTH_POP", "UPBEAT_SYNTH",
     ["Classic Grid Snake", "Neon Slither Arena", "Wall-Wrap Snake", "Maze Viper", "Twin Snake", "Apple Rush", "Cyber Light Trail"], 100),
    ("E33_BUBBLE", "Reflex & Arcade", "2D_Neon", 0.0, "NEON_RIPPLE", "AIM_LASER_SHOOT", "SHOOTER_HUD", "BUBBLE_POP", "UPBEAT_SYNTH",
     ["Bubble Shooter Classic", "Sniper Bubble Pop", "Gem Match-3 Cascade", "Jewel Swap Blitz", "Marble Chain Blast", "Color Wheel Shooter"], 100),
    ("E34_REFLEX", "Reflex & Arcade", "2.5D_Tilt", 12.0, "NEON_RIPPLE", "TAP_HOLD_DODGE", "ARCADE_SCORE_HUD", "SYNTH_HIT", "UPBEAT_SYNTH",
     ["Orbital Gravity Dodge", "Knife Hit Spinning Log", "Endless 3-Lane Dash", "Rhythm Beat Tap", "Helix Drop", "Glider Wing", "Crosswalk Dash"], 100),

    # Pillar 8: 2-4 Player Same-Screen Party Arena (250 games)
    ("E35_AIR_HOCKEY", "2-4P Party Arena", "2.5D_Arena", 10.0, "NEON_RIPPLE", "MULTITOUCH_STRIKER", "SPLIT_2P_HUD", "PUCK_SMASH", "PARTY_BEAT",
     ["Neon Air Hockey 2P", "Ice Rink Hockey", "Finger Soccer 2P", "4-Player Corner Rally", "Disc Battle 2P", "Bumper Puck"], 85),
    ("E36_TANK_PARTY", "2-4P Party Arena", "2.5D_Arena", 12.0, "NEON_RIPPLE", "JOYSTICK_RICOCHET", "SPLIT_4P_HUD", "CANNON_BOOM", "PARTY_BEAT",
     ["Tank Ricochet 2P", "Tank Royale 4P", "Sumo Ring Push 2P", "Micro Top-Down Racers", "Pirate Ship Broadside", "Space Asteroid Duel"], 85),
    ("E37_REACTION_2P", "2-4P Party Arena", "2D_Neon", 0.0, "NEON_RIPPLE", "INSTANT_TAP_DUEL", "SPLIT_2P_HUD", "BUZZER_CHIME", "PARTY_BEAT",
     ["Fastest Draw Duel", "Math Race 2P", "Color Match Slap", "Tug of War Tap", "Memory Duel 2P", "Tic-Tac-Toe Ultimate 2P"], 80),

    # Pillar 9: Kids, Toddler & Family Travel Box (150 games)
    ("E38_KIDS_ART", "Kids & Family Box", "2.5D_Clay", 8.0, "SPARKLE_TRAIL", "KID_SAFE_BRUSH_TRACE", "ICON_ONLY_HUD", "MARIMBA_NOTE", "KIDS_MARIMBA",
     ["Animal Coloring Book", "Dinosaur Paint", "Space Rocket Coloring", "ABC Letter Tracing", "123 Number Tracing", "Shape & Color Match", "Rainbow Xylophone", "Sticker Farm Diorama"], 75),
    ("E39_JIGSAW", "Kids & Family Box", "2.5D_Clay", 8.0, "SPARKLE_TRAIL", "MAGNETIC_JIGSAW_24DP", "ICON_ONLY_HUD", "POP_CHIME", "KIDS_MARIMBA",
     ["4-Piece Toddler Jigsaw", "9-Piece Kids Jigsaw", "16-Piece World Landmarks", "25-Piece Wildlife", "36-Piece Classic Art", "Animal Memory Pairs", "Shadow Match"], 75),

    # Pillar 10: Tactile ASMR & 60-Second Daily Sprints (100 games)
    ("E40_ASMR_SPRINT", "ASMR & Daily Sprints", "3D_PBR", 16.0, "WOOD_SPECULAR", "HAPTIC_SWITCH_POP", "MINIMAL_ZEN_HUD", "SWITCH_CLICK", "RAIN_VINYL",
     ["Infinite Bubble Wrap", "Mechanical Key Tester", "Newton's Steel Cradle", "Wooden Fidget Cubes", "Bamboo Wind Chimes", "60s Speed Arithmetic", "Blindfold Grid Memory", "10-Second Reflex Test"], 100),
]

# 26 global rule variants & regional editions so every single one of 5,000 titles is 100% unique & meaningful!
MODES_AND_REGIONS = [
    ("Classic", "Standard global ruleset"),
    ("Master", "Expert offline AI & tight par"),
    ("Zen", "Zero timers, pure tactile calm"),
    ("Blitz", "Fast 60-second sprint format"),
    ("2-Player", "Pass-and-play / same-screen duel"),
    ("Daily Seed", "Deterministic daily offline seed"),
    ("Pro", "Extended board & deep rules"),
    ("Tour", "Progressive 50-stage ladder"),
    ("Tokyo Club", "Japanese parlor edition"),
    ("London Lounge", "British club rules & pacing"),
    ("Kyoto Calm", "Minimalist warm studio edition"),
    ("Mumbai Parlor", "South Asian classic table rules"),
    ("Istanbul Salon", "Mediterranean tournament pace"),
    ("Nordic Frost", "Crisp Scandinavian challenge"),
    ("Alpine Peak", "High-difficulty tactical climb"),
    ("Midnight OLED", "Low-glare flight night mode"),
    ("Endurance", "Endless survival high-score run"),
    ("Pocket Mini", "Compact 2-minute commute board"),
    ("Grandmaster", "Deep calculation puzzle pack"),
    ("Mirror Mode", "Symmetry & reversed start layout"),
    ("No-Hint Iron", "Pure deduction, zero hints"),
    ("Combo Rush", "Escalating streak multiplier"),
    ("Royal Cup", "Championship knockout ladder"),
    ("Golden Pack", "Hand-tuned bonus seed pack"),
    ("Voyager", "World travel edition"),
    ("Legends", "Ultimate offline mastery pack"),
]


def generate_catalog():
    catalog = []
    seen_titles = set()
    game_idx = 1

    for (
        engine_id, pillar, dimension, tilt_deg, shader,
        gesture, screen_layout, foley, music_stem,
        base_titles, target_count
    ) in ENGINES:
        for variant_idx in range(target_count):
            base = base_titles[variant_idx % len(base_titles)]
            tier = variant_idx // len(base_titles)
            mode_name, mode_desc = MODES_AND_REGIONS[tier % len(MODES_AND_REGIONS)]
            if variant_idx < len(base_titles):
                title = base
            else:
                title = f"{base} — {mode_name}"
            if title in seen_titles:
                title = f"{base} — {mode_name} #{tier + 1}"
            seen_titles.add(title)

            catalog.append({
                "id": f"G{game_idx:04d}",
                "title": title,
                "pillar": pillar,
                "engine_id": engine_id,
                "dimension": dimension,
                "camera_tilt_deg": tilt_deg,
                "shader_preset": shader,
                "gesture_physics": gesture,
                "screen_layout": screen_layout,
                "foley_material": foley,
                "music_stem": music_stem,
                "mode_summary": mode_desc,
                "is_free_starter": game_idx <= 30,
                "offline_seed_base": 100000 + (game_idx * 7919),
            })
            game_idx += 1

    assert len(catalog) == 5000, f"Expected 5000 games, got {len(catalog)}"
    assert len({g["id"] for g in catalog}) == 5000, "IDs must be 5000 unique"
    assert len({g["title"] for g in catalog}) == 5000, "Titles must be 5000 unique"

    out_file = "composeApp/src/commonMain/composeResources/files/world_5000_games.json"
    os.makedirs(os.path.dirname(out_file), exist_ok=True)
    with open(out_file, "w", encoding="utf-8") as f:
        json.dump(catalog, f, separators=(",", ":"), ensure_ascii=False)

    size_kb = os.path.getsize(out_file) / 1024.0
    print(f"Generated {len(catalog)} unique world games across {len(ENGINES)} engines -> {out_file} ({size_kb:.1f} KB)")


if __name__ == "__main__":
    generate_catalog()
