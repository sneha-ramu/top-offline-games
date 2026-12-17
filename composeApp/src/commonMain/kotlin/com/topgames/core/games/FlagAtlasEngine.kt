package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * Flag Atlas: a round of flags to name. Each question is one of three kinds: see a flag and pick its country,
 * see a country and pick its flag, or see a flag and type the name. Levels walk the continents one by one, then a world mix,
 * and every pass round the continents adds the harder kinds. Endless keeps asking from the whole world.
 */
@Serializable
data class FlagAtlasState(
    val level: Int = 1,
    val endless: Boolean = false,
    /** Flag numbers in [FlagAtlas.Flags], one a question. */
    val qs: List<Int> = emptyList(),
    /** 0 flag to name, 1 name to flag, 2 type the name. */
    val modes: List<Int> = emptyList(),
    /** Choices for each question (flag numbers); empty when typing. */
    val options: List<List<Int>> = emptyList(),
    val at: Int = 0,
    /** -1 not answered yet; otherwise the choice made (for typing, 0 wrong and 1 right). */
    val picked: Int = -1,
    val typed: String = "",
    /** Letters given by Hint in a typed answer, from the start. */
    val given: Int = 0,
    /** Choices taken away by Hint. */
    val removed: List<Int> = emptyList(),
    val right: Int = 0,
    val wrong: Int = 0,
    val hints: Int = 0,
    val streak: Int = 0,
    val bestStreak: Int = 0,
    val seed: Int = 1
) {
    val isUsable get() = qs.isNotEmpty() && qs.size == modes.size && qs.size == options.size && at in qs.indices && qs.all { it in FlagAtlas.Flags.indices } &&
        options.all { o -> o.all { it in FlagAtlas.Flags.indices } }
    val flag get() = FlagAtlas.Flags[qs[at]]
    val mode get() = modes[at]
    val answered get() = picked >= 0
    val wasRight get() = answered && (if (mode == 2) picked == 1 else options[at].getOrNull(picked) == qs[at])
}

class FlagAtlasFlag(val name: String, val continent: Int, val lat: Float, val lon: Float, val aspect: Float, val spec: String, val also: List<String>) {
    /** The name as typed: capital letters and single spaces. */
    val letters get() = FlagAtlas.clean(name)
}

object FlagAtlas {
    val Continents = listOf("Europe", "Asia", "Africa", "North America", "South America", "Oceania")
    private val Codes = listOf("EU", "AS", "AF", "NA", "SA", "OC")
    const val ROUND = 10
    const val PASS = 6

    // Every flag here is drawn from shapes and colours (see FlagAtlasGame's painter): stripes, crosses, stars, discs and simple emblems.
    // Fine emblems and writing are left out or kept as a plain shape; flags that would be unfair without their emblem are not in the game.
    // name | continent | capital latitude | longitude | width to height | drawing | other accepted names
    private val Book = """
        France|EU|48.9|2.4|1.5|V #002395 w #ED2939
        Italy|EU|41.9|12.5|1.5|V #009246 w #CE2B37
        Ireland|EU|53.3|-6.3|2|V #169B62 w #FF883E
        Belgium|EU|50.8|4.4|1.15|V k #FAE042 #ED2939
        Romania|EU|44.4|26.1|1.5|V #002B7F #FCD116 #CE1126
        Germany|EU|52.5|13.4|1.667|H k #DD0000 #FFCE00
        Netherlands|EU|52.4|4.9|1.5|H #AE1C28 w #21468B|Holland
        Austria|EU|48.2|16.4|1.5|H #ED2939 w #ED2939
        Hungary|EU|47.5|19|2|H #CE2939 w #477050
        Russia|EU|55.8|37.6|1.5|H w #0039A6 #D52B1E
        Bulgaria|EU|42.7|23.3|1.667|H w #00966E #D62612
        Lithuania|EU|54.7|25.3|1.667|H #FDB913 #006A44 #C1272D
        Estonia|EU|59.4|24.8|1.571|H #0072CE k w
        Luxembourg|EU|49.6|6.1|1.667|H #EF3340 w #00A3E0
        Poland|EU|52.2|21|1.6|H w #DC143C
        Ukraine|EU|50.5|30.5|1.5|H #0057B7 #FFD700
        Sweden|EU|59.3|18.1|1.6|N #006AA7 #FECC00
        Norway|EU|59.9|10.8|1.375|N #BA0C2F w #00205B
        Denmark|EU|55.7|12.6|1.32|N #C8102E w
        Finland|EU|60.2|24.9|1.636|N w #002F6C
        Iceland|EU|64.1|-21.9|1.389|N #02529C w #DC1E35
        Switzerland|EU|46.9|7.4|1|R #DA291C 0 0 1 1;Q w .5 .5 .62
        Greece|EU|38|23.7|1.5|L #0D5EAF w 9;R #0D5EAF 0 0 .37 .556;R w .148 0 .074 .556;R w 0 .222 .37 .111
        United Kingdom|EU|51.5|-0.1|2|U 0 0 1 1|UK;Britain;Great Britain
        Spain|EU|40.4|-3.7|1.5|H #AA151B #F1BF00:2 #AA151B;R #AA151B .25 .36 .05 .2;D #AA151B .33 .47 .07;R #AA151B .36 .36 .05 .2
        Portugal|EU|38.7|-9.1|1.5|V #046A38:2 #DA291C:3;D #FFE900 .4 .5 .21;D #DA291C .4 .5 .14;D w .4 .5 .08
        Czechia|EU|50.1|14.4|1.5|H w #D7141A;T #11457E .5|Czech Republic
        Serbia|EU|44.8|20.5|1.5|H #C6363C #0C4076 w;E #C6363C .33 .48 .09 .14;E w .33 .48 .05 .09
        Latvia|EU|56.9|24.1|2|H #9E3039:2 w #9E3039:2
        Malta|EU|35.9|14.5|1.5|V w #CF142B;Q #9EA3A6 .11 .15 .16
        Croatia|EU|45.8|16|2|H #FF0000 w #171796;Ck .5 .47 .26 5
        Japan|AS|35.7|139.7|1.5|R w 0 0 1 1;D #BC002D .5 .5 .3
        Bangladesh|AS|23.8|90.4|1.667|R #006A4E 0 0 1 1;D #F42A41 .45 .5 .333
        South Korea|AS|37.6|127|1.5|R w 0 0 1 1;K .5 .5 .25;M k .21 .23 .25 .045 123.7 3;M k .79 .77 .25 .045 123.7 3;M k .79 .23 .25 .045 56.3 3;M k .21 .77 .25 .045 56.3 3|Korea
        China|AS|39.9|116.4|1.5|R #EE1C25 0 0 1 1;S #FFFF00 .167 .25 .15;S #FFFF00 .333 .1 .05 5 23;S #FFFF00 .4 .2 .05 5 45;S #FFFF00 .4 .35 .05 5 0;S #FFFF00 .333 .45 .05 5 20
        Vietnam|AS|21|105.8|1.5|R #DA251D 0 0 1 1;S #FFFF00 .5 .5 .3|Viet Nam
        India|AS|28.6|77.2|1.5|H #FF9933 w #138808;O #000080 .5 .5 .13 .02;Sp #000080 .5 .5 .13 24 .006;D #000080 .5 .5 .025
        Pakistan|AS|33.7|73|1.5|V w:1 #01411C:3;C w .62 .53 .27 .09 -40;S w .73 .37 .09 5 20
        Indonesia|AS|-6.2|106.8|1.5|H #CE1126 w
        Thailand|AS|13.8|100.5|1.5|H #A51931 w #2D2A4A:2 w #A51931
        Turkey|AS|39.9|32.9|1.5|R #E30A17 0 0 1 1;C w .38 .5 .25 .075 0;S w .53 .5 .125 5 -90|Turkiye
        United Arab Emirates|AS|24.5|54.4|2|H #00732F w k;R #FF0000 0 0 .25 1|UAE;Emirates
        Qatar|AS|25.3|51.5|2.545|R #8A1538 0 0 1 1;R w 0 0 .3 1;W w .3 9 .08
        Bahrain|AS|26.2|50.6|1.667|R #CE1126 0 0 1 1;R w 0 0 .25 1;W w .25 5 .1
        Israel|AS|31.8|35.2|1.375|R w 0 0 1 1;R #0038B8 0 .1 1 .15;R #0038B8 0 .75 1 .15;Dv #0038B8 .5 .5 .19 .035
        Laos|AS|18|102.6|1.5|H #CE1126 #002868:2 #CE1126;D w .5 .5 .2
        Myanmar|AS|19.8|96.1|1.5|H #FECB00 #34B233 #EA2839;S w .5 .54 .38|Burma
        Malaysia|AS|3.1|101.7|2|L #CC0001 w 14;R #010066 0 0 .5 .571;C #FFCC00 .19 .286 .2 .065 0;S #FFCC00 .3 .286 .13 14
        Philippines|AS|14.6|121|2|H #0038A8 #CE1126;T w .433;A #FCD116 .14 .5 .15 8;S #FCD116 .035 .1 .045;S #FCD116 .035 .9 .045;S #FCD116 .37 .5 .045 5 90
        Singapore|AS|1.3|103.8|1.5|H #EF3340 w;C w .17 .25 .17 .055 0;Rs w .27 .25 .085 .03 5 -90 360
        Georgia|AS|41.7|44.8|1.5|R w 0 0 1 1;P #FF0000 .2;Q #FF0000 .2 .22 .16;Q #FF0000 .8 .22 .16;Q #FF0000 .2 .78 .16;Q #FF0000 .8 .78 .16
        Armenia|AS|40.2|44.5|2|H #D90012 #0033A0 #F2A800
        Azerbaijan|AS|40.4|49.9|2|H #00B5E2 #EF3340 #509E2F;C w .46 .5 .15 .05 0;S w .53 .5 .07 8
        Kazakhstan|AS|51.2|71.4|2|R #00AFCA 0 0 1 1;A #FEC50C .5 .44 .27 32;Pg #FEC50C .4 .68 .5 .62 .6 .68 .5 .74;R #FEC50C .03 0 .025 1
        Iran|AS|35.7|51.4|1.75|H #239F40 w #DA0000;O #DA0000 .5 .5 .09 .025;R #DA0000 .493 .4 .014 .2
        Jordan|AS|31.9|35.9|2|H k w #007A3D;T #CE1126 .5;S w .17 .5 .07 7
        Kuwait|AS|29.4|48|2|H #007A3D w #CE1126;F k .25 .333
        Lebanon|AS|33.9|35.5|1.5|H #ED1C24 w:2 #ED1C24;Pg #00A651 .5 .27 .58 .44 .42 .44;Pg #00A651 .5 .36 .62 .58 .38 .58;Pg #00A651 .5 .45 .66 .7 .34 .7;R #00A651 .49 .68 .02 .07
        Yemen|AS|15.4|44.2|1.5|H #CE1126 w k
        Uzbekistan|AS|41.3|69.3|2|H #0099B5:10 #CE1126:1 w:10 #CE1126:1 #1EB53A:10;C w .1 .17 .11 .035 0;S w .2 .1 .028;S w .26 .1 .028;S w .32 .1 .028;S w .26 .2 .028;S w .32 .2 .028
        Cambodia|AS|11.6|104.9|1.563|H #032EA1 #E00025:2 #032EA1;R w .33 .6 .34 .06;Pg w .36 .6 .4 .44 .44 .6;Pg w .45 .6 .5 .34 .55 .6;Pg w .56 .6 .6 .44 .64 .6
        Maldives|AS|4.2|73.5|1.5|R #D21034 0 0 1 1;R #007E3A .25 .25 .5 .5;C w .54 .5 .17 .055 0
        Oman|AS|23.6|58.4|2|H w #DB161B #008000;R #DB161B 0 0 .25 1
        Nigeria|AF|9.1|7.5|2|V #008751 w #008751
        Ghana|AF|5.6|-0.2|1.5|H #CE1126 #FCD116 #006B3F;S k .5 .5 .17
        Mali|AF|12.6|-8|1.5|V #14B53A #FCD116 #CE1126
        Guinea|AF|9.5|-13.7|1.5|V #CE1126 #FCD116 #009460
        Senegal|AF|14.7|-17.5|1.5|V #00853F #FDEF42 #E31B23;S #00853F .5 .5 .15
        Cameroon|AF|3.9|11.5|1.5|V #007A5E #CE1126 #FCD116;S #FCD116 .5 .5 .15
        Chad|AF|12.1|15|1.5|V #002664 #FECB00 #C60C30
        Ivory Coast|AF|5.3|-4|1.5|V #F77F00 w #009E60|Cote d Ivoire;Cote dIvoire
        Egypt|AF|30|31.2|1.5|H #CE1126 w k;Pg #C09300 .5 .4 .55 .45 .54 .6 .46 .6 .45 .45
        Libya|AF|32.9|13.2|2|H #E70013 k:2 #239E46;C w .48 .5 .13 .04 0;S w .55 .5 .055
        Tunisia|AF|36.8|10.2|1.5|R #E70013 0 0 1 1;D w .5 .5 .25;C #E70013 .5 .5 .19 .06 0;S #E70013 .55 .5 .1 5 -90
        Morocco|AF|34|-6.8|1.5|R #C1272D 0 0 1 1;So #006233 .5 .5 .24 .045
        Algeria|AF|36.8|3.1|1.5|V #006233 w;C #D21034 .5 .5 .25 .08 0;S #D21034 .57 .5 .11 5 -90
        Ethiopia|AF|9|38.7|2|H #078930 #FCDD09 #DA121A;D #0F47AF .5 .5 .25;So #FCDD09 .5 .5 .17 .03
        Kenya|AF|-1.3|36.8|1.5|H k:6 w:1 #BB0000:6 w:1 #006600:6;E k .5 .5 .13 .34;E #BB0000 .5 .5 .075 .3;R w .495 .3 .01 .4
        Tanzania|AF|-6.2|35.7|1.5|Z #1EB53A 0;Z #00A3DD 2;B #FCD116 .36 0;B k .25 0
        Botswana|AF|-24.7|25.9|1.5|H #75AADB:9 w:1 k:4 w:1 #75AADB:9
        Gabon|AF|0.4|9.5|1.333|H #009E60 #FCD116 #3A75C4
        Sierra Leone|AF|8.5|-13.2|1.5|H #1EB53A w #0072C6
        Benin|AF|6.5|2.6|1.5|R #FCD116 0 0 1 .5;R #E8112D 0 .5 1 .5;R #008751 0 0 .4 1
        Madagascar|AF|-18.9|47.5|1.5|R w 0 0 .333 1;R #FC3D32 .333 0 .667 .5;R #007E3A .333 .5 .667 .5
        Rwanda|AF|-1.9|30.1|1.5|H #00A1DE:2 #FAD201 #20603D;A #E5BE01 .82 .28 .16 24
        Somalia|AF|2|45.3|1.5|R #4189DD 0 0 1 1;S w .5 .5 .25
        Republic of the Congo|AF|-4.3|15.3|1.5|Z #009543 0;Z #DC241F 2;B #FBDE4A .32 0|Congo
        DR Congo|AF|-4.3|15.3|1.333|R #007FFF 0 0 1 1;B #F7D618 .34 0;B #CE1021 .24 0;S #F7D618 .16 .2 .14|Democratic Republic of the Congo;Congo Kinshasa
        South Africa|AF|-25.7|28.2|1.5|H #E03C31 #001489;Y w .4 .44;Y #007749 .24 .44;Pg #FFB612 0 .17 .3 .5 0 .83;Pg k 0 .25 .22 .5 0 .75
        Zambia|AF|-15.4|28.3|1.5|R #198A00 0 0 1 1;R #DE2010 .7 .33 .1 .67;R k .8 .33 .1 .67;R #EF7D00 .9 .33 .1 .67;Pg #EF7D00 .78 .12 .88 .17 .98 .12 .88 .25
        Mauritius|AF|-20.2|57.5|1.5|H #EA2839 #1A206D #FFD500 #00A551
        Sudan|AF|15.6|32.5|2|H #D21034 w k;T #007229 .33
        Uganda|AF|0.3|32.6|1.5|H k #FCDC04 #D90000 k #FCDC04 #D90000;D w .5 .5 .2;E #9CA69C .5 .5 .06 .1
        Burkina Faso|AF|12.4|-1.5|1.5|H #EF2B2D #009E49;S #FCD116 .5 .5 .15
        Togo|AF|6.1|1.2|1.618|L #006A4E #FFCE00 5;R #D21034 0 0 .37 .6;S w .185 .3 .17
        Liberia|AF|6.3|-10.8|1.9|L #BF0A30 w 11;R #002868 0 0 .25 .545;S w .125 .273 .15
        Niger|AF|13.5|2.1|1.167|H #E05206 w #0DB02B;D #E05206 .5 .5 .13
        Gambia|AF|13.5|-16.6|1.5|H #CE1126:6 w:1 #0C1C8C:4 w:1 #3A7728:6|The Gambia
        United States|NA|38.9|-77|1.9|L #B22234 w 13;R #3C3B6E 0 0 .4 .538;G w 0 0 .4 .538 9 6 .026|USA;United States of America;America;US
        Canada|NA|45.4|-75.7|2|V #D80621 w:2 #D80621;J #D80621 .5 .52 .32
        Mexico|NA|19.4|-99.1|1.75|V #006847 w #CE1126;O #4C7A2C .5 .52 .11 .022;E #8C5A2B .5 .47 .05 .07
        Cuba|NA|23.1|-82.4|2|L #002A8F w 5;T #CF142B .433;S w .144 .5 .1
        Jamaica|NA|18|-76.8|2|Pg #009B3A 0 0 1 0 .5 .5;Pg #009B3A 0 1 1 1 .5 .5;Pg k 0 0 .5 .5 0 1;Pg k 1 0 .5 .5 1 1;X #FED100 .17
        Panama|NA|9|-79.5|1.5|R w 0 0 .5 .5;R #DA121A .5 0 .5 .5;R #072357 0 .5 .5 .5;R w .5 .5 .5 .5;S #072357 .25 .25 .1;S #DA121A .75 .75 .1
        Costa Rica|NA|9.9|-84.1|1.667|H #002B7F w #CE1126:2 w #002B7F
        Guatemala|NA|14.6|-90.5|1.6|V #4997D0 w #4997D0;O #6B8E23 .5 .5 .13 .025;D #4997D0 .5 .47 .04
        Honduras|NA|14.1|-87.2|2|H #00BCE4 w #00BCE4;S #00BCE4 .5 .5 .05;S #00BCE4 .42 .42 .05;S #00BCE4 .58 .42 .05;S #00BCE4 .42 .58 .05;S #00BCE4 .58 .58 .05
        El Salvador|NA|13.7|-89.2|1.692|H #0F47AF w #0F47AF;O #FFCC00 .5 .5 .1 .02;Pg #2E8B57 .5 .44 .54 .54 .46 .54
        Bahamas|NA|25|-77.3|2|H #00778B #FFC72C #00778B;T k .433|The Bahamas
        Trinidad and Tobago|NA|10.7|-61.5|1.667|R #E00000 0 0 1 1;B w .42 1;B k .3 1
        Dominican Republic|NA|18.5|-69.9|1.6|R #002D62 0 0 .5 .5;R #CE1126 .5 0 .5 .5;R #CE1126 0 .5 .5 .5;R #002D62 .5 .5 .5 .5;P w .2;D #2E8B57 .5 .5 .05
        Haiti|NA|18.5|-72.3|1.667|H #00209F #D21034;R w .38 .35 .24 .3;R #2E8B57 .48 .4 .04 .18
        Barbados|NA|13.1|-59.6|1.5|V #00267F #FFC726 #00267F;R k .49 .3 .02 .45;R k .42 .3 .02 .17;R k .56 .3 .02 .17;R k .42 .45 .16 .03
        Brazil|SA|-15.8|-47.9|1.429|R #009C3B 0 0 1 1;Pg #FFDF00 .085 .5 .5 .12 .915 .5 .5 .88;D #002776 .5 .5 .25;Ar w .53 1.15 .72 .045 .5 .5 .25
        Argentina|SA|-34.6|-58.4|1.6|H #74ACDF w #74ACDF;A #F6B40E .5 .5 .13 16
        Colombia|SA|4.7|-74.1|1.5|H #FCD116:2 #003893 #CE1126
        Venezuela|SA|10.5|-66.9|1.5|H #FFCC00 #00247D #CF142B;Rs w .5 .66 .24 .035 8 -158 136
        Ecuador|SA|-0.2|-78.5|2|H #FFDD00:2 #034EA2 #ED1C24;E #8B5A2B .5 .5 .1 .14;E #6CB4EE .5 .49 .07 .1
        Peru|SA|-12|-77|1.5|V #D91023 w #D91023
        Chile|SA|-33.4|-70.7|1.5|H w #D52B1E;R #0039A6 0 0 .333 .5;S w .1667 .25 .13
        Bolivia|SA|-16.5|-68.1|1.467|H #D52B1E #F9E300 #007934
        Paraguay|SA|-25.3|-57.6|1.833|H #D52B1E w #0038A8;O #009739 .5 .5 .1 .02;S #FFD700 .5 .5 .04
        Uruguay|SA|-34.9|-56.2|1.5|L w #0038A8 9;R w 0 0 .4 .556;A #FCD116 .2 .278 .2 16
        Guyana|SA|6.8|-58.2|1.667|R #009E49 0 0 1 1;Pg w 0 0 1 .5 0 1;Pg #FCD116 0 .05 .94 .5 0 .95;Pg k 0 0 .5 .5 0 1;Pg #CE1126 0 .06 .44 .5 0 .94
        Suriname|SA|5.9|-55.2|1.5|H #377E3F:2 w:1 #B40A2D:4 w:1 #377E3F:2;S #ECC81D .5 .5 .2
        Australia|OC|-35.3|149.1|2|R #00008B 0 0 1 1;U 0 0 .5 .5;S w .25 .75 .15 7;S w .75 .82 .07 7;S w .62 .45 .07 7;S w .75 .17 .07 7;S w .87 .38 .07 7;S w .81 .53 .035 5
        New Zealand|OC|-41.3|174.8|2|R #00247D 0 0 1 1;U 0 0 .5 .5;S w .75 .8 .09;S #CC142B .75 .8 .065;S w .63 .45 .085;S #CC142B .63 .45 .06;S w .75 .2 .08;S #CC142B .75 .2 .055;S w .87 .38 .08;S #CC142B .87 .38 .055
        Fiji|OC|-18.1|178.4|2|R #68BFE5 0 0 1 1;U 0 0 .5 .5;R w .68 .3 .14 .42;R #CE1126 .68 .3 .14 .09;R #CE1126 .743 .3 .014 .42
        Papua New Guinea|OC|-9.4|147.2|1.333|Z k 3;Z #CE1126 1;S w .25 .45 .06;S w .17 .62 .06;S w .33 .62 .06;S w .25 .82 .06;S w .3 .7 .03;Pg #FCD116 .55 .3 .75 .2 .85 .28 .7 .35 .6 .45
        Samoa|OC|-13.8|-171.8|2|R #CE1126 0 0 1 1;R #002B7F 0 0 .5 .5;S w .25 .11 .065;S w .33 .25 .06;S w .25 .4 .07;S w .16 .22 .06;S w .29 .32 .03
        Tonga|OC|-21.1|-175.2|2|R #C10000 0 0 1 1;R w 0 0 .42 .5;R #C10000 .18 .07 .06 .36;R #C10000 .09 .19 .24 .12
        Palau|OC|7.5|134.6|1.6|R #4AADD6 0 0 1 1;D #FFDE00 .45 .5 .3
        Nauru|OC|-0.5|166.9|2|R #002B7F 0 0 1 1;R #FFC61E 0 .458 1 .083;S w .25 .73 .12 12
        Solomon Islands|OC|-9.4|160|2|Z #0051BA 0;Z #215B33 2;B #FCD116 .12 0;S w .07 .1 .04;S w .2 .1 .04;S w .135 .2 .04;S w .07 .3 .04;S w .2 .3 .04
        Micronesia|OC|6.9|158.2|1.9|R #75B2DD 0 0 1 1;Rs w .5 .5 .26 .085 4 -90 360
    """.trimIndent()

    val Flags: List<FlagAtlasFlag> by lazy {
        Book.lines().filter { it.isNotBlank() }.map { l ->
            val f = l.split('|').map { it.trim() }
            FlagAtlasFlag(f[0], Codes.indexOf(f[1]), f[2].toFloat(), f[3].toFloat(), f[4].toFloat(), f[5], f.getOrNull(6)?.split(';')?.map { it.trim() } ?: emptyList())
        }
    }

    /** Flags that look the same at a glance, so they never stand side by side as choices. */
    private val Twins = listOf(setOf("Romania", "Chad"), setOf("Indonesia", "Poland"), setOf("Yemen", "Egypt"), setOf("Colombia", "Ecuador"), setOf("Honduras", "El Salvador"),
        setOf("Australia", "New Zealand"), setOf("Senegal", "Mali"), setOf("Netherlands", "Luxembourg"), setOf("Russia", "Serbia"), setOf("Ireland", "Ivory Coast"))
    private fun twins(a: Int, b: Int) = Twins.any { Flags[a].name in it && Flags[b].name in it }

    fun ofContinent(c: Int) = Flags.indices.filter { Flags[it].continent == c }

    /** Continent of a level: Europe, Asia, Africa, North America, South America, Oceania, then the whole world, round and round. */
    fun continentOf(level: Int) = (level - 1) % 7
    fun lap(level: Int) = (level - 1) / 7
    fun placeName(level: Int) = continentOf(level).let { if (it == 6) "The world" else Continents[it] }

    fun clean(s: String) = s.uppercase().map { if (it in 'A'..'Z') it else ' ' }.joinToString("").split(' ').filter { it.isNotEmpty() }.joinToString(" ")

    private fun modesFor(level: Int, n: Int, r: Random): List<Int> {
        val lap = lap(level)
        val pool = when (lap) { 0 -> List(n) { 0 }; 1 -> List(n) { if (it < 6) 0 else 1 }; else -> List(n) { when { it < 4 -> 0; it < 7 -> 1; else -> 2 } } }
        return pool.shuffled(r)
    }

    private fun choices(q: Int, r: Random, from: List<Int>, n: Int = 4): List<Int> {
        val near = from.filter { it != q && !twins(it, q) }.shuffled(r)
        val far = Flags.indices.filter { it != q && it !in near && !twins(it, q) }.shuffled(r)
        val picks = ArrayList<Int>()
        for (c in near + far) { if (picks.size >= n - 1) break; if (picks.none { twins(it, c) }) picks += c }
        return (picks + q).shuffled(r)
    }

    /** A round of questions: flags not yet known come first, so every round teaches something new. */
    fun new(level: Int, endless: Boolean = false, seed: Int = 1, known: Set<String> = emptySet()): FlagAtlasState {
        val r = Random(seed * 131 + level)
        if (endless) return more(FlagAtlasState(1, true, seed = seed), known)
        val c = continentOf(level)
        val pool = if (c == 6) Flags.indices.toList() else ofContinent(c)
        val fresh = pool.filter { Flags[it].name !in known }.shuffled(r); val old = pool.filter { Flags[it].name in known }.shuffled(r)
        val qs = (fresh + old).take(ROUND).shuffled(r)
        val modes = modesFor(level, qs.size, r)
        val opts = qs.mapIndexed { i, q -> if (modes[i] == 2) emptyList() else choices(q, r, pool) }
        return FlagAtlasState(level, false, qs, modes, opts, seed = seed)
    }

    /** Endless: ten more questions from the whole world, any kind, added to the end. */
    fun more(s: FlagAtlasState, known: Set<String> = emptySet()): FlagAtlasState {
        val r = Random(s.seed * 7 + s.qs.size)
        val recent = s.qs.takeLast(40).toSet()
        val pool = Flags.indices.filter { it !in recent }.shuffled(r)
        val qs = (pool.filter { Flags[it].name !in known }.take(6) + pool.filter { Flags[it].name in known }.take(4)).let { if (it.size < ROUND) it + pool.filter { p -> p !in it }.take(ROUND - it.size) else it }.shuffled(r)
        val modes = qs.map { val k = r.nextInt(10); if (k < 5) 0 else if (k < 8) 1 else 2 }
        val opts = qs.mapIndexed { i, q -> if (modes[i] == 2) emptyList() else choices(q, r, ofContinent(Flags[q].continent)) }
        return s.copy(qs = s.qs + qs, modes = s.modes + modes, options = s.options + opts)
    }

    fun pick(s: FlagAtlasState, choice: Int): FlagAtlasState {
        if (s.answered || s.mode == 2 || choice !in s.options[s.at].indices || choice in s.removed) return s
        return scored(s.copy(picked = choice))
    }

    /** Typing: letters fill the gaps of the name in order; when every gap is full the answer is checked. */
    fun type(s: FlagAtlasState, ch: Char): FlagAtlasState {
        if (s.answered || s.mode != 2) return s
        val need = s.flag.letters.count { it != ' ' }
        if (s.typed.length >= need) return s
        val t = s.copy(typed = s.typed + ch.uppercaseChar())
        return if (t.typed.length == need) check(t) else t
    }
    fun back(s: FlagAtlasState) = if (s.answered || s.mode != 2 || s.typed.length <= s.given) s else s.copy(typed = s.typed.dropLast(1))
    private fun check(s: FlagAtlasState): FlagAtlasState {
        val want = s.flag.letters.filter { it != ' ' }
        val ok = s.typed == want || s.flag.also.any { clean(it).filter { c -> c != ' ' } == s.typed }
        return scored(s.copy(picked = if (ok) 1 else 0))
    }
    /** Gives up on a typed name: counts as a miss and shows it. */
    fun reveal(s: FlagAtlasState) = if (s.answered || s.mode != 2) s else scored(s.copy(picked = 0))

    private fun scored(s: FlagAtlasState) = if (s.wasRight) s.copy(right = s.right + 1, streak = s.streak + 1, bestStreak = maxOf(s.bestStreak, s.streak + 1)) else s.copy(wrong = s.wrong + 1, streak = 0)

    /** Hint: two wrong choices go away, or the next letter of a typed name is written in. Only when the player asks. */
    fun hint(s: FlagAtlasState): FlagAtlasState {
        if (s.answered) return s
        if (s.mode == 2) {
            val want = s.flag.letters.filter { it != ' ' }
            // Keep what is right so far, write in the next letter.
            var keep = 0; while (keep < s.typed.length && s.typed[keep] == want[keep]) keep++
            if (keep >= want.length) return s
            val t = s.copy(typed = want.take(keep + 1), given = keep + 1, hints = s.hints + 1)
            return if (t.typed.length == want.length) check(t) else t
        }
        if (s.removed.isNotEmpty()) return s
        val wrongs = s.options[s.at].indices.filter { s.options[s.at][it] != s.qs[s.at] }.shuffled(Random(s.seed + s.at)).take(2)
        return s.copy(removed = wrongs, hints = s.hints + 1)
    }

    fun next(s: FlagAtlasState, known: Set<String> = emptySet()): FlagAtlasState {
        if (!s.answered) return s
        var n = s.copy(at = s.at + 1, picked = -1, typed = "", given = 0, removed = emptyList())
        if (n.at >= n.qs.size) { if (!s.endless) return s; n = more(n, known) }
        return n
    }

    fun finished(s: FlagAtlasState) = !s.endless && s.at == s.qs.size - 1 && s.answered
    fun passed(s: FlagAtlasState) = s.right >= minOf(PASS, s.qs.size)
    fun stars(s: FlagAtlasState) = (when { s.right >= s.qs.size -> 3; s.right >= s.qs.size - 2 -> 2; else -> 1 } - if (s.hints > 3) 1 else 0).coerceAtLeast(1)
    fun score(s: FlagAtlasState) = s.right * 10 + s.bestStreak * 5 - s.hints * 3
}
