"""Compare authored architecture, Java preview writes, and stopped Anvil saves."""

import argparse
from collections import Counter
import hashlib
import json
from pathlib import Path
import sys

import nbtlib
from PIL import Image, ImageDraw


def rotate(x, z, turn):
    return (x, -z, -x, z)[turn], (z, x, -z, -x)[turn]


def preview_writes(row):
    w, _, d = row["size"]
    for n, (state, written) in enumerate(zip(row["blocks"], row["written"])):
        if not written:
            continue
        entry = row["states"][state - 1] if state else {"block": "minecraft:air", "meta": 0}
        yield (n % w, n // (w * d) + row["min_y"], n // w % d), (entry["block"], entry["meta"])


def saved_cases(world):
    nbt = nbtlib.load(world / "data/gvco_modular_settlements.dat")["data"]
    for plan in nbt["DistrictPlans"]:
        x, z, turn = map(int, plan["Settings"][:3])
        for area in plan["Districts"]:
            built = set(zip(map(int, area["Built"][::2]), map(int, area["Built"][1::2])))
            for parcel in area["Parcels"]:
                if "Architecture" not in parcel or parcel["Omitted"]:
                    continue
                u, v, w, d = map(int, parcel["Box"])
                face, _, _, y = map(int, parcel["Design"])
                corners = [rotate(a, b, turn) for a, b in ((u, v), (u + w - 1, v + d - 1))]
                axes = tuple(zip(*corners))
                chunks = {(i, j) for i in range((x + min(axes[0])) // 16, (x + max(axes[0])) // 16 + 1)
                          for j in range((z + min(axes[1])) // 16, (z + max(axes[1])) // 16 + 1)}
                if not chunks <= built:
                    continue
                anchor = ((u, v), (u + w - 1, v), (u + w - 1, v + d - 1), (u, v + d - 1))[face]
                ax, az = rotate(*anchor, turn)
                yield {"id": str(parcel["Architecture"]), "revision": int(parcel["ArchitectureRevision"]),
                       "digest": str(parcel["ArchitectureDigest"]), "plot_width": w if face % 2 == 0 else d,
                       "turn": (turn + face) % 4, "origin": (ax + x, y, az + z), "showcase": bool(plan["Preview"])}


def inspect_saved(world, case, doc, expected):
    from _tools.refkit.anvil import OVERWORLD, extract
    from _tools.refkit.materials import display_state, forge_registry
    from _tools.refkit.architecture.construction import rotate_state
    from _tools.structurekit.core import Build
    from _tools.structurekit.validation import review

    asset_width, _, _ = doc["size"]
    shift = case["plot_width"] // 2 - asset_width // 2
    turn = case["turn"]
    wx, wy, wz = case["origin"]
    coordinates = {}
    for x, y, z in expected:
        u, v = rotate(x + shift, z, turn)
        coordinates[x, y, z] = wx + u, wy + y, wz + v
    mins = tuple(map(min, zip(*coordinates.values())))
    maxs = tuple(map(max, zip(*coordinates.values())))
    selection = extract(world, OVERWORLD, (*mins, *maxs))
    tiles = {tuple(tile["source_pos"]) for tile in selection.block_entities}
    loot = {tuple(socket["at"]) for socket in doc["sockets"] if socket["kind"] == "loot"}
    registry = forge_registry()
    counts = Counter()
    problems, cells = [], {}
    for local, (x, y, z) in coordinates.items():
        source = selection.palette[selection.blocks[y-mins[1], z-mins[2], x-mins[0]]]
        actual = (source.get("registry_name", registry.get(source.get("legacy_id"), source["state"])),
                  source.get("legacy_meta", 0))
        if local in loot and (x, y, z) in tiles:
            counts["native_loot_socket"] += 1
            continue
        key = "required_air" if expected[local][0] == "minecraft:air" else "occupied"
        if actual != expected[local]:
            counts["mismatches"] += 1
            if len(problems) < 10:
                problems.append({"local": local, "world": [x, y, z], "expected": expected[local], "actual": actual})
        else:
            counts[key] += 1
        if actual[0] != "minecraft:air":
            cells[local] = rotate_state(display_state(source), -turn % 4)
    building = Build(doc["id"], cells=cells)
    building.entries = [tuple(socket["at"]) for socket in doc["sockets"] if socket["kind"] == "entry"]
    building.rooms = [(room["id"], *room["approach"]) for room in doc["rooms"]]
    _, route_errors = review(building) if cells else ({}, ["No saved building blocks"])
    return dict(case, **counts, examples=problems, route_or_support_errors=route_errors), cells


def native_states(cells):
    from _tools.refkit.materials import display_state, forge_registry, legacy_palette

    registry = forge_registry()
    ids = {name: key for key, name in registry.items()}
    cache = {}
    for point, (name, meta) in cells.items():
        if name == "minecraft:air":
            continue
        if (name, meta) not in cache:
            cache[name, meta] = display_state(legacy_palette([(ids[name] << 8) | meta], registry)[0])
        yield point, cache[name, meta]


def draw_comparison(output, cases):
    from _tools.structurekit.core import Build
    from _tools.structurekit.preview import Palette, camera

    if not cases:
        return
    palette = Palette(heading="STRUCTURE KIT  /  GVCO")
    sheet = Image.new("RGB", (1450, 337 * len(cases)), "#e9e7de")
    draw = ImageDraw.Draw(sheet)
    for row, (doc, authored, preview, saved) in enumerate(cases):
        w, _, d = doc["size"]
        at = row * 337
        draw.text((12, at + 8), doc["id"].replace("-", " ").title(), fill="#332e28")
        for col, (label, cells) in enumerate(zip(("Authored", "Forge preview", "Saved Anvil"), (authored, preview, saved))):
            build = Build(doc["id"], cells=cells)
            path = output / f"{doc['id']}-{col}.jpg"
            height = doc["size"][1]
            camera(build, (w * .25, 3, -max(d, height) * 1.35), (w / 2, max(2, height * .4), d / 2), path, palette,
                   size=(470, 302), focal=.75, subtitle=label)
            with Image.open(path) as image:
                sheet.paste(image, (12 + col * 480, at + 26))
            path.unlink()
    sheet.save(output / "authored-preview-saved.jpg", quality=92)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("refkit", "pack", "preview", "output"):
        parser.add_argument("--" + name, type=Path, required=True)
    parser.add_argument("--world", type=Path)
    parser.add_argument("--render", action="store_true")
    args = parser.parse_args()
    sys.path.insert(0, str(args.refkit.resolve()))
    from gzip import decompress
    from _tools.refkit.architecture.exchange import writes
    from _tools.refkit.anvil import World

    payloads = [decompress(path.read_bytes()) for path in sorted(args.pack.glob("*.gvca.json.gz"))]
    assets, hashes = {}, {}
    for payload in payloads:
        doc = json.loads(payload)
        key = doc["id"], doc["revision"]
        assets[key] = doc
        hashes[key] = hashlib.sha256(payload).hexdigest()
    manifest = json.loads((args.preview / "index.json").read_text(encoding="utf-8"))
    previews, preview_errors = {}, []
    for record in manifest:
        file = args.preview / f"{record['id']}.json"
        row = json.loads(file.read_text(encoding="utf-8"))
        key = row["asset"], row["revision"]
        actual = dict(preview_writes(row))
        expected = dict(writes(assets[key], row["turn"]))
        if actual != expected:
            preview_errors.append({"case": row["id"], "differences": len(actual.items() ^ expected.items())})
        if row["turn"] == 0:
            previews[key] = actual
    save_rows, render_rows, rendered = [], [], set()
    if args.world:
        world = World(args.world)
        for case in saved_cases(args.world):
            key = case["id"], case["revision"]
            doc = assets[key]
            saved, cells = inspect_saved(world, case, doc, dict(writes(doc, case["turn"])))
            saved["revision_matches"] = case["digest"] == hashes[key]
            saved["family"] = doc["profile"]["family"]
            save_rows.append(saved)
            if args.render and case["showcase"] and key not in rendered:
                authored = {(x, y, z): doc["palette"][state]["state"]
                            for x, z, _, runs in doc["columns"] for at, count, state in runs if state
                            for y in range(at, at + count)}
                render_rows.append((doc, authored, dict(native_states(previews[key])), cells))
                rendered.add(key)
    args.output.mkdir(parents=True, exist_ok=True)
    report = {"preview_cases": len(manifest), "preview_errors": preview_errors, "saved_parcels": save_rows}
    (args.output / "parity.json").write_text(json.dumps(report, indent=2), encoding="utf-8")
    draw_comparison(args.output, render_rows)
    print(f"{len(manifest)} previews, {len(preview_errors)} preview errors, {len(save_rows)} saved parcels")
    if preview_errors or args.world and (not save_rows or any(
            row.get("mismatches") or row["route_or_support_errors"] or not row["revision_matches"] for row in save_rows)):
        raise SystemExit("Architecture parity failed. See parity.json.")


if __name__ == "__main__":
    main()
