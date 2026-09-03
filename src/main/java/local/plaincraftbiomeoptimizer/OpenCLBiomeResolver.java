package local.plaincraftbiomeoptimizer;

import net.minecraft.class_1959;
import net.minecraft.class_6544;
import net.minecraft.class_6880;

public interface OpenCLBiomeResolver {
    boolean plaincraft$supportsOpenCLBiomeBridge();

    boolean plaincraft$supportsOpenCLBaseBiomeIds();

    int plaincraft$openCLBaseTreeCount();

    Object plaincraft$openCLBaseTree(int treeIndex);

    int plaincraft$openCLBaseTreeIndex(int quartX, int quartZ);

    class_6880<class_1959> plaincraft$resolveOpenCLBiome(
            int quartX,
            int quartY,
            int quartZ,
            class_6544.class_6552 sampler,
            class_6544.class_6553 point);

    class_6880<class_1959> plaincraft$resolveOpenCLBiomeFromBase(
            int quartX,
            int quartY,
            int quartZ,
            class_6544.class_6552 sampler,
            class_6544.class_6553 point,
            int packedBaseBiomeId,
            class_6880<class_1959> baseBiome);
}
