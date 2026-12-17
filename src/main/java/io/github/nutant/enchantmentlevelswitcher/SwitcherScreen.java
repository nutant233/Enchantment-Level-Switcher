package io.github.nutant.enchantmentlevelswitcher;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraftforge.registries.ForgeRegistries;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.nutant.enchantmentlevelswitcher.api.SwitcherTypes.Action;
import io.github.nutant.enchantmentlevelswitcher.api.SwitcherTypes.Entry;

import java.util.*;

final class SwitcherScreen extends Screen {

    final UUID token;
    private List<Entry> rows;
    private Map<String, Integer> reasons;

    private boolean allowed(Entry e) {
        return e.consistent() && reasons.getOrDefault(e.id(), 4) == 0;
    }

    private final int[] scroll = { 0, 0 };
    private int visible, left, top, panelWidth, columnWidth;

    SwitcherScreen(UUID token, ItemStack stack, Map<String, Integer> reasons) {
        super(new net.minecraft.network.chat.TranslatableComponent("screen.enchantmentlevelswitcher.title"));
        this.token = token;
        this.reasons = Map.copyOf(reasons);
        rows = EnchantData.entries(stack);
    }

    void update(ItemStack stack, Map<String, Integer> reasons) {
        this.reasons = Map.copyOf(reasons);
        rows = EnchantData.entries(stack);
        init(minecraft, width, height);
    }

    private List<Entry> column(int n) {
        return rows.stream().filter(e -> n == 0 ? e.level() > 0 : e.level() <= 0).toList();
    }

    @Override
    protected void init() {
        panelWidth = Math.min(700, width - 16);
        left = (width - panelWidth) / 2;
        top = 62;
        columnWidth = (panelWidth - 8) / 2;
        visible = Math.max(1, (height - 112) / 63);
        for (int n = 0; n < 2; n++) {
            List<Entry> entries = column(n);
            scroll[n] = Math.min(scroll[n], Math.max(0, entries.size() - visible));
            int x = left + n * (columnWidth + 8);
            for (int i = 0; i < visible && scroll[n] + i < entries.size(); i++) {
                Entry e = entries.get(scroll[n] + i);
                int y = top + i * 63;
                if (n == 0) {
                    addRenderableWidget(legacyButton(x + 3, y + 39, Math.max(35, (columnWidth - 12) / 3), 20, new net.minecraft.network.chat.TranslatableComponent("button.enchantmentlevelswitcher.lower"), b -> request(e, Action.LOWER))).active = allowed(e) && Engine.plan(e.level(), e.original(), Action.LOWER) != null;
                    addRenderableWidget(legacyButton(x + columnWidth / 3 + 2, y + 39, Math.max(35, (columnWidth - 12) / 3), 20, new net.minecraft.network.chat.TranslatableComponent("button.enchantmentlevelswitcher.delete"), b -> request(e, Action.DELETE))).active = allowed(e) && Engine.plan(e.level(), e.original(), Action.DELETE) != null;
                }
                addRenderableWidget(legacyButton(x + columnWidth * 2 / 3 + 1, y + 39, Math.max(35, (columnWidth - 12) / 3), 20, new net.minecraft.network.chat.TranslatableComponent("button.enchantmentlevelswitcher.restore"), b -> request(e, Action.RESTORE))).active = allowed(e) && Engine.plan(e.level(), e.original(), Action.RESTORE) != null;
            }
        }
        addRenderableWidget(legacyButton(width / 2 - 50, height - 25, 100, 20, new net.minecraft.network.chat.TranslatableComponent("gui.done"), b -> onClose()));
    }

    private Button legacyButton(int x, int y, int w, int h, Component text, Button.OnPress action) {
        return new Button(x, y, w, h, text, action);
    }

    private void request(Entry e, Action a) {
        if (!allowed(e)) return;
        children().forEach(w -> { if (w instanceof Button b) b.active = false; });
        SwitcherNetwork.edit(token, e.list(), e.id(), a);
    }

    private Component label(Entry e) {
        ResourceLocation id = ResourceLocation.tryParse(e.id());
        Enchantment enchantment = id == null ? null : ForgeRegistries.ENCHANTMENTS.getValue(id);
        return enchantment == null ? new net.minecraft.network.chat.TranslatableComponent("enchantment.enchantmentlevelswitcher.unknown") : new net.minecraft.network.chat.TranslatableComponent(enchantment.getDescriptionId());
    }

    @Override
    public void render(PoseStack g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g); // Background first; all switcher content is drawn afterwards.
        drawCenteredString(g, font, title, width / 2, 10, 0xffffff);
        drawCenteredString(g, font, new net.minecraft.network.chat.TranslatableComponent("screen.enchantmentlevelswitcher.hint"), width / 2, 26, 0xaaaaaa);
        for (int n = 0; n < 2; n++) {
            List<Entry> entries = column(n);
            int x = left + n * (columnWidth + 8);
            drawString(g, font, new net.minecraft.network.chat.TranslatableComponent(n == 0 ? "screen.enchantmentlevelswitcher.current" : "screen.enchantmentlevelswitcher.deleted"), x + 3, 47, 0xffffff);
            for (int i = 0; i < visible && scroll[n] + i < entries.size(); i++) {
                Entry e = entries.get(scroll[n] + i);
                int y = top + i * 63;
                fill(g, x, y, x + columnWidth, y + 61, 0xb0202020);
                drawString(g, font, font.plainSubstrByWidth(label(e).getString(), columnWidth - 8), x + 4, y + 3, 0xffffff);
                drawString(g, font, new net.minecraft.network.chat.TranslatableComponent("list.enchantmentlevelswitcher." + e.list()), x + 4, y + 15, 0xaaaaaa);
                Component status = n == 1 ? new net.minecraft.network.chat.TranslatableComponent("screen.enchantmentlevelswitcher.original", e.original()) : e.original() == null ? new net.minecraft.network.chat.TranslatableComponent("screen.enchantmentlevelswitcher.currentLevel", e.level()) : new net.minecraft.network.chat.TranslatableComponent("screen.enchantmentlevelswitcher.level", e.level(), e.original());
                if (!allowed(e)) status = new net.minecraft.network.chat.TranslatableComponent("screen.enchantmentlevelswitcher.blocked." + (e.consistent() ? reasons.getOrDefault(e.id(), 4) : 5));
                drawString(g, font, status, x + 4, y + 27, 0xaaaaaa);
            }
            drawString(g, font, (entries.isEmpty() ? 0 : scroll[n] + 1) + "-" + Math.min(entries.size(), scroll[n] + visible) + " / " + entries.size(), x, height - 38, 0xaaaaaa);
        }
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double delta) {
        int n = x < width / 2 ? 0 : 1;
        int next = Math.max(0, Math.min(Math.max(0, column(n).size() - visible), scroll[n] - (int) Math.signum(delta)));
        if (next != scroll[n]) {
            scroll[n] = next;
            init(minecraft, width, height);
        }
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        SwitcherNetwork.close(token);
        super.onClose();
    }
}
