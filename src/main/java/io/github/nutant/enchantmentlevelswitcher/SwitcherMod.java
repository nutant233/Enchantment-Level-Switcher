package io.github.nutant.enchantmentlevelswitcher;

import net.minecraftforge.fml.common.Mod;

@Mod(SwitcherMod.ID)
public final class SwitcherMod {

    public static final String ID = "enchantmentlevelswitcher";

    public SwitcherMod() {
        net.minecraftforge.fml.ModLoadingContext.get().registerConfig(net.minecraftforge.fml.config.ModConfig.Type.SERVER, SwitcherPolicy.SPEC, "enchantmentlevelswitcher-server.toml");
        SwitcherNetwork.register();
    }
}
