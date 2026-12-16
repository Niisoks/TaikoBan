"""
Builds an OCR game profile for TaikoBan from labelled results-screen photos, and reports accuracy.

The app (app/src/main/java/com/example/taikoban/ocr) runs the same pipeline in Kotlin:
  1. ORB-match the photo against the profile's reference panel (features only inside mask.png)
     and warp it into reference coordinates with a RANSAC homography. Accept the match only if
     there are >= minInliers inliers AND the warped `verify` region (static labels) correlates
     with the reference at >= minVerify, which rejects lookalike screens from other versions.
  2. For each field ROI: Otsu-threshold the darkest channel to find the digits' dark outline,
     take the enclosed light regions (the digit fills) as glyphs, retrying with a thicker outline
     if the spacing shows a digit leaked into the background.
  3. Classify each glyph against averaged 0-9 templates (normalised correlation minus an
     aspect-ratio penalty). A field is only filled if every digit beats its runner-up by
     `margin`, spacing is regular, the last digit ends where that field's digits normally end, and
     there's no leftover digit outline ("ink") to the left of the first digit and the number doesn't
     start with 0 (both mean a leading digit leaked away).
  4. Read the crown, difficulty, soul gauge, score rank, new-best gain and song title: see ocr_screen.py.

Usage (dev only, needs `pip install opencv-python numpy pillow`; nijiiro_config.json is the arcade
profile's config and reads its photos from the gitignored ocr-samples folder):
  python tools/ocr_profile.py build    <config.json> <out_dir>
  python tools/ocr_profile.py evaluate <config.json>
  python tools/ocr_profile.py expected <config.json> <ocr-samples/expected.json>

config.json:
  {
    "id": "nijiiro", "name": "...",
    "reference": {"image": "path/to/clean_photo.jpg", "crop": [x0, y0, x1, y1],
                  "keep": [[x0,y0,x1,y1], ...], "drop": [[x0,y0,x1,y1], ...]},  # source-photo coords
    "rois": {"points": [x0,y0,x1,y1], "good": [...], ...},                     # reference coords
    "fonts": {"points": "score", "default": "count"},
    "samples": {"name": "path/to/photo.jpg", ...},
    "truth": {"name": {"points": 1005750, "good": 745, ...}, ...},
    "train": ["name", ...],
    "verify": [x0,y0,x1,y1],                                                   # reference coords
    "screen": {"font": ..., "reference": "name", "rankArt": {"image": ..., "boxes": [...]},
               "truth": {"name": {"crown": "PASS", "difficulty": "EXTREME", ...}}},
    "minInliers": 15, "minVerify": 0.5, "margin": 0.12
  }
"""
import json
import os
import sys
from concurrent.futures import ThreadPoolExecutor

import cv2
import numpy as np

from ocr_screen import Screen

GLYPH_W, GLYPH_H = 20, 30
LONG_EDGE = 1600
RATIO = 0.75
ASPECT_PENALTY = 0.5
INK_SKIP = 0.05       # ignore this fraction of the ROI's left edge (box borders)
INK_COLUMN = 0.15     # a column is "inky" if this fraction of it is dark outline
MAX_LEFT_INK = 0.2    # inky width left of the first digit, in digit heights


def downscale(img):
    h, w = img.shape[:2]
    s = LONG_EDGE / max(h, w)
    return cv2.resize(img, None, fx=s, fy=s, interpolation=cv2.INTER_AREA) if s < 1 else img


class Profile:
    def __init__(self, cfg, base):
        self.cfg, self.base = cfg, base
        r = cfg["reference"]
        src = cv2.imread(self.path(r["image"]))
        x0, y0, x1, y1 = r["crop"]
        self.ref = cv2.cvtColor(src[y0:y1, x0:x1], cv2.COLOR_BGR2GRAY)
        self.mask = np.zeros_like(self.ref)
        for a, b, c, d in r["keep"]:
            self.mask[b - y0:d - y0, a - x0:c - x0] = 255
        for a, b, c, d in r.get("drop", []):
            self.mask[b - y0:d - y0, a - x0:c - x0] = 0
        self.kr, self.dr = cv2.ORB_create(nfeatures=6000).detectAndCompute(self.ref, self.mask)
        self.located = {}
        self.templates, self.right = {}, {}
        self.screen = Screen(self.path(cfg["screen"]["font"]))

    def path(self, p):
        return p if os.path.isabs(p) else os.path.join(self.base, p)

    def font(self, field):
        return self.cfg["fonts"].get(field, self.cfg["fonts"]["default"])

    # --- 1. locate + warp ---
    def locate(self, img):
        g = cv2.cvtColor(img, cv2.COLOR_BGR2GRAY)
        ki, di = cv2.ORB_create(nfeatures=6000).detectAndCompute(g, None)  # not shareable between threads
        if di is None or len(ki) < 8:
            return None, 0
        pairs = cv2.BFMatcher(cv2.NORM_HAMMING).knnMatch(self.dr, di, k=2)
        good = [p[0] for p in pairs if len(p) == 2 and p[0].distance < RATIO * p[1].distance]
        if len(good) < 8:
            return None, len(good)
        src = np.float32([self.kr[m.queryIdx].pt for m in good])
        dst = np.float32([ki[m.trainIdx].pt for m in good])
        H, inl = cv2.findHomography(dst, src, cv2.RANSAC, 5.0)
        n = int(inl.sum()) if inl is not None else 0
        if H is None or n < self.cfg["minInliers"] or self.verify(g, H) < self.cfg["minVerify"]:
            return None, n
        return H, n

    def verify(self, gray, H):
        """Correlation between the warped photo and the reference inside the static `verify` region."""
        a, b, c, d = self.cfg["verify"]
        w = cv2.warpPerspective(gray, H, (self.ref.shape[1], self.ref.shape[0]))[b:d, a:c].astype(np.float32)
        return float(cv2.matchTemplate(w, self.ref[b:d, a:c].astype(np.float32), cv2.TM_CCOEFF_NORMED)[0][0])

    def locate_all(self):
        """Locates and warps every sample once, in parallel; everything else works from this."""
        def one(name):
            photo = downscale(cv2.imread(self.path(self.cfg["samples"][name])))
            H, n = self.locate(photo)
            return name, (photo, H, n, None if H is None else self.warp(photo, H))
        with ThreadPoolExecutor(os.cpu_count()) as pool:
            self.located = dict(pool.map(one, self.cfg["samples"]))

    def warp(self, img, H):
        return cv2.warpPerspective(img, H, (self.ref.shape[1], self.ref.shape[0]))

    # --- 2. segment ---
    @staticmethod
    def seg_k(roi, k):
        v = roi.max(axis=2)
        _, dark = cv2.threshold(v, 0, 255, cv2.THRESH_BINARY_INV + cv2.THRESH_OTSU)
        dark = cv2.dilate(dark, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (k, k)))
        light = cv2.bitwise_not(dark)
        n, _, stats, _ = cv2.connectedComponentsWithStats(light, connectivity=4)
        H, W = roi.shape[:2]
        cands = []
        for i in range(1, n):
            x, y, w, h, a = stats[i]
            if x == 0 or y == 0 or x + w >= W or y + h >= H or a < 20:
                continue
            cands.append((int(x), int(y), int(w), int(h)))

        def inside(b, o):
            return b != o and b[0] >= o[0] and b[1] >= o[1] and b[0] + b[2] <= o[0] + o[2] and b[1] + b[3] <= o[1] + o[3]

        boxes = sorted(b for b in cands if not any(inside(b, o) for o in cands) and b[3] > 0.4 * H)
        return light, boxes

    @staticmethod
    def regular(boxes):
        if len(boxes) < 2:
            return True
        centers = [x + w / 2 for x, _, w, _ in boxes]
        return bool(np.diff(centers).max() < 0.95 * np.median([b[3] for b in boxes]))

    def glyphs(self, warped, field):
        a, b, c, d = self.cfg["rois"][field]
        roi = warped[b:d, a:c]
        H, W = roi.shape[:2]
        tries = [self.seg_k(roi, k) for k in (max(1, H // 22), max(1, H // 14), max(1, H // 10))]
        regular = [t for t in tries if t[1] and self.regular(t[1])]
        light, boxes = max(regular or tries, key=lambda t: len(t[1]))
        info = {
            "leftInk": self.left_ink(roi, boxes),
            "regular": self.regular(boxes),
            "right": (boxes[-1][0] + boxes[-1][2]) / W if boxes else 0.0,
            "h": float(np.median([bb[3] for bb in boxes])) / W if boxes else 0.0,
        }
        gs = []
        for x, y, w, h in boxes:
            g = cv2.resize(light[y:y + h, x:x + w], (GLYPH_W, GLYPH_H), interpolation=cv2.INTER_AREA)
            gs.append((g.astype(np.float32) / 255, w / h))
        return gs, info

    @staticmethod
    def left_ink(roi, boxes):
        """Width of dark-outline columns left of the first digit, in digit heights."""
        if not boxes:
            return 0.0
        v = roi.max(axis=2)
        _, dark = cv2.threshold(v, 0, 255, cv2.THRESH_BINARY_INV + cv2.THRESH_OTSU)
        hmed = float(np.median([b[3] for b in boxes]))
        start, end = int(INK_SKIP * roi.shape[1]), int(boxes[0][0] - 0.15 * hmed)
        y0, y1 = min(b[1] for b in boxes), max(b[1] + b[3] for b in boxes)
        strip = dark[y0:y1, start:max(end, start)]
        if strip.size == 0:
            return 0.0
        return float(((strip > 0).mean(axis=0) > INK_COLUMN).sum() / hmed)

    # --- 3. classify ---
    def train(self):
        acc, right = {}, {}
        for name in self.cfg["train"]:
            warped = self.panel(name)
            for field, val in self.cfg["truth"][name].items():
                gs, info = self.glyphs(warped, field)
                right.setdefault(field, []).append(info["right"])
                if len(gs) != len(str(val)):
                    print(f"  train: skipping {name}.{field} ({len(gs)} glyphs for {val})")
                    continue
                for (g, ar), ch in zip(gs, str(val)):
                    acc.setdefault(self.font(field), {}).setdefault(ch, []).append((g, ar))
        for font, d in acc.items():
            missing = sorted(set("0123456789") - set(d))
            if missing:
                sys.exit(f"font '{font}' has no training examples for digits {missing}")
            self.templates[font] = {ch: (np.mean([g for g, _ in v], 0), float(np.mean([a for _, a in v])))
                                    for ch, v in d.items()}
        self.right = {f: float(np.median(v)) for f, v in right.items()}

    def panel(self, name):
        if not self.located:
            self.locate_all()
        _, H, _, warped = self.located[name]
        assert H is not None, f"training image {name} not recognised"
        return warped

    def train_screen(self):
        s = self.cfg["screen"]
        # The new-best font is rare enough that every labelled photo trains it; evaluate leaves one out.
        deltas = [(self.panel(n), t["bestDelta"]) for n, t in s["truth"].items()
                  if t["bestDelta"] is not None]
        art = s["rankArt"]
        self.screen.build(self.panel(s["reference"]), (cv2.imread(self.path(art["image"])), art["boxes"]), deltas)

    @staticmethod
    def ncc(a, b):
        a, b = a - a.mean(), b - b.mean()
        return float((a * b).sum() / (np.sqrt((a * a).sum() * (b * b).sum()) + 1e-6))

    def read(self, warped, field):
        gs, info = self.glyphs(warped, field)
        if not gs:
            return None, -3.0
        digits, conf = "", 1.0
        for g, ar in gs:
            scored = sorted(((self.ncc(g, t) - ASPECT_PENALTY * abs(ar - tar), ch)
                             for ch, (t, tar) in self.templates[self.font(field)].items()), reverse=True)
            digits += scored[0][1]
            conf = min(conf, scored[0][0] - scored[1][0])
        if not info["regular"]:
            conf = -1.0
        if abs(info["right"] - self.right[field]) > 0.6 * info["h"]:
            conf = -2.0
        if info["leftInk"] > MAX_LEFT_INK:
            conf = -4.0
        if len(digits) > 1 and digits[0] == "0":
            conf = -5.0  # numbers never start with 0, so a leading digit went missing
        return int(digits), conf

    def export(self, out):
        os.makedirs(os.path.join(out, "digits"), exist_ok=True)
        cv2.imwrite(os.path.join(out, "reference.png"), self.ref)
        cv2.imwrite(os.path.join(out, "mask.png"), self.mask)
        aspects = {}
        for font, d in self.templates.items():
            for ch, (t, ar) in d.items():
                cv2.imwrite(os.path.join(out, "digits", f"{font}_{ch}.png"), np.clip(t * 255, 0, 255).astype(np.uint8))
                aspects.setdefault(font, {})[ch] = round(ar, 4)
        profile = {
            "id": self.cfg["id"], "name": self.cfg["name"],
            "minInliers": self.cfg["minInliers"], "minVerify": self.cfg["minVerify"],
            "verify": self.cfg["verify"], "margin": self.cfg["margin"],
            "glyph": [GLYPH_W, GLYPH_H], "longEdge": LONG_EDGE, "ratio": RATIO, "aspectPenalty": ASPECT_PENALTY,
            "inkSkip": INK_SKIP, "inkColumn": INK_COLUMN, "maxLeftInk": MAX_LEFT_INK,
            "fonts": self.cfg["fonts"], "aspects": aspects,
            "screen": self.screen.export(out),
            "rois": self.cfg["rois"], "rightEdges": {k: round(v, 4) for k, v in self.right.items()},
        }
        with open(os.path.join(out, "profile.json"), "w", encoding="utf-8") as f:
            json.dump(profile, f, indent=2)


def evaluate(p):
    ok = tot = blank = wrong = 0
    for name, rel in sorted(p.cfg["samples"].items()):
        img, H, n, warped = p.located[name]
        truth = p.cfg["truth"].get(name)
        tag = "train" if name in p.cfg["train"] else "test "
        if H is None:
            print(f"{tag} {name:30s} not recognised (inliers={n})" + ("  <-- MISSED" if truth else ""))
            continue
        if truth is None:
            print(f"{tag} {name:30s} recognised (inliers={n})  <-- FALSE POSITIVE")
            continue
        cells = []
        for field, val in truth.items():
            got, conf = p.read(warped, field)
            filled = got is not None and conf >= p.cfg["margin"]
            hit = filled and got == val
            if name not in p.cfg["train"]:
                tot += 1; ok += hit; blank += not filled; wrong += filled and not hit
            cells.append(f"{field}={got}" + ("" if hit else " (blank)" if not filled else f" (WRONG, want {val})"))
        print(f"{tag} {name:30s} inliers={n:4d}  " + "  ".join(cells))
    print(f"\nheld-out fields: {ok}/{tot} correct, {blank} blank, {wrong} WRONG")


def evaluate_screen(p):
    truth = p.cfg["screen"]["truth"]
    titles = [t["title"] for t in truth.values()]
    labelled = [n for n, t in truth.items() if t["bestDelta"] is not None]

    def one(name):
        photo, H, _, panel = p.located[name]
        if H is None:
            return name, None
        numbers = {}
        for field in p.cfg["rois"]:
            got, conf = p.read(panel, field)
            if got is not None and conf >= p.cfg["margin"]:
                numbers[field] = got
        templates = None
        if name in labelled:
            templates = p.screen.delta_templates(leave_out=labelled.index(name))
            if len(templates) < len(p.screen.delta):  # it held the only example of a digit
                templates = None
        return name, p.screen.read(photo, H, panel, numbers, titles, templates)

    with ThreadPoolExecutor(os.cpu_count()) as pool:
        results = list(pool.map(one, truth))
    totals = {}
    for name, got in results:
        if got is None:
            continue
        want, notes = truth[name], []
        for key, value in want.items():
            kind = "correct" if got[key] == value else "blank" if got[key] is None else "WRONG"
            totals.setdefault(key, {"correct": 0, "blank": 0, "WRONG": 0})[kind] += 1
            if kind != "correct":
                notes.append(f"{key}={got[key]} ({kind}, want {value})")
        print(f"screen {name:30s} " + ("  ".join(notes) or "all correct"))
    for key, t in totals.items():
        print(f"  {key:12s} {t}")


def write_expected(cfg, out):
    """Writes the truth table OcrSamplesTest checks against."""
    table = {}
    for name, rel in cfg["samples"].items():
        truth = cfg["truth"].get(name)
        table[os.path.basename(rel)] = {
            "game": cfg["id"] if truth else None, "fields": truth or {}, "train": name in cfg["train"],
            "screen": cfg["screen"]["truth"].get(name, {}),
        }
    with open(out, "w", encoding="utf-8") as f:
        json.dump(table, f, indent=1, ensure_ascii=False)


if __name__ == "__main__":
    cmd, cfg_path = sys.argv[1], sys.argv[2]
    with open(cfg_path, encoding="utf-8") as f:
        cfg = json.load(f)
    if cmd == "expected":
        write_expected(cfg, sys.argv[3])
        sys.exit()
    prof = Profile(cfg, os.path.dirname(os.path.abspath(cfg_path)))
    prof.locate_all()
    prof.train()
    prof.train_screen()
    if cmd == "build":
        prof.export(sys.argv[3])
        print("exported to", sys.argv[3])
    evaluate(prof)
    evaluate_screen(prof)
