#!/usr/bin/env python3
"""Writes the Colony Beacon's models and block state: five sizes, three lights.

The beacon keeps its full-block footprint; what it grows stands on top of it, up to the height of a
second block. Edit the shapes here, never the JSON. ``--check`` fails when a file is out of date.
"""
import json
import sys
from pathlib import Path

ASSETS = Path(__file__).resolve().parent.parent / "common/src/main/resources/assets/nerocolonies"
LIGHTS = ("calm", "help", "alarm")
HULL, TRIM, GOLD, LENS = "#hull", "#trim", "#gold", "#lens"


def box(x0, y0, z0, x1, y1, z1, tex, turn=None):
    """One box. Its faces show the texture at the box's own size, so pixels stay square."""
    def uv(width, height, u=0.0, v=0.0):
        width, height = min(width, 16), min(height, 16)
        return [u if u + width <= 16 else 16 - width, v if v + height <= 16 else 16 - height,
                min(u + width, 16), min(v + height, 16)]
    side_x, side_z, tall = x1 - x0, z1 - z0, y1 - y0
    top = max(0, 16 - (y1 % 16 or 16))
    faces = {
        "north": uv(side_x, tall, x0, top), "south": uv(side_x, tall, x0, top),
        "west": uv(side_z, tall, z0, top), "east": uv(side_z, tall, z0, top),
        "up": uv(side_x, side_z, x0, z0), "down": uv(side_x, side_z, x0, z0),
    }
    out = {"from": [x0, y0, z0], "to": [x1, y1, z1]}
    if turn is not None:
        out["rotation"] = {"origin": [8, (y0 + y1) / 2, 8], "axis": "y", "angle": turn}
    if tex == LENS:
        out["shade"] = False
        out["light_emission"] = 15
    out["faces"] = {name: {"uv": area, "texture": tex} for name, area in faces.items()}
    if y0 == 0:
        out["faces"]["down"]["cullface"] = "down"
    return out


def four(x0, y0, z0, x1, y1, z1, tex):
    """The same box in all four corners."""
    return [box(a, y0, b, a + x1 - x0, y1, b + z1 - z0, tex)
            for a in (x0, 16 - x1) for b in (z0, 16 - z1)]


def sides(depth, low, high, width, tex, out=0.0):
    """The same plate on all four sides, standing ``out`` of the body at ``depth``."""
    a, b = 8 - width / 2, 8 + width / 2
    near, far = depth - out, 16 - depth + out
    return [box(a, low, near, b, high, depth, tex), box(a, low, 16 - depth, b, high, far, tex),
            box(near, low, a, depth, high, b, tex), box(16 - depth, low, a, far, high, b, tex)]


def lamp(low, high, half):
    """A lens of two boxes, one turned, so it looks round."""
    return [box(8 - half, low, 8 - half, 8 + half, high, 8 + half, LENS),
            box(8 - half, low + 0.5, 8 - half, 8 + half, high - 0.5, 8 + half, LENS, 45)]


def stage(n):
    parts = [box(0, 0, 0, 16, 4, 16, HULL), box(1, 4, 1, 15, 5, 15, TRIM)]
    if n == 0:      # Founding: a field unit with one lamp on it
        parts += [box(3, 5, 3, 13, 11, 13, HULL), *sides(3, 6, 10, 6, LENS, 0.25),
                  box(5, 11, 5, 11, 12, 11, TRIM), *lamp(12, 16, 2)]
        return parts
    # From Settled on the body fills its block
    parts += [box(2, 5, 2, 14, 14, 14, HULL), *sides(2, 7, 12, 6, LENS, 0.25),
              *four(1, 5, 1, 4, 14, 4, TRIM), box(1, 14, 1, 15, 16, 15, HULL)]
    if n == 1:
        return parts + [box(5, 16, 5, 11, 17, 11, TRIM), *lamp(17, 22, 2.5)]
    parts += [box(4, 16, 4, 12, 18, 12, TRIM)]
    if n == 2:
        return parts + [box(6, 18, 6, 10, 20, 10, HULL), *lamp(20, 26, 3),
                        box(6, 26, 6, 10, 27, 10, TRIM)]
    # Thriving: a cage around the lamp
    parts += [box(5, 18, 5, 11, 19, 11, HULL), *lamp(19, 26, 3), *four(3, 16, 3, 4, 27, 4, TRIM),
              box(3, 27, 3, 13, 28, 13, HULL), *four(1, 16, 1, 3, 18, 3, TRIM)]
    if n == 3:
        return parts + [box(7, 28, 7, 9, 30, 9, TRIM)]
    # Metropolis: gold on every edge and a second light on the spire
    parts += [*sides(1, 14.5, 15.5, 10, GOLD, 0.25), *four(1, 18, 1, 3, 20, 3, GOLD),
              *sides(3, 27.25, 27.75, 10, GOLD, 0.25), *sides(4, 16.5, 17.5, 6, GOLD, 0.25),
              box(6, 28, 6, 10, 29, 10, GOLD), *lamp(29, 31, 1), box(7.5, 31, 7.5, 8.5, 32, 8.5, GOLD)]
    return parts


def files():
    block = "nerocolonies:block/"
    variants = {}
    for n in range(5):
        for light in LIGHTS:
            name = f"colony_beacon_{n}_{light}"
            variants[f"light={light},stage={n}"] = {"model": block + name}
            yield f"models/block/{name}.json", {
                "parent": f"{block}colony_beacon_{n}",
                "textures": {"lens": f"{block}colony_beacon_glow_{light}"}}
        yield f"models/block/colony_beacon_{n}.json", {
            "parent": "minecraft:block/block",
            "textures": {"particle": block + "colony_beacon", "hull": block + "colony_beacon",
                         "trim": block + "colony_beacon_trim", "gold": block + "colony_beacon_gold",
                         "lens": block + "colony_beacon_glow_calm"},
            "elements": stage(n)}
    yield "blockstates/colony_beacon.json", {"variants": dict(sorted(variants.items()))}
    yield "models/item/colony_beacon.json", {"parent": block + "colony_beacon_0"}
    yield "items/colony_beacon.json", {
        "model": {"type": "minecraft:model", "model": block + "colony_beacon_0"}}


def main():
    check = "--check" in sys.argv[1:]
    stale = []
    for path, data in files():
        target, text = ASSETS / path, json.dumps(data, indent=2) + "\n"
        if not target.is_file() or target.read_text(encoding="utf-8") != text:
            stale.append(path)
            if not check:
                target.write_text(text, encoding="utf-8", newline="\n")
    print(f"{len(stale)} beacon file(s) {'out of date' if check else 'written'}")
    return 1 if check and stale else 0


if __name__ == "__main__":
    sys.exit(main())
