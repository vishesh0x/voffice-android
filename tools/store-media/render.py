"""Pillow port of tools/store-media/render.js (same sizes, colours, captions and layout).

Usage: python3 render.py <store-media dir>
Reads the shot lists and captions from render.js, the shots from src/ and paper_mono.ttf, writes out/.
"""
import re, sys, os
from PIL import Image, ImageDraw, ImageFont, ImageFilter

D = sys.argv[1]
OUT = os.path.join(D, 'out')
for d in ['phoneScreenshots', 'sevenInchScreenshots', 'tenInchScreenshots']:
    os.makedirs(os.path.join(OUT, d), exist_ok=True)
JS = open(os.path.join(D, 'render.js'), encoding='utf-8').read()
FONT = os.path.join(D, 'paper_mono.ttf')
PAPER, INK, VERM, SUB = (247, 245, 240), (26, 25, 23), (196, 66, 26), (92, 88, 80)


def block(name):
    body = JS[JS.index('const %s = [' % name):]
    body = body[:body.index('];')]
    return [re.findall(r"'((?:[^'\\]|\\.)*)'", line) for line in body.splitlines() if line.strip().startswith('[')]


PHONE, TABLET = block('phone'), block('tablet')
PATHS = re.findall(r'fill="(#[0-9A-F]{6})" d="([^"]+)"', JS)


def font(px):
    return ImageFont.truetype(FONT, px)


def runs(html):
    """'A<br><em>b</em>' -> lines of (text, colour)."""
    lines, cur, colour = [], [], INK
    for tok in re.split(r'(<br>|<em>|</em>)', html):
        if tok == '<br>': lines.append(cur); cur = []
        elif tok == '<em>': colour = VERM
        elif tok == '</em>': colour = INK
        elif tok: cur.append((tok, colour))
    lines.append(cur)
    return lines


def text_width(line, f, px, spacing):
    return sum(f.getlength(ch) + spacing * px for t, _ in line for ch in t)


def draw_runs(dr, x, y, html, px, line_h=1.12, spacing=-0.02, width=None, colour=None):
    f = font(px)
    lines = runs(html)
    if width:  # wrap long lines (subtitles)
        wrapped = []
        for line in lines:
            words, cur = [(w, c) for t, c in line for w in re.split(r'(?<= )', t) if w], []
            for w in words:
                if cur and text_width(cur + [w], f, px, spacing) > width:
                    wrapped.append(cur); cur = []
                cur.append(w)
            wrapped.append(cur)
        lines = wrapped
    asc = f.getmetrics()[0]
    for i, line in enumerate(lines):
        cx = x
        base = y + i * px * line_h + (px * line_h - px) / 2 + px * 0.8
        for t, c in line:
            for ch in t:
                dr.text((cx, base), ch, font=f, fill=colour or c, anchor='ls')
                cx += f.getlength(ch) + spacing * px
    return len(lines) * px * line_h


def rounded(img, r):
    m = Image.new('L', (img.width * 4, img.height * 4), 0)
    ImageDraw.Draw(m).rounded_rectangle([0, 0, m.width - 1, m.height - 1], r * 4, fill=255)
    img = img.convert('RGBA'); img.putalpha(m.resize(img.size, Image.LANCZOS))
    return img


def frame(shot_name, width, b, r):
    shot = Image.open(os.path.join(D, 'src', shot_name)).convert('RGB')
    h = round(shot.height * width / shot.width)
    shot = rounded(shot.resize((width, h), Image.LANCZOS), r - b)
    f = rounded(Image.new('RGB', (width + 2 * b, h + 2 * b), INK), r)
    f.alpha_composite(shot, (b, b))
    return f


def paste_framed(canvas, fr, x, y):
    # box-shadow: 0 30px 60px -30px rgba(26,25,23,.45)
    pad = 120
    sh = Image.new('RGBA', (fr.width + 2 * pad, fr.height + 2 * pad), (0, 0, 0, 0))
    ImageDraw.Draw(sh).rounded_rectangle([pad + 30, pad + 30 + 30, pad + fr.width - 30, pad + fr.height - 30 + 30], 20, fill=INK + (115,))
    sh = sh.filter(ImageFilter.GaussianBlur(30))
    canvas.paste(sh, (x - pad, y - pad), sh)
    canvas.paste(fr, (x, y), fr)


def page(w, h):
    return Image.new('RGBA', (w, h), PAPER + (255,))


def save(img, rel):
    img.convert('RGB').save(os.path.join(OUT, rel), optimize=True)


def phone_page(img, cap, sub):
    c = page(1080, 1920); dr = ImageDraw.Draw(c)
    x, y = 90, 110
    dr.rectangle([x, y, x + 71, y + 3], fill=VERM); y += 4 + 28
    y += draw_runs(dr, x, y, cap, 84)
    y += 38 * 0.5
    y += draw_runs(dr, x, y, sub, 38, line_h=1.35, spacing=0, width=900, colour=SUB)
    fr = frame(img, 620, 16, 40)
    y += 70
    paste_framed(c, fr, (1080 - fr.width) // 2, round(y))
    return c


def tablet_page(img, cap, W, H):
    k = W / 2560
    c = page(W, H); dr = ImageDraw.Draw(c)
    px = round(76 * k); x, y = round(150 * k), round(90 * k)
    line_h = px * 1.12
    dr.rectangle([x, y + line_h / 2 - 2, x + 71, y + line_h / 2 + 1], fill=VERM)
    draw_runs(dr, x + 72 + round(32 * k), y, cap, px)
    fr = frame(img, round(2060 * k), round(14 * k), round(36 * k))
    paste_framed(c, fr, (W - fr.width) // 2, round(y + line_h + 70 * k))
    return c


def mark(size, vb):
    """The folded V from render.js's icon SVG paths, viewBox (x, y, w)."""
    s = 4
    m = Image.new('RGBA', (size * s, size * s), (0, 0, 0, 0)); dr = ImageDraw.Draw(m)
    vx, vy, vw = vb
    for colour, d in PATHS:
        pts = [(float(a), float(b)) for a, b in re.findall(r'(-?[\d.]+),(-?[\d.]+)', d)]
        dr.polygon([((px - vx) * size * s / vw, (py - vy) * size * s / vw) for px, py in pts], fill=colour)
    return m.resize((size, size), Image.LANCZOS)


def icon():
    s = 512 * 4
    g = Image.new('RGB', (1, 2)); g.putpixel((0, 0), (0xFB, 0xF9, 0xF4)); g.putpixel((0, 1), (0xEF, 0xEB, 0xE3))
    tile = g.resize((512, 512), Image.BILINEAR).convert('RGBA')
    tile.alpha_composite(mark(512, (10, 10, 88)))
    return tile


def feature():
    c = page(1024, 500); dr = ImageDraw.Draw(c)
    c.alpha_composite(mark(88, (16, 16, 76)), (64, 70))
    f72 = font(72)
    cx = 64 + 88 + 22
    for ch in 'Voffice':
        dr.text((cx, 70 + 44), ch, font=f72, fill=INK, anchor='lm'); cx += f72.getlength(ch) - 0.03 * 72
    y = 70 + 88 + 40
    dr.rectangle([64, y, 64 + 71, y + 3], fill=VERM); y += 4 + 22
    m = re.search(r'width:430px">(.*?)</div>', JS); n = re.search(r'color:#C4421A">(.*?)</div>', JS)
    y += draw_runs(dr, 64, y, m.group(1), 27, line_h=1.4, spacing=0)
    draw_runs(dr, 64, y, n.group(1), 27, line_h=1.4, spacing=0, colour=VERM)
    for name, left, top, rot in [('ScreenShots-report_docx.png', 530, 70, -4), ('ScreenShots-sales_xlsx.png', 750, 44, 3)]:
        fr = frame(name, 220, 8, 22)
        rf = fr.rotate(-rot, resample=Image.BICUBIC, expand=True)
        cx, cy = left + fr.width / 2, top + fr.height / 2
        x, y0 = round(cx - rf.width / 2), round(cy - rf.height / 2)
        sh = Image.new('RGBA', c.size, (0, 0, 0, 0))
        sh.paste(Image.new('RGBA', rf.size, INK + (90,)), (x, y0 + 30), rf)
        c.alpha_composite(sh.filter(ImageFilter.GaussianBlur(24)))
        c.paste(rf, (x, y0), rf)
    return c


for i, (img, cap, sub) in enumerate(PHONE):
    save(phone_page(img, cap, sub), 'phoneScreenshots/%d.png' % (i + 1))
for i, (img, cap) in enumerate(TABLET):
    save(tablet_page(img, cap, 1920, 1200), 'sevenInchScreenshots/%d.png' % (i + 1))
    save(tablet_page(img, cap, 2560, 1600), 'tenInchScreenshots/%d.png' % (i + 1))
save(feature(), 'featureGraphic.png')
save(icon(), 'icon.png')
print('done', len(PHONE), len(TABLET))
