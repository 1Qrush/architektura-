"""The translations of his Latin and Old French quotes, for the app: perso/quotes/out-*.jsonl → app/src/main/assets/quotes.json.

Ours, not his: the app shows them behind a "trad." mark, in a panel that says so. Latin: French and Esperanto; Old
French: Esperanto only. Each quote must be found, as given, in its paragraph or note, in French and in the Esperanto
article (where the quotes stay as printed); the misses are listed and left out.

    python3 -I pipeline/build_quotes.py
"""
import difflib
import glob
import json
import os
import re
import sqlite3
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DB = os.path.join(ROOT, 'app/src/main/assets/dictionnaire.db')
EO = os.path.join(ROOT, 'app/src/main/assets/eo/articles')
OUT = os.path.join(ROOT, 'app/src/main/assets/quotes.json')
NOTES_IN = os.path.join(ROOT, 'pipeline/translator_notes.json')
NOTES_OUT = os.path.join(ROOT, 'app/src/main/assets/notes.json')
OTHER_NAMES = os.path.join(ROOT, 'pipeline/other_names.json')
READER_NOTES = os.path.join(ROOT, 'perso/quotes/reader-notes.jsonl')


def plain(spans):
    """A paragraph's text without its note calls, as the app searches it."""
    return ''.join(s.get('x', '') for s in spans if not s.get('n'))


def parts(blocks, notes):
    return {('b', i): plain(b['s']) for i, b in enumerate(blocks) if b.get('s')} | {('n', i): plain(n) for i, n in enumerate(notes)}


def anchor(quote, text):
    """The shortest end of the quote, after its last bracket, found once in the text (at least 12 characters)."""
    end = quote.rstrip(' .,;:…»')
    end = end[end.rfind(')') + 1:] if ')' in end else end
    for n in range(12, len(end) + 1):
        t = end[-n:]
        if text.count(t) == 1:
            return t
        if text.count(t) == 0:
            break
    return aligned(quote, text)


def aligned(quote, text):
    """Where the quote ends in a text that differs from it a little (a gloss translated, a misprint corrected): from
    the last stretch they share, then the text's own end, as an anchor found once in it."""
    m = difflib.SequenceMatcher(None, quote, text, autojunk=False)
    blocks = [b for b in m.get_matching_blocks() if b.size >= 8]
    if not blocks or sum(b.size for b in blocks) < .6 * len(quote):
        return None
    b = blocks[-1]
    a_end, end = b.a + b.size, b.b + b.size
    rest = quote[a_end:]
    if ')' in rest:
        close = text.find(')', end)
        end = close + 1 if close >= 0 else end
    else:
        end = min(len(text), end + len(rest.rstrip(' .,;:…»')))
    for n in range(12, end + 1):
        if text.count(text[end - n:end]) == 1:
            return text[end - n:end]
    return None


# Where a passage ends when the guillemets do not say it (checked by hand against the translation): article, block
# of the quote → block of the passage's last line. 35 b199 stops at b202: b204–207 belong to the quote on b208.
PASSAGE_END = {
    (35, 191): 194, (35, 199): 202, (35, 208): 212, (35, 217): 232, (35, 235): 237, (467, 4): 7, (140, 325): 326,
    (32, 17): 18, (242, 30): 32, (242, 155): 158, (444, 115): 127, (261, 2): 6, (289, 39): 40,
}


def to_passage_end(out, db):
    """A quote in verse printed one line a paragraph: its mark after the passage's last line (the translation covers
    the passage), when the lines between are short and carry no other quote. The passage: up to the paragraph that
    closes the guillemet opened before it."""
    moved = []
    for a, qs in out.items():
        blocks = json.loads(db.execute('SELECT blocks FROM articles WHERE id = ?', (int(a),)).fetchone()[0])
        p = os.path.join(EO, f'{a}.json')
        eo_blocks = json.load(open(p, encoding='utf-8'))['blocks'] if os.path.exists(p) else None
        texts = [plain(b['s']) if b.get('t') == 'p' and b.get('s') else None for b in blocks]
        taken = {q['i'] for q in qs if q['k'] == 'b'}
        for q in qs:
            if q['k'] != 'b':
                continue
            j = PASSAGE_END.get((int(a), q['i']))
            if j is not None:
                if j in taken or texts[j] is None:
                    print(f"  PASSAGE_END {a} b{q['i']} → b{j}: taken or empty", file=sys.stderr)
                    continue
                last = texts[j].split('»')[0].rstrip(' \u00a0\u202f') if '»' in texts[j] else texts[j].rstrip(' \u00a0\u202f')
                move(a, q, j, last, eo_blocks, moved, taken)
                continue
            if '»' in texts[q['i']][texts[q['i']].find(q['q']) + len(q['q']):]:
                continue
            # inside a guillemet still open at the quote's end?
            before = '\n'.join(t or '' for t in texts[max(0, q['i'] - 60):q['i']]) + texts[q['i']][:texts[q['i']].find(q['q']) + len(q['q'])]
            if before.rfind('«') <= before.rfind('»'):
                continue
            j = q['i'] + 1
            while j < len(texts) and j - q['i'] < 40 and texts[j] is not None and len(texts[j]) < 160 and '»' not in texts[j] and j not in taken:
                j += 1
            if j >= len(texts) or texts[j] is None or '»' not in texts[j] or j in taken or len(texts[j]) >= 160:
                continue
            last = texts[j][:texts[j].find('»')].rstrip(' \u00a0\u202f')
            if len(last) < 4:
                continue
            move(a, q, j, last, eo_blocks, moved, taken)
    return moved


def move(a, q, j, last, eo_blocks, moved, taken):
    """The quote's mark after the end of line j (its text without the closing guillemet: [last])."""
    new = last[-min(len(last), 40):]
    eo_new = None
    if eo_blocks is not None:
        et = plain(eo_blocks[j]['s']) if eo_blocks[j].get('s') else ''
        if new not in et:
            e = (et.split('»')[0] if '»' in et else et).rstrip(' \u00a0\u202f')
            if len(e) < 4:
                return
            eo_new = e[-min(len(e), 40):]
    moved.append(f"{a} b{q['i']} → b{j}")
    q['i'], q['q'] = j, new
    q.pop('qe', None)
    if eo_new:
        q['qe'] = eo_new
    taken.add(j)


def build_notes():
    """The translator's notes on our words (pipeline/translator_notes.json): each at the first use of its word in every
    article of its language (paragraphs first, then notes) → assets/notes.json."""
    notes = json.load(open(NOTES_IN, encoding='utf-8'))
    out, count = {}, {}
    for p in sorted(glob.glob(os.path.join(EO, '*.json'))):
        a = os.path.basename(p)[:-5]
        o = json.load(open(p, encoding='utf-8'))
        seq = [('b', i, plain(b['s'])) for i, b in enumerate(o['blocks']) if b.get('s')] + [('n', i, plain(n)) for i, n in enumerate(o['notes'])]
        for n in notes:
            if n['lang'] != 'eo':
                continue
            pat = re.compile(r'\b' + (n['pattern'] if 'pattern' in n else re.escape(n['stem']) + r'\w*'), re.I)
            for k, i, t in seq:
                m = pat.search(t)
                if m:
                    out.setdefault(a, []).append({'k': k, 'i': i, 'q': m.group(0), 'l': 'eo', 't': n['text']})
                    key = n.get('stem') or n['pattern']
                    count[key] = count.get(key, 0) + 1
                    break
    # the other names at the head of some articles: one note after the list, in French and in Esperanto
    other = json.load(open(OTHER_NAMES, encoding='utf-8'))
    db = sqlite3.connect(DB)
    for a, i, fr, eo in other['articles']:
        b = json.loads(db.execute('SELECT blocks FROM articles WHERE id = ?', (a,)).fetchone()[0])
        o = json.load(open(os.path.join(EO, f'{a}.json'), encoding='utf-8'))
        for lang, q, spans in (('fr', fr, b[i]['s']), ('eo', eo, o['blocks'][i]['s'])):
            if q not in plain(spans):
                sys.exit(f'other names: {a} block {i}: not in the {lang} text: {q}')
            out.setdefault(str(a), []).append({'k': 'b', 'i': i, 'q': q, 'l': lang, 't': other[lang]})
    count['other names'] = len(other['articles'])
    with open(NOTES_OUT, 'w', encoding='utf-8') as f:
        json.dump(out, f, ensure_ascii=False, separators=(',', ':'))
    print('notes:', ', '.join(f'{k} in {v} articles' for k, v in count.items()), '→', os.path.relpath(NOTES_OUT, ROOT))


def main():
    db = sqlite3.connect(DB)
    fr_cache, eo_cache = {}, {}
    out, misses, count = {}, [], {'la': 0, 'fro': 0}
    for path in sorted(glob.glob(os.path.join(ROOT, 'perso/quotes/out-*.jsonl'))):
        for line in open(path, encoding='utf-8'):
            if not line.strip():
                continue
            q = json.loads(line)
            a = q['id']
            if a not in fr_cache:
                b, n = db.execute('SELECT blocks, notes FROM articles WHERE id = ?', (a,)).fetchone()
                fr_cache[a] = parts(json.loads(b), json.loads(n or '[]'))
                p = os.path.join(EO, f'{a}.json')
                o = json.load(open(p, encoding='utf-8')) if os.path.exists(p) else None
                eo_cache[a] = parts(o['blocks'], o['notes']) if o else {}
            key = (q['kind'], q['i'])
            if q['quote'] not in fr_cache[a].get(key, ''):
                misses.append(f"{a} {key}: not in the French: {q['quote'][:70]}")
                continue
            entry = {'k': q['kind'], 'i': q['i'], 'q': q['quote'], 'l': q['lang'], 'fr': q.get('fr', '') if q['lang'] == 'la' else '', 'eo': q['eo']}
            eo_text = eo_cache[a].get(key, '')
            if eo_cache[a] and q['quote'] not in eo_text:
                # the Esperanto article translates his glosses in brackets and corrects some misprints: its end then
                tail = anchor(q['quote'], eo_text)
                if tail is None:
                    misses.append(f"{a} {key}: not in the Esperanto (the French only): {q['quote'][-70:]}")
                    if q['lang'] != 'la':
                        continue
                else:
                    entry['qe'] = tail
            out.setdefault(str(a), []).append(entry)
            count[q['lang']] += 1
    # the translator's notes under some translations (a misprint read otherwise, a doubtful reading)
    if os.path.exists(READER_NOTES):
        rn = {}
        for r in map(json.loads, filter(str.strip, open(READER_NOTES, encoding='utf-8'))):
            # several quotes in one paragraph: the note names its quote
            rn[(r['id'], r['kind'], r['i'], r['quote']) if 'quote' in r else (r['id'], r['kind'], r['i'])] = r
        for a, qs in out.items():
            for q in qs:
                r = rn.get((int(a), q['k'], q['i'], q['q'])) or rn.get((int(a), q['k'], q['i']))
                if r:
                    if r.get('note_fr') and q['l'] == 'la': q['nfr'] = r['note_fr']
                    if r.get('note_eo'): q['neo'] = r['note_eo']
    moved = to_passage_end(out, db)
    with open(OUT, 'w', encoding='utf-8') as f:
        json.dump(out, f, ensure_ascii=False, separators=(',', ':'))
    print(f"{count['la']} Latin, {count['fro']} Old French, in {len(out)} articles → {os.path.relpath(OUT, ROOT)}")
    for m in moved:
        print('  moved', m)
    for m in misses:
        print('  miss', m)


if __name__ == '__main__':
    main()
    build_notes()
