package io.github.nutant.enchantmentlevelswitcher;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.*;

import java.util.*;

final class PolicyTest {

    static void bindTags(HolderLookup.Provider access) throws Exception {
        // World lookup bootstraps registry values; bind the actual vanilla datapack tag in this standalone harness.
        var registry = access.lookupOrThrow(Registries.ENCHANTMENT);
        var bind = net.minecraft.core.Holder.Reference.class.getDeclaredMethod("bindTags", Collection.class);
        bind.setAccessible(true);
        registry.listElements().forEach(holder -> {
            try {
                bind.invoke(holder, List.of());
            } catch (ReflectiveOperationException e) {
                throw new RuntimeException(e);
            }
        });
        try (var reader = new java.io.InputStreamReader(Objects.requireNonNull(PolicyTest.class.getResourceAsStream("/data/minecraft/tags/enchantment/curse.json")))) {
            for (var value : com.google.gson.JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("values")) {
                var holder = registry.getOrThrow(ResourceKey.create(Registries.ENCHANTMENT, Identifier.parse(value.getAsString())));
                bind.invoke(holder, List.of(EnchantmentTags.CURSE));
            }
        }
    }

    static void run(HolderLookup.Provider access) throws Exception {
        DataTest.check(SwitcherConfig.SPEC.isLoaded(), "config not loaded");
        var registry = access.lookupOrThrow(Registries.ENCHANTMENT);
        var sharp = registry.getOrThrow(Enchantments.SHARPNESS);
        for (boolean white : List.of(false, true)) for (boolean included : List.of(false, true)) for (boolean black : List.of(false, true)) {
            SwitcherConfig.WHITELIST.set(white ? List.of(included ? "minecraft:sharpness" : "other:modded") : List.of());
            SwitcherConfig.BLACKLIST.set(black ? List.of("minecraft:sharpness") : List.of());
            boolean allowed = !black && (!white || included);
            DataTest.check(SwitcherConfig.reason(access, "minecraft:sharpness").isEmpty() == allowed, "policy matrix");
            for (int action = 0; action < 3; action++) {
                ItemStack stack = stack(sharp);
                var before = stack.copy();
                boolean changed = EditData.apply(stack, access, 0, "minecraft:sharpness", action);
                DataTest.check(changed == allowed, "apply matrix action=" + action);
                if (!allowed) DataTest.check(ItemStack.matches(before, stack), "denial changed originals");
            }
        }
        SwitcherConfig.WHITELIST.set(List.of("minecraft:binding_curse", "minecraft:vanishing_curse"));
        SwitcherConfig.BLACKLIST.set(List.of());
        for (var key : List.of(Enchantments.BINDING_CURSE, Enchantments.VANISHING_CURSE)) {
            var curse = registry.getOrThrow(key);
            String id = key.identifier().toString();
            DataTest.check(curse.is(EnchantmentTags.CURSE), "real curse tag missing");
            DataTest.check(SwitcherConfig.reason(access, id).equals("curse"), "curse whitelist bypass");
            for (int bucket = 0; bucket < 2; bucket++) for (int action = 0; action < 3; action++) {
                ItemStack stack = stack(curse);
                if (bucket == 1) {
                    stack.set(DataComponents.STORED_ENCHANTMENTS, stack.get(DataComponents.ENCHANTMENTS));
                    stack.remove(DataComponents.ENCHANTMENTS);
                    var root = stack.get(DataComponents.CUSTOM_DATA).copyTag();
                    var mod = root.getCompoundOrEmpty(EditData.JOURNAL);
                    mod.put("stored_enchantments", mod.getCompoundOrEmpty("enchantments"));
                    mod.remove("enchantments");
                    var expected = mod.getCompoundOrEmpty("Expected");
                    expected.put("stored_enchantments", expected.getCompoundOrEmpty("enchantments"));
                    expected.remove("enchantments");
                    stack.set(DataComponents.CUSTOM_DATA, CustomData.of(root));
                }
                if (action == 2) {
                    stack.remove(EditData.type(bucket));
                    var root = EditData.root(stack);
                    root.getCompoundOrEmpty(EditData.JOURNAL).getCompoundOrEmpty("Expected").getCompoundOrEmpty(EditData.key(bucket)).putInt(id, 0);
                    stack.set(DataComponents.CUSTOM_DATA, CustomData.of(root));
                }
                var before = stack.copy();
                DataTest.check(!EditData.apply(stack, access, bucket, id, action), "curse action allowed");
                DataTest.check(ItemStack.matches(before, stack), "curse original lost");
            }
        }
        SwitcherConfig.WHITELIST.set(List.of());
        SwitcherConfig.BLACKLIST.set(List.of());
        var state = new SwitcherMod.State(UUID.randomUUID(), 2, ItemStack.EMPTY, true, Map.of("minecraft:sharpness", "", "minecraft:binding_curse", "curse"));
        var buffer = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), net.minecraft.core.RegistryAccess.EMPTY);
        try {
            SwitcherMod.State.CODEC.encode(buffer, state);
            var decoded = SwitcherMod.State.CODEC.decode(buffer);
            DataTest.check(decoded.restrictions().equals(state.restrictions()) && ItemStack.matches(decoded.stack(), state.stack()) && decoded.token().equals(state.token()), "state policy codec");
        } finally {
            buffer.release();
        }
        System.out.println("POLICY TESTS PASSED: loaded config, whitelist/blacklist matrix, real curse tags, all actions/components, original preservation, state codec");
    }

    static ItemStack stack(net.minecraft.core.Holder<Enchantment> holder) {
        ItemStack stack = new ItemStack(Items.DIAMOND_SWORD);
        var mutable = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        mutable.set(holder, 3);
        stack.set(DataComponents.ENCHANTMENTS, mutable.toImmutable());
        var root = new CompoundTag();
        var mod = new CompoundTag();
        var list = new CompoundTag();
        String id = holder.unwrapKey().orElseThrow().identifier().toString();
        list.putInt(id, 5);
        var expected = new CompoundTag();
        var last = new CompoundTag();
        last.putInt(id, 3);
        expected.put("enchantments", last);
        mod.put("Expected", expected);
        mod.put("enchantments", list);
        root.put(EditData.JOURNAL, mod);
        root.putString("other", "preserve");
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(root));
        return stack;
    }
}
