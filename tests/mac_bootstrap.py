"""Check the WoidWatch .app layout and exercise its entrypoint with synthetic JREs."""
import argparse
import io
import os
from pathlib import Path
import plistlib
import stat
import struct
import subprocess
import tarfile
import tempfile
import zipfile


def check_archive(path):
    with zipfile.ZipFile(path) as bundle:
        prefix = "WoidWatch Launcher.app/Contents/"
        metadata = plistlib.loads(bundle.read(prefix + "Info.plist"))
        entrypoint = bundle.getinfo(prefix + "MacOS/" + metadata["CFBundleExecutable"])
        assert entrypoint.create_system == 3 and stat.S_IXUSR & (entrypoint.external_attr >> 16)
        assert bundle.read(entrypoint).startswith(b"#!/bin/bash\n")
        resources = prefix + "Resources/"
        for name in ("frontier.jar", "gson.jar", "loader.jar", "index.json", "payload.zip"):
            assert bundle.getinfo(resources + name).file_size > 0
        for key, cpu in (("aarch64", 0x100000C), ("x64", 0x1000007)):
            runtime = io.BytesIO(bundle.read(resources + f"runtime-{key}.tar.gz"))
            with tarfile.open(fileobj=runtime) as tar:
                java = next(m for m in tar.getmembers() if m.name.endswith("/Contents/Home/bin/java"))
                assert java.isfile() and java.mode & stat.S_IXUSR
                assert not java.name.startswith("/") and len(java.name.split("/")) == 5
                magic, cpu_type = struct.unpack("<II", tar.extractfile(java).read(8))
                assert (magic, cpu_type) == (0xFEEDFACF, cpu)
    print("PASS .app metadata, resources, launcher permissions and both Mach-O architectures")


def check_entrypoint(entrypoint):
    subprocess.run(["bash", "-n", entrypoint], check=True)
    with tempfile.TemporaryDirectory(prefix="ww mac ") as folder:
        root = Path(folder)
        contents = root / "WoidWatch Launcher.app/Contents"
        bootstrap = contents / "MacOS/Frontier"
        bootstrap.parent.mkdir(parents=True)
        bootstrap.write_bytes(entrypoint.read_bytes())
        resources = contents / "Resources"
        resources.mkdir()
        shim = root / "bin"
        shim.mkdir()
        uname = shim / "uname"
        uname.write_text("#!/bin/sh\nprintf '%s\\n' \"$TEST_ARCH\"\n", encoding="ascii")
        uname.chmod(0o755)
        for arch, key in (("arm64", "aarch64"), ("x86_64", "x64")):
            with tarfile.open(resources / f"runtime-{key}.tar.gz", "w:gz") as runtime:
                executable = f"#!/bin/sh\nprintf '%s\\n' '{key}' \"$@\"\n".encode("ascii")
                member = tarfile.TarInfo("jdk/Contents/Home/bin/java")
                member.size = len(executable)
                member.mode = 0o755
                runtime.addfile(member, io.BytesIO(executable))
            home = root / f"home {arch}"
            parent = home / "Library/Application Support/Frontier of God"
            runtime = parent / f"runtime21-{key}-13-1"
            env = os.environ | {"PATH": str(shim) + os.pathsep + os.environ["PATH"],
                                "HOME": str(home), "TEST_ARCH": arch}
            def launch():
                run = subprocess.run(["bash", bootstrap], env=env, check=True,
                                     text=True, capture_output=True, timeout=15)
                assert run.stdout.splitlines() == [
                    key, f"-Dfrontier.resources={resources}", "-cp",
                    f"{resources}/frontier.jar:{resources}/gson.jar", "Frontier",
                ]
            launch()
            java = runtime / "Contents/Home/bin/java"
            assert java.is_file()
            archive = resources / f"runtime-{key}.tar.gz"
            saved_archive = archive.read_bytes()
            archive.unlink()
            launch()
            archive.write_bytes(saved_archive)
            java.unlink()
            launch()
            assert java.is_file()
            java.unlink()
            lock = parent / f"{runtime.name}.installing"
            lock.mkdir()
            launch()
            assert not java.exists()
            assert {p.name for p in parent.iterdir()} == {runtime.name, lock.name}
            lock.rmdir()
            launch()
            assert java.is_file()
    print("PASS ARM64 and Intel entrypoint: clean install, cache reuse, repair and lock contention")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    group = parser.add_mutually_exclusive_group(required=True)
    group.add_argument("--archive", type=Path)
    group.add_argument("--entrypoint", type=Path)
    args = parser.parse_args()
    if args.archive:
        check_archive(args.archive)
    else:
        check_entrypoint(args.entrypoint)
