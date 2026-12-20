"""Inspect saved, naturally generated parcel blocks and render representative sections."""

import argparse
import json
from pathlib import Path
import sys


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("survey", type=Path)
    parser.add_argument("output", type=Path)
    parser.add_argument("--refkit", type=Path, required=True)
    args = parser.parse_args()
    sys.path.insert(0, str(args.refkit))
    import numpy as np
    from _tools.refkit.anvil import OVERWORLD, World, extract
    from _tools.refkit.architecture.spatial import Volume
    from _tools.refkit.render import render_all
    from _tools.refkit.terrain import LEAF, WOOD

    output = args.output
    output.mkdir(parents=True, exist_ok=True)
    world = World(args.survey / "Survey")
    result = json.loads((args.survey / "results.json").read_text(encoding="utf-8"))
    samples = result["samples"]
    checked, gallery = [], set()
    for sample in samples:
        family, faction = sample["family"], sample["faction"] or "unclaimed"
        if family in {"PIER", "RUNWAY", "NAVAL_DOCK"}:
            continue
        x0, z0, x1, z1 = sample["bounds_xz"]
        y = sample["elevation"]
        turn = sample["world_turn"]
        structure = extract(world, OVERWORLD, [x0, y - 2, z0, x1, y + 37, z1])
        volume = Volume(structure)
        local = np.rot90(volume.blocks, k=turn, axes=(1, 2))
        air = np.rot90(volume.air, k=turn, axes=(1, 2))
        names = np.array(volume.names, dtype=object)[local]
        center = local.shape[2] // 2
        entry = 4 if names[3, 0, center].endswith("_stairs") else 3
        front = bool(air[entry:entry + 2, :min(4, local.shape[1]), center].all())
        trunk_or_canopy_at_entry = bool(np.isin(np.rot90(volume.classes, k=turn, axes=(1, 2))[
            entry:entry + 2, :4, center], (LEAF, WOOD)).any() and not front)
        checked.append({**sample, "front_clear": front, "foliage_or_wood_in_front": trunk_or_canopy_at_entry})
        category = family if family in {"HOUSE", "TOWN_HALL", "TOWNHOUSE", "COVERED_TRENCH", "COMMAND_TENT",
                                        "GUARD_TOWER", "HANGAR", "CONTROL_TOWER"} else None
        key = (faction, category) if category == "HOUSE" else category
        if category and key not in gallery:
            gallery.add(key)
            folder = output / f"{faction}-{family.lower()}"
            folder.mkdir(exist_ok=True)
            occupied = np.argwhere(~volume.air)
            if len(occupied):
                roof_y = min(37, int(occupied[:, 0].max()) - 2)
                small = extract(world, OVERWORLD, [x0 - 2, y - 2, z0 - 2, x1 + 2, y + max(roof_y, 5) + 2, z1 + 2],
                                allow_missing=True)
                render_all(small, folder, [y + entry - 2], cutaway=True)
    (output / "parcel-observations.json").write_text(json.dumps(checked, indent=2), encoding="utf-8")
    print(f"Inspected {len(checked)} saved parcel fronts and rendered {len(gallery)} representative samples")


if __name__ == "__main__":
    main()
