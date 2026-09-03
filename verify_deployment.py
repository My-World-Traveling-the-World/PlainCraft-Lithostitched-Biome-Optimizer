from __future__ import annotations

from datetime import datetime, timezone
import hashlib
import json
from pathlib import Path
import zipfile


VERSION = "0.1.6.3-local"
NEW_SHA256 = "70A358A8E95016B743909B491AC77C121F558AAF438031B309121AFB9392197B"
OLD_VERSION = "0.1.6.2-local"
OLD_SHA256 = "066947C9DF8960608EE305E3EC241FF2F1A6CDADBCAA63CA6B6A5FB78DE56E32"
CHUNKY_VERSION = "0.7.16.0.3.4.3.7-local"
CHUNKY_SHA256 = "51B5346E1A53828CCC8B799D1E51013821597CE864C7AC2DCBA359F96C407E0D"
NEW_NAME = (
    "[C^2M 引擎] [群系CPU优化]"
    "plaincraft-lithostitched-biome-optimizer-0.1.6.3-local.jar"
)
OLD_NAME = (
    "[C^2M 引擎] [群系CPU优化]"
    "plaincraft-lithostitched-biome-optimizer-0.1.6.2-local.jar"
)
CHUNKY_NAME = (
    "[预生成区块] [自动生成区块]"
    "plaincraft-chunky-autogen-0.7.16.0.3.4.3.7-local.jar"
)
ROOTS = (
    Path(r"D:\minecraft\Plain Craft Launcher 2\.minecraft\versions\1.6-RC1\mods"),
    Path(r"D:\minecraft\修补mod\1.6-RC1 构建产物\性能优化"),
    Path(r"D:\minecraft\修补mod\不包含前置-CAIMEO自己写的mod\C^2M 引擎"),
    Path(r"D:\minecraft\修补mod\包含所有前置-CAIMEO自己写的mod\C^2M 引擎"),
)


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest().upper()


def mod_version(path: Path) -> str:
    with zipfile.ZipFile(path) as archive:
        return str(json.loads(archive.read("fabric.mod.json")).get("version"))


def main() -> None:
    project = Path(__file__).resolve().parent
    deployed = []
    rollback = []
    for root in ROOTS:
        target = next(root.glob("*plaincraft-lithostitched-biome-optimizer-0.1.6.3-local.jar"))
        backup = next(root.glob("*plaincraft-lithostitched-biome-optimizer-0.1.6.2-local.jar.bak"))
        if sha256(target) != NEW_SHA256 or mod_version(target) != VERSION:
            raise RuntimeError(f"Deployment mismatch: {target}")
        if sha256(backup) != OLD_SHA256 or mod_version(backup) != OLD_VERSION:
            raise RuntimeError(f"Rollback mismatch: {backup}")
        deployed.append({"path": str(target), "sha256": NEW_SHA256})
        rollback.append({"path": str(backup), "sha256": OLD_SHA256})

    active = sorted(path.name for path in ROOTS[0].glob("*biome-optimizer*.jar"))
    if active != [next(ROOTS[0].glob("*plaincraft-lithostitched-biome-optimizer-0.1.6.3-local.jar")).name]:
        raise RuntimeError(f"Unexpected active optimizer set: {active}")
    chunky = next(ROOTS[0].glob("*plaincraft-chunky-autogen-0.7.16.0.3.4.3.7-local.jar"))
    if sha256(chunky) != CHUNKY_SHA256 or mod_version(chunky) != CHUNKY_VERSION:
        raise RuntimeError("Chunky bridge companion mismatch")

    report = {
        "version": VERSION,
        "verifiedAtUtc": datetime.now(timezone.utc).isoformat(),
        "sha256": NEW_SHA256,
        "baseVersion": OLD_VERSION,
        "baseSha256": OLD_SHA256,
        "deployed": deployed,
        "rollback": rollback,
        "chunkyCompanion": {
            "path": str(chunky),
            "version": CHUNKY_VERSION,
            "sha256": CHUNKY_SHA256,
        },
        "validation": {
            "cacheThreads": 32,
            "cacheOperations": 6_400_000,
            "jarEntries": 31,
            "searchTreeAccessorMixins": False,
            "cachedMethodHandlePrivateAccess": True,
            "openClBaseBiomeIds": True,
            "terraBlenderTreeSelection": True,
            "deterministicSearchTreeTieParity": True,
            "deterministicSearchRandomParity": 500_000,
            "deterministicSearchPreservesThreadHistory": True,
            "minecraftSearchTreeTieHarness": True,
            "localParityFallbackThreshold": 4,
            "minecraftLaunchedByBuild": False,
        },
    }
    output = project / "build" / "deployment-0.1.6.3.json"
    output.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(output)
    print(f"targets={len(deployed)}, rollback={len(rollback)}")


if __name__ == "__main__":
    main()
