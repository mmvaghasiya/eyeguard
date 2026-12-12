"""Makes the store screenshots in each language: same app screens, caption translated.

python3 tools/screenshots.py  -> play/screenshots/<locale>/phone-N.jpg
Needs Noto fonts (fonts-noto-core, fonts-noto-cjk) and Pillow with raqm for Indic and Arabic shaping.
"""
import os
import subprocess
import sys

from PIL import Image, ImageDraw, ImageFont, features

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(ROOT, "play"))
from listings import L  # noqa: E402

SRC = os.path.join(ROOT, "play", "screenshots")
CAP_H = 280          # caption band at the top of each screenshot

FAMILY = {
    "hi-IN": "Noto Sans Devanagari", "mr-IN": "Noto Sans Devanagari", "gu-IN": "Noto Sans Gujarati",
    "bn-BD": "Noto Sans Bengali", "ta-IN": "Noto Sans Tamil", "te-IN": "Noto Sans Telugu",
    "kn-IN": "Noto Sans Kannada", "ml-IN": "Noto Sans Malayalam", "ar": "Noto Sans Arabic",
    "th": "Noto Sans Thai", "ja-JP": "Noto Sans CJK JP", "ko-KR": "Noto Sans CJK KR",
}
CJK_INDEX = {"ja-JP": 0, "ko-KR": 1}   # NotoSansCJK-*.ttc face order: JP, KR, SC, TC, HK


def font_file(family, bold):
    return subprocess.check_output(["fc-match", "-f", "%{file}", family + (":bold" if bold else ":regular")]).decode()


def font(loc, bold, size):
    fam = FAMILY.get(loc, "Noto Sans")
    f = font_file(fam, bold)
    kw = {"layout_engine": ImageFont.Layout.RAQM}
    if f.endswith(".ttc"):
        kw["index"] = CJK_INDEX.get(loc, 0)
    return ImageFont.truetype(f, size, **kw)


_cmaps = {}


def has_glyph(fnt, ch):
    from fontTools.ttLib import TTFont
    key = fnt.path + str(getattr(fnt, "index", 0))
    if key not in _cmaps:
        tt = TTFont(fnt.path, fontNumber=getattr(fnt, "index", 0) or 0) if fnt.path.endswith(".ttc") else TTFont(fnt.path)
        _cmaps[key] = tt.getBestCmap()
    return ord(ch) in _cmaps[key] or ch == " "


def runs(text, loc, bold, size):
    """Splits text into pieces drawn with the script font, and Latin pieces (PIN, A4) with Noto Sans."""
    main = font(loc, bold, size)
    latin = ImageFont.truetype(font_file("Noto Sans", bold), size, layout_engine=ImageFont.Layout.RAQM)
    out = []
    for ch in text:
        f = main if has_glyph(main, ch) else latin
        if out and out[-1][1] is f:
            out[-1][0] += ch
        else:
            out.append([ch, f])
    return out


def width(draw, rs, direction=None):
    return sum(draw.textlength(t, font=f, direction=direction) for t, f in rs)


def fit(draw, text, loc, bold, size, max_w):
    direction = "rtl" if loc == "ar" else None
    while size > 20:
        rs = runs(text, loc, bold, size)
        if width(draw, rs, direction) <= max_w:
            return rs
        size -= 2
    return runs(text, loc, bold, size)


def draw_runs(draw, rs, cx, cy, fill, loc):
    if loc == "ar":   # one font, right to left
        draw.text((cx, cy), "".join(t for t, _ in rs), font=rs[0][1], fill=fill, anchor="mm", direction="rtl")
        return
    x = cx - width(draw, rs) / 2
    for t, f in rs:
        draw.text((x, cy), t, font=f, fill=fill, anchor="lm")
        x += draw.textlength(t, font=f)


def make(loc, caps):
    out_dir = os.path.join(SRC, loc)
    os.makedirs(out_dir, exist_ok=True)
    for i, (head, sub) in enumerate(caps, 1):
        im = Image.open(os.path.join(SRC, f"phone-{i}.jpg")).convert("RGB")
        w, _ = im.size
        # wipe the old caption: repeat the background colour of the left edge across each row
        edge = im.crop((0, 0, 4, CAP_H)).resize((1, CAP_H))
        im.paste(edge.resize((w, CAP_H)), (0, 0))
        d = ImageDraw.Draw(im)
        draw_runs(d, fit(d, head, loc, True, 64, w - 80), w / 2, 128, "white", loc)
        draw_runs(d, fit(d, sub, loc, False, 40, w - 100), w / 2, 206, (235, 245, 243), loc)
        im.save(os.path.join(out_dir, f"phone-{i}.jpg"), quality=90)


if __name__ == "__main__":
    assert features.check("raqm"), "Pillow needs raqm for Indic/Arabic text"
    for loc, v in L.items():
        if loc == "en-US":
            continue
        make(loc, v["caps"])
        print("made", loc)
