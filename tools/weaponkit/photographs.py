"""Cache real photographic evidence and credit outside the checkout. No image export to game packs."""
import hashlib
import json
import sys
from pathlib import Path
from concurrent.futures import ThreadPoolExecutor
import re
import html
import subprocess
import tempfile
from urllib.parse import unquote, quote
from PIL import Image


def fetch(folder,key,url):
    dest=folder/(key+'.jpg')
    def request(source):
        return subprocess.check_output(['curl','-f','-sSL','--max-time','20',source],stderr=subprocess.DEVNULL)
    try:
        if dest.exists() and dest.with_suffix('.json').is_file():
            info=json.loads(dest.with_suffix('.json').read_bytes())
            if info['source']==url:
                return key,'cached'
            raise ValueError('Existing credit belongs to another image')
        source=url
        if 'commons.wikimedia.org/wiki/' in url:
            doc=html.unescape(request(url).decode('utf8','replace'))
            url=re.search(r'class="fullImageLink"[^>]*>\s*<a href="([^"]+)"',doc)[1]
        raw=request(url)
        with tempfile.TemporaryDirectory() as tmp:
            photo=Path(tmp)/'source'
            photo.write_bytes(raw)
            with Image.open(photo) as original:
                dims=original.size
                original.verify()
            if max(dims)<500:raise ValueError('Too small')
            # Review proxies only. Never insert source pictures in an atlas.
            subprocess.run(['ffmpeg','-v','error','-i',str(photo),'-vf',
                'scale=min(1400\\,iw):-2','-q:v','2','-frames:v','1','-y',str(dest)],check=True)
            dest.with_suffix('.json').write_text(json.dumps(dict(source=source,file=dest.name,
               original_sha256=hashlib.sha256(raw).hexdigest(),resolution=dims),indent=2),encoding='utf8')
        return key,dims
    except Exception as exc:
        return key,str(exc)[:90]


if __name__=='__main__':
    folder=Path(sys.argv[1])
    paths=json.loads((folder/'sources.json').read_bytes())
    with ThreadPoolExecutor(max_workers=3) as pool:
        for row in pool.map(lambda x:fetch(folder,*x),paths.items()):
            print(*row,flush=True)
