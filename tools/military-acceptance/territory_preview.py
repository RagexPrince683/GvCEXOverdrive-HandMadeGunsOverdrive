"""Draw political previews from an actual GVCO MilitaryProbe territory export."""

import argparse
import base64
import collections
import gzip
import io
import json
from pathlib import Path
import subprocess

import nbtlib
from PIL import Image, ImageDraw, ImageFont


def read_chart(path):
    encoded = path.read_text(encoding="utf-8-sig").strip()
    return nbtlib.File.parse(io.BytesIO(gzip.decompress(base64.b64decode(encoded))))


def topology(chart, java, classes):
    cells = {key: list(map(int, chart[key])) for key in ("Tiles", "Control", "LocalControl", "Flags", "PatrolJurisdiction")}
    width = int(len(cells["Tiles"]) ** .5)
    flags = cells.pop("Flags")
    frontier = [1 if flag & 1 else 2 if flag & 32 else 3 if flag & 64 else 0 for flag in flags]
    grids = [cells["Tiles"], cells["Control"], cells["LocalControl"], frontier, cells["PatrolJurisdiction"]]
    command = [java, "-cp", str(classes), "hmggvcmob.military.TerritoryReplay"]
    payload = str(width) + "\n" + "\n".join(",".join(map(str, row)) for row in grids) + "\n"
    output = subprocess.run(command, input=payload, text=True, capture_output=True, check=True).stdout
    components, stats, borders = collections.defaultdict(list), {}, []
    for row in output.splitlines():
        parts = row.split(",")
        if parts[0] == "layer":
            stats[parts[1]] = {"components": int(parts[2]), "rectangle_fallback": int(parts[3]),
                              "rings": 0, "vertices": 0}
        elif parts[0] == "component":
            layer, index, x, z, size, *rings = parts[1:]
            shapes = [tuple(tuple(map(int, point.split(":"))) for point in ring.split()) for ring in rings]
            components[layer].append(dict(index=int(index), x=int(x), z=int(z), cells=int(size), rings=shapes))
            stats[layer]["rings"] += len(shapes)
            stats[layer]["vertices"] += sum(map(len, shapes))
        elif parts[0] == "border":
            borders.append((*map(int, parts[1:5]), parts[5] == "true"))
    return cells, flags, width, components, stats, borders


def color(value):
    value = int(value) & 0xffffff
    return value >> 16, value >> 8 & 255, value & 255


def text(row, key):
    return str(row.get(key, ""))


def preview(path, chart, grids, flags, width, components, borders, layer, zoom):
    length = min(width, {"distant": width, "intermediate": 33, "close": 17}[zoom])
    offset = (width - length) // 2
    unit = max(8, 832 // length)
    dim = unit * length
    origin_x, origin_z, scale = (int(chart[key]) for key in ("OriginX", "OriginZ", "Scale"))
    image = Image.new("RGB", (dim, dim), "#222422")
    draw = ImageDraw.Draw(image)
    font = ImageFont.load_default(size=14 if zoom == "distant" else 15)
    normal = ImageFont.load_default(size=12)
    region_rows = list(chart["Regions"])
    powers = list(chart["InfluenceFactions"])
    patrol = list(chart["PatrolPowers"])
    for z in range(offset, offset + length):
        for x in range(offset, offset + length):
            index = z * width + x
            if flags[index] & 16 == 0:
                continue
            tint = (65, 68, 61)
            selection = grids[{"political": "Control", "historical": "Tiles", "patrol": "PatrolJurisdiction"}[layer]][index]
            rows = {"political": powers, "historical": region_rows, "patrol": patrol}[layer]
            if selection and selection <= len(rows):
                raw = color(rows[selection - 1].get("Color", 0))
                tint = tuple((2 * base + paint) // 3 for base, paint in zip(tint, raw))
            left, top = (x - offset) * unit, (z - offset) * unit
            draw.rectangle((left, top, left + unit - 1, top + unit - 1), fill=(93, 84, 72) if flags[index] & 1 else tint)
            if flags[index] & (1 | 32 | 64):
                mark = "#d0ac76" if flags[index] & 32 else "#a39379"
                draw.line((left + 1, top + unit - 2, left + unit - 2, top + 1), fill=mark, width=1)
            local = grids["LocalControl"][index]
            if layer == "political" and zoom == "close" and 0 < local <= len(powers):
                draw.rectangle((left + 2, top + 2, left + unit - 3, top + unit - 3), outline=color(powers[local - 1]["Color"]), width=2)
    for x1, z1, x2, z2, external in borders:
        if zoom == "distant" and not external:
            continue
        draw.line(((x1 - offset) * unit, (z1 - offset) * unit, (x2 - offset) * unit, (z2 - offset) * unit),
                  width=2 if external else 1, fill="#ddd3b6" if external else "#888678")
    placed, skipped = [], 0

    def label(x, z, name, ink, selected_font):
        nonlocal skipped
        if not name or not 14 <= x < dim - 14 or not 15 <= z < dim - 15:
            return
        tw = draw.textlength(name, font=selected_font)
        box = (x - tw / 2 - 4, z - 8, x + tw / 2 + 4, z + 9)
        if box[0] < 1 or box[2] >= dim - 1 or any(
                box[0] < used[2] and box[2] > used[0] and box[1] < used[3] and box[3] > used[1] for used in placed):
            skipped += 1
            return
        placed.append(box)
        draw.text((x, z), name, font=selected_font, anchor="mm", fill=ink, stroke_width=2, stroke_fill="#222422")

    group = "patrol" if layer == "patrol" else "political" if zoom == "distant" and layer == "political" else "regions"
    rows = {"patrol": patrol, "political": powers, "regions": region_rows}[group]
    seen = set()
    for choice in components[group]:
        index, x, z = choice["index"], choice["x"], choice["z"]
        if index in seen or choice["cells"] < 3 or not 0 < index <= len(rows):
            continue
        seen.add(index)
        label((x - offset + .5) * unit, (z - offset + .5) * unit,
              text(rows[index - 1], "Name"), "#f6e5ba", font)
    if zoom != "distant":
        posts = sorted(chart.get("Landmarks", []), key=lambda row: (
            not bool(row.get("RegionalHub")), text(row, "Category") != "CITY", text(row, "SiteName")))
        for row in posts:
            hub, category = bool(row.get("RegionalHub")), text(row, "Category")
            if zoom == "intermediate" and not hub and category not in ("CITY", "MILITARY_INSTALLATION"):
                continue
            x, z = (int(row["X"]) / scale - offset) * unit, (int(row["Z"]) / scale - offset) * unit
            if 0 <= x < dim and 0 <= z < dim:
                draw.ellipse((x - 3, z - 3, x + 3, z + 3), fill="#ffdf9f" if hub else "#d9d2bf", outline="#2a2924")
                label(x, z + 12, text(row, "SiteName"), "#e3ded0", normal)
    draw.text((8, 6), f"{layer.title()} · {zoom} · {scale} blocks/cell · {origin_x + offset * scale}, {origin_z + offset * scale}",
              fill="#f2ecda", font=normal, stroke_width=2, stroke_fill="#252522")
    image.save(path)
    return {"labels": len(placed), "collisions_avoided": skipped}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("chart", type=Path)
    parser.add_argument("output", type=Path)
    parser.add_argument("--classes", required=True, type=Path)
    parser.add_argument("--java", default="java")
    parser.add_argument("--layers", nargs="+", choices=("political", "historical", "patrol"), default=("political", "historical", "patrol"))
    args = parser.parse_args()
    chart = read_chart(args.chart)
    grids, flags, width, components, layers, borders = topology(chart, args.java, args.classes)
    args.output.mkdir(exist_ok=True, parents=True)
    images = {}
    for layer in args.layers:
        for zoom in ("distant", "intermediate", "close"):
            name = layer + "-" + zoom + ".png"
            images[name] = preview(args.output / name, chart, grids, flags, width, components, borders, layer, zoom)
    region_rows = list(chart["Regions"])
    summary = {
        "geometry": layers, "border_segments": len(borders), "external_segments": sum(row[4] for row in borders),
        "unmapped_cells": sum(flag & 16 == 0 for flag in flags),
        "unclaimed_cells": sum(flag & 17 == 16 and not owner for flag, owner in zip(flags, grids["Control"])),
        "no_mans_land_cells": sum(bool(flag & 1) for flag in flags),
        "unsupported_jurisdiction": sum(bool(side) and not ready for side, ready in zip(grids["PatrolJurisdiction"], chart["PatrolSupport"])),
        "invalid_support_cells": sum(not side and bool(ready) for side, ready in zip(grids["PatrolJurisdiction"], chart["PatrolSupport"])),
        "unnamed_regions": [text(row, "Key") for row in region_rows if not text(row, "Name")],
        "images": images,
    }
    (args.output / "geometry.json").write_text(json.dumps({"summary": summary, "layers": components, "borders": borders}, indent=2))
    print(json.dumps(summary))


if __name__ == "__main__":
    main()
