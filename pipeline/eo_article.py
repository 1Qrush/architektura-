"""Esperanto translations of articles: the French cut into sentences for the translator, and the translation built
into the app's asset.

  extract TITLE OUT.jsonl    one line per paragraph or note of the article in the database: {"k": "p12" | "n3",
                             "fr": [sentence, ...]}, each sentence in the inline markup below
  check FR.jsonl EO.jsonl    a translator's file against its French (the same lines, tags kept)
  title TITLE                the article's Esperanto title (see eo_title)
  build TITLE IN.jsonl OUT   the translated lines ({"k", "fr", "eo": [one per French sentence; "" when the previous
                             Esperanto sentence also renders this one]}) → the app's JSON: the Esperanto blocks and
                             notes, in the database's format, and for each the French sentences with the Esperanto
                             character range they became (for the long tap that shows the original)

In the build, the text of a link to another article ({"l": id}) that still reads as that article's French title
("vd. Construction") becomes its Esperanto title, in the case of the original ("vd. l'article construction" →
"konstruado"); links with another text are listed and left as they are.

Markup: a span with marks is <s b i sc sup l=54 pl="P#Paris" n=1 lf=3 ff=3>text</s> (its keys from the database's
JSON); plain text stays bare. Figures ("fig" blocks) are not text and are copied as they are.
"""
import json, os, re, sqlite3, sys, unicodedata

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


EO_DIR = os.path.join(os.path.dirname(os.path.abspath(__file__)), "eo")
TSV = "app/src/main/assets/eo.tsv"


def fold(t):
    t = unicodedata.normalize("NFD", t.lower())
    return "".join(c for c in t if unicodedata.category(c) != "Mn").replace("œ", "oe").replace("æ", "ae").replace("’", "'")


_tsv = None
def app_words():
    """The app's own words (assets/eo.tsv): French → Esperanto."""
    global _tsv
    if _tsv is None:
        _tsv = {}
        if os.path.exists(TSV):
            for l in open(TSV, encoding="utf-8"):
                if l.strip() and not l.startswith("#") and "\t" in l:
                    a, b = l.rstrip("\n").split("\t", 1); _tsv[a] = b
    return _tsv


def lines_of(title):
    """The translated lines of an article (pipeline/eo/<title>.jsonl), or None."""
    f = os.path.join(EO_DIR, title + ".jsonl")
    return [json.loads(l) for l in open(f, encoding="utf-8") if l.strip()] if os.path.exists(f) else None


def _cap(t): return t[:1].upper() + t[1:]


def eo_title(fr_title, first, body="", parent=None):
    """The Esperanto title of an article, from its translation: the headword that opens it (its leading bold spans,
    "KATEDRALO" → "Katedralo"), with the remark in brackets after it when the French title has one ("ARTOJ
    (liberalaj)" → "Artoj (liberalaj)"). A word of the headword that the text writes only with a capital stays so
    ("Arkeo de Noa"). A part of a long article ("Construction — Voûtes", opened by "volboj" in small capitals) is
    [parent] — "Volboj"; an article opened by no headword (Cloître: verses) takes the app's word for its title
    (eo.tsv), else stays French. [first]: the spans of its first paragraph; [body]: its whole Esperanto text."""
    lead = []
    for s in first:
        if s.get("b") and "ff" not in s and "lf" not in s and "n" not in s: lead.append(s)
        else: break
    rest = "".join(s["x"] for s in first[len(lead):len(lead) + 4])
    head = re.sub(r"\s+", " ", "".join(s["x"] for s in lead)).strip().rstrip(".,; ")
    if head.endswith("("): head = head[:-1].strip()
    if not head and first and (first[0].get("sc") or first[0].get("i")):
        # "ŝtonpavimo uzata kiel tegmentkovraĵo." (small capitals, then italics): up to the first full stop
        head = re.split(r"[.(]", re.sub(r"\s+", " ", "".join(s["x"] for s in first)))[0].strip(" ,;")
        if " — " in fr_title and parent:
            return parent + " — " + _cap(head.lower())
        rest = ""
    if not head:
        return app_words().get(fr_title, fr_title)
    t = head.lower()
    if "(" in fr_title and "(" not in t:
        m = re.match(r"\s*\(([^()]{1,40})\)", rest)
        if m: t += " (" + m.group(1).strip(" .").lower() + ")"
    # the words written mid-sentence: with a capital (a name), or without
    words = set(re.findall(r"(?<=[a-zĉĝĥĵŝŭ,;] )\w+", body)) | set(w for w in re.findall(r"\w+", body) if w.islower())
    t = re.sub(r"\w+", lambda m: m.group(0).capitalize() if len(m.group(0)) > 2 and m.group(0).capitalize() in words
               and m.group(0) not in words else m.group(0), t)
    return _cap(t)


_titles = {}
def title_of(fr_title):
    """eo_title from the translated lines (pipeline/eo/<title>.jsonl); None when there are none."""
    if fr_title not in _titles:
        ls = lines_of(fr_title)
        if not ls: _titles[fr_title] = None; return None
        firsts = [d for d in ls if d["k"].startswith("p")]
        first = from_markup("".join(firsts[0]["eo"])) if firsts else []
        body = " ".join("".join(s["x"] for s in from_markup("".join(d["eo"]))) for d in ls)
        parent = title_of(fr_title.split(" — ")[0]) if " — " in fr_title else None
        _titles[fr_title] = eo_title(fr_title, first, body, parent)
    return _titles[fr_title]


def link_text(text, fr_title, eo):
    """The Esperanto title [eo] in place of [text] when [text] is the French title [fr_title] (case and accents
    aside, maybe plural, maybe without the title's remark in brackets), in its case; else None."""
    core = text.strip()
    key = fold(core)
    full, short = fold(fr_title), fold(re.sub(r"\s*\([^)]*\)", "", fr_title)).strip()
    flat = " ".join(re.sub(r"[()]", " ", full).split())          # "Arts libéraux" for "Arts (libéraux)"
    if key in (full, short, flat): plural = False
    elif full.endswith("s") and key in (full[:-1], short[:-1]): plural = None      # "Ardoise" for "Ardoises"
    elif key.endswith("s") and key[:-1] in (full, short): plural = True
    elif key.endswith("x") and key[:-1] in (full, short): plural = True
    else: return None
    e = eo if key not in (short, short[:-1]) or full == short else re.sub(r"\s*\([^)]*\)", "", eo).strip()
    if plural and " " not in e and e.endswith("o"): e += "j"
    if plural is None and " " not in e and e.endswith("oj"): e = e[:-1]
    if core[:1].islower(): e = e.lower()
    elif len(core) > 1 and core.isupper(): e = e.upper()
    lead, trail = text[:len(text) - len(text.lstrip())], text[len(text.rstrip()):]
    return lead + e + trail


_frtitles = None
def fr_titles():
    global _frtitles
    if _frtitles is None: _frtitles = dict(sqlite3.connect(DB).execute("SELECT id, title FROM articles"))
    return _frtitles


def eo_links(m, kept):
    """The markup [m] with each link's French title as text made Esperanto (see link_text); the others in [kept]."""
    def one(t):
        attrs = dict((k, v) for k, v in ATTR.findall(t.group(1)))
        if "l" not in attrs: return t.group(0)
        target = fr_titles().get(int(attrs["l"]))
        eo = title_of(target) if target else None
        text = unesc(t.group(2))
        new = link_text(text, target, eo) if eo else None
        if new is None: kept.append((int(attrs["l"]), target, text)); return t.group(0)
        return f"<s {t.group(1)}>{esc(new)}</s>"
    return TAG.sub(one, m)


def build(title, src, out):
    aid, blocks, notes = load(title)
    lines = {d["k"]: d for d in map(json.loads, open(src))}
    problems, kept = [], []
    def one(k, spans):
        d = lines.get(k)
        if not d: problems.append(f"{k}: missing"); return spans, []
        if len(d["eo"]) != len(d["fr"]): problems.append(f"{k}: {len(d['fr'])} French sentences, {len(d['eo'])} Esperanto"); return spans, []
        problems.extend(f"{k}: {p}" for p in check(d["fr"], d["eo"]))
        # the links' texts in Esperanto, before the ranges are counted
        d = dict(d, eo=[eo_links(m, kept) for m in d["eo"]])
        # the Esperanto, with for each French sentence the plain-text range of its Esperanto
        eo_spans, seg, at = [], [], 0
        text = "".join(d["eo"])
        plain = lambda m: "".join(s["x"] for s in from_markup(m)) if m else ""
        # his sentence as shown on a long press, without the note calls (which would stick to the words): kept as
        # its range in his paragraph's text without note calls, which the app has already, rather than a copy
        french = lambda m: "".join(s["x"] for s in from_markup(m) if "n" not in s)
        fpos = 0
        for fr_m, eo_m in zip(d["fr"], d["eo"]):
            n, f = len(plain(eo_m)), french(fr_m)
            fa, fb = fpos + len(f) - len(f.lstrip()), fpos + len(f.rstrip())
            if eo_m == "" and seg: seg[-1][3] = max(seg[-1][3], fb)
            else: seg.append([at, at + n, fa, max(fa, fb)])
            at += n; fpos += len(f)
        if fpos != len("".join(s["x"] for s in spans if "n" not in s)): problems.append(f"{k}: the French sentences are not his paragraph")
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
    for l, t, x in kept: print(f"LINK KEPT {title!r}: l={l} ({t}) {x!r}", file=sys.stderr)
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
    {"extract": extract, "build": build, "check": checkfile, "title": lambda t: print(title_of(t))}[sys.argv[1]](*sys.argv[2:])
