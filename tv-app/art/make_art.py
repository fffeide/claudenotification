"""Genera el ícono y el banner de Timbre. Uso: python3 make_art.py <carpeta res>"""
import math, os, sys
from PIL import Image, ImageDraw, ImageFont, ImageFilter

GOLD = (255, 181, 71)
ORANGE = (240, 128, 36)
INK = (27, 19, 6)
BG = (15, 16, 19)
FONT = "/usr/share/fonts/opentype/inter/Inter-Bold.otf"

def gradient(size, c1, c2):
    w, h = size
    g = Image.new("RGB", size)
    px = g.load()
    for y in range(h):
        for x in range(w):
            t = (x + y) / (w + h)
            px[x, y] = tuple(int(c1[i] + (c2[i] - c1[i]) * t) for i in range(3))
    return g

def bell(draw, cx, cy, s, color, waves=True):
    """Campana clásica centrada en (cx, cy); s = alto total aproximado."""
    r = s * 0.20                      # radio del domo
    top = cy - s * 0.40               # arriba del domo
    dome_cy = top + r
    bottom = cy + s * 0.20            # donde empieza el borde
    flare = s * 0.43                  # medio ancho abajo
    pts = []
    for i in range(0, 91):            # cuarto de círculo derecho del domo
        a = math.radians(-90 + i)
        pts.append((cx + r * math.cos(a), dome_cy + r * math.sin(a)))
    n = 80
    for i in range(1, n + 1):         # costado que se abre suave hacia abajo
        t = i / n
        y = dome_cy + (bottom - dome_cy) * t
        pts.append((cx + r + (flare - r) * (t ** 2.4), y))
    left = [(2 * cx - x, y) for x, y in reversed(pts)]
    draw.polygon(pts + left, fill=color)
    lip = s * 0.50
    draw.rounded_rectangle([cx - lip, bottom - s * 0.015, cx + lip, bottom + s * 0.075],
                           radius=s * 0.045, fill=color)                   # borde
    k = s * 0.055
    draw.ellipse([cx - k, top - s * 0.095, cx + k, top - s * 0.095 + 2 * k], fill=color)  # perilla
    c = s * 0.095
    draw.pieslice([cx - c, bottom + s * 0.075 - c, cx + c, bottom + s * 0.075 + c],
                  start=0, end=180, fill=color)                            # badajo
    if waves:
        w = int(s * 0.05)
        for rad in (0.60, 0.76):
            box = [cx - s * rad, dome_cy - s * rad, cx + s * rad, dome_cy + s * rad]
            draw.arc(box, start=-40, end=-8, fill=color, width=w)
            draw.arc(box, start=188, end=220, fill=color, width=w)

def icon(px):
    S = px * 4
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    bg = gradient((S, S), GOLD, ORANGE).convert("RGBA")
    mask = Image.new("L", (S, S), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, S - 1, S - 1], radius=int(S * 0.23), fill=255)
    img.paste(bg, (0, 0), mask)
    d = ImageDraw.Draw(img)
    bell(d, S / 2, S * 0.53, S * 0.56, INK)
    return img.resize((px, px), Image.LANCZOS)

def banner(w, h):
    S = 3
    img = Image.new("RGB", (w * S, h * S), BG)
    # brillo cálido detrás del ícono
    glow = Image.new("RGB", img.size, BG)
    gd = ImageDraw.Draw(glow)
    gd.ellipse([-w * S * 0.15, -h * S * 0.4, w * S * 0.6, h * S * 1.4], fill=(70, 45, 15))
    glow = glow.filter(ImageFilter.GaussianBlur(w * S * 0.12))
    img = Image.blend(img, glow, 0.9)
    ic = icon(int(h * S * 0.52))
    img.paste(ic, (int(w * S * 0.09), int((h * S - ic.size[1]) / 2)), ic)
    d = ImageDraw.Draw(img)
    f = ImageFont.truetype(FONT, int(h * S * 0.27))
    x = int(w * S * 0.09 + ic.size[0] + w * S * 0.06)
    tb = d.textbbox((0, 0), "Timbre", font=f)
    d.text((x, (h * S - (tb[3] - tb[1])) / 2 - tb[1]), "Timbre", font=f, fill=(247, 245, 240))
    return img.resize((w, h), Image.LANCZOS)

if __name__ == "__main__":
    res = sys.argv[1]
    for folder, px in (("mipmap-mdpi", 48), ("mipmap-hdpi", 72), ("mipmap-xhdpi", 96),
                       ("mipmap-xxhdpi", 144), ("mipmap-xxxhdpi", 192)):
        os.makedirs(f"{res}/{folder}", exist_ok=True)
        icon(px).save(f"{res}/{folder}/ic_launcher.png")
    os.makedirs(f"{res}/drawable-xhdpi", exist_ok=True)
    banner(640, 360).save(f"{res}/drawable-xhdpi/banner.png")
    if len(sys.argv) > 2:
        icon(512).save(f"{sys.argv[2]}/icon-512.png")
        banner(640, 360).save(f"{sys.argv[2]}/banner.png")
