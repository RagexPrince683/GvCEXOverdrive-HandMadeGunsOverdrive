"""Welded lofts, turned parts and path sweeps for native free-format meshes."""
from math import cos, sin, pi, dist, hypot, radians
from scipy.interpolate import PchipInterpolator
import numpy as np


def rounded(w,h,r,n=5):
    # Quadrants retain an actual flat and its tangent points on both sides.
    a,b=w*.5,h*.5
    r=min(r,.995*a,.995*b)
    return [(sx*(a-r)+r*cos(t),sy*(b-r)+r*sin(t))
            for i,(sx,sy) in enumerate(((1,1),(-1,1),(-1,-1),(1,-1)))
            for t in (pi/2*(i+j/n) for j in range(n+1))]


def oval(w,h,count=40,exponent=1):
    def f(v):
        return (abs(v)**exponent)*(1 if v>0 else -1)
    return [(w*f(cos(a))*.5,h*f(sin(a))*.5) for a in (2*pi*i/count for i in range(count))]


def loft(r,name,finish,rings,parent='root',closed=False,crease=47):
    """The ring basis is right handed. Side UV distance follows the actual sweep."""
    uid=r.uid('surface/'+name)
    if uid in r.element_ids:
        raise ValueError('Repeated mesh '+name)
    r.element_ids.add(uid)
    vertices,faces={},{}
    n=len(rings[0])
    def key(i,j):
        return format((i%len(rings))*n+j%n,'x')
    for i,ring in enumerate(rings):
        if len(ring)!=n:
            raise ValueError(name+' has mismatched stations')
        for j,point in enumerate(ring):
            vertices[key(i,j)]=[round(float(v),6) for v in point]
    geom=dict(type='mesh',uuid=uid,name=name,vertices=vertices,origin=[0,0,0],
              rotation=[0,0,0],faces=faces,hmg_crease=crease)
    r.elements.append(geom)
    r.bones[parent]['children'].append(uid)
    def face(keys,coords):
        face=dict(vertices=keys,uv=dict(zip(keys,coords)),texture=0)
        faces[format(len(faces),'x')]=face
        return face
    center=np.mean(rings,axis=1)
    # A shared UV seam wraps the underside rather than splitting the broad flats.
    sections=rings+[rings[0]] if closed else rings
    stride=np.mean([np.linalg.norm(np.diff(row+[row[0]],axis=0),axis=1) for row in rings],axis=0)
    band=np.cumsum([0,*stride])
    length=np.cumsum([0,*np.mean(np.linalg.norm(np.diff(sections,axis=0),axis=2),axis=1)])
    patches=[]
    for i in range(len(sections)-1):
        for j in range(n):
            keys=[key(i,j),key(i,j+1),key(i+1,j+1),key(i+1,j)]
            patches.append(face(keys,[(length[i],band[j]),(length[i],band[j+1]),
                                      (length[i+1],band[j+1]),(length[i+1],band[j])]))
    # The facing of the rolled surface drives a continuous satin reflection
    # across the UV seam. Different slopes on the same part catch different light.
    curve=np.array(sections)
    tangent=np.roll(curve,-1,axis=1)-np.roll(curve,1,axis=1)
    unit=np.cross(tangent,np.gradient(curve,axis=0))
    unit/=np.maximum(1e-8,np.linalg.norm(unit,axis=2,keepdims=True))
    r.islands.append((name,finish,patches,length[-1],band[-1],(length,band,unit)))
    if closed:
        return
    for end in (0,len(rings)-1):
        c=center[end]
        # Project the planar cap onto its own basis. Separate UVs keep end grain local.
        axis=np.array(rings[end][0])-c
        axis/=np.linalg.norm(axis)
        cross=np.cross(axis,np.array(rings[end][n//4])-c)
        second=np.cross(cross/np.linalg.norm(cross),axis)
        uv=(np.array(rings[end])-c)@np.array([axis,second]).T
        size=np.ptp(uv,axis=0)
        uv-=uv.min(axis=0)
        center_id='cap'+str(end)
        vertices[center_id]=[round(float(x),6) for x in c]
        caps=[]
        for j in range(n):
            a,b=(j,(j+1)%n) if end else ((j+1)%n,j)
            caps.append(face([center_id,key(end,a),key(end,b)],[uv.mean(axis=0),uv[a],uv[b]]))
        r.islands.append((name,finish,caps,*size,True))


def body(r,name,finish,stations,profile,x=0,parent='root',steps=1,crease=47):
    zs=[s[0] for s in stations]
    curve=PchipInterpolator(zs,[s[1:] for s in stations])
    rings=[]
    for z in [a+(b-a)*i/steps for a,b in zip(zs,zs[1:]) for i in range(steps)]+[zs[-1]]:
        low,high,width=curve(z)
        rings.append([(x+dx,(low+high)*.5+dy,z) for dx,dy in profile(width,high-low,z)])
    loft(r,name,finish,rings,parent,crease=crease)


def wood(r,name,finish,stations):
    def section(w,h,z):
        contour=[]
        for x,y in oval(w,h,48,.78):
            # Hand-sanded cheek, a narrower comb and a fuller belly.
            v=y/h
            waist=.09 if 'stock' in name else .04
            contour.append((x*(1-waist*v-.085*v*v),y))
        return contour
    body(r,name,finish,stations,section,steps=4)


def turned(r,name,finish,y,start,end,d,x=0,parent='root',axis=2):
    radius=d*.5
    lip=min(d*.055,(end-start)*.24)
    count=40 if d>.74 else 28 if d>.38 else 20
    def section(z,radius):
        return [((x+u,y+v,z) if axis==2 else (z,y+u,x+v) if axis==0 else (y+u,z,x-v)) for u,v in oval(2*radius,2*radius,count)]
    stations=[(start,radius-lip),(start+.3*lip,radius-.29*lip),(start+lip,radius),
              (end-lip,radius),(end-.3*lip,radius-.29*lip),(end,radius-lip)]
    loft(r,name,finish,[section(z,radius) for z,radius in stations],parent)


def fastener(r,name,finish,y,z,x,d,depth=.06,parent='root'):
    turned(r,name,finish,y,x-depth*.5,x+depth*.5,d,z,parent,0)


def strip(r,name,finish,width,z0,y0,z1,y1,thickness,x=0,parent='root'):
    span=hypot(y1-y0,z1-z0)
    c=(z1-z0)/span
    s=(y1-y0)/span
    edge=min(thickness,width,span)*.18
    rings=[]
    for t,inset in [(0,edge),(edge,0),(span-edge,0),(span,edge)]:
        profile=rounded(width-2*inset,thickness-2*inset,edge,3)
        rings.append([(x+u,y0+t*s+v*c,z0+t*c-v*s) for u,v in profile])
    loft(r,name,finish,rings,parent)


def ribbon(r,name,finish,path,width,depth,parent='root',x=0):
    # Offset each section along the normal to the centreline. No butt joints in bends.
    arc=np.cumsum([0]+[dist(a,b) for a,b in zip(path,path[1:])])
    curve=PchipInterpolator(arc,path)
    rings=[]
    for t in np.linspace(0,arc[-1],max(22,4*len(path))):
        z,y=curve(t)
        dz,dy=curve(t,1)
        if hypot(dy,dz)<1e-6:
            dz,dy=curve(t+.0001)-curve(t-.0001)
        length=hypot(dy,dz)
        rings.append([(x+u,y+v*dz/length,z-v*dy/length)
                      for u,v in rounded(width,depth,depth*.41,4)])
    loft(r,name,finish,rings,parent)


def guard(r,name,z,y,back,top):
    ribbon(r,name+' bow','blue',[(back,top),(back+.06,y+.56),(back+.25,y+.18),
           (back+.7,y),(z-.85,y),(z-.36,y+.09),(z-.1,y+.37),(z,top)],.46,.215)
    ribbon(r,name+' blade','steel',[(back+1.38,top),(back+1.62,top-.58),
           (back+1.54,y+.88),(back+1.31,y+.49),(back+1.04,y+.33)],.31,.19)


def loop(r,name,finish,y,z,rx,ry,depth,gauge,parent='root'):
    rings=[]
    for a in np.linspace(0,2*pi,48,endpoint=False):
        rings.append([((rx+u)*cos(a),y+(ry+u)*sin(a),z-v)
                      for u,v in rounded(gauge,depth,min(depth,gauge)*.28,3)])
    loft(r,name,finish,rings,parent,closed=True)


def sling(r,name,y,z,x):
    fastener(r,name+' escutcheon','oxide',y,z,x,.54,.14)
    fastener(r,name+' pivot','pin',y,z,x*1.07,.31,.13)
    ribbon(r,name+' swivel','blue',[(z-.43,y+.09),(z-.42,y-.32),(z-.28,y-.48),
           (z+.29,y-.48),(z+.42,y-.31),(z+.43,y+.09)],.135,.11,x=x*1.12)




def validate(project):
    """Reject bad topology and missing rig contracts before writing a preview pack."""
    from collections import Counter
    parts={item['uuid']:item for item in project['elements']}
    if len(parts)!=len(project['elements']) or not parts:
        raise ValueError('Missing mesh or repeated UUID')
    groups=set()
    def visit(bone):
        groups.add(bone['name'])
        for child in bone['children']:
            if isinstance(child,dict):
                visit(child)
            else:
                parts.pop(child)
    visit(project['outliner'][0])
    required={'idle_view','iron_view','thirdperson_hand','hmg_viewmodel','lefthand_pos','righthand_pos'}
    if parts or required-groups:
        raise ValueError('Unbound mesh or missing view/hand frame')
    width,height=project['resolution']['width'],project['resolution']['height']
    for part in project['elements']:
        if part['type']!='mesh':
            raise ValueError('Review geometry must be an editable mesh: '+part['name'])
        pts=part['vertices']
        edges=Counter()
        triangles=[]
        for face in part['faces'].values():
            ring=face['vertices']
            if len(set(ring))!=len(ring) or len(ring) not in (3,4) or face['texture']!=0:
                raise ValueError('Invalid polygon in '+part['name'])
            edges.update(zip(ring,ring[1:]+ring[:1]))
            for j in range(2,len(ring)):
                triangles.append([pts[ring[k]] for k in (0,j-1,j)])
            for id in ring:
                u,v=face['uv'][id]
                if not (0<=u<=width and 0<=v<=height):
                    raise ValueError('UV out of range in '+part['name'])
        if any(count!=1 or edges[b,a]!=1 for (a,b),count in edges.items()):
            raise ValueError('Open or inconsistently wound surface in '+part['name'])
        xyz=np.array([pts[key] for key in pts])
        v=np.asarray(triangles)
        crosses=np.cross(v[:,1]-v[:,0],v[:,2]-v[:,0])
        if not len(v) or np.min(np.linalg.norm(crosses,axis=1))<1.e-9:
            raise ValueError('Degenerate triangle in '+part['name'])
        if np.sum(crosses*v[:,0])<=0:
            raise ValueError('Inverted shell in '+part['name'])
        if len(xyz)<8 or not np.isfinite(xyz).all():
            raise ValueError('Invalid positions in '+part['name'])
