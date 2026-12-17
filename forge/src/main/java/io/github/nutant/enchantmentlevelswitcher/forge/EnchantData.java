package io.github.nutant.enchantmentlevelswitcher.forge;

import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.*;
import java.util.function.Predicate;

/** Edits only the chosen vanilla list and our own original-level journal. */
public final class EnchantData {
    public static final String JOURNAL = "enchantmentlevelswitcher";
    public static final String EXPECTED = "Expected";
    public static final List<String> LISTS = List.of("Enchantments", "StoredEnchantments");
    public enum Action { LOWER, DELETE, RESTORE }
    public record Entry(String list, String id, int level, Integer original) {}
    private EnchantData() {}
    public static boolean registered(String id) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        return key != null && ForgeRegistries.ENCHANTMENTS.containsKey(key);
    }
    public static List<Entry> entries(ItemStack stack) { return entries(stack.getTag()); }
    public static List<Entry> entries(CompoundTag root) {
        List<Entry> out = new ArrayList<>();
        if (root == null) return out;
        CompoundTag journal = root.getCompound(JOURNAL);
        for (String list : LISTS) {
            Map<String,Integer> levels = new LinkedHashMap<>();
            for (Tag t : root.getList(list, Tag.TAG_COMPOUND)) {
                CompoundTag e = (CompoundTag)t;
                levels.put(e.getString("id"), (int)e.getShort("lvl"));
            }
            CompoundTag originals = journal.getCompound(list);
            for (String id : originals.getAllKeys()) levels.putIfAbsent(id, 0);
            levels.forEach((id, level) -> out.add(new Entry(list,id,level,
                    originals.contains(id, Tag.TAG_ANY_NUMERIC) ? originals.getInt(id) : null)));
        }
        return out;
    }
    public static boolean apply(ItemStack stack, String list, String id, Action action) {
        CompoundTag root = stack.getTag();
        if (root == null) return false;
        boolean changed = apply(root,list,id,action,EnchantData::registered);
        if (changed && root.isEmpty()) stack.setTag(null);
        return changed;
    }
    static boolean apply(CompoundTag root, String list, String id, Action action, Predicate<String> known) {
        if (!LISTS.contains(list) || id.length() > 256) return false;
        if (root.contains(JOURNAL) && !root.contains(JOURNAL,Tag.TAG_COMPOUND)) return false;
        CompoundTag existingJournal = root.getCompound(JOURNAL);
        if (existingJournal.contains(list) && !existingJournal.contains(list,Tag.TAG_COMPOUND)) return false;
        if (root.contains(list)) {
            if (!root.contains(list,Tag.TAG_LIST)) return false;
            ListTag existing = (ListTag)root.get(list);
            if (!existing.isEmpty() && existing.getElementType() != Tag.TAG_COMPOUND) return false;
        }
        ListTag values = root.getList(list,Tag.TAG_COMPOUND);
        CompoundTag entry = null;
        for (Tag t : values) {
            CompoundTag candidate = (CompoundTag)t;
            if (candidate.getString("id").equals(id)) {
                if (entry != null) return false; // ambiguous malformed duplicate: never silently destroy NBT
                entry = candidate;
            }
        }
        if (entry != null && (!entry.contains("id",Tag.TAG_STRING) || !entry.contains("lvl",Tag.TAG_SHORT))) return false;
        CompoundTag journal = root.getCompound(JOURNAL);
        CompoundTag originals = journal.getCompound(list);
        if (journal.contains(EXPECTED) && !journal.contains(EXPECTED,Tag.TAG_COMPOUND)) return false;
        CompoundTag expected = journal.getCompound(EXPECTED);
        if (expected.contains(list) && !expected.contains(list,Tag.TAG_COMPOUND)) return false;
        CompoundTag levels = expected.getCompound(list);
        if (originals.contains(id) != levels.contains(id)) return false;
        if (originals.contains(id)) {
            if (!originals.contains(id,Tag.TAG_INT) || !levels.contains(id,Tag.TAG_INT)) return false;
            int last = levels.getInt(id);
            if (last < 0 || last >= originals.getInt(id) || originals.getInt(id) > Short.MAX_VALUE) return false;
            if (last == 0 ? entry != null : entry == null || entry.getShort("lvl") != last) return false;
        }
        if (action == Action.RESTORE) {
            if (!originals.contains(id,Tag.TAG_ANY_NUMERIC) || !known.test(id)) return false;
            int level = originals.getInt(id);
            if (level < 1 || level > 32767) return false;
            if (entry == null) { entry = new CompoundTag(); entry.putString("id",id); values.add(entry); }
            entry.putShort("lvl",(short)level);
            root.put(list,values);
            levels.remove(id);
            if (levels.isEmpty()) expected.remove(list);
            if (expected.isEmpty()) journal.remove(EXPECTED);
            originals.remove(id);
            if (originals.isEmpty()) journal.remove(list); else journal.put(list,originals);
            if (journal.isEmpty()) root.remove(JOURNAL); else root.put(JOURNAL,journal);
            return true;
        }
        if (entry == null || entry.getShort("lvl") <= 0) return false;
        if (action == Action.LOWER && entry.getShort("lvl") <= 1) return false;
        int level = entry.getShort("lvl");
        if (!originals.contains(id)) originals.putInt(id,level);
        int target = action == Action.DELETE ? 0 : level - 1;
        levels.putInt(id,target);
        expected.put(list,levels);
        journal.put(EXPECTED,expected);
        journal.put(list,originals);
        root.put(JOURNAL,journal);
        if (target == 0) values.remove(entry);
        else entry.putShort("lvl",(short)target);
        if (values.isEmpty()) root.remove(list); else root.put(list,values);
        return true;
    }
}
