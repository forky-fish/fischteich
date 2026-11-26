# -*- coding: utf-8 -*-
"""Zeichnet das Server-Icon fuer "Der Fischteich" (64x64, Pixel-Art auf 32x32 gezeichnet)."""
import math
import struct
import sys
import zlib


def write_png(path, px):
    h, w = len(px), len(px[0])
    raw = bytearray()
    for row in px:
        raw.append(0)
        for p in row:
            raw.extend(p)

    def chunk(tag, d):
        return struct.pack(">I", len(d)) + tag + d + struct.pack(">I", zlib.crc32(tag + d) & 0xFFFFFFFF)

    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0))
                + chunk(b"IDAT", zlib.compress(bytes(raw), 9)) + chunk(b"IEND", b""))


N = 32
img = [[None] * N for _ in range(N)]


def put(x, y, c):
    if 0 <= x < N and 0 <= y < N:
        img[y][x] = c + (255,) if len(c) == 3 else c


# Wasser: Verlauf von tuerkis (oben) zu tiefblau (unten)
for y in range(N):
    t = y / (N - 1)
    base = (int(40 + (12 - 40) * t), int(150 + (60 - 150) * t), int(190 + (130 - 190) * t))
    for x in range(N):
        put(x, y, base)

# Wellen-Linien
for y0, x0, x1 in [(4, 3, 9), (9, 18, 24), (24, 4, 11), (28, 18, 26), (20, 25, 30)]:
    for x in range(x0, x1):
        put(x, y0, (110, 205, 225))

# Seerosenblatt oben rechts mit Bluete
for y in range(N):
    for x in range(N):
        d = math.hypot(x - 25.5, y - 6.5)
        if d <= 4.6 and not (x >= 25 and 5 <= y <= 6 and x - 25 > (6.5 - y)):
            put(x, y, (70, 150, 60) if d > 3.6 else (95, 180, 75))
for x, y in [(24, 5), (25, 4), (26, 5), (25, 5)]:
    put(x, y, (240, 150, 190))
put(25, 5, (255, 230, 120))

# Fisch (Koi): Koerper als Ellipse
cx, cy, rx, ry = 13.5, 17.5, 9.2, 5.4
ORANGE, HELL, DUNKEL, WEISS = (240, 120, 30), (255, 175, 80), (190, 75, 20), (250, 245, 235)
for y in range(N):
    for x in range(N):
        v = ((x - cx) / rx) ** 2 + ((y - cy) / ry) ** 2
        if v <= 1.0:
            c = ORANGE
            if y >= cy + 1.5:
                c = HELL
            if y <= cy - 3.5:
                c = DUNKEL
            if v > 0.82:
                c = DUNKEL
            put(x, y, c)
# weisse Koi-Flecken
for x, y in [(12, 15), (13, 15), (13, 16), (17, 18), (18, 18), (18, 17)]:
    put(x, y, WEISS)
# Schwanzflosse
for i in range(6):
    for y in range(int(cy) - i, int(cy) + i + 1):
        put(22 + i, y, ORANGE if i < 5 else DUNKEL)
for y in range(int(cy) - 5, int(cy) + 6, 2):
    put(27, y, DUNKEL)
# Rueckenflosse und Bauchflosse
for x, y in [(12, 11), (13, 11), (14, 11), (13, 10), (15, 12)]:
    put(x, y, DUNKEL)
for x, y in [(11, 23), (12, 23), (12, 24)]:
    put(x, y, DUNKEL)
# Auge und Maul
put(7, 16, (20, 20, 30))
put(7, 15, (255, 255, 255))
put(4, 18, (150, 50, 20))

# Luftblasen
for x, y in [(3, 12), (2, 9), (4, 6), (3, 3)]:
    put(x, y, (200, 240, 250))
put(4, 9, (240, 250, 255))

# Rahmen (dunkles Teichufer)
for i in range(N):
    for x, y in [(i, 0), (i, N - 1), (0, i), (N - 1, i)]:
        put(x, y, (30, 50, 40))

# auf 64x64 hochskalieren (scharfe Pixel)
big = [[img[y // 2][x // 2] for x in range(64)] for y in range(64)]
out = sys.argv[1] if len(sys.argv) > 1 else "server-icon.png"
write_png(out, big)
print("geschrieben:", out)
