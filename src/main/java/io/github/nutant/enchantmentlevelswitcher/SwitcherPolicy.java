package io.github.nutant.enchantmentlevelswitcher;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.tags.EnchantmentTags;
import net.neoforged.neoforge.common.ModConfigSpec;

import io.github.nutant.enchantmentlevelswitcher.api.SwitcherTypes.Reason;

import java.util.*;

/** Server-owned policy; the data mutation boundary always checks the current config. */
public final class SwitcherPolicy {

    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> WHITELIST, BLACKLIST;
    static {
        var b = new ModConfigSpec.Builder();
        WHITELIST = b.comment("Registry IDs allowed to edit. Empty allows all non-curses unless blacklisted.").defineListAllowEmpty("whitelist", List.<String>of(), () -> "minecraft:sharpness", SwitcherPolicy::validId);
        BLACKLIST = b.comment("Registry IDs forbidden to edit. Overrides whitelist. Curses are always forbidden.").defineListAllowEmpty("blacklist", List.<String>of(), () -> "minecraft:sharpness", SwitcherPolicy::validId);
        SPEC = b.build();
    }

    private static boolean validId(Object value) {
        return value instanceof String s && s.contains(":") && ResourceLocation.tryParse(s) != null;
    }

    public static Reason reason(HolderLookup.Provider access, String id) {
        return reason(access, id, SPEC.isLoaded() ? WHITELIST.get() : List.of(), SPEC.isLoaded() ? BLACKLIST.get() : List.of());
    }

    static Reason reason(HolderLookup.Provider access, String id, List<? extends String> white, List<? extends String> black) {
        var location = ResourceLocation.tryParse(id);
        var holder = location == null ? Optional.<net.minecraft.core.Holder.Reference<net.minecraft.world.item.enchantment.Enchantment>>empty() : access.lookupOrThrow(Registries.ENCHANTMENT).get(ResourceKey.create(Registries.ENCHANTMENT, location));
        if (holder.isEmpty()) return Reason.UNKNOWN;
        if (holder.get().is(EnchantmentTags.CURSE)) return Reason.CURSE;
        if (black.contains(id)) return Reason.BLACKLISTED;
        if (!white.isEmpty() && !white.contains(id)) return Reason.NOT_WHITELISTED;
        return Reason.ALLOWED;
    }

    private SwitcherPolicy() {}
}
