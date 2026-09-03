package local.plaincraftbiomeoptimizer;

import java.util.Arrays;
import net.minecraft.class_6544;

public final class BiomePointBridge {
    private static final ThreadLocal<State> CURRENT = ThreadLocal.withInitial(State::new);
    private static volatile long epoch;

    private BiomePointBridge() {
    }

    public static State current() {
        return CURRENT.get();
    }

    public static State current(Object sampler, int quartX, int quartY, int quartZ) {
        State state = CURRENT.get();
        return state.matches(sampler, quartX, quartY, quartZ) ? state : null;
    }

    public static int enter(
            Object source,
            Object sampler,
            int quartX,
            int quartY,
            int quartZ,
            class_6544.class_6553 point) {
        return CURRENT.get().push(source, sampler, quartX, quartY, quartZ, point, epoch);
    }

    public static boolean exit(Object source) {
        return CURRENT.get().pop(source);
    }

    public static void advanceEpoch() {
        epoch++;
    }

    public static final class State {
        private Object source;
        private Object sampler;
        private int quartX;
        private int quartY;
        private int quartZ;
        private class_6544.class_6553 point;
        private long entryEpoch;
        private int depth;
        private Object[] stackedSources = new Object[4];
        private Object[] stackedSamplers = new Object[4];
        private int[] stackedQuartX = new int[4];
        private int[] stackedQuartY = new int[4];
        private int[] stackedQuartZ = new int[4];
        private class_6544.class_6553[] stackedPoints = new class_6544.class_6553[4];
        private long[] stackedEpochs = new long[4];

        private int push(
                Object newSource,
                Object newSampler,
                int newQuartX,
                int newQuartY,
                int newQuartZ,
                class_6544.class_6553 newPoint,
                long newEpoch) {
            if (this.depth != 0 && this.entryEpoch != newEpoch) {
                this.clearAll();
            }
            if (this.depth != 0) {
                int stackIndex = this.depth - 1;
                this.ensureCapacity(stackIndex + 1);
                this.stackedSources[stackIndex] = this.source;
                this.stackedSamplers[stackIndex] = this.sampler;
                this.stackedQuartX[stackIndex] = this.quartX;
                this.stackedQuartY[stackIndex] = this.quartY;
                this.stackedQuartZ[stackIndex] = this.quartZ;
                this.stackedPoints[stackIndex] = this.point;
                this.stackedEpochs[stackIndex] = this.entryEpoch;
            }
            this.source = newSource;
            this.sampler = newSampler;
            this.quartX = newQuartX;
            this.quartY = newQuartY;
            this.quartZ = newQuartZ;
            this.point = newPoint;
            this.entryEpoch = newEpoch;
            this.depth++;
            return this.depth;
        }

        private boolean pop(Object expectedSource) {
            if (this.depth == 0) {
                return false;
            }
            boolean matched = this.source == expectedSource;
            int newDepth = this.depth - 1;
            if (newDepth == 0) {
                this.clearAll();
                return matched;
            }
            int stackIndex = newDepth - 1;
            this.source = this.stackedSources[stackIndex];
            this.sampler = this.stackedSamplers[stackIndex];
            this.quartX = this.stackedQuartX[stackIndex];
            this.quartY = this.stackedQuartY[stackIndex];
            this.quartZ = this.stackedQuartZ[stackIndex];
            this.point = this.stackedPoints[stackIndex];
            this.entryEpoch = this.stackedEpochs[stackIndex];
            this.stackedSources[stackIndex] = null;
            this.stackedSamplers[stackIndex] = null;
            this.stackedPoints[stackIndex] = null;
            this.depth = newDepth;
            return matched;
        }

        private void ensureCapacity(int minimumCapacity) {
            if (minimumCapacity <= this.stackedSources.length) {
                return;
            }
            int newLength = this.stackedSources.length << 1;
            while (newLength < minimumCapacity) {
                newLength <<= 1;
            }
            this.stackedSources = Arrays.copyOf(this.stackedSources, newLength);
            this.stackedSamplers = Arrays.copyOf(this.stackedSamplers, newLength);
            this.stackedQuartX = Arrays.copyOf(this.stackedQuartX, newLength);
            this.stackedQuartY = Arrays.copyOf(this.stackedQuartY, newLength);
            this.stackedQuartZ = Arrays.copyOf(this.stackedQuartZ, newLength);
            this.stackedPoints = Arrays.copyOf(this.stackedPoints, newLength);
            this.stackedEpochs = Arrays.copyOf(this.stackedEpochs, newLength);
        }

        private void clearAll() {
            for (int index = 0; index < this.depth - 1; index++) {
                this.stackedSources[index] = null;
                this.stackedSamplers[index] = null;
                this.stackedPoints[index] = null;
            }
            this.source = null;
            this.sampler = null;
            this.point = null;
            this.depth = 0;
        }

        public boolean hasEntry() {
            return this.depth != 0;
        }

        public boolean epochMatches() {
            return this.hasEntry() && this.entryEpoch == BiomePointBridge.epoch;
        }

        public boolean matchesSampler(Object expectedSampler) {
            return this.sampler == expectedSampler;
        }

        public boolean matchesCoordinates(int x, int y, int z) {
            return this.quartX == x && this.quartY == y && this.quartZ == z;
        }

        private boolean matches(Object expectedSampler, int x, int y, int z) {
            return this.epochMatches()
                    && this.matchesSampler(expectedSampler)
                    && this.matchesCoordinates(x, y, z);
        }

        public int depth() {
            return this.depth;
        }

        public class_6544.class_6553 point() {
            return this.point;
        }
    }
}
