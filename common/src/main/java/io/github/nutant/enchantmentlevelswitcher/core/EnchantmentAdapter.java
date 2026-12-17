package io.github.nutant.enchantmentlevelswitcher.core;

import java.util.OptionalInt;
import java.util.Set;

/**
 * Bridge to one item. Implementations edit only the addressed NBT entry and
 * original-level record; they must retain all unrelated tags and list entries.
 * Reads must not create tags. IDs are exact registry identifiers, never aliases.
 * Calls must occur on the item's owning thread; callers prevent concurrent edits.
 */
public interface EnchantmentAdapter {
    OptionalInt currentLevel(EnchantmentListType type, String id);
    OptionalInt originalLevel(EnchantmentListType type, String id);
    /** Last level written, zero for removal, empty for untracked or incomplete records. */
    OptionalInt expectedLevel(EnchantmentListType type, String id);
    /** Snapshot of IDs with saved originals in this list. */
    Set<String> originalIds(EnchantmentListType type);
    boolean isRegistered(String id);

    /**
     * Apply this single-entry edit atomically (or throw without changing data).
     * An empty currentLevel means remove only this enchantment entry.
     * SAVE_IF_ABSENT must never overwrite an existing original record.
     * SAVE_IF_ABSENT also updates the expected level to currentLevel.orElse(0).
     * DELETE removes both records and may prune empty tracking tags.
     * Implementations should preserve extra fields on an existing enchantment entry.
     */
    void apply(EnchantmentListType type, String id, Edit edit);

    enum OriginalAction { KEEP, SAVE_IF_ABSENT, DELETE }

    record Edit(OptionalInt currentLevel, OriginalAction originalAction, int originalLevel) {
        public Edit {
            java.util.Objects.requireNonNull(currentLevel, "currentLevel");
            java.util.Objects.requireNonNull(originalAction, "originalAction");
        }
    }
}
