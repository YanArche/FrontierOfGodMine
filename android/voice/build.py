"""Build the client-only Android PCM16 compatibility mod with the user's pinned SDKs."""
import argparse
import hashlib
import pathlib
import subprocess
import tempfile
import zipfile

HERE = pathlib.Path(__file__).resolve().parent


def read_files(root):
    return {f.relative_to(root).as_posix(): f.read_bytes() for f in root.rglob("*") if f.is_file()}


def build(jdk_bin, mixin, lwjgl_openal, output):
    with tempfile.TemporaryDirectory() as tmp:
        classes = pathlib.Path(tmp) / "classes"
        checks = pathlib.Path(tmp) / "checks"
        classes.mkdir()
        checks.mkdir()
        javac = str(jdk_bin / ("javac.exe" if (jdk_bin / "javac.exe").is_file() else "javac"))
        java = str(jdk_bin / ("java.exe" if (jdk_bin / "java.exe").is_file() else "java"))
        import os
        cp = os.pathsep.join(map(str, (mixin, lwjgl_openal)))
        flags = [javac, "-proc:none", "--release", "21", "-encoding", "UTF-8"]
        subprocess.run([*flags, "-cp", cp, "-d", str(classes),
                        *map(str, sorted((HERE / "src").rglob("*.java")))], check=True)
        subprocess.run([*flags, "-cp", str(classes), "-d", str(checks),
                        *map(str, sorted((HERE / "tests").rglob("*.java")))], check=True)
        subprocess.run([java, "-cp", os.pathsep.join(map(str, (classes, checks))),
                        "ww.android.voice.AndroidCaptureSamplesCheck"], check=True)
        output.parent.mkdir(parents=True, exist_ok=True)
        data = read_files(HERE / "resources") | read_files(classes)
        with zipfile.ZipFile(output, "w") as jar:
            for name, blob in sorted(data.items()):
                entry = zipfile.ZipInfo(name, (2026, 12, 7, 0, 0, 0))
                jar.writestr(entry, blob, compress_type=zipfile.ZIP_DEFLATED)
        print(hashlib.sha256(output.read_bytes()).hexdigest(), output)


if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--jdk-bin", required=True, type=pathlib.Path)
    p.add_argument("--mixin", required=True, type=pathlib.Path)
    p.add_argument("--lwjgl-openal", required=True, type=pathlib.Path)
    p.add_argument("--out", required=True, type=pathlib.Path)
    a = p.parse_args()
    build(a.jdk_bin, a.mixin, a.lwjgl_openal, a.out)
