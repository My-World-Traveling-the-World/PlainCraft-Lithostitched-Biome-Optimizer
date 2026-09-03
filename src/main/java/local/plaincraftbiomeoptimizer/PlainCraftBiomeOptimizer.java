package local.plaincraftbiomeoptimizer;

import net.fabricmc.api.ModInitializer;

public final class PlainCraftBiomeOptimizer implements ModInitializer {
    @Override
    public void onInitialize() {
        MixinSelfAudit.run();
    }
}
