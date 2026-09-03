package local.plaincraftbiomeoptimizer.mixin;

import com.mojang.serialization.MapCodec;
import dev.worldgen.lithostitched.api.worldgen.biomeinjector.BiomeInjector;
import dev.worldgen.lithostitched.api.worldgen.densityfunction.SimpleContext;
import dev.worldgen.lithostitched.api.worldgen.util.DensityFunctionWrapper;
import dev.worldgen.lithostitched.impl.worldgen.biomeinjector.DispatchAlternateLayout;
import dev.worldgen.lithostitched.impl.worldgen.biomeinjector.ForcePlacement;
import dev.worldgen.lithostitched.impl.worldgen.biomeinjector.ReplaceFully;
import dev.worldgen.lithostitched.impl.worldgen.biomeinjector.ReplacePartially;
import dev.worldgen.lithostitched.impl.worldgen.biomeinjector.internal.InjectorBiomeSource;
import dev.worldgen.lithostitched.impl.worldgen.biomeinjector.region.Region;
import dev.worldgen.lithostitched.impl.worldgen.biomeinjector.region.RegionManager;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import local.plaincraftbiomeoptimizer.BiomeCompatibility;
import local.plaincraftbiomeoptimizer.BiomeOptimizerTelemetry;
import local.plaincraftbiomeoptimizer.BiomePointBridge;
import local.plaincraftbiomeoptimizer.BiomeResultCache;
import local.plaincraftbiomeoptimizer.BiomeSourceTopology;
import local.plaincraftbiomeoptimizer.CompiledSource;
import local.plaincraftbiomeoptimizer.DiagnosticLog;
import local.plaincraftbiomeoptimizer.MultiNoiseBaseResolver;
import local.plaincraftbiomeoptimizer.OpenCLBiomeResolver;
import local.plaincraftbiomeoptimizer.SamplingScratch;
import net.minecraft.class_1959;
import net.minecraft.class_1966;
import net.minecraft.class_2960;
import net.minecraft.class_5321;
import net.minecraft.class_5742;
import net.minecraft.class_6544;
import net.minecraft.class_6780;
import net.minecraft.class_6880;
import net.minecraft.class_6910;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import terrablender.worldgen.IExtendedParameterList;

@Mixin(InjectorBiomeSource.class)
public abstract class InjectorBiomeSourceMixin implements OpenCLBiomeResolver {
    @Unique
    private static final int PLAINCRAFT_OPENCL_PARITY_DISABLE_STREAK = 4;

    @Shadow
    @Final
    private class_1966 directDelegate;

    @Shadow
    @Final
    private class_1966 rootDelegate;

    @Shadow
    public class_6780 baseResolver;

    @Shadow
    private Map<MapCodec<? extends BiomeInjector>, List<BiomeInjector>> injectorsByType;

    @Shadow
    private RegionManager regionManager;

    @Unique
    private volatile CompiledSource plaincraft$compiledSource;

    @Unique
    private volatile class_6544.class_6547<class_6880<class_1959>> plaincraft$baseParameters;

    @Unique
    private volatile boolean plaincraft$directBaseEnabled;

    @Unique
    private volatile boolean plaincraft$baseParityPending;

    @Unique
    private volatile boolean plaincraft$resultCacheEnabled;

    @Unique
    private volatile boolean plaincraft$cacheParityPending;

    @Unique
    private volatile long plaincraft$sourceGeneration;

    @Unique
    private volatile boolean plaincraft$openCLBridgeEnabled;

    @Unique
    private volatile boolean plaincraft$openCLParityPending;

    @Unique
    private volatile boolean plaincraft$openCLBaseIdEnabled;

    @Unique
    private volatile boolean plaincraft$openCLBaseIdParityPending;

    @Unique
    private int plaincraft$openCLParityMismatchStreak;

    @Inject(method = "applyInjectors", at = @At("TAIL"))
    private void plaincraft$compileInjectors(
            Map<class_2960, BiomeInjector> injectors,
            Optional<class_6910> regionFunction,
            Map<class_5321<Region>, Region> regions,
            DensityFunctionWrapper noiseHelper,
            CallbackInfo callback) {
        CompiledSource compiled = CompiledSource.compile(this.injectorsByType);
        class_6544.class_6547<class_6880<class_1959>> parameters = null;
        try {
            parameters = MultiNoiseBaseResolver.parameters(this.baseResolver);
            if (parameters != null && !MultiNoiseBaseResolver.ready(parameters)) {
                DiagnosticLog.errorf(
                        "[PlainCraft Biome Optimizer] TerraBlender parameter list is not initialized; "
                                + "direct base resolver remains disabled for this source.%n");
                parameters = null;
            }
        } catch (RuntimeException | LinkageError throwable) {
            DiagnosticLog.errorf(
                    "[PlainCraft Biome Optimizer] Unable to initialize direct base resolver: %s.%n",
                    throwable.toString());
        }

        this.plaincraft$baseParameters = parameters;
        this.plaincraft$directBaseEnabled = parameters != null;
        this.plaincraft$baseParityPending = this.plaincraft$directBaseEnabled;
        this.plaincraft$resultCacheEnabled = true;
        this.plaincraft$cacheParityPending = true;
        this.plaincraft$openCLBridgeEnabled = true;
        this.plaincraft$openCLParityPending = true;
        this.plaincraft$openCLBaseIdEnabled = parameters instanceof IExtendedParameterList<?> extended
                && extended.isInitialized()
                && extended.getTreeCount() > 0
                && extended.getTreeCount() <= 255;
        this.plaincraft$openCLBaseIdParityPending = this.plaincraft$openCLBaseIdEnabled;
        this.plaincraft$openCLParityMismatchStreak = 0;
        if (this.plaincraft$openCLBaseIdEnabled) {
            IExtendedParameterList<?> extended = (IExtendedParameterList<?>) parameters;
            DiagnosticLog.infof(
                    "[PlainCraft Biome Optimizer] OpenCL base biome ID source prepared: trees=%d.%n",
                    extended.getTreeCount());
        }
        this.plaincraft$advanceGeneration();
        BiomeResultCache.advanceEpoch();
        this.plaincraft$compiledSource = compiled;
        BiomeSourceTopology.log(
                (InjectorBiomeSource) (Object) this,
                this.directDelegate,
                this.baseResolver,
                this.rootDelegate,
                this.plaincraft$directBaseEnabled,
                this.plaincraft$resultCacheEnabled,
                BiomeCompatibility.sanctuaryAvailable());
    }

    @Inject(method = "method_38109", at = @At("HEAD"), cancellable = true)
    private void plaincraft$sampleIndexed(
            int quartX,
            int quartY,
            int quartZ,
            class_6544.class_6552 sampler,
            CallbackInfoReturnable<class_6880<class_1959>> callback) {
        CompiledSource source = this.plaincraft$compiledSource;
        if (source == null || source.empty() || !source.enabled()) {
            return;
        }

        callback.setReturnValue(this.plaincraft$sampleIndexed(
                source, quartX, quartY, quartZ, sampler, null, false, null));
    }

    @Override
    public boolean plaincraft$supportsOpenCLBiomeBridge() {
        CompiledSource source = this.plaincraft$compiledSource;
        return this.plaincraft$openCLBridgeEnabled && source != null && source.enabled();
    }

    @Override
    public boolean plaincraft$supportsOpenCLBaseBiomeIds() {
        return this.plaincraft$supportsOpenCLBiomeBridge()
                && this.plaincraft$openCLBaseIdEnabled
                && this.plaincraft$baseParameters instanceof IExtendedParameterList<?>;
    }

    @Override
    public int plaincraft$openCLBaseTreeCount() {
        class_6544.class_6547<class_6880<class_1959>> parameters = this.plaincraft$baseParameters;
        if (!this.plaincraft$openCLBaseIdEnabled
                || !(parameters instanceof IExtendedParameterList<?> extended)) {
            return 0;
        }
        return extended.getTreeCount();
    }

    @Override
    public Object plaincraft$openCLBaseTree(int treeIndex) {
        class_6544.class_6547<class_6880<class_1959>> parameters = this.plaincraft$baseParameters;
        if (!this.plaincraft$openCLBaseIdEnabled
                || !(parameters instanceof IExtendedParameterList<?> extended)
                || treeIndex < 0
                || treeIndex >= extended.getTreeCount()) {
            return null;
        }
        return extended.getTree(treeIndex);
    }

    @Override
    public int plaincraft$openCLBaseTreeIndex(int quartX, int quartZ) {
        class_6544.class_6547<class_6880<class_1959>> parameters = this.plaincraft$baseParameters;
        if (!this.plaincraft$openCLBaseIdEnabled
                || !(parameters instanceof IExtendedParameterList<?> extended)) {
            return -1;
        }
        try {
            int treeIndex = extended.getUniqueness(quartX, 0, quartZ);
            if (treeIndex >= 0 && treeIndex < extended.getTreeCount()) {
                return treeIndex;
            }
            this.plaincraft$disableOpenCLBaseIds(
                    "TerraBlender returned invalid tree index " + treeIndex, quartX, quartZ);
        } catch (RuntimeException | LinkageError throwable) {
            BiomeOptimizerTelemetry.recordOpenCLBaseFault();
            this.plaincraft$disableOpenCLBaseIds(throwable.toString(), quartX, quartZ);
        }
        return -1;
    }

    @Override
    public class_6880<class_1959> plaincraft$resolveOpenCLBiome(
            int quartX,
            int quartY,
            int quartZ,
            class_6544.class_6552 sampler,
            class_6544.class_6553 point) {
        return this.plaincraft$resolveOpenCLResult(
                quartX, quartY, quartZ, sampler, point, null);
    }

    @Override
    public class_6880<class_1959> plaincraft$resolveOpenCLBiomeFromBase(
            int quartX,
            int quartY,
            int quartZ,
            class_6544.class_6552 sampler,
            class_6544.class_6553 point,
            int packedBaseBiomeId,
            class_6880<class_1959> baseBiome) {
        if (!this.plaincraft$openCLBaseIdEnabled || baseBiome == null) {
            return null;
        }

        try {
            boolean checkBase = this.plaincraft$openCLBaseIdParityPending
                    || BiomeOptimizerTelemetry.shouldCheckOpenCLBaseParity();
            this.plaincraft$openCLBaseIdParityPending = false;
            if (checkBase && !this.plaincraft$validateOpenCLBaseBiome(
                    quartX,
                    quartY,
                    quartZ,
                    sampler,
                    point,
                    packedBaseBiomeId,
                    baseBiome)) {
                this.plaincraft$disableOpenCLBaseIds(
                        "GPU base biome parity mismatch", quartX, quartZ);
                return null;
            }
            return this.plaincraft$resolveOpenCLResult(
                    quartX, quartY, quartZ, sampler, point, baseBiome);
        } catch (RuntimeException | LinkageError throwable) {
            BiomeOptimizerTelemetry.recordOpenCLBaseFault();
            this.plaincraft$disableOpenCLBaseIds(
                    throwable.toString(), quartX, quartZ);
            return null;
        }
    }

    @Unique
    private class_6880<class_1959> plaincraft$resolveOpenCLResult(
            int quartX,
            int quartY,
            int quartZ,
            class_6544.class_6552 sampler,
            class_6544.class_6553 point,
            class_6880<class_1959> baseBiome) {
        CompiledSource source = this.plaincraft$compiledSource;
        if (!this.plaincraft$openCLBridgeEnabled
                || source == null
                || !source.enabled()
                || point == null) {
            return null;
        }

        try {
            boolean checkParity = this.plaincraft$openCLParityPending
                    || BiomeOptimizerTelemetry.shouldCheckOpenCLParity();
            this.plaincraft$openCLParityPending = false;
            class_6880<class_1959> fastResult = this.plaincraft$sampleIndexed(
                    source, quartX, quartY, quartZ, sampler, point, true, baseBiome);
            if (!checkParity) {
                return fastResult;
            }
            class_6544.class_6553 referencePoint = sampler.method_40444(
                    quartX, quartY, quartZ);
            class_6880<class_1959> referenceBase = this.plaincraft$canonicalOpenCLBaseBiome(
                    sampler, referencePoint, quartX, quartY, quartZ);
            class_6880<class_1959> reference = this.plaincraft$referenceSample(
                    source, referenceBase, quartX, quartY, quartZ, referencePoint);
            boolean matched = fastResult == reference || fastResult.equals(reference);
            BiomeOptimizerTelemetry.recordOpenCLParity(matched);
            int mismatchStreak = this.plaincraft$recordOpenCLParityResult(matched);
            if (!matched) {
                this.plaincraft$logOpenCLParityMismatch(
                        quartX,
                        quartY,
                        quartZ,
                        point,
                        referencePoint,
                        fastResult,
                        reference,
                        mismatchStreak);
                if (mismatchStreak >= PLAINCRAFT_OPENCL_PARITY_DISABLE_STREAK) {
                    this.plaincraft$disableOpenCLBridge(
                            "repeated final biome parity mismatch", quartX, quartY, quartZ);
                }
                return reference;
            }
            return fastResult;
        } catch (RuntimeException | LinkageError throwable) {
            BiomeOptimizerTelemetry.recordOpenCLFault();
            this.plaincraft$disableOpenCLBridge(
                    throwable.toString(), quartX, quartY, quartZ);
            return null;
        }
    }

    @Unique
    private boolean plaincraft$validateOpenCLBaseBiome(
            int quartX,
            int quartY,
            int quartZ,
            class_6544.class_6552 sampler,
            class_6544.class_6553 point,
            int packedBaseBiomeId,
            class_6880<class_1959> baseBiome) {
        int blockX = class_5742.method_33101(quartX);
        int blockZ = class_5742.method_33101(quartZ);
        if (BiomeCompatibility.sanctuaryBiome(sampler, blockX, blockZ) != null) {
            BiomeOptimizerTelemetry.recordOpenCLBaseParity(true);
            return true;
        }
        class_6544.class_6547<class_6880<class_1959>> parameters = this.plaincraft$baseParameters;
        if (parameters == null) {
            BiomeOptimizerTelemetry.recordOpenCLBaseParity(false);
            return false;
        }
        class_6880<class_1959> reference = MultiNoiseBaseResolver.resolveCanonical(
                parameters, point, quartX, quartY, quartZ);
        boolean matched = baseBiome == reference || baseBiome.equals(reference);
        BiomeOptimizerTelemetry.recordOpenCLBaseParity(matched);
        if (!matched) {
            this.plaincraft$logOpenCLBaseMismatch(
                    quartX,
                    quartY,
                    quartZ,
                    point,
                    packedBaseBiomeId,
                    baseBiome,
                    reference);
        }
        return matched;
    }

    @Unique
    private class_6880<class_1959> plaincraft$canonicalOpenCLBaseBiome(
            class_6544.class_6552 sampler,
            class_6544.class_6553 point,
            int quartX,
            int quartY,
            int quartZ) {
        int blockX = class_5742.method_33101(quartX);
        int blockZ = class_5742.method_33101(quartZ);
        class_6880<class_1959> sanctuary = BiomeCompatibility.sanctuaryBiome(
                sampler, blockX, blockZ);
        if (sanctuary != null) {
            return sanctuary;
        }
        class_6544.class_6547<class_6880<class_1959>> parameters = this.plaincraft$baseParameters;
        if (parameters == null) {
            throw new IllegalStateException("OpenCL canonical base parameters are unavailable");
        }
        return MultiNoiseBaseResolver.resolveCanonical(
                parameters, point, quartX, quartY, quartZ);
    }

    @Unique
    private void plaincraft$logOpenCLBaseMismatch(
            int quartX,
            int quartY,
            int quartZ,
            class_6544.class_6553 point,
            int packedBaseBiomeId,
            class_6880<class_1959> gpuBiome,
            class_6880<class_1959> cpuBiome) {
        int gpuTreeIndex = packedBaseBiomeId >>> 24;
        int gpuNodeIndex = packedBaseBiomeId & 0x00FF_FFFF;
        int cpuTreeIndex = -1;
        Object terraBlenderRegion = "unavailable";
        class_6544.class_6547<class_6880<class_1959>> parameters = this.plaincraft$baseParameters;
        if (parameters instanceof IExtendedParameterList<?> extended) {
            cpuTreeIndex = extended.getUniqueness(quartX, 0, quartZ);
            if (cpuTreeIndex >= 0 && cpuTreeIndex < extended.getTreeCount()) {
                terraBlenderRegion = extended.getRegion(cpuTreeIndex);
            }
        }
        DiagnosticLog.errorf(
                "[PlainCraft Biome Optimizer] OpenCL base mismatch details: "
                        + "quart=%d,%d,%d, gpuBiome=%s, cpuBiome=%s, packed=0x%08X, "
                        + "gpuTree=%d, gpuNode=%d, cpuTree=%d, terraBlenderRegion=%s, "
                        + "climate=[temperature=%d,humidity=%d,continentalness=%d,"
                        + "erosion=%d,depth=%d,weirdness=%d].%n",
                quartX,
                quartY,
                quartZ,
                plaincraft$biomeName(gpuBiome),
                plaincraft$biomeName(cpuBiome),
                packedBaseBiomeId,
                gpuTreeIndex,
                gpuNodeIndex,
                cpuTreeIndex,
                terraBlenderRegion,
                point.comp_112(),
                point.comp_113(),
                point.comp_114(),
                point.comp_115(),
                point.comp_116(),
                point.comp_117());
    }

    @Unique
    private static String plaincraft$biomeName(class_6880<class_1959> biome) {
        return biome.method_40230().map(Object::toString).orElseGet(biome::toString);
    }

    @Unique
    private class_6880<class_1959> plaincraft$sampleIndexed(
            CompiledSource source,
            int quartX,
            int quartY,
            int quartZ,
            class_6544.class_6552 sampler,
            class_6544.class_6553 providedPoint,
            boolean openCLPoint,
            class_6880<class_1959> providedBaseBiome) {

        long timingStart = BiomeOptimizerTelemetry.beginCall();
        long lookupGeneration = this.plaincraft$sourceGeneration;
        class_6880<class_1959> cached = null;
        int cacheOutcome = BiomeOptimizerTelemetry.CACHE_BYPASS;
        if (!openCLPoint && this.plaincraft$resultCacheEnabled) {
            cached = this.plaincraft$getCached(
                    sampler, lookupGeneration, quartX, quartY, quartZ);
            if (cached == null) {
                cacheOutcome = BiomeOptimizerTelemetry.CACHE_MISS;
            } else {
                cacheOutcome = BiomeOptimizerTelemetry.CACHE_HIT;
                boolean checkCache = this.plaincraft$cacheParityPending
                        || BiomeOptimizerTelemetry.shouldCheckCacheParity();
                this.plaincraft$cacheParityPending = false;
                if (!checkCache) {
                    BiomeOptimizerTelemetry.finishCachedCall(timingStart);
                    return cached;
                }
            }
        }

        int blockX = class_5742.method_33101(quartX);
        int blockY = class_5742.method_33101(quartY);
        int blockZ = class_5742.method_33101(quartZ);
        SamplingScratch scratch = SamplingScratch.acquire(blockX, blockY, blockZ);
        class_6544.class_6553 point;
        if (providedPoint != null) {
            point = providedPoint;
            BiomeOptimizerTelemetry.recordOpenCLPointReuse();
        } else {
            BiomePointBridge.State inherited = BiomePointBridge.current(
                    sampler, quartX, quartY, quartZ);
            if (inherited != null) {
                point = inherited.point();
                BiomeOptimizerTelemetry.recordNestedPointReuse();
            } else {
                point = sampler.method_40444(quartX, quartY, quartZ);
                BiomeOptimizerTelemetry.recordPointComputation();
            }
        }

        class_6880<class_1959> baseBiome;
        if (providedBaseBiome != null) {
            class_6880<class_1959> sanctuary = BiomeCompatibility.sanctuaryBiome(
                    sampler, blockX, blockZ);
            if (sanctuary != null) {
                baseBiome = sanctuary;
                scratch.setBaseRoute(BiomeOptimizerTelemetry.BASE_ROUTE_SANCTUARY);
            } else {
                baseBiome = providedBaseBiome;
                scratch.setBaseRoute(BiomeOptimizerTelemetry.BASE_ROUTE_OPENCL);
            }
        } else {
            baseBiome = this.plaincraft$resolveBaseBiome(
                    sampler,
                    point,
                    quartX,
                    quartY,
                    quartZ,
                    blockX,
                    blockZ,
                    scratch,
                    openCLPoint);
        }
        class_6880<class_1959> biome = baseBiome;
        class_5321<Region> currentRegion = null;
        boolean regionComputed = false;
        boolean forced = false;
        int partialCandidateCount = 0;

        for (CompiledSource.ForceRule rule : source.forceRules()) {
            if (rule.parameters().needsRegion() && !regionComputed) {
                currentRegion = this.regionManager.getRegion(scratch.context(), baseBiome);
                regionComputed = true;
            }
            if (rule.parameters().matches(scratch, point, currentRegion)) {
                biome = rule.injector().biome();
                forced = true;
                break;
            }
        }

        if (!forced) {
            for (CompiledSource.AlternateRule rule : source.alternateRules()) {
                if (rule.parameters().needsRegion() && !regionComputed) {
                    currentRegion = this.regionManager.getRegion(scratch.context(), baseBiome);
                    regionComputed = true;
                }
                if (rule.parameters().matches(scratch, point, currentRegion)) {
                    biome = rule.injector().points().method_39529(point);
                    break;
                }
            }

            CompiledSource.PartialRule[] partialRules = source.partialRules(biome);
            partialCandidateCount = partialRules.length;
            for (CompiledSource.PartialRule rule : partialRules) {
                if (rule.parameters().needsRegion() && !regionComputed) {
                    currentRegion = this.regionManager.getRegion(scratch.context(), baseBiome);
                    regionComputed = true;
                }
                if (rule.parameters().matches(scratch, point, currentRegion)) {
                    biome = rule.injector().replacement();
                    break;
                }
            }

            CompiledSource.FullRule[] fullRules = source.fullRules(biome);
            if (fullRules.length != 0) {
                biome = fullRules[0].injector().replacement();
            }
        }

        class_6880<class_1959> result = this.plaincraft$validateIfNeeded(
                source, baseBiome, biome, quartX, quartY, quartZ, point);
        result = this.plaincraft$completeCache(
                cached,
                cacheOutcome,
                lookupGeneration,
                sampler,
                quartX,
                quartY,
                quartZ,
                result);
        BiomeOptimizerTelemetry.finishComputedCall(
                timingStart,
                partialCandidateCount,
                regionComputed,
                scratch.densityEvaluations(),
                scratch.baseRoute(),
                cacheOutcome);
        return result;
    }

    @Unique
    private void plaincraft$disableOpenCLBridge(
            String reason, int quartX, int quartY, int quartZ) {
        boolean disabled;
        synchronized (this) {
            disabled = this.plaincraft$openCLBridgeEnabled;
            if (disabled) {
                this.plaincraft$openCLBridgeEnabled = false;
                this.plaincraft$openCLParityPending = false;
                this.plaincraft$openCLBaseIdEnabled = false;
                this.plaincraft$openCLBaseIdParityPending = false;
                this.plaincraft$openCLParityMismatchStreak = 0;
            }
        }
        if (disabled) {
            BiomeOptimizerTelemetry.recordOpenCLDisabled();
            DiagnosticLog.errorf(
                    "[PlainCraft Biome Optimizer] OpenCL climate bridge disabled at quart %d,%d,%d: %s.%n",
                    quartX, quartY, quartZ, reason);
        }
    }

    @Unique
    private int plaincraft$recordOpenCLParityResult(boolean matched) {
        synchronized (this) {
            if (matched) {
                this.plaincraft$openCLParityMismatchStreak = 0;
            } else if (this.plaincraft$openCLParityMismatchStreak
                    < PLAINCRAFT_OPENCL_PARITY_DISABLE_STREAK) {
                this.plaincraft$openCLParityMismatchStreak++;
            }
            return this.plaincraft$openCLParityMismatchStreak;
        }
    }

    @Unique
    private void plaincraft$logOpenCLParityMismatch(
            int quartX,
            int quartY,
            int quartZ,
            class_6544.class_6553 gpuPoint,
            class_6544.class_6553 cpuPoint,
            class_6880<class_1959> fastBiome,
            class_6880<class_1959> referenceBiome,
            int mismatchStreak) {
        DiagnosticLog.errorf(
                "[PlainCraft Biome Optimizer] OpenCL local parity fallback: "
                        + "quart=%d,%d,%d, fastBiome=%s, referenceBiome=%s, streak=%d/%d, "
                        + "gpuClimate=[%d,%d,%d,%d,%d,%d], cpuClimate=[%d,%d,%d,%d,%d,%d].%n",
                quartX,
                quartY,
                quartZ,
                plaincraft$biomeName(fastBiome),
                plaincraft$biomeName(referenceBiome),
                mismatchStreak,
                PLAINCRAFT_OPENCL_PARITY_DISABLE_STREAK,
                gpuPoint.comp_112(),
                gpuPoint.comp_113(),
                gpuPoint.comp_114(),
                gpuPoint.comp_115(),
                gpuPoint.comp_116(),
                gpuPoint.comp_117(),
                cpuPoint.comp_112(),
                cpuPoint.comp_113(),
                cpuPoint.comp_114(),
                cpuPoint.comp_115(),
                cpuPoint.comp_116(),
                cpuPoint.comp_117());
    }

    @Unique
    private void plaincraft$disableOpenCLBaseIds(
            String reason, int quartX, int quartZ) {
        boolean disabled;
        synchronized (this) {
            disabled = this.plaincraft$openCLBaseIdEnabled;
            if (disabled) {
                this.plaincraft$openCLBaseIdEnabled = false;
                this.plaincraft$openCLBaseIdParityPending = false;
            }
        }
        if (disabled) {
            BiomeOptimizerTelemetry.recordOpenCLBaseDisabled();
            DiagnosticLog.errorf(
                    "[PlainCraft Biome Optimizer] OpenCL base biome IDs disabled at quart %d,%d: %s.%n",
                    quartX, quartZ, reason);
        }
    }

    @Unique
    @SuppressWarnings("unchecked")
    private class_6880<class_1959> plaincraft$getCached(
            class_6544.class_6552 sampler,
            long generation,
            int quartX,
            int quartY,
            int quartZ) {
        return (class_6880<class_1959>) BiomeResultCache.get(
                this, sampler, generation, quartX, quartY, quartZ);
    }

    @Unique
    private class_6880<class_1959> plaincraft$completeCache(
            class_6880<class_1959> cached,
            int cacheOutcome,
            long lookupGeneration,
            class_6544.class_6552 sampler,
            int quartX,
            int quartY,
            int quartZ,
            class_6880<class_1959> computed) {
        long currentGeneration = this.plaincraft$sourceGeneration;
        if (cacheOutcome == BiomeOptimizerTelemetry.CACHE_HIT) {
            if (!this.plaincraft$resultCacheEnabled || currentGeneration != lookupGeneration) {
                if (this.plaincraft$resultCacheEnabled) {
                    BiomeResultCache.put(
                            this, sampler, currentGeneration, quartX, quartY, quartZ, computed);
                }
                return computed;
            }
            boolean matched = cached == computed || cached.equals(computed);
            BiomeOptimizerTelemetry.recordCacheParity(matched);
            if (!matched) {
                this.plaincraft$disableResultCache(quartX, quartY, quartZ);
                return computed;
            }
            return cached;
        }
        if (cacheOutcome == BiomeOptimizerTelemetry.CACHE_MISS
                && this.plaincraft$resultCacheEnabled) {
            BiomeResultCache.put(
                    this,
                    sampler,
                    this.plaincraft$sourceGeneration,
                    quartX,
                    quartY,
                    quartZ,
                    computed);
        }
        return computed;
    }

    @Unique
    private class_6880<class_1959> plaincraft$resolveBaseBiome(
            class_6544.class_6552 sampler,
            class_6544.class_6553 point,
            int quartX,
            int quartY,
            int quartZ,
            int blockX,
            int blockZ,
            SamplingScratch scratch,
            boolean deterministic) {
        class_6544.class_6547<class_6880<class_1959>> parameters = this.plaincraft$baseParameters;
        if (this.plaincraft$directBaseEnabled && parameters != null) {
            try {
                class_6880<class_1959> sanctuary = BiomeCompatibility.sanctuaryBiome(
                        sampler, blockX, blockZ);
                class_6880<class_1959> direct;
                int directRoute;
                if (sanctuary != null) {
                    direct = sanctuary;
                    directRoute = BiomeOptimizerTelemetry.BASE_ROUTE_SANCTUARY;
                } else {
                    direct = deterministic
                            ? MultiNoiseBaseResolver.resolveCanonical(
                                    parameters, point, quartX, quartY, quartZ)
                            : MultiNoiseBaseResolver.resolve(
                                    parameters, point, quartX, quartY, quartZ);
                    directRoute = BiomeOptimizerTelemetry.BASE_ROUTE_DIRECT;
                }

                boolean checkBase = !deterministic
                        && (this.plaincraft$baseParityPending
                                || BiomeOptimizerTelemetry.shouldCheckBaseParity());
                if (!deterministic) {
                    this.plaincraft$baseParityPending = false;
                }
                if (!checkBase) {
                    scratch.setBaseRoute(directRoute);
                    return direct;
                }

                class_6880<class_1959> reference = this.plaincraft$delegateBaseBiome(
                        sampler, point, quartX, quartY, quartZ);
                boolean matched = direct == reference || direct.equals(reference);
                BiomeOptimizerTelemetry.recordBaseParity(matched);
                if (matched) {
                    scratch.setBaseRoute(directRoute);
                    return direct;
                }
                this.plaincraft$disableDirectResolver(
                        "parity mismatch", quartX, quartY, quartZ);
                scratch.setBaseRoute(BiomeOptimizerTelemetry.BASE_ROUTE_DELEGATED);
                return reference;
            } catch (RuntimeException | LinkageError throwable) {
                BiomeOptimizerTelemetry.recordDirectFault();
                this.plaincraft$disableDirectResolver(
                        throwable.toString(), quartX, quartY, quartZ);
            }
        }

        scratch.setBaseRoute(BiomeOptimizerTelemetry.BASE_ROUTE_DELEGATED);
        return this.plaincraft$delegateBaseBiome(sampler, point, quartX, quartY, quartZ);
    }

    @Unique
    private class_6880<class_1959> plaincraft$delegateBaseBiome(
            class_6544.class_6552 sampler,
            class_6544.class_6553 point,
            int quartX,
            int quartY,
            int quartZ) {
        int bridgeDepth = BiomePointBridge.enter(
                this, sampler, quartX, quartY, quartZ, point);
        BiomeOptimizerTelemetry.recordBridgeDepth(bridgeDepth);
        try {
            return this.baseResolver.method_38109(quartX, quartY, quartZ, sampler);
        } finally {
            if (!BiomePointBridge.exit(this)) {
                BiomeOptimizerTelemetry.recordBridgeExitMismatch();
            }
        }
    }

    @Unique
    private void plaincraft$disableDirectResolver(
            String reason, int quartX, int quartY, int quartZ) {
        boolean disabled;
        synchronized (this) {
            disabled = this.plaincraft$directBaseEnabled;
            if (disabled) {
                this.plaincraft$directBaseEnabled = false;
                this.plaincraft$baseParityPending = false;
                this.plaincraft$advanceGeneration();
            }
        }
        if (disabled) {
            BiomeOptimizerTelemetry.recordDirectDisabled();
            DiagnosticLog.errorf(
                    "[PlainCraft Biome Optimizer] Direct base resolver disabled at quart %d,%d,%d: %s.%n",
                    quartX, quartY, quartZ, reason);
        }
    }

    @Unique
    private void plaincraft$disableResultCache(int quartX, int quartY, int quartZ) {
        boolean disabled;
        synchronized (this) {
            disabled = this.plaincraft$resultCacheEnabled;
            if (disabled) {
                this.plaincraft$resultCacheEnabled = false;
                this.plaincraft$cacheParityPending = false;
                this.plaincraft$advanceGeneration();
            }
        }
        if (disabled) {
            BiomeOptimizerTelemetry.recordCacheDisabled();
            DiagnosticLog.errorf(
                    "[PlainCraft Biome Optimizer] Result cache mismatch at quart %d,%d,%d; "
                            + "disabling only the coordinate cache for this biome source.%n",
                    quartX, quartY, quartZ);
        }
    }

    @Unique
    private synchronized long plaincraft$advanceGeneration() {
        long next = this.plaincraft$sourceGeneration + 1L;
        if (next == 0L) {
            next = 1L;
        }
        this.plaincraft$sourceGeneration = next;
        this.plaincraft$cacheParityPending = this.plaincraft$resultCacheEnabled;
        return next;
    }

    @Unique
    private class_6880<class_1959> plaincraft$validateIfNeeded(
            CompiledSource source,
            class_6880<class_1959> baseBiome,
            class_6880<class_1959> fastResult,
            int quartX,
            int quartY,
            int quartZ,
            class_6544.class_6553 point) {
        if (!BiomeOptimizerTelemetry.shouldCheckParity()) {
            return fastResult;
        }
        class_6880<class_1959> reference = this.plaincraft$referenceSample(
                source, baseBiome, quartX, quartY, quartZ, point);
        boolean matched = fastResult == reference || fastResult.equals(reference);
        BiomeOptimizerTelemetry.recordParity(matched);
        if (!matched) {
            source.disable();
            DiagnosticLog.errorf(
                    "[PlainCraft Biome Optimizer] Fast-path mismatch at quart %d,%d,%d; "
                            + "disabling optimizer for this biome source.%n",
                    quartX, quartY, quartZ);
            return reference;
        }
        return fastResult;
    }

    @Unique
    private class_6880<class_1959> plaincraft$referenceSample(
            CompiledSource source,
            class_6880<class_1959> baseBiome,
            int quartX,
            int quartY,
            int quartZ,
            class_6544.class_6553 point) {
        SimpleContext context = SimpleContext.of(
                class_5742.method_33101(quartX),
                class_5742.method_33101(quartY),
                class_5742.method_33101(quartZ));
        HashMap<class_6910, Double> densities = new HashMap<>();
        class_5321<Region> currentRegion = this.regionManager.getRegion(context, baseBiome);
        class_6880<class_1959> biome = baseBiome;

        for (CompiledSource.ForceRule rule : source.forceRules()) {
            ForcePlacement injector = rule.injector();
            if (injector.matches(context, point, densities, currentRegion)) {
                return injector.biome();
            }
        }
        for (CompiledSource.AlternateRule rule : source.alternateRules()) {
            DispatchAlternateLayout injector = rule.injector();
            if (injector.matches(context, point, densities, currentRegion)) {
                biome = injector.points().method_39529(point);
                break;
            }
        }
        for (CompiledSource.PartialRule rule : source.allPartialRules()) {
            ReplacePartially injector = rule.injector();
            if (injector.matches(context, point, densities, biome, currentRegion)) {
                biome = injector.replacement();
                break;
            }
        }
        for (CompiledSource.FullRule rule : source.allFullRules()) {
            ReplaceFully injector = rule.injector();
            if (injector.targets().method_40241(biome)) {
                return injector.replacement();
            }
        }
        return biome;
    }
}
