"""Reconstitute the withdrawn 2026-12-29 baseline in a separate empty review directory."""
import gzip
import hashlib
import json
import sys
from earthworks import excavate
from pathlib import Path

if len(sys.argv) != 3:
    sys.exit("Usage: founding.py EXPANSION EMPTY_REVIEW_DIRECTORY")
source = Path(sys.argv[1])
root = Path(sys.argv[2]).resolve()
if Path.cwd().resolve() in (root, *root.parents) or root.exists():
    sys.exit("Supply a new location outside the repository")
root.mkdir(parents=True)
archive = next(Path("GVC/src/main/resources/assets").glob("*/architecture/sites"))
candidate = next((source / "Candidate/assets").glob("*/architecture/sites"))
program = json.loads((candidate / "programs.json").read_bytes())
manifest = [line for line in (archive / "manifest.txt").read_text().splitlines() if line.startswith("proof.")]


for fixture in manifest:
    filename = fixture.split()[0]
    (root/filename).write_bytes((archive/filename).read_bytes())
(root/"admissions.json").write_text("{}\n",encoding="ascii")

def publish(doc):
    name = doc["id"] + "@" + str(doc["revision"]) + ".gvca.json.gz"
    raw = json.dumps(doc, sort_keys=True, separators=(",", ":")).encode()
    target = root / name
    if target.exists() and gzip.decompress(target.read_bytes()) != raw:
        raise ValueError("Revise the changed design " + name)
    target.write_bytes(gzip.compress(raw, mtime=0))
    manifest.append(name + " " + hashlib.sha256(raw).hexdigest())


def planting(doc):
    # The bakery shade is cloth. The loom trellis, orchard, date court and seed trays are planted.
    key = doc["id"].split(".")[1]
    if key not in ("palm", "seed", "loom", "spring"):
        return
    doc["revision"] += 1
    for state in doc["palette"]:
        if state["state"] == "minecraft:green_wool":
            state.update(block="minecraft:leaves", state="minecraft:oak_leaves[persistent=true]", meta=[4]*4)
        elif key == "seed" and state["state"] == "minecraft:blue_wool":
            state.update(block="minecraft:dirt", state="minecraft:dirt", meta=[0]*4)
    if key == "seed":
        # Saplings are clear of the central measuring strip.
        log = len(doc["palette"])
        doc["palette"].append(dict(block="minecraft:log", state="minecraft:oak_log[axis=y]", meta=[0]*4))
        for x,z,base,runs in doc["columns"]:
            if (x,z) in ((1,3),(3,7)):
                runs[:] = [[0,1,log],[1,1,next(i for i,s in enumerate(doc["palette"]) if s["block"]=="minecraft:leaves")],[2,2,0]]


for package in sorted(candidate.glob("*.gz")):
    if package.name.startswith("proof."):
        continue
    design = json.loads(gzip.decompress(package.read_bytes()))
    planting(design)
    publish(design)

# Ordinal is the measured address in the local development sequence. A dry basin
# needs room for a crane, while a valley council connects early to its spring.
orders = [(2,1),(1,2),(3,0),(0,1),(3,None),(1,2),(0,0),(1,1),(2,0),(0,2),(2,None)]
reviews = list((source/"Range/Selected").glob("*.gz"))
reviews.extend((source/"Basin/Review").glob("*.gz"))
reviews.extend((source/"Court/Review").glob("*@2.*gz"))
assert len(reviews) == len(orders) == len(program["streets"])
for package in sorted(reviews):
    design = json.loads(gzip.decompress(package.read_bytes()))
    site = design["site"]
    owner, = site["homelands"]
    pattern = program["streets"][owner]
    city, town = orders[list(program["streets"]).index(owner)]
    pattern["city"].insert(city, "OUTLYING")
    if town is not None:
        pattern["town"].insert(town, "OUTLYING")
    radius = (max(design["size"][::2])+4)//2
    site.update(contexts=[], districts=["OUTLYING"], depth=[design["size"][2],2*radius],
                frontage=[design["size"][0],2*radius])
    design["revision"] += 1
    # Lock the two pairs of lifts in the retracted pose. Keep hard clearance
    # explicit so the writer removes intruding terrain on later slices.
    if design["id"] == "free_company.fleet-issue":
        for x,z,base,runs in design["columns"]:
            if x in (4,7,16,19) and z in (16,23):
                arm=next(run for run in runs if run[0]==2)
                assert "slab" in design["palette"][arm[2]]["state"]
                arm[2]=0
        design["capabilities"].append("drive-through")
    role = "place." + design["id"].split(".")[1]
    design["capabilities"].append(role)
    design["typology"] = role
    program["layouts"].append(dict(homeland=owner,district="OUTLYING",radius=radius,
        lots=[dict(needs=[role],required=True,face=city,box=[-radius,-radius,2*radius,2*radius])]))
    publish(design)

for owner in program["streets"]:
    publish(excavate(owner))
    program["layouts"].append(dict(homeland=owner,district="FORT",radius=13,contexts=["TRENCH_POSITION"],
        lots=[dict(needs=["earthwork","defense"],required=True,face=0,box=[-13,-13,26,26])]))

(root/"programs.json").write_text(json.dumps(program,indent=2)+"\n",encoding="utf8")
(root/"manifest.txt").write_text("\n".join(manifest)+"\n",encoding="ascii")
