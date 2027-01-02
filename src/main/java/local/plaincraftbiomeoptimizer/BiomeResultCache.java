package local.plaincraftbiomeoptimizer;

import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicLong;

public final class BiomeResultCache {
    private static final int TABLE_SIZE = 2048;
    private static final int TABLE_MASK = TABLE_SIZE - 1;
    private static final AtomicLong EPOCH = new AtomicLong();
    private static final ThreadLocal<Table> LOCAL = ThreadLocal.withInitial(Table::new);

    private BiomeResultCache() {
    }

    public static Object get(
            Object source,
            Object sampler,
            long sourceGeneration,
            int quartX,
            int quartY,
            int quartZ) {
        Table table = LOCAL.get();
        table.ensureEpoch(EPOCH.get());
        int index = index(source, sampler, sourceGeneration, quartX, quartY, quartZ);
        Object value = table.values[index];
        if (value == null
                || table.sources[index] != source
                || !table.samplers.matches(index, sampler)
                || table.generations[index] != sourceGeneration
                || table.quartX[index] != quartX
                || table.quartY[index] != quartY
                || table.quartZ[index] != quartZ) {
            return null;
        }
        return value;
    }

    public static void put(
            Object source,
            Object sampler,
            long sourceGeneration,
            int quartX,
            int quartY,
            int quartZ,
            Object value) {
        putIfCurrent(source, sampler, sourceGeneration, quartX, quartY, quartZ, value, currentEpoch());
    }

    public static long currentEpoch() {
        return EPOCH.get();
    }

    /** 结果归属查询开始时的布局。中途切换世界时，迟到的计算不能占用新布局的缓存。 */
    public static void putIfCurrent(
            Object source,
            Object sampler,
            long sourceGeneration,
            int quartX,
            int quartY,
            int quartZ,
            Object value,
            long lookupEpoch) {
        if (value == null || lookupEpoch != currentEpoch()) {
            return;
        }
        Table table = LOCAL.get();
        table.ensureEpoch(lookupEpoch);
        int index = index(source, sampler, sourceGeneration, quartX, quartY, quartZ);
        table.sources[index] = source;
        table.samplers.set(index, sampler);
        table.generations[index] = sourceGeneration;
        table.quartX[index] = quartX;
        table.quartY[index] = quartY;
        table.quartZ[index] = quartZ;
        table.values[index] = value;
    }

    public static long advanceEpoch() {
        return EPOCH.incrementAndGet();
    }

    private static int index(
            Object source,
            Object sampler,
            long sourceGeneration,
            int quartX,
            int quartY,
            int quartZ) {
        long hash = Integer.toUnsignedLong(System.identityHashCode(source)) * 0x9E3779B97F4A7C15L;
        hash ^= Integer.toUnsignedLong(System.identityHashCode(sampler)) * 0xC2B2AE3D27D4EB4FL;
        hash ^= sourceGeneration * 0x165667B19E3779F9L;
        hash ^= (long) quartX * 0xD6E8FEB86659FD93L;
        hash ^= (long) quartY * 0xA5A3564E27F8862BL;
        hash ^= (long) quartZ * 0x94D049BB133111EBL;
        hash ^= hash >>> 30;
        hash *= 0xBF58476D1CE4E5B9L;
        hash ^= hash >>> 27;
        hash *= 0x94D049BB133111EBL;
        hash ^= hash >>> 31;
        return (int) hash & TABLE_MASK;
    }

    // A per-chunk Climate.Sampler can reach the entire NoiseChunk through its
    // density functions. Keep identity matching without pinning finished chunks.
    static final class SamplerKeys {
        private final WeakReference<Object>[] slots;
        private WeakReference<Object> last;

        @SuppressWarnings("unchecked")
        SamplerKeys(int capacity) {
            slots = (WeakReference<Object>[]) new WeakReference<?>[capacity];
        }

        boolean matches(int index, Object sampler) {
            WeakReference<Object> key = slots[index];
            return key != null && sampler != null && key.refersTo(sampler);
        }

        void set(int index, Object sampler) {
            // Consecutive coordinates of a chunk share one reference.
            if (last == null || !last.refersTo(sampler)) {
                last = new WeakReference<>(sampler);
            }
            slots[index] = last;
        }

        void clear() {
            Arrays.fill(slots, null);
            last = null;
        }
    }

    private static final class Table {
        private long epoch = Long.MIN_VALUE;
        private final Object[] sources = new Object[TABLE_SIZE];
        private final SamplerKeys samplers = new SamplerKeys(TABLE_SIZE);
        private final Object[] values = new Object[TABLE_SIZE];
        private final long[] generations = new long[TABLE_SIZE];
        private final int[] quartX = new int[TABLE_SIZE];
        private final int[] quartY = new int[TABLE_SIZE];
        private final int[] quartZ = new int[TABLE_SIZE];

        private void ensureEpoch(long expectedEpoch) {
            if (this.epoch == expectedEpoch) {
                return;
            }
            Arrays.fill(this.sources, null);
            this.samplers.clear();
            Arrays.fill(this.values, null);
            this.epoch = expectedEpoch;
        }
    }
}
