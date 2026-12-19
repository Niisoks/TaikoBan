"""Feasibility probe (not a scraper to keep): fetches the per-game song list posts of taikotime.blogspot.com
slowly, saves them, and counts what a simple parser can get out of each. Run with python -I."""
import html
import json
import os
import re
import sys
import time
import urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, 'taikotime', 'posts')
os.makedirs(OUT, exist_ok=True)
UA = 'Mozilla/5.0 (compatible; song-catalogue-feasibility-check)'

SKIP = ('first-video-portal', 'song-of-week', 'namco-taiko-blog', 'livestream', 'game-music-showcase', 'donfes',
        'ns2df', 'beginners-guide', 'in-order-of-release', 'taiko-dojo', 'demopromotional', 'mobile-edition')

paths = [p for p in open(os.path.join(HERE, 'taikotime', 'post_paths.txt')).read().split('\n') if p and not any(s in p for s in SKIP)]
print(len(paths), 'posts to look at', flush=True)

for i, p in enumerate(paths):
    fn = os.path.join(OUT, p.replace('/', '_'))
    if os.path.exists(fn):
        continue
    try:
        req = urllib.request.Request('https://taikotime.blogspot.com/' + p, headers={'User-Agent': UA})
        data = urllib.request.urlopen(req, timeout=40).read()
        open(fn, 'wb').write(data)
    except Exception as e:  # noqa: BLE001
        print('FAILED', p, e, flush=True)
    time.sleep(1.5)
    if i % 10 == 9:
        print('fetched', i + 1, flush=True)

STAR = re.compile(r'(?:&#9733;|★)\s*(\d+)')


def cell_text(c):
    return re.sub(r'\s+', ' ', html.unescape(re.sub(r'<[^>]+>', ' ', c))).strip()


report = []
for p in paths:
    fn = os.path.join(OUT, p.replace('/', '_'))
    if not os.path.exists(fn):
        report.append((p, 'missing'))
        continue
    h = open(fn, encoding='utf-8', errors='replace').read()
    m = re.search(r"post-body[^>]*>(.*?)<div class='post-footer", h, re.S)
    body = m.group(1) if m else ''
    tables = re.findall(r'<table.*?</table>', body, re.S)
    songs = 0
    with_jp = 0
    with_artist = 0
    star_counts = {}
    imgs = set()
    for t in tables:
        for r in re.findall(r'<tr.*?</tr>', t, re.S):
            cells = re.findall(r'<td[^>]*>(.*?)</td>', r, re.S)
            stars = [STAR.search(c) for c in cells]
            n = sum(1 for s in stars if s)
            if n < 3:
                continue
            songs += 1
            star_counts[n] = star_counts.get(n, 0) + 1
            title_cell = next((c for c in cells if '<b>' in c or '<strong' in c), None)
            if title_cell:
                raw = title_cell
                if re.search(r'<br\s*/?>', raw):
                    with_jp += 1
                if '&#65295;' in raw or '／' in raw:
                    with_artist += 1
            img = re.search(r'<img[^>]+src="([^"]+)"', cells[0]) if cells else None
            if img:
                imgs.add(img.group(1)[-40:])
    report.append((p, dict(tables=len(tables), songs=songs, jp_title=with_jp, artist=with_artist, star_cols=star_counts, genre_icons=len(imgs), kb=len(h) // 1024)))

json.dump(report, open(os.path.join(HERE, 'taikotime', 'report.json'), 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
print('done', flush=True)
