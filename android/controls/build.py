"""Build the Android-only real Frontier wheel adapter against the pinned installed libraries."""
import argparse
import hashlib
import os
from pathlib import Path
import subprocess
import tempfile
import zipfile

HERE = Path(__file__).resolve().parent
PROJECT = HERE.parents[1]
PINNED_WHEEL = PROJECT / "pack/vendor/simplerkeybinds-1.0.0+1.21.1.jar"
NEO = Path("net/neoforged/neoforge/21.1.267")


def build(jdk_bin, libraries, output):
    with tempfile.TemporaryDirectory() as tmp:
        tmp = Path(tmp)
        classes = tmp/"classes"
        classes.mkdir()
        javac = jdk_bin / ("javac.exe" if os.name == "nt" else "javac")
        lib = [libraries / NEO / f"neoforge-21.1.267-{n}.jar" for n in ("client", "universal")]
        ml = libraries / "net/fabricmc/sponge-mixin/0.16.4+mixin.0.8.7/sponge-mixin-0.16.4+mixin.0.8.7.jar"
        lib += [libraries / "net/minecraft/client/1.21.1-20240808.144430/client-1.21.1-20240808.144430-srg.jar", ml, PINNED_WHEEL]
        for subtree in ("com/mojang/brigadier", "com/mojang/datafixerupper", "org/ow2/asm/asm",
                        "net/neoforged/bus", "org/jetbrains/annotations", "org/joml/joml"):
            lib += sorted((libraries/subtree).glob("*/*.jar"), reverse=True)
        for jar in lib:
            if not jar.is_file(): raise FileNotFoundError(jar)
        args = ["-proc:none", "--release", "21", "-encoding", "UTF-8", "-cp",
                os.pathsep.join(map(str,lib)), "-d", str(classes),
                *map(str, sorted((HERE/"src").rglob("*.java"))),
                *map(str, sorted((HERE.parent/"gui/ww/android/gui").glob("*.java"))),
                *map(str, sorted((HERE.parent/"gui/mixin").glob("*.java")))]
        argv = tmp/"javac.args"
        argv.write_text("\n".join('"'+arg.replace("\\","/")+'"' for arg in args),encoding="utf-8")
        subprocess.run([str(javac),"@"+str(argv)],check=True)
        data = {p.relative_to(root).as_posix():p.read_bytes() for root in (HERE/"resources",classes)
                for p in root.rglob("*") if p.is_file()}
        output.parent.mkdir(exist_ok=True,parents=True)
        with zipfile.ZipFile(output, "w") as jar:
            for name, blob in sorted(data.items()):
                jar.writestr(zipfile.ZipInfo(name,(2026,12,7,0,0,0)),blob,compress_type=zipfile.ZIP_DEFLATED)
        print(hashlib.sha256(output.read_bytes()).hexdigest(),output)


if __name__=="__main__":
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("--jdk-bin",required=True,type=Path)
    p.add_argument("--libraries",required=True,type=Path)
    p.add_argument("--out",required=True,type=Path)
    a=p.parse_args()
    build(a.jdk_bin,a.libraries,a.out)
