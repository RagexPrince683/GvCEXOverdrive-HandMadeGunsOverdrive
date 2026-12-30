"""Assemble the offline comparison without including any third-party editable asset."""
import base64
import gzip
import json
import re
import shutil
from pathlib import Path
import sys


def build(folder,session):
    src=Path(__file__).parent
    for filename in ('surface_view.js','review.js','review.html'):
        shutil.copyfile(src/filename,folder/filename)
    labels=['AK-47','Kar98k','SIG Sauer P226']
    highlights=[['Receiver roll and transverse pressing','Vented wood fore-end','Curved magazine and pressings'],
                ['Comb, wrist and cheek','Turned bridge and swept handle','Rolled front hood'],
                ['Slide shoulders and serrations','Round bushing and crown','Grip swell and hardware']]
    findings=['The rounded cover carries the highlight across three pressed ribs. The thin notch edges still shimmer at distance. Watch the left wrist below the receiver during withdrawal.',
              'The wrist curves continuously into the comb. The bolt handle has a smooth bend and a rounded end. The charging hand obscures the round stack near the top of the stroke.',
              'The slide shoulder rolls into a flat sight rib. The moulded grip is very dark under the default game light. The magazine moves close to the HUD at the bottom of the cycle.']
    poses={'Idle':(0,25,'idle','Hip'),'ADS':(0,43,'idle','ADS'),'Fire':(0,49,'shoot','ADS'),
           'Partial':(0,88,'reload_tactical','Hip'),'Walk':(0,157,'walk_forward','Hip'),
           'Sprint':(0,181,'run','Hip'),'Swap':(0,217,'put_away','Hip'),
           'Empty':(1,30,'reload_empty','Hip'),'Side':(1,115,'idle','Orbit'),
           'Front':(1,151,'idle','Orbit'),'Interrupt':(1,199,'reload_tactical','Hip')}
    table={}
    entries=re.findall(r'WK pose (\d+) (\d+) (\d+) (\d+) (\S+) (\S+) sprint=(\w+)',(session/'game.log').read_text(errors='replace'))
    csv=['item,stack,tick,frame,ammunition,ads,action,sprint']
    selected=[r for r in json.loads((folder/'catalog.json').read_bytes()) if r.get('project')]
    if len(selected)!=3:raise ValueError('Only the three benchmarks are authorized')
    for i,r in enumerate(selected):
        name=r['id']
        project=folder/r['project']
        log={}
        for scenario,t,f,ammo,ads,clip,sprint in entries:
            if int(scenario)//2!=i+1:continue
            key=int(scenario)%2,int(t)
            if key in log:continue
            log[key]=max(0,int(f)-1)
            csv.append(','.join([name,'empty' if key[0] else 'partial',t,str(log[key]),ammo,ads,clip,sprint]))
        def nearest(offset,tick):
            sample=min((p for p in log if p[0]==offset),key=lambda p:abs(p[1]-tick))
            return log[sample]
        marks={label:[nearest(index,n),clip,view] for label,(index,n,clip,view) in poses.items()}
        marks['Draw']=[0,'draw','Hip']
        if i==1:marks['Bolt']=[nearest(0,61),'bolt','Hip']
        labels_by_id={'production':'HMG preview / unapproved','legacy':'Original HMG / '+labels[i],'TaCZ':'TaCZ / '+labels[i],
           'ak74m':'TaCZ / AK-74M','m700':'TaCZ / M700','m1911':'TaCZ / M1911','glock_17':'TaCZ / Glock 17'}
        refs=[[tag,label] for tag,label in labels_by_id.items() if (folder/(name+'-'+tag+'-side.png')).is_file()]
        if len(refs)<4:raise ValueError('Incomplete comparison '+name)
        raw=Path(str(project)+'.poses.json').read_bytes()
        clips=json.loads(raw)[1]
        # Resolve actual project names rather than assuming an alias used by
        # another authoring convention. Missing actions remain visible as gaps.
        marks={label:mark for label,mark in marks.items() if mark[1] in clips or label in ('Front','Side')}
        if i==0:
            findings[0]='REJECTED. This is the historical AK-47 retained for comparison. The TaCZ AK-74M is a third-party reference. The handguard bulges, the receiver lacks formed transitions and the stock and magazine profiles fail the real-photo review.'
        data=json.loads(project.read_bytes())
        blob=base64.b64encode(gzip.compress(raw,compresslevel=3,mtime=0)).decode()
        table[name]=dict(id=name,label=labels[i],exposure=[.72,1.02,1.095][i],project=project.name,marks=marks,skin=data['textures'][0]['source'],
                         rig=blob,details=highlights[i],sources=refs,findings=findings[i],
                         accuracy='The 70 degree offline lens uses the accepted camera. Studio brightness is calibrated per recording. Compare the same views in Similarity.csv.')
    (folder/'Capture.csv').write_text('\n'.join(csv),encoding='utf8')
    (folder/'models.js').write_text('const models='+json.dumps(table,separators=(',',':'))+';\n',encoding='utf8')


if __name__=='__main__':
    build(Path(sys.argv[1]),Path(sys.argv[2]))

