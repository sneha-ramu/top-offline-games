package com.topgames.core.games

/**
 * Klondike deals (seeds for [Cards.shuffled]) that a solver has won, easiest first. Made by CardDealsMaker in the tests.
 */
object KlondikeDeals {
    private fun read(t: String) = t.split(" ").map { it.toInt(36) }.toIntArray()
    val one = read(
        "ay 2g at cl km 77 j9 2z cj ev ia ib ic e2 1h ek 7a 8t md je de 7z aw no e3 8q bb d0 oe 4x a7 bj dt ld lo mo 2v az jd od 1m fz h6 1a gz nl 58 cp el cz 1i dw 5l 9 95 3e 2b 11 56 bn j" +
        "2 51 5p a4 ht j6 lc gv o0 bs cr m0 g9 nr 8s mh m1 3u m2 52 29 l2 f7 z ky lu bl c 3t oz 7q cw 6v bv ff hq gh ml he bd hm af c3 jm u 61 mz h8 lr oh m9 h4 8 4u ng 25 ax fe hv 5h n7 5m" +
        " ct ac 1o n3 jn iv mn d7 4p 3f 3h 9c my cm lz 87 44 jl 5a oo en lt 32 6x k2 b7 l3 b2 lh i1 7 em hz jk 81 w im 54 9m 55 lx nc dx 2s 6a f 1d 65 6r 6y 4a la 7w 5d 19 lj ks bw jc bz by" +
        " 9p gy 3y 3d 5w bg 3r mb 6k ny ds ll 21 3x 2 i ha 7p 2i dv 7n 1n 5v 24 93 p0 2k kd 1k 2q 6w nk 3n 12 67 3w f2 is fb l 9e kk l7 5u eq 4h kq k0 fa 5x ku dg y d1 oa io 1w n6 6m 8k nt " +
        "c8 ja iy 3g av bh 45 8z 92 be or 9f g0 3i lk n9 ie 6s jh 1u i8 j li du d3 ca c0 dn d8 er 89 hj 9s 8a 9z j0 3l k5 cv ly 80 gs o5 59 66 6e 1j c9 6p g6 mf mg if x 4m ip 4z iq mq 94 ho" +
        " ef nx jj 4 b1 l5 lm lb k8 63 fu kl l9 mv aj ga ar 35 7o kw 41 i3 dh db op hw mr 1 8h d6 i6 f4 j5 e9 mu 20 gp j8 ex mi oc bm kp hp hb 6n 1v 73 ad am 3m 6j 49 kg k7 om nz 68 br 3q c" +
        "7 bq iu 4y ah gc 78 91 5i 2j ai fk dm hg b3 mm 1r 2w 8p ba 15 4i fs ji l1 cd e0 99 a6 h ls g2 n o6 ap 6u es lp na 5j ae bu ou jv f9 10 30 50 5e 7r k3 9j 88 ep hi o4 ma fi ea jy 9y " +
        "d9 9g 2c 5z ju hd 4e 7h m3 ak bc 16 2n lq hc fm in l4 13 oj mt ig 9i iz kn 1s 5g f1 5s dp dl 6f 14 ne 6d 7x 7t h0 o8 ab i5 9n i9 2r js ce b4 d 26 62 8d jg ms k fq kh oq ik nm eo lv" +
        " 6z hn cs 5o mk 6i 2d 43 dz 33 70 8l gf jw hr s f8 39 7d ec 9a bo cx g3 jz 1c jr bi fx fr 27 9v c4 f5 e5 ew mp 4s iw 2o ch gm 7j 28 8j et 1t 40 46 4o 96 4c 69 6t 71 82 f0 jq 1x 9d " +
        "ao gi i4 j7 a3 c2 a b8 kc ow cq l6 o9 74 c6 7l 8w gt h7 2t 7u cn df 3p 7i cg og 5b 64 8r a1 ed fc m5 m7 nq co ei 34 gk kf 1y 4l h1 lf p 3z 5f go fw gn k9 lg e 2m e1 gg 4j 76 83 98 " +
        "h2 ke 6 fg ii kz 3a 47 an gw h5 ih 18 9k c1 ee k4 1l 2f 8g au kj o1 1f 1q 60 dr oi 38 3s 8c fd fv hy il e4 fh 3c e7 o 2a 7v 8x ck j4 5c gq 7g di jt 42 2p n1 4r 5 m ov dj o2 1b fj g" +
        "8 i0 4d 6g kb m6 jx 23 2y nf 22 5k nb 7f a9 dk e6 90 3v 9b dc fl ns fn ki v gd al cc eg lw ln 17 ey d5 cb ok n8 g7"
    )
    val three = read(
        "2g 7r 7 1n 6u he 3y kd rj tr aw mf ar 4x ho l5 hm 7p 6y 5a k7 iy rp cz 5h 5d tv 9 1m lj 77 ga u7 gc cd 9c w ff s6 bb 8s sh mi la 6v 3f ss 4a e2 j2 no jy r1 pb nx 25 bg je q8 ts 5l " +
        "or sr a4 lh mo 4z fz 7t j9 l0 68 p6 29 bd c3 ct s9 10 nz es pz dm tl nl pu ug 9s kt a8 lr g1 sl rb d1 ja oe 6s bl pi j6 9m jc jk 3q bv n7 19 f0 81 l 2q ai n3 1i 9f gv 4e e9 ef 61 a" +
        "x fp mh p5 m1 3g l2 mz 93 qs jh 1e 1h cl q5 aj ji si sz po qk ex c7 8t jj o4 h4 hg 9e sw ls d8 rq 3l 7w 7h ca t1 7z pm u3 2v lb j8 p1 my s2 f2 5p m0 3t 12 3r ng 7q bj i1 a7 rm z ha" +
        " 4h ht 5i fi ba f7 mr nb 3u u4 km fb ui dq ou 6n gh ly kq oz sg 2n iv ev h8 hv l7 6d de t0 rk u2 u hn mu nr cj jl g6 g0 qi rd to 8k lv bf 5v nk p4 at o0 73 l3 1o kh am le md pv tc " +
        "i7 m9 3d 51 hd pk ld ek 2s 4m 8q bq dx mq k3 s5 d0 kk 1v rs 45 ew ip mm ac en fs gz tp 5s lm e0 px af 44 cw jn th x 41 k2 u9 kw ms ok 9n od c8 2j 9i qu 49 fw o2 b2 r3 50 al dw ua 8" +
        "w io 2 ds 3m 3x 6p 91 bu 8l 5j ky rh 1 n9 dn op rt ie qd 7x kg 2z 4u 5m lo 4o 63 95 tw 8h gp em hp 1s 67 6r 8e 1u ay 6x b3 bz oh tt 4 3e na i9 55 mn 4b rx lu om 80 2c i8 lk h2 id i" +
        "l 6k qf 26 85 hr pg q0 rg 3p bc a 2f aa ig ju q6 tg f 9d m6 rr ry tx 1l ce e3 fx sy u6 5u 90 ab gn nm o8 rc 33 7n fc hj jq ll ql qp sj tm o cp ec fr j7 og 7f 8i 92 fv pq sa v 16 1w" +
        " 6j 7u k8 kl ov pa 4i 7g 9k a3 c2 gi ia jm mb oo q2 sd 40 46 7v 9z a5 e7 iu jv mk mx oa q3 te tf 7d 7l 8p ao cm h7 hk hq i6 lq mj mp rv sn ap bh ep gm is qr rf t9 24 3k 6a er hc i5" +
        " sv ud 6 1b 56 gy ic lt 3n 6t 71 8d c5 dg e6 h1 uj 1f 3a 6g bw ei gu q1 c 1q 2t 5z 6m 70 83 9y a1 jg ku s8 ti i 1t 9a di dr g9 m7 n6 r9 t5 uk m 27 2b 62 65 b7 bi cc dz eb f5 hi iq " +
        "k9 m3 o1 qo s1 6h 7a 8j b4 by eo hh hs l6 lp r0 3v 4v dk rz ta 8 h 4c 75 au bo fh h0 h6 jt ki l8 mt n1 q4 tq tu 1j 4l bm cb cq fk gk jr nt sf tn tz 4s 7i 87 b1 hw ne qm qt re sk t8" +
        " 5 d p y 6e 78 ck dt fa g3 k0 kc mg np nq qz 2r 39 42 5e b8 be c4 pf s0 sq e 1c 5x 9b dv gs i0 ih ks l9 oq rn ro u1 18 2a 35 3s 6q 6z 7o 82 e5 fg kj m5 ow n 2d 8a 94 ae cx du j0 p8" +
        " pr qn 88 89 i3 j4 ns q7 qe 8g 9p ag cg if k4 kz p3 uf 4q 53 66 df gd hy cr p2 qq r6 uc 5g co ed gg tk 23 28 3w im j5 n5 pt s7 2m br eq r5 rw tj 9g o9 oy ri 4j ah gf iz l1 lx pe 1y" +
        " 69 ey g8 t4 an ma nf 9r fn kp r4 g2 p0 99 li oj 59 d9 jw kn 3i 5w pn az dj gx ii jo n8 5k s3 ln p7 8r e4 ue m2 i4 4p cn e1 g7"
    )
}
