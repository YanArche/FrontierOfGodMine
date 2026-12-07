"""Build unpacked, nondestructive profiles from audited exact mobile archives."""
import json
from pathlib import Path
import sys
import zipfile

def put(path,data):
    path.parent.mkdir(parents=True,exist_ok=True)
    path.write_bytes(data)

root=Path(sys.argv[1])
fixtures=Path(sys.argv[2])
name='frontier-mobile.json'
base={'06':'Frontier-Android-043ab58.zip','08':'Frontier-Android-95f4caf-voice.zip',
      '10':'Frontier-Android-Touch-10000010-final.zip','11':'Frontier-Android-HUD-10000011.zip'}
with zipfile.ZipFile(root/'Frontier-Android-PTT-10000013.zip') as current:
    plan=json.loads(current.read(name))
    for label in (*base,'unknown','modified'):
        game=fixtures/label/'profile'; stage=fixtures/label/'payload'
        with zipfile.ZipFile(root/base.get(label,base['11'])) as old:
            raw=old.read(name); marker=json.loads(raw)
            update=plan['upgradePlans'][marker['sourceRevision']]
            if label=='unknown':
                marker['sourceRevision']='00'*20
                raw=json.dumps(marker).encode()
            put(game/name,raw); put(stage/name,current.read(name))
            put(game/'options.txt',b'guiScale:5\n')
            put(game/'mods/custom.jar',b'personal-mod')
            put(game/'saves/Fixture/level.dat',b'private-world')
            for path,spec in update.items():
                if spec['old'] is not None:
                    put(game/path,b'manually-edited' if label=='modified' else old.read(path))
                put(stage/path,current.read(path))
