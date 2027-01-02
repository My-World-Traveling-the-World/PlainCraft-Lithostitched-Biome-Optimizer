from __future__ import annotations

import argparse
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import zipfile


VERSION = "0.1.6.5-local"
BASE_VERSION = "0.1.6.4-local"
BASE_SHA256 = "9C17FB4F2980EB72AF86F0B0C16E974D95A663E5A1750ADE93A368CA857C58C8"
MOD_ID = "plaincraft-lithostitched-biome-optimizer"
TARGET_SOURCES = (
    "net/minecraft/PlainCraftDeterministicSearchTree.java",
    "local/plaincraftbiomeoptimizer/BiomeOptimizerTelemetry.java",
    "local/plaincraftbiomeoptimizer/BiomeCompatibility.java",
    "local/plaincraftbiomeoptimizer/CompiledParameters.java",
    "local/plaincraftbiomeoptimizer/CompiledSource.java",
    "local/plaincraftbiomeoptimizer/BiomeResultCache.java",
    "local/plaincraftbiomeoptimizer/BiomeSourceTopology.java",
    "local/plaincraftbiomeoptimizer/MixinSelfAudit.java",
    "local/plaincraftbiomeoptimizer/MultiNoiseBaseResolver.java",
    "local/plaincraftbiomeoptimizer/OpenCLBiomeResolver.java",
    "local/plaincraftbiomeoptimizer/SamplingScratch.java",
    "local/plaincraftbiomeoptimizer/mixin/InjectorBiomeSourceMixin.java",
)
EXPECTED_CLASSES = {
    "net/minecraft/PlainCraftDeterministicSearchTree.class",
    "local/plaincraftbiomeoptimizer/BiomeOptimizerTelemetry.class",
    "local/plaincraftbiomeoptimizer/BiomeOptimizerTelemetry$LocalStats.class",
    "local/plaincraftbiomeoptimizer/BiomeOptimizerTelemetry$Snapshot.class",
    "local/plaincraftbiomeoptimizer/BiomeCompatibility.class",
    "local/plaincraftbiomeoptimizer/BiomeCompatibility$Resolver.class",
    "local/plaincraftbiomeoptimizer/BiomeCompatibility$ColumnCache.class",
    "local/plaincraftbiomeoptimizer/CompiledParameters.class",
    "local/plaincraftbiomeoptimizer/CompiledSource.class",
    "local/plaincraftbiomeoptimizer/CompiledSource$ForceRule.class",
    "local/plaincraftbiomeoptimizer/CompiledSource$AlternateRule.class",
    "local/plaincraftbiomeoptimizer/CompiledSource$PartialRule.class",
    "local/plaincraftbiomeoptimizer/CompiledSource$FullRule.class",
    "local/plaincraftbiomeoptimizer/CompiledSource$RuleCache.class",
    "local/plaincraftbiomeoptimizer/BiomeResultCache.class",
    "local/plaincraftbiomeoptimizer/BiomeResultCache$SamplerKeys.class",
    "local/plaincraftbiomeoptimizer/BiomeResultCache$Table.class",
    "local/plaincraftbiomeoptimizer/BiomeSourceTopology.class",
    "local/plaincraftbiomeoptimizer/MixinSelfAudit.class",
    "local/plaincraftbiomeoptimizer/MultiNoiseBaseResolver.class",
    "local/plaincraftbiomeoptimizer/OpenCLBiomeResolver.class",
    "local/plaincraftbiomeoptimizer/SamplingScratch.class",
    "local/plaincraftbiomeoptimizer/mixin/InjectorBiomeSourceMixin.class",
}


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest().upper()


def compile_sources(
        project: Path,
        base_jar: Path,
        classpath: list[Path],
        classes_dir: Path,
        javac: Path) -> None:
    source_root = project / "src" / "main" / "java"
    sources = [source_root / relative for relative in TARGET_SOURCES]
    missing = [path for path in [base_jar, *classpath, *sources] if not path.is_file()]
    if missing:
        raise FileNotFoundError("Missing build inputs: " + ", ".join(map(str, missing)))
    classes_dir.mkdir(parents=True, exist_ok=True)
    empty_source_path = classes_dir.parent / "empty-source"
    empty_source_path.mkdir(parents=True, exist_ok=True)
    command = [
        str(javac),
        "--release",
        "21",
        "-encoding",
        "UTF-8",
        "-proc:none",
        "-classpath",
        os.pathsep.join(str(path) for path in [base_jar, *classpath]),
        "-sourcepath",
        str(empty_source_path),
        "-implicit:none",
        "-d",
        str(classes_dir),
        *(str(source) for source in sources),
    ]
    subprocess.run(command, check=True)


def build_jar(project: Path, base_jar: Path, classes_dir: Path, output: Path) -> None:
    replacements = {
        path.relative_to(classes_dir).as_posix(): path
        for path in classes_dir.rglob("*.class")
    }
    if set(replacements) != EXPECTED_CLASSES:
        raise RuntimeError(
            f"Unexpected replacement classes: expected={sorted(EXPECTED_CLASSES)}, "
            f"actual={sorted(replacements)}"
        )

    resources = project / "src" / "main" / "resources"
    resource_files = {
        path.relative_to(resources).as_posix(): path
        for path in resources.rglob("*")
        if path.is_file()
    }
    mod_json = json.loads((resources / "fabric.mod.json").read_text(encoding="utf-8"))
    if mod_json.get("id") != MOD_ID or mod_json.get("version") != VERSION:
        raise RuntimeError("fabric.mod.json id/version does not match build constants")

    with zipfile.ZipFile(base_jar) as source:
        base_mod_json = json.loads(source.read("fabric.mod.json"))
        if base_mod_json.get("id") != MOD_ID or base_mod_json.get("version") != BASE_VERSION:
            raise RuntimeError("Unexpected base JAR id/version")
        output.parent.mkdir(parents=True, exist_ok=True)
        with tempfile.NamedTemporaryFile(delete=False, dir=output.parent, suffix=".jar") as temporary:
            temporary_path = Path(temporary.name)
        try:
            with zipfile.ZipFile(
                    temporary_path,
                    "w",
                    compression=zipfile.ZIP_DEFLATED,
                    compresslevel=9) as target:
                skipped = set(replacements) | set(resource_files)
                for entry in source.infolist():
                    if entry.filename not in skipped:
                        target.writestr(entry, source.read(entry.filename))
                for name, path in sorted(resource_files.items()):
                    target.write(path, name)
                for name, path in sorted(replacements.items()):
                    target.write(path, name)
            os.replace(temporary_path, output)
        finally:
            temporary_path.unlink(missing_ok=True)


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--base", required=True, type=Path)
    parser.add_argument("--minecraft", required=True, type=Path)
    parser.add_argument("--mixin", required=True, type=Path)
    parser.add_argument("--lithostitched", required=True, type=Path)
    parser.add_argument("--terrablender", required=True, type=Path)
    parser.add_argument("--fabric-loader", required=True, type=Path)
    parser.add_argument("--dependency", action="append", default=[], type=Path)
    parser.add_argument("--output", required=True, type=Path)
    parser.add_argument(
        "--javac",
        type=Path,
        default=Path(r"C:\Program Files\Java\jdk-25.0.3\bin\javac.exe"),
    )
    arguments = parser.parse_args()
    project = Path(__file__).resolve().parent
    base_jar = arguments.base.resolve()
    if sha256(base_jar) != BASE_SHA256:
        raise RuntimeError("Base JAR SHA-256 mismatch")
    build = project / "build"
    classes = build / "classes"
    if classes.exists():
        shutil.rmtree(classes)
    classpath = [
        arguments.minecraft.resolve(),
        arguments.mixin.resolve(),
        arguments.lithostitched.resolve(),
        arguments.terrablender.resolve(),
        arguments.fabric_loader.resolve(),
        *(path.resolve() for path in arguments.dependency),
    ]
    compile_sources(
        project,
        base_jar,
        classpath,
        classes,
        arguments.javac.resolve(),
    )
    output = arguments.output.resolve()
    build_jar(project, base_jar, classes, output)
    print(output)
    print("SHA-256=" + sha256(output))


if __name__ == "__main__":
    main()
