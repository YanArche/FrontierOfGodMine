import hashlib,zipfile,pathlib,struct,json
p=pathlib.Path('.');s=lambda b:hashlib.sha256(b).hexdigest();base=p/'FINAL-UNSIGNED-launcher39.jar';assert s(base.read_bytes())=='b6811d8dbf2f91175a51a4878e7b291214cdf104e1a231e25f382b63a7f8aa6b'
with zipfile.ZipFile(base) as z:data={n:z.read(n) for n in z.namelist()}
old=data.copy()
for f in sorted(p.joinpath('compile40').glob('*.class')):
 if f.name in ['DirectGame$Installation.class','DirectGame$GameProcessFailure.class']:continue
 data[f.name]=f.read_bytes()
data['art/wardrobe/copper_elytra.png']=p.joinpath('icon40/copper_elytra.png').read_bytes()
b=data['CommunityTools.class'];assert b.count(b'1.11.27')==1;data['CommunityTools.class']=b.replace(b'1.11.27',b'1.11.28')
assert not any(b'1.11.27' in b for n,b in data.items() if n.endswith('.class'))
assert s(data['woidwatch-wardrobe.jar'])=='e577d67981df6a47bc19d3018a5efd265c05bdd55e09c480d2dc6f6668992d86'
out=p/'CANDIDATE-NOT-LIVE-launcher40.jar'
with zipfile.ZipFile(out,'w',zipfile.ZIP_DEFLATED) as z:
 for n,b in data.items():
  zi=zipfile.ZipInfo(n,date_time=(2026,12,23,0,0,0));zi.compress_type=zipfile.ZIP_DEFLATED;z.writestr(zi,b)
changes=[{'name':n,'old':s(old[n]) if n in old else None,'new':s(b)} for n,b in data.items() if old.get(n)!=b]
audit={'base':s(base.read_bytes()),'launcher':s(out.read_bytes()),'bytes':out.stat().st_size,'embedded_game':s(data['woidwatch-wardrobe.jar']),'changes':changes,'version':'1.11.28','build':40}
p.joinpath('CANDIDATE-NOT-LIVE-launcher40.audit.json').write_text(json.dumps(audit,indent=2));print(json.dumps(audit,indent=2))
