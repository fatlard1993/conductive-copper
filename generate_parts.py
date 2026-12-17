#!/usr/bin/env python3
"""Generate Conductive Copper's prebuilt Minicraft parts: one crafting recipe for each.

Each part is a real miniature, size 5, a one-cell core through white wool, so it can be broken
down and rebuilt on a Minicraft bench like any other. Its recipe costs at least what is inside:
a wool block holds 125 cells and the part has fewer wool cells than that; a copper ingot is a
ninth of a block, about 14 cells, and no part has more than 10 copper cells; the lightning rod,
iron chain, iron bars, coal, mud or clay ball each covers the one to five cells of it inside.
Breaking a part down gives back its cells and nothing more, so a recipe can never be a way to
make material.

Each recipe loads only with Minicraft. Deterministic: re-running writes identical files.

Usage: python3 generate_parts.py
"""

import json
import os

HERE = os.path.dirname(os.path.abspath(__file__))
RECIPES = os.path.join(HERE, "src/main/resources/data/conductive_copper/recipe")
N, MID = 5, 2

WOOL = "minecraft:white_wool"
COPPER = "minecraft:copper_block"
STEP = {"west": (-1, 0, 0), "east": (1, 0, 0), "north": (0, 0, -1), "south": (0, 0, 1), "down": (0, -1, 0), "up": (0, 1, 0)}


def state(name, **properties):
    return (name, tuple(sorted(properties.items())))


def build(cores, middle=None):
    """Wool everywhere; each core a run of cells; an optional cell replacing the core's middle."""
    palette = [state(WOOL)]
    cells = [1] * (N * N * N)

    def put(x, y, z, block):
        if block not in palette:
            palette.append(block)
        cells[(y * N + z) * N + x] = palette.index(block) + 1

    for block, run in cores:
        for x, y, z in run:
            put(x, y, z, block)
    if middle is not None:
        put(MID, MID, MID, middle)
    return palette, cells


def arms(*faces):
    """A core from the middle out to each of these faces."""
    run = []
    for face in faces:
        dx, dy, dz = STEP[face]
        for step in range(N):
            x, y, z = MID + dx * step, MID + dy * step, MID + dz * step
            if not (0 <= x < N and 0 <= y < N and 0 <= z < N):
                break
            if (x, y, z) not in run:
                run.append((x, y, z))
    return run


def snbt(palette, cells):
    def entry(block):
        # A block state as the game writes one: its id alone, or with its properties, by name.
        name, properties = block
        if not properties:
            return '"%s"' % name
        return '{id:"%s",properties:{%s}}' % (name, ",".join('%s:"%s"' % kv for kv in properties))
    return "{miniature:{n:%d,palette:[%s],cells:[B;%s]}}" % (
        N, ",".join(entry(b) for b in palette), ",".join("%db" % c for c in cells))


def result(name, palette, cells):
    return {
        "id": "minicraft-justfatlard:miniature",
        "components": {
            "minecraft:custom_data": snbt(palette, cells),
            "minecraft:item_name": name,
        },
    }


CONDITION = [{"condition": "fabric:all_mods_loaded", "values": ["minicraft-justfatlard"]}]


def shaped(pattern, key, out):
    return {"fabric:load_conditions": CONDITION, "type": "minecraft:crafting_shaped", "category": "redstone",
            "group": "conductive_copper_parts", "pattern": pattern, "key": key, "result": out}


def shapeless(ingredients, out):
    return {"fabric:load_conditions": CONDITION, "type": "minecraft:crafting_shapeless", "category": "redstone",
            "group": "conductive_copper_parts", "ingredients": ingredients, "result": out}


WIRE_KEY = {"C": "minecraft:copper_ingot", "W": "#minecraft:wool"}
copper = state(COPPER)

PARTS = {
    # Wire shapes: the ingots laid out the way the core runs from the wool.
    "insulated_wire": shaped(["CWC"], WIRE_KEY, result("Insulated Wire", *build([(copper, arms("west", "east"))]))),
    "insulated_elbow": shaped(["CW", " C"], WIRE_KEY, result("Insulated Elbow", *build([(copper, arms("west", "north"))]))),
    "insulated_riser": shaped(["CW", "C "], WIRE_KEY, result("Insulated Riser", *build([(copper, arms("west", "up"))]))),
    "insulated_tee": shaped(["CWC", " C "], WIRE_KEY, result("Insulated Tee", *build([(copper, arms("west", "east", "north"))]))),
    "insulated_cross": shaped([" C ", "CWC", " C "], WIRE_KEY,
        result("Insulated Cross", *build([(copper, arms("west", "east", "north", "south"))]))),
    "insulated_crossover": shaped(["CW", "WC"], WIRE_KEY, result("Insulated Crossover", *build([
        (copper, [(x, 1, MID) for x in range(N)]),
        (copper, [(MID, 3, z) for z in range(N)]),
    ]))),
    # One cell in a copper core makes the part.
    "diode": shapeless(["#minecraft:wool", "minecraft:copper_ingot", "#minecraft:lightning_rods"],
        result("Diode", *build([(copper, arms("west", "east"))],
            middle=state("minecraft:lightning_rod", facing="east", powered="false", waterlogged="false")))),
    "fuse": shapeless(["#minecraft:wool", "minecraft:copper_ingot", "minecraft:iron_chain"],
        result("Fuse", *build([(copper, arms("west", "east"))],
            middle=state("minecraft:iron_chain", axis="x", waterlogged="false")))),
}

# Resistors: a straight core of a material that loses a set amount, five cells costing a block's worth.
for value, material, ingredient in [
    (2, state("minecraft:coal_block"), ["minecraft:coal", "minecraft:charcoal"]),
    (3, state("minecraft:iron_bars", east="true", west="true", north="false", south="false", waterlogged="false"), "minecraft:iron_bars"),
    (5, state("minecraft:mud"), "minecraft:mud"),
    (6, state("minecraft:clay"), "minecraft:clay_ball"),
]:
    PARTS["resistor_%d" % value] = shapeless(["#minecraft:wool", ingredient],
        result("Resistor, %d" % value, *build([(material, arms("west", "east"))])))


def main():
    os.makedirs(RECIPES, exist_ok=True)
    for name, recipe in PARTS.items():
        with open(os.path.join(RECIPES, "part_%s.json" % name), "w") as out:
            out.write(json.dumps(recipe, indent=2) + "\n")


if __name__ == "__main__":
    main()
