"""Resolve TaCZ display resources locally for private side-by-side review."""
import sys
import json
from pathlib import Path
from catalog import TACZ,parse


def pairs(directory):
    rows = []
    for project in directory.glob('*.bbmodel'):
        key = project.stem.lower()
        if key=='kar98k':
            key='kar98'
        matches = sorted(TACZ.rglob(key+'_display.json'),key=lambda f:('src' not in f.parts,str(f)))
        for display in matches:
            definition = parse(display)
            base = display.parents[2]
            geometry = base/'geo_models'/(definition['model'].split(':')[-1]+'.json')
            texture = base/'textures'/(definition['texture'].split(':')[-1]+'.png')
            if geometry.is_file() and texture.is_file():
                rows.append(dict(project=project.name,reference=project.stem+'.reference',
                                 model=str(geometry),texture=str(texture),pack=base.name))
                break
    (directory/'pairs.json').write_text(json.dumps(rows),encoding='utf8')


if __name__=='__main__':
    pairs(Path(sys.argv[1]))
