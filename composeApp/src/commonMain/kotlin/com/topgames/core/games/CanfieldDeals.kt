package com.topgames.core.games

/**
 * Canfield deals (seeds for [Cards.shuffled]) that a solver has won, easiest first. Made by CanfieldTest.makeDeals.
 */
object CanfieldDeals {
    private fun read(t: String) = t.split(" ").map { it.toInt(36) }.toIntArray()
    val all = read(
        "ac 1e bn ix pq c1 ht fq is iy cf s2 ng lk jb 2o qv 7t do hs ho o3 64 3n in oi 71 d 5x cw e9 d8 35 lu os mg cr vg a8 v3 76 r7 3f 5d et gf 5 iw nf ku l9 m6 5c sj wv 3o h8 ks g1 i 9y " +
        "f9 sr 2b 3s l6 w3 mf 8v hu gl lp 8j rz us m7 sm 5k ud m0 3z 1s br bu t7 qz wi 8y lm tu ae pu 7 mn ch 2g 7i dc jo 41 s3 kf q5 tk ai oa hf g6 hm ig nm ff qt kw 2d ls lz 9t aw ik vy w" +
        "s 7a 7x pc xa l8 co d4 po rw k 1a ci hk lt nj w4 83 a6 aa gd ge d0 fn 2u 3w 5i ck gr hl jx lf ok qj 4g 73 gy lv mr sd 13 1c 36 7f eh jj ny q7 ve w8 3y 93 av c5 dg gx jf ji lx mp nc" +
        " nr qp qr ri w7 19 2v 34 3u 4h 7o f2 ip j4 j6 jz 4r 8m 8w 9i eu gv h9 s0 s4 s8 uw v1 wt 26 62 6d 9k 9s a7 db dr nb nl pa r3 r6 rv sk 4j 5u 6g 7g bi gp i8 o2 ro x 6q fh io m2 n9 q1 " +
        "t6 tv ub vn 67 e6 i5 i6 jv no ob qi si u6 1r 95 9v a0 md ms o9 r0 vw wd b 1h 47 bv dm fi s7 uz v2 vm c 38 b2 e0 eo fp mo nu qf t5 u0 2t 7k 7w fs l3 p5 vo x6 e m 39 ap b8 ed hx qm s" +
        "1 tw w1 2x 4t 52 58 5q 6i 9a a1 ad b5 bs d2 de ej hy k5 kc oo rt sl tm wh wo wp 3h 6n 74 9e d3 df ey fy iq mc ne 9x cc fk g0 g5 gs k6 kk l5 rf ss w6 u 24 2m 3a 5p 6y 70 f0 gw hc ka" +
        " l1 li n6 sw tg wf 10 2e 31 4q 5s 99 bk e1 k0 nx th v5 vz 4o 8l al bq ep js nt on ua uq uy 15 1u 23 3p 6f ax bp cm cv d9 jc kh qe r8 se wg w 4p 87 c0 hw kg pw tt vb wk 4f ek g9 ii " +
        "kq lq 40 66 6w 96 ao c7 dl h2 hi sz wu 1f 1p 7c lj me ph s5 tc x8 2l 3k 4d 4k 54 5a c6 cy h0 i0 i3 nk rj t9 2h 5h 6e 9n ak h7 kt o0 uk 2w 5b 60 bb fr j9 k2 mi q0 uc vq 12 20 4z 5f " +
        "98 9q ot pe tp 86 8r gb kb oc sq ul bl cp hg le nw o4 ox rs uo vf ww f 1j 59 7h 7p bx gk ij lb o8 tq u7 5t 7l 7y 90 bz c9 fu gi kp mw rm st sv tf va q r 25 8g 8k g8 i1 ki ln vv l 7" +
        "j dp jd m5 o5 q6 qb qu wy 8e h1 np rr 5m 7u aq bw d6 ml mu ov sy t 1i 3j cl f4 jg lr td 29 2k as j7 mj pd 11 dd er j8 sc ce fx tb 45 8b bf cj i4 ko pj a4 gt q4 qs 3r 8s di to 6 2p " +
        "by cx ke p3 q8 1b 1g 8f gq ir k4 pm 88 bm qc r2 ee kd lg j0 s9 wn aj bo iz ow 18 2s h5 ru 4y mt u9 ui lo 48 50 c4 jl py j m1 l4 qo cq 5l c3 dj c2 sg a3 ld te 2i it ut g3 jw 53 1 3e" +
        " 69 fg w9 u3 63"
    )
}
