from __future__ import annotations

from pathlib import Path
import json
import math
import os
import random
import shutil
import subprocess
import tempfile


JAVA_HOME = os.environ.get("JAVA_HOME")
JAVAC = Path(JAVA_HOME) / "bin" / "javac.exe" if JAVA_HOME else "javac"
JAVA = Path(JAVA_HOME) / "bin" / "java.exe" if JAVA_HOME else "java"


HARNESS = r"""
package local.plaincraftbiomeoptimizer;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;

public final class BiomeResultCacheHarness {
    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void main(String[] arguments) throws Exception {
        Object source = new Object();
        Object otherSource = new Object();
        Object sampler = new Object();
        Object otherSampler = new Object();
        Object value = new Object();

        BiomeResultCache.put(source, sampler, 1L, 10, 20, 30, value);
        require(BiomeResultCache.get(source, sampler, 1L, 10, 20, 30) == value, "basic hit");
        require(BiomeResultCache.get(otherSource, sampler, 1L, 10, 20, 30) == null, "source identity");
        require(BiomeResultCache.get(source, otherSampler, 1L, 10, 20, 30) == null, "sampler identity");
        require(BiomeResultCache.get(source, sampler, 2L, 10, 20, 30) == null, "generation");
        require(BiomeResultCache.get(source, sampler, 1L, 11, 20, 30) == null, "coordinate");
        long oldEpoch = BiomeResultCache.currentEpoch();
        BiomeResultCache.advanceEpoch();
        require(BiomeResultCache.get(source, sampler, 1L, 10, 20, 30) == null, "epoch invalidation");
        BiomeResultCache.putIfCurrent(source, sampler, 1L, 10, 20, 30, value, oldEpoch);
        require(BiomeResultCache.get(source, sampler, 1L, 10, 20, 30) == null, "late result after unload");
        Object next = new Object();
        BiomeResultCache.putIfCurrent(source, sampler, 1L, 10, 20, 30, next, BiomeResultCache.currentEpoch());
        BiomeResultCache.putIfCurrent(source, sampler, 1L, 10, 20, 30, value, oldEpoch);
        require(BiomeResultCache.get(source, sampler, 1L, 10, 20, 30) == next, "new world wins");

        int threadCount = 32;
        int iterations = 200_000;
        CountDownLatch ready = new CountDownLatch(threadCount);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threadCount);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        for (int threadIndex = 0; threadIndex < threadCount; threadIndex++) {
            final int worker = threadIndex;
            Thread thread = new Thread(() -> {
                Object workerSource = new Object();
                Object workerSampler = new Object();
                Object workerValue = new Object();
                try {
                    ready.countDown();
                    start.await();
                    for (int iteration = 0; iteration < iterations; iteration++) {
                        int x = iteration * 31 + worker;
                        int y = (iteration >>> 3) - worker;
                        int z = iteration * -17;
                        long generation = 3L + (iteration >>> 14);
                        BiomeResultCache.put(
                                workerSource, workerSampler, generation, x, y, z, workerValue);
                        require(
                                BiomeResultCache.get(
                                        workerSource, workerSampler, generation, x, y, z) == workerValue,
                                "concurrent exact hit");
                        require(
                                BiomeResultCache.get(
                                        workerSource, workerSampler, generation, x + 1, y, z) == null,
                                "concurrent false hit");
                    }
                } catch (Throwable throwable) {
                    failure.compareAndSet(null, throwable);
                } finally {
                    done.countDown();
                }
            }, "cache-test-" + threadIndex);
            thread.start();
        }
        ready.await();
        start.countDown();
        done.await();
        if (failure.get() != null) {
            throw new AssertionError("concurrent cache test failed", failure.get());
        }
        System.out.println("threads=" + threadCount + ", operations=" + (long) threadCount * iterations);
    }
}
"""


def verify_column_cache(project: Path) -> None:
    # 仅模拟城市接口与加载环境，走实际的绑定、列缓存和布局失效入口。
    stubs = {
        "class_1959": "package net.minecraft; public class class_1959 {}",
        "class_6544": "package net.minecraft; public class class_6544 { public static class class_6552 {} }",
        "class_6880": "package net.minecraft; public class class_6880<T> {}",
        "FabricLoader": """
package net.fabricmc.loader.api;
public class FabricLoader {
    private static final FabricLoader INSTANCE = new FabricLoader();
    private final java.util.Map<String, Object> share = new java.util.HashMap<>();
    public static FabricLoader getInstance() { return INSTANCE; }
    public boolean isModLoaded(String id) { return id.equals("ac_nailong_1"); }
    public java.util.Map<String, Object> getObjectShare() { return share; }
}
""",
        "SanctuaryRuntime": """
package local.plaincraft.acnailong1;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import local.plaincraftbiomeoptimizer.BiomeCompatibility;
import local.plaincraftbiomeoptimizer.BiomeResultCache;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.class_1959;
import net.minecraft.class_6544.class_6552;
import net.minecraft.class_6880;

public class SanctuaryRuntime {
    private static final class_6552 WORLD = new class_6552();
    private static class_6880<class_1959> edge = new class_6880<>();
    private static int calls;

    public static class_6880<class_1959> biomeAt(class_6552 sampler, int x, int z) {
        calls++;
        return sampler == WORLD && x <= -1024 && z <= 0 ? edge : null;
    }

    private static List<WeakReference<class_6552>> finishedChunks() {
        List<WeakReference<class_6552>> finished = new ArrayList<>();
        for (int i = 0; i < 256; i++) {
            class_6552 sampler = new class_6552();
            finished.add(new WeakReference<>(sampler));
            BiomeCompatibility.sanctuaryBiome(sampler, i * 4, 0);
            BiomeResultCache.put(WORLD, sampler, 1L, i, 0, 0, edge);
            assert BiomeResultCache.get(WORLD, sampler, 1L, i, 0, 0) == edge;
        }
        return finished;
    }

    public static void main(String[] args) {
        for (int layer = 0; layer < 4; layer++) {
            for (int x = -1088; x < -960; x += 4) {
                for (int z = -64; z < 64; z += 4) {
                    var expected = x <= -1024 && z <= 0 ? edge : null;
                    assert BiomeCompatibility.sanctuaryBiome(WORLD, x, z) == expected;
                }
            }
        }
        assert calls == 32 * 32 : "repeated lookups for nearby columns: " + calls;
        System.out.println("sanctuaryColumns=1024, requests=4096, resolverCalls=" + calls);
        assert BiomeCompatibility.sanctuaryBiome(WORLD, -1023, 0) == null;
        assert BiomeCompatibility.sanctuaryBiome(WORLD, -1024, 0) == edge;
        assert BiomeCompatibility.sanctuaryBiome(new class_6552(), -1024, 0) == null;
        edge = new class_6880<>();
        Runnable invalidate = (Runnable) FabricLoader.getInstance().getObjectShare().get(
                "plaincraft-lithostitched-biome-optimizer:invalidate_layout_v1");
        invalidate.run();
        assert BiomeCompatibility.sanctuaryBiome(WORLD, -1024, 0) == edge;

        var finished = finishedChunks();
        BiomeCompatibility.sanctuaryBiome(WORLD, -1024, 0);
        BiomeResultCache.put(WORLD, WORLD, 1L, -256, 0, 0, edge);
        int beforeGc = calls;
        System.gc();
        long retained = finished.stream().filter(key -> key.get() != null).count();
        assert retained == 0 : "finished samplers still retained by worker: " + retained;
        assert BiomeCompatibility.sanctuaryBiome(WORLD, -1024, 0) == edge;
        assert calls == beforeGc : "live sampler missed the column cache";
        assert BiomeResultCache.get(WORLD, WORLD, 1L, -256, 0, 0) == edge;
        System.out.println("finishedSamplers=" + finished.size() + ", retained=" + retained);
    }
}
""",
    }
    main = project / "src/main/java/local/plaincraftbiomeoptimizer"
    with tempfile.TemporaryDirectory() as tmp:
        work = Path(tmp)
        for name, source in stubs.items():
            (work / (name + ".java")).write_text(source, encoding="utf-8")
        subprocess.run([
            JAVAC, "--release", "21", "-encoding", "UTF-8", "-d", work,
            main / "BiomeCompatibility.java", main / "BiomeResultCache.java", main / "DiagnosticLog.java",
            *work.glob("*.java"),
        ], check=True)
        subprocess.run([
            JAVA, "-ea", "-XX:+UseSerialGC", "-XX:-DisableExplicitGC",
            "-cp", work, "local.plaincraft.acnailong1.SanctuaryRuntime",
        ], check=True)


def verify_search_tree_tie_model(project: Path) -> None:
    children = (("first", 0), ("second", 0))

    def resolve(previous: str | None) -> str:
        best_name = previous
        best_distance = 0 if previous is not None else 2**63 - 1
        for name, distance in children:
            if distance < best_distance:
                best_name = name
                best_distance = distance
        if best_name is None:
            raise AssertionError("search produced no result")
        return best_name

    if resolve("second") != "second":
        raise AssertionError("history-dependent Java tie model was not reproduced")
    if resolve(None) != "first":
        raise AssertionError("canonical root-first tie model does not match GPU traversal")

    resolver = (
        project
        / "src"
        / "main"
        / "java"
        / "local"
        / "plaincraftbiomeoptimizer"
        / "MultiNoiseBaseResolver.java"
    ).read_text(encoding="utf-8")
    helper = (
        project
        / "src"
        / "main"
        / "java"
        / "net"
        / "minecraft"
        / "PlainCraftDeterministicSearchTree.java"
    ).read_text(encoding="utf-8")
    for marker in (
        "resolveCanonical",
        "PlainCraftDeterministicSearchTree.resolve",
        "getUniqueness",
        "DEFERRED_PLACEHOLDER",
    ):
        if marker not in resolver:
            raise AssertionError(f"canonical search marker missing: {marker}")
    for marker in (
        "MethodHandles.privateLookupIn",
        "field_34487",
        "field_34489",
        "method_38158",
        "null",
        "method_38159",
    ):
        if marker not in helper:
            raise AssertionError(f"deterministic helper marker missing: {marker}")
    print("searchTreeTieModel=history-dependent/canonical-root-first")


def verify_minecraft_search_tree_tie(project: Path) -> None:
    build = project / "build" / "search-tree-tie-test"
    if build.exists():
        shutil.rmtree(build)
    classes = build / "classes"
    classes.mkdir(parents=True)
    # 版本目录会随整合包改名而变，这里按「remappedJars 里真有 client-intermediary.jar 的那个实例」
    # 自动定位，不再硬编码 1.6-RC1（那个目录早已不存在，会让整条测试卡在 FileNotFoundError）。
    versions_root = Path(r"D:\minecraft\Plain Craft Launcher 2\.minecraft\versions")
    game = None
    intermediary = None
    for candidate in sorted(versions_root.iterdir()):
        if not candidate.is_dir():
            continue
        remapped = candidate / ".fabric" / "remappedJars"
        if not remapped.is_dir():
            continue
        for jar in sorted(remapped.glob("minecraft-1.21.1-*")):
            probe = jar / "client-intermediary.jar"
            if probe.is_file():
                game = candidate
                intermediary = probe
                break
        if game is not None:
            break
    if game is None:
        raise FileNotFoundError(
            "No instance with .fabric/remappedJars/minecraft-1.21.1-*/client-intermediary.jar under "
            + str(versions_root))
    libraries = Path(r"D:\minecraft\Plain Craft Launcher 2\.minecraft\libraries")
    metadata = json.loads((game / (game.name + ".json")).read_text(encoding="utf-8"))
    classpath = [intermediary]
    for library in metadata.get("libraries", []):
        relative = library.get("downloads", {}).get("artifact", {}).get("path")
        if relative:
            classpath.append(libraries / relative)
    if not classpath[0].is_file():
        raise FileNotFoundError("Missing Minecraft intermediary JAR: " + str(classpath[0]))
    classpath = [path for path in classpath if path.is_file()]
    sources = [
        project / "src" / "main" / "java" / "net" / "minecraft" / "PlainCraftDeterministicSearchTree.java",
        project / "src" / "test" / "java" / "net" / "minecraft" / "OpenCLBaseTieHarness.java",
    ]
    classpath_text = os.pathsep.join(map(str, classpath))
    subprocess.run(
        [
            JAVAC,
            "--release",
            "21",
            "-encoding",
            "UTF-8",
            "-classpath",
            classpath_text,
            "-d",
            str(classes),
            *(str(source) for source in sources),
        ],
        check=True,
    )
    subprocess.run(
        [
            JAVA,
            "-cp",
            str(classes) + os.pathsep + classpath_text,
            "net.minecraft.OpenCLBaseTieHarness",
        ],
        check=True,
    )


def main() -> None:
    project = Path(__file__).resolve().parent
    verify_integer_climate_bounds(project)
    verify_fourth_round_sources(project)
    verify_column_cache(project)
    verify_search_tree_tie_model(project)
    verify_minecraft_search_tree_tie(project)
    build = project / "build" / "cache-test"
    if build.exists():
        shutil.rmtree(build)
    source_root = build / "src" / "local" / "plaincraftbiomeoptimizer"
    classes = build / "classes"
    source_root.mkdir(parents=True)
    classes.mkdir(parents=True)
    harness = source_root / "BiomeResultCacheHarness.java"
    harness.write_text(HARNESS, encoding="utf-8")
    cache_source = (
        project
        / "src"
        / "main"
        / "java"
        / "local"
        / "plaincraftbiomeoptimizer"
        / "BiomeResultCache.java"
    )
    subprocess.run(
        [
            JAVAC,
            "--release",
            "21",
            "-encoding",
            "UTF-8",
            "-d",
            str(classes),
            str(cache_source),
            str(harness),
        ],
        check=True,
    )
    subprocess.run(
        [JAVA, "-cp", str(classes), "local.plaincraftbiomeoptimizer.BiomeResultCacheHarness"],
        check=True,
    )


def verify_integer_climate_bounds(project: Path) -> None:
    def lower(minimum: float) -> int:
        candidate = math.ceil(minimum * 10000.0)
        while (candidate - 1) / 10000.0 >= minimum:
            candidate -= 1
        while candidate / 10000.0 < minimum:
            candidate += 1
        return candidate

    def upper(maximum: float) -> int:
        candidate = math.floor(maximum * 10000.0)
        while (candidate + 1) / 10000.0 <= maximum:
            candidate += 1
        while candidate / 10000.0 > maximum:
            candidate -= 1
        return candidate

    randomizer = random.Random(0x164C11A7E)
    ranges = [
        (-2.0, 2.0),
        (-1.00005, -0.99995),
        (0.0, 0.0),
        (0.123456789, 0.987654321),
    ]
    for _ in range(128):
        first = randomizer.uniform(-3.0, 3.0)
        second = randomizer.uniform(-3.0, 3.0)
        ranges.append((min(first, second), max(first, second)))
    checked = 0
    for minimum, maximum in ranges:
        minimum_unit = lower(minimum)
        maximum_unit = upper(maximum)
        for value in range(-32768, 32768):
            original = minimum <= value / 10000.0 <= maximum
            optimized = minimum_unit <= value <= maximum_unit
            if original != optimized:
                raise AssertionError(
                    f"integer climate mismatch value={value} range={minimum}..{maximum}"
                )
            checked += 1
    source = (
        project
        / "src/main/java/local/plaincraftbiomeoptimizer/CompiledParameters.java"
    ).read_text(encoding="utf-8")
    for marker in (
        "minimumClimateUnits",
        "maximumClimateUnits",
        "integerClimateSafe",
        "lowerClimateUnit",
        "upperClimateUnit",
    ):
        if marker not in source:
            raise AssertionError(f"integer climate source marker missing: {marker}")
    print(f"integerClimateBounds={checked} exact comparisons")


def verify_fourth_round_sources(project: Path) -> None:
    source_root = project / "src/main/java/local/plaincraftbiomeoptimizer"
    compatibility = (source_root / "BiomeCompatibility.java").read_text(encoding="utf-8")
    compiled_source = (source_root / "CompiledSource.java").read_text(encoding="utf-8")
    telemetry = (source_root / "BiomeOptimizerTelemetry.java").read_text(encoding="utf-8")
    for marker in (
        "ThreadLocal<ColumnCache>",
        "COLUMN_CACHE_HITS",
        "CACHE_EPOCH",
        "Sanctuary column cache",
        "this.samplers.matches(slot, sampler)",
    ):
        if marker not in compatibility:
            raise AssertionError(f"sanctuary column cache marker missing: {marker}")
    for marker in (
        "ThreadLocal<RuleCache>",
        "RULE_CACHE_HITS",
        "this.partialRules.length == 0",
        "this.fullRules.length == 0",
        "cache.partialBiome == biome",
    ):
        if marker not in compiled_source:
            raise AssertionError(f"rule cache marker missing: {marker}")
    for marker in (
        "BiomeCompatibility.resetTelemetry",
        "CompiledSource.resetLookupTelemetry",
        "BiomeCompatibility.logTelemetry",
        "CompiledSource.logLookupTelemetry",
    ):
        if marker not in telemetry:
            raise AssertionError(f"fourth-round telemetry marker missing: {marker}")
    print("fourthRoundSourceChecks=passed")


if __name__ == "__main__":
    main()
