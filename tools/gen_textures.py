#!/usr/bin/env python3
"""Generate NeroColonies' placeholder block, item and entity textures.

Run it directly or through the Gradle `genAssets` task:

    python tools/gen_textures.py                # write missing textures
    python tools/gen_textures.py --multiloader  # same (flag kept for the shared gradle task)
    python tools/gen_textures.py --force        # rewrite every generated texture
    python tools/gen_textures.py --list         # print what would be written, write nothing

ADDITIVE-ONLY: a texture that already exists on disk is never overwritten, so hand-drawn
replacements survive every rerun and this script only fills gaps. `--force` replaces the whole
generated set in one shot.

PNGs are encoded here with `zlib` + `struct` (ported from NeroCreatures' generator). Block
textures then go through `neroland_style.save_block`, which finishes their shading and marks them;
only that step needs Pillow, and it is loaded only when a block texture is written, so `genAssets`
stays green without Pillow while every texture is present. The painting recipes are ported from NeroTech's 32x generator
and scaled back to 16x: noise-filled hull plate, 1px bevel, corner rivets, a recessed face panel
and an accent glyph or lens per machine family.

Palette contract — the art matches the GUI palette in `client/screen/NeroColoniesScreen.java` and
its subclasses, so a block and its screen read as the same machine:

    hull            0x141C26 panel / 0x2A3A4D edge   (dark blue-grey plate)
    colony cyan     0x4FB3D9  beacon, outpost
    oxygen cyan     0x6FD3E8  oxygen generator
    work green      0x8FD96F  job stations (family LED strip)
    depot amber     0xD9A64F  colony depot, storage crate, refinery glyph
    research violet 0x9F7FE0  research station, fabricator glyph
    habitat panels  lighter grey-blue plate, tiered brighter per housing tier

Sizes: blocks and items are 16x16 RGBA; the colonist entity sheet is 64x64 and is painted against
the real UV map of `client/renderer/ColonistModel.java` (vanilla biped offsets plus a 6x8x3 suit
pack at texOffs(0, 32)), not as an abstract field. The trade cart sheet is 128x128 and follows the
cube list of `client/renderer/TradeCartModel.java`; change the two together.

Nothing is written into `textures/gui/` — every NeroColonies screen paints procedurally and
references no GUI sheet.

Coverage is checked at the end of every run: the script scans the mod's own model and item
definition JSONs for `nerocolonies:block/...` / `nerocolonies:item/...` references and the
entity renderers for their sheets, then reports referenced vs painted and flags both
directions of mismatch (a reference with no painter, a painter no model asks for, a stray PNG).
"""

from __future__ import annotations

import argparse
import hashlib
import io
import json
import os
import random
import re
import struct
import sys
import zlib

SIZE = 16
ENTITY_SIZE = 64

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
_RESOURCES = os.path.join(REPO_ROOT, "common", "src", "main", "resources")
_ASSETS = os.path.join(_RESOURCES, "assets", "nerocolonies")
_TEXTURES = os.path.join(_ASSETS, "textures")
BLOCK_DIR = os.path.join(_TEXTURES, "block")
ITEM_DIR = os.path.join(_TEXTURES, "item")
ENTITY_DIR = os.path.join(_TEXTURES, "entity")
RENDERERS_JAVA = [os.path.join(
    REPO_ROOT, "common", "src", "main", "java", "za", "co", "neroland", "nerocolonies",
    "client", "renderer", name) for name in ("ColonistRenderer.java", "TradeCartRenderer.java",
                                                "MachineTagRenderer.java", "TramRenderer.java", "MineLiftRenderer.java",
                                                "OreCartRenderer.java", "TourMarkerRenderer.java")]

DIRS = {"block": BLOCK_DIR, "item": ITEM_DIR, "entity": ENTITY_DIR}

# Coverage ledger: every save() records its name, so check_coverage() can compare what the
# painters own against what the models actually reference.
PAINTED = {"block": set(), "item": set(), "entity": set()}

Colour = tuple  # (r, g, b, a)

CLEAR: Colour = (0, 0, 0, 0)

# ---- hull palette (GUI panel 0x141C26 / edge 0x2A3A4D, spread into a noise ramp) ----
H_DARK: Colour = (14, 20, 28, 255)
HULL = [(26, 36, 50, 255), (31, 43, 58, 255), (22, 31, 43, 255), (37, 50, 67, 255)]
H_MID: Colour = (52, 70, 92, 255)
H_LIGHT: Colour = (98, 126, 158, 255)
INK: Colour = (5, 8, 13, 255)          # GUI INK — outlines
TROUGH: Colour = (11, 17, 25, 255)     # GUI TROUGH — recessed panel fill

# ---- habitat palette: the same plate, lit and painted for people rather than machines ----
HAB = [(74, 89, 105, 255), (83, 99, 116, 255), (66, 80, 95, 255), (93, 110, 128, 255)]
HAB_DARK: Colour = (38, 47, 58, 255)
HAB_LIGHT: Colour = (162, 180, 198, 255)

# ---- accents, straight off the screens ----
CYAN: Colour = (79, 179, 217, 255)      # 0xFF4FB3D9 colony cyan
OXY: Colour = (111, 211, 232, 255)      # 0xFF6FD3E8 oxygen cyan
GREEN: Colour = (143, 217, 111, 255)    # 0xFF8FD96F work green
AMBER: Colour = (217, 166, 79, 255)     # 0xFFD9A64F depot amber
VIOLET: Colour = (159, 127, 224, 255)   # 0xFF9F7FE0 research violet
GLASS: Colour = (126, 196, 224, 255)    # habitat window glass


def _mix(a: Colour, b: Colour, t: float) -> Colour:
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3)) + (255,)


def _lighten(colour: Colour, amount: int) -> Colour:
    r, g, b, a = colour
    return (min(255, r + amount), min(255, g + amount), min(255, b + amount), a)


def deep(accent: Colour) -> Colour:
    """The unlit socket shade of an accent — dark enough to read as 'off'."""
    return _mix(accent, H_DARK, 0.74)


def glow(accent: Colour) -> Colour:
    """The hot core of an accent."""
    return _lighten(accent, 62)


def rng_for(name: str) -> random.Random:
    """Deterministic per-name seed — stable across runs and machines."""
    return random.Random(int(hashlib.md5(name.encode()).hexdigest(), 16) & 0xFFFFFFFF)


class Canvas:
    """A tiny RGBA raster with just enough primitives for pixel motifs."""

    def __init__(self, size: int = SIZE, height: int = 0) -> None:
        self.size = size
        self.height = height or size
        self.px = [[CLEAR for _ in range(size)] for _ in range(self.height)]

    # --- primitives ---

    def set(self, x: int, y: int, colour: Colour) -> None:
        if 0 <= x < self.size and 0 <= y < self.height:
            self.px[y][x] = colour

    def get(self, x: int, y: int) -> Colour:
        return self.px[y][x]

    def rect(self, x0: int, y0: int, x1: int, y1: int, colour: Colour) -> None:
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                self.set(x, y, colour)

    def outline(self, x0: int, y0: int, x1: int, y1: int, colour: Colour) -> None:
        for x in range(x0, x1 + 1):
            self.set(x, y0, colour)
            self.set(x, y1, colour)
        for y in range(y0, y1 + 1):
            self.set(x0, y, colour)
            self.set(x1, y, colour)

    def disc(self, cx: float, cy: float, radius: float, colour: Colour) -> None:
        for y in range(self.size):
            for x in range(self.size):
                if (x - cx) ** 2 + (y - cy) ** 2 <= radius * radius:
                    self.set(x, y, colour)

    def diamond(self, cx: float, cy: float, radius: float, colour: Colour) -> None:
        for y in range(self.size):
            for x in range(self.size):
                if abs(x - cx) + abs(y - cy) <= radius:
                    self.set(x, y, colour)

    def speckle(self, rng: random.Random, count: int, colour: Colour, region) -> None:
        x0, y0, x1, y1 = region
        for _ in range(count):
            self.set(rng.randint(x0, x1), rng.randint(y0, y1), colour)

    # --- machine recipes (NeroTech's, at 16x) ---

    def noise_fill(self, palette, rng: random.Random, region=None) -> None:
        x0, y0, x1, y1 = region or (0, 0, self.size - 1, self.size - 1)
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                self.set(x, y, rng.choice(palette))

    def bevel(self, light: Colour, dark: Colour) -> None:
        """1px bevel: highlight top/left, shadow bottom/right."""
        n = self.size
        for i in range(n):
            self.set(i, 0, light)
            self.set(0, i, light)
            self.set(i, n - 1, dark)
            self.set(n - 1, i, dark)
        self.set(n - 1, 0, _mix(light, dark, 0.5))
        self.set(0, n - 1, _mix(light, dark, 0.5))

    def rivets(self, light: Colour, dark: Colour,
               pts=((2, 2), (13, 2), (2, 13), (13, 13))) -> None:
        for (rx, ry) in pts:
            self.set(rx, ry, light)
            self.set(rx, ry + 1, dark)

    def recess(self, x0: int, y0: int, x1: int, y1: int,
               fill: Colour = TROUGH, lip: Colour = H_MID) -> None:
        """Sunken panel: fill, inner shadow top/left, catch-light on the lower lip."""
        self.rect(x0, y0, x1, y1, fill)
        for x in range(x0, x1 + 1):
            self.set(x, y0, INK)
        for y in range(y0, y1 + 1):
            self.set(x0, y, INK)
        for x in range(x0 + 1, x1 + 1):
            self.set(x, y1, lip)
        for y in range(y0 + 1, y1 + 1):
            self.set(x1, y, lip)

    def led(self, x: int, y: int, accent: Colour, core: Colour = None) -> None:
        """2x2 dark socket with a single emissive pixel."""
        self.rect(x, y, x + 1, y + 1, deep(accent))
        self.set(x, y, accent)
        if core:
            self.set(x, y, core)

    # --- encoding ---

    def to_png(self) -> bytes:
        raw = bytearray()
        for row in self.px:
            raw.append(0)  # filter type 0 (None)
            for (r, g, b, a) in row:
                raw += bytes((r, g, b, a))

        def chunk(tag: bytes, data: bytes) -> bytes:
            return (struct.pack(">I", len(data)) + tag + data
                    + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF))

        header = struct.pack(">2I5B", self.size, self.height, 8, 6, 0, 0, 0)
        return (b"\x89PNG\r\n\x1a\n"
                + chunk(b"IHDR", header)
                + chunk(b"IDAT", zlib.compress(bytes(raw), 9))
                + chunk(b"IEND", b""))


# --- shared bases ---------------------------------------------------------


def hull_base(name: str) -> Canvas:
    """The shared machine-face recipe: hull noise + 1px bevel + corner rivets."""
    c = Canvas(SIZE)
    c.noise_fill(HULL, rng_for(name))
    c.bevel(H_MID, H_DARK)
    c.rivets(H_LIGHT, H_DARK)
    return c


def habitat_base(name: str, tier: int) -> Canvas:
    """Habitat plate: lighter than machine hull, and one shade brighter per tier."""
    lift = (tier - 1) * 10
    palette = [_lighten(col, lift) for col in HAB]
    c = Canvas(SIZE)
    c.noise_fill(palette, rng_for(name))
    c.bevel(_lighten(HAB_LIGHT, lift), HAB_DARK)
    c.rivets(_lighten(HAB_LIGHT, lift), HAB_DARK)
    return c


def _job_strip(c: Canvas) -> None:
    """The work-green status strip every job station carries along its lower edge."""
    c.rect(3, 13, 12, 13, deep(GREEN))
    for x in (4, 6, 8, 10):
        c.set(x, 13, GREEN)
    c.set(6, 13, glow(GREEN))


# --- block painters -------------------------------------------------------


def gen_colony_beacon() -> Canvas:
    """The colony's heart: dark hull plate; its lights are parts of the model (gen_beacon_models.py)."""
    c = hull_base("colony_beacon")
    c.rect(1, 8, 14, 8, H_DARK)
    c.rect(1, 9, 14, 9, H_MID)
    return c


def gen_colony_beacon_trim() -> Canvas:
    """Brushed light metal for the posts, rings and the cage."""
    c = Canvas(SIZE)
    c.noise_fill([H_MID, _mix(H_MID, H_LIGHT, 0.35), H_LIGHT], rng_for("colony_beacon_trim"))
    for y in range(3, SIZE, 4):
        c.rect(0, y, 15, y, H_MID)
    return c


def gen_colony_beacon_gold() -> Canvas:
    """The gold a Metropolis puts on its beacon."""
    c = Canvas(SIZE)
    c.noise_fill([(206, 160, 62, 255), (222, 178, 78, 255), (238, 198, 98, 255)], rng_for("colony_beacon_gold"))
    return c


def _beacon_light(colour) -> Canvas:
    """A lens: bright in the middle, with fine lines across it like a lighthouse's glass."""
    c = Canvas(SIZE)
    c.rect(0, 0, 15, 15, colour)
    for y in range(0, SIZE, 3):
        c.rect(0, y, 15, y, glow(colour))
    return c


def gen_colony_beacon_glow_calm() -> Canvas:
    return _beacon_light(CYAN)


def gen_colony_beacon_glow_help() -> Canvas:
    return _beacon_light((255, 176, 48, 255))


def gen_colony_beacon_glow_alarm() -> Canvas:
    return _beacon_light((240, 58, 48, 255))


def gen_outpost_beacon() -> Canvas:
    """The outpost: the beacon's smaller sibling — one lens, a mast, no crown."""
    c = hull_base("outpost_beacon")
    c.recess(3, 5, 12, 12)
    c.disc(7.5, 8.5, 3.0, deep(CYAN))
    c.disc(7.5, 8.5, 2.0, _mix(CYAN, H_DARK, 0.25))
    c.rect(7, 8, 8, 9, CYAN)
    c.set(7, 8, glow(CYAN))
    c.rect(7, 2, 8, 4, H_MID)                        # mast
    c.rect(5, 2, 10, 2, H_LIGHT)                     # cross-arm
    c.set(5, 3, CYAN)
    c.set(10, 3, CYAN)
    return c


def gen_oxygen_generator() -> Canvas:
    """Louvred intake with the gas glow behind it, and a three-segment pressure tick."""
    c = hull_base("oxygen_generator")
    c.recess(2, 4, 13, 12)
    for y in (5, 7, 9, 11):
        c.rect(3, y, 12, y, deep(OXY))
        c.rect(3, y + 1, 12, y + 1, H_DARK)
    for y in (5, 7, 9, 11):
        c.rect(6, y, 9, y, OXY)
    c.set(7, 7, glow(OXY))
    c.set(8, 9, glow(OXY))
    for x in (3, 5, 7):                      # pressure tick along the top rail
        c.set(x, 2, OXY)
    return c


def gen_colony_depot() -> Canvas:
    """A shared locker: banded crate face, amber handle band, corner brackets."""
    c = hull_base("colony_depot")
    c.recess(2, 2, 13, 13)
    c.rect(3, 3, 12, 12, _mix(HULL[3], AMBER, 0.12))
    for x in (3, 12):                        # vertical crate ribs
        c.rect(x, 3, x, 12, H_DARK)
    c.rect(3, 7, 12, 8, deep(AMBER))
    c.rect(5, 7, 10, 7, AMBER)
    c.rect(6, 8, 9, 8, glow(AMBER))
    for (bx, by) in ((4, 4), (11, 4), (4, 11), (11, 11)):
        c.set(bx, by, AMBER)
        c.set(bx, by + 1 if by < 8 else by - 1, deep(AMBER))
    return c


CRATE_BRACKET: Colour = _mix(H_MID, H_LIGHT, 0.45)   # storage crate corner iron


def gen_storage_crate_side() -> Canvas:
    """A reinforced supply crate wall: lid with two latches and a stock light, bracketed amber body, stencilled mark."""
    c = Canvas(SIZE)
    c.noise_fill(HULL, rng_for("storage_crate_side"))
    c.bevel(H_MID, H_DARK)
    body = _mix(HULL[3], AMBER, 0.12)
    c.rect(1, 1, 14, 3, H_MID)                       # lid band
    c.rect(1, 1, 14, 1, H_LIGHT)
    c.rect(1, 3, 14, 3, _mix(H_MID, H_DARK, 0.45))
    c.rect(0, 4, 15, 4, INK)                         # lid seam
    c.recess(2, 6, 13, 13, fill=body)                # cargo panel
    for y in (8, 12):                                # pressed slats
        c.rect(3, y, 12, y, _mix(body, H_DARK, 0.55))
    for (bx, by, dx, dy) in ((1, 5, 1, 1), (14, 5, -1, 1), (1, 14, 1, -1), (14, 14, -1, -1)):
        c.rect(min(bx, bx + 2 * dx), by, max(bx, bx + 2 * dx), by, CRATE_BRACKET)   # corner brackets
        c.rect(bx, min(by, by + 2 * dy), bx, max(by, by + 2 * dy), CRATE_BRACKET)
        c.set(bx, by, H_LIGHT)         # bracket bolt
    for lx in (3, 11):                               # latches straddling the seam
        c.rect(lx, 2, lx + 1, 5, H_LIGHT)
        c.rect(lx, 3, lx + 1, 4, AMBER)
        c.set(lx + 1, 4, deep(AMBER))
        c.set(lx, 3, glow(AMBER))
        c.rect(lx, 6, lx + 1, 6, INK)
    c.rect(7, 2, 8, 2, deep(CYAN))                   # stock status light on the lid
    c.set(7, 2, glow(CYAN))
    c.set(8, 2, CYAN)
    c.rect(5, 9, 10, 11, deep(AMBER))                # stencilled colony mark: a crate glyph
    c.outline(6, 9, 9, 11, AMBER)
    c.rect(7, 9, 8, 9, glow(AMBER))
    c.rect(6, 11, 9, 11, _mix(AMBER, H_DARK, 0.3))
    return c


def gen_storage_crate_top() -> Canvas:
    """The lid: bracketed plate, cross straps, an amber grab handle in the centre."""
    c = Canvas(SIZE)
    c.noise_fill(HULL, rng_for("storage_crate_top"))
    c.bevel(H_MID, H_DARK)
    c.recess(2, 2, 13, 13, fill=_mix(HULL[3], AMBER, 0.12))
    c.rect(7, 3, 8, 12, H_MID)                       # cross straps
    c.rect(3, 7, 12, 8, H_MID)
    c.rect(7, 3, 7, 12, H_LIGHT)
    c.rect(3, 7, 12, 7, H_LIGHT)
    c.rect(5, 5, 10, 10, H_DARK)                     # handle plate
    c.rect(6, 6, 9, 9, deep(AMBER))
    c.rect(6, 7, 9, 8, AMBER)
    c.rect(7, 7, 8, 7, glow(AMBER))
    for (bx, by, dx, dy) in ((1, 1, 1, 1), (14, 1, -1, 1), (1, 14, 1, -1), (14, 14, -1, -1)):
        c.rect(min(bx, bx + 2 * dx), by, max(bx, bx + 2 * dx), by, CRATE_BRACKET)   # corner brackets
        c.rect(bx, min(by, by + 2 * dy), bx, max(by, by + 2 * dy), CRATE_BRACKET)
        c.set(bx, by, H_LIGHT)
    return c


def gen_storage_crate_bottom() -> Canvas:
    """The underside: bare plate on two skid rails, no accent."""
    c = Canvas(SIZE)
    c.noise_fill(HULL, rng_for("storage_crate_bottom"))
    c.bevel(H_DARK, INK)
    for y in (3, 10):                                # skid rails
        c.rect(1, y, 14, y + 2, H_DARK)
        c.rect(1, y, 14, y, H_MID)
        c.rect(1, y + 2, 14, y + 2, INK)
        c.set(2, y + 1, H_LIGHT)
        c.set(13, y + 1, H_LIGHT)
    return c


def gen_needs_board() -> Canvas:
    """A notice board: pale pinned slips on a framed panel, green tick strip along the foot."""
    c = hull_base("needs_board")
    c.recess(2, 2, 13, 12)
    c.rect(3, 3, 12, 11, _mix(HULL[3], AMBER, 0.18))
    for (x0, y0, x1, y1) in ((4, 4, 7, 6), (9, 4, 11, 7), (4, 8, 6, 10), (8, 9, 11, 10)):
        c.rect(x0, y0, x1, y1, HAB_LIGHT)
        c.set(x0, y0, AMBER)                 # the pin
    c.rect(3, 13, 12, 13, deep(GREEN))
    for x in (4, 7, 10):
        c.set(x, 13, GREEN)
    return c


# ---- shop wood: the warm boards of the Order Board and the Pickup Counter ----
SHOP_WOOD = [(138, 100, 62, 255), (148, 108, 68, 255), (130, 93, 57, 255), (142, 104, 65, 255)]
SHOP_SEAM: Colour = (84, 57, 34, 255)
SHOP_LIGHT: Colour = (182, 140, 92, 255)
PAPER: Colour = (226, 219, 198, 255)
PAPER_SHADE: Colour = (186, 176, 152, 255)


def shop_boards(name: str, seams, upright: bool = False) -> Canvas:
    """Planks with a few grain streaks; the seams are rows, or columns when the boards stand upright."""
    c = Canvas(SIZE)
    rng = rng_for(name)
    starts = [0] + [s + 1 for s in seams]
    ends = list(seams) + [SIZE]
    for start, end in zip(starts, ends):
        shade = rng.choice(SHOP_WOOD)
        for a in range(start, end):
            run = 0
            tone = shade
            for b in range(SIZE):
                if run == 0:
                    run = rng.randint(3, 7)
                    tone = _mix(shade, rng.choice(SHOP_WOOD), 0.8)
                run -= 1
                c.set(a if upright else b, b if upright else a, tone)
    for s in seams:
        for b in range(SIZE):
            c.set(s if upright else b, b if upright else s, SHOP_SEAM)
    return c


def gen_order_board_front() -> Canvas:
    """A board of pinned order slips under a lit header; rows 13 to 15 are never seen."""
    c = shop_boards("order_board_front", (6, 10))
    c.outline(0, 0, 15, 12, H_MID)                   # steel frame
    c.rect(0, 0, 15, 2, HULL[0])                     # header
    c.rect(0, 0, 15, 0, H_LIGHT)
    for x in (2, 3, 5, 6, 7, 9, 10, 12, 13):
        c.set(x, 1, CYAN)
    c.rect(0, 3, 15, 3, INK)
    slips = ((2, 4, 5, 8, AMBER), (7, 4, 9, 7, GREEN), (11, 5, 13, 9, CYAN), (6, 9, 9, 11, AMBER))
    for (x0, y0, x1, y1, pin) in slips:
        c.rect(x0, y0, x1, y1, PAPER)
        c.rect(x0, y1, x1, y1, PAPER_SHADE)
        c.set(x0 + (x1 - x0) // 2, y0, pin)
        for y in range(y0 + 1, y1):
            c.rect(x0 + 1, y, x1 - (y - y0) % 2, y, _mix(PAPER_SHADE, INK, 0.45 if (y - y0) % 2 else 0.1))
    c.rect(2, 10, 4, 11, PAPER_SHADE)
    c.set(3, 10, VIOLET)
    return c


def gen_order_board_back() -> Canvas:
    """The back of the board: three planks held by two steel straps."""
    c = shop_boards("order_board_back", (4, 8))
    c.outline(0, 0, 15, 12, H_MID)
    for x in (3, 11):
        c.rect(x, 1, x + 1, 11, H_MID)
        c.rect(x, 1, x, 11, H_LIGHT)
        for y in (2, 6, 10):
            c.set(x + 1, y, INK)
    return c


def gen_order_board_post() -> Canvas:
    """Brushed steel for the posts, the feet and the little roof."""
    c = Canvas(SIZE)
    rng = rng_for("order_board_post")
    for x in range(SIZE):
        tone = _mix(H_MID, HULL[3], rng.choice((0.0, 0.25, 0.5)))
        for y in range(SIZE):
            c.set(x, y, tone)
    for x in range(0, SIZE, 4):
        c.rect(x, 0, x, 15, _mix(H_MID, H_LIGHT, 0.45))
    c.rect(0, 0, 15, 0, H_LIGHT)
    c.rect(0, 15, 15, 15, H_DARK)
    return c


def gen_pickup_counter_top() -> Canvas:
    """The worktop: planks in a steel rim with an amber line around the place the goods stand."""
    c = shop_boards("pickup_counter_top", (4, 8, 12))
    c.outline(0, 0, 15, 15, H_MID)
    c.rect(0, 0, 15, 0, H_LIGHT)
    line = _mix(AMBER, SHOP_WOOD[0], 0.25)
    for (x0, y0, x1, y1) in ((2, 2, 4, 2), (11, 2, 13, 2), (2, 13, 4, 13), (11, 13, 13, 13),
                             (2, 2, 2, 4), (13, 2, 13, 4), (2, 11, 2, 13), (13, 11, 13, 13)):
        c.rect(x0, y0, x1, y1, line)
    return c


def gen_pickup_counter_front() -> Canvas:
    """The customer's side: upright boards and a lit sign with a box and an arrow down to it. Rows 0 and 1 are the top."""
    c = shop_boards("pickup_counter_front", (4, 11), upright=True)
    c.rect(0, 2, 15, 2, H_LIGHT)
    c.rect(0, 3, 15, 3, H_MID)
    c.rect(0, 14, 15, 15, HULL[1])                   # kick plate
    c.rect(0, 14, 15, 14, H_MID)
    c.recess(3, 5, 12, 12, fill=HULL[0])             # sign
    c.rect(7, 6, 8, 7, CYAN)                         # arrow
    c.rect(6, 8, 9, 8, CYAN)
    c.set(7, 6, glow(CYAN))
    c.rect(7, 9, 8, 9, CYAN)
    c.rect(4, 8, 4, 11, AMBER)                       # open box
    c.rect(11, 8, 11, 11, AMBER)
    c.rect(4, 11, 11, 11, AMBER)
    c.rect(5, 10, 10, 10, deep(AMBER))
    return c


def gen_pickup_counter_side() -> Canvas:
    """A side of the counter: upright boards between two steel corners."""
    c = shop_boards("pickup_counter_side", (5, 10), upright=True)
    c.rect(0, 2, 15, 2, H_LIGHT)
    c.rect(0, 3, 15, 3, H_MID)
    for x in (0, 15):
        c.rect(x, 3, x, 15, H_MID)
    c.rect(0, 14, 15, 15, HULL[1])
    c.rect(0, 14, 15, 14, H_MID)
    return c


def gen_pickup_counter_back() -> Canvas:
    """The Nerans' side: two open shelves with parcels on them."""
    c = shop_boards("pickup_counter_back", (5, 10), upright=True)
    c.rect(0, 2, 15, 2, H_LIGHT)
    c.rect(0, 3, 15, 3, H_MID)
    c.rect(2, 5, 13, 13, TROUGH)
    c.rect(2, 5, 13, 5, INK)
    c.rect(2, 9, 13, 9, SHOP_LIGHT)
    for (x0, y0, x1, y1, tape) in ((3, 6, 5, 8, CYAN), (7, 7, 11, 8, AMBER), (4, 11, 8, 13, GREEN), (10, 10, 12, 13, AMBER)):
        c.rect(x0, y0, x1, y1, CANVAS_CLOTH[1])
        c.rect(x0, y1, x1, y1, CANVAS_SHADE)
        c.rect((x0 + x1) // 2, y0, (x0 + x1) // 2, y1, tape)
    c.rect(0, 14, 15, 15, HULL[1])
    c.rect(0, 14, 15, 14, H_MID)
    return c


# ---- tram track and tram stop ----
SETT = [(104, 106, 112, 255), (112, 114, 120, 255), (96, 98, 105, 255), (118, 119, 124, 255)]
SETT_SEAM: Colour = (66, 69, 76, 255)
RAIL_TOP: Colour = (196, 204, 214, 255)
RAIL_SIDE: Colour = (118, 126, 138, 255)
GROOVE: Colour = (34, 37, 43, 255)


def _setts(name: str) -> Canvas:
    """Street paving: short stones in staggered rows, each lit from above."""
    c = Canvas(SIZE)
    rng = rng_for(name)
    for row in range(4):
        y0 = row * 4
        offset = 0 if row % 2 else 2
        for col in range(-1, 5):
            x0 = col * 4 + offset
            shade = rng.choice(SETT)
            for y in range(y0, y0 + 3):
                for x in range(x0, x0 + 3):
                    if 0 <= x < SIZE:
                        tone = _lighten(shade, 10) if y == y0 else shade
                        c.set(x, y, _mix(tone, rng.choice(SETT), 0.3))
            if 0 <= x0 + 3 < SIZE:
                c.rect(x0 + 3, y0, x0 + 3, y0 + 2, SETT_SEAM)
        c.rect(0, y0 + 3, 15, y0 + 3, SETT_SEAM)
    return c


def gen_tram_track() -> Canvas:
    """Paving with two grooved steel rails running north to south."""
    c = _setts("tram_track")
    for outer, inner, groove in ((2, 3, 4), (13, 12, 11)):
        c.rect(outer, 0, outer, 15, RAIL_SIDE)
        c.rect(inner, 0, inner, 15, RAIL_TOP)
        c.rect(groove, 0, groove, 15, GROOVE)
        c.rect(outer - 1 if outer < 8 else outer + 1, 0, outer - 1 if outer < 8 else outer + 1, 15, SETT_SEAM)
    for y in (3, 11):                                # a tie bar between the rails
        c.rect(5, y, 10, y, _mix(RAIL_SIDE, SETT_SEAM, 0.45))
    return c


def gen_tram_track_curve() -> Canvas:
    """The same rails round a corner, from the south side to the east side."""
    c = _setts("tram_track_curve")
    for y in range(SIZE):
        for x in range(SIZE):
            r = ((15.5 - x) ** 2 + (15.5 - y) ** 2) ** 0.5
            for radius, flip in ((13.0, 1), (3.0, -1)):
                off = (r - radius) * flip
                if 0.0 <= off < 1.0:
                    c.set(x, y, RAIL_SIDE)
                elif -1.0 <= off < 0.0:
                    c.set(x, y, RAIL_TOP)
                elif -2.0 <= off < -1.0:
                    c.set(x, y, GROOVE)
    return c


def gen_tram_track_side() -> Canvas:
    """The bed under the track: a course of setts over dressed stone."""
    c = Canvas(SIZE)
    rng = rng_for("tram_track_side")
    c.noise_fill(SETT, rng)
    for y in (3, 9, 15):
        c.rect(0, y, 15, y, SETT_SEAM)
    c.rect(0, 0, 15, 0, _lighten(SETT[3], 16))
    for x in (3, 7, 11, 15):
        c.rect(x, 0, x, 2, SETT_SEAM)
    for x in (5, 13):
        c.rect(x, 4, x, 8, SETT_SEAM)
    for x in (1, 9):
        c.rect(x, 10, x, 14, SETT_SEAM)
    for y in (4, 10):
        for x in range(SIZE):
            if c.get(x, y) != SETT_SEAM:
                c.set(x, y, _lighten(c.get(x, y), 10))
    return c


def gen_tram_stop_sign() -> Canvas:
    """The board of a tram stop, 12 by 11 from the top left corner: a tram seen from the front over a lit line."""
    c = Canvas(SIZE)
    c.rect(0, 0, 15, 15, HULL[0])
    c.outline(0, 0, 11, 10, AMBER)
    c.rect(1, 1, 10, 9, deep(CYAN))
    c.rect(1, 1, 10, 1, _mix(deep(CYAN), CYAN, 0.35))
    c.rect(3, 2, 8, 7, HAB_LIGHT)                    # the car
    c.rect(4, 2, 7, 2, AMBER)
    c.rect(4, 3, 7, 4, HULL[0])                      # its window
    c.set(4, 3, glow(CYAN))
    c.set(3, 6, glow(AMBER))
    c.set(8, 6, glow(AMBER))
    c.rect(3, 7, 8, 7, H_MID)
    c.rect(4, 8, 4, 8, INK)
    c.rect(7, 8, 7, 8, INK)
    c.rect(2, 9, 9, 9, RAIL_TOP)
    return c


def gen_tram_stop_post() -> Canvas:
    """Brushed steel for the post; the foot plate's tread and the lamp glass sit in the corners."""
    c = gen_order_board_post()
    for y in range(0, 12, 4):                        # the foot plate's edge, rows 0 to 1 and the tread below
        for x in range(0, 12, 4):
            c.rect(x + 1, y + 1, x + 2, y + 1, H_LIGHT)
            c.rect(x + 3, y + 3, x + 3, y + 3, H_DARK)
    for x in range(0, 16):
        c.rect(x, 12, x, 13, AMBER if (x // 2) % 2 else INK)
    c.rect(0, 14, 15, 14, glow(CYAN))
    c.rect(0, 15, 15, 15, CYAN)


# ---- walls, gates and the alarm bell ----
BRONZE = [(176, 126, 58, 255), (184, 134, 64, 255), (168, 118, 52, 255)]
BRONZE_LIGHT: Colour = (236, 200, 120, 255)
BRONZE_DARK: Colour = (104, 68, 30, 255)
ALARM_RED: Colour = (232, 74, 58, 255)


def gen_colony_gate_iron() -> Canvas:
    """Forged bars, upright, each lit on its left; rows 12 and 13 are the riveted cross bar."""
    c = Canvas(SIZE)
    rng = rng_for("colony_gate_iron")
    for x in range(SIZE):
        side = {1: RAIL_TOP, 2: RAIL_SIDE, 5: RAIL_TOP, 6: RAIL_SIDE, 9: RAIL_TOP, 10: RAIL_SIDE, 13: RAIL_TOP,
                14: RAIL_SIDE}.get(x, _mix(RAIL_SIDE, H_DARK, 0.25))
        for y in range(SIZE):
            c.set(x, y, _mix(_mix(side, H_MID, 0.25), rng.choice(HULL), 0.12))
    c.rect(0, 12, 15, 12, _mix(RAIL_TOP, H_MID, 0.15))
    c.rect(0, 13, 15, 13, _mix(RAIL_SIDE, H_DARK, 0.45))
    for x in (1, 5, 9, 13):
        c.set(x, 12, HAB_LIGHT)
        c.set(x + 1, 13, INK)
    return c


def gen_colony_gate_beam() -> Canvas:
    """The beam the grate runs up into: hull plate with an amber and black edge and a lit line."""
    c = Canvas(SIZE)
    rng = rng_for("colony_gate_beam")
    c.noise_fill(HULL, rng)
    for x in range(SIZE):
        c.set(x, 0, H_LIGHT)
        c.set(x, 1, AMBER if (x // 2) % 2 else INK)
        c.set(x, 3, H_DARK)
        c.set(x, 5, H_DARK)
    for x in (2, 7, 12):
        c.rect(x, 2, x + 1, 2, H_MID)
        c.set(x, 4, H_LIGHT)
    return c


def gen_alarm_bell_post() -> Canvas:
    """The bell's frame: blue-grey plate with bolts and a worn light edge."""
    c = Canvas(SIZE)
    rng = rng_for("alarm_bell_post")
    c.noise_fill(HAB, rng)
    c.rect(0, 0, 0, 15, HAB_LIGHT)
    c.rect(1, 0, 1, 15, _mix(HAB_LIGHT, HAB[0], 0.6))
    c.rect(15, 0, 15, 15, HAB_DARK)
    for y in (2, 7, 12):
        c.rect(0, y, 15, y, HAB_LIGHT)
        c.rect(0, y + 1, 15, y + 1, _mix(HAB[0], HAB_DARK, 0.6))
    for x in (2, 7, 13):
        for y in (4, 9):
            c.set(x, y, AMBER)
            c.set(x, y + 1, HAB_DARK)
    return c


def gen_alarm_bell_bronze() -> Canvas:
    """The bell itself, unrolled: crown in row 0, waist in rows 1 to 4, a bright lip in rows 5 and 6, its top below."""
    c = Canvas(SIZE)
    rng = rng_for("alarm_bell_bronze")
    c.noise_fill(BRONZE, rng)
    for x in range(SIZE):
        edge = abs(x - 7.5) / 7.5
        for y in range(7):
            c.set(x, y, _mix(c.get(x, y), BRONZE_DARK, edge * 0.5))
    c.rect(0, 0, 15, 0, BRONZE_LIGHT)
    c.rect(6, 1, 6, 4, BRONZE_LIGHT)                 # the shine down its waist
    c.rect(7, 1, 7, 3, _mix(BRONZE_LIGHT, BRONZE[0], 0.5))
    c.rect(4, 3, 11, 3, _mix(BRONZE_DARK, BRONZE[0], 0.35))
    c.rect(0, 5, 15, 5, BRONZE_LIGHT)
    c.rect(0, 6, 15, 6, BRONZE_DARK)
    c.outline(4, 8, 11, 15, BRONZE_LIGHT)
    return c


def gen_alarm_bell_lamp_off() -> Canvas:
    """The dark lamp on top."""
    c = Canvas(SIZE)
    c.rect(0, 0, 15, 15, deep(ALARM_RED))
    c.rect(0, 0, 15, 0, _mix(ALARM_RED, H_DARK, 0.5))
    return c


def gen_alarm_bell_lamp_on() -> Canvas:
    """The same lamp while the bell rings."""
    c = Canvas(SIZE)
    c.rect(0, 0, 15, 15, ALARM_RED)
    c.rect(0, 0, 15, 0, _lighten(ALARM_RED, 90))
    c.rect(1, 1, 2, 1, _lighten(ALARM_RED, 60))
    c.rect(1, 5, 2, 5, _lighten(ALARM_RED, 90))
    return c


def gen_alloy_wall() -> Canvas:
    """Two courses of alloy plates, staggered, each bolted down and lit along its upper edge."""
    c = Canvas(SIZE)
    rng = rng_for("alloy_wall")
    c.noise_fill(HAB, rng)
    for y0, seams in ((0, (7,)), (8, (3, 11))):
        c.rect(0, y0, 15, y0, HAB_LIGHT)
        c.rect(0, y0 + 1, 15, y0 + 1, _mix(HAB_LIGHT, HAB[1], 0.6))
        c.rect(0, y0 + 6, 15, y0 + 6, _mix(HAB[0], HAB_DARK, 0.5))
        c.rect(0, y0 + 7, 15, y0 + 7, HULL[2])
        for x in seams:
            c.rect(x, y0, x, y0 + 7, HULL[2])
            c.rect(x + 1, y0 + 1, x + 1, y0 + 6, _mix(HAB_LIGHT, HAB[1], 0.4))
    for x, y in ((2, 3), (12, 3), (6, 11), (14, 11)):
        c.set(x, y, HAB_LIGHT)
        c.set(x, y + 1, HAB_DARK)
    c.rect(4, 4, 5, 4, AMBER)                        # the colony's mark
    c.rect(9, 4, 10, 4, AMBER)
    return c


def gen_alloy_wall_top() -> Canvas:
    """The same plate from above, with a tread."""
    c = Canvas(SIZE)
    rng = rng_for("alloy_wall_top")
    c.noise_fill(HAB, rng)
    c.outline(0, 0, 15, 15, HULL[2])
    c.outline(1, 1, 14, 14, HAB_LIGHT)
    for y in range(3, 13, 3):
        for x in range(3 + (y % 2), 13, 4):
            c.rect(x, y, x + 1, y, HAB_LIGHT)
            c.rect(x, y + 1, x + 1, y + 1, HAB_DARK)
    return c


# ---- deep mine (blocks) ----
PIT_WOOD = [(112, 82, 50, 255), (120, 88, 55, 255), (104, 75, 45, 255), (116, 85, 52, 255)]
PIT_SEAM: Colour = (66, 45, 26, 255)
PIT_LIGHT: Colour = (152, 114, 74, 255)
ROCK = [(92, 90, 92, 255), (84, 82, 85, 255), (100, 98, 99, 255)]


def _timber(name: str, upright: bool) -> Canvas:
    """Rough pit timber: long grain, a few knots, light on one edge and dark on the other."""
    c = Canvas(SIZE)
    rng = rng_for(name)
    for b in range(SIZE):
        tone = PIT_WOOD[rng.randrange(4)]
        for a in range(SIZE):
            if rng.random() < 0.18:
                tone = PIT_WOOD[rng.randrange(4)]
            x, y = (b, a) if upright else (a, b)
            c.set(x, y, tone)
    for b in (3, 7, 12):                             # checks along the grain
        start = rng.randrange(0, 7)
        for a in range(start, min(16, start + rng.randrange(5, 10))):
            x, y = (b, a) if upright else (a, b)
            c.set(x, y, PIT_SEAM)
    for (a, b) in ((4, 9), (11, 5)):                 # knots
        x, y = (b, a) if upright else (a, b)
        c.set(x, y, PIT_SEAM)
        c.set(x + (0 if upright else 1), y + (1 if upright else 0), _mix(PIT_SEAM, PIT_WOOD[0], 0.5))
    for a in range(SIZE):
        for b, tone in ((0, PIT_LIGHT), (5, PIT_LIGHT), (10, PIT_SEAM), (15, PIT_SEAM)):
            if b in (5, 10) and not upright:
                continue
            x, y = (b, a) if upright else (a, b)
            c.set(x, y, _mix(c.get(x, y), tone, 0.7))
    return c


def gen_mine_timber() -> Canvas:
    return _timber("mine_timber", False)


def gen_mine_post() -> Canvas:
    return _timber("mine_post", True)


def gen_mine_iron() -> Canvas:
    """Forged iron for straps, rails and lantern frames."""
    c = Canvas(SIZE)
    rng = rng_for("mine_iron")
    for y in range(SIZE):
        for x in range(SIZE):
            c.set(x, y, _mix(H_MID, HAB[1], rng.choice((0.35, 0.5, 0.65))))
    for y in range(0, SIZE, 4):
        c.rect(0, y, 15, y, HAB_LIGHT)
        c.rect(0, y + 3, 15, y + 3, _mix(H_MID, INK, 0.35))
    for (x, y) in ((3, 2), (12, 2), (7, 6), (3, 10), (12, 10), (7, 14)):
        c.set(x, y, INK)
    return c


def gen_mine_lamp() -> Canvas:
    """The glass of a pit lantern, brightest in the middle; only the centre of the sheet is seen."""
    c = Canvas(SIZE)
    warm = (255, 214, 120, 255)
    for y in range(SIZE):
        for x in range(SIZE):
            r = (((x - 7.5) / 3.0) ** 2 + ((y - 9.5) / 4.0) ** 2) ** 0.5
            c.set(x, y, _mix((255, 244, 200, 255), _mix(warm, AMBER, 0.55), min(1.0, r)))
    for x in (6, 9):
        c.rect(x, 0, x, 15, _mix(AMBER, PIT_SEAM, 0.35))
    return c


def gen_mine_desk_top() -> Canvas:
    c = shop_boards("mine_desk_top", (5, 10))
    c.outline(0, 0, 15, 15, SHOP_LIGHT)
    c.rect(0, 15, 15, 15, SHOP_SEAM)
    for (x, y) in ((1, 1), (14, 1), (1, 14), (14, 14)):
        c.set(x, y, H_LIGHT)
    return c


def gen_mine_desk_map() -> Canvas:
    """A cut through the ground: grass, the shaft, three levels and what was found in them."""
    c = Canvas(SIZE)
    c.rect(0, 0, 15, 15, PAPER)
    c.outline(0, 0, 15, 15, PAPER_SHADE)
    c.rect(1, 3, 14, 3, GREEN)
    c.rect(1, 4, 14, 4, _mix(GREEN, PIT_SEAM, 0.55))
    rng = rng_for("mine_desk_map")
    for y in range(5, 15):
        for x in range(1, 15):
            c.set(x, y, _mix(PAPER_SHADE, ROCK[rng.randrange(3)], 0.25 + 0.04 * (y - 5)))
    c.rect(7, 1, 8, 13, INK)                         # shaft and headframe
    c.set(6, 2, INK)
    c.set(9, 2, INK)
    for y, x0, x1 in ((6, 4, 11), (9, 2, 12), (13, 3, 13)):
        c.rect(x0, y, x1, y, INK)
    c.rect(7, 1, 8, 1, AMBER)
    for (x, y, colour) in ((3, 8, CYAN), (2, 8, CYAN), (12, 8, AMBER), (13, 9, AMBER), (4, 12, VIOLET),
                           (13, 12, CYAN), (11, 12, GREEN)):
        c.set(x, y, colour)
    return c


def gen_mine_desk_front() -> Canvas:
    """Drawers with brass pulls; the strip at the right edge holds the ore samples' colours."""
    c = shop_boards("mine_desk_front", ())
    c.outline(0, 0, 15, 15, SHOP_SEAM)
    for y0 in (5, 8, 11):
        c.rect(1, y0, 13, y0 + 2, SHOP_WOOD[1])
        c.rect(1, y0, 13, y0, SHOP_LIGHT)
        c.rect(1, y0 + 2, 13, y0 + 2, SHOP_SEAM)
        c.rect(6, y0 + 1, 8, y0 + 1, AMBER)
        c.rect(2, y0 + 1, 3, y0 + 1, PAPER)
    c.rect(14, 0, 15, 1, CYAN)
    c.set(14, 0, glow(CYAN))
    c.rect(14, 14, 15, 15, AMBER)
    c.set(15, 14, glow(AMBER))
    return c


def gen_mine_desk_side() -> Canvas:
    c = shop_boards("mine_desk_side", (8, 12))
    for x in (1, 14):
        c.rect(x, 0, x, 15, _mix(SHOP_SEAM, SHOP_WOOD[2], 0.3))
    c.rect(0, 5, 15, 5, SHOP_LIGHT)
    return c


# The School Board: writing on slate, its back and the strip its frame, chalk and sponge are cut from.

def gen_school_board_front() -> Canvas:
    """Slate with chalk on it: letters, a sum, a little house and a line of ticks. Row 15 is behind the tray."""
    c = Canvas(SIZE)
    rng = rng_for("school_board_front")
    slate = ((34, 52, 48, 255), (37, 56, 52, 255), (40, 60, 55, 255))
    for y in range(SIZE):
        for x in range(SIZE):
            c.set(x, y, rng.choice(slate))
    for (x, y, n) in ((9, 11, 5), (2, 8, 4)):        # where something was wiped off
        for i in range(n):
            c.set(x + i, y, (55, 77, 72, 255))
    chalk: Colour = (226, 232, 224, 255)
    soft: Colour = (168, 184, 176, 255)
    for (x, y) in ((1, 4), (1, 3), (2, 2), (3, 3), (3, 4), (2, 4),             # A
                   (5, 2), (5, 3), (5, 4), (6, 2), (6, 4), (7, 3)):             # B
        c.set(x, y, chalk)
    for (x, y) in ((11, 5), (12, 4), (13, 5), (11, 6), (13, 6), (11, 7), (12, 7), (13, 7)):
        c.set(x, y, AMBER)                           # a house
    c.set(12, 3, soft)
    for x in (1, 2, 4, 5, 7, 8):                     # lines of writing
        c.set(x, 7, soft)
    for x in (1, 2, 3, 5, 6, 7, 8):
        c.set(x, 9, soft)
    for x in (2, 4, 6):                              # ticks
        c.set(x, 12, GREEN)
        c.set(x + 1, 11, GREEN)
    for x in (10, 11, 13):
        c.set(x, 12, chalk)
    c.rect(0, 0, 0, 15, SHOP_LIGHT)
    c.rect(15, 0, 15, 15, SHOP_SEAM)
    return c


def gen_school_board_side() -> Canvas:
    c = shop_boards("school_board_side", (5, 10))
    c.outline(0, 0, 15, 15, SHOP_SEAM)
    return c


def gen_school_board_frame() -> Canvas:
    c = shop_boards("school_board_frame", ())
    c.rect(0, 0, 15, 0, SHOP_LIGHT)
    c.rect(0, 3, 15, 3, SHOP_SEAM)
    c.rect(0, 8, 3, 9, (232, 236, 228, 255))         # white chalk
    c.rect(4, 8, 7, 9, AMBER)                        # yellow chalk
    c.rect(8, 8, 12, 8, (212, 178, 96, 255))         # the sponge
    c.rect(8, 9, 12, 10, (92, 104, 116, 255))
    return c


def gen_reception_desk_front() -> Canvas:
    """What the guests see: two panels, and between them a brass plate with a bed on it. Rows 0-3 are never seen."""
    c = shop_boards("reception_desk_front", (), True)
    c.rect(0, 4, 15, 4, SHOP_SEAM)                   # shadow under the counter
    c.rect(0, 14, 15, 15, SHOP_SEAM)                 # plinth
    c.rect(0, 14, 15, 14, _mix(SHOP_SEAM, SHOP_LIGHT, 0.35))
    for (x0, x1) in ((1, 3), (12, 14)):
        c.outline(x0, 6, x1, 12, SHOP_SEAM)
        c.rect(x0 + 1, 7, x1 - 1, 11, SHOP_LIGHT)
        c.rect(x0 + 1, 11, x1 - 1, 11, SHOP_WOOD[0])
    brass: Colour = (206, 160, 72, 255)
    c.rect(5, 6, 10, 12, SHOP_SEAM)
    c.outline(5, 6, 10, 12, brass)
    c.rect(5, 6, 10, 6, (240, 204, 120, 255))
    c.rect(6, 10, 9, 10, brass)                      # the bed
    c.set(6, 8, brass)
    c.set(6, 9, brass)
    c.set(7, 9, PAPER)
    c.rect(8, 9, 9, 9, (178, 62, 54, 255))
    c.set(6, 11, brass)
    c.set(9, 11, brass)
    return c


def gen_reception_desk_side() -> Canvas:
    c = shop_boards("reception_desk_side", (), True)
    c.rect(0, 4, 15, 4, SHOP_SEAM)
    c.outline(2, 6, 13, 12, SHOP_SEAM)
    c.rect(3, 7, 12, 7, SHOP_LIGHT)
    c.rect(0, 14, 15, 15, SHOP_SEAM)
    return c


def gen_reception_desk_back() -> Canvas:
    """Where the Innkeeper stands: a shelf with room keys on hooks and the guests' post."""
    c = shop_boards("reception_desk_back", (), True)
    dark: Colour = (58, 40, 26, 255)
    c.rect(0, 4, 15, 4, SHOP_SEAM)
    c.rect(1, 5, 14, 9, dark)
    c.rect(1, 11, 14, 13, dark)
    c.rect(1, 10, 14, 10, SHOP_LIGHT)
    for i, x in enumerate((2, 5, 8, 11, 13)):        # keys
        c.set(x, 5, (240, 204, 120, 255))
        c.set(x, 6, (206, 160, 72, 255))
        c.set(x, 7, (206, 160, 72, 255) if i % 2 else (178, 62, 54, 255))
    for (x0, x1, colour) in ((2, 4, PAPER), (6, 7, (178, 62, 54, 255)), (8, 9, (62, 104, 138, 255)),
                             (11, 13, PAPER_SHADE)):
        c.rect(x0, 12, x1, 13, colour)
    c.rect(0, 14, 15, 15, SHOP_SEAM)
    return c


def gen_reception_desk_top() -> Canvas:
    """A polished counter with a darker rim and a green mat under the guest book."""
    c = shop_boards("reception_desk_top", (4, 8, 12))
    c.outline(0, 0, 15, 15, SHOP_SEAM)
    c.outline(1, 1, 14, 14, SHOP_LIGHT)
    c.rect(3, 4, 10, 12, (52, 92, 70, 255))
    c.outline(3, 4, 10, 12, (74, 122, 92, 255))
    return c


def gen_reception_desk_book() -> Canvas:
    """The open guest book (rows 0-7), its red cover (rows 8-9) and the brass of the bell (rows 10-15)."""
    c = Canvas(SIZE)
    c.rect(0, 0, 15, 7, PAPER)
    c.rect(7, 0, 8, 7, PAPER_SHADE)
    for y in (1, 3, 5):
        c.rect(1, y, 5, y, (96, 88, 110, 255))
    for y in (1, 3):
        c.rect(10, y, 13, y, (96, 88, 110, 255))
    c.set(5, 3, PAPER)
    c.set(13, 5, (178, 62, 54, 255))
    c.rect(0, 8, 15, 9, (150, 48, 44, 255))
    c.rect(0, 10, 15, 15, (206, 160, 72, 255))
    c.rect(0, 10, 15, 11, (240, 204, 120, 255))
    c.rect(0, 15, 15, 15, (150, 108, 44, 255))
    return c


def gen_gratitude_cache() -> Canvas:
    """A gift chest: amber plate, violet ribbon cross, glowing clasp."""
    c = hull_base("gratitude_cache")
    c.recess(2, 2, 13, 13)
    c.rect(3, 3, 12, 12, _mix(HULL[3], AMBER, 0.35))
    c.rect(7, 3, 8, 12, VIOLET)              # ribbon, vertical
    c.rect(3, 7, 12, 8, VIOLET)              # ribbon, horizontal
    c.rect(7, 7, 8, 8, glow(AMBER))          # clasp
    for (bx, by) in ((3, 3), (12, 3), (3, 12), (12, 12)):
        c.set(bx, by, AMBER)
    return c


def gen_planning_table() -> Canvas:
    """A drafting table: cyan grid on a dark slate, one footprint outlined in amber."""
    c = hull_base("planning_table")
    c.recess(2, 2, 13, 13)
    c.rect(3, 3, 12, 12, TROUGH)
    for i in (5, 8, 11):
        c.rect(i, 3, i, 12, deep(CYAN))
        c.rect(3, i, 12, i, deep(CYAN))
    c.outline(6, 6, 10, 10, AMBER)
    c.set(8, 8, glow(CYAN))
    return c


# The Trade Dock: four small sheets shared by its models, one texture pixel to one model pixel.

def gen_trade_dock_deck() -> Canvas:
    """The platform from above: tread plate, a framed loading pad and cyan guide lines to the ramp (row 0)."""
    c = Canvas(SIZE)
    c.noise_fill(HULL, rng_for("trade_dock_deck"))
    for y in range(3, 16, 2):                        # tread dimples
        for x in range(1 + (y // 2) % 2 * 2, 16, 4):
            c.set(x, y, H_MID)
            c.set(x + 1, y, _mix(H_MID, H_DARK, 0.5))
    c.outline(0, 2, 15, 15, H_MID)
    c.rect(1, 15, 15, 15, H_DARK)
    c.rect(15, 3, 15, 15, H_DARK)
    c.outline(2, 4, 13, 14, _mix(AMBER, HULL[0], 0.45))   # the pad
    for (x, y) in ((2, 4), (13, 4), (2, 14), (13, 14)):
        c.set(x, y, AMBER)
    for x in range(16):                              # hazard edge above the ramp
        c.set(x, 2, AMBER if (x // 2) % 2 else INK)
        c.set(x, 0, AMBER if (x // 2) % 2 else H_DARK)
        c.set(x, 1, AMBER if ((x + 1) // 2) % 2 else H_DARK)
    c.rect(6, 3, 6, 3, CYAN)
    c.rect(9, 3, 9, 3, CYAN)
    return c


def gen_trade_dock_side() -> Canvas:
    """The platform's flank (rows 11 to 15) and the rubber bumpers and ramp face above it."""
    c = Canvas(SIZE)
    c.noise_fill(HULL, rng_for("trade_dock_side"))
    c.rect(0, 11, 15, 11, H_LIGHT)                   # deck lip
    c.rect(0, 12, 15, 12, H_MID)
    c.rect(0, 15, 15, 15, INK)
    for x in range(1, 16, 5):                        # ribs with a lit slot between
        c.rect(x, 12, x, 14, H_DARK)
        c.set(x, 12, H_LIGHT)
    for x in (3, 13):
        c.set(x, 13, deep(CYAN))
        c.set(x + 1, 13, CYAN)
    c.set(8, 13, deep(AMBER))
    c.set(9, 13, AMBER)
    c.rect(0, 0, 3, 5, (24, 25, 28, 255))            # bumper: black rubber, a worn face
    for y in (1, 3):
        c.rect(0, y, 3, y, (46, 48, 53, 255))
    c.rect(0, 0, 3, 0, (62, 65, 71, 255))
    for x in range(4, 16):                           # ramp face
        for y in range(0, 3):
            c.set(x, y, AMBER if ((x + y) // 2) % 2 else INK)
    c.rect(4, 3, 15, 5, H_DARK)
    c.rect(4, 3, 15, 3, H_MID)
    return c


def gen_trade_dock_frame() -> Canvas:
    """The crane and the rails: steel lattice with amber ends."""
    c = Canvas(SIZE)
    amber_low = _mix(AMBER, H_DARK, 0.45)
    c.rect(0, 0, 2, 15, INK)                         # mast, 3x16: steel lattice under an amber head
    c.rect(0, 0, 0, 15, H_LIGHT)
    c.rect(2, 0, 2, 15, H_MID)
    for y in range(3, 16, 4):
        c.rect(0, y, 2, y, H_MID)
        c.set(1, y + 2, H_DARK)
    c.rect(0, 0, 2, 1, AMBER)
    c.set(0, 0, glow(AMBER))
    c.rect(3, 0, 15, 0, H_LIGHT)                     # jib, 13x2, with an amber tip
    c.rect(3, 1, 15, 1, H_MID)
    for x in range(5, 13, 2):
        c.set(x, 1, INK)
    c.rect(13, 0, 15, 1, AMBER)
    c.rect(3, 0, 4, 1, AMBER)
    c.rect(13, 1, 15, 1, amber_low)
    c.rect(3, 3, 15, 3, H_LIGHT)                     # hand rail
    for x in range(3, 16, 4):
        c.set(x, 3, AMBER)
    c.rect(3, 4, 15, 4, H_MID)
    c.rect(4, 6, 4, 9, H_MID)                        # rail post
    c.set(4, 6, H_LIGHT)
    for y in range(6, 14):                           # cable
        c.set(6, y, (120, 128, 138, 255) if y % 2 else (70, 76, 84, 255))
    c.rect(8, 6, 10, 8, AMBER)                       # hook block
    c.rect(8, 8, 10, 8, amber_low)
    c.set(9, 7, INK)
    c.rect(8, 10, 11, 13, H_DARK)                    # counterweight
    c.rect(8, 10, 11, 10, H_MID)
    c.rect(8, 12, 11, 12, AMBER)
    c.rect(12, 6, 14, 13, H_MID)                     # the scale's post
    c.rect(12, 6, 12, 13, H_LIGHT)
    c.rect(14, 6, 14, 13, H_DARK)
    c.set(13, 10, CYAN)
    return c


def gen_trade_dock_scale() -> Canvas:
    """The scale's four readouts (one bar per layer of crates) and its three lamp colours."""
    c = Canvas(SIZE)
    for load in range(4):
        x0, y0 = (load % 3) * 5, (load // 3) * 4
        c.rect(x0, y0, x0 + 4, y0 + 3, TROUGH)
        c.rect(x0, y0, x0 + 4, y0, H_LIGHT)
        c.rect(x0, y0 + 3, x0 + 4, y0 + 3, H_MID)
        accent = (CYAN, AMBER, AMBER, GREEN)[load]
        for bar in range(3):
            c.set(x0 + 1 + bar, y0 + 2, accent if bar < load else deep(CYAN))
            c.set(x0 + 1 + bar, y0 + 1, glow(accent) if bar < load - 1 or load == 3 else TROUGH)
        if load == 0:
            c.rect(x0 + 1, y0 + 2, x0 + 3, y0 + 2, CYAN)
    for i, accent in enumerate((CYAN, AMBER, GREEN)):
        c.rect(i * 2, 8, i * 2 + 1, 9, accent)
        c.set(i * 2, 8, glow(accent))
        c.rect(i * 2, 10, i * 2 + 1, 11, glow(accent))
    c.rect(6, 8, 10, 11, H_DARK)                     # the readout's casing
    c.outline(6, 8, 10, 11, H_MID)
    return c


def _cargo_crate(c: Canvas, x0: int, y0: int, n: int, accent: Colour, rng: random.Random) -> None:
    """A small crate face of n x n at (x0, y0) and its lid right of it."""
    body = [_mix(shade, accent, 0.2) for shade in (HULL[1], HULL[3], H_MID)]
    c.noise_fill(body, rng, (x0, y0, x0 + n - 1, y0 + n - 1))
    c.rect(x0, y0, x0 + n - 1, y0, H_LIGHT)
    c.rect(x0, y0 + n - 1, x0 + n - 1, y0 + n - 1, H_DARK)
    c.rect(x0, y0 + 1, x0, y0 + n - 2, H_MID)
    c.rect(x0 + n - 1, y0 + 1, x0 + n - 1, y0 + n - 2, H_DARK)
    c.rect(x0 + 1, y0 + 2, x0 + n - 2, y0 + 2, deep(accent))
    c.rect(x0 + n // 2 - 1, y0 + 2, x0 + (n - 1) // 2 + 1, y0 + 3, accent)
    c.set(x0 + n // 2 - 1, y0 + 2, glow(accent))
    x1 = x0 + n
    c.noise_fill(body, rng, (x1, y0, x1 + n - 1, y0 + n - 1))
    c.outline(x1, y0, x1 + n - 1, y0 + n - 1, H_MID)
    c.rect(x1 + n // 2 - 1, y0, x1 + (n - 1) // 2 + 1, y0 + n - 1, _mix(accent, H_DARK, 0.35))
    c.rect(x1 + n // 2 - 1, y0 + n // 2, x1 + (n - 1) // 2 + 1, y0 + n // 2, glow(accent))


def gen_trade_dock_cargo() -> Canvas:
    """What stands on the deck: two sizes of crate, an oxygen drum and a tied sack."""
    c = Canvas(SIZE)
    rng = rng_for("trade_dock_cargo")
    _cargo_crate(c, 0, 0, 6, AMBER, rng)
    _cargo_crate(c, 0, 6, 5, VIOLET, rng)
    steel = (150, 164, 180, 255)
    c.rect(12, 0, 15, 3, steel)                      # drum lid
    c.outline(12, 0, 15, 3, H_LIGHT)
    c.rect(13, 1, 14, 2, OXY)
    c.rect(10, 6, 13, 10, steel)                     # drum wall
    c.rect(10, 6, 10, 10, HAB_LIGHT)
    c.rect(13, 6, 13, 10, H_LIGHT)
    c.rect(10, 8, 13, 8, OXY)
    c.rect(10, 10, 13, 10, H_MID)
    cloth = [(150, 132, 98, 255), (162, 143, 107, 255), (140, 122, 90, 255)]
    c.noise_fill(cloth, rng, (0, 11, 3, 15))         # sack: side 4x3, top 4x4
    c.rect(0, 13, 3, 13, (108, 92, 66, 255))
    c.noise_fill(cloth, rng, (4, 11, 7, 14))
    c.rect(5, 12, 6, 13, (108, 92, 66, 255))
    c.set(5, 12, AMBER)
    return c


def gen_research_station() -> Canvas:
    """A data screen: violet readout rows over a dark panel, with a progress rail."""
    c = hull_base("research_station")
    c.recess(2, 2, 13, 11)
    rng = rng_for("research_rows")
    for i, y in enumerate((4, 6, 8)):
        width = rng.randint(4, 9)
        c.rect(3, y, 3 + width, y, _mix(VIOLET, H_DARK, 0.45))
        c.set(3, y, VIOLET)
    c.rect(3, 10, 12, 10, deep(VIOLET))
    c.rect(3, 10, 8, 10, VIOLET)
    c.set(8, 10, glow(VIOLET))
    c.rect(3, 13, 12, 13, H_DARK)
    for x in (4, 7, 10):
        c.set(x, 13, _mix(VIOLET, H_DARK, 0.5))
    return c


def gen_farm_station() -> Canvas:
    """Soil bed under a work light: a green sprout in the till rows."""
    c = hull_base("farm_station")
    c.recess(2, 3, 13, 12)
    c.rect(3, 9, 12, 12, (58, 44, 32, 255))          # tilled soil
    for x in range(3, 13, 3):
        c.set(x, 10, (78, 60, 44, 255))
    c.rect(7, 6, 7, 9, _mix(GREEN, H_DARK, 0.2))     # stem
    for (lx, ly) in ((5, 8), (6, 7), (8, 7), (9, 8), (4, 7), (10, 7)):
        c.set(lx, ly, GREEN)                         # drooping leaf pairs
    for (lx, ly) in ((5, 7), (9, 7)):
        c.set(lx, ly, _lighten(GREEN, 30))
    c.rect(6, 4, 8, 5, deep(GREEN))                  # grow light housing
    c.rect(6, 5, 8, 5, glow(GREEN))
    _job_strip(c)
    return c


def gen_hydroponics_station() -> Canvas:
    """Nutrient columns: three lit tubes with a cyan meniscus in each."""
    c = hull_base("hydroponics_station")
    c.recess(2, 2, 13, 12)
    for x in (4, 7, 10):
        c.rect(x, 3, x + 1, 11, deep(OXY))
        c.rect(x, 6, x + 1, 11, _mix(OXY, H_DARK, 0.35))
        c.rect(x, 6, x + 1, 6, OXY)
        c.set(x, 4, glow(OXY))
    for x in (3, 6, 9, 12):                          # feed manifold
        c.set(x, 2, _mix(OXY, H_DARK, 0.5))
    _job_strip(c)
    return c


def gen_refinery_station() -> Canvas:
    """A smelt window: amber melt behind a hazard-free viewport, pipes down each side."""
    c = hull_base("refinery_station")
    c.recess(3, 3, 12, 11)
    c.rect(4, 7, 11, 10, deep(AMBER))
    c.rect(4, 8, 11, 10, _mix(AMBER, H_DARK, 0.3))
    c.rect(4, 9, 11, 10, AMBER)
    for x in (5, 8, 11):
        c.set(x, 9, glow(AMBER))
    for x in (4, 11):                                 # riser pipes
        c.rect(x, 4, x, 6, H_MID)
        c.set(x, 5, H_LIGHT)
    c.rect(6, 4, 9, 5, H_DARK)                        # burner hood
    _job_strip(c)
    return c


def gen_fabricator_station() -> Canvas:
    """A print bed: violet head over a gridded platen, sparks on the rail."""
    c = hull_base("fabricator_station")
    c.recess(2, 3, 13, 12)
    for y in range(9, 12):                            # platen, lit from the head
        for x in range(3, 13):
            c.set(x, y, _mix(HULL[3], VIOLET, 0.10 if (x + y) % 2 else 0.20))
    c.rect(3, 11, 12, 11, H_MID)                      # platen lip
    c.rect(3, 4, 12, 4, H_MID)                        # gantry rail
    for x in (3, 12):
        c.set(x, 4, H_LIGHT)
    c.rect(5, 5, 10, 7, deep(VIOLET))                 # print head
    c.rect(6, 5, 9, 6, VIOLET)
    c.rect(7, 7, 8, 8, glow(VIOLET))                  # extrusion
    c.rect(7, 9, 8, 10, _mix(VIOLET, HULL[3], 0.45))  # the part being printed
    _job_strip(c)
    return c


def gen_habitat_pod() -> Canvas:
    """Tier 1: a cramped pod — one porthole, one hatch handle, and not much else."""
    c = habitat_base("habitat_pod", 1)
    c.disc(7.5, 7.5, 4.6, HAB_DARK)                   # porthole frame
    c.disc(7.5, 7.5, 3.6, HAB_LIGHT)
    c.disc(7.5, 7.5, 3.0, _mix(GLASS, HAB_DARK, 0.4))
    c.rect(5, 7, 10, 7, _mix(GLASS, HAB_DARK, 0.1))   # sill glint across the pane
    c.disc(6.6, 6.6, 1.3, GLASS)                      # catch-light
    c.rect(3, 12, 6, 12, HAB_DARK)                    # hatch handle
    c.set(3, 12, HAB_LIGHT)
    return c


def gen_habitat_module() -> Canvas:
    """Tier 2: a pressurised module — twin windows, a seam, and a lit door strip."""
    c = habitat_base("habitat_module", 2)
    for x0 in (2, 9):
        c.rect(x0, 3, x0 + 4, 7, HAB_DARK)
        c.rect(x0 + 1, 4, x0 + 3, 6, _mix(GLASS, HAB_DARK, 0.35))
        c.set(x0 + 1, 4, GLASS)
    c.rect(1, 9, 14, 9, HAB_DARK)                     # deck seam
    c.rect(5, 11, 10, 13, _mix(HAB[2], HAB_DARK, 0.5))
    c.rect(6, 12, 9, 12, deep(CYAN))
    c.set(7, 12, CYAN)
    return c


def gen_habitat_block() -> Canvas:
    """Tier 3: a residential block — a full window band, trim, and warm interior light."""
    c = habitat_base("habitat_block", 3)
    c.rect(1, 4, 14, 9, HAB_DARK)
    for x0 in (2, 6, 10):
        c.rect(x0, 5, x0 + 2, 8, _mix(GLASS, HAB_DARK, 0.25))
        c.rect(x0, 5, x0 + 2, 5, GLASS)
        c.set(x0 + 2, 8, _mix(AMBER, HAB_DARK, 0.45))
    c.rect(1, 3, 14, 3, HAB_LIGHT)                    # roof trim
    c.rect(1, 10, 14, 10, HAB_DARK)
    c.rect(2, 12, 13, 12, _mix(HAB[3], CYAN, 0.25))   # ground-floor light rail
    for x in (4, 8, 12):
        c.set(x, 12, CYAN)
    return c


# --- item painters --------------------------------------------------------
# The upgrade modules are Neroland Core's (nerolandcore:*_module) and are painted there.


def gen_colony_planner() -> Canvas:
    """A rolled plan: pale sheet with a cyan grid corner and an amber seal."""
    c = Canvas(SIZE)
    c.rect(4, 2, 11, 13, HAB_LIGHT)
    c.outline(4, 2, 11, 13, INK)
    for y in (5, 8, 11):
        c.rect(5, y, 10, y, deep(CYAN))
    for x in (7, 9):
        c.rect(x, 3, x, 12, deep(CYAN))
    c.outline(6, 6, 9, 9, AMBER)
    c.rect(4, 13, 11, 13, HAB_DARK)
    c.set(10, 3, AMBER)
    return c


BLUEPRINT: Colour = (38, 84, 150, 255)


def gen_design_book() -> Canvas:
    """A blueprint-blue book with a white house drawn on its cover and an amber ribbon."""
    c = Canvas(SIZE)
    dark = _mix(BLUEPRINT, INK, 0.45)
    c.rect(2, 1, 12, 14, BLUEPRINT)
    c.outline(2, 1, 12, 14, INK)
    c.rect(3, 2, 3, 13, dark)                                                # the spine
    c.rect(4, 2, 11, 2, _mix(BLUEPRINT, HAB_LIGHT, 0.35))
    c.rect(13, 2, 13, 14, HAB_LIGHT)                                         # the pages
    c.rect(4, 15, 13, 15, INK)
    c.rect(14, 2, 14, 14, INK)
    c.rect(3, 14, 12, 14, HAB[0])
    for (x, y) in ((7, 4), (8, 4), (6, 5), (9, 5), (5, 6), (10, 6)):         # the roof
        c.set(x, y, HAB_LIGHT)
    c.outline(5, 7, 10, 11, HAB_LIGHT)
    c.rect(7, 9, 8, 11, AMBER)                                               # the front door
    c.rect(11, 12, 11, 15, AMBER)                                            # the ribbon
    return c


HULL_TAG: Colour = (52, 70, 92, 255)


def gen_machine_tag() -> Canvas:
    """A dark metal label on a cord: a cog on it and a green light in its corner."""
    c = Canvas(SIZE)
    for (x, y) in ((11, 1), (12, 1), (13, 2), (13, 3), (12, 4), (10, 2)):    # the cord
        c.set(x, y, AMBER)
    c.rect(3, 5, 12, 14, HULL_TAG)
    c.rect(5, 3, 10, 4, HULL_TAG)
    c.outline(3, 5, 12, 14, INK)
    for (x, y) in ((4, 4), (5, 3), (11, 4), (10, 3)):                        # cut corners
        c.set(x, y, INK)
    for x in range(6, 10):
        c.set(x, 2, INK)
        c.set(x, 5, HULL_TAG)
    for x in (4, 5, 10, 11):
        c.set(x, 5, HULL_TAG)
    c.rect(5, 4, 10, 4, HAB[0])
    c.set(10, 4, AMBER)
    c.set(9, 4, INK)
    for (x, y) in ((7, 7), (8, 7), (5, 9), (5, 10), (10, 9), (10, 10), (7, 12), (8, 12)):   # cog
        c.set(x, y, HAB_LIGHT)
    c.rect(6, 8, 9, 11, HAB_LIGHT)
    c.rect(7, 9, 8, 10, INK)
    c.set(5, 13, HULL[2])
    c.rect(10, 12, 11, 13, glow(GREEN))
    return c


def gen_thank_you_note() -> Canvas:
    """A folded note with a small heart-shaped seal."""
    c = Canvas(SIZE)
    c.rect(3, 4, 12, 12, HAB_LIGHT)
    c.outline(3, 4, 12, 12, INK)
    for i in range(5):                       # the fold
        c.set(4 + i, 5 + i, HAB_DARK)
        c.set(11 - i, 5 + i, HAB_DARK)
    for (hx, hy) in ((7, 9), (8, 9), (6, 8), (7, 8), (8, 8), (9, 8), (7, 10), (8, 10)):
        c.set(hx, hy, AMBER)
    c.set(7, 7, glow(AMBER))
    c.set(8, 7, glow(AMBER))
    return c


# --- entity sheet ---------------------------------------------------------
# Painted against the REAL UV map of ColonistModel (LayerDefinition.create(mesh, 64, 64)):
#   head  texOffs(0, 0)   8x8x8   — vanilla biped head block
#   body  texOffs(16, 16) 8x12x4  — vanilla biped body block
#   pack  texOffs(0, 32)  6x8x3   — the suit backpack, the mod's own addition
#   arms  texOffs(40, 16) 4x12x4  — both arms share one block (vanilla right-arm slot)
#   legs  texOffs(0, 16)  4x12x4  — both legs share one block (vanilla leg slot)

SUIT = [(54, 72, 96, 255), (60, 80, 106, 255), (46, 62, 84, 255)]
SUIT_DARK: Colour = (28, 38, 52, 255)
SUIT_LIGHT: Colour = (112, 138, 168, 255)
HELMET = [(150, 162, 176, 255), (136, 148, 162, 255), (162, 174, 188, 255)]
VISOR_DARK: Colour = (16, 30, 40, 255)


def _faces(u: int, v: int, w: int, h: int, d: int) -> dict:
    """The six UV rects of a Minecraft cube at texOffs(u, v) with size (w, h, d)."""
    return {
        "right": (u, v + d, d, h),
        "front": (u + d, v + d, w, h),
        "left": (u + d + w, v + d, d, h),
        "back": (u + d + w + d, v + d, w, h),
        "top": (u + d, v, w, d),
        "bottom": (u + d + w, v, w, d),
    }


def _fill_face(c: Canvas, face, palette, rng: random.Random) -> None:
    x, y, w, h = face
    c.noise_fill(palette, rng, (x, y, x + w - 1, y + h - 1))


def _face_rect(c: Canvas, face, x0: int, y0: int, x1: int, y1: int, colour: Colour) -> None:
    """Rect in face-local coordinates."""
    fx, fy, _, _ = face
    c.rect(fx + x0, fy + y0, fx + x1, fy + y1, colour)


def gen_colonist() -> Canvas:
    c = Canvas(ENTITY_SIZE)
    rng = rng_for("colonist")

    head = _faces(0, 0, 8, 8, 8)
    body = _faces(16, 16, 8, 12, 4)
    pack = _faces(0, 32, 6, 8, 3)
    arm = _faces(40, 16, 4, 12, 4)
    leg = _faces(0, 16, 4, 12, 4)

    # Helmet: hard shell everywhere, glass at the front.
    for key in ("right", "left", "back", "top", "bottom"):
        _fill_face(c, head[key], HELMET, rng)
    _fill_face(c, head["front"], HELMET, rng)
    _face_rect(c, head["front"], 1, 2, 6, 6, VISOR_DARK)
    _face_rect(c, head["front"], 1, 3, 6, 5, _mix(CYAN, VISOR_DARK, 0.55))
    _face_rect(c, head["front"], 1, 3, 3, 3, CYAN)                 # reflection sweep
    _face_rect(c, head["front"], 0, 7, 7, 7, SUIT_DARK)            # neck seal
    _face_rect(c, head["top"], 3, 0, 4, 1, CYAN)                   # lamp on the crown
    for key in ("right", "left"):
        _face_rect(c, head[key], 2, 6, 5, 6, SUIT_DARK)

    # Body: suit with a chest control panel.
    for key, palette in (("right", SUIT), ("left", SUIT), ("back", SUIT),
                         ("top", SUIT), ("bottom", SUIT)):
        _fill_face(c, body[key], palette, rng)
    _fill_face(c, body["front"], SUIT, rng)
    _face_rect(c, body["front"], 2, 1, 5, 4, SUIT_DARK)            # chest panel
    _face_rect(c, body["front"], 3, 2, 4, 2, CYAN)
    _face_rect(c, body["front"], 3, 3, 4, 3, deep(GREEN))
    c.set(body["front"][0] + 3, body["front"][1] + 3, GREEN)
    _face_rect(c, body["front"], 0, 6, 7, 6, AMBER)                # utility belt
    _face_rect(c, body["front"], 0, 7, 7, 7, deep(AMBER))
    _face_rect(c, body["back"], 0, 6, 7, 7, SUIT_DARK)
    _face_rect(c, body["top"], 0, 0, 7, 0, SUIT_LIGHT)

    # Pack: the silhouette cue — tanks, gauge, warning tick.
    for key in pack:
        _fill_face(c, pack[key], [SUIT_DARK, (30, 40, 54, 255), (26, 34, 46, 255)], rng)
    for face in (pack["back"], pack["front"]):
        _face_rect(c, face, 1, 1, 1, 6, H_MID)                     # tank bodies
        _face_rect(c, face, 4, 1, 4, 6, H_MID)
        _face_rect(c, face, 1, 1, 1, 2, OXY)                       # charge windows
        _face_rect(c, face, 4, 1, 4, 2, OXY)
        _face_rect(c, face, 2, 4, 3, 4, deep(CYAN))
        c.set(face[0] + 2, face[1] + 4, CYAN)
    _face_rect(c, pack["top"], 1, 0, 4, 0, H_MID)

    # Arms: suit sleeve, bright cuff so the walk cycle reads at distance.
    for key in arm:
        _fill_face(c, arm[key], SUIT, rng)
    for key in ("front", "back", "left", "right"):
        _face_rect(c, arm[key], 0, 8, 3, 8, deep(CYAN))
        _face_rect(c, arm[key], 0, 9, 3, 11, SUIT_DARK)            # glove
        _face_rect(c, arm[key], 0, 2, 3, 2, SUIT_LIGHT)            # shoulder seam
    _face_rect(c, arm["front"], 1, 8, 2, 8, CYAN)

    # Legs: suit, sealed boot.
    for key in leg:
        _fill_face(c, leg[key], [SUIT[2], SUIT[0], SUIT_DARK], rng)
    for key in ("front", "back", "left", "right"):
        _face_rect(c, leg[key], 0, 9, 3, 11, SUIT_DARK)            # boot
        _face_rect(c, leg[key], 0, 9, 3, 9, H_MID)                 # boot lip
        _face_rect(c, leg[key], 0, 5, 3, 5, _mix(SUIT[1], AMBER, 0.35))  # knee band
    return c


# ---- visitors (the same body as a Neran, in travelling clothes) ----
VISITOR_LOOKS = {
    # coat (three shades), dark of it, trim, hat (three shades), skin, hair, pack
    "traveller": (((70, 104, 74, 255), (78, 114, 82, 255), (62, 94, 66, 255)), (40, 62, 44, 255), (198, 160, 92, 255),
                  ((128, 92, 58, 255), (138, 100, 64, 255), (118, 84, 52, 255)), (214, 168, 130, 255), (92, 58, 36, 255)),
    "merchant": (((126, 58, 92, 255), (138, 66, 102, 255), (114, 50, 82, 255)), (74, 32, 56, 255), (236, 190, 84, 255),
                 ((78, 40, 62, 255), (88, 46, 70, 255), (70, 34, 54, 255)), (232, 188, 152, 255), (52, 40, 36, 255)),
    "scholar": (((62, 84, 140, 255), (70, 94, 154, 255), (54, 74, 126, 255)), (34, 46, 82, 255), (214, 222, 232, 255),
                ((48, 62, 104, 255), (56, 72, 118, 255), (42, 54, 92, 255)), (168, 122, 88, 255), (206, 206, 210, 255)),
    "artisan": (((170, 108, 52, 255), (182, 118, 60, 255), (156, 98, 46, 255)), (96, 60, 32, 255), (88, 96, 108, 255),
                ((172, 62, 50, 255), (184, 70, 56, 255), (158, 54, 44, 255)), (198, 148, 110, 255), (60, 42, 32, 255)),
}


def gen_visitor(kind: str) -> Canvas:
    coat, dark, trim, hat, skin, hair = VISITOR_LOOKS[kind]
    coat = tuple(_mix(shade, coat[0], 0.45) for shade in coat)
    c = Canvas(ENTITY_SIZE)
    rng = rng_for("visitor_" + kind)
    light = _mix(coat[1], (255, 255, 255, 255), 0.25)
    head = _faces(0, 0, 8, 8, 8)
    body = _faces(16, 16, 8, 12, 4)
    pack = _faces(0, 32, 6, 8, 3)
    arm = _faces(40, 16, 4, 12, 4)
    leg = _faces(0, 16, 4, 12, 4)
    skins = [skin, _mix(skin, (255, 255, 255, 255), 0.06), _mix(skin, (0, 0, 0, 255), 0.05)]

    # Head: a hat down to the brow, hair at the sides, a friendly face.
    for key in head:
        _fill_face(c, head[key], skins, rng)
    _fill_face(c, head["top"], hat, rng)
    for key in ("right", "left", "back", "front"):
        _face_rect(c, head[key], 0, 0, 7, 1, hat[1])
        _face_rect(c, head[key], 0, 2, 7, 2, trim if kind != "artisan" else hat[2])
    for key in ("right", "left"):
        _face_rect(c, head[key], 0, 3, 7, 4, hair)
    _face_rect(c, head["right"], 0, 5, 3, 6, hair)
    _face_rect(c, head["left"], 4, 5, 7, 6, hair)
    _face_rect(c, head["back"], 0, 3, 7, 6, hair)
    front = head["front"]
    _face_rect(c, front, 0, 3, 0, 4, hair)
    _face_rect(c, front, 7, 3, 7, 4, hair)
    for x in (1, 5):                                               # eyes
        _face_rect(c, front, x, 4, x + 1, 4, (244, 244, 240, 255))
    _face_rect(c, front, 2, 4, 2, 4, (44, 52, 64, 255))
    _face_rect(c, front, 5, 4, 5, 4, (44, 52, 64, 255))
    _face_rect(c, front, 3, 5, 4, 5, _mix(skin, (120, 50, 30, 255), 0.25))
    _face_rect(c, front, 3, 6, 4, 6, _mix(skin, (130, 40, 40, 255), 0.5))
    if kind == "merchant":                                         # a moustache
        _face_rect(c, front, 2, 6, 5, 6, hair)
    elif kind == "scholar":                                        # glasses and a beard
        frame = (58, 62, 78, 255)
        for x in (1, 5):
            _face_rect(c, front, x, 3, x + 1, 3, frame)
            _face_rect(c, front, x, 5, x + 1, 5, frame)
        _face_rect(c, front, 3, 4, 4, 4, frame)
        _face_rect(c, front, 1, 6, 6, 7, hair)
        _face_rect(c, front, 3, 6, 4, 6, _mix(skin, (130, 40, 40, 255), 0.5))
    elif kind == "artisan":                                        # a smudge of work
        _face_rect(c, front, 6, 6, 6, 6, _mix(skin, dark, 0.5))

    # Body: a buttoned coat, open at the neck, with a belt.
    for key in body:
        _fill_face(c, body[key], coat, rng)
    chest = body["front"]
    _face_rect(c, chest, 3, 0, 4, 1, skin)
    _face_rect(c, chest, 2, 0, 2, 1, trim)
    _face_rect(c, chest, 5, 0, 5, 1, trim)
    _face_rect(c, chest, 3, 2, 4, 2, trim)
    _face_rect(c, chest, 4, 3, 4, 11, dark)
    for y in (4, 6, 10):
        _face_rect(c, chest, 3, y, 3, y, trim)
    if kind == "artisan":                                          # a leather apron with a pocket
        _face_rect(c, chest, 1, 3, 6, 11, (122, 84, 54, 255))
        _face_rect(c, chest, 1, 3, 6, 3, (152, 108, 72, 255))
        _face_rect(c, chest, 2, 9, 5, 10, (96, 64, 40, 255))
        _face_rect(c, chest, 3, 8, 3, 9, trim)
    if kind == "scholar":                                          # a long white scarf
        _face_rect(c, chest, 2, 0, 2, 6, trim)
        _face_rect(c, chest, 2, 6, 2, 6, _mix(trim, dark, 0.4))
    for key in ("front", "back", "right", "left"):
        w = body[key][2]
        _face_rect(c, body[key], 0, 7, w - 1, 7, dark)
    _face_rect(c, chest, 3, 7, 4, 7, (236, 190, 84, 255))
    _face_rect(c, body["top"], 0, 0, 7, 0, light)

    # Pack: a leather bag with a rolled blanket (or the scholar's scrolls) on top.
    leather = ((120, 82, 50, 255), (130, 90, 56, 255), (110, 74, 44, 255))
    for key in pack:
        _fill_face(c, pack[key], leather, rng)
    roll = {"traveller": (176, 64, 56, 255), "merchant": (236, 190, 84, 255), "scholar": PAPER,
            "artisan": (88, 96, 108, 255)}[kind]
    for key in ("front", "back", "right", "left"):
        w = pack[key][2]
        _face_rect(c, pack[key], 0, 0, w - 1, 1, roll)
        _face_rect(c, pack[key], 0, 1, w - 1, 1, deep(roll))
        _face_rect(c, pack[key], 0, 4, w - 1, 4, (84, 56, 34, 255))
    _face_rect(c, pack["top"], 0, 0, 5, 2, roll)
    for key in ("front", "back"):
        _face_rect(c, pack[key], 1, 2, 1, 7, (84, 56, 34, 255))
        _face_rect(c, pack[key], 4, 2, 4, 7, (84, 56, 34, 255))
        _face_rect(c, pack[key], 1, 4, 1, 4, (236, 190, 84, 255))
        _face_rect(c, pack[key], 4, 4, 4, 4, (236, 190, 84, 255))

    for key in arm:
        _fill_face(c, arm[key], coat, rng)
    for key in ("front", "back", "left", "right"):
        _face_rect(c, arm[key], 0, 0, 3, 0, light)
        _face_rect(c, arm[key], 0, 8, 3, 8, trim)                  # cuff
        _face_rect(c, arm[key], 0, 9, 3, 11, skin)
    _fill_face(c, arm["bottom"], skins, rng)

    trousers = ((74, 64, 58, 255), (82, 72, 64, 255), (66, 58, 52, 255))
    boot = (54, 38, 28, 255)
    for key in leg:
        _fill_face(c, leg[key], trousers, rng)
    for key in ("front", "back", "left", "right"):
        _face_rect(c, leg[key], 0, 0, 3, 2, coat[2])               # the skirt of the coat
        _face_rect(c, leg[key], 0, 2, 3, 2, dark)
        _face_rect(c, leg[key], 0, 8, 3, 11, boot)
        _face_rect(c, leg[key], 0, 8, 3, 8, _mix(boot, (255, 255, 255, 255), 0.2))
    _face_rect(c, leg["bottom"], 0, 0, 3, 3, boot)
    return c


# ---- machine tag (64x64, client/renderer/MachineTagModel.java) ----
def gen_machine_tag_sheet() -> Canvas:
    """The label that turns over a tagged machine, its ring, its cog and its three lights."""
    c = Canvas(ENTITY_SIZE)
    rng = rng_for("machine_tag_sheet")
    plate = [HULL_TAG, _mix(HULL_TAG, H_MID, 0.25), _mix(HULL_TAG, INK, 0.12)]
    label = _cube(c, 0, 0, 8, 8, 1, plate, rng)
    for key in ("front", "back"):
        _edges(c, label[key], _mix(HULL_TAG, H_LIGHT, 0.2), H_DARK)
        _face_rect(c, label[key], 0, 0, 0, 7, H_MID)
        _face_rect(c, label[key], 7, 0, 7, 7, H_MID)
    _cube(c, 0, 10, 6, 1, 1, [H_MID, HULL_TAG], rng)
    for (u, v, w, h, d) in ((20, 0, 4, 4, 2), (32, 0, 2, 6, 2), (20, 8, 6, 2, 2)):
        _cube(c, u, v, w, h, d, [HAB_LIGHT, _lighten(HAB_LIGHT, 10)], rng)
    hub = _faces(20, 0, 4, 4, 2)
    for key in ("front", "back"):
        _face_rect(c, hub[key], 1, 1, 2, 2, INK)
    _cube(c, 0, 14, 3, 1, 1, [AMBER, _lighten(AMBER, 12)], rng)
    _cube(c, 10, 14, 1, 2, 1, [AMBER, _lighten(AMBER, 12)], rng)
    for i, colour in enumerate((H_MID, GREEN, AMBER)):
        lamp = _cube(c, 8 * i, 20, 2, 2, 2, [colour if i == 0 else glow(colour)], rng)
        if i:
            for key in ("front", "back"):
                _face_rect(c, lamp[key], 1, 1, 1, 1, colour)
    return c


# ---- tour pin and pennant (64x64, client/renderer/TourMarkerModel.java) ----
def gen_tour_marker_sheet() -> Canvas:
    """The pin over what a guide shows (amber, a white window on each side) and the guide's pennant."""
    c = Canvas(ENTITY_SIZE)
    rng = rng_for("tour_marker_sheet")
    amber = [AMBER, _lighten(AMBER, 10), _mix(AMBER, INK, 0.08)]
    light = (255, 244, 214, 255)
    head = _cube(c, 0, 0, 7, 7, 7, amber, rng)
    for key in ("front", "back", "left", "right"):
        _edges(c, head[key], _lighten(AMBER, 40), _mix(AMBER, INK, 0.45))
        _face_rect(c, head[key], 2, 1, 4, 5, light)                # the window
        _face_rect(c, head[key], 1, 2, 5, 4, light)
        _face_rect(c, head[key], 3, 2, 3, 4, H_DARK)               # an "i" in it
    _cube(c, 28, 0, 5, 2, 5, [H_MID, HULL_TAG], rng)
    _cube(c, 0, 14, 4, 3, 4, [_mix(AMBER, INK, 0.15), _mix(AMBER, INK, 0.25)], rng)
    _cube(c, 16, 14, 2, 2, 2, [_mix(AMBER, INK, 0.45)], rng)
    _cube(c, 60, 0, 1, 28, 1, [H_MID, HULL_TAG], rng)              # pole
    _cube(c, 0, 22, 2, 2, 2, amber, rng)                           # its knob
    _cube(c, 0, 26, 4, 2, 2, [H_DARK, H_MID], rng)                 # the strap it sits in
    cloth = [AMBER, _lighten(AMBER, 8), _mix(AMBER, INK, 0.08)]
    field = _cube(c, 28, 8, 8, 8, 1, cloth, rng)
    for key in ("front", "back"):
        _face_rect(c, field[key], 0, 0, 7, 0, _lighten(AMBER, 30))
        _face_rect(c, field[key], 0, 7, 7, 7, _mix(AMBER, INK, 0.35))
        _face_rect(c, field[key], 3, 2, 4, 5, light)               # a white cross of ways
        _face_rect(c, field[key], 2, 3, 5, 4, light)
    _cube(c, 46, 8, 4, 3, 1, cloth, rng)
    return c


# ---- trade cart (128x128, client/renderer/TradeCartModel.java) ----
CART_SIZE = 128
CANVAS_CLOTH = [(150, 132, 98, 255), (162, 143, 107, 255), (140, 122, 90, 255)]
CANVAS_SHADE: Colour = (104, 88, 63, 255)
TYRE: Colour = (24, 25, 28, 255)
TYRE_LIGHT: Colour = (58, 61, 67, 255)


def _cube(c: Canvas, u: int, v: int, w: int, h: int, d: int, palette, rng: random.Random) -> dict:
    """Fills a cube's six faces with a palette, lit from above, and returns its faces."""
    faces = _faces(u, v, w, h, d)
    for key, face in faces.items():
        shades = palette
        if key == "top":
            shades = [_lighten(shade, 12) for shade in palette]
        elif key == "bottom":
            shades = [_mix(shade, INK, 0.45) for shade in palette]
        _fill_face(c, face, shades, rng)
    return faces


def _edges(c: Canvas, face, light: Colour, dark: Colour) -> None:
    _, _, w, h = face
    _face_rect(c, face, 0, 0, w - 1, 0, light)
    _face_rect(c, face, 0, h - 1, w - 1, h - 1, dark)


def _cart_crate(c: Canvas, faces: dict, accent: Colour) -> None:
    """The storage crate's look at the cart's scale: lid band, seam, brackets, latch."""
    for key in ("front", "back", "left", "right"):
        face = faces[key]
        _, _, w, h = face
        _face_rect(c, face, 0, 0, w - 1, 0, H_LIGHT)
        _face_rect(c, face, 0, 1, w - 1, 1, H_MID)
        _face_rect(c, face, 0, 2, w - 1, 2, INK)
        _face_rect(c, face, 0, h - 1, w - 1, h - 1, H_DARK)
        _face_rect(c, face, 0, 3, 0, h - 1, H_MID)
        _face_rect(c, face, w - 1, 3, w - 1, h - 1, H_MID)
        mid = w // 2
        _face_rect(c, face, mid - 1, 1, mid, 3, accent)
        _face_rect(c, face, mid - 1, 1, mid - 1, 1, glow(accent))
        if h > 6:
            _face_rect(c, face, 2, h - 3, w - 3, h - 3, _mix(accent, H_DARK, 0.6))
    face = faces["top"]
    _, _, w, d = face
    c.outline(face[0], face[1], face[0] + w - 1, face[1] + d - 1, H_MID)
    _face_rect(c, face, w // 2 - 1, 0, w // 2, d - 1, _mix(accent, H_DARK, 0.3))
    _face_rect(c, face, w // 2 - 1, d // 2 - 1, w // 2, d // 2, glow(accent))


def _wheel_pixel(y: int, z: int) -> Colour:
    """One pixel of the wheel's side; both run 0 to 11."""
    dy, dz = y - 5.5, z - 5.5
    r = (dy * dy + dz * dz) ** 0.5
    if r > 6.3:
        return CLEAR
    if r > 4.9:
        return TYRE_LIGHT if (y + z) % 4 == 0 else TYRE
    if r > 3.9:
        return H_LIGHT if dy < 0 else H_MID
    if r < 1.6:
        return AMBER
    if abs(abs(dy) - abs(dz)) < 0.8 or min(abs(dy), abs(dz)) < 0.6:
        return H_MID
    return TROUGH


def gen_trade_cart() -> Canvas:
    """The colony handcart, its cargo, and the backpack an expedition carries."""
    c = Canvas(CART_SIZE)
    rng = rng_for("trade_cart")
    plank = [_mix(shade, AMBER, 0.28) for shade in (HULL[3], H_MID, HULL[1])]
    steel = [HULL[3], H_MID, HULL[1]]

    bed = _cube(c, 0, 0, 14, 2, 20, plank, rng)
    for x in (3, 7, 10):                             # floor boards
        _face_rect(c, bed["top"], x, 0, x, 19, _mix(plank[2], INK, 0.4))
    for y in (5, 14):
        _face_rect(c, bed["top"], 0, y, 13, y, H_LIGHT)
    for key in ("left", "right", "front", "back"):
        _edges(c, bed[key], H_LIGHT, H_DARK)
    side = _cube(c, 0, 22, 1, 6, 20, plank, rng)
    for key in ("left", "right"):
        _edges(c, side[key], H_LIGHT, H_DARK)
        _face_rect(c, side[key], 0, 3, 19, 3, _mix(plank[2], INK, 0.45))
        for x in (0, 6, 13, 19):                     # stakes
            _face_rect(c, side[key], x, 0, x, 5, H_MID)
            _face_rect(c, side[key], x, 1, x, 1, H_LIGHT)
        _face_rect(c, side[key], 8, 1, 11, 2, deep(CYAN))   # the colony's mark
        _face_rect(c, side[key], 8, 1, 11, 1, CYAN)
    board = _cube(c, 70, 0, 14, 4, 1, plank, rng)
    for key in ("front", "back"):
        _edges(c, board[key], H_LIGHT, H_DARK)
        for x in (0, 13):
            _face_rect(c, board[key], x, 0, x, 3, H_MID)
        for x in range(2, 12):                       # hazard stripe
            _face_rect(c, board[key], x, 2, x, 2, AMBER if (x // 2) % 2 else INK)
    _cube(c, 70, 6, 18, 1, 1, steel, rng)
    _cube(c, 70, 9, 1, 2, 2, steel, rng)
    _cube(c, 80, 9, 1, 5, 1, steel, rng)
    shaft = _cube(c, 44, 22, 1, 1, 20, [HAB[0], HAB[2]], rng)
    for face in shaft.values():
        if face[2] == 20:
            _face_rect(c, face, 0, 0, 3, 0, AMBER)
            _face_rect(c, face, 16, 0, 19, 0, AMBER)
    _cube(c, 70, 15, 10, 1, 1, [HAB[0], HAB[1]], rng)

    # Wheels: three boxes that all take their pixels from the same round face.
    for (u, v, h, d) in ((0, 48, 6, 12), (28, 48, 12, 6), (44, 48, 10, 10)):
        faces = _faces(u, v, 2, h, d)
        for key in ("front", "back", "top", "bottom"):
            fx, fy, fw, fh = faces[key]
            for y in range(fh):
                c.rect(fx, fy + y, fx + fw - 1, fy + y, TYRE_LIGHT if y % 3 == 0 else TYRE)
        for key in ("left", "right"):
            fx, fy, fw, fh = faces[key]
            for y in range(fh):
                for z in range(fw):
                    c.set(fx + z, fy + y, _wheel_pixel(y + (12 - h) // 2, z + (12 - d) // 2))
    hub = _cube(c, 68, 48, 3, 2, 2, [AMBER, _mix(AMBER, H_DARK, 0.2)], rng)
    for key in ("left", "right"):
        _face_rect(c, hub[key], 0, 0, 0, 0, glow(CYAN))
        _face_rect(c, hub[key], 1, 1, 1, 1, CYAN)

    _cube(c, 110, 0, 1, 8, 1, [H_MID, H_LIGHT], rng)
    lamp = _cube(c, 114, 0, 3, 3, 3, [CYAN], rng)
    for key in ("front", "back", "left", "right"):
        _face_rect(c, lamp[key], 0, 0, 2, 0, H_LIGHT)
        _face_rect(c, lamp[key], 1, 1, 1, 1, glow(CYAN))
        _face_rect(c, lamp[key], 0, 2, 2, 2, H_MID)
    _fill_face(c, lamp["top"], [H_LIGHT, H_MID], rng)
    _cube(c, 110, 10, 1, 16, 1, [H_MID, H_LIGHT], rng)
    for key in ("left", "right"):                    # the pennant: a swallowtail with a cyan bar
        fx, fy, fw, fh = _faces(100, 28, 0, 5, 9)[key]
        for y in range(fh):
            for x in range(fw):
                along = x if key == "left" else fw - 1 - x
                if along >= 7 and y == 2 or along == 8 and y in (1, 3):
                    continue
                shade = AMBER if y in (0, 1) else _mix(AMBER, H_DARK, 0.18)
                c.set(fx + x, fy + y, CYAN if y == 2 and along > 0 else shade)

    # Cargo.
    crate = [_mix(shade, AMBER, 0.14) for shade in (HULL[0], HULL[1], HULL[3])]
    _cart_crate(c, _cube(c, 0, 70, 9, 8, 8, crate, rng), AMBER)
    _cart_crate(c, _cube(c, 34, 70, 11, 7, 8, crate, rng), GREEN)
    _cart_crate(c, _cube(c, 0, 90, 7, 6, 6, crate, rng), VIOLET)
    sack = _cube(c, 96, 70, 4, 5, 5, CANVAS_CLOTH, rng)
    for key in ("front", "back", "left", "right"):
        w = sack[key][2]
        _face_rect(c, sack[key], 0, 1, w - 1, 1, CANVAS_SHADE)
        _face_rect(c, sack[key], 1, 3, 2, 3, _mix(CANVAS_CLOTH[0], GREEN, 0.4))
    parcel = _cube(c, 26, 90, 4, 3, 6, [HAB[0], HAB[1], HAB[3]], rng)
    for key in ("left", "right", "top"):
        fx, fy, fw, fh = parcel[key]
        c.rect(fx, fy + fh // 2, fx + fw - 1, fy + fh // 2, OXY)

    # Backpack: a framed canvas pack, bedroll on top, a pocket with a status light.
    pack = _cube(c, 48, 90, 9, 12, 5, CANVAS_CLOTH, rng)
    for key in ("front", "back", "left", "right"):
        w = pack[key][2]
        _face_rect(c, pack[key], 0, 0, w - 1, 2, _mix(AMBER, CANVAS_SHADE, 0.45))   # flap
        _face_rect(c, pack[key], 0, 3, w - 1, 3, CANVAS_SHADE)
        _face_rect(c, pack[key], 0, 11, w - 1, 11, SUIT_DARK)
    for x in (1, 7):                                 # straps with buckles
        _face_rect(c, pack["back"], x, 0, x, 10, SUIT_DARK)
        _face_rect(c, pack["back"], x, 3, x, 3, H_LIGHT)
    roll = _cube(c, 76, 90, 11, 3, 3, [SUIT[0], SUIT[1], SUIT[2]], rng)
    for key in ("front", "back", "top", "bottom"):
        fx, fy, fw, fh = roll[key]
        for x in (2, 8):
            c.rect(fx + x, fy, fx + x, fy + fh - 1, AMBER)
    for key in ("left", "right"):
        _face_rect(c, roll[key], 1, 1, 1, 1, SUIT_LIGHT)
    pocket = _cube(c, 76, 97, 6, 5, 2, CANVAS_CLOTH, rng)
    _face_rect(c, pocket["back"], 0, 1, 5, 1, CANVAS_SHADE)
    _face_rect(c, pocket["back"], 2, 3, 3, 3, CYAN)
    bottle = _cube(c, 94, 97, 2, 6, 2, [(150, 164, 180, 255), (136, 150, 168, 255)], rng)
    for key in ("front", "back", "left", "right"):
        _face_rect(c, bottle[key], 0, 0, 1, 0, H_MID)
        _face_rect(c, bottle[key], 0, 2, 1, 3, OXY)
    lantern = _cube(c, 104, 90, 3, 5, 3, [AMBER], rng)
    for key in ("front", "back", "left", "right"):
        _face_rect(c, lantern[key], 0, 0, 2, 1, H_MID)
        _face_rect(c, lantern[key], 1, 2, 1, 3, glow(AMBER))
        _face_rect(c, lantern[key], 0, 4, 2, 4, H_MID)
    _fill_face(c, lantern["top"], [H_LIGHT], rng)
    return c


# ---- tram (256x256, client/renderer/TramModel.java) ----
TRAM_SIZE = 256
TRAM_BODY = [(206, 212, 214, 255), (212, 218, 220, 255), (199, 206, 209, 255)]
TRAM_SHADE: Colour = (150, 161, 170, 255)
LAMP_WARM: Colour = (255, 232, 170, 255)


def _boards(c: Canvas, face, across: bool, rng: random.Random, width: int = 4) -> None:
    """Planks on a face, lying across it or along it."""
    fx, fy, fw, fh = face
    for a in range(fh if across else fw):
        if a % width == 0:
            shade = rng.choice(SHOP_WOOD)
        for b in range(fw if across else fh):
            tone = SHOP_SEAM if a % width == width - 1 else _mix(shade, rng.choice(SHOP_WOOD), 0.35)
            c.set(fx + (b if across else a), fy + (a if across else b), tone)


def _tram_panel(c: Canvas, face) -> None:
    """A side of the body: pale enamel, the cyan line with its amber pinstripe, a dark foot."""
    _, _, w, h = face
    _face_rect(c, face, 0, 0, w - 1, 0, AMBER)
    _face_rect(c, face, 0, 1, w - 1, 1, _lighten(TRAM_BODY[1], 16))
    _face_rect(c, face, 0, h - 5, w - 1, h - 4, deep(CYAN))
    _face_rect(c, face, 0, h - 5, w - 1, h - 5, CYAN)
    _face_rect(c, face, 0, h - 2, w - 1, h - 1, HULL[3])
    _face_rect(c, face, 0, h - 2, w - 1, h - 2, H_MID)
    for x in (0, w - 1):
        _face_rect(c, face, x, 1, x, h - 3, TRAM_SHADE)


def gen_tram() -> Canvas:
    """The colony's tram car, the same at both ends."""
    c = Canvas(TRAM_SIZE)
    rng = rng_for("tram")
    steel = [HULL[3], H_MID, HULL[1]]

    floor = _cube(c, 0, 0, 22, 2, 60, steel, rng)
    _boards(c, floor["top"], False, rng)
    for key in ("left", "right", "front", "back"):
        _edges(c, floor[key], AMBER if key in ("left", "right") else H_LIGHT, H_DARK)
    for start in (10, 39):                           # worn steps in the doorways
        _face_rect(c, floor["top"], 0, start, 1, start + 10, H_LIGHT)
        _face_rect(c, floor["top"], 20, start, 21, start + 10, H_LIGHT)
    frame = _cube(c, 0, 64, 6, 2, 50, [HULL[0], HULL[2]], rng)
    for key in ("left", "right"):
        for x in range(2, 50, 6):
            _face_rect(c, frame[key], x, 0, x, 0, H_MID)
    for (u, d) in ((0, 18), (40, 10)):
        side = _cube(c, u, 120, 1, 8, d, TRAM_BODY, rng)
        for key in ("left", "right"):
            _tram_panel(c, side[key])
        for key in ("front", "back"):
            _fill_face(c, side[key], [TRAM_SHADE], rng)
        _fill_face(c, side["top"], [AMBER], rng)
    _cube(c, 64, 120, 1, 18, 1, [AMBER, _mix(AMBER, H_DARK, 0.15)], rng)

    roof = _cube(c, 0, 148, 24, 2, 64, [HULL[1], HULL[3]], rng)
    for key in ("left", "right", "front", "back"):
        w = roof[key][2]
        _face_rect(c, roof[key], 0, 0, w - 1, 0, AMBER)
        _face_rect(c, roof[key], 0, 1, w - 1, 1, deep(CYAN))
        for x in range(2, w, 6):
            _face_rect(c, roof[key], x, 1, x + 1, 1, glow(CYAN))
    for y in range(7, 64, 8):
        _face_rect(c, roof["top"], 0, y, 23, y, H_DARK)
    _face_rect(c, roof["top"], 0, 0, 0, 63, H_MID)
    _face_rect(c, roof["top"], 23, 0, 23, 63, H_MID)
    _boards(c, roof["bottom"], True, rng, 8)
    upper = _cube(c, 120, 64, 14, 2, 50, [HULL[3], H_MID], rng)
    for key in ("left", "right", "front", "back"):
        w = upper[key][2]
        _face_rect(c, upper[key], 0, 0, w - 1, 0, H_LIGHT)
        for x in range(1, w - 3, 5):                 # skylights
            _face_rect(c, upper[key], x, 1, x + 3, 1, _mix(CYAN, HAB_LIGHT, 0.4))
    for y in (9, 24, 39):                            # roof vents
        _face_rect(c, upper["top"], 4, y, 9, y + 3, HULL[0])
        _face_rect(c, upper["top"], 4, y + 1, 9, y + 1, H_LIGHT)
        _face_rect(c, upper["top"], 4, y + 3, 9, y + 3, H_LIGHT)
    _cube(c, 72, 120, 2, 1, 12, [LAMP_WARM], rng)

    for (u, v, h, d) in ((100, 120, 4, 16), (172, 134, 4, 8)):
        bench = _cube(c, u, v, 20, h, d, [SHOP_WOOD[0], SHOP_WOOD[2]], rng)
        _boards(c, bench["top"], True, rng, 4)
        for key in ("front", "back", "left", "right"):
            w = bench[key][2]
            _face_rect(c, bench[key], 0, 0, w - 1, 0, SHOP_LIGHT)
            _face_rect(c, bench[key], 0, 1, w - 1, 3, HULL[1])
            for x in range(1, w, 6):
                _face_rect(c, bench[key], x, 1, x, 3, H_MID)
    rest = _cube(c, 172, 120, 20, 10, 2, SHOP_WOOD, rng)
    for key in ("front", "back"):
        _boards(c, rest[key], True, rng, 4)
        _face_rect(c, rest[key], 0, 0, 19, 0, SHOP_LIGHT)
        for x in (1, 9, 10, 18):
            _face_rect(c, rest[key], x, 0, x, 9, H_MID)
    _fill_face(c, rest["top"], [AMBER], rng)

    apron = _cube(c, 0, 216, 22, 12, 1, TRAM_BODY, rng)
    for key in ("front", "back"):
        _tram_panel(c, apron[key])
    _face_rect(c, apron["front"], 8, 1, 13, 7, TRAM_SHADE)     # the lamp's seat
    for x in (2, 18):                                # tail lights
        _face_rect(c, apron["front"], x, 3, x + 1, 4, glow(AMBER))
        _face_rect(c, apron["front"], x, 5, x + 1, 5, AMBER)
    window = _cube(c, 48, 216, 22, 14, 1, [HULL[3], H_MID], rng)
    for key in ("front", "back"):
        face = window[key]
        _face_rect(c, face, 2, 2, 19, 12, CLEAR)
        _face_rect(c, face, 10, 2, 11, 12, H_MID)
        _face_rect(c, face, 0, 0, 21, 0, AMBER)
        _face_rect(c, face, 0, 13, 21, 13, H_LIGHT)
        for (x, y) in ((4, 5), (5, 4), (6, 3), (14, 6), (15, 5), (16, 4), (17, 3)):
            _face_rect(c, face, x, y, x, y, (214, 236, 242, 255))      # a glint of glass
    for key in ("top", "bottom", "left", "right"):
        _fill_face(c, window[key], [H_MID], rng)
    lamp = _cube(c, 96, 216, 5, 5, 1, [H_LIGHT, H_MID], rng)
    _face_rect(c, lamp["front"], 1, 1, 3, 3, LAMP_WARM)
    _face_rect(c, lamp["front"], 2, 2, 2, 2, (255, 250, 226, 255))
    sign = _cube(c, 110, 216, 14, 3, 2, [HULL[0], INK], rng)
    for key in ("front", "back"):
        for x in (1, 2, 4, 5, 6, 8, 10, 11, 12):
            _face_rect(c, sign[key], x, 1, x, 1, glow(AMBER))
    _fill_face(c, sign["top"], [H_MID], rng)
    bumper = _cube(c, 144, 216, 16, 2, 2, [H_MID, HULL[3]], rng)
    for x in range(16):
        _face_rect(c, bumper["front"], x, 0, x, 1, AMBER if (x // 2) % 2 else INK)

    for (u, h, d) in ((184, 6, 4), (198, 4, 6)):
        wheel = _cube(c, u, 216, 2, h, d, [TYRE_LIGHT, RAIL_SIDE], rng)
        for key in ("left", "right"):
            _fill_face(c, wheel[key], [RAIL_SIDE], rng)
            _face_rect(c, wheel[key], 1, 1, d - 2, h - 2, HULL[1])
            _face_rect(c, wheel[key], d // 2 - 1, h // 2 - 1, d // 2, h // 2, AMBER)
            _face_rect(c, wheel[key], d // 2, 0, d // 2, 0, RAIL_TOP)
    _cube(c, 184, 228, 8, 1, 1, steel, rng)


# ---- deep mine (256x128 and 128x64, client/renderer/MineLiftModel.java and OreCartModel.java) ----
def _strake(c: Canvas, face, every: int, across: bool, tone: Colour) -> None:
    """Dark joints between the boards of a face."""
    _, _, w, h = face
    for i in range(every - 1, (w if across else h) - 1, every):
        if across:
            _face_rect(c, face, i, 0, i, h - 1, tone)
        else:
            _face_rect(c, face, 0, i, w - 1, i, tone)


def gen_mine_lift() -> Canvas:
    """The cage: pit timber, iron at the corners, a lantern under the roof."""
    c = Canvas(256, 128)
    rng = rng_for("mine_lift")
    iron = [_mix(H_MID, HAB[1], 0.4), _mix(H_MID, HAB[1], 0.6), _mix(H_MID, HAB[2], 0.5)]
    for v in (0, 40):
        slab = _cube(c, 0, v, 36, 2, 36, PIT_WOOD, rng)
        for key in ("top", "bottom"):
            _strake(c, slab[key], 6, True, PIT_SEAM)
            for y in (4, 31):                        # cross battens, nailed to every board
                _face_rect(c, slab[key], 0, y, 35, y, _mix(PIT_WOOD[2], PIT_SEAM, 0.5))
                for x in range(2, 36, 6):
                    _face_rect(c, slab[key], x, y, x, y, HAB_LIGHT)
            c.outline(slab[key][0], slab[key][1], slab[key][0] + 35, slab[key][1] + 35, iron[0])
        for key in ("front", "back", "left", "right"):
            _edges(c, slab[key], HAB_LIGHT, iron[2])
            for x in range(0, 36):
                _face_rect(c, slab[key], x, 1, x, 1, AMBER if (x // 3) % 2 else INK)
    post = _cube(c, 240, 0, 2, 36, 2, iron, rng)
    for key in ("front", "back", "left", "right"):
        _face_rect(c, post[key], 0, 0, 0, 35, HAB_LIGHT)
        for y in range(3, 36, 8):
            _face_rect(c, post[key], 1, y, 1, y, INK)
    for (u, v, w, h, d) in ((146, 22, 32, 2, 2), (68, 80, 2, 2, 32), (138, 80, 1, 2, 32)):
        rail = _cube(c, u, v, w, h, d, iron, rng)
        for key in ("front", "back", "left", "right"):
            _edges(c, rail[key], HAB_LIGHT, iron[2])
    wall = _cube(c, 0, 80, 1, 8, 32, PIT_WOOD, rng)
    for key in ("left", "right"):
        _strake(c, wall[key], 4, False, PIT_SEAM)
        for x in (0, 15, 16, 31):
            _face_rect(c, wall[key], x, 0, x, 7, iron[1])
        _face_rect(c, wall[key], 7, 2, 8, 5, deep(CYAN))
        _face_rect(c, wall[key], 7, 2, 8, 2, CYAN)
        _face_rect(c, wall[key], 23, 2, 24, 5, deep(CYAN))
        _face_rect(c, wall[key], 23, 2, 24, 2, CYAN)
    bench = _cube(c, 146, 28, 7, 2, 28, [_lighten(shade, 14) for shade in PIT_WOOD], rng)
    _face_rect(c, bench["top"], 3, 0, 3, 27, PIT_SEAM)
    for key in ("front", "back", "left", "right"):
        _edges(c, bench[key], PIT_LIGHT, PIT_SEAM)
    shoe = _cube(c, 206, 8, 2, 6, 4, iron, rng)
    for key in ("left", "right"):
        _face_rect(c, shoe[key], 1, 1, 2, 4, AMBER)
    yoke = _cube(c, 146, 0, 36, 3, 3, iron, rng)
    for key in ("front", "back"):
        _edges(c, yoke[key], HAB_LIGHT, iron[2])
        for x in range(2, 35, 4):
            _face_rect(c, yoke[key], x, 1, x, 1, INK)
    drum = _cube(c, 146, 8, 2, 6, 6, iron, rng)
    for key in ("left", "right"):
        _face_rect(c, drum[key], 1, 1, 4, 4, AMBER)
        _face_rect(c, drum[key], 2, 2, 3, 3, INK)
    lamp = _cube(c, 164, 8, 4, 5, 4, [(255, 224, 140, 255), (255, 214, 120, 255)], rng)
    for key in ("front", "back", "left", "right"):
        _face_rect(c, lamp[key], 0, 0, 3, 0, iron[0])
        _face_rect(c, lamp[key], 0, 4, 3, 4, iron[2])
        _face_rect(c, lamp[key], 1, 2, 2, 2, (255, 246, 210, 255))
    _fill_face(c, lamp["top"], iron, rng)
    _cube(c, 182, 8, 2, 2, 2, iron, rng)
    rope = _cube(c, 192, 8, 1, 16, 1, [(66, 70, 78, 255), (74, 79, 88, 255)], rng)
    for key in ("front", "left"):
        _face_rect(c, rope[key], 0, 0, 0, 15, (92, 98, 108, 255))
    return c


def gen_ore_cart() -> Canvas:
    """A riveted tub, its wheels and a heap of stone with ore in it."""
    c = Canvas(128, 64)
    rng = rng_for("ore_cart")
    iron = [_mix(H_MID, HAB[1], 0.25), _mix(H_MID, HAB[1], 0.4), HULL[3]]
    bed = _cube(c, 0, 0, 10, 2, 14, [PIT_WOOD[2], PIT_WOOD[0]], rng)
    for key in ("front", "back", "left", "right"):
        _edges(c, bed[key], PIT_LIGHT, PIT_SEAM)
    for (u, v, w, h, d) in ((0, 16, 1, 9, 16), (34, 16, 12, 9, 1)):
        wall = _cube(c, u, v, w, h, d, iron, rng)
        for key in ("front", "back", "left", "right"):
            _, _, fw, fh = wall[key]
            _edges(c, wall[key], HAB_LIGHT, INK)
            if fw > 4:
                _face_rect(c, wall[key], 0, 1, fw - 1, 1, AMBER)
                for x in (0, fw // 2, fw - 1):
                    _face_rect(c, wall[key], x, 2, x, fh - 2, HULL[1])
                for x in range(2, fw, 4):
                    _face_rect(c, wall[key], x, fh - 3, x, fh - 3, H_LIGHT)
        _fill_face(c, wall["top"], [HAB_LIGHT], rng)
    _cube(c, 74, 0, 10, 1, 2, [HAB_LIGHT, HAB[3]], rng)
    _cube(c, 74, 4, 4, 2, 2, [PIT_WOOD[1], PIT_WOOD[3]], rng)
    for (u, v, w, h, d) in ((0, 42, 12, 4, 14), (52, 42, 8, 2, 9)):
        heap = _cube(c, u, v, w, h, d, ROCK, rng)
        for face in heap.values():
            _, _, fw, fh = face
            for _ in range(max(1, fw * fh // 12)):
                x, y = rng.randrange(fw), rng.randrange(fh)
                colour = rng.choice((AMBER, CYAN, CYAN, (196, 130, 96, 255)))
                _face_rect(c, face, x, y, x, y, colour)
                if x + 1 < fw:
                    _face_rect(c, face, x + 1, y, x + 1, y, glow(colour))
                if y + 1 < fh:
                    _face_rect(c, face, x, y + 1, x, y + 1, INK)
    _cube(c, 48, 0, 10, 1, 1, iron, rng)
    wheel = _cube(c, 48, 4, 1, 4, 4, [HAB[1], HAB[2]], rng)
    for key in ("left", "right"):
        _face_rect(c, wheel[key], 0, 0, 3, 3, H_MID)
        for (x, y) in ((1, 0), (2, 0), (0, 1), (0, 2), (3, 1), (3, 2), (1, 3), (2, 3)):
            _face_rect(c, wheel[key], x, y, x, y, HAB_LIGHT)
        _face_rect(c, wheel[key], 1, 1, 1, 1, AMBER)
    return c


# --- registry of painters -------------------------------------------------

BLOCK_MOTIFS = {
    "colony_beacon": gen_colony_beacon,
    "colony_beacon_trim": gen_colony_beacon_trim,
    "colony_beacon_gold": gen_colony_beacon_gold,
    "colony_beacon_glow_calm": gen_colony_beacon_glow_calm,
    "colony_beacon_glow_help": gen_colony_beacon_glow_help,
    "colony_beacon_glow_alarm": gen_colony_beacon_glow_alarm,
    "outpost_beacon": gen_outpost_beacon,
    "oxygen_generator": gen_oxygen_generator,
    "colony_depot": gen_colony_depot,
    "storage_crate_side": gen_storage_crate_side,
    "storage_crate_top": gen_storage_crate_top,
    "storage_crate_bottom": gen_storage_crate_bottom,
    "research_station": gen_research_station,
    "farm_station": gen_farm_station,
    "hydroponics_station": gen_hydroponics_station,
    "refinery_station": gen_refinery_station,
    "fabricator_station": gen_fabricator_station,
    "habitat_pod": gen_habitat_pod,
    "habitat_module": gen_habitat_module,
    "habitat_block": gen_habitat_block,
    "needs_board": gen_needs_board,
    "gratitude_cache": gen_gratitude_cache,
    "planning_table": gen_planning_table,
    "order_board_front": gen_order_board_front,
    "order_board_back": gen_order_board_back,
    "order_board_post": gen_order_board_post,
    "pickup_counter_top": gen_pickup_counter_top,
    "pickup_counter_front": gen_pickup_counter_front,
    "pickup_counter_side": gen_pickup_counter_side,
    "pickup_counter_back": gen_pickup_counter_back,
    "tram_track": gen_tram_track,
    "tram_track_curve": gen_tram_track_curve,
    "tram_track_side": gen_tram_track_side,
    "tram_stop_sign": gen_tram_stop_sign,
    "tram_stop_post": gen_tram_stop_post,
    "colony_gate_iron": gen_colony_gate_iron,
    "colony_gate_beam": gen_colony_gate_beam,
    "alarm_bell_post": gen_alarm_bell_post,
    "alarm_bell_bronze": gen_alarm_bell_bronze,
    "alarm_bell_lamp_off": gen_alarm_bell_lamp_off,
    "alarm_bell_lamp_on": gen_alarm_bell_lamp_on,
    "alloy_wall": gen_alloy_wall,
    "alloy_wall_top": gen_alloy_wall_top,
    "trade_dock_deck": gen_trade_dock_deck,
    "trade_dock_side": gen_trade_dock_side,
    "trade_dock_frame": gen_trade_dock_frame,
    "trade_dock_scale": gen_trade_dock_scale,
    "trade_dock_cargo": gen_trade_dock_cargo,
    "mine_timber": gen_mine_timber,
    "mine_post": gen_mine_post,
    "mine_iron": gen_mine_iron,
    "mine_lamp": gen_mine_lamp,
    "mine_desk_top": gen_mine_desk_top,
    "mine_desk_map": gen_mine_desk_map,
    "mine_desk_front": gen_mine_desk_front,
    "mine_desk_side": gen_mine_desk_side,
    "school_board_front": gen_school_board_front,
    "school_board_side": gen_school_board_side,
    "school_board_frame": gen_school_board_frame,
    "reception_desk_front": gen_reception_desk_front,
    "reception_desk_side": gen_reception_desk_side,
    "reception_desk_back": gen_reception_desk_back,
    "reception_desk_top": gen_reception_desk_top,
    "reception_desk_book": gen_reception_desk_book,
}

ITEM_MOTIFS = {
    "colony_planner": gen_colony_planner,
    "machine_tag": gen_machine_tag,
    "design_book": gen_design_book,
    "thank_you_note": gen_thank_you_note,
}

ENTITY_MOTIFS = {
    "colonist": gen_colonist,
    "visitor_traveller": lambda: gen_visitor("traveller"),
    "visitor_merchant": lambda: gen_visitor("merchant"),
    "visitor_scholar": lambda: gen_visitor("scholar"),
    "visitor_artisan": lambda: gen_visitor("artisan"),
    "trade_cart": gen_trade_cart,
    "tram": gen_tram,


    "mine_lift": gen_mine_lift,
    "ore_cart": gen_ore_cart,
    "machine_tag": gen_machine_tag_sheet,
    "tour_marker": gen_tour_marker_sheet,
}


# --- writing + coverage ---------------------------------------------------


def _save_block(data: bytes, path: str) -> None:
    """Writes a block texture through the shared Neroland finish. Pillow is needed only here."""
    from PIL import Image
    from neroland_style import save_block

    with Image.open(io.BytesIO(data)) as img:
        img.load()
        save_block(img, path)


def _write_set(motifs, folder: str, args) -> tuple:
    directory = DIRS[folder]
    os.makedirs(directory, exist_ok=True)
    written = 0
    skipped = 0
    for name, motif in sorted(motifs.items()):
        PAINTED[folder].add(name)
        path = os.path.join(directory, name + ".png")
        if os.path.exists(path) and not args.force:
            skipped += 1
            continue
        if args.list:
            print("would write " + os.path.relpath(path, REPO_ROOT))
            written += 1
            continue
        data = motif().to_png()
        if folder == "block":
            _save_block(data, path)
        else:
            with open(path, "wb") as handle:
                handle.write(data)
        print("wrote " + os.path.relpath(path, REPO_ROOT).replace("\\", "/"))
        written += 1
    return written, skipped


_TEXTURE_REF = re.compile(r"^nerocolonies:(block|item)/([a-z0-9_/]+)$")
_ENTITY_REF = re.compile(r'"textures/entity/([a-z0-9_/]+)\.png"')


def _scan_json_refs() -> tuple:
    """Returns (texture refs, model refs) declared by the mod's own JSON assets.

    Texture refs are (folder, name) pairs from every `textures` block; model refs are the
    `nerocolonies:...` model ids named by blockstates and item definitions, so a model file that
    was never written is caught here rather than in game.
    """
    textures = set()
    models = set()

    def walk(node, in_textures: bool):
        if isinstance(node, dict):
            for key, value in node.items():
                walk(value, in_textures or key == "textures")
        elif isinstance(node, list):
            for value in node:
                walk(value, in_textures)
        elif isinstance(node, str):
            match = _TEXTURE_REF.match(node)
            if match and in_textures:
                textures.add((match.group(1), match.group(2)))

    for sub in ("models", "blockstates", "items"):
        base = os.path.join(_ASSETS, sub)
        for root, _dirs, files in os.walk(base):
            for filename in sorted(files):
                if not filename.endswith(".json"):
                    continue
                path = os.path.join(root, filename)
                with open(path, "r", encoding="utf-8") as handle:
                    data = json.load(handle)
                walk(data, False)
                if sub in ("blockstates", "items"):
                    _collect_models(data, models)
                elif isinstance(data, dict) and isinstance(data.get("parent"), str):
                    if data["parent"].startswith("nerocolonies:"):
                        models.add(data["parent"].split(":", 1)[1])
    return textures, models


def _collect_models(node, out: set) -> None:
    if isinstance(node, dict):
        for key, value in node.items():
            if key == "model" and isinstance(value, str) and value.startswith("nerocolonies:"):
                out.add(value.split(":", 1)[1])
            else:
                _collect_models(value, out)
    elif isinstance(node, list):
        for value in node:
            _collect_models(value, out)


def _scan_entity_refs() -> set:
    refs = set()
    for path in RENDERERS_JAVA:
        if os.path.exists(path):
            with open(path, "r", encoding="utf-8") as handle:
                text = handle.read()
                refs |= set(_ENTITY_REF.findall(text))
                if '"textures/entity/visitor_"' in text:       # one coat for each kind of visitor
                    refs |= {"visitor_" + kind for kind in VISITOR_LOOKS}
    return refs


def check_coverage(args) -> int:
    """Referenced vs painted vs on disk, in both directions. Returns a process exit code."""
    referenced, model_refs = _scan_json_refs()
    referenced |= {("entity", name) for name in _scan_entity_refs()}
    painted = {(folder, name) for folder, names in PAINTED.items() for name in names}

    problems = 0

    missing_models = sorted(m for m in model_refs
                            if not os.path.exists(os.path.join(_ASSETS, "models", m + ".json")))
    if missing_models:
        problems += 1
        print("BROKEN: model files referenced but absent: " + ", ".join(missing_models))

    unpainted = sorted(referenced - painted)
    if unpainted:
        problems += 1
        print("BROKEN: textures referenced with no painter: "
              + ", ".join("%s/%s" % ref for ref in unpainted))

    orphan_painters = sorted(painted - referenced)
    if orphan_painters:
        problems += 1
        print("ORPHAN: painters no model references: "
              + ", ".join("%s/%s" % ref for ref in orphan_painters))

    stray = []
    absent = []
    for folder, directory in DIRS.items():
        on_disk = set()
        if os.path.isdir(directory):
            on_disk = {f[:-4] for f in os.listdir(directory) if f.endswith(".png")}
        stray += sorted("%s/%s" % (folder, n) for n in on_disk - PAINTED[folder])
        if not args.list:
            for name in sorted(PAINTED[folder]):
                path = os.path.join(directory, name + ".png")
                if not os.path.exists(path) or os.path.getsize(path) == 0:
                    absent.append("%s/%s" % (folder, name))
    if stray:
        print("NOTICE: PNGs on disk with no painter (left untouched): " + ", ".join(stray))
    if absent:
        problems += 1
        print("BROKEN: painted textures missing or empty on disk: " + ", ".join(absent))

    print("coverage: %d referenced, %d painted, %d orphan painters, %d unpainted references"
          % (len(referenced), len(painted), len(orphan_painters), len(unpainted)))
    return 1 if problems else 0


def main(argv: list) -> int:
    parser = argparse.ArgumentParser(description="Generate NeroColonies placeholder textures.")
    parser.add_argument("--multiloader", action="store_true",
                        help="accepted for parity with the shared gradle task; has no effect")
    parser.add_argument("--force", action="store_true", help="overwrite existing textures")
    parser.add_argument("--list", action="store_true", help="report only, write nothing")
    args = parser.parse_args(argv)

    written = 0
    skipped = 0
    for motifs, folder in ((BLOCK_MOTIFS, "block"), (ITEM_MOTIFS, "item"),
                           (ENTITY_MOTIFS, "entity")):
        w, s = _write_set(motifs, folder, args)
        written += w
        skipped += s
    print("gen_textures: %d written, %d already present" % (written, skipped))
    return check_coverage(args)


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
