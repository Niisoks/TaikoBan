"""Turns the fetched taikotime.blogspot.com list posts and published sheets into one song catalogue.

Reads  <scratch>/taikotime/posts/*.html and <scratch>/taikotime/sheets/*.csv  (fetched slowly, kept out of git)
Writes <scratch>/taikotime/rows.json       one row per (game, song) as found
       <scratch>/taikotime/report.txt      what each source gave
Run with python -I -X utf8.
"""
import csv
import glob
import html
import io
import json
import os
import re
import sys
from collections import Counter, defaultdict

HERE = os.path.dirname(os.path.abspath(__file__))
BASE = os.path.join(HERE, 'taikotime')
POSTS = os.path.join(BASE, 'posts')
SHEETS = os.path.join(BASE, 'sheets')

GENRES = [  # heading words -> the app's Genre names
    (r'namco\s*original|namco', 'NAMCO_ORIGINAL'),
    (r'game\s*music|game', 'GAME_MUSIC'),
    (r'classical|classic', 'CLASSICAL'),
    (r'vocaloid', 'VOCALOID_MUSIC'),
    (r'variety|children|folk|kids|douyou|ondo|exercise|nursery|sport|ensemble', 'VARIETY'),
    (r'anime', 'ANIME'),
    (r'j-?pop|pops?|popular', 'POP'),
]
SKIP_HEADINGS = re.compile(r'deleted|removed', re.I)
HEADING = re.compile(r'(namco\s*original|game\s*music|classical|classic|vocaloid|variety|children\s*/?\s*folk|children|anime|j-?pop|pops?|deleted)\b[^A-Za-z]*(?:\([^)]*\))?\s*$', re.I)


def clean(s):
    return re.sub(r'\s+', ' ', html.unescape(re.sub(r'<[^>]+>', ' ', s)).replace('\xa0', ' ').replace('　', ' ')).strip()


def genre_of(heading):
    h = heading.lower()
    if SKIP_HEADINGS.search(h):
        return 'SKIP'
    for pat, g in GENRES:
        if re.search(pat, h):
            return g
    return None


def has_jp(s):
    return bool(re.search(r'[぀-ヿ㐀-鿿]', s))


STAR = re.compile(r'(?:&#9733;|★)\s*(\d+)')
XSTAR = re.compile(r'^\s*(?:<[^>]+>\s*)*x\s*(\d+)', re.I)


def parse_title_cell(cell):
    """English title, Japanese title, artist, from the cell's HTML (several layouts, see the notes at the top)."""
    cell = re.sub(r'<img[^>]*>', '', cell)
    segs = re.split(r'<br\s*/?>', cell)
    en = jp = artist = ''
    for i, seg in enumerate(segs):
        bold = [clean(b) for b in re.findall(r'<b[^>]*>(.*?)</b>', seg, re.S) if clean(b)]
        small = [clean(s) for s in re.findall(r'<span[^>]*x-small[^>]*>(.*?)</span>', seg, re.S) if clean(s)]
        text = clean(seg)
        if not text:
            continue
        if i == 0 or not en:
            first = bold[0] if bold else text
            m = re.match(r'^(.*?)\s*[(（]([^()（）]*[぀-ヿ㐀-鿿][^()（）]*)[)）]\s*$', first)
            if m and not has_jp(m.group(1)):
                en, jp = m.group(1).strip(), jp or m.group(2).strip()
            elif has_jp(first) and not any(c.isascii() and c.isalpha() for c in first):
                jp = jp or first
            else:
                en = first
            if small:
                artist = artist or small[0]
            elif len(bold) > 1 and not has_jp(bold[1]):
                artist = artist or bold[1]
            continue
        # later lines: an artist line, or the Japanese title (optionally followed by ／artist)
        if has_jp(text) and not jp:
            jp = re.split(r'\s*[／/]\s*', bold[0] if bold else text, 1)[0].strip()
            continue
        if small and not artist:
            artist = small[0]
        elif not has_jp(text) and not artist and len(text) < 90:
            artist = text
    # a title that is only Japanese stays Japanese-only
    return en, jp, artist


def split_artist(artist):
    """Session-style 'Kenshi Yonezu/TBS Series ... Theme Song': the artist, then what it is from."""
    m = re.match(r'^(.*?)/(.*(?:theme song|series|opening|ending|tv|drama|movie|from).*)$', artist, re.I)
    return (m.group(1).strip(), m.group(2).strip()) if m else (artist.strip(), '')


def rows_from_post(path):
    h = open(path, encoding='utf-8', errors='replace').read()
    t = re.search(r"class='post-title[^']*'[^>]*>(.*?)</h3>", h, re.S)
    title = clean(t.group(1)) if t else os.path.basename(path)
    m = re.search(r"post-body[^>]*>(.*?)<div class='post-footer", h, re.S)
    body = m.group(1) if m else ''
    out, notes = [], Counter()
    pos = 0
    for tm in re.finditer(r'<table.*?</table>', body, re.S):
        before = clean(body[max(pos, tm.start() - 600):tm.start()])
        pos = tm.end()
        hm = HEADING.search(before[-140:])
        genre = genre_of(hm.group(1)) if hm else None
        for r in re.findall(r'<tr.*?</tr>', tm.group(0), re.S):
            cells = re.findall(r'<td[^>]*>(.*?)</td>', r, re.S)
            first_star = None
            for i, c in enumerate(cells):
                if STAR.search(c) or XSTAR.match(re.sub(r'&nbsp;', ' ', c)):
                    first_star = i
                    break
            if first_star is None:
                continue
            title_cell = next((cells[i] for i in range(first_star - 1, -1, -1) if clean(cells[i]) and not re.fullmatch(r'[\d.]+', clean(cells[i]))), None)
            if title_cell is None:
                notes['no title cell'] += 1
                continue
            ti = cells.index(title_cell)
            stars = []
            for c in cells[ti + 1:ti + 6]:
                sm = STAR.search(c) or XSTAR.match(re.sub(r'&nbsp;', ' ', c))
                stars.append(int(sm.group(1)) if sm else None)
            while stars and stars[-1] is None:
                stars.pop()
            if sum(1 for x in stars if x is not None) < 3:
                continue
            en, jp, artist = parse_title_cell(title_cell)
            if not en and not jp:
                notes['empty title'] += 1
                continue
            artist, series = split_artist(artist)
            if genre == 'SKIP':
                notes['skipped section'] += 1
                continue
            if genre is None:
                notes['unknown genre'] += 1
            out.append(dict(en=en, jp=jp, artist=artist, series=series, genre=genre, stars=stars))
    return title, out, notes


def star_of(c):
    m = re.match(r'^\s*\u2605\s*(\d+)', c)
    return int(m.group(1)) if m else None


def parse_block(block, cells, genre, out, notes, title_col):
    lines = [l.strip() for l in block.split('\n') if l.strip()]
    first = lines[0]
    am = re.match(r'^(.*?)\s*[\u3010\[]([^\u3011\]]*)[\u3011\]]\s*(.*)$', first)
    en, artist = (am.group(1).strip(), am.group(2).strip()) if am else (first, '')
    jp = ''
    for l in lines[1:]:
        if has_jp(l):
            jp = re.split(r'\s*\uff0f\s*', l, 1)[0].strip()
            break
    if has_jp(en) and not jp and not any(c.isascii() and c.isalpha() for c in en):
        en, jp = '', en
    stars = [star_of(c) for c in cells[title_col + 1:title_col + 6]]
    while stars and stars[-1] is None:
        stars.pop()
    if sum(1 for x in stars if x is not None) < 2:
        return
    if genre == 'SKIP':
        notes['skipped section'] += 1
        return
    out.append(dict(en=en, jp=jp, artist=artist, series='', genre=genre, stars=stars))


def rows_from_sheet(path):
    """Each row's title cell is the text just before a run of star cells ('-' counts as a place, for a difficulty the song lacks)."""
    out, notes = [], Counter()
    genre_cols = []      # columns whose header cell says 'Genre'
    heading_genre = None
    for cells in csv.reader(io.StringIO(open(path, encoding='utf-8', errors='replace').read())):
        cells = cells + [''] * (24 - len(cells))
        low = [c.strip().lower() for c in cells]
        if 'genre' in low and not any(star_of(c) for c in cells):
            genre_cols = [i for i, c in enumerate(low) if c == 'genre']
            continue
        starred = [i for i, c in enumerate(cells) if star_of(c) is not None]
        if starred:
            groups, cur = [], [starred[0]]
            for i in starred[1:]:
                if i - cur[-1] > 2:
                    groups.append(cur)
                    cur = [i]
                else:
                    cur.append(i)
            groups.append(cur)
            for grp in groups:
                j = grp[0] - 1
                while j >= 0 and (not cells[j].strip() or cells[j].strip() == '-'):
                    j -= 1
                if j < 0 or len(grp) < 2:
                    continue
                tcol = j
                gcol = max((g for g in genre_cols if g < tcol), default=None)
                gword = cells[gcol].strip() if gcol is not None else ''
                genre = genre_of(gword) if gword else heading_genre
                if gword and genre is None:
                    notes['unknown genre word'] += 1
                parse_block(cells[tcol].strip(), cells, genre, out, notes, tcol)
            continue
        # a lone word in column B on its own row is a section heading ("Pops", "Anime", ...)
        if cells[1].strip() and not cells[2].strip() and not any(c.strip() for c in cells[3:9]):
            g = genre_of(cells[1].strip())
            if g:
                heading_genre = g
    return out, notes


def main():
    rows, report = [], []
    for f in sorted(glob.glob(os.path.join(POSTS, '20*.html'))):
        title, got, notes = rows_from_post(f)
        slug = os.path.basename(f)[:-5]
        report.append((slug, title, len(got), dict(notes)))
        for r in got:
            r['game_post'] = slug
            r['source'] = 'table'
            rows.append(r)
    # sheets belong to the post that embeds them
    owner = defaultdict(list)
    for f in sorted(glob.glob(os.path.join(POSTS, '20*.html'))):
        h = open(f, encoding='utf-8', errors='replace').read()
        m = re.search(r"post-body[^>]*>(.*?)<div class='post-footer", h, re.S)
        for src in re.findall(r'<iframe[^>]+src=["\']([^"\']+)', m.group(1) if m else ''):
            g = re.search(r'gid=(\d+)', html.unescape(src))
            if g:
                owner[g.group(1)].append(os.path.basename(f)[:-5])
    for f in sorted(glob.glob(os.path.join(SHEETS, '*.csv'))):
        gid = os.path.basename(f)[:-4]
        got, notes = rows_from_sheet(f)
        for slug in owner.get(gid, ['?']):
            report.append((slug, 'sheet ' + gid, len(got), dict(notes)))
            for r in got:
                r2 = dict(r)
                r2['game_post'] = slug
                r2['source'] = 'sheet'
                rows.append(r2)
    json.dump(rows, open(os.path.join(BASE, 'rows.json'), 'w', encoding='utf-8'), ensure_ascii=False)
    with open(os.path.join(BASE, 'report.txt'), 'w', encoding='utf-8') as out:
        for slug, title, n, notes in report:
            out.write(f'{n:5d}  {slug[:60]:60s} {title[:40]:40s} {notes}\n')
    print(len(rows), 'rows;', sum(1 for r in report if r[2]), 'sources with songs of', len(report))


if __name__ == '__main__':
    main()
