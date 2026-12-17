"""Many articles at once, for translating into Esperanto (see eo_article.py, which does one).

  python3 -I pipeline/eo_batch.py cut LETTERS DIR [WORDS]
      every article whose title starts with one of LETTERS, cut into parts of about WORDS French words (6000):
      DIR/fr-N.jsonl, lines {"k": "<article id>:p12" or "<id>:n3", "fr": [sentences]}, each note right after the
      paragraph that first calls it; DIR/parts.tsv says which articles each part holds. Articles already translated
      (pipeline/eo/<title>.jsonl exists) are left out.
  python3 -I pipeline/eo_batch.py gather DIR PREFIX
      DIR/PREFIX-N.jsonl (the translated parts) back into one file per article, pipeline/eo/<title>.jsonl, then
      built into app/src/main/assets/eo/articles/<id>.json.
"""
import json
import os
import re
import sqlite3
import sys
import unicodedata

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import eo_article as E  # noqa: E402

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
NOTE = re.compile(r'<s [^>]*\bn=(\d+)')


def initial(title):
    return unicodedata.normalize("NFD", title)[0].upper()


def units(aid, blocks, notes):
    """The article as units to keep together: a paragraph and the notes it calls first."""
    lines = {}
    for i, b in enumerate(blocks):
        if b["t"] in ("p", "h"): lines[f"p{i}"] = E.sentences(E.to_markup(b["s"]))
    for i, n in enumerate(notes):
        lines[f"n{i + 1}"] = E.sentences(E.to_markup(n))
    placed, out = set(), []
    for k in [k for k in lines if k[0] == "p"]:
        u = [k]
        for n in NOTE.findall("".join(lines[k])):
            nk = f"n{n}"
            if nk in lines and nk not in placed: placed.add(nk); u.append(nk)
        out.append(u)
    rest = [k for k in lines if k[0] == "n" and k not in placed]
    if rest: out.append(rest)
    words = lambda u: sum(len(re.sub(r"<[^>]+>", "", s).split()) for k in u for s in lines[k])
    return [([{"k": f"{aid}:{k}", "fr": lines[k]} for k in u], words(u)) for u in out]


def cut(letters, d, size="6000"):
    size = int(size)
    os.makedirs(d, exist_ok=True)
    db = sqlite3.connect(E.DB)
    rows = [r for r in db.execute("SELECT id, title, blocks, notes FROM articles ORDER BY sort_key")
            if initial(r[1]) in letters.upper() and not os.path.exists(f"{ROOT}/pipeline/eo/{r[1]}.jsonl")]
    parts, cur, w = [], [], 0
    for aid, title, blocks, notes in rows:
        us = units(aid, json.loads(blocks), json.loads(notes or "[]"))
        total = sum(n for _, n in us)
        # a new part at an article's start when the current one is well filled and the article would overflow it
        if cur and w >= size * 0.6 and w + total > size * 1.2: parts.append(cur); cur, w = [], 0
        for lines, n in us:
            if cur and w + n > size * 1.15 and w >= size * 0.5: parts.append(cur); cur, w = [], 0
            cur.append((aid, title, lines)); w += n
    if cur: parts.append(cur)
    with open(f"{d}/parts.tsv", "w") as idx:
        for i, p in enumerate(parts, 1):
            with open(f"{d}/fr-{i}.jsonl", "w") as f:
                for _, _, lines in p:
                    for l in lines: f.write(json.dumps(l, ensure_ascii=False) + "\n")
            titles = list(dict.fromkeys(t for _, t, _ in p))
            n = sum(len(re.sub(r"<[^>]+>", "", s).split()) for _, _, ls in p for l in ls for s in l["fr"])
            idx.write(f"{i}\t{n}\t{' | '.join(titles)}\n")
    print(f"{len(rows)} articles in {len(parts)} parts")


def gather(d, prefix):
    db = sqlite3.connect(E.DB)
    by = {}
    i = 1
    while os.path.exists(f"{d}/{prefix}-{i}.jsonl"):
        for l in open(f"{d}/{prefix}-{i}.jsonl"):
            if not l.strip(): continue
            x = json.loads(l); aid, k = x["k"].split(":")
            by.setdefault(int(aid), []).append(dict(x, k=k))
        i += 1
    os.makedirs(f"{ROOT}/pipeline/eo", exist_ok=True)
    os.makedirs(f"{ROOT}/app/src/main/assets/eo/articles", exist_ok=True)
    for aid, lines in by.items():
        title = db.execute("SELECT title FROM articles WHERE id = ?", (aid,)).fetchone()[0]
        src = f"{ROOT}/pipeline/eo/{title}.jsonl"
        with open(src, "w") as f:
            for x in lines: f.write(json.dumps(x, ensure_ascii=False) + "\n")
        E.build(title, src, f"{ROOT}/app/src/main/assets/eo/articles/{aid}.json")


if __name__ == "__main__":
    {"cut": cut, "gather": gather}[sys.argv[1]](*sys.argv[2:])
