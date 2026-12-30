"""Measure local geometry independently of display/animation lookup failures."""
from collections import Counter
from pathlib import Path
import json
import sys
from PIL import Image
from catalog import PACKS, TACZ, mesh, parse


def measure(path):
    data=parse(path)
    parts=data.get('elements',[])
    resolution=data.get('resolution',{})
    for geo in data.get('minecraft:geometry',[]):
        resolution=geo.get('description',{})
        parts.extend(c for b in geo['bones'] for c in b.get('cubes',[]))
    shapes=Counter()
    for item in parts:
        kind=item.get('type','cube')
        shapes[kind]+=1
        if kind=='cube':
            shapes['rotated']+=any(abs(v%90)>.001 for v in item.get('rotation',[0,0,0]))
            sizes=item.get('size') or [abs(a-b) for a,b in zip(item['from'],item['to'])]
            shapes['thin']+=min(sizes)<.25
            shapes['bevel_angle']+=any(0<abs(v)<15 for v in item.get('rotation',[0,0,0]))
        if kind=='mesh':
            shapes['polygons']+=len(item['faces'])
    size=[resolution.get('texture_'+axis,resolution.get(axis)) for axis in ('width','height')]
    return dict(shapes=shapes,uv=size)


def audit(out):
    report=out/'geometry-reference.json'
    previous=json.loads(report.read_bytes()) if report.exists() else {}
    result={}
    files=set(TACZ.rglob('geo_models/gun/**/*.json')) | set(TACZ.rglob('*.bbmodel'))
    for f in sorted(files):
        key=f.relative_to(TACZ).as_posix()
        version=[f.stat().st_size,f.stat().st_mtime_ns]
        if previous.get(key,{}).get('version')==version:
            result[key]=previous[key]
            continue
        try:
            info=measure(f)
            if 'geo_models' in f.parts:
                assets=f.parents[len(f.parts)-f.parts.index('geo_models')-1]
                atlas=assets/'textures/gun/uv'/(f.stem.removesuffix('_geo').removesuffix('.geo')+'.png')
                if atlas.is_file():
                    with Image.open(atlas) as image:
                        info['pixels']=image.size
            result[key]=dict(version=version,**info)
        except (ValueError,KeyError,TypeError,IndexError) as err:
            result[key]=dict(error=str(err)[:140])
    for path in sorted(PACKS.glob('*/models/*')):
        if path.suffix.lower() not in ('.obj','.mqo'):continue
        key='HMG/'+path.relative_to(PACKS).as_posix()
        version=[path.stat().st_size,path.stat().st_mtime_ns]
        if previous.get(key,{}).get('version')==version:
            result[key]=previous[key]
            continue
        try:
            data=mesh(path)
            sizes=Counter(len(f) for f in data['faces'])
            result[key]=dict(version=version,faces=len(data['faces']),sides=sizes,
                             explicitNormals=path.suffix.lower()=='.obj' and 'vn ' in path.read_text(errors='ignore'))
            mesh.cache_clear()
        except (ValueError,IndexError,UnicodeError) as err:
            result[key]=dict(error=str(err)[:120])
    report.write_text(json.dumps(result,indent=1),encoding='utf8')
    for hmg in [False,True]:
        rows=[v for k,v in result.items() if k.startswith('HMG/')==hmg]
        totals=Counter()
        for v in rows:totals.update(v.get('shapes',{}))
        print('HMG' if hmg else 'TaCZ',len(rows),totals,sum('error' in v for v in rows),'errors')
    for k,v in result.items():
        if Path(k).name in ['ak47_geo.json','kar98_geo.json','p226.geo.json','m16a1_geo.json','m700_geo.json','glock_17_geo.json','m1911_geo.json']:
            print(Path(k).stem,v.get('shapes'),v.get('pixels'))


if __name__=='__main__':
    audit(Path(sys.argv[1]))

