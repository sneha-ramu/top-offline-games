package com.topgames.core.games

/**
 * Yukon deals (seeds for [Cards.shuffled]) that a solver has won, easiest first. Made by YukonTest.makeDeals.
 */
object YukonDeals {
    private fun read(t: String) = t.split(" ").map { it.toInt(36) }.toIntArray()
    val all = read(
        "2q py 9g 2v 8d 71 hb bi bt 51 rf 1d 83 qz 41 hl 48 kv oe ox o0 nm 39 3g 9n 8q 94 hw li 6h 4k dn 3h ov 3n 49 3c at my gt 8h 2l 8e e1 8o 3o qi 3u 5t jx w oi 4e 2k dj f0 br lm iu mz 7" +
        "2 2t kn mm qb ce l8 cq dy jz ax ig od 6j do cn h0 88 b7 k4 mj 6y lv ly 3e qn qv 9y fd l5 c5 m5 mv 5f k9 a3 9h 21 4m 11 oz gm l2 95 10 4u 7l nc 7t o6 qx 1 gd iv f4 rc 1n lk b2 iw h6" +
        " ac 2m nz kd 4h dt m7 cg ky 34 4r qf e0 75 8k 3k ia 8m p4 b0 bz lb g2 hx 98 3p ez 9b 9w hk 2w f2 ht h9 mq fg qa 22 fk gg rd ns if nh 3j no rg 6g ga p2 1k 1z nw 3i j8 cm p3 67 qt c2" +
        " 9j es cd jh l6 eb i3 hq 4n 7r r0 t 4c i9 6b e 26 9t aw pu fl it b1 im pd o i4 ou ny hr ii e9 ah j5 6 1c 7v ne 2d n0 5c c4 3a 78 80 7f pl p ji qh 2r fs hn q3 dk de 1p 6d bj dr km 4" +
        "o 4x 7m 1m bv dd 6t bl db 2c ap ea os c6 fb ch ix k0 on nq fz pf pa ci ku bp ot 50 5s fr 6w 7k bs 4t 2n 32 cl pb gn q4 en i8 43 pr lu 7u ke 8y 4y et cf 5q e6 ey 5u 3q 4v bf 99 f9 g" +
        "0 i1 p9 44 el mx 6a ph y 1g cj e8 iq ie ma cx na nf nk o4 le r3 4l ll a4 in nb aa 3w ij il cs 5x gk dc 9z 87 gq 7a q9 29 96 p6 5o 8x gy mg ra l ju p7 v 93 fx 2 2a ms 2s 4p mf ec bg" +
        " pw e4 fv o2 a5 an 30 px 9f rn 3r 9e ks mi p5 e5 9a j9 c n4 po 2o 9v d5 ik jy 9 al kk d0 a6 gf 9o g9 1t b5 1e c3 ee ip 1f 2b er h8 hu bd 3x 6k j6 7w d4 n3 1o 1r 56 qg rb ic oa 59 h" +
        "4 hv 73 6q bb 8j ct m3 ei pz om 7g 85 lj oo bm bu ro 5 3v 5a m8 g 7q c1 f5 pk ar jm kh mu rl 23 m 38 8c az jf m9 dl k8 c9 pg ps qs 16 j3 q7 91 oy 40 4z n6 90 b6 o8 ab g5 df hc eu k" +
        "p a9 gw i2 or x 1i 47 lf r7 bk 12 kg o5 8f o7 54 gx ko rj 2i fe n8 8w au hs 3b 7j co gv 1v 6u nt q6 rh 4b 55 6x 89 jw 13 eo fa 1j e2 eh h2 ol pe 3t fn 68 cy je nl 62 ao ho jj ex fy" +
        " n q ag d3 fi gh id 2g 5p av fp kc lg s 2h 5e 5v 77 7i 7o 9m ff l3 r2 d 84 8a di fq m1 nr q2 5h 5l 7p 7x dz jp lq ls 18 25 4a 4d 4q 8n 8z d9 hi jd k3 qe r 15 1l 4w e7 g4 hd i7 j4 k" +
        "5 lx 19 24 53 6i dx ek m0 o3 ok qc r8 14 4i 79 gr i6 nu 2f 66 6f 9p b9 d2 fc ge kz m4 of u 6m 7y a8 c8 gc j0 l0 oq pq i 2e 37 3f 70 7e h5 9s dv gi jr ka 52 c7 jl 6l 7c ck cp p0 bn " +
        "cr mo a0 af 8 ml cb"
    )
}
