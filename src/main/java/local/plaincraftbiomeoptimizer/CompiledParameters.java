package local.plaincraftbiomeoptimizer;

import com.mojang.datafixers.util.Either;
import dev.worldgen.lithostitched.api.worldgen.biomeinjector.BiomeInjector;
import dev.worldgen.lithostitched.impl.worldgen.biomeinjector.internal.ParameterMap;
import dev.worldgen.lithostitched.impl.worldgen.biomeinjector.region.Region;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import local.plaincraftbiomeoptimizer.mixin.ParameterMapAccessor;
import net.minecraft.class_5321;
import net.minecraft.class_6497;
import net.minecraft.class_6544;
import net.minecraft.class_6910;

public final class CompiledParameters {
    private static final byte DENSITY_FUNCTION = -1;

    private final byte[] kinds;
    private final class_6910[] densityFunctions;
    private final double[] minimums;
    private final double[] maximums;
    private final long[] minimumClimateUnits;
    private final long[] maximumClimateUnits;
    private final boolean[] integerClimateSafe;
    private final class_5321<Region> region;

    private CompiledParameters(
            byte[] kinds,
            class_6910[] densityFunctions,
            double[] minimums,
            double[] maximums,
            long[] minimumClimateUnits,
            long[] maximumClimateUnits,
            boolean[] integerClimateSafe,
            class_5321<Region> region) {
        this.kinds = kinds;
        this.densityFunctions = densityFunctions;
        this.minimums = minimums;
        this.maximums = maximums;
        this.minimumClimateUnits = minimumClimateUnits;
        this.maximumClimateUnits = maximumClimateUnits;
        this.integerClimateSafe = integerClimateSafe;
        this.region = region;
    }

    public static CompiledParameters compile(ParameterMap parameters) {
        ParameterMapAccessor accessor = (ParameterMapAccessor) (Object) parameters;
        Map<Either<BiomeInjector.ClimateParameter, class_6910>, class_6497<Double>> source =
                accessor.plaincraft$getParameters();
        List<Map.Entry<Either<BiomeInjector.ClimateParameter, class_6910>, class_6497<Double>>> ordered =
                new ArrayList<>(source.entrySet());
        ordered.sort(CompiledParameters::compareEvaluationCost);
        byte[] kinds = new byte[source.size()];
        class_6910[] densityFunctions = new class_6910[source.size()];
        double[] minimums = new double[source.size()];
        double[] maximums = new double[source.size()];
        long[] minimumClimateUnits = new long[source.size()];
        long[] maximumClimateUnits = new long[source.size()];
        boolean[] integerClimateSafe = new boolean[source.size()];
        int index = 0;
        for (Map.Entry<Either<BiomeInjector.ClimateParameter, class_6910>, class_6497<Double>> entry
                : ordered) {
            Optional<BiomeInjector.ClimateParameter> climate = entry.getKey().left();
            if (climate.isPresent()) {
                kinds[index] = (byte) climate.get().ordinal();
            } else {
                kinds[index] = DENSITY_FUNCTION;
                densityFunctions[index] = entry.getKey().right().orElseThrow();
            }
            class_6497<Double> range = entry.getValue();
            minimums[index] = range.comp_1();
            maximums[index] = range.comp_2();
            if (climate.isPresent()
                    && Double.isFinite(minimums[index])
                    && Double.isFinite(maximums[index])) {
                minimumClimateUnits[index] = lowerClimateUnit(minimums[index]);
                maximumClimateUnits[index] = upperClimateUnit(maximums[index]);
                integerClimateSafe[index] = true;
            }
            index++;
        }
        return new CompiledParameters(
                kinds,
                densityFunctions,
                minimums,
                maximums,
                minimumClimateUnits,
                maximumClimateUnits,
                integerClimateSafe,
                accessor.plaincraft$getRegion().orElse(null));
    }

    private static int compareEvaluationCost(
            Map.Entry<Either<BiomeInjector.ClimateParameter, class_6910>, class_6497<Double>> left,
            Map.Entry<Either<BiomeInjector.ClimateParameter, class_6910>, class_6497<Double>> right) {
        Optional<BiomeInjector.ClimateParameter> leftClimate = left.getKey().left();
        Optional<BiomeInjector.ClimateParameter> rightClimate = right.getKey().left();
        if (leftClimate.isPresent() != rightClimate.isPresent()) {
            return leftClimate.isPresent() ? -1 : 1;
        }
        if (leftClimate.isEmpty()) {
            return 0;
        }
        class_6497<Double> leftRange = left.getValue();
        class_6497<Double> rightRange = right.getValue();
        int widthOrder = Double.compare(
                leftRange.comp_2() - leftRange.comp_1(),
                rightRange.comp_2() - rightRange.comp_1());
        if (widthOrder != 0) {
            return widthOrder;
        }
        return Integer.compare(leftClimate.orElseThrow().ordinal(), rightClimate.orElseThrow().ordinal());
    }

    public boolean needsRegion() {
        return this.region != null;
    }

    public boolean matches(
            SamplingScratch scratch,
            class_6544.class_6553 point,
            class_5321<Region> currentRegion) {
        if (this.region != null && !this.region.equals(currentRegion)) {
            return false;
        }
        for (int index = 0; index < this.kinds.length; index++) {
            if (this.kinds[index] == DENSITY_FUNCTION) {
                double value = scratch.density(this.densityFunctions[index]);
                if (value < this.minimums[index] || value > this.maximums[index]) {
                    return false;
                }
            } else if (this.integerClimateSafe[index]) {
                long value = climateUnit(this.kinds[index], point);
                if (value < this.minimumClimateUnits[index]
                        || value > this.maximumClimateUnits[index]) {
                    return false;
                }
            } else {
                double value = climateUnit(this.kinds[index], point) / 10000.0;
                if (value < this.minimums[index] || value > this.maximums[index]) {
                    return false;
                }
            }
        }
        return true;
    }

    private static long climateUnit(byte kind, class_6544.class_6553 point) {
        return switch (kind) {
            case 0 -> point.comp_114();
            case 1 -> point.comp_115();
            case 2 -> point.comp_117();
            case 3 -> point.comp_113();
            case 4 -> point.comp_112();
            case 5 -> point.comp_116();
            default -> throw new IllegalStateException("Unknown climate parameter ordinal: " + kind);
        };
    }

    static long lowerClimateUnit(double minimum) {
        long candidate = clampClimateUnit(Math.ceil(minimum * 10000.0));
        while (candidate > Long.MIN_VALUE && (candidate - 1L) / 10000.0 >= minimum) {
            candidate--;
        }
        while (candidate < Long.MAX_VALUE && candidate / 10000.0 < minimum) {
            candidate++;
        }
        return candidate;
    }

    static long upperClimateUnit(double maximum) {
        long candidate = clampClimateUnit(Math.floor(maximum * 10000.0));
        while (candidate < Long.MAX_VALUE && (candidate + 1L) / 10000.0 <= maximum) {
            candidate++;
        }
        while (candidate > Long.MIN_VALUE && candidate / 10000.0 > maximum) {
            candidate--;
        }
        return candidate;
    }

    private static long clampClimateUnit(double value) {
        if (value <= Long.MIN_VALUE) {
            return Long.MIN_VALUE;
        }
        if (value >= Long.MAX_VALUE) {
            return Long.MAX_VALUE;
        }
        return (long) value;
    }
}
