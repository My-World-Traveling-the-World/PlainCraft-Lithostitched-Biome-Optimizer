package local.plaincraftbiomeoptimizer.mixin;

import local.plaincraftbiomeoptimizer.BiomeOptimizerTelemetry;
import local.plaincraftbiomeoptimizer.BiomePointBridge;
import net.minecraft.class_6544;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(class_6544.class_6552.class)
public abstract class MultiNoiseSamplerMixin {
    @Inject(method = "method_40444", at = @At("HEAD"), cancellable = true)
    private void plaincraft$reuseClimatePoint(
            int quartX,
            int quartY,
            int quartZ,
            CallbackInfoReturnable<class_6544.class_6553> callback) {
        BiomePointBridge.State state = BiomePointBridge.current();
        if (!state.hasEntry()) {
            return;
        }
        if (!state.epochMatches()) {
            BiomeOptimizerTelemetry.recordExpiredBridge();
            return;
        }
        if (!state.matchesSampler(this)) {
            BiomeOptimizerTelemetry.recordSamplerMismatch();
            return;
        }
        if (!state.matchesCoordinates(quartX, quartY, quartZ)) {
            BiomeOptimizerTelemetry.recordCoordinateMismatch();
            return;
        }
        BiomeOptimizerTelemetry.recordSamplerPointReuse();
        callback.setReturnValue(state.point());
    }
}
