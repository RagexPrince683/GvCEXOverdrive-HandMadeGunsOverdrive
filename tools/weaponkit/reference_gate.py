"""Preflight recorded evidence. Human visual decisions remain authoritative."""
import hashlib
import json
from pathlib import Path
from PIL import Image


def require_photos(item,project):
    note=project.with_suffix('.photos.json')
    if not note.is_file():
        raise ValueError(item+' needs a real-photo study. See README.md#real-photo-requirement')
    study=json.loads(note.read_text(encoding='utf-8-sig'))
    if study.get('item')!=item or not study.get('variant','').strip():
        raise ValueError('Identify the photographed variant for '+item)
    required={'profile','oblique','first_person','finish'}
    seen=set()
    for shot in study.get('photos',[]):
        if not all(isinstance(shot.get(field),str) and shot[field].strip()
                   for field in ('file','view','source','observation')):
            raise ValueError('Incomplete photo record for '+item)
        photo=note.parent/shot['file']
        checksum=hashlib.sha256(photo.read_bytes()).hexdigest()
        if checksum in seen:
            raise ValueError('Repeated photograph for '+item)
        seen.add(checksum)
        with Image.open(photo) as image:
            image.verify()
        required.discard(shot['view'])
    if required:
        raise ValueError(item+' is missing photo views '+', '.join(sorted(required)))
    if not project.is_file() or study.get('reviewed_sha256')!=hashlib.sha256(project.read_bytes()).hexdigest():
        raise ValueError(item+' needs an editable project reviewed against the real photographs')
