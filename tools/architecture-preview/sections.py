'Rebuild the compact street-section handoff from measured Berlin and Koblenz schematics.'
import argparse
import csv
import hashlib
import json
import sys
from pathlib import Path
import numpy as np

parser=argparse.ArgumentParser(description=__doc__)
parser.add_argument('kit',type=Path)
parser.add_argument('berlin',type=Path)
parser.add_argument('koblenz',type=Path)
parser.add_argument('--write',action='store_true')
args=parser.parse_args()
sys.path.insert(0,str(args.kit.resolve()))
from _tools.refkit.schematics import read_schematic

sources=[]
with (args.berlin/'manifest.csv').open(encoding='utf-8-sig') as manifest:
    for row in csv.DictReader(manifest):
        if row['category'].lower()=='residential' and 12<=int(row['width'])<=16:
            sources.append(('berlin',args.berlin/row['schem']))
for record in json.loads((args.koblenz/'placement-manifest.json').read_bytes())['packages']:
    if record['id'].endswith('-sample-house'):
        sources.append(('koblenz',args.koblenz/record['files'][0]))

records=[]
for town,source in sorted(sources):
    ref=read_schematic(source)
    w,h,d=ref.size
    names=[p['state'].split('[')[0].split(':')[-1] for p in ref.palette]
    def find(predicate):
        return np.isin(ref.blocks,[i for i,name in enumerate(names) if predicate(name)])
    entries=np.argwhere(find(lambda name:name.endswith('_door')))
    y,z,x=map(int,min(entries,key=lambda v:(v[1],v[0])))
    glazing=find(lambda name:'glass' in name)
    shops=int(glazing[y:y+4,z+1].sum())>int(glazing[y:y+4,z].sum())
    first=next(k for k in range(6,13) if glazing[k,z].any())
    second=next(k for k in range(first+2,18) if glazing[k,z].any() and not glazing[k-1,z].any())
    intervals=[]
    for left in np.flatnonzero(glazing[first,z]):
        if intervals and intervals[-1][1]==left:
            intervals[-1][1]+=1
        else:
            intervals.append([int(left),int(left)+1])
    front=ref.blocks[first,z]
    active=[i for i,token in enumerate(front) if not names[token].endswith('air')]
    facade_width=active[-1]-active[0]+1
    records.append(dict(id=source.stem,town=town,source_sha256=hashlib.sha256(source.read_bytes()).hexdigest(),
                        size=list(map(int,ref.size)),threshold=[x,y,z],windows=intervals,
                        wall=[active[0],facade_width],storey=second-first,
                        firstSill=first-y,shopRecess=int(shops),openingCount=int(glazing[:,z].sum())))
profiles=json.loads((args.kit/'Minecraft References/architecture/catalog.json').read_bytes())
grammar={key:dict(form=v['form'],roof=v['roof']) for key,v in profiles['profiles'].items()}
# RefKit's free-company profile predates the separator used by the mod.
registry=json.loads(next((Path(__file__).resolve().parents[2]/'GVC/src/main/resources/assets').glob('*/architecture/catalog.json')).read_bytes())['palettes']
profiles_by_id={key.replace('_',''):value for key,value in grammar.items()}
grammar={key:profiles_by_id[key.replace('_','')] for key in registry}
if len(records)<10 or len(grammar)!=11:
    raise ValueError('Incomplete source catalog')
for row in records:
    assert 4<=row['storey']<=6 and 0<=row['threshold'][2]<=4 and row['windows'],row['id']
    print(row['id'],row['size'],row['threshold'],row['storey'],row['shopRecess'])
resource=next((Path(__file__).resolve().parents[2]/'GVC/src/main/resources/assets').glob('*/architecture/catalog.json'))
output=resource.with_name('street_sections.json')
payload=json.dumps(dict(version=1,sections=records,profiles=grammar),indent=2,sort_keys=True,ensure_ascii=False)+'\n'
if args.write:
    output.write_bytes(payload.encode())
elif output.read_bytes()!=payload.encode():
    raise ValueError('Source changed. Review measurements before --write and bump the design version for shipped changes.')
