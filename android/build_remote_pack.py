"""Produce an Android pack that references upstream and existing pinned repository JARs."""
import argparse, hashlib, json, zipfile
from pathlib import Path
from urllib.parse import quote, urlparse
import re

BASE_SHA=None
REPO='https://raw.githubusercontent.com/YanArche/FrontierOfGodMine/95f4caf86f17e74e18ffd61d3470443d7e3b9fa6/'
OWN={
 'mods/frontier-zombie-skin-1.0.0.jar',
 'mods/woidwatch-android-voice-1.0.0.jar',
 'mods/woidwatch-android-controls-1.0.0.jar',
}
MARKER='frontier-mobile.json'
HOSTS={'cdn.modrinth.com','edge.forgecdn.net','mediafilez.forgecdn.net'}
ROOT=Path(__file__).resolve().parents[1]

def build(src, expected, out):
    if out.exists():raise ValueError('Refusing to overwrite an existing pack')
    with src.open('rb') as f:
        if hashlib.file_digest(f,'sha256').hexdigest()!=expected:raise ValueError('Source pack hash mismatch')
    idx=json.loads((ROOT/'pack/index.json').read_text(encoding='utf-8-sig'))['files']
    part=out.with_suffix('.partial.zip')
    if part.exists():raise ValueError('Existing staging file')
    try:
        remote={}
        with zipfile.ZipFile(src) as old, zipfile.ZipFile(part,'x',allowZip64=True) as new:
            if len(set(old.namelist()))!=len(old.infolist()):raise ValueError('Duplicate source file')
            for info in old.infolist():
                n=info.filename
                if n==MARKER:continue
                data=old.read(n)
                if n.startswith('mods/') and n not in OWN:
                    if not re.fullmatch(r'mods/[a-zA-Z0-9_.+\-]+[.]jar',n):raise ValueError(n)
                    r=idx[n]; digest=hashlib.sha256(data).hexdigest()
                    if digest!=r['sha256']:raise ValueError(f'Index hash mismatch: {n}')
                    if 'url' in r:
                        url=r['url']; p=urlparse(url)
                        if p.scheme!='https' or p.hostname not in HOSTS or p.query or p.fragment:raise ValueError(n)
                    elif 'repo' in r and re.fullmatch(r'(?:pack/vendor|launcher)/[a-zA-Z0-9_.+\-]+[.]jar',r['repo']):
                        url=REPO+quote(r['repo'])
                    else:raise ValueError(f'Unaudited origin: {n}')
                    remote[n]={'sha256':digest,'bytes':len(data),'url':url}
                else:new.writestr(info,data)
            if set(n for n in old.namelist() if n.startswith('mods/'))!=set(remote)|OWN:
                raise ValueError('Unclassified mod')
            m=json.loads(old.read(MARKER)); m['remoteMods']=remote
            new.writestr(MARKER,json.dumps(m,indent=2))
        with zipfile.ZipFile(part) as checked:
            if checked.testzip() is not None or any(n in checked.namelist() for n in remote):
                raise ValueError('External mods were not removed')
            if {n for n in checked.namelist() if n.startswith('mods/')}!=OWN:
                raise ValueError('Only project client modules may be bundled')
        part.replace(out)
    finally:
        part.unlink(missing_ok=True)
    print(f'PASS: {len(remote)} referenced JARs excluded; {len(OWN)} project modules and configs embedded')

if __name__=='__main__':
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('src',type=Path); p.add_argument('out',type=Path); p.add_argument('--sha',required=True)
    a=p.parse_args();build(a.src,a.sha,a.out)
