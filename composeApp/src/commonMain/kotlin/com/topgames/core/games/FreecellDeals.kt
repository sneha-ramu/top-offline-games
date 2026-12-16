package com.topgames.core.games

/**
 * FreeCell deals (seeds for [Cards.shuffled]) that a solver has won, easiest first. Made by CardDealsMaker in the tests.
 */
object FreecellDeals {
    private fun read(t: String) = t.split(" ").map { it.toInt(36) }.toIntArray()
    val all = read(
        "5d t6 ft 8i di w9 9c jv o2 w4 i9 uw i qk 2h 7x 8x kr l4 ah m3 sn 2z ix mq j2 6d cf p5 lh 3k 9p jy eq 5s cs jp sd 63 dk a9 eg bw cl x6 e4 hj k5 sv m6 sm 8f gi uy ps 2t ns fk r9 7p 8" +
        "n 87 ao gg wa j3 pq 9j 6q nr rg 77 e9 sy v4 en al r2 fq k4 a7 gc jr dg 1i jl dj 28 jk at 19 5n d8 ez o7 nq p0 5h nl kz j1 ht n1 7g 1s oz tl mn 60 80 if l7 k2 3a nc fl kj ig lj 12 s" +
        "3 eu nn 7e ok w1 pe 8a dn kw ts dr 59 95 w3 5o jw u7 kn p 4n z 8d fn v0 ne j8 m9 5 hp 1z kh hn ct d4 10 le us 11 5a 1v hs pm 47 gt kl so x ur s8 vd sh mh ea 8v 6s 1g 1n 5r io ki q6" +
        " fp l5 cz eo vc 4v op ul vq s7 3x az vz 46 fj sw 6r t8 lf o0 ge lr ab ca kv lo sb 7s g9 ky px 9d gn n5 hb 4b 7l bg pl ml u9 qv fc bm kf td tk 5m 79 bt d0 l6 th js n7 1e 93 hi lu my" +
        " cd 4z by ck g3 9r qs x4 ot pv u8 r4 au lt mr a4 n8 9u cg j9 lc 91 kt rn og 53 gd va v5 lp 7r ih t0 9x cm wo o1 tn ro dy 2r cr fr kb ng pa fe x7 m8 4q fv xc 1q fi em f0 t 75 wg 5j " +
        "cw r1 s 72 x5 5c 7a 9g wt 14 f7 3s 74 o4 a5 os t5 q7 mc de 51 3h 4j d5 p7 uo mm v1 e0 mu s4 ds m1 u s1 a6 es vw mg qt 1o uu b3 g2 tm 6 p1 wh 2n tp 27 64 i1 pc vx 2b bj eb 42 od hl " +
        "ja 31 f1 pz qh qj 6i wq k hr 13 3w 8b ap 9l 2w e1 hy k7 1p 23 bu o6 9k mo pb wv hg 6c mv w6 ek lk sj fx aj 65 rq gv 1y 5q dt 52 g0 uv tv ms 4h hk 6l su kq wl 39 f6 fw lb ey tx h gu" +
        " tg x9 x0 5i ww ay am gp oh fm 4 pr 86 dx n 4y ni bc ka o5 dq 37 1k 8z of ve bz ci in nw ko 3t 76 cx ug 96 iq ll pi nt w7 ou 67 v8 ov 7j im na j ad no v3 4w r8 fo ld f4 tw jh jo vu" +
        " m5 be 73 n4 6w p8 2q 8w h8 6u 1u 6f il gq rv 2v wx 9m d1 gj qq 5e hc vp t2 97 j7 8s g7 r6 l1 uq bx 22 34 v6 j5 vl gy m0 hu la km gz o ee ks v9 uh 89 7o 6t 4a bf rd s2 om xa nm 9t " +
        "ow pp 41 q2 ui 57 o3 1w 5g ff 6p hw l9 4o 8y nj 40 wn 78 83 7b e6 ls it up uc 3i wc 5z b7 2j x3 45 7z 32 bp pj bd ra ce 7f h6 ju ss fh tz v2 qr q8 qg v 26 dl pu h9 ox ik 7 h7 f2 gr" +
        " mp ti 90 x8 1m kp k8 tc 50 wz sg 70 b1 5w 4s 94 vm 9e um py b2 ic ws 9i dc qo kg 17 to ta lq qi c4 h4 ud q 2s ch b5 3j rh 21 i4 fg pt 2e 2 dh d aw ir cu wi i2 vv i8 qb sp li l2 36" +
        " 3y d9 re 2x 8h wp c t4 d7 qf 55 lz oi 8g uj 8m 58 bn 84 b0 je rx 1h 29 pg t3 88 ib 66 6m dm h3 qy 25 a2 si 35 3 qd e8 92 6n 7q k9 7w ai nk er wf f5 s0 f 61 ex vj 8o wu on ed b9 bl" +
        " 4k s5 qw q3 3d 9v 7h 3l cv ia jz 2m nd vb pf j4 38 u0 qn 6o wk nx 5x ua 9y qe b6 8j cn ql rb 18 u6 ho mb 16 4e rk p3 q5 lx 5y 8t rj 9f gh 2p kd c0 e2 fb iw rf j0 pd g1 k0 el g5 p2" +
        " rr tj 2a lv sk f3 ri 7m 1l oa ob qm ue v7 vk k3 ga 1f kc bq bb l3 4x fy x2 un ba br qx 3r g p6 2k 8q ly ak ii n0 1x 8k 4i c2 c1 2o ph wd vt vo n2 hm xb 3f mw eh 9h m4 we 3u 5l i3 " +
        "x1 ku wm db oo sl aq a tq 82 jm nv wj 56 bs pk s9 1b a3 st 8e 99 5t j6 7n l e gb cc 6b u5 4t cp o8 rp sz 4d mt jx ru pn oq rw q9 4l 2u 5u mi 6g k6 dp vg nb fu jg gw ei go ji 2f d6 " +
        "9b vh 3b 9s ij u3 id qz t7 tu or gm h0 dw 44 20 1t mj b ax me 3g 5f u4 7y md 3v 48 7v 6j 8c u1 ut ef 1c sx 7u 43 sa w2 n3 gk dd m2 sq qa k1 do g8 n9 jt av 3n hd cq 6v fd 6x 54 po o" +
        "e 6z hf dv q1 gl 9n n6 9w fs vr nf 49 r0 lw jc ac w0 uk l8 3o 6a tr 15 vy 7c jd b4 af p9 c7 nh as iu y a8 68 gx bo hv ar dz jn ma sf 2i is 5k h5 e5 vn mk kx q4 lm oy nu ha ln 3p 4f" +
        " jq ae 3q 7i nz te ny qp e3 co 5p jj tt wy sc u2 he 8l c9 iz ke uf ol g4 4u 8 8r pw mf rm ep r3 wb ev 81 m mx f8 rz 4m iv i0 qc ie cj 33 g6 8u ty ec ag 1d 6h 3e cy vs 85 lg r7 cb r" +
        "5 5v w5 c6 4c fz e7 2d se 2c h2 1j a1 et 2y w 9q du 5b fa rl i5 ej ip w8 o9 2g aa 3z rs ux 1a hh 24 an rt q0 uz m7 jf gf 7t i6 71 ew tb 1r t1 c8 kk 9 da 2l bh ry df hx t9 62 d2 3c " +
        "c3 6k 7k 8p vi 7d i7 d3 sr 98 bk a0 qu mz 30 6e tf ub l0 b8 rc oc 9a 9z 9o gs iy oj f9 s6 r jb np 4p 4r 3m 69 6y"
    )
}
