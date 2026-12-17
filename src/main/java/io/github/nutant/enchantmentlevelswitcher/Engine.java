package io.github.nutant.enchantmentlevelswitcher;

import io.github.nutant.enchantmentlevelswitcher.api.SwitcherTypes.Edit;
import io.github.nutant.enchantmentlevelswitcher.api.SwitcherTypes.Row;

import java.util.Optional;

/** Computes a change without touching item components or registry state. */
public final class Engine {

    private Engine() {}

    public static Optional<Edit> plan(Row row, int action) {
        if (row == null || !row.known() || !row.consistent()) return Optional.empty();
        return switch (action) {
            case 0 -> {
                int target = row.level() - 1;
                if (row.level() <= 1 || target > row.original() || target > 255) yield Optional.empty();
                yield Optional.of(new Edit(target, target == row.original()));
            }
            case 1 -> row.level() > 0 ? Optional.of(new Edit(0, false)) : Optional.empty();
            case 2 -> row.recorded() && row.original() > 0 && row.original() <= 255 ? Optional.of(new Edit(row.original(), true)) : Optional.empty();
            default -> Optional.empty();
        };
    }
}
