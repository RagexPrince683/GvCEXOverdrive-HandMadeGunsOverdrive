"""Render production parcel captures with RefKit's isometric and plan renderers."""

import argparse
import json
from pathlib import Path
import sys

import numpy as np
from PIL import Image


def read(path):
    return json.loads(path.read_text(encoding="utf-8"))


def render_one(row, destination):
    from _tools.refkit.geometry import CUBE, _profile, color
    from _tools.refkit.materials import display_state, forge_registry, legacy_palette
    from _tools.refkit.model import state_string
    from _tools.refkit.render import BG, iso, orthographic

    w, h, d = row["size"]
    grid = np.array(row["blocks"], np.int32).reshape((h, d, w))
    occupied = np.flatnonzero(grid.any(axis=(1, 2)))
    grid = grid[:occupied[-1] + 1]
    shapes, rgb = [()], [BG]
    for block in row["states"]:
        name, meta, legacy = block["block"], block["meta"], block["legacyId"]
        name = name.replace("tile.", "")
        if block.get("stairs"):
            state = state_string("minecraft:stone_brick_stairs",
                                 {"facing": ("east", "west", "south", "north")[meta & 3],
                                  "half": "top" if meta & 4 else "bottom", "shape": "straight"})
            shape = _profile(state)[0]
            shade = (137, 81, 69) if "roof" in name else color(state)
        elif block.get("boxes") is not None:
            shape = tuple(tuple(round(n * 16) for n in cell[:6]) for cell in block["boxes"])
            shade = (145, 110, 75) if "domestic" in name or "civic" in name else (117, 137, 141)
        elif legacy > 0:
            state = display_state(legacy_palette([(legacy << 8) | meta], forge_registry())[0])
            shape, _ = _profile(state)
            shade = color(state)
        else:
            shape = (CUBE,)
            shade = next((value for key, value in (("roof_tile", (132, 77, 68)), ("canvas", (157, 147, 110)),
                                                   ("plaster", (219, 213, 199)), ("ceramic", (172, 161, 145)),
                                                   ("steel", (70, 79, 85)), ("concrete", (167, 172, 176)))
                          if key in name), (116, 124, 130))
        shapes.append(shape)
        rgb.append(shade)
    rgb = np.asarray(rgb, np.uint8)
    label = row["id"].replace("-", " ").replace("_", " ").title()
    destination.mkdir(parents=True, exist_ok=True)
    iso(grid, shapes, rgb, destination / "exterior.png", label, opposite=True)
    orthographic(grid, shapes, rgb, destination / "roof.png", label, (1, 2, 0), (False, False, False),
                 (0, 0), "Roof and site plan")
    floors = []
    for y in range(1, min(30, len(grid) - 1)):
        floor = (grid[y - 1] != 0) & (grid[y] == 0) & (grid[y + 1] == 0)
        if floor[1:-1, 1:-1].sum() >= 9:
            floors.append(y)
    if not floors:
        floors = [min(2, len(grid) - 1)]
    first = floors[0]
    for index, y in enumerate(floors):
        background = ((rgb[grid[y - 1]].astype(np.uint16) + np.array(BG) * 2) // 3).astype(np.uint8)
        orthographic(grid[y:y + 1], shapes, rgb, destination / f"floor-{index + 1}.png", label,
                     (1, 2, 0), (False, False, False), (0, 0), f"Walkable level Y {y - 1}", background)
    cut = grid.copy()
    cut[first + 1:] = 0
    cut[first:, :, 0] = 0
    cut[first:, 0, :] = 0
    iso(cut[:first + 2], shapes, rgb, destination / "interior.png", label, opposite=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("captures", type=Path)
    parser.add_argument("output", type=Path)
    parser.add_argument("--refkit", type=Path, required=True)
    args = parser.parse_args()
    sys.path.insert(0, str(args.refkit.resolve()))
    from _tools.refkit.architecture.evidence import montage

    records = read(args.captures / "index.json")
    for record in records:
        render_one(read(args.captures / (record["id"] + ".json")), args.output / record["id"])
    for grammar in {row["grammar"] for row in records}:
        items = [row for row in records if row["grammar"] == grammar and row["variant"] != 5]
        panels = []
        for row in items:
            for title in ("exterior", "roof", "interior"):
                with Image.open(args.output / row["id"] / (title + ".png")) as image:
                    panels.append((f'{row["family"].replace("_", " ").title()} · {title}', image.convert("RGB")))
        montage(panels, args.output / (grammar.lower() + ".png"), grammar.title(), columns=3, cell=(320, 235))
    print(f"Rendered {len(records)} production parcel captures")


if __name__ == "__main__":
    main()
