"""
Everything on the results panel that isn't one of the six main numbers. Used by ocr_profile.py;
the app runs the same logic in ocr/ScreenReader.kt and ocr/TitleMatcher.kt, keep them in sync.

  crown       find the outline by template, then classify the white-balanced fill: hue varies across
              it = rainbow, flat yellow = gold, flat pale = silver. "Fail" needs two signals: no crown
              AND a soul gauge that is clearly short of the clear line.
  difficulty  match the tab's label against the game font; Oni vs Ura Oni by the tab colour.
  gauge       a rainbow bar is 100%, otherwise the length of the lit run of segments.
  rank        colour template match against the seven score-rank badges.
  best delta  the small number in the new-best pill, anchored on the arrow after it.
  title       render every known song title in the game font and match it to the title bar. There is
              no free-text OCR, so a song that isn't in the list is left blank.

All tunables are in SCREEN and get exported to profile.json; the Kotlin side has none of its own.
Coordinates are reference-panel coordinates, colours are BGR.
"""
import os

import cv2
import numpy as np
from PIL import Image, ImageDraw, ImageFont

SCREEN = {
    "white": [525, 322, 548, 498],      # plain panel background, the white point for every colour test
    "whitePercentile": 60,
    "crown": {
        "search": [316, 300, 566, 522], "scales": [0.92, 1.0, 1.08],
        "darkRatio": 0.5, "darkPercentile": 92,
        "found": 0.5, "absent": 0.35, "absentMaxDark": 0.03,
        "columns": 12, "rainbowSpread": 0.085, "flatSpread": 0.07,
        "silverMaxRedBlue": 0.01, "goldMinRedBlue": 0.08, "goldMinGreenBlue": 0.07,
    },
    "difficulty": {
        "search": [70, 18, 290, 100], "scales": [0.81, 0.87, 0.94, 1.0, 1.06, 1.13],
        "minScore": 0.55, "minMargin": 0.15,
        "colour": [200, 45, 262, 78], "oniMinRed": 0.42, "uraMaxRed": 0.33,
    },
    "gauge": {
        "origin": [55, 92], "size": [865, 40], "slope": 0.0165,
        "segments": 50, "span": [8, 858], "rows": [10, 30],
        "coolBlue": 1.05, "coolGreen": 1.15, "fullCool": 0.2, "partialMaxCool": 0.06,
        "lit": 0.5, "unlit": 0.42, "yellow": 0.55, "failBelow": 60, "failBelowNoYellow": 80,
    },
    "rank": {
        "search": [70, 300, 335, 525], "downscale": 0.5, "scales": [1.0, 1.13, 1.27, 1.4, 1.5, 1.6],
        "minScore": 0.5, "minMargin": 0.04,
    },
    "delta": {
        "search": [385, 144, 556, 184], "zoom": 3, "inner": [15, 8, 500, 112], "otsu": [60, 18, 485, 86],
        "pill": [120, 25, 420, 95], "pillMinDark": 0.3,
        "height": [28, 72], "width": [8, 320], "centreY": 54, "centreSlack": 20,
        "minX": 120, "maxRight": 452, "pitch": 50, "gap": 6, "inkRows": [40, 68], "inkColumn": 0.35, "maxInkColumns": 4, "maxStep": 75, "minScore": 0.6, "minMargin": 0.1,
    },
    "title": {
        "centre": [1065, -30],          # title centre seen from the 1P panel, and from the 2P panel
        "band": [-810, -128, 700, 22], "slope": 0.018,
        "darkRatio": 0.56, "backgroundDilate": 21, "backgroundBlur": 41,
        "textSize": 58, "stroke": 7, "height": 40, "maxAspectLog": 0.45, "chunk": 45,
        "minScore": 0.58, "minMargin": 0.03,
        "window": 0.9, "windowShift": 10, "minWindow": 0.4, "minWindowRatio": 0.59,
        "cleanScore": 0.8, "cleanWindowRatio": 0.7,
    },
}

LABELS = {"EASY": "かんたん", "MEDIUM": "ふつう", "HARD": "むずかしい", "EXTREME": "おに"}
RANKS = ["IKI_WHITE", "IKI_BRONZE", "IKI_SILVER", "MIYABI_GOLD", "MIYABI_PINK", "MIYABI_PURPLE", "KIWAMI"]
RANK_W = 150
GLYPH = (20, 30)
ARROW = "^"


def sub(img, rect):
    a, b, c, d = rect
    return img[b:d, a:c]


def ncc(a, b):
    a, b = a - a.mean(), b - b.mean()
    return float((a * b).sum() / (np.sqrt((a * a).sum() * (b * b).sum()) + 1e-6))


def best_match(image, template):
    if template.shape[0] > image.shape[0] or template.shape[1] > image.shape[1]:
        return -1.0, (0, 0)
    _, score, _, at = cv2.minMaxLoc(cv2.matchTemplate(image, template, cv2.TM_CCOEFF_NORMED))
    return score, at


def dark_mask(img, c):
    v = img.max(axis=2).astype(np.float32)
    return (v < c["darkRatio"] * np.percentile(v, c["darkPercentile"])).astype(np.uint8) * 255


def crown_fill(outline):
    """Pixels enclosed by the crown's outline, pulled in from the edge."""
    _, labels = cv2.connectedComponents(cv2.bitwise_not(outline), connectivity=4)
    edge = set(labels[0]) | set(labels[-1]) | set(labels[:, 0]) | set(labels[:, -1])
    inside = (~np.isin(labels, list(edge)) & (outline == 0)).astype(np.uint8)
    return cv2.erode(inside, np.ones((5, 5), np.uint8)) > 0


class Screen:
    def __init__(self, font_path):
        self.cfg = SCREEN
        self.font_path = font_path
        t = SCREEN["title"]
        self.title_font = ImageFont.truetype(font_path, t["textSize"])
        self.titles = {}
        self.crown = self.fill = None
        self.labels, self.ranks, self.delta = {}, {}, {}

    # --- building the assets ---
    def build(self, reference_bgr, rank_art, delta_samples):
        """reference_bgr: warped reference panel. rank_art: the official badge picture and its boxes.
        delta_samples: (warped panel, number shown) pairs."""
        c = self.cfg["crown"]
        d = dark_mask(sub(reference_bgr, [340, 322, 535, 498]), c)
        _, labels, stats, _ = cv2.connectedComponentsWithStats(d)
        i = 1 + int(np.argmax(stats[1:, 4]))
        x, y, w, h, _ = stats[i]
        self.crown = (labels[y:y + h, x:x + w] == i).astype(np.uint8) * 255
        self.fill = crown_fill(self.crown)

        for level, text in LABELS.items():
            font = ImageFont.truetype(self.font_path, 31)
            b = font.getbbox(text, stroke_width=2)
            im = Image.new("L", (b[2] - b[0] + 4, b[3] - b[1] + 4), 70)
            ImageDraw.Draw(im).text((2 - b[0], 2 - b[1]), text, font=font, fill=255, stroke_width=2, stroke_fill=0)
            self.labels[level] = cv2.GaussianBlur(np.array(im), (3, 3), 0)

        art, boxes = rank_art
        for name, box in zip(RANKS, boxes):
            big = cv2.resize(sub(art, box), None, fx=3, fy=3, interpolation=cv2.INTER_CUBIC)
            d = cv2.morphologyEx((big.max(axis=2) < 85).astype(np.uint8), cv2.MORPH_CLOSE, np.ones((5, 5), np.uint8))
            _, labels, stats, _ = cv2.connectedComponentsWithStats(d)
            outline = (labels == 1 + np.argmax(stats[1:, 4])).astype(np.uint8)
            contours, _ = cv2.findContours(outline, cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_SIMPLE)
            mask = np.zeros(d.shape, np.uint8)
            cv2.drawContours(mask, contours, -1, 255, -1)
            x, y, w, h = cv2.boundingRect(mask)
            big[mask == 0] = 255
            self.ranks[name] = self.at_rank_width(big[y:y + h, x:x + w])
        # The top rank is the only one with a real panel to crop from.
        top = self.balanced(sub(reference_bgr, [100, 312, 325, 517]), self.white(reference_bgr))
        self.ranks["KIWAMI"] = self.at_rank_width(top)

        self.delta_seen = [(self.delta_glyphs(panel), value) for panel, value in delta_samples]
        self.delta = self.delta_templates()
        missing = sorted(set("0123456789" + ARROW) - set(self.delta))
        if missing:
            raise SystemExit(f"best-delta font has no training examples for {missing}")

    def delta_templates(self, leave_out=None):
        """New-best digit templates, optionally without the leave_out'th training photo."""
        seen = {}
        for i, (glyphs, value) in enumerate(self.delta_seen):
            if i == leave_out:
                continue
            shown = str(value) + ARROW
            if len(glyphs) == len(shown):
                for glyph, ch in zip(glyphs, shown):
                    seen.setdefault(ch, []).append(glyph)
        return {ch: (np.mean([g for g, _ in v], 0), float(np.mean([a for _, a in v])))
                for ch, v in seen.items()}

    @staticmethod
    def at_rank_width(img):
        return cv2.resize(img, (RANK_W, round(img.shape[0] * RANK_W / img.shape[1])), interpolation=cv2.INTER_AREA)

    def export(self, out):
        folder = os.path.join(out, "screen")
        os.makedirs(folder, exist_ok=True)

        def save(name, img):
            cv2.imwrite(os.path.join(folder, name + ".png"), img)

        save("crown", self.crown)
        for level, img in self.labels.items():
            save(f"label_{level.lower()}", img)
        for name, img in self.ranks.items():
            save(f"rank_{name.lower()}", img)
        for ch, (glyph, _) in self.delta.items():
            save("delta_arrow" if ch == ARROW else f"delta_{ch}", np.clip(glyph * 255, 0, 255).astype(np.uint8))
        out_cfg = {k: dict(v) if isinstance(v, dict) else v for k, v in self.cfg.items()}
        out_cfg["delta"]["aspects"] = {("arrow" if ch == ARROW else ch): round(a, 4)
                                       for ch, (_, a) in self.delta.items()}
        return out_cfg

    # --- colour ---
    def white(self, panel):
        px = sub(panel, self.cfg["white"]).reshape(-1, 3)
        return np.maximum(1, np.percentile(px, self.cfg["whitePercentile"], axis=0))

    @staticmethod
    def balanced(img, white):
        return np.clip(img / white * 255, 0, 255).astype(np.uint8)

    # --- readers: each returns None when unsure ---
    def read_crown(self, panel, white, gauge):
        c = self.cfg["crown"]
        area = sub(panel, c["search"])
        mask = dark_mask(area, c)
        best = (-1.0, (0, 0), self.crown)
        for s in c["scales"]:
            t = cv2.resize(self.crown, None, fx=s, fy=s)
            score, at = best_match(mask, t)
            if score > best[0]:
                best = (score, at, t)
        score, (x, y), t = best
        if score < c["found"]:
            percent, yellow = gauge
            if score >= c["absent"] or percent is None or (mask > 0).mean() > c["absentMaxDark"]:
                return None
            g = self.cfg["gauge"]
            short = percent < g["failBelow"] or (percent < g["failBelowNoYellow"] and not yellow)
            return "FAIL" if short else None

        h, w = self.crown.shape
        patch = cv2.resize(area[y:y + t.shape[0], x:x + t.shape[1]], (w, h))
        n, chroma = c["columns"], []
        for k in range(1, n - 1):
            a, b = k * w // n, (k + 1) * w // n
            px = patch[:, a:b][self.fill[:, a:b]]
            if len(px):
                v = np.median(px, axis=0) / white
                chroma.append(v / (v.sum() + 1e-6))
        chroma = np.array(chroma)
        spread = float(np.sqrt(chroma.var(axis=0).sum()))
        blue, green, red = chroma.mean(axis=0)
        if spread >= c["rainbowSpread"]:
            return "DONDER_FULL_COMBO"
        if spread > c["flatSpread"]:
            return None
        if red - blue >= c["goldMinRedBlue"] and green - blue >= c["goldMinGreenBlue"]:
            return "FULL_COMBO"
        if red - blue <= c["silverMaxRedBlue"]:
            return "PASS"
        return None

    def read_difficulty(self, panel, white):
        c = self.cfg["difficulty"]
        text = sub(panel, c["search"]).min(axis=2)
        scored = sorted(((max(best_match(text, cv2.resize(img, None, fx=s, fy=s))[0] for s in c["scales"]), level)
                         for level, img in self.labels.items()), reverse=True)
        if scored[0][0] < c["minScore"] or scored[0][0] - scored[1][0] < c["minMargin"]:
            return None
        if scored[0][1] != "EXTREME":
            return scored[0][1]
        blue, _, red = np.median(sub(panel, c["colour"]).reshape(-1, 3), axis=0) / white
        share = red / (red + blue + 1e-6)
        if share >= c["oniMinRed"]:
            return "EXTREME"
        return "EXTRA_EXTREME" if share <= c["uraMaxRed"] else None

    def read_gauge(self, photo, H, white):
        """(percent or None, whether any lit segment is yellow)"""
        c = self.cfg["gauge"]
        x, y = c["origin"]
        shift = np.array([[1, 0, -x], [-c["slope"], 1, -y + c["slope"] * x], [0, 0, 1.0]])
        bar = cv2.warpPerspective(photo, shift @ H, tuple(c["size"]))[c["rows"][0]:c["rows"][1]]
        n, (start, end) = c["segments"], c["span"]
        cool, lit, unlit, yellow = 0, [], [], False
        for i in range(n):
            a, b = start + i * (end - start) // n, start + (i + 1) * (end - start) // n
            blue, green, red = np.median(bar[:, a:b].reshape(-1, 3), axis=0) / white
            v = max(blue, green, red)
            lit.append(v >= c["lit"])
            unlit.append(v < c["unlit"])
            if not unlit[-1] and (blue > c["coolBlue"] * red or green > c["coolGreen"] * red):
                cool += 1
            if lit[-1] and green > c["yellow"] * red:
                yellow = True
        if cool >= c["fullCool"] * n:
            return 100, True  # only a full gauge turns rainbow
        if cool > c["partialMaxCool"] * n:
            return None, yellow
        count = next((i for i in range(n) if not lit[i]), n)
        if count == n or not all(unlit[count + 1:]) or (count + 1 < n and lit[count + 1]):
            return None, yellow
        return count * 100 // n, yellow

    def read_rank(self, panel, white):
        c = self.cfg["rank"]
        f = c["downscale"]
        area = cv2.resize(self.balanced(sub(panel, c["search"]), white), None, fx=f, fy=f, interpolation=cv2.INTER_AREA)
        scored = sorted(((max(best_match(area, cv2.resize(img, None, fx=f * s, fy=f * s, interpolation=cv2.INTER_AREA))[0]
                              for s in c["scales"]), name) for name, img in self.ranks.items()), reverse=True)
        if scored[0][0] < c["minScore"] or scored[0][0] - scored[1][0] < c["minMargin"]:
            return None
        return scored[0][1]

    def delta_glyphs(self, panel):
        c = self.cfg["delta"]
        z = c["zoom"]
        big = cv2.resize(sub(panel, c["search"]), None, fx=z, fy=z, interpolation=cv2.INTER_CUBIC)
        v = big.max(axis=2).astype(np.float32)
        if (sub(v, c["pill"]) < 0.5 * np.percentile(v, 95)).mean() < c["pillMinDark"]:
            return []
        light = sub(big.min(axis=2), c["inner"])
        threshold, _ = cv2.threshold(sub(light, c["otsu"]).copy(), 0, 255, cv2.THRESH_OTSU)
        ink = (light > threshold).astype(np.uint8) * 255
        n, labels, stats, _ = cv2.connectedComponentsWithStats(ink, connectivity=4)
        boxes = []
        for i in range(1, n):
            x, y, w, h, _ = (int(s) for s in stats[i])
            if not (c["height"][0] <= h <= c["height"][1] and c["width"][0] <= w <= c["width"][1]
                    and x > c["minX"] and x + w < c["maxRight"] and y > 0 and y + h < ink.shape[0]
                    and abs(y + h / 2 - c["centreY"]) < c["centreSlack"]):
                continue
            # The digits have a fixed pitch, so touching ones are split evenly.
            parts = max(1, int((w + c["gap"]) / c["pitch"] + 0.5))
            for k in range(parts):
                a = x + k * w // parts
                part = (labels[y:y + h, a:x + (k + 1) * w // parts] == i).astype(np.uint8)
                px, py, pw, ph = cv2.boundingRect(part)
                if pw:
                    glyph = cv2.resize(part[py:py + ph, px:px + pw].astype(np.float32), GLYPH, interpolation=cv2.INTER_AREA)
                    boxes.append((a + px, glyph, pw / ph, a + px + pw))
        boxes.sort(key=lambda b: b[0])
        if boxes:
            # The pill is empty left of the number, so ink there means a leading digit leaked away.
            end = boxes[0][0] - 4
            if end > c["minX"]:
                strip = ink[c["inkRows"][0]:c["inkRows"][1], c["minX"]:end] > 0
                if (strip.mean(axis=0) > c["inkColumn"]).sum() >= c["maxInkColumns"]:
                    return []
        if any(right[3] - left[3] > c["maxStep"] for left, right in zip(boxes, boxes[1:])):
            return []  # a hole in the middle: a digit leaked away
        return [(g, a) for _, g, a, _ in boxes]

    def read_delta(self, panel, templates=None):
        c = self.cfg["delta"]
        text = ""
        for glyph, aspect in self.delta_glyphs(panel):
            scored = sorted(((ncc(glyph, t) - 0.5 * abs(aspect - ta), ch) for ch, (t, ta) in (templates or self.delta).items()),
                            reverse=True)
            if scored[0][0] < c["minScore"] or scored[0][0] - scored[1][0] < c["minMargin"]:
                return None
            text += scored[0][1]
        digits = text[:-1]
        # Scores always end in 0, so the gain does too; and the arrow must close the number.
        if not text.endswith(ARROW) or not digits.isdigit() or digits[0] == "0" or digits[-1] != "0":
            return None
        return int(digits)

    # --- title ---
    def render_title(self, text):
        if text not in self.titles:
            font, stroke = self.title_font, self.cfg["title"]["stroke"]
            b = font.getbbox(text, stroke_width=stroke)
            im = Image.new("L", (max(1, b[2] - b[0]), max(1, b[3] - b[1])), 255)
            ImageDraw.Draw(im).text((-b[0], -b[1]), text, font=font, fill=255, stroke_width=stroke, stroke_fill=0)
            mask = (np.array(im) < 128).astype(np.uint8) * 255
            x, y, w, h = cv2.boundingRect(mask)
            self.titles[text] = mask[y:y + h, x:x + w] if w else None
        return self.titles[text]

    def title_mask(self, photo, H, panel, white):
        c = self.cfg["title"]
        blue, _, red = np.median(sub(panel, [100, 280, 515, 290]).reshape(-1, 3), axis=0) / white
        centre = c["centre"][1 if blue > red else 0]  # the 2P panel's score box is blue
        left, top, right, bottom = c["band"]
        x0, sl = centre + left, c["slope"]
        shift = np.array([[1, 0, -x0], [-sl, 1, -top + sl * c["centre"][0]], [0, 0, 1.0]])
        band = cv2.warpPerspective(photo, shift @ H, (right - left, bottom - top), borderValue=(255, 255, 255))
        v = band.max(axis=2).astype(np.float32)
        k, b = c["backgroundDilate"], c["backgroundBlur"]
        background = cv2.blur(cv2.dilate(v, np.ones((k, k), np.uint8)), (b, b))
        dark = (v < c["darkRatio"] * background).astype(np.uint8) * 255

        n, labels, stats, _ = cv2.connectedComponentsWithStats(dark, connectivity=8)
        parts = []
        for i in range(1, n):
            x, y, w, h, area = (int(s) for s in stats[i])
            if x > 0 and y > 0 and x + w < dark.shape[1] and y + h < dark.shape[0] and area >= 25:
                parts.append((x, y, x + w, y + h, i))
        tall = [p for p in parts if p[3] - p[1] >= 25]
        if not tall:
            return None
        seed = min(tall, key=lambda p: abs((p[0] + p[2]) / 2 + left))
        box, taken, grew = list(seed[:4]), {seed[4]}, True
        while grew:
            grew = False
            for x0, y0, x1, y1, i in parts:
                if i in taken or not box[1] - 5 < (y0 + y1) / 2 < box[3] + 5:
                    continue
                if x0 < box[2] + 48 and x1 > box[0] - 48:
                    taken.add(i)
                    box = [min(box[0], x0), min(box[1], y0), max(box[2], x1), max(box[3], y1)]
                    grew = True
        mask = (np.isin(labels, list(taken)) * 255).astype(np.uint8)[box[1]:box[3], box[0]:box[2]]
        return self.deskew(mask)

    @staticmethod
    def deskew(mask):
        h, w = mask.shape
        padded = cv2.copyMakeBorder(mask, 24, 24, 0, 0, cv2.BORDER_CONSTANT, value=0)
        best = None
        for i in range(17):
            sl = -0.02 + i * 0.0025
            m = np.float32([[1, 0, 0], [-sl, 1, sl * w / 2]])
            out = cv2.warpAffine(padded, m, (w, h + 48), flags=cv2.INTER_LINEAR)
            rows = (out > 127).sum(axis=1).astype(float)
            energy = float((rows * rows).sum())  # highest when the line of text is level
            if best is None or energy > best[0]:
                best = (energy, out)
        x, y, w, h = cv2.boundingRect((best[1] > 127).astype(np.uint8))
        return best[1][y:y + h, x:x + w] if w else None

    def read_title(self, mask, titles):
        c = self.cfg["title"]
        if mask is None:
            return None
        height, aspect = c["height"], mask.shape[1] / mask.shape[0]
        width = max(30, int(height * aspect))

        def norm(img):
            small = cv2.resize(img, (width, height), interpolation=cv2.INTER_AREA).astype(np.float32)
            return cv2.GaussianBlur(small, (3, 3), 0)

        query, scored = norm(mask), []
        chunks = max(1, int(width / c["chunk"] + 0.5))
        for title in titles:
            rendered = self.render_title(title)
            if rendered is None or abs(np.log(aspect * rendered.shape[0] / rendered.shape[1])) > c["maxAspectLog"]:
                continue
            ref = norm(rendered)
            padded = cv2.copyMakeBorder(ref, 4, 4, 12, 12, cv2.BORDER_CONSTANT, value=0)
            total = 0.0
            for k in range(chunks):
                a, b = k * width // chunks, (k + 1) * width // chunks
                total += best_match(padded[:, a:b + 24], query[:, a:b])[0]
            scored.append((total / chunks, title, ref))
        scored.sort(key=lambda s: s[0], reverse=True)
        if not scored or scored[0][0] < c["minScore"]:
            return None
        if len(scored) > 1 and scored[0][0] - scored[1][0] < c["minMargin"]:
            return None

        # One wrong character hardly moves the average, so also demand every narrow window agrees.
        shift = c["windowShift"]
        padded = cv2.copyMakeBorder(scored[0][2], 4, 4, shift, shift, cv2.BORDER_CONSTANT, value=0)
        win, windows = min(width, int(height * c["window"])), []
        for u in list(range(0, max(1, width - win), max(1, win // 3))) + [width - win]:
            part = query[:, u:u + win]
            if part.std() >= 1:
                windows.append(best_match(padded[:, u:u + win + 2 * shift], part)[0])
        if not windows:
            return None
        mean = float(np.mean(windows))
        # The sharper the photo, the less excuse any one character has for not matching.
        ratio = c["cleanWindowRatio"] if mean >= c["cleanScore"] else c["minWindowRatio"]
        if min(windows) < c["minWindow"] or min(windows) < ratio * mean:
            return None
        return scored[0][1]

    def read(self, photo, H, panel, numbers, titles, delta_templates=None):
        """numbers: the confidently read main fields, used to veto impossible combinations."""
        white = self.white(panel)
        gauge = self.read_gauge(photo, H, white)
        crown = self.read_crown(panel, white, gauge)
        ok, bad = numbers.get("ok"), numbers.get("bad")
        if crown == "DONDER_FULL_COMBO" and (ok or bad):
            crown = None
        elif crown == "FULL_COMBO" and (bad or (ok == 0 and bad == 0)):
            crown = None
        elif crown == "PASS" and bad == 0:
            crown = None
        delta = self.read_delta(panel, delta_templates)
        if delta is not None and "points" in numbers and delta > numbers["points"]:
            delta = None
        return {
            "crown": crown,
            "difficulty": self.read_difficulty(panel, white),
            "gauge": gauge[0],
            "rank": self.read_rank(panel, white),
            "bestDelta": delta,
            "title": self.read_title(self.title_mask(photo, H, panel, white), titles),
        }
