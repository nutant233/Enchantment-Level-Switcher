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

    public static void main(String[] args) throws Exception {
        // Standalone data harness: establish the environment queried by patched Minecraft static initialization.
        var loaderClass = net.neoforged.fml.loading.FMLLoader.class;
        var ctor = loaderClass.getDeclaredConstructor(ClassLoader.class, String[].class, net.neoforged.api.distmarker.Dist.class, boolean.class, java.nio.file.Path.class);
        ctor.setAccessible(true);
        var loader = ctor.newInstance(DataTest.class.getClassLoader(), new String[0], net.neoforged.api.distmarker.Dist.DEDICATED_SERVER, true, java.nio.file.Path.of("."));
        var loadingList = net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        var loadingField = loaderClass.getDeclaredField("loadingModList");
        loadingField.setAccessible(true);
        loadingField.set(loader, loadingList);
        var config = com.electronwill.nightconfig.core.CommentedConfig.inMemory();
        SwitcherConfig.SPEC.correct(config);
        SwitcherConfig.SPEC.acceptConfig(net.neoforged.fml.config.TestConfigAccess.loaded(config));
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var access = VanillaRegistries.createWorldLookup();
        PolicyTest.bindTags(access);
        net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(access).forEach(net.minecraft.core.component.DataComponentInitializers.PendingComponents::apply);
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
            corrupt.getCompoundOrEmpty(EditData.JOURNAL).getCompoundOrEmpty("enchantments").putInt(id, invalid);
            edge.set(DataComponents.CUSTOM_DATA, CustomData.of(corrupt));
            blocked(edge, access, 0);
        }
        incomplete.getCompoundOrEmpty(EditData.JOURNAL).remove("Expected");
        edge.set(DataComponents.CUSTOM_DATA, CustomData.of(incomplete));
        blocked(edge, access, 0);
        edge.remove(DataComponents.ENCHANTMENTS);
        blocked(edge, access, 0);
        edge.set(DataComponents.ENCHANTMENTS, m.toImmutable());
        CompoundTag bad = new CompoundTag();
        bad.putString(EditData.JOURNAL, "retain");
        edge.set(DataComponents.CUSTOM_DATA, CustomData.of(bad));
        before = edge.copy();
        check(!EditData.apply(edge, access, 0, "minecraft:sharpness", 1), "malformed namespace accepted");
        check(ItemStack.matches(before, edge), "malformed namespace changed");
        bad = new CompoundTag();
        CompoundTag badMod = new CompoundTag();
        badMod.putString("enchantments", "retain");
        bad.put(EditData.JOURNAL, badMod);
        edge.set(DataComponents.CUSTOM_DATA, CustomData.of(bad));
        before = edge.copy();
        check(!EditData.apply(edge, access, 0, "minecraft:sharpness", 0), "malformed list accepted");
        check(ItemStack.matches(before, edge), "malformed list changed");
        CompoundTag badList = new CompoundTag();
        badList.putString("minecraft:sharpness", "retain");
        badMod.put("enchantments", badList);
        bad.put(EditData.JOURNAL, badMod);
        edge.set(DataComponents.CUSTOM_DATA, CustomData.of(bad));
        before = edge.copy();
        check(!EditData.apply(edge, access, 0, "minecraft:sharpness", 2), "malformed level accepted");
        check(ItemStack.matches(before, edge), "malformed level changed");
        PolicyTest.run(access);
        System.out.println("DATA TESTS PASSED: conflict and incomplete record guards, per-ID isolation, non-mutating reads, original preservation, delete/restore, partial restore, custom data preservation/cleanup, unknown IDs, separate components");
    }
}
