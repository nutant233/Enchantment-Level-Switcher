package io.github.nutant.enchantmentlevelswitcher;

import io.github.nutant.enchantmentlevelswitcher.api.SwitcherTypes.Action;

/** Pure transition rules. Level zero denotes a deleted enchantment. */
final class Engine {

    private Engine() {}

    record Change(int level, Integer original) {}

    static Change plan(int current, Integer original, Action action) {
        if (action == null || original != null && (original < 1 || original > Short.MAX_VALUE)) return null;
        if (action == Action.RESTORE) return original == null ? null : new Change(original, null);
        if (current < 1 || current > Short.MAX_VALUE) return null;
        int baseline = original == null ? current : original;
        if (action == Action.DELETE) return new Change(0, baseline);
        int target = current - 1;
        if (target < 1 || target > baseline) return null;
        return new Change(target, target == baseline ? null : baseline);
    }
}
