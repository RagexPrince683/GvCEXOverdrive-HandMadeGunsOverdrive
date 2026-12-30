"""Small authoring primitives for isolated, unpublished site investigations."""
import argparse
import gzip
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from site_compiler import ASSETS, tools, compile_site, publish

parser=argparse.ArgumentParser(description=__doc__)
parser.add_argument("kit",type=Path)
parser.add_argument("workspace",type=Path)
args=parser.parse_args()
out=args.workspace.resolve()
if ASSETS.resolve() in (out,*out.parents):
    parser.error("Review addresses must stay outside game resources")
Build, exchange, finishes=tools(args.kit)
from _tools.structurekit.core import stair, slab
from _tools.structurekit.masonry import rect


def part(shape,finish,turn=0):
    return finishes.state(None,None,shape,turn,material=finish)


def review(shape, old, origin, gate, rooms, fixtures, study, flights=()):
    # Reuse only the order, not a single state or room from the old geometry.
    previous=json.loads(gzip.decompress(next((ASSETS/"sites").glob(old+"@*.gz")).read_bytes()))
    w,d=origin
    cells=shape.cells
    pads={(x,z):0 for x,y,z in cells if y==0}
    assert len(pads)==w*d
    h=max(y for x,y,z in cells)+1
    void={(x,y,z)for x,z in pads for y in range(1,h)}-cells.keys()
    sinks=[]
    for it in previous["sockets"]:
        if it["kind"] in ("service","npc","guard"):
            key=it.get("role",it["kind"])
            sinks.append(dict(it,at=fixtures.pop(key)))
    sinks.append(dict(kind="entry",at=[gate,1,0]))
    sinks.extend(fixtures.pop("objects"))
    assert not fixtures
    heights=sorted(set(s["floor"]for s in rooms))
    volumes=[]
    for room in rooms:
        spans=room["bounds"]
        low=room["floor"]
        volumes.append(dict(id=room["id"],bounds=[min(q[2] for q in spans),low,spans[0][1],
            max(q[2]+q[3] for q in spans),low+5,spans[-1][1]+1]))
    role=previous["profile"]["homeland"]
    site=dict(previous["site"],frontage=[w,384],depth=[d,384],contexts=["review"])
    graph=dict(edges=[["front",j["id"]]for j in rooms],flights=flights,
               stairs=[p for run in flights for p in run[1:-1]])
    design=dict(id=old,revision=previous["revision"]+1,size=[w,h,d],min_y=0,
        profile=previous["profile"],provenance=study,typology=previous["typology"],
        capabilities=previous["capabilities"],housing=0,site=site,
        foundation=dict(mode="cut_fill",cut=4,fill=4,datums=[dict(y=0,columns=sorted(pads))]),
        footprint=exchange.spans({(x,0,z)for x,z in pads}),volumes=volumes,floors=heights,
        assemblies=[dict(id="bearing",kind="frontage",cells=[k for k in cells if k[2]==0])],
        roofs=[dict(mass=r["id"],section=[x,y+4,z,u,h,v],junction="bearing")
               for r in volumes for x,y,z,u,_,v in [r["bounds"]]],
        facades=[dict(order="street",returns=[])],connections=[dict(id="front",kind="road",at=[gate,1,0],facing="north")],
        sockets=sinks,rooms=rooms,circulation=graph)
    doc=compile_site(exchange,shape,design,void,pads,materials=finishes)
    package,digest=publish(doc,out)
    print(package,digest,doc["size"])


def space(key,program,x,z,u,v,at,floor=0):
    return dict(id=key,purpose=program,floor=floor,approach=[at[0],floor+1,at[1]],
                bounds=[[floor,j,x,u-x+1] for j in range(z,v+1)])


def use(item,x,y,z,du,dv):
    return dict(kind="furniture",role=item,at=[x,y,z],approach=[x+du,y,z+dv])
