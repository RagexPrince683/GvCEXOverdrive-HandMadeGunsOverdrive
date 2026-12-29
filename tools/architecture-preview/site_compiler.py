"""Compile immutable StructureKit designs into RefKit exchange columns and GVCO contracts."""
import argparse
import gzip
import hashlib
import json
import re
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
ASSETS = next((HERE.parents[1] / 'GVC/src/main/resources/assets').glob('*/architecture'))
KEY = re.compile('[a-z][a-z0-9_.-]{0,79}')


def tools(kit):
    sys.path.insert(0, str(kit.resolve()))
    from _tools.structurekit.core import Build
    from _tools.refkit.architecture import exchange
    from _tools.refkit.architecture.materials_gvco import ArchitecturalMaterials
    return Build, exchange, ArchitecturalMaterials(ASSETS / 'catalog.json')


def publish(document, folder):
    name = document['id']
    if not KEY.fullmatch(name) or document['revision'] < 1:
        raise ValueError('invalid identity')
    raw = json.dumps(document, ensure_ascii=False, allow_nan=False, sort_keys=True,
                     separators=(',', ':')).encode()
    if len(raw) > 4194304:
        raise ValueError('package exceeds 4 MiB')
    sha = hashlib.sha256(raw).hexdigest()
    folder.mkdir(parents=True, exist_ok=True)
    filename = f"{name}@{document['revision']}.gvca.json.gz"
    path = folder / filename
    if path.exists() and gzip.decompress(path.read_bytes()) != raw:
        raise ValueError(f'{filename} changed, publish a new revision')
    if not path.exists():
        with path.open('xb') as stream:
            stream.write(gzip.compress(raw, mtime=0))
    return filename, sha


def compile_site(exchange, build, design, void, footings, *, observed=(), materials=None, substitutions=None):
    """Accept a finished Build, including a union of already transformed component builds."""
    verify(build.cells, design, set(void), footings)
    previous = exchange.SYMMETRIC.copy()
    try:
        exchange.SYMMETRIC.update({"crafting_table", "brick_block", "glowstone", "nether_brick", "dirt", "gold_block"})
        out = exchange.encode(design, build.cells, set(void), set(observed), footings,
                              substitutions or {}, materials=materials)
    finally:
        exchange.SYMMETRIC.intersection_update(previous)
    out['schema'] = 2
    return out


def verify(cells, a, air, pads):
    w, h, d = a['size']
    if not a['capabilities'] or not a['rooms'] or not pads:
        raise ValueError('no program or ground contract')
    for k in a['capabilities']:
        if not KEY.fullmatch(k):
            raise ValueError('invalid capability '+k)
    blocks = {k: v.split('[')[0] for k, v in cells.items()}
    stairs = set(map(tuple, a['circulation']['stairs']))
    entries = [tuple(k['at']) for k in a['sockets'] if k['kind']=='entry']
    if len(entries)!=1 or entries[0][2]!=0 or entries[0][1]!=1:
        raise ValueError('one front threshold is required')
    def standing(p):
        x,y,z = p
        return (p in air and (x,y+1,z) in air and (x,y-1,z) in cells
                and (x,y-1,z) not in stairs)
    usable = {p for p in air if standing(p)}
    links = {k:set() for k in usable}
    for x,y,z in usable:
        for dx,dz in [(1,0),(0,1)]:
            n=(x+dx,y,z+dz)
            if n in usable:
                links[x,y,z].add(n)
                links[n].add((x,y,z))
    for flight in a['circulation'].get('flights',[]):
        pts = list(map(tuple,flight))
        if len(pts)<3 or pts[0] not in usable or pts[-1] not in usable:
            raise ValueError('missing landing')
        for j,(x,y,z) in enumerate(pts[1:-1],1):
            prev,nxt=pts[j-1],pts[j+1]
            if (x,y,z) not in stairs or not blocks[x,y,z].endswith('_stairs'):
                raise ValueError('missing stair')
            if (y!=prev[1]+int(j>1) or nxt[1]!=y+1 or
                    any((x,y+i,z) not in air for i in (1,2,3))):
                raise ValueError('stair headroom or rise')
            direction=(x-prev[0],z-prev[2])
            face={(0,1):'south',(0,-1):'north',(1,0):'east',(-1,0):'west'}.get(direction)
            if (nxt[0]-x,nxt[2]-z)!=direction or 'facing='+str(face) not in cells[x,y,z]:
                raise ValueError('stair orientation')
        links[pts[0]].add(pts[-1])
        links[pts[-1]].add(pts[0])
    seen=set()
    todo=[entries[0]]
    while todo:
        p=todo.pop()
        if p not in seen:
            if p not in usable:
                raise ValueError('blocked entrance')
            seen.add(p)
            todo.extend(links[p]-seen)
    reserved=set()
    ids={'front'}
    for room in a['rooms']:
        place=tuple(room['approach'])
        if room['id'] in ids or not room['purpose'] or place not in seen:
            raise ValueError('unreachable room '+room['id'])
        ids.add(room['id'])
        inside={(x,y+1,z) for y,z,l,n in room['bounds'] for x in range(l,l+n)}
        if inside & reserved:raise ValueError('overlapping spatial program '+room['id'])
        reserved.update(inside)
        if place not in inside or len(inside & seen)<2:
            raise ValueError('unusable room '+room['id'])
    graph={'front'}
    for _ in ids:
        for x,y in a['circulation']['edges']:
            if x not in ids or y not in ids:
                raise ValueError('unknown room')
            if x in graph or y in graph:graph.update((x,y))
    if graph!=ids:raise ValueError('disconnected program')
    fixtures=set()
    for item in a['sockets']:
        loc=tuple(item['at'])
        if item['kind'] in ('furniture','loot'):
            x,y,z=loc
            u,v,w=item['approach']
            if loc in fixtures or y!=v or abs(x-u)+abs(z-w)!=1:
                raise ValueError(f'{a["id"]} duplicate fixture or invalid approach {item}')
            fixtures.add(loc)
        if item['kind']=='furniture':
            if loc not in cells or tuple(item['approach']) not in seen:
                raise ValueError(f'{a["id"]} fixture or clearance missing {item}')
        elif item['kind']=='loot':
            if not standing(loc) or tuple(item['approach']) not in seen:
                raise ValueError('unusable supply point')
        elif loc not in seen:raise ValueError('unreachable '+item['kind'])
    support={}
    for x,y,z in cells:
        support[x,z]=min(y,support.get((x,z),y))
    for x,z in pads:
        if pads[x,z]!=support.get((x,z)):
            raise ValueError('datum must terminate at first occupied cell')
    return len(seen)


def from_recipe(recipe, bindings):
    """Text input in StructureKit coordinates. Inclusive boxes. Air and unknown are never aliases."""
    Build, exchange, materials = bindings
    doc = dict(recipe)
    build = Build(doc['id'])
    air,observed,footings=set(),set(),{}
    for kind,lo,hi in doc.pop('parts'):
        if any(i>j for i,j in zip(lo,hi)):
            raise ValueError('inverted assembly')
        x,y,z=lo
        u,v,w=hi
        if any(i<0 or i>=limit for i,limit in zip((x,z,u,w),[doc['size'][0],doc['size'][2]]*2)) or y<doc['min_y'] or v>=doc['size'][1]:
            raise ValueError('assembly outside design')
        for iy in range(y,v+1):
            for iz in range(z,w+1):
                for ix in range(x,u+1):
                    pt=(ix,iy,iz)
                    if kind=='void':air.add(pt)
                    elif kind=='observed':observed.add(pt)
                    elif kind=='pad':
                        if (ix,iz) in footings:raise ValueError('duplicate footing')
                        footings[ix,iz]=iy
                    else:
                        if kind.endswith(':air'):raise ValueError('use void or observed')
                        if pt in build.cells and build.cells[pt]!=kind:raise ValueError('assembly collision '+str(pt))
                        build.set(*pt,kind)
    return compile_site(exchange,build,doc,air,footings,observed=observed,materials=materials,
                        substitutions=doc.pop('substitutions',{}))


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('kit',type=Path)
    parser.add_argument('source',type=Path)
    parser.add_argument('out',type=Path)
    options=parser.parse_args()
    binding=tools(options.kit)
    docs=[from_recipe(x,binding) for x in json.loads(options.source.read_text(encoding='utf-8-sig'))]
    for a in docs:
        name,sha=publish(a,options.out)
        print(name,sha)


if __name__=='__main__':
    main()
