'Summarize native capture geometry, entry clearance and matched pairs.'
import argparse
import hashlib
import html
import json
from collections import defaultdict
from pathlib import Path
import numpy as np


def inspect(row):
    w,h,d=row['size']
    data=np.asarray(row['blocks'],dtype=np.uint16).reshape(h,d,w)
    # Foundation is layer zero. The parcel deck is layer one.
    volume=data!=0
    for i,state in enumerate(row['states'],1):
        if state['legacyId']==0:
            volume[data==i]=False
    digest=hashlib.sha256(bytes(str(data.shape),'ascii')+np.packbits(volume).tobytes()).hexdigest()
    openings=volume[1,0] & ~volume[2:4,0].any(axis=0)
    # Follow the actual door plane through a porch. Count a hand-openable
    # leaf separately from a solid obstruction or a full double opening.
    doors={i for i,v in enumerate(row['states'],1) if v['legacyId']==64}
    thresholds=np.nonzero(np.isin(data[2,:4],list(doors)))[1]
    blocked=volume[2:4,1].any(axis=0)
    width=max((len(run) for run in ''.join('1' if v else ' ' for v in openings & ~blocked).split()),default=0)
    shape=volume[1].sum()
    threshold=bool(len(thresholds))
    return dict(geometry=digest,occupied=int(volume.sum()),footprint=int(shape),
                clearFrontWidth=width,manualDoors=len(thresholds),
                review=[] if width>=2 or threshold else ['inspect threshold'])


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('folder',type=Path)
    parser.add_argument('--before',type=Path)
    args=parser.parse_args()
    root=args.folder
    rows=json.loads((root/'index.json').read_bytes())
    groups=defaultdict(lambda:defaultdict(list))
    results={}
    for row in rows:
        name=row['id']
        case=json.loads((root/(name+'.json')).read_bytes())
        result=results[name]=inspect(case)
        groups[name.split('-')[0],row['family']][result['geometry']].append(name)
    duplicates=[]
    for group in groups.values():
        for same in group.values():
            if len(same)>1:
                duplicates.append(same)
                for name in same:
                    results[name]['review'].append('repeated occupancy')
    report=dict(parcels=results,duplicates=duplicates)
    (root/'geometry.json').write_text(json.dumps(report,indent=2))
    print(len(results),'captures,',len(groups),'style/use groups,',len(duplicates),'duplicate sets,',
          sum(r['clearFrontWidth']<2 and not r['manualDoors'] for r in results.values()),'fronts without a two-cell approach or a hand-operated door')
    if args.before:
        page=['<!doctype html><meta charset=utf-8><title>GVCO renovation</title>',
              '<style>body{font:16px system-ui;background:#18232c;color:white;margin:3%}img{width:46%;margin-right:1%}a{color:#bdf}</style>',
              '<h1>GVCO parcel comparison</h1><p>Earlier plans on the left. Revision 6 on the right.</p>',
              '<a href="After/Catalog.html">Views</a> &middot; <a href="After/geometry.json">Geometry</a> &middot; <a href="After/diagnostics.json">Assets</a>']
        for old in sorted(args.before.glob('*.jpg')):
            new=root/old.name
            if new.is_file():
                page.append('<h3>'+html.escape(old.stem)+'</h3>')
                for file in (old,new):
                    url=html.escape(file.relative_to(root.parent).as_posix())
                    page.append(f'<a href="{url}"><img loading="lazy" src="{url}"></a>')
        output='Comparison.html' if root.name=='After' else root.name+'-Comparison.html'
        (root.parent/output).write_text('\n'.join(page),encoding='utf8')


if __name__=='__main__':
    main()
