const by=id=>document.getElementById(id)
const actor=by('weapon'),clip=by('clip'),video=by('footage'),bar=by('seek'),stage=by('stage')
const keys=Object.keys(models)
let model,rig,player,tick=0,play=false,last=0,version=0,screen='pair',yaw=0,tilt=0,zoom=1,position=0
function pause(){
  play=false
  video.pause()
  by('start').textContent='Play'
}
function paint(){
  if(!player)return
  const duration=rig[1][clip.value][1]
  const t=Math.max(0,Math.min(duration,tick))
  player.paint({view:by('view').value,action:clip.value,frame:t,yaw,tilt,zoom,
                exposure:Number(by('exposure').value),arms:by('arms').checked,lines:by('edges').checked})
  by('meter').textContent=(screen==='film'?Math.round(video.currentTime*30)+' / '+Math.floor(video.duration*30||0):
    Math.round(t)+' / '+duration)+' frames'
}
function go(value){
  pause()
  const n=Math.min(+bar.max,Math.max(0,value))
  bar.value=n
  if(screen==='film')video.currentTime=n/30
  else tick=n
  paint()
}
function useMode(name){
  pause()
  screen=name
  video.loop=name==='film'&&by('repeat').checked
  for(const id of ['film','offline','pair'])by(id).classList.toggle('chosen',name===id)
  by('screen').classList.toggle('both',name==='pair')
  by('viewport').hidden=by('controls').hidden=name==='film'
  by('native').hidden=by('marks').hidden=name==='offline'
  by('note').textContent=name==='film'?'Captured in Forge. Use the slider or arrow keys for 30 fps frame steps.':
    name==='pair'?'Left plays the actual rig offline. Right shows the captured client. Markers seek both. Independent clip clocks can diverge during state changes.':
    'Offline playback uses HMG bone tracks at 60 samples per second. Drag the orbit view to rotate and scroll to zoom.'
  if(rig){
    bar.max=name==='film'?Math.max(0,Math.floor((video.duration||0)*30)-1):rig[1][clip.value][1]
    bar.value=name==='film'?Math.round(video.currentTime*30):tick
    paint()
  }
}
function jump(title){
  pause()
  const [number,action,camera]=model.marks[title]
  position=number/30
  video.currentTime=position
  if(rig){
    by('view').value=camera
    clip.value=rig[1][action]?action:'idle'
    zoom=1
    tick=0
    useMode(screen)
  }
}
function choose(action){
  pause()
  clip.value=action
  tick=0
  const marker=Object.values(model.marks).find(m=>m[1]===action)
  if(marker){
    video.currentTime=position=marker[0]/30
    if(by('view').value!=='Orbit')by('view').value=marker[2]
  }
  useMode(screen)
}
function gallery(look){
  by('refs').replaceChildren()
  const add=(panel,caption,src)=>{
    const title=document.createElement('figcaption'),card=document.createElement('figure'),link=document.createElement('a'),img=new Image()
    title.textContent=caption
    img.alt=caption
    img.loading='lazy'
    link.href=img.src=src
    link.target='_blank'
    link.append(img)
    card.append(title,link)
    by(panel).append(card)
  }
  for(const [tag,title] of model.sources)add('refs',title,model.id+'-'+tag+'-'+look+'.png')
  by('gallery').replaceChildren()
  model.details.forEach((title,i)=>{
    add('gallery',title,model.id+'-production-'+i+'-0.png')
    add('gallery',title+' / wire',model.id+'-production-'+i+'-2.png')
  })
  for(const b of by('looks').children)b.classList.toggle('chosen',b.dataset.angle===look)
}
async function unpack(encoded){
  const bytes=Uint8Array.from(atob(encoded),c=>c.charCodeAt(0))
  const source=new Blob([bytes]).stream().pipeThrough(new DecompressionStream('gzip'))
  return new Response(source).json()
}
async function load(){
  const token=++version
  pause()
  model=models[actor.value]
  position=model.marks.Idle[0]/30
  by('project').href=model.project
  by('exposure').value=model.exposure
  by('quality').textContent=model.accuracy
  by('critique').textContent=model.findings
  video.src=model.id+'.mp4'
  video.poster=model.id+'-game-hip.png'
  video.playbackRate=+by('speed').value
  by('marks').replaceChildren()
  for(const title of Object.keys(model.marks)){
    const b=document.createElement('button')
    b.textContent=title
    b.onclick=()=>jump(title)
    by('marks').append(b)
  }
  gallery('side')
  by('note').textContent='Loading compiled project...'
  by('start').disabled=true
  try{
    const image=new Image()
    image.src=model.skin
    const [project]=await Promise.all([unpack(model.rig),image.decode()])
    if(token!==version)return
    player?.dispose()
    player=null
    rig=project
    clip.replaceChildren(...Object.keys(rig[1]).map(c=>new Option(c.replaceAll('_',' '),c)))
    player=viewRig(stage,rig,image)
    by('view').value='Hip'
    yaw=tilt=tick=0
    zoom=1
    jump('Idle')
  }catch(e){
    by('note').textContent='Offline renderer failed: '+e
    console.error(e)
    useMode('film')
  }
  by('start').disabled=false
}
function advance(now){
  if(play&&rig&&screen!=='film'){
    const period=rig[1][clip.value]
    tick+=(now-last)*.001*period[1]/period[0]*Number(by('speed').value)
    if(tick>=period[1]){
      if(by('repeat').checked){
        tick=tick%period[1]
        if(screen==='pair')video.currentTime=position
      }else{
        tick=period[1]
        pause()
      }
    }
    bar.value=Math.round(tick)
    paint()
  }
  last=now
  requestAnimationFrame(advance)
}
for(const id of keys)actor.add(new Option(models[id].label,id))
for(const [key,title] of [['side','Side'],['perspective','Perspective'],['eye','First person']]){
  const b=document.createElement('button')
  b.dataset.angle=key
  b.textContent=title
  b.onclick=()=>gallery(key)
  by('looks').append(b)
}
for(const name of ['film','offline','pair'])by(name).onclick=()=>useMode(name)
actor.value=keys.includes(decodeURIComponent(location.hash.slice(1)))?decodeURIComponent(location.hash.slice(1)):keys[0]
actor.onchange=()=>{location.hash=actor.value;load()}
clip.onchange=()=>choose(clip.value)
by('start').onclick=()=>{
  if(play||!video.paused)return pause()
  play=true
  by('start').textContent='Pause'
  if(screen!=='offline')video.play().catch(()=>pause())
}
for(const id of ['arms','view','edges'])by(id).onchange=paint
by('speed').onchange=()=>video.playbackRate=+by('speed').value
by('repeat').onchange=()=>video.loop=screen==='film'&&by('repeat').checked
video.onloadedmetadata=()=>{video.currentTime=position;if(screen==='film')bar.max=Math.floor(video.duration*30)-1}
video.ontimeupdate=()=>{if(screen==='film'){bar.value=Math.round(video.currentTime*30);paint()}}
video.onended=pause
bar.oninput=()=>go(+bar.value)
by('back').onclick=()=>go(+bar.value-1)
by('forward').onclick=()=>go(+bar.value+1)
window.addEventListener('keydown',e=>{
  if(e.target.matches('select,input,button,video'))return
  if([' ','ArrowRight','ArrowLeft'].includes(e.key)){
    e.preventDefault()
    if(e.key===' ')by('start').click()
    else go(+bar.value+(e.key==='ArrowRight'?1:-1))
  }
})
stage.onpointerdown=e=>stage.setPointerCapture(e.pointerId)
stage.onpointermove=e=>{
  if(!stage.hasPointerCapture(e.pointerId))return
  by('view').value='Orbit'
  yaw+=e.movementX/132
  tilt+=e.movementY/132
  paint()
}
stage.onwheel=e=>{
  e.preventDefault()
  zoom=Math.min(12,Math.max(.13,zoom*Math.exp(-e.deltaY/730)))
  paint()
}
by('exposure').oninput=paint
by('home').onclick=()=>{yaw=tilt=0;zoom=1;paint()}
load()
requestAnimationFrame(advance)

