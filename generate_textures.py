#!/usr/bin/env python3
"""Generate Conductive Copper's textures: carbonized bamboo, as an item and as a filament dark and glowing.

The stock is vanilla's bamboo art, read out of the jar, recoloured by brightness:
to charcoal greys for carbonized bamboo, and to a filament's orange for the stalk
lit. The grain stays the game's own, so it reads as bamboo that has been charred.

Pure stdlib PNG reader and writer (zlib + struct), as the rest of the suite's
generators are. Deterministic: re-running produces identical bytes.

Usage: python3 generate_textures.py [path/to/minecraft.jar]
"""

import glob
import os
import struct
import sys
import zipfile
import zlib

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, "src/main/resources/assets/conductive_copper/textures")


def find_jar():
    if len(sys.argv) > 1:
        return sys.argv[1]
    if os.environ.get("MINECRAFT_JAR"):
        return os.environ["MINECRAFT_JAR"]
    version = None
    for line in open(os.path.join(HERE, "gradle.properties")):
        key, sep, value = line.partition("=")
        if sep and key.strip() == "minecraft_version":
            version = value.strip()
    found = sorted(glob.glob(os.path.expanduser(f"~/.gradle/caches/fabric-loom/{version}/minecraft-merged*.jar")))
    if not found:
        sys.exit(f"no Minecraft {version} jar in the Loom cache: build once, or pass the jar")
    return found[0]


def read_png(data):
    assert data[:8] == b"\x89PNG\r\n\x1a\n"
    pos, idat, plte, trns = 8, b"", None, None
    while pos < len(data):
        length, kind = struct.unpack(">I4s", data[pos:pos + 8])
        body = data[pos + 8:pos + 8 + length]
        if kind == b"IHDR":
            width, height, depth, colour = struct.unpack(">IIBB", body[:10])
        elif kind == b"PLTE":
            plte = [tuple(body[i:i + 3]) for i in range(0, len(body), 3)]
        elif kind == b"tRNS":
            trns = list(body)
        elif kind == b"IDAT":
            idat += body
        pos += 12 + length
    channels = {6: 4, 2: 3, 3: 1, 4: 2, 0: 1}[colour]
    assert depth == 8 or channels == 1, "only 8-bit art is read, or packed palette and grey"
    raw = zlib.decompress(idat)
    stride = (width * channels * depth + 7) // 8
    step = max(1, channels * depth // 8)
    rows, prev = [], bytearray(stride)
    i = 0
    for _ in range(height):
        kind = raw[i]
        line = bytearray(raw[i + 1:i + 1 + stride])
        i += 1 + stride
        for x in range(stride):
            a = line[x - step] if x >= step else 0
            b = prev[x]
            c = prev[x - step] if x >= step else 0
            if kind == 1:
                line[x] = (line[x] + a) & 255
            elif kind == 2:
                line[x] = (line[x] + b) & 255
            elif kind == 3:
                line[x] = (line[x] + (a + b) // 2) & 255
            elif kind == 4:
                p = a + b - c
                pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
                line[x] = (line[x] + (a if pa <= pb and pa <= pc else b if pb <= pc else c)) & 255
        rows.append(line)
        prev = line
    if depth < 8:
        # Unpack each row's samples to one byte each, high bits first.
        per = 8 // depth
        mask = (1 << depth) - 1
        rows = [bytearray((line[x // per] >> (8 - depth * (x % per + 1))) & mask for x in range(width)) for line in rows]
        if colour == 0:
            rows = [bytearray(v * 255 // mask for v in line) for line in rows]
    pixels = []
    for line in rows:
        row = []
        for x in range(width):
            px = line[x * channels:(x + 1) * channels]
            if colour == 6:
                row.append(tuple(px))
            elif colour == 2:
                row.append((*px, 255))
            elif colour == 3:
                r, g, b = plte[px[0]]
                row.append((r, g, b, trns[px[0]] if trns and px[0] < len(trns) else 255))
            elif colour == 4:
                row.append((px[0], px[0], px[0], px[1]))
            else:
                row.append((px[0], px[0], px[0], 255))
        pixels.append(row)
    return pixels


def write_png(path, pixels):
    height, width = len(pixels), len(pixels[0])
    raw = b"".join(b"\x00" + bytes(c for px in row for c in px) for row in pixels)

    def chunk(kind, body):
        return struct.pack(">I", len(body)) + kind + body + struct.pack(">I", zlib.crc32(kind + body) & 0xFFFFFFFF)

    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as out:
        out.write(b"\x89PNG\r\n\x1a\n")
        out.write(chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)))
        out.write(chunk(b"IDAT", zlib.compress(raw, 9)))
        out.write(chunk(b"IEND", b""))


def lum(px):
    return (0.299 * px[0] + 0.587 * px[1] + 0.114 * px[2]) / 255


def ramp(stops, t):
    t = max(0.0, min(1.0, t))
    for (t0, c0), (t1, c1) in zip(stops, stops[1:]):
        if t <= t1:
            f = (t - t0) / (t1 - t0) if t1 > t0 else 0
            return tuple(round(a + (b - a) * f) for a, b in zip(c0, c1))
    return stops[-1][1]


CHAR = [(0.0, (18, 16, 15)), (0.5, (42, 38, 35)), (1.0, (78, 72, 66))]
GLOW = [(0.0, (120, 38, 8)), (0.5, (235, 120, 30)), (1.0, (255, 226, 140))]


def recolour(pixels, stops):
    values = [lum(px) for row in pixels for px in row if px[3]]
    low, high = min(values), max(values)
    span = (high - low) or 1
    return [[(*ramp(stops, (lum(px) - low) / span), px[3]) if px[3] else (0, 0, 0, 0) for px in row] for row in pixels]


def main():
    jar = zipfile.ZipFile(find_jar())
    art = lambda path: read_png(jar.read(f"assets/minecraft/textures/{path}.png"))
    stalk, item = art("block/bamboo_stalk"), art("item/bamboo")
    write_png(os.path.join(ASSETS, "block/carbonized_bamboo.png"), recolour(stalk, CHAR))
    write_png(os.path.join(ASSETS, "block/carbonized_bamboo_lit.png"), recolour(stalk, GLOW))
    write_png(os.path.join(ASSETS, "item/carbonized_bamboo.png"), recolour(item, CHAR))

if __name__ == "__main__":
    main()
