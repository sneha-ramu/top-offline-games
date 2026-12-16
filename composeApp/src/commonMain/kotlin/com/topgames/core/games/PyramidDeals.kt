package com.topgames.core.games

/**
 * Pyramid deals (seeds for [Cards.shuffled]) that a solver has cleared, easiest first: with three, two and one pass through the pack. Made by PyramidTest.makeDeals.
 */
object PyramidDeals {
    private fun read(t: String) = t.split(" ").map { it.toInt(36) }.toIntArray()
    val three = read(
        "b m q w 11 19 1o 1r 28 2n 39 3j 3t 3u 4b 4j 4l 4n 4r 4x 52 5c 5d 5v 60 66 6n 6q 76 7d 7h 7i 7l 7m 81 8s 90 91 92 95 98 9b 9j 9u a0 a1 ac ai ak ap ar ay b4 bg bk c9 cf d5 db df di d" +
        "k dp e1 e6 ee ef en f0 f1 fc fg fs g2 ga gf gl gs h0 hm ig j4 je jg jo jq jz k2 k5 kc km kr l9 la le lj ln lq lz me mi mn n6 ne nv nw o7 oc on oq os oz p2 p3 p4 p8 p9 pc q3 q5 q7 q" +
        "e qi ql qp qu qz rb rd rr s2 sf sg sj sr sv sy t9 td th ti u1 u6 ub uk vb vd vk vm vo vp wc wj x3 x5 x7 xm yd zg zj zl zr zw zy 101 108 10g 10i 10m 11b 11g 11i 11k 11m 12h 12j 12p " +
        "12q 12r 12w 12x 12y 131 136 13f 13k 13r 13v 13w 144 145 150 154 158 15k 15x 16e 16i 16y 172 174 178 179 17b 17l 17w 180 3x lu q8 1p 7x w3 14a 2v ms n2 nh o9 pu vt 169 1k 3w c6 r9 t" +
        "k 7c 8l fi m8 tg xd 11x d7 fo ja s9 wg 177 c8 cc ch pa v0 xp z7 h 8j d6 st tj yi yz 153 6k 9v bq c2 e2 e7 he hn if ij mx xi zm 13t j5 nt qo ue z6 124 12f 13a 17z 1a 31 33 ew h9 l0 " +
        "tb tw w4 105 143 149 17o 17x y 2e 53 5e 63 gm ji k1 kv mw tl wy 15f 167 16b 82 9a 9g ce f7 kd ny op w9 yt zo 100 15e 6i 9p lm mf qb 118 11v 8 9r aw xc 11c 133 142 162 32 3i 3y 7k b" +
        "b fz mu nl 111 11z 139 14u 17e 2 n 1u 2a 2l 30 50 6u cr fy g1 i1 ke li sl sz 10f 11e 11n 12s 14h 16c 1c 7n 93 af cy f3 m1 s0 u7 us z8 10j 10p 11f 15z 9 3l 3p 4e 4v 56 7f 84 9k 9n a" +
        "q bh dc ec eq fx gq m6 nz oj pn qd r8 tm wu y4 yv 12v 12z 135 166 z 2q 35 68 6g 97 dq eb ek ep ge h6 hg ho jb kf l4 l5 lh mb mj nj nr ns o3 r5 ra rt rw sb vu x2 xr 14w 16h 18e 5s 6" +
        "f 70 71 8w 8x cp dm i3 il j0 o8 oe ph tp ug wz y2 11h 129 12g 13h 15q 15y 181 2k 47 4a 5a 5h 5j 75 hb in oh qf qy vr y9 11r 141 14f 184 10 17 59 8h 9w hw nk t3 xf yg 14t 14v 17t 2j" +
        " 4h 54 7r 7w dr lp pe rk t7 tn u5 up v1 yf 159 15o fn ju p1 pp r4 sq xg y6 yn zv 13d 182 6s 6v bo c4 g6 iv j6 s3 16g k 7z eh ry sd t1 tx we 104 173 4s 6b mt rm rz tt vf 13x 14m 14r" +
        " 16u 17a 17y 12 2h 5q 6e c0 cq gd hp is jw uq 10x 112 13o 15h x 6a 6l 7y 8e b0 h7 ib jd k4 po qm wb xu yk 13n 16s 16x 1d 2f bz fh gj lw n7 qw ru 11q 137 13l 157 15g 29 46 5p 77 az " +
        "ck cx ez fv kl nn ob pl q6 si v7 zh 11y 12t 13e 1y 3h 3q 4p 7e 9y bm fm ir k3 uf uj 188 2p 58 bv d2 i2 rg ww y8 17h 40 61 8g cj d4 ih ve wf wn 13b 13j 16f 1w 4k 5o hj q9 sc va vg v" +
        "v x4 y0 103 12n 130 17p 1j 9x bf ey hc l8 n1 p0 18g 2x e8 jy of 185 b7 y5 3 e f l o r 16 1b 1f 1g 1i 1l 1n 1z 20 24 27 2g 2m 3d 3e 3s 41 43 4f 4m 4y 4z 57 5b 5g 5i 5m 5n 5r 64 67 6" +
        "9 6x 72 73 78 7a 7g 7j 80 87 88 89 8q 8u 94 9c 9q 9s a4 a5 a6 a9 ab ag av b1 b3 b6 bs c3 cn cv d8 da dh dl dy e5 ei ej el et fa fb fd fl g8 g9 gi gn gt gv gw gz h2 hk hl hs hv hx h" +
        "y hz id ii jh jm jx ka kh ki ku kx ky l1 l2 l7 lf lo ls lt m0 m3 m9 ma mc md mk mz n4 na nf no o0 o2 o5 o6 od og oi ok om pi pj pm pv q2 qa qt r0 r1 r2 ro rq rs rx s7 sa se sn sp s" +
        "w sx ta tf to tq u3 u4 uh ui ul um un uo uu uy v4 v9 vh vn vq vw vy vz w0 w5 wa wh wi wk wq wr wt wv x0 x1 xh xj xt xx ye yl yq yx z5 zi zp zt zx 109 10e 10l 10o 10s 117 119 11d 11" +
        "p 11t 11u 121 123 125 127 128 12b 12e 12k 12m 134 13c 13q 147 14b 14c 14g 14n 15i 15l 15u 15v 16k 16p 16t 16v 176 17j 17k 17q 187 18a 18f"
    )
    val two = read(
        "39 4l 4n 4x 5v 60 7d 7h 8s 95 98 9u ar b4 cf di dp ee g2 ga ig jz k5 kc l9 ln mn p2 p9 q5 q7 qz sr th vd vm vp wj x3 zg zj 12h 12p 12q 12y 131 136 158 jq 13k 7x 5c fo gl oz 145 1p " +
        "d6 if ij op st 12f 15f 15x 1r g1 vk l0 km r8 13a 9p 9r ap aq 14u 184 gf mj nw 12j 12x 142 17l 31 66 6q 82 93 vu yi z8 91 9n dc dq f1 k2 le lz rd rr rt s2 sj td tp 11r 13h 14f 154 1" +
        "5k 16i m 7k 9g a0 ai e2 j0 oj qf qu r5 xm zv 10j 141 173 2 9j 9w 180 7m fc je qy 12v 15y 17x k ke oq wc 166 q 3u 6u 90 ch tg xp 12s 13v 182 2a 81 9k j6 q8 wz 2v 53 g6 oe r4 10x 17y" +
        " 5h 5s gm nz oh qo s9 vb 8l ay l5 ne ny pl qe tb 112 11n 137 3j 4v 76 7l 8e ez fh jd rz s0 11i 14v 167 7e 7r c0 c9 cr fz tx 111 11q 13o 14m 1c h9 kv t7 v0 pp q3 vv 29 5j gq hb yl 1" +
        "4w 16b 2p bm hw k3 k4 m6 si uf up 9 58 61 7y 9v d4 mw ve xi yv 10p 16g 3h 3y 54 c6 d7 mu qm ue wb zl 12w 13j 153 6l bv d2 gd p0 sd ww 159 1j 2x 68 cq hp ih w3 we wg xr zh 14a 16u 3" +
        " b h o r w x y 17 19 1a 1f 1i 1k 1n 1o 1u 1w 1y 1z 24 27 2f 2g 2k 2l 2n 30 32 35 3d 3e 3i 3l 3p 3q 3s 43 46 47 4e 4h 4j 4k 4r 4s 50 59 5a 5d 5e 5o 5q 5r 64 69 6b 6i 6k 6v 6x 70 71 " +
        "73 75 77 78 7c 7f 7i 7n 7w 7z 84 87 89 8g 8j 8w 92 97 9a 9c 9q 9s 9y a1 a5 a9 ag ak av aw az b0 b1 b7 bf bh bo bq c4 ce cp db df dh dk dr dy e1 e6 e8 eb ef eh et ew ey f0 f7 fg fl " +
        "fm fx fy g8 g9 ge gj gt gv gw h0 h2 h6 he hg hj hk hl hm ho hs i1 i2 ib id in is iv j4 j5 ja jg jh jo ju jy k1 ka kf kl kr ku kx l2 l4 l8 lf lj lm lo lt m0 ma mb mf mi mk mt mz n1 " +
        "n4 n6 n7 nj nk nl nr ns nv o3 o5 o6 o8 o9 ob oc of om on os p3 pa pc pe ph po pu q2 q9 ql qp qw r9 rb rk rm ro rs ru rw rx ry s3 s7 sc sf sg sl sq sv sw sy sz t3 tf ti tj tk tl tm " +
        "tn tq tt tw u1 u3 u4 u5 u7 ub ug uh uj uk um us uu uy v1 v4 vh vn vo vr vt vy w0 wa wf wh wi wk wq wv x2 x4 x5 x7 xg xh xj xu xx y0 y4 y5 y6 y9 yd ye yf yg yk yx yz zm zo zw zx zy " +
        "100 101 105 108 109 10e 10i 10l 10m 10o 117 118 119 11b 11c 11e 11g 11h 11k 11m 11p 11u 11x 121 124 129 12m 12n 12r 12t 135 139 13d 13r 13w 13x 144 14c 14h 14r 15l 15o 15q 15u 15v " +
        "15z 16e 16f 16t 16x 16y 174 176 177 178 179 17a 17e 17h 17k 17o 17q 17w 17z 181 185 187 188 18e"
    )
    val one = read(
        "th vp d6 12f 15x 9p yi 9n f1 rr 15k 9g r5 xm 3u xp ay 3j 76 k3 k4 xi 10p d7 159 we h 17 1a 1z 4j 5d 5e 5o 70 7n 92 a1 a5 b0 c4 ce ey hg iv ju k1 mf mi nl nv o9 of os p3 pc po pu ql" +
        " sl t3 tf vo x4 x7 y5 yk zy 118 11b 11c 12t 144 16e 176"
    )
}
