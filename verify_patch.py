from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path
import zipfile

# 版本号的唯一来源是 build_patch.py 的 VERSION，避免两处各写一遍漂移
from build_patch import VERSION as EXPECTED_VERSION


REQUIRED_ENTRIES = {
    "fabric.mod.json",
    "plaincraft-lithostitched-biome-optimizer.mixins.json",
    "local/plaincraftbiomeoptimizer/PlainCraftBiomeOptimizer.class",
    "local/plaincraftbiomeoptimizer/DiagnosticLog.class",
    "local/plaincraftbiomeoptimizer/CompiledSource.class",
    "local/plaincraftbiomeoptimizer/CompiledParameters.class",
    "local/plaincraftbiomeoptimizer/BiomeCompatibility.class",
    "local/plaincraftbiomeoptimizer/BiomeSourceTopology.class",
    "local/plaincraftbiomeoptimizer/MultiNoiseBaseResolver.class",
    "local/plaincraftbiomeoptimizer/BiomeResultCache.class",
    "local/plaincraftbiomeoptimizer/BiomeResultCache$SamplerKeys.class",
    "local/plaincraftbiomeoptimizer/BiomeResultCache$Table.class",
    "local/plaincraftbiomeoptimizer/OpenCLBiomeResolver.class",
    "local/plaincraftbiomeoptimizer/compat/SanctuaryCompatibility.class",
    "local/plaincraftbiomeoptimizer/mixin/InjectorBiomeSourceMixin.class",
    "local/plaincraftbiomeoptimizer/mixin/MultiNoiseSamplerMixin.class",
    "net/minecraft/PlainCraftDeterministicSearchTree.class",
}


def sha256(path: Path) -> str:
    digest = hashlib.sha256(path.read_bytes()).hexdigest()
    return digest.upper()


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("jar", type=Path)
    arguments = parser.parse_args()
    jar = arguments.jar.resolve()
    with zipfile.ZipFile(jar) as archive:
        names = set(archive.namelist())
        missing = sorted(REQUIRED_ENTRIES - names)
        if missing:
            raise RuntimeError("Missing JAR entries: " + ", ".join(missing))
        mod_json = json.loads(archive.read("fabric.mod.json"))
        mixins = json.loads(archive.read("plaincraft-lithostitched-biome-optimizer.mixins.json"))
        if mod_json.get("id") != "plaincraft-lithostitched-biome-optimizer":
            raise RuntimeError("Unexpected mod id")
        expected_mixins = {
            "InjectorBiomeSourceMixin",
            "MultiNoiseSamplerMixin",
            "ParameterMapAccessor",
        }
        if set(mixins.get("mixins", [])) != expected_mixins:
            raise RuntimeError("Unexpected mixin list")
        if mod_json.get("version") != EXPECTED_VERSION:
            raise RuntimeError(
                "Unexpected optimizer version: got "
                + str(mod_json.get("version"))
                + ", expected "
                + EXPECTED_VERSION)
        removed = {
            "local/plaincraftbiomeoptimizer/mixin/ChunkGenerationStepMixin.class",
            "local/plaincraftbiomeoptimizer/mixin/ChunkStorageSaveMixin.class",
            "local/plaincraftbiomeoptimizer/mixin/ChunkyBenchmarkMixin.class",
            "local/plaincraftbiomeoptimizer/mixin/C2MEWorldgenQueueMixin.class",
            "local/plaincraftbiomeoptimizer/mixin/PipelineTelemetryBridgeMixin.class",
            "local/plaincraftbiomeoptimizer/mixin/MultiNoiseBiomeSourceMixin.class",
            "local/plaincraftbiomeoptimizer/mixin/SearchTreeAccessor.class",
            "local/plaincraftbiomeoptimizer/mixin/SearchTreeLeafAccessor.class",
        }
        present_removed = sorted(removed & names)
        if present_removed:
            raise RuntimeError("Removed cross-mod mixins remain in JAR: " + ", ".join(present_removed))
        injector_mixin = archive.read(
            "local/plaincraftbiomeoptimizer/mixin/InjectorBiomeSourceMixin.class"
        )
        for marker in (
            b"recordNestedPointReuse",
            b"recordPointComputation",
            b"BiomePointBridge",
            b"BiomeResultCache",
            b"plaincraft$resolveBaseBiome",
            b"plaincraft$completeCache",
            b"plaincraft$resultCacheEnabled",
            b"recordDirectFault",
            b"MultiNoiseBaseResolver",
            b"plaincraft$resolveOpenCLBiome",
            b"plaincraft$resolveOpenCLBiomeFromBase",
            b"plaincraft$openCLBaseTreeIndex",
            b"plaincraft$openCLBaseIdEnabled",
            b"recordOpenCLPointReuse",
            b"recordOpenCLParity",
            b"recordOpenCLBaseParity",
            b"plaincraft$canonicalOpenCLBaseBiome",
            b"OpenCL base mismatch details",
            b"method_38109",
        ):
            if marker not in injector_mixin:
                raise RuntimeError(f"Injector Mixin is missing bytecode marker: {marker!r}")
        sampler_mixin = archive.read(
            "local/plaincraftbiomeoptimizer/mixin/MultiNoiseSamplerMixin.class"
        )
        for marker in (
            b"recordSamplerPointReuse",
            b"recordExpiredBridge",
            b"recordSamplerMismatch",
            b"recordCoordinateMismatch",
        ):
            if marker not in sampler_mixin:
                raise RuntimeError(f"Sampler Mixin is missing bytecode marker: {marker!r}")
        compiled_parameters = archive.read(
            "local/plaincraftbiomeoptimizer/CompiledParameters.class"
        )
        if b"compareEvaluationCost" not in compiled_parameters:
            raise RuntimeError("Compiled parameters do not enforce cheap-first evaluation")
        for marker in (b"minimumClimateUnits", b"lowerClimateUnit", b"upperClimateUnit"):
            if marker not in compiled_parameters:
                raise RuntimeError(f"Compiled parameters are missing integer climate marker: {marker!r}")
        compatibility = archive.read(
            "local/plaincraftbiomeoptimizer/BiomeCompatibility.class"
        )
        for marker in (b"COLUMN_CACHE", b"Sanctuary column cache", b"resolverCalls"):
            if marker not in compatibility:
                raise RuntimeError(f"Biome compatibility cache is missing marker: {marker!r}")
        compiled_source = archive.read(
            "local/plaincraftbiomeoptimizer/CompiledSource.class"
        )
        for marker in (b"ruleCache", b"Rule-array thread cache", b"RULE_CACHE_HITS"):
            if marker not in compiled_source:
                raise RuntimeError(f"Compiled source cache is missing marker: {marker!r}")
        base_resolver = archive.read(
            "local/plaincraftbiomeoptimizer/MultiNoiseBaseResolver.class"
        )
        for marker in (
                b"isInitialized",
                b"resolveCanonical",
                b"PlainCraftDeterministicSearchTree",
                b"DEFERRED_PLACEHOLDER"):
            if marker not in base_resolver:
                raise RuntimeError(f"Direct base resolver is missing marker: {marker!r}")
        deterministic_tree = archive.read(
            "net/minecraft/PlainCraftDeterministicSearchTree.class"
        )
        for marker in (
                b"field_34487",
                b"field_34489",
                b"method_38158",
                b"method_38159",
                b"java/lang/invoke/MethodHandles",
                b"java/lang/invoke/MethodHandle"):
            if marker not in deterministic_tree:
                raise RuntimeError(f"Deterministic SearchTree helper is missing marker: {marker!r}")
        result_cache = archive.read(
            "local/plaincraftbiomeoptimizer/BiomeResultCache.class"
        )
        for marker in (b"java/lang/ThreadLocal", b"advanceEpoch"):
            if marker not in result_cache:
                raise RuntimeError(f"Result cache is missing marker: {marker!r}")
        telemetry = archive.read(
            "local/plaincraftbiomeoptimizer/BiomeOptimizerTelemetry.class"
        )
        for marker in (
                b"cacheParity",
                b"computedCalls",
                b"directFaults",
                b"openCLParity",
                b"openCLFaults",
                b"openCLBaseParity",
                b"openCLBaseDisabled"):
            if marker not in telemetry:
                raise RuntimeError(f"Telemetry is missing marker: {marker!r}")
        forbidden = [
            name
            for name in names
            if name.startswith("dev/worldgen/lithostitched/") or name.startswith("terrablender/")
        ]
        if forbidden:
            raise RuntimeError("Patch unexpectedly contains third-party classes")
    print(jar)
    print("entries=" + str(len(names)))
    print("SHA-256=" + sha256(jar))


if __name__ == "__main__":
    main()
