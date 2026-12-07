"""Replace only the previously managed Android controls module on 10000010."""
import argparse, hashlib, json, zipfile
from pathlib import Path
import re

BASE_SHA='cacb8fccfd3edb395fe83084156c92d0ca279b5f533ebe7bc1bdcf2728504b89'
BASE_REV='d8743d24aed3fed3aad614c1261f6ad18ee2cabd'
OLD='e1027cac000ec8183faee7b2fb5bd71afb144fd77d9f04c4e3527ef7f004412e'
KEY='mods/woidwatch-android-controls-1.0.0.jar'
MARKER='frontier-mobile.json'

def sha(data): return hashlib.sha256(data).hexdigest()

def build(base, jar, expected, out):
    if out.exists(): raise ValueError('Refusing to overwrite an existing payload')
    part=out.with_suffix('.partial.zip')
    if part.exists(): raise ValueError('A staging file exists already')
    with base.open('rb') as f:
        if hashlib.file_digest(f,'sha256').hexdigest()!=BASE_SHA: raise ValueError('Unexpected base ZIP')
    raw=jar.read_bytes()
    if not re.fullmatch('[a-f0-9]{64}',expected) or len(raw)>1024*1024 or sha(raw)!=expected or expected==OLD:
        raise ValueError('Unexpected Android controls sidecar')
    with zipfile.ZipFile(jar) as c:
        config=json.loads(c.read('woidwatch_android_controls.mixins.json'))
        if not {'MinecraftGuiScaleMixin','OffhandSignalMixin'} <= set(config['client']):
            raise ValueError('Both touch improvements must be present')
        if c.testzip() is not None: raise ValueError('Invalid sidecar archive')
    rev=sha(('ww-android-hud-v1:'+BASE_REV+':'+expected).encode())[:40]
    try:
        with zipfile.ZipFile(base) as old, zipfile.ZipFile(part,'x',allowZip64=True) as new:
            mark=json.loads(old.read(MARKER))
            if mark.get('format')!=2 or mark.get('sourceRevision')!=BASE_REV or sha(old.read(KEY))!=OLD:
                raise ValueError('Wrong base marker or module')
            if len(set(old.namelist()))!=len(old.infolist()): raise ValueError('Duplicate base entry')
            mark.update(baseRevision=BASE_REV,sourceRevision=rev,managedUpdates={KEY:{'old':OLD,'new':expected}})
            for info in old.infolist():
                n=info.filename
                new.writestr(info, raw if n==KEY else json.dumps(mark,indent=2).encode() if n==MARKER else old.read(info))
        with zipfile.ZipFile(base) as old, zipfile.ZipFile(part) as new:
            if set(new.namelist())!=set(old.namelist()) or new.testzip() is not None: raise ValueError('Invalid final ZIP')
            for n in old.namelist():
                if n not in (KEY,MARKER) and (old.getinfo(n).CRC,old.getinfo(n).file_size)!=(new.getinfo(n).CRC,new.getinfo(n).file_size):
                    raise ValueError(f'Unexpected replacement: {n}')
            if sha(new.read(KEY))!=expected: raise ValueError('Final module mismatch')
        part.replace(out)
    finally:
        part.unlink(missing_ok=True)
    print(rev)

if __name__=='__main__':
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('base',type=Path); p.add_argument('jar',type=Path)
    p.add_argument('out',type=Path); p.add_argument('--sha',required=True)
    a=p.parse_args()
    build(a.base,a.jar,a.sha,a.out)
