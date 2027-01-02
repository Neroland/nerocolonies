#!/usr/bin/env python3
"""Validate the NeroColonies blueprint JSON files.

Run from the repository root (``tools/gen_blueprints.py`` calls it automatically):

    python3 tools/check_blueprints.py [blueprint_dir]

Exits non-zero if any blueprint breaks a rule, after printing a summary table.

Another mod that ships colony buildings (mod buildings, NeroColonies 1.0.0+) checks its own folder
against the mod-building rules, with the Python standard library only:

    python3 check_blueprints.py --mod <modid> <dir>

where ``<dir>`` is that mod's ``data/<modid>/nerocolonies/blueprints`` folder. The rules are the ones
the game applies when it loads the files: every palette block is ``<modid>:``, ``nerolandcore:``,
``nerocolonies:`` (1.0.0+: habitat pods, work stations) or air; every material item is ``<modid>:``,
``nerolandcore:`` or ``nerocolonies:``; every material tag is ``#<modid>:``, ``#nerolandcore:`` or
``#neroland:``; at least one material; ``upgrade_to`` stays in ``<modid>``; and never
``"stage": "founding"``. Exits non-zero if any file breaks one, after listing all.

In the default mode an ``upgrade_to`` outside ``nerocolonies`` (a level another mod ships, 1.0.0+) is
not checked here: that mod checks its own folder with ``--mod``.

Wonders (1.0.0+): in either mode, the ``wonders`` folder beside the blueprint folder (``<dir>/../wonders``),
when there is one, is checked too. A wonder's phases are blueprints of its own namespace, in that folder;
the first is level 1, each upgrades to the next and the last to nothing, none shrinks, none is a Starter
Works, no phase belongs to two wonders, ``min_stage`` is not ``founding``, and a ``terraform`` effect has one
step per phase with a radius of 1 to 256 and an ``oxygen_relief`` of 0 to 1, neither falling.

Machine tending (1.0.0+): in either mode, the ``tending`` folder beside the blueprint folder
(``<dir>/../tending``), when there is one, is checked too. Each file names one to 16 buildings, blueprints of its
own namespace in that folder and none named by an earlier file, and one to 16 machine rules, each for a different
block of its own namespace or ``nerolandcore`` (never a Storage Crate or Colony Depot) that every named building
places, with at least one input, fuel or output line or a ``power`` source (1.0.0+: ``{"share": N}``, N a
whole number from 1 to 10000000 energy a colony cycle), every stocked line a ``keep`` of 1 to 256 and a ``reserve``
of 0 to 100000, every face ``up``, ``down`` or ``side``, and every item line exactly one of ``item`` or ``tag``.
A ``budget`` outside 1 to 256 is only noted: the game clamps it.

Colony crops (1.0.0+): in either mode, the ``crops`` folder beside the blueprint folder (``<dir>/../crops``),
when there is one, is checked too. Each file names one to 16 buildings, blueprints of its own namespace in that
folder and none named by an earlier file, and one to 16 crops, each a ``seed`` item and a ``crop`` block of its own
namespace, no seed or crop listed twice, a ``min_field_level`` of 1 to 3 (default 3) and a ``keep`` of 1 to 256.
Whether the seed is an item and the crop a plain crop block without a block entity is checked only by the game.

Export sales (1.0.0+): in either mode, the ``export_sales`` folder beside the blueprint folder
(``<dir>/../export_sales``), when there is one, is checked too. Each file names one to 16 buildings, each an object
with a ``building`` (a blueprint of its own namespace in that folder, not named twice and not named by an earlier
file) and an ``items_per_sale`` whole number from 1 to 3456.

Building morale (1.0.0+): in either mode, the ``morale`` folder beside the blueprint folder (``<dir>/../morale``),
when there is one, is checked too. Each file names one to 16 buildings, each an object with a ``building`` (a
blueprint of its own namespace in that folder, not named twice and not named by an earlier file) and a ``bonus``
whole number of morale points from 1 to 10.
"""
import json
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DEFAULT_DIR = os.path.join(ROOT, "common", "src", "main", "resources", "data", "nerocolonies",
                           "nerocolonies", "blueprints")

MAX_W, MAX_D, MAX_H = 32, 32, 40
HOUSING_LAYERS = 12
HOUSING_BLOCKS = {"nerocolonies:habitat_pod", "nerocolonies:habitat_module",
                  "nerocolonies:habitat_block"}
CATEGORIES = {"housing", "farm", "industry", "storage", "life_support", "civic", "defence",
              "landmark", "other"}
STAGES = {"founding", "settled", "growing", "thriving", "metropolis"}
PROFESSIONS = {"nerocolonies:" + p for p in (
    "farmer", "forester", "miner", "builder", "hauler", "cook", "toolsmith", "guard",
    "beastkeeper", "researcher", "quartermaster", "medic", "fisher", "rancher", "miller", "mason",
    "lamplighter", "porter", "engineer", "teacher", "innkeeper",
    "scout", "lookout", "clerk", "cartographer", "musician", "envoy", "curator", "host", "mechanic")}
ROLES = {"sleep", "eat", "social", "guard_post", "kennel", "golem_forge", "gratitude_cache",
         "planning", "needs_board", "trade_dock", "deep_mine", "school", "inn"}
FORBIDDEN = ("tnt", "fire", "lava", "command_block", "chest", "barrel", "furnace[")


def block_id(state):
    return state.split("[")[0].strip()


def check(path, research_ids):
    errors = []
    with open(path, encoding="utf-8") as f:
        doc = json.load(f)
    bid = os.path.splitext(os.path.basename(path))[0]
    pal = doc.get("palette", {})
    layers = doc.get("layers", [])
    for k, v in pal.items():
        if len(k) != 1:
            errors.append("palette key %r is not one character" % k)
        if any(bad in v for bad in FORBIDDEN) and "blast_furnace" not in v:
            errors.append("forbidden block %s" % v)
    for m in doc.get("materials", []):
        if ":potted_" in m.get("item", ""):
            errors.append("material %s is a block without an item" % m["item"])
    if doc.get("name") != "blueprint.nerocolonies." + bid:
        errors.append("name should be blueprint.nerocolonies.%s" % bid)
    if doc.get("category") not in CATEGORIES:
        errors.append("bad category %r" % doc.get("category"))
    if doc.get("stage") not in STAGES:
        errors.append("bad stage %r" % doc.get("stage"))
    H = len(layers)
    D = max((len(l) for l in layers), default=0)
    W = max((len(r) for l in layers for r in l), default=0)
    if H == 0 or H > MAX_H:
        errors.append("height %d outside 1..%d" % (H, MAX_H))
    if W > MAX_W or D > MAX_D:
        errors.append("footprint %dx%d exceeds %dx%d" % (W, D, MAX_W, MAX_D))
    blocks = 0
    for y, layer in enumerate(layers):
        if len(layer) != D:
            errors.append("layer %d has %d rows, expected %d" % (y, len(layer), D))
        for z, row in enumerate(layer):
            if len(row) != W:
                errors.append("layer %d row %d is %d wide, expected %d" % (y, z, len(row), W))
            for x, ch in enumerate(row):
                state = pal.get(ch)
                if state is None:
                    if y == 0:
                        errors.append("floor hole at x=%d z=%d" % (x, z))
                    continue
                bidn = block_id(state)
                if bidn != "minecraft:air":
                    blocks += 1
                elif y == 0:
                    errors.append("floor air at x=%d z=%d" % (x, z))
                if bidn in HOUSING_BLOCKS and y >= HOUSING_LAYERS:
                    errors.append("housing block at layer %d (must be < %d)" % (y, HOUSING_LAYERS))
    if blocks == 0:
        errors.append("no non-air blocks")
    # front (+Z) opening: air or a door in the last row of layer 1 or 2
    opened = False
    for y in (1, 2):
        if y < H and layers[y]:
            for ch in layers[y][-1]:
                st = pal.get(ch)
                if st and (block_id(st) == "minecraft:air" or block_id(st).endswith("_door")):
                    opened = True
    if not opened:
        errors.append("no front (+Z) opening in layer 1 or 2")
    for u in doc.get("unlocks", []):
        if u not in PROFESSIONS:
            errors.append("unknown profession %s" % u)
    for r in doc.get("roles", []):
        if r not in ROLES:
            errors.append("unknown role %s" % r)
    res = doc.get("research")
    if res is not None and research_ids is not None and res not in research_ids:
        errors.append("unknown research %s" % res)
    housing = sum(1 for l in layers[:HOUSING_LAYERS] for r in l for ch in r
                  if block_id(pal.get(ch, "")) in HOUSING_BLOCKS)
    return doc, (W, D, H), blocks, housing, errors


def research_ids_from(bp_dir):
    rdir = os.path.join(os.path.dirname(bp_dir), "research")
    if not os.path.isdir(rdir):
        return None
    ids = set()
    for base, _, files in os.walk(rdir):
        for f in files:
            if f.endswith(".json"):
                rel = os.path.relpath(os.path.join(base, f), rdir)[:-5].replace(os.sep, "/")
                ids.add("nerocolonies:" + rel)
    return ids


MOD_AIR = {"minecraft:air", "minecraft:cave_air", "minecraft:void_air"}
CORE = "nerolandcore"
OWN = "nerocolonies"
ECOSYSTEM_TAGS = "neroland"


def full_id(raw):
    raw = raw.strip()
    return raw if ":" in raw else "minecraft:" + raw


def mod_violation(modid, doc):
    """The first mod-building rule ``doc`` breaks, or None. Mirrors ModBuildingRules.violation."""
    if doc.get("stage", "settled") == "founding":
        return "is a mod building and may not be one of the Starter Works (stage founding)"
    materials = doc.get("materials", [])
    if not materials:
        return "is a mod building and lists no materials"
    pal = doc.get("palette", {})
    for key in sorted(pal):
        block = full_id(block_id(pal[key]))
        ns = block.split(":", 1)[0]
        if ns not in (modid, CORE, OWN) and block not in MOD_AIR:
            return "places %s, which is not %s, %s or %s" % (block, modid, CORE, OWN)
    for m in materials:
        if "item" in m and "tag" not in m:
            ns = full_id(m["item"]).split(":", 1)[0]
            if ns not in (modid, CORE, OWN):
                return "lists material %s, which is not %s, %s or %s" % (m["item"], modid, CORE, OWN)
        elif "tag" in m and "item" not in m:
            ns = full_id(m["tag"]).split(":", 1)[0]
            if ns not in (modid, CORE, ECOSYSTEM_TAGS):
                return "lists material tag #%s, which is not in %s, %s or %s" % (
                    m["tag"], modid, CORE, ECOSYSTEM_TAGS)
        else:
            return "has a material with neither or both of 'item' and 'tag'"
    up = doc.get("upgrade_to")
    if up and full_id(up).split(":", 1)[0] != modid:
        return "upgrades to %s, outside its own namespace" % up
    return None


def check_mod(modid, folder):
    """Checks every blueprint under ``folder`` as a mod building of ``modid``. Returns the error count."""
    failed = 0
    count = 0
    for base, _, files in os.walk(folder):
        for f in sorted(files):
            if not f.endswith(".json"):
                continue
            count += 1
            path = os.path.join(base, f)
            rel = os.path.relpath(path, folder)[:-5].replace(os.sep, "/")
            bid = "%s:%s" % (modid, rel)
            try:
                with open(path, encoding="utf-8") as fh:
                    doc = json.load(fh)
            except (OSError, ValueError) as e:
                print("ERROR %s: could not be read (%s)" % (bid, type(e).__name__))
                failed += 1
                continue
            problems = []
            if not doc.get("layers") and not doc.get("structure"):
                problems.append("needs layers or a structure")
            if doc.get("stage", "settled") not in STAGES:
                problems.append("bad stage %r" % doc.get("stage"))
            for k in doc.get("palette", {}):
                if len(k) != 1:
                    problems.append("palette key %r is not one character" % k)
            reason = mod_violation(modid, doc)
            if reason:
                problems.append(reason)
            for p in problems:
                print("ERROR %s: %s" % (bid, p))
                failed += 1
    print("%d mod building(s) checked for %s, %d error(s)" % (count, modid, failed))
    return failed


MAX_PHASES = 9
MAX_RADIUS = 256
MAX_TERRAFORM_STAGE = 3


def _dims(doc):
    layers = doc.get("layers", [])
    D = max((len(l) for l in layers), default=0)
    W = max((len(r) for l in layers for r in l), default=0)
    return W, D, len(layers)


def wonder_violation(ns, wid, doc, blueprints, claimed):
    """The first wonder rule ``doc`` breaks, or None. Mirrors WonderRules.violation and effectViolation.

    ``blueprints`` maps a full blueprint id to its parsed JSON; ``claimed`` holds phases earlier wonders took.
    """
    phases = [full_id(p) for p in doc.get("phases", [])]
    if not phases:
        return "has no phases"
    if len(phases) > MAX_PHASES:
        return "has %d phases (at most %d)" % (len(phases), MAX_PHASES)
    if doc.get("min_stage", "thriving") not in STAGES:
        return "bad min_stage %r" % doc.get("min_stage")
    if doc.get("min_stage", "thriving") == "founding":
        return "may not be raised while a colony is founding"
    seen = set()
    previous = None
    for i, pid in enumerate(phases):
        if pid.split(":", 1)[0] != ns:
            return "phase %s is outside the wonder's namespace %s" % (pid, ns)
        if pid in seen:
            return "names phase %s twice" % pid
        seen.add(pid)
        if pid in claimed:
            return "phase %s already belongs to another wonder" % pid
        bp = blueprints.get(pid)
        if bp is None:
            return "phase %s is not a blueprint in this folder" % pid
        if not bp.get("layers") and not bp.get("structure"):
            return "phase %s has no layout" % pid
        if bp.get("stage", "settled") == "founding":
            return "phase %s is a Starter Works" % pid
        if i == 0 and bp.get("level", 1) != 1:
            return "first phase %s is level %s (it must be level 1)" % (pid, bp.get("level"))
        expected = phases[i + 1] if i + 1 < len(phases) else None
        actual = full_id(bp["upgrade_to"]) if bp.get("upgrade_to") else None
        if expected != actual:
            return "phase %s upgrades to %s, not %s" % (pid, actual or "nothing",
                                                       expected or "nothing (it is the last phase)")
        if previous is not None and bp.get("layers"):
            pw, pd, _ = _dims(previous)
            w, d, _ = _dims(bp)
            if w < pw or d < pd:
                return "phase %s is narrower or shallower than the phase before it" % pid
        previous = bp
    effect = doc.get("effect")
    if effect is not None:
        etype = str(effect.get("type", "")).strip().lower()
        if etype.startswith("nerocolonies:"):
            etype = etype[len("nerocolonies:"):]
        if etype == "terraform":
            steps = effect.get("phases", [])
            if len(steps) != len(phases):
                return "terraform effect has %d step(s) for %d phase(s)" % (len(steps), len(phases))
            last_r, last_o = 0, 0.0
            for n, step in enumerate(steps, 1):
                r = step.get("radius", 0)
                o = step.get("oxygen_relief", 0.0)
                if not isinstance(r, int) or r < 1 or r > MAX_RADIUS:
                    return "phase %d radius %r is outside 1 to %d" % (n, r, MAX_RADIUS)
                if r < last_r:
                    return "phase %d radius falls" % n
                if not isinstance(o, (int, float)) or not 0.0 <= o <= 1.0:
                    return "phase %d oxygen relief is outside 0 to 1" % n
                if o < last_o:
                    return "phase %d oxygen relief falls" % n
                st = step.get("stage")
                if st is not None and (not isinstance(st, int) or st < 0 or st > MAX_TERRAFORM_STAGE):
                    return "phase %d terraform stage is outside 0 to %d" % (n, MAX_TERRAFORM_STAGE)
                last_r, last_o = r, o
        else:
            print("NOTE %s: unknown effect type %r (the game raises the wonder without an effect)"
                  % (wid, effect.get("type")))
    return None


def load_blueprints(ns, folder):
    """Every blueprint JSON under ``folder``, by full id (unreadable files are left out)."""
    out = {}
    for base, _, files in os.walk(folder):
        for f in sorted(files):
            if f.endswith(".json"):
                path = os.path.join(base, f)
                rel = os.path.relpath(path, folder)[:-5].replace(os.sep, "/")
                try:
                    with open(path, encoding="utf-8") as fh:
                        out["%s:%s" % (ns, rel)] = json.load(fh)
                except (OSError, ValueError):
                    pass
    return out


def check_wonders(ns, bp_folder):
    """Checks the ``wonders`` folder beside ``bp_folder``, if any. Returns the error count."""
    folder = os.path.join(os.path.dirname(os.path.normpath(bp_folder)), "wonders")
    if not os.path.isdir(folder):
        return 0
    blueprints = load_blueprints(ns, bp_folder)
    failed, count, claimed = 0, 0, set()
    paths = []
    for base, _, files in os.walk(folder):
        paths.extend(os.path.join(base, f) for f in files if f.endswith(".json"))
    for path in sorted(paths, key=lambda p: os.path.relpath(p, folder).replace(os.sep, "/")):
        count += 1
        rel = os.path.relpath(path, folder)[:-5].replace(os.sep, "/")
        wid = "%s:%s" % (ns, rel)
        try:
            with open(path, encoding="utf-8") as fh:
                doc = json.load(fh)
        except (OSError, ValueError) as e:
            print("ERROR wonder %s: could not be read (%s)" % (wid, type(e).__name__))
            failed += 1
            continue
        reason = wonder_violation(ns, wid, doc, blueprints, claimed)
        if reason:
            print("ERROR wonder %s: %s" % (wid, reason))
            failed += 1
        else:
            claimed.update(full_id(p) for p in doc.get("phases", []))
    print("%d wonder(s) checked for %s, %d error(s)" % (count, ns, failed))
    return failed


TENDING_MAX_BUILDINGS = 16
TENDING_MAX_MACHINES = 16
TENDING_MAX_KEEP = 256
TENDING_MAX_RESERVE = 100000
TENDING_MAX_BUDGET = 256
TENDING_MAX_SHARE = 10000000
TENDING_FACES = {"up", "down", "side"}
TENDING_BOXES = {"nerocolonies:storage_crate", "nerocolonies:colony_depot"}


def _places(doc, block):
    """How many cells of a blueprint place ``block`` (any state). A structure-backed blueprint counts as -1."""
    if not doc.get("layers"):
        return -1 if doc.get("structure") else 0
    keys = {k for k, v in doc.get("palette", {}).items() if full_id(block_id(v)) == block}
    return sum(row.count(k) for layer in doc["layers"] for row in layer for k in keys)


def _item_line(line):
    return ("item" in line) != ("tag" in line)


def tending_violation(ns, doc, blueprints, claimed):
    """The first tending rule ``doc`` breaks, or None. Mirrors TendingRules.violation."""
    buildings = [full_id(b) for b in doc.get("buildings", [])]
    if not buildings:
        return "names no building"
    if len(buildings) > TENDING_MAX_BUILDINGS:
        return "names more than %d buildings" % TENDING_MAX_BUILDINGS
    seen = set()
    for bid in buildings:
        if bid.split(":", 1)[0] != ns:
            return "names building %s outside its own namespace" % bid
        if bid in seen:
            return "names building %s twice" % bid
        seen.add(bid)
        if bid not in blueprints:
            return "names building %s, which is not a blueprint in this folder" % bid
        if bid in claimed:
            return "names building %s, which an earlier tending file already tends" % bid
    machines = doc.get("machines", [])
    if not machines:
        return "lists no machine"
    if len(machines) > TENDING_MAX_MACHINES:
        return "lists more than %d machines" % TENDING_MAX_MACHINES
    blocks = set()
    for m in machines:
        block = full_id(m.get("block", ""))
        bns = block.split(":", 1)[0]
        if block in TENDING_BOXES or bns not in (ns, "nerolandcore"):
            return "machine %s is not a block of its own namespace or nerolandcore" % block
        if block in blocks:
            return "lists machine %s twice" % block
        blocks.add(block)
        stocked = list(m.get("inputs", [])) + list(m.get("fuel", []))
        power = m.get("power")
        if not stocked and not m.get("outputs") and power is None:
            return "machine %s lists no input, fuel, output or power" % block
        if power is not None:
            share = power.get("share") if isinstance(power, dict) else None
            if isinstance(share, bool) or not isinstance(share, int) or share < 1 or share > TENDING_MAX_SHARE:
                return "machine %s: power share %r must be 1 to %d" % (block, share, TENDING_MAX_SHARE)
        for line in stocked:
            if not _item_line(line):
                return "machine %s: a line needs exactly one of item or tag" % block
            keep = line.get("keep")
            if not isinstance(keep, int) or keep < 1 or keep > TENDING_MAX_KEEP:
                return "machine %s: keep %r must be 1 to %d" % (block, keep, TENDING_MAX_KEEP)
            reserve = line.get("reserve", 0)
            if not isinstance(reserve, int) or reserve < 0 or reserve > TENDING_MAX_RESERVE:
                return "machine %s: reserve %r must be 0 to %d" % (block, reserve, TENDING_MAX_RESERVE)
            face = line.get("face")
            if face is not None and str(face).strip().lower() not in TENDING_FACES:
                return "machine %s: unknown face %r" % (block, face)
        for line in m.get("outputs", []):
            if not _item_line(line):
                return "machine %s: an output needs exactly one of item or tag" % block
        face = m.get("output_face")
        if face is not None and str(face).strip().lower() not in TENDING_FACES:
            return "machine %s: unknown output face %r" % (block, face)
        for bid in buildings:
            if _places(blueprints[bid], block) == 0:
                return "machine %s is not placed by building %s" % (block, bid)
    return None


def check_tending(ns, bp_folder):
    """Checks the ``tending`` folder beside ``bp_folder``, if any. Returns the error count."""
    folder = os.path.join(os.path.dirname(os.path.normpath(bp_folder)), "tending")
    if not os.path.isdir(folder):
        return 0
    blueprints = load_blueprints(ns, bp_folder)
    failed, count, claimed = 0, 0, set()
    paths = []
    for base, _, files in os.walk(folder):
        paths.extend(os.path.join(base, f) for f in files if f.endswith(".json"))
    for path in sorted(paths, key=lambda p: os.path.relpath(p, folder).replace(os.sep, "/")):
        count += 1
        rel = os.path.relpath(path, folder)[:-5].replace(os.sep, "/")
        tid = "%s:%s" % (ns, rel)
        try:
            with open(path, encoding="utf-8") as fh:
                doc = json.load(fh)
        except (OSError, ValueError) as e:
            print("ERROR tending %s: could not be read (%s)" % (tid, type(e).__name__))
            failed += 1
            continue
        reason = tending_violation(ns, doc, blueprints, claimed)
        if reason:
            print("ERROR tending %s: %s" % (tid, reason))
            failed += 1
            continue
        claimed.update(full_id(b) for b in doc.get("buildings", []))
        for m in doc.get("machines", []):
            budget = m.get("budget", 16)
            if not isinstance(budget, int) or budget < 1 or budget > TENDING_MAX_BUDGET:
                print("NOTE tending %s: machine %s budget %r is clamped to 1..%d by the game"
                      % (tid, m.get("block"), budget, TENDING_MAX_BUDGET))
    print("%d tending file(s) checked for %s, %d error(s)" % (count, ns, failed))
    return failed


CROPS_MAX_BUILDINGS, CROPS_MAX_CROPS, CROPS_MAX_KEEP, CROPS_MAX_FIELD_LEVEL = 16, 16, 256, 3


def crops_violation(ns, doc, blueprints, claimed):
    """The first crops rule ``doc`` breaks, or None. Mirrors CropRules.violation (the registry checks aside)."""
    if not isinstance(doc, dict):
        return "is not a JSON object"
    buildings = [full_id(b) for b in doc.get("buildings", [])]
    if not buildings:
        return "names no building"
    if len(buildings) > CROPS_MAX_BUILDINGS:
        return "names more than %d buildings" % CROPS_MAX_BUILDINGS
    seen = set()
    for bid in buildings:
        if bid.split(":", 1)[0] != ns:
            return "names building %s outside its own namespace" % bid
        if bid in seen:
            return "names building %s twice" % bid
        seen.add(bid)
        if bid not in blueprints:
            return "names building %s, which is not a blueprint in this folder" % bid
        if bid in claimed:
            return "names building %s, which an earlier crops file already names" % bid
    crops = doc.get("crops", [])
    if not crops:
        return "lists no crop"
    if len(crops) > CROPS_MAX_CROPS:
        return "lists more than %d crops" % CROPS_MAX_CROPS
    seeds, blocks = set(), set()
    for crop in crops:
        if not isinstance(crop, dict) or "seed" not in crop or "crop" not in crop or "keep" not in crop:
            return "has a crop without seed, crop and keep"
        seed, block = full_id(crop["seed"]), full_id(crop["crop"])
        if seed.split(":", 1)[0] != ns:
            return "seed %s is not an item of its own namespace" % seed
        if block.split(":", 1)[0] != ns:
            return "crop %s is not a block of its own namespace" % block
        level = crop.get("min_field_level", CROPS_MAX_FIELD_LEVEL)
        if not isinstance(level, int) or isinstance(level, bool) or level < 1 or level > CROPS_MAX_FIELD_LEVEL:
            return "crop %s: min_field_level must be 1 to %d" % (block, CROPS_MAX_FIELD_LEVEL)
        keep = crop["keep"]
        if not isinstance(keep, int) or isinstance(keep, bool) or keep < 1 or keep > CROPS_MAX_KEEP:
            return "crop %s: keep must be 1 to %d" % (block, CROPS_MAX_KEEP)
        if seed in seeds:
            return "lists seed %s twice" % seed
        if block in blocks:
            return "lists crop %s twice" % block
        seeds.add(seed)
        blocks.add(block)
    return None


def check_crops(ns, bp_folder):
    """Checks the ``crops`` folder beside ``bp_folder``, if any. Returns the error count."""
    folder = os.path.join(os.path.dirname(os.path.normpath(bp_folder)), "crops")
    if not os.path.isdir(folder):
        return 0
    blueprints = load_blueprints(ns, bp_folder)
    failed, count, claimed = 0, 0, set()
    paths = []
    for base, _, files in os.walk(folder):
        paths.extend(os.path.join(base, f) for f in files if f.endswith(".json"))
    for path in sorted(paths, key=lambda p: os.path.relpath(p, folder).replace(os.sep, "/")):
        count += 1
        rel = os.path.relpath(path, folder)[:-5].replace(os.sep, "/")
        cid = "%s:%s" % (ns, rel)
        try:
            with open(path, encoding="utf-8") as fh:
                doc = json.load(fh)
        except (OSError, ValueError) as e:
            print("ERROR crops %s: could not be read (%s)" % (cid, type(e).__name__))
            failed += 1
            continue
        reason = crops_violation(ns, doc, blueprints, claimed)
        if reason:
            print("ERROR crops %s: %s" % (cid, reason))
            failed += 1
            continue
        claimed.update(full_id(b) for b in doc.get("buildings", []))
    print("%d crops file(s) checked for %s, %d error(s)" % (count, ns, failed))
    return failed


EXPORT_SALES_MAX_BUILDINGS, EXPORT_SALES_MAX_ITEMS = 16, 54 * 64


def export_sales_violation(ns, doc, blueprints, claimed):
    """The first export sales rule ``doc`` breaks, or None. Mirrors ExportSaleRules.violation."""
    if not isinstance(doc, dict):
        return "is not a JSON object"
    posts = doc.get("buildings", [])
    if not isinstance(posts, list) or not posts:
        return "names no building"
    if len(posts) > EXPORT_SALES_MAX_BUILDINGS:
        return "names more than %d buildings" % EXPORT_SALES_MAX_BUILDINGS
    seen = set()
    for post in posts:
        if not isinstance(post, dict) or not isinstance(post.get("building"), str) or "items_per_sale" not in post:
            return "has a building without building and items_per_sale"
        bid = full_id(post["building"])
        if bid.split(":", 1)[0] != ns:
            return "names building %s outside its own namespace" % bid
        if bid in seen:
            return "names building %s twice" % bid
        seen.add(bid)
        items = post["items_per_sale"]
        if not isinstance(items, int) or isinstance(items, bool) or items < 1 or items > EXPORT_SALES_MAX_ITEMS:
            return "building %s: items_per_sale must be 1 to %d" % (bid, EXPORT_SALES_MAX_ITEMS)
        if bid not in blueprints:
            return "names building %s, which is not a blueprint in this folder" % bid
        if bid in claimed:
            return "names building %s, which an earlier export sales file already names" % bid
    return None


def check_export_sales(ns, bp_folder):
    """Checks the ``export_sales`` folder beside ``bp_folder``, if any. Returns the error count."""
    folder = os.path.join(os.path.dirname(os.path.normpath(bp_folder)), "export_sales")
    if not os.path.isdir(folder):
        return 0
    blueprints = load_blueprints(ns, bp_folder)
    failed, count, claimed = 0, 0, set()
    paths = []
    for base, _, files in os.walk(folder):
        paths.extend(os.path.join(base, f) for f in files if f.endswith(".json"))
    for path in sorted(paths, key=lambda p: os.path.relpath(p, folder).replace(os.sep, "/")):
        count += 1
        rel = os.path.relpath(path, folder)[:-5].replace(os.sep, "/")
        sid = "%s:%s" % (ns, rel)
        try:
            with open(path, encoding="utf-8") as fh:
                doc = json.load(fh)
        except (OSError, ValueError) as e:
            print("ERROR export sales %s: could not be read (%s)" % (sid, type(e).__name__))
            failed += 1
            continue
        reason = export_sales_violation(ns, doc, blueprints, claimed)
        if reason:
            print("ERROR export sales %s: %s" % (sid, reason))
            failed += 1
            continue
        claimed.update(full_id(post["building"]) for post in doc["buildings"])
    print("%d export sales file(s) checked for %s, %d error(s)" % (count, ns, failed))
    return failed


MORALE_MAX_BUILDINGS, MORALE_MAX_BONUS = 16, 10


def morale_violation(ns, doc, blueprints, claimed):
    """The first building morale rule ``doc`` breaks, or None. Mirrors MoraleBonusRules.violation."""
    if not isinstance(doc, dict):
        return "is not a JSON object"
    entries = doc.get("buildings", [])
    if not isinstance(entries, list) or not entries:
        return "names no building"
    if len(entries) > MORALE_MAX_BUILDINGS:
        return "names more than %d buildings" % MORALE_MAX_BUILDINGS
    seen = set()
    for entry in entries:
        if not isinstance(entry, dict) or not isinstance(entry.get("building"), str) or "bonus" not in entry:
            return "has a building without building and bonus"
        bid = full_id(entry["building"])
        if bid.split(":", 1)[0] != ns:
            return "names building %s outside its own namespace" % bid
        if bid in seen:
            return "names building %s twice" % bid
        seen.add(bid)
        bonus = entry["bonus"]
        if not isinstance(bonus, int) or isinstance(bonus, bool) or bonus < 1 or bonus > MORALE_MAX_BONUS:
            return "building %s: bonus must be 1 to %d" % (bid, MORALE_MAX_BONUS)
        if bid not in blueprints:
            return "names building %s, which is not a blueprint in this folder" % bid
        if bid in claimed:
            return "names building %s, which an earlier building morale file already names" % bid
    return None


def check_morale(ns, bp_folder):
    """Checks the ``morale`` folder beside ``bp_folder``, if any. Returns the error count."""
    folder = os.path.join(os.path.dirname(os.path.normpath(bp_folder)), "morale")
    if not os.path.isdir(folder):
        return 0
    blueprints = load_blueprints(ns, bp_folder)
    failed, count, claimed = 0, 0, set()
    paths = []
    for base, _, files in os.walk(folder):
        paths.extend(os.path.join(base, f) for f in files if f.endswith(".json"))
    for path in sorted(paths, key=lambda p: os.path.relpath(p, folder).replace(os.sep, "/")):
        count += 1
        rel = os.path.relpath(path, folder)[:-5].replace(os.sep, "/")
        mid = "%s:%s" % (ns, rel)
        try:
            with open(path, encoding="utf-8") as fh:
                doc = json.load(fh)
        except (OSError, ValueError) as e:
            print("ERROR building morale %s: could not be read (%s)" % (mid, type(e).__name__))
            failed += 1
            continue
        reason = morale_violation(ns, doc, blueprints, claimed)
        if reason:
            print("ERROR building morale %s: %s" % (mid, reason))
            failed += 1
            continue
        claimed.update(full_id(entry["building"]) for entry in doc["buildings"])
    print("%d building morale file(s) checked for %s, %d error(s)" % (count, ns, failed))
    return failed


def main(argv=None):
    argv = sys.argv[1:] if argv is None else argv
    if argv and argv[0] == "--mod":
        if len(argv) != 3:
            print("usage: check_blueprints.py --mod <modid> <dir>")
            return 2
        failed = check_mod(argv[1], argv[2])
        failed += check_wonders(argv[1], argv[2])
        failed += check_tending(argv[1], argv[2])
        failed += check_crops(argv[1], argv[2])
        failed += check_export_sales(argv[1], argv[2])
        failed += check_morale(argv[1], argv[2])
        return 1 if failed else 0
    bp_dir = argv[0] if argv else DEFAULT_DIR
    research = research_ids_from(bp_dir)
    files = sorted(f for f in os.listdir(bp_dir) if f.endswith(".json"))
    docs, failed = {}, 0
    rows = []
    for f in files:
        doc, dims, blocks, housing, errors = check(os.path.join(bp_dir, f), research)
        bid = f[:-5]
        docs[bid] = (doc, dims, errors)
        rows.append((bid, doc.get("stage", "?"), dims, blocks, housing))
    # upgrade chains
    for bid, (doc, dims, errors) in docs.items():
        up = doc.get("upgrade_to")
        if up and not up.startswith("nerocolonies:"):
            continue  # another mod's level: that mod checks its own chain (--mod)
        if up:
            target = up.split(":", 1)[1]
            if target not in docs:
                errors.append("upgrade_to %s does not exist" % up)
            elif docs[target][1][0] < dims[0] or docs[target][1][1] < dims[1]:
                errors.append("upgrade_to %s footprint %dx%d is smaller than %dx%d"
                              % (up, docs[target][1][0], docs[target][1][1], dims[0], dims[1]))
    # a growing chain's plot (its widest and deepest level) must fit the default footprint limit
    for bid, (doc, dims, errors) in docs.items():
        W, D = dims[0], dims[1]
        seen, cur = {bid}, doc
        while cur.get("upgrade_to"):
            nxt = cur["upgrade_to"].split(":", 1)[1]
            if nxt in seen or nxt not in docs:
                break
            seen.add(nxt)
            W, D = max(W, docs[nxt][1][0]), max(D, docs[nxt][1][1])
            cur = docs[nxt][0]
        if W > MAX_W or D > MAX_D:
            errors.append("upgrade chain needs a %dx%d plot, over %dx%d" % (W, D, MAX_W, MAX_D))
    order = ["founding", "settled", "growing", "thriving", "metropolis"]
    rows.sort(key=lambda r: (order.index(r[1]) if r[1] in order else 9, r[0]))
    print("%-26s %-11s %-10s %6s %4s" % ("id", "stage", "WxDxH", "blocks", "pods"))
    for bid, stage, (W, D, H), blocks, housing in rows:
        print("%-26s %-11s %-10s %6d %4d" % (bid, stage, "%dx%dx%d" % (W, D, H), blocks, housing))
    for bid, (doc, dims, errors) in sorted(docs.items()):
        for e in errors:
            print("ERROR %s: %s" % (bid, e))
            failed += 1
    print("%d blueprints, %d errors" % (len(docs), failed))
    failed += check_wonders(OWN, bp_dir)
    failed += check_tending(OWN, bp_dir)
    failed += check_crops(OWN, bp_dir)
    failed += check_export_sales(OWN, bp_dir)
    failed += check_morale(OWN, bp_dir)
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
