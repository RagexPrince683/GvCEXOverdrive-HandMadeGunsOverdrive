"""Assemble searchable national pages from SkinKit native exports. See npc-appearance.md."""
from pathlib import Path
from html import escape
from zipfile import ZipFile
import argparse
import io
import json
import re
import sys

from PIL import Image

ROOT = Path(__file__).resolve().parents[3]
RES = ROOT / "GVC/src/main/resources/assets/gvcmob"
MIL = ROOT / "GVC/src/main/java/hmggvcmob/military"


def read(path):
    return json.loads(path.read_bytes())


def equipment(texture, scene, folder, armor):
    # Native ModelBiped chest pass. Keep item UVs outside the composed wardrobe.
    canvas = Image.new("RGBA", (texture.width, texture.height + armor.height))
    canvas.paste(texture)
    canvas.paste(armor, (0, texture.height))
    scene["texture_size"] = canvas.size
    for plate in read(folder / "chest.json"):
        plate["uv"][1] += texture.height
        scene["boxes"].append(plate)
    return canvas


def portrait(folder, role, armor, size=96):
    from skinkit.model import pose
    from skinkit.render import view

    texture = Image.open(folder / "texture.png").convert("RGBA")
    scene = read(folder / "geometry.json")
    assert texture.size == tuple(scene["texture_size"]) and texture.getbbox()
    sheet = Image.new("RGB", (size * 6, size), "#242d39")
    motion = "vehicle_crew" if role == 4 else "armed_idle" if role >= 0 else "walk"
    for pos, angle in enumerate(("front", "left", "rear", "front-left", "head", "rear-right")):
        current = pose(scene, motion) if pos == 5 else scene
        if pos == 5 and role == 0 and (folder / "chest.json").exists():
            texture = equipment(texture, current, folder, armor)
            angle = "front-right"
        frame = view(texture, current, angle, size=size)
        sheet.paste(frame, (pos * size, 0))
    return sheet


def visible(boxes):
    return {p["name"] for p in boxes if p["visible"]}


def render_control(key):
    from skinkit.model import pose
    from skinkit.render import view

    folder = active / key
    texture = Image.open(folder / "texture.png").convert("RGBA")
    scene = read(folder / "geometry.json")
    assert texture.size == tuple(scene["texture_size"]) and texture.getbbox(), key
    seated = dict(scene, boxes=read(folder / "seated.json"))
    dressed = dict(scene, boxes=read(folder / "armoured.json"))
    assert not visible(seated["boxes"]) & {"bow", "reedBrim", "flareLeft", "drapeRight", "pack", "heavy"}, key
    assert not visible(dressed["boxes"]) & {"helmet", "plate", "pack", "foldedCap", "reedBrim", "belt", "skirt", "bow", "butterflyLeft"}, key
    assert len(visible(scene["boxes"]) & {"helmet","foldedCap","reedBrim","beret","navalCap","cap","hood"}) <= 1, key

    if key in headpieces:
        assert visible(scene["boxes"]) & {"foldedCap", "reedBrim"}, key

    if key in extra_hats:
        assert visible(scene["boxes"]) & {"crownBase", "pin"}, key
        assert not visible(scene["boxes"]) & {"helmet","beret","cap","hood","foldedCap","reedBrim","headsetLeft"}, key
    assert not visible(dressed["boxes"]) & {"crownBase","pin","forgeBrow","topTie","coilTop","lowBun","forelock","wideShade","wrappedCord","kerchief"}, key
    assert not visible(seated["boxes"]) & {"queue","twinLeft","twinRight","layerFall","kerchief"}, key
    size = 112
    matched = (previous / key / "geometry.json").exists()
    sheet = Image.new("RGB", (6*size, (3 if matched else 2)*size), "#242d39")
    def row(index, skin, poses):
        for i, (body, angle) in enumerate(poses):
            sheet.paste(view(skin,body,angle,size=size),(i*size,index*size))

    row(0,texture,[(scene,angle) for angle in ("front","left","rear","front-left","head","torso")])
    row(1,texture,[(scene,"legs"), (pose(scene,"walk"),"front-right"), (pose(seated,"seated"),"left"),
                   (pose(seated,"vehicle_crew"),"front-left"), (pose(scene,"hmg_aim"),"front-right")])
    canvas = Image.new("RGBA",(texture.width,texture.height+64))
    canvas.paste(texture)
    for i, layer in enumerate(iron):
        canvas.paste(layer,(0,texture.height+i*32))
    dressed["texture_size"] = canvas.size
    plates = read(folder / "armour.json")
    assert len(plates)==9, key
    for i, box in enumerate(plates):
        box["uv"][1] += texture.height + (32 if i>=6 else 0)
        dressed["boxes"].append(box)
    sheet.paste(view(canvas,dressed,"front-left",size=size),(5*size,size))
    if matched:
        old = previous / key
        control = read(old / "geometry.json")
        row(2,Image.open(old / "texture.png").convert("RGBA"),
            [(control,angle) for angle in ("front","left","rear","front-left","head","torso")])
    sheet.save(output / key_factions[key] / (key+".png"))
    return matched


def init_review(kit, source, before, target, factions):
    global active, previous, output, iron, key_factions, headpieces
    global extra_hats
    cases = read(source / "samples.json")
    extra_hats = {s["id"] for s in cases if s.get("hatIndex")}
    headpieces = {s["id"] for s in cases if s["head"] == 11}
    sys.path.insert(0,str(kit))
    active, previous, output, key_factions = source,before,target,factions
    jar = Path.home() / ".gradle/caches/minecraft/net/minecraft/minecraft/1.7.10/minecraft-1.7.10.jar"
    with ZipFile(jar) as archive:
        iron = [Image.open(io.BytesIO(archive.read(f"assets/minecraft/textures/models/armor/iron_layer_{i}.png"))).convert("RGBA") for i in (1,2)]


def distribution(source, previous, target, samples):
    from collections import Counter, defaultdict
    from csv import DictReader
    from shutil import copyfile

    def rows(path):
        with (path/"residents.tsv").open(encoding="utf8") as stream:
            yield from DictReader(stream,delimiter="\t")

    totals = defaultdict(Counter)
    for version, path in enumerate([previous, source]):
        if (path/"residents.tsv").exists():
            copyfile(path/"residents.tsv",target/("current.tsv" if version else "previous.tsv"))
            for r in rows(path):
                for job in ("all", r["job"]):
                    totals[r["faction"],job,version][r["recipe"]] += 1
    selected = {k[6:] for (_,job,v),counts in totals.items() if v and job=="all" for k in counts if k.startswith("local_")}
    assert selected == {s["label"] for s in samples if s["purpose"]=="construction"}
    lines = ["<a href=index.html>All civilizations</a><h1>Resident selections</h1>",
             "<p>64 seeds per planning slot, eligible climate, adult model and market tier. Repeated job slots weight the plan. These are controlled selections, not world frequencies. Click a recipe count for the full distribution. The garment pages show the first production match per local recipe.</p>",
             '<a href=current.tsv>Current TSV</a> / <a href=previous.tsv>Earlier TSV</a>',
             "<table><tr><th>Nation / job</th><th>Draws</th><th>Earlier recipes</th><th>Current recipes</th><th>Local share</th></tr>"]
    def cell(c):
        if not c:
            return "<td>-</td>"
        items = "".join(f"<div>{k} {n/sum(c.values()):.1%}</div>" for k,n in c.most_common())
        return f"<td><details><summary>{len(c)} / top {max(c.values())/sum(c.values()):.1%}</summary>{items}</details></td>"
    for code,job,v in sorted(totals):
        if v:
            c = totals[code,job,v]
            total = sum(c.values())
            local = sum(n for k,n in c.items() if k.startswith("local_"))
            lines.append(f'<tr><td><a href="{code}.html">{code}</a> / {job}</td><td>{total}</td>'+cell(totals[code,job,0])+cell(c)+f"<td>{local/total:.1%}</td></tr>")
    html(target/"distribution.html","Resident selection",lines+["</table>"])


def pages(kit, destination, previous=None):
    sys.path.insert(0, str(kit))
    from skinkit.gvco import DATA
    from capture_nations import biome_sets

    source = destination / "gvco-export"
    baseline = DATA / "gvco-export"
    samples = read(source / "samples.json")
    review = (source / "residents.tsv").exists()
    if review:
        baseline = previous / "gvco-export" if previous else destination / "unpaired"
    climates = biome_sets()
    for npc in samples:
        if npc["purpose"] == "civilian":
            assert npc["context"] & 15 in climates[npc["faction"]], npc["id"]
    wardrobe = read(RES / "appearance/wardrobe.json")
    recipes = read(RES / "appearance/field-outfits.json")
    if not review:
        assert {e["label"] for e in samples if e["purpose"] == "field-cut"} == {r["name"] for r in recipes}
    jar = Path.home() / ".gradle/caches/minecraft/net/minecraft/minecraft/1.7.10/minecraft-1.7.10.jar"
    with ZipFile(jar) as archive:
        armor = Image.open(io.BytesIO(archive.read("assets/minecraft/textures/models/armor/iron_layer_1.png"))).convert("RGBA")
    target = destination / "catalog"
    target.mkdir(exist_ok=True)
    if review:
        from concurrent.futures import ProcessPoolExecutor
        distribution(source, baseline, target, samples)
        factions = {s["id"]: s["faction"] for s in samples}
        for faction in set(factions.values()):
            (target / faction).mkdir(exist_ok=True)
        with ProcessPoolExecutor(5, initializer=init_review,
                                 initargs=(kit, source, baseline, target, factions)) as pool:
            verified = sum(pool.map(render_control, factions, chunksize=4))
    roster = (MIL / "CivilizationRoster.java").read_text("utf8")
    nations = re.findall(r'profile\("([^"]+)", "([^"]+)", "([^"]+)",\s+"([^"]+)",\s+"([^"]+)", "([^"]+)", "([^"]+)"', roster)
    menu = []
    checks = []
    verified_pairs = verified if review else 0
    for code, title, desc, lore, crest, architecture, doctrine in nations:
        if code == "independent":
            continue
        group = [s for s in samples if s["faction"] == code]
        assert group and code in wardrobe["cultures"] and code in wardrobe["uniforms"], code
        if crest == "dunewatch":
            crest = "dune"
        folder = target / code
        folder.mkdir(exist_ok=True)
        art = RES / "textures/factions"
        symbols = []
        for kind in ("flag", "banner", "insignia", "military", "subdued", "icon"):
            asset = art / (crest + "_" + kind + ".png")
            (folder / asset.name).write_bytes(asset.read_bytes())
            symbols.append(f'<img src="{code}/{asset.name}" alt="{kind}">')
        menu.append(f'<a href="{code}.html">{symbols[0]}<br>{escape(title)}</a>')
        page = ['<a href="index.html">All civilizations</a>', f'<h1>{escape(title)}</h1>', ''.join(symbols),
                f'<p>{escape(desc)}</p><p>{escape(lore)}</p><p>{architecture} / {doctrine}</p>',
                '<p>Front / side / back / oblique / face / pose. The last view uses an iron chestplate when marked. Click to enlarge.</p>',
                '<input placeholder="Filter by role, garment or climate" oninput="for(let f of document.querySelectorAll(\'figure\'))f.hidden=!f.textContent.toLowerCase().includes(this.value.toLowerCase())">']
        if review:
            page[4] = ('<p>Front, side, rear, oblique, face and sleeve detail. Below are legs, stride, seat, crew, aim and iron armour. A third row shows the same earlier identity. Filter by job, climate, model, cut or gear.</p>')
            page.insert(1,'<a href="distribution.html">Job distributions</a>')
        if (source / 'births.tsv').exists():
            page.insert(1, f'<a href="people-{code}.html">Hair / headwear / population / postings</a>')
        for sample in group:
            key, role = sample["id"], sample["role"]
            missing = set(sample["pieces"]) - wardrobe["tiles"].keys()
            if missing:
                raise ValueError(f"{key}: missing layers {missing}")
            scene = read(source / key / "geometry.json")
            if not scene["boxes"] or not all(part["name"] and part["size"] for part in scene["boxes"]):
                raise ValueError(key + ": incomplete model")
            lids = {"helmet", "field_cap", "service_cap", "crew_helmet", "naval_cap", "boreal_helmet",
                    "alpine_helmet", "cinder_cap", "cinder_crew", "desert_wrap", "watch_cap", "ork_kettle"}
            gear = [x for x in sample["pieces"] if x in lids or x.startswith("field_")
                    and x.endswith(("cap","helmet","beret","hood","boonie")) and x != "field_lowered_hood"]
            if len(gear) > 1 or sample["pieces"].count("service_stripe") > 1:
                checks.append(key)
            if not review:
                shot = portrait(source / key, role, armor)
            tags = [sample["label"], sample["occupation"], sample["climate"], sample["model"]]
            if role >= 0:
                tags.append({0:"infantry", 1:"officer", 4:"vehicle crew", 5:"quartermaster", 7:"medic", 6:"recruiter", 8:"elite",
                             9:"veteran", 10:"armorer"}.get(role, "soldier"))
            if review:
                if "style" in sample:
                    tags.extend([sample["purpose"], sample["style"], sample["hat"], sample["texture"]])
                tags.append("garment construction" if sample["purpose"]=="construction" else "population")
                if (baseline / key / "geometry.json").exists():
                    tags.append("before on bottom")
                if "-merchant-" in key:
                    tags.append("trader")
                if code == "cinder_raiders" and role < 0:
                    tags.append("anatomy control")
                tags.extend(filter(None, wardrobe["cuts"].get(sample.get("direction","")[6:],{}).values()))
            else:
                if (source / key / "chest.json").exists():
                    tags.append("iron chestplate")
                if (baseline / key / "geometry.json").exists() and key.startswith("gv-"):
                    verified_pairs += 1
                    pair = Image.new("RGB", (shot.width, shot.height * 2))
                    pair.paste(portrait(baseline / key, role, armor))
                    pair.paste(shot, (0, shot.height))
                    shot = pair
                    tags.append("previous above / current below")
                shot.save(folder / (key + ".png"))
            link = f"{code}/{key}.png"
            caption = escape(" / ".join(filter(None, tags)) + " / " + ", ".join(sample["pieces"]))
            page.append(f'<figure><figcaption>{caption}</figcaption><a href="{link}"><img loading="lazy" src="{link}"></a></figure>')
        html(target / (code + ".html"), title, page)
        print(title, len(group))
    if len(menu) != 11:
        raise ValueError("Expected eleven factions")
    if checks:
        raise ValueError("Review overlapping hats or marks: " + ", ".join(checks))
    (target / "wardrobe.json").write_bytes((RES / "appearance/wardrobe.json").read_bytes())
    (target / "uniforms.json").write_bytes((RES / "appearance/field-outfits.json").read_bytes())
    (target / "samples.json").write_bytes((source / "samples.json").read_bytes())
    if (source / "births.tsv").exists():
        from people import publish
        publish(source, baseline, target, samples, nations, html)
        menu.insert(0,'<a href="people.html">Population and hairstyles</a><a href="statistics.html">Appearance frequencies</a><a href="ports.html">Mixed port and garrison</a>')
    html(target / "index.html", "Civilizations", ["<h1>Overworld and Nether</h1>", "<p>Choose a country for its history, heraldry, local clothing, service uniforms and field kit.</p>", '<a href="distribution.html">Resident selections by occupation</a>' if review else '', '<nav>'+''.join(menu)+'</nav>'])
    print(len(samples), "native samples,", verified_pairs, "matched pairs")


def html(file, title, content):
    file.write_text(f"""<!doctype html><meta charset="utf-8"><title>{escape(title)}</title>
<style>body{{font:16px/1.5 system-ui;background:#141c25;color:#ecdfbe;max-width:1180px;margin:3em auto}}
nav{{display:flex;flex-wrap:wrap;gap:18px}}nav a{{width:230px;background:#202c38;padding:20px}}
a{{color:#9bdcda;text-decoration:none}}p{{max-width:74ch}}img{{vertical-align:middle;margin:5px;image-rendering:pixelated}}
figure{{margin:12px 0;padding:16px;background:#242d39}}figure img{{width:100%;margin:0}}
input{{padding:12px;width:75%;position:sticky;top:0}}</style>"""+"\n".join(content), encoding="utf8")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("kit", type=Path)
    parser.add_argument("destination", type=Path)
    parser.add_argument("--previous", type=Path)
    args = parser.parse_args()
    pages(args.kit.resolve(), args.destination.resolve(), args.previous)
