"""Builds the Mini Crossword bank.

Reads clues.txt (word|clue, written by hand, common words only) and fills 5x5 grids with those words, so every
answer in every puzzle has a plain clue. Writes minis.txt: one puzzle per line, 25 characters, '#' for a black square.
Puzzles with more black squares (shorter words) come first; they are the gentle ones.

    python3 tools/words/make_minis.py
"""
import os, random, sys, time

HERE = os.path.dirname(os.path.abspath(__file__))
WORDS = os.path.join(HERE, "..", "..", "composeApp", "src", "commonMain", "composeResources", "files", "words")

PATTERNS = [
    # gentle: eight black squares, mostly three-letter words
    ["##...", "##...", ".....", "...##", "...##"],
    ["...##", "...##", ".....", "##...", "##..."],
    # everyday: six black squares, words of three to five letters
    ["##...", "#....", ".....", "....#", "...##"],
    ["...##", "....#", ".....", "#....", "##..."],
]
# A denser grid needs far more clued words than a casual list has, so the bank keeps to these shapes.
TARGET = [110, 90, 120, 60]

def slots(p):
    out = []
    for r in range(5):
        c = 0
        while c < 5:
            if p[r][c] == "#": c += 1; continue
            s = c
            while c < 5 and p[r][c] != "#": c += 1
            if c - s >= 3: out.append([(r, k) for k in range(s, c)])
            elif c - s > 0: return None
    for c in range(5):
        r = 0
        while r < 5:
            if p[r][c] == "#": r += 1; continue
            s = r
            while r < 5 and p[r][c] != "#": r += 1
            if r - s >= 3: out.append([(k, c) for k in range(s, r)])
            elif r - s > 0: return None
    return out

def make_index(words):
    idx = {}
    for w in words:
        idx.setdefault((len(w), None, None), set()).add(w)
        for i, ch in enumerate(w): idx.setdefault((len(w), i, ch), set()).add(w)
    return idx

def fill(p, idx, used, rnd, deadline):
    sl = slots(p); grid = {}; chosen = {}
    def cands(s):
        out = None
        for i, cell in enumerate(s):
            ch = grid.get(cell)
            if ch is None: continue
            got = idx.get((len(s), i, ch), set())
            out = got if out is None else out & got
            if not out: return set()
        return set(idx[(len(s), None, None)]) if out is None else set(out)
    def go():
        if time.time() > deadline: return False
        open_ = [i for i in range(len(sl)) if i not in chosen]
        if not open_: return True
        best = None
        for i in open_:
            c = cands(sl[i]) - set(chosen.values())
            if not c: return False
            if best is None or len(c) < len(best[1]): best = (i, c)
        i, c = best
        c = list(c); rnd.shuffle(c); c.sort(key=lambda w: used.get(w, 0) // 2)
        for w in c[:20]:
            put = [cell for cell in sl[i] if cell not in grid]
            for cell, ch in zip(sl[i], w): grid[cell] = ch
            chosen[i] = w
            if go(): return True
            del chosen[i]
            for cell in put: del grid[cell]
        return False
    if not go(): return None
    return "".join("#" if p[r][c] == "#" else grid[(r, c)] for r in range(5) for c in range(5)), list(chosen.values())

def main():
    clues = {}
    for line in open(os.path.join(WORDS, "clues.txt")):
        line = line.strip()
        if not line or line.startswith("#"): continue
        w, c = line.split("|", 1); clues[w.strip()] = c.strip()
    words = [w for w in clues if 3 <= len(w) <= 5 and w.isalpha()]
    idx = make_index(words)
    rnd = random.Random(2026); used = {}; out = []; seen = set()
    for p, want in zip(PATTERNS, TARGET):
        got = 0; tries = 0
        while got < want and tries < want * 150:
            tries += 1
            r = fill(p, idx, used, rnd, time.time() + .6)
            if not r: continue
            g, ws = r
            if g in seen or any(w + "s" in ws or w + "es" in ws for w in ws): continue
            seen.add(g); out.append(g); got += 1
            for w in ws: used[w] = used.get(w, 0) + 1
        print("".join(p), got, "of", want, file=sys.stderr)
    with open(os.path.join(WORDS, "minis.txt"), "w") as f:
        f.write("# Mini Crossword grids, built by tools/words/make_minis.py from clues.txt. '#' is a black square.\n")
        f.write("\n".join(out) + "\n")
    print(len(out), "puzzles,", len(used), "different words used", file=sys.stderr)

if __name__ == "__main__": main()
