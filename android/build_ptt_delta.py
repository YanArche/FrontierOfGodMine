"""Version-check the new Android PTT module without rewriting unrelated pack or profile files."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import zipfile

BASE_SHA='d54190e054f5a6af8a88b05fd3e1911bd5a3dff473c68164a913ffb8848801c2'
BASE_REV='9a8667d3b4463357bb0e249362a719cf519c40e7'
OLD='620af17dbd1e6bc6b909e048d81f207eff6c9aa77015869b223893d2cb2a898b'
KEY='mods/woidwatch-android-controls-1.0.0.jar'
MARKER='frontier-mobile.json'
CONTROLS={'MinecraftGuiScaleMixin','OffhandSignalMixin','WheelSignalMixin','OpenActualWheelMixin','ActualWheelTouchMixin'}

def sha(data):
    return hashlib.sha256(data).hexdigest()

def build(base, jar, expected, ptt_mixin, out):
    if out.exists():
        raise ValueError('Refusing to overwrite an existing payload')
    if not re.fullmatch(r'[A-Za-z0-9_$.]{4,100}',ptt_mixin) or ptt_mixin in CONTROLS:
        raise ValueError('Expected a new PTT mixin class')
    part=out.with_suffix('.partial.zip')
    if part.exists():
        raise ValueError('An unfinished payload already exists')
    with base.open('rb') as f:
        if hashlib.file_digest(f,'sha256').hexdigest()!=BASE_SHA:
            raise ValueError('Wrong baseline ZIP')
    raw=jar.read_bytes()
    if not re.fullmatch('[a-f0-9]{64}',expected) or not 1<=len(raw)<=1024*1024 or sha(raw)!=expected or expected==OLD:
        raise ValueError('Unexpected PTT-sidecar hash or size')
    with zipfile.ZipFile(jar) as c:
        config=json.loads(c.read('woidwatch_android_controls.mixins.json'))
        required=CONTROLS|{ptt_mixin,'FitAndroidContainerWindowMixin','FitAndroidContainerTransitionMixin','ContainerDimensionsAccessor'}
        if not required<=set(config['client']) or c.testzip() is not None:
            raise ValueError('Existing controls or PTT mixin is absent/corrupt')
        for cls in required:
            target=config['package'].replace('.','/')+'/'+cls.replace('.','/')+'.class'
            if not c.read(target).startswith(b'\xca\xfe\xba\xbe'):
                raise ValueError(f'Invalid compiled mixin: {cls}')
    rev=sha(('ww-android-ptt-v1:'+BASE_REV+':'+expected).encode())[:40]
    try:
        with zipfile.ZipFile(base) as old, zipfile.ZipFile(part,'x',allowZip64=True) as new:
            mark=json.loads(old.read(MARKER))
            if mark.get('format')!=2 or mark.get('sourceRevision')!=BASE_REV or sha(old.read(KEY))!=OLD:
                raise ValueError('Wrong pack marker or installed module')
            if len(set(old.namelist()))!=len(old.infolist()):
                raise ValueError('Duplicate baseline entry')
            recent = {KEY:{'old':OLD,'new':expected}}
            previous = {KEY:{'old':'e1027cac000ec8183faee7b2fb5bd71afb144fd77d9f04c4e3527ef7f004412e','new':expected}}
            integrated = {KEY:{'old':None,'new':expected}}
            early = {
                **integrated,
                'mods/frontier-zombie-skin-1.0.0.jar':{'old':None,'new':sha(old.read('mods/frontier-zombie-skin-1.0.0.jar'))},
                'mods/woidwatch-android-voice-1.0.0.jar':{'old':None,'new':sha(old.read('mods/woidwatch-android-voice-1.0.0.jar'))},
            }
            mark.update(baseRevision=BASE_REV,sourceRevision=rev,managedUpdates=recent,upgradePlans={
                BASE_REV:recent,
                '4f80062b1e5fe27b5e5acbb5bb65ec1d66c5758e':{KEY:{'old':'b80788bc51def4c6024c2bf7187eefdb76c71874291a19f2123eebff962e6e6f','new':expected}},
                'd8743d24aed3fed3aad614c1261f6ad18ee2cabd':previous,
                '95f4caf86f17e74e18ffd61d3470443d7e3b9fa6':integrated,
                '043ab5808bd3af52ba68f61185bdc7bc0cac92f7':early,
            })
            for info in old.infolist():
                n=info.filename
                new.writestr(info, raw if n==KEY else json.dumps(mark,indent=2).encode() if n==MARKER else old.read(info))
        with zipfile.ZipFile(base) as old, zipfile.ZipFile(part) as new:
            if set(new.namelist())!=set(old.namelist()) or new.testzip() is not None:
                raise ValueError('Invalid final ZIP')
            for n in old.namelist():
                if n not in (KEY,MARKER) and (old.getinfo(n).CRC,old.getinfo(n).file_size)!=(new.getinfo(n).CRC,new.getinfo(n).file_size):
                    raise ValueError(f'Unexpected replacement: {n}')
            if sha(new.read(KEY))!=expected:
                raise ValueError('Final module mismatch')
        part.replace(out)
    finally:
        part.unlink(missing_ok=True)
    print(rev)

if __name__=='__main__':
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('base',type=Path); p.add_argument('jar',type=Path); p.add_argument('out',type=Path)
    p.add_argument('--sha',required=True); p.add_argument('--ptt-mixin',required=True)
    a=p.parse_args()
    build(a.base,a.jar,a.sha,a.ptt_mixin,a.out)
