#!/usr/bin/env python3
"""RML Studio original artwork generator (MIT, (c) 2008-2026 Harry Ho).

Regenerates every brand-bearing image with original geometric work.
Run from the repo root:  python3 tools/generate-artwork.py
Design system: flat 2-tone, indigo #4C6EF5 primary, slate #334155 dark,
teal #0CA678 accent, white cards with soft borders.
"""
from PIL import Image, ImageDraw, ImageFont
import os

OUT = "src/rmls/src/main/resources/com/rm/images"
FDIR = "/usr/share/fonts/truetype/dejavu/"
SANS_B = FDIR + "DejaVuSans-Bold.ttf"
SANS = FDIR + "DejaVuSans.ttf"

INDIGO = (76, 110, 245, 255)      # primary
INDIGO_D = (59, 86, 197, 255)     # primary shade
SLATE = (51, 65, 85, 255)         # dark
TEAL = (12, 166, 120, 255)        # accent
AMBER = (245, 159, 0, 255)        # secondary accent
PAPER = (255, 255, 255, 255)
BORDER = (203, 213, 225, 255)


def card(w, h):
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    r = max(3, min(w, h) // 7)
    d.rounded_rectangle([0, 0, w - 1, h - 1], radius=r, fill=PAPER,
                        outline=BORDER, width=1)
    return img, d


def save(img, name):
    img.convert("RGB").save(os.path.join(OUT, name), "JPEG", quality=92)
    print(name, img.size)


# ---------------------------------------------------------------- data model
img, d = card(41, 48)
x0, x1 = 7, 33
ty, by = 8, 39
d.ellipse([x0, by - 6, x1, by + 6], fill=INDIGO_D)
d.rectangle([x0, ty + 4, x1, by], fill=INDIGO)
d.ellipse([x0, ty - 3, x1, ty + 7], fill=(127, 152, 250, 255))
d.arc([x0, 17, x1, 27], 0, 180, fill=PAPER, width=2)
d.arc([x0, 25, x1, 35], 0, 180, fill=PAPER, width=2)
save(img, "datamodel.jpg")

# ----------------------------------------------------------------- equation
img, d = card(61, 42)
f = ImageFont.truetype(SANS_B, 24)
d.text((31, 19), "\u2211", font=f, fill=INDIGO, anchor="mm")
f2 = ImageFont.truetype(SANS, 13)
d.text((47, 26), "x", font=f2, fill=SLATE, anchor="mm")
d.line([12, 31, 22, 31], fill=TEAL, width=2)
save(img, "equation.jpg")

# ---------------------------------------------------------------- estimation
img, d = card(61, 42)
pts = [(13, 30), (20, 26), (27, 22), (34, 19), (41, 13), (48, 11)]
d.line([(11, 33), (50, 9)], fill=INDIGO, width=2)
for i, (x, y) in enumerate(pts):
    c = TEAL if i % 2 else SLATE
    d.ellipse([x - 2, y - 2, x + 2, y + 2], fill=c)
d.line([11, 35, 51, 35], fill=BORDER, width=2)
d.line([11, 35, 11, 7], fill=BORDER, width=2)
save(img, "estimation.jpg")

# ---------------------------------------------------------------- evaluation
img, d = card(64, 44)
d.arc([12, 8, 52, 40], 180, 360, fill=SLATE, width=4)
d.arc([12, 8, 52, 40], 200, 285, fill=TEAL, width=4)
cx, cy = 32, 24
d.line([cx, cy, 44, 14], fill=AMBER, width=3)
d.ellipse([cx - 3, cy - 3, cx + 3, cy + 3], fill=INDIGO)
save(img, "evaluation.jpg")

# --------------------------------------------------------------- explanation
img, d = card(64, 42)
f = ImageFont.truetype(SANS_B, 20)
d.text((14, 21), "\u00b6", font=f, fill=INDIGO, anchor="lm")
for i, y in enumerate((13, 20, 27)):
    w = 30 - i * 4
    d.line([26, y, 26 + w, y], fill=SLATE if i else TEAL, width=2)
save(img, "explanation.jpg")

# ------------------------------------------------------------- app mark rm.jpg
img = Image.new("RGBA", (48, 48), (0, 0, 0, 0))
d = ImageDraw.Draw(img)
d.rounded_rectangle([1, 1, 46, 46], radius=10, fill=INDIGO)
d.rounded_rectangle([1, 26, 46, 46], radius=10, fill=INDIGO_D)
f = ImageFont.truetype(SANS_B, 15)
d.text((24, 20), "RML", font=f, fill=PAPER, anchor="mm")
d.ellipse([20, 30, 28, 38], fill=TEAL)
img.convert("RGB").save(os.path.join(OUT, "rm.jpg"), "JPEG", quality=92)
print("rm.jpg", img.size)

# ------------------------------------------------------- toolbar badge rm.gif
img = Image.new("RGBA", (48, 48), (0, 0, 0, 0))
d = ImageDraw.Draw(img)
d.rounded_rectangle([1, 1, 46, 46], radius=10, fill=INDIGO)
d.rounded_rectangle([1, 26, 46, 46], radius=10, fill=INDIGO_D)
d.text((24, 20), "RML", font=f, fill=PAPER, anchor="mm")
d.ellipse([20, 30, 28, 38], fill=TEAL)
img.convert("P", palette=Image.ADAPTIVE, colors=64).save(
    os.path.join(OUT, "rm.gif"), "GIF")
print("rm.gif", img.size)

# ------------------------------------------------------------------ banners
def banner(name, w, h, text, size):
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.rounded_rectangle([0, 0, w - 1, h - 1], radius=6, fill=SLATE)
    d.rectangle([0, h - 4, w - 1, h - 1], fill=INDIGO)
    fb = ImageFont.truetype(SANS_B, size)
    d.text((10, (h - 4) // 2 + 1), text, font=fb, fill=PAPER, anchor="lm")
    d.ellipse([w - 12, h // 2 - 3, w - 6, h // 2 + 3], fill=TEAL)
    save(img, name)

banner("rmlogo.jpg", 177, 25, "RML Studio", 15)
banner("rmcomponents.jpg", 211, 24, "RML Components", 14)
banner("researchflows.jpg", 215, 21, "Research Flows", 13)
banner("researchmaps.jpg", 209, 23, "Research Maps", 13)
banner("rmsys.jpg", 143, 28, "RML System", 14)
banner("analysis.jpg", 107, 25, "Analysis", 13)
banner("data.jpg", 109, 28, "Data", 14)

# -------------------------------------------------------------------- search
img, d = card(32, 32)
d.ellipse([6, 5, 21, 20], outline=INDIGO, width=3)
d.line([19, 18, 27, 26], fill=SLATE, width=4)
save(img, "search.jpg")

# ---------------------------------------------------------------- component
img, d = card(32, 28)
d.polygon([(16, 5), (26, 11), (16, 17), (6, 11)], fill=INDIGO)
d.rectangle([13, 16, 19, 23], fill=SLATE)
save(img, "component.jpg")

# ------------------------------------------------------------- splash lockup
img = Image.new("RGB", (190, 123), (255, 255, 255))
d = ImageDraw.Draw(img)
d.rounded_rectangle([30, 6, 98, 74], radius=14, fill=INDIGO)
d.rounded_rectangle([30, 42, 98, 74], radius=14, fill=INDIGO_D)
f2 = ImageFont.truetype(SANS_B, 22)
d.text((64, 35), "RML", font=f2, fill=(255, 255, 255), anchor="mm")
d.ellipse([58, 48, 70, 60], fill=TEAL)
f3 = ImageFont.truetype(SANS_B, 26)
d.text((95, 90), "RML Studio", font=f3, fill=SLATE, anchor="mm")
d.text((95, 110), "machine learning workbench",
       font=ImageFont.truetype(SANS, 9), fill=(100, 116, 139), anchor="mm")
save(img, "startup_logo.jpg")

# ------------------------------------------------------------- node arrows
for name, col, rot in (("nodeopen.jpg", TEAL, 0), ("nodeclose.jpg", SLATE, 90)):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.polygon([(4, 2), (13, 8), (4, 14)], fill=col)
    if rot:
        img = img.rotate(-rot)
    img.convert("RGB").save(os.path.join(OUT, name), "JPEG", quality=92)
    print(name, (16, 16))

print("ALL ARTWORK DONE")
