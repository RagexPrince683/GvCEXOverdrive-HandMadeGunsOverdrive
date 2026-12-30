'use strict'
const el = id => document.getElementById(id)
const canvas = el('stage'), ctx = canvas.getContext('2d')
const gun = el('gun'), view = el('view'), clip = el('clip'), slider = el('time')
const fetchData = async url => {
  const response = await fetch(url)
  if (!response.ok) throw new Error(url+' • '+response.status)
  return response.json()
}
let rows, refs, row, mesh, rig, atlas, tick=0, playing=false, yaw=0, tilt=.12, zoom=1
const add = (a,b) => a.map((x,i)=>x+b[i])
const sub = (a,b) => a.map((x,i)=>x-b[i])
function turn([x,y,z],[a,b,c]){
  const sin=Math.sin, cos=Math.cos
  ;[y,z]=[y*cos(a)-z*sin(a),y*sin(a)+z*cos(a)]
  ;[x,z]=[x*cos(b)+z*sin(b),z*cos(b)-x*sin(b)]
  return [x*cos(c)-y*sin(c),x*sin(c)+y*cos(c),z]
}
function pose(){
  const tracks=rig[1][clip.value]?.[2] || {}
  const transform=new Map([['',p=>p]])
  const faces=[], pivots=[]
  for(const [id,name,parent,origin,rotation,quads] of rig[0]){
    const p=tracks[id]?.[Math.round(tick)] || [0,0,0,0,0,0,1,1,1]
    const offset=add(origin,p)
    const spin=rotation.map((x,i)=>(x+p[i+3])*Math.PI/180)
    const world=v=>transform.get(parent)(add(offset,turn(v.map((x,i)=>x*p[i+6]),spin)))
    transform.set(id,world)
    pivots.push([name,world([0,0,0])])
    for(const face of quads) faces.push([face.vertices.map(world),face.uv])
    if(el('mount').checked && ['optic','optic_pos','scope_pos'].includes(name)){
      const corners=Array.from({length:8},(_,i)=>world([i&1?.2:-.2,i&2?-.29:0,i&4?.39:-.39]))
      for(const side of [[0,1,3,2],[4,5,7,6],[0,1,5,4],[2,3,7,6],[0,2,6,4],[1,3,7,5]])
        faces.push([side.map(i=>corners[i]),null])
    }
  }
  return {faces,pivots}
}
function polygon(points){
  ctx.beginPath()
  points.forEach(([x,y],i)=>i?ctx.lineTo(x,y):ctx.moveTo(x,y))
  ctx.closePath()
}
function drawFace([points,uv]){
  polygon(points)
  if(!uv){ctx.fillStyle='#9c8756';ctx.fill();return}
  ctx.save()
  ctx.clip()
  const [x,y]=points[0], [u,v]=uv[0]
  const [dx,dy]=sub(points[1],points[0]),[ex,ey]=sub(points[points.length-1],points[0])
  const [du,dv]=sub(uv[1],uv[0]),[eu,ev]=sub(uv[uv.length-1],uv[0])
  const det=(du*ev-dv*eu)*atlas.width
  if(det){
    const a=(dx*ev-ex*dv)/det, b=(dy*ev-ey*dv)/det
    const c=(ex*du-dx*eu)/det, d=(ey*du-dy*eu)/det
    ctx.transform(a,b,c,d,x-(a*u+c*v)*atlas.width,y-(b*u+d*v)*atlas.height)
    ctx.drawImage(atlas,0,0)
  }
  ctx.restore()
}
let renderer, currentProject
function paintSurface(mode){
  const screen=el('gpu')
  if(currentProject!==rig){
    renderer?.dispose()
    renderer=viewRig(screen,rig,atlas)
    currentProject=rig
  }
  const high=window.devicePixelRatio||1
  const w=Math.round(screen.clientWidth*high)
  const h=Math.round(screen.clientHeight*high)
  if(w!==screen.width||h!==screen.height){
    screen.width=w
    screen.height=h
  }
  renderer.paint({action:clip.value,frame:tick,view:mode==='First person'?'Hip':mode,
                  yaw,tilt,zoom,lines:el('edges').checked})
}
function render(){
  const w=Math.round(canvas.parentElement.clientWidth),h=Math.round(window.innerHeight*.59)
  if(canvas.width!==w||canvas.height!==h){canvas.width=w;canvas.height=h}
  ctx.fillStyle='#a6a599'
  ctx.fillRect(0,0,w,h)
  ctx.imageSmoothingEnabled=false
  if(!row)return
  const mode=view.value
  const active=!!row.project && !!rig && !el('bones').checked && !el('mount').checked &&
      ['Profile','First person','ADS','Third person'].includes(mode)
  el('gpu').hidden=!active
  canvas.hidden=active
  if(active){
    try{paintSurface(mode);return}
    catch(err){el('status').textContent=String(err);canvas.hidden=false;el('gpu').hidden=true}
  }
  if(mode==='Texture' && atlas){
    const size=Math.min(w,h)*zoom
    ctx.drawImage(atlas,(w-size)/2,(h-size)/2,size,size)
    return
  }
  const bounds=(mode==='Original'?mesh?.bounds:row.framing) || mesh?.bounds || row.bounds
  if(!bounds || !bounds.flat().every(Number.isFinite))return
  const middle=bounds.map(([a,b])=>(a+b)/2)
  const width=Math.max(...bounds.map(([a,b])=>b-a))
  const first=mode==='First person', dual=mode==='Compare'
  const scale=zoom*Math.min(.83*w/width,(dual?.35:.7)*h/(bounds[1][1]-bounds[1][0]))
  function project(vertex,top=false){
    const [x,y,z]=sub(vertex,middle)
    if(first){
      const [a,b,c]=turn([x+(width<20?1.7:5),y-(width<20?2:5),z+width*.5+(width<20?8:20)],[tilt-.12,yaw,0])
      return [w/2+a*h*1.26/Math.max(1,c),h/2-b*h*1.26/Math.max(1,c),-c]
    }
    const [a,b,c]=turn([z,y,-x],[tilt,yaw,0])
    return [w*.5+a*scale,h*(dual?(top?.26:.74):.5)-b*scale,c]
  }
  if(mesh && (!rig || dual || mode==='Original')){
    const points=mesh.vertices.map(v=>project(v,true))
    ctx.strokeStyle='#343c38aa'
    ctx.lineWidth=.55
    for(const face of (dual && mesh.baseFaces || mesh.faces)){
      polygon(face.map(i=>points[i]))
      ctx.stroke()
    }
  }
  if(!rig || mode==='Original')return
  const {faces,pivots}=pose()
  const camera=point=>project([-point[0],-point[1],point[2]].map(x=>x*16/3))
  const queue=faces.map(([vertices,uv])=>{
    const points=vertices.map(camera)
    return [points,uv,points.reduce((sum,p)=>sum+p[2],0)/points.length]
  })
  queue.sort((a,b)=>a[2]-b[2]).forEach(drawFace)
  for(const [name,pivot] of pivots){
    const [x,y]=camera(pivot)
    if(name.endsWith('hand_pos') && (first || mode==='Third person')){
      ctx.fillStyle='#62544399'
      const points=[]
      for(const dx of [-1.4,1.4])for(const dy of [-1.4,1.4])for(const dz of [-1.5,1.5])
        points.push(camera(add(pivot,[-dx*3/16,-dy*3/16,dz*3/16])))
      const xs=points.map(point=>point[0]),ys=points.map(point=>point[1])
      ctx.fillRect(Math.min(...xs),Math.min(...ys),Math.max(...xs)-Math.min(...xs),Math.max(...ys)-Math.min(...ys))
    }
    if(el('bones').checked){
      ctx.fillStyle='#ffe096'
      ctx.fillRect(x-3,y-3,6,6)
      ctx.fillStyle='#141915'
      ctx.fillText(name,x+4,y-4)
    }
  }
  slider.value=Math.round(tick)
  el('frame').textContent=slider.value+' / '+slider.max
}
function describe(){
  const reference=refs[el('ref').value]
  const {sources,...entry}=row
  const highlights=Object.entries(reference?.clips||{}).filter(([name])=>/shoot|reload|bolt/.test(name))
     .map(([name,action])=>name+' '+action.seconds+' s').join(' / ')
  el('info').textContent=[
    [row.family,row.review,row.model,row.texture].join('   /   '),
    row.action,
    row.issues.join(' / '),
    reference?.issue || (reference?.cubes+' TaCZ cubes   /   '+highlights),
    JSON.stringify(entry,null,2),JSON.stringify(reference,null,2)
  ].filter(Boolean).join('\n')
}
function reset(){
  zoom=1
  tilt=view.value==='Third person'?.28:0
  yaw=view.value==='Third person'?.77:0
  render()
}
function selectClip(){
  tick=0
  slider.max=rig?.[1][clip.value]?.[1] || 1
  render()
}
async function load(){
  const item=rows[gun.value]
  row=null
  rig=mesh=atlas=null
  clip.replaceChildren()
  el('status').textContent='Loading '+item.id
  el('project').hidden=!item.project
  el('live').hidden=!item.project
  if(item.project)el('live').href='Review.html#'+encodeURIComponent(item.id)
  try{
    const wire=item.wire?await fetchData(item.wire):null
    let sampled=null, image=null
    const asset=item.project||item.original
    if(asset){
      image=new Image()
      image.src=asset+'.atlas.png'
      await image.decode()
      sampled=await fetchData(asset+'.poses.json')
    }else if(item.atlas){
      image=new Image()
      image.src=item.atlas
      await image.decode()
    }
    if(item!==rows[gun.value])return
    row=item
    mesh=wire
    if(item.project){
      // Disabled variants (e.g. long suppressor) can dwarf the base profile.
      const selected=Object.entries(mesh.groups).filter(([key])=>item.id==='P226'?
        ['Slide','Body','Hammer','Magazine'].includes(key):
        ['mat1','mat2','mat3','mat25','sight','sight_tab'].includes(key))
      if(selected.length){
        const points=selected.flatMap(([,pair])=>mesh.faces.slice(...pair).flatMap(face=>face.map(i=>mesh.vertices[i])))
        item.framing=[0,1,2].map(axis=>{
          const values=points.map(p=>p[axis])
          return [Math.min(...values),Math.max(...values)]
        })
        mesh.baseFaces=selected.flatMap(([,pair])=>mesh.faces.slice(...pair))
      }
    }
    atlas=image
    rig=sampled
    for(const name of Object.keys(rig?.[1] || {}))clip.add(new Option(name,name))
    if(item.project)el('project').href=item.project
    el('status').textContent=rig?(item.project?'Candidate':'Shipped')+' rig · '+rig[0].length+' bones · '+rig[2].join(' '):
        mesh?'Source wireframe · '+mesh.faces.length+' faces':'Inventory only'
    if(rig && !mesh){
      const points=pose().faces.flatMap(([vs])=>vs.map(([x,y,z])=>[-x*16/3,-y*16/3,z*16/3]))
      row.bounds=[0,1,2].map(i=>{
        let low=Infinity,high=-Infinity
        for(const p of points){
          low=Math.min(low,p[i])
          high=Math.max(high,p[i])
        }
        return [low,high]
      })
    }
    describe()
    selectClip()
    reset()
  }catch(error){el('status').textContent=String(error)}
}
function pause(){
  playing=false
  el('play').textContent='Play'
}
el('play').onclick=()=>{
  if(playing)return pause()
  playing=true
  el('play').textContent='Pause'
}
slider.oninput=()=>{pause(); tick=Number(slider.value); render()}
for(const [id,delta] of [['prev',-1],['next',1]]){
  el(id).onclick=()=>{slider.value=Number(slider.value)+delta;slider.oninput()}
}
for(const target of [canvas,el('gpu')]){
target.onpointerdown=e=>target.setPointerCapture(e.pointerId)
target.onpointermove=e=>{
  if(!target.hasPointerCapture(e.pointerId))return
  yaw+=e.movementX/150
  tilt+=e.movementY/150
  render()
}
target.onwheel=e=>{
  e.preventDefault()
  zoom=Math.max(.15,Math.min(8,zoom*Math.exp(-e.deltaY/800)))
  render()
}
}
el('edges').onchange=render
window.onresize=()=>{
  canvas.width=canvas.clientWidth
  canvas.height=canvas.clientHeight
  render()
}
gun.onchange=load
view.onchange=reset
clip.onchange=selectClip
el('mount').onchange=el('bones').onchange=render
el('ref').onchange=describe
let last=0
function advance(now){
  if(playing && rig){
    tick=(tick+(now-last)*.06*Number(el('rate').value))%(Number(slider.max)+1)
    render()
  }
  last=now
  requestAnimationFrame(advance)
}
window.onresize()
requestAnimationFrame(advance)
Promise.all([fetchData('catalog.json'),fetchData('references.json')]).then(data=>{
  ;[rows,refs]=data
  rows.sort((a,b)=>Number(!!b.project)-Number(!!a.project)||a.config.localeCompare(b.config))
  rows.forEach((r,i)=>gun.add(new Option((r.project?'◆ ':'')+r.config.split('/')[0]+' / '+r.id,i)))
  refs.forEach((r,i)=>el('ref').add(new Option(r.source.split('/').pop()+(r.issue?' ?':''),i)))
  load()
}).catch(error=>el('status').textContent=String(error))
