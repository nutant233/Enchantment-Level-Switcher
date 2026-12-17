package io.github.nutant.enchantmentlevelswitcher.core;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import static io.github.nutant.enchantmentlevelswitcher.core.EnchantmentAdapter.OriginalAction.*;

/** Minecraft-independent, Java 17 state transitions. Never writes for a no-op. */
public final class EnchantmentLevelSwitcherCore {
    public enum Result { CHANGED, NO_CHANGE, UNKNOWN_ID, INVALID_LEVEL }

    public Result lower(EnchantmentAdapter adapter, EnchantmentListType type, String id) {
        check(adapter, type, id);
        OptionalInt current = adapter.currentLevel(type, id);
        if (current.isEmpty()) return Result.NO_CHANGE;
        if (current.getAsInt() <= 0) return Result.INVALID_LEVEL;
        if (current.getAsInt() == 1) return Result.NO_CHANGE;
        return lower(adapter, type, id, current.getAsInt() - 1);
    }

    /** Only positive lower targets are accepted; use remove for deletion. */
    public Result lower(EnchantmentAdapter adapter, EnchantmentListType type, String id, int targetLevel) {
        check(adapter, type, id);
        if (targetLevel <= 0) return Result.INVALID_LEVEL;
        OptionalInt current = adapter.currentLevel(type, id);
        if (current.isEmpty() || targetLevel >= current.getAsInt()) return Result.NO_CHANGE;
        if (current.getAsInt() <= 0) return Result.INVALID_LEVEL;
        if (!consistent(adapter, type, id, current)) return Result.INVALID_LEVEL;
        adapter.apply(type, id, new EnchantmentAdapter.Edit(
                OptionalInt.of(targetLevel), SAVE_IF_ABSENT, current.getAsInt()));
        return Result.CHANGED;
    }

    public Result remove(EnchantmentAdapter adapter, EnchantmentListType type, String id) {
        check(adapter, type, id);
        OptionalInt current = adapter.currentLevel(type, id);
        if (current.isEmpty()) return Result.NO_CHANGE;
        if (current.getAsInt() <= 0) return Result.INVALID_LEVEL;
        if (!consistent(adapter, type, id, current)) return Result.INVALID_LEVEL;
        adapter.apply(type, id, new EnchantmentAdapter.Edit(OptionalInt.empty(), SAVE_IF_ABSENT, current.getAsInt()));
        return Result.CHANGED;
    }

    /** Restores both deleted and lowered entries, then removes their saved original. */
    public Result restore(EnchantmentAdapter adapter, EnchantmentListType type, String id) {
        check(adapter, type, id);
        OptionalInt original = adapter.originalLevel(type, id);
        if (original.isEmpty()) return Result.NO_CHANGE;
        // Unknown IDs must remain saved, including IDs removed by another mod update.
        if (!adapter.isRegistered(id)) return Result.UNKNOWN_ID;
        if (!consistent(adapter, type, id, adapter.currentLevel(type, id))) return Result.INVALID_LEVEL;
        adapter.apply(type, id, new EnchantmentAdapter.Edit(original, DELETE, 0));
        return Result.CHANGED;
    }

    /** Each entry is an independent atomic edit; unknown IDs retain their records. */
    public Map<EnchantmentListType, Map<String, Result>> restoreAll(EnchantmentAdapter adapter) {
        Objects.requireNonNull(adapter, "adapter");
        Map<EnchantmentListType, Map<String, Result>> results = new LinkedHashMap<>();
        for (EnchantmentListType type : EnchantmentListType.values()) {
            Map<String, Result> entries = new LinkedHashMap<>();
            for (String id : java.util.Set.copyOf(adapter.originalIds(type))) {
                entries.put(id, restore(adapter, type, id));
            }
            results.put(type, Map.copyOf(entries));
        }
        return Map.copyOf(results);
    }

    private static boolean consistent(EnchantmentAdapter adapter, EnchantmentListType type,
                                      String id, OptionalInt current) {
        OptionalInt original = adapter.originalLevel(type, id);
        OptionalInt expected = adapter.expectedLevel(type, id);
        if (original.isEmpty()) return expected.isEmpty();
        if (expected.isEmpty()) return false;
        int last = expected.getAsInt();
        if (last < 0 || last >= original.getAsInt()) return false;
        return last == 0 ? current.isEmpty() : current.orElse(0) == last;
    }

    private static void check(EnchantmentAdapter adapter, EnchantmentListType type, String id) {
        Objects.requireNonNull(adapter, "adapter");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(id, "id");
        if (id.isBlank()) throw new IllegalArgumentException("id must not be blank");
    }
}
