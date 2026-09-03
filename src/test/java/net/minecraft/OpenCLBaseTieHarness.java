package net.minecraft;

import com.mojang.datafixers.util.Pair;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public final class OpenCLBaseTieHarness {
    private OpenCLBaseTieHarness() {
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static class_6544.class_4762 point(long temperature) {
        class_6544.class_6546 temperatureRange =
                new class_6544.class_6546(temperature, temperature);
        class_6544.class_6546 zero = new class_6544.class_6546(0L, 0L);
        return new class_6544.class_4762(
                temperatureRange, zero, zero, zero, zero, zero, 0L);
    }

    private static class_6544.class_4762 randomPoint(Random random) {
        long temperature = random.nextLong(-2_000_000L, 2_000_001L);
        long humidity = random.nextLong(-2_000_000L, 2_000_001L);
        long continentalness = random.nextLong(-2_000_000L, 2_000_001L);
        long erosion = random.nextLong(-2_000_000L, 2_000_001L);
        long depth = random.nextLong(-2_000_000L, 2_000_001L);
        long weirdness = random.nextLong(-2_000_000L, 2_000_001L);
        return new class_6544.class_4762(
                new class_6544.class_6546(temperature, temperature),
                new class_6544.class_6546(humidity, humidity),
                new class_6544.class_6546(continentalness, continentalness),
                new class_6544.class_6546(erosion, erosion),
                new class_6544.class_6546(depth, depth),
                new class_6544.class_6546(weirdness, weirdness),
                0L);
    }

    private static class_6544.class_6553 randomTarget(Random random) {
        return new class_6544.class_6553(
                random.nextLong(-2_000_000L, 2_000_001L),
                random.nextLong(-2_000_000L, 2_000_001L),
                random.nextLong(-2_000_000L, 2_000_001L),
                random.nextLong(-2_000_000L, 2_000_001L),
                random.nextLong(-2_000_000L, 2_000_001L),
                random.nextLong(-2_000_000L, 2_000_001L));
    }

    public static void main(String[] arguments) throws Exception {
        class_6544.class_6548<String> tree = class_6544.class_6548.method_38153(List.of(
                Pair.of(point(-10_000L), "first"),
                Pair.of(point(10_000L), "second")));
        class_6544.class_6545<String> distance =
                class_6544.class_6548.class_6550::method_38159;
        class_6544.class_6553 positive =
                new class_6544.class_6553(10_000L, 0L, 0L, 0L, 0L, 0L);
        class_6544.class_6553 tie =
                new class_6544.class_6553(0L, 0L, 0L, 0L, 0L, 0L);

        require("second".equals(tree.method_38151(positive, distance)), "warmup leaf mismatch");
        require("second".equals(tree.method_38151(tie, distance)), "history-dependent tie missing");

        Field previousResult = class_6544.class_6548.class.getDeclaredField("field_34488");
        previousResult.setAccessible(true);
        ThreadLocal<?> history = (ThreadLocal<?>) previousResult.get(tree);
        require("first".equals(PlainCraftDeterministicSearchTree.resolve(tree, tie)),
                "deterministic helper tie mismatch");
        require("second".equals(tree.method_38151(tie, distance)),
                "deterministic helper changed ThreadLocal history");
        history.remove();
        require("first".equals(tree.method_38151(tie, distance)), "canonical root-first tie mismatch");

        Random random = new Random(0x504C41494E435241L);
        List<Pair<class_6544.class_4762, String>> entries = new ArrayList<>();
        for (int index = 0; index < 64; index++) {
            entries.add(Pair.of(randomPoint(random), "biome-" + index));
        }
        class_6544.class_6548<String> randomTree = class_6544.class_6548.method_38153(entries);
        ThreadLocal<?> randomHistory = (ThreadLocal<?>) previousResult.get(randomTree);
        int iterations = 500_000;
        for (int iteration = 0; iteration < iterations; iteration++) {
            class_6544.class_6553 target = randomTarget(random);
            randomHistory.remove();
            String reference = randomTree.method_38151(target, distance);
            randomHistory.remove();
            String actual = PlainCraftDeterministicSearchTree.resolve(randomTree, target);
            require(reference.equals(actual), "deterministic traversal mismatch at " + iteration);
        }
        System.out.println(
                "minecraftSearchTreeTie=history-second/deterministic-first, randomParity="
                        + iterations);
    }
}
