"""Second fetch: a few extra list posts, and the CSV of every published Google Sheet embedded in the posts.
Slow on purpose (1.5s between requests). Run with python -I."""
import glob
import html
import os
import re
import time
import urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
BASE = os.path.join(HERE, 'taikotime')
POSTS = os.path.join(BASE, 'posts')
SHEETS = os.path.join(BASE, 'sheets')
os.makedirs(SHEETS, exist_ok=True)
UA = 'Mozilla/5.0 (compatible; song-catalogue-feasibility-check)'

EXTRA = [
    '2024/11/taiko-no-tatsujin-rhythm-festival-song.html',
    '2024/11/taiko-no-tatsujin-rhythm-festival-song_6.html',
    '2024/11/taiko-no-tatsujin-rhythm-festival-music.html',
    '2024/11/taiko-no-tatsujin-rhythm-festival-music_6.html',
    '2020/03/taiko-no-tatsujin-nijiiro-version.html',
    '2023/11/taiko-no-tatsujin-nijiiro-ver.html',
    '2018/08/nswitch-ps4west-base-song-list.html',
    '2019/06/ps4-donder-pack-vols-2123-song-lists.html',
]


def get(url, dest):
    if os.path.exists(dest):
        return
    try:
        req = urllib.request.Request(url, headers={'User-Agent': UA})
        open(dest, 'wb').write(urllib.request.urlopen(req, timeout=40).read())
    except Exception as e:  # noqa: BLE001
        print('FAILED', url, e, flush=True)
    time.sleep(1.5)


for p in EXTRA:
    get('https://taikotime.blogspot.com/' + p, os.path.join(POSTS, p.replace('/', '_')))
print('extras done', flush=True)

pairs = set()
for f in sorted(glob.glob(os.path.join(POSTS, '20*.html'))):
    h = open(f, encoding='utf-8', errors='replace').read()
    m = re.search(r"post-body[^>]*>(.*?)<div class='post-footer", h, re.S)
    body = m.group(1) if m else ''
    for src in re.findall(r'<iframe[^>]+src=["\']([^"\']+)', body):
        src = html.unescape(src)
        m2 = re.match(r'https://docs\.google\.com/spreadsheets/d/e/([^/]+)/pubhtml\?.*gid=(\d+)', src)
        if m2:
            pairs.add((m2.group(1), m2.group(2)))
print(len(pairs), 'distinct published sheets', flush=True)
for sid, gid in sorted(pairs):
    get(f'https://docs.google.com/spreadsheets/d/e/{sid}/pub?gid={gid}&single=true&output=csv', os.path.join(SHEETS, gid + '.csv'))
print('done', flush=True)
