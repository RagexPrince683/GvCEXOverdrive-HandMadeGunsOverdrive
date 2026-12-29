"""Capture installed site packages for inspect_parcels.py without re-authoring their blocks."""
import argparse
import gzip
import json
import sys
from pathlib import Path

import numpy as np

parser=argparse.ArgumentParser(description=__doc__)
parser.add_argument("kit",type=Path)
parser.add_argument("output",type=Path)
parser.add_argument("ids",nargs="+")
args=parser.parse_args()
sys.path.insert(0,str(args.kit.resolve()))
from _tools.refkit.materials import forge_registry

registry={name:number for number,name in forge_registry().items()}
root=next(Path("GVC/src/main/resources/assets").glob("*/architecture/sites"))
folder=args.output
folder.mkdir(parents=True,exist_ok=True)


def capture(doc):
    w,h,d=doc["size"]
    margin=48
    base=6
    blocks=np.zeros((h+base+4,d+2*margin,w+2*margin),dtype=np.uint16)
    states=[]
    def add(key,meta=0):
        row=dict(legacyId=registry.get(key,-1),block=key,meta=meta)
        if row not in states:
            states.append(row)
        return states.index(row)+1

    blocks[:base]=add("minecraft:dirt")
    blocks[base]=add("minecraft:grass")
    if "frontage" in doc["site"]["requires"]:
        blocks[base,margin-5:margin]=add("minecraft:cobblestone")
    ids=[0]+[add(s["block"],s["meta"][0])for s in doc["palette"][1:]]
    for x,z,grade,runs in doc["columns"]:
        for y,n,k in runs:
            blocks[base+y:base+y+n,margin+z,margin+x]=ids[k]
    gate=next(s["at"][0]for s in doc["sockets"]if s["kind"]=="entry")+.5
    def view(x,y,z):
        return [margin+x,base+y-1,margin+z]
    target=view(w*.5,h*.31,d*.45)
    r=max(w,d)
    cameras=dict(approach=[view(gate,2.62,-8),view(gate,2.3,5)],
                 street=[view(-4,2.62,-r*.69),target],
                 profile=[view(w*.94,h*.48,-r*.99),target],
                 rear=[view(w*.17,h*.5,d+r),target],
                 section=[view(w*.5,r*1.25,d*.5-.01),view(w*.5,0,d*.5)])
    name=doc["id"]
    row=dict(id=name,resolution=[800,540],states=states,blocks=blocks.ravel().tolist(),
             size=[blocks.shape[2],blocks.shape[0],blocks.shape[1]],cameras=cameras,cuts={"section":base+4})
    (folder/(name+".json")).write_text(json.dumps(row))
    return dict(id=name)


records=[]
for filename in (root/"manifest.txt").read_text().splitlines():
    name=filename.split("@")[0]
    if name in args.ids or "all" in args.ids and not name.startswith("proof."):
        records.append(capture(json.loads(gzip.decompress((root/filename.split()[0]).read_bytes()))))
if not records:
    parser.error("No matching addresses")
(folder/"index.json").write_text(json.dumps(records))
