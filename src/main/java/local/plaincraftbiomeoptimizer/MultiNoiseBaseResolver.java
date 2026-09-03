package local.plaincraftbiomeoptimizer;

import com.mojang.datafixers.util.Either;
import dev.worldgen.lithostitched.mixin.common.MultiNoiseBiomeSourceAccessor;
import java.util.Optional;
import net.minecraft.PlainCraftDeterministicSearchTree;
import net.minecraft.class_1959;
import net.minecraft.class_4766;
import net.minecraft.class_6544;
import net.minecraft.class_6780;
import net.minecraft.class_6880;
import net.minecraft.class_8197;
import terrablender.api.Region;
import terrablender.worldgen.IExtendedParameterList;

public final class MultiNoiseBaseResolver {
    private MultiNoiseBaseResolver() {
    }

    public static class_6544.class_6547<class_6880<class_1959>> parameters(class_6780 resolver) {
        if (!(resolver instanceof class_4766 multiNoise)) {
            return null;
        }
        Either<class_6544.class_6547<class_6880<class_1959>>, class_6880<class_8197>> entries =
                ((MultiNoiseBiomeSourceAccessor) (Object) multiNoise).getParameters();
        Optional<class_6544.class_6547<class_6880<class_1959>>> direct = entries.left();
        if (direct.isPresent()) {
            return direct.get();
        }
        class_6880<class_8197> preset = entries.right().orElse(null);
        return preset == null ? null : preset.comp_349().method_49507();
    }

    public static class_6880<class_1959> resolve(
            class_6544.class_6547<class_6880<class_1959>> parameters,
            class_6544.class_6553 point,
            int quartX,
            int quartY,
            int quartZ) {
        if (parameters instanceof IExtendedParameterList<?> extended) {
            @SuppressWarnings("unchecked")
            IExtendedParameterList<class_6880<class_1959>> typed =
                    (IExtendedParameterList<class_6880<class_1959>>) extended;
            return typed.findValuePositional(point, quartX, quartY, quartZ);
        }
        return parameters.method_39529(point);
    }

    public static class_6880<class_1959> resolveCanonical(
            class_6544.class_6547<class_6880<class_1959>> parameters,
            class_6544.class_6553 point,
            int quartX,
            int quartY,
            int quartZ) {
        if (!(parameters instanceof IExtendedParameterList<?> extended)) {
            return parameters.method_39529(point);
        }
        int treeIndex = extended.getUniqueness(quartX, 0, quartZ);
        if (treeIndex < 0 || treeIndex >= extended.getTreeCount()) {
            throw new IllegalStateException("TerraBlender returned invalid tree index " + treeIndex);
        }
        class_6880<class_1959> result = PlainCraftDeterministicSearchTree.resolve(
                extended.getTree(treeIndex), point);
        if (result.method_40225(Region.DEFERRED_PLACEHOLDER)) {
            return PlainCraftDeterministicSearchTree.resolve(extended.getTree(0), point);
        }
        return result;
    }

    public static boolean ready(class_6544.class_6547<class_6880<class_1959>> parameters) {
        return !(parameters instanceof IExtendedParameterList<?> extended) || extended.isInitialized();
    }
}
