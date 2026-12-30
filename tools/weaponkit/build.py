"""Generate a local, isolated review directory. Never overwrite shipped packs."""
from catalog import read, PACKS, ROOT, TACZ, parse, references, inventory, mesh
from pathlib import Path
import sys
import json
import shutil
import hashlib

def save(name, data):
    (out/name).write_text(json.dumps(data,ensure_ascii=False,separators=(',',':')),encoding='utf8')


def corpus():
    projects = []
    for file in [*TACZ.rglob('*.bbmodel'), *PACKS.glob('*/models/*.bbmodel')]:
        data = parse(file)
        projects.append(dict(file=file.name, elements=len(data['elements']), meta=data['meta'],
                             clips={a['name']:a['length'] for a in data.get('animations',[])},
                             bones=[g['name'] for g in data.get('groups',[])]))
    save('projects.json',projects)
    refs = references()
    save('references.json',refs)
    print('Reference sets',len(refs),'fully measured',sum('clips' in r for r in refs),flush=True)


def classify(rows):
    import re
    for row in rows:
        row['movingCandidates'] = [part for part in row.get('groups',[]) if re.search(
            'slide|carrier|magazine|bolt|trigger|shell|drum|feed|belt|hammer|pump|barrel|handle|lever|catch|cylinder',part,re.I)]
        row['sharing'] = [other['id'] for other in rows if other is not row and
                          row.get('wire') and other.get('wire')==row['wire']]
        row['review'] = ('Candidate' if row.get('project') else 'Existing rig' if row.get('original')
                         else 'Legacy' if row.get('wire') else 'Alternate presentation')
        if row.get('project'):
            row['action'] = {'P226':'Slide, hammer and grip-fed magazine',
                             'AK47':'Rocking magazine and reciprocating carrier',
                             'kar98k':'Lift, draw, feed, return and lock'}[row['id']]
        elif row.get('wire'):
            row['action'] = {
                'BOLT_ACTION_RIFLE':'Check bolt lift, travel and ammunition staging',
                'HANDGUN':'Determine slide, cylinder or fixed upper from parts',
                'VEHICLE_WEAPON':'Check mount and feed, suppress player-hand tracks',
                'MACHINE_GUN':'Check belt, box, lid and handle against actual feed',
                'SHOTGUN':'Separate tube, break and removable magazine actions',
                'LAUNCHER':'Check projectile visibility, breech and reuse state'
            }.get(row['family'],'Trace feed, cocking and recoil in '+row['family'])


if __name__ == '__main__':
    if len(sys.argv)<2:
        sys.exit('Usage: python build.py REVIEW_DIRECTORY [--references]')
    out = Path(sys.argv[1]).resolve()
    if out.is_relative_to(ROOT) or out.is_relative_to(TACZ):
        sys.exit('Select a review directory outside the checkouts')
    out.mkdir(parents=True,exist_ok=True)
    if '--references' in sys.argv or not (out/'references.json').exists():
        corpus()
    if '--references' in sys.argv:
        sys.exit()
    from rigs import author
    import re
    rows = list(inventory(PACKS))
    save('examples.json',list(inventory(ROOT/'HMG/eclipse/handmadeguns_Packs')))
    for row in rows:
        pack = PACKS/row['config'].split('/')[0]
        if row['model'].lower().endswith(('.json','.bbmodel')):
            model = pack/'models'/row['model']
            texture = pack/'textures/models'/row['texture']
            row['original'] = row['id']+'.original'
            files = [str(model)]
            if model.suffix=='.json':
                files.append(str(texture))
                for line in row['motion'].get('Animations',[]):
                    files.extend(str(pack/'animations'/a.strip()) for a in line.split(','))
            row['sources'] = files
        if row['model'].lower().endswith(('.obj','.mqo')):
            source = pack/'models'/row['model']
            if not source.is_file() or not row.get('faces'):
                continue
            texture = pack/'textures/models'/row['texture']
            if texture.is_file():
                row['atlas'] = hashlib.sha256(texture.read_bytes()).hexdigest()[:16]+'.png'
                shutil.copyfile(texture,out/row['atlas'])
            name = hashlib.sha256(source.read_bytes()).hexdigest()[:16]
            row['wire'] = name+'.json'
            if not (out/row['wire']).exists():
                save(row['wire'],mesh(source))
        if row['config'] in ('GVCguns/guns/AK47.txt','GVCguns/guns/SIG_P226.txt','GVCguns/guns/kar98k.txt'):
            project = out/(row['id']+'.bbmodel')
            try:
                author(row['id'],project)
            except (ValueError,OSError) as failure:
                row['work']='Reference hold: '+str(failure)
                row['issues'].append(row['work'])
                continue
            row['project']=project.name
            config = read(PACKS/row['config'])
            candidate = re.sub(r'(?m)^([ \t]*)ObjModel,[^\r\n]+',lambda match:
                               match[1]+'BlockbenchModel,'+row['project'],config,count=1)
            if candidate.count('BlockbenchModel,') != 1:
                raise ValueError(row['config'])
            row['candidate'] = row['project']+'.txt'
            (out/row['candidate']).write_text(candidate,encoding='utf8')
            row['issues'].append('Candidate only: check legacy part directives, attachments, hands and native playback')
    classify(rows)
    save('catalog.json',rows)
    for file in ('index.html','surface_view.js','viewer.js','comparison.js','compare.html'):
        shutil.copyfile(Path(__file__).with_name(file),out/file)
    print(len(rows),'registrations',sum('project' in r for r in rows),'review projects')
