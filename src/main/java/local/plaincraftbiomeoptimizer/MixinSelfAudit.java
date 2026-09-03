package local.plaincraftbiomeoptimizer;

import java.lang.reflect.Field;

public final class MixinSelfAudit {
    private MixinSelfAudit() {
    }

    public static void run() {
        boolean injector = hasField(
                "dev.worldgen.lithostitched.impl.worldgen.biomeinjector.internal.InjectorBiomeSource",
                "plaincraft$compiledSource");
        boolean samplerBridge = hasMethod(
                "net.minecraft.class_6544$class_6552",
                "plaincraft$reuseClimatePoint");
        boolean directResolver = hasField(
                "dev.worldgen.lithostitched.impl.worldgen.biomeinjector.internal.InjectorBiomeSource",
                "plaincraft$baseParameters");
        boolean resultCache = hasField(
                "dev.worldgen.lithostitched.impl.worldgen.biomeinjector.internal.InjectorBiomeSource",
                "plaincraft$resultCacheEnabled");
        DiagnosticLog.infof(
                "[PlainCraft Diagnostic] Biome optimizer Mixin self-audit: injector=%s, "
                        + "samplerBridge=%s, directResolver=%s, resultCache=%s, sanctuary=%s.%n",
                injector,
                samplerBridge,
                directResolver,
                resultCache,
                BiomeCompatibility.sanctuaryAvailable());
    }

    private static boolean hasField(String className, String fragment) {
        try {
            Class<?> type = Class.forName(className, false, MixinSelfAudit.class.getClassLoader());
            for (Field field : type.getDeclaredFields()) {
                if (field.getName().contains(fragment)) {
                    return true;
                }
            }
        } catch (Throwable throwable) {
            return false;
        }
        return false;
    }

    private static boolean hasMethod(String className, String fragment) {
        try {
            Class<?> type = Class.forName(className, false, MixinSelfAudit.class.getClassLoader());
            for (var method : type.getDeclaredMethods()) {
                if (method.getName().contains(fragment)) {
                    return true;
                }
            }
        } catch (Throwable throwable) {
            return false;
        }
        return false;
    }

}
