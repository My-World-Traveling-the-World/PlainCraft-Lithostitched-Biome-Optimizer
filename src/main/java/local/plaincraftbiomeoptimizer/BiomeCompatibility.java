package local.plaincraftbiomeoptimizer;

import java.lang.invoke.LambdaMetafactory;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.class_1959;
import net.minecraft.class_6544;
import net.minecraft.class_6880;

public final class BiomeCompatibility {
    private static final Resolver NOOP = (sampler, blockX, blockZ) -> null;
    private static final Resolver SANCTUARY = combine(loadSanctuary(), loadCity());
    private static final AtomicLong CACHE_EPOCH = new AtomicLong();
    private static final ThreadLocal<ColumnCache> COLUMN_CACHE =
            ThreadLocal.withInitial(ColumnCache::new);
    private static final LongAdder COLUMN_CACHE_HITS = new LongAdder();
    private static final LongAdder COLUMN_CACHE_MISSES = new LongAdder();

    static {
        // 预热线程可能在巨构 LOAD 前已查过普通群系。布局切换后同时淘汰按列及三维结果。
        Runnable invalidate = () -> {
            CACHE_EPOCH.incrementAndGet();
            BiomeResultCache.advanceEpoch();
        };
        FabricLoader.getInstance().getObjectShare().put(
                "plaincraft-lithostitched-biome-optimizer:invalidate_layout_v1", invalidate);
    }

    private BiomeCompatibility() {
    }

    public static class_6880<class_1959> sanctuaryBiome(
            class_6544.class_6552 sampler, int blockX, int blockZ) {
        if (SANCTUARY == NOOP) {
            return null;
        }
        return COLUMN_CACHE.get().resolve(sampler, blockX, blockZ);
    }

    public static boolean sanctuaryAvailable() {
        return SANCTUARY != NOOP;
    }

    public static void resetTelemetry() {
        CACHE_EPOCH.incrementAndGet();
        COLUMN_CACHE_HITS.reset();
        COLUMN_CACHE_MISSES.reset();
    }

    public static void logTelemetry() {
        long hits = COLUMN_CACHE_HITS.sum();
        long misses = COLUMN_CACHE_MISSES.sum();
        long requests = hits + misses;
        double hitPercent = requests == 0L ? 0.0 : 100.0 * hits / requests;
        DiagnosticLog.infof(
                "[PlainCraft Biome Optimizer] Sanctuary column cache: hits=%d, misses=%d, "
                        + "hit=%.2f%%, resolverCalls=%d.%n",
                hits, misses, hitPercent, misses);
    }

    private static Resolver combine(Resolver tree, Resolver city) {
        if (tree == NOOP) return city;
        if (city == NOOP) return tree;
        return (sampler, x, z) -> {
            var biome = tree.resolve(sampler, x, z);
            return biome != null ? biome : city.resolve(sampler, x, z);
        };
    }

    /** 城市可以单装。启动期只绑定一次公开的 biomeAt，热路径直接走 Resolver。 */
    private static Resolver loadCity() {
        if (!FabricLoader.getInstance().isModLoaded("ac_nailong_1")) return NOOP;
        try {
            var lookup = MethodHandles.lookup();
            var owner = Class.forName("local.plaincraft.acnailong1.SanctuaryRuntime", false,
                    BiomeCompatibility.class.getClassLoader());
            var signature = MethodType.methodType(class_6880.class, class_6544.class_6552.class,
                    int.class, int.class);
            var target = lookup.findStatic(owner, "biomeAt", signature);
            var factory = LambdaMetafactory.metafactory(lookup, "resolve", MethodType.methodType(Resolver.class),
                    signature, target, signature);
            return (Resolver) factory.getTarget().invokeExact();
        } catch (Throwable error) {
            if (error instanceof VirtualMachineError fatal) throw fatal;
            DiagnosticLog.errorf("[PlainCraft Biome Optimizer] 圣名之城群系接口加载失败 %s%n", error);
            return NOOP;
        }
    }

    private static Resolver loadSanctuary() {
        if (!FabricLoader.getInstance().isModLoaded("plaincraft_erdtree_sanctuary")) {
            return NOOP;
        }
        try {
            Class<?> type = Class.forName(
                    "local.plaincraftbiomeoptimizer.compat.SanctuaryCompatibility",
                    true,
                    BiomeCompatibility.class.getClassLoader());
            Resolver resolver = (Resolver) type.getDeclaredConstructor().newInstance();
            DiagnosticLog.infof(
                    "[PlainCraft Biome Optimizer] Golden Erdtree sanctuary compatibility=active.%n");
            return resolver;
        } catch (Throwable throwable) {
            DiagnosticLog.errorf(
                    "[PlainCraft Biome Optimizer] Golden Erdtree sanctuary compatibility failed: %s.%n",
                    throwable.toString());
            return NOOP;
        }
    }

    public interface Resolver {
        class_6880<class_1959> resolve(class_6544.class_6552 sampler, int blockX, int blockZ);
    }

    private static final class ColumnCache {
        private static final int SIZE = 2048;
        private static final int MASK = SIZE - 1;
        // 45² ≤ 2048。同一采样器下，任意连续 45×45 个群系列跨高度复用时互不挤占。
        private static final int QUART_ROW_STRIDE = 45;

        private final BiomeResultCache.SamplerKeys samplers = new BiomeResultCache.SamplerKeys(SIZE);
        private final long[] positions = new long[SIZE];
        @SuppressWarnings("unchecked")
        private final class_6880<class_1959>[] biomes =
                (class_6880<class_1959>[]) new class_6880<?>[SIZE];
        private long epoch = Long.MIN_VALUE;

        private class_6880<class_1959> resolve(
                class_6544.class_6552 sampler, int blockX, int blockZ) {
            long currentEpoch = CACHE_EPOCH.get();
            if (this.epoch != currentEpoch) {
                this.samplers.clear();
                Arrays.fill(this.biomes, null);
                this.epoch = currentEpoch;
            }
            long position = (long) blockX << 32 | blockZ & 0xFFFF_FFFFL;
            // 仅用群系坐标选槽，命中仍核对完整方块坐标，避免边界两侧共用结果。
            int column = (blockX >> 2) + (blockZ >> 2) * QUART_ROW_STRIDE;
            int slot = (column ^ System.identityHashCode(sampler)) & MASK;
            if (this.positions[slot] == position && this.samplers.matches(slot, sampler)) {
                COLUMN_CACHE_HITS.increment();
                return this.biomes[slot];
            }
            class_6880<class_1959> biome = SANCTUARY.resolve(sampler, blockX, blockZ);
            this.samplers.set(slot, sampler);
            this.positions[slot] = position;
            this.biomes[slot] = biome;
            COLUMN_CACHE_MISSES.increment();
            return biome;
        }
    }
}
