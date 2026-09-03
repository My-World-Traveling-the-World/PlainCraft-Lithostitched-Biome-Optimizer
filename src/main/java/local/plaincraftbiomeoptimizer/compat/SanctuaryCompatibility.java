package local.plaincraftbiomeoptimizer.compat;

import local.plaincraft.erdtreesanctuary.SanctuaryRuntime;
import local.plaincraftbiomeoptimizer.BiomeCompatibility;
import net.minecraft.class_1959;
import net.minecraft.class_6544;
import net.minecraft.class_6880;

public final class SanctuaryCompatibility implements BiomeCompatibility.Resolver {
    @Override
    public class_6880<class_1959> resolve(
            class_6544.class_6552 sampler, int blockX, int blockZ) {
        return SanctuaryRuntime.biomeAt(sampler, blockX, blockZ);
    }
}
