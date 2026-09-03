package local.plaincraftbiomeoptimizer;

import com.mojang.serialization.MapCodec;
import dev.worldgen.lithostitched.api.worldgen.biomeinjector.BiomeInjector;
import dev.worldgen.lithostitched.impl.worldgen.biomeinjector.DispatchAlternateLayout;
import dev.worldgen.lithostitched.impl.worldgen.biomeinjector.ForcePlacement;
import dev.worldgen.lithostitched.impl.worldgen.biomeinjector.ReplaceFully;
import dev.worldgen.lithostitched.impl.worldgen.biomeinjector.ReplacePartially;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.LongAdder;
import net.minecraft.class_1959;
import net.minecraft.class_6880;

public final class CompiledSource {
    private static final PartialRule[] NO_PARTIAL_RULES = new PartialRule[0];
    private static final FullRule[] NO_FULL_RULES = new FullRule[0];
    private static final LongAdder RULE_CACHE_HITS = new LongAdder();
    private static final LongAdder RULE_CACHE_MISSES = new LongAdder();

    private final ForceRule[] forceRules;
    private final AlternateRule[] alternateRules;
    private final PartialRule[] partialRules;
    private final FullRule[] fullRules;
    private final ConcurrentHashMap<class_6880<class_1959>, PartialRule[]> partialsByBiome =
            new ConcurrentHashMap<>();
    private final ConcurrentHashMap<class_6880<class_1959>, FullRule[]> fullByBiome =
            new ConcurrentHashMap<>();
    private final AtomicBoolean enabled = new AtomicBoolean(true);
    private final ThreadLocal<RuleCache> ruleCache = ThreadLocal.withInitial(RuleCache::new);

    private CompiledSource(
            ForceRule[] forceRules,
            AlternateRule[] alternateRules,
            PartialRule[] partialRules,
            FullRule[] fullRules) {
        this.forceRules = forceRules;
        this.alternateRules = alternateRules;
        this.partialRules = partialRules;
        this.fullRules = fullRules;
    }

    public static CompiledSource compile(
            Map<MapCodec<? extends BiomeInjector>, List<BiomeInjector>> injectorsByType) {
        ForceRule[] forces = typed(injectorsByType, ForcePlacement.CODEC, ForcePlacement.class).stream()
                .map(injector -> new ForceRule(injector, CompiledParameters.compile(injector.parameters())))
                .toArray(ForceRule[]::new);
        AlternateRule[] alternates = typed(
                        injectorsByType, DispatchAlternateLayout.CODEC, DispatchAlternateLayout.class)
                .stream()
                .map(injector -> new AlternateRule(
                        injector, CompiledParameters.compile(injector.parameters())))
                .toArray(AlternateRule[]::new);
        PartialRule[] partials = typed(
                        injectorsByType, ReplacePartially.CODEC, ReplacePartially.class)
                .stream()
                .map(injector -> new PartialRule(
                        injector, CompiledParameters.compile(injector.parameters())))
                .toArray(PartialRule[]::new);
        FullRule[] full = typed(injectorsByType, ReplaceFully.CODEC, ReplaceFully.class).stream()
                .map(FullRule::new)
                .toArray(FullRule[]::new);
        CompiledSource compiled = new CompiledSource(forces, alternates, partials, full);
        BiomeOptimizerTelemetry.recordCompilation(
                forces.length, alternates.length, partials.length, full.length);
        return compiled;
    }

    private static <T extends BiomeInjector> List<T> typed(
            Map<MapCodec<? extends BiomeInjector>, List<BiomeInjector>> source,
            MapCodec<? extends BiomeInjector> codec,
            Class<T> type) {
        return source.getOrDefault(codec, List.of()).stream().map(type::cast).toList();
    }

    public boolean enabled() {
        return this.enabled.get();
    }

    public void disable() {
        this.enabled.set(false);
    }

    public boolean empty() {
        return this.forceRules.length == 0
                && this.alternateRules.length == 0
                && this.partialRules.length == 0
                && this.fullRules.length == 0;
    }

    public ForceRule[] forceRules() {
        return this.forceRules;
    }

    public AlternateRule[] alternateRules() {
        return this.alternateRules;
    }

    public PartialRule[] allPartialRules() {
        return this.partialRules;
    }

    public FullRule[] allFullRules() {
        return this.fullRules;
    }

    public PartialRule[] partialRules(class_6880<class_1959> biome) {
        if (this.partialRules.length == 0) {
            return NO_PARTIAL_RULES;
        }
        RuleCache cache = this.ruleCache.get();
        if (cache.partialBiome == biome) {
            RULE_CACHE_HITS.increment();
            return cache.partialRules;
        }
        PartialRule[] rules = this.partialsByBiome.computeIfAbsent(biome, this::findPartialRules);
        cache.partialBiome = biome;
        cache.partialRules = rules;
        RULE_CACHE_MISSES.increment();
        return rules;
    }

    public FullRule[] fullRules(class_6880<class_1959> biome) {
        if (this.fullRules.length == 0) {
            return NO_FULL_RULES;
        }
        RuleCache cache = this.ruleCache.get();
        if (cache.fullBiome == biome) {
            RULE_CACHE_HITS.increment();
            return cache.fullRules;
        }
        FullRule[] rules = this.fullByBiome.computeIfAbsent(biome, this::findFullRules);
        cache.fullBiome = biome;
        cache.fullRules = rules;
        RULE_CACHE_MISSES.increment();
        return rules;
    }

    public static void resetLookupTelemetry() {
        RULE_CACHE_HITS.reset();
        RULE_CACHE_MISSES.reset();
    }

    public static void logLookupTelemetry() {
        long hits = RULE_CACHE_HITS.sum();
        long misses = RULE_CACHE_MISSES.sum();
        long lookups = hits + misses;
        double hitPercent = lookups == 0L ? 0.0 : 100.0 * hits / lookups;
        DiagnosticLog.infof(
                "[PlainCraft Biome Optimizer] Rule-array thread cache: hits=%d, misses=%d, hit=%.2f%%.%n",
                hits, misses, hitPercent);
    }

    private PartialRule[] findPartialRules(class_6880<class_1959> biome) {
        int count = 0;
        for (PartialRule rule : this.partialRules) {
            if (rule.injector().targets().method_40241(biome)) {
                count++;
            }
        }
        if (count == 0) {
            return NO_PARTIAL_RULES;
        }
        PartialRule[] matches = new PartialRule[count];
        int index = 0;
        for (PartialRule rule : this.partialRules) {
            if (rule.injector().targets().method_40241(biome)) {
                matches[index++] = rule;
            }
        }
        return matches;
    }

    private FullRule[] findFullRules(class_6880<class_1959> biome) {
        int count = 0;
        for (FullRule rule : this.fullRules) {
            if (rule.injector().targets().method_40241(biome)) {
                count++;
            }
        }
        if (count == 0) {
            return NO_FULL_RULES;
        }
        FullRule[] matches = new FullRule[count];
        int index = 0;
        for (FullRule rule : this.fullRules) {
            if (rule.injector().targets().method_40241(biome)) {
                matches[index++] = rule;
            }
        }
        return matches;
    }

    public record ForceRule(ForcePlacement injector, CompiledParameters parameters) {
    }

    public record AlternateRule(DispatchAlternateLayout injector, CompiledParameters parameters) {
    }

    public record PartialRule(ReplacePartially injector, CompiledParameters parameters) {
    }

    public record FullRule(ReplaceFully injector) {
    }

    private static final class RuleCache {
        private class_6880<class_1959> partialBiome;
        private PartialRule[] partialRules = NO_PARTIAL_RULES;
        private class_6880<class_1959> fullBiome;
        private FullRule[] fullRules = NO_FULL_RULES;
    }
}
