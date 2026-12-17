package io.github.nutant.enchantmentlevelswitcher.forge;

final class LevelGuard {
    private LevelGuard() {}

    static boolean matches(Integer original, Integer expected, int current) {
        if (original == null) return expected == null;
        return expected != null && original <= 255 && expected >= 0 && expected < original && expected == current;
    }
}
