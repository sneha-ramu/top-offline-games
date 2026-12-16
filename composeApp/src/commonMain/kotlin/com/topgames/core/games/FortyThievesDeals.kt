package com.topgames.core.games

/**
 * Forty Thieves deals (seeds for [Cards.shuffled] of two packs) that a solver has won, easiest first: with two passes through the pack, and with one. Made by FortyThievesTest.makeDeals.
 */
object FortyDeals {
    private fun read(t: String) = t.split(" ").map { it.toInt(36) }.toIntArray()
    val two = read(
        "1 2 3 4 5 6 7 8 9 a b c d e g h i j l m n o p q r s t u v w x y z 10 11 12 13 14 15 16 17 18 19 1b 1c 1d 1e 1f 1h 1i 1j 1k 1l 1m 1n 1o 1p 1q 1r 1s 1u 1v 1w 1x 1y 1z 20 21 22 23 24 " +
        "25 27 28 29 2a 2b 2c 2d 2e 2f 2g 2h 2i 2j 2k 2l 2m 2n 2o 2p 2q 2r 2s 2t 2u 2w 2x 2y 2z 30 31 32 33 34 35 37 38 39 3a 3b 3c 3d 3e 3g 3h 3j 3k 3l 3m 3n 3o 3p 3q 3r 3s 3t 3u 3v 3w 3x " +
        "3y 3z 40 41 42 43 45 46 47 48 49 4a 4b 4c 4d 4f 4g 4h 4i 4j 4k 4l 4m 4o 4p 4q 4r 4t 4u 4v 4w 4x 4z 50 51 53 54 55 56 57 59 5a 5b 5c 5d 5e 5f 5g 5h 5i 5j 5l 5m 5n 5o 5p 5q 5r 5s 5t " +
        "5u 5v 5w 5x 5y 5z 60 61 62 63 64 65 66 67 68 69 6a 6b 6c 6d 6e 6f 6g 6h 6i 6j 6k 6l 6m 6n 6o 6q 6r 6s 6t 6u 6v 6w 6x 6z 70 71 72 73 74 75 76 78 79 7a 7b 7c 7d 7e 7f 7g 7h 7i 7j 7k " +
        "7l 7m 7n 7o 7p 7q 7r 7s 7t 7u 7v 7w 7x 7y 7z 80 81 82 83 84 85 86 87 88 89 8a 8b 8c 8d 8e 8f 8g 8h 8i 8j 8k 8m 8n 8o 8p 8q 8r 8s 8t 8u 8v 8w 8x 8y 8z 90 91 92 93 94 96 97 98 99 9a " +
        "9b 9c 9d 9e 9g 9h 9j 9k 9l 9m 9n 9o 9p 9q 9r 9s 9t 9u 9v 9w 9x 9y 9z a0 a1 a2 a3 a4 a6 a7 a8 a9 aa ab ac ae af ag ah ai aj ak al am an ao ap aq ar as at au av aw ax ay az b0 b1 b2 " +
        "b3 b4 b5 b6 b7 b8 b9 bb bc bd be bf bg bh bi bj bk bl bm bn bo bp bq br bt bu bv bw by bz c0 c1 c2 c3 c4 c5 c6 c7 c8 c9 ca cb cc cd cf cg ch ci cj ck cl cm cn co cp cq cr cs ct cu " +
        "cv cw cx cy cz d0 d1 d2 d3 d4 d5 d6 d7 d8 d9 da db dc dd de df dg dh di dj dk dl dm dn do dq dr ds dt du dv dw dx dy dz e0 e2 e3 e4 e5 e6 e7 e8 e9 ea eb ec ed ee ef eg eh ei ej ek " +
        "el em en eo ep es et eu ev ew ex ey ez f0 f1 f2 f3 f4 f5 f6 f7 f8 f9 fa fc fd fe ff fg fh fi fk fl fm fn fo fp fq fr fs ft fu fv fw fy fz g0 g1 g2 g3 g4 g5 g6 g7 g8 g9 ga gb gc gd " +
        "ge gf gg gh gi gj gk gl gm go gp gq gr gs gu gv gw gx gz h0 h1 h2 h3 h4 h5 h6 h7 h8 h9 ha hb hc he hf hg hh hi hj hl hm hn ho hp hq hr hs ht hu hv hw hx hy hz i0 i1 i2 i3 i4 i5 i6 " +
        "i7 i9 ia ib ic id ie if ig ih ii ij ik il im in io ip iq ir is it iu iw ix iy iz j0 j1 j2 j3 j5 j6 j7 j8 j9 ja jb jc jd je jf jg"
    )
    val one = read(
        "i j m s 10 13 17 1d 25 2b 2l 2o 2r 2s 2w 31 32 37 39 3d 3m 3n 3t 43 5a 5f 5h 5n 5u 5z 68 6i 84 8i 9l 9m 9r ai au b1 b8 bj bz c6 cf cp cq d4 d7 da dh e0 el eo ep fp fv g3 gb gx h5 h" +
        "b hc hg hu ie if ii in is it j2 j6"
    )
}
