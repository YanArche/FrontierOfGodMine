"""Build the headless NeoForge economy bridge using the existing mapped libraries."""
import os
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path

root=Path(__file__).resolve().parents[1]
libs=Path(sys.argv[1])
neo=libs/"net/neoforged/neoforge/21.1.267"
mods=Path(sys.argv[2])
bridge=root/"bridge"
cp=[mods/"ftb-quests-neoforge-2101.1.39.jar",mods/"architectury-13.0.12-neoforge.jar",root/"lib/gson.jar",neo/"neoforge-21.1.267-client.jar",neo/"neoforge-21.1.267-universal.jar",*libs.glob("net/minecraft/client/**/*-srg.jar"),*libs.rglob("*.jar")]
with tempfile.TemporaryDirectory() as temporary:
    out=Path(temporary)
    sources=" ".join('"'+file.as_posix()+'"' for file in sorted(bridge.rglob("*.java")))
    args=out/"javac.args"
    args.write_text('-proc:none --release 21 -encoding UTF-8 -cp "'+os.pathsep.join(p.as_posix() for p in cp)
                    +'" -d "'+out.as_posix()+'" '+sources,encoding="utf-8")
    subprocess.run(["javac","@"+str(args)],check=True)
    with zipfile.ZipFile(root/"pack/vendor/frontier-economy-1.0.0.jar","w",zipfile.ZIP_DEFLATED) as jar:
        for file in sorted(out.rglob("*.class")):
            jar.write(file,file.relative_to(out))
        jar.write(bridge/"META-INF/neoforge.mods.toml","META-INF/neoforge.mods.toml")
