package local.plaincraftbiomeoptimizer;

import com.mojang.datafixers.util.Either;
import dev.worldgen.lithostitched.impl.worldgen.biomeinjector.internal.InjectorBiomeSource;
import dev.worldgen.lithostitched.mixin.common.MultiNoiseBiomeSourceAccessor;
import java.util.Optional;
import net.minecraft.class_1959;
import net.minecraft.class_1966;
import net.minecraft.class_4766;
import net.minecraft.class_6544;
import net.minecraft.class_6780;
import net.minecraft.class_6880;
import net.minecraft.class_8197;
import terrablender.worldgen.IExtendedParameterList;

public final class BiomeSourceTopology {
    private BiomeSourceTopology() {
    }

    public static void log(
            InjectorBiomeSource source,
            class_1966 directDelegate,
            class_6780 baseResolver,
            class_1966 rootDelegate,
            boolean directBaseResolver,
            boolean resultCache,
            boolean sanctuaryCompatibility) {
        int nestedInjectors = 0;
        class_1966 cursor = directDelegate;
        while (cursor instanceof InjectorBiomeSource nested && nestedInjectors < 32) {
            nestedInjectors++;
            cursor = nested.directDelegate();
        }

        Object parameterList = parameterList(rootDelegate);
        boolean terraInitialized = parameterList instanceof IExtendedParameterList<?> extended
                && extended.isInitialized();
        DiagnosticLog.infof(
                "[PlainCraft Biome Optimizer] Source topology: source=%s, direct=%s, base=%s, "
                        + "root=%s, nestedInjectors=%d, parameters=%s, terraInitialized=%s, "
                        + "directBaseResolver=%s, resultCache=%s, sanctuaryCompatibility=%s.%n",
                identify(source),
                identify(directDelegate),
                identify(baseResolver),
                identify(rootDelegate),
                nestedInjectors,
                identify(parameterList),
                terraInitialized,
                directBaseResolver,
                resultCache,
                sanctuaryCompatibility);
    }

    private static class_6544.class_6547<class_6880<class_1959>> parameterList(
            class_1966 rootDelegate) {
        if (!(rootDelegate instanceof class_4766 multiNoise)) {
            return null;
        }
        try {
            Either<class_6544.class_6547<class_6880<class_1959>>, class_6880<class_8197>> parameters =
                    ((MultiNoiseBiomeSourceAccessor) (Object) multiNoise).getParameters();
            Optional<class_6544.class_6547<class_6880<class_1959>>> direct = parameters.left();
            if (direct.isPresent()) {
                return direct.get();
            }
            class_6880<class_8197> preset = parameters.right().orElse(null);
            return preset == null ? null : preset.comp_349().method_49507();
        } catch (Throwable throwable) {
            DiagnosticLog.errorf(
                    "[PlainCraft Biome Optimizer] Unable to inspect MultiNoise parameter topology: %s.%n",
                    throwable.toString());
            return null;
        }
    }

    private static String identify(Object value) {
        if (value == null) {
            return "none";
        }
        return value.getClass().getName()
                + "@"
                + Integer.toHexString(System.identityHashCode(value));
    }
}
