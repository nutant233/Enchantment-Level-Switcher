package io.github.nutant.enchantmentlevelswitcher;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.EnchantmentTags;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

/** Server policy is evaluated on every mutation; clients receive only its decisions. */
public final class SwitcherConfig {

    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> WHITELIST, BLACKLIST;
    static {
        var builder = new ModConfigSpec.Builder();
        WHITELIST = builder.comment("Allowed enchantment IDs. Empty allows all non-curse enchantments.").defineListAllowEmpty("whitelist", List.<String>of(), () -> "minecraft:sharpness", SwitcherConfig::validId);
        BLACKLIST = builder.comment("Denied enchantment IDs. Overrides whitelist. Curses are always denied.").defineListAllowEmpty("blacklist", List.<String>of(), () -> "minecraft:sharpness", SwitcherConfig::validId);
        SPEC = builder.build();
    }

    private static boolean validId(Object value) {
        return value instanceof String id && id.contains(":") && Identifier.tryParse(id) != null;
    }

    public static String reason(HolderLookup.Provider access, String id) {
        return reason(access, id, WHITELIST.get(), BLACKLIST.get());
    }

    static String reason(HolderLookup.Provider access, String id, List<? extends String> whitelist, List<? extends String> blacklist) {
        var location = Identifier.tryParse(id);
        var holder = location == null ? java.util.Optional.<net.minecraft.core.Holder.Reference<net.minecraft.world.item.enchantment.Enchantment>>empty() : access.lookupOrThrow(Registries.ENCHANTMENT).get(ResourceKey.create(Registries.ENCHANTMENT, location));
        if (holder.isEmpty()) return "unknown";
        if (holder.get().is(EnchantmentTags.CURSE)) return "curse";
        if (blacklist.contains(id)) return "blacklist";
        if (!whitelist.isEmpty() && !whitelist.contains(id)) return "whitelist";
        return "";
    }

    private SwitcherConfig() {}
}
