package io.github.nutant.enchantmentlevelswitcher.forge;
import net.minecraftforge.fml.common.Mod;
@Mod(EnchantmentLevelSwitcher.ID)
public final class EnchantmentLevelSwitcher {
    public static final String ID = "enchantmentlevelswitcher";
    public EnchantmentLevelSwitcher() { SwitcherNetwork.register(); }
}
