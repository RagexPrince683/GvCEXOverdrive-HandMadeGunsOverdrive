/* Per-bone GPU batches. The input is Export.java's sample of the production importer. */
function viewRig(canvas,rig,image){
  const gl=canvas.getContext('webgl2',{antialias:true,alpha:false})
  if(!gl)throw Error('WebGL 2 is unavailable. Open the Minecraft recordings.')
  const program=gl.createProgram()
  function shader(type,source){
    const unit=gl.createShader(type)
    gl.shaderSource(unit,'#version 300 es\n'+source)
    gl.compileShader(unit)
    if(!gl.getShaderParameter(unit,gl.COMPILE_STATUS))throw Error(gl.getShaderInfoLog(unit))
    gl.attachShader(program,unit)
    gl.deleteShader(unit)
  }
  shader(gl.VERTEX_SHADER,`
    layout(location=0) in vec3 pos;
    layout(location=1) in vec3 normal;
    layout(location=2) in vec2 tex;
    layout(location=3) in vec3 bary;
    uniform mat4 pose;
    uniform vec2 lens;
    uniform bool eye;
    out vec3 n,edge;
    out vec2 uv;
    void main(){
      vec3 pt=(pose*vec4(pos,1.)).xyz;
      n=mat3(pose)*normal;
      edge=bary;
      uv=tex;
      float w=eye?pt.z:1.;
      gl_Position=vec4(pt.xy*lens,eye?.998*w-.1:-pt.z*.007,w);
    }`)
  shader(gl.FRAGMENT_SHADER,`
    precision highp float;
    in vec3 n,edge;
    in vec2 uv;
    out vec4 color;
    uniform sampler2D skin;
    uniform bool eyeLight;
    uniform float exposure;
    uniform bool wire;
    void main(){
      vec3 N=normalize(n);
      // Standard HMG biped proportions at the authored hand positions.
      vec4 tex=uv.x<0.?vec4(uv.y<.32?vec3(.02,.512,.57):vec3(.65,.446,.359),1.):texture(skin,uv);
      if(tex.a<.1)discard;
      float lambert=max(0.,dot(N,normalize(vec3(-.5,.83,-.44))));
      float rim=pow(max(0.,dot(N,normalize(vec3(.72,.53,.6)))),4.);
      // Minecraft attenuates ambient metal substantially, especially on blueing.
      vec3 surface=tex.rgb*(.62+.51*lambert+.11*N.y)+.14*rim;
      if(eyeLight){
        vec3 key=normalize(vec3(.2,.99,-.7));
        vec3 fill=normalize(vec3(-.2,.99,.7));
        float fixedLight=.49+.245*(max(dot(key,N),0.)+max(dot(fill,N),0.));
        surface=tex.rgb*fixedLight*vec3(.98,.96,.98);
        if(uv.x<0.)surface=tex.rgb*(.73+.28*max(dot(key,N),0.));
      }
      vec3 a=smoothstep(vec3(0.),fwidth(edge)*.91,edge);
      surface*=exposure;
      if(wire)surface=mix(vec3(.13,.16,.17),vec3(.7,.74,.75),min(min(a.x,a.y),a.z));
      color=vec4(surface,1.);
    }`)
  gl.linkProgram(program)
  if(!gl.getProgramParameter(program,gl.LINK_STATUS))throw Error(gl.getProgramInfoLog(program))
  gl.useProgram(program)
  const loc=key=>gl.getUniformLocation(program,key)
  const pose=loc('pose'),eye=loc('eye'),lens=loc('lens'),wire=loc('wire')
  const gain=loc('exposure')
  const lightMode=loc('eyeLight')
  const texture=gl.createTexture()
  gl.bindTexture(gl.TEXTURE_2D,texture)
  gl.texImage2D(gl.TEXTURE_2D,0,gl.RGBA,gl.RGBA,gl.UNSIGNED_BYTE,image)
  gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_MIN_FILTER,gl.LINEAR)
  gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_MAG_FILTER,gl.LINEAR)
  gl.enable(gl.DEPTH_TEST)
  const identity=[1,0,0,0,0,1,0,0,0,0,1,0,0,0,0,1]
  const mul=(a,b)=>b.map((_,i)=>{
    const r=i%4,c=i-r
    return a[r]*b[c]+a[4+r]*b[c+1]+a[8+r]*b[c+2]+a[12+r]*b[c+3]
  })
  const scale=(x,y,z)=>[x,0,0,0,0,y,0,0,0,0,z,0,0,0,0,1]
  const move=(x,y,z)=>[...identity.slice(0,12),x,y,z,1]
  function rotation(x,y,z){
    const [a,b,c]=[x,y,z].map(Math.cos),[d,e,f]=[x,y,z].map(Math.sin)
    return [b*c,b*f,-e,0,c*e*d-f*a,f*e*d+c*a,b*d,0,c*e*a+f*d,f*e*a-c*d,b*a,0,0,0,0,1]
  }
  function inverse(m){
    const [x,y,z]=m.slice(12)
    return mul([m[0],m[4],m[8],0,m[1],m[5],m[9],0,m[2],m[6],m[10],0,0,0,0,1],move(-x,-y,-z))
  }
  function sleeve(left){
    const faces=[]
    const x=left?6:-6
    const pt=(a,b,c)=>[(a-x)*3/16,-b*3/16,c*3/16]
    for(const [from,to] of [[-2,2],[2,4],[4,10]]){
      const verts=[]
      for(const z of [-2,2])for(const y of [from,to])for(const side of [-2,2])
        verts.push(pt(side,y,z))
      for(const f of [[0,1,3,2],[4,6,7,5],[0,4,5,1],[2,3,7,6],[0,2,6,4],[1,5,7,3]]){
        faces.push({vertices:f.map(i=>verts[i]),uv:f.map(()=>[-1,from/10])})
      }
    }
    return faces
  }
  const batches=rig[0].map(([id,name,parent,origin,angles,faces])=>{
    const arm=['lefthand_pos','righthand_pos'].includes(name)
    if(arm)faces=sleeve(name==='lefthand_pos')
    const data=[]
    for(const face of faces){
      const v=face.vertices
      const [u,w]=[1,2].map(j=>v[j].map((q,k)=>q-v[0][k]))
      const flat=[u[1]*w[2]-u[2]*w[1],u[2]*w[0]-u[0]*w[2],u[0]*w[1]-u[1]*w[0]]
      for(const k of v.length===3?[0,1,2]:[0,1,2,0,2,3]){
        const i=data.length/11%3
        data.push(...v[k],...(face.normals?.[k]||flat),...face.uv[k],+(i===0),+(i===1),+(i===2))
      }
    }
    const vao=gl.createVertexArray(), buffer=gl.createBuffer()
    gl.bindVertexArray(vao)
    gl.bindBuffer(gl.ARRAY_BUFFER,buffer)
    gl.bufferData(gl.ARRAY_BUFFER,new Float32Array(data),gl.STATIC_DRAW)
    for(const [i,n,offset] of [[0,3,0],[1,3,12],[2,2,24],[3,3,32]]){
      gl.enableVertexAttribArray(i)
      gl.vertexAttribPointer(i,n,gl.FLOAT,false,44,offset)
    }
    return {id,name,parent,origin,angles,faces,arm,vao,buffer,count:data.length/11}
  })
  // Compute the orbit framing once from the sampled hierarchy, including
  // pivots and element rotations. Moving the editor camera never edits a bone.
  let bounds
  function paint({action,frame=0,view='Hip',yaw=0,tilt=0,zoom=1,lines=false,arms=true,exposure=1}){
    const w=canvas.width,h=canvas.height
    const transforms=new Map([['',identity]])
    const tracks=rig[1][action]?.[2]||{}
    let camera
    for(const b of batches){
      const keys=tracks[b.id]
      const i=Math.floor(frame)
      const p=keys?keys[i].map((q,j)=>q+(frame-i)*((keys[i+1]?.[j]??q)-q)):[0,0,0,0,0,0,1,1,1]
      const pos=move(...b.origin.map((q,j)=>q+p[j]))
      const rot=rotation(...b.angles.map((q,j)=>(q+p[3+j])*Math.PI/180))
      const m=mul(transforms.get(b.parent),mul(pos,mul(rot,scale(...p.slice(6)))))
      transforms.set(b.id,m)
      if(b.name===(view==='ADS'?'iron_view':'idle_view'))camera=m
    }
    gl.viewport(0,0,w,h)
    gl.clearColor(.155,.18,.19,1)
    gl.clear(gl.COLOR_BUFFER_BIT|gl.DEPTH_BUFFER_BIT)
    const first=view==='Hip'||view==='ADS'
    let basis,k
    if(first){
      if(!camera)throw Error('Missing HMG view frame')
      basis=mul(scale(-1,-1,-1),inverse(camera))
      k=zoom/Math.tan(Math.PI*35/180)
    }else{
      if(!bounds){
        const lo=[Infinity,Infinity,Infinity],hi=lo.map(t=>-t)
        const rest=new Map([['',identity]])
        for(const b of batches){
          const m=mul(rest.get(b.parent),mul(move(...b.origin),rotation(...b.angles.map(v=>v*Math.PI/180))))
          rest.set(b.id,m)
          if(b.arm)continue
          for(const f of b.faces)for(const v of f.vertices){
            for(let i=0;i<3;i++){
              const value=m[i]*v[0]+m[i+4]*v[1]+m[i+8]*v[2]+m[i+12]
              lo[i]=Math.min(lo[i],value)
              hi[i]=Math.max(hi[i],value)
            }
          }
        }
        bounds={center:lo.map((q,i)=>-(q+hi[i])/2),span:hi.map((q,i)=>q-lo[i])}
      }
      const side=[0,0,1,0,0,-1,0,0,1,0,0,0,0,0,0,1]
      basis=mul(rotation(tilt,yaw,0),mul(side,move(...bounds.center)))
      k=zoom*Math.min(1.8*w/h/bounds.span[2],1.72/bounds.span[1])
    }
    gl.uniform1i(eye,first)
    gl.uniform1i(lightMode,first)
    gl.uniform1f(gain,exposure)
    gl.uniform1i(wire,lines)
    gl.uniform2f(lens,k*h/w,k)
    for(const b of batches){
      if(!b.count||(b.arm&&(!first||!arms)))continue
      gl.uniformMatrix4fv(pose,false,mul(basis,transforms.get(b.id)))
      gl.bindVertexArray(b.vao)
      gl.drawArrays(gl.TRIANGLES,0,b.count)
    }
  }
  return {paint,dispose(){
    batches.forEach(b=>{gl.deleteVertexArray(b.vao);gl.deleteBuffer(b.buffer)})
    gl.deleteTexture(texture)
    gl.deleteProgram(program)
  }}
}

