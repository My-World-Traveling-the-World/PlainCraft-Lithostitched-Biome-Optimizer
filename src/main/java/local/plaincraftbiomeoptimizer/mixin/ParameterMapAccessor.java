package local.plaincraftbiomeoptimizer.mixin;

import com.mojang.datafixers.util.Either;
import dev.worldgen.lithostitched.api.worldgen.biomeinjector.BiomeInjector;
import dev.worldgen.lithostitched.impl.worldgen.biomeinjector.internal.ParameterMap;
import dev.worldgen.lithostitched.impl.worldgen.biomeinjector.region.Region;
import java.util.Map;
import java.util.Optional;
import net.minecraft.class_5321;
import net.minecraft.class_6497;
import net.minecraft.class_6910;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ParameterMap.class)
public interface ParameterMapAccessor {
    @Accessor("parameters")
    Map<Either<BiomeInjector.ClimateParameter, class_6910>, class_6497<Double>> plaincraft$getParameters();

    @Accessor("region")
    Optional<class_5321<Region>> plaincraft$getRegion();
}
