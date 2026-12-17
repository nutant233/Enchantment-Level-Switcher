package io.github.nutant.enchantmentlevelswitcher;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;

/** Server-owned policy. Read the current server config for every operation. */
public final class SwitcherPolicy {

    public static final ForgeConfigSpec SPEC;
    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> WHITELIST;
    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> BLACKLIST;
    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        WHITELIST = builder.comment("Allowed registry IDs. Empty permits all registered non-curse enchantments.")
                .defineListAllowEmpty(List.of("whitelist"), () -> List.<String>of(), SwitcherPolicy::validId);
        BLACKLIST = builder.comment("Denied registry IDs. Overrides the whitelist; curses are always denied.")
                .defineListAllowEmpty(List.of("blacklist"), () -> List.<String>of(), SwitcherPolicy::validId);
        SPEC = builder.build();
    }

    private static boolean validId(Object value) {
        return value instanceof String s && s.contains(":") && ResourceLocation.tryParse(s) != null;
    }

    // 0 allowed, 1 curse, 2 blacklist, 3 whitelist, 4 unknown. Reasons are sent by the server.
    static int reason(String id, boolean known, boolean curse, List<? extends String> whitelist, List<? extends String> blacklist) {
        if (curse) return 1;
        if (blacklist.contains(id)) return 2;
        if (!known) return 4;
        if (!whitelist.isEmpty() && !whitelist.contains(id)) return 3;
        return 0;
    }

    public static int reason(String id) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        Enchantment enchantment = key == null ? null : ForgeRegistries.ENCHANTMENTS.getValue(key);
        boolean known = key != null && ForgeRegistries.ENCHANTMENTS.containsKey(key) && enchantment != null;
        return reason(id, known, known && enchantment.isCurse(), WHITELIST.get(), BLACKLIST.get());
    }

    private SwitcherPolicy() {}
}
