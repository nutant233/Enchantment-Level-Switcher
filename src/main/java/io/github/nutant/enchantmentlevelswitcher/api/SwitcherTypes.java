package io.github.nutant.enchantmentlevelswitcher.api;

public final class SwitcherTypes {

    private SwitcherTypes() {}

    // Ordinals are part of the version 2 wire protocol.
    public enum Action {
        LOWER,
        DELETE,
        RESTORE
    }

    public record Entry(String list, String id, int level, Integer original, boolean consistent) {}
}
