"""Index actual SkinKit contact rows and counts emitted by the production population sampler."""
from collections import Counter, defaultdict
from csv import DictReader
from html import escape
from shutil import copyfile

from PIL import Image

SECTIONS = {
    "hair": "Uncovered hairstyles",
    "headpiece": "Headwear and clearance",
    "street": "Ordinary residents",
    "expedition": "Nether expedition",
    "posting": "Service comparisons",
}

CSS = """<style>
.grid{display:grid;gap:10px;grid-template-columns:repeat(auto-fit,minmax(274px,1fr))}
.grid a{background:#213142;padding:10px;color:#dfecf0}
.grid img{display:block;width:100%;margin:0}
table{width:100%;border-collapse:collapse}td,th{text-align:left;padding:6px;border-bottom:1px solid #345}
small{color:#a5b8cb}summary{cursor:pointer;color:#91d4cf}h2{color:#eecf99}
</style>"""
NAV = '<a href=index.html>Civilizations</a> / <a href=people.html>Looks</a> / <a href=ports.html>Mixed port</a> / <a href=statistics.html>Selectors</a>'


def link(row):
    return row["faction"] + "/" + row["id"] + ".png"


def contact(target, name, rows, parts=(3,4)):
    # Crop the actual inspection cells. No model geometry or shading is recreated here.
    frames = Image.new("RGB", (336,112), "#242d39")
    for i, col in enumerate(parts):
        with Image.open(target / link(rows[i])) as sheet:
            frames.paste(sheet.crop((112*col,0,112*(col+1),112)),(112*i,0))
    frames.save(target / (name+".png"))
    return f'<img loading="lazy" src="{name}.png" alt="{escape(name)}">'


def describe(row):
    occupation = {0:"rifle",1:"officer",4:"crew"}.get(row["role"],row["occupation"])
    model = "F" if row["category"] & 1 else "M"
    return escape(f'{model} / {row["style"]} / {row["texture"]} / {row["hat"]}'.replace("_"," "))+f'<br><small>{occupation} / {row["climate"]}</small>'


def chart(counts):
    total = sum(counts.values())
    return "".join(f'<tr><td>{escape(str(v))}</td><td>{c:,}</td><td><meter min="0" max="{total}" value="{c}"></meter> {c/total:.2%}</td></tr>'
                   for v,c in counts.most_common())


def frequencies(source, target, roster, html):
    copyfile(source/"births.tsv", target/"births.tsv")
    counts = defaultdict(Counter)
    with (source/"births.tsv").open(encoding="utf8") as stream:
        for r in DictReader(stream,delimiter="\t"):
            key = r["power"]
            for column in ("shade","texture","pigment","eyes","beard","style","hat","clan","profile"):
                counts[key,column][r[column]] += 1
            counts[key,"style"+r["category"]][r["style"]] += 1
            counts[key,"hat-"+r["occupation"]][r["hat"]] += 1
    body = [CSS,NAV,"<h1>Population draws</h1>",
            "<p>4,096 deterministic identities per homeland with equal adult model counts. Each sample runs the production wardrobe and portrait selector. The Nether column uses expedition rifle crews. Fractions measure the test mix. A hidden cut still counts toward identity. Headpiece counts include the garment or issued item that took priority.</p>",
            "<p>Skin index 0 to 7 runs light to dark in the human palette. Pig hide indices follow the original atlas order. Hair 0 to 7 is ink, espresso, brown, chestnut, auburn, ochre, flax and grey. Human eyes group three browns, hazel, olive, teal, blue and grey. Facial hair codes are clear, stubble, moustache, chin and full. Face indices select the original atlas profiles. Counts for facial hair use the whole sample.</p>",
            '<a href="births.tsv">All identity draws (TSV)</a> / <a href="distribution.html">Clothing frequencies</a>',
            "<table><tr><th>Founding power</th><th>Mean shade index</th><th>Assigned styles</th><th>Top cut</th><th>Covered</th></tr>"]
    detail = []
    for code,title in roster.items():
        tone = counts[code,"shade"]
        styles = counts[code,"style"]
        total = sum(tone.values())
        assert total==4096 and len(tone)==8 and len(counts[code,"texture"])==4
        key, freq = styles.most_common(1)[0]
        pig = code=="cinder_raiders"
        mean = "Pig hide" if pig else f'{sum(int(t)*n for t,n in tone.items())/total:.2f}'
        covered = 1-counts[code,"hat"]["bare"]/total
        body.append(f'<tr><td><a href="#{code}">{title}</a></td><td>{mean}</td><td>{len(styles)}</td><td>{key} {freq/total:.1%}</td><td>{covered:.1%}</td></tr>')
        detail.append(f'<h2 id="{code}"><a href="people-{code}.html">{title}</a></h2>')
        columns = ["shade","texture","pigment","eyes","clan" if pig else "beard","profile","style0","style1","hat"]
        columns.extend(k for power,k in counts if power==code and k.startswith("hat-"))
        for col in columns:
            label = {"style0":"Masculine cuts","style1":"Feminine cuts","pigment":"Hair colour",
                     "shade":"Hide" if pig else "Complexion","clan":"Clan","profile":"Face seed"}.get(col,col)
            detail.append(f'<details><summary>{label}</summary><table>'+chart(counts[code,col])+"</table></details>")
    html(target/"statistics.html","Appearance frequencies",body+["</table>"]+detail)


def publish(source, previous, target, samples, nations, html):
    roster = {r[0]:r[1] for r in nations if r[0]!="independent"}
    if (previous/"residents.tsv").exists():
        assert (previous/"residents.tsv").read_bytes()==(source/"residents.tsv").read_bytes(), "Wardrobe draws changed"
    frequencies(source,target,roster,html)
    intro = [CSS,NAV,"<h1>Population register</h1>",
             "<p>Choose a homeland for both adult models, local headwear, mixed occupations and service gear. Open any card for front, side, rear, face, seated, crew, aim and armour views. A lower third row shows an earlier appearance where available.</p>",'<section class="grid">']
    streets = []
    for code,title in roster.items():
        group = [x for x in samples if x["faction"]==code]
        page = [CSS,NAV,f'<h1>{title}</h1>',f'<a href="{code}.html">Full wardrobe and matched controls</a> / <a href="statistics.html#{code}">Regional frequencies</a>']
        locals_ = [r for r in group if r["purpose"] in ("street","expedition")]
        assert len(locals_)==24
        streets.append(locals_[4:8])
        intro.append(f'<a href="people-{code}.html">'+contact(target,code+"/residents",locals_,(3,3,3))+title+'</a>')
        for purpose,label in SECTIONS.items():
            records = [s for s in group if s["purpose"]==purpose]
            if not records:
                continue
            page.append(f"<h2>{label}</h2>")
            if purpose=="posting":
                page.append("<p>Rifle, command and crew. Each trio uses the same UUID and regional details. Each job draws its own prescribed equipment.</p>")
            if purpose=="headpiece":
                page.append("<p>Each headpiece is a reachable selection. The second row of the linked sheet shows the seated and armoured models. The mixed group below retains the normal job weights for these controls.</p>")
            page.append('<section class="grid">')
            for row in records:
                key = row["id"]
                parts = (3,4,2) if purpose in ("hair","headpiece") else (0,3,4)
                image = contact(target,code+"/portrait-"+key,[row]*3,parts)
                page.append(f'<a href="{link(row)}">{image}{describe(row)}</a>')
            page.append("</section>")
        html(target/("people-"+code+".html"),title,page)
    html(target/"people.html","Population",intro+["</section>"])
    visitors = [r for r in streets if r[0]["purpose"]=="street"]
    mixed = [row[i] for i in range(4) for row in visitors]
    port = [CSS,NAV,"<h1>Visiting market</h1>",
            "<p>A staged market of ten founding populations. Each row draws visitors from different homelands. Clothing and faces come from the same ordinary controls as the national pages. Click a portrait to inspect its source.</p>",'<section class="grid">']
    for row in mixed:
        port.append(f'<a href="{link(row)}"><img src="{row["faction"]}/portrait-{row["id"]}.png">{roster[row["faction"]]}<br>{describe(row)}</a>')
    html(target/"ports.html","Port visitors",port+['</section>'])
