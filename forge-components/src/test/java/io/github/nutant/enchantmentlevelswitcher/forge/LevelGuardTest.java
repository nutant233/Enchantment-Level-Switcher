package io.github.nutant.enchantmentlevelswitcher.forge;

public final class LevelGuardTest {
    public static void main(String[] args) {
        if (!LevelGuard.matches(null, null, 5) || LevelGuard.matches(5, null, 4)
                || LevelGuard.matches(null, 4, 4) || LevelGuard.matches(256, 1, 1)) throw new AssertionError();
        for (int expected = 0; expected <= 5; expected++) {
            for (int current = 0; current <= 255; current++) {
                if (LevelGuard.matches(5, expected, current) != (expected < 5 && current == expected))
                    throw new AssertionError(expected + " vs " + current);
            }
        }
        System.out.println("LevelGuardTest passed");
    }
}
