"""Reconcile the current WoidWatch Android payload against an audited desktop index."""
import argparse, hashlib, json, re, urllib.request, zipfile
from pathlib import Path
ROOT = Path(__file__).resolve().parents[1]
EXCLUDED = ('mods/distanthorizons-', 'mods/iris-', 'mods/customskinloader_',
            'mods/essential_', 'mods/createbetterfps-')
LIMIT = 2 * 1024**3
OPTIONS = (
    "renderDistance:5\nsimulationDistance:5\nmaxFps:30\nentityDistanceScaling:0.75\n"
    "graphicsMode:0\nparticles:1\nbiomeBlendRadius:0\nshowSubtitles:true\nlang:ru_ru\nguiScale:0\n"
)
WARDROBE = "mods/woidwatch-wardrobe.jar"

def sha(blob):
    return hashlib.sha256(blob).hexdigest()

def verified_zip(path):
    ar=zipfile.ZipFile(path)
    names=ar.namelist()
    if len(names)!=len(set(names)):
        ar.close()
        raise ValueError(f"{path}: duplicate ZIP entries")
    if len(names)>3000 or sum(n.file_size for n in ar.infolist())>LIMIT:
        ar.close()
        raise ValueError(f"{path}: payload exceeds mobile installer bounds")
    return ar

def unsafe(path):
    return ("\\" in path or ":" in path or path.startswith("/") or
            any(name in ("",".","..") for name in path.split("/")))

def download(url, expected, cache):
    from urllib.parse import urlparse
    p=urlparse(url)
    if p.scheme!='https' or p.hostname not in ('mediafilez.forgecdn.net','edge.forgecdn.net','cdn.modrinth.com'):
        raise ValueError(f"Unapproved package origin: {p.hostname}")
    dest=cache/(expected+".bin")
    if dest.exists() and sha(data:=dest.read_bytes())==expected:
        return data
    with urllib.request.urlopen(url,timeout=30) as resp:
        data=resp.read(256*1024**2+1)
    if len(data)>256*1024**2 or sha(data)!=expected:
        raise ValueError("Remote file did not match pack hash")
    dest.write_bytes(data)
    return data

def build(desktop_path, baseline_path, output, revision, baseline_10000002=None):
    if not re.fullmatch(r"[a-f0-9]{40}",revision):
        raise ValueError("Pass exact Git commit of pack index")
    index=json.loads((ROOT/"pack/index.json").read_text(encoding="utf-8-sig"))
    expected=index["files"]
    retained={k:v for k,v in expected.items() if k!="options.txt" and not k.startswith("shaderpacks/")
              and not k.lower().startswith(EXCLUDED)}
    root=ROOT.resolve()
    output.parent.mkdir(exist_ok=True,parents=True)
    cache=output.parent/"downloads"
    cache.mkdir(exist_ok=True)
    staged=output.with_suffix(output.suffix+".part")
    if output.resolve() in (baseline_path.resolve(),desktop_path.resolve()):
        raise ValueError("Output must be new")
    updates={}
    installed_hash=None
    if baseline_10000002:
        with baseline_10000002.open("rb") as f:
            if hashlib.file_digest(f,"sha256").hexdigest() != "2acad3f3d6dd94bf536abe3c3276198f61d6dea2401232f8c62adf9eacc85c3a":
                raise ValueError("Unexpected legacy 10000002 archive")
        with verified_zip(baseline_10000002) as legacy:
            installed_hash=sha(legacy.read(WARDROBE))
    try:
        with verified_zip(desktop_path) as desktop, verified_zip(baseline_path) as baseline, zipfile.ZipFile(staged,"w") as mobile:
            old=set(baseline.namelist()); base=set(desktop.namelist())
            def get(path,record):
                exact=record["sha256"]
                if not re.fullmatch(r"[a-f0-9]{64}",exact): raise ValueError(path)
                if "repo" in record:
                    if unsafe(record["repo"]): raise ValueError(path)
                    rp=(root/record["repo"]).resolve()
                    if not rp.is_relative_to(root): raise ValueError(path)
                    if rp.is_file() and sha(value:=rp.read_bytes())==exact: return value
                if path in old and sha(value:=baseline.read(path))==exact:return value
                if path in base and sha(value:=desktop.read(path))==exact:return value
                if "url" in record:return download(record["url"],exact,cache)
                raise ValueError(f"Cannot recover exact pack member: {path}")
            for path,record in sorted(retained.items()):
                if unsafe(path): raise ValueError(path)
                value=get(path,record)
                if path.startswith("mods/") and not value: raise ValueError(f"Empty mod: {path}")
                if path.startswith("mods/") or path=="config/zombifiedplayer-server.toml":
                    previous=sha(baseline.read(path)) if path in old else None
                    if previous!=record["sha256"]:
                        updates[path]={"old":previous,"new":record["sha256"]}
                mobile.writestr(path,value,compress_type=zipfile.ZIP_STORED if path.lower().endswith((".jar",".zip",".png")) else zipfile.ZIP_DEFLATED)
            for path in sorted(old-retained.keys()):
                if path.startswith("mods/GrandTeleport-") and path.lower().endswith(".jar"):
                    updates[path]={"old":sha(baseline.read(path)),"new":None}
            if installed_hash and WARDROBE in updates and installed_hash!=updates[WARDROBE]["old"]:
                updates[WARDROBE]["oldAlso"]=installed_hash
            if WARDROBE not in retained:
                raise ValueError("Current index must cover the wardrobe jar exactly once")
            mobile.writestr("options.txt",OPTIONS)
            mobile.writestr("frontier-mobile.json",json.dumps({
                "format":2,"id":"frontier-of-god","version":index["packVersion"],
                "sourceRevision":revision,"minecraft":index["minecraft"],"neoforge":index["neoforge"],
                "graphicsExclusions":[p for p in sorted(expected) if p.lower().startswith(EXCLUDED)],
                "managedUpdates":updates,
            },indent=2))
        with verified_zip(staged) as check:
            corrupt=check.testzip()
            if corrupt: raise ValueError(f"CRC mismatch: {corrupt}")
        staged.replace(output)
    finally:
        staged.unlink(missing_ok=True)
    print("Validated mobile pack",len(retained)+2,"entries; managed legacy updates:",json.dumps(updates))
if __name__=="__main__":
    cli=argparse.ArgumentParser(description=__doc__)
    cli.add_argument("desktop",type=Path);cli.add_argument("baseline",type=Path);cli.add_argument("output",type=Path)
    cli.add_argument("--revision",required=True)
    cli.add_argument("--baseline-10000002",type=Path)
    a=cli.parse_args();build(a.desktop,a.baseline,a.output,a.revision,a.baseline_10000002)
