package io.github.nutant.enchantmentlevelswitcher.core;

/** Original levels belong to one specific vanilla enchantment list. */
public enum EnchantmentListType {
    ENCHANTMENTS("Enchantments"),
    STORED_ENCHANTMENTS("StoredEnchantments");

    private final String nbtKey;

    EnchantmentListType(String nbtKey) { this.nbtKey = nbtKey; }

    public String nbtKey() { return nbtKey; }
}
