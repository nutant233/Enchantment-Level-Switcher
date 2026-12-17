package io.github.nutant.enchantmentlevelswitcher.api;

import java.util.Locale;

public final class SwitcherTypes {

    private SwitcherTypes() {}

    public record Row(int list, String id, int level, int original, boolean known, boolean recorded, boolean consistent) {}

    public record Edit(int target, boolean clearOriginal) {}

    public enum Reason {

        ALLOWED,
        CURSE,
        BLACKLISTED,
        NOT_WHITELISTED,
        UNKNOWN;

        public String translation() {
            return "screen.enchantmentlevelswitcher.policy." + name().toLowerCase(Locale.ROOT);
        }
    }
}
