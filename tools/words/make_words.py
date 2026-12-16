#!/usr/bin/env python3
"""Builds composeResources/files/words/dictionary.txt: every word a player may type in the word games.

Source: /usr/share/dict/web2 (Webster's Second International, public domain). Kept: lower-case words of 3 to 9 letters
(no proper names), minus rude words. Longer words come only from the hand-written lists. Webster lists no plurals, so each word also gets its plural; the hand-written lists
in the same folder (answers, common words, themes, clues) are added with their usual endings.
Usage: python3 tools/words/make_words.py"""
import os, re

HERE = os.path.dirname(os.path.abspath(__file__))
WORDS = os.path.join(HERE, "..", "..", "composeApp", "src", "commonMain", "composeResources", "files", "words")

# Never accepted, never shown.
RUDE = set("""
arse arses arsehole ass asses asshole bastard bitch bitches bollock bollocks boner boob boobs bugger buggery butthole
chink chinks clit clitoris cock cocks coon coons crap cum cunt cunts dago dagos damn dick dicks dildo dyke dykes fag fagot
faggot fags fuck fucked fucker fucking gook gooks honky hooker jap japs jizz kike kikes kraut lesbo nazi negro negress
nigger niggers nigga nympho orgasm orgy penis piss pissed poof poofs porn porno prick pricks pube pubes pussy queer
rape raped raper rapist retard scrotum semen sex sexy shag shit shits shitty slut sluts smut spic spick spunk tit tits
titty turd twat vagina wank wanker whore whores wog wop wops anus anal crotch erotic horny incest jism lech lust lusty
pervert phallic phallus sodomy sodomite spastic squaw harlot strumpet trollop tranny wetback darkey darky darkie mulatto
coolie hottentot pickaninny paki gypsy gyp gypped sambo beaner redskin injun
""".split())

def plural(w):
    if re.search(r"(s|x|z|ch|sh)$", w): return w + "es"
    if re.search(r"[^aeiou]y$", w): return w[:-1] + "ies"
    return w + "s"

def endings(w):
    """The usual endings of a word from the hand-written lists."""
    out = {plural(w)}
    if w.endswith("e"): out |= {w + "d", w[:-1] + "ing", w + "r", w + "st"}
    elif re.search(r"[^aeiou]y$", w): out |= {w[:-1] + "ied", w + "ing", w[:-1] + "ier", w[:-1] + "iest"}
    else:
        out |= {w + "ed", w + "ing", w + "er", w + "est"}
        if re.search(r"[^aeiou][aeiou][bdgmnprt]$", w) and len(w) <= 5: out |= {w + w[-1] + "ed", w + w[-1] + "ing", w + w[-1] + "er"}
    return out

def curated():
    words = set()
    for name in sorted(os.listdir(WORDS)):
        if name in ("dictionary.txt", "minis.txt", "common.txt") or not name.endswith(".txt"): continue
        for line in open(os.path.join(WORDS, name)):
            if line.startswith("#"): continue
            for w in re.findall(r"[A-Za-z]+", line.split("|")[0] if "|" in line else line): words.add(w.lower())
    return words

def main():
    base = set()
    for line in open("/usr/share/dict/web2"):
        w = line.strip()
        if re.fullmatch(r"[a-z]{3,9}", w): base.add(w)
    out = set(base)
    for w in base:
        if len(w) <= 8: out.add(plural(w))
    mine = {w for w in curated() if re.fullmatch(r"[a-z]{3,12}", w)}
    out |= mine
    for w in mine:
        if len(w) >= 3: out |= {e for e in endings(w) if len(e) <= 12}
    def rude(w):
        if w in RUDE: return True
        return any(w.endswith(e) and w[:-len(e)] in RUDE for e in ("s", "es", "ed", "d", "ing", "er", "ers", "y"))
    out = {w for w in out if w not in RUDE and (w in mine or not rude(w))}
    # One line per word, sorted by length and then alphabet. Each line starts with how many letters it shares with the word
    # before it (a digit, 0 at every new length), followed by the rest: the file is half the size.
    words = sorted(out, key=lambda w: (len(w), w)); lines = []; prev = ""
    for w in words:
        if len(w) != len(prev): prev = ""
        k = 0
        while k < min(len(w) - 1, len(prev), 9) and w[k] == prev[k]: k += 1
        lines.append(str(k) + w[k:]); prev = w
    with open(os.path.join(WORDS, "dictionary.txt"), "w") as f: f.write("\n".join(lines) + "\n")
    # common.txt: the everyday words Letter Wheel and Spelling Hive may ask for, from the hand-written lists only.
    NAMES = set("paris rome madrid athens france spain italy greece zeus thor odin apollo mercury jupiter neptune uranus mars venus saturn thames nile amazon severn pooh baloo rupert paddington swiss emmental jarlsberg gruyere".split())
    common = set()
    for name in ("answers5.txt", "clues.txt", "themes.txt", "links.txt", "wheel.txt", "hive.txt"):
        path = os.path.join(WORDS, name)
        if not os.path.exists(path): continue
        for line in open(path):
            if line.startswith("#") or line.split(":")[0] in ("Countries", "Cities", "Rivers", "Weekdays and months"): continue
            part = line.split("|")[0] if "|" in line else (line.split(":", 1)[1] if ":" in line and name in ("themes.txt", "links.txt") else line)
            for w in re.split(r"[,\s]+", part.strip().lower()):
                if re.fullmatch(r"[a-z]{3,9}", w) and w not in RUDE and w not in NAMES and (name not in ("themes.txt", "links.txt") or w in base or w.rstrip("s") in base): common.add(w)
    with open(os.path.join(WORDS, "common.txt"), "w") as f: f.write("\n".join(sorted(common, key=lambda w: (len(w), w))) + "\n")
    print(len(common), "common words")
    print(len(words), "words,", os.path.getsize(os.path.join(WORDS, "dictionary.txt")) // 1024, "KB")

if __name__ == "__main__": main()
