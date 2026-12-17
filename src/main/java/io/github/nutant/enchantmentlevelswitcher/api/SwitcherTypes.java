package io.github.nutant.enchantmentlevelswitcher.api;

public final class SwitcherTypes {

    private SwitcherTypes() {}

    public record Row(int list, String id, int level, int original, boolean known, boolean recorded, boolean consistent) {}

    public record Edit(int target, boolean clearOriginal) {}
}
