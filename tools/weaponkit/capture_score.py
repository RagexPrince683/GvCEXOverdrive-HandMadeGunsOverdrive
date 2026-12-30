"""Pair unencoded Minecraft framebuffer samples with independent renders and video frames."""
from pathlib import Path
import json
import sys
import subprocess
import numpy as np
from PIL import Image


def score(directory,run):
    data=json.loads((directory/'catalog.json').read_bytes())
    table=['weapon,pose,frame,foreground_pixels,projection_within_32,recording_within_16,mean_channel_error']
    for i,entry in enumerate(row for row in data if row.get('project')):
        name=entry['id']
        film=directory/(name+'.mp4')
        files=sorted((run/'Client').glob(f'raw-{2*i+2}-*.rgb'))
        required={26:'hip',49:'ads',102:'reload',115:'late',144:'return'}
        for file in files:
            _,slot,step,frame=file.stem.split('-')
            pose=required.pop(int(step))
            observed=np.frombuffer(file.read_bytes(),dtype=np.uint8).reshape(540,960,3)[::-1].astype(int)
            video=subprocess.check_output(['ffmpeg','-loglevel','error','-i',str(film),'-vf',
                'select=eq(n\\,'+frame+')','-frames:v','1','-f','rawvideo','-pix_fmt','rgb24','-'])
            recorded=np.frombuffer(video,dtype=np.uint8).reshape(observed.shape).astype(int)
            if pose in ['ads','hip']:
                path=directory/f'rig-{slot}-{step}.png'
                candidate=np.asarray(Image.open(path).convert('RGB'),dtype=int)
                if candidate.shape!=observed.shape:raise ValueError('Use matching 960x540 evidence')
                # Authoring renderer clears to a constant background. Count all projected
                # model pixels, including misses on sky, sleeves or terrain. Hide HUD only.
                mask=np.max(abs(candidate-candidate[0,0]),axis=2)>6
                mask[395:507,675:889]=False
                mask[494:,294:667]=False
                mask[441:472,360:607]=False
                mask[238:307,748:882]=False
                mask[252:288,464:496]=False
                if mask.sum()<500:raise ValueError('No mesh projection '+name)
                delta=abs(candidate-observed)[mask]
                passed=(np.max(delta,axis=1)<=32).mean()
                fidelity=(np.max(abs(recorded-observed)[mask],axis=1)<=16).mean()
                table.append(f'{name},{pose},{frame},{mask.sum()},{passed:.5f},{fidelity:.5f},{delta.mean():.3f}')
                print(table[-1])
        if required:raise ValueError('Missing captured observations '+str(required))
    (directory/'Similarity.csv').write_text('\n'.join(table),encoding='utf8')


if __name__=='__main__':
    score(Path(sys.argv[1]),Path(sys.argv[2]))

