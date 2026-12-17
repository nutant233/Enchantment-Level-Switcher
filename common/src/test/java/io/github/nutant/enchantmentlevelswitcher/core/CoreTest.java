package io.github.nutant.enchantmentlevelswitcher.core;

import java.util.*;
import static io.github.nutant.enchantmentlevelswitcher.core.EnchantmentListType.*;
import static io.github.nutant.enchantmentlevelswitcher.core.EnchantmentLevelSwitcherCore.Result.*;

/** Dependency-free executable regression tests; assertions are always enabled. */
public final class CoreTest {
    private static int checks;
    private static final String ID = "minecraft:sharpness";
    private static final EnchantmentLevelSwitcherCore CORE = new EnchantmentLevelSwitcherCore();

    public static void main(String[] args) {
        MemoryAdapter a = new MemoryAdapter();
        a.put(ENCHANTMENTS, ID, 5);
        a.put(STORED_ENCHANTMENTS, ID, 3);
        expect(CORE.lower(a, ENCHANTMENTS, ID), CHANGED);
        expect(a.currentLevel(ENCHANTMENTS, ID).getAsInt(), 4);
        expect(a.originalLevel(ENCHANTMENTS, ID).getAsInt(), 5);
        expect(a.originalLevel(STORED_ENCHANTMENTS, ID).isEmpty(), true);
        expect(CORE.lower(a, ENCHANTMENTS, ID, 2), CHANGED);
        expect(a.originalLevel(ENCHANTMENTS, ID).getAsInt(), 5);
        expect(CORE.remove(a, ENCHANTMENTS, ID), CHANGED);
        expect(a.currentLevel(ENCHANTMENTS, ID).isEmpty(), true);
        expect(a.originalLevel(ENCHANTMENTS, ID).getAsInt(), 5);
        expect(CORE.restore(a, ENCHANTMENTS, ID), CHANGED);
        expect(a.currentLevel(ENCHANTMENTS, ID).getAsInt(), 5);
        expect(a.originalLevel(ENCHANTMENTS, ID).isEmpty(), true);
        expect(a.currentLevel(STORED_ENCHANTMENTS, ID).getAsInt(), 3);

        int writes = a.writes;
        expect(CORE.lower(a, ENCHANTMENTS, ID, 5), NO_CHANGE);
        expect(CORE.lower(a, ENCHANTMENTS, ID, 6), NO_CHANGE);
        expect(CORE.lower(a, ENCHANTMENTS, ID, -1), INVALID_LEVEL);
        expect(CORE.remove(a, ENCHANTMENTS, "test:absent"), NO_CHANGE);
        expect(CORE.restore(a, ENCHANTMENTS, ID), NO_CHANGE);
        expect(a.writes, writes);

        expect(CORE.lower(a, STORED_ENCHANTMENTS, ID), CHANGED);
        expect(CORE.restore(a, STORED_ENCHANTMENTS, ID), CHANGED);
        expect(a.currentLevel(STORED_ENCHANTMENTS, ID).getAsInt(), 3);
        expect(a.originalLevel(STORED_ENCHANTMENTS, ID).isEmpty(), true);

        CORE.lower(a, ENCHANTMENTS, ID);
        a.registered = false;
        writes = a.writes;
        expect(CORE.restore(a, ENCHANTMENTS, ID), UNKNOWN_ID);
        expect(a.writes, writes);
        expect(a.originalLevel(ENCHANTMENTS, ID).getAsInt(), 5);
        expect(a.currentLevel(ENCHANTMENTS, ID).getAsInt(), 4);
        a.registered = true;
        expect(CORE.restore(a, ENCHANTMENTS, ID), CHANGED);

        a.put(ENCHANTMENTS, ID, 1);
        writes = a.writes;
        expect(CORE.lower(a, ENCHANTMENTS, ID), NO_CHANGE);
        expect(CORE.lower(a, ENCHANTMENTS, ID, 0), INVALID_LEVEL);
        expect(a.currentLevel(ENCHANTMENTS, ID).getAsInt(), 1);
        expect(a.writes, writes);
        expect(a.originalLevel(ENCHANTMENTS, ID).isEmpty(), true);
        expect(CORE.remove(a, ENCHANTMENTS, ID), CHANGED);
        expect(a.currentLevel(ENCHANTMENTS, ID).isEmpty(), true);
        expect(CORE.lower(a, ENCHANTMENTS, ID), NO_CHANGE);
        expect(CORE.restore(a, ENCHANTMENTS, ID), CHANGED);
        expect(a.currentLevel(ENCHANTMENTS, ID).getAsInt(), 1);

        CORE.remove(a, ENCHANTMENTS, ID);
        CORE.remove(a, STORED_ENCHANTMENTS, ID);
        expect(a.originalLevel(ENCHANTMENTS, ID).getAsInt(), 1);
        expect(a.originalLevel(STORED_ENCHANTMENTS, ID).getAsInt(), 3);
        expect(CORE.restoreAll(a).get(ENCHANTMENTS).get(ID), CHANGED);
        expect(a.originalIds(ENCHANTMENTS).isEmpty(), true);
        expect(a.originalIds(STORED_ENCHANTMENTS).isEmpty(), true);
        expect(a.unrelated, "unchanged payload");

        a.put(ENCHANTMENTS, ID, 5);
        CORE.lower(a, ENCHANTMENTS, ID);
        a.put(ENCHANTMENTS, ID, 10); // An external switcher changed current state.
        writes = a.writes;
        expect(CORE.lower(a, ENCHANTMENTS, ID, 7), INVALID_LEVEL);
        expect(a.writes, writes);
        expect(a.currentLevel(ENCHANTMENTS, ID).getAsInt(), 10);
        expect(a.originalLevel(ENCHANTMENTS, ID).getAsInt(), 5);
        expect(CORE.lower(a, ENCHANTMENTS, ID, 5), INVALID_LEVEL);
        expect(CORE.remove(a, ENCHANTMENTS, ID), INVALID_LEVEL);
        expect(CORE.restoreAll(a).get(ENCHANTMENTS).get(ID), INVALID_LEVEL);
        expect(a.writes, writes);
        expect(a.expectedLevel(ENCHANTMENTS, ID).getAsInt(), 4);
        a.put(ENCHANTMENTS, ID, 4);
        expect(CORE.remove(a, ENCHANTMENTS, ID), CHANGED);
        expect(a.expectedLevel(ENCHANTMENTS, ID).getAsInt(), 0);
        writes = a.writes;
        a.put(ENCHANTMENTS, ID, 3);
        expect(CORE.restore(a, ENCHANTMENTS, ID), INVALID_LEVEL);
        expect(CORE.lower(a, ENCHANTMENTS, ID), INVALID_LEVEL);
        expect(CORE.remove(a, ENCHANTMENTS, ID), INVALID_LEVEL);
        a.expected.get(ENCHANTMENTS).remove(ID);
        expect(CORE.restore(a, ENCHANTMENTS, ID), INVALID_LEVEL);
        expect(CORE.lower(a, ENCHANTMENTS, ID), INVALID_LEVEL);
        expect(CORE.remove(a, ENCHANTMENTS, ID), INVALID_LEVEL);
        expect(a.writes, writes);
        expect(a.originalLevel(ENCHANTMENTS, ID).getAsInt(), 5);

        a.put(ENCHANTMENTS, ID, 0);
        writes = a.writes;
        expect(CORE.lower(a, ENCHANTMENTS, ID), INVALID_LEVEL);
        expect(a.writes, writes);
        System.out.println("PASS: " + checks + " checks (Java " + System.getProperty("java.version") + ")");
    }

    private static void expect(Object actual, Object expected) {
        checks++;
        if (!Objects.equals(actual, expected)) {
            throw new AssertionError("check " + checks + ": expected " + expected + ", got " + actual);
        }
    }

    private static final class MemoryAdapter implements EnchantmentAdapter {
        final Map<EnchantmentListType, Map<String, Integer>> current = new EnumMap<>(EnchantmentListType.class);
        final Map<EnchantmentListType, Map<String, Integer>> originals = new EnumMap<>(EnchantmentListType.class);
        final Map<EnchantmentListType, Map<String, Integer>> expected = new EnumMap<>(EnchantmentListType.class);
        final String unrelated = "unchanged payload";
        boolean registered = true;
        int writes;
        MemoryAdapter() {
            for (EnchantmentListType type : EnchantmentListType.values()) {
                current.put(type, new LinkedHashMap<>());
                expected.put(type, new LinkedHashMap<>());
                originals.put(type, new LinkedHashMap<>());
            }
        }
        void put(EnchantmentListType type, String id, int level) { current.get(type).put(id, level); }
        public OptionalInt currentLevel(EnchantmentListType type, String id) { return optional(current.get(type).get(id)); }
        public OptionalInt originalLevel(EnchantmentListType type, String id) { return optional(originals.get(type).get(id)); }
        public OptionalInt expectedLevel(EnchantmentListType type, String id) { return optional(expected.get(type).get(id)); }
        public Set<String> originalIds(EnchantmentListType type) { return Set.copyOf(originals.get(type).keySet()); }
        public boolean isRegistered(String id) { return registered; }
        public void apply(EnchantmentListType type, String id, Edit edit) {
            writes++;
            if (edit.currentLevel().isPresent()) current.get(type).put(id, edit.currentLevel().getAsInt());
            else current.get(type).remove(id);
            switch (edit.originalAction()) {
                case SAVE_IF_ABSENT -> {
                    originals.get(type).putIfAbsent(id, edit.originalLevel());
                    expected.get(type).put(id, edit.currentLevel().orElse(0));
                }
                case DELETE -> {
                    originals.get(type).remove(id);
                    expected.get(type).remove(id);
                }
                case KEEP -> { }
            }
        }
        private static OptionalInt optional(Integer value) { return value == null ? OptionalInt.empty() : OptionalInt.of(value); }
    }
}
