package net.minecraft;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

public final class PlainCraftDeterministicSearchTree {
    private static final MethodHandle ROOT_GETTER = rootGetter();
    private static final MethodHandle VALUE_GETTER = valueGetter();

    private PlainCraftDeterministicSearchTree() {
    }

    @SuppressWarnings("unchecked")
    public static <T> T resolve(Object searchTree, class_6544.class_6553 point) {
        class_6544.class_6548<T> typedTree = (class_6544.class_6548<T>) searchTree;
        class_6544.class_6548.class_6550<T> root =
                (class_6544.class_6548.class_6550<T>) invoke(ROOT_GETTER, typedTree);
        Object result = root.method_38158(
                point.method_38166(),
                null,
                class_6544.class_6548.class_6550::method_38159);
        return (T) invoke(VALUE_GETTER, result);
    }

    private static MethodHandle rootGetter() {
        try {
            return MethodHandles.privateLookupIn(
                            class_6544.class_6548.class, MethodHandles.lookup())
                    .findGetter(
                            class_6544.class_6548.class,
                            "field_34487",
                            class_6544.class_6548.class_6550.class)
                    .asType(MethodType.methodType(Object.class, Object.class));
        } catch (ReflectiveOperationException exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }

    private static MethodHandle valueGetter() {
        try {
            Class<?> leafClass = Class.forName(
                    "net.minecraft.class_6544$class_6548$class_6549");
            return MethodHandles.privateLookupIn(leafClass, MethodHandles.lookup())
                    .findGetter(leafClass, "field_34489", Object.class)
                    .asType(MethodType.methodType(Object.class, Object.class));
        } catch (ReflectiveOperationException exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }

    private static Object invoke(MethodHandle getter, Object target) {
        try {
            return getter.invokeExact(target);
        } catch (Throwable throwable) {
            throw new IllegalStateException(throwable);
        }
    }
}
