# Enchantment Level Switcher

[简体中文](README.zh-CN.md)

Hold an enchanted item in your main hand and press **G** to adjust its enchantments. For example, lower Sharpness V to IV on a sword, then restore it to V whenever you like. Other enchantments on the sword stay the same.

## Features

- **Lower a level.** Reduce an enchantment by one level at a time, down to level I.
- **Remove an enchantment.** Remove just the enchantment you select, even from an enchanted book.
- **Restore the original level.** The item remembers the level before your first change. You can restore an enchantment even after removing it.

Changes cost no experience or materials. You can rebind **G** in Controls.

If another mod changes an enchantment after you adjust it, further changes to that enchantment are blocked until it matches the last adjustment. Other enchantments remain available.

## Server settings

Curses cannot be changed. In `enchantmentlevelswitcher-server.toml`, leave `whitelist` empty to allow all other enchantments or list specific IDs such as `minecraft:sharpness`. Entries in `blacklist` always take priority.
