"""Small integration corpus. No civilization library is authored here."""
import argparse
from pathlib import Path

from site_compiler import ASSETS, tools, compile_site, publish


def example(bindings, key, w, d, roles, *, owner='*', rank=10, district=(), outdoor=False,
            corner=False, step=False, double=False, wings=False, side=False):
    Build, exchange, materials = bindings
    b = Build(key)
    wall='minecraft:stone_bricks'
    wood='minecraft:oak_planks'
    entry=max(4,w//2) if side else w//2
    walk, pads, rooms, bodies, roofs, fixtures, datums = set(), {}, [], [], [], [], []
    flights=[]
    def tile(x,y,z):
        pads[x,z]=y
        b.set(x,y,z,'minecraft:cobblestone' if outdoor else wood)
        for h in range(y+1,y+4):
            walk.add((x,h,z))

    def point(name,x,y,z,**props):
        fixtures.append(dict(kind=name,at=[x,y,z],**props))

    def chamber(name,program,x0,z0,x1,z1,y):
        bodies.append(dict(id=name,bounds=[x0,y,z0,x1+1,y+5,z1+1]))
        roofs.append(dict(mass=name,section=[x0,y+4,z0,x1+1,y+5,z1+1],junction='capped'))
        for x in range(x0,x1+1):
            for z in range(z0,z1+1):
                tile(x,y,z)
                if x in (x0,x1) or z in (z0,z1):
                    for up in (1,2,3):
                        b.set(x,y+up,z,'minecraft:glass' if up==2 and x not in (x0,x1) and x%3==1 else wall)
                b.set(x,y+4,z,'minecraft:stone_bricks')
        for x in range(x0,x1+1):
            b.set(x,y+5,z,'minecraft:stone_bricks')
        b.set(x1-1,y+3,z1-1,'minecraft:glowstone')
        rooms.append(dict(id=name,purpose=program,floor=y,approach=[x0+2,y+1,z0+2],
                          bounds=[[y,z,x0+1,x1-x0-1] for z in range(z0+1,z1)]))

    def opening(x,y,z):
        for j in [1,2,3]:
            b.cells.pop((x,y+j,z),None)

    def furnish(x,y,z,material,program):
        b.set(x,y,z,material)
        point('furniture',x,y,z,role=program,approach=[x-1 if x==w-2 else x+1,y,z])

    if outdoor:
        for z in range(d):
            for x in range(w):
                if z>2 and 0<x<w-1 and x!=entry:continue
                tile(x,0,z)
        rooms.append(dict(id='crossing',purpose='public approach',floor=0,
                          approach=[entry,1,2],bounds=[[0,2,0,w]]))
        for x in (0,w-1):
            b.set(x,1,0,wall)
            b.set(x,2,0,'minecraft:glowstone')
        point('activity',entry,1,2)
    elif double or wings:
        # The crossbar carries circulation. No planner may reserve both dormitory strips.
        length=d-1
        u=entry-2 if wings else entry-1
        v=entry+2 if wings else entry+1
        chamber('west','sleeping quarters',0,0,u-1,length,0)
        chamber('east','duty and stores',v+1,0,w-1,length,0)
        line=d//2
        for x in range(u,v+1):
            for z in range(line-1,line+2):
                tile(x,0,z)
                b.set(x,4,z,wood)
        for z in range(line):tile(entry,0,z)
        for x in [u-1,v+1]:opening(x,0,line)
        bodies.append(dict(id='link',bounds=[u,0,line-1,v+1,5,line+2]))
        roofs.append(dict(mass='link',section=[u,4,line-1,v+1,5,line+2],junction='below wings'))
        for z in range(2,length-2,3):
            b.bed(1,1,z,'south')
            point('furniture',1,1,z,role='bunk',approach=[2,1,z])
        furnish(v+2,1,3,'minecraft:bookshelf','duty desk')
        point('guard',entry,1,line)
        point('loot',w-2,1,length-1,role='BARRACKS',approach=[w-3,1,length-1])
    else:
        end=d-1 if not step else d-7
        chamber('public','common room' if 'housing' in roles else 'public service',0,0,w-1,end,0)
        opening(entry,0,0)
        if 'housing' in roles:
            # A transverse wall with a clear passage, bedroom, kitchen and living area.
            mid=end//2
            for x in range(1,w-1):
                if x!=entry:
                    for y in range(1,4):b.set(x,y,mid,wood)
            for z in range(1,mid):
                if z!=2:
                    for y in range(1,4):b.set(3,y,z,wood)
            rooms[0].update(bounds=[[0,z,4,w-5] for z in range(1,mid)],approach=[entry,1,2])
            rooms.extend([dict(id='sleep',purpose='bedroom',floor=0,bounds=[[0,z,1,w-2]for z in range(mid+1,end)],approach=[entry,1,end-1]),
                          dict(id='food',purpose='kitchen',floor=0,bounds=[[0,z,1,2] for z in range(1,mid)],approach=[2,1,2])])
            b.bed(1,1,mid+1,'south')
            point('furniture',1,1,mid+1,role='bed',approach=[2,1,mid+1])
            furnish(1,1,1,'minecraft:crafting_table','food preparation')
            furnish(w-2 if side else w-3,1,2,'minecraft:bookshelf','living area')
            point('shelter',entry,1,end-1)
        else:
            furnish(1,1,2,'minecraft:bookshelf','records')
        if corner:
            side_x=w-4
            for z in range(end-2,end+1):
                for x in range(side_x,w):
                    for y in range(6):
                        b.cells.pop((x,y,z),None)
                        walk.discard((x,y,z))
                    del pads[x,z]
            for x in range(side_x,w):
                for y in range(1,4):b.set(x,y,end-3,wall)
            for z in range(end-2,end+1):
                for y in range(1,4):b.set(side_x-1,y,z,wall)
            rooms[0]['bounds']=[[0,z,1,(side_x-2 if z>=end-3 else w-2)]for z in range(1,end)]
            opening(w-1,0,2)
        if step:
            chamber('rear','upper workshop',0,end+3,w-1,d-1,2)
            opening(entry,0,end)
            opening(entry,2,end+3)
            flights.append([[entry,1,end],[entry,1,end+1],[entry,2,end+2],[entry,3,end+3]])
            for i in (1,2):
                tile(entry,i-1,end+i)
                walk.add((entry,i+3,end+i))
                b.set(entry,i,end+i,'minecraft:oak_stairs[facing=south,half=bottom,shape=straight,waterlogged=false]')
            furnish(1,3,end+4,'minecraft:crafting_table','workbench')
        if 'defense' in roles:point('guard',entry,1,3)
        if 'storage' in roles:point('loot',w-2,1,1,role='SUPPLY',approach=[w-3,1,1])
    point('entry',entry,1,0)
    station=(entry,1,1)
    point('npc',*station)
    if 'worship' in roles:
        furnish(1,1,5,'minecraft:bookshelf','retained sanctuary')
        point('worship',entry-1,1,5)
    if 'manufacturing' in roles and not step:
        furnish(1,1,4,'minecraft:crafting_table','workbench')
    if not outdoor:point('activity',entry,1,0)
    for j,role in enumerate(['administration','recruitment','commerce','weapons']):
        if role in roles:point('service',entry,1,2+j,role=role)
    if 'housing' in roles and not any(t['kind']=='shelter' for t in fixtures):
        point('shelter',2,1,2)
    ceiling=max(y for x,y,z in walk | set(b.cells))+1
    void=walk-set(b.cells)
    for y in sorted(set(pads.values())):
        datums.append(dict(y=y,columns=[[x,z]for (x,z),t in sorted(pads.items()) if t==y]))
    parts=[dict(id='street-plane',kind='frontage',cells=[[x,y,z]for x,y,z in b.cells if z==0])]
    design=dict(id=key,revision=1,size=[w,ceiling,d],min_y=0,
                profile=dict(style='acceptance',homeland=owner),provenance=dict(author='GVCO offline contracts'),
                typology=key.split('.',1)[-1],capabilities=roles,housing=2 if 'housing' in roles else 0,
                site=dict(homelands=[owner],districts=list(district),priority=rank,
                          attachment='joined' if side else 'any',sides=['left','right'] if side else [],
                          frontage=[w,w+(0 if side else 32)],depth=[d,d+48],climates=[],contexts=[],
                          requires=['frontage'],materials=['minecraft:planks'] if not outdoor else [],
                          preferences=['timber'] if owner!='*' else [],maxWater=0,
                          minGrade=1,maxGrade=255,maxRelief=6,entryTolerance=1),
                foundation=dict(mode='cut_fill',cut=4,fill=4,datums=datums),
                footprint=exchange.spans({(x,y,z)for (x,z),y in pads.items()}),
                volumes=bodies,floors=sorted(set(pads.values())),assemblies=parts,roofs=roofs,
                facades=[dict(order='street-plane',returnSides=['east'] if corner else [])],
                connections=[dict(id='front',kind='road',at=[entry,1,0],facing='north')],
                sockets=fixtures,rooms=rooms,circulation=dict(edges=[['front',r['id']] for r in rooms],
                    stairs=[p for run in flights for p in run[1:-1]],flights=flights))
    return compile_site(exchange,b,design,void,pads,materials=materials)


def corpus(bindings):
    yield example(bindings,'proof.household',9,10,['housing','activity'])
    yield example(bindings,'proof.corner-exchange',10,11,['commerce','administration','activity'],corner=True)
    yield example(bindings,'proof.kiosk',8,8,['commerce','administration','activity'],rank=1)
    yield example(bindings,'proof.reused-chapel',9,10,['recruitment','worship','defense'],owner='northline',rank=90)
    yield example(bindings,'proof.levy-office',8,9,['recruitment','administration','defense'])
    yield example(bindings,'proof.repair-court',8,8,['manufacturing','storage'],rank=5)
    yield example(bindings,'proof.attached',7,10,['housing','commerce','activity'],side=True)
    yield example(bindings,'proof.steps',9,15,['manufacturing','storage'],step=True,rank=35)
    yield example(bindings,'proof.compound',13,13,['defense','storage','lodging'],double=True)
    yield example(bindings,'proof.wings',17,19,['defense','storage','lodging'],wings=True,rank=70)
    yield example(bindings,'proof.walkway',7,7,['public_space','activity','footpath'],outdoor=True)


if __name__=='__main__':
    parser=argparse.ArgumentParser()
    parser.add_argument('kit',type=Path)
    parser.add_argument('out',type=Path)
    args=parser.parse_args()
    packs=list(corpus(tools(args.kit)))
    records=[publish(a,args.out) for a in packs]
    (args.out/'manifest.txt').write_text(''.join(f'{k} {sha}\n' for k,sha in records))
    print(len(records),'contracts')
