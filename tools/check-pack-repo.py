"""Check the exact Git blobs delivered by the pack updater."""
import argparse
import hashlib
import json
import subprocess
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


def blob(ref, name):
    return subprocess.check_output(["git", "show", f"{ref}:{name}"], cwd=ROOT)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("ref", nargs="?", default="HEAD")
    args = parser.parse_args()
    manifest = json.loads(blob(args.ref, "pack/index.json"))
    entries = {item["repo"]: item["sha256"] for item in manifest["files"].values() if "repo" in item}
    entries["pack/overrides.zip"] = manifest["overrides"]
    failures = []
    for path, expected in entries.items():
        actual = hashlib.sha256(blob(args.ref, path)).hexdigest()
        if actual != expected:
            failures.append(f"{path}: expected {expected}, got {actual}")
    if failures:
        raise SystemExit("\n".join(failures))
    print(f"PASS: {len(entries)} published pack files match {args.ref}")
