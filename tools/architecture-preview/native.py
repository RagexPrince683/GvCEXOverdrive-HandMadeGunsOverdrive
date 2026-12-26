'StructureKit Native Asset Inspector bindings for the GVCO catalog.'
import json
from pathlib import Path
from _tools.refkit.architecture.materials_gvco import ArchitecturalMaterials
import numpy as np
from PIL import Image
from _tools.structurekit.inspector.legacy_assets import LegacyPack

ASSETS=Path(__file__).resolve().parents[2]/'GVC/src/main/resources/assets'
CATALOG=next(ASSETS.glob('*/architecture/catalog.json'))
TABLE=json.loads(CATALOG.read_bytes())
shared=ArchitecturalMaterials(CATALOG)
GROUPS={group['id']:group for group in shared.families}
BY_ID={group['registry'].lower():group for group in TABLE['families']}
NEIGHBORS=((0,-1),(1,0),(0,1),(-1,0))


def family_for(block):
    name=block.split('[')[0]
    if ':' in name:
        return BY_ID.get(name.lower())
    return GROUPS.get(name.split('.')[-1])



def check():
    count=0
    for group in GROUPS.values():
        for state in group['states']:
            source=group['registry']+'[meta='+str(state['meta'])+']'
            entry=shared.palette(source)
            assert entry['meta'][0]==state['meta']
            for turn,meta in enumerate(entry['meta']):
                pose=group['states'][meta]
                assert pose['material']==state['material'] and pose['opened']==state['opened']
                expected=state['pose']
                if group['shape']!='stock':
                    expected=expected^(turn&1) if group['functional'] else (expected+turn)&3
                assert pose['pose']==expected,source
            mask_count=16 if 'arms' in group else 1
            for mask in range(mask_count):
                count+=1
                for x,y,z,u,v,w,texture,collision in boxes(group,state,mask):
                    assert 0<=x<u<=16 and 0<=y<v<=16 and 0<=z<w<=16, group['id']
                    assert texture in (0,1) and (texture==0 or group['trim'])
                    assert collision in (0,1)
        if group['functional']:
            for yaw in range(2):
                for opened in (False,True):
                    state=group['states'][yaw+int(opened)*2]
                    # A centered .60 x 1.80 actor passes two stacked door leaves.
                    # A horizontal trapdoor instead reserves the space at one edge.
                    if group['shape']=='trapdoor':
                        continue
                    hit=any(c and x<12.8 and u>3.2 and w>3.2 and z<12.8 and y<12.8
                            for x,y,z,u,v,w,texture,c in boxes(group,state,0))
                    assert hit!=opened, group['id']
    return count


def boxes(group,state,mask):
    yield from group['models'][state['pose']]
    for face in range(4):
        if mask & (1<<face):
            yield from group['arms'][face]


class CatalogPack(LegacyPack):
    def part(self,group,meta,mask=0):
        name=group['id']+'_'+str(meta)+'_'+str(mask)
        key=(name,meta)
        if key in self.cache:
            return self.cache[key]
        if not 0<=meta<len(group['states']):
            raise ValueError(f"{group['registry']} metadata {meta} is not defined")
        state=group['states'][meta]
        texture={'finish':TABLE['material'][state['material']]['texture']}
        if group['trim']:
            texture['trim']=TABLE['material'][group['trim']]['texture']
        texture={slot:loc.replace(':',':block/',1) for slot,loc in texture.items()}
        elements=[]
        for part in boxes(group,state,mask):
            token='#trim' if part[6] else '#finish'
            elements.append({'from':part[:3],'to':part[3:6],
                             'faces':{side:{'texture':token} for side in ('north','east','south','west','up','down')}})
        self.document(self.root/f'assets/gvlegacy/models/block/{name}.json',
                      dict(textures=texture,elements=elements,ambientocclusion=True))
        self.document(self.root/f'assets/gvlegacy/blockstates/{name}.json',
                      {'variants':{'':{'model':'gvlegacy:block/'+name}}})
        self.cache[key]='gvlegacy:'+name
        return self.cache[key]

    def model_for(self,block_name,meta):
        group=family_for(block_name)
        if group:
            return self.part(group,meta)
        return super().model_for(block_name,meta)

    def display(self,grid,states,origin,label,source):
        # Preserve the original palette while resolving neighbors across chunk boundaries.
        palette=list(states)
        lookup={s:i for i,s in enumerate(palette)}
        prepared={}
        for i,name in enumerate(states):
            if not name.startswith('gvlegacy:arch_'):
                continue
            ident,meta,_=name.split(':')[1].rsplit('_',2)
            if ident in GROUPS:
                prepared[i]=(GROUPS[ident],int(meta))
        runs=[i for i,(group,_) in prepared.items() if 'arms' in group]
        if runs:
            old=np.asarray(grid)
            grid=old.copy()
            h,d,w=old.shape
            for y,z,x in zip(*np.nonzero(np.isin(old,runs))):
                group,meta=prepared[old[y,z,x]]
                mask=0
                for face,(dx,dz) in enumerate(NEIGHBORS):
                    if 0<=x+dx<w and 0<=z+dz<d:
                        other=old[y,z+dz,x+dx]
                        adjacent=prepared.get(other)
                        join=adjacent and adjacent[0]['connection']==group['connection']
                        solid=bool(adjacent and adjacent[0]['opacity']==15) or states[other] in (
                            'minecraft:stone','minecraft:bricks','minecraft:stone_bricks')
                        if join or solid:
                            mask|=1<<face
                token=self.part(group,meta,mask)
                if token not in lookup:
                    lookup[token]=len(palette)
                    palette.append(token)
                grid[y,z,x]=lookup[token]
        return super().display(grid,palette,origin,label,source)

    def install(self):
        for name,material in TABLE['material'].items():
            ns,path=material['texture'].split(':')
            png=ASSETS/ns/'textures/blocks'/(path+'.png')
            if not png.exists():
                raise FileNotFoundError(png)
            self.write(self.root/f'assets/{ns}/textures/block/{path}.png',png.read_bytes())

    def sheets(self,output,renderer,camera):
        output.mkdir(parents=True,exist_ok=True)
        report={}
        rows=['<!doctype html><meta charset=utf-8><title>GVCO components</title>',
              '<style>body{font:16px system-ui;background:#19232b;color:#eee}img{max-width:100%}a{color:#acf}</style>',
              '<h1>Construction catalog</h1><p>Columns follow metadata, starting at zero. Connected parts have rows 0?15 (north 1, east 2, south 4, west 8). Each openable finish uses two closed poses followed by two open poses.</p>']
        for group in GROUPS.values():
            masks=range(16) if 'arms' in group else range(1)
            columns=len(group['states'])
            sheet=Image.new('RGB',(columns*116,116*len(masks)))
            for mask in masks:
                for i,state in enumerate(group['states']):
                    token=self.part(group,state['meta'],mask)
                    scene=super().display(np.ones((1,1,1),dtype=np.uint16),['minecraft:air',token],(0,0,0),token,{})
                    view=renderer.load(scene)
                    problems=view.mesh.diagnostic()
                    if problems:
                        report[token]=problems
                    sheet.paste(renderer.image(view,camera),(116*i,116*mask))
                    view.close()
            filename=group['id']+'.png'
            sheet.save(output/filename)
            rows.append('<h2>'+group['shape']+'</h2><p>'+group['registry']+' ? '+', '.join(group['materials'])+'</p>')
            rows.append(f'<a href="{filename}"><img loading="lazy" src="{filename}"></a>')
        (output/'index.html').write_text('\n'.join(rows),encoding='utf8')
        (output/'unsupported.json').write_text(json.dumps(report,indent=2))
        print(len(GROUPS),'groups;',len(report),'diagnostics')
