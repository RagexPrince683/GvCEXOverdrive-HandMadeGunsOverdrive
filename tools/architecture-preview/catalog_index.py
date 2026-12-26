'Link captures, comparisons, state sheets, material roles and shaping patterns.'
from pathlib import Path
import json
import argparse
from html import escape

parser=argparse.ArgumentParser(description=__doc__)
parser.add_argument('root',type=Path)
args=parser.parse_args()
out=args.root.resolve()
assets=next((Path(__file__).resolve().parents[2]/'GVC/src/main/resources/assets').glob('*/architecture/catalog.json'))
table=json.loads(assets.read_bytes())
samples=json.loads(assets.with_name('street_sections.json').read_bytes())
base=['<!doctype html><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">',
      '<title>GVCO | Building inspector</title><style>body{background:#13232a;color:#e5e5dc;max-width:1460px;margin:3% auto;padding:0 20px;font:16px/1.45 system-ui}h1,h2{font-family:Georgia}h1{font-size:40px}h2{font-size:28px}a{color:#bde4db}nav{display:flex;gap:20px;flex-wrap:wrap;padding:18px 0;border-top:1px solid #557075;border-bottom:1px solid #557075}img{max-width:100%;display:block}section{display:grid;grid-template-columns:repeat(auto-fit,minmax(280px,1fr));gap:18px;padding:18px 0}label{display:inline-block;margin:6px 18px 6px 0}select,input,button{border:1px solid #577;background:#20363c;color:#fff;border-radius:5px;font:inherit;padding:.3em .6em}figure{margin:0;background:#20363c}figcaption{padding:10px}th,td{padding:7px;text-align:left;border-bottom:1px solid #35505a}table{border-collapse:collapse}code{color:#f6cf86}small{color:#c4d2d4}</style>',
      '<h1>GVCO &middot; Construction and streets</h1>',
      '<nav><a href="index.html">Parcels</a><a href="Comparison.html">Matched renovations</a><a href="Parts/index.html">Block states</a><a href="Workshop.html">Crafting and finishes</a><a href="References.html">Survey sections</a><a href="Review.html">Review and open issues</a></nav>']


def title(text):
    return text.replace('_',' ').replace('-',' ').title()


def save(path,parts):
    path.write_text('\n'.join(base+parts),encoding='utf8')


def selector(name,values):
    items=''.join(f'<option value="{v}">{title(v)}</option>' for v in sorted(values))
    return f'<label>{name} <select id="{name}"><option value="">All</option>{items}</select></label>'


photos=[]
for folder in ('Street','After','Before'):
    for p in sorted((out/folder).glob('*.jpg')):
        style,use,variant,view=p.stem.split('-')
        photos.append((folder,style,use,variant,view,p.relative_to(out).as_posix()))
controls=[selector(label,{record[i] for record in photos})
          for i,label in enumerate(['Set','Style','Use','Variant','View'])]
save(out/'index.html',[
    '<p>Street contains attached and compact study lots. After contains the family review. Before uses the previous plan generator. Choose any image to see the full inspector capture.</p>',
    *controls,'<p id="status"></p><section id="photos"></section>',
    '<script>const records='+json.dumps(photos)+';',
    '''const filters=[...document.querySelectorAll('select')];
function update(){
 const shelf=document.querySelector('#photos');
 shelf.replaceChildren();
 let count=0;
 for(const record of records){
   if(!filters.every((node,i)=>!node.value||node.value==record[i]))continue;
   const fig=document.createElement('figure'),a=document.createElement('a'),image=document.createElement('img'),caption=document.createElement('figcaption');
   image.loading="lazy"; image.src=a.href=record[5];
   caption.textContent=image.alt=record.slice(0,5).join(' / ').replaceAll('_',' ');
   a.append(image); fig.append(a,caption); shelf.append(fig); count++;
 }
 document.querySelector('#status').textContent=count+' views';
}
for(const node of filters)node.onchange=update;
document.querySelector('#Set').value='Street';
document.querySelector('#Use').value='townhouse';
document.querySelector('#View').value='oblique';
update();</script>'''])
workshop=['<h2>Finishes and recipes</h2>',
          '<p>Use a crafting table. Stock needs one aggregate, a clay ball, flint and the dye damage shown. It yields four blocks. For a shaped part, use one stock block (B), paper (P) and sticks (s) in the shown pattern. A part by itself recovers one stock. Both poses and arms live under the same ID.</p>',
          '<p>Place facing the wall. Sneak to take the clicked side on static parts. Right-click doors, roller shutters, gates and trapdoors to toggle them. A door or roller operates its contiguous matching column.</p>',
          '<table><tr><th>Component</th><th>Finishes by slot</th><th>Recipe</th><th>Registry</th></tr>']
for i,g in enumerate(table['families']):
    name=g['shape']
    if name=='stock':
        recipe=('Stone','Cobblestone','Sandstone')[i]+' / dye 0 to '+str(len(g['materials'])-1)
    else:
        assert i<67
        cells=''.join('s' if i&(1<<bit) else '?' for bit in range(6))
        recipe='<code>BP?<br>'+cells[:3]+'<br>'+cells[3:]+'</code>'
    workshop.append(f'<tr><td><a href="Parts/{g["id"]}.png">{title(name)}</a></td><td>{", ".join(map(title,g["materials"]))}</td><td>{recipe}</td><td>{g["registry"]}</td></tr>')
workshop+=['</table><h2>Palette roles</h2><div style="overflow:auto"><table>']
roles=list(next(iter(table['palettes'].values())))
workshop.append('<tr><th>Style</th>'+''.join(f'<th>{title(r)}</th>' for r in roles)+'</tr>')
for style,palette in table['palettes'].items():
    workshop.append('<tr><td>'+title(style)+'</td>'+''.join('<td>'+title(palette[k])+'</td>' for k in roles)+'</tr>')
workshop.append('</table></div>')
save(out/'Workshop.html',workshop)
references=['<h2>Berlin and Koblenz</h2><p>The compiled sections record measurements from the delivered schematics. Front offsets include the original pavement. A parcel may compress that apron to fit the stair and its landing. The table shows the source values.</p>',
            '<table><tr><th>Section</th><th>Front &middot; depth</th><th>Door X / Z</th><th>Upper pitch</th><th>Glass intervals [x0,x1)</th><th>Display recess</th></tr>']
for row in samples['sections']:
    x,_,z=row['threshold']
    w,_,d=row['size']
    references.append(f'<tr><td>{title(row["id"])}</td><td>{w} &middot; {d}</td><td>{x} / {z}</td><td>{row["storey"]}</td><td>{row["windows"]}</td><td>{row["shopRecess"]}</td></tr>')
references+=['</table>','<h2>RefKit design profiles</h2><table><tr><th>Program</th><th>Bay interval</th><th>Eave allowance</th><th>Source roof families</th></tr>']
for name,profile in samples['profiles'].items():
    references.append(f'<tr><td>{title(name)}</td><td>{profile["form"]["frontage_bay_width"]}</td><td>{profile["roof"]["eave_projection"]}</td><td>{escape(", ".join(profile["roof"]["families"]))}</td></tr>')
references.append('</table>')
save(out/'References.html',references)
print(len(photos),'images,',len(table['families']),'component sheets')
