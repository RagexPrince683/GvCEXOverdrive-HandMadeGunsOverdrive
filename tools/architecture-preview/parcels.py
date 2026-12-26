# Capture production Fabric writes with data-only registry bindings.
import re
import io
import json
import argparse
import tempfile
import struct
import subprocess
import os
import shutil
from pathlib import Path
import numpy as np

HERE = Path(__file__).resolve().parent
SRC = next((HERE.parents[1]/'GVC/src/main/java').glob('*/military/BuildingProgram.java')).parent
IDS = dict(air=0, planks=5, log=17, glass=20, sandstone=24, bed=26, wool=35,
           brick_block=45, obsidian=49, oak_stairs=53, wheat=59, farmland=60,
           glowstone=89, stonebrick=98, iron_bars=101, glass_pane=102, nether_brick=112,
           nether_brick_stairs=114, sandstone_stairs=128, spruce_stairs=134, jungle_stairs=136,
           cobblestone_wall=139, carrots=141, redstone_block=152, quartz_block=155,
           stained_hardened_clay=159, hay_block=170, dark_oak_stairs=164, cobblestone=4,
           stone_brick_stairs=109, bookshelf=47)


IDS.update(stone_slab=44, wooden_door=64, flower_pot=140, crafting_table=58, furnace=61,
           fence=85, iron_door=71, cauldron=118, trapdoor=96, double_stone_slab=43, stone=1,
           cobblestone_stairs=67, ladder=65, flower=37, lit_furnace=62, log2=162, flower_pot_block=140,
           mossy_cobblestone=48, hardened_clay=172, snow_layer=78)


def source(name):
    return (SRC/(name+'.java')).read_text(encoding='utf8')


def extract(name, start):
    code = source(name)
    pos = code.index(start)
    depth = 0
    for end in range(code.index('{', pos), len(code)):
        depth += (code[end] == '{') - (code[end] == '}')
        if not depth:
            return code[pos:end+1]
    raise ValueError(start)


def bindings(root, program):
    def write(name, code):
        (root / (name+'.java')).write_text(code, encoding='utf8')

    package = program.split(';')[0]+';\n'
    write('BuildingProgram', program)
    write('ArchitectureCatalog', source('ArchitectureCatalog'))
    write('StreetSections', source('StreetSections'))
    write('ArchitecturePart', package+'''import net.minecraft.block.Block;
final class ArchitecturePart {
    private static final java.util.Map<String, Block> registry = new java.util.HashMap<>();
    static Block lookup(String id) { return registry.computeIfAbsent(id, Block::new); }
}
''')
    local=next((HERE.parents[1]/'GVC/src/main/resources/assets').glob('*/architecture/catalog.json'))
    destination=root/'assets'/local.parents[1].name/'architecture/catalog.json'
    destination.parent.mkdir(parents=True,exist_ok=True)
    shutil.copyfile(local,destination)
    shutil.copyfile(local.with_name('street_sections.json'),destination.with_name('street_sections.json'))
    write('Capture', package+(HERE/'Capture.java').read_text().split(';',1)[1])
    write('Block', 'package net.minecraft.block; public class Block {public final String name; public Block(String n){name=n;}}')
    declarations = package+'import java.util.*; import net.minecraft.block.Block;\n'
    for cls in ('Blocks', 'ArchitectureMaterials', 'MilitaryMaterials'):
        fields = sorted(set(re.findall(r'\b'+cls+r'\.(\w+)', program)))
        code = ('package net.minecraft.init; import net.minecraft.block.Block;' if cls == 'Blocks' else declarations)
        code += 'public class '+cls+' {\n'
        for name in fields:
            code += 'public static final Block '+name+' = new Block("'+cls+'.'+name+'");\n'
        write(cls,code+'}')
    family = extract('ModularBuildings','enum Family')
    grammar = extract('SettlementDevelopment','enum Grammar')
    box = extract('DistrictPlan','static final class Box')
    roles = ','.join(sorted(set(re.findall(r'MilitaryLoot.Role\.(\w+)', program))))
    write('Bindings',declarations+'class ModularBuildings {'+family+'}\nclass DistrictPlan {'+box+
          ' static class Piece {}}\nclass SettlementDevelopment {'+grammar+'}\nclass MilitaryLoot {enum Role {'+roles+'}}')
    gson=sorted((Path.home()/'.gradle/caches/modules-2/files-2.1/com.google.code.gson/gson').glob('*/*/gson-[0-9]*.jar'))
    jars=[p for p in gson if p.stem[-1].isdigit()]
    jar=os.environ.get('GVCO_GSON') or str(jars[-1])
    forge=Path.home()/'.gradle/caches/minecraft/net/minecraftforge/forge'
    mapped=next(forge.glob('1.7.10-10.13.4.1614-1.7.10/forgeSrc-1.7.10-10.13.4.1614-1.7.10.jar'))
    write('Clearance',package+(HERE/'Clearance.java').read_text().split(';',1)[1])
    classpath=os.pathsep.join((str(root),jar,str(mapped)))
    subprocess.run(['javac','-cp',classpath,'-encoding','UTF-8','-d',str(root),*map(str,root.glob('*.java'))],check=True)
    path=package.split()[1].strip(';')
    subprocess.run(['java','-cp',classpath,path+'.Clearance'],check=True)
    return path+'.Capture',classpath


def materials():
    code = source('ArchitectureMaterials')
    names = dict(re.findall(r'static final \w+ (\w+) = (?:furniture|new Finish)\([^"]*"(\w+)"',code))
    names.update(ROOF_STAIRS='roof_stairs',CANVAS_STAIRS='canvas_slope',ASPHALT='asphalt')
    shapes = {}
    for field, body in re.findall(r'static final ArchitectureFurniture (\w+) = furniture\((.*?);',code,re.S):
        for index, form in enumerate(body.split('form("')[1:]):
            boxes = []
            for kind, coords in re.findall(r'(part|trim|decor)\(([\d, ]+)\)',form):
                values = list(map(int,coords.split(',')))
                boxes.append([v/16 for v in values[:6]]+[values[6] if kind=='decor' else int(kind=='trim'),int(kind!='decor')])
            if not boxes:
                raise ValueError(field)
            shapes[field,index] = boxes
    names.update(re.findall(r'register\((\w+), "(\w+)"',source('MilitaryMaterials')))
    return names, shapes


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('out',type=Path)
    parser.add_argument('--styles',nargs='+',help='Tradition names, defaults to every tradition')
    parser.add_argument('--families',nargs='+',default=['HOUSE','STORE','APARTMENTS','TOWN_HALL','FACTORY','BARRACKS'])
    parser.add_argument('--variants',nargs='+',type=int,default=[0,1,2])
    parser.add_argument('--size',type=int,choices=range(3),default=1)
    parser.add_argument('--legacy-plan',action='store_true')
    parser.add_argument('--joined',action='store_true')
    parser.add_argument('--climate',default='plains')
    args=parser.parse_args()
    args.out.mkdir(parents=True,exist_ok=True)
    names,shapes=materials()
    program=source('BuildingProgram')
    styles=extract('BuildingProgram','enum Tradition').split('{')[1].split(';')[0].replace('\n','').replace(' ','').split(',')[1:]
    grammars=extract('SettlementDevelopment','enum Grammar').split('{')[1].strip(' }').replace(' ','').split(',')
    cases=[]
    for style,grammar in zip(styles,grammars+[grammars[4],grammars[5]]):
        if args.styles and style.lower() not in {x.lower() for x in args.styles}:
            continue
        for family in args.families:
            for variant in args.variants:
                cases.append((style,family.upper(),variant,grammar))
    if not cases:
        parser.error('Choose from '+', '.join(styles))
    with tempfile.TemporaryDirectory() as folder:
        entry,classpath=bindings(Path(folder),program)
        inputs=''.join(f'{f} {args.size} {v} {str(args.joined).lower()} {g} {args.climate} {selector}\n' for s,f,v,g in cases for selector in ['-' if args.legacy_plan else s])
        data=subprocess.check_output(['java','-cp',classpath,entry],input=inputs.encode())
    stream=io.BytesIO(data)
    index=[]
    for style,family,variant,grammar in cases:
        w,d,length=struct.unpack('>IIH',stream.read(10))
        states=[]
        for item in stream.read(length).decode().split(','):
            name,meta=item.split(':')
            cls,key=name.split('.') if '.' in name else ('Part',name)
            meta=int(meta)
            vanilla=cls=='Blocks'
            registry='minecraft:'+key if vanilla else 'GVCMob:'+key if cls=='Part' else 'tile.gvc.'+names[key]
            row=dict(block=registry,legacyId=IDS[key] if vanilla else -1,meta=meta)
            if (key,meta>>2) in shapes:
                if meta&3:
                    raise ValueError('Capture furniture at turn zero')
                row['boxes']=shapes[key,meta>>2]
            states.append(row)
        grid=np.frombuffer(stream.read(w*d*128),dtype='>u2').reshape(64,d,w)
        grid=grid[:np.nonzero(grid)[0].max()+1]
        ident=f'{style}-{family}-{variant}'.lower()
        index.append(dict(id=ident,grammar=grammar,family=family,variant=variant,size=[w,len(grid),d],
                          climate=args.climate,joined=args.joined,plan=5 if args.legacy_plan else 6))
        (args.out/(ident+'.json')).write_text(json.dumps(dict(index[-1],states=states,blocks=grid.flatten().tolist())))
    (args.out/'index.json').write_text(json.dumps(index,indent=2))
    print(len(index),'parcels')


if __name__=='__main__':
    main()
