package io.github.nutant.enchantmentlevelswitcher;

import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import io.github.nutant.enchantmentlevelswitcher.api.SwitcherTypes.Action;
import io.github.nutant.enchantmentlevelswitcher.api.SwitcherTypes.Entry;

import java.util.*;
import java.util.function.Predicate;

/** Edits only the chosen vanilla list and our own original-level journal. */
public final class EnchantData {

    public static final String JOURNAL = "enchantmentlevelswitcher";
    public static final List<String> LISTS = List.of("Enchantments", "StoredEnchantments");

    private static final String EXPECTED = "Expected";

    private EnchantData() {}

    // Missing actual means absent, while a stored zero explicitly records a deletion.
    private static boolean consistent(CompoundTag journal, String list, String id, Integer actual) {
        if (actual != null && actual <= 0) return false;
        if (journal.contains(list) && !journal.contains(list, Tag.TAG_COMPOUND)) return false;
        if (journal.contains(EXPECTED) && !journal.contains(EXPECTED, Tag.TAG_COMPOUND)) return false;
        CompoundTag expected = journal.getCompound(EXPECTED);
        if (expected.contains(list) && !expected.contains(list, Tag.TAG_COMPOUND)) return false;
        CompoundTag levels = expected.getCompound(list);
        CompoundTag originals = journal.getCompound(list);
        if (!originals.contains(id) && !levels.contains(id)) return true;
        if (!originals.contains(id, Tag.TAG_INT) || !levels.contains(id, Tag.TAG_INT)) return false;
        int original = originals.getInt(id);
        int last = levels.getInt(id);
        return original > 0 && original <= Short.MAX_VALUE && last < original && last == (actual == null ? 0 : actual);
    }

    private static void putOrRemove(CompoundTag parent, String key, CompoundTag value) {
        if (value.isEmpty()) parent.remove(key);
        else parent.put(key, value);
    }

    public static boolean registered(String id) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        return key != null && ForgeRegistries.ENCHANTMENTS.containsKey(key);
    }

    public static List<Entry> entries(ItemStack stack) {
        return entries(stack.getTag());
    }

    public static List<Entry> entries(CompoundTag root) {
        List<Entry> out = new ArrayList<>();
        if (root == null) return out;
        CompoundTag journal = root.getCompound(JOURNAL);
        for (String list : LISTS) {
            Map<String, Integer> levels = new LinkedHashMap<>();
            Set<String> invalid = new HashSet<>();
            for (Tag t : root.getList(list, Tag.TAG_COMPOUND)) {
                CompoundTag e = (CompoundTag) t;
                String id = e.getString("id");
                if (levels.put(id, (int) e.getShort("lvl")) != null || !e.contains("lvl", Tag.TAG_SHORT)) invalid.add(id);
            }
            CompoundTag originals = journal.getCompound(list);
            for (String id : originals.getAllKeys()) levels.putIfAbsent(id, null);
            levels.forEach((id, level) -> out.add(new Entry(list, id, level == null ? 0 : level,
                    originals.contains(id, Tag.TAG_ANY_NUMERIC) ? originals.getInt(id) : null, !invalid.contains(id) && consistent(journal, list, id, level))));
        }
        return out;
    }

    public static boolean apply(ItemStack stack, String list, String id, Action action) {
        CompoundTag root = stack.getTag();
        if (root == null) return false;
        boolean changed = apply(root, list, id, action, EnchantData::registered, x -> SwitcherPolicy.reason(x) == 0);
        if (changed && root.isEmpty()) stack.setTag(null);
        return changed;
    }

    static boolean apply(CompoundTag root, String list, String id, Action action, Predicate<String> known) {
        return apply(root, list, id, action, known, x -> true);
    }

    static boolean apply(CompoundTag root, String list, String id, Action action, Predicate<String> known, Predicate<String> allowed) {
        if (!LISTS.contains(list) || id.length() > 256 || !known.test(id) || !allowed.test(id)) return false;
        if (root.contains(JOURNAL) && !root.contains(JOURNAL, Tag.TAG_COMPOUND)) return false;
        if (root.contains(list)) {
            if (!root.contains(list, Tag.TAG_LIST)) return false;
            ListTag existing = (ListTag) root.get(list);
            if (!existing.isEmpty() && existing.getElementType() != Tag.TAG_COMPOUND) return false;
        }
        ListTag values = root.getList(list, Tag.TAG_COMPOUND);
        CompoundTag entry = null;
        for (Tag t : values) {
            CompoundTag candidate = (CompoundTag) t;
            if (candidate.getString("id").equals(id)) {
                if (entry != null) return false; // ambiguous malformed duplicate: never silently destroy NBT
                entry = candidate;
            }
        }
        if (entry != null && (!entry.contains("id", Tag.TAG_STRING) || !entry.contains("lvl", Tag.TAG_SHORT))) return false;
        CompoundTag journal = root.getCompound(JOURNAL);
        CompoundTag originals = journal.getCompound(list);
        if (!consistent(journal, list, id, entry == null ? null : (int) entry.getShort("lvl"))) return false;
        Integer original = originals.contains(id) ? originals.getInt(id) : null;
        Engine.Change change = Engine.plan(entry == null ? 0 : entry.getShort("lvl"), original, action);
        if (change == null) return false;
        if (change.level() == 0) values.remove(entry);
        else {
            if (entry == null) {
                entry = new CompoundTag();
                entry.putString("id", id);
                values.add(entry);
            }
            entry.putShort("lvl", (short) change.level());
        }
        if (values.isEmpty()) root.remove(list);
        else root.put(list, values);
        CompoundTag expected = journal.getCompound(EXPECTED);
        CompoundTag levels = expected.getCompound(list);
        if (change.original() == null) {
            originals.remove(id);
            levels.remove(id);
        } else {
            originals.putInt(id, change.original());
            levels.putInt(id, change.level());
        }
        putOrRemove(journal, list, originals);
        putOrRemove(expected, list, levels);
        putOrRemove(journal, EXPECTED, expected);
        putOrRemove(root, JOURNAL, journal);
        return true;
    }
}
