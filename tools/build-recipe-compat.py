"""Build the required server-data pack mod against the installed NeoForge mappings."""
import argparse
import os
import subprocess
import tempfile
import zipfile
from pathlib import Path

parser = argparse.ArgumentParser()
parser.add_argument("libraries", type=Path)
libraries = parser.parse_args().libraries
root = Path(__file__).resolve().parents[1]
source = root / "recipe-compat"
neo = libraries / "net/neoforged/neoforge/21.1.267"
classpath = [neo / "neoforge-21.1.267-client.jar", neo / "neoforge-21.1.267-universal.jar"]
classpath.extend(libraries.glob("net/neoforged/bus/**/*.jar"))
classpath.extend(libraries.glob("net/neoforged/fancymodloader/**/*.jar"))
classpath.extend(libraries.glob("com/mojang/brigadier/**/*.jar"))
classpath.extend(libraries.glob("net/minecraft/client/1.21.1*/**/*-srg.jar"))
classpath.extend(libraries.glob("net/neoforged/mergetool/**/*-api.jar"))

with tempfile.TemporaryDirectory() as output:
    subprocess.run(["javac", "-proc:none", "--release", "21", "-encoding", "UTF-8",
                    "-cp", os.pathsep.join(map(str, classpath)), "-d", output,
                    str(source / "RecipeCompatibility.java")], check=True)
    artifact = root / "pack/vendor/frontier-recipe-compat-1.0.0.jar"
    with zipfile.ZipFile(artifact, "w", zipfile.ZIP_DEFLATED) as jar:
        for directory in (Path(output), source / "resources"):
            for file in sorted(directory.rglob("*")):
                if file.is_file():
                    jar.writestr(file.relative_to(directory).as_posix(), file.read_bytes())
