package com.topgames.core.games

/**
 * Three peaks deals (seeds for [Cards.shuffled]) that can be cleared without any wild card, easiest first. Made by CardDealsMaker in the tests.
 */
object TripeaksDeals {
    private fun read(t: String) = t.split(" ").map { it.toInt(36) }.toIntArray()
    val all = read(
        "5 a g j k 15 19 1a 1b 1v 23 25 27 2c 2i 2k 2r 2w 2z 36 37 3h 3w 4c 4x 52 54 5m 5o 5z 61 68 6l 6s 73 77 7a 7b 7e 7k 81 83 89 8c 8f 8n 8r 94 9t 9w a7 af aq az b0 b2 b4 bg bk c4 ck cn" +
        " cv cw d0 da db df dl ds dz eb ef el ep ey f5 f6 f9 fa fn g1 g9 gi gj gr gv h6 h7 hk hu i0 ib im ir iz j8 jb jg ji jp k5 ka kd ki kr kw l2 m4 m5 mm mq mw n6 nf nw o9 og oi on op ot" +
        " p2 p6 pa pf pg pp pv pw py q4 q7 q9 qg ql qm qn r0 rf ri rm rn ro rx s7 si sl sn sr tb tn u3 uk 2 1o 1r 29 2l 2t 31 4l 4v 5c 6g 92 93 96 9a au b6 bd dc de dg e8 ek fk fz g4 gm h5 " +
        "he hf i2 if l1 l6 l8 lg lq mt mz n8 n9 nk nm nv oj om ou oy p7 pn ps qa qz r6 ra rw s1 s6 s8 sj t0 u5 uj u v 12 1y 26 2n 2v 4u 59 5d 5k 60 6y 72 85 8b 8y 98 9k a1 ao bq by cd cj d5" +
        " dm ej fo gn gs gt hn ht i7 io j1 jy k0 k1 k3 ke lc mc mk mo n7 ny p3 q8 rd rh sp tg tq ts uf 17 1n 2p 2s 2u 4g 4t 57 5f 6n 70 78 7g 8i 8w 9m a0 ak ar bh cc ch ci d7 ee f3 fl g5 g8" +
        " gu h0 h9 hs hz ig kh lv m2 m6 mf mu nn np nu o7 oz qi ry tr ub 1 1q 1s 2m 3a 48 58 5l 5s 7o 7q 84 8j 91 a9 ac am ba e0 e7 eq f4 fh fi ft fy g6 i5 i8 j3 kt oq ph pr qf qy r2 sa sd " +
        "su t1 t9 u9 4 1j 3d 40 41 49 4q 65 6h 6o 9d 9r d4 d9 dr fp fs hm ja ju l9 mx or p0 p1 qj sy t8 to m w 1l 32 34 4n 5h 5i 5u 63 6c 6u 6z 7i 8l 8x 97 a4 a6 bb cu ec ew f1 fm gw i6 jh " +
        "kv kz mb rc rt sh sz t7 th ti tw u4 u8 18 2g 3x 3z 55 76 7x 82 86 8p b7 bf bj c6 cl eo gp hd ho i3 il nd ne ni nj nz p8 pe qb t3 tc tl tu 1k 1x 22 30 3g 3u 45 46 4r 4y 66 6p 7v a5 " +
        "ap aw b5 b9 bw co cr eg f8 fb fc fr gq hp ks lj n0 pc qc qr rl 1h 2q 2x 3n 4o 5a 6f 6i 7c 7r 8q 90 9e 9n 9p a3 a8 ad ay ct dt er eu g7 j6 je k6 kb ko ku l4 lx ma me ml mp n5 nr o2 " +
        "o5 od pq q1 rb se sq ss sx ty e h 5g 8u 99 9b bl di gh hr id ii lb lf lu r9 tf u1 3l 3q 3r 3y 4b 67 6a 7h 8s as c2 cp cz e4 f2 fu fx gg mg mr ox pj rk s9 p q 79 dy ed hc is kk la r" +
        "4 sb 6 8 n 14 4e 4w 56 6r 87 8e 8z bn cg em ha hj hx jo kl l0 nx rs t2 2f 5v 6q 7p 9l d1 g3 iv jk jv kq l5 oo sg tv uc b 1e 20 3s 4d 4k 4m 9h ai at bu ce eh ev f0 h3 j4 m7 m9 nq of" +
        " r3 sw t6 tz d f 21 5p 6v a2 al be c0 c9 dd dq es fe h2 hb jj qd qt sv i 10 2d 3i 47 5b 7z 9u ca dv fj go gy gz ie iu jn pi pz q0 qw r1 sf tm 1d 3m 9s aj bp br bz do j7 jx lt n3 ob" +
        " pk qu t5 u7 t 11 6k 6m 9j bx c5 dx e9 ei jc jt o3 rr 38 3e 5j bt ga hy i9 ih jd n1 ow qk s4 td u2 uh 16 3k 5n b3 e5 fg hg hw os qp r7 2j 3c 3t 8a 9c e2 jw lr lz nb p4 pt q2 qe ru " +
        "so tt y 1f 1p 1t 28 5t 7n 9g 9q ab fd hi ua c s 3j 3p 64 7d 7w 80 8k an ax cb fq i1 jl l7 le no nt st 1u 2b 2o 8d 8g av kg lw oc qh 7 2a 7f c8 e3 j0 l3 my n2 oe p9 pl pu rg 4z 88 c" +
        "m d6 du ic ix iy jf li o6 ue 5x 6x 75 bv hv it iw lm ms rz 7m 95 bo cx d8 ez gb jr mn pb sk sm 3 3b 3v 71 e6 nc re tk 62 6e 7t 8h 9f bi cf dk ge hq jz o4 4j 9y ea fw j2 j9 k2 mv nh" +
        " r8 r x 7l dw kc lo ol tj 1w 33 4h 4p 53 74 9z bc h4 iq js na tx u6 ud 6w b8 gf k7 k8 p5 24 7u cq ky mi 51 7j cs d2 hl o8 qs rp s3 2e 42 8v 9v ia ng po s2 6d 8m g0 kj m8 nl q6 r5 u" +
        "g dp ff hh kn ll pd qo 1i 6b 7y km pm 9x gk h1 ta z lp o1 s5 5q 5r gc k9 ln oh 4i 69 in m1 39 9i aa g2 h8 kp m3 o0 1g 2h 4a et kx px t4 tp jm q3 qx 5w ah cy fv mj sc 1m 43 5y b1 m0" +
        " ns 9 1c j5 qv dj lh 4s 8o dh en gd gl gx te ui 4f ag jq n4 ok dn 2y c1 f7 qq u0 1z 44 k4 i4 ov 3o 6t bm ls md"
    )
}
