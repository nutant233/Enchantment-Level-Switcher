package io.github.nutant.enchantmentlevelswitcher;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.*;

import io.github.nutant.enchantmentlevelswitcher.api.SwitcherTypes.Reason;
import io.github.nutant.enchantmentlevelswitcher.api.SwitcherTypes.Row;

import java.util.*;

/** All reads are non-mutating. Original and expected levels are indexed by component and registry ID. */
public final class EditData {

    public static final String NS = "enchantmentlevelswitcher";
    public static final String JOURNAL = "enchantmentlevelswitcher";

    public static DataComponentType<ItemEnchantments> type(int list) {
        return list == 0 ? DataComponents.ENCHANTMENTS : DataComponents.STORED_ENCHANTMENTS;
    }

    static String key(int list) {
        return list == 0 ? "enchantments" : "stored_enchantments";
    }

    static CompoundTag root(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    private static boolean validContainer(CompoundTag parent, String key) {
        return !parent.contains(key) || parent.get(key) instanceof CompoundTag;
    }

    private static boolean matchesExpected(CompoundTag last, String id, Integer current, int original) {
        if (!(last.get(id) instanceof IntTag)) return false;
        int expected = last.getInt(id);
        return expected == 0 ? current == null : expected > 0 && expected < original && current != null && current == expected;
    }

    public static List<Row> rows(ItemStack stack, HolderLookup.Provider access) {
        List<Row> result = new ArrayList<>();
        CompoundTag custom = root(stack);
        CompoundTag saved = custom.getCompound(JOURNAL);
        CompoundTag expected = saved.getCompound("Expected");
        boolean valid = validContainer(custom, JOURNAL) && validContainer(saved, "Expected");
        var registry = access.lookupOrThrow(Registries.ENCHANTMENT);
        for (int list = 0; list < 2; list++) {
            Map<String, Integer> current = new TreeMap<>();
            for (var e : stack.getOrDefault(type(list), ItemEnchantments.EMPTY).entrySet()) e.getKey().unwrapKey().ifPresent(k -> current.put(k.location().toString(), e.getIntValue()));
            CompoundTag originals = saved.getCompound(key(list));
            CompoundTag last = expected.getCompound(key(list));
            boolean validList = valid && validContainer(saved, key(list)) && validContainer(expected, key(list));
            Set<String> ids = new TreeSet<>(current.keySet());
            ids.addAll(originals.getAllKeys());
            for (String id : ids) {
                var location = ResourceLocation.tryParse(id);
                boolean known = location != null && registry.get(net.minecraft.resources.ResourceKey.create(Registries.ENCHANTMENT, location)).isPresent();
                int level = current.getOrDefault(id, 0);
                boolean recorded = originals.contains(id);
                int original = originals.get(id) instanceof IntTag ? originals.getInt(id) : recorded ? -1 : level;

                boolean matches = recorded ? original > 0 && original <= 255 && matchesExpected(last, id, current.get(id), original) : !last.contains(id);
                result.add(new Row(list, id, level, original, known && location.toString().equals(id), recorded, validList && matches));
            }
        }
        return result;
    }

    public static boolean apply(ItemStack stack, HolderLookup.Provider access, int list, String id, int action) {
        if (list < 0 || list > 1 || action < 0 || action > 2 || SwitcherPolicy.reason(access, id) != Reason.ALLOWED) return false;
        Row row = rows(stack, access).stream().filter(r -> r.list() == list && r.id().equals(id)).findFirst().orElse(null);
        var edit = Engine.plan(row, action);
        if (edit.isEmpty()) return false;
        int target = edit.get().target();
        CompoundTag custom = root(stack), mod = custom.getCompound(JOURNAL);
        CompoundTag originals = mod.getCompound(key(list));
        CompoundTag expected = mod.getCompound("Expected"), last = expected.getCompound(key(list));
        if (edit.get().clearOriginal()) {
            originals.remove(id);
            last.remove(id);
        } else {
            originals.putInt(id, row.original());
            last.putInt(id, target);
        }
        if (last.isEmpty()) expected.remove(key(list));
        else expected.put(key(list), last);
        if (expected.isEmpty()) mod.remove("Expected");
        else mod.put("Expected", expected);
        if (originals.isEmpty()) mod.remove(key(list));
        else mod.put(key(list), originals);
        if (mod.isEmpty()) custom.remove(JOURNAL);
        else custom.put(JOURNAL, mod);
        Holder<Enchantment> holder = access.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(net.minecraft.resources.ResourceKey.create(Registries.ENCHANTMENT, ResourceLocation.parse(id)));
        ItemEnchantments.Mutable mutable = new ItemEnchantments.Mutable(stack.getOrDefault(type(list), ItemEnchantments.EMPTY));
        mutable.set(holder, target);
        if (target != row.level()) stack.set(type(list), mutable.toImmutable());
        if (custom.isEmpty()) stack.remove(DataComponents.CUSTOM_DATA);
        else stack.set(DataComponents.CUSTOM_DATA, CustomData.of(custom));
        return true;
    }
}
