// Static projects from the same HMG export. Hide attachment alternatives and loose ammunition.
function profile(bones, image, ctx, yaw=0, pitch=.08) {
  const nodes=new Map([['',v=>v]])
  const hidden=new Set(), faces=[]
  for(const [id,name,parent,origin,angles,quads] of bones){
    if(hidden.has(parent)|| /^(mag_extended|extd_mag|attachment_adapter|mount$|bullet|clip$|rail$|.*hand_pos|shell$|additional_magazine|constraint|camera|muzzle_flash)/i.test(name)){
      hidden.add(id)
      continue
    }
    const transform=v=>nodes.get(parent)(add(origin,turn(v,angles.map(x=>x*Math.PI/180))))
    nodes.set(id,transform)
    for(const face of quads){
      const points=face.vertices.map(v=>{
        const [x,y,z]=transform(v)
        return turn([z,-y,x],[pitch,yaw,0])
      })
      faces.push([points,face.uv])
    }
  }
  const pts=faces.flatMap(f=>f[0])
  const span=[0,1].map(axis=>{
    const values=pts.map(p=>p[axis])
    return [Math.min(...values),Math.max(...values)]
  })
  const {width:w,height:h}=ctx.canvas
  const scale=Math.min(...span.map(([a,b],i)=>(i?h:w)*.9/(b-a)))
  const tex=document.createElement('canvas')
  tex.width=image.width
  tex.height=image.height
  const source=tex.getContext('2d')
  source.drawImage(image,0,0)
  const pixels=source.getImageData(0,0,image.width,image.height).data
  ctx.fillStyle='#b9bab4'
  ctx.fillRect(0,0,w,h)
  const frame=ctx.getImageData(0,0,w,h)
  const depth=new Float32Array(w*h).fill(-Infinity)
  for(const [corners,uv] of faces){
    const [a,b,d]=[corners[0],corners[1],corners[corners.length-1]].map(([x,y,z])=>[w/2+scale*(x-(span[0][0]+span[0][1])/2),h/2-scale*(y-(span[1][0]+span[1][1])/2),z])
    const u=sub(b,a),v=sub(d,a)
    const area=u[0]*v[1]-u[1]*v[0]
    if(Math.abs(area)<1e-6)continue
    const s=sub(uv[1],uv[0]),t=sub(uv[uv.length-1],uv[0])
    const range=(i,limit)=>{
      const points=[a[i],b[i],d[i],b[i]+v[i]]
      return [Math.max(0,Math.floor(Math.min(...points))),Math.min(limit,Math.ceil(Math.max(...points)))]
    }
    const [x0,x1]=range(0,w),[y0,y1]=range(1,h)
    const shade=.72+.28*Math.abs(area)/Math.hypot(area,u[1]*v[2]-u[2]*v[1],u[2]*v[0]-u[0]*v[2])
    for(let y=y0;y<y1;y++)for(let x=x0;x<x1;x++){
      const dx=x+.5-a[0],dy=y+.5-a[1]
      const i=(dx*v[1]-dy*v[0])/area,j=(dy*u[0]-dx*u[1])/area
      if(i<0||j<0||i>1||j>1||(corners.length===3 && i+j>1))continue
      const z=a[2]+i*u[2]+j*v[2],dest=y*w+x
      if(z<depth[dest])continue
      const [tx,ty]=uv[0].map((q,k)=>Math.floor((q+s[k]*i+t[k]*j)*(k?image.height:image.width)))
      const at=(ty*image.width+tx)*4
      if(!pixels[at+3])continue
      depth[dest]=z
      for(let k=0;k<3;k++)frame.data[dest*4+k]=pixels[at+k]*shade
    }
  }
  ctx.putImageData(frame,0,0)
}
