"""Local-only matched inspection from HMG loader exports. Requires moderngl + numpy."""
from pathlib import Path
import sys
import json
import re
import numpy as np
import moderngl as gl
from PIL import Image
from scipy.spatial.transform import Rotation
from catalog import PACKS, mesh, read


def original(row):
    pack=(PACKS/row['config']).parents[1]
    source=pack/'models'/row['model']
    model=mesh(source)
    vertices=np.array(model['vertices'])
    # Preserve the MQO UV association even when a material omits a face UV.
    uv=re.findall(r'(?m)^\s*[34]\s+V\([^)]+\)([^\n]*)',read(source))
    if len(uv)!=len(model['faces']):
        raise ValueError('Unexpected MQO polygon layout '+str(source))
    polygons=[]
    for name,(a,b) in model['groups'].items():
        if name.lower().startswith(('sight','extmag','rpkmag','fifty','twenty','suppressor','reflex','eighteen')):
            continue
        for i in range(a,b):
            pair=re.search(r'UV\((.*?)\)',uv[i])
            f=model['faces'][i]
            coords=np.fromstring(pair[1],sep=' ').reshape(-1,2) if pair else np.zeros((len(f),2))
            if len(f)>=3:
                polygons.append((vertices[f],coords,None))
    return polygons,Image.open(pack/'textures/models'/row['texture']),None


def loaded(file,reference):
    bones,clips,_=json.loads(Path(str(file)+'.poses.json').read_bytes())
    basis={'':(np.eye(3),np.zeros(3))}
    hidden=set()
    polygons=[]
    eye=None
    # Convert to project-space units for a constant physical field of view.
    conv=np.array([-1,-1,-1] if reference else [-1,-1,1])*16/3
    for uid,name,parent,origin,angles,faces in bones:
        if parent in hidden or re.match(r'^(mag_extended|extd_mag|attachment_adapter|mount$|bullet|clip$|rail$|.*hand_pos|shell$|additional_magazine|constraint|camera|muzzle_flash|charger$|round$)',name,re.I):
            hidden.add(uid)
            continue
        rot,pos=basis[parent]
        pos=pos+rot@origin
        rot=rot@Rotation.from_euler('xyz',angles,degrees=True).as_matrix()
        basis[uid]=rot,pos
        if name=='iron_view' and not reference:
            iron=pos*conv
        if name=='idle_view':
            eye=(pos*conv, np.diag(conv*3/16)@rot@np.diag([-1,-1,1]))
        for f in faces:
            pts=(np.asarray(f['vertices'])@rot.T+pos)*conv
            normals=None if not f.get('normals') else np.asarray(f['normals'])@rot.T*(conv*3/16)
            polygons.append((pts,f['uv'],normals))
    return polygons,Image.open(str(file)+'.atlas.png'),eye if reference else (*eye,iron)


VERTEX="""#version 330
in vec3 vertex,normal; in vec2 texcoord; in vec3 bc;
uniform mat3 basis;
uniform vec3 pivot;
uniform vec2 scale;
uniform bool perspective;
out vec2 uv; out vec3 n; out vec3 edges;
void main(){
 vec3 p=basis*(vertex-pivot);
 float w=perspective ? p.z : 1.;
 gl_Position=vec4(p.xy*scale,perspective ? .998*w-.12 : -p.z*.008,w);
 uv=texcoord; n=basis*normal; edges=bc;
}
"""
PIXEL="""#version 330
in vec2 uv;in vec3 n;in vec3 edges;out vec4 pixel;
uniform sampler2D skin;uniform int style;
void main(){
 vec3 N=normalize(n);
 vec4 base=texture(skin,uv);
 if(base.a<.1)discard;
 vec3 L=normalize(vec3(-.5,.83,-.44));
 float key=max(dot(N,L),0.);
 float rim=pow(max(0.,dot(N,normalize(vec3(.72,.53,.6)))),4.);
 vec3 tint=style==0 ? base.rgb : vec3(.54,.56,.57);
 vec3 light=tint*(.62+.51*key+.11*N.y)+.14*rim;
 if(style==2){
   vec3 edge=smoothstep(vec3(.0),fwidth(edges)*.91,edges);
   light=mix(vec3(.12,.16,.18),light+.22,min(edge.x,min(edge.y,edge.z)));
 }
 pixel=vec4(light,1.);
}
"""


class Studio:
    def __init__(self):
        self.ctx=gl.create_standalone_context()
        self.program=self.ctx.program(vertex_shader=VERTEX,fragment_shader=PIXEL)

    def set_model(self,model):
        polygons,bitmap,self.eye=model
        self.authored=polygons[0][2] is not None
        if self.authored and self.eye is not None and len(self.eye)==3:
            self.iron=self.eye[2]
            self.eye=self.eye[:2]
        self.texture=self.ctx.texture(bitmap.size,4,bitmap.convert('RGBA').tobytes())
        self.texture.use()
        self.texture.filter=(gl.LINEAR,gl.LINEAR)
        arrays=[]
        for count in (3,4):
            subset=[p for p in polygons if len(p[0])==count]
            if not subset:continue
            v=np.asarray([p[0] for p in subset])
            uv=np.asarray([p[1] for p in subset])
            n=np.cross(v[:,1]-v[:,0],v[:,2]-v[:,0])
            n/=np.maximum(1e-10,np.linalg.norm(n,axis=1,keepdims=True))
            if subset[0][2] is None:
                normals=np.repeat(n[:,None,:],count,axis=1)
            else:
                normals=np.asarray([p[2] for p in subset])
            for indices in ([[0,1,2],[0,2,3]] if count==4 else [[0,1,2]]):
                edge=np.broadcast_to(np.eye(3),(len(v),3,3))
                arrays.append(np.concatenate((v[:,indices],normals[:,indices],uv[:,indices],edge),axis=2))
        data=np.vstack(arrays).reshape(-1,11).astype('f4')
        self.vertices=data[:,:3]
        self.buf=self.ctx.buffer(data.tobytes())
        self.vao=self.ctx.vertex_array(self.program,[(self.buf,'3f 3f 2f 3f','vertex','normal','texcoord','bc')])

    def show(self,dest,mode,style=0,crop=None):
        w,h=(1120,630) if mode=='eye' else (1320,660) if mode=='detail' else (1232,480)
        if mode in ('hip','ads'):
            w,h=960,540
        fb=self.ctx.simple_framebuffer((w*2,h*2))
        fb.use()
        fb.clear(.796,.813,.81,1)
        self.ctx.enable_only(gl.DEPTH_TEST)
        transform=np.array([[0,0,1],[0,1,0],[-1,0,0]],dtype=float)
        low=self.vertices.min(axis=0)
        high=self.vertices.max(axis=0)
        center=(high+low)*.5
        if mode in ('eye','hip','ads'):
            if mode=='ads':
                center=self.iron
                transform=np.diag([-1,1,1])
            elif self.eye is None or not self.authored:
                span=high[2]-low[2]
                ratio=span/(10.99 if span<26 else 70.55 if span>56 else 46.32)
                # MQO and TaCZ use different origins. Register on the upper action
                # and scale by the visible length, using the same virtual lens.
                center=np.array([3.82*ratio,high[1]+2.6*ratio,high[2]-19.21*ratio]) if span<26 else np.array([4.95*ratio,high[1]+2.9*ratio,high[2]-span*(.864 if span>56 else .896)])
                transform=np.diag([-1,1,1])@Rotation.from_euler('xyz',[1.65,-1.2,0],degrees=True).as_matrix().T
            else:
                center,frame=self.eye
                transform=np.diag([1,1,-1])@frame.T
            zoom=1/np.tan(np.deg2rad(35))
        else:
            if mode!='side':
                transform=Rotation.from_euler('xyz',[14,-38,0],degrees=True).as_matrix()@transform
            bbox=(self.vertices-center)@transform.T
            center=center+transform.T@((bbox.max(axis=0)+bbox.min(axis=0))*.5)
            zoom=min(.91*w/h*2/np.ptp(bbox[:,0]),1.79/np.ptp(bbox[:,1]))
            if crop:
                center=np.array(crop[:3])
                zoom=2/crop[-1]
        p=self.program
        p['basis'].write(transform.T.astype('f4').tobytes())
        p['pivot'].value=tuple(center)
        p['scale'].value=(zoom*h/w,zoom)
        p['perspective'].value=mode in ('eye','hip','ads')
        p['style'].value=style
        self.vao.render(gl.TRIANGLES)
        frame=Image.frombytes('RGB',fb.size,fb.read(components=3,alignment=1),'raw','RGB',0,-1)
        frame.resize((w,h),Image.Resampling.LANCZOS).save(dest)
        fb.release()

    def release(self):
        self.vao.release()
        self.buf.release()
        self.texture.release()


def review(directory):
    studio=Studio()
    items=[x for x in json.loads((directory/'catalog.json').read_bytes()) if x.get('project')]
    for row in items:
        key=row['id']
        rifle=key.lower().startswith('ak')
        bolt='98' in key
        refs=['ak74m'] if rifle else ['m700'] if bolt else ['m1911','glock_17']
        files=[('legacy',None),('TaCZ',directory.parent/(key+'.reference'))]+[(s,directory/(s+'.reference')) for s in refs]
        files.append(('production',directory/row['project']))
        for label,file in files:
            dest=directory/(key+'-'+label)
            studio.set_model(original(row) if file is None else loaded(file,label!='production'))
            for projection in ('side','perspective','eye'):
                studio.show(str(dest)+'-'+projection+'.png',projection)
            if label=='production':
                for look in ('hip','ads'):
                    studio.show(f'{dest}-{look}.png',look)
                for i,frame in enumerate(([(0,6.85,4.4,4.95),(0,5.97,16.21,4.6),(0,-.34,10,10.46)] if rifle else
                           [(0,3.31,-4.06,6.3),(0,6,4.11,6.2),(0,7.84,49.34,3.8)] if bolt else
                           [(0,3.65,-2.84,2.5),(0,3.72,4.4,2.75),(0,.53,-2.16,5.53)])):
                    for style in (0,2):
                        studio.show(f'{dest}-{i}-{style}.png','detail',style,frame)
                studio.show(str(dest)+'-wire.png','perspective',2)
            studio.release()
            print(key,label,flush=True)


if __name__=='__main__':
    review(Path(sys.argv[1]))

