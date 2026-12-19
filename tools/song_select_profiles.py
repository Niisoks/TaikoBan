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


def fit_slots(base, dots, numbers):
    """Replaces each slot's star row and number boxes (for references that are slightly tilted)."""
    for slot, d, n in zip(base, dots, numbers):
        slot['dots'] = list(d)
        slot['number'] = list(n)
    return base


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
    # Switch, Drum 'n' Fun: the Select Difficulty screen (1280x720 capture). The chosen card grows and glows,
    # so the star rows get some room above and below, and matching uses the heading and the card art.
    'drumnfun_difficulty': {
        'name': "Taiko no Tatsujin: Drum 'n' Fun! (Switch), select difficulty",
        'family': 'drumnfun_difficulty',  # the same screen in another layout: see select_check.py
        'reference': ('dnf_difficulty.jpg', (1280, 720), (30, 30, 775, 645)),
        'minInliers': 15, 'minVerify': 0.5, 'ratio': 0.75, 'longEdge': 1600,
        'verify': [62, 310, 700, 430],  # the four difficulty cards' art (the heading's background moves)
        'jpTitle': [40, 112, 725, 132],
        'title': [40, 133, 725, 178],
        'subtitle': [40, 182, 725, 210],
        'slots': slots(LEVELS4, 62, 169, 138, (255, 545), dots=(6, 486, 126, 510), number=(68, 464, 94, 492)),
        'features': [[18, 8, 248, 42], [70, 310, 190, 430], [240, 310, 360, 430], [410, 310, 530, 430], [578, 310, 698, 430]],
        'genrePatches': [[100, 74, 290, 102]],
        'genreColours': {'GAME_MUSIC': [170, 127, 194]},
        'maxGenreDistance': 60,
    },
    # Switch, Drum 'n' Fun: the Select Difficulty screen with the High score panel on the left, from a phone
    # photo flattened to 1280x720. Only the middle panel is kept (no player name or scores in the reference).
    # The chosen card sits a little lower and bigger, so the star row is read over a taller band.
    'drumnfun_difficulty_highscore': {
        'name': "Taiko no Tatsujin: Drum 'n' Fun! (Switch), select difficulty (high score layout)",
        'family': 'drumnfun_difficulty',
        'reference': ('dnf_difficulty_highscore.png', (1280, 720), (230, 90, 992, 675)),
        'minInliers': 15, 'minVerify': 0.5, 'ratio': 0.75, 'longEdge': 1600,
        'verify': [60, 290, 710, 410],  # the four difficulty cards' art
        'jpTitle': [40, 52, 750, 73],
        'title': [40, 78, 750, 125],
        'subtitle': [40, 128, 750, 160],
        # The flattened reference tilts a little, so each card's star row and number sit a few pixels lower than the last.
        'slots': fit_slots(
            slots(LEVELS4, 45, 170, 150, (255, 535), dots=(13, 484, 133, 500), number=(64, 445, 100, 482)),
            dots=[(55, 477, 172, 495), (225, 478, 350, 498), (397, 483, 525, 504), (572, 492, 705, 513)],
            numbers=[(122, 445, 150, 481), (290, 447, 322, 483), (462, 452, 496, 488), (634, 458, 672, 496)],
        ),
        'features': [[70, 295, 175, 400], [240, 295, 350, 400], [410, 295, 520, 400], [585, 295, 695, 400]],
        'genrePatches': [[40, 18, 310, 40]],
        # Header bar colours (RGB), measured with select_check.py --measure.
        'genreColours': {'ANIME': [206, 145, 69], 'GAME_MUSIC': [147, 130, 209], 'CLASSICAL': [184, 168, 83]},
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
