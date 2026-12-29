'Run with the StructureKit environment. Use the existing inspector GPU, scenes and asset resolver.'
import argparse
import json
import tempfile
import sys
from pathlib import Path
from PIL import Image

parser=argparse.ArgumentParser(description=__doc__)
parser.add_argument('kit',type=Path)
parser.add_argument('captures',type=Path)
parser.add_argument('--legacy',type=Path,required=True)
parser.add_argument('--pack',type=Path,action='append',default=[])
parser.add_argument('--world',type=Path,help='Saved Anvil world to inspect instead of the selected parcel')
parser.add_argument('--bounds',nargs=6,type=int,metavar=('X0','Y0','Z0','X1','Y1','Z1'))
parser.add_argument('--ground',type=int,default=0)
parser.add_argument('--components',type=Path,help='Generate all component inspection sheets')
parser.add_argument('--match',default='*')
parser.add_argument('--changed',action='store_true',help='Only render new or modified captures with the same assets and cameras')
parser.add_argument('--views',nargs='+',default=['oblique'])
args=parser.parse_args()
sys.path.insert(0,str(args.kit.resolve()))
from _tools.structurekit.inspector.legacy_assets import FINISHES
from _tools.structurekit.inspector.assets import Assets, client_jar
from _tools.structurekit.inspector.gpu import Camera, Renderer

from native import CatalogPack, GROUPS, check

assets=Path(__file__).resolve().parents[2]/'GVC/src/main/resources/assets'
root=args.captures
rows=json.loads((root/'index.json').read_bytes())
FINISHES.update(steel_plate='steel_plate',field_concrete='field_concrete')
with tempfile.TemporaryDirectory() as cache:
    overlay=Path(cache)
    pack=CatalogPack(overlay,args.legacy,assets,root)
    pack.install()
    if args.components:
        print(check(),'catalog state/connection combinations')
        for group in GROUPS.values():
            for state in group['states']:
                for mask in range(16 if 'arms' in group else 1):
                    pack.part(group,state['meta'],mask)
    # Material models must exist before the inspector opens the overlay.
    for record in rows:
        for state in json.loads((root/(record['id']+'.json')).read_bytes())['states']:
            if state['legacyId']<0:
                pack.model_for(state['block'],state['meta'])
    if args.world:
        from _tools.refkit.anvil import World, OVERWORLD, extract
        if not args.bounds:
            parser.error('--world requires inclusive --bounds')
        saved=extract(World(args.world),OVERWORLD,args.bounds)
        world_scene=pack.anvil(saved,'district')
        rows=[{'id':'district'}]
    gpu=Renderer(Assets(client_jar('1.21.11'),[overlay,*args.pack]))
    if args.components:
        cam=Camera.aim((1.9,1.7,-1.7),(.5,.5,.5),resolution=(116,116),projection='orthographic',span=1.95)
        pack.sheets(args.components,gpu,cam)
        sys.exit(0)
    report={}
    for record in rows:
        name=record['id']
        if not Path(name).match(args.match):
            continue
        if args.changed and args.views != ['all'] and not args.world and all(
                (root/(name+'-'+view+'.jpg')).is_file() and
                (root/(name+'-'+view+'.jpg')).stat().st_mtime_ns >= (root/(name+'.json')).stat().st_mtime_ns
                for view in args.views):
            continue
        if args.world:
            scene=world_scene
        else:
            row=json.loads((root/(name+'.json')).read_bytes())
            scene=pack.capture(row)
        w,h,d=scene.size
        x,z=w/2,d/2
        target=(x,h*.36,z)
        r=max(w,d,h)*1.2
        cameras={'oblique':((x-r*.68,r*.7,z-r),target),'front':((x,h*.4,-r),target),
                 'rear':((x,h*.4,d+r),target),'side':((-r,h*.4,z),target),
                 'roof':((x,h+r,z-.1),(x,0,z)),'approach':((x,2.62,-7),(x,3,0)),
                 'interior':((x,2.62,1.5),(x,2.62,d-2)),
                 'detail':((1,3,-4),(3,3,0)),'cut':((x,1.4*r,z-.1),(x,0,z))}
        if not args.world and 'viewpoint' in row:
            u,y,v=row['viewpoint']
            eye=(u+.5,y+1.62,v+.45)
            cameras['interior']=(eye,(eye[0]+.55,eye[1]-.38,v+4))
        if not args.world and '.district-' in name:
            cameras['approach']=((x+.5,2.62,z+.5),(x-8,3,z-6))
        if not args.world:
            cameras.update(row.get('cameras', {}))
        if args.world:
            ox,_,oz=scene.origin
            def shift(point):
                return (point[0]+ox,point[1]+args.ground,point[2]+oz)
            cameras={k:(shift(e),shift(a)) for k,(e,a) in cameras.items()}
        view=gpu.load(scene)
        report[name]=view.mesh.diagnostic()
        if pack.unmapped:
            report[name].extend(dict(state=k,count=v,reason='unmapped legacy material') for k,v in pack.unmapped.items())
            pack.unmapped.clear()
        for key in (cameras if args.views == ['all'] else args.views):
            eye,aim=cameras[key]
            plane = args.ground+3 if args.world else row.get('cuts', {}).get(key, 3)
            cut = key == 'cut' or (not args.world and key in row.get('cuts', {}))
            fov = 55 if args.world else row.get('fov', {}).get(key, 55)
            size = (480,360) if args.world else tuple(row.get('resolution', (480,360)))
            cam=Camera.aim(eye,aim,resolution=size,fov=fov,clip_y=plane if cut else None)
            gpu.image(view,cam).save(root/(name+'-'+key+'.jpg'),quality=93)
        view.close()
    diagnostics=root/'diagnostics.json'
    existing=json.loads(diagnostics.read_bytes()) if diagnostics.exists() else {}
    diagnostics.write_text(json.dumps({**existing,**report},indent=2))
    print(len(report),'rendered,',sum(bool(v) for v in report.values()),'with diagnostics')
    print(str(next((v for v in report.values() if v),[]))[:350])
    html=['<!doctype html><meta charset=utf-8><title>GVCO</title><style>body{background:#18212a;color:white;font:16px system-ui}figure{display:inline-block;margin:8px}img{max-width:440px}a{color:#ace}</style>']
    html.append('<a href="diagnostics.json">Model diagnostics</a> &nbsp; <a href="index.json">Block capture index</a><br>')
    for file in sorted(root.glob('*.jpg')):
        html.append(f'<figure><a href="{file.name}"><img loading="lazy" src="{file.name}"></a><figcaption>{file.stem}</figcaption></figure>')
    (root/'Catalog.html').write_text('\n'.join(html))
