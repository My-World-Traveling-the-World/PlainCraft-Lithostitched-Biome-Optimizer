package local.plaincraftbiomeoptimizer;

import java.util.Arrays;
import net.minecraft.class_6910;

public final class SamplingScratch {
    private static final ThreadLocal<SamplingScratch> LOCAL = ThreadLocal.withInitial(SamplingScratch::new);

    private final MutableDensityContext context = new MutableDensityContext();
    private class_6910[] densityFunctions = new class_6910[8];
    private double[] densityValues = new double[8];
    private int densityCount;
    private int densityEvaluations;
    private int baseRoute;

    private SamplingScratch() {
    }

    public static SamplingScratch acquire(int blockX, int blockY, int blockZ) {
        SamplingScratch scratch = LOCAL.get();
        scratch.context.set(blockX, blockY, blockZ);
        scratch.densityCount = 0;
        scratch.densityEvaluations = 0;
        scratch.baseRoute = BiomeOptimizerTelemetry.BASE_ROUTE_DELEGATED;
        return scratch;
    }

    public class_6910.class_6912 context() {
        return this.context;
    }

    public double density(class_6910 function) {
        for (int index = 0; index < this.densityCount; index++) {
            if (this.densityFunctions[index] == function) {
                return this.densityValues[index];
            }
        }
        if (this.densityCount == this.densityFunctions.length) {
            int newLength = this.densityFunctions.length << 1;
            this.densityFunctions = Arrays.copyOf(this.densityFunctions, newLength);
            this.densityValues = Arrays.copyOf(this.densityValues, newLength);
        }
        double value = function.method_40464(this.context);
        this.densityFunctions[this.densityCount] = function;
        this.densityValues[this.densityCount] = value;
        this.densityCount++;
        this.densityEvaluations++;
        return value;
    }

    public int densityEvaluations() {
        return this.densityEvaluations;
    }

    public void setBaseRoute(int route) {
        this.baseRoute = route;
    }

    public int baseRoute() {
        return this.baseRoute;
    }
}
