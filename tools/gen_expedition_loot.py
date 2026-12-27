#!/usr/bin/env python3
"""Writes the expedition loot tables in both formats (before Minecraft 26.3, and from 26.3 on).

Usage: python3 tools/gen_expedition_loot.py [--check]
Every table is rolled once per Neran of the party; `rare` is rolled at most once per expedition.
"""
import json
import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent / "common" / "src" / "main"
PATH = "data/nerocolonies/loot_table/expedition"
CORE = "nerolandcore:"

# table: (rolls min, rolls max, [(item, weight, min, max)])
TABLES = {
    "forage": (2, 3, [
        ("minecraft:oak_log", 20, 4, 10), ("minecraft:spruce_log", 14, 4, 10), ("minecraft:birch_log", 12, 4, 8),
        ("minecraft:sweet_berries", 14, 3, 8), ("minecraft:apple", 12, 2, 4), ("minecraft:pumpkin", 8, 1, 3),
        ("minecraft:honeycomb", 6, 1, 3), ("minecraft:string", 10, 2, 5), ("minecraft:leather", 10, 1, 4),
        ("minecraft:brown_mushroom", 7, 2, 4), ("minecraft:cocoa_beans", 5, 2, 5),
    ]),
    "prospect": (2, 3, [
        ("minecraft:coal", 20, 4, 10), ("minecraft:raw_iron", 20, 3, 7), ("minecraft:raw_copper", 16, 4, 10),
        ("minecraft:raw_gold", 8, 1, 4), ("minecraft:redstone", 10, 3, 8), ("minecraft:lapis_lazuli", 8, 3, 7),
        (CORE + "raw_nerosium", 8, 1, 3), (CORE + "raw_ferronickel", 7, 1, 3),
        ("minecraft:amethyst_shard", 6, 2, 5), ("minecraft:diamond", 2, 1, 1),
    ]),
    "survey": (1, 2, [
        ("minecraft:emerald", 14, 1, 4), ("minecraft:gold_ingot", 14, 2, 5), ("minecraft:ender_pearl", 10, 1, 2),
        ("minecraft:quartz", 12, 4, 10), ("minecraft:glowstone_dust", 10, 3, 8), ("minecraft:book", 10, 1, 3),
        (CORE + "nero_alloy_ingot", 10, 1, 3), (CORE + "raw_iridium", 5, 1, 2),
        ("minecraft:diamond", 5, 1, 2), ("minecraft:blaze_powder", 8, 1, 3),
    ]),
    "rare": (1, 1, [
        (CORE + "void_crystal", 14, 1, 2), (CORE + "starsteel_ingot", 14, 1, 3), (CORE + "iridium_ingot", 14, 1, 3),
        (CORE + "speed_module", 8, 1, 1), (CORE + "efficiency_module", 8, 1, 1), (CORE + "range_module", 6, 1, 1),
        (CORE + "capacity_module", 6, 1, 1), ("minecraft:netherite_scrap", 6, 1, 1),
        ("minecraft:totem_of_undying", 3, 1, 1), ("minecraft:heart_of_the_sea", 3, 1, 1),
        ("minecraft:golden_apple", 10, 1, 2), ("minecraft:name_tag", 8, 1, 1),
    ]),
}


def uniform(low, high):
    return low if low == high else {"type": "minecraft:uniform", "min": low, "max": high}


def table(rolls, new):
    low, high, items = rolls
    entries = []
    for item, weight, fewest, most in items:
        entry = {"type": "minecraft:item", "name": item, "weight": weight}
        if most > 1:
            if new:
                entry["modifier"] = {"type": "minecraft:set_count", "count": uniform(fewest, most)}
            else:
                entry["functions"] = [{"function": "minecraft:set_count", "count": uniform(fewest, most)}]
        entries.append(entry)
    return {"type": "minecraft:empty", "pools": [{"rolls": uniform(low, high), "entries": entries}]}


def main():
    drift = []
    for new, folder in ((False, "resources"), (True, "resources-26.3")):
        for name, rolls in TABLES.items():
            file = ROOT / folder / PATH / (name + ".json")
            text = json.dumps(table(rolls, new), indent=2) + "\n"
            if "--check" in sys.argv:
                if not file.is_file() or file.read_text(encoding="utf-8") != text:
                    drift.append(str(file.relative_to(ROOT)))
            else:
                file.parent.mkdir(parents=True, exist_ok=True)
                file.write_text(text, encoding="utf-8", newline="\n")
    for file in drift:
        print("out of date:", file)
    return 1 if drift else 0


if __name__ == "__main__":
    sys.exit(main())
