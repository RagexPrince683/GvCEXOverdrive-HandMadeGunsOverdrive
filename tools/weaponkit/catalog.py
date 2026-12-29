"""Read-only measurement of shipped registrations, local example packs and TaCZ."""
import json
import re
from pathlib import Path
from collections import defaultdict
from functools import lru_cache

ROOT = Path(__file__).resolve().parents[2]
PACKS = ROOT / 'HMG/src/main/resources/hmg_packs'
TACZ = ROOT.parent / 'TACZ1.7'
REGISTRY = set('HG AR SG SGF SR AMR LMG RR RL GL BOW Unified_guns SWORD BP'.split())


def read(path):
    raw = path.read_bytes()
    try:
        return raw.decode('utf-8-sig')
    except UnicodeError:
        return raw.decode('cp932', 'replace')


def parse(path):
    # Local packs use whole-line and trailing comments, and trailing commas.
    source = re.sub(r'(?m)^\s*//.*$|(?<=,) *//.*$', '', read(path))
    return json.loads(re.sub(r',\s*([}\]])', r'\1', source))


@lru_cache(None)
def mesh(path):
    vertices, faces, names, uv = [], [], {}, []
    if path.suffix.lower() == '.mqo':
        for name, body in re.findall(r'Object "(.*?)" \{(.*?)\n\}', read(path), re.S):
            block = re.search(r'\bvertex \d+ \{(.*?)\}', body, re.S)
            if not block:
                continue
            offset = len(vertices)
            # MQO hundredths of HMG units to Blockbench project pixels
            vertices.extend([[round(float(x)/18.75, 4) for x in line.split()]
                             for line in block[1].strip().splitlines()])
            start = len(faces)
            for indices in re.findall(r'\bV\(([\d ]+)\)', body):
                faces.append([offset + int(i) for i in indices.split()])
            names[name] = [start, len(faces)]
            uv.extend(re.findall(r'UV\((.*?)\)', body))
    elif path.suffix.lower() == '.obj':
        for line in read(path).splitlines():
            parts = line.split()
            if not parts:
                continue
            if parts[0] == 'v':
                vertices.append([round(float(x)*16/3, 4) for x in parts[1:4]])
            elif parts[0] == 'vt':
                uv.append(parts[1:])
            elif parts[0] in ('o','g'):
                names[' '.join(parts[1:])] = [len(faces),len(faces)]
            elif parts[0] == 'f':
                indices = [int(s.split('/')[0]) for s in parts[1:]]
                faces.append([i-1 if i>0 else len(vertices)+i for i in indices])
                if names:
                    names[next(reversed(names))][1] = len(faces)
    if not vertices or not faces or any(i<0 or i>=len(vertices) for f in faces for i in f):
        raise ValueError('missing geometry or invalid vertex index')
    return dict(vertices=vertices, faces=faces, groups=names, uv=uv,
                bounds=[[min(a),max(a)] for a in zip(*vertices)])


def geometry(project):
    if 'elements' in project:
        return {g['name']:g.get('origin') for g in project.get('groups',[])}, len(project['elements'])
    bones = project['minecraft:geometry'][0]['bones']
    return {b['name']:b.get('pivot') for b in bones}, sum(len(b.get('cubes',[])) for b in bones)


def measure(path):
    project = parse(path)
    pivots, count = geometry(project)
    bones = project['minecraft:geometry'][0]['bones']
    extents = [[min(c['origin'][i] for b in bones for c in b.get('cubes',[])),
                max(c['origin'][i]+c['size'][i] for b in bones for c in b.get('cubes',[]))]
               for i in range(3)] if count else []
    return dict(pivots=pivots, cubes=count, parents={b['name']:b.get('parent') for b in bones},
                unrotatedBounds=extents)


def tracks(path):
    result = {}
    for name,clip in parse(path)['animations'].items():
        curves = defaultdict(int)
        windows = {}
        for bone,channels in clip.get('bones',{}).items():
            times = []
            for channel,values in channels.items():
                if isinstance(values,dict):
                    for t,v in values.items():
                        try:
                            times.append(float(t))
                        except ValueError:
                            continue
                        curves[v.get('lerp_mode','linear') if isinstance(v,dict) else 'linear'] += 1
            windows[bone] = [min(times),max(times)] if times else []
        result[name] = dict(seconds=clip.get('animation_length'), loop=clip.get('loop',False),
                            interpolation=dict(curves), windows=windows)
    return result


def references():
    result = []
    for path in sorted(TACZ.rglob('index/guns/*.json')):
        base = path.parents[4]/'assets'/path.parents[2].name
        row = dict(source=path.relative_to(TACZ).as_posix())
        try:
            index = parse(path)
            row['category'] = index.get('type')
            display = parse(base/'display/guns'/(index['display'].split(':')[-1]+'.json'))
            row['display'] = {k:v for k,v in display.items() if k in
                              ('model','animation','use_default_animation','third_person_animation','state_machine','texture')}
            model = base/'geo_models'/(display['model'].split(':')[-1]+'.json')
            row.update(measure(model))
            row['clips'] = tracks(base/'animations'/(display['animation'].split(':')[-1]+'.animation.json'))
        except (KeyError,ValueError,OSError,TypeError,IndexError) as error:
            row['issue'] = str(error)[:180]
        result.append(row)
    return result


def inventory(root):
    for path in sorted(root.glob('*/guns/*.txt')):
        pack = path.parents[1]
        fields = defaultdict(list)
        for number,line in enumerate(read(path).splitlines(),1):
            key,sep,value = line.partition('//')[0].strip().partition(',')
            if not sep:
                continue
            fields[key].append(value.strip())
            if key not in REGISTRY:
                continue
            def last(k):
                return fields[k][-1] if fields.get(k) else ''
            model = last('BlockbenchModel') or last('BedrockModel') or last('ObjModel') or last('Model')
            texture = last('ModelTexture') or last('ObjTexture') or last('Texture')
            row = dict(config=path.relative_to(root).as_posix(), line=number, id=value.split(',')[0],
                       registration=key, family=last('WeaponClass') or key, model=model, texture=texture,
                       attachments={k:v for k,v in fields.items() if re.search('attach|optic|underGun',k,re.I)},
                       motion={k:v for k,v in fields.items() if re.search('MotionKey|AddParts$|AddChildParts$|Animation|CockTime|ReloadTime|Mat\\d+$',k)},
                       issues=[])
            row['action'] = ('Review existing clips' if model.endswith(('.json','.bbmodel')) else
                             'Inspect legacy action and reload markers')
            row['timing'] = {k:last(k) for k in ['ReloadTime','Cycle','CockTime','MagazineSize','Recoil','Capacity'] if last(k)}
            row['parts'] = {k:v for k,v in fields.items() if k in ('AddParts','AddChildParts','AddChildPart')}
            row['icon'] = last('Texture')
            try:
                file = pack/'models'/model.removeprefix('models/')
                if file.suffix.lower() in ('.obj','.mqo'):
                    data = mesh(file)
                    row.update(groups=list(data['groups']), faces=len(data['faces']), bounds=data['bounds'])
                    row['work'] = 'Review part visibility, rebuild articulated cubes and remap UVs'
                    if not data['uv']:
                        row['issues'].append('missing UVs')
                elif file.suffix.lower() in ('.json','.bbmodel'):
                    project = parse(file)
                    row['groups'],row['elements'] = geometry(project)
                    row['clips'] = [a['name'] for a in project.get('animations',[])]
                    for refs in fields.get('Animations',[]):
                        for ref in refs.split(','):
                            row['clips'].extend(tracks(pack/'animations'/ref.removeprefix('animations/')))
                    row['work'] = 'Review existing rig, grip, action timing and rights'
                else:
                    row['work'] = 'Check alternate renderer and configuration'
                if texture and not last('BlockbenchModel'):
                    png = pack/'textures'/(texture if '/' in texture else 'models/'+texture)
                    if not png.exists():
                        row['issues'].append('Check texture lookup '+texture)
            except (ValueError,OSError,KeyError,IndexError) as error:
                row['issues'].append(str(error)[:150])
            yield row

