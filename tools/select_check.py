"""Checks the song select profiles against labelled samples (stars from dots, genre from colour).

Usage (repo root):
  <venv python> -I tools/select_check.py [--measure] [--debug <dir>]
Samples: app/src/androidTest/assets/song-select-samples/ + expected.json (gitignored).
--measure prints each profile's median panel colour per labelled genre, to fill genreColours.
Text (titles, star numbers) is read by ML Kit on the device; see SongSelectSamplesTest.
"""
import json
import os
import sys
from collections import defaultdict

import cv2
import numpy as np

ROOT = os.path.join('app', 'src', 'main', 'assets', 'ocr-select')
SAMPLES = os.path.join('app', 'src', 'androidTest', 'assets', 'song-select-samples')
SCREEN_PROFILE = {'arcade': 'nijiiro', 'dnflist': 'drumnfun_list', 'rflist': 'rhythmfest_list',
                  'dnfdifficulty': 'drumnfun_difficulty', 'dnfdifficultyhs': 'drumnfun_difficulty_highscore'}

orb = cv2.ORB_create(nfeatures=6000)
matcher = cv2.BFMatcher(cv2.NORM_HAMMING)


def load_profiles():
    out = {}
    for pid in sorted(os.listdir(ROOT)):
        p = json.load(open(os.path.join(ROOT, pid, 'profile.json'), encoding='utf-8'))
        ref = cv2.imread(os.path.join(ROOT, pid, 'reference.png'), cv2.IMREAD_GRAYSCALE)
        p['ref'] = ref
        mask = None
        if p.get('features'):
            mask = np.zeros_like(ref)
            for a, b, c, d in p['features']:
                mask[b:d, a:c] = 255
        p['features'] = orb.detectAndCompute(ref, mask)
        out[pid] = p
    return out


def locate(p, gray):
    rk, rd = p['features']
    fk, fd = orb.detectAndCompute(gray, None)
    if fd is None:
        return None, 0, 0.0
    good = [m for m, *r in matcher.knnMatch(rd, fd, k=2) if r and m.distance < p['ratio'] * r[0].distance]
    if len(good) < 8:
        return None, len(good), 0.0
    src = np.float32([fk[m.trainIdx].pt for m in good])
    dst = np.float32([rk[m.queryIdx].pt for m in good])
    if p.get('transform') == 'similarity':
        m, mask = cv2.estimateAffinePartial2D(src, dst, method=cv2.RANSAC, ransacReprojThreshold=5.0)
        h = None if m is None else np.vstack([m, [0, 0, 1]])
    else:
        h, mask = cv2.findHomography(src, dst, cv2.RANSAC, 5.0)
    if h is None:
        return None, 0, 0.0
    inliers = int(mask.sum())
    ref = p['ref']
    warped = cv2.warpPerspective(gray, h, (ref.shape[1], ref.shape[0]))
    a, b, c, d = p['verify']
    v = float(cv2.matchTemplate(warped[b:d, a:c].astype(np.float32), ref[b:d, a:c].astype(np.float32), cv2.TM_CCOEFF_NORMED)[0, 0])
    if inliers < p['minInliers'] or v < p['minVerify']:
        return None, inliers, v
    return h, inliers, v


def lit_dots(row_bgr):
    """Lit dots are near white and run from the left: split the 10 cells at the biggest drop."""
    gray = cv2.cvtColor(row_bgr, cv2.COLOR_BGR2GRAY).astype(np.float32)
    cells = [float(np.percentile(c, 90)) for c in np.array_split(gray, 10, axis=1)]
    if max(cells) - min(cells) < 25:
        return 10
    steps = [cells[i] - cells[i + 1] for i in range(9)]
    return int(np.argmax(steps)) + 1


def panel_colour(p, panel):
    pix = np.vstack([panel[b:d, a:c].reshape(-1, 3) for a, b, c, d in p['genrePatches']])
    b, g, r = np.median(pix, axis=0)
    return [int(r), int(g), int(b)]


def genre_of(p, rgb):
    best, dist = None, 1e9
    for genre, ref in p['genreColours'].items():
        d = float(np.linalg.norm(np.array(rgb) - np.array(ref)))
        if d < dist:
            best, dist = genre, d
    return best if dist <= p['maxGenreDistance'] else None


def main():
    measure = '--measure' in sys.argv
    debug = sys.argv[sys.argv.index('--debug') + 1] if '--debug' in sys.argv else None
    if debug:
        os.makedirs(debug, exist_ok=True)
    profiles = load_profiles()
    expected = json.load(open(os.path.join(SAMPLES, 'expected.json'), encoding='utf-8'))
    colours = defaultdict(lambda: defaultdict(list))
    totals = defaultdict(lambda: [0, 0])  # name -> [right, of]
    for name in sorted(expected):
        exp = expected[name]
        img = cv2.imread(os.path.join(SAMPLES, name))
        scale = 1600 / max(img.shape[:2])
        if scale < 1:
            img = cv2.resize(img, None, fx=scale, fy=scale, interpolation=cv2.INTER_AREA)
        gray = cv2.cvtColor(img, cv2.COLOR_BGR2GRAY)
        found = []
        for pid, p in profiles.items():
            h, inl, v = locate(p, gray)
            if h is not None:
                found.append((v, inl, pid, h))
        want = SCREEN_PROFILE.get(exp['screen'])
        if not found:
            print(f'{name:38s} not found (want {want})')
            totals['screen'][1] += want is not None
            continue
        v, inl, pid, h = max(found)
        # Layouts of one screen (same `family`) share card art: the one the photo really has matches more points.
        family = profiles[pid].get('family')
        if family:
            v, inl, pid, h = max((f for f in found if profiles[f[2]].get('family') == family), key=lambda f: f[1])
        totals['screen'][0] += pid == want
        totals['screen'][1] += want is not None
        p = profiles[pid]
        panel = cv2.warpPerspective(img, h, (p['ref'].shape[1], p['ref'].shape[0]))
        got = {}
        for s in p['slots']:
            a, b, c, d = s['dots']
            got[s['level']] = lit_dots(panel[b:d, a:c])
        rgb = panel_colour(p, panel)
        genre = genre_of(p, rgb)
        if measure and exp.get('genre'):
            colours[pid][exp['genre']].append(rgb)
        line = []
        if pid == want:
            for level, n in exp['stars'].items():
                ok = got.get(level) == n
                totals['stars'][0] += ok
                totals['stars'][1] += 1
                line.append(f'{level[0]}{got.get(level)}{"" if ok else "≠" + str(n)}')
            if exp.get('genre'):
                totals['genre'][0] += genre == exp['genre']
                totals['genre'][1] += 1
        print(f'{name:38s} {pid:14s} v={v:.2f} inl={inl:4d} stars {" ".join(line):24s} genre {genre} (want {exp.get("genre")}) rgb={rgb}')
        if debug:
            dbg = panel.copy()
            for s in p['slots']:
                for key, col in (('card', (0, 255, 0)), ('dots', (255, 0, 255)), ('number', (0, 128, 255))):
                    a, b, c, d = s[key]
                    cv2.rectangle(dbg, (a, b), (c, d), col, 1)
            for key in ('jpTitle', 'title', 'subtitle'):
                a, b, c, d = p[key]
                cv2.rectangle(dbg, (a, b), (c, d), (255, 128, 0), 1)
            for a, b, c, d in p['genrePatches']:
                cv2.rectangle(dbg, (a, b), (c, d), (0, 255, 255), 1)
            cv2.imwrite(os.path.join(debug, name.rsplit('.', 1)[0] + '.png'), dbg)
    print()
    for k, (right, of) in totals.items():
        print(f'{k}: {right}/{of}')
    if measure:
        for pid, by_genre in colours.items():
            print(pid, {g: [int(np.median([c[i] for c in cs])) for i in range(3)] for g, cs in by_genre.items()})


if __name__ == '__main__':
    main()
