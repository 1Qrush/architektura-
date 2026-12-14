"""Esperanto translations of articles: the French cut into sentences for the translator, and the translation built
into the app's asset.

  extract TITLE OUT.jsonl    one line per paragraph or note of the article in the database: {"k": "p12" | "n3",
                             "fr": [sentence, ...]}, each sentence in the inline markup below
  check FR.jsonl EO.jsonl    a translator's file against its French (the same lines, tags kept)
  build TITLE IN.jsonl OUT   the translated lines ({"k", "fr", "eo": [one per French sentence; "" when the previous
                             Esperanto sentence also renders this one]}) → the app's JSON: the Esperanto blocks and
                             notes, in the database's format, and for each the French sentences with the Esperanto
                             character range they became (for the long tap that shows the original)

Markup: a span with marks is <s b i sc sup l=54 pl="P#Paris" n=1 lf=3 ff=3>text</s> (its keys from the database's
JSON); plain text stays bare. Figures ("fig" blocks) are not text and are copied as they are.
"""
import json, re, sqlite3, sys

DB = "app/src/main/assets/dictionnaire.db"
KEYS = ["b", "i", "sc", "sup", "l", "pl", "n", "lf", "ff"]
ABBR = re.compile(r"(?:\bfig|\bvoy|\bcf|\bM|\bS|\bSt|\bp|\bt|\bchap|\bliv|\bv|\bpl|\bn[os]|\bart|\bid|\bibid|\bJ\.-C|\bet c|\bs\. f|\bs\. m)$", re.I)


def esc(t): return t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
def unesc(t): return t.replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")


def to_markup(spans):
    out = []
    for s in spans:
        marks = [k if s[k] in (1, True) and k in ("b", "i", "sc", "sup") else f'{k}={json.dumps(s[k], ensure_ascii=False)}'
                 for k in KEYS if k in s]
        extra = [k for k in s if k not in KEYS and k != "x"]
        if extra: raise SystemExit(f"unknown span keys {extra}")
        out.append(f"<s {' '.join(marks)}>{esc(s['x'])}</s>" if marks else esc(s["x"]))
    return "".join(out)


TAG = re.compile(r'<s ([^>]*)>(.*?)</s>', re.S)
ATTR = re.compile(r'(\w+)(?:=("(?:[^"\\]|\\.)*"|-?\d+))?')


def from_markup(m):
    spans, i = [], 0
    def plain(t):
        if t: spans.append({"x": unesc(t)})
    for t in TAG.finditer(m):
        plain(m[i:t.start()])
        s = {}
        for k, v in ATTR.findall(t.group(1)):
            s[k] = 1 if v == "" else json.loads(v)
        s["x"] = unesc(t.group(2)); spans.append(s); i = t.end()
    plain(m[i:])
    if "<s" in re.sub(TAG, "", m) or "</s>" in re.sub(TAG, "", m): raise ValueError(f"broken tag in: {m[:120]}")
    # neighbours with the same marks are one span
    out = []
    for s in spans:
        if out and {k: v for k, v in out[-1].items() if k != "x"} == {k: v for k, v in s.items() if k != "x"}: out[-1]["x"] += s["x"]
        else: out.append(s)
    return out


def sentences(m):
    """Cut at '. ', '? ', '! ' (outside tags, not after an abbreviation) before a capital, a quote or a tag."""
    cuts, depth = [0], 0
    for i, c in enumerate(m):
        if m.startswith("<s ", i): depth += 1
        elif m.startswith("</s>", i): depth -= 1
        if depth == 0 and c in ".?!" and m[i + 1:i + 2] == " " and re.match(r"[A-ZÀ-ÝŒ«(<]", m[i + 2:i + 3] or "") and not ABBR.search(m[max(0, i - 8):i]):
            cuts.append(i + 2)
    return [m[a:b] for a, b in zip(cuts, cuts[1:] + [len(m)]) if m[a:b]]


def load(title):
    row = sqlite3.connect(DB).execute("SELECT id, blocks, notes FROM articles WHERE title = ?", (title,)).fetchone()
    return row[0], json.loads(row[1]), json.loads(row[2] or "[]")


def extract(title, out):
    _, blocks, notes = load(title)
    with open(out, "w") as f:
        for i, b in enumerate(blocks):
            if b["t"] in ("p", "h"): f.write(json.dumps({"k": f"p{i}", "fr": sentences(to_markup(b["s"]))}, ensure_ascii=False) + "\n")
        for i, n in enumerate(notes):
            f.write(json.dumps({"k": f"n{i + 1}", "fr": sentences(to_markup(n))}, ensure_ascii=False) + "\n")
    # the cut must give the paragraph back, and the markup its spans
    for line in open(out):
        d = json.loads(line); k = d["k"]
        spans = blocks[int(k[1:])]["s"] if k[0] == "p" else notes[int(k[1:]) - 1]
        assert from_markup("".join(d["fr"])) == from_markup(to_markup(spans)), k


def check(fr, eo):
    """The tags that must come through: notes, drawing letters, figure calls, article links (by value)."""
    def keep(m): return sorted((k, v) for t in TAG.finditer(m) for k, v in ATTR.findall(t.group(1)) if k in ("n", "lf", "ff", "l"))
    a, b = keep("".join(fr)), keep("".join(eo))
    return [] if a == b else [f"tags differ: {sorted(set(a) ^ set(b))}"]


def build(title, src, out):
    aid, blocks, notes = load(title)
    lines = {d["k"]: d for d in map(json.loads, open(src))}
    problems = []
    def one(k, spans):
        d = lines.get(k)
        if not d: problems.append(f"{k}: missing"); return spans, []
        if len(d["eo"]) != len(d["fr"]): problems.append(f"{k}: {len(d['fr'])} French sentences, {len(d['eo'])} Esperanto"); return spans, []
        problems.extend(f"{k}: {p}" for p in check(d["fr"], d["eo"]))
        # the Esperanto, with for each French sentence the plain-text range of its Esperanto
        eo_spans, seg, at = [], [], 0
        text = "".join(d["eo"])
        plain = lambda m: "".join(s["x"] for s in from_markup(m)) if m else ""
        # his sentence as shown on a long press: without the note calls, which would stick to the words
        french = lambda m: "".join(s["x"] for s in from_markup(m) if "n" not in s).strip()
        for fr_m, eo_m in zip(d["fr"], d["eo"]):
            n = len(plain(eo_m))
            if eo_m == "" and seg: seg[-1][2] += " " + french(fr_m)
            else: seg.append([at, at + n, french(fr_m)])
            at += n
        try: eo_spans = from_markup(text)
        except ValueError as e: problems.append(f"{k}: {e}"); return spans, []
        return eo_spans, seg
    eo_blocks, eo_notes, segs, nsegs = [], [], {}, {}
    for i, b in enumerate(blocks):
        if b["t"] in ("p", "h"):
            s, sg = one(f"p{i}", b["s"]); eo_blocks.append(dict(b, s=s)); segs[i] = sg
        else: eo_blocks.append(b)
    for i, n in enumerate(notes):
        s, sg = one(f"n{i + 1}", n); eo_notes.append(s); nsegs[i + 1] = sg
    for p in problems: print("PROBLEM", p, file=sys.stderr)
    json.dump({"article": aid, "blocks": eo_blocks, "notes": eo_notes, "fr": {"blocks": segs, "notes": nsegs}},
              open(out, "w"), ensure_ascii=False, separators=(",", ":"))
    print(f"{out}: {len(eo_blocks)} blocks, {len(eo_notes)} notes, {len(problems)} problems")


def checkfile(src, out):
    """A translator's file against its French: same lines, one Esperanto per sentence, tags kept, markup sound."""
    fr = {d["k"]: d for d in map(json.loads, open(src))}
    bad = 0
    try: eo = [json.loads(l) for l in open(out) if l.strip()]
    except ValueError as e: print("NOT JSON LINES:", e); return
    seen = set()
    for d in eo:
        k = d.get("k"); seen.add(k)
        if k not in fr: print(k, "not in the French"); bad += 1; continue
        if d.get("fr") != fr[k]["fr"]: print(k, "the French was changed"); bad += 1
        if len(d.get("eo", [])) != len(fr[k]["fr"]): print(k, f"{len(fr[k]['fr'])} French sentences, {len(d.get('eo', []))} Esperanto"); bad += 1; continue
        if d["eo"] and d["eo"][0] == "": print(k, "the first Esperanto sentence is empty"); bad += 1
        for p in check(fr[k]["fr"], d["eo"]): print(k, p); bad += 1
        try: from_markup("".join(d["eo"]))
        except ValueError as e: print(k, e); bad += 1
    for k in fr:
        if k not in seen: print(k, "missing"); bad += 1
    print("OK" if not bad else f"{bad} problems")


if __name__ == "__main__":
    {"extract": extract, "build": build, "check": checkfile}[sys.argv[1]](*sys.argv[2:])
