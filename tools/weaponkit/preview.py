"""Stage an opt-in HMG client build. Production sources and resources are read-only."""
import json
import re
import shutil
import sys
import tempfile
import uuid
from pathlib import Path
from catalog import PACKS, ROOT, read

LABEL = 'New-HMG Assets'
CATEGORY = 'WEAPONKIT_PREVIEW'
PACK = 'ZZWeaponKitReview'
PREFIX = 'WeaponKit_'
JAVA = ROOT/'HMG/src/main/java'
NAMES = ('AK47','kar98k','P226')


def replace_once(path, old, new):
    source = path.read_bytes()
    if source.count(old.encode()) != 1:
        raise ValueError(f'Expected one occurrence of {old} in {path}')
    path.write_bytes(source.replace(old.encode(),new.encode()))


def oriented(source):
    # HMG equipped and biped previews expect the muzzle along -Z. Keep authored
    # pivots and animation UUIDs together under a single rigid presentation frame.
    project = json.loads(source.read_text(encoding='utf-8-sig'))
    root, = project['outliner']
    bones = {b['name']:b for b in root['children'] if isinstance(b,dict)}
    hand = bones['righthand_pos']['origin']
    aim = bones['sightline']['origin']
    rear = min(part['from'][2] for part in project['elements'])
    distance = 8 if 'slide' in bones else 5
    nodes = [root]
    for label,point in [('idle_view',[2.8,aim[1]+2.6,rear-distance]),
                        ('iron_view',[0,aim[1],rear-distance]),
                        ('thirdperson_hand',hand)]:
        nodes.append(dict(name=label,uuid=str(uuid.uuid5(uuid.NAMESPACE_URL,source.stem+'/'+label)),
                          origin=point,rotation=[0,0,0],children=[]))
    project['outliner'] = [dict(name='presentation',uuid=str(uuid.uuid5(uuid.NAMESPACE_URL,source.stem+'/frame')),
                                origin=[0,0,0],rotation=[0,180,0],children=nodes)]
    return project


def definition(source, row):
    item = row['id']
    text = read(source)
    # The MQO part tree is a contiguous section. Its transforms would be
    # interpreted as a second set of animation directives in a skeletal project.
    start = re.search(r'(?m)^AddParts,',text)
    end = re.search(r'(?m)^WeaponClass,',text)
    if not start or not end or start.start()>=end.start():
        raise ValueError('Unexpected parts section in '+str(source))
    text = text[:start.start()]+text[end.start():]
    replacements = {
        'ObjModel':'BlockbenchModel,'+item+'.bbmodel',
        'Texture':'Texture,items/'+PREFIX+item+'.png',
        'WeaponClass':'WeaponClass,'+CATEGORY,
        'Name':'Name,'+{'AK47':'AK-47','P226':'SIG Sauer P226','kar98k':'Kar98k'}[item]+' [Preview]',
        row['registration']:row['registration']+','+PREFIX+item,
    }
    for key,line in replacements.items():
        text,n=re.subn('(?m)^'+re.escape(key)+r',[^\r\n]+',lambda _:line,text)
        if n!=1:
            raise ValueError(f'{key} occurs {n} times in {source}')
    text=re.sub(r'(?m)^(?:ObjTexture|Tabname),[^\r\n]*','',text)
    return text.encode('cp932')


def stage(review):
    rows = json.loads((review/'catalog.json').read_text(encoding='utf8'))
    targets = {row['id']:row for row in rows if row.get('project')}
    if set(targets)!=set(NAMES) or any(r['id'].startswith(PREFIX) for r in rows):
        raise ValueError('Unexpected review IDs or a collision with a shipped item')
    directory = Path(tempfile.mkdtemp(prefix='WeaponKit-'))
    java = directory/'java'
    shutil.copytree(JAVA,java)
    # WeaponClass.tab lazily creates one shared tab with the first registered gun as its icon.
    weapon = next(java.rglob('WeaponClass.java'))
    replace_once(weapon,'public enum WeaponClass {','public enum WeaponClass {\n    '+CATEGORY+'("'+LABEL+'"),')
    # The bundled cache overwrites changed files but also retains removed files.
    # Keep temporary registrations separate so reverting to the ordinary JAR is safe.
    loader = next(java.rglob('*BundledPackSource.java'))
    replace_once(loader,'CACHE_DIRECTORY = "handmadeguns_builtin";',
                 'CACHE_DIRECTORY = "handmadeguns_weaponkit_preview";')
    pack = directory/'resources'/PACKS.name/PACK
    for folder in ('guns','models','textures/items','textures/misc'):
        (pack/folder).mkdir(parents=True,exist_ok=True)
    for item in NAMES:
        row=targets[item]
        source=PACKS/row['config']
        filename=row['project']
        model=oriented(review/filename)
        (pack/'models'/filename).write_text(json.dumps(model,separators=(',',':')),encoding='utf8')
        (pack/'guns'/(PREFIX+item+'.txt')).write_bytes(definition(source,row))
        textures=source.parents[1]/'textures'
        shutil.copyfile(textures/row['icon'],pack/'textures/items'/(PREFIX+item+'.png'))
        for scope in re.findall(r'misc/([\w.-]+\.png)',read(source)):
            shutil.copyfile(textures/'misc'/scope,pack/'textures/misc'/scope)
    (pack/'catalog.json').write_text(json.dumps([{'project':r['project']} for r in targets.values()]))
    print(directory)


if __name__=='__main__':
    stage(Path(sys.argv[1]))
