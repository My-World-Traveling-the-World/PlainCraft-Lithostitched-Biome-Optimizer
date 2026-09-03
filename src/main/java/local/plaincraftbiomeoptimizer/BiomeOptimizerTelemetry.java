package local.plaincraftbiomeoptimizer;

import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public final class BiomeOptimizerTelemetry {
    public static final int BASE_ROUTE_DELEGATED = 0;
    public static final int BASE_ROUTE_DIRECT = 1;
    public static final int BASE_ROUTE_SANCTUARY = 2;
    public static final int BASE_ROUTE_OPENCL = 3;
    public static final int CACHE_BYPASS = 0;
    public static final int CACHE_MISS = 1;
    public static final int CACHE_HIT = 2;

    private static final int TIMING_MASK = 4095;
    private static final int PARITY_MASK = 65535;
    private static final int BASE_PARITY_MASK = 131071;
    private static final int CACHE_PARITY_MASK = 32767;
    private static final int OPENCL_PARITY_MASK = 8191;
    private static final int OPENCL_BASE_PARITY_MASK = 16383;
    private static final AtomicLong EPOCH = new AtomicLong();
    private static final AtomicInteger COMPILED_SOURCES = new AtomicInteger();
    private static final AtomicInteger COMPILED_FORCE = new AtomicInteger();
    private static final AtomicInteger COMPILED_ALTERNATE = new AtomicInteger();
    private static final AtomicInteger COMPILED_PARTIAL = new AtomicInteger();
    private static final AtomicInteger COMPILED_FULL = new AtomicInteger();
    private static final ConcurrentLinkedQueue<LocalStats> ALL_STATS = new ConcurrentLinkedQueue<>();
    private static final ThreadLocal<LocalStats> LOCAL = ThreadLocal.withInitial(() -> {
        LocalStats stats = new LocalStats();
        ALL_STATS.add(stats);
        return stats;
    });

    private BiomeOptimizerTelemetry() {
    }

    public static void recordCompilation(int force, int alternate, int partial, int full) {
        COMPILED_SOURCES.incrementAndGet();
        COMPILED_FORCE.addAndGet(force);
        COMPILED_ALTERNATE.addAndGet(alternate);
        COMPILED_PARTIAL.addAndGet(partial);
        COMPILED_FULL.addAndGet(full);
        DiagnosticLog.infof(
                "[PlainCraft Biome Optimizer] Compiled biome source: force=%d, alternate=%d, partial=%d, full=%d.%n",
                force, alternate, partial, full);
    }

    public static long beginCall() {
        LocalStats stats = local();
        stats.calls++;
        stats.sequence++;
        return (stats.sequence & TIMING_MASK) == 0 ? System.nanoTime() : 0L;
    }

    public static boolean shouldCheckParity() {
        return (local().sequence & PARITY_MASK) == 0;
    }

    public static boolean shouldCheckBaseParity() {
        return (local().sequence & BASE_PARITY_MASK) == 0;
    }

    public static boolean shouldCheckCacheParity() {
        return (local().sequence & CACHE_PARITY_MASK) == 0;
    }

    public static boolean shouldCheckOpenCLParity() {
        return (local().sequence & OPENCL_PARITY_MASK) == 0;
    }

    public static boolean shouldCheckOpenCLBaseParity() {
        return (local().sequence & OPENCL_BASE_PARITY_MASK) == 0;
    }

    public static void finishCachedCall(long started) {
        LocalStats stats = local();
        stats.cacheHits++;
        finishTiming(stats, started, false);
    }

    public static void finishComputedCall(
            long started,
            int partialCandidates,
            boolean regionComputed,
            int densityEvaluations,
            int baseRoute,
            int cacheOutcome) {
        LocalStats stats = local();
        stats.computedCalls++;
        stats.partialCandidates += partialCandidates;
        stats.densityEvaluations += densityEvaluations;
        if (regionComputed) {
            stats.regionComputations++;
        }
        if (baseRoute == BASE_ROUTE_DIRECT) {
            stats.directBaseResolutions++;
        } else if (baseRoute == BASE_ROUTE_SANCTUARY) {
            stats.sanctuaryOverrides++;
        } else if (baseRoute == BASE_ROUTE_OPENCL) {
            stats.openCLBaseResolutions++;
        } else {
            stats.delegatedBaseResolutions++;
        }
        if (cacheOutcome == CACHE_HIT) {
            stats.cacheHits++;
        } else if (cacheOutcome == CACHE_MISS) {
            stats.cacheMisses++;
        }
        finishTiming(stats, started, true);
    }

    public static void recordParity(boolean matched) {
        LocalStats stats = local();
        stats.parityChecks++;
        if (!matched) {
            stats.parityMismatches++;
        }
    }

    public static void recordCacheParity(boolean matched) {
        LocalStats stats = local();
        stats.cacheParityChecks++;
        if (!matched) {
            stats.cacheParityMismatches++;
        }
    }

    public static void recordCacheDisabled() {
        local().cacheDisabled++;
    }

    public static void recordPointComputation() {
        local().pointComputations++;
    }

    public static void recordNestedPointReuse() {
        local().nestedPointReuses++;
    }

    public static void recordSamplerPointReuse() {
        local().samplerPointReuses++;
    }

    public static void recordOpenCLPointReuse() {
        local().openCLPointReuses++;
    }

    public static void recordOpenCLParity(boolean matched) {
        LocalStats stats = local();
        stats.openCLParityChecks++;
        if (!matched) {
            stats.openCLParityMismatches++;
        }
    }

    public static void recordOpenCLDisabled() {
        local().openCLDisabled++;
    }

    public static void recordOpenCLFault() {
        local().openCLFaults++;
    }

    public static void recordOpenCLBaseParity(boolean matched) {
        LocalStats stats = local();
        stats.openCLBaseParityChecks++;
        if (!matched) {
            stats.openCLBaseParityMismatches++;
        }
    }

    public static void recordOpenCLBaseDisabled() {
        local().openCLBaseDisabled++;
    }

    public static void recordOpenCLBaseFault() {
        local().openCLBaseFaults++;
    }

    public static void recordExpiredBridge() {
        local().expiredBridges++;
    }

    public static void recordSamplerMismatch() {
        local().samplerMismatches++;
    }

    public static void recordCoordinateMismatch() {
        local().coordinateMismatches++;
    }

    public static void recordDirectFault() {
        local().directFaults++;
    }

    public static void recordDirectDisabled() {
        local().directDisabled++;
    }

    public static void recordBaseParity(boolean matched) {
        LocalStats stats = local();
        stats.baseParityChecks++;
        if (!matched) {
            stats.baseParityMismatches++;
        }
    }

    public static void recordBridgeDepth(int depth) {
        LocalStats stats = local();
        if (depth > stats.maxBridgeDepth) {
            stats.maxBridgeDepth = depth;
        }
    }

    public static void recordBridgeExitMismatch() {
        local().bridgeExitMismatches++;
    }

    public static void resetTelemetry() {
        EPOCH.incrementAndGet();
        BiomePointBridge.advanceEpoch();
        BiomeResultCache.advanceEpoch();
        BiomeCompatibility.resetTelemetry();
        CompiledSource.resetLookupTelemetry();
    }

    public static void logTelemetry() {
        long epoch = EPOCH.get();
        Snapshot total = new Snapshot();
        for (LocalStats stats : ALL_STATS) {
            if (stats.epoch == epoch) {
                total.add(stats);
            }
        }
        double averageCandidates = total.computedCalls == 0
                ? 0.0
                : (double) total.partialCandidates / total.computedCalls;
        double averageDensities = total.computedCalls == 0
                ? 0.0
                : (double) total.densityEvaluations / total.computedCalls;
        double sampledMicros = total.timedCalls == 0
                ? 0.0
                : total.timedNanos / 1000.0 / total.timedCalls;
        double computedMicros = total.timedComputedCalls == 0
                ? 0.0
                : total.timedComputedNanos / 1000.0 / total.timedComputedCalls;
        long pointReuses = total.nestedPointReuses
                + total.samplerPointReuses
                + total.openCLPointReuses
                + total.directBaseResolutions
                + total.openCLBaseResolutions
                + total.sanctuaryOverrides;
        long pointRequests = total.pointComputations + pointReuses;
        double pointReusePercent = pointRequests == 0 ? 0.0 : 100.0 * pointReuses / pointRequests;
        double sourceFanout = total.pointComputations == 0
                ? 0.0
                : (double) total.computedCalls / total.pointComputations;
        long avoidedClimateDensityCalls = pointReuses * 6L;
        long cacheBypasses = Math.max(0L, total.calls - total.cacheHits - total.cacheMisses);
        long cacheLookups = total.cacheHits + total.cacheMisses;
        double cacheHitPercent = cacheLookups == 0 ? 0.0 : 100.0 * total.cacheHits / cacheLookups;
        DiagnosticLog.infof(
                "[PlainCraft Biome Optimizer] samples=%d, computedCalls=%d, "
                        + "cache=%d hit/%d miss/%d bypass (hit=%.2f%%), "
                        + "cacheParity=%d/%d mismatch, cacheDisabled=%d, "
                        + "climatePoints=%d computed/%d reused "
                        + "(nested=%d, sampler=%d, openCL=%d, directBase=%d, sanctuary=%d, saved=%.2f%%), "
                        + "openCLParity=%d/%d mismatch, openCLDisabled=%d, openCLFaults=%d, "
                        + "openCLBaseParity=%d/%d mismatch, openCLBaseDisabled=%d, openCLBaseFaults=%d, "
                        + "sourceFanout=%.2fx, climateDensityCallsAvoided=%d, bridgeDepth=%d, "
                        + "bridgeExitFaults=%d, bridgeFaults=%d sampler/%d coordinate/%d expired, "
                        + "baseRoute=%d direct/%d gpu/%d sanctuary/%d delegated, "
                        + "baseParity=%d/%d mismatch, directFaults=%d, directDisabled=%d, "
                        + "avgPartialCandidates=%.3f, avgDensityEvaluations=%.3f, "
                        + "regionComputations=%d, parity=%d/%d mismatch, "
                        + "sampledAverage=%.3fus, computedAverage=%.3fus, "
                        + "compiledSources=%d rules=%d/%d/%d/%d.%n",
                total.calls,
                total.computedCalls,
                total.cacheHits,
                total.cacheMisses,
                cacheBypasses,
                cacheHitPercent,
                total.cacheParityChecks,
                total.cacheParityMismatches,
                total.cacheDisabled,
                total.pointComputations,
                pointReuses,
                total.nestedPointReuses,
                total.samplerPointReuses,
                total.openCLPointReuses,
                total.directBaseResolutions,
                total.sanctuaryOverrides,
                pointReusePercent,
                total.openCLParityChecks,
                total.openCLParityMismatches,
                total.openCLDisabled,
                total.openCLFaults,
                total.openCLBaseParityChecks,
                total.openCLBaseParityMismatches,
                total.openCLBaseDisabled,
                total.openCLBaseFaults,
                sourceFanout,
                avoidedClimateDensityCalls,
                total.maxBridgeDepth,
                total.bridgeExitMismatches,
                total.samplerMismatches,
                total.coordinateMismatches,
                total.expiredBridges,
                total.directBaseResolutions,
                total.openCLBaseResolutions,
                total.sanctuaryOverrides,
                total.delegatedBaseResolutions,
                total.baseParityChecks,
                total.baseParityMismatches,
                total.directFaults,
                total.directDisabled,
                averageCandidates,
                averageDensities,
                total.regionComputations,
                total.parityChecks,
                total.parityMismatches,
                sampledMicros,
                computedMicros,
                COMPILED_SOURCES.get(),
                COMPILED_FORCE.get(),
                COMPILED_ALTERNATE.get(),
                COMPILED_PARTIAL.get(),
                COMPILED_FULL.get());
        BiomeCompatibility.logTelemetry();
        CompiledSource.logLookupTelemetry();
    }

    private static void finishTiming(LocalStats stats, long started, boolean computed) {
        if (started == 0L) {
            return;
        }
        long elapsed = Math.max(0L, System.nanoTime() - started);
        stats.timedCalls++;
        stats.timedNanos += elapsed;
        if (computed) {
            stats.timedComputedCalls++;
            stats.timedComputedNanos += elapsed;
        }
    }

    private static LocalStats local() {
        LocalStats stats = LOCAL.get();
        long epoch = EPOCH.get();
        if (stats.epoch != epoch) {
            stats.reset(epoch);
        }
        return stats;
    }

    private static final class LocalStats {
        private long epoch = -1L;
        private long sequence;
        private long calls;
        private long computedCalls;
        private long cacheHits;
        private long cacheMisses;
        private long cacheParityChecks;
        private long cacheParityMismatches;
        private long cacheDisabled;
        private long pointComputations;
        private long nestedPointReuses;
        private long samplerPointReuses;
        private long openCLPointReuses;
        private long openCLParityChecks;
        private long openCLParityMismatches;
        private long openCLDisabled;
        private long openCLFaults;
        private long openCLBaseParityChecks;
        private long openCLBaseParityMismatches;
        private long openCLBaseDisabled;
        private long openCLBaseFaults;
        private long expiredBridges;
        private long samplerMismatches;
        private long coordinateMismatches;
        private long directBaseResolutions;
        private long openCLBaseResolutions;
        private long sanctuaryOverrides;
        private long delegatedBaseResolutions;
        private long baseParityChecks;
        private long baseParityMismatches;
        private long directFaults;
        private long directDisabled;
        private long bridgeExitMismatches;
        private int maxBridgeDepth;
        private long partialCandidates;
        private long densityEvaluations;
        private long regionComputations;
        private long parityChecks;
        private long parityMismatches;
        private long timedCalls;
        private long timedNanos;
        private long timedComputedCalls;
        private long timedComputedNanos;

        private void reset(long newEpoch) {
            this.epoch = newEpoch;
            this.sequence = 0L;
            this.calls = 0L;
            this.computedCalls = 0L;
            this.cacheHits = 0L;
            this.cacheMisses = 0L;
            this.cacheParityChecks = 0L;
            this.cacheParityMismatches = 0L;
            this.cacheDisabled = 0L;
            this.pointComputations = 0L;
            this.nestedPointReuses = 0L;
            this.samplerPointReuses = 0L;
            this.openCLPointReuses = 0L;
            this.openCLParityChecks = 0L;
            this.openCLParityMismatches = 0L;
            this.openCLDisabled = 0L;
            this.openCLFaults = 0L;
            this.openCLBaseParityChecks = 0L;
            this.openCLBaseParityMismatches = 0L;
            this.openCLBaseDisabled = 0L;
            this.openCLBaseFaults = 0L;
            this.expiredBridges = 0L;
            this.samplerMismatches = 0L;
            this.coordinateMismatches = 0L;
            this.directBaseResolutions = 0L;
            this.openCLBaseResolutions = 0L;
            this.sanctuaryOverrides = 0L;
            this.delegatedBaseResolutions = 0L;
            this.baseParityChecks = 0L;
            this.baseParityMismatches = 0L;
            this.directFaults = 0L;
            this.directDisabled = 0L;
            this.bridgeExitMismatches = 0L;
            this.maxBridgeDepth = 0;
            this.partialCandidates = 0L;
            this.densityEvaluations = 0L;
            this.regionComputations = 0L;
            this.parityChecks = 0L;
            this.parityMismatches = 0L;
            this.timedCalls = 0L;
            this.timedNanos = 0L;
            this.timedComputedCalls = 0L;
            this.timedComputedNanos = 0L;
        }
    }

    private static final class Snapshot {
        private long calls;
        private long computedCalls;
        private long cacheHits;
        private long cacheMisses;
        private long cacheParityChecks;
        private long cacheParityMismatches;
        private long cacheDisabled;
        private long pointComputations;
        private long nestedPointReuses;
        private long samplerPointReuses;
        private long openCLPointReuses;
        private long openCLParityChecks;
        private long openCLParityMismatches;
        private long openCLDisabled;
        private long openCLFaults;
        private long openCLBaseParityChecks;
        private long openCLBaseParityMismatches;
        private long openCLBaseDisabled;
        private long openCLBaseFaults;
        private long expiredBridges;
        private long samplerMismatches;
        private long coordinateMismatches;
        private long directBaseResolutions;
        private long openCLBaseResolutions;
        private long sanctuaryOverrides;
        private long delegatedBaseResolutions;
        private long baseParityChecks;
        private long baseParityMismatches;
        private long directFaults;
        private long directDisabled;
        private long bridgeExitMismatches;
        private int maxBridgeDepth;
        private long partialCandidates;
        private long densityEvaluations;
        private long regionComputations;
        private long parityChecks;
        private long parityMismatches;
        private long timedCalls;
        private long timedNanos;
        private long timedComputedCalls;
        private long timedComputedNanos;

        private void add(LocalStats stats) {
            this.calls += stats.calls;
            this.computedCalls += stats.computedCalls;
            this.cacheHits += stats.cacheHits;
            this.cacheMisses += stats.cacheMisses;
            this.cacheParityChecks += stats.cacheParityChecks;
            this.cacheParityMismatches += stats.cacheParityMismatches;
            this.cacheDisabled += stats.cacheDisabled;
            this.pointComputations += stats.pointComputations;
            this.nestedPointReuses += stats.nestedPointReuses;
            this.samplerPointReuses += stats.samplerPointReuses;
            this.openCLPointReuses += stats.openCLPointReuses;
            this.openCLParityChecks += stats.openCLParityChecks;
            this.openCLParityMismatches += stats.openCLParityMismatches;
            this.openCLDisabled += stats.openCLDisabled;
            this.openCLFaults += stats.openCLFaults;
            this.openCLBaseParityChecks += stats.openCLBaseParityChecks;
            this.openCLBaseParityMismatches += stats.openCLBaseParityMismatches;
            this.openCLBaseDisabled += stats.openCLBaseDisabled;
            this.openCLBaseFaults += stats.openCLBaseFaults;
            this.expiredBridges += stats.expiredBridges;
            this.samplerMismatches += stats.samplerMismatches;
            this.coordinateMismatches += stats.coordinateMismatches;
            this.directBaseResolutions += stats.directBaseResolutions;
            this.openCLBaseResolutions += stats.openCLBaseResolutions;
            this.sanctuaryOverrides += stats.sanctuaryOverrides;
            this.delegatedBaseResolutions += stats.delegatedBaseResolutions;
            this.baseParityChecks += stats.baseParityChecks;
            this.baseParityMismatches += stats.baseParityMismatches;
            this.directFaults += stats.directFaults;
            this.directDisabled += stats.directDisabled;
            this.bridgeExitMismatches += stats.bridgeExitMismatches;
            this.maxBridgeDepth = Math.max(this.maxBridgeDepth, stats.maxBridgeDepth);
            this.partialCandidates += stats.partialCandidates;
            this.densityEvaluations += stats.densityEvaluations;
            this.regionComputations += stats.regionComputations;
            this.parityChecks += stats.parityChecks;
            this.parityMismatches += stats.parityMismatches;
            this.timedCalls += stats.timedCalls;
            this.timedNanos += stats.timedNanos;
            this.timedComputedCalls += stats.timedComputedCalls;
            this.timedComputedNanos += stats.timedComputedNanos;
        }
    }
}
