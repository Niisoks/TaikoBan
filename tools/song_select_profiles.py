"""Builds the song select profiles in app/src/main/assets/ocr-select/<id>/ (profile.json + reference.png).

Each profile describes one game version's song select or difficulty screen: a reference image of the
part that looks the same for every song (optionally `features`: only take matching points from these
areas), and where the title, subtitle and each difficulty's star
number and star dots are on it. SongSelectReader (Kotlin) and select_check.py both read these files.

Usage (repo root): <venv python> -I tools/song_select_profiles.py <reference_images_dir>
The reference images are screenshots kept out of git; see "references" below for which ones.
"""
import json
import os
import sys

import cv2

LEVELS4 = ['EASY', 'MEDIUM', 'HARD', 'EXTREME']


def slots(levels, x0, pitch, width, card_y, dots, number):
    """Card slots in a row. dots/number are (x0, y0, x1, y1) relative to the card's left edge."""
    out = []
    for i, level in enumerate(levels):
        cx = x0 + i * pitch
        out.append({
            'level': level,
            'card': [cx, card_y[0], cx + width, card_y[1]],
            'dots': [cx + dots[0], dots[1], cx + dots[2], dots[3]],
            'number': [cx + number[0], number[1], cx + number[2], number[3]],
        })
    return out


PROFILES = {
    # Arcade (Nijiiro): the difficulty select panel. Bandai Namco's press screenshot (800x450),
    # scaled to 1280x720 so the panel coordinates match 720p captures.
    'nijiiro': {
        'name': 'Taiko no Tatsujin (arcade, Nijiiro)',
        'reference': ('arcade_nijiiro_difficulty.jpg', (1280, 720), (237, 42, 1045, 540)),
        'minInliers': 15, 'minVerify': 0.5, 'ratio': 0.75, 'longEdge': 1600,
        'verify': [196, 240, 612, 372],  # Easy / Normal / Hard card art
        'jpTitle': [25, 36, 783, 62],
        'title': [25, 60, 783, 115],
        'subtitle': [25, 112, 783, 148],
        'slots': slots(LEVELS4, 196, 144, 128, (230, 463), dots=(10, 416, 116, 431), number=(40, 390, 100, 418)),
        'genrePatches': [[30, 160, 95, 200], [765, 235, 800, 455]],
        # Panel colours (RGB) measured on captures; genres not seen yet are left out.
        'genreColours': {'GAME_MUSIC': [202, 137, 231], 'NAMCO_ORIGINAL': [255, 111, 38]},
        'maxGenreDistance': 60,
    },
    # Switch, Drum 'n' Fun: the highlighted song in the Select Song list (1280x720 capture).
    'drumnfun_list': {
        'name': "Taiko no Tatsujin: Drum 'n' Fun! (Switch), song list",
        'reference': ('dnf_list.jpg', (1280, 720), (270, 235, 1000, 455)),
        'minInliers': 15, 'minVerify': 0.5, 'ratio': 0.75, 'longEdge': 1600,
        'verify': [58, 120, 675, 165],  # the four difficulty icons
        'jpTitle': [50, 14, 680, 36],
        'title': [50, 36, 680, 88],
        'subtitle': [50, 88, 680, 114],
        'slots': slots(LEVELS4, 58, 155, 152, (120, 197), dots=(28, 178, 146, 193), number=(4, 170, 28, 196)),
        'genrePatches': [[10, 40, 36, 180], [694, 40, 720, 180]],
        # Box border colours (RGB), measured with select_check.py --measure.
        'genreColours': {'ANIME': [252, 153, 0], 'VARIETY': [138, 211, 31], 'CLASSICAL': [205, 160, 17],
                         'GAME_MUSIC': [156, 116, 187], 'NAMCO_ORIGINAL': [250, 88, 16]},
        'maxGenreDistance': 60,
    },
    # Switch / PC, Rhythm Festival: the highlighted song in the song list (English, 1280x720 capture).
    'rhythmfest_list': {
        'name': 'Taiko no Tatsujin: Rhythm Festival (Switch), song list',
        'reference': ('rf_list_en.jpg', (1280, 720), (285, 280, 995, 468)),
        'minInliers': 15, 'minVerify': 0.5, 'ratio': 0.75, 'longEdge': 1600,
        'verify': [43, 105, 665, 150],  # the four difficulty icons
        'jpTitle': [40, 6, 670, 28],
        'title': [40, 24, 670, 74],
        'subtitle': [40, 74, 670, 100],
        'slots': slots(LEVELS4, 43, 155, 153, (105, 184), dots=(6, 171, 117, 180), number=(90, 141, 124, 168)),
        # Match on the tile row only: the title and the genre-coloured border change from song to song.
        'features': [[40, 102, 670, 186]],
        # Points along one band leave a full homography free to shear; rotation + scale + shift is enough.
        'transform': 'similarity',
        'genrePatches': [[2, 30, 14, 150], [697, 30, 708, 150]],
        # Box border colours (RGB), measured with select_check.py --measure.
        'genreColours': {'POP': [34, 155, 184], 'NAMCO_ORIGINAL': [247, 90, 21], 'VARIETY': [142, 207, 35]},
        'maxGenreDistance': 60,
    },
}


def main():
    refs = sys.argv[1]
    root = os.path.join('app', 'src', 'main', 'assets', 'ocr-select')
    for pid, p in PROFILES.items():
        name, size, (x0, y0, x1, y1) = p['reference']
        img = cv2.imread(os.path.join(refs, name))
        if img is None:
            raise SystemExit(f'missing reference {name}')
        img = cv2.resize(img, size, interpolation=cv2.INTER_CUBIC) if (img.shape[1], img.shape[0]) != size else img
        crop = cv2.cvtColor(img[y0:y1, x0:x1], cv2.COLOR_BGR2GRAY)
        out = os.path.join(root, pid)
        os.makedirs(out, exist_ok=True)
        cv2.imwrite(os.path.join(out, 'reference.png'), crop)
        profile = {k: v for k, v in p.items() if k != 'reference'}
        profile['id'] = pid
        with open(os.path.join(out, 'profile.json'), 'w', encoding='utf-8') as f:
            json.dump(profile, f, ensure_ascii=False, indent=1)
        print(f'{pid}: reference {crop.shape[1]}x{crop.shape[0]}')


if __name__ == '__main__':
    main()
