"""Draw the founding field sections into sparse schema-2 columns.

Paths are local X,Z survey points. The second path is the detached work party's
position. Marks are the inner face of individual traverses, never a bounding pad.
"""
from collections import defaultdict

# Each route starts with its own three-block stair, listed from lower to upper
# in the circulation contract. The last turn in each branch is a firing ledge.
WORKS = {
    "maritime": ("mole-watch", "brick_block", "stonebrick",
        [(4,0),(4,7),(13,7),(13,4),(20,4),(20,6)],
        [(8,7),(8,12),(2,12),(2,16)], [(18,13),(20,13),(20,17),(17,17)]),
    "northline": ("snow-cut", "cobblestone", "planks",
        [(16,0),(16,6),(11,6),(11,15),(18,15),(18,19)],
        [(11,11),(5,11),(5,7),(2,7)], [(2,16),(5,16),(5,18)]),
    "dunewatch": ("haul-road-pit", "sandstone", "cobblestone",
        [(8,0),(8,9),(4,9),(4,14),(16,14),(16,11),(20,11)],
        [(8,5),(14,5),(14,7)], [(7,18),(11,18),(11,20),(16,20)]),
    "maharlika": ("levee-screen", "planks", "log",
        [(14,0),(14,5),(4,5),(4,8),(8,8),(8,17),(3,17)],
        [(8,12),(16,12),(16,16),(20,16)], [(19,3),(19,7),(17,7)]),
    "crossroads": ("customs-bank", "sandstone", "brick_block",
        [(6,0),(6,6),(12,6),(12,10),(18,10),(18,6),(21,6)],
        [(12,10),(12,15),(7,15),(7,12)], [(2,9),(2,15),(4,15)]),
    "boreal": ("siding-redoubt", "stonebrick", "iron_block",
        [(18,0),(18,8),(9,8),(9,5),(3,5),(3,9)],
        [(14,8),(14,17),(10,17),(10,20)], [(3,14),(6,14),(6,19),(3,19)]),
    "orkhon": ("remount-screen", "dirt", "log",
        [(11,0),(11,5),(17,5),(17,9),(21,9)],
        [(11,5),(5,5),(5,11),(2,11),(2,13)], [(9,15),(13,15),(13,17)]),
    "insurgency": ("bund-switch", "planks", "cobblestone",
        [(3,0),(3,8),(7,8),(7,12),(12,12),(12,17),(20,17)],
        [(7,8),(7,5),(13,5),(13,8),(17,8)], [(2,16),(5,16),(5,20),(8,20)]),
    "qadir": ("ridge-turn", "cobblestone", "sandstone",
        [(19,0),(19,5),(15,5),(15,9),(10,9),(10,13),(5,13),(5,18)],
        [(10,9),(10,5),(4,5),(4,8)], [(14,16),(18,16),(18,12),(20,12)]),
    "free_company": ("recovery-bays", "stonebrick", "iron_block",
        [(7,0),(7,7),(15,7),(15,4),(19,4)],
        [(7,7),(7,16),(12,16),(12,12),(17,12),(17,18)], [(2,5),(2,10),(4,10)]),
    "cinder_raiders": ("scoria-cleft", "nether_brick", "obsidian",
        [(12,0),(12,6),(7,6),(7,11),(15,11),(15,16),(20,16)],
        [(7,11),(3,11),(3,18),(10,18),(10,15)], [(17,3),(21,3),(21,9),(18,9)]),
}


def trace(points):
    for (x,z),(u,v) in zip(points,points[1:]):
        assert x == u or z == v
        while (x,z) != (u,v):
            yield x,z
            x += (u>x)-(u<x)
            z += (v>z)-(v<z)
    yield points[-1]


def excavate(owner):
    slug, lining, cap, main, spur, satellite = WORKS[owner]
    grid = {}
    foundation = defaultdict(list)
    palette = []
    def material(block, meta=0, state=None):
        key = "minecraft:" + block
        row = dict(block=key, meta=meta if isinstance(meta,list) else [meta]*4,
                   state="minecraft:"+(state or block))
        if row not in palette:
            palette.append(row)
        return palette.index(row)

    material("air")
    floor = material("planks",0,"oak_planks")
    wall = material(lining,0,"oak_planks" if lining=="planks" else lining)
    bank = material(cap,0,"oak_log[axis=y]" if cap=="log" else cap)
    step = material("oak_stairs",[3,0,2,1],"oak_stairs[facing=north,half=bottom,shape=straight,waterlogged=false]")
    brace = material("log",1,"spruce_log[axis=y]")
    rail = material("cobblestone_wall")
    gun = material("iron_block")
    barrel = material("iron_bars")
    entrance = main[0][0]
    route = set(trace(main)) | set(trace(spur))
    def stack(x,z,y,blocks):
        assert 0<=x<24 and 0<=z<24 and (x,z) not in grid
        foundation[y].append([x,z])
        grid[x,z]=[x,z,y,[[y+j,1,v]for j,v in enumerate(blocks)]+[[y+len(blocks),5-y-len(blocks),0]]]

    for x,z in sorted(route):
        if z == 0:
            stack(x,z,0,[floor])
        elif z == 1:
            stack(x,z,0,[step])
        elif z == 2:
            stack(x,z,-1,[step])
        else:
            stack(x,z,-2,[floor])
    # Cut returns cannot expose falling sand to the firing step.
    for x,z in sorted(route):
        for u,v in ((x-1,z),(x+1,z),(x,z-1),(x,z+1)):
            if (u,v) in grid or v<1:
                continue
            end = (x,z) in (main[-1],spur[-1])
            states=[wall,brace if (u+v)%4==0 else wall,bank]
            if end and v>z:
                states.extend([gun,barrel])
            elif v>=4 and (u+v)%5==0:
                states.append(rail)
            stack(u,v,-2,states)
    for i,(x,z) in enumerate(trace(satellite)):
        stack(x,z,0,[wall,brace,bank] if i%4==0 else [wall,bank])
    return dict(id=owner+"."+slug, schema=2, target="forge-1.7.10", revision=1,
        typology="earthwork",capabilities=["earthwork","defense"],housing=0,
        size=[24,5,24],min_y=-2,palette=palette,columns=list(grid.values()),
        foundation=dict(mode="cut_fill",cut=5,fill=3,datums=[dict(y=y,columns=c)for y,c in foundation.items()]),
        observed_air=[],rooms=[],circulation=dict(edges=[],stairs=[[entrance,0,1],[entrance,-1,2]],
          flights=[[[entrance,-1,3],[entrance,-1,2],[entrance,0,1],[entrance,1,0]]]),
        sockets=[dict(kind="entry",at=[entrance,1,0]),dict(kind="npc",at=[entrance,-1,3]),
                 dict(kind="guard",at=[main[-1][0],-1,main[-1][1]]),
                 dict(kind="guard",at=[spur[-1][0],-1,spur[-1][1]])],
        site=dict(homelands=[owner],districts=["FORT"],climates=[],contexts=[],requires=[],sides=[],
            materials=[],preferences=[],frontage=[24,26],depth=[24,26],attachment="any",priority=0,
            maxWater=0,minGrade=5,maxGrade=240,maxRelief=4,entryTolerance=1),
        provenance=dict(author="GVCO",study=slug,precedent="Mil-heritage 1561, mil-camp 2660, RefKit 925ac8 X13"))
