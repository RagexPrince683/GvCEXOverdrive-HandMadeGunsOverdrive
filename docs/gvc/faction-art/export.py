"""Export the authored, self-contained faction artboards and comparison sheets.

Run with Python 3.10+ and the Pillow and resvg-py packages.
Pass --preview DIRECTORY to review all exports in a separate directory.
"""
import argparse
import io
import os
from pathlib import Path
from xml.etree import ElementTree as ET

from PIL import Image, ImageDraw, ImageFont
import resvg_py

SOURCE = Path(__file__).resolve().parent
NAMESPACE = "http://www.w3.org/2000/svg"
ET.register_namespace("", NAMESPACE)
ROSTER = (
    ("defense", "Meridian Commonwealth"),
    ("northline", "Northline Union"),
    ("dune", "Dunewatch Commonwealth"),
    ("maharlika", "Maharlika Republic"),
    ("cooperative", "Azhar Sultanate"),
    ("boreal", "Boreal Directorate"),
    ("orkhon", "Orkhon Empire"),
    ("insurgents", "Liansheng People's Republic"),
    ("qadir", "Qadir Liberation Front"),
    ("company", "Free Company"),
    ("raiders", "Cinder Raiders"),
    ("independent", "Personal Holding"),
)


def load_artboards(name):
    root = ET.parse(SOURCE / (name + ".svg")).getroot()
    artboards = {}
    for node in root.findall(f"{{{NAMESPACE}}}svg"):
        for offset in ("x", "y"):
            node.attrib.pop(offset, None)
        svg = ET.tostring(node, encoding="unicode")
        png = resvg_py.svg_to_bytes(svg_string=svg)
        artboards[node.attrib["id"]] = Image.open(io.BytesIO(png)).convert("RGBA")
    return artboards


def font(size, bold=False):
    windows = Path(os.environ.get("WINDIR", "C:/Windows")) / "Fonts"
    for file in (windows / ("segoeuib.ttf" if bold else "segoeui.ttf"),
                 "DejaVuSans-Bold.ttf" if bold else "DejaVuSans.ttf"):
        try:
            return ImageFont.truetype(str(file), size)
        except OSError:
            continue
    return ImageFont.load_default(size=size)


def title(draw, heading, subtitle):
    draw.text((52, 35), heading, font=font(45, True), fill="#f6f0e5")
    draw.text((54, 94), subtitle, font=font(20), fill="#aebbc2")


def centered(sheet, tile, x, y, width=None, height=None):
    if width is not None:
        tile = tile.resize((width, height), Image.Resampling.NEAREST)
    sheet.paste(tile, (x - tile.width // 2, y - tile.height // 2), tile)


def comparison(art, target):
    sheet = Image.new("RGB", (1840, 2495), "#171d24")
    draw = ImageDraw.Draw(sheet)
    title(draw, "Faction heraldry", "GVC Overdrive    /    National colours and service insignia")
    columns = [(104, "Primary emblem"), (246, "Military badge"), (387, "Subdued badge"),
               (568, "Flag"), (766, "Vertical banner")]
    for index, (key, name) in enumerate(ROSTER):
        x = 52 + index % 2 * 875
        y = 149 + index // 2 * 383
        draw.rectangle((x, y, x + 852, y + 358), fill="#222b32", outline="#3a4650", width=2)
        draw.text((x + 26, y + 21), name, font=font(30, True), fill="#f6f0e5")
        draw.line((x + 25, y + 68, x + 826, y + 68), fill="#46515a", width=2)
        palette = art[key]
        for (cx, label), kind, dimensions in zip(
                columns, ("insignia", "military", "subdued", "flag", "banner"),
                ((144, 144), (84, 84), (76, 76), (214, 128), (102, 170))):
            centered(sheet, palette[kind], x + cx, y + 188, *dimensions)
            draw.text((x + cx, y + 304), label, font=font(17), fill="#c5d0d4", anchor="mt")
    sheet.save(target / "faction-insignias.png", optimize=True)


def actual_size(art, target):
    sheet = Image.new("RGB", (1180, 804), "#171d24")
    draw = ImageDraw.Draw(sheet)
    title(draw, "Faction icons at game size", "One image pixel equals one GUI pixel in the samples below.")
    columns = [(510, "HUD 11 px"), (630, "Directory 12 px"), (760, "Atlas map 11 px"),
               (890, "Radar 16 px"), (1030, "Allegiance 22 px")]
    for x, label in columns:
        draw.text((x, 145), label, font=font(15), fill="#bccad1", anchor="mt")
    for index, (key, name) in enumerate(ROSTER):
        y = 174 + index * 48
        draw.rectangle((53, y, 1127, y + 40), fill="#222b32" if index % 2 == 0 else "#29343a")
        draw.text((72, y + 11), name, font=font(18, True), fill="#f5eee4")
        for (x, _), (kind, size, field) in zip(columns, (
                ("icon", 11, "#111923"), ("icon", 12, "#363b34"),
                ("map", 11, "#958a64"), ("map", 16, "#58824c"),
                ("insignia", 22, "#222624"))):
            draw.rectangle((x - 15, y + 5, x + 15, y + 35), fill=field)
            centered(sheet, art[key][kind], x, y + 20, size, size)
    sheet.save(target / "faction-icons-game-size.png", optimize=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--preview", type=Path)
    args = parser.parse_args()
    docs = SOURCE.parent
    textures = docs.parents[1] / "GVC/src/main/resources/assets/gvcmob/textures"
    if args.preview:
        docs = args.preview
        textures = docs / "textures"
    (textures / "factions").mkdir(parents=True, exist_ok=True)
    (textures / "gui/map/radar").mkdir(parents=True, exist_ok=True)

    art = {key: load_artboards(key) for key, _ in ROSTER}
    for key, frames in art.items():
        for kind, tile in frames.items():
            if kind == "map":
                file = textures / "gui/map/radar" / (key + ".png")
            else:
                file = textures / "factions" / (key + "_" + kind + ".png")
            tile.save(file, optimize=True)
    comparison(art, docs)
    actual_size(art, docs)


if __name__ == "__main__":
    main()
