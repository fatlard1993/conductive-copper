#!/usr/bin/env python3
"""Generate Conductive Copper's mod menu icon: a lever's signal climbing a
staircase of copper and gold to a lit redstone lamp, the copper bulbs on the
way lit by it.

The mod adds no blocks of its own; it makes vanilla copper (and gold) carry a
redstone signal the way dust does, and upward, which dust cannot. So the icon
is that circuit and nothing else, seen side-on: a lever thrown on the bottom
copper block, and from it a line of copper rising step by step to the lamp at
the top corner, a gold block in the middle of it and two copper bulbs, lit and
showing their powered dot, so the signal is seen all the way along. No dust
anywhere, which is the point. The sky is dusk so the lamp and the bulbs glow.

Every block is its vanilla texture at a whole two icon pixels to a texel, four
blocks to a side; the lever is vanilla's model seen from the side, its handle
tilted toward the line as the game tilts a thrown lever. A dark rim keeps the
silhouette against the sky when the mod menu draws it at 32px.

Pure stdlib PNG reader and writer (zlib + struct) so it runs without Pillow,
the same script generated art approach as the rest of the suite.
Deterministic: re-running produces identical bytes. Source pixels are read
straight out of the vanilla Minecraft jar.

Usage: python3 generate_icon.py [path/to/minecraft.jar]
"""

import glob
import math
import os
import struct
import sys
import zipfile
import zlib

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "src/main/resources/assets/conductive_copper/icon.png")

_JAR = None


def minecraft_version():
    """The version this mod targets, so the icon is cut from the same jar the
    mod is built against rather than whatever happens to be cached."""
    path = os.path.join(HERE, "gradle.properties")
    if not os.path.exists(path):
        return None
    for line in open(path):
        key, sep, value = line.partition("=")
        if sep and key.strip() == "minecraft_version":
            return value.strip()
    return None


def find_jar():
    """Loom caches the remapped Minecraft jars after a build; that is where the
    vanilla art comes from. Override with an argument or $MINECRAFT_JAR."""
    global _JAR
    if _JAR:
        return _JAR
    if len(sys.argv) > 1:
        _JAR = sys.argv[1]
        return _JAR
    if os.environ.get("MINECRAFT_JAR"):
        _JAR = os.environ["MINECRAFT_JAR"]
        return _JAR
    cache = os.path.expanduser("~/.gradle/caches/fabric-loom")
    names = ("minecraft-merged.jar", "minecraft-client.jar")
    found = []
    version = minecraft_version()
    if version:
        for name in names:
            found += glob.glob(os.path.join(cache, version, name))
    if not found:
        for name in names:
            found += glob.glob(os.path.join(cache, "*", name))
    if not found:
        sys.exit("no cached Minecraft jar found: build the mod once, "
                 "or pass a jar path as the first argument")
    _JAR = max(found, key=os.path.getmtime)
    return _JAR


def vanilla(name):
    """Read assets/minecraft/textures/<name> out of the vanilla jar."""
    with zipfile.ZipFile(find_jar()) as jar:
        return decode_png(jar.read("assets/minecraft/textures/" + name))


def decode_png(data):
    """Minimal PNG reader: no interlacing, every colour type and bit depth
    vanilla actually ships. Returns rows of RGBA tuples."""
    pos = 8
    idat = b""
    width = height = depth = ctype = None
    palette = trns = None
    while pos < len(data):
        (length,) = struct.unpack(">I", data[pos:pos + 4])
        tag = data[pos + 4:pos + 8]
        body = data[pos + 8:pos + 8 + length]
        pos += 12 + length
        if tag == b"IHDR":
            width, height, depth, ctype, _, _, interlace = struct.unpack(">IIBBBBB", body)
            assert interlace == 0, "interlaced PNG not supported"
        elif tag == b"PLTE":
            palette = body
        elif tag == b"tRNS":
            trns = body
        elif tag == b"IDAT":
            idat += body
        elif tag == b"IEND":
            break

    channels = {0: 1, 2: 3, 3: 1, 4: 2, 6: 4}[ctype]
    stride = (width * channels * depth + 7) // 8
    step = max(1, (channels * depth) // 8)
    raw = zlib.decompress(idat)
    out = bytearray(stride * height)
    prev = bytearray(stride)
    p = 0
    for y in range(height):
        filt = raw[p]
        p += 1
        line = bytearray(raw[p:p + stride])
        p += stride
        if filt == 1:
            for i in range(step, stride):
                line[i] = (line[i] + line[i - step]) & 0xFF
        elif filt == 2:
            for i in range(stride):
                line[i] = (line[i] + prev[i]) & 0xFF
        elif filt == 3:
            for i in range(stride):
                a = line[i - step] if i >= step else 0
                line[i] = (line[i] + ((a + prev[i]) >> 1)) & 0xFF
        elif filt == 4:
            for i in range(stride):
                a = line[i - step] if i >= step else 0
                b = prev[i]
                c = prev[i - step] if i >= step else 0
                pa, pb, pc = abs(b - c), abs(a - c), abs(a + b - 2 * c)
                pr = a if (pa <= pb and pa <= pc) else (b if pb <= pc else c)
                line[i] = (line[i] + pr) & 0xFF
        out[y * stride:(y + 1) * stride] = line
        prev = line

    pixels = []
    if depth < 8:
        per = 8 // depth
        mask = (1 << depth) - 1
        for y in range(height):
            base = y * stride
            row = []
            for x in range(width):
                i = x * channels
                value = (out[base + i // per] >> (8 - depth * (i % per + 1))) & mask
                if ctype == 3:
                    r, g, b = palette[value * 3:value * 3 + 3]
                    a = trns[value] if trns and value < len(trns) else 255
                    row.append((r, g, b, a))
                else:
                    v = value * 255 // mask
                    row.append((v, v, v, 255))
            pixels.append(row)
        return pixels

    for y in range(height):
        base = y * stride
        row = []
        for x in range(width):
            i = base + x * channels
            if ctype == 6:
                row.append(tuple(out[i:i + 4]))
            elif ctype == 2:
                row.append((out[i], out[i + 1], out[i + 2], 255))
            elif ctype == 4:
                row.append((out[i], out[i], out[i], out[i + 1]))
            elif ctype == 0:
                row.append((out[i], out[i], out[i], 255))
            else:
                r, g, b = palette[out[i] * 3:out[i] * 3 + 3]
                a = trns[out[i]] if trns and out[i] < len(trns) else 255
                row.append((r, g, b, a))
        pixels.append(row)
    return pixels


def write_png(path, pixels):
    """pixels: rows of RGBA tuples."""
    height = len(pixels)
    width = len(pixels[0])
    raw = b"".join(b"\x00" + b"".join(bytes(px) for px in row) for row in pixels)

    def chunk(tag, body):
        c = tag + body
        return struct.pack(">I", len(body)) + c + struct.pack(">I", zlib.crc32(c))

    ihdr = struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)
    png = (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr)
           + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(png)
    print("wrote %s (%dx%d)" % (path, width, height))


SIZE = 128
K = 2  # icon pixels to a texel
SKY = (0x30, 0x3C, 0x66, 0xFF)
RIM = (0x16, 0x17, 0x1C, 0xFF)

# The staircase, (column, row) from the top-left, four blocks to a side.
STAIRS = [
    (0, 3, "copper_block"),             # the lever stands on this one
    (1, 3, "copper_bulb_lit_powered"),
    (1, 2, "copper_block"),
    (2, 2, "gold_block"),
    (2, 1, "copper_bulb_lit_powered"),
    (3, 1, "copper_block"),
    (3, 0, "redstone_lamp_on"),
]
LEVER_ON = (0, 2)  # the cell above the bottom copper block
LEVER_TILT = math.radians(45)  # the thrown handle leans toward the line


def lever_texel(tex, x, y):
    """The lever seen from the side at texel (x, y) of its cell, or None.
    Vanilla's model: a cobblestone base 8 by 3 and a 2 by 10 handle hinged at
    (8, 1), the base in front."""
    if 4 <= x < 12 and 0 <= y < 3:
        return tex["cobblestone"][int(3 - y)][int(x)]
    dx, dy = x - 8, y - 1
    c, s = math.cos(LEVER_TILT), math.sin(LEVER_TILT)
    lx, ly = dx * c - dy * s + 8, dx * s + dy * c + 1
    if 7 <= lx < 9 and 1 <= ly < 11:
        px = tex["lever"][int(17 - ly) if ly > 1 else 15][int(lx)]
        return px if px[3] else None
    return None


def build_icon():
    names = {n for _, _, n in STAIRS} | {"cobblestone", "lever"}
    tex = {n: vanilla("block/%s.png" % n) for n in names}
    cells = {(c, r): n for c, r, n in STAIRS}
    px = [[SKY] * SIZE for _ in range(SIZE)]
    solid = [[False] * SIZE for _ in range(SIZE)]
    for sy in range(SIZE):
        for sx in range(SIZE):
            x, y = sx // K, (SIZE - 1 - sy) // K  # texel, y up from the bottom
            cell = (x // 16, 3 - y // 16)
            colour = None
            if cell in cells:
                colour = tex[cells[cell]][15 - y % 16][x % 16]
            elif cell == LEVER_ON:
                colour = lever_texel(tex, (sx + 0.5) / K % 16, ((SIZE - sy - 0.5) / K) % 16)
            if colour and colour[3]:
                px[sy][sx] = colour
                solid[sy][sx] = True
    out = [row[:] for row in px]
    for y in range(SIZE):
        for x in range(SIZE):
            if not solid[y][x] and any(0 <= y + dy < SIZE and 0 <= x + dx < SIZE and solid[y + dy][x + dx]
                                       for dy, dx in ((-1, 0), (1, 0), (0, -1), (0, 1))):
                out[y][x] = RIM
    return out


if __name__ == "__main__":
    icon = build_icon()
    assert len(icon) == 128 and len(icon[0]) == 128, "mod menu icons are 128x128"
    write_png(OUT, icon)
