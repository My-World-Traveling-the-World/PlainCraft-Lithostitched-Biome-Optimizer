from __future__ import annotations

import argparse
import hashlib
from pathlib import Path
import shutil


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest().upper()


def install(source: Path, target: Path) -> None:
    target.parent.mkdir(parents=True, exist_ok=True)
    if target.exists():
        if sha256(target) == sha256(source):
            return
        backup = target.with_suffix(target.suffix + ".bak")
        if backup.exists():
            backup.unlink()
        target.replace(backup)
    shutil.copy2(source, target)
    if sha256(target) != sha256(source):
        raise RuntimeError(f"Hash mismatch after copy: {target}")


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--source", required=True, type=Path)
    parser.add_argument("--target", action="append", required=True, type=Path)
    parser.add_argument("--rename-source", type=Path)
    parser.add_argument("--retire", action="append", default=[], type=Path)
    parser.add_argument("--prerequisite", action="append", default=[], nargs=2, metavar=("SOURCE", "TARGET"))
    arguments = parser.parse_args()

    source = arguments.source.resolve()
    if arguments.rename_source is not None:
        renamed = arguments.rename_source.resolve()
        renamed.parent.mkdir(parents=True, exist_ok=True)
        if source != renamed:
            if renamed.exists():
                renamed.unlink()
            source.replace(renamed)
        source = renamed
    if not source.is_file():
        raise FileNotFoundError(source)

    for retired in arguments.retire:
        retired_path = retired.resolve()
        if not retired_path.exists():
            continue
        backup = retired_path.with_suffix(retired_path.suffix + ".bak")
        if backup.exists():
            backup.unlink()
        retired_path.replace(backup)

    installed = [source]
    for target in arguments.target:
        resolved = target.resolve()
        install(source, resolved)
        installed.append(resolved)
    for prerequisite_source, prerequisite_target in arguments.prerequisite:
        prerequisite_source_path = Path(prerequisite_source).resolve()
        prerequisite_target_path = Path(prerequisite_target).resolve()
        install(prerequisite_source_path, prerequisite_target_path)
        installed.append(prerequisite_target_path)

    for path in installed:
        print(f"{sha256(path)}  {path}")


if __name__ == "__main__":
    main()
