"""Derive a private mobile validation payload from the pinned 10000006 pack."""
import argparse, hashlib, json, zipfile
from pathlib import Path

BASE='043ab5808bd3af52ba68f61185bdc7bc0cac92f7'
DESKTOP='95f4caf86f17e74e18ffd61d3470443d7e3b9fa6'
BASE_SHA='08dd4c2ff0900dd43b18f34a6c40fb1bb31db0892336d4c5b10233509cdb5ed2'
SKIN_SHA='e6b5a36742d796863fec5c245c5b40f551bbb0ead6e4735df210122b983a7eb4'
SKIN='mods/frontier-zombie-skin-1.0.0.jar'
VOICE='mods/woidwatch-android-voice-1.0.0.jar'
MARKER='frontier-mobile.json'

def sha(raw): return hashlib.sha256(raw).hexdigest()

def verified_file(path, expected):
    value=path.read_bytes()
    if sha(value)!=expected: raise ValueError(f'Unexpected artifact hash: {path.name}')
    return value

def build(baseline, skin, voice, voice_sha, out):
    if out.exists(): raise ValueError('Refusing to overwrite an existing payload')
    with baseline.open('rb') as f:
        if hashlib.file_digest(f,'sha256').hexdigest()!=BASE_SHA: raise ValueError('Wrong baseline')
    additions={SKIN:verified_file(skin,SKIN_SHA),VOICE:verified_file(voice,voice_sha)}
    part=out.with_suffix('.partial.zip')
    try:
        with zipfile.ZipFile(baseline) as z, zipfile.ZipFile(part,'w',allowZip64=True) as staged:
            old=set(z.namelist())
            if old.intersection(additions) or len(old)!=len(z.infolist()): raise ValueError('Unexpected duplicate')
            m=json.loads(z.read(MARKER))
            if m.get('format')!=2 or m.get('sourceRevision')!=BASE: raise ValueError('Wrong base revision')
            m['baseRevision']=BASE
            m['sourceRevision']=DESKTOP
            for key, raw in additions.items():
                m['managedUpdates'][key]={'old':None,'new':sha(raw)}
                staged.writestr(key,raw,compress_type=zipfile.ZIP_STORED)
            for info in z.infolist():
                if info.filename!=MARKER: staged.writestr(info,z.read(info))
            staged.writestr(MARKER,json.dumps(m,indent=2))
        with zipfile.ZipFile(part) as check, zipfile.ZipFile(baseline) as src:
            if check.testzip() is not None: raise ValueError('Corrupt payload')
            assert set(check.namelist()) == set(src.namelist())|set(additions)
            assert all(check.getinfo(n).CRC==src.getinfo(n).CRC for n in src.namelist() if n!=MARKER)
            assert all(sha(check.read(n))==sha(raw) for n,raw in additions.items())
        part.replace(out)
    finally:
        part.unlink(missing_ok=True)
    print('PASS: unchanged baseline files, tested client skin and audited voice sidecar added')

if __name__=='__main__':
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('baseline',type=Path)
    p.add_argument('skin',type=Path)
    p.add_argument('voice',type=Path)
    p.add_argument('out',type=Path)
    p.add_argument('--voice-sha',required=True)
    a=p.parse_args()
    build(a.baseline,a.skin,a.voice,a.voice_sha,a.out)
