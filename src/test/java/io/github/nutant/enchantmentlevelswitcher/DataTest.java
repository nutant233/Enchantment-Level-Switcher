package io.github.nutant.enchantmentlevelswitcher;

import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.nbt.*;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.*;

import io.github.nutant.enchantmentlevelswitcher.api.SwitcherTypes.Reason;

public class DataTest {

    static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    static void blocked(ItemStack stack, net.minecraft.core.HolderLookup.Provider access, int list) {
        var before = stack.copy();
        var row = EditData.rows(stack, access).stream().filter(r -> r.list() == list && r.id().equals("minecraft:sharpness")).findFirst().orElseThrow();
        for (int action = 0; action < 3; action++) {
            check(Engine.plan(row, action).isEmpty(), "conflicting button enabled");
            check(!EditData.apply(stack, access, list, row.id(), action), "accepted conflict");
            check(ItemStack.matches(before, stack), "conflict wrote data");
        }
    }

    public static void main(String[] args) {
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var access = VanillaRegistries.createLookup();
        var holder = access.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS);
        ItemStack stack = new ItemStack(Items.DIAMOND_SWORD);
        var m = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        m.set(holder, 5);
        stack.set(DataComponents.ENCHANTMENTS, m.toImmutable());
        CompoundTag other = new CompoundTag();
        other.putString("other", "preserve");
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(other));
        ItemStack before = stack.copy();
        EditData.rows(stack, access);
        check(ItemStack.matches(before, stack), "read wrote data");
        check(EditData.apply(stack, access, 0, "minecraft:sharpness", 0), "decrease");
        check(EditData.apply(stack, access, 0, "minecraft:sharpness", 0), "decrease twice");
        check(EditData.rows(stack, access).getFirst().original() == 5, "overwrote original");
        check(EditData.apply(stack, access, 0, "minecraft:sharpness", 2), "restore still present");
        check(stack.get(DataComponents.CUSTOM_DATA).copyTag().equals(other), "custom data differs");
        check(EditData.apply(stack, access, 0, "minecraft:sharpness", 1), "delete");
        check(EditData.rows(stack, access).getFirst().level() == 0, "deleted row");
        check(EditData.apply(stack, access, 0, "minecraft:sharpness", 2), "restore deleted");
        stack.remove(DataComponents.CUSTOM_DATA);
        EditData.apply(stack, access, 0, "minecraft:sharpness", 0);
        EditData.apply(stack, access, 0, "minecraft:sharpness", 2);
        check(!stack.has(DataComponents.CUSTOM_DATA), "empty custom data");
        CompoundTag data = new CompoundTag(), mod = new CompoundTag(), list = new CompoundTag();
        list.putInt("missing:unknown", 7);
        mod.put("enchantments", list);
        data.put(EditData.JOURNAL, mod);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        before = stack.copy();
        check(!EditData.apply(stack, access, 0, "missing:unknown", 2), "unknown restored");
        check(ItemStack.matches(before, stack), "unknown lost");
        m = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        m.set(holder, 3);
        stack.set(DataComponents.STORED_ENCHANTMENTS, m.toImmutable());
        EditData.apply(stack, access, 1, "minecraft:sharpness", 1);
        check(stack.get(DataComponents.ENCHANTMENTS).getLevel(holder) == 5, "lists mixed");
        EditData.apply(stack, access, 1, "minecraft:sharpness", 2);
        check(stack.get(DataComponents.STORED_ENCHANTMENTS).getLevel(holder) == 3, "stored restore");
        ItemStack edge = new ItemStack(Items.DIAMOND_SWORD);
        m = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        m.set(holder, 1);
        edge.set(DataComponents.ENCHANTMENTS, m.toImmutable());
        before = edge.copy();
        check(!EditData.apply(edge, access, 0, "minecraft:sharpness", 0), "lower one must not delete");
        check(!EditData.apply(edge, access, 0, "minecraft:sharpness", 2), "restore absent record");
        check(ItemStack.matches(before, edge), "no-op wrote");
        m.set(holder, 5);
        edge.set(DataComponents.ENCHANTMENTS, m.toImmutable());
        EditData.apply(edge, access, 0, "minecraft:sharpness", 0);
        String id = "minecraft:sharpness";
        for (int external : new int[] { 7, 6, 5, 3, 0 }) {
            m.set(holder, external);
            edge.set(DataComponents.ENCHANTMENTS, m.toImmutable());
            blocked(edge, access, 0);
        }
        m.set(holder, 4);
        edge.set(DataComponents.ENCHANTMENTS, m.toImmutable());
        check(EditData.apply(edge, access, 0, id, 1), "delete after lower");
        m.set(holder, 4);
        edge.set(DataComponents.ENCHANTMENTS, m.toImmutable());
        blocked(edge, access, 0);
        var otherHolder = access.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.UNBREAKING);
        m.set(otherHolder, 3);
        edge.set(DataComponents.ENCHANTMENTS, m.toImmutable());
        check(EditData.apply(edge, access, 0, "minecraft:unbreaking", 0), "conflict blocked other id");
        blocked(edge, access, 0);
        check(EditData.apply(edge, access, 0, "minecraft:unbreaking", 2), "other id restore");
        edge.set(DataComponents.STORED_ENCHANTMENTS, m.toImmutable());
        check(EditData.apply(edge, access, 1, id, 0), "conflict blocked other list");
        blocked(edge, access, 0);
        check(EditData.apply(edge, access, 1, id, 2), "other list restore");
        edge.remove(DataComponents.ENCHANTMENTS);
        check(EditData.apply(edge, access, 0, id, 2), "restore after re-removal");
        check(edge.get(DataComponents.ENCHANTMENTS).getLevel(holder) == 5, "lost original after delete");
        check(EditData.apply(edge, access, 0, id, 0), "prepare incomplete record");
        var incomplete = EditData.root(edge);
        for (int invalid : new int[] { 4, 3 }) {
            var corrupt = incomplete.copy();
            corrupt.getCompound(EditData.JOURNAL).getCompound("enchantments").putInt(id, invalid);
            edge.set(DataComponents.CUSTOM_DATA, CustomData.of(corrupt));
            blocked(edge, access, 0);
        }
        incomplete.getCompound(EditData.JOURNAL).remove("Expected");
        edge.set(DataComponents.CUSTOM_DATA, CustomData.of(incomplete));
        blocked(edge, access, 0);
        edge.remove(DataComponents.ENCHANTMENTS);
        blocked(edge, access, 0);
        edge.set(DataComponents.ENCHANTMENTS, m.toImmutable());
        ItemStack deleted = new ItemStack(Items.ENCHANTED_BOOK);
        m = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        m.set(holder, 2);
        deleted.set(DataComponents.STORED_ENCHANTMENTS, m.toImmutable());
        check(EditData.apply(deleted, access, 1, "minecraft:sharpness", 1), "book delete");
        before = deleted.copy();
        check(!EditData.apply(deleted, access, 1, "minecraft:sharpness", 1), "repeat delete");
        check(!EditData.apply(deleted, access, 1, "minecraft:sharpness", 0), "lower deleted");
        check(ItemStack.matches(before, deleted), "deleted no-op wrote");
        check(!EditData.rows(deleted, access).isEmpty(), "fully deleted item cannot open");
        check(EditData.apply(deleted, access, 1, "minecraft:sharpness", 2), "book restore");
        for (int malformed = 0; malformed < 5; malformed++) {
            CompoundTag corrupt = new CompoundTag(), ns = new CompoundTag(), entries = new CompoundTag();
            if (malformed == 0) corrupt.putString(EditData.JOURNAL, "keep");
            else if (malformed == 1) {
                ns.putString("enchantments", "keep");
                corrupt.put(EditData.JOURNAL, ns);
            } else {
                if (malformed == 2) entries.putString("minecraft:sharpness", "keep");
                else entries.putInt("minecraft:sharpness", malformed == 3 ? 0 : 256);
                ns.put("enchantments", entries);
                corrupt.put(EditData.JOURNAL, ns);
            }
            edge.set(DataComponents.CUSTOM_DATA, CustomData.of(corrupt));
            before = edge.copy();
            for (int action = 0; action < 3; action++) check(!EditData.apply(edge, access, 0, "minecraft:sharpness", action), "malformed accepted " + malformed);
            check(ItemStack.matches(before, edge), "malformed data changed");
        }
        policyTests(access);
        System.out.println("DATA TESTS PASSED: conflict and incomplete record guards, per-ID isolation, non-mutating reads, original preservation, delete/restore, partial restore, custom data preservation/cleanup, unknown IDs, separate components");
    }

    static void policyTests(net.minecraft.core.HolderLookup.Provider access) {
        var config = com.electronwill.nightconfig.core.CommentedConfig.inMemory();
        config.set("whitelist", java.util.List.of());
        config.set("blacklist", java.util.List.of());
        SwitcherPolicy.SPEC.correct(config);
        SwitcherPolicy.SPEC.acceptConfig(net.neoforged.fml.config.TestConfigAccess.loaded(config));
        check(SwitcherPolicy.SPEC.isLoaded(), "real server config not loaded");
        String id = "minecraft:sharpness";
        var registry = access.lookupOrThrow(Registries.ENCHANTMENT);
        var sharp = registry.getOrThrow(Enchantments.SHARPNESS);
        for (boolean whiteEmpty : new boolean[] { true, false }) for (boolean whiteContains : new boolean[] { true, false }) for (boolean blackContains : new boolean[] { true, false }) {
            SwitcherPolicy.WHITELIST.set(whiteEmpty ? java.util.List.of() : java.util.List.of(whiteContains ? id : "minecraft:efficiency"));
            SwitcherPolicy.BLACKLIST.set(blackContains ? java.util.List.of(id) : java.util.List.of());
            var expected = blackContains ? Reason.BLACKLISTED : !whiteEmpty && !whiteContains ? Reason.NOT_WHITELISTED : Reason.ALLOWED;
            check(SwitcherPolicy.reason(access, id) == expected, "policy matrix");
            for (int list = 0; list < 2; list++) for (int action = 0; action < 3; action++) {
                ItemStack item = new ItemStack(Items.ENCHANTED_BOOK);
                var ench = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
                ench.set(sharp, 3);
                item.set(EditData.type(list), ench.toImmutable());
                CompoundTag root = new CompoundTag(), ns = new CompoundTag(), originals = new CompoundTag();
                originals.putInt(id, 5);
                CompoundTag expectedLevels = new CompoundTag(), last = new CompoundTag();
                last.putInt(id, 3);
                expectedLevels.put(EditData.key(list), last);
                ns.put("Expected", expectedLevels);
                ns.put(EditData.key(list), originals);
                root.put(EditData.JOURNAL, ns);
                item.set(DataComponents.CUSTOM_DATA, CustomData.of(root));
                ItemStack before = item.copy();
                boolean changed = EditData.apply(item, access, list, id, action);
                check(changed == (expected == Reason.ALLOWED), "forged operation permission");
                if (!changed) {
                    check(ItemStack.matches(before, item), "denied request mutated data");
                    check(EditData.rows(item, access).getFirst().recorded(), "denied record lost");
                }
            }
        }
        // VanillaRegistries does not load datapack tags: bind the shipped Minecraft curse tag.
        try (var input = DataTest.class.getResourceAsStream("/data/minecraft/tags/enchantment/curse.json")) {
            check(input != null, "vanilla curse tag resource missing");
            var json = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(input, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            for (var value : json.getAsJsonArray("values")) {
                var key = net.minecraft.resources.ResourceKey.create(Registries.ENCHANTMENT, net.minecraft.resources.ResourceLocation.parse(value.getAsString()));
                net.minecraft.core.TestTagAccess.bind(registry.getOrThrow(key), net.minecraft.tags.EnchantmentTags.CURSE);
            }
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
        for (var curseKey : java.util.List.of(Enchantments.BINDING_CURSE, Enchantments.VANISHING_CURSE)) {
            var curse = registry.getOrThrow(curseKey);
            String curseId = curseKey.location().toString();
            check(curse.is(net.minecraft.tags.EnchantmentTags.CURSE), "real curse tag missing");
            SwitcherPolicy.WHITELIST.set(java.util.List.of(curseId));
            SwitcherPolicy.BLACKLIST.set(java.util.List.of(curseId));
            check(SwitcherPolicy.reason(access, curseId) == Reason.CURSE, "curse precedence");
            SwitcherPolicy.BLACKLIST.set(java.util.List.of());
            for (int list = 0; list < 2; list++) {
                ItemStack item = new ItemStack(Items.ENCHANTED_BOOK);
                var ench = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
                ench.set(curse, 2);
                item.set(EditData.type(list), ench.toImmutable());
                CompoundTag root = new CompoundTag(), ns = new CompoundTag(), originals = new CompoundTag();
                originals.putInt(curseId, 3);
                CompoundTag expectedLevels = new CompoundTag(), last = new CompoundTag();
                last.putInt(curseId, 2);
                expectedLevels.put(EditData.key(list), last);
                ns.put("Expected", expectedLevels);
                ns.put(EditData.key(list), originals);
                root.put(EditData.JOURNAL, ns);
                item.set(DataComponents.CUSTOM_DATA, CustomData.of(root));
                ItemStack before = item.copy();
                for (int action = 0; action < 3; action++) check(!EditData.apply(item, access, list, curseId, action), "curse forged request");
                check(ItemStack.matches(before, item), "curse changed");
                item.set(EditData.type(list), ItemEnchantments.EMPTY);
                last.putInt(curseId, 0);
                item.set(DataComponents.CUSTOM_DATA, CustomData.of(root));
                before = item.copy();
                check(!EditData.apply(item, access, list, curseId, 2), "deleted curse restored");
                check(ItemStack.matches(before, item) && EditData.rows(item, access).getFirst().recorded(), "deleted curse record lost");
            }
        }
        SwitcherPolicy.WHITELIST.set(java.util.List.of());
        SwitcherPolicy.BLACKLIST.set(java.util.List.of());
        check(SwitcherPolicy.reason(access, id) == Reason.ALLOWED, "live config unblock");
        check(SwitcherPolicy.reason(access, "missing:unknown") == Reason.UNKNOWN, "unknown policy");
        System.out.println("POLICY TESTS PASSED: actual registry curse tags, live SERVER config matrix, blacklist priority, both components/all forged actions unchanged, retained deleted curse records");
    }
}
