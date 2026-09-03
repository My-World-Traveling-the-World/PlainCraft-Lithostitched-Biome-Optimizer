package local.plaincraftbiomeoptimizer;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.class_1959;
import net.minecraft.class_6544;
import net.minecraft.class_6880;

public final class BiomeCompatibility {
    private static final Resolver NOOP = (sampler, blockX, blockZ) -> null;
    private static final Resolver SANCTUARY = loadSanctuary();
    private static final AtomicLong CACHE_EPOCH = new AtomicLong();
    private static final ThreadLocal<ColumnCache> COLUMN_CACHE =
            ThreadLocal.withInitial(ColumnCache::new);
    private static final LongAdder COLUMN_CACHE_HITS = new LongAdder();
    private static final LongAdder COLUMN_CACHE_MISSES = new LongAdder();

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

        private final Object[] samplers = new Object[SIZE];
        private final long[] positions = new long[SIZE];
        @SuppressWarnings("unchecked")
        private final class_6880<class_1959>[] biomes =
                (class_6880<class_1959>[]) new class_6880<?>[SIZE];
        private long epoch = Long.MIN_VALUE;

        private class_6880<class_1959> resolve(
                class_6544.class_6552 sampler, int blockX, int blockZ) {
            long currentEpoch = CACHE_EPOCH.get();
            if (this.epoch != currentEpoch) {
                Arrays.fill(this.samplers, null);
                Arrays.fill(this.biomes, null);
                this.epoch = currentEpoch;
            }
            long position = (long) blockX << 32 | blockZ & 0xFFFF_FFFFL;
            int slot = mix(position ^ System.identityHashCode(sampler)) & MASK;
            if (this.samplers[slot] == sampler && this.positions[slot] == position) {
                COLUMN_CACHE_HITS.increment();
                return this.biomes[slot];
            }
            class_6880<class_1959> biome = SANCTUARY.resolve(sampler, blockX, blockZ);
            this.samplers[slot] = sampler;
            this.positions[slot] = position;
            this.biomes[slot] = biome;
            COLUMN_CACHE_MISSES.increment();
            return biome;
        }

        private static int mix(long value) {
            value ^= value >>> 33;
            value *= 0xff51afd7ed558ccdl;
            value ^= value >>> 33;
            value *= 0xc4ceb9fe1a85ec53l;
            return (int) (value ^ value >>> 33);
        }
    }
}
