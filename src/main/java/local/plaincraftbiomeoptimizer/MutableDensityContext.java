package local.plaincraftbiomeoptimizer;

import net.minecraft.class_6910;

final class MutableDensityContext implements class_6910.class_6912 {
    private int x;
    private int y;
    private int z;

    void set(int x, int y, int z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    @Override
    public int comp_371() {
        return this.x;
    }

    @Override
    public int comp_372() {
        return this.y;
    }

    @Override
    public int comp_373() {
        return this.z;
    }
}
