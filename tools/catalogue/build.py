"""Merges taikotime/rows.json (one row per game and song) into one song catalogue.

Writes app/src/main/assets/catalogue/songs.json (path given as argv[1]) and prints what it did.
`builtin` songs already in the app keep their ids (argv[2] is a json list of [id, en, jp]).
Run with python -I -X utf8.
"""
import hashlib
import html
import json
import os
import re
import sys
import unicodedata
from collections import Counter, defaultdict

HERE = os.path.dirname(os.path.abspath(__file__))
BASE = os.path.join(HERE, 'taikotime')
OUT = sys.argv[1]
BUILTIN = json.load(open(sys.argv[2], encoding='utf-8')) if len(sys.argv) > 2 else []

rows = json.load(open(os.path.join(BASE, 'rows.json'), encoding='utf-8'))


# ---------------------------------------------------------------- games
def post_title(slug):
    h = open(os.path.join(BASE, 'posts', slug + '.html'), encoding='utf-8', errors='replace').read()
    t = re.search(r"class='post-title[^']*'[^>]*>(.*?)</h3>", h, re.S)
    return re.sub(r'\s+', ' ', html.unescape(re.sub(r'<[^>]+>', '', t.group(1)))).strip() if t else slug


def game_name(title):
    t = re.sub(r'\s*(song\s*list|songlist)\b.*$', '', title, flags=re.I).strip(' -:')
    t = re.sub(r'\s+', ' ', t)
    return t


MERGE = {  # several posts that are one game
    'taiko-no-tatsujin-rhythm-festival-nintendo-switch': 'Taiko no Tatsujin: Rhythm Festival',
}
SPECIAL = {
    '2024_11_taiko-no-tatsujin-rhythm-festival-music': 'Taiko no Tatsujin: Rhythm Festival',
    '2024_11_taiko-no-tatsujin-rhythm-festival-music_6': 'Taiko no Tatsujin: Rhythm Festival',
    '2024_11_taiko-no-tatsujin-rhythm-festival-song': 'Taiko no Tatsujin: Rhythm Festival',
    '2024_11_taiko-no-tatsujin-rhythm-festival-song_6': 'Taiko no Tatsujin: Rhythm Festival',
    '2010_08_taiko-no-tatsujin-song-list': 'Taiko no Tatsujin',
    '2011_09_new-taiko-no-tatsujin-song-list': 'Taiko no Tatsujin (2011 arcade)',
    '2018_04_taiko-no-tatsujin-nintendo-switch': "Taiko no Tatsujin: Drum 'n' Fun! (Nintendo Switch)",
    '2023_11_taiko-no-tatsujin-nijiiro-ver': 'Taiko no Tatsujin Nijiiro ver. (International)',
    '2019_06_ps4-donder-pack-vols-2123-song-lists': 'Taiko no Tatsujin: Drum Session! (Donder Pack)',
}


def slugify(s):
    s = unicodedata.normalize('NFKD', s).encode('ascii', 'ignore').decode()
    return re.sub(r'[^a-z0-9]+', '-', s.lower()).strip('-')


slugs = sorted({r['game_post'] for r in rows})
games = {}  # id -> dict(name, posts)
slug_game = {}
for s in slugs:
    name = SPECIAL.get(s) or game_name(post_title(s))
    gid = slugify(name)
    slug_game[s] = gid
    g = games.setdefault(gid, dict(id=gid, name=name, posts=[]))
    g['posts'].append(s)

# chronological order: the numbered arcade versions first (their posts were all written in 2010), then by post date
NUMBERED = ['2010_08_taiko-no-tatsujin-song-list'] + [f'2010_{m}_taiko-no-tatsujin-{n}-song-list' for n, m in
            [(2, '08'), (3, '08'), (4, '08'), (5, '08'), (6, '08'), (7, '08'), (8, '09'), (9, '09'), (10, '10')]]
NUMBERED += ['2010_11_taiko-no-tatsujin-11-song-list', '2010_11_taiko-no-tatsujin-12-song-list',
             '2010_11_taiko-no-tatsujin-13-song-list', '2010_11_taiko-no-tatsujin-14-song-list_22']


def order_key(gid):
    posts = games[gid]['posts']
    first = min(posts)
    if first in NUMBERED:
        return (0, NUMBERED.index(first))
    return (1, first)


game_order = sorted(games, key=order_key)
rank = {g: i for i, g in enumerate(game_order)}


# ---------------------------------------------------------------- songs
def norm(s):
    s = unicodedata.normalize('NFKC', s or '').lower()
    return re.sub(r'[^0-9a-z぀-ヿ㐀-鿿]+', '', s)


def tokens(a):
    return set(re.findall(r'\w+', re.sub(r"[-'\u2019.]", '', unicodedata.normalize('NFKC', a or '').lower())))


def artist_ok(a, b):
    """Same artist whatever the word order ("Kaela Kimura" / "Kimura Kaela"), or one of them unknown."""
    ta, tb = tokens(a), tokens(b)
    return not ta or not tb or ta <= tb or tb <= ta


NOTE = re.compile(r'\b(cm song|cm|theme song|opening|ending|insert song|ost|series|drama|movie|tv|from)\b', re.I)


def split_note(artist, series):
    """Junk and tie-in notes in the artist cell ('( 1* )', '2009 Zexy CM song') are not artists."""
    a = (artist or '').strip()
    if not re.search(r'[A-Za-z\u3040-\u30ff\u3400-\u9fff]', a):
        return '', series
    if NOTE.search(a) and len(a) > 14:
        return '', series or a
    return a, series


entries = []
by_jp = defaultdict(list)
by_en = defaultdict(list)


def find(en, jp, artist):
    kjp, ken = norm(jp), norm(en)
    if kjp:
        for e in by_jp.get(kjp, []):
            if artist_ok(e['artist'], artist):
                return e
    if ken:
        for e in by_en.get(ken, []):
            if (not kjp or not e['jp'] or norm(e['jp']) == kjp) and artist_ok(e['artist'], artist):
                return e
    return None


# builtin songs go in first so their ids win
for uid, en, jp in BUILTIN:
    e = dict(id=uid, en=en, jp=jp, artist='', series='', genres=Counter(), stars={}, games=[], builtin=True)
    entries.append(e)
    if norm(jp):
        by_jp[norm(jp)].append(e)
    if norm(en):
        by_en[norm(en)].append(e)

rows.sort(key=lambda r: rank[slug_game[r['game_post']]])
for r in rows:
    gid = slug_game[r['game_post']]
    en, jp = (r['en'] or '').strip(), (r['jp'] or '').strip()
    artist, series_note = split_note(r['artist'], r.get('series', ''))
    if not en and not jp:
        continue
    e = find(en, jp, artist)
    if e is None:
        e = dict(id=None, en=en, jp=jp, artist=artist, series=series_note, genres=Counter(), stars={}, games=[], builtin=False)
        entries.append(e)
        if norm(jp):
            by_jp[norm(jp)].append(e)
        if norm(en):
            by_en[norm(en)].append(e)
    else:
        if not e['en'] and en:
            e['en'] = en
            by_en[norm(en)].append(e)
        if not e['jp'] and jp:
            e['jp'] = jp
            by_jp[norm(jp)].append(e)
        if not e['artist'] and artist:
            e['artist'] = artist
        if not e['series'] and series_note:
            e['series'] = series_note
    if gid not in e['games']:
        e['games'].append(gid)
    if r['genre']:
        e['genres'][r['genre']] += 1
    st = r['stars']
    e['stars'][gid] = st

# ---------------------------------------------------------------- ids, stars, genre
used = {e['id'] for e in entries if e['id']}


def new_id(e):
    base = slugify(e['en']) or ('jp-' + hashlib.sha1(e['jp'].encode()).hexdigest()[:8])
    for cand in (base, base + '-' + (slugify(e['artist'])[:24] or 'x'), None):
        if cand is None:
            n = 2
            while f'{base}-{n}' in used:
                n += 1
            cand = f'{base}-{n}'
        if cand and cand not in used:
            used.add(cand)
            return cand


def pick_stars(e):
    best = None
    for gid in sorted(e['stars'], key=lambda g: rank[g]):   # latest game wins, if it has at least Easy..Oni
        st = e['stars'][gid]
        have = [x for x in st[:4] if x is not None]
        if len(have) >= 3:
            best = (st + [None] * 5)[:5]
    if best is None:
        for gid in sorted(e['stars'], key=lambda g: rank[g]):
            best = (e['stars'][gid] + [None] * 5)[:5]
    return best


out_songs, missing_genre, no_stars = [], 0, 0
for e in entries:
    if not e['games'] and e['builtin']:
        continue    # a builtin the lists didn't contain: the app keeps its own copy
    st = pick_stars(e)
    if st is None or sum(1 for x in st[:4] if x is not None) < 2:
        no_stars += 1
        continue
    if e['id'] is None:
        e['id'] = new_id(e)
    genre = e['genres'].most_common(1)[0][0] if e['genres'] else None
    if genre is None:
        missing_genre += 1
        genre = 'VARIETY'
    # a difficulty the game doesn't have takes the closest lower one, so every song has the four ratings
    four = list(st[:4])
    last = next((x for x in four if x is not None), 1)
    for i in range(4):
        if four[i] is None:
            four[i] = last
        last = four[i]
    out_songs.append(dict(
        id=e['id'], en=e['en'], jp=e['jp'], artist=e['artist'], series=e['series'], genre=genre,
        stars=four + [st[4]], game=e['games'][0], games=e['games'], builtin=e['builtin'],
    ))

used_games = sorted({g for s in out_songs for g in s['games']}, key=lambda g: rank[g])
doc = dict(
    version=1,
    note='Song titles, artists, genres and star ratings compiled from the per-game song lists on taikotime.blogspot.com',
    games=[dict(id=g, name=games[g]['name']) for g in used_games],
    songs=out_songs,
)
os.makedirs(os.path.dirname(OUT), exist_ok=True)
json.dump(doc, open(OUT, 'w', encoding='utf-8'), ensure_ascii=False, separators=(',', ':'))
print('games:', len(used_games), '| songs:', len(out_songs), '| rows merged from:', len(rows))
print('builtin matched:', sum(1 for s in out_songs if s['builtin']), 'of', len(BUILTIN))
print('unknown genre (filled VARIETY):', missing_genre, '| dropped, no usable stars:', no_stars)
c = Counter(len(s['games']) for s in out_songs)
print('songs by number of games they appear in:', dict(sorted(c.items())[:8]), '...')
print('file bytes:', os.path.getsize(OUT))
