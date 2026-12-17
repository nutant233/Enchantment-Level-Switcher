package io.github.nutant.enchantmentlevelswitcher;

import net.minecraft.nbt.*;

import io.github.nutant.enchantmentlevelswitcher.api.SwitcherTypes.Action;

public final class CoreTest {

    private static void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        for (int level = 1; level <= Short.MAX_VALUE; level++) {
            Engine.Change lowered = Engine.plan(level, null, Action.LOWER);
            require(level == 1 ? lowered == null : lowered.equals(new Engine.Change(level - 1, level)), "lower boundary");
            Engine.Change deleted = Engine.plan(level, null, Action.DELETE);
            require(deleted.equals(new Engine.Change(0, level)), "delete snapshot");
            require(Engine.plan(0, deleted.original(), Action.RESTORE).equals(new Engine.Change(level, null)), "restore snapshot");
        }
        require(Engine.plan(3, null, null) == null, "unknown action");
        CompoundTag root = new CompoundTag();
        root.putString("other", "untouched");
        for (String list : EnchantData.LISTS) {
            ListTag values = new ListTag();
            CompoundTag e = new CompoundTag();
            e.putString("id", "minecraft:sharpness");
            e.putShort("lvl", (short) 5);
            e.putString("extra", "preserved");
            values.add(e);
            root.put(list, values);
        }
        CompoundTag original = root.copy();
        require(!EnchantData.apply(root, "bad", "minecraft:sharpness", Action.DELETE, x -> true), "reject invalid list");
        require(root.equals(original), "no-op must not write journal");
        CompoundTag one = new CompoundTag();
        ListTag oneList = new ListTag();
        CompoundTag oneEntry = new CompoundTag();
        oneEntry.putString("id", "minecraft:sharpness");
        oneEntry.putShort("lvl", (short) 1);
        oneList.add(oneEntry);
        one.put("Enchantments", oneList);
        require(!EnchantData.apply(one, "Enchantments", "minecraft:sharpness", Action.LOWER, x -> true), "lower level one is disabled");
        require(!one.contains(EnchantData.JOURNAL), "failed lower does not journal");
        CompoundTag badOriginals = new CompoundTag();
        badOriginals.putInt("minecraft:sharpness", 40000);
        CompoundTag badJournal = new CompoundTag();
        badJournal.put("Enchantments", badOriginals);
        one.put(EnchantData.JOURNAL, badJournal);
        CompoundTag malformed = one.copy();
        require(!EnchantData.apply(one, "Enchantments", "minecraft:sharpness", Action.RESTORE, x -> true), "out of range original rejected");
        require(one.equals(malformed), "malformed original retained without mutation");
        for (int bad = 0; bad < 4; bad++) {
            CompoundTag invalid = original.copy();
            if (bad == 0) invalid.putString(EnchantData.JOURNAL, "keep");
            if (bad == 1) {
                CompoundTag j = new CompoundTag();
                j.putString("Enchantments", "keep");
                invalid.put(EnchantData.JOURNAL, j);
            }
            if (bad == 2) invalid.putString("Enchantments", "keep");
            if (bad == 3) {
                CompoundTag o = new CompoundTag();
                o.putDouble("minecraft:sharpness", 5.9);
                CompoundTag j = new CompoundTag();
                j.put("Enchantments", o);
                invalid.put(EnchantData.JOURNAL, j);
            }
            CompoundTag before = invalid.copy();
            require(!EnchantData.apply(invalid, "Enchantments", "minecraft:sharpness", Action.LOWER, x -> true), "malformed paths rejected");
            require(!EnchantData.apply(invalid, "Enchantments", "minecraft:sharpness", Action.RESTORE, x -> true), "malformed restore rejected");
            require(invalid.equals(before), "malformed NBT preserved exactly");
        }
        for (String list : EnchantData.LISTS) {
            require(EnchantData.apply(root, list, "minecraft:sharpness", Action.LOWER, x -> true), "lower");
            require(EnchantData.apply(root, list, "minecraft:sharpness", Action.LOWER, x -> true), "lower twice");
            require(root.getCompound(EnchantData.JOURNAL).getCompound(list).getInt("minecraft:sharpness") == 5, "original never overwritten");
            require(EnchantData.apply(root, list, "minecraft:sharpness", Action.RESTORE, x -> true), "restore lowered");
            require(root.getList(list, 10).getCompound(0).getString("extra").equals("preserved"), "entry metadata preserved");
            require(EnchantData.apply(root, list, "minecraft:sharpness", Action.DELETE, x -> true), "delete independently");
            require(!root.contains(list), "empty vanilla list cleaned");
            CompoundTag before = root.copy();
            require(!EnchantData.apply(root, list, "minecraft:sharpness", Action.RESTORE, x -> false), "unknown blocked");
            require(root.equals(before), "unknown record retained exactly");
            require(EnchantData.entries(root).stream().anyMatch(e -> e.list().equals(list) && e.level() == 0), "deleted row visible");
            require(EnchantData.apply(root, list, "minecraft:sharpness", Action.RESTORE, x -> true), "restore deleted");
        }
        require(!root.contains(EnchantData.JOURNAL), "empty journal removed");
        for (String list : EnchantData.LISTS) {
            String key = "minecraft:sharpness";
            CompoundTag adjusted = original.copy();
            require(EnchantData.apply(adjusted, list, key, Action.LOWER, x -> true), "initial lower");
            require(adjusted.getCompound(EnchantData.JOURNAL).getCompound("Expected").getCompound(list).getInt(key) == 4, "expected level saved");
            for (int level : new int[] { 1, 3, 5, 6, 10 }) {
                CompoundTag altered = adjusted.copy();
                altered.getList(list, 10).getCompound(0).putShort("lvl", (short) level);
                assertLocked(altered, list, key);
            }
            CompoundTag missing = adjusted.copy();
            missing.remove(list);
            assertLocked(missing, list, key);
            CompoundTag incomplete = adjusted.copy();
            incomplete.getCompound(EnchantData.JOURNAL).remove("Expected");
            assertLocked(incomplete, list, key);
            CompoundTag malformedPair = adjusted.copy();
            malformedPair.getCompound(EnchantData.JOURNAL).getCompound("Expected").getCompound(list).putString(key, "4");
            assertLocked(malformedPair, list, key);
            CompoundTag orphan = adjusted.copy();
            orphan.getCompound(EnchantData.JOURNAL).remove(list);
            assertLocked(orphan, list, key);
            require(EnchantData.apply(adjusted, list, key, Action.DELETE, x -> true), "delete after lower");
            CompoundTag readded = adjusted.copy();
            readded.put(list, original.getList(list, 10).copy());
            assertLocked(readded, list, key);
            readded.getList(list, 10).getCompound(0).putShort("lvl", (short) 0);
            assertLocked(readded, list, key);
            String other = list.equals("Enchantments") ? "StoredEnchantments" : "Enchantments";
            require(EnchantData.apply(readded, other, key, Action.LOWER, x -> true), "unrelated list still editable");
            require(EnchantData.apply(adjusted, list, key, Action.RESTORE, x -> true), "restore deleted after lowering");
            require(adjusted.getList(list, 10).getCompound(0).getShort("lvl") == 5 && !adjusted.contains(EnchantData.JOURNAL), "restore first level and clean both records");
        }
        CompoundTag duplicate = original.copy();
        duplicate.getList("Enchantments", 10).add(duplicate.getList("Enchantments", 10).getCompound(0).copy());
        CompoundTag duplicateBefore = duplicate.copy();
        require(!EnchantData.apply(duplicate, "Enchantments", "minecraft:sharpness", Action.DELETE, x -> true), "ambiguous duplicates rejected");
        require(duplicate.equals(duplicateBefore), "duplicate unchanged");
        require(root.getString("other").equals("untouched"), "unrelated NBT untouched");
        require(root.getList("Enchantments", 10).getCompound(0).getShort("lvl") == 5, "original restored");
        String id = "minecraft:sharpness";
        require(SwitcherPolicy.reason(id, true, false, java.util.List.of(), java.util.List.of()) == 0, "empty lists allow");
        require(SwitcherPolicy.reason(id, true, false, java.util.List.of(id), java.util.List.of()) == 0, "whitelist member allowed");
        require(SwitcherPolicy.reason(id, true, false, java.util.List.of("mod:other"), java.util.List.of()) == 3, "nonmember denied");
        require(SwitcherPolicy.reason(id, true, false, java.util.List.of(id), java.util.List.of(id)) == 2, "blacklist wins");
        require(SwitcherPolicy.reason("mod:curse", true, true, java.util.List.of("mod:curse"), java.util.List.of()) == 1, "modded curse always denied");
        require(SwitcherPolicy.reason(id, false, false, java.util.List.of(), java.util.List.of()) == 4, "unknown denied");
        for (String list : EnchantData.LISTS) for (Action action : Action.values()) {
            for (int reason = 1; reason <= 4; reason++) {
                CompoundTag blocked = original.copy();
                // Existing restore journal must survive all newly forbidden operations.
                CompoundTag originals = new CompoundTag();
                originals.putInt(id, 5);
                CompoundTag journal = new CompoundTag();
                journal.put(list, originals);
                blocked.put(EnchantData.JOURNAL, journal);
                CompoundTag before = blocked.copy();
                final int denial = reason;
                require(!EnchantData.apply(blocked, list, id, action, x -> true, x -> denial == 0), "policy denies every action");
                require(blocked.equals(before), "denied action preserves real NBT and journal exactly");
            }
        }
        System.out.println("PolicyTest passed: empty/whitelist/blacklist conflict/modded curse/unknown; all actions and both NBT lists preserve denied records");
        System.out.println("CoreTest passed: both vanilla lists, immutable originals, downgrade/delete/restore, unknown IDs, cleanup, unrelated NBT");
    }

    private static void assertLocked(CompoundTag root, String list, String id) {
        CompoundTag before = root.copy();
        require(EnchantData.entries(root).stream().anyMatch(e -> e.list().equals(list) && e.id().equals(id) && !e.consistent()), "mismatch visible in screen model");
        for (Action action : Action.values()) {
            require(!EnchantData.apply(root, list, id, action, x -> true), "mismatch must reject " + action);
            require(root.equals(before), "rejection preserves the entire item");
        }
    }
}
