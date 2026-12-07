"""Build the experimental Android touch payload without replacing upstream mods."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import zipfile

BASE_REV = '95f4caf86f17e74e18ffd61d3470443d7e3b9fa6'
BASE_SHA = '3d366125df1c5b948112449b6cb9f296cb89be1b122a5cbea657ca8a266e7c70'
MARKER = 'frontier-mobile.json'


def sha(path):
    with path.open('rb') as stream:
        return hashlib.file_digest(stream, 'sha256').hexdigest()


def build(baseline, sidecar, expected, out):
    if out.exists():
        raise ValueError('Refusing to overwrite an existing payload')
    if sha(baseline) != BASE_SHA:
        raise ValueError('Unexpected 10000008 baseline')
    if (not re.fullmatch(r'woidwatch-android-(?:touch|wheel|controls)[a-zA-Z0-9._-]*[.]jar', sidecar.name)
            or not re.fullmatch(r'[a-f0-9]{64}', expected) or not 0 < sidecar.stat().st_size <= 1024*1024):
        raise ValueError('Not a small WoidWatch touch sidecar')
    raw = sidecar.read_bytes()
    if hashlib.sha256(raw).hexdigest() != expected:
        raise ValueError('Sidecar hash mismatch')
    key = 'mods/' + sidecar.name
    revision = hashlib.sha256(('ww-android-touch-v1\n' + BASE_REV + '\n' + key + '\n' + expected).encode()).hexdigest()[:40]
    part = out.with_suffix('.partial.zip')
    if part.exists():
        raise ValueError('A staging file already exists')
    try:
        with zipfile.ZipFile(baseline) as z, zipfile.ZipFile(part, 'x', allowZip64=True) as staged:
            old = set(z.namelist())
            if key in old or len(old) != len(z.infolist()):
                raise ValueError('Unexpected duplicate')
            m = json.loads(z.read(MARKER))
            if m.get('format') != 2 or m.get('sourceRevision') != BASE_REV:
                raise ValueError('Wrong recorded mobile baseline')
            m['baseRevision'] = BASE_REV
            m['desktopRevision'] = BASE_REV
            m['sourceRevision'] = revision
            m['managedUpdates'] = {key: {'old': None, 'new': expected}}
            for info in z.infolist():
                if info.filename != MARKER:
                    staged.writestr(info, z.read(info))
            staged.writestr(key, raw)
            staged.writestr(MARKER, json.dumps(m, indent=2))
        with zipfile.ZipFile(part) as check, zipfile.ZipFile(baseline) as old:
            if check.testzip() is not None or set(check.namelist()) != set(old.namelist()) | {key}:
                raise ValueError('Incomplete touch payload')
            for n in old.namelist():
                if n != MARKER and (check.getinfo(n).CRC != old.getinfo(n).CRC or
                                     check.getinfo(n).file_size != old.getinfo(n).file_size):
                    raise ValueError(f'Unexpected baseline change: {n}')
            if check.read(key) != raw:
                raise ValueError('Unexpected touch JAR contents')
        part.replace(out)
    finally:
        part.unlink(missing_ok=True)
    print(f'PASS: baseline payload preserved, one touch JAR added, mobile pack revision {revision}')


if __name__ == '__main__':
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('baseline', type=Path)
    p.add_argument('sidecar', type=Path)
    p.add_argument('out', type=Path)
    p.add_argument('--sha', required=True)
    a = p.parse_args()
    build(a.baseline, a.sidecar, a.sha, a.out)
